/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Typeface;
import android.os.Build;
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
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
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
    private static final ExecutorService IMG_EXEC = Executors.newFixedThreadPool(6);
    private static final ExecutorService PREVIEW_EXEC = Executors.newSingleThreadExecutor();
    private static final LruCache<String, Bitmap> STICKER_BMP_CACHE = new LruCache<>(64);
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
        public boolean continuous; // true = send every scheduled day; false = 3-day starter
        public String lastStatus;

        public ThreeDayPlan(String key, String convId, String peerUid, String peerSecUid,
                String displayName, int daysDone, String lastSentYmd, long lastSentMs,
                boolean active, boolean continuous, String lastStatus) {
            this.key = key;
            this.convId = convId;
            this.peerUid = peerUid;
            this.peerSecUid = peerSecUid;
            this.displayName = displayName;
            this.daysDone = daysDone;
            this.lastSentYmd = lastSentYmd;
            this.lastSentMs = lastSentMs;
            this.active = active;
            this.continuous = continuous;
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
        public final List<String> thumbUrls;
        public final String sourceTag;
        public final Object rawObject;

        public UserSticker(String key, String kind, long id, long setId,
                String title, String thumbUrl, String sourceTag, Object rawObject) {
            this(key, kind, id, setId, title,
                    thumbUrl == null || thumbUrl.isEmpty()
                            ? Collections.emptyList()
                            : Collections.singletonList(thumbUrl),
                    sourceTag, rawObject);
        }

        public UserSticker(String key, String kind, long id, long setId,
                String title, List<String> urls, String sourceTag, Object rawObject) {
            this.key = key;
            this.kind = kind;
            this.id = id;
            this.setId = setId;
            this.title = title == null ? "" : title;
            List<String> clean = new ArrayList<>();
            if (urls != null) {
                for (String u : urls) {
                    if (u != null && u.startsWith("http") && !clean.contains(u)) {
                        clean.add(u);
                        if (clean.size() >= 4) break;
                    }
                }
            }
            this.thumbUrls = Collections.unmodifiableList(clean);
            this.thumbUrl = clean.isEmpty() ? "" : clean.get(0);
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
                if (!thumbUrls.isEmpty()) {
                    JSONArray arr = new JSONArray();
                    for (String u : thumbUrls) arr.put(u);
                    o.put("us", arr);
                }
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
                List<String> urls = new ArrayList<>();
                JSONArray arr = o.optJSONArray("us");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        String u = arr.optString(i, "");
                        if (u.startsWith("http")) urls.add(u);
                    }
                }
                String primary = o.optString("u", "");
                if (primary.startsWith("http") && !urls.contains(primary)) {
                    urls.add(0, primary);
                }
                return new UserSticker(
                        k,
                        o.optString("kind", "item"),
                        o.optLong("id", 0L),
                        o.optLong("sid", 0L),
                        o.optString("t", ""),
                        urls,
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
    private static volatile String sLastStickerUid = "";
    private static volatile String sLastStickerDiag = "";

    public static String getLastStickerDiag() {
        return sLastStickerDiag;
    }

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

    private static final int ALARM_REQ_CODE = 24019;
    private static final String[] DAY_SHORT_RU = {"\u041f\u043d", "\u0412\u0442", "\u0421\u0440", "\u0427\u0442", "\u041f\u0442", "\u0421\u0431", "\u0412\u0441"};
    private static final String[] DAY_SHORT_EN = {"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"};

    private static String dayShort(int idx) {
        int i = Math.max(0, Math.min(6, idx));
        return HerLang.isEn() ? DAY_SHORT_EN[i] : DAY_SHORT_RU[i];
    }

    public static String localizeStickerTag(String tag) {
        if (tag == null) return "";
        String t = tag.trim();
        if ("FAV".equalsIgnoreCase(t) || "\u0418\u0437\u0431\u0440\u0430\u043d\u043d\u043e\u0435".equalsIgnoreCase(t)) {
            return HerLang.tr("\u0418\u0437\u0431\u0440\u0430\u043d\u043d\u043e\u0435", "Favorites");
        }
        if ("SET".equalsIgnoreCase(t) || "\u041d\u0430\u0431\u043e\u0440".equalsIgnoreCase(t)) {
            return HerLang.tr("\u041d\u0430\u0431\u043e\u0440", "Pack");
        }
        if ("REC".equalsIgnoreCase(t) || "\u041d\u0435\u0434\u0430\u0432\u043d\u0438\u0435".equalsIgnoreCase(t)) {
            return HerLang.tr("\u041d\u0435\u0434\u0430\u0432\u043d\u0438\u0435", "Recent");
        }
        return t;
    }

    public static void syncScheduleAlarm(Context ctx) {
        if (ctx == null) ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        HerTokConfig.ensureInit();
        String mode = HerTokConfig.getStreakSchedMode();
        if (!HerTokConfig.isStreakSchedEnabled() || "expiring".equals(mode)) {
            cancelScheduledAlarm(ctx);
            return;
        }
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = buildAlarmPendingIntent(ctx);
            if (pi == null) return;
            long triggerAt = computeNextTriggerMillis(true);
            if (triggerAt <= 0L) return;

            am.cancel(pi);
            if (Build.VERSION.SDK_INT >= 31) {
                boolean canExact = false;
                try {
                    canExact = am.canScheduleExactAlarms();
                } catch (Throwable ignored) {
                }
                if (canExact) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
                }
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerAt, pi);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void cancelScheduledAlarm(Context ctx) {
        if (ctx == null) ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            PendingIntent pi = buildAlarmPendingIntent(ctx);
            if (am != null && pi != null) {
                am.cancel(pi);
            }
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent buildAlarmPendingIntent(Context ctx) {
        try {
            Intent i = new Intent(ctx.getApplicationContext(), HerStreakAlarmReceiver.class);
            i.setAction(HerStreakAlarmReceiver.ACTION_RUN_STREAKS);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) {
                flags |= PendingIntent.FLAG_IMMUTABLE;
            }
            return PendingIntent.getBroadcast(ctx.getApplicationContext(), ALARM_REQ_CODE, i, flags);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static long computeNextTriggerMillis(boolean includeJitter) {
        HerTokConfig.ensureInit();
        int hour = HerTokConfig.getStreakSchedHour();
        int minute = HerTokConfig.getStreakSchedMinute();
        int daysMask = HerTokConfig.getStreakSchedDays();
        if (daysMask == 0) daysMask = 127;

        long now = System.currentTimeMillis();
        String today = todayYmd();
        boolean alreadyRanToday = today.equals(HerTokConfig.getStreakLastRunYmd());

        for (int offset = 0; offset <= 7; offset++) {
            Calendar cal = Calendar.getInstance();
            cal.setTimeInMillis(now);
            cal.add(Calendar.DAY_OF_YEAR, offset);
            cal.set(Calendar.HOUR_OF_DAY, hour);
            cal.set(Calendar.MINUTE, minute);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);

            int monIdx = (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            if ((daysMask & (1 << monIdx)) == 0) continue;
            if (offset == 0 && (alreadyRanToday || cal.getTimeInMillis() <= now + 30_000L)) {
                continue;
            }

            long target = cal.getTimeInMillis();
            if (includeJitter && HerTokConfig.isStreakSchedJitter()) {
                int extraSec = 35 + new Random().nextInt(175); // +35s .. +210s natural variation
                target += extraSec * 1000L;
            }
            return target;
        }
        return now + 24 * 60 * 60_000L;
    }

    public static boolean isTodayScheduledCatchUpDue() {
        HerTokConfig.ensureInit();
        if (!HerTokConfig.isStreakSchedEnabled()) return false;
        String mode = HerTokConfig.getStreakSchedMode();
        if ("expiring".equals(mode)) return false;
        String today = todayYmd();
        if (today.equals(HerTokConfig.getStreakLastRunYmd())) return false;

        Calendar now = Calendar.getInstance();
        int monIdx = (now.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        if (!HerTokConfig.isStreakSchedDayEnabled(monIdx)) return false;

        Calendar sched = Calendar.getInstance();
        sched.set(Calendar.HOUR_OF_DAY, HerTokConfig.getStreakSchedHour());
        sched.set(Calendar.MINUTE, HerTokConfig.getStreakSchedMinute());
        sched.set(Calendar.SECOND, 0);
        sched.set(Calendar.MILLISECOND, 0);
        return now.getTimeInMillis() >= sched.getTimeInMillis();
    }

    public static String formatSelectedDaysShort() {
        int mask = HerTokConfig.getStreakSchedDays() & 127;
        if (mask == 127 || mask == 0) return HerLang.tr("Каждый день", "Every day");
        if (mask == 31) return HerLang.tr("Будни (Пн–Пт)", "Weekdays (Mon–Fri)");
        if (mask == 96) return HerLang.tr("Выходные (Сб–Вс)", "Weekends (Sat–Sun)");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            if ((mask & (1 << i)) != 0) {
                if (sb.length() > 0) sb.append(", ");
                sb.append(dayShort(i));
            }
        }
        return sb.toString();
    }

    public static String formatNextScheduledRun() {
        HerTokConfig.ensureInit();
        if (!HerTokConfig.isStreakSchedEnabled()) {
            return HerLang.tr("Расписание выключено", "Schedule disabled");
        }
        String mode = HerTokConfig.getStreakSchedMode();
        if ("expiring".equals(mode)) {
            return HerLang.tr("Умный режим · отправка за ", "Smart mode · send ")
                    + HerTokConfig.getStreakExpiryHours()
                    + HerLang.tr(" ч. до сгорания", "h before expiry");
        }
        long nextMs = computeNextTriggerMillis(false);
        long now = System.currentTimeMillis();
        long diffMin = Math.max(1L, (nextMs - now + 30_000L) / 60_000L);
        long hrs = diffMin / 60L;
        long mins = diffMin % 60L;

        Calendar cNow = Calendar.getInstance();
        Calendar cNext = Calendar.getInstance();
        cNext.setTimeInMillis(nextMs);
        String timeStr = String.format(Locale.US, "%02d:%02d",
                cNext.get(Calendar.HOUR_OF_DAY), cNext.get(Calendar.MINUTE));
        String dayPrefix;
        if (cNow.get(Calendar.YEAR) == cNext.get(Calendar.YEAR)
                && cNow.get(Calendar.DAY_OF_YEAR) == cNext.get(Calendar.DAY_OF_YEAR)) {
            dayPrefix = HerLang.tr("Сегодня", "Today");
        } else {
            Calendar cTom = Calendar.getInstance();
            cTom.add(Calendar.DAY_OF_YEAR, 1);
            if (cTom.get(Calendar.YEAR) == cNext.get(Calendar.YEAR)
                    && cTom.get(Calendar.DAY_OF_YEAR) == cNext.get(Calendar.DAY_OF_YEAR)) {
                dayPrefix = HerLang.tr("Завтра", "Tomorrow");
            } else {
                int monIdx = (cNext.get(Calendar.DAY_OF_WEEK) + 5) % 7;
                dayPrefix = dayShort(monIdx);
            }
        }
        String cd = hrs > 0
                ? (HerLang.tr("через ", "in ") + hrs + HerLang.tr(" ч. ", "h ") + mins + HerLang.tr(" мин.", "m"))
                : (HerLang.tr("через ", "in ") + mins + HerLang.tr(" мин.", "m"));
        return dayPrefix + HerLang.tr(" в ", " at ") + timeStr + " (" + cd + ")";
    }

    public static String runScheduledSendBlocking(Context ctx) {
        if (ctx != null) HerTokConfig.init(ctx);
        ensureLoaded();
        String today = todayYmd();
        String nowHm = new SimpleDateFormat("HH:mm", Locale.US).format(new Date());
        BatchSummary res = extendAllDueInternal(true);
        HerTokConfig.setString(HerTokConfig.KEY_STREAK_LAST_RUN_YMD, today);
        String record = HerLang.tr("Сегодня в ", "Today at ") + nowHm + " · " + res.summary;
        HerTokConfig.setString(HerTokConfig.KEY_STREAK_LAST_RUN_SUMMARY, record);
        return res.sent > 0 ? res.summary : "";
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        ensureLoaded();
        syncScheduleAlarm(activity);
        long now = System.currentTimeMillis();
        if (now - sLastAutoCheckMs < 10 * 60_000L) return;

        boolean catchUp = isTodayScheduledCatchUpDue();
        String mode = HerTokConfig.getStreakSchedMode();
        boolean expiryModeOn = HerTokConfig.isStreakAutoExtend()
                || (HerTokConfig.isStreakSchedEnabled() && !"daily".equals(mode));
        boolean needAuto = catchUp || expiryModeOn || hasActivePendingThreeDayPlan();
        boolean needRemind = HerTokConfig.isStreakRemind();
        if (!needAuto && !needRemind) return;
        sLastAutoCheckMs = now;

        if (needRemind && now - sLastRemindToastMs >= 60 * 60_000L) {
            String today = todayYmd();
            int expiring = 0;
            int thresh = HerTokConfig.getStreakExpiryHours();
            for (StreakSnapshot s : CACHE.values()) {
                long h = s.hoursLeft();
                if (s.count > 0 && h >= 0 && h <= Math.max(3, thresh) && !isExtendedToday(s.convId, today)) {
                    expiring++;
                }
            }
            if (expiring > 0) {
                sLastRemindToastMs = now;
                int cnt = expiring;
                MAIN.post(() -> {
                    try {
                        Toast.makeText(activity,
                                HerLang.trFmt("HerTok: истекает %d огоньков — открой HerTok для продления",
                                        "HerTok: %d streaks expiring — open HerTok to extend", cnt),
                                Toast.LENGTH_LONG).show();
                    } catch (Throwable ignored) {
                    }
                });
            }
        }

        if (catchUp) {
            final Context appCtx = activity.getApplicationContext();
            EXEC.execute(() -> {
                String summary = runScheduledSendBlocking(appCtx);
                if (HerTokConfig.isStreakSchedNotify() && summary != null && !summary.isEmpty()) {
                    HerStreakAlarmReceiver.postQuietNotification(appCtx, summary);
                }
                syncScheduleAlarm(appCtx);
            });
        } else if (needAuto) {
            EXEC.execute(() -> extendAllDueSync(null, false));
        }
    }

    // ---- User's Own TikTok Stickers (48.0.3 X.0Ais.LLLLZIL -> X.0Hfe + X.18X8) ----

    private static void syncStickerAccountCache() {
        String uid = HerTokConfig.getCurUid();
        if (uid != null && !uid.isEmpty() && !uid.equals(sLastStickerUid)) {
            if (!sLastStickerUid.isEmpty()) {
                LIVE_STICKERS.clear();
            }
            sLastStickerUid = uid;
        }
    }

    public static UserSticker getSelectedSticker() {
        syncStickerAccountCache();
        UserSticker saved = UserSticker.fromJson(HerTokConfig.getStreakStickerJson());
        if (saved != null) {
            UserSticker live = LIVE_STICKERS.get(saved.key);
            if (live != null && live.rawObject != null) return live;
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
     * Triggers TikTok 48.0.3's unified IMStickerRepository (X.0Ais.LLLLZIL -> X.0Hff / X.0Hfe)
     * AND base BasicStickerRepository (X.18X8) to fetch the user's real favorites and added
     * sticker sets from TikTok's API/DB, polls briefly until populated, and delivers on main thread.
     */
    public static void refreshStickersAsync(boolean forceRemote, StickersCallback cb) {
        EXEC.execute(() -> {
            List<UserSticker> loaded = refreshStickersBlocking(forceRemote, 5500L);
            if (cb != null) {
                MAIN.post(() -> cb.onLoaded(loaded));
            }
        });
    }

    public static List<UserSticker> refreshStickersBlocking(boolean forceRemote, long maxWaitMs) {
        syncStickerAccountCache();
        List<Object> repos = resolveStickerRepos();
        for (Object repo : repos) {
            triggerRepoRefresh(repo, forceRemote);
        }
        List<UserSticker> list = loadUserStickers();
        long deadline = System.currentTimeMillis() + Math.max(0L, maxWaitMs);
        int stableEmptyPolls = 0;
        while (System.currentTimeMillis() < deadline) {
            if (!list.isEmpty()) {
                // Give one brief extra tick (350ms) on forced remote sync so both favorites and sets settle
                if (!forceRemote || stableEmptyPolls >= 1) break;
                stableEmptyPolls++;
            }
            try {
                Thread.sleep(320L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
            list = loadUserStickers();
        }
        return list;
    }

    private static void triggerRepoRefresh(Object repo, boolean force) {
        if (repo == null) return;
        try {
            Method mFav = repo.getClass().getMethod("refreshFavouriteStickers", boolean.class, boolean.class, String.class);
            mFav.setAccessible(true);
            mFav.invoke(repo, Boolean.FALSE, Boolean.valueOf(force), "chat");
        } catch (Throwable ignored) {
        }
        try {
            Method mSets = repo.getClass().getMethod("refreshAddedStickerSets", boolean.class, boolean.class, String.class);
            mSets.setAccessible(true);
            mSets.invoke(repo, Boolean.FALSE, Boolean.valueOf(force), "chat");
        } catch (Throwable ignored) {
        }
    }

    /**
     * Reads the user's real TikTok stickers (favorites, added sticker sets, and recents)
     * across BOTH TikTok 48.0.3's unified IMStickerRepository (`X.0Ais.LLLLZIL()` -> `X.0Hff`/`X.0Hfe`)
     * and the built-in base `BasicStickerRepository` (`X.0Ais.LLLZLL(X.0Ais.LLLZL())` -> `X.18X8`).
     */
    public static List<UserSticker> loadUserStickers() {
        syncStickerAccountCache();
        Map<String, UserSticker> out = new LinkedHashMap<>();
        int favCount = 0;
        int setCount = 0;
        int recCount = 0;
        StringBuilder repoNames = new StringBuilder();
        try {
            List<Object> repos = resolveStickerRepos();
            for (Object repo : repos) {
                if (repo == null) continue;
                if (repoNames.length() > 0) repoNames.append("+");
                repoNames.append(repo.getClass().getSimpleName());

                // 1. Favorites: LX/0Hfe.getFavouriteStickersFlow() -> StateFlow<LX/0Hii<List<StickerItem>>>
                int beforeFav = out.size();
                Object favFlow = invokeNoArg(repo, "getFavouriteStickersFlow");
                if (favFlow == null) favFlow = readFieldObj(repo, "LJIIJ");
                Object favList = unwrapFlowList(favFlow);
                collectStickerItems(favList, "FAV", out);
                favCount += (out.size() - beforeFav);

                // 2. Added Sticker Sets: LX/0Hfe.getAddedStickerSetsFlow() -> List<StickerSetInfo>
                //    + getSetStickersFlow(setId) -> StateFlow<LX/0Hii<List<SetSticker>>>
                int beforeSet = out.size();
                Object setsFlow = invokeNoArg(repo, "getAddedStickerSetsFlow");
                if (setsFlow == null) setsFlow = readFieldObj(repo, "LJIIIZ");
                Object setsList = unwrapFlowList(setsFlow);
                if (setsList instanceof List<?> && !((List<?>) setsList).isEmpty()) {
                    List<Long> missingSetIds = new ArrayList<>();
                    for (Object info : (List<?>) setsList) {
                        if (info == null) continue;
                        long sid = readLongField(info, "setId", 0L);
                        if (sid <= 0L) sid = invokeLong(info, "getSetId", 0L);
                        if (sid <= 0L) sid = readLongField(info, "id", 0L);
                        if (sid <= 0L) sid = invokeLong(info, "getId", 0L);
                        if (sid > 0L) {
                            Object sf = null;
                            try {
                                Method gsf = repo.getClass().getMethod("getSetStickersFlow", long.class);
                                gsf.setAccessible(true);
                                sf = gsf.invoke(repo, sid);
                            } catch (Throwable ignored) {
                            }
                            Object sl = unwrapFlowList(sf);
                            if (sl instanceof List<?> && !((List<?>) sl).isEmpty()) {
                                collectSetStickers((List<?>) sl, "SET", out);
                            } else {
                                missingSetIds.add(sid);
                            }
                        }
                    }
                    if (!missingSetIds.isEmpty()) {
                        try {
                            Method mRef = repo.getClass().getMethod("refreshSetStickers", List.class, String.class);
                            mRef.setAccessible(true);
                            mRef.invoke(repo, missingSetIds, "chat");
                        } catch (Throwable ignored) {
                        }
                    }
                }

                // 3. Also inspect BasicStickerRepository (X.18X8) internal set maps if present
                for (String mapField : new String[]{"LJIIL", "LJIILIIL", "LJIILJJIL", "LJIILL"}) {
                    Object mObj = readFieldObj(repo, mapField);
                    if (mObj instanceof Map<?, ?>) {
                        for (Map.Entry<?, ?> e : ((Map<?, ?>) mObj).entrySet()) {
                            Object v = e.getValue();
                            Object listObj = (v instanceof List<?>) ? v : unwrapFlowList(v);
                            if (listObj instanceof List<?>) {
                                collectSetStickers((List<?>) listObj, "SET", out);
                            }
                        }
                    }
                }
                setCount += (out.size() - beforeSet);

                // 4. Recents attached to X.18X8.LJI (LX/0fvg)
                int beforeRec = out.size();
                Object recHolder = readFieldObj(repo, "LJI");
                if (recHolder != null) {
                    Object recFlow = readFieldObj(recHolder, "LIZ");
                    Object recList = unwrapFlowList(recFlow != null ? recFlow : recHolder);
                    collectStickerItems(recList, "REC", out);
                }
                recCount += (out.size() - beforeRec);
            }

            // 5. Direct singleton RecentStickers holder: X.0Ais.LLLZL() -> X.0fvg.LIZ
            try {
                int beforeRec2 = out.size();
                Object fvg = Class.forName("X.0Ais").getMethod("LLLZL").invoke(null);
                if (fvg != null) {
                    Object recFlow = readFieldObj(fvg, "LIZ");
                    Object recList = unwrapFlowList(recFlow != null ? recFlow : fvg);
                    collectStickerItems(recList, "REC", out);
                }
                recCount += (out.size() - beforeRec2);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }

        // Preserve live stickers already hydrated in this session
        for (UserSticker cached : LIVE_STICKERS.values()) {
            if (!out.containsKey(cached.key) && cached.rawObject != null) {
                out.put(cached.key, cached);
            }
        }
        for (UserSticker st : out.values()) {
            LIVE_STICKERS.put(st.key, st);
        }
        sLastStickerDiag = HerLang.tr("Репо: ", "Repo: ") + (repoNames.length() > 0 ? repoNames.toString() : HerLang.tr("нет", "none"))
                + HerLang.tr(" · Избранные: ", " · Favorites: ") + favCount
                + HerLang.tr(" · Наборы: ", " · Packs: ") + setCount
                + HerLang.tr(" · Недавние: ", " · Recent: ") + recCount;
        return new ArrayList<>(out.values());
    }

    private static Object unwrapFlowList(Object obj) {
        Object cur = obj;
        for (int step = 0; cur != null && step < 6; step++) {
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
            next = readFieldObj(cur, "LLJJIJI");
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
            next = readFieldObj(cur, "data");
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
                Object api = invokeNoArg(comp, "LIZ");
                if (api != null && !isStubStickerApi(api)) return api;
                api = invokeNoArg(comp, "LIZIZ");
                if (api != null && !isStubStickerApi(api)) return api;
            }
        } catch (Throwable ignored) {
        }
        try {
            return Class.forName("com.ss.android.ugc.aweme.im.sticker.basic.provider.BasicIMStickerImpl")
                    .getDeclaredConstructor().newInstance();
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean isStubStickerApi(Object api) {
        if (api == null) return true;
        String cn = api.getClass().getName();
        return "X.18ZU".equals(cn) || cn.endsWith(".18ZU");
    }

    private static boolean isStubStickerRepo(Object repo) {
        if (repo == null) return true;
        String cn = repo.getClass().getName();
        return "X.0Hid".equals(cn) || cn.endsWith(".0Hid");
    }

    private static void addRepoIfNew(List<Object> dst, Object candidate) {
        if (candidate == null || isStubStickerRepo(candidate)) return;
        for (Object existing : dst) {
            if (existing == candidate) return;
        }
        dst.add(candidate);
    }

    /**
     * Collects ALL active, non-stub TikTok 48.0.3 sticker repositories:
     * 1) `X.0Ais.LLLLZIL()` -> `X.0Hff` (delegates to live `df_im_sticker` OR `BasicStickerRepository`)
     * 2) `X.0Hfd.LJI()` -> live underlying `LX/0Hfe` implementation
     * 3) `X.0Ais.LLLZLL(X.0Ais.LLLZL())` -> built-in base APK `X.18X8` (`BasicStickerRepository`),
     *    which directly talks to TikTok's authenticated `StickerApiV2` (`im/sticker/favorites`)!
     */
    private static List<Object> resolveStickerRepos() {
        List<Object> repos = new ArrayList<>();
        // 1. Live underlying LX/0Hfe from X.0Hfd.LJI()
        try {
            Object live = Class.forName("X.0Hfd").getMethod("LJI").invoke(null);
            addRepoIfNew(repos, live);
        } catch (Throwable ignored) {
        }
        // 2. Official unified repository getter audited against BasicFavouriteStickerPageCell: X.0Ais.LLLLZIL()
        try {
            Object unified = Class.forName("X.0Ais").getMethod("LLLLZIL").invoke(null);
            addRepoIfNew(repos, unified);
        } catch (Throwable ignored) {
        }
        // 3. Built-in base APK BasicStickerRepository (X.18X8) via X.0Ais.LLLZLL(X.0Ais.LLLZL())
        try {
            Class<?> ais = Class.forName("X.0Ais");
            Object fvg = ais.getMethod("LLLZL").invoke(null);
            if (fvg != null) {
                Method mBasic = ais.getMethod("LLLZLL", fvg.getClass());
                Object basic = mBasic.invoke(null, fvg);
                addRepoIfNew(repos, basic);
            }
        } catch (Throwable ignored) {
        }
        // 4. Legacy fallback via IMStickerApi.getImStickerMessageService().LJIJJLI()
        try {
            Object api = resolveStickerApi();
            if (api != null) {
                Object msgSvc = invokeNoArg(api, "getImStickerMessageService");
                if (msgSvc != null) {
                    Object cache = invokeNoArg(msgSvc, "LJIJJLI");
                    if (cache == null) cache = readFieldObj(msgSvc, "LIZIZ");
                    addRepoIfNew(repos, cache);
                }
            }
        } catch (Throwable ignored) {
        }
        return repos;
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
                if (id <= 0L) id = Math.abs((long) item.hashCode());
                List<String> urls = extractStickerItemUrls(item, base);
                String key = "item:" + id;
                UserSticker existing = out.get(key);
                if (existing == null || (existing.thumbUrl.isEmpty() && !urls.isEmpty())) {
                    out.put(key, new UserSticker(key, "item", id, 0L,
                            title.isEmpty() ? (HerLang.tr("Стикер #", "Sticker #") + (Math.abs(id) % 10000)) : title,
                            urls, source, item));
                }
                if (out.size() >= 64) return;
            } catch (Throwable ignored) {
            }
        }
    }

    private static void collectSetStickers(List<?> list, String source, Map<String, UserSticker> out) {
        for (Object st : list) {
            if (st == null) continue;
            try {
                long id = invokeLong(st, "getStickerId", 0L);
                if (id <= 0L) id = readLongField(st, "stickerId", 0L);
                long setId = invokeLong(st, "getSetId", 0L);
                if (setId <= 0L) setId = readLongField(st, "setId", 0L);
                if (id <= 0L) id = Math.abs((long) st.hashCode());
                String title = invokeStr(st, "getName");
                if (title.isEmpty()) title = readStrField(st, "name");
                List<String> urls = extractSetStickerUrls(st);
                String key = "set:" + setId + ":" + id;
                UserSticker existing = out.get(key);
                if (existing == null || (existing.thumbUrl.isEmpty() && !urls.isEmpty())) {
                    out.put(key, new UserSticker(key, "set", id, setId,
                            title.isEmpty() ? (HerLang.tr("Стикер #", "Sticker #") + (Math.abs(id) % 10000)) : title,
                            urls, source, st));
                }
                if (out.size() >= 80) return;
            } catch (Throwable ignored) {
            }
        }
    }

    private static List<String> extractStickerItemUrls(Object item, Object base) {
        Set<String> found = new LinkedHashSet<>();
        collectUrlsFromObject(invokeNoArg(item, "currentThumbnail"), found);
        collectUrlsFromObject(invokeNoArg(item, "currentImage"), found);
        if (base != null) {
            collectUrlsFromObject(readFieldObj(base, "thumbnail"), found);
            collectUrlsFromObject(readFieldObj(base, "image"), found);
            collectUrlsFromObject(invokeNoArg(base, "getThumbnail"), found);
            collectUrlsFromObject(invokeNoArg(base, "getImage"), found);
        }
        if (found.isEmpty()) {
            deepCollectHttpUrls(item, Collections.newSetFromMap(new IdentityHashMap<>()), found, 0);
        }
        return rankStickerUrls(found);
    }

    private static List<String> extractSetStickerUrls(Object st) {
        Set<String> found = new LinkedHashSet<>();
        Object[] holders = new Object[]{
            invokeNoArg(st, "getStaticUrl"),
            invokeNoArg(st, "getAnimateUrl"),
            readFieldObj(st, "staticUrl"),
            readFieldObj(st, "animateUrl")
        };
        for (Object holder : holders) {
            if (holder == null) continue;
            for (String f : new String[]{"midResolutionUrl", "lowResolutionUrl", "highResolutionUrl"}) {
                collectUrlsFromObject(readFieldObj(holder, f), found);
            }
            collectUrlsFromObject(holder, found);
        }
        if (found.isEmpty()) {
            deepCollectHttpUrls(st, Collections.newSetFromMap(new IdentityHashMap<>()), found, 0);
        }
        return rankStickerUrls(found);
    }

    private static void collectUrlsFromObject(Object obj, Set<String> dst) {
        if (obj == null || dst.size() >= 8) return;
        if (obj instanceof String) {
            String s = ((String) obj).trim();
            if (s.startsWith("http://") || s.startsWith("https://")) dst.add(s);
            return;
        }
        Object listObj = invokeNoArg(obj, "getUrlList");
        if (!(listObj instanceof List<?>)) listObj = readFieldObj(obj, "urlList");
        if (listObj instanceof List<?>) {
            for (Object u : (List<?>) listObj) {
                if (u instanceof String) {
                    String s = ((String) u).trim();
                    if (s.startsWith("http://") || s.startsWith("https://")) {
                        dst.add(s);
                        if (dst.size() >= 8) return;
                    }
                }
            }
        }
    }

    private static void deepCollectHttpUrls(Object obj, Set<Object> seen, Set<String> dst, int depth) {
        if (obj == null || depth > 3 || dst.size() >= 6) return;
        if (obj instanceof String) {
            String s = ((String) obj).trim();
            if (s.startsWith("http://") || s.startsWith("https://")) dst.add(s);
            return;
        }
        if (obj instanceof Number || obj instanceof Boolean || obj instanceof Character || obj instanceof Enum<?>) return;
        if (!seen.add(obj)) return;
        if (obj instanceof Iterable<?>) {
            int n = 0;
            for (Object el : (Iterable<?>) obj) {
                deepCollectHttpUrls(el, seen, dst, depth + 1);
                if (++n >= 8 || dst.size() >= 6) return;
            }
            return;
        }
        Class<?> c = obj.getClass();
        String cn = c.getName();
        if (cn.startsWith("java.") || cn.startsWith("android.") || cn.startsWith("kotlin.")) return;
        while (c != null && c != Object.class) {
            for (Field f : c.getDeclaredFields()) {
                if ((f.getModifiers() & java.lang.reflect.Modifier.STATIC) != 0) continue;
                try {
                    f.setAccessible(true);
                    Object v = f.get(obj);
                    if (v != null) {
                        deepCollectHttpUrls(v, seen, dst, depth + 1);
                        if (dst.size() >= 6) return;
                    }
                } catch (Throwable ignored) {
                }
            }
            c = c.getSuperclass();
        }
    }

    private static List<String> rankStickerUrls(Set<String> urls) {
        List<String> preferred = new ArrayList<>();
        List<String> secondary = new ArrayList<>();
        for (String u : urls) {
            String low = u.toLowerCase(Locale.US);
            // Prefer PNG/WebP/JPEG over HEIC/AVIF so BitmapFactory decodes instantaneously on all devices
            if (low.contains(".heic") || low.contains("heic") || low.contains(".avif")) {
                secondary.add(u);
            } else {
                preferred.add(u);
            }
        }
        preferred.addAll(secondary);
        return preferred;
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
                                : (!peerUid.isEmpty() ? ("ID " + peerUid) : (HerLang.tr("Чат ", "Chat ") + cid))));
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
                        o.optBoolean("cont", true),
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
                if (!p.continuous && p.daysDone >= 3) p.daysDone = 0;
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
                    true,
                    HerLang.tr("Ежедневная авто-отправка активна", "Daily auto-send active")));
        }
        saveThreeDayPlans(list);
    }

    public static void togglePlanMode(String key) {
        if (key == null) return;
        List<ThreeDayPlan> list = getThreeDayPlans();
        boolean changed = false;
        for (ThreeDayPlan p : list) {
            if (key.equals(p.key)) {
                p.continuous = !p.continuous;
                p.active = true;
                p.lastStatus = p.continuous
                        ? HerLang.tr("Режим: каждый день по расписанию", "Mode: daily schedule")
                        : (HerLang.tr("Режим: старт 3 дня (", "Mode: 3-day starter (") + p.daysDone + "/3)");
                changed = true;
                break;
            }
        }
        if (changed) saveThreeDayPlans(list);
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
                o.put("cont", p.continuous);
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
            if (p.active && (p.continuous || p.daysDone < 3) && !today.equals(p.lastSentYmd)) return true;
        }
        return false;
    }

    private static void markThreeDayReachedIfMatched(String convId, int streak) {
        if (convId == null || convId.isEmpty()) return;
        List<ThreeDayPlan> plans = getThreeDayPlans();
        boolean changed = false;
        for (ThreeDayPlan p : plans) {
            if (p.active && !p.continuous && convId.equals(p.convId) && streak >= 3) {
                p.daysDone = 3;
                p.active = false;
                p.lastStatus = HerLang.tr("Огонёк зажжён (", "Streak lit (") + streak + HerLang.tr(" дн.)", "d)");
                changed = true;
            }
        }
        if (changed) saveThreeDayPlans(plans);
    }

    // ---- Official TikTok 48.0.3 Sticker & Text Message Delivery ----

    private static final class BatchSummary {
        final int sent;
        final int skipped;
        final String summary;
        BatchSummary(int sent, int skipped, String summary) {
            this.sent = sent;
            this.skipped = skipped;
            this.summary = summary;
        }
    }

    public static void extendAllDueAsync(BatchCallback cb) {
        EXEC.execute(() -> extendAllDueSync(cb, true));
    }

    private static void extendAllDueSync(BatchCallback cb, boolean includeScheduledAll) {
        BatchSummary res = extendAllDueInternal(includeScheduledAll);
        if (cb != null) {
            MAIN.post(() -> cb.onDone(res.sent, res.skipped, res.summary));
        }
    }

    private static BatchSummary extendAllDueInternal(boolean includeScheduledAll) {
        ensureLoaded();
        String msgText = HerTokConfig.getStreakMsg();
        if (msgText == null || msgText.trim().isEmpty()) msgText = "+";
        String today = todayYmd();
        int sent = 0;
        int skipped = 0;
        String lastErr = "";
        int expiryHours = HerTokConfig.getStreakExpiryHours();
        boolean expiryEnabled = HerTokConfig.isStreakAutoExtend()
                || (HerTokConfig.isStreakSchedEnabled() && !"daily".equals(HerTokConfig.getStreakSchedMode()));

        if (includeScheduledAll || expiryEnabled) {
            for (StreakSnapshot s : CACHE.values()) {
                long left = s.hoursLeft();
                boolean due = includeScheduledAll || left < 0L || left <= expiryHours;
                if (s.count > 0 && due && !isExtendedToday(s.convId, today)) {
                    SendResult r = sendStreakPayloadBlocking(s.convId, "", msgText, true);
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
            if (!p.active) continue;
            if (!p.continuous && p.daysDone >= 3) continue;
            if (today.equals(p.lastSentYmd)) continue;

            SendResult r = sendStreakPayloadBlocking(p.convId, p.peerUid, msgText, true);
            plansDirty = true;
            if (r.ok) {
                p.daysDone = p.continuous ? (p.daysDone + 1) : Math.min(3, p.daysDone + 1);
                p.lastSentYmd = today;
                p.lastSentMs = System.currentTimeMillis();
                if (!p.continuous && p.daysDone >= 3) {
                    p.active = false;
                    p.lastStatus = HerLang.tr("3/3 дня доставлено — огонёк готов", "3/3 days sent — streak ready");
                } else if (p.continuous) {
                    p.lastStatus = r.detail + HerLang.tr(" · сегодня (всего: ", " · today (total: ") + p.daysDone + ")";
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
            details.append(HerLang.tr("Доставлено: ", "Sent: ")).append(sent);
        } else {
            details.append(HerLang.tr("Нет огоньков к отправке", "No streaks to extend"));
        }
        if (skipped > 0) {
            details.append(HerLang.tr(" · Ошибок: ", " · Errors: ")).append(skipped);
            if (!lastErr.isEmpty()) details.append(" (").append(lastErr).append(")");
        }
        return new BatchSummary(sent, skipped, details.toString());
    }

    public static void sendDmNowAsync(
            String convId, String peerUid, String peerSecUid, String msgText, SendCallback cb) {
        EXEC.execute(() -> {
            String fallbackText = (msgText == null || msgText.trim().isEmpty())
                    ? HerTokConfig.getStreakMsg() : msgText.trim();
            // Manual send: when Sticker mode is ON, report sticker result directly instead of silently sending text
            SendResult r = sendStreakPayloadBlocking(convId, peerUid, fallbackText, false);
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

    private static SendResult sendStreakPayloadBlocking(
            String convId, String peerUid, String textFallback, boolean allowTextFallback) {
        long myUid = parseLong(HerTokConfig.getCurUid(), 0L);
        String targetConvId = convId != null ? convId.trim() : "";
        if (targetConvId.isEmpty() && peerUid != null && !peerUid.isEmpty()) {
            targetConvId = resolveConvIdForUid(peerUid, myUid);
        }
        if (targetConvId.isEmpty()) {
            return new SendResult(false, HerLang.tr("Не найден чат — открой диалог в ЛС один раз", "Chat not found — open the DM thread once"));
        }

        // Primary path: send user's selected TikTok sticker via IMStickerApi / X.18Y6
        if (HerTokConfig.isStreakUseSticker()) {
            UserSticker st = getSelectedSticker();
            if (st == null || st.rawObject == null) {
                refreshStickersBlocking(true, 4000L);
                st = getSelectedSticker();
            }
            if (st != null && st.rawObject != null) {
                SendResult sr = sendNativeStickerBlocking(targetConvId, st);
                if (sr.ok) return sr;
                if (!allowTextFallback) return sr;
                // Auto-extend mode: preserve the streak with text fallback if sticker delivery fails
                String body = (textFallback == null || textFallback.trim().isEmpty()) ? "+" : textFallback.trim();
                SendResult tr = sendNativeTextBlocking(targetConvId, peerUid, body);
                return tr.ok
                        ? new SendResult(true, HerLang.tr("Доставлен текст (стикер: ", "Sent text fallback (sticker: ") + sr.detail + ")")
                        : sr;
            }
            if (!allowTextFallback) {
                return new SendResult(false, HerLang.tr("Стикер не загружен — нажми «Обновить» выше", "Sticker not loaded — tap Refresh above"));
            }
        }

        // Fallback / Text path: official TikTok 48.0.3 MessageSender (X.0NYQ.LIZ(X.0NYP.LIZ) -> X.0pMW)
        String body = (textFallback == null || textFallback.trim().isEmpty()) ? "+" : textFallback.trim();
        return sendNativeTextBlocking(targetConvId, peerUid, body);
    }

    private static boolean isStubStickerSender(Object svc) {
        if (svc == null) return true;
        String cn = svc.getClass().getName();
        return "X.18Xi".equals(cn) || cn.endsWith(".18Xi");
    }

    private static List<Object> resolveStickerMessageSenders() {
        List<Object> senders = new ArrayList<>();
        try {
            Object api = resolveStickerApi();
            if (api != null) {
                Object msgSvc = invokeNoArg(api, "getImStickerMessageService");
                if (!isStubStickerSender(msgSvc)) {
                    senders.add(msgSvc);
                }
            }
        } catch (Throwable ignored) {
        }
        // Guaranteed built-in TikTok 48.0.3 sender (X.18Y6 in classes33.dex):
        // builds StickerTemplate via X.18Xi.LJIILJJIL/LJIILIIL and sends via official MessageSender (X.0NYP.LIZ -> X.0pMW)
        try {
            boolean has18Y6 = false;
            for (Object s : senders) {
                if ("X.18Y6".equals(s.getClass().getName())) {
                    has18Y6 = true;
                    break;
                }
            }
            if (!has18Y6) {
                Object builtin = Class.forName("X.18Y6").getDeclaredConstructor().newInstance();
                if (builtin != null) senders.add(builtin);
            }
        } catch (Throwable ignored) {
        }
        return senders;
    }

    private static SendResult sendNativeStickerBlocking(String convId, UserSticker sticker) {
        List<Object> senders = resolveStickerMessageSenders();
        if (senders.isEmpty()) {
            return new SendResult(false, HerLang.tr("StickerMessageService недоступен", "StickerMessageService unavailable"));
        }
        String lastErr = HerLang.tr("Не удалось отправить стикер", "Failed to send sticker");
        for (int i = 0; i < senders.size(); i++) {
            SendResult r = invokeStickerSenderOnce(senders.get(i), convId, sticker);
            if (r.ok) return r;
            lastErr = r.detail;
        }
        return new SendResult(false, lastErr);
    }

    private static SendResult invokeStickerSenderOnce(Object msgSvc, String convId, UserSticker sticker) {
        try {
            Activity topAct = HerTokProvider.getTopActivity();
            Context ctx = topAct != null ? topAct : HerTokConfig.getAppContext();
            ClassLoader cl = msgSvc.getClass().getClassLoader();
            Class<?> cbCls = Class.forName("X.0E6W", false, cl);
            Class<?> enterCls = Class.forName("X.18Y8", false, cl);

            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean callbackFired = new AtomicBoolean(false);
            AtomicBoolean delivered = new AtomicBoolean(false);
            AtomicReference<String> errRef = new AtomicReference<>("");

            Object cbProxy = createSendCallbackProxy(cl, cbCls, latch, callbackFired, delivered, errRef);
            Object enterProxy = Proxy.newProxyInstance(cl, new Class<?>[]{enterCls}, (p, m, args) -> {
                if ("getValue".equals(m.getName())) return "chat";
                if ("toString".equals(m.getName())) return "chat";
                return null;
            });

            // CRITICAL: TikTok 48.0.3 LX/18Y6.LJIJ & LJIIJ dereference both Map params!
            java.util.Map<String, String> extMap = new java.util.HashMap<>();
            extMap.put("enter_from", "chat");
            extMap.put("enter_method", "click_sticker");
            java.util.Map<String, String> localExtMap = new java.util.HashMap<>();

            Method targetMethod = null;
            Object[] invokeArgs = null;
            if ("item".equals(sticker.kind)) {
                // X.18Xj.LJIJ(Context, X.0E6W, ReferenceInfo, X.18Y8, StickerItem, X.0a2G, Attachment, Header, String convId, Map ext, Map localExt, ByteString, boolean)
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
                // X.18Xj.LJIIJ(Context, X.0E6W, ReferenceInfo, X.18Y8, SetSticker, Attachment, Header, String convId, Map ext, Map localExt, ByteString, boolean)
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
                return new SendResult(false, HerLang.tr("Метод отправки стикера не найден (", "Sticker send method not found (") + msgSvc.getClass().getSimpleName() + ")");
            }
            targetMethod.setAccessible(true);
            targetMethod.invoke(msgSvc, invokeArgs);

            boolean finished = latch.await(7, TimeUnit.SECONDS);
            if (!finished || !callbackFired.get()) {
                return new SendResult(false, HerLang.tr("Таймаут доставки (", "Delivery timeout (") + msgSvc.getClass().getSimpleName() + ")");
            }
            if (delivered.get()) {
                return new SendResult(true, HerLang.tr("Стикер доставлен", "Sticker sent"));
            }
            String err = errRef.get();
            return new SendResult(false, err.isEmpty() ? HerLang.tr("Не удалось доставить стикер", "Failed to deliver sticker") : err);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            String msg = cause.getMessage();
            String extra = (msg != null && !msg.isEmpty())
                    ? (": " + (msg.length() > 40 ? msg.substring(0, 40) : msg))
                    : "";
            return new SendResult(false, HerLang.tr("Ошибка стикера: ", "Sticker error: ") + cause.getClass().getSimpleName() + extra);
        }
    }

    private static SendResult sendNativeTextBlocking(String convId, String peerUid, String text) {
        try {
            Class<?> nypCls = Class.forName("X.0NYP");
            Object nyqInstance = nypCls.getField("LIZ").get(null);
            if (nyqInstance == null) {
                return new SendResult(false, HerLang.tr("X.0NYP.LIZ недоступен", "X.0NYP.LIZ unavailable"));
            }
            Class<?> nyqCls = nyqInstance.getClass();
            Method createSender = nyqCls.getMethod("LIZ", nyqCls);
            Object sender = createSender.invoke(null, nyqInstance);
            if (sender == null) {
                return new SendResult(false, HerLang.tr("MessageSender недоступен", "MessageSender unavailable"));
            }

            Class<?> textContentCls = Class.forName("com.ss.android.ugc.aweme.im.message.content.TextContent");
            Object content = textContentCls.getMethod("obtain", String.class).invoke(null, text);
            if (content == null) {
                return new SendResult(false, HerLang.tr("Не удалось собрать TextContent", "Failed to build TextContent"));
            }

            // Target conversation ID (or peerUid via LIZLLL)
            if (convId != null && !convId.isEmpty()) {
                sender.getClass().getMethod("LIZIZ", String.class).invoke(sender, convId);
            } else if (peerUid != null && !peerUid.isEmpty()) {
                sender.getClass().getMethod("LIZLLL", String.class).invoke(sender, peerUid);
            } else {
                return new SendResult(false, HerLang.tr("Пустой получатель", "Empty recipient"));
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
                return new SendResult(false, HerLang.tr("Метод LJFF не принял TextContent", "Method LJFF rejected TextContent"));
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
            AtomicBoolean callbackFired = new AtomicBoolean(false);
            AtomicBoolean delivered = new AtomicBoolean(false);
            AtomicReference<String> errRef = new AtomicReference<>("");
            Object cbProxy = createSendCallbackProxy(cl, cbCls, latch, callbackFired, delivered, errRef);

            sender.getClass().getMethod("LJIILL", cbCls).invoke(sender, cbProxy);

            boolean finished = latch.await(8, TimeUnit.SECONDS);
            if (!finished) {
                return new SendResult(true, HerLang.tr("Сообщение отправлено", "Message queued"));
            }
            if (delivered.get()) {
                return new SendResult(true, HerLang.tr("Доставлено", "Delivered"));
            }
            String err = errRef.get();
            return new SendResult(false, err.isEmpty() ? HerLang.tr("Не доставлено сервером", "Not delivered by server") : err);
        } catch (Throwable t) {
            Throwable cause = t.getCause() != null ? t.getCause() : t;
            return new SendResult(false, HerLang.tr("Ошибка IM: ", "IM error: ") + cause.getClass().getSimpleName());
        }
    }

    private static Object createSendCallbackProxy(
            ClassLoader cl,
            Class<?> cbCls,
            CountDownLatch latch,
            AtomicBoolean callbackFired,
            AtomicBoolean delivered,
            AtomicReference<String> errRef) {
        return Proxy.newProxyInstance(cl, new Class<?>[]{cbCls}, (proxy, method, args) -> {
            String mn = method.getName();
            if ("LJ".equals(mn) || "LJFF".equals(mn) || "LIZ".equals(mn)) {
                callbackFired.set(true);
                delivered.set(true);
                latch.countDown();
            } else if ("LIZJ".equals(mn)) {
                callbackFired.set(true);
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
            online.setText(HerLang.tr("В сети · Авто-огонёк", "Online · Auto-Streak"));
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
            flameCount.setText(HerLang.tr("14 дн.", "14d"));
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
            float bRad = theme.isMinimal() ? 10 * d : 18 * d;
            float bTail = theme.isMinimal() ? 4 * d : 5 * d;
            inBubble.setBackground(HerMaxShapes.corners(theme.surfaceElevated,
                    theme.isMinimal() ? theme.strokeSubtle : 0,
                    theme.isMinimal() ? Math.max(1f, 0.7f * d) : 0f,
                    bRad, bRad, bRad, bTail));
            inBubble.setPadding((int) (14 * d), (int) (9 * d), (int) (14 * d), (int) (9 * d));

            TextView inSender = new TextView(ctx);
            inSender.setText("dlz10.xyz");
            inSender.setTextColor(theme.accent);
            inSender.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            inSender.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            inBubble.addView(inSender);

            TextView inText = new TextView(ctx);
            inText.setText(HerLang.tr("АГАНЕК!!", "STREAK!!"));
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
            float sRad = theme.isMinimal() ? 11 * d : 20 * d;
            float sTail = theme.isMinimal() ? 4 * d : 6 * d;
            stickerFrame.setBackground(HerMaxShapes.corners(theme.primaryContainer,
                    theme.isMinimal() ? theme.strokeSubtle : 0,
                    theme.isMinimal() ? Math.max(1f, 0.7f * d) : 0f,
                    sRad, sRad, sTail, sRad));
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
            LinearLayout.LayoutParams sfLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            outRow.addView(stickerFrame, sfLp);

            stickerCaption = new TextView(ctx);
            stickerCaption.setTextColor(theme.textSecondary);
            stickerCaption.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            stickerCaption.setPadding(0, (int) (4 * d), (int) (2 * d), 0);
            outRow.addView(stickerCaption);

            root.addView(outRow, outLp);
            update(getSelectedSticker(), false);
            HerMotion.touch(root);
            root.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                update(getSelectedSticker(), true);
            });
        }

        public void update(UserSticker sticker, boolean animate) {
            peerAvatar.setShape(HerTokConfig.getAvatarShape());
            boolean useSticker = HerTokConfig.isStreakUseSticker();
            String schedTag = HerTokConfig.isStreakSchedEnabled()
                    ? (" · " + HerTokConfig.formatStreakSchedTime())
                    : "";
            if (useSticker && sticker != null) {
                if (!sticker.thumbUrls.isEmpty()) {
                    loadBitmapInto(sticker.thumbUrls, stickerImg, stickerFallback,
                            sticker.title.isEmpty() ? HerLang.tr("Стикер", "Sticker") : sticker.title, true);
                } else {
                    stickerImg.setVisibility(View.GONE);
                    stickerFallback.setVisibility(View.VISIBLE);
                    stickerFallback.setText(sticker.title.isEmpty() ? HerLang.tr("Стикер", "Sticker") : sticker.title);
                }
                stickerCaption.setText(HerLang.tr("Вы · ", "You · ")
                        + (sticker.title.isEmpty() ? HerLang.tr("Ваш стикер", "Your sticker") : sticker.title)
                        + schedTag + HerLang.tr(" · Доставлено", " · Sent"));
            } else if (useSticker) {
                stickerImg.setVisibility(View.GONE);
                stickerFallback.setVisibility(View.VISIBLE);
                stickerFallback.setText(HerLang.tr("Выбери свой стикер ниже", "Pick a sticker below"));
                stickerCaption.setText(HerLang.tr(
                        "Нажми «Обновить» или добавь стикер в избранное в TikTok",
                        "Tap Refresh or favorite a sticker in TikTok"));
            } else {
                stickerImg.setVisibility(View.GONE);
                stickerFallback.setVisibility(View.VISIBLE);
                stickerFallback.setText(HerTokConfig.getStreakMsg());
                stickerCaption.setText(HerLang.tr("Вы · текстовый режим", "You · text mode")
                        + schedTag + HerLang.tr(" · Доставлено", " · Sent"));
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
        if (url == null || url.isEmpty()) return;
        loadBitmapInto(Collections.singletonList(url), iv, fallbackView, fallbackText);
    }

    public static void loadBitmapInto(List<String> urls, ImageView iv, TextView fallbackView, String fallbackText) {
        loadBitmapInto(urls, iv, fallbackView, fallbackText, false);
    }

    public static void loadBitmapInto(
            List<String> urls, ImageView iv, TextView fallbackView, String fallbackText, boolean highPriority) {
        if (urls == null || urls.isEmpty() || iv == null) return;
        String cacheKey = urls.get(0);
        if (cacheKey == null || cacheKey.isEmpty()) return;
        Bitmap cached = STICKER_BMP_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            iv.setImageBitmap(cached);
            iv.setVisibility(View.VISIBLE);
            if (fallbackView != null) fallbackView.setVisibility(View.GONE);
            return;
        }
        if (fallbackView != null) {
            fallbackView.setText(fallbackText != null && !fallbackText.isEmpty() ? fallbackText : HerLang.tr("Стикер", "Sticker"));
            fallbackView.setVisibility(View.VISIBLE);
            iv.setVisibility(View.INVISIBLE);
        }
        iv.setTag(cacheKey);
        final List<String> candidates = new ArrayList<>(urls);
        ExecutorService exec = highPriority ? PREVIEW_EXEC : IMG_EXEC;
        exec.execute(() -> {
            Bitmap bmp = null;
            for (String u : candidates) {
                if (u == null || !u.startsWith("http")) continue;
                bmp = fetchBitmap(u);
                if (bmp != null && !bmp.isRecycled() && bmp.getWidth() > 2 && bmp.getHeight() > 2) break;
                bmp = null;
            }
            if (bmp != null) {
                STICKER_BMP_CACHE.put(cacheKey, bmp);
                final Bitmap ready = bmp;
                MAIN.post(() -> {
                    if (cacheKey.equals(iv.getTag())) {
                        iv.setImageBitmap(ready);
                        iv.setVisibility(View.VISIBLE);
                        if (fallbackView != null) fallbackView.setVisibility(View.GONE);
                    }
                });
            } else if (fallbackView != null) {
                MAIN.post(() -> {
                    if (cacheKey.equals(iv.getTag())) {
                        iv.setVisibility(View.GONE);
                        fallbackView.setText(fallbackText != null && !fallbackText.isEmpty() ? fallbackText : HerLang.tr("Стикер", "Sticker"));
                        fallbackView.setVisibility(View.VISIBLE);
                    }
                });
            }
        });
    }

    public static void loadAvatarBitmapAsync(String url, HerAvatarShapes.ShapedAvatarView target) {
        if (url == null || !url.startsWith("http") || target == null) return;
        Bitmap cached = STICKER_BMP_CACHE.get(url);
        if (cached != null && !cached.isRecycled()) {
            target.setBitmap(cached);
            return;
        }
        target.setTag(url);
        IMG_EXEC.execute(() -> {
            Bitmap bmp = fetchBitmap(url);
            if (bmp != null) {
                STICKER_BMP_CACHE.put(url, bmp);
                MAIN.post(() -> {
                    if (url.equals(target.getTag())) {
                        target.setBitmap(bmp);
                    }
                });
            }
        });
    }

    private static Bitmap fetchBitmap(String urlStr) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setInstanceFollowRedirects(true);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
            conn.setRequestProperty("Accept", "image/webp,image/png,image/jpeg,image/*;q=0.8");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 300) {
                try (InputStream is = conn.getInputStream()) {
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int read;
                    int total = 0;
                    while ((read = is.read(buf)) != -1) {
                        total += read;
                        if (total > 4 * 1024 * 1024) return null;
                        baos.write(buf, 0, read);
                    }
                    byte[] bytes = baos.toByteArray();
                    if (bytes.length == 0) return null;
                    return decodeImageBytes(bytes);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private static Bitmap decodeImageBytes(byte[] bytes) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            if (bmp != null) return bmp;
        } catch (Throwable ignored) {
        }
        // Fallback for HEIC / animated WebP / AVIF on Android 9+ (API 28+)
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                ImageDecoder.Source src = ImageDecoder.createSource(ByteBuffer.wrap(bytes));
                return ImageDecoder.decodeBitmap(src, (decoder, info, s) ->
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE));
            } catch (Throwable ignored) {
            }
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
            return HerLang.tr("Чат #", "Chat #") + (peerUid.length() > 6 ? peerUid.substring(peerUid.length() - 6) : peerUid);
        }
        if (convId == null || convId.isEmpty()) return HerLang.tr("Чат", "Chat");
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
