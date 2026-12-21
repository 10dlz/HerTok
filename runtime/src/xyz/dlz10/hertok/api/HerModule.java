/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.api;

import android.app.Activity;
import java.util.Collections;
import java.util.List;

/**
 * Base class for native compiled (.htp) and built-in HerTok plugins.
 * Subclasses must provide a public no-arg constructor and override only the hooks they need.
 * All hooks have safe no-op defaults so forward API additions remain binary compatible.
 */
public abstract class HerModule {
    public static final int API = HerHostApi.API_VERSION;

    private HerHostApi host;

    /** Internal binding called by HerPluginManager before onBoot. */
    public final void attachHost(HerHostApi api) {
        this.host = api;
    }

    /** Access the host services bound to this module. */
    public final HerHostApi host() {
        return host;
    }

    /** Called once when the module is started (either at app boot or when toggled on). */
    public void onBoot(HerHostApi api) {}

    /** Called immediately when the user switches this module off or uninstalls it. */
    public void onShutdown() {}

    /** Called when any TikTok Activity is created. */
    public void onActivityCreated(Activity activity, String screenName) {}

    /** Called when any TikTok Activity resumes to the foreground. Keep lightweight. */
    public void onActivityResumed(Activity activity, String screenName) {}

    /** Called when any TikTok Activity leaves the foreground. */
    public void onActivityPaused(Activity activity, String screenName) {}

    /**
     * Called on each feed page before UI binding.
     * Return the input list unchanged or a filtered copy.
     */
    @SuppressWarnings("rawtypes")
    public List onFeedPage(List items) {
        return items;
    }

    /**
     * Called when TikTok queries an A/B flag or SettingsManager key.
     * Return null to leave untouched, or a Boolean/Integer/Long/Float/String override.
     */
    public Object onFlagResolve(String key) {
        return null;
    }

    /**
     * Hot-path color hook. Return the input ARGB unchanged when not modifying.
     * Avoid allocations, I/O, or logging inside this hook.
     */
    public int onColorRemap(int argb) {
        return argb;
    }

    /**
     * Region / telephony hook.
     * Keys: sim_country, network_country, sim_operator, network_operator,
     * sim_operator_name, network_operator_name.
     */
    public String onRegionQuery(String key, String currentValue) {
        return currentValue;
    }

    /** Called when a TextView/TuxTextView is about to render text. */
    public CharSequence onTextFormat(CharSequence text) {
        return text;
    }

    /** Called when a username/nickname is resolved for display. */
    public String onUserNameFormat(String uid, String displayName) {
        return displayName;
    }

    /** Called whenever a recalled/deleted DM message is intercepted by HerTokGhost. */
    public void onMessageRecalled(String convId, String sender, String preview) {}

    /** Called when the active TikTok account changes (null or empty means signed out). */
    public void onAccountChanged(String uid) {}

    /** Called whenever a download starts via HerTokDownloader. */
    public void onDownloadEvent(String awemeId, String url, boolean isPhoto) {}

    /** Called when a user modifies one of this module's declarative settings in Studio. */
    public void onSettingChanged(String key) {}

    /** Declare structured settings rendered automatically by Studio. */
    public List<HerSettingSpec> describeSettings() {
        return Collections.emptyList();
    }

    /**
     * Optional custom settings UI entry point.
     * Return true if the module opened its own dialog/sheet; false to use describeSettings().
     */
    public boolean onOpenCustomSettings(Activity activity) {
        return false;
    }
}
