/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import java.lang.reflect.Method;

/**
 * Eye comfort engine (BurnEye): forces SDR playback by disabling HDR brightness spikes
 * (`PlayerConfigImpl.isForceHdrOff`) and manages an ultra-light click-through warm amber
 * / OLED dim overlay on active windows (All Rights Reserved, @dlz10.xyz).
 */
public final class HerBurnEye {
    private static final int TAG_BURNEYE_OVERLAY = 0x7F484245;

    private HerBurnEye() {}

    public static boolean shouldForceHdrOff() {
        return HerTokConfig.isDisableHdr() || HerTokConfig.isBurnEye();
    }

    public static void applyToActivity(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        Window window = activity.getWindow();
        if (window == null) return;

        // Suppress Android 15+ HDR UI headroom peaks when Disable HDR or BurnEye is active
        if (Build.VERSION.SDK_INT >= 35 && shouldForceHdrOff()) {
            try {
                Method m = window.getClass().getMethod("setDesiredHdrHeadroom", float.class);
                m.invoke(window, 1.0f);
            } catch (Throwable ignored) {
            }
        }

        View decor = window.getDecorView();
        if (!(decor instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) decor;

        View existing = vg.findViewById(TAG_BURNEYE_OVERLAY);
        if (!HerTokConfig.isBurnEye()) {
            if (existing != null) {
                existing.setVisibility(View.GONE);
            }
            return;
        }

        WarmShieldView overlay;
        if (existing instanceof WarmShieldView) {
            overlay = (WarmShieldView) existing;
        } else {
            overlay = new WarmShieldView(activity);
            overlay.setId(TAG_BURNEYE_OVERLAY);
            overlay.setClickable(false);
            overlay.setFocusable(false);
            overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (Build.VERSION.SDK_INT >= 29) {
                overlay.setForceDarkAllowed(false);
            }
            vg.addView(overlay, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        overlay.setLevel(HerTokConfig.getBurnEyeLevel());
        overlay.setVisibility(View.VISIBLE);
        overlay.bringToFront();
    }

    private static final class WarmShieldView extends View {
        private int tintColor = 0;

        WarmShieldView(Context ctx) {
            super(ctx);
        }

        void setLevel(int pct) {
            int clamped = Math.max(10, Math.min(70, pct));
            int warmAlpha = Math.round(clamped * 1.45f);
            // Warm amber tint reducing harsh blue spectrum
            tintColor = Color.argb(Math.min(130, warmAlpha), 255, 148, 64);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (tintColor != 0) {
                canvas.drawColor(tintColor);
            }
        }
    }
}
