/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * DM Streaks manager: observes `StreakData` updates, lists all DM conversations
 * (with and without existing streaks), sends automatic extension messages via TikTok's
 * IM SDK, and schedules daily "Авто 3 дня" starter messages for chosen friends.
 */
public final class HerTokStreaks {
    private static final String STREAK_PREFS = "hertok_streaks_cache";
    private static final String KEY_ENTRIES = "entries_json";
    private static final String KEY_LAST_EXTENDED_PREFIX = "last_ext_ymd_";

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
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

    public interface SendCallback {
        void onResult(boolean ok, String message);
    }

    public interface BatchCallback {
        void onDone(int sentCount, int skippedCount, String summary);
    }

    private static final Map<String, StreakSnapshot> CACHE = new ConcurrentHashMap<>();

    private HerTokStreaks() {}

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
                                "HerTok: истекает " + cnt + " огоньков — открой Студию или автопродление",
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

    // ---- Conversation Discovery (existing DMs + Friends without streak + Observed contacts) ----

    public static List<FriendCandidate> loadFriendCandidates() {
        ensureLoaded();
        Map<String, FriendCandidate> map = new LinkedHashMap<>();
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        if (myUid <= 0L) {
            HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
            myUid = parseLong(me != null ? me.uid : "", 0L);
        }

        // 1. Live TikTok IM conversations (X.06Wq.LJJII())
        try {
            Object proxy = resolveImProxy();
            Object convModel = resolveConvListModel(proxy);
            if (convModel != null) {
                Method getList = convModel.getClass().getMethod("LJJII");
                Object listObj = getList.invoke(convModel);
                if (listObj instanceof List<?>) {
                    for (Object conv : (List<?>) listObj) {
                        if (conv == null) continue;
                        if (!invokeBool(conv, "isSingleChat", false)) continue;
                        String cid = invokeStr(conv, "getConversationId");
                        if (cid.isEmpty()) continue;

                        String peerUid = "";
                        String peerSecUid = "";
                        String alias = "";
                        try {
                            Object membersObj = conv.getClass().getMethod("getSingleChatMembers").invoke(conv);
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

                        String coreName = "";
                        try {
                            Object core = conv.getClass().getMethod("getCoreInfo").invoke(conv);
                            if (core != null) coreName = invokeStr(core, "getName");
                        } catch (Throwable ignored) {
                        }

                        String handle = !peerUid.isEmpty() ? nullToEmpty(HerTokBadges.lookupHandleByUid(peerUid)) : "";
                        String display = !alias.isEmpty() ? alias : (!coreName.isEmpty() ? coreName : (handle.isEmpty() ? ("ID " + peerUid) : "@" + handle));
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

        // 2. Tracked StreakCache fallback if IM hasn't populated yet
        for (StreakSnapshot s : CACHE.values()) {
            String peerUid = extractPeerUidFromConvId(s.convId, myUid);
            String key = !peerUid.isEmpty() ? ("uid:" + peerUid) : ("cid:" + s.convId);
            if (!map.containsKey(key)) {
                String handle = !peerUid.isEmpty() ? nullToEmpty(HerTokBadges.lookupHandleByUid(peerUid)) : "";
                String display = handle.isEmpty() ? formatConvLabel(s.convId, peerUid) : "@" + handle;
                map.put(key, new FriendCandidate(key, s.convId, peerUid, "", display, handle, s.count, s.hoursLeft()));
            }
        }

        // 3. Observed accounts from feeds / comments / profiles (allows picking friends even before chatting!)
        Map<String, String> known = HerTokBadges.snapshotKnownContacts();
        for (Map.Entry<String, String> e : known.entrySet()) {
            String handle = e.getKey();
            String uid = e.getValue();
            if (uid == null || uid.isEmpty()) continue;
            if (myUid > 0L && String.valueOf(myUid).equals(uid)) continue;
            String key = "uid:" + uid;
            if (!map.containsKey(key)) {
                String cid = buildSingleConvId(myUid, parseLong(uid, 0L));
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

    public static String formatConvDisplay(String convId) {
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        String peerUid = extractPeerUidFromConvId(convId, myUid);
        if (!peerUid.isEmpty()) {
            String handle = HerTokBadges.lookupHandleByUid(peerUid);
            if (handle != null && !handle.isEmpty()) {
                return "@" + handle;
            }
        }
        return formatConvLabel(convId, peerUid);
    }

    // ---- "Авто 3 дня" Streak Starter Planner ----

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
                    "Ожидает автоотправку (день 0/3)"));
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
        long pUid = parseLong(uid, 0L);
        String cid = (myUid > 0L && pUid > 0L) ? buildSingleConvId(myUid, pUid) : "";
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
            if (p.active && p.daysDone < 3 && !today.equals(p.lastSentYmd)) {
                return true;
            }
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

    // ---- Native TikTok IM DM Sender ----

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
        StringBuilder details = new StringBuilder();

        // 1. Auto-extend due active streaks
        if (HerTokConfig.isStreakAutoExtend() || cb != null) {
            for (StreakSnapshot s : CACHE.values()) {
                long left = s.hoursLeft();
                boolean due = (left < 0L || left <= 6L);
                if (s.count > 0 && due && !isExtendedToday(s.convId, today)) {
                    boolean ok = sendDmBlocking(s.convId, "", "", msgText);
                    if (ok) {
                        markExtendedToday(s.convId, today);
                        sent++;
                    } else {
                        skipped++;
                    }
                }
            }
        }

        // 2. Process active "Авто 3 дня" targets
        List<ThreeDayPlan> plans = getThreeDayPlans();
        boolean plansDirty = false;
        for (ThreeDayPlan p : plans) {
            if (!p.active || p.daysDone >= 3) continue;
            if (today.equals(p.lastSentYmd)) continue;

            boolean ok = sendDmBlocking(p.convId, p.peerUid, p.peerSecUid, msgText);
            plansDirty = true;
            if (ok) {
                p.daysDone = Math.min(3, p.daysDone + 1);
                p.lastSentYmd = today;
                p.lastSentMs = System.currentTimeMillis();
                if (p.daysDone >= 3) {
                    p.active = false;
                    p.lastStatus = "3/3 дня отправлено — огонёк готов!";
                } else {
                    p.lastStatus = "Отправлено (" + p.daysDone + "/3)";
                }
                sent++;
            } else {
                p.lastStatus = "Нет открытого чата с этим пользователем";
                skipped++;
            }
        }
        if (plansDirty) saveThreeDayPlans(plans);

        if (sent > 0) {
            details.append("Отправлено: ").append(sent);
        } else {
            details.append("Сейчас нет огоньков к отправке");
        }
        if (skipped > 0) details.append(" · Не удалось: ").append(skipped);

        if (cb != null) {
            int fSent = sent;
            int fSkip = skipped;
            String summary = details.toString();
            MAIN.post(() -> cb.onDone(fSent, fSkip, summary));
        }
    }

    public static void sendDmNowAsync(String convId, String peerUid, String peerSecUid, String msgText, SendCallback cb) {
        EXEC.execute(() -> {
            String errOrOk = sendDmBlockingVerbose(convId, peerUid, peerSecUid, msgText);
            boolean ok = "OK".equals(errOrOk);
            if (ok && convId != null && !convId.isEmpty()) {
                markExtendedToday(convId, todayYmd());
            }
            if (cb != null) {
                MAIN.post(() -> cb.onResult(ok, ok ? "Сообщение отправлено" : errOrOk));
            }
        });
    }

    private static boolean sendDmBlocking(String convId, String peerUid, String peerSecUid, String msgText) {
        return "OK".equals(sendDmBlockingVerbose(convId, peerUid, peerSecUid, msgText));
    }

    private static String sendDmBlockingVerbose(String convId, String peerUid, String peerSecUid, String msgText) {
        try {
            Object proxy = resolveImProxy();
            Object convModel = resolveConvListModel(proxy);
            Object msgOp = resolveMessageOperator(proxy);
            if (convModel == null || msgOp == null) {
                return "IM-сервис TikTok ещё не инициализирован";
            }

            long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
            String mySecUid = HerTokConfig.getCurSecUid();
            if (myUid <= 0L) {
                HerTokBadges.AccountSnapshot me = HerTokBadges.resolveCurrentAccount();
                if (me != null) {
                    myUid = parseLong(me.uid, 0L);
                }
            }
            if (myUid <= 0L) {
                return "Открой профиль хотя бы раз, чтобы определить твой UID";
            }

            long pUid = parseLong(peerUid, 0L);
            if (pUid <= 0L && convId != null && !convId.isEmpty()) {
                pUid = parseLong(extractPeerUidFromConvId(convId, myUid), 0L);
            }
            if ((convId == null || convId.isEmpty()) && pUid > 0L) {
                convId = buildSingleConvId(myUid, pUid);
            }

            Object conv = resolveOrFetchConversation(convModel, convId, pUid);
            if (conv == null) {
                return "Открой диалог с другом в TikTok один раз, чтобы создать чат";
            }

            // Build text Message via X.0Rop
            Class<?> builderCls = Class.forName("X.0Rop");
            Constructor<?> ctor = builderCls.getConstructor(long.class, String.class);
            Object builder = ctor.newInstance(myUid, mySecUid != null ? mySecUid : "");
            builderCls.getMethod("conversation", Class.forName("X.0RoM")).invoke(builder, conv);
            builderCls.getMethod("msgType", int.class).invoke(builder, 7);
            JSONObject payload = new JSONObject();
            payload.put("text", (msgText == null || msgText.trim().isEmpty()) ? "+" : msgText);
            builderCls.getMethod("content", String.class).invoke(builder, payload.toString());
            Object message = builderCls.getMethod("build").invoke(builder);

            // Callback X.06WB
            Class<?> cbCls = Class.forName("X.06WB");
            final boolean[] done = {false};
            final boolean[] ok = {false};
            final String[] errMsg = {"Таймаут отправки"};
            Object lock = new Object();
            Object cbProxy = Proxy.newProxyInstance(
                    cbCls.getClassLoader(),
                    new Class<?>[]{cbCls},
                    (p, m, args) -> {
                        String n = m.getName();
                        if ("onSuccess".equals(n)) {
                            ok[0] = true;
                        } else if ("LIZIZ".equals(n)) {
                            ok[0] = false;
                            errMsg[0] = args != null && args.length > 0 && args[0] != null
                                    ? String.valueOf(args[0]) : "Ошибка IM";
                        }
                        synchronized (lock) {
                            done[0] = true;
                            lock.notifyAll();
                        }
                        return null;
                    });

            Method sendMethod = msgOp.getClass().getMethod("LJIIL", Class.forName("X.0RoP"), cbCls);
            sendMethod.invoke(msgOp, message, cbProxy);

            synchronized (lock) {
                if (!done[0]) lock.wait(8000L);
            }
            return ok[0] ? "OK" : errMsg[0];
        } catch (Throwable t) {
            return "Ошибка отправки: " + t.getClass().getSimpleName();
        }
    }

    private static Object resolveOrFetchConversation(Object convModel, String convId, long peerUid) {
        try {
            if (convId != null && !convId.isEmpty()) {
                Object c = convModel.getClass().getMethod("LIZ", String.class).invoke(convModel, convId);
                if (c != null) return c;
            }
            if (peerUid > 0L) {
                Object c = convModel.getClass().getMethod("LJIILL", long.class).invoke(convModel, peerUid);
                if (c != null) return c;

                // Async fetch/create conversation by UID via X.06Wq.LJJIIZ(long, X.06WB)
                Class<?> cbCls = Class.forName("X.06WB");
                final Object[] fetched = {null};
                final boolean[] done = {false};
                Object lock = new Object();
                Object cbProxy = Proxy.newProxyInstance(
                        cbCls.getClassLoader(),
                        new Class<?>[]{cbCls},
                        (p, m, args) -> {
                            if ("onSuccess".equals(m.getName()) && args != null && args.length > 0) {
                                fetched[0] = args[0];
                            }
                            synchronized (lock) {
                                done[0] = true;
                                lock.notifyAll();
                            }
                            return null;
                        });
                convModel.getClass().getMethod("LJJIIZ", long.class, cbCls).invoke(convModel, peerUid, cbProxy);
                synchronized (lock) {
                    if (!done[0]) lock.wait(6000L);
                }
                if (fetched[0] != null) return fetched[0];
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object resolveImProxy() {
        try {
            Class<?> svcCls = Class.forName("X.06WV");
            Object svc = svcCls.getMethod("LIZ").invoke(null);
            if (svc != null) {
                Class<?> enumCls = Class.forName("X.0Rub");
                Object tok = enumCls.getField("TIKTOK_SOCIAL_IM").get(null);
                Object rvx = svc.getClass().getMethod("LIZJ", enumCls).invoke(svc, tok);
                if (rvx != null) return rvx;
            }
        } catch (Throwable ignored) {
        }
        try {
            return Class.forName("X.0RzB").getMethod("LJ").invoke(null);
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object resolveConvListModel(Object proxy) {
        if (proxy == null) return null;
        try {
            return proxy.getClass().getMethod("LIZ").invoke(proxy);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object resolveMessageOperator(Object proxy) {
        if (proxy == null) return null;
        try {
            return proxy.getClass().getMethod("LJIIL").invoke(proxy);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---- Helpers & Persistence ----

    private static String extractPeerUidFromConvId(String convId, long myUid) {
        if (convId == null || !convId.startsWith("0:1:")) return "";
        String[] parts = convId.split(":");
        if (parts.length < 4) return "";
        String u1 = parts[2];
        String u2 = parts[3];
        if (myUid > 0L) {
            String mine = String.valueOf(myUid);
            if (mine.equals(u1)) return u2;
            if (mine.equals(u2)) return u1;
        }
        return u1;
    }

    private static String buildSingleConvId(long a, long b) {
        if (a <= 0L || b <= 0L) return "";
        return "0:1:" + Math.min(a, b) + ":" + Math.max(a, b);
    }

    private static String formatConvLabel(String convId, String peerUid) {
        if (peerUid != null && !peerUid.isEmpty()) return "Чат ID " + peerUid;
        if (convId != null && convId.length() > 14) return "Чат " + convId.substring(convId.length() - 8);
        return convId == null || convId.isEmpty() ? "Диалог" : convId;
    }

    private static boolean isExtendedToday(String convId, String ymd) {
        try {
            SharedPreferences p = prefs();
            return p != null && ymd.equals(p.getString(KEY_LAST_EXTENDED_PREFIX + convId, ""));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void markExtendedToday(String convId, String ymd) {
        try {
            SharedPreferences p = prefs();
            if (p != null) p.edit().putString(KEY_LAST_EXTENDED_PREFIX + convId, ymd).apply();
        } catch (Throwable ignored) {
        }
    }

    private static String todayYmd() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }

    private static boolean isDigits(String s) {
        if (s == null || s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static long parseLong(String s, long def) {
        if (s == null || s.isEmpty()) return def;
        try {
            return Long.parseLong(s.trim());
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    private static String invokeStr(Object obj, String name) {
        try {
            Object v = obj.getClass().getMethod(name).invoke(obj);
            return v == null ? "" : String.valueOf(v);
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static long invokeLong(Object obj, String name, long def) {
        try {
            Object v = obj.getClass().getMethod(name).invoke(obj);
            return v instanceof Number ? ((Number) v).longValue() : def;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static boolean invokeBool(Object obj, String name, boolean def) {
        try {
            Object v = obj.getClass().getMethod(name).invoke(obj);
            return v instanceof Boolean ? (Boolean) v : def;
        } catch (Throwable ignored) {
            return def;
        }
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

    private static void save() {
        try {
            SharedPreferences p = prefs();
            if (p == null) return;
            JSONArray arr = new JSONArray();
            Map<String, StreakSnapshot> snapCopy = new LinkedHashMap<>(CACHE);
            int count = 0;
            for (StreakSnapshot s : snapCopy.values()) {
                if (count++ >= 80) break;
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
