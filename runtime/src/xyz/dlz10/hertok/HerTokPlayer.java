/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.lang.reflect.Method;

/**
 * Display high-refresh-rate unlock (60/90/120Hz), Ambilight edge glow,
 * and PlayerController auto-scroll support.
 */
public final class HerTokPlayer {
    private static volatile long sLastAutoScrollMs = 0L;
    private static final int TAG_AMBIENT_TOP = 0x48544131;
    private static final int TAG_AMBIENT_BOT = 0x48544132;

    private HerTokPlayer() {}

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

    /** Soft letterbox top/bottom glow overlay tinted by active HerTok accent; auto-off in Weak Phone mode. */
    public static void applyAmbilightOverlay(Activity act) {
        if (act == null || act.isFinishing()) return;
        try {
            String cls = act.getClass().getName();
            if (!cls.contains("MainActivity") && !cls.contains("Aweme") && !cls.contains("DetailActivity")) return;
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
            int glow = (t.primaryAccent & 0x00FFFFFF) | (0x2E << 24);
            int glow2 = (t.secondarySoft & 0x00FFFFFF) | (0x24 << 24);
            int h = Math.max(48, (int) (72 * act.getResources().getDisplayMetrics().density));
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
}
