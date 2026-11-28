/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.View;
import android.widget.ProgressBar;

/**
 * Clean-room Material You 3 Expressive Wavy Seekbar renderer hooked cleanly into TikTok's
 * MutableSeekBar (`LX/0Gep.onDraw`) with zero per-frame allocations (All Rights Reserved, @dlz10.xyz).
 */
public final class HerWavySeek {
    private static final float PI2 = (float) (Math.PI * 2.0);
    private static final Path WAVE_PATH = new Path();
    private static final Paint TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint BUFFER_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint WAVE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);

    private static volatile HerTokTheme sCachedTheme;
    private static volatile String sThemeKey = "";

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

    private HerWavySeek() {}

    /** Returns true when custom Material You 3 wavy seekbar rendered, skipping native line onDraw. */
    public static boolean drawWavySeek(View view, Canvas canvas) {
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
        WAVE_PAINT.setColor(t.primaryAccent);
        WAVE_PAINT.setStrokeWidth(strokeW);
        THUMB_PAINT.setColor(t.primaryAccent);

        // 1. Inactive tail track & buffered tail
        float trackStart = Math.min(padL + usableW, thumbX + 3f * dp);
        if (trackStart < padL + usableW) {
            canvas.drawLine(trackStart, cy, padL + usableW, cy, TRACK_PAINT);
            if (secX > trackStart + dp) {
                canvas.drawLine(trackStart, cy, Math.min(padL + usableW, secX), cy, BUFFER_PAINT);
            }
        }

        // 2. Expressive animated sinusoidal active segment
        float activeLen = Math.max(0f, thumbX - padL);
        if (activeLen > 1f) {
            float waveLen = Math.max(12f, 18f * dp);
            float amp = Math.min(2.6f * dp, activeLen * 0.16f);
            float phase = (SystemClock.uptimeMillis() % 2400L) / 2400f * PI2;
            WAVE_PATH.rewind();
            WAVE_PATH.moveTo(padL, cy);
            float step = Math.max(2.0f, 2.2f * dp);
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

        // 3. Vertical Material You 3 capsule thumb pill
        float pillHalfW = 1.6f * dp;
        float pillHalfH = Math.min(h * 0.42f, 6.5f * dp);
        canvas.drawRoundRect(
                thumbX - pillHalfW,
                cy - pillHalfH,
                thumbX + pillHalfW,
                cy + pillHalfH,
                pillHalfW,
                pillHalfW,
                THUMB_PAINT);

        if (prog > 0 && prog < max) {
            view.postInvalidateOnAnimation();
        }
        return true;
    }

    private static HerTokTheme resolveTheme(View view) {
        String key = HerTokConfig.getThemePreset() + "|" + HerTokConfig.getThemeMode();
        HerTokTheme cached = sCachedTheme;
        if (cached != null && key.equals(sThemeKey)) {
            return cached;
        }
        sThemeKey = key;
        sCachedTheme = HerTokTheme.resolve(view.getContext());
        return sCachedTheme;
    }

    public static void invalidateThemeCache() {
        sThemeKey = "";
    }
}
