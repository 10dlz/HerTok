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
    private static final Paint TRACK_HALO_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint BUFFER_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint WAVE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Method[] EMPTY_METHODS = new Method[0];
    private static final ConcurrentHashMap<Class<?>, Method[]> CTX_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Method[]> SEEK_METHOD_CACHE = new ConcurrentHashMap<>();

    private static final int TAG_SEEK_ORIG_BOTTOM = 0x7F108851;
    private static final int TAG_SEEK_HOOKED = 0x7F108852;
    private static final int TAG_FEED_ORIG_PAD_BOT = 0x7F108853;
    private static final int TAG_SEEK_CHILD_HOOKED = 0x7F108854;

    private static volatile int sIdsResolvedForHash = 0;
    private static volatile int sIdVideoSeekBar = 0;
    private static volatile int sIdVyn = 0;
    private static volatile int sIdLkq = 0;
    private static volatile int sIdLkj = 0;
    private static volatile int sIdF4n = 0;
    private static volatile int sIdTopWidgetContainer = 0;
    private static volatile int sIdY1h = 0;
    private static volatile int sIdMusicBlock = 0;

    private static volatile HerTokTheme sCachedTheme;
    private static volatile String sThemeKey = "";
    private static volatile long sLastEnsureMs = 0L;
    private static volatile long sLastPosMs = 0L;
    private static volatile long sLastDurMs = 0L;
    private static volatile long sLastProgressMs = 0L;

    static {
        TRACK_HALO_PAINT.setStyle(Paint.Style.STROKE);
        TRACK_HALO_PAINT.setStrokeCap(Paint.Cap.ROUND);
        TRACK_HALO_PAINT.setColor(0x3D000000);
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

    public static void onPlayerProgress(Object playerController, long posMs, long durMs) {
        if (durMs > 0L && posMs >= 0L) {
            sLastPosMs = posMs;
            sLastDurMs = durMs;
            sLastProgressMs = SystemClock.uptimeMillis();
        }
        ensureSeekBarVisible(playerController);
    }

    public static void ensureSeekBarVisible(Object playerController) {
        if (playerController == null || HerGlassEngine.isInLiveRoom()) return;
        if (HerNavStyler.isDockCurrentlyVisible() && !HerNavStyler.isOnVideoFeedTab()) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastEnsureMs < 320L) return;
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
                        if (HerTokConfig.isAlwaysSeekbar()) {
                            unhideSeekBars((ViewGroup) root, 0);
                        }
                        syncSeekAndFeedClearance(act, false);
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

    private static void ensureResIds(Activity act) {
        if (act == null) return;
        String pkg = act.getPackageName();
        int h = pkg != null ? pkg.hashCode() : 1;
        if (sIdsResolvedForHash == h) return;
        sIdsResolvedForHash = h;
        try {
            sIdVideoSeekBar = act.getResources().getIdentifier("video_seek_bar", "id", pkg);
            sIdVyn = act.getResources().getIdentifier("vyn", "id", pkg);
            sIdLkq = act.getResources().getIdentifier("lkq", "id", pkg);
            sIdLkj = act.getResources().getIdentifier("lkj", "id", pkg);
            if (sIdLkj <= 0) sIdLkj = 0x7f0a3d77;
            sIdF4n = act.getResources().getIdentifier("f4n", "id", pkg);
            if (sIdF4n <= 0) sIdF4n = 0x7f0a1af0;
            sIdTopWidgetContainer = act.getResources().getIdentifier("top_widget_container", "id", pkg);
            sIdY1h = act.getResources().getIdentifier("y1h", "id", pkg);
            sIdMusicBlock = act.getResources().getIdentifier("videomusiccoverblock", "id", pkg);
        } catch (Throwable ignored) {
        }
    }

    public static void syncSeekAndFeedClearance(Activity act, boolean reset) {
        if (act == null || act.isFinishing() || HerGlassEngine.isInLiveRoom()) return;
        try {
            ensureResIds(act);
            View root = act.getWindow() != null ? act.getWindow().getDecorView() : act.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            float dp = act.getResources().getDisplayMetrics().density;
            boolean dockVisible = !reset && HerNavStyler.isDockCurrentlyVisible();
            boolean onVideoTab = !dockVisible || HerNavStyler.isOnVideoFeedTab();
            int dockTop = dockVisible ? HerNavStyler.getActiveDockTopFromBottomPx() : 0;

            boolean seekActuallyVisible = false;
            if (sIdVideoSeekBar > 0) {
                View seekContainer = root.findViewById(sIdVideoSeekBar);
                if (seekContainer != null) {
                    if (!onVideoTab && !reset) {
                        if (sIdVyn > 0) {
                            View seekBar = seekContainer.findViewById(sIdVyn);
                            if (seekBar != null && seekBar.getAlpha() > 0.01f) {
                                seekBar.setAlpha(0f);
                            }
                        }
                    } else {
                        applySeekBarPosition(seekContainer, dockTop, reset, dp);
                        if (sIdVyn > 0) {
                            View seekBar = seekContainer.findViewById(sIdVyn);
                            if (seekBar != null) {
                                if (HerTokConfig.isAlwaysSeekbar() && !reset) {
                                    ensureSingleSeekBarUnhidden(seekBar);
                                }
                                seekActuallyVisible = seekContainer.getVisibility() == View.VISIBLE
                                        && seekBar.getVisibility() == View.VISIBLE
                                        && seekBar.getWidth() > 0;
                            }
                        }
                    }
                }
            }
            if (!onVideoTab && !reset) return;

            int nativeTopPx = Math.round(49f * dp);
            int seekBotPx = (dockTop > 0) ? Math.max(Math.round(36f * dp), dockTop + Math.round(2f * dp)) : nativeTopPx;
            int lkqLiftPx = (dockTop > 0) ? Math.max(0, (seekBotPx + Math.round(13f * dp)) - nativeTopPx) : 0;
            float feedExtraDp = (seekActuallyVisible || HerTokConfig.isAlwaysSeekbar() || HerTokConfig.isWavySeek()) ? 28f : 12f;
            int feedLiftPx = (dockTop > 0) ? Math.max(0, (dockTop + Math.round(feedExtraDp * dp)) - nativeTopPx) : 0;
            boolean muteLkqRedundantLine = !reset && dockTop > 0 && seekActuallyVisible && HerTokConfig.isWavySeek();

            applyFeedClearanceRecursive((ViewGroup) root, 0, lkqLiftPx, feedLiftPx, muteLkqRedundantLine, dp);
        } catch (Throwable ignored) {
        }
    }

    private static void applySeekBarPosition(View seekContainer, int dockTop, boolean reset, float dp) {
        ViewGroup.LayoutParams lp = seekContainer.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM) == null && mlp.bottomMargin > 0) {
                seekContainer.setTag(TAG_SEEK_ORIG_BOTTOM, mlp.bottomMargin);
            }
            int origBot = seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM) instanceof Integer
                    ? (Integer) seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM)
                    : Math.round(36f * dp);
            int targetBot = (!reset && dockTop > 0) ? Math.max(origBot, dockTop + Math.round(2f * dp)) : origBot;
            if (reset) {
                if (mlp.bottomMargin != origBot && mlp.bottomMargin > 0) {
                    mlp.bottomMargin = origBot;
                    seekContainer.setLayoutParams(mlp);
                }
            } else if (mlp.bottomMargin > 0 && mlp.bottomMargin != targetBot) {
                mlp.bottomMargin = targetBot;
                seekContainer.setLayoutParams(mlp);
            }
        }
        float targetElev = (!reset && dockTop > 0) ? (16f * dp) : 0f;
        if (Math.abs(seekContainer.getElevation() - targetElev) > 0.5f) {
            seekContainer.setElevation(targetElev);
        }
        if (HerTokConfig.isAlwaysSeekbar() && !reset) {
            if (seekContainer.getVisibility() != View.VISIBLE) seekContainer.setVisibility(View.VISIBLE);
            if (seekContainer.getAlpha() < 0.99f) seekContainer.setAlpha(1f);
        }
        if (seekContainer.getTag(TAG_SEEK_HOOKED) == null) {
            seekContainer.setTag(TAG_SEEK_HOOKED, Boolean.TRUE);
            seekContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (HerGlassEngine.isInLiveRoom() || !HerNavStyler.isDockCurrentlyVisible()) return;
                if (!HerNavStyler.isOnVideoFeedTab()) {
                    if (v.getAlpha() > 0.01f) v.setAlpha(0f);
                    return;
                }
                int liveDockTop = HerNavStyler.getActiveDockTopFromBottomPx();
                if (liveDockTop <= 0) return;
                ViewGroup.LayoutParams vlp = v.getLayoutParams();
                if (vlp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams ml = (ViewGroup.MarginLayoutParams) vlp;
                    if (v.getTag(TAG_SEEK_ORIG_BOTTOM) == null && ml.bottomMargin > 0) {
                        v.setTag(TAG_SEEK_ORIG_BOTTOM, ml.bottomMargin);
                    }
                    int origB = v.getTag(TAG_SEEK_ORIG_BOTTOM) instanceof Integer
                            ? (Integer) v.getTag(TAG_SEEK_ORIG_BOTTOM) : Math.round(36f * dp);
                    int want = Math.max(origB, liveDockTop + Math.round(2f * dp));
                    if (ml.bottomMargin > 0 && ml.bottomMargin != want) {
                        ml.bottomMargin = want;
                        v.post(() -> {
                            v.setLayoutParams(ml);
                            v.invalidate();
                        });
                    }
                }
            });
        }
    }

    private static void applyFeedClearanceRecursive(
            ViewGroup vg, int depth, int lkqLiftPx, int feedLiftPx, boolean muteLkq, float dp) {
        if (vg == null || depth > 34) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            int id = ch.getId();
            if (sIdLkq > 0 && id == sIdLkq) {
                float targetTy = -lkqLiftPx;
                if (Math.abs(ch.getTranslationY() - targetTy) > 0.5f) ch.setTranslationY(targetTy);
                float targetA = muteLkq ? 0f : 1f;
                if (Math.abs(ch.getAlpha() - targetA) > 0.02f) ch.setAlpha(targetA);
                if (lkqLiftPx > 0 && ch.getElevation() < 15f * dp) ch.setElevation(15f * dp);
            } else if ((sIdTopWidgetContainer > 0 && id == sIdTopWidgetContainer)
                    || (sIdLkj > 0 && id == sIdLkj)
                    || (sIdF4n > 0 && id == sIdF4n && !(vg.getId() > 0 && vg.getId() == sIdLkj))) {
                // Keep captions AND playlist/anchor strips cleanly lifted above the seekbar & dock
                int lift = feedLiftPx;
                if (id == sIdLkj || id == sIdF4n) {
                    int minBarLift = lkqLiftPx + Math.round(14f * dp);
                    if (lift < minBarLift) lift = minBarLift;
                }
                float targetTy = -lift;
                if (Math.abs(ch.getTranslationY() - targetTy) > 0.5f) ch.setTranslationY(targetTy);
            }
            if (ch instanceof ViewGroup) {
                applyFeedClearanceRecursive((ViewGroup) ch, depth + 1, lkqLiftPx, feedLiftPx, muteLkq, dp);
            }
        }
    }

    private static void ensureSingleSeekBarUnhidden(View ch) {
        if (HerNavStyler.isDockCurrentlyVisible() && !HerNavStyler.isOnVideoFeedTab()) return;
        if (ch.getVisibility() != View.VISIBLE) {
            ch.setVisibility(View.VISIBLE);
        }
        if (ch.getAlpha() < 0.99f) {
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
        if (ch.getTag(TAG_SEEK_CHILD_HOOKED) == null) {
            ch.setTag(TAG_SEEK_CHILD_HOOKED, Boolean.TRUE);
            ch.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (!HerTokConfig.isAlwaysSeekbar() || HerGlassEngine.isInLiveRoom()) return;
                if (HerNavStyler.isDockCurrentlyVisible() && !HerNavStyler.isOnVideoFeedTab()) {
                    if (v.getAlpha() > 0.01f) v.setAlpha(0f);
                    return;
                }
                if (v.getAlpha() < 0.99f) v.setAlpha(1f);
                if (v.getVisibility() != View.VISIBLE) v.setVisibility(View.VISIBLE);
            });
        }
    }

    private static void unhideSeekBars(ViewGroup vg, int depth) {
        if (vg == null || depth > 34) return;
        if (HerNavStyler.isDockCurrentlyVisible() && !HerNavStyler.isOnVideoFeedTab()) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            String cls = ch.getClass().getName();
            if (!(ch instanceof ViewGroup) && (ch instanceof android.widget.SeekBar || cls.endsWith(".06Qw") || cls.endsWith(".0Gep"))) {
                ensureSingleSeekBarUnhidden(ch);
            }
            if (ch instanceof ViewGroup) {
                unhideSeekBars((ViewGroup) ch, depth + 1);
            }
        }
    }

    public static boolean drawCustomSeekBar(View view, Canvas canvas) {
        if (!HerTokConfig.isWavySeek() || !(view instanceof ProgressBar) || canvas == null) {
            return false;
        }
        if (HerGlassEngine.isInLiveRoom()) return false;
        if (HerNavStyler.isDockCurrentlyVisible() && !HerNavStyler.isOnVideoFeedTab()) return true;
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 8 || h <= 4) return false;

        ProgressBar pb = (ProgressBar) view;
        int max = Math.max(1, pb.getMax());
        int prog = Math.max(0, Math.min(max, pb.getProgress()));
        if (prog <= 0 && sLastDurMs > 0L && (SystemClock.uptimeMillis() - sLastProgressMs) < 3500L) {
            float fallbackFrac = Math.max(0f, Math.min(1f, (float) sLastPosMs / (float) sLastDurMs));
            prog = Math.round(fallbackFrac * max);
        }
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
        float strokeW = Math.max(2.6f, 3.1f * dp);

        TRACK_HALO_PAINT.setStrokeWidth(strokeW + 2.0f * dp);
        TRACK_PAINT.setColor(t.isLight ? 0x55000000 : 0x58FFFFFF);
        TRACK_PAINT.setStrokeWidth(strokeW);
        BUFFER_PAINT.setColor(0x88FFFFFF & ((t.primaryContainer & 0x00FFFFFF) | 0x88000000));
        BUFFER_PAINT.setStrokeWidth(strokeW);
        WAVE_PAINT.setColor(t.seekAccent);
        WAVE_PAINT.setStrokeWidth(strokeW);
        THUMB_PAINT.setColor(t.seekAccent);

        canvas.drawLine(padL, cy, padL + usableW, cy, TRACK_HALO_PAINT);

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
