/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.widget.Toast;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.Video;
import com.ss.android.ugc.aweme.feed.model.VideoUrlModel;
import com.ss.android.ugc.aweme.music.model.Music;
import com.ss.android.ugc.aweme.profile.model.User;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Watermark-free media stream tracker and MediaStore saver (hertok_* -> Movies/HerTok, Pictures/HerTok, Music/HerTok).
 * (All Rights Reserved, @dlz10.xyz)
 */
public final class HerTokDownloader {
    public static final String FILE_PREFIX = "hertok_";
    public static final String FOLDER_NAME = "HerTok";

    public static final class CapturedMedia {
        public final String aid;
        public final String author;
        public final String title;
        public final String videoUrl;
        public final String audioUrl;
        public final long capturedAtMs;

        CapturedMedia(String aid, String author, String title, String videoUrl, String audioUrl) {
            this.aid = aid;
            this.author = author;
            this.title = title;
            this.videoUrl = videoUrl;
            this.audioUrl = audioUrl;
            this.capturedAtMs = System.currentTimeMillis();
        }
    }

    public interface DownloadCallback {
        void onResult(boolean ok, String message);
    }

    private static final int MAX_CACHE = 32;
    private static final ExecutorService IO_EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static final Map<String, CapturedMedia> RECENT_MEDIA =
            Collections.synchronizedMap(new LinkedHashMap<String, CapturedMedia>(MAX_CACHE, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CapturedMedia> eldest) {
                    return size() > MAX_CACHE;
                }
            });

    private static volatile CapturedMedia sLatest;

    private HerTokDownloader() {}

    public static void indexAweme(Aweme aweme) {
        if (aweme == null) return;
        try {
            String aid = safeStr(aweme.getAid());
            if (aid.isEmpty()) aid = String.valueOf(System.currentTimeMillis());
            String author = "user";
            User u = aweme.getAuthor();
            if (u != null) {
                String handle = safeStr(u.getUniqueId());
                if (handle.isEmpty()) handle = safeStr(u.getNickname());
                if (!handle.isEmpty()) author = sanitizeSlug(handle);
            }
            String desc = safeStr(aweme.getDesc());
            HerSponsorSkip.indexCaption(aid, desc);
            String vUrl = extractBestVideoUrl(aweme.getVideo());
            String aUrl = extractMusicUrl(aweme.getMusic());
            if (!vUrl.isEmpty() || !aUrl.isEmpty()) {
                CapturedMedia item = new CapturedMedia(aid, author, desc, vUrl, aUrl);
                RECENT_MEDIA.put(aid, item);
                sLatest = item;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void observeVideoStream(Video video, VideoUrlModel urlModel) {
        if (video == null) return;
        try {
            String vUrl = firstUrl(urlModel);
            if (vUrl.isEmpty()) vUrl = extractBestVideoUrl(video);
            if (vUrl.isEmpty()) return;
            String key = "vid_" + Integer.toHexString(System.identityHashCode(video));
            CapturedMedia prev = sLatest;
            String aid = (prev != null && vUrl.equals(prev.videoUrl)) ? prev.aid : key;
            String author = (prev != null && vUrl.equals(prev.videoUrl)) ? prev.author : "feed";
            String title = (prev != null && vUrl.equals(prev.videoUrl)) ? prev.title : "Видео из ленты";
            String audio = (prev != null) ? prev.audioUrl : "";
            CapturedMedia item = new CapturedMedia(aid, author, title, vUrl, audio);
            RECENT_MEDIA.put(key, item);
            sLatest = item;
        } catch (Throwable ignored) {
        }
    }

    public static List<CapturedMedia> getRecentMedia() {
        synchronized (RECENT_MEDIA) {
            List<CapturedMedia> list = new ArrayList<>(RECENT_MEDIA.values());
            Collections.reverse(list);
            return list;
        }
    }

    public static CapturedMedia getLatest() {
        return sLatest;
    }

    public static String extractBestVideoUrl(Video video) {
        if (video == null) return "";
        String url = firstUrl(video.getPlayAddrH264());
        if (url.isEmpty()) url = firstUrl(video.getPlayAddr());
        if (url.isEmpty()) url = firstUrl(video.getPlayAddrBytevc1());
        return url;
    }

    public static String extractMusicUrl(Music music) {
        if (music == null) return "";
        return firstUrl(music.getPlayUrl());
    }

    public static String firstUrl(UrlModel model) {
        if (model == null) return "";
        List<String> urls = model.getUrlList();
        if (urls == null) return "";
        for (String u : urls) {
            if (u != null && u.startsWith("http")) return u;
        }
        return "";
    }

    public static void downloadMediaAsync(
            Context ctx,
            String urlStr,
            boolean isAudio,
            String slug,
            DownloadCallback callback) {
        enqueueDownload(ctx, urlStr, isAudio, false, slug, callback);
    }

    public static void downloadImageAsync(
            Context ctx,
            String urlStr,
            String slug,
            DownloadCallback callback) {
        enqueueDownload(ctx, urlStr, false, true, slug, callback);
    }

    private static void enqueueDownload(
            Context ctx,
            String urlStr,
            boolean isAudio,
            boolean isImage,
            String slug,
            DownloadCallback callback) {
        if (ctx == null || urlStr == null || urlStr.isEmpty()) {
            notifyResult(ctx, callback, false, "Поток медиа ещё не захвачен");
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO_EXEC.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(urlStr);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) HerTok/2.0");
                int code = conn.getResponseCode();
                if (code < 200 || code >= 400) {
                    notifyResult(app, callback, false, "HTTP " + code);
                    return;
                }

                String ctype = conn.getContentType();
                String ext;
                String mime;
                if (isAudio) {
                    ext = ".mp3";
                    mime = "audio/mpeg";
                } else if (isImage) {
                    String low = ((ctype != null ? ctype : "") + " " + urlStr).toLowerCase();
                    if (low.contains("webp")) {
                        ext = ".webp";
                        mime = "image/webp";
                    } else if (low.contains("gif")) {
                        ext = ".gif";
                        mime = "image/gif";
                    } else if (low.contains("png")) {
                        ext = ".png";
                        mime = "image/png";
                    } else {
                        ext = ".jpg";
                        mime = "image/jpeg";
                    }
                } else {
                    ext = ".mp4";
                    mime = "video/mp4";
                }
                String cleanSlug = sanitizeSlug(slug);
                if (cleanSlug.isEmpty()) cleanSlug = String.valueOf(System.currentTimeMillis() / 1000L);
                String fileName = FILE_PREFIX + cleanSlug + "_" + (System.currentTimeMillis() % 100000L) + ext;

                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384)) {
                    String savedDesc = writeToPublicMedia(app, in, fileName, mime, isAudio, isImage);
                    notifyResult(app, callback, true, "Сохранено: " + savedDesc);
                }
            } catch (Throwable t) {
                notifyResult(app, callback, false, "Ошибка: " + t.getMessage());
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String writeToPublicMedia(
            Context ctx,
            InputStream in,
            String fileName,
            String mime,
            boolean isAudio,
            boolean isImage) throws Exception {
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = ctx.getContentResolver();
            Uri collection;
            String baseDir;
            if (isAudio) {
                collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                baseDir = Environment.DIRECTORY_MUSIC;
            } else if (isImage) {
                collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                baseDir = Environment.DIRECTORY_PICTURES;
            } else {
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
                baseDir = Environment.DIRECTORY_MOVIES;
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, baseDir + "/" + FOLDER_NAME);
            cv.put(MediaStore.MediaColumns.IS_PENDING, 1);

            Uri itemUri = cr.insert(collection, cv);
            if (itemUri == null) throw new IllegalStateException("MediaStore insert returned null");
            try (OutputStream out = cr.openOutputStream(itemUri)) {
                if (out == null) throw new IllegalStateException("Cannot open MediaStore stream");
                copyStream(in, out);
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.MediaColumns.IS_PENDING, 0);
            cr.update(itemUri, done, null, null);
            return baseDir + "/" + FOLDER_NAME + "/" + fileName;
        }

        String envDir = isAudio
                ? Environment.DIRECTORY_MUSIC
                : (isImage ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_MOVIES);
        File dir = new File(Environment.getExternalStoragePublicDirectory(envDir), FOLDER_NAME);
        if (!dir.exists() && !dir.mkdirs()) {
            dir = new File(ctx.getExternalFilesDir(envDir), FOLDER_NAME);
            dir.mkdirs();
        }
        File outFile = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            copyStream(in, fos);
        }
        MediaScannerConnection.scanFile(ctx, new String[] {outFile.getAbsolutePath()}, new String[] {mime}, null);
        return outFile.getAbsolutePath();
    }

    private static void copyStream(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) out.write(buf, 0, n);
        }
        out.flush();
    }

    private static void notifyResult(Context ctx, DownloadCallback cb, boolean ok, String msg) {
        MAIN.post(() -> {
            if (cb != null) cb.onResult(ok, msg);
            if (ctx != null) Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
        });
    }

    private static String safeStr(String s) {
        return s == null ? "" : s.trim();
    }

    private static String sanitizeSlug(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < raw.length() && sb.length() < 24; i++) {
            char c = raw.charAt(i);
            if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_') {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
