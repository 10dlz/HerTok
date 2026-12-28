/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Background Audio & Podcast / Profile Anthem Player Engine:
 * - Downloads/caches tracks via HerTokDownloader's authenticated TikTok CDN connection
 *   (User-Agent + Referer + redirect following) so MediaPlayer ALWAYS plays cleanly with zero 403!
 * - Seamlessly hands off feed audio when backgrounded or screen locked with WakeLock + notification controls.
 * - Broadcasts live play/pause state updates to Profile Anthem mini-players and HerMusic UI.
 */
public final class HerBackgroundAudio {
    private static final String CHANNEL_ID = "hertok_bg_audio_v1";
    private static final int NOTIF_ID = 48039;
    private static final String ACT_TOGGLE = "xyz.dlz10.hertok.BG_AUDIO_TOGGLE";
    private static final String ACT_NEXT = "xyz.dlz10.hertok.BG_AUDIO_NEXT";
    private static final String ACT_STOP = "xyz.dlz10.hertok.BG_AUDIO_STOP";

    public static final class Track {
        public final String aid;
        public final String title;
        public final String subtitle;
        public final String streamUrl;
        public final String fallbackUrl;
        public final String coverUrl;
        public final long startPosMs;

        public Track(String aid, String title, String subtitle, String streamUrl,
                     String fallbackUrl, String coverUrl, long startPosMs) {
            this.aid = aid == null ? "" : aid;
            this.title = (title == null || title.trim().isEmpty()) ? HerLang.tr("Звук TikTok", "TikTok Sound") : title.trim();
            this.subtitle = subtitle == null ? HerLang.tr("HerTok Подкаст", "HerTok Podcast") : subtitle.trim();
            this.streamUrl = streamUrl == null ? "" : streamUrl.trim();
            this.fallbackUrl = fallbackUrl == null ? "" : fallbackUrl.trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
            this.startPosMs = Math.max(0L, startPosMs);
        }
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService FETCH_EXEC = Executors.newSingleThreadExecutor();
    private static final CopyOnWriteArrayList<Runnable> LISTENERS = new CopyOnWriteArrayList<>();
    private static final Object LOCK = new Object();

    private static MediaPlayer sPlayer;
    private static PowerManager.WakeLock sWakeLock;
    private static AudioFocusRequest sFocusRequest;
    private static BroadcastReceiver sControlReceiver;
    private static final List<Track> sPlaylist = new ArrayList<>();
    private static int sIndex = 0;
    private static volatile int sPlayGen = 0;
    private static volatile boolean sPlaying = false;
    private static volatile boolean sLoading = false;
    private static volatile boolean sPaused = false;
    private static volatile boolean sFromFeedHandoff = false;
    private static volatile long sLastFeedProgressUptime = 0L;
    private static volatile int sStartedActivities = 0;
    private static volatile String sLastPlayingAid = "";

    private HerBackgroundAudio() {}

    public static void addStateListener(Runnable r) {
        if (r != null && !LISTENERS.contains(r)) LISTENERS.add(r);
    }

    public static void removeStateListener(Runnable r) {
        if (r != null) LISTENERS.remove(r);
    }

    private static void notifyStateChanged() {
        MAIN.post(() -> {
            for (Runnable r : LISTENERS) {
                try {
                    r.run();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public static void noteFeedPlaybackTick(String aid) {
        sLastFeedProgressUptime = SystemClock.uptimeMillis();
        if (aid != null && !aid.isEmpty()) sLastPlayingAid = aid;
    }

    public static boolean isPlaying() {
        return sPlaying;
    }

    public static boolean isLoading() {
        return sLoading;
    }

    public static boolean isPaused() {
        return sPaused;
    }

    public static boolean isActiveUrl(String url) {
        if (url == null || url.isEmpty() || (!sPlaying && !sLoading)) return false;
        Track cur = getCurrentTrack();
        return cur != null && (url.equals(cur.streamUrl) || url.equals(cur.fallbackUrl));
    }

    public static Track getCurrentTrack() {
        synchronized (LOCK) {
            if (sIndex >= 0 && sIndex < sPlaylist.size()) return sPlaylist.get(sIndex);
            return null;
        }
    }

    public static String statusSummary() {
        Track cur = getCurrentTrack();
        if (cur == null || (!sPlaying && !sPaused && !sLoading)) {
            return HerTokConfig.isBgAudioEnabled()
                    ? HerLang.tr("Готов: звук продолжит играть при сворачивании", "Ready: audio keeps playing in background")
                    : HerLang.tr("Выключено", "Disabled");
        }
        if (sLoading) return HerLang.tr("Загрузка: ", "Loading: ") + cur.title;
        return (sPlaying ? HerLang.tr("Играет: ", "Playing: ") : HerLang.tr("Пауза: ", "Paused: ")) + cur.title;
    }

    public static void onActivityStarted(Activity act) {
        sStartedActivities++;
        if (act == null) return;
        String cls = act.getClass().getName();
        if (sFromFeedHandoff && (cls.contains("MainActivity") || cls.contains("DetailActivity") || cls.contains("Aweme"))) {
            stop(act);
        }
    }

    public static void onActivityPaused(Activity act) {
        if (act == null || !HerTokConfig.isBgAudioEnabled()) return;
        String cls = act.getClass().getName();
        if (!cls.contains("MainActivity") && !cls.contains("DetailActivity") && !cls.contains("Aweme")) {
            return;
        }
        try {
            PowerManager pm = (PowerManager) act.getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) {
                maybeStartFeedHandoff(act);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void onActivityStopped(Activity act) {
        sStartedActivities = Math.max(0, sStartedActivities - 1);
        if (act == null || !HerTokConfig.isBgAudioEnabled()) return;
        if (sStartedActivities == 0) {
            maybeStartFeedHandoff(act);
        }
    }

    private static void maybeStartFeedHandoff(Activity act) {
        if (sPlaying || sLoading) return;
        if (HerGlassEngine.isInLiveRoom() || HerTokProvider.isOnAuthScreen()) return;
        long age = SystemClock.uptimeMillis() - sLastFeedProgressUptime;
        if (age > 6500L) return;

        HerTokDownloader.CapturedMedia media = !sLastPlayingAid.isEmpty()
                ? HerTokDownloader.findByAid(sLastPlayingAid)
                : HerTokDownloader.getLatest();
        if (media == null) media = HerTokDownloader.getLatest();
        if (media == null) return;

        String primary = !media.videoUrl.isEmpty() ? media.videoUrl : media.audioUrl;
        String fallback = !media.audioUrl.isEmpty() ? media.audioUrl : media.videoUrl;
        if (primary.isEmpty()) return;

        long posMs = HerSpeedControl.getLastPosMs();
        long durMs = HerSpeedControl.getLastDurMs();
        if (durMs > 0L && posMs >= durMs - 1200L) posMs = 0L;

        String title = !media.title.isEmpty()
                ? (media.title.length() > 48 ? media.title.substring(0, 48) + "..." : media.title)
                : (!media.musicTitle.isEmpty() ? media.musicTitle : HerLang.tr("Видео TikTok", "TikTok Video"));
        String sub = !media.handle.isEmpty()
                ? ("@" + media.handle + HerLang.tr(" · Режим подкаста", " · Podcast mode"))
                : HerLang.tr("HerTok · Фоновый звук", "HerTok · Background Audio");

        List<Track> list = new ArrayList<>();
        list.add(new Track(media.aid, title, sub, primary, fallback, media.coverUrl, posMs));
        for (Track wl : HerWatchLater.buildAudioPlaylist()) {
            if (!wl.aid.equals(media.aid)) list.add(wl);
        }
        sFromFeedHandoff = true;
        startPlaylistInternal(act.getApplicationContext(), list, 0, true);
    }

    public static void startCurrentFeedPodcast(Activity act) {
        if (act == null) return;
        String activeAid = HerSpeedControl.getActiveAid();
        HerTokDownloader.CapturedMedia media = !activeAid.isEmpty()
                ? HerTokDownloader.findByAid(activeAid)
                : null;
        if (media == null) media = HerTokDownloader.getLatest();
        if (media == null) {
            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Нет активного ролика", "No active video"),
                    HerLang.tr("Открой видео в ленте и запусти режим подкаста",
                            "Open a video in feed and start Podcast mode"),
                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            return;
        }
        String primary = !media.videoUrl.isEmpty() ? media.videoUrl : media.audioUrl;
        String fallback = !media.audioUrl.isEmpty() ? media.audioUrl : media.videoUrl;
        if (primary.isEmpty()) {
            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Аудиопоток не найден", "Audio stream not found"),
                    HerLang.tr("В этом ролике нет доступной дорожки", "No audio track available in this video"),
                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            return;
        }
        String title = !media.title.isEmpty()
                ? (media.title.length() > 48 ? media.title.substring(0, 48) + "..." : media.title)
                : (!media.musicTitle.isEmpty() ? media.musicTitle : HerLang.tr("Ролик TikTok", "TikTok Video"));
        String sub = !media.handle.isEmpty()
                ? ("@" + media.handle + HerLang.tr(" · Режим подкаста", " · Podcast mode"))
                : HerLang.tr("HerTok Подкаст", "HerTok Podcast");
        List<Track> list = new ArrayList<>();
        list.add(new Track(media.aid, title, sub, primary, fallback, media.coverUrl, HerSpeedControl.getLastPosMs()));
        for (Track wl : HerWatchLater.buildAudioPlaylist()) {
            if (!wl.aid.equals(media.aid)) list.add(wl);
        }
        sFromFeedHandoff = false;
        startPlaylist(act, list, 0);
    }

    public static void startSingleTrack(Context ctx, String title, String subtitle, String audioUrl) {
        startSingleTrack(ctx, "", title, subtitle, audioUrl, "");
    }

    public static void startSingleTrack(
            Context ctx, String trackId, String title, String subtitle, String audioUrl, String fallbackUrl) {
        if (ctx == null || ((audioUrl == null || audioUrl.isEmpty()) && (fallbackUrl == null || fallbackUrl.isEmpty()))) return;
        sFromFeedHandoff = false;
        startPlaylistInternal(ctx.getApplicationContext(), Collections.singletonList(
                new Track(trackId, title, subtitle, audioUrl, fallbackUrl, "", 0L)), 0, false);
    }

    public static void startPlaylist(Context ctx, List<Track> tracks, int startIdx) {
        if (ctx == null || tracks == null || tracks.isEmpty()) return;
        sFromFeedHandoff = false;
        startPlaylistInternal(ctx.getApplicationContext(), tracks, startIdx, false);
        HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Аудио запущено", "Audio playing"),
                tracks.get(Math.max(0, Math.min(startIdx, tracks.size() - 1))).title,
                HerMaxShapes.GlyphDrawable.ICON_MUSIC, 100);
    }

    private static void startPlaylistInternal(Context appCtx, List<Track> tracks, int startIdx, boolean fromHandoff) {
        if (appCtx == null || tracks == null || tracks.isEmpty()) return;
        synchronized (LOCK) {
            sPlaylist.clear();
            sPlaylist.addAll(tracks);
            sIndex = Math.max(0, Math.min(startIdx, sPlaylist.size() - 1));
            sFromFeedHandoff = fromHandoff;
        }
        ensureControlReceiver(appCtx);
        playIndex(appCtx, sIndex);
    }

    private static void playIndex(final Context appCtx, final int idx) {
        final Track track;
        final int gen;
        synchronized (LOCK) {
            if (idx < 0 || idx >= sPlaylist.size()) {
                stop(appCtx);
                return;
            }
            sIndex = idx;
            track = sPlaylist.get(idx);
            gen = ++sPlayGen;
            releasePlayerLocked();
            sLoading = true;
            sPlaying = false;
            sPaused = false;
        }
        notifyStateChanged();

        FETCH_EXEC.execute(() -> {
            // 1. Check if streamUrl is already a local file path
            File localFile = null;
            if (!track.streamUrl.isEmpty() && !track.streamUrl.startsWith("http")) {
                File direct = new File(track.streamUrl);
                if (direct.isFile() && direct.length() > 2048L) localFile = direct;
            }
            // 2. Check / download via authenticated TikTok CDN headers into app cache
            if (localFile == null) {
                List<String> urls = new ArrayList<>();
                if (track.streamUrl.startsWith("http")) urls.add(track.streamUrl);
                if (track.fallbackUrl.startsWith("http") && !urls.contains(track.fallbackUrl)) {
                    urls.add(track.fallbackUrl);
                }
                if (!urls.isEmpty()) {
                    String key = !track.aid.isEmpty()
                            ? ("trk_" + track.aid)
                            : ("url_" + Integer.toHexString(urls.get(0).hashCode()));
                    localFile = HerTokDownloader.downloadToLocalCache(appCtx, key, urls, ".m4a");
                }
            }
            if (gen != sPlayGen) return;

            final File readyFile = localFile;
            MAIN.post(() -> startPreparedSource(appCtx, track, readyFile, gen));
        });
    }

    private static void startPreparedSource(Context appCtx, Track track, File readyFile, int gen) {
        if (gen != sPlayGen) return;
        synchronized (LOCK) {
            if (gen != sPlayGen) return;
            releasePlayerLocked();
            acquireWakeLockLocked(appCtx);
            requestAudioFocusLocked(appCtx);
            try {
                MediaPlayer mp = new MediaPlayer();
                sPlayer = mp;
                mp.setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build());
                mp.setWakeMode(appCtx, PowerManager.PARTIAL_WAKE_LOCK);

                if (readyFile != null && readyFile.isFile() && readyFile.length() > 2048L) {
                    mp.setDataSource(readyFile.getAbsolutePath());
                } else {
                    String directUrl = !track.streamUrl.isEmpty() ? track.streamUrl : track.fallbackUrl;
                    if (directUrl.isEmpty()) {
                        sLoading = false;
                        stop(appCtx);
                        return;
                    }
                    Map<String, String> headers = new HashMap<>();
                    headers.put("User-Agent", "com.zhiliaoapp.musically/480003 (Linux; U; Android 14; en)");
                    headers.put("Referer", "https://www.tiktok.com/");
                    headers.put("Origin", "https://www.tiktok.com");
                    mp.setDataSource(appCtx, Uri.parse(directUrl), headers);
                }

                mp.setOnPreparedListener(p -> {
                    if (gen != sPlayGen) return;
                    try {
                        int dur = p.getDuration();
                        if (track.startPosMs > 1200L && dur > 2500 && track.startPosMs < dur - 1200L) {
                            p.seekTo((int) track.startPosMs);
                        }
                        p.start();
                        sLoading = false;
                        sPlaying = true;
                        sPaused = false;
                        postNotification(appCtx, track, true);
                        notifyStateChanged();
                    } catch (Throwable ignored) {
                    }
                });
                mp.setOnCompletionListener(p -> {
                    if (gen != sPlayGen) return;
                    synchronized (LOCK) {
                        if (sPlaylist.size() <= 1) {
                            try {
                                p.seekTo(0);
                                p.start();
                                return;
                            } catch (Throwable ignored) {
                            }
                        }
                    }
                    next(appCtx);
                });
                mp.setOnErrorListener((p, what, extra) -> {
                    if (gen != sPlayGen) return true;
                    sLoading = false;
                    if (sPlaylist.size() > 1) {
                        next(appCtx);
                    } else {
                        stop(appCtx);
                        Activity top = HerTokProvider.getTopActivity();
                        if (top != null && !top.isFinishing()) {
                            HerMaxSheet.showFloatingBanner(top, HerLang.tr("Не удалось воспроизвести трек", "Could not play track"),
                                    HerLang.tr("Ссылка CDN устарела — пересохрани звук из ролика",
                                            "CDN link expired — re-save the sound from the video"),
                                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                        }
                    }
                    return true;
                });
                mp.prepareAsync();
            } catch (Throwable ignored) {
                sLoading = false;
                stop(appCtx);
            }
        }
    }

    public static void togglePlayPause(Context ctx) {
        if (ctx == null) ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        final Context app = ctx.getApplicationContext();
        synchronized (LOCK) {
            if (sPlayer == null) return;
            try {
                if (sPlayer.isPlaying()) {
                    sPlayer.pause();
                    sPlaying = false;
                    sPaused = true;
                    releaseWakeLockLocked();
                } else {
                    acquireWakeLockLocked(app);
                    requestAudioFocusLocked(app);
                    sPlayer.start();
                    sPlaying = true;
                    sPaused = false;
                }
                Track cur = getCurrentTrack();
                if (cur != null) postNotification(app, cur, sPlaying);
            } catch (Throwable ignored) {
            }
        }
        notifyStateChanged();
    }

    public static void next(Context ctx) {
        if (ctx == null) ctx = HerTokConfig.getAppContext();
        if (ctx == null) return;
        int nextIdx;
        synchronized (LOCK) {
            if (sPlaylist.isEmpty()) {
                stop(ctx);
                return;
            }
            nextIdx = (sIndex + 1) % sPlaylist.size();
        }
        playIndex(ctx.getApplicationContext(), nextIdx);
    }

    public static void stop(Context ctx) {
        if (ctx == null) ctx = HerTokConfig.getAppContext();
        synchronized (LOCK) {
            sPlayGen++;
            releasePlayerLocked();
            releaseWakeLockLocked();
            abandonAudioFocusLocked(ctx);
            sPlaying = false;
            sLoading = false;
            sPaused = false;
            sFromFeedHandoff = false;
        }
        if (ctx != null) {
            try {
                NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm != null) nm.cancel(NOTIF_ID);
            } catch (Throwable ignored) {
            }
        }
        notifyStateChanged();
    }

    private static void releasePlayerLocked() {
        if (sPlayer != null) {
            try {
                if (sPlayer.isPlaying()) sPlayer.stop();
            } catch (Throwable ignored) {
            }
            try {
                sPlayer.reset();
                sPlayer.release();
            } catch (Throwable ignored) {
            }
            sPlayer = null;
        }
    }

    private static void acquireWakeLockLocked(Context app) {
        try {
            if (sWakeLock == null) {
                PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
                if (pm != null) {
                    sWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "HerTok:BgAudio");
                    sWakeLock.setReferenceCounted(false);
                }
            }
            if (sWakeLock != null && !sWakeLock.isHeld()) {
                sWakeLock.acquire(45 * 60_000L);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void releaseWakeLockLocked() {
        try {
            if (sWakeLock != null && sWakeLock.isHeld()) {
                sWakeLock.release();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void requestAudioFocusLocked(Context app) {
        try {
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                sFocusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(change -> {
                            if (change == AudioManager.AUDIOFOCUS_LOSS) {
                                stop(app);
                            } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT && sPlaying) {
                                togglePlayPause(app);
                            }
                        })
                        .build();
                am.requestAudioFocus(sFocusRequest);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void abandonAudioFocusLocked(Context ctx) {
        if (ctx == null) return;
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null && Build.VERSION.SDK_INT >= 26 && sFocusRequest != null) {
                am.abandonAudioFocusRequest(sFocusRequest);
                sFocusRequest = null;
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureControlReceiver(Context app) {
        synchronized (LOCK) {
            if (sControlReceiver != null) return;
            sControlReceiver = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    if (intent == null) return;
                    String act = intent.getAction();
                    if (ACT_TOGGLE.equals(act)) togglePlayPause(app);
                    else if (ACT_NEXT.equals(act)) next(app);
                    else if (ACT_STOP.equals(act)) stop(app);
                }
            };
            IntentFilter f = new IntentFilter();
            f.addAction(ACT_TOGGLE);
            f.addAction(ACT_NEXT);
            f.addAction(ACT_STOP);
            try {
                if (Build.VERSION.SDK_INT >= 33) {
                    app.registerReceiver(sControlReceiver, f, Context.RECEIVER_NOT_EXPORTED);
                } else {
                    app.registerReceiver(sControlReceiver, f);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void postNotification(Context app, Track track, boolean playing) {
        try {
            NotificationManager nm = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationChannel ch = new NotificationChannel(
                        CHANNEL_ID, HerLang.tr("HerTok · Фоновый звук и подкаст", "HerTok · Background Audio & Podcast"),
                        NotificationManager.IMPORTANCE_LOW);
                ch.setDescription(HerLang.tr("Управление фоновым звуком TikTok и HerMusic",
                        "Controls for TikTok background audio & HerMusic"));
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
            int piFlags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0);
            Intent launch = app.getPackageManager().getLaunchIntentForPackage(app.getPackageName());
            PendingIntent openPi = launch != null ? PendingIntent.getActivity(app, 1, launch, piFlags) : null;

            PendingIntent togglePi = makeActionPi(app, ACT_TOGGLE, 10, piFlags);
            PendingIntent nextPi = makeActionPi(app, ACT_NEXT, 11, piFlags);
            PendingIntent stopPi = makeActionPi(app, ACT_STOP, 12, piFlags);

            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(app, CHANNEL_ID)
                    : new Notification.Builder(app);
            b.setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentTitle(track.title)
                    .setContentText(track.subtitle)
                    .setOngoing(playing)
                    .setOnlyAlertOnce(true)
                    .setVisibility(Notification.VISIBILITY_PUBLIC);
            if (openPi != null) b.setContentIntent(openPi);

            b.addAction(new Notification.Action.Builder(
                    playing ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                    playing ? HerLang.tr("Пауза", "Pause") : HerLang.tr("Играть", "Play"), togglePi).build());
            if (sPlaylist.size() > 1) {
                b.addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_media_next, HerLang.tr("Дальше", "Next"), nextPi).build());
            }
            b.addAction(new Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel, HerLang.tr("Стоп", "Stop"), stopPi).build());

            nm.notify(NOTIF_ID, b.build());
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent makeActionPi(Context app, String action, int reqCode, int flags) {
        Intent i = new Intent(action);
        i.setPackage(app.getPackageName());
        return PendingIntent.getBroadcast(app, reqCode, i, flags);
    }
}
