/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import java.util.Random;

/**
 * Interactive 28-node constellation mesh backdrop for HerTok Studio with 30fps vsync loop
 * and zero per-frame allocations (All Rights Reserved, @dlz10.xyz).
 */
public final class HerPlexusView extends View {
    private static final int NODE_COUNT = 28;
    private static final int MAX_LINKS = 56;

    private final float[] px = new float[NODE_COUNT];
    private final float[] py = new float[NODE_COUNT];
    private final float[] vx = new float[NODE_COUNT];
    private final float[] vy = new float[NODE_COUNT];
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;

    private float width;
    private float height;
    private int grabbed = -1;
    private boolean running = true;
    private boolean enabled = true;
    private boolean animatorsOn = true;
    private long lastTick;
    private float intensity = 1.0f;

    private final Runnable frameTask = new Runnable() {
        @Override
        public void run() {
            if (!canAnimate()) return;
            long now = SystemClock.uptimeMillis();
            if (now - lastTick >= 33L) {
                stepPhysics((now - lastTick) / 1000f * intensity);
                lastTick = now;
                invalidate();
            }
            postOnAnimation(this);
        }
    };

    public HerPlexusView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
        setFocusable(false);
    }

    public void setRunning(boolean run) {
        running = run;
        if (!run) grabbed = -1;
        restart();
    }

    public void setConfigured(boolean value) {
        if (enabled == value) return;
        enabled = value;
        setVisibility(value ? VISIBLE : GONE);
        restart();
    }

    public void setIntensity(int percent) {
        float next = Math.max(0, Math.min(100, percent)) / 100f;
        if (next == intensity) return;
        intensity = next;
        restart();
    }

    private boolean canAnimate() {
        return enabled && running && animatorsOn && intensity > 0f
                && isAttachedToWindow() && getWindowVisibility() == VISIBLE;
    }

    private void restart() {
        removeCallbacks(frameTask);
        animatorsOn = HerMotion.enabled(getContext());
        lastTick = SystemClock.uptimeMillis();
        invalidate();
        if (canAnimate()) postOnAnimation(frameTask);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        restart();
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(frameTask);
        grabbed = -1;
        super.onDetachedFromWindow();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        restart();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        width = w;
        height = h;
        Random rng = new Random(21721L);
        for (int i = 0; i < NODE_COUNT; i++) {
            px[i] = rng.nextFloat() * w;
            py[i] = rng.nextFloat() * h;
            vx[i] = (rng.nextFloat() - 0.5f) * 9f * density;
            vy[i] = (rng.nextFloat() - 0.5f) * 9f * density;
        }
        grabbed = -1;
    }

    private void stepPhysics(float seconds) {
        float dt = Math.max(0f, Math.min(0.05f, seconds));
        for (int i = 0; i < NODE_COUNT; i++) {
            if (i == grabbed) continue;
            px[i] += vx[i] * dt;
            py[i] += vy[i] * dt;
            if (px[i] < 0f) {
                px[i] = 0f;
                vx[i] = Math.abs(vx[i]);
            } else if (px[i] > width) {
                px[i] = width;
                vx[i] = -Math.abs(vx[i]);
            }
            if (py[i] < 0f) {
                py[i] = 0f;
                vy[i] = Math.abs(vy[i]);
            } else if (py[i] > height) {
                py[i] = height;
                vy[i] = -Math.abs(vy[i]);
            }
        }
    }

    public void onHostTouch(MotionEvent event) {
        if (!enabled || !running || event == null) return;
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            float rx = event.getX();
            float ry = event.getY();
            float r = 80f * density;
            float best = r * r;
            grabbed = -1;
            for (int i = 0; i < NODE_COUNT; i++) {
                float dx = px[i] - rx;
                float dy = py[i] - ry;
                float d2 = dx * dx + dy * dy;
                if (d2 < best) {
                    best = d2;
                    grabbed = i;
                }
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (grabbed >= 0) {
                px[grabbed] = Math.max(0f, Math.min(width, event.getX()));
                py[grabbed] = Math.max(0f, Math.min(height, event.getY()));
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            grabbed = -1;
        }
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (!enabled) return;
        int accentRgb = HerTokTheme.accentColor() & 0xFFFFFF;
        float range = 132f * density;
        float rangeSq = range * range;
        paint.setStrokeWidth(density * 0.8f);
        int links = 0;
        for (int i = 0; i < NODE_COUNT; i++) {
            int neighbours = 0;
            for (int k = i + 1; k < NODE_COUNT && neighbours < 2 && links < MAX_LINKS; k++) {
                float dx = px[i] - px[k];
                float dy = py[i] - py[k];
                float dSq = dx * dx + dy * dy;
                if (dSq >= rangeSq) continue;
                int alpha = Math.round((28f + 40f * intensity) * (1f - dSq / rangeSq));
                paint.setColor((alpha << 24) | accentRgb);
                canvas.drawLine(px[i], py[i], px[k], py[k], paint);
                neighbours++;
                links++;
            }
            paint.setColor(0x60FFFFFF);
            canvas.drawCircle(px[i], py[i], 1.4f * density, paint);
        }
    }

    public static final class DispatchHost extends FrameLayout {
        private final HerPlexusView plexus;

        public DispatchHost(Context context, HerPlexusView plexus) {
            super(context);
            this.plexus = plexus;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (plexus != null) plexus.onHostTouch(ev);
            return super.dispatchTouchEvent(ev);
        }
    }
}
