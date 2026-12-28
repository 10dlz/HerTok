/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * OS-level AlarmManager receiver for scheduled Auto-Streak delivery.
 * Wakes cleanly at the user's chosen HH:MM (with optional natural jitter),
 * delivers due streaks via TikTok 48.0.3's IM SDK, re-arms the next occurrence,
 * and posts a quiet status notification when enabled.
 */
public final class HerStreakAlarmReceiver extends BroadcastReceiver {
    public static final String ACTION_RUN_STREAKS = "xyz.dlz10.hertok.ACTION_RUN_SCHEDULED_STREAKS";
    private static final String CHANNEL_ID = "hertok_streaks_sched";
    private static final int NOTIF_ID = 24019;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        HerTokConfig.init(appCtx);

        String action = intent != null ? intent.getAction() : "";
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            HerTokStreaks.syncScheduleAlarm(appCtx);
            return;
        }

        if (!ACTION_RUN_STREAKS.equals(action) && action != null && !action.isEmpty()) {
            return;
        }
        if (!HerTokConfig.isStreakSchedEnabled()) {
            HerTokStreaks.cancelScheduledAlarm(appCtx);
            return;
        }

        final PendingResult pending = goAsync();
        Thread worker = new Thread(() -> {
            try {
                String summary = HerTokStreaks.runScheduledSendBlocking(appCtx);
                if (HerTokConfig.isStreakSchedNotify() && summary != null && !summary.isEmpty()) {
                    postQuietNotification(appCtx, summary);
                }
            } catch (Throwable ignored) {
            } finally {
                try {
                    HerTokStreaks.syncScheduleAlarm(appCtx);
                } catch (Throwable ignored) {
                }
                if (pending != null) {
                    try {
                        pending.finish();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "HerTok-StreakAlarm");
        worker.setDaemon(true);
        worker.start();
    }

    static void postQuietNotification(Context ctx, String body) {
        if (ctx == null || body == null || body.isEmpty()) return;
        try {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, HerLang.tr("Авто-огоньки HerTok", "HerTok Auto-Streaks"), NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription(HerLang.tr("Отчёты об автоматической отправке огоньков по расписанию",
                        "Reports for scheduled Auto-Streak deliveries"));
                nm.createNotificationChannel(ch);
            }
            Notification.Builder b = (Build.VERSION.SDK_INT >= 26)
                    ? new Notification.Builder(ctx, CHANNEL_ID)
                    : new Notification.Builder(ctx);
            int smallIcon = ctx.getApplicationInfo() != null ? ctx.getApplicationInfo().icon : 0;
            if (smallIcon == 0) smallIcon = android.R.drawable.ic_dialog_info;
            Notification n = b.setSmallIcon(smallIcon)
                    .setContentTitle(HerLang.tr("HerTok · Авто-огоньки", "HerTok · Auto-Streaks"))
                    .setContentText(body)
                    .setAutoCancel(true)
                    .build();
            nm.notify(NOTIF_ID, n);
        } catch (Throwable ignored) {
        }
    }
}
