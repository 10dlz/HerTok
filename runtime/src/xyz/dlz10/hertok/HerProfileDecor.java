/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/**
 * Процедурный рендерер декоративных рамок вокруг аватарок пользователей HerTok.
 * Поддерживает стили: Кольцо (glint ring), Сквиркл (double-bevel squircle),
 * Кристалл (45-градусная двойная рамка) и Волна (орбитальные градиентные лепестки).
 */
public final class HerProfileDecor {
    private HerProfileDecor() {}

    public static int resolveFrameColor(String colorToken, HerTokTheme theme) {
        if (colorToken == null || colorToken.isEmpty() || "theme".equals(colorToken)) {
            return theme.primaryAccent;
        }
        switch (colorToken) {
            case "mint": return 0xFF34D399;
            case "gold": return 0xFFFBBF24;
            case "coral": return 0xFFFF6B8B;
            case "cyan": return 0xFF22D3EE;
            case "violet": return 0xFFA78BFA;
            default:
                try {
                    String hex = colorToken.startsWith("#") ? colorToken : ("#" + colorToken);
                    return Color.parseColor(hex);
                } catch (Throwable ignored) {
                    return theme.primaryAccent;
                }
        }
    }

    public static Drawable buildAvatarFrameDrawable(Context ctx, String shape, String colorKey) {
        HerTokTheme theme = HerTokTheme.resolve(ctx);
        int mainColor = resolveFrameColor(colorKey, theme);
        return new FrameDrawable(shape, mainColor, theme.secondarySoft);
    }

    public static final class FrameDrawable extends Drawable {
        private final String shapeKey;
        private final int primaryColor;
        private final int secondaryColor;
        private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF ovalBounds = new RectF();

        public FrameDrawable(String shapeKey, int primaryColor, int secondaryColor) {
            this.shapeKey = shapeKey == null ? "none" : shapeKey;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.pen.setStyle(Paint.Style.STROKE);
            this.pen.setStrokeCap(Paint.Cap.ROUND);
            this.pen.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            if ("none".equals(shapeKey)) return;
            Rect bounds = getBounds();
            float side = Math.min(bounds.width(), bounds.height());
            if (side <= 2f) return;

            float strokeWidth = Math.max(2.6f, side * 0.068f);
            float cx = bounds.exactCenterX();
            float cy = bounds.exactCenterY();
            float half = side * 0.5f - strokeWidth * 0.65f;
            ovalBounds.set(cx - half, cy - half, cx + half, cy + half);

            pen.setStrokeWidth(strokeWidth);
            pen.setShader(new LinearGradient(
                    ovalBounds.left, ovalBounds.top, ovalBounds.right, ovalBounds.bottom,
                    primaryColor, secondaryColor, Shader.TileMode.CLAMP));

            if ("ring".equals(shapeKey)) {
                canvas.drawOval(ovalBounds, pen);
                pen.setShader(null);
                pen.setColor(0x99FFFFFF);
                pen.setStrokeWidth(strokeWidth * 0.36f);
                RectF glint = new RectF(ovalBounds);
                glint.inset(strokeWidth * 0.72f, strokeWidth * 0.72f);
                canvas.drawArc(glint, -60f, 95f, false, pen);
            } else if ("squircle".equals(shapeKey)) {
                float r = half * 0.52f;
                canvas.drawRoundRect(ovalBounds, r, r, pen);
                pen.setShader(null);
                pen.setColor((primaryColor & 0x00FFFFFF) | 0x55000000);
                pen.setStrokeWidth(Math.max(1.2f, strokeWidth * 0.35f));
                RectF inner = new RectF(ovalBounds);
                inner.inset(strokeWidth * 0.85f, strokeWidth * 0.85f);
                canvas.drawRoundRect(inner, Math.max(2f, r * 0.8f), Math.max(2f, r * 0.8f), pen);
            } else if ("hex".equals(shapeKey)) {
                // Octagram / Crystal bevel built from two orthogonal rotated rounded boxes
                float bevel = half * 0.82f;
                RectF box = new RectF(cx - bevel, cy - bevel, cx + bevel, cy + bevel);
                float r = bevel * 0.28f;
                canvas.drawRoundRect(box, r, r, pen);
                int save = canvas.save();
                canvas.rotate(45f, cx, cy);
                pen.setAlpha(185);
                canvas.drawRoundRect(box, r, r, pen);
                pen.setAlpha(255);
                canvas.restoreToCount(save);
            } else if ("wave".equals(shapeKey)) {
                // Six orbital sweeping arc petals cleanly spaced around circumference
                final int petals = 6;
                float sweep = 36f;
                float step = 360f / petals;
                for (int i = 0; i < petals; i++) {
                    float startAngle = i * step - sweep * 0.5f;
                    canvas.drawArc(ovalBounds, startAngle, sweep, false, pen);
                }
                pen.setShader(null);
                pen.setColor((primaryColor & 0x00FFFFFF) | 0x77000000);
                pen.setStrokeWidth(Math.max(1.4f, strokeWidth * 0.4f));
                RectF track = new RectF(ovalBounds);
                track.inset(strokeWidth * 0.8f, strokeWidth * 0.8f);
                canvas.drawOval(track, pen);
            }
        }

        @Override public void setAlpha(int alpha) { pen.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { pen.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
