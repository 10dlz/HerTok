/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * DM Streaks manager rebuilt for TikTok 48.0.3:
 * - Discovers conversations via X.0DT9 -> X.0CBX -> X.0Bir (ConversationListModelImpl).
 * - Loads user's OWN TikTok stickers (favorites, recents, sets) via IMStickerApi -> X.18X8.
 * - Sends real stickers via IMStickerApi.getImStickerMessageService() (X.18Y6.LJIJ / LJIIJ)
 *   and real text fallback via official MessageSender (X.0NYQ.LIZ(X.0NYP.LIZ) -> X.0pMW)
 *   with verified X.0E6W delivery callbacks.
 * - Provides the live interactive `dlz10.xyz` ("АГАНЕК!!") chat preview widget.
 */
public final class HerTokStreaks {
    private static final String STREAK_PREFS = "hertok_streaks_cache";
    private static final String KEY_ENTRIES = "entries_json";
    private static final String KEY_LAST_EXTENDED_PREFIX = "last_ext_ymd_";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final ExecutorService IMG_EXEC = Executors.newFixedThreadPool(2);
    private static final LruCache<String, Bitmap> STICKER_BMP_CACHE = new LruCache<>(32);
    private static volatile boolean sLoaded = false;
    private static volatile long sLastAutoCheckMs = 0L;
    private static volatile long sLastRemindToastMs = 0L;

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
            long diff = endAtSec - nowSec;
            return diff <= 0L ? 0L : (diff / 3600L);
        }
    }

    public static final class FriendCandidate {
        public final String key;
        public final String convId;
        public final String peerUid;
        public final String peerSecUid;
        public final String displayName;
        public final String handle;
        public final int streakCount;
        public final long hoursLeft;

        public FriendCandidate(String key, String convId, String peerUid, String peerSecUid,
                String displayName, String handle, int streakCount, long hoursLeft) {
            this.key = key;
            this.convId = convId;
            this.peerUid = peerUid;
            this.peerSecUid = peerSecUid;
            this.displayName = displayName;
            this.handle = handle;
            this.streakCount = streakCount;
            this.hoursLeft = hoursLeft;
        }
    }

    public static final class ThreeDayPlan {
        public final String key;
        public final String convId;
        public final String peerUid;
        public final String peerSecUid;
        public final String displayName;
        public int daysDone;
        public String lastSentYmd;
        public long lastSentMs;
        public boolean active;
        public String lastStatus;

        public ThreeDayPlan(String key, String convId, String peerUid, String peerSecUid,
                String displayName, int daysDone, String lastSentYmd, long lastSentMs,
                boolean active, String lastStatus) {
            this.key = key;
            this.convId = convId;
            this.peerUid = peerUid;
            this.peerSecUid = peerSecUid;
            this.displayName = displayName;
            this.daysDone = daysDone;
            this.lastSentYmd = lastSentYmd;
            this.lastSentMs = lastSentMs;
            this.active = active;
            this.lastStatus = lastStatus;
        }
    }

    public static final class UserSticker {
        public final String key;
        public final String kind; // "item" (StickerItem) or "set" (SetSticker)
        public final long id;
        public final long setId;
        public final String title;
        public final String thumbUrl;
        public final String sourceTag;
        public final Object rawObject;

        public UserSticker(String key, String kind, long id, long setId,
                String title, String thumbUrl, String sourceTag, Object rawObject) {
            this.key = key;
            this.kind = kind;
            this.id = id;
            this.setId = setId;
            this.title = title == null ? "" : title;
            this.thumbUrl = thumbUrl == null ? "" : thumbUrl;
            this.sourceTag = sourceTag == null ? "" : sourceTag;
            this.rawObject = rawObject;
        }

        public String toJson() {
            try {
                JSONObject o = new JSONObject();
                o.put("k", key);
                o.put("kind", kind);
                o.put("id", id);
                o.put("sid", setId);
                o.put("t", title);
                o.put("u", thumbUrl);
                o.put("src", sourceTag);
                return o.toString();
            } catch (Throwable ignored) {
                return "";
            }
        }

        public static UserSticker fromJson(String raw) {
            if (raw == null || raw.trim().isEmpty()) return null;
            try {
                JSONObject o = new JSONObject(raw);
                String k = o.optString("k", "");
                if (k.isEmpty()) return null;
                return new UserSticker(
                        k,
                        o.optString("kind", "item"),
                        o.optLong("id", 0L),
                        o.optLong("sid", 0L),
                        o.optString("t", ""),
                        o.optString("u", ""),
                        o.optString("src", ""),
                        null);
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    public interface SendCallback {
        void onResult(boolean ok, String message);
    }

    public interface BatchCallback {
        void onDone(int sentCount, int skippedCount, String summary);
    }

    private static final Map<String, StreakSnapshot> CACHE = new ConcurrentHashMap<>();
    private static final Map<String, UserSticker> LIVE_STICKERS = new ConcurrentHashMap<>();

    private HerTokStreaks() {}

    // ---- StreakData Observer ----

    public static Object observeStreak(String convId, Object streakData) {
        if (!HerTokConfig.isStreaksMonitor() || convId == null || convId.isEmpty() || streakData == null) {
            return streakData;
        }
        ensureLoaded();
        try {
            int streak = readIntField(streakData, "streak", -1);
            int level = readIntObjField(streakData, "level", 0);
            long endAt = readLongField(streakData, "endAt", 0L);
            long activeBefore = readLongField(streakData, "activeBefore", 0L);
            int restoreCnt = readIntObjField(streakData, "restoreRemaining", 0);

            if (streak >= 0 || endAt > 0L) {
                StreakSnapshot snap = new StreakSnapshot(
                        convId, streak, level, endAt, activeBefore, restoreCnt, System.currentTimeMillis());
                CACHE.put(convId, snap);
                if (streak >= 3) {
                    markThreeDayReachedIfMatched(convId, streak);
                }
                save();
            }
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
        save();
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        ensureLoaded();
        long now = System.currentTimeMillis();
        if (now - sLastAutoCheckMs < 15 * 60_000L) return;

        boolean needAuto = HerTokConfig.isStreakAutoExtend() || hasActivePendingThreeDayPlan();
        boolean needRemind = HerTokConfig.isStreakRemind();
        if (!needAuto && !needRemind) return;
        sLastAutoCheckMs = now;

        if (needRemind && now - sLastRemindToastMs >= 60 * 60_000L) {
            String today = todayYmd();
            int expiring = 0;
            for (StreakSnapshot s : CACHE.values()) {
                long h = s.hoursLeft();
                if (s.count > 0 && h >= 0 && h <= 5 && !isExtendedToday(s.convId, today)) {
                    expiring++;
                }
            }
            if (expiring > 0) {
                sLastRemindToastMs = now;
                int cnt = expiring;
                MAIN.post(() -> {
                    try {
                        Toast.makeText(activity,
                                "HerTok: истекает " + cnt + " огоньков — открой HerTok для продления",
                                Toast.LENGTH_LONG).show();
                    } catch (Throwable ignored) {
                    }
                });
            }
        }

        if (needAuto) {
            EXEC.execute(() -> extendAllDueSync(null));
        }
    }

    // ---- User's Own TikTok Stickers (48.0.3 IMStickerApi -> X.18X8) ----

    public static UserSticker getSelectedSticker() {
        UserSticker saved = UserSticker.fromJson(HerTokConfig.getStreakStickerJson());
        if (saved != null) {
            UserSticker live = LIVE_STICKERS.get(saved.key);
            if (live != null) return live;
        }
        List<UserSticker> all = loadUserStickers();
        if (saved != null) {
            for (UserSticker st : all) {
                if (st.key.equals(saved.key) || (saved.id > 0L && st.id == saved.id)) {
                    return st;
                }
            }
            return saved;
        }
        return all.isEmpty() ? null : all.get(0);
    }

    public static void selectSticker(UserSticker sticker) {
        if (sticker == null) return;
        LIVE_STICKERS.put(sticker.key, sticker);
        HerTokConfig.setBoolean(HerTokConfig.KEY_STREAK_USE_STICKER, true);
        HerTokConfig.setString(HerTokConfig.KEY_STREAK_STICKER_JSON, sticker.toJson());
    }

    public interface StickersCallback {
        void onLoaded(List<UserSticker> stickers);
    }

    /**
     * Triggers TikTok 48.0.3's BasicStickerRepository (X.18X8) to fetch user's
     * favorites and added sticker sets from API/DB, polls briefly until populated,
     * and invokes callback on main thread.
     */
    public static void refreshStickersAsync(boolean forceRemote, StickersCallback cb) {
        EXEC.execute(() -> {
            List<UserSticker> loaded = refreshStickersBlocking(forceRemote, 4500L);
            if (cb != null) {
                MAIN.post(() -> cb.onLoaded(loaded));
            }
        });
    }

    public static List<UserSticker> refreshStickersBlocking(boolean forceRemote, long maxWaitMs) {
        try {
            Object api = resolveStickerApi();
            Object store = api != null ? resolveStickerStore(api) : null;
            if (store != null) {
                triggerRepoRefresh(store, forceRemote);
            }
        } catch (Throwable ignored) {
        }
        List<UserSticker> list = loadUserStickers();
        long deadline = System.currentTimeMillis() + Math.max(0L, maxWaitMs);
        while (list.isEmpty() && System.currentTimeMillis() < deadline) {
            try {
                Thread.sleep(450L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            list = loadUserStickers();
        }
        return list;
    }

    private static void triggerRepoRefresh(Object store, boolean force) {
        if (store == null) return;
        try {
            Method mFav = store.getClass().getMethod("refreshFavouriteStickers", boolean.class, boolean.class, String.class);
            mFav.invoke(store, Boolean.TRUE, Boolean.valueOf(force), "chat");
        } catch (Throwable ignored) {
        }
        try {
            Method mSets = store.getClass().getMethod("refreshAddedStickerSets", boolean.class, boolean.class, String.class);
            mSets.invoke(store, Boolean.TRUE, Boolean.valueOf(force), "chat");
        } catch (Throwable ignored) {
        }
    }

    /**
     * Reads the user's real TikTok stickers (favorites, recents, and sticker sets)
     * from IMStickerApi -> LX/18Y6.LJIJJLI() -> LX/18X8 (BasicStickerRepository).
     */
    public static List<UserSticker> loadUserStickers() {
        Map<String, UserSticker> out = new LinkedHashMap<>();
        try {
            Object api = resolveStickerApi();
            if (api != null) {
                Object store = resolveStickerStore(api);
                if (store != null) {
                    // 1. Favorites: X.18X8.LJIIJ (getFavouriteStickersFlow -> StateFlow<LX/0Hii<List<StickerItem>>>)
                    Object favFlow = invokeNoArg(store, "getFavouriteStickersFlow");
                    if (favFlow == null) favFlow = readFieldObj(store, "LJIIJ");
                    Object favList = unwrapFlowList(favFlow);
                    collectStickerItems(favList, "Избранное", out);

                    // 2. Recents: X.18X8.LJI (LX/0fvg -> LIZ: StateFlow<List<StickerItem>>)
                    Object recHolder = readFieldObj(store, "LJI");
                    if (recHolder != null) {
                        Object recFlow = readFieldObj(recHolder, "LIZ");
                        Object recList = unwrapFlowList(recFlow != null ? recFlow : recHolder);
                        collectStickerItems(recList, "Недавние", out);
                    }

                    // 3. Sticker Sets: X.18X8.LJIIL (Map<Long, StateFlow<LX/0Hii<List<SetSticker>>>>)
                    //    + LJIILIIL, LJIILJJIL, LJIILL (Map<..., List<SetSticker>>)
                    for (String mapField : new String[]{"LJIIL", "LJIILIIL", "LJIILJJIL", "LJIILL"}) {
                        Object mObj = readFieldObj(store, mapField);
                        if (mObj instanceof Map<?, ?>) {
                            for (Map.Entry<?, ?> e : ((Map<?, ?>) mObj).entrySet()) {
                                Object v = e.getValue();
                                Object listObj = (v instanceof List<?>) ? v : unwrapFlowList(v);
                                if (listObj instanceof List<?>) {
                                    collectSetStickers((List<?>) listObj, "Набор", out);
                                }
                            }
                        }
                    }

                    // 4. If user has added sticker sets in LJIIIZ (getAddedStickerSetsFlow) whose items aren't fetched yet,
                    //    trigger refreshSetStickers(setIds, "chat") and also read any inline stickers.
                    Object setsFlow = invokeNoArg(store, "getAddedStickerSetsFlow");
                    if (setsFlow == null) setsFlow = readFieldObj(store, "LJIIIZ");
                    Object setsList = unwrapFlowList(setsFlow);
                    if (setsList instanceof List<?> && !((List<?>) setsList).isEmpty()) {
                        List<Long> missingSetIds = new ArrayList<>();
                        for (Object info : (List<?>) setsList) {
                            if (info == null) continue;
                            long sid = invokeLong(info, "getSetId", 0L);
                            if (sid <= 0L) sid = invokeLong(info, "getId", 0L);
                            if (sid > 0L) {
                                Object sf = null;
                                try {
                                    Method gsf = store.getClass().getMethod("getSetStickersFlow", long.class);
                                    sf = gsf.invoke(store, sid);
                                } catch (Throwable ignored) {
                                }
                                Object sl = unwrapFlowList(sf);
                                if (sl instanceof List<?> && !((List<?>) sl).isEmpty()) {
                                    collectSetStickers((List<?>) sl, "Набор", out);
                                } else {
                                    missingSetIds.add(sid);
                                }
                            }
                        }
                        if (!missingSetIds.isEmpty()) {
                            try {
                                Method mRef = store.getClass().getMethod("refreshSetStickers", List.class, String.class);
                                mRef.invoke(store, missingSetIds, "chat");
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        // Keep previously cached live stickers if still relevant
        for (UserSticker cached : LIVE_STICKERS.values()) {
            if (!out.containsKey(cached.key) && cached.rawObject != null) {
                out.put(cached.key, cached);
            }
        }
        for (UserSticker st : out.values()) {
            LIVE_STICKERS.put(st.key, st);
        }
        return new ArrayList<>(out.values());
    }

    private static Object unwrapFlowList(Object obj) {
        Object cur = obj;
        for (int step = 0; cur != null && step < 4; step++) {
            if (cur instanceof List<?>) return cur;
            Object next = invokeNoArg(cur, "getValue");
            if (next != null && next != cur) {
                cur = next;
                continue;
            }
            next = invokeNoArg(cur, "LIZ");
            if (next != null && next != cur) {
                cur = next;
                continue;
            }
            next = readFieldObj(cur, "_state");
            if (next != null && next != cur) {
                cur = next;
                continue;
            }
            next = readFieldObj(cur, "LIZ");
            if (next != null && next != cur) {
                cur = next;
                continue;
            }
            break;
        }
        return (cur instanceof List<?>) ? cur : null;
    }

    private static Object resolveStickerApi() {
        try {
            Class<?> apiCls = Class.forName("com.ss.android.ugc.aweme.im.sticker.api.IMStickerApi");
            Field f = apiCls.getField("LIZ");
            Object comp = f.get(null);
            if (comp != null) {
                return comp.getClass().getMethod("LIZ").invoke(comp);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object resolveStickerStore(Object api) {
        // Primary in TikTok 48.0.3: IMStickerApi.getImStickerMessageService() -> LX/18Y6.LJIJJLI() -> LX/18X8
        try {
            Object msgSvc = invokeNoArg(api, "getImStickerMessageService");
            if (msgSvc != null) {
                Object cache = invokeNoArg(msgSvc, "LJIJJLI");
                if (cache != null) return cache;
                cache = readFieldObj(msgSvc, "LIZIZ");
                if (cache != null) return cache;
            }
        } catch (Throwable ignored) {
        }
        try {
            Object storeSvc = invokeNoArg(api, "getImStickerStoreService");
            if (storeSvc != null) {
                for (Method m : storeSvc.getClass().getMethods()) {
                    if (m.getParameterTypes().length == 0
                            && m.getReturnType().getName().endsWith("18X8")) {
                        Object cache = m.invoke(storeSvc);
                        if (cache != null) return cache;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void collectStickerItems(Object listObj, String source, Map<String, UserSticker> out) {
        if (!(listObj instanceof List<?>)) return;
        for (Object item : (List<?>) listObj) {
            if (item == null) continue;
            try {
                Object base = readFieldObj(item, "stickerBase");
                if (base == null) base = invokeNoArg(item, "getStickerBase");
                long id = 0L;
                String title = "";
                if (base != null) {
                    id = readLongField(base, "id", 0L);
                    if (id == 0L) id = invokeLong(base, "getId", 0L);
                    title = readStrField(base, "title");
                    if (title.isEmpty()) title = invokeStr(base, "getTitle");
                }
                if (id <= 0L) id = Math.abs(item.hashCode());
                String url = extractStickerItemUrl(item, base);
                String key = "item:" + id;
                if (!out.containsKey(key)) {
                    out.put(key, new UserSticker(key, "item", id, 0L,
                            title.isEmpty() ? ("Стикер #" + (id % 10000)) : title,
                            url, source, item));
                }
                if (out.size() >= 48) return;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void collectSetStickers(List<?> list, String source, Map<String, UserSticker> out) {
        for (Object st : list) {
            if (st == null) continue;
            try {
                long id = invokeLong(st, "getStickerId", 0L);
                long setId = invokeLong(st, "getSetId", 0L);
                if (id <= 0L) id = Math.abs(st.hashCode());
                String title = invokeStr(st, "getName");
                String url = extractSetStickerUrl(st);
                String key = "set:" + setId + ":" + id;
                if (!out.containsKey(key)) {
                    out.put(key, new UserSticker(key, "set", id, setId,
                            title.isEmpty() ? ("Стикер #" + (id % 10000)) : title,
                            url, source, st));
                }
                if (out.size() >= 64) return;
            } catch (Throwable ignored) {
            }
        }
    }

    private static String extractStickerItemUrl(Object item, Object base) {
        String u = firstUrlFromObject(invokeNoArg(item, "currentThumbnail"));
        if (!u.isEmpty()) return u;
        if (base != null) {
            u = firstUrlFromObject(readFieldObj(base, "image"));
            if (!u.isEmpty()) return u;
            u = firstUrlFromObject(invokeNoArg(base, "getImage"));
            if (!u.isEmpty()) return u;
        }
        return "";
    }

    private static String extractSetStickerUrl(Object st) {
        for (String m : new String[]{"getStaticUrl", "getAnimateUrl"}) {
            Object holder = invokeNoArg(st, m);
            if (holder == null) continue;
            for (String f : new String[]{"midResolutionUrl", "lowResolutionUrl", "highResolutionUrl"}) {
                Object um = readFieldObj(holder, f);
                String u = firstUrlFromObject(um);
                if (!u.isEmpty()) return u;
            }
            String u = firstUrlFromObject(holder);
            if (!u.isEmpty()) return u;
        }
        return "";
    }

    private static String firstUrlFromObject(Object obj) {
        if (obj == null) return "";
        if (obj instanceof String) {
            String s = (String) obj;
            return s.startsWith("http") ? s : "";
        }
        Object listObj = invokeNoArg(obj, "getUrlList");
        if (!(listObj instanceof List<?>)) listObj = readFieldObj(obj, "urlList");
        if (listObj instanceof List<?>) {
            for (Object u : (List<?>) listObj) {
                if (u instanceof String && ((String) u).startsWith("http")) {
                    return (String) u;
                }
            }
        }
        return "";
    }

    // ---- Conversation Discovery (48.0.3 X.0DT9 -> X.0CBX -> X.0Bir) ----

    public static List<FriendCandidate> loadFriendCandidates() {
        ensureLoaded();
        Map<String, FriendCandidate> map = new LinkedHashMap<>();
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        if (myUid <= 0L) {
            HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
            myUid = parseLong(me != null ? me.uid : "", 0L);
        }

        // 1. Live TikTok 48.0.3 IM conversations via X.0DT9.LIZ(TIKTOK_SOCIAL_IM) -> X.0CBX.LIZIZ (X.0Bir)
        try {
            Object convModel = resolveConvListModel48();
            if (convModel != null) {
                List<?> convs = fetchConversationList48(convModel);
                if (convs != null) {
                    for (Object conv : convs) {
                        if (conv == null) continue;
                        boolean isSingle = invokeBool(conv, "isSingleChat", false);
                        boolean isGroup = invokeBool(conv, "isGroupChat", false);
                        if (!isSingle && !isGroup) continue;
                        String cid = invokeStr(conv, "getConversationId");
                        if (cid.isEmpty()) continue;

                        String peerUid = "";
                        String peerSecUid = "";
                        String alias = "";
                        if (isSingle) {
                            try {
                                Object membersObj = invokeNoArg(conv, "getSingleChatMembers");
                                if (membersObj instanceof List<?>) {
                                    for (Object m : (List<?>) membersObj) {
                                        if (m == null) continue;
                                        long uidVal = invokeLong(m, "getUid", 0L);
                                        if (uidVal > 0L && uidVal != myUid) {
                                            peerUid = String.valueOf(uidVal);
                                            peerSecUid = invokeStr(m, "getSecUid");
                                            alias = invokeStr(m, "getAlias");
                                            break;
                                        }
                                    }
                                }
                            } catch (Throwable ignored) {
                            }
                            if (peerUid.isEmpty()) peerUid = extractPeerUidFromConvId(cid, myUid);
                        }

                        String coreName = "";
                        try {
                            Object core = invokeNoArg(conv, "getCoreInfo");
                            if (core != null) coreName = invokeStr(core, "getName");
                        } catch (Throwable ignored) {
                        }

                        String handle = !peerUid.isEmpty() ? nullToEmpty(HerTokBadges.lookupHandleByUid(peerUid)) : "";
                        String display = !alias.isEmpty() ? alias
                                : (!coreName.isEmpty() ? coreName
                                : (!handle.isEmpty() ? ("@" + handle)
                                : (!peerUid.isEmpty() ? ("ID " + peerUid) : ("Чат " + cid))));
                        StreakSnapshot snap = CACHE.get(cid);
                        int count = snap != null ? snap.count : 0;
                        long left = snap != null ? snap.hoursLeft() : -1L;
                        String key = !peerUid.isEmpty() ? ("uid:" + peerUid) : ("cid:" + cid);
                        map.put(key, new FriendCandidate(key, cid, peerUid, peerSecUid, display, handle, count, left));
                    }
                }
            }
        } catch (Throwable ignored) {
        }

        // 2. Tracked StreakCache fallback
        for (StreakSnapshot s : CACHE.values()) {
            String peerUid = extractPeerUidFromConvId(s.convId, myUid);
            String key = !peerUid.isEmpty() ? ("uid:" + peerUid) : ("cid:" + s.convId);
            if (!map.containsKey(key)) {
                String handle = !peerUid.isEmpty() ? nullToEmpty(HerTokBadges.lookupHandleByUid(peerUid)) : "";
                String display = handle.isEmpty() ? formatConvLabel(s.convId, peerUid) : "@" + handle;
                map.put(key, new FriendCandidate(key, s.convId, peerUid, "", display, handle, s.count, s.hoursLeft()));
            }
        }

        // 3. Observed contacts fallback
        Map<String, String> known = HerTokBadges.snapshotKnownContacts();
        for (Map.Entry<String, String> e : known.entrySet()) {
            String handle = e.getKey();
            String uid = e.getValue();
            if (uid == null || uid.isEmpty()) continue;
            if (myUid > 0L && String.valueOf(myUid).equals(uid)) continue;
            String key = "uid:" + uid;
            if (!map.containsKey(key)) {
                String cid = resolveConvIdForUid(uid, myUid);
                map.put(key, new FriendCandidate(key, cid, uid, "", "@" + handle, handle, 0, -1L));
            }
        }

        List<FriendCandidate> out = new ArrayList<>(map.values());
        Collections.sort(out, (a, b) -> {
            int cmp = Integer.compare(b.streakCount, a.streakCount);
            if (cmp != 0) return cmp;
            return a.displayName.compareToIgnoreCase(b.displayName);
        });
        return out;
    }

    private static Object resolveImService48() {
        try {
            Class<?> bizEnum = Class.forName("X.0BPf");
            Object socialIm = Enum.valueOf((Class<Enum>) bizEnum, "TIKTOK_SOCIAL_IM");
            Class<?> dt9 = Class.forName("X.0DT9");
            Method liz = dt9.getMethod("LIZ", bizEnum);
            return liz.invoke(null, socialIm);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object resolveConvListModel48() {
        Object svc = resolveImService48();
        if (svc == null) return null;
        return readFieldObj(svc, "LIZIZ");
    }

    private static List<?> fetchConversationList48(Object convModel) {
        if (convModel == null) return null;
        for (String mName : new String[]{"LIZJ", "LJJIJ", "LJJIJIIJIL"}) {
            try {
                Object res = invokeNoArg(convModel, mName);
                if (res instanceof List<?> && !((List<?>) res).isEmpty()) {
                    return (List<?>) res;
                }
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    private static String resolveConvIdForUid(String peerUid, long myUid) {
        if (peerUid != null && !peerUid.isEmpty()) {
            try {
                Class<?> cbx = Class.forName("X.0CBX");
                Method m = cbx.getMethod("LIZ", int.class, String.class);
                Object res = m.invoke(null, 0, peerUid);
                if (res instanceof String && !((String) res).isEmpty()) {
                    return (String) res;
                }
            } catch (Throwable ignored) {
            }
        }
        return buildSingleConvId(myUid, parseLong(peerUid, 0L));
    }

    public static String formatConvDisplay(String convId) {
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        String peerUid = extractPeerUidFromConvId(convId, myUid);
        if (!peerUid.isEmpty()) {
            String handle = HerTokBadges.lookupHandleByUid(peerUid);
            if (handle != null && !handle.isEmpty()) return "@" + handle;
        }
        return formatConvLabel(convId, peerUid);
    }

    // ---- "Авто 3 дня" Planner ----

    public static List<ThreeDayPlan> getThreeDayPlans() {
        List<ThreeDayPlan> out = new ArrayList<>();
        try {
            String raw = HerTokConfig.getStreak3DayTargetsJson();
            if (raw == null || raw.trim().isEmpty()) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String key = o.optString("k", "");
                if (key.isEmpty()) continue;
                out.add(new ThreeDayPlan(
                        key,
                        o.optString("c", ""),
                        o.optString("u", ""),
                        o.optString("su", ""),
                        o.optString("n", key),
                        o.optInt("d", 0),
                        o.optString("y", ""),
                        o.optLong("t", 0L),
                        o.optBoolean("a", true),
                        o.optString("st", "")));
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void addOrUpdateThreeDayPlan(FriendCandidate friend) {
        if (friend == null || friend.key == null || friend.key.isEmpty()) return;
        List<ThreeDayPlan> list = getThreeDayPlans();
        boolean found = false;
        for (ThreeDayPlan p : list) {
            if (p.key.equals(friend.key)) {
                p.active = true;
                if (p.daysDone >= 3) p.daysDone = 0;
                found = true;
                break;
            }
        }
        if (!found) {
            list.add(0, new ThreeDayPlan(
                    friend.key,
                    friend.convId,
                    friend.peerUid,
                    friend.peerSecUid,
                    friend.displayName,
                    0,
                    "",
                    0L,
                    true,
                    "Ожидает отправку стикера (0/3)"));
        }
        saveThreeDayPlans(list);
    }

    public static void addManualThreeDayTarget(String uidOrHandle) {
        if (uidOrHandle == null) return;
        String clean = uidOrHandle.trim();
        if (clean.startsWith("@")) clean = clean.substring(1).trim();
        if (clean.isEmpty()) return;

        String uid = "";
        String handle = "";
        if (isDigits(clean)) {
            uid = clean;
            String h = HerTokBadges.lookupHandleByUid(uid);
            if (h != null) handle = h;
        } else {
            handle = clean;
            for (Map.Entry<String, String> e : HerTokBadges.snapshotKnownContacts().entrySet()) {
                if (handle.equalsIgnoreCase(e.getKey())) {
                    uid = e.getValue();
                    break;
                }
            }
        }
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        String cid = !uid.isEmpty() ? resolveConvIdForUid(uid, myUid) : "";
        String key = !uid.isEmpty() ? ("uid:" + uid) : ("handle:" + handle.toLowerCase(Locale.ROOT));
        String disp = !handle.isEmpty() ? ("@" + handle) : ("ID " + uid);
        addOrUpdateThreeDayPlan(new FriendCandidate(key, cid, uid, "", disp, handle, 0, -1L));
    }

    public static void removeThreeDayPlan(String key) {
        if (key == null) return;
        List<ThreeDayPlan> list = getThreeDayPlans();
        List<ThreeDayPlan> next = new ArrayList<>();
        for (ThreeDayPlan p : list) {
            if (!key.equals(p.key)) next.add(p);
        }
        saveThreeDayPlans(next);
    }

    private static synchronized void saveThreeDayPlans(List<ThreeDayPlan> list) {
        try {
            JSONArray arr = new JSONArray();
            for (ThreeDayPlan p : list) {
                JSONObject o = new JSONObject();
                o.put("k", p.key);
                o.put("c", p.convId);
                o.put("u", p.peerUid);
                o.put("su", p.peerSecUid);
                o.put("n", p.displayName);
                o.put("d", p.daysDone);
                o.put("y", p.lastSentYmd);
                o.put("t", p.lastSentMs);
                o.put("a", p.active);
                o.put("st", p.lastStatus);
                arr.put(o);
            }
            HerTokConfig.setString(HerTokConfig.KEY_STREAK_3DAY_TARGETS, arr.toString());
        } catch (Throwable ignored) {
        }
    }

    private static boolean hasActivePendingThreeDayPlan() {
        String today = todayYmd();
        for (ThreeDayPlan p : getThreeDayPlans()) {
            if (p.active && p.daysDone < 3 && !today.equals(p.lastSentYmd)) return true;
        }
        return false;
    }

    private static void markThreeDayReachedIfMatched(String convId, int streak) {
        if (convId == null || convId.isEmpty()) return;
        List<ThreeDayPlan> plans = getThreeDayPlans();
        boolean changed = false;
        for (ThreeDayPlan p : plans) {
            if (p.active && convId.equals(p.convId) && streak >= 3) {
                p.daysDone = 3;
                p.active = false;
                p.lastStatus = "Огонёк зажжён (" + streak + " дн.)";
                changed = true;
            }
        }
        if (changed) saveThreeDayPlans(plans);
    }

    // ---- Official TikTok 48.0.3 Sticker & Text Message Delivery ----

    public static void extendAllDueAsync(BatchCallback cb) {
        EXEC.execute(() -> extendAllDueSync(cb));
    }

    private static void extendAllDueSync(BatchCallback cb) {
        ensureLoaded();
        String msgText = HerTokConfig.getStreakMsg();
        if (msgText == null || msgText.trim().isEmpty()) msgText = "+";
        String today = todayYmd();
        int sent = 0;
        int skipped = 0;
        String lastErr = "";

        if (HerTokConfig.isStreakAutoExtend() || cb != null) {
            for (StreakSnapshot s : CACHE.values()) {
                long left = s.hoursLeft();
                boolean due = (left < 0L || left <= 6L);
                if (s.count > 0 && due && !isExtendedToday(s.convId, today)) {
                    SendResult r = sendStreakPayloadBlocking(s.convId, "", msgText);
                    if (r.ok) {
                        markExtendedToday(s.convId, today);
                        sent++;
                    } else {
                        skipped++;
                        lastErr = r.detail;
                    }
                }
            }
        }

        List<ThreeDayPlan> plans = getThreeDayPlans();
        boolean plansDirty = false;
        for (ThreeDayPlan p : plans) {
            if (!p.active || p.daysDone >= 3) continue;
            if (today.equals(p.lastSentYmd)) continue;

            SendResult r = sendStreakPayloadBlocking(p.convId, p.peerUid, msgText);
            plansDirty = true;
            if (r.ok) {
                p.daysDone = Math.min(3, p.daysDone + 1);
                p.lastSentYmd = today;
                p.lastSentMs = System.currentTimeMillis();
                if (p.daysDone >= 3) {
                    p.active = false;
                    p.lastStatus = "3/3 дня доставлено — огонёк готов!";
                } else {
                    p.lastStatus = r.detail + " (" + p.daysDone + "/3)";
                }
                sent++;
            } else {
                p.lastStatus = r.detail;
                lastErr = r.detail;
                skipped++;
            }
        }
        if (plansDirty) saveThreeDayPlans(plans);

        StringBuilder details = new StringBuilder();
        if (sent > 0) {
            details.append("Доставлено: ").append(sent);
        } else {
            details.append("Нет огоньков к отправке");
        }
        if (skipped > 0) {
            details.append(" · Ошибок: ").append(skipped);
            if (!lastErr.isEmpty()) details.append(" (").append(lastErr).append(")");
        }

        if (cb != null) {
            int fSent = sent;
            int fSkip = skipped;
            String summary = details.toString();
            MAIN.post(() -> cb.onDone(fSent, fSkip, summary));
        }
    }

    public static void sendDmNowAsync(
            String convId, String peerUid, String peerSecUid, String msgText, SendCallback cb) {
        EXEC.execute(() -> {
            String fallbackText = (msgText == null || msgText.trim().isEmpty())
                    ? HerTokConfig.getStreakMsg() : msgText.trim();
            SendResult r = sendStreakPayloadBlocking(convId, peerUid, fallbackText);
            if (cb != null) {
                MAIN.post(() -> cb.onResult(r.ok, r.detail));
            }
        });
    }

    private static final class SendResult {
        final boolean ok;
        final String detail;
        SendResult(boolean ok, String detail) {
            this.ok = ok;
            this.detail = detail;
        }
    }

    private static SendResult sendStreakPayloadBlocking(String convId, String peerUid, String textFallback) {
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        String targetConvId = convId != null ? convId.trim() : "";
        if (targetConvId.isEmpty() && peerUid != null && !peerUid.isEmpty()) {
            targetConvId = resolveConvIdForUid(peerUid, myUid);
        }
        if (targetConvId.isEmpty()) {
            return new SendResult(false, "Не найден чат — открой диалог в ЛС один раз");
        }

        // Primary path: send user's selected TikTok sticker via IMStickerApi (X.18Y6)
        if (HerTokConfig.isStreakUseSticker()) {
            UserSticker st = getSelectedSticker();
            if (st == null || st.rawObject == null) {
                refreshStickersBlocking(false, 2800L);
                st = getSelectedSticker();
            }
            if (st != null && st.rawObject != null) {
                SendResult sr = sendNativeStickerBlocking(targetConvId, st);
                if (sr.ok) return sr;
            }
        }

        // Fallback / Text path: official TikTok 48.0.3 MessageSender (X.0NYQ.LIZ(X.0NYP.LIZ) -> X.0pMW)
        String body = (textFallback == null || textFallback.trim().isEmpty()) ? "+" : textFallback.trim();
        return sendNativeTextBlocking(targetConvId, peerUid, body);
    }

    private static SendResult sendNativeStickerBlocking(String convId, UserSticker sticker) {
        try {
            Object api = resolveStickerApi();
            if (api == null) return new SendResult(false, "IMStickerApi недоступен");
            Object msgSvc = invokeNoArg(api, "getImStickerMessageService");
            if (msgSvc == null) return new SendResult(false, "StickerMessageService недоступен");

            Context ctx = HerTokConfig.getAppContext();
            ClassLoader cl = msgSvc.getClass().getClassLoader();
            Class<?> cbCls = Class.forName("X.0E6W", false, cl);
            Class<?> enterCls = Class.forName("X.18Y8", false, cl);

            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean delivered = new AtomicBoolean(false);
            AtomicReference<String> errRef = new AtomicReference<>("");

            Object cbProxy = createSendCallbackProxy(cl, cbCls, latch, delivered, errRef);
            Object enterProxy = Proxy.newProxyInstance(cl, new Class<?>[]{enterCls}, (p, m, args) -> {
                if ("getValue".equals(m.getName())) return "chat";
                if ("toString".equals(m.getName())) return "chat";
                return null;
            });

            // CRITICAL: TikTok 48.0.3 LX/18Y6.LJIJ & LJIIJ dereference both Map params (new LinkedHashMap(map) / map.get(...))!
            // Passing null throws NullPointerException — always pass mutable non-null HashMaps!
            java.util.Map<String, String> extMap = new java.util.HashMap<>();
            extMap.put("enter_from", "chat");
            extMap.put("enter_method", "click_sticker");
            java.util.Map<String, String> localExtMap = new java.util.HashMap<>();

            Method targetMethod = null;
            Object[] invokeArgs = null;
            if ("item".equals(sticker.kind)) {
                // X.18Y6.LJIJ(Context, X.0E6W, ReferenceInfo, X.18Y8, StickerItem, X.0a2G, Attachment, Header, String convId, Map ext, Map localExt, ByteString, boolean)
                for (Method m : msgSvc.getClass().getMethods()) {
                    if (!"LJIJ".equals(m.getName())) continue;
                    Class<?>[] pts = m.getParameterTypes();
                    if (pts.length == 13 && pts[4].isInstance(sticker.rawObject)) {
                        targetMethod = m;
                        invokeArgs = new Object[]{
                            ctx, cbProxy, null, enterProxy, sticker.rawObject,
                            null, null, null, convId, extMap, localExtMap, null, Boolean.FALSE
                        };
                        break;
                    }
                }
            } else {
                // X.18Y6.LJIIJ(Context, X.0E6W, ReferenceInfo, X.18Y8, SetSticker, Attachment, Header, String convId, Map ext, Map localExt, ByteString, boolean)
                for (Method m : msgSvc.getClass().getMethods()) {
                    if (!"LJIIJ".equals(m.getName())) continue;
                    Class<?>[] pts = m.getParameterTypes();
                    if (pts.length == 12 && pts[4].isInstance(sticker.rawObject)) {
                        targetMethod = m;
                        invokeArgs = new Object[]{
                            ctx, cbProxy, null, enterProxy, sticker.rawObject,
                            null, null, convId, extMap, localExtMap, null, Boolean.FALSE
                        };
                        break;
                    }
                }
            }

            if (targetMethod == null) {
                return new SendResult(false, "Метод отправки стикера не найден");
            }
            targetMethod.invoke(msgSvc, invokeArgs);

            boolean finished = latch.await(8, TimeUnit.SECONDS);
            if (!finished) {
                return new SendResult(true, "Стикер отправлен");
            }
            if (delivered.get()) {
                return new SendResult(true, "Стикер доставлен");
            }
            String err = errRef.get();
            return new SendResult(false, err.isEmpty() ? "Не удалось доставить стикер" : err);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            return new SendResult(false, "Ошибка стикера: " + cause.getClass().getSimpleName());
        }
    }

    private static SendResult sendNativeTextBlocking(String convId, String peerUid, String text) {
        try {
            Class<?> nypCls = Class.forName("X.0NYP");
            Object nyqInstance = nypCls.getField("LIZ").get(null);
            if (nyqInstance == null) {
                return new SendResult(false, "X.0NYP.LIZ недоступен");
            }
            Class<?> nyqCls = nyqInstance.getClass();
            Method createSender = nyqCls.getMethod("LIZ", nyqCls);
            Object sender = createSender.invoke(null, nyqInstance);
            if (sender == null) {
                return new SendResult(false, "MessageSender недоступен");
            }

            Class<?> textContentCls = Class.forName("com.ss.android.ugc.aweme.im.message.content.TextContent");
            Object content = textContentCls.getMethod("obtain", String.class).invoke(null, text);
            if (content == null) {
                return new SendResult(false, "Не удалось собрать TextContent");
            }

            // Target conversation ID (or peerUid via LIZLLL)
            if (convId != null && !convId.isEmpty()) {
                sender.getClass().getMethod("LIZIZ", String.class).invoke(sender, convId);
            } else if (peerUid != null && !peerUid.isEmpty()) {
                sender.getClass().getMethod("LIZLLL", String.class).invoke(sender, peerUid);
            } else {
                return new SendResult(false, "Пустой получатель");
            }

            // Attach BaseContent (LX/0EtH) dynamically via matching LJFF(param) method
            boolean attached = false;
            for (Method m : sender.getClass().getMethods()) {
                if ("LJFF".equals(m.getName()) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0].isInstance(content)) {
                    m.invoke(sender, content);
                    attached = true;
                    break;
                }
            }
            if (!attached) {
                return new SendResult(false, "Метод LJFF не принял TextContent");
            }
            try {
                sender.getClass().getMethod("LJIIL", String.class).invoke(sender, "chat");
            } catch (Throwable ignored) {
            }
            try {
                java.util.Map<String, String> ext = new java.util.HashMap<>();
                ext.put("enter_from", "chat");
                ext.put("enter_method", "input_box");
                sender.getClass().getMethod("LJIIZILJ", Map.class).invoke(sender, ext);
            } catch (Throwable ignored) {
            }

            ClassLoader cl = sender.getClass().getClassLoader();
            Class<?> cbCls = Class.forName("X.0E6W", false, cl);
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean delivered = new AtomicBoolean(false);
            AtomicReference<String> errRef = new AtomicReference<>("");
            Object cbProxy = createSendCallbackProxy(cl, cbCls, latch, delivered, errRef);

            sender.getClass().getMethod("LJIILL", cbCls).invoke(sender, cbProxy);

            boolean finished = latch.await(8, TimeUnit.SECONDS);
            if (!finished) {
                return new SendResult(true, "Сообщение отправлено");
            }
            if (delivered.get()) {
                return new SendResult(true, "Доставлено");
            }
            String err = errRef.get();
            return new SendResult(false, err.isEmpty() ? "Не доставлено сервером" : err);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            return new SendResult(false, "Ошибка IM: " + cause.getClass().getSimpleName());
        }
    }

    private static Object createSendCallbackProxy(
            ClassLoader cl,
            Class<?> cbCls,
            CountDownLatch latch,
            AtomicBoolean delivered,
            AtomicReference<String> errRef) {
        return Proxy.newProxyInstance(cl, new Class<?>[]{cbCls}, (proxy, method, args) -> {
            String mn = method.getName();
            if ("LJ".equals(mn) || "LJFF".equals(mn)) {
                delivered.set(true);
                latch.countDown();
            } else if ("LIZJ".equals(mn)) {
                delivered.set(false);
                if (args != null && args.length >= 3 && args[2] != null) {
                    String msg = invokeStr(args[2], "getStatusMsg");
                    if (msg.isEmpty()) msg = String.valueOf(args[2]);
                    if (msg.length() > 60) msg = msg.substring(0, 60);
                    errRef.set(msg);
                }
                latch.countDown();
            }
            return null;
        });
    }

    // ---- Interactive `dlz10.xyz` ("АГАНЕК!!") Live Chat Preview ----

    public static final class StreakChatPreview {
        public final LinearLayout root;
        private final ImageView stickerImg;
        private final TextView stickerFallback;
        private final TextView stickerCaption;
        private final HerAvatarShapes.ShapedAvatarView peerAvatar;
        private final Context ctx;
        private final HerTokTheme theme;

        StreakChatPreview(Context ctx, HerTokTheme theme) {
            this.ctx = ctx;
            this.theme = theme;
            float d = ctx.getResources().getDisplayMetrics().density;

            root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackground(HerMaxShapes.rounded(theme.surfaceCard, 0, 0f, 24 * d));
            root.setPadding((int) (16 * d), (int) (14 * d), (int) (16 * d), (int) (16 * d));

            // Header: dlz10.xyz avatar + name + online dot + streak badge
            LinearLayout hdr = new LinearLayout(ctx);
            hdr.setOrientation(LinearLayout.HORIZONTAL);
            hdr.setGravity(Gravity.CENTER_VERTICAL);
            hdr.setPadding(0, 0, 0, (int) (12 * d));

            peerAvatar = new HerAvatarShapes.ShapedAvatarView(ctx);
            peerAvatar.setShape(HerTokConfig.getAvatarShape());
            peerAvatar.setFillColor(theme.primaryContainer);
            peerAvatar.setLetterColor(theme.onPrimaryContainer);
            peerAvatar.setInitials("D");
            hdr.addView(peerAvatar, new LinearLayout.LayoutParams((int) (36 * d), (int) (36 * d)));

            LinearLayout nameCol = new LinearLayout(ctx);
            nameCol.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ncLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ncLp.leftMargin = (int) (10 * d);
            TextView peerName = new TextView(ctx);
            peerName.setText("dlz10.xyz");
            peerName.setTextColor(theme.textPrimary);
            peerName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            peerName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            nameCol.addView(peerName);

            LinearLayout onlineRow = new LinearLayout(ctx);
            onlineRow.setOrientation(LinearLayout.HORIZONTAL);
            onlineRow.setGravity(Gravity.CENTER_VERTICAL);
            View statusDot = new View(ctx);
            statusDot.setBackground(HerMaxShapes.pill(theme.success, 0, 0f));
            LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams((int) (6.5f * d), (int) (6.5f * d));
            dotLp.rightMargin = (int) (6 * d);
            onlineRow.addView(statusDot, dotLp);

            TextView online = new TextView(ctx);
            online.setText("В сети · Авто-огонёк");
            online.setTextColor(theme.success);
            online.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            onlineRow.addView(online);
            nameCol.addView(onlineRow);
            hdr.addView(nameCol, ncLp);

            LinearLayout flamePill = new LinearLayout(ctx);
            flamePill.setOrientation(LinearLayout.HORIZONTAL);
            flamePill.setGravity(Gravity.CENTER_VERTICAL);
            flamePill.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
            flamePill.setPadding((int) (9 * d), (int) (4 * d), (int) (10 * d), (int) (4 * d));
            ImageView flameIcon = new ImageView(ctx);
            flameIcon.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_FIRE, theme.onPrimaryContainer));
            LinearLayout.LayoutParams fiLp = new LinearLayout.LayoutParams((int) (14 * d), (int) (14 * d));
            fiLp.rightMargin = (int) (4 * d);
            flamePill.addView(flameIcon, fiLp);
            TextView flameCount = new TextView(ctx);
            flameCount.setText("14 дн.");
            flameCount.setTextColor(theme.onPrimaryContainer);
            flameCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            flameCount.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            flamePill.addView(flameCount);
            hdr.addView(flamePill);
            root.addView(hdr);

            // Subtle divider
            View div = new View(ctx);
            div.setBackgroundColor(theme.hairline);
            LinearLayout.LayoutParams dvLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) (0.7f * d)));
            dvLp.bottomMargin = (int) (12 * d);
            root.addView(div, dvLp);

            // Incoming bubble from dlz10.xyz: "АГАНЕК!!"
            LinearLayout inRow = new LinearLayout(ctx);
            inRow.setOrientation(LinearLayout.HORIZONTAL);
            inRow.setGravity(Gravity.START | Gravity.BOTTOM);
            LinearLayout inBubble = new LinearLayout(ctx);
            inBubble.setOrientation(LinearLayout.VERTICAL);
            inBubble.setBackground(HerMaxShapes.corners(theme.surfaceElevated, 0, 0f,
                    18 * d, 18 * d, 18 * d, 5 * d));
            inBubble.setPadding((int) (14 * d), (int) (9 * d), (int) (14 * d), (int) (9 * d));

            TextView inSender = new TextView(ctx);
            inSender.setText("dlz10.xyz");
            inSender.setTextColor(theme.accent);
            inSender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            inSender.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            inBubble.addView(inSender);

            TextView inText = new TextView(ctx);
            inText.setText("АГАНЕК!!");
            inText.setTextColor(theme.textPrimary);
            inText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            inText.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            inBubble.addView(inText);
            inRow.addView(inBubble);
            root.addView(inRow);

            // Outgoing reply from the user: selected sticker!
            LinearLayout outRow = new LinearLayout(ctx);
            outRow.setOrientation(LinearLayout.VERTICAL);
            outRow.setGravity(Gravity.END);
            LinearLayout.LayoutParams outLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            outLp.topMargin = (int) (10 * d);

            FrameLayout stickerFrame = new FrameLayout(ctx);
            stickerFrame.setBackground(HerMaxShapes.corners(theme.primaryContainer, 0, 0f,
                    20 * d, 20 * d, 6 * d, 20 * d));
            stickerFrame.setPadding((int) (10 * d), (int) (10 * d), (int) (10 * d), (int) (10 * d));

            stickerImg = new ImageView(ctx);
            stickerImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
            FrameLayout.LayoutParams imgLp = new FrameLayout.LayoutParams((int) (88 * d), (int) (88 * d));
            imgLp.gravity = Gravity.CENTER;
            stickerFrame.addView(stickerImg, imgLp);

            stickerFallback = new TextView(ctx);
            stickerFallback.setGravity(Gravity.CENTER);
            stickerFallback.setTextColor(theme.onPrimaryContainer);
            stickerFallback.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            stickerFallback.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            stickerFallback.setPadding((int) (8 * d), (int) (6 * d), (int) (8 * d), (int) (6 * d));
            FrameLayout.LayoutParams fbLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            fbLp.gravity = Gravity.CENTER;
            stickerFrame.addView(stickerFallback, fbLp);
            outRow.addView(stickerFrame);

            stickerCaption = new TextView(ctx);
            stickerCaption.setTextColor(theme.textSecondary);
            stickerCaption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            stickerCaption.setPadding(0, (int) (4 * d), (int) (2 * d), 0);
            outRow.addView(stickerCaption);

            root.addView(outRow, outLp);
            update(getSelectedSticker(), false);
        }

        public void update(UserSticker sticker, boolean animate) {
            peerAvatar.setShape(HerTokConfig.getAvatarShape());
            boolean useSticker = HerTokConfig.isStreakUseSticker();
            if (useSticker && sticker != null) {
                if (!sticker.thumbUrl.isEmpty()) {
                    stickerImg.setVisibility(View.VISIBLE);
                    stickerFallback.setVisibility(View.GONE);
                    loadBitmapInto(sticker.thumbUrl, stickerImg, stickerFallback, sticker.title);
                } else {
                    stickerImg.setVisibility(View.GONE);
                    stickerFallback.setVisibility(View.VISIBLE);
                    stickerFallback.setText(sticker.title.isEmpty() ? "Стикер" : sticker.title);
                }
                stickerCaption.setText("Вы · " + (sticker.title.isEmpty() ? "Ваш стикер" : sticker.title) + " · Доставлено");
            } else if (useSticker) {
                stickerImg.setVisibility(View.GONE);
                stickerFallback.setVisibility(View.VISIBLE);
                stickerFallback.setText("Выбери свой стикер ниже");
                stickerCaption.setText("Открой любой чат в TikTok, чтобы загрузить свои стикеры");
            } else {
                stickerImg.setVisibility(View.GONE);
                stickerFallback.setVisibility(View.VISIBLE);
                stickerFallback.setText(HerTokConfig.getStreakMsg());
                stickerCaption.setText("Вы · текстовый режим · Доставлено");
            }
            if (animate) {
                View target = stickerImg.getVisibility() == View.VISIBLE ? stickerImg : stickerFallback;
                target.setScaleX(0.65f);
                target.setScaleY(0.65f);
                target.setAlpha(0.2f);
                target.animate()
                        .scaleX(1f).scaleY(1f).alpha(1f)
                        .setDuration(260L)
                        .setInterpolator(new OvershootInterpolator(1.6f))
                        .start();
            }
        }
    }

    public static StreakChatPreview createChatPreview(Context ctx, HerTokTheme theme) {
        return new StreakChatPreview(ctx, theme);
    }

    public static void loadBitmapInto(String url, ImageView iv, TextView fallbackView, String fallbackText) {
        if (url == null || url.isEmpty() || iv == null) return;
        Bitmap cached = STICKER_BMP_CACHE.get(url);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            if (fallbackView != null) fallbackView.setVisibility(View.GONE);
            return;
        }
        iv.setTag(url);
        IMG_EXEC.execute(() -> {
            Bitmap bmp = fetchBitmap(url);
            if (bmp != null) {
                STICKER_BMP_CACHE.put(url, bmp);
                MAIN.post(() -> {
                    if (url.equals(iv.getTag())) {
                        iv.setImageBitmap(bmp);
                        iv.setVisibility(View.VISIBLE);
                        if (fallbackView != null) fallbackView.setVisibility(View.GONE);
                    }
                });
            } else if (fallbackView != null) {
                MAIN.post(() -> {
                    if (url.equals(iv.getTag())) {
                        iv.setVisibility(View.GONE);
                        fallbackView.setText(fallbackText != null && !fallbackText.isEmpty() ? fallbackText : "Стикер");
                        fallbackView.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    private static Bitmap fetchBitmap(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conn.getResponseCode() == 200) {
                try (InputStream is = conn.getInputStream()) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
                    return BitmapFactory.decodeStream(is, null, opts);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    // ---- Helpers & Persistence ----

    private static String buildSingleConvId(long uidA, long uidB) {
        if (uidA <= 0L || uidB <= 0L || uidA == uidB) return "";
        long lo = Math.min(uidA, uidB);
        long hi = Math.max(uidA, uidB);
        return "0:1:" + lo + ":" + hi;
    }

    private static String extractPeerUidFromConvId(String convId, long myUid) {
        if (convId == null || !convId.startsWith("0:1:")) return "";
        String[] parts = convId.split(":");
        if (parts.length < 4) return "";
        long a = parseLong(parts[2], 0L);
        long b = parseLong(parts[3], 0L);
        if (a <= 0L && b <= 0L) return "";
        if (myUid > 0L) {
            if (a == myUid && b > 0L) return String.valueOf(b);
            if (b == myUid && a > 0L) return String.valueOf(a);
        }
        return String.valueOf(b > 0L ? b : a);
    }

    private static String formatConvLabel(String convId, String peerUid) {
        if (peerUid != null && !peerUid.isEmpty()) {
            return "Чат #" + (peerUid.length() > 6 ? peerUid.substring(peerUid.length() - 6) : peerUid);
        }
        if (convId == null || convId.isEmpty()) return "Чат";
        return convId.length() > 16 ? convId.substring(convId.length() - 12) : convId;
    }

    private static boolean isExtendedToday(String convId, String ymd) {
        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return false;
        SharedPreferences p = ctx.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE);
        return ymd.equals(p.getString(KEY_LAST_EXTENDED_PREFIX + convId, ""));
    }

    private static void markExtendedToday(String convId, String ymd) {
        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        ctx.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_LAST_EXTENDED_PREFIX + convId, ymd).apply();
    }

    private static String todayYmd() {
        return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
    }

    private static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerTokStreaks.class) {
            if (sLoaded) return;
            sLoaded = true;
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            try {
                SharedPreferences p = ctx.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE);
                String raw = p.getString(KEY_ENTRIES, "[]");
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String cid = o.optString("c", "");
                    if (cid.isEmpty()) continue;
                    CACHE.put(cid, new StreakSnapshot(
                            cid,
                            o.optInt("n", 0),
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

    private static synchronized void save() {
        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        try {
            JSONArray arr = new JSONArray();
            for (StreakSnapshot s : CACHE.values()) {
                JSONObject o = new JSONObject();
                o.put("c", s.convId);
                o.put("n", s.count);
                o.put("l", s.level);
                o.put("e", s.endAtSec);
                o.put("a", s.activeBeforeSec);
                o.put("r", s.restoreRemaining);
                o.put("t", s.observedAtMs);
                arr.put(o);
            }
            ctx.getSharedPreferences(STREAK_PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_ENTRIES, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    private static Object invokeNoArg(Object obj, String name) {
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
        Object v = invokeNoArg(obj, name);
        return v instanceof String ? ((String) v).trim() : "";
    }

    private static boolean invokeBool(Object obj, String name, boolean def) {
        Object v = invokeNoArg(obj, name);
        return v instanceof Boolean ? (Boolean) v : def;
    }

    private static long invokeLong(Object obj, String name, long def) {
        Object v = invokeNoArg(obj, name);
        return v instanceof Number ? ((Number) v).longValue() : def;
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

    private static int readIntField(Object obj, String name, int def) {
        Object v = readFieldObj(obj, name);
        return v instanceof Number ? ((Number) v).intValue() : def;
    }

    private static int readIntObjField(Object obj, String name, int def) {
        Object v = readFieldObj(obj, name);
        return v instanceof Number ? ((Number) v).intValue() : def;
    }

    private static long readLongField(Object obj, String name, long def) {
        Object v = readFieldObj(obj, name);
        return v instanceof Number ? ((Number) v).longValue() : def;
    }

    private static long parseLong(String s, long def) {
        if (s == null || s.isEmpty()) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
