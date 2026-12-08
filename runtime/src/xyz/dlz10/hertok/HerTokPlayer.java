/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;

/**
 * Display high-refresh-rate unlock (60/90/120Hz), real-time Cinema Video Ambilight glow,
 * audio night limiter / fade-in comfort, and PlayerController auto-scroll support.
 */
public final class HerTokPlayer {
    private static volatile long sLastAutoScrollMs = 0L;
    private static volatile String sLastAudioAid = "";
    private static volatile long sLastAudioCheckMs = 0L;
    private static volatile long sLastAmbilightUpdateMs = 0L;
    private static volatile boolean sLaunchMuteApplied = false;
    private static volatile int sCurTopRgb = 0;
    private static volatile int sCurBotRgb = 0;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int TAG_AMBIENT_TOP = 0x48544131;
    private static final int TAG_AMBIENT_BOT = 0x48544132;
    private static WeakReference<Activity> sAmbilightAct = new WeakReference<>(null);

    private HerTokPlayer() {}

    public static void applyMuteOnLaunchOnce(Context ctx) {
        if (sLaunchMuteApplied) return;
        sLaunchMuteApplied = true;
        if (ctx == null || !HerTokConfig.isMuteOnLaunch()) return;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && am.getStreamVolume(AudioManager.STREAM_MUSIC) > 0) {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void applyDisplayRate(Activity activity) {
        if (activity == null) return;
        applyAmbilightOverlay(activity);
        if (!HerTokConfig.isLockHighHz()) return;
        try {
            Window w = activity.getWindow();
            if (w == null) return;
            WindowManager wm = activity.getWindowManager();
            Display display = wm != null ? wm.getDefaultDisplay() : null;
            if (display == null) return;
            Display.Mode[] modes = display.getSupportedModes();
            if (modes == null || modes.length == 0) return;

            Display.Mode cur = display.getMode();
            Display.Mode best = cur;
            for (Display.Mode m : modes) {
                if (cur != null
                        && m.getPhysicalWidth() == cur.getPhysicalWidth()
                        && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && m.getRefreshRate() > best.getRefreshRate()) {
                    best = m;
                }
            }
            WindowManager.LayoutParams lp = w.getAttributes();
            if (best != null && lp.preferredDisplayModeId != best.getModeId()) {
                lp.preferredDisplayModeId = best.getModeId();
                lp.preferredRefreshRate = best.getRefreshRate();
                w.setAttributes(lp);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called on PlayerController.onPlayCompleted(String) to advance VerticalViewPager when Auto-Scroll is ON. */
    public static void onPlayCompleted(Object playerController) {
        if (!HerTokConfig.isAutoScroll() || playerController == null) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sLastAutoScrollMs < 900L) return;
        sLastAutoScrollMs = now;
        try {
            Method getCtx = playerController.getClass().getMethod("getContext");
            Object ctx = getCtx.invoke(playerController);
            if (!(ctx instanceof Activity)) return;
            Activity act = (Activity) ctx;
            act.runOnUiThread(() -> advanceNextPage(act));
        } catch (Throwable ignored) {
        }
    }

    private static void advanceNextPage(Activity act) {
        try {
            View root = act.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            View pager = findVerticalPager((ViewGroup) root);
            if (pager == null) return;
            Method getCur = pager.getClass().getMethod("getCurrentItem");
            Object curObj = getCur.invoke(pager);
            if (!(curObj instanceof Integer)) return;
            int next = ((Integer) curObj) + 1;
            try {
                Method setItem = pager.getClass().getMethod("setCurrentItem", int.class, boolean.class);
                setItem.invoke(pager, next, true);
            } catch (NoSuchMethodException nsme) {
                Method setItem = pager.getClass().getMethod("setCurrentItem", int.class);
                setItem.invoke(pager, next);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findVerticalPager(ViewGroup vg) {
        String name = vg.getClass().getName();
        if ((name.contains("VerticalViewPager") || name.contains("FeedViewPager"))
                && vg.getVisibility() == View.VISIBLE
                && vg.getHeight() > 300) {
            return vg;
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof ViewGroup) {
                View found = findVerticalPager((ViewGroup) ch);
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * Cinema Video Ambilight glow: samples live top & bottom edge colors from the active video
     * backdrop when available (smoothly blended across cuts) and falls back to theme accent.
     */
    public static void applyAmbilightOverlay(Activity act) {
        if (act == null || act.isFinishing()) return;
        try {
            String cls = act.getClass().getName();
            if (!cls.contains("MainActivity") && !cls.contains("Aweme") && !cls.contains("DetailActivity")) return;
            sAmbilightAct = new WeakReference<>(act);
            View root = act.findViewById(android.R.id.content);
            if (!(root instanceof FrameLayout)) return;
            FrameLayout fl = (FrameLayout) root;
            View topV = fl.findViewById(TAG_AMBIENT_TOP);
            View botV = fl.findViewById(TAG_AMBIENT_BOT);
            if (!HerTokConfig.isAmbientGlow()) {
                if (topV != null) fl.removeView(topV);
                if (botV != null) fl.removeView(botV);
                return;
            }
            HerTokTheme t = HerTokTheme.resolve(act);
            int targetTop = t.primaryAccent;
            int targetBot = t.secondarySoft;
            int topAlpha = 0x2E;
            int botAlpha = 0x24;

            Bitmap sample = HerGlassEngine.getBackdropBitmap();
            if (sample != null && !sample.isRecycled() && sample.getWidth() >= 4 && sample.getHeight() >= 4) {
                int sampledTop = sampleEdgeColor(sample, true);
                int sampledBot = sampleEdgeColor(sample, false);
                if (sampledTop != 0) {
                    targetTop = sCurTopRgb == 0 ? sampledTop : blendRgb(sCurTopRgb, sampledTop, 0.35f);
                    sCurTopRgb = targetTop;
                    topAlpha = 0x42;
                }
                if (sampledBot != 0) {
                    targetBot = sCurBotRgb == 0 ? sampledBot : blendRgb(sCurBotRgb, sampledBot, 0.35f);
                    sCurBotRgb = targetBot;
                    botAlpha = 0x38;
                }
            }

            int glow = (targetTop & 0x00FFFFFF) | (topAlpha << 24);
            int glow2 = (targetBot & 0x00FFFFFF) | (botAlpha << 24);
            int h = Math.max(54, (int) (84 * act.getResources().getDisplayMetrics().density));
            if (topV == null) {
                topV = new View(act);
                topV.setId(TAG_AMBIENT_TOP);
                topV.setClickable(false);
                topV.setFocusable(false);
                fl.addView(topV, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h, Gravity.TOP));
            }
            if (botV == null) {
                botV = new View(act);
                botV.setId(TAG_AMBIENT_BOT);
                botV.setClickable(false);
                botV.setFocusable(false);
                fl.addView(botV, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, h, Gravity.BOTTOM));
            }
            topV.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{glow, Color.TRANSPARENT}));
            botV.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{glow2, Color.TRANSPARENT}));
        } catch (Throwable ignored) {
        }
    }

    private static int sampleEdgeColor(Bitmap bmp, boolean topEdge) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int yStart = topEdge ? 0 : Math.max(0, h - 3);
        int yEnd = topEdge ? Math.min(h, 3) : h;
        long sr = 0L, sg = 0L, sb = 0L;
        int cnt = 0;
        for (int y = yStart; y < yEnd; y++) {
            for (int x = 1; x < w - 1; x += 2) {
                int px = bmp.getPixel(x, y);
                sr += Color.red(px);
                sg += Color.green(px);
                sb += Color.blue(px);
                cnt++;
            }
        }
        if (cnt == 0) return 0;
        int avg = Color.rgb((int) (sr / cnt), (int) (sg / cnt), (int) (sb / cnt));
        float[] hsv = new float[3];
        Color.colorToHSV(avg, hsv);
        hsv[1] = Math.min(0.88f, Math.max(0.28f, hsv[1] * 1.25f));
        hsv[2] = Math.min(0.95f, Math.max(0.45f, hsv[2] * 1.1f));
        return Color.HSVToColor(hsv);
    }

    private static int blendRgb(int c1, int c2, float t) {
        float inv = 1f - t;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * t);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * t);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * t);
        return Color.rgb(Math.max(0, Math.min(255, r)),
                Math.max(0, Math.min(255, g)),
                Math.max(0, Math.min(255, b)));
    }

    /** Enforces night audio volume ceiling, fade-in comfort, and throttled live Ambilight refresh. */
    public static void onAudioProgress(Object playerController, String aid) {
        long now = SystemClock.uptimeMillis();
        if (HerTokConfig.isAmbientGlow() && (now - sLastAmbilightUpdateMs) >= 460L) {
            sLastAmbilightUpdateMs = now;
            MAIN.post(() -> {
                Activity a = sAmbilightAct.get();
                if (a == null || a.isFinishing()) a = HerTokProvider.getTopActivity();
                if (a != null) applyAmbilightOverlay(a);
            });
        }
        boolean limiter = HerTokConfig.isAudioLimiter();
        boolean fadeIn = HerTokConfig.isAudioFadeIn();
        if (!limiter && !fadeIn) return;
        boolean newVideo = aid != null && !aid.isEmpty() && !aid.equals(sLastAudioAid);
        if (!newVideo && (now - sLastAudioCheckMs) < 900L) return;
        sLastAudioCheckMs = now;
        if (newVideo) sLastAudioAid = aid;

        Context ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            if (limiter) {
                int cap = Math.max(1, Math.round(max * (HerTokConfig.getAudioLimitPct() / 100f)));
                int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                if (cur > cap) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, cap, 0);
                }
            }
            if (newVideo && fadeIn && playerController != null) {
                Object pm = HerSpeedControl.getPlayerManager(playerController);
                if (pm != null) {
                    try {
                        Method sv = null;
                        for (String name : new String[]{"LJL", "setVolume"}) {
                            try {
                                sv = pm.getClass().getMethod(name, float.class, float.class);
                                break;
                            } catch (Throwable ignored) {
                            }
                        }
                        if (sv != null) {
                            final Method fsv = sv;
                            fsv.invoke(pm, 0.22f, 0.22f);
                            MAIN.postDelayed(() -> safeSetVol(fsv, pm, 0.52f), 140L);
                            MAIN.postDelayed(() -> safeSetVol(fsv, pm, 0.80f), 280L);
                            MAIN.postDelayed(() -> safeSetVol(fsv, pm, 1.0f), 430L);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void safeSetVol(Method m, Object pm, float v) {
        try {
            m.invoke(pm, v, v);
        } catch (Throwable ignored) {
        }
    }
}
