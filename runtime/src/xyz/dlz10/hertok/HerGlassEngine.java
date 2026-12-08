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
import java.util.concurrent.ConcurrentHashMap;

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
    private static final long SAMPLE_INTERVAL_MS = 380L;
    private static final long SLOW_SAMPLE_INTERVAL_MS = 1600L;
    private static final int TAG_TOTAL_GLASS = 0x48545447;
    private static final ConcurrentHashMap<Class<?>, Boolean> CLASS_SHEET_CACHE = new ConcurrentHashMap<>();

    private static final Paint FILL_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint RIM_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Matrix SHADER_MATRIX = new Matrix();
    private static final RectF RIM_RECT = new RectF();

    private static volatile WeakReference<Object> sActiveCtrl = new WeakReference<>(null);
    private static volatile WeakReference<TextureView> sActiveTextureView = new WeakReference<>(null);
    private static volatile String sActiveAid = "";
    private static volatile boolean sPlayerActive = false;
    private static volatile boolean sInLiveRoom = false;
    private static volatile long sTransitionPauseUntilMs = 0L;
    private static volatile long sEffectiveSampleMs = SAMPLE_INTERVAL_MS;
    private static volatile Bitmap sBackdropSample;
    private static volatile Bitmap sLastShaderBmp;
    private static volatile BitmapShader sCachedShader;
    private static volatile LinearGradient sCachedRimShader;
    private static volatile float sLastRimW = -1f, sLastRimH = -1f;
    private static volatile boolean sLastRimGlass = false;
    private static volatile long sLastSampleMs = 0L;
    private static volatile long sLastTotalGlassMs = 0L;
    private static volatile WeakReference<Activity> sPendingGlassAct = new WeakReference<>(null);
    private static final Runnable TOTAL_GLASS_TASK = () -> {
        Activity act = sPendingGlassAct.get();
        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
            applyTotalGlassImmediate(act);
        }
    };

    private HerGlassEngine() {}

    public static Bitmap getBackdropBitmap() {
        return sBackdropSample;
    }

    public static boolean isInLiveRoom() {
        return sInLiveRoom;
    }

    public static boolean isLiveActivityName(String clsName) {
        if (clsName == null) return false;
        String low = clsName.toLowerCase(Locale.ROOT);
        return low.contains("liveplay") || low.contains(".live.") || low.contains("broadcast")
                || low.contains("chatroom") || low.contains("auditorium");
    }

    public static void setLiveScreen(boolean live) {
        sInLiveRoom = live;
        if (live) {
            sPlayerActive = false;
            sActiveTextureView.clear();
        }
    }

    public static void onActivityTransition(boolean isLive) {
        sInLiveRoom = isLive;
        sPlayerActive = false;
        sActiveTextureView.clear();
        sTransitionPauseUntilMs = SystemClock.uptimeMillis() + 850L;
    }

    public static boolean isLiveGlassAvailable() {
        return !sInLiveRoom
                && SystemClock.uptimeMillis() >= sTransitionPauseUntilMs
                && (HerTokConfig.isLiveGlass() || HerTokConfig.isAmbientGlow())
                && !HerTokConfig.isWeakPhoneMode();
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
        if (sActiveCtrl.get() == controller && (aid == null || aid.equals(sActiveAid)) && now - sLastSampleMs < sEffectiveSampleMs) {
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
        if (now - sLastSampleMs < sEffectiveSampleMs) return;
        TextureView tv = sActiveTextureView.get();
        if (tv == null || !tv.isShown() || tv.getSurfaceTexture() != texture) return;
        sampleTextureBackdrop(tv, now);
    }

    private static void bindPlayerSurface(Object controller, String aid, boolean reset) {
        if (controller == null || !isLiveGlassAvailable()) return;
        long now = SystemClock.uptimeMillis();
        if (!reset && controller == sActiveCtrl.get() && now - sLastSampleMs < sEffectiveSampleMs) return;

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

        Object cand = null;
        // TikTok 48.0.3: PlayerController.LLLLIIL(LX/03kB) directly returns the video View
        try {
            for (java.lang.reflect.Method m : controller.getClass().getMethods()) {
                if ("LLLLIIL".equals(m.getName()) && m.getParameterTypes().length == 1
                        && m.getParameterTypes()[0].isInstance(cell)) {
                    cand = m.invoke(controller, cell);
                    break;
                }
            }
        } catch (Throwable ignored) {
        }
        if (!(cand instanceof View)) {
            Object renderer = readFieldOrNull(cell, "Q3");
            cand = invokeOrNull(renderer, "getVideoView");
        }
        if (!(cand instanceof View)) {
            Object player = readFieldOrNull(cell, "V");
            Object holder = invokeOrNull(player, "getSurfaceHolder");
            cand = invokeOrNull(holder, "getView");
            if (!(cand instanceof View)) cand = invokeOrNull(player, "getVideoView");
        }
        if (!(cand instanceof View)) {
            cand = invokeOrNull(cell, "getVideoView");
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
            long t0 = SystemClock.uptimeMillis();
            Bitmap captured = tv.getBitmap(dst);
            long cost = SystemClock.uptimeMillis() - t0;
            if (cost > 10L) {
                sEffectiveSampleMs = SLOW_SAMPLE_INTERVAL_MS;
            } else if (cost <= 4L) {
                sEffectiveSampleMs = SAMPLE_INTERVAL_MS;
            }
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

        float r = Math.min(cornerRadiusPx, Math.min(bounds.width(), bounds.height()) * 0.5f);

        // 1. Live sampled bottom-edge video backdrop when active (reusing cached BitmapShader)
        Bitmap sample = (glassEnabled && sPlayerActive && !HerTokConfig.isWeakPhoneMode()) ? sBackdropSample : null;
        if (sample != null && !sample.isRecycled()) {
            try {
                if (sCachedShader == null || sLastShaderBmp != sample) {
                    sCachedShader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    sLastShaderBmp = sample;
                }
                float srcTop = sample.getHeight() * 0.65f;
                float scaleY = bounds.height() / Math.max(1f, sample.getHeight() - srcTop);
                SHADER_MATRIX.setScale(bounds.width() / sample.getWidth(), scaleY);
                SHADER_MATRIX.postTranslate(bounds.left, bounds.top - srcTop * scaleY);
                sCachedShader.setLocalMatrix(SHADER_MATRIX);
                FILL_PAINT.setShader(sCachedShader);
                FILL_PAINT.setAlpha(fluentStyle ? 150 : 210);
                canvas.drawRoundRect(bounds, r, r, FILL_PAINT);
                FILL_PAINT.setShader(null);
            } catch (Throwable ignored) {
                FILL_PAINT.setShader(null);
            }
        }

        // 2. Translucent frosted color overlay
        int userAlpha = Math.round(HerTokConfig.getGlassAlpha() * 2.55f);
        int overlayAlpha = fluentStyle
                ? Math.max(150, Math.min(230, userAlpha + 40))
                : (glassEnabled ? Math.max(85, Math.min(210, userAlpha)) : 235);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setAlpha(255);
        FILL_PAINT.setColor((tintColor & 0x00FFFFFF) | (overlayAlpha << 24));
        canvas.drawRoundRect(bounds, r, r, FILL_PAINT);

        // 3. Touch shimmer when pressed
        if (pressFactor > 0.01f) {
            FILL_PAINT.setColor(Color.argb(Math.min(48, Math.round(pressFactor * 36f)), 255, 255, 255));
            canvas.drawRoundRect(bounds, r, r, FILL_PAINT);
        }

        // 4. Specular highlight rim (cached LinearGradient)
        float bw = bounds.width();
        float bh = bounds.height();
        if (sCachedRimShader == null || Math.abs(sLastRimW - bw) > 1f || Math.abs(sLastRimH - bh) > 1f || sLastRimGlass != glassEnabled) {
            sLastRimW = bw;
            sLastRimH = bh;
            sLastRimGlass = glassEnabled;
            sCachedRimShader = new LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    glassEnabled
                            ? new int[]{0x8AFFFFFF, 0x20FFFFFF, 0x48FFFFFF}
                            : new int[]{0x38FFFFFF, 0x10FFFFFF},
                    null,
                    Shader.TileMode.CLAMP);
        }
        RIM_PAINT.setStyle(Paint.Style.STROKE);
        RIM_PAINT.setStrokeWidth(Math.max(1f, bh * 0.018f));
        RIM_PAINT.setShader(sCachedRimShader);
        RIM_RECT.set(bounds);
        RIM_RECT.inset(0.8f, 0.8f);
        canvas.drawRoundRect(RIM_RECT, Math.max(0f, r - 0.8f), Math.max(0f, r - 0.8f), RIM_PAINT);
    }

    /** Отрисовывает увеличенный оптический фон видео внутри подвижной линзы Liquid Glass. */
    public static void drawMagnifiedBackdrop(
            Canvas canvas,
            RectF dockBounds,
            RectF lensBounds,
            float lensCornerRadius,
            float expandFactor) {
        if (canvas == null || dockBounds == null || lensBounds == null || expandFactor <= 0.01f) return;
        Bitmap sample = (sPlayerActive && !HerTokConfig.isWeakPhoneMode()) ? sBackdropSample : null;
        if (sample == null || sample.isRecycled()) return;
        try {
            if (sCachedShader == null || sLastShaderBmp != sample) {
                sCachedShader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                sLastShaderBmp = sample;
            }
            float srcTop = sample.getHeight() * 0.65f;
            float srcH = Math.max(1f, sample.getHeight() - srcTop);
            float baseSx = dockBounds.width() / Math.max(1f, sample.getWidth());
            float baseSy = dockBounds.height() / srcH;
            float zoom = 1f + 0.18f * Math.min(1.2f, expandFactor);
            float cx = lensBounds.centerX();
            float cy = lensBounds.centerY();

            SHADER_MATRIX.setScale(baseSx, baseSy);
            SHADER_MATRIX.postTranslate(dockBounds.left, dockBounds.top - srcTop * baseSy);
            SHADER_MATRIX.postScale(zoom, zoom, cx, cy);
            sCachedShader.setLocalMatrix(SHADER_MATRIX);

            FILL_PAINT.setStyle(Paint.Style.FILL);
            FILL_PAINT.setShader(sCachedShader);
            FILL_PAINT.setAlpha(Math.min(200, Math.round(145f * Math.min(1f, expandFactor))));
            canvas.drawRoundRect(lensBounds, lensCornerRadius, lensCornerRadius, FILL_PAINT);
            FILL_PAINT.setShader(null);
            FILL_PAINT.setAlpha(255);
        } catch (Throwable ignored) {
            FILL_PAINT.setShader(null);
            FILL_PAINT.setAlpha(255);
        }
    }

    // ---- Total Glass UI Styler ("Сделать всё стеклянным") ----

    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isTotalGlass()) return;
        if (isLiveActivityName(activity.getClass().getName())) return;
        sPendingGlassAct = new WeakReference<>(activity);
        MAIN.removeCallbacks(TOTAL_GLASS_TASK);
        MAIN.postDelayed(TOTAL_GLASS_TASK, 130L);
    }

    private static void applyTotalGlassImmediate(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isTotalGlass()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastTotalGlassMs < 320L) return;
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

    private static boolean isSheetLikeClass(Class<?> c) {
        Boolean cached = CLASS_SHEET_CACHE.get(c);
        if (cached != null) return cached;
        String cls = c.getName().toLowerCase(Locale.ROOT);
        boolean res = cls.contains("bottomsheet") || cls.contains("sheet") || cls.contains("dialog")
                || cls.contains("comment") || cls.contains("sharepanel");
        if (CLASS_SHEET_CACHE.size() < 512) CLASS_SHEET_CACHE.put(c, res);
        return res;
    }

    private static void restyleSheetsRecursive(ViewGroup group, int fillCol, int strokeCol, float rad, int depth) {
        if (group == null || depth > 14 || group.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            if (child instanceof TextureView || child instanceof SurfaceView) continue;

            if (child instanceof ViewGroup && child.getTag(TAG_TOTAL_GLASS) == null) {
                if (isSheetLikeClass(child.getClass())) {
                    Drawable bg = child.getBackground();
                    if (bg instanceof ColorDrawable || child.getClass().getName().toLowerCase(Locale.ROOT).contains("sheet")) {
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
