/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local Digital Wellbeing tracker (today watch time, video count, 7-day history,
 * and optional gentle break reminder dialog — zero cloud telemetry).
 */
public final class HerTokWellbeing {
    private static final String PREFS_WB = "hertok_wellbeing";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "HerTok-WellbeingIO");
        t.setDaemon(true);
        return t;
    });
    private static final long FLUSH_INTERVAL_MS = 20_000L;
    private static final Object LOCK = new Object();

    private static volatile SharedPreferences sPrefs;
    private static volatile long sLastTickMs = 0L;
    private static volatile long sSessionWatchMs = 0L;
    private static volatile long sSnoozeUntilMs = 0L;
    private static volatile String sLastCountedAid = "";
    private static volatile boolean sBreakDialogShowing = false;
    private static volatile String sCachedDayKey = "";
    private static volatile long sDayKeyExpireMs = 0L;
    private static long sPendingMs = 0L;
    private static int sPendingVideos = 0;
    private static String sPendingKey = "";
    private static long sLastFlushMs = 0L;

    public static final class DayStat {
        public final String dateKey;
        public final String shortLabel;
        public final int minutes;
        public final int videos;

        DayStat(String dateKey, String shortLabel, int minutes, int videos) {
            this.dateKey = dateKey;
            this.shortLabel = shortLabel;
            this.minutes = minutes;
            this.videos = videos;
        }
    }

    private HerTokWellbeing() {}

    private static SharedPreferences prefs(Context ctx) {
        if (sPrefs == null) {
            Context c = ctx != null ? ctx.getApplicationContext() : HerTokConfig.getAppContext();
            if (c != null) {
                synchronized (HerTokWellbeing.class) {
                    if (sPrefs == null) {
                        sPrefs = c.getSharedPreferences(PREFS_WB, Context.MODE_PRIVATE);
                    }
                }
            }
        }
        return sPrefs;
    }

    private static String todayKey() {
        long now = SystemClock.uptimeMillis();
        if (sCachedDayKey.isEmpty() || now >= sDayKeyExpireMs) {
            sCachedDayKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
            sDayKeyExpireMs = now + 30_000L;
        }
        return sCachedDayKey;
    }

    public static void onFeedResumed() {
        sLastTickMs = SystemClock.uptimeMillis();
    }

    public static void onFeedPaused() {
        long now = SystemClock.uptimeMillis();
        flushDelta(now);
        sLastTickMs = 0L;
        persistPending(true);
    }

    public static void onPlayerProgress(String aid) {
        long now = SystemClock.uptimeMillis();
        flushDelta(now);
        if (aid != null && !aid.isEmpty() && !aid.equals(sLastCountedAid)) {
            sLastCountedAid = aid;
            String tk = todayKey();
            synchronized (LOCK) {
                if (!tk.equals(sPendingKey)) {
                    persistPendingLocked();
                    sPendingKey = tk;
                }
                sPendingVideos++;
            }
        }
        persistPending(false);
        maybeShowBreakReminder(now);
    }

    private static void flushDelta(long now) {
        long prev = sLastTickMs;
        sLastTickMs = now;
        if (prev <= 0L) return;
        long delta = now - prev;
        if (delta <= 0L || delta > 8000L) return;

        sSessionWatchMs += delta;
        String tk = todayKey();
        synchronized (LOCK) {
            if (!tk.equals(sPendingKey)) {
                persistPendingLocked();
                sPendingKey = tk;
            }
            sPendingMs += delta;
        }
    }

    private static void persistPending(boolean force) {
        long now = SystemClock.uptimeMillis();
        synchronized (LOCK) {
            if (sPendingMs <= 0L && sPendingVideos <= 0) return;
            if (!force && now - sLastFlushMs < FLUSH_INTERVAL_MS) return;
            sLastFlushMs = now;
            persistPendingLocked();
        }
    }

    private static void persistPendingLocked() {
        final long addMs = sPendingMs;
        final int addVids = sPendingVideos;
        final String dayKey = sPendingKey.isEmpty() ? todayKey() : sPendingKey;
        if (addMs <= 0L && addVids <= 0) return;
        sPendingMs = 0L;
        sPendingVideos = 0;

        final SharedPreferences p = prefs(null);
        if (p == null) return;
        // Commit on background executor so Activity.onPause()/onStop() never stalls in QueuedWork.waitToFinish()
        IO_EXEC.execute(() -> {
            try {
                SharedPreferences.Editor ed = p.edit();
                if (addMs > 0L) ed.putLong("ms_" + dayKey, p.getLong("ms_" + dayKey, 0L) + addMs);
                if (addVids > 0) ed.putInt("v_" + dayKey, p.getInt("v_" + dayKey, 0) + addVids);
                ed.commit();
            } catch (Throwable ignored) {
            }
        });
    }

    private static void maybeShowBreakReminder(long now) {
        int limitMin = HerTokConfig.getBreakReminderMinutes();
        if (limitMin <= 0 || sBreakDialogShowing) return;
        if (now < sSnoozeUntilMs) return;
        long thresholdMs = limitMin * 60_000L;
        if (sSessionWatchMs < thresholdMs) return;

        final Activity act = HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing()) return;
        String cls = act.getClass().getName();
        if (!cls.contains("MainActivity") && !cls.contains("DetailActivity") && !cls.contains("Aweme")) return;

        sBreakDialogShowing = true;
        final int mins = Math.max(1, (int) (sSessionWatchMs / 60_000L));
        MAIN.post(() -> {
            try {
                if (act.isFinishing()) {
                    sBreakDialogShowing = false;
                    return;
                }
                HerTokTheme theme = HerTokTheme.resolve(act);
                HerMaxSheet.showMessageDialog(
                        act,
                        theme,
                        HerLang.tr("Цифровое благополучие", "Digital Wellbeing"),
                        HerLang.trFmt(
                                "Непрерывный просмотр уже %d мин (за сегодня: %d мин · %d видео).\n\nСделать короткий перерыв?",
                                "Continuous watching for %d min (today: %d min · %d videos).\n\nTake a short break?",
                                mins, getTodayMinutes(act), getTodayVideos(act)),
                        HerLang.tr("Сбросить таймер", "Reset timer"), () -> {
                            sSessionWatchMs = 0L;
                            sSnoozeUntilMs = 0L;
                            sBreakDialogShowing = false;
                        },
                        HerLang.tr("Ещё 10 мин", "Snooze 10 min"), () -> {
                            sSnoozeUntilMs = SystemClock.uptimeMillis() + 10 * 60_000L;
                            sBreakDialogShowing = false;
                        });
            } catch (Throwable ignored) {
                sBreakDialogShowing = false;
            }
        });
    }

    public static int getTodayMinutes(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String tk = todayKey();
        long stored = p != null ? p.getLong("ms_" + tk, 0L) : 0L;
        long pending;
        synchronized (LOCK) {
            pending = tk.equals(sPendingKey) ? sPendingMs : 0L;
        }
        return (int) ((stored + pending) / 60_000L);
    }

    public static int getTodayVideos(Context ctx) {
        SharedPreferences p = prefs(ctx);
        String tk = todayKey();
        int stored = p != null ? p.getInt("v_" + tk, 0) : 0;
        int pending;
        synchronized (LOCK) {
            pending = tk.equals(sPendingKey) ? sPendingVideos : 0;
        }
        return stored + pending;
    }

    public static void resetTodayStats(Context ctx) {
        String k = todayKey();
        synchronized (LOCK) {
            if (k.equals(sPendingKey)) {
                sPendingMs = 0L;
                sPendingVideos = 0;
            }
        }
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            IO_EXEC.execute(() -> {
                try {
                    p.edit().remove("ms_" + k).remove("v_" + k).commit();
                } catch (Throwable ignored) {
                }
            });
        }
        sSessionWatchMs = 0L;
        sSnoozeUntilMs = 0L;
    }

    public static List<DayStat> getLast7Days(Context ctx) {
        List<DayStat> out = new ArrayList<>(7);
        SharedPreferences p = prefs(ctx);
        String tk = todayKey();
        long addMs;
        int addVids;
        synchronized (LOCK) {
            addMs = tk.equals(sPendingKey) ? sPendingMs : 0L;
            addVids = tk.equals(sPendingKey) ? sPendingVideos : 0;
        }
        SimpleDateFormat fmtKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat fmtLbl = new SimpleDateFormat("EE", HerLang.isEn() ? Locale.US : new Locale("ru"));
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -6);
        for (int i = 0; i < 7; i++) {
            String key = fmtKey.format(cal.getTime());
            String lbl = fmtLbl.format(cal.getTime());
            if (lbl.length() > 2) lbl = lbl.substring(0, 2);
            lbl = lbl.toUpperCase(Locale.ROOT);
            long ms = p != null ? p.getLong("ms_" + key, 0L) : 0L;
            int vids = p != null ? p.getInt("v_" + key, 0) : 0;
            if (tk.equals(key)) {
                ms += addMs;
                vids += addVids;
            }
            out.add(new DayStat(key, lbl, (int) (ms / 60_000L), vids));
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    public static String formatMinutesLabel(int mins) {
        if (mins < 60) return mins + HerLang.tr(" мин", " min");
        int h = mins / 60;
        int m = mins % 60;
        return m == 0
                ? (h + HerLang.tr(" ч", " h"))
                : (h + HerLang.tr(" ч ", " h ") + m + HerLang.tr(" мин", " min"));
    }
}
