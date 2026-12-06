/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Interactive 2D rigid-body & particle-physics kittens overlay (Easter egg).
 * Kittens bounce off walls, ceiling, dock/seekbar floor and each other; can be
 * grabbed, dragged, flung across TikTok videos, or tapped/petted for purr bursts.
 */
public final class HerCatPlayground {
    private static final int VIEW_ID_CATS_OVERLAY = 0x7F108899;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static final String[] PURR_WORDS = {"мур", "мяу", "мур-мур", "мяу!"};

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Random RNG = new Random();
    private static final List<CatBody> CATS = new ArrayList<>();
    private static final List<PurrSpark> SPARKS = new ArrayList<>();

    private static volatile WeakReference<Activity> sActiveAct = new WeakReference<>(null);
    private static volatile WeakReference<CatOverlayView> sActiveView = new WeakReference<>(null);
    private static volatile long sLastStepNs = 0L;

    private static final class CatBody {
        float x, y;
        float vx, vy;
        float radius;
        float angle;
        float omega;
        float sqX = 1f, sqY = 1f;
        int coat;
        int facing = 1;
        boolean dragged = false;
        boolean grounded = false;
        float walkTargetSpeed = 0f;
        float aiTimer = 1.5f;
        float walkPhase = 0f;
        float tailPhase = 0f;
        float blinkTimer = 2.4f;
        float happyUntilSec = 0f;
        float blinkUntilSec = 0f;
    }

    private static final class PurrSpark {
        float x, y;
        float vx, vy;
        float life, maxLife;
        boolean isWord;
        String text;
        int color;
    }

    private HerCatPlayground() {}

    public static void onActivityResumed(Activity act) {
        if (act == null || act.isFinishing()) return;
        String cls = act.getClass().getName();
        if (!isAllowedHostActivity(cls)) return;
        sActiveAct = new WeakReference<>(act);
        if (!HerTokConfig.isCatsEnabled()) {
            removeFromActivity(act);
            return;
        }
        MAIN.post(() -> attachOrUpdate(act));
        MAIN.postDelayed(() -> {
            if (HerTokConfig.isCatsEnabled() && sActiveAct.get() == act) {
                attachOrUpdate(act);
            }
        }, 280L);
    }

    public static void onActivityPaused(Activity act) {
        if (act == null) return;
        View root = findOverlayHost(act);
        if (root != null) {
            View ov = root.findViewById(VIEW_ID_CATS_OVERLAY);
            if (ov instanceof CatOverlayView) {
                ((CatOverlayView) ov).setRunning(false);
            }
        }
    }

    public static void onActivityDestroyed(Activity act) {
        if (act == null) return;
        if (sActiveAct.get() == act) sActiveAct.clear();
        removeFromActivity(act);
    }

    public static boolean isAllowedHostActivity(String cls) {
        if (cls == null || cls.isEmpty()) return false;
        if (cls.contains("HerTokStudioActivity")) return true;
        String low = cls.toLowerCase();
        if (low.contains("login") || low.contains("record") || low.contains("camera")
                || low.contains("publish") || low.contains("edit") || low.contains("live")) {
            return false;
        }
        return cls.contains("MainActivity")
                || cls.contains("SplashActivity")
                || cls.contains("DetailActivity")
                || cls.contains("Aweme")
                || cls.contains("SettingContainerActivity");
    }

    public static void syncNow(Activity act) {
        Activity target = act != null ? act : (sActiveAct.get() != null ? sActiveAct.get() : HerTokProvider.getTopActivity());
        if (target == null || target.isFinishing()) return;
        MAIN.post(() -> {
            if (HerTokConfig.isCatsEnabled()) {
                attachOrUpdate(target);
            } else {
                CATS.clear();
                SPARKS.clear();
                removeFromActivity(target);
            }
        });
    }

    public static int getActiveCatCount() {
        return CATS.size();
    }

    public static void summonCats(Activity act, int addCount) {
        HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_UNLOCKED, true);
        HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ENABLED, true);
        Activity target = act != null ? act : (sActiveAct.get() != null ? sActiveAct.get() : HerTokProvider.getTopActivity());
        int want = Math.max(1, Math.min(8, (CATS.isEmpty() ? 0 : CATS.size()) + Math.max(1, addCount)));
        HerTokConfig.setInt(HerTokConfig.KEY_CATS_COUNT, want);
        if (target != null && !target.isFinishing()) {
            MAIN.post(() -> {
                attachOrUpdate(target);
                CatOverlayView ov = sActiveView.get();
                if (ov != null) {
                    spawnToCount(ov, want);
                    ov.ensureLooping();
                }
            });
        }
    }

    public static void scatterCats(Activity act) {
        if (!HerTokConfig.isCatsEnabled()) {
            summonCats(act, 3);
            return;
        }
        Activity target = act != null ? act : sActiveAct.get();
        float d = target != null ? target.getResources().getDisplayMetrics().density : 3f;
        float nowSec = SystemClock.uptimeMillis() / 1000f;
        synchronized (CATS) {
            for (CatBody c : CATS) {
                c.vx = (RNG.nextFloat() * 2f - 1f) * 950f * d;
                c.vy = -(750f + RNG.nextFloat() * 650f) * d;
                c.omega = (RNG.nextFloat() * 2f - 1f) * 260f;
                c.grounded = false;
                c.happyUntilSec = nowSec + 1.4f;
                emitSpark(c.x, c.y - c.radius * 0.7f, d, false, null, HerTokTheme.resolve(target != null ? target : HerTokConfig.getAppContext()).primaryAccent);
            }
        }
        CatOverlayView ov = sActiveView.get();
        if (ov != null) ov.ensureLooping();
    }

    public static void banishAll(Activity act) {
        synchronized (CATS) {
            CATS.clear();
            SPARKS.clear();
        }
        HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ENABLED, false);
        Activity target = act != null ? act : sActiveAct.get();
        if (target != null) removeFromActivity(target);
    }

    private static ViewGroup findOverlayHost(Activity act) {
        if (act == null || act.getWindow() == null) return null;
        View decor = act.getWindow().getDecorView();
        if (decor instanceof FrameLayout) return (FrameLayout) decor;
        View content = act.findViewById(android.R.id.content);
        return content instanceof ViewGroup ? (ViewGroup) content : null;
    }

    private static void removeFromActivity(Activity act) {
        ViewGroup host = findOverlayHost(act);
        if (host == null) return;
        View old = host.findViewById(VIEW_ID_CATS_OVERLAY);
        if (old != null) {
            if (old instanceof CatOverlayView) ((CatOverlayView) old).setRunning(false);
            host.removeView(old);
        }
    }

    private static void attachOrUpdate(Activity act) {
        if (act == null || act.isFinishing() || HerGlassEngine.isLiveActivityName(act.getClass().getName())) return;
        ViewGroup host = findOverlayHost(act);
        if (host == null) return;
        View existing = host.findViewById(VIEW_ID_CATS_OVERLAY);
        CatOverlayView ov;
        if (existing instanceof CatOverlayView) {
            ov = (CatOverlayView) existing;
        } else {
            if (existing != null) host.removeView(existing);
            ov = new CatOverlayView(act);
            ov.setId(VIEW_ID_CATS_OVERLAY);
            float d = act.getResources().getDisplayMetrics().density;
            ov.setElevation(26f * d);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            host.addView(ov, lp);
        }
        ov.bindActivity(act);
        sActiveView = new WeakReference<>(ov);
        ensureCatPopulation(ov);
        ov.setRunning(true);
        ov.bringToFront();
    }

    private static float resolveBaseRadius(Context ctx) {
        float d = ctx.getResources().getDisplayMetrics().density;
        int sz = HerTokConfig.getCatsSize();
        if (sz == 0) return 22f * d;
        if (sz == 2) return 36f * d;
        return 28f * d;
    }

    private static void ensureCatPopulation(CatOverlayView ov) {
        int want = HerTokConfig.getCatsCount();
        spawnToCount(ov, want);
    }

    private static void spawnToCount(CatOverlayView ov, int want) {
        Context ctx = ov.getContext();
        float d = ctx.getResources().getDisplayMetrics().density;
        float baseR = resolveBaseRadius(ctx);
        int w = ov.getWidth() > 0 ? ov.getWidth() : ctx.getResources().getDisplayMetrics().widthPixels;
        int h = ov.getHeight() > 0 ? ov.getHeight() : ctx.getResources().getDisplayMetrics().heightPixels;
        synchronized (CATS) {
            for (CatBody c : CATS) {
                c.radius = baseR * (0.94f + (c.coat % 3) * 0.05f);
            }
            while (CATS.size() > want) {
                CATS.remove(CATS.size() - 1);
            }
            while (CATS.size() < want) {
                CatBody c = new CatBody();
                int idx = CATS.size();
                c.coat = idx % 5;
                c.radius = baseR * (0.94f + (idx % 3) * 0.05f);
                c.x = c.radius + (w - 2f * c.radius) * (0.15f + 0.70f * RNG.nextFloat());
                c.y = Math.max(c.radius + 80f * d, h * (0.18f + 0.14f * (idx % 3)));
                c.vx = (RNG.nextFloat() * 2f - 1f) * 340f * d;
                c.vy = -(120f + RNG.nextFloat() * 220f) * d;
                c.omega = (RNG.nextFloat() * 2f - 1f) * 2.5f;
                c.facing = c.vx >= 0 ? 1 : -1;
                c.tailPhase = RNG.nextFloat() * TAU;
                c.blinkTimer = 1.2f + RNG.nextFloat() * 2.5f;
                c.aiTimer = 0.8f + RNG.nextFloat() * 2.2f;
                CATS.add(c);
            }
        }
    }

    private static void emitSpark(float x, float y, float d, boolean withWord, String word, int color) {
        PurrSpark s = new PurrSpark();
        s.x = x;
        s.y = y;
        s.vx = (RNG.nextFloat() * 2f - 1f) * 45f * d;
        s.vy = -(75f + RNG.nextFloat() * 55f) * d;
        s.life = 0f;
        s.maxLife = withWord ? 1.05f : 0.78f;
        s.isWord = withWord;
        s.text = word;
        s.color = color;
        synchronized (SPARKS) {
            if (SPARKS.size() > 28) SPARKS.remove(0);
            SPARKS.add(s);
        }
    }

    private static final class CatOverlayView extends View implements Runnable {
        private WeakReference<Activity> hostAct = new WeakReference<>(null);
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint earInnerP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint detailP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleTextP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path workPath = new Path();
        private final RectF workRect = new RectF();

        private boolean running = false;
        private VelocityTracker vt;
        private CatBody grabbedCat = null;
        private float downX, downY, grabOffsetX, grabOffsetY, prevGrabX, totalMove;
        private long downMs;
        private float d = 3f;
        private int accentCol = 0xFF7B61FF;
        private int accentSoftCol = 0xFFEADDFF;
        private int onAccentCol = Color.WHITE;
        private long lastThemeMs = 0L;

        CatOverlayView(Context ctx) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            fillP.setStyle(Paint.Style.FILL);
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeCap(Paint.Cap.ROUND);
            strokeP.setStrokeJoin(Paint.Join.ROUND);
            earInnerP.setStyle(Paint.Style.FILL);
            earInnerP.setColor(0xFFFFA8BD);
            detailP.setStyle(Paint.Style.FILL);
            shadowP.setStyle(Paint.Style.FILL);
            shadowP.setColor(0x30000000);
            sparkP.setStyle(Paint.Style.FILL);
            bubbleP.setStyle(Paint.Style.FILL);
            bubbleTextP.setTextSize(11.5f * d);
            bubbleTextP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            bubbleTextP.setTextAlign(Paint.Align.CENTER);
        }

        void bindActivity(Activity act) {
            this.hostAct = new WeakReference<>(act);
            refreshThemeColors();
        }

        private void refreshThemeColors() {
            long now = SystemClock.uptimeMillis();
            if (now - lastThemeMs < 900L) return;
            lastThemeMs = now;
            try {
                Activity a = hostAct.get();
                HerTokTheme t = HerTokTheme.resolve(a != null ? a : getContext());
                accentCol = t.primaryAccent;
                accentSoftCol = t.primaryContainer;
                onAccentCol = t.onPrimaryAccent;
            } catch (Throwable ignored) {
            }
        }

        void setRunning(boolean run) {
            if (this.running == run) return;
            this.running = run;
            removeCallbacks(this);
            if (run) {
                sLastStepNs = System.nanoTime();
                postOnAnimation(this);
            }
        }

        void ensureLooping() {
            if (!running) {
                setRunning(true);
            }
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (HerTokConfig.isCatsEnabled()) {
                setRunning(true);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            setRunning(false);
            if (vt != null) {
                vt.recycle();
                vt = null;
            }
            grabbedCat = null;
            super.onDetachedFromWindow();
        }

        @Override
        public void run() {
            if (!running || !HerTokConfig.isCatsEnabled()) {
                running = false;
                return;
            }
            long nowNs = System.nanoTime();
            float dt = (sLastStepNs == 0L) ? 0.016f : (nowNs - sLastStepNs) / 1_000_000_000f;
            sLastStepNs = nowNs;
            if (dt > 0.035f) dt = 0.035f;
            if (dt < 0.001f) dt = 0.001f;

            refreshThemeColors();
            stepPhysics(dt, nowNs / 1_000_000_000f);
            invalidate();
            postOnAnimation(this);
        }

        private float resolveFloorY(int h) {
            Activity act = hostAct.get();
            int dockTop = HerNavStyler.getActiveDockTopFromBottomPx(act);
            float floorFromBot;
            if (dockTop > 0) {
                boolean hasSeek = HerTokConfig.isAlwaysSeekbar() || HerTokConfig.isWavySeek();
                floorFromBot = dockTop + (hasSeek ? 24f * d : 6f * d);
            } else if (act != null && act.getClass().getName().contains("HerTokStudioActivity")) {
                floorFromBot = 14f * d;
            } else {
                floorFromBot = 46f * d;
            }
            return Math.max(h * 0.35f, h - floorFromBot);
        }

        private float resolveCeilingY() {
            int resId = getResources().getIdentifier("status_bar_height", "dimen", "android");
            int sb = resId > 0 ? getResources().getDimensionPixelSize(resId) : Math.round(28f * d);
            return sb + 4f * d;
        }

        private void stepPhysics(float dt, float nowSec) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float baseR = resolveBaseRadius(getContext());
            boolean zeroG = HerTokConfig.isCatsZeroG();
            float g = zeroG ? (190f * d) : (1520f * d);
            float floorY = resolveFloorY(h);
            float ceilY = resolveCeilingY();
            float rest = zeroG ? 0.82f : 0.56f;

            synchronized (CATS) {
                int n = CATS.size();
                for (int i = 0; i < n; i++) {
                    CatBody c = CATS.get(i);
                    float targetR = baseR * (0.94f + (c.coat % 3) * 0.05f);
                    c.radius += (targetR - c.radius) * Math.min(1f, dt * 8f);
                    c.tailPhase += dt * (c.dragged ? 9.5f : (Math.abs(c.vx) > 25f * d ? 7.2f : 3.1f));
                    c.blinkTimer -= dt;
                    if (c.blinkTimer <= 0f) {
                        c.blinkUntilSec = nowSec + 0.14f;
                        c.blinkTimer = 2.0f + RNG.nextFloat() * 3.8f;
                    }
                    c.sqX += (1f - c.sqX) * Math.min(1f, dt * 11f);
                    c.sqY += (1f - c.sqY) * Math.min(1f, dt * 11f);

                    if (c.dragged) {
                        c.grounded = false;
                        continue;
                    }

                    c.vy += g * dt;
                    if (zeroG) {
                        c.vy += (float) Math.sin(nowSec * 1.9f + i * 1.3f) * 38f * d * dt;
                    }

                    // Air drag
                    float drag = zeroG ? 0.996f : 0.992f;
                    c.vx *= (float) Math.pow(drag, dt * 60f);
                    c.vy *= (float) Math.pow(drag, dt * 60f);

                    if (c.grounded && !zeroG) {
                        c.aiTimer -= dt;
                        if (c.aiTimer <= 0f) {
                            int mode = RNG.nextInt(3);
                            if (mode == 0) {
                                c.walkTargetSpeed = 0f;
                                c.aiTimer = 1.6f + RNG.nextFloat() * 2.5f;
                            } else {
                                float dir = (c.x < c.radius * 3f) ? 1f : ((c.x > w - c.radius * 3f) ? -1f : (RNG.nextBoolean() ? 1f : -1f));
                                c.walkTargetSpeed = dir * (48f + RNG.nextFloat() * 44f) * d;
                                c.facing = dir >= 0 ? 1 : -1;
                                c.aiTimer = 1.4f + RNG.nextFloat() * 2.2f;
                            }
                        }
                        if (Math.abs(c.walkTargetSpeed) > 1f) {
                            c.vx += (c.walkTargetSpeed - c.vx) * Math.min(1f, dt * 5f);
                            c.walkPhase += dt * 10f;
                        } else {
                            c.vx *= (float) Math.pow(0.84f, dt * 60f);
                        }
                        c.angle *= (float) Math.pow(0.75f, dt * 60f);
                        c.omega *= 0.7f;
                    } else {
                        c.angle += c.omega * dt;
                        while (c.angle > 180f) c.angle -= 360f;
                        while (c.angle < -180f) c.angle += 360f;
                        c.omega *= (float) Math.pow(0.97f, dt * 60f);
                    }

                    c.x += c.vx * dt;
                    c.y += c.vy * dt;

                    if (Math.abs(c.vx) > 20f * d) {
                        c.facing = c.vx > 0 ? 1 : -1;
                    }

                    // Wall bounces
                    if (c.x - c.radius < 2f * d) {
                        c.x = c.radius + 2f * d;
                        c.vx = Math.abs(c.vx) * 0.72f;
                        c.facing = 1;
                        c.walkTargetSpeed = Math.abs(c.walkTargetSpeed);
                        if (Math.abs(c.vx) > 120f * d) {
                            c.sqX = 0.80f;
                            c.sqY = 1.20f;
                            c.omega = -c.vy / Math.max(20f, c.radius) * 0.35f;
                        }
                    } else if (c.x + c.radius > w - 2f * d) {
                        c.x = w - c.radius - 2f * d;
                        c.vx = -Math.abs(c.vx) * 0.72f;
                        c.facing = -1;
                        c.walkTargetSpeed = -Math.abs(c.walkTargetSpeed);
                        if (Math.abs(c.vx) > 120f * d) {
                            c.sqX = 0.80f;
                            c.sqY = 1.20f;
                            c.omega = c.vy / Math.max(20f, c.radius) * 0.35f;
                        }
                    }

                    // Ceiling bounce
                    if (c.y - c.radius < ceilY) {
                        c.y = ceilY + c.radius;
                        c.vy = Math.abs(c.vy) * 0.65f;
                        c.sqX = 1.20f;
                        c.sqY = 0.80f;
                    }

                    // Floor bounce
                    float maxBottom = floorY - c.radius;
                    if (c.y >= maxBottom) {
                        c.y = maxBottom;
                        if (c.vy > 190f * d) {
                            c.vy = -c.vy * rest;
                            c.sqX = 1.26f;
                            c.sqY = 0.74f;
                            c.grounded = false;
                            c.omega += (c.vx / Math.max(30f, c.radius)) * 8f;
                        } else {
                            c.vy = 0f;
                            c.grounded = true;
                        }
                    } else {
                        c.grounded = false;
                    }
                }

                // Pairwise elastic cat collisions
                for (int i = 0; i < n; i++) {
                    CatBody a = CATS.get(i);
                    for (int j = i + 1; j < n; j++) {
                        CatBody b = CATS.get(j);
                        float dx = b.x - a.x;
                        float dy = b.y - a.y;
                        float minDist = (a.radius + b.radius) * 0.94f;
                        float d2 = dx * dx + dy * dy;
                        if (d2 >= minDist * minDist) continue;
                        float dist = (float) Math.sqrt(Math.max(1e-3f, d2));
                        float nx = dx / dist;
                        float ny = dy / dist;
                        float overlap = minDist - dist;

                        if (!a.dragged && !b.dragged) {
                            a.x -= nx * overlap * 0.5f;
                            a.y -= ny * overlap * 0.5f;
                            b.x += nx * overlap * 0.5f;
                            b.y += ny * overlap * 0.5f;
                        } else if (a.dragged && !b.dragged) {
                            b.x += nx * overlap;
                            b.y += ny * overlap;
                        } else if (!a.dragged && b.dragged) {
                            a.x -= nx * overlap;
                            a.y -= ny * overlap;
                        }

                        float rvx = b.vx - a.vx;
                        float rvy = b.vy - a.vy;
                        float velAlongNormal = rvx * nx + rvy * ny;
                        if (velAlongNormal < 0f) {
                            float impulse = -(1f + 0.68f) * velAlongNormal * 0.5f;
                            if (!a.dragged) {
                                a.vx -= impulse * nx;
                                a.vy -= impulse * ny;
                            }
                            if (!b.dragged) {
                                b.vx += impulse * nx;
                                b.vy += impulse * ny;
                            }
                            if (Math.abs(velAlongNormal) > 220f * d) {
                                a.sqX = 1.16f; a.sqY = 0.84f;
                                b.sqX = 1.16f; b.sqY = 0.84f;
                                a.omega += (RNG.nextFloat() - 0.5f) * 180f;
                                b.omega += (RNG.nextFloat() - 0.5f) * 180f;
                                emitSpark((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f - baseR * 0.5f, d, false, null, accentCol);
                            }
                        }
                    }
                }
            }

            synchronized (SPARKS) {
                Iterator<PurrSpark> it = SPARKS.iterator();
                while (it.hasNext()) {
                    PurrSpark s = it.next();
                    s.life += dt;
                    if (s.life >= s.maxLife) {
                        it.remove();
                        continue;
                    }
                    s.x += s.vx * dt;
                    s.y += s.vy * dt;
                    s.vy *= 0.96f;
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (!HerTokConfig.isCatsEnabled()) return false;
            int action = ev.getActionMasked();
            float ex = ev.getX();
            float ey = ev.getY();

            if (action == MotionEvent.ACTION_DOWN) {
                CatBody hit = findCatAt(ex, ey);
                if (hit == null) {
                    return false;
                }
                grabbedCat = hit;
                hit.dragged = true;
                hit.grounded = false;
                hit.vx = 0f;
                hit.vy = 0f;
                hit.omega = 0f;
                hit.sqX = 1.12f;
                hit.sqY = 0.90f;
                downX = ex;
                downY = ey;
                prevGrabX = ex;
                grabOffsetX = hit.x - ex;
                grabOffsetY = hit.y - ey;
                totalMove = 0f;
                downMs = SystemClock.uptimeMillis();
                if (vt == null) vt = VelocityTracker.obtain();
                else vt.clear();
                vt.addMovement(ev);
                // Bring grabbed cat to front
                synchronized (CATS) {
                    CATS.remove(hit);
                    CATS.add(hit);
                }
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
                HerMotion.hapticTick(this);
                return true;
            }

            if (grabbedCat == null) return false;

            if (action == MotionEvent.ACTION_MOVE) {
                if (vt != null) vt.addMovement(ev);
                float dx = ex - prevGrabX;
                prevGrabX = ex;
                totalMove += (float) Math.hypot(ex - downX, ey - downY) * 0.25f;
                float nx = Math.max(grabbedCat.radius, Math.min(getWidth() - grabbedCat.radius, ex + grabOffsetX));
                float ny = Math.max(grabbedCat.radius + 12f * d, Math.min(getHeight() - grabbedCat.radius, ey + grabOffsetY));
                grabbedCat.x = nx;
                grabbedCat.y = ny;
                grabbedCat.angle = Math.max(-28f, Math.min(28f, dx * 0.6f));
                if (Math.abs(dx) > 1.5f * d) grabbedCat.facing = dx > 0 ? 1 : -1;
                return true;
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                CatBody released = grabbedCat;
                grabbedCat = null;
                released.dragged = false;
                long heldMs = SystemClock.uptimeMillis() - downMs;
                float moveDist = (float) Math.hypot(ex - downX, ey - downY);

                float vx = 0f, vy = 0f;
                if (vt != null) {
                    vt.addMovement(ev);
                    vt.computeCurrentVelocity(1000, 3800f * d);
                    vx = vt.getXVelocity();
                    vy = vt.getYVelocity();
                    vt.recycle();
                    vt = null;
                }

                float nowSec = SystemClock.uptimeMillis() / 1000f;
                if (moveDist < 12f * d && heldMs < 260L) {
                    // Pet / tap: playful purr jump + hearts!
                    released.vy = -(460f + RNG.nextFloat() * 140f) * d;
                    released.vx = (RNG.nextFloat() * 2f - 1f) * 140f * d;
                    released.sqX = 0.84f;
                    released.sqY = 1.18f;
                    released.happyUntilSec = nowSec + 1.6f;
                    String word = PURR_WORDS[RNG.nextInt(PURR_WORDS.length)];
                    emitSpark(released.x, released.y - released.radius * 1.15f, d, true, word, accentCol);
                    emitSpark(released.x - 10f * d, released.y - released.radius * 0.9f, d, false, null, accentCol);
                    emitSpark(released.x + 10f * d, released.y - released.radius * 0.9f, d, false, null, accentCol);
                } else {
                    released.vx = vx;
                    released.vy = vy;
                    released.omega = Math.max(-360f, Math.min(360f, (vx / Math.max(40f, released.radius)) * 12f));
                }
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(false);
                return true;
            }
            return false;
        }

        private CatBody findCatAt(float x, float y) {
            synchronized (CATS) {
                for (int i = CATS.size() - 1; i >= 0; i--) {
                    CatBody c = CATS.get(i);
                    float hitR = c.radius * 1.42f;
                    float dx = x - c.x;
                    float dy = y - c.y;
                    if (dx * dx + dy * dy <= hitR * hitR) {
                        return c;
                    }
                }
            }
            return null;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float nowSec = SystemClock.uptimeMillis() / 1000f;
            float floorY = resolveFloorY(getHeight());

            synchronized (CATS) {
                for (int i = 0; i < CATS.size(); i++) {
                    drawCat(canvas, CATS.get(i), floorY, nowSec);
                }
            }
            synchronized (SPARKS) {
                for (int i = 0; i < SPARKS.size(); i++) {
                    drawSpark(canvas, SPARKS.get(i));
                }
            }
        }

        private void drawCat(Canvas c, CatBody cat, float floorY, float nowSec) {
            float r = cat.radius;
            // Ground shadow
            float distFloor = Math.max(0f, floorY - (cat.y + r));
            if (distFloor < r * 4f) {
                float sFactor = 1f - distFloor / (r * 4f);
                shadowP.setAlpha(Math.round(58 * sFactor));
                float sw = r * (0.85f + 0.15f * sFactor);
                workRect.set(cat.x - sw, floorY - 3.5f * d, cat.x + sw, floorY + 2.5f * d);
                c.drawOval(workRect, shadowP);
            }

            c.save();
            c.translate(cat.x, cat.y);
            c.rotate(cat.angle);
            c.scale(cat.sqX, cat.sqY);

            int furMain;
            int furPatch;
            int earOuter;
            int outline = 0xD0241E2C;
            switch (cat.coat) {
                case 1: // Ginger
                    furMain = 0xFFFFB266;
                    furPatch = 0xFFE57A25;
                    earOuter = 0xFFE88635;
                    break;
                case 2: // Tuxedo
                    furMain = 0xFF2D313B;
                    furPatch = 0xFFF7F7FA;
                    earOuter = 0xFF23262E;
                    outline = 0xCC111318;
                    break;
                case 3: // Calico
                    furMain = 0xFFFFF6EA;
                    furPatch = 0xFFE98A42;
                    earOuter = 0xFF3E3538;
                    break;
                case 4: // Material You Monet Cat
                    furMain = accentSoftCol;
                    furPatch = accentCol;
                    earOuter = accentCol;
                    break;
                case 0: // Snow / Cream
                default:
                    furMain = 0xFFFFFBF4;
                    furPatch = 0xFFE9E2F5;
                    earOuter = 0xFFF0E6DC;
                    break;
            }

            // 1) Animated wagging tail behind body
            float wag = (float) Math.sin(cat.tailPhase) * r * 0.28f;
            float tailSide = -cat.facing;
            strokeP.setColor(outline);
            strokeP.setStrokeWidth(r * 0.30f);
            workPath.rewind();
            workPath.moveTo(tailSide * r * 0.55f, r * 0.35f);
            workPath.cubicTo(
                    tailSide * r * 1.15f, r * 0.25f + wag,
                    tailSide * r * 1.28f, -r * 0.45f + wag * 0.8f,
                    tailSide * r * 0.95f, -r * 0.72f + wag);
            c.drawPath(workPath, strokeP);
            strokeP.setColor(cat.coat == 2 ? furMain : (cat.coat == 3 ? 0xFFE98A42 : furMain));
            strokeP.setStrokeWidth(r * 0.21f);
            c.drawPath(workPath, strokeP);

            // 2) Ears (behind head)
            drawEar(c, -1, r, earOuter, outline);
            drawEar(c, 1, r, earOuter, outline);

            // 3) Chubby body / head oval
            workRect.set(-r * 0.94f, -r * 0.86f, r * 0.94f, r * 0.88f);
            fillP.setColor(furMain);
            c.drawOval(workRect, fillP);

            // Coat pattern markings clipped conceptually to oval proportions
            if (cat.coat == 2) {
                // Tuxedo white bib & cheeks
                fillP.setColor(furPatch);
                workRect.set(-r * 0.46f, r * 0.14f, r * 0.46f, r * 0.84f);
                c.drawOval(workRect, fillP);
            } else if (cat.coat == 1 || cat.coat == 3 || cat.coat == 4) {
                fillP.setColor(furPatch);
                // Forehead cute stripes / patch
                if (cat.coat == 3) {
                    workRect.set(-r * 0.74f, -r * 0.68f, -r * 0.12f, -r * 0.08f);
                    c.drawOval(workRect, fillP);
                    fillP.setColor(0xFF43393D);
                    workRect.set(r * 0.14f, -r * 0.72f, r * 0.68f, -r * 0.24f);
                    c.drawOval(workRect, fillP);
                } else {
                    strokeP.setColor(furPatch);
                    strokeP.setStrokeWidth(r * 0.09f);
                    c.drawLine(0f, -r * 0.74f, 0f, -r * 0.48f, strokeP);
                    c.drawLine(-r * 0.20f, -r * 0.70f, -r * 0.15f, -r * 0.49f, strokeP);
                    c.drawLine(r * 0.20f, -r * 0.70f, r * 0.15f, -r * 0.49f, strokeP);
                }
            }

            // Crisp soft outline around body
            workRect.set(-r * 0.94f, -r * 0.86f, r * 0.94f, r * 0.88f);
            strokeP.setColor(outline);
            strokeP.setStrokeWidth(Math.max(1.4f, r * 0.075f));
            c.drawOval(workRect, strokeP);

            // 4) Material You collar + tiny golden/accent bell
            strokeP.setColor(accentCol);
            strokeP.setStrokeWidth(r * 0.13f);
            c.drawLine(-r * 0.42f, r * 0.56f, r * 0.42f, r * 0.56f, strokeP);
            fillP.setColor(0xFFFFD666);
            c.drawCircle(0f, r * 0.64f, r * 0.13f, fillP);
            strokeP.setColor(outline);
            strokeP.setStrokeWidth(r * 0.045f);
            c.drawCircle(0f, r * 0.64f, r * 0.13f, strokeP);

            // 5) Paws (walking/dangling animation!)
            float pawBobL = cat.grounded ? (float) Math.sin(cat.walkPhase) * r * 0.10f : (float) Math.sin(cat.tailPhase) * r * 0.08f;
            float pawBobR = -pawBobL;
            drawPaw(c, -r * 0.40f, r * 0.78f + pawBobL, r, furMain, furPatch, cat.coat == 2, outline);
            drawPaw(c, r * 0.40f, r * 0.78f + pawBobR, r, furMain, furPatch, cat.coat == 2, outline);

            // 6) Face: eyes, rosy cheeks, nose, :3 mouth, whiskers
            float lookX = cat.dragged ? 0f : cat.facing * r * 0.06f;
            boolean happy = nowSec < cat.happyUntilSec;
            boolean blinking = nowSec < cat.blinkUntilSec;
            boolean fastFly = !cat.grounded && (cat.vx * cat.vx + cat.vy * cat.vy) > (850f * d) * (850f * d);
            int eyeDark = (cat.coat == 2) ? 0xFFFFE066 : 0xFF221C29;

            // Blush cheeks
            fillP.setColor(0x55FF6B93);
            c.drawOval(new RectF(-r * 0.58f + lookX, r * 0.02f, -r * 0.30f + lookX, r * 0.19f), fillP);
            c.drawOval(new RectF(r * 0.30f + lookX, r * 0.02f, r * 0.58f + lookX, r * 0.19f), fillP);

            float eyeY = -r * 0.10f;
            float eyeDx = r * 0.34f;
            if (happy) {
                // Happy ^ ^ arcs
                strokeP.setColor(eyeDark);
                strokeP.setStrokeWidth(Math.max(1.8f, r * 0.085f));
                for (int s : new int[]{-1, 1}) {
                    float ex = s * eyeDx + lookX;
                    workPath.rewind();
                    workPath.moveTo(ex - r * 0.13f, eyeY + r * 0.04f);
                    workPath.quadTo(ex, eyeY - r * 0.14f, ex + r * 0.13f, eyeY + r * 0.04f);
                    c.drawPath(workPath, strokeP);
                }
            } else if (blinking) {
                strokeP.setColor(eyeDark);
                strokeP.setStrokeWidth(Math.max(1.8f, r * 0.085f));
                c.drawLine(-eyeDx - r * 0.11f + lookX, eyeY, -eyeDx + r * 0.11f + lookX, eyeY, strokeP);
                c.drawLine(eyeDx - r * 0.11f + lookX, eyeY, eyeDx + r * 0.11f + lookX, eyeY, strokeP);
            } else {
                float eyeR = fastFly ? r * 0.16f : r * 0.135f;
                for (int s : new int[]{-1, 1}) {
                    float ex = s * eyeDx + lookX;
                    fillP.setColor(eyeDark);
                    c.drawCircle(ex, eyeY, eyeR, fillP);
                    fillP.setColor(Color.WHITE);
                    c.drawCircle(ex - eyeR * 0.32f, eyeY - eyeR * 0.32f, eyeR * 0.38f, fillP);
                    if (cat.coat == 2) {
                        fillP.setColor(0xFF151820);
                        c.drawCircle(ex + eyeR * 0.08f, eyeY + eyeR * 0.06f, eyeR * 0.54f, fillP);
                        fillP.setColor(Color.WHITE);
                        c.drawCircle(ex - eyeR * 0.25f, eyeY - eyeR * 0.28f, eyeR * 0.32f, fillP);
                    }
                }
            }

            // Cute pink nose & :3 mouth
            float noseY = r * 0.09f;
            fillP.setColor(0xFFFF7A9A);
            workPath.rewind();
            workPath.moveTo(lookX - r * 0.08f, noseY - r * 0.04f);
            workPath.lineTo(lookX + r * 0.08f, noseY - r * 0.04f);
            workPath.lineTo(lookX, noseY + r * 0.06f);
            workPath.close();
            c.drawPath(workPath, fillP);

            strokeP.setColor(cat.coat == 2 ? 0xFF3A3038 : outline);
            strokeP.setStrokeWidth(Math.max(1.3f, r * 0.055f));
            workPath.rewind();
            workPath.moveTo(lookX - r * 0.13f, noseY + r * 0.13f);
            workPath.quadTo(lookX - r * 0.06f, noseY + r * 0.21f, lookX, noseY + r * 0.11f);
            workPath.quadTo(lookX + r * 0.06f, noseY + r * 0.21f, lookX + r * 0.13f, noseY + r * 0.13f);
            c.drawPath(workPath, strokeP);

            // Whiskers
            strokeP.setColor((outline & 0x00FFFFFF) | 0x88000000);
            strokeP.setStrokeWidth(Math.max(1.1f, r * 0.045f));
            for (int s : new int[]{-1, 1}) {
                float wx0 = lookX + s * r * 0.45f;
                float wx1 = lookX + s * r * 0.92f;
                c.drawLine(wx0, r * 0.05f, wx1, -r * 0.02f, strokeP);
                c.drawLine(wx0, r * 0.16f, wx1, r * 0.19f, strokeP);
            }

            c.restore();
        }

        private void drawEar(Canvas c, int side, float r, int outerCol, int outlineCol) {
            workPath.rewind();
            workPath.moveTo(side * r * 0.28f, -r * 0.76f);
            workPath.lineTo(side * r * 0.80f, -r * 1.16f);
            workPath.lineTo(side * r * 0.84f, -r * 0.42f);
            workPath.close();
            fillP.setColor(outerCol);
            c.drawPath(workPath, fillP);
            strokeP.setColor(outlineCol);
            strokeP.setStrokeWidth(Math.max(1.3f, r * 0.07f));
            c.drawPath(workPath, strokeP);

            workPath.rewind();
            workPath.moveTo(side * r * 0.42f, -r * 0.72f);
            workPath.lineTo(side * r * 0.74f, -r * 0.98f);
            workPath.lineTo(side * r * 0.75f, -r * 0.54f);
            workPath.close();
            c.drawPath(workPath, earInnerP);
        }

        private void drawPaw(Canvas c, float px, float py, float r, int furMain, int furPatch, boolean tuxedo, int outlineCol) {
            float pw = r * 0.22f;
            float ph = r * 0.16f;
            workRect.set(px - pw, py - ph, px + pw, py + ph);
            fillP.setColor(tuxedo ? furPatch : furMain);
            c.drawOval(workRect, fillP);
            strokeP.setColor(outlineCol);
            strokeP.setStrokeWidth(Math.max(1.2f, r * 0.055f));
            c.drawOval(workRect, strokeP);
        }

        private void drawSpark(Canvas c, PurrSpark s) {
            float prog = Math.max(0f, Math.min(1f, s.life / s.maxLife));
            float alpha = prog < 0.2f ? (prog / 0.2f) : (1f - (prog - 0.2f) / 0.8f);
            int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
            if (a <= 4) return;

            if (s.isWord && s.text != null) {
                bubbleP.setColor((accentSoftCol & 0x00FFFFFF) | (Math.round(alpha * 235f) << 24));
                float tw = bubbleTextP.measureText(s.text);
                float padH = 9f * d;
                float bh = 22f * d;
                workRect.set(s.x - tw * 0.5f - padH, s.y - bh * 0.5f, s.x + tw * 0.5f + padH, s.y + bh * 0.5f);
                c.drawRoundRect(workRect, bh * 0.5f, bh * 0.5f, bubbleP);
                bubbleTextP.setColor((s.color & 0x00FFFFFF) | (a << 24));
                Paint.FontMetrics fm = bubbleTextP.getFontMetrics();
                float baseline = s.y - (fm.ascent + fm.descent) * 0.5f;
                c.drawText(s.text, s.x, baseline, bubbleTextP);
            } else {
                // Vector heart particle
                float hr = (6.5f + 2.5f * (1f - prog)) * d;
                sparkP.setColor((s.color & 0x00FFFFFF) | (a << 24));
                c.save();
                c.translate(s.x, s.y);
                workPath.rewind();
                workPath.moveTo(0f, hr * 0.65f);
                workPath.cubicTo(-hr * 1.15f, -hr * 0.05f, -hr * 0.72f, -hr * 1.05f, 0f, -hr * 0.32f);
                workPath.cubicTo(hr * 0.72f, -hr * 1.05f, hr * 1.15f, -hr * 0.05f, 0f, hr * 0.65f);
                workPath.close();
                c.drawPath(workPath, sparkP);
                c.restore();
            }
        }
    }
}
