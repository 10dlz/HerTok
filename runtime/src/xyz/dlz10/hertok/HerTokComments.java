/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;

/**
 * Comments enhancement engine: strips server watermarks from comment photos,
 * allows copying comment text / @handle, and saves comment photos and animated/static
 * stickers via long-press menu.
 */
public final class HerTokComments {
    private static final String ORIGIN_SEG = "-image-origin";
    private static final String MEDIUM_SEG = "-image-medium";
    private static final int TAG_ORIG_LONG_CLICK = 0x7A205501;
    private static final int TAG_BODY_CELL = 0x7A205502;
    private static final int TAG_BODY_HOOKED = 0x7A205503;
    private static final int TAG_BODY_ITEM_VIEW = 0x7A205504;
    private static final WeakHashMap<View, WeakReference<Object>> BOUND_CELLS = new WeakHashMap<>();
    private static final ExecutorService TRANS_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HerTokComments() {}

    public static UrlModel cleanCommentImageUrl(UrlModel orig) {
        if (orig == null || !HerTokConfig.isRemoveCommentWm()) return orig;
        try {
            List<String> urls = orig.getUrlList();
            if (urls == null || urls.isEmpty()) return orig;
            boolean changed = false;
            List<String> cleanUrls = new ArrayList<>(urls.size());
            for (String u : urls) {
                if (u != null && u.contains(ORIGIN_SEG)) {
                    cleanUrls.add(u.replace(ORIGIN_SEG, MEDIUM_SEG));
                    changed = true;
                } else {
                    cleanUrls.add(u);
                }
            }
            if (!changed) return orig;
            try {
                Field f = orig.getClass().getField("urlList");
                f.set(orig, cleanUrls);
            } catch (Throwable t1) {
                try {
                    urls.clear();
                    urls.addAll(cleanUrls);
                } catch (Throwable t2) {
                    HerLog.w("HerTokComments", "cleanCommentImageUrl fallback failed", t2);
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "cleanCommentImageUrl failed", t);
        }
        return orig;
    }

    public static void bindCommentCell(Object cell) {
        if (cell == null) return;
        try {
            Object comment = resolveCommentObject(cell);
            Object user = comment != null ? invokeNoArg(comment, "getUser") : null;
            String boundUid = strOrEmpty(invokeNoArg(user, "getUid"));
            String boundHandle = strOrEmpty(invokeNoArg(user, "getUniqueId"));
            String boundNick = HerTokBadges.stripMarkers(strOrEmpty(invokeNoArg(user, "getNickname")));
            if (!boundUid.isEmpty()) {
                HerTokBadges.observeAccount(boundUid, boundHandle, boundNick);
            }
            View itemView = null;
            Field ivField = findField(cell.getClass(), "itemView");
            Object vObj = ivField != null ? ivField.get(cell) : null;
            if (vObj instanceof View) {
                itemView = (View) vObj;
                synchronized (BOUND_CELLS) {
                    BOUND_CELLS.put(itemView, new WeakReference<>(cell));
                }
                HerGlassEngine.onCommentCellBound(itemView);
                if (!boundUid.isEmpty() && itemView instanceof ViewGroup) {
                    bindAuthorBadgeInCommentView(cell, (ViewGroup) itemView, boundUid, boundHandle, boundNick);
                }
            }
            // Attach long-click menu directly on comment body (LLJLLL) WITHOUT enabling
            // setTextIsSelectable(true), which breaks "show more", selection handles, and scrolling.
            for (String fn : new String[]{"LLJLLL", "LLJLIL", "LLLJL"}) {
                Field bodyField = findField(cell.getClass(), fn);
                Object bodyObj = bodyField != null ? bodyField.get(cell) : null;
                if (bodyObj instanceof View) {
                    attachBodyLongClick((View) bodyObj, itemView, cell);
                    if ("LLJLLL".equals(fn)) break;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "bindCommentCell failed", t);
        }
    }

    private static void bindAuthorBadgeInCommentView(
            Object cell, ViewGroup itemView, String uid, String handle, String nick) {
        try {
            String[] candFields = {"LLJLIL", "LLLJL", "LLLLII", "LLLLIILL", "LLLLLL"};
            for (String fn : candFields) {
                Field f = findField(cell.getClass(), fn);
                Object vo = f != null ? f.get(cell) : null;
                if (vo instanceof TextView) {
                    TextView tv = (TextView) vo;
                    CharSequence cs = tv.getText();
                    String s = cs != null ? HerTokBadges.stripMarkers(cs.toString()).trim() : "";
                    if (!s.isEmpty() && ((nick != null && !nick.isEmpty() && s.equals(nick))
                            || (!handle.isEmpty() && (s.equals(handle) || s.equals("@" + handle))))) {
                        HerTokBadges.bindUidToView(tv, uid, handle, s);
                        return;
                    }
                }
            }
            TextView match = findCommentAuthorTv(itemView, handle, nick, 0);
            if (match != null) {
                HerTokBadges.bindUidToView(match, uid, handle, nick);
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "bindAuthorBadgeInCommentView failed", t);
        }
    }

    private static TextView findCommentAuthorTv(ViewGroup vg, String handle, String nick, int depth) {
        if (vg == null || depth > 8) return null;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof TextView) {
                CharSequence cs = ((TextView) ch).getText();
                String s = cs != null ? HerTokBadges.stripMarkers(cs.toString()).trim() : "";
                if (!s.isEmpty() && ((nick != null && !nick.isEmpty() && s.equals(nick))
                        || (!handle.isEmpty() && (s.equals(handle) || s.equals("@" + handle))))) {
                    return (TextView) ch;
                }
            } else if (ch instanceof ViewGroup) {
                TextView inner = findCommentAuthorTv((ViewGroup) ch, handle, nick, depth + 1);
                if (inner != null) return inner;
            }
        }
        return null;
    }

    private static void attachBodyLongClick(View bodyView, View itemView, Object cell) {
        if (bodyView == null) return;
        bodyView.setTag(TAG_BODY_CELL, new WeakReference<>(cell));
        bodyView.setTag(TAG_BODY_ITEM_VIEW, itemView);
        if (bodyView instanceof TextView) {
            TextView tv = (TextView) bodyView;
            if (tv.isTextSelectable()) {
                tv.setTextIsSelectable(false);
            }
        }
        // Keep comment body touch/expand ("Показать все") and long-press 100% native unless custom menu is explicitly enabled
        if (HerTokConfig.isCommentCopy()) {
            bodyView.setLongClickable(true);
            if (bodyView.getTag(TAG_BODY_HOOKED) == null) {
                bodyView.setTag(TAG_BODY_HOOKED, Boolean.TRUE);
                bodyView.setOnLongClickListener(v -> {
                    Object ivObj = v.getTag(TAG_BODY_ITEM_VIEW);
                    View anchor = ivObj instanceof View ? (View) ivObj : v;
                    Object origObj = anchor.getTag(TAG_ORIG_LONG_CLICK);
                    View.OnLongClickListener orig = origObj instanceof View.OnLongClickListener
                            ? (View.OnLongClickListener) origObj
                            : null;
                    if (!HerTokConfig.isCommentCopy()) {
                        return orig != null && orig.onLongClick(anchor);
                    }
                    Object cRef = v.getTag(TAG_BODY_CELL);
                    Object boundCell = cRef instanceof WeakReference ? ((WeakReference<?>) cRef).get() : null;
                    if (boundCell == null) {
                        return orig != null && orig.onLongClick(anchor);
                    }
                    return openCommentMenu(anchor, boundCell, orig);
                });
            }
        }
    }

    public static void attachCommentLongClick(View view, View.OnLongClickListener orig) {
        if (view == null) return;
        view.setTag(TAG_ORIG_LONG_CLICK, orig);
        view.setOnLongClickListener(v -> {
            if (!HerTokConfig.isCommentCopy()) {
                return orig != null && orig.onLongClick(v);
            }
            Object cell;
            synchronized (BOUND_CELLS) {
                WeakReference<Object> ref = BOUND_CELLS.get(v);
                cell = ref != null ? ref.get() : null;
            }
            if (cell == null) {
                return orig != null && orig.onLongClick(v);
            }
            return openCommentMenu(v, cell, orig);
        });
    }

    private static Object resolveCommentObject(Object cell) {
        Object c = invokeNoArg(cell, "B6");
        if (c != null && c.getClass().getName().endsWith(".Comment")) return c;
        c = invokeNoArg(cell, "D6");
        if (c != null && c.getClass().getName().endsWith(".Comment")) return c;
        try {
            for (Method m : cell.getClass().getMethods()) {
                if (m.getParameterTypes().length == 0
                        && m.getReturnType().getName().endsWith(".Comment")) {
                    Object res = m.invoke(cell);
                    if (res != null) return res;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "resolveCommentObject reflection failed", t);
        }
        return null;
    }

    private static boolean openCommentMenu(final View anchor, Object cell, final View.OnLongClickListener orig) {
        Object comment = resolveCommentObject(cell);
        if (comment == null) return orig != null && orig.onLongClick(anchor);

        String rawText = strOrEmpty(invokeNoArg(comment, "getText"));
        if (rawText.isEmpty() && anchor instanceof ViewGroup) {
            rawText = findFallbackBodyText(cell);
        }
        final String text = rawText;
        final Object user = invokeNoArg(comment, "getUser");
        final String authorHandle = extractAuthorHandle(comment);
        final String authorNick = user != null
                ? HerTokBadges.stripMarkers(strOrEmpty(invokeNoArg(user, "getNickname")))
                : "";
        final String avatarUrl = extractUserAvatarHdUrl(user);
        final long diggCount = extractNumber(invokeNoArg(comment, "getDiggCount"));
        long rawCreate = extractNumber(invokeNoArg(comment, "getCreateTime"));
        if (rawCreate > 100000000000L) rawCreate /= 1000L;
        final long createSec = rawCreate;

        final List<String> imageUrls = HerTokConfig.isSaveStickers() ? extractImageUrls(comment) : new ArrayList<>();
        final String stickerUrl = HerTokConfig.isSaveStickers() ? extractStickerUrl(comment) : "";

        if (text.isEmpty() && authorHandle.isEmpty() && imageUrls.isEmpty() && stickerUrl.isEmpty() && avatarUrl.isEmpty()) {
            return orig != null && orig.onLongClick(anchor);
        }

        final Context ctx = anchor.getContext();
        Activity resolvedAct = unwrapActivity(ctx);
        if (resolvedAct == null) resolvedAct = HerTokProvider.getTopActivity();
        if (resolvedAct == null || resolvedAct.isFinishing()) {
            return orig != null && orig.onLongClick(anchor);
        }
        final Activity act = resolvedAct;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        // Rich Comment Preview & Inline Translator Header Card
        float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
        LinearLayout headerCard = new LinearLayout(act);
        headerCard.setOrientation(LinearLayout.VERTICAL);
        headerCard.setPadding(Math.round(14 * d), Math.round(13 * d), Math.round(14 * d), Math.round(13 * d));
        headerCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

        LinearLayout authorRow = new LinearLayout(act);
        authorRow.setOrientation(LinearLayout.HORIZONTAL);
        authorRow.setGravity(Gravity.CENTER_VERTICAL);

        int avSz = Math.round(38 * d);
        FrameLayout avBox = new FrameLayout(act);
        float avRad = theme.isMinimal() ? 10 * d : avSz * 0.5f;
        avBox.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, theme.strokeSubtle, avRad));
        ImageView avFallback = new ImageView(act);
        avFallback.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_FRIENDS, theme.primaryAccent, !theme.isMinimal()));
        avBox.addView(avFallback, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
        ImageView avIv = new ImageView(act);
        avIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        avBox.addView(avIv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!avatarUrl.isEmpty()) {
            HerMaxSheet.loadRoundedThumbAsync(avIv, avatarUrl, Math.round(110 * d), avRad);
        }
        LinearLayout.LayoutParams avLp = new LinearLayout.LayoutParams(avSz, avSz);
        avLp.rightMargin = Math.round(11 * d);
        authorRow.addView(avBox, avLp);

        LinearLayout authorCol = new LinearLayout(act);
        authorCol.setOrientation(LinearLayout.VERTICAL);
        TextView nameTv = new TextView(act);
        String dispName = !authorNick.isEmpty()
                ? (authorHandle.isEmpty() ? authorNick : (authorNick + " · @" + authorHandle))
                : (!authorHandle.isEmpty() ? ("@" + authorHandle) : HerLang.tr("Инспектор комментария", "Comment inspector"));
        nameTv.setText(dispName);
        nameTv.setTextSize(14f);
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setTextColor(theme.textPrimary);
        authorCol.addView(nameTv);

        StringBuilder metaLine = new StringBuilder();
        if (createSec > 1000000000L) {
            metaLine.append(new SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.getDefault())
                    .format(new Date(createSec * 1000L)));
        }
        if (diggCount > 0L) {
            if (metaLine.length() > 0) metaLine.append(" · ");
            metaLine.append(diggCount).append(HerLang.tr(" лайков", " likes"));
        }
        if (!imageUrls.isEmpty()) {
            if (metaLine.length() > 0) metaLine.append(" · ");
            metaLine.append(imageUrls.size()).append(HerLang.tr(" фото", " photos"));
        }
        if (!stickerUrl.isEmpty()) {
            if (metaLine.length() > 0) metaLine.append(" · ");
            metaLine.append(HerLang.tr("Стикер", "Sticker"));
        }
        if (metaLine.length() > 0) {
            TextView metaTv = new TextView(act);
            metaTv.setText(metaLine.toString());
            metaTv.setTextSize(11.5f);
            metaTv.setTextColor(theme.textSecondary);
            authorCol.addView(metaTv);
        }
        authorRow.addView(authorCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        headerCard.addView(authorRow);

        if (!text.isEmpty()) {
            TextView bodyTv = new TextView(act);
            bodyTv.setText(text);
            bodyTv.setTextSize(13.8f);
            bodyTv.setLineSpacing(0f, 1.22f);
            bodyTv.setMaxLines(6);
            bodyTv.setEllipsize(TextUtils.TruncateAt.END);
            bodyTv.setTextColor(theme.textPrimary);
            bodyTv.setPadding(0, Math.round(10 * d), 0, Math.round(8 * d));
            headerCard.addView(bodyTv);

            // Live inline translator box + trigger pill
            final LinearLayout transBox = new LinearLayout(act);
            transBox.setOrientation(LinearLayout.VERTICAL);
            transBox.setVisibility(View.GONE);
            transBox.setPadding(Math.round(11 * d), Math.round(9 * d), Math.round(11 * d), Math.round(9 * d));
            transBox.setBackground(HerMaxShapes.squircleCard(
                    theme.primaryContainer, theme.isMinimal() ? theme.strokeSubtle : 0,
                    theme.isMinimal() ? 8 * d : 14 * d));

            final TextView transMetaTv = new TextView(act);
            transMetaTv.setTextSize(10.5f);
            transMetaTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            transMetaTv.setTextColor(theme.primaryAccent);
            transBox.addView(transMetaTv);

            final TextView transBodyTv = new TextView(act);
            transBodyTv.setTextSize(13.2f);
            transBodyTv.setLineSpacing(0f, 1.2f);
            transBodyTv.setTextColor(theme.textPrimary);
            transBodyTv.setPadding(0, Math.round(3 * d), 0, 0);
            transBox.addView(transBodyTv);

            LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            tblp.bottomMargin = Math.round(8 * d);
            headerCard.addView(transBox, tblp);

            final boolean mostlyCyr = isMostlyCyrillic(text);
            final String targetLang = mostlyCyr ? "en" : "ru";
            final String btnInitial = mostlyCyr
                    ? HerLang.tr("Перевести на English", "Translate to English")
                    : HerLang.tr("Перевести на русский", "Translate to Russian");

            LinearLayout pillBar = new LinearLayout(act);
            pillBar.setOrientation(LinearLayout.HORIZONTAL);
            pillBar.setGravity(Gravity.CENTER_VERTICAL);

            final TextView transBtn = new TextView(act);
            transBtn.setText(btnInitial);
            transBtn.setTextSize(12f);
            transBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            transBtn.setTextColor(theme.primaryAccent);
            transBtn.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
            transBtn.setBackground(HerMaxShapes.rippleSquircle(
                    theme.surfaceCard, theme.primaryContainer, theme.strokeSubtle,
                    theme.isMinimal() ? 8 * d : 999f));
            HerMotion.touch(transBtn);

            final String[] translatedHolder = {""};
            transBtn.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                if (!translatedHolder[0].isEmpty()) {
                    copyClip(act, "translation", translatedHolder[0], HerLang.tr("Перевод скопирован", "Translation copied"));
                    return;
                }
                transBtn.setText(HerLang.tr("Переводим...", "Translating..."));
                transBtn.setAlpha(0.7f);
                translateTextAsync(text, targetLang, (ok, translated, srcLang) -> {
                    if (!dlg.isShowing() || act.isFinishing()) return;
                    transBtn.setAlpha(1f);
                    if (ok && !translated.isEmpty()) {
                        translatedHolder[0] = translated;
                        String srcTag = (srcLang == null || srcLang.isEmpty())
                                ? "AUTO" : srcLang.toUpperCase(Locale.ROOT);
                        transMetaTv.setText(HerLang.tr("ПЕРЕВОД · ", "TRANSLATION · ") + srcTag + " -> " + targetLang.toUpperCase(Locale.ROOT));
                        transBodyTv.setText(translated);
                        transBox.setVisibility(View.VISIBLE);
                        transBtn.setText(HerLang.tr("Копировать перевод", "Copy translation"));
                    } else {
                        transBtn.setText(HerLang.tr("Повторить перевод", "Retry translation"));
                        HerMaxSheet.showFloatingBanner(act,
                                HerLang.tr("Не удалось перевести", "Translation failed"),
                                HerLang.tr("Проверь подключение к сети", "Check your network connection"),
                                HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                    }
                });
            });
            pillBar.addView(transBtn);
            headerCard.addView(pillBar);
        }

        LinearLayout.LayoutParams hclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hclp.bottomMargin = Math.round(10 * d);
        sheet.addView(headerCard, hclp);

        // Grouped 3-style action list
        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        List<View> rows = new ArrayList<>();
        if (HerTokConfig.isCommentCopy() && !text.isEmpty()) {
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_COPY,
                    theme.categoryBg[0], theme.categoryFg[0],
                    HerLang.tr("Копировать текст комментария", "Copy comment text"),
                    text.length() > 54 ? (text.substring(0, 54) + "...") : text,
                    () -> {
                        dlg.dismiss();
                        copyClip(act, "comment", text, HerLang.tr("Текст комментария скопирован", "Comment text copied"));
                    }));
        }
        if (HerTokConfig.isCommentCopy() && !authorHandle.isEmpty()) {
            final String h = "@" + authorHandle;
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_FRIENDS,
                    theme.categoryBg[1], theme.categoryFg[1],
                    HerLang.tr("Копировать @ник автора", "Copy author @handle"),
                    authorNick.isEmpty() ? h : (h + " · " + authorNick),
                    () -> {
                        dlg.dismiss();
                        copyClip(act, "handle", h, HerLang.tr("Скопировано: ", "Copied: ") + h);
                    }));
        }
        if (!imageUrls.isEmpty()) {
            final String slug = authorHandle.isEmpty() ? "cmt" : authorHandle;
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.categoryBg[2], theme.categoryFg[2],
                    imageUrls.size() > 1
                            ? HerLang.trFmt("Сохранить все фото (%d шт.)", "Save all photos (%d)", imageUrls.size())
                            : HerLang.tr("Сохранить фото без знака", "Save photo without watermark"),
                    HerLang.tr("Оригинальное качество без водяного знака TikTok", "Original quality without TikTok watermark"),
                    () -> {
                        dlg.dismiss();
                        for (String u : imageUrls) {
                            HerTokDownloader.downloadImageAsync(act, u, slug, null);
                        }
                    }));
        }
        if (!stickerUrl.isEmpty()) {
            final String slug = (authorHandle.isEmpty() ? "sticker" : authorHandle) + "_stk";
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.categoryBg[3], theme.categoryFg[3],
                    HerLang.tr("Сохранить стикер", "Save sticker"),
                    HerLang.tr("Скачать стикер в оригинальном формате в галерею", "Save original sticker to gallery"),
                    () -> {
                        dlg.dismiss();
                        HerTokDownloader.downloadImageAsync(act, stickerUrl, slug, null);
                    }));
        }
        if (!avatarUrl.isEmpty()) {
            final String slug = (authorHandle.isEmpty() ? "author" : authorHandle) + "_avatar";
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.categoryBg[4], theme.categoryFg[4],
                    HerLang.tr("Скачать HD аватар автора", "Save author HD avatar"),
                    HerLang.tr("Сохранить аватар профиля в высоком разрешении", "Save profile avatar in high resolution"),
                    () -> {
                        dlg.dismiss();
                        HerTokDownloader.downloadImageAsync(act, avatarUrl, slug, null);
                    }));
        }
        if (orig != null) {
            rows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_TUNE,
                    theme.categoryBg[5], theme.categoryFg[5],
                    HerLang.tr("Стандартное меню TikTok", "Default TikTok menu"),
                    HerLang.tr("Ответить видео, пожаловаться, в избранное и др.", "Reply with video, report, favorite, etc."),
                    () -> {
                        dlg.dismiss();
                        orig.onLongClick(anchor);
                    }));
        }

        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            int pos = rows.size() == 1
                    ? HerMaxShapes.POS_SINGLE
                    : (i == 0 ? HerMaxShapes.POS_TOP : (i == rows.size() - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
            if (theme.isIosGlass() || theme.isMinimal()) {
                row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, theme.isMinimal() ? 44f : 54f));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
            list.addView(row, rlp);
        }

        sv.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.44f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (rows.size() > 4) svLp.height = maxH;
        svLp.bottomMargin = Math.round(10 * d);
        sheet.addView(sv, svLp);

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        sheet.addView(closeBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
        return true;
    }

    private interface TranslateCallback {
        void onResult(boolean ok, String translated, String detectedLang);
    }

    private static boolean isMostlyCyrillic(String s) {
        if (s == null || s.isEmpty()) return false;
        int cyr = 0;
        int lat = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if ((c >= 0x0400 && c <= 0x04FF)) cyr++;
            else if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) lat++;
        }
        return cyr > 0 && cyr >= lat;
    }

    private static void translateTextAsync(final String source, final String targetLang, final TranslateCallback cb) {
        TRANS_EXEC.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String q = URLEncoder.encode(source.length() > 900 ? source.substring(0, 900) : source, "UTF-8");
                String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl="
                        + targetLang + "&dt=t&q=" + q;
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)");
                if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) {
                    MAIN.post(() -> cb.onResult(false, "", ""));
                    return;
                }
                byte[] bytes;
                try (InputStream in = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream(4096)) {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    bytes = bos.toByteArray();
                }
                String json = new String(bytes, StandardCharsets.UTF_8);
                JSONArray root = new JSONArray(json);
                JSONArray sentences = root.optJSONArray(0);
                StringBuilder out = new StringBuilder();
                if (sentences != null) {
                    for (int i = 0; i < sentences.length(); i++) {
                        JSONArray seg = sentences.optJSONArray(i);
                        if (seg != null) {
                            String part = seg.optString(0, "");
                            if (!part.isEmpty()) out.append(part);
                        }
                    }
                }
                final String detected = root.optString(2, "");
                final String finalStr = out.toString().trim();
                MAIN.post(() -> cb.onResult(!finalStr.isEmpty(), finalStr, detected));
            } catch (Throwable ignored) {
                MAIN.post(() -> cb.onResult(false, "", ""));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String extractUserAvatarHdUrl(Object user) {
        if (user == null) return "";
        for (String getter : new String[]{"getAvatarLarger", "getAvatar300", "getAvatarMedium", "getAvatarThumb"}) {
            Object um = invokeNoArg(user, getter);
            if (um instanceof UrlModel) {
                String u = HerTokDownloader.firstUrl((UrlModel) um);
                if (!u.isEmpty()) return u;
            }
        }
        return "";
    }

    private static long extractNumber(Object v) {
        if (v instanceof Number) return ((Number) v).longValue();
        return 0L;
    }

    private static String findFallbackBodyText(Object cell) {
        for (String fn : new String[]{"LLJLLL", "LLJLIL", "LLLJL"}) {
            try {
                Field f = findField(cell.getClass(), fn);
                Object obj = f != null ? f.get(cell) : null;
                if (obj instanceof TextView) {
                    CharSequence cs = ((TextView) obj).getText();
                    String s = cs != null ? cs.toString().trim() : "";
                    if (!s.isEmpty()) return s;
                }
            } catch (Throwable t) {
                HerLog.w("HerTokComments", "findFallbackBodyText failed", t);
            }
        }
        return "";
    }

    private static String extractAuthorHandle(Object comment) {
        Object user = invokeNoArg(comment, "getUser");
        if (user == null) return "";
        String uid = strOrEmpty(invokeNoArg(user, "getUniqueId"));
        if (!uid.isEmpty()) return uid;
        return strOrEmpty(invokeNoArg(user, "getNickname"));
    }

    private static List<String> extractImageUrls(Object comment) {
        List<String> out = new ArrayList<>();
        Object listObj = invokeNoArg(comment, "getImageList");
        if (!(listObj instanceof List<?>)) return out;
        for (Object item : (List<?>) listObj) {
            if (item == null) continue;
            Object origin = invokeNoArg(item, "getOriginUrl");
            if (origin == null) origin = invokeNoArg(item, "getCropUrl");
            if (origin instanceof UrlModel) {
                cleanCommentImageUrl((UrlModel) origin);
                String u = HerTokDownloader.firstUrl((UrlModel) origin);
                if (!u.isEmpty()) out.add(u);
            }
        }
        return out;
    }

    private static String extractStickerUrl(Object comment) {
        Object sticker = invokeNoArg(comment, "getStickerStruct");
        if (sticker == null) return "";
        String u = firstUrlFromStickerHolder(sticker, "animatedUrl");
        if (!u.isEmpty()) return u;
        return firstUrlFromStickerHolder(sticker, "staticUrl");
    }

    private static String firstUrlFromStickerHolder(Object sticker, String fieldName) {
        try {
            Field f = findField(sticker.getClass(), fieldName);
            Object holder = f != null ? f.get(sticker) : null;
            if (holder == null) return "";
            for (String resField : new String[]{"highResolutionUrl", "midResolutionUrl", "lowResolutionUrl"}) {
                Field rf = findField(holder.getClass(), resField);
                Object um = rf != null ? rf.get(holder) : null;
                if (um instanceof UrlModel) {
                    String u = HerTokDownloader.firstUrl((UrlModel) um);
                    if (!u.isEmpty()) return u;
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "firstUrlFromStickerHolder failed", t);
        }
        return "";
    }

    private static void copyClip(Context ctx, String label, String text, String toast) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                HerMaxSheet.showFloatingBanner(ctx, toast, text.length() > 48 ? (text.substring(0, 48) + "...") : text,
                        HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
            }
        } catch (Throwable t) {
            HerLog.w("HerTokComments", "copyClip failed", t);
        }
    }

    private static Activity unwrapActivity(Context ctx) {
        Context cur = ctx;
        int guard = 0;
        while (cur instanceof ContextWrapper && guard++ < 8) {
            if (cur instanceof Activity) return (Activity) cur;
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return cur instanceof Activity ? (Activity) cur : null;
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static Object invokeNoArg(Object target, String name) {
        try {
            Method m = target.getClass().getMethod(name);
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String strOrEmpty(Object obj) {
        return obj == null ? "" : String.valueOf(obj).trim();
    }
}
