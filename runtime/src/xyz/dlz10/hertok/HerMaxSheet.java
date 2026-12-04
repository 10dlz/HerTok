/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.Locale;

/**
 * Reusable Material You 3 Modal Bottom Sheets and Tonal Dialogs.
 * Ensures full-width window sizing after setContentView on all Android OEMs.
 */
public final class HerMaxSheet {
    private HerMaxSheet() {}

    public static Dialog createDialog(Activity act, boolean bottomSheet) {
        Dialog dlg = new Dialog(act);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dlg.setCanceledOnTouchOutside(true);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(0.58f);
        }
        return dlg;
    }

    public static void present(Dialog dlg, View content, boolean bottomSheet) {
        dlg.setContentView(content);
        Window w = dlg.getWindow();
        if (w != null) {
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(bottomSheet ? Gravity.BOTTOM : Gravity.CENTER);
        }
        dlg.show();
    }

    public static LinearLayout makeSheetSurface(Activity act, HerTokTheme theme, boolean bottomSheet) {
        LinearLayout container = new LinearLayout(act);
        container.setOrientation(LinearLayout.VERTICAL);
        float d = act.getResources().getDisplayMetrics().density;
        int padH = Math.round(18 * d);
        if (bottomSheet) {
            container.setPadding(padH, Math.round(12 * d), padH, Math.round(22 * d));
            container.setBackground(HerMaxShapes.topRoundedSheet(
                    theme.surfaceCard, theme.strokeSubtle, Math.round(26 * d)));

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
            container.setBackground(HerMaxShapes.squircleCard(
                    theme.surfaceCard, theme.strokeSubtle, Math.round(24 * d)));
        }
        return container;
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
        row.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, 16 * d));

        FrameLayout emblem = new FrameLayout(act);
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(iconBg, theme.strokeSubtle, false));
        ImageView iv = new ImageView(act);
        iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, iconFg));
        emblem.addView(iv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
        int eSz = Math.round(40 * d);
        row.addView(emblem, new LinearLayout.LayoutParams(eSz, eSz));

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
        chev.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHEVRON, theme.textSecondary));
        row.addView(chev, new LinearLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d)));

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
        float btnRadius = 999f;
        if (style == 1) {
            btn.setTextColor(theme.onPrimaryAccent);
            btn.setBackground(HerMaxShapes.rippleSquircle(theme.primaryAccent, theme.secondarySoft, 0, btnRadius));
        } else if (style == 2) {
            btn.setTextColor(theme.textPrimary);
            btn.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceElevated, theme.primaryContainer, 0, btnRadius));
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
            LinearLayout row = new LinearLayout(act);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(14 * d), Math.round(11 * d), Math.round(14 * d), Math.round(11 * d));
            row.setBackground(HerMaxShapes.rippleSquircle(
                    sel ? theme.primaryContainer : theme.surfaceElevated,
                    theme.primaryContainer, 0, 16 * d));

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView tTv = new TextView(act);
            tTv.setText(itemTitles[i]);
            tTv.setTextSize(14f);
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
                chk.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_CHECK, theme.primaryAccent));
                row.addView(chk, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Math.round(7 * d);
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

        TextView closeBtn = makePillBtn(act, theme, "Закрыть", 0, v -> dlg.dismiss());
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
        et.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.primaryAccent, 16 * d));
        if (et.getText().length() > 0) et.setSelection(et.getText().length());
        return et;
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
        addHeader(sheet, theme, "Время авто-отправки", "Выбери точный час и минуту запуска огоньков");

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
        final String[] pLabels = {"09:00 Утро", "13:00 День", "19:00 Вечер", "21:00 Топ", "23:30 Ночь"};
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
        TextView cancelBtn = makePillBtn(act, theme, "Отмена", 2, v -> dlg.dismiss());
        TextView saveBtn = makePillBtn(act, theme, "Сохранить время", 1, v -> {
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
