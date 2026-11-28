/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.Window;
import java.lang.reflect.Field;

/**
 * Material You 3 app-wide Accent engine: remaps TikTok crimson/pink constants (#FE2C55 / #EA284E)
 * cleanly to the active HerTokTheme primaryAccent while preserving alpha, and harmonizes Activity
 * system bars (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokAccent {
    private static final int TIKTOK_PINK = 0xFFFE2C55;
    private static final int TIKTOK_CRIMSON = 0xFFEA284E;
    private static final int TIKTOK_MAGENTA = 0xFFFF004F;
    private static final int TIKTOK_ROSE = 0xFFFF1764;

    private HerTokAccent() {}

    public static int resolveAccentColor() {
        if (!HerTokConfig.isAccentEnabled()) return TIKTOK_PINK;
        HerTokTheme t = HerTokTheme.resolve(HerTokConfig.getAppContext());
        return t.primaryAccent;
    }

    public static int remapColor(int argb) {
        if (!HerTokConfig.isAccentEnabled()) return argb;
        int alpha = argb & 0xFF000000;
        if (alpha == 0) return argb;
        if (!isTikTokBrandPink(argb)) return argb;
        int target = resolveAccentColor();
        return alpha | (target & 0x00FFFFFF);
    }

    public static ColorStateList remapColorStateList(ColorStateList csl) {
        if (csl == null || !HerTokConfig.isAccentEnabled()) return csl;
        try {
            int def = csl.getDefaultColor();
            if (!csl.isStateful() && isTikTokBrandPink(def)) {
                return ColorStateList.valueOf(remapColor(def));
            }
            Field colorsField = ColorStateList.class.getDeclaredField("mColors");
            colorsField.setAccessible(true);
            Object raw = colorsField.get(csl);
            if (raw instanceof int[]) {
                int[] orig = (int[]) raw;
                boolean changed = false;
                int[] updated = new int[orig.length];
                for (int i = 0; i < orig.length; i++) {
                    updated[i] = remapColor(orig[i]);
                    if (updated[i] != orig[i]) changed = true;
                }
                if (changed) {
                    Field statesField = ColorStateList.class.getDeclaredField("mStateSpecs");
                    statesField.setAccessible(true);
                    Object specsRaw = statesField.get(csl);
                    if (specsRaw instanceof int[][]) {
                        return new ColorStateList((int[][]) specsRaw, updated);
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return isTikTokBrandPink(csl.getDefaultColor())
                ? ColorStateList.valueOf(remapColor(csl.getDefaultColor()))
                : csl;
    }

    public static ColorStateList valueOfColorStateList(int color) {
        return ColorStateList.valueOf(remapColor(color));
    }

    public static boolean isTikTokBrandPink(int argb) {
        int rgb = argb | 0xFF000000;
        if (rgb == TIKTOK_PINK || rgb == TIKTOK_CRIMSON || rgb == TIKTOK_MAGENTA || rgb == TIKTOK_ROSE) {
            return true;
        }
        int r = Color.red(argb);
        int g = Color.green(argb);
        int b = Color.blue(argb);
        return r >= 225 && g <= 92 && b >= 55 && b <= 145 && (r - g) >= 135;
    }

    @SuppressWarnings("deprecation")
    public static void applySystemBars(Activity activity) {
        if (activity == null || !HerTokConfig.isSysBars()) return;
        try {
            Window w = activity.getWindow();
            if (w == null) return;
            HerTokTheme t = HerTokTheme.resolve(activity);
            String cls = activity.getClass().getName();
            if (cls.contains("HerTokStudioActivity")) {
                w.setStatusBarColor(t.bgCanvas);
                w.setNavigationBarColor(t.bgCanvas);
                View decor = w.getDecorView();
                if (decor != null && Build.VERSION.SDK_INT >= 23) {
                    int flags = decor.getSystemUiVisibility();
                    if (!t.isDark) {
                        flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    } else {
                        flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                        if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                    }
                    decor.setSystemUiVisibility(flags);
                }
            } else {
                w.setNavigationBarColor(Color.TRANSPARENT);
                if (Build.VERSION.SDK_INT >= 29) {
                    w.setNavigationBarContrastEnforced(false);
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
