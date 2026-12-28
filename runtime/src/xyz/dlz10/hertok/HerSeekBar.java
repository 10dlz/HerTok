/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.Handler;
import android.os.Looper;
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
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Path WAVE_PATH = new Path();
    private static final Paint TRACK_HALO_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint TRACK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint BUFFER_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint WAVE_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint THUMB_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint HERBLOCK_HALO_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Paint HERBLOCK_PAINT = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final Method[] EMPTY_METHODS = new Method[0];
    private static final ConcurrentHashMap<Class<?>, Method[]> CTX_METHOD_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Class<?>, Method[]> SEEK_METHOD_CACHE = new ConcurrentHashMap<>();

    private static final int TAG_SEEK_ORIG_BOTTOM = 0x7F108851;
    private static final int TAG_SEEK_HOOKED = 0x7F108852;
    private static final int TAG_FEED_ORIG_PAD_BOT = 0x7F108853;
    private static final int TAG_SEEK_CHILD_HOOKED = 0x7F108854;
    private static final int TAG_CLEARANCE_HOOKED = 0x7F108855;
    private static final int TAG_CLEARANCE_TARGET_TY = 0x7F108856;

    private static volatile boolean sFriendsHasVideo = false;
    private static volatile int sFriendsTickCount = 0;
    private static volatile int sLastStableTopTy = 0;
    private static volatile long sLastWaveInvalidateMs = 0L;
    private static volatile java.lang.ref.WeakReference<ProgressBar> sLastSeekView = new java.lang.ref.WeakReference<>(null);

    private static volatile int sIdsResolvedForHash = 0;
    private static volatile int sIdVideoSeekBar = 0;
    private static volatile int sIdVyn = 0;
    private static volatile int sIdLkq = 0;
    private static volatile int sIdLkj = 0;
    private static volatile int sIdF4n = 0;
    private static volatile int sIdTopWidgetContainer = 0;
    private static volatile int sIdY1h = 0;
    private static volatile int sIdMusicBlock = 0;
    private static volatile int sIdDesc = 0;
    private static volatile int sIdTitle = 0;
    private static volatile int sIdByp = 0;
    private static volatile int sIdRdx = 0;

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
        HERBLOCK_HALO_PAINT.setStyle(Paint.Style.STROKE);
        HERBLOCK_HALO_PAINT.setStrokeCap(Paint.Cap.ROUND);
        HERBLOCK_HALO_PAINT.setColor(0x55FF3B5C);
        HERBLOCK_PAINT.setStyle(Paint.Style.STROKE);
        HERBLOCK_PAINT.setStrokeCap(Paint.Cap.ROUND);
        HERBLOCK_PAINT.setColor(0xFFFF3B5C);
    }

    private HerSeekBar() {}

    public static void onPlayerProgress(Object playerController, long posMs, long durMs) {
        if (durMs > 0L && posMs >= 0L) {
            sLastPosMs = posMs;
            sLastDurMs = durMs;
            long now = SystemClock.uptimeMillis();
            sLastProgressMs = now;
            if (HerNavStyler.isFriendsTabActive()) {
                long elapsed = now - HerNavStyler.getFriendsEnteredMs();
                if (elapsed >= 450L) {
                    sFriendsTickCount++;
                    if (sFriendsTickCount >= 2 || elapsed >= 850L) {
                        sFriendsHasVideo = true;
                    }
                }
            }
        }
        ensureSeekBarVisible(playerController);
    }

    public static void ensureSeekBarVisible(Object playerController) {
        if (playerController == null || HerGlassEngine.isInLiveRoom()) return;
        Activity checkAct = HerTokProvider.getTopActivity();
        if (HerNavStyler.isFriendsTabActive(checkAct) && !sFriendsHasVideo) return;
        long now = SystemClock.uptimeMillis();
        if (now - sLastEnsureMs < 260L) return;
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
                    if (!shouldAllowVideoSeekBar(act)) {
                        syncSeekAndFeedClearance(act, false);
                        return;
                    }
                    View root = act.findViewById(android.R.id.content);
                    if (root instanceof ViewGroup) {
                        if (HerTokConfig.isAlwaysSeekbar()) {
                            unhideSeekBars(act, (ViewGroup) root, 0);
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
            sIdDesc = act.getResources().getIdentifier("desc", "id", pkg);
            sIdTitle = act.getResources().getIdentifier("title", "id", pkg);
            sIdByp = act.getResources().getIdentifier("byp", "id", pkg);
            sIdRdx = act.getResources().getIdentifier("rdx", "id", pkg);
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
            boolean dockVisible = !reset && HerNavStyler.isDockCurrentlyVisible(act);
            boolean onVideoTab = reset || shouldAllowVideoSeekBar(act);
            int dockTop = dockVisible ? HerNavStyler.getActiveDockTopFromBottomPx(act) : 0;

            boolean seekActuallyVisible = false;
            if (sIdVideoSeekBar > 0) {
                View seekContainer = root.findViewById(sIdVideoSeekBar);
                if (seekContainer != null) {
                    if (!onVideoTab && !reset) {
                        if (seekContainer.getAlpha() > 0.01f) seekContainer.setAlpha(0f);
                        if (sIdVyn > 0) {
                            View seekBar = seekContainer.findViewById(sIdVyn);
                            if (seekBar != null && seekBar.getAlpha() > 0.01f) {
                                seekBar.setAlpha(0f);
                            }
                        }
                    } else {
                        applySeekBarPosition(act, seekContainer, dockTop, reset, dp);
                        if (sIdVyn > 0) {
                            View seekBar = seekContainer.findViewById(sIdVyn);
                            if (seekBar != null) {
                                if (HerTokConfig.isAlwaysSeekbar() && !reset) {
                                    ensureSingleSeekBarUnhidden(act, seekBar);
                                }
                                seekActuallyVisible = seekContainer.getVisibility() == View.VISIBLE
                                        && seekBar.getVisibility() == View.VISIBLE
                                        && seekBar.getWidth() > 0
                                        && seekBar.getAlpha() > 0.05f;
                            }
                        }
                    }
                }
            }
            if (!onVideoTab && !reset) return;

            int nativeTopPx = Math.round(49f * dp);
            int seekBotPx = (dockTop > 0) ? Math.max(Math.round(36f * dp), dockTop + Math.round(2f * dp)) : nativeTopPx;
            int lkqLiftPx = (dockTop > 0) ? Math.max(0, (seekBotPx + Math.round(13f * dp)) - nativeTopPx) : 0;
            int[] floors = dockTop > 0
                    ? computeClearanceFloors(act, root, dockTop, seekActuallyVisible, dp)
                    : new int[]{0, 0, 0, 0};
            if (floors[0] <= 0) {
                sLastStableTopTy = 0;
            }
            boolean muteLkqRedundantLine = !reset && dockTop > 0 && seekActuallyVisible && HerTokConfig.isWavySeek();

            applyFeedClearanceRecursive((ViewGroup) root, 0, floors[0], floors[1], floors[2], floors[3], muteLkqRedundantLine, dp);
        } catch (Throwable ignored) {
        }
    }

    public static void syncCellClearance(View anyViewInCell) {
        if (anyViewInCell == null || HerGlassEngine.isInLiveRoom()) return;
        try {
            Activity act = unwrapActivity(anyViewInCell.getContext());
            if (act == null || act.isFinishing()) return;
            if (HerGlassEngine.isLiveActivityName(act.getClass().getName())) return;
            ensureResIds(act);
            boolean dockVisible = HerNavStyler.isDockCurrentlyVisible(act);
            if (!dockVisible || !shouldAllowVideoSeekBar(act)) return;

            View cellRoot = anyViewInCell;
            for (int step = 0; cellRoot != null && step < 12; step++) {
                if (cellRoot.getId() > 0 && cellRoot.getId() == sIdTopWidgetContainer) {
                    if (cellRoot.getParent() instanceof ViewGroup) {
                        cellRoot = (ViewGroup) cellRoot.getParent();
                    }
                    break;
                }
                Object p = cellRoot.getParent();
                if (!(p instanceof ViewGroup)) break;
                String pn = p.getClass().getName();
                if (pn.contains("ViewPager") || pn.contains("RecyclerView")) break;
                cellRoot = (View) p;
            }
            if (!(cellRoot instanceof ViewGroup)) return;

            float dp = act.getResources().getDisplayMetrics().density;
            int screenH = act.getResources().getDisplayMetrics().heightPixels;
            if (!cellRoot.isShown() || cellRoot.getWidth() <= 0 || cellRoot.getHeight() <= 0) {
                return;
            }
            float relTop = getCellRelativeTopToPager(cellRoot);
            if (Math.abs(relTop) >= screenH * 0.88f) {
                return;
            }
            if (Math.abs(relTop) > Math.round(8f * dp)) {
                preserveOrPreApplyClearance((ViewGroup) cellRoot, 0);
                return;
            }

            int dockTop = HerNavStyler.getActiveDockTopFromBottomPx(act);
            View decor = act.getWindow() != null ? act.getWindow().getDecorView() : act.findViewById(android.R.id.content);
            boolean seekVisible = false;
            if (sIdVideoSeekBar > 0 && decor != null) {
                View sc = decor.findViewById(sIdVideoSeekBar);
                if (sc != null && sc.getVisibility() == View.VISIBLE && sc.getHeight() > 0 && sc.getAlpha() > 0.05f) {
                    seekVisible = true;
                }
            }
            int[] floors = computeClearanceFloors(act, decor, dockTop, seekVisible, dp);
            applyFeedClearanceRecursive((ViewGroup) cellRoot, 0, floors[0], floors[1], floors[2], floors[3], false, dp);
        } catch (Throwable ignored) {
        }
    }

    private static float getCellRelativeTopToPager(View v) {
        View cur = v;
        for (int step = 0; cur != null && step < 14; step++) {
            Object p = cur.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            String pn = pv.getClass().getName();
            if (pn.contains("ViewPager") || pn.contains("RecyclerView")) {
                int[] pLoc = new int[2];
                int[] cLoc = new int[2];
                pv.getLocationOnScreen(pLoc);
                cur.getLocationOnScreen(cLoc);
                return (cLoc[1] - Math.round(cur.getTranslationY())) - pLoc[1];
            }
            cur = pv;
        }
        return 0f;
    }

    private static void preserveOrPreApplyClearance(ViewGroup vg, int depth) {
        if (vg == null || depth > 24) return;
        int stableTy = sLastStableTopTy;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            int id = ch.getId();
            if (sIdTopWidgetContainer > 0 && id == sIdTopWidgetContainer) {
                ch.animate().cancel();
                if (Math.abs(ch.getTranslationY()) <= 0.5f && stableTy < -1) {
                    ch.setTag(TAG_CLEARANCE_TARGET_TY, (float) stableTy);
                    ch.setTranslationY(stableTy);
                }
            } else if ((sIdLkq > 0 && id == sIdLkq)
                    || (sIdLkj > 0 && id == sIdLkj)
                    || (sIdF4n > 0 && id == sIdF4n)) {
                ch.animate().cancel();
            }
            if (ch instanceof ViewGroup) {
                preserveOrPreApplyClearance((ViewGroup) ch, depth + 1);
            }
        }
    }

    private static void resetFeedClearanceRecursive(ViewGroup vg, int depth) {
        if (vg == null || depth > 24) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            int id = ch.getId();
            if ((sIdLkq > 0 && id == sIdLkq)
                    || (sIdTopWidgetContainer > 0 && id == sIdTopWidgetContainer)
                    || (sIdLkj > 0 && id == sIdLkj)
                    || (sIdF4n > 0 && id == sIdF4n)) {
                ch.animate().cancel();
                ch.setTag(TAG_CLEARANCE_TARGET_TY, 0f);
                if (Math.abs(ch.getTranslationY()) > 0.5f) {
                    ch.setTranslationY(0f);
                }
            }
            if (ch instanceof ViewGroup) {
                resetFeedClearanceRecursive((ViewGroup) ch, depth + 1);
            }
        }
    }

    private static int[] computeClearanceFloors(
            Activity act, View root, int dockTop, boolean seekActuallyVisible, float dp) {
        int dockTopScreenY = HerNavStyler.getActiveDockTopScreenY(act);
        if (dockTopScreenY <= 0 && root != null) {
            int[] rLoc = new int[2];
            root.getLocationOnScreen(rLoc);
            dockTopScreenY = rLoc[1] + root.getHeight() - dockTop;
        }
        boolean hasSeek = seekActuallyVisible || HerTokConfig.isAlwaysSeekbar() || HerTokConfig.isWavySeek();
        int seekClearGapPx = Math.round((hasSeek ? 15f : 6f) * dp);
        int lkjClearGapPx = Math.round((hasSeek ? 22f : 10f) * dp);
        int topClearGapPx = Math.round((hasSeek ? 28f : 12f) * dp);

        if (sIdVideoSeekBar > 0 && root != null) {
            View sc = root.findViewById(sIdVideoSeekBar);
            if (sc != null && sc.getVisibility() == View.VISIBLE && sc.getHeight() > 0) {
                int[] sloc = new int[2];
                sc.getLocationOnScreen(sloc);
                int trackCenterY = sloc[1] + (sc.getHeight() / 2);
                if (dockTopScreenY > 0 && trackCenterY > 0) {
                    int seekAboveDock = dockTopScreenY - trackCenterY;
                    if (seekAboveDock >= 0 && seekAboveDock < Math.round(42f * dp)) {
                        seekClearGapPx = Math.max(seekClearGapPx, seekAboveDock + Math.round(8f * dp));
                        lkjClearGapPx = Math.max(lkjClearGapPx, seekAboveDock + Math.round(14f * dp));
                        topClearGapPx = Math.max(topClearGapPx, seekAboveDock + Math.round(18f * dp));
                    }
                }
            }
        }
        int seekFloorY = dockTopScreenY > 0 ? (dockTopScreenY - seekClearGapPx) : 0;
        int lkjFloorY = dockTopScreenY > 0 ? (dockTopScreenY - lkjClearGapPx) : 0;
        int topFloorY = dockTopScreenY > 0 ? (dockTopScreenY - topClearGapPx) : 0;
        return new int[]{dockTopScreenY, seekFloorY, lkjFloorY, topFloorY};
    }

    private static int computeSnugSeekBottomMargin(View seekContainer, int origBot, int dockTop, float dp) {
        int h = seekContainer != null ? seekContainer.getHeight() : 0;
        int halfPad = h >= Math.round(18f * dp) ? Math.min(Math.round(10f * dp), (h / 2) - Math.round(4f * dp)) : 0;
        return Math.max(origBot, dockTop - Math.max(0, halfPad) + Math.round(4f * dp));
    }

    private static void applySeekBarPosition(Activity act, View seekContainer, int dockTop, boolean reset, float dp) {
        if (sIdLkq > 0 && hasAncestorId(seekContainer, sIdLkq)) {
            return;
        }
        ViewGroup.LayoutParams lp = seekContainer.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM) == null && mlp.bottomMargin >= 0) {
                seekContainer.setTag(TAG_SEEK_ORIG_BOTTOM, mlp.bottomMargin > 0 ? mlp.bottomMargin : Math.round(36f * dp));
            }
            int origBot = seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM) instanceof Integer
                    ? (Integer) seekContainer.getTag(TAG_SEEK_ORIG_BOTTOM)
                    : Math.round(36f * dp);
            int targetBot = origBot;
            if (!reset) {
                if (dockTop > 0) {
                    targetBot = computeSnugSeekBottomMargin(seekContainer, origBot, dockTop, dp);
                } else if (HerTokConfig.isWavySeek()) {
                    targetBot = origBot + Math.round(3f * dp);
                }
            }
            if (reset) {
                if (mlp.bottomMargin != origBot) {
                    mlp.bottomMargin = origBot;
                    seekContainer.setLayoutParams(mlp);
                }
            } else if (mlp.bottomMargin != targetBot) {
                mlp.bottomMargin = targetBot;
                seekContainer.setLayoutParams(mlp);
            }
        }
        float targetElev = (!reset && dockTop > 0) ? (16f * dp) : 0f;
        if (Math.abs(seekContainer.getElevation() - targetElev) > 0.5f) {
            seekContainer.setElevation(targetElev);
        }
        boolean allowed = shouldAllowVideoSeekBar(act);
        if (!reset && !allowed) {
            if (seekContainer.getAlpha() > 0.01f) seekContainer.setAlpha(0f);
        } else if (HerTokConfig.isAlwaysSeekbar() && !reset) {
            if (seekContainer.getVisibility() != View.VISIBLE) seekContainer.setVisibility(View.VISIBLE);
            if (seekContainer.getAlpha() < 0.99f) seekContainer.setAlpha(1f);
        }
        if (seekContainer.getTag(TAG_SEEK_HOOKED) == null) {
            seekContainer.setTag(TAG_SEEK_HOOKED, Boolean.TRUE);
            final java.lang.ref.WeakReference<Activity> actRef = new java.lang.ref.WeakReference<>(act);
            seekContainer.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                Activity hostAct = actRef.get();
                if (hostAct == null || hostAct.isFinishing() || HerGlassEngine.isInLiveRoom()) return;
                if (!HerNavStyler.isDockCurrentlyVisible(hostAct)) return;
                if (!shouldAllowVideoSeekBar(hostAct)) {
                    if (v.getAlpha() > 0.01f) v.setAlpha(0f);
                    return;
                }
                int liveDockTop = HerNavStyler.getActiveDockTopFromBottomPx(hostAct);
                if (liveDockTop <= 0) return;
                ViewGroup.LayoutParams vlp = v.getLayoutParams();
                if (vlp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams ml = (ViewGroup.MarginLayoutParams) vlp;
                    if (v.getTag(TAG_SEEK_ORIG_BOTTOM) == null && ml.bottomMargin >= 0) {
                        v.setTag(TAG_SEEK_ORIG_BOTTOM, ml.bottomMargin > 0 ? ml.bottomMargin : Math.round(36f * dp));
                    }
                    int origB = v.getTag(TAG_SEEK_ORIG_BOTTOM) instanceof Integer
                            ? (Integer) v.getTag(TAG_SEEK_ORIG_BOTTOM) : Math.round(36f * dp);
                    int want = computeSnugSeekBottomMargin(v, origB, liveDockTop, dp);
                    if (ml.bottomMargin != want) {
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

    private static float measureLowestInfoNatBot(View topWidget, int curTy, float containerNatBot, float dp) {
        float best = containerNatBot;
        float cap = containerNatBot + Math.round(40f * dp);
        int[] ids = {sIdDesc, sIdTitle, sIdByp, sIdRdx};
        int[] loc = new int[2];
        for (int cid : ids) {
            if (cid <= 0) continue;
            View child = topWidget.findViewById(cid);
            if (child != null && child.isShown() && child.getVisibility() == View.VISIBLE && child.getHeight() > 0) {
                child.getLocationOnScreen(loc);
                float cBot = (loc[1] - curTy) + child.getHeight();
                if (cBot > best && cBot <= cap) {
                    best = cBot;
                }
            }
        }
        return best;
    }

    private static void applyFeedClearanceRecursive(
            ViewGroup vg, int depth, int dockTopScreenY, int seekFloorY, int lkjFloorY, int topFloorY,
            boolean muteLkq, float dp) {
        if (vg == null || depth > 34) return;
        if (dockTopScreenY > 0 && depth >= 2 && vg.getHeight() > 0 && vg.getParent() instanceof View) {
            View pv = (View) vg.getParent();
            String pCls = pv.getClass().getName();
            if (pCls.contains("ViewPager") || pCls.contains("RecyclerView")) {
                if (!vg.isShown()) {
                    return;
                }
                int[] pLoc = new int[2];
                int[] vLoc = new int[2];
                pv.getLocationOnScreen(pLoc);
                vg.getLocationOnScreen(vLoc);
                float relTop = (vLoc[1] - Math.round(vg.getTranslationY())) - pLoc[1];
                int screenH = vg.getResources().getDisplayMetrics().heightPixels;
                if (Math.abs(relTop) >= screenH * 0.88f) {
                    return;
                }
                if (Math.abs(relTop) > Math.round(8f * dp)) {
                    preserveOrPreApplyClearance(vg, 0);
                    return;
                }
            }
        }

        float minValidNatTop = -Math.round(32f * dp);
        float maxValidNatBot = dockTopScreenY + Math.round(145f * dp);
        float maxLiftPx = Math.round(74f * dp);

        int siblingLkjTopFinalY = 0;
        if (dockTopScreenY > 0 && sIdLkj > 0) {
            for (int j = 0; j < vg.getChildCount(); j++) {
                View sib = vg.getChildAt(j);
                if (sib.getId() == sIdLkj && sib.isShown() && sib.getVisibility() == View.VISIBLE && sib.getHeight() > 0) {
                    int[] sloc = new int[2];
                    sib.getLocationOnScreen(sloc);
                    float natTop = sloc[1] - Math.round(sib.getTranslationY());
                    float natBot = natTop + sib.getHeight();
                    if (natTop >= minValidNatTop && natBot <= maxValidNatBot) {
                        float lkjLift = Math.min(maxLiftPx, Math.max(0f, natBot - lkjFloorY));
                        siblingLkjTopFinalY = Math.round(natTop - lkjLift);
                    }
                    break;
                }
            }
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            int id = ch.getId();
            if (sIdLkq > 0 && id == sIdLkq) {
                int targetTy = 0;
                if (dockTopScreenY > 0 && ch.isShown() && ch.getHeight() > 0) {
                    int[] loc = new int[2];
                    ch.getLocationOnScreen(loc);
                    float natTop = loc[1] - Math.round(ch.getTranslationY());
                    float natBot = natTop + ch.getHeight();
                    if (natTop >= minValidNatTop && natBot <= maxValidNatBot) {
                        targetTy = -Math.round(Math.min(maxLiftPx, Math.max(0f, natBot - seekFloorY)));
                    }
                }
                applyCrispTranslationY(ch, targetTy);
                float targetA = muteLkq ? 0f : 1f;
                if (Math.abs(ch.getAlpha() - targetA) > 0.02f) ch.setAlpha(targetA);
                if (targetTy < 0 && ch.getElevation() < 15f * dp) ch.setElevation(15f * dp);
                ensureClearanceLayoutHook(ch);
            } else if ((sIdTopWidgetContainer > 0 && id == sIdTopWidgetContainer)
                    || (sIdLkj > 0 && id == sIdLkj)
                    || (sIdF4n > 0 && id == sIdF4n && !hasAncestorId(ch, sIdLkj) && !hasAncestorId(ch, sIdTopWidgetContainer))) {
                int targetTy = 0;
                if (dockTopScreenY > 0 && ch.isShown() && ch.getHeight() > 0) {
                    int[] loc = new int[2];
                    ch.getLocationOnScreen(loc);
                    int curTy = Math.round(ch.getTranslationY());
                    float natTop = loc[1] - curTy;
                    float natBot = natTop + ch.getHeight();
                    if (id == sIdTopWidgetContainer) {
                        natBot = measureLowestInfoNatBot(ch, curTy, natBot, dp);
                    }
                    if (natTop >= minValidNatTop && natBot <= maxValidNatBot) {
                        int floorY = (id == sIdTopWidgetContainer) ? topFloorY : lkjFloorY;
                        if (id == sIdTopWidgetContainer && siblingLkjTopFinalY > 0) {
                            int aboveLkj = siblingLkjTopFinalY - Math.round(3f * dp);
                            if (aboveLkj < floorY) floorY = aboveLkj;
                        }
                        if (id == sIdF4n && hasAncestorId(ch, sIdTopWidgetContainer)) {
                            targetTy = 0;
                        } else {
                            targetTy = -Math.round(Math.min(maxLiftPx, Math.max(0f, natBot - floorY)));
                        }
                    }
                }
                applyCrispTranslationY(ch, targetTy);
                if (id == sIdTopWidgetContainer && dockTopScreenY > 0 && targetTy < 0) {
                    sLastStableTopTy = targetTy;
                }
                ensureClearanceLayoutHook(ch);
            }
            if (ch instanceof ViewGroup) {
                applyFeedClearanceRecursive((ViewGroup) ch, depth + 1, dockTopScreenY, seekFloorY, lkjFloorY, topFloorY, muteLkq, dp);
            }
        }
    }

    private static void applyCrispTranslationY(View v, float targetTy) {
        v.animate().cancel();
        v.setTag(TAG_CLEARANCE_TARGET_TY, targetTy);
        if (Math.abs(v.getTranslationY() - targetTy) > 0.5f) {
            v.setTranslationY(targetTy);
        }
    }

    public static void scheduleSettleClearance(Activity act) {
        if (act == null || act.isFinishing() || HerGlassEngine.isInLiveRoom()) return;
        final java.lang.ref.WeakReference<Activity> ref = new java.lang.ref.WeakReference<>(act);
        MAIN.post(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) syncSeekAndFeedClearance(a, false);
        });
        MAIN.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) syncSeekAndFeedClearance(a, false);
        }, 160L);
        MAIN.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) syncSeekAndFeedClearance(a, false);
        }, 360L);
        MAIN.postDelayed(() -> {
            Activity a = ref.get();
            if (a != null && !a.isFinishing()) syncSeekAndFeedClearance(a, false);
        }, 560L);
    }

    private static boolean hasAncestorId(View v, int targetId) {
        if (targetId <= 0) return false;
        Object p = v.getParent();
        for (int step = 0; p instanceof View && step < 10; step++) {
            View pv = (View) p;
            if (pv.getId() == targetId) return true;
            p = pv.getParent();
        }
        return false;
    }

    private static void ensureClearanceLayoutHook(View target) {
        if (target == null || target.getTag(TAG_CLEARANCE_HOOKED) != null) return;
        target.setTag(TAG_CLEARANCE_HOOKED, Boolean.TRUE);
        target.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (HerGlassEngine.isInLiveRoom()) return;
            v.post(() -> syncCellClearance(v));
        });
    }

    private static Activity unwrapActivity(android.content.Context ctx) {
        while (ctx instanceof android.content.ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((android.content.ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }

    private static boolean shouldAllowVideoSeekBar(Activity act) {
        if (!HerNavStyler.isOnVideoFeedTab(act)) {
            return false;
        }
        if (HerNavStyler.isFriendsTabActive(act) && !sFriendsHasVideo) {
            return false;
        }
        return true;
    }

    public static void onFriendsTabEntered() {
        sFriendsHasVideo = false;
        sFriendsTickCount = 0;
        Activity a = HerTokProvider.getTopActivity();
        if (a != null && !a.isFinishing()) {
            MAIN.post(() -> syncSeekAndFeedClearance(a, false));
        }
    }

    public static void onHomeTabReturned() {
        sFriendsHasVideo = false;
        sFriendsTickCount = 0;
        Activity a = HerTokProvider.getTopActivity();
        if (a != null && !a.isFinishing()) {
            MAIN.post(() -> syncSeekAndFeedClearance(a, false));
        }
    }

    public static void requestRedraw() {
        MAIN.post(() -> {
            ProgressBar pb = sLastSeekView.get();
            if (pb != null && pb.isAttachedToWindow()) {
                pb.invalidate();
            }
        });
    }

    public static void notifyExternalSeek(long posMs, long durMs) {
        if (durMs <= 0L) return;
        sLastPosMs = Math.max(0L, posMs);
        sLastDurMs = durMs;
        sLastProgressMs = SystemClock.uptimeMillis();
        MAIN.post(() -> {
            ProgressBar pb = sLastSeekView.get();
            if (pb != null && pb.isAttachedToWindow()) {
                int max = Math.max(1, pb.getMax());
                int p = Math.max(0, Math.min(max, Math.round(((float) sLastPosMs / (float) sLastDurMs) * max)));
                pb.setProgress(p);
                pb.invalidate();
            }
        });
    }

    private static void ensureSingleSeekBarUnhidden(Activity act, View ch) {
        if (!shouldAllowVideoSeekBar(act)) {
            if (ch.getAlpha() > 0.01f) ch.setAlpha(0f);
            return;
        }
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
            final java.lang.ref.WeakReference<Activity> actRef = new java.lang.ref.WeakReference<>(act);
            ch.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                Activity hostAct = actRef.get();
                if (hostAct == null) hostAct = unwrapActivity(v.getContext());
                if (!HerTokConfig.isAlwaysSeekbar() || HerGlassEngine.isInLiveRoom()) return;
                if (!shouldAllowVideoSeekBar(hostAct)) {
                    if (v.getAlpha() > 0.01f) v.setAlpha(0f);
                    return;
                }
                if (v.getAlpha() < 0.99f) v.setAlpha(1f);
                if (v.getVisibility() != View.VISIBLE) v.setVisibility(View.VISIBLE);
            });
        }
    }

    private static void unhideSeekBars(Activity act, ViewGroup vg, int depth) {
        if (vg == null || depth > 34) return;
        if (!shouldAllowVideoSeekBar(act)) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            String cls = ch.getClass().getName();
            if (!(ch instanceof ViewGroup) && (ch instanceof android.widget.SeekBar || cls.endsWith(".06Qw") || cls.endsWith(".0Gep"))) {
                ensureSingleSeekBarUnhidden(act, ch);
            }
            if (ch instanceof ViewGroup) {
                int cid = ch.getId();
                if (ch.getVisibility() == View.VISIBLE || (sIdVideoSeekBar > 0 && cid == sIdVideoSeekBar)) {
                    unhideSeekBars(act, (ViewGroup) ch, depth + 1);
                }
            }
        }
    }

    public static boolean drawCustomSeekBar(View view, Canvas canvas) {
        if (!HerTokConfig.isWavySeek() || !(view instanceof ProgressBar) || canvas == null) {
            return false;
        }
        if (HerGlassEngine.isInLiveRoom()) return false;
        Activity hostAct = unwrapActivity(view.getContext());
        if (!shouldAllowVideoSeekBar(hostAct)) return true;
        // Hide completely while no real video has reported duration yet (prevents dead white bar on black loading screens!)
        if (sLastDurMs <= 0L && HerSpeedControl.getLastDurMs() <= 0L) {
            return true;
        }
        int w = view.getWidth();
        int h = view.getHeight();
        if (w <= 8 || h <= 4) return false;

        ProgressBar pb = (ProgressBar) view;
        sLastSeekView = new java.lang.ref.WeakReference<>(pb);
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
        float strokeW = t.isMinimal()
                ? Math.max(2.0f, 2.2f * dp)
                : (t.isIosGlass() ? Math.max(2.6f, 3.2f * dp) : Math.max(2.8f, 3.3f * dp));

        TRACK_HALO_PAINT.setStrokeWidth(strokeW + (t.isMinimal() ? 1.0f : 2.4f) * dp);
        TRACK_PAINT.setColor(t.isLight ? 0x55000000 : (t.isIosGlass() ? 0x48FFFFFF : 0x58FFFFFF));
        TRACK_PAINT.setStrokeWidth(strokeW);
        BUFFER_PAINT.setColor((t.primaryContainer & 0x00FFFFFF) | 0x7A000000);
        BUFFER_PAINT.setStrokeWidth(strokeW);
        int activeClr = t.isIosGlass() && HerTokConfig.getCustomSeekRgb() == 0 ? 0xFFFFFFFF : t.seekAccent;
        WAVE_PAINT.setColor(activeClr);
        WAVE_PAINT.setStrokeWidth(strokeW);
        THUMB_PAINT.setColor(activeClr);

        if (!t.isMinimal()) {
            canvas.drawLine(padL, cy, padL + usableW, cy, TRACK_HALO_PAINT);
        }

        float trackStart = Math.min(padL + usableW, thumbX + 3f * dp);
        if (trackStart < padL + usableW) {
            canvas.drawLine(trackStart, cy, padL + usableW, cy, TRACK_PAINT);
            if (secX > trackStart + dp) {
                canvas.drawLine(trackStart, cy, Math.min(padL + usableW, secX), cy, BUFFER_PAINT);
            }
        }

        float activeLen = Math.max(0f, thumbX - padL);
        if (activeLen > 1f) {
            boolean flatStyle = t.isMinimal() || t.isIosGlass() || HerTokConfig.isWeakPhoneMode() || activeLen < 22f * dp;
            if (flatStyle) {
                canvas.drawLine(padL, cy, thumbX, cy, WAVE_PAINT);
            } else {
                float waveLen = Math.max(12f, 18f * dp);
                float amp = Math.min(2.3f * dp, (activeLen - 18f * dp) * 0.14f);
                float phase = (SystemClock.uptimeMillis() % 2400L) / 2400f * PI2;
                WAVE_PATH.rewind();
                WAVE_PATH.moveTo(padL, cy);
                float step = Math.max(2.0f, 2.4f * dp);
                for (float dx = step; dx <= activeLen; dx += step) {
                    float env = 1f;
                    if (dx < 8f * dp) env = dx / (8f * dp);
                    else if (activeLen - dx < 6f * dp) env = (activeLen - dx) / (6f * dp);
                    float y = cy + (float) Math.sin((dx / waveLen) * PI2 - phase) * amp * Math.max(0f, env);
                    WAVE_PATH.lineTo(padL + dx, y);
                }
                WAVE_PATH.lineTo(thumbX, cy);
                canvas.drawPath(WAVE_PATH, WAVE_PAINT);
            }
        }

        // HerBlock crimson segment zones rendered directly onto the seekbar track
        long segDurMs = sLastDurMs > 0L ? sLastDurMs : HerSpeedControl.getLastDurMs();
        if (segDurMs > 1000L && HerTokConfig.isSponsorSkip()) {
            java.util.List<HerSegmentSkip.Segment> segs = HerSegmentSkip.getActiveSegmentsForCurrentVideo();
            if (segs != null && !segs.isEmpty()) {
                HERBLOCK_HALO_PAINT.setStrokeWidth(strokeW + 3.2f * dp);
                HERBLOCK_PAINT.setStrokeWidth(strokeW + 1.1f * dp);
                for (int i = 0; i < segs.size(); i++) {
                    HerSegmentSkip.Segment seg = segs.get(i);
                    float sf = Math.max(0f, Math.min(1f, (float) seg.startMs / (float) segDurMs));
                    float ef = Math.max(sf, Math.min(1f, (float) seg.endMs / (float) segDurMs));
                    float sx = padL + usableW * sf;
                    float ex = Math.min(padL + usableW, Math.max(sx + 4.5f * dp, padL + usableW * ef));
                    canvas.drawLine(sx, cy, ex, cy, HERBLOCK_HALO_PAINT);
                    canvas.drawLine(sx, cy, ex, cy, HERBLOCK_PAINT);
                }
            }
        }

        if (t.isIosGlass()) {
            float knobR = Math.min(h * 0.42f, 4.6f * dp);
            canvas.drawCircle(thumbX, cy, knobR, THUMB_PAINT);
        } else if (t.isMinimal()) {
            float barH = Math.min(h * 0.42f, 5.2f * dp);
            float barW = 1.4f * dp;
            canvas.drawRoundRect(thumbX - barW, cy - barH, thumbX + barW, cy + barH, barW, barW, THUMB_PAINT);
        } else {
            float pillHalfW = 2.0f * dp;
            float pillHalfH = Math.min(h * 0.46f, 6.8f * dp);
            canvas.drawRoundRect(
                    thumbX - pillHalfW, cy - pillHalfH,
                    thumbX + pillHalfW, cy + pillHalfH,
                    pillHalfW, pillHalfW, THUMB_PAINT);
        }

        if (prog > 0 && prog < max && !HerTokConfig.isWeakPhoneMode()
                && !t.isMinimal() && !t.isIosGlass() && activeLen >= 22f * dp) {
            long nowMs = SystemClock.uptimeMillis();
            if (nowMs - sLastWaveInvalidateMs >= 30L) {
                sLastWaveInvalidateMs = nowMs;
                view.postInvalidateDelayed(32L);
            }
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
