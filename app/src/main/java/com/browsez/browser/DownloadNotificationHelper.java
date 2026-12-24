package com.browsez.browser;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;

/**
 * Live status-bar download notifications with signature WAV audio chimes:
 * - Complete (dl_complete.wav, Emerald)
 * - Error / Retry (dl_error.wav, Amber)
 * - Failed (dl_failed.wav, Crimson Red)
 */
public final class DownloadNotificationHelper {

    public static final String CH_PROGRESS = "browsez_dl_progress";
    public static final String CH_COMPLETE = "browsez_dl_complete";
    public static final String CH_ERROR = "browsez_dl_error";
    public static final String CH_FAILED = "browsez_dl_failed";

    private static volatile boolean channelsReady = false;

    private DownloadNotificationHelper() {}

    public static void ensureChannels(Context ctx) {
        if (ctx == null || channelsReady || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;

        AudioAttributes audioAttrs = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

        NotificationChannel progress = new NotificationChannel(
                CH_PROGRESS, "Active Downloads", NotificationManager.IMPORTANCE_LOW);
        progress.setDescription("Live download progress updates");
        progress.setSound(null, null);
        progress.enableVibration(false);
        nm.createNotificationChannel(progress);

        nm.createNotificationChannel(makeSoundChannel(
                ctx, CH_COMPLETE, "Download Complete", R.raw.dl_complete, audioAttrs));
        nm.createNotificationChannel(makeSoundChannel(
                ctx, CH_ERROR, "Download Error / Retry", R.raw.dl_error, audioAttrs));
        nm.createNotificationChannel(makeSoundChannel(
                ctx, CH_FAILED, "Download Failed", R.raw.dl_failed, audioAttrs));

        channelsReady = true;
    }

    private static NotificationChannel makeSoundChannel(
            Context ctx, String id, String name, int rawResId, AudioAttributes attrs) {
        NotificationChannel ch = new NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT);
        Uri soundUri = Uri.parse(ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + ctx.getPackageName() + "/" + rawResId);
        ch.setSound(soundUri, attrs);
        ch.enableVibration(true);
        return ch;
    }

    private static PendingIntent openAppIntent(Context ctx, int reqCode) {
        Intent i = new Intent(ctx, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getActivity(ctx, reqCode, i, flags);
    }

    public static void notifyProgress(Context ctx, int id, String fileName, int pct, String speedText, boolean hideLockScreen) {
        if (ctx == null) return;
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, CH_PROGRESS)
                    .setSmallIcon(R.drawable.ic_download)
                    .setContentTitle(fileName == null ? "Downloading..." : fileName)
                    .setContentText(speedText == null ? (pct + "%") : speedText)
                    .setColor(Color.parseColor("#38BDF8"))
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setProgress(100, Math.max(0, Math.min(100, pct)), pct <= 0)
                    .setContentIntent(openAppIntent(ctx, id))
                    .setVisibility(hideLockScreen ? NotificationCompat.VISIBILITY_SECRET : NotificationCompat.VISIBILITY_PUBLIC);
            nm.notify(id, b.build());
        } catch (SecurityException ignored) {
            // POST_NOTIFICATIONS not granted on Android 13+
        }
    }

    public static void notifyState(Context ctx, int id, String fileName, String message, String channelId, int accentHex, boolean hideLockScreen) {
        if (ctx == null) return;
        ensureChannels(ctx);
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        try {
            NotificationCompat.Builder b = new NotificationCompat.Builder(ctx, channelId)
                    .setSmallIcon(R.drawable.ic_download)
                    .setContentTitle(fileName == null ? "BrowseZ Download" : fileName)
                    .setContentText(message == null ? "" : message)
                    .setColor(accentHex)
                    .setAutoCancel(true)
                    .setOngoing(false)
                    .setContentIntent(openAppIntent(ctx, id))
                    .setVisibility(hideLockScreen ? NotificationCompat.VISIBILITY_SECRET : NotificationCompat.VISIBILITY_PUBLIC);
            Notification n = b.build();
            nm.notify(id, n);
        } catch (SecurityException ignored) {}
    }

    public static void notifyComplete(Context ctx, int id, String fileName, String sizeText, boolean hideLockScreen) {
        notifyState(ctx, id, fileName, "Completed • " + sizeText, CH_COMPLETE, Color.parseColor("#10B981"), hideLockScreen);
    }

    public static void notifyError(Context ctx, int id, String fileName, String reason, boolean hideLockScreen) {
        notifyState(ctx, id, fileName, "Retrying • " + reason, CH_ERROR, Color.parseColor("#F59E0B"), hideLockScreen);
    }

    public static void notifyFailed(Context ctx, int id, String fileName, String reason, boolean hideLockScreen) {
        notifyState(ctx, id, fileName, "Failed • " + reason, CH_FAILED, Color.parseColor("#F43F5E"), hideLockScreen);
    }

    public static void cancel(Context ctx, int id) {
        if (ctx == null) return;
        NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(id);
    }
}
