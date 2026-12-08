/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Application;
import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import java.lang.ref.WeakReference;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Автоматическая инициализация модулей HerTok при старте процесса и синхронизация
 * UI/жестов/огоньков/темы при переключении экранов приложения.
 */
public final class HerTokProvider extends ContentProvider implements Application.ActivityLifecycleCallbacks {
    private static final String SETTINGS_ACT = "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity";
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static volatile WeakReference<Activity> sCurrentActivity = new WeakReference<>(null);

    @Override
    public boolean onCreate() {
        Context ctx = getContext();
        if (ctx != null && INITIALIZED.compareAndSet(false, true)) {
            HerTokConfig.init(ctx);
            HerTokBadges.initAndStartAutoSync(ctx);
            HerTokStreaks.syncScheduleAlarm(ctx);
            Context app = ctx.getApplicationContext();
            if (app instanceof Application) {
                ((Application) app).registerActivityLifecycleCallbacks(this);
            }
        }
        return true;
    }

    public static Activity getTopActivity() {
        Activity act = sCurrentActivity.get();
        return (act != null && !act.isFinishing() && !act.isDestroyed()) ? act : null;
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        if (activity != null) {
            HerTokConfig.init(activity);
            if (HerGlassEngine.isLiveActivityName(activity.getClass().getName())) {
                HerGlassEngine.setLiveScreen(true);
            }
        }
    }

    @Override
    public void onActivityResumed(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        sCurrentActivity = new WeakReference<>(activity);
        HerCatPlayground.onActivityResumed(activity);
        String screenName = activity.getClass().getName();
        if (HerTokStudioActivity.class.getName().equals(screenName)) return;

        boolean isLive = HerGlassEngine.isLiveActivityName(screenName);
        HerGlassEngine.setLiveScreen(isLive);

        if (screenName.contains("MainActivity") || screenName.contains("SplashActivity")) {
            HerTokPlayer.applyMuteOnLaunchOnce(activity);
        }
        HerTokPlayer.applyDisplayRate(activity);
        HerNightFilter.applyToActivity(activity);
        HerTokAccent.applySystemBars(activity);
        HerTokBadges.syncIfDue();
        if (!isLive) {
            HerTokAccent.applyActivityAccentDebounced(activity);
            HerGlassEngine.applyTotalGlass(activity);
        }
        HerFeedGestures.onActivityResumed(activity);
        HerTokStreaks.onActivityResumed(activity);
        if (!isLive && (screenName.contains("MainActivity") || screenName.contains("DetailActivity") || screenName.contains("Aweme"))) {
            HerTokWellbeing.onFeedResumed();
        }

        if (SETTINGS_ACT.equals(screenName) || screenName.endsWith(".SettingContainerActivity")) {
            HerTokEntryRow.attachIfEnabled(activity);
        } else if (!isLive && (screenName.contains("MainActivity") || screenName.contains("SplashActivity"))) {
            HerNavStyler.attachToMainActivity(activity);
        }
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        HerCatPlayground.onActivityDestroyed(activity);
        if (sCurrentActivity.get() == activity) {
            sCurrentActivity.clear();
        }
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (activity != null) {
            HerGlassEngine.setLiveScreen(HerGlassEngine.isLiveActivityName(activity.getClass().getName()));
        }
    }

    @Override
    public void onActivityPaused(Activity activity) {
        if (activity != null) {
            HerCatPlayground.onActivityPaused(activity);
            String screenName = activity.getClass().getName();
            boolean isLive = HerGlassEngine.isLiveActivityName(screenName);
            HerGlassEngine.onActivityTransition(isLive);
            HerNavStyler.onActivityPaused(activity);
            if (!isLive && (screenName.contains("MainActivity") || screenName.contains("DetailActivity") || screenName.contains("Aweme"))) {
                HerTokWellbeing.onFeedPaused();
            }
        }
    }
    @Override public void onActivityStopped(Activity activity) {}
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}

    @Override public Cursor query(Uri u, String[] p, String s, String[] sa, String so) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues cv) { return null; }
    @Override public int delete(Uri u, String s, String[] sa) { return 0; }
    @Override public int update(Uri u, ContentValues cv, String s, String[] sa) { return 0; }
}
