/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import java.util.List;
import xyz.dlz10.hertok.api.HerModule;

/**
 * High-speed event dispatcher with automatic fault isolation (circuit breaker).
 * Hot paths check volatile counters before touching any arrays so inactive hooks cost ~0 ns.
 */
public final class HerPluginBus {
    private static volatile HerPluginManager.LoadedPlugin[] sActive = new HerPluginManager.LoadedPlugin[0];

    private HerPluginBus() {}

    static void updateActiveSnapshot(List<HerPluginManager.LoadedPlugin> active) {
        if (active == null || active.isEmpty()) {
            sActive = new HerPluginManager.LoadedPlugin[0];
        } else {
            sActive = active.toArray(new HerPluginManager.LoadedPlugin[0]);
        }
    }

    public static boolean hasActivePlugins() {
        return sActive.length > 0;
    }

    public static void dispatchActivityCreated(Activity act, String screenName) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onActivityCreated(act, screenName);
            } catch (Throwable t) {
                p.tripFault("onActivityCreated", t);
            }
        }
    }

    public static void dispatchActivityResumed(Activity act, String screenName) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onActivityResumed(act, screenName);
            } catch (Throwable t) {
                p.tripFault("onActivityResumed", t);
            }
        }
    }

    public static void dispatchActivityPaused(Activity act, String screenName) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onActivityPaused(act, screenName);
            } catch (Throwable t) {
                p.tripFault("onActivityPaused", t);
            }
        }
    }

    @SuppressWarnings("rawtypes")
    public static List dispatchFeedPage(List items) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0 || items == null) return items;
        List cur = items;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                List next = p.instance.onFeedPage(cur);
                if (next != null) cur = next;
            } catch (Throwable t) {
                p.tripFault("onFeedPage", t);
            }
        }
        return cur;
    }

    public static Object dispatchFlag(String key) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0 || key == null) return null;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                Object val = p.instance.onFlagResolve(key);
                if (val != null) return val;
            } catch (Throwable t) {
                p.tripFault("onFlagResolve", t);
            }
        }
        return null;
    }

    public static int dispatchColor(int argb) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0) return argb;
        int cur = argb;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                cur = p.instance.onColorRemap(cur);
            } catch (Throwable t) {
                p.tripFault("onColorRemap", t);
            }
        }
        return cur;
    }

    public static String dispatchRegion(String key, String currentValue) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0) return currentValue;
        String cur = currentValue;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                String next = p.instance.onRegionQuery(key, cur);
                if (next != null) cur = next;
            } catch (Throwable t) {
                p.tripFault("onRegionQuery", t);
            }
        }
        return cur;
    }

    public static CharSequence dispatchText(CharSequence text) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0 || text == null) return text;
        CharSequence cur = text;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                CharSequence next = p.instance.onTextFormat(cur);
                if (next != null) cur = next;
            } catch (Throwable t) {
                p.tripFault("onTextFormat", t);
            }
        }
        return cur;
    }

    public static String dispatchUserName(String uid, String name) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        if (list.length == 0 || name == null) return name;
        String cur = name;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                String next = p.instance.onUserNameFormat(uid, cur);
                if (next != null) cur = next;
            } catch (Throwable t) {
                p.tripFault("onUserNameFormat", t);
            }
        }
        return cur;
    }

    public static void dispatchMessageRecalled(String convId, String sender, String preview) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onMessageRecalled(convId, sender, preview);
            } catch (Throwable t) {
                p.tripFault("onMessageRecalled", t);
            }
        }
    }

    public static void dispatchAccountChanged(String uid) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onAccountChanged(uid);
            } catch (Throwable t) {
                p.tripFault("onAccountChanged", t);
            }
        }
    }

    public static void dispatchDownloadEvent(String awemeId, String url, boolean isPhoto) {
        HerPluginManager.LoadedPlugin[] list = sActive;
        for (int i = 0; i < list.length; i++) {
            HerPluginManager.LoadedPlugin p = list[i];
            if (!p.isRunning()) continue;
            try {
                p.instance.onDownloadEvent(awemeId, url, isPhoto);
            } catch (Throwable t) {
                p.tripFault("onDownloadEvent", t);
            }
        }
    }

    public static void notifySettingChanged(HerModule mod, String key) {
        if (mod == null || key == null) return;
        try {
            mod.onSettingChanged(key);
        } catch (Throwable t) {
            HerPluginLog.error("settings", "onSettingChanged(" + key + ")", t);
        }
    }
}
