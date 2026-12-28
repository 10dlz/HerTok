/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.PathInterpolator;

/**
 * 3-Style Switch: Material Design 3 checkmark thumb, iOS 26 Liquid Glass interactive capsule thumb,
 * and Minimal crisp toggle — with horizontal scrub support and zero allocations in onDraw().
 */
public final class HerMaxSwitch extends View {
    public interface OnToggleListener {
        void onToggle(boolean checked);
    }

    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbGlossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF trackRect = new RectF();
    private final RectF thumbShadowRect = new RectF();
    private final RectF thumbRect = new RectF();
    private final Path checkPath = new Path();

    private final float density;
    private final float touchSlop;
    private boolean checked;
    private float progress;
    private float downX = 0f;
    private float startProgress = 0f;
    private boolean dragging = false;
    private HerTokTheme theme;
    private boolean useCustomColors = false;
    private boolean compactBentoSize = false;
    private int customTrackOff;
    private int customTrackOn;
    private int customThumbOff;
    private int customThumbOn;
    private OnToggleListener listener;
    private ValueAnimator animator;

    private float cachedThumbW = -1f, cachedThumbH = -1f, cachedTrackW = -1f, cachedTrackH = -1f;
    private LinearGradient cachedTrackRimGrad;
    private LinearGradient cachedThumbGlossGrad;
    private LinearGradient cachedThumbRimGrad;

    public HerMaxSwitch(Context context, HerTokTheme theme, boolean initial) {
        super(context);
        this.theme = theme;
        this.checked = initial;
        this.progress = initial ? 1f : 0f;
        this.density = context.getResources().getDisplayMetrics().density;
        this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        setFocusable(true);
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(HerMaxShapes.dpf(context, 1.8f));
        trackRimPaint.setStyle(Paint.Style.STROKE);
        trackRimPaint.setStrokeWidth(Math.max(1f, 0.75f * density));
        thumbRimPaint.setStyle(Paint.Style.STROKE);
        thumbRimPaint.setStrokeWidth(Math.max(1f, 0.9f * density));
        thumbShadowPaint.setColor(0x2C000000);
        iconPaint.setStyle(Paint.Style.STROKE);
        iconPaint.setStrokeCap(Paint.Cap.ROUND);
        iconPaint.setStrokeJoin(Paint.Join.ROUND);
        iconPaint.setStrokeWidth(HerMaxShapes.dpf(context, 1.9f));
        setOnClickListener(v -> toggle());
    }

    public void setTheme(HerTokTheme theme) {
        this.theme = theme;
        requestLayout();
        invalidate();
    }

    public void setBentoColors(int trackOff, int trackOn, int thumbOff, int thumbOn) {
        this.useCustomColors = true;
        this.compactBentoSize = true;
        this.customTrackOff = trackOff;
        this.customTrackOn = trackOn;
        this.customThumbOff = thumbOff;
        this.customThumbOn = thumbOn;
        requestLayout();
        invalidate();
    }

    public void setOnToggleListener(OnToggleListener listener) {
        this.listener = listener;
    }

    public boolean isChecked() {
        return checked;
    }

    public void setChecked(boolean value, boolean notify) {
        boolean stateChanged = (this.checked != value);
        this.checked = value;
        if (animator != null) animator.cancel();
        if (!HerMotion.enabled(getContext())) {
            progress = value ? 1f : 0f;
            invalidate();
        } else {
            animator = ValueAnimator.ofFloat(progress, value ? 1f : 0f);
            animator.setDuration(260L);
            animator.setInterpolator(new PathInterpolator(0.28f, 1.32f, 0.38f, 1f));
            animator.addUpdateListener(a -> {
                progress = (float) a.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }
        if (stateChanged && notify && listener != null) {
            if (HerTokConfig.isHapticsEnabled()) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            }
            listener.onToggle(value);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int act = event.getActionMasked();
        float x = event.getX();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                startProgress = progress;
                dragging = false;
                if (animator != null) animator.cancel();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = x - downX;
                if (!dragging && Math.abs(dx) > touchSlop) {
                    dragging = true;
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                }
                if (dragging) {
                    float span = Math.max(12f * density, getWidth() - getHeight() * 0.7f);
                    progress = Math.max(0f, Math.min(1f, startProgress + dx / span));
                    invalidate();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (dragging) {
                    dragging = false;
                    boolean target = progress >= 0.5f;
                    setChecked(target, true);
                } else {
                    performClick();
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                if (dragging) {
                    dragging = false;
                    setChecked(checked, false);
                }
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    public void toggle() {
        setChecked(!checked, true);
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (compactBentoSize) {
            setMeasuredDimension(HerMaxShapes.dp(getContext(), 46), HerMaxShapes.dp(getContext(), 27));
        } else if (theme != null && theme.isIosGlass()) {
            setMeasuredDimension(HerMaxShapes.dp(getContext(), 51), HerMaxShapes.dp(getContext(), 31));
        } else if (theme != null && theme.isMinimal()) {
            setMeasuredDimension(HerMaxShapes.dp(getContext(), 44), HerMaxShapes.dp(getContext(), 24));
        } else {
            setMeasuredDimension(HerMaxShapes.dp(getContext(), 52), HerMaxShapes.dp(getContext(), 32));
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float pad = HerMaxShapes.dpf(getContext(), compactBentoSize ? 0.5f : 1.5f);
        trackRect.set(pad, pad, w - pad, h - pad);
        float radius = trackRect.height() * 0.5f;

        if (useCustomColors) {
            float p01 = Math.max(0f, Math.min(1f, progress));
            trackPaint.setColor(blendColor(customTrackOff, customTrackOn, p01));
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            float inset = 3.0f * density;
            float r = (trackRect.height() * 0.5f) - inset;
            float startX = trackRect.left + inset + r;
            float endX = trackRect.right - inset - r;
            float cx = Math.max(startX - 1.2f * density, Math.min(endX + 1.2f * density, startX + (endX - startX) * progress));
            float cy = h * 0.5f;
            float stretch = (dragging ? 2.4f * density : (float) Math.sin(p01 * Math.PI) * 2.2f * density);
            thumbRect.set(cx - r - stretch, cy - r, cx + r + stretch, cy + r);
            thumbPaint.setColor(blendColor(customThumbOff, customThumbOn, p01));
            canvas.drawRoundRect(thumbRect, r, r, thumbPaint);
            return;
        }

        if (theme != null && theme.isIosGlass()) {
            int trackOff = theme.isDark ? 0x62393F4D : 0x5ADFE4EE;
            boolean customTint = HerTokConfig.getCustomAccentRgb() != 0
                    || (!"system".equals(theme.id) && !"pixel".equals(theme.id) && !"mono".equals(theme.id));
            int trackOn = customTint ? theme.primaryAccent : 0xFF34C759;
            trackPaint.setColor(blendColor(trackOff, trackOn, progress));
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            float tw = trackRect.width();
            float th = trackRect.height();
            if (cachedTrackRimGrad == null || Math.abs(tw - cachedTrackW) > 0.5f || Math.abs(th - cachedTrackH) > 0.5f) {
                cachedTrackW = tw;
                cachedTrackH = th;
                cachedTrackRimGrad = new LinearGradient(
                        0f, 0f, tw, th,
                        new int[]{0x52FFFFFF, 0x10FFFFFF, 0x36FFFFFF},
                        new float[]{0f, 0.48f, 1f},
                        Shader.TileMode.CLAMP);
            }
            trackRimPaint.setShader(cachedTrackRimGrad);
            int ts = canvas.save();
            canvas.translate(trackRect.left, trackRect.top);
            thumbShadowRect.set(0.5f, 0.5f, tw - 0.5f, th - 0.5f);
            canvas.drawRoundRect(thumbShadowRect, radius - 0.5f, radius - 0.5f, trackRimPaint);
            canvas.restoreToCount(ts);

            float inset = 2.0f * density;
            float r = (trackRect.height() * 0.5f) - inset;
            float startX = trackRect.left + inset + r;
            float endX = trackRect.right - inset - r;
            float cx = startX + (endX - startX) * progress;
            float cy = h * 0.5f;
            float kinetic = Math.max(dragging ? 0.85f : 0f, (float) Math.sin(progress * Math.PI));
            float stretch = kinetic * 3.0f * density;
            float liftY = kinetic * 0.8f * density;
            float thumbW = (r + stretch) * 2f;
            float thumbH = (r + liftY) * 2f;

            thumbShadowRect.set(cx - r - stretch, cy - r - liftY + 1.1f * density,
                    cx + r + stretch, cy + r + liftY + 1.4f * density);
            canvas.drawRoundRect(thumbShadowRect, r + liftY, r + liftY, thumbShadowPaint);

            thumbRect.set(cx - r - stretch, cy - r - liftY, cx + r + stretch, cy + r + liftY);
            // Glassier optical thumb when sliding/dragging; crisp bright pearl at rest
            int thumbColor = blendColor(0xF8FFFFFF, 0xD4F6FAFF, kinetic);
            thumbPaint.setColor(thumbColor);
            canvas.drawRoundRect(thumbRect, r + liftY, r + liftY, thumbPaint);

            if (cachedThumbGlossGrad == null || cachedThumbRimGrad == null
                    || Math.abs(thumbW - cachedThumbW) > 0.5f || Math.abs(thumbH - cachedThumbH) > 0.5f) {
                cachedThumbW = thumbW;
                cachedThumbH = thumbH;
                cachedThumbGlossGrad = new LinearGradient(
                        0f, 0f, 0f, thumbH,
                        new int[]{0x58FFFFFF, 0x00FFFFFF, 0x16000000},
                        new float[]{0f, 0.5f, 1f},
                        Shader.TileMode.CLAMP);
                cachedThumbRimGrad = new LinearGradient(
                        0f, 0f, thumbW, thumbH,
                        new int[]{0xB2FFFFFF, 0x18FFFFFF, 0x62FFFFFF},
                        new float[]{0f, 0.48f, 1f},
                        Shader.TileMode.CLAMP);
            }
            int ps = canvas.save();
            canvas.translate(thumbRect.left, thumbRect.top);
            thumbShadowRect.set(0f, 0f, thumbW, thumbH);
            thumbGlossPaint.setShader(cachedThumbGlossGrad);
            canvas.drawRoundRect(thumbShadowRect, r + liftY, r + liftY, thumbGlossPaint);
            float rimSw = thumbRimPaint.getStrokeWidth() * 0.5f;
            thumbShadowRect.inset(rimSw, rimSw);
            thumbRimPaint.setShader(cachedThumbRimGrad);
            canvas.drawRoundRect(thumbShadowRect, Math.max(1f, r + liftY - rimSw), Math.max(1f, r + liftY - rimSw), thumbRimPaint);
            canvas.restoreToCount(ps);
            return;
        }

        if (theme != null && theme.isMinimal()) {
            float p01 = Math.max(0f, Math.min(1f, progress));
            int trackOff = theme.bgCanvas;
            int trackOn = theme.primaryAccent;
            trackPaint.setColor(blendColor(trackOff, trackOn, p01));
            canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

            if (p01 < 0.99f) {
                borderPaint.setStrokeWidth(HerMaxShapes.dpf(getContext(), 1.2f));
                int offStroke = theme.isDark ? 0x52FFFFFF : 0x3D000000;
                borderPaint.setColor(blendColor(offStroke, 0x00000000, p01));
                canvas.drawRoundRect(trackRect, radius, radius, borderPaint);
            }

            float inset = HerMaxShapes.dpf(getContext(), 3.2f);
            float r = (trackRect.height() * 0.5f) - inset;
            float startX = trackRect.left + inset + r;
            float endX = trackRect.right - inset - r;
            float cx = Math.max(startX - 1f * density, Math.min(endX + 1f * density, startX + (endX - startX) * progress));
            float cy = h * 0.5f;
            float stretch = (dragging ? 2.2f * density : (float) Math.sin(p01 * Math.PI) * 2.0f * density);
            int thumbOff = theme.isDark ? 0xFFD4D7E0 : 0xFF525866;
            int thumbOn = theme.onPrimaryAccent;
            thumbPaint.setColor(blendColor(thumbOff, thumbOn, p01));
            thumbRect.set(cx - r - stretch, cy - r, cx + r + stretch, cy + r);
            canvas.drawRoundRect(thumbRect, r, r, thumbPaint);
            return;
        }

        float p01 = Math.max(0f, Math.min(1f, progress));
        borderPaint.setStrokeWidth(HerMaxShapes.dpf(getContext(), 1.8f));
        int trackOff = theme.surfaceElevated;
        int trackOn = theme.primaryAccent;
        trackPaint.setColor(blendColor(trackOff, trackOn, p01));
        canvas.drawRoundRect(trackRect, radius, radius, trackPaint);

        if (p01 < 0.99f) {
            int offStroke = theme.isDark ? 0xFF7D8088 : 0xFF7A7D85;
            borderPaint.setColor(blendColor(offStroke, 0x00000000, p01));
            canvas.drawRoundRect(trackRect, radius, radius, borderPaint);
        }

        float thumbMinR = h * 0.24f;
        float thumbMaxR = h * 0.37f;
        float r = thumbMinR + (thumbMaxR - thumbMinR) * p01;
        float startX = pad + h * 0.46f;
        float endX = w - pad - h * 0.46f;
        float cx = Math.max(startX - 1.2f * density, Math.min(endX + 1.2f * density, startX + (endX - startX) * progress));
        float cy = h * 0.5f;
        float stretch = (dragging ? 2.5f * density : (float) Math.sin(p01 * Math.PI) * 2.4f * density);

        int thumbOff = theme.textSecondary;
        int thumbOn = theme.onPrimaryAccent;
        thumbPaint.setColor(blendColor(thumbOff, thumbOn, p01));
        thumbRect.set(cx - r - stretch, cy - r, cx + r + stretch, cy + r);
        canvas.drawRoundRect(thumbRect, r, r, thumbPaint);

        // Draw Material Design 3 checkmark inside thumb when ON
        if (p01 > 0.35f) {
            float checkScale = Math.min(1f, (p01 - 0.35f) / 0.65f);
            int checkAlpha = Math.min(255, Math.round(checkScale * 255f));
            iconPaint.setColor((theme.primaryAccent & 0x00FFFFFF) | (checkAlpha << 24));
            float u = r * 0.56f * (0.72f + 0.28f * checkScale);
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
