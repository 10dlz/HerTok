/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.AwemeStatistics;
import com.ss.android.ugc.aweme.feed.model.PhotoModeImageInfo;
import com.ss.android.ugc.aweme.feed.model.PhotoModeImageUrlModel;
import com.ss.android.ugc.aweme.feed.model.Video;
import com.ss.android.ugc.aweme.feed.model.VideoUrlModel;
import com.ss.android.ugc.aweme.music.model.Music;
import com.ss.android.ugc.aweme.profile.model.User;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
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
 * Watermark-free video, MP3 audio, batch photo-mode downloader, clean frame capture, and X-Ray metadata index.
 */
public final class HerTokDownloader {
    public static final String FILE_PREFIX = "hertok_";
    public static final String FOLDER_NAME = "HerTok";

    public static final class CapturedMedia {
        public final String aid;
        public final String author;
        public final String handle;
        public final String title;
        public final String videoUrl;
        public final String audioUrl;
        public final String coverUrl;
        public final List<String> photoUrls;
        public final int durationSec;
        public final int width;
        public final int height;
        public final long likes;
        public final long comments;
        public final long createdSec;
        public final String regionIso;
        public final long capturedAtMs;

        CapturedMedia(
                String aid,
                String author,
                String handle,
                String title,
                String videoUrl,
                String audioUrl,
                String coverUrl,
                List<String> photoUrls,
                int durationSec,
                int width,
                int height,
                long likes,
                long comments,
                long createdSec,
                String regionIso) {
            this.aid = aid;
            this.author = author;
            this.handle = handle == null ? "" : handle;
            this.title = title;
            this.videoUrl = videoUrl;
            this.audioUrl = audioUrl;
            this.coverUrl = coverUrl == null ? "" : coverUrl;
            this.photoUrls = photoUrls == null ? Collections.emptyList() : Collections.unmodifiableList(photoUrls);
            this.durationSec = durationSec;
            this.width = width;
            this.height = height;
            this.likes = likes;
            this.comments = comments;
            this.createdSec = createdSec;
            this.regionIso = regionIso == null ? "" : regionIso;
            this.capturedAtMs = System.currentTimeMillis();
        }
    }

    public interface DownloadCallback {
        void onResult(boolean ok, String message);
    }

    private static final int MAX_CACHE = 40;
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
            String handle = "";
            User u = aweme.getAuthor();
            if (u != null) {
                handle = safeStr(HerTokBadges.stripMarkers(u.getUniqueId()));
                String nick = safeStr(HerTokBadges.stripMarkers(u.getNickname()));
                if (!handle.isEmpty()) author = sanitizeSlug(handle);
                else if (!nick.isEmpty()) author = sanitizeSlug(nick);
            }
            String desc = safeStr(aweme.getDesc());
            HerSegmentSkip.indexCaption(aid, desc);
            Video vid = aweme.getVideo();
            String vUrl = extractBestVideoUrl(vid);
            String aUrl = extractMusicUrl(aweme.getMusic());
            String cover = vid != null ? firstUrl(vid.getCover()) : "";
            int durSec = 0;
            int w = 0;
            int h = 0;
            if (vid != null) {
                int rawDur = vid.getDuration();
                durSec = rawDur > 1000 ? Math.round(rawDur / 1000f) : rawDur;
                w = vid.getWidth();
                h = vid.getHeight();
            }
            long likes = 0L;
            long cmts = 0L;
            try {
                AwemeStatistics st = aweme.getStatistics();
                if (st != null) {
                    likes = st.getDiggCount();
                    cmts = st.getCommentCount();
                }
            } catch (Throwable ignored) {
            }
            long ct = aweme.getCreateTime();
            if (ct > 100000000000L) ct /= 1000L;

            List<String> photos = extractPhotoUrls(aweme.getPhotoModeImageInfo());
            String region = "";
            try {
                Method m = aweme.getClass().getMethod("getRegion");
                Object reg = m.invoke(aweme);
                if (reg instanceof String) region = ((String) reg).trim();
            } catch (Throwable ignored) {
            }

            if (!vUrl.isEmpty() || !aUrl.isEmpty() || !photos.isEmpty()) {
                CapturedMedia item = new CapturedMedia(
                        aid, author, handle, desc, vUrl, aUrl, cover, photos, durSec, w, h, likes, cmts, ct, region);
                RECENT_MEDIA.put(aid, item);
                sLatest = item;
            }
        } catch (Throwable ignored) {
        }
    }

    public static void markAidActive(String aid) {
        if (aid == null || aid.isEmpty()) return;
        CapturedMedia m = RECENT_MEDIA.get(aid);
        if (m != null) {
            sLatest = m;
            HerTokHistory.recordWatched(m);
        }
    }

    public static CapturedMedia findByAid(String aid) {
        return aid == null ? null : RECENT_MEDIA.get(aid);
    }

    public static void observeVideoStream(Video video, VideoUrlModel urlModel) {
        if (video == null) return;
        try {
            String vUrl = firstUrl(urlModel);
            if (vUrl.isEmpty()) vUrl = extractBestVideoUrl(video);
            if (vUrl.isEmpty()) return;
            String key = "vid_" + Integer.toHexString(System.identityHashCode(video));
            CapturedMedia prev = sLatest;
            boolean same = prev != null && vUrl.equals(prev.videoUrl);
            if (same) return;
            int rawDur = video.getDuration();
            int durSec = rawDur > 1000 ? Math.round(rawDur / 1000f) : rawDur;
            CapturedMedia item = new CapturedMedia(
                    prev != null ? prev.aid : key,
                    prev != null ? prev.author : "feed",
                    prev != null ? prev.handle : "",
                    prev != null ? prev.title : "Видео из ленты",
                    vUrl,
                    prev != null ? prev.audioUrl : "",
                    firstUrl(video.getCover()),
                    prev != null ? prev.photoUrls : Collections.emptyList(),
                    durSec > 0 ? durSec : (prev != null ? prev.durationSec : 0),
                    video.getWidth(),
                    video.getHeight(),
                    prev != null ? prev.likes : 0L,
                    prev != null ? prev.comments : 0L,
                    prev != null ? prev.createdSec : 0L,
                    prev != null ? prev.regionIso : "");
            RECENT_MEDIA.put(key, item);
            sLatest = item;
        } catch (Throwable ignored) {
        }
    }

    private static List<String> extractPhotoUrls(PhotoModeImageInfo info) {
        List<String> out = new ArrayList<>();
        if (info == null) return out;
        try {
            List<PhotoModeImageUrlModel> imgs = info.getImageList();
            if (imgs == null) return out;
            for (PhotoModeImageUrlModel m : imgs) {
                if (m == null) continue;
                String u = firstUrl(m.displayImageNoWatermark);
                if (u.isEmpty()) u = firstUrl(m.userWatermarkImage);
                if (u.isEmpty()) u = firstUrl(m.ownerWatermarkImage);
                if (!u.isEmpty()) out.add(u);
            }
        } catch (Throwable ignored) {
        }
        return out;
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
            Context ctx, String urlStr, boolean isAudio, String slug, DownloadCallback callback) {
        enqueueDownload(ctx, urlStr, isAudio, false, slug, callback);
    }

    public static void downloadImageAsync(Context ctx, String urlStr, String slug, DownloadCallback callback) {
        enqueueDownload(ctx, urlStr, false, true, slug, callback);
    }

    public static void downloadAllPhotosAsync(Context ctx, CapturedMedia media, DownloadCallback callback) {
        if (ctx == null || media == null || media.photoUrls.isEmpty()) {
            notifyResult(ctx, callback, false, "В этом посте нет фото-слайдшоу");
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO_EXEC.execute(() -> {
            int okCnt = 0;
            int total = media.photoUrls.size();
            for (int i = 0; i < total; i++) {
                String u = media.photoUrls.get(i);
                try {
                    String slug = (media.author.isEmpty() ? "slide" : media.author) + "_p" + (i + 1);
                    if (downloadSingleSync(app, u, false, true, slug) != null) okCnt++;
                } catch (Throwable ignored) {
                }
            }
            notifyResult(app, callback, okCnt > 0,
                    "Сохранено фото: " + okCnt + "/" + total + " в " + resolveRelativeFolder(false, true));
        });
    }

    public static void downloadCapturedAsync(
            Context ctx, CapturedMedia media, boolean isAudio, DownloadCallback callback) {
        if (media == null) {
            notifyResult(ctx, callback, false, "Медиапоток ещё не захвачен");
            return;
        }
        String url = isAudio ? media.audioUrl : media.videoUrl;
        String slug = buildMediaSlug(media, isAudio);
        maybeCopyMeta(ctx, media);
        enqueueDownload(ctx, url, isAudio, false, slug, callback);
    }

    public static void captureCleanFrameAsync(Activity act, DownloadCallback callback) {
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof ViewGroup)) return;
        View render = findVideoSurface((ViewGroup) root, 0);
        if (render instanceof TextureView) {
            Bitmap bmp = ((TextureView) render).getBitmap();
            if (bmp != null) {
                saveBitmapAsync(act, bmp, callback);
                return;
            }
        } else if (render instanceof SurfaceView && Build.VERSION.SDK_INT >= 24) {
            Api24Frame.capture((SurfaceView) render, bmp -> {
                if (bmp != null) {
                    saveBitmapAsync(act, bmp, callback);
                } else {
                    fallbackCoverScreenshot(act, callback);
                }
            });
            return;
        }
        fallbackCoverScreenshot(act, callback);
    }

    private static void fallbackCoverScreenshot(Context ctx, DownloadCallback callback) {
        CapturedMedia m = sLatest;
        if (m != null && !m.coverUrl.isEmpty()) {
            downloadImageAsync(ctx, m.coverUrl, (m.author.isEmpty() ? "frame" : m.author) + "_cover", callback);
        } else {
            notifyResult(ctx, callback, false, "Видеокадр не найден — открой ролик");
        }
    }

    private static void saveBitmapAsync(Context ctx, Bitmap bmp, DownloadCallback cb) {
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO_EXEC.execute(() -> {
            try {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.PNG, 100, bos);
                bmp.recycle();
                String slug = FILE_PREFIX + "frame_" + (System.currentTimeMillis() % 100000L) + ".png";
                String saved = writeToPublicMedia(app, new ByteArrayInputStream(bos.toByteArray()), slug, "image/png", false, true);
                notifyResult(app, cb, true, "Кадр сохранён: " + saved);
            } catch (Throwable t) {
                notifyResult(app, cb, false, "Ошибка кадра: " + t.getMessage());
            }
        });
    }

    private static View findVideoSurface(ViewGroup vg, int depth) {
        if (vg == null || depth > 20 || vg.getVisibility() != View.VISIBLE) return null;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if ((c instanceof TextureView || c instanceof SurfaceView)
                    && c.getVisibility() == View.VISIBLE && c.getWidth() > 200 && c.getHeight() > 200) {
                return c;
            }
            if (c instanceof ViewGroup) {
                View found = findVideoSurface((ViewGroup) c, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private interface BitmapCb {
        void onDone(Bitmap bmp);
    }

    private static final class Api24Frame {
        static void capture(SurfaceView sv, BitmapCb cb) {
            try {
                Surface s = sv.getHolder().getSurface();
                if (s == null || !s.isValid() || sv.getWidth() <= 0 || sv.getHeight() <= 0) {
                    cb.onDone(null);
                    return;
                }
                Bitmap bmp = Bitmap.createBitmap(sv.getWidth(), sv.getHeight(), Bitmap.Config.ARGB_8888);
                PixelCopy.request(sv, bmp, res -> cb.onDone(res == PixelCopy.SUCCESS ? bmp : null), MAIN);
            } catch (Throwable ignored) {
                cb.onDone(null);
            }
        }
    }

    private static void enqueueDownload(
            Context ctx, String urlStr, boolean isAudio, boolean isImage, String slug, DownloadCallback callback) {
        if (ctx == null || urlStr == null || urlStr.isEmpty()) {
            notifyResult(ctx, callback, false, "Поток медиа ещё не захвачен");
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO_EXEC.execute(() -> {
            try {
                String savedDesc = downloadSingleSync(app, urlStr, isAudio, isImage, slug);
                if (savedDesc != null) {
                    notifyResult(app, callback, true, "Сохранено: " + savedDesc);
                } else {
                    notifyResult(app, callback, false, "Не удалось скачать медиа");
                }
            } catch (Throwable t) {
                notifyResult(app, callback, false, "Ошибка: " + t.getMessage());
            }
        });
    }

    private static String downloadSingleSync(
            Context app, String urlStr, boolean isAudio, boolean isImage, String slug) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(30000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) HerTok/" + HerTokUpdater.CURRENT_VERSION);
            int code = conn.getResponseCode();
            if (code < 200 || code >= 400) {
                throw new RuntimeException("HTTP " + code);
            }

            String ctype = conn.getContentType();
            String ext;
            String mime;
            if (isAudio) {
                ext = ".mp3";
                mime = "audio/mpeg";
            } else if (isImage) {
                String low = ((ctype != null ? ctype : "") + " " + urlStr).toLowerCase();
                if (low.contains("webp")) { ext = ".webp"; mime = "image/webp"; }
                else if (low.contains("gif")) { ext = ".gif"; mime = "image/gif"; }
                else if (low.contains("png")) { ext = ".png"; mime = "image/png"; }
                else { ext = ".jpg"; mime = "image/jpeg"; }
            } else {
                ext = ".mp4";
                mime = "video/mp4";
            }
            String fileName = buildFormattedFileName(urlStr, slug, ext);
            maybeCopyMetaForUrl(app, urlStr);

            try (InputStream in = new BufferedInputStream(conn.getInputStream(), 16384)) {
                return writeToPublicMedia(app, in, fileName, mime, isAudio, isImage);
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static String buildMediaSlug(CapturedMedia media, boolean isAudio) {
        String authorPart = !media.handle.isEmpty() ? sanitizeSlug(media.handle) : sanitizeSlug(media.author);
        if (authorPart.isEmpty()) authorPart = "user";
        String idPart = media.aid != null && media.aid.length() > 8
                ? media.aid.substring(media.aid.length() - 8) : (media.aid != null ? media.aid : "");
        return isAudio ? (authorPart + "_" + idPart + "_audio") : (authorPart + "_" + idPart);
    }

    private static String buildFormattedFileName(String urlStr, String slug, String ext) {
        String cleanSlug = sanitizeSlug(slug);
        String tpl = HerTokConfig.getDlNameTemplate();
        String dateStr = new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date());
        CapturedMedia matched = findByUrl(urlStr);
        if (matched != null) {
            String author = !matched.handle.isEmpty() ? sanitizeSlug(matched.handle) : sanitizeSlug(matched.author);
            if (author.isEmpty()) author = "user";
            String shortId = matched.aid != null && matched.aid.length() > 7
                    ? matched.aid.substring(matched.aid.length() - 7) : safeStr(matched.aid);
            if ("author_date".equals(tpl)) {
                String hhmm = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
                return author + "_" + hhmm + ext;
            } else if ("author_id".equals(tpl)) {
                return author + "_" + dateStr + (shortId.isEmpty() ? "" : ("_" + shortId)) + ext;
            }
        }
        if (cleanSlug.isEmpty()) cleanSlug = dateStr;
        return FILE_PREFIX + cleanSlug + "_" + (System.currentTimeMillis() % 100000L) + ext;
    }

    private static CapturedMedia findByUrl(String url) {
        if (url == null || url.isEmpty()) return sLatest;
        if (sLatest != null && (url.equals(sLatest.videoUrl) || url.equals(sLatest.audioUrl) || sLatest.photoUrls.contains(url))) {
            return sLatest;
        }
        synchronized (RECENT_MEDIA) {
            for (CapturedMedia m : RECENT_MEDIA.values()) {
                if (url.equals(m.videoUrl) || url.equals(m.audioUrl) || m.photoUrls.contains(url)) return m;
            }
        }
        return sLatest;
    }

    private static void maybeCopyMetaForUrl(Context ctx, String url) {
        if (!HerTokConfig.isDlCopyMeta()) return;
        maybeCopyMeta(ctx, findByUrl(url));
    }

    private static void maybeCopyMeta(Context ctx, CapturedMedia m) {
        if (!HerTokConfig.isDlCopyMeta() || ctx == null || m == null) return;
        final String author = !m.handle.isEmpty() ? "@" + m.handle : m.author;
        final String text = m.title.isEmpty() ? author : (author + " — " + m.title);
        MAIN.post(() -> {
            try {
                ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HerTok Media", text));
            } catch (Throwable ignored) {
            }
        });
    }

    private static String resolveRelativeFolder(boolean isAudio, boolean isImage) {
        boolean sub = HerTokConfig.isDlSubfolders();
        String leaf = sub ? (isAudio ? "/Audio" : (isImage ? "/Slides" : "/Video")) : "";
        if (HerTokConfig.isDlToDownloads() && Build.VERSION.SDK_INT >= 29) {
            return Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER_NAME + leaf;
        }
        String baseDir = isAudio
                ? Environment.DIRECTORY_MUSIC
                : (isImage ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_MOVIES);
        return baseDir + "/" + FOLDER_NAME + leaf;
    }

    private static String writeToPublicMedia(
            Context ctx, InputStream in, String fileName, String mime, boolean isAudio, boolean isImage) throws Exception {
        String relFolder = resolveRelativeFolder(isAudio, isImage);
        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = ctx.getContentResolver();
            Uri collection;
            if (HerTokConfig.isDlToDownloads()) {
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else if (isAudio) {
                collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else if (isImage) {
                collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else {
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            }
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            cv.put(MediaStore.MediaColumns.RELATIVE_PATH, relFolder);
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
            return relFolder + "/" + fileName;
        }

        String envDir = isAudio
                ? Environment.DIRECTORY_MUSIC
                : (isImage ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_MOVIES);
        String leaf = HerTokConfig.isDlSubfolders() ? (isAudio ? "/Audio" : (isImage ? "/Slides" : "/Video")) : "";
        File dir = new File(Environment.getExternalStoragePublicDirectory(envDir), FOLDER_NAME + leaf);
        if (!dir.exists() && !dir.mkdirs()) {
            dir = new File(ctx.getExternalFilesDir(envDir), FOLDER_NAME + leaf);
            dir.mkdirs();
        }
        File outFile = new File(dir, fileName);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            copyStream(in, fos);
        }
        MediaScannerConnection.scanFile(ctx, new String[]{outFile.getAbsolutePath()}, new String[]{mime}, null);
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
