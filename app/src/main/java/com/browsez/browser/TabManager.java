package com.browsez.browser;

import android.os.Build;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.ArrayList;
import java.util.List;

public final class TabManager {

    public static final String HOME_URL = "browsez://home";
    public static final String[] SPACES = {"Personal", "Work", "Media"};

    public interface WebViewFactory {
        WebView createWebView(BrowserTab tab);
    }

    public static final class ClosedTab {
        public final String title;
        public final String url;
        public final String space;

        public ClosedTab(String title, String url, String space) {
            this.title = title;
            this.url = url;
            this.space = space;
        }
    }

    public static final class BrowserTab {
        public final String id;
        public final boolean isBurn;
        public String space;
        public String url;
        public String title;
        public boolean desktopMode;
        public boolean isLoading;
        public int progress;
        public int blockedOnPage;
        public long lastUsedAt;
        public WebView webView;
        public Bundle savedState;

        public BrowserTab(String id, boolean isBurn, boolean desktopMode, String space) {
            this.id = id;
            this.isBurn = isBurn;
            this.desktopMode = desktopMode;
            this.space = (space == null || space.isEmpty()) ? SPACES[0] : space;
            this.url = HOME_URL;
            this.title = isBurn ? "Burn Tab" : "New Tab";
            this.lastUsedAt = System.currentTimeMillis();
        }

        public boolean isHome() {
            return url == null || url.isEmpty() || HOME_URL.equals(url);
        }

        public boolean isSleeping() {
            return !isHome() && webView == null;
        }
    }

    private final List<BrowserTab> tabs = new ArrayList<>();
    private final List<ClosedTab> recentlyClosed = new ArrayList<>();
    private final WebViewFactory factory;
    private int activeIndex = -1;
    private int maxLiveWebViews = 3;
    private long seq = 1L;
    private String activeSpace = SPACES[0];

    public TabManager(WebViewFactory factory) {
        this.factory = factory;
    }

    public String getActiveSpace() { return activeSpace; }

    public void setActiveSpace(String space) {
        if (space != null && !space.isEmpty()) this.activeSpace = space;
    }

    public void setMaxLiveWebViews(int max) {
        this.maxLiveWebViews = Math.max(1, Math.min(4, max));
        evictExcessLiveTabs();
    }

    public int getMaxLiveWebViews() { return maxLiveWebViews; }

    public List<BrowserTab> getTabs() { return new ArrayList<>(tabs); }

    public List<BrowserTab> getTabsForSpace(String space) {
        List<BrowserTab> out = new ArrayList<>();
        for (BrowserTab t : tabs) {
            if (space == null || space.equals(t.space) || t.isBurn) out.add(t);
        }
        return out;
    }

    public List<ClosedTab> getRecentlyClosed() { return new ArrayList<>(recentlyClosed); }

    public ClosedTab popLastClosed() {
        if (recentlyClosed.isEmpty()) return null;
        return recentlyClosed.remove(0);
    }

    public int getCount() { return tabs.size(); }

    public int getActiveIndex() { return activeIndex; }

    public BrowserTab getActiveTab() {
        if (activeIndex < 0 || activeIndex >= tabs.size()) return null;
        return tabs.get(activeIndex);
    }

    public boolean hasBurnTabs() {
        for (BrowserTab t : tabs) {
            if (t.isBurn) return true;
        }
        return false;
    }

    public int getLiveWebViewCount() {
        int c = 0;
        for (BrowserTab t : tabs) {
            if (t.webView != null) c++;
        }
        return c;
    }

    public BrowserTab createTab(boolean isBurn, boolean desktopDefault, boolean makeActive) {
        BrowserTab tab = new BrowserTab("t_" + (seq++), isBurn, desktopDefault, activeSpace);
        tabs.add(tab);
        if (makeActive || activeIndex < 0) {
            switchTo(tabs.size() - 1);
        }
        return tab;
    }

    public BrowserTab switchTo(int index) {
        if (index < 0 || index >= tabs.size()) return getActiveTab();
        BrowserTab prev = getActiveTab();
        if (prev != null && prev != tabs.get(index) && prev.webView != null) {
            prev.webView.onPause();
            setRendererPriority(prev.webView, false);
        }
        activeIndex = index;
        BrowserTab cur = tabs.get(activeIndex);
        cur.lastUsedAt = System.currentTimeMillis();
        if (!cur.isBurn) activeSpace = cur.space;
        if (cur.webView != null) {
            setRendererPriority(cur.webView, true);
            cur.webView.onResume();
        }
        evictExcessLiveTabs();
        return cur;
    }

    public BrowserTab switchRelative(int delta) {
        if (tabs.size() <= 1) return getActiveTab();
        int next = (activeIndex + delta + tabs.size()) % tabs.size();
        return switchTo(next);
    }

    public WebView ensureWebView(BrowserTab tab) {
        if (tab == null) return null;
        if (tab.webView != null) return tab.webView;
        WebView wv = factory.createWebView(tab);
        tab.webView = wv;
        boolean isActive = (tab == getActiveTab());
        setRendererPriority(wv, isActive);
        if (tab.savedState != null) {
            try {
                wv.restoreState(tab.savedState);
            } catch (Exception ignored) {
                if (!tab.isHome()) wv.loadUrl(tab.url);
            }
            tab.savedState = null;
        } else if (!tab.isHome()) {
            wv.loadUrl(tab.url);
        }
        evictExcessLiveTabs();
        return wv;
    }

    public boolean closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return false;
        BrowserTab removed = tabs.remove(index);
        boolean wasBurn = removed.isBurn;
        if (!wasBurn && !removed.isHome()) {
            recentlyClosed.add(0, new ClosedTab(removed.title, removed.url, removed.space));
            while (recentlyClosed.size() > 15) recentlyClosed.remove(recentlyClosed.size() - 1);
        }
        destroyTabWebView(removed);
        removed.savedState = null;

        if (tabs.isEmpty()) {
            activeIndex = -1;
        } else if (activeIndex >= tabs.size()) {
            activeIndex = tabs.size() - 1;
        } else if (index < activeIndex) {
            activeIndex--;
        }
        BrowserTab cur = getActiveTab();
        if (cur != null) {
            cur.lastUsedAt = System.currentTimeMillis();
            if (cur.webView != null) {
                setRendererPriority(cur.webView, true);
                cur.webView.onResume();
            }
        }
        return wasBurn && !hasBurnTabs();
    }

    public boolean closeAllTabs() {
        boolean hadBurn = hasBurnTabs();
        for (BrowserTab t : tabs) {
            destroyTabWebView(t);
            t.savedState = null;
        }
        tabs.clear();
        activeIndex = -1;
        return hadBurn;
    }

    public void sleepInactiveOlderThan(long thresholdMs) {
        long now = System.currentTimeMillis();
        BrowserTab active = getActiveTab();
        for (BrowserTab t : tabs) {
            if (t != active && t.webView != null && (now - t.lastUsedAt) > thresholdMs) {
                suspendTab(t);
            }
        }
    }

    public void suspendAllBackgroundTabs() {
        BrowserTab active = getActiveTab();
        for (BrowserTab t : tabs) {
            if (t != active && t.webView != null) suspendTab(t);
        }
    }

    public void pauseAll(boolean keepActiveForBgPlay) {
        BrowserTab active = getActiveTab();
        for (BrowserTab t : tabs) {
            if (keepActiveForBgPlay && t == active) continue;
            if (t.webView != null) {
                try { t.webView.onPause(); } catch (Exception ignored) { }
            }
        }
    }

    public void resumeActive() {
        BrowserTab cur = getActiveTab();
        if (cur != null && cur.webView != null) {
            try {
                cur.webView.resumeTimers();
                cur.webView.onResume();
            } catch (Exception ignored) { }
        }
    }

    public void clearCacheOnAll(boolean includeDiskFiles) {
        for (BrowserTab t : tabs) {
            if (t.webView != null) {
                try { t.webView.clearCache(includeDiskFiles); } catch (Exception ignored) { }
            }
        }
    }

    public void stopAllLoading() {
        for (BrowserTab t : tabs) {
            if (t.webView != null) {
                try { t.webView.stopLoading(); } catch (Exception ignored) { }
            }
            t.isLoading = false;
        }
    }

    public void destroyAll() {
        for (BrowserTab t : tabs) {
            destroyTabWebView(t);
            t.savedState = null;
        }
        tabs.clear();
        activeIndex = -1;
    }

    public void evictExcessLiveTabs() {
        BrowserTab active = getActiveTab();
        while (getLiveWebViewCount() > maxLiveWebViews) {
            BrowserTab oldest = null;
            for (BrowserTab t : tabs) {
                if (t == active || t.webView == null) continue;
                if (oldest == null || t.lastUsedAt < oldest.lastUsedAt) oldest = t;
            }
            if (oldest == null) break;
            suspendTab(oldest);
        }
    }

    private void suspendTab(BrowserTab tab) {
        if (tab.webView == null) return;
        try {
            Bundle b = new Bundle();
            if (tab.webView.saveState(b) != null) tab.savedState = b;
        } catch (Exception ignored) {
            tab.savedState = null;
        }
        destroyTabWebView(tab);
    }

    public static void destroyTabWebView(BrowserTab tab) {
        if (tab == null || tab.webView == null) return;
        WebView wv = tab.webView;
        tab.webView = null;
        try {
            wv.stopLoading();
            wv.setWebChromeClient(null);
            wv.setWebViewClient(new WebViewClient());
            wv.setDownloadListener(null);
            wv.loadUrl("about:blank");
            wv.clearHistory();
            ViewGroup parent = (ViewGroup) wv.getParent();
            if (parent != null) parent.removeView(wv);
            wv.removeAllViews();
            wv.destroy();
        } catch (Exception ignored) { }
    }

    private static void setRendererPriority(WebView wv, boolean important) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && wv != null) {
            try {
                wv.setRendererPriorityPolicy(
                        important ? WebView.RENDERER_PRIORITY_IMPORTANT : WebView.RENDERER_PRIORITY_WAIVED,
                        true);
            } catch (Exception ignored) { }
        }
    }
}
