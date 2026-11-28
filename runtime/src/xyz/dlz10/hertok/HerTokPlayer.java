/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.view.Display;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import java.lang.reflect.Method;

/**
 * Display high-refresh-rate unlock (60/90/120Hz) and PlayerController auto-scroll support (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokPlayer {
    private static volatile long sLastAutoScrollMs = 0L;

    private HerTokPlayer() {}

    public static void applyDisplayRate(Activity activity) {
        if (activity == null || !HerTokConfig.isLockHighHz()) return;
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
}
