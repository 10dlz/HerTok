/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Checks HerStore and GitHub Releases for newer HerTok APK builds, streams
 * in-app updates into Downloads, verifies SHA-256 integrity, and launches installer.
 */
public final class HerTokUpdater {
    public static final String CURRENT_VERSION = "2.2.2";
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
        public final String sha256;
        public final String sizeMb;
        public final String publishedAt;
        public final List<String> changelogItems;
        public final String error;

        public UpdateResult(boolean ok, boolean hasUpdate, String currentVersion,
                String latestVersion, String notes, String downloadUrl,
                String sha256, String sizeMb, String publishedAt,
                List<String> changelogItems, String error) {
            this.ok = ok;
            this.hasUpdate = hasUpdate;
            this.currentVersion = currentVersion;
            this.latestVersion = latestVersion;
            this.notes = notes == null ? "" : notes;
            this.downloadUrl = downloadUrl == null ? FALLBACK_SITE : downloadUrl;
            this.sha256 = sha256 == null ? "" : sha256.trim().toLowerCase(Locale.US);
            this.sizeMb = sizeMb == null ? "" : sizeMb.trim();
            this.publishedAt = publishedAt == null ? "" : publishedAt.trim();
            this.changelogItems = changelogItems == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(changelogItems);
            this.error = error == null ? "" : error;
        }
    }

    public interface Callback {
        void onResult(UpdateResult result);
    }

    public interface DownloadProgressCb {
        void onProgress(int pct, String status);
        void onDone(boolean ok, String message, Uri apkUri, String computedSha);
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
        // 1. Try HerStore manifest first (includes curated Russian changelog + SHA-256)
        try {
            String raw = httpGet(HERSTORE_JSON);
            if (raw != null && raw.trim().startsWith("{")) {
                JSONObject o = new JSONObject(raw);
                String ver = cleanVer(o.optString("version", ""));
                if (!ver.isEmpty()) {
                    String notes = o.optString("notes", o.optString("changelog", ""));
                    String url = o.optString("apkUrl", o.optString("url", FALLBACK_SITE));
                    String sha = cleanSha(o.optString("sha256", ""));
                    String sizeMb = o.optString("sizeMb", "");
                    String pubAt = o.optString("publishedAt", "");
                    List<String> items = parseChangelogArray(o.optJSONArray("items"));
                    boolean newer = compareSemver(ver, CURRENT_VERSION) > 0;
                    return new UpdateResult(true, newer, CURRENT_VERSION, ver, notes, url, sha, sizeMb, pubAt, items, "");
                }
            }
        } catch (Throwable ignored) {
        }
        // 2. Fallback to GitHub Releases API (supports asset.digest = "sha256:...")
        try {
            String raw = httpGet(RELEASE_API);
            if (raw != null && raw.trim().startsWith("{")) {
                JSONObject o = new JSONObject(raw);
                String ver = cleanVer(o.optString("tag_name", o.optString("name", "")));
                String notes = o.optString("body", "");
                String url = o.optString("html_url", FALLBACK_SITE);
                String sha = "";
                String sizeMb = "";
                String pubAt = o.optString("published_at", "");
                if (pubAt.length() >= 10) pubAt = pubAt.substring(0, 10);
                JSONArray assets = o.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.optJSONObject(i);
                        if (a != null && a.optString("name", "").endsWith(".apk")) {
                            String dl = a.optString("browser_download_url", "");
                            if (!dl.isEmpty()) url = dl;
                            sha = cleanSha(a.optString("digest", ""));
                            long bytes = a.optLong("size", 0L);
                            if (bytes > 0L) {
                                sizeMb = String.format(Locale.US, "%.1f МБ", bytes / 1048576.0);
                            }
                            break;
                        }
                    }
                }
                if (!ver.isEmpty()) {
                    boolean newer = compareSemver(ver, CURRENT_VERSION) > 0;
                    return new UpdateResult(true, newer, CURRENT_VERSION, ver, notes, url, sha, sizeMb, pubAt,
                            Collections.emptyList(), "");
                }
            }
        } catch (Throwable t) {
            return new UpdateResult(false, false, CURRENT_VERSION, CURRENT_VERSION,
                    "", FALLBACK_SITE, "", "", "", Collections.emptyList(), "Нет соединения с сервером обновлений");
        }
        return new UpdateResult(true, false, CURRENT_VERSION, CURRENT_VERSION,
                "", FALLBACK_SITE, "", "", "", Collections.emptyList(), "");
    }

    public static void downloadAndVerifyApkAsync(Context ctx, UpdateResult res, DownloadProgressCb cb) {
        if (ctx == null || res == null || res.downloadUrl.isEmpty()) {
            if (cb != null) MAIN.post(() -> cb.onDone(false, "Некорректная ссылка на обновление", null, ""));
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        EXEC.execute(() -> {
            HttpURLConnection conn = null;
            try {
                MAIN.post(() -> {
                    if (cb != null) cb.onProgress(0, "Подключение к серверу...");
                });
                conn = (HttpURLConnection) new URL(res.downloadUrl).openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "HerTok/" + CURRENT_VERSION);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 400) {
                    throw new RuntimeException("HTTP " + code);
                }

                long total = conn.getContentLengthLong();
                String fileName = "HerTok-v" + res.latestVersion + ".apk";
                MessageDigest md = MessageDigest.getInstance("SHA-256");

                Uri outUri;
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentResolver cr = app.getContentResolver();
                    ContentValues cv = new ContentValues();
                    cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
                    cv.put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive");
                    cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/HerTok");
                    cv.put(MediaStore.MediaColumns.IS_PENDING, 1);
                    Uri col = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                    outUri = cr.insert(col, cv);
                    if (outUri == null) throw new IllegalStateException("MediaStore Downloads error");
                    try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                         OutputStream out = cr.openOutputStream(outUri)) {
                        if (out == null) throw new IllegalStateException("Cannot write Downloads APK");
                        streamAndHash(in, out, md, total, cb);
                    }
                    ContentValues done = new ContentValues();
                    done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                    cr.update(outUri, done, null, null);
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "HerTok");
                    if (!dir.exists() && !dir.mkdirs()) dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                    File outFile = new File(dir, fileName);
                    try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                         FileOutputStream fos = new FileOutputStream(outFile)) {
                        streamAndHash(in, fos, md, total, cb);
                    }
                    outUri = Uri.fromFile(outFile);
                }

                byte[] digest = md.digest();
                String actualSha = bytesToHex(digest);
                String expectedSha = res.sha256;
                if (!expectedSha.isEmpty() && !expectedSha.equalsIgnoreCase(actualSha)) {
                    MAIN.post(() -> {
                        if (cb != null) {
                            cb.onDone(false,
                                    "SHA-256 не совпал!\nОжидался: " + expectedSha + "\nСкачано: " + actualSha,
                                    null, actualSha);
                        }
                    });
                    return;
                }

                String okMsg = expectedSha.isEmpty()
                        ? "APK скачан в Download/HerTok\nSHA-256: " + actualSha.substring(0, 16) + "..."
                        : "SHA-256 подтверждён · файл цел (" + actualSha.substring(0, 14) + "...)";
                final Uri readyUri = outUri;
                MAIN.post(() -> {
                    if (cb != null) cb.onDone(true, okMsg, readyUri, actualSha);
                });
            } catch (Throwable t) {
                MAIN.post(() -> {
                    if (cb != null) cb.onDone(false, "Ошибка загрузки: " + t.getMessage(), null, "");
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void streamAndHash(
            InputStream in, OutputStream out, MessageDigest md, long total, DownloadProgressCb cb) throws Exception {
        byte[] buf = new byte[32768];
        long read = 0L;
        int lastPct = -1;
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) {
                out.write(buf, 0, n);
                md.update(buf, 0, n);
                read += n;
                if (total > 0L) {
                    int pct = Math.min(100, (int) ((read * 100L) / total));
                    if (pct != lastPct && (pct % 3 == 0 || pct == 100)) {
                        lastPct = pct;
                        long mbDone = read / 1048576L;
                        long mbTot = Math.max(1L, total / 1048576L);
                        MAIN.post(() -> {
                            if (cb != null) cb.onProgress(pct, "Загрузка: " + pct + "% (" + mbDone + "/" + mbTot + " МБ)");
                        });
                    }
                }
            }
        }
        out.flush();
    }

    public static void launchApkInstaller(Context ctx, Uri apkUri, String fallbackUrl) {
        if (ctx == null) return;
        if (apkUri != null) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(apkUri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ctx.startActivity(i);
                return;
            } catch (Throwable ignored) {
            }
        }
        openDownloadUrl(ctx, fallbackUrl);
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

    private static List<String> parseChangelogArray(JSONArray arr) {
        if (arr == null || arr.length() == 0) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (int i = 0; i < arr.length(); i++) {
            String s = arr.optString(i, "").trim();
            if (!s.isEmpty()) out.add(s);
        }
        return out;
    }

    private static String cleanSha(String raw) {
        if (raw == null) return "";
        String t = raw.trim().toLowerCase(Locale.US);
        if (t.startsWith("sha256:")) t = t.substring(7).trim();
        return t;
    }

    private static String bytesToHex(byte[] raw) {
        StringBuilder sb = new StringBuilder(raw.length * 2);
        for (byte b : raw) {
            int v = b & 0xFF;
            if (v < 16) sb.append('0');
            sb.append(Integer.toHexString(v));
        }
        return sb.toString();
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
