/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.PathInterpolator;

/**
 * Material You 3 Expressive motion engine: hardware-accelerated shared-axis page transitions,
 * spring touch feedback, restrained stagger entrances, and modal pop animations.
 * Automatically disables heavy motion in Weak Phone mode.
 */
public final class HerMotion {
    private static final PathInterpolator MD3_EMPHASIZED = new PathInterpolator(0.2f, 0f, 0f, 1f);
    private static final PathInterpolator MD3_SPRING = new PathInterpolator(0.22f, 1.18f, 0.36f, 1f);
    private static final PathInterpolator MD3_EXIT = new PathInterpolator(0.4f, 0f, 1f, 1f);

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
            if (HerTokConfig.isWeakPhoneMode()) return false;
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
                float scale = down ? (glass ? 0.968f : 0.978f) : 1f;
                target.animate().cancel();
                target.animate()
                        .scaleX(scale)
                        .scaleY(scale)
                        .setDuration(down ? 90L : 210L)
                        .setInterpolator(down ? MD3_EMPHASIZED : MD3_SPRING)
                        .start();
            }
            return false;
        });
    }

    public static void hapticTick(View v) {
        if (v != null && HerTokConfig.isHapticsEnabled()) {
            try {
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            } catch (Throwable ignored) {
            }
        }
    }

    public static void selectBounce(View view) {
        if (view == null || !enabled(view.getContext())) return;
        view.animate().cancel();
        view.setScaleX(0.90f);
        view.setScaleY(0.90f);
        view.animate()
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(240L)
                .setInterpolator(MD3_SPRING)
                .start();
    }

    public static void change(View view) {
        if (view == null || !enabled(view.getContext())) return;
        view.animate().cancel();
        view.setAlpha(0.75f);
        view.animate()
                .alpha(1f)
                .setDuration(180L)
                .setInterpolator(MD3_EMPHASIZED)
                .start();
    }

    /** Shared-axis horizontal page slide transition (+1f forward, -1f back). */
    public static void navigate(View view, float direction, Runnable replace) {
        if (view == null) {
            if (replace != null) replace.run();
            return;
        }
        view.animate().withEndAction(null).cancel();
        if (!enabled(view.getContext())) {
            if (replace != null) replace.run();
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        view.animate()
                .alpha(0f)
                .translationX(-direction * 22f * density)
                .scaleX(0.985f)
                .scaleY(0.985f)
                .setDuration(110L)
                .setInterpolator(MD3_EXIT)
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
            view.setLayerType(View.LAYER_TYPE_NONE, null);
            view.setAlpha(1f);
            view.setTranslationX(0f);
            view.setScaleX(1f);
            view.setScaleY(1f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        view.setAlpha(0f);
        view.setTranslationX(direction * 26f * density);
        view.setScaleX(0.985f);
        view.setScaleY(0.985f);
        view.animate()
                .alpha(1f)
                .translationX(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(250L)
                .setInterpolator(MD3_EMPHASIZED)
                .withEndAction(() -> {
                    try {
                        view.setLayerType(View.LAYER_TYPE_NONE, null);
                    } catch (Throwable ignored) {
                    }
                })
                .start();
    }

    public static void staggerChildren(ViewGroup container) {
        if (container == null) return;
        int n = Math.min(9, container.getChildCount());
        if (!enabled(container.getContext())) {
            for (int i = 0; i < container.getChildCount(); i++) {
                View ch = container.getChildAt(i);
                ch.animate().cancel();
                ch.setAlpha(1f);
                ch.setTranslationY(0f);
                ch.setScaleX(1f);
                ch.setScaleY(1f);
            }
            return;
        }
        float density = container.getResources().getDisplayMetrics().density;
        for (int i = 0; i < n; i++) {
            final View child = container.getChildAt(i);
            child.animate().withEndAction(null).cancel();
            child.setLayerType(View.LAYER_TYPE_HARDWARE, null);
            child.setAlpha(0f);
            child.setTranslationY(14f * density);
            child.setScaleX(0.98f);
            child.setScaleY(0.98f);
            child.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .scaleX(1f)
                    .scaleY(1f)
                    .setStartDelay(i * 26L)
                    .setDuration(250L)
                    .setInterpolator(MD3_EMPHASIZED)
                    .withEndAction(() -> {
                        try {
                            child.setLayerType(View.LAYER_TYPE_NONE, null);
                        } catch (Throwable ignored) {
                        }
                    })
                    .start();
        }
    }

    public static void popIn(View card, View backdrop) {
        if (backdrop != null) {
            backdrop.animate().cancel();
            if (enabled(backdrop.getContext())) {
                backdrop.setAlpha(0f);
                backdrop.animate().alpha(1f).setDuration(210L).setInterpolator(MD3_EMPHASIZED).start();
            } else {
                backdrop.setAlpha(1f);
            }
        }
        if (card == null) return;
        card.animate().withEndAction(null).cancel();
        if (!enabled(card.getContext())) {
            card.setAlpha(1f);
            card.setScaleX(1f);
            card.setScaleY(1f);
            card.setTranslationY(0f);
            return;
        }
        float density = card.getResources().getDisplayMetrics().density;
        card.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        card.setAlpha(0f);
        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.setTranslationY(16f * density);
        card.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .translationY(0f)
                .setDuration(270L)
                .setInterpolator(MD3_SPRING)
                .withEndAction(() -> {
                    try {
                        card.setLayerType(View.LAYER_TYPE_NONE, null);
                    } catch (Throwable ignored) {
                    }
                })
                .start();
    }

    public static void popOut(View card, View backdrop, Runnable endAction) {
        if (backdrop != null && enabled(backdrop.getContext())) {
            backdrop.animate().alpha(0f).setDuration(150L).setInterpolator(MD3_EXIT).start();
        }
        if (card == null || !enabled(card.getContext())) {
            if (endAction != null) endAction.run();
            return;
        }
        card.animate()
                .alpha(0f)
                .scaleX(0.94f)
                .scaleY(0.94f)
                .setDuration(160L)
                .setInterpolator(MD3_EXIT)
                .withEndAction(endAction)
                .start();
    }

    public static void rise(View view) {
        if (view == null) return;
        view.animate().cancel();
        if (!enabled(view.getContext())) {
            view.setAlpha(1f);
            view.setTranslationY(0f);
            return;
        }
        float density = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(14f * density);
        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(230L)
                .setInterpolator(MD3_EMPHASIZED)
                .start();
    }

    public static boolean enabled(Context ctx) {
        if (HerTokConfig.isWeakPhoneMode()) return false;
        if (ctx == null) return true;
        try {
            if (Build.VERSION.SDK_INT >= 17) {
                float scale = Settings.Global.getFloat(
                        ctx.getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
                return scale > 0f;
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private static boolean isGlassStyle() {
        String ui = HerTokConfig.getUiStyle();
        if ("ios_glass".equals(ui)) return true;
        String dm = HerTokConfig.getDesignMode();
        return "glass".equalsIgnoreCase(dm)
                || "ios_split".equalsIgnoreCase(dm)
                || "fluent".equalsIgnoreCase(dm)
                || HerTokConfig.isTotalGlass();
    }
}
