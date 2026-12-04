/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ProgressBar;
import java.lang.reflect.Method;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Material You 3 player progress seekbar renderer and always-visible SeekBar helper
 * (keeps seek bar active and draggable even on short videos under 15s).
 */
public final class HerSeekBar {
    private static final float PI2 = (float) (Math.PI * 2.0);
    private static final Path WAVE_PATH = new Path();
    private static final Paint TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint BUFFER_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint WAVE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Method[] EMPTY_METHODS = new Method[0];
    private static final ConcurrentHashMap<Class<?>, Method[]> CTX_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Method[]> SEEK_METHOD_CACHE = new ConcurrentHashMap<>();

    private static volatile HerTokTheme sCachedTheme;
    private static volatile String sThemeKey = "";
    private static volatile long sLastEnsureMs = 0L;

    static {
        TRACK_PAINT.setStyle(Paint.Style.STROKE);
        TRACK_PAINT.setStrokeCap(Paint.Cap.ROUND);
        BUFFER_PAINT.setStyle(Paint.Style.STROKE);
        BUFFER_PAINT.setStrokeCap(Paint.Cap.ROUND);
        WAVE_PAINT.setStyle(Paint.Style.STROKE);
        WAVE_PAINT.setStrokeCap(Paint.Cap.ROUND);
        WAVE_PAINT.setStrokeJoin(Paint.Join.ROUND);
        THUMB_PAINT.setStyle(Paint.Style.FILL);
    }

    private HerSeekBar() {}

    public static void ensureSeekBarVisible(Object playerController) {
        if (!HerTokConfig.isAlwaysSeekbar() || playerController == null || HerGlassEngine.isInLiveRoom()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastEnsureMs < 1100L) return;
        sLastEnsureMs = now;
        try {
            Class<?> pcCls = playerController.getClass();
            Method[] ctxM = CTX_METHOD_CACHE.get(pcCls);
            if (ctxM == null) {
                try {
                    ctxM = new Method[]{pcCls.getMethod("getContext")};
                } catch (Throwable ignored) {
                    ctxM = EMPTY_METHODS;
                }
                CTX_METHOD_CACHE.put(pcCls, ctxM);
            }
            if (ctxM.length == 0) return;
            Object ctx = ctxM[0].invoke(playerController);
            if (!(ctx instanceof Activity)) return;
            Activity act = (Activity) ctx;
            if (HerGlassEngine.isLiveActivityName(act.getClass().getName())) return;
            act.runOnUiThread(() -> {
                try {
                    if (HerGlassEngine.isInLiveRoom() || act.isFinishing()) return;
                    View root = act.findViewById(android.R.id.content);
                    if (root instanceof ViewGroup) {
                        unhideSeekBars((ViewGroup) root, 0);
                    }
                } catch (Throwable ignored) {
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static Method[] resolveSeekMethods(Class<?> cls) {
        Method[] cached = SEEK_METHOD_CACHE.get(cls);
        if (cached != null) return cached;
        Method drag = null;
        Method click = null;
        try {
            drag = cls.getMethod("setCanDrag", boolean.class);
        } catch (Throwable ignored) {
        }
        try {
            click = cls.getMethod("setEnableClickToSeek", boolean.class);
        } catch (Throwable ignored) {
        }
        Method[] res = (drag == null && click == null) ? EMPTY_METHODS : new Method[]{drag, click};
        SEEK_METHOD_CACHE.put(cls, res);
        return res;
    }

    private static void unhideSeekBars(ViewGroup vg, int depth) {
        if (vg == null || depth > 18) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            String cls = ch.getClass().getName();
            if (cls.endsWith(".06Qw") || cls.endsWith(".0Gep") || cls.contains("SeekBar")) {
                if (ch.getVisibility() != View.VISIBLE) {
                    ch.setVisibility(View.VISIBLE);
                    ch.setAlpha(1f);
                }
                Method[] ms = resolveSeekMethods(ch.getClass());
                if (ms.length >= 2) {
                    try {
                        if (ms[0] != null) ms[0].invoke(ch, true);
                        if (ms[1] != null) ms[1].invoke(ch, true);
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (ch instanceof ViewGroup && ch.getVisibility() != View.GONE) {
                unhideSeekBars((ViewGroup) ch, depth + 1);
            }
        }
    }

    public static boolean drawCustomSeekBar(View view, Canvas canvas) {
        if (!HerTokConfig.isWavySeek() || !(view instanceof ProgressBar) || canvas == null) {
            return false;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 0 || h <= 0) return false;

        ProgressBar pb = (ProgressBar) view;
        int max = Math.max(1, pb.getMax());
        int prog = Math.max(0, Math.min(max, pb.getProgress()));
        int sec = Math.max(prog, Math.min(max, pb.getSecondaryProgress()));

        float padL = view.getPaddingLeft();
        float padR = view.getPaddingRight();
        float usableW = Math.max(1f, w - padL - padR);
        float frac = (float) prog / (float) max;
        float secFrac = (float) sec / (float) max;
        float thumbX = padL + usableW * frac;
        float secX = padL + usableW * secFrac;
        float cy = h * 0.5f;

        HerTokTheme t = resolveTheme(view);
        float dp = view.getResources().getDisplayMetrics().density;
        float strokeW = Math.max(2f, 2.8f * dp);

        TRACK_PAINT.setColor((t.strokeSubtle & 0x00FFFFFF) | 0x55000000);
        TRACK_PAINT.setStrokeWidth(strokeW);
        BUFFER_PAINT.setColor((t.primaryContainer & 0x00FFFFFF) | 0x66000000);
        BUFFER_PAINT.setStrokeWidth(strokeW);
        WAVE_PAINT.setColor(t.seekAccent);
        WAVE_PAINT.setStrokeWidth(strokeW);
        THUMB_PAINT.setColor(t.seekAccent);

        float trackStart = Math.min(padL + usableW, thumbX + 3f * dp);
        if (trackStart < padL + usableW) {
            canvas.drawLine(trackStart, cy, padL + usableW, cy, TRACK_PAINT);
            if (secX > trackStart + dp) {
                canvas.drawLine(trackStart, cy, Math.min(padL + usableW, secX), cy, BUFFER_PAINT);
            }
        }

        float activeLen = Math.max(0f, thumbX - padL);
        if (activeLen > 1f) {
            if (HerTokConfig.isWeakPhoneMode()) {
                canvas.drawLine(padL, cy, thumbX, cy, WAVE_PAINT);
            } else {
                float waveLen = Math.max(12f, 18f * dp);
                float amp = Math.min(2.6f * dp, activeLen * 0.16f);
                float phase = (SystemClock.uptimeMillis() % 2400L) / 2400f * PI2;
                WAVE_PATH.rewind();
                WAVE_PATH.moveTo(padL, cy);
                float step = Math.max(2.0f, 2.4f * dp);
                for (float dx = step; dx <= activeLen; dx += step) {
                    float env = 1f;
                    if (dx < 6f * dp) env = dx / (6f * dp);
                    else if (activeLen - dx < 5f * dp) env = (activeLen - dx) / (5f * dp);
                    float y = cy + (float) Math.sin((dx / waveLen) * PI2 - phase) * amp * Math.max(0f, env);
                    WAVE_PATH.lineTo(padL + dx, y);
                }
                WAVE_PATH.lineTo(thumbX, cy);
                canvas.drawPath(WAVE_PATH, WAVE_PAINT);
            }
        }

        float pillHalfW = 1.8f * dp;
        float pillHalfH = Math.min(h * 0.44f, 6.5f * dp);
        canvas.drawRoundRect(
                thumbX - pillHalfW, cy - pillHalfH,
                thumbX + pillHalfW, cy + pillHalfH,
                pillHalfW, pillHalfW, THUMB_PAINT);

        if (prog > 0 && prog < max && !HerTokConfig.isWeakPhoneMode()) {
            view.postInvalidateOnAnimation();
        }
        return true;
    }

    private static HerTokTheme resolveTheme(View view) {
        String key = HerTokConfig.getThemePreset() + "|" + HerTokConfig.getThemeMode()
                + "|" + HerTokConfig.getCustomAccentRgb() + "|" + HerTokConfig.getCustomSeekRgb();
        HerTokTheme cached = sCachedTheme;
        if (cached != null && key.equals(sThemeKey)) return cached;
        sThemeKey = key;
        sCachedTheme = HerTokTheme.resolve(view.getContext());
        return sCachedTheme;
    }

    public static void invalidateThemeCache() {
        sThemeKey = "";
    }
}
