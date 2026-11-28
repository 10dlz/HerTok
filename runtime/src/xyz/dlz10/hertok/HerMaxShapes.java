/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;

/**
 * Geometric Material You 3 Duotone primitives: 10-lobe scalloped medallions,
 * squircle containers, and crisp stroke icons (All Rights Reserved, @dlz10.xyz).
 */
public final class HerMaxShapes {
    private HerMaxShapes() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static float dpf(Context ctx, float dp) {
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics());
    }

    public static Drawable squircleCard(int bgColor, int strokeColor, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(bgColor);
        d.setCornerRadius(radiusPx);
        if ((strokeColor >>> 24) > 0) {
            d.setStroke(2, strokeColor);
        }
        return d;
    }

    public static Drawable rippleSquircle(int bgColor, int rippleColor, int strokeColor, float radiusPx) {
        Drawable base = squircleCard(bgColor, strokeColor, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, null);
    }

    /** 10-lobe Material 3 expressive scalloped medallion drawable. */
    public static final class ScallopDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int lobes;
        private int lastW = -1;
        private int lastH = -1;

        public ScallopDrawable(int fillColor, int strokeColor, int lobes) {
            this.lobes = Math.max(6, lobes);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(strokeColor);
            strokePaint.setStrokeWidth(2f);
        }

        public void setColors(int fillColor, int strokeColor) {
            fillPaint.setColor(fillColor);
            strokePaint.setColor(strokeColor);
            invalidateSelf();
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            rebuildPath(bounds.width(), bounds.height());
        }

        private void rebuildPath(int w, int h) {
            if (w <= 0 || h <= 0) return;
            if (w == lastW && h == lastH) return;
            lastW = w;
            lastH = h;
            path.reset();
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float maxR = Math.min(w, h) * 0.48f;
            float amp = maxR * 0.085f;
            float baseR = maxR - amp;
            int steps = 120;
            for (int i = 0; i < steps; i++) {
                double ang = (2.0 * Math.PI * i) / steps;
                double r = baseR + amp * Math.cos(lobes * ang);
                float x = (float) (cx + r * Math.cos(ang));
                float y = (float) (cy + r * Math.sin(ang));
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            rebuildPath(b.width(), b.height());
            canvas.save();
            canvas.translate(b.left, b.top);
            canvas.drawPath(path, fillPaint);
            if ((strokePaint.getColor() >>> 24) > 0) {
                canvas.drawPath(path, strokePaint);
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Crisp programmatic vector glyphs (no external drawable XMLs needed). */
    public static final class GlyphDrawable extends Drawable {
        public static final int ICON_BACK = 1;
        public static final int ICON_COG = 2;
        public static final int ICON_DOWNLOAD = 3;
        public static final int ICON_SHIELD = 4;
        public static final int ICON_GLOBE = 5;
        public static final int ICON_BADGE = 6;
        public static final int ICON_SPARK = 7;
        public static final int ICON_HEART = 8;
        public static final int ICON_PLUS = 9;
        public static final int ICON_HOME = 10;
        public static final int ICON_FRIENDS = 11;
        public static final int ICON_INBOX = 12;
        public static final int ICON_PROFILE = 13;

        private final int type;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float angleDeg = 0f;

        public GlyphDrawable(int type, int color) {
            this.type = type;
            p.setColor(color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }

        public void setColor(int color) {
            p.setColor(color);
            invalidateSelf();
        }

        public void setRotationDeg(float deg) {
            angleDeg = deg;
            invalidateSelf();
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float s = Math.min(b.width(), b.height());
            if (s <= 0) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            p.setStrokeWidth(Math.max(2f, s * 0.085f));
            canvas.save();
            canvas.rotate(angleDeg, cx, cy);
            float u = s * 0.36f;

            switch (type) {
                case ICON_BACK: {
                    Path path = new Path();
                    path.moveTo(cx + u * 0.6f, cy);
                    path.lineTo(cx - u * 0.6f, cy);
                    path.moveTo(cx - u * 0.1f, cy - u * 0.55f);
                    path.lineTo(cx - u * 0.65f, cy);
                    path.lineTo(cx - u * 0.1f, cy + u * 0.55f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_PLUS: {
                    canvas.drawLine(cx - u * 0.65f, cy, cx + u * 0.65f, cy, p);
                    canvas.drawLine(cx, cy - u * 0.65f, cx, cy + u * 0.65f, p);
                    break;
                }
                case ICON_COG: {
                    canvas.drawCircle(cx, cy, u * 0.42f, p);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3.0;
                        float x1 = (float) (cx + u * 0.62f * Math.cos(a));
                        float y1 = (float) (cy + u * 0.62f * Math.sin(a));
                        float x2 = (float) (cx + u * 0.92f * Math.cos(a));
                        float y2 = (float) (cy + u * 0.92f * Math.sin(a));
                        canvas.drawLine(x1, y1, x2, y2, p);
                    }
                    break;
                }
                case ICON_DOWNLOAD: {
                    Path path = new Path();
                    path.moveTo(cx, cy - u * 0.7f);
                    path.lineTo(cx, cy + u * 0.35f);
                    path.moveTo(cx - u * 0.48f, cy - u * 0.1f);
                    path.lineTo(cx, cy + u * 0.42f);
                    path.lineTo(cx + u * 0.48f, cy - u * 0.1f);
                    path.moveTo(cx - u * 0.68f, cy + u * 0.72f);
                    path.lineTo(cx + u * 0.68f, cy + u * 0.72f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_SHIELD: {
                    Path path = new Path();
                    path.moveTo(cx, cy - u * 0.85f);
                    path.lineTo(cx + u * 0.72f, cy - u * 0.52f);
                    path.lineTo(cx + u * 0.68f, cy + u * 0.18f);
                    path.quadTo(cx + u * 0.5f, cy + u * 0.68f, cx, cy + u * 0.88f);
                    path.quadTo(cx - u * 0.5f, cy + u * 0.68f, cx - u * 0.68f, cy + u * 0.18f);
                    path.lineTo(cx - u * 0.72f, cy - u * 0.52f);
                    path.close();
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_GLOBE: {
                    canvas.drawCircle(cx, cy, u * 0.82f, p);
                    canvas.drawOval(new RectF(cx - u * 0.4f, cy - u * 0.82f, cx + u * 0.4f, cy + u * 0.82f), p);
                    canvas.drawLine(cx - u * 0.8f, cy, cx + u * 0.8f, cy, p);
                    break;
                }
                case ICON_BADGE:
                case ICON_SPARK: {
                    Path path = new Path();
                    path.moveTo(cx, cy - u * 0.85f);
                    path.lineTo(cx + u * 0.25f, cy - u * 0.25f);
                    path.lineTo(cx + u * 0.85f, cy);
                    path.lineTo(cx + u * 0.25f, cy + u * 0.25f);
                    path.lineTo(cx, cy + u * 0.85f);
                    path.lineTo(cx - u * 0.25f, cy + u * 0.25f);
                    path.lineTo(cx - u * 0.85f, cy);
                    path.lineTo(cx - u * 0.25f, cy - u * 0.25f);
                    path.close();
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_HEART: {
                    Path path = new Path();
                    path.moveTo(cx, cy + u * 0.72f);
                    path.cubicTo(cx - u * 1.0f, cy + u * 0.1f, cx - u * 0.85f, cy - u * 0.85f, cx, cy - u * 0.28f);
                    path.cubicTo(cx + u * 0.85f, cy - u * 0.85f, cx + u * 1.0f, cy + u * 0.1f, cx, cy + u * 0.72f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_HOME: {
                    Path path = new Path();
                    path.moveTo(cx - u * 0.78f, cy - u * 0.05f);
                    path.lineTo(cx, cy - u * 0.78f);
                    path.lineTo(cx + u * 0.78f, cy - u * 0.05f);
                    path.lineTo(cx + u * 0.6f, cy - u * 0.05f);
                    path.lineTo(cx + u * 0.6f, cy + u * 0.72f);
                    path.lineTo(cx - u * 0.6f, cy + u * 0.72f);
                    path.lineTo(cx - u * 0.6f, cy - u * 0.05f);
                    path.close();
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_FRIENDS: {
                    canvas.drawCircle(cx - u * 0.26f, cy - u * 0.36f, u * 0.28f, p);
                    canvas.drawCircle(cx + u * 0.38f, cy - u * 0.3f, u * 0.22f, p);
                    canvas.drawArc(new RectF(cx - u * 0.82f, cy + u * 0.04f, cx + u * 0.3f, cy + u * 0.9f), 190, 160, false, p);
                    canvas.drawArc(new RectF(cx + u * 0.05f, cy + u * 0.1f, cx + u * 0.84f, cy + u * 0.84f), 205, 145, false, p);
                    break;
                }
                case ICON_INBOX: {
                    RectF box = new RectF(cx - u * 0.76f, cy - u * 0.56f, cx + u * 0.76f, cy + u * 0.58f);
                    canvas.drawRoundRect(box, u * 0.22f, u * 0.22f, p);
                    Path fold = new Path();
                    fold.moveTo(cx - u * 0.68f, cy - u * 0.35f);
                    fold.lineTo(cx, cy + u * 0.14f);
                    fold.lineTo(cx + u * 0.68f, cy - u * 0.35f);
                    canvas.drawPath(fold, p);
                    break;
                }
                case ICON_PROFILE:
                default: {
                    canvas.drawCircle(cx, cy - u * 0.32f, u * 0.34f, p);
                    canvas.drawArc(new RectF(cx - u * 0.72f, cy + u * 0.08f, cx + u * 0.72f, cy + u * 1.15f), 200, 140, false, p);
                    break;
                }
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            p.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
