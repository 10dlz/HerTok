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
 * Startup ContentProvider wiring HerTokConfig, high-refresh-rate window unlock,
 * persistent Liquid Glass navigation bar attachment, and native Compose Settings entry
 * (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokProvider extends ContentProvider {
    private static final AtomicBoolean CALLBACKS_REGISTERED = new AtomicBoolean(false);
    private static volatile WeakReference<Activity> sTopActivity = new WeakReference<>(null);

    @Override
    public boolean onCreate() {
        Context ctx = getContext();
        if (ctx != null) {
            HerTokConfig.init(ctx);
            HerTokBadges.initAndStartAutoSync(ctx);
            Context app = ctx.getApplicationContext();
            if (app instanceof Application && CALLBACKS_REGISTERED.compareAndSet(false, true)) {
                registerLifecycleHooks((Application) app);
            }
        }
        return true;
    }

    public static Activity getTopActivity() {
        Activity a = sTopActivity.get();
        if (a != null && (a.isFinishing() || a.isDestroyed())) return null;
        return a;
    }

    private static void registerLifecycleHooks(Application app) {
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                HerTokConfig.init(activity);
                if (activity == null) return;
                String cls = activity.getClass().getName();
                if ("com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity".equals(cls)
                        || cls.endsWith(".SettingContainerActivity")) {
                    HerSettingsCell.newScreen();
                }
            }

            @Override
            public void onActivityStarted(Activity activity) {}

            @Override
            public void onActivityResumed(Activity activity) {
                if (activity == null) return;
                sTopActivity = new WeakReference<>(activity);
                String cls = activity.getClass().getName();
                if (HerTokStudioActivity.class.getName().equals(cls)) {
                    return;
                }
                HerTokPlayer.applyDisplayRate(activity);
                HerNightFilter.applyToActivity(activity);
                HerTokAccent.applySystemBars(activity);
                HerTokBadges.syncIfDue();
                HerGlassEngine.applyTotalGlass(activity);
                HerFeedGestures.onActivityResumed(activity);
                HerTokStreaks.onActivityResumed(activity);
                if ("com.ss.android.ugc.aweme.setting.ui.SettingContainerActivity".equals(cls)
                        || cls.endsWith(".SettingContainerActivity")) {
                    if (!HerSettingsCell.isNativeRowDrawn()) {
                        HerTokEntryRow.attachIfEnabled(activity);
                    }
                } else {
                    HerNavStyler.attachToMainActivity(activity);
                }
            }

            @Override
            public void onActivityPaused(Activity activity) {}

            @Override
            public void onActivityStopped(Activity activity) {}

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}

            @Override
            public void onActivityDestroyed(Activity activity) {
                if (sTopActivity.get() == activity) {
                    sTopActivity = new WeakReference<>(null);
                }
            }
        });
    }

    @Override
    public Cursor query(Uri u, String[] p, String s, String[] sa, String so) {
        return null;
    }

    @Override
    public String getType(Uri u) {
        return null;
    }

    @Override
    public Uri insert(Uri u, ContentValues cv) {
        return null;
    }

    @Override
    public int delete(Uri u, String s, String[] sa) {
        return 0;
    }

    @Override
    public int update(Uri u, ContentValues cv, String s, String[] sa) {
        return 0;
    }
}
