/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Очистка ссылок TikTok при копировании: разворачивает короткие ссылки vm/vt.tiktok.com
 * и удаляет GET-параметры трекинга через android.net.Uri.
 */
public final class HerTokShareCleaner {
    private static final Pattern LINK_TOKEN = Pattern.compile("https?://[^\\s]+");
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler UI = new Handler(Looper.getMainLooper());

    private HerTokShareCleaner() {}

    public static void setPrimaryClip(ClipboardManager clipboard, ClipData data) {
        if (clipboard == null || data == null) return;
        if (!HerTokConfig.isCleanLinks() || data.getItemCount() != 1) {
            writeClipSafe(clipboard, data);
            return;
        }
        CharSequence rawText = data.getItemAt(0).getText();
        if (rawText == null) {
            writeClipSafe(clipboard, data);
            return;
        }

        final String source = rawText.toString();
        final CharSequence clipLabel = data.getDescription() != null ? data.getDescription().getLabel() : "HerTok";

        if (!containsShortTikTokLink(source)) {
            String sanitized = sanitizeMessageUrls(source);
            writeClipSafe(clipboard, sanitized.equals(source) ? data : ClipData.newPlainText(clipLabel, sanitized));
            return;
        }

        WORKER.execute(() -> {
            String expanded = expandAndClean(source);
            ClipData result = expanded.equals(source) ? data : ClipData.newPlainText(clipLabel, expanded);
            UI.post(() -> writeClipSafe(clipboard, result));
        });
    }

    static String cleanLongUrls(String input) {
        return sanitizeMessageUrls(input);
    }

    private static String expandAndClean(String input) {
        StringBuilder out = new StringBuilder(input.length());
        Matcher matcher = LINK_TOKEN.matcher(input);
        int cursor = 0;
        while (matcher.find()) {
            out.append(input, cursor, matcher.start());
            String token = matcher.group();
            String urlPart = stripEndingPunctuation(token);
            String punct = token.substring(urlPart.length());

            if (isShortHost(Uri.parse(urlPart))) {
                String finalTarget = followLocationHeaders(urlPart);
                if (finalTarget != null && isTikTokDomain(Uri.parse(finalTarget))) {
                    urlPart = dropQueryParams(finalTarget);
                }
            } else if (isTikTokDomain(Uri.parse(urlPart))) {
                urlPart = dropQueryParams(urlPart);
            }
            out.append(urlPart).append(punct);
            cursor = matcher.end();
        }
        out.append(input, cursor, input.length());
        return out.toString();
    }

    private static String sanitizeMessageUrls(String input) {
        if (input == null || input.isEmpty()) return "";
        StringBuilder out = new StringBuilder(input.length());
        Matcher matcher = LINK_TOKEN.matcher(input);
        int cursor = 0;
        while (matcher.find()) {
            out.append(input, cursor, matcher.start());
            String token = matcher.group();
            String urlPart = stripEndingPunctuation(token);
            String punct = token.substring(urlPart.length());
            Uri parsed = Uri.parse(urlPart);
            if (isTikTokDomain(parsed) && !isShortHost(parsed)) {
                urlPart = dropQueryParams(urlPart);
            }
            out.append(urlPart).append(punct);
            cursor = matcher.end();
        }
        out.append(input, cursor, input.length());
        return out.toString();
    }

    private static String dropQueryParams(String url) {
        Uri uri = Uri.parse(url);
        return uri.buildUpon().clearQuery().fragment(null).build().toString();
    }

    private static boolean containsShortTikTokLink(String text) {
        Matcher m = LINK_TOKEN.matcher(text);
        while (m.find()) {
            if (isShortHost(Uri.parse(stripEndingPunctuation(m.group())))) return true;
        }
        return false;
    }

    private static boolean isShortHost(Uri uri) {
        String host = uri != null ? uri.getHost() : null;
        if (host == null) return false;
        String low = host.toLowerCase(Locale.ROOT);
        if ("vm.tiktok.com".equals(low) || "vt.tiktok.com".equals(low)) return true;
        String path = uri.getPath();
        return isTikTokDomain(uri) && path != null && path.startsWith("/t/");
    }

    private static boolean isTikTokDomain(Uri uri) {
        String host = uri != null ? uri.getHost() : null;
        if (host == null) return false;
        String low = host.toLowerCase(Locale.ROOT);
        return "tiktok.com".equals(low) || low.endsWith(".tiktok.com");
    }

    private static String stripEndingPunctuation(String token) {
        int end = token.length();
        while (end > 0) {
            char ch = token.charAt(end - 1);
            if (".,!?)]}\"'>".indexOf(ch) < 0) break;
            end--;
        }
        return token.substring(0, end);
    }

    private static String followLocationHeaders(String initialUrl) {
        String cur = initialUrl;
        for (int step = 0; step < 5; step++) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(cur).openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(3500);
                conn.setReadTimeout(3500);
                conn.setRequestMethod("HEAD");
                int status = conn.getResponseCode();
                if (status < 300 || status >= 400) break;
                String next = conn.getHeaderField("Location");
                if (next == null || !next.startsWith("http")) break;
                cur = next;
                if (!isShortHost(Uri.parse(cur))) return cur;
            } catch (Throwable ignored) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return cur;
    }

    private static void writeClipSafe(ClipboardManager cm, ClipData clip) {
        try {
            cm.setPrimaryClip(clip);
        } catch (Throwable ignored) {
        }
    }
}
