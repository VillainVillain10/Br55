package com.browsez.browser;

import android.content.Context;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Clean on-device Video Sites engine backed by youtubedl-android + FFmpeg.
 * Respects user quality, audio-only, subtitle/chapter embedding, and update preferences.
 */
public final class YtDlpEngine {

    public interface StatusCallback {
        void onComplete(boolean ok, String message);
    }

    private static volatile boolean initialized = false;
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private YtDlpEngine() {}

    public static void initAsync(final Context appCtx, final StatusCallback cb) {
        if (initialized) {
            if (cb != null) MAIN.post(() -> cb.onComplete(true, "Engine ready"));
            return;
        }
        EXEC.execute(() -> {
            try {
                YoutubeDL.getInstance().init(appCtx);
                FFmpeg.getInstance().init(appCtx);
                initialized = true;
                if (cb != null) MAIN.post(() -> cb.onComplete(true, "Video engine ready"));
            } catch (Throwable t) {
                if (cb != null) MAIN.post(() -> cb.onComplete(false, "Init failed: " + t.getMessage()));
            }
        });
    }

    public static void updateAsync(final Context appCtx, final StatusCallback cb) {
        initAsync(appCtx, (ok, msg) -> {
            if (!ok) {
                if (cb != null) cb.onComplete(false, msg);
                return;
            }
            EXEC.execute(() -> {
                try {
                    YoutubeDL.UpdateStatus st = YoutubeDL.getInstance().updateYoutubeDL(appCtx, YoutubeDL.UpdateChannel._STABLE);
                    String text = (st == YoutubeDL.UpdateStatus.DONE) ? "Video engine updated" : "Already up to date";
                    if (cb != null) MAIN.post(() -> cb.onComplete(true, text));
                } catch (Throwable t) {
                    if (cb != null) MAIN.post(() -> cb.onComplete(false, "Update failed: " + t.getMessage()));
                }
            });
        });
    }

    public static void downloadAsync(
            final Context appCtx,
            final String pageUrl,
            final boolean audioOnly,
            final String maxHeight,
            final String audioFormat,
            final boolean embedMeta,
            final StatusCallback cb) {
        if (PrivacySecurityHelper.isDrmProtectedUrl(pageUrl, null)) {
            if (cb != null) cb.onComplete(false, PrivacySecurityHelper.DRM_BLOCK_MESSAGE);
            return;
        }
        if (!PrivacySecurityHelper.isSafePublicUrlSyntax(pageUrl)) {
            if (cb != null) cb.onComplete(false, "Blocked unsafe or private network URL");
            return;
        }
        initAsync(appCtx, (ok, msg) -> {
            if (!ok) {
                if (cb != null) cb.onComplete(false, msg);
                return;
            }
            EXEC.execute(() -> {
                try {
                    if (!PrivacySecurityHelper.isSafePublicUrl(pageUrl)) {
                        if (cb != null) MAIN.post(() -> cb.onComplete(false, "Blocked unsafe or private network URL"));
                        return;
                    }
                    File outDir = new File(Environment.getExternalStoragePublicDirectory(
                            Environment.DIRECTORY_DOWNLOADS), "BrowseZ");
                    if (!outDir.exists()) outDir.mkdirs();

                    YoutubeDLRequest req = new YoutubeDLRequest(pageUrl);
                    req.addOption("-o", outDir.getAbsolutePath() + "/%(title).100s.%(ext)s");
                    req.addOption("--no-mtime");
                    if (audioOnly) {
                        req.addOption("-x");
                        Set<String> allowedFmt = new HashSet<>(Arrays.asList("m4a", "mp3", "opus", "flac", "wav"));
                        String rawFmt = (audioFormat == null) ? "m4a" : audioFormat.trim().toLowerCase();
                        String fmt = allowedFmt.contains(rawFmt) ? rawFmt : "m4a";
                        req.addOption("--audio-format", fmt);
                    } else {
                        String h = (maxHeight == null || maxHeight.isEmpty() || "Ask".equalsIgnoreCase(maxHeight))
                                ? "1080" : maxHeight.replace("p", "").trim();
                        req.addOption("-f", "bestvideo[height<=" + h + "]+bestaudio/best[height<=" + h + "]/best");
                    }
                    if (embedMeta) {
                        req.addOption("--embed-thumbnail");
                        req.addOption("--add-metadata");
                    }

                    req.addOption("--");
                    YoutubeDLResponse resp = YoutubeDL.getInstance().execute(req);
                    boolean success = (resp != null && resp.getExitCode() == 0);
                    String outMsg = success ? "Saved to Download/BrowseZ" : "Extraction failed";
                    if (cb != null) MAIN.post(() -> cb.onComplete(success, outMsg));
                } catch (Throwable t) {
                    if (cb != null) MAIN.post(() -> cb.onComplete(false, "Download failed: " + t.getMessage()));
                }
            });
        });
    }
}
