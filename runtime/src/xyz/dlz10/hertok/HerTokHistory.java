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
    private static final int MAX_ITEMS = 180;

    public static final class Entry {
        public final String aid;
        public final String author;
        public final String handle;
        public final String desc;
        public final String videoUrl;
        public final String audioUrl;
        public final int durationSec;
        public final long watchedAtMs;

        public Entry(
                String aid,
                String author,
                String handle,
                String desc,
                String videoUrl,
                String audioUrl,
                int durationSec,
                long watchedAtMs) {
            this.aid = aid;
            this.author = author == null ? "" : author;
            this.handle = handle == null ? "" : handle;
            this.desc = desc == null ? "" : desc;
            this.videoUrl = videoUrl == null ? "" : videoUrl;
            this.audioUrl = audioUrl == null ? "" : audioUrl;
            this.durationSec = durationSec;
            this.watchedAtMs = watchedAtMs;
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
                            o.optInt("s", 0),
                            o.optLong("t", 0L)));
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
            ENTRIES.remove(media.aid);
            ENTRIES.put(media.aid, new Entry(
                    media.aid,
                    media.author,
                    media.handle,
                    media.title,
                    media.videoUrl,
                    media.audioUrl,
                    media.durationSec,
                    System.currentTimeMillis()));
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
        ensureLoaded();
        List<Entry> list;
        synchronized (ENTRIES) {
            list = new ArrayList<>(ENTRIES.values());
        }
        Collections.reverse(list);
        if (query == null || query.trim().isEmpty()) return list;
        String q = query.trim().toLowerCase(Locale.ROOT);
        List<Entry> filtered = new ArrayList<>();
        for (Entry e : list) {
            if (e.author.toLowerCase(Locale.ROOT).contains(q)
                    || e.handle.toLowerCase(Locale.ROOT).contains(q)
                    || e.desc.toLowerCase(Locale.ROOT).contains(q)
                    || e.aid.contains(q)) {
                filtered.add(e);
            }
        }
        return filtered;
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
                    o.put("s", e.durationSec);
                    o.put("t", e.watchedAtMs);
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
