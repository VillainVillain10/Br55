package com.browsez.browser;

import android.content.Context;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/**
 * Hardware-adaptive motion engine for BrowseZ v3.5.0.
 * Automatically adapts to DeviceOptimizer tier (Auto -> Lite / Balanced / Ultra),
 * Animation Speed setting (smooth / fast / off), and Android Reduce Motion.
 */
public final class MotionEngine {

    private static final DecelerateInterpolator DECEL = new DecelerateInterpolator(2.0f);
    private static final OvershootInterpolator SPRING = new OvershootInterpolator(1.14f);

    private MotionEngine() {}

    public static boolean isReduced(Context ctx, Prefs prefs) {
        if (ctx == null || prefs == null) return false;
        String speed = prefs.getAnimSpeed();
        if ("off".equals(speed)) return true;
        try {
            float scale = Settings.Global.getFloat(
                    ctx.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1.0f);
            return scale <= 0.05f;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static long duration(Context ctx, Prefs prefs, long baseMs) {
        if (isReduced(ctx, prefs)) return 0L;
        String tier = DeviceOptimizer.resolveEffectiveTier(ctx, prefs);
        float mult = 1.0f;
        if (DeviceOptimizer.TIER_LITE.equals(tier)) {
            mult = 0.45f;
        } else if (DeviceOptimizer.TIER_BALANCED.equals(tier)) {
            mult = 0.78f;
        }
        String speed = prefs != null ? prefs.getAnimSpeed() : "smooth";
        if ("fast".equals(speed)) mult *= 0.65f;
        return Math.max(60L, Math.round(baseMs * mult));
    }

    public static void animateSheetIn(View sheet, Context ctx, Prefs prefs) {
        if (sheet == null) return;
        long d = duration(ctx, prefs, 220L);
        if (d <= 0L) {
            sheet.setAlpha(1f);
            sheet.setTranslationY(0f);
            return;
        }
        sheet.setAlpha(0f);
        sheet.setTranslationY(UiDrawables.dp(ctx, 28));
        sheet.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(d)
                .setInterpolator(DECEL)
                .start();
    }

    public static void animatePopIn(View v, Context ctx, Prefs prefs) {
        if (v == null) return;
        long d = duration(ctx, prefs, 200L);
        if (d <= 0L) {
            v.setAlpha(1f);
            v.setScaleX(1f);
            v.setScaleY(1f);
            return;
        }
        String tier = DeviceOptimizer.resolveEffectiveTier(ctx, prefs);
        v.setAlpha(0f);
        v.setScaleX(0.88f);
        v.setScaleY(0.88f);
        v.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(d)
                .setInterpolator(DeviceOptimizer.TIER_ULTRA.equals(tier) ? SPRING : DECEL)
                .start();
    }

    public static void animatePress(View v, Context ctx, Prefs prefs) {
        if (v == null || isReduced(ctx, prefs)) return;
        String tier = DeviceOptimizer.resolveEffectiveTier(ctx, prefs);
        if (DeviceOptimizer.TIER_LITE.equals(tier)) return;
        long d = duration(ctx, prefs, 100L);
        v.animate().cancel();
        v.animate()
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(d)
                .setInterpolator(DECEL)
                .withEndAction(() -> v.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(d + 25L)
                        .setInterpolator(DECEL)
                        .start())
                .start();
    }

    public static void animateCrossfade(View v, Context ctx, Prefs prefs) {
        if (v == null) return;
        long d = duration(ctx, prefs, 150L);
        if (d <= 0L) {
            v.setAlpha(1f);
            return;
        }
        v.setAlpha(0.18f);
        v.animate().alpha(1f).setDuration(d).setInterpolator(DECEL).start();
    }
}
