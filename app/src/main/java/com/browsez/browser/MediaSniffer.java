package com.browsez.browser;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Live Image, Audio & Video Sniffer + Async Thumbnail Preview Cache.
 * Captures streams from WebView network requests and DOM scanning (filtering 1x1 trackers).
 */
public final class MediaSniffer {

    public static final String TYPE_VIDEO = "video";
    public static final String TYPE_AUDIO = "audio";
    public static final String TYPE_IMAGE = "image";

    public static final class MediaItem {
        public final String url;
        public final String type;
        public final String title;
        public final String ext;
        public final String referer;
        public final String cookie;
        public final int width;
        public final int height;
        public final long detectedAt;

        public MediaItem(String url, String type, String title, String ext,
                         String referer, String cookie, int width, int height) {
            this.url = url;
            this.type = type;
            this.title = title;
            this.ext = ext;
            this.referer = referer == null ? "" : referer;
            this.cookie = cookie == null ? "" : cookie;
            this.width = width;
            this.height = height;
            this.detectedAt = System.currentTimeMillis();
        }
    }

    public interface Listener {
        void onMediaUpdated(int videos, int audios, int images);
    }

    public static final String DOM_SCAN_JS =
            "(function(){"
            + "var out=[];var seen={};"
            + "function add(u,t,w,h){"
            + "if(!u||typeof u!=='string')return;"
            + "u=u.trim();if(u.indexOf('http')!==0||seen[u])return;"
            + "seen[u]=1;out.push({u:u,t:t,w:w||0,h:h||0});"
            + "}"
            + "var vids=document.querySelectorAll('video,video source');"
            + "for(var i=0;i<vids.length;i++){var v=vids[i];add(v.currentSrc||v.src,'video',v.videoWidth||0,v.videoHeight||0);}"
            + "var auds=document.querySelectorAll('audio,audio source');"
            + "for(var i=0;i<auds.length;i++){var a=auds[i];add(a.currentSrc||a.src,'audio',0,0);}"
            + "var imgs=document.querySelectorAll('img');"
            + "for(var i=0;i<imgs.length&&out.length<80;i++){"
            + "var im=imgs[i];var nw=im.naturalWidth||im.width||0;var nh=im.naturalHeight||im.height||0;"
            + "if(nw>=90&&nh>=90){add(im.currentSrc||im.src,'image',nw,nh);}"
            + "}"
            + "return JSON.stringify(out);"
            + "})();";

    private final Object lock = new Object();
    private final Map<String, MediaItem> videos = new LinkedHashMap<>();
    private final Map<String, MediaItem> audios = new LinkedHashMap<>();
    private final Map<String, MediaItem> images = new LinkedHashMap<>();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService thumbPool = Executors.newFixedThreadPool(3);
    private final LruCache<String, Bitmap> thumbCache;
    private Listener listener;

    public MediaSniffer() {
        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024L);
        int cacheKb = Math.max(2048, Math.min(12288, maxKb / 16));
        thumbCache = new LruCache<String, Bitmap>(cacheKb) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value == null ? 0 : value.getByteCount() / 1024;
            }
        };
    }

    public void setListener(Listener l) {
        this.listener = l;
    }

    public void clearForNewPage() {
        synchronized (lock) {
            videos.clear();
            audios.clear();
            images.clear();
        }
        notifyListener();
    }

    public void inspectNetworkUrl(String url, String referer, String cookie) {
        if (url == null || !url.startsWith("http")) return;
        String lower = url.toLowerCase(Locale.US);
        int q = lower.indexOf('?');
        String cleanPath = q > 0 ? lower.substring(0, q) : lower;

        String ext = matchExt(cleanPath, new String[]{".mp4", ".m3u8", ".webm", ".mkv", ".mov", ".ts"});
        if (ext != null) {
            addItem(url, TYPE_VIDEO, ext, referer, cookie, 0, 0);
            return;
        }
        ext = matchExt(cleanPath, new String[]{".mp3", ".m4a", ".aac", ".ogg", ".wav", ".flac", ".opus"});
        if (ext != null) {
            addItem(url, TYPE_AUDIO, ext, referer, cookie, 0, 0);
            return;
        }
        ext = matchExt(cleanPath, new String[]{".jpg", ".jpeg", ".png", ".webp", ".gif"});
        if (ext != null && !lower.contains("favicon") && !lower.contains("pixel") && !lower.contains("1x1")) {
            addItem(url, TYPE_IMAGE, ext, referer, cookie, 0, 0);
        }
    }

    public void ingestDomJson(String rawJson, String referer, String cookie) {
        if (rawJson == null || rawJson.isEmpty() || "null".equals(rawJson)) return;
        try {
            String unquoted = rawJson;
            if (unquoted.startsWith("\"") && unquoted.endsWith("\"")) {
                unquoted = new JSONObject("{\"v\":" + unquoted + "}").getString("v");
            }
            JSONArray arr = new JSONArray(unquoted);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String u = o.optString("u", "");
                String t = o.optString("t", "");
                int w = o.optInt("w", 0);
                int h = o.optInt("h", 0);
                if (u.startsWith("http")) {
                    String ext = guessExt(u, t);
                    addItem(u, t, ext, referer, cookie, w, h);
                }
            }
        } catch (Exception ignored) { }
    }

    private void addItem(String url, String type, String ext, String referer, String cookie, int w, int h) {
        boolean changed = false;
        synchronized (lock) {
            Map<String, MediaItem> bucket;
            int cap;
            if (TYPE_VIDEO.equals(type)) {
                bucket = videos;
                cap = 40;
            } else if (TYPE_AUDIO.equals(type)) {
                bucket = audios;
                cap = 40;
            } else {
                bucket = images;
                cap = 60;
            }
            if (!bucket.containsKey(url) && bucket.size() < cap) {
                bucket.put(url, new MediaItem(url, type, extractName(url, ext), ext, referer, cookie, w, h));
                changed = true;
            }
        }
        if (changed) notifyListener();
    }

    public List<MediaItem> getVideos() {
        synchronized (lock) { return new ArrayList<>(videos.values()); }
    }

    public List<MediaItem> getAudios() {
        synchronized (lock) { return new ArrayList<>(audios.values()); }
    }

    public List<MediaItem> getImages() {
        synchronized (lock) { return new ArrayList<>(images.values()); }
    }

    public int getTotalCount() {
        synchronized (lock) { return videos.size() + audios.size() + images.size(); }
    }

    public int getVideoAudioCount() {
        synchronized (lock) { return videos.size() + audios.size(); }
    }

    private void notifyListener() {
        final Listener l = listener;
        if (l == null) return;
        final int v;
        final int a;
        final int im;
        synchronized (lock) {
            v = videos.size();
            a = audios.size();
            im = images.size();
        }
        mainHandler.post(() -> l.onMediaUpdated(v, a, im));
    }

    public void loadThumbnail(final String url, final String referer, final String cookie,
                              final ImageView target, final int maxDimPx) {
        if (url == null || target == null) return;
        target.setTag(url);
        Bitmap cached = thumbCache.get(url);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            return;
        }
        thumbPool.execute(() -> {
            Bitmap bmp = fetchScaledBitmap(url, referer, cookie, maxDimPx);
            if (bmp != null) {
                thumbCache.put(url, bmp);
                mainHandler.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setImageBitmap(bmp);
                    }
                });
            }
        });
    }

    public static Bitmap fetchScaledBitmap(String urlStr, String referer, String cookie, int maxDimPx) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0 Mobile Safari/537.36");
            if (referer != null && !referer.isEmpty()) conn.setRequestProperty("Referer", referer);
            if (cookie != null && !cookie.isEmpty()) conn.setRequestProperty("Cookie", cookie);
            if (conn.getResponseCode() >= 400) return null;
            InputStream is = conn.getInputStream();
            byte[] bytes = readLimited(is, 2 * 1024 * 1024);
            is.close();
            if (bytes == null || bytes.length == 0) return null;

            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, bounds);
            int sample = 1;
            int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
            while (maxSide / sample > maxDimPx) sample *= 2;

            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        } catch (Exception ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static byte[] readLimited(InputStream is, int maxBytes) throws Exception {
        java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int total = 0;
        int n;
        while ((n = is.read(buf)) > 0) {
            total += n;
            if (total > maxBytes) break;
            bos.write(buf, 0, n);
        }
        return bos.toByteArray();
    }

    private static String matchExt(String path, String[] exts) {
        for (String e : exts) {
            if (path.endsWith(e)) return e.substring(1).toUpperCase(Locale.US);
        }
        return null;
    }

    private static String guessExt(String url, String type) {
        String lower = url.toLowerCase(Locale.US);
        int q = lower.indexOf('?');
        String clean = q > 0 ? lower.substring(0, q) : lower;
        int dot = clean.lastIndexOf('.');
        if (dot > 0 && clean.length() - dot <= 5) {
            return clean.substring(dot + 1).toUpperCase(Locale.US);
        }
        if (TYPE_VIDEO.equals(type)) return "MP4";
        if (TYPE_AUDIO.equals(type)) return "MP3";
        return "JPG";
    }

    private static String extractName(String url, String ext) {
        try {
            String path = new URL(url).getPath();
            if (path != null && !path.isEmpty()) {
                int slash = path.lastIndexOf('/');
                String name = slash >= 0 ? path.substring(slash + 1) : path;
                if (name.length() > 3) {
                    if (name.length() > 36) name = name.substring(0, 33) + "...";
                    return name;
                }
            }
        } catch (Exception ignored) { }
        return "media_" + (System.currentTimeMillis() % 10000) + "." + ext.toLowerCase(Locale.US);
    }

    public void shutdown() {
        thumbPool.shutdownNow();
        thumbCache.evictAll();
    }
}
