/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.util.List;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerMaxSwitch;
import xyz.dlz10.hertok.HerTokTheme;
import xyz.dlz10.hertok.HerVectorIcons;
import xyz.dlz10.hertok.api.HerSettingSpec;

/**
 * Automatically builds themed Material You / Liquid Glass settings sheets for any HerModule
 * from its describeSettings() schema, or delegates to onOpenCustomSettings().
 */
public final class HerPluginUiHelper {
    private HerPluginUiHelper() {}

    public static void openPluginSettings(
            final Activity act,
            final HerPluginManager.LoadedPlugin lp,
            final Runnable onStateChanged) {
        if (act == null || act.isFinishing() || lp == null) return;
        HerTokTheme theme = HerTokTheme.resolve(act);

        // Delegate to custom settings dialog if module provides one
        if (lp.isRunning() && lp.instance != null) {
            try {
                if (lp.instance.onOpenCustomSettings(act)) return;
            } catch (Throwable t) {
                lp.tripFault("onOpenCustomSettings", t);
            }
        }

        List<HerSettingSpec> specs = (lp.instance != null) ? lp.instance.describeSettings() : null;
        float d = act.getResources().getDisplayMetrics().density;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        String sub = lp.manifest.kindBadge() + " · v" + lp.manifest.version + " · " + lp.manifest.author;
        HerMaxSheet.addHeader(sheet, theme, lp.manifest.name, sub);

        if (lp.faulted && lp.faultReason != null && !lp.faultReason.isEmpty()) {
            TextView err = new TextView(act);
            err.setText(HerLang.tr("Остановлен защитой: ", "Stopped by guard: ") + lp.faultReason);
            err.setTextColor(0xFFFF7A7A);
            err.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            err.setPadding(Math.round(14 * d), Math.round(10 * d), Math.round(14 * d), Math.round(10 * d));
            GradientDrawable eb = new GradientDrawable();
            eb.setColor(0x28FF5252);
            eb.setCornerRadius(14 * d);
            err.setBackground(eb);
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            elp.bottomMargin = Math.round(10 * d);
            sheet.addView(err, elp);
        }

        if (!lp.manifest.description.isEmpty()) {
            TextView desc = new TextView(act);
            desc.setText(lp.manifest.description);
            desc.setTextColor(theme.textSecondary);
            desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            desc.setPadding(0, 0, 0, Math.round(12 * d));
            sheet.addView(desc);
        }

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);

        final SharedPreferences prefs = act.getApplicationContext()
                .getSharedPreferences("htp_" + lp.manifest.id, Activity.MODE_PRIVATE);

        if (specs != null && !specs.isEmpty()) {
            for (final HerSettingSpec s : specs) {
                if (s.type == HerSettingSpec.TYPE_HEADER) {
                    TextView h = new TextView(act);
                    h.setText(s.title);
                    h.setTextColor(theme.primaryAccent);
                    h.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                    h.setTypeface(Typeface.DEFAULT_BOLD);
                    h.setPadding(Math.round(4 * d), Math.round(12 * d), 0, Math.round(6 * d));
                    body.addView(h);
                } else if (s.type == HerSettingSpec.TYPE_TOGGLE) {
                    body.addView(buildToggleCard(act, theme, d, s, prefs, lp));
                } else if (s.type == HerSettingSpec.TYPE_SLIDER) {
                    body.addView(buildSliderCard(act, theme, d, s, prefs, lp));
                } else if (s.type == HerSettingSpec.TYPE_CHOICE) {
                    body.addView(buildChoiceCard(act, theme, d, s, prefs, lp));
                } else if (s.type == HerSettingSpec.TYPE_TEXT) {
                    body.addView(buildTextCard(act, theme, d, s, prefs, lp));
                } else if (s.type == HerSettingSpec.TYPE_ACTION) {
                    LinearLayout row = HerMaxSheet.buildActionRow(
                            act, theme, HerVectorIcons.ICON_BOLT,
                            theme.primaryContainer, theme.onPrimaryContainer,
                            s.title, s.subtitle, () -> {
                                if (s.action != null) {
                                    try { s.action.run(); } catch (Throwable t) { lp.tripFault("action:" + s.key, t); }
                                }
                            });
                    body.addView(row);
                }
            }
        } else {
            TextView empty = new TextView(act);
            empty.setText(lp.enabled
                    ? HerLang.tr("У этого модуля нет дополнительных параметров — он работает автоматически.", "This module has no extra settings — it works automatically.")
                    : HerLang.tr("Включите модуль, чтобы активировать его параметры и функции.", "Enable this module to access its settings and features."));
            empty.setTextColor(theme.textSecondary);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            empty.setPadding(Math.round(4 * d), Math.round(6 * d), Math.round(4 * d), Math.round(12 * d));
            body.addView(empty);
        }

        scroll.addView(body);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sheet.addView(scroll, slp);

        // Footer actions (edit script / uninstall / close)
        LinearLayout foot = new LinearLayout(act);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END);
        foot.setPadding(0, Math.round(12 * d), 0, 0);

        if (lp.manifest.kind == HerPluginManifest.KIND_SCRIPT) {
            TextView editBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Код .htjs", "Edit .htjs"), 1, v -> {
                dlg.dismiss();
                HerPluginEditorActivity.launch(act, lp.manifest.id);
            });
            LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            elp.rightMargin = Math.round(8 * d);
            foot.addView(editBtn, elp);
        }

        if (lp.manifest.kind != HerPluginManifest.KIND_BUILTIN) {
            TextView delBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Удалить", "Uninstall"), 1, v -> {
                HerPluginManager.uninstall(lp.manifest.id);
                Toast.makeText(act, HerLang.tr("Плагин удалён", "Plugin uninstalled"), Toast.LENGTH_SHORT).show();
                dlg.dismiss();
                if (onStateChanged != null) onStateChanged.run();
            });
            delBtn.setTextColor(0xFFFF7A7A);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            dlp.rightMargin = Math.round(8 * d);
            foot.addView(delBtn, dlp);
        }

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Готово", "Done"), 0, v -> dlg.dismiss());
        foot.addView(closeBtn);
        sheet.addView(foot);

        HerMaxSheet.present(dlg, sheet, true);
    }

    private static LinearLayout makeCard(Activity act, HerTokTheme theme, float d) {
        LinearLayout card = new LinearLayout(act);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.surfaceElevated);
        bg.setCornerRadius(16 * d);
        bg.setStroke(Math.max(1, Math.round(0.8f * d)), theme.strokeSubtle);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(8 * d);
        card.setLayoutParams(lp);
        return card;
    }

    private static View buildToggleCard(
            Activity act, HerTokTheme theme, float d,
            final HerSettingSpec s, final SharedPreferences prefs, final HerPluginManager.LoadedPlugin lp) {
        LinearLayout card = makeCard(act, theme, d);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(act);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(act);
        t.setText(s.title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);
        if (!s.subtitle.isEmpty()) {
            TextView sub = new TextView(act);
            sub.setText(s.subtitle);
            sub.setTextColor(theme.textSecondary);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            texts.addView(sub);
        }
        card.addView(texts, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final HerMaxSwitch sw = new HerMaxSwitch(act, theme, prefs.getBoolean(s.key, s.defaultBool));
        sw.setOnToggleListener(checked -> {
            prefs.edit().putBoolean(s.key, checked).apply();
            HerPluginBus.notifySettingChanged(lp.instance, s.key);
        });
        card.setOnClickListener(v -> sw.toggle());
        card.addView(sw);
        return card;
    }

    private static View buildSliderCard(
            Activity act, HerTokTheme theme, float d,
            final HerSettingSpec s, final SharedPreferences prefs, final HerPluginManager.LoadedPlugin lp) {
        LinearLayout card = makeCard(act, theme, d);
        int cur = prefs.getInt(s.key, s.defaultInt);

        LinearLayout top = new LinearLayout(act);
        top.setOrientation(LinearLayout.HORIZONTAL);
        TextView t = new TextView(act);
        t.setText(s.title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        final TextView valTv = new TextView(act);
        valTv.setText(cur + s.unit);
        valTv.setTextColor(theme.primaryAccent);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        valTv.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(valTv);
        card.addView(top);

        if (!s.subtitle.isEmpty()) {
            TextView sub = new TextView(act);
            sub.setText(s.subtitle);
            sub.setTextColor(theme.textSecondary);
            sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            sub.setPadding(0, Math.round(2 * d), 0, Math.round(6 * d));
            card.addView(sub);
        }

        SeekBar sb = new SeekBar(act);
        int steps = Math.max(1, (s.maxInt - s.minInt) / s.stepInt);
        sb.setMax(steps);
        sb.setProgress(Math.max(0, Math.min(steps, (cur - s.minInt) / s.stepInt)));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = s.minInt + progress * s.stepInt;
                valTv.setText(v + s.unit);
                if (fromUser) {
                    prefs.edit().putInt(s.key, v).apply();
                    HerPluginBus.notifySettingChanged(lp.instance, s.key);
                }
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        card.addView(sb);
        return card;
    }

    private static View buildChoiceCard(
            final Activity act, final HerTokTheme theme, float d,
            final HerSettingSpec s, final SharedPreferences prefs, final HerPluginManager.LoadedPlugin lp) {
        LinearLayout card = makeCard(act, theme, d);
        String cur = prefs.getString(s.key, s.defaultString);
        int idx = 0;
        for (int i = 0; i < s.choiceValues.length; i++) {
            if (s.choiceValues[i].equals(cur)) { idx = i; break; }
        }
        final int[] curIdx = new int[]{idx};
        final TextView t = new TextView(act);
        t.setText(s.title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);

        final TextView sub = new TextView(act);
        String lbl = (idx < s.choiceLabels.length) ? s.choiceLabels[idx] : cur;
        sub.setText(HerLang.tr("Выбрано: ", "Selected: ") + lbl);
        sub.setTextColor(theme.primaryAccent);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        sub.setPadding(0, Math.round(3 * d), 0, 0);
        card.addView(sub);

        card.setOnClickListener(v -> HerMaxSheet.showOptionSheet(
                act, s.title, s.subtitle, s.choiceLabels, null, curIdx[0], picked -> {
                    curIdx[0] = picked;
                    String val = s.choiceValues[picked];
                    prefs.edit().putString(s.key, val).apply();
                    sub.setText(HerLang.tr("Выбрано: ", "Selected: ") + s.choiceLabels[picked]);
                    HerPluginBus.notifySettingChanged(lp.instance, s.key);
                }));
        return card;
    }

    private static View buildTextCard(
            final Activity act, final HerTokTheme theme, float d,
            final HerSettingSpec s, final SharedPreferences prefs, final HerPluginManager.LoadedPlugin lp) {
        LinearLayout card = makeCard(act, theme, d);
        TextView t = new TextView(act);
        t.setText(s.title);
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t);

        final EditText input = HerMaxSheet.makeMaterialInput(act, theme, s.subtitle, prefs.getString(s.key, s.defaultString));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = Math.round(6 * d);
        card.addView(input, ilp);

        TextView save = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Применить", "Apply"), 1, v -> {
            prefs.edit().putString(s.key, input.getText().toString().trim()).apply();
            HerPluginBus.notifySettingChanged(lp.instance, s.key);
            Toast.makeText(act, HerLang.tr("Сохранено", "Saved"), Toast.LENGTH_SHORT).show();
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Math.round(8 * d);
        card.addView(save, slp);
        return card;
    }
}
