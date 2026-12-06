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
    private static volatile boolean sHiddenPostPending = false;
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
    private static final List<View> sRevealedHiddenViews = new ArrayList<>();

    private HerFeedGestures() {}

    public static void requestEditModeFromStudio(Activity studioActivity) {
        sEditMode = true;
        if (studioActivity != null) {
            Toast.makeText(studioActivity, "Режим редактора включён — нажми на нужный объект в TikTok", Toast.LENGTH_SHORT).show();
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

    public static void updateFloatingToolButton(Activity act, String clsName) {
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;

        View existing = frame.findViewById(TAG_TOOL_FAB);
        boolean allowScreen = clsName.contains("MainActivity") || clsName.contains("SplashActivity");
        if (!HerTokConfig.isFloatingTool() || !allowScreen) {
            if (existing != null) frame.removeView(existing);
            return;
        }
        if (existing != null) return;

        HerTokTheme theme = HerTokTheme.resolve(act);
        int sz = HerMaxShapes.rawDp(act, 38);
        FrameLayout fab = new FrameLayout(act);
        fab.setId(TAG_TOOL_FAB);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor((theme.surfaceElevated & 0x00FFFFFF) | 0xCC000000);
        bg.setStroke(2, (theme.primaryAccent & 0x00FFFFFF) | 0x99000000);
        fab.setBackground(bg);

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_BOLT, theme.primaryAccent));
        int p = HerMaxShapes.rawDp(act, 9);
        ico.setPadding(p, p, p, p);
        fab.addView(ico, new FrameLayout.LayoutParams(sz, sz));

        fab.setOnClickListener(v -> showVideoActionSheet(act));
        fab.setOnLongClickListener(v -> {
            act.startActivity(new Intent(act, HerTokStudioActivity.class));
            return true;
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz, Gravity.TOP | Gravity.END);
        // Safely below TikTok's top navigation bar + notch
        lp.topMargin = resolveStatusBarHeight(act) + HerMaxShapes.rawDp(act, 102);
        lp.rightMargin = HerMaxShapes.rawDp(act, 12);
        frame.addView(fab, lp);
    }

    // ---- Material You 3 Video Action Bottom Sheet ----

    public static void showVideoActionSheet(Activity act) {
        if (act == null || act.isFinishing()) return;
        HerTokDownloader.CapturedMedia media = HerTokDownloader.getLatest();
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, "Меню ролика HerTok",
                media != null && !media.handle.isEmpty() ? "@" + media.handle : "Инструменты текущего видео");

        // Quick playback speed pills (powered by fixed 48.0.3 LX/05F2.LIZ(F))
        HorizontalScrollView spdScroll = new HorizontalScrollView(act);
        spdScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout spdRow = new LinearLayout(act);
        spdRow.setOrientation(LinearLayout.HORIZONTAL);
        spdRow.setPadding(0, 0, 0, Math.round(10 * d));
        float[] speeds = {0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f};
        for (float sp : speeds) {
            String lbl = (sp == (int) sp) ? ((int) sp + "×") : (sp + "×");
            boolean isCur = Math.abs(HerTokConfig.getDefaultSpeed() - sp) < 0.05f;
            TextView chip = new TextView(act);
            chip.setText(lbl);
            chip.setTextSize(12.5f);
            chip.setTypeface(Typeface.create("sans-serif-medium", isCur ? Typeface.BOLD : Typeface.NORMAL));
            chip.setTextColor(isCur ? theme.onPrimaryContainer : theme.textSecondary);
            chip.setBackground(HerMaxShapes.ripplePill(
                    isCur ? theme.primaryContainer : theme.surfaceElevated, theme.ripple, 0, 0f));
            chip.setPadding(Math.round(14 * d), Math.round(7 * d), Math.round(14 * d), Math.round(7 * d));
            chip.setOnClickListener(v -> {
                HerMotion.hapticTick(v);
                HerSpeedControl.setCurrentSpeed(sp);
                Toast.makeText(act, "Скорость ролика: " + lbl, Toast.LENGTH_SHORT).show();
                dlg.dismiss();
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.rightMargin = Math.round(6 * d);
            spdRow.addView(chip, slp);
        }
        spdScroll.addView(spdRow);
        sheet.addView(spdScroll);

        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_DOWNLOAD, theme.categoryBg[0], theme.categoryFg[0],
                "Скачать · качество, звук, фото",
                media != null && (!media.videoTracks.isEmpty() || !media.photoUrls.isEmpty())
                        ? "@" + (media.handle.isEmpty() ? media.author : media.handle)
                                + (!media.videoTracks.isEmpty() ? " · " + media.videoTracks.get(0).label : "")
                        : "Выбор разрешения, MP3 или кадра",
                () -> {
                    dlg.dismiss();
                    HerTokDownloader.showDownloadChooserSheet(act);
                });

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_MUSIC, theme.categoryBg[1], theme.categoryFg[1],
                "Быстро скачать звук (MP3)",
                media != null && !media.audioUrls.isEmpty() ? "Чистый звук из текущего ролика" : "Звук не найден",
                () -> {
                    dlg.dismiss();
                    if (media == null || media.audioUrls.isEmpty()) {
                        Toast.makeText(act, "Аудиодорожка недоступна", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    HerTokDownloader.downloadMediaUrlsAsync(act, media.audioUrls, true, media.author + "_audio", null);
                });

        if (media != null && !media.title.isEmpty()) {
            final String caption = media.title;
            addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_COPY, theme.catBg(2), theme.catFg(2),
                    "Копировать описание и хештеги",
                    caption.length() > 46 ? caption.substring(0, 46) + "…" : caption,
                    () -> {
                        dlg.dismiss();
                        try {
                            ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("caption", caption));
                            Toast.makeText(act, "Описание скопировано", Toast.LENGTH_SHORT).show();
                        } catch (Throwable ignored) {
                        }
                    });
        }

        if (media != null && !media.photoUrls.isEmpty()) {
            addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_LAYERS, theme.catBg(2), theme.catFg(2),
                    "Скачать слайдшоу (" + media.photoUrls.size() + " шт.)",
                    "Сохранить оригиналы одним нажатием",
                    () -> {
                        dlg.dismiss();
                        HerTokDownloader.downloadAllPhotosAsync(act, media, null);
                    });
        }

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_EYE, theme.catBg(3), theme.catFg(3),
                "Чистый снимок кадра",
                "Сохранить кадр без кнопок в Pictures/HerTok",
                () -> {
                    dlg.dismiss();
                    HerTokDownloader.captureCleanFrameAsync(act, null);
                });

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_INFO, theme.catBg(4), theme.catFg(4),
                "X-Ray статистика ролика",
                "Разрешение, длительность, дата и регион",
                () -> {
                    dlg.dismiss();
                    showXRayDialog(act, media);
                });

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_LOCK, theme.catBg(6), theme.catFg(6),
                sPocketLock ? "Разблокировать касания" : "Карманный замок (без рук)",
                "Защищает экран от случайных касаний и свайпов при просмотре",
                () -> {
                    dlg.dismiss();
                    setPocketLock(act, !sPocketLock);
                });

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_EDIT, theme.catBg(5), theme.catFg(5),
                "Редактор экрана v3",
                "Скрытие, прозрачность, размер и смещение любого блока",
                () -> {
                    dlg.dismiss();
                    sEditMode = true;
                    mountEditModeOverlay(act);
                });

        addSheetRow(act, list, theme, HerMaxShapes.GlyphDrawable.ICON_TUNE, theme.catBg(0), theme.catFg(0),
                "Открыть Настройки HerTok",
                "Темы Material You, панель iPhone, огоньки и аватары",
                () -> {
                    dlg.dismiss();
                    act.startActivity(new Intent(act, HerTokStudioActivity.class));
                });

        sheet.addView(list);
        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, "Закрыть", 0, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(6 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    public static void showXRayDialog(Context ctx, HerTokDownloader.CapturedMedia media) {
        if (ctx == null) return;
        Activity act = ctx instanceof Activity ? (Activity) ctx : HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing()) return;

        StringBuilder sb = new StringBuilder();
        if (media == null) {
            sb.append("Данные о текущем видео ещё загружаются. Пролистай на ролик.");
        } else {
            sb.append("Автор: ").append(media.handle.isEmpty() ? media.author : ("@" + media.handle)).append("\n");
            sb.append("ID ролика: ").append(media.aid).append("\n");
            if (media.width > 0 && media.height > 0) {
                sb.append("Разрешение: ").append(media.width).append("x").append(media.height).append("\n");
            }
            if (media.durationSec > 0) {
                sb.append("Длительность: ").append(media.durationSec).append(" сек\n");
            }
            if (!media.photoUrls.isEmpty()) {
                sb.append("Фото-слайдшоу: ").append(media.photoUrls.size()).append(" шт.\n");
            }
            if (!media.regionIso.isEmpty()) {
                sb.append("Регион: ").append(HerTokConfig.flagEmoji(media.regionIso)).append("\n");
            }
            if (media.createdSec > 1000000000L) {
                String dateStr = new SimpleDateFormat("d MMMM yyyy · HH:mm:ss", Locale.getDefault())
                        .format(new Date(media.createdSec * 1000L));
                sb.append("Загружено: ").append(dateStr).append("\n");
            }
            if (media.likes > 0 || media.comments > 0) {
                sb.append("Лайков: ").append(media.likes).append(" · Комментов: ").append(media.comments).append("\n");
            }
            sb.append("Видео-поток: ").append(media.videoUrl.isEmpty() ? "нет" : "захвачен (без знака)").append("\n");
            sb.append("Аудио-поток: ").append(media.audioUrl.isEmpty() ? "нет" : "захвачен (MP3)").append("\n");
            if (!media.title.isEmpty()) {
                sb.append("\nОписание:\n").append(media.title);
            }
        }
        HerMaxSheet.showMessageDialog(act, HerTokTheme.resolve(act), "X-Ray статистика ролика", sb.toString().trim(), "Готово", null, null, null);
    }

    private static void addSheetRow(Activity act, LinearLayout parent, HerTokTheme theme,
            int iconType, int bgCol, int fgCol, String title, String sub, Runnable click) {
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout row = HerMaxSheet.buildActionRow(act, theme, iconType, bgCol, fgCol, title, sub, click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(7 * d);
        parent.addView(row, lp);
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

    public static void setPocketLock(Activity act, boolean locked) {
        sPocketLock = locked;
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        View existing = frame.findViewById(TAG_POCKET_PILL);
        if (!locked) {
            if (existing != null) frame.removeView(existing);
            Toast.makeText(act, "Экран разблокирован", Toast.LENGTH_SHORT).show();
            return;
        }
        if (existing != null) return;
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        LinearLayout pill = new LinearLayout(act);
        pill.setId(TAG_POCKET_PILL);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setPadding(Math.round(16 * d), Math.round(10 * d), Math.round(16 * d), Math.round(10 * d));
        pill.setBackground(HerMaxShapes.squircleCard((theme.surfaceCard & 0x00FFFFFF) | 0xE6000000, theme.primaryAccent, Math.round(24 * d)));
        pill.setElevation(Math.round(8 * d));

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_LOCK, theme.primaryAccent));
        pill.addView(ico, new LinearLayout.LayoutParams(Math.round(18 * d), Math.round(18 * d)));

        TextView tv = new TextView(act);
        tv.setText("Экран заблокирован · Держи для выхода");
        tv.setTextSize(12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setTextColor(theme.textPrimary);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Math.round(10 * d);
        pill.addView(tv, tlp);

        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        flp.bottomMargin = Math.round(86 * d);
        frame.addView(pill, flp);
        HerMotion.rise(pill);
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
            onPill = rx >= loc[0] - 18 && rx <= loc[0] + pill.getWidth() + 18
                    && ry >= loc[1] - 18 && ry <= loc[1] + pill.getHeight() + 18;
        }
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                sPocketHoldDownMs = onPill ? SystemClock.uptimeMillis() : 0L;
                if (pill != null && !onPill) {
                    final View fPill = pill;
                    fPill.animate().alpha(1f).scaleX(1.04f).scaleY(1.04f).setDuration(130).withEndAction(() ->
                            fPill.animate().scaleX(1f).scaleY(1f).setDuration(140).start()).start();
                }
                return true;
            case MotionEvent.ACTION_MOVE:
                if (onPill && sPocketHoldDownMs > 0L && (SystemClock.uptimeMillis() - sPocketHoldDownMs) >= 650L) {
                    sPocketHoldDownMs = 0L;
                    HerMotion.hapticTick(pill != null ? pill : root);
                    setPocketLock(act, false);
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (onPill && sPocketHoldDownMs > 0L && (SystemClock.uptimeMillis() - sPocketHoldDownMs) >= 650L) {
                    HerMotion.hapticTick(pill != null ? pill : root);
                    setPocketLock(act, false);
                }
                sPocketHoldDownMs = 0L;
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
        if (rx <= w * 0.28f) {
            delta = -sec;
        } else if (rx >= w * 0.72f) {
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
                    showHud(act, HerMaxShapes.GlyphDrawable.ICON_BRIGHTNESS, "Яркость", pct);
                } else {
                    AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                    if (am != null) {
                        int target = Math.max(0, Math.min(sMaxVol, Math.round(sStartVol + deltaPct * sMaxVol)));
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                        int pct = Math.round((target * 100f) / sMaxVol);
                        showHud(act, HerMaxShapes.GlyphDrawable.ICON_VOLUME, "Громкость", pct);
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
            pill.setPadding(Math.round(14 * d), Math.round(10 * d), Math.round(16 * d), Math.round(10 * d));
            pill.setBackground(HerMaxShapes.squircleCard((t.surfaceCard & 0x00FFFFFF) | 0xEA000000, t.strokeSubtle, Math.round(24 * d)));

            ImageView iv = new ImageView(act);
            iv.setTag("ico");
            pill.addView(iv, new LinearLayout.LayoutParams(Math.round(20 * d), Math.round(20 * d)));

            LinearLayout col = new LinearLayout(act);
            col.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Math.round(124 * d), ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = Math.round(10 * d);

            TextView tv = new TextView(act);
            tv.setTag("lbl");
            tv.setTextSize(12.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setTextColor(t.textPrimary);
            col.addView(tv);

            ProgressBar pb = new ProgressBar(act, null, android.R.attr.progressBarStyleHorizontal);
            pb.setTag("bar");
            pb.setMax(100);
            pb.getProgressDrawable().setColorFilter(t.primaryAccent, android.graphics.PorterDuff.Mode.SRC_IN);
            LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.round(5 * d));
            pblp.topMargin = Math.round(5 * d);
            col.addView(pb, pblp);

            pill.addView(col, clp);
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            frame.addView(pill, flp);
        }

        ImageView iv = pill.findViewWithTag("ico");
        if (iv != null) iv.setImageDrawable(new HerMaxShapes.GlyphDrawable(iconType, t.primaryAccent));
        TextView tv = pill.findViewWithTag("lbl");
        if (tv != null) tv.setText(title + " · " + pct + "%");
        ProgressBar pb = pill.findViewWithTag("bar");
        if (pb != null) {
            pb.setVisibility(View.VISIBLE);
            pb.setProgress(Math.max(0, Math.min(100, pct)));
        }
        pill.setVisibility(View.VISIBLE);
    }

    private static void showSeekHud(Activity act, int deltaSec) {
        String title = (deltaSec < 0 ? "<< " : "") + (deltaSec > 0 ? "+" : "") + deltaSec + " сек" + (deltaSec > 0 ? " >>" : "");
        showHud(act, HerMaxShapes.GlyphDrawable.ICON_PLAY, title, deltaSec > 0 ? 100 : 0);
        View root = act.findViewById(android.R.id.content);
        if (root != null) {
            LinearLayout pill = root.findViewById(TAG_HUD_PILL);
            if (pill != null) {
                ProgressBar pb = pill.findViewWithTag("bar");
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
        MAIN.postDelayed(() -> {
            try {
                View root = act.findViewById(android.R.id.content);
                if (root != null) {
                    View v = root.findViewById(TAG_HUD_PILL);
                    if (v != null) v.setVisibility(View.GONE);
                }
            } catch (Throwable ignored) {
            }
        }, 700L);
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
        private final RectF targetBox = new RectF();
        private final List<HiddenMarker> hiddenMarkers = new ArrayList<>();
        private boolean hasTarget = false;

        SelectionOverlayView(Activity act, HerTokTheme theme) {
            super(act);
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
        }

        void highlightView(View target) {
            if (target == null) {
                hasTarget = false;
            } else {
                int[] selfLoc = new int[2];
                int[] tLoc = new int[2];
                getLocationOnScreen(selfLoc);
                target.getLocationOnScreen(tLoc);
                float left = tLoc[0] - selfLoc[0];
                float top = tLoc[1] - selfLoc[1];
                targetBox.set(left, top, left + target.getWidth(), top + target.getHeight());
                hasTarget = targetBox.width() > 0 && targetBox.height() > 0;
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
            float rad = HerMaxShapes.rawDp(getContext(), 12);
            if (sShowHiddenOverlay) {
                for (HiddenMarker m : hiddenMarkers) {
                    canvas.drawRoundRect(m.box, rad, rad, hiddenFill);
                    canvas.drawRoundRect(m.box, rad, rad, hiddenStroke);
                }
            }
            if (hasTarget) {
                canvas.drawRoundRect(targetBox, rad, rad, boxFill);
                canvas.drawRoundRect(targetBox, rad, rad, boxStroke);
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
        inspectorSheet.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.isDark ? 0x26FFFFFF : 0x22000000, Math.round(24 * d)));
        inspectorSheet.setElevation(Math.round(10 * d));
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
                subTv.setText("Ключ: " + key + " (" + picked.getWidth() + "x" + picked.getHeight() + ")");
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
                        String cName = ci == 0 ? "Элемент" : (ci == 1 ? "Контейнер" : ("Блок " + (ci + 1)));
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

                addEditorSlider(act, inspectorSheet, theme, "Прозрачность", curAlpha[0] + "%",
                        10, 100, curAlpha[0], (val, lbl) -> {
                            curAlpha[0] = val;
                            lbl.setText(val + "%");
                            picked.setAlpha(val / 100f);
                        });
                addEditorSlider(act, inspectorSheet, theme, "Масштаб", curScale[0] + "%",
                        50, 150, curScale[0], (val, lbl) -> {
                            curScale[0] = val;
                            lbl.setText(val + "%");
                            float sc = val / 100f;
                            picked.setScaleX(sc);
                            picked.setScaleY(sc);
                            overlay.highlightView(picked);
                        });
                addEditorSlider(act, inspectorSheet, theme, "Сдвиг X", curTx[0] + " dp",
                        -100, 100, curTx[0], (val, lbl) -> {
                            curTx[0] = val;
                            lbl.setText(val + " dp");
                            picked.setTranslationX(val * d);
                            overlay.highlightView(picked);
                        });
                addEditorSlider(act, inspectorSheet, theme, "Сдвиг Y", curTy[0] + " dp",
                        -100, 100, curTy[0], (val, lbl) -> {
                            curTy[0] = val;
                            lbl.setText(val + " dp");
                            picked.setTranslationY(val * d);
                            overlay.highlightView(picked);
                        });

                LinearLayout rowBtns = new LinearLayout(act);
                rowBtns.setOrientation(LinearLayout.HORIZONTAL);
                rowBtns.setGravity(Gravity.CENTER_VERTICAL);
                rowBtns.setPadding(0, Math.round(6 * d), 0, 0);

                TextView saveStyleBtn = HerMaxSheet.makePillBtn(act, theme, "Сохранить вид", 0, v -> {
                    pushEditorUndo();
                    HerTokConfig.upsertViewRule(key, desc, false, curAlpha[0], curScale[0], curTx[0], curTy[0]);
                    selectedRef[0] = null;
                    rootPickedRef[0] = null;
                    run();
                    barCountTv.setText("Правок: " + countHiddenRules() + " · Стиль сохранён");
                    Toast.makeText(act, "Стиль элемента сохранён", Toast.LENGTH_SHORT).show();
                });
                LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.15f);
                sslp.rightMargin = Math.round(6 * d);
                rowBtns.addView(saveStyleBtn, sslp);

                TextView resetSel = HerMaxSheet.makePillBtn(act, theme, "Сброс", 2, v -> {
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
                    barCountTv.setText("Правок: " + countHiddenRules() + " · Элемент сброшен");
                });
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
                clp.rightMargin = Math.round(6 * d);
                rowBtns.addView(resetSel, clp);

                TextView hideBtn = HerMaxSheet.makePillBtn(act, theme, "Скрыть", 1, v -> {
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
                    barCountTv.setText("Правок: " + countHiddenRules() + " · Нажми на любой объект экрана");
                    Toast.makeText(act, "Элемент скрыт", Toast.LENGTH_SHORT).show();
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
                    barCountTv.setText("Скрыто: " + countHiddenRules() + " · Восстановлено: " + hm.label);
                    Toast.makeText(act, "Возвращено: " + hm.label, Toast.LENGTH_SHORT).show();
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
                    Toast.makeText(act, "В этой точке нет кнопки или блока", Toast.LENGTH_SHORT).show();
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
        barCard.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.isDark ? 0x26FFFFFF : 0x20000000, Math.round(22 * d)));
        barCard.setElevation(Math.round(8 * d));

        LinearLayout ctrlRow = new LinearLayout(act);
        ctrlRow.setOrientation(LinearLayout.HORIZONTAL);
        ctrlRow.setGravity(Gravity.CENTER_VERTICAL);

        FrameLayout emblem = new FrameLayout(act);
        emblem.setBackground(new HerMaxShapes.SoftEmblemDrawable(theme.primaryContainer, 0, true));
        ImageView eIco = new ImageView(act);
        eIco.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_EDIT, theme.primaryAccent));
        emblem.addView(eIco, new FrameLayout.LayoutParams(Math.round(16 * d), Math.round(16 * d), Gravity.CENTER));
        ctrlRow.addView(emblem, new LinearLayout.LayoutParams(Math.round(34 * d), Math.round(34 * d)));

        LinearLayout txtCol = new LinearLayout(act);
        txtCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.leftMargin = Math.round(10 * d);
        tlp.rightMargin = Math.round(6 * d);

        TextView titleTv = new TextView(act);
        titleTv.setText("Редактор экрана v3");
        titleTv.setTextSize(14f);
        titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleTv.setTextColor(theme.textPrimary);
        txtCol.addView(titleTv);

        barCountTv.setText("Правок: " + countHiddenRules() + " · Нажми на любой объект экрана");
        barCountTv.setTextSize(11f);
        barCountTv.setTextColor(theme.textSecondary);
        barCountTv.setSingleLine(true);
        barCountTv.setEllipsize(TextUtils.TruncateAt.END);
        txtCol.addView(barCountTv);
        ctrlRow.addView(txtCol, tlp);

        TextView undoBtn = HerMaxSheet.makePillBtn(act, theme, "Отмена", 2, v -> {
            if (performEditorUndo()) {
                applyHiddenViews(act, true);
                barCountTv.setText("Отменено · Правок: " + countHiddenRules());
                if (sShowHiddenOverlay) refreshHiddenMarkers(frame, overlay);
            } else {
                Toast.makeText(act, "Нечего отменять", Toast.LENGTH_SHORT).show();
            }
        });
        undoBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        undoBtn.setTextSize(13f);
        LinearLayout.LayoutParams ublp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ublp.rightMargin = Math.round(5 * d);
        ctrlRow.addView(undoBtn, ublp);

        TextView doneBtn = HerMaxSheet.makePillBtn(act, theme, "Готово", 1, v -> {
            sEditMode = false;
            unmountEditModeOverlay(act);
            Toast.makeText(act, "Редактор завершён", Toast.LENGTH_SHORT).show();
        });
        doneBtn.setPadding(Math.round(12 * d), Math.round(7 * d), Math.round(12 * d), Math.round(7 * d));
        doneBtn.setTextSize(12f);
        ctrlRow.addView(doneBtn);
        barCard.addView(ctrlRow);

        // Quick v2 Toolbar Row: Highlight Hidden | Clean Presets | Hidden List
        LinearLayout toolsRow = new LinearLayout(act);
        toolsRow.setOrientation(LinearLayout.HORIZONTAL);
        toolsRow.setPadding(0, Math.round(8 * d), 0, 0);

        final TextView revealBtn = HerMaxSheet.makePillBtn(act, theme, "Показать скрытые", 0, null);
        revealBtn.setTextSize(11.5f);
        revealBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        revealBtn.setOnClickListener(v -> {
            sShowHiddenOverlay = !sShowHiddenOverlay;
            if (sShowHiddenOverlay) {
                revealHiddenForOverlay(frame, overlay);
                revealBtn.setText("Скрыть рамки");
                Toast.makeText(act, "Нажми на красную рамку, чтобы вернуть кнопку", Toast.LENGTH_SHORT).show();
            } else {
                restoreRevealedToGone(overlay);
                revealBtn.setText("Показать скрытые");
            }
        });
        LinearLayout.LayoutParams rblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rblp.rightMargin = Math.round(6 * d);
        toolsRow.addView(revealBtn, rblp);

        TextView presetBtn = HerMaxSheet.makePillBtn(act, theme, "Пресеты", 0, v ->
                showCleanlinessPresetsSheet(act, theme, () -> {
                    barCountTv.setText("Скрыто: " + countHiddenRules() + " · Обновлено");
                    if (sShowHiddenOverlay) refreshHiddenMarkers(frame, overlay);
                }));
        presetBtn.setTextSize(11.5f);
        presetBtn.setPadding(Math.round(10 * d), Math.round(6 * d), Math.round(10 * d), Math.round(6 * d));
        LinearLayout.LayoutParams prlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        prlp.rightMargin = Math.round(6 * d);
        toolsRow.addView(presetBtn, prlp);

        TextView listBtn = HerMaxSheet.makePillBtn(act, theme, "Список", 2, v -> showHiddenListSheet(act, theme, () -> {
            barCountTv.setText("Скрыто: " + countHiddenRules() + " · Нажми на любой объект экрана");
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
            "Чистая лента (без рекламы и LIVE)",
            "Режим кино (Zen + чистый док)",
            "Сбросить все скрытые элементы"
        };
        String[] subs = {
            "Включает AdBlock, скрывает LIVE-эфиры и пуш-окна",
            "Прячет правые кнопки, подписи дока и слепящий HDR",
            "Удаляет все правила скрытия (" + countHiddenRules() + " шт.)"
        };
        HerMaxSheet.showBottomListSheet(act, theme, "Пресеты чистоты UI",
                "Быстрая настройка интерфейса в 1 нажатие", null, titles, subs, -1, idx -> {
                    if (idx == 0) {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_AD_BLOCK, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_LIVE, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_BLOCK_PUSH_NAG, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_ANTI_REPEAT, true);
                        Toast.makeText(act, "Применена «Чистая лента»", Toast.LENGTH_SHORT).show();
                    } else if (idx == 1) {
                        HerTokConfig.setBoolean(HerTokConfig.KEY_ZEN_FEED, true);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DOCK_LABELS, false);
                        HerTokConfig.setBoolean(HerTokConfig.KEY_DISABLE_HDR, true);
                        Toast.makeText(act, "Включён «Режим кино (Zen)»", Toast.LENGTH_SHORT).show();
                    } else {
                        HerTokConfig.setString(HerTokConfig.KEY_HIDDEN_VIEWS, "[]");
                        restoreRevealedToGone(null);
                        Toast.makeText(act, "Все скрытия сброшены", Toast.LENGTH_SHORT).show();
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
            } catch (Throwable ignored) {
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

    private static void showHiddenListSheet(Activity act, HerTokTheme theme, Runnable onChanged) {
        List<String[]> items = parseRules();
        if (items.isEmpty()) {
            HerMaxSheet.showMessageDialog(act, theme, "Скрытые элементы",
                    "Список пуст. Нажми на любую кнопку или блок на экране TikTok, чтобы скрыть его.",
                    "Понятно", null, null, null);
            return;
        }
        String[] titles = new String[items.size()];
        String[] subs = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            titles[i] = items.get(i)[1];
            subs[i] = "Нажми, чтобы вернуть · " + items.get(i)[0];
        }
        HerMaxSheet.showBottomListSheet(act, theme, "Скрытые элементы (" + items.size() + ")",
                "Выбери пункт, чтобы снова показать его в TikTok", null, titles, subs, -1, idx -> {
                    HerTokConfig.removeHiddenViewRule(items.get(idx)[0]);
                    Toast.makeText(act, "Восстановлено (перезагрузи ленту при необходимости)", Toast.LENGTH_SHORT).show();
                    if (onChanged != null) onChanged.run();
                });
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
                return "Текст «" + (s.length() > 28 ? s.substring(0, 28) + "…" : s) + "»";
            }
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) return cd.toString();
        String rn = resolveResEntryName(v);
        return rn.isEmpty() ? v.getClass().getSimpleName() : ("Элемент " + rn);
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
        } catch (Throwable ignored) {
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
            String label, String initialText, int min, int max, int cur,
            SliderChangeListener listener) {
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(act);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Math.round(2 * d), 0, Math.round(2 * d));

        TextView nameTv = new TextView(act);
        nameTv.setText(label);
        nameTv.setTextSize(11.5f);
        nameTv.setTextColor(theme.textSecondary);
        row.addView(nameTv, new LinearLayout.LayoutParams(Math.round(84 * d), ViewGroup.LayoutParams.WRAP_CONTENT));

        SeekBar sb = new SeekBar(act);
        sb.setMax(Math.max(1, max - min));
        sb.setProgress(Math.max(0, Math.min(max - min, cur - min)));
        sb.getProgressDrawable().setColorFilter(theme.primaryAccent, android.graphics.PorterDuff.Mode.SRC_IN);
        sb.getThumb().setColorFilter(theme.primaryAccent, android.graphics.PorterDuff.Mode.SRC_IN);
        row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView valTv = new TextView(act);
        valTv.setText(initialText);
        valTv.setTextSize(11.5f);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        valTv.setTextColor(theme.textPrimary);
        valTv.setGravity(Gravity.END);
        row.addView(valTv, new LinearLayout.LayoutParams(Math.round(48 * d), ViewGroup.LayoutParams.WRAP_CONTENT));

        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser && listener != null) listener.onChanged(min + progress, valTv);
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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
        } catch (Throwable ignored) {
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

        WindowCallbackProxy(Activity act, Window.Callback base) {
            this.act = act;
            this.base = base;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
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
        @Override public void onWindowFocusChanged(boolean hasFocus) { base.onWindowFocusChanged(hasFocus); }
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
