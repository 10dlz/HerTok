/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Custom Material You / Glass bottom navigation dock for TikTok:
 * preserves capsule background across tab switches and light/dark fragments,
 * supports reordering/hiding tabs, unread badges, user avatar, and long-press Profile to open Studio.
 */
public final class HerNavStyler {
    private static final int TAB_HOME = 0;
    private static final int TAB_FRIENDS = 1;
    private static final int TAB_CREATE = 2;
    private static final int TAB_INBOX = 3;
    private static final int TAB_PROFILE = 4;
    private static final int TAB_OTHER = 5;

    private static final int TAG_DOCK_HOST = 0x4854444B;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Typeface TF_REGULAR = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface TF_BOLD = Typeface.create("sans-serif-medium", Typeface.BOLD);

    private static WeakReference<ViewGroup> sLastBar = new WeakReference<>(null);
    private static volatile Bitmap sAvatarBmp;
    private static volatile String sAvatarUrl = "";
    private static volatile long sLastAvatarTryMs = 0L;

    static {
        HerTokConfig.addChangeListener(() -> MAIN.post(() -> {
            ViewGroup bar = sLastBar.get();
            if (bar != null && bar.getTag(TAG_DOCK_HOST) instanceof DockHost) {
                DockHost dh = (DockHost) bar.getTag(TAG_DOCK_HOST);
                if (dh.backgroundDrawable != null) {
                    dh.backgroundDrawable.invalidateThemeCache();
                }
                dh.syncSlotsAndRedraw();
            }
        }));
    }

    private HerNavStyler() {}

    public static void attachToMainActivity(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (!HerTokConfig.isNavCapsule()) return;
        if (HerGlassEngine.isLiveActivityName(activity.getClass().getName())) return;
        try {
            View decor = activity.getWindow() != null ? activity.getWindow().getDecorView() : null;
            if (decor != null) locateAndAttach(activity, decor, 0);
        } catch (Throwable ignored) {
        }
    }

    public static void onActivityPaused(Activity activity) {
        ViewGroup bar = sLastBar.get();
        if (bar != null && bar.getTag(TAG_DOCK_HOST) instanceof DockHost) {
            ((DockHost) bar.getTag(TAG_DOCK_HOST)).onPaused(activity);
        }
    }

    public static boolean hasAttachedDock(Activity activity) {
        ViewGroup bar = sLastBar.get();
        return bar != null && bar.isAttachedToWindow() && bar.getTag(TAG_DOCK_HOST) instanceof DockHost;
    }

    private static void locateAndAttach(Activity act, View root, int attempt) {
        if (root == null || act.isFinishing()) return;
        ViewGroup bar = findBottomTabGroup(root, root, 0);
        if (bar != null) {
            sLastBar = new WeakReference<>(bar);
            Object tag = bar.getTag(TAG_DOCK_HOST);
            if (!(tag instanceof DockHost)) {
                DockHost host = new DockHost(act, bar);
                bar.setTag(TAG_DOCK_HOST, host);
                host.attach();
            } else {
                DockHost host = (DockHost) tag;
                host.updateActivity(act);
                host.syncSlotsAndRedraw();
            }
        } else if (attempt < 14) {
            root.postDelayed(() -> locateAndAttach(act, root, attempt + 1), 360L);
        }
    }

    private static ViewGroup findBottomTabGroup(View candidate, View root, int depth) {
        if (!(candidate instanceof ViewGroup) || depth > 28 || candidate.getVisibility() != View.VISIBLE) {
            return null;
        }
        ViewGroup group = (ViewGroup) candidate;
        if (matchesBottomBarLayout(group, root)) return group;
        for (int i = 0; i < group.getChildCount(); i++) {
            ViewGroup found = findBottomTabGroup(group.getChildAt(i), root, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean matchesBottomBarLayout(ViewGroup group, View root) {
        if (group.getChildCount() < 3 || group.getChildCount() > 6) return false;
        int gw = group.getWidth();
        int gh = group.getHeight();
        int rw = root.getWidth();
        int rh = root.getHeight();
        if (gw < rw * 0.85f || gh <= 0 || gh > rh * 0.16f) return false;

        int[] barPos = new int[2];
        int[] winPos = new int[2];
        group.getLocationInWindow(barPos);
        root.getLocationInWindow(winPos);
        if ((barPos[1] - winPos[1]) < rh * 0.78f) return false;

        boolean hasBottomClassName = group.getClass().getName().toLowerCase(Locale.ROOT).contains("bottomtab");
        int minW = Integer.MAX_VALUE;
        int maxW = 0;
        int activeCount = 0;
        int titleHits = 0;
        int visibleCount = 0;

        for (int idx = 0; idx < group.getChildCount(); idx++) {
            View item = group.getChildAt(idx);
            if (item.getVisibility() != View.VISIBLE) continue;
            if (!(item instanceof ViewGroup) || !item.isClickable()) return false;
            visibleCount++;
            int iw = item.getWidth();
            if (iw < minW) minW = iw;
            if (iw > maxW) maxW = iw;
            if (item.isSelected()) activeCount++;
            String lbl = findTabLabel((ViewGroup) item);
            if (lbl != null) titleHits++;
        }
        boolean uniformWidths = (maxW - minW) <= 10;
        return visibleCount >= 3 && activeCount == 1 && (hasBottomClassName || (uniformWidths && titleHits >= 2));
    }

    private static String findTabLabel(ViewGroup container) {
        ArrayList<ViewGroup> queue = new ArrayList<>();
        queue.add(container);
        while (!queue.isEmpty()) {
            ViewGroup node = queue.remove(0);
            for (int i = 0; i < node.getChildCount(); i++) {
                View v = node.getChildAt(i);
                if (v instanceof TextView) {
                    CharSequence txt = ((TextView) v).getText();
                    if (txt != null) {
                        String trimmed = txt.toString().trim();
                        if (!trimmed.isEmpty() && !isUnreadCount(trimmed)) return trimmed;
                    }
                } else if (v instanceof ViewGroup) {
                    queue.add((ViewGroup) v);
                }
            }
        }
        return null;
    }

    private static String findUnreadBadge(ViewGroup tab) {
        for (int i = 0; i < tab.getChildCount(); i++) {
            View c = tab.getChildAt(i);
            if (c instanceof TextView && c.getVisibility() == View.VISIBLE && c.getAlpha() > 0.1f) {
                CharSequence cs = ((TextView) c).getText();
                if (cs != null) {
                    String s = cs.toString().trim();
                    if (isUnreadCount(s)) return s;
                }
            } else if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                String nested = findUnreadBadge((ViewGroup) c);
                if (nested != null) return nested;
            }
        }
        return null;
    }

    private static boolean findUnreadDot(ViewGroup tab, float density) {
        for (int i = 1; i < tab.getChildCount(); i++) {
            View c = tab.getChildAt(i);
            if (c instanceof ImageView && c.getVisibility() == View.VISIBLE && c.getAlpha() > 0.1f) {
                if (c.getWidth() > 0 && c.getWidth() <= 15f * density && c.getHeight() <= 15f * density) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isUnreadCount(String s) {
        if (s == null || s.isEmpty()) return false;
        String clean = s.endsWith("+") ? s.substring(0, s.length() - 1) : s;
        if (clean.isEmpty() || clean.length() > 3) return false;
        for (int i = 0; i < clean.length(); i++) {
            if (!Character.isDigit(clean.charAt(i))) return false;
        }
        return true;
    }

    private static int detectTabKind(ViewGroup tab, int index, int totalCount) {
        String title = findTabLabel(tab);
        if (title == null && totalCount % 2 == 1 && index == totalCount / 2) return TAB_CREATE;
        if (index == 0) return TAB_HOME;
        if (index == totalCount - 1) return TAB_PROFILE;
        if (index == totalCount - 2 && totalCount >= 4) return TAB_INBOX;
        if (title != null) {
            String low = title.toLowerCase(Locale.ROOT);
            if (low.contains("друз") || low.contains("friend")) return TAB_FRIENDS;
            if (low.contains("вход") || low.contains("inbox")) return TAB_INBOX;
            if (low.contains("проф") || low.contains("profile") || low.contains("я")) return TAB_PROFILE;
        }
        return TAB_OTHER;
    }

    private static final class TabSlot {
        final ViewGroup nativeView;
        final int kind;
        final String label;
        boolean selected;
        String badge;
        boolean dot;
        float visualLeft;
        float visualRight;

        TabSlot(ViewGroup nativeView, int kind, String label) {
            this.nativeView = nativeView;
            this.kind = kind;
            this.label = label;
        }
    }

    private static final class DockHost {
        private WeakReference<Activity> actRef;
        private final ViewGroup bar;
        private final List<TabSlot> discoveredSlots = new ArrayList<>();
        private final List<TabSlot> visibleOrdered = new ArrayList<>();
        private final DockSurfaceDrawable backgroundDrawable;
        private boolean attached = false;
        private int lastSelectedMask = -1;
        private int lastChildCount = -1;

        DockHost(Activity act, ViewGroup bar) {
            this.actRef = new WeakReference<>(act);
            this.bar = bar;
            this.backgroundDrawable = new DockSurfaceDrawable(this);
        }

        void updateActivity(Activity act) {
            if (act != null) this.actRef = new WeakReference<>(act);
        }

        void onPaused(Activity act) {
            if (act == null || act == actRef.get()) {
                bar.removeCallbacks(backgroundDrawable.animStep);
                bar.removeCallbacks(backgroundDrawable.settleTask);
                backgroundDrawable.forceResetMotion();
            }
        }

        void attach() {
            if (attached) return;
            attached = true;
            discoverInitialTabs();
            ensureBackgroundIntact();
            bar.setClipChildren(false);
            bar.setClipToPadding(false);
            disableAncestorClipping(bar, 2);

            bar.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (l != ol || r != or || b != ob || t != ot) {
                    syncSlotsAndRedraw();
                }
            });
            bar.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                @Override
                public void onChildViewAdded(View parent, View child) {
                    discoveredSlots.clear();
                    syncSlotsAndRedraw();
                }

                @Override
                public void onChildViewRemoved(View parent, View child) {
                    discoveredSlots.clear();
                    syncSlotsAndRedraw();
                }
            });

            // Suppress native child alpha drift in-place during Live-exit transitions instead of
            // firing full syncSlotsAndRedraw() / invalidate() loops on every 120Hz PreDraw frame.
            bar.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    if (!HerTokConfig.isNavCapsule() || !bar.isShown()) return true;
                    boolean changed = ensureBackgroundIntact();
                    int selMask = 0;
                    int bit = 1;
                    for (TabSlot s : visibleOrdered) {
                        if (s.nativeView.isSelected()) selMask |= bit;
                        if (s.nativeView.getAlpha() > 0.02f) {
                            s.nativeView.setAlpha(0f);
                        }
                        bit <<= 1;
                    }
                    if (changed || selMask != lastSelectedMask || bar.getChildCount() != lastChildCount) {
                        syncSlotsAndRedraw();
                    }
                    return true;
                }
            });

            installReorderedTouchRouter(bar);
            syncSlotsAndRedraw();
        }

        private boolean ensureBackgroundIntact() {
            if (bar.getBackground() != backgroundDrawable) {
                bar.setBackground(backgroundDrawable);
                return true;
            }
            return false;
        }

        private void disableAncestorClipping(ViewGroup v, int levels) {
            ViewGroup cur = v;
            for (int i = 0; i <= levels && cur != null; i++) {
                cur.setClipChildren(false);
                cur.setClipToPadding(false);
                Object p = cur.getParent();
                cur = (p instanceof ViewGroup) ? (ViewGroup) p : null;
            }
        }

        private static boolean isGlassLensMode() {
            String dm = HerTokConfig.getDesignMode();
            if ("glass".equalsIgnoreCase(dm)) return true;
            if ("md3".equalsIgnoreCase(dm) || "fluent".equalsIgnoreCase(dm)) return false;
            return HerTokConfig.isNavGlass();
        }

        private void discoverInitialTabs() {
            discoveredSlots.clear();
            int n = bar.getChildCount();
            lastChildCount = n;
            for (int i = 0; i < n; i++) {
                View ch = bar.getChildAt(i);
                if (!(ch instanceof ViewGroup)) continue;
                int kind = detectTabKind((ViewGroup) ch, i, n);
                String lbl = findTabLabel((ViewGroup) ch);
                if (lbl == null) lbl = defaultRussianLabel(kind);
                discoveredSlots.add(new TabSlot((ViewGroup) ch, kind, lbl));
            }
        }

        void syncSlotsAndRedraw() {
            if (!HerTokConfig.isNavCapsule()) return;
            ensureBackgroundIntact();
            if (discoveredSlots.isEmpty() || bar.getChildCount() != lastChildCount) {
                discoverInitialTabs();
            }
            float density = bar.getResources().getDisplayMetrics().density;

            boolean lensMode = isGlassLensMode();
            int extraPadDp = (lensMode && !HerTokConfig.isWeakPhoneMode()) ? 8 : 0;
            int targetH = Math.round((HerTokConfig.getDockHeightDp() + extraPadDp) * density);
            ViewGroup.LayoutParams lp = bar.getLayoutParams();
            if (lp != null && lp.height > 0 && Math.abs(lp.height - targetH) > 2) {
                lp.height = targetH;
                bar.setLayoutParams(lp);
            }

            visibleOrdered.clear();
            int mask = 0;
            int bit = 1;
            for (TabSlot slot : discoveredSlots) {
                boolean hidden = HerTokConfig.isDockTabHidden(slot.kind);
                int wantVis = hidden ? View.GONE : View.VISIBLE;
                if (slot.nativeView.getVisibility() != wantVis) {
                    slot.nativeView.setVisibility(wantVis);
                }
                if (slot.nativeView.getAlpha() != 0f) {
                    slot.nativeView.setAlpha(0f);
                }
                if (!hidden) {
                    slot.selected = slot.nativeView.isSelected();
                    if (slot.selected) mask |= bit;
                    slot.badge = findUnreadBadge(slot.nativeView);
                    slot.dot = slot.badge == null && findUnreadDot(slot.nativeView, density);
                    visibleOrdered.add(slot);
                }
                bit <<= 1;
            }
            lastSelectedMask = mask;

            String[] orderKeys = HerTokConfig.getDockOrder().split(",");
            Collections.sort(visibleOrdered, (a, b) ->
                    Integer.compare(orderWeight(a.kind, orderKeys), orderWeight(b.kind, orderKeys)));

            int count = visibleOrdered.size();
            if (count > 0 && bar.getWidth() > 0) {
                float insetH = 12f * density;
                float usableW = Math.max(1f, bar.getWidth() - insetH * 2f);
                float step = usableW / (float) count;
                for (int i = 0; i < count; i++) {
                    TabSlot s = visibleOrdered.get(i);
                    s.visualLeft = insetH + i * step;
                    s.visualRight = insetH + (i + 1) * step;
                }
            }
            backgroundDrawable.updateSelectionState(visibleOrdered);
            bar.invalidate();
        }

        private void installReorderedTouchRouter(ViewGroup bar) {
            final int slop = ViewConfiguration.get(bar.getContext()).getScaledTouchSlop();
            final float[] downPos = new float[2];
            final boolean[] flags = new boolean[2]; // [0]=moved, [1]=longFired
            final TabSlot[] pressedSlot = new TabSlot[1];
            final Runnable[] longTask = new Runnable[1];

            bar.setOnTouchListener((v, ev) -> {
                switch (ev.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: {
                        downPos[0] = ev.getX();
                        downPos[1] = ev.getY();
                        flags[0] = false;
                        flags[1] = false;
                        pressedSlot[0] = findSlotAt(downPos[0]);
                        if (longTask[0] != null) MAIN.removeCallbacks(longTask[0]);
                        if (pressedSlot[0] != null && pressedSlot[0].kind == TAB_PROFILE) {
                            longTask[0] = () -> {
                                if (!flags[0]) {
                                    flags[1] = true;
                                    HerMotion.hapticTick(bar);
                                    backgroundDrawable.endDrag(false, null);
                                    Activity act = actRef.get();
                                    if (act != null && !act.isFinishing()) {
                                        act.startActivity(new Intent(act, HerTokStudioActivity.class));
                                    }
                                }
                            };
                            MAIN.postDelayed(longTask[0], 520L);
                        }
                        if (pressedSlot[0] != null && isGlassLensMode() && !HerTokConfig.isWeakPhoneMode()) {
                            backgroundDrawable.onTouchDown(pressedSlot[0]);
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_MOVE: {
                        float dx = Math.abs(ev.getX() - downPos[0]);
                        float dy = Math.abs(ev.getY() - downPos[1]);
                        if (!flags[0] && (dx > slop * 0.45f || dy > slop * 0.75f)) {
                            flags[0] = true;
                            if (longTask[0] != null) MAIN.removeCallbacks(longTask[0]);
                            if (isGlassLensMode() && !HerTokConfig.isWeakPhoneMode()) {
                                backgroundDrawable.startDrag(ev.getX());
                            }
                        }
                        if (flags[0] && !flags[1] && isGlassLensMode() && !HerTokConfig.isWeakPhoneMode()) {
                            float density = bar.getResources().getDisplayMetrics().density;
                            boolean offDock = ev.getY() < -48f * density || ev.getY() > bar.getHeight() + 48f * density;
                            int prevHover = backgroundDrawable.getHoverTabKind();
                            TabSlot hovered = backgroundDrawable.dragTo(ev.getX(), offDock);
                            int nextHover = (hovered != null) ? hovered.kind : -1;
                            if (nextHover != -1 && nextHover != prevHover) {
                                HerMotion.hapticTick(bar);
                            }
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_CANCEL: {
                        if (longTask[0] != null) MAIN.removeCallbacks(longTask[0]);
                        backgroundDrawable.endDrag(false, null);
                        pressedSlot[0] = null;
                        return true;
                    }
                    case MotionEvent.ACTION_UP: {
                        if (longTask[0] != null) MAIN.removeCallbacks(longTask[0]);
                        if (!flags[1]) {
                            float density = bar.getResources().getDisplayMetrics().density;
                            boolean offDock = ev.getY() < -48f * density || ev.getY() > bar.getHeight() + 48f * density;
                            if (flags[0]) {
                                TabSlot target = offDock ? null : findNearestSlotAt(ev.getX());
                                if (target != null && isGlassLensMode() && !HerTokConfig.isWeakPhoneMode()) {
                                    if (pressedSlot[0] == null || target.kind != pressedSlot[0].kind) {
                                        HerMotion.hapticTick(bar);
                                    }
                                    backgroundDrawable.endDrag(true, target);
                                    target.nativeView.performClick();
                                    syncSlotsAndRedraw();
                                    bar.postDelayed(this::syncSlotsAndRedraw, 65L);
                                    bar.postDelayed(this::syncSlotsAndRedraw, 210L);
                                } else {
                                    backgroundDrawable.endDrag(false, null);
                                }
                            } else {
                                TabSlot s = findSlotAt(ev.getX());
                                if (s != null) {
                                    HerMotion.hapticTick(bar);
                                    backgroundDrawable.triggerTapPulse(s);
                                    s.nativeView.performClick();
                                    syncSlotsAndRedraw();
                                    bar.postDelayed(this::syncSlotsAndRedraw, 65L);
                                    bar.postDelayed(this::syncSlotsAndRedraw, 210L);
                                } else {
                                    backgroundDrawable.endDrag(false, null);
                                }
                            }
                        }
                        pressedSlot[0] = null;
                        return true;
                    }
                }
                return false;
            });
        }

        private TabSlot findSlotAt(float x) {
            for (TabSlot s : visibleOrdered) {
                if (x >= s.visualLeft && x <= s.visualRight) {
                    return s;
                }
            }
            return null;
        }

        private TabSlot findNearestSlotAt(float x) {
            TabSlot best = null;
            float bestDist = Float.MAX_VALUE;
            for (TabSlot s : visibleOrdered) {
                float dist = Math.abs(x - (s.visualLeft + s.visualRight) * 0.5f);
                if (dist < bestDist) {
                    bestDist = dist;
                    best = s;
                }
            }
            return best;
        }

        private static int orderWeight(int kind, String[] tokens) {
            String key = kindToOrderKey(kind);
            for (int i = 0; i < tokens.length; i++) {
                if (key.equals(tokens[i].trim())) return i;
            }
            return 50 + kind;
        }

        private static String kindToOrderKey(int kind) {
            switch (kind) {
                case TAB_HOME: return "home";
                case TAB_FRIENDS: return "friends";
                case TAB_CREATE: return "create";
                case TAB_INBOX: return "inbox";
                case TAB_PROFILE: return "profile";
                default: return "other";
            }
        }

        private static String defaultRussianLabel(int kind) {
            switch (kind) {
                case TAB_HOME: return "Главная";
                case TAB_FRIENDS: return "Друзья";
                case TAB_CREATE: return "";
                case TAB_INBOX: return "Входящие";
                case TAB_PROFILE: return "Профиль";
                default: return "Раздел";
            }
        }
    }

    private static final class DockSurfaceDrawable extends Drawable {
        private static final int MESH_COLS = 36;
        private static final int MESH_ROWS = 10;

        private final DockHost host;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint meshPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF panelBox = new RectF();
        private final RectF pillBox = new RectF();
        private final RectF lensBox = new RectF();
        private final RectF shadowBox = new RectF();
        private final RectF rimRect = new RectF();
        private final RectF badgeBox = new RectF();
        private final RectF createBox = new RectF();
        private final Path lensPath = new Path();
        private final Matrix avatarMatrix = new Matrix();
        private final Matrix shaderMatrix = new Matrix();
        private final float[] meshVerts = new float[(MESH_COLS + 1) * (MESH_ROWS + 1) * 2];

        private final RadialGradient domeDarkRadial = new RadialGradient(
                0f, 0f, 1f,
                new int[]{0x0CFFFFFF, 0x18FFFFFF, 0x36FFFFFF, 0x52FFFFFF},
                new float[]{0f, 0.56f, 0.86f, 1f},
                Shader.TileMode.CLAMP);
        private final RadialGradient domeLightRadial = new RadialGradient(
                0f, 0f, 1f,
                new int[]{0x14FFFFFF, 0x26FFFFFF, 0x52FFFFFF, 0x70FFFFFF},
                new float[]{0f, 0.56f, 0.86f, 1f},
                Shader.TileMode.CLAMP);
        private final LinearGradient domeSheenShader = new LinearGradient(
                0f, -1f, 0f, 1f,
                new int[]{0x46FFFFFF, 0x0CFFFFFF, 0x00FFFFFF, 0x22FFFFFF},
                new float[]{0f, 0.28f, 0.62f, 1f},
                Shader.TileMode.CLAMP);
        private final LinearGradient dispRimShader = new LinearGradient(
                -1f, -0.7f, 1f, 0.7f,
                new int[]{0xFF22D3EE, 0xFF7DD3FC, 0xD8FFFFFF, 0xFFFDBA74, 0xFFFF8A00},
                new float[]{0f, 0.22f, 0.50f, 0.78f, 1f},
                Shader.TileMode.CLAMP);
        private final LinearGradient fresnelRimShader = new LinearGradient(
                0f, -1f, 0f, 1f,
                new int[]{0xECFFFFFF, 0x38FFFFFF, 0xBCFFFFFF},
                new float[]{0f, 0.48f, 1f},
                Shader.TileMode.CLAMP);

        private HerMaxShapes.GlyphDrawable plusGlyph;
        private final HerMaxShapes.GlyphDrawable[] slotGlyphs = new HerMaxShapes.GlyphDrawable[6];
        private HerTokTheme cachedTheme;
        private long lastThemeResolveMs = 0L;
        private Bitmap lastAvatarBmp;
        private BitmapShader cachedAvatarShader;
        private Bitmap tabsBmp;
        private Canvas tabsCanvas;
        private int lastTabsSig = 0;

        private float currentPillX = -1f;
        private float targetPillX = -1f;
        private float pillWidth = 0f;
        private float lensExpand = 0f;
        private float lensTargetExpand = 0f;
        private float velExpand = 0f;
        private long lastAnimMs = 0L;
        private boolean isDragging = false;
        private int selectedTabKind = -1;
        private int hoverTabKind = -1;

        final Runnable settleTask = () -> {
            if (!isDragging) {
                lensTargetExpand = 0f;
                startAnimIfNeeded();
            }
        };

        final Runnable animStep = new Runnable() {
            @Override
            public void run() {
                long now = SystemClock.uptimeMillis();
                float dt = (lastAnimMs <= 0L)
                        ? 1f
                        : Math.max(0.25f, Math.min(2.2f, (now - lastAnimMs) / 16.67f));
                lastAnimMs = now;

                boolean needMore = false;
                if (targetPillX >= 0f) {
                    if (currentPillX < 0f) {
                        currentPillX = targetPillX;
                    } else if (Math.abs(targetPillX - currentPillX) > 0.35f) {
                        float xStep = Math.min(1f, (isDragging ? 0.56f : 0.34f) * dt);
                        currentPillX += (targetPillX - currentPillX) * xStep;
                        needMore = true;
                    } else {
                        currentPillX = targetPillX;
                    }
                }

                if (Math.abs(lensTargetExpand - lensExpand) > 0.008f || Math.abs(velExpand) > 0.008f) {
                    float force = (lensTargetExpand - lensExpand) * 0.26f;
                    velExpand = (velExpand + force * dt) * (float) Math.pow(0.56d, dt);
                    lensExpand = Math.max(0f, Math.min(1.20f, lensExpand + velExpand * dt));
                    needMore = true;
                } else {
                    lensExpand = lensTargetExpand;
                    velExpand = 0f;
                }

                invalidateSelf();
                if (needMore) {
                    host.bar.postOnAnimation(this);
                } else {
                    lastAnimMs = 0L;
                }
            }
        };

        DockSurfaceDrawable(DockHost host) {
            this.host = host;
            this.labelPaint.setTextAlign(Paint.Align.CENTER);
            this.labelPaint.setTypeface(TF_REGULAR);
            this.badgePaint.setTextAlign(Paint.Align.CENTER);
            this.badgePaint.setTypeface(TF_BOLD);
            this.rimPaint.setStyle(Paint.Style.STROKE);
        }

        private void startAnimIfNeeded() {
            host.bar.removeCallbacks(animStep);
            host.bar.postOnAnimation(animStep);
        }

        void forceResetMotion() {
            isDragging = false;
            hoverTabKind = -1;
            lensTargetExpand = 0f;
            lensExpand = 0f;
            velExpand = 0f;
            lastAnimMs = 0L;
            if (targetPillX >= 0f) currentPillX = targetPillX;
            invalidateSelf();
        }

        int getHoverTabKind() {
            return hoverTabKind;
        }

        void onTouchDown(TabSlot pressed) {
            if (pressed != null && pressed.selected) {
                host.bar.removeCallbacks(settleTask);
                lensTargetExpand = 1f;
                startAnimIfNeeded();
            }
        }

        void triggerTapPulse(TabSlot target) {
            if (target == null || !DockHost.isGlassLensMode() || HerTokConfig.isWeakPhoneMode()) return;
            host.bar.removeCallbacks(settleTask);
            lensTargetExpand = 1f;
            startAnimIfNeeded();
            host.bar.postDelayed(settleTask, 185L);
        }

        void startDrag(float x) {
            if (pillWidth <= 0f || host.visibleOrdered.isEmpty()) return;
            host.bar.removeCallbacks(settleTask);
            isDragging = true;
            lensTargetExpand = 1f;
            dragTo(x, false);
        }

        TabSlot dragTo(float x, boolean offDock) {
            List<TabSlot> slots = host.visibleOrdered;
            if (slots.isEmpty()) return null;
            TabSlot first = slots.get(0);
            TabSlot last = slots.get(slots.size() - 1);
            float minCx = (first.visualLeft + first.visualRight) * 0.5f;
            float maxCx = (last.visualLeft + last.visualRight) * 0.5f;
            float clampedCx = Math.max(minCx, Math.min(maxCx, x));
            targetPillX = clampedCx - pillWidth * 0.5f;
            lensTargetExpand = offDock ? 0.35f : 1f;

            TabSlot hovered = offDock ? null : host.findNearestSlotAt(x);
            hoverTabKind = (hovered != null) ? hovered.kind : -1;
            startAnimIfNeeded();
            return hovered;
        }

        void endDrag(boolean committed, TabSlot target) {
            host.bar.removeCallbacks(settleTask);
            boolean wasDragging = isDragging;
            isDragging = false;
            hoverTabKind = -1;
            if (committed && target != null) {
                float w = (target.visualRight - target.visualLeft) * 0.88f;
                float cx = (target.visualLeft + target.visualRight) * 0.5f;
                pillWidth = w;
                targetPillX = cx - w * 0.5f;
                selectedTabKind = target.kind;
                lensTargetExpand = 1f;
                startAnimIfNeeded();
                host.bar.postDelayed(settleTask, 155L);
            } else {
                for (TabSlot s : host.visibleOrdered) {
                    if (s.selected) {
                        float w = (s.visualRight - s.visualLeft) * 0.88f;
                        float cx = (s.visualLeft + s.visualRight) * 0.5f;
                        pillWidth = w;
                        targetPillX = cx - w * 0.5f;
                        selectedTabKind = s.kind;
                        break;
                    }
                }
                if (wasDragging || lensTargetExpand > 0f || lensExpand > 0.01f) {
                    lensTargetExpand = 0f;
                    startAnimIfNeeded();
                }
            }
        }

        private HerTokTheme resolveCachedTheme() {
            long now = SystemClock.uptimeMillis();
            if (cachedTheme == null || now - lastThemeResolveMs > 600L) {
                cachedTheme = HerTokTheme.resolve(host.bar.getContext());
                lastThemeResolveMs = now;
            }
            return cachedTheme;
        }

        void invalidateThemeCache() {
            cachedTheme = null;
            lastTabsSig = 0;
        }

        void updateSelectionState(List<TabSlot> slots) {
            if (isDragging) return;
            for (TabSlot s : slots) {
                if (s.selected) {
                    boolean lensMode = DockHost.isGlassLensMode();
                    float w = (s.visualRight - s.visualLeft) * (lensMode ? 0.88f : 0.84f);
                    float cx = (s.visualLeft + s.visualRight) * 0.5f;
                    pillWidth = w;
                    float prevTarget = targetPillX;
                    targetPillX = cx - w * 0.5f;
                    selectedTabKind = s.kind;
                    if (currentPillX < 0f || HerTokConfig.isWeakPhoneMode()) {
                        currentPillX = targetPillX;
                    } else if (Math.abs(targetPillX - currentPillX) > 3f || Math.abs(targetPillX - prevTarget) > 3f) {
                        if (lensMode) {
                            host.bar.removeCallbacks(settleTask);
                            lensTargetExpand = 1f;
                            host.bar.postDelayed(settleTask, 190L);
                        }
                        startAnimIfNeeded();
                    }
                    break;
                }
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;

            float density = host.bar.getResources().getDisplayMetrics().density;
            HerTokTheme theme = resolveCachedTheme();
            String designMode = HerTokConfig.getDesignMode();
            boolean glassLens = DockHost.isGlassLensMode();
            boolean weak = HerTokConfig.isWeakPhoneMode();
            boolean glass = glassLens || HerTokConfig.isNavGlass() || HerTokConfig.isTotalGlass();
            boolean fluent = "fluent".equalsIgnoreCase(designMode);

            float insetH = 12f * density;
            float insetV = (glassLens && !weak) ? 8f * density : 4f * density;
            panelBox.set(b.left + insetH, b.top + insetV, b.right - insetH, b.bottom - insetV);
            float radius = glassLens
                    ? panelBox.height() * 0.5f
                    : Math.min(HerTokConfig.getGlassRadiusDp() * density, panelBox.height() * 0.5f);

            int solidBg = glass ? theme.dockBg : ((theme.surfaceCard & 0x00FFFFFF) | 0xEB000000);
            HerGlassEngine.drawGlassSurface(canvas, panelBox, radius, solidBg, glass, fluent, 0f);

            List<TabSlot> slots = host.visibleOrdered;
            if (slots.isEmpty()) return;

            boolean showLabels = HerTokConfig.isDockLabels();
            float iconSize = (showLabels ? 20f : 23f) * density;
            int activeVisualKind = (isDragging && hoverTabKind != -1) ? hoverTabKind : selectedTabKind;

            // Compute base settled pill box
            boolean hasPill = currentPillX >= 0f && pillWidth > 4f;
            if (hasPill) {
                float pInsetV = (glassLens ? 3.5f : 4f) * density;
                pillBox.set(
                        Math.max(panelBox.left + 3.5f * density, currentPillX),
                        panelBox.top + pInsetV,
                        Math.min(panelBox.right - 3.5f * density, currentPillX + pillWidth),
                        panelBox.bottom - pInsetV);
            }

            // Fallback / Settled Mode: no mesh distortion needed
            if (!glassLens || weak || !hasPill || lensExpand <= 0.015f) {
                if (hasPill) {
                    float pillRad = Math.min(radius, pillBox.height() * 0.5f);
                    paint.setStyle(Paint.Style.FILL);
                    if (glassLens) {
                        paint.setColor(theme.isDark ? 0x36FFFFFF : 0xD2FFFFFF);
                        canvas.drawRoundRect(pillBox, pillRad, pillRad, paint);
                        rimRect.set(pillBox);
                        rimRect.inset(0.5f * density, 0.5f * density);
                        rimPaint.setShader(null);
                        rimPaint.setStrokeWidth(Math.max(1f, 0.85f * density));
                        rimPaint.setColor(theme.isDark ? 0x30FFFFFF : 0x80FFFFFF);
                        canvas.drawRoundRect(rimRect, Math.max(0f, pillRad - 0.5f * density), Math.max(0f, pillRad - 0.5f * density), rimPaint);
                    } else {
                        paint.setColor((theme.primaryContainer & 0x00FFFFFF) | (theme.isDark ? 0xCC000000 : 0xDE000000));
                        canvas.drawRoundRect(pillBox, pillRad, pillRad, paint);
                    }
                }
                drawTabsLayer(canvas, slots, theme, showLabels, density, iconSize, activeVisualKind);
                return;
            }

            // Active Liquid Glass Morphing Lens Mode
            ensureTabsBitmap(b, slots, theme, showLabels, density, iconSize, activeVisualKind);
            if (tabsBmp == null || tabsBmp.isRecycled()) {
                drawTabsLayer(canvas, slots, theme, showLabels, density, iconSize, activeVisualKind);
                return;
            }

            float e = Math.min(1.20f, lensExpand);
            float eClamped = Math.min(1f, e);
            float rawPillLeft = Math.max(panelBox.left - 3f * density, Math.min(panelBox.right - pillWidth + 3f * density, currentPillX));
            float rawPillRight = rawPillLeft + pillWidth;
            float growX = pillWidth * 0.11f * e;
            float growY = 7.6f * density * e;

            float l = Math.max(b.left + 2f * density, rawPillLeft - growX);
            float r = Math.min(b.right - 2f * density, rawPillRight + growX);
            float t = Math.max(b.top + 1.5f * density, pillBox.top - growY);
            float bot = Math.min(b.bottom - 1.5f * density, pillBox.bottom + growY);
            lensBox.set(l, t, r, bot);
            float lensR = lensBox.height() * 0.5f;

            // 1. Soft elevation drop shadow beneath protruding glass droplet
            paint.setStyle(Paint.Style.FILL);
            shadowBox.set(lensBox);
            shadowBox.inset(-2.2f * density, -1.6f * density);
            shadowBox.offset(0f, 1.8f * density);
            paint.setColor(Color.argb(Math.round(28f * eClamped), 0, 0, 0));
            canvas.drawRoundRect(shadowBox, lensR + 2f * density, lensR + 2f * density, paint);

            shadowBox.set(lensBox);
            shadowBox.inset(-0.8f * density, -0.5f * density);
            shadowBox.offset(0f, 1.1f * density);
            paint.setColor(Color.argb(Math.round(36f * eClamped), 0, 0, 0));
            canvas.drawRoundRect(shadowBox, lensR + 0.8f * density, lensR + 0.8f * density, paint);

            // 2. Crisp 1.0x tabs OUTSIDE the glass droplet (eliminates double-text ghosting)
            lensPath.rewind();
            lensPath.addRoundRect(lensBox, lensR, lensR, Path.Direction.CW);
            canvas.save();
            clipOutLensPath(canvas, lensPath);
            canvas.drawBitmap(tabsBmp, b.left, b.top, null);
            canvas.restore();

            // 3. Inside clipped glass dome: refracted backdrop + radial clear tint + 1.24x optical mesh warp + sheen
            canvas.save();
            canvas.clipPath(lensPath);

            HerGlassEngine.drawMagnifiedBackdrop(canvas, panelBox, lensBox, lensR, eClamped);

            shaderMatrix.setScale(Math.max(1f, lensBox.width() * 0.5f), Math.max(1f, lensBox.height() * 0.5f));
            shaderMatrix.postTranslate(lensBox.centerX(), lensBox.centerY());
            Shader domeRadial = theme.isDark ? domeDarkRadial : domeLightRadial;
            domeRadial.setLocalMatrix(shaderMatrix);
            shaderPaint.setStyle(Paint.Style.FILL);
            shaderPaint.setShader(domeRadial);
            shaderPaint.setAlpha(Math.round(235f * Math.min(1f, 0.35f + 0.65f * eClamped)));
            canvas.drawRoundRect(lensBox, lensR, lensR, shaderPaint);

            buildRefractionMesh(b, lensBox, e);
            meshPaint.setAlpha(255);
            canvas.drawBitmapMesh(tabsBmp, MESH_COLS, MESH_ROWS, meshVerts, 0, null, 0, meshPaint);

            shaderMatrix.setScale(1f, Math.max(1f, lensBox.height() * 0.5f));
            shaderMatrix.postTranslate(lensBox.centerX(), lensBox.centerY());
            domeSheenShader.setLocalMatrix(shaderMatrix);
            shaderPaint.setShader(domeSheenShader);
            shaderPaint.setAlpha(Math.round(220f * eClamped));
            canvas.drawRoundRect(lensBox, lensR, lensR, shaderPaint);
            shaderPaint.setShader(null);
            shaderPaint.setAlpha(255);

            canvas.restore();

            // 4. Outer Iridescent Chromatic Dispersion Rim (Cyan <-> White <-> Amber) + White Fresnel highlight
            shaderMatrix.setScale(Math.max(1f, lensBox.width() * 0.5f), Math.max(1f, lensBox.height() * 0.5f));
            shaderMatrix.postTranslate(lensBox.centerX(), lensBox.centerY());
            dispRimShader.setLocalMatrix(shaderMatrix);
            rimRect.set(lensBox);
            rimRect.inset(0.95f * density, 0.95f * density);
            float dispRad = Math.max(0f, lensR - 0.95f * density);
            rimPaint.setShader(dispRimShader);
            rimPaint.setStrokeWidth(Math.max(1.4f, 1.75f * density));
            rimPaint.setAlpha(Math.min(255, Math.round(225f * eClamped)));
            canvas.drawRoundRect(rimRect, dispRad, dispRad, rimPaint);

            shaderMatrix.setScale(1f, Math.max(1f, lensBox.height() * 0.5f));
            shaderMatrix.postTranslate(lensBox.centerX(), lensBox.centerY());
            fresnelRimShader.setLocalMatrix(shaderMatrix);
            rimRect.set(lensBox);
            rimRect.inset(0.55f * density, 0.55f * density);
            float fresnelRad = Math.max(0f, lensR - 0.55f * density);
            rimPaint.setShader(fresnelRimShader);
            rimPaint.setStrokeWidth(Math.max(1f, 1.1f * density));
            rimPaint.setAlpha(Math.min(255, Math.round((0.35f + 0.65f * eClamped) * 255f)));
            canvas.drawRoundRect(rimRect, fresnelRad, fresnelRad, rimPaint);
            rimPaint.setShader(null);
            rimPaint.setAlpha(255);
        }

        @SuppressWarnings("deprecation")
        private static void clipOutLensPath(Canvas canvas, Path path) {
            if (Build.VERSION.SDK_INT >= 26) {
                canvas.clipOutPath(path);
            } else {
                canvas.clipPath(path, Region.Op.DIFFERENCE);
            }
        }

        private void ensureTabsBitmap(
                Rect b, List<TabSlot> slots, HerTokTheme theme, boolean showLabels,
                float density, float iconSize, int activeVisualKind) {
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;

            Bitmap av = fetchAvatarBitmapAsync(host.bar);
            int sig = 17;
            sig = 31 * sig + w;
            sig = 31 * sig + h;
            sig = 31 * sig + (theme.isDark ? 1 : 0);
            sig = 31 * sig + theme.primaryAccent;
            sig = 31 * sig + theme.textSecondary;
            sig = 31 * sig + theme.onPrimaryAccent;
            sig = 31 * sig + (showLabels ? 1 : 0);
            sig = 31 * sig + activeVisualKind;
            sig = 31 * sig + System.identityHashCode(av);
            for (TabSlot s : slots) {
                sig = 31 * sig + s.kind;
                sig = 31 * sig + Math.round(s.visualLeft);
                sig = 31 * sig + (s.badge != null ? s.badge.hashCode() : (s.dot ? 997 : 0));
            }

            if (tabsBmp != null && !tabsBmp.isRecycled()
                    && tabsBmp.getWidth() == w && tabsBmp.getHeight() == h
                    && lastTabsSig == sig) {
                return;
            }
            if (tabsBmp == null || tabsBmp.isRecycled() || tabsBmp.getWidth() != w || tabsBmp.getHeight() != h) {
                if (tabsBmp != null && !tabsBmp.isRecycled()) {
                    tabsBmp.recycle();
                }
                tabsBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                tabsCanvas = new Canvas(tabsBmp);
            } else {
                tabsBmp.eraseColor(Color.TRANSPARENT);
            }
            tabsCanvas.save();
            tabsCanvas.translate(-b.left, -b.top);
            drawTabsLayer(tabsCanvas, slots, theme, showLabels, density, iconSize, activeVisualKind);
            tabsCanvas.restore();
            lastTabsSig = sig;
        }

        private void buildRefractionMesh(Rect b, RectF lens, float expand) {
            float bw = b.width();
            float bh = b.height();
            float cx = lens.centerX();
            float cy = lens.centerY();
            float rx = Math.max(8f, lens.width() * 0.5f) * 1.12f;
            float ry = Math.max(8f, lens.height() * 0.5f) * 1.12f;
            float mag = 0.24f * Math.min(1.15f, expand);

            int idx = 0;
            for (int iy = 0; iy <= MESH_ROWS; iy++) {
                float sy = b.top + (iy / (float) MESH_ROWS) * bh;
                float ny = (sy - cy) / ry;
                float ny2 = ny * ny;
                for (int ix = 0; ix <= MESH_COLS; ix++) {
                    float sx = b.left + (ix / (float) MESH_COLS) * bw;
                    float nx = (sx - cx) / rx;
                    float r2 = nx * nx + ny2;
                    if (r2 < 1f) {
                        float scale = 1f + mag * (1f - r2);
                        meshVerts[idx++] = cx + (sx - cx) * scale;
                        meshVerts[idx++] = cy + (sy - cy) * scale;
                    } else {
                        meshVerts[idx++] = sx;
                        meshVerts[idx++] = sy;
                    }
                }
            }
        }

        private void drawTabsLayer(
                Canvas canvas, List<TabSlot> slots, HerTokTheme theme,
                boolean showLabels, float density, float iconSize, int activeVisualKind) {
            for (TabSlot s : slots) {
                float cx = (s.visualLeft + s.visualRight) * 0.5f;
                float cy = showLabels ? (panelBox.centerY() - 5.5f * density) : panelBox.centerY();
                boolean active = (activeVisualKind != -1) ? (s.kind == activeVisualKind) : s.selected;

                if (s.kind == TAB_CREATE) {
                    float btnW = 38f * density;
                    float btnH = 26f * density;
                    createBox.set(cx - btnW * 0.5f, panelBox.centerY() - btnH * 0.5f,
                            cx + btnW * 0.5f, panelBox.centerY() + btnH * 0.5f);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(theme.primaryAccent);
                    canvas.drawRoundRect(createBox, 10f * density, 10f * density, paint);

                    if (plusGlyph == null) {
                        plusGlyph = new HerMaxShapes.GlyphDrawable(
                                HerMaxShapes.GlyphDrawable.ICON_PLUS, theme.onPrimaryAccent);
                    } else {
                        plusGlyph.setColor(theme.onPrimaryAccent);
                    }
                    int pHalf = Math.round(8.5f * density);
                    plusGlyph.setBounds(Math.round(cx) - pHalf, Math.round(panelBox.centerY()) - pHalf,
                            Math.round(cx) + pHalf, Math.round(panelBox.centerY()) + pHalf);
                    plusGlyph.draw(canvas);
                    continue;
                }

                int ink = active ? theme.primaryAccent : theme.textSecondary;
                if (s.kind == TAB_PROFILE) {
                    Bitmap av = fetchAvatarBitmapAsync(host.bar);
                    if (av != null && !av.isRecycled()) {
                        drawAvatarCircle(canvas, av, cx, cy, iconSize * 0.54f,
                                active ? theme.primaryAccent : theme.strokeSubtle, density);
                    } else {
                        drawTabGlyph(canvas, s.kind, ink, cx, cy, iconSize);
                    }
                } else {
                    drawTabGlyph(canvas, s.kind, ink, cx, cy, iconSize);
                }

                if (showLabels && s.label != null && !s.label.isEmpty()) {
                    labelPaint.setColor(ink);
                    labelPaint.setTextSize(10f * density);
                    labelPaint.setTypeface(active ? TF_BOLD : TF_REGULAR);
                    canvas.drawText(s.label, cx, panelBox.bottom - 5.5f * density, labelPaint);
                }

                if (s.badge != null && !s.badge.isEmpty()) {
                    float bx = cx + iconSize * 0.52f;
                    float by = cy - iconSize * 0.42f;
                    badgePaint.setColor(theme.primaryAccent);
                    float bw = Math.max(15f * density, badgePaint.measureText(s.badge) + 7f * density);
                    float bh = 14f * density;
                    badgeBox.set(bx - bw * 0.5f, by - bh * 0.5f, bx + bw * 0.5f, by + bh * 0.5f);
                    canvas.drawRoundRect(badgeBox, bh * 0.5f, bh * 0.5f, badgePaint);
                    badgePaint.setColor(theme.onPrimaryAccent);
                    badgePaint.setTextSize(9f * density);
                    canvas.drawText(s.badge, bx, by + 3f * density, badgePaint);
                } else if (s.dot) {
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(theme.primaryAccent);
                    canvas.drawCircle(cx + iconSize * 0.45f, cy - iconSize * 0.4f, 3.3f * density, paint);
                }
            }
        }

        private void drawTabGlyph(Canvas canvas, int kind, int color, float cx, float cy, float sizePx) {
            int iconType = HerMaxShapes.GlyphDrawable.ICON_LAYERS;
            if (kind == TAB_HOME) iconType = HerMaxShapes.GlyphDrawable.ICON_HOME;
            else if (kind == TAB_FRIENDS) iconType = HerMaxShapes.GlyphDrawable.ICON_FRIENDS;
            else if (kind == TAB_INBOX) iconType = HerMaxShapes.GlyphDrawable.ICON_INBOX;
            else if (kind == TAB_PROFILE) iconType = HerMaxShapes.GlyphDrawable.ICON_PROFILE;

            HerMaxShapes.GlyphDrawable g;
            if (kind >= 0 && kind < slotGlyphs.length) {
                g = slotGlyphs[kind];
                if (g == null) {
                    g = new HerMaxShapes.GlyphDrawable(iconType, color);
                    slotGlyphs[kind] = g;
                } else {
                    g.setColor(color);
                }
            } else {
                g = new HerMaxShapes.GlyphDrawable(iconType, color);
            }
            int half = Math.round(sizePx * 0.5f);
            g.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
            g.draw(canvas);
        }

        private void drawAvatarCircle(Canvas canvas, Bitmap bmp, float cx, float cy, float radius, int ringColor, float density) {
            if (lastAvatarBmp != bmp || cachedAvatarShader == null) {
                lastAvatarBmp = bmp;
                cachedAvatarShader = new BitmapShader(bmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            }
            float scale = (radius * 2f) / Math.max(1f, Math.min(bmp.getWidth(), bmp.getHeight()));
            avatarMatrix.setScale(scale, scale);
            avatarMatrix.postTranslate(cx - bmp.getWidth() * scale * 0.5f, cy - bmp.getHeight() * scale * 0.5f);
            cachedAvatarShader.setLocalMatrix(avatarMatrix);

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(cachedAvatarShader);
            canvas.drawCircle(cx, cy, radius, paint);
            paint.setShader(null);

            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.5f, 1.5f * density));
            paint.setColor(ringColor);
            canvas.drawCircle(cx, cy, radius + 0.8f * density, paint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static Bitmap fetchAvatarBitmapAsync(View bar) {
        String url = HerTokConfig.getCurAvatar();
        if (url == null || !url.startsWith("https://")) return null;
        if (url.equals(sAvatarUrl) && sAvatarBmp != null) return sAvatarBmp;
        long now = SystemClock.uptimeMillis();
        if (url.equals(sAvatarUrl) && now - sLastAvatarTryMs < 60_000L) return sAvatarBmp;
        sAvatarUrl = url;
        sLastAvatarTryMs = now;

        Thread t = new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(5000);
                conn.setReadTimeout(7000);
                if (conn.getResponseCode() != 200) return;
                byte[] bytes;
                try (InputStream is = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[4096];
                    int r;
                    while ((r = is.read(buf)) > 0) bos.write(buf, 0, r);
                    bytes = bos.toByteArray();
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                int sample = 1;
                while (Math.max(opts.outWidth, opts.outHeight) / sample > 192) sample *= 2;
                opts.inJustDecodeBounds = false;
                opts.inSampleSize = sample;
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
                if (bmp != null) {
                    sAvatarBmp = bmp;
                    bar.postInvalidate();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        }, "HerTok-DockAvatar");
        t.setDaemon(true);
        t.start();
        return sAvatarBmp;
    }
}
