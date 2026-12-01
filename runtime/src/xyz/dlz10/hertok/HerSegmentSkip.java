/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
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
 * Automated intro and tagged-segment skipper with an Undo pill overlay.
 */
public final class HerSegmentSkip {
    private static final int TAG_SKIP_PILL = 0x7F485351;
    private static final ExecutorService NET_POOL = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Pattern YT_PATTERN = Pattern.compile(
            "(?:youtube\\.com/watch\\?v=|youtu\\.be/|youtube\\.com/shorts/)([A-Za-z0-9_-]{11})");

    private static final Map<String, String> AID_TO_YT = new ConcurrentHashMap<>();
    private static final Map<String, List<Segment>> SEG_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_SKIPPED_MS = new ConcurrentHashMap<>();

    public static final class Segment {
        public final String category;
        public final long startMs;
        public final long endMs;

        public Segment(String category, long startMs, long endMs) {
            this.category = category;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private HerSegmentSkip() {}

    public static void indexCaption(String aid, String desc) {
        if (aid == null || aid.isEmpty() || desc == null || desc.isEmpty()) return;
        if (AID_TO_YT.size() > 300) AID_TO_YT.clear();
        Matcher m = YT_PATTERN.matcher(desc);
        if (m.find()) {
            String ytId = m.group(1);
            if (ytId != null && !ytId.isEmpty()) AID_TO_YT.put(aid, ytId);
        }
    }

    public static void onProgress(Object playerController, String aid, long posMs, long durMs) {
        if (!HerTokConfig.isSponsorSkip() || playerController == null || aid == null || aid.isEmpty() || durMs < 6000L) {
            return;
        }
        int introSec = HerTokConfig.getSkipIntroSec();
        if (introSec > 0 && durMs >= 25000L && posMs >= 250L && posMs < (introSec * 1000L - 300L)) {
            if (!wasRecentlySkipped(aid, 0L)) {
                triggerSkip(playerController, aid, posMs, introSec * 1000L, durMs, "Пропущено вступление " + introSec + "с");
                return;
            }
        }
        String ytId = AID_TO_YT.get(aid);
        if (ytId == null) return;
        List<Segment> segments = SEG_CACHE.get(ytId);
        if (segments == null) {
            fetchSegmentsAsync(ytId);
            return;
        }
        for (Segment seg : segments) {
            if (posMs >= seg.startMs && posMs < seg.endMs - 400L && !wasRecentlySkipped(aid, seg.startMs)) {
                triggerSkip(playerController, aid, posMs, seg.endMs, durMs, "Пропущено (" + humanLabel(seg.category) + ")");
                return;
            }
        }
    }

    private static boolean wasRecentlySkipped(String aid, long anchorMs) {
        Long ts = LAST_SKIPPED_MS.get(aid + ":" + anchorMs);
        return ts != null && (System.currentTimeMillis() - ts) < 6000L;
    }

    private static void triggerSkip(
            Object playerController, String aid, long undoMs, long targetMs, long durMs, String msg) {
        if (durMs <= 0L) return;
        float pct = Math.min(99.2f, Math.max(0.5f, (targetMs * 100.0f) / durMs));
        if (HerSpeedControl.seekToPercent(playerController, pct)) {
            if (LAST_SKIPPED_MS.size() > 200) LAST_SKIPPED_MS.clear();
            LAST_SKIPPED_MS.put(aid + ":" + targetMs, System.currentTimeMillis());
            LAST_SKIPPED_MS.put(aid + ":0", System.currentTimeMillis());
            if (HerTokConfig.isSponsorToast()) {
                float undoPct = Math.max(0f, (undoMs * 100.0f) / durMs);
                showUndoBanner(playerController, undoPct, msg);
            }
        }
    }

    private static void showUndoBanner(Object playerController, float undoPct, String msg) {
        MAIN.post(() -> {
            try {
                Method getCtx = playerController.getClass().getMethod("getContext");
                Object ctx = getCtx.invoke(playerController);
                if (!(ctx instanceof Activity)) return;
                Activity act = (Activity) ctx;
                View root = act.findViewById(android.R.id.content);
                if (!(root instanceof FrameLayout)) return;
                FrameLayout frame = (FrameLayout) root;

                View old = frame.findViewById(TAG_SKIP_PILL);
                if (old != null) frame.removeView(old);

                HerTokTheme t = HerTokTheme.resolve(act);
                TextView pill = new TextView(act);
                pill.setId(TAG_SKIP_PILL);
                pill.setText(msg + " · Вернуть");
                pill.setTextSize(12.5f);
                pill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                pill.setTextColor(t.textPrimary);
                int pH = HerMaxShapes.dp(act, 14);
                int pV = HerMaxShapes.dp(act, 8);
                pill.setPadding(pH, pV, pH, pV);
                pill.setBackground(HerMaxShapes.squircleCard(t.primaryContainer, t.primaryAccent, HerMaxShapes.dpf(act, 18)));
                pill.setElevation(HerMaxShapes.dpf(act, 6));
                pill.setOnClickListener(v -> {
                    HerSpeedControl.seekToPercent(playerController, undoPct);
                    frame.removeView(pill);
                });

                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                lp.bottomMargin = HerMaxShapes.dp(act, 92);
                frame.addView(pill, lp);
                frame.postDelayed(() -> {
                    try {
                        frame.removeView(pill);
                    } catch (Throwable ignored) {
                    }
                }, 3200L);
            } catch (Throwable ignored) {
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
                conn.setRequestProperty("User-Agent", "HerTok/2.1");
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
                }
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String humanLabel(String category) {
        String c = category == null ? "" : category.toLowerCase(Locale.ROOT);
        if ("intro".equals(c)) return "интро";
        if ("outro".equals(c)) return "конец";
        if ("selfpromo".equals(c)) return "самореклама";
        if ("interaction".equals(c)) return "напоминание";
        return "реклама";
    }
}
