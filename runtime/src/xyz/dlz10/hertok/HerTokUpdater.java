/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Checks GitHub Releases and HerStore metadata for newer HerTok APK builds.
 */
public final class HerTokUpdater {
    public static final String CURRENT_VERSION = "2.1.0";
    private static final String RELEASE_API = "https://api.github.com/repos/10dlz/HerTok/releases/latest";
    private static final String HERSTORE_JSON = "https://herstore.pages.dev/hertok/version.json";
    private static final String FALLBACK_SITE = "https://herstore.pages.dev";

    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    public static final class UpdateResult {
        public final boolean ok;
        public final boolean hasUpdate;
        public final String currentVersion;
        public final String latestVersion;
        public final String notes;
        public final String downloadUrl;
        public final String error;

        public UpdateResult(boolean ok, boolean hasUpdate, String currentVersion,
                String latestVersion, String notes, String downloadUrl, String error) {
            this.ok = ok;
            this.hasUpdate = hasUpdate;
            this.currentVersion = currentVersion;
            this.latestVersion = latestVersion;
            this.notes = notes;
            this.downloadUrl = downloadUrl;
            this.error = error;
        }
    }

    public interface Callback {
        void onResult(UpdateResult result);
    }

    private HerTokUpdater() {}

    public static void checkForUpdatesAsync(Callback cb) {
        EXEC.execute(() -> {
            UpdateResult res = checkSync();
            if (cb != null) {
                MAIN.post(() -> cb.onResult(res));
            }
        });
    }

    private static UpdateResult checkSync() {
        // 1. Try HerStore manifest first
        try {
            String raw = httpGet(HERSTORE_JSON);
            if (raw != null && raw.trim().startsWith("{")) {
                JSONObject o = new JSONObject(raw);
                String ver = cleanVer(o.optString("version", ""));
                if (!ver.isEmpty()) {
                    String notes = o.optString("notes", o.optString("changelog", ""));
                    String url = o.optString("url", o.optString("apk_url", FALLBACK_SITE));
                    boolean newer = compareSemver(ver, CURRENT_VERSION) > 0;
                    return new UpdateResult(true, newer, CURRENT_VERSION, ver, notes, url, "");
                }
            }
        } catch (Throwable ignored) {
        }
        // 2. Fallback to GitHub Releases API
        try {
            String raw = httpGet(RELEASE_API);
            if (raw != null && raw.trim().startsWith("{")) {
                JSONObject o = new JSONObject(raw);
                String ver = cleanVer(o.optString("tag_name", o.optString("name", "")));
                String notes = o.optString("body", "");
                String url = o.optString("html_url", FALLBACK_SITE);
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && a.optString("name", "").endsWith(".apk")) {
                            String dl = a.optString("browser_download_url", "");
                            if (!dl.isEmpty()) {
                                url = dl;
                                break;
                            }
                        }
                    }
                }
                if (!ver.isEmpty()) {
                    boolean newer = compareSemver(ver, CURRENT_VERSION) > 0;
                    return new UpdateResult(true, newer, CURRENT_VERSION, ver, notes, url, "");
                }
            }
        } catch (Throwable t) {
            return new UpdateResult(false, false, CURRENT_VERSION, CURRENT_VERSION,
                    "", FALLBACK_SITE, "Нет соединения с сервером обновлений");
        }
        return new UpdateResult(true, false, CURRENT_VERSION, CURRENT_VERSION,
                "", FALLBACK_SITE, "");
    }

    public static void openDownloadUrl(Context ctx, String url) {
        if (ctx == null) return;
        String target = (url == null || url.trim().isEmpty()) ? FALLBACK_SITE : url.trim();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(target));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(7000);
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("User-Agent", "HerTok/" + CURRENT_VERSION);
        int code = conn.getResponseCode();
        if (code < 200 || code >= 300) {
            conn.disconnect();
            return "";
        }
        try (InputStream in = conn.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int r;
            while ((r = in.read(buf)) > 0) out.write(buf, 0, r);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            conn.disconnect();
        }
    }

    private static String cleanVer(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.startsWith("v") || t.startsWith("V")) t = t.substring(1).trim();
        return t;
    }

    public static int compareSemver(String a, String b) {
        String[] pa = cleanVer(a).split("\\.");
        String[] pb = cleanVer(b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseDigits(pa[i]) : 0;
            int vb = i < pb.length ? parseDigits(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseDigits(String s) {
        if (s == null) return 0;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
            else break;
        }
        if (sb.length() == 0) return 0;
        try {
            return Integer.parseInt(sb.toString());
        } catch (Throwable ignored) {
            return 0;
        }
    }
}
