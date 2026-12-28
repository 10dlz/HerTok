/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipboardManager;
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
import android.text.Editable;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.TextWatcher;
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
import android.widget.FrameLayout;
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

    public static String badgeTitle(int idx) {
        switch (idx) {
            case 0: return HerLang.tr("Создатель", "Owner");
            case 1: return HerLang.tr("Верификация", "Verified");
            case 2: return "HerTok";
            case 3: return HerLang.tr("Друг", "Friend");
            case 4: return "VIP";
            case 5: return HerLang.tr("Саппортер", "Supporter");
            case 6: return HerLang.tr("Разработчик", "Developer");
            case 7: return "HerMax";
            case 8: return HerLang.tr("Модератор", "Moderator");
            case 9: return HerLang.tr("Огонёк", "Streak");
            case 10: return HerLang.tr("Китик", "Kitty");
            case 11: return HerLang.tr("Любимчик", "Sweetheart");
            case 12: return HerLang.tr("Меломан", "Music Lover");
            case 13: return HerLang.tr("Звезда", "Star");
            case 14: return HerLang.tr("Призрак", "Ghost");
            case 15: return HerLang.tr("Легенда", "Legend");
            case 16: return HerLang.tr("Какашка", "Poop");
            case 17: return HerLang.tr("Клоун", "Clown");
            case 18: return HerLang.tr("Череп", "Skull");
            case 19: return HerLang.tr("Токсик", "Toxic");
            case 20: return HerLang.tr("Бот", "Bot");
            case 21: return HerLang.tr("Бомба", "Bomb");
            case 22: return HerLang.tr("Демон", "Devil");
            case 23: return HerLang.tr("Молния", "Lightning");
            default: return "";
        }
    }

    public static String badgeDescription(int idx) {
        switch (idx) {
            case 0: return HerLang.tr("Основатель и владелец проекта HerTok", "Founder and owner of HerTok");
            case 1: return HerLang.tr("Подтверждённый аккаунт сообщества", "Verified community account");
            case 2: return HerLang.tr("Участник официальной сборки HerTok", "Official HerTok build member");
            case 3: return HerLang.tr("Близкий друг команды проекта", "Close friend of the project team");
            case 4: return HerLang.tr("Особый VIP-статус в экосистеме", "Special VIP status in the ecosystem");
            case 5: return HerLang.tr("Поддержал развитие HerTok донатом", "Supported HerTok development");
            case 6: return HerLang.tr("Участвовал в разработке и улучшении кода", "Contributed to code and development");
            case 7: return HerLang.tr("Участник экосистемы HerMax / HerGram", "HerMax / HerGram ecosystem member");
            case 8: return HerLang.tr("Следит за порядком в сообществе", "Keeps order in the community");
            case 9: return HerLang.tr("Мастер длинных серий и активности в ЛС", "Master of long streaks and DM activity");
            case 10: return HerLang.tr("Любимец и милашка комьюнити", "Community cutie and favorite");
            case 11: return HerLang.tr("Особая симпатия и тёплый вайб", "Special warmth and good vibes");
            case 12: return HerLang.tr("Делится треками и любит музыку", "Shares tracks and loves music");
            case 13: return HerLang.tr("Яркая звезда сообщества", "Bright star of the community");
            case 14: return HerLang.tr("Мастер приватности и режима призрака", "Master of privacy and Ghost Mode");
            case 15: return HerLang.tr("Легендарный статус за заслуги", "Legendary status for achievements");
            case 16: return HerLang.tr("Шутливый и мемный трофей", "Playful meme trophy");
            case 17: return HerLang.tr("Король юмора и приколов в комментах", "King of jokes and comment humor");
            case 18: return HerLang.tr("Смертельно смешной или мрачный вайб", "Deadly funny or dark vibe");
            case 19: return HerLang.tr("Дерзкий, едкий и токсичный характер", "Bold, sharp, and toxic attitude");
            case 20: return HerLang.tr("Железный разум, ИИ или бот-душа", "Iron mind, AI, or bot soul");
            case 21: return HerLang.tr("Взрывной контент и сумасшедшая энергия", "Explosive content and wild energy");
            case 22: return HerLang.tr("Харизма, рожки и дерзкий характер", "Charisma, horns, and fierce energy");
            case 23: return HerLang.tr("Молниеносная активность и реакция", "Lightning-fast activity and reaction");
            default: return "";
        }
    }

    public static final String[] BADGE_TITLES = {
        badgeTitle(0), badgeTitle(1), badgeTitle(2), badgeTitle(3), badgeTitle(4), badgeTitle(5),
        badgeTitle(6), badgeTitle(7), badgeTitle(8), badgeTitle(9), badgeTitle(10), badgeTitle(11),
        badgeTitle(12), badgeTitle(13), badgeTitle(14), badgeTitle(15), badgeTitle(16), badgeTitle(17),
        badgeTitle(18), badgeTitle(19), badgeTitle(20), badgeTitle(21), badgeTitle(22), badgeTitle(23)
    };

    public static final String[] BADGE_DESCRIPTIONS = {
        badgeDescription(0), badgeDescription(1), badgeDescription(2), badgeDescription(3),
        badgeDescription(4), badgeDescription(5), badgeDescription(6), badgeDescription(7),
        badgeDescription(8), badgeDescription(9), badgeDescription(10), badgeDescription(11),
        badgeDescription(12), badgeDescription(13), badgeDescription(14), badgeDescription(15),
        badgeDescription(16), badgeDescription(17), badgeDescription(18), badgeDescription(19),
        badgeDescription(20), badgeDescription(21), badgeDescription(22), badgeDescription(23)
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
    private static final Object TRACK_LOCK = new Object();
    private static final ArrayList<WeakReference<TextView>> TRACKED_VIEWS = new ArrayList<>();

    private static volatile PublicKey sPublicKey;
    private static volatile long sLastSyncMs = 0L;
    private static volatile int sSyncState = 0; // 0=waiting, 1=cached, 2=offline, 3=ok, 4=partial
    private static volatile String sLastSyncSummary = "";

    private static String buildSyncSummary() {
        switch (sSyncState) {
            case 1:
                return HerLang.tr("В кэше: ", "Cached: ") + activeHoldersCount() + HerLang.tr(" акк.", " acc.");
            case 2:
                return HerLang.tr("Офлайн · в кэше: ", "Offline · cached: ") + activeHoldersCount();
            case 3:
                return HerLang.tr("Синк ОК · ", "Sync OK · ") + activeHoldersCount()
                        + HerLang.tr(" акк. (", " acc. (") + formatClock(sLastSyncMs) + ")";
            case 4:
                return HerLang.tr("Частичный синк · ", "Partial sync · ") + activeHoldersCount()
                        + HerLang.tr(" акк. (", " acc. (") + formatClock(sLastSyncMs) + ")";
            case 0:
            default:
                return HerLang.tr("Ожидание синхронизации...", "Waiting for sync...");
        }
    }

    private static final int TAG_RAW_NICK = 0x7A104401;
    private static final int TAG_APPLIED_SIG = 0x7A104402;
    private static final int TAG_BOUND_UID = 0x7A104403;
    private static final int TAG_TAP_GUARD = 0x7A104404;
    private static final int TAG_BOUND_IDENTITY = 0x7A104405;
    private static final int TAG_BOUND_HANDLE = 0x7A104406;
    private static final int TAG_FRAME_OVERLAY = 0x7A104407;
    private static final int TAG_FRAME_SIG = 0x7A104408;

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
        private final int sourceKind;

        GrantRecord(String uid, String handle, long mask, long ts, String label, String colorHex, String sig, String sourceTag) {
            this(uid, handle, mask, ts, label, colorHex, sig, sourceTag, sourceTag == null ? 1 : 0);
        }

        GrantRecord(String uid, String handle, long mask, long ts, String label, String colorHex, String sig, String sourceTag, int sourceKind) {
            this.uid = uid;
            this.handle = handle == null ? "" : handle;
            this.mask = mask;
            this.timestampSec = ts;
            this.label = label == null ? "" : label;
            this.colorHex = colorHex == null ? "" : colorHex;
            this.sig = sig == null ? "" : sig;
            this.sourceKind = sourceKind;
            this.sourceTag = sourceTag == null ? HerLang.tr("Выдан в облаке HerTok", "Issued in HerTok Cloud") : sourceTag;
        }

        public String localizedSourceTag() {
            switch (sourceKind) {
                case 1: return HerLang.tr("Выдан в облаке HerTok", "Issued in HerTok Cloud");
                case 2: return HerLang.tr("Выдан напрямую админом HerTok", "Issued directly by HerTok admin");
                case 3: return HerLang.tr("Активирован по коду/ссылке", "Redeemed via code/link");
                case 4: return HerLang.tr("Выдан напрямую админом HerTok + код", "Issued directly by HerTok admin + code");
                default: return sourceTag;
            }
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
        public final String anthemTitle;
        public final String anthemAuthor;
        public final String anthemUrl;
        public final String anthemCover;
        public final long ts;

        StyleRecord(String uid, String handle, String nickFont, String nickColor, String frame, String frameColor, String vibe, long ts) {
            this(uid, handle, nickFont, nickColor, frame, frameColor, vibe, "", "", "", "", ts);
        }

        StyleRecord(String uid, String handle, String nickFont, String nickColor, String frame, String frameColor,
                    String vibe, String anthemTitle, String anthemAuthor, String anthemUrl, String anthemCover, long ts) {
            this.uid = uid;
            this.handle = handle == null ? "" : handle;
            this.nickFont = nickFont == null ? "normal" : nickFont;
            this.nickColor = nickColor == null ? "" : nickColor;
            this.frame = frame == null ? "none" : frame;
            this.frameColor = frameColor == null ? "theme" : frameColor;
            this.vibe = vibe == null ? "" : vibe;
            this.anthemTitle = anthemTitle == null ? "" : anthemTitle;
            this.anthemAuthor = anthemAuthor == null ? "" : anthemAuthor;
            this.anthemUrl = anthemUrl == null ? "" : anthemUrl;
            this.anthemCover = anthemCover == null ? "" : anthemCover;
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
                sSyncState = 1;
                sLastSyncSummary = buildSyncSummary();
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
                MAIN.post(() -> callback.onComplete(false,
                        HerLang.tr("Значки отключены в настройках", "Badges are disabled in settings"),
                        Collections.emptyList()));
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

                if (grantsRaw == null && vmetaRaw == null && vclaimsRaw == null && stylesRaw == null
                        && !base.equals(HerTokConfig.LEGACY_RTDB_BASE)) {
                    String fb = HerTokConfig.LEGACY_RTDB_BASE;
                    grantsRaw = httpGetTextWithRetry(fb + "/grants.json", 1);
                    vmetaRaw = httpGetTextWithRetry(fb + "/vmeta.json", 1);
                    vclaimsRaw = httpGetTextWithRetry(fb + "/vclaims.json", 1);
                    stylesRaw = httpGetTextWithRetry(fb + "/styles.json", 1);
                }

                if (grantsRaw == null && vmetaRaw == null && vclaimsRaw == null && stylesRaw == null) {
                    sSyncState = 2;
                    sLastSyncSummary = buildSyncSummary();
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
                sSyncState = allNodesFetched ? 3 : 4;
                sLastSyncSummary = buildSyncSummary();
                if (changed) {
                    MAIN.post(HerTokBadges::refreshTrackedViews);
                }
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(allNodesFetched, sLastSyncSummary, getCachedBadges()));
                }
            } catch (Throwable t) {
                sSyncState = 2;
                sLastSyncSummary = buildSyncSummary();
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
            if (callback != null) MAIN.post(() -> callback.onResult(false,
                    HerLang.tr("Открой свой профиль TikTok один раз", "Open your TikTok profile once"), ""));
            return;
        }
        final String handle = me.handle == null ? "" : me.handle.trim();
        final String font = HerTokConfig.getProfNickFont();
        final String nickColor = HerTokConfig.getProfNickColor();
        final String frame = HerTokConfig.getProfFrame();
        final String frameColor = HerTokConfig.getProfFrameColor();
        final String vibe = HerTokConfig.getProfVibe();
        final HerMusicHub.MusicTrack anthem = HerMusicHub.getOwnProfileAnthem();
        final String at = anthem != null ? anthem.title : "";
        final String aa = anthem != null ? anthem.author : "";
        final String au = anthem != null ? anthem.audioUrl : "";
        final String ac = anthem != null ? anthem.coverUrl : "";
        final long ts = System.currentTimeMillis() / 1000L;

        LIVE_STYLES.put(uid, new StyleRecord(uid, handle, font, nickColor, frame, frameColor, vibe, at, aa, au, ac, ts));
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
                if (!au.isEmpty()) {
                    body.put("at", at.length() > 64 ? at.substring(0, 64) : at);
                    body.put("aa", aa.length() > 48 ? aa.substring(0, 48) : aa);
                    body.put("au", au);
                    if (!ac.isEmpty()) body.put("ac", ac);
                }
                int code = httpPutJson(getRtdbBase() + "/styles/" + URLEncoder.encode(uid, "UTF-8") + ".json", body.toString());
                if (callback != null) {
                    MAIN.post(() -> callback.onResult(code >= 200 && code < 300,
                            code >= 200 && code < 300
                                    ? HerLang.tr("Стиль профиля обновлён в облаке", "Profile style updated in cloud")
                                    : "HTTP " + code,
                            uid));
                }
            } catch (Throwable t) {
                if (callback != null) MAIN.post(() -> callback.onResult(false,
                        HerLang.tr("Ошибка сети: ", "Network error: ") + t.getMessage(), uid));
            }
        });
    }

    private static String getRtdbBase() {
        String base = HerTokConfig.getString(HerTokConfig.KEY_BADGE_SERVER, HerTokConfig.RTDB_BASE);
        if (base.isEmpty() || base.contains("vercel.app")
                || base.contains("firebasedatabase.app") || base.contains("pages.dev")) {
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
                    verified.put(uid, new GrantRecord(uid, handle, mask, ts, label, color, sig,
                            HerLang.tr("Выдан напрямую админом HerTok", "Issued directly by HerTok admin"), 2));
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
                            verified.put(uid, new GrantRecord(uid, handle, vMask, claimTs, vLb, vCl, vSig,
                                    HerLang.tr("Активирован по коду/ссылке", "Redeemed via code/link"), 3));
                        } else if (existing.mask > 0L) {
                            String mergedHandle = existing.handle.isEmpty() ? handle : existing.handle;
                            String mergedLb = existing.label.isEmpty() ? vLb : existing.label;
                            String mergedCl = existing.colorHex.isEmpty() ? vCl : existing.colorHex;
                            int mergedKind = (existing.sourceKind == 2) ? 4 : 0;
                            String mergedTag = (existing.sourceKind == 2)
                                    ? HerLang.tr("Выдан напрямую админом HerTok + код", "Issued directly by HerTok admin + code")
                                    : (existing.localizedSourceTag() + HerLang.tr(" + код", " + code"));
                            verified.put(uid, new GrantRecord(
                                    uid,
                                    mergedHandle,
                                    existing.mask | vMask,
                                    Math.max(existing.timestampSec, claimTs),
                                    mergedLb,
                                    mergedCl,
                                    existing.sig,
                                    mergedTag,
                                    mergedKind));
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
                            o.optString("at", ""),
                            o.optString("aa", ""),
                            o.optString("au", ""),
                            o.optString("ac", ""),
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
                    || !mine.vibe.equals(other.vibe)
                    || !mine.anthemUrl.equals(other.anthemUrl)) {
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
        return buildSyncSummary();
    }

    public static List<BadgeItem> getBadgeItemsForTarget(String uidOrHandle) {
        GrantRecord g = getValidGrantByTarget(uidOrHandle);
        if (g == null) return Collections.emptyList();
        return grantToBadgeItems(g);
    }

    public static List<BadgeItem> getAllCatalogBadges() {
        List<BadgeItem> out = new ArrayList<>(BADGE_COUNT);
        for (int i = 0; i < BADGE_COUNT; i++) {
            out.add(new BadgeItem(i, 1L << i, BADGE_CODES[i], badgeTitle(i), BADGE_COLORS[i], badgeDescription(i)));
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
                out.add(new BadgeItem(i, bit, BADGE_CODES[i], badgeTitle(i), color, badgeDescription(i)));
            }
        }
        return out;
    }

    public static String formatMaskRussian(long mask) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < BADGE_COUNT; i++) {
            if ((mask & (1L << i)) != 0L) {
                if (sb.length() > 0) sb.append(" · ");
                sb.append(badgeTitle(i));
            }
        }
        return sb.length() == 0 ? HerLang.tr("нет значков", "no badges") : sb.toString();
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
                applyProfileAvatarDecorNear(tv, uid);
                HerProfilePro.attachNearProfileView(tv, uid, handle);
                MAIN.post(() -> {
                    TextView lateTv = findProfileNicknameTextView(protocol);
                    if (lateTv != null) {
                        bindUidToView(lateTv, uid, handle, nick);
                        applyProfileAvatarDecorNear(lateTv, uid);
                        HerProfilePro.attachNearProfileView(lateTv, uid, handle);
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static StyleRecord resolveEffectiveStyle(String uid) {
        if (uid == null || uid.isEmpty()) return null;
        StyleRecord cloud = LIVE_STYLES.get(uid.trim());
        String myUid = resolveCurrentAccount().uid;
        if (myUid != null && !myUid.isEmpty() && myUid.equals(uid.trim())) {
            String localFr = HerTokConfig.getProfFrame();
            String localFc = HerTokConfig.getProfFrameColor();
            String localFont = HerTokConfig.getProfNickFont();
            String localNc = HerTokConfig.getProfNickColor();
            String localVibe = HerTokConfig.getProfVibe();
            boolean hasLocal = !"none".equals(localFr) || !"normal".equals(localFont)
                    || !localNc.isEmpty() || !localVibe.isEmpty();
            if (cloud == null && hasLocal) {
                return new StyleRecord(uid, "", localFont, localNc, localFr, localFc, localVibe, 0L);
            }
        }
        return cloud;
    }

    private static void applyProfileAvatarDecorNear(TextView anchorTv, String uid) {
        if (anchorTv == null || uid == null || uid.isEmpty()) return;
        try {
            StyleRecord st = resolveEffectiveStyle(uid);
            String frame = st != null ? st.frame : "none";
            if (frame == null || frame.isEmpty() || "none".equals(frame)) {
                return;
            }
            View headerRoot = locateProfileHeaderScope(anchorTv);
            if (!(headerRoot instanceof ViewGroup)) return;
            View avatarView = findProfileAvatarCandidate((ViewGroup) headerRoot, anchorTv.getResources().getDisplayMetrics().density, 0);
            if (avatarView == null) return;

            String frameColor = st != null ? st.frameColor : "theme";
            String wantSig = frame + "|" + frameColor;
            Object curSig = avatarView.getTag(TAG_FRAME_SIG);
            if (wantSig.equals(curSig)) return;
            avatarView.setTag(TAG_FRAME_SIG, wantSig);

            Object oldDr = avatarView.getTag(TAG_FRAME_OVERLAY);
            if (oldDr instanceof Drawable) {
                avatarView.getOverlay().remove((Drawable) oldDr);
                avatarView.setTag(TAG_FRAME_OVERLAY, null);
            }
            if (frame == null || frame.isEmpty() || "none".equals(frame)) return;

            final Drawable frameDrawable = HerProfileDecor.buildAvatarFrameDrawable(
                    avatarView.getContext(), frame, frameColor);
            int w = avatarView.getWidth();
            int h = avatarView.getHeight();
            if (w > 0 && h > 0) {
                frameDrawable.setBounds(0, 0, w, h);
                avatarView.getOverlay().add(frameDrawable);
                avatarView.setTag(TAG_FRAME_OVERLAY, frameDrawable);
            } else {
                avatarView.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                    int nw = r - l;
                    int nh = b - t;
                    Object attached = v.getTag(TAG_FRAME_OVERLAY);
                    if (nw > 0 && nh > 0 && attached instanceof Drawable) {
                        ((Drawable) attached).setBounds(0, 0, nw, nh);
                    }
                });
                avatarView.post(() -> {
                    int lw = avatarView.getWidth();
                    int lh = avatarView.getHeight();
                    if (lw > 0 && lh > 0) {
                        frameDrawable.setBounds(0, 0, lw, lh);
                        avatarView.getOverlay().add(frameDrawable);
                        avatarView.setTag(TAG_FRAME_OVERLAY, frameDrawable);
                    }
                });
            }
        } catch (Throwable ignored) {
        }
    }

    private static View locateProfileHeaderScope(View v) {
        View cur = v;
        int maxH = Math.round(v.getResources().getDisplayMetrics().heightPixels * 0.56f);
        for (int step = 0; cur != null && step < 7; step++) {
            Object p = cur.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            if (pv.getId() == android.R.id.content || (pv.getHeight() > maxH && cur.getHeight() > 80)) break;
            cur = pv;
        }
        return cur;
    }

    private static View findProfileAvatarCandidate(ViewGroup vg, float d, int depth) {
        if (vg == null || depth > 7) return null;
        int minPx = Math.round(58 * d);
        int maxPx = Math.round(136 * d);
        int tolPx = Math.round(14 * d);
        for (int i = 0; i < vg.getChildCount(); i++) {
            View ch = vg.getChildAt(i);
            if (ch.getVisibility() != View.VISIBLE) continue;
            int w = ch.getWidth();
            int h = ch.getHeight();
            if (w >= minPx && w <= maxPx && h >= minPx && h <= maxPx && Math.abs(w - h) <= tolPx) {
                String cls = ch.getClass().getName().toLowerCase(Locale.ROOT);
                if (ch instanceof ImageView || cls.contains("avatar") || cls.contains("drawee") || cls.contains("image")) {
                    return ch;
                }
            }
            if (ch instanceof ViewGroup) {
                View hit = findProfileAvatarCandidate((ViewGroup) ch, d, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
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

    private static final int TAG_TRACKED_BADGE_VIEW = 0x7A10B4E1;

    public static CharSequence processText(Object viewObj, CharSequence input) {
        if (input == null || input.length() == 0 || !(viewObj instanceof TextView)) return input;
        TextView tv = (TextView) viewObj;

        if (tv instanceof EditText) {
            return containsSessionMarker(input) ? stripMarkers(input.toString()) : input;
        }

        final boolean hasBadges = containsSessionMarker(input);
        if (!hasBadges) {
            int len = input.length();
            if (len < 2 || len > 72 || !hasAnyLetterFast(input)) {
                return input;
            }
        }

        ensureLoaded();
        if (!hasBadges && tv.getTag(TAG_BOUND_UID) == null
                && NICK_TO_UID.isEmpty() && NICK_LOW_TO_UID.isEmpty()
                && HANDLE_TO_UID.isEmpty() && LIVE_STYLES.isEmpty()) {
            return input;
        }

        String cleanText = hasBadges
                ? extractVisibleNicknameText(input).trim()
                : input.toString().trim();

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
        if (clean == null || clean.length() < 2 || clean.length() > 64) return false;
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

    private static boolean hasAnyLetterFast(CharSequence cs) {
        int n = cs.length();
        for (int i = 0; i < n; i++) {
            if (Character.isLetter(cs.charAt(i))) return true;
        }
        return false;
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
        if (tv == null) return;
        if (Boolean.TRUE.equals(tv.getTag(TAG_TRACKED_BADGE_VIEW))) return;
        tv.setTag(TAG_TRACKED_BADGE_VIEW, Boolean.TRUE);
        int cap = HerTokConfig.isWeakPhoneMode() ? 60 : 160;
        synchronized (TRACK_LOCK) {
            for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
                TextView existing = TRACKED_VIEWS.get(i).get();
                if (existing == null) {
                    TRACKED_VIEWS.remove(i);
                } else if (existing == tv) {
                    return;
                }
            }
            while (TRACKED_VIEWS.size() >= cap) {
                TRACKED_VIEWS.remove(0);
            }
            TRACKED_VIEWS.add(new WeakReference<>(tv));
        }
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
        List<TextView> live = new ArrayList<>();
        synchronized (TRACK_LOCK) {
            for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
                TextView tv = TRACKED_VIEWS.get(i).get();
                if (tv == null) {
                    TRACKED_VIEWS.remove(i);
                    continue;
                }
                if (tv.isAttachedToWindow()) {
                    live.add(tv);
                }
            }
        }
        for (int i = 0; i < live.size(); i++) {
            applyToTrackedTextView(live.get(i), null);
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
        Activity act = HerMaxSheet.unwrapActivity(ctx);
        if (act == null || act.isFinishing()) return;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final GrantRecord rec = getValidGrant(uid);
        final StyleRecord style = resolveEffectiveStyle(uid);
        String handle = UID_TO_HANDLE.get(uid);
        if (handle == null && rec != null) handle = rec.handle;
        if ((handle == null || handle.isEmpty()) && style != null) handle = style.handle;

        final float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        float cardRad = theme.isMinimal() ? 12 * d : (theme.isIosGlass() ? 18 * d : 22 * d);
        LinearLayout hero = new LinearLayout(act);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(Math.round(14 * d), Math.round(13 * d), Math.round(14 * d), Math.round(13 * d));
        hero.setBackground(HerMaxShapes.squircleCard(theme.surfaceElevated, theme.strokeSubtle, cardRad));

        TextView eyebrow = new TextView(act);
        eyebrow.setText(HerLang.tr("ПРОФИЛЬ ЗНАЧКОВ HERTOK", "HERTOK BADGE PROFILE"));
        eyebrow.setTextSize(10f);
        eyebrow.setLetterSpacing(0.06f);
        eyebrow.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        eyebrow.setTextColor(theme.primaryAccent);
        hero.addView(eyebrow);

        TextView nameTv = new TextView(act);
        String title = (displayName != null && !displayName.isEmpty()) ? displayName : ("UID " + uid);
        nameTv.setText(title);
        nameTv.setTextSize(17.5f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setTextColor(theme.textPrimary);
        nameTv.setPadding(0, Math.round(2 * d), 0, 0);
        hero.addView(nameTv);

        String sub = (handle != null && !handle.isEmpty() ? "@" + handle + " · " : "") + "ID: " + uid;
        TextView subTv = new TextView(act);
        subTv.setText(sub);
        subTv.setTextSize(12f);
        subTv.setTextColor(theme.textSecondary);
        hero.addView(subTv);

        if (style != null && (!style.vibe.isEmpty() || !"none".equals(style.frame))) {
            LinearLayout metaChips = new LinearLayout(act);
            metaChips.setOrientation(LinearLayout.HORIZONTAL);
            metaChips.setPadding(0, Math.round(8 * d), 0, 0);
            if (!style.vibe.isEmpty()) {
                TextView vibeChip = new TextView(act);
                vibeChip.setText(HerLang.tr("Вайб: ", "Vibe: ") + style.vibe);
                vibeChip.setTextSize(11.5f);
                vibeChip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                vibeChip.setTextColor(theme.primaryAccent);
                vibeChip.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
                vibeChip.setBackground(HerMaxShapes.squircleCard(
                        theme.primaryContainer, theme.isMinimal() ? theme.strokeSubtle : 0,
                        theme.isMinimal() ? 6 * d : 999f));
                LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                vlp.rightMargin = Math.round(6 * d);
                metaChips.addView(vibeChip, vlp);
            }
            if (!"none".equals(style.frame)) {
                TextView frChip = new TextView(act);
                frChip.setText(HerLang.tr("Рамка: ", "Frame: ") + HerProfileDecor.shapeTitle(style.frame));
                frChip.setTextSize(11.5f);
                frChip.setTextColor(theme.textPrimary);
                frChip.setPadding(Math.round(10 * d), Math.round(5 * d), Math.round(10 * d), Math.round(5 * d));
                frChip.setBackground(HerMaxShapes.squircleCard(
                        theme.surfaceCard, theme.strokeSubtle, theme.isMinimal() ? 6 * d : 999f));
                metaChips.addView(frChip);
            }
            hero.addView(metaChips);
        }

        if (rec != null && (!rec.label.isEmpty() || !rec.sourceTag.isEmpty())) {
            String dateStr = rec.timestampSec > 0L
                    ? new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(new Date(rec.timestampSec * 1000L))
                    : "";
            String originText = HerLang.tr("Выдача: ", "Issued: ") + (rec.label.isEmpty() ? rec.localizedSourceTag() : rec.label);
            if (!dateStr.isEmpty()) originText += " · " + dateStr;
            TextView origTv = new TextView(act);
            origTv.setText(originText);
            origTv.setTextSize(11.8f);
            origTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            origTv.setTextColor(theme.badgeTint);
            origTv.setPadding(0, Math.round(7 * d), 0, 0);
            hero.addView(origTv);
        }

        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hlp.bottomMargin = Math.round(10 * d);
        sheet.addView(hero, hlp);

        ScrollView scroller = new ScrollView(act);
        scroller.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);

        int itemCount = 0;
        if (rec != null && rec.mask > 0L) {
            List<BadgeItem> items = grantToBadgeItems(rec);
            if (tappedIdx >= 0) {
                Collections.sort(items, (a, b) -> {
                    if (a.index == tappedIdx) return -1;
                    if (b.index == tappedIdx) return 1;
                    return Integer.compare(a.index, b.index);
                });
            }
            itemCount = items.size();
            for (int i = 0; i < items.size(); i++) {
                BadgeItem item = items.get(i);
                boolean isHighlighted = (item.index == tappedIdx);
                int pos = items.size() == 1
                        ? HerMaxShapes.POS_SINGLE
                        : (i == 0 ? HerMaxShapes.POS_TOP : (i == items.size() - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));

                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(13 * d), Math.round(11 * d), Math.round(13 * d), Math.round(11 * d));
                if (theme.isIosGlass() || theme.isMinimal()) {
                    row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, 56f));
                } else {
                    row.setBackground(HerMaxShapes.squircleCard(
                            isHighlighted ? theme.primaryContainer : theme.surfaceElevated,
                            isHighlighted ? theme.primaryAccent : theme.strokeSubtle,
                            18 * d));
                }

                ImageView ico = new ImageView(act);
                int icoSz = Math.round(34 * d);
                ico.setImageDrawable(new BadgeGlyphDrawable(item.index, item.colorHex, icoSz, 0));
                row.addView(ico, new LinearLayout.LayoutParams(icoSz, icoSz));

                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Math.round(12 * d);

                TextView tTv = new TextView(act);
                tTv.setText(item.title + (isHighlighted ? HerLang.tr(" · выбран", " · selected") : ""));
                tTv.setTextSize(14.5f);
                tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tTv.setTextColor(isHighlighted ? theme.primaryAccent : theme.textPrimary);
                col.addView(tTv);

                TextView dTv = new TextView(act);
                dTv.setText(item.description);
                dTv.setTextSize(12f);
                dTv.setTextColor(theme.textSecondary);
                col.addView(dTv);
                row.addView(col, clp);

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
                list.addView(row, rlp);
            }
        } else {
            TextView empty = new TextView(act);
            empty.setText(HerLang.tr("Активных значков пока нет. Активируй промокод или открой каталог всех значков.",
                    "No active badges yet. Redeem a promo code or open the full badge catalog."));
            empty.setTextSize(13.5f);
            empty.setTextColor(theme.textSecondary);
            empty.setPadding(Math.round(4 * d), Math.round(8 * d), Math.round(4 * d), Math.round(8 * d));
            list.addView(empty);
        }

        scroller.addView(list);
        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.44f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (itemCount > 4) slp.height = maxH;
        slp.bottomMargin = Math.round(12 * d);
        sheet.addView(scroller, slp);

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.8f);
        clp.rightMargin = Math.round(6 * d);
        actions.addView(closeBtn, clp);

        TextView catBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Все (24)", "All (24)"), 0, v -> {
            dlg.dismiss();
            showBadgeCatalogSheet(act);
        });
        LinearLayout.LayoutParams catLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        catLp.rightMargin = Math.round(6 * d);
        actions.addView(catBtn, catLp);

        TextView codeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Ввести код", "Redeem code"), 1, v -> {
            dlg.dismiss();
            showRedeemCodeDialog(act, null);
        });
        actions.addView(codeBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.05f));
        sheet.addView(actions);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    public static void showActiveHoldersDialog(final Activity act) {
        if (act == null || act.isFinishing()) return;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Владельцы значков HerTok", "HerTok Badge Holders"),
                getLastSyncSummary() + HerLang.tr(" · активных: ", " · active: ") + activeHoldersCount());

        final EditText searchEt = HerMaxSheet.makeMaterialInput(act, theme,
                HerLang.tr("Поиск по @нику, UID или описанию...", "Search by @handle, UID or label..."), "");
        searchEt.setSingleLine(true);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        searchLp.bottomMargin = Math.round(10 * d);
        sheet.addView(searchEt, searchLp);

        ScrollView scroller = new ScrollView(act);
        scroller.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);

        final Runnable rebuildList = () -> {
            list.removeAllViews();
            String q = searchEt.getText() != null ? searchEt.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
            List<GrantRecord> raw = getAllActiveGrants();
            List<GrantRecord> filtered = new ArrayList<>();
            for (GrantRecord r : raw) {
                if (q.isEmpty() || r.uid.toLowerCase(Locale.ROOT).contains(q)
                        || r.handle.toLowerCase(Locale.ROOT).contains(q)
                        || r.label.toLowerCase(Locale.ROOT).contains(q)) {
                    filtered.add(r);
                }
            }
            if (filtered.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(raw.isEmpty()
                        ? HerLang.tr("Список пока пуст. Проверь сеть и нажми «Обновить из облака».",
                                "List is empty. Check connection and tap \"Sync from cloud\".")
                        : (HerLang.tr("Никто не найден по запросу «", "No matches for \"") + q + HerLang.tr("»", "\"")));
                empty.setTextSize(13.5f);
                empty.setTextColor(theme.textSecondary);
                empty.setPadding(Math.round(4 * d), Math.round(12 * d), Math.round(4 * d), Math.round(12 * d));
                list.addView(empty);
                return;
            }
            int sz = filtered.size();
            for (int i = 0; i < sz; i++) {
                final GrantRecord rec = filtered.get(i);
                int pos = sz == 1
                        ? HerMaxShapes.POS_SINGLE
                        : (i == 0 ? HerMaxShapes.POS_TOP : (i == sz - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));
                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setPadding(Math.round(14 * d), Math.round(11 * d), Math.round(14 * d), Math.round(11 * d));
                if (theme.isIosGlass() || theme.isMinimal()) {
                    row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, 14f));
                } else {
                    row.setBackground(HerMaxShapes.rippleSquircle(
                            theme.surfaceElevated, theme.primaryContainer, theme.strokeSubtle, 16 * d));
                }

                final String displayTitle = !rec.handle.isEmpty() ? ("@" + rec.handle) : ("UID " + rec.uid);
                TextView titleTv = new TextView(act);
                titleTv.setTextSize(14.8f);
                titleTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                titleTv.setTextColor(theme.textPrimary);
                String decorated = decorateNickname(displayTitle, rec.uid, rec.handle);
                titleTv.setText(buildBadgedSpannable(titleTv, decorated, rec.uid), TextView.BufferType.SPANNABLE);
                row.addView(titleTv);

                StyleRecord st = LIVE_STYLES.get(rec.uid);
                StringBuilder detail = new StringBuilder("UID: ").append(rec.uid);
                if (!rec.label.isEmpty()) detail.append(" · ").append(rec.label);
                if (st != null && !"none".equals(st.frame)) {
                    detail.append(HerLang.tr(" · Рамка: ", " · Frame: ")).append(HerProfileDecor.shapeTitle(st.frame));
                }
                TextView subTv = new TextView(act);
                subTv.setText(detail.toString());
                subTv.setTextSize(11.8f);
                subTv.setSingleLine(true);
                subTv.setEllipsize(TextUtils.TruncateAt.END);
                subTv.setTextColor(theme.textSecondary);
                subTv.setPadding(0, Math.round(2 * d), 0, 0);
                row.addView(subTv);

                HerMotion.touch(row);
                row.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    dlg.dismiss();
                    showHolderDialog(act, rec.uid, displayTitle);
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
                list.addView(row, rlp);
            }
        };

        searchEt.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { rebuildList.run(); }
        });
        rebuildList.run();

        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.48f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH);
        svLp.bottomMargin = Math.round(12 * d);
        sheet.addView(scroller, svLp);

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.85f);
        clp.rightMargin = Math.round(8 * d);
        actions.addView(closeBtn, clp);

        final TextView syncBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Обновить из облака", "Sync from cloud"), 1, null);
        syncBtn.setOnClickListener(v -> {
            syncBtn.setText(HerLang.tr("Синхронизация...", "Syncing..."));
            syncBtn.setAlpha(0.7f);
            syncFromCloudAsync(true, (ok, msg, b) -> {
                if (!dlg.isShowing() || act.isFinishing()) return;
                syncBtn.setAlpha(1f);
                syncBtn.setText(HerLang.tr("Обновить из облака", "Sync from cloud"));
                rebuildList.run();
                HerMaxSheet.showFloatingBanner(act,
                        ok ? HerLang.tr("Значки обновлены", "Badges updated") : HerLang.tr("Ошибка синка", "Sync failed"),
                        msg, ok ? HerMaxShapes.GlyphDrawable.ICON_CHECK : HerMaxShapes.GlyphDrawable.ICON_INFO,
                        ok ? 100 : -1);
            });
        });
        actions.addView(syncBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        sheet.addView(actions);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    /**
     * Interactive 3-Style 24-Badge Catalog & Ownership Showcase Bottom Sheet.
     */
    public static void showBadgeCatalogSheet(final Activity act) {
        if (act == null || act.isFinishing()) return;
        ensureLoaded();
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final AccountSnapshot me = resolveCurrentAccount();
        final GrantRecord myGrant = (me.uid != null && !me.uid.isEmpty()) ? getValidGrant(me.uid) : null;
        final long myMask = myGrant != null ? myGrant.mask : 0L;

        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);

        int myOwned = Long.bitCount(myMask & ((1L << BADGE_COUNT) - 1L));
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Каталог 24 значков HerTok", "24 HerTok Badges Catalog"),
                HerLang.trFmt("У тебя открыто: %d из %d векторных бейджей", "Unlocked: %d of %d vector badges", myOwned, BADGE_COUNT));

        final int[] filterTab = {0}; // 0=all, 1=owned
        LinearLayout tabsRow = new LinearLayout(act);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(0, 0, 0, Math.round(10 * d));
        final TextView tabAll = new TextView(act);
        final TextView tabOwned = new TextView(act);

        ScrollView scroller = new ScrollView(act);
        scroller.setVerticalScrollBarEnabled(false);
        final LinearLayout list = new LinearLayout(act);
        list.setOrientation(LinearLayout.VERTICAL);
        scroller.addView(list);

        final Runnable styleTabsAndBuild = () -> {
            float rad = theme.isMinimal() ? 8 * d : 999f;
            TextView[] tabs = {tabAll, tabOwned};
            String[] lbls = {
                    HerLang.tr("Все значки (", "All badges (") + BADGE_COUNT + ")",
                    HerLang.tr("Мои (", "Mine (") + myOwned + ")"
            };
            for (int ti = 0; ti < 2; ti++) {
                boolean active = filterTab[0] == ti;
                tabs[ti].setText(lbls[ti]);
                tabs[ti].setTextSize(12.5f);
                tabs[ti].setGravity(Gravity.CENTER);
                tabs[ti].setTypeface(Typeface.create("sans-serif-medium", active ? Typeface.BOLD : Typeface.NORMAL));
                tabs[ti].setTextColor(active ? theme.onPrimaryAccent : theme.textPrimary);
                tabs[ti].setPadding(Math.round(14 * d), Math.round(8 * d), Math.round(14 * d), Math.round(8 * d));
                tabs[ti].setBackground(HerMaxShapes.rippleSquircle(
                        active ? theme.primaryAccent : theme.surfaceElevated,
                        theme.primaryContainer, active ? 0 : theme.strokeSubtle, rad));
            }

            list.removeAllViews();
            List<BadgeItem> all = getAllCatalogBadges();
            List<BadgeItem> shown = new ArrayList<>();
            for (BadgeItem b : all) {
                if (filterTab[0] == 1 && (myMask & b.bit) == 0L) continue;
                shown.add(b);
            }
            if (shown.isEmpty()) {
                TextView empty = new TextView(act);
                empty.setText(HerLang.tr("На этом аккаунте пока нет активированных значков. Активируй промокод в HerTok!",
                        "This account has no unlocked badges yet. Redeem a promo code in HerTok!"));
                empty.setTextSize(13.5f);
                empty.setTextColor(theme.textSecondary);
                empty.setPadding(Math.round(4 * d), Math.round(14 * d), Math.round(4 * d), Math.round(14 * d));
                list.addView(empty);
                return;
            }

            int sz = shown.size();
            for (int i = 0; i < sz; i++) {
                final BadgeItem item = shown.get(i);
                final boolean owned = (myMask & item.bit) != 0L;
                int pos = sz == 1
                        ? HerMaxShapes.POS_SINGLE
                        : (i == 0 ? HerMaxShapes.POS_TOP : (i == sz - 1 ? HerMaxShapes.POS_BOT : HerMaxShapes.POS_MID));

                LinearLayout row = new LinearLayout(act);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Math.round(13 * d), Math.round(11 * d), Math.round(13 * d), Math.round(11 * d));
                if (theme.isIosGlass() || theme.isMinimal()) {
                    row.setBackground(HerMaxShapes.styleGroupItem(theme, pos, d, 58f));
                } else {
                    row.setBackground(HerMaxShapes.squircleCard(
                            owned ? theme.primaryContainer : theme.surfaceElevated,
                            owned ? theme.primaryAccent : theme.strokeSubtle, 18 * d));
                }

                ImageView ico = new ImageView(act);
                int icoSz = Math.round(36 * d);
                String customHex = (owned && myGrant != null && !myGrant.colorHex.isEmpty()) ? myGrant.colorHex : item.colorHex;
                ico.setImageDrawable(new BadgeGlyphDrawable(item.index, customHex, icoSz, 0));
                if (!owned) ico.setAlpha(0.76f);
                row.addView(ico, new LinearLayout.LayoutParams(icoSz, icoSz));

                LinearLayout col = new LinearLayout(act);
                col.setOrientation(LinearLayout.VERTICAL);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Math.round(12 * d);
                clp.rightMargin = Math.round(8 * d);

                TextView tTv = new TextView(act);
                tTv.setText(item.title);
                tTv.setTextSize(14.5f);
                tTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                tTv.setTextColor(theme.textPrimary);
                col.addView(tTv);

                TextView dTv = new TextView(act);
                dTv.setText(item.description);
                dTv.setTextSize(11.8f);
                dTv.setTextColor(theme.textSecondary);
                col.addView(dTv);
                row.addView(col, clp);

                TextView stPill = new TextView(act);
                stPill.setText(owned ? HerLang.tr("Открыт", "Owned") : HerLang.tr("Код", "Code"));
                stPill.setTextSize(11f);
                stPill.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                stPill.setTextColor(owned ? (theme.isIosGlass() ? 0xFF34C759 : 0xFF16A34A) : theme.textSecondary);
                int pBg = owned
                        ? (theme.isDark ? 0x2622C55E : 0x1A16A34A)
                        : (theme.isDark ? 0x1AFFFFFF : 0x10000000);
                stPill.setPadding(Math.round(9 * d), Math.round(4 * d), Math.round(9 * d), Math.round(4 * d));
                stPill.setBackground(HerMaxShapes.squircleCard(pBg, 0, theme.isMinimal() ? 6 * d : 999f));
                row.addView(stPill);

                row.setOnClickListener(v -> {
                    HerMotion.hapticTick(v);
                    if (!owned) {
                        dlg.dismiss();
                        showRedeemCodeDialog(act, null);
                    } else if (me.uid != null && !me.uid.isEmpty()) {
                        dlg.dismiss();
                        showHolderDialog(act, me.uid, me.nickname.isEmpty() ? ("@" + me.handle) : me.nickname, item.index);
                    }
                });

                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = (theme.isIosGlass() || theme.isMinimal()) ? 0 : Math.round(7 * d);
                list.addView(row, rlp);
            }
        };

        LinearLayout.LayoutParams tlLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlLp.rightMargin = Math.round(8 * d);
        tabsRow.addView(tabAll, tlLp);
        tabsRow.addView(tabOwned, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tabAll.setOnClickListener(v -> { filterTab[0] = 0; styleTabsAndBuild.run(); });
        tabOwned.setOnClickListener(v -> { filterTab[0] = 1; styleTabsAndBuild.run(); });
        sheet.addView(tabsRow);

        styleTabsAndBuild.run();

        int maxH = Math.round(act.getResources().getDisplayMetrics().heightPixels * 0.50f);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, maxH);
        svLp.bottomMargin = Math.round(12 * d);
        sheet.addView(scroller, svLp);

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        clp.rightMargin = Math.round(8 * d);
        actions.addView(closeBtn, clp);

        TextView codeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Активировать код", "Redeem code"), 1, v -> {
            dlg.dismiss();
            showRedeemCodeDialog(act, null);
        });
        actions.addView(codeBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        sheet.addView(actions);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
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

    public static void showRedeemCodeDialogPrefilled(final Activity act, String prefill, final Runnable onRedeemed) {
        if (act == null || act.isFinishing()) return;
        final HerTokTheme theme = HerTokTheme.resolve(act);
        final float d = act.getResources().getDisplayMetrics().density;
        final Dialog dlg = HerMaxSheet.createDialog(act, true);
        LinearLayout sheet = HerMaxSheet.makeSheetSurface(act, theme, true);
        HerMaxSheet.addHeader(sheet, theme, HerLang.tr("Активация кода или ссылки", "Redeem Code or Link"),
                HerLang.tr("Вставь код или диплинк (например, значок Саппортера или создателя)",
                        "Paste a promo code or deep link (e.g. Supporter or Owner badge)"));

        final EditText inputEt = HerMaxSheet.makeMaterialInput(
                act, theme, HerLang.tr("Код (напр. ABCD_123FHG456) или ссылка", "Code (e.g. ABCD_123FHG456) or link"), prefill);
        inputEt.setSingleLine(true);
        LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        iLp.bottomMargin = Math.round(8 * d);
        sheet.addView(inputEt, iLp);

        final TextView feedbackTv = new TextView(act);
        feedbackTv.setTextSize(12.2f);
        feedbackTv.setVisibility(View.GONE);
        feedbackTv.setPadding(Math.round(12 * d), Math.round(9 * d), Math.round(12 * d), Math.round(9 * d));
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        fLp.bottomMargin = Math.round(10 * d);
        sheet.addView(feedbackTv, fLp);

        LinearLayout actions = new LinearLayout(act);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView pasteBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Вставить", "Paste"), 2, v -> {
            try {
                ClipboardManager cm = (ClipboardManager) act.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                    CharSequence clipText = cm.getPrimaryClip().getItemAt(0).coerceToText(act);
                    if (clipText != null && clipText.length() > 0) {
                        inputEt.setText(clipText.toString().trim());
                        inputEt.setSelection(inputEt.getText().length());
                        feedbackTv.setVisibility(View.GONE);
                    }
                }
            } catch (Throwable ignored) {
            }
        });
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.9f);
        pLp.rightMargin = Math.round(8 * d);
        actions.addView(pasteBtn, pLp);

        final boolean[] busy = {false};
        final TextView applyBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Активировать", "Redeem"), 1, null);
        applyBtn.setOnClickListener(v -> {
            if (busy[0]) return;
            String raw = inputEt.getText() != null ? inputEt.getText().toString() : "";
            busy[0] = true;
            applyBtn.setText(HerLang.tr("Проверяем...", "Verifying..."));
            applyBtn.setAlpha(0.7f);
            feedbackTv.setVisibility(View.VISIBLE);
            feedbackTv.setText(HerLang.tr("Проверка подписи ECDSA и облачного слота...", "Checking ECDSA signature & cloud slot..."));
            feedbackTv.setTextColor(theme.textSecondary);
            feedbackTv.setBackground(HerMaxShapes.squircleCard(
                    theme.surfaceElevated, theme.strokeSubtle, theme.isMinimal() ? 8 * d : 14 * d));

            redeemCodeOrLinkAsync(raw, (ok, msg, uid) -> {
                if (!dlg.isShowing() || act.isFinishing()) return;
                busy[0] = false;
                applyBtn.setAlpha(1f);
                applyBtn.setText(HerLang.tr("Активировать", "Redeem"));
                if (ok) {
                    dlg.dismiss();
                    HerMaxSheet.showFloatingBanner(act, HerLang.tr("Значок активирован", "Badge redeemed"), msg,
                            HerMaxShapes.GlyphDrawable.ICON_BADGE, 100);
                    if (onRedeemed != null) onRedeemed.run();
                } else {
                    feedbackTv.setVisibility(View.VISIBLE);
                    feedbackTv.setText(msg);
                    feedbackTv.setTextColor(0xFFEF4444);
                    feedbackTv.setBackground(HerMaxShapes.squircleCard(
                            theme.isDark ? 0x26EF4444 : 0x18EF4444, 0x55EF4444,
                            theme.isMinimal() ? 8 * d : 14 * d));
                }
            });
        });
        actions.addView(applyBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.35f));
        sheet.addView(actions);

        TextView closeBtn = HerMaxSheet.makePillBtn(act, theme, HerLang.tr("Закрыть", "Close"), 2, v -> dlg.dismiss());
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Math.round(8 * d);
        sheet.addView(closeBtn, clp);

        HerMotion.rise(sheet);
        HerMaxSheet.present(dlg, sheet, true);
    }

    public static void redeemCodeOrLinkAsync(String rawInput, PushCallback callback) {
        String code = extractRedeemCode(rawInput);
        if (code.length() < 6 || !code.matches("[A-Z0-9_-]{6,48}")) {
            MAIN.post(() -> callback.onResult(false, HerLang.tr("Неверный формат кода", "Invalid code format"), ""));
            return;
        }
        AccountSnapshot me = resolveCurrentAccount();
        String myUid = me.uid != null ? me.uid.trim() : "";
        String myHandle = me.handle != null ? me.handle.trim() : "";
        if (myUid.isEmpty() || "0".equals(myUid)) {
            MAIN.post(() -> callback.onResult(false,
                    HerLang.tr("Открой свой профиль в TikTok один раз чтобы определился UID",
                            "Open your TikTok profile once to detect your UID"), ""));
            return;
        }

        NET.execute(() -> {
            try {
                String base = getRtdbBase();
                String rawCode = httpGetText(base + "/codes/" + URLEncoder.encode(code, "UTF-8") + ".json");
                if (rawCode == null || rawCode.trim().isEmpty() || "null".equals(rawCode.trim())) {
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.tr("Код не найден или уже удалён", "Code not found or expired"), myUid));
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
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.tr("Подпись кода недействительна", "Invalid code signature"), myUid));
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
                                    MAIN.post(() -> callback.onResult(false,
                                            HerLang.tr("Ты уже активировал этот код!", "You have already redeemed this code!"), myUid));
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
                                    MAIN.post(() -> callback.onResult(false,
                                            HerLang.tr("Ты уже активировал этот код!", "You have already redeemed this code!"), myUid));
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
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.trFmt("Лимит активаций исчерпан (%d/%d)", "Redemption limit reached (%d/%d)", maxUses, maxUses), myUid));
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
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.tr("Секрет слота повреждён", "Slot secret corrupted"), myUid));
                    return;
                }

                String encCid = URLEncoder.encode(cid, "UTF-8");
                String proofUrl = base + "/vproofs/" + encCid + "/" + freeSlot + ".json";
                int pCode = httpPutJson(proofUrl, JSONObject.quote(slotSecret));
                if (pCode < 200 || pCode >= 300) {
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.trFmt("Слот уже заняли — попробуй ещё раз (HTTP %d)", "Slot was just taken — please retry (HTTP %d)", pCode), myUid));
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
                    LIVE_GRANTS.put(myUid, new GrantRecord(myUid, myHandle, mergedMask, System.currentTimeMillis() / 1000L, lb, cl, sig,
                            HerLang.tr("Активирован по коду/ссылке", "Redeemed via code/link"), 3));
                    MAIN.post(() -> {
                        refreshTrackedViews();
                        syncFromCloudAsync(true, null);
                        callback.onResult(true,
                                HerLang.tr("Активировано! Получены значки: ", "Redeemed! Unlocked badges: ") + formatMaskRussian(mask), myUid);
                    });
                } else {
                    MAIN.post(() -> callback.onResult(false,
                            HerLang.tr("Не удалось завершить активацию HTTP ", "Failed to finalize redemption HTTP ") + cCode, myUid));
                }
            } catch (Throwable t) {
                MAIN.post(() -> callback.onResult(false,
                        HerLang.tr("Ошибка активации: ", "Redemption error: ") + t.getMessage(), myUid));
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
