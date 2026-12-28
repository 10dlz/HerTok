/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.ActionMode;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Date;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import xyz.dlz10.hertok.plugins.HerPluginManager;
import xyz.dlz10.hertok.plugins.builtin.HerBuiltinModules;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Interactive feed layer for HerTok:
 * 1) Strict narrow edge swipes (OFF by default, zero scroll interference) with clean M3 vector HUD.
 * 2) Visual Element Editor with live highlight bounding box, parent-step expansion, and scroll-proof hiding.
 * 3) Material You 3 Video Action Bottom Sheet & X-Ray Inspector (zero white AlertDialogs, zero emojis).
 */
public final class HerFeedGestures {
    private static final int TAG_EDIT_BAR = 0x7F485A01;
    private static final int TAG_EDIT_SHIELD = 0x7F485A02;
    private static final int TAG_HUD_PILL = 0x7F485A03;
    private static final int TAG_TOOL_FAB = 0x7F485A04;
    private static final int TAG_TOUCH_HOOKED = 0x7F485A05;
    private static final int TAG_SCROLL_HOOKED = 0x7F485A06;
    private static final int TAG_POCKET_PILL = 0x7F485A07;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sEditMode = false;
    private static volatile boolean sPocketLock = false;
    private static volatile boolean sShowHiddenOverlay = false;
    private static volatile long sLastApplyHiddenMs = 0L;
    private static WeakReference<Activity> sMainAct = new WeakReference<>(null);
    private static WeakReference<Activity> sPendingHiddenAct = new WeakReference<>(null);
    private static WeakReference<Activity> sHudHideAct = new WeakReference<>(null);
    private static volatile boolean sHiddenPostPending = false;
    private static final Runnable DEBOUNCED_HIDE_HUD = () -> {
        Activity a = sHudHideAct.get();
        if (a == null) return;
        try {
            View root = a.findViewById(android.R.id.content);
            if (root != null) {
                View v = root.findViewById(TAG_HUD_PILL);
                if (v != null) v.setVisibility(View.GONE);
            }
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "DEBOUNCED_HIDE_HUD failed", t);
        }
    };
    private static volatile String sCachedHiddenRaw = "";
    private static volatile Set<String> sCachedHiddenKeys = java.util.Collections.emptySet();
    private static final android.util.SparseArray<String> RES_NAME_CACHE = new android.util.SparseArray<>(128);
    private static final Runnable DEBOUNCED_APPLY_HIDDEN = new Runnable() {
        @Override
        public void run() {
            sHiddenPostPending = false;
            Activity act = sPendingHiddenAct.get();
            if (act != null && !act.isFinishing()) {
                applyHiddenViews(act, true);
            }
        }
    };

    private static Set<String> getHiddenKeys() {
        String raw = HerTokConfig.getHiddenViewsJson();
        if (raw == null || raw.length() <= 2) {
            if (!sCachedHiddenRaw.isEmpty()) {
                sCachedHiddenRaw = "";
                sCachedHiddenKeys = java.util.Collections.emptySet();
            }
            return sCachedHiddenKeys;
        }
        if (raw.equals(sCachedHiddenRaw)) {
            return sCachedHiddenKeys;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) {
                sCachedHiddenRaw = raw;
                sCachedHiddenKeys = java.util.Collections.emptySet();
                return sCachedHiddenKeys;
            }
            Set<String> keys = new HashSet<>(arr.length());
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) {
                    String k = o.optString("k");
                    if (k != null && !k.isEmpty()) keys.add(k);
                }
            }
            sCachedHiddenRaw = raw;
            sCachedHiddenKeys = java.util.Collections.unmodifiableSet(keys);
        } catch (Throwable ignored) {
            return sCachedHiddenKeys;
        }
        return sCachedHiddenKeys;
    }

    private static void scheduleApplyHidden(Activity act, long delayMs) {
        if (act == null || act.isFinishing() || (sEditMode && sShowHiddenOverlay)) return;
        if (getHiddenKeys().isEmpty()) return;
        sPendingHiddenAct = new WeakReference<>(act);
        if (sHiddenPostPending) return;
        sHiddenPostPending = true;
        MAIN.postDelayed(DEBOUNCED_APPLY_HIDDEN, delayMs);
    }

    // Narrow edge gesture & smart touch zone tracking
    private static int sEdgeMode = 0; // 0=none, 1=brightness, 2=volume
    private static float sDownX;
    private static float sDownY;
    private static float sStartBrightness = -1f;
    private static int sStartVol = 0;
    private static int sMaxVol = 15;
    private static boolean sEdgeActive = false;
    private static long sLastZoneTapMs = 0L;
    private static float sLastZoneTapX = 0f;
    private static float sLastZoneTapY = 0f;
    private static long sPocketHoldDownMs = 0L;
    private static WeakReference<Activity> sPocketHoldAct = new WeakReference<>(null);
    private static int sFabSavedTopMargin = -1;
    private static final List<View> sRevealedHiddenViews = new ArrayList<>();

    private HerFeedGestures() {}

    public static void requestEditModeFromStudio(Activity studioActivity) {
        sEditMode = true;
        if (studioActivity != null) {
            Toast.makeText(studioActivity,
                    HerLang.tr("Режим редактора включён — нажми на нужный объект в TikTok",
                            "Visual editor enabled — tap any object in TikTok"),
                    Toast.LENGTH_SHORT).show();
            studioActivity.finish();
        }
    }

    public static boolean isEditMode() {
        return sEditMode;
    }

    public static void onActivityResumed(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String cls = activity.getClass().getName();
        if (cls.contains("HerTokStudioActivity")) return;

        boolean isLive = HerGlassEngine.isLiveActivityName(cls);
        boolean isMainHost = !isLive && (cls.contains("MainActivity") || cls.contains("SplashActivity"));
        boolean isFeedSurface = !isLive && (isMainHost || cls.contains("Aweme") || cls.contains("DetailActivity"));
        if (isFeedSurface) {
            sMainAct = new WeakReference<>(activity);
            wrapWindowTouch(activity);
            ensureScrollHiddenObserver(activity);
        }
        updateFloatingToolButton(activity, cls);
        if (!isLive || sEditMode) {
            scheduleApplyHidden(activity, 90L);
        }
        if (sEditMode && sMainAct.get() == activity) {
            mountEditModeOverlay(activity);
        } else {
            unmountEditModeOverlay(activity);
        }
    }

    // ---- Floating Quick Action Pill (Feed-only when enabled, never covers top Search/Music tabs) ----

    public static void updateFloatingToolButton(final Activity act, String clsName) {
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        final FrameLayout frame = (FrameLayout) root;

        View existing = frame.findViewById(TAG_TOOL_FAB);
        boolean allowScreen = clsName.contains("MainActivity") || clsName.contains("SplashActivity");
        if (!HerTokConfig.isFloatingTool() || !allowScreen) {
            if (existing != null) frame.removeView(existing);
            return;
        }
        if (existing != null) return;

        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;
        int sz = Math.round((theme.isMinimal() ? 38 : 42) * d);
        final FrameLayout fab = new FrameLayout(act);
        fab.setId(TAG_TOOL_FAB);
        if (android.os.Build.VERSION.SDK_INT >= 21) {
            fab.setElevation(10 * d);
        }

        if (theme.isIosGlass()) {
            int gBg = theme.isDark ? 0x52161A26 : 0x7AFFFFFF;
            android.graphics.drawable.Drawable fallback = HerMaxShapes.iosGlassCorners(
                    gBg, theme.strokeSubtle, theme.isDark, d,
                    sz * 0.5f, sz * 0.5f, sz * 0.5f, sz * 0.5f);
            fab.setBackground(HerGlassEngine.createGlassDrawable(fab, false, 999f, true, false, fallback));
            HerMaxSheet.clipRoundedOutline(fab, sz * 0.5f);
        } else if (theme.isMinimal()) {
            int mBg = theme.isDark ? 0xEB050507 : 0xF2FFFFFF;
            fab.setBackground(HerMaxShapes.squircleCard(mBg, theme.strokeSubtle, 11 * d));
        } else {
            fab.setBackground(HerMaxShapes.squircleCard(
                    (theme.surfaceElevated & 0x00FFFFFF) | 0xE0000000,
                    (theme.primaryAccent & 0x00FFFFFF) | 0x88000000, 15 * d));
        }

        ImageView ico = new ImageView(act);
        int icoCol = (theme.isIosGlass() && theme.isDark) ? 0xFFFFFFFF : theme.primaryAccent;
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_BOLT, icoCol, !theme.isMinimal()));
        int p = Math.round(10 * d);
        ico.setPadding(p, p, p, p);
        fab.addView(ico, new FrameLayout.LayoutParams(sz, sz));

        final FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz, Gravity.TOP | Gravity.END);
        int minTop = resolveStatusBarHeight(act) + Math.round(76 * d);
        lp.topMargin = sFabSavedTopMargin > minTop ? sFabSavedTopMargin : (resolveStatusBarHeight(act) + Math.round(104 * d));
        lp.rightMargin = Math.round(12 * d);

        final int slop = ViewConfiguration.get(act).getScaledTouchSlop();
        final float[] dragState = new float[3]; // 0=downRawY, 1=startTopMargin, 2=draggingFlag
        final Runnable longPressOpenStudio = () -> {
            if (dragState[2] == 0f) {
                dragState[2] = 2f;
                HerMotion.hapticTick(fab);
                act.startActivity(new Intent(act, HerTokStudioActivity.class));
            }
        };
        fab.setOnTouchListener((v, ev) -> {
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    dragState[0] = ev.getRawY();
                    dragState[1] = lp.topMargin;
                    dragState[2] = 0f;
                    fab.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start();
                    MAIN.postDelayed(longPressOpenStudio, 460L);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float dy = ev.getRawY() - dragState[0];
                    if (dragState[2] == 0f && Math.abs(dy) > slop) {
                        dragState[2] = 1f;
                        MAIN.removeCallbacks(longPressOpenStudio);
                    }
                    if (dragState[2] == 1f) {
                        int maxTop = Math.max(minTop, frame.getHeight() - Math.round(150 * d));
                        int nextTop = Math.max(minTop, Math.min(maxTop, Math.round(dragState[1] + dy)));
                        lp.topMargin = nextTop;
                        sFabSavedTopMargin = nextTop;
                        fab.setLayoutParams(lp);
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    MAIN.removeCallbacks(longPressOpenStudio);
                    fab.animate().scaleX(1f).scaleY(1f).setDuration(120L).start();
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP && dragState[2] == 0f) {
                        HerMotion.hapticTick(v);
                        showVideoActionSheet(act);
                    }
                    return true;
            }
            return false;
        });

        frame.addView(fab, lp);
    }

    // ---- 3-Style Video Action Bottom Sheet & Bento X-Ray Inspector ----

    public static void showVideoActionSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        final HerTokDownloader.CapturedMedia media = HerTokDownloader.getLatest();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Меню ролика HerTok", "HerTok Video Menu"),
                media != null && !media.handle.isEmpty()
                        ? ("@" + media.handle + (media.durationSec > 0
                                ? (" · " + media.durationSec + HerLang.tr(" сек", "s")) : ""))
                        : HerLang.tr("Скорость, скачивание без знака и X-Ray", "Speed, no-watermark download & X-Ray"));

        // Quick playback speed + seek strip
        HorizontalScrollView spdScroll = new HorizontalScrollView(act);
        spdScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout spdRow = new LinearLayout(act);
        spdRow.setOrientation(LinearLayout.HORIZONTAL);
        spdRow.setPadding(0, 0, 0, Math.round(10 * d));

        float activeSpd = HerSpeedControl.getEffectiveSpeed();
        float[] speeds = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f};
        float pillRad = theme.isMinimal() ? 8 * d : 999f;
        for (final float sp : speeds) {
            final String lbl = (sp == (int) sp) ? ((int) sp + "×") : (sp + "×");
            boolean isCur = Math.abs(activeSpd - sp) < 0.04f;
            TextView chip = new TextView(act);
            chip.setText(lbl);
            chip.setTextSize(12.5f);
            chip.setTypeface(Typeface.create("sans-serif-medium", isCur ? Typeface.BOLD : Typeface.NORMAL));
            chip.setTextColor(isCur ? theme.onPrimaryAccent : theme.textPrimary);
            if (isCur) {
                chip.setBackground(HerMaxShapes.rippleSquircle(
                        theme.primaryAccent, theme.primaryContainer, 0, pillRad));
            } else if (theme.isIosGlass()) {
                int cBg = theme.isDark ? 0x38FFFFFF : 0x62FFFFFF;
                android.graphics.drawable.Drawable glass = HerMaxShapes.iosGlassCorners(
                        cBg, theme.strokeSubtle, theme.isDark, d, pillRad, pillRad, pillRad, pillRad);
                android.graphics.drawable.Drawable mask = HerMaxShapes.rounded(0xFFFFFFFF, 0, 0f, pillRad);
                chip.setBackground(new android.graphics.drawable.RippleDrawable(
                        android.content.res.ColorStateList.valueOf(theme.ripple), glass, mask));
            } else {
                chip.setBackground(HerMaxShapes.rippleSquircle(
                        theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, pillRad));
            }
            chip.setPadding(Math.round(13 * d), Math.round(7 * d), Math.round(13 * d), Math.round(7 * d));
            chip.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerSpeedControl.setCurrentSpeed(sp);
                HerMaxSheet.showFloatingBanner(act, HerLang.tr("Скорость ролика: ", "Playback speed: ") + lbl,
                        sp == 1.0f
                                ? HerLang.tr("Стандартный темп воспроизведения", "Normal playback speed")
                                : HerLang.tr("Применено к текущему видео", "Applied to current video"),
                        HerMaxShapes.GlyphDrawable.ICON_BOLT, 100);
                dlg.dismiss();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.rightMargin = Math.round(6 * d);
            spdRow.addView(chip, slp);
        }
        spdScroll.addView(spdRow);
        sheet.addView(spdScroll);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        List<View> rows = new ArrayList<>();
        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, theme.categoryBg[0], theme.categoryFg[0],
                HerLang.tr("Скачать без знака · качество, MP3, постер", "Download No Watermark · HD, MP3, cover"),
                media != null && (!media.videoTracks.isEmpty() || !media.photoUrls.isEmpty())
                        ? "@" + (media.handle.isEmpty() ? media.author : media.handle)
                                + (!media.videoTracks.isEmpty() ? " · " + media.videoTracks.get(0).label : "")
                        : HerLang.tr("Выбор разрешения, аудиодорожки, обложки или кадра", "Choose resolution, audio track, cover or frame"),
                () -> {
                    dlg.dismiss();
                    HerTokDownloader.showDownloadChooserSheet(act);
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_INFO, theme.catBg(4), theme.catFg(4),
                HerLang.tr("Bento X-Ray инспектор ролика", "Bento X-Ray Video Inspector"),
                HerLang.tr("Просмотры, FPS, кодек, битрейт, точная дата и регион", "Views, FPS, codec, bitrate, exact date & region"),
                () -> {
                    dlg.dismiss();
                    showXRayDialog(act, media);
                }));

        boolean savedLater = media != null && HerWatchLater.isSaved(media.aid);
        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_CLOCK, theme.catBg(2), theme.catFg(2),
                savedLater
                        ? HerLang.tr("Убрать из «Посмотреть позже»", "Remove from Watch Later")
                        : HerLang.tr("Посмотреть позже (приватно)", "Watch Later (private)"),
                HerLang.tr("Локальная очередь HerTok без лайка и без избранного (", "Private HerTok queue without liking or bookmarking (")
                        + HerWatchLater.count() + ")",
                () -> {
                    dlg.dismiss();
                    if (media != null) {
                        HerWatchLater.toggleSave(act, media);
                    } else {
                        HerWatchLater.showSheet(act);
                    }
                }));

        boolean bgOn = HerBackgroundAudio.isPlaying();
        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_VOLUME, theme.catBg(3), theme.catFg(3),
                bgOn
                        ? HerLang.tr("Остановить фоновый звук / подкаст", "Stop background audio / podcast")
                        : HerLang.tr("Слушать фоном (Режим подкаста)", "Listen in background (Podcast mode)"),
                bgOn
                        ? HerBackgroundAudio.statusSummary()
                        : HerLang.tr("Продолжить слушать аудио даже с выключенным экраном", "Keep listening to audio even with screen off"),
                () -> {
                    dlg.dismiss();
                    if (bgOn) {
                        HerBackgroundAudio.stop(act);
                        HerMaxSheet.showFloatingBanner(act,
                                HerLang.tr("Фоновый звук остановлен", "Background audio stopped"),
                                HerLang.tr("Режим подкаста выключен", "Podcast mode turned off"),
                                HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                    } else {
                        HerBackgroundAudio.startCurrentFeedPodcast(act);
                    }
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_MUSIC, theme.categoryBg[1], theme.categoryFg[1],
                HerLang.tr("HerMusic · Звук в библиотеку / в профиль", "HerMusic · Save sound / Profile anthem"),
                media != null && !media.musicTitle.isEmpty()
                        ? media.musicTitle
                        : HerLang.tr("Сохранить трек, поставить в профиль или скачать MP3", "Save track, set on profile or download MP3"),
                () -> {
                    dlg.dismiss();
                    showMusicQuickActionSheet(act, theme, media);
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_SHIELD, theme.catBg(6), theme.catFg(6),
                HerLang.tr("HerBlock · Отметить рекламную вставку", "HerBlock · Mark sponsor segment"),
                HerLang.tr("Выбрать отрезок интеграции или казино для авто-пропуска", "Mark sponsor or gambling segment for auto-skip"),
                () -> {
                    dlg.dismiss();
                    HerSegmentSkip.showMarkSegmentDialog(act);
                }));

        int dmUnwatched = HerDmFeed.unwatchedCount();
        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_INBOX, theme.catBg(5), theme.catFg(5),
                HerLang.tr("Лента из ЛС", "DM Video Feed") + (dmUnwatched > 0 ? (HerLang.tr(" · новых: ", " · new: ") + dmUnwatched) : ""),
                HerLang.tr("Видео из переписок и групп с фильтром по отправителям", "Videos from chats & groups filtered by sender"),
                () -> {
                    dlg.dismiss();
                    HerDmFeed.showSheet(act);
                }));

        List<HerPluginManager.QuickActionEntry> pluginActs = HerPluginManager.getQuickActions();
        for (int i = 0; i < pluginActs.size() && i < 6; i++) {
            final HerPluginManager.QuickActionEntry pa = pluginActs.get(i);
            rows.add(HerMaxSheet.buildActionRow(act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_CODE, theme.primaryContainer, theme.onPrimaryContainer,
                    pa.title,
                    (pa.subtitle != null && !pa.subtitle.isEmpty()) ? pa.subtitle : (HerLang.tr("Плагин: ", "Plugin: ") + pa.moduleId),
                    () -> {
                        dlg.dismiss();
                        if (pa.action != null) pa.action.run();
                    }));
        }

        if (media != null && !media.photoUrls.isEmpty()) {
            rows.add(HerMaxSheet.buildActionRow(act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_LAYERS, theme.catBg(2), theme.catFg(2),
                    HerLang.trFmt("Скачать слайдшоу (%d шт.)", "Download slideshow (%d photos)", media.photoUrls.size()),
                    HerLang.tr("Все оригиналы фото без водяного знака в 1 тап", "All original photos without watermark in 1 tap"),
                    () -> {
                        dlg.dismiss();
                        HerTokDownloader.downloadAllPhotosAsync(act, media, null);
                    }));
        }

        if (media != null && !media.title.isEmpty()) {
            final String caption = media.title;
            rows.add(HerMaxSheet.buildActionRow(act, theme,
                    HerMaxShapes.GlyphDrawable.ICON_COPY, theme.catBg(2), theme.catFg(2),
                    HerLang.tr("Копировать описание и хештеги", "Copy caption & hashtags"),
                    caption.length() > 50 ? caption.substring(0, 50) + "..." : caption,
                    () -> {
                        dlg.dismiss();
                        copyTextBanner(act, "caption", caption, HerLang.tr("Описание скопировано", "Caption copied"));
                    }));
        }

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_EYE, theme.catBg(3), theme.catFg(3),
                HerLang.tr("Чистый снимок кадра (PNG)", "Clean frame snapshot (PNG)"),
                HerLang.tr("Кадр видеоповерхности без кнопок и текста", "Video frame without UI buttons or text"),
                () -> {
                    dlg.dismiss();
                    HerTokDownloader.captureCleanFrameAsync(act, null);
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_LOCK, theme.catBg(6), theme.catFg(6),
                sPocketLock
                        ? HerLang.tr("Разблокировать касания", "Unlock screen touches")
                        : HerLang.tr("Карманный замок (без рук)", "Pocket Lock (hands-free)"),
                HerLang.tr("Защита экрана от случайных касаний при просмотре", "Prevent accidental screen touches while watching"),
                () -> {
                    dlg.dismiss();
                    setPocketLock(act, !sPocketLock);
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_EDIT, theme.catBg(5), theme.catFg(5),
                HerLang.tr("Редактор экрана v3", "Visual UI Editor v3"),
                HerLang.tr("Скрытие, прозрачность, масштаб и сдвиг любого блока", "Hide, fade, resize or move any UI element"),
                () -> {
                    dlg.dismiss();
                    sEditMode = true;
                    mountEditModeOverlay(act);
                }));

        rows.add(HerMaxSheet.buildActionRow(act, theme,
                HerMaxShapes.GlyphDrawable.ICON_TUNE, theme.catBg(0), theme.catFg(0),
                HerLang.tr("Открыть Настройки HerTok", "Open HerTok Settings"),
                HerLang.tr("Стили iOS 26 / Material You, котики, бейджи и огоньки", "Liquid Glass / Pastel Bento, cats, badges & streaks"),
                () -> {
                    dlg.dismiss();
                    act.startActivity(new Intent(act, HerTokStudioActivity.class));
                }));

        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            int pos = rows.size() == 1
                    ? HerMaxShapes.POS_SINGLE
                    : (i == 0 ? HerMaxShapes.POS_TOP : (i == rows.size() - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
            if (theme.isIosGlass() || theme.isMinimal()) {
                row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, theme.isMinimal() ? 44f : 54f));
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
            list.addView(row, lp);
        }

        sv.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.56f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (rows.size() > 5) svLp.height = maxH;
        sheet.addView(sv, svLp);

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(10 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static void showMusicQuickActionSheet(
            final Activity act, final HerTokTheme theme, final HerTokDownloader.CapturedMedia media) {
        String[] titles = {
            HerLang.tr("Поставить трек в свой профиль", "Set track as profile anthem"),
            HerLang.tr("Сохранить в медиатеку HerMusic", "Save to HerMusic library"),
            HerLang.tr("Скачать звук (MP3 / M4A)", "Download audio (MP3 / M4A)"),
            HerLang.tr("Открыть медиатеку HerMusic (", "Open HerMusic library (") + HerMusicHub.count() + ")"
        };
        String[] subs = {
            HerLang.tr("Отображается в шапке профиля для всех пользователей HerTok", "Shown in your profile header for all HerTok users"),
            HerLang.tr("Добавить в личную библиотеку сохранённых звуков", "Add to your saved audio library"),
            HerLang.tr("Сохранить аудиодорожку ролика на устройство", "Save the video's audio track to device"),
            HerLang.tr("Прослушать сохранённые треки или сменить трек профиля", "Play saved tracks or change profile anthem")
        };
        HerMaxSheet.showBottomListSheet(act, theme, HerLang.tr("Звук и HerMusic", "Sound & HerMusic"),
                media != null && !media.musicTitle.isEmpty() ? media.musicTitle : HerLang.tr("Действия со звуком ролика", "Video audio actions"),
                null, titles, subs, -1, idx -> {
                    if (idx == 0) {
                        HerMusicHub.setProfileAnthemFromMedia(act, media);
                    } else if (idx == 1) {
                        HerMusicHub.saveFromMedia(act, media);
                    } else if (idx == 2) {
                        if (media == null || media.audioUrls.isEmpty()) {
                            HerMaxSheet.showFloatingBanner(act,
                                    HerLang.tr("Аудиодорожка недоступна", "Audio track unavailable"),
                                    HerLang.tr("В этом посте нет отдельного аудиопотока", "This post has no separate audio stream"),
                                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
                            return;
                        }
                        HerTokDownloader.downloadMediaUrlsAsync(act, media.audioUrls, true, media.author + "_audio", null);
                    } else if (idx == 3) {
                        HerMusicHub.showMusicHubSheet(act);
                    }
                });
    }

    public static void showXRayDialog(Context ctx, final HerTokDownloader.CapturedMedia rawMedia) {
        if (ctx == null) return;
        final Activity act = HerMaxSheet.unwrapActivity(ctx);
        if (act == null || act.isFinishing()) return;
        final HerTokDownloader.CapturedMedia media = rawMedia != null ? rawMedia : HerTokDownloader.getLatest();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;

        if (media == null) {
            HerMaxSheet.showFloatingBanner(act,
                    HerLang.tr("X-Ray ещё загружается", "X-Ray is still loading"),
                    HerLang.tr("Пролистай или открой ролик в ленте", "Scroll or open a video in feed"),
                    HerMaxShapes.GlyphDrawable.ICON_INFO, -1);
            return;
        }

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);

        // 1) Hero Cover + Author + Date + Region Card
        LinearLayout hero = new LinearLayout(act);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(Math.round(13 * d), Math.round(12 * d), Math.round(13 * d), Math.round(12 * d));
        hero.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

        float thumbRad = theme.isMinimal() ? 8 * d : (theme.isIosGlass() ? 12 * d : 14 * d);
        FrameLayout thumbBox = new FrameLayout(act);
        thumbBox.setBackground(HerMaxShapes.squircleCard(
                theme.isDark ? 0xFF252730 : 0xFFE5E7EF, theme.strokeSubtle, thumbRad));
        ImageView phIco = new ImageView(act);
        phIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_INFO, theme.primaryAccent, !theme.isMinimal()));
        thumbBox.addView(phIco, new FrameLayout.LayoutParams(
                Math.round(22 * d), Math.round(22 * d), Gravity.CENTER));
        ImageView coverIv = new ImageView(act);
        coverIv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        thumbBox.addView(coverIv, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!media.coverUrl.isEmpty()) {
            HerMaxSheet.loadRoundedThumbAsync(coverIv, media.coverUrl, Math.round(170 * d), thumbRad);
        }
        LinearLayout.LayoutParams tblp = new LinearLayout.LayoutParams(Math.round(62 * d), Math.round(84 * d));
        tblp.rightMargin = Math.round(12 * d);
        hero.addView(thumbBox, tblp);

        LinearLayout hCol = new LinearLayout(act);
        hCol.setOrientation(LinearLayout.VERTICAL);

        TextView tagTv = new TextView(act);
        tagTv.setText(HerLang.tr("X-RAY ИНСПЕКТОР ПОТОКА", "X-RAY STREAM INSPECTOR"));
        tagTv.setTextSize(10f);
        tagTv.setLetterSpacing(0.06f);
        tagTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tagTv.setTextColor(theme.primaryAccent);
        hCol.addView(tagTv);

        String handleStr = !media.handle.isEmpty() ? ("@" + media.handle) : media.author;
        String fullAuthor = !media.authorNickname.isEmpty() && !media.authorNickname.equalsIgnoreCase(media.handle)
                ? (media.authorNickname + " (" + handleStr + ")")
                : handleStr;
        TextView authTv = new TextView(act);
        authTv.setText(fullAuthor);
        authTv.setTextSize(15.5f);
        authTv.setSingleLine(true);
        authTv.setEllipsize(TextUtils.TruncateAt.END);
        authTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        authTv.setTextColor(theme.textPrimary);
        authTv.setPadding(0, Math.round(2 * d), 0, 0);
        hCol.addView(authTv);

        if (media.createdSec > 1000000000L) {
            String dateStr = new SimpleDateFormat("dd.MM.yyyy · HH:mm:ss", Locale.getDefault())
                    .format(new Date(media.createdSec * 1000L));
            TextView dtTv = new TextView(act);
            dtTv.setText(dateStr);
            dtTv.setTextSize(12f);
            dtTv.setTextColor(theme.textSecondary);
            dtTv.setPadding(0, Math.round(2 * d), 0, 0);
            hCol.addView(dtTv);
        }

        if (!media.regionIso.isEmpty()) {
            TextView regTv = new TextView(act);
            regTv.setText(HerTokConfig.flagEmoji(media.regionIso) + "  "
                    + HerTokConfig.localizedCountryName(media.regionIso, media.regionIso.toUpperCase(Locale.ROOT)));
            regTv.setTextSize(12f);
            regTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            regTv.setTextColor(theme.textPrimary);
            regTv.setPadding(0, Math.round(2 * d), 0, 0);
            hCol.addView(regTv);
        }

        if (!media.musicTitle.isEmpty() || !media.musicAuthor.isEmpty()) {
            String mus = !media.musicTitle.isEmpty()
                    ? (media.musicAuthor.isEmpty() ? media.musicTitle : (media.musicTitle + " — " + media.musicAuthor))
                    : media.musicAuthor;
            TextView musTv = new TextView(act);
            musTv.setText(HerLang.tr("Звук: ", "Sound: ") + mus);
            musTv.setTextSize(11.2f);
            musTv.setSingleLine(true);
            musTv.setEllipsize(TextUtils.TruncateAt.END);
            musTv.setTextColor(theme.primaryAccent);
            musTv.setPadding(0, Math.round(3 * d), 0, 0);
            hCol.addView(musTv);
        }

        hero.addView(hCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Math.round(10 * d);
        sheet.addView(hero, hlp);

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(act);
        body.setOrientation(LinearLayout.VERTICAL);

        // 2) 2x2 Bento Stat Grid
        LinearLayout gridRow1 = new LinearLayout(act);
        gridRow1.setOrientation(LinearLayout.HORIZONTAL);
        gridRow1.addView(buildXRayStatTile(act, theme, HerMaxShapes.GlyphDrawable.ICON_PLAY,
                formatCompactCount(media.views), HerLang.tr("Просмотры", "Views"), d),
                makeHalfTileLp(d, true));
        gridRow1.addView(buildXRayStatTile(act, theme, HerMaxShapes.GlyphDrawable.ICON_SPARK,
                formatCompactCount(media.likes), HerLang.tr("Лайки", "Likes"), d),
                makeHalfTileLp(d, false));
        LinearLayout.LayoutParams gr1Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gr1Lp.bottomMargin = Math.round(8 * d);
        body.addView(gridRow1, gr1Lp);

        LinearLayout gridRow2 = new LinearLayout(act);
        gridRow2.setOrientation(LinearLayout.HORIZONTAL);
        gridRow2.addView(buildXRayStatTile(act, theme, HerMaxShapes.GlyphDrawable.ICON_INBOX,
                formatCompactCount(media.comments), HerLang.tr("Комментарии", "Comments"), d),
                makeHalfTileLp(d, true));
        String fourthVal = !media.photoUrls.isEmpty()
                ? (media.photoUrls.size() + HerLang.tr(" шт.", " pcs"))
                : (media.shares > 0 ? formatCompactCount(media.shares)
                        : (media.durationSec > 0 ? (media.durationSec + HerLang.tr(" сек", "s")) : "MP4"));
        String fourthLbl = !media.photoUrls.isEmpty()
                ? HerLang.tr("Фото слайдшоу", "Photo slideshow")
                : (media.shares > 0 ? HerLang.tr("Репосты", "Shares") : HerLang.tr("Длительность", "Duration"));
        gridRow2.addView(buildXRayStatTile(act, theme, HerMaxShapes.GlyphDrawable.ICON_LAYERS,
                fourthVal, fourthLbl, d),
                makeHalfTileLp(d, false));
        LinearLayout.LayoutParams gr2Lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        gr2Lp.bottomMargin = Math.round(10 * d);
        body.addView(gridRow2, gr2Lp);

        // 3) Technical Stream & Codec Specs Card
        LinearLayout specsCard = new LinearLayout(act);
        specsCard.setOrientation(LinearLayout.VERTICAL);
        specsCard.setPadding(Math.round(14 * d), Math.round(11 * d), Math.round(14 * d), Math.round(11 * d));
        specsCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

        HerTokDownloader.VideoTrack topTr = !media.videoTracks.isEmpty() ? media.videoTracks.get(0) : null;
        int rw = topTr != null && topTr.width > 0 ? topTr.width : media.width;
        int rh = topTr != null && topTr.height > 0 ? topTr.height : media.height;
        if (rw > 0 && rh > 0) {
            addXRaySpecLine(act, specsCard, theme, HerLang.tr("Разрешение", "Resolution"),
                    rw + " × " + rh + (topTr != null ? (" (" + topTr.label + ")") : ""), d);
        }
        if (topTr != null) {
            String codecSpec = topTr.codec
                    + (topTr.fps > 0 ? (" · " + topTr.fps + " FPS") : "")
                    + (topTr.isHdr ? " · HDR10" : " · SDR");
            addXRaySpecLine(act, specsCard, theme, HerLang.tr("Видеокодек", "Video codec"), codecSpec, d);
            if (topTr.bitrateKbps > 0 || topTr.approxBytes > 0L) {
                String brSpec = (topTr.bitrateKbps > 0 ? (topTr.bitrateKbps + HerLang.tr(" кбит/с", " kbps")) : "")
                        + (topTr.bitrateKbps > 0 && topTr.approxBytes > 0L ? " · " : "")
                        + (topTr.approxBytes > 0L ? HerLang.trFmt("~%.2f МБ", "~%.2f MB", topTr.approxBytes / 1048576.0) : "");
                addXRaySpecLine(act, specsCard, theme, HerLang.tr("Поток / объём", "Bitrate / size"), brSpec, d);
            }
        }
        if (media.durationSec > 0) {
            addXRaySpecLine(act, specsCard, theme, HerLang.tr("Длительность", "Duration"),
                    HerLang.trFmt("%d:%02d (%d сек)", "%d:%02d (%ds)", media.durationSec / 60, media.durationSec % 60, media.durationSec), d);
        }
        addXRaySpecLine(act, specsCard, theme, HerLang.tr("Захвачено потоков", "Captured streams"),
                media.videoTracks.size() + HerLang.tr(" видео · ", " video · ") + media.audioUrls.size() + HerLang.tr(" аудио", " audio"), d);
        addXRaySpecLine(act, specsCard, theme, HerLang.tr("ID ролика (AID)", "Video ID (AID)"), media.aid, d);

        if (!media.title.isEmpty()) {
            TextView capTv = new TextView(act);
            capTv.setText(media.title);
            capTv.setTextSize(12.2f);
            capTv.setMaxLines(4);
            capTv.setEllipsize(TextUtils.TruncateAt.END);
            capTv.setTextColor(theme.textSecondary);
            capTv.setPadding(0, Math.round(8 * d), 0, Math.round(2 * d));
            specsCard.addView(capTv);
        }

        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        spLp.bottomMargin = Math.round(10 * d);
        body.addView(specsCard, spLp);

        // 4) 1-Tap Quick Copy Pills Strip
        HorizontalScrollView copyHsv = new HorizontalScrollView(act);
        copyHsv.setHorizontalScrollBarEnabled(false);
        LinearLayout copyRow = new LinearLayout(act);
        copyRow.setOrientation(LinearLayout.HORIZONTAL);
        addXRayCopyChip(act, copyRow, theme, "ID: " + (media.aid.length() > 8 ? media.aid.substring(media.aid.length() - 8) : media.aid),
                () -> copyTextBanner(act, "aid", media.aid, HerLang.tr("ID ролика скопирован", "Video ID copied")), d);
        if (!handleStr.isEmpty()) {
            addXRayCopyChip(act, copyRow, theme, HerLang.tr("Копировать ", "Copy ") + handleStr,
                    () -> copyTextBanner(act, "author", handleStr, HerLang.tr("Автор скопирован", "Author copied")), d);
        }
        if (!media.title.isEmpty()) {
            addXRayCopyChip(act, copyRow, theme, HerLang.tr("Описание", "Caption"),
                    () -> copyTextBanner(act, "caption", media.title, HerLang.tr("Описание скопировано", "Caption copied")), d);
        }
        if (!media.videoUrl.isEmpty()) {
            addXRayCopyChip(act, copyRow, theme, HerLang.tr("CDN Поток", "CDN Stream"),
                    () -> copyTextBanner(act, "stream", media.videoUrl, HerLang.tr("Прямая ссылка CDN скопирована", "Direct CDN link copied")), d);
        }
        addXRayCopyChip(act, copyRow, theme,
                HerWatchLater.isSaved(media.aid)
                        ? HerLang.tr("Убрать из Позже", "Remove Watch Later")
                        : HerLang.tr("+ Посмотреть позже", "+ Watch Later"),
                () -> {
                    HerWatchLater.toggleSave(act, media);
                    dlg.dismiss();
                }, d);
        addXRayCopyChip(act, copyRow, theme, HerLang.tr("В профиль (Трек)", "Profile Anthem"),
                () -> {
                    HerMusicHub.setProfileAnthemFromMedia(act, media);
                    dlg.dismiss();
                }, d);
        addXRayCopyChip(act, copyRow, theme, "HerBlock",
                () -> {
                    dlg.dismiss();
                    HerSegmentSkip.showMarkSegmentDialog(act);
                }, d);
        copyHsv.addView(copyRow);
        LinearLayout.LayoutParams chLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        chLp.bottomMargin = Math.round(12 * d);
        body.addView(copyHsv, chLp);

        sv.addView(body);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.52f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        svLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        if (!media.title.isEmpty() && media.title.length() > 140) svLp.height = maxH;
        sheet.addView(sv, svLp);

        LinearLayout bottomRow = new LinearLayout(act);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        cLp.rightMargin = Math.round(8 * d);
        bottomRow.addView(closeBtn, cLp);

        TextView dlBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Скачать без знака", "Download No Watermark"), 1, v -> {
            dlg.dismiss();
            HerTokDownloader.showDownloadChooserSheet(act);
        });
        bottomRow.addView(dlBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        sheet.addView(bottomRow);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    private static LinearLayout.LayoutParams makeHalfTileLp(float d, boolean isLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (isLeft) lp.rightMargin = Math.round(8 * d);
        return lp;
    }

    private static LinearLayout buildXRayStatTile(
            Activity act, HerTokTheme theme, int iconType, String value, String label, float d) {
        float rad = theme.isMinimal() ? 10 * d : (theme.isIosGlass() ? 16 * d : 18 * d);
        LinearLayout tile = new LinearLayout(act);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
        tile.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, rad));

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, theme.primaryAccent, !theme.isMinimal()));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d));
        ilp.rightMargin = Math.round(10 * d);
        tile.addView(ico, ilp);

        LinearLayout col = new LinearLayout(act);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView vTv = new TextView(act);
        vTv.setText(value);
        vTv.setTextSize(15f);
        vTv.setSingleLine(true);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        vTv.setTextColor(theme.textPrimary);
        col.addView(vTv);

        TextView lTv = new TextView(act);
        lTv.setText(label);
        lTv.setTextSize(11f);
        lTv.setSingleLine(true);
        lTv.setTextColor(theme.textSecondary);
        col.addView(lTv);

        tile.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return tile;
    }

    private static void addXRaySpecLine(
            Activity act, LinearLayout parent, HerTokTheme theme, String key, String val, float d) {
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(3.5f * d), 0, Math.round(3.5f * d));

        TextView kTv = new TextView(act);
        kTv.setText(key);
        kTv.setTextSize(12f);
        kTv.setTextColor(theme.textSecondary);
        row.addView(kTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.92f));

        TextView vTv = new TextView(act);
        vTv.setText(val);
        vTv.setTextSize(12.2f);
        vTv.setGravity(Gravity.END);
        vTv.setSingleLine(true);
        vTv.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        vTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        vTv.setTextColor(theme.textPrimary);
        row.addView(vTv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.25f));
        parent.addView(row);
    }

    private static void addXRayCopyChip(
            Activity act, LinearLayout row, HerTokTheme theme, String label, final Runnable click, float d) {
        TextView chip = new TextView(act);
        chip.setText(label);
        chip.setTextSize(11.5f);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        chip.setTextColor(theme.primaryAccent);
        chip.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
        chip.setBackground(HerMaxShapes.rippleSquircle(
                theme.primaryContainer, theme.secondarySoft,
                theme.isMinimal() ? theme.strokeSubtle : 0,
                theme.isMinimal() ? 8 * d : 999f));
        HerMotion.touch(chip);
        chip.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            if (click != null) click.run();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = Math.round(7 * d);
        row.addView(chip, lp);
    }

    private static void copyTextBanner(Context ctx, String label, String text, String title) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(label, text));
            HerMaxSheet.showFloatingBanner(ctx, title,
                    text.length() > 50 ? (text.substring(0, 50) + "...") : text,
                    HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "copyTextBanner failed", t);
        }
    }

    private static String formatCompactCount(long n) {
        if (n <= 0L) return "—";
        if (n >= 1_000_000L) return String.format(Locale.US, "%.1fM", n / 1_000_000.0);
        if (n >= 1_000L) return String.format(Locale.US, "%.1fK", n / 1_000.0);
        return String.valueOf(n);
    }

    // ---- Narrow Edge Swipe Gestures (OFF by default, strict edge strips) ----

    private static void wrapWindowTouch(Activity activity) {
        Window w = activity.getWindow();
        if (w == null) return;
        View decor = w.getDecorView();
        if (decor.getTag(TAG_TOUCH_HOOKED) != null) return;
        decor.setTag(TAG_TOUCH_HOOKED, Boolean.TRUE);
        Window.Callback orig = w.getCallback();
        if (orig == null) return;
        w.setCallback(new WindowCallbackProxy(activity, orig));
    }

    // ---- Pocket / Hands-Free Lock & Smart Touch Zone Constructor ----

    private static final Runnable POCKET_HOLD_TICK = new Runnable() {
        @Override
        public void run() {
            if (!sPocketLock || sPocketHoldDownMs <= 0L) return;
            Activity act = sPocketHoldAct.get();
            if (act == null || act.isFinishing()) return;
            View root = act.findViewById(android.R.id.content);
            View pill = root != null ? root.findViewById(TAG_POCKET_PILL) : null;
            long elapsed = SystemClock.uptimeMillis() - sPocketHoldDownMs;
            float frac = Math.min(1f, elapsed / 650f);
            if (pill != null) {
                View barV = pill.findViewWithTag("pocket_bar");
                if (barV instanceof HerMaxSheet.BannerProgressView) {
                    HerTokTheme theme = HerTokTheme.resolve(act);
                    ((HerMaxSheet.BannerProgressView) barV).update(
                            frac, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x2A000000);
                }
            }
            if (elapsed >= 650L) {
                sPocketHoldDownMs = 0L;
                HerMotion.hapticTick(pill != null ? pill : root);
                setPocketLock(act, false);
            } else {
                MAIN.postDelayed(this, 16L);
            }
        }
    };

    public static void setPocketLock(Activity act, boolean locked) {
        sPocketLock = locked;
        sPocketHoldDownMs = 0L;
        MAIN.removeCallbacks(POCKET_HOLD_TICK);
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        View existing = frame.findViewById(TAG_POCKET_PILL);
        if (!locked) {
            if (existing != null) frame.removeView(existing);
            HerMaxSheet.showFloatingBanner(act,
                    HerLang.tr("Экран разблокирован", "Screen unlocked"),
                    HerLang.tr("Касания и свайпы снова активны", "Touches and swipes are active again"),
                    HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
            return;
        }
        if (existing != null) return;
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        LinearLayout pill = new LinearLayout(act);
        pill.setId(TAG_POCKET_PILL);
        pill.setOrientation(LinearLayout.VERTICAL);
        pill.setPadding(Math.round(16 * d), Math.round(10 * d), Math.round(16 * d), Math.round(10 * d));
        if (theme.isIosGlass()) {
            int gBg = theme.isDark ? 0xE6181A22 : 0xF0FFFFFF;
            pill.setBackground(HerMaxShapes.iosGlassCorners(gBg, theme.strokeSubtle, theme.isDark, d,
                    22 * d, 22 * d, 22 * d, 22 * d));
        } else if (theme.isMinimal()) {
            pill.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, 12 * d));
        } else {
            pill.setBackground(HerMaxShapes.squircleCard(
                    (theme.surfaceCard & 0x00FFFFFF) | 0xEC000000, theme.primaryAccent, Math.round(24 * d)));
        }
        pill.setElevation(Math.round(10 * d));

        LinearLayout topRow = new LinearLayout(act);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                HerMaxShapes.GlyphDrawable.ICON_LOCK, theme.primaryAccent, !theme.isMinimal()));
        topRow.addView(ico, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));

        TextView tv = new TextView(act);
        tv.setText(HerLang.tr("Карманный замок · Удерживай для выхода", "Pocket Lock · Hold to unlock"));
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(theme.textPrimary);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Math.round(10 * d);
        topRow.addView(tv, tlp);
        pill.addView(topRow);

        HerMaxSheet.BannerProgressView holdBar = new HerMaxSheet.BannerProgressView(act);
        holdBar.setTag("pocket_bar");
        holdBar.update(0f, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x2A000000);
        LinearLayout.LayoutParams hblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round((theme.isMinimal() ? 2.5f : 3.5f) * d));
        hblp.topMargin = Math.round(7 * d);
        pill.addView(holdBar, hblp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flp.bottomMargin = Math.round(88 * d);
        frame.addView(pill, flp);
        HerMotion.rise(pill);
    }

    private static void resetPocketHoldBar(Activity act, View pill) {
        sPocketHoldDownMs = 0L;
        MAIN.removeCallbacks(POCKET_HOLD_TICK);
        if (pill != null && act != null) {
            View barV = pill.findViewWithTag("pocket_bar");
            if (barV instanceof HerMaxSheet.BannerProgressView) {
                HerTokTheme theme = HerTokTheme.resolve(act);
                ((HerMaxSheet.BannerProgressView) barV).update(
                        0f, theme.primaryAccent, (theme.textSecondary & 0x00FFFFFF) | 0x2A000000);
            }
        }
    }

    private static boolean handlePocketTouch(Activity act, MotionEvent ev) {
        if (!sPocketLock || sEditMode) return false;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return true;
        View pill = root.findViewById(TAG_POCKET_PILL);
        if (pill == null) {
            setPocketLock(act, true);
            pill = root.findViewById(TAG_POCKET_PILL);
        }
        int[] loc = new int[2];
        boolean onPill = false;
        if (pill != null) {
            pill.getLocationOnScreen(loc);
            float rx = ev.getRawX(), ry = ev.getRawY();
            onPill = rx >= loc[0] - 24 && rx <= loc[0] + pill.getWidth() + 24
                    && ry >= loc[1] - 24 && ry <= loc[1] + pill.getHeight() + 24;
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (onPill) {
                    sPocketHoldDownMs = SystemClock.uptimeMillis();
                    sPocketHoldAct = new WeakReference<>(act);
                    HerMotion.hapticTick(pill);
                    MAIN.removeCallbacks(POCKET_HOLD_TICK);
                    MAIN.post(POCKET_HOLD_TICK);
                } else {
                    resetPocketHoldBar(act, pill);
                    if (pill != null) {
                        final View fPill = pill;
                        fPill.animate().alpha(1f).scaleX(1.04f).scaleY(1.04f).setDuration(120L).withEndAction(() ->
                                fPill.animate().scaleX(1f).scaleY(1f).setDuration(130L).start()).start();
                    }
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!onPill && sPocketHoldDownMs > 0L) {
                    resetPocketHoldBar(act, pill);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (onPill && sPocketHoldDownMs > 0L && (SystemClock.uptimeMillis() - sPocketHoldDownMs) >= 650L) {
                    sPocketHoldDownMs = 0L;
                    MAIN.removeCallbacks(POCKET_HOLD_TICK);
                    HerMotion.hapticTick(pill != null ? pill : root);
                    setPocketLock(act, false);
                } else {
                    resetPocketHoldBar(act, pill);
                }
                return true;
        }
        return true;
    }

    public static boolean interceptFeedDoubleTap(MotionEvent ev) {
        if (ev == null || sEditMode || sPocketLock || !HerTokConfig.isTouchZones()) return false;
        Activity act = sMainAct.get();
        if (act == null || act.isFinishing()) act = HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing() || HerGlassEngine.isInLiveRoom()) return false;
        View decor = act.getWindow() != null ? act.getWindow().getDecorView() : null;
        int w = (decor != null && decor.getWidth() > 0)
                ? decor.getWidth() : act.getResources().getDisplayMetrics().widthPixels;
        if (w <= 0) return false;
        float rx = ev.getRawX();
        int sec = HerTokConfig.getDtapSeekSec();
        int delta = 0;
        if (rx <= w * 0.33f) {
            delta = -sec;
        } else if (rx >= w * 0.67f) {
            delta = sec;
        }
        if (delta == 0) return false;
        if (HerSpeedControl.seekRelativeSeconds(delta)) {
            if (decor != null) HerMotion.hapticTick(decor);
            showSeekHud(act, delta);
            return true;
        }
        return false;
    }

    private static boolean handleEdgeTouch(Activity act, MotionEvent ev) {
        if (sEditMode) return false;
        if (sPocketLock) return handlePocketTouch(act, ev);
        View focused = act.getCurrentFocus();
        if (focused instanceof android.widget.EditText) return false;
        View root = act.findViewById(android.R.id.content);
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return false;
        int w = root.getWidth();
        int h = root.getHeight();
        int slop = ViewConfiguration.get(act).getScaledTouchSlop();

        if (!HerTokConfig.isEdgeSwipes()) return false;

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                sEdgeActive = false;
                sEdgeMode = 0;
                float x = ev.getRawX();
                float y = ev.getRawY();
                // Protect top 18% & bottom 15% (or 22%..78%) from accidental edge swipes
                float minY = HerTokConfig.isEdgeSafeZone() ? h * 0.18f : h * 0.08f;
                float maxY = HerTokConfig.isEdgeSafeZone() ? h * 0.85f : h * 0.92f;
                if (y < minY || y > maxY) return false;
                if (x <= w * 0.055f) sEdgeMode = 1;
                else if (x >= w * 0.945f) sEdgeMode = 2;
                if (sEdgeMode != 0) {
                    sDownX = x;
                    sDownY = y;
                    if (sEdgeMode == 1) {
                        WindowManager.LayoutParams lp = act.getWindow().getAttributes();
                        sStartBrightness = lp.screenBrightness < 0 ? 0.5f : lp.screenBrightness;
                    } else {
                        AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                        if (am != null) {
                            sMaxVol = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                            sStartVol = am.getStreamVolume(AudioManager.STREAM_MUSIC);
                        }
                    }
                }
                return false;
            }
            case MotionEvent.ACTION_POINTER_DOWN: {
                sEdgeActive = false;
                sEdgeMode = 0;
                return false;
            }
            case MotionEvent.ACTION_MOVE: {
                if (sEdgeMode == 0) return false;
                float dy = sDownY - ev.getRawY();
                float dx = Math.abs(ev.getRawX() - sDownX);
                if (!sEdgeActive) {
                    if (dx > slop * 1.4f && dx > Math.abs(dy)) {
                        sEdgeMode = 0;
                        return false;
                    }
                    if (Math.abs(dy) > slop * 1.8f && Math.abs(dy) > dx * 2.2f) {
                        sEdgeActive = true;
                    } else {
                        return false;
                    }
                }
                float deltaPct = dy / (h * 0.50f);
                if (sEdgeMode == 1) {
                    float next = Math.max(0.02f, Math.min(1f, sStartBrightness + deltaPct));
                    WindowManager.LayoutParams lp = act.getWindow().getAttributes();
                    lp.screenBrightness = next;
                    act.getWindow().setAttributes(lp);
                    int pct = Math.round(next * 100f);
                    showHud(act, HerMaxShapes.GlyphDrawable.ICON_BRIGHTNESS, HerLang.tr("Яркость", "Brightness"), pct);
                } else {
                    AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                    if (am != null) {
                        int target = Math.max(0, Math.min(sMaxVol, Math.round(sStartVol + deltaPct * sMaxVol)));
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                        int pct = Math.round((target * 100f) / sMaxVol);
                        showHud(act, HerMaxShapes.GlyphDrawable.ICON_VOLUME, HerLang.tr("Громкость", "Volume"), pct);
                    }
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                boolean was = sEdgeActive;
                sEdgeActive = false;
                sEdgeMode = 0;
                if (was) hideHudDelayed(act);
                return was;
            }
        }
        return false;
    }

    private static final class HudTrackView extends View {
        private final Paint trackP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillP = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rf = new RectF();
        private float frac = 0f;
        private int trackColor = 0x33FFFFFF;
        private int fillColor = 0xFFFFFFFF;

        HudTrackView(Context ctx) {
            super(ctx);
        }

        void setState(int pct, int trackCol, int fillCol) {
            this.frac = Math.max(0f, Math.min(1f, pct / 100f));
            this.trackColor = trackCol;
            this.fillColor = fillCol;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 2f || h <= 2f) return;
            float r = h * 0.5f;
            rf.set(0f, 0f, w, h);
            trackP.setColor(trackColor);
            canvas.drawRoundRect(rf, r, r, trackP);
            float fw = Math.max(h, w * frac);
            if (frac > 0.005f) {
                rf.set(0f, 0f, Math.min(w, fw), h);
                fillP.setColor(fillColor);
                canvas.drawRoundRect(rf, r, r, fillP);
            }
        }
    }

    private static void showHud(Activity act, int iconType, String title, int pct) {
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        LinearLayout pill = frame.findViewById(TAG_HUD_PILL);
        HerTokTheme t = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        if (pill == null) {
            pill = new LinearLayout(act);
            pill.setId(TAG_HUD_PILL);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setPadding(Math.round(14 * d), Math.round(11 * d), Math.round(16 * d), Math.round(11 * d));

            ImageView iv = new ImageView(act);
            iv.setTag("ico");
            pill.addView(iv, new LinearLayout.LayoutParams(Math.round(21 * d), Math.round(21 * d)));

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Math.round(132 * d), ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Math.round(10 * d);

            TextView tv = new TextView(act);
            tv.setTag("lbl");
            tv.setTextSize(12.8f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            col.addView(tv);

            HudTrackView bar = new HudTrackView(act);
            bar.setTag("bar");
            LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round((t.isMinimal() ? 3.5f : 6f) * d));
            pblp.topMargin = Math.round(6 * d);
            col.addView(bar, pblp);

            pill.addView(col, clp);
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            frame.addView(pill, flp);
        }

        if (t.isIosGlass()) {
            int gBg = t.isDark ? 0xDD181A22 : 0xEBFFFFFF;
            pill.setBackground(HerMaxShapes.iosGlassCorners(gBg, t.strokeSubtle, t.isDark, d,
                    22 * d, 22 * d, 22 * d, 22 * d));
        } else if (t.isMinimal()) {
            int mBg = t.isDark ? 0xF0090A0E : 0xF5FFFFFF;
            pill.setBackground(HerMaxShapes.rounded(mBg, t.strokeSubtle, Math.max(1f, 0.9f * d), 11 * d));
        } else {
            pill.setBackground(HerMaxShapes.squircleCard((t.surfaceCard & 0x00FFFFFF) | 0xEC000000, 0, Math.round(26 * d)));
        }

        ImageView iv = pill.findViewWithTag("ico");
        if (iv != null) {
            int icPri = t.isIosGlass() && t.isDark ? 0xFFFFFFFF : t.primaryAccent;
            iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    iconType, icPri, HerVectorIcons.deriveSecondary(t.primaryAccent, 0.45f), !t.isMinimal()));
        }
        TextView tv = pill.findViewWithTag("lbl");
        if (tv != null) {
            tv.setTextColor(t.textPrimary);
            tv.setText(pct >= 0 ? (title + " · " + pct + "%") : title);
        }
        View barV = pill.findViewWithTag("bar");
        if (barV instanceof HudTrackView) {
            HudTrackView bar = (HudTrackView) barV;
            if (pct >= 0) {
                bar.setVisibility(View.VISIBLE);
                int trCol = t.isLight ? 0x1F000000 : 0x2EFFFFFF;
                int flCol = t.isIosGlass() && t.isDark ? 0xFFFFFFFF : t.primaryAccent;
                bar.setState(pct, trCol, flCol);
            } else {
                bar.setVisibility(View.GONE);
            }
        }
        if (pct >= 0 && pill.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) pill.getLayoutParams();
            if (flp.gravity != Gravity.CENTER || flp.leftMargin != 0 || flp.rightMargin != 0) {
                flp.gravity = Gravity.CENTER;
                flp.leftMargin = 0;
                flp.rightMargin = 0;
                pill.setLayoutParams(flp);
            }
        }
        pill.setVisibility(View.VISIBLE);
    }

    private static void showSeekHud(Activity act, int deltaSec) {
        String title = (deltaSec < 0 ? "<< " : "") + (deltaSec > 0 ? "+" : "") + deltaSec + HerLang.tr(" сек", "s") + (deltaSec > 0 ? " >>" : "");
        long durMs = HerSpeedControl.getLastDurMs();
        long posMs = HerSpeedControl.getLastPosMs();
        if (durMs > 0L) {
            long sec = Math.max(0L, posMs / 1000L);
            title = title + " · " + String.format(Locale.US, "%d:%02d", sec / 60L, sec % 60L);
        }
        showHud(act, HerMaxShapes.GlyphDrawable.ICON_PLAY, title, -1);
        View root = act.findViewById(android.R.id.content);
        if (root != null) {
            LinearLayout pill = root.findViewById(TAG_HUD_PILL);
            if (pill != null) {
                View pb = pill.findViewWithTag("bar");
                if (pb != null) pb.setVisibility(View.GONE);
                ViewGroup.LayoutParams lp = pill.getLayoutParams();
                if (lp instanceof FrameLayout.LayoutParams) {
                    FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) lp;
                    flp.gravity = Gravity.CENTER_VERTICAL | (deltaSec < 0 ? Gravity.START : Gravity.END);
                    float d = act.getResources().getDisplayMetrics().density;
                    flp.leftMargin = deltaSec < 0 ? Math.round(28 * d) : 0;
                    flp.rightMargin = deltaSec > 0 ? Math.round(28 * d) : 0;
                    pill.setLayoutParams(flp);
                }
            }
        }
        hideHudDelayed(act);
    }

    private static void hideHudDelayed(Activity act) {
        sHudHideAct = new WeakReference<>(act);
        MAIN.removeCallbacks(DEBOUNCED_HIDE_HUD);
        MAIN.postDelayed(DEBOUNCED_HIDE_HUD, 850L);
    }

    // ---- Visual Material You UI Editor (Live Bounding-Box Inspector + Parent Expand + Scroll-Proof Hide) ----

    private static final class HiddenMarker {
        final View view;
        final String key;
        final String label;
        final RectF box = new RectF();
        HiddenMarker(View view, String key, String label) {
            this.view = view;
            this.key = key;
            this.label = label;
        }
    }

    private static final class SelectionOverlayView extends View {
        private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint boxStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hiddenFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint hiddenStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tagBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tagTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF targetBox = new RectF();
        private final RectF tagRect = new RectF();
        private final List<HiddenMarker> hiddenMarkers = new ArrayList<>();
        private boolean hasTarget = false;
        private String sizeTag = "";

        SelectionOverlayView(Activity act, HerTokTheme theme) {
            super(act);
            float d = act.getResources().getDisplayMetrics().density;
            scrimPaint.setColor(0x16000000);
            boxFill.setStyle(Paint.Style.FILL);
            boxFill.setColor((theme.primaryAccent & 0x00FFFFFF) | 0x2E000000);
            boxStroke.setStyle(Paint.Style.STROKE);
            boxStroke.setColor(theme.primaryAccent);
            boxStroke.setStrokeWidth(HerMaxShapes.rawDp(act, 2.5f));
            hiddenFill.setStyle(Paint.Style.FILL);
            hiddenFill.setColor(0x28EF4444);
            hiddenStroke.setStyle(Paint.Style.STROKE);
            hiddenStroke.setColor(0xFFEF4444);
            hiddenStroke.setStrokeWidth(HerMaxShapes.rawDp(act, 2.0f));
            hiddenStroke.setPathEffect(new DashPathEffect(
                    new float[]{HerMaxShapes.rawDp(act, 7), HerMaxShapes.rawDp(act, 5)}, 0f));
            tagBgPaint.setStyle(Paint.Style.FILL);
            tagBgPaint.setColor(theme.primaryAccent);
            tagTextPaint.setColor(theme.onPrimaryAccent);
            tagTextPaint.setTextSize(10.5f * d);
            tagTextPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }

        void highlightView(View target) {
            if (target == null) {
                hasTarget = false;
                sizeTag = "";
            } else {
                int[] selfLoc = new int[2];
                int[] tLoc = new int[2];
                getLocationOnScreen(selfLoc);
                target.getLocationOnScreen(tLoc);
                float left = tLoc[0] - selfLoc[0];
                float top = tLoc[1] - selfLoc[1];
                float w = target.getWidth() * target.getScaleX();
                float h = target.getHeight() * target.getScaleY();
                float cx = left + target.getWidth() * 0.5f;
                float cy = top + target.getHeight() * 0.5f;
                targetBox.set(cx - w * 0.5f, cy - h * 0.5f, cx + w * 0.5f, cy + h * 0.5f);
                hasTarget = targetBox.width() > 0 && targetBox.height() > 0;
                sizeTag = Math.round(w) + "×" + Math.round(h) + " px";
            }
            invalidate();
        }

        void setHiddenMarkers(List<HiddenMarker> markers) {
            hiddenMarkers.clear();
            int[] selfLoc = new int[2];
            int[] tLoc = new int[2];
            getLocationOnScreen(selfLoc);
            if (markers != null) {
                for (HiddenMarker m : markers) {
                    if (m.view == null) continue;
                    m.view.getLocationOnScreen(tLoc);
                    float left = tLoc[0] - selfLoc[0];
                    float top = tLoc[1] - selfLoc[1];
                    m.box.set(left, top, left + Math.max(24, m.view.getWidth()), top + Math.max(24, m.view.getHeight()));
                    hiddenMarkers.add(m);
                }
            }
            invalidate();
        }

        HiddenMarker hitHiddenMarker(float rawX, float rawY) {
            if (!sShowHiddenOverlay || hiddenMarkers.isEmpty()) return null;
            int[] selfLoc = new int[2];
            getLocationOnScreen(selfLoc);
            float lx = rawX - selfLoc[0];
            float ly = rawY - selfLoc[1];
            HiddenMarker best = null;
            float bestArea = Float.MAX_VALUE;
            for (HiddenMarker m : hiddenMarkers) {
                if (m.box.contains(lx, ly)) {
                    float a = m.box.width() * m.box.height();
                    if (a < bestArea) {
                        bestArea = a;
                        best = m;
                    }
                }
            }
            return best;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawRect(0, 0, getWidth(), getHeight(), scrimPaint);
            float d = getResources().getDisplayMetrics().density;
            float rad = 10f * d;
            if (sShowHiddenOverlay) {
                for (HiddenMarker m : hiddenMarkers) {
                    canvas.drawRoundRect(m.box, rad, rad, hiddenFill);
                    canvas.drawRoundRect(m.box, rad, rad, hiddenStroke);
                }
            }
            if (hasTarget) {
                canvas.drawRoundRect(targetBox, rad, rad, boxFill);
                canvas.drawRoundRect(targetBox, rad, rad, boxStroke);
                if (!sizeTag.isEmpty()) {
                    float tw = tagTextPaint.measureText(sizeTag);
                    float padH = 7f * d;
                    float th = 19f * d;
                    float tx = Math.max(8f * d, Math.min(getWidth() - tw - padH * 2f - 8f * d, targetBox.left));
                    float ty = targetBox.top > th + 12f * d ? (targetBox.top - th - 4f * d) : (targetBox.bottom + 4f * d);
                    tagRect.set(tx, ty, tx + tw + padH * 2f, ty + th);
                    canvas.drawRoundRect(tagRect, 6f * d, 6f * d, tagBgPaint);
                    Paint.FontMetrics fm = tagTextPaint.getFontMetrics();
                    float base = tagRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
                    canvas.drawText(sizeTag, tx + padH, base, tagTextPaint);
                }
            }
        }
    }

    public static void mountEditModeOverlay(Activity act) {
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        if (frame.findViewById(TAG_EDIT_BAR) != null) return;

        sShowHiddenOverlay = false;
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        SelectionOverlayView overlay = new SelectionOverlayView(act, theme);
        overlay.setId(TAG_EDIT_SHIELD);

        final View[] selectedRef = new View[1];
        final View[] rootPickedRef = new View[1];
        final LinearLayout inspectorSheet = new LinearLayout(act);
        inspectorSheet.setOrientation(LinearLayout.VERTICAL);
        inspectorSheet.setPadding(Math.round(16 * d), Math.round(14 * d), Math.round(16 * d), Math.round(14 * d));
        if (theme.isIosGlass()) {
            int gBg = theme.isDark ? 0xEE1C1C1E : 0xF5FFFFFF;
            inspectorSheet.setBackground(HerMaxShapes.iosGlassCorners(gBg, theme.strokeSubtle, theme.isDark, d,
                    24 * d, 24 * d, 24 * d, 24 * d));
        } else if (theme.isMinimal()) {
            inspectorSheet.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, 14 * d));
        } else {
            inspectorSheet.setBackground(HerMaxShapes.squircleCard(
                    theme.surfaceCard, theme.isDark ? 0x26FFFFFF : 0x22000000, Math.round(24 * d)));
        }
        inspectorSheet.setElevation(Math.round(12 * d));
        inspectorSheet.setVisibility(View.GONE);

        final TextView barCountTv = new TextView(act);

        final Runnable updateInspector = new Runnable() {
            @Override
            public void run() {
                inspectorSheet.removeAllViews();
                View picked = selectedRef[0];
                if (picked == null) {
                    overlay.highlightView(null);
                    inspectorSheet.setVisibility(View.GONE);
                    return;
                }
                overlay.highlightView(picked);
                inspectorSheet.setVisibility(View.VISIBLE);

                String desc = buildReadableViewLabel(picked);
                String key = buildViewRuleKey(picked);

                TextView tTv = new TextView(act);
                tTv.setText(desc);
                tTv.setTextSize(15.5f);
                tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tTv.setTextColor(theme.textPrimary);
                inspectorSheet.addView(tTv);

                TextView subTv = new TextView(act);
                subTv.setText(HerLang.tr("Ключ: ", "Key: ") + key + " (" + picked.getWidth() + "x" + picked.getHeight() + ")");
                subTv.setTextSize(12f);
                subTv.setTextColor(theme.textSecondary);
                subTv.setPadding(0, Math.round(3 * d), 0, Math.round(8 * d));
                inspectorSheet.addView(subTv);

                // Visual Editor v2: Hierarchy Breadcrumb Chips (up to 4 parent levels)
                List<View> chain = new ArrayList<>();
                View curAnchor = rootPickedRef[0] != null ? rootPickedRef[0] : picked;
                View walk = curAnchor;
                while (walk != null && chain.size() < 4) {
                    if (walk == frame || walk.getId() == android.R.id.content) break;
                    if (chain.isEmpty() || walk.getHeight() < frame.getHeight() * 0.72f) {
                        chain.add(walk);
                    } else {
                        break;
                    }
                    walk = walk.getParent() instanceof View ? (View) walk.getParent() : null;
                }
                if (chain.size() > 1) {
                    HorizontalScrollView crumbScroll = new HorizontalScrollView(act);
                    crumbScroll.setHorizontalScrollBarEnabled(false);
                    LinearLayout crumbRow = new LinearLayout(act);
                    crumbRow.setOrientation(LinearLayout.HORIZONTAL);
                    crumbRow.setPadding(0, 0, 0, Math.round(10 * d));
                    for (int ci = 0; ci < chain.size(); ci++) {
                        final View node = chain.get(ci);
                        boolean active = (node == picked);
                        String cName = ci == 0
                                ? HerLang.tr("Элемент", "Element")
                                : (ci == 1 ? HerLang.tr("Контейнер", "Container") : (HerLang.tr("Блок ", "Block ") + (ci + 1)));
                        TextView chip = new TextView(act);
                        chip.setText(cName);
                        chip.setTextSize(11.5f);
                        chip.setSingleLine(true);
                        chip.setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                        chip.setTextColor(active ? theme.onPrimaryAccent : theme.textSecondary);
                        chip.setBackground(HerMaxShapes.rippleSquircle(
                                active ? theme.primaryAccent : theme.surfaceElevated,
                                theme.primaryContainer, 0, Math.round(12 * d)));
                        chip.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
                        chip.setOnClickListener(cv -> {
                            selectedRef[0] = node;
                            run();
                        });
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        clp.rightMargin = Math.round(6 * d);
                        crumbRow.addView(chip, clp);
                    }
                    crumbScroll.addView(crumbRow);
                    inspectorSheet.addView(crumbScroll);
                }

                // Visual Editor v3: Live Opacity, Scale & Position Sliders!
                ViewRule existingRule = findRuleByKey(key);
                final int[] curAlpha = {existingRule != null ? existingRule.alphaPct : Math.round(picked.getAlpha() * 100f)};
                final int[] curScale = {existingRule != null ? existingRule.scalePct : Math.round(picked.getScaleX() * 100f)};
                final int[] curTx = {existingRule != null ? existingRule.txDp : Math.round(picked.getTranslationX() / d)};
                final int[] curTy = {existingRule != null ? existingRule.tyDp : Math.round(picked.getTranslationY() / d)};

                addEditorSlider(act, inspectorSheet, theme, HerLang.tr("Прозрачность", "Opacity"), curAlpha[0] + "%",
                        10, 100, curAlpha[0], 100, (val, lbl) -> {
                            curAlpha[0] = val;
                            lbl.setText(val + "%");
                            picked.setAlpha(val / 100f);
                        });
                addEditorSlider(act, inspectorSheet, theme, HerLang.tr("Масштаб", "Scale"), curScale[0] + "%",
                        50, 150, curScale[0], 100, (val, lbl) -> {
                            curScale[0] = val;
                            lbl.setText(val + "%");
                            float sc = val / 100f;
                            picked.setScaleX(sc);
                            picked.setScaleY(sc);
                            overlay.highlightView(picked);
                        });
                addEditorSlider(act, inspectorSheet, theme, HerLang.tr("Сдвиг X", "Offset X"), curTx[0] + " dp",
                        -100, 100, curTx[0], 0, (val, lbl) -> {
                            curTx[0] = val;
                            lbl.setText(val + " dp");
                            picked.setTranslationX(val * d);
                            overlay.highlightView(picked);
                        });
                addEditorSlider(act, inspectorSheet, theme, HerLang.tr("Сдвиг Y", "Offset Y"), curTy[0] + " dp",
                        -100, 100, curTy[0], 0, (val, lbl) -> {
                            curTy[0] = val;
                            lbl.setText(val + " dp");
                            picked.setTranslationY(val * d);
                            overlay.highlightView(picked);
                        });

                LinearLayout rowBtns = new LinearLayout(act);
                rowBtns.setOrientation(LinearLayout.HORIZONTAL);
                rowBtns.setGravity(Gravity.CENTER_VERTICAL);
                rowBtns.setPadding(0, Math.round(6 * d), 0, 0);

                TextView saveStyleBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сохранить вид", "Save look"), 0, v -> {
                    pushEditorUndo();
                    HerTokConfig.upsertViewRule(key, desc, false, curAlpha[0], curScale[0], curTx[0], curTy[0]);
                    selectedRef[0] = null;
                    rootPickedRef[0] = null;
                    run();
                    barCountTv.setText(HerLang.tr("Правок: ", "Rules: ") + countHiddenRules() + HerLang.tr(" · Стиль сохранён", " · Style saved"));
                    Toast.makeText(act, HerLang.tr("Стиль элемента сохранён", "Element style saved"), Toast.LENGTH_SHORT).show();
                });
                LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
                sslp.rightMargin = Math.round(6 * d);
                rowBtns.addView(saveStyleBtn, sslp);

                TextView resetSel = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сброс", "Reset"), 2, v -> {
                    pushEditorUndo();
                    HerTokConfig.removeHiddenViewRule(key);
                    picked.setVisibility(View.VISIBLE);
                    picked.setAlpha(1f);
                    picked.setScaleX(1f);
                    picked.setScaleY(1f);
                    picked.setTranslationX(0f);
                    picked.setTranslationY(0f);
                    selectedRef[0] = null;
                    rootPickedRef[0] = null;
                    run();
                    barCountTv.setText(HerLang.tr("Правок: ", "Rules: ") + countHiddenRules() + HerLang.tr(" · Элемент сброшен", " · Element reset"));
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
                clp.rightMargin = Math.round(6 * d);
                rowBtns.addView(resetSel, clp);

                TextView hideBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Скрыть", "Hide"), 1, v -> {
                    pushEditorUndo();
                    HerTokConfig.upsertViewRule(key, desc, true, curAlpha[0], curScale[0], curTx[0], curTy[0]);
                    if (sShowHiddenOverlay) {
                        picked.setVisibility(View.INVISIBLE);
                        sRevealedHiddenViews.add(picked);
                        refreshHiddenMarkers(frame, overlay);
                    } else {
                        picked.setVisibility(View.GONE);
                    }
                    selectedRef[0] = null;
                    rootPickedRef[0] = null;
                    run();
                    barCountTv.setText(HerLang.tr("Правок: ", "Rules: ") + countHiddenRules() + HerLang.tr(" · Нажми на любой объект экрана", " · Tap any object on screen"));
                    Toast.makeText(act, HerLang.tr("Элемент скрыт", "Element hidden"), Toast.LENGTH_SHORT).show();
                });
                rowBtns.addView(hideBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f));
                inspectorSheet.addView(rowBtns);
            }
        };

        overlay.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                HiddenMarker hm = overlay.hitHiddenMarker(ev.getRawX(), ev.getRawY());
                if (hm != null) {
                    HerMotion.hapticTick(v);
                    HerTokConfig.removeHiddenViewRule(hm.key);
                    hm.view.setVisibility(View.VISIBLE);
                    sRevealedHiddenViews.remove(hm.view);
                    refreshHiddenMarkers(frame, overlay);
                    barCountTv.setText(HerLang.tr("Скрыто: ", "Hidden: ") + countHiddenRules() + HerLang.tr(" · Восстановлено: ", " · Restored: ") + hm.label);
                    Toast.makeText(act, HerLang.tr("Возвращено: ", "Restored: ") + hm.label, Toast.LENGTH_SHORT).show();
                    return true;
                }
                View picked = pickInteractiveTarget(frame, Math.round(ev.getRawX()), Math.round(ev.getRawY()));
                if (picked != null) {
                    HerMotion.hapticTick(v);
                    rootPickedRef[0] = picked;
                    selectedRef[0] = picked;
                    updateInspector.run();
                } else {
                    rootPickedRef[0] = null;
                    selectedRef[0] = null;
                    updateInspector.run();
                    Toast.makeText(act, HerLang.tr("В этой точке нет кнопки или блока", "No button or block at this point"), Toast.LENGTH_SHORT).show();
                }
            }
            return true;
        });

        frame.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Top Floating Material You Bar
        LinearLayout topBar = new LinearLayout(act);
        topBar.setId(TAG_EDIT_BAR);
        topBar.setOrientation(LinearLayout.VERTICAL);

        LinearLayout barCard = new LinearLayout(act);
        barCard.setOrientation(LinearLayout.VERTICAL);
        barCard.setPadding(Math.round(14 * d), Math.round(10 * d), Math.round(10 * d), Math.round(10 * d));
        if (theme.isIosGlass()) {
            int gBg = theme.isDark ? 0xEE1C1C1E : 0xF5FFFFFF;
            barCard.setBackground(HerMaxShapes.iosGlassCorners(gBg, theme.strokeSubtle, theme.isDark, d,
                    22 * d, 22 * d, 22 * d, 22 * d));
        } else if (theme.isMinimal()) {
            barCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.strokeSubtle, 12 * d));
        } else {
            barCard.setBackground(HerMaxShapes.squircleCard(
                    theme.surfaceCard, theme.isDark ? 0x26FFFFFF : 0x20000000, Math.round(22 * d)));
        }
        barCard.setElevation(Math.round(10 * d));

        LinearLayout ctrlRow = new LinearLayout(act);
        ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctrlRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout emblem = new FrameLayout(act);
        ImageView eIco = new ImageView(act);
        if (theme.isMinimal()) {
            eIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_EDIT, theme.primaryAccent, false));
            emblem.addView(eIco, new FrameLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d), Gravity.CENTER));
            ctrlRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(24 * d), Math.round(24 * d)));
        } else if (theme.isIosGlass()) {
            emblem.setBackground(HerMaxShapes.iosTileDrawable(theme.primaryAccent));
            eIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_EDIT, 0xFFFFFFFF, true));
            emblem.addView(eIco, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
            ctrlRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(30 * d), Math.round(30 * d)));
        } else {
            emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.primaryContainer, 0, true));
            eIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(
                    HerMaxShapes.GlyphDrawable.ICON_EDIT, theme.primaryAccent, true));
            emblem.addView(eIco, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
            ctrlRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d)));
        }

        LinearLayout txtCol = new LinearLayout(act);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Math.round(10 * d);
        tlp.rightMargin = Math.round(6 * d);

        TextView titleTv = new TextView(act);
        titleTv.setText(HerLang.tr("Редактор экрана v3", "Visual UI Editor v3"));
        titleTv.setTextSize(14f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(theme.textPrimary);
        txtCol.addView(titleTv);

        barCountTv.setText(HerLang.tr("Правок: ", "Rules: ") + countHiddenRules() + HerLang.tr(" · Нажми на любой объект экрана", " · Tap any object on screen"));
        barCountTv.setTextSize(11f);
        barCountTv.setTextColor(theme.textSecondary);
        barCountTv.setSingleLine(true);
        barCountTv.setEllipsize(TextUtils.TruncateAt.END);
        txtCol.addView(barCountTv);
        ctrlRow.addView(txtCol, tlp);

        TextView undoBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Отмена", "Undo"), 2, v -> {
            if (performEditorUndo()) {
                applyHiddenViews(act, true);
                barCountTv.setText(HerLang.tr("Отменено · Правок: ", "Undone · Rules: ") + countHiddenRules());
                if (sShowHiddenOverlay) refreshHiddenMarkers(frame, overlay);
            } else {
                Toast.makeText(act, HerLang.tr("Нечего отменять", "Nothing to undo"), Toast.LENGTH_SHORT).show();
            }
        });
        undoBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        undoBtn.setTextSize(13f);
        LinearLayout.LayoutParams ublp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ublp.rightMargin = Math.round(5 * d);
        ctrlRow.addView(undoBtn, ublp);

        TextView doneBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Готово", "Done"), 1, v -> {
            sEditMode = false;
            unmountEditModeOverlay(act);
            Toast.makeText(act, HerLang.tr("Редактор завершён", "Editor closed"), Toast.LENGTH_SHORT).show();
        });
        doneBtn.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
        doneBtn.setTextSize(12f);
        ctrlRow.addView(doneBtn);
        barCard.addView(ctrlRow);

        // Quick v2 Toolbar Row: Highlight Hidden | Clean Presets | Hidden List
        LinearLayout toolsRow = new LinearLayout(act);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setPadding(0, Math.round(8 * d), 0, 0);

        final TextView revealBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Показать скрытые", "Show hidden"), 0, null);
        revealBtn.setTextSize(11.5f);
        revealBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        revealBtn.setOnClickListener(v -> {
            sShowHiddenOverlay = !sShowHiddenOverlay;
            if (sShowHiddenOverlay) {
                revealHiddenForOverlay(frame, overlay);
                revealBtn.setText(HerLang.tr("Скрыть рамки", "Hide outlines"));
                Toast.makeText(act, HerLang.tr("Нажми на красную рамку, чтобы вернуть кнопку", "Tap a red outline to restore that view"), Toast.LENGTH_SHORT).show();
            } else {
                restoreRevealedToGone(overlay);
                revealBtn.setText(HerLang.tr("Показать скрытые", "Show hidden"));
            }
        });
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rblp.rightMargin = Math.round(6 * d);
        toolsRow.addView(revealBtn, rblp);

        TextView presetBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Пресеты", "Presets"), 0, v ->
                showCleanlinessPresetsSheet(act, theme, () -> {
                    barCountTv.setText(HerLang.tr("Скрыто: ", "Hidden: ") + countHiddenRules() + HerLang.tr(" · Обновлено", " · Updated"));
                    if (sShowHiddenOverlay) refreshHiddenMarkers(frame, overlay);
                }));
        presetBtn.setTextSize(11.5f);
        presetBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.rightMargin = Math.round(6 * d);
        toolsRow.addView(presetBtn, prlp);

        TextView listBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Список", "List"), 2, v -> showHiddenListSheet(act, theme, () -> {
            barCountTv.setText(HerLang.tr("Скрыто: ", "Hidden: ") + countHiddenRules() + HerLang.tr(" · Нажми на любой объект экрана", " · Tap any object on screen"));
            if (sShowHiddenOverlay) refreshHiddenMarkers(frame, overlay);
        }));
        listBtn.setTextSize(11.5f);
        listBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        toolsRow.addView(listBtn);
        barCard.addView(toolsRow);

        topBar.addView(barCard);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        bLp.leftMargin = Math.round(12 * d);
        bLp.rightMargin = Math.round(12 * d);
        bLp.topMargin = resolveStatusBarHeight(act) + Math.round(8 * d);
        frame.addView(topBar, bLp);

        FrameLayout.LayoutParams iLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        iLp.leftMargin = Math.round(12 * d);
        iLp.rightMargin = Math.round(12 * d);
        iLp.bottomMargin = Math.round(20 * d);
        inspectorSheet.setTag(TAG_EDIT_BAR);
        frame.addView(inspectorSheet, iLp);
    }

    public static void showCleanlinessPresetsSheet(Activity act, HerTokTheme theme, Runnable onChanged) {
        if (act == null || act.isFinishing()) return;
        String[] titles = {
            HerLang.tr("Чистая лента (без рекламы и LIVE)", "Clean Feed (no ads & LIVE)"),
            HerLang.tr("Режим кино (Zen + чистый док)", "Cinema Mode (Zen + clean dock)"),
            HerLang.tr("Сбросить все скрытые элементы", "Reset all hidden elements")
        };
        String[] subs = {
            HerLang.tr("Включает AdBlock, скрывает LIVE-эфиры и пуш-окна", "Enables AdBlock, hides LIVE streams & push prompts"),
            HerLang.tr("Прячет правые кнопки, подписи дока и слепящий HDR", "Hides right-rail icons, dock labels & bright HDR"),
            HerLang.trFmt("Удаляет все правила скрытия (%d шт.)", "Removes all hidden UI rules (%d)", countHiddenRules())
        };
        HerMaxSheet.showBottomListSheet(act, theme,
                HerLang.tr("Пресеты чистоты UI", "UI Cleanliness Presets"),
                HerLang.tr("Быстрая настройка интерфейса в 1 нажатие", "One-tap interface declutter"),
                null, titles, subs, -1, idx -> {
                    if (idx == 0) {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_LIVE, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BLOCK_PUSH_NAG, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_ANTI_REPEAT, true);
                        Toast.makeText(act, HerLang.tr("Применена «Чистая лента»", "Clean Feed preset applied"), Toast.LENGTH_SHORT).show();
                    } else if (idx == 1) {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_ZEN_FEED, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_LABELS, false);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DISABLE_HDR, true);
                        Toast.makeText(act, HerLang.tr("Включён «Режим кино (Zen)»", "Cinema Mode (Zen) enabled"), Toast.LENGTH_SHORT).show();
                    } else {
                        HerTokConfig.setString(HerTokConfig.KEY_HIDDEN_VIEWS, "[]");
                        restoreRevealedToGone(null);
                        Toast.makeText(act, HerLang.tr("Все скрытия сброшены", "All hidden rules cleared"), Toast.LENGTH_SHORT).show();
                    }
                    if (onChanged != null) onChanged.run();
                });
    }

    private static void revealHiddenForOverlay(FrameLayout frame, SelectionOverlayView overlay) {
        sRevealedHiddenViews.clear();
        List<String[]> rules = parseRules();
        if (rules.isEmpty()) {
            overlay.setHiddenMarkers(null);
            return;
        }
        Set<String> keys = new HashSet<>();
        for (String[] r : rules) keys.add(r[0]);
        List<HiddenMarker> found = new ArrayList<>();
        scanHiddenRecursive(frame, keys, found, 0);
        for (HiddenMarker m : found) {
            if (m.view.getVisibility() == View.GONE) {
                m.view.setVisibility(View.INVISIBLE);
                sRevealedHiddenViews.add(m.view);
            }
        }
        frame.post(() -> refreshHiddenMarkers(frame, overlay));
    }

    private static void refreshHiddenMarkers(FrameLayout frame, SelectionOverlayView overlay) {
        if (!sShowHiddenOverlay) return;
        List<String[]> rules = parseRules();
        Set<String> keys = new HashSet<>();
        for (String[] r : rules) keys.add(r[0]);
        List<HiddenMarker> found = new ArrayList<>();
        scanHiddenRecursive(frame, keys, found, 0);
        overlay.setHiddenMarkers(found);
    }

    private static void restoreRevealedToGone(SelectionOverlayView overlay) {
        for (View v : sRevealedHiddenViews) {
            try {
                v.setVisibility(View.GONE);
            } catch (Throwable t) {
                HerLog.w("HerFeedGestures", "restoreRevealedToGone failed", t);
            }
        }
        sRevealedHiddenViews.clear();
        if (overlay != null) overlay.setHiddenMarkers(null);
    }

    private static void scanHiddenRecursive(ViewGroup vg, Set<String> keys, List<HiddenMarker> out, int depth) {
        if (vg == null || depth > 20 || keys.isEmpty()) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            int id = c.getId();
            if (id == TAG_EDIT_BAR || id == TAG_EDIT_SHIELD || id == TAG_HUD_PILL || id == TAG_TOOL_FAB || id == TAG_POCKET_PILL) continue;
            String k = buildViewRuleKey(c);
            if (keys.contains(k) && (c.getVisibility() != View.VISIBLE || sRevealedHiddenViews.contains(c))) {
                out.add(new HiddenMarker(c, k, buildReadableViewLabel(c)));
                continue;
            }
            if (c instanceof ViewGroup) {
                scanHiddenRecursive((ViewGroup) c, keys, out, depth + 1);
            }
        }
    }

    private static void showHiddenListSheet(final Activity act, final HerTokTheme theme, final Runnable onChanged) {
        final List<String[]> items = parseRules();
        if (items.isEmpty()) {
            HerMaxSheet.showMessageDialog(act, theme, HerLang.tr("Скрытые элементы", "Hidden elements"),
                    HerLang.tr("Список пуст. Нажми на любую кнопку или блок на экране TikTok, чтобы настроить или скрыть его.",
                            "List is empty. Tap any button or block on TikTok screen to customize or hide it."),
                    HerLang.tr("Понятно", "Got it"), null, null, null);
            return;
        }
        float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Правила редактора (", "Editor rules (") + items.size() + ")",
                HerLang.tr("Нажми на правило, чтобы полностью восстановить элемент", "Tap a rule to fully restore the element"));

        ScrollView sv = new ScrollView(act);
        sv.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        for (int i = 0; i < items.size(); i++) {
            final String key = items.get(i)[0];
            final String label = items.get(i)[1];
            ViewRule rule = findRuleByKey(key);
            StringBuilder sub = new StringBuilder();
            if (rule != null && !rule.hide) {
                sub.append(HerLang.tr("Вид: α=", "Look: α=")).append(rule.alphaPct)
                        .append(HerLang.tr("% · M=", "% · S="))
                        .append(rule.scalePct).append("% · Δ=(")
                        .append(rule.txDp).append(",").append(rule.tyDp).append(")");
            } else {
                sub.append(HerLang.tr("Скрыто полностью · Нажми, чтобы вернуть", "Completely hidden · Tap to restore"));
            }
            sub.append(" · ").append(key);

            View row = HerMaxSheet.buildActionRow(act, theme,
                    rule != null && !rule.hide
                            ? HerMaxShapes.GlyphDrawable.ICON_TUNE
                            : HerMaxShapes.GlyphDrawable.ICON_EYE,
                    theme.categoryBg[5], theme.categoryFg[5],
                    label, sub.toString(),
                    () -> {
                        dlg.dismiss();
                        pushEditorUndo();
                        HerTokConfig.removeHiddenViewRule(key);
                        HerMaxSheet.showFloatingBanner(act, HerLang.tr("Элемент восстановлен", "Element restored"), label,
                                HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
                        if (onChanged != null) onChanged.run();
                    });
            int pos = items.size() == 1
                    ? HerMaxShapes.POS_SINGLE
                    : (i == 0 ? HerMaxShapes.POS_TOP : (i == items.size() - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
            if (theme.isIosGlass() || theme.isMinimal()) {
                row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, theme.isMinimal() ? 44f : 54f));
            }
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
            list.addView(row, rlp);
        }

        sv.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.48f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (items.size() > 6) svLp.height = maxH;
        svLp.bottomMargin = Math.round(10 * d);
        sheet.addView(sv, svLp);

        LinearLayout btns = new LinearLayout(act);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        TextView resetAll = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Сбросить всё", "Reset all"), 0, v -> {
            dlg.dismiss();
            pushEditorUndo();
            HerTokConfig.setString(HerTokConfig.KEY_HIDDEN_VIEWS, "[]");
            restoreRevealedToGone(null);
            HerMaxSheet.showFloatingBanner(act,
                    HerLang.tr("Все правила сброшены", "All rules cleared"),
                    HerLang.tr("Элементы TikTok вернутся в исходный вид", "TikTok UI elements will return to default"),
                    HerMaxShapes.GlyphDrawable.ICON_CHECK, 100);
            if (onChanged != null) onChanged.run();
        });
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        rlp.rightMargin = Math.round(8 * d);
        btns.addView(resetAll, rlp);
        btns.addView(HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        sheet.addView(btns);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    public static void unmountEditModeOverlay(Activity act) {
        sShowHiddenOverlay = false;
        restoreRevealedToGone(null);
        if (act == null) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        for (int i = frame.getChildCount() - 1; i >= 0; i--) {
            View child = frame.getChildAt(i);
            int id = child.getId();
            if (id == TAG_EDIT_BAR || id == TAG_EDIT_SHIELD || Integer.valueOf(TAG_EDIT_BAR).equals(child.getTag())) {
                frame.removeViewAt(i);
            }
        }
    }

    private static View pickInteractiveTarget(View root, int rawX, int rawY) {
        View[] best = new View[1];
        int[] bestArea = new int[]{Integer.MAX_VALUE};
        scanHitViews(root, rawX, rawY, best, bestArea, 0);
        return best[0];
    }

    private static void scanHitViews(View v, int rx, int ry, View[] best, int[] bestArea, int depth) {
        if (v == null || depth > 24 || v.getVisibility() != View.VISIBLE) return;
        int id = v.getId();
        if (id == TAG_EDIT_BAR || id == TAG_EDIT_SHIELD || id == TAG_HUD_PILL || id == TAG_TOOL_FAB
                || Integer.valueOf(TAG_EDIT_BAR).equals(v.getTag())) {
            return;
        }
        if (v instanceof SurfaceView || v instanceof TextureView) return;

        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) return;
        if (rx < loc[0] || ry < loc[1] || rx >= loc[0] + w || ry >= loc[1] + h) return;

        String resName = resolveResEntryName(v);
        boolean hasStableId = !resName.isEmpty() || (v.getContentDescription() != null && v.getContentDescription().length() > 0);
        boolean candidate = (v.isClickable() || hasStableId || v instanceof TextView || v instanceof ImageView)
                && w < v.getRootView().getWidth() * 0.94f
                && h < v.getRootView().getHeight() * 0.45f;
        int area = w * h;
        // Slightly prefer interactive/clickable views over bare leaf labels
        int score = candidate ? (v.isClickable() ? area : area + 4000) : Integer.MAX_VALUE;
        if (candidate && area >= 220 && score < bestArea[0]) {
            best[0] = v;
            bestArea[0] = score;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                scanHitViews(g.getChildAt(i), rx, ry, best, bestArea, depth + 1);
            }
        }
    }

    private static String buildViewRuleKey(View v) {
        String rn = resolveResEntryName(v);
        if (!rn.isEmpty()) return "id:" + rn;
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0 && cd.length() <= 36) {
            return "cd:" + cd;
        }
        // Structural ancestor path avoids hiding unrelated icons of the same dimensions
        String anc = findNearestResAncestor(v);
        int idx = v.getParent() instanceof ViewGroup ? ((ViewGroup) v.getParent()).indexOfChild(v) : 0;
        return "path:" + anc + "/" + v.getClass().getSimpleName() + "[" + idx + "]";
    }

    private static String findNearestResAncestor(View v) {
        Object cur = v.getParent();
        int steps = 0;
        while (cur instanceof View && steps < 6) {
            String rn = resolveResEntryName((View) cur);
            if (!rn.isEmpty()) return rn;
            cur = ((View) cur).getParent();
            steps++;
        }
        return "root";
    }

    private static String buildReadableViewLabel(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) {
                String s = t.toString().trim();
                return HerLang.tr("Текст «", "Text \"") + (s.length() > 28 ? s.substring(0, 28) + "…" : s) + HerLang.tr("»", "\"");
            }
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) return cd.toString();
        String rn = resolveResEntryName(v);
        return rn.isEmpty() ? v.getClass().getSimpleName() : (HerLang.tr("Элемент ", "Element ") + rn);
    }

    private static String resolveResEntryName(View v) {
        int id = v.getId();
        if (id == View.NO_ID || id <= 0) return "";
        synchronized (RES_NAME_CACHE) {
            int idx = RES_NAME_CACHE.indexOfKey(id);
            if (idx >= 0) return RES_NAME_CACHE.valueAt(idx);
        }
        String name = "";
        try {
            name = v.getResources().getResourceEntryName(id);
            if (name == null) name = "";
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "resolve res name failed", t);
        }
        synchronized (RES_NAME_CACHE) {
            if (RES_NAME_CACHE.size() >= 512) RES_NAME_CACHE.clear();
            RES_NAME_CACHE.put(id, name);
        }
        return name;
    }

    private static final Deque<String> EDITOR_UNDO_STACK = new ArrayDeque<>();

    private static void pushEditorUndo() {
        String cur = HerTokConfig.getHiddenViewsJson();
        if (EDITOR_UNDO_STACK.size() >= 20) EDITOR_UNDO_STACK.removeLast();
        EDITOR_UNDO_STACK.push(cur == null ? "[]" : cur);
    }

    private static boolean performEditorUndo() {
        if (EDITOR_UNDO_STACK.isEmpty()) return false;
        HerTokConfig.setString(HerTokConfig.KEY_HIDDEN_VIEWS, EDITOR_UNDO_STACK.pop());
        return true;
    }

    private interface SliderChangeListener {
        void onChanged(int value, TextView valLabel);
    }

    private static void addEditorSlider(
            Activity act, LinearLayout parent, HerTokTheme theme,
            String label, String initialText, int min, int max, int cur, final int resetVal,
            final SliderChangeListener listener) {
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(2 * d), 0, Math.round(2 * d));

        TextView nameTv = new TextView(act);
        nameTv.setText(label);
        nameTv.setTextSize(11.5f);
        nameTv.setTextColor(theme.textSecondary);
        row.addView(nameTv, new LinearLayout.LayoutParams(Math.round(86 * d), ViewGroup.LayoutParams.WRAP_CONTENT));

        final HerMaxShapes.ExpressiveSlider slider = new HerMaxShapes.ExpressiveSlider(act, theme, min, max, cur);
        row.addView(slider, new LinearLayout.LayoutParams(0, Math.round(32 * d), 1f));

        final TextView valTv = new TextView(act);
        valTv.setText(initialText);
        valTv.setTextSize(11.5f);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        valTv.setTextColor(theme.primaryAccent);
        valTv.setGravity(Gravity.END);
        valTv.setOnClickListener(v -> {
            HerMotion.hapticTick(v);
            slider.setValue(resetVal);
            if (listener != null) listener.onChanged(resetVal, valTv);
        });
        row.addView(valTv, new LinearLayout.LayoutParams(Math.round(52 * d), ViewGroup.LayoutParams.WRAP_CONTENT));

        slider.setOnValueChange(v -> {
            if (listener != null) listener.onChanged(v, valTv);
        });
        parent.addView(row);
    }

    private static final class ViewRule {
        final String key;
        final String label;
        final boolean hide;
        final int alphaPct;
        final int scalePct;
        final int txDp;
        final int tyDp;

        ViewRule(String key, String label, boolean hide, int alphaPct, int scalePct, int txDp, int tyDp) {
            this.key = key;
            this.label = label;
            this.hide = hide;
            this.alphaPct = alphaPct;
            this.scalePct = scalePct;
            this.txDp = txDp;
            this.tyDp = tyDp;
        }
    }

    private static Map<String, ViewRule> parseRuleMap() {
        Map<String, ViewRule> map = new HashMap<>();
        try {
            String raw = HerTokConfig.getHiddenViewsJson();
            if (raw == null || raw.length() <= 2) return map;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String k = o.optString("k", "");
                if (k.isEmpty()) continue;
                map.put(k, new ViewRule(
                        k,
                        o.optString("l", k),
                        o.optBoolean("hide", true),
                        o.optInt("a", 100),
                        o.optInt("s", 100),
                        o.optInt("tx", 0),
                        o.optInt("ty", 0)));
            }
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "parseRuleMap failed", t);
        }
        return map;
    }

    private static ViewRule findRuleByKey(String key) {
        return parseRuleMap().get(key);
    }

    private static int countHiddenRules() {
        return parseRules().size();
    }

    private static List<String[]> parseRules() {
        List<String[]> out = new ArrayList<>();
        try {
            String raw = HerTokConfig.getHiddenViewsJson();
            if (raw == null || raw.length() <= 2) return out;
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                String k = o.optString("k", "");
                String l = o.optString("l", k);
                if (!k.isEmpty()) out.add(new String[]{k, l});
            }
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "parseRules failed", t);
        }
        return out;
    }

    private static void ensureScrollHiddenObserver(Activity act) {
        Window w = act.getWindow();
        if (w == null) return;
        View decor = w.getDecorView();
        if (decor.getTag(TAG_SCROLL_HOOKED) != null) return;
        decor.setTag(TAG_SCROLL_HOOKED, Boolean.TRUE);
        decor.getViewTreeObserver().addOnScrollChangedListener(new ViewTreeObserver.OnScrollChangedListener() {
            @Override
            public void onScrollChanged() {
                if (!getHiddenKeys().isEmpty()) {
                    scheduleApplyHidden(act, 140L);
                }
            }
        });
    }

    public static void applyHiddenViews(Activity act, boolean forceNow) {
        if (act == null || act.isFinishing() || (sEditMode && sShowHiddenOverlay)) return;
        if (!sEditMode && HerGlassEngine.isLiveActivityName(act.getClass().getName())) return;
        Map<String, ViewRule> rules = parseRuleMap();
        if (rules.isEmpty()) return;
        long now = SystemClock.uptimeMillis();
        if (!forceNow && now - sLastApplyHiddenMs < 550L) return;
        sLastApplyHiddenMs = now;
        float d = act.getResources().getDisplayMetrics().density;
        try {
            View root = act.findViewById(android.R.id.content);
            if (root instanceof ViewGroup) {
                applyRulesRecursive((ViewGroup) root, rules, d, 0);
            }
        } catch (Throwable t) {
            HerLog.w("HerFeedGestures", "applyHiddenViews failed", t);
        }
    }

    private static void applyRulesRecursive(ViewGroup vg, Map<String, ViewRule> rules, float d, int depth) {
        if (vg == null || depth > 20) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            int id = c.getId();
            if (id == TAG_EDIT_BAR || id == TAG_EDIT_SHIELD || id == TAG_HUD_PILL || id == TAG_TOOL_FAB) continue;
            ViewRule rule = rules.get(buildViewRuleKey(c));
            if (rule != null) {
                if (rule.hide) {
                    if (c.getVisibility() != View.GONE) c.setVisibility(View.GONE);
                    continue;
                } else {
                    c.setAlpha(rule.alphaPct / 100f);
                    float sc = rule.scalePct / 100f;
                    c.setScaleX(sc);
                    c.setScaleY(sc);
                    c.setTranslationX(rule.txDp * d);
                    c.setTranslationY(rule.tyDp * d);
                }
            }
            if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                applyRulesRecursive((ViewGroup) c, rules, d, depth + 1);
            }
        }
    }

    private static int resolveStatusBarHeight(Activity act) {
        int resId = act.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return resId > 0 ? act.getResources().getDimensionPixelSize(resId) : 48;
    }

    private static final class WindowCallbackProxy implements Window.Callback {
        private final Activity act;
        private final Window.Callback base;
        private float lastTouchY = -1f;
        private long lastTouchMs = 0L;

        WindowCallbackProxy(Activity act, Window.Callback base) {
            this.act = act;
            this.base = base;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (event != null) {
                int actMask = event.getActionMasked();
                if (actMask == MotionEvent.ACTION_DOWN) {
                    lastTouchY = event.getRawY();
                    lastTouchMs = event.getEventTime();
                    HerGlassEngine.onFeedTouchActivity(actMask);
                } else if (actMask == MotionEvent.ACTION_MOVE && lastTouchY >= 0f) {
                    float dy = event.getRawY() - lastTouchY;
                    long dt = Math.max(1L, event.getEventTime() - lastTouchMs);
                    lastTouchY = event.getRawY();
                    lastTouchMs = event.getEventTime();
                    if (Math.abs(dy) > 2.5f) {
                        float d = act.getResources().getDisplayMetrics().density;
                        HerGlassEngine.onFeedScrollPulse(dy, d);
                        if (HerBuiltinModules.isMotionBlurEnabled() && Math.abs(dy) / dt > 0.65f) {
                            View content = act.findViewById(android.R.id.content);
                            HerBuiltinModules.pulseFeedMotionBlur(content, Math.min(1f, Math.abs(dy) / (45f * d)));
                        }
                    }
                } else if (actMask == MotionEvent.ACTION_UP || actMask == MotionEvent.ACTION_CANCEL) {
                    lastTouchY = -1f;
                    HerGlassEngine.onFeedTouchActivity(actMask);
                    HerSeekBar.scheduleSettleClearance(act);
                }
            }
            if (handleEdgeTouch(act, event)) return true;
            return base.dispatchTouchEvent(event);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent event) { return base.dispatchKeyEvent(event); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent event) { return base.dispatchKeyShortcutEvent(event); }
        @Override public boolean dispatchTrackballEvent(MotionEvent event) { return base.dispatchTrackballEvent(event); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent event) { return base.dispatchGenericMotionEvent(event); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) { return base.dispatchPopulateAccessibilityEvent(event); }
        @Override public View onCreatePanelView(int featureId) { return base.onCreatePanelView(featureId); }
        @Override public boolean onCreatePanelMenu(int featureId, Menu menu) { return base.onCreatePanelMenu(featureId, menu); }
        @Override public boolean onPreparePanel(int featureId, View view, Menu menu) { return base.onPreparePanel(featureId, view, menu); }
        @Override public boolean onMenuOpened(int featureId, Menu menu) { return base.onMenuOpened(featureId, menu); }
        @Override public boolean onMenuItemSelected(int featureId, MenuItem item) { return base.onMenuItemSelected(featureId, item); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) { base.onWindowAttributesChanged(attrs); }
        @Override
        public void onContentChanged() {
            base.onContentChanged();
            if (sEditMode || !HerGlassEngine.isLiveActivityName(act.getClass().getName())) {
                scheduleApplyHidden(act, 140L);
            }
        }
        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            base.onWindowFocusChanged(hasFocus);
            HerGlassEngine.onHostWindowFocusChanged(act, hasFocus);
        }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int featureId, Menu menu) { base.onPanelClosed(featureId, menu); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent searchEvent) { return base.onSearchRequested(searchEvent); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) { return base.onWindowStartingActionMode(callback); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) { return base.onWindowStartingActionMode(callback, type); }
        @Override public void onActionModeStarted(ActionMode mode) { base.onActionModeStarted(mode); }
        @Override public void onActionModeFinished(ActionMode mode) { base.onActionModeFinished(mode); }
    }
}
