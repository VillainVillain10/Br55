package com.browsez.browser;

import android.app.ActivityManager;
import android.content.Context;
import android.os.Build;
import android.os.PowerManager;

import java.util.Locale;

/**
 * Real-hardware Automatic Device Optimization engine for BrowseZ v3.5.0.
 * Inspects RAM, CPU cores, Low-RAM flag, Battery Saver, and Thermal Status (API 29+)
 * to automatically select and enforce Lite / Balanced / Ultra animation & WebView tiers.
 */
public final class DeviceOptimizer {

    public static final String TIER_AUTO = "auto";
    public static final String TIER_LITE = "lite";
    public static final String TIER_BALANCED = "balanced";
    public static final String TIER_ULTRA = "ultra";

    public static final class HardwareProfile {
        public final float totalRamGb;
        public final int cpuCores;
        public final boolean lowRamDevice;
        public final boolean powerSaveMode;
        public final int thermalStatus;
        public final String thermalLabel;
        public final String autoRecommendedTier;
        public final String effectiveTier;
        public final int maxLiveWebViews;
        public final boolean useFlatProgress;
        public final long progressFrameIntervalMs;

        public HardwareProfile(float totalRamGb, int cpuCores, boolean lowRamDevice,
                               boolean powerSaveMode, int thermalStatus, String thermalLabel,
                               String autoRecommendedTier, String effectiveTier) {
            this.totalRamGb = totalRamGb;
            this.cpuCores = cpuCores;
            this.lowRamDevice = lowRamDevice;
            this.powerSaveMode = powerSaveMode;
            this.thermalStatus = thermalStatus;
            this.thermalLabel = thermalLabel;
            this.autoRecommendedTier = autoRecommendedTier;
            this.effectiveTier = effectiveTier;

            if (TIER_LITE.equals(effectiveTier)) {
                this.maxLiveWebViews = 2;
                this.useFlatProgress = true;
                this.progressFrameIntervalMs = 33L;
            } else if (TIER_ULTRA.equals(effectiveTier)) {
                this.maxLiveWebViews = 6;
                this.useFlatProgress = false;
                this.progressFrameIntervalMs = 16L;
            } else {
                this.maxLiveWebViews = 4;
                this.useFlatProgress = false;
                this.progressFrameIntervalMs = 33L; // 30fps cool & smooth
            }
        }

        public String summaryLine() {
            String ramStr = totalRamGb > 0f
                    ? String.format(Locale.US, "%.1f GB RAM", totalRamGb)
                    : "RAM N/A";
            String base = ramStr + "  •  " + cpuCores + " Cores  •  Thermal: " + thermalLabel;
            if (powerSaveMode) base += "  •  Battery Saver";
            return base;
        }
    }

    private DeviceOptimizer() {}

    public static HardwareProfile inspect(Context ctx, Prefs prefs) {
        float ramGb = 4.0f;
        boolean lowRam = false;
        int cores = Math.max(2, Runtime.getRuntime().availableProcessors());
        boolean powerSave = false;
        int thermal = 0;
        String thermalLabel = "Cool";

        if (ctx != null) {
            try {
                ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
                if (am != null) {
                    ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                    am.getMemoryInfo(mi);
                    if (mi.totalMem > 0L) {
                        ramGb = mi.totalMem / (1024f * 1024f * 1024f);
                    }
                    lowRam = am.isLowRamDevice();
                }
            } catch (Exception ignored) { }

            try {
                PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    powerSave = pm.isPowerSaveMode();
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        thermal = pm.getCurrentThermalStatus();
                        if (thermal >= PowerManager.THERMAL_STATUS_SEVERE) {
                            thermalLabel = "Hot";
                        } else if (thermal >= PowerManager.THERMAL_STATUS_MODERATE) {
                            thermalLabel = "Warm";
                        } else if (thermal == PowerManager.THERMAL_STATUS_LIGHT) {
                            thermalLabel = "Mild";
                        } else {
                            thermalLabel = "Cool";
                        }
                    }
                }
            } catch (Exception ignored) { }
        }

        // Auto-classification based on real hardware + live thermal/battery headroom
        String autoTier;
        if (lowRam || powerSave || thermal >= 2 || ramGb <= 4.2f || cores <= 4) {
            autoTier = TIER_LITE;
        } else if (ramGb >= 7.5f && cores >= 8 && thermal == 0) {
            autoTier = TIER_ULTRA;
        } else {
            autoTier = TIER_BALANCED;
        }

        String selected = (prefs != null) ? prefs.getPerfTier() : TIER_AUTO;
        String effective;
        if (TIER_LITE.equals(selected) || TIER_BALANCED.equals(selected) || TIER_ULTRA.equals(selected)) {
            effective = selected;
        } else {
            effective = autoTier;
        }

        return new HardwareProfile(ramGb, cores, lowRam, powerSave, thermal, thermalLabel, autoTier, effective);
    }

    public static String resolveEffectiveTier(Context ctx, Prefs prefs) {
        return inspect(ctx, prefs).effectiveTier;
    }

    public static String tierLabel(String tier) {
        if (TIER_LITE.equals(tier)) return "Lite";
        if (TIER_ULTRA.equals(tier)) return "Ultra";
        if (TIER_BALANCED.equals(tier)) return "Balanced";
        return "Auto";
    }
}
