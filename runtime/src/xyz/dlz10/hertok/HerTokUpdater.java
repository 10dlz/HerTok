/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInstaller;
import android.content.res.AssetFileDescriptor;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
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
 * in-app updates into Downloads with full integrity validation, and commits
 * updates via Android PackageInstaller.Session (avoiding OEM MediaStore URI errors).
 */
public final class HerTokUpdater {
    public static final String CURRENT_VERSION = "3.2.1";
    private static final String PREFS_OTA = "hertok_ota_prefs";
    private static final String KEY_LAST_CHECK_MS = "last_auto_check_ms";
    private static final String KEY_SKIPPED_VER = "skipped_version";
    private static final long AUTO_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L;
    private static volatile boolean sAutoCheckDoneThisProcess = false;
    private static final String RELEASE_API = "https://api.github.com/repos/10dlz/HerTok/releases/latest";
    private static final String HERSTORE_JSON = "https://herstore.fun/hertok/version.json";
    private static final String FALLBACK_SITE = "https://herstore.fun";
    private static final String VPS_MIRROR_APK = "https://api.herstore.fun/dl/HerTok.apk";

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

    /**
     * Checks HerStore/GitHub once per app launch (at most every 6 hours) and shows a sleek
     * bottom sheet offering to update when a newer version is published.
     * Note: Android requires explicit user confirmation to install APK updates on non-root devices.
     */
    public static void maybeCheckAndPromptOnStartup(final Activity act) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        if (sAutoCheckDoneThisProcess) return;
        if (HerTokProvider.isOnAuthScreen() || HerGlassEngine.isInLiveRoom()) return;
        sAutoCheckDoneThisProcess = true;
        final Context app = act.getApplicationContext() != null ? act.getApplicationContext() : act;
        final android.content.SharedPreferences sp = app.getSharedPreferences(PREFS_OTA, Context.MODE_PRIVATE);
        long now = System.currentTimeMillis();
        long lastMs = sp.getLong(KEY_LAST_CHECK_MS, 0L);
        if (now - lastMs < AUTO_CHECK_INTERVAL_MS) return;
        sp.edit().putLong(KEY_LAST_CHECK_MS, now).apply();
        final java.lang.ref.WeakReference<Activity> actRef = new java.lang.ref.WeakReference<>(act);
        MAIN.postDelayed(() -> checkForUpdatesAsync(res -> {
            if (!res.ok || !res.hasUpdate) return;
            String skipped = sp.getString(KEY_SKIPPED_VER, "");
            if (res.latestVersion.equalsIgnoreCase(skipped)) return;
            Activity top = HerTokProvider.getTopActivity();
            if (top == null || top.isFinishing() || top.isDestroyed()) top = actRef.get();
            if (top == null || top.isFinishing() || top.isDestroyed()) return;
            if (HerTokProvider.isOnAuthScreen() || HerGlassEngine.isInLiveRoom()) return;
            showStartupUpdatePrompt(top, sp, res);
        }), 3200L);
    }

    private static void showStartupUpdatePrompt(
            final Activity act,
            final android.content.SharedPreferences sp,
            final UpdateResult res) {
        try {
            final HerTokTheme theme = HerTokTheme.resolve(act);
            final float d = act.getResources().getDisplayMetrics().density;
            final Dialog dlg = HerMaxSheet.createDialog(act, true);
            final LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

            String meta = (!res.sizeMb.isEmpty() ? res.sizeMb : "APK")
                    + (!res.sha256.isEmpty() ? HerLang.tr(" · SHA-256 проверен", " · SHA-256 verified") : "");
            HerMaxSheet.addHeader(sheet, theme,
                    HerLang.trFmt("Доступен HerTok v%s", "HerTok v%s available", res.latestVersion),
                    HerLang.tr("У тебя v", "Installed v") + CURRENT_VERSION + " · " + meta);

            String summary = res.notes;
            if (!res.changelogItems.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                int cap = Math.min(4, res.changelogItems.size());
                for (int i = 0; i < cap; i++) {
                    if (i > 0) sb.append('\n');
                    sb.append("•  ").append(res.changelogItems.get(i));
                }
                summary = sb.toString();
            }
            if (summary != null && !summary.trim().isEmpty()) {
                TextView body = new TextView(act);
                body.setText(summary.trim());
                body.setTextSize(13f);
                body.setLineSpacing(0f, 1.22f);
                body.setTextColor(theme.textSecondary);
                body.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
                body.setBackground(HerMaxShapes.squircleCard(
                        theme.surfaceElevated, theme.strokeSubtle, theme.isMinimal() ? 12 * d : 18 * d));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.bottomMargin = Math.round(12 * d);
                sheet.addView(body, blp);
            }

            TextView updateBtn = HerMaxSheet.makePillBtn(act, theme,
                    HerLang.trFmt("Обновить до v%s", "Update to v%s", res.latestVersion), 1, v -> {
                        dlg.dismiss();
                        showUpdateSheet(act);
                    });
            LinearLayout.LayoutParams ulp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ulp.bottomMargin = Math.round(8 * d);
            sheet.addView(updateBtn, ulp);

            LinearLayout secRow = new LinearLayout(act);
            secRow.setOrientation(LinearLayout.HORIZONTAL);
            TextView skipBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Пропустить", "Skip"), 0, v -> {
                sp.edit().putString(KEY_SKIPPED_VER, res.latestVersion).apply();
                dlg.dismiss();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.rightMargin = Math.round(8 * d);
            secRow.addView(skipBtn, slp);
            secRow.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Позже", "Later"), 2, v -> dlg.dismiss()),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            sheet.addView(secRow);

            HerMotion.rise(sheet);
            HerMaxSheet.present(dlg, sheet, true);
        } catch (Throwable t) {
            HerLog.w("Updater", "showStartupUpdatePrompt failed", t);
        }
    }

    private static UpdateResult checkSync() {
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
        } catch (Throwable t) {
            HerLog.w("Updater", "HerStore update manifest check failed", t);
        }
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
                                sizeMb = HerLang.trFmt("%.1f МБ", "%.1f MB", bytes / 1048576.0);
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
                    "", FALLBACK_SITE, "", "", "", Collections.emptyList(),
                    HerLang.tr("Нет соединения с сервером обновлений", "Cannot reach update server"));
        }
        return new UpdateResult(true, false, CURRENT_VERSION, CURRENT_VERSION,
                "", VPS_MIRROR_APK, "", "", "", Collections.emptyList(), "");
    }

    public static void downloadAndVerifyApkAsync(Context ctx, UpdateResult res, DownloadProgressCb cb) {
        if (ctx == null || res == null || res.downloadUrl.isEmpty()) {
            if (cb != null) MAIN.post(() -> cb.onDone(false,
                    HerLang.tr("Некорректная ссылка на обновление", "Invalid update URL"), null, ""));
            return;
        }
        if (!isValidSha256(res.sha256)) {
            HerLog.w("Updater", "Rejected OTA update without valid 64-hex SHA-256", null);
            if (cb != null) {
                MAIN.post(() -> cb.onDone(false,
                        HerLang.tr("Обновление отклонено: сервер не передал SHA-256 для проверки пакета",
                                "Update rejected: server did not provide a SHA-256 checksum"), null, ""));
            }
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        EXEC.execute(() -> {
            HttpURLConnection conn = null;
            Uri partialUri = null;
            File partialFile = null;
            try {
                MAIN.post(() -> {
                    if (cb != null) cb.onProgress(0, HerLang.tr("Подключение к серверу...", "Connecting to server..."));
                });
                conn = openFollowRedirects(res.downloadUrl, 5);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new RuntimeException("HTTP " + code);
                }
                String ctype = conn.getContentType();
                if (ctype != null && ctype.toLowerCase(Locale.ROOT).contains("text/html")) {
                    throw new IllegalStateException(HerLang.tr("Сервер вернул HTML-страницу вместо APK", "Server returned HTML instead of an APK"));
                }
                long total = conn.getContentLengthLong();
                if (total > 0L && total < 10_000_000L) {
                    throw new IllegalStateException(HerLang.trFmt("Файл слишком мал для APK (%d КБ)", "File too small for an APK (%d KB)", (total / 1024L)));
                }

                String fileName = "HerTok-v" + res.latestVersion + ".apk";
                MessageDigest md = MessageDigest.getInstance("SHA-256");

                Uri outUri;
                try (BufferedInputStream in = new BufferedInputStream(conn.getInputStream(), 65536)) {
                    // Verify APK/ZIP magic header ("PK\x03\x04") before allocating storage
                    in.mark(8);
                    byte[] magic = new byte[4];
                    int mr = in.read(magic);
                    if (mr < 4 || magic[0] != 0x50 || magic[1] != 0x4B || magic[2] != 0x03 || magic[3] != 0x04) {
                        throw new IllegalStateException(HerLang.tr("Полученный файл не является валидным APK/ZIP-пакетом", "Downloaded file is not a valid APK/ZIP package"));
                    }
                    in.reset();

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
                        partialUri = outUri;
                        try (OutputStream out = cr.openOutputStream(outUri)) {
                            if (out == null) throw new IllegalStateException("Cannot write Downloads APK");
                            streamAndHash(in, out, md, total, cb);
                        }
                        ContentValues done = new ContentValues();
                        done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                        cr.update(outUri, done, null, null);
                        partialUri = null;
                    } else {
                        File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "HerTok");
                        if (!dir.exists() && !dir.mkdirs()) dir = app.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                        File outFile = new File(dir, fileName);
                        partialFile = outFile;
                        try (FileOutputStream fos = new FileOutputStream(outFile)) {
                            streamAndHash(in, fos, md, total, cb);
                        }
                        partialFile = null;
                        outUri = Uri.fromFile(outFile);
                    }
                }

                byte[] digest = md.digest();
                String actualSha = bytesToHex(digest);
                String expectedSha = res.sha256;
                if (!isValidSha256(expectedSha) || !expectedSha.equalsIgnoreCase(actualSha)) {
                    safeDeleteDownload(app, outUri);
                    final String errMsg = !isValidSha256(expectedSha)
                            ? HerLang.tr("Обновление отклонено: отсутствует валидный SHA-256 (файл удалён)",
                                    "Update rejected: missing valid SHA-256 (file deleted)")
                            : HerLang.trFmt("SHA-256 не совпал (файл удалён)!\nОжидался: %s\nСкачано: %s",
                                    "SHA-256 mismatch (file deleted)!\nExpected: %s\nActual: %s",
                                    expectedSha, actualSha);
                    HerLog.w("Updater", errMsg, null);
                    MAIN.post(() -> {
                        if (cb != null) cb.onDone(false, errMsg, null, actualSha);
                    });
                    return;
                }

                String okMsg = HerLang.trFmt("SHA-256 подтверждён · пакет цел (%s...)",
                        "SHA-256 verified · package intact (%s...)", actualSha.substring(0, 14));
                final Uri readyUri = outUri;
                MAIN.post(() -> {
                    if (cb != null) cb.onDone(true, okMsg, readyUri, actualSha);
                });
            } catch (Throwable t) {
                if (partialUri != null) safeDeleteDownload(app, partialUri);
                if (partialFile != null && partialFile.exists()) {
                    try { partialFile.delete(); } catch (Throwable ignored) {}
                }
                MAIN.post(() -> {
                    if (cb != null) cb.onDone(false, HerLang.tr("Ошибка загрузки: ", "Download failed: ") + t.getMessage(), null, "");
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static HttpURLConnection openFollowRedirects(String rawUrl, int maxHops) throws Exception {
        String current = rawUrl;
        for (int hop = 0; hop <= maxHops; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(35000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept-Encoding", "identity");
            conn.setRequestProperty("User-Agent", "HerTok/" + CURRENT_VERSION + " (Android)");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new IllegalStateException(HerLang.tr("Пустой редирект HTTP ", "Empty redirect HTTP ") + code);
                }
                current = new URL(new URL(current), loc.trim()).toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException(HerLang.tr("Слишком много редиректов при скачивании APK", "Too many redirects downloading APK"));
    }

    private static void safeDeleteDownload(Context app, Uri uri) {
        if (app == null || uri == null) return;
        try {
            if ("file".equals(uri.getScheme()) && uri.getPath() != null) {
                new File(uri.getPath()).delete();
            } else {
                app.getContentResolver().delete(uri, null, null);
            }
        } catch (Throwable ignored) {
        }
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
                            if (cb != null) {
                                cb.onProgress(pct, HerLang.tr("Загрузка: ", "Downloading: ") + pct + "% (" + mbDone + "/" + mbTot + HerLang.tr(" МБ)", " MB)"));
                            }
                        });
                    }
                }
            }
        }
        out.flush();
        if (total > 0L && read != total) {
            throw new IllegalStateException(HerLang.trFmt("Загрузка оборвалась: %d / %d МБ", "Download interrupted: %d / %d MB", (read / 1048576L), (total / 1048576L)));
        }
        if (read < 10_000_000L) {
            throw new IllegalStateException(HerLang.trFmt("Неполный APK (%d КБ)", "Incomplete APK (%d KB)", (read / 1024L)));
        }
    }

    /**
     * Installs downloaded APK through Android PackageInstaller.Session, avoiding
     * OEM MediaStore.Downloads content-URI "Пакет повреждён" parser rejections.
     */
    public static void launchApkInstaller(Context ctx, Uri apkUri, String fallbackUrl) {
        if (ctx == null) return;
        if (apkUri == null) {
            openDownloadUrl(ctx, fallbackUrl);
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        MAIN.post(() -> Toast.makeText(app, HerLang.tr("Подготовка системного установщика...", "Preparing system installer..."), Toast.LENGTH_SHORT).show());
        EXEC.execute(() -> {
            PackageInstaller.Session session = null;
            try {
                ContentResolver cr = app.getContentResolver();
                long totalSize = -1L;
                try (AssetFileDescriptor afd = cr.openAssetFileDescriptor(apkUri, "r")) {
                    if (afd != null && afd.getLength() > 0L) totalSize = afd.getLength();
                } catch (Throwable ignored) {
                }

                PackageInstaller pi = app.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                        PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                int sessionId = pi.createSession(params);
                session = pi.openSession(sessionId);

                try (InputStream in = new BufferedInputStream(cr.openInputStream(apkUri), 65536);
                     OutputStream out = session.openWrite("hertok_update.apk", 0L, totalSize)) {
                    byte[] buf = new byte[65536];
                    int n;
                    while ((n = in.read(buf)) >= 0) {
                        if (n > 0) out.write(buf, 0, n);
                    }
                    session.fsync(out);
                }

                final String action = app.getPackageName() + ".HERTOK_INSTALL_" + sessionId;
                BroadcastReceiver rx = new BroadcastReceiver() {
                    @Override
                    public void onReceive(Context c, Intent intent) {
                        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
                        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                            Intent confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT);
                            if (confirm != null) {
                                Activity top = HerTokProvider.getTopActivity();
                                try {
                                    if (top != null && !top.isFinishing()) {
                                        top.startActivity(confirm);
                                    } else {
                                        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                        app.startActivity(confirm);
                                    }
                                    return;
                                } catch (Throwable tConfirm) {
                                    HerLog.w("HerTokUpdater", "confirm install launch failed", tConfirm);
                                }
                            }
                        }
                        try {
                            app.unregisterReceiver(this);
                        } catch (Throwable tRx) {
                            HerLog.w("HerTokUpdater", "unregisterReceiver failed", tRx);
                        }
                        if (status == PackageInstaller.STATUS_SUCCESS) {
                            MAIN.post(() -> Toast.makeText(app, HerLang.tr("HerTok обновлён!", "HerTok updated!"), Toast.LENGTH_SHORT).show());
                        } else if (status != PackageInstaller.STATUS_FAILURE_ABORTED) {
                            String err = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
                            String msg = (err != null && !err.isEmpty())
                                    ? (HerLang.tr("Ошибка установки: ", "Install error: ") + err)
                                    : HerLang.tr("Откройте Download/HerTok в Проводнике для установки",
                                            "Open Download/HerTok in Files to install");
                            MAIN.post(() -> Toast.makeText(app, msg, Toast.LENGTH_LONG).show());
                        }
                    }
                };
                registerReceiverCompat(app, rx, new IntentFilter(action));

                Intent callbackIntent = new Intent(action).setPackage(app.getPackageName());
                int flags = PendingIntent.FLAG_UPDATE_CURRENT;
                if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
                PendingIntent piSender = PendingIntent.getBroadcast(app, sessionId, callbackIntent, flags);
                session.commit(piSender.getIntentSender());
            } catch (Throwable t) {
                HerLog.w("HerTokUpdater", "PackageInstaller session failed", t);
                if (session != null) {
                    try { session.abandon(); } catch (Throwable tAb) { HerLog.w("HerTokUpdater", "session.abandon failed", tAb); }
                }
                MAIN.post(() -> fallbackActionViewOrBrowser(app, apkUri, fallbackUrl));
            }
        });
    }

    private static void fallbackActionViewOrBrowser(Context ctx, Uri apkUri, String fallbackUrl) {
        if (apkUri != null) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(apkUri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                ctx.startActivity(i);
                return;
            } catch (Throwable t) {
                HerLog.w("HerTokUpdater", "fallbackActionView apk launch failed", t);
            }
        }
        openDownloadUrl(ctx, fallbackUrl);
    }

    @SuppressWarnings("WrongConstant")
    private static void registerReceiverCompat(Context app, BroadcastReceiver rx, IntentFilter filter) {
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(rx, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            app.registerReceiver(rx, filter);
        }
    }

    public static void openDownloadUrl(Context ctx, String url) {
        if (ctx == null) return;
        String target = (url == null || url.trim().isEmpty()) ? FALLBACK_SITE : url.trim();
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(target));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(i);
        } catch (Throwable t) {
            HerLog.w("HerTokUpdater", "openDownloadUrl failed: " + target, t);
        }
    }

    /**
     * 3-Style In-App OTA Update Center Bottom Sheet:
     * Checks HerStore & GitHub Releases, displays structured changelog & SHA-256 verification status,
     * downloads APK with live byte-level progress bar, and launches PackageInstaller.Session in 1 tap.
     */
    public static void showUpdateSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        final LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Центр обновлений HerTok", "HerTok Update Center"),
                HerLang.tr("Проверка HerStore и GitHub Releases с защитой SHA-256",
                        "Checks HerStore & GitHub Releases with SHA-256 verification"));

        // Hero version status card
        float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
        LinearLayout statusCard = new LinearLayout(act);
        statusCard.setOrientation(LinearLayout.VERTICAL);
        statusCard.setPadding(Math.round(15 * d), Math.round(14 * d), Math.round(15 * d), Math.round(14 * d));
        statusCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

        LinearLayout topRow = new LinearLayout(act);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout emblem = new FrameLayout(act);
        final ImageView emblemIv = new ImageView(act);
        int iconSz = Math.round(19 * d);
        if (theme.isMinimal()) {
            emblemIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CLOUD, theme.primaryAccent, false));
            emblem.addView(emblemIv, new FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER));
            topRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));
        } else if (theme.isIosGlass()) {
            emblem.setBackground(HerMaxShapes.iosTileDrawable(theme.primaryAccent));
            emblemIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CLOUD, 0xFFFFFFFF, true));
            emblem.addView(emblemIv, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
            topRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d)));
        } else {
            emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.primaryContainer, 0, true));
            emblemIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_CLOUD, theme.primaryAccent, true));
            emblem.addView(emblemIv, new FrameLayout.LayoutParams(iconSz, iconSz, Gravity.CENTER));
            topRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d)));
        }

        LinearLayout verCol = new LinearLayout(act);
        verCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams vclp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        vclp.leftMargin = Math.round(12 * d);

        final TextView stateTitle = new TextView(act);
        stateTitle.setText("HerTok v" + CURRENT_VERSION + " · TikTok 48.0.3");
        stateTitle.setTextSize(15f);
        stateTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        stateTitle.setTextColor(theme.textPrimary);
        verCol.addView(stateTitle);

        final TextView stateSub = new TextView(act);
        stateSub.setText(HerLang.tr("Проверяем наличие новой сборки на сервере...", "Checking server for a newer build..."));
        stateSub.setTextSize(12.5f);
        stateSub.setTextColor(theme.textSecondary);
        stateSub.setPadding(0, Math.round(2 * d), 0, 0);
        verCol.addView(stateSub);
        topRow.addView(verCol, vclp);

        final TextView pillTag = new TextView(act);
        pillTag.setText("OTA");
        pillTag.setTextSize(11f);
        pillTag.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        pillTag.setTextColor(theme.primaryAccent);
        pillTag.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
        pillTag.setBackground(HerMaxShapes.squircleCard(
                theme.primaryContainer, 0, theme.isMinimal() ? 6 * d : 999f));
        topRow.addView(pillTag);

        statusCard.addView(topRow);

        final HerMaxSheet.BannerProgressView progressBar = new HerMaxSheet.BannerProgressView(act);
        progressBar.update(0.18f, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x24000000);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round((theme.isMinimal() ? 2.5f : 4f) * d));
        pblp.topMargin = Math.round(12 * d);
        statusCard.addView(progressBar, pblp);

        LinearLayout.LayoutParams sclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sclp.bottomMargin = Math.round(12 * d);
        sheet.addView(statusCard, sclp);

        // Dynamic changelog & integrity container
        final ScrollView notesScroll = new ScrollView(act);
        notesScroll.setVerticalScrollBarEnabled(false);
        notesScroll.setVisibility(View.GONE);
        final LinearLayout notesBox = new LinearLayout(act);
        notesBox.setOrientation(LinearLayout.VERTICAL);
        notesBox.setPadding(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
        notesBox.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));
        notesScroll.addView(notesBox);
        LinearLayout.LayoutParams nslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nslp.bottomMargin = Math.round(12 * d);
        sheet.addView(notesScroll, nslp);

        // Action buttons row
        final LinearLayout actionsRow = new LinearLayout(act);
        actionsRow.setOrientation(LinearLayout.VERTICAL);
        sheet.addView(actionsRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final Runnable[] runCheckHolder = new Runnable[1];
        runCheckHolder[0] = () -> {
            actionsRow.removeAllViews();
            notesScroll.setVisibility(View.GONE);
            progressBar.setVisibility(View.VISIBLE);
            progressBar.update(0.22f, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x24000000);
            stateTitle.setText("HerTok v" + CURRENT_VERSION + " · TikTok 48.0.3");
            stateSub.setText(HerLang.tr("Связываемся с HerStore и GitHub Releases...", "Contacting HerStore & GitHub Releases..."));
            pillTag.setText(HerLang.tr("ПОИСК", "CHECK"));
            pillTag.setTextColor(theme.primaryAccent);

            TextView closeOnly = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
            actionsRow.addView(closeOnly, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            checkForUpdatesAsync(res -> {
                if (!dlg.isShowing() || act.isFinishing()) return;
                actionsRow.removeAllViews();
                notesBox.removeAllViews();

                if (!res.ok) {
                    progressBar.setVisibility(View.GONE);
                    stateTitle.setText(HerLang.tr("Сервер обновлений недоступен", "Update server unreachable"));
                    stateSub.setText(res.error.isEmpty()
                            ? HerLang.tr("Проверь интернет-соединение и попробуй снова", "Check your internet connection and try again")
                            : res.error);
                    pillTag.setText(HerLang.tr("ОФЛАЙН", "OFFLINE"));
                    pillTag.setTextColor(0xFFEF4444);

                    TextView retryBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Повторить проверку", "Retry check"), 1,
                            v -> runCheckHolder[0].run());
                    LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.bottomMargin = Math.round(8 * d);
                    actionsRow.addView(retryBtn, rlp);

                    LinearLayout subBtns = new LinearLayout(act);
                    subBtns.setOrientation(LinearLayout.HORIZONTAL);
                    TextView webBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Открыть HerStore", "Open HerStore"), 0,
                            v -> openDownloadUrl(act, FALLBACK_SITE));
                    LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    wlp.rightMargin = Math.round(8 * d);
                    subBtns.addView(webBtn, wlp);
                    subBtns.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss()),
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    actionsRow.addView(subBtns);
                    return;
                }

                if (!res.hasUpdate) {
                    int okColor = theme.isIosGlass() ? 0xFF34C759 : 0xFF22C55E;
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.update(1f, okColor, (okColor & 0x00FFFFFF) | 0x22000000);
                    stateTitle.setText(HerLang.tr("Установлена последняя версия", "You're up to date"));
                    stateSub.setText(HerLang.trFmt("HerTok v%s актуален · обновлений не требуется",
                            "HerTok v%s is the latest · no updates needed", CURRENT_VERSION));
                    pillTag.setText(HerLang.tr("АКТУАЛЬНО", "LATEST"));
                    pillTag.setTextColor(okColor);

                    LinearLayout subBtns = new LinearLayout(act);
                    subBtns.setOrientation(LinearLayout.HORIZONTAL);
                    TextView recheck = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Проверить ещё", "Check again"), 0,
                            v -> runCheckHolder[0].run());
                    LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                    wlp.rightMargin = Math.round(8 * d);
                    subBtns.addView(recheck, wlp);
                    subBtns.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Готово", "Done"), 1, v -> dlg.dismiss()),
                            new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                    actionsRow.addView(subBtns);
                    return;
                }

                // Update available!
                progressBar.setVisibility(View.GONE);
                String meta = (!res.sizeMb.isEmpty() ? res.sizeMb : "APK")
                        + (!res.publishedAt.isEmpty() ? (" · " + res.publishedAt) : "")
                        + (!res.sha256.isEmpty() ? " · SHA-256" : "");
                stateTitle.setText(HerLang.trFmt("Доступен HerTok v%s", "HerTok v%s available", res.latestVersion));
                stateSub.setText(HerLang.tr("Текущая v", "Current v") + CURRENT_VERSION + " -> v" + res.latestVersion + " · " + meta);
                pillTag.setText(HerLang.tr("НОВАЯ", "NEW"));
                pillTag.setTextColor(theme.primaryAccent);

                List<String> bullets = new ArrayList<>(res.changelogItems);
                if (bullets.isEmpty() && !res.notes.isEmpty()) {
                    for (String line : res.notes.split("\\r?\\n")) {
                        String cl = line.trim();
                        if (cl.startsWith("-") || cl.startsWith("*")) cl = cl.substring(1).trim();
                        if (!cl.isEmpty()) bullets.add(cl);
                    }
                }
                if (!bullets.isEmpty()) {
                    TextView nh = new TextView(act);
                    nh.setText(HerLang.trFmt("Что нового в v%s", "What's new in v%s", res.latestVersion));
                    nh.setTextSize(13f);
                    nh.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                    nh.setTextColor(theme.textPrimary);
                    nh.setPadding(0, 0, 0, Math.round(6 * d));
                    notesBox.addView(nh);

                    int cap = Math.min(bullets.size(), 8);
                    for (int i = 0; i < cap; i++) {
                        TextView bTv = new TextView(act);
                        bTv.setText("•  " + bullets.get(i));
                        bTv.setTextSize(12.5f);
                        bTv.setLineSpacing(0f, 1.18f);
                        bTv.setTextColor(theme.textSecondary);
                        bTv.setPadding(0, Math.round(2 * d), 0, Math.round(3 * d));
                        notesBox.addView(bTv);
                    }
                    if (!res.sha256.isEmpty() && res.sha256.length() >= 14) {
                        TextView shaTv = new TextView(act);
                        shaTv.setText("SHA-256: " + res.sha256.substring(0, 16) + "...");
                        shaTv.setTextSize(11f);
                        shaTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                        shaTv.setTextColor(theme.primaryAccent);
                        shaTv.setPadding(0, Math.round(6 * d), 0, 0);
                        notesBox.addView(shaTv);
                    }
                    int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.28f);
                    if (bullets.size() > 5) {
                        notesScroll.getLayoutParams().height = maxH;
                    }
                    notesScroll.setVisibility(View.VISIBLE);
                }

                final boolean hasValidSha = isValidSha256(res.sha256);
                final TextView dlBtn = HerMaxSheet.makePillBtn(
                        act, theme,
                        hasValidSha
                                ? HerLang.trFmt("Скачать и установить v%s", "Download & Install v%s", res.latestVersion)
                                : HerLang.tr("ОTA недоступен (нет SHA-256)", "OTA unavailable (missing SHA-256)"),
                        hasValidSha ? 1 : 2, null);
                LinearLayout.LayoutParams dlLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                dlLp.bottomMargin = Math.round(8 * d);
                actionsRow.addView(dlBtn, dlLp);

                LinearLayout secRow = new LinearLayout(act);
                secRow.setOrientation(LinearLayout.HORIZONTAL);
                TextView browserBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Через браузер", "Open in browser"), 0,
                        v -> openDownloadUrl(act, res.downloadUrl));
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                blp.rightMargin = Math.round(8 * d);
                secRow.addView(browserBtn, blp);
                secRow.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Позже", "Later"), 2, v -> dlg.dismiss()),
                        new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                actionsRow.addView(secRow);

                final boolean[] busy = {false};
                final Uri[] readyApk = {null};
                dlBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    if (readyApk[0] != null) {
                        launchApkInstaller(act, readyApk[0], res.downloadUrl);
                        return;
                    }
                    if (busy[0]) return;
                    busy[0] = true;
                    dlBtn.setAlpha(0.65f);
                    dlBtn.setText(HerLang.tr("Загрузка пакета...", "Downloading package..."));
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.update(0.02f, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x24000000);
                    HerMaxSheet.showFloatingBanner(act, HerLang.tr("Обновление HerTok v", "Updating HerTok v") + res.latestVersion,
                            HerLang.tr("Подключение к серверу...", "Connecting to server..."), HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, 1);

                    downloadAndVerifyApkAsync(act, res, new DownloadProgressCb() {
                        @Override
                        public void onProgress(int pct, String status) {
                            HerMaxSheet.showFloatingBanner(act, "HerTok v" + res.latestVersion,
                                    status, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, Math.max(1, Math.min(99, pct)));
                            if (dlg.isShowing() && !act.isFinishing()) {
                                progressBar.update(pct / 100f, theme.primaryAccent,
                                        (theme.textSecondary & 0x00FFFFFF) | 0x24000000);
                                stateSub.setText(status);
                                pillTag.setText(pct + "%");
                            }
                        }

                        @Override
                        public void onDone(boolean ok, String message, Uri apkUri, String computedSha) {
                            busy[0] = false;
                            HerMaxSheet.showFloatingBanner(act,
                                    ok ? HerLang.trFmt("HerTok v%s готов к установке", "HerTok v%s ready to install", res.latestVersion)
                                            : HerLang.tr("Ошибка обновления", "Update error"),
                                    message,
                                    ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                                    ok ? 100 : -1);
                            if (dlg.isShowing() && !act.isFinishing()) {
                                dlBtn.setAlpha(1f);
                                if (ok && apkUri != null) {
                                    readyApk[0] = apkUri;
                                    int okCol = theme.isIosGlass() ? 0xFF34C759 : 0xFF22C55E;
                                    progressBar.update(1f, okCol, (okCol & 0x00FFFFFF) | 0x24000000);
                                    stateSub.setText(message);
                                    pillTag.setText(HerLang.tr("ГОТОВО", "READY"));
                                    pillTag.setTextColor(okCol);
                                    dlBtn.setText(HerLang.trFmt("Установить HerTok v%s", "Install HerTok v%s", res.latestVersion));
                                    launchApkInstaller(act, apkUri, res.downloadUrl);
                                } else {
                                    progressBar.setVisibility(View.GONE);
                                    stateSub.setText(message);
                                    pillTag.setText(HerLang.tr("СБОЙ", "FAILED"));
                                    pillTag.setTextColor(0xFFEF4444);
                                    dlBtn.setText(HerLang.tr("Повторить скачивание", "Retry download"));
                                }
                            } else if (ok && apkUri != null) {
                                launchApkInstaller(act, apkUri, res.downloadUrl);
                            }
                        }
                    });
                });
            });
        };

        runCheckHolder[0].run();
        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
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

    public static boolean isValidSha256(String sha) {
        if (sha == null || sha.length() != 64) return false;
        for (int i = 0; i < 64; i++) {
            char c = sha.charAt(i);
            boolean hex = (c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F');
            if (!hex) return false;
        }
        return true;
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
        int val = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') val = val * 10 + (c - '0');
            else break;
        }
        return val;
    }
}
