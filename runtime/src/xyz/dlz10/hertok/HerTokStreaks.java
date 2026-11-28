/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Clean-room DM Streaks monitor & persistence (`IStreakService` / `StreakData`): caches observed
 * streaks locally, computes expiration urgency, and feeds the Streak inspector in HerTok Studio
 * (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokStreaks {
    private static final String STREAK_PREFS = "hertok_streaks_cache";
    private static final String KEY_ENTRIES = "entries_json";

    public static final class StreakSnapshot {
        public final String convId;
        public final int count;
        public final int level;
        public final long endAtSec;
        public final long activeBeforeSec;
        public final int restoreRemaining;
        public final long observedAtMs;

        public StreakSnapshot(
                String convId,
                int count,
                int level,
                long endAtSec,
                long activeBeforeSec,
                int restoreRemaining,
                long observedAtMs) {
            this.convId = convId;
            this.count = count;
            this.level = level;
            this.endAtSec = endAtSec;
            this.activeBeforeSec = activeBeforeSec;
            this.restoreRemaining = restoreRemaining;
            this.observedAtMs = observedAtMs;
        }

        public long hoursLeft() {
            if (endAtSec <= 0L) return -1L;
            long nowSec = System.currentTimeMillis() / 1000L;
            return Math.max(0L, (endAtSec - nowSec) / 3600L);
        }
    }

    private static final Map<String, StreakSnapshot> CACHE = new ConcurrentHashMap<>();
    private static volatile boolean sLoaded = false;

    private HerTokStreaks() {}

    public static Object observeStreak(String convId, Object streakData) {
        if (!HerTokConfig.isStreaksMonitor() || convId == null || convId.isEmpty() || streakData == null) {
            return streakData;
        }
        try {
            ensureLoaded();
            int streak = readIntField(streakData, "streak", 0);
            if (streak <= 0) return streakData;
            int level = readIntObjField(streakData, "level", 0);
            long endAt = readLongField(streakData, "endAt", 0L);
            long activeBefore = readLongField(streakData, "activeBefore", 0L);
            int restoreCnt = readIntField(streakData, "remainRestoreCnt", 0);

            StreakSnapshot snap = new StreakSnapshot(
                    convId, streak, level, endAt, activeBefore, restoreCnt, System.currentTimeMillis());
            CACHE.put(convId, snap);
            persistCacheAsync();
        } catch (Throwable ignored) {
        }
        return streakData;
    }

    public static List<StreakSnapshot> getTrackedStreaks() {
        ensureLoaded();
        List<StreakSnapshot> list = new ArrayList<>(CACHE.values());
        Collections.sort(list, (a, b) -> Integer.compare(b.count, a.count));
        return list;
    }

    public static void clearTrackedStreaks() {
        CACHE.clear();
        SharedPreferences p = prefs();
        if (p != null) p.edit().remove(KEY_ENTRIES).apply();
    }

    private static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerTokStreaks.class) {
            if (sLoaded) return;
            sLoaded = true;
            try {
                SharedPreferences p = prefs();
                if (p == null) return;
                String raw = p.getString(KEY_ENTRIES, "");
                if (raw == null || raw.isEmpty()) return;
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String cid = o.optString("c", "");
                    if (cid.isEmpty()) continue;
                    CACHE.put(cid, new StreakSnapshot(
                            cid,
                            o.optInt("s", 0),
                            o.optInt("l", 0),
                            o.optLong("e", 0L),
                            o.optLong("a", 0L),
                            o.optInt("r", 0),
                            o.optLong("t", 0L)));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void persistCacheAsync() {
        try {
            SharedPreferences p = prefs();
            if (p == null) return;
            JSONArray arr = new JSONArray();
            Map<String, StreakSnapshot> snapCopy = new LinkedHashMap<>(CACHE);
            int count = 0;
            for (StreakSnapshot s : snapCopy.values()) {
                if (count++ >= 60) break;
                JSONObject o = new JSONObject();
                o.put("c", s.convId);
                o.put("s", s.count);
                o.put("l", s.level);
                o.put("e", s.endAtSec);
                o.put("a", s.activeBeforeSec);
                o.put("r", s.restoreRemaining);
                o.put("t", s.observedAtMs);
                arr.put(o);
            }
            p.edit().putString(KEY_ENTRIES, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences prefs() {
        Context ctx = HerTokConfig.getAppContext();
        return ctx != null ? ctx.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE) : null;
    }

    private static int readIntField(Object obj, String name, int def) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getInt(obj);
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static int readIntObjField(Object obj, String name, int def) {
        try {
            Field f = obj.getClass().getField(name);
            Object v = f.get(obj);
            return v instanceof Integer ? (Integer) v : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static long readLongField(Object obj, String name, long def) {
        try {
            Field f = obj.getClass().getField(name);
            return f.getLong(obj);
        } catch (Throwable ignored) {
            return def;
        }
    }
}
