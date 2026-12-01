/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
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
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.lang.ref.WeakReference;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Interactive feed layer for HerTok:
 * 1) Edge swipes (left = screen brightness, right = media volume) with HUD pill.
 * 2) Visual Edit Mode: tap any overlay UI element on screen to hide/remove it permanently.
 * 3) Quick Video Action Menu & X-Ray inspector (MP3 download, batch slides, clean frame).
 */
public final class HerFeedGestures {
    private static final int TAG_EDIT_BAR = 0x7F485A01;
    private static final int TAG_EDIT_SHIELD = 0x7F485A02;
    private static final int TAG_HUD_PILL = 0x7F485A03;
    private static final int TAG_TOOL_FAB = 0x7F485A04;
    private static final int TAG_TOUCH_HOOKED = 0x7F485A05;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sEditMode = false;
    private static volatile long sLastApplyHiddenMs = 0L;
    private static WeakReference<Activity> sMainAct = new WeakReference<>(null);

    // Edge gesture tracking
    private static int sEdgeMode = 0; // 0=none, 1=brightness, 2=volume
    private static float sDownX;
    private static float sDownY;
    private static float sStartBrightness = -1f;
    private static int sStartVol = 0;
    private static int sMaxVol = 15;
    private static boolean sEdgeActive = false;

    private HerFeedGestures() {}

    public static void requestEditModeFromStudio(Activity studioActivity) {
        sEditMode = true;
        if (studioActivity != null) {
            Toast.makeText(studioActivity, "Режим редактирования включён — нажми на любой лишний объект", Toast.LENGTH_LONG).show();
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
        if (cls.contains("MainActivity") || cls.contains("Aweme") || cls.contains("DetailActivity")) {
            sMainAct = new WeakReference<>(activity);
            wrapWindowTouch(activity);
            updateFloatingToolButton(activity);
        }
        applyHiddenViews(activity, true);
        if (sEditMode && sMainAct.get() == activity) {
            mountEditModeOverlay(activity);
        } else {
            unmountEditModeOverlay(activity);
        }
    }

    // ---- Floating Quick Action Pill (Video Menu / X-Ray / MP3 / Edit Mode) ----

    public static void updateFloatingToolButton(Activity act) {
        if (act == null || act.isFinishing()) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;

        View existing = frame.findViewById(TAG_TOOL_FAB);
        if (!HerTokConfig.isFloatingTool()) {
            if (existing != null) frame.removeView(existing);
            return;
        }
        if (existing != null) return;

        HerTokTheme theme = HerTokTheme.resolve(act);
        int sz = HerMaxShapes.rawDp(act, 34);
        FrameLayout fab = new FrameLayout(act);
        fab.setId(TAG_TOOL_FAB);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor((theme.surfaceCard & 0x00FFFFFF) | 0x99000000);
        bg.setStroke(2, (theme.primaryAccent & 0x00FFFFFF) | 0x88000000);
        fab.setBackground(bg);

        ImageView ico = new ImageView(act);
        ico.setImageDrawable(new HerMaxShapes.GlyphDrawable(HerMaxShapes.GlyphDrawable.ICON_SPARK, theme.primaryAccent));
        int p = HerMaxShapes.rawDp(act, 7);
        ico.setPadding(p, p, p, p);
        fab.addView(ico, new FrameLayout.LayoutParams(sz, sz));

        fab.setOnClickListener(v -> showVideoActionSheet(act));
        fab.setOnLongClickListener(v -> {
            act.startActivity(new Intent(act, HerTokStudioActivity.class));
            return true;
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, sz, Gravity.TOP | Gravity.END);
        lp.topMargin = resolveStatusBarHeight(act) + HerMaxShapes.rawDp(act, 58);
        lp.rightMargin = HerMaxShapes.rawDp(act, 10);
        frame.addView(fab, lp);
    }

    public static void showVideoActionSheet(Activity act) {
        if (act == null || act.isFinishing()) return;
        HerTokDownloader.CapturedMedia media = HerTokDownloader.getLatest();
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(16 * d);
        list.setPadding(p, p / 2, p, p);

        AlertDialog[] ref = new AlertDialog[1];
        addSheetRow(list, theme, "Скачать видео без водяного знака",
                media != null && !media.videoUrl.isEmpty() ? "@" + (media.handle.isEmpty() ? media.author : media.handle) : "Открой видео",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    if (media == null || media.videoUrl.isEmpty()) {
                        Toast.makeText(act, "Видеопоток ещё не захвачен", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    HerTokDownloader.downloadMediaAsync(act, media.videoUrl, false, media.author, null);
                });

        addSheetRow(list, theme, "Скачать только аудио (MP3)",
                media != null && !media.audioUrl.isEmpty() ? "Чистая звуковая дорожка ролика" : "Звук не найден",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    if (media == null || media.audioUrl.isEmpty()) {
                        Toast.makeText(act, "Аудиодорожка недоступна", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    HerTokDownloader.downloadMediaAsync(act, media.audioUrl, true, media.author + "_audio", null);
                });

        if (media != null && !media.photoUrls.isEmpty()) {
            addSheetRow(list, theme, "Скачать все фото слайдшоу (" + media.photoUrls.size() + " шт.)",
                    "Сохранить оригиналы одним нажатием",
                    () -> {
                        if (ref[0] != null) ref[0].dismiss();
                        HerTokDownloader.downloadAllPhotosAsync(act, media, null);
                    });
        }

        addSheetRow(list, theme, "Чистый скриншот кадра",
                "Сохраняет кадр без кнопок и текста в Pictures/HerTok",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    HerTokDownloader.captureCleanFrameAsync(act, null);
                });

        addSheetRow(list, theme, "X-Ray инфо о видео",
                "Разрешение, длительность, дата залива и регион",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    showXRayDialog(act, media);
                });

        addSheetRow(list, theme, "Режим редактирования экрана",
                "Нажми на любой лишний объект на экране чтобы удалить",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    sEditMode = true;
                    mountEditModeOverlay(act);
                });

        addSheetRow(list, theme, "Открыть HerTok Studio",
                "Темы, 32 значка, огоньки, фильтры и кастомизация",
                () -> {
                    if (ref[0] != null) ref[0].dismiss();
                    act.startActivity(new Intent(act, HerTokStudioActivity.class));
                });

        AlertDialog dlg = new AlertDialog.Builder(act)
                .setTitle("Меню ролика HerTok")
                .setView(list)
                .setNegativeButton("Закрыть", null)
                .create();
        ref[0] = dlg;
        dlg.show();
    }

    public static void showXRayDialog(Context ctx, HerTokDownloader.CapturedMedia media) {
        if (ctx == null) return;
        StringBuilder sb = new StringBuilder();
        if (media == null) {
            sb.append("Данные о текущем видео ещё загружаются. Пролистай на ролик.");
        } else {
            sb.append("Автор: ").append(media.handle.isEmpty() ? media.author : ("@" + media.handle)).append("\n");
            sb.append("ID ролика: ").append(media.aid).append("\n");
            if (media.width > 0 && media.height > 0) {
                sb.append("Разрешение: ").append(media.width).append("×").append(media.height).append("\n");
            }
            if (media.durationSec > 0) {
                sb.append("Длительность: ").append(media.durationSec).append(" сек\n");
            }
            if (!media.photoUrls.isEmpty()) {
                sb.append("Фото-слайдшоу: ").append(media.photoUrls.size()).append(" слайд(ов)\n");
            }
            if (!media.regionIso.isEmpty()) {
                sb.append("Регион: ").append(HerTokConfig.flagEmoji(media.regionIso))
                        .append(" ").append(media.regionIso.toUpperCase(Locale.ROOT)).append("\n");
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
        new AlertDialog.Builder(ctx)
                .setTitle("X-Ray статистика ролика")
                .setMessage(sb.toString().trim())
                .setPositiveButton("ОК", null)
                .show();
    }

    private static void addSheetRow(LinearLayout parent, HerTokTheme theme, String title, String sub, Runnable click) {
        LinearLayout row = new LinearLayout(parent.getContext());
        row.setOrientation(LinearLayout.VERTICAL);
        float d = parent.getContext().getResources().getDisplayMetrics().density;
        row.setPadding(Math.round(10 * d), Math.round(9 * d), Math.round(10 * d), Math.round(9 * d));
        row.setBackground(HerMaxShapes.rippleSquircle(theme.surfaceCard, theme.primaryContainer, theme.strokeSubtle, 14 * d));
        TextView t1 = new TextView(parent.getContext());
        t1.setText(title);
        t1.setTextSize(14f);
        t1.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        t1.setTextColor(theme.textPrimary);
        row.addView(t1);
        TextView t2 = new TextView(parent.getContext());
        t2.setText(sub);
        t2.setTextSize(11.5f);
        t2.setTextColor(theme.textSecondary);
        row.addView(t2);
        row.setOnClickListener(v -> click.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(7 * d);
        parent.addView(row, lp);
    }

    // ---- Edge Swipe Gestures (Left = Brightness, Right = Volume) ----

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

    private static boolean handleEdgeTouch(Activity act, MotionEvent ev) {
        if (!HerTokConfig.isEdgeSwipes() || sEditMode) return false;
        View root = act.findViewById(android.R.id.content);
        if (root == null || root.getWidth() <= 0 || root.getHeight() <= 0) return false;
        int w = root.getWidth();
        int h = root.getHeight();
        int slop = ViewConfiguration.get(act).getScaledTouchSlop();

        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                sEdgeActive = false;
                sEdgeMode = 0;
                float x = ev.getRawX();
                float y = ev.getRawY();
                // Only edge 11% strips and middle 60% vertically (don't block top/bottom bars)
                if (y < h * 0.16f || y > h * 0.82f) return false;
                if (x <= w * 0.11f) sEdgeMode = 1;
                else if (x >= w * 0.89f) sEdgeMode = 2;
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
            case MotionEvent.ACTION_MOVE: {
                if (sEdgeMode == 0) return false;
                float dy = sDownY - ev.getRawY();
                float dx = Math.abs(ev.getRawX() - sDownX);
                if (!sEdgeActive) {
                    if (Math.abs(dy) > slop && Math.abs(dy) > dx * 1.4f) {
                        sEdgeActive = true;
                    } else {
                        return false;
                    }
                }
                float deltaPct = dy / (h * 0.55f);
                if (sEdgeMode == 1) {
                    float next = Math.max(0.02f, Math.min(1f, sStartBrightness + deltaPct));
                    WindowManager.LayoutParams lp = act.getWindow().getAttributes();
                    lp.screenBrightness = next;
                    act.getWindow().setAttributes(lp);
                    showHud(act, "☀ Яркость: " + Math.round(next * 100f) + "%");
                } else {
                    AudioManager am = (AudioManager) act.getSystemService(Context.AUDIO_SERVICE);
                    if (am != null) {
                        int target = Math.max(0, Math.min(sMaxVol, Math.round(sStartVol + deltaPct * sMaxVol)));
                        am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0);
                        showHud(act, "🔊 Громкость: " + Math.round((target * 100f) / sMaxVol) + "%");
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

    private static void showHud(Activity act, String label) {
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        TextView tv = frame.findViewById(TAG_HUD_PILL);
        if (tv == null) {
            HerTokTheme t = HerTokTheme.resolve(act);
            tv = new TextView(act);
            tv.setId(TAG_HUD_PILL);
            tv.setTextSize(14f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            tv.setTextColor(t.textPrimary);
            int pH = HerMaxShapes.rawDp(act, 16);
            int pV = HerMaxShapes.rawDp(act, 9);
            tv.setPadding(pH, pV, pH, pV);
            tv.setBackground(HerMaxShapes.squircleCard((t.surfaceElevated & 0x00FFFFFF) | 0xD8000000, t.primaryAccent, HerMaxShapes.rawDp(act, 18)));
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
            frame.addView(tv, lp);
        }
        tv.setVisibility(View.VISIBLE);
        tv.setText(label);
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

    // ---- Visual UI Editor ("Удалить лишние объекты") ----

    public static void mountEditModeOverlay(Activity act) {
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        if (frame.findViewById(TAG_EDIT_BAR) != null) return;

        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;

        // Touch interceptor shield (stays below top bar, above TikTok views)
        View shield = new View(act);
        shield.setId(TAG_EDIT_SHIELD);
        shield.setBackgroundColor(0x188F62E8);
        shield.setOnTouchListener((v, ev) -> {
            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                View picked = pickInteractiveTarget(frame, Math.round(ev.getRawX()), Math.round(ev.getRawY()));
                if (picked != null) {
                    confirmHidePickedView(act, picked);
                } else {
                    Toast.makeText(act, "Не найдено элемента в этой точке", Toast.LENGTH_SHORT).show();
                }
            }
            return true;
        });
        frame.addView(shield, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(act);
        bar.setId(TAG_EDIT_BAR);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
        bar.setBackground(HerMaxShapes.squircleCard(theme.surfaceCard, theme.primaryAccent, 18 * d));

        TextView msg = new TextView(act);
        msg.setText("Правка · Нажми на лишний объект");
        msg.setTextSize(12.5f);
        msg.setTypeface(Typeface.DEFAULT_BOLD);
        msg.setTextColor(theme.textPrimary);
        bar.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView doneBtn = new TextView(act);
        doneBtn.setText("Готово");
        doneBtn.setTextSize(12.5f);
        doneBtn.setTypeface(Typeface.DEFAULT_BOLD);
        doneBtn.setTextColor(theme.onPrimaryAccent);
        doneBtn.setPadding(Math.round(12 * d), Math.round(6 * d), Math.round(12 * d), Math.round(6 * d));
        doneBtn.setBackground(HerMaxShapes.squircleCard(theme.primaryAccent, 0, 12 * d));
        doneBtn.setOnClickListener(v -> {
            sEditMode = false;
            unmountEditModeOverlay(act);
            Toast.makeText(act, "Режим правки завершён", Toast.LENGTH_SHORT).show();
        });
        bar.addView(doneBtn);

        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        bLp.leftMargin = Math.round(12 * d);
        bLp.rightMargin = Math.round(12 * d);
        bLp.topMargin = resolveStatusBarHeight(act) + Math.round(8 * d);
        frame.addView(bar, bLp);
    }

    public static void unmountEditModeOverlay(Activity act) {
        if (act == null) return;
        View root = act.findViewById(android.R.id.content);
        if (!(root instanceof FrameLayout)) return;
        FrameLayout frame = (FrameLayout) root;
        View bar = frame.findViewById(TAG_EDIT_BAR);
        View shield = frame.findViewById(TAG_EDIT_SHIELD);
        if (bar != null) frame.removeView(bar);
        if (shield != null) frame.removeView(shield);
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
        if (id == TAG_EDIT_BAR || id == TAG_EDIT_SHIELD || id == TAG_HUD_PILL || id == TAG_TOOL_FAB) return;
        if (v instanceof SurfaceView || v instanceof TextureView) return;

        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) return;
        if (rx < loc[0] || ry < loc[1] || rx >= loc[0] + w || ry >= loc[1] + h) return;

        String resName = resolveResEntryName(v);
        boolean candidate = (v.isClickable() || !resName.isEmpty() || v instanceof TextView || v instanceof ImageView)
                && w < v.getRootView().getWidth() * 0.92f
                && h < v.getRootView().getHeight() * 0.45f;
        int area = w * h;
        if (candidate && area >= 200 && area < bestArea[0]) {
            best[0] = v;
            bestArea[0] = area;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                scanHitViews(g.getChildAt(i), rx, ry, best, bestArea, depth + 1);
            }
        }
    }

    private static void confirmHidePickedView(Activity act, View picked) {
        String key = buildViewRuleKey(picked);
        String desc = buildReadableViewLabel(picked);
        new AlertDialog.Builder(act)
                .setTitle("Удалить / скрыть объект?")
                .setMessage("Объект: " + desc + "\n\nОн будет автоматически скрываться при каждом открытии. Восстановить всегда можно в HerTok Studio.")
                .setPositiveButton("Скрыть навсегда", (d, w) -> {
                    HerTokConfig.addHiddenViewRule(key, desc);
                    picked.setVisibility(View.GONE);
                    Toast.makeText(act, "Скрыто: " + desc, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private static String buildViewRuleKey(View v) {
        String rn = resolveResEntryName(v);
        if (!rn.isEmpty()) return "id:" + rn;
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0 && cd.length() <= 32) {
            return "cd:" + cd;
        }
        return "cls:" + v.getClass().getSimpleName() + "@" + v.getWidth() + "x" + v.getHeight();
    }

    private static String buildReadableViewLabel(View v) {
        if (v instanceof TextView) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) {
                String s = t.toString().trim();
                return "«" + (s.length() > 28 ? s.substring(0, 28) + "…" : s) + "»";
            }
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() > 0) return cd.toString();
        String rn = resolveResEntryName(v);
        return rn.isEmpty() ? v.getClass().getSimpleName() : rn;
    }

    private static String resolveResEntryName(View v) {
        try {
            if (v.getId() != View.NO_ID && v.getId() > 0) {
                return v.getResources().getResourceEntryName(v.getId());
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    public static void applyHiddenViews(Activity act, boolean forceNow) {
        if (act == null || act.isFinishing()) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (!forceNow && now - sLastApplyHiddenMs < 600L) return;
        sLastApplyHiddenMs = now;
        String raw = HerTokConfig.getHiddenViewsJson();
        if (raw == null || raw.length() <= 2) return;
        try {
            JSONArray arr = new JSONArray(raw);
            if (arr.length() == 0) return;
            Set<String> keys = new HashSet<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null) keys.add(o.optString("k"));
            }
            if (keys.isEmpty()) return;
            View root = act.findViewById(android.R.id.content);
            if (root instanceof ViewGroup) {
                hideMatchingRecursive((ViewGroup) root, keys, 0);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void hideMatchingRecursive(ViewGroup vg, Set<String> keys, int depth) {
        if (vg == null || depth > 20) return;
        for (int i = 0; i < vg.getChildCount(); i++) {
            View c = vg.getChildAt(i);
            if (c.getVisibility() != View.GONE) {
                if (keys.contains(buildViewRuleKey(c))) {
                    c.setVisibility(View.GONE);
                    continue;
                }
            }
            if (c instanceof ViewGroup && c.getVisibility() == View.VISIBLE) {
                hideMatchingRecursive((ViewGroup) c, keys, depth + 1);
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
        @Override public void onContentChanged() { base.onContentChanged(); applyHiddenViews(act, false); }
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
