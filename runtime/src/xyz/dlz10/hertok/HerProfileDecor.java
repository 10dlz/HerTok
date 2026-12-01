/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Custom avatar frames (none, ring, wave, squircle, hex) rendered cleanly for both Studio preview
 * and in-app profile/nav portraits.
 */
public final class HerProfileDecor {
    private HerProfileDecor() {}

    public static int resolveFrameColor(String frameColorKey, HerTokTheme theme) {
        if (frameColorKey == null || frameColorKey.isEmpty() || "theme".equals(frameColorKey)) {
            return theme.primaryAccent;
        }
        if ("mint".equals(frameColorKey)) return 0xFF34D399;
        if ("gold".equals(frameColorKey)) return 0xFFFBBF24;
        if ("coral".equals(frameColorKey)) return 0xFFFF6B8B;
        if ("cyan".equals(frameColorKey)) return 0xFF22D3EE;
        if ("violet".equals(frameColorKey)) return 0xFFA78BFA;
        try {
            String s = frameColorKey.startsWith("#") ? frameColorKey : ("#" + frameColorKey);
            return Color.parseColor(s);
        } catch (Throwable ignored) {
            return theme.primaryAccent;
        }
    }

    public static Drawable buildAvatarFrameDrawable(Context ctx, String frameShape, String frameColorKey) {
        HerTokTheme theme = HerTokTheme.resolve(ctx);
        int c = resolveFrameColor(frameColorKey, theme);
        return new FrameDrawable(frameShape, c, theme.secondarySoft);
    }

    public static final class FrameDrawable extends Drawable {
        private final String shape;
        private final int c1;
        private final int c2;
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();

        public FrameDrawable(String shape, int primaryColor, int secondaryColor) {
            this.shape = shape == null ? "none" : shape;
            this.c1 = primaryColor;
            this.c2 = secondaryColor;
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            if ("none".equals(shape)) return;
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            if (w <= 0f || h <= 0f) return;
            float strokeW = Math.max(2.5f, Math.min(w, h) * 0.068f);
            stroke.setStrokeWidth(strokeW);
            stroke.setShader(new LinearGradient(b.left, b.top, b.right, b.bottom, c1, c2, Shader.TileMode.CLAMP));

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = Math.min(w, h) * 0.5f - strokeW * 0.6f;

            if ("ring".equals(shape)) {
                canvas.drawCircle(cx, cy, r, stroke);
            } else if ("squircle".equals(shape)) {
                rect.set(cx - r, cy - r, cx + r, cy + r);
                canvas.drawRoundRect(rect, r * 0.56f, r * 0.56f, stroke);
            } else if ("hex".equals(shape)) {
                path.reset();
                for (int i = 0; i < 6; i++) {
                    double a = Math.PI / 6.0 + (i * Math.PI / 3.0);
                    float x = (float) (cx + r * Math.cos(a));
                    float y = (float) (cy + r * Math.sin(a));
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                canvas.drawPath(path, stroke);
            } else if ("wave".equals(shape)) {
                path.reset();
                int steps = 72;
                float amp = r * 0.075f;
                float br = r - amp;
                for (int i = 0; i < steps; i++) {
                    double a = (2.0 * Math.PI * i) / steps;
                    double rad = br + amp * Math.sin(10.0 * a);
                    float x = (float) (cx + rad * Math.cos(a));
                    float y = (float) (cy + rad * Math.sin(a));
                    if (i == 0) path.moveTo(x, y);
                    else path.lineTo(x, y);
                }
                path.close();
                canvas.drawPath(path, stroke);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            stroke.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            stroke.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
