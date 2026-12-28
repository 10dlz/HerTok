/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import android.app.Activity;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.widget.Toast;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerTokConfig;
import xyz.dlz10.hertok.HerTokTheme;

/**
 * Transparent system intent handler for installing .htp, .htjs, and .htui files
 * directly from Telegram, downloads, or any Android file manager.
 */
public final class HerPluginImportActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        HerTokConfig.init(this);
        HerPluginManager.boot(this);

        Intent intent = getIntent();
        Uri uri = intent != null ? intent.getData() : null;
        if (uri == null) {
            finish();
            return;
        }
        String fileName = queryDisplayName(uri);
        try {
            byte[] data = HerPluginManager.readUriBytes(this, uri, HerPluginManifest.MAX_DEX_BYTES + 2 * 1024 * 1024L);
            boolean isZip = data.length >= 4 && data[0] == 'P' && data[1] == 'K';
            String warning = isZip
                    ? HerLang.trFmt(
                            "Файл: %s\n\nВнимание: плагин .htp содержит исполняемый DEX-код, который работает в процессе TikTok с правами приложения. Устанавливайте только проверенные модули.\n\nПосле установки плагин появится в списке выключенным — активировать его нужно вручную.",
                            "File: %s\n\nWarning: .htp plugin contains executable DEX code running inside the TikTok process with full app permissions. Install trusted modules only.\n\nAfter installation, the plugin will appear disabled — you must enable it manually.",
                            fileName)
                    : HerLang.trFmt(
                            "Файл: %s\n\nБудет выполнена проверка структуры и импорт в HerTok Studio.",
                            "File: %s\n\nStructure will be validated and imported into HerTok Studio.",
                            fileName);

            HerMaxSheet.showMessageDialog(
                    this,
                    HerTokTheme.resolve(this),
                    isZip ? HerLang.tr("Установить плагин HerTok (.htp)?", "Install HerTok plugin (.htp)?")
                            : HerLang.tr("Импортировать модуль / стиль?", "Import module / style?"),
                    warning,
                    HerLang.tr("Установить", "Install"),
                    () -> {
                        try {
                            String msg = HerPluginManager.installAutoBytes(this, data, fileName);
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                        } catch (Throwable t) {
                            Toast.makeText(this, HerLang.tr("Ошибка установки: ", "Install error: ") + t.getMessage(), Toast.LENGTH_LONG).show();
                        }
                        finish();
                    },
                    HerLang.tr("Отмена", "Cancel"),
                    this::finish);
        } catch (Throwable t) {
            Toast.makeText(this, HerLang.tr("Не удалось прочитать файл: ", "Failed to read file: ") + t.getMessage(), Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private String queryDisplayName(Uri uri) {
        String name = uri.getLastPathSegment();
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                if (n != null && !n.trim().isEmpty()) return n.trim();
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return name != null ? name : "module.htp";
    }
}
