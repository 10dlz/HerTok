/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.os.SystemClock;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.Video;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * Playback speed controller supporting custom hold-to-speed multipliers
 * (1.5x..4.0x via EdgeSpeedupAssem), default feed speed, and percentage/relative seeking.
 */
public final class HerSpeedControl {
    private static volatile String sLastAppliedAid = "";
    private static volatile long sLastApplyAtMs = 0L;
    private static volatile String sActiveAid = "";
    private static volatile String sOverrideAid = "";
    private static volatile float sOverrideSpeed = -1f;
    private static volatile WeakReference<Object> sLatestController = new WeakReference<>(null);
    private static volatile long sLatestPosMs = 0L;
    private static volatile long sLatestDurMs = 0L;
    private static volatile Method sGetPlayerMgrMethod;
    private static volatile Method sGetCurPosMethod;
    private static volatile Method sGetAwemeMethod;
    private static volatile Method sSetSpeedMethod;
    private static volatile Method sSeekMethod;

    private HerSpeedControl() {}

    public static void onPlaying(Object playerController, String aid) {
        if (playerController == null) return;
        sLatestController = new WeakReference<>(playerController);
        if (aid != null && !aid.isEmpty()) {
            sActiveAid = aid;
            if (!aid.equals(sOverrideAid)) {
                sOverrideAid = "";
                sOverrideSpeed = -1f;
            }
        }
        if (aid != null && !aid.isEmpty() && !aid.equals(sLastAppliedAid)) {
            sLatestPosMs = 0L;
            long dur = resolveControllerDurationMs(playerController, aid);
            if (dur > 0L) sLatestDurMs = dur;
        }
    }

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
        if (aid != null && !aid.isEmpty()) {
            sActiveAid = aid;
        }
        boolean hasOverride = aid != null && !aid.isEmpty() && aid.equals(sOverrideAid) && sOverrideSpeed > 0.1f;
        float target = hasOverride ? sOverrideSpeed : HerTokConfig.getDefaultSpeed();
        if ((!hasOverride && Math.abs(target - 1.0f) < 0.02f) || playerController == null || aid == null || aid.isEmpty()) {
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

    public static float getEffectiveSpeed() {
        String cur = sActiveAid;
        if (cur != null && !cur.isEmpty() && cur.equals(sOverrideAid) && sOverrideSpeed > 0.1f) {
            return sOverrideSpeed;
        }
        return HerTokConfig.getDefaultSpeed();
    }

    public static boolean seekRelativeSeconds(int deltaSec) {
        Object ctrl = sLatestController.get();
        if (ctrl == null) return false;
        long dur = sLatestDurMs;
        if (dur <= 0L) {
            dur = resolveControllerDurationMs(ctrl, null);
            if (dur > 0L) sLatestDurMs = dur;
        }
        if (dur <= 0L) return false;
        long curPos = resolveLivePositionMs(ctrl);
        if (curPos < 0L) curPos = sLatestPosMs;
        long targetMs = Math.max(0L, Math.min(dur - 400L, curPos + deltaSec * 1000L));
        float pct = (targetMs * 100f) / (float) dur;
        if (seekToPercent(ctrl, pct)) {
            sLatestPosMs = targetMs;
            HerSeekBar.notifyExternalSeek(targetMs, dur);
            return true;
        }
        return false;
    }

    public static String getActiveAid() {
        return sActiveAid == null ? "" : sActiveAid;
    }

    public static boolean seekToMs(long targetMs) {
        Object ctrl = sLatestController.get();
        if (ctrl == null) return false;
        long dur = sLatestDurMs;
        if (dur <= 0L) {
            dur = resolveControllerDurationMs(ctrl, sActiveAid);
            if (dur > 0L) sLatestDurMs = dur;
        }
        if (dur <= 0L) return false;
        long clamped = Math.max(0L, Math.min(dur - 250L, targetMs));
        float pct = (clamped * 100f) / (float) dur;
        if (seekToPercent(ctrl, pct)) {
            sLatestPosMs = clamped;
            HerSeekBar.notifyExternalSeek(clamped, dur);
            return true;
        }
        return false;
    }

    public static long getLastPosMs() {
        return sLatestPosMs;
    }

    public static long getLastDurMs() {
        return sLatestDurMs;
    }

    private static long resolveLivePositionMs(Object playerController) {
        try {
            Method m = sGetCurPosMethod;
            if (m == null) {
                m = playerController.getClass().getMethod("getCurrentPosition");
                sGetCurPosMethod = m;
            }
            Object v = m.invoke(playerController);
            if (v instanceof Number) return ((Number) v).longValue();
        } catch (Throwable t) {
            HerLog.w("HerSpeedControl", "resolveLivePositionMs failed", t);
        }
        return -1L;
    }

    private static long resolveControllerDurationMs(Object playerController, String aid) {
        try {
            Method m = sGetAwemeMethod;
            if (m == null) {
                m = playerController.getClass().getMethod("LLJJIJI");
                sGetAwemeMethod = m;
            }
            Object aObj = m.invoke(playerController);
            if (aObj instanceof Aweme) {
                Video vid = ((Aweme) aObj).getVideo();
                if (vid != null && vid.getDuration() > 0) {
                    int raw = vid.getDuration();
                    return raw > 1000 ? raw : raw * 1000L;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerSpeedControl", "resolveControllerDurationMs failed", t);
        }
        if (aid != null && !aid.isEmpty()) {
            HerTokDownloader.CapturedMedia cm = HerTokDownloader.findByAid(aid);
            if (cm != null && cm.durationSec > 0) return cm.durationSec * 1000L;
        }
        return 0L;
    }

    public static boolean setCurrentSpeed(float speed) {
        Object ctrl = sLatestController.get();
        if (ctrl == null) return false;
        String aid = sActiveAid;
        if (aid == null || aid.isEmpty()) {
            HerTokDownloader.CapturedMedia latest = HerTokDownloader.getLatest();
            if (latest != null && latest.aid != null) aid = latest.aid;
        }
        if (aid != null && !aid.isEmpty()) {
            sOverrideAid = aid;
            sOverrideSpeed = speed;
            sLastAppliedAid = aid;
            sLastApplyAtMs = SystemClock.uptimeMillis();
        }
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
        } catch (Throwable t) {
            HerLog.w("HerSpeedControl", "setSpeed failed", t);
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
        } catch (Throwable t) {
            HerLog.w("HerSpeedControl", "seekToPercent failed", t);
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
