/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.SurfaceTexture;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.TextureView;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Fullscreen swipeable "Личка" (DM Video Feed) + "Посмотреть позже" (Watch Later) experience:
 * - Dedicated dock tab ("Личка") opening an edge-to-edge vertical swipeable player
 * - Top "Все отправители ▾" dropdown pill with "Отправители" sheet (Все / Только выбранные + chat type & counts)
 * - Deep IM scanner: inspects both live TikTok IMSDK conversations (X.0DT9) AND local read-only IM SQLite messages
 * - Smooth local cached MP4 playback via TextureView + MediaPlayer (using HerTokDownloader authenticated cache)
 * - Quick mode toggle between "Личка" (DM videos), "Позже" (Watch Later queue), and stock "Друзья"
 */
public final class HerDmFeed {
    private static final String PREFS = "hertok_dm_feed";
    private static final String KEY_ITEMS = "dm_videos_v2";
    private static final String KEY_LEGACY = "dm_videos_v1";
    private static final String KEY_SELECTED_SENDERS = "dm_selected_senders_v1";
    private static final String KEY_FILTER_MODE_ONLY = "dm_filter_only_selected";
    private static final int MAX_ITEMS = 280;

    private static final Pattern VIDEO_URL_PATTERN = Pattern.compile(
            "(?:tiktok\\.com/@[^/\\s]+/(?:video|photo)/|aweme/detail/)(\\d{15,22})");
    private static final Pattern JSON_ITEM_ID_PATTERN = Pattern.compile(
            "\"(?:itemId|item_id|aweme_id|awemeId)\"\\s*:\\s*\"?(\\d{15,22})\"?");

    private static final int[] AVATAR_PALETTE = {
            0xFF5B6BFF, 0xFFFF4D6D, 0xFF2EC4B6, 0xFFFF9F1C, 0xFF9B5DE5, 0xFF00BBF9, 0xFF38B000
    };

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final ExecutorService MEDIA_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, DmVideoItem> ITEMS = Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile boolean sLoaded = false;
    private static volatile long sLastChatActivityMs = 0L;
    private static volatile String sLastChatSenderHint = "";

    public static final class DmVideoItem {
        public final String aid;
        public final String convId;
        public final String senderName;
        public final String authorHandle;
        public final String title;
        public final String coverUrl;
        public final String videoUrl;
        public final String audioUrl;
        public final int durationSec;
        public final long sharedAtMs;
        public final boolean watched;
        public final boolean isGroup;

        public DmVideoItem(
                String aid, String convId, String senderName, String authorHandle,
                String title, String coverUrl, String videoUrl, String audioUrl,
                int durationSec, long sharedAtMs, boolean watched, boolean isGroup) {
            this.aid = aid == null ? "" : aid.trim();
            this.convId = convId == null ? "" : convId.trim();
            this.senderName = (senderName == null || senderName.trim().isEmpty())
                    ? HerLang.tr("Личные сообщения", "Direct Messages")
                    : senderName.trim();
            this.authorHandle = authorHandle == null ? "" : authorHandle.trim();
            this.title = title == null ? "" : title.trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
            this.videoUrl = videoUrl == null ? "" : videoUrl.trim();
            this.audioUrl = audioUrl == null ? "" : audioUrl.trim();
            this.durationSec = Math.max(0, durationSec);
            this.sharedAtMs = sharedAtMs > 0L ? sharedAtMs : System.currentTimeMillis();
            this.watched = watched;
            this.isGroup = isGroup;
        }

        DmVideoItem withWatched(boolean w) {
            return new DmVideoItem(aid, convId, senderName, authorHandle, title,
                    coverUrl, videoUrl, audioUrl, durationSec, sharedAtMs, w, isGroup);
        }
    }

    private static final class SenderInfo {
        final String name;
        int count;
        boolean isGroup;
        SenderInfo(String name, boolean isGroup) {
            this.name = name;
            this.isGroup = isGroup;
        }
    }

    private HerDmFeed() {}

    public static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerDmFeed.class) {
            if (sLoaded) return;
            sLoaded = true;
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                android.content.SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
                String raw = sp.getString(KEY_ITEMS, "");
                if (raw == null || raw.isEmpty()) raw = sp.getString(KEY_LEGACY, "");
                if (raw == null || raw.isEmpty()) return;
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String aid = o.optString("a", "");
                    if (aid.isEmpty()) continue;
                    ITEMS.put(aid, new DmVideoItem(
                            aid,
                            o.optString("c", ""),
                            o.optString("s", HerLang.tr("Личные сообщения", "Direct Messages")),
                            o.optString("h", ""),
                            o.optString("t", ""),
                            o.optString("cov", ""),
                            o.optString("v", ""),
                            o.optString("m", ""),
                            o.optInt("d", 0),
                            o.optLong("ts", 0L),
                            o.optBoolean("w", false),
                            o.optBoolean("g", false)));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void saveAsync() {
        final List<DmVideoItem> snap;
        synchronized (ITEMS) {
            snap = new ArrayList<>(ITEMS.values());
        }
        EXEC.execute(() -> {
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                JSONArray arr = new JSONArray();
                for (DmVideoItem it : snap) {
                    JSONObject o = new JSONObject();
                    o.put("a", it.aid);
                    o.put("c", it.convId);
                    o.put("s", it.senderName);
                    o.put("h", it.authorHandle);
                    o.put("t", it.title);
                    o.put("cov", it.coverUrl);
                    o.put("v", it.videoUrl);
                    o.put("m", it.audioUrl);
                    o.put("d", it.durationSec);
                    o.put("ts", it.sharedAtMs);
                    o.put("w", it.watched);
                    o.put("g", it.isGroup);
                    arr.put(o);
                }
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_ITEMS, arr.toString()).apply();
            } catch (Throwable ignored) {
            }
        });
    }

    private static Set<String> loadSavedSenderFilter() {
        Set<String> out = new LinkedHashSet<>();
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return out;
            String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getString(KEY_SELECTED_SENDERS, "[]");
            JSONArray arr = new JSONArray(raw == null || raw.isEmpty() ? "[]" : raw);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static boolean loadOnlySelectedMode() {
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return false;
            return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .getBoolean(KEY_FILTER_MODE_ONLY, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void saveSenderFilter(boolean onlySelected, Set<String> selected) {
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            JSONArray arr = new JSONArray();
            if (selected != null) {
                for (String s : selected) arr.put(s);
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean(KEY_FILTER_MODE_ONLY, onlySelected)
                    .putString(KEY_SELECTED_SENDERS, arr.toString())
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    public static void onActivityResumed(Activity act) {
        if (act == null) return;
        String cls = act.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains("chatroom") || cls.contains("im.sdk.chat") || cls.contains("chatactivity")
                || cls.contains("inbox")) {
            sLastChatActivityMs = System.currentTimeMillis();
            String detected = readChatHeaderName(act);
            if (!detected.isEmpty()) sLastChatSenderHint = detected;
        } else if (cls.contains("detailactivity")) {
            // Disabled legacy MainActivity/aweme fallback that captured random For-You videos as DMs.
        }
    }

    private static String readChatHeaderName(Activity act) {
        try {
            View root = act.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return "";
            float d = act.getResources().getDisplayMetrics().density;
            int maxY = Math.round(130 * d);
            return findTopTitleText((ViewGroup) root, maxY, 0);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static String findTopTitleText(ViewGroup vg, int maxY, int depth) {
        if (vg == null || depth > 8 || vg.getVisibility() != View.VISIBLE) return "";
        int[] loc = new int[2];
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (ch instanceof TextView) {
                ch.getLocationOnScreen(loc);
                if (loc[1] >= 0 && loc[1] < maxY) {
                    CharSequence cs = ((TextView) ch).getText();
                    if (cs != null) {
                        String t = HerTokBadges.stripMarkers(cs.toString()).trim();
                        if (t.length() >= 2 && t.length() <= 32
                                && !t.equalsIgnoreCase("входящие")
                                && !t.equalsIgnoreCase("inbox")
                                && !t.equalsIgnoreCase("сообщения")
                                && !t.equalsIgnoreCase("активность")) {
                            return t;
                        }
                    }
                }
            } else if (ch instanceof ViewGroup) {
                String hit = findTopTitleText((ViewGroup) ch, maxY, depth + 1);
                if (!hit.isEmpty()) return hit;
            }
        }
        return "";
    }

    public static void observeRawDmContent(String convId, String senderName, String rawContent) {
        observeRawDmContent(convId, senderName, rawContent, 0L, false);
    }

    public static void observeRawDmContent(
            String convId, String senderName, String rawContent, long tsMs, boolean isGroup) {
        if (rawContent == null || rawContent.isEmpty()) return;
        if (!isGenuineSharedAwemePayload(rawContent, "")) return;
        String aid = extractAidFromRaw(rawContent);
        if (aid.isEmpty()) return;

        String title = "";
        String author = "";
        String cover = "";
        if (rawContent.trim().startsWith("{")) {
            try {
                JSONObject o = new JSONObject(rawContent);
                title = o.optString("contentName", o.optString("title", o.optString("desc", "")));
                author = o.optString("authorUsername", o.optString("author_name", o.optString("unique_id", "")));
                JSONObject covObj = o.optJSONObject("coverUrl");
                if (covObj == null) covObj = o.optJSONObject("cover_url");
                if (covObj != null) {
                    JSONArray urls = covObj.optJSONArray("url_list");
                    if (urls != null && urls.length() > 0) cover = urls.optString(0, "");
                }
            } catch (Throwable ignored) {
            }
        }
        String who = (senderName != null && !senderName.trim().isEmpty())
                ? senderName.trim()
                : (convId != null && !convId.isEmpty() ? HerTokStreaks.formatConvDisplay(convId) : HerLang.tr("Личные сообщения", "Direct Messages"));
        boolean grp = isGroup || (convId != null && convId.startsWith("0:") == false && convId.length() > 14 && !convId.contains(":"));

        HerTokDownloader.CapturedMedia cached = HerTokDownloader.findByAid(aid);
        if (cached != null) {
            recordFromMedia(convId, who, cached, false, grp);
        } else {
            DmVideoItem prev = ITEMS.get(aid);
            putItem(new DmVideoItem(
                    aid, convId, who,
                    !author.isEmpty() ? author : (prev != null ? prev.authorHandle : ""),
                    !title.isEmpty() ? title : (prev != null ? prev.title : ""),
                    !cover.isEmpty() ? cover : (prev != null ? prev.coverUrl : ""),
                    prev != null ? prev.videoUrl : "",
                    prev != null ? prev.audioUrl : "",
                    prev != null ? prev.durationSec : 0,
                    tsMs > 0L ? tsMs : (prev != null ? prev.sharedAtMs : System.currentTimeMillis()),
                    prev != null && prev.watched,
                    grp));
        }
    }

    public static void recordFromMedia(
            String convId, String senderName, HerTokDownloader.CapturedMedia media,
            boolean watched, boolean isGroup) {
        if (media == null || media.aid == null || media.aid.isEmpty() || media.aid.startsWith("vid_")) return;
        ensureLoaded();
        DmVideoItem prev = ITEMS.get(media.aid);
        String who = (senderName != null && !senderName.trim().isEmpty())
                ? senderName.trim()
                : (prev != null ? prev.senderName : HerLang.tr("Личные сообщения", "Direct Messages"));
        boolean isWatched = watched || (prev != null && prev.watched);
        putItem(new DmVideoItem(
                media.aid,
                (convId != null && !convId.isEmpty()) ? convId : (prev != null ? prev.convId : ""),
                who,
                !media.handle.isEmpty() ? media.handle : media.author,
                !media.title.isEmpty() ? media.title : (prev != null ? prev.title : ""),
                !media.coverUrl.isEmpty() ? media.coverUrl : (prev != null ? prev.coverUrl : ""),
                !media.videoUrl.isEmpty() ? media.videoUrl : (prev != null ? prev.videoUrl : ""),
                !media.audioUrl.isEmpty() ? media.audioUrl : (prev != null ? prev.audioUrl : ""),
                media.durationSec > 0 ? media.durationSec : (prev != null ? prev.durationSec : 0),
                prev != null ? prev.sharedAtMs : System.currentTimeMillis(),
                isWatched,
                isGroup || (prev != null && prev.isGroup)));
    }

    private static void putItem(DmVideoItem item) {
        if (item == null || item.aid.isEmpty()) return;
        ensureLoaded();
        synchronized (ITEMS) {
            ITEMS.remove(item.aid);
            ITEMS.put(item.aid, item);
            while (ITEMS.size() > MAX_ITEMS) {
                String oldest = ITEMS.keySet().iterator().next();
                ITEMS.remove(oldest);
            }
        }
        saveAsync();
    }

    public static void markWatched(String aid) {
        if (aid == null || aid.isEmpty()) return;
        ensureLoaded();
        boolean changed = false;
        synchronized (ITEMS) {
            DmVideoItem cur = ITEMS.get(aid);
            if (cur != null && !cur.watched) {
                ITEMS.put(aid, cur.withWatched(true));
                changed = true;
            }
        }
        if (changed) saveAsync();
    }

    public static int count() {
        ensureLoaded();
        return ITEMS.size();
    }

    public static int unwatchedCount() {
        ensureLoaded();
        int c = 0;
        synchronized (ITEMS) {
            for (DmVideoItem it : ITEMS.values()) {
                if (!it.watched) c++;
            }
        }
        return c;
    }

    public static List<DmVideoItem> getFiltered(boolean onlySelected, Set<String> selectedSenders) {
        ensureLoaded();
        List<DmVideoItem> all;
        synchronized (ITEMS) {
            all = new ArrayList<>(ITEMS.values());
        }
        Collections.reverse(all);
        if (!onlySelected || selectedSenders == null || selectedSenders.isEmpty()) {
            return all;
        }
        List<DmVideoItem> out = new ArrayList<>();
        for (DmVideoItem it : all) {
            if (selectedSenders.contains(it.senderName)) out.add(it);
        }
        return out;
    }

    private static List<SenderInfo> collectSenders() {
        ensureLoaded();
        Map<String, SenderInfo> map = new LinkedHashMap<>();
        synchronized (ITEMS) {
            List<DmVideoItem> rev = new ArrayList<>(ITEMS.values());
            Collections.reverse(rev);
            for (DmVideoItem it : rev) {
                SenderInfo si = map.get(it.senderName);
                if (si == null) {
                    si = new SenderInfo(it.senderName, it.isGroup);
                    map.put(it.senderName, si);
                }
                si.count++;
                if (it.isGroup) si.isGroup = true;
            }
        }
        return new ArrayList<>(map.values());
    }

    private static volatile Object sCachedMsgDao = null;
    private static final Set<String> SEEN_LIVE_MSG_KEYS = Collections.synchronizedSet(
            Collections.newSetFromMap(new java.util.LinkedHashMap<String, Boolean>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(java.util.Map.Entry<String, Boolean> eldest) {
                    return size() > 240;
                }
            }));

    public static void cacheImMsgDao(Object msgDao) {
        if (msgDao != null) sCachedMsgDao = msgDao;
    }

    public static void observeMessageObjectAsync(final Object msgObj) {
        if (msgObj == null) return;
        try {
            String uuid = invokeStr(msgObj, "getUuid");
            long msgId = invokeLong(msgObj, "getMsgId");
            String cid = invokeStr(msgObj, "getConversationId");
            String content = invokeStr(msgObj, "getContent");
            if (content.isEmpty()) content = readStrField(msgObj, "content");
            String dedupKey = (!uuid.isEmpty() ? uuid : (cid + "#" + msgId)) + "|" + content.length();
            if (!SEEN_LIVE_MSG_KEYS.add(dedupKey)) return;
            final String contentSnap = content;
            final String cidSnap = cid;
            EXEC.execute(() -> observeMessageObject(msgObj, cidSnap, "", contentSnap, false));
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "observeMessageObjectAsync failed", t);
        }
    }

    private static Object invokeNoArgSafe(Object obj, String method) {
        try {
            java.lang.reflect.Method m = obj.getClass().getMethod(method);
            return m.invoke(obj);
        } catch (NoSuchMethodException expectedForNonIm) {
            return null;
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "invokeNoArgSafe(" + method + ") failed", t);
            return null;
        }
    }

    private static boolean isBlockedOrInvalidDmMsg(Object msgObj) {
        if (msgObj == null) return true;
        try {
            Object delBool = invokeNoArgSafe(msgObj, "isDeleted");
            if (Boolean.TRUE.equals(delBool)) return true;
            Object delInt = invokeNoArgSafe(msgObj, "getDeleted");
            if (delInt instanceof Number && ((Number) delInt).intValue() != 0) return true;
            Object recBool = invokeNoArgSafe(msgObj, "isRecalled");
            if (Boolean.TRUE.equals(recBool)) return true;
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "isBlockedOrInvalidDmMsg check failed", t);
        }
        return false;
    }

    private static boolean isGenuineSharedAwemePayload(String content, String pbHints) {
        String c = content != null ? content : "";
        String p = pbHints != null ? pbHints : "";
        if (c.contains("\"isAdFake\":true") || c.contains("\"is_ad_fake\":true")) return false;
        if (!c.isEmpty() && VIDEO_URL_PATTERN.matcher(c).find()) return true;
        if (!p.isEmpty() && VIDEO_URL_PATTERN.matcher(p).find()) return true;
        if (!c.isEmpty() && JSON_ITEM_ID_PATTERN.matcher(c).find()) {
            if (c.contains("\"sticker_id\"") || c.contains("\"stickerType\"")
                    || c.contains("\"product_id\"") || c.contains("\"goods_id\"")
                    || c.contains("\"live_room_id\"") || c.contains("\"giphy\"")
                    || c.contains("\"tenor\"")) {
                return false;
            }
            return c.contains("\"authorUsername\"") || c.contains("\"author_username\"")
                    || c.contains("\"contentName\"") || c.contains("\"content_name\"")
                    || c.contains("\"coverUrl\"") || c.contains("\"cover_url\"")
                    || c.contains("\"contentThumb\"") || c.contains("\"content_thumb\"")
                    || c.contains("\"awemeType\"") || c.contains("\"aweme_type\"");
        }
        return false;
    }

    private static void observeMessageObject(
            Object msgObj, String cidHint, String chatLabelHint, String preContent, boolean isGrpHint) {
        if (msgObj == null || isBlockedOrInvalidDmMsg(msgObj)) return;
        try {
            String cid = cidHint != null && !cidHint.isEmpty() ? cidHint : invokeStr(msgObj, "getConversationId");
            String content = preContent != null && !preContent.isEmpty() ? preContent : invokeStr(msgObj, "getContent");
            if (content.isEmpty()) content = readStrField(msgObj, "content");
            String pbHints = extractProtobufLinkHints(msgObj);
            if (!isGenuineSharedAwemePayload(content, pbHints)) return;
            if (!pbHints.isEmpty()) {
                content = content.isEmpty() ? pbHints : (content + " " + pbHints);
            }
            if (content.isEmpty()) return;
            long createdAt = invokeLong(msgObj, "getCreatedAt");
            String label = chatLabelHint != null && !chatLabelHint.isEmpty()
                    ? chatLabelHint
                    : (!cid.isEmpty() ? (HerLang.tr("Чат ", "Chat ") + cid) : HerLang.tr("Личные сообщения", "Direct Messages"));
            observeRawDmContent(cid, label, content, createdAt, isGrpHint);
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "observeMessageObject failed", t);
        }
    }

    private static String extractProtobufLinkHints(Object msgObj) {
        try {
            Object pb = invoke0(msgObj, "getContentPB");
            if (pb == null) return "";
            String utf8 = invokeStr(pb, "utf8");
            if (utf8.isEmpty()) return "";
            StringBuilder hits = new StringBuilder();
            java.util.regex.Matcher mUrl = java.util.regex.Pattern.compile(
                    "https?://(?:www\\.|m\\.|vt\\.|vm\\.)?tiktok\\.com/[A-Za-z0-9_/?=&.%-]+",
                    java.util.regex.Pattern.CASE_INSENSITIVE).matcher(utf8);
            while (mUrl.find() && hits.length() < 400) {
                hits.append(' ').append(mUrl.group());
            }
            java.util.regex.Matcher mId = java.util.regex.Pattern.compile(
                    "(?:aweme_id|item_id|itemId)[\"':=\\s]{1,4}(\\d{15,21})").matcher(utf8);
            while (mId.find() && hits.length() < 512) {
                hits.append(" aweme_id=").append(mId.group(1));
            }
            return hits.toString().trim();
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "extractProtobufLinkHints failed", t);
            return "";
        }
    }

    private static long invokeLong(Object obj, String method) {
        if (obj == null) return 0L;
        try {
            Object v = obj.getClass().getMethod(method).invoke(obj);
            return v instanceof Number ? ((Number) v).longValue() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static Object resolveImMsgDao(Object bizEnum, Object socialIm) {
        Object cached = sCachedMsgDao;
        if (cached != null) return cached;
        cached = HerTokGhost.getCachedImMsgDao();
        if (cached != null) {
            sCachedMsgDao = cached;
            return cached;
        }
        try {
            // Try X.0Bke.LIZ(0BPf) -> LX/0Bi4 -> LJ() (0BiM) -> LJJIFFI() (0Blq) -> LIZ (0BqH) -> LJIIZILJ -> LIZ -> LIZIZ -> LJ (0Exa)
            Class<?> bke = Class.forName("X.0Bke");
            Object bi4 = bke.getMethod("LIZ", bizEnum.getClass()).invoke(null, socialIm);
            if (bi4 != null) {
                Object biJ = invoke0(bi4, "LJ");
                Object blq = biJ != null ? invoke0(biJ, "LJJIFFI") : null;
                Object client = blq != null ? readFieldObj(blq, "LIZ") : null;
                Object dao = extractMsgDaoFromClient(client);
                if (dao != null) {
                    sCachedMsgDao = dao;
                    return dao;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "resolveImMsgDao via 0Bke failed", t);
        }
        try {
            Class<?> svcCls = Class.forName("com.bytedance.ies.im.core.api.proxy.IIMCoreProxyService");
            Object comp = svcCls.getField("LIZ").get(null);
            Object svc = comp != null ? invoke0(comp, "LIZ") : null;
            if (svc != null) {
                Object biJ = svc.getClass().getMethod("LIZ", bizEnum.getClass()).invoke(svc, socialIm);
                Object blq = biJ != null ? invoke0(biJ, "LJJIFFI") : null;
                Object client = blq != null ? readFieldObj(blq, "LIZ") : null;
                Object dao = extractMsgDaoFromClient(client);
                if (dao != null) {
                    sCachedMsgDao = dao;
                    return dao;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "resolveImMsgDao via IIMCoreProxyService failed", t);
        }
        return null;
    }

    private static Object extractMsgDaoFromClient(Object client) {
        if (client == null) return null;
        try {
            Object dbHolder = invoke0(client, "LJIIZILJ");
            Object daoBundle = dbHolder != null ? invoke0(dbHolder, "LIZ") : null;
            Object bsB = daoBundle != null ? invoke0(daoBundle, "LIZIZ") : null;
            if (bsB == null) return null;
            Object exa = invoke0(bsB, "LJ");
            return exa != null ? exa : bsB;
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "extractMsgDaoFromClient failed", t);
            return null;
        }
    }

    private static String resolveGAvColumn(Class<?> gAvCls, String enumName, String fallback) {
        if (gAvCls == null) return fallback;
        try {
            @SuppressWarnings({"unchecked", "rawtypes"})
            Object ev = Enum.valueOf((Class<Enum>) gAvCls, enumName);
            String key = readStrField(ev, "key");
            return !key.isEmpty() ? key : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int scanDecryptedImDao(
            Object msgDao, Map<String, String> convTitles, Map<String, Boolean> convGroups) {
        if (msgDao == null) return 0;
        int parsed = 0;
        List<Object> rows = new ArrayList<>();
        try {
            Object bus = readFieldObj(msgDao, "LIZJ");
            Object proxy = bus != null ? invoke0(bus, "getProxy") : null;
            if (proxy != null) {
                Class<?> gAvCls = null;
                try {
                    gAvCls = Class.forName("X.0GAv");
                } catch (Throwable ignored) {}
                String colDel = resolveGAvColumn(gAvCls, "COLUMN_DELETED", "deleted");
                String colTime = resolveGAvColumn(gAvCls, "COLUMN_CREATE_TIME", "created_time");
                String sql = "SELECT rowid,* FROM msg WHERE COALESCE(" + colDel + ",0)=0 ORDER BY " + colTime + " DESC LIMIT 260";
                Object cursor = proxy.getClass()
                        .getMethod("LJIILJJIL", String.class, String.class, String[].class)
                        .invoke(proxy, sql, "hertok_dm_scan", null);
                if (cursor != null) {
                    try {
                        for (java.lang.reflect.Method m : msgDao.getClass().getMethods()) {
                            if ("LJIJI".equals(m.getName()) && m.getParameterTypes().length == 6) {
                                m.invoke(msgDao, cursor, rows, false, false, false, false);
                                break;
                            }
                        }
                    } finally {
                        try {
                            Object curClose = invoke0(bus, "LIZ");
                            boolean closed = false;
                            if (curClose != null) {
                                for (java.lang.reflect.Method m : curClose.getClass().getMethods()) {
                                    if ("LIZ".equals(m.getName()) && m.getParameterTypes().length == 1) {
                                        m.invoke(curClose, cursor);
                                        closed = true;
                                        break;
                                    }
                                }
                            }
                            if (!closed) invoke0(cursor, "close");
                        } catch (Throwable ignored) {}
                    }
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerDmFeed", "scanDecryptedImDao batch query failed", t);
        }

        if (rows.isEmpty() && !convTitles.isEmpty()) {
            try {
                java.lang.reflect.Method mRange = msgDao.getClass()
                        .getMethod("LJ", String.class, long.class, long.class, int.class);
                int checked = 0;
                for (String cid : convTitles.keySet()) {
                    if (checked++ >= 40) break;
                    Object list = mRange.invoke(msgDao, cid, 0L, Long.MAX_VALUE, 100);
                    if (list instanceof List<?>) {
                        rows.addAll((List<?>) list);
                    }
                }
            } catch (Throwable t) {
                HerLog.w("HerDmFeed", "scanDecryptedImDao per-chat fallback failed", t);
            }
        }

        for (Object msg : rows) {
            if (msg == null) continue;
            String cid = invokeStr(msg, "getConversationId");
            String chatLabel = cid.isEmpty() ? "" : convTitles.get(cid);
            Boolean isGrp = cid.isEmpty() ? null : convGroups.get(cid);
            observeMessageObject(msg, cid, chatLabel != null ? chatLabel : "", "", Boolean.TRUE.equals(isGrp));
            parsed++;
        }
        return parsed;
    }

    /**
     * Deep IM Scanner:
     * 1) Reads TikTok 48.0.3 live IM conversations (X.0DT9 -> TIKTOK_SOCIAL_IM)
     * 2) Queries TikTok's already-decrypted WCDB/IMMsgDao (LX/0Exa) for full chat history
     * 3) Falls back to unencrypted SQLite scan if available
     */
    public static void scanConversationsAsync(final Runnable onDone) {
        EXEC.execute(() -> {
            Map<String, String> convTitles = new HashMap<>();
            Map<String, Boolean> convGroups = new HashMap<>();
            Object msgDao = null;

            // Step 1: Live IMSDK conversations + decrypted IMMsgDao
            try {
                Class<?> bizEnum = Class.forName("X.0BPf");
                @SuppressWarnings({"unchecked", "rawtypes"})
                Object socialIm = Enum.valueOf((Class<Enum>) bizEnum, "TIKTOK_SOCIAL_IM");
                Class<?> dt9 = Class.forName("X.0DT9");
                Object svc = dt9.getMethod("LIZ", bizEnum).invoke(null, socialIm);
                Object convModel = readFieldObj(svc, "LIZIZ");
                List<?> convs = null;
                if (convModel != null) {
                    for (String mName : new String[]{"LIZJ", "LJJIJ", "LJJIJIIJIL"}) {
                        Object res = invoke0(convModel, mName);
                        if (res instanceof List<?> && !((List<?>) res).isEmpty()) {
                            convs = (List<?>) res;
                            break;
                        }
                    }
                }
                if (convs != null) {
                    for (Object conv : convs) {
                        if (conv == null) continue;
                        String cid = invokeStr(conv, "getConversationId");
                        boolean isGrp = isGroupConversation(conv, cid);
                        String chatLabel = resolveConvTitle(conv, cid);
                        if (!cid.isEmpty()) {
                            convTitles.put(cid, chatLabel);
                            convGroups.put(cid, isGrp);
                        }
                        for (String msgGetter : new String[]{"getLastShowMessage", "getLastMessage"}) {
                            Object msg = invoke0(conv, msgGetter);
                            if (msg == null) continue;
                            observeMessageObject(msg, cid, chatLabel, "", isGrp);
                        }
                    }
                }
                msgDao = resolveImMsgDao(bizEnum, socialIm);
            } catch (Throwable t) {
                HerLog.w("HerDmFeed", "scanConversationsAsync IMSDK error", t);
            }

            // Step 2: Query decrypted IMMsgDao (WCDB / SQLCipher) across full chat history
            int daoRows = scanDecryptedImDao(msgDao, convTitles, convGroups);

            // Step 3: Optional plain SQLite fallback if encrypted DB wasn't queried via IMMsgDao
            if (daoRows == 0) {
                scanLocalImDatabases(convTitles, convGroups);
            }

            if (onDone != null) {
                MAIN.post(onDone);
            }
        });
    }

    private static void scanLocalImDatabases(Map<String, String> convTitles, Map<String, Boolean> convGroups) {
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            File dbDir = ctx.getDatabasePath("dummy").getParentFile();
            if (dbDir == null || !dbDir.isDirectory()) return;
            File[] files = dbDir.listFiles();
            if (files == null) return;

            for (File f : files) {
                if (f == null || !f.isFile()) continue;
                String name = f.getName().toLowerCase(Locale.ROOT);
                if (name.endsWith("-wal") || name.endsWith("-shm") || name.endsWith("-journal")) continue;
                if (!name.contains("im") && !name.contains("msg") && !name.contains("encrypted")) continue;
                if (f.length() < 4096L || f.length() > 140L * 1024L * 1024L) continue;

                SQLiteDatabase db = null;
                try {
                    db = SQLiteDatabase.openDatabase(
                            f.getAbsolutePath(), null,
                            SQLiteDatabase.OPEN_READONLY | SQLiteDatabase.NO_LOCALIZED_COLLATORS);
                    Cursor tc = db.rawQuery(
                            "SELECT name FROM sqlite_master WHERE type='table' AND (name='msg' OR name LIKE '%msg%')",
                            null);
                    List<String> tables = new ArrayList<>();
                    if (tc != null) {
                        while (tc.moveToNext()) tables.add(tc.getString(0));
                        tc.close();
                    }
                    for (String tbl : tables) {
                        if (!tbl.matches("[A-Za-z0-9_]+")) continue;
                        Cursor c = null;
                        try {
                            c = db.rawQuery(
                                    "SELECT conversation_id, content, created_time FROM " + tbl
                                            + " WHERE content LIKE '%itemId%' OR content LIKE '%item_id%' "
                                            + "OR content LIKE '%aweme_id%' OR content LIKE '%tiktok.com/%' "
                                            + "ORDER BY rowid DESC LIMIT 120",
                                    null);
                            if (c != null) {
                                while (c.moveToNext()) {
                                    String cid = c.isNull(0) ? "" : c.getString(0);
                                    String content = c.isNull(1) ? "" : c.getString(1);
                                    long ts = c.isNull(2) ? 0L : c.getLong(2);
                                    if (ts > 0L && ts < 10_000_000_000L) ts *= 1000L;
                                    String title = convTitles.containsKey(cid)
                                            ? convTitles.get(cid)
                                            : HerTokStreaks.formatConvDisplay(cid);
                                    boolean grp = Boolean.TRUE.equals(convGroups.get(cid));
                                    observeRawDmContent(cid, title, content, ts, grp);
                                }
                            }
                        } catch (Throwable ignored) {
                        } finally {
                            if (c != null) try { c.close(); } catch (Throwable ignored) {}
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (db != null) try { db.close(); } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isGroupConversation(Object conv, String cid) {
        try {
            Object isGrp = invoke0(conv, "isGroupChat");
            if (isGrp instanceof Boolean) return (Boolean) isGrp;
        } catch (Throwable ignored) {
        }
        try {
            Object t = invoke0(conv, "getConversationType");
            if (t instanceof Number) return ((Number) t).intValue() == 2;
        } catch (Throwable ignored) {
        }
        return cid != null && !cid.isEmpty() && !cid.startsWith("0:");
    }

    private static String resolveConvTitle(Object conv, String cid) {
        try {
            Object core = invoke0(conv, "getCoreInfo");
            String name = invokeStr(core, "getName");
            if (!name.isEmpty()) return name;
        } catch (Throwable ignored) {
        }
        try {
            Object members = invoke0(conv, "getSingleChatMembers");
            String myUid = HerTokConfig.getCurUid();
            if (members instanceof List<?>) {
                for (Object m : (List<?>) members) {
                    Object uo = invoke0(m, "getUid");
                    String uid = uo != null ? String.valueOf(uo) : "";
                    if (!uid.isEmpty() && !uid.equals(myUid)) {
                        String alias = invokeStr(m, "getAlias");
                        if (!alias.isEmpty()) return alias;
                        String h = HerTokBadges.lookupHandleByUid(uid);
                        if (h != null && !h.isEmpty()) return "@" + h;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return !cid.isEmpty() ? HerTokStreaks.formatConvDisplay(cid) : HerLang.tr("Личные сообщения", "Direct Messages");
    }

    private static String extractAidFromRaw(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        Matcher m1 = JSON_ITEM_ID_PATTERN.matcher(raw);
        if (m1.find()) return m1.group(1);
        Matcher m2 = VIDEO_URL_PATTERN.matcher(raw);
        if (m2.find()) return m2.group(1);
        return "";
    }

    // ---- Entrypoints ----

    public static void showSheet(final Activity act) {
        showFullscreenFeed(act, null);
    }

    public static void showFullscreenFeed(final Activity act) {
        showFullscreenFeed(act, null);
    }

    public static void showFullscreenFeed(final Activity act, final Runnable onOpenNativeFriends) {
        if (act == null || act.isFinishing()) return;
        ensureLoaded();
        final float d = act.getResources().getDisplayMetrics().density;
        final HerTokTheme theme = HerTokTheme.resolve(act);

        final Dialog dlg = new Dialog(act, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            win.setBackgroundDrawableResource(android.R.color.black);
            win.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            if (Build.VERSION.SDK_INT >= 21) {
                win.setStatusBarColor(Color.TRANSPARENT);
                win.setNavigationBarColor(0xFF000000);
            }
        }

        final boolean[] watchLaterMode = {false};
        final boolean[] onlySelected = {loadOnlySelectedMode()};
        final Set<String> selectedSenders = loadSavedSenderFilter();
        final List<DmVideoItem> activeList = new ArrayList<>();
        final int[] curIdx = {0};

        // Player state
        final MediaPlayer[] mpRef = {null};
        final Surface[] surfaceRef = {null};
        final boolean[] isPaused = {false};
        final int[] loadToken = {0};

        final Runnable releasePlayer = () -> {
            MediaPlayer mp = mpRef[0];
            mpRef[0] = null;
            if (mp != null) {
                try { mp.stop(); } catch (Throwable ignored) {}
                try { mp.reset(); } catch (Throwable ignored) {}
                try { mp.release(); } catch (Throwable ignored) {}
            }
        };

        // Root edge-to-edge black stage
        final FrameLayout root = new FrameLayout(act);
        root.setBackgroundColor(0xFF050608);

        // Video stage (TextureView + Cover + Loading + Pause icon)
        final FrameLayout stage = new FrameLayout(act);
        root.addView(stage, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final TextureView textureView = new TextureView(act);
        stage.addView(textureView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER));

        final ImageView coverView = new ImageView(act);
        coverView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        stage.addView(coverView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final ProgressBar spinner = new ProgressBar(act);
        spinner.setVisibility(View.GONE);
        stage.addView(spinner, new FrameLayout.LayoutParams(
                Math.round(36 * d), Math.round(36 * d), Gravity.CENTER));

        final FrameLayout centerPlayBadge = new FrameLayout(act);
        centerPlayBadge.setBackground(HerMaxShapes.pill(0x8A000000, 0x33FFFFFF, Math.max(1f, 0.8f * d)));
        ImageView centerPlayIv = new ImageView(act);
        centerPlayIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_PLAY, Color.WHITE, true));
        centerPlayBadge.addView(centerPlayIv, new FrameLayout.LayoutParams(
                Math.round(28 * d), Math.round(28 * d), Gravity.CENTER));
        centerPlayBadge.setVisibility(View.GONE);
        stage.addView(centerPlayBadge, new FrameLayout.LayoutParams(
                Math.round(64 * d), Math.round(64 * d), Gravity.CENTER));

        // Center CTA when item has no cached direct CDN stream yet (tap to open in TikTok)
        final TextView openInTtCenterBtn = new TextView(act);
        openInTtCenterBtn.setText(HerLang.tr("Смотреть ролик в TikTok", "Watch video in TikTok"));
        openInTtCenterBtn.setTextColor(Color.WHITE);
        openInTtCenterBtn.setTextSize(14f);
        openInTtCenterBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        openInTtCenterBtn.setPadding(Math.round(20 * d), Math.round(12 * d), Math.round(20 * d), Math.round(12 * d));
        openInTtCenterBtn.setBackground(HerMaxShapes.ripplePill(0xCCFF2C55, 0x44FFFFFF, 0x33FFFFFF, Math.max(1f, 0.8f * d)));
        openInTtCenterBtn.setVisibility(View.GONE);
        stage.addView(openInTtCenterBtn, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Empty state card
        final LinearLayout emptyBox = new LinearLayout(act);
        emptyBox.setOrientation(LinearLayout.VERTICAL);
        emptyBox.setGravity(Gravity.CENTER_HORIZONTAL);
        emptyBox.setPadding(Math.round(24 * d), Math.round(24 * d), Math.round(24 * d), Math.round(24 * d));
        emptyBox.setVisibility(View.GONE);
        TextView emptyTitle = new TextView(act);
        emptyTitle.setText(HerLang.tr("Видео из ЛС пока не найдены", "No DM videos found yet"));
        emptyTitle.setTextColor(Color.WHITE);
        emptyTitle.setTextSize(17f);
        emptyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        emptyTitle.setGravity(Gravity.CENTER);
        emptyBox.addView(emptyTitle);

        TextView emptySub = new TextView(act);
        emptySub.setText(HerLang.tr("Нажми «Сканировать ЛС» или открой любой ролик из переписки — он появится в этой вертикальной ленте.",
                "Tap \"Scan DM Chats\" or open any shared video in a chat — it will appear in this vertical feed."));
        emptySub.setTextColor(0xB8FFFFFF);
        emptySub.setTextSize(13f);
        emptySub.setGravity(Gravity.CENTER);
        emptySub.setLineSpacing(0f, 1.25f);
        LinearLayout.LayoutParams eslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        eslp.topMargin = Math.round(8 * d);
        eslp.bottomMargin = Math.round(16 * d);
        emptyBox.addView(emptySub, eslp);

        final Runnable[] reloadFeedRef = new Runnable[1];
        int ctaWidth = Math.round(256 * d);
        TextView scanNowBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сканировать чаты ЛС", "Scan DM Chats"), 1, v -> {
            emptySub.setText(HerLang.tr("Сканируем чаты и историю ЛС...", "Scanning DM chats & history..."));
            scanConversationsAsync(() -> {
                if (dlg.isShowing() && reloadFeedRef[0] != null) reloadFeedRef[0].run();
            });
        });
        scanNowBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams snlp = new LinearLayout.LayoutParams(
                ctaWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        snlp.gravity = Gravity.CENTER_HORIZONTAL;
        snlp.bottomMargin = Math.round(10 * d);
        emptyBox.addView(scanNowBtn, snlp);

        TextView pasteBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("+ Добавить ссылку вручную", "+ Add link manually"), 2, v ->
                promptPasteLink(act, theme, d, () -> {
                    if (reloadFeedRef[0] != null) reloadFeedRef[0].run();
                }));
        pasteBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ctaWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        pblp.gravity = Gravity.CENTER_HORIZONTAL;
        emptyBox.addView(pasteBtn, pblp);

        if (onOpenNativeFriends != null) {
            TextView goFriendsBtn = new TextView(act);
            goFriendsBtn.setText(HerLang.tr("Открыть вкладку «Друзья»", "Open Friends tab"));
            goFriendsBtn.setGravity(Gravity.CENTER);
            goFriendsBtn.setTextColor(0xB8FFFFFF);
            goFriendsBtn.setTextSize(13.5f);
            goFriendsBtn.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(10 * d));
            goFriendsBtn.setOnClickListener(v -> {
                dlg.dismiss();
                onOpenNativeFriends.run();
            });
            LinearLayout.LayoutParams gflp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            gflp.gravity = Gravity.CENTER_HORIZONTAL;
            emptyBox.addView(goFriendsBtn, gflp);
        }
        root.addView(emptyBox, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));

        // Top & Bottom subtle legibility scrims
        View topScrim = new View(act);
        topScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xBB000000, 0x00000000}));
        root.addView(topScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(120 * d), Gravity.TOP));

        View botScrim = new View(act);
        botScrim.setBackground(new GradientDrawable(
                GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xCC000000, 0x00000000}));
        root.addView(botScrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(200 * d), Gravity.BOTTOM));

        // Top Bar: [<]  [Все отправители v]  [Позже]
        LinearLayout topBar = new LinearLayout(act);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        int statusTop = Math.round(36 * d);
        try {
            int rid = act.getResources().getIdentifier("status_bar_height", "dimen", "android");
            if (rid > 0) statusTop = act.getResources().getDimensionPixelSize(rid) + Math.round(10 * d);
        } catch (Throwable ignored) {
        }
        topBar.setPadding(Math.round(14 * d), statusTop, Math.round(14 * d), Math.round(8 * d));

        FrameLayout backBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_BACK, 38);
        backBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            dlg.dismiss();
        });
        topBar.addView(backBtn);

        // Centered "Все отправители ▾" pill
        LinearLayout filterWrap = new LinearLayout(act);
        filterWrap.setGravity(Gravity.CENTER);
        final LinearLayout senderDropPill = new LinearLayout(act);
        senderDropPill.setOrientation(LinearLayout.HORIZONTAL);
        senderDropPill.setGravity(Gravity.CENTER_VERTICAL);
        senderDropPill.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
        senderDropPill.setBackground(HerMaxShapes.ripplePill(0x6612151E, 0x33FFFFFF, 0x3AFFFFFF, Math.max(1f, 0.8f * d)));
        final TextView senderDropTv = new TextView(act);
        senderDropTv.setText(HerLang.tr("Все отправители", "All senders"));
        senderDropTv.setTextColor(Color.WHITE);
        senderDropTv.setTextSize(13.5f);
        senderDropTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        senderDropTv.setSingleLine(true);
        senderDropTv.setMaxWidth(Math.round(180 * d));
        senderDropTv.setEllipsize(TextUtils.TruncateAt.END);
        senderDropPill.addView(senderDropTv);
        ImageView dropArrow = new ImageView(act);
        dropArrow.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_DOWN, 0xDDFFFFFF, false));
        LinearLayout.LayoutParams dalp = new LinearLayout.LayoutParams(Math.round(14 * d), Math.round(14 * d));
        dalp.leftMargin = Math.round(5 * d);
        senderDropPill.addView(dropArrow, dalp);
        filterWrap.addView(senderDropPill);
        topBar.addView(filterWrap, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Right mode pill ("Позже" / "Личка") + long press -> native Friends
        final TextView modePill = new TextView(act);
        modePill.setText(HerLang.tr("Позже", "Later"));
        modePill.setTextColor(Color.WHITE);
        modePill.setTextSize(12f);
        modePill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        modePill.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
        modePill.setBackground(HerMaxShapes.ripplePill(0x6612151E, 0x33FFFFFF, 0x3AFFFFFF, Math.max(1f, 0.8f * d)));
        modePill.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            watchLaterMode[0] = !watchLaterMode[0];
            curIdx[0] = 0;
            if (reloadFeedRef[0] != null) reloadFeedRef[0].run();
        });
        if (onOpenNativeFriends != null) {
            modePill.setOnLongClickListener(v -> {
                HerMotion.hapticTick(v);
                dlg.dismiss();
                onOpenNativeFriends.run();
                return true;
            });
        }
        topBar.addView(modePill);
        root.addView(topBar, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        // Bottom Left info overlay: [Avatar] Sender делится с вами + @author + caption + swipe counter
        final LinearLayout bottomInfo = new LinearLayout(act);
        bottomInfo.setOrientation(LinearLayout.VERTICAL);
        bottomInfo.setPadding(Math.round(16 * d), 0, Math.round(78 * d), Math.round(28 * d));

        final LinearLayout senderPill = new LinearLayout(act);
        senderPill.setOrientation(LinearLayout.HORIZONTAL);
        senderPill.setGravity(Gravity.CENTER_VERTICAL);
        senderPill.setPadding(Math.round(6 * d), Math.round(5 * d), Math.round(12 * d), Math.round(5 * d));
        senderPill.setBackground(HerMaxShapes.pill(0x78141720, 0x30FFFFFF, Math.max(1f, 0.8f * d)));
        final TextView senderAv = new TextView(act);
        senderAv.setGravity(Gravity.CENTER);
        senderAv.setTextColor(Color.WHITE);
        senderAv.setTextSize(11f);
        senderAv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams savlp = new LinearLayout.LayoutParams(Math.round(22 * d), Math.round(22 * d));
        savlp.rightMargin = Math.round(7 * d);
        senderPill.addView(senderAv, savlp);
        final TextView senderPillTv = new TextView(act);
        senderPillTv.setTextColor(Color.WHITE);
        senderPillTv.setTextSize(12.5f);
        senderPillTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        senderPillTv.setSingleLine(true);
        senderPillTv.setEllipsize(TextUtils.TruncateAt.END);
        senderPill.addView(senderPillTv);
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        splp.bottomMargin = Math.round(8 * d);
        bottomInfo.addView(senderPill, splp);

        final TextView authorTv = new TextView(act);
        authorTv.setTextColor(Color.WHITE);
        authorTv.setTextSize(15f);
        authorTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        authorTv.setSingleLine(true);
        bottomInfo.addView(authorTv);

        final TextView captionTv = new TextView(act);
        captionTv.setTextColor(0xDDFFFFFF);
        captionTv.setTextSize(13f);
        captionTv.setMaxLines(2);
        captionTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams capLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        capLp.topMargin = Math.round(3 * d);
        bottomInfo.addView(captionTv, capLp);

        final TextView counterTv = new TextView(act);
        counterTv.setTextColor(0x99FFFFFF);
        counterTv.setTextSize(11f);
        LinearLayout.LayoutParams cntLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cntLp.topMargin = Math.round(5 * d);
        bottomInfo.addView(counterTv, cntLp);

        root.addView(bottomInfo, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // Right Action Rail (Open in TikTok, Watch Later, Download HD, Podcast, Refresh/Friends)
        final LinearLayout rightRail = new LinearLayout(act);
        rightRail.setOrientation(LinearLayout.VERTICAL);
        rightRail.setGravity(Gravity.CENTER_HORIZONTAL);
        rightRail.setPadding(0, 0, Math.round(14 * d), Math.round(34 * d));

        final FrameLayout openTtBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_SEND, 44);
        final FrameLayout wlBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_CLOCK, 44);
        final FrameLayout dlBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_DOWNLOAD, 44);
        final FrameLayout podBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_MUSIC, 44);
        final FrameLayout refBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_REFRESH, 44);

        addRailItem(act, rightRail, openTtBtn, "TikTok", d);
        addRailItem(act, rightRail, wlBtn, HerLang.tr("Позже", "Later"), d);
        addRailItem(act, rightRail, dlBtn, "HD", d);
        addRailItem(act, rightRail, podBtn, HerLang.tr("Фон", "Audio"), d);
        addRailItem(act, rightRail, refBtn, HerLang.tr("Скан", "Scan"), d);
        if (onOpenNativeFriends != null) {
            FrameLayout frBtn = makeCircleGlassBtn(act, d, HerVectorIcons.ICON_FRIENDS, 44);
            frBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                dlg.dismiss();
                onOpenNativeFriends.run();
            });
            addRailItem(act, rightRail, frBtn, HerLang.tr("Друзья", "Friends"), d);
        }

        root.addView(rightRail, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.END));

        // Video play helper for current index
        final Runnable[] bindCurrentRef = new Runnable[1];
        bindCurrentRef[0] = () -> {
            loadToken[0]++;
            final int myToken = loadToken[0];
            releasePlayer.run();
            isPaused[0] = false;
            centerPlayBadge.setVisibility(View.GONE);
            openInTtCenterBtn.setVisibility(View.GONE);
            spinner.setVisibility(View.GONE);

            if (activeList.isEmpty()) {
                stage.setVisibility(View.GONE);
                bottomInfo.setVisibility(View.GONE);
                rightRail.setVisibility(View.GONE);
                emptyBox.setVisibility(View.VISIBLE);
                emptyTitle.setText(watchLaterMode[0]
                        ? HerLang.tr("Очередь «Посмотреть позже» пуста", "Watch Later queue is empty")
                        : HerLang.tr("Видео из ЛС пока не найдены", "No DM videos found yet"));
                return;
            }
            emptyBox.setVisibility(View.GONE);
            stage.setVisibility(View.VISIBLE);
            bottomInfo.setVisibility(View.VISIBLE);
            rightRail.setVisibility(View.VISIBLE);

            if (curIdx[0] < 0) curIdx[0] = 0;
            if (curIdx[0] >= activeList.size()) curIdx[0] = activeList.size() - 1;
            final DmVideoItem it = activeList.get(curIdx[0]);

            // Update bottom overlay
            String initial = it.senderName.isEmpty() ? "?" : it.senderName.substring(0, 1).toUpperCase(Locale.ROOT);
            int avColor = AVATAR_PALETTE[Math.abs(it.senderName.hashCode()) % AVATAR_PALETTE.length];
            senderAv.setText(initial);
            senderAv.setBackground(HerMaxShapes.pill(avColor, 0, 0f));
            senderPillTv.setText(watchLaterMode[0]
                    ? HerLang.tr("Посмотреть позже", "Watch Later")
                    : (it.senderName + HerLang.tr(" делится с вами", " shared with you")));
            authorTv.setText(!it.authorHandle.isEmpty() ? ("@" + it.authorHandle) : (HerLang.tr("Видео #", "Video #") + it.aid));
            captionTv.setText(!it.title.isEmpty() ? it.title
                    : HerLang.tr("Свайп вверх / вниз для переключения роликов", "Swipe up / down to switch videos"));
            counterTv.setText((curIdx[0] + 1) + " / " + activeList.size()
                    + HerLang.tr(" · Свайп вверх для следующего", " · Swipe up for next"));

            // Update Watch Later button tint
            boolean savedWl = HerWatchLater.isSaved(it.aid);
            wlBtn.setBackground(HerMaxShapes.ripplePill(
                    savedWl ? theme.primaryAccent : 0x6E12151E, 0x33FFFFFF,
                    savedWl ? 0 : 0x38FFFFFF, Math.max(1f, 0.8f * d)));

            // Cover poster
            coverView.setImageDrawable(null);
            coverView.setVisibility(View.VISIBLE);
            HerTokDownloader.CapturedMedia liveCm = HerTokDownloader.findByAid(it.aid);
            String cov = !it.coverUrl.isEmpty() ? it.coverUrl : (liveCm != null ? liveCm.coverUrl : "");
            if (!cov.isEmpty()) {
                HerMaxSheet.loadRoundedThumbAsync(coverView, cov, Math.round(720), 0f);
            }

            // Wire action buttons for current item
            openTtBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                markWatched(it.aid);
                dlg.dismiss();
                openAweme(act, it.aid, it.authorHandle);
            });
            openInTtCenterBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                markWatched(it.aid);
                dlg.dismiss();
                openAweme(act, it.aid, it.authorHandle);
            });
            wlBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                boolean nowSaved = HerWatchLater.toggleRaw(act, it.aid, it.authorHandle, it.title,
                        cov, it.videoUrl, it.audioUrl, it.durationSec);
                wlBtn.setBackground(HerMaxShapes.ripplePill(
                        nowSaved ? theme.primaryAccent : 0x6E12151E, 0x33FFFFFF,
                        nowSaved ? 0 : 0x38FFFFFF, Math.max(1f, 0.8f * d)));
                Toast.makeText(act,
                        nowSaved ? HerLang.tr("Сохранено в «Посмотреть позже»", "Saved to Watch Later")
                                : HerLang.tr("Убрано из очереди", "Removed from queue"),
                        Toast.LENGTH_SHORT).show();
            });
            dlBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerTokDownloader.CapturedMedia cm = HerTokDownloader.findByAid(it.aid);
                if (cm != null && !cm.videoUrls.isEmpty()) {
                    HerTokDownloader.downloadCapturedAsync(act, cm, false, null);
                } else if (!it.videoUrl.isEmpty()) {
                    HerTokDownloader.downloadMediaAsync(act, it.videoUrl, false, "dm_" + it.aid, null);
                } else {
                    Toast.makeText(act,
                            HerLang.tr("Открой ролик в TikTok, чтобы захватить HD поток", "Open video in TikTok to capture HD stream"),
                            Toast.LENGTH_SHORT).show();
                }
            });
            podBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                String u = !it.videoUrl.isEmpty() ? it.videoUrl : it.audioUrl;
                if (u.isEmpty() && liveCm != null) {
                    u = !liveCm.videoUrl.isEmpty() ? liveCm.videoUrl : liveCm.audioUrl;
                }
                if (u.isEmpty()) {
                    Toast.makeText(act,
                            HerLang.tr("Нет кэшированного аудиопотока для этого ролика", "No cached audio stream for this video"),
                            Toast.LENGTH_SHORT).show();
                } else {
                    HerBackgroundAudio.startPlaylist(act, Collections.singletonList(new HerBackgroundAudio.Track(
                            it.aid, !it.title.isEmpty() ? it.title : (HerLang.tr("От ", "From ") + it.senderName),
                            HerLang.tr("Личка · ", "DMs · ") + it.senderName, u, it.audioUrl, cov, 0L)), 0);
                }
            });

            // Mark watched after 1.1s
            MAIN.postDelayed(() -> {
                if (loadToken[0] == myToken && dlg.isShowing()) {
                    markWatched(it.aid);
                    if (watchLaterMode[0]) HerWatchLater.markWatched(it.aid);
                }
            }, 1100L);

            // Resolve playable video URLs
            final List<String> playUrls = new ArrayList<>();
            if (liveCm != null && !liveCm.videoUrls.isEmpty()) playUrls.addAll(liveCm.videoUrls);
            if (!it.videoUrl.isEmpty() && !playUrls.contains(it.videoUrl)) playUrls.add(it.videoUrl);

            if (playUrls.isEmpty()) {
                openInTtCenterBtn.setVisibility(View.VISIBLE);
                return;
            }

            spinner.setVisibility(View.VISIBLE);
            MEDIA_EXEC.execute(() -> {
                File localMp4 = HerTokDownloader.downloadToLocalCache(act, "dmvid_" + it.aid, playUrls, ".mp4");
                // Pre-fetch next video silently if available
                int nextI = curIdx[0] + 1;
                if (nextI < activeList.size()) {
                    DmVideoItem nxt = activeList.get(nextI);
                    if (!nxt.videoUrl.isEmpty()) {
                        HerTokDownloader.downloadToLocalCache(act, "dmvid_" + nxt.aid,
                                Collections.singletonList(nxt.videoUrl), ".mp4");
                    }
                }
                MAIN.post(() -> {
                    if (loadToken[0] != myToken || !dlg.isShowing()) return;
                    spinner.setVisibility(View.GONE);
                    if (localMp4 == null || !localMp4.exists() || localMp4.length() < 1024L) {
                        openInTtCenterBtn.setVisibility(View.VISIBLE);
                        return;
                    }
                    try {
                        MediaPlayer mp = new MediaPlayer();
                        mp.setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                                .build());
                        mp.setDataSource(localMp4.getAbsolutePath());
                        mp.setLooping(true);
                        if (surfaceRef[0] != null) mp.setSurface(surfaceRef[0]);
                        mp.setOnPreparedListener(p -> {
                            if (loadToken[0] != myToken) {
                                try { p.release(); } catch (Throwable ignored) {}
                                return;
                            }
                            adjustTextureAspect(textureView, p.getVideoWidth(), p.getVideoHeight());
                            coverView.setVisibility(View.GONE);
                            p.start();
                        });
                        mp.setOnErrorListener((p, what, extra) -> {
                            openInTtCenterBtn.setVisibility(View.VISIBLE);
                            return true;
                        });
                        mpRef[0] = mp;
                        mp.prepareAsync();
                    } catch (Throwable ignored) {
                        openInTtCenterBtn.setVisibility(View.VISIBLE);
                    }
                });
            });
        };

        textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                surfaceRef[0] = new Surface(st);
                MediaPlayer mp = mpRef[0];
                if (mp != null) {
                    try { mp.setSurface(surfaceRef[0]); } catch (Throwable ignored) {}
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {}
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                releasePlayer.run();
                if (surfaceRef[0] != null) {
                    try { surfaceRef[0].release(); } catch (Throwable ignored) {}
                    surfaceRef[0] = null;
                }
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });

        // Vertical swipe up/down + tap-to-pause touch controller on the stage
        stage.setOnTouchListener(new View.OnTouchListener() {
            private float downY = 0f;
            private float downX = 0f;
            private long downTs = 0L;
            private VelocityTracker vt;

            @Override
            public boolean onTouch(View v, MotionEvent ev) {
                if (vt == null) vt = VelocityTracker.obtain();
                vt.addMovement(ev);
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = ev.getRawX();
                        downY = ev.getRawY();
                        downTs = System.currentTimeMillis();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        float dy = ev.getRawY() - downY;
                        if (Math.abs(dy) > 12 * d && !activeList.isEmpty()) {
                            stage.setTranslationY(dy * 0.35f);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        float dy = ev.getRawY() - downY;
                        float dx = ev.getRawX() - downX;
                        vt.computeCurrentVelocity(1000);
                        float vy = vt.getYVelocity();
                        vt.recycle();
                        vt = null;
                        stage.animate().translationY(0f).setDuration(180L).start();

                        if (!activeList.isEmpty() && (Math.abs(dy) > 54 * d || Math.abs(vy) > 700f)
                                && Math.abs(dy) > Math.abs(dx)) {
                            if (dy < 0 && curIdx[0] + 1 < activeList.size()) {
                                HerMotion.hapticTick(v);
                                curIdx[0]++;
                                bindCurrentRef[0].run();
                            } else if (dy > 0 && curIdx[0] > 0) {
                                HerMotion.hapticTick(v);
                                curIdx[0]--;
                                bindCurrentRef[0].run();
                            }
                            return true;
                        }
                        if (Math.abs(dy) < 12 * d && Math.abs(dx) < 12 * d
                                && (System.currentTimeMillis() - downTs) < 350L) {
                            MediaPlayer mp = mpRef[0];
                            if (mp != null) {
                                try {
                                    if (mp.isPlaying()) {
                                        mp.pause();
                                        isPaused[0] = true;
                                        centerPlayBadge.setVisibility(View.VISIBLE);
                                    } else {
                                        mp.start();
                                        isPaused[0] = false;
                                        centerPlayBadge.setVisibility(View.GONE);
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        }
                        return true;
                    }
                    default:
                        return false;
                }
            }
        });

        reloadFeedRef[0] = () -> {
            activeList.clear();
            if (watchLaterMode[0]) {
                modePill.setText(HerLang.tr("Личка (", "DMs (") + count() + ")");
                senderDropTv.setText(HerLang.tr("Посмотреть позже", "Watch Later"));
                dropArrow.setVisibility(View.GONE);
                List<HerWatchLater.QueueItem> wl = HerWatchLater.getFiltered("", 0);
                for (HerWatchLater.QueueItem wi : wl) {
                    activeList.add(new DmVideoItem(
                            wi.aid, "", HerLang.tr("Посмотреть позже", "Watch Later"), wi.handle, wi.title,
                            wi.coverUrl, wi.videoUrl, wi.audioUrl, wi.durationSec,
                            wi.addedAtMs, wi.watched, false));
                }
            } else {
                modePill.setText(HerLang.tr("Позже (", "Later (") + HerWatchLater.count() + ")");
                dropArrow.setVisibility(View.VISIBLE);
                if (!onlySelected[0] || selectedSenders.isEmpty()) {
                    senderDropTv.setText(HerLang.tr("Все отправители", "All senders"));
                } else {
                    StringBuilder sb = new StringBuilder();
                    int shown = 0;
                    for (String s : selectedSenders) {
                        if (shown > 0) sb.append(", ");
                        sb.append(s);
                        shown++;
                        if (shown >= 2) break;
                    }
                    if (selectedSenders.size() > 2) sb.append(" +").append(selectedSenders.size() - 2);
                    senderDropTv.setText(sb.toString());
                }
                activeList.addAll(getFiltered(onlySelected[0], selectedSenders));
            }
            bindCurrentRef[0].run();
        };

        senderDropPill.setOnClickListener(v -> {
            if (watchLaterMode[0]) return;
            HerMotion.hapticTick(v);
            showSenderFilterSheet(act, theme, onlySelected, selectedSenders, () -> {
                saveSenderFilter(onlySelected[0], selectedSenders);
                curIdx[0] = 0;
                reloadFeedRef[0].run();
            });
        });

        refBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            Toast.makeText(act, HerLang.tr("Сканируем ЛС...", "Scanning DMs..."), Toast.LENGTH_SHORT).show();
            scanConversationsAsync(() -> {
                if (dlg.isShowing()) {
                    reloadFeedRef[0].run();
                    Toast.makeText(act, HerLang.tr("Найдено видео из ЛС: ", "DM videos found: ") + count(), Toast.LENGTH_SHORT).show();
                }
            });
        });

        dlg.setOnDismissListener(di -> {
            loadToken[0]++;
            releasePlayer.run();
            HerNavStyler.refreshActive();
        });

        dlg.setContentView(root);
        dlg.show();
        reloadFeedRef[0].run();
        final int countBeforeScan = count();
        scanConversationsAsync(() -> {
            if (dlg.isShowing() && (activeList.isEmpty() || count() != countBeforeScan)) {
                reloadFeedRef[0].run();
            }
        });
    }

    /** Sleek "Отправители" bottom sheet matching Video 2 ("Все" | "Только выбранные" + chat types & checkmarks). */
    private static void showSenderFilterSheet(
            final Activity act, final HerTokTheme theme,
            final boolean[] onlySelectedOut, final Set<String> selectedOut,
            final Runnable onSaved) {
        final float d = act.getResources().getDisplayMetrics().density;
        final List<SenderInfo> senders = collectSenders();

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Отправители", "Senders"),
                HerLang.tr("Чьи видео показывать в «Личке»", "Whose videos to show in DM Feed"));

        final boolean[] draftOnly = {onlySelectedOut[0]};
        final Set<String> draftSel = new LinkedHashSet<>(selectedOut);

        // Segmented toggle: Все | Только выбранные
        LinearLayout segWrap = new LinearLayout(act);
        segWrap.setOrientation(LinearLayout.HORIZONTAL);
        segWrap.setPadding(Math.round(4 * d), Math.round(4 * d), Math.round(4 * d), Math.round(4 * d));
        segWrap.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 999f));

        final TextView btnAll = new TextView(act);
        btnAll.setText(HerLang.tr("Все", "All"));
        btnAll.setGravity(Gravity.CENTER);
        btnAll.setTextSize(13f);
        btnAll.setPadding(Math.round(10 * d), Math.round(9 * d), Math.round(10 * d), Math.round(9 * d));

        final TextView btnSel = new TextView(act);
        btnSel.setText(HerLang.tr("Только выбранные", "Selected only"));
        btnSel.setGravity(Gravity.CENTER);
        btnSel.setTextSize(13f);
        btnSel.setPadding(Math.round(10 * d), Math.round(9 * d), Math.round(10 * d), Math.round(9 * d));

        segWrap.addView(btnAll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        segWrap.addView(btnSel, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        swlp.bottomMargin = Math.round(12 * d);
        sheet.addView(segWrap, swlp);

        ScrollView sv = new ScrollView(act);
        final LinearLayout listCol = new LinearLayout(act);
        listCol.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listCol);
        sheet.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.42f)));

        final Runnable[] renderRef = new Runnable[1];
        renderRef[0] = () -> {
            btnAll.setTextColor(!draftOnly[0] ? theme.onPrimaryAccent : theme.textSecondary);
            btnAll.setTypeface(Typeface.create("sans-serif-medium", !draftOnly[0] ? Typeface.BOLD : Typeface.NORMAL));
            btnAll.setBackground(!draftOnly[0] ? HerMaxShapes.pill(theme.primaryAccent, 0, 0f) : null);

            btnSel.setTextColor(draftOnly[0] ? theme.onPrimaryAccent : theme.textSecondary);
            btnSel.setTypeface(Typeface.create("sans-serif-medium", draftOnly[0] ? Typeface.BOLD : Typeface.NORMAL));
            btnSel.setBackground(draftOnly[0] ? HerMaxShapes.pill(theme.primaryAccent, 0, 0f) : null);

            listCol.removeAllViews();
            if (senders.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(HerLang.tr("Пока нет отправителей. Открой чаты или нажми «Скан», чтобы собрать видео из переписок.",
                        "No senders yet. Open chats or tap Scan to collect videos from conversations."));
                empty.setTextColor(theme.textSecondary);
                empty.setTextSize(13f);
                empty.setPadding(Math.round(12 * d), Math.round(16 * d), Math.round(12 * d), Math.round(16 * d));
                listCol.addView(empty);
                return;
            }
            for (final SenderInfo si : senders) {
                boolean checked = !draftOnly[0] || draftSel.contains(si.name);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
                row.setBackground(HerMaxShapes.rippleSquircle(
                        theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, 16 * d));

                // Avatar circle
                TextView av = new TextView(act);
                av.setText(si.name.isEmpty() ? "?" : si.name.substring(0, 1).toUpperCase(Locale.ROOT));
                av.setGravity(Gravity.CENTER);
                av.setTextColor(Color.WHITE);
                av.setTextSize(14f);
                av.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                int avClr = AVATAR_PALETTE[Math.abs(si.name.hashCode()) % AVATAR_PALETTE.length];
                av.setBackground(HerMaxShapes.pill(avClr, 0, 0f));
                LinearLayout.LayoutParams avlp = new LinearLayout.LayoutParams(Math.round(38 * d), Math.round(38 * d));
                avlp.rightMargin = Math.round(11 * d);
                row.addView(av, avlp);

                // Name + chat type & video count
                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView nameTv = new TextView(act);
                nameTv.setText(si.name);
                nameTv.setTextColor(theme.textPrimary);
                nameTv.setTextSize(14.5f);
                nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                nameTv.setSingleLine(true);
                nameTv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(nameTv);

                TextView subTv = new TextView(act);
                subTv.setText((si.isGroup ? HerLang.tr("Группа", "Group") : HerLang.tr("Личный чат", "Direct chat"))
                        + " · " + si.count + HerLang.tr(" видео", " videos"));
                subTv.setTextColor(theme.textSecondary);
                subTv.setTextSize(12f);
                col.addView(subTv);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                // Right circular check indicator
                FrameLayout chk = new FrameLayout(act);
                chk.setBackground(checked
                        ? HerMaxShapes.pill(theme.primaryAccent, 0, 0f)
                        : HerMaxShapes.pill(0x00000000, theme.strokeSubtle, Math.max(1f, 1.4f * d)));
                if (checked) {
                    ImageView iv = new ImageView(act);
                    iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_CHECK, theme.onPrimaryAccent, false));
                    chk.addView(iv, new FrameLayout.LayoutParams(Math.round(13 * d), Math.round(13 * d), Gravity.CENTER));
                }
                row.addView(chk, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));

                row.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    if (!draftOnly[0]) {
                        draftOnly[0] = true;
                        draftSel.clear();
                        draftSel.add(si.name);
                    } else if (draftSel.contains(si.name)) {
                        draftSel.remove(si.name);
                    } else {
                        draftSel.add(si.name);
                    }
                    renderRef[0].run();
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(7 * d);
                listCol.addView(row, rlp);
            }
        };

        btnAll.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            draftOnly[0] = false;
            renderRef[0].run();
        });
        btnSel.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            draftOnly[0] = true;
            renderRef[0].run();
        });
        renderRef[0].run();

        TextView saveBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сохранить", "Save"), 1, v -> {
            onlySelectedOut[0] = draftOnly[0];
            selectedOut.clear();
            selectedOut.addAll(draftSel);
            dlg.dismiss();
            if (onSaved != null) onSaved.run();
        });
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sblp.topMargin = Math.round(10 * d);
        sheet.addView(saveBtn, sblp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static void promptPasteLink(Activity act, HerTokTheme theme, float d, Runnable onAdded) {
        final EditText et = new EditText(act);
        et.setHint("https://www.tiktok.com/@.../video/...");
        et.setTextColor(theme.textPrimary);
        et.setHintTextColor(theme.textSecondary);
        et.setSingleLine(true);
        et.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, 0, 0f, 14 * d));
        et.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
        HerMaxSheet.showCenterCard(act, theme, HerLang.tr("Добавить ролик в «Личку»", "Add video to DM Feed"), et,
                HerLang.tr("Добавить", "Add"), v -> {
                    String val = et.getText().toString().trim();
                    String aid = extractAidFromRaw(val);
                    if (aid.isEmpty()) {
                        Toast.makeText(act, HerLang.tr("Не найдена ссылка с ID ролика", "No video ID link found"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    observeRawDmContent("", HerLang.tr("Вручную из ЛС", "Added manually"), val);
                    if (onAdded != null) onAdded.run();
                },
                HerLang.tr("Отмена", "Cancel"), null, null, null);
    }

    private static FrameLayout makeCircleGlassBtn(Activity act, float d, int iconId, int sizeDp) {
        FrameLayout fl = new FrameLayout(act);
        fl.setBackground(HerMaxShapes.ripplePill(0x6E12151E, 0x33FFFFFF, 0x38FFFFFF, Math.max(1f, 0.8f * d)));
        ImageView iv = new ImageView(act);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconId, Color.WHITE, false));
        int icoPx = Math.round((sizeDp * 0.48f) * d);
        fl.addView(iv, new FrameLayout.LayoutParams(icoPx, icoPx, Gravity.CENTER));
        fl.setLayoutParams(new LinearLayout.LayoutParams(Math.round(sizeDp * d), Math.round(sizeDp * d)));
        return fl;
    }

    private static void addRailItem(Activity act, LinearLayout rail, FrameLayout btn, String label, float d) {
        rail.addView(btn);
        TextView tv = new TextView(act);
        tv.setText(label);
        tv.setTextColor(0xDDFFFFFF);
        tv.setTextSize(10.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(3 * d);
        lp.bottomMargin = Math.round(12 * d);
        rail.addView(tv, lp);
    }

    private static void adjustTextureAspect(TextureView tv, int vw, int vh) {
        if (tv == null || vw <= 0 || vh <= 0) return;
        int sw = tv.getWidth();
        int sh = tv.getHeight();
        if (sw <= 0 || sh <= 0) return;
        float videoRatio = (float) vw / (float) vh;
        float viewRatio = (float) sw / (float) sh;
        float sx = 1f;
        float sy = 1f;
        if (videoRatio > viewRatio) {
            sy = viewRatio / videoRatio;
        } else {
            sx = videoRatio / viewRatio;
        }
        android.graphics.Matrix m = new android.graphics.Matrix();
        m.setScale(sx, sy, sw * 0.5f, sh * 0.5f);
        tv.setTransform(m);
    }

    public static void openAweme(Context ctx, String aid, String handle) {
        if (ctx == null || aid == null || aid.isEmpty()) return;
        String pkg = ctx.getPackageName();
        String web = "https://www.tiktok.com/" + (handle != null && !handle.isEmpty() ? ("@" + handle) : "tiktok")
                + "/video/" + aid;
        String[] uris = {
            "snssdk1233://aweme/detail/" + aid,
            "snssdk1180://aweme/detail/" + aid,
            "tiktok://aweme/detail/" + aid,
            web
        };
        for (String u : uris) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                i.setPackage(pkg);
                if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                return;
            } catch (Throwable ignored) {
            }
        }
        try {
            Intent w = new Intent(Intent.ACTION_VIEW, Uri.parse(web));
            if (!(ctx instanceof Activity)) w.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(w);
        } catch (Throwable ignored) {
        }
    }

    private static Object invoke0(Object obj, String name) {
        if (obj == null) return null;
        try {
            Method m = obj.getClass().getMethod(name);
            m.setAccessible(true);
            return m.invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String invokeStr(Object obj, String name) {
        Object v = invoke0(obj, name);
        return v instanceof String ? ((String) v).trim() : "";
    }

    private static Object readFieldObj(Object obj, String name) {
        if (obj == null) return null;
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static String readStrField(Object obj, String name) {
        Object v = readFieldObj(obj, name);
        return v instanceof String ? ((String) v).trim() : "";
    }
}
