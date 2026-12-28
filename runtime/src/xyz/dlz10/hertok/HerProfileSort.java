/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.FeedItemList;
import com.ss.android.ugc.aweme.feed.model.AwemeStatistics;
import com.ss.android.ugc.aweme.profile.model.User;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Native-integrated profile sort dropdown extension for TikTok 48.0.3 (LX/0je4).
 *
 * Keeps TikTok's exact popup card, typography, padding, row height, and checkmark icon,
 * appending "Самые старые" and "По просмотрам" directly inside the native rows.
 * Sorts the active profile grid immediately in-place (preserving pinned videos at top)
 * and re-applies when new pages arrive for the same profile.
 */
public final class HerProfileSort {
    public static final int SORT_LATEST = 0;
    public static final int SORT_POPULAR = 1;
    public static final int SORT_OLDEST = 2;
    public static final int SORT_VIEWS = 3;

    // Exact TikTok 48.0.3 resource IDs from LX/0je4.LIZIZ
    private static final int ID_LATEST_ROW = 0x7f0a9a39;
    private static final int ID_LATEST_TEXT = 0x7f0a9a3a;
    private static final int ID_LATEST_CHECK = 0x7f0a9a3b;
    private static final int ID_POPULAR_ROW = 0x7f0a5279;
    private static final int ID_POPULAR_TEXT = 0x7f0a527a;
    private static final int ID_POPULAR_CHECK = 0x7f0a527b;

    private static final int TAG_HER_ENHANCED = 0x7F486201;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<String, Integer> UID_SORT_MODE = new HashMap<>();
    private static final Set<FeedItemList> TRACKED_LISTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    private static volatile String sLastUid = "";

    private HerProfileSort() {}

    /** Registers a FeedItemList seen inside LX/0PNY without mutating on every getter call. */
    public static void trackFeedList(FeedItemList feedList) {
        if (feedList != null) {
            TRACKED_LISTS.add(feedList);
        }
    }

    /** Tracks profile FeedItemList objects and applies any active HerTok sort mode on arrival. */
    public static void onProfileFeedList(FeedItemList feedList) {
        if (feedList == null) return;
        try {
            TRACKED_LISTS.add(feedList);
            String uid = inferListUid(feedList);
            if (uid.isEmpty()) return;
            int mode = getModeForUid(uid);
            if (mode == SORT_OLDEST || mode == SORT_VIEWS) {
                sortAwemeListInPlace(feedList.items, mode);
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "onProfileFeedList failed", t);
        }
    }

    public static int getModeForUid(String uid) {
        if (uid == null || uid.isEmpty()) return SORT_LATEST;
        Integer m = UID_SORT_MODE.get(uid);
        return m != null ? m.intValue() : SORT_LATEST;
    }

    /**
     * Bytecode hook invoked at the end of LX/0je4.LIZIZ(Context, AwemePagerVM) -> View.
     * Seamlessly appends "Самые старые" and "По просмотрам" inside the native dropdown card.
     */
    public static void enhancePopup(final Object popupHolder, final View rootView, final Context ctx, final Object pagerVm) {
        if (rootView == null || ctx == null) return;
        try {
            if (rootView.getTag(TAG_HER_ENHANCED) != null) return;
            rootView.setTag(TAG_HER_ENHANCED, Boolean.TRUE);
            HerGlassEngine.markSkipAutoGlass(rootView);

            final View latestRow = rootView.findViewById(ID_LATEST_ROW);
            final TextView latestText = asTextView(rootView.findViewById(ID_LATEST_TEXT));
            final View latestCheck = rootView.findViewById(ID_LATEST_CHECK);
            final View popularRow = rootView.findViewById(ID_POPULAR_ROW);
            final TextView popularText = asTextView(rootView.findViewById(ID_POPULAR_TEXT));
            final View popularCheck = rootView.findViewById(ID_POPULAR_CHECK);

            if (latestRow == null || latestText == null || !(latestRow.getParent() instanceof ViewGroup)) {
                return;
            }
            final ViewGroup rowContainer = (ViewGroup) latestRow.getParent();
            final String uid = extractTargetUid(popupHolder, pagerVm);
            if (!uid.isEmpty()) sLastUid = uid;
            final int activeMode = getModeForUid(uid);

            float d = ctx.getResources().getDisplayMetrics().density;
            boolean isLightPopup = false;
            int tCol = latestText.getCurrentTextColor();
            if (Color.alpha(tCol) > 0) {
                double lum = (0.299 * Color.red(tCol) + 0.587 * Color.green(tCol) + 0.114 * Color.blue(tCol)) / 255.0;
                isLightPopup = lum < 0.45;
            }
            boolean useGlassPopup = HerTokConfig.isLiquidGlassActive()
                    && HerTokConfig.isGlassSheetsEnabled()
                    && !HerGlassEngine.isInLiveRoom();
            final float popupRadDp = 16f;
            final float popupRadPx = popupRadDp * d;
            android.graphics.drawable.GradientDrawable cardBg = new android.graphics.drawable.GradientDrawable();
            if (useGlassPopup) {
                cardBg.setColor(isLightPopup ? 0xDCFFFFFF : 0xCC161923);
                cardBg.setStroke(Math.max(1, Math.round(0.9f * d)), isLightPopup ? 0x38FFFFFF : 0x3AFFFFFF);
            } else {
                cardBg.setColor(isLightPopup ? 0xF7FFFFFF : 0xF51A1C24);
                cardBg.setStroke(Math.max(1, Math.round(0.8f * d)), isLightPopup ? 0x1A000000 : 0x26FFFFFF);
            }
            cardBg.setCornerRadius(popupRadPx);
            if (useGlassPopup) {
                rootView.setBackground(HerGlassEngine.createGlassDrawable(
                        rootView, false, popupRadDp, false, false, cardBg));
            } else {
                rootView.setBackground(cardBg);
            }
            if (android.os.Build.VERSION.SDK_INT >= 21) {
                rootView.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, android.graphics.Outline outline) {
                        int vw = view.getWidth();
                        int vh = view.getHeight();
                        if (vw > 0 && vh > 0) {
                            outline.setRoundRect(0, 0, vw, vh, Math.round(popupRadPx));
                        }
                    }
                });
                rootView.setClipToOutline(true);
                rootView.setElevation((useGlassPopup ? 12f : 8f) * d);
            }
            int minPopupW = Math.round(176 * d);
            ViewGroup.LayoutParams rlp = rootView.getLayoutParams();
            if (rlp != null) {
                if (rlp.width > 0 && rlp.width < minPopupW) rlp.width = minPopupW;
                rlp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                rootView.setLayoutParams(rlp);
            } else {
                rootView.setLayoutParams(new LinearLayout.LayoutParams(minPopupW, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            if (rowContainer instanceof LinearLayout) {
                ((LinearLayout) rowContainer).setOrientation(LinearLayout.VERTICAL);
            }

            // Capture native row height & padding so appended rows are indistinguishable from TikTok's own
            int rowH = latestRow.getLayoutParams() != null && latestRow.getLayoutParams().height > 0
                    ? latestRow.getLayoutParams().height
                    : Math.round(42 * d);
            int padL = latestRow.getPaddingLeft();
            int padT = latestRow.getPaddingTop();
            int padR = latestRow.getPaddingRight();
            int padB = latestRow.getPaddingBottom();
            // Ensure comfortable horizontal padding when native XML puts it on TextView instead of row
            if (padL == 0 && padR == 0) {
                padL = Math.round(16 * d);
                padR = Math.round(14 * d);
            }

            // Grab exact checkmark drawable from native check view (or draw a crisp vector fallback)
            Drawable checkDrawable = extractDrawable(latestCheck != null ? latestCheck : popularCheck);
            int checkColor = latestText.getCurrentTextColor();
            if (Color.alpha(checkColor) == 0) checkColor = Color.WHITE;

            // Wrap native clicks so tapping "Недавние" or "Популярное" clears HerTok sort mode
            wrapNativeRowClick(latestRow, SORT_LATEST, uid, pagerVm, popupHolder, ctx);
            wrapNativeRowClick(popularRow, SORT_POPULAR, uid, pagerVm, popupHolder, ctx);

            final View oldestRow = buildMatchingRow(
                    ctx, latestText, checkDrawable, checkColor,
                    HerLang.tr("Самые старые", "Oldest"), rowH, padL, padT, padR, padB, d,
                    activeMode == SORT_OLDEST);
            final View viewsRow = buildMatchingRow(
                    ctx, latestText, checkDrawable, checkColor,
                    HerLang.tr("По просмотрам", "Most viewed"), rowH, padL, padT, padR, padB, d,
                    activeMode == SORT_VIEWS);

            final View oldestCheck = oldestRow.findViewWithTag("ht_check");
            final View viewsCheck = viewsRow.findViewWithTag("ht_check");

            int insertIdx = rowContainer.getChildCount();
            if (popularRow != null) {
                int pi = rowContainer.indexOfChild(popularRow);
                if (pi >= 0) insertIdx = pi + 1;
            }
            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, rowH);
            rowContainer.addView(oldestRow, insertIdx, itemLp);
            rowContainer.addView(viewsRow, Math.min(insertIdx + 1, rowContainer.getChildCount()),
                    new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));

            // Keep single-line clean labels on native rows too when widened
            latestText.setSingleLine(true);
            if (popularText != null) popularText.setSingleLine(true);

            oldestRow.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                applyCustomSort(uid, SORT_OLDEST, pagerVm, popupHolder, ctx);
            });
            viewsRow.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                applyCustomSort(uid, SORT_VIEWS, pagerVm, popupHolder, ctx);
            });

            // Sync checkmarks immediately and once more after TikTok's async Assem state observer fires
            if (activeMode == SORT_OLDEST || activeMode == SORT_VIEWS) {
                Runnable syncChecks = () -> {
                    if (latestCheck != null) latestCheck.setVisibility(View.INVISIBLE);
                    if (popularCheck != null) popularCheck.setVisibility(View.INVISIBLE);
                    if (oldestCheck != null) oldestCheck.setVisibility(activeMode == SORT_OLDEST ? View.VISIBLE : View.INVISIBLE);
                    if (viewsCheck != null) viewsCheck.setVisibility(activeMode == SORT_VIEWS ? View.VISIBLE : View.INVISIBLE);
                };
                syncChecks.run();
                rootView.post(syncChecks);
                rootView.postDelayed(syncChecks, 60L);
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "enhancePopup failed", t);
        }
    }

    private static View buildMatchingRow(
            Context ctx, TextView templateTv, Drawable checkDrawable, int checkColor,
            String label, int rowH, int padL, int padT, int padR, int padB, float d,
            boolean checked) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(padL, padT, padR, padB);
        row.setMinimumHeight(rowH);
        row.setClickable(true);
        row.setFocusable(true);
        TypedValue outBg = new TypedValue();
        if (ctx.getTheme() != null && ctx.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackground, outBg, true) && outBg.resourceId != 0) {
            row.setBackgroundResource(outBg.resourceId);
        }

        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setSingleLine(true);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, templateTv.getTextSize());
        tv.setTypeface(templateTv.getTypeface());
        tv.setTextColor(templateTv.getTextColors());
        tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = Math.round(12 * d);
        row.addView(tv, tlp);

        ImageView check = new ImageView(ctx);
        check.setTag("ht_check");
        int iconSz = Math.round(16 * d);
        if (checkDrawable != null) {
            Drawable clone = checkDrawable.getConstantState() != null
                    ? checkDrawable.getConstantState().newDrawable(ctx.getResources()).mutate()
                    : checkDrawable.mutate();
            check.setImageDrawable(clone);
        } else {
            check.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_CHECK, checkColor, false));
        }
        check.setScaleType(ImageView.ScaleType.FIT_CENTER);
        check.setVisibility(checked ? View.VISIBLE : View.INVISIBLE);
        row.addView(check, new LinearLayout.LayoutParams(iconSz, iconSz));
        return row;
    }

    private static void wrapNativeRowClick(
            View row, final int nativeMode, final String uid,
            final Object pagerVm, final Object popupHolder, final Context ctx) {
        if (row == null) return;
        final View.OnClickListener orig = readOnClickListener(row);
        row.setOnClickListener(v -> {
            if (!uid.isEmpty()) UID_SORT_MODE.put(uid, Integer.valueOf(nativeMode));
            if (nativeMode == SORT_LATEST) {
                // Immediately jump back to newest-first while TikTok's native handler refreshes
                sortProfileEverywhere(uid, SORT_LATEST, ctx, popupHolder);
            }
            if (orig != null) {
                orig.onClick(v);
            } else {
                dismissPopup(popupHolder);
            }
        });
    }

    private static void applyCustomSort(
            final String uid, final int mode, final Object pagerVm,
            final Object popupHolder, final Context ctx) {
        String targetUid = (uid != null && !uid.isEmpty()) ? uid : sLastUid;
        if (!targetUid.isEmpty()) {
            UID_SORT_MODE.put(targetUid, Integer.valueOf(mode));
        }
        dismissPopup(popupHolder);
        final WeakReference<Context> ctxRef = new WeakReference<>(ctx);
        final WeakReference<Object> popRef = new WeakReference<>(popupHolder);
        final String finalUid = targetUid;
        MAIN.post(() -> {
            int updated = sortProfileEverywhere(finalUid, mode, ctxRef.get(), popRef.get());
            if (updated == 0) {
                // Re-try shortly in case grid adapter was mid-bind
                MAIN.postDelayed(() -> sortProfileEverywhere(finalUid, mode, ctxRef.get(), popRef.get()), 260L);
            }
        });
    }

    /** Sorts every matching cached FeedItemList AND live profile RecyclerView adapter in-place. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    private static int sortProfileEverywhere(String uid, int mode, Context ctx, Object popupHolder) {
        int changed = 0;
        // 1. Sort tracked FeedItemLists returned by LX/090B / LX/0PNY
        synchronized (TRACKED_LISTS) {
            for (FeedItemList fl : TRACKED_LISTS) {
                if (fl == null || fl.items == null || fl.items.size() < 2) continue;
                String lUid = inferListUid(fl);
                if (!uid.isEmpty() && !lUid.isEmpty() && !uid.equals(lUid)) continue;
                if (sortAwemeListInPlace(fl.items, mode)) changed++;
            }
        }

        // 2. Find live profile RecyclerView(s) on current Activity and re-sort + notifyDataSetChanged
        Activity act = unwrapActivity(ctx);
        if (act == null && popupHolder != null) {
            Object anchor = readField(popupHolder, "LLJJIJI");
            if (anchor instanceof View) act = unwrapActivity(((View) anchor).getContext());
        }
        if (act == null) act = HerTokProvider.getTopActivity();
            if (act != null && !act.isFinishing() && act.getWindow() != null) {
                View decor = act.getWindow().getDecorView();
                if (decor instanceof ViewGroup) {
                    Set<Object> visitedAdapters = Collections.newSetFromMap(new IdentityHashMap<>());
                    changed += scanAndSortRecyclerViews((ViewGroup) decor, uid, mode, visitedAdapters, 0);
                    if (changed == 0 && uid != null && !uid.isEmpty()) {
                        // Retry matching visible profile grid adapter even if author UID on wrapper/user wasn't populated yet
                        visitedAdapters.clear();
                        changed += scanAndSortRecyclerViews((ViewGroup) decor, "", mode, visitedAdapters, 0);
                    }
                }
            }
            return changed;
        }

        private static boolean isRecyclerViewOrPowerList(Class<?> c) {
            while (c != null && c != Object.class) {
                String n = c.getName();
                if (n.contains("RecyclerView") || n.contains("PowerList")) return true;
                c = c.getSuperclass();
            }
            return false;
        }

        @SuppressWarnings("rawtypes")
        private static int scanAndSortRecyclerViews(
                ViewGroup vg, String uid, int mode, Set<Object> visitedAdapters, int depth) {
            if (vg == null || depth > 36 || vg.getVisibility() == View.GONE || !vg.isShown()) return 0;
            int changed = 0;
            if (isRecyclerViewOrPowerList(vg.getClass())) {
                try {
                    Method getAdapter = vg.getClass().getMethod("getAdapter");
                    Object adapter = getAdapter.invoke(vg);
                    if (adapter != null && visitedAdapters.add(adapter)) {
                        boolean sortedAny = sortAwemeListsInsideObject(adapter, uid, mode, 0,
                                Collections.newSetFromMap(new IdentityHashMap<>()));
                        if (sortedAny) {
                            try {
                                Method nd = adapter.getClass().getMethod("notifyDataSetChanged");
                                nd.invoke(adapter);
                            } catch (Throwable tNotify) {
                                HerLog.w("HerProfileSort", "notifyDataSetChanged failed", tNotify);
                            }
                            try {
                                Method scrollTo = vg.getClass().getMethod("scrollToPosition", int.class);
                                scrollTo.invoke(vg, 0);
                            } catch (Throwable tScroll) {
                                HerLog.w("HerProfileSort", "scrollToPosition failed", tScroll);
                            }
                            changed++;
                        }
                    }
                } catch (Throwable t) {
                    HerLog.w("HerProfileSort", "scanAndSortRecyclerViews adapter failed", t);
                }
            }
            for (int i = 0; i < vg.getChildCount(); i++) {
                View ch = vg.getChildAt(i);
                if (ch instanceof ViewGroup) {
                    changed += scanAndSortRecyclerViews((ViewGroup) ch, uid, mode, visitedAdapters, depth + 1);
                }
            }
            return changed;
        }

        private static boolean shouldRecurseIntoObject(Object val) {
            if (val == null || val instanceof View || val instanceof Context
                    || val instanceof android.graphics.Paint || val instanceof android.graphics.drawable.Drawable) {
                return false;
            }
            String vcn = val.getClass().getName();
            if (vcn.startsWith("android.") || vcn.startsWith("java.lang.")
                    || vcn.startsWith("kotlin.") || vcn.startsWith("xyz.dlz10.")) {
                return false;
            }
            return vcn.startsWith("X.")
                    || vcn.startsWith("androidx.recyclerview")
                    || vcn.contains("powerlist")
                    || vcn.contains("aweme")
                    || vcn.contains("profile")
                    || vcn.contains("Adapter");
        }

        @SuppressWarnings("rawtypes")
        private static boolean sortAwemeListsInsideObject(
                Object obj, String uid, int mode, int depth, Set<Object> seen) {
            if (obj == null || depth > 5 || !seen.add(obj)) return false;
            String cn = obj.getClass().getName();
            if (cn.startsWith("android.") || cn.startsWith("java.lang.") || cn.startsWith("xyz.dlz10.hertok.")) {
                return false;
            }
            boolean any = false;
            try {
                Method getData = obj.getClass().getMethod("getData");
                Object dataObj = getData.invoke(obj);
                if (dataObj instanceof List) {
                    List dl = (List) dataObj;
                    if (dl.size() >= 2 && isMatchingProfileAwemeList(dl, uid)) {
                        if (sortAwemeListInPlace(dl, mode)) any = true;
                    }
                }
            } catch (Throwable ignored) {
            }
            Class<?> c = obj.getClass();
            while (c != null && c != Object.class) {
                Field[] fields;
                try {
                    fields = c.getDeclaredFields();
                } catch (Throwable ignored) {
                    break;
                }
                for (Field f : fields) {
                    try {
                        f.setAccessible(true);
                        Object val = f.get(obj);
                        if (val == null) continue;
                        if (val instanceof List) {
                            List list = (List) val;
                            if (list.size() >= 2 && isMatchingProfileAwemeList(list, uid)) {
                                if (sortAwemeListInPlace(list, mode)) any = true;
                            } else if (depth < 4 && !list.isEmpty() && list.size() <= 16) {
                                for (int k = 0; k < list.size(); k++) {
                                    Object elem = list.get(k);
                                    if (shouldRecurseIntoObject(elem)
                                            && sortAwemeListsInsideObject(elem, uid, mode, depth + 1, seen)) {
                                        any = true;
                                    }
                                }
                            }
                        } else if (depth < 4 && shouldRecurseIntoObject(val)) {
                            if (sortAwemeListsInsideObject(val, uid, mode, depth + 1, seen)) any = true;
                        }
                    } catch (Throwable t) {
                        HerLog.w("HerProfileSort", "inspect field in sortAwemeListsInsideObject failed", t);
                    }
                }
                c = c.getSuperclass();
            }
            return any;
        }

    @SuppressWarnings("rawtypes")
    private static boolean isMatchingProfileAwemeList(List list, String uid) {
        int awemeCount = 0;
        int uidMatch = 0;
        int check = Math.min(list.size(), 6);
        for (int i = 0; i < check; i++) {
            Object item = list.get(i);
            if (item instanceof Aweme) {
                awemeCount++;
                Aweme a = (Aweme) item;
                if (!uid.isEmpty()) {
                    String au = safeAuthorUid(a);
                    if (uid.equals(au)) uidMatch++;
                }
            }
        }
        if (awemeCount < 2) return false;
        return uid.isEmpty() || uidMatch >= 1;
    }

    private static boolean isPlaceholder(Aweme a) {
        if (a == null) return true;
        try {
            String aid = a.getAid();
            return (aid == null || aid.isEmpty()) && getCreateTimeSec(a) <= 0L;
        } catch (Throwable ignored) {
            return false;
        }
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static boolean sortAwemeListInPlace(List list, final int mode) {
        if (list == null || list.size() < 2) return false;
        try {
            List<Aweme> pinned = new ArrayList<>();
            List<Aweme> regular = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                Object o = list.get(i);
                if (!(o instanceof Aweme)) return false;
                Aweme a = (Aweme) o;
                if (isPlaceholder(a) || isPinned(a)) pinned.add(a);
                else regular.add(a);
            }
            if (regular.size() < 2) return false;
            Collections.sort(regular, new Comparator<Aweme>() {
                @Override
                public int compare(Aweme a, Aweme b) {
                    int cmp;
                    if (mode == SORT_OLDEST) {
                        cmp = Long.compare(getCreateTimeSec(a), getCreateTimeSec(b));
                        if (cmp != 0) return cmp;
                        return Long.compare(getPlayCount(b), getPlayCount(a));
                    }
                    if (mode == SORT_VIEWS) {
                        cmp = Long.compare(getPlayCount(b), getPlayCount(a));
                        if (cmp != 0) return cmp;
                        return Long.compare(getCreateTimeSec(b), getCreateTimeSec(a));
                    }
                    if (mode == SORT_POPULAR) {
                        cmp = Long.compare(getDiggCount(b), getDiggCount(a));
                        if (cmp != 0) return cmp;
                    }
                    // SORT_LATEST
                    return Long.compare(getCreateTimeSec(b), getCreateTimeSec(a));
                }
            });
            if (pinned.isEmpty() && regular.isEmpty()) {
                return false;
            }
            list.clear();
            list.addAll(pinned);
            list.addAll(regular);
            return true;
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "sortAwemeListInPlace failed", t);
            return false;
        }
    }

    private static volatile boolean sTopProbed = false;
    private static volatile Field sIsTopField = null;
    private static volatile Method sGetIsTopMethod = null;

    private static boolean isPinned(Aweme a) {
        if (a == null) return false;
        if (!sTopProbed) {
            sTopProbed = true;
            try {
                Field f = a.getClass().getField("isTop");
                f.setAccessible(true);
                sIsTopField = f;
            } catch (Throwable ignored) {
                try {
                    sGetIsTopMethod = a.getClass().getMethod("getIsTop");
                } catch (Throwable t) {
                    HerLog.w("HerProfileSort", "getIsTop lookup failed", t);
                }
            }
        }
        try {
            if (sIsTopField != null) {
                return sIsTopField.getInt(a) == 1;
            }
            if (sGetIsTopMethod != null) {
                Object v = sGetIsTopMethod.invoke(a);
                if (v instanceof Integer) return ((Integer) v).intValue() == 1;
                if (v instanceof Boolean) return ((Boolean) v).booleanValue();
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "isPinned read failed", t);
        }
        return false;
    }

    private static long getCreateTimeSec(Aweme a) {
        try {
            return a.getCreateTime();
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long getPlayCount(Aweme a) {
        try {
            AwemeStatistics st = a.getStatistics();
            return st != null ? st.getPlayCount() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static long getDiggCount(Aweme a) {
        try {
            AwemeStatistics st = a.getStatistics();
            return st != null ? st.getDiggCount() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
    }

    private static String inferListUid(FeedItemList fl) {
        if (fl == null) return "";
        try {
            if (fl.dataUserId != null && !fl.dataUserId.isEmpty()) return fl.dataUserId;
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "inferListUid dataUserId failed", t);
        }
        try {
            if (fl.items != null) {
                for (int i = 0; i < Math.min(fl.items.size(), 4); i++) {
                    Object o = fl.items.get(i);
                    if (o instanceof Aweme) {
                        String u = safeAuthorUid((Aweme) o);
                        if (!u.isEmpty()) return u;
                    }
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "inferListUid items scan failed", t);
        }
        return "";
    }

    private static String safeAuthorUid(Aweme a) {
        if (a == null) return "";
        try {
            User au = a.getAuthor();
            if (au != null) {
                String uid = au.getUid();
                if (uid != null && !uid.isEmpty()) return uid;
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "safeAuthorUid getAuthor failed", t);
        }
        return "";
    }

    private static String extractTargetUid(Object popupHolder, Object pagerVm) {
        if (popupHolder != null) {
            try {
                Object pu = readField(popupHolder, "LLJJJ");
                if (pu instanceof User) {
                    String pid = ((User) pu).getUid();
                    if (pid != null && !pid.isEmpty()) return pid;
                }
                Object pa = readField(popupHolder, "LLJJJIL");
                if (pa instanceof Aweme) {
                    String aidUid = safeAuthorUid((Aweme) pa);
                    if (!aidUid.isEmpty()) return aidUid;
                }
            } catch (Throwable t) {
                HerLog.w("HerProfileSort", "extractTargetUid popupHolder failed", t);
            }
        }
        if (pagerVm != null) {
            try {
                Object u = readField(pagerVm, "LLJJIJIL");
                if (u instanceof User) {
                    String id = ((User) u).getUid();
                    if (id != null && !id.isEmpty()) return id;
                }
                Object avm = readField(pagerVm, "LLJJJJ");
                if (avm instanceof Aweme) {
                    String aUid = safeAuthorUid((Aweme) avm);
                    if (!aUid.isEmpty()) return aUid;
                }
            } catch (Throwable t) {
                HerLog.w("HerProfileSort", "extractTargetUid pagerVm failed", t);
            }
        }
        return "";
    }

    private static void dismissPopup(Object popupHolder) {
        if (popupHolder == null) return;
        try {
            Object tip = readField(popupHolder, "LLJJJJJIL");
            if (tip != null) {
                Method m = tip.getClass().getMethod("dismiss");
                m.invoke(tip);
            }
        } catch (Throwable t) {
            HerLog.w("HerProfileSort", "dismissPopup failed", t);
        }
    }

    private static View.OnClickListener readOnClickListener(View v) {
        try {
            Method m = View.class.getDeclaredMethod("getListenerInfo");
            m.setAccessible(true);
            Object info = m.invoke(v);
            if (info == null) return null;
            Field f = info.getClass().getDeclaredField("mOnClickListener");
            f.setAccessible(true);
            Object l = f.get(info);
            return l instanceof View.OnClickListener ? (View.OnClickListener) l : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Drawable extractDrawable(View v) {
        if (v instanceof ImageView) return ((ImageView) v).getDrawable();
        return null;
    }

    private static TextView asTextView(View v) {
        return v instanceof TextView ? (TextView) v : null;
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
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
