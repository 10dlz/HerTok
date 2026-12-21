/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;
import xyz.dlz10.hertok.plugins.HerPluginBus;
import xyz.dlz10.hertok.plugins.builtin.HerBuiltinModules;

/**
 * Ghost & Privacy Suite (v3.0.0):
 * - Suppresses read receipts, typing indicators, profile view telemetry, and story views.
 * - Intercepts recalled DM messages BOTH at protocol level and by resolving the real
 *   original message text from TikTok's local IM storage via server_message_id.
 * - Renders saved deleted messages directly inside chat bubbles in muted grey (#9A9AA6)
 *   with a crisp vector trash icon (HerVectorIcons.ICON_TRASH), plus keeps a full Studio archive.
 */
public final class HerTokGhost {
    private static final String RECALL_PREFS = "hertok_recalled_archive";
    private static final String KEY_RECALLED_JSON = "recalled_list_v1";
    private static final int MAX_ARCHIVE = 150;
    private static final int RECALLED_GREY_COLOR = 0xFF9A9AA6;
    private static final String TRASH_MARKER = "\u200B";

    private static final AtomicInteger BLOCKED_READS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_TYPING = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_PROFILE_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_STORY_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger SAVED_RECALLS = new AtomicInteger(0);
    private static final List<RecalledItem> ARCHIVE = new ArrayList<>();
    private static final Set<String> RECALLED_TEXT_LOOKUP = Collections.synchronizedSet(new LinkedHashSet<>());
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
                RECALLED_TEXT_LOOKUP.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String prev = o.optString("p", "");
                    ARCHIVE.add(new RecalledItem(
                            o.optString("s", ""),
                            o.optString("c", ""),
                            prev,
                            o.optLong("t", 0L)));
                    registerTextForChatStyling(prev);
                }
                SAVED_RECALLS.set(ARCHIVE.size());
            }
        } catch (Throwable ignored) {
        }
    }

    private static void registerTextForChatStyling(String text) {
        if (text == null) return;
        String clean = text.trim();
        if (clean.length() < 2 || clean.startsWith("[")) return;
        synchronized (RECALLED_TEXT_LOOKUP) {
            RECALLED_TEXT_LOOKUP.add(clean);
            if (RECALLED_TEXT_LOOKUP.size() > MAX_ARCHIVE) {
                RECALLED_TEXT_LOOKUP.remove(RECALLED_TEXT_LOOKUP.iterator().next());
            }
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
            if (mapObj instanceof Map<?, ?>) {
                Map<?, ?> map = (Map<?, ?>) mapObj;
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

    /** Legacy 1-arg signature retained for binary compatibility with dex_hooks. */
    public static void recordRecallSuppressed(Object messageBody) {
        recordRecallSuppressed(null, null, null, messageBody);
    }

    /**
     * Full recall interceptor called from LX/0owE;->LIZ / LIZIZ / LIZJ.
     * Resolves the ORIGINAL message from TikTok's IM DAO by server_message_id so
     * the real deleted message text is captured reliably instead of "[Медиа или стикер]".
     */
    public static void recordRecallSuppressed(
            Object updater, String explicitServerMsgId, String explicitRecallUid, Object messageBody) {
        if (updater == null && messageBody == null) return;
        ensureLoaded();
        SAVED_RECALLS.incrementAndGet();
        try {
            String serverMsgId = explicitServerMsgId != null ? explicitServerMsgId.trim() : "";
            String sender = explicitRecallUid != null ? explicitRecallUid.trim() : "";
            String convId = "";
            String rawContent = "";

            if (messageBody != null) {
                convId = readStringReflect(messageBody, "conversation_id", "getConversationId");
                if (convId.isEmpty()) convId = readStringReflect(messageBody, "convId", "getConvId");
                if (sender.isEmpty()) sender = readStringReflect(messageBody, "sender", "getSender");
                rawContent = readStringReflect(messageBody, "content", "getContent");

                // Extract s:server_message_id and s:recall_uid from MessageBody.ext map
                Map<?, ?> ext = readExtMap(messageBody);
                if (ext != null) {
                    if (serverMsgId.isEmpty()) {
                        Object smi = ext.get("s:server_message_id");
                        if (smi != null) serverMsgId = String.valueOf(smi).trim();
                    }
                    if (sender.isEmpty()) {
                        Object ruid = ext.get("s:recall_uid");
                        if (ruid != null) sender = String.valueOf(ruid).trim();
                    }
                }
            }

            // Look up the ORIGINAL message in TikTok's local IM DAO using updater.LIZ -> LJIIZILJ() -> LIZ() -> LIZIZ()
            if (updater != null && !serverMsgId.isEmpty()) {
                Object origMsg = lookupOriginalMessage(updater, serverMsgId);
                if (origMsg != null) {
                    String origContent = readStringReflect(origMsg, "content", "getContent");
                    if (!origContent.isEmpty()) rawContent = origContent;
                    String origSender = readStringReflect(origMsg, "sender", "getSender");
                    if (!origSender.isEmpty()) sender = origSender;
                    String origConv = readStringReflect(origMsg, "conversationId", "getConversationId");
                    if (!origConv.isEmpty()) convId = origConv;
                }
            }

            String preview = extractReadablePreview(rawContent);
            if (!sender.isEmpty()) {
                String known = HerTokBadges.lookupHandleByUid(sender);
                if (known != null && !known.isEmpty()) sender = "@" + known;
            }
            String finalSender = sender.isEmpty() ? "Собеседник" : sender;
            String finalPreview = preview.isEmpty() ? "[Медиа или стикер]" : preview;

            registerTextForChatStyling(finalPreview);
            synchronized (ARCHIVE) {
                // Avoid duplicate consecutive entries if both LIZ and LIZJ fire for same recall
                boolean dup = !ARCHIVE.isEmpty()
                        && finalPreview.equals(ARCHIVE.get(0).preview)
                        && (System.currentTimeMillis() - ARCHIVE.get(0).savedAtMs < 3500L);
                if (!dup) {
                    ARCHIVE.add(0, new RecalledItem(finalSender, convId, finalPreview, System.currentTimeMillis()));
                    while (ARCHIVE.size() > MAX_ARCHIVE) {
                        ARCHIVE.remove(ARCHIVE.size() - 1);
                    }
                }
            }
            saveArchive();
            HerPluginBus.dispatchMessageRecalled(convId, finalSender, finalPreview);
        } catch (Throwable ignored) {
        }
    }

    private static Object lookupOriginalMessage(Object updater, String serverMsgIdStr) {
        try {
            long msgId = Long.parseLong(serverMsgIdStr);
            Field fClient = updater.getClass().getField("LIZ");
            Object client = fClient.get(updater);
            if (client == null) return null;
            Object dbHolder = client.getClass().getMethod("LJIIZILJ").invoke(client);
            if (dbHolder == null) return null;
            Object daoBundle = dbHolder.getClass().getMethod("LIZ").invoke(dbHolder);
            if (daoBundle == null) return null;
            Object msgDao = daoBundle.getClass().getMethod("LIZIZ").invoke(daoBundle);
            if (msgDao == null) return null;
            for (Method m : msgDao.getClass().getMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && (pt[0] == long.class || pt[0] == Long.class)) {
                    String retName = m.getReturnType().getName();
                    if (retName.contains("Message") || retName.endsWith("0c9C") || retName.contains("im.core")) {
                        Object res = m.invoke(msgDao, msgId);
                        if (res != null) return res;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Map<?, ?> readExtMap(Object obj) {
        try {
            Field f = obj.getClass().getField("ext");
            Object v = f.get(obj);
            if (v instanceof Map<?, ?>) return (Map<?, ?>) v;
        } catch (Throwable ignored) {
        }
        return null;
    }

    /**
     * Styles saved deleted DM text directly in chat bubbles:
     * muted grey (#9A9AA6) + crisp vector trash icon before the message text.
     */
    public static CharSequence decorateRecalledText(Object view, CharSequence text) {
        if (text == null || text.length() < 2 || !HerTokConfig.isKeepRecalled()) return text;
        if (!HerBuiltinModules.isDeletedDmVisualEnabled()) return text;
        ensureLoaded();
        if (RECALLED_TEXT_LOOKUP.isEmpty()) return text;

        String raw = text.toString();
        if (raw.startsWith(TRASH_MARKER)) return text;
        String trimmed = raw.trim();
        if (!RECALLED_TEXT_LOOKUP.contains(trimmed)) return text;

        try {
            SpannableStringBuilder ssb = new SpannableStringBuilder();
            if (HerBuiltinModules.isDeletedDmTrashIconEnabled() && view instanceof TextView) {
                TextView tv = (TextView) view;
                int sz = Math.max(18, Math.round(tv.getTextSize() * 0.92f));
                Bitmap bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                float stroke = Math.max(1.6f, sz * 0.095f);
                HerVectorIcons.drawIcon(
                        canvas, HerVectorIcons.ICON_TRASH,
                        sz * 0.08f, sz * 0.08f, sz * 0.84f,
                        RECALLED_GREY_COLOR, false, stroke);
                BitmapDrawable dr = new BitmapDrawable(tv.getResources(), bmp);
                dr.setBounds(0, 0, sz, sz);
                ssb.append(TRASH_MARKER);
                ssb.setSpan(new ImageSpan(dr, ImageSpan.ALIGN_BASELINE), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.append(" ");
            } else {
                ssb.append(TRASH_MARKER);
            }
            int textStart = ssb.length();
            ssb.append(text);
            ssb.setSpan(new ForegroundColorSpan(RECALLED_GREY_COLOR), textStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            return ssb;
        } catch (Throwable ignored) {
            return text;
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
                String hint = o.optString("aweType", "");
                if (!hint.isEmpty()) return "[Вложение типа " + hint + "]";
            } catch (Throwable ignored) {
            }
        }
        return t.length() > 260 ? t.substring(0, 260) + "..." : t;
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
            RECALLED_TEXT_LOOKUP.clear();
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
