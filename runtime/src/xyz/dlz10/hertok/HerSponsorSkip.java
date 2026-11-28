/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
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
 * Clean-room SponsorSkip controller: skips SponsorBlock segments (for reposted YouTube IDs
 * extracted from captions) and configurable opening intro bumpers, with an interactive
 * Material You 3 Undo capsule (All Rights Reserved, @dlz10.xyz).
 */
public final class HerSponsorSkip {
    private static final int TAG_SKIP_PILL = 0x7F485350;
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

    private HerSponsorSkip() {}

    public static void indexCaption(String aid, String desc) {
        if (aid == null || aid.isEmpty() || desc == null || desc.isEmpty()) return;
        if (AID_TO_YT.size() > 300) AID_TO_YT.clear();
        Matcher m = YT_PATTERN.matcher(desc);
        if (m.find()) {
            String ytId = m.group(1);
            if (ytId != null && !ytId.isEmpty()) {
                AID_TO_YT.put(aid, ytId);
            }
        }
    }

    public static void onProgress(Object playerController, String aid, long posMs, long durMs) {
        if (!HerTokConfig.isSponsorSkip() || playerController == null || aid == null || aid.isEmpty() || durMs < 6000L) {
            return;
        }

        // 1. Optional configurable intro auto-skip for long videos (>= 25s)
        int introSec = HerTokConfig.getSkipIntroSec();
        if (introSec > 0 && durMs >= 25000L && posMs >= 250L && posMs < (introSec * 1000L - 300L)) {
            if (!wasRecentlySkipped(aid, 0L)) {
                triggerSkip(playerController, aid, posMs, introSec * 1000L, durMs, "Пропущено вступление " + introSec + "с");
                return;
            }
        }

        // 2. Async SponsorBlock lookup for indexed YouTube IDs referenced in descriptions
        String ytId = AID_TO_YT.get(aid);
        if (ytId == null) return;
        List<Segment> segments = SEG_CACHE.get(ytId);
        if (segments == null) {
            fetchSegmentsAsync(ytId);
            return;
        }
        for (Segment seg : segments) {
            if (posMs >= seg.startMs && posMs < seg.endMs - 400L && !wasRecentlySkipped(aid, seg.startMs)) {
                triggerSkip(playerController, aid, posMs, seg.endMs, durMs, "Пропущен сегмент (" + humanLabel(seg.category) + ")");
                return;
            }
        }
    }

    private static boolean wasRecentlySkipped(String aid, long anchorMs) {
        Long ts = LAST_SKIPPED_MS.get(aid + ":" + anchorMs);
        return ts != null && (System.currentTimeMillis() - ts) < 6000L;
    }

    private static void triggerSkip(
            Object playerController,
            String aid,
            long undoMs,
            long targetMs,
            long durMs,
            String msg) {
        if (durMs <= 0L) return;
        float pct = Math.min(99.2f, Math.max(0.5f, (targetMs * 100.0f) / durMs));
        LAST_SKIPPED_MS.put(aid + ":" + undoMs, System.currentTimeMillis());
        if (!HerSpeedControl.seekToPercent(playerController, pct)) return;

        if (!HerTokConfig.isSponsorToast()) return;
        float undoPct = Math.max(0f, (undoMs * 100.0f) / durMs);
        Activity act = extractActivity(playerController);
        if (act != null) {
            MAIN.post(() -> showUndoPill(act, msg, playerController, undoPct));
        }
    }

    private static Activity extractActivity(Object controller) {
        try {
            Method m = controller.getClass().getMethod("getContext");
            Object ctx = m.invoke(controller);
            return ctx instanceof Activity ? (Activity) ctx : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void showUndoPill(Activity act, String label, Object controller, float undoPct) {
        if (act.isFinishing() || act.isDestroyed()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout content = (FrameLayout) root;

        View prev = content.findViewById(TAG_SKIP_PILL);
        if (prev != null) content.removeView(prev);

        HerTokTheme t = HerTokTheme.resolve(act);
        TextView pill = new TextView(act);
        pill.setId(TAG_SKIP_PILL);
        pill.setText(label + "  ·  Отменить");
        pill.setTextSize(12.5f);
        pill.setTypeface(Typeface.DEFAULT_BOLD);
        pill.setTextColor(t.badgeTint);
        pill.setPadding(HerMaxShapes.dp(act, 14), HerMaxShapes.dp(act, 9), HerMaxShapes.dp(act, 14), HerMaxShapes.dp(act, 9));
        pill.setBackground(HerMaxShapes.squircleCard(t.surfaceCard, t.primaryAccent, HerMaxShapes.dpf(act, 18)));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = HerMaxShapes.dp(act, 96);

        Runnable dismiss = () -> {
            View cur = content.findViewById(TAG_SKIP_PILL);
            if (cur == pill) content.removeView(pill);
        };
        pill.setOnClickListener(v -> {
            HerSpeedControl.seekToPercent(controller, undoPct);
            dismiss.run();
        });
        content.addView(pill, lp);
        MAIN.postDelayed(dismiss, 3600L);
    }

    private static void fetchSegmentsAsync(String ytId) {
        if (SEG_CACHE.size() > 200) SEG_CACHE.clear();
        SEG_CACHE.put(ytId, Collections.emptyList());
        NET_POOL.execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL("https://sponsor.ajay.app/api/skipSegments?videoID=" + ytId
                        + "&categories=[%22sponsor%22,%22selfpromo%22,%22interaction%22,%22intro%22,%22outro%22]");
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(2500);
                conn.setReadTimeout(2500);
                if (conn.getResponseCode() != 200) return;
                byte[] bytes = readAll(conn.getInputStream());
                JSONArray arr = new JSONArray(new String(bytes, "UTF-8"));
                List<Segment> parsed = new ArrayList<>();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    JSONArray seg = obj.optJSONArray("segment");
                    if (seg == null || seg.length() < 2) continue;
                    long s = Math.round(seg.optDouble(0, 0) * 1000.0);
                    long e = Math.round(seg.optDouble(1, 0) * 1000.0);
                    if (e - s >= 800L) {
                        parsed.add(new Segment(obj.optString("category", "sponsor"), s, e));
                    }
                }
                SEG_CACHE.put(ytId, parsed);
            } catch (Throwable ignored) {
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static byte[] readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[2048];
        int n;
        while ((n = in.read(buf)) >= 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static String humanLabel(String cat) {
        if (cat == null) return "интеграция";
        String c = cat.toLowerCase(Locale.ROOT);
        if ("selfpromo".equals(c)) return "самопромо";
        if ("intro".equals(c)) return "интро";
        if ("outro".equals(c)) return "аутро";
        if ("interaction".equals(c)) return "подписка";
        return "реклама";
    }
}
