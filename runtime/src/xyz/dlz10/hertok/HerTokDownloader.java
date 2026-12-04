/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.PixelCopy;
import android.view.Surface;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.AwemeStatistics;
import com.ss.android.ugc.aweme.feed.model.BitRate;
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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Watermark-free video, selectable quality tracks, MP3 audio, batch photo-mode downloader,
 * interactive HerStore-styled download chooser sheet, clean frame capture, and X-Ray metadata index.
 */
public final class HerTokDownloader {
    public static final String FILE_PREFIX = "hertok_";
    public static final String FOLDER_NAME = "HerTok";

    public static final class VideoTrack {
        public final String label;
        public final String codec;
        public final int width;
        public final int height;
        public final int bitrateKbps;
        public final long approxBytes;
        public final List<String> urls;
        public final UrlModel sourceModel;

        public VideoTrack(
                String label,
                String codec,
                int width,
                int height,
                int bitrateKbps,
                long approxBytes,
                List<String> urls,
                UrlModel sourceModel) {
            this.label = label == null ? "HD" : label;
            this.codec = codec == null ? "H.264" : codec;
            this.width = width;
            this.height = height;
            this.bitrateKbps = bitrateKbps;
            this.approxBytes = approxBytes;
            this.urls = urls == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(urls));
            this.sourceModel = sourceModel;
        }
    }

    public static final class CapturedMedia {
        public final String aid;
        public final String author;
        public final String handle;
        public final String title;
        public final String videoUrl;
        public final List<String> videoUrls;
        public final List<VideoTrack> videoTracks;
        public final String audioUrl;
        public final List<String> audioUrls;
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
                List<String> videoUrls,
                List<VideoTrack> videoTracks,
                String audioUrl,
                List<String> audioUrls,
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
            this.videoUrl = videoUrl == null ? "" : videoUrl;
            this.videoUrls = videoUrls == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(videoUrls));
            this.videoTracks = videoTracks == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(videoTracks));
            this.audioUrl = audioUrl == null ? "" : audioUrl;
            this.audioUrls = audioUrls == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(audioUrls));
            this.coverUrl = coverUrl == null ? "" : coverUrl;
            this.photoUrls = photoUrls == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(photoUrls));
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
    private static final ThreadLocal<Boolean> IN_EXTRACT = new ThreadLocal<>();
    private static final Map<Integer, Long> RECENT_VIDEO_OBS =
            Collections.synchronizedMap(new LinkedHashMap<Integer, Long>(32, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Integer, Long> eldest) {
                    return size() > 32;
                }
            });

    private HerTokDownloader() {}

    public static boolean isExtracting() {
        return Boolean.TRUE.equals(IN_EXTRACT.get());
    }

    public static CapturedMedia buildMediaSnapshot(Aweme aweme) {
        if (aweme == null) return null;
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

            int durSec = 0;
            int w = 0;
            int h = 0;
            if (vid != null) {
                int rawDur = vid.getDuration();
                durSec = rawDur > 1000 ? Math.round(rawDur / 1000f) : rawDur;
                w = vid.getWidth();
                h = vid.getHeight();
            }

            List<VideoTrack> tracks = extractVideoTracks(vid, durSec);
            List<String> allVideoUrls = new ArrayList<>();
            for (VideoTrack tr : tracks) {
                for (String uStr : tr.urls) {
                    if (!allVideoUrls.contains(uStr)) allVideoUrls.add(uStr);
                }
            }
            String vUrl = allVideoUrls.isEmpty() ? "" : allVideoUrls.get(0);
            if (!tracks.isEmpty() && tracks.get(0).width > 0 && tracks.get(0).height > 0) {
                w = tracks.get(0).width;
                h = tracks.get(0).height;
            }

            List<String> audioList = extractAudioUrls(aweme.getMusic());
            String aUrl = audioList.isEmpty() ? "" : audioList.get(0);
            String cover = vid != null ? firstUrl(vid.getCover()) : "";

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
                return new CapturedMedia(
                        aid, author, handle, desc, vUrl, allVideoUrls, tracks,
                        aUrl, audioList, cover, photos, durSec, w, h, likes, cmts, ct, region);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static void indexAweme(Aweme aweme) {
        CapturedMedia item = buildMediaSnapshot(aweme);
        if (item != null) {
            RECENT_MEDIA.put(item.aid, item);
            sLatest = item;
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
        if (video == null || Boolean.TRUE.equals(IN_EXTRACT.get())) return;
        int vidId = System.identityHashCode(video);
        long now = System.currentTimeMillis();
        Long lastTs = RECENT_VIDEO_OBS.get(vidId);
        if (lastTs != null && (now - lastTs) < 4000L) return;
        RECENT_VIDEO_OBS.put(vidId, now);

        IN_EXTRACT.set(Boolean.TRUE);
        try {
            int rawDur = video.getDuration();
            int durSec = rawDur > 1000 ? Math.round(rawDur / 1000f) : rawDur;
            List<VideoTrack> tracks = extractVideoTracks(video, durSec);
            List<String> vUrls = new ArrayList<>();
            for (VideoTrack tr : tracks) {
                for (String u : tr.urls) {
                    if (!vUrls.contains(u)) vUrls.add(u);
                }
            }
            if (urlModel != null) {
                for (String u : collectCleanUrls(urlModel)) {
                    if (!vUrls.contains(u)) vUrls.add(u);
                }
            }
            String vUrl = vUrls.isEmpty() ? firstUrl(urlModel) : vUrls.get(0);
            if (vUrl.isEmpty()) return;

            String key = "vid_" + Integer.toHexString(vidId);
            CapturedMedia prev = sLatest;
            if (prev != null && vUrl.equals(prev.videoUrl) && !prev.videoTracks.isEmpty()) return;
            if (tracks.isEmpty()) {
                tracks.add(new VideoTrack("Видеопоток HD", "H.264", video.getWidth(), video.getHeight(), 0, 0L, vUrls, urlModel));
            }
            CapturedMedia item = new CapturedMedia(
                    prev != null ? prev.aid : key,
                    prev != null ? prev.author : "feed",
                    prev != null ? prev.handle : "",
                    prev != null ? prev.title : "Видео из ленты",
                    vUrl,
                    vUrls,
                    tracks,
                    prev != null ? prev.audioUrl : "",
                    prev != null ? prev.audioUrls : Collections.emptyList(),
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
        } finally {
            IN_EXTRACT.remove();
        }
    }

    public static UrlModel pickBestH264UrlModel(Video video) {
        if (video == null) return null;
        try {
            List<VideoTrack> tracks = extractVideoTracks(video, 0);
            for (VideoTrack tr : tracks) {
                if (tr.sourceModel != null && !"HEVC".equals(tr.codec) && !tr.urls.isEmpty()) {
                    return tr.sourceModel;
                }
            }
            for (VideoTrack tr : tracks) {
                if (tr.sourceModel != null && !tr.urls.isEmpty()) {
                    return tr.sourceModel;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static List<VideoTrack> extractVideoTracks(Video video, int durationSec) {
        List<VideoTrack> out = new ArrayList<>();
        if (video == null) return out;
        boolean enteredHere = !Boolean.TRUE.equals(IN_EXTRACT.get());
        if (enteredHere) IN_EXTRACT.set(Boolean.TRUE);
        try {
            int rawDur = durationSec > 0 ? durationSec
                    : (video.getDuration() > 1000 ? Math.round(video.getDuration() / 1000f) : video.getDuration());
            Map<String, VideoTrack> dedup = new LinkedHashMap<>();

            // 1. Native watermark-free source if TikTok populated it
            UrlModel noWm = video.getDownloadNoWatermarkAddr();
            List<String> noWmUrls = collectCleanUrls(noWm);
            if (!noWmUrls.isEmpty()) {
                int w = noWm.getWidth() > 0 ? noWm.getWidth() : video.getWidth();
                int h = noWm.getHeight() > 0 ? noWm.getHeight() : video.getHeight();
                String key = "src_" + Math.min(w, h) + "_" + Math.max(w, h);
                dedup.put(key, new VideoTrack(
                        formatQualityLabel(w, h, "Исходник без знака"),
                        "H.264", w, h, 0, noWm.getSize(), noWmUrls, noWm));
            }

            // 2. All bitrate gears via Video.getRawBitRate() (works even when DASH mode hides getBitRate())
            List<BitRate> rawRates = null;
            try { rawRates = video.getRawBitRate(); } catch (Throwable ignored) {}
            if (rawRates == null || rawRates.isEmpty()) {
                try { rawRates = video.getBitRate(); } catch (Throwable ignored) {}
            }
            if (rawRates != null) {
                for (BitRate br : rawRates) {
                    if (br == null) continue;
                    UrlModel pa = br.getPlayAddr();
                    List<String> urls = collectCleanUrls(pa);
                    if (urls.isEmpty()) continue;
                    int bw = br.getVideoWidth() > 0 ? br.getVideoWidth()
                            : (pa != null && pa.getWidth() > 0 ? pa.getWidth() : 0);
                    int bh = br.getVideoHeight() > 0 ? br.getVideoHeight()
                            : (pa != null && pa.getHeight() > 0 ? pa.getHeight() : 0);
                    String gear = safeStr(br.getGearName());
                    if (bw == 0 || bh == 0) {
                        int guessed = inferResFromGear(gear);
                        if (guessed > 0) {
                            bw = guessed;
                            bh = video.getHeight() > video.getWidth() && video.getWidth() > 0
                                    ? Math.round(guessed * ((float) video.getHeight() / video.getWidth()))
                                    : (guessed * 16) / 9;
                        } else {
                            bw = video.getWidth();
                            bh = video.getHeight();
                        }
                    }
                    String codec = br.isBytevc1() > 0 ? "HEVC" : "H.264";
                    int kbps = br.getBitRate() > 0 ? Math.max(1, br.getBitRate() / 1000) : 0;
                    long approx = br.getSize() > 0 ? br.getSize()
                            : (pa != null && pa.getSize() > 0 ? pa.getSize()
                            : (kbps > 0 && rawDur > 0 ? ((long) kbps * 1000L * rawDur) / 8L : 0L));
                    String lbl = formatQualityLabel(bw, bh, gear);
                    int minDim = Math.min(bw, bh);
                    String key = codec + "_" + (minDim > 0 ? minDim : gear);
                    VideoTrack prev = dedup.get(key);
                    if (prev == null || kbps > prev.bitrateKbps) {
                        List<String> merged = mergeUnique(urls, prev != null ? prev.urls : null);
                        dedup.put(key, new VideoTrack(lbl, codec, bw, bh, kbps, approx, merged, pa));
                    } else {
                        List<String> merged = mergeUnique(prev.urls, urls);
                        dedup.put(key, new VideoTrack(prev.label, prev.codec, prev.width, prev.height,
                                prev.bitrateKbps, prev.approxBytes, merged, prev.sourceModel));
                    }
                }
            }

            // 3. Direct playback URLs (H.264 / default / ByteVC1)
            addUrlModelTrack(dedup, video.getPlayAddrH264(), "H.264", video, rawDur);
            addUrlModelTrack(dedup, video.getPlayAddr(), "H.264", video, rawDur);
            addUrlModelTrack(dedup, video.getPlayAddrBytevc1(), "HEVC", video, rawDur);

            out.addAll(dedup.values());
            Collections.sort(out, new Comparator<VideoTrack>() {
                @Override
                public int compare(VideoTrack a, VideoTrack b) {
                    int ra = resScore(a);
                    int rb = resScore(b);
                    if (ra != rb) return Integer.compare(rb, ra);
                    int ca = "HEVC".equals(a.codec) ? 1 : 0;
                    int cb = "HEVC".equals(b.codec) ? 1 : 0;
                    if (ca != cb) return Integer.compare(ca, cb);
                    return Integer.compare(b.bitrateKbps, a.bitrateKbps);
                }

                private int resScore(VideoTrack t) {
                    int m = Math.min(t.width, t.height);
                    return m > 0 ? m : inferResFromGear(t.label);
                }
            });

            // 4. Last resort fallback if still empty
            if (out.isEmpty()) {
                UrlModel dl = video.getDownloadAddr();
                List<String> fb = collectHttpUrls(dl);
                if (fb.isEmpty()) fb = collectHttpUrls(video.getPlayAddr());
                if (!fb.isEmpty()) {
                    out.add(new VideoTrack(
                            formatQualityLabel(video.getWidth(), video.getHeight(), "Стандарт"),
                            "H.264", video.getWidth(), video.getHeight(), 0,
                            dl != null ? dl.getSize() : 0L, fb, dl));
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (enteredHere) IN_EXTRACT.remove();
        }
        return out;
    }

    private static void addUrlModelTrack(
            Map<String, VideoTrack> dedup, UrlModel um, String codec, Video video, int rawDur) {
        if (um == null) return;
        List<String> urls = collectCleanUrls(um);
        if (urls.isEmpty()) return;
        int w = um.getWidth() > 0 ? um.getWidth() : video.getWidth();
        int h = um.getHeight() > 0 ? um.getHeight() : video.getHeight();
        long sz = um.getSize();
        int kbps = sz > 0 && rawDur > 0 ? (int) ((sz * 8L) / (rawDur * 1000L)) : 0;
        String key = codec + "_" + Math.min(w, h);
        if (!dedup.containsKey(key)) {
            dedup.put(key, new VideoTrack(formatQualityLabel(w, h, "Видеопоток"), codec, w, h, kbps, sz, urls, um));
        } else {
            VideoTrack prev = dedup.get(key);
            dedup.put(key, new VideoTrack(prev.label, prev.codec, prev.width, prev.height,
                    prev.bitrateKbps, prev.approxBytes > 0 ? prev.approxBytes : sz,
                    mergeUnique(prev.urls, urls), prev.sourceModel));
        }
    }

    private static List<String> mergeUnique(List<String> a, List<String> b) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (a != null) set.addAll(a);
        if (b != null) set.addAll(b);
        return new ArrayList<>(set);
    }

    private static int inferResFromGear(String s) {
        if (s == null) return 0;
        String low = s.toLowerCase(Locale.ROOT);
        if (low.contains("1080")) return 1080;
        if (low.contains("720")) return 720;
        if (low.contains("540")) return 540;
        if (low.contains("480")) return 480;
        if (low.contains("360")) return 360;
        return 0;
    }

    private static String formatQualityLabel(int w, int h, String fallback) {
        int m = Math.min(w, h);
        if (m <= 0) m = inferResFromGear(fallback);
        if (m >= 1000) return "1080p Full HD";
        if (m >= 700) return "720p HD";
        if (m >= 500) return "540p";
        if (m >= 440) return "480p SD";
        if (m >= 300) return "360p";
        String f = safeStr(fallback);
        if (!f.isEmpty() && !f.startsWith("normal_")) return f;
        return "HD Без знака";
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
        List<VideoTrack> tracks = extractVideoTracks(video, 0);
        if (!tracks.isEmpty() && !tracks.get(0).urls.isEmpty()) {
            return tracks.get(0).urls.get(0);
        }
        String url = firstUrl(video.getPlayAddrH264());
        if (url.isEmpty()) url = firstUrl(video.getPlayAddr());
        if (url.isEmpty()) url = firstUrl(video.getPlayAddrBytevc1());
        return url;
    }

    public static String extractMusicUrl(Music music) {
        List<String> urls = extractAudioUrls(music);
        return urls.isEmpty() ? "" : urls.get(0);
    }

    public static List<String> extractAudioUrls(Music music) {
        LinkedHashSet<String> set = new LinkedHashSet<>();
        if (music == null) return Collections.emptyList();
        try {
            set.addAll(collectHttpUrls(music.getPlayUrl()));
            set.addAll(collectHttpUrls(music.getReuseAudioPlayUrl()));
        } catch (Throwable ignored) {
        }
        return new ArrayList<>(set);
    }

    public static List<String> collectCleanUrls(UrlModel model) {
        List<String> all = collectHttpUrls(model);
        if (all.isEmpty()) return all;
        List<String> clean = new ArrayList<>(all.size());
        for (String u : all) {
            if (!u.contains("watermark=1")) clean.add(u);
        }
        return clean;
    }

    public static List<String> collectHttpUrls(UrlModel model) {
        if (model == null) return Collections.emptyList();
        List<String> urls = model.getUrlList();
        if (urls == null || urls.isEmpty()) return Collections.emptyList();
        List<String> out = new ArrayList<>(urls.size());
        for (String u : urls) {
            if (u != null && u.startsWith("http") && !out.contains(u)) out.add(u);
        }
        return out;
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

    // ---- HerStore Download Options & Quality Chooser Modal ----

    public static void showDownloadChooserSheet(Activity act) {
        showDownloadChooserSheet(act, null, null);
    }

    public static void showDownloadChooserSheet(Activity act, Aweme directAweme, Runnable nativeSaveFallback) {
        if (act == null || act.isFinishing()) return;
        CapturedMedia media = directAweme != null ? buildMediaSnapshot(directAweme) : null;
        if (media == null) media = getLatest();
        if (directAweme != null && media != null) {
            RECENT_MEDIA.put(media.aid, media);
            sLatest = media;
        }

        final CapturedMedia target = media;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        // HerStore eyebrow pill
        TextView eyebrow = makeEyebrowBadge(act, theme, "HERTOK DOWNLOAD · БЕЗ ВОДЯНОГО ЗНАКА", d);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.bottomMargin = Math.round(6 * d);
        sheet.addView(eyebrow, elp);

        String handleLabel = target != null && !target.handle.isEmpty()
                ? ("@" + target.handle)
                : (target != null && !target.author.isEmpty() ? target.author : "Текущий ролик");
        String cap = target != null && !target.title.isEmpty()
                ? (target.title.length() > 74 ? target.title.substring(0, 74) + "..." : target.title)
                : "Выбери качество видео, аудио или режим сохранения";
        HerMaxSheet.addHeader(sheet, theme, "Скачать без знака · " + handleLabel, cap);

        // HerStore-style monospace meta tags strip
        if (target != null) {
            LinearLayout tagsRow = new LinearLayout(act);
            tagsRow.setOrientation(LinearLayout.HORIZONTAL);
            tagsRow.setGravity(Gravity.CENTER_VERTICAL);
            if (!target.videoTracks.isEmpty()) {
                VideoTrack top = target.videoTracks.get(0);
                if (top.width > 0 && top.height > 0) {
                    addMetaChip(act, tagsRow, theme, top.width + "×" + top.height, d);
                }
                addMetaChip(act, tagsRow, theme, top.codec, d);
            }
            if (target.durationSec > 0) {
                addMetaChip(act, tagsRow, theme, formatDuration(target.durationSec), d);
            }
            if (!target.photoUrls.isEmpty()) {
                addMetaChip(act, tagsRow, theme, target.photoUrls.size() + " ФОТО", d);
            }
            if (!target.regionIso.isEmpty()) {
                addMetaChip(act, tagsRow, theme, target.regionIso.toUpperCase(Locale.ROOT), d);
            }
            if (tagsRow.getChildCount() > 0) {
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.bottomMargin = Math.round(12 * d);
                sheet.addView(tagsRow, tlp);
            }
        }

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        if (target != null && !target.videoTracks.isEmpty()) {
            addSheetSectionLabel(act, list, theme, "ВИДЕО БЕЗ ВОДЯНОГО ЗНАКА", d);
            int maxTracks = Math.min(target.videoTracks.size(), 5);
            for (int i = 0; i < maxTracks; i++) {
                final VideoTrack tr = target.videoTracks.get(i);
                final boolean best = (i == 0);
                StringBuilder title = new StringBuilder(tr.label).append(" · ").append(tr.codec);
                if (best) title.append(" · Лучшее");
                StringBuilder sub = new StringBuilder();
                if (tr.width > 0 && tr.height > 0) sub.append(tr.width).append("×").append(tr.height);
                if (tr.bitrateKbps > 0) {
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(tr.bitrateKbps).append(" кбит/с");
                }
                if (tr.approxBytes > 0L) {
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(String.format(Locale.US, "~%.1f МБ", tr.approxBytes / 1048576.0));
                }
                if (sub.length() == 0) sub.append("Чистый поток MP4");

                addChooserRow(list, d, HerMaxSheet.buildActionRow(
                        act, theme,
                        HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                        theme.categoryBg[0], theme.categoryFg[0],
                        title.toString(),
                        sub.toString(),
                        () -> {
                            dlg.dismiss();
                            String qTag = "_" + sanitizeSlug(tr.label.replace(" ", ""));
                            maybeCopyMeta(act, target);
                            Toast.makeText(act, "Скачиваем " + tr.label + " без знака...", Toast.LENGTH_SHORT).show();
                            downloadMediaUrlsAsync(act, tr.urls, false, buildMediaSlug(target, false) + qTag, null);
                        }));
            }
        } else if (target == null || target.photoUrls.isEmpty()) {
            addSheetSectionLabel(act, list, theme, "ВИДЕО БЕЗ ВОДЯНОГО ЗНАКА", d);
            addChooserRow(list, d, HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.categoryBg[0], theme.categoryFg[0],
                    "Скачать текущее видео",
                    "Сначала открой или пролистай ролик в ленте",
                    () -> {
                        dlg.dismiss();
                        Toast.makeText(act, "Видеопоток ещё не захвачен — пролистай на ролик", Toast.LENGTH_SHORT).show();
                    }));
        }

        addSheetSectionLabel(act, list, theme, "ЗВУК, ФОТО И ИНСТРУМЕНТЫ", d);

        final List<String> audioUrls = target != null ? target.audioUrls : Collections.<String>emptyList();
        addChooserRow(list, d, HerMaxSheet.buildActionRow(
                act, theme,
                HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                theme.categoryBg[1], theme.categoryFg[1],
                "Только звук (MP3)",
                !audioUrls.isEmpty() ? "Оригинальная аудиодорожка без видео" : "Звуковая дорожка не найдена",
                () -> {
                    dlg.dismiss();
                    if (audioUrls.isEmpty()) {
                        Toast.makeText(act, "Аудиодорожка недоступна", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    maybeCopyMeta(act, target);
                    Toast.makeText(act, "Скачиваем аудиодорожку MP3...", Toast.LENGTH_SHORT).show();
                    downloadMediaUrlsAsync(act, audioUrls, true, buildMediaSlug(target, true), null);
                }));

        if (target != null && !target.photoUrls.isEmpty()) {
            addChooserRow(list, d, HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.categoryBg[2], theme.categoryFg[2],
                    "Скачать все фото (" + target.photoUrls.size() + " шт.)",
                    "Оригиналы слайдшоу без водяного знака",
                    () -> {
                        dlg.dismiss();
                        Toast.makeText(act, "Скачиваем " + target.photoUrls.size() + " фото...", Toast.LENGTH_SHORT).show();
                        downloadAllPhotosAsync(act, target, null);
                    }));
        }

        addChooserRow(list, d, HerMaxSheet.buildActionRow(
                act, theme,
                HerMaxShapes.GlyphDrawable.ICON_EYE,
                theme.categoryBg[3], theme.categoryFg[3],
                "Чистый кадр (PNG)",
                "Скриншот видеоповерхности без интерфейса",
                () -> {
                    dlg.dismiss();
                    captureCleanFrameAsync(act, null);
                }));

        if (nativeSaveFallback != null) {
            addChooserRow(list, d, HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    theme.categoryBg[4], theme.categoryFg[4],
                    "Штатное сохранение TikTok",
                    "Быстрый системный экспорт с подавлением водяного знака",
                    () -> {
                        dlg.dismiss();
                        nativeSaveFallback.run();
                    }));
        }

        scroll.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.56f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (list.getChildCount() > 5) slp.height = maxH;
        sheet.addView(scroll, slp);

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, "Закрыть", 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(10 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static void addChooserRow(LinearLayout list, float d, View row) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(7 * d);
        list.addView(row, lp);
    }

    private static void addSheetSectionLabel(Context ctx, LinearLayout parent, HerTokTheme theme, String text, float d) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(10.5f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLetterSpacing(0.08f);
        tv.setTextColor(theme.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(parent.getChildCount() == 0 ? 2 * d : 8 * d);
        lp.bottomMargin = Math.round(6 * d);
        tv.setPadding(Math.round(2 * d), 0, 0, 0);
        parent.addView(tv, lp);
    }

    private static TextView makeEyebrowBadge(Context ctx, HerTokTheme theme, String label, float d) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setTextColor(theme.primaryAccent);
        tv.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
        tv.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, theme.strokeSubtle, Math.round(8 * d)));
        return tv;
    }

    private static void addMetaChip(Context ctx, LinearLayout row, HerTokTheme theme, String text, float d) {
        TextView chip = new TextView(ctx);
        chip.setText(text);
        chip.setTextSize(10.5f);
        chip.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        chip.setTextColor(theme.textPrimary);
        chip.setPadding(Math.round(8 * d), Math.round(4 * d), Math.round(8 * d), Math.round(4 * d));
        chip.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, Math.round(8 * d)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(6 * d);
        row.addView(chip, lp);
    }

    private static String formatDuration(int sec) {
        int m = sec / 60;
        int s = sec % 60;
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    // ---- Async Media Download API ----

    public static void downloadMediaAsync(
            Context ctx, String urlStr, boolean isAudio, String slug, DownloadCallback callback) {
        enqueueDownload(ctx, urlStr == null || urlStr.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(urlStr),
                isAudio, false, slug, callback);
    }

    public static void downloadMediaUrlsAsync(
            Context ctx, List<String> urls, boolean isAudio, String slug, DownloadCallback callback) {
        enqueueDownload(ctx, urls, isAudio, false, slug, callback);
    }

    public static void downloadImageAsync(Context ctx, String urlStr, String slug, DownloadCallback callback) {
        enqueueDownload(ctx, urlStr == null || urlStr.isEmpty() ? Collections.<String>emptyList() : Collections.singletonList(urlStr),
                false, true, slug, callback);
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
                    if (downloadUrlsSync(app, Collections.singletonList(u), false, true, slug) != null) okCnt++;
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
        List<String> urls = isAudio
                ? (media.audioUrls.isEmpty() && !media.audioUrl.isEmpty() ? Collections.singletonList(media.audioUrl) : media.audioUrls)
                : (media.videoUrls.isEmpty() && !media.videoUrl.isEmpty() ? Collections.singletonList(media.videoUrl) : media.videoUrls);
        String slug = buildMediaSlug(media, isAudio);
        maybeCopyMeta(ctx, media);
        enqueueDownload(ctx, urls, isAudio, false, slug, callback);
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
                String saved = writeToPublicMedia(app, new ByteArrayInputStream(bos.toByteArray()), slug, "image/png", false, true, -1L);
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
            Context ctx, List<String> urls, boolean isAudio, boolean isImage, String slug, DownloadCallback callback) {
        if (ctx == null || urls == null || urls.isEmpty()) {
            notifyResult(ctx, callback, false, "Поток медиа ещё не захвачен");
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        IO_EXEC.execute(() -> {
            try {
                String savedDesc = downloadUrlsSync(app, urls, isAudio, isImage, slug);
                if (savedDesc != null) {
                    notifyResult(app, callback, true, "Сохранено: " + savedDesc);
                } else {
                    notifyResult(app, callback, false, "Не удалось скачать медиа ни с одного зеркала");
                }
            } catch (Throwable t) {
                notifyResult(app, callback, false, "Ошибка скачивания: " + t.getMessage());
            }
        });
    }

    private static HttpURLConnection openMediaConnection(String rawUrl, int maxHops) throws Exception {
        String current = rawUrl;
        for (int hop = 0; hop <= maxHops; hop++) {
            HttpURLConnection conn = (HttpURLConnection) new URL(current).openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(35000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("User-Agent", "com.zhiliaoapp.musically/480003 (Linux; U; Android 14; en)");
            conn.setRequestProperty("Referer", "https://www.tiktok.com/");
            conn.setRequestProperty("Origin", "https://www.tiktok.com");
            conn.setRequestProperty("Accept", "*/*");
            conn.setRequestProperty("Accept-Encoding", "identity");
            int code = conn.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.trim().isEmpty()) {
                    throw new IllegalStateException("Empty redirect HTTP " + code);
                }
                current = new URL(new URL(current), loc.trim()).toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects");
    }

    private static String downloadUrlsSync(
            Context app, List<String> urls, boolean isAudio, boolean isImage, String slug) throws Exception {
        Throwable lastErr = null;
        for (String urlStr : urls) {
            if (urlStr == null || urlStr.isEmpty()) continue;
            HttpURLConnection conn = null;
            try {
                conn = openMediaConnection(urlStr, 5);
                int code = conn.getResponseCode();
                if (code < 200 || code >= 300) {
                    throw new RuntimeException("HTTP " + code);
                }
                String ctype = conn.getContentType();
                if (ctype != null && ctype.toLowerCase(Locale.ROOT).contains("text/html")) {
                    throw new IllegalStateException("CDN returned HTML error page");
                }
                long expectedLen = conn.getContentLengthLong();
                if (!isImage && expectedLen > 0L && expectedLen < 2048L) {
                    throw new IllegalStateException("Слишком маленький ответ CDN (" + expectedLen + " Б)");
                }

                String ext;
                String mime;
                if (isAudio) {
                    String low = ((ctype != null ? ctype : "") + " " + urlStr).toLowerCase(Locale.ROOT);
                    if (low.contains("mp4") || low.contains("m4a") || low.contains("aac")) {
                        ext = ".m4a";
                        mime = "audio/mp4";
                    } else {
                        ext = ".mp3";
                        mime = "audio/mpeg";
                    }
                } else if (isImage) {
                    String low = ((ctype != null ? ctype : "") + " " + urlStr).toLowerCase(Locale.ROOT);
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

                try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768)) {
                    return writeToPublicMedia(app, in, fileName, mime, isAudio, isImage, expectedLen);
                }
            } catch (Throwable t) {
                lastErr = t;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        if (lastErr instanceof Exception) throw (Exception) lastErr;
        if (lastErr != null) throw new RuntimeException(lastErr);
        return null;
    }

    private static String buildMediaSlug(CapturedMedia media, boolean isAudio) {
        if (media == null) return isAudio ? "audio" : "video";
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
        if (matchesMedia(sLatest, url)) return sLatest;
        synchronized (RECENT_MEDIA) {
            for (CapturedMedia m : RECENT_MEDIA.values()) {
                if (matchesMedia(m, url)) return m;
            }
        }
        return sLatest;
    }

    private static boolean matchesMedia(CapturedMedia m, String url) {
        if (m == null) return false;
        return url.equals(m.videoUrl)
                || url.equals(m.audioUrl)
                || m.videoUrls.contains(url)
                || m.audioUrls.contains(url)
                || m.photoUrls.contains(url);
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
            Context ctx, InputStream in, String fileName, String mime, boolean isAudio, boolean isImage, long expectedBytes) throws Exception {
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
                long written = copyStreamCount(in, out);
                if (written <= 0L || (expectedBytes > 0L && written != expectedBytes)) {
                    throw new IllegalStateException("Неполный поток (" + written + "/" + expectedBytes + ")");
                }
            } catch (Throwable t) {
                try { cr.delete(itemUri, null, null); } catch (Throwable ignored) {}
                throw t;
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
            long written = copyStreamCount(in, fos);
            if (written <= 0L || (expectedBytes > 0L && written != expectedBytes)) {
                throw new IllegalStateException("Неполный поток");
            }
        } catch (Throwable t) {
            try { if (outFile.exists()) outFile.delete(); } catch (Throwable ignored) {}
            throw t;
        }
        MediaScannerConnection.scanFile(ctx, new String[]{outFile.getAbsolutePath()}, new String[]{mime}, null);
        return outFile.getAbsolutePath();
    }

    private static long copyStreamCount(InputStream in, OutputStream out) throws Exception {
        byte[] buf = new byte[32768];
        long total = 0L;
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) {
                out.write(buf, 0, n);
                total += n;
            }
        }
        out.flush();
        return total;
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
