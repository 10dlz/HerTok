/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/**
 * Tactile spring motion, ripple feedback, and directional navigation transitions
 * respecting system animator scale (All Rights Reserved, @dlz10.xyz).
 */
public final class HerMotion {
    private HerMotion() {}

    public static void press(View view) {
        if (view == null) return;
        view.setFocusable(true);
        touch(view);
        Drawable base = view.getBackground();
        if (base instanceof RippleDrawable) return;
        if (base == null) base = new ColorDrawable(Color.TRANSPARENT);
        int rippleColor = (HerTokTheme.accentColor() & 0xFFFFFF) | 0x24000000;
        view.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                base,
                new ColorDrawable(Color.WHITE)));
    }

    public static void touch(View view) {
        if (view == null) return;
        view.setOnTouchListener((target, event) -> {
            boolean glass = isGlassStyle();
            if (glass) {
                float w = target.getWidth();
                float h = target.getHeight();
                HerGlassEngine.sViewTouchX = w > 0f ? (event.getX() / w * 2f - 1f) : 0f;
                HerGlassEngine.sViewTouchY = h > 0f ? (event.getY() / h * 2f - 1f) : 0f;
            }
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN
                    || action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_CANCEL) {
                boolean down = action == MotionEvent.ACTION_DOWN
                        && target.isEnabled()
                        && target.isClickable()
                        && enabled(target.getContext());
                float scale = down ? (glass ? 0.962f : 0.975f) : 1f;
                target.animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .setDuration(down ? 110L : (glass ? 340L : 140L))
                        .setInterpolator(glass
                                ? new OvershootInterpolator(0.85f)
                                : new PathInterpolator(0.2f, 0f, 0f, 1f))
                        .start();
            }
            return false;
        });
    }

    public static void change(View view) {
        if (view == null || !enabled(view.getContext())) return;
        view.setAlpha(0.65f);
        view.animate().alpha(1f).setDuration(140L).start();
    }

    public static void navigate(View view, float direction, Runnable replace) {
        if (view == null) {
            if (replace != null) replace.run();
            return;
        }
        view.animate().withEndAction(null).cancel();
        if (!enabled(view.getContext())) {
            if (replace != null) replace.run();
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.animate()
                .alpha(0.7f)
                .translationX(-direction * 6f * density)
                .setDuration(90L)
                .withEndAction(() -> {
                    if (replace != null) replace.run();
                    enter(view, direction);
                })
                .start();
    }

    public static void enter(View view, float direction) {
        if (view == null) return;
        view.animate().withEndAction(null).cancel();
        if (!enabled(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationX(0f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0.6f);
        view.setTranslationX(direction * 12f * density);
        view.animate()
                .alpha(1f)
                .translationX(0f)
                .setDuration(180L)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    public static Runnable rise(View view) {
        if (view == null) return null;
        view.animate().withEndAction(null).cancel();
        if (!enabled(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return null;
        }
        view.setAlpha(0f);
        Runnable start = () -> {
            if (!view.isAttachedToWindow()) return;
            float density = view.getResources().getDisplayMetrics().density;
            boolean fluent = "fluent".equalsIgnoreCase(HerTokConfig.getDesignMode());
            view.setTranslationY(fluent ? 8f * density : Math.max(view.getHeight(), 16f * density));
            view.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(fluent ? 180L : 260L)
                    .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f))
                    .start();
        };
        view.post(start);
        return start;
    }

    public static boolean enabled(Context context) {
        try {
            if (Build.VERSION.SDK_INT >= 26) return ValueAnimator.areAnimatorsEnabled();
            if (context == null) return true;
            return Settings.Global.getFloat(
                    context.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static boolean isGlassStyle() {
        String dm = HerTokConfig.getDesignMode();
        return "glass".equalsIgnoreCase(dm) || HerTokConfig.isNavGlass();
    }
}
