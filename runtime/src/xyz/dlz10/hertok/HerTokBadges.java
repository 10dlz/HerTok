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
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.ClickableSpan;
import android.text.style.DynamicDrawableSpan;
import android.text.style.ForegroundColorSpan;
import android.text.style.ImageSpan;
import android.text.style.ReplacementSpan;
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
import java.lang.reflect.Field;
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
 * Cryptographically-verified 24-badge cloud system, promo/deep-link redeemer,
 * clickable inline badge inspector, and community profile styles (/styles) for HerTok.
 */
public final class HerTokBadges {
    public static final int BADGE_COUNT = 24;
    public static final long MASK_SUPPORTER = 1L << 5;

    public static final String[] BADGE_CODES = {
        "owner", "verified", "hertok", "friend", "vip", "supporter", "dev", "hermax",
        "moderator", "fire", "kitty", "heart", "music", "star", "ghost", "legend",
        "poop", "clown", "skull", "toxic", "bot", "boom", "devil", "lightning"
    };

    public static final String[] BADGE_TITLES = {
        "Создатель", "Верификация", "HerTok", "Друг", "VIP", "Саппортер", "Разработчик", "HerMax",
        "Модератор", "Огонёк", "Китик", "Любимчик", "Меломан", "Звезда", "Призрак", "Легенда",
        "Какашка", "Клоун", "Череп", "Токсик", "Бот", "Бомба", "Демон", "Молния"
    };

    public static final String[] BADGE_DESCRIPTIONS = {
        "Основатель и владелец проекта HerTok",
        "Подтверждённый аккаунт сообщества",
        "Участник официальной сборки HerTok",
        "Близкий друг команды проекта",
        "Особый VIP-статус в экосистеме",
        "Поддержал развитие HerTok донатом",
        "Участвовал в разработке и улучшении кода",
        "Участник экосистемы HerMax / HerGram",
        "Следит за порядком в сообществе",
        "Мастер длинных серий и активности в ЛС",
        "Любимец и милашка комьюнити",
        "Особая симпатия и тёплый вайб",
        "Делится треками и любит музыку",
        "Яркая звезда сообщества",
        "Мастер приватности и режима призрака",
        "Легендарный статус за заслуги",
        "Шутливый и мемный трофей",
        "Король юмора и приколов в комментах",
        "Смертельно смешной или мрачный вайб",
        "Дерзкий, едкий и токсичный характер",
        "Железный разум, ИИ или бот-душа",
        "Взрывной контент и сумасшедшая энергия",
        "Харизма, рожки и дерзкий характер",
        "Молниеносная активность и реакция"
    };

    public static final String[] BADGE_COLORS = {
        "#FFE08A", "#0095F6", "#4D2F8B", "#FFE2B8", "#EADDFF", "#FFD8E4", "#B8F1C4", "#4D2F8B",
        "#C2E7FF", "#FFDBD1", "#D0BCFF", "#FFD8E4", "#B8F3D8", "#EADDFF", "#DDE3EE", "#FFE08A",
        "#EFE0D2", "#FFD8E4", "#DDE3EE", "#D4F7A8", "#D6E2FF", "#FFE0C2", "#FFDAD6", "#FFF0A6"
    };

    // Public ECDSA P-256 verification key ONLY (issuance happens exclusively on owner PC)
    private static final String PUBLIC_KEY_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEZD7PwmSICPgE5hWgfvL0R1/UE7g5PnQ4k5onK2gve8NbGa8Ynp46Rw7LV2qiKj7pqgiwCK+x749abQq22Fd1DQ==";

    private static final long AUTO_SYNC_INTERVAL_MS = 45_000L;
    private static final long RESUME_MIN_GAP_MS = 10_000L;

    // Session-scoped randomized PUA range for all 24 badges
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
    private static final ConcurrentHashMap<String, String> NICK_LOW_TO_UID = new ConcurrentHashMap<>();
    private static final CopyOnWriteArrayList<WeakReference<TextView>> TRACKED_VIEWS = new CopyOnWriteArrayList<>();

    private static volatile PublicKey sPublicKey;
    private static volatile long sLastSyncMs = 0L;
    private static volatile String sLastSyncSummary = "Ожидание синхронизации...";

    private static final int TAG_RAW_NICK = 0x7A104401;
    private static final int TAG_APPLIED_SIG = 0x7A104402;
    private static final int TAG_BOUND_UID = 0x7A104403;
    private static final int TAG_TAP_GUARD = 0x7A104404;
    private static final int TAG_BOUND_IDENTITY = 0x7A104405;
    private static final int TAG_BOUND_HANDLE = 0x7A104406;

    private static final class HerNickColorSpan extends ForegroundColorSpan {
        HerNickColorSpan(int color) { super(color); }
    }

    private static final class HerNickTypefaceSpan extends TypefaceSpan {
        HerNickTypefaceSpan(String family) { super(family); }
    }

    private static final class HerNickStyleSpan extends StyleSpan {
        HerNickStyleSpan(int style) { super(style); }
    }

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
            MAIN.postDelayed(AUTO_SYNC_TICK, 50L);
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
        long minGap = LIVE_GRANTS.isEmpty() ? 2_000L : (HerTokConfig.isWeakPhoneMode() ? 90_000L : RESUME_MIN_GAP_MS);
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
                String grantsRaw = httpGetTextWithRetry(base + "/grants.json", 3);
                String vmetaRaw = httpGetTextWithRetry(base + "/vmeta.json", 3);
                String vclaimsRaw = httpGetTextWithRetry(base + "/vclaims.json", 3);
                String stylesRaw = httpGetTextWithRetry(base + "/styles.json", 3);

                if (grantsRaw == null && vmetaRaw == null && vclaimsRaw == null && stylesRaw == null) {
                    sLastSyncSummary = "Офлайн · в кэше: " + activeHoldersCount();
                    if (callback != null) {
                        MAIN.post(() -> callback.onComplete(false, sLastSyncSummary, getCachedBadges()));
                    }
                    return;
                }

                sLastSyncMs = System.currentTimeMillis();
                HerTokConfig.setString(HerTokConfig.KEY_BADGES_SYNC_TS, String.valueOf(sLastSyncMs));

                JSONObject prevCache = parseObjectSafe(HerTokConfig.getString(HerTokConfig.KEY_BADGES_CACHE, "{}"));
                JSONObject cacheObj = new JSONObject();
                cacheObj.put("g", grantsRaw != null ? parseObjectSafe(grantsRaw) : optOrEmpty(prevCache, "g"));
                cacheObj.put("vm", vmetaRaw != null ? parseObjectSafe(vmetaRaw) : optOrEmpty(prevCache, "vm"));
                cacheObj.put("vc", vclaimsRaw != null ? parseObjectSafe(vclaimsRaw) : optOrEmpty(prevCache, "vc"));
                cacheObj.put("st", stylesRaw != null ? parseObjectSafe(stylesRaw) : optOrEmpty(prevCache, "st"));
                HerTokConfig.setString(HerTokConfig.KEY_BADGES_CACHE, cacheObj.toString());

                boolean allNodesFetched = grantsRaw != null && vmetaRaw != null && vclaimsRaw != null;
                boolean changed = applyCombinedCacheObject(cacheObj, allNodesFetched);
                sLastSyncSummary = (allNodesFetched ? "Синк ОК · " : "Частичный синк · ")
                        + activeHoldersCount() + " акк. (" + formatClock(sLastSyncMs) + ")";
                if (changed) {
                    MAIN.post(HerTokBadges::refreshTrackedViews);
                }
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(allNodesFetched, sLastSyncSummary, getCachedBadges()));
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

    private static JSONObject optOrEmpty(JSONObject parent, String key) {
        if (parent == null) return new JSONObject();
        JSONObject o = parent.optJSONObject(key);
        return o != null ? o : new JSONObject();
    }

    private static String httpGetTextWithRetry(String endpoint, int maxAttempts) {
        int tries = Math.max(1, maxAttempts);
        for (int i = 0; i < tries; i++) {
            String res = httpGetText(endpoint);
            if (res != null) return res;
            if (i + 1 < tries) {
                try {
                    Thread.sleep(350L);
                } catch (InterruptedException ignored) {
                    break;
                }
            }
        }
        return null;
    }

    private static String httpGetText(String endpoint) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setConnectTimeout(9000);
            conn.setReadTimeout(12000);
            conn.setRequestProperty("User-Agent", "HerTok/2.4 (@dlz10.xyz)");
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
                styleChanged = !stylesEqual(LIVE_STYLES, parsedStyles);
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

    private static boolean stylesEqual(Map<String, StyleRecord> a, Map<String, StyleRecord> b) {
        if (a.size() != b.size()) return false;
        for (Map.Entry<String, StyleRecord> e : a.entrySet()) {
            StyleRecord mine = e.getValue();
            StyleRecord other = b.get(e.getKey());
            if (other == null || mine.ts != other.ts
                    || !mine.nickFont.equals(other.nickFont)
                    || !mine.nickColor.equals(other.nickColor)
                    || !mine.frame.equals(other.frame)
                    || !mine.frameColor.equals(other.frameColor)
                    || !mine.vibe.equals(other.vibe)) {
                return false;
            }
        }
        return true;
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
        if (cleanNick != null) {
            String trimmed = cleanNick.trim();
            if (!trimmed.isEmpty()) {
                NICK_TO_UID.put(trimmed, uid);
                NICK_LOW_TO_UID.put(trimmed.toLowerCase(Locale.ROOT), uid);
            }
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
        NICK_LOW_TO_UID.put(clean.trim().toLowerCase(Locale.ROOT), resolvedUid);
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

    /**
     * Extracts readable nickname/handle characters from a CharSequence while excluding
     * HerTok PUA markers and TikTok ReplacementSpan placeholder characters (e.g. '1'/'2'/'1234'
     * backing inline dropdown/verified icon spans such as LX/0EDc).
     */
    private static String extractVisibleNicknameText(CharSequence cs) {
        if (cs == null) return "";
        int len = cs.length();
        if (len == 0) return "";
        boolean[] masked = null;
        if (cs instanceof Spanned) {
            Spanned sp = (Spanned) cs;
            ReplacementSpan[] reps = sp.getSpans(0, len, ReplacementSpan.class);
            if (reps != null && reps.length > 0) {
                masked = new boolean[len];
                for (ReplacementSpan rep : reps) {
                    int s = Math.max(0, sp.getSpanStart(rep));
                    int e = Math.min(len, sp.getSpanEnd(rep));
                    for (int k = s; k < e; k++) {
                        masked[k] = true;
                    }
                }
            }
        }
        StringBuilder sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) {
            if (masked != null && masked[i]) continue;
            char c = cs.charAt(i);
            if ((c >= 0xE000 && c <= 0xF8FF) || c == '\uFFFC' || c == '\u200E' || c == '\u200F') {
                continue;
            }
            sb.append(c);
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

    private static long extractSessionMarkerMask(CharSequence cs) {
        if (cs == null) return 0L;
        long mask = 0L;
        int len = cs.length();
        for (int i = 0; i < len; i++) {
            char c = cs.charAt(i);
            if (c >= MARK_FIRST && c <= MARK_LAST) {
                mask |= (1L << (c - MARK_FIRST));
            }
        }
        return mask;
    }

    private static SpannableStringBuilder stripHerTokSpansAndMarkers(CharSequence source) {
        SpannableStringBuilder ssb = source instanceof SpannableStringBuilder
                ? new SpannableStringBuilder(source)
                : new SpannableStringBuilder(source != null ? source : "");
        int len = ssb.length();
        if (len == 0) return ssb;

        BadgeClickSpan[] clickSpans = ssb.getSpans(0, len, BadgeClickSpan.class);
        if (clickSpans != null) {
            for (BadgeClickSpan sp : clickSpans) ssb.removeSpan(sp);
        }
        HerNickColorSpan[] colSpans = ssb.getSpans(0, len, HerNickColorSpan.class);
        if (colSpans != null) {
            for (HerNickColorSpan sp : colSpans) ssb.removeSpan(sp);
        }
        HerNickTypefaceSpan[] tfSpans = ssb.getSpans(0, len, HerNickTypefaceSpan.class);
        if (tfSpans != null) {
            for (HerNickTypefaceSpan sp : tfSpans) ssb.removeSpan(sp);
        }
        HerNickStyleSpan[] stSpans = ssb.getSpans(0, len, HerNickStyleSpan.class);
        if (stSpans != null) {
            for (HerNickStyleSpan sp : stSpans) ssb.removeSpan(sp);
        }
        ImageSpan[] imgSpans = ssb.getSpans(0, len, ImageSpan.class);
        if (imgSpans != null) {
            for (ImageSpan sp : imgSpans) {
                if (sp.getDrawable() instanceof BadgeGlyphDrawable) {
                    ssb.removeSpan(sp);
                }
            }
        }

        for (int i = ssb.length() - 1; i >= 0; i--) {
            char c = ssb.charAt(i);
            if (c >= 0xE000 && c <= 0xF8FF) {
                ssb.delete(i, i + 1);
            }
        }
        return ssb;
    }

    private static int findBadgeInsertPos(Spanned sp) {
        int pos = sp.length();
        if (pos == 0) return 0;
        ReplacementSpan[] reps = sp.getSpans(0, pos, ReplacementSpan.class);
        if (reps == null || reps.length == 0) return pos;

        boolean progressed = true;
        while (progressed && pos > 0) {
            progressed = false;
            int minStart = pos;
            for (ReplacementSpan rep : reps) {
                if (rep instanceof ImageSpan && ((ImageSpan) rep).getDrawable() instanceof BadgeGlyphDrawable) {
                    continue;
                }
                int st = sp.getSpanStart(rep);
                int en = sp.getSpanEnd(rep);
                if (st >= 0 && en >= pos && st < pos) {
                    if (st < minStart) minStart = st;
                }
            }
            if (minStart < pos) {
                pos = minStart;
                progressed = true;
            }
            while (pos > 0) {
                char prev = sp.charAt(pos - 1);
                if (prev == '\u200E' || prev == '\u200F' || prev == '\uFFFC') {
                    pos--;
                    progressed = true;
                } else {
                    break;
                }
            }
        }
        return pos;
    }

    /**
     * Inserts badge marker chars at insertPos WITHOUT letting TikTok spans set with
     * Spanned.SPAN_INCLUSIVE_EXCLUSIVE (0x11, e.g. LX/0EDc at index insertPos) expand to
     * swallow the inserted badge characters.
     */
    private static void insertAtPreservingTrailingSpans(SpannableStringBuilder ssb, int insertPos, CharSequence text) {
        if (text == null || text.length() == 0) return;
        int len = ssb.length();
        Object[] all = ssb.getSpans(0, len, Object.class);
        List<Object> detached = new ArrayList<>();
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        List<Integer> flags = new ArrayList<>();
        if (all != null) {
            for (Object sp : all) {
                int st = ssb.getSpanStart(sp);
                int en = ssb.getSpanEnd(sp);
                if (st >= insertPos && en >= st) {
                    detached.add(sp);
                    starts.add(st);
                    ends.add(en);
                    flags.add(ssb.getSpanFlags(sp));
                    ssb.removeSpan(sp);
                }
            }
        }
        ssb.insert(insertPos, text);
        int delta = text.length();
        for (int i = 0; i < detached.size(); i++) {
            int newSt = Math.min(ssb.length(), starts.get(i) + delta);
            int newEn = Math.min(ssb.length(), ends.get(i) + delta);
            if (newEn >= newSt) {
                ssb.setSpan(detached.get(i), newSt, newEn, flags.get(i));
            }
        }
    }

    public static void bindUidToView(View view, String uid, String handle, String rawNick) {
        if (!(view instanceof TextView)) return;
        TextView tv = (TextView) view;
        String resolvedUid = uid != null ? uid.trim() : "";
        String cleanHandle = handle != null ? handle.trim() : "";
        if (cleanHandle.startsWith("@")) cleanHandle = cleanHandle.substring(1);
        if (resolvedUid.isEmpty() && !cleanHandle.isEmpty()) {
            String mapped = HANDLE_TO_UID.get(cleanHandle.toLowerCase(Locale.US));
            if (mapped != null) resolvedUid = mapped;
        }
        if (resolvedUid.isEmpty() || "0".equals(resolvedUid)) return;
        observeAccount(resolvedUid, cleanHandle, rawNick);
        String curClean = tv.getText() != null ? extractVisibleNicknameText(tv.getText()).trim() : "";
        String boundNick = stripMarkers(rawNick);
        boundNick = boundNick != null ? boundNick.trim() : "";
        tv.setTag(TAG_BOUND_UID, resolvedUid);
        tv.setTag(TAG_BOUND_HANDLE, cleanHandle);
        tv.setTag(TAG_BOUND_IDENTITY, !curClean.isEmpty() ? curClean : boundNick);
        trackView(tv);
        applyToTrackedTextView(tv, resolvedUid);
    }

    public static void bindProfileProtocol(Object protocol) {
        if (protocol == null) return;
        try {
            Object[] info = resolveProfileProtocolInfo(protocol);
            String uid = (String) info[0];
            String handle = (String) info[1];
            String nick = (String) info[2];
            if (uid.isEmpty()) return;
            observeAccount(uid, handle, nick);
            TextView tv = findProfileNicknameTextView(protocol);
            if (tv != null) {
                bindUidToView(tv, uid, handle, nick);
                MAIN.post(() -> {
                    TextView lateTv = findProfileNicknameTextView(protocol);
                    if (lateTv != null) bindUidToView(lateTv, uid, handle, nick);
                });
            }
        } catch (Throwable ignored) {
        }
    }

    public static CharSequence bindProfileCharSequence(Object protocol, CharSequence raw) {
        if (raw == null || protocol == null) return raw;
        try {
            Object[] info = resolveProfileProtocolInfo(protocol);
            String uid = (String) info[0];
            String handle = (String) info[1];
            String clean = extractVisibleNicknameText(raw).trim();
            if (clean.isEmpty()) return raw;
            if (!uid.isEmpty()) {
                observeAccount(uid, handle, clean);
                if (raw instanceof Spanned) {
                    SpannableStringBuilder ssb = stripHerTokSpansAndMarkers(raw);
                    GrantRecord g = HerTokConfig.isBadgesEnabled() ? getValidGrant(uid) : null;
                    if (g != null && g.mask > 0L) {
                        int ins = findBadgeInsertPos(ssb);
                        StringBuilder markers = new StringBuilder();
                        for (int i = 0; i < BADGE_COUNT; i++) {
                            if ((g.mask & (1L << i)) != 0L) markers.append((char) (MARK_FIRST + i));
                        }
                        insertAtPreservingTrailingSpans(ssb, ins, markers);
                    }
                    return ssb;
                }
                return decorateNickname(clean, uid, handle);
            }
        } catch (Throwable ignored) {
        }
        return raw;
    }

    private static Object[] resolveProfileProtocolInfo(Object protocol) {
        String uid = "";
        String handle = "";
        String nick = "";
        for (String commonGetter : new String[]{"LJIJJ", "LJLI", "getCommonInfo"}) {
            try {
                Method m = protocol.getClass().getMethod(commonGetter);
                Object common = m.invoke(protocol);
                if (common != null) {
                    Object upi = invokeAny(common, "getUserProfileInfo");
                    if (upi != null) {
                        String u = safeTrim(invokeStringGetter(upi, "getUid"));
                        String h = safeTrim(invokeStringGetter(upi, "getUsername"));
                        String n = safeTrim(stripMarkers(invokeStringGetter(upi, "getNickname")));
                        if (!u.isEmpty()) uid = u;
                        if (!h.isEmpty()) handle = h;
                        if (!n.isEmpty()) nick = n;
                        if (!uid.isEmpty()) break;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        try {
            Field f = findFieldReflect(protocol.getClass(), "LLJL");
            Object biz = f != null ? f.get(protocol) : null;
            Object desc = biz != null ? invokeAny(biz, "getDescribe") : null;
            if (desc != null && nick.isEmpty()) {
                nick = safeTrim(stripMarkers(invokeStringGetter(desc, "getText")));
            }
        } catch (Throwable ignored) {
        }
        if (uid.isEmpty() && !protocol.getClass().getName().contains("Other")) {
            AccountSnapshot me = resolveCurrentAccount();
            if (me.uid != null && !me.uid.isEmpty()) uid = me.uid.trim();
            if (handle.isEmpty() && me.handle != null) handle = me.handle.trim();
            if (nick.isEmpty() && me.nickname != null) nick = safeTrim(stripMarkers(me.nickname));
        }
        if (uid.isEmpty() && !handle.isEmpty()) {
            String key = handle.startsWith("@") ? handle.substring(1) : handle;
            String mapped = HANDLE_TO_UID.get(key.toLowerCase(Locale.US));
            if (mapped != null) uid = mapped;
        }
        return new Object[]{uid, handle, nick};
    }

    private static TextView findProfileNicknameTextView(Object protocol) {
        for (String mName : new String[]{"LJLJJLL", "LJJLJLI", "LJLILLLLZI", "Kz", "LJIILL"}) {
            try {
                Method m = protocol.getClass().getMethod(mName);
                Object res = m.invoke(protocol);
                if (res instanceof TextView) return (TextView) res;
            } catch (Throwable ignored) {
            }
        }
        try {
            Object p7k = protocol.getClass().getMethod("LJJZZI").invoke(protocol);
            if (p7k != null) {
                Field lj = findFieldReflect(p7k.getClass(), "LJ");
                Object tv = lj != null ? lj.get(p7k) : null;
                if (tv instanceof TextView) return (TextView) tv;
            }
        } catch (Throwable ignored) {
        }
        try {
            Field oykField = findFieldReflect(protocol.getClass(), "LLLILZ");
            Object oyk = oykField != null ? oykField.get(protocol) : null;
            if (oyk != null) {
                Field l2 = findFieldReflect(oyk.getClass(), "LIZIZ");
                Object tv = l2 != null ? l2.get(oyk) : null;
                if (tv instanceof TextView) return (TextView) tv;
            }
        } catch (Throwable ignored) {
        }
        try {
            Field viewField = findFieldReflect(protocol.getClass(), "LLJJJIL");
            Object v = viewField != null ? viewField.get(protocol) : null;
            if (v instanceof TextView) return (TextView) v;
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object invokeAny(Object obj, String name) {
        try {
            return obj.getClass().getMethod(name).invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Field findFieldReflect(Class<?> cls, String name) {
        Class<?> c = cls;
        while (c != null) {
            try {
                Field f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                c = c.getSuperclass();
            }
        }
        return null;
    }

    private static String safeTrim(String s) {
        return s == null ? "" : s.trim();
    }

    // ---- Inline TextView / TuxTextView Span + Accurate Badge Click Interceptor ----

    public static CharSequence processText(Object viewObj, CharSequence input) {
        if (input == null || !(viewObj instanceof TextView)) return input;
        TextView tv = (TextView) viewObj;

        if (tv instanceof EditText) {
            return containsSessionMarker(input) ? stripMarkers(input.toString()) : input;
        }

        ensureLoaded();
        boolean hasBadges = containsSessionMarker(input);
        String cleanText = extractVisibleNicknameText(input).trim();

        if (!hasBadges && (cleanText.isEmpty() || cleanText.length() > 64)) {
            return input;
        }

        // Prevent stale recycled view UIDs from leaking badges onto unrelated text
        Object boundUidTag = tv.getTag(TAG_BOUND_UID);
        if (!hasBadges && boundUidTag instanceof String && !matchesBoundIdentity(tv, (String) boundUidTag, cleanText)) {
            tv.setTag(TAG_BOUND_UID, null);
            tv.setTag(TAG_BOUND_IDENTITY, null);
            tv.setTag(TAG_BOUND_HANDLE, null);
            tv.setTag(TAG_APPLIED_SIG, null);
            boundUidTag = null;
        }

        if (!hasBadges && isCandidateIdentityText(cleanText)) {
            tv.setTag(TAG_RAW_NICK, cleanText);
            trackView(tv);
        }

        if (input instanceof Spanned && alreadyHasBadgeSpan((Spanned) input)) {
            return input;
        }

        String uid = boundUidTag instanceof String ? (String) boundUidTag : null;
        if (uid == null || uid.isEmpty()) {
            uid = resolveUidByText(cleanText);
        }

        if (!hasBadges) {
            GrantRecord rec = (uid != null && HerTokConfig.isBadgesEnabled()) ? getValidGrant(uid) : null;
            StyleRecord st = uid != null ? LIVE_STYLES.get(uid) : null;
            if ((rec != null && rec.mask > 0L) || st != null) {
                try {
                    if (rec != null && rec.mask > 0L && !HerTokConfig.isBadgesEnabled()) {
                        rec = null;
                    }
                    tv.setTag(TAG_RAW_NICK, cleanText);
                    tv.setTag(TAG_BOUND_UID, uid);
                    tv.setTag(TAG_BOUND_IDENTITY, cleanText);
                    trackView(tv);
                    return buildBadgedSpannable(tv, input, uid);
                } catch (Throwable ignored) {
                    return input;
                }
            }
            return input;
        }

        try {
            tv.setTag(TAG_RAW_NICK, cleanText);
            if (uid != null) {
                tv.setTag(TAG_BOUND_UID, uid);
                tv.setTag(TAG_BOUND_IDENTITY, cleanText);
            }
            trackView(tv);
            return buildBadgedSpannable(tv, input, uid);
        } catch (Throwable ignored) {
            return stripHerTokSpansAndMarkers(input);
        }
    }

    private static boolean matchesBoundIdentity(TextView tv, String uid, String cleanText) {
        if (cleanText.isEmpty()) return false;
        Object idTag = tv.getTag(TAG_BOUND_IDENTITY);
        if (idTag instanceof String && !((String) idTag).isEmpty() && cleanText.equals(idTag)) return true;
        String h = UID_TO_HANDLE.get(uid);
        if (h == null) {
            Object hTag = tv.getTag(TAG_BOUND_HANDLE);
            if (hTag instanceof String) h = (String) hTag;
        }
        if (h != null && !h.isEmpty()) {
            String noAt = cleanText.startsWith("@") ? cleanText.substring(1) : cleanText;
            if (noAt.equalsIgnoreCase(h)) return true;
        }
        String mapped = NICK_TO_UID.get(cleanText);
        if (uid.equals(mapped)) return true;
        return uid.equals(NICK_LOW_TO_UID.get(cleanText.toLowerCase(Locale.ROOT)));
    }

    private static boolean isCandidateIdentityText(String clean) {
        if (clean == null || clean.isEmpty() || clean.length() > 64) return false;
        boolean hasLetter = false;
        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            if (Character.isLetter(c)) {
                hasLetter = true;
                break;
            }
        }
        return hasLetter;
    }

    private static String resolveUidByText(String cleanText) {
        if (cleanText == null || cleanText.isEmpty()) return null;
        String uid = NICK_TO_UID.get(cleanText);
        if (uid != null) return uid;
        String handleQuery = cleanText.startsWith("@") ? cleanText.substring(1) : cleanText;
        uid = HANDLE_TO_UID.get(handleQuery.toLowerCase(Locale.US));
        if (uid != null) return uid;
        return NICK_LOW_TO_UID.get(cleanText.toLowerCase(Locale.ROOT));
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

    private static SpannableStringBuilder buildBadgedSpannable(TextView tv, CharSequence source, String explicitUid) {
        long fallbackMask = extractSessionMarkerMask(source);
        String cleanText = extractVisibleNicknameText(source).trim();
        String uid = explicitUid;
        if (uid == null || uid.isEmpty()) uid = resolveUidByText(cleanText);
        if (uid == null) {
            Object oldUid = tv.getTag(TAG_BOUND_UID);
            if (oldUid instanceof String) uid = (String) oldUid;
        }
        if (uid != null && !uid.isEmpty()) {
            tv.setTag(TAG_BOUND_UID, uid);
            tv.setTag(TAG_BOUND_IDENTITY, cleanText);
            if (!cleanText.isEmpty()) {
                NICK_TO_UID.put(cleanText, uid);
                NICK_LOW_TO_UID.put(cleanText.toLowerCase(Locale.ROOT), uid);
            }
        }
        final String targetUid = (uid != null && !uid.isEmpty()) ? uid : null;
        final boolean enabled = HerTokConfig.isBadgesEnabled();
        final GrantRecord rec = (enabled && targetUid != null) ? getValidGrant(targetUid) : null;
        final StyleRecord st = targetUid != null ? LIVE_STYLES.get(targetUid) : null;
        long maskToRender = (rec != null && rec.mask > 0L) ? rec.mask : (enabled ? fallbackMask : 0L);

        String sig = (rec != null ? (rec.mask + ":" + rec.colorHex + ":" + rec.label) : ("m=" + maskToRender))
                + "|" + (st != null ? (st.nickFont + ":" + st.nickColor) : "");
        tv.setTag(TAG_APPLIED_SIG, sig);

        // Preserve all native TikTok spans (e.g. LX/0EDc dropdown/verified placeholders '1'/'2')
        // while stripping stale HerTok glyphs/styles and inserting badges before trailing icon spans.
        SpannableStringBuilder ssb = stripHerTokSpansAndMarkers(source);
        int insertPos = findBadgeInsertPos(ssb);
        if (st != null && insertPos > 0) {
            applyFontAndColor(ssb, 0, insertPos, st);
        }

        if (maskToRender > 0L) {
            StringBuilder markerChars = new StringBuilder();
            int[] badgeIndices = new int[BADGE_COUNT];
            int count = 0;
            for (int i = 0; i < BADGE_COUNT; i++) {
                if ((maskToRender & (1L << i)) != 0L) {
                    markerChars.append((char) (MARK_FIRST + i));
                    badgeIndices[count++] = i;
                }
            }
            if (count > 0) {
                insertAtPreservingTrailingSpans(ssb, insertPos, markerChars);
                float pxSize = tv.getTextSize();
                int iconSize = Math.max(20, Math.round(pxSize * 0.90f));
                float density = tv.getResources().getDisplayMetrics().density;
                int gapPx = Math.max(2, Math.round(2.0f * density));
                int align = Build.VERSION.SDK_INT >= 29
                        ? DynamicDrawableSpan.ALIGN_CENTER
                        : DynamicDrawableSpan.ALIGN_BOTTOM;

                for (int k = 0; k < count; k++) {
                    int idx = badgeIndices[k];
                    int pos = insertPos + k;
                    String customHex = rec != null ? rec.colorHex : "";
                    BadgeGlyphDrawable drawable = new BadgeGlyphDrawable(idx, customHex, iconSize, gapPx);
                    drawable.setBounds(0, 0, iconSize + gapPx, iconSize);
                    ImageSpan imgSpan = new ImageSpan(drawable, align);
                    ssb.setSpan(imgSpan, pos, pos + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                    if (targetUid != null) {
                        ssb.setSpan(new BadgeClickSpan(targetUid, cleanText, idx), pos, pos + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                }
            }
        }

        if (targetUid != null && maskToRender > 0L) {
            installBadgeTapInterceptor(tv);
        }
        return ssb;
    }

    private static void applyFontAndColor(SpannableStringBuilder ssb, int start, int end, StyleRecord st) {
        if (start >= end || st == null) return;
        if (!st.nickColor.isEmpty()) {
            int col = parseColorSafe(st.nickColor, 0);
            if (col != 0) ssb.setSpan(new HerNickColorSpan(col), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        if ("mono".equals(st.nickFont)) {
            ssb.setSpan(new HerNickTypefaceSpan("monospace"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if ("serif".equals(st.nickFont)) {
            ssb.setSpan(new HerNickTypefaceSpan("serif"), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        } else if ("bold".equals(st.nickFont) || "soft".equals(st.nickFont)) {
            ssb.setSpan(new HerNickStyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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

    private static void applyToTrackedTextView(TextView tv, String explicitUid) {
        if (tv == null) return;
        CharSequence curText = tv.getText();
        Object rawTag = tv.getTag(TAG_RAW_NICK);
        CharSequence baseCs = (curText != null && curText.length() > 0)
                ? curText
                : (rawTag instanceof CharSequence ? (CharSequence) rawTag : "");
        String clean = extractVisibleNicknameText(baseCs).trim();
        if (clean.isEmpty()) return;

        String uid = explicitUid;
        if (uid == null || uid.isEmpty()) {
            Object uidTag = tv.getTag(TAG_BOUND_UID);
            if (uidTag instanceof String && matchesBoundIdentity(tv, (String) uidTag, clean)) {
                uid = (String) uidTag;
            } else {
                uid = resolveUidByText(clean);
            }
        }
        if (uid == null || uid.isEmpty()) return;

        GrantRecord rec = HerTokConfig.isBadgesEnabled() ? getValidGrant(uid) : null;
        StyleRecord st = LIVE_STYLES.get(uid);
        long expectMask = (rec != null && rec.mask > 0L) ? rec.mask : 0L;
        String targetSig = (rec != null ? (rec.mask + ":" + rec.colorHex + ":" + rec.label) : ("m=" + expectMask))
                + "|" + (st != null ? (st.nickFont + ":" + st.nickColor) : "");
        Object prevSig = tv.getTag(TAG_APPLIED_SIG);
        boolean alreadyHasSpan = curText instanceof Spanned && alreadyHasBadgeSpan((Spanned) curText);
        if (targetSig.equals(prevSig) && ((expectMask > 0L) == alreadyHasSpan)) {
            return;
        }

        if (expectMask > 0L || st != null) {
            tv.setText(buildBadgedSpannable(tv, baseCs, uid), TextView.BufferType.SPANNABLE);
        } else if (alreadyHasSpan) {
            tv.setTag(TAG_APPLIED_SIG, "");
            tv.setText(stripHerTokSpansAndMarkers(baseCs), TextView.BufferType.SPANNABLE);
        }
    }

    private static void refreshTrackedViews() {
        for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
            TextView tv = TRACKED_VIEWS.get(i).get();
            if (tv == null || !tv.isAttachedToWindow()) {
                if (tv == null) TRACKED_VIEWS.remove(i);
                continue;
            }
            applyToTrackedTextView(tv, null);
        }
    }

    /**
     * Installs a lightweight OnTouchListener guard so tapping directly on a badge glyph
     * opens the HerTok badge sheet, while tapping the username passes through untouched.
     * Avoids swapping MovementMethod so TikTok single-click / feed cell focus stay intact.
     */
    private static void installBadgeTapInterceptor(TextView tv) {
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

        float hitSlop = Math.max(4f, widget.getResources().getDisplayMetrics().density * 3f);
        for (BadgeClickSpan sp : spans) {
            int st = buffer.getSpanStart(sp);
            int en = buffer.getSpanEnd(sp);
            if (st < 0 || en <= st) continue;
            float glyphStart = layout.getPrimaryHorizontal(st);
            float glyphEnd = en <= buffer.length() ? layout.getPrimaryHorizontal(en) : (glyphStart + widget.getTextSize());
            if (glyphEnd <= glyphStart) glyphEnd = glyphStart + widget.getTextSize();
            float left = Math.min(glyphStart, glyphEnd) - hitSlop;
            float right = Math.max(glyphStart, glyphEnd) + hitSlop;
            if (x >= left && x <= right) {
                return sp;
            }
        }
        return null;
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

    public static void showActiveHoldersDialog(Activity act) {
        if (act == null || act.isFinishing()) return;
        HerTokTheme theme = HerTokTheme.resolve(act);
        float d = act.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);

        List<GrantRecord> list = getAllActiveGrants();
        ScrollView scroller = new ScrollView(act);
        scroller.setBackgroundColor(theme.bgCanvas);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);
        scroller.addView(root);

        TextView metaTv = new TextView(act);
        metaTv.setText(getLastSyncSummary() + " · активных: " + list.size());
        metaTv.setTextSize(12.5f);
        metaTv.setTextColor(theme.textSecondary);
        metaTv.setPadding(0, 0, 0, Math.round(10 * d));
        root.addView(metaTv);

        if (list.isEmpty()) {
            TextView empty = new TextView(act);
            empty.setText("Список пока пуст. Проверьте сеть или нажмите «Синхронизировать».");
            empty.setTextSize(13.5f);
            empty.setTextColor(theme.textSecondary);
            root.addView(empty);
        } else {
            for (GrantRecord rec : list) {
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(Math.round(12 * d), Math.round(10 * d), Math.round(12 * d), Math.round(10 * d));
                GradientDrawable rbg = new GradientDrawable();
                rbg.setCornerRadius(16 * d);
                rbg.setColor(theme.surfaceCard);
                rbg.setStroke(1, theme.strokeSubtle);
                row.setBackground(rbg);

                String displayTitle = !rec.handle.isEmpty() ? ("@" + rec.handle) : ("UID " + rec.uid);
                TextView titleTv = new TextView(act);
                titleTv.setTextSize(14.5f);
                titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                titleTv.setTextColor(theme.textPrimary);
                String decorated = decorateNickname(displayTitle, rec.uid, rec.handle);
                titleTv.setText(buildBadgedSpannable(titleTv, decorated, rec.uid), TextView.BufferType.SPANNABLE);
                row.addView(titleTv);

                String detail = "UID: " + rec.uid;
                if (!rec.label.isEmpty()) detail += " · " + rec.label;
                TextView subTv = new TextView(act);
                subTv.setText(detail);
                subTv.setTextSize(12f);
                subTv.setTextColor(theme.textSecondary);
                row.addView(subTv);

                row.setOnClickListener(v -> showHolderDialog(act, rec.uid, displayTitle));

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = Math.round(8 * d);
                root.addView(row, rlp);
            }
        }

        HerMaxSheet.showCenterCard(
                act,
                theme,
                "Владельцы значков HerTok",
                scroller,
                "Синхронизировать",
                v -> syncFromCloudAsync(true, (ok, msg, b) -> Toast.makeText(act, msg, Toast.LENGTH_LONG).show()),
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

    public static final class BadgeGlyphDrawable extends HerTokBadgeArt.M3BadgeDrawable {
        BadgeGlyphDrawable(int idx, String customHex, int size, int leftGap) {
            super(idx, customHex, size, leftGap);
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
}
