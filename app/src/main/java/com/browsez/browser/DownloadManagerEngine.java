package com.browsez.browser;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.provider.MediaStore;
import android.util.Xml;
import android.webkit.CookieManager;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;
import androidx.documentfile.provider.DocumentFile;

import org.json.JSONArray;
import org.json.JSONObject;
import org.xmlpull.v1.XmlPullParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * BrowseZ v2.0 Native Download Manager Engine.
 * Supports up to 16 parallel chunks, Pause/Resume/Auto-Retry, Speed Limit,
 * Wi-Fi/Charging rules, Scheduler, Expired Link Refresh, Pattern Batch,
 * .txt Link Import/Export, Own SAF Folder + Hidden (.nomedia) Vault,
 * Duplicate Rename, SHA-256 verify, Media/HLS Sniffer, Subtitles & RSS.
 */
public final class DownloadManagerEngine {

    public static final String STATUS_RUNNING = "running";
    public static final String STATUS_PAUSED = "paused";
    public static final String STATUS_SCHEDULED = "scheduled";
    public static final String STATUS_DONE = "done";
    public static final String STATUS_FAILED = "failed";
    public static final long MAX_DOWNLOAD_BYTES = 2L * 1024L * 1024L * 1024L;

    public static final class TransferItem {
        public String id;
        public String url;
        public String fileName;
        public String mimeType;
        public String category; // video, image, audio, file
        public String status;
        public long totalBytes;
        public long downloadedBytes;
        public long speedBps;
        public int threads;
        public String savedPath;
        public String savedUri;
        public String errorMsg;
        public String userAgent;
        public String referer;
        public int activeChunks;
        public boolean isHidden;
        public long createdAt;

        public int progressPercent() {
            if (STATUS_DONE.equals(status)) return 100;
            if (totalBytes <= 0L) return 0;
            return (int) Math.min(100L, (downloadedBytes * 100L) / totalBytes);
        }
    }

    public static final class SniffedMedia {
        public final String url;
        public final String title;
        public final String kind; // VIDEO, HLS, IMAGE
        public final String mime;
        public final String meta;

        public SniffedMedia(String url, String title, String kind, String mime, String meta) {
            this.url = url;
            this.title = title;
            this.kind = kind;
            this.mime = mime;
            this.meta = meta;
        }
    }

    public interface Listener {
        void onTransfersChanged();
        void onSniffedMediaChanged();
    }

    private static final String PREF_DL = "browsez_downloads_v2";
    private static final String KEY_TRANSFERS = "transfers_json";

    private static DownloadManagerEngine instance;

    private final Context appCtx;
    private final SharedPreferences sp;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService managerPool = Executors.newFixedThreadPool(3);

    private final List<TransferItem> transfers = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, AtomicBoolean> cancelFlags = Collections.synchronizedMap(new LinkedHashMap<>());
    private final Map<String, SniffedMedia> sniffedVideos = Collections.synchronizedMap(new LinkedHashMap<>());
    private final Map<String, SniffedMedia> sniffedImages = Collections.synchronizedMap(new LinkedHashMap<>());

    private Listener listener;

    private DownloadManagerEngine(Context ctx) {
        this.appCtx = ctx.getApplicationContext();
        this.sp = appCtx.getSharedPreferences(PREF_DL, Context.MODE_PRIVATE);
        loadTransfers();
    }

    public static synchronized DownloadManagerEngine get(Context ctx) {
        if (instance == null) instance = new DownloadManagerEngine(ctx);
        return instance;
    }

    public void setListener(Listener l) { this.listener = l; }

    public List<TransferItem> getTransfers() {
        synchronized (transfers) { return new ArrayList<>(transfers); }
    }

    public List<TransferItem> getActiveTransfers() {
        List<TransferItem> out = new ArrayList<>();
        synchronized (transfers) {
            for (TransferItem t : transfers) {
                if (!STATUS_DONE.equals(t.status)) out.add(t);
            }
        }
        return out;
    }

    public List<TransferItem> getCompletedTransfers() {
        List<TransferItem> out = new ArrayList<>();
        synchronized (transfers) {
            for (TransferItem t : transfers) {
                if (STATUS_DONE.equals(t.status)) out.add(t);
            }
        }
        return out;
    }

    public List<SniffedMedia> getSniffedVideos() {
        synchronized (sniffedVideos) { return new ArrayList<>(sniffedVideos.values()); }
    }

    public List<SniffedMedia> getSniffedImages() {
        synchronized (sniffedImages) { return new ArrayList<>(sniffedImages.values()); }
    }

    public int getTotalSniffedCount() {
        return sniffedVideos.size() + sniffedImages.size();
    }

    public void clearSniffedForPage() {
        sniffedVideos.clear();
        sniffedImages.clear();
        notifySniffed();
    }

    public void recordSniffedMedia(String url, String title, String kind, String mime, String meta) {
        if (url == null || url.trim().isEmpty()) return;
        String clean = url.trim();
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return;
        SniffedMedia item = new SniffedMedia(
                clean,
                (title == null || title.trim().isEmpty()) ? guessNameFromUrl(clean, mime) : title.trim(),
                kind,
                mime == null ? "application/octet-stream" : mime,
                meta == null ? "" : meta
        );
        if ("IMAGE".equals(kind)) {
            if (sniffedImages.size() < 60 && !sniffedImages.containsKey(clean)) {
                sniffedImages.put(clean, item);
                notifySniffed();
            }
        } else {
            if (sniffedVideos.size() < 30 && !sniffedVideos.containsKey(clean)) {
                sniffedVideos.put(clean, item);
                notifySniffed();
            }
        }
    }

    public TransferItem enqueue(Prefs prefs, String url, String suggestedName, String mime, String userAgent) {
        return enqueueWithOptions(prefs, url, suggestedName, mime, userAgent, "", 0, false);
    }

    public TransferItem enqueueWithOptions(Prefs prefs, String url, String suggestedName, String mime,
                                           String userAgent, String referer, int customThreads, boolean startPaused) {
        if (url == null || url.trim().isEmpty()) return null;
        TransferItem item = buildItem(prefs, url.trim(), suggestedName, mime, userAgent);
        item.referer = referer == null ? "" : referer.trim();
        if (customThreads > 0) item.threads = Math.max(1, Math.min(16, customThreads));
        if (startPaused) {
            item.status = STATUS_PAUSED;
            item.errorMsg = "Paused by user";
            transfers.add(0, item);
            trimHistory();
            saveTransfers();
            notifyTransfers();
            return item;
        }
        String ruleBlock = checkTransferRules(prefs);
        if (ruleBlock != null) {
            item.status = STATUS_PAUSED;
            item.errorMsg = ruleBlock;
            transfers.add(0, item);
            trimHistory();
            saveTransfers();
            notifyTransfers();
            return item;
        }
        transfers.add(0, item);
        trimHistory();
        saveTransfers();
        notifyTransfers();
        startTransfer(prefs, item);
        return item;
    }

    /** Refresh Expired Link: updates URL & Referer on a failed/paused transfer and resumes. */
    public void refreshDownloadUrl(Prefs prefs, String id, String newUrl, String newReferer) {
        TransferItem item = findById(id);
        if (item == null || newUrl == null || newUrl.trim().isEmpty()) return;
        item.url = newUrl.trim();
        if (newReferer != null && !newReferer.trim().isEmpty()) {
            item.referer = newReferer.trim();
        }
        item.errorMsg = "";
        saveTransfers();
        resumeOrRetry(prefs, id);
    }

    public TransferItem enqueueDelayed(Prefs prefs, String url, String suggestedName, String mime,
                                       String userAgent, long delayMs) {
        if (url == null || url.trim().isEmpty()) return null;
        String cleanUrl = url.trim();
        TransferItem item = buildItem(prefs, cleanUrl, suggestedName, mime, userAgent);

        String ruleBlock = checkTransferRules(prefs);
        if (delayMs > 0L) {
            item.status = STATUS_SCHEDULED;
            item.errorMsg = "Scheduled";
            transfers.add(0, item);
            trimHistory();
            saveTransfers();
            notifyTransfers();
            mainHandler.postDelayed(() -> {
                if (STATUS_SCHEDULED.equals(item.status)) resumeOrRetry(prefs, item.id);
            }, delayMs);
            return item;
        }
        if (ruleBlock != null) {
            item.status = STATUS_PAUSED;
            item.errorMsg = ruleBlock;
            transfers.add(0, item);
            trimHistory();
            saveTransfers();
            notifyTransfers();
            return item;
        }

        transfers.add(0, item);
        trimHistory();
        saveTransfers();
        notifyTransfers();
        startTransfer(prefs, item);
        return item;
    }

    private String checkTransferRules(Prefs prefs) {
        if (prefs == null) return null;
        if (prefs.isDownloadWifiOnly() && !isOnWifi()) return "Waiting for Wi-Fi";
        if (prefs.isDownloadChargingOnly() && !isCharging()) return "Waiting for charger";
        if (!hasEnoughStorage(20L * 1024L * 1024L)) return "Low storage (<20 MB free)";
        return null;
    }

    private TransferItem buildItem(Prefs prefs, String url, String suggestedName, String mime, String ua) {
        TransferItem item = new TransferItem();
        item.id = "dl_" + System.currentTimeMillis() + "_" + (int) (Math.random() * 999);
        item.url = url;
        item.mimeType = resolveMime(url, mime);
        item.category = categoryForMime(item.mimeType);
        String baseName = sanitizeName(
                (suggestedName == null || suggestedName.trim().isEmpty())
                        ? guessNameFromUrl(url, item.mimeType)
                        : suggestedName,
                item.mimeType
        );
        item.fileName = deduplicateFileName(baseName);
        item.status = STATUS_RUNNING;
        item.threads = prefs != null ? prefs.getDownloadThreads() : 8;
        item.userAgent = ua == null ? "" : ua;
        item.isHidden = prefs != null && prefs.isHiddenDownloadFolder();
        item.createdAt = System.currentTimeMillis();
        return item;
    }

    private String deduplicateFileName(String candidate) {
        String name = candidate;
        int dot = candidate.lastIndexOf('.');
        String stem = dot > 0 ? candidate.substring(0, dot) : candidate;
        String ext = dot > 0 ? candidate.substring(dot) : "";
        int counter = 1;
        while (fileNameExistsInTransfers(name)) {
            name = stem + " (" + (counter++) + ")" + ext;
        }
        return name;
    }

    private boolean fileNameExistsInTransfers(String name) {
        synchronized (transfers) {
            for (TransferItem t : transfers) {
                if (name.equalsIgnoreCase(t.fileName)) return true;
            }
        }
        return false;
    }

    public void pause(String id) {
        AtomicBoolean flag = cancelFlags.get(id);
        if (flag != null) flag.set(true);
        TransferItem item = findById(id);
        if (item != null && (STATUS_RUNNING.equals(item.status) || STATUS_SCHEDULED.equals(item.status))) {
            item.status = STATUS_PAUSED;
            item.speedBps = 0L;
            saveTransfers();
            notifyTransfers();
        }
    }

    public void resumeOrRetry(Prefs prefs, String id) {
        TransferItem item = findById(id);
        if (item == null || STATUS_RUNNING.equals(item.status)) return;
        String ruleBlock = checkTransferRules(prefs);
        if (ruleBlock != null) {
            item.status = STATUS_PAUSED;
            item.errorMsg = ruleBlock;
            saveTransfers();
            notifyTransfers();
            return;
        }
        item.status = STATUS_RUNNING;
        item.errorMsg = "";
        item.threads = prefs != null ? prefs.getDownloadThreads() : item.threads;
        saveTransfers();
        notifyTransfers();
        startTransfer(prefs, item);
    }

    public void refreshUrl(Prefs prefs, String id, String newUrl) {
        if (newUrl == null || newUrl.trim().isEmpty()) return;
        TransferItem item = findById(id);
        if (item == null) return;
        pause(id);
        item.url = newUrl.trim();
        item.errorMsg = "";
        saveTransfers();
        resumeOrRetry(prefs, id);
    }

    public void delete(String id) {
        AtomicBoolean flag = cancelFlags.remove(id);
        if (flag != null) flag.set(true);
        synchronized (transfers) {
            for (int i = transfers.size() - 1; i >= 0; i--) {
                if (transfers.get(i).id.equals(id)) {
                    TransferItem removed = transfers.remove(i);
                    File part = getStagingFile(removed.id);
                    if (part.exists()) part.delete();
                }
            }
        }
        saveTransfers();
        notifyTransfers();
    }

    public void clearCompleted() {
        synchronized (transfers) {
            for (int i = transfers.size() - 1; i >= 0; i--) {
                if (STATUS_DONE.equals(transfers.get(i).status)) transfers.remove(i);
            }
        }
        saveTransfers();
        notifyTransfers();
    }

    public TransferItem findById(String id) {
        synchronized (transfers) {
            for (TransferItem t : transfers) {
                if (t.id.equals(id)) return t;
            }
        }
        return null;
    }

    // Pattern Batch Downloader: e.g. https://site.com/ep[01-12].mp4
    public static List<String> expandPatternUrls(String patternUrl) {
        List<String> out = new ArrayList<>();
        if (patternUrl == null || patternUrl.trim().isEmpty()) return out;
        String trimmed = patternUrl.trim();
        Matcher m = Pattern.compile("\\[(\\d+)-(\\d+)\\]").matcher(trimmed);
        if (!m.find()) {
            out.add(trimmed);
            return out;
        }
        String startStr = m.group(1);
        String endStr = m.group(2);
        int start = Integer.parseInt(startStr);
        int end = Integer.parseInt(endStr);
        int width = startStr.length();
        int count = 0;
        for (int i = start; i <= end && count < 50; i++, count++) {
            String num = width > 1 ? String.format(Locale.US, "%0" + width + "d", i) : String.valueOf(i);
            out.add(trimmed.substring(0, m.start()) + num + trimmed.substring(m.end()));
        }
        return out;
    }

    public static List<String> parseLinksFromText(String rawText) {
        List<String> out = new ArrayList<>();
        if (rawText == null) return out;
        for (String line : rawText.replace("\r\n", "\n").split("\n")) {
            String s = line.trim();
            if (s.startsWith("http://") || s.startsWith("https://")) out.add(s);
        }
        return out;
    }

    public String exportLinksText() {
        StringBuilder sb = new StringBuilder();
        synchronized (transfers) {
            for (TransferItem t : transfers) {
                if (t.url != null && !t.url.isEmpty()) sb.append(t.url).append("\n");
            }
        }
        return sb.toString();
    }

    public String computeSha256(TransferItem item) {
        if (item == null) return "";
        try {
            InputStream in = null;
            if (item.savedUri != null && !item.savedUri.isEmpty()) {
                in = appCtx.getContentResolver().openInputStream(Uri.parse(item.savedUri));
            } else if (item.savedPath != null && !item.savedPath.isEmpty()) {
                File f = new File(item.savedPath);
                if (f.exists()) in = new FileInputStream(f);
            }
            if (in == null) return "";
            try {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
                byte[] digest = md.digest();
                StringBuilder sb = new StringBuilder(digest.length * 2);
                for (byte b : digest) {
                    int v = b & 0xFF;
                    if (v < 16) sb.append('0');
                    sb.append(Integer.toHexString(v));
                }
                return sb.toString();
            } finally {
                in.close();
            }
        } catch (Exception e) {
            return "";
        }
    }

    public static String buildSubtitleSearchUrl(String fileName) {
        String clean = fileName == null ? "" : fileName.replaceAll("\\.[^.]+$", "").replaceAll("[._-]+", " ").trim();
        try {
            return "https://www.opensubtitles.org/en/search2/sublanguageid-all/moviename-"
                    + URLEncoder.encode(clean, "UTF-8");
        } catch (Exception e) {
            return "https://www.opensubtitles.org/";
        }
    }

    public interface RssCallback {
        void onRssItems(List<String> urls, String error);
    }

    public void fetchRssLinks(String feedUrl, RssCallback cb) {
        managerPool.execute(() -> {
            List<String> found = new ArrayList<>();
            String err = null;
            try {
                HttpURLConnection conn = openConnection(null, feedUrl, "BrowseZ/3.3", null, null, "GET", null);
                try (InputStream is = conn.getInputStream()) {
                    XmlPullParser parser = Xml.newPullParser();
                    parser.setInput(is, null);
                    int event = parser.getEventType();
                    while (event != XmlPullParser.END_DOCUMENT && found.size() < 20) {
                        if (event == XmlPullParser.START_TAG) {
                            String tag = parser.getName();
                            if ("enclosure".equalsIgnoreCase(tag)) {
                                String u = parser.getAttributeValue(null, "url");
                                if (u != null && u.startsWith("http")) found.add(u);
                            } else if ("link".equalsIgnoreCase(tag)) {
                                String href = parser.getAttributeValue(null, "href");
                                if (href != null && href.startsWith("http")) found.add(href);
                            }
                        }
                        event = parser.next();
                    }
                } finally {
                    conn.disconnect();
                }
            } catch (Exception e) {
                err = e.getMessage() != null ? e.getMessage() : "Feed error";
            }
            final String finalErr = err;
            mainHandler.post(() -> {
                if (cb != null) cb.onRssItems(found, finalErr);
            });
        });
    }

    private void startTransfer(Prefs prefs, TransferItem item) {
        AtomicBoolean cancelled = new AtomicBoolean(false);
        cancelFlags.put(item.id, cancelled);

        managerPool.execute(() -> {
            int maxAttempts = 2;
            for (int attempt = 1; attempt <= maxAttempts; attempt++) {
                try {
                    runDownloadInternal(prefs, item, cancelled);
                    return;
                } catch (Exception e) {
                    if (cancelled.get()) return;
                    if (attempt < maxAttempts) {
                        DownloadNotificationHelper.notifyError(appCtx, Math.abs(item.id.hashCode()),
                                item.fileName, "Retrying (" + attempt + "/" + maxAttempts + ")", false);
                        try { Thread.sleep(1500L); } catch (InterruptedException ignored) { }
                        continue;
                    }
                    item.status = STATUS_FAILED;
                    DownloadNotificationHelper.notifyFailed(appCtx, Math.abs(item.id.hashCode()),
                            item.fileName, e.getMessage() != null ? e.getMessage() : "Network error", false);
                    item.speedBps = 0L;
                    item.errorMsg = e.getMessage() != null ? e.getMessage() : "Network error";
                    saveTransfers();
                    notifyTransfers();
                }
            }
        });
    }

    private void runDownloadInternal(Prefs prefs, TransferItem item, AtomicBoolean cancelled) throws Exception {
        String cookie = "";
        try {
            String c = CookieManager.getInstance().getCookie(item.url);
            if (c != null) cookie = c;
        } catch (Exception ignored) { }

        long contentLength = -1L;
        boolean acceptRanges = false;
        HttpURLConnection probe = null;
        try {
            probe = openConnection(prefs, item.url, item.userAgent, cookie, item.referer, "HEAD", null);
            int code = probe.getResponseCode();
            if (code >= 200 && code < 400) {
                contentLength = probe.getContentLengthLong();
                String ar = probe.getHeaderField("Accept-Ranges");
                acceptRanges = ar != null && ar.toLowerCase(Locale.US).contains("bytes");
                String ct = probe.getContentType();
                if (ct != null && !ct.isEmpty() && "application/octet-stream".equals(item.mimeType)) {
                    item.mimeType = ct.split(";")[0].trim();
                    item.category = categoryForMime(item.mimeType);
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (probe != null) probe.disconnect();
        }

        if (cancelled.get()) return;
        if (PrivacySecurityHelper.isDrmProtectedUrl(item.url, item.mimeType)) {
            throw new Exception(PrivacySecurityHelper.DRM_BLOCK_MESSAGE);
        }
        if (contentLength > MAX_DOWNLOAD_BYTES) {
            throw new Exception("File exceeds 2 GB safety limit");
        }
        item.totalBytes = contentLength;
        File staging = getStagingFile(item.id);
        int speedLimitKb = prefs != null ? prefs.getSpeedLimitKbps() : 0;

        int threads = Math.max(1, Math.min(16, item.threads));
        if (acceptRanges && contentLength > 512 * 1024L && threads > 1) {
            downloadMultiPart(prefs, item, staging, contentLength, threads, cookie, speedLimitKb, cancelled);
        } else {
            downloadSingleStream(prefs, item, staging, cookie, speedLimitKb, cancelled);
        }

        if (cancelled.get()) return;
        finalizeToDestination(prefs, item, staging);
        item.status = STATUS_DONE;
        item.speedBps = 0L;
        DownloadNotificationHelper.notifyComplete(appCtx, Math.abs(item.id.hashCode()),
                item.fileName, ((item.totalBytes > 0L ? item.totalBytes : item.downloadedBytes) / 1024L) + " KB", false);
        if (item.totalBytes <= 0L) item.totalBytes = item.downloadedBytes;
        if (staging.exists()) staging.delete();
        cancelFlags.remove(item.id);
        saveTransfers();
        notifyTransfers();
    }

    private void downloadMultiPart(Prefs prefs, TransferItem item, File staging, long totalBytes,
                                   int threads, String cookie, int speedLimitKb, AtomicBoolean cancelled) throws Exception {
        try (RandomAccessFile raf = new RandomAccessFile(staging, "rw")) {
            raf.setLength(totalBytes);
        }
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch latch = new CountDownLatch(threads);
        java.util.concurrent.atomic.AtomicInteger liveChunks = new java.util.concurrent.atomic.AtomicInteger(0);
        item.activeChunks = threads;
        AtomicLong downloaded = new AtomicLong(0L);
        AtomicBoolean anyError = new AtomicBoolean(false);
        final String[] firstError = new String[1];

        long chunkSize = totalBytes / threads;
        long startTime = System.currentTimeMillis();
        long[] lastUiPost = {0L};
        long perThreadDelayMs = speedLimitKb > 0 ? Math.max(1L, (16L * 1000L) / Math.max(1, speedLimitKb / threads)) : 0L;

        for (int i = 0; i < threads; i++) {
            final long start = i * chunkSize;
            final long end = (i == threads - 1) ? (totalBytes - 1) : ((i + 1) * chunkSize - 1);
            pool.execute(() -> {
                HttpURLConnection conn = null;
                item.activeChunks = liveChunks.incrementAndGet();
                try {
                    conn = openConnection(prefs, item.url, item.userAgent, cookie, item.referer, "GET", "bytes=" + start + "-" + end);
                    int code = conn.getResponseCode();
                    if (code != 206 && code != 200) throw new Exception("HTTP " + code);
                    try (InputStream is = conn.getInputStream();
                         RandomAccessFile partRaf = new RandomAccessFile(staging, "rw")) {
                        partRaf.seek(start);
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = is.read(buf)) > 0) {
                            if (cancelled.get() || anyError.get()) return;
                            partRaf.write(buf, 0, n);
                            long cur = downloaded.addAndGet(n);
                            long now = System.currentTimeMillis();
                            if (now - lastUiPost[0] >= 350L) {
                                lastUiPost[0] = now;
                                long elapsed = Math.max(1L, now - startTime);
                                item.downloadedBytes = cur;
                                item.speedBps = (cur * 1000L) / elapsed;
                                notifyTransfers();
                            }
                            if (perThreadDelayMs > 0L) {
                                try { Thread.sleep(Math.min(120L, perThreadDelayMs)); } catch (InterruptedException ignored) { }
                            }
                        }
                    }
                } catch (Exception e) {
                    if (!cancelled.get()) {
                        anyError.set(true);
                        if (firstError[0] == null) firstError[0] = e.getMessage();
                    }
                } finally {
                    item.activeChunks = Math.max(0, liveChunks.decrementAndGet());
                    if (conn != null) conn.disconnect();
                    latch.countDown();
                }
            });
        }

        latch.await();
        pool.shutdownNow();
        if (cancelled.get()) return;
        if (anyError.get()) throw new Exception(firstError[0] != null ? firstError[0] : "Chunk failed");
        item.downloadedBytes = downloaded.get();
    }

    private void downloadSingleStream(Prefs prefs, TransferItem item, File staging, String cookie,
                                      int speedLimitKb, AtomicBoolean cancelled) throws Exception {
        long existing = staging.exists() ? staging.length() : 0L;
        HttpURLConnection conn = openConnection(prefs, item.url, item.userAgent, cookie, item.referer, "GET", existing > 0L ? ("bytes=" + existing + "-") : null);
        try {
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) throw new Exception("HTTP " + code);
            boolean append = (code == 206 && existing > 0L);
            long len = conn.getContentLengthLong();
            if (len > 0L) {
                long projected = append ? (existing + len) : len;
                if (projected > MAX_DOWNLOAD_BYTES) throw new Exception("File exceeds 2 GB safety limit");
                item.totalBytes = projected;
            }

            long downloaded = append ? existing : 0L;
            long startTime = System.currentTimeMillis();
            long lastUi = 0L;
            long throttleMs = speedLimitKb > 0 ? Math.max(1L, (16L * 1000L) / speedLimitKb) : 0L;

            try (InputStream is = conn.getInputStream();
                 FileOutputStream fos = new FileOutputStream(staging, append)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = is.read(buf)) > 0) {
                    if (cancelled.get()) return;
                    downloaded += n;
                    if (downloaded > MAX_DOWNLOAD_BYTES) {
                        throw new Exception("Stream exceeded 2 GB safety limit");
                    }
                    fos.write(buf, 0, n);
                    long now = System.currentTimeMillis();
                    if (now - lastUi >= 350L) {
                        lastUi = now;
                        long elapsed = Math.max(1L, now - startTime);
                        item.downloadedBytes = downloaded;
                        item.speedBps = (downloaded * 1000L) / elapsed;
                        notifyTransfers();
                    }
                    if (throttleMs > 0L) {
                        try { Thread.sleep(Math.min(150L, throttleMs)); } catch (InterruptedException ignored) { }
                    }
                }
            }
            item.downloadedBytes = downloaded;
        } finally {
            conn.disconnect();
        }
    }

    private void finalizeToDestination(Prefs prefs, TransferItem item, File staging) throws Exception {
        // 1. Hidden Private Vault (.nomedia)
        if (item.isHidden || (prefs != null && prefs.isHiddenDownloadFolder())) {
            File vault = new File(appCtx.getFilesDir(), "hidden_vault");
            if (!vault.exists()) vault.mkdirs();
            File nomedia = new File(vault, ".nomedia");
            if (!nomedia.exists()) {
                try { nomedia.createNewFile(); } catch (Exception ignored) { }
            }
            File out = PrivacySecurityHelper.safeChildFile(vault, item.fileName);
            try (InputStream in = new FileInputStream(staging); OutputStream os = new FileOutputStream(out)) {
                copyStream(in, os);
            }
            item.savedPath = out.getAbsolutePath();
            item.savedUri = toSafeUriString(out);
            return;
        }

        // 2. Own Path SAF Folder
        String customUriStr = prefs != null ? prefs.getCustomDownloadUri() : "";
        if (customUriStr != null && !customUriStr.isEmpty()) {
            try {
                Uri treeUri = Uri.parse(customUriStr);
                DocumentFile dir = DocumentFile.fromTreeUri(appCtx, treeUri);
                if (dir != null && dir.canWrite()) {
                    DocumentFile target = dir.createFile(item.mimeType, item.fileName);
                    if (target != null) {
                        ContentResolver cr = appCtx.getContentResolver();
                        try (InputStream in = new FileInputStream(staging);
                             OutputStream out = cr.openOutputStream(target.getUri())) {
                            if (out != null) {
                                copyStream(in, out);
                                item.savedUri = target.getUri().toString();
                                item.savedPath = prefs.getCustomDownloadLabel() + "/" + item.fileName;
                                return;
                            }
                        }
                    }
                }
            } catch (Exception ignored) { }
        }

        // 3. Auto-Sort MediaStore (Android 10+)
        boolean autoSort = prefs == null || prefs.isDownloadAutoSort();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, item.fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, item.mimeType);
            Uri collection;
            String relDir;
            if (autoSort && "video".equals(item.category)) {
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
                relDir = Environment.DIRECTORY_MOVIES + "/BrowseZ";
            } else if (autoSort && "image".equals(item.category)) {
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
                relDir = Environment.DIRECTORY_PICTURES + "/BrowseZ";
            } else if (autoSort && "audio".equals(item.category)) {
                collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
                relDir = Environment.DIRECTORY_MUSIC + "/BrowseZ";
            } else {
                collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                relDir = Environment.DIRECTORY_DOWNLOADS + "/BrowseZ";
            }
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, relDir);
            ContentResolver cr = appCtx.getContentResolver();
            Uri inserted = cr.insert(collection, cv);
            if (inserted != null) {
                try (InputStream in = new FileInputStream(staging);
                     OutputStream out = cr.openOutputStream(inserted)) {
                    if (out != null) copyStream(in, out);
                }
                item.savedUri = inserted.toString();
                item.savedPath = relDir + "/" + item.fileName;
                return;
            }
        }

        // 4. Legacy fallback
        File dir = new File(appCtx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), "BrowseZ");
        if (!dir.exists()) dir.mkdirs();
        File dest = PrivacySecurityHelper.safeChildFile(dir, item.fileName);
        try (InputStream in = new FileInputStream(staging); OutputStream out = new FileOutputStream(dest)) {
            copyStream(in, out);
        }
        item.savedPath = dest.getAbsolutePath();
        item.savedUri = toSafeUriString(dest);
    }

    private HttpURLConnection openConnection(Prefs prefs, String urlStr, String ua, String cookie, String referer,
                                             String method, String rangeHeader) throws Exception {
        String current = urlStr;
        for (int hop = 0; hop < 5; hop++) {
            if (PrivacySecurityHelper.isDrmProtectedUrl(current, null)) {
                throw new Exception(PrivacySecurityHelper.DRM_BLOCK_MESSAGE);
            }
            if (!PrivacySecurityHelper.isSafePublicUrl(current)) {
                throw new Exception("Blocked unsafe or private network URL");
            }
            URL url = new URL(current);
            HttpURLConnection conn;
            if (prefs != null && !prefs.getProxyHost().isEmpty() && prefs.getProxyPort() > 0) {
                Proxy proxy = new Proxy(Proxy.Type.HTTP, new InetSocketAddress(prefs.getProxyHost(), prefs.getProxyPort()));
                conn = (HttpURLConnection) url.openConnection(proxy);
            } else {
                conn = (HttpURLConnection) url.openConnection();
            }
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(20000);
            if (method != null && !method.isEmpty()) conn.setRequestMethod(method);
            conn.setRequestProperty("Connection", "keep-alive");
            conn.setRequestProperty("Accept", "*/*");
            String safeUa = PrivacySecurityHelper.stripCrlf(ua);
            String safeCookie = PrivacySecurityHelper.stripCrlf(cookie);
            String safeRef = PrivacySecurityHelper.stripCrlf(referer);
            if (!safeUa.isEmpty()) conn.setRequestProperty("User-Agent", safeUa);
            if (!safeCookie.isEmpty()) conn.setRequestProperty("Cookie", safeCookie);
            if (!safeRef.isEmpty()) conn.setRequestProperty("Referer", safeRef);
            if (rangeHeader != null && !rangeHeader.isEmpty()) conn.setRequestProperty("Range", rangeHeader);

            int status = conn.getResponseCode();
            if (status == HttpURLConnection.HTTP_MOVED_TEMP
                    || status == HttpURLConnection.HTTP_MOVED_PERM
                    || status == HttpURLConnection.HTTP_SEE_OTHER
                    || status == 307 || status == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new Exception("Empty redirect Location");
                }
                current = new URL(url, loc.trim()).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("Too many redirects");
    }

    private File getStagingFile(String id) {
        File dir = new File(appCtx.getCacheDir(), "bz_parts");
        if (!dir.exists()) dir.mkdirs();
        return new File(dir, id + ".part");
    }

    private boolean isOnWifi() {
        try {
            ConnectivityManager cm = (ConnectivityManager) appCtx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkCapabilities caps = cm.getNetworkCapabilities(cm.getActiveNetwork());
            return caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI);
        } catch (Exception e) {
            return true;
        }
    }

    private boolean isCharging() {
        try {
            Intent intent = appCtx.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (intent == null) return true;
            int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            return status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL;
        } catch (Exception e) {
            return true;
        }
    }

    public boolean hasEnoughStorage(long neededBytes) {
        try {
            StatFs stat = new StatFs(appCtx.getFilesDir().getAbsolutePath());
            return stat.getAvailableBytes() >= neededBytes;
        } catch (Exception e) {
            return true;
        }
    }

    private static void copyStream(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.flush();
    }

    private volatile long lastNotifMs = 0L;

    private void notifyTransfers() {
        long now = System.currentTimeMillis();
        if (now - lastNotifMs > 650L) {
            lastNotifMs = now;
            synchronized (transfers) {
                for (TransferItem t : transfers) {
                    if (STATUS_RUNNING.equals(t.status)) {
                        String spd = t.speedBps > 0 ? (t.progressPercent() + "% • " + formatSpeed(t.speedBps)) : (t.progressPercent() + "%");
                        DownloadNotificationHelper.notifyProgress(appCtx, Math.abs(t.id.hashCode()),
                                t.fileName, t.progressPercent(), spd, t.isHidden);
                    }
                }
            }
        }
        mainHandler.post(() -> {
            if (listener != null) listener.onTransfersChanged();
        });
    }

    private void notifySniffed() {
        mainHandler.post(() -> {
            if (listener != null) listener.onSniffedMediaChanged();
        });
    }

    private void trimHistory() {
        synchronized (transfers) {
            while (transfers.size() > 120) transfers.remove(transfers.size() - 1);
        }
    }

    private void loadTransfers() {
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_TRANSFERS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                TransferItem t = new TransferItem();
                t.id = o.optString("id");
                t.url = o.optString("url");
                t.fileName = o.optString("fileName");
                t.mimeType = o.optString("mimeType", "application/octet-stream");
                t.category = o.optString("category", "file");
                t.status = o.optString("status", STATUS_PAUSED);
                if (STATUS_RUNNING.equals(t.status)) t.status = STATUS_PAUSED;
                t.totalBytes = o.optLong("totalBytes", 0L);
                t.downloadedBytes = o.optLong("downloadedBytes", 0L);
                t.threads = o.optInt("threads", 8);
                t.savedPath = o.optString("savedPath", "");
                t.savedUri = o.optString("savedUri", "");
                t.errorMsg = o.optString("errorMsg", "");
                t.userAgent = o.optString("userAgent", "");
                t.isHidden = o.optBoolean("isHidden", false);
                t.createdAt = o.optLong("createdAt", 0L);
                transfers.add(t);
            }
        } catch (Exception ignored) { }
    }

    private void saveTransfers() {
        try {
            JSONArray arr = new JSONArray();
            synchronized (transfers) {
                for (TransferItem t : transfers) {
                    JSONObject o = new JSONObject();
                    o.put("id", t.id);
                    o.put("url", t.url);
                    o.put("fileName", t.fileName);
                    o.put("mimeType", t.mimeType);
                    o.put("category", t.category);
                    o.put("status", t.status);
                    o.put("totalBytes", t.totalBytes);
                    o.put("downloadedBytes", t.downloadedBytes);
                    o.put("threads", t.threads);
                    o.put("savedPath", t.savedPath);
                    o.put("savedUri", t.savedUri);
                    o.put("errorMsg", t.errorMsg);
                    o.put("userAgent", t.userAgent);
                    o.put("isHidden", t.isHidden);
                    o.put("createdAt", t.createdAt);
                    arr.put(o);
                }
            }
            sp.edit().putString(KEY_TRANSFERS, arr.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static String resolveMime(String url, String suggested) {
        if (suggested != null && !suggested.trim().isEmpty() && !"application/octet-stream".equals(suggested)) {
            return suggested.split(";")[0].trim();
        }
        String ext = MimeTypeMap.getFileExtensionFromUrl(url);
        if (ext != null && !ext.isEmpty()) {
            String m = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.toLowerCase(Locale.US));
            if (m != null) return m;
        }
        String low = url.toLowerCase(Locale.US);
        if (low.contains(".m3u8")) return "application/x-mpegURL";
        if (low.contains(".mp4")) return "video/mp4";
        if (low.contains(".webm")) return "video/webm";
        if (low.contains(".jpg") || low.contains(".jpeg")) return "image/jpeg";
        if (low.contains(".png")) return "image/png";
        if (low.contains(".webp")) return "image/webp";
        if (low.contains(".mp3")) return "audio/mpeg";
        if (low.contains(".apk")) return "application/vnd.android.package-archive";
        return "application/octet-stream";
    }

    public static String categoryForMime(String mime) {
        if (mime == null) return "file";
        String m = mime.toLowerCase(Locale.US);
        if (m.startsWith("video/") || m.contains("mpegurl")) return "video";
        if (m.startsWith("image/")) return "image";
        if (m.startsWith("audio/")) return "audio";
        return "file";
    }

    public static String guessNameFromUrl(String url, String mime) {
        try {
            String path = Uri.parse(url).getLastPathSegment();
            if (path != null && !path.trim().isEmpty()) return sanitizeName(path, mime);
        } catch (Exception ignored) { }
        return sanitizeName("file_" + (System.currentTimeMillis() % 100000), mime);
    }

    public static String sanitizeName(String raw, String mime) {
        String clean = raw == null ? "download" : raw.replaceAll("[\\\\/:*?\"<>|\\s]+", "_").trim();
        if (clean.isEmpty()) clean = "download";
        if (clean.length() > 72) clean = clean.substring(clean.length() - 72);
        if (!clean.contains(".") && mime != null) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            if (ext != null && !ext.isEmpty()) clean = clean + "." + ext;
        }
        return clean;
    }

    public static String formatBytes(long bytes) {
        if (bytes <= 0L) return "0 B";
        if (bytes < 1024L) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb);
        double mb = kb / 1024.0;
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb);
        return String.format(Locale.US, "%.2f GB", mb / 1024.0);
    }

    public static String formatSpeed(long bps) {
        if (bps <= 0L) return "";
        return formatBytes(bps) + "/s";
    }

    private String toSafeUriString(File file) {
        try {
            return FileProvider.getUriForFile(appCtx, appCtx.getPackageName() + ".fileprovider", file).toString();
        } catch (Exception e) {
            return Uri.fromFile(file).toString();
        }
    }

    public static String getCategory(TransferItem item) {
        if (item == null) return "docs";
        if (item.category != null && !item.category.isEmpty()) {
            if ("file".equals(item.category)) return "docs";
            return item.category;
        }
        String n = (item.fileName == null ? "" : item.fileName).toLowerCase(Locale.US);
        String m = (item.mimeType == null ? "" : item.mimeType).toLowerCase(Locale.US);
        if (m.startsWith("video/") || n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".webm") || n.endsWith(".m3u8") || n.endsWith(".mov")) return "video";
        if (m.startsWith("audio/") || n.endsWith(".mp3") || n.endsWith(".m4a") || n.endsWith(".aac") || n.endsWith(".ogg") || n.endsWith(".wav") || n.endsWith(".flac")) return "audio";
        if (m.startsWith("image/") || n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp") || n.endsWith(".gif")) return "image";
        return "docs";
    }

    public int getActiveProgressPercent() {
        int active = 0;
        long totalSum = 0;
        for (TransferItem d : getTransfers()) {
            if (STATUS_RUNNING.equals(d.status) || STATUS_SCHEDULED.equals(d.status)) {
                active++;
                totalSum += Math.max(1, d.progressPercent());
            }
        }
        if (active == 0) return -1;
        return (int) (totalSum / active);
    }
}
