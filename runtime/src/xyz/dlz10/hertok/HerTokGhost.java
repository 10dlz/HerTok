/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Ghost & Privacy Suite: suppresses read receipts (`MarkConversationRead`), typing indicators
 * (`TypingStatusSenderTimer`), profile view telemetry (`ProfileViewerApiService.reportView`),
 * story view reporting, and archives intercepted recalled messages (`RecallMessageUpdater`).
 */
public final class HerTokGhost {
    private static final String RECALL_PREFS = "hertok_recalled_archive";
    private static final String KEY_RECALLED_JSON = "recalled_list_v1";
    private static final int MAX_ARCHIVE = 100;

    private static final AtomicInteger BLOCKED_READS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_TYPING = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_PROFILE_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_STORY_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger SAVED_RECALLS = new AtomicInteger(0);
    private static final List<RecalledItem> ARCHIVE = new ArrayList<>();
    private static volatile boolean sLoaded = false;

    public static final class RecalledItem {
        public final String sender;
        public final String convId;
        public final String preview;
        public final long savedAtMs;

        public RecalledItem(String sender, String convId, String preview, long savedAtMs) {
            this.sender = sender;
            this.convId = convId;
            this.preview = preview;
            this.savedAtMs = savedAtMs;
        }
    }

    private HerTokGhost() {}

    private static void ensureLoaded() {
        if (sLoaded) return;
        sLoaded = true;
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            SharedPreferences p = ctx.getSharedPreferences(RECALL_PREFS, Context.MODE_PRIVATE);
            String raw = p.getString(KEY_RECALLED_JSON, "");
            if (raw == null || raw.isEmpty()) return;
            JSONArray arr = new JSONArray(raw);
            synchronized (ARCHIVE) {
                ARCHIVE.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    ARCHIVE.add(new RecalledItem(
                            o.optString("s", ""),
                            o.optString("c", ""),
                            o.optString("p", ""),
                            o.optLong("t", 0L)));
                }
                SAVED_RECALLS.set(ARCHIVE.size());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void saveArchive() {
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            JSONArray arr = new JSONArray();
            synchronized (ARCHIVE) {
                for (RecalledItem it : ARCHIVE) {
                    JSONObject o = new JSONObject();
                    o.put("s", it.sender);
                    o.put("c", it.convId);
                    o.put("p", it.preview);
                    o.put("t", it.savedAtMs);
                    arr.put(o);
                }
            }
            ctx.getSharedPreferences(RECALL_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_RECALLED_JSON, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static boolean shouldGhostRead() {
        if (!HerTokConfig.isGhostRead()) return false;
        BLOCKED_READS.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostTyping() {
        if (!HerTokConfig.isGhostTyping()) return false;
        BLOCKED_TYPING.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostProfile() {
        if (!HerTokConfig.isGhostProfile()) return false;
        BLOCKED_PROFILE_VIEWS.incrementAndGet();
        return true;
    }

    public static boolean shouldGhostStoryView(int awemeType) {
        if (!HerTokConfig.isGhostStory()) return false;
        if (awemeType == 40) {
            BLOCKED_STORY_VIEWS.incrementAndGet();
            return true;
        }
        return false;
    }

    public static boolean shouldGhostStoryStats(Object statsReq) {
        if (!HerTokConfig.isGhostStory() || statsReq == null) return false;
        try {
            Method m = statsReq.getClass().getMethod("LIZ");
            Object mapObj = m.invoke(statsReq);
            if (mapObj instanceof java.util.Map<?, ?>) {
                java.util.Map<?, ?> map = (java.util.Map<?, ?>) mapObj;
                if ("40".equals(String.valueOf(map.get("aweme_type")))
                        || map.containsKey("story_consumption_type")
                        || map.containsKey("user_story_version")) {
                    BLOCKED_STORY_VIEWS.incrementAndGet();
                    return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static boolean shouldKeepRecalled() {
        return HerTokConfig.isKeepRecalled();
    }

    public static void recordRecallSuppressed(Object messageBody) {
        if (messageBody == null) return;
        ensureLoaded();
        SAVED_RECALLS.incrementAndGet();
        try {
            String rawContent = readStringReflect(messageBody, "content", "getContent");
            String preview = extractReadablePreview(rawContent);
            String convId = readStringReflect(messageBody, "conversation_id", "getConversationId");
            if (convId.isEmpty()) convId = readStringReflect(messageBody, "convId", "getConvId");
            String sender = readStringReflect(messageBody, "sender", "getSender");
            if (!sender.isEmpty()) {
                String known = HerTokBadges.lookupHandleByUid(sender);
                if (known != null && !known.isEmpty()) sender = "@" + known;
            }
            if (preview.isEmpty() && sender.isEmpty() && convId.isEmpty()) {
                preview = "Удалённое сообщение (" + messageBody.getClass().getSimpleName() + ")";
            }
            synchronized (ARCHIVE) {
                ARCHIVE.add(0, new RecalledItem(
                        sender.isEmpty() ? "Собеседник" : sender,
                        convId,
                        preview.isEmpty() ? "[Медиа или стикер]" : preview,
                        System.currentTimeMillis()));
                while (ARCHIVE.size() > MAX_ARCHIVE) {
                    ARCHIVE.remove(ARCHIVE.size() - 1);
                }
            }
            saveArchive();
        } catch (Throwable ignored) {
        }
    }

    private static String extractReadablePreview(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        if (t.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(t);
                String text = o.optString("text", "");
                if (!text.isEmpty()) return text;
                String aweTitle = o.optString("title", "");
                if (!aweTitle.isEmpty()) return aweTitle;
            } catch (Throwable ignored) {
            }
        }
        return t.length() > 260 ? t.substring(0, 260) + "…" : t;
    }

    private static String readStringReflect(Object obj, String fieldName, String methodName) {
        try {
            Field f = obj.getClass().getField(fieldName);
            Object v = f.get(obj);
            if (v != null) return String.valueOf(v);
        } catch (Throwable ignored) {
        }
        try {
            Method m = obj.getClass().getMethod(methodName);
            Object v = m.invoke(obj);
            if (v != null) return String.valueOf(v);
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static List<RecalledItem> getRecalledArchive() {
        ensureLoaded();
        synchronized (ARCHIVE) {
            return Collections.unmodifiableList(new ArrayList<>(ARCHIVE));
        }
    }

    public static int recalledArchiveCount() {
        ensureLoaded();
        synchronized (ARCHIVE) {
            return ARCHIVE.size();
        }
    }

    public static void clearRecalledArchive() {
        ensureLoaded();
        synchronized (ARCHIVE) {
            ARCHIVE.clear();
            SAVED_RECALLS.set(0);
        }
        saveArchive();
    }

    public static String summaryStats() {
        ensureLoaded();
        return "Прочтений скрыто: " + BLOCKED_READS.get()
                + " · Набор скрыт: " + BLOCKED_TYPING.get()
                + " · Профили/Истории: " + (BLOCKED_PROFILE_VIEWS.get() + BLOCKED_STORY_VIEWS.get())
                + " · Спасено удалённых: " + Math.max(SAVED_RECALLS.get(), recalledArchiveCount());
    }
}
