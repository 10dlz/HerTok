/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import xyz.dlz10.hertok.HerAppIcons;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerMaxShapes;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerMaxSwitch;
import xyz.dlz10.hertok.HerTokConfig;
import xyz.dlz10.hertok.HerTokGhost;
import xyz.dlz10.hertok.HerTokTheme;
import xyz.dlz10.hertok.HerVectorIcons;

/**
 * Modular Studio UI builders for HerTok v3.2.1:
 * - HerPlugins Hub (Installed / Built-in / Catalog / Logs + File & URL import + Script Editor)
 * - 8 Approved App Icon Varieties Picker
 * - Custom .htui Style Packs Carousel & Export
 * - Deleted DM Archive Viewer (Grey + Trash vector icon)
 */
public final class HerPluginsHubView {
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static int sActiveSubTab = 0; // 0=Builtin, 1=Installed, 2=Catalog, 3=Log

    public interface HostActions {
        void pickPluginFile();
        void refreshStudio();
    }

    private HerPluginsHubView() {}

    public static void buildPluginsPage(
            final Context ctx,
            final Activity act,
            final HerTokTheme theme,
            final LinearLayout container,
            final HostActions hostActions) {
        HerPluginManager.boot(ctx);
        final float d = ctx.getResources().getDisplayMetrics().density;

        // Hero status card
        LinearLayout hero = makeCard(ctx, theme, d, theme.isIosGlass() ? 22f : 20f);
        TextView hTitle = new TextView(ctx);
        hTitle.setText("HerPlugins Platform · API v1");
        hTitle.setTextColor(theme.textPrimary);
        hTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
        hTitle.setTypeface(Typeface.DEFAULT_BOLD);
        hero.addView(hTitle);

        int active = HerPluginManager.activeCount();
        int total = HerPluginManager.listAll().size();
        TextView hSub = new TextView(ctx);
        hSub.setText(HerLang.tr("Активно модулей: ", "Active modules: ") + active
                + HerLang.tr(" из ", " of ") + total
                + HerLang.tr(" · Поддержка .htp (DEX), .htjs и .htui", " · Supports .htp (DEX), .htjs scripts & .htui"));
        hSub.setTextColor(theme.textSecondary);
        hSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        hSub.setPadding(0, Math.round(4 * d), 0, Math.round(12 * d));
        hero.addView(hSub);

        // Action row: Install file | By URL | New Script
        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView bFile = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Из файла", "From file"), 0, v -> {
            if (hostActions != null) hostActions.pickPluginFile();
        });
        TextView bUrl = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("По ссылке", "By URL"), 1, v -> showUrlImportDialog(act, theme, hostActions));
        TextView bNew = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("+ Скрипт", "+ Script"), 1, v -> HerPluginEditorActivity.launch(ctx, null));

        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        blp1.rightMargin = Math.round(6 * d);
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        blp2.rightMargin = Math.round(6 * d);
        LinearLayout.LayoutParams blp3 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bFile.setGravity(Gravity.CENTER);
        bUrl.setGravity(Gravity.CENTER);
        bNew.setGravity(Gravity.CENTER);
        btnRow.addView(bFile, blp1);
        btnRow.addView(bUrl, blp2);
        btnRow.addView(bNew, blp3);
        hero.addView(btnRow);
        container.addView(hero);

        // Sub-tabs bar
        final LinearLayout contentHost = new LinearLayout(ctx);
        contentHost.setOrientation(LinearLayout.VERTICAL);

        final LinearLayout tabBar = new LinearLayout(ctx);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tblp.bottomMargin = Math.round(10 * d);
        container.addView(tabBar, tblp);
        container.addView(contentHost);

        final String[] tabLabels = {
                HerLang.tr("Встроенные", "Built-in"),
                HerLang.tr("Мои", "Installed"),
                HerLang.tr("Каталог", "Catalog"),
                HerLang.tr("Журнал", "Logs")
        };
        final Runnable[] renderTabs = new Runnable[1];
        renderTabs[0] = () -> {
            tabBar.removeAllViews();
            for (int i = 0; i < tabLabels.length; i++) {
                final int idx = i;
                boolean sel = (sActiveSubTab == idx);
                TextView tv = HerMaxSheet.makePillBtn(ctx, theme, tabLabels[i], sel ? 0 : 1, v -> {
                    sActiveSubTab = idx;
                    renderTabs[0].run();
                });
                tv.setGravity(Gravity.CENTER);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (i < tabLabels.length - 1) tlp.rightMargin = Math.round(5 * d);
                tabBar.addView(tv, tlp);
            }
            contentHost.removeAllViews();
            if (sActiveSubTab == 0) {
                renderPluginList(ctx, act, theme, d, contentHost, HerPluginManager.listByKind(true), hostActions, true);
            } else if (sActiveSubTab == 1) {
                renderPluginList(ctx, act, theme, d, contentHost, HerPluginManager.listByKind(false), hostActions, false);
            } else if (sActiveSubTab == 2) {
                renderCatalogTab(ctx, act, theme, d, contentHost, hostActions);
            } else {
                renderLogTab(ctx, theme, d, contentHost);
            }
        };
        renderTabs[0].run();
    }

    private static void renderPluginList(
            final Context ctx,
            final Activity act,
            final HerTokTheme theme,
            final float d,
            final LinearLayout host,
            final List<HerPluginManager.LoadedPlugin> list,
            final HostActions hostActions,
            final boolean isBuiltin) {
        if (list.isEmpty()) {
            LinearLayout empty = makeCard(ctx, theme, d, 18f);
            TextView t = new TextView(ctx);
            t.setText(isBuiltin
                    ? HerLang.tr("Встроенные модули не найдены", "No built-in modules found")
                    : HerLang.tr("Сторонние плагины ещё не установлены", "No external plugins installed yet"));
            t.setTextColor(theme.textPrimary);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            empty.addView(t);
            TextView s = new TextView(ctx);
            s.setText(HerLang.tr(
                    "Нажмите «Из файла», чтобы поставить .htp / .htjs, или «+ Скрипт», чтобы написать свой модуль прямо на телефоне.",
                    "Tap \"From file\" to install .htp / .htjs, or \"+ Script\" to write your own module on device."));
            s.setTextColor(theme.textSecondary);
            s.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            s.setPadding(0, Math.round(4 * d), 0, 0);
            empty.addView(s);
            host.addView(empty);
            return;
        }

        for (final HerPluginManager.LoadedPlugin lp : list) {
            LinearLayout card = makeCard(ctx, theme, d, theme.isIosGlass() ? 20f : 18f);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);

            // Icon well
            int icoSz = Math.round(40 * d);
            FrameLayout icoBox = new FrameLayout(ctx);
            GradientDrawable ibg = new GradientDrawable();
            ibg.setColor(lp.faulted ? 0x33FF5252 : theme.primaryContainer);
            ibg.setCornerRadius(12 * d);
            icoBox.setBackground(ibg);

            ImageView iv = new ImageView(ctx);
            if (lp.icon != null && !lp.icon.isRecycled()) {
                iv.setImageBitmap(lp.icon);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            } else {
                int glyph = pickCategoryGlyph(lp.manifest.category);
                iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        glyph, lp.faulted ? 0xFFFF6B6B : theme.onPrimaryContainer, !theme.isMinimal()));
                int pad = Math.round(9 * d);
                iv.setPadding(pad, pad, pad, pad);
            }
            icoBox.addView(iv, new FrameLayout.LayoutParams(icoSz, icoSz));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(icoSz, icoSz);
            ilp.rightMargin = Math.round(12 * d);
            card.addView(icoBox, ilp);

            // Info column
            LinearLayout info = new LinearLayout(ctx);
            info.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(ctx);
            title.setText(lp.manifest.name);
            title.setTextColor(theme.textPrimary);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            info.addView(title);

            String statusText = lp.faulted
                    ? HerLang.tr("Ошибка (изолирован)", "Faulted (isolated)")
                    : (lp.enabled ? HerLang.tr("Активен", "Active") : HerLang.tr("Выключен", "Disabled"));
            TextView meta = new TextView(ctx);
            meta.setText(lp.manifest.kindBadge() + " · v" + lp.manifest.version + " · " + statusText);
            meta.setTextColor(lp.faulted ? 0xFFFF6B6B : (lp.enabled ? theme.primaryAccent : theme.textSecondary));
            meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            info.addView(meta);

            if (!lp.manifest.description.isEmpty()) {
                TextView desc = new TextView(ctx);
                desc.setText(lp.manifest.description);
                desc.setTextColor(theme.textSecondary);
                desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
                desc.setMaxLines(2);
                desc.setPadding(0, Math.round(3 * d), 0, 0);
                info.addView(desc);
            }
            card.addView(info, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            final HerMaxSwitch sw = new HerMaxSwitch(ctx, theme, lp.enabled);
            sw.setOnToggleListener(checked -> {
                if (checked && lp.manifest.kind == HerPluginManifest.KIND_DEX) {
                    Activity a = act != null ? act : HerMaxSheet.unwrapActivity(ctx);
                    if (a != null && !a.isFinishing()) {
                        sw.setChecked(false, false);
                        HerMaxSheet.showMessageDialog(
                                a, theme,
                                HerLang.trFmt("Включить DEX-плагин «%s»?", "Enable DEX plugin \"%s\"?", lp.manifest.name),
                                HerLang.tr(
                                        "Модуль .htp выполняет сторонний DEX-код внутри процесса TikTok и получает те же права, что и приложение (включая доступ к сессии аккаунта, перепискам и сети).\n\nВключайте только доверенные плагины.",
                                        "This .htp module runs third-party DEX code inside the TikTok process with full app permissions (including account session, DMs and network).\n\nEnable trusted plugins only."),
                                HerLang.tr("Включить", "Enable"),
                                () -> {
                                    HerPluginManager.setEnabled(lp.manifest.id, true);
                                    String st = lp.faulted
                                            ? HerLang.tr("Ошибка запуска (см. Журнал)", "Launch error (see Logs)")
                                            : (HerLang.tr("Включён: ", "Enabled: ") + lp.manifest.name);
                                    Toast.makeText(ctx, st, Toast.LENGTH_SHORT).show();
                                    if (hostActions != null) hostActions.refreshStudio();
                                },
                                HerLang.tr("Отмена", "Cancel"),
                                null);
                        return;
                    }
                }
                HerPluginManager.setEnabled(lp.manifest.id, checked);
                String st = lp.faulted
                        ? HerLang.tr("Ошибка запуска (см. Журнал)", "Launch error (see Logs)")
                        : (checked
                                ? (HerLang.tr("Включён: ", "Enabled: ") + lp.manifest.name)
                                : (HerLang.tr("Выключен: ", "Disabled: ") + lp.manifest.name));
                Toast.makeText(ctx, st, Toast.LENGTH_SHORT).show();
                if (hostActions != null) hostActions.refreshStudio();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = Math.round(8 * d);
            card.addView(sw, slp);

            card.setOnClickListener(v -> {
                Activity a = act != null ? act : HerMaxSheet.unwrapActivity(ctx);
                if (a != null) {
                    HerPluginUiHelper.openPluginSettings(a, lp, () -> {
                        if (hostActions != null) hostActions.refreshStudio();
                    });
                }
            });
            host.addView(card);
        }
    }

    private static void renderCatalogTab(
            final Context ctx,
            final Activity act,
            final HerTokTheme theme,
            final float d,
            final LinearLayout host,
            final HostActions hostActions) {
        LinearLayout topCard = makeCard(ctx, theme, d, 18f);
        TextView t = new TextView(ctx);
        t.setText(HerLang.tr("Реестр плагинов HerStore", "HerStore Plugin Registry"));
        t.setTextColor(theme.textPrimary);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        topCard.addView(t);

        final TextView urlTv = new TextView(ctx);
        urlTv.setText(HerPluginCatalog.getCatalogUrl());
        urlTv.setTextColor(theme.textSecondary);
        urlTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        urlTv.setPadding(0, Math.round(3 * d), 0, Math.round(8 * d));
        topCard.addView(urlTv);

        TextView changeUrl = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Сменить URL реестра", "Change registry URL"), 1, v -> {
            if (act == null) return;
            EditText input = HerMaxSheet.makeMaterialInput(act, theme, "https://.../plugins.json", HerPluginCatalog.getCatalogUrl());
            HerMaxSheet.showCenterCard(act, theme, HerLang.tr("URL каталога плагинов", "Plugin catalog URL"), input,
                    HerLang.tr("Сохранить", "Save"), vv -> {
                        HerTokConfig.setPluginCatalogUrl(input.getText().toString().trim());
                        if (hostActions != null) hostActions.refreshStudio();
                    }, HerLang.tr("Сбросить", "Reset"), vv -> {
                        HerTokConfig.setPluginCatalogUrl("");
                        if (hostActions != null) hostActions.refreshStudio();
                    }, null, null);
        });
        topCard.addView(changeUrl);
        host.addView(topCard);

        final TextView loading = new TextView(ctx);
        loading.setText(HerLang.tr("Загружаю каталог плагинов...", "Loading plugin catalog..."));
        loading.setTextColor(theme.textSecondary);
        loading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        loading.setPadding(Math.round(8 * d), Math.round(10 * d), Math.round(8 * d), Math.round(10 * d));
        host.addView(loading);

        HerPluginCatalog.fetchAsync((items, err) -> MAIN.post(() -> {
            host.removeView(loading);
            if (err != null || items == null || items.isEmpty()) {
                LinearLayout empty = makeCard(ctx, theme, d, 18f);
                TextView et = new TextView(ctx);
                et.setText(err != null ? err : HerLang.tr("Каталог пока пуст", "Catalog is empty"));
                et.setTextColor(theme.textSecondary);
                et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                empty.addView(et);
                host.addView(empty);
                return;
            }
            for (final HerPluginCatalog.CatalogItem item : items) {
                LinearLayout card = makeCard(ctx, theme, d, 18f);
                TextView name = new TextView(ctx);
                name.setText(item.name + " · v" + item.version);
                name.setTextColor(theme.textPrimary);
                name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                name.setTypeface(Typeface.DEFAULT_BOLD);
                card.addView(name);

                TextView sub = new TextView(ctx);
                sub.setText(item.author + " · ." + item.format + (item.description.isEmpty() ? "" : ("\n" + item.description)));
                sub.setTextColor(theme.textSecondary);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                sub.setPadding(0, Math.round(3 * d), 0, Math.round(8 * d));
                card.addView(sub);

                TextView dlBtn = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Установить", "Install"), 0, v -> {
                    Runnable runCatalogInstall = () -> {
                        Toast.makeText(ctx, HerLang.tr("Скачиваю ", "Downloading ") + item.name + "...", Toast.LENGTH_SHORT).show();
                        HerPluginManager.runOnPool("cat_install", () -> {
                            byte[] bytes = HerPluginCatalog.httpGetBytes(item.downloadUrl, 18 * 1024 * 1024);
                            MAIN.post(() -> {
                                try {
                                    String msg = HerPluginManager.installAutoBytes(ctx, bytes, "." + item.format);
                                    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show();
                                    if (hostActions != null) hostActions.refreshStudio();
                                } catch (Throwable ex) {
                                    xyz.dlz10.hertok.HerLog.w("PluginsHub", "Catalog install failed", ex);
                                    Toast.makeText(ctx, HerLang.tr("Ошибка: ", "Error: ") + ex.getMessage(), Toast.LENGTH_LONG).show();
                                }
                            });
                        });
                    };
                    if ("htp".equalsIgnoreCase(item.format)) {
                        Activity a = act != null ? act : HerMaxSheet.unwrapActivity(ctx);
                        if (a != null && !a.isFinishing()) {
                            HerMaxSheet.showMessageDialog(
                                    a, theme,
                                    HerLang.tr("Установить DEX-плагин (.htp)?", "Install DEX plugin (.htp)?"),
                                    HerLang.trFmt(
                                            "Плагин «%s» (%s) содержит исполняемый DEX-код с правами процесса TikTok.\n\nПосле загрузки он будет добавлен выключенным.",
                                            "Plugin \"%s\" (%s) contains executable DEX code running with TikTok process permissions.\n\nAfter download it will be added disabled.",
                                            item.name, item.author),
                                    HerLang.tr("Скачать", "Download"), runCatalogInstall,
                                    HerLang.tr("Отмена", "Cancel"), null);
                            return;
                        }
                    }
                    runCatalogInstall.run();
                });
                card.addView(dlBtn);
                host.addView(card);
            }
        }));
    }

    private static void renderLogTab(final Context ctx, final HerTokTheme theme, final float d, final LinearLayout host) {
        LinearLayout actions = new LinearLayout(ctx);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        alp.bottomMargin = Math.round(8 * d);

        TextView copyBtn = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Скопировать журнал", "Copy logs"), 1, v -> {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("HerTokPluginLog", HerPluginLog.exportPlainText()));
                Toast.makeText(ctx, HerLang.tr("Журнал скопирован", "Logs copied"), Toast.LENGTH_SHORT).show();
            }
        });
        TextView clearBtn = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Очистить", "Clear"), 1, v -> {
            HerPluginLog.clear();
            host.removeAllViews();
            renderLogTab(ctx, theme, d, host);
        });
        LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c1.rightMargin = Math.round(6 * d);
        copyBtn.setGravity(Gravity.CENTER);
        clearBtn.setGravity(Gravity.CENTER);
        actions.addView(copyBtn, c1);
        actions.addView(clearBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        host.addView(actions, alp);

        LinearLayout box = makeCard(ctx, theme, d, 16f);
        List<HerPluginLog.Entry> entries = HerPluginLog.snapshot();
        StringBuilder sb = new StringBuilder();
        if (entries.isEmpty()) {
            sb.append(HerLang.tr("Журнал плагинов пуст.", "Plugin log is empty."));
        } else {
            for (int i = 0; i < entries.size() && i < 60; i++) {
                sb.append(entries.get(i).formatLine()).append('\n');
            }
        }
        String sysDiag = xyz.dlz10.hertok.HerLog.exportText();
        if (!HerLang.tr("Ошибок не зафиксировано.", "No errors recorded.").equals(sysDiag)) {
            sb.append("\n--- ").append(HerLang.tr("Системный журнал HerTok", "HerTok System Log")).append(" ---\n").append(sysDiag);
        }
        TextView logTv = new TextView(ctx);
        logTv.setText(sb.toString().trim());
        logTv.setTypeface(Typeface.MONOSPACE);
        logTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        logTv.setTextColor(theme.textSecondary);
        box.addView(logTv);
        host.addView(box);
    }

    private static void showUrlImportDialog(final Activity act, final HerTokTheme theme, final HostActions hostActions) {
        if (act == null || act.isFinishing()) return;
        final EditText input = HerMaxSheet.makeMaterialInput(
                act, theme, "https://.../plugin.htp (.htjs / .htui)", "");
        HerMaxSheet.showCenterCard(
                act, theme, HerLang.tr("Установить по ссылке", "Install by URL"), input,
                HerLang.tr("Скачать и установить", "Download & Install"), v -> {
                    final String url = input.getText().toString().trim();
                    if (!url.startsWith("http")) {
                        Toast.makeText(act, HerLang.tr("Введите корректный URL (http/https)", "Enter a valid URL (http/https)"), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    Toast.makeText(act, HerLang.tr("Загружаю файл...", "Downloading file..."), Toast.LENGTH_SHORT).show();
                    HerPluginManager.runOnPool("url_import", () -> {
                        byte[] data = HerPluginCatalog.httpGetBytes(url, 18 * 1024 * 1024);
                        MAIN.post(() -> {
                            try {
                                String msg = HerPluginManager.installAutoBytes(act, data, url);
                                Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
                                if (hostActions != null) hostActions.refreshStudio();
                            } catch (Throwable t) {
                                Toast.makeText(act, HerLang.tr("Ошибка: ", "Error: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        });
                    });
                },
                HerLang.tr("Отмена", "Cancel"), null, null, null);
    }

    // ---- Approved 8 App Icon Varieties Picker Card ----

    public static View buildAppIconVarietiesCard(
            final Context ctx, final HerTokTheme theme, final Runnable onPicked) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout card = makeCard(ctx, theme, d, theme.isIosGlass() ? 22f : 20f);

        TextView head = new TextView(ctx);
        head.setText(HerLang.tr("Иконка приложения (8 вариаций)", "App Icon (8 styles)"));
        head.setTextColor(theme.textPrimary);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(head);

        TextView sub = new TextView(ctx);
        sub.setText(HerLang.tr("Нажмите на вариант, чтобы установить адаптивную иконку на рабочий стол и применить в Studio",
                "Tap any icon style to pin adaptive launcher shortcut and Studio accent"));
        sub.setTextColor(theme.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setPadding(0, Math.round(3 * d), 0, Math.round(12 * d));
        card.addView(sub);

        String activeId = HerTokConfig.getAppIconVariant();
        for (int row = 0; row < 2; row++) {
            LinearLayout r = new LinearLayout(ctx);
            r.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (row == 0) rlp.bottomMargin = Math.round(10 * d);
            for (int col = 0; col < 4; col++) {
                int idx = row * 4 + col;
                if (idx >= HerAppIcons.VARIANTS.length) break;
                final HerAppIcons.Variant v = HerAppIcons.VARIANTS[idx];
                boolean selected = v.id.equals(activeId);

                LinearLayout cell = new LinearLayout(ctx);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                cell.setPadding(Math.round(4 * d), Math.round(6 * d), Math.round(4 * d), Math.round(6 * d));
                if (selected) {
                    GradientDrawable sbg = new GradientDrawable();
                    sbg.setColor((theme.primaryAccent & 0x00FFFFFF) | 0x24000000);
                    sbg.setCornerRadius(14 * d);
                    sbg.setStroke(Math.max(2, Math.round(1.5f * d)), theme.primaryAccent);
                    cell.setBackground(sbg);
                }

                int imgSz = Math.round(52 * d);
                ImageView iv = new ImageView(ctx);
                Bitmap bmp = HerAppIcons.loadPreview(ctx, v.id);
                if (bmp != null) {
                    iv.setImageBitmap(bmp);
                    iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                } else {
                    GradientDrawable ph = new GradientDrawable();
                    ph.setColor(v.accentSwatch);
                    ph.setCornerRadius(14 * d);
                    iv.setBackground(ph);
                }
                HerMaxSheet.clipRoundedOutline(iv, 13 * d);
                cell.addView(iv, new LinearLayout.LayoutParams(imgSz, imgSz));

                TextView lbl = new TextView(ctx);
                lbl.setText(v.title.split(" ")[0]);
                lbl.setTextColor(selected ? theme.primaryAccent : theme.textSecondary);
                lbl.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                lbl.setTypeface(selected ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                lbl.setGravity(Gravity.CENTER);
                lbl.setSingleLine(true);
                lbl.setPadding(0, Math.round(4 * d), 0, 0);
                cell.addView(lbl);

                cell.setOnClickListener(view -> {
                    HerAppIcons.pinLauncherIcon(ctx, v.id);
                    if (onPicked != null) onPicked.run();
                });

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (col < 3) clp.rightMargin = Math.round(4 * d);
                r.addView(cell, clp);
            }
            card.addView(r, rlp);
        }
        return card;
    }

    // ---- Custom .htui Style Packs Card ----

    public static View buildStylePacksCard(
            final Context ctx, final HerTokTheme theme, final HostActions hostActions) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        LinearLayout card = makeCard(ctx, theme, d, theme.isIosGlass() ? 22f : 20f);

        TextView head = new TextView(ctx);
        head.setText(HerLang.tr("Свои стили интерфейса (.htui)", "Custom style packs (.htui)"));
        head.setTextColor(theme.textPrimary);
        head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(head);

        TextView sub = new TextView(ctx);
        sub.setText(HerLang.tr("Безопасные JSON-профили стекла, скруглений и анимаций без исполняемого кода",
                "Safe JSON presets for glass optics, corners and animations (no executable code)"));
        sub.setTextColor(theme.textSecondary);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        sub.setPadding(0, Math.round(3 * d), 0, Math.round(10 * d));
        card.addView(sub);

        List<HerStylePackManager.StylePack> installed = HerStylePackManager.listInstalled(ctx);
        String activeId = HerTokConfig.getActiveStylePackId();
        for (final HerStylePackManager.StylePack pack : installed) {
            boolean sel = pack.id.equals(activeId);
            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
            GradientDrawable rbg = new GradientDrawable();
            rbg.setColor(sel ? theme.primaryContainer : theme.surfaceElevated);
            rbg.setCornerRadius(14 * d);
            row.setBackground(rbg);

            TextView name = new TextView(ctx);
            name.setText(pack.name + " (" + pack.base + ") · " + pack.author);
            name.setTextColor(sel ? theme.onPrimaryContainer : theme.textPrimary);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            name.setTypeface(sel ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            row.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            row.setOnClickListener(v -> {
                HerStylePackManager.applyPack(ctx, sel ? null : pack);
                Toast.makeText(ctx,
                        sel ? HerLang.tr("Пользовательский стиль отключён", "Custom style disabled")
                                : (HerLang.tr("Применён стиль: ", "Style applied: ") + pack.name),
                        Toast.LENGTH_SHORT).show();
                if (hostActions != null) hostActions.refreshStudio();
            });
            row.setOnLongClickListener(v -> {
                HerStylePackManager.remove(ctx, pack.id);
                Toast.makeText(ctx, HerLang.trFmt("Стиль «%s» удалён", "Style \"%s\" removed", pack.name), Toast.LENGTH_SHORT).show();
                if (hostActions != null) hostActions.refreshStudio();
                return true;
            });
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = Math.round(6 * d);
            card.addView(row, rlp);
        }

        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView imp = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Установить .htui", "Install .htui"), 0, v -> {
            if (hostActions != null) hostActions.pickPluginFile();
        });
        TextView exp = HerMaxSheet.makePillBtn(ctx, theme, HerLang.tr("Экспорт в файл", "Export to file"), 1, v -> {
            try {
                String json = HerStylePackManager.exportCurrentAsHtuiJson("HerTok Style");
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "HerTok/Styles");
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, "hertok_style_" + (System.currentTimeMillis() % 10000) + ".htui");
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(json.getBytes(StandardCharsets.UTF_8));
                }
                Toast.makeText(ctx, HerLang.tr("Экспортировано: Downloads/HerTok/Styles/", "Exported: Downloads/HerTok/Styles/") + out.getName(), Toast.LENGTH_LONG).show();
            } catch (Throwable t) {
                Toast.makeText(ctx, HerLang.tr("Ошибка экспорта: ", "Export error: ") + t.getMessage(), Toast.LENGTH_SHORT).show();
            }
        });
        imp.setGravity(Gravity.CENTER);
        exp.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        l1.rightMargin = Math.round(6 * d);
        btns.addView(imp, l1);
        btns.addView(exp, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(btns);
        return card;
    }

    // ---- Deleted DM Archive Sheet (Grey + Trash icon visual preview) ----

    public static void showDeletedMessagesArchiveSheet(final Activity act, final HerTokTheme theme) {
        if (act == null || act.isFinishing()) return;
        final float d = act.getResources().getDisplayMetrics().density;
        List<HerTokGhost.RecalledItem> items = HerTokGhost.getRecalledArchive();

        android.app.Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme,
                HerLang.trFmt("Отменённые сообщения (%d)", "Unsent messages (%d)", items.size()),
                HerLang.tr("Стиль и иконка корзинки в чате + локальная копия", "Styled with trash icon in DMs and local archive"));

        if (items.isEmpty()) {
            TextView emp = new TextView(act);
            emp.setText(HerLang.tr(
                    "Архив пуст. Когда кто-то нажмёт «Отменить отправку» при включённой Анти-отмене, сообщение сохранится здесь и останется в чате со значком корзинки.",
                    "Archive is empty. When someone unsends a DM with Anti-Unsend on, the message is saved here and stays in chat with a trash icon."));
            emp.setTextColor(theme.textSecondary);
            emp.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            emp.setPadding(0, Math.round(6 * d), 0, Math.round(14 * d));
            sheet.addView(emp);
        } else {
            android.widget.ScrollView sv = new android.widget.ScrollView(act);
            LinearLayout list = new LinearLayout(act);
            list.setOrientation(LinearLayout.VERTICAL);
            java.text.SimpleDateFormat fmt = new java.text.SimpleDateFormat("dd.MM HH:mm", java.util.Locale.getDefault());
            for (int i = 0; i < items.size() && i < 40; i++) {
                final HerTokGhost.RecalledItem it = items.get(i);
                LinearLayout row = makeCard(act, theme, d, 14f);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                ImageView trash = new ImageView(act);
                trash.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_TRASH, 0xFF9A9AA6, false));
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d));
                tlp.rightMargin = Math.round(10 * d);
                row.addView(trash, tlp);

                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView who = new TextView(act);
                who.setText(it.sender + " · " + fmt.format(new java.util.Date(it.savedAtMs)));
                who.setTextColor(theme.textSecondary);
                who.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                col.addView(who);

                TextView msg = new TextView(act);
                msg.setText(it.preview);
                msg.setTextColor(0xFF9A9AA6);
                msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
                msg.setPadding(0, Math.round(2 * d), 0, 0);
                col.addView(msg);

                row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                row.setOnClickListener(v -> {
                    ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("DeletedDM", it.preview));
                        Toast.makeText(act, HerLang.tr("Текст сообщения скопирован", "Message text copied"), Toast.LENGTH_SHORT).show();
                    }
                });
                list.addView(row);
            }
            sv.addView(list);
            sheet.addView(sv, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, Math.round(340 * d)));
        }

        LinearLayout foot = new LinearLayout(act);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.END);
        foot.setPadding(0, Math.round(10 * d), 0, 0);
        if (!items.isEmpty()) {
            TextView clr = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Очистить", "Clear"), 1, v -> {
                HerTokGhost.clearRecalledArchive();
                Toast.makeText(act, HerLang.tr("Архив очищен", "Archive cleared"), Toast.LENGTH_SHORT).show();
                dlg.dismiss();
            });
            clr.setTextColor(0xFFFF7A7A);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = Math.round(8 * d);
            foot.addView(clr, clp);
        }
        foot.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 0, v -> dlg.dismiss()));
        sheet.addView(foot);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static int pickCategoryGlyph(String cat) {
        if ("privacy".equalsIgnoreCase(cat)) return HerVectorIcons.ICON_SHIELD;
        if ("media".equalsIgnoreCase(cat)) return HerVectorIcons.ICON_DOWNLOAD;
        if ("visual".equalsIgnoreCase(cat)) return HerVectorIcons.ICON_SPARK;
        if ("script".equalsIgnoreCase(cat)) return HerVectorIcons.ICON_EDIT;
        return HerVectorIcons.ICON_CODE;
    }

    private static LinearLayout makeCard(Context ctx, HerTokTheme theme, float d, float radiusDp) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(theme.surfaceCard);
        bg.setCornerRadius(radiusDp * d);
        if (!theme.isMaterialYou() || Color.alpha(theme.strokeSubtle) > 0) {
            bg.setStroke(Math.max(1, Math.round(0.8f * d)), theme.strokeSubtle);
        }
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(10 * d);
        card.setLayoutParams(lp);
        return card;
    }
}
