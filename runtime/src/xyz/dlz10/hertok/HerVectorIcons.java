/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Flagship 24x24 hierarchical two-tone vector icon engine:
 * supports Apple SF Symbols hierarchical depth, Material Symbols Duotone wells,
 * and Minimal precision strokes with zero allocations inside draw().
 */
public final class HerVectorIcons {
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
    public static final int ICON_GRID = 48;
    public static final int ICON_DM_FEED = 49;

    private static final Map<String, Path> PATH_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Path> TL_WORK_PATH = ThreadLocal.withInitial(Path::new);
    private static final ThreadLocal<Matrix> TL_MATRIX = ThreadLocal.withInitial(Matrix::new);

    private static final ThreadLocal<Paint> TL_FILL_PAINT = ThreadLocal.withInitial(() -> {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.FILL);
        return p;
    });
    private static final ThreadLocal<Paint> TL_STROKE_PAINT = ThreadLocal.withInitial(() -> {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        return p;
    });

    private HerVectorIcons() {}

    public static void drawIcon(
            Canvas canvas, int type, float left, float top, float size,
            int color, boolean filled, float strokeWidthPx) {
        drawIcon(canvas, type, left, top, size, color, deriveSecondary(color, 0.36f), filled, strokeWidthPx);
    }

    public static void drawIcon(
            Canvas canvas, int type, float left, float top, float size,
            int primaryColor, int secondaryColor, boolean filled, float strokeWidthPx) {
        if (canvas == null || size <= 1f) return;
        Spec sp = resolveSpec(type, filled);
        if (sp == null) return;

        float scale = size / 24f;
        Matrix m = TL_MATRIX.get();
        m.reset();
        m.setScale(scale, scale);
        m.postTranslate(left, top);
        Path work = TL_WORK_PATH.get();

        // Draw optional hierarchical secondary layer underneath primary silhouette
        if (sp.secD != null && !sp.secD.isEmpty()) {
            Path secBase = getCachedPath(sp.cacheKey + "_s", sp.secD, sp.secEvenOdd);
            work.set(secBase);
            work.transform(m);
            Paint spaint = getPaint(!sp.secStroke, secondaryColor, strokeWidthPx * sp.secStrokeMul);
            canvas.drawPath(work, spaint);
        }

        // Draw crisp primary vector layer
        if (sp.d != null && !sp.d.isEmpty()) {
            Path priBase = getCachedPath(sp.cacheKey, sp.d, sp.evenOdd);
            work.set(priBase);
            work.transform(m);
            Paint ppaint = getPaint(filled && !sp.strokeOnly, primaryColor, strokeWidthPx);
            canvas.drawPath(work, ppaint);
        }
    }

    public static int deriveSecondary(int color, float frac) {
        int a = Color.alpha(color);
        int scaled = Math.max(0, Math.min(255, Math.round(a * frac)));
        return (scaled << 24) | (color & 0x00FFFFFF);
    }

    private static Paint getPaint(boolean useFill, int color, float strokeWidthPx) {
        if (useFill) {
            Paint p = TL_FILL_PAINT.get();
            p.setColor(color);
            return p;
        }
        Paint p = TL_STROKE_PAINT.get();
        p.setColor(color);
        p.setStrokeWidth(Math.max(1.1f, strokeWidthPx));
        return p;
    }

    private static final class Spec {
        final String cacheKey;
        final String d;
        final boolean evenOdd;
        final boolean strokeOnly;
        final String secD;
        final boolean secEvenOdd;
        final boolean secStroke;
        final float secStrokeMul;

        Spec(String cacheKey, String d, boolean evenOdd, boolean strokeOnly) {
            this(cacheKey, d, evenOdd, strokeOnly, null, false, false, 1f);
        }

        Spec(String cacheKey, String d, boolean evenOdd, boolean strokeOnly,
             String secD, boolean secEvenOdd, boolean secStroke) {
            this(cacheKey, d, evenOdd, strokeOnly, secD, secEvenOdd, secStroke, 1f);
        }

        Spec(String cacheKey, String d, boolean evenOdd, boolean strokeOnly,
             String secD, boolean secEvenOdd, boolean secStroke, float secStrokeMul) {
            this.cacheKey = cacheKey;
            this.d = d;
            this.evenOdd = evenOdd;
            this.strokeOnly = strokeOnly;
            this.secD = secD;
            this.secEvenOdd = secEvenOdd;
            this.secStroke = secStroke;
            this.secStrokeMul = secStrokeMul;
        }
    }

    private static Spec resolveSpec(int type, boolean filled) {
        switch (type) {
            case ICON_BACK:
                if ("ios_glass".equals(HerTokConfig.getUiStyle())) {
                    return new Spec("ios_back",
                            "M14.8 4.6L7.6 12l7.2 7.4", false, true);
                }
                return new Spec("m_back",
                        "M19.2 12H5.2M11.6 5.4L5 12l6.6 6.6", false, true);

            case ICON_CHEVRON:
                return new Spec("chev",
                        "M9.2 5.8L15.4 12l-6.2 6.2", false, true);

            case ICON_UP:
                return new Spec("up",
                        "M5.8 14.8L12 8.6l6.2 6.2", false, true);

            case ICON_DOWN:
                return new Spec("down",
                        "M5.8 9.2L12 15.4l6.2-6.2", false, true);

            case ICON_CLOSE:
                return new Spec("close",
                        "M6.5 6.5l11 11M17.5 6.5l-11 11", false, true);

            case ICON_CHECK:
                return new Spec("check",
                        "M5.0 12.6l4.4 4.4L19.0 7.4", false, true);

            case ICON_PLUS:
                return new Spec("plus",
                        "M12 4.6v14.8M4.6 12h14.8", false, true);

            case ICON_SEARCH:
                return new Spec("search",
                        "M10.4 3.8a6.6 6.6 0 1 0 0 13.2a6.6 6.6 0 1 0 0-13.2Z M15.3 15.3l4.9 4.9",
                        false, true,
                        "M10.4 5.2a5.2 5.2 0 1 0 0 10.4a5.2 5.2 0 1 0 0-10.4Z", false, false);

            case ICON_HOME:
                if (filled) {
                    return new Spec("home_f2",
                            "M3.8 18.8v-8.4c0-.95.44-1.85 1.18-2.44l5.2-4.12c1.06-.84 2.58-.84 3.64 0l5.2 4.12c.74.59 1.18 1.49 1.18 2.44v8.4c0 1.32-1.08 2.4-2.4 2.4h-2.9a.9.9 0 0 1-.9-.9v-4.8a2 2 0 0 0-4 0v4.8a.9.9 0 0 1-.9.9H6.2c-1.32 0-2.4-1.08-2.4-2.4Z",
                            false, false,
                            "M10.2 21.2v-5.7a1.8 1.8 0 0 1 3.6 0v5.7Z", false, false);
                }
                return new Spec("home_o2",
                        "M4.4 18.8v-8.3c0-.85.4-1.65 1.06-2.18l4.9-3.9c.96-.76 2.32-.76 3.28 0l4.9 3.9c.66.53 1.06 1.33 1.06 2.18v8.3c0 1.15-.95 2.1-2.1 2.1h-3.1v-4.9a2.4 2.4 0 0 0-4.8 0v4.9H6.5c-1.15 0-2.1-.95-2.1-2.1Z",
                        false, true,
                        "M10.3 20.9v-4.9a1.7 1.7 0 0 1 3.4 0v4.9Z", false, false);

            case ICON_FRIENDS:
                if (filled) {
                    return new Spec("friends_f2",
                            "M9.0 11.4a3.45 3.45 0 1 1 0-6.9a3.45 3.45 0 0 1 0 6.9Z " +
                            "M2.4 19.3v-1.1c0-1.58.95-2.85 2.45-3.48c1.38-.58 2.76-.82 4.15-.82s2.77.24 4.15.82c1.5.63 2.45 1.9 2.45 3.48v1.1a.9.9 0 0 1-.9.9H3.3a.9.9 0 0 1-.9-.9Z",
                            false, false,
                            "M16.5 11.1a2.65 2.65 0 1 1 0-5.3a2.65 2.65 0 0 1 0 5.3Z " +
                            "M16.4 13.7c1.6.16 2.9.64 3.85 1.4c.95.76 1.45 1.85 1.45 3.1v1.05a.85.85 0 0 1-.85.85h-3.9c.15-.45.25-.98.25-1.6v-.85c0-1.5-.55-2.88-1.55-3.95h.75Z",
                            false, false);
                }
                return new Spec("friends_o2",
                        "M9.0 11.1a3.2 3.2 0 1 0 0-6.4a3.2 3.2 0 1 0 0 6.4Z " +
                        "M2.6 19.8v-1.15c0-2.0 2.15-3.45 6.4-3.45s6.4 1.45 6.4 3.45v1.15",
                        false, true,
                        "M16.4 5.3a2.55 2.55 0 1 1 0 5.1 M17.5 14.9c2.2.45 3.7 1.65 3.7 3.65v1.25",
                        false, true, 0.95f);

            case ICON_INBOX:
                if (filled) {
                    return new Spec("inbox_f2",
                            "M5.8 3.6h12.4A3.4 3.4 0 0 1 21.6 7v7.5a3.4 3.4 0 0 1-3.4 3.4h-6.65l-3.65 3.45c-.46.42-1.2.1-1.2-.53V17.9h-.9A3.4 3.4 0 0 1 2.4 14.5V7a3.4 3.4 0 0 1 3.4-3.4Z " +
                            "M7.4 8.8h9.2a.85.85 0 0 1 0 1.7H7.4a.85.85 0 0 1 0-1.7Z " +
                            "M7.4 12.1h6.0a.85.85 0 0 1 0 1.7H7.4a.85.85 0 0 1 0-1.7Z",
                            true, false);
                }
                return new Spec("inbox_o2",
                        "M5.8 4.0h12.4a2.8 2.8 0 0 1 2.8 2.8v7.6a2.8 2.8 0 0 1-2.8 2.8h-6.5l-3.85 3.55c-.42.38-1.15.08-1.15-.48V17.2h-.9A2.8 2.8 0 0 1 3 14.4V6.8A2.8 2.8 0 0 1 5.8 4.0Z " +
                        "M7.8 9.2h8.4M7.8 12.6h5.2",
                        false, true,
                        "M5.8 4.0h12.4a2.8 2.8 0 0 1 2.8 2.8v7.6a2.8 2.8 0 0 1-2.8 2.8h-12.4a2.8 2.8 0 0 1-2.8-2.8V6.8A2.8 2.8 0 0 1 5.8 4.0Z",
                        false, false);

            case ICON_DM_FEED:
                if (filled) {
                    return new Spec("dm_feed_f1",
                            "M5.8 3.6h12.4A3.4 3.4 0 0 1 21.6 7v7.5a3.4 3.4 0 0 1-3.4 3.4h-6.65l-3.65 3.45c-.46.42-1.2.1-1.2-.53V17.9h-.9A3.4 3.4 0 0 1 2.4 14.5V7a3.4 3.4 0 0 1 3.4-3.4Z " +
                            "M9.8 7.8v5.9l5.3-2.95-5.3-2.95Z",
                            true, false);
                }
                return new Spec("dm_feed_o1",
                        "M5.8 4.0h12.4a2.8 2.8 0 0 1 2.8 2.8v7.6a2.8 2.8 0 0 1-2.8 2.8h-6.5l-3.85 3.55c-.42.38-1.15.08-1.15-.48V17.2h-.9A2.8 2.8 0 0 1 3 14.4V6.8A2.8 2.8 0 0 1 5.8 4.0Z",
                        false, true,
                        "M10.1 8.0v5.4l4.8-2.7-4.8-2.7Z",
                        false, false);

            case ICON_PROFILE:
                if (filled) {
                    return new Spec("prof_f2",
                            "M12 11.5a3.85 3.85 0 1 1 0-7.7a3.85 3.85 0 0 1 0 7.7Z " +
                            "M4.1 19.6v-.9c0-2.65 3.55-4.7 7.9-4.7s7.9 2.05 7.9 4.7v.9c0 .88-.72 1.6-1.6 1.6H5.7c-.88 0-1.6-.72-1.6-1.6Z",
                            false, false);
                }
                return new Spec("prof_o2",
                        "M12 11.4a3.6 3.6 0 1 0 0-7.2a3.6 3.6 0 1 0 0 7.2Z " +
                        "M4.5 20.1v-1.1c0-2.3 3.15-4.3 7.5-4.3s7.5 2.0 7.5 4.3v1.1",
                        false, true,
                        "M12 11.4a3.4 3.4 0 1 0 0-6.8a3.4 3.4 0 1 0 0 6.8Z",
                        false, false);

            case ICON_GRID:
                if (filled) {
                    return new Spec("grid_f2",
                            "M4.4 3.8h5.2A1.6 1.6 0 0 1 11.2 5.4v5.2a1.6 1.6 0 0 1-1.6 1.6H4.4a1.6 1.6 0 0 1-1.6-1.6V5.4a1.6 1.6 0 0 1 1.6-1.6Z " +
                            "M14.4 13.2h5.2a1.6 1.6 0 0 1 1.6 1.6v5.2a1.6 1.6 0 0 1-1.6 1.6h-5.2a1.6 1.6 0 0 1-1.6-1.6v-5.2a1.6 1.6 0 0 1 1.6-1.6Z",
                            false, false,
                            "M14.4 3.8h5.2A1.6 1.6 0 0 1 21.2 5.4v5.2a1.6 1.6 0 0 1-1.6 1.6h-5.2a1.6 1.6 0 0 1-1.6-1.6V5.4a1.6 1.6 0 0 1 1.6-1.6Z " +
                            "M4.4 13.2h5.2a1.6 1.6 0 0 1 1.6 1.6v5.2a1.6 1.6 0 0 1-1.6 1.6H4.4a1.6 1.6 0 0 1-1.6-1.6v-5.2a1.6 1.6 0 0 1 1.6-1.6Z",
                            false, false);
                }
                return new Spec("grid_o2",
                        "M4.6 4.0h4.8A1.4 1.4 0 0 1 10.8 5.4v4.8a1.4 1.4 0 0 1-1.4 1.4H4.6a1.4 1.4 0 0 1-1.4-1.4V5.4A1.4 1.4 0 0 1 4.6 4.0Z " +
                        "M14.6 13.2h4.8a1.4 1.4 0 0 1 1.4 1.4v4.8a1.4 1.4 0 0 1-1.4 1.4h-4.8a1.4 1.4 0 0 1-1.4-1.4v-4.8a1.4 1.4 0 0 1 1.4-1.4Z",
                        false, true,
                        "M14.6 4.0h4.8a1.4 1.4 0 0 1 1.4 1.4v4.8a1.4 1.4 0 0 1-1.4 1.4h-4.8a1.4 1.4 0 0 1-1.4-1.4V5.4a1.4 1.4 0 0 1 1.4-1.4Z " +
                        "M4.6 13.2h4.8a1.4 1.4 0 0 1 1.4 1.4v4.8a1.4 1.4 0 0 1-1.4 1.4H4.6a1.4 1.4 0 0 1-1.4-1.4v-4.8a1.4 1.4 0 0 1 1.4-1.4Z",
                        false, true);

            case ICON_FIRE:
                if (filled) {
                    return new Spec("fire_f3",
                            "M13.6 2.1c.7 2.45-.18 4.65-1.75 6.25c1.18.65 2.15 1.65 2.68 2.95c.55-1.1.7-2.38.42-3.6c3.05 1.85 4.95 5.15 4.95 8.35a7.9 7.9 0 0 1-15.8 0c0-3.25 1.72-6.45 4.55-9.15c1.9-1.8 3.65-3.25 4.95-4.8Z " +
                            "M11.9 19.6a2.95 2.95 0 0 0 2.95-2.95c0-1.52-.9-2.82-2.28-3.85c-.78 1.18-1.92 1.85-3.05 2.12c-.3.56-.45 1.1-.45 1.73a2.85 2.85 0 0 0 2.83 2.95Z",
                            true, false,
                            "M11.9 19.6a2.85 2.85 0 0 0 2.85-2.85c0-1.48-.88-2.72-2.2-3.7c-.76 1.12-1.86 1.78-2.95 2.05c-.28.54-.44 1.06-.44 1.65a2.75 2.75 0 0 0 2.74 2.85Z",
                            false, false);
                }
                return new Spec("fire_o3",
                        "M13.3 2.7c.6 2.25-.22 4.25-1.68 5.75c1.15.7 2.05 1.72 2.52 2.92c.48-.95.62-2.05.38-3.12c2.75 1.7 4.45 4.65 4.45 7.55a7.0 7.0 0 0 1-14.0 0c0-3.05 1.7-5.95 4.4-8.48c1.6-1.48 2.85-2.95 3.93-4.62Z",
                        false, true,
                        "M11.9 19.4a2.7 2.7 0 0 0 2.7-2.7c0-1.42-.85-2.55-2.12-3.4c-.7 1.05-1.72 1.65-2.72 1.9c-.26.5-.42.98-.42 1.52a2.6 2.6 0 0 0 2.56 2.68Z",
                        false, false);

            case ICON_PALETTE:
                if (filled) {
                    return new Spec("pal_f2",
                            "M12 21.5c-5.3 0-9.6-4.25-9.6-9.55S6.7 2.4 12 2.4c5.55 0 9.6 3.85 9.6 8.7c0 2.8-1.95 4.55-4.4 4.55h-1.7c-.6 0-1.08.48-1.08 1.08c0 .3.16.58.38.94c.22.36.44.78.44 1.25c0 1.48-1.35 2.58-3.24 2.58Z " +
                            "M6.7 13.0a1.35 1.35 0 1 0 0-2.7a1.35 1.35 0 1 0 0 2.7Z " +
                            "M9.2 8.7a1.35 1.35 0 1 0 0-2.7a1.35 1.35 0 1 0 0 2.7Z " +
                            "M14.8 8.7a1.35 1.35 0 1 0 0-2.7a1.35 1.35 0 1 0 0 2.7Z " +
                            "M17.3 13.0a1.35 1.35 0 1 0 0-2.7a1.35 1.35 0 1 0 0 2.7Z",
                            true, false,
                            "M6.7 12.8a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                            "M9.2 8.5a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                            "M14.8 8.5a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                            "M17.3 12.8a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z",
                            false, false);
                }
                return new Spec("pal_o2",
                        "M12 21c-5.0 0-9-4.0-9-9s4.0-9 9-9c5.2 0 9 3.6 9 8.2c0 2.5-1.7 4.2-4 4.2h-1.8a1.4 1.4 0 0 0-1.4 1.4c0 .5.3.9.5 1.4c.2.4.2 1-.3 1.7c-.5.7-1.2 1.1-2 1.1Z",
                        false, true,
                        "M7.1 12.3a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                        "M9.6 8.3a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                        "M14.4 8.3a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z " +
                        "M16.9 12.3a1.15 1.15 0 1 0 0-2.3a1.15 1.15 0 1 0 0 2.3Z",
                        false, false);

            case ICON_DOCK:
                if (filled) {
                    return new Spec("dock_f3",
                            "M6.0 14.4h12.0a2.3 2.3 0 0 1 0 4.6H6.0a2.3 2.3 0 0 1 0-4.6Z " +
                            "M8.4 17.65a.95.95 0 1 0 0-1.9a.95.95 0 1 0 0 1.9Z " +
                            "M12.0 17.65a.95.95 0 1 0 0-1.9a.95.95 0 1 0 0 1.9Z " +
                            "M15.6 17.65a.95.95 0 1 0 0-1.9a.95.95 0 1 0 0 1.9Z " +
                            "M9.4 4.4h5.2a.75.75 0 0 1 0 1.5H9.4a.75.75 0 0 1 0-1.5Z",
                            true, false,
                            "M6.6 2.4h10.8A2.6 2.6 0 0 1 20.0 5v14a2.6 2.6 0 0 1-2.6 2.6H6.6A2.6 2.6 0 0 1 4.0 19V5a2.6 2.6 0 0 1 2.6-2.6Z",
                            false, false);
                }
                return new Spec("dock_o3",
                        "M6.8 2.8h10.4A2.2 2.2 0 0 1 19.4 5v14a2.2 2.2 0 0 1-2.2 2.2H6.8A2.2 2.2 0 0 1 4.6 19V5a2.2 2.2 0 0 1 2.2-2.2Z",
                        false, true,
                        "M6.6 14.6h10.8a1.9 1.9 0 0 1 0 3.8H6.6a1.9 1.9 0 0 1 0-3.8Z M9.5 5.2h5.0",
                        false, false);

            case ICON_COG:
                if (filled) {
                    return new Spec("cog_f3",
                            "M10.16 4.78L10.72 2.23Q12.00 1.75 13.28 2.23L13.84 4.78L15.80 5.59L18.00 4.19Q19.25 4.75 19.81 6.00L18.41 8.20L19.22 10.16L21.77 10.72Q22.25 12.00 21.77 13.28L19.22 13.84L18.41 15.80L19.81 18.00Q19.25 19.25 18.00 19.81L15.80 18.41L13.84 19.22L13.28 21.77Q12.00 22.25 10.72 21.77L10.16 19.22L8.20 18.41L6.00 19.81Q4.75 19.25 4.19 18.00L5.59 15.80L4.78 13.84L2.23 13.28Q1.75 12.00 2.23 10.72L4.78 10.16L5.59 8.20L4.19 6.00Q4.75 4.75 6.00 4.19L8.20 5.59Z " +
                            "M12 15.6a3.6 3.6 0 1 0 0-7.2a3.6 3.6 0 1 0 0 7.2Z",
                            true, false,
                            "M12 14.0a2.0 2.0 0 1 0 0-4.0a2.0 2.0 0 1 0 0 4.0Z", false, false);
                }
                return new Spec("cog_o3",
                        "M12 15.2a3.2 3.2 0 1 0 0-6.4a3.2 3.2 0 1 0 0 6.4Z " +
                        "M10.16 4.78L10.72 2.23Q12.00 1.75 13.28 2.23L13.84 4.78L15.80 5.59L18.00 4.19Q19.25 4.75 19.81 6.00L18.41 8.20L19.22 10.16L21.77 10.72Q22.25 12.00 21.77 13.28L19.22 13.84L18.41 15.80L19.81 18.00Q19.25 19.25 18.00 19.81L15.80 18.41L13.84 19.22L13.28 21.77Q12.00 22.25 10.72 21.77L10.16 19.22L8.20 18.41L6.00 19.81Q4.75 19.25 4.19 18.00L5.59 15.80L4.78 13.84L2.23 13.28Q1.75 12.00 2.23 10.72L4.78 10.16L5.59 8.20L4.19 6.00Q4.75 4.75 6.00 4.19L8.20 5.59Z",
                        false, true,
                        "M12 14.0a2.0 2.0 0 1 0 0-4.0a2.0 2.0 0 1 0 0 4.0Z", false, false);

            case ICON_DOWNLOAD:
                if (filled) {
                    return new Spec("dl_f2",
                            "M12 3.2a1.1 1.1 0 0 1 1.1 1.1v7.3l2.25-2.25a1.1 1.1 0 1 1 1.56 1.56l-4.13 4.13a1.1 1.1 0 0 1-1.56 0L7.09 10.9a1.1 1.1 0 0 1 1.56-1.56l2.25 2.25V4.3A1.1 1.1 0 0 1 12 3.2Z " +
                            "M4.6 18.8a1.1 1.1 0 0 1 1.1-1.1h12.6a1.1 1.1 0 0 1 0 2.2H5.7a1.1 1.1 0 0 1-1.1-1.1Z",
                            false, false,
                            "M4.5 14.2v3.3A2.5 2.5 0 0 0 7 20h10a2.5 2.5 0 0 0 2.5-2.5v-3.3h-2.1v3.3a.4.4 0 0 1-.4.4H7a.4.4 0 0 1-.4-.4v-3.3H4.5Z",
                            false, false);
                }
                return new Spec("dl_o2",
                        "M12 4.0v10.2M7.6 10.4L12 14.8l4.4-4.4",
                        false, true,
                        "M4.6 15.2v2.4A2.2 2.2 0 0 0 6.8 19.8h10.4a2.2 2.2 0 0 0 2.2-2.2v-2.4",
                        false, true, 1.0f);

            case ICON_SHIELD:
                if (filled) {
                    return new Spec("shield_f2",
                            "M18.6 4.4L12 2.2L5.4 4.4A2 2 0 0 0 4 6.3v5.1c0 5.1 3.25 8.55 7.3 10.2a1.85 1.85 0 0 0 1.4 0C16.75 19.95 20 16.5 20 11.4V6.3a2 2 0 0 0-1.4-1.9Z " +
                            "M10.4 15.5a.9.9 0 0 1-.64-.26l-2.3-2.3a.9.9 0 1 1 1.28-1.28l1.66 1.66l4.86-4.86a.9.9 0 1 1 1.28 1.28l-5.5 5.5a.9.9 0 0 1-.64.26Z",
                            true, false,
                            "M12 3.2v17.4c3.5-1.5 6.4-4.5 6.4-9.0V6.5L12 4.4Z", false, false);
                }
                return new Spec("shield_o2",
                        "M12 2.8l7 2.4v5.7c0 4.6-2.9 7.8-7 9.5c-4.1-1.7-7-4.9-7-9.5V5.2l7-2.4Z " +
                        "M9.0 12.2l2.1 2.1l4.1-4.1",
                        false, true,
                        "M12 2.8l7 2.4v5.7c0 4.6-2.9 7.8-7 9.5V2.8Z", false, false);

            case ICON_GLOBE:
                if (filled) {
                    return new Spec("globe_f2",
                            "M12 21.2a9.2 9.2 0 1 0 0-18.4a9.2 9.2 0 1 0 0 18.4Z " +
                            "M12 3.5c2.25 2.3 3.4 5.25 3.4 8.5s-1.15 6.2-3.4 8.5c-2.25-2.3-3.4-5.25-3.4-8.5s1.15-6.2 3.4-8.5Z " +
                            "M3.6 9.2h16.8M3.6 14.8h16.8",
                            false, true,
                            "M12 20.5a8.5 8.5 0 1 0 0-17a8.5 8.5 0 1 0 0 17Z", false, false);
                }
                return new Spec("globe_o2",
                        "M12 20.8a8.8 8.8 0 1 0 0-17.6a8.8 8.8 0 1 0 0 17.6Z",
                        false, true,
                        "M12 3.2c2.45 2.4 3.7 5.5 3.7 8.8s-1.25 6.4-3.7 8.8c-2.45-2.4-3.7-5.5-3.7-8.8s1.25-6.4 3.7-8.8Z " +
                        "M3.6 9.3h16.8M3.6 14.7h16.8",
                        false, true, 0.85f);

            case ICON_BADGE:
                if (filled) {
                    // Authentic 10-petal Material/Apple scalloped seal with bold bright check over hierarchical body
                    return new Spec("badge_f3",
                            "M10.4 15.7a.98.98 0 0 1-.7-.29l-2.3-2.3a.98.98 0 1 1 1.38-1.38l1.62 1.62l4.82-4.82a.98.98 0 1 1 1.38 1.38l-5.5 5.5a.98.98 0 0 1-.7.29Z",
                            false, false,
                            "M12.00 3.60Q15.59 0.96 16.94 5.20Q21.39 5.18 19.99 9.40Q23.61 12.00 19.99 14.60Q21.39 18.82 16.94 18.80Q15.59 23.04 12.00 20.40Q8.41 23.04 7.06 18.80Q2.61 18.82 4.01 14.60Q0.39 12.00 4.01 9.40Q2.61 5.18 7.06 5.20Q8.41 0.96 12.00 3.60Z",
                            false, false);
                }
                return new Spec("badge_o3",
                        "M12.00 3.60Q15.59 0.96 16.94 5.20Q21.39 5.18 19.99 9.40Q23.61 12.00 19.99 14.60Q21.39 18.82 16.94 18.80Q15.59 23.04 12.00 20.40Q8.41 23.04 7.06 18.80Q2.61 18.82 4.01 14.60Q0.39 12.00 4.01 9.40Q2.61 5.18 7.06 5.20Q8.41 0.96 12.00 3.60Z",
                        false, true,
                        "M8.6 12.2l2.3 2.3l4.6-4.6", true, true, 1.15f);

            case ICON_SPARK:
                if (filled) {
                    return new Spec("spark_f2",
                            "M10.2 3.0C11.0 8.2 13.6 10.8 18.8 11.6C13.6 12.4 11.0 15.0 10.2 20.2C9.4 15.0 6.8 12.4 1.6 11.6C6.8 10.8 9.4 8.2 10.2 3.0Z",
                            false, false,
                            "M18.6 13.8C19.05 16.25 20.15 17.35 22.6 17.8C20.15 18.25 19.05 19.35 18.6 21.8C18.15 19.35 17.05 18.25 14.6 17.8C17.05 17.35 18.15 16.25 18.6 13.8Z",
                            false, false);
                }
                return new Spec("spark_o2",
                        "M10.4 3.4c.72 4.75 3.18 7.2 7.95 7.95c-4.77.75-7.23 3.2-7.95 7.95c-.72-4.75-3.18-7.2-7.95-7.95c4.77-.75 7.23-3.2 7.95-7.95Z",
                        false, true,
                        "M18.6 15.2c.32 1.8 1.25 2.72 3.05 3.05c-1.8.32-2.73 1.25-3.05 3.05c-.32-1.8-1.25-2.73-3.05-3.05c1.8-.33 2.73-1.25 3.05-3.05Z",
                        false, true, 0.9f);

            case ICON_HEART:
                if (filled) {
                    return new Spec("heart_f2",
                            "M12 20.6l-1.35-1.22C5.7 14.9 2.5 12 2.5 8.45C2.5 5.55 4.78 3.3 7.65 3.3c1.62 0 3.18.75 4.35 1.98C13.17 4.05 14.73 3.3 16.35 3.3c2.87 0 5.15 2.25 5.15 5.15c0 3.55-3.2 6.45-8.15 10.95L12 20.6Z",
                            false, false,
                            "M6.5 7.2a2.2 2.2 0 0 1 2.2-2.2", false, true, 0.9f);
                }
                return new Spec("heart_o2",
                        "M12 20.2l-1.25-1.14C6.1 14.8 3.1 12.1 3.1 8.75C3.1 6.08 5.2 4 7.85 4c1.55 0 3.05.75 4.15 1.95C13.1 4.75 14.6 4 16.15 4c2.65 0 4.75 2.08 4.75 4.75c0 3.35-3 6.05-7.65 10.31L12 20.2Z",
                        false, true,
                        "M12 19.6C7.6 15.6 4.0 12.4 4.0 8.8C4.0 6.6 5.6 4.8 7.85 4.8c1.5 0 2.9.75 4.15 2.05c1.25-1.3 2.65-2.05 4.15-2.05c2.25 0 3.85 1.8 3.85 4.0c0 3.6-3.6 6.8-8.0 10.8Z",
                        false, false);

            case ICON_EDIT:
                if (filled) {
                    // Authentic square.and.pencil composition
                    return new Spec("edit_f2",
                            "M9.4 15.2l-.85 3.05l3.05-.85l8.35-8.35l-2.2-2.2L9.4 15.2Z " +
                            "M18.95 5.85a1.55 1.55 0 0 1 2.2 2.2l-.45.45l-2.2-2.2l.45-.45Z",
                            false, false,
                            "M5.6 4.6h6.8a1 1 0 0 1 0 2H5.6A1.2 1.2 0 0 0 4.4 7.8v10.6a1.2 1.2 0 0 0 1.2 1.2h10.6a1.2 1.2 0 0 0 1.2-1.2v-6.8a1 1 0 0 1 2 0v6.8a3.2 3.2 0 0 1-3.2 3.2H5.6a3.2 3.2 0 0 1-3.2-3.2V7.8a3.2 3.2 0 0 1 3.2-3.2Z",
                            false, false);
                }
                return new Spec("edit_o2",
                        "M9.4 14.6l-.8 3.0l3.0-.8l8.6-8.6a1.55 1.55 0 0 0-2.2-2.2l-8.6 8.6Z M16.4 7.6l2.2 2.2",
                        false, true,
                        "M12 4.8H6.2A2.4 2.4 0 0 0 3.8 7.2v10.6a2.4 2.4 0 0 0 2.4 2.4h10.6a2.4 2.4 0 0 0 2.4-2.4V12",
                        false, true, 0.95f);

            case ICON_HISTORY:
                return new Spec("hist2",
                        "M4.5 9.2A8.5 8.5 0 1 1 5.6 17.5M4.2 4.5v4.9h4.9M12 7.5v4.8l3.4 2",
                        false, true,
                        "M12 20.5a8.5 8.5 0 1 0 0-17a8.5 8.5 0 1 0 0 17Z",
                        false, false);

            case ICON_BOLT:
                if (filled) {
                    return new Spec("bolt_f2",
                            "M13.2 2.4L5.6 12.6q-.4.54.02 1.04t.98.5H11l-1.1 6.7a.82.82 0 0 0 1.46.66l7.8-10.3q.4-.54-.02-1.04t-.98-.5H13.5l1.1-6.6a.82.82 0 0 0-1.4-.66Z",
                            false, false,
                            "M12 19.8a7.8 7.8 0 1 0 0-15.6a7.8 7.8 0 1 0 0 15.6Z", false, false);
                }
                return new Spec("bolt_o2",
                        "M13.2 3L6 12.8h5.2l-1 8.2l7.8-10.2h-5.2L13.2 3Z",
                        false, true);

            case ICON_MUSIC:
                if (filled) {
                    return new Spec("music_f2",
                            "M8.5 21a3.2 3.2 0 1 1 2.2-5.52V6.6q0-.72.46-1.24t1.19-.66l5.6-1.35a1.1 1.1 0 0 1 1.35 1.07V15.4a3.2 3.2 0 1 1-1.85-2.9V7.55l-4.9 1.18V17.8A3.2 3.2 0 0 1 8.5 21Z",
                            false, false,
                            "M10.7 7.6l8.6-2.0v2.6l-8.6 2.0Z", false, false);
                }
                return new Spec("music_o2",
                        "M7.6 18.6a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0Z M12.8 18.6V5.5l6.4-1.5v11.1 M14.0 15.6a2.6 2.6 0 1 0 5.2 0a2.6 2.6 0 1 0-5.2 0Z",
                        false, true);

            case ICON_EYE:
                if (filled) {
                    return new Spec("eye_f2",
                            "M12 15.6a3.6 3.6 0 1 0 0-7.2a3.6 3.6 0 1 0 0 7.2Z",
                            false, false,
                            "M12 18.8c-4.45 0-8.2-2.65-9.85-6.4a1.1 1.1 0 0 1 0-.8C3.8 7.85 7.55 5.2 12 5.2s8.2 2.65 9.85 6.4q.15.4 0 .8c-1.65 3.75-5.4 6.4-9.85 6.4Z " +
                            "M12 15.6a3.6 3.6 0 1 0 0-7.2a3.6 3.6 0 1 0 0 7.2Z",
                            true, false);
                }
                return new Spec("eye_o2",
                        "M2.6 12C4.4 8.2 7.9 5.8 12 5.8s7.6 2.4 9.4 6.2c-1.8 3.8-5.3 6.2-9.4 6.2S4.4 15.8 2.6 12Z",
                        false, true,
                        "M12 14.8a2.8 2.8 0 1 0 0-5.6a2.8 2.8 0 1 0 0 5.6Z", false, false);

            case ICON_TUNE:
                if (filled) {
                    // SF slider.horizontal.3 hierarchical: dimmed horizontal tracks + bright filled circular knobs!
                    return new Spec("tune_f2",
                            "M8.6 8.3a2.2 2.2 0 1 0 0-4.4a2.2 2.2 0 1 0 0 4.4Z " +
                            "M15.4 14.2a2.2 2.2 0 1 0 0-4.4a2.2 2.2 0 1 0 0 4.4Z " +
                            "M10.2 20.1a2.2 2.2 0 1 0 0-4.4a2.2 2.2 0 1 0 0 4.4Z",
                            false, false,
                            "M3.6 6.1h16.8M3.6 12h16.8M3.6 17.9h16.8",
                            false, true, 0.95f);
                }
                return new Spec("tune_o2",
                        "M3.5 6.5h3.2M11.1 6.5h9.4M8.9 8.4a1.9 1.9 0 1 0 0-3.8a1.9 1.9 0 1 0 0 3.8Z " +
                        "M3.5 12h9.4M17.3 12h3.2M15.1 13.9a1.9 1.9 0 1 0 0-3.8a1.9 1.9 0 1 0 0 3.8Z " +
                        "M3.5 17.5h4.2M12.1 17.5h8.4M9.9 19.4a1.9 1.9 0 1 0 0-3.8a1.9 1.9 0 1 0 0 3.8Z",
                        false, true);

            case ICON_PLAY:
                if (filled) {
                    return new Spec("play_f2",
                            "M9.4 16.0V8.0c0-.58.62-.94 1.12-.64l6.8 4.0c.48.28.48.98 0 1.26l-6.8 4.0c-.5.3-1.12-.06-1.12-.62Z",
                            false, false,
                            "M5.4 4.2h13.2A2.8 2.8 0 0 1 21.4 7v10a2.8 2.8 0 0 1-2.8 2.8H5.4A2.8 2.8 0 0 1 2.6 17V7a2.8 2.8 0 0 1 2.8-2.8Z " +
                            "M9.4 16.0V8.0c0-.58.62-.94 1.12-.64l6.8 4.0c.48.28.48.98 0 1.26l-6.8 4.0c-.5.3-1.12-.06-1.12-.62Z",
                            true, false);
                }
                return new Spec("play_o2",
                        "M9.5 8.2l6.6 3.8l-6.6 3.8V8.2Z",
                        false, true,
                        "M5.4 4.6h13.2A2.4 2.4 0 0 1 21 7v10a2.4 2.4 0 0 1-2.4 2.4H5.4A2.4 2.4 0 0 1 3 17V7a2.4 2.4 0 0 1 2.4-2.4Z",
                        false, true, 0.9f);

            case ICON_CLOUD:
                if (filled) {
                    return new Spec("cloud_f",
                            "M6.8 19.2a4.8 4.8 0 0 1-.4-9.58A6.2 6.2 0 0 1 18.1 8.9a4.4 4.4 0 0 1-.5 8.75H6.8v1.55Z",
                            false, false);
                }
                return new Spec("cloud_o",
                        "M7 18.5h10.4a4.1 4.1 0 0 0 .5-8.17A5.8 5.8 0 0 0 6.6 9.5A4.3 4.3 0 0 0 7 18.5Z",
                        false, true);

            case ICON_CODE:
                return new Spec("code",
                        "M8.2 7.2L3.4 12l4.8 4.8M15.8 7.2L20.6 12l-4.8 4.8M13.5 5.4l-3 13.2",
                        false, true);

            case ICON_BOOK:
                if (filled) {
                    return new Spec("book_f",
                            "M6.5 3.2h7.3l5.2 5.2V19a2.2 2.2 0 0 1-2.2 2.2H6.5A2.2 2.2 0 0 1 4.3 19V5.4a2.2 2.2 0 0 1 2.2-2.2Z " +
                            "M8 11.4h8a.85.85 0 0 1 0 1.7H8a.85.85 0 0 1 0-1.7Z " +
                            "M8 15.2h5.2a.85.85 0 0 1 0 1.7H8a.85.85 0 0 1 0-1.7Z",
                            true, false);
                }
                return new Spec("book",
                        "M6.5 3.6h7.2L18.4 8.3V19a2 2 0 0 1-2 2H6.5a2 2 0 0 1-2-2V5.6a2 2 0 0 1 2-2Z " +
                        "M13.5 3.6v4.8h4.8M8.2 12.2h7.6M8.2 15.8h5.2",
                        false, true);

            case ICON_INFO:
                if (filled) {
                    return new Spec("info_f",
                            "M12 21.5a9.5 9.5 0 1 0 0-19a9.5 9.5 0 1 0 0 19Z " +
                            "M12 7.2a1.15 1.15 0 1 1 0 2.3a1.15 1.15 0 0 1 0-2.3Z " +
                            "M11 11.4a1 1 0 0 1 2 0v5.1a1 1 0 0 1-2 0v-5.1Z",
                            true, false);
                }
                return new Spec("info",
                        "M12 20.5a8.5 8.5 0 1 0 0-17a8.5 8.5 0 1 0 0 17Z M12 11.2v4.8M12 8.2v.1",
                        false, true);

            case ICON_BRIGHTNESS:
            case ICON_SUN:
                if (filled) {
                    return new Spec("sun_f2",
                            "M12 16.4a4.4 4.4 0 1 0 0-8.8a4.4 4.4 0 1 0 0 8.8Z",
                            false, false,
                            "M11.1 4.2V2.6a.9.9 0 1 1 1.8 0v1.6a.9.9 0 1 1-1.8 0Z " +
                            "M11.1 21.4v-1.6a.9.9 0 1 1 1.8 0v1.6a.9.9 0 1 1-1.8 0Z " +
                            "M2.6 11.1h1.6a.9.9 0 1 1 0 1.8H2.6a.9.9 0 1 1 0-1.8Z " +
                            "M19.8 11.1h1.6a.9.9 0 1 1 0 1.8h-1.6a.9.9 0 1 1 0-1.8Z " +
                            "M5.35 6.62L4.22 5.49a.9.9 0 1 1 1.27-1.27l1.13 1.13a.9.9 0 1 1-1.27 1.27Z " +
                            "M18.51 19.78l-1.13-1.13a.9.9 0 1 1 1.27-1.27l1.13 1.13a.9.9 0 1 1-1.27 1.27Z " +
                            "M17.38 5.35l1.13-1.13a.9.9 0 1 1 1.27 1.27l-1.13 1.13a.9.9 0 1 1-1.27-1.27Z " +
                            "M4.22 18.51l1.13-1.13a.9.9 0 1 1 1.27 1.27l-1.13 1.13a.9.9 0 1 1-1.27-1.27Z",
                            false, false);
                }
                return new Spec("sun_o2",
                        "M12 15.8a3.8 3.8 0 1 0 0-7.6a3.8 3.8 0 1 0 0 7.6Z",
                        false, true,
                        "M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6l1.4 1.4M17 17l1.4 1.4M18.4 5.6L17 7M7 17l-1.4 1.4",
                        false, true, 0.9f);

            case ICON_VOLUME:
                if (filled) {
                    return new Spec("vol_f2",
                            "M3.6 9.1h3.2l4.35-3.65q.48-.4.96-.17t.49.78v11.88q0 .56-.49.78t-.96-.17L6.8 14.9H3.6a1.3 1.3 0 0 1-1.3-1.3v-3.2a1.3 1.3 0 0 1 1.3-1.3Z",
                            false, false,
                            "M15.1 9.0a.85.85 0 0 1 1.2.15a5 5 0 0 1 0 5.7a.85.85 0 1 1-1.35-1.03a3.3 3.3 0 0 0 0-3.64a.85.85 0 0 1 .15-1.18Z " +
                            "M17.85 6.45a.85.85 0 0 1 1.2.12a8.6 8.6 0 0 1 0 10.86a.85.85 0 1 1-1.34-1.05a6.9 6.9 0 0 0 0-8.76a.85.85 0 0 1 .14-1.17Z",
                            false, false);
                }
                return new Spec("vol_o2",
                        "M3.8 9.2h3.2l4.6-3.8v13.2L7 14.8H3.8a1.1 1.1 0 0 1-1.1-1.1v-3.4a1.1 1.1 0 0 1 1.1-1.1Z",
                        false, true,
                        "M15.6 9.3a4.4 4.4 0 0 1 0 5.4M18.2 6.8a8 8 0 0 1 0 10.4",
                        false, true, 0.9f);

            case ICON_TAG:
                if (filled) {
                    return new Spec("tag_f",
                            "M12.3 20.6l-8.9-8.9q-.45-.45-.45-1.1V4.8A1.8 1.8 0 0 1 4.8 3h5.8q.65 0 1.1.45l8.9 8.9q.55.55.55 1.35t-.55 1.35l-5.6 5.55q-.55.55-1.35.55t-1.35-.55Z " +
                            "M7.4 8.6a1.3 1.3 0 1 0 0-2.6a1.3 1.3 0 1 0 0 2.6Z",
                            true, false);
                }
                return new Spec("tag_o",
                        "M12.6 20.1l-8.5-8.5V4.8A1.4 1.4 0 0 1 5.5 3.4h6.8l8.5 8.5a1.6 1.6 0 0 1 0 2.25l-5.95 5.95a1.6 1.6 0 0 1-2.25 0Z M7.6 8.3a1 1 0 1 0 0-2a1 1 0 1 0 0 2Z",
                        false, true);

            case ICON_LAYERS:
                if (filled) {
                    return new Spec("layers_f2",
                            "M12 3.6l8.4 4.9L12 13.4L3.6 8.5L12 3.6Z",
                            false, false,
                            "M12 15.2l6.9-4.0l1.5.88L12 17L3.6 12.08l1.5-.88L12 15.2Z " +
                            "M12 18.9l6.9-4.0l1.5.88L12 20.7L3.6 15.78l1.5-.88L12 18.9Z",
                            false, false);
                }
                return new Spec("layers_o2",
                        "M12 4L3.8 8.8L12 13.6l8.2-4.8L12 4Z",
                        false, true,
                        "M3.8 13.2L12 18l8.2-4.8M3.8 16.8L12 21.6l8.2-4.8",
                        false, true, 0.9f);

            case ICON_TRASH:
                if (filled) {
                    return new Spec("trash_f2",
                            "M9.4 3.4h5.2a1 1 0 0 1 1 1v1h3.6a.9.9 0 0 1 0 1.8H4.8a.9.9 0 0 1 0-1.8h3.6v-1a1 1 0 0 1 1-1Z",
                            false, false,
                            "M5 7.2h14l-.9 11.8A2 2 0 0 1 16.1 21H7.9a2 2 0 0 1-2-2L5 7.2Z " +
                            "M9.4 10.6a.8.8 0 0 1 1.6 0v6.2a.8.8 0 0 1-1.6 0v-6.2Z " +
                            "M13 10.6a.8.8 0 0 1 1.6 0v6.2a.8.8 0 0 1-1.6 0v-6.2Z",
                            true, false);
                }
                return new Spec("trash",
                        "M4.8 6.5h14.4M9.4 6.5V4.6a1 1 0 0 1 1-1h3.2a1 1 0 0 1 1 1v1.9 M6.6 6.5l.8 12.6a1.6 1.6 0 0 0 1.6 1.5h6a1.6 1.6 0 0 0 1.6-1.5l.8-12.6 M10.2 10.6v6M13.8 10.6v6",
                        false, true);

            case ICON_REFRESH:
                return new Spec("refresh",
                        "M19.4 9.5A8 8 0 1 0 18.8 16.5M20 4.5v5h-5",
                        false, true);

            case ICON_LOCK:
                if (filled) {
                    return new Spec("lock_f2",
                            "M6.5 21A2.2 2.2 0 0 1 4.3 18.8v-7.6A2.2 2.2 0 0 1 6.5 9h11a2.2 2.2 0 0 1 2.2 2.2v7.6A2.2 2.2 0 0 1 17.5 21h-11Z " +
                            "M12 16.5a1.5 1.5 0 1 0 0-3a1.5 1.5 0 1 0 0 3Z",
                            true, false,
                            "M8.6 9.5V7.2a3.4 3.4 0 1 1 6.8 0v2.3", false, true, 1.05f);
                }
                return new Spec("lock_o",
                        "M6.5 9.8h11a1.8 1.8 0 0 1 1.8 1.8v7.2a1.8 1.8 0 0 1-1.8 1.8h-11a1.8 1.8 0 0 1-1.8-1.8v-7.2a1.8 1.8 0 0 1 1.8-1.8Z M8.3 9.8V7.2a3.7 3.7 0 1 1 7.4 0v2.6 M12 14.6v1.8",
                        false, true);

            case ICON_CLOCK:
                if (filled) {
                    return new Spec("clock_f2",
                            "M11.1 7.2a.9.9 0 0 1 1.8 0v4.35l3.05 1.85a.9.9 0 1 1-.92 1.55l-3.48-2.1a.9.9 0 0 1-.45-.78V7.2Z",
                            false, false,
                            "M12 21.5a9.5 9.5 0 1 0 0-19a9.5 9.5 0 1 0 0 19Z", false, false);
                }
                return new Spec("clock_o",
                        "M12 20.8a8.8 8.8 0 1 0 0-17.6a8.8 8.8 0 1 0 0 17.6Z M12 7.5V12l3.4 2",
                        false, true);

            case ICON_COPY:
                if (filled) {
                    return new Spec("copy_f2",
                            "M9.2 7.2h8.6A2.2 2.2 0 0 1 20 9.4v9.4a2.2 2.2 0 0 1-2.2 2.2H9.2A2.2 2.2 0 0 1 7 18.8V9.4a2.2 2.2 0 0 1 2.2-2.2Z",
                            false, false,
                            "M4 15.2V5.4A2.4 2.4 0 0 1 6.4 3h9.4a.9.9 0 0 1 0 1.8H6.4a.6.6 0 0 0-.6.6v9.8a.9.9 0 0 1-1.8 0Z",
                            false, false);
                }
                return new Spec("copy",
                        "M9 8.2h9.2A1.8 1.8 0 0 1 20 10v9.2A1.8 1.8 0 0 1 18.2 21H9A1.8 1.8 0 0 1 7.2 19.2V10A1.8 1.8 0 0 1 9 8.2Z M7.2 15.8H5.8A1.8 1.8 0 0 1 4 14V4.8A1.8 1.8 0 0 1 5.8 3H15a1.8 1.8 0 0 1 1.8 1.8v1.4",
                        false, true);

            case ICON_SEND:
                if (filled) {
                    return new Spec("send_f",
                            "M3.4 19.8q-.5.2-.88-.1t-.22-.82l1.45-5.6L14 12L3.75 10.72L2.3 5.12q-.16-.52.22-.82t.88-.1l17.4 7.08q.58.24.58.72t-.58.72L3.4 19.8Z",
                            false, false);
                }
                return new Spec("send_o",
                        "M3.6 4.6L20.4 12L3.6 19.4l2.9-7.4L3.6 4.6Z M6.5 12h7.5",
                        false, true);

            case ICON_MOON:
                if (filled) {
                    return new Spec("moon_f",
                            "M12.2 21a9 9 0 0 1-.82-17.96a.85.85 0 0 1 .76 1.38A6.8 6.8 0 0 0 19.58 14.9a.85.85 0 0 1 1.05 1.13A9.02 9.02 0 0 1 12.2 21Z",
                            false, false);
                }
                return new Spec("moon_o",
                        "M20.2 15.1A8.2 8.2 0 0 1 10.9 3.8A8.4 8.4 0 1 0 20.2 15.1Z",
                        false, true);

            case ICON_BELL:
                if (filled) {
                    return new Spec("bell_f2",
                            "M5.4 17.8q-.45 0-.72-.3t-.28-.7q0-.42.28-.71t.72-.29h.7v-5.6q0-2.1 1.25-3.72T10.6 4.4v-.6q0-.6.4-.98T12 2.45t1 .38t.4.97v.6q2 .45 3.25 2.08T17.9 10.2v5.6h.7q.45 0 .72.29t.28.71q0 .4-.28.7t-.72.3H5.4Z",
                            false, false,
                            "M12 21.4a2.2 2.2 0 0 1-2.15-1.75h4.3A2.2 2.2 0 0 1 12 21.4Z",
                            false, false);
                }
                return new Spec("bell_o",
                        "M6.5 16.5v-5.8a5.5 5.5 0 1 1 11 0v5.8l1.6 1.6H4.9l1.6-1.6Z M9.8 19.4a2.2 2.2 0 0 0 4.4 0",
                        false, true);

            case ICON_CALENDAR:
                if (filled) {
                    return new Spec("cal_f2",
                            "M5.4 5.4h13.2A2.4 2.4 0 0 1 21 7.8v2.6H3V7.8a2.4 2.4 0 0 1 2.4-2.4Z " +
                            "M7.4 3.2a.85.85 0 0 1 1.7 0V5.2H7.4V3.2Z " +
                            "M14.9 3.2a.85.85 0 0 1 1.7 0V5.2H14.9V3.2Z",
                            false, false,
                            "M3 10.4h18v8.2a2.4 2.4 0 0 1-2.4 2.4H5.4A2.4 2.4 0 0 1 3 18.6v-8.2Z " +
                            "M7.4 13.4h2.5v2.5H7.4v-2.5Z M14.1 13.4h2.5v2.5h-2.5v-2.5Z",
                            true, false);
                }
                return new Spec("cal",
                        "M5.2 5h13.6A2.2 2.2 0 0 1 21 7.2v11.6a2.2 2.2 0 0 1-2.2 2.2H5.2A2.2 2.2 0 0 1 3 18.8V7.2A2.2 2.2 0 0 1 5.2 5Z M3 9.8h18M8 3.2v3.4M16 3.2v3.4",
                        false, true);

            default:
                return new Spec("def_p",
                        "M12 11.5a3.6 3.6 0 1 0 0-7.2a3.6 3.6 0 1 0 0 7.2Z M4.5 20v-1.1q0-2 2.15-3.2T12 14.5t5.35 1.2T19.5 18.9V20",
                        false, true);
        }
    }

    private static Path getCachedPath(String key, String svgD, boolean evenOdd) {
        Path cached = PATH_CACHE.get(key);
        if (cached != null) return cached;
        Path p = parseSvg(svgD, evenOdd);
        PATH_CACHE.put(key, p);
        return p;
    }

    /** Full SVG path parser supporting M, L, H, V, C, S, Q, T, A, Z commands in relative & absolute coordinates. */
    public static Path parseSvg(String d, boolean evenOdd) {
        Path path = new Path();
        path.setFillType(evenOdd ? Path.FillType.EVEN_ODD : Path.FillType.WINDING);
        if (d == null || d.isEmpty()) return path;
        int len = d.length();
        int[] idx = {0};
        float curX = 0f, curY = 0f, startX = 0f, startY = 0f, lastCtrlX = 0f, lastCtrlY = 0f;
        char cmd = 0, prevCmd = 0;
        while (idx[0] < len) {
            skip(d, idx);
            if (idx[0] >= len) break;
            char c = d.charAt(idx[0]);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                cmd = c;
                idx[0]++;
            } else if (cmd == 0) {
                idx[0]++;
                continue;
            }
            switch (cmd) {
                case 'Z':
                case 'z':
                    path.close();
                    curX = startX;
                    curY = startY;
                    prevCmd = cmd;
                    cmd = 0;
                    break;
                case 'M':
                case 'm': {
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'm') { x += curX; y += curY; }
                    path.moveTo(x, y);
                    curX = x; curY = y; startX = x; startY = y;
                    prevCmd = cmd;
                    cmd = (cmd == 'm') ? 'l' : 'L';
                    break;
                }
                case 'L':
                case 'l': {
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'l') { x += curX; y += curY; }
                    path.lineTo(x, y);
                    curX = x; curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'H':
                case 'h': {
                    float x = nextFloat(d, idx);
                    if (cmd == 'h') x += curX;
                    path.lineTo(x, curY);
                    curX = x;
                    prevCmd = cmd;
                    break;
                }
                case 'V':
                case 'v': {
                    float y = nextFloat(d, idx);
                    if (cmd == 'v') y += curY;
                    path.lineTo(curX, y);
                    curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'C':
                case 'c': {
                    float x1 = nextFloat(d, idx), y1 = nextFloat(d, idx);
                    float x2 = nextFloat(d, idx), y2 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'c') {
                        x1 += curX; y1 += curY;
                        x2 += curX; y2 += curY;
                        x += curX; y += curY;
                    }
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCtrlX = x2; lastCtrlY = y2;
                    curX = x; curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'S':
                case 's': {
                    float x1 = curX, y1 = curY;
                    if (prevCmd == 'C' || prevCmd == 'c' || prevCmd == 'S' || prevCmd == 's') {
                        x1 = 2f * curX - lastCtrlX;
                        y1 = 2f * curY - lastCtrlY;
                    }
                    float x2 = nextFloat(d, idx), y2 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 's') { x2 += curX; y2 += curY; x += curX; y += curY; }
                    path.cubicTo(x1, y1, x2, y2, x, y);
                    lastCtrlX = x2; lastCtrlY = y2;
                    curX = x; curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'Q':
                case 'q': {
                    float x1 = nextFloat(d, idx), y1 = nextFloat(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'q') { x1 += curX; y1 += curY; x += curX; y += curY; }
                    path.quadTo(x1, y1, x, y);
                    lastCtrlX = x1; lastCtrlY = y1;
                    curX = x; curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'T':
                case 't': {
                    float x1 = curX, y1 = curY;
                    if (prevCmd == 'Q' || prevCmd == 'q' || prevCmd == 'T' || prevCmd == 't') {
                        x1 = 2f * curX - lastCtrlX;
                        y1 = 2f * curY - lastCtrlY;
                    }
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 't') { x += curX; y += curY; }
                    path.quadTo(x1, y1, x, y);
                    lastCtrlX = x1; lastCtrlY = y1;
                    curX = x; curY = y;
                    prevCmd = cmd;
                    break;
                }
                case 'A':
                case 'a': {
                    float rx = nextFloat(d, idx), ry = nextFloat(d, idx);
                    float rot = nextFloat(d, idx);
                    boolean large = nextFlag(d, idx), sweep = nextFlag(d, idx);
                    float x = nextFloat(d, idx), y = nextFloat(d, idx);
                    if (cmd == 'a') { x += curX; y += curY; }
                    arcTo(path, curX, curY, x, y, rx, ry, rot, large, sweep);
                    curX = x; curY = y;
                    lastCtrlX = x; lastCtrlY = y;
                    prevCmd = cmd;
                    break;
                }
                default:
                    idx[0]++;
                    break;
            }
        }
        return path;
    }

    private static void skip(String d, int[] idx) {
        while (idx[0] < d.length()) {
            char c = d.charAt(idx[0]);
            if (c == ' ' || c == '\t' || c == '\r' || c == '\n' || c == ',') idx[0]++;
            else break;
        }
    }

    private static boolean nextFlag(String d, int[] idx) {
        skip(d, idx);
        return idx[0] < d.length() && d.charAt(idx[0]++) == '1';
    }

    private static float nextFloat(String d, int[] idx) {
        skip(d, idx);
        int start = idx[0], n = d.length();
        boolean dot = false, exp = false;
        if (idx[0] < n && (d.charAt(idx[0]) == '-' || d.charAt(idx[0]) == '+')) idx[0]++;
        while (idx[0] < n) {
            char c = d.charAt(idx[0]);
            if (c >= '0' && c <= '9') idx[0]++;
            else if (c == '.' && !dot && !exp) { dot = true; idx[0]++; }
            else if ((c == 'e' || c == 'E') && !exp) {
                exp = true; idx[0]++;
                if (idx[0] < n && (d.charAt(idx[0]) == '-' || d.charAt(idx[0]) == '+')) idx[0]++;
            } else break;
        }
        if (idx[0] == start) return 0f;
        try { return Float.parseFloat(d.substring(start, idx[0])); } catch (Throwable t) { return 0f; }
    }

    private static void arcTo(Path p, double x0, double y0, double x1, double y1,
                              double a, double b, double thetaDeg, boolean largeArc, boolean sweep) {
        if (x0 == x1 && y0 == y1) return;
        if (a == 0 || b == 0) { p.lineTo((float) x1, (float) y1); return; }
        double theta = Math.toRadians(thetaDeg);
        double cosT = Math.cos(theta), sinT = Math.sin(theta);
        double dx = (x0 - x1) / 2.0, dy = (y0 - y1) / 2.0;
        double x0p = cosT * dx + sinT * dy, y0p = -sinT * dx + cosT * dy;
        a = Math.abs(a); b = Math.abs(b);
        double lambda = (x0p * x0p) / (a * a) + (y0p * y0p) / (b * b);
        if (lambda > 1.0) { double sq = Math.sqrt(lambda); a *= sq; b *= sq; }
        double rx2 = a * a, ry2 = b * b, x0p2 = x0p * x0p, y0p2 = y0p * y0p;
        double num = Math.max(0.0, rx2 * ry2 - rx2 * y0p2 - ry2 * x0p2);
        double den = rx2 * y0p2 + ry2 * x0p2;
        double factor = den == 0 ? 0 : Math.sqrt(num / den);
        if (largeArc == sweep) factor = -factor;
        double cxp = factor * a * y0p / b, cyp = -factor * b * x0p / a;
        double cx = cosT * cxp - sinT * cyp + (x0 + x1) / 2.0;
        double cy = sinT * cxp + cosT * cyp + (y0 + y1) / 2.0;
        double ux = (x0p - cxp) / a, uy = (y0p - cyp) / b;
        double vx = (-x0p - cxp) / a, vy = (-y0p - cyp) / b;
        double startA = Math.atan2(uy, ux);
        double dot = ux * vx + uy * vy;
        double det = ux * vy - uy * vx;
        double dA = Math.atan2(det, dot);
        if (!sweep && dA > 0) dA -= 2.0 * Math.PI;
        if (sweep && dA < 0) dA += 2.0 * Math.PI;
        int segs = Math.max(1, (int) Math.ceil(Math.abs(dA) / (Math.PI / 4.0)));
        double delta = dA / segs;
        double alpha = (4.0 / 3.0) * Math.tan(delta / 4.0);
        for (int i = 0; i < segs; i++) {
            double t1 = startA + i * delta, t2 = t1 + delta;
            double c1 = Math.cos(t1), s1 = Math.sin(t1), c2 = Math.cos(t2), s2 = Math.sin(t2);
            double ep1x = c1 - alpha * s1, ep1y = s1 + alpha * c1;
            double ep2x = c2 + alpha * s2, ep2y = s2 - alpha * c2;
            double cp1x = cx + cosT * a * ep1x - sinT * b * ep1y, cp1y = cy + sinT * a * ep1x + cosT * b * ep1y;
            double cp2x = cx + cosT * a * ep2x - sinT * b * ep2y, cp2y = cy + sinT * a * ep2x + cosT * b * ep2y;
            double ex = cx + cosT * a * c2 - sinT * b * s2, ey = cy + sinT * a * c2 + cosT * b * s2;
            p.cubicTo((float) cp1x, (float) cp1y, (float) cp2x, (float) cp2y, (float) ex, (float) ey);
        }
    }
}
