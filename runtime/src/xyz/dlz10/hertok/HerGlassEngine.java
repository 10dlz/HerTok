/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Модуль визуального стекла HerTok (HerMax):
 * - Total Glass для системных листов, диалогов и карточек TikTok.
 * - Адаптивная подложка нижней панели: сэмплинг палитры активного TextureView-видео,
 *   градиентная матовая заливка и верхняя световая кромка (с автоотключением в Эко-режиме).
 */
public final class HerGlassEngine {
    public static volatile float sViewTouchX = 0f;
    public static volatile float sViewTouchY = 0f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final int SAMPLE_W = 24;
    private static final int SAMPLE_H = 12;
    private static final long SAMPLE_INTERVAL_MS = 140L;
    private static final int TAG_TOTAL_GLASS = 0x48545447;

    private static volatile WeakReference<Object> sActiveCtrl = new WeakReference<>(null);
    private static volatile WeakReference<TextureView> sActiveTextureView = new WeakReference<>(null);
    private static volatile String sActiveAid = "";
    private static volatile boolean sPlayerActive = false;
    private static volatile Bitmap sBackdropSample;
    private static volatile long sLastSampleMs = 0L;
    private static volatile long sLastTotalGlassMs = 0L;

    private HerGlassEngine() {}

    public static boolean isLiveGlassAvailable() {
        return HerTokConfig.isLiveGlass() && !HerTokConfig.isWeakPhoneMode();
    }

    public static boolean isRecording() {
        return false;
    }

    public static void onPlayerResumed(Object controller, String aid) {
        if (!isLiveGlassAvailable()) return;
        MAIN.post(() -> bindPlayerSurface(controller, aid, true));
    }

    public static void onPlayerProgress(Object controller, String aid, long positionMs) {
        if (!isLiveGlassAvailable()) return;
        long now = SystemClock.uptimeMillis();
        if (sActiveCtrl.get() == controller && (aid == null || aid.equals(sActiveAid)) && now - sLastSampleMs < SAMPLE_INTERVAL_MS) {
            return;
        }
        MAIN.post(() -> bindPlayerSurface(controller, aid, false));
    }

    public static void onPlayerPaused(Object controller, String aid) {
        MAIN.post(() -> {
            if (controller == sActiveCtrl.get() || (aid != null && aid.equals(sActiveAid))) {
                sPlayerActive = false;
            }
        });
    }

    public static void onTextureUpdated(SurfaceTexture texture) {
        if (texture == null || !isLiveGlassAvailable()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastSampleMs < SAMPLE_INTERVAL_MS) return;
        TextureView tv = sActiveTextureView.get();
        if (tv == null || !tv.isShown() || tv.getSurfaceTexture() != texture) return;
        sampleTextureBackdrop(tv, now);
    }

    private static void bindPlayerSurface(Object controller, String aid, boolean reset) {
        if (controller == null) return;
        long now = SystemClock.uptimeMillis();
        if (!reset && controller == sActiveCtrl.get() && now - sLastSampleMs < SAMPLE_INTERVAL_MS) return;

        try {
            TextureView tv = findTextureViewFromController(controller);
            sActiveCtrl = new WeakReference<>(controller);
            sActiveAid = aid != null ? aid : "";
            sPlayerActive = true;
            if (tv != null) {
                sActiveTextureView = new WeakReference<>(tv);
                sampleTextureBackdrop(tv, now);
            }
        } catch (Throwable ignored) {
        }
    }

    private static TextureView findTextureViewFromController(Object controller) {
        Object cell = invokeOrNull(controller, "LLLILZ");
        if (cell == null) cell = readFieldOrNull(controller, "LLLILZ");
        if (cell == null) return null;

        Object renderer = readFieldOrNull(cell, "Q3");
        Object cand = invokeOrNull(renderer, "getVideoView");
        if (!(cand instanceof View)) {
            Object player = readFieldOrNull(cell, "V");
            Object holder = invokeOrNull(player, "getSurfaceHolder");
            cand = invokeOrNull(holder, "getView");
            if (!(cand instanceof View)) cand = invokeOrNull(player, "getVideoView");
        }
        if (cand instanceof TextureView) return (TextureView) cand;
        if (cand instanceof ViewGroup) return scanForTextureView((ViewGroup) cand, 0);
        return null;
    }

    private static TextureView scanForTextureView(ViewGroup root, int depth) {
        if (root == null || depth > 8) return null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextureView) return (TextureView) child;
            if (child instanceof ViewGroup) {
                TextureView hit = scanForTextureView((ViewGroup) child, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static void sampleTextureBackdrop(TextureView tv, long now) {
        sLastSampleMs = now;
        try {
            if (!tv.isAvailable() || tv.getWidth() < 16 || tv.getHeight() < 16) return;
            Bitmap dst = sBackdropSample;
            if (dst == null || dst.isRecycled()) {
                dst = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
            }
            Bitmap captured = tv.getBitmap(dst);
            if (captured != null) {
                sBackdropSample = captured;
            }
        } catch (Throwable ignored) {
        }
    }

    /** Отрисовывает стеклянную или матовую подложку для указанного прямоугольника (используется нижней панелью). */
    public static void drawGlassSurface(
            Canvas canvas,
            RectF bounds,
            float cornerRadiusPx,
            int tintColor,
            boolean glassEnabled,
            boolean fluentStyle,
            float pressFactor) {
        if (canvas == null || bounds == null || bounds.width() < 2f || bounds.height() < 2f) return;

        Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        float r = Math.min(cornerRadiusPx, Math.min(bounds.width(), bounds.height()) * 0.5f);

        // 1. Live sampled bottom-edge video backdrop when active
        Bitmap sample = (glassEnabled && sPlayerActive && !HerTokConfig.isWeakPhoneMode()) ? sBackdropSample : null;
        if (sample != null && !sample.isRecycled()) {
            try {
                BitmapShader shader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                Matrix mat = new Matrix();
                // Stretch bottom 35% of the low-res frame across the dock capsule for natural ambient glass refraction
                float srcTop = sample.getHeight() * 0.65f;
                mat.setScale(bounds.width() / sample.getWidth(), bounds.height() / Math.max(1f, sample.getHeight() - srcTop));
                mat.postTranslate(bounds.left, bounds.top - srcTop * (bounds.height() / Math.max(1f, sample.getHeight() - srcTop)));
                shader.setLocalMatrix(mat);
                fillPaint.setShader(shader);
                fillPaint.setAlpha(fluentStyle ? 150 : 210);
                canvas.drawRoundRect(bounds, r, r, fillPaint);
                fillPaint.setShader(null);
            } catch (Throwable ignored) {
            }
        }

        // 2. Translucent frosted color overlay
        int userAlpha = Math.round(HerTokConfig.getGlassAlpha() * 2.55f);
        int overlayAlpha = fluentStyle
                ? Math.max(150, Math.min(230, userAlpha + 40))
                : (glassEnabled ? Math.max(85, Math.min(210, userAlpha)) : 235);
        fillPaint.setStyle(Paint.Style.FILL);
        fillPaint.setAlpha(255);
        fillPaint.setColor((tintColor & 0x00FFFFFF) | (overlayAlpha << 24));
        canvas.drawRoundRect(bounds, r, r, fillPaint);

        // 3. Touch shimmer when pressed
        if (pressFactor > 0.01f) {
            fillPaint.setColor(Color.argb(Math.min(48, Math.round(pressFactor * 36f)), 255, 255, 255));
            canvas.drawRoundRect(bounds, r, r, fillPaint);
        }

        // 4. Specular highlight rim (diagonal white glint fading cleanly)
        Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(Math.max(1f, bounds.height() * 0.018f));
        rimPaint.setShader(new LinearGradient(
                bounds.left, bounds.top, bounds.right, bounds.bottom,
                glassEnabled
                        ? new int[]{0x8AFFFFFF, 0x20FFFFFF, 0x48FFFFFF}
                        : new int[]{0x38FFFFFF, 0x10FFFFFF},
                null,
                Shader.TileMode.CLAMP));
        RectF rimRect = new RectF(bounds);
        rimRect.inset(0.8f, 0.8f);
        canvas.drawRoundRect(rimRect, Math.max(0f, r - 0.8f), Math.max(0f, r - 0.8f), rimPaint);
    }

    // ---- Total Glass UI Styler ("Сделать всё стеклянным") ----

    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isTotalGlass()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastTotalGlassMs < 240L) return;
        sLastTotalGlassMs = now;
        try {
            View root = activity.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            HerTokTheme theme = HerTokTheme.resolve(activity);
            int alphaByte = Math.max(105, Math.min(238, Math.round(HerTokConfig.getGlassAlpha() * 2.55f)));
            int glassCard = (theme.surfaceCard & 0x00FFFFFF) | (alphaByte << 24);
            float radiusPx = HerTokConfig.getGlassRadiusDp() * activity.getResources().getDisplayMetrics().density;
            restyleSheetsRecursive((ViewGroup) root, glassCard, theme.strokeSubtle, radiusPx, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void restyleSheetsRecursive(ViewGroup group, int fillCol, int strokeCol, float rad, int depth) {
        if (group == null || depth > 14 || group.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextureView || child instanceof SurfaceView) continue;

            if (child instanceof ViewGroup && child.getTag(TAG_TOTAL_GLASS) == null) {
                String cls = child.getClass().getName().toLowerCase(Locale.ROOT);
                if (cls.contains("bottomsheet") || cls.contains("sheet") || cls.contains("dialog")
                        || cls.contains("comment") || cls.contains("sharepanel")) {
                    Drawable bg = child.getBackground();
                    if (bg instanceof ColorDrawable || cls.contains("sheet")) {
                        GradientDrawable gd = new GradientDrawable();
                        gd.setColor(fillCol);
                        gd.setStroke(1, (strokeCol & 0x00FFFFFF) | 0x44000000);
                        gd.setCornerRadius(rad);
                        child.setBackground(gd);
                        child.setTag(TAG_TOTAL_GLASS, Boolean.TRUE);
                    }
                }
            }
            if (child instanceof ViewGroup) {
                restyleSheetsRecursive((ViewGroup) child, fillCol, strokeCol, rad, depth + 1);
            }
        }
    }

    private static Object invokeOrNull(Object target, String name) {
        if (target == null || name == null) return null;
        try {
            Method m = target.getClass().getMethod(name);
            m.setAccessible(true);
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readFieldOrNull(Object target, String name) {
        if (target == null || name == null) return null;
        try {
            Field f = target.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(target);
        } catch (Throwable ignored) {
            try {
                Field f = target.getClass().getField(name);
                return f.get(target);
            } catch (Throwable ignored2) {
                return null;
            }
        }
    }
}
