/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Private local "Посмотреть позже" (Watch Later) queue:
 * saves videos locally inside HerTok without sending likes or favorites to TikTok,
 * supports sequential watching, search/filtering, HD download, and Podcast background playback.
 */
public final class HerWatchLater {
    private static final String PREFS = "hertok_watch_later";
    private static final String KEY_QUEUE = "queue_v1";
    private static final int MAX_ITEMS = 300;

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Map<String, QueueItem> QUEUE = Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile boolean sLoaded = false;

    public static final class QueueItem {
        public final String aid;
        public final String handle;
        public final String title;
        public final String coverUrl;
        public final String videoUrl;
        public final String audioUrl;
        public final int durationSec;
        public final long addedAtMs;
        public final boolean watched;

        public QueueItem(
                String aid, String handle, String title, String coverUrl,
                String videoUrl, String audioUrl, int durationSec,
                long addedAtMs, boolean watched) {
            this.aid = aid == null ? "" : aid.trim();
            this.handle = handle == null ? "" : handle.trim();
            this.title = title == null ? "" : title.trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
            this.videoUrl = videoUrl == null ? "" : videoUrl.trim();
            this.audioUrl = audioUrl == null ? "" : audioUrl.trim();
            this.durationSec = Math.max(0, durationSec);
            this.addedAtMs = addedAtMs > 0L ? addedAtMs : System.currentTimeMillis();
            this.watched = watched;
        }

        QueueItem withWatched(boolean w) {
            return new QueueItem(aid, handle, title, coverUrl, videoUrl, audioUrl, durationSec, addedAtMs, w);
        }
    }

    private HerWatchLater() {}

    public static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerWatchLater.class) {
            if (sLoaded) return;
            sLoaded = true;
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_QUEUE, "");
                if (raw == null || raw.isEmpty()) return;
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o == null) continue;
                    String aid = o.optString("a", "");
                    if (aid.isEmpty()) continue;
                    QUEUE.put(aid, new QueueItem(
                            aid,
                            o.optString("h", ""),
                            o.optString("t", ""),
                            o.optString("cov", ""),
                            o.optString("v", ""),
                            o.optString("m", ""),
                            o.optInt("d", 0),
                            o.optLong("ts", 0L),
                            o.optBoolean("w", false)));
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void saveAsync() {
        final List<QueueItem> snap;
        synchronized (QUEUE) {
            snap = new ArrayList<>(QUEUE.values());
        }
        EXEC.execute(() -> {
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                JSONArray arr = new JSONArray();
                for (QueueItem q : snap) {
                    JSONObject o = new JSONObject();
                    o.put("a", q.aid);
                    o.put("h", q.handle);
                    o.put("t", q.title);
                    o.put("cov", q.coverUrl);
                    o.put("v", q.videoUrl);
                    o.put("m", q.audioUrl);
                    o.put("d", q.durationSec);
                    o.put("ts", q.addedAtMs);
                    o.put("w", q.watched);
                    arr.put(o);
                }
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_QUEUE, arr.toString()).apply();
            } catch (Throwable ignored) {
            }
        });
    }

    public static boolean isSaved(String aid) {
        if (aid == null || aid.isEmpty()) return false;
        ensureLoaded();
        return QUEUE.containsKey(aid);
    }

    public static boolean toggleSave(Context ctx, HerTokDownloader.CapturedMedia media) {
        if (media == null || media.aid == null || media.aid.isEmpty()) return false;
        String handle = !media.handle.isEmpty() ? media.handle : media.author;
        return toggleRaw(ctx, media.aid, handle, media.title, media.coverUrl,
                media.videoUrl, media.audioUrl, media.durationSec);
    }

    public static boolean toggleRaw(
            Context ctx, String aid, String handle, String title,
            String coverUrl, String videoUrl, String audioUrl, int durationSec) {
        if (aid == null || aid.isEmpty()) return false;
        ensureLoaded();
        boolean added;
        synchronized (QUEUE) {
            if (QUEUE.containsKey(aid)) {
                QUEUE.remove(aid);
                added = false;
            } else {
                QUEUE.put(aid, new QueueItem(aid, handle, title, coverUrl, videoUrl, audioUrl,
                        durationSec, System.currentTimeMillis(), false));
                while (QUEUE.size() > MAX_ITEMS) {
                    QUEUE.remove(QUEUE.keySet().iterator().next());
                }
                added = true;
            }
        }
        saveAsync();
        if (ctx != null) {
            HerMaxSheet.showFloatingBanner(ctx,
                    added ? HerLang.tr("Добавлено в «Посмотреть позже»", "Added to Watch Later")
                            : HerLang.tr("Убрано из очереди", "Removed from queue"),
                    added ? HerLang.tr("Сохранено приватно без лайка и избранного",
                                    "Saved privately without liking or bookmarking")
                            : HerLang.tr("Удалено из локальной очереди HerTok",
                                    "Deleted from local HerTok queue"),
                    added ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_TRASH,
                    100);
        }
        return added;
    }

    public static void markWatched(String aid) {
        if (aid == null || aid.isEmpty()) return;
        ensureLoaded();
        boolean changed = false;
        synchronized (QUEUE) {
            QueueItem q = QUEUE.get(aid);
            if (q != null && !q.watched) {
                QUEUE.put(aid, q.withWatched(true));
                changed = true;
            }
        }
        if (changed) saveAsync();
    }

    public static void remove(String aid) {
        if (aid == null || aid.isEmpty()) return;
        ensureLoaded();
        synchronized (QUEUE) {
            QUEUE.remove(aid);
        }
        saveAsync();
    }

    public static void clearWatched() {
        ensureLoaded();
        synchronized (QUEUE) {
            List<String> drop = new ArrayList<>();
            for (QueueItem q : QUEUE.values()) {
                if (q.watched) drop.add(q.aid);
            }
            for (String k : drop) QUEUE.remove(k);
        }
        saveAsync();
    }

    public static int count() {
        ensureLoaded();
        return QUEUE.size();
    }

    public static int unwatchedCount() {
        ensureLoaded();
        int c = 0;
        synchronized (QUEUE) {
            for (QueueItem q : QUEUE.values()) {
                if (!q.watched) c++;
            }
        }
        return c;
    }

    public static List<QueueItem> getFiltered(String query, int mode) {
        // mode: 0 = all, 1 = unwatched, 2 = watched
        ensureLoaded();
        List<QueueItem> all;
        synchronized (QUEUE) {
            all = new ArrayList<>(QUEUE.values());
        }
        Collections.reverse(all);
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<QueueItem> out = new ArrayList<>();
        for (QueueItem it : all) {
            if (mode == 1 && it.watched) continue;
            if (mode == 2 && !it.watched) continue;
            if (!q.isEmpty()) {
                boolean match = it.handle.toLowerCase(Locale.ROOT).contains(q)
                        || it.title.toLowerCase(Locale.ROOT).contains(q)
                        || it.aid.contains(q);
                if (!match) continue;
            }
            out.add(it);
        }
        return out;
    }

    public static List<HerBackgroundAudio.Track> buildAudioPlaylist() {
        List<QueueItem> items = getFiltered("", 0);
        List<HerBackgroundAudio.Track> out = new ArrayList<>();
        for (QueueItem it : items) {
            String primary = !it.videoUrl.isEmpty() ? it.videoUrl : it.audioUrl;
            if (primary.isEmpty()) continue;
            String t = !it.title.isEmpty() ? it.title : ("@" + (it.handle.isEmpty() ? it.aid : it.handle));
            String sub = HerLang.tr("Посмотреть позже", "Watch Later") + (!it.handle.isEmpty() ? (" · @" + it.handle) : "");
            out.add(new HerBackgroundAudio.Track(it.aid, t, sub, primary, it.audioUrl, it.coverUrl, 0L));
        }
        return out;
    }

    // ---- 3-Style Private Queue Sheet ----

    public static void showSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        ensureLoaded();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        final LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        final int[] mode = {0};
        final String[] query = {""};

        LinearLayout hdr = new LinearLayout(act);
        hdr.setOrientation(LinearLayout.HORIZONTAL);
        hdr.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout tCol = new LinearLayout(act);
        tCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleTv = new TextView(act);
        titleTv.setText(HerLang.tr("Посмотреть позже", "Watch Later"));
        titleTv.setTextSize(18.5f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(theme.textPrimary);
        tCol.addView(titleTv);

        final TextView subTv = new TextView(act);
        subTv.setTextSize(12.5f);
        subTv.setTextColor(theme.textSecondary);
        tCol.addView(subTv);
        hdr.addView(tCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Runnable[] renderRef = new Runnable[1];

        TextView watchNextBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Смотреть подряд", "Play next"), 1, v -> {
            List<QueueItem> unwatched = getFiltered("", 1);
            if (unwatched.isEmpty()) unwatched = getFiltered("", 0);
            if (unwatched.isEmpty()) {
                HerMaxSheet.showFloatingBanner(act, HerLang.tr("Очередь пуста", "Queue is empty"),
                        HerLang.tr("Добавь ролики через меню ролика или X-Ray",
                                "Add videos via the video menu or X-Ray"),
                        HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                return;
            }
            QueueItem first = unwatched.get(0);
            markWatched(first.aid);
            dlg.dismiss();
            HerDmFeed.openAweme(act, first.aid, first.handle);
        });
        watchNextBtn.setTextSize(11.5f);
        watchNextBtn.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
        hdr.addView(watchNextBtn);

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Math.round(10 * d);
        sheet.addView(hdr, hlp);

        // Compact search bar
        EditText searchEt = new EditText(act);
        searchEt.setHint(HerLang.tr("Поиск по автору или описанию...", "Search by author or caption..."));
        searchEt.setHintTextColor(theme.textSecondary);
        searchEt.setTextColor(theme.textPrimary);
        searchEt.setTextSize(13.5f);
        searchEt.setSingleLine(true);
        searchEt.setPadding(Math.round(13 * d), Math.round(9 * d), Math.round(13 * d), Math.round(9 * d));
        searchEt.setBackground(HerMaxShapes.rounded(
                theme.surfaceElevated, theme.strokeSubtle, Math.max(1f, 0.75f * d),
                theme.isMinimal() ? 10 * d : 14 * d));
        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                query[0] = s == null ? "" : s.toString();
                if (renderRef[0] != null) renderRef[0].run();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.bottomMargin = Math.round(8 * d);
        sheet.addView(searchEt, slp);

        // Filter row
        final LinearLayout filterRow = new LinearLayout(act);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams frlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        frlp.bottomMargin = Math.round(10 * d);
        sheet.addView(filterRow, frlp);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        final LinearLayout listHost = new LinearLayout(act);
        listHost.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listHost);
        sheet.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.48f)));

        LinearLayout foot = new LinearLayout(act);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Math.round(10 * d);

        TextView podBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Подкаст фоном", "Podcast Mode"), 0, v -> {
            List<HerBackgroundAudio.Track> pl = buildAudioPlaylist();
            if (pl.isEmpty()) {
                HerMaxSheet.showFloatingBanner(act, HerLang.tr("Нет аудио в очереди", "No audio in queue"),
                        HerLang.tr("Добавь ролики из ленты для фонового прослушивания",
                                "Add videos from the feed for background listening"),
                        HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            } else {
                dlg.dismiss();
                HerBackgroundAudio.startPlaylist(act, pl, 0);
            }
        });
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        pblp.rightMargin = Math.round(8 * d);
        foot.addView(podBtn, pblp);

        foot.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(foot, flp);

        renderRef[0] = () -> {
            subTv.setText(HerLang.trFmt("Приватная очередь · Всего: %d · Непросмотрено: %d",
                    "Private queue · Total: %d · Unwatched: %d", count(), unwatchedCount()));
            filterRow.removeAllViews();
            String[] labels = {
                    HerLang.tr("Все", "All"),
                    HerLang.tr("Новые", "Unwatched"),
                    HerLang.tr("Просмотрено", "Watched")
            };
            for (int i = 0; i < labels.length; i++) {
                final int mIdx = i;
                boolean actv = mode[0] == i;
                TextView pill = new TextView(act);
                pill.setText(labels[i]);
                pill.setTextSize(12f);
                pill.setGravity(Gravity.CENTER);
                pill.setTypeface(Typeface.create("sans-serif-medium", actv ? Typeface.BOLD : Typeface.NORMAL));
                pill.setTextColor(actv ? theme.onPrimaryAccent : theme.textPrimary);
                pill.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
                pill.setBackground(HerMaxShapes.rippleRounded(
                        actv ? theme.primaryAccent : theme.surfaceElevated,
                        theme.primaryContainer,
                        actv ? 0 : theme.strokeSubtle,
                        actv ? 0f : Math.max(1f, 0.7f * d),
                        theme.isMinimal() ? 8 * d : 999f));
                pill.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    mode[0] = mIdx;
                    renderRef[0].run();
                });
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                if (i + 1 < labels.length) plp.rightMargin = Math.round(6 * d);
                filterRow.addView(pill, plp);
            }

            listHost.removeAllViews();
            List<QueueItem> items = getFiltered(query[0], mode[0]);
            if (items.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(HerLang.tr(
                        "Очередь «Посмотреть позже» пока пуста.\n\nСохраняй любые ролики в 1 тап через Меню ролика или X-Ray — без лайка и без засорения избранного аккаунта.",
                        "Your Watch Later queue is empty.\n\nSave any video in 1 tap from the Video Menu or X-Ray — without liking or cluttering your account favorites."));
                empty.setTextColor(theme.textSecondary);
                empty.setTextSize(13f);
                empty.setLineSpacing(0f, 1.25f);
                empty.setPadding(Math.round(14 * d), Math.round(16 * d), Math.round(14 * d), Math.round(16 * d));
                empty.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 16 * d));
                listHost.addView(empty);
                return;
            }

            SimpleDateFormat sdf = new SimpleDateFormat("dd.MM · HH:mm", Locale.getDefault());
            int cap = Math.min(items.size(), 90);
            for (int i = 0; i < cap; i++) {
                final QueueItem it = items.get(i);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(11 * d), Math.round(9 * d), Math.round(11 * d), Math.round(9 * d));
                row.setBackground(HerMaxShapes.rippleSquircle(
                        theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle,
                        theme.isMinimal() ? 10 * d : 16 * d));

                float thumbRad = theme.isMinimal() ? 6 * d : 10 * d;
                FrameLayout thumb = new FrameLayout(act);
                thumb.setBackground(HerMaxShapes.squircleCard(
                        theme.isDark ? 0xFF252730 : 0xFFE5E7EF, theme.strokeSubtle, thumbRad));
                ImageView ph = new ImageView(act);
                ph.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CLOCK, theme.primaryAccent, !theme.isMinimal()));
                thumb.addView(ph, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                ImageView cov = new ImageView(act);
                cov.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.addView(cov, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (!it.coverUrl.isEmpty()) {
                    HerMaxSheet.loadRoundedThumbAsync(cov, it.coverUrl, Math.round(120 * d), thumbRad);
                }
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(56 * d));
                tlp.rightMargin = Math.round(11 * d);
                row.addView(thumb, tlp);

                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);

                TextView whoTv = new TextView(act);
                whoTv.setText(!it.handle.isEmpty() ? ("@" + it.handle) : (HerLang.tr("Видео #", "Video #") + it.aid));
                whoTv.setTextSize(13.5f);
                whoTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                whoTv.setTextColor(it.watched ? theme.textSecondary : theme.textPrimary);
                whoTv.setSingleLine(true);
                whoTv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(whoTv);

                TextView descTv = new TextView(act);
                descTv.setText(it.title.isEmpty() ? HerLang.tr("Без описания", "No caption") : it.title);
                descTv.setTextSize(12f);
                descTv.setTextColor(theme.textSecondary);
                descTv.setMaxLines(1);
                descTv.setEllipsize(TextUtils.TruncateAt.END);
                col.addView(descTv);

                TextView metaTv = new TextView(act);
                metaTv.setText(sdf.format(new Date(it.addedAtMs))
                        + (it.durationSec > 0 ? (" · " + it.durationSec + HerLang.tr("с", "s")) : "")
                        + (it.watched ? HerLang.tr(" · Просмотрено", " · Watched") : ""));
                metaTv.setTextSize(10.8f);
                metaTv.setTextColor(theme.textSecondary);
                col.addView(metaTv);
                row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                // Delete icon button
                ImageView delBtn = new ImageView(act);
                delBtn.setPadding(Math.round(8 * d), Math.round(8 * d), Math.round(8 * d), Math.round(8 * d));
                delBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_TRASH, theme.textSecondary, false));
                delBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    remove(it.aid);
                    renderRef[0].run();
                });
                row.addView(delBtn, new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d)));

                row.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    markWatched(it.aid);
                    dlg.dismiss();
                    HerDmFeed.openAweme(act, it.aid, it.handle);
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(7 * d);
                listHost.addView(row, rlp);
            }

            if (count() > unwatchedCount()) {
                TextView cleanBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Убрать просмотренные", "Clear watched"), 2, v -> {
                    clearWatched();
                    renderRef[0].run();
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.topMargin = Math.round(6 * d);
                listHost.addView(cleanBtn, clp);
            }
        };

        renderRef[0].run();
        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }
}
