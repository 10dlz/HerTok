/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Material You 3 Expressive avatar shapes rendered across TikTok's SmartCircleImageView
 * (LX/07cD / SmartAvatarImageView), the bottom dock profile avatar, and live Studio previews.
 */
public final class HerAvatarShapes {

    public static final String SHAPE_CIRCLE = "circle";
    public static final String SHAPE_WAVES8 = "waves8";
    public static final String SHAPE_WAVES12 = "waves12";
    public static final String SHAPE_CLOVER = "clover";
    public static final String SHAPE_FLOWER = "flower";
    public static final String SHAPE_SOFT_BURST = "soft_burst";
    public static final String SHAPE_SQUIRCLE = "squircle";
    public static final String SHAPE_ARCH = "arch";
    public static final String SHAPE_HEXAGON = "hexagon";
    public static final String SHAPE_STAR = "star";

    public static final String[] ALL_KEYS = {
        SHAPE_CIRCLE,
        SHAPE_WAVES8,
        SHAPE_WAVES12,
        SHAPE_CLOVER,
        SHAPE_FLOWER,
        SHAPE_SOFT_BURST,
        SHAPE_SQUIRCLE,
        SHAPE_ARCH,
        SHAPE_HEXAGON,
        SHAPE_STAR,
    };

    public static final String[] ALL_LABELS = {
        "\u041a\u0440\u0443\u0433",
        "\u0412\u043e\u043b\u043d\u044b 8",
        "\u0412\u043e\u043b\u043d\u044b 12",
        "\u041a\u043b\u0435\u0432\u0435\u0440",
        "\u0426\u0432\u0435\u0442\u043e\u043a",
        "\u0412\u0441\u043f\u044b\u0448\u043a\u0430",
        "\u0421\u043a\u0432\u0438\u0440\u043a\u043b",
        "\u0410\u0440\u043a\u0430",
        "\u0413\u0435\u043a\u0441\u0430\u0433\u043e\u043d",
        "\u0417\u0432\u0435\u0437\u0434\u0430",
    };

    // Normalized unit paths centered at (0, 0) with radius 1.0f
    private static final Map<String, Path> UNIT_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Path> SCRATCH_PATH = ThreadLocal.withInitial(Path::new);
    private static final ThreadLocal<Path> SCRATCH_ARC_PATH = ThreadLocal.withInitial(Path::new);
    private static final ThreadLocal<Matrix> SCRATCH_MATRIX = ThreadLocal.withInitial(Matrix::new);
    private static final ThreadLocal<PathMeasure> SCRATCH_PM = ThreadLocal.withInitial(PathMeasure::new);

    private HerAvatarShapes() {}

    public static String labelFor(String key) {
        if (key == null) return ALL_LABELS[0];
        for (int i = 0; i < ALL_KEYS.length; i++) {
            if (ALL_KEYS[i].equals(key)) return ALL_LABELS[i];
        }
        return ALL_LABELS[0];
    }

    public static boolean shouldRoundAsCircle() {
        String s = HerTokConfig.getAvatarShape();
        return s == null || s.isEmpty() || SHAPE_CIRCLE.equals(s);
    }

    public static void drawAvatarCircle(
            Canvas canvas, float cx, float cy, float radius, Paint paint) {
        if (canvas == null || paint == null) return;
        String shape = HerTokConfig.getAvatarShape();
        if (shape == null || shape.isEmpty() || SHAPE_CIRCLE.equals(shape) || radius <= 0.5f) {
            canvas.drawCircle(cx, cy, radius, paint);
            return;
        }
        Path p = getScaledPath(shape, cx, cy, radius, radius);
        boolean prevAa = paint.isAntiAlias();
        Paint.Join prevJoin = paint.getStrokeJoin();
        if (!prevAa) paint.setAntiAlias(true);
        if (paint.getStyle() != Paint.Style.FILL && prevJoin != Paint.Join.ROUND) {
            paint.setStrokeJoin(Paint.Join.ROUND);
        }
        canvas.drawPath(p, paint);
        if (prevJoin != paint.getStrokeJoin()) paint.setStrokeJoin(prevJoin);
        if (!prevAa) paint.setAntiAlias(false);
    }

    /**
     * Replaces circular Story / Live Canvas.drawArc calls (e.g. LX/0OUy, LX/08mU) so the
     * outer colored outline hugs the selected Material You avatar shape (full ring & partial sweeps).
     */
    public static void drawAvatarRingArc(
            Canvas canvas, RectF oval, float startAngle, float sweepAngle, boolean useCenter, Paint paint) {
        if (canvas == null || oval == null || paint == null) return;
        String shape = HerTokConfig.getAvatarShape();
        float w = oval.width();
        float h = oval.height();
        if (useCenter
                || shape == null
                || shape.isEmpty()
                || SHAPE_CIRCLE.equals(shape)
                || w <= 2f
                || h <= 2f
                || Math.abs(sweepAngle) <= 0.1f) {
            canvas.drawArc(oval, startAngle, sweepAngle, useCenter, paint);
            return;
        }
        float cx = oval.centerX();
        float cy = oval.centerY();
        float rx = w * 0.5f;
        float ry = h * 0.5f;
        Path ring = getScaledPath(shape, cx, cy, rx, ry);

        boolean prevAa = paint.isAntiAlias();
        Paint.Join prevJoin = paint.getStrokeJoin();
        if (!prevAa) paint.setAntiAlias(true);
        if (prevJoin != Paint.Join.ROUND) paint.setStrokeJoin(Paint.Join.ROUND);

        if (Math.abs(sweepAngle) >= 359.0f) {
            canvas.drawPath(ring, paint);
        } else {
            PathMeasure pm = SCRATCH_PM.get();
            pm.setPath(ring, true);
            float totalLen = pm.getLength();
            if (totalLen <= 1f) {
                canvas.drawPath(ring, paint);
            } else {
                float pathStartDeg = SHAPE_HEXAGON.equals(shape)
                        ? -90f
                        : (SHAPE_ARCH.equals(shape) ? 180f : 0f);
                float absSweep = Math.min(360f, Math.abs(sweepAngle));
                float relStart = sweepAngle >= 0f
                        ? (startAngle - pathStartDeg)
                        : (startAngle + sweepAngle - pathStartDeg);
                float frac = (((relStart % 360f) + 360f) % 360f) / 360f;
                float startD = frac * totalLen;
                float segLen = (absSweep / 360f) * totalLen;

                Path seg = SCRATCH_ARC_PATH.get();
                seg.reset();
                float endD = startD + segLen;
                if (endD <= totalLen) {
                    pm.getSegment(startD, endD, seg, true);
                } else {
                    pm.getSegment(startD, totalLen, seg, true);
                    pm.getSegment(0f, endD - totalLen, seg, true);
                }
                canvas.drawPath(seg, paint);
            }
        }

        if (prevJoin != paint.getStrokeJoin()) paint.setStrokeJoin(prevJoin);
        if (!prevAa) paint.setAntiAlias(false);
    }

    public static int clipAvatarCanvas(View view, Canvas canvas) {
        if (view == null || canvas == null) return -1;
        String shape = HerTokConfig.getAvatarShape();
        if (shape == null || shape.isEmpty() || SHAPE_CIRCLE.equals(shape)) {
            return -1;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 2 || h <= 2) return -1;
        float cx = w * 0.5f;
        float cy = h * 0.5f;
        float r = Math.min(w, h) * 0.5f;
        Path p = getScaledPath(shape, cx, cy, r);
        int save = canvas.save();
        canvas.clipPath(p);
        return save;
    }

    public static void restoreAvatarCanvas(Canvas canvas, int saveCount) {
        if (canvas != null && saveCount >= 0) {
            try {
                canvas.restoreToCount(saveCount);
            } catch (Throwable ignored) {
            }
        }
    }

    public static Path buildShapePath(String shape, float cx, float cy, float radius) {
        Path out = new Path();
        Matrix m = new Matrix();
        m.setScale(radius, radius);
        m.postTranslate(cx, cy);
        getUnitPath(shape).transform(m, out);
        return out;
    }

    private static Path getScaledPath(String shape, float cx, float cy, float radius) {
        return getScaledPath(shape, cx, cy, radius, radius);
    }

    private static Path getScaledPath(String shape, float cx, float cy, float rx, float ry) {
        Path scratch = SCRATCH_PATH.get();
        Matrix m = SCRATCH_MATRIX.get();
        scratch.reset();
        m.reset();
        m.setScale(rx, ry);
        m.postTranslate(cx, cy);
        getUnitPath(shape).transform(m, scratch);
        return scratch;
    }

    public static Path getUnitPath(String rawShape) {
        String key = (rawShape == null || rawShape.isEmpty()) ? SHAPE_CIRCLE : rawShape;
        Path cached = UNIT_CACHE.get(key);
        if (cached != null) return cached;
        Path p = computeUnitPath(key);
        UNIT_CACHE.put(key, p);
        return p;
    }

    private static Path computeUnitPath(String shape) {
        Path p = new Path();
        switch (shape) {
            case SHAPE_WAVES8:
                addPolarWave(p, 8, 0.905f, 0.095f, 0.0f, 128);
                break;
            case SHAPE_WAVES12:
                addPolarWave(p, 12, 0.93f, 0.07f, 0.0f, 160);
                break;
            case SHAPE_CLOVER:
                addPolarWave(p, 4, 0.845f, 0.155f, (float) (Math.PI * 0.25), 120);
                break;
            case SHAPE_FLOWER:
                addPolarWave(p, 6, 0.875f, 0.125f, 0.0f, 128);
                break;
            case SHAPE_SOFT_BURST:
                addPolarWave(p, 10, 0.885f, 0.115f, 0.0f, 140);
                break;
            case SHAPE_SQUIRCLE:
                addSuperellipse(p, 4.2f, 120);
                break;
            case SHAPE_ARCH:
                addArch(p);
                break;
            case SHAPE_HEXAGON:
                addRoundedPolygon(p, 6, 0.28f, (float) (-Math.PI * 0.5));
                break;
            case SHAPE_STAR:
                addSoftStar(p, 5, 1.0f, 0.72f, 140);
                break;
            case SHAPE_CIRCLE:
            default:
                p.addCircle(0f, 0f, 1f, Path.Direction.CW);
                break;
        }
        return p;
    }

    private static void addPolarWave(
            Path p, int lobes, float baseR, float amp, float phase, int steps) {
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            float r = baseR + amp * (float) Math.cos(lobes * (theta - phase));
            float x = r * (float) Math.cos(theta);
            float y = r * (float) Math.sin(theta);
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
    }

    private static void addSuperellipse(Path p, float n, int steps) {
        double exp = 2.0 / n;
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            double c = Math.cos(theta);
            double s = Math.sin(theta);
            float x = (float) (Math.signum(c) * Math.pow(Math.abs(c), exp));
            float y = (float) (Math.signum(s) * Math.pow(Math.abs(s), exp));
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
    }

    private static void addArch(Path p) {
        // Material 3 Expressive Arch: full semicircle top, gently rounded base
        float br = 0.26f;
        p.moveTo(-1f, 0f);
        p.arcTo(new RectF(-1f, -1f, 1f, 1f), 180f, 180f, false);
        p.lineTo(1f, 1f - br);
        p.arcTo(new RectF(1f - 2f * br, 1f - 2f * br, 1f, 1f), 0f, 90f, false);
        p.lineTo(-1f + br, 1f);
        p.arcTo(new RectF(-1f, 1f - 2f * br, -1f + 2f * br, 1f), 90f, 90f, false);
        p.close();
    }

    private static void addRoundedPolygon(Path p, int sides, float cornerFrac, float startAngle) {
        float[] vx = new float[sides];
        float[] vy = new float[sides];
        for (int i = 0; i < sides; i++) {
            double a = startAngle + (2.0 * Math.PI * i) / sides;
            vx[i] = (float) Math.cos(a);
            vy[i] = (float) Math.sin(a);
        }
        for (int i = 0; i < sides; i++) {
            int prev = (i + sides - 1) % sides;
            int next = (i + 1) % sides;
            float p1x = vx[i] + (vx[prev] - vx[i]) * cornerFrac;
            float p1y = vy[i] + (vy[prev] - vy[i]) * cornerFrac;
            float p2x = vx[i] + (vx[next] - vx[i]) * cornerFrac;
            float p2y = vy[i] + (vy[next] - vy[i]) * cornerFrac;
            if (i == 0) p.moveTo(p1x, p1y);
            else p.lineTo(p1x, p1y);
            p.quadTo(vx[i], vy[i], p2x, p2y);
        }
        p.close();
    }

    private static void addSoftStar(Path p, int points, float outerR, float innerR, int steps) {
        float mid = (outerR + innerR) * 0.5f;
        float amp = (outerR - innerR) * 0.5f;
        float phase = (float) (-Math.PI * 0.5);
        for (int i = 0; i <= steps; i++) {
            double theta = (2.0 * Math.PI * i) / steps;
            double c = Math.cos(points * (theta - phase));
            // Slightly sharpen outer lobes while keeping tips smooth and rounded
            double shaped = c + 0.18 * (c * c - 0.5);
            float r = (float) (mid + amp * Math.max(-1.0, Math.min(1.0, shaped)));
            float x = r * (float) Math.cos(theta);
            float y = r * (float) Math.sin(theta);
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
    }

    /** Renders a bitmap clipped to the chosen Material You Expressive shape into a square Bitmap. */
    public static Bitmap cropBitmapToShape(Bitmap src, String shape, int sizePx) {
        if (src == null || src.isRecycled() || sizePx <= 4) return null;
        try {
            Bitmap out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
            BitmapShader shader = new BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            float scale = Math.max((float) sizePx / Math.max(1, src.getWidth()),
                    (float) sizePx / Math.max(1, src.getHeight()));
            float dx = (sizePx - src.getWidth() * scale) * 0.5f;
            float dy = (sizePx - src.getHeight() * scale) * 0.5f;
            Matrix mat = new Matrix();
            mat.setScale(scale, scale);
            mat.postTranslate(dx, dy);
            shader.setLocalMatrix(mat);
            paint.setShader(shader);
            Path path = buildShapePath(shape, sizePx * 0.5f, sizePx * 0.5f, sizePx * 0.49f);
            c.drawPath(path, paint);
            return out;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /**
     * Reusable Material You Expressive Avatar View for Studio previews, shape pickers,
     * and the dlz10.xyz Auto-Streak chat preview.
     */
    public static final class ShapedAvatarView extends View {
        private String shape = SHAPE_CIRCLE;
        private Bitmap bitmap;
        private int fillColor = 0xFF3355FF;
        private int letterColor = 0xFFFFFFFF;
        private int borderColor = 0;
        private float borderWidthPx = 0f;
        private String initials = "H";
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix shaderMatrix = new Matrix();
        private BitmapShader shader;

        public ShapedAvatarView(Context ctx) {
            super(ctx);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            borderPaint.setStyle(Paint.Style.STROKE);
        }

        public void setShape(String newShape) {
            this.shape = (newShape == null || newShape.isEmpty()) ? SHAPE_CIRCLE : newShape;
            invalidate();
        }

        public void setFillColor(int color) {
            this.fillColor = color;
            invalidate();
        }

        public void setLetterColor(int color) {
            this.letterColor = color;
            invalidate();
        }

        public void setInitials(String text) {
            this.initials = text == null ? "" : text;
            invalidate();
        }

        public void setBorder(int color, float widthPx) {
            this.borderColor = color;
            this.borderWidthPx = widthPx;
            borderPaint.setColor(color);
            borderPaint.setStrokeWidth(widthPx);
            invalidate();
        }

        public void setBitmap(Bitmap bmp) {
            this.bitmap = bmp;
            this.shader = (bmp != null && !bmp.isRecycled())
                    ? new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                    : null;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 2 || h <= 2) return;
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float r = Math.min(w, h) * 0.5f - Math.max(1f, borderWidthPx * 0.6f);
            Path path = getScaledPath(shape, cx, cy, r);

            if (shader != null && bitmap != null && !bitmap.isRecycled()) {
                float bw = Math.max(1, bitmap.getWidth());
                float bh = Math.max(1, bitmap.getHeight());
                float sc = Math.max((r * 2f) / bw, (r * 2f) / bh);
                shaderMatrix.reset();
                shaderMatrix.setScale(sc, sc);
                shaderMatrix.postTranslate(cx - bw * sc * 0.5f, cy - bh * sc * 0.5f);
                shader.setLocalMatrix(shaderMatrix);
                fillPaint.setShader(shader);
                canvas.drawPath(path, fillPaint);
            } else {
                fillPaint.setShader(null);
                fillPaint.setColor(fillColor);
                canvas.drawPath(path, fillPaint);
                if (!initials.isEmpty()) {
                    textPaint.setColor(letterColor);
                    textPaint.setTextSize(r * 0.86f);
                    Paint.FontMetrics fm = textPaint.getFontMetrics();
                    float ty = cy - (fm.ascent + fm.descent) * 0.5f;
                    canvas.drawText(initials, cx, ty, textPaint);
                }
            }

            if (borderColor != 0 && borderWidthPx > 0.5f) {
                canvas.drawPath(path, borderPaint);
            }
        }
    }
}
