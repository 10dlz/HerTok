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
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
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
        public final int fps;
        public final boolean isHdr;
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
            this(label, codec, width, height, bitrateKbps, approxBytes, 0, false, urls, sourceModel);
        }

        public VideoTrack(
                String label,
                String codec,
                int width,
                int height,
                int bitrateKbps,
                long approxBytes,
                int fps,
                boolean isHdr,
                List<String> urls,
                UrlModel sourceModel) {
            this.label = label == null ? "HD" : label;
            this.codec = codec == null ? "H.264" : codec;
            this.width = width;
            this.height = height;
            this.bitrateKbps = bitrateKbps;
            this.approxBytes = approxBytes;
            this.fps = Math.max(0, fps);
            this.isHdr = isHdr;
            this.urls = urls == null ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<>(urls));
            this.sourceModel = sourceModel;
        }
    }

    public static final class CapturedMedia {
        public final String aid;
        public final String author;
        public final String handle;
        public final String authorNickname;
        public final String authorAvatarUrl;
        public final String title;
        public final String musicTitle;
        public final String musicAuthor;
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
        public final long views;
        public final long likes;
        public final long comments;
        public final long shares;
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
            this(aid, author, handle, "", "", title, "", "", videoUrl, videoUrls, videoTracks,
                    audioUrl, audioUrls, coverUrl, photoUrls, durationSec, width, height,
                    0L, likes, comments, 0L, createdSec, regionIso);
        }

        CapturedMedia(
                String aid,
                String author,
                String handle,
                String authorNickname,
                String authorAvatarUrl,
                String title,
                String musicTitle,
                String musicAuthor,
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
                long views,
                long likes,
                long comments,
                long shares,
                long createdSec,
                String regionIso) {
            this.aid = aid;
            this.author = author;
            this.handle = handle == null ? "" : handle;
            this.authorNickname = authorNickname == null ? "" : authorNickname;
            this.authorAvatarUrl = authorAvatarUrl == null ? "" : authorAvatarUrl;
            this.title = title == null ? "" : title;
            this.musicTitle = musicTitle == null ? "" : musicTitle;
            this.musicAuthor = musicAuthor == null ? "" : musicAuthor;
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
            this.views = Math.max(0L, views);
            this.likes = Math.max(0L, likes);
            this.comments = Math.max(0L, comments);
            this.shares = Math.max(0L, shares);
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
            String authorNick = "";
            String authorAv = "";
            User u = aweme.getAuthor();
            if (u != null) {
                handle = safeStr(HerTokBadges.stripMarkers(u.getUniqueId()));
                authorNick = safeStr(HerTokBadges.stripMarkers(u.getNickname()));
                if (!handle.isEmpty()) author = sanitizeSlug(handle);
                else if (!authorNick.isEmpty()) author = sanitizeSlug(authorNick);
                authorAv = firstUrl(u.getAvatarMedium());
                if (authorAv.isEmpty()) authorAv = firstUrl(u.getAvatar300());
                if (authorAv.isEmpty()) authorAv = firstUrl(u.getAvatarThumb());
                if (authorAv.isEmpty()) authorAv = firstUrl(u.getAvatarLarger());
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

            Music mus = aweme.getMusic();
            List<String> audioList = extractAudioUrls(mus);
            String aUrl = audioList.isEmpty() ? "" : audioList.get(0);
            String musicTitle = reflectStr(mus, "getMusicName");
            String musicAuthor = reflectStr(mus, "getAuthorName");

            List<String> photos = extractPhotoUrls(aweme.getPhotoModeImageInfo());
            String cover = vid != null ? firstUrl(vid.getCover()) : "";
            if (cover.isEmpty() && !photos.isEmpty()) cover = photos.get(0);

            long views = 0L;
            long likes = 0L;
            long cmts = 0L;
            long shares = 0L;
            try {
                AwemeStatistics st = aweme.getStatistics();
                if (st != null) {
                    views = st.getPlayCount();
                    likes = st.getDiggCount();
                    cmts = st.getCommentCount();
                    shares = reflectLong(st, "getShareCount");
                }
            } catch (Throwable ignored) {
            }
            long ct = HerTokFeedUI.resolvePostEpochSec(aweme, aid);

            String region = reflectStr(aweme, "getRegion");

            if (!vUrl.isEmpty() || !aUrl.isEmpty() || !photos.isEmpty()) {
                return new CapturedMedia(
                        aid, author, handle, authorNick, authorAv, desc, musicTitle, musicAuthor,
                        vUrl, allVideoUrls, tracks,
                        aUrl, audioList, cover, photos, durSec, w, h, views, likes, cmts, shares, ct, region);
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static volatile String sActiveAid = "";

    public static void indexAweme(Aweme aweme) {
        CapturedMedia item = buildMediaSnapshot(aweme);
        if (item != null) {
            RECENT_MEDIA.put(item.aid, item);
            String act = sActiveAid;
            if (sLatest == null || (!act.isEmpty() && act.equals(item.aid))) {
                sLatest = item;
            }
        }
    }

    public static void cacheAwemeQuiet(Aweme aweme) {
        CapturedMedia item = buildMediaSnapshot(aweme);
        if (item != null) {
            RECENT_MEDIA.put(item.aid, item);
            String act = sActiveAid;
            if (!act.isEmpty() && act.equals(item.aid)) {
                sLatest = item;
            }
        }
    }

    public static void markAidActive(String aid) {
        if (aid == null || aid.isEmpty()) return;
        sActiveAid = aid;
        CapturedMedia m = RECENT_MEDIA.get(aid);
        if (m != null) {
            sLatest = m;
            // Videos are recorded by HerTokHooks.onPlayerProgress once posMs >= 1500L;
            // pure photo slideshows record immediately when swiped onto.
            if (!m.photoUrls.isEmpty() && m.videoUrls.isEmpty()) {
                HerTokHistory.recordWatched(m);
            }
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
            String actAid = sActiveAid;
            CapturedMedia active = !actAid.isEmpty() ? RECENT_MEDIA.get(actAid) : sLatest;
            CapturedMedia prev = active != null ? active : sLatest;
            if (prev != null && vUrl.equals(prev.videoUrl) && !prev.videoTracks.isEmpty()) return;
            if (prev != null && !prev.videoUrls.isEmpty() && !prev.videoUrls.contains(vUrl) && !actAid.isEmpty()) {
                // Background preload for a neighbor video — cache tracks without clobbering active sLatest.
                if (tracks.isEmpty()) {
                    tracks.add(new VideoTrack(
                            HerLang.tr("Видеопоток HD", "HD Video Stream"),
                            "H.264", video.getWidth(), video.getHeight(), 0, 0L, vUrls, urlModel));
                }
                RECENT_MEDIA.put(key, new CapturedMedia(
                        key, "feed", "", HerLang.tr("Видео из ленты", "Feed video"),
                        vUrl, vUrls, tracks, "", Collections.emptyList(),
                        firstUrl(video.getCover()), Collections.emptyList(),
                        durSec, video.getWidth(), video.getHeight(), 0L, 0L, 0L, ""));
                return;
            }
            if (tracks.isEmpty()) {
                tracks.add(new VideoTrack(
                        HerLang.tr("Видеопоток HD", "HD Video Stream"),
                        "H.264", video.getWidth(), video.getHeight(), 0, 0L, vUrls, urlModel));
            }
            CapturedMedia item = new CapturedMedia(
                    prev != null ? prev.aid : key,
                    prev != null ? prev.author : "feed",
                    prev != null ? prev.handle : "",
                    prev != null ? prev.title : HerLang.tr("Видео из ленты", "Feed video"),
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
            if (sLatest == null || prev == sLatest) {
                sLatest = item;
            }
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
                        formatQualityLabel(w, h, HerLang.tr("Исходник без знака", "Original No-Watermark")),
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
                    int fps = 0;
                    boolean hdr = false;
                    try {
                        fps = (int) Math.max(0L, br.getFps());
                        hdr = br.getHdrBit() > 0 || br.getHdrType() > 0;
                    } catch (Throwable ignored) {
                    }
                    long approx = br.getSize() > 0 ? br.getSize()
                            : (pa != null && pa.getSize() > 0 ? pa.getSize()
                            : (kbps > 0 && rawDur > 0 ? ((long) kbps * 1000L * rawDur) / 8L : 0L));
                    String lbl = formatQualityLabel(bw, bh, gear);
                    int minDim = Math.min(bw, bh);
                    String key = codec + "_" + (minDim > 0 ? minDim : gear) + (hdr ? "_hdr" : "");
                    VideoTrack prev = dedup.get(key);
                    if (prev == null || kbps > prev.bitrateKbps || fps > prev.fps) {
                        List<String> merged = mergeUnique(urls, prev != null ? prev.urls : null);
                        dedup.put(key, new VideoTrack(lbl, codec, bw, bh, kbps, approx,
                                fps > 0 ? fps : (prev != null ? prev.fps : 0),
                                hdr || (prev != null && prev.isHdr), merged, pa));
                    } else {
                        List<String> merged = mergeUnique(prev.urls, urls);
                        dedup.put(key, new VideoTrack(prev.label, prev.codec, prev.width, prev.height,
                                prev.bitrateKbps, prev.approxBytes, prev.fps, prev.isHdr, merged, prev.sourceModel));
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
                            formatQualityLabel(video.getWidth(), video.getHeight(), HerLang.tr("Стандарт", "Standard")),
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
            dedup.put(key, new VideoTrack(formatQualityLabel(w, h, HerLang.tr("Видеопоток", "Video stream")), codec, w, h, kbps, sz, urls, um));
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
        return HerLang.tr("HD Без знака", "HD No Watermark");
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

        String handleLabel = target != null && !target.handle.isEmpty()
                ? ("@" + target.handle)
                : (target != null && !target.authorNickname.isEmpty()
                ? target.authorNickname
                : (target != null && !target.author.isEmpty() ? target.author : HerLang.tr("Текущий ролик", "Current video")));
        String cap = target != null && !target.title.isEmpty()
                ? (target.title.length() > 86 ? target.title.substring(0, 86) + "..." : target.title)
                : HerLang.tr("Выбери качество потока, звук MP3, обложку или чистый кадр",
                        "Choose stream quality, MP3 audio, cover image, or clean frame");

        // Rich 3-style preview card with 9:16 cover thumbnail, author, caption, music & spec chips
        float heroRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
        LinearLayout previewCard = new LinearLayout(act);
        previewCard.setOrientation(LinearLayout.VERTICAL);
        previewCard.setPadding(Math.round(13 * d), Math.round(12 * d), Math.round(13 * d), Math.round(12 * d));
        previewCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, heroRad));

        LinearLayout heroTop = new LinearLayout(act);
        heroTop.setOrientation(LinearLayout.HORIZONTAL);
        heroTop.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout thumbBox = new FrameLayout(act);
        float thumbRad = theme.isMinimal() ? 8 * d : (theme.isIosGlass() ? 12 * d : 14 * d);
        int thumbBg = theme.isDark ? 0xFF252730 : 0xFFE5E7EF;
        thumbBox.setBackground(HerMaxShapes.squircleCard(thumbBg, theme.strokeSubtle, thumbRad));
        ImageView placeholderIco = new ImageView(act);
        placeholderIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                target != null && !target.photoUrls.isEmpty()
                        ? HerMaxShapes.GlyphDrawable.ICON_LAYERS
                        : HerMaxShapes.GlyphDrawable.ICON_PLAY,
                theme.primaryAccent, !theme.isMinimal()));
        thumbBox.addView(placeholderIco, new FrameLayout.LayoutParams(
                Math.round(22 * d), Math.round(22 * d), Gravity.CENTER));

        ImageView coverIv = new ImageView(act);
        coverIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(coverIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (target != null && !target.coverUrl.isEmpty()) {
            HerMaxSheet.loadRoundedThumbAsync(coverIv, target.coverUrl, Math.round(160 * d), thumbRad);
        }

        if (target != null && (target.durationSec > 0 || !target.photoUrls.isEmpty())) {
            TextView badge = new TextView(act);
            badge.setText(!target.photoUrls.isEmpty()
                    ? HerLang.trFmt("%d фото", "%d photos", target.photoUrls.size())
                    : formatDuration(target.durationSec));
            badge.setTextSize(9.5f);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setTextColor(0xFFFFFFFF);
            badge.setPadding(Math.round(5 * d), Math.round(2 * d), Math.round(5 * d), Math.round(2 * d));
            badge.setBackground(HerMaxShapes.squircleCard(0xB8000000, 0, 6 * d));
            FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.END);
            blp.rightMargin = Math.round(4 * d);
            blp.bottomMargin = Math.round(4 * d);
            thumbBox.addView(badge, blp);
        }

        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(
                Math.round(58 * d), Math.round(78 * d));
        tblp.rightMargin = Math.round(12 * d);
        heroTop.addView(thumbBox, tblp);

        LinearLayout metaCol = new LinearLayout(act);
        metaCol.setOrientation(LinearLayout.VERTICAL);

        TextView eyebrow = makeEyebrowBadge(act, theme, HerLang.tr("БЕЗ ВОДЯНОГО ЗНАКА", "NO WATERMARK"), d);
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.bottomMargin = Math.round(4 * d);
        metaCol.addView(eyebrow, elp);

        TextView titleTv = new TextView(act);
        titleTv.setText(HerLang.tr("Скачать · ", "Download · ") + handleLabel);
        titleTv.setTextSize(16f);
        titleTv.setSingleLine(true);
        titleTv.setEllipsize(TextUtils.TruncateAt.END);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(theme.textPrimary);
        metaCol.addView(titleTv);

        TextView capTv = new TextView(act);
        capTv.setText(cap);
        capTv.setTextSize(12.2f);
        capTv.setMaxLines(2);
        capTv.setEllipsize(TextUtils.TruncateAt.END);
        capTv.setTextColor(theme.textSecondary);
        capTv.setPadding(0, Math.round(2 * d), 0, 0);
        metaCol.addView(capTv);

        if (target != null && (!target.musicTitle.isEmpty() || !target.musicAuthor.isEmpty())) {
            String mLine = !target.musicTitle.isEmpty()
                    ? (target.musicAuthor.isEmpty() ? target.musicTitle : (target.musicTitle + " — " + target.musicAuthor))
                    : target.musicAuthor;
            TextView musTv = new TextView(act);
            musTv.setText(HerLang.tr("Звук: ", "Audio: ") + mLine);
            musTv.setTextSize(11f);
            musTv.setSingleLine(true);
            musTv.setEllipsize(TextUtils.TruncateAt.END);
            musTv.setTextColor(theme.primaryAccent);
            musTv.setPadding(0, Math.round(3 * d), 0, 0);
            metaCol.addView(musTv);
        }

        heroTop.addView(metaCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        previewCard.addView(heroTop);

        if (target != null) {
            HorizontalScrollView tagsHsv = new HorizontalScrollView(act);
            tagsHsv.setHorizontalScrollBarEnabled(false);
            LinearLayout tagsRow = new LinearLayout(act);
            tagsRow.setOrientation(LinearLayout.HORIZONTAL);
            tagsRow.setGravity(Gravity.CENTER_VERTICAL);
            if (!target.videoTracks.isEmpty()) {
                VideoTrack top = target.videoTracks.get(0);
                if (top.width > 0 && top.height > 0) {
                    addMetaChip(act, tagsRow, theme, top.width + "×" + top.height, d);
                }
                if (top.fps > 0) {
                    addMetaChip(act, tagsRow, theme, top.fps + " FPS", d);
                }
                if (top.isHdr) {
                    addMetaChip(act, tagsRow, theme, "HDR", d);
                }
                addMetaChip(act, tagsRow, theme, top.codec, d);
                if (top.approxBytes > 0L) {
                    addMetaChip(act, tagsRow, theme,
                            HerLang.trFmt("~%.1f МБ", "~%.1f MB", top.approxBytes / 1048576.0), d);
                }
            }
            if (!target.photoUrls.isEmpty()) {
                addMetaChip(act, tagsRow, theme, HerLang.trFmt("%d ФОТО", "%d PHOTOS", target.photoUrls.size()), d);
            }
            if (!target.regionIso.isEmpty()) {
                addMetaChip(act, tagsRow, theme, target.regionIso.toUpperCase(Locale.ROOT), d);
            }
            if (tagsRow.getChildCount() > 0) {
                tagsHsv.addView(tagsRow);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                tlp.topMargin = Math.round(10 * d);
                previewCard.addView(tagsHsv, tlp);
            }
        }

        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pclp.bottomMargin = Math.round(10 * d);
        sheet.addView(previewCard, pclp);

        ScrollView scroll = new ScrollView(act);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        if (target != null && !target.videoTracks.isEmpty()) {
            addSheetSectionLabel(act, list, theme, HerLang.tr("ВИДЕО БЕЗ ВОДЯНОГО ЗНАКА", "WATERMARK-FREE VIDEO"), d);
            int maxTracks = Math.min(target.videoTracks.size(), 5);
            for (int i = 0; i < maxTracks; i++) {
                final VideoTrack tr = target.videoTracks.get(i);
                final boolean best = (i == 0);
                int pos = maxTracks == 1
                        ? HerMaxShapes.POS_SINGLE
                        : (i == 0 ? HerMaxShapes.POS_TOP : (i == maxTracks - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
                StringBuilder title = new StringBuilder(tr.label).append(" · ").append(tr.codec);
                if (tr.fps >= 50) title.append(" ").append(tr.fps).append("fps");
                if (tr.isHdr) title.append(" HDR");
                if (best) title.append(HerLang.tr(" · Лучшее", " · Best"));
                StringBuilder sub = new StringBuilder();
                if (tr.width > 0 && tr.height > 0) sub.append(tr.width).append("×").append(tr.height);
                if (tr.bitrateKbps > 0) {
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(tr.bitrateKbps).append(HerLang.tr(" кбит/с", " kbps"));
                }
                if (tr.approxBytes > 0L) {
                    if (sub.length() > 0) sub.append(" · ");
                    sub.append(HerLang.trFmt("~%.1f МБ", "~%.1f MB", tr.approxBytes / 1048576.0));
                }
                if (sub.length() == 0) sub.append(HerLang.tr("Чистый поток MP4", "Clean MP4 stream"));

                addStyledGroupRow(list, theme, pos, i == maxTracks - 1, d, HerMaxSheet.buildActionRow(
                        act, theme,
                        HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                        theme.categoryBg[0], theme.categoryFg[0],
                        title.toString(),
                        sub.toString(),
                        () -> {
                            dlg.dismiss();
                            String qTag = "_" + sanitizeSlug(tr.label.replace(" ", ""));
                            maybeCopyMeta(act, target);
                            downloadMediaUrlsAsync(act, tr.urls, false, buildMediaSlug(target, false) + qTag, null);
                        }));
            }
        } else if (target == null || target.photoUrls.isEmpty()) {
            addSheetSectionLabel(act, list, theme, HerLang.tr("ВИДЕО БЕЗ ВОДЯНОГО ЗНАКА", "WATERMARK-FREE VIDEO"), d);
            addStyledGroupRow(list, theme, HerMaxShapes.POS_SINGLE, true, d, HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD,
                    theme.categoryBg[0], theme.categoryFg[0],
                    HerLang.tr("Скачать текущее видео", "Download current video"),
                    HerLang.tr("Сначала открой или пролистай ролик в ленте", "Open or swipe to a video in feed first"),
                    () -> {
                        dlg.dismiss();
                        HerMaxSheet.showFloatingBanner(act,
                                HerLang.tr("Видеопоток ещё не захвачен", "Video stream not captured yet"),
                                HerLang.tr("Открой или пролистай ролик в ленте", "Open or swipe to a video in feed"),
                                HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                    }));
        }

        addSheetSectionLabel(act, list, theme, HerLang.tr("АУДИО, ОБЛОЖКА И ЭКСПОРТ", "AUDIO, COVER & EXPORT"), d);
        List<View> extraRows = new ArrayList<>();

        final List<String> audioUrls = target != null ? target.audioUrls : Collections.<String>emptyList();
        String audioSub = !audioUrls.isEmpty()
                ? (target != null && !target.musicTitle.isEmpty()
                        ? (HerLang.tr("Оригинальный звук · ", "Original sound · ") + target.musicTitle)
                        : HerLang.tr("Оригинальная аудиодорожка без видео", "Original audio track without video"))
                : HerLang.tr("Звуковая дорожка не найдена", "Audio track not found");
        extraRows.add(HerMaxSheet.buildActionRow(
                act, theme,
                HerMaxShapes.GlyphDrawable.ICON_MUSIC,
                theme.categoryBg[1], theme.categoryFg[1],
                HerLang.tr("Только звук (MP3 / M4A)", "Audio only (MP3 / M4A)"),
                audioSub,
                () -> {
                    dlg.dismiss();
                    if (audioUrls.isEmpty()) {
                        HerMaxSheet.showFloatingBanner(act,
                                HerLang.tr("Аудиодорожка недоступна", "Audio track unavailable"),
                                HerLang.tr("В этом посте нет отдельного аудиопотока", "No separate audio stream in this post"),
                                HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                        return;
                    }
                    maybeCopyMeta(act, target);
                    downloadMediaUrlsAsync(act, audioUrls, true, buildMediaSlug(target, true), null);
                }));

        if (target != null && !target.photoUrls.isEmpty()) {
            extraRows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                    theme.categoryBg[2], theme.categoryFg[2],
                    HerLang.trFmt("Скачать все фото (%d шт.)", "Download all photos (%d)", target.photoUrls.size()),
                    HerLang.tr("Оригиналы слайдшоу без водяного знака", "Original slideshow photos without watermark"),
                    () -> {
                        dlg.dismiss();
                        downloadAllPhotosAsync(act, target, null);
                    }));
        }

        if (target != null && !target.coverUrl.isEmpty()) {
            extraRows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_SPARK,
                    theme.categoryBg[2], theme.categoryFg[2],
                    HerLang.tr("Скачать обложку (HD JPG)", "Download cover (HD JPG)"),
                    HerLang.tr("Чистый постер ролика в полном разрешении", "Clean full-resolution video cover"),
                    () -> {
                        dlg.dismiss();
                        String slug = (target.author.isEmpty() ? "post" : target.author) + "_cover";
                        downloadImageAsync(act, target.coverUrl, slug, null);
                    }));
        }

        extraRows.add(HerMaxSheet.buildActionRow(
                act, theme,
                HerMaxShapes.GlyphDrawable.ICON_SHIELD,
                theme.categoryBg[6], theme.categoryFg[6],
                HerLang.tr("HerBlock · Отметить рекламную вставку", "HerBlock · Mark sponsor segment"),
                HerLang.tr("Выделить фрагмент рекламы или казино на волне для авто-пропуска",
                        "Mark an ad or casino range on the waveform to auto-skip"),
                () -> {
                    dlg.dismiss();
                    HerSegmentSkip.showMarkSegmentDialog(act);
                }));

        extraRows.add(HerMaxSheet.buildActionRow(
                act, theme,
                HerMaxShapes.GlyphDrawable.ICON_EYE,
                theme.categoryBg[3], theme.categoryFg[3],
                HerLang.tr("Чистый кадр с экрана (PNG)", "Clean screen frame (PNG)"),
                HerLang.tr("Снимок текущего видеокадра без интерфейса", "Snapshot of current video frame without UI"),
                () -> {
                    dlg.dismiss();
                    captureCleanFrameAsync(act, null);
                }));

        if (target != null && !target.videoUrl.isEmpty()) {
            extraRows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_COPY,
                    theme.categoryBg[5], theme.categoryFg[5],
                    HerLang.tr("Скопировать прямую ссылку CDN", "Copy direct CDN link"),
                    HerLang.tr("Прямой поток MP4 без водяного знака в буфер обмена",
                            "Copy watermark-free direct MP4 stream to clipboard"),
                    () -> {
                        dlg.dismiss();
                        try {
                            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("HerTok Stream", target.videoUrl));
                            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Ссылка потока скопирована", "Stream link copied"),
                                    handleLabel + HerLang.tr(" · прямой CDN MP4", " · direct CDN MP4"),
                                    HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                        } catch (Throwable ignored) {
                        }
                    }));
        }

        if (nativeSaveFallback != null) {
            extraRows.add(HerMaxSheet.buildActionRow(
                    act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_BOLT,
                    theme.categoryBg[4], theme.categoryFg[4],
                    HerLang.tr("Штатное сохранение TikTok", "Native TikTok save"),
                    HerLang.tr("Системный экспорт с подавлением водяного знака", "Built-in export with watermark removal"),
                    () -> {
                        dlg.dismiss();
                        nativeSaveFallback.run();
                    }));
        }

        for (int i = 0; i < extraRows.size(); i++) {
            int pos = extraRows.size() == 1
                    ? HerMaxShapes.POS_SINGLE
                    : (i == 0 ? HerMaxShapes.POS_TOP : (i == extraRows.size() - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
            addStyledGroupRow(list, theme, pos, i == extraRows.size() - 1, d, extraRows.get(i));
        }

        scroll.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.50f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (list.getChildCount() > 5) slp.height = maxH;
        sheet.addView(scroll, slp);

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(10 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static void addStyledGroupRow(
            LinearLayout list, HerTokTheme theme, int pos, boolean isLast, float d, View row) {
        if (theme.isIosGlass() || theme.isMinimal()) {
            float insetDp = theme.isMinimal() ? 44f : 54f;
            row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, insetDp));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = (theme.isIosGlass() || theme.isMinimal())
                ? (isLast ? Math.round(4 * d) : 0)
                : Math.round(7 * d);
        list.addView(row, lp);
    }

    private static void addSheetSectionLabel(Context ctx, LinearLayout parent, HerTokTheme theme, String text, float d) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(11f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(theme.isIosGlass() ? 0.03f : 0.07f);
        tv.setTextColor(theme.isMaterialYou() ? theme.primaryAccent : theme.textSecondary);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Math.round(parent.getChildCount() == 0 ? 2 * d : 10 * d);
        lp.bottomMargin = Math.round(6 * d);
        tv.setPadding(Math.round((theme.isIosGlass() ? 10 : 4) * d), 0, 0, 0);
        parent.addView(tv, lp);
    }

    private static TextView makeEyebrowBadge(Context ctx, HerTokTheme theme, String label, float d) {
        TextView tv = new TextView(ctx);
        tv.setText(label);
        tv.setTextSize(10f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setLetterSpacing(0.05f);
        tv.setTextColor(theme.primaryAccent);
        tv.setPadding(Math.round(8 * d), Math.round(3 * d), Math.round(8 * d), Math.round(3 * d));
        float rad = theme.isMinimal() ? 6 * d : 999f;
        tv.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer,
                theme.isMinimal() ? theme.strokeSubtle : 0, rad));
        return tv;
    }

    private static void addMetaChip(Context ctx, LinearLayout row, HerTokTheme theme, String text, float d) {
        TextView chip = new TextView(ctx);
        chip.setText(text);
        chip.setTextSize(10.5f);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        chip.setTextColor(theme.textPrimary);
        chip.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
        float rad = theme.isMinimal() ? 6 * d : (theme.isIosGlass() ? 999f : 10 * d);
        int bg = theme.isIosGlass()
                ? (theme.isDark ? 0xFF2C2C2E : 0xFFEFEFF4)
                : theme.surfaceCard;
        chip.setBackground(HerMaxShapes.squircleCard(bg, theme.strokeSubtle, rad));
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
            notifyResult(ctx, callback, false, HerLang.tr("В этом посте нет фото-слайдшоу", "No photo slideshow in this post"));
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final int total = media.photoUrls.size();
        HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Скачивание слайдшоу", "Downloading slideshow"),
                HerLang.trFmt("0 / %d фото без водяного знака", "0 / %d watermark-free photos", total),
                HerMaxShapes.GlyphDrawable.ICON_LAYERS, 3);
        IO_EXEC.execute(() -> {
            int okCnt = 0;
            for (int i = 0; i < total; i++) {
                String u = media.photoUrls.get(i);
                int pct = Math.min(96, Math.max(5, ((i + 1) * 95) / Math.max(1, total)));
                HerMaxSheet.showFloatingBanner(app, HerLang.tr("Слайдшоу без знака", "Watermark-free slideshow"),
                        HerLang.trFmt("Фото %d из %d", "Photo %d of %d", (i + 1), total),
                        HerMaxShapes.GlyphDrawable.ICON_LAYERS, pct);
                try {
                    String slug = (media.author.isEmpty() ? "slide" : media.author) + "_p" + (i + 1);
                    if (downloadUrlsSync(app, Collections.singletonList(u), false, true, slug, false) != null) okCnt++;
                } catch (Throwable ignored) {
                }
            }
            notifyResult(app, callback, okCnt > 0,
                    HerLang.trFmt("Фото: %d/%d -> ", "Photos: %d/%d -> ", okCnt, total) + resolveRelativeFolder(false, true));
        });
    }

    public static void downloadCapturedAsync(
            Context ctx, CapturedMedia media, boolean isAudio, DownloadCallback callback) {
        if (media == null) {
            notifyResult(ctx, callback, false, HerLang.tr("Медиапоток ещё не захвачен", "Media stream not captured yet"));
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
            notifyResult(ctx, callback, false, HerLang.tr("Видеокадр не найден — открой ролик", "Video frame not found — open a video"));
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
                notifyResult(app, cb, true, HerLang.tr("Кадр сохранён: ", "Frame saved: ") + saved);
            } catch (Throwable t) {
                notifyResult(app, cb, false, HerLang.tr("Ошибка кадра: ", "Frame error: ") + t.getMessage());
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
            notifyResult(ctx, callback, false, HerLang.tr("Поток медиа ещё не захвачен", "Media stream not captured yet"));
            return;
        }
        final Context app = ctx.getApplicationContext() != null ? ctx.getApplicationContext() : ctx;
        final String kindTitle = isAudio ? HerLang.tr("Загрузка аудио без знака", "Downloading clean audio")
                : (isImage ? HerLang.tr("Загрузка изображения HD", "Downloading HD image")
                : HerLang.tr("Загрузка видео без знака", "Downloading no-watermark video"));
        final int kindIcon = isAudio ? HerMaxShapes.GlyphDrawable.ICON_MUSIC
                : (isImage ? HerMaxShapes.GlyphDrawable.ICON_SPARK : HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD);
        HerMaxSheet.showFloatingBanner(ctx, kindTitle, HerLang.tr("Подключение к CDN...", "Connecting to CDN..."), kindIcon, 3);
        IO_EXEC.execute(() -> {
            try {
                String savedDesc = downloadUrlsSync(app, urls, isAudio, isImage, slug, true);
                if (savedDesc != null) {
                    notifyResult(app, callback, true, savedDesc);
                } else {
                    notifyResult(app, callback, false, HerLang.tr("Не удалось скачать ни с одного зеркала", "Failed to download from any mirror"));
                }
            } catch (Throwable t) {
                notifyResult(app, callback, false, HerLang.tr("Ошибка скачивания: ", "Download error: ") + t.getMessage());
            }
        });
    }

    /**
     * Downloads an audio/video stream via TikTok CDN headers (User-Agent + Referer + redirects)
     * into app-private cacheDir/her_media/ so MediaPlayer / VideoView plays instantly with zero 403.
     */
    public static File downloadToLocalCache(Context ctx, String cacheKey, List<String> urls, String ext) {
        if (ctx == null || urls == null || urls.isEmpty()) return null;
        try {
            File dir = new File(ctx.getCacheDir(), "her_media");
            if (!dir.exists()) dir.mkdirs();
            String safeKey = sanitizeSlug(cacheKey);
            if (safeKey.isEmpty()) safeKey = "m_" + Math.abs(urls.get(0).hashCode());
            String safeExt = (ext != null && ext.startsWith(".")) ? ext : ".m4a";
            File target = new File(dir, safeKey + safeExt);
            if (target.isFile() && target.length() > 4096L) {
                target.setLastModified(System.currentTimeMillis());
                return target;
            }
            pruneMediaCache(dir, 45L * 1024L * 1024L);
            for (String u : urls) {
                if (u == null || !u.startsWith("http")) continue;
                HttpURLConnection conn = null;
                File tmp = new File(dir, safeKey + ".tmp");
                try {
                    conn = openMediaConnection(u, 5);
                    int code = conn.getResponseCode();
                    if (code < 200 || code >= 300) continue;
                    String ct = conn.getContentType();
                    if (ct != null && ct.toLowerCase(Locale.ROOT).contains("text/html")) continue;
                    long total = 0L;
                    try (InputStream in = new BufferedInputStream(conn.getInputStream(), 32768);
                         FileOutputStream fos = new FileOutputStream(tmp)) {
                        byte[] buf = new byte[16384];
                        int n;
                        while ((n = in.read(buf)) > 0) {
                            fos.write(buf, 0, n);
                            total += n;
                            if (total > 28L * 1024L * 1024L) break;
                        }
                    }
                    if (total > 4096L) {
                        if (target.exists()) target.delete();
                        if (tmp.renameTo(target)) return target;
                        return tmp;
                    }
                    tmp.delete();
                } catch (Throwable ignored) {
                    tmp.delete();
                } finally {
                    if (conn != null) conn.disconnect();
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static void pruneMediaCache(File dir, long maxBytes) {
        try {
            File[] files = dir.listFiles();
            if (files == null || files.length < 18) return;
            long total = 0L;
            for (File f : files) total += f.length();
            if (total <= maxBytes) return;
            java.util.Arrays.sort(files, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : files) {
                if (total <= maxBytes * 2 / 3) break;
                long len = f.length();
                if (f.delete()) total -= len;
            }
        } catch (Throwable ignored) {
        }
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
            Context app, List<String> urls, boolean isAudio, boolean isImage, String slug, boolean emitProgress) throws Exception {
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
                    throw new IllegalStateException(HerLang.trFmt("Слишком маленький ответ CDN (%d Б)", "CDN response too small (%d B)", expectedLen));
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
                    return writeToPublicMedia(app, in, fileName, mime, isAudio, isImage, expectedLen, emitProgress);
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
        return writeToPublicMedia(ctx, in, fileName, mime, isAudio, isImage, expectedBytes, false);
    }

    private static String writeToPublicMedia(
            Context ctx, InputStream in, String fileName, String mime, boolean isAudio, boolean isImage, long expectedBytes, boolean emitProgress) throws Exception {
        String relFolder = resolveRelativeFolder(isAudio, isImage);
        String bannerTitle = isAudio ? HerLang.tr("Сохранение звука", "Saving audio")
                : (isImage ? HerLang.tr("Сохранение фото HD", "Saving HD photo")
                : HerLang.tr("Скачивание без знака", "Downloading no-watermark"));
        int bannerIcon = isAudio ? HerMaxShapes.GlyphDrawable.ICON_MUSIC
                : (isImage ? HerMaxShapes.GlyphDrawable.ICON_SPARK : HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD);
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
                long written = copyStreamCount(in, out, expectedBytes,
                        emitProgress ? ctx : null, bannerTitle, fileName, bannerIcon);
                if (written <= 0L || (expectedBytes > 0L && written != expectedBytes)) {
                    throw new IllegalStateException(HerLang.trFmt("Неполный поток (%d/%d)", "Incomplete stream (%d/%d)", written, expectedBytes));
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
            long written = copyStreamCount(in, fos, expectedBytes,
                    emitProgress ? ctx : null, bannerTitle, fileName, bannerIcon);
            if (written <= 0L || (expectedBytes > 0L && written != expectedBytes)) {
                throw new IllegalStateException(HerLang.tr("Неполный поток", "Incomplete stream"));
            }
        } catch (Throwable t) {
            try { if (outFile.exists()) outFile.delete(); } catch (Throwable ignored) {}
            throw t;
        }
        MediaScannerConnection.scanFile(ctx, new String[]{outFile.getAbsolutePath()}, new String[]{mime}, null);
        return outFile.getAbsolutePath();
    }

    private static long copyStreamCount(
            InputStream in, OutputStream out, long expectedBytes,
            Context progressCtx, String bannerTitle, String fileName, int bannerIcon) throws Exception {
        byte[] buf = new byte[32768];
        long total = 0L;
        int lastPct = -1;
        long lastEmitMs = 0L;
        int n;
        while ((n = in.read(buf)) >= 0) {
            if (n > 0) {
                out.write(buf, 0, n);
                total += n;
                if (progressCtx != null) {
                    long now = System.currentTimeMillis();
                    if (expectedBytes > 0L) {
                        int pct = Math.max(4, Math.min(99, (int) ((total * 100L) / expectedBytes)));
                        if (pct - lastPct >= 4 && (now - lastEmitMs >= 140L || pct >= 99)) {
                            lastPct = pct;
                            lastEmitMs = now;
                            String sub = HerLang.trFmt("%.1f / %.1f МБ · %s", "%.1f / %.1f MB · %s",
                                    total / 1048576.0, expectedBytes / 1048576.0, fileName);
                            HerMaxSheet.showFloatingBanner(progressCtx, bannerTitle, sub, bannerIcon, pct);
                        }
                    } else if (now - lastEmitMs >= 260L) {
                        lastEmitMs = now;
                        String sub = HerLang.trFmt("%.1f МБ · %s", "%.1f MB · %s", total / 1048576.0, fileName);
                        HerMaxSheet.showFloatingBanner(progressCtx, bannerTitle, sub, bannerIcon, 55);
                    }
                }
            }
        }
        out.flush();
        return total;
    }

    private static void notifyResult(Context ctx, DownloadCallback cb, boolean ok, String msg) {
        MAIN.post(() -> {
            if (cb != null) cb.onResult(ok, msg);
            HerMaxSheet.showFloatingBanner(
                    ctx,
                    ok ? HerLang.tr("Сохранено без знака", "Saved without watermark")
                            : HerLang.tr("Ошибка загрузки", "Download failed"),
                    msg,
                    ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_CLOSE,
                    ok ? 100 : -1);
        });
    }

    private static String reflectStr(Object target, String method) {
        if (target == null) return "";
        try {
            Method m = target.getClass().getMethod(method);
            Object v = m.invoke(target);
            return v instanceof String ? ((String) v).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static long reflectLong(Object target, String method) {
        if (target == null) return 0L;
        try {
            Method m = target.getClass().getMethod(method);
            Object v = m.invoke(target);
            return v instanceof Number ? ((Number) v).longValue() : 0L;
        } catch (Throwable ignored) {
            return 0L;
        }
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
