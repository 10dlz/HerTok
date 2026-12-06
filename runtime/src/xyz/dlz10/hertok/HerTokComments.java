/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.WeakHashMap;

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
            } catch (Throwable ignored) {
                try {
                    urls.clear();
                    urls.addAll(cleanUrls);
                } catch (Throwable ignored2) {
                }
            }
        } catch (Throwable ignored) {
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
                if (!boundUid.isEmpty() && itemView instanceof ViewGroup) {
                    bindAuthorBadgeInCommentView(cell, (ViewGroup) itemView, boundUid, boundHandle, boundNick);
                }
            }
            // Attach long-click menu directly on comment body (LLJLLL) WITHOUT enabling
            // setTextIsSelectable(true), which breaks "show more", Selection handles, and scrolling.
            Field bodyField = findField(cell.getClass(), "LLJLLL");
            Object bodyObj = bodyField != null ? bodyField.get(cell) : null;
            if (bodyObj instanceof View) {
                attachBodyLongClick((View) bodyObj, itemView, cell);
            }
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        if (HerTokConfig.isCommentCopy() || HerTokConfig.isSaveStickers()) {
            bodyView.setLongClickable(true);
        }
        if (bodyView.getTag(TAG_BODY_HOOKED) == null) {
            bodyView.setTag(TAG_BODY_HOOKED, Boolean.TRUE);
            bodyView.setOnLongClickListener(v -> {
                if (!HerTokConfig.isCommentCopy() && !HerTokConfig.isSaveStickers()) {
                    return false;
                }
                Object cRef = v.getTag(TAG_BODY_CELL);
                Object boundCell = cRef instanceof WeakReference ? ((WeakReference<?>) cRef).get() : null;
                Object ivObj = v.getTag(TAG_BODY_ITEM_VIEW);
                View anchor = ivObj instanceof View ? (View) ivObj : v;
                Object origObj = anchor.getTag(TAG_ORIG_LONG_CLICK);
                View.OnLongClickListener orig = origObj instanceof View.OnLongClickListener
                        ? (View.OnLongClickListener) origObj
                        : null;
                if (boundCell == null) {
                    return orig != null && orig.onLongClick(anchor);
                }
                return openCommentMenu(anchor, boundCell, orig);
            });
        }
    }

    public static void attachCommentLongClick(View view, View.OnLongClickListener orig) {
        if (view == null) return;
        view.setTag(TAG_ORIG_LONG_CLICK, orig);
        view.setOnLongClickListener(v -> {
            if (!HerTokConfig.isCommentCopy() && !HerTokConfig.isSaveStickers()) {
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
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static boolean openCommentMenu(View anchor, Object cell, View.OnLongClickListener orig) {
        Object comment = resolveCommentObject(cell);
        if (comment == null) return orig != null && orig.onLongClick(anchor);

        String text = strOrEmpty(invokeNoArg(comment, "getText"));
        if (text.isEmpty() && anchor instanceof ViewGroup) {
            text = findFallbackBodyText(cell);
        }
        String authorHandle = extractAuthorHandle(comment);
        List<String> imageUrls = HerTokConfig.isSaveStickers() ? extractImageUrls(comment) : new ArrayList<>();
        String stickerUrl = HerTokConfig.isSaveStickers() ? extractStickerUrl(comment) : "";

        final List<String> labels = new ArrayList<>();
        final List<String> subtitles = new ArrayList<>();
        final List<Runnable> actions = new ArrayList<>();
        Context ctx = anchor.getContext();

        if (HerTokConfig.isCommentCopy() && !text.isEmpty()) {
            final String copyBody = text;
            labels.add("Копировать текст");
            subtitles.add(copyBody.length() > 48 ? copyBody.substring(0, 48) + "…" : copyBody);
            actions.add(() -> copyClip(ctx, "comment", copyBody, "Текст комментария скопирован"));
        }
        if (HerTokConfig.isCommentCopy() && !authorHandle.isEmpty()) {
            final String h = "@" + authorHandle;
            labels.add("Копировать автора");
            subtitles.add(h);
            actions.add(() -> copyClip(ctx, "handle", h, "Скопировано: " + h));
        }
        if (!imageUrls.isEmpty()) {
            final String slug = authorHandle.isEmpty() ? "cmt" : authorHandle;
            labels.add(imageUrls.size() > 1 ? "Сохранить все фото (" + imageUrls.size() + ")" : "Сохранить фото");
            subtitles.add("Оригинальное качество без сжатия");
            actions.add(() -> {
                for (String u : imageUrls) {
                    HerTokDownloader.downloadImageAsync(ctx, u, slug, null);
                }
            });
        }
        if (!stickerUrl.isEmpty()) {
            final String slug = (authorHandle.isEmpty() ? "sticker" : authorHandle) + "_stk";
            labels.add("Сохранить стикер");
            subtitles.add("Скачать в галерею");
            actions.add(() -> HerTokDownloader.downloadImageAsync(ctx, stickerUrl, slug, null));
        }
        if (labels.isEmpty()) {
            return orig != null && orig.onLongClick(anchor);
        }
        if (orig != null) {
            labels.add("Стандартное меню TikTok");
            subtitles.add("Ответить, пожаловаться и др.");
            actions.add(() -> orig.onLongClick(anchor));
        }

        Activity act = unwrapActivity(ctx);
        Context dialogCtx = act != null ? act : ctx;
        try {
            HerMaxSheet.showOptionSheet(
                    dialogCtx,
                    "Комментарий",
                    authorHandle.isEmpty() ? null : ("@" + authorHandle),
                    labels.toArray(new String[0]),
                    subtitles.toArray(new String[0]),
                    -1,
                    which -> {
                        if (which >= 0 && which < actions.size()) actions.get(which).run();
                    });
            return true;
        } catch (Throwable ignored) {
            return orig != null && orig.onLongClick(anchor);
        }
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
            } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static void copyClip(Context ctx, String label, String text, String toast) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, text));
                Toast.makeText(ctx, toast, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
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
