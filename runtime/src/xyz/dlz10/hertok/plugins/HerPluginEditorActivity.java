/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerTokConfig;
import xyz.dlz10.hertok.HerTokTheme;

/**
 * Full on-device editor for HerTok .htjs script plugins.
 * Allows creating, editing, validating, exporting, and hot-running script plugins right on Android.
 */
public final class HerPluginEditorActivity extends Activity {
    public static final String EXTRA_PLUGIN_ID = "hertok_edit_plugin_id";

    private EditText editor;
    private TextView statusTv;
    private HerTokTheme theme;

    public static void launch(Context ctx, String existingPluginId) {
        if (ctx == null) return;
        try {
            Intent i = new Intent(ctx, HerPluginEditorActivity.class);
            if (existingPluginId != null) i.putExtra(EXTRA_PLUGIN_ID, existingPluginId);
            if (!(ctx instanceof Activity)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HerTokConfig.init(this);
        HerPluginManager.boot(this);
        theme = HerTokTheme.resolve(this);
        applyBars();

        String editId = getIntent() != null ? getIntent().getStringExtra(EXTRA_PLUGIN_ID) : null;
        String initialSource = null;
        if (editId != null && !editId.isEmpty()) {
            HerPluginManager.LoadedPlugin lp = HerPluginManager.findById(editId);
            if (lp != null && lp.scriptSource != null) {
                initialSource = lp.scriptSource;
            }
        }
        if (initialSource == null) {
            String suffix = String.valueOf(System.currentTimeMillis() % 10000);
            initialSource = HerScriptEngine.sampleTemplate("user.script_" + suffix, HerLang.tr("Мой скрипт ", "My script ") + suffix);
        }

        float d = getResources().getDisplayMetrics().density;
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(theme.bgCanvas);
        root.setFitsSystemWindows(true);

        // Top bar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(10 * d));

        TextView backBtn = HerMaxSheet.makePillBtn(this, theme, HerLang.tr("Назад", "Back"), 1, v -> finish());
        top.addView(backBtn);

        TextView title = new TextView(this);
        title.setText(editId != null ? HerLang.tr("Редактор скрипта", "Script Editor") : HerLang.tr("Новый скрипт .htjs", "New .htjs Script"));
        title.setTextColor(theme.textPrimary);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setPadding(Math.round(12 * d), 0, Math.round(8 * d), 0);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        top.addView(title, tlp);

        TextView saveBtn = HerMaxSheet.makePillBtn(this, theme, HerLang.tr("Запустить", "Run"), 0, v -> saveAndActivate());
        top.addView(saveBtn);
        root.addView(top);

        // Template chips strip
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setPadding(Math.round(16 * d), 0, Math.round(16 * d), Math.round(8 * d));
        addTemplateChip(chips, d, HerLang.tr("Базовый", "Basic"), () -> setTemplate(HerScriptEngine.sampleTemplate("user.hello", HerLang.tr("Приветствие", "Hello"))));
        addTemplateChip(chips, d, HerLang.tr("Фильтр слов", "Word Filter"), () -> setTemplate(filterTemplate()));
        addTemplateChip(chips, d, HerLang.tr("A/B-флаги", "A/B Flags"), () -> setTemplate(flagsTemplate()));
        addTemplateChip(chips, d, HerLang.tr("Экспорт .htjs", "Export .htjs"), this::exportFile);
        addTemplateChip(chips, d, HerLang.tr("Вставить буфер", "Paste"), this::pasteClipboard);
        chipScroll.addView(chips);
        root.addView(chipScroll);

        // Status / validator bar
        statusTv = new TextView(this);
        statusTv.setText(HerLang.tr("Формат: JSON-манифест .htjs. Изменения применяются мгновенно без пересборки.", "Format: .htjs JSON manifest. Changes apply immediately without rebuild."));
        statusTv.setTextColor(theme.textSecondary);
        statusTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        statusTv.setPadding(Math.round(16 * d), Math.round(4 * d), Math.round(16 * d), Math.round(8 * d));
        root.addView(statusTv);

        // Code editor container
        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        slp.setMargins(Math.round(14 * d), 0, Math.round(14 * d), Math.round(14 * d));

        editor = new EditText(this);
        editor.setText(initialSource);
        editor.setTypeface(Typeface.MONOSPACE);
        editor.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        editor.setTextColor(theme.textPrimary);
        editor.setHintTextColor(theme.textSecondary);
        editor.setGravity(Gravity.TOP | Gravity.START);
        editor.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setPadding(Math.round(14 * d), Math.round(14 * d), Math.round(14 * d), Math.round(14 * d));

        GradientDrawable edBg = new GradientDrawable();
        edBg.setColor(theme.surfaceCard);
        edBg.setCornerRadius(18 * d);
        edBg.setStroke(Math.max(1, Math.round(1 * d)), theme.strokeSubtle);
        editor.setBackground(edBg);

        scroller.addView(editor, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.MATCH_PARENT));
        root.addView(scroller, slp);

        setContentView(root);
    }

    private void addTemplateChip(LinearLayout parent, float d, String label, Runnable onClick) {
        TextView tv = HerMaxSheet.makePillBtn(this, theme, label, 1, v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(8 * d);
        parent.addView(tv, lp);
    }

    private void setTemplate(String text) {
        editor.setText(text);
        statusTv.setText(HerLang.tr("Загружен шаблон. Нажмите «Запустить» для установки.", "Template loaded. Tap \"Run\" to install."));
        statusTv.setTextColor(theme.textSecondary);
    }

    private void pasteClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence cs = cm.getPrimaryClip().getItemAt(0).coerceToText(this);
                if (cs != null && cs.length() > 0) {
                    editor.setText(cs.toString());
                    statusTv.setText(HerLang.tr("Текст вставлен из буфера обмена.", "Pasted from clipboard."));
                    return;
                }
            }
            Toast.makeText(this, HerLang.tr("Буфер обмена пуст", "Clipboard is empty"), Toast.LENGTH_SHORT).show();
        } catch (Throwable ignored) {
        }
    }

    private void exportFile() {
        try {
            String src = editor.getText().toString();
            HerPluginManifest m = HerPluginManifest.parseJson(src, HerPluginManifest.KIND_SCRIPT);
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "HerTok/Plugins");
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, m.id + ".htjs");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(src.getBytes(StandardCharsets.UTF_8));
            }
            Toast.makeText(this, HerLang.tr("Сохранено: Downloads/HerTok/Plugins/", "Saved: Downloads/HerTok/Plugins/") + out.getName(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            statusTv.setText(HerLang.tr("Ошибка экспорта: ", "Export error: ") + t.getMessage());
            statusTv.setTextColor(0xFFFF6B6B);
        }
    }

    private void saveAndActivate() {
        String src = editor.getText().toString();
        try {
            HerPluginManager.LoadedPlugin lp = HerPluginManager.installScript(this, src, true);
            statusTv.setText(HerLang.tr("Установлен и запущен: ", "Installed & running: ") + lp.manifest.name + " v" + lp.manifest.version);
            statusTv.setTextColor(theme.success);
            Toast.makeText(this, HerLang.trFmt("Скрипт «%s» активирован", "Script \"%s\" activated", lp.manifest.name), Toast.LENGTH_SHORT).show();
            finish();
        } catch (Throwable t) {
            statusTv.setText(HerLang.tr("Ошибка синтаксиса: ", "Syntax error: ") + t.getMessage());
            statusTv.setTextColor(0xFFFF6B6B);
        }
    }

    private void applyBars() {
        try {
            Window w = getWindow();
            if (w == null) return;
            w.setStatusBarColor(theme.bgCanvas);
            w.setNavigationBarColor(theme.bgCanvas);
            if (Build.VERSION.SDK_INT >= 23) {
                View decor = w.getDecorView();
                int flags = decor.getSystemUiVisibility();
                if (theme.isLight) {
                    flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                } else {
                    flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
                    if (Build.VERSION.SDK_INT >= 26) flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
                }
                decor.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String filterTemplate() {
        return "{\n"
                + "  \"id\": \"user.feed_cleaner\",\n"
                + "  \"name\": \"" + HerLang.tr("Фильтр ленты по словам", "Feed Word Filter") + "\",\n"
                + "  \"version\": \"1.0.0\",\n"
                + "  \"author\": \"HerTok User\",\n"
                + "  \"category\": \"feed\",\n"
                + "  \"description\": \"" + HerLang.tr("Скрывает ролики с указанными словами в описании", "Hides videos matching keywords in description") + "\",\n"
                + "  \"rules\": {\n"
                + "    \"block_feed_words\": [" + HerLang.tr("\"реклама\", \"промокод\", \"ставка\"", "\"ad\", \"promo\", \"sponsored\"") + "]\n"
                + "  }\n"
                + "}\n";
    }

    private static String flagsTemplate() {
        return "{\n"
                + "  \"id\": \"user.ab_flags\",\n"
                + "  \"name\": \"" + HerLang.tr("Мои A/B-флаги", "My A/B Flags") + "\",\n"
                + "  \"version\": \"1.0.0\",\n"
                + "  \"author\": \"HerTok User\",\n"
                + "  \"category\": \"utility\",\n"
                + "  \"description\": \"" + HerLang.tr("Переопределяет эксперименты TikTok 48.0.3", "Overrides TikTok 48.0.3 experiments") + "\",\n"
                + "  \"rules\": {\n"
                + "    \"flags\": {\n"
                + "      \"long_press_speed_up_lock\": 1,\n"
                + "      \"camera_teleprompter_mode\": 1\n"
                + "    }\n"
                + "  }\n"
                + "}\n";
    }
}
