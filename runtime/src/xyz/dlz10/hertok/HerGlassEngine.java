/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import xyz.dlz10.hertok.plugins.HerStylePackManager;

/**
 * HerTok v3.0.0 Optical Liquid Glass Engine:
 * - Real live backdrop sampling from BOTH SurfaceView (API 26+ async PixelCopy on HandlerThread)
 *   and TextureView so iOS 26 Liquid Glass genuinely refracts live TikTok 48.0.3 video.
 * - Scroll-reactive liquid meniscus & specular sheen pulse fed by vertical feed swipes.
 * - Apple HIG 2026 two-layer discipline: optical glass + directional rim on floating chrome,
 *   clean contrast on sheets and content surfaces, and full .htui StylePack optics support.
 */
public final class HerGlassEngine {
    public static volatile float sViewTouchX = 0f;
    public static volatile float sViewTouchY = 0f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Handler sCopyHandler;
    private static final AtomicBoolean sCopyInFlight = new AtomicBoolean(false);

    private static final int SAMPLE_W = 40;
    private static final int SAMPLE_H = 22;
    private static final long SAMPLE_INTERVAL_MS = 180L;
    private static final long SCROLL_SAMPLE_INTERVAL_MS = 55L;
    private static final long SLOW_SAMPLE_INTERVAL_MS = 900L;
    private static final int TAG_TOTAL_GLASS = 0x48545447;
    private static final ConcurrentHashMap<Class<?>, Boolean> CLASS_SHEET_CACHE = new ConcurrentHashMap<>();

    private static final Paint FILL_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint RIM_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Matrix SHADER_MATRIX = new Matrix();
    private static final RectF RIM_RECT = new RectF();

    private static volatile WeakReference<Object> sActiveCtrl = new WeakReference<>(null);
    private static volatile WeakReference<TextureView> sActiveTextureView = new WeakReference<>(null);
    private static volatile WeakReference<SurfaceView> sActiveSurfaceView = new WeakReference<>(null);
    private static volatile String sActiveAid = "";
    private static volatile boolean sPlayerActive = false;
    private static volatile boolean sInLiveRoom = false;
    private static volatile long sTransitionPauseUntilMs = 0L;
    private static volatile long sEffectiveSampleMs = SAMPLE_INTERVAL_MS;
    private static volatile Bitmap sBackdropSample;
    private static volatile Bitmap sStagingBitmap;
    private static volatile Bitmap sLastShaderBmp;
    private static volatile BitmapShader sCachedShader;
    private static volatile LinearGradient sCachedRimShader;
    private static volatile float sLastRimW = -1f, sLastRimH = -1f;
    private static volatile boolean sLastRimGlass = false;
    private static volatile long sLastSampleMs = 0L;
    private static volatile long sLastTotalGlassMs = 0L;

    // Scroll-reactive fluid impulse for iOS 26 Liquid Glass dock sheen & refraction bend
    private static volatile float sScrollImpulse = 0f;
    private static volatile float sScrollDirection = 0f;
    private static volatile long sLastScrollPulseMs = 0L;

    private static volatile WeakReference<Activity> sPendingGlassAct = new WeakReference<>(null);
    private static final Runnable TOTAL_GLASS_TASK = () -> {
        Activity act = sPendingGlassAct.get();
        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
            applyTotalGlassImmediate(act);
        }
    };

    private HerGlassEngine() {}

    private static Handler getCopyHandler() {
        Handler h = sCopyHandler;
        if (h != null) return h;
        synchronized (HerGlassEngine.class) {
            if (sCopyHandler == null) {
                HandlerThread ht = new HandlerThread("hertok-glass-copy");
                ht.setDaemon(true);
                ht.start();
                sCopyHandler = new Handler(ht.getLooper());
            }
            return sCopyHandler;
        }
    }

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
            sActiveSurfaceView.clear();
        }
    }

    public static void onActivityTransition(boolean isLive) {
        sInLiveRoom = isLive;
        sPlayerActive = false;
        sActiveTextureView.clear();
        sActiveSurfaceView.clear();
        sTransitionPauseUntilMs = SystemClock.uptimeMillis() + 650L;
    }

    /**
     * Feeds vertical feed scroll/fling momentum into the iOS 26 Liquid Glass dock
     * so the refraction meniscus and specular highlight flow smoothly with the video.
     */
    public static void onFeedScrollPulse(float deltaY, float density) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        if (!HerTokConfig.isLiquidGlassActive()) return;
        float d = Math.max(1f, density);
        float norm = Math.max(-1f, Math.min(1f, deltaY / (44f * d)));
        float mag = Math.abs(norm);
        if (mag < 0.04f) return;
        sScrollImpulse = Math.min(1f, Math.max(sScrollImpulse * 0.7f, mag));
        sScrollDirection = norm;
        sLastScrollPulseMs = SystemClock.uptimeMillis();
        // Trigger faster live frame capture while swiping so the glass reacts fluidly
        if (sLastScrollPulseMs - sLastSampleMs >= SCROLL_SAMPLE_INTERVAL_MS) {
            sampleActiveVideoSurface(sLastScrollPulseMs);
        }
        HerNavStyler.onLiveBackdropUpdated();
    }

    /** Returns decaying [0..1] scroll fluid energy for smooth dock sheen animation. */
    public static float getScrollFluidEnergy() {
        long age = SystemClock.uptimeMillis() - sLastScrollPulseMs;
        if (age <= 0L) return sScrollImpulse;
        if (age >= 520L) {
            sScrollImpulse = 0f;
            return 0f;
        }
        float decay = 1f - (age / 520f);
        return sScrollImpulse * decay * decay;
    }

    public static float getScrollDirection() {
        return sScrollDirection;
    }

    public static boolean isLiveGlassAvailable() {
        return !sInLiveRoom
                && SystemClock.uptimeMillis() >= sTransitionPauseUntilMs
                && (HerTokConfig.isLiveGlass() || HerTokConfig.isAmbientGlow() || HerTokConfig.isLiquidGlassActive())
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
        long interval = (getScrollFluidEnergy() > 0.08f) ? SCROLL_SAMPLE_INTERVAL_MS : sEffectiveSampleMs;
        if (sActiveCtrl.get() == controller && (aid == null || aid.equals(sActiveAid)) && now - sLastSampleMs < interval) {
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
            View videoView = findVideoViewFromController(controller);
            sActiveCtrl = new WeakReference<>(controller);
            sActiveAid = aid != null ? aid : "";
            sPlayerActive = true;
            if (videoView instanceof TextureView) {
                sActiveTextureView = new WeakReference<>((TextureView) videoView);
                sActiveSurfaceView.clear();
                sampleTextureBackdrop((TextureView) videoView, now);
            } else if (videoView instanceof SurfaceView) {
                sActiveSurfaceView = new WeakReference<>((SurfaceView) videoView);
                sActiveTextureView.clear();
                sampleSurfaceViewBackdrop((SurfaceView) videoView, now);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void sampleActiveVideoSurface(long now) {
        TextureView tv = sActiveTextureView.get();
        if (tv != null && tv.isShown()) {
            sampleTextureBackdrop(tv, now);
            return;
        }
        SurfaceView sv = sActiveSurfaceView.get();
        if (sv != null && sv.isShown()) {
            sampleSurfaceViewBackdrop(sv, now);
        }
    }

    private static View findVideoViewFromController(Object controller) {
        Object cell = invokeOrNull(controller, "LLLILZ");
        if (cell == null) cell = readFieldOrNull(controller, "LLLILZ");
        if (cell == null) return null;

        Object cand = null;
        try {
            for (Method m : controller.getClass().getMethods()) {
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
        if (cand instanceof TextureView || cand instanceof SurfaceView) return (View) cand;
        if (cand instanceof ViewGroup) return scanForVideoView((ViewGroup) cand, 0);
        return null;
    }

    private static View scanForVideoView(ViewGroup root, int depth) {
        if (root == null || depth > 7) return null;
        View fallbackSurface = null;
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (child instanceof TextureView) return child;
            if (child instanceof SurfaceView && fallbackSurface == null) {
                fallbackSurface = child;
            } else if (child instanceof ViewGroup) {
                View hit = scanForVideoView((ViewGroup) child, depth + 1);
                if (hit instanceof TextureView) return hit;
                if (hit instanceof SurfaceView && fallbackSurface == null) fallbackSurface = hit;
            }
        }
        return fallbackSurface;
    }

    private static void sampleTextureBackdrop(TextureView tv, long now) {
        sLastSampleMs = now;
        try {
            if (!tv.isAvailable() || tv.getWidth() < 16 || tv.getHeight() < 16) return;
            Bitmap dst = sBackdropSample;
            if (dst == null || dst.isRecycled() || dst.getWidth() != SAMPLE_W || dst.getHeight() != SAMPLE_H) {
                dst = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
            }
            long t0 = SystemClock.uptimeMillis();
            Bitmap captured = tv.getBitmap(dst);
            long cost = SystemClock.uptimeMillis() - t0;
            if (cost > 12L) {
                sEffectiveSampleMs = SLOW_SAMPLE_INTERVAL_MS;
            } else if (cost <= 5L) {
                sEffectiveSampleMs = SAMPLE_INTERVAL_MS;
            }
            if (captured != null) {
                sBackdropSample = captured;
                HerNavStyler.onLiveBackdropUpdated();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Async API 26+ PixelCopy capture for TikTok 48.0.3 SurfaceView video layers. */
    private static void sampleSurfaceViewBackdrop(SurfaceView sv, long now) {
        if (Build.VERSION.SDK_INT < 26) return;
        if (!sCopyInFlight.compareAndSet(false, true)) return;
        sLastSampleMs = now;
        try {
            if (sv.getWidth() < 16 || sv.getHeight() < 16) {
                sCopyInFlight.set(false);
                return;
            }
            SurfaceHolder holder = sv.getHolder();
            Surface surface = holder != null ? holder.getSurface() : null;
            if (surface == null || !surface.isValid()) {
                sCopyInFlight.set(false);
                return;
            }
            Bitmap dst = sStagingBitmap;
            if (dst == null || dst.isRecycled() || dst.getWidth() != SAMPLE_W || dst.getHeight() != SAMPLE_H) {
                dst = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
                sStagingBitmap = dst;
            }
            final Bitmap targetBmp = dst;
            final long t0 = SystemClock.uptimeMillis();
            PixelCopy.request(sv, targetBmp, result -> {
                sCopyInFlight.set(false);
                long cost = SystemClock.uptimeMillis() - t0;
                if (cost > 22L) {
                    sEffectiveSampleMs = SLOW_SAMPLE_INTERVAL_MS;
                } else if (cost <= 9L) {
                    sEffectiveSampleMs = SAMPLE_INTERVAL_MS;
                }
                if (result == PixelCopy.SUCCESS) {
                    Bitmap prev = sBackdropSample;
                    sBackdropSample = targetBmp;
                    if (prev != null && prev != targetBmp && !prev.isRecycled()) {
                        sStagingBitmap = prev;
                    } else {
                        sStagingBitmap = Bitmap.createBitmap(SAMPLE_W, SAMPLE_H, Bitmap.Config.ARGB_8888);
                    }
                    MAIN.post(HerNavStyler::onLiveBackdropUpdated);
                }
            }, getCopyHandler());
        } catch (Throwable ignored) {
            sCopyInFlight.set(false);
        }
    }

    /** Draws optical Liquid Glass surface with live video refraction and Apple directional bevel rim. */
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
        HerStylePackManager.StylePack pack = HerStylePackManager.getActive(HerTokConfig.getAppContext());
        float refrStrength = (pack != null) ? pack.glassRefraction : 1.0f;
        float rimScale = (pack != null) ? pack.glassRimAlpha : 0.65f;
        float fluid = getScrollFluidEnergy();

        // 1. Live sampled bottom-edge video backdrop with subtle edge bend zoom
        Bitmap sample = (glassEnabled && sPlayerActive && !HerTokConfig.isWeakPhoneMode()) ? sBackdropSample : null;
        if (sample != null && !sample.isRecycled()) {
            try {
                if (sCachedShader == null || sLastShaderBmp != sample) {
                    sCachedShader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    sLastShaderBmp = sample;
                }
                float srcTop = sample.getHeight() * 0.68f;
                float scaleY = bounds.height() / Math.max(1f, sample.getHeight() - srcTop);
                float bend = 1f + (0.08f * refrStrength) + (0.06f * fluid);
                SHADER_MATRIX.setScale((bounds.width() / sample.getWidth()) * bend, scaleY * bend);
                SHADER_MATRIX.postTranslate(
                        bounds.left - bounds.width() * (bend - 1f) * 0.5f,
                        bounds.top - srcTop * scaleY + sScrollDirection * fluid * 6f);
                sCachedShader.setLocalMatrix(SHADER_MATRIX);
                FILL_PAINT.setShader(sCachedShader);
                FILL_PAINT.setAlpha(fluentStyle ? 155 : 225);
                canvas.drawRoundRect(bounds, r, r, FILL_PAINT);
                FILL_PAINT.setShader(null);
            } catch (Throwable ignored) {
                FILL_PAINT.setShader(null);
            }
        }

        // 2. Translucent tinted glass veil
        int userAlpha = Math.round(HerTokConfig.getGlassAlpha() * 2.55f);
        int overlayAlpha = fluentStyle
                ? Math.max(145, Math.min(225, userAlpha + 36))
                : (glassEnabled ? Math.max(72, Math.min(198, userAlpha)) : 238);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setAlpha(255);
        FILL_PAINT.setColor((tintColor & 0x00FFFFFF) | (overlayAlpha << 24));
        canvas.drawRoundRect(bounds, r, r, FILL_PAINT);

        // 3. Touch / fluid scroll shimmer
        float energy = Math.max(pressFactor, fluid * 0.55f);
        if (energy > 0.01f) {
            FILL_PAINT.setColor(Color.argb(Math.min(52, Math.round(energy * 38f)), 255, 255, 255));
            canvas.drawRoundRect(bounds, r, r, FILL_PAINT);
        }

        // 4. Directional Apple HIG specular bevel rim (brightest top-left & bottom-right, faint sides)
        float bw = bounds.width();
        float bh = bounds.height();
        if (sCachedRimShader == null || Math.abs(sLastRimW - bw) > 1f || Math.abs(sLastRimH - bh) > 1f || sLastRimGlass != glassEnabled) {
            sLastRimW = bw;
            sLastRimH = bh;
            sLastRimGlass = glassEnabled;
            int hiA = Math.min(255, Math.round((glassEnabled ? 170 : 60) * Math.max(0.3f, rimScale)));
            int midA = Math.min(255, Math.round((glassEnabled ? 28 : 16) * Math.max(0.3f, rimScale)));
            int loA = Math.min(255, Math.round((glassEnabled ? 96 : 28) * Math.max(0.3f, rimScale)));
            sCachedRimShader = new LinearGradient(
                    bounds.left, bounds.top, bounds.right, bounds.bottom,
                    new int[]{(hiA << 24) | 0xFFFFFF, (midA << 24) | 0xFFFFFF, (loA << 24) | 0xFFFFFF},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP);
        }
        RIM_PAINT.setStyle(Paint.Style.STROKE);
        RIM_PAINT.setStrokeWidth(Math.max(1f, bh * 0.020f));
        RIM_PAINT.setShader(sCachedRimShader);
        RIM_RECT.set(bounds);
        RIM_RECT.inset(0.8f, 0.8f);
        canvas.drawRoundRect(RIM_RECT, Math.max(0f, r - 0.8f), Math.max(0f, r - 0.8f), RIM_PAINT);
    }

    /** Optical magnified refraction lens inside the moving iOS 26 Liquid Glass active droplet. */
    public static void drawMagnifiedBackdrop(
            Canvas canvas,
            RectF dockBounds,
            RectF lensBounds,
            float lensCornerRadius,
            float expandFactor) {
        if (canvas == null || dockBounds == null || lensBounds == null) return;
        float fluid = getScrollFluidEnergy();
        float eff = Math.max(expandFactor, 0.45f + fluid * 0.55f);
        if (eff <= 0.01f) return;
        Bitmap sample = (sPlayerActive && !HerTokConfig.isWeakPhoneMode()) ? sBackdropSample : null;
        if (sample == null || sample.isRecycled()) return;
        try {
            if (sCachedShader == null || sLastShaderBmp != sample) {
                sCachedShader = new BitmapShader(sample, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                sLastShaderBmp = sample;
            }
            float srcTop = sample.getHeight() * 0.68f;
            float srcH = Math.max(1f, sample.getHeight() - srcTop);
            float baseSx = dockBounds.width() / Math.max(1f, sample.getWidth());
            float baseSy = dockBounds.height() / srcH;
            float zoom = 1.14f + 0.22f * Math.min(1.2f, eff);
            float cx = lensBounds.centerX();
            float cy = lensBounds.centerY();

            SHADER_MATRIX.setScale(baseSx, baseSy);
            SHADER_MATRIX.postTranslate(dockBounds.left, dockBounds.top - srcTop * baseSy + sScrollDirection * fluid * 8f);
            SHADER_MATRIX.postScale(zoom, zoom, cx, cy);
            sCachedShader.setLocalMatrix(SHADER_MATRIX);

            FILL_PAINT.setStyle(Paint.Style.FILL);
            FILL_PAINT.setShader(sCachedShader);
            FILL_PAINT.setAlpha(Math.min(215, Math.round(155f * Math.min(1f, eff))));
            canvas.drawRoundRect(lensBounds, lensCornerRadius, lensCornerRadius, FILL_PAINT);
            FILL_PAINT.setShader(null);
            FILL_PAINT.setAlpha(255);
        } catch (Throwable ignored) {
            FILL_PAINT.setShader(null);
            FILL_PAINT.setAlpha(255);
        }
    }

    // ---- Floating Sheet Glass Styler (Strictly Chrome/Sheets only, never body cards) ----

    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (!HerTokConfig.isTotalGlass() && !HerTokConfig.isLiquidGlassActive()) return;
        if (isLiveActivityName(activity.getClass().getName())) return;
        sPendingGlassAct = new WeakReference<>(activity);
        MAIN.removeCallbacks(TOTAL_GLASS_TASK);
        MAIN.postDelayed(TOTAL_GLASS_TASK, 140L);
    }

    private static void applyTotalGlassImmediate(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (!HerTokConfig.isTotalGlass() && !HerTokConfig.isLiquidGlassActive()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastTotalGlassMs < 360L) return;
        sLastTotalGlassMs = now;
        try {
            View root = activity.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            HerTokTheme theme = HerTokTheme.resolve(activity);
            int alphaByte = Math.max(150, Math.min(238, Math.round(HerTokConfig.getGlassAlpha() * 2.55f) + 38));
            int glassCard = (theme.surfaceCard & 0x00FFFFFF) | (alphaByte << 24);
            float radiusPx = Math.max(20f, HerTokConfig.getGlassRadiusDp()) * activity.getResources().getDisplayMetrics().density;
            restyleSheetsRecursive((ViewGroup) root, glassCard, theme.strokeSubtle, radiusPx, 0);
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSheetLikeClass(Class<?> c) {
        Boolean cached = CLASS_SHEET_CACHE.get(c);
        if (cached != null) return cached;
        String cls = c.getName().toLowerCase(Locale.ROOT);
        boolean res = cls.contains("bottomsheet") || cls.contains("sheet") || cls.contains("dialog")
                || cls.contains("sharepanel");
        if (CLASS_SHEET_CACHE.size() < 512) CLASS_SHEET_CACHE.put(c, res);
        return res;
    }

    private static void restyleSheetsRecursive(ViewGroup group, int fillCol, int strokeCol, float rad, int depth) {
        if (group == null || depth > 10 || group.getVisibility() != View.VISIBLE) return;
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
                        gd.setStroke(1, (strokeCol & 0x00FFFFFF) | 0x48000000);
                        gd.setCornerRadii(new float[]{rad, rad, rad, rad, 0f, 0f, 0f, 0f});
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

    /** Optional API 31+ backdrop RenderEffect helper for Studio frosted modals. */
    public static void applyModalBlurEffect(View backdropView, boolean enable) {
        if (backdropView == null || Build.VERSION.SDK_INT < 31) return;
        try {
            if (enable && HerTokConfig.isLiquidGlassActive() && !HerTokConfig.isWeakPhoneMode()) {
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(18f, 18f, Shader.TileMode.CLAMP));
            } else {
                backdropView.setRenderEffect(null);
            }
        } catch (Throwable ignored) {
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
