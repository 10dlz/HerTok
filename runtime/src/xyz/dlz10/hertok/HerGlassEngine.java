/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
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
import android.os.Looper;
import android.os.SystemClock;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.ImageView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Liquid Glass backdrop, AGSL refraction shaders, Total Glass sheet styling, and frame capture.
 */
public final class HerGlassEngine {
    public static volatile float sViewTouchX;
    public static volatile float sViewTouchY;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Method> METHODS = new HashMap<>();
    private static final Set<String> ABSENT = new HashSet<>();

    // Active video tracking state (from PlayerController & Texture callbacks)
    private static WeakReference<Object> sController = new WeakReference<>(null);
    private static WeakReference<Object> sPlayerManager = new WeakReference<>(null);
    private static WeakReference<View> sRenderView = new WeakReference<>(null);
    private static WeakReference<Surface> sRenderSurface = new WeakReference<>(null);
    private static String sActiveAid = "";
    private static long sLastEventAt;
    private static long sLastPosition = Long.MIN_VALUE;
    private static long sLastPlayCheckAt;
    private static boolean sPlaying;
    private static long sTextureStamp = Long.MIN_VALUE;
    private static boolean sTextureReady;

    // Capturing guard prevents recursive self-capture when recording views behind glass
    private static volatile int sRecordingDepth;
    private static volatile boolean sBarCapturing;

    private HerGlassEngine() {}

    public static boolean isLiveGlassAvailable() {
        return Build.VERSION.SDK_INT >= 31 && !HerTokConfig.isWeakPhoneMode();
    }

    private static final int TAG_TOTAL_GLASS = 0x7A106601;

    /** Applies frosted glass surfaces to sheets, comment drawers, share menus, and search pills. */
    public static void applyTotalGlass(Activity activity) {
        if (activity == null || activity.isFinishing() || !HerTokConfig.isTotalGlass()) return;
        try {
            View root = activity.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            HerTokTheme theme = HerTokTheme.resolve(activity);
            int alphaByte = Math.min(235, Math.max(85, Math.round(HerTokConfig.getGlassAlpha() * 2.55f)));
            float radiusPx = HerMaxShapes.rawDp(activity, HerTokConfig.getGlassRadiusDp());
            int glassBase = (theme.surfaceCard & 0x00FFFFFF) | (alphaByte << 24);
            styleGlassSubtree((ViewGroup) root, glassBase, theme.strokeSubtle, radiusPx, 0);
        } catch (Throwable ignored) {
        }
    }

    private static void styleGlassSubtree(ViewGroup vg, int fillArgb, int strokeArgb, float radPx, int depth) {
        if (vg == null || depth > 14 || vg.getVisibility() != View.VISIBLE) return;
        String cls = vg.getClass().getName().toLowerCase(Locale.ROOT);
        boolean isSheetOrPanel = cls.contains("bottomsheet")
                || cls.contains("commentpanel")
                || cls.contains("commentsheet")
                || cls.contains("commentlist")
                || cls.contains("sharepanel")
                || cls.contains("tuxsheet")
                || cls.contains("dialog");
        if (isSheetOrPanel && vg.getTag(TAG_TOTAL_GLASS) == null && vg.getWidth() > 200) {
            vg.setTag(TAG_TOTAL_GLASS, Boolean.TRUE);
            GradientDrawable gd = new GradientDrawable();
            gd.setColor(fillArgb);
            gd.setCornerRadii(new float[]{radPx, radPx, radPx, radPx, 0f, 0f, 0f, 0f});
            gd.setStroke(2, strokeArgb);
            vg.setBackground(gd);
            if (Build.VERSION.SDK_INT >= 31 && !HerTokConfig.isWeakPhoneMode()) {
                vg.setClipToOutline(true);
            }
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                styleGlassSubtree((ViewGroup) c, fillArgb, strokeArgb, radPx, depth + 1);
            }
        }
    }

    public static boolean isRecording() {
        return sRecordingDepth > 0 || sBarCapturing;
    }

    public static void setBarCapturing(boolean capturing) {
        sBarCapturing = capturing;
    }

    // ---- Player & SurfaceTexture Telemetry ----

    public static void onPlayerResumed(Object controller, String aid) {
        recordVideoEvent(controller, aid, Long.MIN_VALUE, true);
    }

    public static void onPlayerProgress(Object controller, String aid, long positionMs) {
        recordVideoEvent(controller, aid, positionMs, false);
    }

    public static void onPlayerPaused(Object controller, String aid) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> onPlayerPaused(controller, aid));
            return;
        }
        if (sController.get() == controller && sActiveAid.equals(aid)) {
            sPlaying = false;
            sLastPosition = Long.MIN_VALUE;
        }
    }

    public static void onTextureUpdated(SurfaceTexture texture) {
        if (texture == null || !HerTokFlags.isGlassVideoCaptureActive()) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> onTextureUpdated(texture));
            return;
        }
        View render = sRenderView.get();
        if (!(render instanceof TextureView) || ((TextureView) render).getSurfaceTexture() != texture) {
            return;
        }
        String selected = reflectAid(reflectGet(sController.get(), "LLJJJIL"));
        if (!sActiveAid.equals(selected)) return;
        long stamp;
        try {
            stamp = texture.getTimestamp();
        } catch (RuntimeException ignored) {
            return;
        }
        if (sTextureReady && stamp == sTextureStamp) return;
        sTextureReady = true;
        sTextureStamp = stamp;
        Api31Bridge.notifyTextureFrame(render);
    }

    private static void recordVideoEvent(Object controller, String aid, long positionMs, boolean force) {
        if (!HerTokFlags.isGlassVideoCaptureActive()) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN.post(() -> recordVideoEvent(controller, aid, positionMs, force));
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (!force && sController.get() == controller && sActiveAid.equals(aid) && sLastPosition == positionMs) {
            return;
        }
        if (!force && sController.get() == controller && sActiveAid.equals(aid) && now - sLastEventAt < 90L) {
            return;
        }
        Object cell = reflectGet(controller, "LLLILZ");
        String selected = reflectAid(reflectGet(controller, "LLJJJIL"));
        if (aid == null || selected.isEmpty() || !selected.equals(aid)) return;

        Object renderer = reflectGet(cell, "Q3");
        Object view = reflectGet(renderer, "getVideoView");
        Object surfaceObj = reflectGet(renderer, "getSurface");

        Object player = reflectGet(cell, "V");
        Object holder = reflectGet(player, "getSurfaceHolder");
        Object holderView = reflectGet(holder, "getView");
        Object holderSurface = reflectGet(holder, "getSurface");
        if (holderView instanceof View && holderSurface instanceof Surface && ((Surface) holderSurface).isValid()) {
            view = holderView;
            surfaceObj = holderSurface;
        } else if (!(view instanceof View)) {
            view = reflectGet(player, "getVideoView");
            surfaceObj = reflectGet(player, "getSurface");
        }
        if (!(view instanceof View)) return;

        View target = findMediaChild((View) view, 0, new int[]{120});
        if (target == null) target = (View) view;
        Surface surface = surfaceObj instanceof Surface ? (Surface) surfaceObj : null;
        if (target instanceof SurfaceView) {
            surface = ((SurfaceView) target).getHolder().getSurface();
        }

        boolean changed = sController.get() != controller
                || !sActiveAid.equals(aid)
                || sRenderView.get() != target
                || sRenderSurface.get() != surface;
        if (changed) {
            sController = new WeakReference<>(controller);
            sPlayerManager = new WeakReference<>(reflectGet(controller, "getPlayerManager"));
            sRenderView = new WeakReference<>(target);
            sRenderSurface = new WeakReference<>(surface);
            sActiveAid = aid;
            sTextureStamp = Long.MIN_VALUE;
            sTextureReady = false;
        }
        sLastPosition = positionMs;
        sLastEventAt = now;
        sPlaying = true;
        sLastPlayCheckAt = 0L;
        if (changed && Build.VERSION.SDK_INT >= 31) {
            Api31Bridge.invalidateRoot(target.getRootView());
        }
    }

    static View currentRenderView(View root) {
        View view = sRenderView.get();
        if (view == null || view.getRootView() != root || !view.isAttachedToWindow() || !view.isShown()) {
            return null;
        }
        Rect vis = new Rect();
        return view.getGlobalVisibleRect(vis) && vis.width() > 0 && vis.height() > 0 ? view : null;
    }

    static boolean isVideoPlaying() {
        if (!sPlaying) return false;
        long now = SystemClock.uptimeMillis();
        if (now - sLastPlayCheckAt >= 100L) {
            Object val = reflectGet(sPlayerManager.get(), "isPlaying");
            sLastPlayCheckAt = now;
            if (val instanceof Boolean && !((Boolean) val)) sPlaying = false;
            else if (!(val instanceof Boolean) && now - sLastEventAt > 1000L) sPlaying = false;
        }
        return sPlaying;
    }

    private static View findMediaChild(View v, int depth, int[] budget) {
        if (depth > 12 || budget[0]-- <= 0) return null;
        if (v instanceof TextureView || v instanceof SurfaceView) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findMediaChild(g.getChildAt(i), depth + 1, budget);
                if (found != null) return found;
            }
        }
        return null;
    }

    // ---- Surface Glass Instance ----

    public static final class SurfaceGlass {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF local = new RectF();
        private Object api31State;
        private Object api31Bubble;
        private Object api31BarNode;
        private boolean failed;

        public boolean drawPanel(
                Canvas canvas,
                View target,
                RectF bounds,
                float rTop,
                float rBottom,
                int surfaceColor,
                boolean forceGlass,
                float press) {
            if (target == null || bounds.width() < 1f || bounds.height() < 1f) return false;
            float density = target.getResources().getDisplayMetrics().density;
            boolean fluent = "fluent".equalsIgnoreCase(HerTokConfig.getDesignMode());
            float topR = Math.min(rTop, bounds.height() / 2f);
            float botR = Math.min(rBottom, bounds.height() / 2f);

            int save = canvas.save();
            canvas.translate(bounds.left, bounds.top);
            local.set(0f, 0f, bounds.width(), bounds.height());

            boolean wantLive = HerTokConfig.isLiveGlass()
                    && Build.VERSION.SDK_INT >= 31
                    && canvas.isHardwareAccelerated()
                    && !failed;
            if (wantLive) {
                try {
                    if (api31State == null) api31State = Api31Bridge.newGlassState();
                    int tint = (surfaceColor & 0x00FFFFFF)
                            | (fluent ? 0x99000000 : (forceGlass ? 0x38000000 : 0x2E000000));
                    if (Api31Bridge.drawGlass(
                            api31State,
                            canvas,
                            target,
                            bounds.left,
                            bounds.top,
                            local.width(),
                            local.height(),
                            topR,
                            botR,
                            tint,
                            !fluent)) {
                        drawSpecularRim(canvas, topR, density, press, fluent);
                        canvas.restoreToCount(save);
                        return true;
                    }
                } catch (Throwable ignored) {
                    failed = true;
                }
            }

            // Fallback frosted acrylic/tint + crisp rim for API < 31 or software canvas
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor((surfaceColor & 0x00FFFFFF) | (fluent ? 0x98000000 : (forceGlass ? 0xB8000000 : 0x24000000)));
            canvas.drawRoundRect(local, topR, topR, paint);
            drawSpecularRim(canvas, topR, density, press, fluent);
            canvas.restoreToCount(save);
            return true;
        }

        public Canvas beginBarNode(int w, int h) {
            if (Build.VERSION.SDK_INT < 31) return null;
            if (api31BarNode == null) api31BarNode = Api31Bridge.newRenderNode("hertok-tab-bar");
            return Api31Bridge.beginNode(api31BarNode, Math.max(1, w), Math.max(1, h));
        }

        public void endAndDrawBarNode(Canvas targetCanvas) {
            if (Build.VERSION.SDK_INT < 31 || api31BarNode == null || targetCanvas == null) return;
            Api31Bridge.endAndDrawNode(api31BarNode, targetCanvas);
        }

        public boolean drawBubble(Canvas canvas, RectF box, float magnify, float density, float strength) {
            if (Build.VERSION.SDK_INT < 31 || api31BarNode == null || !canvas.isHardwareAccelerated()) {
                return false;
            }
            if (api31Bubble == null) api31Bubble = Api31Bridge.newBubbleState();
            return Api31Bridge.drawBubble(api31Bubble, canvas, api31BarNode, box, magnify, density, strength);
        }

        private void drawSpecularRim(Canvas canvas, float radius, float density, float press, boolean fluent) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, density * 0.85f));
            paint.setShader(new LinearGradient(
                    0f, 0f, local.width(), local.height(),
                    fluent
                            ? new int[]{0x30FFFFFF, 0x10FFFFFF}
                            : new int[]{0x99FFFFFF, 0x18FFFFFF, 0x58FFFFFF},
                    null,
                    Shader.TileMode.CLAMP));
            local.inset(density * 0.4f, density * 0.4f);
            float r = Math.min(radius, local.height() / 2f);
            canvas.drawRoundRect(local, r, r, paint);
            local.inset(-density * 0.4f, -density * 0.4f);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            if (press > 0f) {
                paint.setColor(Color.argb(Math.round(press * 28f), 255, 255, 255));
                canvas.drawRoundRect(local, radius, radius, paint);
            }
        }
    }

    // ---- API 31+ RenderNode / RenderEffect / PixelCopy Bridge ----

    private static final class Api31Bridge {
        private static final WeakHashMap<View, WindowWatcher> ROOTS = new WeakHashMap<>();
        private static final ArrayList<View> CHAIN_SCRATCH = new ArrayList<>(24);
        private static int[] ORDER_SCRATCH = new int[32];
        private static float areaL, areaT, areaR, areaB;
        private static ArrayList<VideoCopy> sRecordingVideos;

        static Object newGlassState() {
            return new GlassState();
        }

        static Object newBubbleState() {
            return new BubbleState();
        }

        static Object newRenderNode(String name) {
            return new RenderNode(name);
        }

        static Canvas beginNode(Object nodeObj, int w, int h) {
            RenderNode node = (RenderNode) nodeObj;
            node.setPosition(0, 0, w, h);
            return node.beginRecording(w, h);
        }

        static void endAndDrawNode(Object nodeObj, Canvas canvas) {
            RenderNode node = (RenderNode) nodeObj;
            node.endRecording();
            canvas.drawRenderNode(node);
        }

        static void notifyTextureFrame(View render) {
            if (render == null) return;
            WindowWatcher w = ROOTS.get(render.getRootView());
            if (w != null) w.redrawThrottled();
        }

        static void invalidateRoot(View root) {
            if (root == null) return;
            WindowWatcher w = ROOTS.get(root);
            if (w != null) {
                w.generation++;
                w.redrawThrottled();
            }
        }

        static boolean drawGlass(
                Object stateObj,
                Canvas canvas,
                View view,
                float left,
                float top,
                float w,
                float h,
                float rTop,
                float rBot,
                int tint,
                boolean bend) {
            if (!(stateObj instanceof GlassState)) return false;
            return ((GlassState) stateObj).draw(canvas, view, left, top, w, h, rTop, rBot, tint, bend);
        }

        static boolean drawBubble(
                Object bubbleObj,
                Canvas canvas,
                Object barNodeObj,
                RectF box,
                float magnify,
                float density,
                float strength) {
            if (!(bubbleObj instanceof BubbleState) || !(barNodeObj instanceof RenderNode)) return false;
            return ((BubbleState) bubbleObj).draw(canvas, (RenderNode) barNodeObj, box, magnify, density, strength);
        }

        private static final class GlassState {
            final RenderNode source = new RenderNode("hertok-glass-under");
            final RenderNode fill = new RenderNode("hertok-glass-fill");
            final Outline outline = new Outline();
            final int[] at = new int[2];
            final Paint fallbackPaint = new Paint();
            final ArrayList<VideoCopy> videosHeld = new ArrayList<>();
            Object lens;
            float blurNow = -1f;
            int recordedW, recordedH, recordedGen;
            float recordedX = Float.NaN, recordedY = Float.NaN;
            long recordedAt;
            long spacing = 110L;
            boolean settlePosted;
            int fillW = -1, fillH = -1;
            float fillR = -1f;
            float lastW, lastH, lastTop, lastBot, lastThick;
            int lastTint;

            boolean draw(
                    Canvas canvas,
                    View view,
                    float left,
                    float top,
                    float w,
                    float h,
                    float rTop,
                    float rBot,
                    int tint,
                    boolean bend) {
                View root = view.getRootView();
                if (root == null || root == view) return false;
                watch(root, view);
                float density = view.getResources().getDisplayMetrics().density;
                float blur = Math.min(16f * density, 7.2f * density);
                int margin = Math.round(blur * 2f + 12f * density);
                int sw = Math.round(w) + 2 * margin;
                int sh = Math.round(h) + 2 * margin;

                view.getLocationInWindow(at);
                float gx = at[0] + left;
                float gy = at[1] + top;
                long now = SystemClock.uptimeMillis();
                WindowWatcher watcher = ROOTS.get(root);
                int gen = watcher == null ? 0 : watcher.generation;
                boolean moved = !source.hasDisplayList()
                        || sw != recordedW
                        || sh != recordedH
                        || Math.abs(gx - recordedX) > 0.5f
                        || Math.abs(gy - recordedY) > 0.5f;
                boolean due = gen != recordedGen || now - recordedAt > 500L;
                boolean stale = moved || (due && now - recordedAt >= spacing);
                if (!stale && due && !settlePosted) {
                    settlePosted = true;
                    final View target = view;
                    view.postOnAnimationDelayed(() -> {
                        settlePosted = false;
                        target.invalidate();
                    }, spacing);
                }

                if (sRecordingDepth > 0) {
                    if (!source.hasDisplayList()) {
                        fallbackPaint.setColor(tint);
                        canvas.drawRect(0f, 0f, w, h, fallbackPaint);
                        return true;
                    }
                } else if (stale) {
                    long startNs = System.nanoTime();
                    try {
                        recordBehind(root, view, sw, sh, margin, gx, gy, gen, now);
                    } finally {
                        float tookMs = (System.nanoTime() - startNs) / 1e6f;
                        spacing = tookMs > 5f ? Math.min(260L, spacing + 35L) : Math.max(110L, spacing - 10L);
                    }
                }

                for (int i = 0; i < videosHeld.size(); i++) {
                    videosHeld.get(i).want();
                }
                if (blur != blurNow) {
                    blurNow = blur;
                    source.setRenderEffect(RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP));
                }

                int iw = Math.round(w);
                int ih = Math.round(h);
                fill.setPosition(0, 0, iw, ih);
                float radius = Math.min(rTop, Math.min(w, h) / 2f);
                if (iw != fillW || ih != fillH || Math.abs(radius - fillR) > 0.25f) {
                    fillW = iw;
                    fillH = ih;
                    fillR = radius;
                    outline.setRoundRect(0, 0, iw, ih, radius);
                    fill.setOutline(outline);
                    fill.setClipToOutline(true);
                }
                float thick = Math.max(1f, Math.min(11f * density, Math.min(w, h) / 5f));
                if (bend && Build.VERSION.SDK_INT >= 33) {
                    if (lens == null) lens = Api33Bridge.newLens();
                    if (w != lastW || h != lastH || rTop != lastTop || rBot != lastBot
                            || thick != lastThick || tint != lastTint) {
                        lastW = w;
                        lastH = h;
                        lastTop = rTop;
                        lastBot = rBot;
                        lastThick = thick;
                        lastTint = tint;
                        float rt = Math.min(rTop, h / 2f);
                        float rb = Math.min(rBot, h / 2f);
                        fill.setRenderEffect(Api33Bridge.lensEffect(lens, w, h, rt, rb, thick, 0.75f, 1.5f, tint));
                    }
                } else {
                    fill.setRenderEffect(null);
                }

                RecordingCanvas glass = fill.beginRecording(iw, ih);
                glass.translate(-margin, -margin);
                glass.drawRenderNode(source);
                if (!bend || Build.VERSION.SDK_INT < 33) {
                    glass.translate(margin, margin);
                    glass.drawColor(tint);
                }
                fill.endRecording();
                canvas.drawRenderNode(fill);
                return true;
            }

            private void recordBehind(
                    View root, View target, int sw, int sh, int margin, float gx, float gy, int gen, long now) {
                recordedW = sw;
                recordedH = sh;
                recordedX = gx;
                recordedY = gy;
                recordedGen = gen;
                recordedAt = now;
                source.setPosition(0, 0, sw, sh);
                RecordingCanvas under = source.beginRecording(sw, sh);
                sRecordingDepth++;
                try {
                    under.translate(margin - gx, margin - gy);
                    areaL = gx - margin;
                    areaT = gy - margin;
                    areaR = gx - margin + sw;
                    areaB = gy - margin + sh;
                    videosHeld.clear();
                    sRecordingVideos = videosHeld;
                    drawBehind(root, target, under);
                } catch (Throwable ignored) {
                } finally {
                    sRecordingVideos = null;
                    sRecordingDepth--;
                    source.endRecording();
                }
            }
        }

        private static final class BubbleState {
            final RenderNode bubble = new RenderNode("hertok-glass-bubble");
            final Outline outline = new Outline();
            Object lens;

            boolean draw(
                    Canvas canvas,
                    RenderNode content,
                    RectF box,
                    float magnify,
                    float density,
                    float strength) {
                if (box.width() < 2f || box.height() < 2f) return false;
                int w = Math.round(box.width());
                int h = Math.round(box.height());
                float radius = h / 2f;
                bubble.setPosition(0, 0, w, h);
                outline.setRoundRect(0, 0, w, h, radius);
                bubble.setOutline(outline);
                bubble.setClipToOutline(true);
                if (Build.VERSION.SDK_INT >= 33) {
                    if (lens == null) lens = Api33Bridge.newBubbleLens();
                    bubble.setRenderEffect(Api33Bridge.bubbleEffect(
                            lens, w, h, radius, Math.max(2f, Math.min(h / 5f, 8f * density)), strength));
                }
                RecordingCanvas inside = bubble.beginRecording(w, h);
                inside.translate(w / 2f, h / 2f);
                inside.scale(magnify, magnify);
                inside.translate(-box.centerX(), -box.centerY());
                inside.drawRenderNode(content);
                bubble.endRecording();

                int saved = canvas.save();
                canvas.translate(box.left, box.top);
                canvas.drawRenderNode(bubble);
                canvas.restoreToCount(saved);
                return true;
            }
        }

        private static void drawBehind(View root, View target, Canvas canvas) {
            View host = activityDecor(target);
            if (host != null && host != root && host.isAttachedToWindow() && host instanceof ViewGroup) {
                int[] a = new int[2];
                int[] b = new int[2];
                host.getLocationOnScreen(a);
                root.getLocationOnScreen(b);
                int saved = canvas.save();
                canvas.translate(a[0] - b[0], a[1] - b[1]);
                ensureWatcher(host);
                drawGroupSorted(canvas, (ViewGroup) host, a[0] - b[0], a[1] - b[1]);
                canvas.restoreToCount(saved);
            }
            ArrayList<View> chain = CHAIN_SCRATCH;
            chain.clear();
            for (View v = target; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) {
                chain.add(v);
                if (v == root) break;
            }
            if (chain.isEmpty() || chain.get(chain.size() - 1) != root) {
                chain.clear();
                return;
            }
            java.util.Collections.reverse(chain);
            int saved = canvas.save();
            float ox = 0f;
            float oy = 0f;
            for (int level = 0; level < chain.size() - 1; level++) {
                if (!(chain.get(level) instanceof ViewGroup)) break;
                ViewGroup group = (ViewGroup) chain.get(level);
                View next = chain.get(level + 1);
                Drawable bg = group.getBackground();
                if (bg != null) bg.draw(canvas);
                int idx = group.indexOfChild(next);
                float nextZ = next.getZ();
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (i == idx) continue;
                    View sibling = group.getChildAt(i);
                    float sz = sibling.getZ();
                    if (sz < nextZ || (sz == nextZ && i < idx)) {
                        drawChild(canvas, group, sibling, ox, oy);
                    }
                }
                float dx = next.getLeft() - group.getScrollX();
                float dy = next.getTop() - group.getScrollY();
                canvas.translate(dx, dy);
                ox += dx + next.getTranslationX();
                oy += dy + next.getTranslationY();
                Matrix m = next.getMatrix();
                if (!m.isIdentity()) canvas.concat(m);
            }
            chain.clear();
            canvas.restoreToCount(saved);
        }

        private static void drawGroupSorted(Canvas canvas, ViewGroup group, float ox, float oy) {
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

        private static void drawChild(Canvas canvas, ViewGroup group, View child, float ox, float oy) {
            if (child.getVisibility() != View.VISIBLE || child.getAlpha() <= 0.01f
                    || child.getWidth() <= 0 || child.getHeight() <= 0) {
                return;
            }
            float cx = ox + child.getLeft() - group.getScrollX() + child.getTranslationX();
            float cy = oy + child.getTop() - group.getScrollY() + child.getTranslationY();
            if (!(cx < areaR && cx + child.getWidth() > areaL && cy < areaB && cy + child.getHeight() > areaT)) {
                return;
            }
            int saved = canvas.save();
            canvas.translate(child.getLeft() - group.getScrollX(), child.getTop() - group.getScrollY());
            Matrix m = child.getMatrix();
            if (!m.isIdentity()) canvas.concat(m);
            if (child instanceof SurfaceView) {
                VideoCopy copy = VideoCopy.of((SurfaceView) child);
                copy.draw(canvas);
                if (sRecordingVideos != null && !sRecordingVideos.contains(copy)) {
                    sRecordingVideos.add(copy);
                }
                canvas.restoreToCount(saved);
                return;
            }
            if (child.getAlpha() < 0.99f) {
                canvas.saveLayerAlpha(0, 0, child.getWidth(), child.getHeight(), Math.round(child.getAlpha() * 255f));
            }
            if (child instanceof ViewGroup && hasVideoChild((ViewGroup) child, cx, cy)) {
                drawGroupSorted(canvas, (ViewGroup) child, cx, cy);
            } else {
                child.draw(canvas);
            }
            canvas.restoreToCount(saved);
        }

        private static boolean hasVideoChild(ViewGroup group, float ox, float oy) {
            if (scanVideoBounds(group, ox, oy, 0, new int[]{160})) return true;
            WindowWatcher w = ROOTS.get(group.getRootView());
            if (w != null) {
                for (int i = 0; i < w.videos.size(); i++) {
                    SurfaceView sv = w.videos.get(i);
                    if (sv != null && sv.isAttachedToWindow() && isDescendant(sv, group)) return true;
                }
            }
            View playing = currentRenderView(group.getRootView());
            return playing != null && isDescendant(playing, group);
        }

        private static boolean scanVideoBounds(ViewGroup group, float ox, float oy, int depth, int[] budget) {
            if (depth > 30 || budget[0]-- <= 0) return false;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
                float cx = ox + child.getLeft() - group.getScrollX() + child.getTranslationX();
                float cy = oy + child.getTop() - group.getScrollY() + child.getTranslationY();
                if (!(cx < areaR && cx + child.getWidth() > areaL && cy < areaB && cy + child.getHeight() > areaT)) {
                    continue;
                }
                if (child instanceof SurfaceView) return true;
                if (child instanceof ViewGroup && scanVideoBounds((ViewGroup) child, cx, cy, depth + 1, budget)) {
                    return true;
                }
            }
            return false;
        }

        private static boolean isDescendant(View v, View group) {
            for (Object p = v.getParent(); p instanceof View; p = ((View) p).getParent()) {
                if (p == group) return true;
            }
            return false;
        }

        private static View activityDecor(View view) {
            Context ctx = view.getContext();
            for (int i = 0; i < 12 && ctx instanceof ContextWrapper; i++) {
                if (ctx instanceof Activity) {
                    Window w = ((Activity) ctx).getWindow();
                    return w == null ? null : w.getDecorView();
                }
                Context next = ((ContextWrapper) ctx).getBaseContext();
                if (next == ctx) break;
                ctx = next;
            }
            return null;
        }

        private static WindowWatcher ensureWatcher(View root) {
            WindowWatcher w = ROOTS.get(root);
            if (w == null) {
                w = new WindowWatcher();
                ROOTS.put(root, w);
                ViewTreeObserver vto = root.getViewTreeObserver();
                if (vto != null && vto.isAlive()) {
                    vto.addOnGlobalLayoutListener(w);
                    vto.addOnScrollChangedListener(w);
                }
            }
            w.refreshMediaIfStale(root);
            return w;
        }

        private static void watch(View root, View glass) {
            WindowWatcher w = ensureWatcher(root);
            w.glassViews.put(glass, Boolean.TRUE);
        }

        private static final class WindowWatcher
                implements ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnScrollChangedListener {
            final WeakHashMap<View, Boolean> glassViews = new WeakHashMap<>();
            final ArrayList<SurfaceView> videos = new ArrayList<>();
            int generation;
            long mediaAt;
            long lastRedraw;

            void refreshMediaIfStale(View root) {
                long now = SystemClock.uptimeMillis();
                if (now - mediaAt <= 2000L) return;
                mediaAt = now;
                videos.clear();
                View active = currentRenderView(root);
                if (active instanceof SurfaceView) videos.add((SurfaceView) active);
                walkSurfaceViews(root, new int[]{6000});
            }

            private void walkSurfaceViews(View v, int[] budget) {
                if (budget[0]-- <= 0 || v.getVisibility() != View.VISIBLE || v.getWidth() <= 0 || v.getHeight() <= 0) {
                    return;
                }
                if (v instanceof SurfaceView) {
                    if (!videos.contains(v)) videos.add((SurfaceView) v);
                    return;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) walkSurfaceViews(g.getChildAt(i), budget);
                }
            }

            @Override
            public void onGlobalLayout() {
                changed();
            }

            @Override
            public void onScrollChanged() {
                changed();
            }

            void changed() {
                if (glassViews.isEmpty()) return;
                generation++;
                redrawThrottled();
            }

            void redrawThrottled() {
                long now = SystemClock.uptimeMillis();
                if (now - lastRedraw < 75L) return;
                lastRedraw = now;
                for (View v : new ArrayList<>(glassViews.keySet())) {
                    if (v != null && v.isShown()) v.invalidate();
                }
            }
        }

        private static final class VideoCopy implements PixelCopy.OnPixelCopyFinishedListener {
            private static final WeakHashMap<SurfaceView, VideoCopy> ALL = new WeakHashMap<>();
            private static final int TARGET_WIDTH = 144;
            private static VideoCopy lastGood;

            final WeakReference<SurfaceView> viewRef;
            final RenderNode node = new RenderNode("hertok-glass-video");
            final Paint filterPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
            final Rect dstRect = new Rect();
            Bitmap bitmap;
            long wantedAt;
            boolean busy;
            boolean scheduled;

            VideoCopy(SurfaceView sv) {
                this.viewRef = new WeakReference<>(sv);
            }

            static VideoCopy of(SurfaceView sv) {
                VideoCopy copy = ALL.get(sv);
                if (copy == null) {
                    copy = new VideoCopy(sv);
                    ALL.put(sv, copy);
                }
                return copy;
            }

            void want() {
                wantedAt = SystemClock.uptimeMillis();
                if (!scheduled) {
                    scheduled = true;
                    MAIN.post(this::capture);
                }
            }

            void draw(Canvas canvas) {
                SurfaceView source = viewRef.get();
                if (source == null) return;
                wantedAt = SystemClock.uptimeMillis();
                node.setPosition(0, 0, source.getWidth(), source.getHeight());
                if (!scheduled) {
                    scheduled = true;
                    MAIN.post(this::capture);
                }
                if (node.hasDisplayList()) {
                    canvas.drawRenderNode(node);
                } else if (lastGood != null && lastGood != this && lastGood.node.hasDisplayList()) {
                    float sx = source.getWidth() / (float) Math.max(1, lastGood.node.getWidth());
                    float sy = source.getHeight() / (float) Math.max(1, lastGood.node.getHeight());
                    int saved = canvas.save();
                    canvas.scale(sx, sy);
                    canvas.drawRenderNode(lastGood.node);
                    canvas.restoreToCount(saved);
                }
            }

            private void capture() {
                scheduled = false;
                SurfaceView source = viewRef.get();
                if (source == null || !source.isAttachedToWindow() || busy) return;
                if (SystemClock.uptimeMillis() - wantedAt > 1500L) return;
                Surface surface = source.getHolder().getSurface();
                if (surface == null || !surface.isValid() || source.getWidth() <= 0) {
                    scheduleRetry();
                    return;
                }
                int h = Math.max(1, Math.round(TARGET_WIDTH * source.getHeight() / (float) source.getWidth()));
                if (bitmap == null || bitmap.getHeight() != h) {
                    bitmap = Bitmap.createBitmap(TARGET_WIDTH, h, Bitmap.Config.ARGB_8888);
                }
                busy = true;
                try {
                    PixelCopy.request(source, bitmap, this, MAIN);
                } catch (Throwable ignored) {
                    busy = false;
                    scheduleRetry();
                }
            }

            @Override
            public void onPixelCopyFinished(int result) {
                busy = false;
                SurfaceView source = viewRef.get();
                if (result == PixelCopy.SUCCESS && source != null && bitmap != null) {
                    int w = Math.max(1, source.getWidth());
                    int h = Math.max(1, source.getHeight());
                    dstRect.set(0, 0, w, h);
                    RecordingCanvas rc = node.beginRecording(w, h);
                    rc.drawBitmap(bitmap, null, dstRect, filterPaint);
                    node.endRecording();
                    lastGood = this;
                    WindowWatcher watcher = ROOTS.get(source.getRootView());
                    if (watcher != null) watcher.redrawThrottled();
                }
                scheduleRetry();
            }

            private void scheduleRetry() {
                if (scheduled) return;
                scheduled = true;
                SurfaceView src = viewRef.get();
                long delay = (src != null && currentRenderView(src.getRootView()) == src && !isVideoPlaying())
                        ? 360L
                        : 220L;
                MAIN.postDelayed(this::capture, delay);
            }
        }
    }

    // ---- API 33+ AGSL Refraction & Dispersion Shaders ----

    private static final class Api33Bridge {
        private static final String SHADER =
                "uniform shader img;\n"
                        + "uniform float2 resolution;uniform float2 center;uniform float2 size;uniform float4 radius;\n"
                        + "uniform float thickness;uniform float refract_index;uniform float refract_intensity;\n"
                        + "uniform float4 foreground_color_premultiplied;\n"
                        + "half sdfRect(half2 p, half4 r){r.xy=(p.x>0.0)?r.xy:r.zw;r.x=(p.y>0.0)?r.x:r.y;"
                        + "half2 q=abs(p)-size+r.x;return length(max(q,0.0))+min(max(q.x,q.y),0.0)-r.x;}\n"
                        + "half4 srcOver(half4 src,half4 dst){half3 o=(src.rgb+dst.rgb*(1.0-src.a));"
                        + "float a=src.a+(1.0-src.a)*dst.a;return half4(o,a);}\n"
                        + "half4 main(in float2 fragCoord){half2 p=fragCoord-center;half sd=sdfRect(p,radius);half2 uv=fragCoord;"
                        + "if(sd<0.0){half sdX=sdfRect(p+half2(1.0,0.0),radius);half sdY=sdfRect(p+half2(0.0,1.0),radius);"
                        + "half n_cos=max(thickness+sd,0.0)/thickness;half n_cos2=n_cos*n_cos;half n_sin=sqrt(1.0-n_cos2);"
                        + "half3 normal=normalize(half3((sdX-sd)*n_cos,(sdY-sd)*n_cos,n_sin));"
                        + "half3 refract_vec=refract(half3(0.0,0.0,-1.0),normal,1.0/refract_index);"
                        + "half h=sd<-thickness?thickness:sqrt(sd*(-2.0*thickness-sd));"
                        + "half refract_length=(h+8.0*thickness)/-refract_vec.z;"
                        + "uv+=refract_vec.xy*refract_length*refract_intensity;}"
                        + "return srcOver(half4(foreground_color_premultiplied),img.eval(uv));}\n";

        private static final String BUBBLE_SHADER =
                "uniform shader img;\n"
                        + "uniform float2 center;uniform float2 size;uniform float radius;uniform float thickness;\n"
                        + "uniform float refract_index;uniform float refract_intensity;uniform float dispersion;\n"
                        + "half sdfRect(half2 p,half r){half2 q=abs(p)-size+r;return length(max(q,0.0))+min(max(q.x,q.y),0.0)-r;}\n"
                        + "half4 main(float2 fragCoord){half2 p=fragCoord-center;half sd=sdfRect(p,radius);"
                        + "if(sd>=0.0)return img.eval(fragCoord);"
                        + "half sdX=sdfRect(p+half2(1.0,0.0),radius);half sdY=sdfRect(p+half2(0.0,1.0),radius);"
                        + "half n_cos=max(thickness+sd,0.0)/thickness;half n_sin=sqrt(1.0-n_cos*n_cos);"
                        + "half3 normal=normalize(half3((sdX-sd)*n_cos,(sdY-sd)*n_cos,n_sin));"
                        + "half3 rv=refract(half3(0.0,0.0,-1.0),normal,1.0/refract_index);"
                        + "half h=sd<-thickness?thickness:sqrt(sd*(-2.0*thickness-sd));"
                        + "half2 d=rv.xy*((h+8.0*thickness)/-rv.z)*refract_intensity;"
                        + "half4 g=img.eval(fragCoord+d);"
                        + "half r=img.eval(fragCoord+d*(1.0+dispersion)).r;half b=img.eval(fragCoord+d*(1.0-dispersion)).b;"
                        + "half edge=smoothstep(-thickness,0.0,sd);"
                        + "half3 c=half3(r,g.g,b)+half3(0.035)*edge;"
                        + "return half4(c*g.a+half3(0.035)*(1.0-g.a),max(g.a,0.035));}\n";

        static Object newLens() {
            return new RuntimeShader(SHADER);
        }

        static Object newBubbleLens() {
            return new RuntimeShader(BUBBLE_SHADER);
        }

        static RenderEffect lensEffect(
                Object shaderObj,
                float w,
                float h,
                float rTop,
                float rBot,
                float thick,
                float intensity,
                float index,
                int tint) {
            RuntimeShader s = (RuntimeShader) shaderObj;
            float a = Color.alpha(tint) / 255f;
            s.setFloatUniform("resolution", w, h);
            s.setFloatUniform("center", w / 2f, h / 2f);
            s.setFloatUniform("size", w / 2f, h / 2f);
            s.setFloatUniform("radius", rBot, rTop, rBot, rTop);
            s.setFloatUniform("thickness", thick);
            s.setFloatUniform("refract_intensity", intensity);
            s.setFloatUniform("refract_index", index);
            s.setFloatUniform(
                    "foreground_color_premultiplied",
                    Color.red(tint) / 255f * a,
                    Color.green(tint) / 255f * a,
                    Color.blue(tint) / 255f * a,
                    a);
            return RenderEffect.createRuntimeShaderEffect(s, "img");
        }

        static RenderEffect bubbleEffect(
                Object shaderObj, float w, float h, float radius, float thick, float strength) {
            RuntimeShader s = (RuntimeShader) shaderObj;
            s.setFloatUniform("center", w / 2f, h / 2f);
            s.setFloatUniform("size", w / 2f, h / 2f);
            s.setFloatUniform("radius", radius);
            s.setFloatUniform("thickness", thick);
            s.setFloatUniform("refract_index", 1.5f);
            s.setFloatUniform("refract_intensity", 0.12f * strength);
            s.setFloatUniform("dispersion", 0.06f);
            return RenderEffect.createRuntimeShaderEffect(s, "img");
        }
    }

    // ---- Shared Reflection Utilities ----

    private static Object reflectGet(Object obj, String methodName) {
        if (obj == null) return null;
        String key = obj.getClass().getName() + "#" + methodName;
        try {
            Method m;
            synchronized (METHODS) {
                if (ABSENT.contains(key)) return null;
                m = METHODS.get(key);
                if (m == null) {
                    try {
                        m = obj.getClass().getMethod(methodName);
                        m.setAccessible(true);
                        if (METHODS.size() < 256) METHODS.put(key, m);
                    } catch (NoSuchMethodException e) {
                        if (ABSENT.size() < 256) ABSENT.add(key);
                        return null;
                    }
                }
            }
            return m.invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String reflectAid(Object post) {
        Object aid = reflectGet(post, "getAid");
        return aid instanceof String ? (String) aid : "";
    }
}
