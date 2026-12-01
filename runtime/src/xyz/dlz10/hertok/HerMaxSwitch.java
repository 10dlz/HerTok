/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.animation.PathInterpolator;

/**
 * Material Design 3 expressive Switch with outline OFF track, expanding thumb,
 * and animated checkmark icon inside the active thumb.
 */
public final class HerMaxSwitch extends View {
    public interface OnToggleListener {
        void onToggle(boolean checked);
    }

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final Path checkPath = new Path();

    private boolean checked;
    private float progress;
    private HerTokTheme theme;
    private OnToggleListener listener;
    private ValueAnimator animator;

    public HerMaxSwitch(Context context, HerTokTheme theme, boolean initial) {
        super(context);
        this.theme = theme;
        this.checked = initial;
        this.progress = initial ? 1f : 0f;
        setClickable(true);
        setFocusable(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(HerMaxShapes.dpf(context, 1.8f));
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setStrokeWidth(HerMaxShapes.dpf(context, 1.9f));
        setOnClickListener(v -> toggle());
    }

    public void setTheme(HerTokTheme theme) {
        this.theme = theme;
        invalidate();
    }

    public void setOnToggleListener(OnToggleListener listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value, boolean notify) {
        if (this.checked == value) return;
        this.checked = value;
        if (animator != null) animator.cancel();
        if (!HerMotion.enabled(getContext())) {
            progress = value ? 1f : 0f;
            invalidate();
        } else {
            animator = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
            animator.setDuration(220L);
            animator.setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        if (notify && listener != null) {
            if (HerTokConfig.isHapticsEnabled()) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
            listener.onToggle(value);
        }
    }

    public void toggle() {
        setChecked(!checked, true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        setMeasuredDimension(HerMaxShapes.dp(getContext(), 52), HerMaxShapes.dp(getContext(), 32));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float pad = HerMaxShapes.dpf(getContext(), 1.5f);
        trackRect.set(pad, pad, w - pad, h - pad);
        float radius = trackRect.height() * 0.5f;

        int trackOff = theme.surfaceElevated;
        int trackOn = theme.primaryAccent;
        trackPaint.setColor(blendColor(trackOff, trackOn, progress));
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        if (progress < 0.99f) {
            int offStroke = theme.isDark ? 0xFF7D8088 : 0xFF7A7D85;
            borderPaint.setColor(blendColor(offStroke, 0x00000000, progress));
            canvas.drawRoundRect(trackRect, radius, radius, borderPaint);
        }

        float thumbMinR = h * 0.24f;
        float thumbMaxR = h * 0.37f;
        float r = thumbMinR + (thumbMaxR - thumbMinR) * progress;
        float startX = pad + h * 0.46f;
        float endX = w - pad - h * 0.46f;
        float cx = startX + (endX - startX) * progress;
        float cy = h * 0.5f;

        int thumbOff = theme.textSecondary;
        int thumbOn = theme.onPrimaryAccent;
        thumbPaint.setColor(blendColor(thumbOff, thumbOn, progress));
        canvas.drawCircle(cx, cy, r, thumbPaint);

        // Draw Material Design 3 checkmark inside thumb when ON
        if (progress > 0.35f) {
            int checkAlpha = Math.min(255, Math.round(((progress - 0.35f) / 0.65f) * 255f));
            iconPaint.setColor((theme.primaryAccent & 0x00FFFFFF) | (checkAlpha << 24));
            float u = r * 0.56f;
            checkPath.reset();
            checkPath.moveTo(cx - u * 0.65f, cy + u * 0.04f);
            checkPath.lineTo(cx - u * 0.12f, cy + u * 0.54f);
            checkPath.lineTo(cx + u * 0.70f, cy - u * 0.44f);
            canvas.drawPath(checkPath, iconPaint);
        }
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
