/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * HerBlock — Smart Ad-Segment, Casino & Sponsor Skipper:
 * - Resolves the REAL active video aid from PlayerController (never stale synthetic "vid_xxxx")
 * - Renders crimson ad-segment zones directly on HerSeekBar
 * - Interactive dual-handle touch-draggable waveform selector ("Выделите фрагмент") with live preview
 * - Crowd-synced Firebase RTDB segments (/hertok/segments/<aid>.json) + YouTube SponsorBlock
 * - Ad-audio blocklist + 3 action modes (skip / mute / prompt button) + working "Вернуть" undo bypass
 */
public final class HerSegmentSkip {
    private static final String PREFS = "hertok_segments_v2";
    private static final String KEY_LOCAL = "local_segments_json";
    private static final int TAG_SKIP_PILL = 0x7F485351;
    private static final int TAG_PROMPT_PILL = 0x7F485352;
    private static final ExecutorService NET_POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern YT_PATTERN = Pattern.compile(
            "(?:youtube\\.com/watch\\?v=|youtu\\.be/|youtube\\.com/shorts/)([A-Za-z0-9_-]{11})");

    private static final Map<String, String> AID_TO_YT = new ConcurrentHashMap<>();
    private static final Map<String, List<Segment>> SEG_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, List<Segment>> LOCAL_SEGS = new ConcurrentHashMap<>();
    private static final Map<String, List<Segment>> CLOUD_SEGS = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_SKIPPED_MS = new ConcurrentHashMap<>();
    private static final Map<String, Long> UNDO_BYPASS_MS = new ConcurrentHashMap<>();
    private static volatile boolean sLocalLoaded = false;
    private static volatile boolean sMutedByHerBlock = false;
    private static volatile String sPromptShownKey = "";

    public static final class Segment {
        public final String category;
        public final long startMs;
        public final long endMs;
        public final boolean local;

        public Segment(String category, long startMs, long endMs) {
            this(category, startMs, endMs, false);
        }

        public Segment(String category, long startMs, long endMs, boolean local) {
            this.category = category == null ? "sponsor" : category;
            this.startMs = Math.max(0L, startMs);
            this.endMs = Math.max(this.startMs + 500L, endMs);
            this.local = local;
        }
    }

    private HerSegmentSkip() {}

    private static void ensureLocalLoaded() {
        if (sLocalLoaded) return;
        synchronized (HerSegmentSkip.class) {
            if (sLocalLoaded) return;
            sLocalLoaded = true;
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LOCAL, "{}");
                if (raw == null || raw.isEmpty()) return;
                JSONObject root = new JSONObject(raw);
                Iterator<String> keys = root.keys();
                while (keys.hasNext()) {
                    String aid = keys.next();
                    JSONArray arr = root.optJSONArray(aid);
                    if (arr == null) continue;
                    List<Segment> list = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        long s = o.optLong("s", 0L);
                        long e = o.optLong("e", 0L);
                        if (e > s + 400L) {
                            list.add(new Segment(o.optString("c", "sponsor"), s, e, true));
                        }
                    }
                    if (!list.isEmpty()) LOCAL_SEGS.put(aid, list);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void saveLocalAsync() {
        NET_POOL.execute(() -> {
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                JSONObject root = new JSONObject();
                for (Map.Entry<String, List<Segment>> e : LOCAL_SEGS.entrySet()) {
                    JSONArray arr = new JSONArray();
                    for (Segment s : e.getValue()) {
                        JSONObject o = new JSONObject();
                        o.put("c", s.category);
                        o.put("s", s.startMs);
                        o.put("e", s.endMs);
                        arr.put(o);
                    }
                    if (arr.length() > 0) root.put(e.getKey(), arr);
                }
                ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        .edit().putString(KEY_LOCAL, root.toString()).apply();
            } catch (Throwable ignored) {
            }
        });
    }

    /** Fast, zero-network lookup used by HerSeekBar.drawCustomSeekBar to highlight crimson skip zones. */
    public static List<Segment> getActiveSegmentsForCurrentVideo() {
        if (!HerTokConfig.isSponsorSkip()) return Collections.emptyList();
        String aid = resolveActiveAid();
        if (aid.isEmpty()) return Collections.emptyList();
        ensureLocalLoaded();

        List<Segment> loc = LOCAL_SEGS.get(aid);
        List<Segment> cloud = HerTokConfig.isSponsorCloud() ? CLOUD_SEGS.get(aid) : null;
        String ytId = AID_TO_YT.get(aid);
        List<Segment> yt = ytId != null ? SEG_CACHE.get(ytId) : null;

        boolean hasLoc = loc != null && !loc.isEmpty();
        boolean hasCloud = cloud != null && !cloud.isEmpty();
        boolean hasYt = yt != null && !yt.isEmpty();
        if (!hasLoc && !hasCloud && !hasYt) return Collections.emptyList();
        if (hasLoc && !hasCloud && !hasYt) return loc;
        if (!hasLoc && hasCloud && !hasYt) return cloud;

        List<Segment> merged = new ArrayList<>();
        if (hasLoc) merged.addAll(loc);
        if (hasCloud) merged.addAll(cloud);
        if (hasYt) merged.addAll(yt);
        return merged;
    }

    public static String resolveActiveAid() {
        String live = HerSpeedControl.getActiveAid();
        if (live != null && !live.isEmpty() && !live.startsWith("vid_")) return live;
        HerTokDownloader.CapturedMedia latest = HerTokDownloader.getLatest();
        if (latest != null && latest.aid != null && !latest.aid.isEmpty()) return latest.aid;
        return live == null ? "" : live;
    }

    public static int localSegmentCount() {
        ensureLocalLoaded();
        int c = 0;
        for (List<Segment> l : LOCAL_SEGS.values()) c += l.size();
        return c;
    }

    public static void addCustomSegment(String aid, String category, long startMs, long endMs, boolean uploadCloud) {
        if (aid == null || aid.isEmpty() || endMs <= startMs + 400L) return;
        ensureLocalLoaded();
        Segment seg = new Segment(category, startMs, endMs, true);
        List<Segment> cur = LOCAL_SEGS.get(aid);
        List<Segment> updated = cur == null ? new ArrayList<>() : new ArrayList<>(cur);
        updated.add(seg);
        LOCAL_SEGS.put(aid, updated);
        LAST_SKIPPED_MS.remove(aid + ":" + startMs);
        UNDO_BYPASS_MS.remove(aid + ":" + startMs);
        saveLocalAsync();
        HerSeekBar.requestRedraw();
        if (uploadCloud && HerTokConfig.isSponsorCloud() && !aid.startsWith("vid_")) {
            uploadCloudSegmentAsync(aid, seg);
        }
    }

    public static void removeLocalSegments(String aid) {
        if (aid == null || aid.isEmpty()) return;
        ensureLocalLoaded();
        LOCAL_SEGS.remove(aid);
        saveLocalAsync();
        HerSeekBar.requestRedraw();
    }

    public static void indexCaption(String aid, String desc) {
        if (aid == null || aid.isEmpty()) return;
        if (desc != null && !desc.isEmpty()) {
            if (AID_TO_YT.size() > 300) AID_TO_YT.clear();
            Matcher m = YT_PATTERN.matcher(desc);
            if (m.find()) {
                String ytId = m.group(1);
                if (ytId != null && !ytId.isEmpty()) AID_TO_YT.put(aid, ytId);
            }
        }
    }

    public static void onProgress(Object playerController, String aid, long posMs, long durMs) {
        if (!HerTokConfig.isSponsorSkip() || playerController == null || aid == null || aid.isEmpty() || durMs < 3500L) {
            return;
        }
        ensureLocalLoaded();

        // 1. Intro skip
        int introSec = HerTokConfig.getSkipIntroSec();
        if (introSec > 0 && durMs >= 20000L && posMs >= 250L && posMs < (introSec * 1000L - 300L)) {
            if (!isSkipSuppressed(aid, 0L)) {
                triggerSkip(playerController, aid, 0L, posMs, introSec * 1000L, durMs,
                        HerLang.trFmt("Интро пропущено (-%dс)", "Intro skipped (-%ds)", introSec));
                return;
            }
        }

        // 2. Collect all matching segments (local + crowd Firebase RTDB + YouTube SponsorBlock)
        List<Segment> activeList = new ArrayList<>();
        List<Segment> loc = LOCAL_SEGS.get(aid);
        if (loc != null) activeList.addAll(loc);

        if (HerTokConfig.isSponsorCloud() && !aid.startsWith("vid_")) {
            List<Segment> cloud = CLOUD_SEGS.get(aid);
            if (cloud == null) {
                fetchCloudSegmentsAsync(aid);
            } else if (!cloud.isEmpty()) {
                activeList.addAll(cloud);
            }
        }

        String ytId = AID_TO_YT.get(aid);
        if (ytId != null) {
            List<Segment> ytSegs = SEG_CACHE.get(ytId);
            if (ytSegs == null) {
                fetchSegmentsAsync(ytId);
            } else if (!ytSegs.isEmpty()) {
                activeList.addAll(ytSegs);
            }
        }

        // 3. Check blocked ad sound titles (auto-mute when matched)
        HerTokDownloader.CapturedMedia media = HerTokDownloader.findByAid(aid);
        if (media != null && !media.musicTitle.isEmpty() && isSoundBlocked(media.musicTitle)) {
            if (!sMutedByHerBlock) {
                applyPlayerMute(playerController, true);
                sMutedByHerBlock = true;
            }
            return;
        }

        Segment hit = null;
        for (Segment seg : activeList) {
            if (posMs >= seg.startMs && posMs < seg.endMs - 300L) {
                hit = seg;
                break;
            }
        }

        String action = HerTokConfig.getSponsorAction();
        if (hit == null) {
            if (sMutedByHerBlock) {
                sMutedByHerBlock = false;
                applyPlayerMute(playerController, false);
            }
            return;
        }

        long deltaSec = Math.max(1L, Math.round((hit.endMs - posMs) / 1000.0));
        if ("mute".equalsIgnoreCase(action)) {
            if (!sMutedByHerBlock) {
                sMutedByHerBlock = true;
                applyPlayerMute(playerController, true);
            }
        } else if ("prompt".equalsIgnoreCase(action)) {
            String key = aid + ":" + hit.startMs;
            if (!key.equals(sPromptShownKey) && !isSkipSuppressed(aid, hit.startMs)) {
                sPromptShownKey = key;
                showSkipPromptButton(playerController, aid, hit.startMs, posMs, hit.endMs, durMs,
                        HerLang.tr("Пропустить ", "Skip ") + humanLabel(hit.category) + " (-" + deltaSec + HerLang.tr("с)", "s)"));
            }
        } else {
            if (!isSkipSuppressed(aid, hit.startMs)) {
                triggerSkip(playerController, aid, hit.startMs, posMs, hit.endMs, durMs,
                        HerLang.tr("Вставка пропущена", "Segment skipped"));
            }
        }
    }

    private static void applyPlayerMute(Object playerController, boolean mute) {
        try {
            Object pm = HerSpeedControl.getPlayerManager(playerController);
            if (pm == null) return;
            float vol = mute ? 0f : 1f;
            for (String name : new String[]{"LJL", "setVolume"}) {
                try {
                    Method sv = pm.getClass().getMethod(name, float.class, float.class);
                    sv.invoke(pm, vol, vol);
                    return;
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSoundBlocked(String musicTitle) {
        if (musicTitle == null || musicTitle.trim().isEmpty()) return false;
        try {
            JSONArray arr = new JSONArray(HerTokConfig.getSponsorBlockedSoundsJson());
            String low = musicTitle.toLowerCase(Locale.ROOT);
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim().toLowerCase(Locale.ROOT);
                if (!s.isEmpty() && low.contains(s)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static void addBlockedSound(String soundTitle) {
        if (soundTitle == null || soundTitle.trim().isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(HerTokConfig.getSponsorBlockedSoundsJson());
            String clean = soundTitle.trim();
            for (int i = 0; i < arr.length(); i++) {
                if (clean.equalsIgnoreCase(arr.optString(i, ""))) return;
            }
            arr.put(clean);
            HerTokConfig.setString(HerTokConfig.KEY_SPONSOR_BLOCKED_SOUNDS, arr.toString());
        } catch (Throwable ignored) {
        }
    }

    public static List<String> getBlockedSounds() {
        List<String> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(HerTokConfig.getSponsorBlockedSoundsJson());
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "").trim();
                if (!s.isEmpty()) out.add(s);
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    public static void removeBlockedSound(String title) {
        if (title == null) return;
        try {
            JSONArray arr = new JSONArray(HerTokConfig.getSponsorBlockedSoundsJson());
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!title.equalsIgnoreCase(s)) next.put(s);
            }
            HerTokConfig.setString(HerTokConfig.KEY_SPONSOR_BLOCKED_SOUNDS, next.toString());
        } catch (Throwable ignored) {
        }
    }

    private static boolean isSkipSuppressed(String aid, long anchorStartMs) {
        String key = aid + ":" + anchorStartMs;
        long now = System.currentTimeMillis();
        Long undoTs = UNDO_BYPASS_MS.get(key);
        if (undoTs != null && (now - undoTs) < 25000L) return true;
        Long skipTs = LAST_SKIPPED_MS.get(key);
        return skipTs != null && (now - skipTs) < 4500L;
    }

    private static void triggerSkip(
            Object playerController, String aid, long anchorStartMs,
            long undoMs, long targetMs, long durMs, String msg) {
        if (durMs <= 0L) return;
        long safeTarget = Math.min(durMs - 250L, Math.max(0L, targetMs));
        float pct = Math.min(99.4f, Math.max(0.2f, (safeTarget * 100.0f) / durMs));
        if (HerSpeedControl.seekToPercent(playerController, pct)) {
            if (LAST_SKIPPED_MS.size() > 200) LAST_SKIPPED_MS.clear();
            LAST_SKIPPED_MS.put(aid + ":" + anchorStartMs, System.currentTimeMillis());
            HerSeekBar.notifyExternalSeek(safeTarget, durMs);
            if (HerTokConfig.isSponsorToast()) {
                float undoPct = Math.max(0f, (undoMs * 100.0f) / durMs);
                showUndoBanner(playerController, aid, anchorStartMs, undoMs, durMs, undoPct, msg);
            }
        }
    }

    private static void showSkipPromptButton(
            Object playerController, String aid, long anchorStartMs,
            long curMs, long targetMs, long durMs, String label) {
        MAIN.post(() -> {
            try {
                Activity act = resolveControllerActivity(playerController);
                if (act == null || act.isFinishing()) return;
                View root = act.findViewById(android.R.id.content);
                if (!(root instanceof FrameLayout)) return;
                FrameLayout frame = (FrameLayout) root;

                View old = frame.findViewById(TAG_PROMPT_PILL);
                if (old != null) frame.removeView(old);

                HerTokTheme t = HerTokTheme.resolve(act);
                TextView pill = new TextView(act);
                pill.setId(TAG_PROMPT_PILL);
                pill.setText(label);
                pill.setTextSize(12.5f);
                pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                pill.setTextColor(Color.WHITE);
                int pH = HerMaxShapes.dp(act, 14);
                int pV = HerMaxShapes.dp(act, 9);
                pill.setPadding(pH, pV, pH, pV);
                pill.setBackground(HerMaxShapes.rounded(0xE8FF3B5C, 0x33FFFFFF, HerMaxShapes.dpf(act, 0.8f), HerMaxShapes.dpf(act, 20)));
                pill.setElevation(HerMaxShapes.dpf(act, 7));
                pill.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    frame.removeView(pill);
                    triggerSkip(playerController, aid, anchorStartMs, curMs, targetMs, durMs,
                            HerLang.tr("Вставка пропущена", "Segment skipped"));
                });

                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                lp.bottomMargin = HerMaxShapes.dp(act, 108);
                frame.addView(pill, lp);
                frame.postDelayed(() -> {
                    try {
                        frame.removeView(pill);
                        sPromptShownKey = "";
                    } catch (Throwable ignored) {
                    }
                }, 4200L);
            } catch (Throwable ignored) {
            }
        });
    }

    private static void showUndoBanner(
            Object playerController, String aid, long anchorStartMs,
            long undoMs, long durMs, float undoPct, String msg) {
        MAIN.post(() -> {
            try {
                Activity act = resolveControllerActivity(playerController);
                if (act == null || act.isFinishing()) return;
                View root = act.findViewById(android.R.id.content);
                if (!(root instanceof FrameLayout)) return;
                FrameLayout frame = (FrameLayout) root;

                View old = frame.findViewById(TAG_SKIP_PILL);
                if (old != null) frame.removeView(old);

                TextView pill = new TextView(act);
                pill.setId(TAG_SKIP_PILL);
                pill.setText(msg + HerLang.tr(" · Вернуть", " · Undo"));
                pill.setTextSize(12.5f);
                pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                pill.setTextColor(Color.WHITE);
                int pH = HerMaxShapes.dp(act, 16);
                int pV = HerMaxShapes.dp(act, 9);
                pill.setPadding(pH, pV, pH, pV);
                pill.setBackground(HerMaxShapes.rounded(
                        0xE614161D, 0x38FFFFFF, HerMaxShapes.dpf(act, 0.9f), HerMaxShapes.dpf(act, 999)));
                pill.setElevation(HerMaxShapes.dpf(act, 7));
                pill.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    if (UNDO_BYPASS_MS.size() > 120) UNDO_BYPASS_MS.clear();
                    UNDO_BYPASS_MS.put(aid + ":" + anchorStartMs, System.currentTimeMillis());
                    HerSpeedControl.seekToPercent(playerController, undoPct);
                    HerSeekBar.notifyExternalSeek(undoMs, durMs);
                    frame.removeView(pill);
                });

                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                lp.topMargin = HerMaxShapes.dp(act, 92);
                frame.addView(pill, lp);
                frame.postDelayed(() -> {
                    try {
                        frame.removeView(pill);
                    } catch (Throwable ignored) {
                    }
                }, 3600L);
            } catch (Throwable ignored) {
            }
        });
    }

    private static Activity resolveControllerActivity(Object playerController) {
        try {
            Method getCtx = playerController.getClass().getMethod("getContext");
            Object ctx = getCtx.invoke(playerController);
            if (ctx instanceof Activity) return (Activity) ctx;
        } catch (Throwable ignored) {
        }
        return HerTokProvider.getTopActivity();
    }

    // ---- Interactive Draggable Dual-Handle Waveform Selector ("Выделите фрагмент") ----

    public static void showMarkSegmentDialog(final Activity act) {
        if (act == null || act.isFinishing()) return;
        final String activeAid = resolveActiveAid();
        final HerTokDownloader.CapturedMedia media = !activeAid.isEmpty()
                ? HerTokDownloader.findByAid(activeAid)
                : HerTokDownloader.getLatest();
        final String targetAid = !activeAid.isEmpty()
                ? activeAid
                : (media != null && media.aid != null ? media.aid : "");
        if (targetAid.isEmpty()) {
            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Нет активного видео", "No active video"),
                    HerLang.tr("Открой видео в ленте, чтобы отметить рекламную вставку",
                            "Open a video in feed to mark a sponsor segment"),
                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            return;
        }

        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final long durMs = Math.max(5000L, HerSpeedControl.getLastDurMs() > 0L
                ? HerSpeedControl.getLastDurMs()
                : (media != null && media.durationSec > 0 ? media.durationSec * 1000L : 30000L));
        final long curPosMs = Math.max(0L, Math.min(durMs - 1500L, HerSpeedControl.getLastPosMs()));

        final long[] rangeMs = {
                curPosMs,
                Math.min(durMs, curPosMs + Math.min(10000L, Math.max(3000L, durMs / 4L)))
        };
        if (rangeMs[1] - rangeMs[0] < 1000L) {
            rangeMs[0] = Math.max(0L, durMs - 4000L);
            rangeMs[1] = durMs;
        }
        final String[] cat = {"sponsor"};

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        String who = (media != null && !media.handle.isEmpty())
                ? ("@" + media.handle)
                : (media != null && !media.author.isEmpty() ? media.author : (HerLang.tr("Видео #", "Video #") + targetAid));
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Выделите фрагмент", "Select segment"),
                who + HerLang.tr(" · длина ", " · length ") + formatMsShort(durMs)
                        + HerLang.tr(" · перетащи края", " · drag edges"));

        // 1. Sleek touch-draggable dual-handle waveform trim view
        final DraggableWaveformView wave = new DraggableWaveformView(act, theme, targetAid.hashCode(), durMs);
        wave.setRangeMs(rangeMs[0], rangeMs[1]);
        wave.setPlayheadMs(curPosMs);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(86 * d));
        wlp.bottomMargin = Math.round(10 * d);
        sheet.addView(wave, wlp);

        // 2. Compact Play preview + live timecode + quick "Начало/Конец здесь" strip
        LinearLayout ctrlRow = new LinearLayout(act);
        ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctrlRow.setGravity(Gravity.CENTER_VERTICAL);
        ctrlRow.setPadding(Math.round(10 * d), Math.round(8 * d), Math.round(10 * d), Math.round(8 * d));
        ctrlRow.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 16 * d));

        FrameLayout playBtn = new FrameLayout(act);
        playBtn.setBackground(HerMaxShapes.ripplePill(0xFFFF3B5C, 0x33FFFFFF, 0, 0f));
        ImageView playIv = new ImageView(act);
        playIv.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerVectorIcons.ICON_PLAY, Color.WHITE, true));
        playBtn.addView(playIv, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
        playBtn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            HerSpeedControl.seekToMs(rangeMs[0]);
            wave.setPlayheadMs(rangeMs[0]);
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(Math.round(36 * d), Math.round(36 * d));
        plp.rightMargin = Math.round(10 * d);
        ctrlRow.addView(playBtn, plp);

        LinearLayout timeCol = new LinearLayout(act);
        timeCol.setOrientation(LinearLayout.VERTICAL);
        final TextView timeTv = new TextView(act);
        timeTv.setTextSize(14f);
        timeTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        timeTv.setTextColor(theme.textPrimary);
        timeCol.addView(timeTv);

        final TextView spanTv = new TextView(act);
        spanTv.setTextSize(11.5f);
        spanTv.setTextColor(0xFFFF3B5C);
        spanTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        timeCol.addView(spanTv);
        ctrlRow.addView(timeCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final Runnable updateLabels = () -> {
            timeTv.setText(formatMsPrecise(rangeMs[0]) + "  -  " + formatMsPrecise(rangeMs[1]));
            double sec = Math.max(0.5, (rangeMs[1] - rangeMs[0]) / 1000.0);
            spanTv.setText(HerLang.trFmt("Пропуск %.1fс", "Skip %.1fs", sec));
        };

        TextView setStartBtn = makeMiniChip(act, theme, d, HerLang.tr("От сейчас", "Start here"), v -> {
            long livePos = HerSpeedControl.getLastPosMs();
            if (livePos >= 0L && livePos < durMs - 800L) {
                rangeMs[0] = livePos;
                if (rangeMs[1] <= rangeMs[0] + 800L) rangeMs[1] = Math.min(durMs, rangeMs[0] + 5000L);
                wave.setRangeMs(rangeMs[0], rangeMs[1]);
                wave.setPlayheadMs(livePos);
                updateLabels.run();
            }
        });
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sslp.rightMargin = Math.round(5 * d);
        ctrlRow.addView(setStartBtn, sslp);

        TextView setEndBtn = makeMiniChip(act, theme, d, HerLang.tr("До сейчас", "End here"), v -> {
            long livePos = HerSpeedControl.getLastPosMs();
            if (livePos > 800L && livePos <= durMs) {
                rangeMs[1] = livePos;
                if (rangeMs[0] >= rangeMs[1] - 800L) rangeMs[0] = Math.max(0L, rangeMs[1] - 5000L);
                wave.setRangeMs(rangeMs[0], rangeMs[1]);
                wave.setPlayheadMs(livePos);
                updateLabels.run();
            }
        });
        ctrlRow.addView(setEndBtn);

        LinearLayout.LayoutParams crRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crRowLp.bottomMargin = Math.round(10 * d);
        sheet.addView(ctrlRow, crRowLp);

        wave.setListener(new DraggableWaveformView.OnRangeListener() {
            @Override public void onRangeChanged(long startMs, long endMs) {
                rangeMs[0] = startMs;
                rangeMs[1] = endMs;
                updateLabels.run();
            }
            @Override public void onScrubFinished(long focusMs) {
                HerSpeedControl.seekToMs(focusMs);
                wave.setPlayheadMs(focusMs);
            }
        });

        // 3. Category pills (strict 1-line, uniform height!)
        final String[] catKeys = {"sponsor", "casino", "intro", "selfpromo"};
        final String[] catLabels = {
                HerLang.tr("Реклама", "Ad / Sponsor"),
                HerLang.tr("Казино", "Casino"),
                HerLang.tr("Интро", "Intro"),
                HerLang.tr("Промо", "Promo")
        };
        LinearLayout catRow = new LinearLayout(act);
        catRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams crlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        crlp.bottomMargin = Math.round(10 * d);
        final TextView[] catBtns = new TextView[catKeys.length];
        Runnable paintCats = () -> {
            for (int i = 0; i < catBtns.length; i++) {
                boolean on = catKeys[i].equals(cat[0]);
                catBtns[i].setTextColor(on ? Color.WHITE : theme.textPrimary);
                catBtns[i].setBackground(HerMaxShapes.rippleRounded(
                        on ? 0xFFFF3B5C : theme.surfaceElevated,
                        0x33FF3B5C,
                        on ? 0 : theme.strokeSubtle,
                        on ? 0f : Math.max(1f, 0.7f * d),
                        theme.isMinimal() ? 8 * d : 999f));
            }
        };
        for (int i = 0; i < catKeys.length; i++) {
            final int idx = i;
            TextView b = new TextView(act);
            b.setText(catLabels[i]);
            b.setTextSize(12f);
            b.setSingleLine(true);
            b.setGravity(Gravity.CENTER);
            b.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            b.setPadding(Math.round(8 * d), Math.round(9 * d), Math.round(8 * d), Math.round(9 * d));
            b.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                cat[0] = catKeys[idx];
                paintCats.run();
            });
            catBtns[i] = b;
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i + 1 < catKeys.length) blp.rightMargin = Math.round(6 * d);
            catRow.addView(b, blp);
        }
        paintCats.run();
        sheet.addView(catRow, crlp);

        // 4. Optional quick button to block this video's ad sound completely
        if (media != null && !media.musicTitle.isEmpty()) {
            String shortSnd = media.musicTitle.length() > 26
                    ? media.musicTitle.substring(0, 26) + "..."
                    : media.musicTitle;
            TextView blkSnd = HerMaxSheet.makePillBtn(act, theme,
                    HerLang.trFmt("Заглушать звук «%s»", "Mute sound \"%s\"", shortSnd), 2, v -> {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_SKIP, true);
                        addBlockedSound(media.musicTitle);
                        HerMaxSheet.showFloatingBanner(act,
                                HerLang.tr("Звук добавлен в HerBlock", "Sound added to HerBlock"),
                                media.musicTitle, HerMaxShapes.GlyphDrawable.ICON_SHIELD, 100);
                        dlg.dismiss();
                    });
            blkSnd.setTextSize(12f);
            LinearLayout.LayoutParams bslp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            bslp.bottomMargin = Math.round(8 * d);
            sheet.addView(blkSnd, bslp);
        }

        // 5. Full-width crimson Save CTA matching the waveform + Cancel
        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView saveBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сохранить фрагмент", "Save segment"), 1, v -> {
            HerTokConfig.setBoolean(HerTokConfig.KEY_SPONSOR_SKIP, true);
            addCustomSegment(targetAid, cat[0], rangeMs[0], rangeMs[1], true);
            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Фрагмент HerBlock сохранён", "HerBlock segment saved"),
                    formatMsShort(rangeMs[0]) + " - " + formatMsShort(rangeMs[1])
                            + " (" + humanLabel(cat[0]) + ")",
                    HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
            dlg.dismiss();
        });
        saveBtn.setTextColor(Color.WHITE);
        saveBtn.setBackground(HerMaxShapes.rippleRounded(
                0xFFFF3B5C, 0x33FFFFFF, 0, 0f, theme.isMinimal() ? 10 * d : 999f));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f);
        svlp.rightMargin = Math.round(8 * d);
        btns.addView(saveBtn, svlp);
        btns.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Отмена", "Cancel"), 2, v -> dlg.dismiss()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.7f));
        sheet.addView(btns);

        updateLabels.run();
        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static TextView makeMiniChip(Activity act, HerTokTheme theme, float d, String text, View.OnClickListener onClick) {
        TextView tv = new TextView(act);
        tv.setText(text);
        tv.setTextSize(10.8f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(theme.textPrimary);
        tv.setPadding(Math.round(8 * d), Math.round(6 * d), Math.round(8 * d), Math.round(6 * d));
        tv.setBackground(HerMaxShapes.rippleRounded(
                theme.surfaceCard, theme.primaryContainer, theme.strokeSubtle, Math.max(1f, 0.7f * d), 999f));
        tv.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            onClick.onClick(v);
        });
        return tv;
    }

    public static void showManageSegmentsSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        ensureLocalLoaded();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("База HerBlock", "HerBlock Database"),
                HerLang.tr("Твои отмеченные рекламные отрезки и заблокированные звуки",
                        "Your marked sponsor segments & blocked sounds"));

        ScrollView sv = new ScrollView(act);
        final LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        sheet.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.44f)));

        final Runnable[] render = new Runnable[1];
        render[0] = () -> {
            list.removeAllViews();
            List<String> sounds = getBlockedSounds();
            if (LOCAL_SEGS.isEmpty() && sounds.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(HerLang.tr(
                        "Пока нет своих меток.\nНажми «Поделиться -> Сохранить» или кнопку инструментов на ролике -> «HerBlock · Отметить рекламную вставку».",
                        "No custom segments yet.\nTap Share -> Save or the video tools button -> \"HerBlock · Mark sponsor segment\"."));
                empty.setTextColor(theme.textSecondary);
                empty.setTextSize(13f);
                empty.setPadding(Math.round(12 * d), Math.round(14 * d), Math.round(12 * d), Math.round(14 * d));
                empty.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 14 * d));
                list.addView(empty);
                return;
            }
            for (final Map.Entry<String, List<Segment>> e : LOCAL_SEGS.entrySet()) {
                StringBuilder sb = new StringBuilder();
                for (Segment s : e.getValue()) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(formatMsShort(s.startMs))
                            .append("-").append(formatMsShort(s.endMs))
                            .append(" (").append(humanLabel(s.category)).append(")");
                }
                View row = HerMaxSheet.buildActionRow(act, theme,
                        HerMaxShapes.GlyphDrawable.ICON_SHIELD, theme.catBg(6), theme.catFg(6),
                        HerLang.tr("Видео #", "Video #") + e.getKey(),
                        sb.toString() + HerLang.tr(" · Нажми, чтобы удалить", " · Tap to remove"),
                        () -> {
                            removeLocalSegments(e.getKey());
                            render[0].run();
                        });
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(7 * d);
                list.addView(row, rlp);
            }
            for (final String snd : sounds) {
                View row = HerMaxSheet.buildActionRow(act, theme,
                        HerMaxShapes.GlyphDrawable.ICON_VOLUME, theme.catBg(4), theme.catFg(4),
                        HerLang.tr("Звук: ", "Sound: ") + snd,
                        HerLang.tr("Авто-заглушение рекламы · Нажми, чтобы убрать", "Auto-mute ad sound · Tap to remove"),
                        () -> {
                            removeBlockedSound(snd);
                            render[0].run();
                        });
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(7 * d);
                list.addView(row, rlp);
            }
        };
        render[0].run();

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Готово", "Done"), 1, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(10 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    /** Custom touch-interactive dual-handle waveform trim selector (zero stock Android SeekBars). */
    private static final class DraggableWaveformView extends View {
        interface OnRangeListener {
            void onRangeChanged(long startMs, long endMs);
            void onScrubFinished(long focusMs);
        }

        private static final int MODE_NONE = 0;
        private static final int MODE_LEFT = 1;
        private static final int MODE_RIGHT = 2;
        private static final int MODE_BODY = 3;

        private final HerTokTheme theme;
        private final long durMs;
        private final float[] heights = new float[56];
        private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint barPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint zonePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint handlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chevronPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursorPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private final Path chevPath = new Path();

        private long startMs = 0L;
        private long endMs = 5000L;
        private long playheadMs = 0L;
        private int dragMode = MODE_NONE;
        private float downX = 0f;
        private long downStartMs = 0L;
        private long downEndMs = 0L;
        private int lastTickSec = -1;
        private OnRangeListener listener;

        DraggableWaveformView(Context ctx, HerTokTheme theme, int seed, long durMs) {
            super(ctx);
            this.theme = theme;
            this.durMs = Math.max(2000L, durMs);
            for (int i = 0; i < heights.length; i++) {
                double p = (seed & 0xFF) * 0.03 + i * 0.63;
                double v = 0.24 + 0.68 * Math.abs(Math.sin(p) * Math.cos(i * 0.29 + 0.5));
                heights[i] = (float) v;
            }
            chevronPaint.setStyle(Paint.Style.STROKE);
            chevronPaint.setStrokeCap(Paint.Cap.ROUND);
            chevronPaint.setStrokeJoin(Paint.Join.ROUND);
            chevronPaint.setColor(Color.WHITE);
            cursorPaint.setColor(0xDDFFFFFF);
        }

        void setListener(OnRangeListener l) {
            this.listener = l;
        }

        void setRangeMs(long s, long e) {
            this.startMs = Math.max(0L, Math.min(durMs - 800L, s));
            this.endMs = Math.max(this.startMs + 800L, Math.min(durMs, e));
            invalidate();
        }

        void setPlayheadMs(long p) {
            this.playheadMs = Math.max(0L, Math.min(durMs, p));
            invalidate();
        }

        private float padH() {
            return 18f * getResources().getDisplayMetrics().density;
        }

        private float msToX(long ms) {
            float p = padH();
            float usable = Math.max(1f, getWidth() - p * 2f);
            return p + usable * (Math.max(0L, Math.min(durMs, ms)) / (float) durMs);
        }

        private long xToMs(float x) {
            float p = padH();
            float usable = Math.max(1f, getWidth() - p * 2f);
            float f = Math.max(0f, Math.min(1f, (x - p) / usable));
            long raw = Math.round(f * durMs);
            return (raw / 100L) * 100L;
        }

        @Override
        public boolean onTouchEvent(MotionEvent ev) {
            float d = getResources().getDisplayMetrics().density;
            float x = ev.getX();
            float sx = msToX(startMs);
            float ex = msToX(endMs);
            float hitR = 26f * d;

            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: {
                    ViewParent vp = getParent();
                    if (vp != null) vp.requestDisallowInterceptTouchEvent(true);
                    downX = x;
                    downStartMs = startMs;
                    downEndMs = endMs;
                    float distL = Math.abs(x - sx);
                    float distR = Math.abs(x - ex);
                    if (distL <= hitR && distL <= distR) {
                        dragMode = MODE_LEFT;
                    } else if (distR <= hitR) {
                        dragMode = MODE_RIGHT;
                    } else if (x > sx && x < ex) {
                        dragMode = MODE_BODY;
                    } else {
                        dragMode = (x < sx) ? MODE_LEFT : MODE_RIGHT;
                        applySingleEdge(dragMode, xToMs(x));
                    }
                    lastTickSec = -1;
                    invalidate();
                    return true;
                }
                case MotionEvent.ACTION_MOVE: {
                    if (dragMode == MODE_NONE) return false;
                    if (dragMode == MODE_BODY) {
                        float usable = Math.max(1f, getWidth() - padH() * 2f);
                        long deltaMs = Math.round(((x - downX) / usable) * durMs);
                        deltaMs = (deltaMs / 100L) * 100L;
                        long span = downEndMs - downStartMs;
                        long ns = Math.max(0L, Math.min(durMs - span, downStartMs + deltaMs));
                        long ne = ns + span;
                        if (ns != startMs || ne != endMs) {
                            startMs = ns;
                            endMs = ne;
                            maybeTick((int) (startMs / 1000L));
                            if (listener != null) listener.onRangeChanged(startMs, endMs);
                            invalidate();
                        }
                    } else {
                        applySingleEdge(dragMode, xToMs(x));
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    int finished = dragMode;
                    dragMode = MODE_NONE;
                    invalidate();
                    if (listener != null && finished != MODE_NONE) {
                        long focus = (finished == MODE_RIGHT) ? Math.max(startMs, endMs - 1200L) : startMs;
                        listener.onScrubFinished(focus);
                    }
                    return true;
                }
                default:
                    return false;
            }
        }

        private void applySingleEdge(int mode, long targetMs) {
            if (mode == MODE_LEFT) {
                long ns = Math.max(0L, Math.min(endMs - 800L, targetMs));
                if (ns != startMs) {
                    startMs = ns;
                    maybeTick((int) (startMs / 1000L));
                    if (listener != null) listener.onRangeChanged(startMs, endMs);
                    invalidate();
                }
            } else if (mode == MODE_RIGHT) {
                long ne = Math.min(durMs, Math.max(startMs + 800L, targetMs));
                if (ne != endMs) {
                    endMs = ne;
                    maybeTick((int) (endMs / 1000L));
                    if (listener != null) listener.onRangeChanged(startMs, endMs);
                    invalidate();
                }
            }
        }

        private void maybeTick(int sec) {
            if (sec != lastTickSec) {
                lastTickSec = sec;
                if (HerTokConfig.isHapticsEnabled()) {
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                }
            }
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;
            float d = getResources().getDisplayMetrics().density;
            float p = padH();
            float usableW = Math.max(1f, w - p * 2f);

            // Outer rounded card surface
            bgPaint.setColor(theme.surfaceElevated);
            rf.set(0, 0, w, h);
            canvas.drawRoundRect(rf, 16 * d, 16 * d, bgPaint);

            float sx = msToX(startMs);
            float ex = msToX(endMs);
            float topY = 8 * d;
            float botY = h - 8 * d;

            // Highlighted crimson ad selection fill
            zonePaint.setColor(0x33FF3B5C);
            rf.set(sx, topY, Math.max(sx + 6 * d, ex), botY);
            canvas.drawRoundRect(rf, 10 * d, 10 * d, zonePaint);

            // Waveform bars
            int n = heights.length;
            float step = usableW / n;
            float barW = Math.max(2f * d, step * 0.54f);
            float cy = h * 0.5f;
            float maxHalf = (botY - topY) * 0.38f;
            for (int i = 0; i < n; i++) {
                float cx = p + (i + 0.5f) * step;
                boolean inSkip = cx >= sx && cx <= ex;
                barPaint.setColor(inSkip ? 0xFFFF3B5C : ((theme.textSecondary & 0x00FFFFFF) | 0x55000000));
                float hh = maxHalf * heights[i];
                rf.set(cx - barW * 0.5f, cy - hh, cx + barW * 0.5f, cy + hh);
                canvas.drawRoundRect(rf, barW * 0.5f, barW * 0.5f, barPaint);
            }

            // Live playhead hairline
            float px = msToX(playheadMs);
            rf.set(px - 1f * d, topY + 2 * d, px + 1f * d, botY - 2 * d);
            canvas.drawRoundRect(rf, d, d, cursorPaint);

            // Crisp top & bottom crimson frame bars connecting the two draggable handles
            handlePaint.setColor(0xFFFF3B5C);
            float railH = 2.4f * d;
            canvas.drawRect(sx, topY, ex, topY + railH, handlePaint);
            canvas.drawRect(sx, botY - railH, ex, botY, handlePaint);

            // Left & right draggable handle capsules with white < and > chevrons
            float hw = 16f * d;
            drawHandle(canvas, sx - hw * 0.5f, topY, sx + hw * 0.5f, botY, true, dragMode == MODE_LEFT, d);
            drawHandle(canvas, ex - hw * 0.5f, topY, ex + hw * 0.5f, botY, false, dragMode == MODE_RIGHT, d);
        }

        private void drawHandle(
                Canvas canvas, float l, float t, float r, float b,
                boolean isLeft, boolean active, float d) {
            handlePaint.setColor(active ? 0xFFFF5C77 : 0xFFFF3B5C);
            rf.set(l, t, r, b);
            canvas.drawRoundRect(rf, 7 * d, 7 * d, handlePaint);

            float cx = (l + r) * 0.5f;
            float cy = (t + b) * 0.5f;
            float cw = 2.6f * d;
            float ch = 4.6f * d;
            chevronPaint.setStrokeWidth(Math.max(1.5f, 1.8f * d));
            chevPath.rewind();
            if (isLeft) {
                chevPath.moveTo(cx + cw * 0.5f, cy - ch);
                chevPath.lineTo(cx - cw * 0.6f, cy);
                chevPath.lineTo(cx + cw * 0.5f, cy + ch);
            } else {
                chevPath.moveTo(cx - cw * 0.5f, cy - ch);
                chevPath.lineTo(cx + cw * 0.6f, cy);
                chevPath.lineTo(cx - cw * 0.5f, cy + ch);
            }
            canvas.drawPath(chevPath, chevronPaint);
        }
    }

    // ---- Cloud RTDB Crowd Segments (/hertok/segments/<aid>.json) ----

    private static void fetchCloudSegmentsAsync(final String aid) {
        if (CLOUD_SEGS.size() > 260) CLOUD_SEGS.clear();
        CLOUD_SEGS.put(aid, Collections.emptyList());
        NET_POOL.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String ep = HerTokConfig.RTDB_BASE + "/segments/" + URLEncoder.encode(aid, "UTF-8") + ".json";
                conn = (HttpURLConnection) new URL(ep).openConnection();
                conn.setConnectTimeout(4500);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "HerTok/3.2.1");
                if (conn.getResponseCode() == 200) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    try (InputStream in = conn.getInputStream()) {
                        byte[] buf = new byte[2048];
                        int n;
                        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    }
                    String raw = bos.toString("UTF-8").trim();
                    if (raw.startsWith("{")) {
                        JSONObject root = new JSONObject(raw);
                        List<Segment> parsed = new ArrayList<>();
                        Iterator<String> ks = root.keys();
                        while (ks.hasNext()) {
                            JSONObject o = root.optJSONObject(ks.next());
                            if (o == null) continue;
                            long s = o.optLong("s", 0L);
                            long e = o.optLong("e", 0L);
                            if (e > s + 400L) {
                                parsed.add(new Segment(o.optString("c", "sponsor"), s, e, false));
                            }
                        }
                        if (!parsed.isEmpty()) {
                            CLOUD_SEGS.put(aid, parsed);
                            HerSeekBar.requestRedraw();
                        }
                    }
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void uploadCloudSegmentAsync(final String aid, final Segment seg) {
        NET_POOL.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String key = (seg.startMs / 1000L) + "_" + (seg.endMs / 1000L);
                String ep = HerTokConfig.RTDB_BASE + "/segments/"
                        + URLEncoder.encode(aid, "UTF-8") + "/" + key + ".json";
                JSONObject o = new JSONObject();
                o.put("c", seg.category);
                o.put("s", seg.startMs);
                o.put("e", seg.endMs);
                o.put("t", System.currentTimeMillis() / 1000L);
                conn = (HttpURLConnection) new URL(ep).openConnection();
                conn.setRequestMethod("PUT");
                conn.setDoOutput(true);
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(7000);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(o.toString().getBytes(StandardCharsets.UTF_8));
                }
                conn.getResponseCode();
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static void fetchSegmentsAsync(String ytId) {
        SEG_CACHE.put(ytId, Collections.emptyList());
        NET_POOL.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://sponsor.ajay.app/api/skipSegments?videoID=" + ytId);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(4500);
                conn.setReadTimeout(5000);
                conn.setRequestProperty("User-Agent", "HerTok/3.2.1");
                if (conn.getResponseCode() == 200) {
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    try (InputStream in = conn.getInputStream()) {
                        byte[] buf = new byte[4096];
                        int n;
                        while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                    }
                    JSONArray arr = new JSONArray(bos.toString("UTF-8"));
                    List<Segment> list = new ArrayList<>();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.optJSONObject(i);
                        if (o == null) continue;
                        JSONArray pair = o.optJSONArray("segment");
                        if (pair == null || pair.length() < 2) continue;
                        long sMs = Math.round(pair.optDouble(0, 0.0) * 1000.0);
                        long eMs = Math.round(pair.optDouble(1, 0.0) * 1000.0);
                        if (eMs > sMs + 500L) list.add(new Segment(o.optString("category", "sponsor"), sMs, eMs));
                    }
                    SEG_CACHE.put(ytId, list);
                    if (!list.isEmpty()) HerSeekBar.requestRedraw();
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String formatMsShort(long ms) {
        int s = Math.max(0, (int) (ms / 1000L));
        return String.format(Locale.US, "%02d:%02d", s / 60, s % 60);
    }

    private static String formatMsPrecise(long ms) {
        long clamped = Math.max(0L, ms);
        long totalSec = clamped / 1000L;
        long tenths = (clamped % 1000L) / 100L;
        return String.format(Locale.US, "%02d:%02d.%d", totalSec / 60L, totalSec % 60L, tenths);
    }

    public static String actionTitle(String action) {
        if ("mute".equalsIgnoreCase(action)) return HerLang.tr("Заглушить звук", "Mute sound");
        if ("prompt".equalsIgnoreCase(action)) return HerLang.tr("Кнопка пропуска", "Skip button");
        return HerLang.tr("Авто-пропуск", "Auto-skip");
    }

    private static String humanLabel(String category) {
        String c = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if ("intro".equals(c)) return HerLang.tr("интро", "intro");
        if ("outro".equals(c)) return HerLang.tr("конец", "outro");
        if ("casino".equals(c)) return HerLang.tr("казино", "casino");
        if ("selfpromo".equals(c)) return HerLang.tr("самореклама", "self-promo");
        if ("interaction".equals(c)) return HerLang.tr("напоминание", "interaction");
        return HerLang.tr("реклама", "sponsor");
    }
}
