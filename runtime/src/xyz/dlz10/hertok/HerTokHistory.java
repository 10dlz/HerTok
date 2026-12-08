/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Persistent local watch history and seen-post index for anti-repeat filtering.
 */
public final class HerTokHistory {
    private static final String PREF_NAME = "hertok_watch_history";
    private static final String KEY_ITEMS = "history_json";
    private static final int MAX_ITEMS = 350;

    public static final int FILTER_ALL = 0;
    public static final int FILTER_TODAY = 1;
    public static final int FILTER_PHOTOS = 2;
    public static final int FILTER_LONG = 3;

    public static final class Entry {
        public final String aid;
        public final String author;
        public final String handle;
        public final String desc;
        public final String videoUrl;
        public final String audioUrl;
        public final String coverUrl;
        public final int durationSec;
        public final long watchedAtMs;
        public final long likes;
        public final String regionIso;
        public final int photoCount;
        public final String musicTitle;
        public final int watchCount;

        public Entry(
                String aid,
                String author,
                String handle,
                String desc,
                String videoUrl,
                String audioUrl,
                int durationSec,
                long watchedAtMs) {
            this(aid, author, handle, desc, videoUrl, audioUrl, "", durationSec, watchedAtMs,
                    0L, "", 0, "", 1);
        }

        public Entry(
                String aid,
                String author,
                String handle,
                String desc,
                String videoUrl,
                String audioUrl,
                String coverUrl,
                int durationSec,
                long watchedAtMs,
                long likes,
                String regionIso,
                int photoCount,
                String musicTitle,
                int watchCount) {
            this.aid = aid;
            this.author = author == null ? "" : author;
            this.handle = handle == null ? "" : handle;
            this.desc = desc == null ? "" : desc;
            this.videoUrl = videoUrl == null ? "" : videoUrl;
            this.audioUrl = audioUrl == null ? "" : audioUrl;
            this.coverUrl = coverUrl == null ? "" : coverUrl;
            this.durationSec = durationSec;
            this.watchedAtMs = watchedAtMs;
            this.likes = Math.max(0L, likes);
            this.regionIso = regionIso == null ? "" : regionIso;
            this.photoCount = Math.max(0, photoCount);
            this.musicTitle = musicTitle == null ? "" : musicTitle;
            this.watchCount = Math.max(1, watchCount);
        }
    }

    private static final Map<String, Entry> ENTRIES = Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile boolean sLoaded = false;
    private static volatile long sLastSaveMs = 0L;

    private HerTokHistory() {}

    public static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerTokHistory.class) {
            if (sLoaded) return;
            sLoaded = true;
            try {
                SharedPreferences p = prefs();
                if (p == null) return;
                String raw = p.getString(KEY_ITEMS, "");
                if (raw == null || raw.isEmpty()) return;
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String aid = o.optString("a", "");
                    if (aid.isEmpty()) continue;
                    ENTRIES.put(aid, new Entry(
                            aid,
                            o.optString("au", ""),
                            o.optString("h", ""),
                            o.optString("d", ""),
                            o.optString("v", ""),
                            o.optString("m", ""),
                            o.optString("cov", ""),
                            o.optInt("s", 0),
                            o.optLong("t", 0L),
                            o.optLong("lk", 0L),
                            o.optString("reg", ""),
                            o.optInt("pc", 0),
                            o.optString("mus", ""),
                            o.optInt("wc", 1)));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    public static boolean isSeen(String aid) {
        if (aid == null || aid.isEmpty()) return false;
        ensureLoaded();
        return ENTRIES.containsKey(aid);
    }

    public static void recordWatched(HerTokDownloader.CapturedMedia media) {
        if (media == null || media.aid == null || media.aid.isEmpty() || media.aid.startsWith("vid_")) return;
        if (!HerTokConfig.isWatchHistoryEnabled() && !HerTokConfig.isAntiRepeat()) return;
        ensureLoaded();
        synchronized (ENTRIES) {
            Entry prev = ENTRIES.remove(media.aid);
            int nextCount = prev != null ? (prev.watchCount + 1) : 1;
            String cov = (media.coverUrl != null && !media.coverUrl.isEmpty())
                    ? media.coverUrl
                    : (prev != null ? prev.coverUrl : "");
            String mus = (media.musicTitle != null && !media.musicTitle.isEmpty())
                    ? media.musicTitle
                    : (prev != null ? prev.musicTitle : "");
            String reg = (media.regionIso != null && !media.regionIso.isEmpty())
                    ? media.regionIso
                    : (prev != null ? prev.regionIso : "");
            int pc = !media.photoUrls.isEmpty() ? media.photoUrls.size() : (prev != null ? prev.photoCount : 0);
            long lk = media.likes > 0L ? media.likes : (prev != null ? prev.likes : 0L);

            ENTRIES.put(media.aid, new Entry(
                    media.aid,
                    media.author,
                    media.handle,
                    media.title,
                    media.videoUrl,
                    media.audioUrl,
                    cov,
                    media.durationSec > 0 ? media.durationSec : (prev != null ? prev.durationSec : 0),
                    System.currentTimeMillis(),
                    lk,
                    reg,
                    pc,
                    mus,
                    nextCount));
            while (ENTRIES.size() > MAX_ITEMS) {
                String first = ENTRIES.keySet().iterator().next();
                ENTRIES.remove(first);
            }
        }
        long now = System.currentTimeMillis();
        if (now - sLastSaveMs >= 4000L) {
            sLastSaveMs = now;
            saveAsync();
        }
    }

    public static List<Entry> getAll(String query) {
        return getFiltered(query, FILTER_ALL);
    }

    public static List<Entry> getFiltered(String query, int filterMode) {
        ensureLoaded();
        List<Entry> list;
        synchronized (ENTRIES) {
            list = new ArrayList<>(ENTRIES.values());
        }
        Collections.reverse(list);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        long nowMs = System.currentTimeMillis();
        long dayAgoMs = nowMs - 24L * 3600_000L;
        List<Entry> filtered = new ArrayList<>();
        for (Entry e : list) {
            if (filterMode == FILTER_TODAY && e.watchedAtMs < dayAgoMs) continue;
            if (filterMode == FILTER_PHOTOS && e.photoCount <= 0) continue;
            if (filterMode == FILTER_LONG && e.durationSec < 30) continue;
            if (!q.isEmpty()) {
                boolean match = e.author.toLowerCase(Locale.ROOT).contains(q)
                        || e.handle.toLowerCase(Locale.ROOT).contains(q)
                        || e.desc.toLowerCase(Locale.ROOT).contains(q)
                        || e.musicTitle.toLowerCase(Locale.ROOT).contains(q)
                        || e.aid.contains(q);
                if (!match) continue;
            }
            filtered.add(e);
        }
        return filtered;
    }

    public static void remove(String aid) {
        if (aid == null || aid.isEmpty()) return;
        ensureLoaded();
        synchronized (ENTRIES) {
            ENTRIES.remove(aid);
        }
        saveAsync();
    }

    public static int count() {
        ensureLoaded();
        return ENTRIES.size();
    }

    private static final java.util.concurrent.ExecutorService IO_EXEC =
            java.util.concurrent.Executors.newSingleThreadExecutor();

    public static void clear() {
        synchronized (ENTRIES) {
            ENTRIES.clear();
        }
        IO_EXEC.execute(() -> {
            SharedPreferences p = prefs();
            if (p != null) p.edit().remove(KEY_ITEMS).commit();
        });
    }

    private static void saveAsync() {
        final List<Entry> snapshot;
        synchronized (ENTRIES) {
            snapshot = new ArrayList<>(ENTRIES.values());
        }
        IO_EXEC.execute(() -> {
            try {
                SharedPreferences p = prefs();
                if (p == null) return;
                JSONArray arr = new JSONArray();
                for (Entry e : snapshot) {
                    JSONObject o = new JSONObject();
                    o.put("a", e.aid);
                    o.put("au", e.author);
                    o.put("h", e.handle);
                    o.put("d", e.desc.length() > 140 ? e.desc.substring(0, 140) : e.desc);
                    o.put("v", e.videoUrl);
                    o.put("m", e.audioUrl);
                    if (!e.coverUrl.isEmpty()) o.put("cov", e.coverUrl);
                    o.put("s", e.durationSec);
                    o.put("t", e.watchedAtMs);
                    if (e.likes > 0L) o.put("lk", e.likes);
                    if (!e.regionIso.isEmpty()) o.put("reg", e.regionIso);
                    if (e.photoCount > 0) o.put("pc", e.photoCount);
                    if (!e.musicTitle.isEmpty()) o.put("mus", e.musicTitle.length() > 64 ? e.musicTitle.substring(0, 64) : e.musicTitle);
                    if (e.watchCount > 1) o.put("wc", e.watchCount);
                    arr.put(o);
                }
                p.edit().putString(KEY_ITEMS, arr.toString()).commit();
            } catch (Throwable ignored) {
            }
        });
    }

    private static SharedPreferences prefs() {
        Context ctx = HerTokConfig.getAppContext();
        return ctx == null ? null : ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
