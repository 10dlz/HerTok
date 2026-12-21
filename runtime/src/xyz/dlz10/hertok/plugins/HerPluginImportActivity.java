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
                    ? "Файл: " + fileName
                            + "\n\nВнимание: плагин .htp содержит исполняемый DEX-код, который работает в процессе TikTok с правами приложения. Устанавливайте только проверенные модули.\n\nПосле установки плагин появится в списке выключенным — активировать его нужно вручную."
                    : "Файл: " + fileName
                            + "\n\nБудет выполнена проверка структуры и импорт в HerTok Studio.";

            HerMaxSheet.showMessageDialog(
                    this,
                    HerTokTheme.resolve(this),
                    isZip ? "Установить плагин HerTok (.htp)?" : "Импортировать модуль / стиль?",
                    warning,
                    "Установить",
                    () -> {
                        try {
                            String msg = HerPluginManager.installAutoBytes(this, data, fileName);
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                        } catch (Throwable t) {
                            Toast.makeText(this, "Ошибка установки: " + t.getMessage(), Toast.LENGTH_LONG).show();
                        }
                        finish();
                    },
                    "Отмена",
                    this::finish);
        } catch (Throwable t) {
            Toast.makeText(this, "Не удалось прочитать файл: " + t.getMessage(), Toast.LENGTH_LONG).show();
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
