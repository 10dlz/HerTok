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

/**
 * Local Digital Wellbeing tracker (today watch time, video count, 7-day history,
 * and optional gentle break reminder dialog — zero cloud telemetry).
 */
public final class HerTokWellbeing {
    private static final String PREFS_WB = "hertok_wellbeing";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static volatile SharedPreferences sPrefs;
    private static volatile long sLastTickMs = 0L;
    private static volatile long sSessionWatchMs = 0L;
    private static volatile long sSnoozeUntilMs = 0L;
    private static volatile String sLastCountedAid = "";
    private static volatile boolean sBreakDialogShowing = false;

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
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
    }

    public static void onFeedResumed() {
        sLastTickMs = SystemClock.uptimeMillis();
    }

    public static void onFeedPaused() {
        flushDelta(SystemClock.uptimeMillis());
        sLastTickMs = 0L;
    }

    public static void onPlayerProgress(String aid) {
        long now = SystemClock.uptimeMillis();
        flushDelta(now);
        if (aid != null && !aid.isEmpty() && !aid.equals(sLastCountedAid)) {
            sLastCountedAid = aid;
            SharedPreferences p = prefs(null);
            if (p != null) {
                String k = "v_" + todayKey();
                p.edit().putInt(k, p.getInt(k, 0) + 1).apply();
            }
        }
        maybeShowBreakReminder(now);
    }

    private static void flushDelta(long now) {
        long prev = sLastTickMs;
        sLastTickMs = now;
        if (prev <= 0L) return;
        long delta = now - prev;
        if (delta <= 0L || delta > 8000L) return;

        sSessionWatchMs += delta;
        SharedPreferences p = prefs(null);
        if (p != null) {
            String k = "ms_" + todayKey();
            p.edit().putLong(k, p.getLong(k, 0L) + delta).apply();
        }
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
                        "Цифровое благополучие",
                        "Непрерывный просмотр уже " + mins + " мин (за сегодня: " + getTodayMinutes(act) + " мин · "
                                + getTodayVideos(act) + " видео).\n\nСделать короткий перерыв?",
                        "Сбросить таймер", () -> {
                            sSessionWatchMs = 0L;
                            sSnoozeUntilMs = 0L;
                            sBreakDialogShowing = false;
                        },
                        "Ещё 10 мин", () -> {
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
        if (p == null) return 0;
        long ms = p.getLong("ms_" + todayKey(), 0L);
        return (int) (ms / 60_000L);
    }

    public static int getTodayVideos(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p == null) return 0;
        return p.getInt("v_" + todayKey(), 0);
    }

    public static void resetTodayStats(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p != null) {
            String k = todayKey();
            p.edit().remove("ms_" + k).remove("v_" + k).apply();
        }
        sSessionWatchMs = 0L;
        sSnoozeUntilMs = 0L;
    }

    public static List<DayStat> getLast7Days(Context ctx) {
        List<DayStat> out = new ArrayList<>(7);
        SharedPreferences p = prefs(ctx);
        SimpleDateFormat fmtKey = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        SimpleDateFormat fmtLbl = new SimpleDateFormat("EE", new Locale("ru"));
        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_YEAR, -6);
        for (int i = 0; i < 7; i++) {
            String key = fmtKey.format(cal.getTime());
            String lbl = fmtLbl.format(cal.getTime());
            if (lbl.length() > 2) lbl = lbl.substring(0, 2);
            lbl = lbl.toUpperCase(Locale.ROOT);
            int mins = p != null ? (int) (p.getLong("ms_" + key, 0L) / 60_000L) : 0;
            int vids = p != null ? p.getInt("v_" + key, 0) : 0;
            out.add(new DayStat(key, lbl, mins, vids));
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return out;
    }

    public static String formatMinutesLabel(int mins) {
        if (mins < 60) return mins + " мин";
        int h = mins / 60;
        int m = mins % 60;
        return m == 0 ? (h + " ч") : (h + " ч " + m + " мин");
    }
}
