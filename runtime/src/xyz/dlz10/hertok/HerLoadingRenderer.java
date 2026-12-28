/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Renders Material 3 Expressive, Material You, and Glass loading indicators in place
 * of TikTok's native dual-ball and TuxSpinner loaders, plus live preview views for Settings.
 * Zero object allocations during steady-state onDraw on the UI thread.
 */
public final class HerLoadingRenderer {
    public static final String STYLE_M3_EXPRESSIVE = "m3_expressive";
    public static final String STYLE_M3_ORBIT = "m3_orbit";
    public static final String STYLE_M3_DOTS = "m3_dots";
    public static final String STYLE_GLASS_DROP = "glass_drop";
    public static final String STYLE_TIKTOK = "tiktok";

    private static final int SAMPLES = 64;

    private static final class DrawScratch {
        final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Paint accent2 = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Path path = new Path();
        final RectF rect = new RectF();
        final float[] px = new float[SAMPLES];
        final float[] py = new float[SAMPLES];

        DrawScratch() {
            fill.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            track.setStyle(Paint.Style.STROKE);
            track.setStrokeCap(Paint.Cap.ROUND);
            accent2.setStyle(Paint.Style.FILL);
        }
    }

    private static final DrawScratch UI_SCRATCH = new DrawScratch();

    private static final class DualBallFields {
        boolean ready;
        Field f07Ready;
        Field f07Auto;
        Field f07Anim;
        Field f07Prog;
        Field fDcAnim;
        Field fTuxHolder;
        Field fTuxRunning;
    }

    private static final Map<Class<?>, DualBallFields> FIELD_CACHE = new ConcurrentHashMap<>();

    private HerLoadingRenderer() {}

    /**
     * Hook entrypoint called from LX/07SV, DoubleColorBallAnimationView, and TuxSpinner onDraw.
     * Returns true when HerTok rendered the indicator and TikTok's native onDraw should return early.
     */
    public static boolean drawCustomLoader(View view, Canvas canvas) {
        if (view == null || canvas == null) return false;
        String style = HerTokConfig.getLoadingStyle();
        if (STYLE_TIKTOK.equals(style)) return false;

        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0) return true;

        LoaderState st = readLoaderState(view);
        if (!st.shouldDraw) {
            return true;
        }

        float size = Math.min(w, h);
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float d = view.getResources().getDisplayMetrics().density;

        DrawScratch sc = Looper.myLooper() == Looper.getMainLooper() ? UI_SCRATCH : new DrawScratch();
        long nowMs = SystemClock.uptimeMillis();
        float progress = st.hasManualProgress
                ? st.manualProgress
                : ((nowMs % 2800L) / 2800f);

        int[] palette = resolveColors(view.getContext());
        drawStyle(canvas, sc, style, cx, cy, size, d, nowMs, st.hasManualProgress, progress, palette[0], palette[1], palette[2]);

        if (!st.hasManualProgress && view.isAttachedToWindow() && view.getVisibility() == View.VISIBLE && view.isShown()) {
            view.postInvalidateOnAnimation();
        }
        return true;
    }

    /** Creates an interactive/live animated preview view for Settings style cards. */
    public static View createPreviewView(final Context ctx, final String styleId, final HerTokTheme theme) {
        final String norm = HerTokConfig.normalizeLoadingStyle(styleId);
        return new View(ctx) {
            private final DrawScratch localScratch = new DrawScratch();
            private boolean paused = false;

            @Override
            protected void onAttachedToWindow() {
                super.onAttachedToWindow();
                paused = false;
                postInvalidateOnAnimation();
            }

            @Override
            protected void onDetachedFromWindow() {
                paused = true;
                super.onDetachedFromWindow();
            }

            @Override
            protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return;
                float d = getResources().getDisplayMetrics().density;
                float size = Math.min(w, h);
                float cx = w * 0.5f;
                float cy = h * 0.5f;
                long nowMs = SystemClock.uptimeMillis();
                float prog = (nowMs % 2800L) / 2800f;
                int pri = theme != null ? theme.primaryAccent : 0xFFB89DF8;
                int sec = blendColor(pri, 0xFFFFFFFF, 0.34f);
                int halo = (pri & 0x00FFFFFF) | (theme != null && !theme.isDark ? 0x26000000 : 0x30000000);

                if (STYLE_TIKTOK.equals(norm)) {
                    drawTikTokDualBallPreview(canvas, localScratch, cx, cy, size, nowMs);
                } else {
                    drawStyle(canvas, localScratch, norm, cx, cy, size, d, nowMs, false, prog, pri, sec, halo);
                }
                if (!paused && isAttachedToWindow() && getVisibility() == VISIBLE && isShown() && HerMotion.enabled(getContext())) {
                    postInvalidateDelayed(33L);
                }
            }
        };
    }

    private static final class LoaderState {
        boolean shouldDraw;
        boolean hasManualProgress;
        float manualProgress;
    }

    private static final ThreadLocal<LoaderState> TL_STATE = new ThreadLocal<LoaderState>() {
        @Override
        protected LoaderState initialValue() {
            return new LoaderState();
        }
    };

    private static LoaderState readLoaderState(View view) {
        LoaderState st = TL_STATE.get();
        st.shouldDraw = false;
        st.hasManualProgress = false;
        st.manualProgress = 0f;

        if (view.getVisibility() != View.VISIBLE || !view.isShown()) {
            return st;
        }

        Class<?> cls = view.getClass();
        DualBallFields fields = getOrInspectFields(cls);
        try {
            if (fields.f07Ready != null) {
                boolean ready = fields.f07Ready.getBoolean(view);
                if (!ready) return st;
                boolean anim = fields.f07Anim != null && fields.f07Anim.getBoolean(view);
                boolean auto = fields.f07Auto != null && fields.f07Auto.getBoolean(view);
                // Native LX/07SV returns immediately when !anim && auto
                if (!anim && auto) return st;
                st.shouldDraw = true;
                if (!auto && !anim && fields.f07Prog != null) {
                    st.hasManualProgress = true;
                    st.manualProgress = Math.max(0f, Math.min(1f, fields.f07Prog.getFloat(view)));
                }
                return st;
            }
            if (fields.fDcAnim != null) {
                boolean anim = fields.fDcAnim.getBoolean(view);
                st.shouldDraw = anim;
                return st;
            }
            if (fields.fTuxHolder != null) {
                Object holder = fields.fTuxHolder.get(view);
                if (holder != null && fields.fTuxRunning != null) {
                    st.shouldDraw = fields.fTuxRunning.getBoolean(holder);
                    return st;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerLoading", "readLoaderState failed", t);
        }
        st.shouldDraw = view.isAttachedToWindow();
        return st;
    }

    private static DualBallFields getOrInspectFields(Class<?> cls) {
        DualBallFields cached = FIELD_CACHE.get(cls);
        if (cached != null) return cached;
        DualBallFields df = new DualBallFields();
        String name = cls.getName();
        try {
            if ("X.07SV".equals(name)) {
                df.f07Ready = accessibleField(cls, "LLJJJJ");
                df.f07Auto = accessibleField(cls, "LLJJJIL");
                df.f07Anim = accessibleField(cls, "LLJJJJJIL");
                df.f07Prog = accessibleField(cls, "LLJJJ");
            } else if (name.endsWith("DoubleColorBallAnimationView")) {
                df.fDcAnim = accessibleField(cls, "LLJJJ");
            } else if (name.endsWith("TuxSpinner")) {
                df.fTuxHolder = accessibleField(cls, "LLJJIJI");
                if (df.fTuxHolder != null) {
                    try {
                        df.fTuxRunning = accessibleField(df.fTuxHolder.getType(), "LIZ");
                    } catch (Throwable t) {
                        HerLog.w("HerLoading", "TuxSpinner holder inspect failed", t);
                    }
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerLoading", "getOrInspectFields failed for " + name, t);
        }
        df.ready = true;
        FIELD_CACHE.put(cls, df);
        return df;
    }

    private static Field accessibleField(Class<?> cls, String fieldName) {
        try {
            Field f = cls.getField(fieldName);
            f.setAccessible(true);
            return f;
        } catch (Throwable ignored) {
            try {
                Field f = cls.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored2) {
                return null;
            }
        }
    }

    private static int[] resolveColors(Context ctx) {
        int primary = 0xFFB89DF8;
        boolean dark = true;
        if (HerTokConfig.isAccentEnabled()) {
            HerTokTheme th = HerTokTheme.resolve(ctx);
            primary = th.primaryAccent;
            dark = th.isDark;
        } else {
            HerTokTheme th = HerTokTheme.resolve(ctx);
            dark = th.isDark;
            primary = dark ? 0xFFB89DF8 : 0xFF6247AA;
        }
        int sec = blendColor(primary, dark ? 0xFFFFFFFF : 0xFF000000, dark ? 0.38f : 0.12f);
        int halo = (primary & 0x00FFFFFF) | (dark ? 0x2E000000 : 0x22000000);
        return new int[]{primary, sec, halo};
    }

    public static void drawStyle(
            Canvas canvas,
            DrawScratch sc,
            String style,
            float cx,
            float cy,
            float size,
            float density,
            long nowMs,
            boolean manualDrag,
            float manualProgress,
            int primary,
            int secondary,
            int halo) {
        if (STYLE_M3_ORBIT.equals(style)) {
            drawM3Orbit(canvas, sc, cx, cy, size, density, nowMs, manualDrag, manualProgress, primary, secondary, halo);
        } else if (STYLE_M3_DOTS.equals(style)) {
            drawM3Dots(canvas, sc, cx, cy, size, nowMs, manualDrag, manualProgress, primary, secondary);
        } else if (STYLE_GLASS_DROP.equals(style)) {
            drawGlassDrop(canvas, sc, cx, cy, size, density, nowMs, manualDrag, manualProgress, primary, secondary, halo);
        } else {
            drawM3ExpressiveMorph(canvas, sc, cx, cy, size, density, nowMs, manualDrag, manualProgress, primary, secondary, halo);
        }
    }

    /**
     * Style 1 (Default): Material 3 Expressive Morphing LoadingIndicator.
     * Smoothly morphs through Clover (4-lobe), Cookie (7-lobe), Pinched Diamond (4-lobe), and Flower (6-lobe)
     * with stepped organic rotation and a soft tonal container halo.
     */
    private static void drawM3ExpressiveMorph(
            Canvas canvas,
            DrawScratch sc,
            float cx,
            float cy,
            float size,
            float d,
            long nowMs,
            boolean manualDrag,
            float manualProgress,
            int primary,
            int secondary,
            int halo) {
        float baseR = Math.max(4f, size * 0.31f);
        float haloR = Math.min(size * 0.48f, baseR * 1.44f);
        if (size >= 22f * d) {
            sc.fill.setColor(halo);
            canvas.drawCircle(cx, cy, haloR, sc.fill);
        }

        float phase;
        float spinRad;
        if (manualDrag) {
            float clamp = Math.max(0.05f, Math.min(1f, manualProgress));
            baseR *= (0.45f + 0.55f * clamp);
            phase = clamp * 3f;
            spinRad = clamp * (float) (Math.PI * 2.2);
        } else {
            long period = 2400L;
            float t = (nowMs % period) / (float) period;
            phase = t * 4f;
            int step = Math.min(3, (int) phase);
            float local = smoothStep(phase - step);
            spinRad = (float) (((step + local) * Math.PI * 0.5) + (nowMs / 1000.0) * 0.65);
        }

        // Morph keyframes: (k-harmonic lobes, amplitude, angular phase offset)
        int i0 = ((int) Math.floor(phase)) % 4;
        int i1 = (i0 + 1) % 4;
        float frac = smoothStep(phase - (float) Math.floor(phase));

        float k0 = morphFreq(i0);
        float k1 = morphFreq(i1);
        float a0 = morphAmp(i0);
        float a1 = morphAmp(i1);
        float o0 = morphPhaseOffset(i0);
        float o1 = morphPhaseOffset(i1);

        float scalePulse = manualDrag ? 1f : (1f + 0.055f * (float) Math.sin(frac * Math.PI));
        float rMean = baseR * scalePulse;

        for (int i = 0; i < SAMPLES; i++) {
            float theta = (float) (i * (Math.PI * 2.0 / SAMPLES));
            float r0 = rMean * (1f + a0 * (float) Math.cos(k0 * (theta + o0)));
            float r1 = rMean * (1f + a1 * (float) Math.cos(k1 * (theta + o1)));
            float r = r0 + (r1 - r0) * frac;
            float ang = theta + spinRad;
            sc.px[i] = cx + r * (float) Math.cos(ang);
            sc.py[i] = cy + r * (float) Math.sin(ang);
        }

        buildClosedSmoothPath(sc.path, sc.px, sc.py, SAMPLES);
        sc.fill.setColor(primary);
        canvas.drawPath(sc.path, sc.fill);

        // Subtle crisp inner core glow
        if (size >= 16f * d) {
            sc.fill.setColor((secondary & 0x00FFFFFF) | 0x4C000000);
            canvas.drawCircle(cx, cy, baseR * 0.28f, sc.fill);
        }
    }

    private static float morphFreq(int idx) {
        switch (idx) {
            case 0: return 4f;
            case 1: return 7f;
            case 2: return 4f;
            default: return 6f;
        }
    }

    private static float morphAmp(int idx) {
        switch (idx) {
            case 0: return 0.22f;
            case 1: return 0.145f;
            case 2: return 0.175f;
            default: return 0.19f;
        }
    }

    private static float morphPhaseOffset(int idx) {
        switch (idx) {
            case 2: return (float) (Math.PI / 4.0);
            default: return 0f;
        }
    }

    /** Style 2: Material 3 Dynamic Circular Indeterminate Arc. */
    private static void drawM3Orbit(
            Canvas canvas,
            DrawScratch sc,
            float cx,
            float cy,
            float size,
            float d,
            long nowMs,
            boolean manualDrag,
            float manualProgress,
            int primary,
            int secondary,
            int halo) {
        float sw = Math.max(2.2f * d, size * 0.125f);
        float r = Math.max(4f, size * 0.36f);
        sc.rect.set(cx - r, cy - r, cx + r, cy + r);

        sc.track.setStrokeWidth(sw);
        sc.track.setColor((halo & 0x00FFFFFF) | 0x48000000);
        canvas.drawCircle(cx, cy, r, sc.track);

        float startDeg;
        float sweepDeg;
        if (manualDrag) {
            startDeg = -90f + manualProgress * 220f;
            sweepDeg = 20f + 290f * manualProgress;
        } else {
            float cycle = (nowMs % 1333L) / 1333f;
            float baseRot = ((nowMs % 2000L) / 2000f) * 360f;
            float grow = cubicInOut(Math.min(1f, cycle * 2f));
            float shrink = cubicInOut(Math.max(0f, (cycle - 0.5f) * 2f));
            float head = grow * 285f;
            float tail = shrink * 285f;
            startDeg = baseRot + tail - 90f;
            sweepDeg = Math.max(22f, head - tail);
        }

        sc.stroke.setStrokeWidth(sw);
        sc.stroke.setColor(primary);
        canvas.drawArc(sc.rect, startDeg, sweepDeg, false, sc.stroke);

        // Soft leading orb tip
        double endRad = Math.toRadians(startDeg + sweepDeg);
        float tx = cx + r * (float) Math.cos(endRad);
        float ty = cy + r * (float) Math.sin(endRad);
        sc.fill.setColor(secondary);
        canvas.drawCircle(tx, ty, sw * 0.38f, sc.fill);
    }

    /** Style 3: Material You Wavy Bouncing Dots / Pills. */
    private static void drawM3Dots(
            Canvas canvas,
            DrawScratch sc,
            float cx,
            float cy,
            float size,
            long nowMs,
            boolean manualDrag,
            float manualProgress,
            int primary,
            int secondary) {
        int count = 4;
        float dotR = Math.max(2.2f, size * 0.088f);
        float spacing = dotR * 2.55f;
        float totalW = spacing * (count - 1);
        float startX = cx - totalW * 0.5f;
        float maxAmp = size * 0.16f;
        float basePhase = manualDrag ? manualProgress * (float) (Math.PI * 2.0) : (float) ((nowMs % 1150L) / 1150.0 * Math.PI * 2.0);

        for (int i = 0; i < count; i++) {
            float wave = (float) Math.sin(basePhase - i * 0.95f);
            float x = startX + i * spacing;
            float y = cy - wave * maxAmp;
            float stretch = Math.max(0f, wave) * dotR * 0.55f;
            float rx = dotR * (1f + 0.12f * wave);
            sc.rect.set(x - rx, y - dotR - stretch, x + rx, y + dotR + stretch);
            sc.fill.setColor((i & 1) == 0 ? primary : secondary);
            canvas.drawRoundRect(sc.rect, rx, rx, sc.fill);
        }
    }

    /** Style 4: Glass Drop — translucent optical ring with orbiting dual violet & ice-cyan droplets. */
    private static void drawGlassDrop(
            Canvas canvas,
            DrawScratch sc,
            float cx,
            float cy,
            float size,
            float d,
            long nowMs,
            boolean manualDrag,
            float manualProgress,
            int primary,
            int secondary,
            int halo) {
        float ringR = Math.max(5f, size * 0.34f);
        float strokeW = Math.max(1.2f * d, size * 0.055f);

        sc.track.setStrokeWidth(strokeW);
        sc.track.setColor(0x40FFFFFF);
        canvas.drawCircle(cx, cy, ringR, sc.track);

        float angle = manualDrag
                ? manualProgress * (float) (Math.PI * 2.0)
                : (float) ((nowMs % 1200L) / 1200.0 * Math.PI * 2.0);
        float orbR = Math.max(2.8f, size * 0.115f);

        float x1 = cx + ringR * (float) Math.cos(angle);
        float y1 = cy + ringR * (float) Math.sin(angle);
        float x2 = cx + ringR * (float) Math.cos(angle + Math.PI);
        float y2 = cy + ringR * (float) Math.sin(angle + Math.PI);

        // Soft glow behind orbs
        sc.fill.setColor(halo);
        canvas.drawCircle(x1, y1, orbR * 1.45f, sc.fill);
        canvas.drawCircle(x2, y2, orbR * 1.45f, sc.fill);

        sc.fill.setColor(primary);
        canvas.drawCircle(x1, y1, orbR, sc.fill);
        sc.fill.setColor(secondary);
        canvas.drawCircle(x2, y2, orbR * 0.92f, sc.fill);

        // Tiny specular highlight dot
        sc.fill.setColor(0xD8FFFFFF);
        canvas.drawCircle(x1 - orbR * 0.25f, y1 - orbR * 0.25f, orbR * 0.30f, sc.fill);
        canvas.drawCircle(x2 - orbR * 0.25f, y2 - orbR * 0.25f, orbR * 0.26f, sc.fill);
    }

    /** Animated stock TikTok dual-ball preview for the Settings Style Picker card. */
    private static void drawTikTokDualBallPreview(
            Canvas canvas, DrawScratch sc, float cx, float cy, float size, long nowMs) {
        float phase = (float) ((nowMs % 850L) / 850.0);
        float swing = (float) Math.sin(phase * Math.PI * 2.0);
        float maxDx = size * 0.20f;
        float rBase = size * 0.145f;
        float depth = (float) Math.cos(phase * Math.PI * 2.0);
        float rLeft = rBase * (1f + 0.16f * depth);
        float rRight = rBase * (1f - 0.16f * depth);

        sc.fill.setColor(0xFFFE2C55);
        canvas.drawCircle(cx - swing * maxDx, cy, rLeft, sc.fill);
        sc.fill.setColor(0xFF25F4EE);
        canvas.drawCircle(cx + swing * maxDx, cy, rRight, sc.fill);
    }

    private static void buildClosedSmoothPath(Path path, float[] px, float[] py, int n) {
        path.reset();
        float startMidX = (px[n - 1] + px[0]) * 0.5f;
        float startMidY = (py[n - 1] + py[0]) * 0.5f;
        path.moveTo(startMidX, startMidY);
        for (int i = 0; i < n; i++) {
            int next = (i + 1) % n;
            float midX = (px[i] + px[next]) * 0.5f;
            float midY = (py[i] + py[next]) * 0.5f;
            path.quadTo(px[i], py[i], midX, midY);
        }
        path.close();
    }

    private static float smoothStep(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        return c * c * (3f - 2f * c);
    }

    private static float cubicInOut(float t) {
        float c = Math.max(0f, Math.min(1f, t));
        return c < 0.5f
                ? 4f * c * c * c
                : 1f - (float) Math.pow(-2f * c + 2f, 3) * 0.5f;
    }

    private static int blendColor(int c1, int c2, float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        int a1 = (c1 >>> 24) & 0xFF, r1 = (c1 >>> 16) & 0xFF, g1 = (c1 >>> 8) & 0xFF, b1 = c1 & 0xFF;
        int a2 = (c2 >>> 24) & 0xFF, r2 = (c2 >>> 16) & 0xFF, g2 = (c2 >>> 8) & 0xFF, b2 = c2 & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * clamped);
        int r = Math.round(r1 + (r2 - r1) * clamped);
        int g = Math.round(g1 + (g2 - g1) * clamped);
        int b = Math.round(b1 + (b2 - b1) * clamped);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}
