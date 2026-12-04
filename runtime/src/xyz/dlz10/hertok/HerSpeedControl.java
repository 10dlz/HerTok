/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.os.SystemClock;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * Playback speed controller supporting custom hold-to-speed multipliers
 * (1.5x..4.0x via EdgeSpeedupAssem), default feed speed, and percentage/relative seeking.
 */
public final class HerSpeedControl {
    private static volatile String sLastAppliedAid = "";
    private static volatile long sLastApplyAtMs = 0L;
    private static volatile WeakReference<Object> sLatestController = new WeakReference<>(null);
    private static volatile long sLatestPosMs = 0L;
    private static volatile long sLatestDurMs = 0L;
    private static volatile Method sGetPlayerMgrMethod;
    private static volatile Method sSetSpeedMethod;
    private static volatile Method sSeekMethod;

    private HerSpeedControl() {}

    /** Transforms TikTok's hold-to-speed value (typically 2.0f) into user's configured speed. */
    public static float resolveHoldSpeed(float nativeSpeed) {
        if (nativeSpeed <= 1.05f) return nativeSpeed;
        float configured = HerTokConfig.getHoldSpeed();
        if (configured < 1.1f || configured > 5.0f) return nativeSpeed;
        // Scale proportionally relative to TikTok's default 2.0x hold gesture
        return nativeSpeed * (configured / 2.0f);
    }

    public static void onProgress(Object playerController, String aid, long posMs, long durMs) {
        if (playerController != null) {
            sLatestController = new WeakReference<>(playerController);
            if (posMs >= 0L) sLatestPosMs = posMs;
            if (durMs > 0L) sLatestDurMs = durMs;
        }
        float target = HerTokConfig.getDefaultSpeed();
        if (Math.abs(target - 1.0f) < 0.02f || playerController == null || aid == null || aid.isEmpty()) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (aid.equals(sLastAppliedAid) && (now - sLastApplyAtMs) < 1500L) {
            return;
        }
        sLastAppliedAid = aid;
        sLastApplyAtMs = now;
        setSpeed(playerController, target);
    }

    public static boolean seekRelativeSeconds(int deltaSec) {
        Object ctrl = sLatestController.get();
        long dur = sLatestDurMs;
        if (ctrl == null || dur <= 0L) return false;
        long targetMs = Math.max(0L, Math.min(dur - 400L, sLatestPosMs + deltaSec * 1000L));
        float pct = (targetMs * 100f) / (float) dur;
        if (seekToPercent(ctrl, pct)) {
            sLatestPosMs = targetMs;
            return true;
        }
        return false;
    }

    public static boolean setCurrentSpeed(float speed) {
        Object ctrl = sLatestController.get();
        if (ctrl == null) return false;
        setSpeed(ctrl, speed);
        return true;
    }

    public static void setSpeed(Object playerController, float speed) {
        if (playerController == null) return;
        try {
            Object pm = getPlayerManager(playerController);
            if (pm == null) return;
            Method m = sSetSpeedMethod;
            if (m == null || !m.getDeclaringClass().isInstance(pm)) {
                m = resolveFloatMethod(pm.getClass(), "LIZ", "LJJIJL", "setSpeed");
                sSetSpeedMethod = m;
            }
            if (m != null) {
                m.invoke(pm, speed);
            }
        } catch (Throwable ignored) {
        }
    }

    private static Method resolveFloatMethod(Class<?> cls, String... names) {
        for (String n : names) {
            try {
                Method m = cls.getMethod(n, float.class);
                if (m.getReturnType() == Void.TYPE) return m;
            } catch (Throwable ignored) {
            }
        }
        return null;
    }

    public static boolean seekToPercent(Object playerController, float percent) {
        if (playerController == null) return false;
        try {
            Object pm = getPlayerManager(playerController);
            if (pm == null) return false;
            Method m = sSeekMethod;
            if (m == null || !m.getDeclaringClass().isInstance(pm)) {
                m = pm.getClass().getMethod("seek", float.class);
                sSeekMethod = m;
            }
            float clamped = Math.max(0f, Math.min(99.5f, percent));
            m.invoke(pm, clamped);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    static Object getPlayerManager(Object playerController) {
        try {
            Method m = sGetPlayerMgrMethod;
            if (m == null) {
                m = playerController.getClass().getMethod("getPlayerManager");
                sGetPlayerMgrMethod = m;
            }
            return m.invoke(playerController);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
