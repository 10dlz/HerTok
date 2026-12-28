/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import com.ss.android.ugc.aweme.music.model.Music;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * HerMusic Library & Profile Anthem ("Трек в профиле"):
 * - Reads the REAL Music model directly from TikTok's MusicDetailActivity (LLJJL / Music)
 * - Injects native-looking "В мою музыку" & "В профиль" buttons right inside the Sound Detail header
 * - Pre-caches track audio locally via HerTokDownloader's authenticated CDN headers so playback NEVER 403s
 * - Syncs Profile Anthem to Firebase RTDB (/hertok/styles/<uid>.json) and refreshes Profile immediately
 */
public final class HerMusicHub {
    private static final String PREFS = "hertok_music_hub";
    private static final String KEY_TRACKS = "tracks_v1";
    private static final int MAX_TRACKS = 140;
    private static final int TAG_MUSIC_DETAIL_ROW = 0x7F486301;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static final Map<String, MusicTrack> LIBRARY = Collections.synchronizedMap(new LinkedHashMap<>());
    private static volatile boolean sLoaded = false;

    public static final class MusicTrack {
        public final String id;
        public final String title;
        public final String author;
        public final String audioUrl;
        public final String localPath;
        public final String coverUrl;
        public final String aid;
        public final long savedAtMs;

        public MusicTrack(String id, String title, String author, String audioUrl,
                          String coverUrl, String aid, long savedAtMs) {
            this(id, title, author, audioUrl, "", coverUrl, aid, savedAtMs);
        }

        public MusicTrack(String id, String title, String author, String audioUrl, String localPath,
                          String coverUrl, String aid, long savedAtMs) {
            this.id = (id == null || id.trim().isEmpty()) ? ("trk_" + Math.abs((audioUrl + title).hashCode())) : id.trim();
            this.title = (title == null || title.trim().isEmpty()) ? HerLang.tr("Звук TikTok", "TikTok Sound") : title.trim();
            this.author = (author == null || author.trim().isEmpty()) ? "TikTok" : author.trim();
            this.audioUrl = audioUrl == null ? "" : audioUrl.trim();
            this.localPath = localPath == null ? "" : localPath.trim();
            this.coverUrl = coverUrl == null ? "" : coverUrl.trim();
            this.aid = aid == null ? "" : aid.trim();
            this.savedAtMs = savedAtMs > 0L ? savedAtMs : System.currentTimeMillis();
        }

        public MusicTrack withLocalPath(String lp) {
            return new MusicTrack(id, title, author, audioUrl, lp, coverUrl, aid, savedAtMs);
        }

        public String bestPlaybackSource() {
            if (!localPath.isEmpty()) {
                File f = new File(localPath);
                if (f.isFile() && f.length() > 2048L) return localPath;
            }
            return audioUrl;
        }

        public JSONObject toJson() {
            JSONObject o = new JSONObject();
            try {
                o.put("id", id);
                o.put("t", title);
                o.put("a", author);
                o.put("u", audioUrl);
                if (!localPath.isEmpty()) o.put("lp", localPath);
                o.put("c", coverUrl);
                o.put("aid", aid);
                o.put("ts", savedAtMs);
            } catch (Throwable ignored) {
            }
            return o;
        }

        public static MusicTrack fromJson(JSONObject o) {
            if (o == null) return null;
            String u = o.optString("u", "").trim();
            String lp = o.optString("lp", "").trim();
            String t = o.optString("t", "").trim();
            if (u.isEmpty() && lp.isEmpty() && t.isEmpty()) return null;
            return new MusicTrack(
                    o.optString("id", ""),
                    t,
                    o.optString("a", ""),
                    u,
                    lp,
                    o.optString("c", ""),
                    o.optString("aid", ""),
                    o.optLong("ts", 0L));
        }
    }

    private HerMusicHub() {}

    public static void ensureLoaded() {
        if (sLoaded) return;
        synchronized (HerMusicHub.class) {
            if (sLoaded) return;
            sLoaded = true;
            try {
                Context ctx = HerTokConfig.getAppContext();
                if (ctx == null) return;
                String raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TRACKS, "");
                if (raw == null || raw.isEmpty()) return;
                JSONArray arr = new JSONArray(raw);
                for (int i = 0; i < arr.length(); i++) {
                    MusicTrack tr = MusicTrack.fromJson(arr.optJSONObject(i));
                    if (tr != null) LIBRARY.put(tr.id, tr);
                }
            } catch (Throwable ignored) {
            }
        }
    }

    private static void saveLibrary() {
        try {
            Context ctx = HerTokConfig.getAppContext();
            if (ctx == null) return;
            JSONArray arr = new JSONArray();
            synchronized (LIBRARY) {
                for (MusicTrack tr : LIBRARY.values()) {
                    arr.put(tr.toJson());
                }
            }
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putString(KEY_TRACKS, arr.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    public static int count() {
        ensureLoaded();
        return LIBRARY.size();
    }

    public static boolean hasTrack(String id) {
        ensureLoaded();
        return id != null && LIBRARY.containsKey(id);
    }

    public static List<MusicTrack> getAll() {
        ensureLoaded();
        List<MusicTrack> out;
        synchronized (LIBRARY) {
            out = new ArrayList<>(LIBRARY.values());
        }
        Collections.reverse(out);
        return out;
    }

    public static MusicTrack getOwnProfileAnthem() {
        String raw = HerTokConfig.getProfAnthemJson();
        if (raw == null || raw.trim().isEmpty()) return null;
        try {
            return MusicTrack.fromJson(new JSONObject(raw));
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static MusicTrack buildTrackFromMedia(HerTokDownloader.CapturedMedia media) {
        if (media == null) return null;
        String url = !media.audioUrl.isEmpty() ? media.audioUrl : media.videoUrl;
        if (url.isEmpty()) return null;
        String title = !media.musicTitle.isEmpty() ? media.musicTitle
                : (!media.title.isEmpty()
                        ? (media.title.length() > 42 ? media.title.substring(0, 42) + "..." : media.title)
                        : (HerLang.tr("Звук @", "Sound @") + (media.handle.isEmpty() ? media.author : media.handle)));
        String author = !media.musicAuthor.isEmpty() ? media.musicAuthor
                : (!media.handle.isEmpty() ? ("@" + media.handle) : media.author);
        String id = "m_" + (media.aid != null && !media.aid.isEmpty() ? media.aid : String.valueOf(Math.abs(url.hashCode())));
        return new MusicTrack(id, title, author, url, "", media.coverUrl, media.aid, System.currentTimeMillis());
    }

    public static MusicTrack buildTrackFromMusicModel(Music mus) {
        if (mus == null) return null;
        try {
            List<String> urls = HerTokDownloader.extractAudioUrls(mus);
            String url = urls.isEmpty() ? "" : urls.get(0);
            if (url.isEmpty()) return null;
            String title = reflectStr(mus, "getMusicName");
            String author = reflectStr(mus, "getAuthorName");
            String mid = reflectStr(mus, "getMid");
            if (mid.isEmpty()) mid = String.valueOf(Math.abs(url.hashCode()));
            String cover = "";
            for (String cm : new String[]{"getCoverMedium", "getCoverThumb", "getCoverLarge"}) {
                try {
                    Object um = mus.getClass().getMethod(cm).invoke(mus);
                    if (um instanceof UrlModel) {
                        cover = HerTokDownloader.firstUrl((UrlModel) um);
                        if (!cover.isEmpty()) break;
                    }
                } catch (Throwable ignored) {
                }
            }
            return new MusicTrack("mid_" + mid,
                    title.isEmpty() ? "Original Sound" : title,
                    author.isEmpty() ? "TikTok" : author,
                    url, "", cover, "", System.currentTimeMillis());
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean saveFromMedia(Context ctx, HerTokDownloader.CapturedMedia media) {
        MusicTrack tr = buildTrackFromMedia(media);
        if (tr == null) {
            if (ctx != null) {
                HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Аудиодорожка не найдена", "Audio track not found"),
                        HerLang.tr("Открой ролик со звуком, чтобы сохранить в HerMusic",
                                "Open a video with sound to save to HerMusic"),
                        HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            }
            return false;
        }
        saveAndCacheTrack(ctx, tr, false);
        return true;
    }

    public static void saveAndCacheTrack(final Context ctx, final MusicTrack tr, final boolean alsoSetAnthem) {
        if (tr == null) return;
        addTrack(tr);
        if (alsoSetAnthem) {
            HerTokConfig.setString(HerTokConfig.KEY_PROF_ANTHEM_JSON, tr.toJson().toString());
            HerTokBadges.publishOwnStyleAsync(null);
            HerProfilePro.refreshActive();
        }
        // Cache real MP3/M4A audio bytes locally using authenticated TikTok CDN headers!
        final Context app = ctx != null ? ctx.getApplicationContext() : HerTokConfig.getAppContext();
        if (app != null && !tr.audioUrl.isEmpty()) {
            IO.execute(() -> {
                File f = HerTokDownloader.downloadToLocalCache(
                        app, tr.id, Collections.singletonList(tr.audioUrl), ".m4a");
                if (f != null && f.isFile() && f.length() > 2048L) {
                    MusicTrack cached = tr.withLocalPath(f.getAbsolutePath());
                    addTrack(cached);
                    if (alsoSetAnthem) {
                        HerTokConfig.setString(HerTokConfig.KEY_PROF_ANTHEM_JSON, cached.toJson().toString());
                        HerProfilePro.refreshActive();
                    }
                }
            });
        }
        if (ctx != null && !alsoSetAnthem) {
            HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Сохранено в HerMusic", "Saved to HerMusic"),
                    tr.title + " · " + tr.author, HerMaxShapes.GlyphDrawable.ICON_MUSIC, 100);
        }
    }

    public static void addTrack(MusicTrack tr) {
        if (tr == null) return;
        ensureLoaded();
        synchronized (LIBRARY) {
            LIBRARY.remove(tr.id);
            LIBRARY.put(tr.id, tr);
            while (LIBRARY.size() > MAX_TRACKS) {
                LIBRARY.remove(LIBRARY.keySet().iterator().next());
            }
        }
        saveLibrary();
    }

    public static void removeTrack(String id) {
        if (id == null || id.isEmpty()) return;
        ensureLoaded();
        synchronized (LIBRARY) {
            LIBRARY.remove(id);
        }
        saveLibrary();
    }

    public static void setProfileAnthemFromMedia(Context ctx, HerTokDownloader.CapturedMedia media) {
        MusicTrack tr = buildTrackFromMedia(media);
        if (tr == null) {
            if (ctx != null) {
                HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Нет звука для профиля", "No audio for profile"),
                        HerLang.tr("В этом ролике нет аудиопотока", "This video has no audio stream"),
                        HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            }
            return;
        }
        setProfileAnthem(ctx, tr);
    }

    public static void setProfileAnthem(Context ctx, MusicTrack tr) {
        if (tr == null) return;
        saveAndCacheTrack(ctx, tr, true);
        Activity act = HerMaxSheet.unwrapActivity(ctx);
        if (act != null && !act.isFinishing()) {
            showAnthemSavedModal(act, tr);
        } else if (ctx != null) {
            HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Трек теперь в твоём профиле", "Track set on your profile"),
                    tr.title + " — " + tr.author, HerMaxShapes.GlyphDrawable.ICON_MUSIC, 100);
        }
    }

    private static void showAnthemSavedModal(Activity act, MusicTrack tr) {
        try {
            HerTokTheme theme = HerTokTheme.resolve(act);
            float d = act.getResources().getDisplayMetrics().density;
            LinearLayout body = new LinearLayout(act);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView tv = new TextView(act);
            tv.setText(tr.title + (tr.author.isEmpty() ? "" : ("\n" + tr.author)));
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(13.5f);
            tv.setTextColor(theme.textSecondary);
            tv.setPadding(0, Math.round(2 * d), 0, Math.round(4 * d));
            body.addView(tv);
            HerMaxSheet.showCenterCard(act, theme, HerLang.tr("Трек теперь в твоём профиле", "Track set on your profile"), body,
                    HerLang.tr("Понятно", "Got it"), null, null, null, null, null);
        } catch (Throwable ignored) {
        }
    }

    public static void clearProfileAnthem(Context ctx) {
        HerTokConfig.setString(HerTokConfig.KEY_PROF_ANTHEM_JSON, "");
        HerTokBadges.publishOwnStyleAsync(null);
        HerProfilePro.refreshActive();
        if (ctx != null) {
            HerMaxSheet.showFloatingBanner(ctx, HerLang.tr("Трек профиля убран", "Profile anthem removed"),
                    HerLang.tr("Синхронизировано с облаком", "Synced with cloud"), HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
        }
    }

    // ---- Native-Integrated Sound Detail Screen ("В мою музыку" | "В профиль") ----

    public static void onActivityResumed(final Activity act) {
        if (act == null || act.isFinishing()) return;
        String cls = act.getClass().getName();
        if (!cls.endsWith("MusicDetailActivity") && !cls.toLowerCase(Locale.ROOT).contains("musicdetail")) return;
        MAIN.postDelayed(() -> mountSoundDetailControls(act), 260L);
        MAIN.postDelayed(() -> mountSoundDetailControls(act), 850L);
        MAIN.postDelayed(() -> mountSoundDetailControls(act), 1600L);
    }

    private static MusicTrack resolveActiveSoundOnMusicDetail(Activity act) {
        // 1. Read TikTok's real Music field directly from MusicDetailActivity.LLJJL
        try {
            Field f = findField(act.getClass(), "LLJJL");
            if (f != null) {
                Object v = f.get(act);
                if (v instanceof Music) {
                    MusicTrack tr = buildTrackFromMusicModel((Music) v);
                    if (tr != null) return tr;
                }
            }
        } catch (Throwable ignored) {
        }
        // 2. Scan any Music field on MusicDetailActivity or its SupportFragmentManager fragments
        try {
            MusicTrack onAct = scanObjectForMusicTrack(act);
            if (onAct != null) return onAct;
        } catch (Throwable t) {
            HerLog.w("HerMusicHub", "Activity Music scan failed", t);
        }
        try {
            Method getFm = act.getClass().getMethod("getSupportFragmentManager");
            Object fm = getFm.invoke(act);
            MusicTrack fromFrags = scanFragmentManagerForMusicTrack(fm, 0);
            if (fromFrags != null) return fromFrags;
        } catch (Throwable ignored) {
        }
        // 3. Fallback to latest captured video's sound
        return buildTrackFromMedia(HerTokDownloader.getLatest());
    }

    private static MusicTrack scanObjectForMusicTrack(Object obj) {
        if (obj == null) return null;
        if (obj instanceof Music) {
            return buildTrackFromMusicModel((Music) obj);
        }
        Class<?> c = obj.getClass();
        while (c != null && c != Object.class) {
            String cn = c.getName();
            if (cn.startsWith("android.") || cn.startsWith("androidx.fragment.app.Fragment")) break;
            for (Field f : c.getDeclaredFields()) {
                if (Music.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(obj);
                        if (v instanceof Music) {
                            MusicTrack tr = buildTrackFromMusicModel((Music) v);
                            if (tr != null) return tr;
                        }
                    } catch (Throwable t) {
                        HerLog.w("HerMusicHub", "scanObjectForMusicTrack field read failed", t);
                    }
                }
            }
            c = c.getSuperclass();
        }
        return null;
    }

    private static MusicTrack scanFragmentManagerForMusicTrack(Object fm, int depth) {
        if (fm == null || depth > 2) return null;
        try {
            Method getFrags = fm.getClass().getMethod("getFragments");
            Object listObj = getFrags.invoke(fm);
            if (listObj instanceof List<?>) {
                for (Object frag : (List<?>) listObj) {
                    if (frag == null) continue;
                    MusicTrack tr = scanObjectForMusicTrack(frag);
                    if (tr != null) return tr;
                    try {
                        Method getCfm = frag.getClass().getMethod("getChildFragmentManager");
                        MusicTrack nested = scanFragmentManagerForMusicTrack(getCfm.invoke(frag), depth + 1);
                        if (nested != null) return nested;
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerMusicHub", "scanFragmentManagerForMusicTrack failed", t);
        }
        return null;
    }

    private static void mountSoundDetailControls(final Activity act) {
        if (act == null || act.isFinishing() || act.isDestroyed()) return;
        try {
            View root = act.findViewById(android.R.id.content);
            if (!(root instanceof ViewGroup)) return;
            if (root.findViewById(TAG_MUSIC_DETAIL_ROW) != null) return;

            final HerTokTheme theme = HerTokTheme.resolve(act);
            final float d = act.getResources().getDisplayMetrics().density;
            int screenH = act.getResources().getDisplayMetrics().heightPixels;

            // Detect real page polarity (TikTok MusicDetailActivity is usually light!)
            int uiNight = act.getResources().getConfiguration().uiMode
                    & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
            boolean pageIsDark = (uiNight == android.content.res.Configuration.UI_MODE_NIGHT_YES);
            int barBg = pageIsDark ? 0xEE181B24 : 0xF5FFFFFF;
            int barStroke = pageIsDark ? 0x26FFFFFF : 0x18000000;
            int btnBg = pageIsDark ? 0x24FFFFFF : 0xFFF2F3F7;
            int btnStroke = pageIsDark ? 0x24FFFFFF : 0x12000000;
            int fgCol = pageIsDark ? Color.WHITE : 0xFF161823;

            // Build clean 2-button bar matching the Sound page's actual light/dark theme
            LinearLayout row = new LinearLayout(act);
            row.setId(TAG_MUSIC_DETAIL_ROW);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Math.round(8 * d), Math.round(6 * d), Math.round(8 * d), Math.round(6 * d));

            final TextView myMusicTxt = new TextView(act);
            LinearLayout leftBtn = makeSoundActionItem(act, theme, d,
                    HerMaxShapes.GlyphDrawable.ICON_HEART, HerLang.tr("В мою музыку", "Save to HerMusic"), myMusicTxt,
                    btnBg, btnStroke, fgCol, () -> {
                        MusicTrack tr = resolveActiveSoundOnMusicDetail(act);
                        if (tr == null) {
                            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Звук ещё загружается", "Sound still loading"),
                                    HerLang.tr("Подожди секунду и нажми снова", "Wait a moment and tap again"),
                                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                            return;
                        }
                        saveAndCacheTrack(act, tr, false);
                        myMusicTxt.setText(HerLang.tr("В моей музыке", "In HerMusic"));
                    });

            final TextView profTxt = new TextView(act);
            LinearLayout rightBtn = makeSoundActionItem(act, theme, d,
                    HerMaxShapes.GlyphDrawable.ICON_PROFILE, HerLang.tr("В профиль", "Set Anthem"), profTxt,
                    btnBg, btnStroke, fgCol, () -> {
                        MusicTrack tr = resolveActiveSoundOnMusicDetail(act);
                        if (tr == null) {
                            HerMaxSheet.showFloatingBanner(act, HerLang.tr("Звук ещё загружается", "Sound still loading"),
                                    HerLang.tr("Подожди секунду и нажми снова", "Wait a moment and tap again"),
                                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                            return;
                        }
                        setProfileAnthem(act, tr);
                        profTxt.setText(HerLang.tr("В профиле", "On Profile"));
                    });

            LinearLayout.LayoutParams lpL = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lpL.rightMargin = Math.round(8 * d);
            row.addView(leftBtn, lpL);
            row.addView(rightBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            // Insert cleanly inside the Sound Detail header container, or sleek adaptive bar above bottom CTAs
            LinearLayout headerHost = findSoundHeaderVerticalContainer((ViewGroup) root, Math.round(screenH * 0.58f), d, 0);
            if (headerHost != null) {
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = Math.round(4 * d);
                rlp.bottomMargin = Math.round(6 * d);
                headerHost.addView(row, rlp);
            } else if (root instanceof FrameLayout) {
                row.setBackground(HerMaxShapes.squircleCard(barBg, barStroke, 18 * d));
                row.setElevation(pageIsDark ? 8 * d : 6 * d);
                FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
                flp.leftMargin = Math.round(14 * d);
                flp.rightMargin = Math.round(14 * d);
                flp.bottomMargin = Math.round(78 * d);
                ((FrameLayout) root).addView(row, flp);
            }
        } catch (Throwable ignored) {
        }
    }

    private static LinearLayout makeSoundActionItem(
            Activity act, HerTokTheme theme, float d, int iconType,
            String label, TextView textOut, int btnBg, int btnStroke, int fgCol, Runnable onClick) {
        LinearLayout btn = new LinearLayout(act);
        btn.setOrientation(LinearLayout.HORIZONTAL);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        btn.setBackground(HerMaxShapes.rippleRounded(
                btnBg,
                theme.primaryContainer,
                btnStroke,
                Math.max(1f, 0.7f * d),
                14 * d));

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, fgCol, false));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d));
        ilp.rightMargin = Math.round(7 * d);
        btn.addView(ico, ilp);

        textOut.setText(label);
        textOut.setTextSize(13f);
        textOut.setSingleLine(true);
        textOut.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textOut.setTextColor(fgCol);
        btn.addView(textOut);

        HerMotion.touch(btn);
        btn.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (onClick != null) onClick.run();
        });
        return btn;
    }

    private static LinearLayout findSoundHeaderVerticalContainer(ViewGroup vg, int maxY, float d, int depth) {
        if (vg == null || depth > 12 || vg.getVisibility() != View.VISIBLE) return null;
        if (vg instanceof LinearLayout && ((LinearLayout) vg).getOrientation() == LinearLayout.VERTICAL) {
            int[] loc = new int[2];
            vg.getLocationOnScreen(loc);
            if (loc[1] >= 0 && loc[1] < maxY && vg.getWidth() > Math.round(240 * d) && vg.getChildCount() >= 2) {
                if (containsSaveOrSoundText(vg, 0)) {
                    return (LinearLayout) vg;
                }
            }
        }
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch instanceof ViewGroup) {
                LinearLayout hit = findSoundHeaderVerticalContainer((ViewGroup) ch, maxY, d, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean containsSaveOrSoundText(View v, int depth) {
        if (v == null || depth > 4) return false;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String low = cs.toString().toLowerCase(Locale.ROOT);
                if (low.contains("saved") || low.contains("избранн") || low.contains("сохранен")
                        || low.contains("добавить в избран") || low.contains("add to fav")
                        || low.contains("posts") || low.contains("видео")) {
                    return true;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                if (containsSaveOrSoundText(vg.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    // ---- 3-Style HerMusic Library & Profile Anthem Sheet ----

    public static void showMusicHubSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        ensureLoaded();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        final LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("HerMusic и Трек в профиле", "HerMusic & Profile Anthem"),
                HerLang.tr("Сохранённые звуки TikTok, фоновый плеер и музыка для профиля",
                        "Saved TikTok sounds, background player & profile anthem"));

        final LinearLayout anthemHost = new LinearLayout(act);
        anthemHost.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ahlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ahlp.bottomMargin = Math.round(10 * d);
        sheet.addView(anthemHost, ahlp);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        final LinearLayout listHost = new LinearLayout(act);
        listHost.setOrientation(LinearLayout.VERTICAL);
        sv.addView(listHost);
        sheet.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.44f)));

        final Runnable[] renderRef = new Runnable[1];
        final Runnable stateListener = () -> {
            if (dlg.isShowing() && renderRef[0] != null) renderRef[0].run();
        };
        HerBackgroundAudio.addStateListener(stateListener);
        dlg.setOnDismissListener(dialog -> HerBackgroundAudio.removeStateListener(stateListener));

        renderRef[0] = () -> {
            anthemHost.removeAllViews();
            final MusicTrack anthem = getOwnProfileAnthem();
            LinearLayout card = new LinearLayout(act);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
            card.setBackground(HerMaxShapes.squircleCard(theme.primaryContainer, theme.primaryAccent, 16 * d));

            ImageView mIco = new ImageView(act);
            mIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_MUSIC, theme.onPrimaryContainer, true));
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d));
            ilp.rightMargin = Math.round(10 * d);
            card.addView(mIco, ilp);

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView lbl = new TextView(act);
            lbl.setText(anthem != null
                    ? (HerLang.tr("Трек в профиле: ", "Profile Anthem: ") + anthem.title)
                    : HerLang.tr("Трек в профиле не выбран", "No profile anthem set"));
            lbl.setTextSize(13.5f);
            lbl.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            lbl.setTextColor(theme.onPrimaryContainer);
            lbl.setSingleLine(true);
            lbl.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(lbl);

            TextView sub = new TextView(act);
            sub.setText(anthem != null ? anthem.author
                    : HerLang.tr("Открой любой звук в TikTok и нажми «В профиль»",
                            "Open any sound in TikTok and tap \"Set Anthem\""));
            sub.setTextSize(11.5f);
            sub.setTextColor(theme.onPrimaryContainer);
            sub.setAlpha(0.82f);
            sub.setSingleLine(true);
            col.addView(sub);
            card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            if (anthem != null) {
                final String src = anthem.bestPlaybackSource();
                boolean active = HerBackgroundAudio.isActiveUrl(src) || HerBackgroundAudio.isActiveUrl(anthem.audioUrl);
                TextView playA = HerMaxSheet.makePillBtn(act, theme,
                        active ? (HerBackgroundAudio.isLoading() ? "..." : HerLang.tr("Стоп", "Stop"))
                                : HerLang.tr("Слушать", "Listen"), 1, v -> {
                            if (active) {
                                HerBackgroundAudio.stop(act);
                            } else {
                                HerBackgroundAudio.startSingleTrack(
                                        act, anthem.id, anthem.title,
                                        HerLang.tr("Трек профиля · ", "Profile Anthem · ") + anthem.author,
                                        src, anthem.audioUrl);
                            }
                        });
                playA.setTextSize(11f);
                playA.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                plp.rightMargin = Math.round(6 * d);
                card.addView(playA, plp);

                ImageView rmA = new ImageView(act);
                rmA.setPadding(Math.round(6 * d), Math.round(6 * d), Math.round(6 * d), Math.round(6 * d));
                rmA.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_CLOSE, theme.onPrimaryContainer, false));
                rmA.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    clearProfileAnthem(act);
                    renderRef[0].run();
                });
                card.addView(rmA, new LinearLayout.LayoutParams(Math.round(28 * d), Math.round(28 * d)));
            }
            anthemHost.addView(card);

            listHost.removeAllViews();
            List<MusicTrack> tracks = getAll();
            if (tracks.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(HerLang.tr(
                        "Медиатека HerMusic пока пуста.\n\nОткрой любую страницу звука в TikTok и нажми «В мою музыку» или «В профиль» — трек сохранится локально и будет играть мгновенно.",
                        "Your HerMusic library is empty.\n\nOpen any sound page in TikTok and tap \"Save to HerMusic\" or \"Set Anthem\" — tracks cache locally for instant playback."));
                empty.setTextColor(theme.textSecondary);
                empty.setTextSize(13f);
                empty.setLineSpacing(0f, 1.25f);
                empty.setPadding(Math.round(14 * d), Math.round(16 * d), Math.round(14 * d), Math.round(16 * d));
                empty.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, 16 * d));
                listHost.addView(empty);
                return;
            }

            for (int i = 0; i < tracks.size(); i++) {
                final MusicTrack tr = tracks.get(i);
                final int idx = i;
                final String src = tr.bestPlaybackSource();
                boolean playingThis = HerBackgroundAudio.isActiveUrl(src) || HerBackgroundAudio.isActiveUrl(tr.audioUrl);

                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(11 * d), Math.round(9 * d), Math.round(11 * d), Math.round(9 * d));
                row.setBackground(HerMaxShapes.rippleSquircle(
                        playingThis ? theme.primaryContainer : theme.surfaceElevated,
                        theme.primaryContainer, theme.strokeSubtle,
                        theme.isMinimal() ? 10 * d : 16 * d));

                float rad = theme.isMinimal() ? 6 * d : 10 * d;
                FrameLayout covBox = new FrameLayout(act);
                covBox.setBackground(HerMaxShapes.squircleCard(
                        theme.isDark ? 0xFF252730 : 0xFFE5E7EF, theme.strokeSubtle, rad));
                ImageView ph = new ImageView(act);
                ph.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_MUSIC, theme.primaryAccent, true));
                covBox.addView(ph, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
                ImageView covIv = new ImageView(act);
                covIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                covBox.addView(covIv, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (!tr.coverUrl.isEmpty()) {
                    HerMaxSheet.loadRoundedThumbAsync(covIv, tr.coverUrl, Math.round(100 * d), rad);
                }
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Math.round(42 * d), Math.round(42 * d));
                clp.rightMargin = Math.round(10 * d);
                row.addView(covBox, clp);

                LinearLayout tCol = new LinearLayout(act);
                tCol.setOrientation(LinearLayout.VERTICAL);
                TextView tTv = new TextView(act);
                tTv.setText(tr.title);
                tTv.setTextSize(13.5f);
                tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tTv.setTextColor(playingThis ? theme.onPrimaryContainer : theme.textPrimary);
                tTv.setSingleLine(true);
                tTv.setEllipsize(TextUtils.TruncateAt.END);
                tCol.addView(tTv);

                TextView aTv = new TextView(act);
                aTv.setText(playingThis
                        ? (HerBackgroundAudio.isLoading()
                                ? HerLang.tr("Загрузка...", "Loading...")
                                : (HerLang.tr("Сейчас играет · ", "Now playing · ") + tr.author))
                        : tr.author);
                aTv.setTextSize(11.8f);
                aTv.setTextColor(playingThis ? theme.onPrimaryContainer : theme.textSecondary);
                aTv.setSingleLine(true);
                tCol.addView(aTv);
                row.addView(tCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView setBtn = new TextView(act);
                setBtn.setText(HerLang.tr("В профиль", "Set Anthem"));
                setBtn.setTextSize(10.5f);
                setBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                setBtn.setTextColor(theme.primaryAccent);
                setBtn.setPadding(Math.round(8 * d), Math.round(5 * d), Math.round(8 * d), Math.round(5 * d));
                setBtn.setBackground(HerMaxShapes.pill(theme.primaryContainer, 0, 0f));
                setBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    setProfileAnthem(act, tr);
                    renderRef[0].run();
                });
                LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                sblp.leftMargin = Math.round(6 * d);
                row.addView(setBtn, sblp);

                ImageView dlBtn = new ImageView(act);
                dlBtn.setPadding(Math.round(7 * d), Math.round(7 * d), Math.round(7 * d), Math.round(7 * d));
                dlBtn.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                        HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, theme.textSecondary, false));
                dlBtn.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    HerTokDownloader.downloadMediaAsync(act, tr.audioUrl, true, "hermusic_" + tr.id, null);
                });
                row.addView(dlBtn, new LinearLayout.LayoutParams(Math.round(32 * d), Math.round(32 * d)));

                row.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    if (playingThis) {
                        HerBackgroundAudio.stop(act);
                    } else {
                        List<HerBackgroundAudio.Track> pl = new ArrayList<>();
                        for (MusicTrack item : tracks) {
                            pl.add(new HerBackgroundAudio.Track(
                                    item.id, item.title, "HerMusic · " + item.author,
                                    item.bestPlaybackSource(), item.audioUrl, item.coverUrl, 0L));
                        }
                        HerBackgroundAudio.startPlaylist(act, pl, idx);
                    }
                });
                row.setOnLongClickListener(v -> {
                    HerMotion.hapticTick(v);
                    removeTrack(tr.id);
                    renderRef[0].run();
                    return true;
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(7 * d);
                listHost.addView(row, rlp);
            }
        };
        renderRef[0].run();

        LinearLayout foot = new LinearLayout(act);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = Math.round(10 * d);
        if (HerBackgroundAudio.isPlaying() || HerBackgroundAudio.isLoading()) {
            TextView stopBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Стоп звук", "Stop Audio"), 0, v -> {
                HerBackgroundAudio.stop(act);
                renderRef[0].run();
            });
            LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            stlp.rightMargin = Math.round(8 * d);
            foot.addView(stopBtn, stlp);
        }
        foot.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(foot, flp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static String reflectStr(Object obj, String method) {
        if (obj == null) return "";
        try {
            Object v = obj.getClass().getMethod(method).invoke(obj);
            return v instanceof String ? ((String) v).trim() : "";
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static Field findField(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (Throwable ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }
}
