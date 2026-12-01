/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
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
 * Display comfort engine: caps excessive HDR brightness headroom spikes and applies a click-through
 * warm night shield tint over windows when enabled.
 */
public final class HerNightFilter {
    private static final int TAG_OVERLAY = 0x7F484E46;

    private HerNightFilter() {}

    public static boolean shouldForceHdrOff() {
        return HerTokConfig.isDisableHdr() || HerTokConfig.isBurnEye();
    }

    public static void applyToActivity(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        Window window = activity.getWindow();
        if (window == null) return;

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

        View existing = vg.findViewById(TAG_OVERLAY);
        if (!HerTokConfig.isBurnEye()) {
            if (existing != null) existing.setVisibility(View.GONE);
            return;
        }

        WarmOverlayView overlay;
        if (existing instanceof WarmOverlayView) {
            overlay = (WarmOverlayView) existing;
        } else {
            overlay = new WarmOverlayView(activity);
            overlay.setId(TAG_OVERLAY);
            overlay.setClickable(false);
            overlay.setFocusable(false);
            overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            if (Build.VERSION.SDK_INT >= 29) overlay.setForceDarkAllowed(false);
            vg.addView(overlay, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        overlay.setLevel(HerTokConfig.getBurnEyeLevel());
        overlay.setVisibility(View.VISIBLE);
        overlay.bringToFront();
    }

    private static final class WarmOverlayView extends View {
        private int tintColor = 0;

        WarmOverlayView(Context ctx) {
            super(ctx);
        }

        void setLevel(int pct) {
            int clamped = Math.max(10, Math.min(70, pct));
            int warmAlpha = Math.round(clamped * 1.45f);
            tintColor = Color.argb(Math.min(130, warmAlpha), 255, 148, 64);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (tintColor != 0) canvas.drawColor(tintColor);
        }
    }
}
