/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.content.ClipData;
import android.content.ClipboardManager;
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
 * Strips tracking query strings and resolves TikTok short links on copy (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokShareCleaner {
    private static final Pattern SHORT_LINK_RE = Pattern.compile(
            "https?://(?:vm|vt)\\.tiktok\\.com/[^\\s]+|https?://(?:www\\.)?tiktok\\.com/t/[^\\s]+");
    private static final Pattern ANY_URL_RE = Pattern.compile("https?://[^\\s]+");
    private static final ExecutorService EXEC = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HerTokShareCleaner() {}

    public static void setPrimaryClip(ClipboardManager manager, ClipData clip) {
        if (manager == null || clip == null) return;
        try {
            if (!HerTokConfig.isCleanLinks() || clip.getItemCount() != 1) {
                manager.setPrimaryClip(clip);
                return;
            }
            CharSequence cs = clip.getItemAt(0).getText();
            String text = cs == null ? null : cs.toString();
            if (text == null || !text.contains("tiktok.com")) {
                manager.setPrimaryClip(clip);
                return;
            }
            final CharSequence label = clip.getDescription() != null ? clip.getDescription().getLabel() : "";
            if (!SHORT_LINK_RE.matcher(text).find()) {
                String cleaned = cleanLongUrls(text);
                manager.setPrimaryClip(cleaned.equals(text) ? clip : ClipData.newPlainText(label, cleaned));
                return;
            }
            final String original = text;
            EXEC.execute(() -> {
                String result = original;
                try {
                    Matcher m = SHORT_LINK_RE.matcher(original);
                    StringBuffer sb = new StringBuffer();
                    while (m.find()) {
                        String u = trimTrailingPunct(m.group());
                        String resolved = resolveRedirect(u);
                        String clean = resolved != null ? stripQueryAndFragment(resolved) : u;
                        m.appendReplacement(sb, Matcher.quoteReplacement(clean));
                    }
                    m.appendTail(sb);
                    result = cleanLongUrls(sb.toString());
                } catch (Throwable ignored) {
                }
                final ClipData finalClip = result.equals(original) ? clip : ClipData.newPlainText(label, result);
                MAIN.post(() -> {
                    try {
                        manager.setPrimaryClip(finalClip);
                    } catch (Throwable ignored) {
                    }
                });
            });
        } catch (Throwable ignored) {
            try {
                manager.setPrimaryClip(clip);
            } catch (Throwable ignored2) {
            }
        }
    }

    static String cleanLongUrls(String text) {
        Matcher m = ANY_URL_RE.matcher(text);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String raw = m.group();
            String url = trimTrailingPunct(raw);
            String tail = raw.substring(url.length());
            String stripped = isTikTokHost(url) && !SHORT_LINK_RE.matcher(url).matches()
                    ? stripQueryAndFragment(url)
                    : url;
            m.appendReplacement(sb, Matcher.quoteReplacement(stripped + tail));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String stripQueryAndFragment(String url) {
        int q = url.indexOf('?');
        int h = url.indexOf('#');
        int cut = (q >= 0 && h >= 0) ? Math.min(q, h) : Math.max(q, h);
        return cut >= 0 ? url.substring(0, cut) : url;
    }

    private static boolean isTikTokHost(String url) {
        try {
            String host = new URL(url).getHost().toLowerCase(Locale.ROOT);
            return "tiktok.com".equals(host) || host.endsWith(".tiktok.com");
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String trimTrailingPunct(String u) {
        while (!u.isEmpty() && ".,!?)]}\"'>".indexOf(u.charAt(u.length() - 1)) >= 0) {
            u = u.substring(0, u.length() - 1);
        }
        return u;
    }

    private static String resolveRedirect(String urlStr) {
        HttpURLConnection conn = null;
        try {
            String cur = urlStr;
            for (int hop = 0; hop < 5; hop++) {
                conn = (HttpURLConnection) new URL(cur).openConnection();
                conn.setInstanceFollowRedirects(false);
                conn.setConnectTimeout(4000);
                conn.setReadTimeout(4000);
                conn.setRequestMethod("HEAD");
                int code = conn.getResponseCode();
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                conn = null;
                if (code >= 300 && code < 400 && loc != null && loc.startsWith("http")) {
                    cur = loc;
                    if (!SHORT_LINK_RE.matcher(cur).find()) return cur;
                } else {
                    break;
                }
            }
            return cur;
        } catch (Throwable ignored) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
