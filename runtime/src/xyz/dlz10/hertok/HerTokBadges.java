/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.method.MovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import com.ss.android.ugc.aweme.profile.model.User;
import com.ss.android.ugc.profile.platform.base.data.UserProfileInfo;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Cryptographically-verified 32-badge cloud system, promo/deep-link redeemer,
 * clickable inline badge inspector, and community profile styles (/styles) for HerTok.
 */
public final class HerTokBadges {
    public static final int BADGE_COUNT = 32;
    public static final long MASK_SUPPORTER = 1L << 5;

    public static final String[] BADGE_CODES = {
        "owner", "verified", "hertok", "friend", "vip", "supporter", "dev", "designer",
        "og", "beta", "donor_gold", "fire", "music", "kitty", "moon", "spark",
        "rocket", "bug_hunter", "moderator", "hermax", "lightning", "ghost", "infinity", "angel",
        "devil", "cherry", "cyber", "creator_media", "legend", "snowflake", "clover", "cosmic"
    };

    public static final String[] BADGE_TITLES = {
        "Создатель", "Верификация", "HerTok", "Друг", "VIP", "Саппортер", "Разработчик", "Дизайнер",
        "OG / Первопроходец", "Бета-тестер", "Меценат", "Огонёк", "Меломан", "Китик", "Ночной", "Искра",
        "Ракета", "Охотник за багами", "Модератор", "HerMax", "Молния", "Призрак", "Вечность", "Ангел",
        "Демон", "Вишня", "Кибер", "Автор контента", "Легенда", "Снежинка", "Удача", "Космос"
    };

    public static final String[] BADGE_DESCRIPTIONS = {
        "Основатель и владелец проекта HerTok",
        "Подтверждённый аккаунт сообщества",
        "Участник официальной сборки HerTok",
        "Близкий друг команды проекта",
        "Особый VIP-статус в экосистеме",
        "Поддержал развитие HerTok донатом",
        "Участвовал в разработке и улучшении кода",
        "Создавал темы, цвета и оформление",
        "Один из самых первых пользователей HerTok",
        "Тестировал ранние сборки и искал недочёты",
        "Крупный вклад и поддержка проекта",
        "Мастер длинных серий и активности в ЛС",
        "Особый музыкальный вайб и подборки",
        "Симпатия и любимец комьюнити",
        "Ночной зритель и ценитель AMOLED-темы",
        "За яркие идеи и вдохновение",
        "Помог продвинуть и раскрутить HerTok",
        "Нашёл и помог исправить важные баги",
        "Следит за порядком в сообществе",
        "Участник экосистемы HerMax / HerGram",
        "Молниеносная активность и реакция",
        "Мастер приватности и режима призрака",
        "Бессрочный символ верности проекту",
        "Всегда помогает другим пользователям",
        "Харизма, характер и дерзкий стиль",
        "Нежная эстетика и стиль",
        "Цифровой энтузиаст и гик-культура",
        "Создаёт крутой контент и клипы",
        "Легендарный статус за заслуги",
        "Редкий сезонный / зимний знак",
        "Счастливый обладатель редкого кода",
        "Редкий космический статус HerTok"
    };

    public static final String[] BADGE_COLORS = {
        "#F59E0B", "#20D5EC", "#8F62E8", "#FBBF24", "#EC4899", "#FF6B8B", "#38BDF8", "#FB7185",
        "#A855F7", "#34D399", "#F59E0B", "#FF5722", "#10B981", "#F472B6", "#818CF8", "#C084FC",
        "#60A5FA", "#22C55E", "#0EA5E9", "#7C3AED", "#EAB308", "#94A3B8", "#2DD4BF", "#FDE047",
        "#EF4444", "#FB7185", "#06B6D4", "#F43F5E", "#D97706", "#67E8F9", "#4ADE80", "#8B5CF6"
    };

    // Public ECDSA P-256 verification key ONLY (issuance happens exclusively on owner PC)
    private static final String PUBLIC_KEY_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEZD7PwmSICPgE5hWgfvL0R1/UE7g5PnQ4k5onK2gve8NbGa8Ynp46Rw7LV2qiKj7pqgiwCK+x749abQq22Fd1DQ==";

    private static final long AUTO_SYNC_INTERVAL_MS = 60_000L;
    private static final long RESUME_MIN_GAP_MS = 28_000L;

    // Session-scoped randomized PUA range for all 32 badges
    private static final char MARK_FIRST = (char) (0xE120 + new Random().nextInt(0x0A00));
    private static final char MARK_LAST = (char) (MARK_FIRST + BADGE_COUNT - 1);

    private static final ExecutorService NET = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean INIT_DONE = new AtomicBoolean(false);
    private static final AtomicBoolean AUTO_LOOP_STARTED = new AtomicBoolean(false);
    private static final AtomicBoolean SYNC_IN_FLIGHT = new AtomicBoolean(false);

    private static final ConcurrentHashMap<String, GrantRecord> LIVE_GRANTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, StyleRecord> LIVE_STYLES = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> HANDLE_TO_UID = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> UID_TO_HANDLE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, String> NICK_TO_UID = new ConcurrentHashMap<>();
    private static final CopyOnWriteArrayList<WeakReference<TextView>> TRACKED_VIEWS = new CopyOnWriteArrayList<>();

    private static volatile PublicKey sPublicKey;
    private static volatile long sLastSyncMs = 0L;
    private static volatile String sLastSyncSummary = "Ожидание синхронизации...";

    private static final int TAG_RAW_NICK = 0x7A104401;
    private static final int TAG_APPLIED_SIG = 0x7A104402;
    private static final int TAG_BOUND_UID = 0x7A104403;
    private static final int TAG_TAP_GUARD = 0x7A104404;

    public static final class GrantRecord {
        public final String uid;
        public final String handle;
        public final long mask;
        public final long timestampSec;
        public final String label;
        public final String colorHex;
        public final String sig;
        public final String sourceTag;

        GrantRecord(String uid, String handle, long mask, long ts, String label, String colorHex, String sig, String sourceTag) {
            this.uid = uid;
            this.handle = handle == null ? "" : handle;
            this.mask = mask;
            this.timestampSec = ts;
            this.label = label == null ? "" : label;
            this.colorHex = colorHex == null ? "" : colorHex;
            this.sig = sig == null ? "" : sig;
            this.sourceTag = sourceTag == null ? "Выдан в облаке HerTok" : sourceTag;
        }
    }

    public static final class StyleRecord {
        public final String uid;
        public final String handle;
        public final String nickFont;
        public final String nickColor;
        public final String frame;
        public final String frameColor;
        public final String vibe;
        public final long ts;

        StyleRecord(String uid, String handle, String nickFont, String nickColor, String frame, String frameColor, String vibe, long ts) {
            this.uid = uid;
            this.handle = handle == null ? "" : handle;
            this.nickFont = nickFont == null ? "normal" : nickFont;
            this.nickColor = nickColor == null ? "" : nickColor;
            this.frame = frame == null ? "none" : frame;
            this.frameColor = frameColor == null ? "theme" : frameColor;
            this.vibe = vibe == null ? "" : vibe;
            this.ts = ts;
        }
    }

    public static final class BadgeItem {
        public final int index;
        public final long bit;
        public final String id;
        public final String title;
        public final String colorHex;
        public final String description;

        BadgeItem(int index, long bit, String id, String title, String colorHex, String description) {
            this.index = index;
            this.bit = bit;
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

    public interface PushCallback {
        void onResult(boolean ok, String message, String resolvedUid);
    }

    private HerTokBadges() {}

    public static void initAndStartAutoSync(Context ctx) {
        if (ctx != null) HerTokConfig.init(ctx);
        ensureLoaded();
        if (AUTO_LOOP_STARTED.compareAndSet(false, true)) {
            MAIN.postDelayed(AUTO_SYNC_TICK, 1500L);
        }
    }

    private static final Runnable AUTO_SYNC_TICK = new Runnable() {
        @Override
        public void run() {
            try {
                if (HerTokProvider.getTopActivity() != null || LIVE_GRANTS.isEmpty()) {
                    syncIfDue();
                }
            } catch (Throwable ignored) {
            }
            long delay = HerTokConfig.isWeakPhoneMode() ? 120_000L : AUTO_SYNC_INTERVAL_MS;
            MAIN.postDelayed(this, delay);
        }
    };

    public static void ensureLoaded() {
        if (!INIT_DONE.compareAndSet(false, true)) return;
        try {
            String raw = HerTokConfig.getString(HerTokConfig.KEY_BADGES_CACHE, "");
            if (!raw.isEmpty()) {
                applyCombinedCache(raw, false);
            }
            String tsStr = HerTokConfig.getString(HerTokConfig.KEY_BADGES_SYNC_TS, "0");
            try {
                sLastSyncMs = Long.parseLong(tsStr);
            } catch (Throwable ignored) {
            }
            if (!LIVE_GRANTS.isEmpty()) {
                sLastSyncSummary = "В кэше: " + activeHoldersCount() + " акк.";
            }
        } catch (Throwable ignored) {
        }
    }

    public static void syncIfDue() {
        ensureLoaded();
        if (!HerTokConfig.isBadgesEnabled()) return;
        long now = System.currentTimeMillis();
        long minGap = HerTokConfig.isWeakPhoneMode() ? 90_000L : RESUME_MIN_GAP_MS;
        if (sLastSyncMs <= 0L || (now - sLastSyncMs) >= minGap) {
            syncFromCloudAsync(false, null);
        }
    }

    public static void syncBadgesAsync(String queryHandleOrUid, Callback callback) {
        syncFromCloudAsync(true, (ok, msg, list) -> {
            if (callback == null) return;
            callback.onComplete(ok, msg, getBadgeItemsForTarget(queryHandleOrUid));
        });
    }

    public static void syncFromCloudAsync(boolean force, Callback callback) {
        ensureLoaded();
        if (!HerTokConfig.isBadgesEnabled()) {
            if (callback != null) {
                MAIN.post(() -> callback.onComplete(false, "Значки отключены в настройках", Collections.emptyList()));
            }
            return;
        }
        if (!force && !SYNC_IN_FLIGHT.compareAndSet(false, true)) return;
        if (force) SYNC_IN_FLIGHT.set(true);

        NET.execute(() -> {
            try {
                String base = getRtdbBase();
                String grantsRaw = httpGetText(base + "/grants.json");
                String vmetaRaw = httpGetText(base + "/vmeta.json");
                String vclaimsRaw = httpGetText(base + "/vclaims.json");
                String stylesRaw = httpGetText(base + "/styles.json");

                sLastSyncMs = System.currentTimeMillis();
                HerTokConfig.setString(HerTokConfig.KEY_BADGES_SYNC_TS, String.valueOf(sLastSyncMs));

                if (grantsRaw == null && vmetaRaw == null && stylesRaw == null) {
                    sLastSyncSummary = "Офлайн · в кэше: " + activeHoldersCount();
                    if (callback != null) {
                        MAIN.post(() -> callback.onComplete(false, sLastSyncSummary, getCachedBadges()));
                    }
                    return;
                }

                JSONObject cacheObj = new JSONObject();
                cacheObj.put("g", parseObjectSafe(grantsRaw));
                cacheObj.put("vm", parseObjectSafe(vmetaRaw));
                cacheObj.put("vc", parseObjectSafe(vclaimsRaw));
                cacheObj.put("st", parseObjectSafe(stylesRaw));
                HerTokConfig.setString(HerTokConfig.KEY_BADGES_CACHE, cacheObj.toString());

                boolean changed = applyCombinedCacheObject(cacheObj, true);
                sLastSyncSummary = "Синк ОК · " + activeHoldersCount() + " акк. (" + formatClock(sLastSyncMs) + ")";
                if (changed) {
                    MAIN.post(HerTokBadges::refreshTrackedViews);
                }
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(true, sLastSyncSummary, getCachedBadges()));
                }
            } catch (Throwable t) {
                sLastSyncSummary = "Офлайн · в кэше: " + activeHoldersCount();
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(false, sLastSyncSummary, getCachedBadges()));
                }
            } finally {
                SYNC_IN_FLIGHT.set(false);
            }
        });
    }

    public static void publishOwnStyleAsync(PushCallback callback) {
        AccountSnapshot me = resolveCurrentAccount();
        String uid = me.uid != null ? me.uid.trim() : "";
        if (uid.isEmpty() || "0".equals(uid)) {
            if (callback != null) MAIN.post(() -> callback.onResult(false, "Открой свой профиль TikTok один раз", ""));
            return;
        }
        final String handle = me.handle == null ? "" : me.handle.trim();
        final String font = HerTokConfig.getProfNickFont();
        final String nickColor = HerTokConfig.getProfNickColor();
        final String frame = HerTokConfig.getProfFrame();
        final String frameColor = HerTokConfig.getProfFrameColor();
        final String vibe = HerTokConfig.getProfVibe();
        final long ts = System.currentTimeMillis() / 1000L;

        LIVE_STYLES.put(uid, new StyleRecord(uid, handle, font, nickColor, frame, frameColor, vibe, ts));
        MAIN.post(HerTokBadges::refreshTrackedViews);

        NET.execute(() -> {
            try {
                JSONObject body = new JSONObject();
                body.put("t", ts);
                body.put("fr", frame);
                body.put("fc", frameColor);
                body.put("nf", font);
                if (!nickColor.isEmpty()) body.put("nc", nickColor);
                if (!vibe.isEmpty()) body.put("v", vibe.length() > 48 ? vibe.substring(0, 48) : vibe);
                if (!handle.isEmpty()) body.put("h", handle);
                int code = httpPutJson(getRtdbBase() + "/styles/" + URLEncoder.encode(uid, "UTF-8") + ".json", body.toString());
                if (callback != null) {
                    MAIN.post(() -> callback.onResult(code >= 200 && code < 300,
                            code >= 200 && code < 300 ? "Стиль профиля обновлён в облаке" : "HTTP " + code, uid));
                }
            } catch (Throwable t) {
                if (callback != null) MAIN.post(() -> callback.onResult(false, "Ошибка сети: " + t.getMessage(), uid));
            }
        });
    }

    private static String getRtdbBase() {
        String base = HerTokConfig.getString(HerTokConfig.KEY_BADGE_SERVER, HerTokConfig.RTDB_BASE);
        if (base.isEmpty() || base.contains("vercel.app")) {
            base = HerTokConfig.RTDB_BASE;
        }
        if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        return base;
    }

    private static String httpGetText(String endpoint) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setConnectTimeout(7500);
            conn.setReadTimeout(9500);
            conn.setRequestProperty("User-Agent", "HerTok/2.1 (@dlz10.xyz)");
            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                return sb.toString();
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private static int httpPutJson(String urlStr, String jsonBody) throws Exception {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("PUT");
            conn.setDoOutput(true);
            conn.setConnectTimeout(9000);
            conn.setReadTimeout(11000);
            conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            byte[] outBytes = jsonBody.getBytes(StandardCharsets.UTF_8);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(outBytes);
            }
            return conn.getResponseCode();
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    private static JSONObject parseObjectSafe(String raw) {
        if (raw == null) return new JSONObject();
        String tr = raw.trim();
        if (tr.isEmpty() || "null".equals(tr) || !tr.startsWith("{")) return new JSONObject();
        try {
            return new JSONObject(tr);
        } catch (Throwable ignored) {
            return new JSONObject();
        }
    }

    private static boolean applyCombinedCache(String rawJson, boolean trackDiff) {
        if (rawJson == null || rawJson.trim().isEmpty()) return false;
        try {
            JSONObject obj = new JSONObject(rawJson.trim());
            if (obj.has("g") || obj.has("vm") || obj.has("vc") || obj.has("st")) {
                return applyCombinedCacheObject(obj, trackDiff);
            }
            JSONObject wrap = new JSONObject();
            wrap.put("g", obj);
            return applyCombinedCacheObject(wrap, trackDiff);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean applyCombinedCacheObject(JSONObject bundle, boolean trackDiff) {
        try {
            Map<String, GrantRecord> verified = new LinkedHashMap<>();

            // 1. Direct grants signed by owner PC tool
            JSONObject grantsObj = bundle.optJSONObject("g");
            if (grantsObj != null) {
                Iterator<String> keys = grantsObj.keys();
                while (keys.hasNext()) {
                    String uid = keys.next();
                    if (uid == null || uid.trim().isEmpty()) continue;
                    JSONObject obj = grantsObj.optJSONObject(uid);
                    if (obj == null) continue;
                    long mask = obj.optLong("m", 0L);
                    long ts = obj.optLong("t", 0L);
                    String handle = obj.optString("h", "");
                    String label = obj.optString("lb", "");
                    String color = obj.optString("cl", "");
                    String sig = obj.optString("sig", "");
                    if (!verifyGrantSignature(uid, mask, ts, label, color, sig)) continue;
                    verified.put(uid, new GrantRecord(uid, handle, mask, ts, label, color, sig, "Выдан напрямую админом HerTok"));
                    if (!handle.isEmpty()) observeHandleUid(handle, uid);
                }
            }

            // 2. Promo codes / invite links claims
            JSONObject vmetaObj = bundle.optJSONObject("vm");
            JSONObject vclaimsObj = bundle.optJSONObject("vc");
            if (vmetaObj != null && vclaimsObj != null) {
                Iterator<String> cids = vmetaObj.keys();
                while (cids.hasNext()) {
                    String cid = cids.next();
                    JSONObject meta = vmetaObj.optJSONObject(cid);
                    if (meta == null) continue;
                    long vMask = meta.optLong("m", 0L);
                    int vMax = meta.optInt("max", 0);
                    long vTs = meta.optLong("t", 0L);
                    String vLb = meta.optString("lb", "");
                    String vCl = meta.optString("cl", "");
                    String vSig = meta.optString("sig", "");
                    if (vMask <= 0L || vMax <= 0 || !verifyVoucherSignature(cid, vMask, vMax, vTs, vLb, vCl, vSig)) {
                        continue;
                    }
                    JSONObject claimHolder = vclaimsObj.optJSONObject(cid);
                    if (claimHolder == null) continue;
                    Object slotsRaw = claimHolder.opt("s");
                    for (int slot = 0; slot < vMax; slot++) {
                        JSONObject slotObj = null;
                        if (slotsRaw instanceof JSONObject) {
                            slotObj = ((JSONObject) slotsRaw).optJSONObject(String.valueOf(slot));
                        } else if (slotsRaw instanceof JSONArray) {
                            slotObj = ((JSONArray) slotsRaw).optJSONObject(slot);
                        }
                        if (slotObj == null) continue;
                        String uid = slotObj.optString("u", "").trim();
                        if (uid.isEmpty()) continue;
                        String handle = slotObj.optString("h", "");
                        long claimTs = slotObj.optLong("t", vTs);
                        if (!handle.isEmpty()) observeHandleUid(handle, uid);

                        GrantRecord existing = verified.get(uid);
                        if (existing == null) {
                            verified.put(uid, new GrantRecord(uid, handle, vMask, claimTs, vLb, vCl, vSig, "Активирован по коду/ссылке"));
                        } else if (existing.mask > 0L) {
                            String mergedHandle = existing.handle.isEmpty() ? handle : existing.handle;
                            String mergedLb = existing.label.isEmpty() ? vLb : existing.label;
                            String mergedCl = existing.colorHex.isEmpty() ? vCl : existing.colorHex;
                            verified.put(uid, new GrantRecord(
                                    uid,
                                    mergedHandle,
                                    existing.mask | vMask,
                                    Math.max(existing.timestampSec, claimTs),
                                    mergedLb,
                                    mergedCl,
                                    existing.sig,
                                    existing.sourceTag + " + код"));
                        }
                    }
                }
            }

            // 3. Community public profile styles (frames, fonts, vibe status)
            JSONObject stylesObj = bundle.optJSONObject("st");
            boolean styleChanged = false;
            if (stylesObj != null) {
                Map<String, StyleRecord> parsedStyles = new LinkedHashMap<>();
                Iterator<String> sk = stylesObj.keys();
                while (sk.hasNext()) {
                    String uid = sk.next();
                    JSONObject o = stylesObj.optJSONObject(uid);
                    if (o == null || uid == null || uid.trim().isEmpty()) continue;
                    String h = o.optString("h", "");
                    if (!h.isEmpty()) observeHandleUid(h, uid);
                    parsedStyles.put(uid, new StyleRecord(
                            uid, h,
                            o.optString("nf", "normal"),
                            o.optString("nc", ""),
                            o.optString("fr", "none"),
                            o.optString("fc", "theme"),
                            o.optString("v", ""),
                            o.optLong("t", 0L)));
                }
                styleChanged = LIVE_STYLES.size() != parsedStyles.size();
                LIVE_STYLES.clear();
                LIVE_STYLES.putAll(parsedStyles);
            }

            boolean changed = styleChanged || !grantsEqual(LIVE_GRANTS, verified);
            if (trackDiff || !verified.isEmpty()) {
                LIVE_GRANTS.clear();
                LIVE_GRANTS.putAll(verified);
            }
            return changed;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean grantsEqual(Map<String, GrantRecord> a, Map<String, GrantRecord> b) {
        if (a.size() != b.size()) return false;
        for (Map.Entry<String, GrantRecord> e : a.entrySet()) {
            GrantRecord other = b.get(e.getKey());
            GrantRecord mine = e.getValue();
            if (other == null || other.mask != mine.mask || other.timestampSec != mine.timestampSec
                    || !mine.label.equals(other.label) || !mine.colorHex.equals(other.colorHex)) {
                return false;
            }
        }
        return true;
    }

    // ---- Observations & Lookups ----

    public static void observeAccount(String uid, String handle, String nick) {
        if (uid == null || uid.isEmpty()) return;
        observeHandleUid(handle, uid);
        String cleanNick = stripMarkers(nick);
        if (cleanNick != null && !cleanNick.trim().isEmpty()) {
            NICK_TO_UID.put(cleanNick.trim(), uid);
        }
    }

    public static void observeHandleUid(String handle, String uid) {
        if (handle == null || uid == null) return;
        String cleanHandle = handle.trim();
        if (cleanHandle.startsWith("@")) cleanHandle = cleanHandle.substring(1);
        String cleanUid = uid.trim();
        if (cleanHandle.isEmpty() || cleanUid.isEmpty() || "0".equals(cleanUid)) return;
        HANDLE_TO_UID.put(cleanHandle.toLowerCase(Locale.US), cleanUid);
        UID_TO_HANDLE.put(cleanUid, cleanHandle);
    }

    public static String lookupHandleByUid(String uid) {
        return uid == null ? null : UID_TO_HANDLE.get(uid);
    }

    public static Map<String, String> snapshotKnownContacts() {
        return new LinkedHashMap<>(UID_TO_HANDLE);
    }

    public static StyleRecord getStyleForUid(String uid) {
        if (uid == null || uid.isEmpty()) return null;
        return LIVE_STYLES.get(uid.trim());
    }

    public static GrantRecord getValidGrant(String uid) {
        ensureLoaded();
        if (uid == null || uid.isEmpty()) return null;
        GrantRecord rec = LIVE_GRANTS.get(uid.trim());
        if (rec == null || rec.mask <= 0L) return null;
        return rec;
    }

    public static GrantRecord getValidGrantByTarget(String uidOrHandle) {
        ensureLoaded();
        if (uidOrHandle == null) return null;
        String q = uidOrHandle.trim();
        if (q.isEmpty()) return null;
        if (q.startsWith("@")) q = q.substring(1);
        GrantRecord direct = LIVE_GRANTS.get(q);
        if (direct != null && direct.mask > 0L) return direct;
        String mapped = HANDLE_TO_UID.get(q.toLowerCase(Locale.US));
        if (mapped != null) {
            GrantRecord byHandle = LIVE_GRANTS.get(mapped);
            if (byHandle != null && byHandle.mask > 0L) return byHandle;
        }
        return null;
    }

    public static List<GrantRecord> getAllActiveGrants() {
        ensureLoaded();
        List<GrantRecord> list = new ArrayList<>();
        for (GrantRecord r : LIVE_GRANTS.values()) {
            if (r != null && r.mask > 0L) list.add(r);
        }
        Collections.sort(list, Comparator.comparingLong((GrantRecord a) -> a.timestampSec).reversed());
        return list;
    }

    public static int activeHoldersCount() {
        int c = 0;
        for (GrantRecord r : LIVE_GRANTS.values()) {
            if (r != null && r.mask > 0L) c++;
        }
        return c;
    }

    public static String getLastSyncSummary() {
        ensureLoaded();
        return sLastSyncSummary;
    }

    public static List<BadgeItem> getBadgeItemsForTarget(String uidOrHandle) {
        GrantRecord g = getValidGrantByTarget(uidOrHandle);
        if (g == null) return Collections.emptyList();
        return grantToBadgeItems(g);
    }

    public static List<BadgeItem> getAllCatalogBadges() {
        List<BadgeItem> out = new ArrayList<>(BADGE_COUNT);
        for (int i = 0; i < BADGE_COUNT; i++) {
            out.add(new BadgeItem(i, 1L << i, BADGE_CODES[i], BADGE_TITLES[i], BADGE_COLORS[i], BADGE_DESCRIPTIONS[i]));
        }
        return out;
    }

    public static List<BadgeItem> getCachedBadges() {
        AccountSnapshot snap = resolveCurrentAccount();
        if (snap.uid != null && !snap.uid.isEmpty()) {
            List<BadgeItem> mine = getBadgeItemsForTarget(snap.uid);
            if (!mine.isEmpty()) return mine;
        }
        return getAllCatalogBadges();
    }

    public static List<BadgeItem> grantToBadgeItems(GrantRecord g) {
        List<BadgeItem> out = new ArrayList<>();
        if (g == null) return out;
        for (int i = 0; i < BADGE_COUNT; i++) {
            long bit = 1L << i;
            if ((g.mask & bit) != 0L) {
                String color = !g.colorHex.isEmpty() ? g.colorHex : BADGE_COLORS[i];
                out.add(new BadgeItem(i, bit, BADGE_CODES[i], BADGE_TITLES[i], color, BADGE_DESCRIPTIONS[i]));
            }
        }
        return out;
    }

    public static String formatMaskRussian(long mask) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < BADGE_COUNT; i++) {
            if ((mask & (1L << i)) != 0L) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(BADGE_TITLES[i]);
            }
        }
        return sb.length() == 0 ? "нет значков" : sb.toString();
    }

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
                    String cleanNick = stripMarkers(u.getNickname());
                    if (cleanNick != null && !cleanNick.isEmpty()) nick = cleanNick;
                    HerTokConfig.updateCurrentUser(uid, null, handle, nick, null);
                    observeAccount(uid, handle, nick);
                }
            }
        } catch (Throwable ignored) {
        }
        return new AccountSnapshot(uid, handle, nick);
    }

    // ---- Model Nickname Decoration ----

    public static String decorateUserNickname(User u, String raw) {
        if (u == null || raw == null) return raw;
        try {
            String uid = u.getUid();
            String handle = u.getUniqueId();
            observeAccount(uid, handle, raw);
            return decorateNickname(raw, uid, handle);
        } catch (Throwable ignored) {
            return raw;
        }
    }

    public static String decorateProfileNickname(UserProfileInfo info, String raw) {
        if (info == null || raw == null) return raw;
        try {
            String uid = info.getUid();
            String handle = info.getUsername();
            observeAccount(uid, handle, raw);
            return decorateNickname(raw, uid, handle);
        } catch (Throwable ignored) {
            return raw;
        }
    }

    public static String decorateContactNickname(Object contact, String raw) {
        if (contact == null || raw == null) return raw;
        try {
            String uid = invokeStringGetter(contact, "getUid");
            String handle = invokeStringGetter(contact, "getUniqueId");
            if (handle == null || handle.isEmpty()) handle = invokeStringGetter(contact, "getDisplayId");
            observeAccount(uid, handle, raw);
            return decorateNickname(raw, uid, handle);
        } catch (Throwable ignored) {
            return raw;
        }
    }

    private static String invokeStringGetter(Object obj, String methodName) {
        try {
            Method m = obj.getClass().getMethod(methodName);
            Object res = m.invoke(obj);
            return res instanceof String ? (String) res : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static String decorateNickname(String raw, String uid, String handle) {
        if (raw == null || raw.isEmpty()) return raw;
        String clean = stripMarkers(raw);
        if (!HerTokConfig.isBadgesEnabled()) return clean;
        String resolvedUid = uid;
        if ((resolvedUid == null || resolvedUid.isEmpty()) && handle != null && !handle.isEmpty()) {
            String h = handle.startsWith("@") ? handle.substring(1) : handle;
            resolvedUid = HANDLE_TO_UID.get(h.toLowerCase(Locale.US));
        }
        if (resolvedUid == null || resolvedUid.isEmpty()) return clean;
        NICK_TO_UID.put(clean.trim(), resolvedUid);
        GrantRecord g = getValidGrant(resolvedUid);
        if (g == null || g.mask <= 0L) return clean;

        StringBuilder sb = new StringBuilder(clean.length() + 8);
        sb.append(clean);
        for (int i = 0; i < BADGE_COUNT; i++) {
            if ((g.mask & (1L << i)) != 0L) {
                sb.append((char) (MARK_FIRST + i));
            }
        }
        return sb.toString();
    }

    public static String stripMarkers(String s) {
        if (s == null || s.isEmpty()) return s;
        boolean hasPua = false;
        int len = s.length();
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c >= 0xE000 && c <= 0xF8FF) {
                hasPua = true;
                break;
            }
        }
        if (!hasPua) return s;
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c < 0xE000 || c > 0xF8FF) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean containsSessionMarker(CharSequence cs) {
        if (cs == null) return false;
        int len = cs.length();
        for (int i = 0; i < len; i++) {
            char c = cs.charAt(i);
            if (c >= MARK_FIRST && c <= MARK_LAST) return true;
        }
        return false;
    }

    // ---- Inline TextView / TuxTextView Span + Accurate Badge Click Interceptor ----

    public static CharSequence processText(Object viewObj, CharSequence input) {
        if (input == null || !(viewObj instanceof TextView)) return input;
        TextView tv = (TextView) viewObj;

        if (tv instanceof EditText) {
            return containsSessionMarker(input) ? stripMarkers(input.toString()) : input;
        }

        boolean hasBadges = containsSessionMarker(input);
        if (!hasBadges) {
            // Also check if plain nickname belongs to a user with custom HerTok cloud style
            String trimmed = input.toString().trim();
            if (!trimmed.isEmpty() && trimmed.length() <= 40) {
                String uid = NICK_TO_UID.get(trimmed);
                if (uid != null && LIVE_STYLES.containsKey(uid)) {
                    return applyStyleToPlainNick(tv, input, uid);
                }
            }
            return input;
        }
        if (input instanceof Spanned && alreadyHasBadgeSpan((Spanned) input)) {
            return input;
        }

        try {
            tv.setTag(TAG_RAW_NICK, input.toString());
            trackView(tv);
            return buildBadgedSpannable(tv, input);
        } catch (Throwable ignored) {
            return stripMarkers(input.toString());
        }
    }

    private static CharSequence applyStyleToPlainNick(TextView tv, CharSequence source, String uid) {
        StyleRecord st = LIVE_STYLES.get(uid);
        if (st == null) return source;
        SpannableStringBuilder ssb = new SpannableStringBuilder(source);
        applyFontAndColor(ssb, 0, ssb.length(), st);
        return ssb;
    }

    private static boolean alreadyHasBadgeSpan(Spanned sp) {
        try {
            ImageSpan[] spans = sp.getSpans(0, sp.length(), ImageSpan.class);
            if (spans != null) {
                for (ImageSpan s : spans) {
                    if (s.getDrawable() instanceof BadgeGlyphDrawable) return true;
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static SpannableStringBuilder buildBadgedSpannable(TextView tv, CharSequence source) {
        String raw = source.toString();
        String cleanText = stripMarkers(raw).trim();
        String uid = NICK_TO_UID.get(cleanText);
        if (uid == null) {
            Object oldUid = tv.getTag(TAG_BOUND_UID);
            if (oldUid instanceof String) uid = (String) oldUid;
        }
        if (uid != null) {
            tv.setTag(TAG_BOUND_UID, uid);
        }
        final String targetUid = uid;
        final GrantRecord rec = targetUid != null ? getValidGrant(targetUid) : null;
        final StyleRecord st = targetUid != null ? LIVE_STYLES.get(targetUid) : null;
        tv.setTag(TAG_APPLIED_SIG, rec != null ? (rec.mask + ":" + rec.colorHex + ":" + rec.label) : "");

        SpannableStringBuilder ssb = new SpannableStringBuilder(source);
        int nameEnd = raw.length();
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= MARK_FIRST && c <= MARK_LAST) {
                nameEnd = i;
                break;
            }
        }
        if (st != null && nameEnd > 0) {
            applyFontAndColor(ssb, 0, nameEnd, st);
        }

        float pxSize = tv.getTextSize();
        int iconSize = Math.max(24, Math.round(pxSize * 0.94f));
        float density = tv.getResources().getDisplayMetrics().density;
        int gapPx = Math.max(2, Math.round(2.5f * density));

        for (int i = 0; i < ssb.length(); i++) {
            char c = ssb.charAt(i);
            if (c >= MARK_FIRST && c <= MARK_LAST) {
                final int idx = c - MARK_FIRST;
                String customHex = rec != null ? rec.colorHex : "";
                BadgeGlyphDrawable drawable = new BadgeGlyphDrawable(idx, customHex, iconSize, gapPx);
                drawable.setBounds(0, 0, iconSize + gapPx, iconSize);
                ImageSpan imgSpan = new ImageSpan(drawable, DynamicDrawableSpan.ALIGN_CENTER);
                ssb.setSpan(imgSpan, i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                if (targetUid != null) {
                    ssb.setSpan(new BadgeClickSpan(targetUid, cleanText, idx), i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }

        if (targetUid != null) {
            installBadgeTapInterceptor(tv);
        }
        return ssb;
    }

    private static void applyFontAndColor(SpannableStringBuilder ssb, int start, int end, StyleRecord st) {
        if (start >= end || st == null) return;
        if (!st.nickColor.isEmpty()) {
            int col = parseColorSafe(st.nickColor, 0);
            if (col != 0) ssb.setSpan(new ForegroundColorSpan(col), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if ("mono".equals(st.nickFont)) {
            ssb.setSpan(new TypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if ("serif".equals(st.nickFont)) {
            ssb.setSpan(new TypefaceSpan("serif"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if ("bold".equals(st.nickFont) || "soft".equals(st.nickFont)) {
            ssb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }

    private static final class BadgeClickSpan extends ClickableSpan {
        final String targetUid;
        final String displayName;
        final int tappedIdx;

        BadgeClickSpan(String targetUid, String displayName, int tappedIdx) {
            this.targetUid = targetUid;
            this.displayName = displayName;
            this.tappedIdx = tappedIdx;
        }

        @Override
        public void onClick(View widget) {
            showHolderDialog(widget.getContext(), targetUid, displayName, tappedIdx);
        }

        @Override
        public void updateDrawState(TextPaint ds) {
        }
    }

    private static void trackView(TextView tv) {
        int cap = HerTokConfig.isWeakPhoneMode() ? 60 : 160;
        for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
            TextView existing = TRACKED_VIEWS.get(i).get();
            if (existing == null) TRACKED_VIEWS.remove(i);
            else if (existing == tv) return;
        }
        if (TRACKED_VIEWS.size() > cap) TRACKED_VIEWS.remove(0);
        TRACKED_VIEWS.add(new WeakReference<>(tv));
    }

    private static void refreshTrackedViews() {
        for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
            TextView tv = TRACKED_VIEWS.get(i).get();
            if (tv == null || !tv.isAttachedToWindow()) {
                if (tv == null) TRACKED_VIEWS.remove(i);
                continue;
            }
            Object uidTag = tv.getTag(TAG_BOUND_UID);
            Object rawTag = tv.getTag(TAG_RAW_NICK);
            if (!(uidTag instanceof String) || !(rawTag instanceof String)) continue;
            String clean = stripMarkers((String) rawTag);
            String refreshed = decorateNickname(clean, (String) uidTag, UID_TO_HANDLE.get(uidTag));
            if (containsSessionMarker(refreshed)) {
                tv.setText(buildBadgedSpannable(tv, refreshed));
            } else {
                tv.setText(clean);
            }
        }
    }

    /**
     * Installs both MovementMethod and an accurate OnTouchListener guard so clicking directly
     * on a badge glyph intercepts before TextView.OnClickListener opens a TikTok profile, while
     * tapping on username text passes through untouched.
     */
    private static void installBadgeTapInterceptor(TextView tv) {
        MovementMethod current = tv.getMovementMethod();
        if (!(current instanceof BadgeTouchMovementMethod)) {
            tv.setMovementMethod(new BadgeTouchMovementMethod(current));
            tv.setHighlightColor(Color.TRANSPARENT);
        }
        if (tv.getTag(TAG_TAP_GUARD) == null) {
            tv.setTag(TAG_TAP_GUARD, Boolean.TRUE);
            tv.setOnTouchListener((v, event) -> {
                if (!(v instanceof TextView)) return false;
                BadgeClickSpan hit = hitTestBadge((TextView) v, event);
                if (hit == null) return false;
                int act = event.getActionMasked();
                if (act == MotionEvent.ACTION_UP) {
                    hit.onClick(v);
                }
                return true;
            });
        }
    }

    private static BadgeClickSpan hitTestBadge(TextView widget, MotionEvent event) {
        CharSequence cs = widget.getText();
        if (!(cs instanceof Spanned)) return null;
        Layout layout = widget.getLayout();
        if (layout == null) return null;
        Spanned buffer = (Spanned) cs;
        int x = (int) event.getX() - widget.getTotalPaddingLeft() + widget.getScrollX();
        int y = (int) event.getY() - widget.getTotalPaddingTop() + widget.getScrollY();
        if (y < 0 || y > layout.getHeight() || x < 0) return null;

        int line = layout.getLineForVertical(y);
        int lineStart = layout.getLineStart(line);
        int lineEnd = layout.getLineEnd(line);
        BadgeClickSpan[] spans = buffer.getSpans(lineStart, lineEnd, BadgeClickSpan.class);
        if (spans == null || spans.length == 0) return null;

        float hitSlop = Math.max(8f, widget.getResources().getDisplayMetrics().density * 6f);
        for (BadgeClickSpan sp : spans) {
            int st = buffer.getSpanStart(sp);
            int en = buffer.getSpanEnd(sp);
            if (st < 0 || en <= st) continue;
            float left = layout.getPrimaryHorizontal(st) - hitSlop;
            float right = left + widget.getTextSize() * 1.15f + hitSlop * 2f;
            if (x >= left && x <= right) {
                return sp;
            }
        }
        return null;
    }

    private static final class BadgeTouchMovementMethod extends LinkMovementMethod {
        private final MovementMethod delegate;

        BadgeTouchMovementMethod(MovementMethod delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
            BadgeClickSpan hit = hitTestBadge(widget, event);
            if (hit != null) {
                if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                    hit.onClick(widget);
                }
                return true;
            }
            if (delegate != null && delegate != this) {
                return delegate.onTouchEvent(widget, buffer, event);
            }
            return false;
        }
    }

    // ---- Material You 3 Clickable Badge Modal (Full Details & Origin) ----

    public static void showHolderDialog(Context ctx, String uid, String displayName) {
        showHolderDialog(ctx, uid, displayName, -1);
    }

    public static void showHolderDialog(Context ctx, String uid, String displayName, int tappedIdx) {
        Activity act = (ctx instanceof Activity) ? (Activity) ctx : HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing()) return;
        HerTokTheme theme = HerTokTheme.resolve(act);
        GrantRecord rec = getValidGrant(uid);
        StyleRecord style = getStyleForUid(uid);
        String handle = UID_TO_HANDLE.get(uid);
        if (handle == null && rec != null) handle = rec.handle;
        if ((handle == null || handle.isEmpty()) && style != null) handle = style.handle;

        float d = act.getResources().getDisplayMetrics().density;
        int pad = Math.round(18 * d);

        ScrollView scroller = new ScrollView(act);
        scroller.setBackgroundColor(theme.bgCanvas);

        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        scroller.addView(root);

        // Header strip
        TextView nameTv = new TextView(act);
        String title = (displayName != null && !displayName.isEmpty()) ? displayName : ("UID " + uid);
        nameTv.setText(title);
        nameTv.setTextSize(19f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setTextColor(theme.textPrimary);
        root.addView(nameTv);

        TextView subTv = new TextView(act);
        String sub = (handle != null && !handle.isEmpty() ? "@" + handle + " · " : "") + "ID: " + uid;
        if (style != null && !style.vibe.isEmpty()) {
            sub += "\nСтатус в HerTok: " + style.vibe;
        }
        subTv.setText(sub);
        subTv.setTextSize(12.5f);
        subTv.setTextColor(theme.textSecondary);
        root.addView(subTv);

        View sp1 = new View(act);
        sp1.setLayoutParams(new LinearLayout.LayoutParams(1, Math.round(12 * d)));
        root.addView(sp1);

        if (rec != null && rec.mask > 0L) {
            List<BadgeItem> items = grantToBadgeItems(rec);

            // Put tapped badge first if user tapped a specific icon
            if (tappedIdx >= 0) {
                Collections.sort(items, (a, b) -> {
                    if (a.index == tappedIdx) return -1;
                    if (b.index == tappedIdx) return 1;
                    return Integer.compare(a.index, b.index);
                });
            }

            if (!rec.label.isEmpty() || !rec.sourceTag.isEmpty()) {
                LinearLayout originBox = new LinearLayout(act);
                originBox.setOrientation(LinearLayout.VERTICAL);
                originBox.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
                GradientDrawable obg = new GradientDrawable();
                obg.setCornerRadius(14 * d);
                obg.setColor(theme.primaryContainer);
                originBox.setBackground(obg);

                TextView origTv = new TextView(act);
                String dateStr = rec.timestampSec > 0L
                        ? new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(rec.timestampSec * 1000L))
                        : "";
                String originText = "Откуда: " + (rec.label.isEmpty() ? rec.sourceTag : rec.label);
                if (!dateStr.isEmpty()) originText += " · " + dateStr;
                origTv.setText(originText);
                origTv.setTextSize(12.5f);
                origTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                origTv.setTextColor(theme.badgeTint);
                originBox.addView(origTv);

                LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                olp.bottomMargin = Math.round(10 * d);
                root.addView(originBox, olp);
            }

            for (BadgeItem item : items) {
                boolean isHighlighted = (item.index == tappedIdx);
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));

                GradientDrawable rbg = new GradientDrawable();
                rbg.setCornerRadius(16 * d);
                rbg.setColor(isHighlighted ? theme.primaryContainer : theme.surfaceCard);
                if (isHighlighted) rbg.setStroke(Math.round(2 * d), theme.primaryAccent);
                else rbg.setStroke(1, theme.strokeSubtle);
                row.setBackground(rbg);

                ImageView ico = new ImageView(act);
                int icoSz = Math.round(32 * d);
                ico.setImageDrawable(new BadgeGlyphDrawable(item.index, item.colorHex, icoSz, 0));
                row.addView(ico, new LinearLayout.LayoutParams(icoSz, icoSz));

                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Math.round(12 * d);

                TextView tTv = new TextView(act);
                tTv.setText(item.title + (isHighlighted ? " · выбран" : ""));
                tTv.setTextSize(14.5f);
                tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tTv.setTextColor(theme.textPrimary);
                col.addView(tTv);

                TextView dTv = new TextView(act);
                dTv.setText(item.description);
                dTv.setTextSize(12f);
                dTv.setTextColor(theme.textSecondary);
                col.addView(dTv);
                row.addView(col, clp);

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(8 * d);
                root.addView(row, rlp);
            }
        } else {
            TextView empty = new TextView(act);
            empty.setText("Активных значков нет.");
            empty.setTextColor(theme.textSecondary);
            root.addView(empty);
        }

        float maxH = act.getResources().getDisplayMetrics().heightPixels * 0.56f;
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (rec != null && rec.mask > 0L) {
            slp.height = Math.round(maxH);
        }
        HerMaxSheet.showCenterCard(
                act,
                theme,
                "Профиль значков HerTok",
                scroller,
                "Ввести код",
                v -> showRedeemCodeDialog(act, null),
                "Закрыть",
                null,
                null,
                null);
    }

    // ---- ECDSA P-256 Signature Verification ----

    private static byte[] canonicalBytes(String uid, long mask, long ts, String label, String color) {
        String lb = label == null ? "" : label.trim().replace("|", " ");
        String cl = color == null ? "" : color.trim().replace("|", "");
        String msg = "HTK1|" + uid + "|" + mask + "|" + ts + "|" + lb + "|" + cl;
        return msg.getBytes(StandardCharsets.UTF_8);
    }

    public static boolean verifyGrantSignature(
            String uid, long mask, long ts, String label, String color, String sigB64Url) {
        if (uid == null || uid.isEmpty() || sigB64Url == null || sigB64Url.isEmpty()) return false;
        try {
            PublicKey pub = getPublicKey();
            byte[] sigBytes = Base64.decode(sigB64Url, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pub);
            verifier.update(canonicalBytes(uid, mask, ts, label, color));
            return verifier.verify(sigBytes);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static boolean verifyVoucherSignature(
            String cid, long mask, int maxUses, long ts, String label, String color, String sigB64Url) {
        if (cid == null || cid.isEmpty() || sigB64Url == null || sigB64Url.isEmpty()) return false;
        try {
            String lb = label == null ? "" : label.trim().replace("|", " ");
            String cl = color == null ? "" : color.trim().replace("|", "");
            byte[] payload = ("HTKV1|" + cid + "|" + mask + "|" + maxUses + "|" + ts + "|" + lb + "|" + cl)
                    .getBytes(StandardCharsets.UTF_8);
            PublicKey pub = getPublicKey();
            byte[] sigBytes = Base64.decode(sigB64Url, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            Signature verifier = Signature.getInstance("SHA256withECDSA");
            verifier.initVerify(pub);
            verifier.update(payload);
            return verifier.verify(sigBytes);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static PublicKey getPublicKey() throws Exception {
        if (sPublicKey != null) return sPublicKey;
        byte[] raw = Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT);
        sPublicKey = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(raw));
        return sPublicKey;
    }

    // ---- Promo Code / Invite Link Redeemer (PC-Generated Only) ----

    public static String extractRedeemCode(String rawInput) {
        if (rawInput == null) return "";
        String trimmed = rawInput.trim();
        if (trimmed.isEmpty()) return "";
        try {
            if (trimmed.contains("://") || trimmed.contains("code=")) {
                int idx = trimmed.indexOf("code=");
                if (idx >= 0) {
                    String after = trimmed.substring(idx + 5);
                    int amp = after.indexOf('&');
                    if (amp >= 0) after = after.substring(0, amp);
                    int hash = after.indexOf('#');
                    if (hash >= 0) after = after.substring(0, hash);
                    return Uri.decode(after).trim().toUpperCase(Locale.US);
                }
            }
        } catch (Throwable ignored) {
        }
        return trimmed.replace(" ", "").toUpperCase(Locale.US);
    }

    public static void showRedeemCodeDialog(Activity act, Runnable onRedeemed) {
        showRedeemCodeDialogPrefilled(act, "", onRedeemed);
    }

    public static void showRedeemCodeDialogPrefilled(Activity act, String prefill, Runnable onRedeemed) {
        if (act == null || act.isFinishing()) return;
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;
        LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);

        TextView msgTv = new TextView(act);
        msgTv.setText("Вставь выданный с ПК код или ссылку (например на значок Саппортера).");
        msgTv.setTextSize(13f);
        msgTv.setTextColor(theme.textSecondary);
        msgTv.setPadding(0, 0, 0, Math.round(12 * d));
        wrap.addView(msgTv);

        final EditText inputEt = HerMaxSheet.makeMaterialInput(act, theme, "Код (напр. ABCD_123FHG456) или ссылка", prefill);
        inputEt.setSingleLine(true);
        wrap.addView(inputEt);

        HerMaxSheet.showCenterCard(
                act,
                theme,
                "Активация кода / ссылки",
                wrap,
                "Активировать",
                v -> {
                    Toast.makeText(act, "Проверка кода...", Toast.LENGTH_SHORT).show();
                    redeemCodeOrLinkAsync(inputEt.getText().toString(), (ok, msg, uid) -> {
                        Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
                        if (ok && onRedeemed != null) onRedeemed.run();
                    });
                },
                "Отмена",
                null,
                null,
                null);
    }

    public static void redeemCodeOrLinkAsync(String rawInput, PushCallback callback) {
        String code = extractRedeemCode(rawInput);
        if (code.length() < 6 || !code.matches("[A-Z0-9_-]{6,48}")) {
            MAIN.post(() -> callback.onResult(false, "Неверный формат кода", ""));
            return;
        }
        AccountSnapshot me = resolveCurrentAccount();
        String myUid = me.uid != null ? me.uid.trim() : "";
        String myHandle = me.handle != null ? me.handle.trim() : "";
        if (myUid.isEmpty() || "0".equals(myUid)) {
            MAIN.post(() -> callback.onResult(false, "Открой свой профиль в TikTok один раз чтобы определился UID", ""));
            return;
        }

        NET.execute(() -> {
            try {
                String base = getRtdbBase();
                String rawCode = httpGetText(base + "/codes/" + URLEncoder.encode(code, "UTF-8") + ".json");
                if (rawCode == null || rawCode.trim().isEmpty() || "null".equals(rawCode.trim())) {
                    MAIN.post(() -> callback.onResult(false, "Код не найден или уже удалён", myUid));
                    return;
                }
                JSONObject codeObj = new JSONObject(rawCode);
                String cid = codeObj.optString("cid", "");
                long mask = codeObj.optLong("m", 0L);
                int maxUses = codeObj.optInt("max", 0);
                long ts = codeObj.optLong("t", 0L);
                String lb = codeObj.optString("lb", "");
                String cl = codeObj.optString("cl", "");
                String sig = codeObj.optString("sig", "");
                if (!verifyVoucherSignature(cid, mask, maxUses, ts, lb, cl, sig)) {
                    MAIN.post(() -> callback.onResult(false, "Подпись кода недействительна", myUid));
                    return;
                }

                String claimsRaw = httpGetText(base + "/vclaims/" + URLEncoder.encode(cid, "UTF-8") + "/s.json");
                boolean[] taken = new boolean[Math.min(maxUses, 500)];
                if (claimsRaw != null && !claimsRaw.trim().isEmpty() && !"null".equals(claimsRaw.trim())) {
                    String tr = claimsRaw.trim();
                    if (tr.startsWith("{")) {
                        JSONObject co = new JSONObject(tr);
                        for (int i = 0; i < taken.length; i++) {
                            JSONObject slot = co.optJSONObject(String.valueOf(i));
                            if (slot != null) {
                                taken[i] = true;
                                if (myUid.equals(slot.optString("u", ""))) {
                                    MAIN.post(() -> callback.onResult(false, "Ты уже активировал этот код!", myUid));
                                    return;
                                }
                            }
                        }
                    } else if (tr.startsWith("[")) {
                        JSONArray arr = new JSONArray(tr);
                        for (int i = 0; i < Math.min(taken.length, arr.length()); i++) {
                            JSONObject slot = arr.optJSONObject(i);
                            if (slot != null) {
                                taken[i] = true;
                                if (myUid.equals(slot.optString("u", ""))) {
                                    MAIN.post(() -> callback.onResult(false, "Ты уже активировал этот код!", myUid));
                                    return;
                                }
                            }
                        }
                    }
                }

                int freeSlot = -1;
                for (int i = 0; i < taken.length; i++) {
                    if (!taken[i]) {
                        freeSlot = i;
                        break;
                    }
                }
                if (freeSlot < 0) {
                    MAIN.post(() -> callback.onResult(false, "Лимит активаций исчерпан (" + maxUses + "/" + maxUses + ")", myUid));
                    return;
                }

                Object secretsRaw = codeObj.opt("s");
                String slotSecret = "";
                if (secretsRaw instanceof JSONObject) {
                    slotSecret = ((JSONObject) secretsRaw).optString(String.valueOf(freeSlot), "");
                } else if (secretsRaw instanceof JSONArray) {
                    slotSecret = ((JSONArray) secretsRaw).optString(freeSlot, "");
                }
                if (slotSecret.isEmpty()) {
                    MAIN.post(() -> callback.onResult(false, "Секрет слота повреждён", myUid));
                    return;
                }

                String encCid = URLEncoder.encode(cid, "UTF-8");
                String proofUrl = base + "/vproofs/" + encCid + "/" + freeSlot + ".json";
                int pCode = httpPutJson(proofUrl, JSONObject.quote(slotSecret));
                if (pCode < 200 || pCode >= 300) {
                    MAIN.post(() -> callback.onResult(false, "Слот уже заняли — попробуй ещё раз (HTTP " + pCode + ")", myUid));
                    return;
                }

                JSONObject claimPayload = new JSONObject();
                claimPayload.put("u", myUid);
                claimPayload.put("t", System.currentTimeMillis() / 1000L);
                if (!myHandle.isEmpty()) claimPayload.put("h", myHandle);
                String claimUrl = base + "/vclaims/" + encCid + "/s/" + freeSlot + ".json";
                int cCode = httpPutJson(claimUrl, claimPayload.toString());
                if (cCode >= 200 && cCode < 300) {
                    GrantRecord prev = LIVE_GRANTS.get(myUid);
                    long mergedMask = prev != null ? (prev.mask | mask) : mask;
                    LIVE_GRANTS.put(myUid, new GrantRecord(myUid, myHandle, mergedMask, System.currentTimeMillis() / 1000L, lb, cl, sig, "Активирован по коду/ссылке"));
                    MAIN.post(() -> {
                        refreshTrackedViews();
                        syncFromCloudAsync(true, null);
                        callback.onResult(true, "Активировано! Получены значки: " + formatMaskRussian(mask), myUid);
                    });
                } else {
                    MAIN.post(() -> callback.onResult(false, "Не удалось завершить активацию HTTP " + cCode, myUid));
                }
            } catch (Throwable t) {
                MAIN.post(() -> callback.onResult(false, "Ошибка активации: " + t.getMessage(), myUid));
            }
        });
    }

    // ---- 32 Unique Vector Canvas Badge Icons ----

    public static Drawable createPreviewDrawable(int badgeIdx, String customHex, int sizePx) {
        return new BadgeGlyphDrawable(badgeIdx, customHex, sizePx, 0);
    }

    private static String formatClock(long ms) {
        try {
            return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(ms));
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static final class BadgeGlyphDrawable extends Drawable {
        private final int idx;
        private final int colorPrimary;
        private final int colorSecondary;
        private final int size;
        private final int leftGap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillWhite = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokeWhite = new Paint(Paint.ANTI_ALIAS_FLAG);

        BadgeGlyphDrawable(int idx, String customHex, int size, int leftGap) {
            this.idx = Math.max(0, Math.min(BADGE_COUNT - 1, idx));
            this.size = size;
            this.leftGap = leftGap;
            int base = parseColorSafe(customHex, Color.parseColor(BADGE_COLORS[this.idx]));
            this.colorPrimary = base;
            this.colorSecondary = shiftLuminance(base, 0.72f);
            fillWhite.setStyle(Paint.Style.FILL);
            fillWhite.setColor(Color.WHITE);
            strokeWhite.setStyle(Paint.Style.STROKE);
            strokeWhite.setStrokeCap(Paint.Cap.ROUND);
            strokeWhite.setStrokeJoin(Paint.Join.ROUND);
            strokeWhite.setColor(Color.WHITE);
        }

        @Override
        public int getIntrinsicWidth() {
            return size + leftGap;
        }

        @Override
        public int getIntrinsicHeight() {
            return size;
        }

        @Override
        public void draw(Canvas canvas) {
            float x0 = getBounds().left + leftGap;
            float y0 = getBounds().top;
            float s = size;
            float cx = x0 + s * 0.5f;
            float cy = y0 + s * 0.5f;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(x0, y0, x0 + s, y0 + s, colorPrimary, colorSecondary, Shader.TileMode.CLAMP));
            strokeWhite.setStrokeWidth(Math.max(1.8f, s * 0.115f));

            // Base container shape (squircle for brand icons, octagon/circle for others)
            if (idx == 2 || idx == 6 || idx == 19 || idx == 26) {
                canvas.drawRoundRect(new RectF(x0 + s * 0.06f, y0 + s * 0.06f, x0 + s * 0.94f, y0 + s * 0.94f), s * 0.28f, s * 0.28f, paint);
            } else {
                canvas.drawCircle(cx, cy, s * 0.46f, paint);
            }

            switch (idx) {
                case 0: // owner crown
                case 10: { // donor_gold crown
                    Path crown = new Path();
                    crown.moveTo(x0 + s * 0.25f, y0 + s * 0.65f);
                    crown.lineTo(x0 + s * 0.23f, y0 + s * 0.37f);
                    crown.lineTo(cx - s * 0.09f, y0 + s * 0.50f);
                    crown.lineTo(cx, y0 + s * 0.29f);
                    crown.lineTo(cx + s * 0.09f, y0 + s * 0.50f);
                    crown.lineTo(x0 + s * 0.77f, y0 + s * 0.37f);
                    crown.lineTo(x0 + s * 0.75f, y0 + s * 0.65f);
                    crown.close();
                    canvas.drawPath(crown, fillWhite);
                    if (idx == 10) canvas.drawCircle(cx, y0 + s * 0.73f, s * 0.06f, fillWhite);
                    break;
                }
                case 1: { // verified check
                    Path chk = new Path();
                    chk.moveTo(x0 + s * 0.29f, cy + s * 0.02f);
                    chk.lineTo(x0 + s * 0.44f, y0 + s * 0.66f);
                    chk.lineTo(x0 + s * 0.73f, y0 + s * 0.34f);
                    canvas.drawPath(chk, strokeWhite);
                    break;
                }
                case 2: // hertok H
                case 8: // OG
                case 19: { // HerMax M
                    String glyph = idx == 2 ? "H" : (idx == 8 ? "OG" : "M");
                    fillWhite.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
                    fillWhite.setTextAlign(Paint.Align.CENTER);
                    fillWhite.setTextSize(idx == 8 ? s * 0.36f : s * 0.52f);
                    Paint.FontMetrics fm = fillWhite.getFontMetrics();
                    canvas.drawText(glyph, cx, cy - (fm.ascent + fm.descent) * 0.5f, fillWhite);
                    break;
                }
                case 3: // friend star
                case 15: { // spark 4-pt
                    int pts = idx == 3 ? 10 : 8;
                    Path star = new Path();
                    double angle = -Math.PI / 2.0;
                    for (int i = 0; i < pts; i++) {
                        double rad = (i % 2 == 0) ? (s * 0.32f) : (s * 0.13f);
                        float px = (float) (cx + Math.cos(angle) * rad);
                        float py = (float) (cy + Math.sin(angle) * rad);
                        if (i == 0) star.moveTo(px, py);
                        else star.lineTo(px, py);
                        angle += Math.PI / (pts / 2.0);
                    }
                    star.close();
                    canvas.drawPath(star, fillWhite);
                    break;
                }
                case 4: { // vip diamond
                    Path gem = new Path();
                    gem.moveTo(x0 + s * 0.30f, y0 + s * 0.34f);
                    gem.lineTo(x0 + s * 0.70f, y0 + s * 0.34f);
                    gem.lineTo(x0 + s * 0.78f, y0 + s * 0.48f);
                    gem.lineTo(cx, y0 + s * 0.74f);
                    gem.lineTo(x0 + s * 0.22f, y0 + s * 0.48f);
                    gem.close();
                    canvas.drawPath(gem, fillWhite);
                    break;
                }
                case 5: { // supporter heart
                    Path heart = new Path();
                    heart.moveTo(cx, y0 + s * 0.72f);
                    heart.cubicTo(x0 + s * 0.16f, y0 + s * 0.55f, x0 + s * 0.22f, y0 + s * 0.26f, cx, y0 + s * 0.39f);
                    heart.cubicTo(x0 + s * 0.78f, y0 + s * 0.26f, x0 + s * 0.84f, y0 + s * 0.55f, cx, y0 + s * 0.72f);
                    heart.close();
                    canvas.drawPath(heart, fillWhite);
                    break;
                }
                case 6: { // dev </>
                    Path p = new Path();
                    p.moveTo(x0 + s * 0.40f, y0 + s * 0.35f);
                    p.lineTo(x0 + s * 0.24f, cy);
                    p.lineTo(x0 + s * 0.40f, y0 + s * 0.65f);
                    p.moveTo(x0 + s * 0.60f, y0 + s * 0.35f);
                    p.lineTo(x0 + s * 0.76f, cy);
                    p.lineTo(x0 + s * 0.60f, y0 + s * 0.65f);
                    canvas.drawPath(p, strokeWhite);
                    break;
                }
                case 7: { // designer palette dots
                    canvas.drawCircle(cx - s * 0.14f, cy - s * 0.12f, s * 0.09f, fillWhite);
                    canvas.drawCircle(cx + s * 0.15f, cy - s * 0.10f, s * 0.08f, fillWhite);
                    canvas.drawCircle(cx, cy + s * 0.15f, s * 0.10f, fillWhite);
                    break;
                }
                case 9: { // beta flask / triangle
                    Path tri = new Path();
                    tri.moveTo(cx, y0 + s * 0.26f);
                    tri.lineTo(x0 + s * 0.72f, y0 + s * 0.68f);
                    tri.lineTo(x0 + s * 0.28f, y0 + s * 0.68f);
                    tri.close();
                    canvas.drawPath(tri, fillWhite);
                    break;
                }
                case 11: { // fire flame
                    Path fl = new Path();
                    fl.moveTo(cx, y0 + s * 0.22f);
                    fl.cubicTo(x0 + s * 0.76f, y0 + s * 0.42f, x0 + s * 0.75f, y0 + s * 0.72f, cx, y0 + s * 0.76f);
                    fl.cubicTo(x0 + s * 0.25f, y0 + s * 0.72f, x0 + s * 0.28f, y0 + s * 0.45f, cx, y0 + s * 0.22f);
                    canvas.drawPath(fl, fillWhite);
                    break;
                }
                case 12: { // music note
                    canvas.drawCircle(cx - s * 0.10f, y0 + s * 0.64f, s * 0.10f, fillWhite);
                    Path m = new Path();
                    m.moveTo(cx - s * 0.03f, y0 + s * 0.62f);
                    m.lineTo(cx - s * 0.03f, y0 + s * 0.28f);
                    m.lineTo(cx + s * 0.20f, y0 + s * 0.38f);
                    canvas.drawPath(m, strokeWhite);
                    break;
                }
                case 13: { // kitty ears
                    Path cat = new Path();
                    cat.moveTo(x0 + s * 0.27f, y0 + s * 0.65f);
                    cat.lineTo(x0 + s * 0.27f, y0 + s * 0.30f);
                    cat.lineTo(cx - s * 0.07f, y0 + s * 0.44f);
                    cat.lineTo(cx + s * 0.07f, y0 + s * 0.44f);
                    cat.lineTo(x0 + s * 0.73f, y0 + s * 0.30f);
                    cat.lineTo(x0 + s * 0.73f, y0 + s * 0.65f);
                    cat.quadTo(cx, y0 + s * 0.76f, x0 + s * 0.27f, y0 + s * 0.65f);
                    canvas.drawPath(cat, fillWhite);
                    break;
                }
                case 14: { // moon crescent
                    Path moon = new Path();
                    moon.addArc(new RectF(cx - s * 0.24f, cy - s * 0.26f, cx + s * 0.24f, cy + s * 0.26f), 40, 280);
                    canvas.drawPath(moon, strokeWhite);
                    break;
                }
                case 16: { // rocket
                    Path r = new Path();
                    r.moveTo(cx, y0 + s * 0.22f);
                    r.lineTo(x0 + s * 0.65f, y0 + s * 0.56f);
                    r.lineTo(cx, y0 + s * 0.74f);
                    r.lineTo(x0 + s * 0.35f, y0 + s * 0.56f);
                    r.close();
                    canvas.drawPath(r, fillWhite);
                    break;
                }
                case 17: { // bug hunter target
                    canvas.drawCircle(cx, cy, s * 0.24f, strokeWhite);
                    canvas.drawCircle(cx, cy, s * 0.08f, fillWhite);
                    break;
                }
                case 18: { // moderator shield
                    Path sh = new Path();
                    sh.moveTo(cx, y0 + s * 0.24f);
                    sh.lineTo(x0 + s * 0.72f, y0 + s * 0.34f);
                    sh.lineTo(x0 + s * 0.66f, y0 + s * 0.60f);
                    sh.lineTo(cx, y0 + s * 0.76f);
                    sh.lineTo(x0 + s * 0.34f, y0 + s * 0.60f);
                    sh.lineTo(x0 + s * 0.28f, y0 + s * 0.34f);
                    sh.close();
                    canvas.drawPath(sh, fillWhite);
                    break;
                }
                case 20: { // lightning
                    Path bt = new Path();
                    bt.moveTo(cx + s * 0.06f, y0 + s * 0.22f);
                    bt.lineTo(x0 + s * 0.32f, cy + s * 0.04f);
                    bt.lineTo(cx + s * 0.02f, cy + s * 0.04f);
                    bt.lineTo(cx - s * 0.06f, y0 + s * 0.76f);
                    bt.lineTo(x0 + s * 0.68f, cy - s * 0.04f);
                    bt.lineTo(cx - s * 0.02f, cy - s * 0.04f);
                    bt.close();
                    canvas.drawPath(bt, fillWhite);
                    break;
                }
                case 21: { // ghost
                    Path gh = new Path();
                    gh.moveTo(x0 + s * 0.30f, y0 + s * 0.72f);
                    gh.lineTo(x0 + s * 0.30f, y0 + s * 0.44f);
                    gh.quadTo(cx, y0 + s * 0.20f, x0 + s * 0.70f, y0 + s * 0.44f);
                    gh.lineTo(x0 + s * 0.70f, y0 + s * 0.72f);
                    gh.lineTo(cx, y0 + s * 0.64f);
                    gh.close();
                    canvas.drawPath(gh, fillWhite);
                    break;
                }
                case 22: { // infinity
                    canvas.drawCircle(cx - s * 0.14f, cy, s * 0.13f, strokeWhite);
                    canvas.drawCircle(cx + s * 0.14f, cy, s * 0.13f, strokeWhite);
                    break;
                }
                case 23: { // angel halo
                    canvas.drawOval(new RectF(cx - s * 0.24f, cy - s * 0.24f, cx + s * 0.24f, cy - s * 0.04f), strokeWhite);
                    canvas.drawArc(new RectF(cx - s * 0.22f, cy, cx + s * 0.22f, cy + s * 0.28f), 10, 160, false, strokeWhite);
                    break;
                }
                case 24: { // devil horns
                    Path d = new Path();
                    d.moveTo(x0 + s * 0.28f, y0 + s * 0.30f);
                    d.lineTo(x0 + s * 0.40f, cy + s * 0.10f);
                    d.lineTo(x0 + s * 0.60f, cy + s * 0.10f);
                    d.lineTo(x0 + s * 0.72f, y0 + s * 0.30f);
                    canvas.drawPath(d, strokeWhite);
                    break;
                }
                case 25: { // cherry
                    canvas.drawCircle(cx - s * 0.14f, y0 + s * 0.64f, s * 0.10f, fillWhite);
                    canvas.drawCircle(cx + s * 0.14f, y0 + s * 0.64f, s * 0.10f, fillWhite);
                    Path st = new Path();
                    st.moveTo(cx - s * 0.12f, y0 + s * 0.56f);
                    st.lineTo(cx, y0 + s * 0.28f);
                    st.lineTo(cx + s * 0.12f, y0 + s * 0.56f);
                    canvas.drawPath(st, strokeWhite);
                    break;
                }
                case 26: { // cyber chip
                    canvas.drawRect(cx - s * 0.16f, cy - s * 0.16f, cx + s * 0.16f, cy + s * 0.16f, strokeWhite);
                    canvas.drawCircle(cx, cy, s * 0.06f, fillWhite);
                    break;
                }
                case 27: { // play creator
                    Path pl = new Path();
                    pl.moveTo(cx - s * 0.14f, y0 + s * 0.30f);
                    pl.lineTo(cx + s * 0.24f, cy);
                    pl.lineTo(cx - s * 0.14f, y0 + s * 0.70f);
                    pl.close();
                    canvas.drawPath(pl, fillWhite);
                    break;
                }
                case 28: { // legend trophy
                    Path tr = new Path();
                    tr.moveTo(x0 + s * 0.30f, y0 + s * 0.28f);
                    tr.lineTo(x0 + s * 0.70f, y0 + s * 0.28f);
                    tr.lineTo(cx + s * 0.08f, y0 + s * 0.58f);
                    tr.lineTo(cx + s * 0.14f, y0 + s * 0.72f);
                    tr.lineTo(cx - s * 0.14f, y0 + s * 0.72f);
                    tr.lineTo(cx - s * 0.08f, y0 + s * 0.58f);
                    tr.close();
                    canvas.drawPath(tr, fillWhite);
                    break;
                }
                case 29: { // snowflake
                    for (int a = 0; a < 3; a++) {
                        double ang = a * Math.PI / 3.0;
                        float dx = (float) Math.cos(ang) * s * 0.27f;
                        float dy = (float) Math.sin(ang) * s * 0.27f;
                        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy + dy, strokeWhite);
                    }
                    break;
                }
                case 30: { // clover
                    float off = s * 0.12f;
                    canvas.drawCircle(cx - off, cy - off, s * 0.10f, fillWhite);
                    canvas.drawCircle(cx + off, cy - off, s * 0.10f, fillWhite);
                    canvas.drawCircle(cx - off, cy + off, s * 0.10f, fillWhite);
                    canvas.drawCircle(cx + off, cy + off, s * 0.10f, fillWhite);
                    break;
                }
                case 31: // cosmic saturn
                default: {
                    canvas.drawCircle(cx, cy, s * 0.17f, fillWhite);
                    canvas.drawOval(new RectF(cx - s * 0.32f, cy - s * 0.08f, cx + s * 0.32f, cy + s * 0.08f), strokeWhite);
                    break;
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            fillWhite.setAlpha(alpha);
            strokeWhite.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    private static int parseColorSafe(String hex, int fallback) {
        if (hex == null || hex.trim().isEmpty()) return fallback;
        try {
            String clean = hex.trim();
            if (!clean.startsWith("#")) clean = "#" + clean;
            return Color.parseColor(clean);
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static int shiftLuminance(int color, float factor) {
        int r = Math.min(255, Math.max(0, Math.round(Color.red(color) * factor)));
        int g = Math.min(255, Math.max(0, Math.round(Color.green(color) * factor)));
        int b = Math.min(255, Math.max(0, Math.round(Color.blue(color) * factor)));
        return Color.argb(Color.alpha(color), r, g, b);
    }
}
