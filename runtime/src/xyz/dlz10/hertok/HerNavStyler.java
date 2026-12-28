/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import xyz.dlz10.hertok.plugins.HerStylePackManager;

/**
 * Authentic iPhone iOS 26 Liquid Glass floating bottom dock (plus iOS 26 Split,
 * Material You 3 Expressive, and Compact Island styles).
 *
 * Fixes all previous tab-switching bugs:
 * - Unified touch & finger-scrub controller on both dock bar and native tab views.
 * - Pending-tab lock (460ms) so stale TikTok isSelected() never snaps the indicator back.
 * - TAB_CREATE (+) isolated so it never hijacks the active tab pill.
 * - Crisp anti-aliased SF-Symbols-inspired vector glyphs + user's Material You shaped avatar.
 * - Clean monochrome optical glass highlights & hairline specular rim (zero rainbow/mesh distortion).
 */
public final class HerNavStyler {
    private static final int TAG_DOCK_OVERLAY = 0x7F108841;
    private static final int TAG_DOCK_HOOKED = 0x7F108842;
    private static final int TAG_DOCK_ORIG_BOTTOM = 0x7F108843;
    private static final int TAG_DOCK_ORIG_HEIGHT = 0x7F108844;
    private static final int TAG_DOCK_PREDRAW = 0x7F108845;
    private static final int TAG_DOCK_ORIG_PAD_BOTTOM = 0x7F108846;
    private static final int TAG_DOCK_INSET_HOOK = 0x7F108847;
    private static final int TAG_ORIG_CLICKABLE = 0x7F108848;
    private static final int TAG_HOST_ORIG_BG = 0x7F108849;
    private static final int TAG_BAR_ORIG_BG = 0x7F10884A;
    private static volatile int sCv1DividerId = -1;
    private static volatile int sActiveDockTopFromBottomPx = 0;
    private static volatile boolean sActiveDockVisible = false;

    public static final int TAB_HOME = 0;
    public static final int TAB_FRIENDS = 1;
    public static final int TAB_CREATE = 2;
    public static final int TAB_INBOX = 3;
    public static final int TAB_PROFILE = 4;
    public static final int TAB_OTHER = 5;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile WeakReference<Activity> sLastActivity = new WeakReference<>(null);
    private static volatile WeakReference<ViewGroup> sLastBar = new WeakReference<>(null);
    private static volatile WeakReference<LiquidDockOverlay> sLastOverlay = new WeakReference<>(null);
    private static volatile Bitmap sCachedProfileAvatar = null;
    private static volatile String sCachedAvatarUrl = "";
    private static volatile boolean sListenerRegistered = false;

    private static final Runnable CONFIG_REFRESH = () -> {
        Activity a = sLastActivity.get();
        if (a != null && !a.isFinishing()) {
            MAIN.post(() -> {
                applyToActivity(a);
                HerGlassEngine.applyTotalGlass(a);
                HerTopBarStyler.refreshActive();
                HerTokFeedUI.refreshRailOrbGlass();
                LiquidDockOverlay ov = sLastOverlay.get();
                if (ov != null) ov.invalidate();
            });
        }
    };

    private HerNavStyler() {}

    public static void attachToMainActivity(Activity activity) {
        onActivityResumed(activity);
    }

    public static void onActivityPaused(Activity activity) {
        // No-op: overlay pauses cleanly via onDetachedFromWindow
    }

    private static boolean isMainHostActivity(String cls) {
        if (cls == null || cls.isEmpty()) return false;
        String low = cls.toLowerCase(Locale.ROOT);
        if (low.contains("hertokstudio") || low.contains("setting") || low.contains("login")
                || low.contains("chat") || low.contains("message") || low.contains("detail")
                || low.contains("search") || low.contains("comment") || low.contains("profile")
                || low.contains("live") || low.contains("record") || low.contains("publish")
                || low.contains("edit")) {
            return false;
        }
        return cls.contains("MainActivity") || cls.contains("SplashActivity");
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null) return;
        String cls = activity.getClass().getName();
        if (!isMainHostActivity(cls)) return;
        sLastActivity = new WeakReference<>(activity);
        if (!sListenerRegistered) {
            sListenerRegistered = true;
            HerTokConfig.addChangeListener(CONFIG_REFRESH);
        }
        maybeLoadProfileAvatar();
        MAIN.postDelayed(() -> applyToActivity(activity), 140L);
        MAIN.postDelayed(() -> applyToActivity(activity), 550L);
        MAIN.postDelayed(() -> applyToActivity(activity), 1300L);
        MAIN.postDelayed(() -> applyToActivity(activity), 2600L);
    }

    private static volatile long sFriendsEnteredMs = 0L;
    private static volatile int sLastReportedKind = TAB_HOME;

    public static int getActiveDockTopFromBottomPx() {
        return sActiveDockVisible ? sActiveDockTopFromBottomPx : 0;
    }

    public static int getActiveDockTopFromBottomPx(Activity act) {
        return isMainHostInstance(act) ? getActiveDockTopFromBottomPx() : 0;
    }

    public static boolean isDockCurrentlyVisible() {
        return sActiveDockVisible && sActiveDockTopFromBottomPx > 0;
    }

    public static boolean isDockCurrentlyVisible(Activity act) {
        return isMainHostInstance(act) && isDockCurrentlyVisible();
    }

    public static boolean isMainHostInstance(Activity act) {
        if (act == null) return false;
        Activity main = sLastActivity.get();
        return main == act && isMainHostActivity(act.getClass().getName());
    }

    public static int getActiveDockTopScreenY(Activity act) {
        if (!isDockCurrentlyVisible(act)) return 0;
        LiquidDockOverlay ov = sLastOverlay.get();
        if (ov != null && ov.isShown() && ov.getHeight() > 0) {
            int[] loc = new int[2];
            ov.getLocationOnScreen(loc);
            int top = loc[1] + calcTopHeadroomPx(ov.expectedMode, ov.d);
            if (top > 0) return top;
        }
        return 0;
    }

    public static boolean isOnVideoFeedTab() {
        LiquidDockOverlay ov = sLastOverlay.get();
        if (ov != null && sActiveDockVisible) {
            return ov.activeKind == TAB_HOME || ov.activeKind == TAB_FRIENDS;
        }
        int stockKind = getSelectedNativeTabKind();
        return stockKind < 0 || stockKind == TAB_HOME || stockKind == TAB_FRIENDS;
    }

    public static boolean isOnVideoFeedTab(Activity act) {
        if (!isMainHostInstance(act)) return true;
        return isOnVideoFeedTab();
    }

    public static boolean isFriendsTabActive() {
        LiquidDockOverlay ov = sLastOverlay.get();
        if (ov != null && sActiveDockVisible) {
            return ov.activeKind == TAB_FRIENDS;
        }
        return getSelectedNativeTabKind() == TAB_FRIENDS;
    }

    public static boolean isFriendsTabActive(Activity act) {
        return isMainHostInstance(act) && isFriendsTabActive();
    }

    public static int getNativeBarTopFromBottomPx(Activity act) {
        if (isDockCurrentlyVisible(act)) return getActiveDockTopFromBottomPx();
        if (!isMainHostInstance(act)) return 0;
        ViewGroup bar = sLastBar.get();
        if (bar != null && bar.isShown() && bar.getHeight() > 0) {
            return bar.getHeight();
        }
        return 0;
    }

    private static int getSelectedNativeTabKind() {
        ViewGroup bar = sLastBar.get();
        if (bar == null || !bar.isShown()) return -1;
        int n = bar.getChildCount();
        for (int i = 0; i < n; i++) {
            View ch = bar.getChildAt(i);
            if (ch == null || ch instanceof LiquidDockOverlay) continue;
            if (LiquidDockOverlay.isNativeTabSelected(ch)) {
                return classifyTab(ch, i, n);
            }
        }
        return -1;
    }

    public static long getFriendsEnteredMs() {
        return sFriendsEnteredMs;
    }

    static void notifyActiveKind(int kind) {
        int prev = sLastReportedKind;
        sLastReportedKind = kind;
        if (kind == TAB_FRIENDS && prev != TAB_FRIENDS) {
            sFriendsEnteredMs = SystemClock.uptimeMillis();
            HerSeekBar.onFriendsTabEntered();
        } else if (kind == TAB_HOME && prev == TAB_FRIENDS) {
            HerSeekBar.onHomeTabReturned();
        }
    }

    public static void refreshActive() {
        Activity a = sLastActivity.get();
        if (a != null && !a.isFinishing()) {
            MAIN.post(() -> {
                applyToActivity(a);
                HerGlassEngine.applyTotalGlass(a);
                HerTopBarStyler.refreshActive();
                HerTokFeedUI.refreshRailOrbGlass();
                LiquidDockOverlay ov = sLastOverlay.get();
                if (ov != null) ov.invalidate();
            });
        }
    }

    public static Bitmap getCachedProfileAvatar() {
        return sCachedProfileAvatar;
    }

    public static void onLiveBackdropUpdated() {
        LiquidDockOverlay ov = sLastOverlay.get();
        if (ov != null && ov.isShown()) {
            ov.postInvalidateOnAnimation();
        }
    }

    private static void maybeLoadProfileAvatar() {
        String url = HerTokConfig.getCurAvatar();
        if (url == null || url.isEmpty() || url.equals(sCachedAvatarUrl)) return;
        sCachedAvatarUrl = url;
        new Thread(() -> {
            try {
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(7000);
                if (conn.getResponseCode() == 200) {
                    try (java.io.InputStream is = conn.getInputStream()) {
                        Bitmap bmp = android.graphics.BitmapFactory.decodeStream(is);
                        if (bmp != null) {
                            sCachedProfileAvatar = bmp;
                            LiquidDockOverlay ov = sLastOverlay.get();
                            if (ov != null) ov.postInvalidate();
                        }
                    }
                }
                conn.disconnect();
            } catch (Throwable t) {
                HerLog.w("HerNavStyler", "maybeLoadProfileAvatar failed", t);
            }
        }, "hertok-dock-avatar").start();
    }

    private static void applyToActivity(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        Window win = activity.getWindow();
        if (win == null) return;
        View decor = win.getDecorView();
        if (!(decor instanceof ViewGroup)) return;

        ViewGroup bar = findBottomNavBar((ViewGroup) decor, activity);
        if (bar == null) return;
        sLastBar = new WeakReference<>(bar);

        boolean enabled = HerTokConfig.isNavCapsule();
        if (!enabled) {
            restoreOriginalBar(bar);
            return;
        }
        installOrUpdateDock(activity, bar);
    }

    private static void restoreTouchRecursive(ViewGroup vg, int depth) {
        if (depth > 3) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            ch.setOnTouchListener(null);
            if (ch instanceof ViewGroup) restoreTouchRecursive((ViewGroup) ch, depth + 1);
        }
    }

    private static void restoreAlphaRecursive(View v, int depth) {
        if (v == null || depth > 4 || v instanceof LiquidDockOverlay) return;
        if (v.getAlpha() < 0.99f) v.setAlpha(1f);
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                restoreAlphaRecursive(vg.getChildAt(i), depth + 1);
            }
        }
    }

    private static void muteAlphaRecursive(View v, int depth) {
        if (v == null || depth > 4 || v instanceof LiquidDockOverlay) return;
        if (Math.abs(v.getAlpha()) > 0.001f) v.setAlpha(0f);
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                muteAlphaRecursive(vg.getChildAt(i), depth + 1);
            }
        }
    }

    private static void setBottomWrapperBackingMuted(ViewGroup wrapper, float d, boolean mute) {
        if (wrapper == null || wrapper.getId() == android.R.id.content) return;
        int h = wrapper.getHeight();
        if (h <= 0 || h > Math.round(145f * d)) return;
        if (mute) {
            android.graphics.drawable.Drawable bg = wrapper.getBackground();
            if (bg != null) {
                if (wrapper.getTag(TAG_HOST_ORIG_BG) == null) {
                    wrapper.setTag(TAG_HOST_ORIG_BG, bg);
                }
                wrapper.setBackground(null);
            }
        } else {
            Object orig = wrapper.getTag(TAG_HOST_ORIG_BG);
            if (orig instanceof android.graphics.drawable.Drawable && wrapper.getBackground() == null) {
                wrapper.setBackground((android.graphics.drawable.Drawable) orig);
                wrapper.setTag(TAG_HOST_ORIG_BG, null);
            }
        }
    }

    private static void muteNativeChildrenAndDivider(ViewGroup bar, ViewGroup host, boolean mute) {
        if (bar == null) return;
        float d = bar.getResources().getDisplayMetrics().density;
        if (mute) {
            android.graphics.drawable.Drawable bBg = bar.getBackground();
            if (bBg != null) {
                if (bar.getTag(TAG_BAR_ORIG_BG) == null) bar.setTag(TAG_BAR_ORIG_BG, bBg);
                bar.setBackground(null);
            }
        } else {
            Object origB = bar.getTag(TAG_BAR_ORIG_BG);
            if (origB instanceof android.graphics.drawable.Drawable && bar.getBackground() == null) {
                bar.setBackground((android.graphics.drawable.Drawable) origB);
                bar.setTag(TAG_BAR_ORIG_BG, null);
            }
        }
        for (int i = 0; i < bar.getChildCount(); i++) {
            View ch = bar.getChildAt(i);
            if (ch instanceof LiquidDockOverlay) continue;
            if (mute) {
                muteAlphaRecursive(ch, 0);
            } else {
                restoreAlphaRecursive(ch, 0);
            }
        }
        if (host != null) {
            setBottomWrapperBackingMuted(host, d, mute);
            if (host.getParent() instanceof ViewGroup) {
                setBottomWrapperBackingMuted((ViewGroup) host.getParent(), d, mute);
            }
            if (sCv1DividerId == -1) {
                try {
                    sCv1DividerId = host.getResources().getIdentifier("cv1", "id", host.getContext().getPackageName());
                } catch (Throwable t) {
                    HerLog.w("HerNavStyler", "resolve cv1 id failed", t);
                    sCv1DividerId = 0;
                }
            }
            if (sCv1DividerId > 0) {
                View cv1 = host.findViewById(sCv1DividerId);
                if (cv1 != null) {
                    float targetA = mute ? 0f : 1f;
                    if (Math.abs(cv1.getAlpha() - targetA) > 0.001f) cv1.setAlpha(targetA);
                }
            }
            for (int i = 0; i < host.getChildCount(); i++) {
                View ch = host.getChildAt(i);
                if (ch == bar || ch instanceof LiquidDockOverlay) continue;
                int h = ch.getHeight();
                if (h > 0 && h <= Math.round(4f * d) && !(ch instanceof ViewGroup)
                        && ch.getTop() >= bar.getTop() - Math.round(16f * d) && ch.getTop() <= bar.getBottom()) {
                    float targetA = mute ? 0f : 1f;
                    if (Math.abs(ch.getAlpha() - targetA) > 0.001f) ch.setAlpha(targetA);
                } else if (mute && !(ch instanceof ViewGroup) && ch.getWidth() >= Math.max(100, Math.round(bar.getWidth() * 0.72f))
                        && h > 0 && h <= Math.round(125f * d) && ch.getTop() >= bar.getTop() - Math.round(16f * d)) {
                    if (Math.abs(ch.getAlpha()) > 0.001f) ch.setAlpha(0f);
                }
            }
        }
    }

    private static void restoreOriginalBar(ViewGroup bar) {
        try {
            sActiveDockVisible = false;
            sActiveDockTopFromBottomPx = 0;
            Object ov = bar.getTag(TAG_DOCK_OVERLAY);
            if (ov instanceof View) {
                View v = (View) ov;
                HerGlassEngine.detachDockView(v);
                if (v.getParent() instanceof ViewGroup) {
                    ((ViewGroup) v.getParent()).removeView(v);
                }
                bar.setTag(TAG_DOCK_OVERLAY, null);
            }
            ViewGroup host = (bar.getParent() instanceof ViewGroup) ? (ViewGroup) bar.getParent() : null;
            for (int i = 0; i < bar.getChildCount(); i++) {
                View ch = bar.getChildAt(i);
                restoreAlphaRecursive(ch, 0);
                ch.setVisibility(View.VISIBLE);
                Object origClick = ch.getTag(TAG_ORIG_CLICKABLE);
                if (origClick instanceof Boolean) {
                    ch.setClickable((Boolean) origClick);
                    ch.setTag(TAG_ORIG_CLICKABLE, null);
                }
                ch.setOnTouchListener(null);
                if (ch instanceof ViewGroup) restoreTouchRecursive((ViewGroup) ch, 0);
            }
            Object barClick = bar.getTag(TAG_ORIG_CLICKABLE);
            if (barClick instanceof Boolean) {
                bar.setClickable((Boolean) barClick);
                bar.setTag(TAG_ORIG_CLICKABLE, null);
            }
            muteNativeChildrenAndDivider(bar, host, false);
            bar.setOnTouchListener(null);
            bar.setTag(TAG_DOCK_HOOKED, null);
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            Object origPad = bar.getTag(TAG_DOCK_ORIG_PAD_BOTTOM);
            if (origPad instanceof Integer) {
                bar.setPadding(bar.getPaddingLeft(), bar.getPaddingTop(), bar.getPaddingRight(), (Integer) origPad);
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                Object origB = bar.getTag(TAG_DOCK_ORIG_BOTTOM);
                if (origB instanceof Integer) mlp.bottomMargin = (Integer) origB;
                Object origH = bar.getTag(TAG_DOCK_ORIG_HEIGHT);
                if (origH instanceof Integer) mlp.height = (Integer) origH;
                mlp.leftMargin = 0;
                mlp.rightMargin = 0;
                bar.setLayoutParams(mlp);
            }
            HerSeekBar.syncSeekAndFeedClearance(sLastActivity.get(), true);
        } catch (Throwable t) {
            HerLog.w("HerNavStyler", "restoreOriginalBar failed", t);
        }
    }

    private static final class TabSlot {
        final View nativeView;
        final int kind;
        final String label;
        int orderIndex;
        boolean hidden;
        boolean hasBadge;
        int badgeCount;

        TabSlot(View nativeView, int kind, String label, int orderIndex) {
            this.nativeView = nativeView;
            this.kind = kind;
            this.label = label;
            this.orderIndex = orderIndex;
        }
    }

    private static void installOrUpdateDock(Activity activity, ViewGroup bar) {
        float d = activity.getResources().getDisplayMetrics().density;
        int dockHeightPx = Math.round(HerTokConfig.getDockHeightDp() * d);
        String mode = normalizeMode(HerTokConfig.getDesignMode());

        // Clear TikTok's opaque bar background so the floating glass capsule sits cleanly over the video
        bar.setBackground(null);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        if (bar.getParent() instanceof ViewGroup) {
            ((ViewGroup) bar.getParent()).setClipChildren(false);
            ((ViewGroup) bar.getParent()).setClipToPadding(false);
        }

        // Preserve original margins, padding & height once, then float cleanly above gesture/3-button nav bar
        int sidePx = "md3".equals(mode) ? Math.round(12 * d) : ("minimal".equals(mode) ? Math.round(10 * d) : Math.round(12 * d));
        if (bar.getTag(TAG_DOCK_ORIG_PAD_BOTTOM) == null) {
            bar.setTag(TAG_DOCK_ORIG_PAD_BOTTOM, bar.getPaddingBottom());
        }
        int origPadBottom = (bar.getTag(TAG_DOCK_ORIG_PAD_BOTTOM) instanceof Integer)
                ? (Integer) bar.getTag(TAG_DOCK_ORIG_PAD_BOTTOM) : 0;
        int navInsetBot = readNavBarBottomInset(bar);
        int origBottom = 0;
        ViewGroup.LayoutParams lp = bar.getLayoutParams();
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            if (bar.getTag(TAG_DOCK_ORIG_BOTTOM) == null) {
                bar.setTag(TAG_DOCK_ORIG_BOTTOM, mlp.bottomMargin);
            }
            if (bar.getTag(TAG_DOCK_ORIG_HEIGHT) == null) {
                bar.setTag(TAG_DOCK_ORIG_HEIGHT, mlp.height);
            }
            if (bar.getTag(TAG_DOCK_ORIG_BOTTOM) instanceof Integer) {
                origBottom = (Integer) bar.getTag(TAG_DOCK_ORIG_BOTTOM);
            }
        }
        int sysBottom = Math.max(origPadBottom, Math.max(navInsetBot,
                readNavBarBottomInset(activity.getWindow() != null ? activity.getWindow().getDecorView() : null)));
        int botPx;
        if (origBottom > 0 && origBottom >= sysBottom) {
            botPx = Math.max(Math.round(14 * d), origBottom);
        } else if (sysBottom > 0) {
            botPx = sysBottom + Math.round(7 * d);
        } else {
            botPx = Math.round(14 * d);
        }
        if (lp instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
            boolean changed = false;
            if (mlp.leftMargin != sidePx) { mlp.leftMargin = sidePx; changed = true; }
            if (mlp.rightMargin != sidePx) { mlp.rightMargin = sidePx; changed = true; }
            if (mlp.bottomMargin != botPx) { mlp.bottomMargin = botPx; changed = true; }
            if (mlp.height != dockHeightPx) { mlp.height = dockHeightPx; changed = true; }
            if (changed) bar.setLayoutParams(mlp);
        }
        bar.setPadding(0, 0, 0, 0);
        if (Build.VERSION.SDK_INT >= 20 && bar.getTag(TAG_DOCK_INSET_HOOK) == null) {
            bar.setTag(TAG_DOCK_INSET_HOOK, Boolean.TRUE);
            final java.lang.ref.WeakReference<Activity> actRef = new java.lang.ref.WeakReference<>(activity);
            bar.setOnApplyWindowInsetsListener((v, insets) -> {
                if (HerTokConfig.isNavCapsule() && v.getTag(TAG_DOCK_HOOKED) != null) {
                    Activity a = actRef.get();
                    if (a != null && !a.isFinishing() && v instanceof ViewGroup) {
                        final ViewGroup fBar = (ViewGroup) v;
                        v.post(() -> {
                            if (!a.isFinishing() && fBar.isAttachedToWindow() && HerTokConfig.isNavCapsule()) {
                                installOrUpdateDock(a, fBar);
                            }
                        });
                    }
                }
                return insets;
            });
        }

        List<TabSlot> slots = collectTabSlots(bar);
        if (slots.isEmpty()) return;

        // Apply custom tab visibility & order
        applyOrderAndVisibility(slots);
        List<TabSlot> visibleSlots = new ArrayList<>();
        for (TabSlot s : slots) {
            if (!s.hidden) visibleSlots.add(s);
            int targetVis = s.hidden ? View.GONE : View.VISIBLE;
            if (s.nativeView.getVisibility() != targetVis) s.nativeView.setVisibility(targetVis);
            if (s.nativeView.getTag(TAG_ORIG_CLICKABLE) == null) {
                s.nativeView.setTag(TAG_ORIG_CLICKABLE, s.nativeView.isClickable());
            }
            s.nativeView.setClickable(false);
            // Hide TikTok's cluttered raw child art while keeping native views ready for performClick()
            muteAlphaRecursive(s.nativeView, 0);
        }
        if (visibleSlots.isEmpty()) return;

        // Attach or update our LiquidDockOverlay sitting directly over the bar
        ViewParent parent = bar.getParent();
        if (!(parent instanceof ViewGroup)) return;
        ViewGroup host = (ViewGroup) parent;
        if (bar.getTag(TAG_ORIG_CLICKABLE) == null) {
            bar.setTag(TAG_ORIG_CLICKABLE, bar.isClickable());
        }
        bar.setClickable(false);
        host.setClipChildren(false);
        host.setClipToPadding(false);
        muteNativeChildrenAndDivider(bar, host, true);

        LiquidDockOverlay overlay = (bar.getTag(TAG_DOCK_OVERLAY) instanceof LiquidDockOverlay)
                ? (LiquidDockOverlay) bar.getTag(TAG_DOCK_OVERLAY) : null;
        if (overlay == null || overlay.getParent() != host) {
            if (overlay != null && overlay.getParent() instanceof ViewGroup) {
                ((ViewGroup) overlay.getParent()).removeView(overlay);
            }
            overlay = new LiquidDockOverlay(activity, false);
            bar.setTag(TAG_DOCK_OVERLAY, overlay);
            ViewGroup.LayoutParams ovLp = buildOverlayLayoutParams(host, bar, dockHeightPx, mode, d);
            host.addView(overlay, ovLp);
        } else {
            ViewGroup.LayoutParams ovLp = buildOverlayLayoutParams(host, bar, dockHeightPx, mode, d);
            overlay.setLayoutParams(ovLp);
        }
        overlay.setExpectedGeometry(sidePx, botPx, dockHeightPx, mode);
        overlay.setElevation(12 * d);
        overlay.setClickable(false);
        overlay.setFocusable(false);
        overlay.bindHost(activity, bar, visibleSlots);
        sLastOverlay = new WeakReference<>(overlay);
        sActiveDockTopFromBottomPx = botPx + dockHeightPx;
        sActiveDockVisible = overlay.getVisibility() == View.VISIBLE;

        // One-time pre-draw guard so TikTok animations/tab switches NEVER flash native labels or badges
        if (bar.getTag(TAG_DOCK_PREDRAW) == null) {
            bar.setTag(TAG_DOCK_PREDRAW, Boolean.TRUE);
            final LiquidDockOverlay fGuardOv = overlay;
            bar.getViewTreeObserver().addOnPreDrawListener(() -> {
                if (HerTokConfig.isNavCapsule() && bar.getTag(TAG_DOCK_HOOKED) != null) {
                    ViewParent vp = bar.getParent();
                    muteNativeChildrenAndDivider(bar, vp instanceof ViewGroup ? (ViewGroup) vp : null, true);
                    fGuardOv.syncVisibilityOnly();
                }
                return true;
            });
        }

        // Unified touch controller on BOTH bar AND every native child view (fixes missed taps & drag bugs!)
        final LiquidDockOverlay fOverlay = overlay;
        View.OnTouchListener unifiedTouch = (v, ev) -> fOverlay.handleHostTouch(v, bar, ev);
        bar.setOnTouchListener(unifiedTouch);
        for (TabSlot s : visibleSlots) {
            s.nativeView.setOnTouchListener(unifiedTouch);
            if (s.nativeView instanceof ViewGroup) {
                attachTouchRecursive((ViewGroup) s.nativeView, unifiedTouch, 0);
            }
        }
        bar.setTag(TAG_DOCK_HOOKED, Boolean.TRUE);
        HerSeekBar.syncSeekAndFeedClearance(activity, false);
    }

    private static void attachTouchRecursive(ViewGroup vg, View.OnTouchListener l, int depth) {
        if (depth > 3) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            ch.setOnTouchListener(l);
            if (ch instanceof ViewGroup) attachTouchRecursive((ViewGroup) ch, l, depth + 1);
        }
    }

    private static int calcTopHeadroomPx(String mode, float d) {
        return "ios_split".equals(mode) ? Math.round(32f * d) : 0;
    }

    private static ViewGroup.LayoutParams buildOverlayLayoutParams(
            ViewGroup host, ViewGroup bar, int dockHeightPx, String mode, float d) {
        boolean splitMode = "ios_split".equals(mode);
        int sidePx = splitMode ? 0 : ("md3".equals(mode) ? Math.round(12 * d) : ("minimal".equals(mode) ? Math.round(10 * d) : Math.round(12 * d)));
        int totalH = dockHeightPx + calcTopHeadroomPx(mode, d);
        int botPx = Math.round(10 * d);
        ViewGroup.LayoutParams blp = bar.getLayoutParams();
        if (blp instanceof ViewGroup.MarginLayoutParams) {
            botPx = ((ViewGroup.MarginLayoutParams) blp).bottomMargin;
        }
        if (host instanceof FrameLayout) {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, totalH, Gravity.BOTTOM);
            flp.leftMargin = sidePx;
            flp.rightMargin = sidePx;
            flp.bottomMargin = botPx;
            return flp;
        }
        if (host instanceof android.widget.RelativeLayout) {
            android.widget.RelativeLayout.LayoutParams rlp = new android.widget.RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, totalH);
            rlp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM);
            rlp.leftMargin = sidePx;
            rlp.rightMargin = sidePx;
            rlp.bottomMargin = botPx;
            return rlp;
        }
        ViewGroup.MarginLayoutParams mlp = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, totalH);
        mlp.leftMargin = sidePx;
        mlp.rightMargin = sidePx;
        mlp.bottomMargin = botPx;
        return mlp;
    }

    private static int readNavBarBottomInset(View view) {
        if (view == null || Build.VERSION.SDK_INT < 23) return 0;
        try {
            android.view.WindowInsets wi = view.getRootWindowInsets();
            if (wi == null) return 0;
            if (Build.VERSION.SDK_INT >= 30) {
                return Math.max(0, wi.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom);
            }
            return Math.max(0, wi.getSystemWindowInsetBottom());
        } catch (Throwable t) {
            HerLog.w("HerNavStyler", "readNavBarBottomInset failed", t);
            return 0;
        }
    }

    public static String normalizeMode(String raw) {
        if (raw == null || raw.isEmpty() || "glass".equalsIgnoreCase(raw)) return "ios_glass";
        if ("ios_split".equalsIgnoreCase(raw)) return "ios_split";
        if ("md3".equalsIgnoreCase(raw) || "material_you".equalsIgnoreCase(raw)) return "md3";
        if ("minimal".equalsIgnoreCase(raw)) return "minimal";
        if ("compact".equalsIgnoreCase(raw)) return "compact";
        return "ios_glass";
    }

    private static List<TabSlot> collectTabSlots(ViewGroup bar) {
        List<TabSlot> out = new ArrayList<>();
        int n = bar.getChildCount();
        java.util.Set<Integer> usedKinds = new java.util.HashSet<>();
        int[] default5 = new int[]{TAB_HOME, TAB_FRIENDS, TAB_CREATE, TAB_INBOX, TAB_PROFILE};
        for (int i = 0; i < n; i++) {
            View ch = bar.getChildAt(i);
            if (ch instanceof LiquidDockOverlay) continue;
            int kind = classifyTab(ch, i, n);
            // Ironclad deduplication: never allow two identical tabs (e.g. 2 Profiles) in the dock!
            if (usedKinds.contains(kind)) {
                if (n == 5 && !usedKinds.contains(default5[i])) {
                    kind = default5[i];
                } else {
                    for (int cand : default5) {
                        if (!usedKinds.contains(cand)) {
                            kind = cand;
                            break;
                        }
                    }
                }
            }
            usedKinds.add(kind);
            String label = labelForKind(kind, extractLabel(ch));
            TabSlot slot = new TabSlot(ch, kind, label, i);
            detectBadge(ch, slot, 0);
            out.add(slot);
        }
        return out;
    }

    private static void applyOrderAndVisibility(List<TabSlot> slots) {
        String orderCsv = HerTokConfig.getDockOrder();
        Map<Integer, Integer> rank = new LinkedHashMap<>();
        int idx = 0;
        if (orderCsv != null && !orderCsv.isEmpty()) {
            for (String tok : orderCsv.split(",")) {
                int k = tokenToKind(tok.trim());
                if (k >= 0 && !rank.containsKey(k)) rank.put(k, idx++);
            }
        }
        for (TabSlot s : slots) {
            s.hidden = HerTokConfig.isDockTabHidden(s.kind);
            Integer r = rank.get(s.kind);
            s.orderIndex = r != null ? r : (100 + s.orderIndex);
        }
        Collections.sort(slots, (a, b) -> Integer.compare(a.orderIndex, b.orderIndex));
    }

    private static int tokenToKind(String tok) {
        switch (tok.toLowerCase(Locale.ROOT)) {
            case "home": return TAB_HOME;
            case "friends": return TAB_FRIENDS;
            case "create": return TAB_CREATE;
            case "inbox": return TAB_INBOX;
            case "profile": return TAB_PROFILE;
            default: return -1;
        }
    }

    private static void appendTabMetaLower(View v, int depth, StringBuilder out) {
        if (v == null || depth > 2) return;
        if (v.getTag() != null) {
            out.append(String.valueOf(v.getTag()).toLowerCase(Locale.ROOT)).append(' ');
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) {
            out.append(cd.toString().toLowerCase(Locale.ROOT)).append(' ');
        }
        try {
            if (v.getId() != View.NO_ID && v.getResources() != null) {
                out.append(v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.ROOT)).append(' ');
            }
        } catch (Throwable t) {
            HerLog.w("HerNavStyler", "appendTabMetaLower id failed", t);
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0 && cs.length() <= 24) {
                out.append(cs.toString().toLowerCase(Locale.ROOT).trim()).append(' ');
            }
        }
        if (v instanceof ViewGroup && depth < 2) {
            ViewGroup vg = (ViewGroup) v;
            int n = Math.min(vg.getChildCount(), 6);
            for (int i = 0; i < n; i++) {
                appendTabMetaLower(vg.getChildAt(i), depth + 1, out);
            }
        }
    }

    private static String collectTabMetaLower(View v) {
        StringBuilder sb = new StringBuilder(64);
        appendTabMetaLower(v, 0, sb);
        return sb.toString();
    }

    private static int classifyTab(View v, int index, int total) {
        String txt = extractLabel(v).toLowerCase(Locale.ROOT).trim();
        String all = collectTabMetaLower(v);

        if (all.contains("home") || all.contains("главн") || all.contains("for you")
                || all.contains("beranda") || all.contains("inicio")) {
            return TAB_HOME;
        }
        if (all.contains("publish") || all.contains("create") || all.contains("camera")
                || all.contains("post") || all.contains("record")
                || all.contains("созда") || all.contains("плюс") || all.contains("камер")) {
            return TAB_CREATE;
        }
        if (all.contains("notification") || all.contains("inbox") || all.contains("message")
                || all.contains("kotak masuk") || all.contains("bandeja")
                || all.contains("входящ") || all.contains("сообщ")) {
            return TAB_INBOX;
        }
        if (all.contains("friend") || all.contains("discover") || all.contains("shop") || all.contains("mall")
                || all.contains("teman") || all.contains("amigos")
                || all.contains("друз") || all.contains("интерес") || all.contains("магазин")) {
            return (all.contains("shop") || all.contains("mall") || all.contains("магазин"))
                    ? TAB_OTHER : TAB_FRIENDS;
        }
        if (all.contains("user") || all.contains("profile") || all.contains("profil")
                || all.contains("perfil") || all.contains("профил")
                || "я".equals(txt) || "me".equals(txt) || "my".equals(txt)) {
            return TAB_PROFILE;
        }
        if (total == 5) {
            if (index == 0) return TAB_HOME;
            if (index == 1) return TAB_FRIENDS;
            if (index == 2) return TAB_CREATE;
            if (index == 3) return TAB_INBOX;
            if (index == 4) return TAB_PROFILE;
        }
        return TAB_OTHER;
    }

    private static String labelForKind(int kind, String fallback) {
        switch (kind) {
            case TAB_HOME: return HerLang.tr("Главная", "Home");
            case TAB_FRIENDS: return HerTokConfig.isDockDmTabEnabled()
                    ? HerLang.tr("Личка", "DMs")
                    : HerLang.tr("Друзья", "Friends");
            case TAB_CREATE: return "";
            case TAB_INBOX: return HerLang.tr("Входящие", "Inbox");
            case TAB_PROFILE: return HerLang.tr("Профиль", "Profile");
            default: return (fallback == null || fallback.isEmpty()) ? HerLang.tr("Ещё", "More") : fallback;
        }
    }

    private static String extractLabel(View v) {
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0 && cs.length() <= 18) return cs.toString().trim();
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                String r = extractLabel(vg.getChildAt(i));
                if (!r.isEmpty()) return r;
            }
        }
        return "";
    }

    private static void detectBadge(View v, TabSlot slot, int depth) {
        if (v == null || v.getVisibility() != View.VISIBLE || depth > 5) return;
        String name = "";
        try {
            if (v.getId() != View.NO_ID) name = v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.ROOT);
        } catch (Throwable t) {
            HerLog.w("HerNavStyler", "detectBadge res id failed", t);
        }
        if (name.contains("badge") || name.contains("red_dot") || name.contains("unread") || name.contains("dot")) {
            slot.hasBadge = true;
            if (v instanceof TextView) {
                CharSequence cs = ((TextView) v).getText();
                if (cs != null) {
                    try {
                        slot.badgeCount = Integer.parseInt(cs.toString().replace("+", "").trim());
                    } catch (Throwable t) {
                        HerLog.w("HerNavStyler", "parse badge count failed", t);
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) detectBadge(vg.getChildAt(i), slot, depth + 1);
        }
    }

    private static boolean containsEditText(View v, int depth) {
        if (v == null || depth > 6) return false;
        if (v instanceof EditText) return true;
        String cls = v.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains("edittext") || cls.contains("mentionedit") || cls.contains("inputview")) return true;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsEditText(vg.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean hasDisallowedAncestorOrSelf(View v) {
        View cur = v;
        for (int step = 0; cur != null && step < 5; step++) {
            String cls = cur.getClass().getName().toLowerCase(Locale.ROOT);
            if (cls.contains("chat") || cls.contains("input") || cls.contains("comment")
                    || cls.contains("composer") || cls.contains("keyboard") || cls.contains("reply")
                    || cls.contains("sticker") || cls.contains("emoji") || cls.contains("search")) {
                return true;
            }
            try {
                if (cur.getId() != View.NO_ID) {
                    String idName = cur.getResources().getResourceEntryName(cur.getId()).toLowerCase(Locale.ROOT);
                    if (idName.contains("chat") || idName.contains("input") || idName.contains("edit")
                            || idName.contains("im_") || idName.contains("msg") || idName.contains("message")
                            || idName.contains("comment") || idName.contains("composer") || idName.contains("reply")
                            || idName.contains("keyboard") || idName.contains("sticker") || idName.contains("emoji")
                            || idName.contains("send")) {
                        return true;
                    }
                }
            } catch (Throwable t) {
                HerLog.w("HerNavStyler", "hasDisallowedAncestorOrSelf id failed", t);
            }
            ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return false;
    }

    private static int countRecognizedMainTabs(ViewGroup vg) {
        int recognized = 0;
        int cnt = vg.getChildCount();
        for (int i = 0; i < cnt; i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof LiquidDockOverlay) continue;
            String txt = extractLabel(ch).toLowerCase(Locale.ROOT).trim();
            String all = collectTabMetaLower(ch);
            if (all.contains("home") || all.contains("главн") || all.contains("for you")
                    || all.contains("beranda") || all.contains("inicio")
                    || all.contains("publish") || all.contains("create") || all.contains("camera") || all.contains("созда")
                    || all.contains("notification") || all.contains("inbox") || all.contains("входящ")
                    || all.contains("user") || all.contains("profile") || all.contains("profil") || all.contains("профил")
                    || all.contains("friend") || all.contains("друз") || all.contains("discover")
                    || all.contains("shop") || all.contains("магазин")
                    || "я".equals(txt) || "me".equals(txt) || "my".equals(txt)) {
                recognized++;
            }
        }
        return recognized;
    }

    private static boolean isImeVisible(Activity act) {
        if (act == null || act.getWindow() == null) return false;
        View decor = act.getWindow().getDecorView();
        if (decor == null) return false;
        int fullH = decor.getHeight();
        if (fullH <= 0) return false;
        Rect visible = new Rect();
        decor.getWindowVisibleDisplayFrame(visible);
        int obscured = fullH - visible.bottom;
        return obscured > fullH * 0.16f;
    }

    private static ViewGroup findBottomNavBar(ViewGroup root, Activity activity) {
        if (isImeVisible(activity)) return null;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        ViewGroup[] best = new ViewGroup[1];
        int[] bestScore = new int[]{0};
        scanNavCandidates(root, screenW, screenH, 0, best, bestScore);
        return best[0];
    }

    private static void scanNavCandidates(
            ViewGroup vg, int screenW, int screenH, int depth, ViewGroup[] best, int[] bestScore) {
        if (vg == null || depth > 14 || vg.getVisibility() != View.VISIBLE) return;
        int cnt = vg.getChildCount();
        if (cnt >= 4 && cnt <= 6) {
            int w = vg.getWidth();
            int h = vg.getHeight();
            if (w >= screenW * 0.72f && h > 0 && h <= screenH * 0.16f) {
                int[] loc = new int[2];
                vg.getLocationOnScreen(loc);
                if (loc[1] >= screenH * 0.76f) {
                    // NEVER latch onto chat composer, comment input bar, or any EditText container!
                    if (containsEditText(vg, 0) || hasDisallowedAncestorOrSelf(vg)) {
                        return;
                    }
                    int recognizedTabs = countRecognizedMainTabs(vg);
                    int clickable = 0;
                    int wideVisible = 0;
                    for (int i = 0; i < cnt; i++) {
                        View ch = vg.getChildAt(i);
                        if (ch.getVisibility() == View.VISIBLE && ch.getWidth() > 24) {
                            clickable++;
                            if (ch.getWidth() >= screenW / 10) wideVisible++;
                        }
                    }
                    float d = vg.getResources().getDisplayMetrics().density;
                    boolean structuralFiveTabBar = (cnt == 5 && wideVisible == 5
                            && w >= screenW * 0.86f
                            && h >= Math.round(38f * d) && h <= Math.round(115f * d)
                            && loc[1] >= screenH * 0.80f);
                    if (recognizedTabs < 2 && !structuralFiveTabBar) {
                        // Must contain TikTok's Home/Friends/Create/Inbox/Profile tabs or match the 5-slot full-width bottom bar
                        return;
                    }
                    int score = (recognizedTabs >= 2 ? 10 : 4) + recognizedTabs * 15;
                    String cls = vg.getClass().getName().toLowerCase(Locale.ROOT);
                    if (cls.contains("tab") || cls.contains("bottom") || cls.contains("nav")) score += 25;
                    String idName = "";
                    try {
                        if (vg.getId() != View.NO_ID) {
                            idName = vg.getResources().getResourceEntryName(vg.getId()).toLowerCase(Locale.ROOT);
                        }
                    } catch (Throwable t) {
                        HerLog.w("HerNavStyler", "scanNavCandidates id failed", t);
                    }
                    if (idName.contains("tab") || idName.contains("bottom") || idName.contains("nav")) score += 25;
                    if (clickable >= 4) score += 20;
                    if (score > bestScore[0]) {
                        bestScore[0] = score;
                        best[0] = vg;
                    }
                }
            }
        }
        for (int i = 0; i < cnt; i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof ViewGroup && !(ch instanceof LiquidDockOverlay)) {
                scanNavCandidates((ViewGroup) ch, screenW, screenH, depth + 1, best, bestScore);
            }
        }
    }

    // ---- Live Interactive Dock Preview for HerTok Studio ----

    public static View createInteractivePreview(Context ctx) {
        LiquidDockOverlay preview = new LiquidDockOverlay(ctx, true);
        preview.initPreviewSlots();
        return preview;
    }

    // ---- Authentic iPhone iOS 26 Liquid Glass / Split / MD3 Dock View ----

    public static final class LiquidDockOverlay extends View {
        private final boolean previewMode;
        private final float d;
        private WeakReference<Activity> hostAct = new WeakReference<>(null);
        private WeakReference<ViewGroup> hostBar = new WeakReference<>(null);
        private List<TabSlot> slots = new ArrayList<>();

        // Preview-only mock state
        private int previewActiveKind = TAB_HOME;

        // Active tab & anti-snap-back pending state
        private int activeKind = TAB_HOME;
        private int lastNotifiedKind = TAB_HOME;
        private int pendingKind = -1;
        private long pendingUntilMs = 0L;
        private int expectedSidePx = 0;
        private int expectedBotPx = 0;
        private int expectedHeightPx = 0;
        private String expectedMode = "ios_glass";
        private long lastSeekSyncMs = 0L;

        // Spring physics for the iPhone Liquid Glass droplet indicator
        private float dropletX = -1f;
        private float dropletVel = 0f;
        private float dropletTargetX = -1f;
        private float dragLift = 0f;
        private float createPressScale = 1f;
        private boolean fingerDown = false;
        private boolean dragging = false;
        private boolean downOnSplitPlus = false;
        private float downX = 0f;
        private float downY = 0f;
        private long lastFrameMs = 0L;
        private int lastHoverIndex = -1;

        // 2D Spring physics & metaball tear/re-merge state for iPhone Split "+"
        private float plusOffsetX = 0f;
        private float plusOffsetY = 0f;
        private float plusVelX = 0f;
        private float plusVelY = 0f;
        private float plusStartOffX = 0f;
        private float plusStartOffY = 0f;
        private boolean plusDraggedPastSlop = false;
        private boolean splitBridgeTorn = false;
        private float bridgeJoinFrac = 1f;

        // Cached geometry
        private final RectF mainPillRect = new RectF();
        private final RectF splitPlusRect = new RectF();
        private final RectF splitRestRect = new RectF();
        private final RectF dropletRect = new RectF();
        private final RectF bubbleRect = new RectF();
        private final RectF tempRect = new RectF();
        private final Path clipPath = new Path();
        private final Path iconPath = new Path();
        private final Path bridgePath = new Path();
        private final int[] scanLoc = new int[2];
        private int lastGlassActiveKind = -1;

        // Paints (pre-allocated, zero GC in onDraw)
        private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glossPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dropletFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dropletRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bmpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint bridgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint bridgeRimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private float cachedDropL = -1f, cachedDropT = -1f, cachedDropR = -1f, cachedDropB = -1f;
        private boolean cachedDropLight = false;
        private LinearGradient cachedDropFillShader;
        private LinearGradient cachedDropRimShader;

        private static final Typeface TF_LABEL_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);
        private static final Typeface TF_LABEL_NORM = Typeface.create("sans-serif", Typeface.NORMAL);

        // Cached shaped profile avatar (zero Bitmap allocations inside onDraw!)
        private Bitmap cachedSrcAvatar;
        private String cachedAvatarShape = "";
        private int cachedAvatarSizePx = 0;
        private Bitmap cachedShapedAvatar;

        // Cached surface shaders
        private float cachedGlassTop = -1f, cachedGlassBot = -1f;
        private boolean cachedGlassLight = false;
        private LinearGradient cachedSheenShader;
        private LinearGradient cachedRimShader;
        private boolean lastAdaptiveLight = false;

        private final ViewTreeObserver.OnGlobalLayoutListener layoutSyncListener = () -> syncVisibilityWithHost();

        private final Runnable pollRunnable = new Runnable() {
            @Override
            public void run() {
                if (!isAttachedToWindow()) return;
                syncVisibilityWithHost();
                syncSelectedFromNative();
                postDelayed(this, 220L);
            }
        };

        LiquidDockOverlay(Context ctx, boolean previewMode) {
            super(ctx);
            this.previewMode = previewMode;
            this.d = ctx.getResources().getDisplayMetrics().density;

            rimPaint.setStyle(Paint.Style.STROKE);
            dropletRimPaint.setStyle(Paint.Style.STROKE);
            bridgeRimPaint.setStyle(Paint.Style.STROKE);
            bridgePaint.setStyle(Paint.Style.FILL);
            iconStrokePaint.setStyle(Paint.Style.STROKE);
            iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
            iconStrokePaint.setStrokeJoin(Paint.Join.ROUND);

            labelPaint.setTextAlign(Paint.Align.CENTER);
            labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            badgePaint.setColor(0xFFFF3B30); // Apple iOS system red

            setWillNotDraw(false);
            if (previewMode) {
                setClickable(true);
            }
        }

        void initPreviewSlots() {
            slots.clear();
            slots.add(new TabSlot(null, TAB_HOME, HerLang.tr("Главная", "Home"), 0));
            slots.add(new TabSlot(null, TAB_FRIENDS, HerLang.tr("Друзья", "Friends"), 1));
            slots.add(new TabSlot(null, TAB_CREATE, "", 2));
            slots.add(new TabSlot(null, TAB_INBOX, HerLang.tr("Входящие", "Inbox"), 3));
            slots.add(new TabSlot(null, TAB_PROFILE, HerLang.tr("Профиль", "Profile"), 4));
            slots.get(3).hasBadge = true;
            slots.get(3).badgeCount = 99;
            activeKind = previewActiveKind;
            invalidate();
        }

        void setExpectedGeometry(int sidePx, int botPx, int heightPx, String mode) {
            this.expectedSidePx = sidePx;
            this.expectedBotPx = botPx;
            this.expectedHeightPx = heightPx;
            this.expectedMode = mode != null ? mode : "ios_glass";
        }

        void bindHost(Activity act, ViewGroup bar, List<TabSlot> visibleSlots) {
            this.hostAct = new WeakReference<>(act);
            this.hostBar = new WeakReference<>(bar);
            this.slots = visibleSlots;
            syncSelectedFromNative();
            invalidate();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (!previewMode) {
                syncVisibilityWithHost();
                postDelayed(pollRunnable, 200L);
                try {
                    getViewTreeObserver().addOnGlobalLayoutListener(layoutSyncListener);
                } catch (Throwable t) {
                    HerLog.w("HerNavStyler", "addOnGlobalLayoutListener failed", t);
                }
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(pollRunnable);
            HerGlassEngine.detachDockView(this);
            try {
                getViewTreeObserver().removeOnGlobalLayoutListener(layoutSyncListener);
            } catch (Throwable t) {
                HerLog.w("HerNavStyler", "removeOnGlobalLayoutListener failed", t);
            }
        }

        private void syncVisibilityOnly() {
            if (previewMode) return;
            ViewGroup bar = hostBar.get();
            Activity act = hostAct.get();
            boolean shouldShow = bar != null
                    && bar.isShown()
                    && bar.getVisibility() == View.VISIBLE
                    && bar.getWidth() > 0
                    && bar.getHeight() > 0
                    && bar.getAlpha() > 0.12f
                    && Math.abs(bar.getTranslationY()) < 10f * d
                    && !isImeVisible(act);
            int targetVis = shouldShow ? View.VISIBLE : View.GONE;
            if (getVisibility() != targetVis) {
                post(this::syncVisibilityWithHost);
                return;
            }
            if (shouldShow && bar != null) {
                int dy = (bar.getHeight() > 0 && getHeight() > 0) ? (bar.getBottom() - getBottom()) : 0;
                float ty = bar.getTranslationY() + dy;
                if (Math.abs(getTranslationY() - ty) > 0.5f) setTranslationY(ty);
                float a = bar.getAlpha();
                if (Math.abs(getAlpha() - a) > 0.02f) setAlpha(a);
            }
            sActiveDockVisible = shouldShow;
        }

        private void syncVisibilityWithHost() {
            if (previewMode) return;
            ViewGroup bar = hostBar.get();
            Activity act = hostAct.get();
            boolean shouldShow = bar != null
                    && bar.isShown()
                    && bar.getVisibility() == View.VISIBLE
                    && bar.getWidth() > 0
                    && bar.getHeight() > 0
                    && bar.getAlpha() > 0.12f
                    && Math.abs(bar.getTranslationY()) < 10f * d
                    && !isImeVisible(act);
            int targetVis = shouldShow ? View.VISIBLE : View.GONE;
            boolean visChanged = getVisibility() != targetVis;
            if (visChanged) {
                setVisibility(targetVis);
                if (!shouldShow) {
                    HerGlassEngine.pauseLiveBackdropFor(this);
                } else {
                    HerGlassEngine.onDockTabChanged(this);
                }
            }
            if (bar != null) {
                ViewGroup host = (bar.getParent() instanceof ViewGroup) ? (ViewGroup) bar.getParent() : null;
                muteNativeChildrenAndDivider(bar, host, true);
                if (expectedHeightPx > 0 && bar.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
                    boolean drifted = mlp.leftMargin != expectedSidePx
                            || mlp.rightMargin != expectedSidePx
                            || mlp.bottomMargin != expectedBotPx
                            || mlp.height != expectedHeightPx;
                    if (drifted) {
                        mlp.leftMargin = expectedSidePx;
                        mlp.rightMargin = expectedSidePx;
                        mlp.bottomMargin = expectedBotPx;
                        mlp.height = expectedHeightPx;
                        bar.setLayoutParams(mlp);
                        if (host != null) {
                            setLayoutParams(buildOverlayLayoutParams(host, bar, expectedHeightPx, expectedMode, d));
                        }
                    }
                }
                if (shouldShow) {
                    int dy = (bar.getHeight() > 0 && getHeight() > 0) ? (bar.getBottom() - getBottom()) : 0;
                    float ty = bar.getTranslationY() + dy;
                    if (Math.abs(getTranslationY() - ty) > 0.5f) setTranslationY(ty);
                    float a = bar.getAlpha();
                    if (Math.abs(getAlpha() - a) > 0.02f) setAlpha(a);
                }
            }
            sActiveDockVisible = shouldShow;
            if (expectedBotPx + expectedHeightPx > 0) {
                sActiveDockTopFromBottomPx = expectedBotPx + expectedHeightPx;
            }
            long now = SystemClock.uptimeMillis();
            boolean kindChanged = (activeKind != lastNotifiedKind);
            if (kindChanged) lastNotifiedKind = activeKind;
            if (act != null && (visChanged || kindChanged || now - lastSeekSyncMs > 380L)) {
                lastSeekSyncMs = now;
                HerSeekBar.syncSeekAndFeedClearance(act, false);
            }
        }

        private void syncSelectedFromNative() {
            if (previewMode || slots.isEmpty()) return;
            boolean badgeChanged = false;
            for (TabSlot s : slots) {
                if (s.nativeView == null) continue;
                boolean prevHas = s.hasBadge;
                int prevCnt = s.badgeCount;
                s.hasBadge = false;
                s.badgeCount = 0;
                if (s.kind == TAB_FRIENDS && HerTokConfig.isDockDmTabEnabled()) {
                    int dmNew = HerDmFeed.unwatchedCount();
                    if (dmNew > 0) {
                        s.hasBadge = true;
                        s.badgeCount = dmNew;
                    }
                } else {
                    detectBadge(s.nativeView, s, 0);
                }
                if (prevHas != s.hasBadge || prevCnt != s.badgeCount) badgeChanged = true;
            }
            long now = SystemClock.uptimeMillis();
            if (pendingKind >= 0 && now < pendingUntilMs) {
                activeKind = pendingKind;
                notifyActiveKind(activeKind);
                if (badgeChanged) invalidate();
                return;
            }
            pendingKind = -1;
            for (TabSlot s : slots) {
                if (s.kind == TAB_CREATE || s.nativeView == null) continue;
                if (isNativeTabSelected(s.nativeView)) {
                    notifyActiveKind(s.kind);
                    boolean kindSwitched = (activeKind != s.kind);
                    if (kindSwitched || badgeChanged) {
                        activeKind = s.kind;
                        if (kindSwitched) {
                            handleActiveTabSwitched(s.kind);
                        }
                        invalidate();
                    }
                    return;
                }
            }
            if (badgeChanged) invalidate();
        }

        static boolean isNativeTabSelected(View v) {
            if (v.isSelected()) return true;
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    View ch = vg.getChildAt(i);
                    if (ch.isSelected()) return true;
                    if (ch instanceof ViewGroup) {
                        ViewGroup g2 = (ViewGroup) ch;
                        for (int j = 0; j < g2.getChildCount(); j++) {
                            if (g2.getChildAt(j).isSelected()) return true;
                        }
                    }
                }
            }
            return false;
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            if (slots.isEmpty() || getWidth() <= 0 || getVisibility() != View.VISIBLE) {
                return super.onTouchEvent(event);
            }
            if (!previewMode) {
                ViewGroup bar = hostBar.get();
                if (bar == null || !bar.isShown() || isImeVisible(hostAct.get())) return false;
            }
            boolean handled = processDockTouch(event.getActionMasked(), event.getX(), event.getY());
            if (handled && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                ViewParent p = getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
            }
            return handled;
        }

        boolean handleHostTouch(View touchedView, ViewGroup bar, MotionEvent ev) {
            if (slots.isEmpty() || getWidth() <= 0 || getVisibility() != View.VISIBLE) return false;
            if (bar == null || !bar.isShown() || isImeVisible(hostAct.get())) return false;
            float x = ev.getX();
            float y = ev.getY();
            // Map coordinates from any nested native child view cleanly into bar-local coordinates
            View cur = touchedView;
            while (cur != null && cur != bar) {
                x += cur.getLeft() - cur.getScrollX();
                y += cur.getTop() - cur.getScrollY();
                ViewParent p = cur.getParent();
                cur = (p instanceof View) ? (View) p : null;
            }
            // Map from bar-local into overlay-local coordinates
            float ox = x + (bar.getLeft() - getLeft());
            float oy = y + (bar.getTop() - getTop());
            boolean handled = processDockTouch(ev.getActionMasked(), ox, oy);
            if (handled && ev.getActionMasked() == MotionEvent.ACTION_DOWN) {
                ViewParent p = bar.getParent();
                if (p != null) p.requestDisallowInterceptTouchEvent(true);
            }
            return handled;
        }

        private boolean isInSplitPlusZone(float x, float y, float slop) {
            return !splitPlusRect.isEmpty()
                    && x >= splitPlusRect.left - slop
                    && x <= splitPlusRect.right + slop
                    && y >= splitPlusRect.top - slop
                    && y <= splitPlusRect.bottom + slop;
        }

        private boolean isInMainPillZone(float x, float y, float slop) {
            return !mainPillRect.isEmpty()
                    && x >= mainPillRect.left - slop
                    && x <= mainPillRect.right + slop
                    && y >= mainPillRect.top - slop
                    && y <= mainPillRect.bottom + slop;
        }

        private float computeEdgeGapToSplitOrb() {
            if (mainPillRect.isEmpty() || splitPlusRect.isEmpty()) return 0f;
            float cx = splitPlusRect.centerX();
            float cy = splitPlusRect.centerY();
            float dxBox = Math.max(mainPillRect.left - cx, Math.max(0f, cx - mainPillRect.right));
            float dyBox = Math.max(mainPillRect.top - cy, Math.max(0f, cy - mainPillRect.bottom));
            float orbR = Math.min(splitPlusRect.width(), splitPlusRect.height()) * 0.5f;
            return Math.max(0f, (float) Math.hypot(dxBox, dyBox) - orbR);
        }

        private boolean processDockTouch(int action, float x, float y) {
            String mode = normalizeMode(HerTokConfig.getDesignMode());
            List<TabSlot> pillSlots = getMainPillSlots(mode);
            TabSlot splitPlus = getSplitPlusSlot(mode);
            computeLayoutRects(mode, pillSlots.size(), splitPlus != null);

            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    if (splitPlus != null && isInSplitPlusZone(x, y, 4f * d)) {
                        downX = x;
                        downY = y;
                        fingerDown = true;
                        dragging = false;
                        downOnSplitPlus = true;
                        plusDraggedPastSlop = false;
                        plusStartOffX = plusOffsetX;
                        plusStartOffY = plusOffsetY;
                        plusVelX = 0f;
                        plusVelY = 0f;
                        lastHoverIndex = -1;
                        createPressScale = 0.90f;
                        invalidate();
                        return true;
                    }
                    if (!isInMainPillZone(x, y, 2f * d)) {
                        // Touches outside pills/gap pass straight through to the TikTok feed!
                        return false;
                    }
                    downX = x;
                    downY = y;
                    fingerDown = true;
                    dragging = false;
                    downOnSplitPlus = false;
                    lastHoverIndex = -1;
                    int downIdx = findPillIndexAt(x, pillSlots.size());
                    if (downIdx >= 0 && downIdx < pillSlots.size()) {
                        TabSlot hit = pillSlots.get(downIdx);
                        if (hit.kind == TAB_CREATE) {
                            createPressScale = 0.88f;
                        } else {
                            dropletTargetX = slotCenterX(downIdx, pillSlots.size());
                            lastHoverIndex = downIdx;
                        }
                        invalidate();
                    }
                    return true;

                case MotionEvent.ACTION_MOVE:
                    if (!fingerDown) return false;
                    if (downOnSplitPlus) {
                        float rawDx = x - downX;
                        float rawDy = y - downY;
                        float dist = (float) Math.hypot(rawDx, rawDy);
                        if (dist > 8f * d) {
                            plusDraggedPastSlop = true;
                        }
                        if (plusDraggedPastSlop) {
                            plusOffsetX = clamp(plusStartOffX + rawDx, -54f * d, 14f * d);
                            plusOffsetY = clamp(plusStartOffY + rawDy, -30f * d, 14f * d);
                            createPressScale = 0.95f;
                            computeLayoutRects(mode, pillSlots.size(), true);
                            float gap = computeEdgeGapToSplitOrb();
                            if (!splitBridgeTorn && gap > 25.5f * d) {
                                splitBridgeTorn = true;
                                if (HerTokConfig.isHapticsEnabled()) {
                                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                                }
                            } else if (splitBridgeTorn && gap < 16.5f * d) {
                                splitBridgeTorn = false;
                                if (HerTokConfig.isHapticsEnabled()) {
                                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                                }
                            }
                        } else {
                            createPressScale = isInSplitPlusZone(x, y, 12f * d) ? 0.90f : 1.0f;
                        }
                        invalidate();
                        return true;
                    }
                    if (Math.abs(x - downX) > 10f * d) {
                        dragging = true;
                    }
                    if (dragging && mainPillRect.width() > 0f && !pillSlots.isEmpty()) {
                        int idx = findPillIndexAt(x, pillSlots.size());
                        if (idx >= 0 && idx < pillSlots.size()) {
                            TabSlot hit = pillSlots.get(idx);
                            if (hit.kind != TAB_CREATE) {
                                dropletTargetX = clamp(x,
                                        mainPillRect.left + pillSlotWidth(pillSlots.size()) * 0.5f,
                                        mainPillRect.right - pillSlotWidth(pillSlots.size()) * 0.5f);
                                if (idx != lastHoverIndex) {
                                    lastHoverIndex = idx;
                                    if (HerTokConfig.isHapticsEnabled()) {
                                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                                    }
                                }
                                invalidate();
                            }
                        }
                    }
                    return true;

                case MotionEvent.ACTION_UP:
                    if (!fingerDown) return false;
                    fingerDown = false;
                    createPressScale = 1f;
                    if (downOnSplitPlus) {
                        downOnSplitPlus = false;
                        boolean wasTap = !plusDraggedPastSlop && isInSplitPlusZone(x, y, 12f * d);
                        plusDraggedPastSlop = false;
                        dragging = false;
                        if (wasTap && splitPlus != null) {
                            triggerSlot(splitPlus);
                        }
                        invalidate();
                        return true;
                    }
                    int upIdx = findPillIndexAt(x, pillSlots.size());
                    if (upIdx >= 0 && upIdx < pillSlots.size() && isInMainPillZone(x, y, 12f * d)) {
                        TabSlot hit = pillSlots.get(upIdx);
                        if (hit.kind == TAB_CREATE && dragging) {
                            snapTargetToActive(pillSlots);
                        } else {
                            triggerSlot(hit);
                        }
                    } else {
                        snapTargetToActive(pillSlots);
                    }
                    dragging = false;
                    invalidate();
                    return true;

                case MotionEvent.ACTION_CANCEL:
                    if (!fingerDown) return false;
                    fingerDown = false;
                    dragging = false;
                    downOnSplitPlus = false;
                    plusDraggedPastSlop = false;
                    createPressScale = 1f;
                    snapTargetToActive(pillSlots);
                    invalidate();
                    return true;
                default:
                    return false;
            }
        }

        private void handleActiveTabSwitched(int newKind) {
            if (previewMode) return;
            if (!HerTokConfig.isGlassEnabledForTab(newKind)) {
                HerGlassEngine.pauseLiveBackdropFor(this);
            } else {
                HerGlassEngine.onDockTabChanged(this);
            }
        }

        private void triggerSlot(TabSlot slot) {
            if (HerTokConfig.isHapticsEnabled()) {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            }
            if (slot.kind == TAB_FRIENDS && HerTokConfig.isDockDmTabEnabled() && !previewMode) {
                final Activity fAct = hostAct.get();
                if (fAct != null && !fAct.isFinishing()) {
                    final TabSlot fSlot = slot;
                    HerDmFeed.showFullscreenFeed(fAct, () -> {
                        if (fSlot.nativeView != null) {
                            try {
                                activeKind = TAB_FRIENDS;
                                notifyActiveKind(TAB_FRIENDS);
                                pendingKind = TAB_FRIENDS;
                                pendingUntilMs = SystemClock.uptimeMillis() + 460L;
                                fSlot.nativeView.performClick();
                                invalidate();
                            } catch (Throwable t) {
                                HerLog.w("HerNavStyler", "dm tab performClick failed", t);
                            }
                        }
                    });
                    return;
                }
            }
            if (slot.kind != TAB_CREATE) {
                boolean switched = (activeKind != slot.kind);
                activeKind = slot.kind;
                notifyActiveKind(slot.kind);
                if (previewMode) {
                    previewActiveKind = slot.kind;
                } else {
                    pendingKind = slot.kind;
                    pendingUntilMs = SystemClock.uptimeMillis() + 460L;
                    if (switched) {
                        handleActiveTabSwitched(slot.kind);
                    }
                }
            }
            if (!previewMode && slot.nativeView != null) {
                try {
                    slot.nativeView.performClick();
                } catch (Throwable t) {
                    HerLog.w("HerNavStyler", "slot performClick failed", t);
                }
                final Activity fAct = hostAct.get();
                if (fAct != null) {
                    postDelayed(() -> {
                        HerSeekBar.syncSeekAndFeedClearance(fAct, false);
                        HerTokAccent.applyActivityAccentDebounced(fAct);
                        if (HerTokConfig.isGlassEnabledForTab(activeKind)) {
                            HerGlassEngine.onDockTabChanged(LiquidDockOverlay.this);
                        }
                    }, 70L);
                }
            }
        }

        private List<TabSlot> getMainPillSlots(String mode) {
            if (!"ios_split".equals(mode)) return slots;
            List<TabSlot> main = new ArrayList<>();
            for (TabSlot s : slots) {
                if (s.kind != TAB_CREATE) main.add(s);
            }
            return main.isEmpty() ? slots : main;
        }

        private TabSlot getSplitPlusSlot(String mode) {
            if (!"ios_split".equals(mode)) return null;
            for (TabSlot s : slots) {
                if (s.kind == TAB_CREATE) return s;
            }
            return null;
        }

        private void computeLayoutRects(String mode, int mainCount, boolean hasSplitPlus) {
            float w = getWidth();
            float h = getHeight();
            boolean padPreview = previewMode && !"md3".equals(mode) && !"minimal".equals(mode);
            boolean splitMode = "ios_split".equals(mode);
            float padH = splitMode
                    ? (previewMode ? 6f * d : 16f * d)
                    : (padPreview ? 6f * d : 0f);
            float topHeadroom = previewMode ? 0f : calcTopHeadroomPx(mode, d);
            float padV = padPreview ? 4f * d : 1.5f * d;
            float dockTop = topHeadroom + padV;
            float dockBot = Math.max(dockTop + 20f * d, h - padV);
            float dockH = dockBot - dockTop;
            if (hasSplitPlus) {
                float plusSize = Math.min(dockH, 54f * d);
                float gap = 8.0f * d;
                mainPillRect.set(padH, dockTop, Math.max(padH + 40f * d, w - padH - plusSize - gap), dockBot);
                float plusTop = dockTop + (dockH - plusSize) * 0.5f;
                splitRestRect.set(w - padH - plusSize, plusTop, w - padH, plusTop + plusSize);
                splitPlusRect.set(
                        splitRestRect.left + plusOffsetX,
                        splitRestRect.top + plusOffsetY,
                        splitRestRect.right + plusOffsetX,
                        splitRestRect.bottom + plusOffsetY);
            } else {
                mainPillRect.set(padH, dockTop, w - padH, dockBot);
                splitRestRect.setEmpty();
                splitPlusRect.setEmpty();
            }
        }

        private float pillSlotWidth(int count) {
            float inset = 6.5f * d;
            return Math.max(1f, (mainPillRect.width() - inset * 2f) / Math.max(1, count));
        }

        private float slotCenterX(int index, int count) {
            float inset = 6.5f * d;
            float sw = pillSlotWidth(count);
            return mainPillRect.left + inset + sw * (index + 0.5f);
        }

        private int findPillIndexAt(float x, int count) {
            if (count <= 0) return -1;
            float inset = 6.5f * d;
            float rel = x - (mainPillRect.left + inset);
            int idx = (int) Math.floor(rel / pillSlotWidth(count));
            return Math.max(0, Math.min(count - 1, idx));
        }

        private void snapTargetToActive(List<TabSlot> pillSlots) {
            for (int i = 0; i < pillSlots.size(); i++) {
                if (pillSlots.get(i).kind == activeKind) {
                    dropletTargetX = slotCenterX(i, pillSlots.size());
                    return;
                }
            }
        }

        private boolean isLightSurfaceContext() {
            if (previewMode) {
                HerTokTheme th = HerTokTheme.resolve(getContext());
                return th.isLight;
            }
            // Home & Friends video tabs stay dark unless live glass is active over a very bright video strip
            if (activeKind == TAB_HOME || activeKind == TAB_FRIENDS) {
                if (HerTokConfig.isGlassEnabledForTab(activeKind) && HerGlassEngine.getBackdropBitmap() != null) {
                    float lum = HerGlassEngine.getBackdropLuminance();
                    if (!lastAdaptiveLight && lum > 0.72f) lastAdaptiveLight = true;
                    else if (lastAdaptiveLight && lum < 0.56f) lastAdaptiveLight = false;
                    return lastAdaptiveLight;
                }
                lastAdaptiveLight = false;
                return false;
            }
            // On Inbox & Profile: find the TOPMOST visible full-width opaque surface covering the dock area
            // (TikTok's white Inbox/Profile fragment sits above MainActivity's black video root!).
            Activity act = hostAct.get();
            if (act != null && act.getWindow() != null) {
                View decor = act.getWindow().getDecorView();
                int screenW = getResources().getDisplayMetrics().widthPixels;
                getLocationOnScreen(scanLoc);
                int dockTopY = scanLoc[1] + calcTopHeadroomPx(expectedMode, d);
                int dockBotY = scanLoc[1] + Math.max(1, getHeight());
                int[] foundColor = new int[]{0};
                boolean[] hasFound = new boolean[]{false};
                findTopmostOpaqueColorAtDock(decor, this, hostBar.get(), screenW, dockTopY, dockBotY, 0, foundColor, hasFound);
                if (hasFound[0]) {
                    int c = foundColor[0];
                    double lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                    if (lum < 0.44) {
                        lastAdaptiveLight = false;
                        return false;
                    }
                    if (lum > 0.58) {
                        lastAdaptiveLight = true;
                        return true;
                    }
                }
            }
            int night = getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            boolean res = night != Configuration.UI_MODE_NIGHT_YES;
            lastAdaptiveLight = res;
            return res;
        }

        private void findTopmostOpaqueColorAtDock(
                View v, View skipSelf, View skipBar, int screenW, int dockTopY, int dockBotY,
                int depth, int[] outColor, boolean[] outFound) {
            if (v == null || v == skipSelf || v == skipBar || depth > 14
                    || v.getVisibility() != View.VISIBLE || v.getAlpha() < 0.85f) return;
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) return;

            if (w >= screenW * 0.68f && h >= 80) {
                Drawable bg = v.getBackground();
                if (bg instanceof ColorDrawable) {
                    int c = ((ColorDrawable) bg).getColor();
                    if (Color.alpha(c) >= 210) {
                        v.getLocationOnScreen(scanLoc);
                        int top = scanLoc[1];
                        int bot = top + h;
                        if (top <= dockBotY && bot >= dockTopY - Math.round(120 * d)) {
                            outColor[0] = c;
                            outFound[0] = true;
                        }
                    }
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup vg = (ViewGroup) v;
                for (int i = 0; i < vg.getChildCount(); i++) {
                    findTopmostOpaqueColorAtDock(vg.getChildAt(i), skipSelf, skipBar, screenW, dockTopY, dockBotY,
                            depth + 1, outColor, outFound);
                }
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 4 || h <= 4 || slots.isEmpty()) return;

            String mode = normalizeMode(HerTokConfig.getDesignMode());
            List<TabSlot> pillSlots = getMainPillSlots(mode);
            TabSlot splitPlus = getSplitPlusSlot(mode);
            computeLayoutRects(mode, pillSlots.size(), splitPlus != null);

            boolean lightBg = isLightSurfaceContext();
            boolean isMd3 = "md3".equals(mode);
            boolean isMinimal = "minimal".equals(mode);
            boolean isCompact = "compact".equals(mode);
            boolean isLiquidGlass = !isMd3 && !isMinimal;
            boolean showLabels = !isCompact && !isMinimal && HerTokConfig.isDockLabels();
            HerStylePackManager.StylePack stylePack = HerStylePackManager.getActive(getContext());
            float customRad = Math.min(mainPillRect.height() * 0.5f,
                    (stylePack != null && stylePack.cornerDockDp >= 0 ? stylePack.cornerDockDp : HerTokConfig.getGlassRadiusDp()) * d);
            float pillRad = isMinimal
                    ? Math.min(mainPillRect.height() * 0.5f, 16 * d)
                    : (isMd3 ? Math.min(mainPillRect.height() * 0.5f, 24 * d)
                            : mainPillRect.height() * 0.50f);
            float scrollFluid = 0f;
            float scrollDir = 0f;

            // Step indicator physics: calm static interpolation for Material You, fluid spring for iOS 26 Liquid Glass
            int activeIdx = -1;
            for (int i = 0; i < pillSlots.size(); i++) {
                if (pillSlots.get(i).kind == activeKind) {
                    activeIdx = i;
                    break;
                }
            }
            if (!dragging && activeIdx >= 0) {
                dropletTargetX = slotCenterX(activeIdx, pillSlots.size());
            }
            if (dropletX < 0f && dropletTargetX >= 0f) {
                dropletX = dropletTargetX;
                dropletVel = 0f;
            }
            long now = SystemClock.uptimeMillis();
            float dt = lastFrameMs == 0L ? 0.016f : clamp((now - lastFrameMs) / 1000f, 0.004f, 0.032f);
            lastFrameMs = now;

            boolean animating = false;
            if (dropletTargetX >= 0f) {
                float disp = dropletTargetX - dropletX;
                if (isMd3 || isMinimal) {
                    // Material You & Minimal: crisp, static-feeling non-bouncy M3 transition
                    dropletVel = 0f;
                    if (Math.abs(disp) > 0.6f) {
                        dropletX += disp * Math.min(1f, dt * 22f);
                        animating = true;
                    } else {
                        dropletX = dropletTargetX;
                    }
                } else {
                    // iOS 26 Liquid Glass: supple liquid droplet spring
                    float stiffness = dragging ? 440f : 280f;
                    float damping = dragging ? 32f : 21f;
                    float acc = disp * stiffness - dropletVel * damping;
                    dropletVel += acc * dt;
                    dropletX += dropletVel * dt;
                    if (Math.abs(disp) > 0.35f || Math.abs(dropletVel) > 2.0f) {
                        animating = true;
                    } else {
                        dropletX = dropletTargetX;
                        dropletVel = 0f;
                    }
                }
            }
            float targetLift = (fingerDown && isLiquidGlass) ? 1f : 0f;
            if (Math.abs(dragLift - targetLift) > 0.01f) {
                dragLift += (targetLift - dragLift) * Math.min(1f, dt * 16f);
                animating = true;
            } else {
                dragLift = targetLift;
            }

            // 2D spring back + metaball tear/re-merge animation for draggable iPhone Split "+"
            if (splitPlus != null) {
                if (!downOnSplitPlus && (Math.abs(plusOffsetX) > 0.25f || Math.abs(plusOffsetY) > 0.25f
                        || Math.abs(plusVelX) > 1.5f || Math.abs(plusVelY) > 1.5f)) {
                    float stiffness = 320f;
                    float damping = 18f;
                    float ax = -plusOffsetX * stiffness - plusVelX * damping;
                    float ay = -plusOffsetY * stiffness - plusVelY * damping;
                    plusVelX += ax * dt;
                    plusVelY += ay * dt;
                    plusOffsetX += plusVelX * dt;
                    plusOffsetY += plusVelY * dt;
                    computeLayoutRects(mode, pillSlots.size(), true);
                    float gapNow = computeEdgeGapToSplitOrb();
                    if (splitBridgeTorn && gapNow < 16.5f * d) {
                        splitBridgeTorn = false;
                        if (HerTokConfig.isHapticsEnabled()) {
                            performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        }
                    }
                    animating = true;
                } else if (!downOnSplitPlus) {
                    if (plusOffsetX != 0f || plusOffsetY != 0f) {
                        plusOffsetX = 0f;
                        plusOffsetY = 0f;
                        plusVelX = 0f;
                        plusVelY = 0f;
                        splitBridgeTorn = false;
                        computeLayoutRects(mode, pillSlots.size(), true);
                    }
                }
                float targetJoin = splitBridgeTorn ? 0f : 1f;
                if (Math.abs(bridgeJoinFrac - targetJoin) > 0.01f) {
                    bridgeJoinFrac += (targetJoin - bridgeJoinFrac) * Math.min(1f, dt * 18f);
                    animating = true;
                } else {
                    bridgeJoinFrac = targetJoin;
                }
            } else {
                plusOffsetX = 0f;
                plusOffsetY = 0f;
                plusVelX = 0f;
                plusVelY = 0f;
                splitBridgeTorn = false;
                bridgeJoinFrac = 1f;
            }

            // 1-3. Live GPU Liquid Glass (per-surface toggle!) vs Opaque Panel (zero capture!) vs MD3/Minimal
            final HerTokTheme th = HerTokTheme.resolve(getContext());
            final boolean glassActiveHere = isLiquidGlass && HerTokConfig.isGlassEnabledForTab(activeKind);
            final boolean activeDropletOn = HerTokConfig.isGlassActiveDropletEnabled();
            final float speedStretch = (isLiquidGlass && activeDropletOn && (fingerDown || Math.abs(dropletVel) > 6f))
                    ? clamp(Math.abs(dropletVel) * 0.00028f, 0f, 0.22f) : 0f;
            final float liftBoost = (isLiquidGlass && activeDropletOn)
                    ? (dragLift * 0.10f) : 0f;
            final boolean hasSplitOrb = splitPlus != null && !splitPlusRect.isEmpty();

            if (!previewMode && lastGlassActiveKind != activeKind) {
                lastGlassActiveKind = activeKind;
                if (glassActiveHere) {
                    HerGlassEngine.onDockTabChanged(this);
                } else {
                    HerGlassEngine.pauseLiveBackdropFor(this);
                }
            }

            if (isLiquidGlass) {
                if (dropletX >= 0f && !pillSlots.isEmpty()) {
                    float sw = pillSlotWidth(pillSlots.size());
                    float dw = Math.min(sw - 6f * d, Math.min(58f * d, sw * (0.86f + speedStretch + liftBoost)));
                    float dh = mainPillRect.height() - ((showLabels ? 6.5f : 9.5f) - dragLift * 7.0f) * d;
                    float liftY = -(dragLift * 4.5f * d);
                    float dcy = mainPillRect.centerY() + liftY;
                    float left = clamp(dropletX - dw * 0.5f, mainPillRect.left + 4.0f * d, mainPillRect.right - 4.0f * d - dw);
                    dropletRect.set(left, dcy - dh * 0.5f, left + dw, dcy + dh * 0.5f);
                } else {
                    dropletRect.setEmpty();
                }

                if (!glassActiveHere) {
                    // Liquid Glass disabled on this tab: ZERO background capture (keeps device cool!) + ordinary opaque panel
                    if (!previewMode) {
                        HerGlassEngine.pauseLiveBackdropFor(this);
                    }
                    drawOpaqueDockBar(canvas, mainPillRect, pillRad, lightBg);
                    if (hasSplitOrb) {
                        drawOpaqueDockBar(canvas, splitPlusRect, splitPlusRect.height() * 0.5f, lightBg);
                    }
                    if (activeDropletOn && !dropletRect.isEmpty()) {
                        dropletFillPaint.setShader(null);
                        dropletFillPaint.setColor(lightBg ? 0x16000000 : 0x1EFFFFFF);
                        canvas.drawRoundRect(dropletRect, dropletRect.height() * 0.5f, dropletRect.height() * 0.5f, dropletFillPaint);
                    }
                    drawSplitPlusAndAllTabs(canvas, th, pillSlots, hasSplitOrb, lightBg, false, false, showLabels, false);
                } else {
                    // Live GPU Liquid Glass (RenderNode behind-tree + AGSL refraction + rainbow + blur + metaball + droplet!)
                    if (previewMode) {
                        HerGlassEngine.drawPreviewBackdrop(canvas, w, h, d, lightBg);
                    }
                    final boolean allowVideoCapture = (activeKind == TAB_HOME || activeKind == TAB_FRIENDS);

                    RectF orbRect = null;
                    float orbRad = 0f;
                    boolean hasOrb = false;
                    float morphK = 0f;
                    if (hasSplitOrb) {
                        orbRect = splitPlusRect;
                        orbRad = Math.min(splitPlusRect.width(), splitPlusRect.height()) * 0.5f;
                        hasOrb = true;
                        float edgeGap = computeEdgeGapToSplitOrb();
                        float stretchFrac = clamp((edgeGap - 5.5f * d) / (20f * d), 0f, 1f);
                        morphK = ((26f + stretchFrac * 34f + (1f - createPressScale) * 40f) * d) * bridgeJoinFrac;
                    } else if (activeDropletOn && !dropletRect.isEmpty()
                            && (dragLift > 0.02f || Math.abs(dropletVel) > 15f)) {
                        orbRect = dropletRect;
                        orbRad = dropletRect.height() * 0.5f;
                        hasOrb = true;
                        morphK = (12f + dragLift * 12f) * d;
                    }
                    final RectF fOrbRect = orbRect;
                    final float fOrbRad = orbRad;
                    final boolean fHasOrb = hasOrb;
                    final float fMorphK = morphK;

                    final float glideEnergy = clamp(Math.max(dragging ? dragLift : 0f, Math.abs(dropletVel) / 420f), 0f, 1f);
                    final boolean wantOpticalBubble = activeDropletOn && !dropletRect.isEmpty()
                            && (dragging || Math.abs(dropletVel) > 22f);

                    HerGlassEngine.ContentDrawer dockContent = targetCanvas -> {
                        boolean liveRendered = HerGlassEngine.drawLiveGlassDock(
                                targetCanvas, LiquidDockOverlay.this, hostBar.get(),
                                w, h, d,
                                mainPillRect, pillRad,
                                fOrbRect, fOrbRad, fHasOrb, fMorphK,
                                lightBg, previewMode, allowVideoCapture);
                        if (!liveRendered) {
                            HerGlassEngine.drawSimpleFallbackGlass(targetCanvas, mainPillRect, pillRad, lightBg, d);
                            if (hasSplitOrb) {
                                if (bridgeJoinFrac > 0.02f) {
                                    drawFallbackLiquidBridge(targetCanvas, lightBg);
                                }
                                HerGlassEngine.drawSimpleFallbackGlass(
                                        targetCanvas, splitPlusRect, splitPlusRect.height() * 0.5f, lightBg, d);
                            }
                        }
                        if (activeDropletOn && !dropletRect.isEmpty() && !wantOpticalBubble) {
                            drawRestingGlassDroplet(targetCanvas, dropletRect, lightBg);
                        }
                        drawSplitPlusAndAllTabs(targetCanvas, th, pillSlots, hasSplitOrb, lightBg, false, false, showLabels, true);
                    };

                    if (wantOpticalBubble) {
                        float padX = (2.5f + glideEnergy * 3.5f) * d;
                        float padY = (1.5f + glideEnergy * 2.5f) * d;
                        bubbleRect.set(
                                clamp(dropletRect.left - padX, 1f, w - 8f),
                                clamp(dropletRect.top - padY, 1f, h - 8f),
                                clamp(dropletRect.right + padX, 8f, w - 1f),
                                clamp(dropletRect.bottom + padY, 8f, h - 1f));
                        float magnify = 1.0f + 0.13f * Math.max(0.35f, glideEnergy);
                        boolean bubbleDrawn = HerGlassEngine.drawDockWithOpticalDroplet(
                                canvas, this, w, h, d, bubbleRect, magnify, glideEnergy, lightBg, dockContent);
                        if (!bubbleDrawn) {
                            dockContent.draw(canvas);
                            drawRestingGlassDroplet(canvas, dropletRect, lightBg);
                        }
                    } else {
                        dockContent.draw(canvas);
                    }
                }
            } else {
                // Static Pixel Material You 3 & Minimal modes (zero background capture!)
                if (!previewMode) {
                    HerGlassEngine.pauseLiveBackdropFor(this);
                }
                if (isMinimal) {
                    drawMinimalBarSurface(canvas, mainPillRect, pillRad, lightBg);
                } else {
                    drawMd3BarSurface(canvas, mainPillRect, pillRad, lightBg);
                }
                if (dropletX >= 0f && !pillSlots.isEmpty()) {
                    float sw = pillSlotWidth(pillSlots.size());
                    if (isMinimal) {
                        float barW = Math.min(20f * d, sw * 0.36f);
                        float barH = 2.6f * d;
                        float bx = clamp(dropletX - barW * 0.5f,
                                mainPillRect.left + 8 * d, mainPillRect.right - 8 * d - barW);
                        float by = mainPillRect.bottom - 8.5f * d;
                        dropletRect.set(bx, by, bx + barW, by + barH);
                        dropletFillPaint.setShader(null);
                        dropletFillPaint.setColor(th.primaryAccent);
                        canvas.drawRoundRect(dropletRect, barH * 0.5f, barH * 0.5f, dropletFillPaint);
                    } else {
                        float dw = Math.min(sw - 6 * d, 64f * d);
                        float dh = showLabels ? 32f * d : Math.min(mainPillRect.height() - 12 * d, 38f * d);
                        float dcy = showLabels
                                ? (mainPillRect.top + 8f * d + dh * 0.5f)
                                : mainPillRect.centerY();
                        float left = clamp(dropletX - dw * 0.5f, mainPillRect.left + 4 * d, mainPillRect.right - 4 * d - dw);
                        dropletRect.set(left, dcy - dh * 0.5f, left + dw, dcy + dh * 0.5f);
                        dropletFillPaint.setShader(null);
                        dropletFillPaint.setColor(th.secondaryContainer);
                        canvas.drawRoundRect(dropletRect, dh * 0.5f, dh * 0.5f, dropletFillPaint);
                    }
                }
                drawSplitPlusAndAllTabs(canvas, th, pillSlots, false, lightBg, isMd3, isMinimal, showLabels, false);
            }

            if (animating) {
                postInvalidateOnAnimation();
            }
        }

        private void drawSplitPlusAndAllTabs(
                Canvas canvas, HerTokTheme th, List<TabSlot> pillSlots, boolean hasSplitOrb,
                boolean lightBg, boolean isMd3, boolean isMinimal, boolean showLabels, boolean isLiveGlass) {
            if (hasSplitOrb) {
                canvas.save();
                float pcx = splitPlusRect.centerX();
                float pcy = splitPlusRect.centerY();
                canvas.scale(createPressScale, createPressScale, pcx, pcy);
                int plusColor = lightBg ? 0xFF11141C : 0xFFFFFFFF;
                float plusBox = 20f * d;
                HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_PLUS,
                        pcx - plusBox * 0.5f, pcy - plusBox * 0.5f, plusBox,
                        plusColor, false, 2.1f * d);
                canvas.restore();
            }

            int activeIconColor = isMinimal
                    ? th.primaryAccent
                    : (isMd3
                            ? th.onSecondaryContainer
                            : (lightBg ? 0xFF11151E : 0xFFFFFFFF));
            int inactiveIconColor = isMinimal
                    ? (lightBg ? 0x8012151C : 0x85FFFFFF)
                    : (isMd3
                            ? th.textSecondary
                            : (lightBg ? 0xB8181D27 : 0xC8FFFFFF));
            float iconPx = HerTokConfig.getDockIconSizeDp() * d;
            float iconR = iconPx * 0.48f;

            for (int i = 0; i < pillSlots.size(); i++) {
                TabSlot slot = pillSlots.get(i);
                float cx = slotCenterX(i, pillSlots.size());
                boolean selected = (slot.kind == activeKind);
                float iconCy;
                if (isMd3 && showLabels && slot.kind != TAB_CREATE) {
                    iconCy = mainPillRect.top + 8f * d + 15f * d;
                } else if (isMinimal && slot.kind != TAB_CREATE) {
                    iconCy = mainPillRect.centerY() - 2.2f * d;
                } else if (showLabels && slot.kind != TAB_CREATE) {
                    iconCy = mainPillRect.top + mainPillRect.height() * 0.37f;
                } else {
                    iconCy = mainPillRect.centerY();
                }

                int color = selected ? activeIconColor : inactiveIconColor;
                int secColor = isMinimal
                        ? (selected
                                ? HerVectorIcons.deriveSecondary(th.primaryAccent, 0.90f)
                                : HerVectorIcons.deriveSecondary(th.primaryAccent, 0.72f))
                        : HerVectorIcons.deriveSecondary(color, isMd3 ? 0.36f : 0.42f);
                float scale = (slot.kind == TAB_CREATE)
                        ? createPressScale
                        : (selected ? (1.06f + dragLift * 0.06f) : 1.0f);

                canvas.save();
                canvas.scale(scale, scale, cx, iconCy);
                drawTabIcon(canvas, slot.kind, cx, iconCy, iconR, color, secColor, selected, lightBg, isMd3, isMinimal);
                canvas.restore();

                // Crisp iOS 26 count pill (99+) or subtle dot badge
                if (slot.hasBadge && slot.kind != TAB_CREATE) {
                    if (!isMd3 && !isMinimal && slot.badgeCount > 0) {
                        String bTxt = slot.badgeCount >= 99 ? "99+" : String.valueOf(slot.badgeCount);
                        labelPaint.setTypeface(TF_LABEL_BOLD);
                        labelPaint.setTextSize(8.8f * d);
                        float tw = labelPaint.measureText(bTxt);
                        float bw = Math.max(15.5f * d, tw + 8.5f * d);
                        float bh = 14.5f * d;
                        float bcx = cx + iconR * 0.96f;
                        float bcy = iconCy - iconR * 0.68f;
                        tempRect.set(bcx - bw * 0.5f, bcy - bh * 0.5f, bcx + bw * 0.5f, bcy + bh * 0.5f);
                        iconFillPaint.setColor(lightBg ? 0xE6B0B6C2 : 0xE2303644);
                        canvas.drawRoundRect(tempRect, bh * 0.5f, bh * 0.5f, iconFillPaint);
                        iconStrokePaint.setColor(lightBg ? 0xD8FFFFFF : 0x58FFFFFF);
                        iconStrokePaint.setStrokeWidth(Math.max(1f, 0.7f * d));
                        canvas.drawRoundRect(tempRect, bh * 0.5f, bh * 0.5f, iconStrokePaint);
                        labelPaint.setColor(0xFFFFFFFF);
                        Paint.FontMetrics fm = labelPaint.getFontMetrics();
                        float by = bcy - (fm.ascent + fm.descent) * 0.5f;
                        canvas.drawText(bTxt, bcx, by, labelPaint);
                    } else {
                        float bx = cx + iconR * 0.85f;
                        float by = iconCy - iconR * 0.72f;
                        int ringCol = isMd3 ? th.surfaceCard : (lightBg ? 0xFFF4F6FB : 0xFF14161D);
                        iconFillPaint.setColor(ringCol);
                        canvas.drawCircle(bx, by, 4.4f * d, iconFillPaint);
                        canvas.drawCircle(bx, by, 3.1f * d, badgePaint);
                    }
                }

                // Crisp SF / M3 label below icon
                String drawLabel = labelForKind(slot.kind, slot.label);
                if (showLabels && drawLabel != null && !drawLabel.isEmpty() && slot.kind != TAB_CREATE) {
                    int labelCol = isMd3
                            ? (selected ? th.textPrimary : th.textSecondary)
                            : color;
                    labelPaint.setColor(labelCol);
                    labelPaint.setTextSize(10.0f * d);
                    labelPaint.setTypeface(selected ? TF_LABEL_BOLD : TF_LABEL_NORM);
                    float ly = mainPillRect.bottom - 7.5f * d;
                    canvas.drawText(drawLabel, cx, ly, labelPaint);
                }
            }
        }

        /** Ordinary opaque panel drawn when Liquid Glass is disabled for this tab (zero capture, zero reflection, zero rainbow). */
        private void drawOpaqueDockBar(Canvas canvas, RectF rect, float radius, boolean lightBg) {
            shadowPaint.setColor(lightBg ? 0x16000000 : 0x42000000);
            tempRect.set(rect.left + 1f * d, rect.top + 2.5f * d, rect.right - 1f * d, rect.bottom + 3.5f * d);
            canvas.drawRoundRect(tempRect, radius, radius, shadowPaint);

            bgPaint.setShader(null);
            bgPaint.setColor(lightBg ? 0xFFF2F4F8 : 0xFF151820);
            canvas.drawRoundRect(rect, radius, radius, bgPaint);

            rimPaint.setShader(null);
            rimPaint.setStrokeWidth(Math.max(1f, 0.75f * d));
            rimPaint.setColor(lightBg ? 0x18000000 : 0x1CFFFFFF);
            float inset = rimPaint.getStrokeWidth() * 0.5f;
            tempRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset);
            canvas.drawRoundRect(tempRect, Math.max(1f, radius - inset), Math.max(1f, radius - inset), rimPaint);
        }

        private void drawFallbackLiquidBridge(Canvas canvas, boolean lightBg) {
            if (mainPillRect.isEmpty() || splitPlusRect.isEmpty()) return;
            float ax = mainPillRect.right - 8f * d;
            float ay = mainPillRect.centerY();
            float bx = splitPlusRect.centerX();
            float by = splitPlusRect.centerY();
            float dx = bx - ax;
            float dy = by - ay;
            float len = (float) Math.hypot(dx, dy);
            if (len < 4f) return;
            float nx = -dy / len;
            float ny = dx / len;
            float endHalf = Math.min(splitPlusRect.height() * 0.34f, 14f * d) * bridgeJoinFrac;
            float waist = Math.max(2f * d, endHalf * (0.45f - 0.25f * clamp((len - 20f * d) / (30f * d), 0f, 1f)));
            float mx = (ax + bx) * 0.5f;
            float my = (ay + by) * 0.5f;

            bridgePath.reset();
            bridgePath.moveTo(ax + nx * endHalf, ay + ny * endHalf);
            bridgePath.quadTo(mx + nx * waist, my + ny * waist, bx + nx * endHalf, by + ny * endHalf);
            bridgePath.lineTo(bx - nx * endHalf, by - ny * endHalf);
            bridgePath.quadTo(mx - nx * waist, my - ny * waist, ax - nx * endHalf, ay - ny * endHalf);
            bridgePath.close();

            int fillA = Math.round((lightBg ? 0x90 : 0x58) * bridgeJoinFrac);
            bridgePaint.setColor((fillA << 24) | (lightBg ? 0x00F6F8FC : 0x00141822));
            canvas.drawPath(bridgePath, bridgePaint);
            bridgeRimPaint.setStrokeWidth(Math.max(1f, 0.85f * d));
            int rimA = Math.round(0x46 * bridgeJoinFrac);
            bridgeRimPaint.setColor((rimA << 24) | (lightBg ? 0x00000000 : 0x00FFFFFF));
            canvas.drawPath(bridgePath, bridgeRimPaint);
        }

        /** Sleek resting translucent glass droplet pill behind the active tab (iOS 26 style). */
        private void drawRestingGlassDroplet(Canvas canvas, RectF rect, boolean lightBg) {
            float radius = rect.height() * 0.5f;
            if (cachedDropFillShader == null || cachedDropRimShader == null
                    || Math.abs(rect.left - cachedDropL) > 0.5f || Math.abs(rect.top - cachedDropT) > 0.5f
                    || Math.abs(rect.right - cachedDropR) > 0.5f || Math.abs(rect.bottom - cachedDropB) > 0.5f
                    || lightBg != cachedDropLight) {
                cachedDropL = rect.left;
                cachedDropT = rect.top;
                cachedDropR = rect.right;
                cachedDropB = rect.bottom;
                cachedDropLight = lightBg;
                cachedDropFillShader = new LinearGradient(
                        0f, rect.top, 0f, rect.bottom,
                        lightBg ? 0x1E000000 : 0x24FFFFFF,
                        lightBg ? 0x0E000000 : 0x12FFFFFF,
                        Shader.TileMode.CLAMP);
                cachedDropRimShader = new LinearGradient(
                        rect.left, rect.top, rect.right, rect.bottom,
                        new int[]{lightBg ? 0x62FFFFFF : 0x48FFFFFF, 0x0AFFFFFF, lightBg ? 0x2EFFFFFF : 0x28FFFFFF},
                        new float[]{0f, 0.50f, 1f},
                        Shader.TileMode.CLAMP);
            }
            dropletFillPaint.setShader(cachedDropFillShader);
            canvas.drawRoundRect(rect, radius, radius, dropletFillPaint);
            dropletFillPaint.setShader(null);

            float sw = Math.max(1f, 0.8f * d);
            dropletRimPaint.setStrokeWidth(sw);
            dropletRimPaint.setShader(cachedDropRimShader);
            tempRect.set(rect.left + sw * 0.5f, rect.top + sw * 0.5f,
                    rect.right - sw * 0.5f, rect.bottom - sw * 0.5f);
            canvas.drawRoundRect(tempRect, Math.max(1f, radius - sw * 0.5f),
                    Math.max(1f, radius - sw * 0.5f), dropletRimPaint);
            dropletRimPaint.setShader(null);
        }

        private void drawMd3BarSurface(Canvas canvas, RectF rect, float radius, boolean lightBg) {
            HerTokTheme th = HerTokTheme.resolve(getContext());
            shadowPaint.setColor(lightBg ? 0x18000000 : 0x3A000000);
            tempRect.set(rect.left + 1 * d, rect.top + 3 * d, rect.right - 1 * d, rect.bottom + 3.5f * d);
            canvas.drawRoundRect(tempRect, radius, radius, shadowPaint);

            bgPaint.setShader(null);
            bgPaint.setColor(th.surfaceCard);
            canvas.drawRoundRect(rect, radius, radius, bgPaint);

            rimPaint.setShader(null);
            rimPaint.setStrokeWidth(Math.max(1f, 0.65f * d));
            rimPaint.setColor(lightBg ? 0x12000000 : 0x14FFFFFF);
            float inset = rimPaint.getStrokeWidth() * 0.5f;
            tempRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset);
            canvas.drawRoundRect(tempRect, Math.max(1f, radius - inset), Math.max(1f, radius - inset), rimPaint);
        }

        private void drawMinimalBarSurface(Canvas canvas, RectF rect, float radius, boolean lightBg) {
            bgPaint.setShader(null);
            bgPaint.setColor(lightBg ? 0xF7FFFFFF : 0xF2050608);
            canvas.drawRoundRect(rect, radius, radius, bgPaint);

            rimPaint.setShader(null);
            rimPaint.setStrokeWidth(Math.max(1f, 0.8f * d));
            rimPaint.setColor(lightBg ? 0x1F000000 : 0x26FFFFFF);
            float inset = rimPaint.getStrokeWidth() * 0.5f;
            tempRect.set(rect.left + inset, rect.top + inset, rect.right - inset, rect.bottom - inset);
            canvas.drawRoundRect(tempRect, Math.max(1f, radius - inset), Math.max(1f, radius - inset), rimPaint);
        }

        private void drawTabIcon(
                Canvas canvas, int kind, float cx, float cy, float r,
                int color, int secColor, boolean active, boolean lightBg, boolean isMd3, boolean isMinimal) {
            float box = r * 2.10f;
            float strokeW = (isMinimal ? 1.52f : (isMd3 ? 1.88f : 1.95f)) * d;

            switch (kind) {
                case TAB_HOME:
                    HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_HOME,
                            cx - box * 0.5f, cy - box * 0.5f, box, color, secColor, active, strokeW);
                    break;
                case TAB_FRIENDS:
                    HerVectorIcons.drawIcon(canvas,
                            HerTokConfig.isDockDmTabEnabled() ? HerVectorIcons.ICON_DM_FEED : HerVectorIcons.ICON_FRIENDS,
                            cx - box * 0.5f, cy - box * 0.5f, box, color, secColor, active, strokeW);
                    break;
                case TAB_CREATE: {
                    HerTokTheme th = HerTokTheme.resolve(getContext());
                    if (isMd3) {
                        float bw = r * 2.55f;
                        float bh = r * 1.96f;
                        tempRect.set(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f);
                        iconFillPaint.setColor(th.primaryContainer);
                        canvas.drawRoundRect(tempRect, 12f * d, 12f * d, iconFillPaint);
                        float pBox = r * 1.48f;
                        HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_PLUS,
                                cx - pBox * 0.5f, cy - pBox * 0.5f, pBox, th.onPrimaryContainer, false, 2.1f * d);
                    } else if (isMinimal) {
                        float bw = r * 2.35f;
                        float bh = r * 1.72f;
                        tempRect.set(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f);
                        iconStrokePaint.setColor(lightBg ? 0x33000000 : 0x3DFFFFFF);
                        iconStrokePaint.setStrokeWidth(Math.max(1f, 0.85f * d));
                        canvas.drawRoundRect(tempRect, 8f * d, 8f * d, iconStrokePaint);
                        float pBox = r * 1.38f;
                        HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_PLUS,
                                cx - pBox * 0.5f, cy - pBox * 0.5f, pBox,
                                lightBg ? 0xFF0A0D14 : 0xFFFFFFFF, false, 1.65f * d);
                    } else {
                        // Authentic iOS 26 high-contrast "+" floating capsule pill (Video 1!)
                        float bw = r * 2.58f;
                        float bh = r * 1.90f;
                        tempRect.set(cx - bw * 0.5f, cy - bh * 0.5f, cx + bw * 0.5f, cy + bh * 0.5f);
                        iconFillPaint.setColor(lightBg ? 0xFF141821 : 0xF5FFFFFF);
                        canvas.drawRoundRect(tempRect, bh * 0.5f, bh * 0.5f, iconFillPaint);
                        iconStrokePaint.setColor(lightBg ? 0x40FFFFFF : 0x66FFFFFF);
                        iconStrokePaint.setStrokeWidth(Math.max(1f, 0.75f * d));
                        canvas.drawRoundRect(tempRect, bh * 0.5f, bh * 0.5f, iconStrokePaint);
                        float pBox = r * 1.48f;
                        HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_PLUS,
                                cx - pBox * 0.5f, cy - pBox * 0.5f, pBox,
                                lightBg ? 0xFFFFFFFF : 0xFF12151C, false, 2.15f * d);
                    }
                    break;
                }
                case TAB_INBOX:
                    HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_INBOX,
                            cx - box * 0.5f, cy - box * 0.5f, box, color, secColor, active, strokeW);
                    break;
                case TAB_PROFILE:
                    drawProfileGlyph(canvas, cx, cy, r, color, secColor, active, strokeW);
                    break;
                default:
                    HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_GRID,
                            cx - box * 0.5f, cy - box * 0.5f, box, color, secColor, active, strokeW);
                    break;
            }
        }

        private void drawProfileGlyph(Canvas canvas, float cx, float cy, float r, int color, int secColor, boolean active, float strokeW) {
            Bitmap av = sCachedProfileAvatar;
            if (av != null && !av.isRecycled()) {
                String shape = HerTokConfig.getAvatarShape();
                int targetSz = Math.max(24, Math.round(r * 2.2f));
                if (cachedShapedAvatar == null || cachedShapedAvatar.isRecycled()
                        || cachedSrcAvatar != av || !shape.equals(cachedAvatarShape)
                        || cachedAvatarSizePx != targetSz) {
                    cachedShapedAvatar = HerAvatarShapes.cropBitmapToShape(av, shape, targetSz);
                    cachedSrcAvatar = av;
                    cachedAvatarShape = shape;
                    cachedAvatarSizePx = targetSz;
                }
                Bitmap shaped = cachedShapedAvatar;
                if (shaped != null && !shaped.isRecycled()) {
                    float half = r * 1.02f;
                    tempRect.set(cx - half, cy - half, cx + half, cy + half);
                    bmpPaint.setAlpha(active ? 255 : 210);
                    canvas.drawBitmap(shaped, null, tempRect, bmpPaint);
                    if (active) {
                        Path ring = HerAvatarShapes.buildShapePath(shape, cx, cy, half + 1.1f * d);
                        iconStrokePaint.setColor(color);
                        iconStrokePaint.setStrokeWidth(1.5f * d);
                        canvas.drawPath(ring, iconStrokePaint);
                    }
                    return;
                }
            }
            float box = r * 2.10f;
            HerVectorIcons.drawIcon(canvas, HerVectorIcons.ICON_PROFILE,
                    cx - box * 0.5f, cy - box * 0.5f, box, color, secColor, active, strokeW);
        }

        private static float clamp(float v, float lo, float hi) {
            return Math.max(lo, Math.min(hi, v));
        }
    }
}
