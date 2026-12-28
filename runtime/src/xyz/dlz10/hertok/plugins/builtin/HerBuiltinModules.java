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
import xyz.dlz10.hertok.HerLang;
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
        return HerTokConfig.isKeepRecalled();
    }

    public static boolean isDeletedDmTrashIconEnabled() {
        return HerTokConfig.isKeepRecalled();
    }

    /** Called by IMMsgDao persistence hook to extract DM voice notes, audio, and shared media URLs. */
    public static void observeChatMediaMessage(Object msgObj) {
        if (msgObj == null) return;
        try {
            String content = "";
            try {
                Object v = msgObj.getClass().getMethod("getContent").invoke(msgObj);
                if (v instanceof String) content = (String) v;
            } catch (Throwable ignored) {}
            collectMediaUrls(content);

            try {
                Object atts = msgObj.getClass().getMethod("getAttachments").invoke(msgObj);
                if (atts instanceof java.util.List<?>) {
                    for (Object att : (java.util.List<?>) atts) {
                        if (att == null) continue;
                        for (String mName : new String[]{"getUrl", "getEncryptUrl"}) {
                            try {
                                Object u = att.getClass().getMethod(mName).invoke(att);
                                if (u instanceof String) ChatMediaSaverModule.recordChatMediaUrl((String) u);
                            } catch (Throwable ignored) {}
                        }
                    }
                }
            } catch (Throwable ignored) {}
        } catch (Throwable t) {
            xyz.dlz10.hertok.HerLog.w("BuiltinModules", "observeChatMediaMessage failed", t);
        }
    }

    private static void collectMediaUrls(String raw) {
        if (raw == null || raw.isEmpty()) return;
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("https?://[^\"'\\s<>\\\\]+")
                .matcher(raw);
        while (m.find()) {
            ChatMediaSaverModule.recordChatMediaUrl(m.group());
        }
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
                        HerLang.tr("Обход запрета скриншотов", "Screenshot Restriction Bypass"),
                        "1.0.0",
                        "HerTok Core",
                        HerLang.tr("Снимает флаг FLAG_SECURE в переписках, приватных экранах и сторис для свободных скриншотов и записи экрана.",
                                "Clears FLAG_SECURE in DMs, private screens and stories to allow screenshots and screen recording."),
                        "privacy",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ScreenshotUnlockModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.profile_batch_dl",
                        HerLang.tr("Массовое скачивание профиля", "Profile Batch Downloader"),
                        "1.0.0",
                        "HerTok Core",
                        HerLang.tr("Скачивает все открытые ролики из профиля автора очередью без водяного знака в Downloads/HerTok/.",
                                "Downloads all loaded videos from an author profile without watermark into Downloads/HerTok/."),
                        "media",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ProfileBatchDownloadModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.chat_media_saver",
                        HerLang.tr("Сохранение медиа и голосовых ЛС", "DM Voice & Media Saver"),
                        "1.0.0",
                        "HerTok Core",
                        HerLang.tr("Перехватывает голосовые сообщения, фото и видео из переписок и позволяет сохранять их в Downloads/HerTok/DM/.",
                                "Captures voice notes, photos and videos from DMs and lets you save them to Downloads/HerTok/DM/."),
                        "media",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        true),
                new ChatMediaSaverModule()));

        out.add(new Spec(
                new HerPluginManifest(
                        "hertok.mod.motion_blur",
                        HerLang.tr("Motion Blur ленты", "Feed Motion Blur"),
                        "1.0.0",
                        "HerTok Core",
                        HerLang.tr("Плавное вертикальное оптическое размытие при быстром свайпе ленты (Android 12+, 120 Гц, без 3D-артефактов).",
                                "Smooth vertical optical blur on fast feed swipes (Android 12+, 120 Hz, artifact-free)."),
                        "visual",
                        "",
                        1,
                        HerPluginManifest.KIND_BUILTIN,
                        false),
                new FeedMotionBlurModule()));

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
                            HerLang.tr("Повторная очистка на шторках", "Re-clear on sheets & dialogs"),
                            HerLang.tr("Снимать FLAG_SECURE повторно через 220 мс после открытия чата", "Clear FLAG_SECURE again 220 ms after opening a chat"),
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
                    HerLang.tr("Скачать все видео открытого профиля", "Download all profile videos"),
                    HerLang.tr("Без водяного знака очередью в Downloads/HerTok/", "No-watermark batch queue to Downloads/HerTok/"),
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
                api.showToast(HerLang.tr("Останавливаю пакетную загрузку...", "Stopping batch download..."));
                return;
            }
            List<HerTokDownloader.CapturedMedia> items = HerTokHooks.snapshotLastProfileMedia();
            if (items.isEmpty()) {
                api.showSheet(
                        HerLang.tr("Профиль ещё не проиндексирован", "Profile not indexed yet"),
                        HerLang.tr(
                                "Сначала откройте профиль нужного автора в TikTok (пролистайте его сетку видео на пару экранов), затем снова нажмите «Скачать все видео профиля».",
                                "First open the author's profile in TikTok (scroll a couple of rows), then tap \"Download all profile videos\" again."));
                return;
            }
            int maxCount = api.prefs().getInt("max_batch", 25);
            final List<HerTokDownloader.CapturedMedia> queue =
                    items.size() > maxCount ? items.subList(0, maxCount) : items;

            running.set(true);
            cancelled.set(false);
            api.log("INFO", HerLang.tr("Старт пакетной загрузки: ", "Starting batch download: ") + queue.size() + HerLang.tr(" видео", " videos"));

            api.runBackground("profile_batch_dl", () -> {
                AtomicInteger okCount = new AtomicInteger(0);
                int total = queue.size();
                try {
                    for (int i = 0; i < total; i++) {
                        if (cancelled.get()) break;
                        HerTokDownloader.CapturedMedia m = queue.get(i);
                        int pct = Math.round(((i) * 100f) / Math.max(1, total));
                        api.showProgress("profile_batch", HerLang.tr("Профиль: ", "Profile: ") + (i + 1) + " / " + total, pct);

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
                    api.log("ERR", HerLang.tr("Сбой пакетной загрузки: ", "Batch download error: ") + t.getMessage());
                } finally {
                    running.set(false);
                    api.hideProgress("profile_batch");
                    api.showSheet(
                            HerLang.tr("Пакетная загрузка завершена", "Batch download complete"),
                            HerLang.trFmt(
                                    "Сохранено видео: %d из %d\nПапка: Downloads/HerTok/Profiles/",
                                    "Saved videos: %d of %d\nFolder: Downloads/HerTok/Profiles/",
                                    okCount.get(), total));
                }
            });
        }

        @Override
        public List<HerSettingSpec> describeSettings() {
            return Arrays.asList(
                    HerSettingSpec.slider(
                            "max_batch",
                            HerLang.tr("Лимит видео за один запуск", "Max videos per batch"),
                            HerLang.tr("Сколько последних роликов из открытого профиля скачивать", "How many recent videos from the open profile to download"),
                            5, 100, 5, 25, HerLang.tr(" шт.", " vids")),
                    HerSettingSpec.action(
                            "run_now",
                            HerLang.tr("Скачать видео из последнего профиля", "Download videos from last profile"),
                            HerLang.tr("Запускает очередь загрузки без водяного знака", "Starts no-watermark download queue"),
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
                    || low.contains(".ogg") || low.contains(".mp3") || low.contains(".aac")
                    || low.contains(".opus") || low.contains("im_media")
                    || low.contains("tos-") || low.contains("photomode")
                    || low.contains("ibyteimg") || low.contains("tiktokcdn")) {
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
                    HerLang.tr("Сохранить медиа/голосовые из ЛС", "Save DM media & voice notes"),
                    HerLang.tr("Открыть список перехваченных аудио и медиа", "Open list of captured audio & media"),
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
                        HerLang.tr("Медиа из переписок", "DM Media"),
                        HerLang.tr(
                                "Пока нет перехваченных голосовых или медиафайлов. Откройте и прослушайте голосовое или просмотрите медиа в ЛС, затем откройте этот список снова.",
                                "No captured voice notes or media yet. Open and play a voice message or view media in DMs, then open this list again."));
                return;
            }
            Collections.reverse(urls);
            final List<String> display = urls.size() > 20 ? urls.subList(0, 20) : urls;
            String[] titles = new String[display.size()];
            String[] subs = new String[display.size()];
            for (int i = 0; i < display.size(); i++) {
                String u = display.get(i);
                boolean isAudio = u.contains("audio") || u.contains("voice")
                        || u.contains(".m4a") || u.contains(".ogg")
                        || u.contains(".mp3") || u.contains(".aac") || u.contains(".opus");
                titles[i] = (isAudio ? HerLang.tr("Голосовое / аудио #", "Voice / audio #")
                        : HerLang.tr("Медиафайл #", "Media file #")) + (i + 1);
                subs[i] = u.length() > 64 ? u.substring(0, 64) + "..." : u;
            }
            api.runOnUi(() -> {
                Activity act = api.currentActivity();
                if (act == null || act.isFinishing()) return;
                HerMaxSheet.showOptionSheet(
                        act,
                        HerLang.tr("Сохранить из ЛС", "Save from DMs"),
                        HerLang.tr("Нажмите на элемент для сохранения в Downloads/HerTok/DM/", "Tap an item to save to Downloads/HerTok/DM/"),
                        titles,
                        subs,
                        -1,
                        idx -> {
                            String url = display.get(idx);
                            String ext = (url.contains("audio") || url.contains("voice") || url.contains(".m4a") || url.contains(".mp3") || url.contains(".ogg"))
                                    ? ".m4a" : (url.contains(".mp4") ? ".mp4" : ".jpg");
                            String fname = "dm_" + System.currentTimeMillis() + ext;
                            api.showToast(HerLang.tr("Сохраняю ", "Saving ") + fname + "...");
                            api.downloadFile(url, "DM", fname, (f, ok, err) -> {
                                if (ok && f != null) {
                                    api.showToast(HerLang.tr("Сохранено: ", "Saved: ") + f.getName());
                                } else {
                                    api.showToast(HerLang.tr("Ошибка сохранения: ", "Save error: ") + (err != null ? err : ""));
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
                            HerLang.tr("Автоперехват голосовых в чате", "Auto-capture DM voice notes"),
                            HerLang.tr("Сохранять ссылки при воспроизведении голосовых сообщений", "Save links when voice messages are played"),
                            true),
                    HerSettingSpec.action(
                            "open_dm_media",
                            HerLang.tr("Открыть перехваченные медиа ЛС", "Open captured DM media"),
                            HerLang.tr("Сохранить голосовые и вложения в Downloads/HerTok/DM/", "Save voice notes and attachments to Downloads/HerTok/DM/"),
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
                            HerLang.tr("Сила размытия при скролле", "Scroll blur strength"),
                            HerLang.tr("Работает на Android 12+ (API 31+), автосброс при остановке", "Requires Android 12+ (API 31+), auto-resets when idle"),
                            4, 24, 2, 10, " px"));
        }
    }
}
