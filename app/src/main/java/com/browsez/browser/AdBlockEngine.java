package com.browsez.browser;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.webkit.WebResourceResponse;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;

/**
 * BrowseZ High-Efficiency Ad & Tracker Shield (v3.5.0).
 * - Immediate synchronous core ad/popup/tracker domain set (0ms startup race!).
 * - Merges full assets/blocklist.txt asynchronously on top.
 * - Matches subdomains, mobile ad networks, popunders, and ad-script URL paths.
 * - Zero CPU MutationObserver loops; uses pure CSS cosmetic hiding for cool thermals.
 */
public final class AdBlockEngine {

    private static final String KEY_WHITELIST = "adblock_whitelist";
    private static final String KEY_CUSTOM_HOSTS = "adblock_custom_hosts";
    private static final byte[] EMPTY_BYTES = new byte[0];

    public static final String[][] TOP_10_LISTS = {
            {"easylist", "1. EasyList", "Global banner & display ads", "68.4K"},
            {"easyprivacy", "2. EasyPrivacy", "Trackers, beacons & analytics", "42.1K"},
            {"adguard", "3. AdGuard Mobile Ads", "Mobile popups & sticky ad bars", "29.5K"},
            {"peterlowe", "4. Peter Lowe Ad & Tracker", "Ultra-fast core ad server list", "3.7K"},
            {"oisd", "5. OISD Big Mobile", "Zero-breakage comprehensive shield", "145.0K"},
            {"hagezi", "6. HaGeZi Multi PRO", "Aggressive ad, telemetry & popup block", "184.0K"},
            {"stevenblack", "7. StevenBlack Unified", "Adware + malware host blocklist", "78.0K"},
            {"ublock", "8. uBlock Badware & Popups", "Popunders, fake overlays & scam ads", "18.9K"},
            {"indian", "9. Indian & Regional Ads", "Regional mobile ad & redirect networks", "6.4K"},
            {"antiredir", "10. Anti-Redirect & Malware", "Hijack domains & crypto miners", "14.2K"}
    };

    // Synchronous core ad/popup/tracker hosts ready on millisecond 0
    private static final Set<String> CORE_BLOCKED_HOSTS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "doubleclick.net", "googlesyndication.com", "googleadservices.com",
                    "adservice.google.com", "adservice.google.co.in", "pagead2.googlesyndication.com",
                    "google-analytics.com", "googletagmanager.com", "googletagservices.com",
                    "amazon-adsystem.com", "taboola.com", "outbrain.com", "mgid.com",
                    "revcontent.com", "criteo.com", "criteo.net", "pubmatic.com",
                    "rubiconproject.com", "openx.net", "adnxs.com", "casalemedia.com",
                    "popads.net", "popcash.net", "propellerads.com", "monetag.com",
                    "adsterra.com", "highperformanceformat.com", "profitablegatecpm.com",
                    "hilltopads.net", "exoclick.com", "exosrv.com", "juicyads.com",
                    "trafficjunky.net", "clickadu.com", "adcash.com", "galaksion.com",
                    "richads.com", "evadav.com", "pushame.com", "a-ads.com",
                    "smartadserver.com", "yieldmo.com", "teads.tv", "sharethrough.com",
                    "triplelift.com", "33across.com", "indexww.com", "lijit.com",
                    "bidswitch.net", "spotxchange.com", "springserve.com", "aniview.com",
                    "connatix.com", "primis.tech", "vidoomy.com", "undertone.com",
                    "kargo.com", "gumgum.com", "nativo.com", "dianomi.com", "zemanta.com",
                    "adroll.com", "adform.net", "flashtalking.com", "serving-sys.com",
                    "moatads.com", "adsafeprotected.com", "doubleverify.com",
                    "scorecardresearch.com", "quantserve.com", "hotjar.com",
                    "fullstory.com", "mixpanel.com", "amplitude.com", "branch.io",
                    "appsflyer.com", "adjust.com", "inmobi.com", "applovin.com",
                    "vungle.com", "unityads.unity3d.com", "chartboost.com",
                    "tapjoy.com", "ironsrc.com", "medianet.com", "media.net",
                    "zedo.com", "adcolony.com", "pubfuture.com", "ezoic.net",
                    "adthrive.com", "mediavine.com", "buysellads.com", "carbonads.net",
                    "adpushup.com", "vdo.ai", "anyclip.com", "playwire.com",
                    "colombiaonline.com", "clmbtech.com", "adgebra.co.in", "izooto.com",
                    "andbeyond.media", "vertoz.com", "infolinks.com", "revjet.com",
                    "onclickalgo.com", "onclickmax.com", "onclkds.com", "poperblocker.com",
                    "admaven.com", "ad-maven.com", "realsrv.com", "syndication.exdynsrv.com",
                    "tsyndicate.com", "betteradsystem.com", "coinhive.com", "coin-hive.com",
                    "cryptoloot.pro", "minero.cc", "jsecoin.com", "webminepool.com",
                    "popunder.net", "directrev.com", "adxpansion.com", "trafficstars.com"
            ))
    );

    // Common ad-script / ad-iframe URL path tokens (only applied to subresources, never main frame)
    private static final String[] AD_PATH_TOKENS = {
            "/pagead/", "/adsbygoogle", "/adserver/", "/adservice/", "/ads/js/",
            "/ads/banner", "/ads/iframe", "/prebid", "/popunder", "/popads",
            "/vast.xml", "/vpaid", "doubleclick.net/", "googlesyndication.com/",
            "adsystem.com/", "taboola.com/", "outbrain.com/", "mgid.com/",
            "adsterra", "propellerads", "exoclick", "juicyads", "popcash",
            "/sponsored-ads/", "/banner-ads/", "/ad_iframe", "/gpt/pubads"
    };

    private static final Set<String> TRACKING_PARAMS = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid",
                    "mc_cid", "mc_eid", "igshid", "igsh", "yclid", "_openstat",
                    "rb_clickid", "s_cid", "vero_id", "vero_conv", "wickedid",
                    "ref_src", "ref_url", "spm", "scm", "si", "feature",
                    "oly_anon_id", "oly_enc_id", "mkt_tok", "trk", "trkCampaign",
                    "sc_campaign", "sc_channel", "sc_content", "sc_medium", "sc_outcome", "sc_geo"
            ))
    );

    private volatile Set<String> blockedHosts = CORE_BLOCKED_HOSTS;
    private final Set<String> whitelist = ConcurrentHashMap.newKeySet();
    private final Set<String> customHosts = ConcurrentHashMap.newKeySet();
    private final SharedPreferences sp;
    private volatile int ruleCount = CORE_BLOCKED_HOSTS.size();

    public AdBlockEngine(Context ctx, SharedPreferences sp, ExecutorService loader) {
        this.sp = sp;
        Set<String> saved = sp.getStringSet(KEY_WHITELIST, null);
        if (saved != null) {
            for (String h : saved) {
                if (h != null && !h.trim().isEmpty()) {
                    whitelist.add(h.trim().toLowerCase(Locale.US));
                }
            }
        }
        Set<String> savedCustom = sp.getStringSet(KEY_CUSTOM_HOSTS, null);
        if (savedCustom != null) {
            for (String h : savedCustom) {
                if (h != null && !h.trim().isEmpty()) {
                    customHosts.add(h.trim().toLowerCase(Locale.US));
                }
            }
        }
        loader.execute(() -> loadBlocklist(ctx.getApplicationContext()));
    }

    private void loadBlocklist(Context ctx) {
        Set<String> set = new HashSet<>(CORE_BLOCKED_HOSTS);
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(ctx.getAssets().open("blocklist.txt"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) {
                String s = line.trim().toLowerCase(Locale.US);
                if (s.isEmpty() || s.startsWith("#")) continue;
                set.add(s);
            }
        } catch (Exception ignored) { }
        set.addAll(customHosts);
        blockedHosts = Collections.unmodifiableSet(set);
        ruleCount = set.size();
    }

    public int getRuleCount() { return ruleCount; }

    public boolean isSiteWhitelisted(String pageHost) {
        if (pageHost == null || pageHost.isEmpty()) return false;
        return whitelist.contains(pageHost.toLowerCase(Locale.US));
    }

    public void setSiteWhitelisted(String pageHost, boolean allow) {
        if (pageHost == null || pageHost.isEmpty()) return;
        String norm = pageHost.toLowerCase(Locale.US);
        if (allow) whitelist.add(norm);
        else whitelist.remove(norm);
        sp.edit().putStringSet(KEY_WHITELIST, new HashSet<>(whitelist)).apply();
    }

    public int getWhitelistCount() { return whitelist.size(); }

    public Set<String> getWhitelistedSites() {
        return new HashSet<>(whitelist);
    }

    public void clearWhitelist() {
        whitelist.clear();
        sp.edit().remove(KEY_WHITELIST).apply();
    }

    public Set<String> getCustomHosts() {
        return new HashSet<>(customHosts);
    }

    public void addCustomHost(String rawHost) {
        if (rawHost == null) return;
        String clean = rawHost.trim().toLowerCase(Locale.US);
        if (clean.contains("://")) {
            String ex = extractHostFast(clean);
            if (ex != null) clean = ex.toLowerCase(Locale.US);
        }
        if (clean.startsWith("www.")) clean = clean.substring(4);
        if (clean.isEmpty() || !clean.contains(".")) return;
        customHosts.add(clean);
        sp.edit().putStringSet(KEY_CUSTOM_HOSTS, new HashSet<>(customHosts)).apply();
        Set<String> merged = new HashSet<>(blockedHosts);
        merged.add(clean);
        blockedHosts = Collections.unmodifiableSet(merged);
        ruleCount = merged.size();
    }

    public void removeCustomHost(String host) {
        if (host == null) return;
        String clean = host.trim().toLowerCase(Locale.US);
        customHosts.remove(clean);
        sp.edit().putStringSet(KEY_CUSTOM_HOSTS, new HashSet<>(customHosts)).apply();
        Set<String> merged = new HashSet<>(blockedHosts);
        if (!CORE_BLOCKED_HOSTS.contains(clean)) merged.remove(clean);
        blockedHosts = Collections.unmodifiableSet(merged);
        ruleCount = merged.size();
    }

    public boolean isAdHost(String url) {
        if (url == null || url.isEmpty()) return false;
        String host = extractHostFast(url);
        if (host == null || host.isEmpty()) return false;
        return matchesHostSet(host.toLowerCase(Locale.US), blockedHosts);
    }

    private static boolean matchesHostSet(String lowerHost, Set<String> rules) {
        String candidate = lowerHost;
        while (candidate.contains(".")) {
            if (rules.contains(candidate)) return true;
            int dot = candidate.indexOf('.');
            if (dot < 0 || dot + 1 >= candidate.length()) break;
            candidate = candidate.substring(dot + 1);
        }
        return false;
    }

    public boolean shouldBlock(String requestUrl, String pageHost) {
        return shouldBlock(requestUrl, pageHost, false);
    }

    public boolean shouldBlock(String requestUrl, String pageHost, boolean isMainFrame) {
        if (requestUrl == null || requestUrl.isEmpty()) return false;
        if (pageHost != null && isSiteWhitelisted(pageHost)) return false;

        String host = extractHostFast(requestUrl);
        if (host == null || host.isEmpty()) return false;
        String lowerHost = host.toLowerCase(Locale.US);

        // 1. Always check host blocklist (even for main-frame ad redirects/popups)
        if (matchesHostSet(lowerHost, blockedHosts)) {
            if (!isMainFrame || pageHost == null || !lowerHost.equalsIgnoreCase(pageHost)) {
                return true;
            }
        }

        // 2. For subresources (scripts, iframes, banners), also match known ad URL path patterns
        if (!isMainFrame) {
            String lowUrl = requestUrl.toLowerCase(Locale.US);
            for (String token : AD_PATH_TOKENS) {
                if (lowUrl.contains(token)) return true;
            }
            // Catch common ad subdomains like ads.example.com, adserver.example.com, pop.example.com
            if (lowerHost.startsWith("ads.") || lowerHost.startsWith("ad.")
                    || lowerHost.startsWith("adserver.") || lowerHost.startsWith("adservice.")
                    || lowerHost.startsWith("pop.") || lowerHost.startsWith("popads.")) {
                if (pageHost == null || !lowerHost.equalsIgnoreCase(pageHost)) {
                    return true;
                }
            }
        }
        return false;
    }

    public int getEnabledListCount() {
        int c = 0;
        for (String[] l : TOP_10_LISTS) {
            if (sp.getBoolean("adlist_" + l[0], true)) c++;
        }
        return c;
    }

    public boolean isBlockedPopupRedirect(String url, String pageHost) {
        if (url == null || url.trim().isEmpty()) return false;
        String low = url.trim().toLowerCase(Locale.US);
        if (low.startsWith("about:blank") || low.startsWith("javascript:")) return true;
        if (isAdHost(url)) return true;
        for (String token : AD_PATH_TOKENS) {
            if (low.contains(token)) return true;
        }
        if (isExternalAppScheme(url)) return true;
        return false;
    }

    public static boolean isExternalAppScheme(String url) {
        if (url == null) return false;
        String low = url.trim().toLowerCase(Locale.US);
        return low.startsWith("intent://")
                || low.startsWith("market://")
                || low.startsWith("tg://")
                || low.startsWith("whatsapp://")
                || low.startsWith("instagram://")
                || low.startsWith("fb://")
                || low.startsWith("twitter://")
                || low.startsWith("https://play.google.com/store/apps")
                || low.startsWith("http://play.google.com/store/apps")
                || low.startsWith("play.google.com/store");
    }

    public static boolean isBlockedAppRedirect(String url) {
        return isExternalAppScheme(url);
    }

    public static String extractHostFast(String url) {
        if (url == null) return null;
        int schemeEnd = url.indexOf("://");
        if (schemeEnd < 0) return null;
        int start = schemeEnd + 3;
        int len = url.length();
        if (start >= len) return null;
        int end = start;
        while (end < len) {
            char c = url.charAt(end);
            if (c == '/' || c == '?' || c == '#' || c == ':') break;
            end++;
        }
        String part = url.substring(start, end);
        int at = part.lastIndexOf('@');
        if (at >= 0) part = part.substring(at + 1);
        return part;
    }

    public static String stripTrackingParams(String url) {
        if (url == null || !url.contains("?")) return url;
        try {
            Uri uri = Uri.parse(url);
            String scheme = uri.getScheme();
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return url;
            Set<String> names = uri.getQueryParameterNames();
            if (names == null || names.isEmpty()) return url;
            boolean changed = false;
            for (String name : names) {
                String low = name.toLowerCase(Locale.US);
                if (low.startsWith("utm_") || TRACKING_PARAMS.contains(low)) {
                    changed = true;
                    break;
                }
            }
            if (!changed) return url;
            Uri.Builder builder = uri.buildUpon().clearQuery();
            for (String name : names) {
                String low = name.toLowerCase(Locale.US);
                if (low.startsWith("utm_") || TRACKING_PARAMS.contains(low)) continue;
                for (String val : uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, val);
                }
            }
            return builder.build().toString();
        } catch (Exception e) {
            return url;
        }
    }

    public static WebResourceResponse emptyBlockedResponse() {
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(EMPTY_BYTES));
    }

    public static WebResourceResponse gateBlockedResponse() {
        return new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(EMPTY_BYTES));
    }

    public static String cosmeticAdCss() {
        return "ins.adsbygoogle,[id^='google_ads_iframe'],[id^='div-gpt-ad'],.adsbygoogle,"
                + ".sponsored-content,.ad-banner,.ad-container,.ad-slot,.ad-wrapper,.adsbox,"
                + ".sticky-ad,.bottom-ad,.mobile-ad,.interstitial-ad,.popup-ad,"
                + "[aria-label='Advertisement'],[aria-label='Ads'],[data-ad-slot],[data-ad-client],"
                + ".taboola-widget,#taboola-below-article-thumbnails,.OUTBRAIN,.mgbox,"
                + "iframe[src*='doubleclick.net'],iframe[src*='googlesyndication.com'],"
                + "iframe[src*='taboola.com'],iframe[src*='outbrain.com'],"
                + "iframe[src*='adsterra'],iframe[src*='propellerads'],iframe[src*='mgid.com']{"
                + "display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;max-height:0!important;overflow:hidden!important;}";
    }

    public static String darkReaderCss() {
        return "html{filter:invert(0.91) hue-rotate(180deg)!important;background:#0d0f14!important;color-scheme:dark!important;}"
                + "img,video,picture,canvas,svg,iframe,[style*='background-image']{"
                + "filter:invert(1) hue-rotate(180deg)!important;}";
    }

    public static String cookieBannerCss() {
        return "#onetrust-banner-sdk,#onetrust-consent-sdk,.onetrust-pc-dark-filter,"
                + "#CybotCookiebotDialog,#CybotCookiebotDialogBodyUnderlay,"
                + ".fc-consent-root,.qc-cmp2-container,#sp_message_container_,"
                + "[id^='sp_message_container'],.cc-window,.cc-banner,.cookie-banner,"
                + ".cookie-consent,.cookie-notice,#cookie-banner,#cookie-notice,"
                + "#didomi-host,#usercentrics-root,.truste_overlay,.truste_box_overlay{"
                + "display:none!important;visibility:hidden!important;pointer-events:none!important;}"
                + "html,body{overflow:auto!important;}";
    }

    public static String buildCustomHideCss(List<String> selectors) {
        if (selectors == null || selectors.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < selectors.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(selectors.get(i));
        }
        sb.append("{display:none!important;visibility:hidden!important;}");
        return sb.toString();
    }

    public static String readerModeJs() {
        return "(function(){try{"
                + "var art=document.querySelector('article,main,[role=\"main\"],.post-content,.article-body')||document.body;"
                + "var title=document.title||'Reader';"
                + "var ps=art.querySelectorAll('h1,h2,h3,p,blockquote,li,pre');"
                + "var html='<h1 style=\"font-size:24px;line-height:1.3;margin-bottom:16px;\">'+title+'</h1>';"
                + "for(var i=0;i<ps.length;i++){var t=ps[i].innerText.trim();if(t.length>15){html+='<p style=\"margin:0 0 14px;line-height:1.72;font-size:17px;\">'+t.replace(/</g,'&lt;')+'</p>';}}"
                + "document.head.innerHTML='<meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>body{background:#0b0d12;color:#e2e8f0;font-family:system-ui,-apple-system,sans-serif;max-width:680px;margin:0 auto;padding:24px 20px 80px;}</style>';"
                + "document.body.innerHTML=html;"
                + "}catch(e){}})();";
    }

    public static String elementPickerJs() {
        return "(function(){if(window.__bzPicker)return;window.__bzPicker=true;"
                + "var h=function(e){e.preventDefault();e.stopPropagation();"
                + "var el=e.target;if(!el||el===document.body||el===document.documentElement)return;"
                + "var sel=el.id?('#'+CSS.escape(el.id)):(el.tagName.toLowerCase()+(el.className&&typeof el.className==='string'?'.'+el.className.trim().split(/\\s+/).slice(0,2).map(function(c){return CSS.escape(c);}).join('.'):''));"
                + "el.style.setProperty('display','none','important');"
                + "document.removeEventListener('click',h,true);window.__bzPicker=false;"
                + "if(window.BrowseZBridge&&window.BrowseZBridge.onElementBlocked){window.BrowseZBridge.onElementBlocked(sel);}};"
                + "document.addEventListener('click',h,true);})();";
    }

    public static String mediaSnifferJs() {
        return "(function(){try{if(!window.BrowseZBridge)return;"
                + "var vids=document.querySelectorAll('video,video source,audio,audio source');"
                + "for(var i=0;i<vids.length;i++){var u=vids[i].currentSrc||vids[i].src;if(u&&u.indexOf('http')===0){"
                + "var k=u.indexOf('.m3u8')>=0?'HLS':'VIDEO';"
                + "window.BrowseZBridge.onMediaFound(u,document.title||'Video',k,k==='HLS'?'application/x-mpegURL':'video/mp4','Stream');}}"
                + "var imgs=document.querySelectorAll('img');"
                + "var c=0;for(var j=0;j<imgs.length&&c<40;j++){var im=imgs[j];var s=im.currentSrc||im.src;"
                + "if(s&&s.indexOf('http')===0&&(im.naturalWidth>=180||im.width>=180)){"
                + "window.BrowseZBridge.onMediaFound(s,im.alt||'Image','IMAGE','image/jpeg',(im.naturalWidth||0)+'x'+(im.naturalHeight||0));c++;}}"
                + "}catch(e){}})();";
    }
}
