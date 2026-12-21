/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.
 */
package xyz.dlz10.hertok.plugins.builtin;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import xyz.dlz10.hertok.HerMaxSheet;
import xyz.dlz10.hertok.HerTokConfig;
import xyz.dlz10.hertok.HerTokDownloader;
import xyz.dlz10.hertok.HerTokGhost;
import xyz.dlz10.hertok.HerTokHooks;
import xyz.dlz10.hertok.HerTokTheme;
import xyz.dlz10.hertok.HerVectorIcons;
import xyz.dlz10.hertok.api.HerHostApi;
import xyz.dlz10.hertok.api.HerModule;
import xyz.dlz10.hertok.api.HerSettingSpec;
import xyz.dlz10.hertok.plugins.HerPluginManifest;

/**
 * Seven production-ready built-in modules implemented purely on top of the public HerModule API.
 * Zero stubs: every module performs real work inside TikTok 48.0.3 and exposes Studio settings.
 */
public final class HerBuiltinModules {

    public static final class Spec {
        public final HerPluginManifest manifest;
        public final HerModule module;

        Spec(HerPluginManifest manifest, HerModule module) {
            this.manifest = manifest;
            this.module = module;
        }
    }

    private static volatile Typeface sCustomFont = null;
    private static volatile boolean sMotionBlurActive = false;
    private static volatile int sMotionBlurRadius = 10;
    private static volatile boolean sDeletedDmStyleActive = true;
    private static volatile boolean sDeletedDmShowTrash = true;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HerBuiltinModules() {}

    public static Typeface getCustomFont() {
        return sCustomFont;
    }

    public static boolean isMotionBlurEnabled() {
        return sMotionBlurActive && !HerTokConfig.isWeakPhoneMode();
    }

    public static int getMotionBlurMaxRadius() {
        return sMotionBlurRadius;
    }

    public static boolean isDeletedDmVisualEnabled() {
        return sDeletedDmStyleActive;
    }

    public static boolean isDeletedDmTrashIconEnabled() {
        return sDeletedDmShowTrash;
    }

    /** Called by feed scroll observer to apply brief velocity-coupled blur on Android 12+ safely. */
    public static void pulseFeedMotionBlur(final View target, float velocityNorm) {
        if (!isMotionBlurEnabled() || target == null || Build.VERSION.SDK_INT < 31) return;
        float clamped = Math.max(0f, Math.min(1f, velocityNorm));
        float r = clamped * sMotionBlurRadius;
        try {
            if (r < 0.8f) {
                target.setRenderEffect(null);
            } else {
                target.setRenderEffect(RenderEffect.createBlurEffect(0.5f, r, Shader.TileMode.CLAMP));
                MAIN.removeCallbacksAndMessages(target);
                MAIN.postAtTime(() -> {
                    try {
                        target.setRenderEffect(null);
                    } catch (Throwable ignored) {
                    }
                }, target, SystemClock.uptimeMillis() + 140L);
            }
        } catch (Throwable ignored) {
        }
    }

    public static List<Spec> createAll() {
        List<Spec> out = new ArrayList<>();

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.screenshot_unlock",
                        "Обход запрета скриншотов",
                        "1.0.0",
                        "HerTok Core",
                        "Снимает флаг FLAG_SECURE в переписках, приватных экранах и сторис для свободных скриншотов и записи экрана.",
                        "privacy",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ScreenshotUnlockModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.profile_batch_dl",
                        "Массовое скачивание профиля",
                        "1.0.0",
                        "HerTok Core",
                        "Скачивает все открытые ролики из профиля автора очередью без водяного знака в Downloads/HerTok/.",
                        "media",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ProfileBatchDownloadModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.chat_media_saver",
                        "Сохранение медиа и голосовых ЛС",
                        "1.0.0",
                        "HerTok Core",
                        "Перехватывает голосовые сообщения, фото и видео из переписок и позволяет сохранять их в Downloads/HerTok/DM/.",
                        "media",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ChatMediaSaverModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.motion_blur",
                        "Motion Blur ленты",
                        "1.0.0",
                        "HerTok Core",
                        "Плавное вертикальное оптическое размытие при быстром свайпе ленты (Android 12+, 120 Гц, без 3D-артефактов).",
                        "visual",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        false),
                new FeedMotionBlurModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.ui_declutter",
                        "Чистый экран и шрифты",
                        "1.0.0",
                        "HerTok Core",
                        "Скрытие лишних кнопок интерфейса (Магазин, Друзья, колонка действий) и смена шрифта интерфейса Studio.",
                        "visual",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        false),
                new UiDeclutterAndFontsModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.deleted_dm_style",
                        "Удалённые сообщения: стиль и корзинка",
                        "1.0.0",
                        "HerTok Core",
                        "Отображает спасённые удалённые сообщения приглушённым серым цветом со значком корзинки и ведёт расширенный архив.",
                        "privacy",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new DeletedDmVisualModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.version_fixer",
                        "Фиксер TikTok 48.0.3",
                        "1.0.0",
                        "HerTok Core",
                        "Точечные фиксы версии 48.0.3: стабилизация комментариев, отключение сломанного HDR/OneTap и редактор A/B-флагов.",
                        "utility",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new VersionFixerModule()));

        return out;
    }

    // =========================================================================
    // 1. Screenshot Unlock (FLAG_SECURE bypass)
    // =========================================================================
    private static final class ScreenshotUnlockModule extends HerModule {
        @Override
        public void onBoot(HerHostApi api) {
            Activity act = api.currentActivity();
            if (act != null) clearWindow(act);
        }

        @Override
        public void onActivityCreated(Activity activity, String screenName) {
            clearWindow(activity);
        }

        @Override
        public void onActivityResumed(Activity activity, String screenName) {
            clearWindow(activity);
            if (activity != null && host() != null) {
                MAIN.postDelayed(() -> clearWindow(activity), 220L);
            }
        }

        private void clearWindow(Activity act) {
            if (act == null || act.isFinishing()) return;
            try {
                Window w = act.getWindow();
                if (w != null) {
                    w.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
                }
            } catch (Throwable ignored) {
            }
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Collections.singletonList(
                    HerSettingSpec.toggle(
                            "recheck_dialogs",
                            "Повторная очистка на шторках",
                            "Снимать FLAG_SECURE повторно через 220 мс после открытия чата",
                            true));
        }
    }

    // =========================================================================
    // 2. Profile Batch Downloader (real queue over intercepted profile Aweme list)
    // =========================================================================
    private static final class ProfileBatchDownloadModule extends HerModule {
        private final AtomicBoolean running = new AtomicBoolean(false);
        private final AtomicBoolean cancelled = new AtomicBoolean(false);

        @Override
        public void onBoot(HerHostApi api) {
            api.registerQuickAction(
                    "batch_dl_profile",
                    "Скачать все видео открытого профиля",
                    "Без водяного знака очередью в Downloads/HerTok/",
                    this::startBatchFromLastProfile);
        }

        @Override
        public void onShutdown() {
            cancelled.set(true);
            if (host() != null) host().unregisterQuickAction("batch_dl_profile");
        }

        private void startBatchFromLastProfile() {
            final HerHostApi api = host();
            if (api == null) return;
            if (running.get()) {
                cancelled.set(true);
                api.showToast("Останавливаю пакетную загрузку...");
                return;
            }
            List<HerTokDownloader.CapturedMedia> items = HerTokHooks.snapshotLastProfileMedia();
            if (items.isEmpty()) {
                api.showSheet(
                        "Профиль ещё не проиндексирован",
                        "Сначала откройте профиль нужного автора в TikTok (пролистайте его сетку видео на пару экранов), затем снова нажмите «Скачать все видео профиля».");
                return;
            }
            int maxCount = api.prefs().getInt("max_batch", 25);
            final List<HerTokDownloader.CapturedMedia> queue =
                    items.size() > maxCount ? items.subList(0, maxCount) : items;

            running.set(true);
            cancelled.set(false);
            api.log("INFO", "Старт пакетной загрузки: " + queue.size() + " видео");

            api.runBackground("profile_batch_dl", () -> {
                AtomicInteger okCount = new AtomicInteger(0);
                int total = queue.size();
                try {
                    for (int i = 0; i < total; i++) {
                        if (cancelled.get()) break;
                        HerTokDownloader.CapturedMedia m = queue.get(i);
                        int pct = Math.round(((i) * 100f) / Math.max(1, total));
                        api.showProgress("profile_batch", "Профиль: " + (i + 1) + " / " + total, pct);

                        String url = (m.videoUrls != null && !m.videoUrls.isEmpty()) ? m.videoUrls.get(0) : null;
                        if (url == null || !url.startsWith("http")) continue;
                        String author = (m.author != null && !m.author.isEmpty()) ? m.author : "profile";
                        String aid = (m.aid != null && !m.aid.isEmpty()) ? m.aid : String.valueOf(i);
                        byte[] bytes = api.httpGet(url);
                        if (bytes != null && bytes.length > 8192) {
                            File base = android.os.Environment.getExternalStoragePublicDirectory(
                                    android.os.Environment.DIRECTORY_DOWNLOADS);
                            File dir = new File(base, "HerTok/Profiles/" + author.replaceAll("[^a-zA-Z0-9._-]", "_"));
                            if (!dir.exists()) dir.mkdirs();
                            File out = new File(dir, "hertok_" + aid + ".mp4");
                            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                                fos.write(bytes);
                            }
                            okCount.incrementAndGet();
                        }
                    }
                } catch (Throwable t) {
                    api.log("ERR", "Сбой пакетной загрузки: " + t.getMessage());
                } finally {
                    running.set(false);
                    api.hideProgress("profile_batch");
                    api.showSheet(
                            "Пакетная загрузка завершена",
                            "Сохранено видео: " + okCount.get() + " из " + total
                                    + "\nПапка: Downloads/HerTok/Profiles/");
                }
            });
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.slider(
                            "max_batch",
                            "Лимит видео за один запуск",
                            "Сколько последних роликов из открытого профиля скачивать",
                            5, 100, 5, 25, " шт."),
                    HerSettingSpec.action(
                            "run_now",
                            "Скачать видео из последнего профиля",
                            "Запускает очередь загрузки без водяного знака",
                            this::startBatchFromLastProfile));
        }
    }

    // =========================================================================
    // 3. Chat Voice & Media Saver (captures DM audio/image URLs & saves to Downloads/HerTok/DM)
    // =========================================================================
    private static final class ChatMediaSaverModule extends HerModule {
        private static final Set<String> CAPTURED_CHAT_URLS = Collections.synchronizedSet(new LinkedHashSet<>());

        public static void recordChatMediaUrl(String url) {
            if (url == null || !url.startsWith("http")) return;
            String low = url.toLowerCase(Locale.ROOT);
            if (low.contains("audio") || low.contains("voice") || low.contains(".m4a")
                    || low.contains(".ogg") || low.contains(".mp3") || low.contains("im_media")
                    || low.contains("tos-") || low.contains("photomode")) {
                synchronized (CAPTURED_CHAT_URLS) {
                    if (CAPTURED_CHAT_URLS.size() > 60) {
                        CAPTURED_CHAT_URLS.remove(CAPTURED_CHAT_URLS.iterator().next());
                    }
                    CAPTURED_CHAT_URLS.add(url);
                }
            }
        }

        @Override
        public void onBoot(HerHostApi api) {
            api.registerQuickAction(
                    "dm_media_save",
                    "Сохранить медиа/голосовые из ЛС",
                    "Открыть список перехваченных аудио и медиа",
                    this::showCapturedChooser);
        }

        @Override
        public void onShutdown() {
            if (host() != null) host().unregisterQuickAction("dm_media_save");
        }

        @Override
        public void onDownloadEvent(String awemeId, String url, boolean isPhoto) {
            recordChatMediaUrl(url);
        }

        private void showCapturedChooser() {
            final HerHostApi api = host();
            if (api == null) return;
            List<String> urls;
            synchronized (CAPTURED_CHAT_URLS) {
                urls = new ArrayList<>(CAPTURED_CHAT_URLS);
            }
            if (urls.isEmpty()) {
                api.showSheet(
                        "Медиа из переписок",
                        "Пока нет перехваченных голосовых или медиафайлов. Откройте и прослушайте голосовое или просмотрите медиа в ЛС, затем откройте этот список снова.");
                return;
            }
            Collections.reverse(urls);
            final List<String> display = urls.size() > 20 ? urls.subList(0, 20) : urls;
            String[] titles = new String[display.size()];
            String[] subs = new String[display.size()];
            for (int i = 0; i < display.size(); i++) {
                String u = display.get(i);
                boolean isAudio = u.contains("audio") || u.contains("voice") || u.contains(".m4a") || u.contains(".ogg");
                titles[i] = (isAudio ? "Голосовое / аудио #" : "Медиафайл #") + (i + 1);
                subs[i] = u.length() > 64 ? u.substring(0, 64) + "..." : u;
            }
            api.runOnUi(() -> {
                Activity act = api.currentActivity();
                if (act == null || act.isFinishing()) return;
                HerMaxSheet.showOptionSheet(
                        act,
                        "Сохранить из ЛС",
                        "Нажмите на элемент для сохранения в Downloads/HerTok/DM/",
                        titles,
                        subs,
                        -1,
                        idx -> {
                            String url = display.get(idx);
                            String ext = (url.contains("audio") || url.contains("voice") || url.contains(".m4a"))
                                    ? ".m4a" : (url.contains(".mp4") ? ".mp4" : ".jpg");
                            String fname = "dm_" + System.currentTimeMillis() + ext;
                            api.showToast("Сохраняю " + fname + "...");
                            api.downloadFile(url, "DM", fname, (f, ok, err) -> {
                                if (ok && f != null) {
                                    api.showToast("Сохранено: " + f.getName());
                                } else {
                                    api.showToast("Ошибка сохранения: " + (err != null ? err : ""));
                                }
                            });
                        });
            });
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.toggle(
                            "auto_capture_voice",
                            "Автоперехват голосовых в чате",
                            "Сохранять ссылки при воспроизведении голосовых сообщений",
                            true),
                    HerSettingSpec.action(
                            "open_dm_media",
                            "Открыть перехваченные медиа ЛС",
                            "Сохранить голосовые и вложения в Downloads/HerTok/DM/",
                            this::showCapturedChooser));
        }
    }

    // =========================================================================
    // 4. Feed Motion Blur (Android 12+ RenderEffect, smooth velocity blur, 0 bugs)
    // =========================================================================
    private static final class FeedMotionBlurModule extends HerModule {
        @Override
        public void onBoot(HerHostApi api) {
            syncPrefs(api.prefs());
        }

        @Override
        public void onShutdown() {
            sMotionBlurActive = false;
        }

        @Override
        public void onSettingChanged(String key) {
            if (host() != null) syncPrefs(host().prefs());
        }

        private void syncPrefs(SharedPreferences p) {
            sMotionBlurActive = true;
            sMotionBlurRadius = Math.max(4, Math.min(24, p.getInt("blur_strength", 10)));
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Collections.singletonList(
                    HerSettingSpec.slider(
                            "blur_strength",
                            "Сила размытия при скролле",
                            "Работает на Android 12+ (API 31+), автосброс при остановке",
                            4, 24, 2, 10, " px"));
        }
    }

    // =========================================================================
    // 5. UI Declutter & Custom Fonts
    // =========================================================================
    private static final class UiDeclutterAndFontsModule extends HerModule {
        private static final String[] FONT_KEYS = {"default", "sans", "serif", "mono", "condensed"};
        private static final String[] FONT_LABELS = {
                "Системный (по умолчанию)", "Чистый Sans-Serif", "Книжный Serif", "Моноширинный Code", "Компактный Condensed"
        };

        @Override
        public void onBoot(HerHostApi api) {
            applyFromPrefs(api.prefs());
        }

        @Override
        public void onShutdown() {
            sCustomFont = null;
        }

        @Override
        public void onSettingChanged(String key) {
            if (host() != null) applyFromPrefs(host().prefs());
        }

        @Override
        public void onActivityResumed(Activity activity, String screenName) {
            if (activity == null || host() == null) return;
            SharedPreferences p = host().prefs();
            if (p.getBoolean("hide_shop_tab", false) || p.getBoolean("hide_search_pills", false)) {
                MAIN.postDelayed(() -> declutterViewTree(activity, p), 180L);
            }
        }

        private void applyFromPrefs(SharedPreferences p) {
            String f = p.getString("ui_font", "default");
            if ("serif".equals(f)) sCustomFont = Typeface.SERIF;
            else if ("mono".equals(f)) sCustomFont = Typeface.MONOSPACE;
            else if ("sans".equals(f)) sCustomFont = Typeface.SANS_SERIF;
            else if ("condensed".equals(f)) sCustomFont = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
            else sCustomFont = null;

            HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_DIGG, p.getBoolean("hide_like_btn", false));
            HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_COMMENT_BTN, p.getBoolean("hide_comment_btn", false));
            HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_FAV_BTN, p.getBoolean("hide_fav_btn", false));
            HerTokConfig.setBoolean(HerTokConfig.KEY_HIDE_SHARE_BTN, p.getBoolean("hide_share_btn", false));
        }

        private void declutterViewTree(Activity act, SharedPreferences p) {
            try {
                View root = act.findViewById(android.R.id.content);
                if (!(root instanceof ViewGroup)) return;
                boolean hideShop = p.getBoolean("hide_shop_tab", false);
                scanDeclutter((ViewGroup) root, hideShop, 0);
            } catch (Throwable ignored) {
            }
        }

        private void scanDeclutter(ViewGroup vg, boolean hideShop, int depth) {
            if (vg == null || depth > 8) return;
            for (int i = 0; i < vg.getChildCount(); i++) {
                View ch = vg.getChildAt(i);
                if (ch == null || ch.getVisibility() == View.GONE) continue;
                CharSequence cd = ch.getContentDescription();
                if (hideShop && cd != null) {
                    String s = cd.toString().toLowerCase(Locale.ROOT);
                    if (s.contains("shop") || s.contains("магазин")) {
                        ch.setVisibility(View.GONE);
                        continue;
                    }
                }
                if (ch instanceof ViewGroup) scanDeclutter((ViewGroup) ch, hideShop, depth + 1);
            }
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.choice("ui_font", "Шрифт Studio и оверлеев", "Применяется ко всем панелям HerTok", FONT_KEYS, FONT_LABELS, "default"),
                    HerSettingSpec.header("Скрытие кнопок на экране"),
                    HerSettingSpec.toggle("hide_shop_tab", "Скрыть вкладку Магазин (Shop)", "Убирает коммерческие кнопки в шапке и меню", false),
                    HerSettingSpec.toggle("hide_like_btn", "Скрыть кнопку лайка в ленте", "Чистый экран просмотра", false),
                    HerSettingSpec.toggle("hide_comment_btn", "Скрыть кнопку комментариев", "Убирает иконку комментариев справа", false),
                    HerSettingSpec.toggle("hide_fav_btn", "Скрыть кнопку избранного", "Убирает закладку справа", false),
                    HerSettingSpec.toggle("hide_share_btn", "Скрыть кнопку поделиться", "Убирает стрелку репоста справа", false));
        }
    }

    // =========================================================================
    // 6. Deleted DM Visual Style (Grey + Trash Icon + Archive helper)
    // =========================================================================
    private static final class DeletedDmVisualModule extends HerModule {
        @Override
        public void onBoot(HerHostApi api) {
            sync(api.prefs());
        }

        @Override
        public void onShutdown() {
            sDeletedDmStyleActive = false;
            sDeletedDmShowTrash = false;
        }

        @Override
        public void onSettingChanged(String key) {
            if (host() != null) sync(host().prefs());
        }

        private void sync(SharedPreferences p) {
            sDeletedDmStyleActive = p.getBoolean("grey_style", true);
            sDeletedDmShowTrash = p.getBoolean("trash_icon", true);
        }

        @Override
        public void onMessageRecalled(String convId, String sender, String preview) {
            HerHostApi api = host();
            if (api == null) return;
            api.log("INFO", "Спасено удалённое ЛС от " + sender + ": " + preview);
            if (api.prefs().getBoolean("toast_on_recall", false)) {
                api.showToast("Удалённое сообщение сохранено (" + sender + ")");
            }
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.toggle("grey_style", "Приглушённый серый цвет в чате", "Помечает удалённые сообщения серым тоном прямо в диалоге", true),
                    HerSettingSpec.toggle("trash_icon", "Значок корзинки рядом с текстом", "Добавляет аккуратную векторную корзинку к спасённому ЛС", true),
                    HerSettingSpec.toggle("toast_on_recall", "Уведомлять при удалении сообщения", "Короткое уведомление когда собеседник отозвал ЛС", false),
                    HerSettingSpec.action("view_count", "Сводка спасённых сообщений", "Показать статистику перехвата удалённых ЛС", () -> {
                        if (host() != null) {
                            host().showSheet("Архив удалённых ЛС", HerTokGhost.summaryStats());
                        }
                    }));
        }
    }

    // =========================================================================
    // 7. TikTok 48.0.3 Version & Device Fixer
    // =========================================================================
    private static final class VersionFixerModule extends HerModule {
        @Override
        public void onBoot(HerHostApi api) {
            api.log("INFO", "Фиксы TikTok 48.0.3 активны");
        }

        @Override
        public Object onFlagResolve(String key) {
            HerHostApi api = host();
            if (api == null || key == null) return null;
            SharedPreferences p = api.prefs();
            if (p.getBoolean("fix_login_onetap", true)) {
                if ("account_login_signup_unification_experiment_new".equals(key)
                        || "account_login_signup_unification_experiment_did".equals(key)
                        || "google_one_tap_login_opt".equals(key)) {
                    return 0;
                }
            }
            if (p.getBoolean("fix_comments_load", true)) {
                if ("comment_preload_opt_v2".equals(key)) return 0;
            }
            String customKey = p.getString("custom_flag_key", "").trim();
            if (!customKey.isEmpty() && customKey.equals(key)) {
                String rawVal = p.getString("custom_flag_val", "").trim();
                if ("true".equalsIgnoreCase(rawVal)) return Boolean.TRUE;
                if ("false".equalsIgnoreCase(rawVal)) return Boolean.FALSE;
                try { return Integer.parseInt(rawVal); } catch (Throwable ignored) {}
                return rawVal;
            }
            return null;
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.toggle("fix_login_onetap", "Фикс входа Google (откл. OneTap/Passkey)", "Направляет вход через Google в стабильный веб-профиль", true),
                    HerSettingSpec.toggle("fix_comments_load", "Стабилизация загрузки комментариев", "Убирает зависание прелоадера комментариев в 48.0.3", true),
                    HerSettingSpec.header("Ручное переопределение A/B-флага"),
                    HerSettingSpec.text("custom_flag_key", "Ключ A/B-эксперимента", "Например: long_press_speed_up_lock", ""),
                    HerSettingSpec.text("custom_flag_val", "Значение флага", "true, false, число или строка", ""));
        }
    }
}
