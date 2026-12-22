/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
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
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Live GPU Liquid Glass Engine for HerTok (API 31+ RenderNode behind-view display-list capture,
 * API 33+ AGSL thick-lens refraction + chromatic dispersion + smooth-min metaball + active droplet).
 *
 * Eliminates vertical barcode clamping stripes and frozen stale frames completely:
 * - Records real views lying behind the dock natively into an offscreen hardware RenderNode
 *   (Profile 3-column thumbnails, Inbox chat rows, captions, TextureView frames, window background).
 * - Replaces ONLY intersecting SurfaceViews (on video tabs) with async PixelCopy drawn strictly
 *   inside the SurfaceView's actual bounds (never stretched/clamped outside the video rect).
 * - Immediately detaches watchers and halts all capture when Liquid Glass is disabled on the
 *   current tab so the device stays completely cool.
 */
public final class HerGlassEngine {
    public interface ContentDrawer {
        void draw(Canvas canvas);
    }

    public static volatile float sViewTouchX = 0f;
    public static volatile float sViewTouchY = 0f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile Handler sCopyHandler;
    private static final AtomicBoolean sAmbientCopyBusy = new AtomicBoolean(false);

    private static final int TAG_TOTAL_GLASS = 0x48545447;
    private static final int TAG_TOTAL_GLASS_ORIG_BG = 0x48545448;
    private static final ConcurrentHashMap<Class<?>, Boolean> CLASS_SHEET_CACHE = new ConcurrentHashMap<>();

    private static final Paint FILL_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final Paint RIM_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final RectF RIM_RECT = new RectF();

    private static volatile WeakReference<Object> sActiveCtrl = new WeakReference<>(null);
    private static volatile WeakReference<TextureView> sActiveTextureView = new WeakReference<>(null);
    private static volatile WeakReference<SurfaceView> sActiveSurfaceView = new WeakReference<>(null);
    private static volatile String sActiveAid = "";
    private static volatile boolean sPlayerActive = false;
    private static volatile boolean sInLiveRoom = false;
    private static volatile long sTransitionPauseUntilMs = 0L;

    // Lightweight video sample for Ambient Glow & adaptive video luminance
    private static volatile Bitmap sAmbientSample;
    private static volatile long sLastAmbientSampleMs = 0L;
    private static volatile float sSmoothedLum = 0.18f;
    private static volatile boolean sDockGlassActiveNow = false;

    private static volatile LinearGradient sCachedRimShader;
    private static volatile float sLastRimW = -1f, sLastRimH = -1f;
    private static volatile boolean sLastRimGlass = false;
    private static volatile long sLastTotalGlassMs = 0L;

    private static volatile float sScrollImpulse = 0f;
    private static volatile float sScrollDirection = 0f;
    private static volatile long sLastScrollPulseMs = 0L;

    // Isolated API 31+ renderer holder per dock View (keeps API 29-33 classes out of Android < 12 verification)
    private static final WeakHashMap<View, Object> DOCK_RENDERERS = new WeakHashMap<>();

    private static volatile WeakReference<Activity> sPendingGlassAct = new WeakReference<>(null);
    private static final Runnable TOTAL_GLASS_TASK = () -> {
        Activity act = sPendingGlassAct.get();
        if (act != null && !act.isFinishing() && !act.isDestroyed()) {
            applyTotalGlassImmediate(act);
        }
    };

    /**
     * Unified Thick Optical Liquid Glass + Smooth-Min Metaball AGSL Shader (API 33+).
     * - Single unified SDF merging main dock capsule & optional detached orb / lifted droplet.
     * - Edge refraction scaled by uMaxShiftPx (Refraction slider 0..100%).
     * - Edge chromatic rainbow dispersion scaled by uRainbow (Rainbow slider 0..100%; 0 = completely off).
     * - Adaptive frosted veil + diagonal Fresnel specular rim highlights.
     */
    private static final String LIQUID_METABALL_BRIDGE_AGSL =
            "uniform shader uBackdrop;\n"
            + "uniform float2 uGlassSize;\n"
            + "uniform float4 uBar;\n"        // cx, cy, halfW, halfH in glassNode px
            + "uniform float  uBarRad;\n"
            + "uniform float4 uOrb;\n"        // cx, cy, halfW, halfH in glassNode px
            + "uniform float  uOrbRad;\n"
            + "uniform float  uHasOrb;\n"     // >0.5 active
            + "uniform float  uMorphK;\n"     // smooth-min merge radius in px
            + "uniform float  uBezelPx;\n"    // bezel width in px
            + "uniform float  uMaxShiftPx;\n" // refraction displacement in px (0..38dp)
            + "uniform float  uRainbow;\n"    // 0.0..1.0 (0 = completely off)
            + "uniform float  uRimPx;\n"      // specular rim width in px
            + "uniform float  uDensity;\n"
            + "uniform float  uLightBg;\n"    // 1.0 light surface, 0.0 dark surface
            + "uniform float4 uTint;\n"       // adaptive veil rgb, alpha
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
            + "\n"
            + "    float eps = max(1.1, 0.72 * uDensity);\n"
            + "    float gx = glassSdf(fragCoord + float2(eps, 0.0)) - glassSdf(fragCoord - float2(eps, 0.0));\n"
            + "    float gy = glassSdf(fragCoord + float2(0.0, eps)) - glassSdf(fragCoord - float2(0.0, eps));\n"
            + "    float gLen = max(length(float2(gx, gy)), 0.0001);\n"
            + "    float2 n = float2(gx, gy) / gLen;\n"
            + "\n"
            + "    float x = 1.0 - clamp(depth / max(uBezelPx, 1.0), 0.0, 1.0);\n"
            + "    float bend = 1.0 - sqrt(max(0.0, 1.0 - x * x));\n"
            + "    float shift = uMaxShiftPx * bend;\n"
            + "    float2 lo = float2(0.5);\n"
            + "    float2 hi = max(uGlassSize - float2(0.5), float2(1.0));\n"
            + "\n"
            + "    float3 rgb;\n"
            + "    if (uRainbow > 0.005 && shift > 0.15) {\n"
            + "        float disp = 0.22 * uRainbow;\n"
            + "        float2 cR = clamp(fragCoord - n * (shift * (1.0 - disp)), lo, hi);\n"
            + "        float2 cG = clamp(fragCoord - n * shift, lo, hi);\n"
            + "        float2 cB = clamp(fragCoord - n * (shift * (1.0 + disp)), lo, hi);\n"
            + "        rgb = float3(\n"
            + "            uBackdrop.eval(cR).r,\n"
            + "            uBackdrop.eval(cG).g,\n"
            + "            uBackdrop.eval(cB).b\n"
            + "        );\n"
            + "    } else {\n"
            + "        float2 cG = clamp(fragCoord - n * shift, lo, hi);\n"
            + "        rgb = uBackdrop.eval(cG).rgb;\n"
            + "    }\n"
            + "\n"
            + "    // Adaptive translucent veil for clean icon legibility\n"
            + "    rgb = mix(rgb, uTint.rgb, clamp(uTint.a, 0.0, 0.42));\n"
            + "\n"
            + "    // Subtle convex bezel light catch\n"
            + "    float edgeGlow = bend * bend;\n"
            + "    rgb = mix(rgb, float3(1.0), edgeGlow * (uLightBg > 0.5 ? 0.14 : 0.09));\n"
            + "\n"
            + "    float rimBand = (1.0 - smoothstep(0.0, max(uRimPx, 1.1), depth)) * inside;\n"
            + "    float innerRim = (1.0 - smoothstep(0.0, max(uRimPx * 2.5, 2.2), depth)) * inside;\n"
            + "    float diag = (-n.x - n.y) * 0.70710678;\n"
            + "    float topLeft = pow(clamp(diag, 0.0, 1.0), 2.0);\n"
            + "    float botRight = pow(clamp(-diag, 0.0, 1.0), 2.2);\n"
            + "\n"
            + "    // Edge-only prismatic rainbow shimmer strictly scaled by uRainbow (0 at 0%)\n"
            + "    if (uRainbow > 0.005) {\n"
            + "        float phase = atan(n.y, n.x) * 2.0 + 0.75;\n"
            + "        float3 prism = 0.5 + 0.5 * cos(phase + float3(0.0, 2.094, 4.188));\n"
            + "        float prismMask = innerRim * (0.30 + 0.70 * max(topLeft, botRight)) * uRainbow * 0.28;\n"
            + "        rgb = mix(rgb, prism, clamp(prismMask, 0.0, 0.34));\n"
            + "    }\n"
            + "\n"
            + "    // Subtle hairline contour on bright white surfaces so glass separates cleanly\n"
            + "    if (uLightBg > 0.5) {\n"
            + "        float hair = (1.0 - smoothstep(0.0, max(1.0, 0.85 * uDensity), depth)) * inside;\n"
            + "        rgb = mix(rgb, float3(0.10, 0.13, 0.19), hair * 0.22);\n"
            + "    }\n"
            + "\n"
            + "    // Diagonal Fresnel specular bevel highlights (top-left & bottom-right)\n"
            + "    float spec = clamp((topLeft * 0.92 + botRight * 0.74 + 0.12) * rimBand, 0.0, 0.95);\n"
            + "    rgb = mix(rgb, float3(1.0), spec * (uLightBg > 0.5 ? 0.74 : 0.84));\n"
            + "\n"
            + "    rgb = clamp(rgb, float3(0.0), float3(1.0));\n"
            + "    return half4(half3(rgb * inside), half(inside));\n"
            + "}\n";

    /**
     * Optical Active-Tab Magnifying Liquid Glass Droplet Shader (API 33+).
     * Warps and magnifies the dock icons, labels & badge passing underneath the sliding droplet,
     * with chromatic dispersion controlled by uRainbow (0 = completely off).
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
            + "    float eps = max(1.0, 0.70 * uDensity);\n"
            + "    float gx = sdRoundBox(p + float2(eps, 0.0), halfSz, uRadius) - sdRoundBox(p - float2(eps, 0.0), halfSz, uRadius);\n"
            + "    float gy = sdRoundBox(p + float2(0.0, eps), halfSz, uRadius) - sdRoundBox(p - float2(0.0, eps), halfSz, uRadius);\n"
            + "    float2 n = float2(gx, gy) / max(length(float2(gx, gy)), 0.0001);\n"
            + "\n"
            + "    float x = 1.0 - clamp(depth / max(uBezelPx, 1.0), 0.0, 1.0);\n"
            + "    float bend = 1.0 - sqrt(max(0.0, 1.0 - x * x));\n"
            + "    float shift = uMaxShiftPx * bend;\n"
            + "    float2 lo = float2(0.5);\n"
            + "    float2 hi = max(uSize - float2(0.5), float2(1.0));\n"
            + "\n"
            + "    float4 sampleG = float4(uContent.eval(clamp(fragCoord - n * shift, lo, hi)));\n"
            + "    float3 rgb;\n"
            + "    if (uRainbow > 0.005 && shift > 0.15) {\n"
            + "        float disp = 0.24 * uRainbow;\n"
            + "        float r = uContent.eval(clamp(fragCoord - n * (shift * (1.0 - disp)), lo, hi)).r;\n"
            + "        float b = uContent.eval(clamp(fragCoord - n * (shift * (1.0 + disp)), lo, hi)).b;\n"
            + "        rgb = float3(r, sampleG.g, b);\n"
            + "    } else {\n"
            + "        rgb = sampleG.rgb;\n"
            + "    }\n"
            + "\n"
            + "    float rimBand = (1.0 - smoothstep(0.0, max(uRimPx, 1.1), depth)) * inside;\n"
            + "    float diag = (-n.x - n.y) * 0.70710678;\n"
            + "    float topLeft = pow(clamp(diag, 0.0, 1.0), 1.9);\n"
            + "    float botRight = pow(clamp(-diag, 0.0, 1.0), 2.1);\n"
            + "\n"
            + "    float veilA = uLightBg > 0.5 ? (0.08 + 0.05 * uLift) : (0.10 + 0.07 * uLift);\n"
            + "    rgb = mix(rgb, float3(1.0), veilA + bend * 0.10);\n"
            + "    if (uRainbow > 0.005) {\n"
            + "        float phase = atan(n.y, n.x) * 2.0 + 0.9;\n"
            + "        float3 prism = 0.5 + 0.5 * cos(phase + float3(0.0, 2.094, 4.188));\n"
            + "        rgb = mix(rgb, prism, clamp(rimBand * uRainbow * 0.24, 0.0, 0.28));\n"
            + "    }\n"
            + "    if (uLightBg > 0.5) {\n"
            + "        float hair = (1.0 - smoothstep(0.0, max(1.0, 0.8 * uDensity), depth)) * inside;\n"
            + "        rgb = mix(rgb, float3(0.08, 0.10, 0.16), hair * 0.18);\n"
            + "    }\n"
            + "    float spec = clamp((topLeft * 0.94 + botRight * 0.76 + 0.16) * rimBand, 0.0, 0.96);\n"
            + "    rgb = mix(rgb, float3(1.0), spec * 0.88);\n"
            + "    rgb = clamp(rgb, float3(0.0), float3(1.0));\n"
            + "    return half4(half3(rgb * inside), half(inside));\n"
            + "}\n";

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

    // ---- Isolated API 33+ RuntimeShader holder ----

    private static final class AgslShaders {
        final RuntimeShader dockShader = new RuntimeShader(LIQUID_METABALL_BRIDGE_AGSL);
        final RuntimeShader bubbleShader = new RuntimeShader(LIQUID_DROPLET_BUBBLE_AGSL);

        RenderEffect buildDockEffect(
                float gw, float gh, float pad, float density,
                RectF barRect, float barRadius,
                RectF orbRect, float orbRadius, boolean hasOrb, float morphK,
                boolean lightBg, float rainbow, float refraction, float glassAlphaFrac) {
            float barH = Math.max(12f, barRect.height());
            float bezelPx = Math.max(10f * density, barH * 0.46f);
            float maxShiftPx = Math.min(barH * 0.82f, 38f * density * refraction);
            float rimPx = Math.max(1.2f, 1.25f * density);

            dockShader.setFloatUniform("uGlassSize", gw, gh);
            dockShader.setFloatUniform("uBar",
                    barRect.centerX() + pad, barRect.centerY() + pad,
                    barRect.width() * 0.5f, barRect.height() * 0.5f);
            dockShader.setFloatUniform("uBarRad", barRadius);
            if (hasOrb && orbRect != null && !orbRect.isEmpty()) {
                dockShader.setFloatUniform("uOrb",
                        orbRect.centerX() + pad, orbRect.centerY() + pad,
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
            dockShader.setFloatUniform("uMaxShiftPx", maxShiftPx);
            dockShader.setFloatUniform("uRainbow", rainbow);
            dockShader.setFloatUniform("uRimPx", rimPx);
            dockShader.setFloatUniform("uDensity", Math.max(1f, density));
            dockShader.setFloatUniform("uLightBg", lightBg ? 1f : 0f);

            // Subtle adaptive glass veil: lets real content shine clearly while keeping icons sharp
            float veil = 0.06f + 0.24f * Math.max(0f, Math.min(1f, (glassAlphaFrac - 0.20f) / 0.75f));
            if (lightBg) {
                dockShader.setFloatUniform("uTint", 0.98f, 0.99f, 1.0f, Math.min(0.32f, veil + 0.04f));
            } else {
                dockShader.setFloatUniform("uTint", 0.07f, 0.09f, 0.13f, Math.min(0.34f, veil + 0.03f));
            }
            return RenderEffect.createRuntimeShaderEffect(dockShader, "uBackdrop");
        }

        RenderEffect buildBubbleEffect(
                float bw, float bh, float radius, float density,
                boolean lightBg, float lift, float rainbow, float refraction) {
            float bezelPx = Math.max(7f * density, Math.min(bw, bh) * 0.38f);
            float maxShiftPx = Math.min(bh * 0.45f, 16f * density * Math.max(0.25f, refraction));
            float rimPx = Math.max(1.2f, 1.2f * density);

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

    // ---- Isolated API 31+ Live RenderNode Backdrop + VideoCopy + Optical Droplet ----

    private static final class LiveBackdropApi31 {
        private static final WeakHashMap<View, WindowWatcher> WATCHERS = new WeakHashMap<>();
        private static final ArrayList<View> CHAIN_SCRATCH = new ArrayList<>(24);
        private static final RectF BOUNDS_SCRATCH = new RectF();
        private static int[] ORDER_SCRATCH = new int[32];
        private static int sRecordingDepth = 0;

        // Per-dock GPU RenderNodes
        private final RenderNode underNode = new RenderNode("hertok-under");
        private final RenderNode glassNode = new RenderNode("hertok-glass");
        private final RenderNode contentNode = new RenderNode("hertok-dock-content");
        private final RenderNode bubbleNode = new RenderNode("hertok-dock-bubble");
        private final Outline clipOutline = new Outline();
        private final int[] locWin = new int[2];
        private final ArrayList<SurfaceVideoCopy> videosHeld = new ArrayList<>(2);
        private final Paint previewPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private Object agslObj;
        private boolean agslFailed = false;
        private WeakReference<View> watchedRoot = new WeakReference<>(null);

        private int recordedW = -1, recordedH = -1, recordedGen = -1;
        private float recordedX = Float.NaN, recordedY = Float.NaN;
        private long recordedAt = 0L;
        private long spacingMs = 32L;
        private boolean settlePosted = false;
        private boolean lastAllowVideo = true;
        private boolean lastPreviewMode = false;
        private boolean lastLightBg = false;
        private float appliedBlurPx = -1f;
        private int clipW = -1, clipH = -1;
        private float clipR = -1f;

        // Scratch recording bounds in window coordinates
        private static float sAreaL, sAreaT, sAreaR, sAreaB;
        private static View sSkipDock, sSkipBar;
        private static boolean sAllowVideoNow;
        private static ArrayList<SurfaceVideoCopy> sCurrentVideos;

        void attachWatcher(View root, View dockView) {
            if (root == null || dockView == null) return;
            View prevRoot = watchedRoot.get();
            if (prevRoot != null && prevRoot != root) {
                detachWatcher(dockView);
            }
            WindowWatcher w = WATCHERS.get(root);
            if (w == null) {
                w = new WindowWatcher(root);
                WATCHERS.put(root, w);
            }
            w.register(dockView);
            watchedRoot = new WeakReference<>(root);
        }

        void detachWatcher(View dockView) {
            View root = watchedRoot.get();
            if (root != null) {
                WindowWatcher w = WATCHERS.get(root);
                if (w != null) {
                    w.unregister(dockView);
                    if (w.isEmpty()) {
                        WATCHERS.remove(root);
                    }
                }
            }
            watchedRoot.clear();
            for (SurfaceVideoCopy vc : videosHeld) {
                vc.stop();
            }
            videosHeld.clear();
            SurfaceVideoCopy.stopAllIfIdle();
            recordedGen = -1;
            recordedAt = 0L;
        }

        void invalidateBackdrop(View dockView) {
            recordedGen = -1;
            recordedAt = 0L;
            for (SurfaceVideoCopy vc : videosHeld) {
                vc.stop();
            }
            videosHeld.clear();
            SurfaceVideoCopy.clearLastGood();
            if (dockView != null && dockView.isAttachedToWindow()) {
                dockView.postInvalidateOnAnimation();
                dockView.postDelayed(dockView::invalidate, 60L);
                dockView.postDelayed(dockView::invalidate, 180L);
            }
        }

        boolean drawDockGlass(
                Canvas canvas, View dockView, View skipBar,
                float viewW, float viewH, float density,
                RectF barRect, float barRadius,
                RectF orbRect, float orbRadius, boolean hasOrb, float morphK,
                boolean lightBg, boolean previewMode, boolean allowVideoCapture) {
            if (!canvas.isHardwareAccelerated() || viewW < 4f || viewH < 4f) return false;

            float blurDp = HerTokConfig.getGlassBlurDp();
            float blurPx = blurDp * density;
            float rainbow = HerTokConfig.getGlassRainbowPct() / 100f;
            float refraction = HerTokConfig.getGlassRefractionPct() / 100f;
            float glassAlphaFrac = Math.max(0.20f, Math.min(0.95f, HerTokConfig.getGlassAlpha() / 100f));

            int pad = Math.round(14f * density);
            int margin = Math.max(Math.round(44f * density), Math.round(blurPx * 2f + 18f * density));
            int sw = Math.round(viewW) + 2 * margin;
            int sh = Math.round(viewH) + 2 * margin;
            int gw = Math.round(viewW) + 2 * pad;
            int gh = Math.round(viewH) + 2 * pad;

            if (previewMode) {
                recordPreviewBackdrop(sw, sh, margin, viewW, viewH, density, lightBg);
            } else {
                View root = dockView.getRootView();
                if (root == null || root == dockView) return false;
                attachWatcher(root, dockView);

                dockView.getLocationInWindow(locWin);
                float gx = locWin[0];
                float gy = locWin[1];
                long now = SystemClock.uptimeMillis();
                WindowWatcher watcher = WATCHERS.get(root);
                int gen = watcher != null ? watcher.generation : 0;

                boolean geometryChanged = !underNode.hasDisplayList()
                        || sw != recordedW || sh != recordedH
                        || Math.abs(gx - recordedX) > 0.5f || Math.abs(gy - recordedY) > 0.5f
                        || allowVideoCapture != lastAllowVideo
                        || previewMode != lastPreviewMode
                        || lightBg != lastLightBg;
                boolean due = gen != recordedGen || (now - recordedAt > 650L);
                boolean stale = geometryChanged || (due && (now - recordedAt >= spacingMs));

                if (!stale && due && !settlePosted) {
                    settlePosted = true;
                    final View fDock = dockView;
                    dockView.postOnAnimationDelayed(() -> {
                        settlePosted = false;
                        if (fDock.isAttachedToWindow() && fDock.isShown()) {
                            fDock.invalidate();
                        }
                    }, Math.max(32L, spacingMs));
                }

                if (sRecordingDepth == 0 && stale) {
                    recordBehindWindow(root, dockView, skipBar, sw, sh, margin, gx, gy, gen, now, lightBg, allowVideoCapture);
                }
                if (allowVideoCapture) {
                    for (SurfaceVideoCopy vc : videosHeld) {
                        vc.want(dockView);
                    }
                } else if (!videosHeld.isEmpty()) {
                    for (SurfaceVideoCopy vc : videosHeld) vc.stop();
                    videosHeld.clear();
                }
            }

            // Apply blur RenderEffect directly on underNode (0 dp = null, crisp zero-blur glass!)
            float effBlurPx = (Build.VERSION.SDK_INT >= 33)
                    ? (blurPx > 0.35f ? blurPx : 0f)
                    : Math.max(blurPx, 6f * density);
            if (Math.abs(effBlurPx - appliedBlurPx) > 0.25f) {
                appliedBlurPx = effBlurPx;
                if (effBlurPx > 0.35f) {
                    underNode.setRenderEffect(RenderEffect.createBlurEffect(effBlurPx, effBlurPx, Shader.TileMode.CLAMP));
                } else {
                    underNode.setRenderEffect(null);
                }
            }

            if (Build.VERSION.SDK_INT >= 33 && !agslFailed) {
                try {
                    AgslShaders shaders = (agslObj instanceof AgslShaders) ? (AgslShaders) agslObj : null;
                    if (shaders == null) {
                        shaders = new AgslShaders();
                        agslObj = shaders;
                    }
                    glassNode.setPosition(0, 0, gw, gh);
                    glassNode.setClipToOutline(false);
                    glassNode.setClipToBounds(true);
                    glassNode.setRenderEffect(shaders.buildDockEffect(
                            gw, gh, pad, density,
                            barRect, barRadius,
                            orbRect, orbRadius, hasOrb, morphK,
                            lightBg, rainbow, refraction, glassAlphaFrac));

                    RecordingCanvas gc = glassNode.beginRecording(gw, gh);
                    gc.translate(pad - margin, pad - margin);
                    gc.drawRenderNode(underNode);
                    glassNode.endRecording();

                    int save = canvas.save();
                    canvas.translate(-pad, -pad);
                    canvas.drawRenderNode(glassNode);
                    canvas.restoreToCount(save);
                    return true;
                } catch (Throwable ignored) {
                    agslFailed = true;
                }
            }

            // API 31-32 (Android 12) live blurred RenderNode fallback without RuntimeShader
            int bw = Math.max(2, Math.round(barRect.width()));
            int bh = Math.max(2, Math.round(barRect.height()));
            glassNode.setPosition(0, 0, bw, bh);
            glassNode.setRenderEffect(null);
            float r = Math.min(barRadius, Math.min(bw, bh) * 0.5f);
            if (bw != clipW || bh != clipH || Math.abs(r - clipR) > 0.3f) {
                clipW = bw;
                clipH = bh;
                clipR = r;
                clipOutline.setRoundRect(0, 0, bw, bh, r);
                glassNode.setOutline(clipOutline);
                glassNode.setClipToOutline(true);
            }
            RecordingCanvas gc = glassNode.beginRecording(bw, bh);
            gc.translate(-margin - barRect.left, -margin - barRect.top);
            gc.drawRenderNode(underNode);
            gc.translate(margin + barRect.left, margin + barRect.top);
            gc.drawColor(lightBg ? 0x42FFFFFF : 0x3C121620);
            glassNode.endRecording();

            int save = canvas.save();
            canvas.translate(barRect.left, barRect.top);
            canvas.drawRenderNode(glassNode);
            canvas.restoreToCount(save);
            return true;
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

            // 1. Draw full dock (glass + icons + labels)
            canvas.drawRenderNode(contentNode);

            // 2. Draw crystal-clear magnifying & refracting glass droplet over the active/sliding slot
            int bw = Math.max(4, Math.round(dropletRect.width()));
            int bh = Math.max(4, Math.round(dropletRect.height()));
            float bRad = bh * 0.5f;
            bubbleNode.setPosition(0, 0, bw, bh);

            if (Build.VERSION.SDK_INT >= 33 && !agslFailed) {
                try {
                    AgslShaders shaders = (agslObj instanceof AgslShaders) ? (AgslShaders) agslObj : null;
                    if (shaders == null) {
                        shaders = new AgslShaders();
                        agslObj = shaders;
                    }
                    bubbleNode.setClipToOutline(false);
                    bubbleNode.setClipToBounds(true);
                    float rainbow = HerTokConfig.getGlassRainbowPct() / 100f;
                    float refraction = HerTokConfig.getGlassRefractionPct() / 100f;
                    bubbleNode.setRenderEffect(shaders.buildBubbleEffect(
                            bw, bh, bRad, density, lightBg, lift, rainbow, refraction));
                } catch (Throwable ignored) {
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

        /** Renders a rich mini-feed / profile-grid backdrop inside Studio preview so sliders are live! */
        private void recordPreviewBackdrop(
                int sw, int sh, int margin, float viewW, float viewH, float density, boolean lightBg) {
            underNode.setPosition(0, 0, sw, sh);
            RecordingCanvas rc = underNode.beginRecording(sw, sh);
            rc.drawColor(lightBg ? 0xFFF2F5FA : 0xFF0E121B);
            rc.translate(margin, margin);
            drawPreviewBackdropContent(rc, viewW, viewH, density, lightBg, previewPaint);
            underNode.endRecording();
            lastPreviewMode = true;
            lastLightBg = lightBg;
        }

        private void recordBehindWindow(
                View root, View dockView, View skipBar,
                int sw, int sh, int margin, float gx, float gy,
                int gen, long now, boolean lightBg, boolean allowVideoCapture) {
            long t0 = System.nanoTime();
            recordedW = sw;
            recordedH = sh;
            recordedX = gx;
            recordedY = gy;
            recordedGen = gen;
            recordedAt = now;
            lastAllowVideo = allowVideoCapture;
            lastPreviewMode = false;
            lastLightBg = lightBg;

            underNode.setPosition(0, 0, sw, sh);
            RecordingCanvas rc = underNode.beginRecording(sw, sh);
            sRecordingDepth++;
            try {
                // Solid base prevents transparent edge bleed on letterboxed videos or white pages
                rc.drawColor(lightBg ? 0xFFFFFFFF : 0xFF000000);
                rc.translate(margin - gx, margin - gy);
                sAreaL = gx - margin;
                sAreaT = gy - margin;
                sAreaR = gx - margin + sw;
                sAreaB = gy - margin + sh;
                sSkipDock = dockView;
                sSkipBar = skipBar;
                sAllowVideoNow = allowVideoCapture;
                videosHeld.clear();
                sCurrentVideos = videosHeld;

                walkBehind(root, dockView, rc);
            } catch (Throwable ignored) {
            } finally {
                sCurrentVideos = null;
                sSkipDock = null;
                sSkipBar = null;
                sRecordingDepth--;
                underNode.endRecording();
                float tookMs = (System.nanoTime() - t0) / 1e6f;
                spacingMs = tookMs > 5.5f
                        ? Math.min(130L, spacingMs + 22L)
                        : Math.max(28L, spacingMs - 6L);
            }
        }

        private static void walkBehind(View root, View target, Canvas canvas) {
            ArrayList<View> chain = CHAIN_SCRATCH;
            chain.clear();
            for (View v = target; v != null; v = (v.getParent() instanceof View) ? (View) v.getParent() : null) {
                chain.add(v);
                if (v == root) break;
            }
            if (chain.isEmpty() || chain.get(chain.size() - 1) != root) {
                chain.clear();
                return;
            }
            Collections.reverse(chain);
            int saved = canvas.save();
            float ox = 0f, oy = 0f;
            for (int level = 0; level < chain.size() - 1; level++) {
                View node = chain.get(level);
                if (!(node instanceof ViewGroup)) break;
                ViewGroup group = (ViewGroup) node;
                View next = chain.get(level + 1);

                Drawable bg = group.getBackground();
                if (bg != null) {
                    bg.draw(canvas);
                }

                int nextIdx = group.indexOfChild(next);
                float nextZ = next.getZ();
                int count = group.getChildCount();
                for (int i = 0; i < count; i++) {
                    if (i == nextIdx) continue;
                    View sibling = group.getChildAt(i);
                    float sz = sibling.getZ();
                    if (sz < nextZ || (sz == nextZ && i < nextIdx)) {
                        drawChild(canvas, group, sibling, ox, oy);
                    }
                }
                float dx = next.getLeft() - group.getScrollX();
                float dy = next.getTop() - group.getScrollY();
                canvas.translate(dx, dy);
                ox += dx + next.getTranslationX();
                oy += dy + next.getTranslationY();
                Matrix mat = next.getMatrix();
                if (!mat.isIdentity()) canvas.concat(mat);
            }
            chain.clear();
            canvas.restoreToCount(saved);
        }

        private static boolean reaches(View view, float x, float y) {
            return x < sAreaR && (x + view.getWidth()) > sAreaL
                    && y < sAreaB && (y + view.getHeight()) > sAreaT;
        }

        private static void drawChild(Canvas canvas, ViewGroup group, View child, float ox, float oy) {
            if (child == null || child == sSkipDock || child == sSkipBar) return;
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
                if (bx + BOUNDS_SCRATCH.left >= sAreaR || bx + BOUNDS_SCRATCH.right <= sAreaL
                        || by + BOUNDS_SCRATCH.top >= sAreaB || by + BOUNDS_SCRATCH.bottom <= sAreaT) {
                    return;
                }
            }

            int saved = canvas.save();
            canvas.translate(child.getLeft() - group.getScrollX(), child.getTop() - group.getScrollY());
            if (!mat.isIdentity()) canvas.concat(mat);

            if (child instanceof SurfaceView) {
                // NEVER call SurfaceView.draw(rc): punch-hole / SurfaceFlinger layer jump!
                // Draw async PixelCopy strictly inside the SurfaceView's real rect on video tabs only.
                if (sAllowVideoNow) {
                    SurfaceVideoCopy copy = SurfaceVideoCopy.of((SurfaceView) child);
                    copy.draw(canvas);
                    if (sCurrentVideos != null && !sCurrentVideos.contains(copy)) {
                        sCurrentVideos.add(copy);
                    }
                }
                canvas.restoreToCount(saved);
                return;
            }

            if (child.getAlpha() < 0.99f) {
                canvas.saveLayerAlpha(0f, 0f, child.getWidth(), child.getHeight(), Math.round(child.getAlpha() * 255f));
            }
            if (child instanceof ViewGroup && containsSurfaceView((ViewGroup) child, 0, new int[]{240})) {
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

        /**
         * Detects ANY SurfaceView anywhere inside `group` (even if above the dock) so we NEVER
         * call `group.draw(rc)` on an ancestor of a SurfaceView (which would relocate its Surface layer).
         */
        private static boolean containsSurfaceView(ViewGroup group, int depth, int[] budget) {
            if (depth > 22 || budget[0]-- <= 0) return false;
            SurfaceView known = sActiveSurfaceView.get();
            if (known != null && known.isAttachedToWindow() && isDescendantOf(known, group)) {
                return true;
            }
            for (int i = 0; i < group.getChildCount(); i++) {
                View ch = group.getChildAt(i);
                if (ch == null || ch.getVisibility() != View.VISIBLE) continue;
                if (ch instanceof SurfaceView) return true;
                if (ch instanceof ViewGroup && containsSurfaceView((ViewGroup) ch, depth + 1, budget)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isDescendantOf(View child, ViewGroup ancestor) {
            ViewParent p = child.getParent();
            int guard = 0;
            while (p instanceof View && guard++ < 28) {
                if (p == ancestor) return true;
                p = p.getParent();
            }
            return false;
        }

        /** Event-driven scroll/layout watcher: 0 Hz when idle, detached completely when glass is OFF. */
        private static final class WindowWatcher
                implements ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnScrollChangedListener {
            private final WeakReference<View> rootRef;
            private final WeakHashMap<View, Boolean> docks = new WeakHashMap<>();
            int generation = 0;
            private long lastRedrawMs = 0L;
            private boolean attached = false;

            WindowWatcher(View root) {
                this.rootRef = new WeakReference<>(root);
            }

            void register(View dockView) {
                docks.put(dockView, Boolean.TRUE);
                if (!attached) {
                    View root = rootRef.get();
                    if (root != null) {
                        try {
                            ViewTreeObserver vto = root.getViewTreeObserver();
                            if (vto.isAlive()) {
                                vto.addOnGlobalLayoutListener(this);
                                vto.addOnScrollChangedListener(this);
                                attached = true;
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }

            void unregister(View dockView) {
                docks.remove(dockView);
                if (docks.isEmpty() && attached) {
                    attached = false;
                    View root = rootRef.get();
                    if (root != null) {
                        try {
                            ViewTreeObserver vto = root.getViewTreeObserver();
                            if (vto.isAlive()) {
                                vto.removeOnGlobalLayoutListener(this);
                                vto.removeOnScrollChangedListener(this);
                            }
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }

            boolean isEmpty() {
                return docks.isEmpty();
            }

            @Override
            public void onGlobalLayout() {
                onWindowChanged();
            }

            @Override
            public void onScrollChanged() {
                onWindowChanged();
            }

            private void onWindowChanged() {
                if (docks.isEmpty()) return;
                generation++;
                long now = SystemClock.uptimeMillis();
                if (now - lastRedrawMs < 24L) return;
                lastRedrawMs = now;
                for (View v : new ArrayList<>(docks.keySet())) {
                    if (v != null && v.isShown()) {
                        v.postInvalidateOnAnimation();
                    }
                }
            }
        }

        /**
         * Async PixelCopy for an intersecting SurfaceView ONLY.
         * Draws strictly within `(0, 0, sv.width, sv.height)` into its own RenderNode so updating a video
         * frame requires zero view-tree re-walk and NEVER clamps or stretches stripes outside the video!
         */
        private static final class SurfaceVideoCopy {
            private static final WeakHashMap<SurfaceView, SurfaceVideoCopy> ALL = new WeakHashMap<>();
            private static final int COPY_WIDTH = 240;
            private static volatile SurfaceVideoCopy sLastGood;

            private final WeakReference<SurfaceView> svRef;
            private final RenderNode node = new RenderNode("hertok-video-copy");
            private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
            private final Rect dstRect = new Rect();
            private volatile WeakReference<View> notifyDock = new WeakReference<>(null);
            private Bitmap bitmap;
            private long lastWantedMs = 0L;
            private boolean busy = false;
            private boolean scheduled = false;
            private final Runnable takeTask = this::take;

            private SurfaceVideoCopy(SurfaceView sv) {
                this.svRef = new WeakReference<>(sv);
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
            }

            static void stopAllIfIdle() {
                for (SurfaceVideoCopy vc : new ArrayList<>(ALL.values())) {
                    if (vc != null) vc.stop();
                }
            }

            void want(View dockView) {
                this.notifyDock = new WeakReference<>(dockView);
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
                } else if (sLastGood != null && sLastGood != this && sLastGood.node.hasDisplayList()) {
                    int lw = Math.max(1, sLastGood.node.getWidth());
                    int lh = Math.max(1, sLastGood.node.getHeight());
                    int save = canvas.save();
                    canvas.scale(sw / (float) lw, sh / (float) lh);
                    canvas.drawRenderNode(sLastGood.node);
                    canvas.restoreToCount(save);
                }
            }

            private void take() {
                scheduled = false;
                if (!sDockGlassActiveNow || sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
                SurfaceView sv = svRef.get();
                if (sv == null || !sv.isAttachedToWindow() || !sv.isShown() || busy) return;
                if (SystemClock.uptimeMillis() - lastWantedMs > 1200L) return;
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
                if (bitmap == null || bitmap.isRecycled() || bitmap.getWidth() != COPY_WIDTH || bitmap.getHeight() != bh) {
                    bitmap = Bitmap.createBitmap(COPY_WIDTH, bh, Bitmap.Config.ARGB_8888);
                }
                final Bitmap target = bitmap;
                final int fw = vw;
                final int fh = vh;
                busy = true;
                try {
                    PixelCopy.request(sv, target, result -> {
                        if (result == PixelCopy.SUCCESS) {
                            updateBottomLuminance(target);
                            sAmbientSample = target;
                            MAIN.post(() -> {
                                busy = false;
                                SurfaceView curSv = svRef.get();
                                if (curSv != null && curSv.isAttachedToWindow() && !target.isRecycled()) {
                                    int cw = Math.max(1, curSv.getWidth());
                                    int ch = Math.max(1, curSv.getHeight());
                                    node.setPosition(0, 0, cw, ch);
                                    RecordingCanvas rc = node.beginRecording(cw, ch);
                                    dstRect.set(0, 0, cw, ch);
                                    rc.drawBitmap(target, null, dstRect, bmpPaint);
                                    node.endRecording();
                                    sLastGood = this;
                                    View dock = notifyDock.get();
                                    if (dock != null && dock.isShown()) {
                                        dock.postInvalidateOnAnimation();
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
                } catch (Throwable ignored) {
                    busy = false;
                    scheduleNext();
                }
            }

            private void scheduleNext() {
                if (scheduled || !sDockGlassActiveNow) return;
                if (SystemClock.uptimeMillis() - lastWantedMs > 1200L) return;
                scheduled = true;
                long delay = sPlayerActive ? 75L : 280L;
                MAIN.postDelayed(takeTask, delay);
            }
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
                ? new int[]{0xFF2D6CDF, 0xFFE6396A, 0xFF0FA968, 0xFFFF8C2B, 0xFF6B4EFF}
                : new int[]{0xFF1F4E9E, 0xFFA82254, 0xFF0B7550, 0xFFC25B18, 0xFF4B35B8};
        float tileW = Math.max(24f * density, viewW / 4.2f);
        float gap = 5f * density;
        float padOut = 32f * density;
        for (int i = -1; i < 6; i++) {
            float lx = i * (tileW + gap);
            p.setStyle(Paint.Style.FILL);
            p.setShader(null);
            p.setColor(cols[(i + cols.length) % cols.length]);
            canvas.drawRoundRect(lx, -padOut, lx + tileW, viewH + padOut, 10f * density, 10f * density, p);
            p.setColor(lightBg ? 0x66FFFFFF : 0x44FFFFFF);
            canvas.drawCircle(lx + tileW * 0.38f, viewH * 0.42f, 12f * density, p);
            p.setColor(lightBg ? 0xCC111622 : 0xCCFFFFFF);
            canvas.drawRoundRect(lx + 8f * density, viewH * 0.72f, lx + tileW - 8f * density, viewH * 0.84f,
                    3f * density, 3f * density, p);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, 1.8f * density));
        p.setColor(lightBg ? 0xDDFFFFFF : 0xAAFFFFFF);
        canvas.drawLine(-padOut, viewH * 0.24f, viewW + padOut, viewH * 0.24f, p);
        canvas.drawLine(-padOut, viewH * 0.76f, viewW + padOut, viewH * 0.76f, p);
        p.setStyle(Paint.Style.FILL);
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
        }
        if (Build.VERSION.SDK_INT < 31 || HerTokConfig.isWeakPhoneMode()) {
            return false;
        }
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            LiveBackdropApi31 renderer = (obj instanceof LiveBackdropApi31) ? (LiveBackdropApi31) obj : null;
            if (renderer == null) {
                renderer = new LiveBackdropApi31();
                DOCK_RENDERERS.put(dockView, renderer);
            }
            return renderer.drawDockGlass(
                    canvas, dockView, skipBar,
                    viewW, viewH, density,
                    barRect, barRadius,
                    orbRect, orbRadius, hasOrb, morphK,
                    lightBg, previewMode, allowVideoCapture);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean drawDockWithOpticalDroplet(
            Canvas canvas, View dockView,
            float viewW, float viewH, float density,
            RectF dropletRect, float magnify, float lift, boolean lightBg,
            ContentDrawer contentDrawer) {
        if (Build.VERSION.SDK_INT < 31 || HerTokConfig.isWeakPhoneMode()) return false;
        if (dockView == null || canvas == null || contentDrawer == null) return false;
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            LiveBackdropApi31 renderer = (obj instanceof LiveBackdropApi31) ? (LiveBackdropApi31) obj : null;
            if (renderer == null) {
                renderer = new LiveBackdropApi31();
                DOCK_RENDERERS.put(dockView, renderer);
            }
            return renderer.drawWithOpticalDroplet(
                    canvas, viewW, viewH, density, dropletRect, magnify, lift, lightBg, contentDrawer);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Called immediately when Liquid Glass is turned OFF for the active tab: zero capture, zero heat. */
    public static void pauseLiveBackdropFor(View dockView) {
        sDockGlassActiveNow = false;
        if (Build.VERSION.SDK_INT < 31 || dockView == null) return;
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            if (obj instanceof LiveBackdropApi31) {
                ((LiveBackdropApi31) obj).detachWatcher(dockView);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called on tab change: flushes stale frame and forces immediate live re-record for the new tab. */
    public static void onDockTabChanged(View dockView) {
        sSmoothedLum = 0.18f;
        if (Build.VERSION.SDK_INT < 31 || dockView == null) return;
        try {
            Object obj = DOCK_RENDERERS.get(dockView);
            if (obj instanceof LiveBackdropApi31) {
                ((LiveBackdropApi31) obj).invalidateBackdrop(dockView);
            }
        } catch (Throwable ignored) {
        }
    }

    /** Called when LiquidDockOverlay detaches from window to release all listeners and capture loops. */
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

    public static void onFeedScrollPulse(float deltaY, float density) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode() || !sDockGlassActiveNow) return;
        float d = Math.max(1f, density);
        float norm = Math.max(-1f, Math.min(1f, deltaY / (42f * d)));
        float mag = Math.abs(norm);
        if (mag < 0.04f) return;
        sScrollImpulse = Math.min(1f, Math.max(sScrollImpulse * 0.72f, mag));
        sScrollDirection = norm;
        sLastScrollPulseMs = SystemClock.uptimeMillis();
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
        return Build.VERSION.SDK_INT >= 31 && LiveBackdropApi31.sRecordingDepth > 0;
    }

    public static void onPlayerResumed(Object controller, String aid) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        MAIN.post(() -> bindPlayerSurface(controller, aid, true));
    }

    public static void onPlayerProgress(Object controller, String aid, long positionMs) {
        if (sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        sPlayerActive = true;
        // Only run lightweight ambient-glow sampling if Ambient Glow is enabled and dock PixelCopy isn't already running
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

    public static void onTextureUpdated(SurfaceTexture texture) {
        if (texture == null || sInLiveRoom || HerTokConfig.isWeakPhoneMode()) return;
        if (sDockGlassActiveNow) {
            HerNavStyler.onLiveBackdropUpdated();
        }
    }

    private static void bindPlayerSurface(Object controller, String aid, boolean reset) {
        if (controller == null) return;
        try {
            View videoView = findVideoViewFromController(controller);
            sActiveCtrl = new WeakReference<>(controller);
            sActiveAid = aid != null ? aid : "";
            sPlayerActive = true;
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
            if (reset && sDockGlassActiveNow) {
                HerNavStyler.onLiveBackdropUpdated();
            }
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
            sAmbientCopyBusy.set(false);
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
        } catch (Throwable ignored) {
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

    // ---- Android < 12 Simple Translucent Fallback & Compatibility Helpers ----

    public static void drawSimpleFallbackGlass(Canvas canvas, RectF bounds, float radius, boolean lightBg, float density) {
        if (canvas == null || bounds == null || bounds.width() < 2f || bounds.height() < 2f) return;
        float alphaFrac = Math.max(0.22f, Math.min(0.92f, HerTokConfig.getGlassAlpha() / 100f));
        int fillAlpha = Math.round((lightBg ? (0.64f + alphaFrac * 0.22f) : (0.34f + alphaFrac * 0.34f)) * 255f);
        FILL_PAINT.setStyle(Paint.Style.FILL);
        FILL_PAINT.setShader(null);
        FILL_PAINT.setColor((fillAlpha << 24) | (lightBg ? 0x00F6F8FC : 0x00141822));
        canvas.drawRoundRect(bounds, radius, radius, FILL_PAINT);

        float sw = Math.max(1f, 0.9f * density);
        RIM_PAINT.setStyle(Paint.Style.STROKE);
        RIM_PAINT.setStrokeWidth(sw);
        RIM_PAINT.setShader(null);
        RIM_PAINT.setColor(lightBg ? 0x44000000 : 0x52FFFFFF);
        RIM_RECT.set(bounds);
        RIM_RECT.inset(sw * 0.5f, sw * 0.5f);
        canvas.drawRoundRect(RIM_RECT, Math.max(1f, radius - sw * 0.5f), Math.max(1f, radius - sw * 0.5f), RIM_PAINT);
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
        if (sCachedRimShader == null || Math.abs(sLastRimW - bw) > 1f || Math.abs(sLastRimH - bh) > 1f || sLastRimGlass != glassEnabled) {
            sLastRimW = bw;
            sLastRimH = bh;
            sLastRimGlass = glassEnabled;
            int hiA = glassEnabled ? 170 : 60;
            int midA = glassEnabled ? 28 : 16;
            int loA = glassEnabled ? 96 : 28;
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

    public static void drawMagnifiedBackdrop(
            Canvas canvas, RectF dockBounds, RectF lensBounds, float lensCornerRadius, float expandFactor) {
        // Retained for binary compatibility
    }

    // ---- Comments & Popups Sheet Glass Styler (controlled by KEY_GLASS_SHEETS) ----

    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (isLiveActivityName(activity.getClass().getName())) return;
        sPendingGlassAct = new WeakReference<>(activity);
        MAIN.removeCallbacks(TOTAL_GLASS_TASK);
        MAIN.postDelayed(TOTAL_GLASS_TASK, 120L);
    }

    private static void applyTotalGlassImmediate(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastTotalGlassMs < 240L) return;
        sLastTotalGlassMs = now;
        try {
            View root = activity.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            boolean enable = HerTokConfig.isGlassSheetsEnabled()
                    && (HerTokConfig.isTotalGlass() || HerTokConfig.isLiquidGlassActive());
            HerTokTheme theme = HerTokTheme.resolve(activity);
            if (!enable) {
                restoreSheetsRecursive((ViewGroup) root, 0);
                return;
            }
            int alphaByte = Math.max(162, Math.min(234, Math.round(HerTokConfig.getGlassAlpha() * 2.55f) + 42));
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
                || cls.contains("sharepanel") || cls.contains("comment");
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
                        child.setTag(TAG_TOTAL_GLASS_ORIG_BG, bg);
                        GradientDrawable gd = new GradientDrawable();
                        gd.setColor(fillCol);
                        gd.setStroke(1, (strokeCol & 0x00FFFFFF) | 0x52000000);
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

    private static void restoreSheetsRecursive(ViewGroup group, int depth) {
        if (group == null || depth > 10) return;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == null) continue;
            if (child.getTag(TAG_TOTAL_GLASS) != null) {
                Object orig = child.getTag(TAG_TOTAL_GLASS_ORIG_BG);
                if (orig instanceof Drawable) {
                    child.setBackground((Drawable) orig);
                }
                child.setTag(TAG_TOTAL_GLASS, null);
                child.setTag(TAG_TOTAL_GLASS_ORIG_BG, null);
            }
            if (child instanceof ViewGroup) {
                restoreSheetsRecursive((ViewGroup) child, depth + 1);
            }
        }
    }

    public static void applyModalBlurEffect(View backdropView, boolean enable) {
        if (backdropView == null || Build.VERSION.SDK_INT < 31) return;
        try {
            boolean wantBlur = enable
                    && HerTokConfig.isGlassSheetsEnabled()
                    && HerTokConfig.isLiquidGlassActive()
                    && !HerTokConfig.isWeakPhoneMode();
            int blurDp = HerTokConfig.getGlassBlurDp();
            if (wantBlur && blurDp > 0) {
                float px = Math.max(4f, blurDp * backdropView.getResources().getDisplayMetrics().density);
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(px, px, Shader.TileMode.CLAMP));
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
