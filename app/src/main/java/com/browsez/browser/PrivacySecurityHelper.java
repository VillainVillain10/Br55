package com.browsez.browser;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLDecoder;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * Defense-in-depth security & privacy helper for BrowseZ v3.3.3.
 * Zero debug logging, zero device ID collection, strict SSRF/path/intent/DRM guards.
 */
public final class PrivacySecurityHelper {

    public static final String DNS_ADGUARD = "https://dns.adguard-dns.com/dns-query";
    public static final String DNS_CLOUDFLARE = "https://cloudflare-dns.com/dns-query";
    public static final String DNS_QUAD9 = "https://dns.quad9.net/dns-query";
    public static final String DNS_NEXTDNS = "https://dns.nextdns.io";
    public static final String DRM_BLOCK_MESSAGE = "Protected content, cannot download";

    private static final Set<String> TRACKING_PARAMS = new HashSet<>(Arrays.asList(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "fbclid", "gclid", "dclid", "msclkid", "yclid", "mc_cid", "mc_eid",
            "igshid", "si", "ref_src", "ref_url", "spm"
    ));

    private static final Set<String> SAFE_SCHEMES = new HashSet<>(Arrays.asList(
            "https", "http", "mailto", "tel"
    ));

    private static final Set<String> RESERVED_NAMES = new HashSet<>(Arrays.asList(
            "CON", "PRN", "AUX", "NUL",
            "COM1", "COM2", "COM3", "COM4", "COM5", "COM6", "COM7", "COM8", "COM9",
            "LPT1", "LPT2", "LPT3", "LPT4", "LPT5", "LPT6", "LPT7", "LPT8", "LPT9"
    ));

    private PrivacySecurityHelper() {}

    /** Strips CR/LF to prevent HTTP header injection. */
    public static String stripCrlf(String val) {
        if (val == null) return "";
        return val.replace("\r", "").replace("\n", "").trim();
    }

    /**
     * Fast UI-thread-safe URL syntax & literal private-IP check (zero DNS / zero NetworkOnMainThreadException).
     * Full DNS resolution check (isSafePublicUrl) runs on the background worker thread before connecting.
     */
    public static boolean isSafePublicUrlSyntax(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
        try {
            URL url = new URL(rawUrl.trim());
            String proto = url.getProtocol();
            if (!"https".equalsIgnoreCase(proto) && !"http".equalsIgnoreCase(proto)) return false;
            String host = url.getHost();
            if (host == null || host.isEmpty()) return false;
            String low = host.toLowerCase(Locale.US);
            if (low.startsWith("[") && low.endsWith("]")) low = low.substring(1, low.length() - 1);
            if ("localhost".equals(low) || low.endsWith(".localhost") || low.endsWith(".local")
                    || "::1".equals(low) || "0:0:0:0:0:0:0:1".equals(low)
                    || low.startsWith("fc") || low.startsWith("fd") || low.startsWith("fe80")) {
                return false;
            }
            if (low.startsWith("127.") || low.startsWith("10.") || low.startsWith("0.")
                    || low.startsWith("192.168.") || low.startsWith("169.254.")) {
                return false;
            }
            if (low.startsWith("172.")) {
                String[] parts = low.split("\\.");
                if (parts.length >= 2) {
                    try {
                        int b1 = Integer.parseInt(parts[1]);
                        if (b1 >= 16 && b1 <= 31) return false;
                    } catch (Exception ignored) { }
                }
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    /**
     * SEC-01 / SEC-02: Validates URL is http(s) and resolves only to public routable IPs
     * (blocks localhost, 127.0.0.1, ::1, 10.0.0.0/8, 172.16.0.0/12, 192.168.0.0/16, 169.254.0.0/16, fc00::/7).
     */
    public static boolean isSafePublicUrl(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return false;
        try {
            URL url = new URL(rawUrl.trim());
            String proto = url.getProtocol();
            if (!"https".equalsIgnoreCase(proto) && !"http".equalsIgnoreCase(proto)) return false;
            String host = url.getHost();
            if (host == null || host.isEmpty()) return false;
            String lowHost = host.toLowerCase(Locale.US);
            if ("localhost".equals(lowHost) || lowHost.endsWith(".localhost") || lowHost.endsWith(".local")) {
                return false;
            }
            InetAddress[] addrs = InetAddress.getAllByName(host);
            if (addrs == null || addrs.length == 0) return false;
            for (InetAddress addr : addrs) {
                if (isPrivateOrSpecialAddress(addr)) return false;
            }
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static boolean isPrivateOrSpecialAddress(InetAddress addr) {
        if (addr == null) return true;
        if (addr.isAnyLocalAddress()
                || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] b = addr.getAddress();
        if (b != null && b.length == 4) {
            int b0 = b[0] & 0xFF;
            int b1 = b[1] & 0xFF;
            if (b0 == 0 || b0 == 10 || b0 == 127) return true;
            if (b0 == 100 && (b1 >= 64 && b1 <= 127)) return true; // CGNAT 100.64.0.0/10
            if (b0 == 169 && b1 == 254) return true;               // Link-local / cloud metadata
            if (b0 == 172 && (b1 >= 16 && b1 <= 31)) return true;  // RFC1918
            if (b0 == 192 && b1 == 168) return true;               // RFC1918
        } else if (b != null && b.length == 16) {
            int first = b[0] & 0xFF;
            if ((first & 0xFE) == 0xFC) return true;               // IPv6 Unique Local fc00::/7
        }
        return false;
    }

    /** QA-01: Detects DRM-protected media URLs/content-types without attempting any bypass. */
    public static boolean isDrmProtectedUrl(String url, String contentType) {
        String u = url == null ? "" : url.toLowerCase(Locale.US);
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.US);
        if (u.contains("widevine") || u.contains("playready") || u.contains("fairplay")
                || u.contains("/drm/") || u.contains("drm_license") || u.endsWith(".wvm")
                || u.contains("clearkey") || u.contains("cenc")) {
            return true;
        }
        return ct.contains("playready") || ct.contains("widevine") || ct.contains("drm");
    }

    /** Strips tracking query parameters while leaving functional parameters intact. */
    public static String stripTrackingParams(String rawUrl) {
        if (rawUrl == null || rawUrl.isEmpty()) return rawUrl;
        try {
            Uri uri = Uri.parse(rawUrl);
            String scheme = uri.getScheme();
            if (scheme == null || (!"https".equalsIgnoreCase(scheme) && !"http".equalsIgnoreCase(scheme))) {
                return rawUrl;
            }
            if (uri.getQuery() == null || uri.getQuery().isEmpty()) return rawUrl;
            Set<String> names = uri.getQueryParameterNames();
            if (names == null || names.isEmpty()) return rawUrl;

            boolean changed = false;
            Uri.Builder builder = uri.buildUpon().clearQuery();
            for (String name : names) {
                if (name != null && TRACKING_PARAMS.contains(name.toLowerCase(Locale.US))) {
                    changed = true;
                    continue;
                }
                for (String val : uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, val);
                }
            }
            return changed ? builder.build().toString() : rawUrl;
        } catch (Exception ignored) {
            return rawUrl;
        }
    }

    /**
     * SEC-05: Prevents path traversal (raw & percent-encoded %2e%2e%2f), null bytes,
     * dot-only names, and Windows reserved device names (CON, NUL, PRN, AUX, COM1-9, LPT1-9).
     */
    public static String sanitizeFileName(String rawName, String fallback) {
        String safeFallback = (fallback == null || fallback.trim().isEmpty()) ? "download.bin" : fallback.trim();
        if (rawName == null || rawName.trim().isEmpty()) return safeFallback;
        String base = rawName;
        for (int pass = 0; pass < 2; pass++) {
            try {
                String decoded = URLDecoder.decode(base.replace("+", "%2B"), "UTF-8");
                if (decoded.equals(base)) break;
                base = decoded;
            } catch (Exception ignored) {
                break;
            }
        }
        base = base.replace('\\', '/').replace("\0", "").replace(String.valueOf((char) 0), "");
        int lastSlash = base.lastIndexOf('/');
        if (lastSlash >= 0) base = base.substring(lastSlash + 1);
        base = base.replace("..", "_").replaceAll("[<>:\"/\\\\|?*]", "_").trim();
        while (base.startsWith(".")) base = base.substring(1);
        while (base.endsWith(".")) base = base.substring(0, base.length() - 1).trim();
        if (base.isEmpty()) return safeFallback;

        int dotIdx = base.indexOf('.');
        String stem = (dotIdx > 0 ? base.substring(0, dotIdx) : base).toUpperCase(Locale.US);
        if (RESERVED_NAMES.contains(stem)) {
            base = "file_" + base;
        }

        if (base.length() > 140) {
            int dot = base.lastIndexOf('.');
            if (dot > 0 && base.length() - dot <= 10) {
                String ext = base.substring(dot);
                base = base.substring(0, 140 - ext.length()) + ext;
            } else {
                base = base.substring(0, 140);
            }
        }
        return base;
    }

    /** Returns a File guaranteed to reside strictly inside targetDir (canonical path check). */
    public static File safeChildFile(File targetDir, String rawName) {
        String clean = sanitizeFileName(rawName, "download.bin");
        File out = new File(targetDir, clean);
        try {
            String dirCanon = targetDir.getCanonicalPath();
            String outCanon = out.getCanonicalPath();
            if (!outCanon.startsWith(dirCanon + File.separator)) {
                return new File(targetDir, "download_" + System.currentTimeMillis() + ".bin");
            }
        } catch (Exception ignored) {
            return new File(targetDir, "download_" + System.currentTimeMillis() + ".bin");
        }
        return out;
    }

    /** Sanitizes an external Intent to block arbitrary component/selector hijacking & URI grant leaks. */
    public static Intent sanitizeExternalIntent(Intent intent) {
        if (intent == null) return null;
        intent.setComponent(null);
        intent.setSelector(null);
        intent.setFlags(0);
        intent.addCategory(Intent.CATEGORY_BROWSABLE);
        Uri data = intent.getData();
        if (data == null || data.getScheme() == null) return null;
        if (!SAFE_SCHEMES.contains(data.getScheme().toLowerCase(Locale.US))) return null;
        return intent;
    }

    /** Computes MD5 or SHA-256 hex checksum for download Properties dialog. */
    public static String computeChecksum(File file, String algorithm) {
        if (file == null || !file.isFile()) return "Unavailable";
        FileInputStream fis = null;
        try {
            MessageDigest md = MessageDigest.getInstance(algorithm);
            fis = new FileInputStream(file);
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) > 0) {
                md.update(buf, 0, n);
            }
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.US, "%02x", b));
            }
            return sb.toString();
        } catch (Exception ignored) {
            return "Unavailable";
        } finally {
            if (fis != null) {
                try { fis.close(); } catch (Exception ignored) {}
            }
        }
    }

    /** Opens Android System Private DNS settings and copies recommended DoT hostname. */
    public static void openSystemPrivateDns(Activity act, String dotHostname) {
        if (act == null) return;
        try {
            if (dotHostname != null && !dotHostname.trim().isEmpty()) {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(ClipData.newPlainText("Private DNS", dotHostname.trim()));
                }
            }
            Intent intent = new Intent(Settings.ACTION_WIRELESS_SETTINGS);
            act.startActivity(intent);
            Toast.makeText(act, "DNS hostname copied. Open Private DNS to paste.", Toast.LENGTH_LONG).show();
        } catch (Exception ignored) {
            Toast.makeText(act, "Open Settings -> Network -> Private DNS", Toast.LENGTH_SHORT).show();
        }
    }
}
