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

    public static float styleCardRadiusPx(HerTokTheme theme, float density) {
        if (theme != null && theme.isMinimal()) return 12f * density;
        if (theme != null && theme.isIosGlass()) return 16f * density;
        return 22f * density;
    }

    public static int styleGroupGapPx(HerTokTheme theme, float density) {
        if (theme != null && (theme.isIosGlass() || theme.isMinimal())) return 0;
        return Math.round(2f * density);
    }

    /** Style-aware grouped row background supporting Material You, iOS 26 insetGrouped, and Minimal Linear cards. */
    public static Drawable styleGroupItem(HerTokTheme theme, int pos, float density) {
        return styleGroupItem(theme, pos, density, 16f);
    }

    public static Drawable styleGroupItem(HerTokTheme theme, int pos, float density, float dividerInsetDp) {
        if (theme == null || theme.isMaterialYou()) {
            int bg = theme != null ? theme.surfaceCard : 0xFF1C1E22;
            int rip = theme != null ? theme.ripple : 0x26FFFFFF;
            return m3GroupItem(bg, rip, pos, density);
        }
        boolean hasTop = (pos == POS_SINGLE || pos == POS_TOP);
        boolean hasBot = (pos == POS_SINGLE || pos == POS_BOT);
        float rad = theme.isMinimal() ? 12f * density : 16f * density;
        float tl = hasTop ? rad : 0f;
        float tr = tl;
        float bl = hasBot ? rad : 0f;
        float br = bl;
        float divInsetPx = dividerInsetDp * density;
        Drawable base = theme.isMinimal()
                ? minimalGroupDrawable(theme.surfaceCard, theme.strokeSubtle, theme.dividerColor, density,
                        hasTop, hasBot, tl, tr, br, bl, divInsetPx)
                : iosInsetGroupDrawable(theme.surfaceCard, theme.strokeSubtle, theme.dividerColor, theme.isDark, density,
                        hasTop, hasBot, tl, tr, br, bl, divInsetPx);
        Drawable mask = corners(0xFFFFFFFF, 0, 0f, tl, tr, br, bl);
        return new RippleDrawable(ColorStateList.valueOf(theme.ripple), base, mask);
    }

    private static Drawable iosInsetGroupDrawable(
            int bgColor, int strokeColor, int dividerColor, boolean isDark, float density,
            boolean hasTop, boolean hasBot,
            float tl, float tr, float br, float bl, float divInsetPx) {
        final float strokePx = Math.max(1f, 0.65f * density);
        final float sepPx = Math.max(1f, 0.55f * density);
        final float[] radii = new float[]{tl, tl, tr, tr, br, br, bl, bl};
        return new Drawable() {
            private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint rimP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sepP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final Path scratchPath = new Path();
            private final RectF rf = new RectF();
            private final RectF scratchArc = new RectF();
            private int lastW = -1, lastH = -1;

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    rf.set(b.left, b.top, b.right, b.bottom);
                    path.reset();
                    path.addRoundRect(rf, radii, Path.Direction.CW);
                    fillP.setColor(bgColor);
                    rimP.setStyle(Paint.Style.STROKE);
                    rimP.setStrokeWidth(strokePx);
                    int topGlow = isDark ? 0x52FFFFFF : 0xD2FFFFFF;
                    int midEdge = (strokeColor & 0x00FFFFFF) | (isDark ? 0x1A000000 : 0x1C000000);
                    int botGlow = isDark ? 0x26FFFFFF : 0x50FFFFFF;
                    rimP.setShader(new LinearGradient(
                            rf.left, rf.top, rf.right, rf.bottom,
                            new int[]{hasTop ? topGlow : midEdge, midEdge, hasBot ? botGlow : midEdge},
                            new float[]{0f, 0.48f, 1f},
                            Shader.TileMode.CLAMP));
                    sepP.setColor(dividerColor);
                }
                canvas.drawPath(path, fillP);
                drawGroupBorderAndDivider(canvas, b, strokePx, divInsetPx, sepPx,
                        hasTop, hasBot, tl, tr, br, bl, rimP, sepP, false,
                        scratchPath, scratchArc, rf, radii);
            }

            @Override public void setAlpha(int alpha) { fillP.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fillP.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private static Drawable minimalGroupDrawable(
            int bgColor, int strokeColor, int dividerColor, float density,
            boolean hasTop, boolean hasBot,
            float tl, float tr, float br, float bl, float divInsetPx) {
        final float strokePx = Math.max(1f, 0.85f * density);
        final float sepPx = Math.max(1f, 0.7f * density);
        final float[] radii = new float[]{tl, tl, tr, tr, br, br, bl, bl};
        return new Drawable() {
            private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint lineP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sepP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final Path scratchPath = new Path();
            private final RectF rf = new RectF();
            private final RectF scratchArc = new RectF();
            private int lastW = -1, lastH = -1;

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    rf.set(b.left, b.top, b.right, b.bottom);
                    path.reset();
                    path.addRoundRect(rf, radii, Path.Direction.CW);
                    fillP.setColor(bgColor);
                    lineP.setStyle(Paint.Style.STROKE);
                    lineP.setStrokeWidth(strokePx);
                    lineP.setStrokeCap(Paint.Cap.ROUND);
                    lineP.setColor(strokeColor);
                    sepP.setColor(dividerColor);
                }
                canvas.drawPath(path, fillP);
                drawGroupBorderAndDivider(canvas, b, strokePx, divInsetPx, sepPx,
                        hasTop, hasBot, tl, tr, br, bl, lineP, sepP, true,
                        scratchPath, scratchArc, rf, radii);
            }

            @Override public void setAlpha(int alpha) { fillP.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fillP.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private static void drawGroupBorderAndDivider(
            Canvas canvas, Rect b, float strokePx, float divInsetPx, float sepPx,
            boolean hasTop, boolean hasBot, float tl, float tr, float br, float bl,
            Paint strokeP, Paint sepP, boolean drawFullRoundStrokeForSingle,
            Path scratchPath, RectF scratchArc, RectF scratchRf, float[] scratchRad) {
        float half = strokePx * 0.5f;
        float l = b.left + half;
        float t = b.top + half;
        float r = b.right - half;
        float bt = b.bottom - half;

        if (hasTop && hasBot) {
            scratchRf.set(l, t, r, bt);
            scratchRad[0] = scratchRad[1] = tl;
            scratchRad[2] = scratchRad[3] = tr;
            scratchRad[4] = scratchRad[5] = br;
            scratchRad[6] = scratchRad[7] = bl;
            scratchPath.reset();
            scratchPath.addRoundRect(scratchRf, scratchRad, Path.Direction.CW);
            canvas.drawPath(scratchPath, strokeP);
            return;
        }

        if (hasTop) {
            float rL = Math.max(0f, tl);
            float rR = Math.max(0f, tr);
            scratchPath.reset();
            scratchPath.moveTo(l, b.bottom);
            if (rL > 0.5f) {
                scratchPath.lineTo(l, t + rL);
                scratchArc.set(l, t, l + 2f * rL, t + 2f * rL);
                scratchPath.arcTo(scratchArc, 180f, 90f, false);
            } else {
                scratchPath.lineTo(l, t);
            }
            if (rR > 0.5f) {
                scratchPath.lineTo(r - rR, t);
                scratchArc.set(r - 2f * rR, t, r, t + 2f * rR);
                scratchPath.arcTo(scratchArc, 270f, 90f, false);
            } else {
                scratchPath.lineTo(r, t);
            }
            scratchPath.lineTo(r, b.bottom);
            canvas.drawPath(scratchPath, strokeP);
        } else if (hasBot) {
            float rL = Math.max(0f, bl);
            float rR = Math.max(0f, br);
            scratchPath.reset();
            scratchPath.moveTo(l, b.top);
            if (rL > 0.5f) {
                scratchPath.lineTo(l, bt - rL);
                scratchArc.set(l, bt - 2f * rL, l + 2f * rL, bt);
                scratchPath.arcTo(scratchArc, 180f, -90f, false);
            } else {
                scratchPath.lineTo(l, bt);
            }
            if (rR > 0.5f) {
                scratchPath.lineTo(r - rR, bt);
                scratchArc.set(r - 2f * rR, bt - 2f * rR, r, bt);
                scratchPath.arcTo(scratchArc, 90f, -90f, false);
            } else {
                scratchPath.lineTo(r, bt);
            }
            scratchPath.lineTo(r, b.top);
            canvas.drawPath(scratchPath, strokeP);
        } else {
            canvas.drawLine(l, b.top, l, b.bottom, strokeP);
            canvas.drawLine(r, b.top, r, b.bottom, strokeP);
        }

        if (!hasBot) {
            float divY = b.bottom - sepPx;
            canvas.drawRect(b.left + divInsetPx, Math.max(b.top, divY), b.right - Math.max(half, 1f), b.bottom, sepP);
        }
    }

    public static Drawable iosGlassCorners(
            int bgColor, int strokeColor, boolean isDark, float density,
            float tl, float tr, float br, float bl) {
        final float strokePx = Math.max(1f, 0.9f * density);
        final float[] radii = new float[]{tl, tl, tr, tr, br, br, bl, bl};
        return new Drawable() {
            private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint sheenP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint strokeP = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            private final RectF rf = new RectF();
            private int lastW = -1, lastH = -1;

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                if (b.width() <= 0 || b.height() <= 0) return;
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    float half = strokePx * 0.5f;
                    rf.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
                    path.reset();
                    path.addRoundRect(rf, radii, Path.Direction.CW);
                    fillP.setColor(bgColor);
                    int topHighlight = isDark ? 0x26FFFFFF : 0x62FFFFFF;
                    int botShade = isDark ? 0x0A000000 : 0x04000000;
                    sheenP.setShader(new LinearGradient(
                            0f, rf.top, 0f, rf.bottom,
                            topHighlight, botShade, Shader.TileMode.CLAMP));
                    strokeP.setStyle(Paint.Style.STROKE);
                    strokeP.setStrokeWidth(strokePx);
                    int hi = isDark ? 0x62FFFFFF : 0xC8FFFFFF;
                    int mid = (strokeColor & 0x00FFFFFF) | 0x1E000000;
                    int lo = isDark ? 0x2EFFFFFF : 0x48FFFFFF;
                    strokeP.setShader(new LinearGradient(
                            rf.left, rf.top, rf.right, rf.bottom,
                            new int[]{hi, mid, lo},
                            new float[]{0f, 0.48f, 1f},
                            Shader.TileMode.CLAMP));
                }
                canvas.drawPath(path, fillP);
                canvas.drawPath(path, sheenP);
                canvas.drawPath(path, strokeP);
            }

            @Override public void setAlpha(int alpha) { fillP.setAlpha(alpha); }
            @Override public void setColorFilter(ColorFilter cf) { fillP.setColorFilter(cf); }
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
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

    /** Soft Material You 3 / Apple iOS rich-gradient squircle / M3 Scallop icon container. */
    public static final class SoftEmblemDrawable extends Drawable {
        public static final int SHAPE_ROUND_RECT = 0;
        public static final int SHAPE_M3_SCALLOP = 1;

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path scallopPath = new Path();
        private float cornerFrac = 0.34f;
        private boolean iosSheen = false;
        private int shapeMode = SHAPE_ROUND_RECT;
        private int baseColor;
        private int lastW = -1, lastH = -1;

        public SoftEmblemDrawable(int fillColor, int strokeColor) {
            this(fillColor, strokeColor, false);
        }

        public SoftEmblemDrawable(int fillColor, int strokeColor, boolean circle) {
            this.cornerFrac = circle ? 0.50f : 0.30f;
            this.baseColor = fillColor;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(strokeColor);
            strokePaint.setStrokeWidth(2f);
        }

        public SoftEmblemDrawable(int fillColor, int strokeColor, float cornerFrac, boolean iosSheen) {
            this.cornerFrac = cornerFrac;
            this.iosSheen = iosSheen;
            this.baseColor = fillColor;
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(fillColor);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setColor(strokeColor);
            strokePaint.setStrokeWidth(1.4f);
        }

        public static SoftEmblemDrawable m3Scallop(int fillColor, int strokeColor) {
            SoftEmblemDrawable d = new SoftEmblemDrawable(fillColor, strokeColor, 0.5f, false);
            d.shapeMode = SHAPE_M3_SCALLOP;
            return d;
        }

        public void setColors(int fillColor, int strokeColor) {
            this.baseColor = fillColor;
            this.lastH = -1;
            fillPaint.setShader(null);
            fillPaint.setColor(fillColor);
            strokePaint.setColor(strokeColor);
            invalidateSelf();
        }

        private static int blendRgb(int c1, int c2, float ratio) {
            float inv = 1f - ratio;
            int a = Math.round(Color.alpha(c1) * inv + Color.alpha(c2) * ratio);
            int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
            int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
            int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
            return Color.argb(a, r, g, b);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            rect.set(b.left + 1f, b.top + 1f, b.right - 1f, b.bottom - 1f);
            if (shapeMode == SHAPE_M3_SCALLOP) {
                if (b.width() != lastW || b.height() != lastH) {
                    lastW = b.width();
                    lastH = b.height();
                    scallopPath.reset();
                    float cx = rect.centerX(), cy = rect.centerY();
                    float r = Math.min(rect.width(), rect.height()) * 0.5f;
                    int lobes = 8;
                    float rIn = r * 0.87f;
                    float rOut = r * 1.00f;
                    for (int i = 0; i < lobes; i++) {
                        double a0 = -Math.PI / 2.0 + i * (2.0 * Math.PI / lobes);
                        double am = a0 + Math.PI / lobes;
                        double a1 = a0 + 2.0 * Math.PI / lobes;
                        float x0 = cx + (float) (rIn * Math.cos(a0));
                        float y0 = cy + (float) (rIn * Math.sin(a0));
                        float xm = cx + (float) (rOut * Math.cos(am));
                        float ym = cy + (float) (rOut * Math.sin(am));
                        float x1 = cx + (float) (rIn * Math.cos(a1));
                        float y1 = cy + (float) (rIn * Math.sin(a1));
                        float qx = 2f * xm - 0.5f * (x0 + x1);
                        float qy = 2f * ym - 0.5f * (y0 + y1);
                        if (i == 0) scallopPath.moveTo(x0, y0);
                        scallopPath.quadTo(qx, qy, x1, y1);
                    }
                    scallopPath.close();
                }
                canvas.drawPath(scallopPath, fillPaint);
                if ((strokePaint.getColor() >>> 24) > 0) {
                    canvas.drawPath(scallopPath, strokePaint);
                }
                return;
            }
            float rad = Math.min(rect.width(), rect.height()) * cornerFrac;
            if (iosSheen && b.height() != lastH) {
                lastH = b.height();
                int topCol = blendRgb(baseColor, 0xFFFFFFFF, 0.22f);
                int botCol = blendRgb(baseColor, 0xFF000000, 0.16f);
                fillPaint.setShader(new LinearGradient(
                        0f, rect.top, 0f, rect.bottom, topCol, botCol, Shader.TileMode.CLAMP));
                sheenPaint.setShader(new LinearGradient(
                        0f, rect.top, 0f, rect.bottom,
                        new int[]{0x44FFFFFF, 0x06FFFFFF, 0x10000000},
                        new float[]{0f, 0.48f, 1f}, Shader.TileMode.CLAMP));
            }
            canvas.drawRoundRect(rect, rad, rad, fillPaint);
            if (iosSheen) {
                canvas.drawRoundRect(rect, rad, rad, sheenPaint);
            }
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

    /** Authentic iOS 26 Settings multi-gradient app-icon squircle badge + top specular rim. */
    public static Drawable iosTileDrawable(int fillColor) {
        return new SoftEmblemDrawable(fillColor, 0x36FFFFFF, 0.26f, true);
    }

    /** Flagship vector icon Drawable backed by precision bezier paths in {@link HerVectorIcons}. */
    public static final class GlyphDrawable extends Drawable {
        public static final int ICON_BACK = HerVectorIcons.ICON_BACK;
        public static final int ICON_COG = HerVectorIcons.ICON_COG;
        public static final int ICON_DOWNLOAD = HerVectorIcons.ICON_DOWNLOAD;
        public static final int ICON_SHIELD = HerVectorIcons.ICON_SHIELD;
        public static final int ICON_GLOBE = HerVectorIcons.ICON_GLOBE;
        public static final int ICON_BADGE = HerVectorIcons.ICON_BADGE;
        public static final int ICON_SPARK = HerVectorIcons.ICON_SPARK;
        public static final int ICON_HEART = HerVectorIcons.ICON_HEART;
        public static final int ICON_PLUS = HerVectorIcons.ICON_PLUS;
        public static final int ICON_HOME = HerVectorIcons.ICON_HOME;
        public static final int ICON_FRIENDS = HerVectorIcons.ICON_FRIENDS;
        public static final int ICON_INBOX = HerVectorIcons.ICON_INBOX;
        public static final int ICON_PROFILE = HerVectorIcons.ICON_PROFILE;
        public static final int ICON_SEARCH = HerVectorIcons.ICON_SEARCH;
        public static final int ICON_FIRE = HerVectorIcons.ICON_FIRE;
        public static final int ICON_PALETTE = HerVectorIcons.ICON_PALETTE;
        public static final int ICON_EDIT = HerVectorIcons.ICON_EDIT;
        public static final int ICON_HISTORY = HerVectorIcons.ICON_HISTORY;
        public static final int ICON_BOLT = HerVectorIcons.ICON_BOLT;
        public static final int ICON_MUSIC = HerVectorIcons.ICON_MUSIC;
        public static final int ICON_EYE = HerVectorIcons.ICON_EYE;
        public static final int ICON_TUNE = HerVectorIcons.ICON_TUNE;
        public static final int ICON_PLAY = HerVectorIcons.ICON_PLAY;
        public static final int ICON_DOCK = HerVectorIcons.ICON_DOCK;
        public static final int ICON_CLOUD = HerVectorIcons.ICON_CLOUD;
        public static final int ICON_CODE = HerVectorIcons.ICON_CODE;
        public static final int ICON_BOOK = HerVectorIcons.ICON_BOOK;
        public static final int ICON_CLOSE = HerVectorIcons.ICON_CLOSE;
        public static final int ICON_CHECK = HerVectorIcons.ICON_CHECK;
        public static final int ICON_CHEVRON = HerVectorIcons.ICON_CHEVRON;
        public static final int ICON_INFO = HerVectorIcons.ICON_INFO;
        public static final int ICON_BRIGHTNESS = HerVectorIcons.ICON_BRIGHTNESS;
        public static final int ICON_VOLUME = HerVectorIcons.ICON_VOLUME;
        public static final int ICON_TAG = HerVectorIcons.ICON_TAG;
        public static final int ICON_LAYERS = HerVectorIcons.ICON_LAYERS;
        public static final int ICON_TRASH = HerVectorIcons.ICON_TRASH;
        public static final int ICON_UP = HerVectorIcons.ICON_UP;
        public static final int ICON_DOWN = HerVectorIcons.ICON_DOWN;
        public static final int ICON_REFRESH = HerVectorIcons.ICON_REFRESH;
        public static final int ICON_LOCK = HerVectorIcons.ICON_LOCK;
        public static final int ICON_CLOCK = HerVectorIcons.ICON_CLOCK;
        public static final int ICON_COPY = HerVectorIcons.ICON_COPY;
        public static final int ICON_SEND = HerVectorIcons.ICON_SEND;
        public static final int ICON_MOON = HerVectorIcons.ICON_MOON;
        public static final int ICON_SUN = HerVectorIcons.ICON_SUN;
        public static final int ICON_BELL = HerVectorIcons.ICON_BELL;
        public static final int ICON_CALENDAR = HerVectorIcons.ICON_CALENDAR;
        public static final int ICON_GRID = HerVectorIcons.ICON_GRID;

        private final int type;
        private int baseColor;
        private int secondaryColorOverride = 0;
        private boolean hasSecondaryOverride = false;
        private int alpha = 255;
        private float angleDeg = 0f;
        private Boolean filledOverride;
        private float strokeScale = -1f;

        public GlyphDrawable(int type, int color) {
            this.type = type;
            this.baseColor = color;
        }

        public GlyphDrawable(int type, int color, boolean filled) {
            this.type = type;
            this.baseColor = color;
            this.filledOverride = filled;
        }

        public GlyphDrawable(int type, int primaryColor, int secondaryColor, boolean filled) {
            this.type = type;
            this.baseColor = primaryColor;
            this.secondaryColorOverride = secondaryColor;
            this.hasSecondaryOverride = true;
            this.filledOverride = filled;
        }

        public void setColor(int color) {
            this.baseColor = color;
            invalidateSelf();
        }

        public void setSecondaryColor(int color) {
            this.secondaryColorOverride = color;
            this.hasSecondaryOverride = true;
            invalidateSelf();
        }

        public void setFilled(boolean filled) {
            this.filledOverride = filled;
            invalidateSelf();
        }

        public void setStrokeScale(float fractionOfBox) {
            this.strokeScale = fractionOfBox;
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
            if (s <= 0f) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            String ui = HerTokConfig.getUiStyle();
            boolean useFilled = filledOverride != null ? filledOverride : !"minimal".equals(ui);
            float scale = strokeScale > 0f
                    ? strokeScale
                    : ("minimal".equals(ui) ? 0.066f : ("ios_glass".equals(ui) ? 0.082f : 0.078f));
            int c = alpha < 255
                    ? ((Math.round(((baseColor >>> 24) * (alpha / 255f))) << 24) | (baseColor & 0x00FFFFFF))
                    : baseColor;
            int sec;
            if (hasSecondaryOverride) {
                sec = alpha < 255
                        ? ((Math.round(((secondaryColorOverride >>> 24) * (alpha / 255f))) << 24) | (secondaryColorOverride & 0x00FFFFFF))
                        : secondaryColorOverride;
            } else {
                float secFrac = "ios_glass".equals(ui) ? 0.42f : ("minimal".equals(ui) ? 0.62f : 0.36f);
                sec = HerVectorIcons.deriveSecondary(c, secFrac);
            }
            if (Math.abs(angleDeg) > 0.01f) {
                canvas.save();
                canvas.rotate(angleDeg, cx, cy);
                HerVectorIcons.drawIcon(canvas, type, cx - s * 0.5f, cy - s * 0.5f, s, c, sec, useFilled, s * scale);
                canvas.restore();
            } else {
                HerVectorIcons.drawIcon(canvas, type, cx - s * 0.5f, cy - s * 0.5f, s, c, sec, useFilled, s * scale);
            }
        }

        @Override public void setAlpha(int alpha) {
            this.alpha = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            // Color managed directly via setColor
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
        private final float[] hsvTmp = new float[3];
        private float hue = 215f;
        private float sat = 0.72f;
        private float val = 0.94f;
        private boolean satMode = false;
        private OnColorPicked listener;
        private LinearGradient cachedGrad;
        private float cachedGradL = -1f, cachedGradR = -1f, cachedGradHue = -1f;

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
            hsvTmp[0] = hue;
            hsvTmp[1] = sat;
            hsvTmp[2] = val;
            return Color.HSVToColor(hsvTmp);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 4 || h <= 4) return;
            String ui = HerTokConfig.getUiStyle();
            float pad = 14f * d;
            float barH = "ios_glass".equals(ui) ? 8.5f * d : ("minimal".equals(ui) ? 6.5f * d : 14f * d);
            float cy = h * 0.5f;
            trackRect.set(pad, cy - barH * 0.5f, w - pad, cy + barH * 0.5f);

            if (cachedGrad == null || Math.abs(trackRect.left - cachedGradL) > 0.5f
                    || Math.abs(trackRect.right - cachedGradR) > 0.5f
                    || (satMode && Math.abs(hue - cachedGradHue) > 0.5f)) {
                cachedGradL = trackRect.left;
                cachedGradR = trackRect.right;
                cachedGradHue = hue;
                if (!satMode) {
                    cachedGrad = new LinearGradient(
                            trackRect.left, 0f, trackRect.right, 0f,
                            HUE_STOPS, null, Shader.TileMode.CLAMP);
                } else {
                    hsvTmp[0] = hue;
                    hsvTmp[1] = 0.12f;
                    hsvTmp[2] = 0.94f;
                    int lo = Color.HSVToColor(hsvTmp);
                    hsvTmp[1] = 0.95f;
                    hsvTmp[2] = 0.96f;
                    int hi = Color.HSVToColor(hsvTmp);
                    cachedGrad = new LinearGradient(
                            trackRect.left, 0f, trackRect.right, 0f,
                            lo, hi, Shader.TileMode.CLAMP);
                }
            }
            trackPaint.setShader(cachedGrad);
            float trackRad = "minimal".equals(ui) ? 3f * d : barH * 0.5f;
            canvas.drawRoundRect(trackRect, trackRad, trackRad, trackPaint);

            float frac = !satMode ? (hue / 360f) : ((sat - 0.12f) / 0.83f);
            frac = Math.max(0f, Math.min(1f, frac));
            float tx = trackRect.left + frac * trackRect.width();
            if ("ios_glass".equals(ui)) {
                thumbFill.setColor(0x36000000);
                canvas.drawCircle(tx, cy + 1.2f * d, 11.5f * d, thumbFill);
                thumbFill.setColor(currentColor());
                canvas.drawCircle(tx, cy, 11f * d, thumbFill);
                thumbStroke.setColor(0xFFFFFFFF);
                thumbStroke.setStrokeWidth(2.6f * d);
                canvas.drawCircle(tx, cy, 11f * d, thumbStroke);
            } else if ("minimal".equals(ui)) {
                thumbFill.setColor(currentColor());
                canvas.drawCircle(tx, cy, 8.5f * d, thumbFill);
                thumbStroke.setColor(0xFFFFFFFF);
                thumbStroke.setStrokeWidth(2f * d);
                canvas.drawCircle(tx, cy, 8.5f * d, thumbStroke);
            } else {
                thumbFill.setColor(currentColor());
                canvas.drawCircle(tx, cy, 12.5f * d, thumbFill);
                thumbStroke.setColor(0xFFFFFFFF);
                thumbStroke.setStrokeWidth(3f * d);
                canvas.drawCircle(tx, cy, 12.5f * d, thumbStroke);
            }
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
        private final String uiStyle;
        private final int minVal;
        private final int maxVal;
        private int currentVal;
        private final Paint activePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint inactivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint thumbGlossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF activeRect = new RectF();
        private final RectF inactiveRect = new RectF();
        private final RectF handleRect = new RectF();
        private OnValueChange listener;
        private boolean dragging = false;
        private LinearGradient cachedKnobGlossGrad;
        private LinearGradient cachedKnobRimGrad;
        private float cachedKw = -1f, cachedKh = -1f;

        public ExpressiveSlider(Context ctx, HerTokTheme theme, int minVal, int maxVal, int initial) {
            super(ctx);
            this.d = ctx.getResources().getDisplayMetrics().density;
            this.uiStyle = theme != null ? theme.uiStyle : "material_you";
            this.minVal = minVal;
            this.maxVal = Math.max(minVal + 1, maxVal);
            this.currentVal = Math.max(minVal, Math.min(this.maxVal, initial));
            activePaint.setColor(theme.primaryAccent);
            inactivePaint.setColor("ios_glass".equals(uiStyle)
                    ? (theme.isDark ? 0x3CFFFFFF : 0x2A000000)
                    : theme.surfaceElevated);
            handlePaint.setColor("ios_glass".equals(uiStyle) ? 0xFFFFFFFF : theme.primaryAccent);
            thumbShadowPaint.setColor("ios_glass".equals(uiStyle) ? 0x34000000 : 0x22000000);
            thumbRimPaint.setStyle(Paint.Style.STROKE);
            thumbRimPaint.setStrokeWidth(Math.max(1f, 0.85f * d));
            thumbRimPaint.setColor(theme.isDark ? 0x52FFFFFF : 0x22000000);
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

            float pad = 12f * d;
            float cy = h * 0.5f;
            float span = Math.max(1f, w - pad * 2f);
            float frac = (currentVal - minVal) / (float) (maxVal - minVal);
            float hx = pad + frac * span;

            if ("ios_glass".equals(uiStyle)) {
                // Authentic iOS 26 UISlider: frosted capsule track + Liquid Glass stretching pill thumb
                float trH = 5.0f * d;
                inactiveRect.set(pad, cy - trH * 0.5f, w - pad, cy + trH * 0.5f);
                canvas.drawRoundRect(inactiveRect, trH * 0.5f, trH * 0.5f, inactivePaint);
                if (hx > pad + 1f) {
                    activeRect.set(pad, cy - trH * 0.5f, hx, cy + trH * 0.5f);
                    canvas.drawRoundRect(activeRect, trH * 0.5f, trH * 0.5f, activePaint);
                }
                float kw = dragging ? 30f * d : 23f * d;
                float kh = dragging ? 19f * d : 21f * d;
                float rad = kh * 0.5f;
                handleRect.set(hx - kw * 0.5f, cy - kh * 0.5f + 1.4f * d, hx + kw * 0.5f, cy + kh * 0.5f + 1.9f * d);
                canvas.drawRoundRect(handleRect, rad, rad, thumbShadowPaint);

                handlePaint.setColor(dragging ? 0xCCF4F8FF : 0xF7FFFFFF);
                handleRect.set(hx - kw * 0.5f, cy - kh * 0.5f, hx + kw * 0.5f, cy + kh * 0.5f);
                canvas.drawRoundRect(handleRect, rad, rad, handlePaint);

                if (cachedKnobGlossGrad == null || cachedKnobRimGrad == null
                        || Math.abs(kw - cachedKw) > 0.5f || Math.abs(kh - cachedKh) > 0.5f) {
                    cachedKw = kw;
                    cachedKh = kh;
                    cachedKnobGlossGrad = new LinearGradient(
                            0f, 0f, 0f, kh,
                            new int[]{0x58FFFFFF, 0x00FFFFFF, 0x16000000},
                            new float[]{0f, 0.5f, 1f},
                            Shader.TileMode.CLAMP);
                    cachedKnobRimGrad = new LinearGradient(
                            0f, 0f, kw, kh,
                            new int[]{0xB6FFFFFF, 0x1AFFFFFF, 0x64FFFFFF},
                            new float[]{0f, 0.48f, 1f},
                            Shader.TileMode.CLAMP);
                }
                int ks = canvas.save();
                canvas.translate(handleRect.left, handleRect.top);
                handleRect.set(0f, 0f, kw, kh);
                thumbGlossPaint.setShader(cachedKnobGlossGrad);
                canvas.drawRoundRect(handleRect, rad, rad, thumbGlossPaint);
                thumbRimPaint.setShader(cachedKnobRimGrad);
                canvas.drawRoundRect(handleRect, rad, rad, thumbRimPaint);
                canvas.restoreToCount(ks);
                return;
            }

            if ("minimal".equals(uiStyle)) {
                // Crisp Linear / Swiss hairline track + clean high-contrast circle knob
                float trH = 2.5f * d;
                inactiveRect.set(pad, cy - trH * 0.5f, w - pad, cy + trH * 0.5f);
                canvas.drawRoundRect(inactiveRect, trH * 0.5f, trH * 0.5f, inactivePaint);
                if (hx > pad + 1f) {
                    activeRect.set(pad, cy - trH * 0.5f, hx, cy + trH * 0.5f);
                    canvas.drawRoundRect(activeRect, trH * 0.5f, trH * 0.5f, activePaint);
                }
                float kr = dragging ? 8.5f * d : 7f * d;
                canvas.drawCircle(hx, cy, kr, handlePaint);
                return;
            }

            // Material You 3 Expressive: thick 12dp/9dp segmented bars + crisp vertical pill handle + stop dot
            float activeH = 12f * d;
            float inactiveH = 9f * d;
            float handleW = dragging ? 5.5f * d : 4.2f * d;
            float handleH = dragging ? 30f * d : 26f * d;
            float gap = 5.5f * d;

            float actRight = hx - handleW * 0.5f - gap;
            if (actRight > pad + 2f * d) {
                activeRect.set(pad, cy - activeH * 0.5f, actRight, cy + activeH * 0.5f);
                canvas.drawRoundRect(activeRect, activeH * 0.5f, activeH * 0.5f, activePaint);
            }

            float inactLeft = hx + handleW * 0.5f + gap;
            if (inactLeft < w - pad - 2f * d) {
                inactiveRect.set(inactLeft, cy - inactiveH * 0.5f, w - pad, cy + inactiveH * 0.5f);
                canvas.drawRoundRect(inactiveRect, inactiveH * 0.5f, inactiveH * 0.5f, inactivePaint);
                canvas.drawCircle(w - pad - inactiveH * 0.5f, cy, 2.1f * d, dotPaint);
            }

            handleRect.set(hx - handleW * 0.5f, cy - handleH * 0.5f, hx + handleW * 0.5f, cy + handleH * 0.5f);
            canvas.drawRoundRect(handleRect, handleW * 0.5f, handleW * 0.5f, handlePaint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            int act = ev.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                dragging = true;
                float pad = 12f * d;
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
