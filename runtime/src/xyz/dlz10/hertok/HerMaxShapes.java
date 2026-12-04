/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.widget.OverScroller;
import java.util.Locale;

/**
 * Material You 3 UI primitives, flat/tonal squircle containers, and crisp vector Canvas icons.
 */
public final class HerMaxShapes {
    private HerMaxShapes() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(dpf(ctx, dp));
    }

    public static float dpf(Context ctx, float dp) {
        float scale = HerTokConfig.getUiZoomScale();
        return TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp * scale, ctx.getResources().getDisplayMetrics());
    }

    public static int rawDp(Context ctx, float dp) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, dp, ctx.getResources().getDisplayMetrics()));
    }

    public static final int POS_SINGLE = 0;
    public static final int POS_TOP = 1;
    public static final int POS_MID = 2;
    public static final int POS_BOT = 3;

    public static Drawable rounded(int bgColor, int strokeColor, float strokePx, float radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(bgColor);
        d.setCornerRadius(radiusPx);
        if ((strokeColor >>> 24) > 0 && strokePx > 0f) {
            d.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        }
        return d;
    }

    public static Drawable corners(
            int bgColor, int strokeColor, float strokePx,
            float tl, float tr, float br, float bl) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(bgColor);
        d.setCornerRadii(new float[]{tl, tl, tr, tr, br, br, bl, bl});
        if ((strokeColor >>> 24) > 0 && strokePx > 0f) {
            d.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        }
        return d;
    }

    public static Drawable pill(int bgColor, int strokeColor, float strokePx) {
        return rounded(bgColor, strokeColor, strokePx, 999f);
    }

    public static Drawable ripplePill(int bgColor, int rippleColor, int strokeColor, float strokePx) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), pill(bgColor, strokeColor, strokePx), null);
    }

    public static Drawable rippleRounded(
            int bgColor, int rippleColor, int strokeColor, float strokePx, float radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(rippleColor),
                rounded(bgColor, strokeColor, strokePx, radiusPx), null);
    }

    /** Authentic Android 16 Material You 3 Expressive segmented grouped list item background. */
    public static Drawable m3GroupItem(int bgColor, int rippleColor, int pos, float density) {
        float big = 22f * density;
        float small = 5f * density;
        float tl = (pos == POS_SINGLE || pos == POS_TOP) ? big : small;
        float tr = tl;
        float bl = (pos == POS_SINGLE || pos == POS_BOT) ? big : small;
        float br = bl;
        Drawable base = corners(bgColor, 0, 0f, tl, tr, br, bl);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, null);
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

    /**
     * HerStore radial-wash hero container mirroring `.detail-hero-card` on herstore.pages.dev:
     * base card surface + subtle corner radial glows + crisp hairline outline.
     */
    public static Drawable herStoreHeroDrawable(
            Context ctx, int baseBg, int accentGlow, int secondaryGlow, int strokeColor, float radiusPx) {
        final float strokePx = Math.max(2f, rawDp(ctx, 1f));
        return new Drawable() {
            private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint glow1 = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint glow2 = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rf = new RectF();
            private int lastW = -1, lastH = -1;

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                rf.set(b.left + strokePx * 0.5f, b.top + strokePx * 0.5f, b.right - strokePx * 0.5f, b.bottom - strokePx * 0.5f);
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    basePaint.setColor(baseBg);
                    int c1 = (accentGlow & 0x00FFFFFF) | 0x38000000;
                    int c2 = (secondaryGlow & 0x00FFFFFF) | 0x26000000;
                    glow1.setShader(new RadialGradient(
                            rf.right - rf.width() * 0.10f, rf.top + rf.height() * 0.12f,
                            Math.max(120f, rf.width() * 0.72f),
                            new int[]{c1, (c1 & 0x00FFFFFF)}, null, Shader.TileMode.CLAMP));
                    glow2.setShader(new RadialGradient(
                            rf.left + rf.width() * 0.08f, rf.bottom,
                            Math.max(120f, rf.width() * 0.62f),
                            new int[]{c2, (c2 & 0x00FFFFFF)}, null, Shader.TileMode.CLAMP));
                    strokePaint.setStyle(Paint.Style.STROKE);
                    strokePaint.setStrokeWidth(strokePx);
                    strokePaint.setColor(strokeColor);
                }
                canvas.drawRoundRect(rf, radiusPx, radiusPx, basePaint);
                canvas.drawRoundRect(rf, radiusPx, radiusPx, glow1);
                canvas.drawRoundRect(rf, radiusPx, radiusPx, glow2);
                if ((strokeColor >>> 24) > 0) {
                    canvas.drawRoundRect(rf, radiusPx, radiusPx, strokePaint);
                }
            }

            @Override public void setAlpha(int alpha) { basePaint.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { basePaint.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    public static Drawable topRoundedSheet(int bgColor, int strokeColor, float topRadiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setColor(bgColor);
        d.setCornerRadii(new float[]{
                topRadiusPx, topRadiusPx,
                topRadiusPx, topRadiusPx,
                0f, 0f,
                0f, 0f
        });
        if ((strokeColor >>> 24) > 0) {
            d.setStroke(1, strokeColor);
        }
        return d;
    }

    public static Drawable rippleSquircle(int bgColor, int rippleColor, int strokeColor, float radiusPx) {
        Drawable base = squircleCard(bgColor, strokeColor, radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), base, null);
    }

    /** Soft Material You 3 rounded icon container (circle or expressive squircle). */
    public static final class SoftEmblemDrawable extends Drawable {
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private boolean circle = true;

        public SoftEmblemDrawable(int fillColor, int strokeColor) {
            this(fillColor, strokeColor, false);
        }

        public SoftEmblemDrawable(int fillColor, int strokeColor, boolean circle) {
            this.circle = circle;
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
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rect.set(b.left + 1f, b.top + 1f, b.right - 1f, b.bottom - 1f);
            float rad = circle ? Math.min(rect.width(), rect.height()) * 0.5f : Math.min(rect.width(), rect.height()) * 0.34f;
            canvas.drawRoundRect(rect, rad, rad, fillPaint);
            if ((strokePaint.getColor() >>> 24) > 0) {
                canvas.drawRoundRect(rect, rad, rad, strokePaint);
            }
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            fillPaint.setColorFilter(colorFilter);
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Crisp Material Symbols Rounded-style vector icons drawn programmatically on Canvas. */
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
        public static final int ICON_SEARCH = 14;
        public static final int ICON_FIRE = 15;
        public static final int ICON_PALETTE = 16;
        public static final int ICON_EDIT = 17;
        public static final int ICON_HISTORY = 18;
        public static final int ICON_BOLT = 19;
        public static final int ICON_MUSIC = 20;
        public static final int ICON_EYE = 21;
        public static final int ICON_TUNE = 22;
        public static final int ICON_PLAY = 23;
        public static final int ICON_DOCK = 24;
        public static final int ICON_CLOUD = 25;
        public static final int ICON_CODE = 26;
        public static final int ICON_BOOK = 27;
        public static final int ICON_CLOSE = 28;
        public static final int ICON_CHECK = 29;
        public static final int ICON_CHEVRON = 30;
        public static final int ICON_INFO = 31;
        public static final int ICON_BRIGHTNESS = 32;
        public static final int ICON_VOLUME = 33;
        public static final int ICON_TAG = 34;
        public static final int ICON_LAYERS = 35;
        public static final int ICON_TRASH = 36;
        public static final int ICON_UP = 37;
        public static final int ICON_DOWN = 38;
        public static final int ICON_REFRESH = 39;
        public static final int ICON_LOCK = 40;
        public static final int ICON_CLOCK = 41;
        public static final int ICON_COPY = 42;
        public static final int ICON_SEND = 43;
        public static final int ICON_MOON = 44;
        public static final int ICON_SUN = 45;
        public static final int ICON_BELL = 46;
        public static final int ICON_CALENDAR = 47;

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
            p.setStrokeWidth(Math.max(2f, s * 0.088f));
            canvas.save();
            canvas.rotate(angleDeg, cx, cy);
            float u = s * 0.36f;

            switch (type) {
                case ICON_BACK: {
                    Path path = new Path();
                    path.moveTo(cx + u * 0.6f, cy);
                    path.lineTo(cx - u * 0.6f, cy);
                    path.moveTo(cx - u * 0.1f, cy - u * 0.52f);
                    path.lineTo(cx - u * 0.64f, cy);
                    path.lineTo(cx - u * 0.1f, cy + u * 0.52f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_CHEVRON: {
                    Path path = new Path();
                    path.moveTo(cx - u * 0.25f, cy - u * 0.52f);
                    path.lineTo(cx + u * 0.32f, cy);
                    path.lineTo(cx - u * 0.25f, cy + u * 0.52f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_CLOSE: {
                    canvas.drawLine(cx - u * 0.55f, cy - u * 0.55f, cx + u * 0.55f, cy + u * 0.55f, p);
                    canvas.drawLine(cx + u * 0.55f, cy - u * 0.55f, cx - u * 0.55f, cy + u * 0.55f, p);
                    break;
                }
                case ICON_CHECK: {
                    Path path = new Path();
                    path.moveTo(cx - u * 0.58f, cy + u * 0.04f);
                    path.lineTo(cx - u * 0.14f, cy + u * 0.48f);
                    path.lineTo(cx + u * 0.62f, cy - u * 0.42f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_UP: {
                    Path path = new Path();
                    path.moveTo(cx - u * 0.48f, cy + u * 0.22f);
                    path.lineTo(cx, cy - u * 0.32f);
                    path.lineTo(cx + u * 0.48f, cy + u * 0.22f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_DOWN: {
                    Path path = new Path();
                    path.moveTo(cx - u * 0.48f, cy - u * 0.22f);
                    path.lineTo(cx, cy + u * 0.32f);
                    path.lineTo(cx + u * 0.48f, cy - u * 0.22f);
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_PLUS: {
                    canvas.drawLine(cx - u * 0.65f, cy, cx + u * 0.65f, cy, p);
                    canvas.drawLine(cx, cy - u * 0.65f, cx, cy + u * 0.65f, p);
                    break;
                }
                case ICON_COG: {
                    canvas.drawCircle(cx, cy, u * 0.40f, p);
                    for (int i = 0; i < 6; i++) {
                        double a = i * Math.PI / 3.0;
                        float x1 = (float) (cx + u * 0.60f * Math.cos(a));
                        float y1 = (float) (cy + u * 0.60f * Math.sin(a));
                        float x2 = (float) (cx + u * 0.90f * Math.cos(a));
                        float y2 = (float) (cy + u * 0.90f * Math.sin(a));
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
                    path.moveTo(cx, cy - u * 0.84f);
                    path.lineTo(cx + u * 0.70f, cy - u * 0.50f);
                    path.lineTo(cx + u * 0.66f, cy + u * 0.16f);
                    path.quadTo(cx + u * 0.48f, cy + u * 0.66f, cx, cy + u * 0.86f);
                    path.quadTo(cx - u * 0.48f, cy + u * 0.66f, cx - u * 0.66f, cy + u * 0.16f);
                    path.lineTo(cx - u * 0.70f, cy - u * 0.50f);
                    path.close();
                    canvas.drawPath(path, p);
                    break;
                }
                case ICON_GLOBE: {
                    canvas.drawCircle(cx, cy, u * 0.80f, p);
                    canvas.drawOval(new RectF(cx - u * 0.38f, cy - u * 0.80f, cx + u * 0.38f, cy + u * 0.80f), p);
                    canvas.drawLine(cx - u * 0.78f, cy, cx + u * 0.78f, cy, p);
                    break;
                }
                case ICON_SEARCH: {
                    canvas.drawCircle(cx - u * 0.15f, cy - u * 0.15f, u * 0.52f, p);
                    canvas.drawLine(cx + u * 0.24f, cy + u * 0.24f, cx + u * 0.76f, cy + u * 0.76f, p);
                    break;
                }
                case ICON_FIRE: {
                    Path fire = new Path();
                    fire.moveTo(cx, cy - u * 0.86f);
                    fire.cubicTo(cx + u * 0.68f, cy - u * 0.34f, cx + u * 0.82f, cy + u * 0.30f, cx + u * 0.44f, cy + u * 0.70f);
                    fire.quadTo(cx, cy + u * 0.94f, cx - u * 0.44f, cy + u * 0.70f);
                    fire.cubicTo(cx - u * 0.82f, cy + u * 0.30f, cx - u * 0.48f, cy - u * 0.20f, cx, cy - u * 0.86f);
                    canvas.drawPath(fire, p);
                    break;
                }
                case ICON_PALETTE: {
                    canvas.drawCircle(cx, cy, u * 0.80f, p);
                    canvas.drawCircle(cx - u * 0.32f, cy - u * 0.24f, u * 0.10f, p);
                    canvas.drawCircle(cx + u * 0.28f, cy - u * 0.28f, u * 0.10f, p);
                    canvas.drawCircle(cx - u * 0.20f, cy + u * 0.30f, u * 0.10f, p);
                    canvas.drawCircle(cx + u * 0.30f, cy + u * 0.24f, u * 0.10f, p);
                    break;
                }
                case ICON_EDIT: {
                    Path pen = new Path();
                    pen.moveTo(cx - u * 0.66f, cy + u * 0.66f);
                    pen.lineTo(cx - u * 0.54f, cy + u * 0.20f);
                    pen.lineTo(cx + u * 0.34f, cy - u * 0.70f);
                    pen.lineTo(cx + u * 0.70f, cy - u * 0.34f);
                    pen.lineTo(cx - u * 0.20f, cy + u * 0.54f);
                    pen.close();
                    canvas.drawPath(pen, p);
                    break;
                }
                case ICON_HISTORY: {
                    canvas.drawArc(new RectF(cx - u * 0.74f, cy - u * 0.74f, cx + u * 0.74f, cy + u * 0.74f), -60, 290, false, p);
                    canvas.drawLine(cx, cy, cx, cy - u * 0.42f, p);
                    canvas.drawLine(cx, cy, cx + u * 0.34f, cy + u * 0.16f, p);
                    break;
                }
                case ICON_BOLT: {
                    Path bolt = new Path();
                    bolt.moveTo(cx + u * 0.14f, cy - u * 0.82f);
                    bolt.lineTo(cx - u * 0.50f, cy + u * 0.08f);
                    bolt.lineTo(cx + u * 0.05f, cy + u * 0.08f);
                    bolt.lineTo(cx - u * 0.14f, cy + u * 0.82f);
                    bolt.lineTo(cx + u * 0.50f, cy - u * 0.08f);
                    bolt.lineTo(cx - u * 0.05f, cy - u * 0.08f);
                    bolt.close();
                    canvas.drawPath(bolt, p);
                    break;
                }
                case ICON_MUSIC: {
                    canvas.drawCircle(cx - u * 0.34f, cy + u * 0.44f, u * 0.25f, p);
                    Path m = new Path();
                    m.moveTo(cx - u * 0.09f, cy + u * 0.40f);
                    m.lineTo(cx - u * 0.09f, cy - u * 0.68f);
                    m.lineTo(cx + u * 0.56f, cy - u * 0.40f);
                    canvas.drawPath(m, p);
                    break;
                }
                case ICON_EYE: {
                    Path eye = new Path();
                    eye.moveTo(cx - u * 0.84f, cy);
                    eye.quadTo(cx, cy - u * 0.70f, cx + u * 0.84f, cy);
                    eye.quadTo(cx, cy + u * 0.70f, cx - u * 0.84f, cy);
                    canvas.drawPath(eye, p);
                    canvas.drawCircle(cx, cy, u * 0.24f, p);
                    break;
                }
                case ICON_BADGE: {
                    // Hexagon award medal with inner star dot
                    Path medal = new Path();
                    for (int i = 0; i < 6; i++) {
                        double a = -Math.PI / 2.0 + i * Math.PI / 3.0;
                        float px = (float) (cx + u * 0.82f * Math.cos(a));
                        float py = (float) (cy + u * 0.82f * Math.sin(a));
                        if (i == 0) medal.moveTo(px, py);
                        else medal.lineTo(px, py);
                    }
                    medal.close();
                    canvas.drawPath(medal, p);
                    canvas.drawCircle(cx, cy, u * 0.26f, p);
                    break;
                }
                case ICON_TUNE: {
                    // 3 clean horizontal slider bars with knobs
                    float[] ys = new float[]{cy - u * 0.50f, cy, cy + u * 0.50f};
                    float[] ks = new float[]{cx - u * 0.28f, cx + u * 0.32f, cx - u * 0.10f};
                    for (int i = 0; i < 3; i++) {
                        canvas.drawLine(cx - u * 0.75f, ys[i], cx + u * 0.75f, ys[i], p);
                        canvas.drawCircle(ks[i], ys[i], u * 0.16f, p);
                    }
                    break;
                }
                case ICON_PLAY: {
                    Path tri = new Path();
                    tri.moveTo(cx - u * 0.42f, cy - u * 0.62f);
                    tri.lineTo(cx + u * 0.62f, cy);
                    tri.lineTo(cx - u * 0.42f, cy + u * 0.62f);
                    tri.close();
                    canvas.drawPath(tri, p);
                    break;
                }
                case ICON_DOCK: {
                    RectF frame = new RectF(cx - u * 0.78f, cy - u * 0.68f, cx + u * 0.78f, cy + u * 0.68f);
                    canvas.drawRoundRect(frame, u * 0.24f, u * 0.24f, p);
                    RectF pill = new RectF(cx - u * 0.48f, cy + u * 0.22f, cx + u * 0.48f, cy + u * 0.44f);
                    canvas.drawRoundRect(pill, u * 0.11f, u * 0.11f, p);
                    break;
                }
                case ICON_CLOUD: {
                    Path cl = new Path();
                    cl.moveTo(cx - u * 0.55f, cy + u * 0.38f);
                    cl.lineTo(cx + u * 0.52f, cy + u * 0.38f);
                    cl.cubicTo(cx + u * 0.84f, cy + u * 0.38f, cx + u * 0.86f, cy - u * 0.12f, cx + u * 0.46f, cy - u * 0.18f);
                    cl.cubicTo(cx + u * 0.38f, cy - u * 0.68f, cx - u * 0.28f, cy - u * 0.68f, cx - u * 0.38f, cy - u * 0.18f);
                    cl.cubicTo(cx - u * 0.84f, cy - u * 0.14f, cx - u * 0.86f, cy + u * 0.38f, cx - u * 0.55f, cy + u * 0.38f);
                    canvas.drawPath(cl, p);
                    break;
                }
                case ICON_CODE: {
                    Path left = new Path();
                    left.moveTo(cx - u * 0.32f, cy - u * 0.42f);
                    left.lineTo(cx - u * 0.74f, cy);
                    left.lineTo(cx - u * 0.32f, cy + u * 0.42f);
                    canvas.drawPath(left, p);
                    Path right = new Path();
                    right.moveTo(cx + u * 0.32f, cy - u * 0.42f);
                    right.lineTo(cx + u * 0.74f, cy);
                    right.lineTo(cx + u * 0.32f, cy + u * 0.42f);
                    canvas.drawPath(right, p);
                    canvas.drawLine(cx - u * 0.14f, cy + u * 0.52f, cx + u * 0.14f, cy - u * 0.52f, p);
                    break;
                }
                case ICON_BOOK: {
                    RectF pg = new RectF(cx - u * 0.66f, cy - u * 0.72f, cx + u * 0.66f, cy + u * 0.72f);
                    canvas.drawRoundRect(pg, u * 0.18f, u * 0.18f, p);
                    canvas.drawLine(cx - u * 0.32f, cy - u * 0.24f, cx + u * 0.32f, cy - u * 0.24f, p);
                    canvas.drawLine(cx - u * 0.32f, cy + u * 0.18f, cx + u * 0.18f, cy + u * 0.18f, p);
                    break;
                }
                case ICON_INFO: {
                    canvas.drawCircle(cx, cy, u * 0.78f, p);
                    canvas.drawLine(cx, cy - u * 0.10f, cx, cy + u * 0.38f, p);
                    canvas.drawPoint(cx, cy - u * 0.36f, p);
                    break;
                }
                case ICON_BRIGHTNESS: {
                    canvas.drawCircle(cx, cy, u * 0.38f, p);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4.0;
                        float x1 = (float) (cx + u * 0.58f * Math.cos(a));
                        float y1 = (float) (cy + u * 0.58f * Math.sin(a));
                        float x2 = (float) (cx + u * 0.84f * Math.cos(a));
                        float y2 = (float) (cy + u * 0.84f * Math.sin(a));
                        canvas.drawLine(x1, y1, x2, y2, p);
                    }
                    break;
                }
                case ICON_VOLUME: {
                    Path sp = new Path();
                    sp.moveTo(cx - u * 0.68f, cy - u * 0.26f);
                    sp.lineTo(cx - u * 0.32f, cy - u * 0.26f);
                    sp.lineTo(cx + u * 0.14f, cy - u * 0.64f);
                    sp.lineTo(cx + u * 0.14f, cy + u * 0.64f);
                    sp.lineTo(cx - u * 0.32f, cy + u * 0.26f);
                    sp.lineTo(cx - u * 0.68f, cy + u * 0.26f);
                    sp.close();
                    canvas.drawPath(sp, p);
                    canvas.drawArc(new RectF(cx + u * 0.22f, cy - u * 0.36f, cx + u * 0.64f, cy + u * 0.36f), -50, 100, false, p);
                    canvas.drawArc(new RectF(cx + u * 0.32f, cy - u * 0.58f, cx + u * 0.86f, cy + u * 0.58f), -55, 110, false, p);
                    break;
                }
                case ICON_TAG: {
                    Path tag = new Path();
                    tag.moveTo(cx - u * 0.72f, cy - u * 0.18f);
                    tag.lineTo(cx + u * 0.12f, cy - u * 0.74f);
                    tag.lineTo(cx + u * 0.72f, cy - u * 0.74f);
                    tag.lineTo(cx + u * 0.72f, cy - u * 0.14f);
                    tag.lineTo(cx - u * 0.12f, cy + u * 0.74f);
                    tag.close();
                    canvas.drawPath(tag, p);
                    canvas.drawCircle(cx + u * 0.36f, cy - u * 0.38f, u * 0.10f, p);
                    break;
                }
                case ICON_LAYERS: {
                    Path top = new Path();
                    top.moveTo(cx, cy - u * 0.68f);
                    top.lineTo(cx + u * 0.76f, cy - u * 0.22f);
                    top.lineTo(cx, cy + u * 0.24f);
                    top.lineTo(cx - u * 0.76f, cy - u * 0.22f);
                    top.close();
                    canvas.drawPath(top, p);
                    Path mid = new Path();
                    mid.moveTo(cx - u * 0.76f, cy + u * 0.18f);
                    mid.lineTo(cx, cy + u * 0.64f);
                    mid.lineTo(cx + u * 0.76f, cy + u * 0.18f);
                    canvas.drawPath(mid, p);
                    break;
                }
                case ICON_TRASH: {
                    canvas.drawLine(cx - u * 0.66f, cy - u * 0.44f, cx + u * 0.66f, cy - u * 0.44f, p);
                    canvas.drawLine(cx - u * 0.22f, cy - u * 0.68f, cx + u * 0.22f, cy - u * 0.68f, p);
                    RectF bin = new RectF(cx - u * 0.48f, cy - u * 0.36f, cx + u * 0.48f, cy + u * 0.68f);
                    canvas.drawRoundRect(bin, u * 0.14f, u * 0.14f, p);
                    break;
                }
                case ICON_REFRESH: {
                    canvas.drawArc(new RectF(cx - u * 0.68f, cy - u * 0.68f, cx + u * 0.68f, cy + u * 0.68f), -45, 270, false, p);
                    Path arr = new Path();
                    arr.moveTo(cx + u * 0.26f, cy - u * 0.76f);
                    arr.lineTo(cx + u * 0.62f, cy - u * 0.44f);
                    arr.lineTo(cx + u * 0.18f, cy - u * 0.32f);
                    canvas.drawPath(arr, p);
                    break;
                }
                case ICON_LOCK: {
                    canvas.drawArc(new RectF(cx - u * 0.42f, cy - u * 0.82f, cx + u * 0.42f, cy - u * 0.04f), 180, 180, false, p);
                    canvas.drawLine(cx - u * 0.42f, cy - u * 0.43f, cx - u * 0.42f, cy - u * 0.14f, p);
                    canvas.drawLine(cx + u * 0.42f, cy - u * 0.43f, cx + u * 0.42f, cy - u * 0.14f, p);
                    canvas.drawRoundRect(new RectF(cx - u * 0.62f, cy - u * 0.14f, cx + u * 0.62f, cy + u * 0.72f), u * 0.2f, u * 0.2f, p);
                    canvas.drawCircle(cx, cy + u * 0.28f, u * 0.08f, p);
                    break;
                }
                case ICON_CLOCK: {
                    canvas.drawCircle(cx, cy, u * 0.76f, p);
                    canvas.drawLine(cx, cy - u * 0.42f, cx, cy + u * 0.04f, p);
                    canvas.drawLine(cx, cy + u * 0.04f, cx + u * 0.34f, cy + u * 0.22f, p);
                    break;
                }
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
                case ICON_COPY: {
                    canvas.drawRoundRect(new RectF(cx - u * 0.25f, cy - u * 0.65f, cx + u * 0.65f, cy + u * 0.35f),
                            u * 0.18f, u * 0.18f, p);
                    Path back = new Path();
                    back.moveTo(cx - u * 0.25f, cy - u * 0.28f);
                    back.lineTo(cx - u * 0.58f, cy - u * 0.28f);
                    back.lineTo(cx - u * 0.58f, cy + u * 0.65f);
                    back.lineTo(cx + u * 0.28f, cy + u * 0.65f);
                    back.lineTo(cx + u * 0.28f, cy + u * 0.35f);
                    canvas.drawPath(back, p);
                    break;
                }
                case ICON_SEND: {
                    Path plane = new Path();
                    plane.moveTo(cx - u * 0.72f, cy - u * 0.62f);
                    plane.lineTo(cx + u * 0.80f, cy);
                    plane.lineTo(cx - u * 0.72f, cy + u * 0.62f);
                    plane.lineTo(cx - u * 0.38f, cy);
                    plane.close();
                    canvas.drawPath(plane, p);
                    canvas.drawLine(cx - u * 0.36f, cy, cx + u * 0.35f, cy, p);
                    break;
                }
                case ICON_MOON: {
                    Path moon = new Path();
                    moon.addArc(new RectF(cx - u * 0.74f, cy - u * 0.74f, cx + u * 0.74f, cy + u * 0.74f), 32f, 250f);
                    moon.quadTo(cx - u * 0.14f, cy + u * 0.14f, cx + u * 0.62f, cy + u * 0.38f);
                    canvas.drawPath(moon, p);
                    break;
                }
                case ICON_SUN: {
                    canvas.drawCircle(cx, cy, u * 0.36f, p);
                    for (int i = 0; i < 8; i++) {
                        double a = Math.toRadians(i * 45.0);
                        float x1 = cx + (float) Math.cos(a) * u * 0.60f;
                        float y1 = cy + (float) Math.sin(a) * u * 0.60f;
                        float x2 = cx + (float) Math.cos(a) * u * 0.84f;
                        float y2 = cy + (float) Math.sin(a) * u * 0.84f;
                        canvas.drawLine(x1, y1, x2, y2, p);
                    }
                    break;
                }
                case ICON_BELL: {
                    Path bell = new Path();
                    bell.moveTo(cx - u * 0.56f, cy + u * 0.36f);
                    bell.lineTo(cx - u * 0.56f, cy - u * 0.10f);
                    bell.cubicTo(cx - u * 0.56f, cy - u * 0.68f, cx + u * 0.56f, cy - u * 0.68f, cx + u * 0.56f, cy - u * 0.10f);
                    bell.lineTo(cx + u * 0.56f, cy + u * 0.36f);
                    bell.lineTo(cx + u * 0.72f, cy + u * 0.52f);
                    bell.lineTo(cx - u * 0.72f, cy + u * 0.52f);
                    bell.close();
                    canvas.drawPath(bell, p);
                    canvas.drawArc(new RectF(cx - u * 0.22f, cy + u * 0.44f, cx + u * 0.22f, cy + u * 0.82f), 0f, 180f, false, p);
                    break;
                }
                case ICON_CALENDAR: {
                    canvas.drawRoundRect(new RectF(cx - u * 0.72f, cy - u * 0.56f, cx + u * 0.72f, cy + u * 0.72f), u * 0.22f, u * 0.22f, p);
                    canvas.drawLine(cx - u * 0.72f, cy - u * 0.12f, cx + u * 0.72f, cy - u * 0.12f, p);
                    canvas.drawLine(cx - u * 0.34f, cy - u * 0.78f, cx - u * 0.34f, cy - u * 0.42f, p);
                    canvas.drawLine(cx + u * 0.34f, cy - u * 0.78f, cx + u * 0.34f, cy - u * 0.42f, p);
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

        @Override public void setAlpha(int alpha) {
            p.setAlpha(alpha);
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            p.setColorFilter(colorFilter);
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /**
     * Smooth Material You 3 Expressive Full-Spectrum Color Picker (Hue bar + Saturation/Value bar).
     * Lets the user pick ANY color smoothly by dragging, with zero hex typing required.
     */
    public static final class ColorSpectrumBar extends View {
        public interface OnColorPicked {
            void onPick(int argb, boolean isFinal);
        }

        private static final int[] HUE_STOPS = {
            0xFFFF3B30, 0xFFFF9500, 0xFFFFCC00, 0xFF34C759,
            0xFF00C7BE, 0xFF007AFF, 0xFF5856D6, 0xFFAF52DE, 0xFFFF2D55, 0xFFFF3B30
        };

        private final float d;
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF trackRect = new RectF();
        private float hue = 215f;
        private float sat = 0.72f;
        private float val = 0.94f;
        private boolean satMode = false;
        private OnColorPicked listener;

        public ColorSpectrumBar(Context ctx, boolean satMode) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.satMode = satMode;
            thumbStroke.setStyle(Paint.Style.STROKE);
            thumbStroke.setColor(0xFFFFFFFF);
            thumbStroke.setStrokeWidth(3f * d);
        }

        public void setOnColorPicked(OnColorPicked l) {
            this.listener = l;
        }

        public void setColor(int argb) {
            float[] hsv = new float[3];
            Color.colorToHSV(argb | 0xFF000000, hsv);
            hue = hsv[0];
            sat = Math.max(0.08f, hsv[1]);
            val = Math.max(0.45f, hsv[2]);
            invalidate();
        }

        public void setHueOnly(float newHue) {
            this.hue = newHue;
            invalidate();
        }

        public int currentColor() {
            return Color.HSVToColor(new float[]{hue, sat, val});
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 4 || h <= 4) return;
            float pad = 14f * d;
            float barH = 14f * d;
            float cy = h * 0.5f;
            trackRect.set(pad, cy - barH * 0.5f, w - pad, cy + barH * 0.5f);

            if (!satMode) {
                trackPaint.setShader(new LinearGradient(
                        trackRect.left, 0f, trackRect.right, 0f,
                        HUE_STOPS, null, Shader.TileMode.CLAMP));
            } else {
                int lo = Color.HSVToColor(new float[]{hue, 0.12f, 0.94f});
                int hi = Color.HSVToColor(new float[]{hue, 0.95f, 0.96f});
                trackPaint.setShader(new LinearGradient(
                        trackRect.left, 0f, trackRect.right, 0f,
                        lo, hi, Shader.TileMode.CLAMP));
            }
            canvas.drawRoundRect(trackRect, barH * 0.5f, barH * 0.5f, trackPaint);

            float frac = !satMode ? (hue / 360f) : ((sat - 0.12f) / 0.83f);
            frac = Math.max(0f, Math.min(1f, frac));
            float tx = trackRect.left + frac * trackRect.width();
            thumbFill.setColor(currentColor());
            canvas.drawCircle(tx, cy, 12f * d, thumbFill);
            canvas.drawCircle(tx, cy, 12f * d, thumbStroke);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE || act == MotionEvent.ACTION_UP) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                float pad = 14f * d;
                float span = Math.max(1f, getWidth() - pad * 2f);
                float frac = Math.max(0f, Math.min(1f, (ev.getX() - pad) / span));
                if (!satMode) {
                    hue = frac * 359.5f;
                } else {
                    sat = 0.12f + frac * 0.83f;
                }
                invalidate();
                if (listener != null) {
                    listener.onPick(currentColor(), act == MotionEvent.ACTION_UP);
                }
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    /**
     * Genuine Android 16 Material You 3 Expressive Slider:
     * Thick 12dp rounded active track, subtle gap around a crisp vertical pill handle,
     * end-stop indicator dot, haptic step ticks, and zero allocations in onDraw().
     */
    public static final class ExpressiveSlider extends View {
        public interface OnValueChange {
            void onChanged(int value);
        }

        private final float d;
        private final int minVal;
        private final int maxVal;
        private int currentVal;
        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF activeRect = new RectF();
        private final RectF inactiveRect = new RectF();
        private final RectF handleRect = new RectF();
        private OnValueChange listener;
        private boolean dragging = false;

        public ExpressiveSlider(Context ctx, HerTokTheme theme, int minVal, int maxVal, int initial) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.minVal = minVal;
            this.maxVal = Math.max(minVal + 1, maxVal);
            this.currentVal = Math.max(minVal, Math.min(this.maxVal, initial));
            activePaint.setColor(theme.primaryAccent);
            inactivePaint.setColor(theme.surfaceElevated);
            handlePaint.setColor(theme.primaryAccent);
            dotPaint.setColor((theme.primaryAccent & 0x00FFFFFF) | 0x88000000);
        }

        public void setOnValueChange(OnValueChange l) {
            this.listener = l;
        }

        public int getValue() {
            return currentVal;
        }

        public void setValue(int v) {
            int clamped = Math.max(minVal, Math.min(maxVal, v));
            if (clamped != currentVal) {
                currentVal = clamped;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 8 || h <= 8) return;

            float pad = 10f * d;
            float cy = h * 0.5f;
            float span = Math.max(1f, w - pad * 2f);
            float frac = (currentVal - minVal) / (float) (maxVal - minVal);
            float hx = pad + frac * span;

            float activeH = 12f * d;
            float inactiveH = 9f * d;
            float handleW = dragging ? 5.5f * d : 4.2f * d;
            float handleH = dragging ? 30f * d : 26f * d;
            float gap = 5.5f * d;

            // Active track (left of handle)
            float actRight = hx - handleW * 0.5f - gap;
            if (actRight > pad + 2f * d) {
                activeRect.set(pad, cy - activeH * 0.5f, actRight, cy + activeH * 0.5f);
                canvas.drawRoundRect(activeRect, activeH * 0.5f, activeH * 0.5f, activePaint);
            }

            // Inactive track (right of handle)
            float inactLeft = hx + handleW * 0.5f + gap;
            if (inactLeft < w - pad - 2f * d) {
                inactiveRect.set(inactLeft, cy - inactiveH * 0.5f, w - pad, cy + inactiveH * 0.5f);
                canvas.drawRoundRect(inactiveRect, inactiveH * 0.5f, inactiveH * 0.5f, inactivePaint);
                // M3 Expressive end-stop dot
                canvas.drawCircle(w - pad - inactiveH * 0.5f, cy, 2.1f * d, dotPaint);
            }

            // Vertical pill handle
            handleRect.set(hx - handleW * 0.5f, cy - handleH * 0.5f, hx + handleW * 0.5f, cy + handleH * 0.5f);
            canvas.drawRoundRect(handleRect, handleW * 0.5f, handleW * 0.5f, handlePaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                float pad = 10f * d;
                float span = Math.max(1f, getWidth() - pad * 2f);
                float frac = Math.max(0f, Math.min(1f, (ev.getX() - pad) / span));
                int next = minVal + Math.round(frac * (maxVal - minVal));
                if (next != currentVal) {
                    currentVal = next;
                    HerMotion.hapticTick(this);
                    if (listener != null) listener.onChanged(currentVal);
                }
                invalidate();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                dragging = false;
                invalidate();
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }

    /**
     * Smooth cyclic 60/120Hz roller wheel for the Material You 3 Time Picker (hours 00-23 / minutes 00-59).
     * Zero allocations in onDraw(), supports drag, fling momentum, tap +/-1 stepping, and haptic ticks.
     */
    public static final class TimeWheelView extends View {
        public interface OnValuePicked {
            void onChange(int value);
        }

        private final float d;
        private final int count; // 24 or 60
        private final float rowH;
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pillRect = new RectF();
        private final OverScroller scroller;
        private final int activeColor;
        private final int mutedColor;
        private final String[] labels;

        private VelocityTracker vt;
        private float scrollY; // continuous pixels, index = scrollY / rowH
        private float lastTouchY;
        private float downTouchY;
        private boolean moved;
        private int lastReportedVal = -1;
        private OnValuePicked listener;

        public TimeWheelView(Context ctx, HerTokTheme theme, int count, int initialValue) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.count = Math.max(1, count);
            this.rowH = 44f * d;
            this.scroller = new OverScroller(ctx);
            this.activeColor = theme.onPrimaryContainer;
            this.mutedColor = theme.textSecondary;
            this.pillPaint.setColor(theme.primaryContainer);
            this.textPaint.setTextAlign(Paint.Align.CENTER);
            this.textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

            this.labels = new String[this.count];
            for (int i = 0; i < this.count; i++) {
                this.labels[i] = String.format(Locale.US, "%02d", i);
            }
            int norm = ((initialValue % this.count) + this.count) % this.count;
            this.scrollY = norm * rowH;
            this.lastReportedVal = norm;
        }

        public void setOnValuePicked(OnValuePicked l) {
            this.listener = l;
        }

        public int getValue() {
            int raw = Math.round(scrollY / rowH);
            return ((raw % count) + count) % count;
        }

        public void setValueAnimated(int target) {
            int norm = ((target % count) + count) % count;
            int cur = getValue();
            int diff = norm - cur;
            if (diff > count / 2) diff -= count;
            if (diff < -count / 2) diff += count;
            scroller.forceFinished(true);
            scroller.startScroll(0, Math.round(scrollY), 0, Math.round(diff * rowH), 260);
            postInvalidateOnAnimation();
        }

        private void notifyIfChanged(boolean haptic) {
            int v = getValue();
            if (v != lastReportedVal) {
                lastReportedVal = v;
                if (haptic) HerMotion.hapticTick(this);
                if (listener != null) listener.onChange(v);
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 4 || h <= 4) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;

            // Center selection pill
            float pillMargin = 8f * d;
            pillRect.set(pillMargin, cy - rowH * 0.48f, w - pillMargin, cy + rowH * 0.48f);
            canvas.drawRoundRect(pillRect, 16f * d, 16f * d, pillPaint);

            float exactIdx = scrollY / rowH;
            int centerInt = Math.round(exactIdx);
            for (int delta = -3; delta <= 3; delta++) {
                int slot = centerInt + delta;
                float dist = slot - exactIdx;
                float y = cy + dist * rowH;
                if (y < -rowH || y > h + rowH) continue;

                float absDist = Math.abs(dist);
                float t = Math.max(0f, 1f - absDist * 0.45f);
                float sp = 14f + 13f * Math.max(0f, 1f - absDist * 0.65f);
                textPaint.setTextSize(sp * d);

                int idx = ((slot % count) + count) % count;
                int baseCol = absDist < 0.42f ? activeColor : mutedColor;
                int alpha = Math.max(38, Math.min(255, Math.round(255f * (absDist < 0.42f ? 1f : (0.72f * t)))));
                textPaint.setColor((baseCol & 0x00FFFFFF) | (alpha << 24));

                Paint.FontMetrics fm = textPaint.getFontMetrics();
                float baseline = y - (fm.ascent + fm.descent) * 0.5f;
                canvas.drawText(labels[idx], cx, baseline, textPaint);
            }
        }

        @Override
        public void computeScroll() {
            if (scroller.computeScrollOffset()) {
                scrollY = scroller.getCurrY();
                notifyIfChanged(true);
                postInvalidateOnAnimation();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            if (vt == null) vt = VelocityTracker.obtain();
            vt.addMovement(ev);

            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                scroller.forceFinished(true);
                lastTouchY = ev.getY();
                downTouchY = lastTouchY;
                moved = false;
                return true;
            } else if (act == MotionEvent.ACTION_MOVE) {
                float y = ev.getY();
                float dy = lastTouchY - y;
                if (Math.abs(y - downTouchY) > 4f * d) moved = true;
                scrollY += dy;
                lastTouchY = y;
                notifyIfChanged(true);
                invalidate();
                return true;
            } else if (act == MotionEvent.ACTION_UP || act == MotionEvent.ACTION_CANCEL) {
                if (!moved && act == MotionEvent.ACTION_UP) {
                    float cy = getHeight() * 0.5f;
                    float offset = ev.getY() - cy;
                    if (Math.abs(offset) > rowH * 0.45f) {
                        int step = offset > 0f ? 1 : -1;
                        setValueAnimated(getValue() + step);
                    }
                } else {
                    vt.computeCurrentVelocity(1000);
                    float vy = -vt.getYVelocity();
                    if (Math.abs(vy) > 180f) {
                        int startY = Math.round(scrollY);
                        int estDelta = Math.round(vy * 0.24f);
                        int snappedEnd = Math.round((startY + estDelta) / rowH) * Math.round(rowH);
                        scroller.startScroll(0, startY, 0, snappedEnd - startY, 340);
                    } else {
                        int startY = Math.round(scrollY);
                        int snappedEnd = Math.round(scrollY / rowH) * Math.round(rowH);
                        scroller.startScroll(0, startY, 0, snappedEnd - startY, 180);
                    }
                    postInvalidateOnAnimation();
                }
                if (vt != null) {
                    vt.recycle();
                    vt = null;
                }
                return true;
            }
            return super.onTouchEvent(ev);
        }
    }
}
