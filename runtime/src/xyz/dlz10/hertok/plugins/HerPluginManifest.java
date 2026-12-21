/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import java.util.Locale;
import org.json.JSONObject;
import xyz.dlz10.hertok.api.HerHostApi;

/**
 * Validated metadata descriptor for compiled (.htp), script (.htjs), and built-in HerTok plugins.
 */
public final class HerPluginManifest {
    public static final int KIND_BUILTIN = 0;
    public static final int KIND_DEX = 1;
    public static final int KIND_SCRIPT = 2;

    public static final long MAX_MANIFEST_BYTES = 64L * 1024L;
    public static final long MAX_DEX_BYTES = 16L * 1024L * 1024L;
    public static final long MAX_ICON_BYTES = 1024L * 1024L;
    public static final long MAX_SCRIPT_BYTES = 256L * 1024L;

    public final String id;
    public final String name;
    public final String version;
    public final String author;
    public final String description;
    public final String category;
    public final String entryClass;
    public final int minApi;
    public final int kind;
    public final boolean defaultEnabled;

    public HerPluginManifest(
            String id,
            String name,
            String version,
            String author,
            String description,
            String category,
            String entryClass,
            int minApi,
            int kind,
            boolean defaultEnabled) {
        this.id = sanitizeId(id);
        this.name = name != null ? name.trim() : this.id;
        this.version = (version != null && !version.trim().isEmpty()) ? version.trim() : "1.0.0";
        this.author = (author != null && !author.trim().isEmpty()) ? author.trim() : "HerTok Community";
        this.description = description != null ? description.trim() : "";
        this.category = (category != null && !category.trim().isEmpty()) ? category.trim() : "utility";
        this.entryClass = entryClass != null ? entryClass.trim() : "";
        this.minApi = Math.max(1, minApi);
        this.kind = kind;
        this.defaultEnabled = defaultEnabled;
    }

    public static String sanitizeId(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 80; i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_') {
                sb.append(Character.toLowerCase(c));
            } else {
                sb.append('_');
            }
        }
        String res = sb.toString().replaceAll("\\.{2,}", ".");
        while (res.startsWith(".")) res = res.substring(1);
        while (res.endsWith(".")) res = res.substring(0, res.length() - 1);
        return res;
    }

    public static HerPluginManifest parseJson(String rawJson, int kind) throws IllegalArgumentException {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            throw new IllegalArgumentException("Пустой манифест плагина");
        }
        if (rawJson.length() > MAX_SCRIPT_BYTES) {
            throw new IllegalArgumentException("Файл превышает допустимый размер");
        }
        try {
            JSONObject obj = new JSONObject(rawJson);
            String id = sanitizeId(obj.optString("id", ""));
            if (id.length() < 3) {
                throw new IllegalArgumentException("Некорректное поле id (минимум 3 символа)");
            }
            String lang = Locale.getDefault().getLanguage();
            String name = pickLocalized(obj, "name", lang);
            if (name.isEmpty()) {
                throw new IllegalArgumentException("Отсутствует обязательное поле name");
            }
            String version = obj.optString("version", "1.0.0").trim();
            String author = obj.optString("author", "Unknown").trim();
            String desc = pickLocalized(obj, "description", lang);
            String cat = obj.optString("category", "utility").trim();
            String entry = obj.optString("entry", "").trim();
            int minApi = obj.optInt("min_api", 1);

            if (minApi > HerHostApi.API_VERSION) {
                throw new IllegalArgumentException(
                        "Плагин требует API v" + minApi + ", текущая версия HerTok API v" + HerHostApi.API_VERSION);
            }
            if (kind == KIND_DEX && entry.isEmpty()) {
                throw new IllegalArgumentException("DEX-плагин должен указывать поле entry (имя класса)");
            }
            return new HerPluginManifest(id, name, version, author, desc, cat, entry, minApi, kind, false);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalArgumentException("Ошибка разбора JSON: " + t.getMessage());
        }
    }

    private static String pickLocalized(JSONObject obj, String baseKey, String lang) {
        if (lang != null && !lang.isEmpty()) {
            String loc = obj.optString(baseKey + "_" + lang.toLowerCase(Locale.US), "").trim();
            if (!loc.isEmpty()) return loc;
        }
        String ru = obj.optString(baseKey + "_ru", "").trim();
        if (!ru.isEmpty()) return ru;
        return obj.optString(baseKey, "").trim();
    }

    public String kindBadge() {
        if (kind == KIND_BUILTIN) return "Встроенный";
        if (kind == KIND_SCRIPT) return "Скрипт .htjs";
        return "DEX .htp";
    }
}
