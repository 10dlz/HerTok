/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.RuntimeShader;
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
import android.view.Choreographer;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.inspector.WindowInspector;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Unified Live GPU Liquid Glass Engine for HerTok.
 *
 * Architecture:
 * - Single AGSL shader + backdrop engine shared across dock, sheets, dialogs, controls, and overlays.
 * - Single per-frame host window display-list capture (SharedWindowBackdrop) shared across all glass views.
 * - Glass-inside-glass guard (TAG_GLASS_SURFACE) prevents re-capturing or nesting captures.
 * - Modal dialogs and bottom sheets living in separate Windows sample directly from the primary Activity
 *   host backdrop via exact screen coordinates.
 * - Adaptive 120 FPS Choreographer governor (<16.5ms budget): auto-disables rainbow -> refraction -> blur
 *   on sustained frame drops and recovers smoothly when fast.
 * - Android 12 and below (SDK < 33) and Weak Phone Mode use lightweight translucent optical glass only.
 * - Live rooms are never touched.
 */
public final class HerGlassEngine {
    public interface ContentDrawer {
        void draw(Canvas canvas);
    }

    public static volatile float sViewTouchX = 0f;
    public static volatile float sViewTouchY = 0f;

    private static final String TAG = "HerGlassEngine";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Handler sCopyHandler;
    private static final AtomicBoolean sAmbientCopyBusy = new AtomicBoolean(false);

    private static final int TAG_TOTAL_GLASS = 0x48545447;
    private static final int TAG_TOTAL_GLASS_ORIG_BG = 0x48545448;
    private static final int TAG_TOTAL_GLASS_ORIG_OUTLINE = 0x48545449;
    private static final int TAG_TOTAL_GLASS_ORIG_CLIP = 0x4854544A;
    private static final int TAG_GLASS_SURFACE = 0x4854544B;
    private static final int TAG_HAS_GLASS_DESC = 0x4854544C;
    private static final int TAG_WATCHER_ATTACHED = 0x4854544D;
    private static final int TAG_ROOT_GLASS_APPLIED = 0x4854544E;
    private static final int TAG_SCRIM_ORIG_ALPHA = 0x4854544F;
    private static final int TAG_ORB_GLASS = 0x48545450;
    private static final int TAG_ORB_ORIG_BG = 0x48545451;
    private static final int TAG_INNER_BG_CLEARED = 0x48545452;
    private static final int TAG_SKIP_AUTO_GLASS = 0x48545453;
    private static final int TAG_RAIL_ICON_GLASS = 0x48545454;
    private static final int TAG_RAIL_PREDRAW = 0x48545455;
    private static final int TAG_RAIL_HOOK_LIKED = 0x48545456;
    private static final int TAG_RAIL_SEEN_DRAWABLE = 0x48545457;
    private static final int TAG_RAIL_ACTIVE_STATE = 0x48545458;
    private static final int TAG_RAIL_STATE_KEY = 0x48545459;
    private static final int TAG_RAIL_LAST_CHECK_MS = 0x4854545A;
    private static final int TAG_RAIL_NATIVE_CF = 0x4854545B;

    private static final ConcurrentHashMap<Class<?>, Boolean> CLASS_SHEET_CACHE = new ConcurrentHashMap<>();

    // Shared scratch objects for lightweight/fallback glass (UI thread only)
    private static final Paint FILL_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint RIM_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF RIM_RECT = new RectF();
    private static final RectF FALLBACK_RECT = new RectF();

    private static volatile WeakReference<Object> sActiveCtrl = new WeakReference<>(null);
    private static volatile WeakReference<TextureView> sActiveTextureView = new WeakReference<>(null);
    private static volatile WeakReference<SurfaceView> sActiveSurfaceView = new WeakReference<>(null);
    private static volatile WeakReference<View> sPrimaryHostRoot = new WeakReference<>(null);
    private static volatile WeakReference<Activity> sPrimaryHostActivity = new WeakReference<>(null);
    private static volatile String sActiveAid = "";
    private static volatile boolean sPlayerActive = false;
    private static volatile boolean sInLiveRoom = false;
    private static volatile long sTransitionPauseUntilMs = 0L;

    // Lightweight video sample for Ambient Glow & adaptive video luminance
    private static volatile Bitmap sAmbientSample;
    private static volatile long sLastAmbientSampleMs = 0L;
    private static volatile float sSmoothedLum = 0.18f;
    private static volatile boolean sDockGlassActiveNow = false;
    private static volatile long sLastAnyBackdropUseMs = 0L;

    private static volatile LinearGradient sCachedRimShader;
    private static volatile float sLastRimW = -1f, sLastRimH = -1f;
    private static volatile boolean sLastRimGlass = false;
    private static volatile boolean sLastRimLight = false;
    private static volatile long sLastTotalGlassMs = 0L;

    private static volatile float sScrollImpulse = 0f;
    private static volatile float sScrollDirection = 0f;
    private static volatile long sLastScrollPulseMs = 0L;
    private static volatile long sLastRailTapMs = 0L;

    // Isolated API 33+ dock renderers and primary host backdrop registry
    private static final WeakHashMap<View, Object> DOCK_RENDERERS = new WeakHashMap<>();
    private static final WeakHashMap<ImageView, GlassRailIconDrawable> LIVE_RAIL_ICONS = new WeakHashMap<>();
    private static final Runnable RAIL_POLL_RUNNABLE = () -> {
        for (ImageView iv : new ArrayList<>(LIVE_RAIL_ICONS.keySet())) {
            if (iv == null || !iv.isAttachedToWindow()) continue;
            Object tag = iv.getTag(TAG_RAIL_ICON_GLASS);
            if (tag instanceof GlassRailIconDrawable) {
                iv.invalidate();
            }
        }
    };
    private static final ConcurrentHashMap<Integer, ViewOutlineProvider> TOP_OUTLINE_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Integer, ViewOutlineProvider> ALL_OUTLINE_CACHE = new ConcurrentHashMap<>();

    private static volatile WeakReference<Activity> sPendingGlassAct = new WeakReference<>(null);
    private static final Runnable TOTAL_GLASS_TASK = () -> {
        Activity act = sPendingGlassAct.get();
        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
            applyTotalGlassImmediate(act);
        }
    };

    /**
     * Unified Thick Optical Liquid Glass + Smooth-Min Metaball AGSL Shader (API 33+).
     */
    private static final String LIQUID_METABALL_BRIDGE_AGSL =
            "uniform shader uBackdrop;\n"
            + "uniform float2 uGlassSize;\n"
            + "uniform float4 uBar;\n"
            + "uniform float  uBarRad;\n"
            + "uniform float4 uOrb;\n"
            + "uniform float  uOrbRad;\n"
            + "uniform float  uHasOrb;\n"
            + "uniform float  uMorphK;\n"
            + "uniform float  uBezelPx;\n"
            + "uniform float  uMaxShiftPx;\n"
            + "uniform float  uRainbow;\n"
            + "uniform float  uRimPx;\n"
            + "uniform float  uDensity;\n"
            + "uniform float  uLightBg;\n"
            + "uniform float  uBlurPx;\n"
            + "uniform float  uBlurFast;\n"
            + "uniform float4 uTint;\n"
            + "\n"
            + "float sdRoundBox(float2 p, float2 b, float r) {\n"
            + "    float rr = min(r, min(b.x, b.y));\n"
            + "    float2 q = abs(p) - (b - float2(rr));\n"
            + "    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rr;\n"
            + "}\n"
            + "\n"
            + "float sminPoly(float a, float b, float k) {\n"
            + "    if (k <= 0.25) return min(a, b);\n"
            + "    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);\n"
            + "    return mix(b, a, h) - k * h * (1.0 - h);\n"
            + "}\n"
            + "\n"
            + "float glassSdf(float2 p) {\n"
            + "    float d = sdRoundBox(p - uBar.xy, uBar.zw, uBarRad);\n"
            + "    if (uHasOrb > 0.5) {\n"
            + "        float dOrb = sdRoundBox(p - uOrb.xy, uOrb.zw, uOrbRad);\n"
            + "        d = sminPoly(d, dOrb, uMorphK);\n"
            + "    }\n"
            + "    return d;\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float d = glassSdf(fragCoord);\n"
            + "    float aa = max(0.85, 0.55 * uDensity);\n"
            + "    if (d > aa) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "    float inside = 1.0 - smoothstep(-aa, aa, d);\n"
            + "    float depth = max(0.0, -d);\n"
            + "    float2 lo = float2(0.5);\n"
            + "    float2 hi = max(uGlassSize - float2(0.5), float2(1.0));\n"
            + "\n"
            + "    float bevelN = max(uBezelPx, 1.0);\n"
            + "    float rimCut = max(uRimPx * 2.8, 4.5 * uDensity);\n"
            + "    // Flat center optimization when outside beveled edge & rim highlights\n"
            + "    if (depth > (bevelN + rimCut) && inside > 0.995) {\n"
            + "        float3 cCol = float3(uBackdrop.eval(clamp(fragCoord, lo, hi)).rgb);\n"
            + "        float cLum = dot(cCol, float3(0.2126, 0.7152, 0.0722));\n"
            + "        cCol = clamp(mix(float3(cLum), cCol, 1.10), float3(0.0), float3(1.0));\n"
            + "        cCol = clamp(mix(cCol, uTint.rgb, clamp(uTint.a, 0.0, 0.82)), float3(0.0), float3(1.0));\n"
            + "        return half4(half3(cCol), half(1.0));\n"
            + "    }\n"
            + "\n"
            + "    float eps = max(1.0, 0.65 * uDensity);\n"
            + "    float gx = glassSdf(fragCoord + float2(eps, 0.0)) - glassSdf(fragCoord - float2(eps, 0.0));\n"
            + "    float gy = glassSdf(fragCoord + float2(0.0, eps)) - glassSdf(fragCoord - float2(0.0, eps));\n"
            + "    float gLen = max(length(float2(gx, gy)), 0.0001);\n"
            + "    float2 n = float2(gx, gy) / gLen;\n"
            + "\n"
            + "    // Physical Snell's law meniscus refraction strictly within the rounded bevel (center stays 1:1)\n"
            + "    float2 uv = fragCoord;\n"
            + "    float2 refrOff = float2(0.0);\n"
            + "    float bend = 0.0;\n"
            + "    if (depth < bevelN && uMaxShiftPx > 0.01) {\n"
            + "        float nCos = clamp((bevelN - depth) / bevelN, 0.0, 1.0);\n"
            + "        float nSin = sqrt(max(0.0, 1.0 - nCos * nCos));\n"
            + "        float3 normal3 = normalize(float3(n.x * nCos, n.y * nCos, nSin));\n"
            + "        float3 rVec = refract(float3(0.0, 0.0, -1.0), normal3, 1.0 / 1.48);\n"
            + "        float h = sqrt(max(0.0, depth * (2.0 * bevelN - depth)));\n"
            + "        float rLen = (h + 7.5 * bevelN) / max(0.08, -rVec.z);\n"
            + "        refrOff = rVec.xy * rLen * uMaxShiftPx;\n"
            + "        uv = clamp(fragCoord + refrOff, lo, hi);\n"
            + "        bend = nCos * nCos;\n"
            + "    }\n"
            + "\n"
            + "    float3 rgb;\n"
            + "    if (uRainbow > 0.005 && bend > 0.01 && dot(refrOff, refrOff) > 0.08) {\n"
            + "        float disp = 0.22 * uRainbow * bend;\n"
            + "        float2 cR = clamp(fragCoord + refrOff * (1.0 - disp), lo, hi);\n"
            + "        float2 cB = clamp(fragCoord + refrOff * (1.0 + disp), lo, hi);\n"
            + "        rgb = float3(uBackdrop.eval(cR).r, uBackdrop.eval(uv).g, uBackdrop.eval(cB).b);\n"
            + "    } else {\n"
            + "        rgb = float3(uBackdrop.eval(uv).rgb);\n"
            + "    }\n"
            + "\n"
            + "    float lum = dot(rgb, float3(0.2126, 0.7152, 0.0722));\n"
            + "    rgb = clamp(mix(float3(lum), rgb, 1.10), float3(0.0), float3(1.0));\n"
            + "    rgb = mix(rgb, uTint.rgb, clamp(uTint.a, 0.0, 0.82));\n"
            + "\n"
            + "    // iOS 26 directional two-lobe specular bevel (top-left bright rim + inward glow, bottom-right reflection, 0 on perpendicular sides)\n"
            + "    float facingTL = (n.x * -0.70710678) + (n.y * -0.70710678);\n"
            + "    float lobeTL = pow(max(facingTL, 0.0), 3.6);\n"
            + "    float lobeBR = pow(max(-facingTL, 0.0), 4.0);\n"
            + "    float hair = clamp(1.0 - abs(depth - 1.0) / max(1.6, 1.35 * uRimPx), 0.0, 1.0) * inside;\n"
            + "    float glowW = clamp(bevelN * 0.42, 2.5, 7.0 * uDensity);\n"
            + "    float glowIn = clamp((depth - 1.0) / 2.0, 0.0, 1.0);\n"
            + "    float glow = glowIn * pow(clamp(1.0 - max(0.0, depth - 2.0) / glowW, 0.0, 1.0), 1.5) * inside;\n"
            + "    float rimStrength = uLightBg > 0.5 ? 0.78 : 0.86;\n"
            + "    float spec = clamp((hair * (0.64 * (lobeTL + lobeBR) + 0.04) + glow * 0.14 * lobeTL) * rimStrength, 0.0, 0.92);\n"
            + "    rgb = mix(rgb, float3(1.0), spec);\n"
            + "\n"
            + "    if (uLightBg > 0.5) {\n"
            + "        float edgeDark = (1.0 - smoothstep(0.0, max(1.0, 0.85 * uDensity), depth)) * inside;\n"
            + "        rgb = mix(rgb, float3(0.08, 0.10, 0.16), edgeDark * 0.14);\n"
            + "    }\n"
            + "\n"
            + "    rgb = clamp(rgb, float3(0.0), float3(1.0));\n"
            + "    return half4(half3(rgb * inside), half(inside));\n"
            + "}\n";

    /**
     * Optical Active-Tab Magnifying Liquid Glass Droplet Shader (API 33+).
     */
    private static final String LIQUID_DROPLET_BUBBLE_AGSL =
            "uniform shader uContent;\n"
            + "uniform float2 uSize;\n"
            + "uniform float  uRadius;\n"
            + "uniform float  uBezelPx;\n"
            + "uniform float  uMaxShiftPx;\n"
            + "uniform float  uRainbow;\n"
            + "uniform float  uRimPx;\n"
            + "uniform float  uDensity;\n"
            + "uniform float  uLightBg;\n"
            + "uniform float  uLift;\n"
            + "\n"
            + "float sdRoundBox(float2 p, float2 b, float r) {\n"
            + "    float rr = min(r, min(b.x, b.y));\n"
            + "    float2 q = abs(p) - (b - float2(rr));\n"
            + "    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - rr;\n"
            + "}\n"
            + "\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 halfSz = uSize * 0.5;\n"
            + "    float2 p = fragCoord - halfSz;\n"
            + "    float d = sdRoundBox(p, halfSz, uRadius);\n"
            + "    float aa = max(0.85, 0.55 * uDensity);\n"
            + "    if (d > aa) return half4(0.0);\n"
            + "    float inside = 1.0 - smoothstep(-aa, aa, d);\n"
            + "    float depth = max(0.0, -d);\n"
            + "\n"
            + "    float eps = max(1.0, 0.65 * uDensity);\n"
            + "    float gx = sdRoundBox(p + float2(eps, 0.0), halfSz, uRadius) - sdRoundBox(p - float2(eps, 0.0), halfSz, uRadius);\n"
            + "    float gy = sdRoundBox(p + float2(0.0, eps), halfSz, uRadius) - sdRoundBox(p - float2(0.0, eps), halfSz, uRadius);\n"
            + "    float2 n = float2(gx, gy) / max(length(float2(gx, gy)), 0.0001);\n"
            + "\n"
            + "    float bevelN = max(uBezelPx, 1.0);\n"
            + "    float2 delta = float2(0.0);\n"
            + "    float bend = 0.0;\n"
            + "    if (depth < bevelN) {\n"
            + "        float nCos = clamp((bevelN - depth) / bevelN, 0.0, 1.0);\n"
            + "        float nSin = sqrt(max(0.0, 1.0 - nCos * nCos));\n"
            + "        float3 normal3 = normalize(float3(n.x * nCos, n.y * nCos, nSin));\n"
            + "        float3 rVec = refract(float3(0.0, 0.0, -1.0), normal3, 1.0 / 1.50);\n"
            + "        float h = sqrt(max(0.0, depth * (2.0 * bevelN - depth)));\n"
            + "        delta = rVec.xy * ((h + 7.5 * bevelN) / max(0.08, -rVec.z)) * (0.14 * max(0.25, uLift));\n"
            + "        bend = nCos;\n"
            + "    }\n"
            + "\n"
            + "    float2 lo = float2(0.5);\n"
            + "    float2 hi = max(uSize - float2(0.5), float2(1.0));\n"
            + "    float4 sampleG = float4(uContent.eval(clamp(fragCoord + delta, lo, hi)));\n"
            + "    float3 rgb;\n"
            + "    if (uRainbow > 0.005 && dot(delta, delta) > 0.04) {\n"
            + "        float disp = 0.14 * clamp(uRainbow, 0.0, 1.0);\n"
            + "        float r = uContent.eval(clamp(fragCoord + delta * (1.0 - disp), lo, hi)).r;\n"
            + "        float b = uContent.eval(clamp(fragCoord + delta * (1.0 + disp), lo, hi)).b;\n"
            + "        rgb = float3(r, sampleG.g, b);\n"
            + "    } else {\n"
            + "        rgb = sampleG.rgb;\n"
            + "    }\n"
            + "\n"
            + "    float facingTL = (n.x * -0.70710678) + (n.y * -0.70710678);\n"
            + "    float lobeTL = pow(max(facingTL, 0.0), 3.6);\n"
            + "    float lobeBR = pow(max(-facingTL, 0.0), 4.0);\n"
            + "    float hair = clamp(1.0 - abs(depth - 1.0) / 1.8, 0.0, 1.0) * inside;\n"
            + "    float edgeLift = smoothstep(bevelN, 0.0, depth) * 0.06;\n"
            + "    rgb = rgb + float3(edgeLift + hair * 0.35 * (lobeTL + lobeBR));\n"
            + "    float outA = clamp(max(sampleG.a, inside * (0.06 + edgeLift)), 0.0, 1.0) * inside;\n"
            + "    return half4(half3(clamp(rgb, float3(0.0), float3(1.0)) * inside), half(outA));\n"
            + "}\n";

    private HerGlassEngine() {}

    public static boolean isFullShaderGlassSupported() {
        return Build.VERSION.SDK_INT >= 33 && !HerTokConfig.isWeakPhoneMode() && !sInLiveRoom;
    }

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

    // ---- 120 FPS Adaptive Frame Budget Governor ----

    private static final class PerfGovernor implements Choreographer.FrameCallback {
        static final PerfGovernor INSTANCE = new PerfGovernor();

        private volatile int tier = 0; // 0=full, 1=no-rainbow, 2=no-refract, 3=no-blur
        private boolean running = false;
        private long lastFrameNanos = 0L;
        private long activeUntilMs = 0L;
        private float displayHz = 120f;
        private int slowStreak = 0;
        private int fastStreak = 0;
        private final WeakHashMap<View, Boolean> activeConsumers = new WeakHashMap<>();
        private final ArrayList<View> scratchInvalidate = new ArrayList<>(12);

        void notifyActiveDraw(View consumer) {
            if (consumer != null && !activeConsumers.containsKey(consumer)) {
                activeConsumers.put(consumer, Boolean.TRUE);
                try {
                    android.view.Display disp = consumer.getDisplay();
                    if (disp != null) {
                        float hz = disp.getRefreshRate();
                        if (hz >= 45f && hz <= 240f) displayHz = hz;
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "read refresh rate failed", t);
                }
            }
            long now = SystemClock.uptimeMillis();
            boolean activeInteraction = (now - sLastScrollPulseMs) < 900L || tier > 0;
            if (!activeInteraction) {
                return;
            }
            activeUntilMs = now + 450L;
            if (!running) {
                running = true;
                lastFrameNanos = 0L;
                try {
                    Choreographer.getInstance().postFrameCallback(this);
                } catch (Throwable t) {
                    running = false;
                    HerLog.w(TAG, "Choreographer start failed", t);
                }
            }
        }

        void reset() {
            tier = 0;
            slowStreak = 0;
            fastStreak = 0;
        }

        int getTier() {
            return tier;
        }

        boolean allowRainbow() {
            return tier < 1;
        }

        boolean allowRefraction() {
            return tier < 2;
        }

        boolean allowBlur() {
            return tier < 3;
        }

        @Override
        public void doFrame(long frameTimeNanos) {
            long now = SystemClock.uptimeMillis();
            if (now > activeUntilMs || !isFullShaderGlassSupported()) {
                running = false;
                lastFrameNanos = 0L;
                return;
            }
            if (lastFrameNanos > 0L) {
                float dtMs = (frameTimeNanos - lastFrameNanos) / 1_000_000f;
                // Never degrade 60Hz feeds on normal vsync jitter (~18-28ms); only soften heavy dispersion/blur on real sustained stalls.
                float slowCutMs = (displayHz < 75f) ? 18.5f : 17.5f;
                float fastCutMs = (displayHz < 75f) ? 16.0f : 14.5f;
                if (dtMs > 0.5f && dtMs < 95f) {
                    if (dtMs > slowCutMs) {
                        slowStreak++;
                        fastStreak = 0;
                        if (slowStreak >= 14 && tier < 3) {
                            tier++;
                            slowStreak = 0;
                            HerLog.i(TAG, "perf governor tuned tier=" + tier + " dtMs=" + Math.round(dtMs) + " hz=" + Math.round(displayHz));
                            invalidateRegistered();
                        }
                    } else if (dtMs <= fastCutMs) {
                        slowStreak = Math.max(0, slowStreak - 1);
                        fastStreak++;
                        if (tier > 0 && fastStreak >= 90) {
                            tier--;
                            fastStreak = 0;
                            HerLog.i(TAG, "perf governor recovered tier=" + tier);
                            invalidateRegistered();
                        }
                    }
                }
            }
            lastFrameNanos = frameTimeNanos;
            try {
                Choreographer.getInstance().postFrameCallback(this);
            } catch (Throwable t) {
                running = false;
                HerLog.w(TAG, "Choreographer reschedule failed", t);
            }
        }

        private void invalidateRegistered() {
            scratchInvalidate.clear();
            for (View v : activeConsumers.keySet()) {
                if (v != null && v.isAttachedToWindow() && v.isShown()) {
                    scratchInvalidate.add(v);
                }
            }
            for (int i = 0; i < scratchInvalidate.size(); i++) {
                scratchInvalidate.get(i).postInvalidateOnAnimation();
            }
            scratchInvalidate.clear();
        }
    }

    public static int getPerfTier() {
        return PerfGovernor.INSTANCE.getTier();
    }

    public static void resetPerfGovernor() {
        PerfGovernor.INSTANCE.reset();
    }

    public static float getEffectiveRainbow(float requested) {
        return PerfGovernor.INSTANCE.allowRainbow() ? requested : 0f;
    }

    public static float getEffectiveRefraction(float requested) {
        return requested;
    }

    public static float getEffectiveBlurDp(float requested) {
        int t = PerfGovernor.INSTANCE.getTier();
        if (t >= 2) return Math.min(requested, 3.0f);
        if (t == 1) return Math.min(requested, 8.0f);
        return requested;
    }

    /** Marks a view hierarchy (e.g. HerTok Studio or Settings) as immune from automatic sheet glassification. */
    public static void markSkipAutoGlass(View view) {
        if (view != null) {
            view.setTag(TAG_SKIP_AUTO_GLASS, Boolean.TRUE);
        }
    }

    private static boolean isExcludedAutoGlassActivity(String clsName) {
        if (clsName == null) return false;
        if (isLiveActivityName(clsName)) return true;
        return clsName.contains("HerTokStudio")
                || clsName.contains("HerPluginEditor")
                || clsName.contains("SettingContainerActivity")
                || clsName.contains("SettingNewVersionActivity");
    }

    private static boolean isSkipAutoGlassTree(View v) {
        if (v == null) return false;
        Context c = v.getContext();
        if (c instanceof Activity && isExcludedAutoGlassActivity(c.getClass().getName())) return true;
        if (v.getTag(TAG_SKIP_AUTO_GLASS) != null) return true;
        ViewParent cur = v.getParent();
        int guard = 0;
        while (cur instanceof View && guard++ < 32) {
            View pv = (View) cur;
            if (pv.getTag(TAG_SKIP_AUTO_GLASS) != null) return true;
            cur = pv.getParent();
        }
        return false;
    }

    // ---- Surface tagging & glass-in-glass guard ----

    private static final WeakHashMap<View, Boolean> LIVE_GLASS_SURFACES = new WeakHashMap<>();

    public static boolean isGlassSurface(View view) {
        return view != null && view.getTag(TAG_GLASS_SURFACE) != null;
    }

    public static void markGlassSurface(View view, boolean isGlass) {
        if (view == null) return;
        view.setTag(TAG_GLASS_SURFACE, isGlass ? Boolean.TRUE : null);
        if (isGlass) {
            LIVE_GLASS_SURFACES.put(view, Boolean.TRUE);
            propagateHasGlassDesc(view);
        } else {
            LIVE_GLASS_SURFACES.remove(view);
        }
    }

    private static void propagateHasGlassDesc(View view) {
        if (view == null) return;
        ViewParent p = view.getParent();
        int guard = 0;
        while (p instanceof View && guard++ < 64) {
            ((View) p).setTag(TAG_HAS_GLASS_DESC, Boolean.TRUE);
            p = p.getParent();
        }
    }

    private static void refreshGlassDescMarkersForHost(View host) {
        if (host == null || LIVE_GLASS_SURFACES.isEmpty()) return;
        for (View gv : LIVE_GLASS_SURFACES.keySet()) {
            if (gv != null && gv.isAttachedToWindow() && gv.getRootView() == host) {
                gv.setTag(TAG_GLASS_SURFACE, Boolean.TRUE);
                propagateHasGlassDesc(gv);
            }
        }
    }

    private static boolean hasGlassAncestor(View view) {
        if (view == null) return false;
        ViewParent p = view.getParent();
        int guard = 0;
        while (p instanceof View && guard++ < 48) {
            if (((View) p).getTag(TAG_GLASS_SURFACE) != null) return true;
            p = p.getParent();
        }
        return false;
    }

    // ---- Primary Host & Hierarchy Registration ----

    public static void registerPrimaryHost(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (isExcludedAutoGlassActivity(activity.getClass().getName())) return;
        sPrimaryHostActivity = new WeakReference<>(activity);
        Window w = activity.getWindow();
        View decor = w != null ? w.getDecorView() : null;
        if (decor != null) {
            sPrimaryHostRoot = new WeakReference<>(decor);
        }
        ensureHierarchyWatcher(activity);
    }

    public static void unregisterPrimaryHost(Activity activity) {
        if (activity == null) return;
        if (sPrimaryHostActivity.get() == activity) {
            sPrimaryHostActivity.clear();
            Window w = activity.getWindow();
            View decor = w != null ? w.getDecorView() : null;
            if (decor != null && sPrimaryHostRoot.get() == decor) {
                sPrimaryHostRoot.clear();
            }
        }
    }

    public static void notifyHostLayoutChanged() {
        if (Build.VERSION.SDK_INT < 33 || HerTokConfig.isWeakPhoneMode()) return;
        View root = sPrimaryHostRoot.get();
        if (root != null) {
            SharedWindowBackdrop.bumpGeneration(root);
        }
    }

    // ---- Isolated API 33+ RuntimeShader holder ----

    private static final class AgslShaders {
        final RuntimeShader dockShader = new RuntimeShader(LIQUID_METABALL_BRIDGE_AGSL);
        final RuntimeShader bubbleShader = new RuntimeShader(LIQUID_DROPLET_BUBBLE_AGSL);

        RenderEffect buildGlassEffect(
                float gw, float gh, float padX, float padY, float density,
                RectF barRect, float barRadius,
                RectF orbRect, float orbRadius, boolean hasOrb, float morphK,
                boolean lightBg, float blurPx, boolean fastBlur,
                float rainbow, float refraction, float veilAlpha,
                boolean lightVeilOnly) {
            float barH = Math.max(12f, barRect.height());
            boolean tallSheet = barH > 260f * density;
            float bezelPx = lightVeilOnly
                    ? Math.max(4f * density, Math.min(11f * density, barH * 0.22f))
                    : (tallSheet
                        ? Math.max(6f * density, Math.min(12f * density, barH * 0.08f))
                        : Math.max(5f * density, Math.min(12.5f * density, barH * 0.22f)));
            float refrIntensity = (tallSheet ? 0.42f : 0.78f) * Math.max(0f, Math.min(1.35f, refraction));
            float rimPx = Math.max(1.0f, 1.15f * density);

            dockShader.setFloatUniform("uGlassSize", gw, gh);
            dockShader.setFloatUniform("uBar",
                    barRect.centerX() + padX, barRect.centerY() + padY,
                    barRect.width() * 0.5f, barRect.height() * 0.5f);
            dockShader.setFloatUniform("uBarRad", barRadius);
            if (hasOrb && orbRect != null && !orbRect.isEmpty()) {
                dockShader.setFloatUniform("uOrb",
                        orbRect.centerX() + padX, orbRect.centerY() + padY,
                        orbRect.width() * 0.5f, orbRect.height() * 0.5f);
                dockShader.setFloatUniform("uOrbRad", orbRadius);
                dockShader.setFloatUniform("uHasOrb", 1f);
            } else {
                dockShader.setFloatUniform("uOrb", 0f, 0f, 1f, 1f);
                dockShader.setFloatUniform("uOrbRad", 1f);
                dockShader.setFloatUniform("uHasOrb", 0f);
            }
            dockShader.setFloatUniform("uMorphK", Math.max(0f, morphK));
            dockShader.setFloatUniform("uBezelPx", bezelPx);
            dockShader.setFloatUniform("uMaxShiftPx", refrIntensity);
            dockShader.setFloatUniform("uRainbow", rainbow);
            dockShader.setFloatUniform("uRimPx", rimPx);
            dockShader.setFloatUniform("uDensity", Math.max(1f, density));
            dockShader.setFloatUniform("uLightBg", lightBg ? 1f : 0f);
            dockShader.setFloatUniform("uBlurPx", 0f);
            dockShader.setFloatUniform("uBlurFast", 0f);

            if (lightVeilOnly || !tallSheet) {
                if (lightBg) {
                    dockShader.setFloatUniform("uTint", 0.96f, 0.97f, 0.99f, Math.min(0.24f, 0.12f + veilAlpha * 0.35f));
                } else if (lightVeilOnly) {
                    float glassFillA = Math.min(0.26f, 0.14f + veilAlpha * 0.45f);
                    dockShader.setFloatUniform("uTint", 0.56f, 0.62f, 0.74f, glassFillA);
                } else {
                    float glassFillA = Math.min(0.28f, 0.16f + veilAlpha * 0.45f);
                    dockShader.setFloatUniform("uTint", 0.11f, 0.13f, 0.18f, glassFillA);
                }
            } else if (lightBg) {
                dockShader.setFloatUniform("uTint", 0.97f, 0.98f, 1.0f, Math.min(0.68f, veilAlpha));
            } else {
                dockShader.setFloatUniform("uTint", 0.08f, 0.10f, 0.15f, Math.min(0.64f, veilAlpha));
            }
            return RenderEffect.createRuntimeShaderEffect(dockShader, "uBackdrop");
        }

        RenderEffect buildBubbleEffect(
                float bw, float bh, float radius, float density,
                boolean lightBg, float lift, float rainbow, float refraction) {
            float bezelPx = Math.max(2f * density, Math.min(bh * 0.22f, 8f * density));
            float maxShiftPx = Math.min(bh * 0.28f, 12f * density * Math.max(0.25f, refraction));
            float rimPx = Math.max(1.1f, 1.15f * density);

            bubbleShader.setFloatUniform("uSize", bw, bh);
            bubbleShader.setFloatUniform("uRadius", radius);
            bubbleShader.setFloatUniform("uBezelPx", bezelPx);
            bubbleShader.setFloatUniform("uMaxShiftPx", maxShiftPx);
            bubbleShader.setFloatUniform("uRainbow", rainbow);
            bubbleShader.setFloatUniform("uRimPx", rimPx);
            bubbleShader.setFloatUniform("uDensity", Math.max(1f, density));
            bubbleShader.setFloatUniform("uLightBg", lightBg ? 1f : 0f);
            bubbleShader.setFloatUniform("uLift", lift);
            return RenderEffect.createRuntimeShaderEffect(bubbleShader, "uContent");
        }
    }

    // ---- Shared Per-Window Backdrop (API 33+) ----

    private static final class SharedWindowBackdrop {
        private static final WeakHashMap<View, SharedWindowBackdrop> BY_ROOT = new WeakHashMap<>();
        private static final RectF BOUNDS_SCRATCH = new RectF();
        private static int[] ORDER_SCRATCH = new int[36];
        private static int sRecordingDepth = 0;

        // Per-recording consumer-localized spatial culling (replaces full-screen 0..rw x 0..rh walks!)
        private static final int MAX_REGIONS = 32;
        private static final float[] sRegL = new float[MAX_REGIONS];
        private static final float[] sRegT = new float[MAX_REGIONS];
        private static final float[] sRegR = new float[MAX_REGIONS];
        private static final float[] sRegB = new float[MAX_REGIONS];
        private static int sRegCount = 0;
        private static int sCurrentHostW = 0;
        private static int sCurrentHostH = 0;
        private static final java.util.Set<ViewGroup> MANUAL_WALK_GROUPS =
                Collections.newSetFromMap(new java.util.IdentityHashMap<>());

        private final WeakReference<View> rootRef;
        private final RenderNode underNode = new RenderNode("hertok-shared-under");
        private final ArrayList<SurfaceVideoCopy> videosHeld = new ArrayList<>(2);
        private final ArrayList<WeakReference<SurfaceView>> cachedSurfaces = new ArrayList<>(4);
        private final WeakHashMap<View, Boolean> consumers = new WeakHashMap<>();
        private final ArrayList<View> scratchConsumerList = new ArrayList<>(16);
        private final Rect regionVisScratch = new Rect();
        private final int[] regHostLoc = new int[2];
        private final int[] regConsLoc = new int[2];
        private final WindowWatcher watcher;

        private int hostW = -1, hostH = -1;
        private int underGen = 0;
        private int videoFrameGen = 0;
        private int recordedWatcherGen = -1;
        private int lastConsumerHash = 0;
        private long recordedAtMs = 0L;
        private long lastSurfaceScanMs = 0L;
        private long spacingMs = 14L;
        private boolean lastAllowVideo = false;
        private boolean lastLightBg = false;
        private boolean settlePosted = false;

        // Scratch recording state in host coordinates
        private static View sSkipExtra;
        private static boolean sAllowVideoNow;
        private static ArrayList<SurfaceVideoCopy> sCurrentVideos;

        private SharedWindowBackdrop(View root) {
            this.rootRef = new WeakReference<>(root);
            this.watcher = new WindowWatcher(root, this);
        }

        static SharedWindowBackdrop forHost(View hostRoot) {
            if (hostRoot == null) return null;
            SharedWindowBackdrop sb = BY_ROOT.get(hostRoot);
            if (sb == null) {
                sb = new SharedWindowBackdrop(hostRoot);
                BY_ROOT.put(hostRoot, sb);
            }
            return sb;
        }

        static void bumpGeneration(View hostRoot) {
            if (hostRoot == null) return;
            SharedWindowBackdrop sb = BY_ROOT.get(hostRoot);
            if (sb != null) {
                sb.watcher.generation++;
                sb.invalidateAllConsumers();
            }
        }

        static void pauseForConsumer(View consumer) {
            if (consumer == null) return;
            for (SharedWindowBackdrop sb : new ArrayList<>(BY_ROOT.values())) {
                if (sb != null) {
                    sb.unregisterConsumer(consumer);
                }
            }
        }

        static void invalidateConsumerRoot(View consumer) {
            if (consumer == null) return;
            View root = consumer.getRootView();
            SharedWindowBackdrop sb = BY_ROOT.get(root);
            if (sb != null) {
                sb.recordedWatcherGen = -1;
                sb.recordedAtMs = 0L;
                sb.lastConsumerHash = 0;
                for (int i = 0; i < sb.videosHeld.size(); i++) {
                    sb.videosHeld.get(i).stop();
                }
                sb.videosHeld.clear();
                SurfaceVideoCopy.clearLastGood();
                if (consumer.isAttachedToWindow()) {
                    consumer.postInvalidateOnAnimation();
                    consumer.postDelayed(consumer::invalidate, 60L);
                }
            }
        }

        static void notifyLiveTextureTick(View hostRoot) {
            if (hostRoot == null) return;
            SharedWindowBackdrop sb = BY_ROOT.get(hostRoot);
            if (sb != null && !sb.consumers.isEmpty()) {
                sb.videoFrameGen++;
                sb.invalidateAllConsumers();
            } else {
                HerNavStyler.onLiveBackdropUpdated();
            }
        }

        void notifyVideoCopyUpdated() {
            videoFrameGen++;
            invalidateAllConsumers();
        }

        void notifyFirstVideoFrame() {
            recordedWatcherGen = -1;
            recordedAtMs = 0L;
            videoFrameGen++;
            invalidateAllConsumers();
        }

        void registerConsumer(View consumer) {
            if (consumer == null) return;
            if (!consumers.containsKey(consumer)) {
                consumers.put(consumer, Boolean.TRUE);
                recordedWatcherGen = -1;
            }
            watcher.ensureAttached();
        }

        void unregisterConsumer(View consumer) {
            consumers.remove(consumer);
            if (consumers.isEmpty()) {
                watcher.detach();
                for (int i = 0; i < videosHeld.size(); i++) {
                    videosHeld.get(i).stop();
                }
                videosHeld.clear();
                SurfaceVideoCopy.stopAllIfIdle();
                recordedWatcherGen = -1;
                recordedAtMs = 0L;
            }
        }

        void invalidateAllConsumers() {
            scratchConsumerList.clear();
            for (View v : consumers.keySet()) {
                if (v != null && v.isAttachedToWindow() && v.isShown()) {
                    scratchConsumerList.add(v);
                }
            }
            for (int i = 0; i < scratchConsumerList.size(); i++) {
                scratchConsumerList.get(i).postInvalidateOnAnimation();
            }
            scratchConsumerList.clear();
        }

        void invalidateAllConsumersImmediate() {
            scratchConsumerList.clear();
            for (View v : consumers.keySet()) {
                if (v != null && v.isAttachedToWindow() && v.isShown()) {
                    scratchConsumerList.add(v);
                }
            }
            for (int i = 0; i < scratchConsumerList.size(); i++) {
                scratchConsumerList.get(i).invalidate();
            }
            scratchConsumerList.clear();
        }

        int ensureRecorded(View consumer, View skipExtra, boolean lightBg, boolean allowVideoCapture) {
            return ensureRecorded(consumer, skipExtra, lightBg, allowVideoCapture, false);
        }

        int ensureRecorded(View consumer, View skipExtra, boolean lightBg, boolean allowVideoCapture, boolean lightVeilOnly) {
            View host = rootRef.get();
            if (host == null || !host.isAttachedToWindow()) return underGen;
            int rw = host.getWidth();
            int rh = host.getHeight();
            if (rw < 4 || rh < 4) return underGen;

            registerConsumer(consumer);
            sLastAnyBackdropUseMs = SystemClock.uptimeMillis();
            long now = sLastAnyBackdropUseMs;
            int gen = watcher.generation;

            int regHash = computeActiveRegions(host, rw, rh);
            boolean geomChanged = !underNode.hasDisplayList()
                    || rw != hostW || rh != hostH
                    || allowVideoCapture != lastAllowVideo
                    || lightBg != lastLightBg
                    || regHash != lastConsumerHash;
            boolean tallSheetOpen = hasTallGlassConsumer();
            boolean activeSwipe = watcher.isScrollActive(now);
            long minSpacing = tallSheetOpen ? 85L : (activeSwipe ? 160L : 120L);
            long effectiveSpacing = Math.max(minSpacing, spacingMs);
            boolean due = gen != recordedWatcherGen || (now - recordedAtMs > (tallSheetOpen ? 1600L : 1100L));
            boolean canRecordNow = geomChanged || (due && (now - recordedAtMs >= effectiveSpacing));

            if (!canRecordNow && due && !settlePosted && consumer != null) {
                settlePosted = true;
                final View fCons = consumer;
                consumer.postOnAnimationDelayed(() -> {
                    settlePosted = false;
                    if (fCons.isAttachedToWindow() && fCons.isShown()) {
                        fCons.postInvalidateOnAnimation();
                    }
                }, Math.max(16L, effectiveSpacing));
            }

            if (sRecordingDepth == 0 && canRecordNow) {
                recordHostTree(host, skipExtra, rw, rh, gen, regHash, now, lightBg, allowVideoCapture);
            }

            if (allowVideoCapture && PerfGovernor.INSTANCE.allowRefraction()) {
                for (int i = 0; i < videosHeld.size(); i++) {
                    videosHeld.get(i).want(this);
                }
            } else if (!videosHeld.isEmpty()) {
                for (int i = 0; i < videosHeld.size(); i++) {
                    videosHeld.get(i).stop();
                }
                videosHeld.clear();
            }
            int vGen = lightVeilOnly ? (videoFrameGen / 3) : videoFrameGen;
            return underGen;
        }

        private int computeActiveRegions(View host, int rw, int rh) {
            float density = host.getResources() != null ? host.getResources().getDisplayMetrics().density : 3f;
            float margin = 44f * density;
            host.getLocationOnScreen(regHostLoc);
            int hx = regHostLoc[0];
            int hy = regHostLoc[1];
            int count = 0;
            int hash = 17;
            for (View v : consumers.keySet()) {
                if (v == null || !v.isAttachedToWindow() || !v.isShown()) continue;
                int vw = v.getWidth();
                int vh = v.getHeight();
                if (vw <= 2 || vh <= 2 || !v.getGlobalVisibleRect(regionVisScratch)) continue;
                v.getLocationOnScreen(regConsLoc);
                float rl = Math.max(0f, (regConsLoc[0] - hx) - margin);
                float rt = Math.max(0f, (regConsLoc[1] - hy) - margin);
                float rr = Math.min(rw, (regConsLoc[0] - hx) + vw + margin);
                float rb = Math.min(rh, (regConsLoc[1] - hy) + vh + margin);
                if (rr <= rl || rb <= rt) continue;
                if (count < MAX_REGIONS) {
                    sRegL[count] = rl;
                    sRegT[count] = rt;
                    sRegR[count] = rr;
                    sRegB[count] = rb;
                    count++;
                }
                hash = 31 * hash + (((int) rl) >> 4);
                hash = 31 * hash + (((int) rt) >> 4);
                hash = 31 * hash + (((int) rr) >> 4);
                hash = 31 * hash + (((int) rb) >> 4);
            }
            if (count == 0) {
                sRegL[0] = 0f;
                sRegT[0] = 0f;
                sRegR[0] = rw;
                sRegB[0] = rh;
                count = 1;
            }
            sRegCount = count;
            return hash;
        }

        boolean hasTallGlassConsumer() {
            int h = hostH;
            int w = hostW;
            if (h <= 0 || w <= 0) return false;
            for (View v : consumers.keySet()) {
                if (v != null && v.isAttachedToWindow() && v.isShown()
                        && v.getHeight() >= h * 0.36f && v.getWidth() >= w * 0.65f) {
                    return true;
                }
            }
            return false;
        }

        RenderNode getUnderNode() {
            return underNode;
        }

        int getCombinedGen() {
            return underGen;
        }

        private void recordHostTree(
                View host, View skipExtra, int rw, int rh,
                int gen, int regHash, long now, boolean lightBg, boolean allowVideoCapture) {
            long t0 = System.nanoTime();
            hostW = rw;
            hostH = rh;
            recordedWatcherGen = gen;
            lastConsumerHash = regHash;
            recordedAtMs = now;
            lastAllowVideo = allowVideoCapture;
            lastLightBg = lightBg;

            buildManualWalkSet(host, skipExtra, now);
            underNode.setPosition(0, 0, rw, rh);
            RecordingCanvas rc = underNode.beginRecording(rw, rh);
            sRecordingDepth++;
            sCurrentHostW = rw;
            sCurrentHostH = rh;
            try {
                rc.drawColor(lightBg ? 0xFFF4F7FC : 0xFF07090F);
                sSkipExtra = skipExtra;
                sAllowVideoNow = allowVideoCapture;
                videosHeld.clear();
                sCurrentVideos = videosHeld;

                if (host instanceof ViewGroup) {
                    drawManual(rc, (ViewGroup) host, 0f, 0f);
                } else {
                    host.draw(rc);
                }
                underGen++;
            } catch (Throwable t) {
                HerLog.w(TAG, "recordHostTree failed", t);
            } finally {
                sCurrentHostW = 0;
                sCurrentHostH = 0;
                sCurrentVideos = null;
                sSkipExtra = null;
                MANUAL_WALK_GROUPS.clear();
                sRecordingDepth--;
                underNode.endRecording();
                float tookMs = (System.nanoTime() - t0) / 1e6f;
                spacingMs = tookMs > 6.5f
                        ? Math.min(48L, spacingMs + 8L)
                        : Math.max(8L, spacingMs - 4L);
            }
        }

        private void buildManualWalkSet(View host, View skipExtra, long now) {
            MANUAL_WALK_GROUPS.clear();
            if (host instanceof ViewGroup) {
                MANUAL_WALK_GROUPS.add((ViewGroup) host);
            }
            if (!LIVE_GLASS_SURFACES.isEmpty()) {
                for (View gv : LIVE_GLASS_SURFACES.keySet()) {
                    if (gv != null && gv.isAttachedToWindow() && gv.getRootView() == host) {
                        gv.setTag(TAG_GLASS_SURFACE, Boolean.TRUE);
                        markAncestorsForManualWalk(gv, host);
                    }
                }
            }
            if (skipExtra != null && skipExtra.isAttachedToWindow() && skipExtra.getRootView() == host) {
                markAncestorsForManualWalk(skipExtra, host);
            }
            boolean hasValidCached = false;
            for (int i = cachedSurfaces.size() - 1; i >= 0; i--) {
                SurfaceView sv = cachedSurfaces.get(i).get();
                if (sv != null && sv.isAttachedToWindow() && sv.getRootView() == host && sv.isShown()) {
                    hasValidCached = true;
                    break;
                }
            }
            long scanGap = (watcher.isScrollActive(now) && !hasValidCached) ? 600L : 1500L;
            if (!hasValidCached || now - lastSurfaceScanMs > scanGap) {
                lastSurfaceScanMs = now;
                cachedSurfaces.clear();
                if (host instanceof ViewGroup) {
                    scanSurfaceViews((ViewGroup) host, 0, new int[]{600});
                }
            }
            for (int i = cachedSurfaces.size() - 1; i >= 0; i--) {
                SurfaceView sv = cachedSurfaces.get(i).get();
                if (sv != null && sv.isAttachedToWindow() && sv.getRootView() == host) {
                    markAncestorsForManualWalk(sv, host);
                }
            }
            SurfaceView known = sActiveSurfaceView.get();
            if (known != null && known.isAttachedToWindow() && known.getRootView() == host) {
                markAncestorsForManualWalk(known, host);
            }
        }

        private static void markAncestorsForManualWalk(View leaf, View stopAt) {
            ViewParent p = leaf.getParent();
            int guard = 0;
            while (p instanceof ViewGroup && guard++ < 48) {
                ViewGroup vg = (ViewGroup) p;
                MANUAL_WALK_GROUPS.add(vg);
                if (vg == stopAt) break;
                p = vg.getParent();
            }
        }

        private void scanSurfaceViews(ViewGroup group, int depth, int[] budget) {
            if (group == null || depth > 28 || budget[0]-- <= 0) return;
            for (int i = 0; i < group.getChildCount(); i++) {
                View ch = group.getChildAt(i);
                if (ch == null || ch.getVisibility() != View.VISIBLE || ch.getAlpha() <= 0.01f) continue;
                if (ch instanceof SurfaceView) {
                    cachedSurfaces.add(new WeakReference<>((SurfaceView) ch));
                } else if (ch instanceof ViewGroup) {
                    scanSurfaceViews((ViewGroup) ch, depth + 1, budget);
                }
            }
        }

        private static boolean isSystemBarDecorView(View v) {
            int id = v.getId();
            return id == android.R.id.statusBarBackground || id == android.R.id.navigationBarBackground;
        }

        private static boolean intersectsActiveRegion(float l, float t, float r, float b) {
            for (int i = 0; i < sRegCount; i++) {
                if (l < sRegR[i] && r > sRegL[i] && t < sRegB[i] && b > sRegT[i]) {
                    return true;
                }
            }
            return false;
        }

        private static boolean reaches(View view, float x, float y) {
            return intersectsActiveRegion(x, y, x + view.getWidth(), y + view.getHeight());
        }

        private static void drawChild(Canvas canvas, ViewGroup group, View child, float ox, float oy) {
            if (child == null || child == sSkipExtra || isGlassSurface(child) || isSystemBarDecorView(child)) return;
            if (child.getVisibility() != View.VISIBLE || child.getAlpha() <= 0.01f
                    || child.getWidth() <= 0 || child.getHeight() <= 0) return;

            float cx = ox + child.getLeft() - group.getScrollX() + child.getTranslationX();
            float cy = oy + child.getTop() - group.getScrollY() + child.getTranslationY();

            Matrix mat = child.getMatrix();
            if (mat.isIdentity()) {
                if (!reaches(child, cx, cy)) return;
            } else {
                BOUNDS_SCRATCH.set(0f, 0f, child.getWidth(), child.getHeight());
                mat.mapRect(BOUNDS_SCRATCH);
                float bx = ox + child.getLeft() - group.getScrollX();
                float by = oy + child.getTop() - group.getScrollY();
                if (!intersectsActiveRegion(
                        bx + BOUNDS_SCRATCH.left, by + BOUNDS_SCRATCH.top,
                        bx + BOUNDS_SCRATCH.right, by + BOUNDS_SCRATCH.bottom)) {
                    return;
                }
            }

            int saved = canvas.save();
            canvas.translate(child.getLeft() - group.getScrollX(), child.getTop() - group.getScrollY());
            if (!mat.isIdentity()) canvas.concat(mat);

            if (child instanceof SurfaceView) {
                if (sAllowVideoNow) {
                    SurfaceVideoCopy copy = SurfaceVideoCopy.of((SurfaceView) child);
                    copy.draw(canvas);
                    float svScreenBot = cy + child.getHeight() * child.getScaleY();
                    if (sCurrentHostH > 0) {
                        copy.drawBottomExtensionIfNeeded(
                                canvas, child.getWidth(), child.getHeight(),
                                svScreenBot, sCurrentHostH, sRegT, sRegB, sRegCount);
                    }
                    if (sCurrentVideos != null && !sCurrentVideos.contains(copy)) {
                        sCurrentVideos.add(copy);
                    }
                }
                canvas.restoreToCount(saved);
                return;
            }

            if (child instanceof ImageView && sAllowVideoNow && sCurrentHostW > 0 && sCurrentHostH > 0
                    && (sCurrentVideos == null || sCurrentVideos.isEmpty())
                    && (sActiveSurfaceView.get() == null || !sActiveSurfaceView.get().isShown())
                    && ((ImageView) child).getDrawable() != null
                    && child.getWidth() >= sCurrentHostW * 0.85f && child.getHeight() >= sCurrentHostH * 0.42f) {
                float sy = child.getScaleY();
                float imgBot = cy + child.getHeight() * sy;
                if (cy < sCurrentHostH * 0.28f && imgBot >= sCurrentHostH * 0.72f && imgBot < sCurrentHostH - 5f) {
                    child.draw(canvas);
                    float extStart = child.getHeight();
                    float extEnd = (sCurrentHostH - cy) / Math.max(0.25f, sy);
                    if (extEnd > extStart + 2f) {
                        int es = canvas.save();
                        canvas.clipRect(0f, extStart, child.getWidth(), extEnd);
                        canvas.drawColor(0xF007090F);
                        canvas.restoreToCount(es);
                    }
                    canvas.restoreToCount(saved);
                    return;
                }
            }

            if (child.getAlpha() < 0.99f) {
                canvas.saveLayerAlpha(0f, 0f, child.getWidth(), child.getHeight(), Math.round(child.getAlpha() * 255f));
            }
            if (child instanceof ViewGroup && MANUAL_WALK_GROUPS.contains((ViewGroup) child)) {
                drawManual(canvas, (ViewGroup) child, cx, cy);
            } else {
                child.draw(canvas);
            }
            canvas.restoreToCount(saved);
        }

        private static void drawManual(Canvas canvas, ViewGroup group, float ox, float oy) {
            Drawable bg = group.getBackground();
            if (bg != null) bg.draw(canvas);
            int count = group.getChildCount();
            if (count == 0) return;
            if (ORDER_SCRATCH.length < count) ORDER_SCRATCH = new int[count];
            int[] order = ORDER_SCRATCH;
            for (int i = 0; i < count; i++) order[i] = i;
            for (int i = 1; i < count; i++) {
                int idx = order[i];
                float zi = group.getChildAt(idx).getZ();
                int j = i - 1;
                while (j >= 0) {
                    int prev = order[j];
                    float zj = group.getChildAt(prev).getZ();
                    if (zj < zi || (zj == zi && prev < idx)) break;
                    order[j + 1] = prev;
                    j--;
                }
                order[j + 1] = idx;
            }
            for (int i = 0; i < count; i++) {
                drawChild(canvas, group, group.getChildAt(order[i]), ox, oy);
            }
        }

        private static final class WindowWatcher
                implements ViewTreeObserver.OnGlobalLayoutListener,
                        ViewTreeObserver.OnScrollChangedListener {
            private final WeakReference<View> rootRef;
            private final WeakReference<SharedWindowBackdrop> hostRef;
            int generation = 0;
            private boolean attached = false;

            WindowWatcher(View root, SharedWindowBackdrop host) {
                this.rootRef = new WeakReference<>(root);
                this.hostRef = new WeakReference<>(host);
            }

            void ensureAttached() {
                if (attached) return;
                View root = rootRef.get();
                if (root == null) return;
                try {
                    ViewTreeObserver vto = root.getViewTreeObserver();
                    if (vto.isAlive()) {
                        vto.addOnGlobalLayoutListener(this);
                        vto.addOnScrollChangedListener(this);
                        attached = true;
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "attach WindowWatcher failed", t);
                }
            }

            void detach() {
                if (!attached) return;
                attached = false;
                View root = rootRef.get();
                if (root == null) return;
                try {
                    ViewTreeObserver vto = root.getViewTreeObserver();
                    if (vto.isAlive()) {
                        vto.removeOnGlobalLayoutListener(this);
                        vto.removeOnScrollChangedListener(this);
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "detach WindowWatcher failed", t);
                }
            }

            private long lastLayoutMs = 0L;
            private long lastScrollMs = 0L;
            private long lastScrollActivityMs = 0L;

            boolean isScrollActive(long now) {
                return (now - sLastScrollPulseMs) < 420L || (now - lastScrollActivityMs) < 420L;
            }

            void pulseFromInput(boolean immediate) {
                try {
                    SharedWindowBackdrop sb = hostRef.get();
                    if (sb == null || sb.consumers.isEmpty()) return;
                    long now = SystemClock.uptimeMillis();
                    lastScrollActivityMs = now;
                    sb.lastSurfaceScanMs = 0L;
                    if (now - lastScrollMs < 24L) return;
                    lastScrollMs = now;
                    generation++;
                    if (immediate && sRecordingDepth == 0) {
                        sb.invalidateAllConsumersImmediate();
                    } else {
                        sb.invalidateAllConsumers();
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "pulseFromInput failed", t);
                }
            }

            @Override
            public void onGlobalLayout() {
                try {
                    SharedWindowBackdrop sb = hostRef.get();
                    if (sb == null || sb.consumers.isEmpty()) {
                        detach();
                        return;
                    }
                    sb.lastSurfaceScanMs = 0L;
                    long now = SystemClock.uptimeMillis();
                    if (now - sLastAnyBackdropUseMs > 1800L) return;
                    long minGap = isScrollActive(now) ? 44L : 110L;
                    if (now - lastLayoutMs < minGap) return;
                    lastLayoutMs = now;
                    generation++;
                    if (sRecordingDepth > 0) {
                        sb.invalidateAllConsumers();
                    } else {
                        sb.invalidateAllConsumersImmediate();
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "onGlobalLayout watcher failed", t);
                }
            }

            @Override
            public void onScrollChanged() {
                onWindowChanged();
            }

            private void onWindowChanged() {
                try {
                    SharedWindowBackdrop sb = hostRef.get();
                    if (sb == null || sb.consumers.isEmpty()) {
                        detach();
                        return;
                    }
                    long now = SystemClock.uptimeMillis();
                    lastScrollActivityMs = now;
                    if (now - sLastAnyBackdropUseMs > 1800L) {
                        return;
                    }
                    if (now - lastScrollMs < 32L) return;
                    lastScrollMs = now;
                    generation++;
                    if (sRecordingDepth > 0) {
                        sb.invalidateAllConsumers();
                    } else {
                        sb.invalidateAllConsumersImmediate();
                    }
                } catch (Throwable t) {
                    HerLog.w(TAG, "onScrollChanged watcher failed", t);
                }
            }
        }
    }

    /**
     * Async PixelCopy for an intersecting SurfaceView ONLY.
     */
    private static final class SurfaceVideoCopy {
        private static final WeakHashMap<SurfaceView, SurfaceVideoCopy> ALL = new WeakHashMap<>();
        private static final int COPY_WIDTH = 144;
        private static volatile SurfaceVideoCopy sLastGood;

        private final WeakReference<SurfaceView> svRef;
        private final RenderNode node = new RenderNode("hertok-video-copy");
        private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint extPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix extMat = new Matrix();
        private final RectF extSrc = new RectF();
        private final RectF extDst = new RectF();
        private final Rect dstRect = new Rect();
        private volatile WeakReference<SharedWindowBackdrop> notifyHost = new WeakReference<>(null);
        private final Bitmap[] bitmaps = new Bitmap[2];
        private int bmpIdx = 0;
        private volatile Bitmap latestSampleBmp;
        private volatile float contentBottomFrac = 1.0f;
        private long lastWantedMs = 0L;
        private boolean busy = false;
        private boolean scheduled = false;
        private final Runnable takeTask = this::take;

        private int lastFrameSig = 0;
        private String lastMeasuredAid = "";
        private long lastMeasureMs = 0L;
        private LinearGradient extGrad;
        private int extGradColor = 0;
        private float extGradStartY = -1f, extGradEndY = -1f;

        private SurfaceVideoCopy(SurfaceView sv) {
            this.svRef = new WeakReference<>(sv);
            this.extPaint.setAlpha(205);
        }

        static SurfaceVideoCopy of(SurfaceView sv) {
            SurfaceVideoCopy vc = ALL.get(sv);
            if (vc == null) {
                vc = new SurfaceVideoCopy(sv);
                ALL.put(sv, vc);
            }
            return vc;
        }

        static void clearLastGood() {
            sLastGood = null;
            for (SurfaceVideoCopy vc : new ArrayList<>(ALL.values())) {
                if (vc != null) vc.lastFrameSig = 0;
            }
        }

        static void stopAllIfIdle() {
            for (SurfaceVideoCopy vc : new ArrayList<>(ALL.values())) {
                if (vc != null) vc.stop();
            }
        }

        void want(SharedWindowBackdrop host) {
            this.notifyHost = new WeakReference<>(host);
            lastWantedMs = SystemClock.uptimeMillis();
            if (!scheduled && !busy) {
                scheduled = true;
                MAIN.post(takeTask);
            }
        }

        void stop() {
            lastWantedMs = 0L;
            scheduled = false;
            MAIN.removeCallbacks(takeTask);
        }

        void draw(Canvas canvas) {
            SurfaceView sv = svRef.get();
            if (sv == null || sv.getWidth() <= 0 || sv.getHeight() <= 0) return;
            lastWantedMs = SystemClock.uptimeMillis();
            int sw = sv.getWidth();
            int sh = sv.getHeight();
            node.setPosition(0, 0, sw, sh);
            if (!scheduled && !busy) {
                scheduled = true;
                MAIN.post(takeTask);
            }
            if (node.hasDisplayList()) {
                canvas.drawRenderNode(node);
            }
        }

        void drawBottomExtensionIfNeeded(
                Canvas canvas, int vw, int vh, float svScreenBot, int hostH,
                float[] regT, float[] regB, int regCount) {
            Bitmap samp = latestSampleBmp;
            if (samp == null || samp.isRecycled() || vw <= 2 || vh <= 2 || hostH <= 0) return;

            float bottomDockTop = Float.MAX_VALUE;
            for (int i = 0; i < regCount; i++) {
                float rH = regB[i] - regT[i];
                if (regB[i] > hostH * 0.74f && rH < hostH * 0.34f && regT[i] < bottomDockTop) {
                    bottomDockTop = regT[i];
                }
            }
            if (bottomDockTop == Float.MAX_VALUE) return;

            boolean containerEndsAboveBottom = svScreenBot < (hostH - 6f);
            boolean letterboxBottom = contentBottomFrac < 0.94f;
            if (!containerEndsAboveBottom && !letterboxBottom) return;

            float svScreenTop = svScreenBot - vh;
            float dockTopLocal = bottomDockTop - svScreenTop;
            float contentBotLocal = vh * Math.max(0.45f, Math.min(1.0f, contentBottomFrac));
            float startLocalY = containerEndsAboveBottom
                    ? (letterboxBottom ? Math.min(vh, Math.max(contentBotLocal, dockTopLocal)) : vh)
                    : Math.max(contentBotLocal, dockTopLocal);
            float endLocalY = hostH - svScreenTop;
            if (endLocalY <= startLocalY + 2f) return;

            int sw = samp.getWidth();
            int sh = samp.getHeight();
            int srcY = Math.max(1, Math.min(sh - 1, Math.round(sh * contentBottomFrac) - 2));
            int pL = samp.getPixel(Math.max(0, sw / 4), srcY);
            int pM = samp.getPixel(Math.max(0, sw / 2), srcY);
            int pR = samp.getPixel(Math.max(0, (sw * 3) / 4), srcY);
            int avgR = ((Color.red(pL) + Color.red(pM) + Color.red(pR)) / 3) * 45 / 100;
            int avgG = ((Color.green(pL) + Color.green(pM) + Color.green(pR)) / 3) * 45 / 100;
            int avgB = ((Color.blue(pL) + Color.blue(pM) + Color.blue(pR)) / 3) * 45 / 100;
            int topWash = Color.argb(232, Math.max(7, avgR), Math.max(9, avgG), Math.max(15, avgB));
            if (extGrad == null || extGradColor != topWash
                    || Math.abs(extGradStartY - startLocalY) > 1f
                    || Math.abs(extGradEndY - endLocalY) > 1f) {
                extGradColor = topWash;
                extGradStartY = startLocalY;
                extGradEndY = endLocalY;
                extGrad = new LinearGradient(0f, startLocalY, 0f, endLocalY, topWash, 0xF207090F, Shader.TileMode.CLAMP);
            }
            extPaint.setAlpha(255);
            extPaint.setShader(extGrad);
            int save = canvas.save();
            canvas.drawRect(0f, startLocalY, vw, endLocalY, extPaint);
            canvas.restoreToCount(save);
            extPaint.setShader(null);
        }

        private void take() {
            scheduled = false;
            if (!isFullShaderGlassSupported() || busy) return;
            long now = SystemClock.uptimeMillis();
            if (now - sLastAnyBackdropUseMs > 1200L || now - lastWantedMs > 1200L) return;
            if (node.hasDisplayList() && (now < sTransitionPauseUntilMs || (now - sLastScrollPulseMs) < 120L)) {
                scheduleNext();
                return;
            }
            SurfaceView sv = svRef.get();
            if (sv == null || !sv.isAttachedToWindow() || !sv.isShown()) return;
            int vw = sv.getWidth();
            int vh = sv.getHeight();
            if (vw < 16 || vh < 16) return;
            SurfaceHolder holder = sv.getHolder();
            Surface surface = holder != null ? holder.getSurface() : null;
            if (surface == null || !surface.isValid()) {
                scheduleNext();
                return;
            }
            int bh = Math.max(2, Math.round(COPY_WIDTH * vh / (float) vw));
            int writeIdx = bmpIdx ^ 1;
            Bitmap buf = bitmaps[writeIdx];
            if (buf == null || buf.isRecycled() || buf.getWidth() != COPY_WIDTH || buf.getHeight() != bh) {
                buf = Bitmap.createBitmap(COPY_WIDTH, bh, Bitmap.Config.ARGB_8888);
                bitmaps[writeIdx] = buf;
            }
            final Bitmap target = buf;
            final String captureAid = sActiveAid;
            busy = true;
            try {
                PixelCopy.request(sv, target, result -> {
                    if (result == PixelCopy.SUCCESS) {
                        final boolean stillSameVideo = captureAid.isEmpty() || captureAid.equals(sActiveAid);
                        final long doneMs = SystemClock.uptimeMillis();
                        final boolean needStats = !captureAid.equals(lastMeasuredAid)
                                || (doneMs - lastMeasureMs) >= 1800L;
                        final float measuredBotFrac = needStats
                                ? measureContentBottomFraction(target)
                                : contentBottomFrac;
                        final int sig = sampleQuickSignature(target);
                        if (stillSameVideo && needStats) {
                            updateBottomLuminance(target);
                            sAmbientSample = target;
                        }
                        MAIN.post(() -> {
                            busy = false;
                            bmpIdx = writeIdx;
                            if (needStats) {
                                contentBottomFrac = measuredBotFrac;
                                lastMeasuredAid = captureAid;
                                lastMeasureMs = doneMs;
                            } else if (stillSameVideo) {
                                sAmbientSample = target;
                            }
                            latestSampleBmp = target;
                            boolean hadList = node.hasDisplayList();
                            boolean changed = !hadList || sig != lastFrameSig;
                            lastFrameSig = sig;
                            SurfaceView curSv = svRef.get();
                            if (changed && curSv != null && curSv.isAttachedToWindow() && !target.isRecycled()) {
                                int cw = Math.max(1, curSv.getWidth());
                                int ch = Math.max(1, curSv.getHeight());
                                node.setPosition(0, 0, cw, ch);
                                RecordingCanvas rc = node.beginRecording(cw, ch);
                                dstRect.set(0, 0, cw, ch);
                                rc.drawBitmap(target, null, dstRect, bmpPaint);
                                node.endRecording();
                                sLastGood = this;
                                SharedWindowBackdrop sb = notifyHost.get();
                                if (sb != null) {
                                    if (!hadList) {
                                        sb.notifyFirstVideoFrame();
                                    } else {
                                        sb.notifyVideoCopyUpdated();
                                    }
                                }
                            }
                            scheduleNext();
                        });
                    } else {
                        MAIN.post(() -> {
                            busy = false;
                            scheduleNext();
                        });
                    }
                }, getCopyHandler());
            } catch (Throwable t) {
                busy = false;
                HerLog.w(TAG, "PixelCopy request failed", t);
                scheduleNext();
            }
        }

        private void scheduleNext() {
            long now = SystemClock.uptimeMillis();
            if (scheduled || (now - sLastAnyBackdropUseMs > 1200L) || (now - lastWantedMs > 1200L)) return;
            scheduled = true;
            long delay = sPlayerActive ? 115L : 320L;
            MAIN.postDelayed(takeTask, delay);
        }

        private static int sampleQuickSignature(Bitmap b) {
            int w = b.getWidth(), h = b.getHeight();
            if (w < 8 || h < 8) return 0;
            int c0 = b.getPixel(w >> 1, h >> 2) & 0xF8F8F8F8;
            int c1 = b.getPixel(w >> 1, h >> 1) & 0xF8F8F8F8;
            int c2 = b.getPixel(w >> 1, (h * 3) >> 2) & 0xF8F8F8F8;
            int hash = ((17 * 31 + c0) * 31 + c1) * 31 + c2;
            return hash == 0 ? 1 : hash;
        }
    }

    // ---- Per-Dock RenderNode consumer (shares SharedWindowBackdrop) ----

    private static final class DockRendererApi33 {
        private final RenderNode blurNode = new RenderNode("hertok-dock-blur");
        private final RenderNode glassNode = new RenderNode("hertok-dock-glass");
        private final RenderNode contentNode = new RenderNode("hertok-dock-content");
        private final RenderNode bubbleNode = new RenderNode("hertok-dock-bubble");
        private final RenderNode previewUnderNode = new RenderNode("hertok-preview-under");
        private final Outline clipOutline = new Outline();
        private final Paint previewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] dockLoc = new int[2];
        private final int[] hostLoc = new int[2];
        private final Rect visRect = new Rect();
        private final AgslShaders shaders = new AgslShaders();
        private boolean agslFailed = false;
        private float appliedPreviewBlur = -1f;
        private float appliedLiveBlur = -1f;

        private int lastGw = -1, lastGh = -1, lastGen = -1;
        private int lastPadL = -1, lastPadT = -1;
        private float lastRelX = Float.NaN, lastRelY = Float.NaN;
        private float lastBlur = -1f, lastRainbow = -1f, lastRefract = -1f, lastVeil = -1f;
        private boolean lastFastBlur = false;
        private float lastBarL = Float.NaN, lastBarT = Float.NaN, lastBarR = Float.NaN, lastBarB = Float.NaN, lastBarRad = -1f;
        private boolean lastHasOrb = false, lastLight = false, lastPreview = false;
        private float lastOrbL = Float.NaN, lastOrbT = Float.NaN, lastOrbR = Float.NaN, lastOrbB = Float.NaN, lastOrbRad = -1f, lastMorphK = -1f;

        boolean drawDockGlass(
                Canvas canvas, View dockView, View skipBar,
                float viewW, float viewH, float density,
                RectF barRect, float barRadius,
                RectF orbRect, float orbRadius, boolean hasOrb, float morphK,
                boolean lightBg, boolean previewMode, boolean allowVideoCapture) {
            if (!canvas.isHardwareAccelerated() || viewW < 4f || viewH < 4f) return false;
            if (!previewMode) {
                if (!dockView.isAttachedToWindow() || dockView.getVisibility() != View.VISIBLE
                        || dockView.getAlpha() <= 0.01f || !dockView.getGlobalVisibleRect(visRect)) {
                    return false;
                }
            }

            PerfGovernor gov = PerfGovernor.INSTANCE;
            if (!previewMode) gov.notifyActiveDraw(dockView);

            float blurDp = previewMode ? HerTokConfig.getGlassBlurDp() : getEffectiveBlurDp(HerTokConfig.getGlassBlurDp());
            float blurPx = blurDp * density;
            float rainbow = previewMode ? (HerTokConfig.getGlassRainbowPct() / 100f) : getEffectiveRainbow(HerTokConfig.getGlassRainbowPct() / 100f);
            float refraction = previewMode ? (HerTokConfig.getGlassRefractionPct() / 100f) : getEffectiveRefraction(HerTokConfig.getGlassRefractionPct() / 100f);
            float glassAlphaFrac = Math.max(0.20f, Math.min(0.95f, HerTokConfig.getGlassAlpha() / 100f));

            // Tight AA pad expanded only when Split "+" orb drags outside dock bounds
            float basePad = Math.round(10f * density);
            float extraL = Math.max(0f, hasOrb && orbRect != null ? -orbRect.left : 0f);
            float extraT = Math.max(0f, hasOrb && orbRect != null ? -orbRect.top : 0f);
            float extraR = Math.max(0f, hasOrb && orbRect != null ? orbRect.right - viewW : 0f);
            float extraB = Math.max(0f, hasOrb && orbRect != null ? orbRect.bottom - viewH : 0f);
            int padL = Math.round(basePad + extraL);
            int padT = Math.round(basePad + extraT);
            int padR = Math.round(basePad + extraR);
            int padB = Math.round(basePad + extraB);
            int gw = Math.round(viewW) + padL + padR;
            int gh = Math.round(viewH) + padT + padB;

            RenderNode underNode;
            SharedWindowBackdrop activeSb = null;
            int combinedGen;
            float relX, relY;
            if (previewMode) {
                int margin = Math.max(Math.round(36f * density), Math.round(blurPx * 2f + 16f * density));
                int sw = Math.round(viewW) + 2 * margin;
                int sh = Math.round(viewH) + 2 * margin;
                previewUnderNode.setPosition(0, 0, sw, sh);
                if (Math.abs(blurPx - appliedPreviewBlur) > 0.35f) {
                    appliedPreviewBlur = blurPx;
                    previewUnderNode.setRenderEffect(blurPx > 0.35f
                            ? RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)
                            : null);
                }
                RecordingCanvas rc = previewUnderNode.beginRecording(sw, sh);
                rc.drawColor(lightBg ? 0xFFF2F5FA : 0xFF0E121B);
                rc.translate(margin, margin);
                drawPreviewBackdropContent(rc, viewW, viewH, density, lightBg, previewPaint);
                previewUnderNode.endRecording();
                underNode = previewUnderNode;
                relX = margin;
                relY = margin;
                combinedGen = -1;
            } else {
                View root = dockView.getRootView();
                if (root == null || root == dockView) return false;
                markGlassSurface(dockView, true);
                if (skipBar != null) markGlassSurface(skipBar, true);
                SharedWindowBackdrop sb = SharedWindowBackdrop.forHost(root);
                if (sb == null) return false;
                activeSb = sb;
                combinedGen = sb.ensureRecorded(dockView, skipBar, lightBg, allowVideoCapture);
                underNode = sb.getUnderNode();
                if (underNode == null || !underNode.hasDisplayList()) return false;
                dockView.getLocationOnScreen(dockLoc);
                root.getLocationOnScreen(hostLoc);
                relX = dockLoc[0] - hostLoc[0];
                relY = dockLoc[1] - hostLoc[1];
            }

            if (agslFailed) {
                return false;
            }
            try {
                float veilAlpha = lightBg
                        ? (0.14f + 0.16f * Math.max(0f, Math.min(1f, (glassAlphaFrac - 0.20f) / 0.75f)))
                        : (0.10f + 0.14f * Math.max(0f, Math.min(1f, (glassAlphaFrac - 0.20f) / 0.75f)));
                long nowMs = SystemClock.uptimeMillis();
                boolean fastBlur = gov.getTier() >= 1
                        || (activeSb != null && activeSb.watcher.isScrollActive(nowMs));
                float hwBlurPx = (!previewMode && !gov.allowBlur())
                        ? 0f
                        : (previewMode ? 0f : (blurPx > 0.35f ? Math.min(8f * density, Math.max(2.0f * density, blurPx * 0.85f)) : 0f));

                float ol = hasOrb && orbRect != null ? orbRect.left : 0f;
                float ot = hasOrb && orbRect != null ? orbRect.top : 0f;
                float orr = hasOrb && orbRect != null ? orbRect.right : 0f;
                float ob = hasOrb && orbRect != null ? orbRect.bottom : 0f;

                boolean dirty = previewMode
                        || !glassNode.hasDisplayList()
                        || (!previewMode && hwBlurPx > 0.35f && !blurNode.hasDisplayList())
                        || gw != lastGw || gh != lastGh || padL != lastPadL || padT != lastPadT
                        || combinedGen != lastGen
                        || lastPreview != previewMode || lastLight != lightBg || fastBlur != lastFastBlur
                        || Math.abs(relX - lastRelX) > 0.5f || Math.abs(relY - lastRelY) > 0.5f
                        || Math.abs(hwBlurPx - lastBlur) > 0.35f
                        || Math.abs(rainbow - lastRainbow) > 0.01f
                        || Math.abs(refraction - lastRefract) > 0.01f
                        || Math.abs(veilAlpha - lastVeil) > 0.01f
                        || Math.abs(barRect.left - lastBarL) > 0.3f || Math.abs(barRect.top - lastBarT) > 0.3f
                        || Math.abs(barRect.right - lastBarR) > 0.3f || Math.abs(barRect.bottom - lastBarB) > 0.3f
                        || Math.abs(barRadius - lastBarRad) > 0.3f
                        || hasOrb != lastHasOrb
                        || (hasOrb && (Math.abs(ol - lastOrbL) > 0.3f || Math.abs(ot - lastOrbT) > 0.3f
                            || Math.abs(orr - lastOrbR) > 0.3f || Math.abs(ob - lastOrbB) > 0.3f
                            || Math.abs(orbRadius - lastOrbRad) > 0.3f || Math.abs(morphK - lastMorphK) > 0.3f));

                if (dirty) {
                    glassNode.setPosition(0, 0, gw, gh);
                    glassNode.setClipToOutline(false);
                    glassNode.setClipToBounds(true);
                    RenderEffect glassFx = shaders.buildGlassEffect(
                            gw, gh, padL, padT, density,
                            barRect, barRadius,
                            orbRect, orbRadius, hasOrb, morphK,
                            lightBg, 0f, fastBlur,
                            rainbow, refraction, veilAlpha, false);
                    glassNode.setRenderEffect(glassFx);

                    if (!previewMode && hwBlurPx > 0.35f) {
                        int bMargin = Math.max(Math.round(12f * density), Math.round(hwBlurPx * 2f + 6f * density));
                        int bW = gw + bMargin * 2;
                        int bH = gh + bMargin * 2;
                        blurNode.setPosition(0, 0, bW, bH);
                        blurNode.setClipToBounds(true);
                        if (Math.abs(hwBlurPx - appliedLiveBlur) > 0.35f) {
                            appliedLiveBlur = hwBlurPx;
                            blurNode.setRenderEffect(RenderEffect.createBlurEffect(hwBlurPx, hwBlurPx, Shader.TileMode.CLAMP));
                        }
                        RecordingCanvas bc = blurNode.beginRecording(bW, bH);
                        bc.drawColor(lightBg ? 0xFFF4F7FC : 0xFF07090F);
                        bc.translate(bMargin + padL - relX, bMargin + padT - relY);
                        bc.drawRenderNode(underNode);
                        blurNode.endRecording();

                        RecordingCanvas gc = glassNode.beginRecording(gw, gh);
                        gc.translate(-bMargin, -bMargin);
                        gc.drawRenderNode(blurNode);
                        glassNode.endRecording();
                    } else {
                        if (appliedLiveBlur > 0f) {
                            appliedLiveBlur = 0f;
                            blurNode.setRenderEffect(null);
                        }
                        RecordingCanvas gc = glassNode.beginRecording(gw, gh);
                        gc.drawColor(lightBg ? 0xFFF4F7FC : 0xFF07090F);
                        gc.translate(padL - relX, padT - relY);
                        gc.drawRenderNode(underNode);
                        glassNode.endRecording();
                    }

                    lastGw = gw; lastGh = gh; lastPadL = padL; lastPadT = padT;
                    lastGen = combinedGen;
                    lastPreview = previewMode; lastLight = lightBg; lastFastBlur = fastBlur;
                    lastRelX = relX; lastRelY = relY;
                    lastBlur = hwBlurPx; lastRainbow = rainbow; lastRefract = refraction; lastVeil = veilAlpha;
                    lastBarL = barRect.left; lastBarT = barRect.top; lastBarR = barRect.right; lastBarB = barRect.bottom; lastBarRad = barRadius;
                    lastHasOrb = hasOrb;
                    lastOrbL = ol; lastOrbT = ot; lastOrbR = orr; lastOrbB = ob; lastOrbRad = orbRadius; lastMorphK = morphK;
                }

                int save = canvas.save();
                canvas.translate(-padL, -padT);
                canvas.drawRenderNode(glassNode);
                canvas.restoreToCount(save);
                return true;
            } catch (Throwable t) {
                agslFailed = true;
                HerLog.w(TAG, "Dock AGSL shader failed, using simple fallback", t);
                return false;
            }
        }

        boolean drawWithOpticalDroplet(
                Canvas canvas, float viewW, float viewH, float density,
                RectF dropletRect, float magnify, float lift, boolean lightBg,
                ContentDrawer contentDrawer) {
            if (!canvas.isHardwareAccelerated() || dropletRect == null
                    || dropletRect.width() < 6f || dropletRect.height() < 6f) {
                return false;
            }
            int cw = Math.max(4, Math.round(viewW));
            int ch = Math.max(4, Math.round(viewH));
            contentNode.setPosition(0, 0, cw, ch);
            contentNode.setClipToBounds(false);
            RecordingCanvas cc = contentNode.beginRecording(cw, ch);
            contentDrawer.draw(cc);
            contentNode.endRecording();

            canvas.drawRenderNode(contentNode);

            int bw = Math.max(4, Math.round(dropletRect.width()));
            int bh = Math.max(4, Math.round(dropletRect.height()));
            float bRad = bh * 0.5f;
            bubbleNode.setPosition(0, 0, bw, bh);

            if (!agslFailed) {
                try {
                    bubbleNode.setClipToOutline(false);
                    bubbleNode.setClipToBounds(true);
                    float rainbow = getEffectiveRainbow(HerTokConfig.getGlassRainbowPct() / 100f);
                    float refraction = getEffectiveRefraction(HerTokConfig.getGlassRefractionPct() / 100f);
                    bubbleNode.setRenderEffect(shaders.buildBubbleEffect(
                            bw, bh, bRad, density, lightBg, lift, rainbow, refraction));
                } catch (Throwable t) {
                    HerLog.w(TAG, "Bubble AGSL effect failed", t);
                    bubbleNode.setRenderEffect(null);
                    clipOutline.setRoundRect(0, 0, bw, bh, bRad);
                    bubbleNode.setOutline(clipOutline);
                    bubbleNode.setClipToOutline(true);
                }
            } else {
                bubbleNode.setRenderEffect(null);
                clipOutline.setRoundRect(0, 0, bw, bh, bRad);
                bubbleNode.setOutline(clipOutline);
                bubbleNode.setClipToOutline(true);
            }

            RecordingCanvas bc = bubbleNode.beginRecording(bw, bh);
            bc.translate(bw * 0.5f, bh * 0.5f);
            bc.scale(magnify, magnify);
            bc.translate(-dropletRect.centerX(), -dropletRect.centerY());
            bc.drawRenderNode(contentNode);
            bubbleNode.endRecording();

            int save = canvas.save();
            canvas.translate(dropletRect.left, dropletRect.top);
            canvas.drawRenderNode(bubbleNode);
            canvas.restoreToCount(save);
            return true;
        }
    }

    // ---- Reusable Shared Glass Drawable (Sheets, TopBar, Cards, Banners, Buttons) ----

    public static Drawable createGlassDrawable(
            View target, boolean topCornersOnly, float cornerDp,
            boolean lightVeilOnly, boolean nestedOrSmall, Drawable fallback) {
        return new GlassSurfaceDrawable(target, topCornersOnly, cornerDp, lightVeilOnly, nestedOrSmall, null, fallback);
    }

    public static Drawable createSheetGlassDrawable(
            View target, HerTokTheme theme, float cornerDp, boolean bottomSheet, Drawable fallback) {
        Boolean forcedLight = (theme != null) ? (theme.isLight ? Boolean.TRUE : Boolean.FALSE) : null;
        return new GlassSurfaceDrawable(target, bottomSheet, cornerDp, false, false, forcedLight, fallback);
    }

    private static final class GlassSurfaceDrawable extends Drawable {
        private final WeakReference<View> targetRef;
        private final boolean topCornersOnly;
        private final float cornerDp;
        private final boolean lightVeilOnly;
        private final boolean nestedOrSmall;
        private final Boolean forcedLightBg;
        private final Drawable fallback;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF barRect = new RectF();
        private final RectF rimRect = new RectF();
        private final Path tmpPath = new Path();
        private final float[] radii = new float[8];
        private final Rect visRect = new Rect();
        private final int[] targetLoc = new int[2];
        private final int[] hostLoc = new int[2];

        private Object nodeHolderObj;
        private LinearGradient cachedRimGrad;
        private LinearGradient cachedSheenGrad;
        private float cachedW = -1f, cachedH = -1f;
        private boolean cachedLight = false;

        GlassSurfaceDrawable(
                View target, boolean topCornersOnly, float cornerDp,
                boolean lightVeilOnly, boolean nestedOrSmall, Boolean forcedLightBg, Drawable fallback) {
            this.targetRef = new WeakReference<>(target);
            this.topCornersOnly = topCornersOnly;
            this.cornerDp = Math.max(0f, cornerDp);
            this.lightVeilOnly = lightVeilOnly;
            this.nestedOrSmall = nestedOrSmall;
            this.forcedLightBg = forcedLightBg;
            this.fallback = fallback;
            if (target != null && !nestedOrSmall) {
                markGlassSurface(target, true);
            }
        }

        private boolean shouldUseGlass(View target) {
            if (!HerTokConfig.isLiquidGlassActive() && !lightVeilOnly) return false;
            if (lightVeilOnly) {
                String topStyle = HerTokConfig.getTopBarStyle();
                boolean topStyled = topStyle != null && !topStyle.isEmpty() && !"default".equalsIgnoreCase(topStyle);
                if (!HerTokConfig.isLiquidGlassActive() && !topStyled) return false;
            }
            if (sInLiveRoom) return false;
            return target != null;
        }

        private long lastLightCheckMs = 0L;
        private boolean cachedLightState = false;

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() < 2 || b.height() < 2) return;
            View target = targetRef.get();
            if (target != null) {
                if (!target.isAttachedToWindow() || target.getVisibility() != View.VISIBLE
                        || target.getAlpha() <= 0.01f || !target.getGlobalVisibleRect(visRect)) {
                    return;
                }
            }
            if (!shouldUseGlass(target)) {
                if (fallback != null) {
                    fallback.setBounds(b);
                    fallback.draw(canvas);
                }
                return;
            }

            Context ctx = target != null ? target.getContext() : null;
            float density = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3f;
            float bw = b.width();
            float bh = b.height();
            float rPx = Math.min(cornerDp * density, Math.min(bw, bh) * 0.5f);
            boolean lightBg;
            if (forcedLightBg != null) {
                lightBg = forcedLightBg;
            } else {
                long nowMs = SystemClock.uptimeMillis();
                if (nowMs - lastLightCheckMs > 450L && ctx != null) {
                    lastLightCheckMs = nowMs;
                    cachedLightState = HerTokTheme.resolve(ctx).isLight;
                }
                lightBg = cachedLightState;
            }

            boolean wantFullShader = !nestedOrSmall
                    && canvas.isHardwareAccelerated()
                    && isFullShaderGlassSupported()
                    && SharedWindowBackdrop.sRecordingDepth == 0
                    && !hasGlassAncestor(target);

            if (wantFullShader && drawLiveBackdropShader(canvas, target, b, bw, bh, rPx, density, lightBg)) {
                return;
            }

            drawLightweightPanelGlass(canvas, b, bw, bh, rPx, density, lightBg);
        }

        private boolean drawLiveBackdropShader(
                Canvas canvas, View target, Rect b, float bw, float bh,
                float rPx, float density, boolean lightBg) {
            if (Math.abs(target.getScaleX() - 1f) > 0.015f || Math.abs(target.getScaleY() - 1f) > 0.015f) {
                return false;
            }
            View selfRoot = target.getRootView();
            View captureRoot = null;
            Activity targetAct = unwrapActivity(target.getContext());
            if (targetAct != null && !targetAct.isFinishing() && targetAct.getWindow() != null) {
                View actDecor = targetAct.getWindow().getDecorView();
                if (actDecor != null && actDecor.isAttachedToWindow() && actDecor != selfRoot && actDecor.getWidth() >= 4) {
                    captureRoot = actDecor;
                }
            }
            if (captureRoot == null) {
                captureRoot = sPrimaryHostRoot.get();
            }
            if (captureRoot == null || !captureRoot.isAttachedToWindow()) {
                captureRoot = selfRoot;
            }
            if (captureRoot == null || captureRoot == target || captureRoot.getWidth() < 4) return false;

            try {
                markGlassSurface(target, true);
                if (nodeHolderObj == null) {
                    nodeHolderObj = new Api33SurfaceNode();
                }
                Api33SurfaceNode holder = (Api33SurfaceNode) nodeHolderObj;
                if (holder.failed) return false;

                PerfGovernor.INSTANCE.notifyActiveDraw(target);
                SharedWindowBackdrop sb = SharedWindowBackdrop.forHost(captureRoot);
                if (sb == null) return false;

                float requestedBlur = HerTokConfig.getGlassBlurDp();
                boolean isTallSurface = b.height() > 260f * density;
                boolean isPopupSurface = !lightVeilOnly && !isTallSurface && b.height() > 90f * density;
                float baseBlurDp = lightVeilOnly
                        ? (PerfGovernor.INSTANCE.getTier() >= 2 ? 0f : Math.max(4.0f, Math.min(9.0f, requestedBlur * 1.15f)))
                        : (isTallSurface
                            ? Math.max(16.0f, Math.min(24.0f, requestedBlur * 2.5f + 12.0f))
                            : Math.max(2.2f, Math.min(6.0f, requestedBlur * 0.90f)));
                float effBlurDp = getEffectiveBlurDp(baseBlurDp);
                float blurPx = effBlurDp * density;
                float rainbow = getEffectiveRainbow(HerTokConfig.getGlassRainbowPct() / 100f);
                if (lightVeilOnly) rainbow *= 0.65f;
                else if (isTallSurface) rainbow *= 0.25f;
                float refraction = getEffectiveRefraction(HerTokConfig.getGlassRefractionPct() / 100f);
                float glassAlphaFrac = Math.max(0.20f, Math.min(0.95f, HerTokConfig.getGlassAlpha() / 100f));
                float tFrac = (glassAlphaFrac - 0.20f) / 0.75f;
                float veilAlpha = lightVeilOnly
                        ? (lightBg ? 0.18f : 0.24f)
                        : (isTallSurface
                            ? (lightBg ? (0.58f + 0.12f * tFrac) : (0.52f + 0.14f * tFrac))
                            : (isPopupSurface
                                ? (lightBg ? (0.48f + 0.14f * tFrac) : (0.42f + 0.14f * tFrac))
                                : (lightBg ? (0.20f + 0.18f * tFrac) : (0.14f + 0.16f * tFrac))));

                boolean allowVideo = target.getRootView() == captureRoot
                        ? HerTokConfig.isGlassEnabledForTab(HerNavStyler.TAB_HOME) || lightVeilOnly
                        : true;
                int underGen = sb.ensureRecorded(target, null, lightBg, allowVideo, lightVeilOnly);
                RenderNode underNode = sb.getUnderNode();
                if (underNode == null || !underNode.hasDisplayList()) return false;

                target.getLocationOnScreen(targetLoc);
                captureRoot.getLocationOnScreen(hostLoc);
                float relX = targetLoc[0] - hostLoc[0] + b.left;
                float relY = targetLoc[1] - hostLoc[1] + b.top;

                int pad = Math.round(6f * density);
                int padB = topCornersOnly ? 0 : pad;
                int gw = Math.max(2, Math.round(bw) + pad * 2);
                int gh = Math.max(2, Math.round(bh) + pad + padB);
                float sdfHalfH = topCornersOnly ? (bh + rPx) * 0.5f : bh * 0.5f;
                float sdfCy = topCornersOnly ? (bh + rPx) * 0.5f : bh * 0.5f;
                barRect.set(pad, pad + sdfCy - sdfHalfH, pad + bw, pad + sdfCy + sdfHalfH);

                float hwBlurPx = PerfGovernor.INSTANCE.allowBlur()
                        ? Math.min((isTallSurface ? 24f : 8f) * density, blurPx)
                        : 0f;
                boolean fastBlur = PerfGovernor.INSTANCE.getTier() >= 1
                        || sb.watcher.isScrollActive(SystemClock.uptimeMillis());

                if (holder.needsRecord(gw, gh, underGen, relX, relY, hwBlurPx, rainbow, refraction, veilAlpha, rPx, lightBg, fastBlur)) {
                    holder.glassNode.setPosition(0, 0, gw, gh);
                    holder.glassNode.setClipToOutline(false);
                    holder.glassNode.setClipToBounds(true);
                    RenderEffect glassFx = holder.shaders.buildGlassEffect(
                            gw, gh, 0f, 0f, density,
                            barRect, rPx,
                            null, 0f, false, 0f,
                            lightBg, 0f, fastBlur,
                            rainbow, refraction, veilAlpha, lightVeilOnly);
                    holder.glassNode.setRenderEffect(glassFx);

                    if (hwBlurPx > 0.35f) {
                        int bMargin = Math.max(Math.round(14f * density), Math.round(hwBlurPx * 2f + 8f * density));
                        int bW = gw + bMargin * 2;
                        int bH = gh + bMargin * 2;
                        holder.blurNode.setPosition(0, 0, bW, bH);
                        holder.blurNode.setClipToBounds(true);
                        if (Math.abs(hwBlurPx - holder.appliedBlurPx) > 0.35f) {
                            holder.appliedBlurPx = hwBlurPx;
                            holder.blurNode.setRenderEffect(RenderEffect.createBlurEffect(hwBlurPx, hwBlurPx, Shader.TileMode.CLAMP));
                        }
                        RecordingCanvas bc = holder.blurNode.beginRecording(bW, bH);
                        bc.drawColor(lightBg ? 0xFFF4F7FC : 0xFF07090F);
                        bc.translate(bMargin + pad - relX, bMargin + pad - relY);
                        bc.drawRenderNode(underNode);
                        holder.blurNode.endRecording();

                        RecordingCanvas gc = holder.glassNode.beginRecording(gw, gh);
                        gc.translate(-bMargin, -bMargin);
                        gc.drawRenderNode(holder.blurNode);
                        holder.glassNode.endRecording();
                    } else {
                        if (holder.appliedBlurPx > 0f) {
                            holder.appliedBlurPx = 0f;
                            holder.blurNode.setRenderEffect(null);
                        }
                        RecordingCanvas gc = holder.glassNode.beginRecording(gw, gh);
                        gc.drawColor(lightBg ? 0xFFF4F7FC : 0xFF07090F);
                        gc.translate(pad - relX, pad - relY);
                        gc.drawRenderNode(underNode);
                        holder.glassNode.endRecording();
                    }
                    holder.markRecorded(gw, gh, underGen, relX, relY, hwBlurPx, rainbow, refraction, veilAlpha, rPx, lightBg, fastBlur);
                }

                int save = canvas.save();
                canvas.clipRect(b);
                canvas.translate(b.left - pad, b.top - pad);
                canvas.drawRenderNode(holder.glassNode);
                canvas.restoreToCount(save);
                return true;
            } catch (Throwable t) {
                if (nodeHolderObj instanceof Api33SurfaceNode) {
                    ((Api33SurfaceNode) nodeHolderObj).failed = true;
                }
                HerLog.w(TAG, "GlassSurfaceDrawable live pass failed", t);
                return false;
            }
        }

        private void drawLightweightPanelGlass(
                Canvas canvas, Rect b, float bw, float bh, float rPx, float density, boolean lightBg) {
            float alphaFrac = Math.max(0.22f, Math.min(0.92f, HerTokConfig.getGlassAlpha() / 100f));
            int fillColor;
            if (lightVeilOnly) {
                fillColor = lightBg ? 0x52F6F8FC : 0x5411151E;
            } else if (nestedOrSmall) {
                int a = lightBg ? 0x62 : 0x48;
                fillColor = (a << 24) | (lightBg ? 0x00F6F9FE : 0x001B2230);
            } else {
                int a = Math.round((lightBg ? (0.64f + alphaFrac * 0.22f) : (0.42f + alphaFrac * 0.34f)) * 255f);
                fillColor = (a << 24) | (lightBg ? 0x00F5F8FD : 0x00121620);
            }

            if (cachedRimGrad == null || Math.abs(bw - cachedW) > 1f || Math.abs(bh - cachedH) > 1f || lightBg != cachedLight) {
                cachedW = bw;
                cachedH = bh;
                cachedLight = lightBg;
                int topHi = lightBg ? 0x86FFFFFF : (nestedOrSmall ? 0x46FFFFFF : 0x66FFFFFF);
                int midLo = lightBg ? 0x10FFFFFF : 0x10FFFFFF;
                int botHi = lightBg ? 0x3AFFFFFF : 0x2EFFFFFF;
                cachedRimGrad = new LinearGradient(
                        0f, 0f, bw, bh,
                        new int[]{topHi, midLo, botHi},
                        new float[]{0f, 0.45f, 1f},
                        Shader.TileMode.CLAMP);
                int sheenTop = lightBg ? 0x2CFFFFFF : (lightVeilOnly ? 0x1CFFFFFF : 0x1EFFFFFF);
                cachedSheenGrad = new LinearGradient(
                        0f, 0f, 0f, Math.max(4f, bh * 0.48f),
                        sheenTop, 0x00FFFFFF, Shader.TileMode.CLAMP);
            }

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setShader(null);
            fillPaint.setColor(fillColor);

            float sw = Math.max(1f, 0.9f * density);
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(sw);
            rimPaint.setShader(cachedRimGrad);

            sheenPaint.setStyle(Paint.Style.FILL);
            sheenPaint.setShader(cachedSheenGrad);

            int save = canvas.save();
            canvas.translate(b.left, b.top);
            barRect.set(0f, 0f, bw, bh);
            rimRect.set(sw * 0.5f, sw * 0.5f, bw - sw * 0.5f, bh - sw * 0.5f);
            if (topCornersOnly) {
                radii[0] = radii[1] = radii[2] = radii[3] = rPx;
                radii[4] = radii[5] = radii[6] = radii[7] = 0f;
                tmpPath.reset();
                tmpPath.addRoundRect(barRect, radii, Path.Direction.CW);
                canvas.drawPath(tmpPath, fillPaint);
                canvas.drawPath(tmpPath, sheenPaint);
                tmpPath.reset();
                float ir = Math.max(0f, rPx - sw * 0.5f);
                radii[0] = radii[1] = radii[2] = radii[3] = ir;
                tmpPath.addRoundRect(rimRect, radii, Path.Direction.CW);
                canvas.drawPath(tmpPath, rimPaint);
            } else {
                canvas.drawRoundRect(barRect, rPx, rPx, fillPaint);
                canvas.drawRoundRect(barRect, rPx, rPx, sheenPaint);
                float ir = Math.max(0f, rPx - sw * 0.5f);
                canvas.drawRoundRect(rimRect, ir, ir, rimPaint);
            }
            canvas.restoreToCount(save);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            rimPaint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static final class Api33SurfaceNode {
        final RenderNode blurNode = new RenderNode("hertok-surface-blur");
        final RenderNode glassNode = new RenderNode("hertok-surface-glass");
        final AgslShaders shaders = new AgslShaders();
        boolean failed = false;
        float appliedBlurPx = -1f;
        private int lastW = -1, lastH = -1, lastUnderGen = -1;
        private float lastRelX = Float.NaN, lastRelY = Float.NaN;
        private float lastBlur = -1f, lastRainbow = -1f, lastRefract = -1f, lastVeil = -1f, lastR = -1f;
        private boolean lastLight = false, lastFastBlur = false;

        boolean needsRecord(
                int w, int h, int gen, float relX, float relY,
                float blur, float rainbow, float refract, float veil, float r, boolean light, boolean fastBlur) {
            return !glassNode.hasDisplayList()
                    || (blur > 0.35f && !blurNode.hasDisplayList())
                    || w != lastW || h != lastH || gen != lastUnderGen
                    || Math.abs(relX - lastRelX) > 0.5f || Math.abs(relY - lastRelY) > 0.5f
                    || Math.abs(blur - lastBlur) > 0.25f
                    || Math.abs(rainbow - lastRainbow) > 0.01f
                    || Math.abs(refract - lastRefract) > 0.01f
                    || Math.abs(veil - lastVeil) > 0.01f
                    || Math.abs(r - lastR) > 0.3f
                    || light != lastLight
                    || fastBlur != lastFastBlur;
        }

        void markRecorded(
                int w, int h, int gen, float relX, float relY,
                float blur, float rainbow, float refract, float veil, float r, boolean light, boolean fastBlur) {
            lastW = w;
            lastH = h;
            lastUnderGen = gen;
            lastRelX = relX;
            lastRelY = relY;
            lastBlur = blur;
            lastRainbow = rainbow;
            lastRefract = refract;
            lastVeil = veil;
            lastR = r;
            lastLight = light;
            lastFastBlur = fastBlur;
        }
    }

    // ---- Lightweight Optical Circular Orb Glass + 3D AGSL Rail Icons ----

    private static final String LIQUID_RAIL_ICON_AGSL =
            "uniform shader uBackdrop;\n"
            + "uniform shader uIconMap;\n"
            + "uniform float2 uSize;\n"
            + "uniform float2 uMapSize;\n"
            + "uniform float  uMaxShift;\n"
            + "uniform float4 uTint;\n"
            + "uniform float  uRainbow;\n"
            + "\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 mCoord = fragCoord * (uMapSize / max(uSize, float2(1.0)));\n"
            + "    half4 m = uIconMap.eval(mCoord);\n"
            + "    float alpha = float(m.a);\n"
            + "    if (alpha <= 0.004) return half4(0.0);\n"
            + "    float2 n = float2(float(m.r), float(m.g)) * 2.0 - 1.0;\n"
            + "    float curve = float(m.b);\n"
            + "    float shift = uMaxShift * (0.26 + 0.74 * curve);\n"
            + "    float2 lo = float2(0.5);\n"
            + "    float2 hi = max(uSize - float2(0.5), float2(1.0));\n"
            + "    float disp = 0.24 * uRainbow * (0.35 + 0.65 * curve);\n"
            + "    float3 rgb;\n"
            + "    if (disp > 0.005) {\n"
            + "        rgb = float3(\n"
            + "            uBackdrop.eval(clamp(fragCoord - n * shift * (1.0 - disp), lo, hi)).r,\n"
            + "            uBackdrop.eval(clamp(fragCoord - n * shift, lo, hi)).g,\n"
            + "            uBackdrop.eval(clamp(fragCoord - n * shift * (1.0 + disp), lo, hi)).b\n"
            + "        );\n"
            + "    } else {\n"
            + "        rgb = uBackdrop.eval(clamp(fragCoord - n * shift, lo, hi)).rgb;\n"
            + "    }\n"
            + "    float amt = clamp(uTint.a, 0.0, 1.0);\n"
            + "    float rimC = curve * curve;\n"
            + "    if (amt <= 0.02) {\n"
            + "        // Crystal clear interior; micro bevel depth handled smoothly by studio PNG highlights\n"
            + "        float fBright = max(0.0, (-n.x * 0.35 - n.y * 0.85)) * rimC * 0.14;\n"
            + "        rgb = rgb + float3(fBright);\n"
            + "    } else {\n"
            + "        // Warm translucent jewel core underneath the semi-transparent studio ruby/amber overlay\n"
            + "        float mixK = (0.48 + 0.16 * curve) * amt;\n"
            + "        rgb = mix(rgb, uTint.rgb, clamp(mixK, 0.0, 0.68));\n"
            + "    }\n"
            + "    rgb = clamp(rgb, float3(0.0), float3(1.0));\n"
            + "    return half4(half3(rgb * alpha), half(alpha));\n"
            + "}\n";

    private static final Bitmap[][] RAIL_ICON_ASSETS = new Bitmap[5][3];
    private static final ColorFilter TRANSPARENT_KILL_CF =
            new PorterDuffColorFilter(0x00000000, PorterDuff.Mode.SRC_IN);
    private static Bitmap sSampleTinyBmp;
    private static Canvas sSampleTinyCanvas;

    private static synchronized Bitmap[] loadRailAssets(Context ctx, int slotKind) {
        if (slotKind < 1 || slotKind > 4) return null;
        if (RAIL_ICON_ASSETS[slotKind][0] != null && RAIL_ICON_ASSETS[slotKind][1] != null) {
            return RAIL_ICON_ASSETS[slotKind];
        }
        if (ctx == null) return null;
        String base;
        if (slotKind == 1) base = "heart";
        else if (slotKind == 2) base = "comment";
        else if (slotKind == 3) base = "favorite";
        else base = "share";
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            Bitmap map;
            Bitmap gloss;
            try (InputStream isM = ctx.getAssets().open("hertok_icons/rail_" + base + "_map.png")) {
                map = BitmapFactory.decodeStream(isM, null, opts);
            }
            try (InputStream isG = ctx.getAssets().open("hertok_icons/rail_" + base + "_gloss.png")) {
                gloss = BitmapFactory.decodeStream(isG, null, opts);
            }
            if (map != null && gloss != null) {
                Bitmap activeOverlay = null;
                if (slotKind == 1 || slotKind == 3) {
                    try (InputStream isA = ctx.getAssets().open("hertok_icons/rail_" + base + "_active.png")) {
                        activeOverlay = BitmapFactory.decodeStream(isA, null, opts);
                    } catch (Throwable t) {
                        HerLog.w(TAG, "loadRailAssets active overlay failed for " + base, t);
                    }
                }
                RAIL_ICON_ASSETS[slotKind][0] = map;
                RAIL_ICON_ASSETS[slotKind][1] = gloss;
                RAIL_ICON_ASSETS[slotKind][2] = activeOverlay;
                return RAIL_ICON_ASSETS[slotKind];
            }
        } catch (Throwable t) {
            HerLog.w(TAG, "loadRailAssets failed for " + base, t);
        }
        return null;
    }

    public static boolean isRailGlassIconActiveFor(View view) {
        if (view == null || sInLiveRoom) return false;
        if (!HerTokConfig.isLiquidGlassActive()
                || !HerTokConfig.isGlassTabHomeEnabled()
                || !HerTokConfig.isGlassFeedOrbsEnabled()) {
            return false;
        }
        return view.getTag(TAG_RAIL_ICON_GLASS) instanceof GlassRailIconDrawable;
    }

    public static void onDiggHookState(ImageView iv, boolean liked) {
        if (iv == null) return;
        iv.setTag(TAG_RAIL_HOOK_LIKED, liked);
        Object cur = iv.getTag(TAG_RAIL_ICON_GLASS);
        if (cur instanceof GlassRailIconDrawable && isRailGlassIconActiveFor(iv)) {
            boolean tapWindow = (SystemClock.uptimeMillis() - sLastRailTapMs) < 950L;
            ((GlassRailIconDrawable) cur).setActive(liked, tapWindow);
            silenceNativeImageDrawable(iv);
        }
    }

    public static void applyRailIconGlass(View railRoot, ImageView icon, int slotKind, boolean enable) {
        if (icon == null || slotKind < 1 || slotKind > 4) return;
        try {
            boolean want = enable && !sInLiveRoom
                    && HerTokConfig.isLiquidGlassActive()
                    && HerTokConfig.isGlassFeedOrbsEnabled();
            Object existing = icon.getTag(TAG_RAIL_ICON_GLASS);
            if (!want) {
                if (existing instanceof GlassRailIconDrawable) {
                    ((GlassRailIconDrawable) existing).releaseNativeResources();
                    if (Build.VERSION.SDK_INT >= 23 && icon.getForeground() == existing) {
                        icon.setForeground(null);
                    }
                    icon.setTag(TAG_RAIL_ICON_GLASS, null);
                    icon.setImageAlpha(255);
                    if (icon.getColorFilter() == TRANSPARENT_KILL_CF) {
                        icon.clearColorFilter();
                    }
                    Drawable d = icon.getDrawable();
                    if (d != null) d.setAlpha(255);
                    markGlassSurface(icon, false);
                    icon.invalidate();
                }
                return;
            }
            if (Build.VERSION.SDK_INT < 23) return;
            Bitmap[] assets = loadRailAssets(icon.getContext(), slotKind);
            if (assets == null) return;

            // Critical RenderNode cycle guard: rail icons render holder.iconNode -> underNode,
            // so SharedWindowBackdrop.drawChild MUST skip `icon` before View.draw reuses cached DisplayLists!
            markGlassSurface(icon, true);
            if (icon.getParent() instanceof ViewGroup) {
                ViewGroup vp = (ViewGroup) icon.getParent();
                vp.setClipChildren(false);
                vp.setClipToPadding(false);
            }
            if (railRoot instanceof ViewGroup) {
                ((ViewGroup) railRoot).setClipChildren(false);
                ((ViewGroup) railRoot).setClipToPadding(false);
                if (railRoot.getParent() instanceof ViewGroup) {
                    ((ViewGroup) railRoot.getParent()).setClipChildren(false);
                    ((ViewGroup) railRoot.getParent()).setClipToPadding(false);
                }
            }

            GlassRailIconDrawable glassDr = (existing instanceof GlassRailIconDrawable)
                    ? (GlassRailIconDrawable) existing : null;
            if (glassDr == null || glassDr.slotKind != slotKind) {
                glassDr = new GlassRailIconDrawable(icon, railRoot, slotKind, assets[0], assets[1], assets[2]);
                icon.setTag(TAG_RAIL_ICON_GLASS, glassDr);
            }
            if (slotKind == 1 || slotKind == 3) {
                LIVE_RAIL_ICONS.put(icon, glassDr);
            }
            if (icon.getForeground() != glassDr) {
                icon.setForeground(glassDr);
            }
            syncRailIconActiveState(railRoot, icon, slotKind, glassDr, false);
            silenceNativeImageDrawable(icon);
            ensureRailIconPreDrawGuard(railRoot, icon, slotKind, glassDr);
        } catch (Throwable t) {
            HerLog.w(TAG, "applyRailIconGlass failed", t);
        }
    }

    private static void silenceNativeImageDrawable(ImageView iv) {
        if (iv == null) return;
        if (iv.getImageAlpha() != 0) iv.setImageAlpha(0);
        if (iv.getColorFilter() != TRANSPARENT_KILL_CF) {
            iv.setColorFilter(TRANSPARENT_KILL_CF);
        }
        Drawable d = iv.getDrawable();
        if (d != null && d.getAlpha() != 0) {
            d.setAlpha(0);
        }
    }

    private static void ensureRailIconPreDrawGuard(
            final View railRoot, final ImageView iv, final int slotKind, final GlassRailIconDrawable glassDr) {
        if (iv.getTag(TAG_RAIL_PREDRAW) != null) return;
        iv.setTag(TAG_RAIL_PREDRAW, Boolean.TRUE);
        final WeakReference<View> rootRef = new WeakReference<>(railRoot);
        final WeakReference<ImageView> ivRef = new WeakReference<>(iv);
        iv.getViewTreeObserver().addOnPreDrawListener(() -> {
            ImageView curIv = ivRef.get();
            if (curIv == null || !curIv.isAttachedToWindow()) return true;
            Object activeDrObj = curIv.getTag(TAG_RAIL_ICON_GLASS);
            if (!(activeDrObj instanceof GlassRailIconDrawable) || !isRailGlassIconActiveFor(curIv)) {
                return true;
            }
            GlassRailIconDrawable dr = (GlassRailIconDrawable) activeDrObj;
            View curRoot = rootRef.get();
            syncRailIconActiveState(curRoot, curIv, dr.slotKind, dr, true);
            silenceNativeImageDrawable(curIv);
            return true;
        });
    }

    private static void syncRailIconActiveState(
            View railRoot, ImageView iv, int slotKind, GlassRailIconDrawable glassDr, boolean animate) {
        if (slotKind != 1 && slotKind != 3) {
            glassDr.setActive(false, false);
            return;
        }
        if (slotKind == 1) {
            boolean tapWindow = (SystemClock.uptimeMillis() - sLastRailTapMs) < 950L;
            Object boundLiked = iv.getTag(0x4854424C);
            if (boundLiked instanceof Boolean) {
                glassDr.setActive((Boolean) boundLiked, animate && tapWindow);
                return;
            }
            Object hookState = iv.getTag(TAG_RAIL_HOOK_LIKED);
            if (hookState instanceof Boolean) {
                glassDr.setActive((Boolean) hookState, animate && tapWindow);
                return;
            }
        }
        ColorFilter liveCf = iv.getColorFilter();
        if (liveCf != TRANSPARENT_KILL_CF) {
            iv.setTag(TAG_RAIL_NATIVE_CF, liveCf);
        }
        Drawable d = iv.getDrawable();
        Object seen = iv.getTag(TAG_RAIL_SEEN_DRAWABLE);
        boolean sel = iv.isSelected() || (railRoot != null && railRoot.isSelected());
        int tintArgb = 0;
        android.content.res.ColorStateList csl = iv.getImageTintList();
        if (csl != null) {
            tintArgb = csl.getColorForState(iv.getDrawableState(), csl.getDefaultColor());
        }
        int dLevel = d != null ? d.getLevel() : 0;
        int stHash = java.util.Arrays.hashCode(iv.getDrawableState());
        int stateKey = (sel ? 1 : 0) ^ (tintArgb * 31) ^ (dLevel * 131) ^ (stHash * 997);

        Object prevKeyObj = iv.getTag(TAG_RAIL_STATE_KEY);
        Object prevActiveObj = iv.getTag(TAG_RAIL_ACTIVE_STATE);
        Object lastCheckObj = iv.getTag(TAG_RAIL_LAST_CHECK_MS);
        long now = SystemClock.uptimeMillis();
        long lastCheckMs = (lastCheckObj instanceof Long) ? (Long) lastCheckObj : 0L;

        // Always re-sample color when drawable/state/tint changes, AND every 100ms for active Favorite/Digg
        // without ever locking into `(Boolean) cachedActive` (which caused un-bookmarked gold icons to stick!)
        boolean touchWindow = (now - sLastRailTapMs) < 950L && (now - lastCheckMs >= 130L);
        boolean needResample = (d != seen)
                || !(prevKeyObj instanceof Integer) || ((Integer) prevKeyObj != stateKey)
                || !(prevActiveObj instanceof Boolean)
                || touchWindow;
        if (needResample) {
            iv.setTag(TAG_RAIL_SEEN_DRAWABLE, d);
            iv.setTag(TAG_RAIL_STATE_KEY, stateKey);
            iv.setTag(TAG_RAIL_LAST_CHECK_MS, now);
            ColorFilter nativeCf = (iv.getTag(TAG_RAIL_NATIVE_CF) instanceof ColorFilter)
                    ? (ColorFilter) iv.getTag(TAG_RAIL_NATIVE_CF) : null;
            boolean detected = sel
                    || isArgbActiveForSlot(tintArgb, slotKind)
                    || detectDrawableActiveTint(d, nativeCf, slotKind);
            iv.setTag(TAG_RAIL_ACTIVE_STATE, detected);
            glassDr.setActive(detected, animate);
        }
    }

    private static boolean isArgbActiveForSlot(int px, int slotKind) {
        if (Color.alpha(px) < 40) return false;
        int r = Color.red(px);
        int g = Color.green(px);
        int b = Color.blue(px);
        if (slotKind == 1) return r > g + 42 && r > b + 36;
        if (slotKind == 3) return r > b + 46 && g > b + 28;
        return false;
    }

    private static boolean detectDrawableActiveTint(Drawable d, ColorFilter nativeCf, int slotKind) {
        if (d == null) return false;
        try {
            if (sSampleTinyBmp == null || sSampleTinyBmp.isRecycled()) {
                sSampleTinyBmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
                sSampleTinyCanvas = new Canvas(sSampleTinyBmp);
            }
            sSampleTinyBmp.eraseColor(0);
            int prevAlpha = d.getAlpha();
            Rect curBounds = d.getBounds();
            int bw = curBounds.width();
            int bh = curBounds.height();
            boolean customBounds = (bw <= 2 || bh <= 2);
            Rect prevCopy = customBounds ? new Rect(curBounds) : null;
            ColorFilter prevDcf = d.getColorFilter();
            if (prevDcf == TRANSPARENT_KILL_CF || (nativeCf != null && prevDcf == null)) {
                d.setColorFilter(nativeCf);
            }
            d.setAlpha(255);
            int cs = sSampleTinyCanvas.save();
            if (customBounds) {
                d.setBounds(0, 0, 16, 16);
            } else {
                sSampleTinyCanvas.scale(16f / bw, 16f / bh);
                sSampleTinyCanvas.translate(-curBounds.left, -curBounds.top);
            }
            d.draw(sSampleTinyCanvas);
            sSampleTinyCanvas.restoreToCount(cs);
            d.setColorFilter(prevDcf);
            if (prevCopy != null) {
                d.setBounds(prevCopy);
            }
            d.setAlpha(prevAlpha);

            int hitColored = 0;
            for (int y = 2; y < 14; y += 2) {
                for (int x = 2; x < 14; x += 2) {
                    int px = sSampleTinyBmp.getPixel(x, y);
                    int a = Color.alpha(px);
                    if (a < 40) continue;
                    int r = Color.red(px);
                    int g = Color.green(px);
                    int b = Color.blue(px);
                    if (slotKind == 1) {
                        if (r > g + 42 && r > b + 36) hitColored++;
                    } else if (slotKind == 3) {
                        if (r > b + 46 && g > b + 28) hitColored++;
                    }
                }
            }
            return hitColored >= 2;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static final class Api33RailNode {
        final RenderNode iconNode = new RenderNode("hertok-rail-glass");
        final RuntimeShader shader = new RuntimeShader(LIQUID_RAIL_ICON_AGSL);
        final BitmapShader mapShader;
        final float mapW, mapH;
        boolean failed = false;
        private int lastW = -1, lastH = -1, lastUnderGen = -1;
        private float lastRelX = Float.NaN, lastRelY = Float.NaN;
        private float lastColorFrac = -1f, lastRainbow = -1f;
        private int lastFxW = -1, lastFxH = -1;
        private float lastFxTint = -1f, lastFxRainbow = -1f;

        Api33RailNode(Bitmap mapBmp) {
            this.mapShader = new BitmapShader(mapBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            this.mapW = mapBmp.getWidth();
            this.mapH = mapBmp.getHeight();
        }

        boolean needsEffectUpdate(int w, int h, float colorFrac, float rainbow) {
            return w != lastFxW || h != lastFxH
                    || Math.abs(colorFrac - lastFxTint) > 0.008f
                    || Math.abs(rainbow - lastFxRainbow) > 0.01f;
        }

        void markEffectUpdated(int w, int h, float colorFrac, float rainbow) {
            lastFxW = w;
            lastFxH = h;
            lastFxTint = colorFrac;
            lastFxRainbow = rainbow;
        }

        boolean needsRecord(int w, int h, int gen, float relX, float relY, float colorFrac, float rainbow) {
            return !iconNode.hasDisplayList()
                    || w != lastW || h != lastH || gen != lastUnderGen
                    || Math.abs(relX - lastRelX) > 0.5f || Math.abs(relY - lastRelY) > 0.5f
                    || Math.abs(colorFrac - lastColorFrac) > 0.008f
                    || Math.abs(rainbow - lastRainbow) > 0.01f;
        }

        void markRecorded(int w, int h, int gen, float relX, float relY, float colorFrac, float rainbow) {
            lastW = w;
            lastH = h;
            lastUnderGen = gen;
            lastRelX = relX;
            lastRelY = relY;
            lastColorFrac = colorFrac;
            lastRainbow = rainbow;
        }
    }

    private static final class GlassRailIconDrawable extends Drawable {
        private final WeakReference<ImageView> hostRef;
        private final WeakReference<View> railRootRef;
        final int slotKind;
        private final Bitmap mapBmp;
        private final Bitmap glossBmp;
        private final Bitmap activeBmp;
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private int masterAlpha = 255;
        private final RectF iconRect = new RectF();
        private final Rect visRect = new Rect();
        private final int[] hostLoc = new int[2];
        private final int[] rootLoc = new int[2];

        private Object api33Obj;
        private int lastTintColor = 0;
        private PorterDuffColorFilter cachedTintCf;
        private boolean targetActive = false;
        private float colorFrac = 0f;
        private float animFromColor = 0f;
        private long colorAnimStartMs = 0L;

        private boolean pressedNow = false;
        private float scaleNow = 1.0f;
        private float scaleVel = 0f;
        private float targetScale = 1.0f;
        private long lastPhysicsMs = 0L;

        GlassRailIconDrawable(ImageView host, View railRoot, int slotKind, Bitmap mapBmp, Bitmap glossBmp, Bitmap activeBmp) {
            this.hostRef = new WeakReference<>(host);
            this.railRootRef = new WeakReference<>(railRoot);
            this.slotKind = slotKind;
            this.mapBmp = mapBmp;
            this.glossBmp = glossBmp;
            this.activeBmp = activeBmp;
            if (host != null) {
                markGlassSurface(host, true);
            }
        }

        void releaseNativeResources() {
            if (Build.VERSION.SDK_INT >= 33 && api33Obj instanceof Api33RailNode) {
                try {
                    ((Api33RailNode) api33Obj).iconNode.discardDisplayList();
                } catch (Throwable ignored) {
                }
            }
        }

        void setActive(boolean active, boolean animate) {
            if (active == targetActive && (animate || colorAnimStartMs == 0L)) return;
            targetActive = active;
            if (!animate || slotKind == 2 || slotKind == 4) {
                colorFrac = active ? 1f : 0f;
                animFromColor = colorFrac;
                colorAnimStartMs = 0L;
            } else {
                long now = SystemClock.uptimeMillis();
                animFromColor = currentColorFrac(now);
                colorAnimStartMs = now;
                if (active) {
                    // Subtle tactile spring kick when like/bookmark pops on
                    scaleNow = Math.min(scaleNow, 0.85f);
                    scaleVel = 0f;
                    targetScale = 1.0f;
                }
            }
            invalidateSelf();
        }

        private float currentColorFrac(long now) {
            if (colorAnimStartMs <= 0L) return colorFrac;
            float t = Math.max(0f, Math.min(1f, (now - colorAnimStartMs) / 200f));
            float smooth = t * t * (3f - 2f * t);
            float val = animFromColor + ((targetActive ? 1f : 0f) - animFromColor) * smooth;
            if (t >= 1f) {
                colorFrac = targetActive ? 1f : 0f;
                colorAnimStartMs = 0L;
                return colorFrac;
            }
            return val;
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] states) {
            boolean pressed = false;
            boolean selected = false;
            if (states != null) {
                for (int s : states) {
                    if (s == android.R.attr.state_pressed) pressed = true;
                    else if (s == android.R.attr.state_selected) selected = true;
                }
            }
            boolean changed = false;
            if (pressed != pressedNow) {
                pressedNow = pressed;
                targetScale = pressed ? 0.85f : 1.0f;
                lastPhysicsMs = SystemClock.uptimeMillis();
                changed = true;
            }
            if ((slotKind == 1 || slotKind == 3) && selected && !targetActive) {
                setActive(true, true);
                changed = true;
            }
            if (changed) invalidateSelf();
            return changed;
        }

        @Override
        public void draw(Canvas canvas) {
            if (SharedWindowBackdrop.sRecordingDepth > 0) return;
            ImageView host = hostRef.get();
            if (host == null || !host.isAttachedToWindow() || host.getVisibility() != View.VISIBLE
                    || host.getAlpha() <= 0.01f) {
                return;
            }
            Rect b = getBounds();
            if (b.width() < 8 || b.height() < 8) return;

            int cw = Math.max(8, b.width() - host.getPaddingLeft() - host.getPaddingRight());
            int ch = Math.max(8, b.height() - host.getPaddingTop() - host.getPaddingBottom());
            float density = host.getResources() != null ? host.getResources().getDisplayMetrics().density : 3f;
            float cx = b.left + host.getPaddingLeft() + cw * 0.5f;
            float cy = b.top + host.getPaddingTop() + ch * 0.5f - 1.5f * density;
            float iconBox = Math.min(Math.min(cw, ch) * 1.08f, 44f * density);
            iconRect.set(cx - iconBox * 0.5f, cy - iconBox * 0.5f, cx + iconBox * 0.5f, cy + iconBox * 0.5f);

            long now = SystemClock.uptimeMillis();
            float cFrac = currentColorFrac(now);
            boolean needNextFrame = (colorAnimStartMs > 0L);

            // Spring animation for press compression (0.85) & bounce back (1.0)
            if (Math.abs(targetScale - scaleNow) > 0.002f || Math.abs(scaleVel) > 0.008f) {
                float dt = lastPhysicsMs == 0L ? 0.016f : Math.max(0.004f, Math.min(0.032f, (now - lastPhysicsMs) / 1000f));
                lastPhysicsMs = now;
                float stiffness = pressedNow ? 480f : 310f;
                float damping = pressedNow ? 34f : 16f;
                float acc = (targetScale - scaleNow) * stiffness - scaleVel * damping;
                scaleVel += acc * dt;
                scaleNow = Math.max(0.76f, Math.min(1.12f, scaleNow + scaleVel * dt));
                needNextFrame = true;
            } else {
                scaleNow = targetScale;
                scaleVel = 0f;
                lastPhysicsMs = now;
            }

            // Target color: Heart -> #EE0C2A deep ruby glass, Bookmark -> #FFC60A golden amber glass
            float tr = 1.0f;
            float tg = slotKind == 3 ? 0.776f : 0.048f;
            float tb = slotKind == 3 ? 0.040f : 0.165f;
            float activeAmt = (slotKind == 1 || slotKind == 3) ? cFrac : 0f;

            int saveScale = canvas.save();
            if (Math.abs(scaleNow - 1f) > 0.002f) {
                canvas.scale(scaleNow, scaleNow, cx, cy);
            }

            boolean renderedLive = drawLiveIconShader(canvas, host, iconBox, tr, tg, tb, activeAmt);
            if (!renderedLive) {
                // Pure PNG layers only fallback (crystal clear edge, vivid tint only when active)
                int baseTintColor;
                if (activeAmt > 0.02f) {
                    int a = Math.round((0.14f + 0.58f * activeAmt) * 255f);
                    baseTintColor = (a << 24)
                            | (Math.round(tr * 255f) << 16)
                            | (Math.round(tg * 255f) << 8)
                            | Math.round(tb * 255f);
                } else {
                    baseTintColor = 0x08FFFFFF;
                }
                if (cachedTintCf == null || baseTintColor != lastTintColor) {
                    lastTintColor = baseTintColor;
                    cachedTintCf = new PorterDuffColorFilter(baseTintColor, PorterDuff.Mode.SRC_IN);
                }
                tintPaint.setColorFilter(cachedTintCf);
                canvas.drawBitmap(mapBmp, null, iconRect, tintPaint);
            }
            // Layer 2: Crisp 3D xxxhdpi studio crystal gloss & smooth crossfade to ruby/amber 3D jewel when active
            if (activeBmp != null && activeAmt > 0.01f) {
                int glossA = Math.round(masterAlpha * Math.max(0f, 1f - activeAmt));
                if (glossA > 0) {
                    overlayPaint.setAlpha(glossA);
                    canvas.drawBitmap(glossBmp, null, iconRect, overlayPaint);
                }
                int actA = Math.round(masterAlpha * Math.min(1f, activeAmt));
                if (actA > 0) {
                    overlayPaint.setAlpha(actA);
                    canvas.drawBitmap(activeBmp, null, iconRect, overlayPaint);
                }
            } else {
                canvas.drawBitmap(glossBmp, null, iconRect, bmpPaint);
            }
            canvas.restoreToCount(saveScale);

            if (needNextFrame) {
                host.postInvalidateOnAnimation();
            }
        }

        private boolean drawLiveIconShader(
                Canvas canvas, ImageView host, float iconBox,
                float tr, float tg, float tb, float activeAmt) {
            if (!canvas.isHardwareAccelerated()
                    || !isFullShaderGlassSupported()
                    || !PerfGovernor.INSTANCE.allowRefraction()
                    || SharedWindowBackdrop.sRecordingDepth != 0
                    || !host.getGlobalVisibleRect(visRect)) {
                return false;
            }
            View captureRoot = null;
            Activity act = unwrapActivity(host.getContext());
            if (act != null && !act.isFinishing() && act.getWindow() != null) {
                captureRoot = act.getWindow().getDecorView();
            }
            if (captureRoot == null || !captureRoot.isAttachedToWindow()) {
                captureRoot = host.getRootView();
            }
            if (captureRoot == null || captureRoot == host || captureRoot.getWidth() < 4) return false;

            try {
                markGlassSurface(host, true);
                if (api33Obj == null) {
                    api33Obj = new Api33RailNode(mapBmp);
                }
                Api33RailNode holder = (Api33RailNode) api33Obj;
                if (holder.failed) return false;

                PerfGovernor.INSTANCE.notifyActiveDraw(host);
                SharedWindowBackdrop sb = SharedWindowBackdrop.forHost(captureRoot);
                if (sb == null) return false;
                long nowMs = SystemClock.uptimeMillis();
                boolean swiping = sb.watcher.isScrollActive(nowMs);
                float rainbow = getEffectiveRainbow(HerTokConfig.getGlassRainbowPct() / 100f) * 0.55f;
                int iw = Math.max(8, Math.round(iconRect.width()));
                int ih = Math.max(8, Math.round(iconRect.height()));

                if (swiping && Math.abs(activeAmt - holder.lastColorFrac) <= 0.01f) {
                    if (!holder.iconNode.hasDisplayList()) {
                        return false;
                    }
                    int save = canvas.save();
                    canvas.translate(iconRect.left, iconRect.top);
                    canvas.drawRenderNode(holder.iconNode);
                    canvas.restoreToCount(save);
                    return true;
                }

                boolean hostLightBg = HerTokTheme.resolve(captureRoot.getContext()).isLight;
                int underGen = sb.ensureRecorded(host, null, hostLightBg, true, false);
                RenderNode underNode = sb.getUnderNode();
                if (underNode == null || !underNode.hasDisplayList()) return false;

                host.getLocationOnScreen(hostLoc);
                captureRoot.getLocationOnScreen(rootLoc);
                float relX = (hostLoc[0] - rootLoc[0]) + iconRect.left;
                float relY = (hostLoc[1] - rootLoc[1]) + iconRect.top;

                if (holder.needsRecord(iw, ih, underGen, relX, relY, activeAmt, rainbow)) {
                    holder.iconNode.setPosition(0, 0, iw, ih);
                    holder.iconNode.setClipToOutline(false);
                    holder.iconNode.setClipToBounds(true);

                    if (holder.needsEffectUpdate(iw, ih, activeAmt, rainbow)) {
                        holder.shader.setFloatUniform("uSize", (float) iw, (float) ih);
                        holder.shader.setFloatUniform("uMapSize", holder.mapW, holder.mapH);
                        holder.shader.setFloatUniform("uMaxShift", Math.max(8f, iconBox * 0.28f));
                        holder.shader.setFloatUniform("uTint", tr, tg, tb, activeAmt);
                        holder.shader.setFloatUniform("uRainbow", rainbow);
                        holder.shader.setInputShader("uIconMap", holder.mapShader);
                        holder.iconNode.setRenderEffect(
                                RenderEffect.createRuntimeShaderEffect(holder.shader, "uBackdrop"));
                        holder.markEffectUpdated(iw, ih, activeAmt, rainbow);
                    }

                    RecordingCanvas rc = holder.iconNode.beginRecording(iw, ih);
                    rc.drawColor(0xFF07090F);
                    rc.translate(-relX, -relY);
                    rc.drawRenderNode(underNode);
                    holder.iconNode.endRecording();
                    holder.markRecorded(iw, ih, underGen, relX, relY, activeAmt, rainbow);
                }

                int save = canvas.save();
                canvas.translate(iconRect.left, iconRect.top);
                canvas.drawRenderNode(holder.iconNode);
                canvas.restoreToCount(save);
                return true;
            } catch (Throwable t) {
                if (api33Obj instanceof Api33RailNode) {
                    Api33RailNode h = (Api33RailNode) api33Obj;
                    h.failed = true;
                    try {
                        h.iconNode.discardDisplayList();
                    } catch (Throwable inner) {
                        HerLog.w(TAG, "discardDisplayList failed", inner);
                    }
                }
                HerLog.w(TAG, "GlassRailIconDrawable AGSL pass failed", t);
                return false;
            }
        }

        @Override
        public void setAlpha(int alpha) {
            masterAlpha = Math.max(0, Math.min(255, alpha));
            bmpPaint.setAlpha(masterAlpha);
            overlayPaint.setAlpha(masterAlpha);
            tintPaint.setAlpha(masterAlpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            bmpPaint.setColorFilter(colorFilter);
            overlayPaint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---- Lightweight Optical Circular Orb Glass (Feed right rail / Floating icons) ----

    public static void applyLightOrbGlass(View target, boolean enable) {
        applyLightOrbGlass(target, target, enable);
    }

    /**
     * Applies a subtle circular optical glass orb strictly centered on `iconCenterView` (MargyT-style
     * `around`/`host` alignment), even when `orbHost` has asymmetric padding or wraps layout siblings.
     */
    public static void applyLightOrbGlass(View orbHost, View iconCenterView, boolean enable) {
        if (orbHost == null || orbHost instanceof SurfaceView || orbHost instanceof TextureView) return;
        try {
            boolean want = enable && !sInLiveRoom
                    && HerTokConfig.isLiquidGlassActive()
                    && HerTokConfig.isGlassFeedOrbsEnabled();
            Object cur = orbHost.getTag(TAG_ORB_GLASS);
            if (!want) {
                if (cur != null) {
                    Object orig = orbHost.getTag(TAG_ORB_ORIG_BG);
                    orbHost.setBackground(orig instanceof Drawable ? (Drawable) orig : null);
                    orbHost.setTag(TAG_ORB_GLASS, null);
                    orbHost.setTag(TAG_ORB_ORIG_BG, null);
                }
                return;
            }
            if (cur != null && orbHost.getBackground() instanceof LightOrbGlassDrawable) {
                ((LightOrbGlassDrawable) orbHost.getBackground()).updateIconRef(iconCenterView);
                return;
            }
            Drawable origBg = orbHost.getBackground();
            if (origBg instanceof android.graphics.drawable.AnimationDrawable) return;
            orbHost.setTag(TAG_ORB_ORIG_BG, origBg);
            orbHost.setBackground(new LightOrbGlassDrawable(orbHost, iconCenterView));
            orbHost.setTag(TAG_ORB_GLASS, Boolean.TRUE);
        } catch (Throwable t) {
            HerLog.w(TAG, "applyLightOrbGlass failed", t);
        }
    }

    private static final class LightOrbGlassDrawable extends Drawable {
        private final WeakReference<View> viewRef;
        private WeakReference<View> iconRef;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edgeShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private android.graphics.RadialGradient fillGrad;
        private LinearGradient rimGrad;
        private float lastCx = Float.NaN, lastCy = Float.NaN, lastRad = -1f;

        LightOrbGlassDrawable(View host, View iconCenterView) {
            this.viewRef = new WeakReference<>(host);
            this.iconRef = new WeakReference<>(iconCenterView != null ? iconCenterView : host);
            rimPaint.setStyle(Paint.Style.STROKE);
            edgeShadowPaint.setStyle(Paint.Style.STROKE);
            edgeShadowPaint.setColor(0x1A000000);
        }

        void updateIconRef(View iconCenterView) {
            if (iconCenterView != null && iconCenterView != this.iconRef.get()) {
                this.iconRef = new WeakReference<>(iconCenterView);
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            View host = viewRef.get();
            if (host != null && (host.getVisibility() != View.VISIBLE || host.getAlpha() <= 0.01f)) return;
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w < 8 || h < 8) return;

            float density = host != null ? host.getResources().getDisplayMetrics().density : 3f;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = Math.min(20.5f * density, Math.min(w, h) * 0.45f);

            View icon = iconRef.get();
            if (icon != null && host != null && icon.getWidth() > 0 && icon.getHeight() > 0) {
                int cw = Math.max(1, icon.getWidth() - icon.getPaddingLeft() - icon.getPaddingRight());
                int ch = Math.max(1, icon.getHeight() - icon.getPaddingTop() - icon.getPaddingBottom());
                float ox = icon.getPaddingLeft() + cw * 0.5f;
                float oy = icon.getPaddingTop() + ch * 0.5f;
                View step = icon;
                int guard = 0;
                while (step != null && step != host && guard++ < 6) {
                    ox += step.getLeft();
                    oy += step.getTop();
                    ViewParent vp = step.getParent();
                    step = vp instanceof View ? (View) vp : null;
                }
                if (step == host) {
                    cx = b.left + ox;
                    cy = b.top + oy;
                    float availX = Math.min(cx - b.left, b.right - cx);
                    float availY = Math.min(cy - b.top, b.bottom - cy);
                    float fit = Math.min(availX, availY) - density;
                    float maxR = Math.max(16f * density, Math.min(20.5f * density, Math.max(cw, ch) * 0.58f));
                    radius = Math.max(6f * density, Math.min(maxR, fit > 6f * density ? fit : maxR));
                }
            }

            if (fillGrad == null || rimGrad == null || Math.abs(cx - lastCx) > 0.5f
                    || Math.abs(cy - lastCy) > 0.5f || Math.abs(radius - lastRad) > 0.5f) {
                lastCx = cx;
                lastCy = cy;
                lastRad = radius;
                fillGrad = new android.graphics.RadialGradient(
                        cx, cy, Math.max(2f, radius),
                        new int[]{0x05FFFFFF, 0x16FFFFFF, 0x30FFFFFF},
                        new float[]{0f, 0.72f, 1f},
                        Shader.TileMode.CLAMP);
                rimGrad = new LinearGradient(
                        cx - radius, cy - radius, cx + radius, cy + radius,
                        new int[]{0x80FFFFFF, 0x14FFFFFF, 0x3CFFFFFF},
                        new float[]{0f, 0.48f, 1f},
                        Shader.TileMode.CLAMP);
            }
            fillPaint.setShader(fillGrad);
            canvas.drawCircle(cx, cy, radius, fillPaint);

            float outerSw = Math.max(0.8f, 0.55f * density);
            edgeShadowPaint.setStrokeWidth(outerSw);
            canvas.drawCircle(cx, cy, Math.max(1f, radius + outerSw * 0.25f), edgeShadowPaint);

            float sw = Math.max(1f, 0.95f * density);
            rimPaint.setStrokeWidth(sw);
            rimPaint.setShader(rimGrad);
            canvas.drawCircle(cx, cy, Math.max(1f, radius - sw * 0.5f), rimPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
            rimPaint.setColorFilter(colorFilter);
        }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---- Primary Public Dock Glass Entrypoints ----

    public static void drawPreviewBackdrop(Canvas canvas, float viewW, float viewH, float density, boolean lightBg) {
        if (canvas == null || viewW < 4f || viewH < 4f) return;
        int save = canvas.save();
        canvas.clipRect(0f, 0f, viewW, viewH);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor(lightBg ? 0xFFF2F5FA : 0xFF0E121B);
        canvas.drawRect(0f, 0f, viewW, viewH, FILL_PAINT);
        drawPreviewBackdropContent(canvas, viewW, viewH, density, lightBg, FILL_PAINT);
        canvas.restoreToCount(save);
    }

    private static void drawPreviewBackdropContent(
            Canvas canvas, float viewW, float viewH, float density, boolean lightBg, Paint p) {
        int[] cols = lightBg
                ? new int[]{0xFF3E7BFA, 0xFFEB4B7B, 0xFF1BB879, 0xFFFF9B42, 0xFF7B61FF}
                : new int[]{0xFF214A8F, 0xFF8C254E, 0xFF126B4D, 0xFFA65421, 0xFF4C39A6};
        float tileW = Math.max(28f * density, viewW / 3.6f);
        float padOut = 28f * density;
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        for (int i = -1; i < 5; i++) {
            float lx = i * tileW;
            p.setColor(cols[(i + cols.length) % cols.length]);
            canvas.drawRect(lx, -padOut, lx + tileW + 1f, viewH + padOut, p);
            p.setColor(lightBg ? 0x28FFFFFF : 0x22FFFFFF);
            canvas.drawCircle(lx + tileW * 0.50f, viewH * 0.50f, Math.min(viewH * 0.42f, 22f * density), p);
        }
    }

    public static boolean drawLiveGlassDock(
            Canvas canvas, View dockView, View skipBar,
            float viewW, float viewH, float density,
            RectF barRect, float barRadius,
            RectF orbRect, float orbRadius, boolean hasOrb, float morphK,
            boolean lightBg, boolean previewMode, boolean allowVideoCapture) {
        if (dockView == null || canvas == null || barRect == null) return false;
        if (!previewMode) {
            sDockGlassActiveNow = true;
            sLastAnyBackdropUseMs = SystemClock.uptimeMillis();
        }
        if (Build.VERSION.SDK_INT < 33 || HerTokConfig.isWeakPhoneMode() || sInLiveRoom) {
            return false;
        }
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            DockRendererApi33 renderer = (obj instanceof DockRendererApi33) ? (DockRendererApi33) obj : null;
            if (renderer == null) {
                renderer = new DockRendererApi33();
                DOCK_RENDERERS.put(dockView, renderer);
            }
            return renderer.drawDockGlass(
                    canvas, dockView, skipBar,
                    viewW, viewH, density,
                    barRect, barRadius,
                    orbRect, orbRadius, hasOrb, morphK,
                    lightBg, previewMode, allowVideoCapture);
        } catch (Throwable t) {
            HerLog.w(TAG, "drawLiveGlassDock failed", t);
            return false;
        }
    }

    public static boolean drawDockWithOpticalDroplet(
            Canvas canvas, View dockView,
            float viewW, float viewH, float density,
            RectF dropletRect, float magnify, float lift, boolean lightBg,
            ContentDrawer contentDrawer) {
        if (Build.VERSION.SDK_INT < 33 || HerTokConfig.isWeakPhoneMode() || sInLiveRoom) return false;
        if (dockView == null || canvas == null || contentDrawer == null) return false;
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            DockRendererApi33 renderer = (obj instanceof DockRendererApi33) ? (DockRendererApi33) obj : null;
            if (renderer == null) {
                renderer = new DockRendererApi33();
                DOCK_RENDERERS.put(dockView, renderer);
            }
            return renderer.drawWithOpticalDroplet(
                    canvas, viewW, viewH, density, dropletRect, magnify, lift, lightBg, contentDrawer);
        } catch (Throwable t) {
            HerLog.w(TAG, "drawDockWithOpticalDroplet failed", t);
            return false;
        }
    }

    public static void pauseLiveBackdropFor(View dockView) {
        sDockGlassActiveNow = false;
        if (Build.VERSION.SDK_INT < 33 || dockView == null) return;
        try {
            SharedWindowBackdrop.pauseForConsumer(dockView);
        } catch (Throwable t) {
            HerLog.w(TAG, "pauseLiveBackdropFor failed", t);
        }
    }

    public static void onDockTabChanged(View dockView) {
        sSmoothedLum = 0.18f;
        if (Build.VERSION.SDK_INT < 33 || dockView == null) return;
        try {
            SharedWindowBackdrop.invalidateConsumerRoot(dockView);
        } catch (Throwable t) {
            HerLog.w(TAG, "onDockTabChanged failed", t);
        }
    }

    public static void detachDockView(View dockView) {
        if (dockView == null) return;
        pauseLiveBackdropFor(dockView);
        DOCK_RENDERERS.remove(dockView);
    }

    // ---- Ambient Glow & Player Lifecycle Hooks ----

    public static Bitmap getBackdropBitmap() {
        return sAmbientSample;
    }

    public static float getBackdropLuminance() {
        return sSmoothedLum;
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
        sTransitionPauseUntilMs = SystemClock.uptimeMillis() + 500L;
    }

    public static void onFeedTouchActivity(int actionMasked) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        long now = SystemClock.uptimeMillis();
        if (actionMasked == android.view.MotionEvent.ACTION_MOVE) {
            sLastScrollPulseMs = now;
        } else if (actionMasked == android.view.MotionEvent.ACTION_UP
                || actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            sLastRailTapMs = now;
            if (!LIVE_RAIL_ICONS.isEmpty()) {
                MAIN.removeCallbacks(RAIL_POLL_RUNNABLE);
                MAIN.postDelayed(RAIL_POLL_RUNNABLE, 160L);
                MAIN.postDelayed(RAIL_POLL_RUNNABLE, 420L);
                MAIN.postDelayed(RAIL_POLL_RUNNABLE, 850L);
            }
            if ((now - sLastScrollPulseMs) < 420L) {
                sLastScrollPulseMs = now;
                for (SharedWindowBackdrop sb : new ArrayList<>(SharedWindowBackdrop.BY_ROOT.values())) {
                    if (sb != null && !sb.consumers.isEmpty()) {
                        sb.watcher.pulseFromInput(true);
                    }
                }
            }
        }
    }

    public static void onFeedScrollPulse(float deltaY, float density) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode() || !sDockGlassActiveNow) return;
        float d = Math.max(1f, density);
        float norm = Math.max(-1f, Math.min(1f, deltaY / (42f * d)));
        float mag = Math.abs(norm);
        if (mag < 0.04f) return;
        sScrollImpulse = Math.min(1f, Math.max(sScrollImpulse * 0.72f, mag));
        sScrollDirection = norm;
        sLastScrollPulseMs = SystemClock.uptimeMillis();
        for (SharedWindowBackdrop sb : new ArrayList<>(SharedWindowBackdrop.BY_ROOT.values())) {
            if (sb != null && !sb.consumers.isEmpty()) {
                sb.watcher.pulseFromInput(true);
            }
        }
        HerNavStyler.onLiveBackdropUpdated();
    }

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
                && !HerTokConfig.isWeakPhoneMode()
                && (sDockGlassActiveNow || HerTokConfig.isAmbientGlow());
    }

    public static boolean isRecording() {
        return Build.VERSION.SDK_INT >= 33 && SharedWindowBackdrop.sRecordingDepth > 0;
    }

    public static void onPlayerResumed(Object controller, String aid) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        MAIN.post(() -> bindPlayerSurface(controller, aid, true));
    }

    public static void onPlayerProgress(Object controller, String aid, long positionMs) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        sPlayerActive = true;
        if (!HerTokConfig.isAmbientGlow() || sDockGlassActiveNow) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastAmbientSampleMs < 550L) return;
        MAIN.post(() -> bindPlayerSurface(controller, aid, false));
    }

    public static void onPlayerPaused(Object controller, String aid) {
        MAIN.post(() -> {
            if (controller == sActiveCtrl.get() || (aid != null && aid.equals(sActiveAid))) {
                sPlayerActive = false;
            }
        });
    }

    private static volatile long sLastTexNotifyMs = 0L;

    public static void onTextureUpdated(SurfaceTexture texture) {
        if (texture == null || sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        long now = SystemClock.uptimeMillis();
        if (now < sTransitionPauseUntilMs || (now - sLastTexNotifyMs) < 85L) return;
        sLastTexNotifyMs = now;
        if (sDockGlassActiveNow) {
            View hostRoot = sPrimaryHostRoot.get();
            if (hostRoot != null) {
                SharedWindowBackdrop.notifyLiveTextureTick(hostRoot);
            } else {
                HerNavStyler.onLiveBackdropUpdated();
            }
        }
    }

    private static void bindPlayerSurface(Object controller, String aid, boolean reset) {
        if (controller == null) return;
        try {
            String nextAid = aid != null ? aid : "";
            boolean aidChanged = !nextAid.equals(sActiveAid);
            View videoView = findVideoViewFromController(controller);
            sActiveCtrl = new WeakReference<>(controller);
            sActiveAid = nextAid;
            sPlayerActive = true;
            if (reset || aidChanged) {
                SurfaceVideoCopy.clearLastGood();
                if (aidChanged) {
                    sAmbientSample = null;
                }
                for (SharedWindowBackdrop sb : new ArrayList<>(SharedWindowBackdrop.BY_ROOT.values())) {
                    if (sb == null) continue;
                    sb.cachedSurfaces.clear();
                    sb.lastSurfaceScanMs = 0L;
                    sb.recordedWatcherGen = -1;
                    sb.recordedAtMs = 0L;
                    sb.lastConsumerHash = 0;
                    sb.watcher.generation++;
                    sb.invalidateAllConsumers();
                }
            }
            if (videoView instanceof TextureView) {
                sActiveTextureView = new WeakReference<>((TextureView) videoView);
                sActiveSurfaceView.clear();
                if (HerTokConfig.isAmbientGlow() && !sDockGlassActiveNow) {
                    sampleAmbientTexture((TextureView) videoView);
                }
            } else if (videoView instanceof SurfaceView) {
                sActiveSurfaceView = new WeakReference<>((SurfaceView) videoView);
                sActiveTextureView.clear();
                if (HerTokConfig.isAmbientGlow() && !sDockGlassActiveNow) {
                    sampleAmbientSurface((SurfaceView) videoView);
                }
            }
            if ((reset || aidChanged) && sDockGlassActiveNow) {
                HerNavStyler.onLiveBackdropUpdated();
            }
        } catch (Throwable t) {
            HerLog.w(TAG, "bindPlayerSurface failed", t);
        }
    }

    private static void sampleAmbientTexture(TextureView tv) {
        long now = SystemClock.uptimeMillis();
        if (now - sLastAmbientSampleMs < 550L) return;
        sLastAmbientSampleMs = now;
        try {
            if (!tv.isAvailable() || tv.getWidth() < 16 || tv.getHeight() < 16) return;
            Bitmap bmp = tv.getBitmap(36, 20);
            if (bmp != null) {
                sAmbientSample = bmp;
                updateBottomLuminance(bmp);
            }
        } catch (Throwable t) {
            HerLog.w(TAG, "sampleAmbientTexture failed", t);
        }
    }

    private static void sampleAmbientSurface(SurfaceView sv) {
        if (Build.VERSION.SDK_INT < 26) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastAmbientSampleMs < 600L) return;
        if (!sAmbientCopyBusy.compareAndSet(false, true)) return;
        sLastAmbientSampleMs = now;
        try {
            SurfaceHolder holder = sv.getHolder();
            Surface surface = holder != null ? holder.getSurface() : null;
            if (surface == null || !surface.isValid() || sv.getWidth() < 16 || sv.getHeight() < 16) {
                sAmbientCopyBusy.set(false);
                return;
            }
            final Bitmap dst = Bitmap.createBitmap(36, 20, Bitmap.Config.ARGB_8888);
            PixelCopy.request(sv, dst, res -> {
                try {
                    if (res == PixelCopy.SUCCESS) {
                        sAmbientSample = dst;
                        updateBottomLuminance(dst);
                    }
                } finally {
                    sAmbientCopyBusy.set(false);
                }
            }, getCopyHandler());
        } catch (Throwable t) {
            sAmbientCopyBusy.set(false);
            HerLog.w(TAG, "sampleAmbientSurface failed", t);
        }
    }

    private static void updateBottomLuminance(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return;
        try {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w < 4 || h < 4) return;
            int yStart = Math.max(0, (int) (h * 0.78f));
            int stepX = Math.max(1, w / 8);
            int stepY = Math.max(1, (h - yStart) / 3);
            double sum = 0.0;
            int cnt = 0;
            for (int y = yStart; y < h; y += stepY) {
                for (int x = stepX / 2; x < w; x += stepX) {
                    int px = bmp.getPixel(x, y);
                    sum += (0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)) / 255.0;
                    cnt++;
                }
            }
            if (cnt > 0) {
                float cur = (float) (sum / cnt);
                sSmoothedLum = sSmoothedLum * 0.78f + cur * 0.22f;
            }
        } catch (Throwable t) {
            HerLog.w(TAG, "updateBottomLuminance failed", t);
        }
    }

    private static float measureContentBottomFraction(Bitmap bmp) {
        if (bmp == null || bmp.isRecycled()) return 1.0f;
        try {
            int w = bmp.getWidth();
            int h = bmp.getHeight();
            if (w < 6 || h < 8) return 1.0f;
            int stepX = Math.max(1, w / 8);
            int yMin = Math.max(1, h / 2);
            for (int y = h - 1; y >= yMin; y--) {
                float lumSum = 0f;
                int cnt = 0;
                for (int x = stepX / 2; x < w; x += stepX) {
                    int px = bmp.getPixel(x, y);
                    int r = Color.red(px);
                    int g = Color.green(px);
                    int b = Color.blue(px);
                    float maxCh = Math.max(r, Math.max(g, b)) / 255.0f;
                    lumSum += maxCh;
                    cnt++;
                }
                if (cnt > 0 && (lumSum / cnt) > 0.065f) {
                    return Math.min(1.0f, (y + 1) / (float) h);
                }
            }
        } catch (Throwable ignored) {
        }
        return 1.0f;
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
        } catch (Throwable t) {
            HerLog.w(TAG, "findVideoViewFromController invoke failed", t);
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

    // ---- Android <= 12 / Weak Phone / Nested Lightweight Glass ----

    public static void drawLightweightGlass(
            Canvas canvas, RectF bounds, float radius,
            boolean lightBg, boolean nestedOrSmall, float density) {
        if (canvas == null || bounds == null || bounds.width() < 2f || bounds.height() < 2f) return;
        float r = Math.min(radius, Math.min(bounds.width(), bounds.height()) * 0.5f);
        float alphaFrac = Math.max(0.22f, Math.min(0.92f, HerTokConfig.getGlassAlpha() / 100f));
        int fillAlpha = nestedOrSmall
                ? (lightBg ? 0x56 : 0x42)
                : Math.round((lightBg ? (0.62f + alphaFrac * 0.22f) : (0.38f + alphaFrac * 0.34f)) * 255f);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor((fillAlpha << 24) | (lightBg ? 0x00F6F8FC : 0x00141822));
        canvas.drawRoundRect(bounds, r, r, FILL_PAINT);

        float bw = bounds.width();
        float bh = bounds.height();
        if (sCachedRimShader == null || Math.abs(sLastRimW - bw) > 1f || Math.abs(sLastRimH - bh) > 1f
                || sLastRimLight != lightBg || !sLastRimGlass) {
            sLastRimW = bw;
            sLastRimH = bh;
            sLastRimLight = lightBg;
            sLastRimGlass = true;
            int hiA = lightBg ? 148 : 132;
            int midA = 20;
            int loA = lightBg ? 72 : 84;
            sCachedRimShader = new LinearGradient(
                    0f, 0f, bw, bh,
                    new int[]{(hiA << 24) | 0xFFFFFF, (midA << 24) | 0xFFFFFF, (loA << 24) | 0xFFFFFF},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP);
        }
        float sw = Math.max(1f, 0.9f * density);
        RIM_PAINT.setStyle(Paint.Style.STROKE);
        RIM_PAINT.setStrokeWidth(sw);
        RIM_PAINT.setShader(sCachedRimShader);
        RIM_RECT.set(bounds);
        RIM_RECT.inset(sw * 0.5f, sw * 0.5f);
        int save = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        FALLBACK_RECT.set(sw * 0.5f, sw * 0.5f, bw - sw * 0.5f, bh - sw * 0.5f);
        canvas.drawRoundRect(FALLBACK_RECT, Math.max(1f, r - sw * 0.5f), Math.max(1f, r - sw * 0.5f), RIM_PAINT);
        canvas.restoreToCount(save);
    }

    public static void drawSimpleFallbackGlass(Canvas canvas, RectF bounds, float radius, boolean lightBg, float density) {
        drawLightweightGlass(canvas, bounds, radius, lightBg, false, density);
    }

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
        int userAlpha = Math.round(HerTokConfig.getGlassAlpha() * 2.55f);
        int overlayAlpha = fluentStyle
                ? Math.max(145, Math.min(225, userAlpha + 36))
                : (glassEnabled ? Math.max(72, Math.min(198, userAlpha)) : 238);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setShader(null);
        FILL_PAINT.setAlpha(255);
        FILL_PAINT.setColor((tintColor & 0x00FFFFFF) | (overlayAlpha << 24));
        canvas.drawRoundRect(bounds, r, r, FILL_PAINT);

        float bw = bounds.width();
        float bh = bounds.height();
        if (sCachedRimShader == null || Math.abs(sLastRimW - bw) > 1f || Math.abs(sLastRimH - bh) > 1f
                || sLastRimGlass != glassEnabled) {
            sLastRimW = bw;
            sLastRimH = bh;
            sLastRimGlass = glassEnabled;
            sLastRimLight = false;
            int hiA = glassEnabled ? 170 : 60;
            int midA = glassEnabled ? 28 : 16;
            int loA = glassEnabled ? 96 : 28;
            sCachedRimShader = new LinearGradient(
                    0f, 0f, bw, bh,
                    new int[]{(hiA << 24) | 0xFFFFFF, (midA << 24) | 0xFFFFFF, (loA << 24) | 0xFFFFFF},
                    new float[]{0f, 0.48f, 1f},
                    Shader.TileMode.CLAMP);
        }
        RIM_PAINT.setStyle(Paint.Style.STROKE);
        RIM_PAINT.setStrokeWidth(Math.max(1f, bh * 0.020f));
        RIM_PAINT.setShader(sCachedRimShader);
        int save = canvas.save();
        canvas.translate(bounds.left, bounds.top);
        FALLBACK_RECT.set(0.8f, 0.8f, bw - 0.8f, bh - 0.8f);
        canvas.drawRoundRect(FALLBACK_RECT, Math.max(0f, r - 0.8f), Math.max(0f, r - 0.8f), RIM_PAINT);
        canvas.restoreToCount(save);
    }

    public static void drawMagnifiedBackdrop(
            Canvas canvas, RectF dockBounds, RectF lensBounds, float lensCornerRadius, float expandFactor) {
        // Retained for binary compatibility
    }

    // ---- Comments, Share & Long-Press Sheets Styler (controlled by KEY_GLASS_SHEETS) ----

    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (isExcludedAutoGlassActivity(activity.getClass().getName())) return;
        registerPrimaryHost(activity);
        sPendingGlassAct = new WeakReference<>(activity);
        MAIN.removeCallbacks(TOTAL_GLASS_TASK);
        MAIN.postDelayed(TOTAL_GLASS_TASK, 90L);
    }

    public static void onHostWindowFocusChanged(Activity activity, boolean hasFocus) {
        if (activity == null || activity.isFinishing() || isExcludedAutoGlassActivity(activity.getClass().getName())) return;
        if (hasFocus) {
            registerPrimaryHost(activity);
            return;
        }
        boolean enable = HerTokConfig.isGlassSheetsEnabled()
                && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
        if (!enable || sInLiveRoom) return;
        final WeakReference<Activity> actRef = new WeakReference<>(activity);
        MAIN.postDelayed(() -> inspectExternalWindows(actRef.get()), 55L);
        MAIN.postDelayed(() -> inspectExternalWindows(actRef.get()), 210L);
    }

    public static void onCommentCellBound(View itemView) {
        if (itemView == null || sInLiveRoom) return;
        final View root = itemView.getRootView();
        boolean enable = HerTokConfig.isGlassSheetsEnabled()
                && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
        if (!enable) {
            if (root instanceof ViewGroup && root.getTag(TAG_ROOT_GLASS_APPLIED) != null) {
                restoreSheetsRecursive((ViewGroup) root, 0);
                root.setTag(TAG_ROOT_GLASS_APPLIED, null);
            }
            return;
        }
        itemView.post(() -> {
            try {
                if (!itemView.isAttachedToWindow()) return;
                applyCommentChainGlass(itemView);
            } catch (Throwable t) {
                HerLog.w(TAG, "applyCommentChainGlass failed", t);
            }
        });
    }

    private static void applyCommentChainGlass(View itemView) {
        View root = itemView.getRootView();
        if (!(root instanceof ViewGroup) || isSkipAutoGlassTree(root)) return;
        Context ctx = root.getContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        int rootW = root.getWidth();
        int rootH = root.getHeight();
        if (rootW < 100 || rootH < 100) return;

        // Walk strictly upward from the actual comment cell to locate TikTok's real outer sheet container!
        ViewGroup sheetContainer = null;
        int minTop = Math.round(22f * d);
        ViewParent p = itemView.getParent();
        int steps = 0;
        while (p instanceof ViewGroup && p != root && steps++ < 18) {
            ViewGroup vg = (ViewGroup) p;
            if (vg.getId() == android.R.id.content) break;
            String cn = vg.getClass().getName().toLowerCase(Locale.ROOT);
            boolean isPager = cn.contains("viewpager") || cn.contains("recyclerview");
            int w = vg.getWidth();
            int h = vg.getHeight();
            if (!isPager && w >= rootW * 0.72f && h >= rootH * 0.25f) {
                if (isSheetLikeClass(vg.getClass())
                        || (h < rootH * 0.96f && (vg.getTop() >= minTop || vg.getBackground() != null))) {
                    sheetContainer = vg;
                }
            }
            p = vg.getParent();
        }
        if (sheetContainer == null) {
            if (root != sPrimaryHostRoot.get()) {
                HerTokTheme theme = HerTokTheme.resolve(ctx);
                float radiusDp = Math.max(22f, HerTokConfig.getGlassRadiusDp());
                applyGlassToWindowRoot((ViewGroup) root, theme, radiusDp, d, true);
            }
            return;
        }
        if (sheetContainer.getTag(TAG_TOTAL_GLASS) != null) {
            clearInnerSolidBackdrops(sheetContainer, Math.max(1, sheetContainer.getWidth()), 0);
            return;
        }

        if (root != sPrimaryHostRoot.get()) {
            softenDialogScrim((ViewGroup) root);
        } else if (sheetContainer.getParent() instanceof ViewGroup) {
            softenDialogScrim((ViewGroup) sheetContainer.getParent());
        }
        float radiusDp = Math.max(24f, HerTokConfig.getGlassRadiusDp());
        boolean shrunkSplitVideo = hasSplitShrunkVideoAboveSheet(root, sheetContainer, d);
        applyGlassSheetToContainer(sheetContainer, radiusDp, d, true, shrunkSplitVideo);
        root.setTag(TAG_ROOT_GLASS_APPLIED, Boolean.TRUE);
    }

    private static boolean hasSplitShrunkVideoAboveSheet(View root, View sheetContainer, float density) {
        if (!(root instanceof ViewGroup) || sheetContainer == null) return false;
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (rw <= 0 || rh <= 0) return false;
        if (sheetContainer.getTop() < Math.round(60f * density)) return false;
        View vid = findVisibleVideoView((ViewGroup) root, 0);
        if (vid == null) return false;
        int vw = vid.getWidth();
        int vh = vid.getHeight();
        return vw > 0 && vh > 0 && vw < rw * 0.88f && vh < rh * 0.62f;
    }

    private static View findVisibleVideoView(ViewGroup vg, int depth) {
        if (vg == null || depth > 14 || vg.getVisibility() != View.VISIBLE) return null;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch == null || ch.getVisibility() != View.VISIBLE) continue;
            if ((ch instanceof SurfaceView || ch instanceof TextureView) && ch.getWidth() > 20 && ch.getHeight() > 20) {
                return ch;
            }
            if (ch instanceof ViewGroup) {
                View hit = findVisibleVideoView((ViewGroup) ch, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static Activity unwrapActivity(Context ctx) {
        int guard = 0;
        while (ctx instanceof android.content.ContextWrapper && guard++ < 10) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((android.content.ContextWrapper) ctx).getBaseContext();
        }
        return ctx instanceof Activity ? (Activity) ctx : null;
    }

    private static void applyGlassSheetToContainer(
            ViewGroup vg, float radiusDp, float density, boolean bottomSheet, boolean lightweightOnly) {
        if (vg == null || vg.getTag(TAG_TOTAL_GLASS) != null) return;
        Drawable origBg = vg.getBackground();
        if (origBg instanceof GlassSurfaceDrawable) return;
        Boolean forcedLight = inferForcedLight(origBg);
        vg.setTag(TAG_TOTAL_GLASS_ORIG_BG, origBg);
        vg.setTag(TAG_TOTAL_GLASS_ORIG_OUTLINE, vg.getOutlineProvider());
        vg.setTag(TAG_TOTAL_GLASS_ORIG_CLIP, vg.getClipToOutline());

        Drawable glass = new GlassSurfaceDrawable(vg, bottomSheet, radiusDp, false, lightweightOnly, forcedLight, origBg);
        vg.setBackground(glass);
        vg.setOutlineProvider(getOutlineProvider(Math.round(radiusDp * density), bottomSheet));
        vg.setClipToOutline(true);
        vg.setTag(TAG_TOTAL_GLASS, Boolean.TRUE);
        clearInnerSolidBackdrops(vg, Math.max(1, vg.getWidth()), 0);
    }

    private static Boolean inferForcedLight(Drawable bg) {
        if (bg instanceof ColorDrawable) {
            int col = ((ColorDrawable) bg).getColor();
            if (Color.alpha(col) >= 0x18) {
                double lum = (0.299 * Color.red(col) + 0.587 * Color.green(col) + 0.114 * Color.blue(col)) / 255.0;
                return lum > 0.54;
            }
        } else if (Build.VERSION.SDK_INT >= 24 && bg instanceof GradientDrawable) {
            try {
                android.content.res.ColorStateList csl = ((GradientDrawable) bg).getColor();
                if (csl != null) {
                    int col = csl.getDefaultColor();
                    double lum = (0.299 * Color.red(col) + 0.587 * Color.green(col) + 0.114 * Color.blue(col)) / 255.0;
                    return lum > 0.54;
                }
            } catch (Throwable t) {
                HerLog.w(TAG, "inferForcedLight GradientDrawable failed", t);
            }
        }
        return null;
    }

    private static boolean hasOpaquePanelBackground(Drawable bg) {
        if (bg == null) return false;
        if (bg instanceof ColorDrawable) {
            return Color.alpha(((ColorDrawable) bg).getColor()) >= 0x88;
        }
        if (Build.VERSION.SDK_INT >= 24 && bg instanceof GradientDrawable) {
            try {
                GradientDrawable gd = (GradientDrawable) bg;
                android.content.res.ColorStateList csl = gd.getColor();
                if (csl != null) return Color.alpha(csl.getDefaultColor()) >= 0x88;
                int[] cols = gd.getColors();
                if (cols != null && cols.length > 0) return Color.alpha(cols[0]) >= 0x88;
            } catch (Throwable t) {
                HerLog.w(TAG, "hasOpaquePanelBackground failed", t);
            }
        }
        return false;
    }

    private static void inspectExternalWindows(Activity hostAct) {
        if (Build.VERSION.SDK_INT < 29 || hostAct == null || hostAct.isFinishing()) return;
        boolean enable = HerTokConfig.isGlassSheetsEnabled()
                && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
        List<View> windows = Api29WindowAccess.getGlobalWindowViews();
        if (windows == null || windows.isEmpty()) return;
        View primaryRoot = sPrimaryHostRoot.get();
        HerTokTheme theme = HerTokTheme.resolve(hostAct);
        float density = hostAct.getResources().getDisplayMetrics().density;
        float radiusDp = Math.max(22f, HerTokConfig.getGlassRadiusDp());
        for (int i = 0; i < windows.size(); i++) {
            View wRoot = windows.get(i);
            if (!(wRoot instanceof ViewGroup) || wRoot == primaryRoot) continue;
            if (isSkipAutoGlassTree(wRoot)) continue;
            ViewGroup.LayoutParams wlp = wRoot.getLayoutParams();
            if (wlp instanceof android.view.WindowManager.LayoutParams) {
                int wType = ((android.view.WindowManager.LayoutParams) wlp).type;
                // Skip other full-screen Activity windows (e.g. Settings/Profile hosts); target Dialogs/Popups!
                if (wType == android.view.WindowManager.LayoutParams.TYPE_BASE_APPLICATION) continue;
            }
            if (!enable) {
                restoreSheetsRecursive((ViewGroup) wRoot, 0);
                wRoot.setTag(TAG_ROOT_GLASS_APPLIED, null);
                continue;
            }
            if (wRoot.getVisibility() != View.VISIBLE || wRoot.getWidth() < Math.round(180f * density)) continue;
            applyGlassToWindowRoot((ViewGroup) wRoot, theme, radiusDp, density, true);
        }
    }

    private static final class Api29WindowAccess {
        static List<View> getGlobalWindowViews() {
            if (Build.VERSION.SDK_INT < 29) return Collections.emptyList();
            try {
                return WindowInspector.getGlobalWindowViews();
            } catch (Throwable t) {
                HerLog.w(TAG, "WindowInspector.getGlobalWindowViews failed", t);
                return Collections.emptyList();
            }
        }
    }

    private static void ensureHierarchyWatcher(Activity activity) {
        Window w = activity.getWindow();
        View decor = w != null ? w.getDecorView() : null;
        if (!(decor instanceof ViewGroup)) return;
        attachHierarchyWatcherRecursive((ViewGroup) decor, 0);
    }

    private static final Runnable HIERARCHY_RESTYLE_TASK = () -> {
        Activity act = sPrimaryHostActivity.get();
        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
            applyTotalGlassImmediate(act);
        }
    };

    private static void attachHierarchyWatcherRecursive(ViewGroup group, int depth) {
        if (group == null || depth > 1) return;
        String gcn = group.getClass().getName().toLowerCase(Locale.ROOT);
        if (gcn.contains("recyclerview") || gcn.contains("viewpager")) return;
        if (group.getTag(TAG_WATCHER_ATTACHED) == null) {
            group.setTag(TAG_WATCHER_ATTACHED, Boolean.TRUE);
            if (depth == 0) {
                group.getViewTreeObserver().addOnWindowFocusChangeListener(hasFocus -> {
                    Context ctx = group.getContext();
                    Activity hostAct = ctx instanceof Activity ? (Activity) ctx : sPrimaryHostActivity.get();
                    if (hostAct == null || hostAct.isFinishing() || isExcludedAutoGlassActivity(hostAct.getClass().getName())) {
                        return;
                    }
                    if (!hasFocus) {
                        boolean enable = HerTokConfig.isGlassSheetsEnabled()
                                && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
                        if (!enable || sInLiveRoom) return;
                        final WeakReference<Activity> actRef = new WeakReference<>(hostAct);
                        MAIN.postDelayed(() -> inspectExternalWindows(actRef.get()), 55L);
                        MAIN.postDelayed(() -> inspectExternalWindows(actRef.get()), 210L);
                    } else {
                        registerPrimaryHost(hostAct);
                    }
                });
            }
            group.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    if (child == null || sInLiveRoom) return;
                    boolean enable = HerTokConfig.isGlassSheetsEnabled()
                            && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
                    if (!enable) return;
                    if (child instanceof ViewGroup && depth == 0 && child.getId() == android.R.id.content) {
                        attachHierarchyWatcherRecursive((ViewGroup) child, 1);
                    }
                    if (depth <= 1 && child instanceof ViewGroup
                            && (SystemClock.uptimeMillis() - sLastScrollPulseMs) > 120L) {
                        MAIN.removeCallbacks(HIERARCHY_RESTYLE_TASK);
                        MAIN.postDelayed(HIERARCHY_RESTYLE_TASK, 220L);
                    }
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                }
            });
        }
        if (depth == 0) {
            View content = group.findViewById(android.R.id.content);
            if (content instanceof ViewGroup && content != group) {
                attachHierarchyWatcherRecursive((ViewGroup) content, 1);
            }
        }
    }

    private static void applyTotalGlassImmediate(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (isExcludedAutoGlassActivity(activity.getClass().getName())) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastTotalGlassMs < 90L) return;
        sLastTotalGlassMs = now;
        try {
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : activity.findViewById(android.R.id.content);
            if (decor != null && decor.hasWindowFocus() && sPrimaryHostActivity.get() != activity) {
                sPrimaryHostActivity = new WeakReference<>(activity);
                sPrimaryHostRoot = new WeakReference<>(decor);
            }
            if (!(decor instanceof ViewGroup) || isSkipAutoGlassTree(decor)) return;
            boolean enable = HerTokConfig.isGlassSheetsEnabled()
                    && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
            HerTokTheme theme = HerTokTheme.resolve(activity);
            if (!enable) {
                restoreSheetsRecursive((ViewGroup) decor, 0);
                inspectExternalWindows(activity);
                return;
            }
            float density = activity.getResources().getDisplayMetrics().density;
            float radiusDp = Math.max(22f, HerTokConfig.getGlassRadiusDp());
            View content = activity.findViewById(android.R.id.content);
            if (content instanceof ViewGroup) {
                restyleSheetsRecursive((ViewGroup) content, theme, radiusDp, density, 0, false);
            }
            inspectExternalWindows(activity);
        } catch (Throwable t) {
            HerLog.w(TAG, "applyTotalGlassImmediate failed", t);
        }
    }

    private static void applyGlassToWindowRoot(
            ViewGroup root, HerTokTheme theme, float radiusDp, float density, boolean externalWindow) {
        if (externalWindow) {
            softenDialogScrim(root);
        }
        restyleSheetsRecursive(root, theme, radiusDp, density, 0, externalWindow);
    }

    private static void softenDialogScrim(ViewGroup root) {
        if (root == null) return;
        Drawable bg = root.getBackground();
        if (bg instanceof ColorDrawable) {
            int col = ((ColorDrawable) bg).getColor();
            int a = Color.alpha(col);
            if (a > 0x52) {
                if (root.getTag(TAG_SCRIM_ORIG_ALPHA) == null) {
                    root.setTag(TAG_SCRIM_ORIG_ALPHA, a);
                }
                root.setBackgroundColor((col & 0x00FFFFFF) | 0x3C000000);
            }
        }
    }

    private static boolean isSheetLikeClass(Class<?> c) {
        Boolean cached = CLASS_SHEET_CACHE.get(c);
        if (cached != null) return cached;
        String cls = c.getName().toLowerCase(Locale.ROOT);
        boolean res = cls.contains("bottomsheet") || cls.contains("tuxsheet") || cls.contains("sheet")
                || cls.contains("dialog") || cls.contains("sharepanel") || cls.contains("comment")
                || cls.contains("longpress") || cls.contains("actionpanel");
        if (CLASS_SHEET_CACHE.size() < 512) CLASS_SHEET_CACHE.put(c, res);
        return res;
    }

    private static boolean looksLikeSheetContainer(ViewGroup vg, float density, boolean externalWindow) {
        if (isGlassSurface(vg) || isSkipAutoGlassTree(vg)) return false;
        Drawable bg = vg.getBackground();
        if (bg instanceof GlassSurfaceDrawable) return false;
        if (isSheetLikeClass(vg.getClass())) {
            return bg != null || vg.getClass().getName().toLowerCase(Locale.ROOT).contains("sheet");
        }
        int w = vg.getWidth();
        int h = vg.getHeight();
        int rootW = vg.getRootView() != null ? vg.getRootView().getWidth() : w;
        int rootH = vg.getRootView() != null ? vg.getRootView().getHeight() : h;
        if (w <= 0 || h <= 0 || rootW <= 0 || rootH <= 0) return false;
        boolean wide = w >= rootW * 0.72f;
        boolean tallEnough = h >= Math.round(130f * density) && h < rootH * 0.94f;
        if (externalWindow) {
            return wide && tallEnough && bg != null && vg.getChildCount() > 0;
        }
        return false;
    }

    private static void restyleSheetsRecursive(
            ViewGroup group, HerTokTheme theme, float radiusDp, float density, int depth, boolean externalWindow) {
        int maxDepth = externalWindow ? 8 : 4;
        if (group == null || depth > maxDepth || group.getVisibility() != View.VISIBLE) return;
        if (group.getTag(TAG_SKIP_AUTO_GLASS) != null) return;
        String gcn = group.getClass().getName().toLowerCase(Locale.ROOT);
        if (!externalWindow && (gcn.contains("recyclerview") || gcn.contains("viewpager") || gcn.contains("webview"))) {
            return;
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null || child.getVisibility() != View.VISIBLE) continue;
            if (child.getTag(TAG_SKIP_AUTO_GLASS) != null) continue;
            if (child instanceof TextureView || child instanceof SurfaceView) continue;

            if (child instanceof ViewGroup && child.getTag(TAG_TOTAL_GLASS) == null) {
                ViewGroup vg = (ViewGroup) child;
                if (looksLikeSheetContainer(vg, density, externalWindow)) {
                    Drawable origBg = vg.getBackground();
                    if (origBg instanceof ColorDrawable && Color.alpha(((ColorDrawable) origBg).getColor()) < 0x10 && !externalWindow) {
                        continue;
                    }
                    boolean bottomSheet = true;
                    View rootView = vg.getRootView();
                    int rootH = rootView != null ? rootView.getHeight() : 0;
                    if (externalWindow && vg.getTop() >= Math.round(8f * density)
                            && (rootH - vg.getBottom()) >= Math.round(8f * density)) {
                        bottomSheet = false;
                    } else if (rootH > 0 && vg.getBottom() > 0 && vg.getBottom() < rootH - Math.round(64f * density)) {
                        bottomSheet = false;
                    }
                    applyGlassSheetToContainer(vg, radiusDp, density, bottomSheet, false);
                    continue;
                }
            }
            if (child instanceof ViewGroup) {
                restyleSheetsRecursive((ViewGroup) child, theme, radiusDp, density, depth + 1, externalWindow);
            }
        }
    }

    private static void clearInnerSolidBackdrops(ViewGroup root, int sheetW, int depth) {
        if (root == null || depth > 7) return;
        for (int i = 0; i < root.getChildCount(); i++) {
            View ch = root.getChildAt(i);
            if (!(ch instanceof ViewGroup)) continue;
            Drawable bg = ch.getBackground();
            if (bg != null && !(bg instanceof GlassSurfaceDrawable) && ch.getWidth() >= sheetW * 0.65f) {
                boolean isTransparentColor = (bg instanceof ColorDrawable) && Color.alpha(((ColorDrawable) bg).getColor()) < 0x14;
                if (!isTransparentColor && !(ch instanceof android.widget.EditText)) {
                    if (ch.getTag(TAG_INNER_BG_CLEARED) == null) {
                        ch.setTag(TAG_TOTAL_GLASS_ORIG_BG, bg);
                        ch.setTag(TAG_INNER_BG_CLEARED, Boolean.TRUE);
                        ch.setBackgroundColor(Color.TRANSPARENT);
                    }
                }
            }
            clearInnerSolidBackdrops((ViewGroup) ch, sheetW, depth + 1);
        }
    }

    private static ViewOutlineProvider getOutlineProvider(int radiusPx, boolean topOnly) {
        ConcurrentHashMap<Integer, ViewOutlineProvider> cache = topOnly ? TOP_OUTLINE_CACHE : ALL_OUTLINE_CACHE;
        ViewOutlineProvider provider = cache.get(radiusPx);
        if (provider == null) {
            provider = new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    int w = view.getWidth();
                    int h = view.getHeight();
                    if (w <= 0 || h <= 0) return;
                    if (topOnly) {
                        outline.setRoundRect(0, 0, w, h + radiusPx, radiusPx);
                    } else {
                        outline.setRoundRect(0, 0, w, h, radiusPx);
                    }
                }
            };
            cache.put(radiusPx, provider);
        }
        return provider;
    }

    private static void restoreSheetsRecursive(ViewGroup group, int depth) {
        if (group == null || depth > 10) return;
        Object scrimOrig = group.getTag(TAG_SCRIM_ORIG_ALPHA);
        if (scrimOrig instanceof Integer && group.getBackground() instanceof ColorDrawable) {
            int col = ((ColorDrawable) group.getBackground()).getColor();
            group.setBackgroundColor((col & 0x00FFFFFF) | (((Integer) scrimOrig) << 24));
            group.setTag(TAG_SCRIM_ORIG_ALPHA, null);
        }
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null) continue;
            if (child.getTag(TAG_INNER_BG_CLEARED) != null) {
                Object orig = child.getTag(TAG_TOTAL_GLASS_ORIG_BG);
                if (orig instanceof Drawable) child.setBackground((Drawable) orig);
                child.setTag(TAG_TOTAL_GLASS_ORIG_BG, null);
                child.setTag(TAG_INNER_BG_CLEARED, null);
            }
            if (child.getTag(TAG_TOTAL_GLASS) != null) {
                Object orig = child.getTag(TAG_TOTAL_GLASS_ORIG_BG);
                child.setBackground(orig instanceof Drawable ? (Drawable) orig : null);
                Object origOut = child.getTag(TAG_TOTAL_GLASS_ORIG_OUTLINE);
                if (origOut instanceof ViewOutlineProvider) {
                    child.setOutlineProvider((ViewOutlineProvider) origOut);
                }
                Object origClip = child.getTag(TAG_TOTAL_GLASS_ORIG_CLIP);
                if (origClip instanceof Boolean) {
                    child.setClipToOutline((Boolean) origClip);
                }
                markGlassSurface(child, false);
                child.setTag(TAG_TOTAL_GLASS, null);
                child.setTag(TAG_TOTAL_GLASS_ORIG_BG, null);
                child.setTag(TAG_TOTAL_GLASS_ORIG_OUTLINE, null);
                child.setTag(TAG_TOTAL_GLASS_ORIG_CLIP, null);
            }
            if (child instanceof ViewGroup) {
                restoreSheetsRecursive((ViewGroup) child, depth + 1);
            }
        }
    }

    public static void applyModalBlurEffect(View backdropView, boolean enable) {
        if (backdropView == null || Build.VERSION.SDK_INT < 33) return;
        try {
            boolean wantBlur = enable
                    && HerTokConfig.isGlassSheetsEnabled()
                    && HerTokConfig.isLiquidGlassActive()
                    && !HerTokConfig.isWeakPhoneMode()
                    && PerfGovernor.INSTANCE.allowBlur();
            float blurDp = getEffectiveBlurDp(HerTokConfig.getGlassBlurDp());
            if (wantBlur && blurDp > 0.4f) {
                float px = Math.max(4f, blurDp * backdropView.getResources().getDisplayMetrics().density);
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP));
            } else {
                backdropView.setRenderEffect(null);
            }
        } catch (Throwable t) {
            HerLog.w(TAG, "applyModalBlurEffect failed", t);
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
