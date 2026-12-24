package com.browsez.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class Prefs {

    private static final String PREF_NAME = "browsez_prefs_v2";

    public static final String KEY_THEME = "theme";
    public static final String KEY_ACCENT = "accent";
    public static final String KEY_PERF = "perf_tier";
    public static final String KEY_SEARCH = "search_engine";
    public static final String KEY_BLOCK_3P_COOKIES = "block_3p_cookies";
    public static final String KEY_DNT = "send_dnt";
    public static final String KEY_PAUSE_HISTORY = "pause_history";
    public static final String KEY_FLAG_SECURE = "flag_secure";
    public static final String KEY_LOCK_ENABLED = "lock_enabled";
    public static final String KEY_LOCK_BIO = "lock_bio";
    public static final String KEY_LOCK_DELAY_SEC = "lock_delay_sec";
    public static final String KEY_PIN_SALT = "pin_salt";
    public static final String KEY_PIN_HASH = "pin_hash";
    public static final String KEY_BLOCKED_TOTAL = "blocked_total";
    public static final String KEY_BLOCKED_TODAY = "blocked_today";
    public static final String KEY_BLOCKED_DAY = "blocked_day";
    public static final String KEY_DESKTOP_DEFAULT = "desktop_default";
    public static final String KEY_ANIM_SPEED = "anim_speed";
    public static final String KEY_DNS_PRESET = "dns_preset";
    public static final String KEY_CUSTOM_DNS = "custom_dns";
        public static final String KEY_PROXY_HOST = "proxy_host";
    public static final String KEY_PROXY_PORT = "proxy_port";

            
    // Clean UI & Reading
    public static final String KEY_BOTTOM_BAR = "bottom_bar";
    public static final String KEY_IMMERSIVE = "immersive_mode";
    public static final String KEY_NIGHT_TINT = "warm_night_tint";
    public static final String KEY_DARK_PAGES = "dark_pages";
    public static final String KEY_TEXT_ZOOM = "text_zoom";
    public static final String KEY_FORCE_ZOOM = "force_zoom";
    public static final String KEY_BG_PLAY = "background_play";
    public static final String KEY_AUTO_SLEEP = "auto_sleep_tabs";
    public static final String KEY_NO_IMAGES = "uc_no_images";
    public static final String KEY_EDGE_GESTURES = "uc_edge_gestures";

    // Privacy & Blockers
    public static final String KEY_AD_SHIELD = "ad_shield_enabled";
    public static final String KEY_BLOCK_COOKIES = "block_cookie_banners";
    public static final String KEY_BLOCK_REDIRECTS = "block_app_redirects";
    public static final String KEY_CLEAN_URLS = "clean_tracking_urls";
    public static final String KEY_SITE_OVERRIDES = "site_overrides_json";
    public static final String KEY_ELEMENT_RULES = "element_rules_json";

    // Download Manager
    public static final String KEY_DL_THREADS = "dl_threads";
    public static final String KEY_DL_AUTO_SORT = "dl_auto_sort";
    public static final String KEY_DL_WIFI_ONLY = "dl_wifi_only";
    public static final String KEY_DL_CHARGING_ONLY = "dl_charging_only";
        public static final String KEY_DL_HIDDEN_FOLDER = "dl_hidden_folder";
    public static final String KEY_DL_SPEED_LIMIT_KB = "dl_speed_limit_kb";
    public static final String KEY_DL_CLIPBOARD_GRAB = "dl_clipboard_grab";
    public static final String KEY_CUSTOM_DL_URI = "custom_dl_uri";
    public static final String KEY_CUSTOM_DL_LABEL = "custom_dl_label";

    public static final String[] ANIM_IDS = {"smooth", "fast", "off"};
    public static final String[] ANIM_LABELS = {"Smooth", "Fast", "Off"};

    public static final String[] PERF_IDS = {"auto", "lite", "balanced", "ultra"};
    public static final String[] PERF_LABELS = {"Auto", "Lite", "Balanced", "Ultra"};

    public static final String[] DNS_IDS = {"cloudflare", "adguard", "google", "quad9", "custom", "system"};
    public static final String[] DNS_LABELS = {
            "Cloudflare (1.1.1.1)",
            "AdGuard (94.140.14.14)",
            "Google (8.8.8.8)",
            "Quad9 (9.9.9.9)",
            "Custom DNS",
            "System Default"
    };

    public static final String[] THEMES = {"oled", "glass", "dim", "light"};
    public static final String[] THEME_LABELS = {"OLED Dark", "Liquid Glass", "Dim", "Light"};

    public static final String[] ACCENTS = {"cyan", "indigo", "emerald", "amber", "rose"};
    public static final String[] ACCENT_LABELS = {"Cyan", "Indigo", "Emerald", "Amber", "Rose"};

    public static final String[] PERF_TIERS = {"auto", "ultra", "balanced"};

    public static final String[] SEARCH_IDS = {"google", "ddg", "brave", "bing", "youtube", "wikipedia"};
    public static final String[] SEARCH_LABELS = {"Google", "DuckDuckGo", "Brave", "Bing", "YouTube", "Wikipedia"};

    public static final int[] LOCK_DELAYS = {0, 30, 60, 300, -1};
    public static final String[] LOCK_DELAY_LABELS = {"Immediately", "30 seconds", "1 minute", "5 minutes", "Manual only"};

    public static final class Palette {
        public final boolean isLight;
        public final int bg;
        public final int surface;
        public final int surfaceElevated;
        public final int sheetBg;
        public final int pillBg;
        public final int border;
        public final int textPrimary;
        public final int textSecondary;
        public final int accent;
        public final int accentEnd;
        public final int accentSoft;
        public final int ok;
        public final int warn;
        public final int danger;
        public final int burnAccent;

        public Palette(boolean isLight, int bg, int surface, int surfaceElevated, int sheetBg,
                       int pillBg, int border, int textPrimary, int textSecondary,
                       int accent, int accentEnd, int accentSoft) {
            this.isLight = isLight;
            this.bg = bg;
            this.surface = surface;
            this.surfaceElevated = surfaceElevated;
            this.sheetBg = sheetBg;
            this.pillBg = pillBg;
            this.border = border;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
            this.accent = accent;
            this.accentEnd = accentEnd;
            this.accentSoft = accentSoft;
            this.ok = isLight ? Color.parseColor("#059669") : Color.parseColor("#10B981");
            this.warn = isLight ? Color.parseColor("#D97706") : Color.parseColor("#F59E0B");
            this.danger = isLight ? Color.parseColor("#DC2626") : Color.parseColor("#F43F5E");
            this.burnAccent = Color.parseColor("#F97316");
        }
    }

    private final SharedPreferences sp;

    public Prefs(Context ctx) {
        this.sp = ctx.getApplicationContext().getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    public String getTheme() { return sp.getString(KEY_THEME, "oled"); }
    public void setTheme(String v) { sp.edit().putString(KEY_THEME, v == null ? "oled" : v).apply(); }

    public String getAccent() { return sp.getString(KEY_ACCENT, "cyan"); }
    public void setAccent(String v) { sp.edit().putString(KEY_ACCENT, v == null ? "cyan" : v).apply(); }

    public String getPerfTier() { return sp.getString(KEY_PERF, "auto"); }
    public void setPerfTier(String v) { sp.edit().putString(KEY_PERF, v == null ? "auto" : v).apply(); }

    public String getSearchEngine() { return sp.getString(KEY_SEARCH, "google"); }
    public void setSearchEngine(String v) { sp.edit().putString(KEY_SEARCH, v == null ? "google" : v).apply(); }

    // UC Heavy Engine Toggles
    public boolean isNoImagesMode() { return sp.getBoolean(KEY_NO_IMAGES, false); }
    public void setNoImagesMode(boolean v) { sp.edit().putBoolean(KEY_NO_IMAGES, v).apply(); }


    public boolean isEdgeGestures() { return sp.getBoolean(KEY_EDGE_GESTURES, true); }
    public void setEdgeGestures(boolean v) { sp.edit().putBoolean(KEY_EDGE_GESTURES, v).apply(); }

    // Layout & Reading
    public boolean isBottomBar() { return sp.getBoolean(KEY_BOTTOM_BAR, true); }
    public void setBottomBar(boolean v) { sp.edit().putBoolean(KEY_BOTTOM_BAR, v).apply(); }

    public boolean isImmersiveMode() { return sp.getBoolean(KEY_IMMERSIVE, false); }
    public void setImmersiveMode(boolean v) { sp.edit().putBoolean(KEY_IMMERSIVE, v).apply(); }

    public boolean isWarmNightTint() { return sp.getBoolean(KEY_NIGHT_TINT, false); }
    public void setWarmNightTint(boolean v) { sp.edit().putBoolean(KEY_NIGHT_TINT, v).apply(); }

    public boolean isDarkPages() { return sp.getBoolean(KEY_DARK_PAGES, false); }
    public void setDarkPages(boolean v) { sp.edit().putBoolean(KEY_DARK_PAGES, v).apply(); }

    public int getTextZoom() {
        int z = sp.getInt(KEY_TEXT_ZOOM, 100);
        return Math.max(80, Math.min(150, z));
    }
    public void setTextZoom(int z) {
        sp.edit().putInt(KEY_TEXT_ZOOM, Math.max(80, Math.min(150, z))).apply();
    }

    public boolean isForceZoom() { return sp.getBoolean(KEY_FORCE_ZOOM, true); }
    public void setForceZoom(boolean v) { sp.edit().putBoolean(KEY_FORCE_ZOOM, v).apply(); }

    public boolean isBackgroundPlay() { return sp.getBoolean(KEY_BG_PLAY, true); }
    public void setBackgroundPlay(boolean v) { sp.edit().putBoolean(KEY_BG_PLAY, v).apply(); }

    public boolean isAutoSleepTabs() { return sp.getBoolean(KEY_AUTO_SLEEP, true); }
    public void setAutoSleepTabs(boolean v) { sp.edit().putBoolean(KEY_AUTO_SLEEP, v).apply(); }

    // Privacy
    public boolean isBlock3pCookies() { return sp.getBoolean(KEY_BLOCK_3P_COOKIES, true); }
    public void setBlock3pCookies(boolean v) { sp.edit().putBoolean(KEY_BLOCK_3P_COOKIES, v).apply(); }

    public boolean isAdBlockEnabled() { return sp.getBoolean(KEY_AD_SHIELD, true); }
    public void setAdBlockEnabled(boolean v) { sp.edit().putBoolean(KEY_AD_SHIELD, v).apply(); }

    public boolean isBlockCookieBanners() { return sp.getBoolean(KEY_BLOCK_COOKIES, true); }
    public void setBlockCookieBanners(boolean v) { sp.edit().putBoolean(KEY_BLOCK_COOKIES, v).apply(); }

    public boolean isBlockAppRedirects() { return sp.getBoolean(KEY_BLOCK_REDIRECTS, true); }
    public void setBlockAppRedirects(boolean v) { sp.edit().putBoolean(KEY_BLOCK_REDIRECTS, v).apply(); }

    public boolean isCleanTrackingUrls() { return sp.getBoolean(KEY_CLEAN_URLS, true); }
    public void setCleanTrackingUrls(boolean v) { sp.edit().putBoolean(KEY_CLEAN_URLS, v).apply(); }

    public boolean isSendDnt() { return sp.getBoolean(KEY_DNT, true); }
    public void setSendDnt(boolean v) { sp.edit().putBoolean(KEY_DNT, v).apply(); }

    public boolean isPauseHistory() { return sp.getBoolean(KEY_PAUSE_HISTORY, false); }
    public void setPauseHistory(boolean v) { sp.edit().putBoolean(KEY_PAUSE_HISTORY, v).apply(); }

    public boolean isFlagSecure() { return sp.getBoolean(KEY_FLAG_SECURE, false); }
    public void setFlagSecure(boolean v) { sp.edit().putBoolean(KEY_FLAG_SECURE, v).apply(); }

    public boolean isDesktopDefault() { return sp.getBoolean(KEY_DESKTOP_DEFAULT, false); }
    public void setDesktopDefault(boolean v) { sp.edit().putBoolean(KEY_DESKTOP_DEFAULT, v).apply(); }

    // Per-site flags (dark, js, desktop)
    public Boolean getSiteFlag(String host, String key) {
        if (host == null || host.isEmpty()) return null;
        try {
            JSONObject root = new JSONObject(sp.getString(KEY_SITE_OVERRIDES, "{}"));
            JSONObject site = root.optJSONObject(host.toLowerCase(Locale.US));
            if (site != null && site.has(key)) return site.getBoolean(key);
        } catch (Exception ignored) { }
        return null;
    }

    public void setSiteFlag(String host, String key, boolean val) {
        if (host == null || host.isEmpty()) return;
        try {
            JSONObject root = new JSONObject(sp.getString(KEY_SITE_OVERRIDES, "{}"));
            String h = host.toLowerCase(Locale.US);
            JSONObject site = root.optJSONObject(h);
            if (site == null) site = new JSONObject();
            site.put(key, val);
            root.put(h, site);
            sp.edit().putString(KEY_SITE_OVERRIDES, root.toString()).apply();
        } catch (Exception ignored) { }
    }

    // Element Blocker per-site CSS selectors
    public List<String> getElementHideRules(String host) {
        List<String> out = new ArrayList<>();
        if (host == null || host.isEmpty()) return out;
        try {
            JSONObject root = new JSONObject(sp.getString(KEY_ELEMENT_RULES, "{}"));
            JSONArray arr = root.optJSONArray(host.toLowerCase(Locale.US));
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "").trim();
                    if (!s.isEmpty()) out.add(s);
                }
            }
        } catch (Exception ignored) { }
        return out;
    }

    public void addElementHideRule(String host, String selector) {
        if (host == null || host.isEmpty() || selector == null || selector.trim().isEmpty()) return;
        try {
            JSONObject root = new JSONObject(sp.getString(KEY_ELEMENT_RULES, "{}"));
            String h = host.toLowerCase(Locale.US);
            JSONArray arr = root.optJSONArray(h);
            if (arr == null) arr = new JSONArray();
            String clean = selector.trim();
            for (int i = 0; i < arr.length(); i++) {
                if (clean.equals(arr.optString(i))) return;
            }
            arr.put(clean);
            root.put(h, arr);
            sp.edit().putString(KEY_ELEMENT_RULES, root.toString()).apply();
        } catch (Exception ignored) { }
    }

    public void clearElementHideRules(String host) {
        if (host == null || host.isEmpty()) return;
        try {
            JSONObject root = new JSONObject(sp.getString(KEY_ELEMENT_RULES, "{}"));
            root.remove(host.toLowerCase(Locale.US));
            sp.edit().putString(KEY_ELEMENT_RULES, root.toString()).apply();
        } catch (Exception ignored) { }
    }

    // App Lock (Salted SHA-256)
    public boolean isLockEnabled() { return sp.getBoolean(KEY_LOCK_ENABLED, false) && hasPin(); }
    public void setLockEnabled(boolean v) { sp.edit().putBoolean(KEY_LOCK_ENABLED, v).apply(); }

    public boolean isLockBioEnabled() { return sp.getBoolean(KEY_LOCK_BIO, true); }
    public void setLockBioEnabled(boolean v) { sp.edit().putBoolean(KEY_LOCK_BIO, v).apply(); }

    public int getLockDelaySec() { return sp.getInt(KEY_LOCK_DELAY_SEC, 0); }
    public void setLockDelaySec(int sec) { sp.edit().putInt(KEY_LOCK_DELAY_SEC, sec).apply(); }

    public boolean hasPin() {
        String h = sp.getString(KEY_PIN_HASH, "");
        String s = sp.getString(KEY_PIN_SALT, "");
        return h != null && !h.isEmpty() && s != null && !s.isEmpty();
    }

    public void setPin(String pin) {
        byte[] saltBytes = new byte[16];
        new SecureRandom().nextBytes(saltBytes);
        String salt = toHex(saltBytes);
        String hash = sha256(salt + ":" + pin);
        sp.edit().putString(KEY_PIN_SALT, salt).putString(KEY_PIN_HASH, hash).apply();
    }

    public void clearPin() {
        sp.edit().remove(KEY_PIN_SALT).remove(KEY_PIN_HASH).putBoolean(KEY_LOCK_ENABLED, false).apply();
    }

    public boolean verifyPin(String pin) {
        if (pin == null || !hasPin()) return false;
        String salt = sp.getString(KEY_PIN_SALT, "");
        String expected = sp.getString(KEY_PIN_HASH, "");
        return constantTimeEquals(expected, sha256(salt + ":" + pin));
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.length() != b.length()) return false;
        int diff = 0;
        for (int i = 0; i < a.length(); i++) diff |= a.charAt(i) ^ b.charAt(i);
        return diff == 0;
    }

    private static String sha256(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return toHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return "";
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        return sb.toString();
    }

    public long getBlockedTotal() { return sp.getLong(KEY_BLOCKED_TOTAL, 0L); }

    public int getBlockedToday() {
        long day = System.currentTimeMillis() / 86_400_000L;
        if (sp.getLong(KEY_BLOCKED_DAY, -1L) != day) return 0;
        return sp.getInt(KEY_BLOCKED_TODAY, 0);
    }

    public void addBlockedCount(int delta) {
        if (delta <= 0) return;
        long day = System.currentTimeMillis() / 86_400_000L;
        long savedDay = sp.getLong(KEY_BLOCKED_DAY, -1L);
        int today = savedDay == day ? sp.getInt(KEY_BLOCKED_TODAY, 0) : 0;
        long total = sp.getLong(KEY_BLOCKED_TOTAL, 0L);
        sp.edit()
                .putLong(KEY_BLOCKED_DAY, day)
                .putInt(KEY_BLOCKED_TODAY, today + delta)
                .putLong(KEY_BLOCKED_TOTAL, total + delta)
                .apply();
    }

    public void resetBlockedStats() {
        sp.edit().putInt(KEY_BLOCKED_TODAY, 0).putLong(KEY_BLOCKED_TOTAL, 0L).apply();
    }

    // Search with instant engine shortcuts (g / d / y / w / b)
    public String buildSearchUrl(String rawQuery) {
        String q = rawQuery == null ? "" : rawQuery.trim();
        String engine = getSearchEngine();
        if (q.length() > 2 && q.charAt(1) == ' ') {
            char prefix = Character.toLowerCase(q.charAt(0));
            String rest = q.substring(2).trim();
            if (!rest.isEmpty()) {
                if (prefix == 'g') return "https://www.google.com/search?q=" + encode(rest);
                if (prefix == 'd') return "https://duckduckgo.com/?q=" + encode(rest);
                if (prefix == 'y') return "https://m.youtube.com/results?search_query=" + encode(rest);
                if (prefix == 'w') return "https://en.m.wikipedia.org/w/index.php?search=" + encode(rest);
                if (prefix == 'b') return "https://search.brave.com/search?q=" + encode(rest);
            }
        }
        String enc = encode(q);
        if ("ddg".equals(engine)) return "https://duckduckgo.com/?q=" + enc;
        if ("youtube".equals(engine)) return "https://m.youtube.com/results?search_query=" + enc;
        if ("wikipedia".equals(engine)) return "https://en.m.wikipedia.org/w/index.php?search=" + enc;
        if ("brave".equals(engine)) return "https://search.brave.com/search?q=" + enc;
        if ("bing".equals(engine)) return "https://www.bing.com/search?q=" + enc;
        return "https://www.google.com/search?q=" + enc;
    }

    private static String encode(String s) {
        try {
            return java.net.URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s.replace(" ", "%20");
        }
    }

    // Figma 2026 Semantic Color Tokens
    public Palette getPalette(boolean burnMode) {
        String t = getTheme();
        int accent;
        int accentEnd;
        if (burnMode) {
            accent = Color.parseColor("#F97316");
            accentEnd = Color.parseColor("#EF4444");
        } else {
            String a = getAccent();
            if ("indigo".equals(a)) {
                accent = Color.parseColor("#6366F1");
                accentEnd = Color.parseColor("#8B5CF6");
            } else if ("emerald".equals(a)) {
                accent = Color.parseColor("#10B981");
                accentEnd = Color.parseColor("#06B6D4");
            } else if ("amber".equals(a)) {
                accent = Color.parseColor("#F59E0B");
                accentEnd = Color.parseColor("#F97316");
            } else if ("rose".equals(a)) {
                accent = Color.parseColor("#F43F5E");
                accentEnd = Color.parseColor("#EC4899");
            } else {
                accent = Color.parseColor("#22D3EE");
                accentEnd = Color.parseColor("#38BDF8");
            }
        }
        int accentSoft = Color.argb(34, Color.red(accent), Color.green(accent), Color.blue(accent));

        if ("light".equals(t) && !burnMode) {
            return new Palette(true,
                    Color.parseColor("#F6F7FA"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#ECEFF5"),
                    Color.parseColor("#FFFFFF"),
                    Color.parseColor("#F4FFFFFF"),
                    Color.parseColor("#180F172A"),
                    Color.parseColor("#0F172A"),
                    Color.parseColor("#64748B"),
                    accent, accentEnd,
                    Color.argb(26, Color.red(accent), Color.green(accent), Color.blue(accent)));
        }
        if ("dim".equals(t)) {
            return new Palette(false,
                    Color.parseColor("#11151E"),
                    Color.parseColor("#181E2B"),
                    Color.parseColor("#202838"),
                    Color.parseColor("#151B27"),
                    Color.parseColor("#EE19202E"),
                    Color.parseColor("#18FFFFFF"),
                    Color.parseColor("#F1F5F9"),
                    Color.parseColor("#94A3B8"),
                    accent, accentEnd, accentSoft);
        }
        if ("glass".equals(t)) {
            return new Palette(false,
                    burnMode ? Color.parseColor("#0E0906") : Color.parseColor("#090C12"),
                    burnMode ? Color.parseColor("#1A110C") : Color.parseColor("#121722"),
                    burnMode ? Color.parseColor("#241811") : Color.parseColor("#1A2130"),
                    burnMode ? Color.parseColor("#120C09") : Color.parseColor("#0E131D"),
                    burnMode ? Color.parseColor("#F01A110C") : Color.parseColor("#EE131926"),
                    Color.parseColor("#1AFFFFFF"),
                    Color.parseColor("#F8FAFC"),
                    Color.parseColor("#94A3B8"),
                    accent, accentEnd, accentSoft);
        }
        // Default: oled (ultra-clean Figma pure dark)
        return new Palette(false,
                burnMode ? Color.parseColor("#0A0604") : Color.parseColor("#050608"),
                burnMode ? Color.parseColor("#140D09") : Color.parseColor("#0F1117"),
                burnMode ? Color.parseColor("#1E140E") : Color.parseColor("#171A23"),
                burnMode ? Color.parseColor("#100A07") : Color.parseColor("#0C0E13"),
                burnMode ? Color.parseColor("#F2170F0A") : Color.parseColor("#F211141C"),
                Color.parseColor("#16FFFFFF"),
                Color.parseColor("#F8FAFC"),
                Color.parseColor("#8B95A5"),
                accent, accentEnd, accentSoft);
    }

    public static String searchLabel(String id) {
        for (int i = 0; i < SEARCH_IDS.length; i++) {
            if (SEARCH_IDS[i].equals(id)) return SEARCH_LABELS[i];
        }
        return SEARCH_LABELS[0];
    }

    public static String delayLabel(int sec) {
        for (int i = 0; i < LOCK_DELAYS.length; i++) {
            if (LOCK_DELAYS[i] == sec) return LOCK_DELAY_LABELS[i];
        }
        return LOCK_DELAY_LABELS[0];
    }

    public static int accentColorFor(String id) {
        if ("indigo".equals(id)) return Color.parseColor("#6366F1");
        if ("emerald".equals(id)) return Color.parseColor("#10B981");
        if ("amber".equals(id)) return Color.parseColor("#F59E0B");
        if ("rose".equals(id)) return Color.parseColor("#F43F5E");
        return Color.parseColor("#22D3EE");
    }

    // Motion, DNS & Proxy
    public String getAnimSpeed() { return sp.getString(KEY_ANIM_SPEED, "smooth"); }
    public void setAnimSpeed(String v) { sp.edit().putString(KEY_ANIM_SPEED, v == null ? "smooth" : v).apply(); }

    public String getDnsPreset() { return sp.getString(KEY_DNS_PRESET, "cloudflare"); }
    public void setDnsPreset(String v) { sp.edit().putString(KEY_DNS_PRESET, v == null ? "cloudflare" : v).apply(); }

    public String getCustomDns() { return sp.getString(KEY_CUSTOM_DNS, ""); }
    public void setCustomDns(String v) { sp.edit().putString(KEY_CUSTOM_DNS, v == null ? "" : v.trim()).apply(); }

    public String resolveEffectiveDnsIp() {
        String p = getDnsPreset();
        if ("cloudflare".equals(p)) return "1.1.1.1, 1.0.0.1";
        if ("adguard".equals(p)) return "94.140.14.14, 94.140.15.15";
        if ("google".equals(p)) return "8.8.8.8, 8.8.4.4";
        if ("quad9".equals(p)) return "9.9.9.9, 149.112.112.112";
        if ("custom".equals(p)) return getCustomDns();
        return "";
    }


    public String getProxyHost() { return sp.getString(KEY_PROXY_HOST, ""); }
    public int getProxyPort() { return sp.getInt(KEY_PROXY_PORT, 0); }
    public void setProxy(String host, int port) {
        sp.edit()
                .putString(KEY_PROXY_HOST, host == null ? "" : host.trim())
                .putInt(KEY_PROXY_PORT, Math.max(0, Math.min(65535, port)))
                .apply();
    }

    // Download Manager Preferences (1 / 4 / 8 / 16 threads)
    public int getDownloadThreads() {
        int n = sp.getInt(KEY_DL_THREADS, 8);
        return (n == 1 || n == 4 || n == 8 || n == 16 || n == 32) ? n : 8;
    }
    public void setDownloadThreads(int n) {
        int safe = (n == 1 || n == 4 || n == 8 || n == 16 || n == 32) ? n : 8;
        sp.edit().putInt(KEY_DL_THREADS, safe).apply();
    }

    public boolean isDownloadAutoSort() { return sp.getBoolean(KEY_DL_AUTO_SORT, true); }
    public void setDownloadAutoSort(boolean v) { sp.edit().putBoolean(KEY_DL_AUTO_SORT, v).apply(); }

    public boolean isDownloadWifiOnly() { return sp.getBoolean(KEY_DL_WIFI_ONLY, false); }
    public void setDownloadWifiOnly(boolean v) { sp.edit().putBoolean(KEY_DL_WIFI_ONLY, v).apply(); }

    public boolean isDownloadChargingOnly() { return sp.getBoolean(KEY_DL_CHARGING_ONLY, false); }
    public void setDownloadChargingOnly(boolean v) { sp.edit().putBoolean(KEY_DL_CHARGING_ONLY, v).apply(); }


    public boolean isHiddenDownloadFolder() { return sp.getBoolean(KEY_DL_HIDDEN_FOLDER, false); }
    public void setHiddenDownloadFolder(boolean v) { sp.edit().putBoolean(KEY_DL_HIDDEN_FOLDER, v).apply(); }

    public int getSpeedLimitKbps() { return sp.getInt(KEY_DL_SPEED_LIMIT_KB, 0); }
    public void setSpeedLimitKbps(int kb) { sp.edit().putInt(KEY_DL_SPEED_LIMIT_KB, Math.max(0, kb)).apply(); }

    public boolean isClipboardAutoGrab() { return sp.getBoolean(KEY_DL_CLIPBOARD_GRAB, true); }
    public void setClipboardAutoGrab(boolean v) { sp.edit().putBoolean(KEY_DL_CLIPBOARD_GRAB, v).apply(); }

    public String getCustomDownloadUri() { return sp.getString(KEY_CUSTOM_DL_URI, ""); }
    public String getCustomDownloadLabel() {
        if (isHiddenDownloadFolder()) return "Hidden Vault (.nomedia)";
        String l = sp.getString(KEY_CUSTOM_DL_LABEL, "");
        return l.isEmpty() ? "Default (BrowseZ folder)" : l;
    }
    public void setCustomDownloadFolder(String uriStr, String label) {
        sp.edit()
                .putString(KEY_CUSTOM_DL_URI, uriStr == null ? "" : uriStr)
                .putString(KEY_CUSTOM_DL_LABEL, label == null ? "" : label)
                .apply();
    }
    public void clearCustomDownloadFolder() {
        sp.edit().remove(KEY_CUSTOM_DL_URI).remove(KEY_CUSTOM_DL_LABEL).apply();
    }


    // Single-file Backup & Restore (excludes PIN secrets)
    public String exportBackupJson(BrowserStore store) {
        try {
            JSONObject o = new JSONObject();
            o.put("app", "BrowseZ");
            o.put("version", "3.7.0");
            o.put("theme", getTheme());
            o.put("accent", getAccent());
            o.put("search", getSearchEngine());
            o.put("bottom_bar", isBottomBar());
            o.put("no_images", isNoImagesMode());
            o.put("dark_pages", isDarkPages());
            o.put("night_tint", isWarmNightTint());
            o.put("text_zoom", getTextZoom());
            o.put("dns_preset", getDnsPreset());
            o.put("custom_dns", getCustomDns());
            o.put("dl_threads", getDownloadThreads());
            o.put("dl_wifi_only", isDownloadWifiOnly());
            o.put("dl_hidden", isHiddenDownloadFolder());
            if (store != null) {
                JSONArray bm = new JSONArray();
                for (BrowserStore.Entry e : store.getBookmarks()) bm.put(e.toJson());
                o.put("bookmarks", bm);
                JSONArray sd = new JSONArray();
                for (BrowserStore.Entry e : store.getSpeedDial()) sd.put(e.toJson());
                o.put("favorites", sd);
            }
            return o.toString(2);
        } catch (Exception e) {
            return "{}";
        }
    }

    public boolean importBackupJson(String json, BrowserStore store) {
        if (json == null || json.trim().isEmpty()) return false;
        try {
            JSONObject o = new JSONObject(json);
            if (!"BrowseZ".equals(o.optString("app"))) return false;
            setTheme(o.optString("theme", getTheme()));
            setAccent(o.optString("accent", getAccent()));
            setSearchEngine(o.optString("search", getSearchEngine()));
            setBottomBar(o.optBoolean("bottom_bar", isBottomBar()));
            setNoImagesMode(o.optBoolean("no_images", isNoImagesMode()));
            setDarkPages(o.optBoolean("dark_pages", isDarkPages()));
            setWarmNightTint(o.optBoolean("night_tint", isWarmNightTint()));
            setTextZoom(o.optInt("text_zoom", getTextZoom()));
            setDnsPreset(o.optString("dns_preset", getDnsPreset()));
            setCustomDns(o.optString("custom_dns", getCustomDns()));
            setDownloadThreads(o.optInt("dl_threads", getDownloadThreads()));
            setDownloadWifiOnly(o.optBoolean("dl_wifi_only", isDownloadWifiOnly()));
            setHiddenDownloadFolder(o.optBoolean("dl_hidden", isHiddenDownloadFolder()));
            if (store != null) {
                if (o.has("bookmarks")) {
                    JSONArray bm = o.getJSONArray("bookmarks");
                    for (int i = 0; i < bm.length(); i++) {
                        BrowserStore.Entry e = BrowserStore.Entry.fromJson(bm.getJSONObject(i));
                        if (!store.isBookmarked(e.url)) store.toggleBookmark(e.title, e.url);
                    }
                }
                if (o.has("favorites")) {
                    JSONArray sd = o.getJSONArray("favorites");
                    for (int i = 0; i < sd.length(); i++) {
                        BrowserStore.Entry e = BrowserStore.Entry.fromJson(sd.getJSONObject(i));
                        if (e.url != null && !e.url.isEmpty()) store.addSpeedDial(e.title, e.url);
                    }
                }
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // v3.6.0 Per-site JavaScript, Force Context Menu, and Remember Tabs
    private static final String KEY_JS_DISABLED_HOSTS = "js_disabled_hosts";
    private static final String KEY_FORCE_CTX_HOSTS = "force_ctx_hosts";
    private static final String KEY_SAVED_SESSION_TABS = "saved_session_tabs_json";

    public boolean isJsEnabledForHost(String host) {
        if (host == null || host.isEmpty()) return true;
        java.util.Set<String> s = sp.getStringSet(KEY_JS_DISABLED_HOSTS, null);
        return s == null || !s.contains(host.toLowerCase(java.util.Locale.US));
    }

    public void setJsEnabledForHost(String host, boolean enabled) {
        if (host == null || host.isEmpty()) return;
        String h = host.toLowerCase(java.util.Locale.US);
        java.util.Set<String> prev = sp.getStringSet(KEY_JS_DISABLED_HOSTS, null);
        java.util.Set<String> next = prev == null ? new java.util.HashSet<>() : new java.util.HashSet<>(prev);
        if (enabled) next.remove(h);
        else next.add(h);
        sp.edit().putStringSet(KEY_JS_DISABLED_HOSTS, next).apply();
    }

    public java.util.Set<String> getJsDisabledHosts() {
        java.util.Set<String> prev = sp.getStringSet(KEY_JS_DISABLED_HOSTS, null);
        return prev == null ? new java.util.HashSet<>() : new java.util.HashSet<>(prev);
    }

    public boolean isForceContextMenu(String host) {
        if (host == null || host.isEmpty()) return false;
        java.util.Set<String> s = sp.getStringSet(KEY_FORCE_CTX_HOSTS, null);
        return s != null && s.contains(host.toLowerCase(java.util.Locale.US));
    }

    public void setForceContextMenu(String host, boolean force) {
        if (host == null || host.isEmpty()) return;
        String h = host.toLowerCase(java.util.Locale.US);
        java.util.Set<String> prev = sp.getStringSet(KEY_FORCE_CTX_HOSTS, null);
        java.util.Set<String> next = prev == null ? new java.util.HashSet<>() : new java.util.HashSet<>(prev);
        if (force) next.add(h);
        else next.remove(h);
        sp.edit().putStringSet(KEY_FORCE_CTX_HOSTS, next).apply();
    }

    public java.util.Set<String> getForceContextHosts() {
        java.util.Set<String> prev = sp.getStringSet(KEY_FORCE_CTX_HOSTS, null);
        return prev == null ? new java.util.HashSet<>() : new java.util.HashSet<>(prev);
    }

    public void saveSessionTabs(java.util.List<String> urls) {
        org.json.JSONArray arr = new org.json.JSONArray();
        if (urls != null) {
            for (String u : urls) {
                if (u != null && (u.startsWith("http://") || u.startsWith("https://"))) arr.put(u);
            }
        }
        sp.edit().putString(KEY_SAVED_SESSION_TABS, arr.toString()).apply();
    }

    public java.util.List<String> consumeSavedSessionTabs() {
        java.util.List<String> out = new java.util.ArrayList<>();
        String raw = sp.getString(KEY_SAVED_SESSION_TABS, "");
        if (raw == null || raw.isEmpty()) return out;
        sp.edit().remove(KEY_SAVED_SESSION_TABS).apply();
        try {
            org.json.JSONArray arr = new org.json.JSONArray(raw);
            for (int i = 0; i < arr.length() && i < 12; i++) {
                String u = arr.optString(i, "");
                if (u.startsWith("http://") || u.startsWith("https://")) out.add(u);
            }
        } catch (Exception ignored) { }
        return out;
    }


    // v3.7.0 Image/Popunder Redirect Block, External App Permission Guard & Top 10 Filter Lists
    public static final String KEY_BLOCK_IMG_POPUPS = "block_img_popups";
    public static final String KEY_ASK_EXTERNAL_APP = "ask_external_app";

    public boolean isBlockImgPopups() { return sp.getBoolean(KEY_BLOCK_IMG_POPUPS, true); }
    public void setBlockImgPopups(boolean v) { sp.edit().putBoolean(KEY_BLOCK_IMG_POPUPS, v).apply(); }

    public boolean isAskExternalApp() { return sp.getBoolean(KEY_ASK_EXTERNAL_APP, true); }
    public void setAskExternalApp(boolean v) { sp.edit().putBoolean(KEY_ASK_EXTERNAL_APP, v).apply(); }

    public boolean isAdListEnabled(String listId) {
        if (listId == null || listId.isEmpty()) return true;
        return sp.getBoolean("adlist_" + listId, true);
    }

    public void setAdListEnabled(String listId, boolean enabled) {
        if (listId == null || listId.isEmpty()) return;
        sp.edit().putBoolean("adlist_" + listId, enabled).apply();
    }
}
