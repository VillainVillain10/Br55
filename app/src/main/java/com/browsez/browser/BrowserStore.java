package com.browsez.browser;

import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public final class BrowserStore {

    private static final String KEY_BOOKMARKS = "bz_bookmarks_v1";
    private static final String KEY_HISTORY = "bz_history_v1";
    private static final String KEY_SPEED_DIAL = "bz_speed_dial_v1";
    private static final String KEY_DOWNLOADS = "bz_downloads_v1";

    private static final int MAX_HISTORY = 250;
    private static final int MAX_DOWNLOADS = 100;

    public static final class Entry {
        public String id;
        public String title;
        public String url;
        public String detail;
        public long timestamp;

        public Entry(String id, String title, String url, String detail, long timestamp) {
            this.id = id;
            this.title = title;
            this.url = url;
            this.detail = detail == null ? "" : detail;
            this.timestamp = timestamp;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("title", title);
                o.put("url", url);
                o.put("detail", detail);
                o.put("timestamp", timestamp);
            } catch (Exception ignored) {
            }
            return o;
        }

        public static Entry fromJson(JSONObject o) {
            return new Entry(
                    o.optString("id", ""),
                    o.optString("title", ""),
                    o.optString("url", ""),
                    o.optString("detail", ""),
                    o.optLong("timestamp", 0L)
            );
        }
    }

    private final SharedPreferences sp;
    private final List<Entry> bookmarks = new ArrayList<>();
    private final List<Entry> history = new ArrayList<>();
    private final List<Entry> speedDial = new ArrayList<>();
    private final List<Entry> downloads = new ArrayList<>();

    public BrowserStore(SharedPreferences sp) {
        this.sp = sp;
        loadList(KEY_BOOKMARKS, bookmarks);
        loadList(KEY_HISTORY, history);
        loadList(KEY_SPEED_DIAL, speedDial);
        loadList(KEY_DOWNLOADS, downloads);
        if (speedDial.isEmpty() && !sp.contains(KEY_SPEED_DIAL)) {
            resetSpeedDial();
        }
    }

    private void loadList(String key, List<Entry> target) {
        target.clear();
        String raw = sp.getString(key, null);
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                Entry e = Entry.fromJson(arr.getJSONObject(i));
                if (!e.url.isEmpty() || !e.title.isEmpty()) target.add(e);
            }
        } catch (Exception ignored) {
        }
    }

    private void saveList(String key, List<Entry> list) {
        JSONArray arr = new JSONArray();
        for (Entry e : list) arr.put(e.toJson());
        sp.edit().putString(key, arr.toString()).apply();
    }

    // ---- Speed Dial ----
    public synchronized List<Entry> getSpeedDial() {
        return new ArrayList<>(speedDial);
    }

    public synchronized void addSpeedDial(String title, String url) {
        String t = (title == null || title.trim().isEmpty()) ? url : title.trim();
        speedDial.add(new Entry("sd_" + System.currentTimeMillis(), t, url.trim(), "", System.currentTimeMillis()));
        saveList(KEY_SPEED_DIAL, speedDial);
    }

    public synchronized void removeSpeedDial(String id) {
        for (int i = speedDial.size() - 1; i >= 0; i--) {
            if (speedDial.get(i).id.equals(id)) speedDial.remove(i);
        }
        saveList(KEY_SPEED_DIAL, speedDial);
    }

    public synchronized void resetSpeedDial() {
        speedDial.clear();
        long now = System.currentTimeMillis();
        speedDial.add(new Entry("sd_1", "DuckDuckGo", "https://duckduckgo.com", "D", now));
        speedDial.add(new Entry("sd_2", "Google", "https://www.google.com", "G", now));
        speedDial.add(new Entry("sd_3", "YouTube", "https://m.youtube.com", "Y", now));
        speedDial.add(new Entry("sd_4", "Wikipedia", "https://en.m.wikipedia.org", "W", now));
        speedDial.add(new Entry("sd_5", "GitHub", "https://github.com", "GH", now));
        speedDial.add(new Entry("sd_6", "Reddit", "https://www.reddit.com", "R", now));
        saveList(KEY_SPEED_DIAL, speedDial);
    }

    // ---- Bookmarks ----
    public synchronized List<Entry> getBookmarks() {
        return new ArrayList<>(bookmarks);
    }

    public synchronized boolean isBookmarked(String url) {
        if (url == null || url.isEmpty()) return false;
        for (Entry e : bookmarks) {
            if (url.equals(e.url)) return true;
        }
        return false;
    }

    public synchronized boolean toggleBookmark(String title, String url) {
        if (url == null || url.isEmpty()) return false;
        for (int i = 0; i < bookmarks.size(); i++) {
            if (url.equals(bookmarks.get(i).url)) {
                bookmarks.remove(i);
                saveList(KEY_BOOKMARKS, bookmarks);
                return false;
            }
        }
        String t = (title == null || title.trim().isEmpty()) ? url : title.trim();
        bookmarks.add(0, new Entry("bm_" + System.currentTimeMillis(), t, url, "", System.currentTimeMillis()));
        saveList(KEY_BOOKMARKS, bookmarks);
        return true;
    }

    public synchronized void removeBookmark(String id) {
        for (int i = bookmarks.size() - 1; i >= 0; i--) {
            if (bookmarks.get(i).id.equals(id)) bookmarks.remove(i);
        }
        saveList(KEY_BOOKMARKS, bookmarks);
    }

    // ---- History (starts empty on fresh install) ----
    public synchronized List<Entry> getHistory() {
        return new ArrayList<>(history);
    }

    public synchronized void addHistory(String title, String url) {
        if (url == null || url.isEmpty() || !url.startsWith("http")) return;
        String t = (title == null || title.trim().isEmpty()) ? url : title.trim();
        for (int i = history.size() - 1; i >= 0; i--) {
            if (url.equals(history.get(i).url)) {
                history.remove(i);
            }
        }
        history.add(0, new Entry("hi_" + System.currentTimeMillis(), t, url, "", System.currentTimeMillis()));
        while (history.size() > MAX_HISTORY) {
            history.remove(history.size() - 1);
        }
        saveList(KEY_HISTORY, history);
    }

    public synchronized void removeHistory(String id) {
        for (int i = history.size() - 1; i >= 0; i--) {
            if (history.get(i).id.equals(id)) history.remove(i);
        }
        saveList(KEY_HISTORY, history);
    }

    public synchronized void clearHistory() {
        history.clear();
        saveList(KEY_HISTORY, history);
    }

    // ---- Downloads ----
    public synchronized List<Entry> getDownloads() {
        return new ArrayList<>(downloads);
    }

    public synchronized void addDownload(String filename, String url, String statusDetail) {
        downloads.add(0, new Entry("dl_" + System.currentTimeMillis(), filename, url, statusDetail, System.currentTimeMillis()));
        while (downloads.size() > MAX_DOWNLOADS) {
            downloads.remove(downloads.size() - 1);
        }
        saveList(KEY_DOWNLOADS, downloads);
    }

    public synchronized void clearDownloads() {
        downloads.clear();
        saveList(KEY_DOWNLOADS, downloads);
    }
}
