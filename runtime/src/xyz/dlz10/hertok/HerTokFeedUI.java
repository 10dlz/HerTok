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
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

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
    private static final int TAG_FALLBACK_GENERATION = 0x48544647;
    private static final int TAG_HER_OWNS_SLOT = 0x48544F53;
    private static final int TAG_DATE_SYNCING = 0x48544459;
    private static final int TAG_AUTHOR_BIND_SEQ = 0x48544142;
    private static final int TAG_SCOPE_HOLDER = 0x48545348;
    private static final long MIN_VALID_EPOCH_SEC = 1_380_000_000L;

    private static volatile int sIdsResolvedForHash = 0;
    private static volatile int sIdPostTime = 0;
    private static volatile int sIdTitle = 0;
    private static volatile int sIdAuthorRow = 0;
    private static volatile int sIdAuthorDot = 0;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Method> METHOD_CACHE = new ConcurrentHashMap<>();
    private static final Set<String> KNOWN_ISO = new HashSet<>();
    private static final LinkedHashMap<String, PostMeta> META_LRU = new LinkedHashMap<>(48, 0.75f, true);
    private static final Map<Object, Long> HOLDER_BIND_SEQ =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static final AtomicLong NEXT_BIND_SEQ = new AtomicLong(0L);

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
        final WeakReference<Aweme> awemeRef;

        PostMeta(String aid, long epochSec, String authorUid, String author, String handle,
                 String regionIso, String shortLabel, Aweme aweme) {
            this.aid = aid;
            this.epochSec = epochSec;
            this.authorUid = authorUid;
            this.author = author;
            this.handle = handle;
            this.regionIso = regionIso;
            this.shortLabel = shortLabel;
            this.awemeRef = aweme != null ? new WeakReference<>(aweme) : null;
        }

        String displayLabel(boolean dotVisible) {
            return dotVisible ? shortLabel : ("\u00b7 " + shortLabel);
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
        bindAuthorDate(holder, null);
    }

    public static void bindAuthorDate(Object holder, Object explicitItem) {
        if (holder == null) return;
        try {
            Object post = extractAweme(explicitItem, holder);
            PostMeta meta = post != null ? buildAndCacheMeta(post) : null;
            if (post instanceof Aweme && meta != null) {
                HerTokDownloader.cacheAwemeQuiet((Aweme) post);
            }
            View holderView = resolveHolderView(holder);
            if (holderView == null) return;
            TextView directSlot = resolveHolderPostTimeView(holder);

            long seq = NEXT_BIND_SEQ.incrementAndGet();
            HOLDER_BIND_SEQ.put(holder, seq);

            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyMetaToHolder(holder, holderView, directSlot, meta, seq, true);
            } else {
                MAIN.post(() -> applyMetaToHolder(holder, holderView, directSlot, meta, seq, true));
            }
        } catch (Throwable ignored) {
        }
    }

    public static void keepPostTimeVisible(Object holder) {
        if (holder == null) return;
        try {
            View holderView = resolveHolderView(holder);
            if (holderView == null) return;
            ensureFeedIds(holderView.getContext());
            TextView directSlot = resolveHolderPostTimeView(holder);
            View scope = locateFeedCellRoot(holderView);
            Object tag = scope.getTag(TAG_DATE_BINDER);

            Object currentPost = extractAweme(null, holder);
            String currentAid = currentPost != null ? safeStr(callZero(currentPost, "getAid")) : "";

            // Rebind immediately if the ViewHolder was recycled to a different video
            if (!(tag instanceof PostMeta)
                    || (!currentAid.isEmpty() && !currentAid.equals(((PostMeta) tag).aid))) {
                if (currentPost != null) {
                    bindAuthorDate(holder, currentPost);
                }
                return;
            }
            syncDateVisuals(scope, holderView, directSlot, (PostMeta) tag, false);
        } catch (Throwable ignored) {
        }
    }

    public static void bindPostDate(Object holder, Object post) {
        bindPostDatePair(holder, post, null);
    }

    public static void bindPostDatePair(Object holder, Object primaryPost, Object fallbackPost) {
        if (holder == null) return;
        try {
            Object post = extractAweme(primaryPost, null);
            if (post == null) post = extractAweme(fallbackPost, null);
            if (post == null) post = extractAweme(null, holder);
            PostMeta meta = post != null ? buildAndCacheMeta(post) : null;
            if (post instanceof Aweme && meta != null) {
                HerTokDownloader.cacheAwemeQuiet((Aweme) post);
            }
            View holderView = resolveHolderView(holder);
            if (holderView == null) return;

            long seq = NEXT_BIND_SEQ.incrementAndGet();
            HOLDER_BIND_SEQ.put(holder, seq);

            if (Looper.myLooper() == Looper.getMainLooper()) {
                applyMetaToHolder(holder, holderView, null, meta, seq, false);
            } else {
                MAIN.post(() -> applyMetaToHolder(holder, holderView, null, meta, seq, false));
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyMetaToHolder(
            Object holder, View holderView, TextView directSlot,
            PostMeta meta, long seq, boolean fromAuthorAssem) {
        Long latestSeq = HOLDER_BIND_SEQ.get(holder);
        if (latestSeq != null && latestSeq != seq) return;
        if (holderView == null) return;
        ensureFeedIds(holderView.getContext());

        View scope = locateFeedCellRoot(holderView);
        if (scope == null) scope = holderView;
        if (meta == null) {
            if (fromAuthorAssem) {
                scope.setTag(TAG_AUTHOR_BIND_SEQ, null);
                clearScopeDate(scope, holderView, directSlot);
            }
            return;
        }
        if (fromAuthorAssem) {
            scope.setTag(TAG_AUTHOR_BIND_SEQ, seq);
        } else {
            Object aSeqObj = scope.getTag(TAG_AUTHOR_BIND_SEQ);
            Object curTag = scope.getTag(TAG_DATE_BINDER);
            if (aSeqObj instanceof Long && (Long) aSeqObj > seq
                    && curTag instanceof PostMeta) {
                Object livePost = extractAweme(null, holder);
                String liveAid = livePost != null ? safeStr(callZero(livePost, "getAid")) : "";
                if (liveAid.isEmpty() || liveAid.equals(((PostMeta) curTag).aid)) {
                    if (!meta.aid.equals(((PostMeta) curTag).aid)) {
                        return;
                    }
                }
            }
        }

        scope.setTag(TAG_DATE_BINDER, meta);
        scope.setTag(TAG_SCOPE_HOLDER, new WeakReference<>(holder));
        bindAuthorBadgeInCell(scope, holderView, meta);
        ensureScopeLayoutHook(scope);
        syncDateVisuals(scope, holderView, directSlot, meta, fromAuthorAssem && holderView.isAttachedToWindow());
    }

    private static PostMeta resolveVerifiedMeta(View view, PostMeta fallback) {
        if (view == null) return fallback;
        Object hRef = view.getTag(TAG_SCOPE_HOLDER);
        if (!(hRef instanceof WeakReference<?>)) {
            View root = locateFeedCellRoot(view);
            if (root != null) hRef = root.getTag(TAG_SCOPE_HOLDER);
        }
        if (hRef instanceof WeakReference<?>) {
            Object holder = ((WeakReference<?>) hRef).get();
            if (holder != null) {
                Object livePost = extractAweme(null, holder);
                if (livePost != null) {
                    String liveAid = safeStr(callZero(livePost, "getAid"));
                    if (!liveAid.isEmpty()) {
                        if (fallback != null && liveAid.equals(fallback.aid)) {
                            return fallback;
                        }
                        PostMeta fresh = buildAndCacheMeta(livePost);
                        if (fresh != null) {
                            View scope = locateFeedCellRoot(view);
                            if (scope != null) scope.setTag(TAG_DATE_BINDER, fresh);
                            if (view instanceof TextView) view.setTag(TAG_DATE_BINDER, fresh);
                            return fresh;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static void ensureScopeLayoutHook(View scope) {
        if (scope == null || scope.getTag(TAG_LAYOUT_HOOKED) != null) return;
        scope.setTag(TAG_LAYOUT_HOOKED, Boolean.TRUE);
        scope.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            Object tag = v.getTag(TAG_DATE_BINDER);
            if (!(tag instanceof PostMeta)) return;
            PostMeta verified = resolveVerifiedMeta(v, (PostMeta) tag);
            if (verified != null) {
                syncDateVisuals(v, v, null, verified, false);
            }
        });
    }

    private static void clearScopeDate(View scope, View holderView, TextView directSlot) {
        if (scope != null) {
            scope.setTag(TAG_DATE_BINDER, null);
            scope.setTag(TAG_SCOPE_HOLDER, null);
            nextFallbackGen(scope);
            removeFallbackPillsEverywhere(scope, holderView);
        }
        if (holderView != null) {
            holderView.setTag(TAG_DATE_BINDER, null);
            nextFallbackGen(holderView);
        }
        TextView slot = directSlot != null ? directSlot : locateNativeDateTextView(scope);
        if (slot != null) {
            slot.setTag(TAG_DATE_BINDER, null);
            slot.setTag(TAG_SCOPE_HOLDER, null);
            if (Boolean.TRUE.equals(slot.getTag(TAG_HER_OWNS_SLOT))) {
                slot.setTag(TAG_HER_OWNS_SLOT, null);
                slot.setText("");
                slot.setVisibility(View.GONE);
            }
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

    private static void bindAuthorBadgeInCell(View scope, View holderView, PostMeta meta) {
        if (meta == null || meta.authorUid.isEmpty() || sIdTitle <= 0) return;
        try {
            TextView titleTv = null;
            if (sIdAuthorRow > 0) {
                View row = scope != null ? scope.findViewById(sIdAuthorRow) : null;
                if (row == null && holderView != null) row = holderView.findViewById(sIdAuthorRow);
                if (row != null) {
                    View t = row.findViewById(sIdTitle);
                    if (t instanceof TextView) titleTv = (TextView) t;
                }
            }
            if (titleTv == null && holderView != null) {
                View t = holderView.findViewById(sIdTitle);
                if (t instanceof TextView) titleTv = (TextView) t;
            }
            if (titleTv == null && scope != null) {
                View t = scope.findViewById(sIdTitle);
                if (t instanceof TextView) titleTv = (TextView) t;
            }
            if (titleTv != null) {
                HerTokBadges.bindUidToView(titleTv, meta.authorUid, meta.handle, meta.author);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void syncDateVisuals(
            View scope, View holderView, TextView directSlot, PostMeta meta, boolean scheduleFallback) {
        if (scope == null || meta == null) return;
        ensureFeedIds(scope.getContext());
        HerSeekBar.syncCellClearance(scope);

        TextView nativeSlot = directSlot != null ? directSlot : locateNativeDateTextView(scope);
        if (nativeSlot == null && holderView != null && holderView != scope) {
            nativeSlot = locateNativeDateTextView(holderView);
        }

        if (!HerTokConfig.isShowDates()) {
            if (nativeSlot != null) {
                nativeSlot.setTag(TAG_DATE_BINDER, null);
                if (Boolean.TRUE.equals(nativeSlot.getTag(TAG_HER_OWNS_SLOT))
                        && nativeSlot.getVisibility() == View.VISIBLE) {
                    nativeSlot.setTag(TAG_HER_OWNS_SLOT, null);
                    nativeSlot.setVisibility(View.GONE);
                }
            }
            removeFallbackPillsEverywhere(scope, holderView);
            return;
        }

        boolean commentsShown = isCommentSheetVisible(scope.getRootView());
        if (nativeSlot != null) {
            nextFallbackGen(scope);
            if (commentsShown) {
                if (nativeSlot.getVisibility() != View.GONE) nativeSlot.setVisibility(View.GONE);
                removeFallbackPillsEverywhere(scope, holderView);
                return;
            }
            boolean dotVisible = false;
            if (sIdAuthorDot > 0) {
                View dot = findDownward(scope, holderView, sIdAuthorDot);
                dotVisible = dot != null && dot.getVisibility() == View.VISIBLE;
            }
            String wantText = meta.displayLabel(dotVisible);
            nativeSlot.setTag(TAG_DATE_BINDER, meta);
            Object scopeHolder = scope.getTag(TAG_SCOPE_HOLDER);
            if (scopeHolder != null) nativeSlot.setTag(TAG_SCOPE_HOLDER, scopeHolder);
            nativeSlot.setTag(TAG_HER_OWNS_SLOT, Boolean.TRUE);
            applyDateSlotStyle(nativeSlot, wantText);
            nativeSlot.setOnClickListener(v -> {
                PostMeta cur = resolveVerifiedMeta(v, meta);
                showPostDetailsDialog(v.getContext(), cur != null ? cur : meta);
            });
            ensureDateSlotGuard(nativeSlot);
            removeFallbackPillsEverywhere(scope, holderView);
        } else if (!commentsShown && scheduleFallback) {
            // Defer fallback pill slightly so VideoAuthorInfoRelationAssem can inflate native tv_post_time first.
            final int gen = nextFallbackGen(scope);
            final WeakReference<View> scopeRef = new WeakReference<>(scope);
            scope.postDelayed(() -> {
                View s = scopeRef.get();
                if (s == null || !s.isAttachedToWindow()) return;
                Object curGen = s.getTag(TAG_FALLBACK_GENERATION);
                if (!(curGen instanceof Integer) || (Integer) curGen != gen) return;
                Object curTag = s.getTag(TAG_DATE_BINDER);
                if (!(curTag instanceof PostMeta)) {
                    removeFallbackPillsEverywhere(s, s);
                    return;
                }
                PostMeta curMeta = (PostMeta) curTag;
                if (!HerTokConfig.isShowDates() || isCommentSheetVisible(s.getRootView())) {
                    removeFallbackPillsEverywhere(s, s);
                    return;
                }
                TextView lateSlot = locateNativeDateTextView(s);
                if (lateSlot != null) {
                    syncDateVisuals(s, s, lateSlot, curMeta, false);
                } else {
                    ViewGroup targetContainer = locateFallbackContainer(s);
                    if (targetContainer instanceof FrameLayout) {
                        mountCornerPill(targetContainer, curMeta);
                    }
                }
            }, 180L);
        }
    }

    private static int nextFallbackGen(View cell) {
        if (cell == null) return 0;
        Object cur = cell.getTag(TAG_FALLBACK_GENERATION);
        int next = (cur instanceof Integer) ? ((Integer) cur + 1) : 1;
        cell.setTag(TAG_FALLBACK_GENERATION, next);
        return next;
    }

    private static void removeFallbackPillsEverywhere(View scope, View cell) {
        hideFallbackPill(scope);
        if (cell != null && cell != scope) hideFallbackPill(cell);
        ViewGroup fb = locateFallbackContainer(scope);
        if (fb != null && fb != scope && fb != cell) hideFallbackPill(fb);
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
            nativeSlot.setTag(TAG_DATE_SYNCING, Boolean.TRUE);
            try {
                nativeSlot.setText(wantText);
            } finally {
                nativeSlot.setTag(TAG_DATE_SYNCING, null);
            }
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
        nativeSlot.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(android.text.Editable s) {
                if (Boolean.TRUE.equals(nativeSlot.getTag(TAG_DATE_SYNCING))) return;
                if (!HerTokConfig.isShowDates() || !nativeSlot.isAttachedToWindow()) return;
                Object tag = nativeSlot.getTag(TAG_DATE_BINDER);
                if (!(tag instanceof PostMeta)) return;
                if (isCommentSheetVisible(nativeSlot.getRootView())) return;
                PostMeta bound = (PostMeta) tag;
                String curTxt = s == null ? "" : s.toString();
                if (!curTxt.endsWith(bound.shortLabel)) {
                    nativeSlot.post(() -> {
                        if (!nativeSlot.isAttachedToWindow()) return;
                        Object curTag = nativeSlot.getTag(TAG_DATE_BINDER);
                        if (!(curTag instanceof PostMeta)) return;
                        if (!HerTokConfig.isShowDates() || isCommentSheetVisible(nativeSlot.getRootView())) return;
                        PostMeta verified = resolveVerifiedMeta(nativeSlot, (PostMeta) curTag);
                        if (verified == null) return;
                        View cellRoot = locateFeedCellRoot(nativeSlot);
                        View dotView = sIdAuthorDot > 0 ? findDownward(cellRoot, nativeSlot, sIdAuthorDot) : null;
                        boolean dotVis = dotView != null && dotView.getVisibility() == View.VISIBLE;
                        applyDateSlotStyle(nativeSlot, verified.displayLabel(dotVis));
                        nativeSlot.setOnClickListener(click -> showPostDetailsDialog(click.getContext(), verified));
                    });
                }
            }
        });
        nativeSlot.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (!HerTokConfig.isShowDates() || !(v instanceof TextView)) return;
            Object tag = v.getTag(TAG_DATE_BINDER);
            if (!(tag instanceof PostMeta)) return;
            if (isCommentSheetVisible(v.getRootView())) return;
            final TextView tv = (TextView) v;
            final PostMeta bound = (PostMeta) tag;
            String curTxt = String.valueOf(tv.getText());
            boolean labelMismatch = !curTxt.endsWith(bound.shortLabel);
            if (tv.getVisibility() != View.VISIBLE
                    || tv.getMaxWidth() < Integer.MAX_VALUE / 2
                    || (tv.getLayoutParams() instanceof android.widget.LinearLayout.LayoutParams
                    && ((android.widget.LinearLayout.LayoutParams) tv.getLayoutParams()).gravity != Gravity.CENTER_VERTICAL)
                    || labelMismatch) {
                tv.post(() -> {
                    if (!tv.isAttachedToWindow()) return;
                    if (!HerTokConfig.isShowDates() || isCommentSheetVisible(tv.getRootView())) return;
                    Object curTag = tv.getTag(TAG_DATE_BINDER);
                    if (!(curTag instanceof PostMeta)) return;
                    PostMeta verified = resolveVerifiedMeta(tv, (PostMeta) curTag);
                    if (verified == null) return;
                    View cellRoot = locateFeedCellRoot(tv);
                    View dotView = sIdAuthorDot > 0 ? findDownward(cellRoot, tv, sIdAuthorDot) : null;
                    boolean dotVis = dotView != null && dotView.getVisibility() == View.VISIBLE;
                    applyDateSlotStyle(tv, verified.displayLabel(dotVis));
                    tv.setOnClickListener(click -> showPostDetailsDialog(click.getContext(), verified));
                });
            }
        });
    }

    private static boolean isPagerOrListBoundary(View v) {
        if (v == null) return true;
        if (v.getId() == android.R.id.content) return true;
        String pName = v.getClass().getName().toLowerCase(Locale.ROOT);
        return pName.contains("viewpager")
                || pName.contains("recyclerview")
                || pName.contains("swiperefreshlayout")
                || v instanceof android.widget.AdapterView;
    }

    private static View locateFeedCellRoot(View v) {
        if (v == null) return null;
        View cur = v;
        View firstWithPostTime = (sIdPostTime > 0 && v.findViewById(sIdPostTime) != null) ? v : null;
        int screenW = v.getResources().getDisplayMetrics().widthPixels;
        int screenH = v.getResources().getDisplayMetrics().heightPixels;
        int minW = Math.round(screenW * 0.70f);
        int minH = Math.round(screenH * 0.30f);
        boolean hitBoundary = false;
        for (int step = 0; cur != null && step < 12; step++) {
            String curName = cur.getClass().getName();
            if (curName.contains("InteractAreaRootLayout")) {
                hitBoundary = true;
                break;
            }
            Object parentObj = cur.getParent();
            if (!(parentObj instanceof View)) break;
            View parent = (View) parentObj;
            if (isPagerOrListBoundary(parent)
                    || parent.getWidth() > Math.round(screenW * 1.25f)
                    || parent.getHeight() > Math.round(screenH * 1.25f)) {
                hitBoundary = true;
                break;
            }
            cur = parent;
            if (firstWithPostTime == null && sIdPostTime > 0 && cur.findViewById(sIdPostTime) != null
                    && cur.getId() != android.R.id.content) {
                firstWithPostTime = cur;
            }
            if (cur.findViewById(sIdPostTime) != null && cur.getWidth() >= minW && cur.getHeight() >= minH) {
                hitBoundary = true;
                break;
            }
        }
        if (hitBoundary && cur != null && cur.getId() != android.R.id.content) return cur;
        if (firstWithPostTime != null) return firstWithPostTime;
        return (cur != null && cur.getId() != android.R.id.content) ? cur : v;
    }

    private static void hideFallbackPill(View root) {
        if (!(root instanceof ViewGroup)) return;
        ViewGroup vg = (ViewGroup) root;
        for (int i = vg.getChildCount() - 1; i >= 0; i--) {
            View ch = vg.getChildAt(i);
            if (ch instanceof TextView && Boolean.TRUE.equals(ch.getTag(TAG_FALLBACK_PILL))) {
                ch.setVisibility(View.GONE);
                vg.removeViewAt(i);
            } else if (ch instanceof ViewGroup) {
                hideFallbackPill(ch);
            }
        }
    }

    private static ViewGroup locateFallbackContainer(View cell) {
        View cur = cell;
        for (int i = 0; cur != null && i < 8; i++) {
            if (cur instanceof FrameLayout && cur.getWidth() >= 600 && cur.getHeight() >= 250) {
                return (ViewGroup) cur;
            }
            Object p = cur.getParent();
            if (!(p instanceof View)) break;
            View parent = (View) p;
            if (isPagerOrListBoundary(parent)) break;
            cur = parent;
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
            HerTokTheme theme = HerTokTheme.resolve(container.getContext());
            pill = new TextView(container.getContext());
            pill.setTag(TAG_FALLBACK_PILL, Boolean.TRUE);
            pill.setTextColor(0xF0FFFFFF);
            pill.setTextSize(11.8f);
            pill.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.BOLD));
            pill.setSingleLine(true);
            pill.setPadding(Math.round(8 * d), Math.round(3.5f * d), Math.round(8 * d), Math.round(3.5f * d));
            if (container instanceof FrameLayout) {
                if (theme.isIosGlass()) {
                    pill.setBackground(HerMaxShapes.squircleCard(0x781C1C1E, 0x2EFFFFFF, 999f));
                } else if (theme.isMinimal()) {
                    pill.setBackground(HerMaxShapes.squircleCard(0xA6000000, 0x33FFFFFF, 6 * d));
                } else {
                    pill.setBackground(HerMaxShapes.squircleCard(0x7814161D, 0x24FFFFFF, 10 * d));
                }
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
        String want = (container instanceof FrameLayout) ? meta.shortLabel : ("\u00b7 " + meta.shortLabel);
        if (!want.equals(pill.getText().toString())) {
            pill.setText(want);
        }
        if (pill.getVisibility() != View.VISIBLE) pill.setVisibility(View.VISIBLE);
        pill.setOnClickListener(v -> showPostDetailsDialog(v.getContext(), meta));
    }

    private static View findDownward(View primary, View secondary, int viewId) {
        if (viewId <= 0) return null;
        if (primary != null) {
            View hit = primary.findViewById(viewId);
            if (hit != null) return hit;
        }
        if (secondary != null && secondary != primary) {
            return secondary.findViewById(viewId);
        }
        return null;
    }

    private static TextView locateNativeDateTextView(View scope) {
        if (sIdPostTime <= 0 || scope == null) return null;
        if (sIdAuthorRow > 0) {
            View row = scope.findViewById(sIdAuthorRow);
            if (row != null) {
                View hit = row.findViewById(sIdPostTime);
                if (hit instanceof TextView) return (TextView) hit;
            }
        }
        View hit = scope.findViewById(sIdPostTime);
        return hit instanceof TextView ? (TextView) hit : null;
    }

    private static void showPostDetailsDialog(Context ctx, PostMeta meta) {
        if (ctx == null || meta == null) return;
        try {
            HerTokDownloader.CapturedMedia media = !meta.aid.isEmpty()
                    ? HerTokDownloader.findByAid(meta.aid)
                    : null;
            if (media == null && meta.awemeRef != null) {
                Aweme aweme = meta.awemeRef.get();
                if (aweme != null) {
                    media = HerTokDownloader.buildMediaSnapshot(aweme);
                }
            }
            if (media != null) {
                HerTokDownloader.indexAweme(meta.awemeRef != null ? meta.awemeRef.get() : null);
            }
            if (!meta.aid.isEmpty() && media != null) {
                HerTokDownloader.markAidActive(meta.aid);
            }
            Activity act = unwrapActivity(ctx);
            if (media != null && media.aid.equals(meta.aid)) {
                HerFeedGestures.showXRayDialog(act != null ? act : ctx, media);
                return;
            }
            SimpleDateFormat fmt = new SimpleDateFormat("d MMMM yyyy \u00b7 HH:mm:ss z", Locale.getDefault());
            fmt.setTimeZone(TimeZone.getDefault());
            StringBuilder msg = new StringBuilder();
            msg.append(fmt.format(new Date(meta.epochSec * 1000L)));
            if (!meta.author.isEmpty()) {
                msg.append("\n").append(meta.author);
                if (!meta.handle.isEmpty()) msg.append(" (@").append(meta.handle).append(")");
            }
            if (!meta.regionIso.isEmpty()) {
                msg.append(HerLang.tr("\nРегион: ", "\nRegion: ")).append(HerTokConfig.flagEmoji(meta.regionIso)).append(" \u00b7 ")
                        .append(HerTokConfig.localizedCountryName(meta.regionIso, meta.regionIso));
            }
            if (!meta.aid.isEmpty()) msg.append("\nID: ").append(meta.aid);
            if (act != null && !act.isFinishing()) {
                HerMaxSheet.showMessageDialog(
                        act,
                        HerTokTheme.resolve(act),
                        HerLang.tr("Дата публикации", "Published date"),
                        msg.toString(),
                        HerLang.tr("Меню ролика", "Video menu"),
                        () -> HerFeedGestures.showVideoActionSheet(act),
                        HerLang.tr("Закрыть", "Close"),
                        null);
            }
        } catch (Throwable ignored) {
        }
    }

    public static long resolvePostEpochSec(Object post, String aid) {
        long nowSec = System.currentTimeMillis() / 1000L;
        long maxValid = Math.max(nowSec + 7L * 86400L, 1_900_000_000L);
        long sec = normalizeEpochSec(safeNum(callZero(post, "getCreateTime")));
        if (sec >= MIN_VALID_EPOCH_SEC && sec <= maxValid) {
            return sec;
        }
        long fieldSec = normalizeEpochSec(safeNum(readField(post, "createTime")));
        if (fieldSec >= MIN_VALID_EPOCH_SEC && fieldSec <= maxValid) {
            return fieldSec;
        }
        long snakeSec = normalizeEpochSec(safeNum(readField(post, "create_time")));
        if (snakeSec >= MIN_VALID_EPOCH_SEC && snakeSec <= maxValid) {
            return snakeSec;
        }
        Object fwd = callZero(post, "getForwardItem");
        if (fwd != null) {
            long fwdSec = normalizeEpochSec(safeNum(callZero(fwd, "getCreateTime")));
            if (fwdSec >= MIN_VALID_EPOCH_SEC && fwdSec <= maxValid) {
                return fwdSec;
            }
            long fwdFieldSec = normalizeEpochSec(safeNum(readField(fwd, "createTime")));
            if (fwdFieldSec >= MIN_VALID_EPOCH_SEC && fwdFieldSec <= maxValid) {
                return fwdFieldSec;
            }
        }
        return parseSnowflakeEpochSec(aid, maxValid);
    }

    private static long normalizeEpochSec(long raw) {
        if (raw > 100_000_000_000_000L) return raw / 1_000_000L;
        if (raw > 100_000_000_000L) return raw / 1000L;
        return raw;
    }

    private static long parseSnowflakeEpochSec(String aid, long maxValid) {
        if (aid == null || aid.length() < 18 || aid.length() > 20) return 0L;
        try {
            long id = Long.parseLong(aid);
            long sf = id >>> 32;
            return (sf >= MIN_VALID_EPOCH_SEC && sf <= maxValid) ? sf : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static PostMeta buildAndCacheMeta(Object post) {
        String aid = safeStr(callZero(post, "getAid"));
        long sec = resolvePostEpochSec(post, aid);
        if (aid.isEmpty() || sec < MIN_VALID_EPOCH_SEC) return null;

        String iso = readPostCountry(post);
        synchronized (META_LRU) {
            PostMeta cached = META_LRU.get(aid);
            if (cached != null && cached.epochSec == sec
                    && (iso.isEmpty() || iso.equals(cached.regionIso))) {
                return cached;
            }
        }

        Object author = callZero(post, "getAuthor");
        String authorUid = safeStr(callZero(author, "getUid"));
        String nick = HerTokBadges.stripMarkers(safeStr(callZero(author, "getNickname")));
        String handle = safeStr(callZero(author, "getUniqueId"));
        if (!authorUid.isEmpty()) {
            HerTokBadges.observeAccount(authorUid, handle, nick);
        }

        SimpleDateFormat fmt = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        fmt.setTimeZone(TimeZone.getDefault());
        String label = fmt.format(new Date(sec * 1000L));
        if (!iso.isEmpty()) label = label + " \u00b7 " + HerTokConfig.flagEmoji(iso);

        PostMeta meta = new PostMeta(
                aid, sec, authorUid, nick, handle, iso, label,
                post instanceof Aweme ? (Aweme) post : null);
        synchronized (META_LRU) {
            META_LRU.put(aid, meta);
            if (META_LRU.size() > 64) META_LRU.remove(META_LRU.keySet().iterator().next());
        }
        return meta;
    }

    private static Object extractAweme(Object candidate, Object holder) {
        Object aw = unwrapAweme(candidate);
        if (aw != null) return aw;
        if (holder != null) {
            return unwrapAweme(resolveAssemPayload(holder));
        }
        return null;
    }

    private static Object unwrapAweme(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Aweme) return obj;
        Object inner = callZero(obj, "getAweme");
        if (inner != null) return inner;
        if (callZero(obj, "getAid") != null) return obj;
        return null;
    }

    private static View resolveHolderView(Object holder) {
        if (holder == null) return null;
        Object v = callZero(holder, "getContainerView");
        if (!(v instanceof View)) v = callZero(holder, "getContentView");
        if (!(v instanceof View)) v = callZero(holder, "bo");
        return v instanceof View ? (View) v : null;
    }

    private static TextView resolveHolderPostTimeView(Object holder) {
        if (holder == null) return null;
        Object tv = readField(holder, "LLJLL");
        return tv instanceof TextView ? (TextView) tv : null;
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

    private static final WeakHashMap<View, Boolean> RAIL_VIEWS = new WeakHashMap<>();

    private static final int TAG_RAIL_GLASS_POSTED = 0x4854524D;

    public static void refreshRailOrbGlass() {
        synchronized (RAIL_VIEWS) {
            for (View v : RAIL_VIEWS.keySet()) {
                if (v != null && v.isAttachedToWindow()) {
                    applyRailGlassForView(v);
                }
            }
        }
    }

    public static void bindRailView(Object target, int slotKind) {
        try {
            View view = target instanceof View ? (View) target : (callZero(target, "jc") instanceof View ? (View) callZero(target, "jc") : null);
            if (view == null) return;
            synchronized (RAIL_VIEWS) {
                RAIL_VIEWS.put(view, Boolean.TRUE);
            }
            boolean firstAttach = view.getTag(TAG_RAIL_SLOT) == null;
            view.setTag(TAG_RAIL_SLOT, slotKind);
            if (firstAttach) {
                view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    try {
                        Object tag = v.getTag(TAG_RAIL_SLOT);
                        if (tag instanceof Integer && shouldHideSlot((Integer) tag)) {
                            if (v.getVisibility() != View.GONE) v.setVisibility(View.GONE);
                            return;
                        }
                        scheduleRailGlassPost(v);
                    } catch (Throwable err) {
                        HerLog.w("HerTokFeedUI", "rail layout listener failed", err);
                    }
                });
            }
            if (shouldHideSlot(slotKind)) {
                view.setVisibility(View.GONE);
            } else {
                scheduleRailGlassPost(view);
            }
        } catch (Throwable t) {
            HerLog.w("HerTokFeedUI", "bindRailView failed", t);
        }
    }

    private static void scheduleRailGlassPost(View v) {
        if (v == null || v.getTag(TAG_RAIL_GLASS_POSTED) != null) return;
        v.setTag(TAG_RAIL_GLASS_POSTED, Boolean.TRUE);
        v.post(() -> {
            v.setTag(TAG_RAIL_GLASS_POSTED, null);
            try {
                if (!v.isAttachedToWindow() || v.getVisibility() != View.VISIBLE) return;
                if (v.getWidth() < 12 || v.getHeight() < 12) return;
                applyRailGlassForView(v);
            } catch (Throwable t) {
                HerLog.w("HerTokFeedUI", "post applyRailGlassForView failed", t);
            }
        });
    }

    private static void applyRailGlassForView(View railRoot) {
        if (railRoot == null) return;
        Context ctx = railRoot.getContext();
        float d = ctx != null ? ctx.getResources().getDisplayMetrics().density : 3f;
        boolean wantGlass = HerTokConfig.isLiquidGlassActive()
                && HerTokConfig.isGlassTabHomeEnabled()
                && HerTokConfig.isGlassFeedOrbsEnabled()
                && !HerGlassEngine.isInLiveRoom();
        android.widget.ImageView icon = findRailIconLeaf(railRoot, d);
        if (icon == null) return;
        View orbHost = resolveOrbHostForIcon(railRoot, icon, d);
        Object tag = railRoot.getTag(TAG_RAIL_SLOT);
        int slotKind = (tag instanceof Integer) ? (Integer) tag : 0;
        if (slotKind >= SLOT_DIGG && slotKind <= SLOT_SHARE) {
            if (orbHost != null && orbHost != icon) {
                HerGlassEngine.applyLightOrbGlass(orbHost, icon, false);
            }
            HerGlassEngine.applyRailIconGlass(railRoot, icon, slotKind, wantGlass);
        } else {
            HerGlassEngine.applyLightOrbGlass(orbHost, icon, wantGlass);
            if (orbHost != icon) {
                HerGlassEngine.applyLightOrbGlass(icon, icon, false);
            }
        }
    }

    private static View resolveOrbHostForIcon(View railRoot, android.widget.ImageView icon, float d) {
        if (icon == null) return null;
        int iw = icon.getWidth();
        int ih = icon.getHeight();
        if (iw >= Math.round(40 * d) && ih >= Math.round(40 * d)) {
            return icon;
        }
        android.view.ViewParent p = icon.getParent();
        if (p instanceof ViewGroup && p != railRoot) {
            ViewGroup parent = (ViewGroup) p;
            if (parent.getVisibility() == View.VISIBLE
                    && parent.getWidth() >= Math.round(32 * d) && parent.getWidth() <= Math.round(64 * d)
                    && parent.getHeight() >= Math.round(32 * d) && parent.getHeight() <= Math.round(64 * d)
                    && !containsVisibleTextView(parent, 0)) {
                return parent;
            }
        }
        return icon;
    }

    private static boolean containsVisibleTextView(View v, int depth) {
        if (v == null || depth > 3 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof TextView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsVisibleTextView(vg.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static android.widget.ImageView findRailIconLeaf(View root, float d) {
        android.widget.ImageView[] best = new android.widget.ImageView[1];
        int[] bestScore = new int[]{0};
        scanRailIconLeaf(root, d, 0, best, bestScore);
        return best[0];
    }

    private static void scanRailIconLeaf(
            View v, float d, int depth, android.widget.ImageView[] best, int[] bestScore) {
        if (v == null || depth > 6 || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof android.widget.ImageView) {
            android.widget.ImageView iv = (android.widget.ImageView) v;
            int w = iv.getWidth();
            int h = iv.getHeight();
            int minPx = Math.round(20 * d);
            int maxPx = Math.round(60 * d);
            if (w >= minPx && w <= maxPx && h >= minPx && h <= maxPx && iv.getDrawable() != null) {
                int cw = Math.max(1, w - iv.getPaddingLeft() - iv.getPaddingRight());
                int ch = Math.max(1, h - iv.getPaddingTop() - iv.getPaddingBottom());
                int area = cw * ch;
                String cls = iv.getClass().getName().toLowerCase(Locale.ROOT);
                int bonus = cls.contains("tuxicon") ? 10000 : 0;
                int score = area + bonus;
                if (score > bestScore[0]) {
                    bestScore[0] = score;
                    best[0] = iv;
                }
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                scanRailIconLeaf(vg.getChildAt(i), d, depth + 1, best, bestScore);
            }
        }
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
        } catch (Throwable t) {
            HerLog.w("HerTokFeedUI", "applyCardCorners failed", t);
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
        Object vmDesc = callZero(holder, "Xr");
        Object descItem = vmDesc != null ? callZero(vmDesc, "getItem") : null;
        if (descItem != null) return descItem;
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
        for (Class<?> cls = obj.getClass(); cls != null && cls != Object.class; cls = cls.getSuperclass()) {
            try {
                Field f = cls.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(obj);
            } catch (Throwable ignored) {
            }
        }
        try {
            return obj.getClass().getField(name).get(obj);
        } catch (Throwable ignored2) {
            return null;
        }
    }

    private static String safeStr(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static long safeNum(Object v) {
        return v instanceof Number ? ((Number) v).longValue() : 0L;
    }
}
