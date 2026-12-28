/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import xyz.dlz10.hertok.HerLang;
import xyz.dlz10.hertok.HerTokConfig;

/**
 * Asynchronous remote plugin catalog fetcher for HerStore / custom community repositories.
 */
public final class HerPluginCatalog {
    public static final String DEFAULT_CATALOG_URL = "https://herstore.fun/hertok/plugins.json";

    public static final class CatalogItem {
        public final String id;
        public final String name;
        public final String version;
        public final String author;
        public final String description;
        public final String format; // "htp", "htjs", "htui"
        public final String downloadUrl;
        public final String category;

        public CatalogItem(
                String id, String name, String version, String author,
                String description, String format, String downloadUrl, String category) {
            this.id = id;
            this.name = name;
            this.version = version;
            this.author = author;
            this.description = description;
            this.format = format;
            this.downloadUrl = downloadUrl;
            this.category = category;
        }
    }

    public interface Callback {
        void onResult(List<CatalogItem> items, String error);
    }

    private HerPluginCatalog() {}

    public static String getCatalogUrl() {
        String custom = HerTokConfig.getPluginCatalogUrl();
        return (custom != null && custom.startsWith("http")) ? custom : DEFAULT_CATALOG_URL;
    }

    public static void fetchAsync(final Callback cb) {
        HerPluginManager.runOnPool("catalog_fetch", () -> {
            try {
                String url = getCatalogUrl();
                byte[] raw = httpGetBytes(url, 1024 * 1024);
                if (raw == null) {
                    cb.onResult(Collections.emptyList(), HerLang.tr("Каталог недоступен или ещё не опубликован на сервере", "Catalog unavailable or not yet published on server"));
                    return;
                }
                JSONObject root = new JSONObject(new String(raw, StandardCharsets.UTF_8));
                JSONArray arr = root.optJSONArray("plugins");
                if (arr == null) arr = root.optJSONArray("items");
                List<CatalogItem> out = new ArrayList<>();
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        String id = HerPluginManifest.sanitizeId(o.optString("id", ""));
                        String name = HerLang.isEn()
                                ? o.optString("name_en", o.optString("name", o.optString("name_ru", ""))).trim()
                                : o.optString("name_ru", o.optString("name", "")).trim();
                        String dl = o.optString("url", o.optString("download_url", "")).trim();
                        if (id.isEmpty() || name.isEmpty() || !dl.startsWith("http")) continue;
                        String desc = HerLang.isEn()
                                ? o.optString("description_en", o.optString("description", o.optString("description_ru", "")))
                                : o.optString("description_ru", o.optString("description", ""));
                        out.add(new CatalogItem(
                                id,
                                name,
                                o.optString("version", "1.0.0"),
                                o.optString("author", "HerTok"),
                                desc,
                                o.optString("format", inferFormat(dl)),
                                dl,
                                o.optString("category", "utility")));
                    }
                }
                cb.onResult(out, null);
            } catch (Throwable t) {
                cb.onResult(Collections.emptyList(), HerLang.tr("Ошибка каталога: ", "Catalog error: ") + t.getMessage());
            }
        });
    }

    public static byte[] httpGetBytes(String urlStr, int maxBytes) {
        if (urlStr == null || (!urlStr.startsWith("http://") && !urlStr.startsWith("https://"))) {
            return null;
        }
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(15_000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "HerTok/3.2.1");
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) return null;
            try (InputStream is = conn.getInputStream();
                 ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int total = 0;
                int n;
                while ((n = is.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) return null;
                    baos.write(buf, 0, n);
                }
                return baos.toByteArray();
            }
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) {
                try { conn.disconnect(); } catch (Throwable ignored) {}
            }
        }
    }

    public static String inferFormat(String urlOrName) {
        if (urlOrName == null) return "htp";
        String low = urlOrName.toLowerCase();
        if (low.contains(".htui")) return "htui";
        if (low.contains(".htjs") || low.contains(".json")) return "htjs";
        return "htp";
    }
}
