/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Reusable 3-Style (Material You 3 / iOS 26 Liquid Glass / Minimal) Modal Bottom Sheets,
 * Tonal Dialogs, Live Floating Progress Banners, and Async Memory-Cached Rounded Thumbnails.
 */
public final class HerMaxSheet {
    private static final String TAG_FLOATING_BANNER = "hertok_floating_banner";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService THUMB_EXEC = Executors.newFixedThreadPool(2);
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(16 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
            return value == null ? 1 : Math.max(1, value.getByteCount() / 1024);
        }
    };

    private HerMaxSheet() {}

    public static Dialog createDialog(Activity act, boolean bottomSheet) {
        Dialog dlg = new Dialog(act);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            boolean glassModal = HerTokConfig.isGlassSheetsEnabled() && HerTokConfig.isLiquidGlassActive();
            w.setDimAmount(glassModal
                    ? (HerGlassEngine.isFullShaderGlassSupported() ? 0.36f : 0.44f)
                    : 0.58f);
        }
        return dlg;
    }

    public static void present(Dialog dlg, View content, boolean bottomSheet) {
        if (bottomSheet && content != null && android.os.Build.VERSION.SDK_INT >= 20) {
            final int origL = content.getPaddingLeft();
            final int origT = content.getPaddingTop();
            final int origR = content.getPaddingRight();
            final int origB = content.getPaddingBottom();
            content.setOnApplyWindowInsetsListener((v, insets) -> {
                int navB = insets.getSystemWindowInsetBottom();
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    try {
                        navB = Math.max(navB, insets.getInsets(android.view.WindowInsets.Type.navigationBars()
                                | android.view.WindowInsets.Type.ime()).bottom);
                    } catch (Throwable t) {
                        HerLog.w("HerMaxSheet", "getInsets failed", t);
                    }
                }
                v.setPadding(origL, origT, origR, origB + Math.max(0, navB));
                return insets;
            });
        }
        dlg.setContentView(content);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(bottomSheet ? Gravity.BOTTOM : Gravity.CENTER);
            if (bottomSheet && android.os.Build.VERSION.SDK_INT >= 21) {
                try {
                    w.setNavigationBarColor(Color.TRANSPARENT);
                } catch (Throwable t) {
                    HerLog.w("HerMaxSheet", "setNavigationBarColor failed", t);
                }
            }
        }
        dlg.show();
    }

    public static LinearLayout makeSheetSurface(Activity act, HerTokTheme theme, boolean bottomSheet) {
        LinearLayout container = new LinearLayout(act);
        container.setOrientation(LinearLayout.VERTICAL);
        HerGlassEngine.markSkipAutoGlass(container);
        float d = act.getResources().getDisplayMetrics().density;
        int padH = Math.round(18 * d);
        boolean useGlassSheet = (theme.isIosGlass() || HerTokConfig.isLiquidGlassActive()) && HerTokConfig.isGlassSheetsEnabled();
        int sheetBg = useGlassSheet
                ? (theme.isDark ? 0xCE171B26 : 0xDCFFFFFF)
                : theme.surfaceCard;
        int sheetStroke = useGlassSheet
                ? (theme.isDark ? 0x3CFFFFFF : 0x28000000)
                : theme.strokeSubtle;
        float topRadDp = theme.isMinimal() ? 16f : (theme.isIosGlass() ? 28f : 26f);
        float cardRadDp = theme.isMinimal() ? 14f : (theme.isIosGlass() ? 22f : 24f);
        float topRad = Math.round(topRadDp * d);
        float cardRad = Math.round(cardRadDp * d);
        Drawable fallback = bottomSheet
                ? HerMaxShapes.topRoundedSheet(sheetBg, sheetStroke, topRad)
                : HerMaxShapes.squircleCard(sheetBg, sheetStroke, cardRad);
        if (bottomSheet) {
            container.setPadding(padH, Math.round(12 * d), padH, Math.round(22 * d));
            if (useGlassSheet) {
                container.setBackground(HerGlassEngine.createSheetGlassDrawable(
                        container, theme, topRadDp, true, fallback));
                clipTopRoundedOutline(container, topRad);
            } else {
                container.setBackground(fallback);
            }

            View handle = new View(act);
            GradientDrawable hg = new GradientDrawable();
            hg.setColor((theme.textSecondary & 0x00FFFFFF) | 0x66000000);
            hg.setCornerRadius(Math.round(3 * d));
            handle.setBackground(hg);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(Math.round(38 * d), Math.round(4 * d));
            hlp.gravity = Gravity.CENTER_HORIZONTAL;
            hlp.bottomMargin = Math.round(14 * d);
            container.addView(handle, hlp);
        } else {
            container.setPadding(padH, Math.round(20 * d), padH, Math.round(16 * d));
            if (useGlassSheet) {
                container.setBackground(HerGlassEngine.createSheetGlassDrawable(
                        container, theme, cardRadDp, false, fallback));
                clipRoundedOutline(container, cardRad);
            } else {
                container.setBackground(fallback);
            }
        }
        return container;
    }

    private static void clipTopRoundedOutline(View view, final float radiusPx) {
        if (view == null || Build.VERSION.SDK_INT < 21) return;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w > 0 && h > 0) {
                    outline.setRoundRect(0, 0, w, h + Math.round(radiusPx), radiusPx);
                }
            }
        });
        view.setClipToOutline(true);
    }

    public static void addHeader(LinearLayout parent, HerTokTheme theme, String title, String subtitle) {
        float d = parent.getContext().getResources().getDisplayMetrics().density;
        TextView tTv = new TextView(parent.getContext());
        tTv.setText(title);
        tTv.setTextSize(18.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(theme.textPrimary);
        parent.addView(tTv);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(parent.getContext());
            sTv.setText(subtitle);
            sTv.setTextSize(13f);
            sTv.setTextColor(theme.textSecondary);
            sTv.setPadding(0, Math.round(4 * d), 0, Math.round(10 * d));
            parent.addView(sTv);
        } else {
            tTv.setPadding(0, 0, 0, Math.round(10 * d));
        }
    }

    public static LinearLayout buildActionRow(
            Activity act,
            HerTokTheme theme,
            int iconType,
            int iconBg,
            int iconFg,
            String title,
            String subtitle,
            Runnable onClick) {
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Math.round(12 * d), Math.round(11 * d), Math.round(12 * d), Math.round(11 * d));
        float rowRad = theme.isMinimal() ? 10 * d : 16 * d;
        row.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, rowRad));

        if (theme.isMinimal()) {
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, iconFg, false));
            row.addView(iv, new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));
        } else if (theme.isIosGlass()) {
            FrameLayout emblem = new FrameLayout(act);
            emblem.setBackground(HerMaxShapes.iosTileDrawable(iconBg));
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, 0xFFFFFFFF, true));
            emblem.addView(iv, new FrameLayout.LayoutParams(Math.round(17 * d), Math.round(17 * d), Gravity.CENTER));
            int eSz = Math.round(30 * d);
            row.addView(emblem, new LinearLayout.LayoutParams(eSz, eSz));
        } else {
            FrameLayout emblem = new FrameLayout(act);
            emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(iconBg, 0, true));
            ImageView iv = new ImageView(act);
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, iconFg, true));
            emblem.addView(iv, new FrameLayout.LayoutParams(Math.round(19 * d), Math.round(19 * d), Gravity.CENTER));
            int eSz = Math.round(40 * d);
            row.addView(emblem, new LinearLayout.LayoutParams(eSz, eSz));
        }

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Math.round(12 * d);

        TextView tTv = new TextView(act);
        tTv.setText(title);
        tTv.setTextSize(14.5f);
        tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tTv.setTextColor(theme.textPrimary);
        col.addView(tTv);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sTv = new TextView(act);
            sTv.setText(subtitle);
            sTv.setTextSize(12f);
            sTv.setTextColor(theme.textSecondary);
            sTv.setPadding(0, Math.round(1.5f * d), 0, 0);
            col.addView(sTv);
        }
        row.addView(col, clp);

        ImageView chev = new ImageView(act);
        int chevSz = Math.round((theme.isIosGlass() ? 13 : 16) * d);
        chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary, false));
        row.addView(chev, new LinearLayout.LayoutParams(chevSz, chevSz));

        HerMotion.touch(row);
        row.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (onClick != null) onClick.run();
        });
        return row;
    }

    public static TextView makePillBtn(Context act, HerTokTheme theme, String label, int style, View.OnClickListener click) {
        float d = act.getResources().getDisplayMetrics().density;
        TextView btn = new TextView(act);
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(13.5f);
        btn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        btn.setPadding(Math.round(18 * d), Math.round(12 * d), Math.round(18 * d), Math.round(12 * d));
        float btnRadius = theme.isMinimal() ? 10 * d : 999f;
        if (style == 1) {
            btn.setTextColor(theme.onPrimaryAccent);
            btn.setBackground(HerMaxShapes.rippleSquircle(theme.primaryAccent, theme.secondarySoft, 0, btnRadius));
        } else if (style == 2) {
            btn.setTextColor(theme.textPrimary);
            if (theme.isIosGlass()) {
                int fill = theme.isDark ? 0x36FFFFFF : 0x72FFFFFF;
                Drawable glass = HerMaxShapes.iosGlassCorners(
                        fill, theme.strokeSubtle, theme.isDark, d,
                        btnRadius, btnRadius, btnRadius, btnRadius);
                Drawable mask = HerMaxShapes.rounded(0xFFFFFFFF, 0, 0f, btnRadius);
                btn.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(theme.ripple), glass, mask));
            } else {
                btn.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, btnRadius));
            }
        } else {
            btn.setTextColor(theme.onPrimaryContainer);
            btn.setBackground(HerMaxShapes.rippleSquircle(theme.primaryContainer, theme.secondarySoft, 0, btnRadius));
        }
        HerMotion.touch(btn);
        btn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (click != null) click.onClick(v);
        });
        return btn;
    }

    public static Dialog showCenterCard(
            Activity act,
            HerTokTheme theme,
            String title,
            View bodyView,
            String primaryLabel,
            View.OnClickListener onPrimary,
            String secondaryLabel,
            View.OnClickListener onSecondary,
            String neutralLabel,
            View.OnClickListener onNeutral) {
        float d = act.getResources().getDisplayMetrics().density;
        Dialog dlg = createDialog(act, false);
        FrameLayout outer = new FrameLayout(act);
        HerGlassEngine.markSkipAutoGlass(outer);
        outer.setPadding(Math.round(20 * d), Math.round(16 * d), Math.round(20 * d), Math.round(16 * d));

        LinearLayout card = makeSheetSurface(act, theme, false);
        if (title != null && !title.isEmpty()) {
            addHeader(card, theme, title, "");
        }
        if (bodyView != null) {
            card.addView(bodyView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        actions.setPadding(0, Math.round(16 * d), 0, 0);

        if (neutralLabel != null) {
            TextView nb = makePillBtn(act, theme, neutralLabel, 2, v -> {
                dlg.dismiss();
                if (onNeutral != null) onNeutral.onClick(v);
            });
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.rightMargin = Math.round(8 * d);
            actions.addView(nb, nlp);
        }
        if (secondaryLabel != null) {
            TextView sb = makePillBtn(act, theme, secondaryLabel, 0, v -> {
                dlg.dismiss();
                if (onSecondary != null) onSecondary.onClick(v);
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.rightMargin = Math.round(8 * d);
            actions.addView(sb, slp);
        }
        if (primaryLabel != null) {
            TextView pb = makePillBtn(act, theme, primaryLabel, 1, v -> {
                if (onPrimary != null) onPrimary.onClick(v);
                dlg.dismiss();
            });
            actions.addView(pb);
        }
        card.addView(actions);
        outer.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        HerMotion.popIn(card, outer);
        present(dlg, outer, false);
        return dlg;
    }

    public static Dialog showMessageDialog(
            Activity act,
            HerTokTheme theme,
            String title,
            String message,
            String primaryLabel,
            Runnable onPrimary,
            String secondaryLabel,
            Runnable onSecondary) {
        TextView tv = new TextView(act);
        tv.setText(message);
        tv.setTextSize(14f);
        tv.setLineSpacing(0f, 1.25f);
        tv.setTextColor(theme.textSecondary);
        return showCenterCard(
                act, theme, title, tv,
                primaryLabel, onPrimary == null ? null : v -> onPrimary.run(),
                secondaryLabel, onSecondary == null ? null : v -> onSecondary.run(),
                null, null);
    }

    public static Dialog showOptionSheet(
            Context ctx,
            String title,
            String subtitle,
            String[] itemTitles,
            String[] itemSubs,
            int activeIdx,
            OnPickListener onPick) {
        Activity act = null;
        Context c = ctx;
        while (c instanceof android.content.ContextWrapper) {
            if (c instanceof Activity) {
                act = (Activity) c;
                break;
            }
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        if (act == null) act = HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing()) return null;
        return showBottomListSheet(act, HerTokTheme.resolve(act), title, subtitle, null,
                itemTitles, itemSubs, activeIdx, onPick);
    }

    public static Dialog showBottomListSheet(
            Activity act,
            HerTokTheme theme,
            String title,
            String subtitle,
            View customTop,
            String[] itemTitles,
            String[] itemSubs,
            int activeIdx,
            OnPickListener onPick) {
        float d = act.getResources().getDisplayMetrics().density;
        Dialog dlg = createDialog(act, true);
        LinearLayout sheet = makeSheetSurface(act, theme, true);
        addHeader(sheet, theme, title, subtitle);
        if (customTop != null) {
            LinearLayout.LayoutParams ctlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ctlp.bottomMargin = Math.round(10 * d);
            sheet.addView(customTop, ctlp);
        }

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < itemTitles.length; i++) {
            final int idx = i;
            boolean sel = (i == activeIdx);
            int pos = itemTitles.length == 1
                    ? HerMaxShapes.POS_SINGLE
                    : (i == 0 ? HerMaxShapes.POS_TOP : (i == itemTitles.length - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(15 * d), Math.round(12 * d), Math.round(15 * d), Math.round(12 * d));
            if (theme.isIosGlass() || theme.isMinimal()) {
                row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, 15f));
            } else {
                row.setBackground(HerMaxShapes.rippleSquircle(
                        sel ? theme.primaryContainer : theme.surfaceElevated,
                        theme.primaryContainer, 0, 16 * d));
            }

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView tTv = new TextView(act);
            tTv.setText(itemTitles[i]);
            tTv.setTextSize(14.5f);
            tTv.setTypeface(Typeface.create("sans-serif-medium", sel ? Typeface.BOLD : Typeface.NORMAL));
            tTv.setTextColor(sel ? theme.primaryAccent : theme.textPrimary);
            col.addView(tTv);
            if (itemSubs != null && i < itemSubs.length && itemSubs[i] != null && !itemSubs[i].isEmpty()) {
                TextView sTv = new TextView(act);
                sTv.setText(itemSubs[i]);
                sTv.setTextSize(12f);
                sTv.setTextColor(theme.textSecondary);
                col.addView(sTv);
            }
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (sel) {
                ImageView chk = new ImageView(act);
                chk.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHECK, theme.primaryAccent, false));
                row.addView(chk, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
            HerMotion.touch(row);
            row.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                dlg.dismiss();
                if (onPick != null) onPick.onPick(idx);
            });
            list.addView(row, rlp);
        }
        sv.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.56f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.bottomMargin = Math.round(10 * d);
        if (itemTitles.length > 7) svLp.height = maxH;
        sheet.addView(sv, svLp);

        TextView closeBtn = makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 0, v -> dlg.dismiss());
        sheet.addView(closeBtn, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        HerMotion.rise(sheet);
        present(dlg, sheet, true);
        return dlg;
    }

    public static EditText makeMaterialInput(Activity act, HerTokTheme theme, String hint, String initial) {
        float d = act.getResources().getDisplayMetrics().density;
        EditText et = new EditText(act);
        et.setHint(hint);
        et.setText(initial == null ? "" : initial);
        et.setTextColor(theme.textPrimary);
        et.setHintTextColor(theme.textSecondary);
        et.setTextSize(14.5f);
        et.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
        if (theme.isIosGlass()) {
            int iosFieldBg = theme.isDark ? 0xFF2C2C2E : 0xFFE5E5EA;
            et.setBackground(HerMaxShapes.squircleCard(iosFieldBg, 0, 12 * d));
        } else if (theme.isMinimal()) {
            et.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 10 * d));
        } else {
            et.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.primaryAccent, 16 * d));
        }
        if (et.getText().length() > 0) et.setSelection(et.getText().length());
        return et;
    }

    public static Activity unwrapActivity(Context ctx) {
        Context c = ctx;
        int guard = 0;
        while (c instanceof ContextWrapper && guard++ < 14) {
            if (c instanceof Activity) return (Activity) c;
            c = ((ContextWrapper) c).getBaseContext();
        }
        return c instanceof Activity ? (Activity) c : HerTokProvider.getTopActivity();
    }

    /**
     * Clip any ImageView or container to smooth rounded corners via hardware outline provider.
     */
    public static void clipRoundedOutline(View view, final float radiusPx) {
        if (view == null || Build.VERSION.SDK_INT < 21) return;
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                int w = v.getWidth();
                int h = v.getHeight();
                if (w > 0 && h > 0) {
                    outline.setRoundRect(0, 0, w, h, radiusPx);
                }
            }
        });
        view.setClipToOutline(true);
    }

    /**
     * Async memory-cached thumbnail loader for video covers, slideshows, and user avatars.
     */
    public static void loadRoundedThumbAsync(final ImageView target, final String url, final int maxDimPx, final float cornerRadiusPx) {
        if (target == null) return;
        clipRoundedOutline(target, cornerRadiusPx);
        if (url == null || url.isEmpty() || !url.startsWith("http")) {
            target.setTag(null);
            target.setImageBitmap(null);
            return;
        }
        final String cacheKey = url + "#" + maxDimPx;
        target.setTag(cacheKey);
        Bitmap cached = THUMB_CACHE.get(cacheKey);
        if (cached != null && !cached.isRecycled()) {
            target.setImageBitmap(cached);
            target.setAlpha(1f);
            return;
        }
        target.setImageBitmap(null);
        THUMB_EXEC.execute(() -> {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(7000);
                conn.setReadTimeout(9000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "com.zhiliaoapp.musically/480003 (Linux; U; Android 14; en)");
                conn.setRequestProperty("Referer", "https://www.tiktok.com/");
                if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return;
                byte[] raw;
                try (InputStream in = conn.getInputStream();
                     ByteArrayOutputStream bos = new ByteArrayOutputStream(32768)) {
                    byte[] buf = new byte[8192];
                    int n;
                    int total = 0;
                    while ((n = in.read(buf)) >= 0) {
                        if (n > 0) {
                            bos.write(buf, 0, n);
                            total += n;
                            if (total > 4 * 1024 * 1024) break;
                        }
                    }
                    raw = bos.toByteArray();
                }
                if (raw.length < 64) return;
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeByteArray(raw, 0, raw.length, bounds);
                int sample = 1;
                int targetDim = Math.max(96, maxDimPx);
                while ((bounds.outWidth / sample) > targetDim * 2 || (bounds.outHeight / sample) > targetDim * 2) {
                    sample *= 2;
                }
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inSampleSize = Math.max(1, sample);
                opts.inPreferredConfig = Bitmap.Config.RGB_565;
                final Bitmap decoded = BitmapFactory.decodeByteArray(raw, 0, raw.length, opts);
                if (decoded == null) return;
                THUMB_CACHE.put(cacheKey, decoded);
                MAIN.post(() -> {
                    if (cacheKey.equals(target.getTag())) {
                        target.setAlpha(0f);
                        target.setImageBitmap(decoded);
                        target.animate().alpha(1f).setDuration(160L).start();
                    }
                });
            } catch (Throwable t) {
                HerLog.w("HerMaxSheet", "loadRoundedThumbAsync failed", t);
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    /**
     * 3-Style Live Floating Status & Progress Pill (iOS 26 Dynamic Capsule / Material You Tonal Pill / Minimal Monolith).
     * Pass progressPct in 0..99 for active progress, 100 for completed state, or -1 for instant notification without bar.
     */
    public static void showFloatingBanner(
            final Context ctx,
            final String title,
            final String subtitle,
            final int iconType,
            final int progressPct) {
        MAIN.post(() -> {
            Activity act = unwrapActivity(ctx);
            if (act == null || act.isFinishing() || act.isDestroyed()) {
                if (ctx != null && (progressPct < 0 || progressPct >= 100)) {
                    String msg = (subtitle == null || subtitle.isEmpty()) ? title : (title + " · " + subtitle);
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
                }
                return;
            }
            View content = act.findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout)) {
                if (progressPct < 0 || progressPct >= 100) {
                    Toast.makeText(act, title, Toast.LENGTH_SHORT).show();
                }
                return;
            }
            FrameLayout root = (FrameLayout) content;
            HerTokTheme theme = HerTokTheme.resolve(act);
            float d = act.getResources().getDisplayMetrics().density;

            FloatingBannerHolder holder = null;
            View existing = root.findViewWithTag(TAG_FLOATING_BANNER);
            if (existing != null && existing.getTag(0x7F0B0011) instanceof FloatingBannerHolder) {
                holder = (FloatingBannerHolder) existing.getTag(0x7F0B0011);
            }
            boolean newlyCreated = (holder == null);
            if (newlyCreated) {
                holder = buildFloatingBannerView(act, theme, d);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
                lp.topMargin = Math.round(48 * d);
                lp.leftMargin = Math.round(16 * d);
                lp.rightMargin = Math.round(16 * d);
                root.addView(holder.container, lp);
                holder.container.setAlpha(0f);
                holder.container.setTranslationY(-Math.round(26 * d));
                holder.container.setScaleX(0.95f);
                holder.container.setScaleY(0.95f);
                holder.container.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(260L)
                        .setInterpolator(new OvershootInterpolator(0.95f))
                        .start();
            }
            holder.bind(theme, title, subtitle, iconType, progressPct, d);
        });
    }

    private static FloatingBannerHolder buildFloatingBannerView(Activity act, HerTokTheme theme, float d) {
        final FloatingBannerHolder h = new FloatingBannerHolder();
        LinearLayout box = new LinearLayout(act);
        box.setTag(TAG_FLOATING_BANNER);
        box.setOrientation(LinearLayout.VERTICAL);
        if (Build.VERSION.SDK_INT >= 21) {
            box.setElevation(18 * d);
        }

        LinearLayout topRow = new LinearLayout(act);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout iconWell = new FrameLayout(act);
        ImageView iconIv = new ImageView(act);
        iconWell.addView(iconIv, new FrameLayout.LayoutParams(
                Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
        int wellSz = Math.round((theme.isMinimal() ? 22 : (theme.isIosGlass() ? 30 : 34)) * d);
        topRow.addView(iconWell, new LinearLayout.LayoutParams(wellSz, wellSz));

        LinearLayout textCol = new LinearLayout(act);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tclp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tclp.leftMargin = Math.round(11 * d);
        tclp.rightMargin = Math.round(8 * d);

        TextView titleTv = new TextView(act);
        titleTv.setTextSize(13.5f);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textCol.addView(titleTv);

        TextView subTv = new TextView(act);
        subTv.setTextSize(11.5f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        textCol.addView(subTv);
        topRow.addView(textCol, tclp);

        TextView pctBadge = new TextView(act);
        pctBadge.setTextSize(11.5f);
        pctBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pctBadge.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
        topRow.addView(pctBadge, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        box.addView(topRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        BannerProgressView bar = new BannerProgressView(act);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round((theme.isMinimal() ? 2 : 3.5f) * d));
        blp.topMargin = Math.round(8 * d);
        box.addView(bar, blp);

        h.container = box;
        h.iconWell = iconWell;
        h.iconIv = iconIv;
        h.titleTv = titleTv;
        h.subTv = subTv;
        h.pctBadge = pctBadge;
        h.progressBar = bar;
        box.setTag(0x7F0B0011, h);
        box.setOnClickListener(v -> h.dismissAnimated(d));
        return h;
    }

    private static final class FloatingBannerHolder {
        LinearLayout container;
        FrameLayout iconWell;
        ImageView iconIv;
        TextView titleTv;
        TextView subTv;
        TextView pctBadge;
        BannerProgressView progressBar;
        int lastPct = -2;
        final Runnable hideTask = () -> {
            if (container != null) {
                float d = container.getResources().getDisplayMetrics().density;
                dismissAnimated(d);
            }
        };

        void bind(HerTokTheme theme, String title, String sub, int iconType, int pct, float d) {
            MAIN.removeCallbacks(hideTask);
            int padH = Math.round(14 * d);
            int padV = Math.round(11 * d);
            container.setPadding(padH, padV, padH, padV);

            boolean useGlassBanner = (theme.isIosGlass() || HerTokConfig.isLiquidGlassActive()) && HerTokConfig.isGlassSheetsEnabled();
            if (useGlassBanner) {
                int bg = theme.isDark ? 0xD4191D28 : 0xE2FFFFFF;
                int rim = theme.isDark ? 0x3EFFFFFF : 0x28000000;
                Drawable fallback = HerMaxShapes.squircleCard(bg, rim, 22 * d);
                container.setBackground(HerGlassEngine.createGlassDrawable(
                        container, false, 22f, false, false, fallback));
                clipRoundedOutline(container, 22 * d);
            } else if (theme.isIosGlass()) {
                int bg = theme.isDark ? 0xFF1C1C1E : 0xFFFFFFFF;
                int rim = theme.isDark ? 0x22FFFFFF : 0x1A000000;
                container.setBackground(HerMaxShapes.squircleCard(bg, rim, 22 * d));
            } else if (theme.isMinimal()) {
                container.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, 12 * d));
            } else {
                container.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.primaryContainer, 20 * d));
            }

            boolean done = (pct >= 100);
            int accent = done ? (theme.isIosGlass() ? 0xFF34C759 : 0xFF22C55E) : theme.primaryAccent;
            int effIcon = done ? HerMaxShapes.GlyphDrawable.ICON_CHECK : iconType;

            if (theme.isMinimal()) {
                iconWell.setBackground(null);
                iconIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(effIcon, accent, false));
            } else if (theme.isIosGlass()) {
                iconWell.setBackground(HerMaxShapes.iosTileDrawable(accent));
                iconIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(effIcon, 0xFFFFFFFF, true));
            } else {
                iconWell.setBackground(new HerMaxShapes.SoftEmblemDrawable(
                        done ? 0x2622C55E : theme.primaryContainer, 0, true));
                iconIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(effIcon, accent, true));
            }

            titleTv.setText(title == null ? "" : title);
            titleTv.setTextColor(theme.textPrimary);

            if (sub != null && !sub.isEmpty()) {
                subTv.setText(sub);
                subTv.setTextColor(theme.textSecondary);
                subTv.setVisibility(View.VISIBLE);
            } else {
                subTv.setVisibility(View.GONE);
            }

            if (pct >= 0) {
                pctBadge.setVisibility(View.VISIBLE);
                pctBadge.setText(done ? HerLang.tr("Готово", "Done") : (pct + "%"));
                pctBadge.setTextColor(accent);
                int badgeBg = (accent & 0x00FFFFFF) | (theme.isDark ? 0x29000000 : 0x1F000000);
                pctBadge.setBackground(HerMaxShapes.squircleCard(badgeBg, 0, theme.isMinimal() ? 6 * d : 999f));
                progressBar.setVisibility(View.VISIBLE);
                progressBar.update(pct / 100f, accent, (theme.textSecondary & 0x00FFFFFF) | 0x26000000);
            } else {
                pctBadge.setVisibility(View.GONE);
                progressBar.setVisibility(View.GONE);
            }

            if (done && lastPct >= 0 && lastPct < 100) {
                HerMotion.hapticTick(container);
            }
            lastPct = pct;

            long delayMs = (pct >= 0 && pct < 100) ? 10000L : 2600L;
            MAIN.postDelayed(hideTask, delayMs);
        }

        void dismissAnimated(float d) {
            MAIN.removeCallbacks(hideTask);
            if (container == null || container.getParent() == null) return;
            final View v = container;
            v.animate()
                    .alpha(0f)
                    .translationY(-Math.round(22 * d))
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .setDuration(200L)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        ViewGroup p = (ViewGroup) v.getParent();
                        if (p != null) p.removeView(v);
                    })
                    .start();
        }
    }

    public static final class BannerProgressView extends View {
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float fraction = 0f;

        public BannerProgressView(Context ctx) {
            super(ctx);
            trackPaint.setStyle(Paint.Style.FILL);
            fillPaint.setStyle(Paint.Style.FILL);
        }

        public void update(float frac, int fillColor, int trackColor) {
            this.fraction = Math.max(0f, Math.min(1f, frac));
            this.fillPaint.setColor(fillColor);
            this.trackPaint.setColor(trackColor);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float r = h * 0.5f;
            rect.set(0, 0, w, h);
            canvas.drawRoundRect(rect, r, r, trackPaint);
            float fw = Math.max(fraction > 0f ? h : 0f, w * fraction);
            if (fw > 0f) {
                rect.set(0, 0, Math.min(w, fw), h);
                canvas.drawRoundRect(rect, r, r, fillPaint);
            }
        }
    }

    public interface OnPickListener {
        void onPick(int index);
    }

    public interface OnTimePickedListener {
        void onTimePicked(int hour, int minute);
    }

    /**
     * Custom Material You 3 Expressive 24-hour Time Wheel Picker BottomSheet:
     * Live big digital readout, smooth inertial hour/minute roller wheels,
     * and one-tap quick presets (09:00, 13:00, 19:00, 21:00, 23:30).
     */
    public static Dialog showTimePickerSheet(
            Activity act,
            HerTokTheme theme,
            int initialHour,
            int initialMinute,
            OnTimePickedListener onPick) {
        if (act == null || act.isFinishing()) return null;
        float d = act.getResources().getDisplayMetrics().density;
        Dialog dlg = createDialog(act, true);
        LinearLayout sheet = makeSheetSurface(act, theme, true);
        addHeader(sheet, theme,
                HerLang.tr("Время авто-отправки", "Auto-send time"),
                HerLang.tr("Выбери точный час и минуту запуска огоньков", "Pick exact hour and minute for streaks"));

        final int[] picked = {
            Math.max(0, Math.min(23, initialHour)),
            Math.max(0, Math.min(59, initialMinute))
        };

        // Live bold digital clock display pill
        LinearLayout readoutWrap = new LinearLayout(act);
        readoutWrap.setOrientation(LinearLayout.HORIZONTAL);
        readoutWrap.setGravity(Gravity.CENTER);
        readoutWrap.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, 0, 0f, 22 * d));
        readoutWrap.setPadding(Math.round(16 * d), Math.round(12 * d), Math.round(16 * d), Math.round(12 * d));

        ImageView clockIco = new ImageView(act);
        clockIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CLOCK, theme.primaryAccent));
        LinearLayout.LayoutParams ciLp = new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d));
        ciLp.rightMargin = Math.round(10 * d);
        readoutWrap.addView(clockIco, ciLp);

        final TextView readoutTv = new TextView(act);
        readoutTv.setText(String.format(Locale.US, "%02d : %02d", picked[0], picked[1]));
        readoutTv.setTextSize(30f);
        readoutTv.setTextColor(theme.textPrimary);
        readoutTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        readoutWrap.addView(readoutTv);

        LinearLayout.LayoutParams rwLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rwLp.bottomMargin = Math.round(12 * d);
        sheet.addView(readoutWrap, rwLp);

        // Two smooth cyclic roller wheels side-by-side
        LinearLayout wheelsCard = new LinearLayout(act);
        wheelsCard.setOrientation(LinearLayout.HORIZONTAL);
        wheelsCard.setGravity(Gravity.CENTER_VERTICAL);
        wheelsCard.setBackground(HerMaxShapes.rounded(theme.surfaceElevated, 0, 0f, 24 * d));
        wheelsCard.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));

        final HerMaxShapes.TimeWheelView hourWheel = new HerMaxShapes.TimeWheelView(act, theme, 24, picked[0]);
        final HerMaxShapes.TimeWheelView minWheel = new HerMaxShapes.TimeWheelView(act, theme, 60, picked[1]);

        Runnable syncReadout = () -> readoutTv.setText(String.format(Locale.US, "%02d : %02d", picked[0], picked[1]));
        hourWheel.setOnValuePicked(v -> {
            picked[0] = v;
            syncReadout.run();
        });
        minWheel.setOnValuePicked(v -> {
            picked[1] = v;
            syncReadout.run();
        });

        int wheelH = Math.round(212 * d);
        wheelsCard.addView(hourWheel, new LinearLayout.LayoutParams(0, wheelH, 1f));

        TextView colon = new TextView(act);
        colon.setText(":");
        colon.setTextSize(28f);
        colon.setTextColor(theme.primaryAccent);
        colon.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        colon.setGravity(Gravity.CENTER);
        wheelsCard.addView(colon, new LinearLayout.LayoutParams(Math.round(26 * d), ViewGroup.LayoutParams.WRAP_CONTENT));

        wheelsCard.addView(minWheel, new LinearLayout.LayoutParams(0, wheelH, 1f));

        LinearLayout.LayoutParams wcLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wcLp.bottomMargin = Math.round(12 * d);
        sheet.addView(wheelsCard, wcLp);

        // Quick preset time pills
        HorizontalScrollView qHsv = new HorizontalScrollView(act);
        qHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout qRow = new LinearLayout(act);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        final int[][] presets = {{9, 0}, {13, 0}, {19, 0}, {21, 0}, {23, 30}};
        final String[] pLabels = {
                HerLang.tr("09:00 Утро", "09:00 Morning"),
                HerLang.tr("13:00 День", "13:00 Noon"),
                HerLang.tr("19:00 Вечер", "19:00 Evening"),
                HerLang.tr("21:00 Топ", "21:00 Prime"),
                HerLang.tr("23:30 Ночь", "23:30 Night")
        };
        for (int i = 0; i < presets.length; i++) {
            final int ph = presets[i][0];
            final int pm = presets[i][1];
            TextView chip = new TextView(act);
            chip.setText(pLabels[i]);
            chip.setTextSize(12f);
            chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            chip.setTextColor(theme.onPrimaryContainer);
            chip.setBackground(HerMaxShapes.ripplePill(theme.primaryContainer, theme.ripple, 0, 0f));
            chip.setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
            HerMotion.touch(chip);
            chip.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                picked[0] = ph;
                picked[1] = pm;
                hourWheel.setValueAnimated(ph);
                minWheel.setValueAnimated(pm);
                syncReadout.run();
            });
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = Math.round(8 * d);
            qRow.addView(chip, clp);
        }
        qHsv.addView(qRow);
        LinearLayout.LayoutParams qLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qLp.bottomMargin = Math.round(16 * d);
        sheet.addView(qHsv, qLp);

        // Action bar
        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView cancelBtn = makePillBtn(act, theme, HerLang.tr("Отмена", "Cancel"), 2, v -> dlg.dismiss());
        TextView saveBtn = makePillBtn(act, theme, HerLang.tr("Сохранить время", "Save time"), 1, v -> {
            dlg.dismiss();
            if (onPick != null) onPick.onTimePicked(picked[0], picked[1]);
        });
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cLp.rightMargin = Math.round(8 * d);
        actions.addView(cancelBtn, cLp);
        actions.addView(saveBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        sheet.addView(actions);

        HerMotion.rise(sheet);
        present(dlg, sheet, true);
        return dlg;
    }
}
