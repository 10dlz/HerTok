/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Real bytecode-hooked Top Bar customizer for TikTok 48.0.3's MainTabStrip:
 * - Hooks MainTabStrip.<init>, LIZIZ(Z), and onPageSelected(I) directly
 * - Reads real LX/03Eu tab scroll view & LX/04Yu tab items (exact tag + visible label)
 * - Reliably hides/restores Shop, Explore/Community, Following, Friends, STEM, LIVE, Search
 * - Applies live Glass / Pill / Compact styling directly onto the tab strip container
 * - Enforces hidden tabs on layout changes so TikTok never un-hides them on swipe/scroll
 */
public final class HerTopBarStyler {
    private static final int TAG_ORIG_VIS = 0x7F486101;
    private static final int TAG_ORIG_BG = 0x7F486102;
    private static final int TAG_ORIG_PAD = 0x7F486103;
    private static final int TAG_STYLED_BAR = 0x7F486104;
    private static final int TAG_QUICK_DM_CHIP = 0x7F486105;
    private static final int TAG_STRIP_HOOKED = 0x7F486106;
    private static final int TAG_ORIG_CLICK = 0x7F486107;
    private static final int TAG_STYLED_GEOM = 0x7F486108;

    private static final int TAB_UNKNOWN = 0;
    private static final int TAB_FOR_YOU = 1;
    private static final int TAB_FOLLOWING = 2;
    private static final int TAB_SHOP = 3;
    private static final int TAB_EXPLORE = 4;
    private static final int TAB_FRIENDS = 5;
    private static final int TAB_STEM = 6;
    private static final int TAB_LIVE_ITEM = 7;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile WeakReference<Activity> sLastMain = new WeakReference<>(null);
    private static volatile WeakReference<Object> sLastStrip = new WeakReference<>(null);
    private static volatile boolean sListenerRegistered = false;
    private static volatile boolean sApplying = false;
    private static volatile long sLastLayoutReapplyMs = 0L;

    private static final Runnable CONFIG_LISTENER = () -> MAIN.post(HerTopBarStyler::refreshNowInternal);

    private HerTopBarStyler() {}

    /** Direct bytecode hook from MainTabStrip.<init>, LIZIZ(Z), and onPageSelected(I). */
    public static void onMainTabStripUpdated(final Object strip) {
        if (strip == null) return;
        sLastStrip = new WeakReference<>(strip);
        ensureConfigListener();
        Runnable apply = () -> applyToMainTabStrip(strip);
        if (Looper.myLooper() == Looper.getMainLooper()) {
            apply.run();
            MAIN.postDelayed(apply, 160L);
        } else {
            MAIN.post(apply);
        }
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String cls = activity.getClass().getName();
        if (!cls.contains("MainActivity") && !cls.contains("SplashActivity")) return;
        sLastMain = new WeakReference<>(activity);
        ensureConfigListener();
        MAIN.postDelayed(HerTopBarStyler::refreshNowInternal, 160L);
        MAIN.postDelayed(HerTopBarStyler::refreshNowInternal, 650L);
    }

    public static void refreshActive() {
        MAIN.post(HerTopBarStyler::refreshNowInternal);
    }

    private static void ensureConfigListener() {
        if (!sListenerRegistered) {
            sListenerRegistered = true;
            HerTokConfig.addChangeListener(CONFIG_LISTENER);
        }
    }

    private static void refreshNowInternal() {
        Object strip = sLastStrip.get();
        if (strip != null) {
            applyToMainTabStrip(strip);
            return;
        }
        Activity a = sLastMain.get();
        if (a == null || a.isFinishing()) a = HerTokProvider.getTopActivity();
        if (a != null && !a.isFinishing()) {
            applyFallbackToActivity(a);
        }
    }

    private static void applyToMainTabStrip(final Object strip) {
        if (strip == null || sApplying) return;
        sApplying = true;
        try {
            Object rawFrame = readField(strip, "LL");
            Object rawScroll = readField(strip, "LLJJIJI");
            FrameLayout headerFrame = (rawFrame instanceof FrameLayout) ? (FrameLayout) rawFrame : null;
            ViewGroup tabScroll = (rawScroll instanceof ViewGroup) ? (ViewGroup) rawScroll : null;

            Context ctx = tabScroll != null ? tabScroll.getContext()
                    : (headerFrame != null ? headerFrame.getContext() : null);
            Activity act = unwrapActivity(ctx);
            if (act == null || act.isFinishing()) act = sLastMain.get();
            if (act == null || act.isFinishing()) act = HerTokProvider.getTopActivity();
            if (act == null || act.isFinishing() || act.isDestroyed()) return;
            sLastMain = new WeakReference<>(act);

            if (HerGlassEngine.isInLiveRoom() || HerTokProvider.isOnAuthScreen()) {
                removeQuickChip(act);
                return;
            }

            float d = act.getResources().getDisplayMetrics().density;
            int screenW = act.getResources().getDisplayMetrics().widthPixels;

            boolean hideShop = HerTokConfig.isTopHideShop();
            boolean hideExplore = HerTokConfig.isTopHideExplore();
            boolean hideFollowing = HerTokConfig.isTopHideFollowing();
            boolean hideFriends = HerTokConfig.isTopHideFriends();
            boolean hideStem = HerTokConfig.isTopHideStem();
            boolean hideLive = HerTokConfig.isTopHideLiveBtn();
            boolean hideSearch = HerTokConfig.isTopHideSearchBtn();
            String style = HerTokConfig.getTopBarStyle();

            // 1. Iterate exact LX/04Yu tab items inside LX/03Eu.LL (ArrayList<LX/04Yu>)
            int matchedTabs = 0;
            if (tabScroll != null) {
                Object listObj = readField(tabScroll, "LL");
                if (listObj instanceof List<?>) {
                    List<?> items = (List<?>) listObj;
                    for (int i = 0; i < items.size(); i++) {
                        Object tabItem = items.get(i);
                        if (tabItem == null) continue;
                        String tagStr = invokeStr(tabItem, "LIZIZ");
                        Object rawTag = readField(tabItem, "LJ");
                        View innerView = asView(readField(tabItem, "LIZIZ"));
                        View outerView = asView(readField(tabItem, "LIZLLL"));
                        if (outerView == null && innerView == null) continue;

                        String labelText = collectShortText(innerView != null ? innerView : outerView, 0);
                        int kind = classifyTab(tagStr, rawTag != null ? String.valueOf(rawTag) : "", labelText);
                        matchedTabs++;

                        boolean shouldHide = false;
                        if (kind == TAB_SHOP) shouldHide = hideShop;
                        else if (kind == TAB_EXPLORE) shouldHide = hideExplore;
                        else if (kind == TAB_FOLLOWING) shouldHide = hideFollowing;
                        else if (kind == TAB_FRIENDS) shouldHide = hideFriends;
                        else if (kind == TAB_STEM) shouldHide = hideStem;
                        else if (kind == TAB_LIVE_ITEM) shouldHide = hideLive;
                        else if (kind == TAB_FOR_YOU) shouldHide = false;

                        if (outerView != null) applyTabVisibility(outerView, shouldHide);
                        if (innerView != null && innerView != outerView) {
                            applyTabVisibility(innerView, shouldHide);
                        }
                    }
                }

                // Also walk direct children of inner tab LinearLayout (LLJJIJIIJIL) if any tab lacked LX/04Yu
                if (matchedTabs == 0) {
                    Object innerRow = readField(tabScroll, "LLJJIJIIJIL");
                    if (innerRow instanceof ViewGroup) {
                        ViewGroup rowVg = (ViewGroup) innerRow;
                        for (int i = 0; i < rowVg.getChildCount(); i++) {
                            View ch = rowVg.getChildAt(i);
                            int kind = classifyTab("", "", collectShortText(ch, 0));
                            boolean shouldHide = shouldHideKind(kind, hideShop, hideExplore, hideFollowing, hideFriends, hideStem, hideLive);
                            applyTabVisibility(ch, shouldHide);
                        }
                    }
                }

                // 2. Apply Glass / Pill / Compact style directly on the tab scroll container
                if (headerFrame != null) {
                    headerFrame.setClipChildren(false);
                    headerFrame.setClipToPadding(false);
                }
                applyBarContainerStyle(act, tabScroll, style, d);

                // 3. Keep throttled layout guard so TikTok animations cannot restore hidden tabs (zero requestLayout loop!)
                if (tabScroll.getTag(TAG_STRIP_HOOKED) == null) {
                    tabScroll.setTag(TAG_STRIP_HOOKED, Boolean.TRUE);
                    final WeakReference<Object> ref = new WeakReference<>(strip);
                    tabScroll.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                        boolean boundsChanged = (l != ol) || (t != ot) || (r != or) || (b != ob);
                        if (!boundsChanged) return;
                        long now = android.os.SystemClock.uptimeMillis();
                        if (now - sLastLayoutReapplyMs < 280L) return;
                        sLastLayoutReapplyMs = now;
                        Object st = ref.get();
                        if (st != null && !sApplying) {
                            v.post(() -> applyToMainTabStrip(st));
                        }
                    });
                }
            }

            // 4. Hide/restore top-left LIVE and top-right Search buttons in headerFrame and its parent container
            int maxTopY = Math.round(165 * d);
            if (headerFrame != null) {
                applyCornerButtonsInTree(headerFrame, tabScroll, maxTopY, screenW, d, hideLive, hideSearch, 0);
                ViewParent hp = headerFrame.getParent();
                if (hp instanceof ViewGroup) {
                    applyCornerButtonsInTree((ViewGroup) hp, tabScroll, maxTopY, screenW, d, hideLive, hideSearch, 0);
                }
            } else {
                View root = act.findViewById(android.R.id.content);
                if (root instanceof ViewGroup) {
                    applyCornerButtonsInTree((ViewGroup) root, tabScroll, maxTopY, screenW, d, hideLive, hideSearch, 0);
                }
            }

            // 5. Optional quick "Из ЛС" pill on Home feed
            View root = act.findViewById(android.R.id.content);
            boolean stripShowing = (tabScroll != null && tabScroll.isShown())
                    || (headerFrame != null && headerFrame.isShown());
            syncQuickDmChip(act, root, d, stripShowing);
        } catch (Throwable ignored) {
        } finally {
            sApplying = false;
        }
    }

    private static void applyFallbackToActivity(Activity act) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        if (HerGlassEngine.isInLiveRoom() || HerTokProvider.isOnAuthScreen()) {
            removeQuickChip(act);
            return;
        }
        try {
            View root = act.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            float d = act.getResources().getDisplayMetrics().density;
            int screenW = act.getResources().getDisplayMetrics().widthPixels;
            int maxTopY = Math.round(165 * d);
            applyCornerButtonsInTree((ViewGroup) root, null, maxTopY, screenW, d,
                    HerTokConfig.isTopHideLiveBtn(), HerTokConfig.isTopHideSearchBtn(), 0);
            syncQuickDmChip(act, root, d, false);
        } catch (Throwable t) {
            HerLog.w("HerTopBarStyler", "clearAll failed", t);
        }
    }

    private static boolean shouldHideKind(
            int kind, boolean hideShop, boolean hideExplore,
            boolean hideFollowing, boolean hideFriends, boolean hideStem, boolean hideLive) {
        if (kind == TAB_SHOP) return hideShop;
        if (kind == TAB_EXPLORE) return hideExplore;
        if (kind == TAB_FOLLOWING) return hideFollowing;
        if (kind == TAB_FRIENDS) return hideFriends;
        if (kind == TAB_STEM) return hideStem;
        if (kind == TAB_LIVE_ITEM) return hideLive;
        return false;
    }

    private static int classifyTab(String tag, String rawTag, String label) {
        String combined = ((tag == null ? "" : tag) + " "
                + (rawTag == null ? "" : rawTag) + " "
                + (label == null ? "" : label)).trim().toLowerCase(Locale.ROOT);
        if (combined.isEmpty()) return TAB_UNKNOWN;

        // Protect "For You" / "Рекомендации" first so it is NEVER hidden
        if (combined.contains("for you") || combined.contains("homepage_hot")
                || combined.contains("рекоменд") || combined.equals("fyp")
                || combined.contains("tab_for_you") || combined.contains("foryou")) {
            return TAB_FOR_YOU;
        }
        if (combined.contains("shop") || combined.contains("mall")
                || combined.contains("ecom") || combined.contains("магаз")
                || combined.contains("товар")) {
            return TAB_SHOP;
        }
        if (combined.contains("stem") || combined.contains("наук")) {
            return TAB_STEM;
        }
        if (combined.contains("follow") || combined.contains("подпис")) {
            return TAB_FOLLOWING;
        }
        if (combined.contains("friend") || combined.contains("друз")) {
            return TAB_FRIENDS;
        }
        if (combined.contains("explore") || combined.contains("nearby")
                || combined.contains("popular") || combined.contains("discover")
                || combined.contains("community") || combined.contains("topic")
                || combined.contains("сообщ") || combined.contains("обзор")
                || combined.contains("рядом") || combined.contains("интерес")
                || combined.contains("популяр") || combined.contains("репост")) {
            return TAB_EXPLORE;
        }
        if (combined.equals("live") || combined.contains("homepage_live")
                || combined.contains("live_tab") || combined.contains("эфир")
                || combined.contains("трансляц")) {
            return TAB_LIVE_ITEM;
        }
        return TAB_UNKNOWN;
    }

    private static void applyCornerButtonsInTree(
            ViewGroup vg, View skipSubtree, int maxTopY, int screenW, float d,
            boolean hideLive, boolean hideSearch, int depth) {
        if (vg == null || vg == skipSubtree || depth > 8 || vg.getId() == TAG_QUICK_DM_CHIP) return;
        int minBtn = Math.round(18 * d);
        int maxBtn = Math.round(76 * d);
        int[] loc = new int[2];

        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch == null || ch == skipSubtree || ch.getId() == TAG_QUICK_DM_CHIP) continue;
            boolean alreadyTagged = ch.getTag(TAG_ORIG_VIS) != null;
            if (ch.getVisibility() == View.VISIBLE || alreadyTagged) {
                ch.getLocationOnScreen(loc);
                int w = ch.getWidth();
                int h = ch.getHeight();
                boolean inTopBand = (loc[1] >= 0 && loc[1] < maxTopY) || alreadyTagged;
                boolean btnSize = (w >= minBtn && w <= maxBtn && h >= minBtn && h <= maxBtn) || alreadyTagged;
                if (inTopBand && btnSize) {
                    String meta = buildDeepMeta(ch, 0);
                    int centerX = loc[0] + w / 2;
                    boolean isLeftSlot = centerX < screenW * 0.28f;
                    boolean isRightSlot = centerX > screenW * 0.72f;
                    boolean isLiveBtn = isLeftSlot && (meta.contains("live") || meta.contains("эфир")
                            || meta.contains("трансляц") || meta.contains("left_icon")
                            || meta.contains("top_left") || meta.contains("tv_icon"));
                    boolean isSearchBtn = isRightSlot && (meta.contains("search") || meta.contains("поиск")
                            || meta.contains("искать") || meta.contains("right_icon")
                            || meta.contains("top_right") || meta.contains("magnif"));
                    if (isLiveBtn) {
                        applyTabVisibility(ch, hideLive);
                        continue;
                    }
                    if (isSearchBtn) {
                        applyTabVisibility(ch, hideSearch);
                        continue;
                    }
                }
            }
            if (ch instanceof ViewGroup && ch.getVisibility() == View.VISIBLE) {
                applyCornerButtonsInTree((ViewGroup) ch, skipSubtree, maxTopY, screenW, d, hideLive, hideSearch, depth + 1);
            }
        }
    }

    private static String buildDeepMeta(View v, int depth) {
        if (v == null || depth > 3) return "";
        StringBuilder sb = new StringBuilder();
        CharSequence cd = v.getContentDescription();
        if (cd != null) sb.append(cd).append(' ');
        Object tag = v.getTag();
        if (tag instanceof String) sb.append(tag).append(' ');
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() <= 24) sb.append(t).append(' ');
        }
        try {
            if (v.getId() != View.NO_ID && v.getResources() != null) {
                sb.append(v.getResources().getResourceEntryName(v.getId())).append(' ');
            }
        } catch (Throwable t) {
            HerLog.w("HerTopBarStyler", "buildDeepMeta res id failed", t);
        }
        if (v instanceof ViewGroup && depth < 3) {
            ViewGroup vg = (ViewGroup) v;
            int n = Math.min(vg.getChildCount(), 6);
            for (int i = 0; i < n; i++) {
                sb.append(buildDeepMeta(vg.getChildAt(i), depth + 1)).append(' ');
            }
        }
        return sb.toString().toLowerCase(Locale.ROOT);
    }

    private static String collectShortText(View v, int depth) {
        if (v == null || depth > 4) return "";
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0 && cs.length() <= 30) {
                return cs.toString().trim();
            }
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0 && cd.length() <= 30 && !(v instanceof ViewGroup)) {
            return cd.toString().trim();
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                String s = collectShortText(vg.getChildAt(i), depth + 1);
                if (!s.isEmpty()) return s;
            }
        }
        return cd != null ? cd.toString().trim() : "";
    }

    private static void applyTabVisibility(View v, boolean hide) {
        if (v == null) return;
        if (hide) {
            if (v.getTag(TAG_ORIG_VIS) == null) {
                v.setTag(TAG_ORIG_VIS, Integer.valueOf(v.getVisibility()));
                v.setTag(TAG_ORIG_CLICK, Boolean.valueOf(v.isClickable()));
            }
            if (v.getVisibility() != View.GONE) v.setVisibility(View.GONE);
            if (v.getAlpha() > 0.01f) v.setAlpha(0f);
            if (v.isClickable()) v.setClickable(false);
        } else {
            Object saved = v.getTag(TAG_ORIG_VIS);
            if (saved instanceof Integer) {
                v.setTag(TAG_ORIG_VIS, null);
                int orig = (Integer) saved;
                if (v.getVisibility() != orig) v.setVisibility(orig);
                if (v.getAlpha() < 0.99f) v.setAlpha(1f);
                Object origClick = v.getTag(TAG_ORIG_CLICK);
                v.setTag(TAG_ORIG_CLICK, null);
                if (origClick instanceof Boolean) v.setClickable((Boolean) origClick);
            }
        }
    }

    private static void applyBarContainerStyle(Activity act, ViewGroup bar, String style, float d) {
        if (bar == null) return;
        if (bar.getTag(TAG_ORIG_PAD) == null) {
            bar.setTag(TAG_ORIG_BG, bar.getBackground());
            bar.setTag(TAG_ORIG_PAD, new int[]{
                    bar.getPaddingLeft(), bar.getPaddingTop(),
                    bar.getPaddingRight(), bar.getPaddingBottom()});
        }
        if (style == null || style.isEmpty() || "default".equalsIgnoreCase(style)) {
            restoreBarContainer(bar);
            return;
        }

        HerTokTheme theme = HerTokTheme.resolve(act);
        bar.setTag(TAG_STYLED_BAR, style);
        // Preserve TikTok's original horizontal padding so tabs ("Подписки" / "Рекомендации") NEVER clip,
        // and use asymmetric vertical inset so the capsule wraps the text snugly while keeping the
        // bottom active-tab underline indicator cleanly INSIDE the capsule.
        int[] origPad = (bar.getTag(TAG_ORIG_PAD) instanceof int[] && ((int[]) bar.getTag(TAG_ORIG_PAD)).length == 4)
                ? (int[]) bar.getTag(TAG_ORIG_PAD) : new int[]{0, 0, 0, 0};
        bar.setPadding(origPad[0], origPad[1], origPad[2], origPad[3]);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        bar.setHorizontalFadingEdgeEnabled(false);
        bar.setVerticalFadingEdgeEnabled(false);
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setClipToOutline(false);
        }

        int barW = bar.getWidth();
        int barH = bar.getHeight();
        int targetPillH = Math.round(38f * d);
        int hPad = Math.round(16f * d);
        int iLeft = 0;
        int iRight = 0;
        int vTop = 0;
        int vBottom = 0;
        int[] tabBounds = measureVisibleTabsBoundsInBar(bar);
        if (tabBounds != null && barW > 0 && barH > 0) {
            if (barH > targetPillH) {
                float tabsCenterY = (tabBounds[1] + tabBounds[3]) * 0.5f;
                int pillTop = Math.max(0, Math.round(tabsCenterY - targetPillH * 0.5f));
                int pillBot = Math.min(barH, pillTop + targetPillH);
                if (pillBot - pillTop < targetPillH && pillBot == barH) {
                    pillTop = Math.max(0, barH - targetPillH);
                }
                vTop = pillTop;
                vBottom = Math.max(0, barH - pillBot);
            }
            int spanW = tabBounds[2] - tabBounds[0];
            if (spanW > 12 && barW > spanW + Math.round(4f * d)) {
                int candL = Math.max(0, tabBounds[0] - hPad);
                int candR = Math.max(0, barW - (tabBounds[2] + hPad));
                if (barW - candL - candR >= spanW + Math.round(12f * d)) {
                    iLeft = candL;
                    iRight = candR;
                }
            }
        } else if (barH > targetPillH) {
            vTop = (barH - targetPillH) / 2;
            vBottom = Math.max(0, barH - targetPillH - vTop);
        }

        boolean useLiveGlass = HerTokConfig.isLiquidGlassActive() && !HerGlassEngine.isInLiveRoom();
        String geomKey = style + "|" + iLeft + "|" + vTop + "|" + iRight + "|" + vBottom + "|" + useLiveGlass;
        if (geomKey.equals(bar.getTag(TAG_STYLED_GEOM)) && bar.getBackground() != null) {
            return;
        }
        bar.setTag(TAG_STYLED_GEOM, geomKey);
        if ("glass".equalsIgnoreCase(style)) {
            Drawable fallback = buildGlassCapsule(0x467E8BA6, 0x264D5870, 0x70FFFFFF, Math.max(1f, 0.95f * d));
            Drawable pill = useLiveGlass
                    ? HerGlassEngine.createGlassDrawable(bar, false, 999f, true, false, fallback)
                    : fallback;
            bar.setBackground(new android.graphics.drawable.InsetDrawable(pill, iLeft, vTop, iRight, vBottom));
            bar.setScaleX(1f);
            bar.setScaleY(1f);
        } else if ("pill".equalsIgnoreCase(style)) {
            Drawable fallback = buildGlassCapsule(0x6E242936, 0x4E141822, 0x56FFFFFF, Math.max(1f, 0.90f * d));
            Drawable pill = useLiveGlass
                    ? HerGlassEngine.createGlassDrawable(bar, false, 999f, true, false, fallback)
                    : fallback;
            bar.setBackground(new android.graphics.drawable.InsetDrawable(pill, iLeft, vTop, iRight, vBottom));
            bar.setScaleX(1f);
            bar.setScaleY(1f);
        } else if ("compact".equalsIgnoreCase(style)) {
            Drawable fallback = buildGlassCapsule(0x5A202530, 0x3C12161E, 0x44FFFFFF, Math.max(1f, 0.80f * d));
            Drawable pill = useLiveGlass
                    ? HerGlassEngine.createGlassDrawable(bar, false, 999f, true, false, fallback)
                    : fallback;
            bar.setBackground(new android.graphics.drawable.InsetDrawable(pill, iLeft, vTop, iRight, vBottom));
            bar.setScaleX(0.92f);
            bar.setScaleY(0.92f);
        }
    }

    private static int[] measureVisibleTabsBoundsInBar(ViewGroup bar) {
        if (bar == null || bar.getWidth() <= 0 || bar.getHeight() <= 0) return null;
        int[] barLoc = new int[2];
        bar.getLocationOnScreen(barLoc);
        int[] res = new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
        collectTabTextBounds(bar, barLoc[0], barLoc[1], 0, res);
        if (res[0] == Integer.MAX_VALUE || res[2] <= res[0] || res[3] <= res[1]) return null;
        return res;
    }

    private static void collectTabTextBounds(View v, int barOriginX, int barOriginY, int depth, int[] out) {
        if (v == null || depth > 5 || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) return;
        if (v instanceof TextView && v.getHeight() > 0 && v.getWidth() > 0) {
            CharSequence txt = ((TextView) v).getText();
            if (txt != null && txt.length() > 0) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                int left = loc[0] - barOriginX;
                int top = loc[1] - barOriginY;
                int right = left + v.getWidth();
                int bot = top + v.getHeight();
                if (left < out[0]) out[0] = left;
                if (top < out[1]) out[1] = top;
                if (right > out[2]) out[2] = right;
                if (bot > out[3]) out[3] = bot;
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectTabTextBounds(vg.getChildAt(i), barOriginX, barOriginY, depth + 1, out);
            }
        }
    }

    private static Drawable buildGlassCapsule(int topColor, int bottomColor, int strokeColor, float strokePx) {
        android.graphics.drawable.GradientDrawable gd = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{topColor, bottomColor});
        gd.setShape(android.graphics.drawable.GradientDrawable.RECTANGLE);
        gd.setCornerRadius(999f);
        gd.setStroke(Math.max(1, Math.round(strokePx)), strokeColor);
        return gd;
    }

    private static void restoreBarContainer(ViewGroup bar) {
        if (bar == null || bar.getTag(TAG_STYLED_BAR) == null) return;
        bar.setTag(TAG_STYLED_BAR, null);
        bar.setTag(TAG_STYLED_GEOM, null);
        Object bg = bar.getTag(TAG_ORIG_BG);
        bar.setBackground(bg instanceof Drawable ? (Drawable) bg : null);
        Object pad = bar.getTag(TAG_ORIG_PAD);
        if (pad instanceof int[] && ((int[]) pad).length == 4) {
            int[] p = (int[]) pad;
            bar.setPadding(p[0], p[1], p[2], p[3]);
        }
        bar.setScaleX(1f);
        bar.setScaleY(1f);
        if (Build.VERSION.SDK_INT >= 21) {
            bar.setClipToOutline(false);
            bar.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        }
    }

    private static void removeQuickChip(Activity act) {
        try {
            View root = act.findViewById(android.R.id.content);
            if (root instanceof FrameLayout) {
                View chip = root.findViewById(TAG_QUICK_DM_CHIP);
                if (chip != null) ((FrameLayout) root).removeView(chip);
            }
        } catch (Throwable t) {
            HerLog.w("HerTopBarStyler", "removeQuickChip failed", t);
        }
    }

    private static void syncQuickDmChip(Activity act, View root, float d, boolean onFeedHeader) {
        if (!(root instanceof FrameLayout)) return;
        FrameLayout fl = (FrameLayout) root;
        View existing = fl.findViewById(TAG_QUICK_DM_CHIP);
        boolean want = HerTokConfig.isTopShowDmBtn() && onFeedHeader && !HerGlassEngine.isInLiveRoom();
        if (!want) {
            if (existing != null) fl.removeView(existing);
            return;
        }
        if (existing != null) {
            existing.setVisibility(View.VISIBLE);
            View lbl = existing.findViewWithTag("ht_dm_chip_txt");
            if (lbl instanceof TextView) {
                ((TextView) lbl).setText(HerLang.tr("Личка", "DMs"));
            }
            return;
        }
        LinearLayout pill = new LinearLayout(act);
        pill.setId(TAG_QUICK_DM_CHIP);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(11 * d), Math.round(5 * d));
        Drawable chipFallback = HerMaxShapes.rippleRounded(
                0x6E121622, 0x44FFFFFF, 0x40FFFFFF, Math.max(1f, 0.85f * d), 999f);
        if (HerTokConfig.isLiquidGlassActive() && !HerGlassEngine.isInLiveRoom()) {
            pill.setBackground(HerGlassEngine.createGlassDrawable(pill, false, 999f, true, false, chipFallback));
            HerMaxSheet.clipRoundedOutline(pill, 999f);
        } else {
            pill.setBackground(chipFallback);
        }

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerVectorIcons.ICON_DM_FEED, Color.WHITE, false));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(13 * d), Math.round(13 * d));
        ilp.rightMargin = Math.round(5 * d);
        pill.addView(ico, ilp);

        TextView tv = new TextView(act);
        tv.setTag("ht_dm_chip_txt");
        tv.setText(HerLang.tr("Личка", "DMs"));
        tv.setTextColor(Color.WHITE);
        tv.setTextSize(11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pill.addView(tv);

        pill.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            HerDmFeed.showFullscreenFeed(act);
        });
        pill.setOnLongClickListener(v -> {
            HerMotion.hapticTick(v);
            HerWatchLater.showSheet(act);
            return true;
        });

        int topInset = Math.round(88 * d);
        if (Build.VERSION.SDK_INT >= 23 && fl.getRootWindowInsets() != null) {
            try {
                topInset = fl.getRootWindowInsets().getSystemWindowInsetTop() + Math.round(52 * d);
            } catch (Throwable t) {
                HerLog.w("HerTopBarStyler", "quick dm topInset failed", t);
            }
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        lp.leftMargin = Math.round(14 * d);
        lp.topMargin = topInset;
        fl.addView(pill, lp);
    }

    public static String styleTitle(String style) {
        if ("glass".equalsIgnoreCase(style)) return HerLang.tr("Стекло", "Glass");
        if ("pill".equalsIgnoreCase(style)) return HerLang.tr("Капсула", "Pill");
        if ("compact".equalsIgnoreCase(style)) return HerLang.tr("Компакт", "Compact");
        return HerLang.tr("Стандарт", "Default");
    }

    private static View asView(Object o) {
        return o instanceof View ? (View) o : null;
    }

    private static Activity unwrapActivity(Context ctx) {
        int guard = 0;
        while (ctx instanceof ContextWrapper && guard++ < 10) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return ctx instanceof Activity ? (Activity) ctx : null;
    }

    private static Object readField(Object obj, String name) {
        if (obj == null) return null;
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Throwable t) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static String invokeStr(Object obj, String name) {
        if (obj == null) return "";
        try {
            Method m = obj.getClass().getMethod(name);
            Object v = m.invoke(obj);
            return v instanceof String ? ((String) v).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }
}
