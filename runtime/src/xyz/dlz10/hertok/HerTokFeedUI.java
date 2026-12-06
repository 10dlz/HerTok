/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Улучшения ленты HerTok:
 * - Событийная привязка даты публикации и флага страны прямо к карточке видео (с открытием меню X-Ray).
 * - Выборочное скрытие правой панели кнопок (Zen-режим и отдельные слоты).
 * - Скругление превью-карточек сетки (8dp).
 */
public final class HerTokFeedUI {
    public static final int SLOT_DIGG = 1;
    public static final int SLOT_COMMENT = 2;
    public static final int SLOT_FAVORITE = 3;
    public static final int SLOT_SHARE = 4;

    private static final int FALLBACK_POST_TIME_ID = 0x7f0a9592;
    private static final int FALLBACK_TITLE_ID = 0x7f0a89bc;
    private static final int TAG_DATE_BINDER = 0x48544442;
    private static final int TAG_RAIL_SLOT = 0x4854524C;
    private static final int TAG_FALLBACK_PILL = 0x48544650;
    private static final int TAG_LAYOUT_HOOKED = 0x48544C48;
    private static final int TAG_DATE_SLOT_HOOKED = 0x48544453;

    private static volatile int sIdsResolvedForHash = 0;
    private static volatile int sIdPostTime = 0;
    private static volatile int sIdTitle = 0;
    private static volatile int sIdAuthorRow = 0;
    private static volatile int sIdAuthorDot = 0;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Method> METHOD_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> KNOWN_ISO = new HashSet<>();
    private static final LinkedHashMap<String, PostMeta> META_LRU = new LinkedHashMap<>(48, 0.75f, true);
    private static final LinkedHashMap<String, WeakReference<View>> CELL_BY_AID = new LinkedHashMap<>(32, 0.75f, true);

    private static volatile int sCoverResId = 0;

    static {
        for (String iso : Locale.getISOCountries()) {
            KNOWN_ISO.add(iso.toUpperCase(Locale.ROOT));
        }
    }

    private HerTokFeedUI() {}

    private static final class PostMeta {
        final String aid;
        final long epochSec;
        final String authorUid;
        final String author;
        final String handle;
        final String regionIso;
        final String shortLabel;

        PostMeta(String aid, long epochSec, String authorUid, String author, String handle, String regionIso, String shortLabel) {
            this.aid = aid;
            this.epochSec = epochSec;
            this.authorUid = authorUid;
            this.author = author;
            this.handle = handle;
            this.regionIso = regionIso;
            this.shortLabel = shortLabel;
        }
    }

    public static String formatDescWithDate(Aweme aweme) {
        if (aweme == null) return null;
        try {
            return aweme.getDesc();
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void bindAuthorDate(Object holder) {
        if (holder == null) return;
        try {
            Object itemParams = resolveAssemPayload(holder);
            Object post = callZero(itemParams, "getAweme");
            if (post instanceof Aweme) HerTokDownloader.indexAweme((Aweme) post);
            Object rootView = callZero(holder, "getContentView");
            if (!(rootView instanceof View)) rootView = callZero(holder, "bo");
            if (!(rootView instanceof View) || post == null) return;
            PostMeta meta = buildAndCacheMeta(post);
            if (meta == null) return;

            final View cell = (View) rootView;
            MAIN.post(() -> {
                synchronized (CELL_BY_AID) {
                    CELL_BY_AID.put(meta.aid, new WeakReference<>(cell));
                    if (CELL_BY_AID.size() > 36) {
                        CELL_BY_AID.remove(CELL_BY_AID.keySet().iterator().next());
                    }
                }
                attachMetaToCell(cell, meta);
            });
        } catch (Throwable ignored) {
        }
    }

    public static void keepPostTimeVisible(Object holder) {
        if (holder == null) return;
        try {
            Object rootView = callZero(holder, "getContentView");
            if (!(rootView instanceof View)) rootView = callZero(holder, "bo");
            if (!(rootView instanceof View)) return;
            View cell = (View) rootView;
            Object tag = cell.getTag(TAG_DATE_BINDER);
            if (tag instanceof PostMeta) {
                syncDateVisuals(cell, (PostMeta) tag);
            } else {
                bindAuthorDate(holder);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void bindPostDate(Object holder, Object post) {
        if (holder == null || post == null) return;
        try {
            if (post instanceof Aweme) HerTokDownloader.indexAweme((Aweme) post);
            PostMeta meta = buildAndCacheMeta(post);
            Object fallbackView = callZero(holder, "getContentView");
            MAIN.post(() -> {
                View target = null;
                if (meta != null) {
                    synchronized (CELL_BY_AID) {
                        WeakReference<View> ref = CELL_BY_AID.get(meta.aid);
                        if (ref != null) {
                            View candidate = ref.get();
                            if (candidate != null && candidate.isAttachedToWindow()) target = candidate;
                        }
                    }
                }
                if (target == null && fallbackView instanceof View) {
                    target = (View) fallbackView;
                }
                if (target != null && meta != null) {
                    attachMetaToCell(target, meta);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void ensureFeedIds(Context ctx) {
        if (ctx == null) return;
        String pkg = ctx.getPackageName();
        int h = pkg != null ? pkg.hashCode() : 1;
        if (sIdsResolvedForHash == h) return;
        sIdsResolvedForHash = h;
        try {
            int pt = ctx.getResources().getIdentifier("tv_post_time", "id", pkg);
            sIdPostTime = pt > 0 ? pt : FALLBACK_POST_TIME_ID;
            int tt = ctx.getResources().getIdentifier("title", "id", pkg);
            sIdTitle = tt > 0 ? tt : FALLBACK_TITLE_ID;
            sIdAuthorRow = ctx.getResources().getIdentifier("v5x", "id", pkg);
            sIdAuthorDot = ctx.getResources().getIdentifier("yp7", "id", pkg);
        } catch (Throwable ignored) {
            sIdPostTime = FALLBACK_POST_TIME_ID;
            sIdTitle = FALLBACK_TITLE_ID;
        }
    }

    private static void attachMetaToCell(View cell, PostMeta meta) {
        if (cell == null || meta == null) return;
        ensureFeedIds(cell.getContext());
        cell.setTag(TAG_DATE_BINDER, meta);
        bindAuthorBadgeInCell(cell, meta);
        syncDateVisuals(cell, meta);

        // Attach once per cell so layout passes refresh the label without any global PreDraw loop
        if (cell.getTag(TAG_LAYOUT_HOOKED) == null) {
            cell.setTag(TAG_LAYOUT_HOOKED, Boolean.TRUE);
            cell.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                Object tag = v.getTag(TAG_DATE_BINDER);
                if (tag instanceof PostMeta) {
                    syncDateVisuals(v, (PostMeta) tag);
                }
            });
        }
    }

    private static void bindAuthorBadgeInCell(View cell, PostMeta meta) {
        if (cell == null || meta == null || meta.authorUid.isEmpty()) return;
        try {
            View scope = locateFeedCellRoot(cell);
            if (sIdAuthorRow > 0) {
                View row = locateViewByIdUpward(scope, sIdAuthorRow);
                if (row != null) scope = row;
            }
            TextView titleTv = sIdTitle > 0 ? locateTextViewById(scope, sIdTitle) : null;
            if (titleTv != null) {
                HerTokBadges.bindUidToView(titleTv, meta.authorUid, meta.handle, meta.author);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void syncDateVisuals(View cell, PostMeta meta) {
        ensureFeedIds(cell.getContext());
        View scope = locateFeedCellRoot(cell);
        HerSeekBar.syncCellClearance(scope);
        TextView nativeSlot = locateNativeDateTextView(scope);
        if (nativeSlot == null) nativeSlot = locateNativeDateTextView(cell);
        if (!HerTokConfig.isShowDates()) {
            if (nativeSlot != null && nativeSlot.getVisibility() == View.VISIBLE) {
                CharSequence cur = nativeSlot.getText();
                String curStr = cur != null ? cur.toString() : "";
                if (curStr.contains(meta.shortLabel)) {
                    nativeSlot.setVisibility(View.GONE);
                }
            }
            hideFallbackPill(scope);
            hideFallbackPill(cell);
            return;
        }

        boolean commentsShown = isCommentSheetVisible(cell.getRootView());
        if (nativeSlot != null) {
            if (commentsShown) {
                if (nativeSlot.getVisibility() != View.GONE) nativeSlot.setVisibility(View.GONE);
                return;
            }
            boolean dotVisible = false;
            if (sIdAuthorDot > 0) {
                View dot = locateViewByIdUpward(scope, sIdAuthorDot);
                dotVisible = dot != null && dot.getVisibility() == View.VISIBLE;
            }
            String wantText = dotVisible ? meta.shortLabel : ("· " + meta.shortLabel);
            nativeSlot.setTag(TAG_DATE_BINDER, wantText);
            applyDateSlotStyle(nativeSlot, wantText);
            nativeSlot.setOnClickListener(v -> showPostDetailsDialog(v.getContext(), meta));
            ensureDateSlotGuard(nativeSlot);
            hideFallbackPill(scope);
            hideFallbackPill(cell);
        } else if (!commentsShown) {
            ViewGroup targetContainer = locateFallbackContainer(scope);
            if (targetContainer instanceof FrameLayout) {
                mountCornerPill(targetContainer, meta);
            }
        }
    }

    private static void applyDateSlotStyle(TextView nativeSlot, String wantText) {
        if (nativeSlot == null) return;
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try {
                nativeSlot.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
            } catch (Throwable ignored) {
            }
        }
        CharSequence cur = nativeSlot.getText();
        if (cur == null || !wantText.equals(cur.toString())) {
            nativeSlot.setText(wantText);
        }
        nativeSlot.setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 12.5f);
        nativeSlot.setSingleLine(true);
        nativeSlot.setMaxLines(1);
        nativeSlot.setMaxWidth(Integer.MAX_VALUE);
        nativeSlot.setIncludeFontPadding(false);
        nativeSlot.setPadding(0, 0, 0, 0);
        ViewGroup.LayoutParams lp = nativeSlot.getLayoutParams();
        if (lp != null) {
            boolean changed = false;
            if (lp.width == 0) {
                lp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                changed = true;
            }
            if (lp instanceof android.widget.LinearLayout.LayoutParams) {
                android.widget.LinearLayout.LayoutParams llp = (android.widget.LinearLayout.LayoutParams) lp;
                if (llp.weight != 0f) { llp.weight = 0f; changed = true; }
                if (llp.gravity != Gravity.CENTER_VERTICAL) { llp.gravity = Gravity.CENTER_VERTICAL; changed = true; }
                if (llp.topMargin != 0) { llp.topMargin = 0; changed = true; }
                if (llp.bottomMargin != 0) { llp.bottomMargin = 0; changed = true; }
            }
            if (changed) nativeSlot.setLayoutParams(lp);
        }
        nativeSlot.setMinWidth(0);
        nativeSlot.setMinimumWidth(0);
        if (nativeSlot.getVisibility() != View.VISIBLE) nativeSlot.setVisibility(View.VISIBLE);
        if (Math.abs(nativeSlot.getAlpha() - 0.82f) > 0.02f) nativeSlot.setAlpha(0.82f);
    }

    private static void ensureDateSlotGuard(TextView nativeSlot) {
        if (nativeSlot == null || nativeSlot.getTag(TAG_DATE_SLOT_HOOKED) != null) return;
        nativeSlot.setTag(TAG_DATE_SLOT_HOOKED, Boolean.TRUE);
        nativeSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!HerTokConfig.isShowDates() || !(v instanceof TextView)) return;
            Object tag = v.getTag(TAG_DATE_BINDER);
            if (!(tag instanceof String) || ((String) tag).isEmpty()) return;
            if (isCommentSheetVisible(v.getRootView())) return;
            final TextView tv = (TextView) v;
            final String want = (String) tag;
            if (tv.getVisibility() != View.VISIBLE
                    || tv.getMaxWidth() < Integer.MAX_VALUE / 2
                    || (tv.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams
                    && ((android.widget.LinearLayout.LayoutParams) tv.getLayoutParams()).gravity != Gravity.CENTER_VERTICAL)
                    || !want.equals(String.valueOf(tv.getText()))) {
                tv.post(() -> {
                    if (HerTokConfig.isShowDates() && !isCommentSheetVisible(tv.getRootView())) {
                        Object curTag = tv.getTag(TAG_DATE_BINDER);
                        if (curTag instanceof String) applyDateSlotStyle(tv, (String) curTag);
                    }
                });
            }
        });
    }

    private static View locateFeedCellRoot(View v) {
        View cur = v;
        int minW = Math.round(v.getResources().getDisplayMetrics().widthPixels * 0.70f);
        int minH = Math.round(v.getResources().getDisplayMetrics().heightPixels * 0.30f);
        for (int step = 0; cur != null && step < 12; step++) {
            Object parent = cur.getParent();
            if (!(parent instanceof View)) break;
            String pName = parent.getClass().getName();
            if (pName.contains("ViewPager") || pName.contains("RecyclerView")) break;
            cur = (View) parent;
            if (cur.findViewById(sIdPostTime) != null && cur.getWidth() >= minW && cur.getHeight() >= minH) {
                break;
            }
        }
        return cur != null ? cur : v;
    }

    private static void hideFallbackPill(View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) root;
        for (int i = vg.getChildCount() - 1; i >= 0; i--) {
            View ch = vg.getChildAt(i);
            if (ch instanceof TextView && Boolean.TRUE.equals(ch.getTag(TAG_FALLBACK_PILL))) {
                vg.removeViewAt(i);
            } else if (ch instanceof ViewGroup) {
                hideFallbackPill(ch);
            }
        }
    }

    private static ViewGroup locateFallbackContainer(View cell) {
        View cur = cell;
        for (int i = 0; cur != null && i < 10; i++) {
            if (cur instanceof FrameLayout && cur.getWidth() >= 600 && cur.getHeight() >= 250) {
                return (ViewGroup) cur;
            }
            Object p = cur.getParent();
            if (!(p instanceof View)) break;
            String pn = p.getClass().getName();
            if (pn.contains("ViewPager") || pn.contains("RecyclerView")) break;
            cur = (View) p;
        }
        return cell instanceof FrameLayout ? (FrameLayout) cell : null;
    }

    private static void mountCornerPill(ViewGroup container, PostMeta meta) {
        TextView pill = null;
        for (int i = 0; i < container.getChildCount(); i++) {
            View ch = container.getChildAt(i);
            if (ch instanceof TextView && Boolean.TRUE.equals(ch.getTag(TAG_FALLBACK_PILL))) {
                pill = (TextView) ch;
                break;
            }
        }
        if (pill == null) {
            float d = container.getResources().getDisplayMetrics().density;
            pill = new TextView(container.getContext());
            pill.setTag(TAG_FALLBACK_PILL, Boolean.TRUE);
            pill.setTextColor(0xD8FFFFFF);
            pill.setTextSize(12f);
            pill.setSingleLine(true);
            pill.setPadding(Math.round(6 * d), Math.round(2 * d), Math.round(6 * d), Math.round(2 * d));
            if (container instanceof FrameLayout) {
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(0x66000000);
                bg.setCornerRadius(10 * d);
                pill.setBackground(bg);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
                lp.leftMargin = Math.round(12 * d);
                Activity act = unwrapActivity(container.getContext());
                int dockTop = HerNavStyler.getActiveDockTopFromBottomPx(act);
                lp.bottomMargin = Math.max(Math.round(108 * d), dockTop + Math.round(46 * d));
                container.addView(pill, lp);
            } else {
                container.addView(pill);
            }
        } else if (container instanceof FrameLayout && pill.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            float d = container.getResources().getDisplayMetrics().density;
            Activity act = unwrapActivity(container.getContext());
            int dockTop = HerNavStyler.getActiveDockTopFromBottomPx(act);
            int wantBot = Math.max(Math.round(108 * d), dockTop + Math.round(46 * d));
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) pill.getLayoutParams();
            if (flp.bottomMargin != wantBot) {
                flp.bottomMargin = wantBot;
                pill.setLayoutParams(flp);
            }
        }
        String want = (container instanceof FrameLayout) ? meta.shortLabel : ("· " + meta.shortLabel);
        if (!want.equals(pill.getText().toString())) {
            pill.setText(want);
        }
        if (pill.getVisibility() != View.VISIBLE) pill.setVisibility(View.VISIBLE);
        pill.setOnClickListener(v -> showPostDetailsDialog(v.getContext(), meta));
    }

    private static View locateViewByIdUpward(View cell, int viewId) {
        View cur = cell;
        for (int step = 0; cur != null && step < 12; step++) {
            View hit = cur.findViewById(viewId);
            if (hit != null) return hit;
            Object parent = cur.getParent();
            if (!(parent instanceof View)) break;
            String pName = parent.getClass().getName();
            if (pName.contains("ViewPager") || pName.contains("RecyclerView")) break;
            cur = (View) parent;
        }
        return null;
    }

    private static TextView locateTextViewById(View cell, int viewId) {
        View hit = locateViewByIdUpward(cell, viewId);
        return hit instanceof TextView ? (TextView) hit : null;
    }

    private static TextView locateNativeDateTextView(View cell) {
        if (sIdPostTime <= 0 || cell == null) return null;
        if (sIdAuthorRow > 0) {
            View row = locateViewByIdUpward(cell, sIdAuthorRow);
            if (row != null) {
                View hit = row.findViewById(sIdPostTime);
                if (hit instanceof TextView) return (TextView) hit;
            }
        }
        return locateTextViewById(cell, sIdPostTime);
    }

    private static void showPostDetailsDialog(Context ctx, PostMeta meta) {
        if (ctx == null || meta == null) return;
        try {
            SimpleDateFormat fmt = new SimpleDateFormat("d MMMM yyyy · HH:mm:ss z", Locale.getDefault());
            fmt.setTimeZone(TimeZone.getDefault());
            StringBuilder msg = new StringBuilder();
            msg.append(fmt.format(new Date(meta.epochSec * 1000L)));
            if (!meta.author.isEmpty()) {
                msg.append("\n").append(meta.author);
                if (!meta.handle.isEmpty()) msg.append(" (@").append(meta.handle).append(")");
            }
            if (!meta.regionIso.isEmpty()) {
                msg.append("\nРегион: ").append(HerTokConfig.flagEmoji(meta.regionIso)).append(" · ")
                        .append(HerTokConfig.localizedCountryName(meta.regionIso, meta.regionIso));
            }
            if (!meta.aid.isEmpty()) msg.append("\nID: ").append(meta.aid);

            Activity act = unwrapActivity(ctx);
            if (act != null && !act.isFinishing()) {
                HerTokTheme theme = HerTokTheme.resolve(act);
                HerMaxSheet.showMessageDialog(
                        act,
                        theme,
                        "Дата публикации",
                        msg.toString(),
                        "Меню ролика",
                        () -> {
                            if (!meta.aid.isEmpty()) HerTokDownloader.markAidActive(meta.aid);
                            HerFeedGestures.showVideoActionSheet(act);
                        },
                        "Закрыть",
                        null);
            } else {
                HerFeedGestures.showXRayDialog(ctx, HerTokDownloader.findByAid(meta.aid));
            }
        } catch (Throwable ignored) {
        }
    }

    private static PostMeta buildAndCacheMeta(Object post) {
        String aid = safeStr(callZero(post, "getAid"));
        long sec = safeNum(callZero(post, "getCreateTime"));
        if (sec > 100_000_000_000L) sec /= 1000L;
        if (aid.isEmpty() || sec < 1_000_000_000L) return null;

        synchronized (META_LRU) {
            PostMeta cached = META_LRU.get(aid);
            if (cached != null) return cached;
        }

        Object author = callZero(post, "getAuthor");
        String authorUid = safeStr(callZero(author, "getUid"));
        String nick = HerTokBadges.stripMarkers(safeStr(callZero(author, "getNickname")));
        String handle = safeStr(callZero(author, "getUniqueId"));
        if (!authorUid.isEmpty()) {
            HerTokBadges.observeAccount(authorUid, handle, nick);
        }
        String iso = readPostCountry(post);

        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        fmt.setTimeZone(TimeZone.getDefault());
        String label = fmt.format(new Date(sec * 1000L));
        if (!iso.isEmpty()) label = label + " · " + HerTokConfig.flagEmoji(iso);

        PostMeta meta = new PostMeta(aid, sec, authorUid, nick, handle, iso, label);
        synchronized (META_LRU) {
            META_LRU.put(aid, meta);
            if (META_LRU.size() > 64) META_LRU.remove(META_LRU.keySet().iterator().next());
        }
        return meta;
    }

    private static String readPostCountry(Object post) {
        String iso = safeStr(callZero(post, "getRegion"));
        if (iso.isEmpty()) iso = safeStr(readField(post, "region"));
        iso = iso.trim().toUpperCase(Locale.ROOT);
        return KNOWN_ISO.contains(iso) ? iso : "";
    }

    private static boolean isCommentSheetVisible(View root) {
        if (root == null) return false;
        return hasVisibleClassFragment(root, 0);
    }

    private static boolean hasVisibleClassFragment(View v, int depth) {
        if (v == null || !v.isShown() || depth > 20) return false;
        String cls = v.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains("commentpanel") || cls.contains("commentsheet") || cls.contains("commentlist")) {
            return v.isAttachedToWindow() && v.getHeight() > 80;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasVisibleClassFragment(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    // ---- Feed Right Rail Visibility ----

    public static void bindRailView(Object target, int slotKind) {
        View view = target instanceof View ? (View) target : (callZero(target, "jc") instanceof View ? (View) callZero(target, "jc") : null);
        if (view == null) return;
        boolean firstAttach = view.getTag(TAG_RAIL_SLOT) == null;
        view.setTag(TAG_RAIL_SLOT, slotKind);
        if (firstAttach) {
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                Object tag = v.getTag(TAG_RAIL_SLOT);
                if (tag instanceof Integer && shouldHideSlot((Integer) tag) && v.getVisibility() != View.GONE) {
                    v.setVisibility(View.GONE);
                }
            });
        }
        if (shouldHideSlot(slotKind)) view.setVisibility(View.GONE);
    }

    private static boolean shouldHideSlot(int slot) {
        if (HerTokConfig.isZenFeed()) return true;
        if (slot == SLOT_DIGG) return HerTokConfig.isHideDigg();
        if (slot == SLOT_COMMENT) return HerTokConfig.isHideCommentBtn();
        if (slot == SLOT_FAVORITE) return HerTokConfig.isHideFavBtn();
        if (slot == SLOT_SHARE) return HerTokConfig.isHideShareBtn();
        return false;
    }

    // ---- Grid Card Rounded Corners ----

    private static final ViewOutlineProvider ROUNDED_CARD_PROVIDER = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            int w = view.getWidth();
            int h = view.getHeight();
            if (w <= 0 || h <= 0) {
                outline.setRect(0, 0, Math.max(0, w), Math.max(0, h));
                return;
            }
            boolean round = HerTokConfig.isCardCorners() && containsCoverChild(view);
            float rad = round ? 8f * view.getResources().getDisplayMetrics().density : 0f;
            outline.setRoundRect(0, 0, w, h, rad);
        }
    };

    private static boolean containsCoverChild(View cell) {
        if (sCoverResId == 0) {
            int id = cell.getResources().getIdentifier("cover", "id", cell.getContext().getPackageName());
            sCoverResId = id != 0 ? id : -1;
        }
        return sCoverResId > 0 && cell.findViewById(sCoverResId) != null;
    }

    public static void applyCardCorners(View view) {
        if (view == null || view.getOutlineProvider() == ROUNDED_CARD_PROVIDER) return;
        try {
            view.setOutlineProvider(ROUNDED_CARD_PROVIDER);
            view.setClipToOutline(true);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.invalidateOutline());
        } catch (Throwable ignored) {
        }
    }

    // ---- Helpers ----

    private static Object resolveAssemPayload(Object holder) {
        Object proxy = readField(holder, "cellProxy");
        if (proxy != null) {
            Object p = readField(proxy, "LL");
            if (p != null) return p;
        }
        Object f1 = readField(holder, "LLJJJJLIIL");
        Object payload = readField(f1, "LL");
        if (payload != null) return payload;
        Object vm = callZero(holder, "fs");
        Object vmItem = vm != null ? callZero(vm, "getItem") : null;
        if (vmItem != null) return vmItem;
        try {
            Class<?> assemCls = Class.forName("com.bytedance.assem.arch.reused.ReusedAssem");
            return Class.forName("X.0cP2").getMethod("LIZ", assemCls).invoke(null, holder);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Activity unwrapActivity(Context ctx) {
        while (ctx instanceof ContextWrapper) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return null;
    }

    private static Object callZero(Object obj, String name) {
        if (obj == null) return null;
        String key = obj.getClass().getName() + "#" + name;
        try {
            Method m = METHOD_CACHE.get(key);
            if (m == null) {
                m = obj.getClass().getMethod(name);
                m.setAccessible(true);
                METHOD_CACHE.put(key, m);
            }
            return m.invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object readField(Object obj, String name) {
        if (obj == null) return null;
        try {
            Field f = obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(obj);
        } catch (Throwable ignored) {
            try {
                return obj.getClass().getField(name).get(obj);
            } catch (Throwable ignored2) {
                return null;
            }
        }
    }

    private static String safeStr(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static long safeNum(Object v) {
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }
}
