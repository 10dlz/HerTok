/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StrikethroughSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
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
    private static final int RECALLED_RED_COLOR = 0xFFFF5C77;
    private static final String TRASH_MARKER = "\u200B";
    private static final String BUBBLE_PILL_TAG = "hertok_unsent_pill";
    private static final String LOCAL_EXT_RECALLED = "a:her_recalled";
    private static final String LOCAL_EXT_RECALLED_TS = "a:her_recalled_ts";

    private static final AtomicInteger BLOCKED_READS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_TYPING = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_PROFILE_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger BLOCKED_STORY_VIEWS = new AtomicInteger(0);
    private static final AtomicInteger SAVED_RECALLS = new AtomicInteger(0);
    private static final List<RecalledItem> ARCHIVE = new ArrayList<>();
    private static final Set<String> RECALLED_TEXT_LOOKUP = Collections.synchronizedSet(new LinkedHashSet<>());
    private static final Map<String, Long> RECALLED_TIME_MAP = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, Long> RECALLED_ID_TIME = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, Long> RECALLED_UUID_TIME = Collections.synchronizedMap(new LinkedHashMap<>());
    private static final Map<String, Bitmap> TRASH_BMP_CACHE = Collections.synchronizedMap(new HashMap<>());
    private static final WeakHashMap<ViewGroup, Object> ACTIVE_BUBBLE_MSGS = new WeakHashMap<>();
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());
    private static final ThreadLocal<Boolean> IN_PERSIST_INTERCEPT = new ThreadLocal<>();
    private static volatile boolean sLoaded = false;
    private static volatile Object sCachedMsgDao = null;

    public static void cacheImMsgDao(Object msgDao) {
        if (msgDao != null) sCachedMsgDao = msgDao;
    }

    public static Object getCachedImMsgDao() {
        return sCachedMsgDao;
    }

    public static final class RecalledItem {
        public final String sender;
        public final String convId;
        public final String preview;
        public final String msgId;
        public final String uuid;
        public final long savedAtMs;

        public RecalledItem(String sender, String convId, String preview, long savedAtMs) {
            this(sender, convId, preview, "", "", savedAtMs);
        }

        public RecalledItem(String sender, String convId, String preview, String msgId, String uuid, long savedAtMs) {
            this.sender = sender;
            this.convId = convId;
            this.preview = preview;
            this.msgId = msgId != null ? msgId : "";
            this.uuid = uuid != null ? uuid : "";
            this.savedAtMs = savedAtMs;
        }
    }

    private HerTokGhost() {}

    private static void ensureLoaded() {
        if (sLoaded) return;
        boolean migrated = false;
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            sLoaded = true;
            SharedPreferences p = ctx.getSharedPreferences(RECALL_PREFS, Context.MODE_PRIVATE);
            String raw = p.getString(KEY_RECALLED_JSON, "");
            if (raw == null || raw.isEmpty()) return;
            JSONArray arr = new JSONArray(raw);
            synchronized (ARCHIVE) {
                ARCHIVE.clear();
                RECALLED_TEXT_LOOKUP.clear();
                RECALLED_TIME_MAP.clear();
                RECALLED_ID_TIME.clear();
                RECALLED_UUID_TIME.clear();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String rawPrev = o.optString("p", "");
                    String cleanPrev = sanitizeArchivePreview(rawPrev);
                    if (!cleanPrev.equals(rawPrev)) migrated = true;
                    String mid = o.optString("id", "").trim();
                    String uuid = o.optString("u", "").trim();
                    long savedTs = o.optLong("t", 0L);
                    ARCHIVE.add(new RecalledItem(
                            o.optString("s", ""),
                            o.optString("c", ""),
                            cleanPrev,
                            mid,
                            uuid,
                            savedTs));
                    registerRecalledKeys(mid, uuid, cleanPrev, savedTs);
                }
                SAVED_RECALLS.set(ARCHIVE.size());
            }
            if (migrated) {
                saveArchive();
            }
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "ensureLoaded failed", t);
        }
    }

    private static String sanitizeArchivePreview(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        if (isRecallCommandPayload(t)) {
            return extractRecallMetaLabel(t);
        }
        String parsed = extractReadablePreview(t);
        return parsed.isEmpty() ? t : parsed;
    }

    private static void registerRecalledKeys(String msgId, String uuid, String text, long savedTs) {
        long ts = savedTs > 0L ? savedTs : System.currentTimeMillis();
        if (msgId != null && !msgId.isEmpty() && !"0".equals(msgId)) {
            synchronized (RECALLED_ID_TIME) {
                RECALLED_ID_TIME.put(msgId, ts);
                if (RECALLED_ID_TIME.size() > MAX_ARCHIVE) {
                    String oldest = RECALLED_ID_TIME.keySet().iterator().next();
                    RECALLED_ID_TIME.remove(oldest);
                }
            }
        }
        if (uuid != null && !uuid.isEmpty()) {
            synchronized (RECALLED_UUID_TIME) {
                RECALLED_UUID_TIME.put(uuid, ts);
                if (RECALLED_UUID_TIME.size() > MAX_ARCHIVE) {
                    String oldest = RECALLED_UUID_TIME.keySet().iterator().next();
                    RECALLED_UUID_TIME.remove(oldest);
                }
            }
        }
        registerTextForChatStyling(text, ts);
    }

    private static void registerTextForChatStyling(String text, long savedTs) {
        if (text == null) return;
        String clean = text.trim();
        if (clean.length() < 2 || clean.startsWith("[")) return;
        synchronized (RECALLED_TEXT_LOOKUP) {
            RECALLED_TEXT_LOOKUP.add(clean);
            if (savedTs > 0L) {
                RECALLED_TIME_MAP.put(clean, savedTs);
            }
            if (RECALLED_TEXT_LOOKUP.size() > MAX_ARCHIVE) {
                String oldest = RECALLED_TEXT_LOOKUP.iterator().next();
                RECALLED_TEXT_LOOKUP.remove(oldest);
                RECALLED_TIME_MAP.remove(oldest);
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
                    if (!it.msgId.isEmpty()) o.put("id", it.msgId);
                    if (!it.uuid.isEmpty()) o.put("u", it.uuid);
                    arr.put(o);
                }
            }
            ctx.getSharedPreferences(RECALL_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_RECALLED_JSON, arr.toString()).apply();
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "saveArchive failed", t);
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
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "shouldGhostStoryStats failed", t);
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
        if ((updater == null && messageBody == null) || !HerTokConfig.isKeepRecalled()) return;
        ensureLoaded();
        try {
            readRecallFromObject(updater, explicitServerMsgId, explicitRecallUid, messageBody);
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "recordRecallSuppressed failed", t);
        }
    }

    /**
     * Intercept MessageExtUpdater (LX/0ouo;->LJFF) when incoming ext carries recall flags.
     */
    public static boolean shouldSuppressExtRecall(
            Object updater, Object extMapObj, Object dJgObj, long version, Object messageBodyObj) {
        if (!HerTokConfig.isKeepRecalled()) return false;
        try {
            Map<?, ?> ext = (extMapObj instanceof Map<?, ?>) ? (Map<?, ?>) extMapObj : readMapReflect(messageBodyObj, "ext", "getExt");
            if (!hasRecallFlag(ext)) return false;

            ensureLoaded();
            String recallUid = readMapVal(ext, "s:recall_uid");
            String smi = readMapVal(ext, "s:server_message_id");
            Object sourceMsg = dJgObj != null ? dJgObj : messageBodyObj;
            String rawContent = sourceMsg != null ? readStringReflect(sourceMsg, "content", "getContent") : "";
            String sender = !recallUid.isEmpty() ? recallUid
                    : (sourceMsg != null ? readStringReflect(sourceMsg, "sender", "getSender") : "");
            String convId = sourceMsg != null ? readConvId(sourceMsg) : "";
            String uuid = sourceMsg != null ? readStringReflect(sourceMsg, "uuid", "getUuid") : "";
            int msgType = readIntReflect(sourceMsg, "msgType", "getMsgType", "message_type", -1);
            String scene = sourceMsg != null ? readStringReflect(sourceMsg, "scene", "getScene") : "";

            Object orig = (updater != null || sCachedMsgDao != null) && !smi.isEmpty()
                    ? lookupOriginalMessage(updater, smi) : null;
            if (orig != null) {
                String oc = readStringReflect(orig, "content", "getContent");
                if (!oc.isEmpty() && !isRecallCommandPayload(oc)
                        && (rawContent.isEmpty() || isRecallCommandPayload(rawContent))) {
                    rawContent = oc;
                }
                if (sender.isEmpty()) sender = readStringReflect(orig, "sender", "getSender");
                if (convId.isEmpty()) convId = readConvId(orig);
                if (uuid.isEmpty()) uuid = readStringReflect(orig, "uuid", "getUuid");
                if (msgType <= 0) msgType = readIntReflect(orig, "msgType", "getMsgType", "message_type", -1);
                if (scene.isEmpty()) scene = readStringReflect(orig, "scene", "getScene");
                stampRecalledLocalExt(orig, System.currentTimeMillis());
            }
            if (dJgObj != null) {
                stampRecalledLocalExt(dJgObj, System.currentTimeMillis());
            }
            recordPreservedRecall(convId, sender, rawContent, smi, uuid, msgType, scene, orig != null ? orig : sourceMsg);
            return true;
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "shouldSuppressExtRecall failed", t);
            return false;
        }
    }

    /**
     * Intercept RecallMsgUseCase (LX/0GIl;->LJIIIIZZ) peer recall DB update carrying LX/0DJg directly.
     */
    public static void recordRecalledMsgObj(Object feature, Object dJgObj, String tag) {
        recordRecalledMsgInternal(dJgObj);
    }

    /**
     * Intercept RecallMsgUseCase (LX/0GIl;->LIZJ) sender "Unsend" local DB mark carrying LX/0DJg directly.
     */
    public static void recordSenderRecalledMsgObj(Object feature, Object dJgObj, String tag) {
        recordRecalledMsgInternal(dJgObj);
    }

    private static void recordRecalledMsgInternal(Object dJgObj) {
        if (!HerTokConfig.isKeepRecalled() || dJgObj == null) return;
        ensureLoaded();
        try {
            String msgId = readMsgIdStr(dJgObj);
            String uuid = readStringReflect(dJgObj, "uuid", "getUuid");
            String rawContent = readStringReflect(dJgObj, "content", "getContent");
            String sender = readStringReflect(dJgObj, "sender", "getSender");
            String convId = readConvId(dJgObj);
            int msgType = readIntReflect(dJgObj, "msgType", "getMsgType", "message_type", -1);
            String scene = readStringReflect(dJgObj, "scene", "getScene");

            Map<?, ?> ext = readMapReflect(dJgObj, "ext", "getExt");
            String ruid = readMapVal(ext, "s:recall_uid");
            if (!ruid.isEmpty()) sender = ruid;

            Object resolvedMsg = dJgObj;
            if ((rawContent.isEmpty() || isRecallCommandPayload(rawContent)) && !msgId.isEmpty()) {
                Object orig = lookupOriginalMessage(null, msgId);
                if (orig != null) {
                    String oc = readStringReflect(orig, "content", "getContent");
                    if (!oc.isEmpty() && !isRecallCommandPayload(oc)) rawContent = oc;
                    if (msgType <= 0) msgType = readIntReflect(orig, "msgType", "getMsgType", "message_type", -1);
                    if (scene.isEmpty()) scene = readStringReflect(orig, "scene", "getScene");
                    resolvedMsg = orig;
                }
            }
            stampRecalledLocalExt(dJgObj, System.currentTimeMillis());
            recordPreservedRecall(convId, sender, rawContent, msgId, uuid, msgType, scene, resolvedMsg);
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "recordRecalledMsgInternal failed", t);
        }
    }

    /**
     * Synchronous DAO pre-persistence interceptor called before SQLite insert/update (LX/0Exa).
     * Captures offline/sync unsend updates: restores wiped content/attachments from existing local DB row,
     * removes s:is_recalled/s:recalled + restores AVAILABLE status (never blocking local delete-for-me),
     * and stamps a:her_recalled so the message stays in chat with a trash icon.
     */
    public static void interceptRecalledPersistence(Object msgDao, Object msgObj) {
        if (!HerTokConfig.isKeepRecalled() || msgDao == null || msgObj == null) return;
        if (Boolean.TRUE.equals(IN_PERSIST_INTERCEPT.get())) return;
        IN_PERSIST_INTERCEPT.set(Boolean.TRUE);
        try {
            if (!isMessageRecalledObj(msgObj)) return;
            ensureLoaded();

            long nowMs = System.currentTimeMillis();
            String msgId = readMsgIdStr(msgObj);
            String uuid = readStringReflect(msgObj, "uuid", "getUuid");
            String rawContent = readStringReflect(msgObj, "content", "getContent");
            int msgType = readIntReflect(msgObj, "msgType", "getMsgType", "message_type", -1);
            String scene = readStringReflect(msgObj, "scene", "getScene");

            Object existing = !msgId.isEmpty() ? lookupOriginalMessageWithDao(msgDao, msgId) : null;
            Object summarySource = msgObj;
            if (existing != null && existing != msgObj) {
                String origContent = readStringReflect(existing, "content", "getContent");
                if (!origContent.isEmpty() && !isRecallCommandPayload(origContent)
                        && (rawContent.isEmpty() || isRecallCommandPayload(rawContent))) {
                    rawContent = origContent;
                    invokeSetter(msgObj, "setContent", String.class, origContent);
                }
                Object origPb = readFieldOrMethodObj(existing, "contentPB", "getContentPB");
                Object newPb = readFieldOrMethodObj(msgObj, "contentPB", "getContentPB");
                if (origPb != null && newPb == null) {
                    try {
                        Method setPb = msgObj.getClass().getMethod("setContentPB", origPb.getClass());
                        setPb.invoke(msgObj, origPb);
                    } catch (Throwable t) {
                        HerLog.w("HerTokGhost", "setContentPB restore failed", t);
                    }
                }
                Object origAtt = readFieldOrMethodObj(existing, "attachments", "getAttachments");
                Object newAtt = readFieldOrMethodObj(msgObj, "attachments", "getAttachments");
                boolean needAtt = !(newAtt instanceof List<?>) || ((List<?>) newAtt).isEmpty();
                if (needAtt && origAtt instanceof List<?> && !((List<?>) origAtt).isEmpty()) {
                    invokeSetter(msgObj, "setAttachments", List.class, origAtt);
                }
                int origMt = readIntReflect(existing, "msgType", "getMsgType", "message_type", -1);
                if (msgType <= 0 && origMt > 0) {
                    msgType = origMt;
                    invokeSetter(msgObj, "setMsgType", int.class, origMt);
                }
                String origScene = readStringReflect(existing, "scene", "getScene");
                if (scene.isEmpty() && !origScene.isEmpty()) {
                    scene = origScene;
                    invokeSetter(msgObj, "setScene", String.class, origScene);
                }
                summarySource = existing;
            }

            clearRecalledStateOnMsg(msgObj);
            stampRecalledLocalExt(msgObj, nowMs);

            String sender = readStringReflect(msgObj, "sender", "getSender");
            Map<?, ?> ext = readMapReflect(msgObj, "ext", "getExt");
            String ruid = readMapVal(ext, "s:recall_uid");
            if (!ruid.isEmpty()) sender = ruid;
            if (sender.isEmpty() && existing != null) sender = readStringReflect(existing, "sender", "getSender");
            String convId = readConvId(msgObj);
            if (convId.isEmpty() && existing != null) convId = readConvId(existing);

            recordPreservedRecall(convId, sender, rawContent, msgId, uuid, msgType, scene, summarySource);
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "interceptRecalledPersistence failed", t);
        } finally {
            IN_PERSIST_INTERCEPT.remove();
        }
    }

    private static String readRecallFromObject(
            Object updater, String explicitServerMsgId, String explicitRecallUid, Object messageBody) {
        try {
            String serverMsgId = explicitServerMsgId != null ? explicitServerMsgId.trim() : "";
            String sender = explicitRecallUid != null ? explicitRecallUid.trim() : "";
            String convId = "";
            String rawContent = "";
            String uuid = "";
            int msgType = -1;
            String scene = "";

            if (messageBody != null) {
                convId = readConvId(messageBody);
                if (sender.isEmpty()) sender = readStringReflect(messageBody, "sender", "getSender");
                rawContent = readStringReflect(messageBody, "content", "getContent");
                uuid = readStringReflect(messageBody, "uuid", "getUuid");
                msgType = readIntReflect(messageBody, "msgType", "getMsgType", "message_type", -1);
                scene = readStringReflect(messageBody, "scene", "getScene");

                Map<?, ?> ext = readMapReflect(messageBody, "ext", "getExt");
                if (ext != null) {
                    if (serverMsgId.isEmpty()) {
                        serverMsgId = readMapVal(ext, "s:server_message_id");
                    }
                    if (sender.isEmpty()) {
                        sender = readMapVal(ext, "s:recall_uid");
                    }
                }
            }

            Object origMsg = null;
            if (!serverMsgId.isEmpty() && (updater != null || sCachedMsgDao != null)) {
                origMsg = lookupOriginalMessage(updater, serverMsgId);
                if (origMsg != null) {
                    String origContent = readStringReflect(origMsg, "content", "getContent");
                    if (!origContent.isEmpty() && !isRecallCommandPayload(origContent)) {
                        rawContent = origContent;
                    }
                    String origSender = readStringReflect(origMsg, "sender", "getSender");
                    if (!origSender.isEmpty()) sender = origSender;
                    String origConv = readConvId(origMsg);
                    if (!origConv.isEmpty()) convId = origConv;
                    String origUuid = readStringReflect(origMsg, "uuid", "getUuid");
                    if (!origUuid.isEmpty()) uuid = origUuid;
                    int origMt = readIntReflect(origMsg, "msgType", "getMsgType", "message_type", -1);
                    if (origMt > 0) msgType = origMt;
                    String origScene = readStringReflect(origMsg, "scene", "getScene");
                    if (!origScene.isEmpty()) scene = origScene;
                    stampRecalledLocalExt(origMsg, System.currentTimeMillis());
                }
            }
            recordPreservedRecall(convId, sender, rawContent, serverMsgId, uuid, msgType, scene, origMsg != null ? origMsg : messageBody);
            return rawContent;
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "readRecallFromObject failed", t);
            return "";
        }
    }

    private static void recordPreservedRecall(
            String convId, String sender, String rawContent,
            String msgId, String uuid, int msgType, String scene, Object origMsg) {
        String safeConv = convId != null ? convId.trim() : "";
        String safeSender = sender != null ? sender.trim() : "";
        String safeId = msgId != null && !"0".equals(msgId.trim()) ? msgId.trim() : "";
        String safeUuid = uuid != null ? uuid.trim() : "";

        String preview = resolveMsgPreview(rawContent, msgType, scene, origMsg);
        if (!safeSender.isEmpty()) {
            String known = HerTokBadges.lookupHandleByUid(safeSender);
            if (known != null && !known.isEmpty()) safeSender = "@" + known;
        }
        String finalSender = safeSender.isEmpty() ? HerLang.tr("Собеседник", "Contact") : safeSender;
        String finalPreview = preview.isEmpty() ? formatMediaTypeLabel(msgType, scene, origMsg) : preview;

        long nowMs = System.currentTimeMillis();
        if (rawContent != null && !rawContent.isEmpty() && !isRecallCommandPayload(rawContent)) {
            HerDmFeed.observeRawDmContent(safeConv, finalSender, rawContent);
        }
        registerRecalledKeys(safeId, safeUuid, finalPreview, nowMs);
        synchronized (ARCHIVE) {
            boolean dup = !ARCHIVE.isEmpty() && (
                    (!safeId.isEmpty() && safeId.equals(ARCHIVE.get(0).msgId))
                    || (!safeUuid.isEmpty() && safeUuid.equals(ARCHIVE.get(0).uuid))
                    || (finalPreview.equals(ARCHIVE.get(0).preview) && (nowMs - ARCHIVE.get(0).savedAtMs < 3500L)));
            if (!dup) {
                SAVED_RECALLS.incrementAndGet();
                ARCHIVE.add(0, new RecalledItem(finalSender, safeConv, finalPreview, safeId, safeUuid, nowMs));
                while (ARCHIVE.size() > MAX_ARCHIVE) {
                    ARCHIVE.remove(ARCHIVE.size() - 1);
                }
            }
        }
        saveArchive();
        notifyLiveRecalledBubbles(safeId, safeUuid, finalPreview, nowMs);
        HerPluginBus.dispatchMessageRecalled(safeConv, finalSender, finalPreview);
    }

    private static Object lookupOriginalMessage(Object updater, String serverMsgIdStr) {
        try {
            Object msgDao = null;
            if (updater != null) {
                Field fClient = updater.getClass().getField("LIZ");
                Object client = fClient.get(updater);
                if (client != null) {
                    Object dbHolder = client.getClass().getMethod("LJIIZILJ").invoke(client);
                    if (dbHolder != null) {
                        Object daoBundle = dbHolder.getClass().getMethod("LIZ").invoke(dbHolder);
                        if (daoBundle != null) {
                            Object bus = daoBundle.getClass().getMethod("LIZIZ").invoke(daoBundle);
                            if (bus != null) {
                                try {
                                    // LX/0BsB;->LJ() returns LX/0Exa (MsgDao) in TikTok 48.0.3
                                    msgDao = bus.getClass().getMethod("LJ").invoke(bus);
                                } catch (Throwable t) {
                                    HerLog.w("HerTokGhost", "daoBundle.LIZIZ().LJ() failed, using bus fallback", t);
                                    msgDao = bus;
                                }
                            }
                        }
                    }
                }
            }
            if (msgDao == null) {
                msgDao = sCachedMsgDao;
            } else {
                sCachedMsgDao = msgDao;
                HerDmFeed.cacheImMsgDao(msgDao);
            }
            return lookupOriginalMessageWithDao(msgDao, serverMsgIdStr);
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "lookupOriginalMessage failed for id=" + serverMsgIdStr, t);
        }
        return null;
    }

    private static Object lookupOriginalMessageWithDao(Object msgDao, String serverMsgIdStr) {
        if (msgDao == null || serverMsgIdStr == null || serverMsgIdStr.isEmpty()) return null;
        try {
            long msgId = Long.parseLong(serverMsgIdStr);
            try {
                Object fast = msgDao.getClass().getMethod("LJIIIIZZ", long.class).invoke(msgDao, msgId);
                if (fast != null) return fast;
            } catch (NoSuchMethodException ignored) {
                // Fall through to obfuscated signature scan below
            }

            for (Method m : msgDao.getClass().getMethods()) {
                Class<?>[] pt = m.getParameterTypes();
                if (pt.length == 1 && (pt[0] == long.class || pt[0] == Long.class)) {
                    String retName = m.getReturnType().getName();
                    if (retName.endsWith("0DJg") || retName.contains("Message")
                            || retName.endsWith("0c9C") || retName.contains("im.core")) {
                        Object res = m.invoke(msgDao, msgId);
                        if (res != null) return res;
                    }
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "lookupOriginalMessageWithDao failed for id=" + serverMsgIdStr, t);
        }
        return null;
    }

    private static boolean hasRecallFlag(Map<?, ?> ext) {
        if (ext == null || ext.isEmpty()) return false;
        return "1".equals(String.valueOf(ext.get("s:is_recalled")))
                || "true".equalsIgnoreCase(String.valueOf(ext.get("s:is_recalled")))
                || "true".equalsIgnoreCase(String.valueOf(ext.get("s:recalled")))
                || "1".equals(String.valueOf(ext.get("s:recalled")));
    }

    private static boolean isMessageRecalledObj(Object msg) {
        if (msg == null) return false;
        try {
            Method mRec = msg.getClass().getMethod("isRecalled");
            Object res = mRec.invoke(msg);
            if (res instanceof Boolean && (Boolean) res) return true;
        } catch (NoSuchMethodException ignored) {
            // Non-LX/0DJg object, inspect status/ext below
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "isRecalled reflect failed", t);
        }
        Object st = readFieldOrMethodObj(msg, "messageStatus", "getMessageStatus");
        if (st != null && String.valueOf(st).contains("RECALLED")) return true;
        return hasRecallFlag(readMapReflect(msg, "ext", "getExt"));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void clearRecalledStateOnMsg(Object msg) {
        if (msg == null) return;
        try {
            Map<?, ?> ext = readMapReflect(msg, "ext", "getExt");
            if (ext != null && hasRecallFlag(ext)) {
                Map<String, String> clean = new HashMap<>();
                for (Map.Entry<?, ?> e : ext.entrySet()) {
                    String k = String.valueOf(e.getKey());
                    if ("s:is_recalled".equals(k) || "s:recalled".equals(k)) continue;
                    if (e.getValue() != null) clean.put(k, String.valueOf(e.getValue()));
                }
                invokeSetter(msg, "setExt", Map.class, clean);
                try {
                    Field fExtStr = msg.getClass().getField("extString");
                    fExtStr.set(msg, null);
                } catch (NoSuchFieldException ignored) {
                    // Field absent on MessageBody
                }
            }
            Object st = readFieldOrMethodObj(msg, "messageStatus", "getMessageStatus");
            if (st instanceof Enum<?> && String.valueOf(st).contains("RECALLED")) {
                Enum avail = Enum.valueOf((Class<Enum>) st.getClass(), "AVAILABLE");
                invokeSetter(msg, "setMessageStatus", st.getClass(), avail);
            }
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "clearRecalledStateOnMsg failed", t);
        }
    }

    private static void stampRecalledLocalExt(Object msg, long nowMs) {
        if (msg == null) return;
        try {
            Method addLocal = msg.getClass().getMethod("addLocalExt", String.class, String.class);
            addLocal.invoke(msg, LOCAL_EXT_RECALLED, "1");
            addLocal.invoke(msg, LOCAL_EXT_RECALLED_TS, String.valueOf(nowMs));
        } catch (NoSuchMethodException ignored) {
            // Non-LX/0DJg prototype object
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "stampRecalledLocalExt failed", t);
        }
    }

    private static void invokeSetter(Object target, String name, Class<?> argCls, Object val) {
        if (target == null) return;
        try {
            target.getClass().getMethod(name, argCls).invoke(target, val);
        } catch (NoSuchMethodException ignored) {
            // Optional setter not present on target class
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "invokeSetter " + name + " failed", t);
        }
    }

    private static Object readFieldOrMethodObj(Object obj, String fieldName, String methodName) {
        if (obj == null) return null;
        try {
            Field f = obj.getClass().getField(fieldName);
            return f.get(obj);
        } catch (NoSuchFieldException ignored) {
            // Try getter method next
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "readField " + fieldName + " failed", t);
        }
        try {
            Method m = obj.getClass().getMethod(methodName);
            return m.invoke(obj);
        } catch (NoSuchMethodException ignored) {
            // Absent on this type
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "invoke " + methodName + " failed", t);
        }
        return null;
    }

    private static Map<?, ?> readMapReflect(Object obj, String fieldName, String methodName) {
        Object v = readFieldOrMethodObj(obj, fieldName, methodName);
        return (v instanceof Map<?, ?>) ? (Map<?, ?>) v : null;
    }

    private static String readMapVal(Map<?, ?> map, String key) {
        if (map == null) return "";
        Object v = map.get(key);
        return v != null ? String.valueOf(v).trim() : "";
    }

    private static int readIntReflect(Object obj, String f1, String m1, String f2, int def) {
        if (obj == null) return def;
        Object v = readFieldOrMethodObj(obj, f1, m1);
        if (v instanceof Number) return ((Number) v).intValue();
        if (f2 != null && !f2.isEmpty()) {
            Object v2 = readFieldOrMethodObj(obj, f2, f2);
            if (v2 instanceof Number) return ((Number) v2).intValue();
        }
        return def;
    }

    private static String readMsgIdStr(Object obj) {
        if (obj == null) return "";
        Object v = readFieldOrMethodObj(obj, "msgId", "getMsgId");
        if (v instanceof Number && ((Number) v).longValue() > 0L) {
            return String.valueOf(((Number) v).longValue());
        }
        return readStringReflect(obj, "server_message_id", "getServerMessageId");
    }

    private static String readConvId(Object obj) {
        if (obj == null) return "";
        String c = readStringReflect(obj, "conversationId", "getConversationId");
        if (c.isEmpty()) c = readStringReflect(obj, "conversation_id", "getConvId");
        return c;
    }

    /**
     * Styles saved unsent DM text directly in chat bubbles:
     * muted color / badge + crisp vector trash icon before the message text.
     */
    public static CharSequence decorateRecalledText(Object view, CharSequence text) {
        return decorateRecalledTextInternal(view, text, 0L, false);
    }

    private static CharSequence decorateRecalledTextInternal(
            Object view, CharSequence text, long explicitTs, boolean forceDecorate) {
        if (text == null || text.length() == 0 || !HerTokConfig.isKeepRecalled()) return text;
        if (!HerBuiltinModules.isDeletedDmVisualEnabled()) return text;
        ensureLoaded();

        String raw = text.toString();
        if (raw.startsWith(TRASH_MARKER)) return text;
        String trimmed = raw.trim();
        if (!forceDecorate) {
            if (trimmed.length() < 2 || !RECALLED_TEXT_LOOKUP.contains(trimmed)) return text;
        }

        try {
            String style = HerTokConfig.getRecalledStyle();
            boolean isRed = "badge_red".equalsIgnoreCase(style);
            boolean isStrike = "strike".equalsIgnoreCase(style);
            int tintColor = isRed ? RECALLED_RED_COLOR : RECALLED_GREY_COLOR;

            SpannableStringBuilder ssb = new SpannableStringBuilder();
            if (HerBuiltinModules.isDeletedDmTrashIconEnabled() && view instanceof TextView) {
                TextView tv = (TextView) view;
                int sz = Math.max(20, Math.round(tv.getTextSize() * 0.96f));
                Bitmap bmp = getTrashBitmap(sz, tintColor);
                BitmapDrawable dr = new BitmapDrawable(tv.getResources(), bmp);
                dr.setBounds(0, 0, sz, sz);
                ssb.append(TRASH_MARKER);
                int align = Build.VERSION.SDK_INT >= 29 ? ImageSpan.ALIGN_CENTER : ImageSpan.ALIGN_BASELINE;
                ssb.setSpan(new ImageSpan(dr, align), 0, 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                ssb.append(" ");
            } else {
                ssb.append(TRASH_MARKER);
            }
            if (isRed) {
                int tagStart = ssb.length();
                ssb.append(HerLang.tr("Отменено · ", "Unsent · "));
                ssb.setSpan(new ForegroundColorSpan(RECALLED_RED_COLOR), tagStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int textStart = ssb.length();
            ssb.append(text);
            int textEnd = ssb.length();
            ssb.setSpan(new ForegroundColorSpan(isRed ? RECALLED_GREY_COLOR : tintColor),
                    textStart, textEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (isStrike) {
                ssb.setSpan(new StrikethroughSpan(), textStart, textEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            if (HerTokConfig.isRecalledShowTime()) {
                Long ts = explicitTs > 0L ? explicitTs : RECALLED_TIME_MAP.get(trimmed);
                if (ts != null && ts > 0L) {
                    String hhmm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(ts));
                    int metaStart = ssb.length();
                    ssb.append("  (").append(hhmm).append(")");
                    ssb.setSpan(new ForegroundColorSpan(0x999A9AA6), metaStart, ssb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            return ssb;
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "decorateRecalledText failed", t);
            return text;
        }
    }

    private static Bitmap getTrashBitmap(int sz, int tintColor) {
        String key = sz + ":" + tintColor;
        Bitmap cached = TRASH_BMP_CACHE.get(key);
        if (cached != null && !cached.isRecycled()) return cached;
        Bitmap bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        float stroke = Math.max(1.7f, sz * 0.095f);
        HerVectorIcons.drawIcon(
                canvas, HerVectorIcons.ICON_TRASH,
                sz * 0.07f, sz * 0.07f, sz * 0.86f,
                tintColor, false, stroke);
        if (TRASH_BMP_CACHE.size() > 16) {
            TRASH_BMP_CACHE.clear();
        }
        TRASH_BMP_CACHE.put(key, bmp);
        return bmp;
    }

    /**
     * Assem bind hook from IMSkeletonLayoutReusedUISlotAssem / SkeletonLayoutReusedUISlotAssem.
     * Guarantees trash icon marks BOTH text and non-text (sticker, video, photo, audio) unsent bubbles,
     * and cleans up recycled normal cells so the trash icon never leaks to non-unsent messages.
     */
    public static void onChatBubbleBind(Object assem, Object item) {
        if (assem == null || item == null) return;
        ViewGroup bubbleFrame = resolveBubbleFrame(assem);
        if (bubbleFrame == null) return;

        Object msg = resolveMsgFromSkeletonItem(item);
        synchronized (ACTIVE_BUBBLE_MSGS) {
            if (msg != null) {
                ACTIVE_BUBBLE_MSGS.put(bubbleFrame, msg);
            } else {
                ACTIVE_BUBBLE_MSGS.remove(bubbleFrame);
            }
        }

        if (msg == null || !HerTokConfig.isKeepRecalled() || !HerBuiltinModules.isDeletedDmVisualEnabled()) {
            resetBubbleOverlay(bubbleFrame);
            return;
        }
        ensureLoaded();

        long savedTs = resolveMatchedRecalledTs(msg);
        if (savedTs <= 0L) {
            resetBubbleOverlay(bubbleFrame);
            return;
        }
        applyRecalledUiToBubble(bubbleFrame, msg, savedTs, false);
    }

    private static ViewGroup resolveBubbleFrame(Object assem) {
        for (String mName : new String[]{"es", "Mr", "getContentView", "getContainerView"}) {
            try {
                Method m = assem.getClass().getMethod(mName);
                Object v = m.invoke(assem);
                if (v instanceof ViewGroup) return (ViewGroup) v;
            } catch (NoSuchMethodException ignored) {
                // Method specific to another Assem subclass
            } catch (Throwable t) {
                HerLog.w("HerTokGhost", "resolveBubbleFrame " + mName + " failed", t);
            }
        }
        return null;
    }

    private static Object resolveMsgFromSkeletonItem(Object item) {
        try {
            Method lji = item.getClass().getMethod("LJIILIIL");
            Object oei = lji.invoke(item);
            if (oei == null) return null;
            Field f1 = oei.getClass().getField("LIZ");
            Object oen = f1.get(oei);
            if (oen == null) return null;
            Field f2 = oen.getClass().getField("LIZ");
            return f2.get(oen);
        } catch (NoSuchMethodException | NoSuchFieldException ignored) {
            // Item type does not implement LX/0OFq
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "resolveMsgFromSkeletonItem failed", t);
        }
        return null;
    }

    private static long resolveMatchedRecalledTs(Object msg) {
        String idStr = readMsgIdStr(msg);
        if (!idStr.isEmpty()) {
            Long ts = RECALLED_ID_TIME.get(idStr);
            if (ts != null && ts > 0L) return ts;
        }
        String uuid = readStringReflect(msg, "uuid", "getUuid");
        if (!uuid.isEmpty()) {
            Long ts = RECALLED_UUID_TIME.get(uuid);
            if (ts != null && ts > 0L) return ts;
        }
        Map<?, ?> localExt = readMapReflect(msg, "localExt", "getLocalExt");
        if (localExt != null && "1".equals(String.valueOf(localExt.get(LOCAL_EXT_RECALLED)))) {
            try {
                String rawTs = readMapVal(localExt, LOCAL_EXT_RECALLED_TS);
                if (!rawTs.isEmpty()) return Long.parseLong(rawTs);
            } catch (NumberFormatException ignored) {
                // Use current time if localExt timestamp is malformed
            }
            return System.currentTimeMillis();
        }
        if (isMessageRecalledObj(msg)) {
            return System.currentTimeMillis();
        }
        int mt = readIntReflect(msg, "msgType", "getMsgType", "message_type", -1);
        if (mt == 7) {
            String prev = extractReadablePreview(readStringReflect(msg, "content", "getContent")).trim();
            if (prev.length() >= 2 && RECALLED_TEXT_LOOKUP.contains(prev)) {
                Long ts = RECALLED_TIME_MAP.get(prev);
                return (ts != null && ts > 0L) ? ts : System.currentTimeMillis();
            }
        }
        return 0L;
    }

    private static void resetBubbleOverlay(ViewGroup bubbleFrame) {
        View pill = bubbleFrame.findViewWithTag(BUBBLE_PILL_TAG);
        if (pill != null) {
            pill.setVisibility(View.GONE);
        }
        for (int i = 0; i < bubbleFrame.getChildCount(); i++) {
            View child = bubbleFrame.getChildAt(i);
            if (BUBBLE_PILL_TAG.equals(child.getTag())) continue;
            if (child.getAlpha() != 1f) {
                child.setAlpha(1f);
            }
        }
    }

    private static void applyRecalledUiToBubble(
            ViewGroup bubbleFrame, Object msg, long savedTs, boolean animatePop) {
        if (!HerBuiltinModules.isDeletedDmVisualEnabled()) {
            resetBubbleOverlay(bubbleFrame);
            return;
        }
        int mt = readIntReflect(msg, "msgType", "getMsgType", "message_type", -1);
        String msgBodyText = mt == 7
                ? extractReadablePreview(readStringReflect(msg, "content", "getContent")).trim()
                : "";

        TextView alreadyStyledTv = null;
        TextView candidatePrimaryTv = null;
        ArrayList<TextView> collected = new ArrayList<>(6);
        collectTextViews(bubbleFrame, collected);
        for (TextView tv : collected) {
            CharSequence cs = tv.getText();
            if (cs == null || cs.length() == 0) continue;
            String s = cs.toString();
            if (s.startsWith(TRASH_MARKER)) {
                alreadyStyledTv = tv;
                break;
            }
            String st = s.trim();
            if (!msgBodyText.isEmpty() && st.equals(msgBodyText)) {
                candidatePrimaryTv = tv;
            } else if (mt == 7 && candidatePrimaryTv == null && st.length() >= 2 && !st.matches("\\d{1,2}:\\d{2}")) {
                candidatePrimaryTv = tv;
            }
        }

        if (alreadyStyledTv != null) {
            resetBubbleOverlay(bubbleFrame);
            return;
        }
        if (candidatePrimaryTv != null && mt == 7) {
            CharSequence styled = decorateRecalledTextInternal(candidatePrimaryTv, candidatePrimaryTv.getText(), savedTs, true);
            if (styled != null && styled.toString().startsWith(TRASH_MARKER)) {
                candidatePrimaryTv.setText(styled);
                resetBubbleOverlay(bubbleFrame);
                return;
            }
        }

        // Non-text bubble (sticker 1805, video, photo, audio) or rich card without inline text prefix:
        // Show compact, non-clickable floating trash pill anchored in corner of FrameLayout (LX/0O80).
        for (int i = 0; i < bubbleFrame.getChildCount(); i++) {
            View child = bubbleFrame.getChildAt(i);
            if (BUBBLE_PILL_TAG.equals(child.getTag())) continue;
            child.setAlpha(0.84f);
        }
        if (bubbleFrame instanceof FrameLayout) {
            ensureBubbleTrashPill((FrameLayout) bubbleFrame, savedTs, animatePop);
        }
    }

    private static void collectTextViews(View root, List<TextView> out) {
        if (root == null || BUBBLE_PILL_TAG.equals(root.getTag())) return;
        if (root instanceof TextView) {
            if (root.getVisibility() == View.VISIBLE) out.add((TextView) root);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) root;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectTextViews(vg.getChildAt(i), out);
            }
        }
    }

    private static void ensureBubbleTrashPill(FrameLayout frame, long savedTs, boolean animatePop) {
        Context ctx = frame.getContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        String style = HerTokConfig.getRecalledStyle();
        boolean isRed = "badge_red".equalsIgnoreCase(style);
        boolean isStrike = "strike".equalsIgnoreCase(style);
        int icoCol = isRed ? RECALLED_RED_COLOR : 0xFFE6E8F0;

        LinearLayout pill = null;
        View existing = frame.findViewWithTag(BUBBLE_PILL_TAG);
        if (existing instanceof LinearLayout) {
            pill = (LinearLayout) existing;
        } else {
            pill = new LinearLayout(ctx);
            pill.setTag(BUBBLE_PILL_TAG);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setClickable(false);
            pill.setFocusable(false);
            pill.setFocusableInTouchMode(false);
            pill.setPadding(Math.round(7 * d), Math.round(3.5f * d), Math.round(8 * d), Math.round(3.5f * d));

            ImageView iv = new ImageView(ctx);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(12.5f * d), Math.round(12.5f * d));
            ilp.rightMargin = Math.round(4 * d);
            pill.addView(iv, ilp);

            TextView tv = new TextView(ctx);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            pill.addView(tv);

            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            flp.gravity = Gravity.TOP | Gravity.END;
            int m = Math.round(6 * d);
            flp.setMargins(m, m, m, m);
            frame.addView(pill, flp);
        }

        int bgCol = isRed ? 0xD838131E : 0xD4171923;
        int strokeCol = isRed ? 0x99FF5C77 : 0x66FFFFFF;
        pill.setBackground(HerMaxShapes.pill(bgCol, strokeCol, Math.max(1f, 0.8f * d)));
        pill.setVisibility(View.VISIBLE);

        if (pill.getChildCount() >= 2
                && pill.getChildAt(0) instanceof ImageView
                && pill.getChildAt(1) instanceof TextView) {
            ImageView iv = (ImageView) pill.getChildAt(0);
            TextView tv = (TextView) pill.getChildAt(1);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_TRASH, icoCol, false));
            String lbl = HerLang.tr("Отменено", "Unsent");
            if (HerTokConfig.isRecalledShowTime() && savedTs > 0L) {
                lbl = lbl + " · " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(savedTs));
            }
            SpannableStringBuilder sb = new SpannableStringBuilder(lbl);
            if (isStrike) {
                sb.setSpan(new StrikethroughSpan(), 0, lbl.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            tv.setText(sb);
            tv.setTextColor(isRed ? 0xFFFFD5DE : 0xFFF2F4F8);
        }

        if (animatePop) {
            pill.setScaleX(0.75f);
            pill.setScaleY(0.75f);
            pill.animate().scaleX(1f).scaleY(1f)
                    .setDuration(220L)
                    .setInterpolator(new OvershootInterpolator(1.6f))
                    .start();
        } else {
            pill.setScaleX(1f);
            pill.setScaleY(1f);
        }
    }

    private static void notifyLiveRecalledBubbles(
            final String msgId, final String uuid, final String preview, final long savedTs) {
        MAIN_HANDLER.post(() -> {
            ArrayList<Map.Entry<ViewGroup, Object>> entries;
            synchronized (ACTIVE_BUBBLE_MSGS) {
                entries = new ArrayList<>(ACTIVE_BUBBLE_MSGS.entrySet());
            }
            for (Map.Entry<ViewGroup, Object> e : entries) {
                ViewGroup frame = e.getKey();
                Object msg = e.getValue();
                if (frame == null || msg == null || !frame.isAttachedToWindow()) continue;
                String bId = readMsgIdStr(msg);
                String bUuid = readStringReflect(msg, "uuid", "getUuid");
                boolean hit = (!msgId.isEmpty() && msgId.equals(bId))
                        || (!uuid.isEmpty() && uuid.equals(bUuid));
                if (!hit && preview != null && preview.length() >= 2 && !preview.startsWith("[")) {
                    String bp = extractReadablePreview(readStringReflect(msg, "content", "getContent")).trim();
                    if (preview.equals(bp)) hit = true;
                }
                if (hit) {
                    stampRecalledLocalExt(msg, savedTs);
                    applyRecalledUiToBubble(frame, msg, savedTs, true);
                }
            }
        });
    }

    /**
     * Live interactive Anti-Delete DM chat preview card from "dlzher":
     * - Message 1 (Deleted): "Сервак картошка" styled with selected preset + trash icon + optional time
     * - Message 2 (Normal):  "Сервак не картошка" right below for clear visual contrast.
     */
    public static final class AntiDeletePreview {
        public final LinearLayout root;
        private final LinearLayout deletedBubble;
        private final ImageView trashIv;
        private final TextView deletedBadgeTv;
        private final TextView deletedMsgTv;
        private final TextView deletedMetaTv;
        private final TextView statusPillTv;
        private final Context ctx;
        private final HerTokTheme theme;
        private final float d;

        AntiDeletePreview(Context ctx, HerTokTheme theme) {
            this.ctx = ctx;
            this.theme = theme;
            this.d = ctx.getResources().getDisplayMetrics().density;

            root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            float cardRad = HerMaxShapes.styleCardRadiusPx(theme, d);
            if (theme.isIosGlass()) {
                root.setBackground(HerMaxShapes.iosGlassCorners(
                        theme.surfaceCard, theme.strokeSubtle, theme.isDark, d,
                        cardRad, cardRad, cardRad, cardRad));
            } else if (theme.isMinimal()) {
                root.setBackground(HerMaxShapes.rounded(
                        theme.surfaceCard, theme.strokeSubtle, Math.max(1f, 0.9f * d), cardRad));
            } else {
                root.setBackground(HerMaxShapes.herStoreHeroDrawable(
                        ctx, theme.surfaceCard, theme.primaryAccent, theme.secondaryContainer, theme.strokeSubtle, cardRad));
            }
            root.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(15 * d));

            // Header: dlzher avatar + title + Anti-Delete pill
            LinearLayout hdr = new LinearLayout(ctx);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.setPadding(0, 0, 0, Math.round(11 * d));

            HerAvatarShapes.ShapedAvatarView av = new HerAvatarShapes.ShapedAvatarView(ctx);
            av.setShape(HerTokConfig.getAvatarShape());
            av.setFillColor(theme.primaryContainer);
            av.setLetterColor(theme.onPrimaryContainer);
            av.setInitials("D");
            hdr.addView(av, new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d)));

            LinearLayout nameCol = new LinearLayout(ctx);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ncLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ncLp.leftMargin = Math.round(10 * d);

            TextView peerName = new TextView(ctx);
            peerName.setText("dlzher");
            peerName.setTextColor(theme.textPrimary);
            peerName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            peerName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameCol.addView(peerName);

            LinearLayout subRow = new LinearLayout(ctx);
            subRow.setOrientation(LinearLayout.HORIZONTAL);
            subRow.setGravity(Gravity.CENTER_VERTICAL);
            View dot = new View(ctx);
            dot.setBackground(HerMaxShapes.pill(theme.success, 0, 0f));
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(Math.round(6.5f * d), Math.round(6.5f * d));
            dotLp.rightMargin = Math.round(6 * d);
            subRow.addView(dot, dotLp);

            TextView subTv = new TextView(ctx);
            subTv.setText(HerLang.tr("В сети · Пример анти-отмены", "Online · Anti-Unsend preview"));
            subTv.setTextColor(theme.success);
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            subRow.addView(subTv);
            nameCol.addView(subRow);
            hdr.addView(nameCol, ncLp);

            statusPillTv = new TextView(ctx);
            statusPillTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            statusPillTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            statusPillTv.setPadding(Math.round(10 * d), Math.round(4 * d), Math.round(10 * d), Math.round(4 * d));
            hdr.addView(statusPillTv);
            root.addView(hdr);

            View div = new View(ctx);
            div.setBackgroundColor(theme.hairline);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Math.round(0.7f * d)));
            dvLp.bottomMargin = Math.round(11 * d);
            root.addView(div, dvLp);

            float bRad = theme.isMinimal() ? 10 * d : 17 * d;
            float bTail = theme.isMinimal() ? 4 * d : 5 * d;

            // Message 1 from dlzher — DELETED: "Сервак картошка"
            deletedBubble = new LinearLayout(ctx);
            deletedBubble.setOrientation(LinearLayout.VERTICAL);
            deletedBubble.setPadding(Math.round(13 * d), Math.round(9 * d), Math.round(13 * d), Math.round(9 * d));

            LinearLayout delTopRow = new LinearLayout(ctx);
            delTopRow.setOrientation(LinearLayout.HORIZONTAL);
            delTopRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView delSender = new TextView(ctx);
            delSender.setText("dlzher");
            delSender.setTextColor(RECALLED_GREY_COLOR);
            delSender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            delSender.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            delTopRow.addView(delSender);

            deletedBadgeTv = new TextView(ctx);
            deletedBadgeTv.setText(HerLang.tr("Отменено", "Unsent"));
            deletedBadgeTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            deletedBadgeTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            deletedBadgeTv.setPadding(Math.round(6 * d), Math.round(1.5f * d), Math.round(6 * d), Math.round(1.5f * d));
            LinearLayout.LayoutParams dbLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dbLp.leftMargin = Math.round(6 * d);
            delTopRow.addView(deletedBadgeTv, dbLp);
            deletedBubble.addView(delTopRow);

            LinearLayout delMsgRow = new LinearLayout(ctx);
            delMsgRow.setOrientation(LinearLayout.HORIZONTAL);
            delMsgRow.setGravity(Gravity.CENTER_VERTICAL);
            delMsgRow.setPadding(0, Math.round(4 * d), 0, 0);

            trashIv = new ImageView(ctx);
            LinearLayout.LayoutParams tiLp = new LinearLayout.LayoutParams(Math.round(15 * d), Math.round(15 * d));
            tiLp.rightMargin = Math.round(6 * d);
            delMsgRow.addView(trashIv, tiLp);

            deletedMsgTv = new TextView(ctx);
            deletedMsgTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            deletedMsgTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            delMsgRow.addView(deletedMsgTv);
            deletedBubble.addView(delMsgRow);

            deletedMetaTv = new TextView(ctx);
            deletedMetaTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            deletedMetaTv.setTextColor(0x999A9AA6);
            deletedMetaTv.setPadding(0, Math.round(3 * d), 0, 0);
            deletedBubble.addView(deletedMetaTv);

            LinearLayout.LayoutParams m1Lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            m1Lp.bottomMargin = Math.round(8 * d);
            root.addView(deletedBubble, m1Lp);

            // Message 2 from dlzher — NORMAL (NOT deleted): "Сервак не картошка"
            LinearLayout normalBubble = new LinearLayout(ctx);
            normalBubble.setOrientation(LinearLayout.VERTICAL);
            normalBubble.setBackground(HerMaxShapes.corners(
                    theme.surfaceElevated,
                    theme.isMinimal() ? theme.strokeSubtle : 0,
                    theme.isMinimal() ? Math.max(1f, 0.7f * d) : 0f,
                    bRad, bRad, bRad, bTail));
            normalBubble.setPadding(Math.round(13 * d), Math.round(9 * d), Math.round(13 * d), Math.round(9 * d));

            TextView normSender = new TextView(ctx);
            normSender.setText("dlzher");
            normSender.setTextColor(theme.accent);
            normSender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            normSender.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            normalBubble.addView(normSender);

            TextView normText = new TextView(ctx);
            normText.setText(HerLang.tr("Сервак не картошка", "Not potato server"));
            normText.setTextColor(theme.textPrimary);
            normText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            normText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            normText.setPadding(0, Math.round(2 * d), 0, 0);
            normalBubble.addView(normText);

            TextView normMeta = new TextView(ctx);
            normMeta.setText(HerLang.tr("14:22 · Не отменено", "14:22 · Not unsent"));
            normMeta.setTextColor(theme.textSecondary);
            normMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            normMeta.setPadding(0, Math.round(2 * d), 0, 0);
            normalBubble.addView(normMeta);

            root.addView(normalBubble, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            update(false);
            HerMotion.touch(root);
            root.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                update(true);
            });
        }

        public void update(boolean animate) {
            boolean enabled = HerTokConfig.isKeepRecalled();
            String style = HerTokConfig.getRecalledStyle();
            boolean showTime = HerTokConfig.isRecalledShowTime();
            boolean isRed = "badge_red".equalsIgnoreCase(style);
            boolean isStrike = "strike".equalsIgnoreCase(style);

            statusPillTv.setText(enabled ? HerLang.tr("Спасено", "Saved") : HerLang.tr("Выкл", "Off"));
            statusPillTv.setTextColor(enabled ? theme.onPrimaryContainer : theme.textSecondary);
            statusPillTv.setBackground(HerMaxShapes.pill(
                    enabled ? theme.primaryContainer : theme.surfaceElevated, 0, 0f));

            float bRad = theme.isMinimal() ? 10 * d : 17 * d;
            float bTail = theme.isMinimal() ? 4 * d : 5 * d;
            int bgCol = isRed
                    ? (theme.isDark ? 0x33FF5C77 : 0x22FF5C77)
                    : (theme.isDark ? 0xFF23252C : 0xFFE6E8EE);
            int strokeCol = isRed ? 0x66FF5C77 : 0x339A9AA6;
            deletedBubble.setBackground(HerMaxShapes.corners(
                    bgCol, strokeCol, Math.max(1f, 0.85f * d), bRad, bRad, bRad, bTail));
            deletedBubble.setAlpha(enabled ? 1f : 0.48f);

            int icoCol = isRed ? RECALLED_RED_COLOR : RECALLED_GREY_COLOR;
            trashIv.setVisibility(enabled ? View.VISIBLE : View.GONE);
            trashIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_TRASH, icoCol, false));

            deletedBadgeTv.setText(enabled ? HerLang.tr("Отменено", "Unsent") : HerLang.tr("Будет стёрто", "Will erase"));
            deletedBadgeTv.setTextColor(isRed ? RECALLED_RED_COLOR : RECALLED_GREY_COLOR);
            deletedBadgeTv.setBackground(HerMaxShapes.pill(
                    isRed ? 0x2AFF5C77 : 0x229A9AA6, 0, 0f));

            SpannableStringBuilder msg = new SpannableStringBuilder(
                    enabled ? HerLang.tr("Сервак картошка", "Potato server") : HerLang.tr("Отправка отменена", "Message unsent"));
            msg.setSpan(new ForegroundColorSpan(isRed ? theme.textPrimary : RECALLED_GREY_COLOR),
                    0, msg.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            if (enabled && isStrike) {
                msg.setSpan(new StrikethroughSpan(), 0, msg.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            deletedMsgTv.setText(msg);

            deletedMetaTv.setText(enabled
                    ? (showTime ? HerLang.tr("14:21 · Отменено в 14:22", "14:21 · Unsent at 14:22")
                            : HerLang.tr("Отмена отправки собеседником", "Unsent by sender"))
                    : HerLang.tr("Включи анти-отмену ниже", "Enable Anti-Unsend below"));

            if (animate) {
                deletedBubble.setScaleX(0.92f);
                deletedBubble.setScaleY(0.92f);
                deletedBubble.animate()
                        .scaleX(1f).scaleY(1f)
                        .setDuration(240L)
                        .setInterpolator(new OvershootInterpolator(1.5f))
                        .start();
            }
        }
    }

    public static AntiDeletePreview createAntiDeletePreview(Context ctx, HerTokTheme theme) {
        return new AntiDeletePreview(ctx, theme);
    }

    private static boolean isRecallCommandPayload(String raw) {
        if (raw == null) return false;
        String t = raw.trim();
        if (!t.startsWith("{")) return false;
        try {
            JSONObject o = new JSONObject(t);
            if (o.has("server_message_id")
                    && !o.has("text")
                    && !o.has("tips")
                    && !o.has("sticker_info")
                    && !o.has("aweme_info")
                    && !o.has("url_list")) {
                return true;
            }
        } catch (Throwable ignored) {
            // Non-JSON payload is handled as plain text
        }
        return false;
    }

    private static String extractRecallMetaLabel(String rawCommandJson) {
        try {
            JSONObject o = new JSONObject(rawCommandJson.trim());
            int mt = o.optInt("msg_type", -1);
            String scene = o.optString("scene", "");
            return formatMediaTypeLabel(mt, scene, null);
        } catch (Throwable t) {
            HerLog.w("HerTokGhost", "extractRecallMetaLabel failed", t);
            return HerLang.tr("[Медиа или стикер]", "[Media or sticker]");
        }
    }

    private static String resolveMsgPreview(String rawContent, int msgType, String scene, Object origMsg) {
        if (rawContent != null && !rawContent.trim().isEmpty() && !isRecallCommandPayload(rawContent)) {
            String prev = extractReadablePreview(rawContent);
            if (!prev.isEmpty()) return prev;
        }
        if (origMsg != null) {
            String oc = readStringReflect(origMsg, "content", "getContent");
            if (!oc.isEmpty() && !isRecallCommandPayload(oc)) {
                String prev = extractReadablePreview(oc);
                if (!prev.isEmpty()) return prev;
            }
            if (msgType <= 0) msgType = readIntReflect(origMsg, "msgType", "getMsgType", "message_type", -1);
            if (scene == null || scene.isEmpty()) scene = readStringReflect(origMsg, "scene", "getScene");
        }
        if (isRecallCommandPayload(rawContent)) {
            return extractRecallMetaLabel(rawContent);
        }
        return formatMediaTypeLabel(msgType, scene, origMsg);
    }

    private static String formatMediaTypeLabel(int msgType, String scene, Object msgObj) {
        String sLow = scene != null ? scene.toLowerCase(Locale.US) : "";
        if (sLow.contains("sticker") || sLow.contains("gif") || msgType == 1805 || msgType == 5) {
            return HerLang.tr("[Стикер]", "[Sticker]");
        }
        if (sLow.contains("audio") || sLow.contains("voice") || msgType == 17 || msgType == 1002) {
            return HerLang.tr("[Голосовое сообщение]", "[Voice message]");
        }
        if (sLow.contains("video") || sLow.contains("aweme") || msgType == 8) {
            return HerLang.tr("[Видео]", "[Video]");
        }
        if (sLow.contains("image") || sLow.contains("photo") || msgType == 15 || msgType == 1020) {
            return HerLang.tr("[Фото]", "[Photo]");
        }
        if (msgObj != null) {
            Object att = readFieldOrMethodObj(msgObj, "attachments", "getAttachments");
            if (att instanceof List<?> && !((List<?>) att).isEmpty()) {
                String attStr = String.valueOf(((List<?>) att).get(0)).toLowerCase(Locale.US);
                if (attStr.contains("audio") || attStr.contains(".m4a") || attStr.contains("voice")) {
                    return HerLang.tr("[Голосовое сообщение]", "[Voice message]");
                }
                if (attStr.contains("video") || attStr.contains(".mp4")) {
                    return HerLang.tr("[Видео]", "[Video]");
                }
                if (attStr.contains("sticker") || attStr.contains(".webp") || attStr.contains("giphy")) {
                    return HerLang.tr("[Стикер]", "[Sticker]");
                }
                if (attStr.contains("image") || attStr.contains(".jpg") || attStr.contains(".png")) {
                    return HerLang.tr("[Фото]", "[Photo]");
                }
            }
            Object pb = readFieldOrMethodObj(msgObj, "contentPB", "getContentPB");
            if (pb != null) {
                try {
                    byte[] bytes = (byte[]) pb.getClass().getMethod("toByteArray").invoke(pb);
                    if (bytes != null && bytes.length > 0) {
                        int cap = Math.min(bytes.length, 512);
                        String hint = new String(bytes, 0, cap, StandardCharsets.US_ASCII).toLowerCase(Locale.US);
                        if (hint.contains("sticker") || hint.contains("giphy") || hint.contains(".webp")) {
                            return HerLang.tr("[Стикер]", "[Sticker]");
                        }
                        if (hint.contains("audio") || hint.contains("voice") || hint.contains(".m4a")) {
                            return HerLang.tr("[Голосовое сообщение]", "[Voice message]");
                        }
                        if (hint.contains("aweme") || hint.contains("video") || hint.contains(".mp4")) {
                            return HerLang.tr("[Видео]", "[Video]");
                        }
                        if (hint.contains("image") || hint.contains("photo")) {
                            return HerLang.tr("[Фото]", "[Photo]");
                        }
                    }
                } catch (Throwable t) {
                    HerLog.w("HerTokGhost", "contentPB inspection failed", t);
                }
            }
        }
        return HerLang.tr("[Медиа или стикер]", "[Media or sticker]");
    }

    private static String extractReadablePreview(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty() || isRecallCommandPayload(t)) return "";
        if (t.startsWith("{")) {
            try {
                JSONObject o = new JSONObject(t);
                String text = o.optString("text", "");
                if (!text.isEmpty()) return text;
                String aweTitle = o.optString("title", "");
                if (!aweTitle.isEmpty()) return aweTitle;
                String ct = o.optString("content_title", "");
                if (!ct.isEmpty()) return ct;
                String desc = o.optString("desc", "");
                if (!desc.isEmpty()) return desc;
                String tips = o.optString("tips", "");
                if (!tips.isEmpty()) return tips;
                String stName = o.optString("sticker_name", "");
                if (!stName.isEmpty()) return HerLang.trFmt("[Стикер: %s]", "[Sticker: %s]", stName);
                String hint = o.optString("aweType", "");
                if (!hint.isEmpty()) return HerLang.trFmt("[Вложение типа %s]", "[Attachment type %s]", hint);
                return "";
            } catch (Throwable tErr) {
                HerLog.w("HerTokGhost", "extractReadablePreview JSON parse failed", tErr);
            }
        }
        return t.length() > 260 ? t.substring(0, 260) + "..." : t;
    }

    private static String readStringReflect(Object obj, String fieldName, String methodName) {
        if (obj == null) return "";
        Object v = readFieldOrMethodObj(obj, fieldName, methodName);
        return v != null ? String.valueOf(v) : "";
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
            RECALLED_TIME_MAP.clear();
            RECALLED_ID_TIME.clear();
            RECALLED_UUID_TIME.clear();
            SAVED_RECALLS.set(0);
        }
        saveArchive();
    }

    public static String summaryStats() {
        ensureLoaded();
        return HerLang.tr("Прочтений скрыто: ", "Reads hidden: ") + BLOCKED_READS.get()
                + HerLang.tr(" · Набор скрыт: ", " · Typing hidden: ") + BLOCKED_TYPING.get()
                + HerLang.tr(" · Профили/Истории: ", " · Profiles/Stories: ") + (BLOCKED_PROFILE_VIEWS.get() + BLOCKED_STORY_VIEWS.get())
                + HerLang.tr(" · Спасено отменённых: ", " · Unsent saved: ") + Math.max(SAVED_RECALLS.get(), recalledArchiveCount());
    }
}
