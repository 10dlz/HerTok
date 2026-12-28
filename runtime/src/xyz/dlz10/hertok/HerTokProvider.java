/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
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
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import xyz.dlz10.hertok.plugins.HerPluginBus;
import xyz.dlz10.hertok.plugins.HerPluginManager;

/**
 * Process-startup initializer for HerTok v3.2.1:
 * boots HerTokConfig, HerPluginManager (clean-room plugins), badges, streaks,
 * auth-screen safe login guard, and Activity lifecycle dispatch.
 */
public final class HerTokProvider extends ContentProvider implements Application.ActivityLifecycleCallbacks {
    private static final String SETTINGS_ACT = "com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity";
    private static final AtomicBoolean INITIALIZED = new AtomicBoolean(false);
    private static volatile WeakReference<Activity> sCurrentActivity = new WeakReference<>(null);
    private static volatile boolean sOnAuthScreen = false;

    @Override
    public boolean onCreate() {
        Context ctx = getContext();
        if (ctx != null && INITIALIZED.compareAndSet(false, true)) {
            HerLog.installUncaughtHandler(ctx);
            HerTokConfig.init(ctx);
            HerPluginManager.boot(ctx);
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

    /** True while an account login / signup / verification Activity is in the foreground. */
    public static boolean isOnAuthScreen() {
        return sOnAuthScreen;
    }

    private static boolean isAuthActivityName(String clsName) {
        if (clsName == null) return false;
        String low = clsName.toLowerCase(Locale.ROOT);
        return low.contains("login") || low.contains("signup") || low.contains("authorize")
                || low.contains("account.login") || low.contains("passkey")
                || low.contains("onetap") || low.contains("bindphone")
                || low.contains("twostep") || low.contains("emailverify");
    }

    @Override
    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
        if (activity != null) {
            HerTokConfig.init(activity);
            String cls = activity.getClass().getName();
            if (isAuthActivityName(cls)) sOnAuthScreen = true;
            if (HerGlassEngine.isLiveActivityName(cls)) {
                HerGlassEngine.setLiveScreen(true);
            }
            HerPluginBus.dispatchActivityCreated(activity, cls);
        }
    }

    @Override
    public void onActivityResumed(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        sCurrentActivity = new WeakReference<>(activity);
        String screenName = activity.getClass().getName();
        sOnAuthScreen = isAuthActivityName(screenName);

        HerPluginBus.dispatchActivityResumed(activity, screenName);
        HerCatPlayground.onActivityResumed(activity);

        if (HerTokStudioActivity.class.getName().equals(screenName)
                || screenName.startsWith("xyz.dlz10.hertok.plugins.")) {
            return;
        }

        boolean isLive = HerGlassEngine.isLiveActivityName(screenName);
        HerGlassEngine.setLiveScreen(isLive);

        if (screenName.contains("MainActivity") || screenName.contains("SplashActivity")) {
            HerTokPlayer.applyMuteOnLaunchOnce(activity);
        }
        HerTokPlayer.applyDisplayRate(activity);
        HerNightFilter.applyToActivity(activity);
        HerTokAccent.applySystemBars(activity);
        HerTokBadges.syncIfDue();
        if (!isLive && !sOnAuthScreen) {
            HerTokAccent.applyActivityAccentDebounced(activity);
            HerGlassEngine.applyTotalGlass(activity);
        }
        HerFeedGestures.onActivityResumed(activity);
        HerTokStreaks.onActivityResumed(activity);
        HerDmFeed.onActivityResumed(activity);
        HerMusicHub.onActivityResumed(activity);
        if (!isLive && (screenName.contains("MainActivity") || screenName.contains("DetailActivity") || screenName.contains("Aweme"))) {
            HerTokWellbeing.onFeedResumed();
        }

        if (SETTINGS_ACT.equals(screenName) || screenName.endsWith(".SettingContainerActivity")) {
            HerTokEntryRow.attachIfEnabled(activity);
        } else if (!isLive && (screenName.contains("MainActivity") || screenName.contains("SplashActivity"))) {
            HerNavStyler.attachToMainActivity(activity);
            HerTopBarStyler.onActivityResumed(activity);
            if (!sOnAuthScreen) {
                HerTokUpdater.maybeCheckAndPromptOnStartup(activity);
            }
        }
    }

    @Override
    public void onActivityDestroyed(Activity activity) {
        HerCatPlayground.onActivityDestroyed(activity);
        HerGlassEngine.unregisterPrimaryHost(activity);
        if (sCurrentActivity.get() == activity) {
            sCurrentActivity.clear();
        }
    }

    @Override
    public void onActivityStarted(Activity activity) {
        if (activity != null) {
            String cls = activity.getClass().getName();
            if (isAuthActivityName(cls)) sOnAuthScreen = true;
            HerGlassEngine.setLiveScreen(HerGlassEngine.isLiveActivityName(cls));
            HerBackgroundAudio.onActivityStarted(activity);
        }
    }

    @Override
    public void onActivityPaused(Activity activity) {
        if (activity != null) {
            String screenName = activity.getClass().getName();
            HerPluginBus.dispatchActivityPaused(activity, screenName);
            HerCatPlayground.onActivityPaused(activity);
            HerBackgroundAudio.onActivityPaused(activity);
            boolean isLive = HerGlassEngine.isLiveActivityName(screenName);
            HerGlassEngine.onActivityTransition(isLive);
            HerNavStyler.onActivityPaused(activity);
            if (!isLive && (screenName.contains("MainActivity") || screenName.contains("DetailActivity") || screenName.contains("Aweme"))) {
                HerTokWellbeing.onFeedPaused();
            }
        }
    }

    @Override
    public void onActivityStopped(Activity activity) {
        if (activity != null) {
            HerBackgroundAudio.onActivityStopped(activity);
        }
    }
    @Override public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}

    @Override public Cursor query(Uri u, String[] p, String s, String[] sa, String so) { return null; }
    @Override public String getType(Uri u) { return null; }
    @Override public Uri insert(Uri u, ContentValues cv) { return null; }
    @Override public int delete(Uri u, String s, String[] sa) { return 0; }
    @Override public int update(Uri u, ContentValues cv, String s, String[] sa) { return 0; }
}
