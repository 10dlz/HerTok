/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

/**
 * Interactive 2D physics Her-Cats mascot overlay with device accelerometer shake & tilt reaction.
 * Renders the authentic chubby Her-Cat mascots (HerTok Music, HerMax H, HerGram, Rainbow)
 * that walk, hop, collide, purr when petted, fly when flung, and physically shake/bounce
 * when the phone is shaken.
 */
public final class HerCatPlayground {
    private static final int VIEW_ID_CATS_OVERLAY = 0x7F108899;
    private static final int SPRITE_COUNT = 4;
    private static final float TAU = (float) (Math.PI * 2.0);
    private static String pickPurrWord() {
        switch (RNG.nextInt(5)) {
            case 0: return HerLang.tr("мур", "purr");
            case 1: return HerLang.tr("мяу", "meow");
            case 2: return HerLang.tr("мур-мур", "purr~");
            case 3: return HerLang.tr("мяу!", "meow!");
            default: return HerLang.tr("люблю", "love");
        }
    }

    private static String pickShakeWord() {
        switch (RNG.nextInt(4)) {
            case 0: return HerLang.tr("брр!", "brr!");
            case 1: return HerLang.tr("мяу!", "meow!");
            case 2: return HerLang.tr("уии!", "whee!");
            default: return HerLang.tr("бух!", "boing!");
        }
    }

    private static String pickTrickWord() {
        switch (RNG.nextInt(4)) {
            case 0: return HerLang.tr("финт!", "spin!");
            case 1: return HerLang.tr("вау!", "wow!");
            case 2: return HerLang.tr("сальто!", "flip!");
            default: return HerLang.tr("топ!", "nice!");
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Random RNG = new Random();
    private static final List<CatBody> CATS = new ArrayList<>();
    private static final List<PurrSpark> SPARKS = new ArrayList<>();
    private static final List<FishTreat> TREATS = new ArrayList<>();

    private static volatile WeakReference<Activity> sActiveAct = new WeakReference<>(null);
    private static volatile WeakReference<CatOverlayView> sActiveView = new WeakReference<>(null);
    private static volatile long sLastStepNs = 0L;
    private static volatile Bitmap[] sCatSprites;
    private static volatile boolean sSpritesLoaded = false;

    private static final class CatBody {
        float x, y;
        float vx, vy;
        float radius;
        float angle;
        float omega;
        float sqX = 1f, sqY = 1f;
        int coat;
        int facing = 1;
        float smoothFacing = 1f;
        boolean dragged = false;
        boolean grounded = false;
        float walkTargetSpeed = 0f;
        float aiTimer = 1.5f;
        float walkPhase = 0f;
        float tailPhase = 0f;
        float blinkTimer = 2.4f;
        float happyUntilSec = 0f;
        float shakeUntilSec = 0f;
        float idleStillSec = 0f;
        float sleepSparkTimer = 0f;
    }

    private static final class FishTreat {
        float x, y;
        float vx, vy;
        float angle;
        float omega;
        float radius;
        boolean grounded;
        int tint;
        float lifeSec;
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

    public static Bitmap getMascotPreviewBitmap(Context ctx, int index) {
        ensureSpritesLoaded(ctx);
        Bitmap[] arr = sCatSprites;
        if (arr == null || arr.length == 0) return null;
        int idx = Math.abs(index) % arr.length;
        return arr[idx];
    }

    private static void ensureSpritesLoaded(Context ctx) {
        if (sSpritesLoaded || ctx == null) return;
        synchronized (HerCatPlayground.class) {
            if (sSpritesLoaded) return;
            Bitmap[] loaded = new Bitmap[SPRITE_COUNT];
            int ok = 0;
            for (int i = 0; i < SPRITE_COUNT; i++) {
                InputStream is = null;
                try {
                    is = ctx.getAssets().open("hertok_cats/cat_" + i + ".webp");
                    Bitmap bmp = BitmapFactory.decodeStream(is);
                    if (bmp != null) {
                        loaded[i] = bmp;
                        ok++;
                    }
                } catch (Throwable ignored) {
                } finally {
                    if (is != null) {
                        try {
                            is.close();
                        } catch (Throwable ignored) {
                        }
                    }
                }
            }
            if (ok > 0) {
                Bitmap fallback = null;
                for (Bitmap b : loaded) {
                    if (b != null) {
                        fallback = b;
                        break;
                    }
                }
                for (int i = 0; i < SPRITE_COUNT; i++) {
                    if (loaded[i] == null) loaded[i] = fallback;
                }
                sCatSprites = loaded;
            }
            sSpritesLoaded = true;
        }
    }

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
                synchronized (CATS) {
                    CATS.clear();
                }
                synchronized (SPARKS) {
                    SPARKS.clear();
                }
                removeFromActivity(target);
            }
        });
    }

    public static int getActiveCatCount() {
        synchronized (CATS) {
            return CATS.size();
        }
    }

    public static void summonCats(Activity act, int addCount) {
        HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_UNLOCKED, true);
        HerTokConfig.setBoolean(HerTokConfig.KEY_CATS_ENABLED, true);
        Activity target = act != null ? act : (sActiveAct.get() != null ? sActiveAct.get() : HerTokProvider.getTopActivity());
        int curSize;
        synchronized (CATS) {
            curSize = CATS.size();
        }
        int want = Math.max(1, Math.min(8, curSize + Math.max(1, addCount)));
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
        int accent = HerTokTheme.resolve(target != null ? target : HerTokConfig.getAppContext()).primaryAccent;
        synchronized (CATS) {
            for (CatBody c : CATS) {
                c.vx = (RNG.nextFloat() * 2f - 1f) * 920f * d;
                c.vy = -(720f + RNG.nextFloat() * 620f) * d;
                c.omega = (RNG.nextFloat() * 2f - 1f) * 240f;
                c.grounded = false;
                c.idleStillSec = 0f;
                c.sqX = 1.22f;
                c.sqY = 0.80f;
                c.happyUntilSec = nowSec + 1.4f;
                c.shakeUntilSec = nowSec + 0.55f;
                String word = pickShakeWord();
                emitSpark(c.x, c.y - c.radius * 0.95f, d, true, word, accent);
                emitSpark(c.x, c.y - c.radius * 0.65f, d, false, null, accent);
            }
        }
        CatOverlayView ov = sActiveView.get();
        if (ov != null) ov.ensureLooping();
    }

    public static void dropFishTreat(Activity act) {
        if (!HerTokConfig.isCatsEnabled()) {
            summonCats(act, 2);
        }
        Activity target = act != null ? act : (sActiveAct.get() != null ? sActiveAct.get() : HerTokProvider.getTopActivity());
        float d = target != null ? target.getResources().getDisplayMetrics().density : 3f;
        int w = target != null ? target.getResources().getDisplayMetrics().widthPixels : 1080;
        int accent = HerTokTheme.resolve(target != null ? target : HerTokConfig.getAppContext()).primaryAccent;
        synchronized (TREATS) {
            while (TREATS.size() >= 4) TREATS.remove(0);
            FishTreat ft = new FishTreat();
            ft.radius = 16f * d;
            ft.x = w * (0.20f + 0.60f * RNG.nextFloat());
            ft.y = 140f * d;
            ft.vx = (RNG.nextFloat() * 2f - 1f) * 240f * d;
            ft.vy = 180f * d;
            ft.omega = (RNG.nextFloat() * 2f - 1f) * 180f;
            ft.tint = RNG.nextBoolean() ? accent : 0xFFFF6B8B;
            TREATS.add(ft);
        }
        CatOverlayView ov = sActiveView.get();
        if (ov != null) ov.ensureLooping();
    }

    public static void banishAll(Activity act) {
        synchronized (CATS) {
            CATS.clear();
        }
        synchronized (SPARKS) {
            SPARKS.clear();
        }
        synchronized (TREATS) {
            TREATS.clear();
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
        ensureSpritesLoaded(act);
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
        if (sz == 0) return 26f * d;
        if (sz == 2) return 42f * d;
        return 33f * d;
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
                c.radius = baseR * (0.95f + (c.coat % 3) * 0.04f);
            }
            while (CATS.size() > want) {
                CATS.remove(CATS.size() - 1);
            }
            while (CATS.size() < want) {
                CatBody c = new CatBody();
                int idx = CATS.size();
                c.coat = idx % SPRITE_COUNT;
                c.radius = baseR * (0.95f + (idx % 3) * 0.04f);
                c.x = c.radius + (w - 2f * c.radius) * (0.15f + 0.70f * RNG.nextFloat());
                c.y = Math.max(c.radius + 80f * d, h * (0.18f + 0.14f * (idx % 3)));
                c.vx = (RNG.nextFloat() * 2f - 1f) * 320f * d;
                c.vy = -(120f + RNG.nextFloat() * 200f) * d;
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
            if (SPARKS.size() > 30) SPARKS.remove(0);
            SPARKS.add(s);
        }
    }

    private static final class CatOverlayView extends View implements Runnable, SensorEventListener {
        private WeakReference<Activity> hostAct = new WeakReference<>(null);
        private final Paint bmpP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sparkP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bubbleTextP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path workPath = new Path();
        private final RectF workRect = new RectF();
        private final Rect srcRect = new Rect();

        private boolean running = false;
        private VelocityTracker vt;
        private CatBody grabbedCat = null;
        private float downX, downY, grabOffsetX, grabOffsetY, prevGrabX, totalMove;
        private long downMs;
        private float rubAccum = 0f;
        private int lastRubDir = 0;
        private long lastRubSparkMs = 0L;
        private long lastTapMs = 0L;
        private CatBody lastTapCat = null;
        private float d = 3f;
        private int accentCol = 0xFF7B61FF;
        private int accentSoftCol = 0xFFEADDFF;
        private long lastThemeMs = 0L;

        // Accelerometer tilt & shake state
        private SensorManager sensorMgr;
        private Sensor accelSensor;
        private boolean sensorRegistered = false;
        private boolean gravInit = false;
        private float gravX = 0f, gravY = 9.81f, gravZ = 0f;
        private volatile float tiltGravityX = 0f;
        private long lastShakeBurstMs = 0L;
        private long lastShakeHapticMs = 0L;

        CatOverlayView(Context ctx) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            ensureSpritesLoaded(ctx);
            fillP.setStyle(Paint.Style.FILL);
            strokeP.setStyle(Paint.Style.STROKE);
            strokeP.setStrokeCap(Paint.Cap.ROUND);
            strokeP.setStrokeJoin(Paint.Join.ROUND);
            shadowP.setStyle(Paint.Style.FILL);
            shadowP.setColor(0x36000000);
            sparkP.setStyle(Paint.Style.FILL);
            bubbleP.setStyle(Paint.Style.FILL);
            bubbleTextP.setTextSize(11.5f * d);
            bubbleTextP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            bubbleTextP.setTextAlign(Paint.Align.CENTER);
            try {
                Object sm = ctx.getSystemService(Context.SENSOR_SERVICE);
                if (sm instanceof SensorManager) {
                    sensorMgr = (SensorManager) sm;
                    accelSensor = sensorMgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
                }
            } catch (Throwable ignored) {
            }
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
            } catch (Throwable ignored) {
            }
        }

        private void updateSensorRegistration(boolean active) {
            if (sensorMgr == null || accelSensor == null) return;
            try {
                if (active && !sensorRegistered && isAttachedToWindow()) {
                    gravInit = false;
                    sensorRegistered = sensorMgr.registerListener(this, accelSensor, SensorManager.SENSOR_DELAY_GAME);
                } else if (!active && sensorRegistered) {
                    sensorMgr.unregisterListener(this);
                    sensorRegistered = false;
                    tiltGravityX = 0f;
                }
            } catch (Throwable ignored) {
                sensorRegistered = false;
            }
        }

        void setRunning(boolean run) {
            if (this.running == run) {
                updateSensorRegistration(run);
                return;
            }
            this.running = run;
            removeCallbacks(this);
            updateSensorRegistration(run);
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
                updateSensorRegistration(true);
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            setRunning(false);
            updateSensorRegistration(false);
            if (vt != null) {
                vt.recycle();
                vt = null;
            }
            grabbedCat = null;
            super.onDetachedFromWindow();
        }

        @Override
        public void onSensorChanged(SensorEvent event) {
            if (event == null || event.values == null || event.values.length < 3 || !running) return;
            if (!HerTokConfig.isCatsShakeEnabled()) {
                tiltGravityX = 0f;
                return;
            }
            float ax = event.values[0];
            float ay = event.values[1];
            float az = event.values[2];
            if (!gravInit) {
                gravX = ax;
                gravY = ay;
                gravZ = az;
                gravInit = true;
                return;
            }
            final float alpha = 0.82f;
            gravX = alpha * gravX + (1f - alpha) * ax;
            gravY = alpha * gravY + (1f - alpha) * ay;
            gravZ = alpha * gravZ + (1f - alpha) * az;

            // Gentle phone tilt slides/leans Her-Cats left or right
            float rawTilt = -gravX * 56f * d;
            if (Math.abs(gravX) < 1.1f) rawTilt = 0f;
            tiltGravityX = Math.max(-320f * d, Math.min(320f * d, rawTilt));

            // High-pass linear acceleration detects physical phone shake
            float lx = ax - gravX;
            float ly = ay - gravY;
            float lz = az - gravZ;
            float linMag = (float) Math.sqrt(lx * lx + ly * ly + lz * lz);
            if (linMag > 8.8f) {
                long nowMs = SystemClock.uptimeMillis();
                if (nowMs - lastShakeBurstMs >= 165L) {
                    lastShakeBurstMs = nowMs;
                    applyDeviceShakeImpulse(lx, ly, linMag, nowMs);
                }
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {}

        private void applyDeviceShakeImpulse(float lx, float ly, float linMag, long nowMs) {
            float nowSec = nowMs / 1000f;
            float strength = Math.min(2.4f, (linMag - 6.5f) / 7.5f);
            synchronized (CATS) {
                int n = CATS.size();
                for (int i = 0; i < n; i++) {
                    CatBody c = CATS.get(i);
                    if (c.dragged) continue;
                    c.vx += (-lx * 62f + (RNG.nextFloat() * 2f - 1f) * 260f * strength) * d;
                    float upKick = (240f + 340f * strength + RNG.nextFloat() * 190f) * d;
                    if (c.grounded || c.vy > -180f * d) {
                        c.vy -= upKick;
                    } else {
                        c.vy += (ly * 38f - 140f * strength) * d;
                    }
                    c.grounded = false;
                    c.omega += (RNG.nextFloat() * 2f - 1f) * (160f + 120f * strength);
                    c.sqX = 1.24f;
                    c.sqY = 0.78f;
                    c.shakeUntilSec = nowSec + 0.52f;
                    c.happyUntilSec = nowSec + 1.15f;
                    if (i == 0 || RNG.nextFloat() < 0.55f) {
                        boolean showWord = (i == RNG.nextInt(Math.max(1, n))) && linMag > 11.5f;
                        String word = showWord ? pickShakeWord() : null;
                        emitSpark(c.x, c.y - c.radius * 0.95f, d, showWord, word, accentCol);
                    }
                }
            }
            if (nowMs - lastShakeHapticMs > 360L) {
                lastShakeHapticMs = nowMs;
                HerMotion.hapticTick(this);
            }
        }

        @Override
        public void run() {
            if (!running || !HerTokConfig.isCatsEnabled()) {
                running = false;
                updateSensorRegistration(false);
                return;
            }
            long nowNs = System.nanoTime();
            float dt = (sLastStepNs == 0L) ? 0.016f : (nowNs - sLastStepNs) / 1_000_000_000f;
            sLastStepNs = nowNs;
            if (dt > 0.035f) dt = 0.035f;
            if (dt < 0.001f) dt = 0.001f;

            refreshThemeColors();
            stepPhysics(dt, SystemClock.uptimeMillis() / 1000f);
            invalidate();
            postOnAnimation(this);
        }

        private float resolveFloorY(int h) {
            Activity act = hostAct.get();
            int dockTop = HerNavStyler.getActiveDockTopFromBottomPx(act);
            float floorFromBot;
            if (dockTop > 0) {
                boolean hasSeek = HerTokConfig.isAlwaysSeekbar() || HerTokConfig.isWavySeek();
                floorFromBot = dockTop + (hasSeek ? 15f * d : 5f * d);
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
            float gx = tiltGravityX;
            float floorY = resolveFloorY(h);
            float ceilY = resolveCeilingY();
            float rest = zeroG ? 0.82f : 0.56f;

            // Update fish treats physics first
            FishTreat nearestTreat = null;
            synchronized (TREATS) {
                Iterator<FishTreat> tit = TREATS.iterator();
                while (tit.hasNext()) {
                    FishTreat ft = tit.next();
                    ft.lifeSec += dt;
                    if (ft.lifeSec > 28f) {
                        tit.remove();
                        continue;
                    }
                    ft.vx += gx * 0.5f * dt;
                    ft.vy += g * dt;
                    ft.vx *= (float) Math.pow(0.985f, dt * 60f);
                    ft.x += ft.vx * dt;
                    ft.y += ft.vy * dt;
                    ft.angle += ft.omega * dt;
                    if (ft.x - ft.radius < 6f * d) {
                        ft.x = 6f * d + ft.radius;
                        ft.vx = Math.abs(ft.vx) * 0.65f;
                    } else if (ft.x + ft.radius > w - 6f * d) {
                        ft.x = w - 6f * d - ft.radius;
                        ft.vx = -Math.abs(ft.vx) * 0.65f;
                    }
                    if (ft.y + ft.radius >= floorY) {
                        ft.y = floorY - ft.radius;
                        if (ft.vy > 140f * d) {
                            ft.vy = -ft.vy * 0.45f;
                            ft.omega = ft.vx * 0.35f;
                        } else {
                            ft.vy = 0f;
                            ft.omega *= 0.85f;
                            ft.vx *= 0.90f;
                            ft.grounded = true;
                        }
                    }
                    if (nearestTreat == null) nearestTreat = ft;
                }
            }

            synchronized (CATS) {
                int n = CATS.size();
                for (int i = 0; i < n; i++) {
                    CatBody c = CATS.get(i);
                    float targetR = baseR * (0.95f + (c.coat % 3) * 0.04f);
                    c.radius += (targetR - c.radius) * Math.min(1f, dt * 8f);
                    c.tailPhase += dt * (c.dragged ? 9.5f : (Math.abs(c.vx) > 25f * d ? 7.2f : 3.1f));
                    c.sqX += (1f - c.sqX) * Math.min(1f, dt * 11f);
                    c.sqY += (1f - c.sqY) * Math.min(1f, dt * 11f);
                    c.smoothFacing += ((float) c.facing - c.smoothFacing) * Math.min(1f, dt * 14f);

                    if (c.dragged) {
                        c.grounded = false;
                        c.idleStillSec = 0f;
                        continue;
                    }

                    c.vx += gx * dt;
                    c.vy += g * dt;
                    if (zeroG) {
                        c.vy += (float) Math.sin(nowSec * 1.9f + i * 1.3f) * 38f * d * dt;
                    }

                    float drag = zeroG ? 0.996f : 0.992f;
                    c.vx *= (float) Math.pow(drag, dt * 60f);
                    c.vy *= (float) Math.pow(drag, dt * 60f);

                    if (c.grounded && !zeroG) {
                        if (nearestTreat != null) {
                            float dxT = nearestTreat.x - c.x;
                            c.walkTargetSpeed = (dxT >= 0 ? 1f : -1f) * 145f * d;
                            c.facing = dxT >= 0 ? 1 : -1;
                            c.aiTimer = 0.25f;
                            c.idleStillSec = 0f;
                        } else {
                            c.aiTimer -= dt;
                            if (c.aiTimer <= 0f) {
                                int mode = RNG.nextInt(3);
                                if (mode == 0) {
                                    c.walkTargetSpeed = 0f;
                                    c.aiTimer = 1.6f + RNG.nextFloat() * 2.5f;
                                } else {
                                    float dir = (c.x < c.radius * 2.6f) ? 1f : ((c.x > w - c.radius * 2.6f) ? -1f : (RNG.nextBoolean() ? 1f : -1f));
                                    c.walkTargetSpeed = dir * (48f + RNG.nextFloat() * 48f) * d;
                                    c.facing = dir >= 0 ? 1 : -1;
                                    c.aiTimer = 1.4f + RNG.nextFloat() * 2.2f;
                                }
                            }
                        }
                        if (Math.abs(c.walkTargetSpeed) > 1f) {
                            c.vx += (c.walkTargetSpeed - c.vx) * Math.min(1f, dt * 5f);
                            c.walkPhase += dt * (nearestTreat != null ? 15f : 10.5f);
                            c.idleStillSec = 0f;
                        } else {
                            if (Math.abs(gx) < 35f * d) {
                                c.vx *= (float) Math.pow(0.84f, dt * 60f);
                            }
                            if (Math.abs(c.vx) < 10f * d) {
                                c.idleStillSec += dt;
                                if (c.idleStillSec > 6.5f) {
                                    c.sleepSparkTimer += dt;
                                    if (c.sleepSparkTimer >= 1.9f) {
                                        c.sleepSparkTimer = 0f;
                                        emitSpark(c.x + c.facing * c.radius * 0.45f,
                                                c.y - c.radius * 1.1f, d, true, "zZz", accentCol);
                                    }
                                }
                            }
                        }
                        float targetAngle = Math.max(-14f, Math.min(14f, (c.vx / Math.max(1f, 180f * d)) * 7f));
                        c.angle += (targetAngle - c.angle) * Math.min(1f, dt * 10f);
                        c.omega *= 0.7f;
                    } else {
                        c.idleStillSec = 0f;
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

                    // Check treat eating
                    synchronized (TREATS) {
                        Iterator<FishTreat> tit = TREATS.iterator();
                        while (tit.hasNext()) {
                            FishTreat ft = tit.next();
                            float dxT = ft.x - c.x;
                            float dyT = ft.y - c.y;
                            float eatR = c.radius + ft.radius * 0.9f;
                            if (dxT * dxT + dyT * dyT <= eatR * eatR) {
                                tit.remove();
                                c.vy = -(380f + RNG.nextFloat() * 140f) * d;
                                c.sqX = 1.24f;
                                c.sqY = 0.78f;
                                c.happyUntilSec = nowSec + 2.4f;
                                emitSpark(c.x, c.y - c.radius * 1.15f, d, true, HerLang.tr("ням!", "yum!"), ft.tint);
                                emitSpark(c.x - 12f * d, c.y - c.radius * 0.85f, d, false, null, 0xFFFF6B8B);
                                emitSpark(c.x + 12f * d, c.y - c.radius * 0.85f, d, false, null, accentCol);
                                HerMotion.hapticTick(this);
                                break;
                            }
                        }
                    }

                    // Wall bounces
                    if (c.x - c.radius < 2f * d) {
                        c.x = c.radius + 2f * d;
                        c.vx = Math.abs(c.vx) * 0.74f;
                        c.facing = 1;
                        c.walkTargetSpeed = Math.abs(c.walkTargetSpeed);
                        if (Math.abs(c.vx) > 110f * d) {
                            c.sqX = 0.80f;
                            c.sqY = 1.20f;
                            c.omega = -c.vy / Math.max(20f, c.radius) * 0.35f;
                        }
                    } else if (c.x + c.radius > w - 2f * d) {
                        c.x = w - c.radius - 2f * d;
                        c.vx = -Math.abs(c.vx) * 0.74f;
                        c.facing = -1;
                        c.walkTargetSpeed = -Math.abs(c.walkTargetSpeed);
                        if (Math.abs(c.vx) > 110f * d) {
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
                        if (c.vy > 185f * d) {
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
                        float minDist = (a.radius + b.radius) * 0.92f;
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
                                a.sqX = 1.16f;
                                a.sqY = 0.84f;
                                b.sqX = 1.16f;
                                b.sqY = 0.84f;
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
                hit.idleStillSec = 0f;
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
                rubAccum = 0f;
                lastRubDir = 0;
                downMs = SystemClock.uptimeMillis();
                if (vt == null) vt = VelocityTracker.obtain();
                else vt.clear();
                vt.addMovement(ev);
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

                // Rubbing back and forth triggers gentle purr sparks
                int dir = dx > 1.2f * d ? 1 : (dx < -1.2f * d ? -1 : 0);
                if (dir != 0) {
                    if (lastRubDir != 0 && dir != lastRubDir) {
                        rubAccum += 1f;
                    }
                    lastRubDir = dir;
                    long nowMs = SystemClock.uptimeMillis();
                    if (rubAccum >= 2f && nowMs - lastRubSparkMs >= 260L) {
                        lastRubSparkMs = nowMs;
                        rubAccum = 0f;
                        grabbedCat.happyUntilSec = nowMs / 1000f + 1.4f;
                        emitSpark(grabbedCat.x + (RNG.nextFloat() - 0.5f) * 18f * d,
                                grabbedCat.y - grabbedCat.radius * 0.95f,
                                d, RNG.nextFloat() < 0.35f,
                                pickPurrWord(), accentCol);
                        HerMotion.hapticTick(this);
                    }
                }
                return true;
            }

            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                CatBody released = grabbedCat;
                grabbedCat = null;
                released.dragged = false;
                long nowMs = SystemClock.uptimeMillis();
                long heldMs = nowMs - downMs;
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

                float nowSec = nowMs / 1000f;
                if (moveDist < 12f * d && heldMs < 260L) {
                    boolean isDoubleTap = (released == lastTapCat && (nowMs - lastTapMs) < 380L);
                    lastTapCat = released;
                    lastTapMs = nowMs;
                    if (isDoubleTap) {
                        released.vy = -(760f + RNG.nextFloat() * 140f) * d;
                        released.vx = released.facing * 240f * d;
                        released.omega = released.facing * 760f;
                        released.sqX = 0.80f;
                        released.sqY = 1.24f;
                        released.happyUntilSec = nowSec + 2.2f;
                        String word = pickTrickWord();
                        emitSpark(released.x, released.y - released.radius * 1.2f, d, true, word, accentCol);
                        emitSpark(released.x - 14f * d, released.y - released.radius, d, false, null, 0xFFFF6B8B);
                        emitSpark(released.x + 14f * d, released.y - released.radius, d, false, null, accentCol);
                        HerMotion.hapticTick(this);
                    } else {
                        released.vy = -(460f + RNG.nextFloat() * 140f) * d;
                        released.vx = (RNG.nextFloat() * 2f - 1f) * 140f * d;
                        released.sqX = 0.84f;
                        released.sqY = 1.18f;
                        released.happyUntilSec = nowSec + 1.6f;
                        released.shakeUntilSec = nowSec + 0.28f;
                        String word = pickPurrWord();
                        emitSpark(released.x, released.y - released.radius * 1.15f, d, true, word, accentCol);
                        emitSpark(released.x - 10f * d, released.y - released.radius * 0.9f, d, false, null, accentCol);
                        emitSpark(released.x + 10f * d, released.y - released.radius * 0.9f, d, false, null, accentCol);
                    }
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
                    float hitR = c.radius * 1.38f;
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

            synchronized (TREATS) {
                for (int i = 0; i < TREATS.size(); i++) {
                    drawTreat(canvas, TREATS.get(i), floorY);
                }
            }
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

        private void drawTreat(Canvas c, FishTreat ft, float floorY) {
            float distFloor = Math.max(0f, floorY - (ft.y + ft.radius));
            if (distFloor < ft.radius * 4f) {
                float sF = 1f - distFloor / (ft.radius * 4f);
                shadowP.setAlpha(Math.round(52 * sF));
                workRect.set(ft.x - ft.radius * 0.9f, floorY - 2.5f * d, ft.x + ft.radius * 0.9f, floorY + 2f * d);
                c.drawOval(workRect, shadowP);
            }
            c.save();
            c.translate(ft.x, ft.y);
            c.rotate(ft.angle);
            float r = ft.radius;
            // Fish body
            fillP.setColor(ft.tint);
            workRect.set(-r * 0.72f, -r * 0.45f, r * 0.58f, r * 0.45f);
            c.drawOval(workRect, fillP);
            // Fish tail
            workPath.rewind();
            workPath.moveTo(r * 0.45f, 0f);
            workPath.lineTo(r * 0.96f, -r * 0.44f);
            workPath.lineTo(r * 0.96f, r * 0.44f);
            workPath.close();
            c.drawPath(workPath, fillP);
            // White highlight + cute eye
            fillP.setColor(0x55FFFFFF);
            c.drawCircle(-r * 0.16f, -r * 0.14f, r * 0.18f, fillP);
            fillP.setColor(0xFFFFFFFF);
            c.drawCircle(-r * 0.40f, -r * 0.08f, r * 0.10f, fillP);
            c.restore();
        }

        private void drawCat(Canvas c, CatBody cat, float floorY, float nowSec) {
            float r = cat.radius;
            float distFloor = Math.max(0f, floorY - (cat.y + r));
            if (distFloor < r * 4f) {
                float sFactor = 1f - distFloor / (r * 4f);
                shadowP.setAlpha(Math.round(66 * sFactor));
                float sw = r * (0.92f + 0.14f * sFactor);
                workRect.set(cat.x - sw, floorY - 3.5f * d, cat.x + sw, floorY + 2.5f * d);
                c.drawOval(workRect, shadowP);
            }

            // Soft happy aura halo behind cat when recently petted/fed
            if (cat.happyUntilSec > nowSec) {
                float rem = Math.min(1f, (cat.happyUntilSec - nowSec) / 1.5f);
                fillP.setColor((accentCol & 0x00FFFFFF) | (Math.round(46 * rem) << 24));
                c.drawCircle(cat.x, cat.y, r * (1.22f + 0.08f * (float) Math.sin(nowSec * 9f)), fillP);
            }

            // Cute waddle hop when walking on floor + visible tremble during shake
            float hopY = (cat.grounded && Math.abs(cat.walkTargetSpeed) > 1f)
                    ? -Math.abs((float) Math.sin(cat.walkPhase)) * 3.8f * d
                    : 0f;
            float tremorX = 0f;
            float tremorRot = 0f;
            float sqWobble = 0f;
            if (cat.shakeUntilSec > nowSec) {
                float rem = Math.min(1f, (cat.shakeUntilSec - nowSec) / 0.52f);
                tremorX = (float) Math.sin(nowSec * 74f + cat.coat * 1.7f) * 3.8f * d * rem;
                tremorRot = (float) Math.cos(nowSec * 68f + cat.coat) * 9.5f * rem;
                sqWobble = (float) Math.sin(nowSec * 56f) * 0.08f * rem;
            }

            c.save();
            c.translate(cat.x + tremorX, cat.y + hopY);
            c.rotate(cat.angle + tremorRot);
            float flipX = Math.abs(cat.smoothFacing) < 0.18f
                    ? (cat.facing * 0.18f)
                    : cat.smoothFacing;
            c.scale(flipX * (cat.sqX + sqWobble), cat.sqY - sqWobble);

            Bitmap[] sprites = sCatSprites;
            Bitmap bmp = (sprites != null && sprites.length > 0)
                    ? sprites[Math.abs(cat.coat) % sprites.length]
                    : null;
            if (bmp != null && !bmp.isRecycled()) {
                srcRect.set(0, 0, bmp.getWidth(), bmp.getHeight());
                // Bottom-aligned inside (-1.16r, -1.26r, +1.16r, +1.04r) so paws stand cleanly on floor
                workRect.set(-r * 1.16f, -r * 1.26f, r * 1.16f, r * 1.04f);
                c.drawBitmap(bmp, srcRect, workRect, bmpP);
            } else {
                // Safe minimalist fallback silhouette if assets ever fail to decode
                fillP.setColor(0xFFFFFFFF);
                strokeP.setColor(0xFF1F1B24);
                strokeP.setStrokeWidth(Math.max(1.8f, r * 0.08f));
                workRect.set(-r, -r * 0.92f, r, r);
                c.drawOval(workRect, fillP);
                c.drawOval(workRect, strokeP);
            }
            c.restore();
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
