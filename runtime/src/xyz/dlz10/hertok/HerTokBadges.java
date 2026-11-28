/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.os.Handler;
import android.os.Looper;
import com.ss.android.ugc.aweme.profile.model.User;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Community badge & profile lookup client for https://hermax-dihz.vercel.app (@HerMaxs) (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokBadges {
    public static final class BadgeItem {
        public final String id;
        public final String title;
        public final String colorHex;
        public final String description;

        BadgeItem(String id, String title, String colorHex, String description) {
            this.id = id;
            this.title = title;
            this.colorHex = colorHex;
            this.description = description;
        }
    }

    public static final class AccountSnapshot {
        public final String uid;
        public final String handle;
        public final String nickname;

        AccountSnapshot(String uid, String handle, String nickname) {
            this.uid = uid;
            this.handle = handle;
            this.nickname = nickname;
        }
    }

    public interface Callback {
        void onComplete(boolean ok, String statusMessage, List<BadgeItem> badges);
    }

    private static final ExecutorService NET = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private HerTokBadges() {}

    /** Best-effort reflective lookup of current signed-in TikTok user without obfuscated symbols. */
    public static AccountSnapshot resolveCurrentAccount() {
        String uid = HerTokConfig.getString(HerTokConfig.KEY_CUR_UID, "");
        String handle = HerTokConfig.getString(HerTokConfig.KEY_CUR_HANDLE, "");
        String nick = HerTokConfig.getString(HerTokConfig.KEY_CUR_NICK, "");

        try {
            Class<?> svcCls = Class.forName("com.ss.android.ugc.aweme.services.BaseUserService");
            Method factory = svcCls.getMethod("createIUserServicebyMonsterPlugin", boolean.class);
            Object svc = factory.invoke(null, false);
            if (svc != null) {
                Method getCur = svc.getClass().getMethod("getCurrentUser");
                Object uObj = getCur.invoke(svc);
                if (uObj instanceof User) {
                    User u = (User) uObj;
                    if (u.getUid() != null && !u.getUid().isEmpty()) uid = u.getUid();
                    if (u.getUniqueId() != null && !u.getUniqueId().isEmpty()) handle = u.getUniqueId();
                    if (u.getNickname() != null && !u.getNickname().isEmpty()) nick = u.getNickname();
                    HerTokConfig.updateCurrentUser(uid, handle, nick);
                }
            }
        } catch (Throwable ignored) {
        }
        return new AccountSnapshot(uid, handle, nick);
    }

    public static List<BadgeItem> getCachedBadges() {
        String raw = HerTokConfig.getString(HerTokConfig.KEY_BADGES_JSON, "");
        return parseBadges(raw);
    }

    public static void syncBadgesAsync(String queryHandleOrUid, Callback callback) {
        if (!HerTokConfig.isBadgesEnabled()) {
            MAIN.post(() -> callback.onComplete(false, "Бейджи отключены в настройках", Collections.emptyList()));
            return;
        }
        NET.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String base = HerTokConfig.getString(HerTokConfig.KEY_BADGE_SERVER, HerTokConfig.DEFAULT_BADGE_SERVER);
                if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                String q = queryHandleOrUid == null ? "" : queryHandleOrUid.trim();
                String endpoint = base + "/hertok/api/badges";
                if (!q.isEmpty()) {
                    endpoint += "?handle=" + URLEncoder.encode(q, "UTF-8");
                }
                conn = (HttpURLConnection) new URL(endpoint).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(10000);
                conn.setRequestProperty("User-Agent", "HerTokClean/2.0 (@dlz10.xyz)");
                String etag = HerTokConfig.getString(HerTokConfig.KEY_BADGES_ETAG, "");
                if (!etag.isEmpty()) {
                    conn.setRequestProperty("If-None-Match", etag);
                }

                int code = conn.getResponseCode();
                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    List<BadgeItem> cached = getCachedBadges();
                    MAIN.post(() -> callback.onComplete(true, "Кэш актуален (" + cached.size() + ")", cached));
                    return;
                }
                if (code >= 200 && code < 300) {
                    StringBuilder sb = new StringBuilder();
                    try (BufferedReader br = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = br.readLine()) != null) sb.append(line);
                    }
                    String body = sb.toString();
                    String newEtag = conn.getHeaderField("ETag");
                    if (newEtag != null) HerTokConfig.setString(HerTokConfig.KEY_BADGES_ETAG, newEtag);
                    HerTokConfig.setString(HerTokConfig.KEY_BADGES_JSON, body);
                    List<BadgeItem> parsed = parseBadges(body);
                    MAIN.post(() -> callback.onComplete(true, "Синхронизировано: " + parsed.size(), parsed));
                    return;
                }
                List<BadgeItem> cached = getCachedBadges();
                MAIN.post(() -> callback.onComplete(false, "Сервер ответил HTTP " + code, cached));
            } catch (Throwable t) {
                List<BadgeItem> cached = getCachedBadges();
                MAIN.post(() -> callback.onComplete(false, "Офлайн (" + cached.size() + " в кэше)", cached));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    public static List<BadgeItem> parseBadges(String rawJson) {
        if (rawJson == null || rawJson.trim().isEmpty()) {
            return defaultShowcaseBadges();
        }
        try {
            List<BadgeItem> out = new ArrayList<>();
            String trimmed = rawJson.trim();
            JSONArray arr;
            if (trimmed.startsWith("[")) {
                arr = new JSONArray(trimmed);
            } else {
                JSONObject obj = new JSONObject(trimmed);
                arr = obj.optJSONArray("badges");
                if (arr == null) arr = obj.optJSONArray("items");
            }
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject b = arr.optJSONObject(i);
                    if (b == null) continue;
                    String id = b.optString("id", "badge_" + i);
                    String title = b.optString("title", b.optString("label", "HerMax"));
                    String color = b.optString("color", "#8F62E8");
                    String desc = b.optString("description", "");
                    out.add(new BadgeItem(id, title, color, desc));
                }
            }
            return out.isEmpty() ? defaultShowcaseBadges() : out;
        } catch (Throwable ignored) {
            return defaultShowcaseBadges();
        }
    }

    private static List<BadgeItem> defaultShowcaseBadges() {
        List<BadgeItem> list = new ArrayList<>();
        list.add(new BadgeItem("hertok_clean", "HerTok Clean", "#8F62E8", "Официальная сборка @dlz10.xyz (All Rights Reserved)"));
        list.add(new BadgeItem("hermax_sync", "@HerMaxs", "#C79EFF", "Интеграция с hermax-dihz.vercel.app"));
        return list;
    }
}
