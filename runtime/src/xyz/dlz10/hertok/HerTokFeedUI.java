/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Outline;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.WeakHashMap;

/**
 * Feed UI enhancements: post publication dates in TikTok's postTimeView slot
 * (with country flag badge, details & X-Ray action menu), Zen right-rail visibility,
 * and cover-guarded rounded grid card outlines.
 */
public final class HerTokFeedUI {
    public static final int SLOT_DIGG = 1;
    public static final int SLOT_COMMENT = 2;
    public static final int SLOT_FAVORITE = 3;
    public static final int SLOT_SHARE = 4;

    private static final int NATIVE_DATE_VIEW_ID = 0x7f0a93a5;
    private static final int CELL_AID_TAG = 0x7e0d0334;
    private static final int CELL_INFO_TAG = 0x7e0d0335;
    private static final float COVER_RADIUS_DP = 8f;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<View, Integer> ATTACHED_RAIL = new WeakHashMap<>();
    private static final Map<String, Method> REFLECT_METHODS = new HashMap<>();
    private static final Set<String> REFLECT_ABSENT = new HashSet<>();
    private static final Set<String> ISO_COUNTRIES = new HashSet<>(Arrays.asList(Locale.getISOCountries()));

    private static volatile int sCoverViewId = 0;

    // Non-destructive DateOverlay state
    private static WeakReference<View> sSourceCell = new WeakReference<>(null);
    private static WeakReference<View> sWatchedRoot = new WeakReference<>(null);
    private static WeakReference<TextView> sDateLabel = new WeakReference<>(null);
    private static WeakReference<ViewTreeObserver> sTreeRef = new WeakReference<>(null);
    private static ViewTreeObserver.OnPreDrawListener sPreDraw;
    private static WeakReference<ViewGroup> sFallbackParent = new WeakReference<>(null);
    private static WeakReference<TextView> sFallbackView = new WeakReference<>(null);
    private static int sFallbackBottomPad;

    private static String sSelectedAid = "";
    private static String sCurrentDateText;
    private static DateDetails sSelectedDetails;
    private static CharSequence sOrigText;
    private static float sOrigAlpha;
    private static int sOrigVis;
    private static boolean sOrigClickable;
    private static boolean sApplied;
    private static boolean sClickHooked;
    private static long sLastSearchAt;
    private static long sLastChosenAt;
    private static long sPanelCheckedAt;
    private static boolean sPanelWasOpen;
    private static WeakReference<View> sPanelRoot = new WeakReference<>(null);

    private static final LinkedHashMap<String, WeakReference<View>> AUTHOR_ROWS = new LinkedHashMap<>();
    private static final LinkedHashMap<WeakReference<View>, String> CANDIDATE_ROWS = new LinkedHashMap<>();

    private HerTokFeedUI() {}

    private static final class DateDetails {
        final long epochSec;
        final String aid;
        final String author;
        final String handle;
        final String countryIso;

        DateDetails(long epochSec, String aid, String author, String handle, String countryIso) {
            this.epochSec = epochSec;
            this.aid = aid == null ? "" : aid;
            this.author = author == null ? "" : author;
            this.handle = handle == null ? "" : handle;
            this.countryIso = countryIso == null ? "" : countryIso;
        }

        static DateDetails fromPost(Object post) {
            if (post == null) return null;
            long sec = reflectNumber(reflectGet(post, "getCreateTime"));
            if (sec > 100000000000L) sec /= 1000L;
            if (sec < 1000000000L) return null;
            Object author = reflectGet(post, "getAuthor");
            return new DateDetails(
                    sec,
                    reflectString(reflectGet(post, "getAid")),
                    reflectString(reflectGet(author, "getNickname")),
                    reflectString(reflectGet(author, "getUniqueId")),
                    extractRegionIso(post));
        }
    }

    /** Legacy helper kept compatible: never mutates caption spans. */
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
            Object params = resolveItemParams(holder);
            Object post = reflectGet(params, "getAweme");
            final String aid = reflectString(reflectGet(post, "getAid"));
            Object content = reflectGet(holder, "getContentView");
            if (aid.isEmpty() || !(content instanceof View)) return;
            final View view = (View) content;
            final String label = formatFlaggedDate(post, reflectNumber(reflectGet(post, "getCreateTime")));
            final DateDetails details = DateDetails.fromPost(post);
            MAIN.post(() -> {
                view.setTag(CELL_AID_TAG, aid);
                view.setTag(CELL_INFO_TAG, details);
                AUTHOR_ROWS.put(aid, new WeakReference<>(view));
                while (AUTHOR_ROWS.size() > 32) {
                    AUTHOR_ROWS.remove(AUTHOR_ROWS.keySet().iterator().next());
                }
                registerDateCandidate(view, label);
                if (aid.equals(sSelectedAid) && view.isShown()) {
                    bindDateView(view, label);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    public static void bindPostDate(Object holder, Object post) {
        if (holder == null || post == null) return;
        try {
            Object content = reflectGet(holder, "getContentView");
            if (!(content instanceof View)) return;
            final View fallbackCell = (View) content;
            final String aid = reflectString(reflectGet(post, "getAid"));
            final String label = formatFlaggedDate(post, reflectNumber(reflectGet(post, "getCreateTime")));
            final DateDetails details = DateDetails.fromPost(post);
            MAIN.post(() -> {
                sSelectedAid = aid;
                sSelectedDetails = details;
                WeakReference<View> saved = AUTHOR_ROWS.get(aid);
                View authorRow = saved == null ? null : saved.get();
                boolean useAuthor = authorRow != null
                        && aid.equals(authorRow.getTag(CELL_AID_TAG))
                        && authorRow.isAttachedToWindow()
                        && authorRow.isShown();
                bindDateView(useAuthor ? authorRow : fallbackCell, label);
            });
        } catch (Throwable ignored) {
        }
    }

    private static void registerDateCandidate(View view, String text) {
        if (view == null || text == null) return;
        Iterator<WeakReference<View>> it = CANDIDATE_ROWS.keySet().iterator();
        while (it.hasNext()) {
            View old = it.next().get();
            if (old == null || old == view) it.remove();
        }
        CANDIDATE_ROWS.put(new WeakReference<>(view), text);
        while (CANDIDATE_ROWS.size() > 32) {
            CANDIDATE_ROWS.remove(CANDIDATE_ROWS.keySet().iterator().next());
        }
        Rect rect = new Rect();
        if (view.isShown() && view.getGlobalVisibleRect(rect)) {
            bindDateView(view, text);
        } else if (sSourceCell.get() == null) {
            sSourceCell = new WeakReference<>(view);
            sCurrentDateText = text;
            attachRootObserver(view.getRootView());
        }
    }

    private static void bindDateView(View cell, String text) {
        detachDateObserver();
        sSourceCell = new WeakReference<>(cell);
        sCurrentDateText = text;
        sLastSearchAt = 0L;
        if (cell == null || text == null) return;
        cell.post(() -> {
            if (sSourceCell.get() == cell) {
                attachRootObserver(cell.getRootView());
            }
        });
    }

    private static void attachRootObserver(View root) {
        View cell = sSourceCell.get();
        if (cell == null || sCurrentDateText == null || root == null || cell.getRootView() != root) return;
        ViewTreeObserver vto = root.getViewTreeObserver();
        if (vto != null && vto.isAlive() && (vto != sTreeRef.get() || sPreDraw == null)) {
            ViewTreeObserver old = sTreeRef.get();
            if (old != null && old.isAlive() && sPreDraw != null) {
                old.removeOnPreDrawListener(sPreDraw);
            }
            sWatchedRoot = new WeakReference<>(root);
            sTreeRef = new WeakReference<>(vto);
            sPreDraw = () -> {
                refreshDateOverlay();
                return true;
            };
            vto.addOnPreDrawListener(sPreDraw);
        }
        TextView found = findNativeDateLabel(cell);
        TextView current = sDateLabel.get();
        if (found != current) {
            if (current != null) restoreLabel(current);
            sDateLabel = new WeakReference<>(null);
            sLastSearchAt = 0L;
        }
        refreshDateOverlay();
    }

    private static void chooseBestCandidate() {
        long now = SystemClock.uptimeMillis();
        if (now - sLastChosenAt < 250L) return;
        sLastChosenAt = now;
        View root = sWatchedRoot.get();
        if (root == null) return;
        Rect rect = new Rect();
        View best = null;
        String bestText = null;
        int maxArea = 0;
        for (Map.Entry<WeakReference<View>, String> e : CANDIDATE_ROWS.entrySet()) {
            View v = e.getKey().get();
            if (v == null || v.getRootView() != root || !v.isShown() || !v.isAttachedToWindow()) continue;
            if (!v.getGlobalVisibleRect(rect)) continue;
            int area = rect.width() * rect.height();
            if (area > maxArea) {
                maxArea = area;
                best = v;
                bestText = e.getValue();
            }
        }
        if (best != null && best != sSourceCell.get()) {
            TextView old = sDateLabel.get();
            if (old != null) restoreLabel(old);
            removeFallbackLabel();
            sDateLabel = new WeakReference<>(null);
            sSourceCell = new WeakReference<>(best);
            sCurrentDateText = bestText;
            sLastSearchAt = 0L;
        }
    }

    private static void refreshDateOverlay() {
        if (!HerTokConfig.isShowDates()) {
            TextView old = sDateLabel.get();
            if (old != null) restoreLabel(old);
            if (sFallbackView.get() != null) {
                removeFallbackLabel();
                sDateLabel = new WeakReference<>(null);
            }
            return;
        }
        chooseBestCandidate();
        View cell = sSourceCell.get();
        if (cell == null || sCurrentDateText == null) return;
        TextView row = sDateLabel.get();
        if (row != null && (!row.isAttachedToWindow() || row.getRootView() != cell.getRootView())) {
            restoreLabel(row);
            sDateLabel = new WeakReference<>(null);
            row = null;
            sLastSearchAt = 0L;
        }
        if (row == null) {
            long now = SystemClock.uptimeMillis();
            if (now - sLastSearchAt < 250L) return;
            sLastSearchAt = now;
            row = findNativeDateLabel(cell);
            if (row == null) row = createFallbackLabel(cell);
            if (row == null) return;
            sDateLabel = new WeakReference<>(row);
            sOrigText = row.getText();
            sOrigAlpha = row.getAlpha();
            sOrigVis = row.getVisibility();
            sOrigClickable = row.isClickable();
        }
        Object p = row.getParent();
        View anchor = p instanceof View ? (View) p : cell;
        boolean show = anchor.isShown() && anchor.isAttachedToWindow() && !isCommentsPanelOpen(cell.getRootView());
        CharSequence existing = row.getText();
        if (sApplied && existing != null && !sCurrentDateText.contentEquals(existing)) {
            sOrigText = existing;
        }
        if (existing == null || !sCurrentDateText.contentEquals(existing)) {
            row.setText(sCurrentDateText);
        }
        if (Math.abs(row.getAlpha() - 0.65f) > 0.01f) {
            row.setAlpha(0.65f);
        }
        int nextVis = show ? View.VISIBLE : View.GONE;
        if (row.getVisibility() != nextVis) {
            row.setVisibility(nextVis);
        }
        sApplied = true;
        if (!sClickHooked) {
            final TextView tapTarget = row;
            tapTarget.setOnClickListener(v -> showFullDateDialog(v, sSourceCell.get()));
            sClickHooked = true;
        }
    }

    private static TextView findNativeDateLabel(View start) {
        View cur = start;
        for (int depth = 0; cur != null && depth < 20; depth++) {
            View found = cur.findViewById(NATIVE_DATE_VIEW_ID);
            if (found instanceof TextView) return (TextView) found;
            Object parent = cur.getParent();
            if (!(parent instanceof View)) break;
            String cls = parent.getClass().getName();
            if (cls.contains("RecyclerView") || cls.contains("ViewPager")) break;
            cur = (View) parent;
        }
        return null;
    }

    private static TextView createFallbackLabel(View cell) {
        if (!(cell instanceof FrameLayout) || cell.getTag(CELL_AID_TAG) == null) return null;
        if (sFallbackView.get() != null && sFallbackParent.get() == cell) return sFallbackView.get();
        removeFallbackLabel();
        FrameLayout group = (FrameLayout) cell;
        sFallbackBottomPad = group.getPaddingBottom();
        int height = (int) Math.ceil(16f * group.getResources().getDisplayMetrics().density);
        group.setPadding(group.getPaddingLeft(), group.getPaddingTop(), group.getPaddingRight(), sFallbackBottomPad + height);
        TextView tv = new TextView(group.getContext());
        tv.setTextSize(11f);
        tv.setTextColor(0xFFFFFFFF);
        tv.setShadowLayer(2f, 0f, 1f, 0x99000000);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, height);
        lp.gravity = Gravity.BOTTOM | Gravity.START;
        lp.leftMargin = group.getPaddingLeft();
        lp.bottomMargin = sFallbackBottomPad;
        group.addView(tv, lp);
        sFallbackView = new WeakReference<>(tv);
        sFallbackParent = new WeakReference<>(group);
        return tv;
    }

    private static void removeFallbackLabel() {
        ViewGroup group = sFallbackParent.get();
        TextView tv = sFallbackView.get();
        if (group != null && tv != null) {
            group.removeView(tv);
            group.setPadding(group.getPaddingLeft(), group.getPaddingTop(), group.getPaddingRight(), sFallbackBottomPad);
        }
        sFallbackView = new WeakReference<>(null);
        sFallbackParent = new WeakReference<>(null);
    }

    private static void restoreLabel(TextView row) {
        if (sClickHooked) {
            row.setOnClickListener(null);
            row.setClickable(sOrigClickable);
            sClickHooked = false;
        }
        if (!sApplied) return;
        if (sCurrentDateText != null && row.getText() != null && sCurrentDateText.contentEquals(row.getText())) {
            row.setText(sOrigText);
        }
        row.setAlpha(sOrigAlpha);
        row.setVisibility(sOrigVis);
        sApplied = false;
    }

    private static void detachDateObserver() {
        removeFallbackLabel();
        TextView row = sDateLabel.get();
        if (row != null) restoreLabel(row);
        ViewTreeObserver vto = sTreeRef.get();
        if (vto != null && sPreDraw != null && vto.isAlive()) {
            vto.removeOnPreDrawListener(sPreDraw);
        }
        sTreeRef = new WeakReference<>(null);
        sPreDraw = null;
        sDateLabel = new WeakReference<>(null);
        sWatchedRoot = new WeakReference<>(null);
    }

    private static void showFullDateDialog(View anchor, View cell) {
        try {
            Object tag = cell != null ? cell.getTag(CELL_INFO_TAG) : null;
            DateDetails info = tag instanceof DateDetails ? (DateDetails) tag : sSelectedDetails;
            if (info == null || anchor == null) return;
            Context ctx = anchor.getContext();
            Locale loc = Locale.getDefault();
            SimpleDateFormat fmt = new SimpleDateFormat("d MMMM yyyy · HH:mm:ss z", loc);
            fmt.setTimeZone(TimeZone.getDefault());
            StringBuilder msg = new StringBuilder();
            msg.append(fmt.format(new Date(info.epochSec * 1000L)));
            if (!info.author.isEmpty()) {
                msg.append("\n").append(info.author);
                if (!info.handle.isEmpty()) msg.append(" (@").append(info.handle).append(")");
            }
            if (!info.countryIso.isEmpty()) {
                msg.append("\n").append(HerTokConfig.flagEmoji(info.countryIso)).append(" ")
                        .append(HerTokConfig.localizedCountryName(info.countryIso, info.countryIso));
            }
            if (!info.aid.isEmpty()) {
                msg.append("\nID: ").append(info.aid);
            }
            new AlertDialog.Builder(ctx)
                    .setTitle("Дата публикации")
                    .setMessage(msg.toString())
                    .setNeutralButton("Меню / X-Ray", (d, w) -> {
                        android.content.Context base = ctx;
                        while (base instanceof android.content.ContextWrapper && !(base instanceof android.app.Activity)) {
                            base = ((android.content.ContextWrapper) base).getBaseContext();
                        }
                        if (!info.aid.isEmpty()) {
                            HerTokDownloader.markAidActive(info.aid);
                        }
                        if (base instanceof android.app.Activity) {
                            HerFeedGestures.showVideoActionSheet((android.app.Activity) base);
                        } else {
                            HerFeedGestures.showXRayDialog(ctx, HerTokDownloader.findByAid(info.aid));
                        }
                    })
                    .setPositiveButton("OK", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }

    private static boolean isCommentsPanelOpen(View root) {
        long now = SystemClock.uptimeMillis();
        if (sPanelRoot.get() == root && now - sPanelCheckedAt < 250L) {
            return sPanelWasOpen;
        }
        sPanelCheckedAt = now;
        sPanelRoot = new WeakReference<>(root);
        sPanelWasOpen = scanCommentsOpen(root, 0);
        return sPanelWasOpen;
    }

    private static boolean scanCommentsOpen(View v, int depth) {
        if (v == null || !v.isShown() || depth > 32) return false;
        if (Boolean.TRUE.equals(v.getTag(0x5454434D))) return true;
        String cls = v.getClass().getName().toLowerCase(Locale.ROOT);
        if (cls.contains("commentlist") || cls.contains("commentpanel") || cls.contains("commentsheet")) {
            return v.isAttachedToWindow() && v.getHeight() > 80;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (scanCommentsOpen(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static String extractRegionIso(Object post) {
        String code = reflectString(reflectGet(post, "getRegion")).toUpperCase(Locale.ROOT);
        return ISO_COUNTRIES.contains(code) ? code : "";
    }

    private static String formatFlaggedDate(Object post, long seconds) {
        String base = formatRelativeOrDate(seconds);
        if (base == null) return null;
        String iso = extractRegionIso(post);
        if (iso.isEmpty()) return base;
        return HerTokConfig.flagEmoji(iso) + " " + base;
    }

    private static String formatRelativeOrDate(long seconds) {
        long now = System.currentTimeMillis() / 1000L;
        if (seconds > 100000000000L) seconds /= 1000L;
        if (seconds < 1000000000L || seconds > now + 86400L) return null;
        long ago = Math.max(0L, now - seconds);
        String lang = Locale.getDefault().getLanguage();
        boolean ru = "ru".equals(lang) || "be".equals(lang) || "uk".equals(lang);
        if (ago < 3600L) {
            int mins = (int) Math.max(1L, ago / 60L);
            return ru ? (mins + " мин назад") : (mins + "m ago");
        }
        if (ago < 86400L) {
            int hrs = (int) (ago / 3600L);
            return ru ? (hrs + " ч назад") : (hrs + "h ago");
        }
        if (ago < 7L * 86400L) {
            int days = (int) (ago / 86400L);
            return ru ? (days + " дн назад") : (days + "d ago");
        }
        return new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(seconds * 1000L));
    }

    private static Object resolveItemParams(Object component) {
        Object f1 = reflectField(component, "LLJJJJLIIL");
        Object payload = reflectField(f1, "LL");
        if (payload != null) return payload;
        try {
            Class<?> assem = Class.forName("com.bytedance.assem.arch.reused.ReusedAssem");
            return Class.forName("X.0cP2").getMethod("LIZ", assem).invoke(null, component);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---- Feed Right Rail Visibility (Zen Mode & Custom Slots) ----

    public static void bindRailView(Object assemOrView, int slotKind) {
        if (assemOrView == null) return;
        View view = extractView(assemOrView);
        if (view == null) return;

        boolean attached;
        synchronized (ATTACHED_RAIL) {
            attached = ATTACHED_RAIL.containsKey(view);
            ATTACHED_RAIL.put(view, slotKind);
        }
        if (!attached) {
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                Integer slot;
                synchronized (ATTACHED_RAIL) {
                    slot = ATTACHED_RAIL.get(v);
                }
                if (slot != null && shouldHideSlot(slot) && v.getVisibility() != View.GONE) {
                    v.setVisibility(View.GONE);
                }
            });
        }
        if (shouldHideSlot(slotKind)) {
            view.setVisibility(View.GONE);
        }
    }

    private static boolean shouldHideSlot(int slotKind) {
        if (HerTokConfig.isZenFeed()) return true;
        if (slotKind == SLOT_DIGG) return HerTokConfig.isHideDigg();
        if (slotKind == SLOT_COMMENT) return HerTokConfig.isHideCommentBtn();
        if (slotKind == SLOT_FAVORITE) return HerTokConfig.isHideFavBtn();
        if (slotKind == SLOT_SHARE) return HerTokConfig.isHideShareBtn();
        return false;
    }

    private static View extractView(Object obj) {
        if (obj instanceof View) return (View) obj;
        Object v = reflectGet(obj, "jc");
        return v instanceof View ? (View) v : null;
    }

    // ---- Cover-Guarded Grid Card Corners (8dp) ----

    private static final ViewOutlineProvider COVER_OUTLINE = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            int w = view.getWidth();
            int h = view.getHeight();
            float r = 0f;
            try {
                if (HerTokConfig.isCardCorners() && holdsCover(view) && w > 0 && h > 0) {
                    r = COVER_RADIUS_DP * view.getResources().getDisplayMetrics().density;
                }
            } catch (Throwable ignored) {
            }
            outline.setRoundRect(0, 0, w, h, r);
        }
    };

    private static boolean holdsCover(View cell) {
        if (sCoverViewId == 0) {
            int found = cell.getResources().getIdentifier("cover", "id", cell.getContext().getPackageName());
            sCoverViewId = found != 0 ? found : -1;
        }
        return sCoverViewId > 0 && cell.findViewById(sCoverViewId) != null;
    }

    public static void applyCardCorners(View view) {
        if (view == null || view.getOutlineProvider() == COVER_OUTLINE) return;
        try {
            view.setOutlineProvider(COVER_OUTLINE);
            view.setClipToOutline(true);
            view.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.invalidateOutline());
        } catch (Throwable ignored) {
        }
    }

    // ---- Cached Reflection Helpers ----

    private static Object reflectGet(Object obj, String methodName) {
        if (obj == null) return null;
        String key = obj.getClass().getName() + "#" + methodName;
        try {
            Method m;
            synchronized (REFLECT_METHODS) {
                if (REFLECT_ABSENT.contains(key)) return null;
                m = REFLECT_METHODS.get(key);
                if (m == null) {
                    try {
                        m = obj.getClass().getMethod(methodName);
                        m.setAccessible(true);
                        if (REFLECT_METHODS.size() < 256) REFLECT_METHODS.put(key, m);
                    } catch (NoSuchMethodException e) {
                        if (REFLECT_ABSENT.size() < 256) REFLECT_ABSENT.add(key);
                        return null;
                    }
                }
            }
            return m.invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object reflectField(Object obj, String fieldName) {
        if (obj == null) return null;
        try {
            Field f = obj.getClass().getField(fieldName);
            f.setAccessible(true);
            return f.get(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static long reflectNumber(Object o) {
        return o instanceof Number ? ((Number) o).longValue() : 0L;
    }

    private static String reflectString(Object o) {
        return o instanceof String ? (String) o : "";
    }
}
