/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 * SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
 * Source-available for viewing and analysis only; see LICENSE.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.text.style.ImageSpan;
import android.util.Base64;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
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
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import org.json.JSONObject;

/**
 * Live cryptographically-verified HerTok cloud badge engine with automatic background sync,
 * non-shifting inline Canvas badge rendering, and passcode-locked ECDSA Admin grants
 * (All Rights Reserved, @dlz10.xyz).
 */
public final class HerTokBadges {
    public static final int MASK_OWNER = 1;
    public static final int MASK_VERIFIED = 2;
    public static final int MASK_HERTOK = 4;
    public static final int MASK_FRIEND = 8;
    public static final int MASK_VIP = 16;

    public static final int[] BADGE_BITS = {MASK_OWNER, MASK_VERIFIED, MASK_HERTOK, MASK_FRIEND, MASK_VIP};
    public static final String[] BADGE_TITLES = {"Создатель", "Верификация", "HerTok", "Друг", "VIP"};
    public static final String[] BADGE_DESCRIPTIONS = {
            "Создатель и владелец HerTok",
            "Подтверждённый аккаунт сообщества",
            "Пользователь сборки HerTok",
            "Близкий друг проекта",
            "Особый VIP-статус",
    };

    private static final String PUBLIC_KEY_B64 =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEzi7O1pVq95CfIc2F2GIK9BZbrS9C4cQ+WPp0zYmmjno031+BVjhMczWHon0cxgU/DLGueMz61/z1dEiIYZLiWw==";
    private static final String ENC_ADMIN_BLOB_B64 =
            "aBnrkVAsrGPF1EIi2PTXIWa8reEpfFqlo05DqVvtnrZz6B3Y+eqpTei5D1BK1YDKpOgqunOsAhSH173oHdpMPIPYH+CNtCkMAEVcj2gvzekI5po3hy8G/RY8Q9ipoVXKnl/P/D0m5TZdkvEvC1hT1y/Aq9zhrTcnrXfsHS8sDRPyxkli7fa6GDPemaIfCS7koXwNMrrT5MmtlVLcLy+RevrNuyLx7kaL4VB4jj4zlvLonIKlqXSFHzSYAm6ACO0EdL/E6W5GxIY5c4JwPHwE/XzZ4rfWlmcFym/nnW+59FBqC5Jhu+Oi4bw4wMVavw9pvynWHWLl6BcL4+l2rteZM+raofwz";

    private static final long AUTO_SYNC_INTERVAL_MS = 45_000L;
    private static final long RESUME_MIN_GAP_MS = 22_000L;

    // Session-scoped randomized PUA range [MARK_FIRST..MARK_FIRST+4] so external text cannot spoof icons
    private static final char MARK_FIRST = (char) (0xE120 + new Random().nextInt(0x0B00));
    private static final char MARK_LAST = (char) (MARK_FIRST + BADGE_BITS.length - 1);

    private static final ExecutorService NET = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicBoolean INIT_DONE = new AtomicBoolean(false);
    private static final AtomicBoolean AUTO_LOOP_STARTED = new AtomicBoolean(false);
    private static final AtomicBoolean SYNC_IN_FLIGHT = new AtomicBoolean(false);

    private static final ConcurrentHashMap<String, GrantRecord> LIVE_GRANTS = new ConcurrentHashMap<>();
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

    public static final class GrantRecord {
        public final String uid;
        public final String handle;
        public final int mask;
        public final long timestampSec;
        public final String label;
        public final String colorHex;
        public final String sig;

        GrantRecord(String uid, String handle, int mask, long timestampSec, String label, String colorHex, String sig) {
            this.uid = uid;
            this.handle = handle == null ? "" : handle;
            this.mask = mask;
            this.timestampSec = timestampSec;
            this.label = label == null ? "" : label;
            this.colorHex = colorHex == null ? "" : colorHex;
            this.sig = sig == null ? "" : sig;
        }
    }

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

    public interface PushCallback {
        void onResult(boolean ok, String message, String resolvedUid);
    }

    private HerTokBadges() {}

    public static void initAndStartAutoSync(Context ctx) {
        if (ctx != null) {
            HerTokConfig.init(ctx);
        }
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
            MAIN.postDelayed(this, AUTO_SYNC_INTERVAL_MS);
        }
    };

    public static void ensureLoaded() {
        if (!INIT_DONE.compareAndSet(false, true)) return;
        try {
            String raw = HerTokConfig.getString(HerTokConfig.KEY_BADGES_CACHE, "");
            if (!raw.isEmpty()) {
                applyGrantsJson(raw, false);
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
        if (sLastSyncMs <= 0L || (now - sLastSyncMs) >= RESUME_MIN_GAP_MS) {
            syncFromCloudAsync(false, null);
        }
    }

    public static void syncBadgesAsync(String queryHandleOrUid, Callback callback) {
        syncFromCloudAsync(true, (ok, msg, list) -> {
            if (callback == null) return;
            List<BadgeItem> forTarget = getBadgeItemsForTarget(queryHandleOrUid);
            callback.onComplete(ok, msg, forTarget);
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
        if (!force && !SYNC_IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }
        if (force) {
            SYNC_IN_FLIGHT.set(true);
        }

        NET.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String base = HerTokConfig.getString(HerTokConfig.KEY_BADGE_SERVER, HerTokConfig.RTDB_BASE);
                if (base.isEmpty() || base.contains("vercel.app")) {
                    base = HerTokConfig.RTDB_BASE;
                }
                if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                String endpoint = base + "/grants.json";
                conn = (HttpURLConnection) new URL(endpoint).openConnection();
                conn.setConnectTimeout(7500);
                conn.setReadTimeout(9500);
                conn.setRequestProperty("User-Agent", "HerTokClean/2.1 (@dlz10.xyz)");
                if (!force) {
                    String etag = HerTokConfig.getString(HerTokConfig.KEY_BADGES_ETAG, "");
                    if (!etag.isEmpty()) {
                        conn.setRequestProperty("If-None-Match", etag);
                    }
                }

                int code = conn.getResponseCode();
                sLastSyncMs = System.currentTimeMillis();
                HerTokConfig.setString(HerTokConfig.KEY_BADGES_SYNC_TS, String.valueOf(sLastSyncMs));

                if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                    sLastSyncSummary = "Актуально · " + activeHoldersCount() + " акк. (" + formatClock(sLastSyncMs) + ")";
                    if (callback != null) {
                        MAIN.post(() -> callback.onComplete(true, sLastSyncSummary, getCachedBadges()));
                    }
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
                    if (newEtag != null && !newEtag.isEmpty()) {
                        HerTokConfig.setString(HerTokConfig.KEY_BADGES_ETAG, newEtag);
                    }
                    HerTokConfig.setString(HerTokConfig.KEY_BADGES_CACHE, body);
                    boolean changed = applyGrantsJson(body, true);
                    sLastSyncSummary = "Синк ОК · " + activeHoldersCount() + " акк. (" + formatClock(sLastSyncMs) + ")";
                    if (changed) {
                        MAIN.post(HerTokBadges::refreshTrackedViews);
                    }
                    if (callback != null) {
                        MAIN.post(() -> callback.onComplete(true, sLastSyncSummary, getCachedBadges()));
                    }
                    return;
                }
                sLastSyncSummary = "Облако HTTP " + code + " · кэш: " + activeHoldersCount();
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(false, sLastSyncSummary, getCachedBadges()));
                }
            } catch (Throwable t) {
                sLastSyncSummary = "Офлайн · в кэше: " + activeHoldersCount();
                if (callback != null) {
                    MAIN.post(() -> callback.onComplete(false, sLastSyncSummary, getCachedBadges()));
                }
            } finally {
                SYNC_IN_FLIGHT.set(false);
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static boolean applyGrantsJson(String rawJson, boolean trackDiff) {
        if (rawJson == null) return false;
        String trimmed = rawJson.trim();
        if (trimmed.isEmpty() || "null".equals(trimmed)) {
            boolean had = !LIVE_GRANTS.isEmpty();
            if (trackDiff) LIVE_GRANTS.clear();
            return had;
        }
        try {
            JSONObject root = new JSONObject(trimmed);
            Map<String, GrantRecord> verified = new LinkedHashMap<>();
            Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String uid = keys.next();
                if (uid == null || uid.trim().isEmpty()) continue;
                JSONObject obj = root.optJSONObject(uid);
                if (obj == null) continue;
                int mask = obj.optInt("m", 0);
                long ts = obj.optLong("t", 0L);
                String handle = obj.optString("h", "");
                String label = obj.optString("lb", "");
                String color = obj.optString("cl", "");
                String sig = obj.optString("sig", "");
                if (!verifyGrantSignature(uid, mask, ts, label, color, sig)) {
                    continue;
                }
                GrantRecord rec = new GrantRecord(uid, handle, mask, ts, label, color, sig);
                verified.put(uid, rec);
                if (!handle.isEmpty()) {
                    observeHandleUid(handle, uid);
                }
            }
            boolean changed = !grantsEqual(LIVE_GRANTS, verified);
            LIVE_GRANTS.clear();
            LIVE_GRANTS.putAll(verified);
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

    // ---- Account Observation & Handle Resolution ----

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

    public static List<String> getRecentObservedHandles(int limit) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> e : UID_TO_HANDLE.entrySet()) {
            out.add("@" + e.getValue() + " (" + e.getKey() + ")");
            if (out.size() >= limit) break;
        }
        return out;
    }

    public static GrantRecord getValidGrant(String uid) {
        ensureLoaded();
        if (uid == null || uid.isEmpty()) return null;
        GrantRecord rec = LIVE_GRANTS.get(uid.trim());
        if (rec == null || rec.mask <= 0) return null;
        return rec;
    }

    public static GrantRecord getGrantEvenIfRevoked(String uid) {
        ensureLoaded();
        if (uid == null || uid.isEmpty()) return null;
        return LIVE_GRANTS.get(uid.trim());
    }

    public static GrantRecord getValidGrantByTarget(String uidOrHandle) {
        ensureLoaded();
        if (uidOrHandle == null) return null;
        String q = uidOrHandle.trim();
        if (q.isEmpty()) return null;
        if (q.startsWith("@")) q = q.substring(1);
        GrantRecord direct = LIVE_GRANTS.get(q);
        if (direct != null && direct.mask > 0) return direct;
        String mapped = HANDLE_TO_UID.get(q.toLowerCase(Locale.US));
        if (mapped != null) {
            GrantRecord byHandle = LIVE_GRANTS.get(mapped);
            if (byHandle != null && byHandle.mask > 0) return byHandle;
        }
        return null;
    }

    public static List<GrantRecord> getAllActiveGrants() {
        ensureLoaded();
        List<GrantRecord> list = new ArrayList<>();
        for (GrantRecord r : LIVE_GRANTS.values()) {
            if (r != null && r.mask > 0) list.add(r);
        }
        Collections.sort(list, new Comparator<GrantRecord>() {
            @Override
            public int compare(GrantRecord a, GrantRecord b) {
                return Long.compare(b.timestampSec, a.timestampSec);
            }
        });
        return list;
    }

    public static int activeHoldersCount() {
        int c = 0;
        for (GrantRecord r : LIVE_GRANTS.values()) {
            if (r != null && r.mask > 0) c++;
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

    public static List<BadgeItem> getCachedBadges() {
        AccountSnapshot snap = resolveCurrentAccount();
        if (snap.uid != null && !snap.uid.isEmpty()) {
            List<BadgeItem> mine = getBadgeItemsForTarget(snap.uid);
            if (!mine.isEmpty()) return mine;
        }
        List<BadgeItem> catalog = new ArrayList<>();
        for (int i = 0; i < BADGE_BITS.length; i++) {
            catalog.add(new BadgeItem(
                    "bit_" + BADGE_BITS[i],
                    BADGE_TITLES[i],
                    defaultColorHexForBit(BADGE_BITS[i]),
                    BADGE_DESCRIPTIONS[i]));
        }
        return catalog;
    }

    private static List<BadgeItem> grantToBadgeItems(GrantRecord g) {
        List<BadgeItem> out = new ArrayList<>();
        for (int i = 0; i < BADGE_BITS.length; i++) {
            int bit = BADGE_BITS[i];
            if ((g.mask & bit) != 0) {
                String title = BADGE_TITLES[i];
                if (i == 0 && !g.label.isEmpty()) {
                    title = BADGE_TITLES[i] + " · " + g.label;
                }
                String color = !g.colorHex.isEmpty() ? g.colorHex : defaultColorHexForBit(bit);
                out.add(new BadgeItem("bit_" + bit, title, color, BADGE_DESCRIPTIONS[i]));
            }
        }
        return out;
    }

    public static String formatMaskRussian(int mask) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < BADGE_BITS.length; i++) {
            if ((mask & BADGE_BITS[i]) != 0) {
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

    // ---- Model Nickname Decoration & Safe PUA Stripping ----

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
        if (g == null || g.mask <= 0) return clean;

        StringBuilder sb = new StringBuilder(clean.length() + 5);
        sb.append(clean);
        for (int i = 0; i < BADGE_BITS.length; i++) {
            if ((g.mask & BADGE_BITS[i]) != 0) {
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
            if (c >= MARK_FIRST && c <= MARK_LAST) {
                return true;
            }
        }
        return false;
    }

    // ---- Inline TextView / TuxTextView Span Renderer ----

    public static CharSequence processText(Object viewObj, CharSequence input) {
        if (input == null || !(viewObj instanceof TextView)) return input;
        TextView tv = (TextView) viewObj;

        if (tv instanceof EditText) {
            if (containsSessionMarker(input)) {
                return stripMarkers(input.toString());
            }
            return input;
        }

        if (!containsSessionMarker(input)) {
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

    private static boolean alreadyHasBadgeSpan(Spanned sp) {
        try {
            ImageSpan[] spans = sp.getSpans(0, sp.length(), ImageSpan.class);
            if (spans != null) {
                for (ImageSpan s : spans) {
                    if (s.getDrawable() instanceof BadgeGlyphDrawable) {
                        return true;
                    }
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
        tv.setTag(TAG_APPLIED_SIG, rec != null ? (rec.mask + ":" + rec.colorHex + ":" + rec.label) : "");

        SpannableStringBuilder ssb = new SpannableStringBuilder(source);
        float pxSize = tv.getTextSize();
        int iconSize = Math.max(24, Math.round(pxSize * 0.92f));
        float density = tv.getResources().getDisplayMetrics().density;
        int gapPx = Math.max(2, Math.round(2.5f * density));

        for (int i = 0; i < ssb.length(); i++) {
            char c = ssb.charAt(i);
            if (c >= MARK_FIRST && c <= MARK_LAST) {
                int bitIdx = c - MARK_FIRST;
                int bit = BADGE_BITS[bitIdx];
                String customHex = rec != null ? rec.colorHex : "";
                BadgeGlyphDrawable drawable = new BadgeGlyphDrawable(bit, customHex, iconSize, gapPx);
                drawable.setBounds(0, 0, iconSize + gapPx, iconSize);
                ImageSpan imgSpan = new ImageSpan(drawable, DynamicDrawableSpan.ALIGN_CENTER);
                ssb.setSpan(imgSpan, i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);

                if (targetUid != null) {
                    ssb.setSpan(new ClickableSpan() {
                        @Override
                        public void onClick(View widget) {
                            showHolderDialog(widget.getContext(), targetUid, cleanText);
                        }

                        @Override
                        public void updateDrawState(TextPaint ds) {
                            // Never underline or recolor text
                        }
                    }, i, i + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
        }

        if (targetUid != null) {
            ensureBadgeTouchMethod(tv);
        }
        return ssb;
    }

    private static void trackView(TextView tv) {
        for (int i = TRACKED_VIEWS.size() - 1; i >= 0; i--) {
            TextView existing = TRACKED_VIEWS.get(i).get();
            if (existing == null) {
                TRACKED_VIEWS.remove(i);
            } else if (existing == tv) {
                return;
            }
        }
        if (TRACKED_VIEWS.size() > 160) {
            TRACKED_VIEWS.remove(0);
        }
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

    private static void ensureBadgeTouchMethod(TextView tv) {
        MovementMethod current = tv.getMovementMethod();
        if (!(current instanceof BadgeTouchMovementMethod)) {
            tv.setMovementMethod(new BadgeTouchMovementMethod(current));
            tv.setHighlightColor(Color.TRANSPARENT);
        }
    }

    /** Proxies LinkMovementMethod ONLY when touching the badge glyph so normal feed/profile taps never break. */
    private static final class BadgeTouchMovementMethod extends LinkMovementMethod {
        private final MovementMethod delegate;

        BadgeTouchMovementMethod(MovementMethod delegate) {
            this.delegate = delegate;
        }

        @Override
        public boolean onTouchEvent(TextView widget, Spannable buffer, MotionEvent event) {
            int action = event.getAction();
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_DOWN) {
                Layout layout = widget.getLayout();
                if (layout != null) {
                    int x = (int) event.getX() - widget.getTotalPaddingLeft() + widget.getScrollX();
                    int y = (int) event.getY() - widget.getTotalPaddingTop() + widget.getScrollY();
                    int line = layout.getLineForVertical(y);
                    int off = layout.getOffsetForHorizontal(line, x);
                    ClickableSpan[] links = buffer.getSpans(off, off, ClickableSpan.class);
                    if (links != null && links.length > 0) {
                        if (action == MotionEvent.ACTION_UP) {
                            links[0].onClick(widget);
                        }
                        return true;
                    }
                }
            }
            if (delegate != null && delegate != this) {
                return delegate.onTouchEvent(widget, buffer, event);
            }
            return false;
        }
    }

    // ---- Holder Dialog + Admin Passcode / Cloud Push ----

    public static void showHolderDialog(Context ctx, String uid, String displayName) {
        Activity act = (ctx instanceof Activity) ? (Activity) ctx : HerTokProvider.getTopActivity();
        if (act == null || act.isFinishing()) return;
        GrantRecord rec = getValidGrant(uid);
        String handle = UID_TO_HANDLE.get(uid);
        if (handle == null && rec != null) handle = rec.handle;

        StringBuilder msg = new StringBuilder();
        if (displayName != null && !displayName.isEmpty()) {
            msg.append(displayName).append("\n");
        }
        if (handle != null && !handle.isEmpty()) {
            msg.append("@").append(handle).append(" · ");
        }
        msg.append("UID: ").append(uid).append("\n\n");
        if (rec != null && rec.mask > 0) {
            msg.append("Активные значки:\n");
            for (BadgeItem b : grantToBadgeItems(rec)) {
                msg.append("• ").append(b.title).append(" — ").append(b.description).append("\n");
            }
            if (!rec.label.isEmpty()) {
                msg.append("\nПодпись: ").append(rec.label);
            }
        } else {
            msg.append("У этого пользователя значки сняты.");
        }

        AlertDialog.Builder b = new AlertDialog.Builder(act)
                .setTitle("Значки HerTok")
                .setMessage(msg.toString().trim())
                .setPositiveButton("Закрыть", null);
        if (isAdminUnlocked()) {
            final String fHandle = handle == null ? "" : handle;
            b.setNeutralButton("Изменить (Админ)", (d, w) -> showAdminConsoleDialog(act, fHandle.isEmpty() ? uid : fHandle, null));
        }
        b.show();
    }

    public static boolean isAdminUnlocked() {
        return HerTokConfig.isAdminUnlocked();
    }

    public static boolean unlockAdmin(String passcode) {
        if (passcode == null || passcode.trim().isEmpty()) return false;
        try {
            byte[] blob = Base64.decode(ENC_ADMIN_BLOB_B64, Base64.DEFAULT);
            if (blob.length < 32) return false;
            byte[] salt = new byte[16];
            byte[] iv = new byte[12];
            byte[] ct = new byte[blob.length - 28];
            System.arraycopy(blob, 0, salt, 0, 16);
            System.arraycopy(blob, 16, iv, 0, 12);
            System.arraycopy(blob, 28, ct, 0, ct.length);

            SecretKeyFactory skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
            PBEKeySpec spec = new PBEKeySpec(passcode.trim().toCharArray(), salt, 10000, 256);
            byte[] keyBytes = skf.generateSecret(spec).getEncoded();
            SecretKeySpec aesKey = new SecretKeySpec(keyBytes, "AES");

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, aesKey, new GCMParameterSpec(128, iv));
            String plain = new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
            int sep = plain.indexOf('|');
            if (sep <= 0) return false;
            String privB64 = plain.substring(0, sep).trim();
            String ak = plain.substring(sep + 1).trim();
            if (privB64.isEmpty() || ak.isEmpty()) return false;

            // Validate private key loads properly
            PKCS8EncodedKeySpec pkcs8 = new PKCS8EncodedKeySpec(Base64.decode(privB64, Base64.DEFAULT));
            KeyFactory.getInstance("EC").generatePrivate(pkcs8);

            HerTokConfig.saveAdminSecrets(privB64, ak);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void signAndPushGrantAsync(
            String uidOrHandle,
            int mask,
            String customLabel,
            String customColorHex,
            PushCallback callback) {
        if (!isAdminUnlocked()) {
            MAIN.post(() -> callback.onResult(false, "Сначала разблокируй режим админа паролем", ""));
            return;
        }
        String input = uidOrHandle == null ? "" : uidOrHandle.trim();
        if (input.isEmpty()) {
            MAIN.post(() -> callback.onResult(false, "Укажи @username или числовой UID", ""));
            return;
        }

        NET.execute(() -> {
            HttpURLConnection conn = null;
            try {
                String clean = input.startsWith("@") ? input.substring(1).trim() : input;
                String uid;
                String handle = "";
                if (clean.matches("\\d{4,25}")) {
                    uid = clean;
                    String knownHandle = UID_TO_HANDLE.get(uid);
                    if (knownHandle != null) handle = knownHandle;
                } else {
                    handle = clean;
                    uid = resolveHandleToUidBlocking(clean);
                    if (uid == null || uid.isEmpty()) {
                        MAIN.post(() -> callback.onResult(false, "Не удалось найти UID для @" + clean + ". Укажи UID цифрами.", ""));
                        return;
                    }
                    observeHandleUid(handle, uid);
                }

                long ts = System.currentTimeMillis() / 1000L;
                GrantRecord prev = LIVE_GRANTS.get(uid);
                if (prev != null && ts <= prev.timestampSec) {
                    ts = prev.timestampSec + 1L;
                }

                String lb = customLabel == null ? "" : customLabel.trim().replace("|", " ");
                String cl = customColorHex == null ? "" : customColorHex.trim().replace("|", "");

                String privB64 = HerTokConfig.getAdminPriv();
                String ak = HerTokConfig.getAdminAk();
                String sig = signGrant(privB64, uid, mask, ts, lb, cl);

                JSONObject body = new JSONObject();
                body.put("m", mask);
                body.put("t", ts);
                body.put("ak", ak);
                body.put("sig", sig);
                if (!handle.isEmpty()) body.put("h", handle);
                if (!lb.isEmpty()) body.put("lb", lb);
                if (!cl.isEmpty()) body.put("cl", cl);

                String base = HerTokConfig.getString(HerTokConfig.KEY_BADGE_SERVER, HerTokConfig.RTDB_BASE);
                if (base.isEmpty() || base.contains("vercel.app")) base = HerTokConfig.RTDB_BASE;
                if (base.endsWith("/")) base = base.substring(0, base.length() - 1);
                String urlStr = base + "/grants/" + URLEncoder.encode(uid, "UTF-8") + ".json";

                conn = (HttpURLConnection) new URL(urlStr).openConnection();
                conn.setRequestMethod("PUT");
                conn.setDoOutput(true);
                conn.setConnectTimeout(9000);
                conn.setReadTimeout(11000);
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] outBytes = body.toString().getBytes(StandardCharsets.UTF_8);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(outBytes);
                }

                int code = conn.getResponseCode();
                if (code >= 200 && code < 300) {
                    GrantRecord updated = new GrantRecord(uid, handle, mask, ts, lb, cl, sig);
                    LIVE_GRANTS.put(uid, updated);
                    sLastSyncMs = System.currentTimeMillis();
                    persistLiveCache();
                    final String fHandle = handle;
                    MAIN.post(() -> {
                        refreshTrackedViews();
                        String msg = mask == 0
                                ? ("Сняты значки у " + (fHandle.isEmpty() ? uid : "@" + fHandle))
                                : ("Выдано (" + formatMaskRussian(mask) + ") -> " + (fHandle.isEmpty() ? uid : "@" + fHandle));
                        callback.onResult(true, msg, uid);
                    });
                } else {
                    MAIN.post(() -> callback.onResult(false, "Firebase вернул HTTP " + code, uid));
                }
            } catch (Throwable t) {
                MAIN.post(() -> callback.onResult(false, "Ошибка отправки: " + t.getMessage(), ""));
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    private static String resolveHandleToUidBlocking(String cleanHandle) {
        String cached = HANDLE_TO_UID.get(cleanHandle.toLowerCase(Locale.US));
        if (cached != null && !cached.isEmpty()) return cached;

        HttpURLConnection conn = null;
        try {
            String urlStr = "https://www.tiktok.com/@" + URLEncoder.encode(cleanHandle, "UTF-8");
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(10000);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36");
            conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            int code = conn.getResponseCode();
            if (code >= 200 && code < 400) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                String html = sb.toString();
                String quoted = Pattern.quote(cleanHandle);
                String[] regexes = {
                        "\"userInfo\"\\s*:\\s*\\{\\s*\"user\"\\s*:\\s*\\{[^}]*?\"id\"\\s*:\\s*\"(\\d{5,25})\"",
                        "\"uniqueId\"\\s*:\\s*\"" + quoted + "\"[^}]{0,400}?\"id\"\\s*:\\s*\"(\\d{5,25})\"",
                        "\"id\"\\s*:\\s*\"(\\d{5,25})\"[^}]{0,400}?\"uniqueId\"\\s*:\\s*\"" + quoted + "\"",
                        "\"authorId\"\\s*:\\s*\"(\\d{5,25})\"",
                };
                for (String rx : regexes) {
                    Matcher m = Pattern.compile(rx, Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(html);
                    if (m.find()) return m.group(1);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            if (conn != null) conn.disconnect();
        }
        return null;
    }

    private static void persistLiveCache() {
        try {
            JSONObject root = new JSONObject();
            for (GrantRecord r : LIVE_GRANTS.values()) {
                JSONObject o = new JSONObject();
                o.put("m", r.mask);
                o.put("t", r.timestampSec);
                o.put("sig", r.sig);
                if (!r.handle.isEmpty()) o.put("h", r.handle);
                if (!r.label.isEmpty()) o.put("lb", r.label);
                if (!r.colorHex.isEmpty()) o.put("cl", r.colorHex);
                root.put(r.uid, o);
            }
            HerTokConfig.setString(HerTokConfig.KEY_BADGES_CACHE, root.toString());
        } catch (Throwable ignored) {
        }
    }

    // ---- In-App Admin Unlock & Manager UI Dialogs ----

    public static void openAdminManagerOrUnlock(Activity act, String prefillTarget, Runnable onChanged) {
        if (act == null || act.isFinishing()) return;
        if (isAdminUnlocked()) {
            showAdminConsoleDialog(act, prefillTarget, onChanged);
            return;
        }
        final EditText passEt = new EditText(act);
        passEt.setHint("Пароль администратора");
        passEt.setSingleLine(true);

        LinearLayout wrap = new LinearLayout(act);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(18 * act.getResources().getDisplayMetrics().density);
        wrap.setPadding(pad, pad / 2, pad, 0);
        wrap.addView(passEt);

        new AlertDialog.Builder(act)
                .setTitle("Вход в админ-панель значков")
                .setMessage("Введи пароль владельца HerTok. Приватный ключ расшифруется прямо на телефоне один раз.")
                .setView(wrap)
                .setPositiveButton("Разблокировать", (d, w) -> {
                    String p = passEt.getText().toString();
                    if (unlockAdmin(p)) {
                        Toast.makeText(act, "Админ-режим активирован!", Toast.LENGTH_SHORT).show();
                        showAdminConsoleDialog(act, prefillTarget, onChanged);
                    } else {
                        Toast.makeText(act, "Неверный пароль", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    public static void showAdminConsoleDialog(Activity act, String prefillTarget, Runnable onChanged) {
        if (act == null || act.isFinishing()) return;
        float d = act.getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * d);

        ScrollView scroll = new ScrollView(act);
        LinearLayout root = new LinearLayout(act);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad / 2, pad, pad);
        scroll.addView(root);

        TextView hint = new TextView(act);
        hint.setText("Кому выдать значки (@username или числовой UID):");
        hint.setTextSize(13f);
        hint.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(hint);

        final EditText targetEt = new EditText(act);
        targetEt.setHint("@username или UID (например 107955)");
        targetEt.setSingleLine(true);
        if (prefillTarget != null && !prefillTarget.isEmpty()) {
            targetEt.setText(prefillTarget);
        }
        root.addView(targetEt);

        AccountSnapshot me = resolveCurrentAccount();
        if ((me.uid != null && !me.uid.isEmpty()) || (me.handle != null && !me.handle.isEmpty())) {
            TextView useMe = new TextView(act);
            String myLabel = !me.handle.isEmpty() ? ("@" + me.handle) : me.uid;
            useMe.setText("→ Подставить мой аккаунт (" + myLabel + ")");
            useMe.setTextColor(Color.parseColor("#8F62E8"));
            useMe.setPadding(0, Math.round(4 * d), 0, Math.round(8 * d));
            useMe.setOnClickListener(v -> targetEt.setText(!me.uid.isEmpty() ? me.uid : me.handle));
            root.addView(useMe);
        }

        List<String> recent = getRecentObservedHandles(6);
        if (!recent.isEmpty()) {
            TextView recTitle = new TextView(act);
            recTitle.setText("Недавно встреченные в ленте (нажми чтобы выбрать):");
            recTitle.setTextSize(11.5f);
            recTitle.setPadding(0, Math.round(4 * d), 0, Math.round(4 * d));
            root.addView(recTitle);
            for (String item : recent) {
                TextView row = new TextView(act);
                row.setText("  • " + item);
                row.setTextSize(12f);
                row.setTextColor(Color.parseColor("#6D4AFF"));
                row.setPadding(0, Math.round(3 * d), 0, Math.round(3 * d));
                row.setOnClickListener(v -> {
                    int p1 = item.lastIndexOf('(');
                    int p2 = item.lastIndexOf(')');
                    if (p1 > 0 && p2 > p1) {
                        targetEt.setText(item.substring(p1 + 1, p2));
                    }
                });
                root.addView(row);
            }
        }

        TextView badgeHdr = new TextView(act);
        badgeHdr.setText("\nВыбери значки:");
        badgeHdr.setTextSize(13f);
        badgeHdr.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(badgeHdr);

        GrantRecord existing = prefillTarget != null ? getValidGrantByTarget(prefillTarget) : null;
        int initMask = existing != null ? existing.mask : (MASK_VERIFIED | MASK_HERTOK);
        final CheckBox[] checks = new CheckBox[BADGE_BITS.length];
        for (int i = 0; i < BADGE_BITS.length; i++) {
            CheckBox cb = new CheckBox(act);
            cb.setText(BADGE_TITLES[i] + " — " + BADGE_DESCRIPTIONS[i]);
            cb.setChecked((initMask & BADGE_BITS[i]) != 0);
            checks[i] = cb;
            root.addView(cb);
        }

        final EditText labelEt = new EditText(act);
        labelEt.setHint("Кастомная подпись (необяз., напр. Founder)");
        labelEt.setSingleLine(true);
        if (existing != null && !existing.label.isEmpty()) labelEt.setText(existing.label);
        root.addView(labelEt);

        final EditText colorEt = new EditText(act);
        colorEt.setHint("HEX цвет (необяз., напр. #A78BFA)");
        colorEt.setSingleLine(true);
        if (existing != null && !existing.colorHex.isEmpty()) colorEt.setText(existing.colorHex);
        root.addView(colorEt);

        List<GrantRecord> activeList = getAllActiveGrants();
        if (!activeList.isEmpty()) {
            TextView listHdr = new TextView(act);
            listHdr.setText("\nСейчас со значками (" + activeList.size() + ", нажми для выбора):");
            listHdr.setTextSize(12.5f);
            listHdr.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(listHdr);
            int shown = 0;
            for (GrantRecord r : activeList) {
                if (shown++ >= 12) break;
                TextView itemTv = new TextView(act);
                String who = r.handle.isEmpty() ? r.uid : ("@" + r.handle + " (" + r.uid + ")");
                itemTv.setText("• " + who + "\n   " + formatMaskRussian(r.mask));
                itemTv.setTextSize(11.5f);
                itemTv.setPadding(0, Math.round(4 * d), 0, Math.round(4 * d));
                itemTv.setOnClickListener(v -> {
                    targetEt.setText(r.uid);
                    for (int k = 0; k < BADGE_BITS.length; k++) {
                        checks[k].setChecked((r.mask & BADGE_BITS[k]) != 0);
                    }
                    labelEt.setText(r.label);
                    colorEt.setText(r.colorHex);
                });
                root.addView(itemTv);
            }
        }

        new AlertDialog.Builder(act)
                .setTitle("Админка значков HerTok")
                .setView(scroll)
                .setPositiveButton("Выдать / Сохранить", (dlog, w) -> {
                    int mask = 0;
                    for (int i = 0; i < BADGE_BITS.length; i++) {
                        if (checks[i].isChecked()) mask |= BADGE_BITS[i];
                    }
                    Toast.makeText(act, "Отправка в облако...", Toast.LENGTH_SHORT).show();
                    signAndPushGrantAsync(
                            targetEt.getText().toString(),
                            mask,
                            labelEt.getText().toString(),
                            colorEt.getText().toString(),
                            (ok, msg, uid) -> {
                                Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
                                if (ok && onChanged != null) onChanged.run();
                            });
                })
                .setNeutralButton("Снять всё", (dlog, w) -> {
                    Toast.makeText(act, "Снятие значков...", Toast.LENGTH_SHORT).show();
                    signAndPushGrantAsync(
                            targetEt.getText().toString(),
                            0,
                            "",
                            "",
                            (ok, msg, uid) -> {
                                Toast.makeText(act, msg, Toast.LENGTH_LONG).show();
                                if (ok && onChanged != null) onChanged.run();
                            });
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    // ---- ECDSA P-256 Verification & Signing ----

    private static byte[] canonicalBytes(String uid, int mask, long ts, String label, String color) {
        String lb = label == null ? "" : label.trim().replace("|", " ");
        String cl = color == null ? "" : color.trim().replace("|", "");
        String msg = "HTK1|" + uid + "|" + mask + "|" + ts + "|" + lb + "|" + cl;
        return msg.getBytes(StandardCharsets.UTF_8);
    }

    public static boolean verifyGrantSignature(
            String uid, int mask, long ts, String label, String color, String sigB64Url) {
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

    private static String signGrant(String privB64, String uid, int mask, long ts, String label, String color)
            throws Exception {
        byte[] privBytes = Base64.decode(privB64, Base64.DEFAULT);
        PrivateKey priv = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(privBytes));
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(priv);
        signer.update(canonicalBytes(uid, mask, ts, label, color));
        byte[] derSig = signer.sign();
        return Base64.encodeToString(derSig, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private static PublicKey getPublicKey() throws Exception {
        if (sPublicKey != null) return sPublicKey;
        byte[] raw = Base64.decode(PUBLIC_KEY_B64, Base64.DEFAULT);
        sPublicKey = KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(raw));
        return sPublicKey;
    }

    // ---- Canvas Badge Icon Renderer ----

    private static String defaultColorHexForBit(int bit) {
        switch (bit) {
            case MASK_OWNER: return "#F59E0B";
            case MASK_VERIFIED: return "#20D5EC";
            case MASK_HERTOK: return "#A78BFA";
            case MASK_FRIEND: return "#FBBF24";
            case MASK_VIP: return "#EC4899";
            default: return "#8F62E8";
        }
    }

    private static String formatClock(long ms) {
        try {
            return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date(ms));
        } catch (Throwable ignored) {
            return "";
        }
    }

    private static final class BadgeGlyphDrawable extends Drawable {
        private final int bit;
        private final int colorPrimary;
        private final int colorSecondary;
        private final int size;
        private final int leftGap;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint iconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        BadgeGlyphDrawable(int bit, String customHex, int size, int leftGap) {
            this.bit = bit;
            this.size = size;
            this.leftGap = leftGap;
            int base = parseColorSafe(customHex, Color.parseColor(defaultColorHexForBit(bit)));
            this.colorPrimary = base;
            this.colorSecondary = shiftLuminance(base, 0.78f);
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
            iconPaint.setStyle(Paint.Style.STROKE);
            iconPaint.setStrokeCap(Paint.Cap.ROUND);
            iconPaint.setStrokeJoin(Paint.Join.ROUND);
            iconPaint.setColor(Color.WHITE);
            iconPaint.setStrokeWidth(Math.max(2f, s * 0.13f));

            if (bit == MASK_OWNER) {
                canvas.drawCircle(cx, cy, s * 0.46f, paint);
                Path crown = new Path();
                crown.moveTo(x0 + s * 0.25f, y0 + s * 0.65f);
                crown.lineTo(x0 + s * 0.24f, y0 + s * 0.38f);
                crown.lineTo(cx - s * 0.08f, y0 + s * 0.50f);
                crown.lineTo(cx, y0 + s * 0.30f);
                crown.lineTo(cx + s * 0.08f, y0 + s * 0.50f);
                crown.lineTo(x0 + s * 0.76f, y0 + s * 0.38f);
                crown.lineTo(x0 + s * 0.75f, y0 + s * 0.65f);
                crown.close();
                Paint cp = new Paint(Paint.ANTI_ALIAS_FLAG);
                cp.setColor(Color.WHITE);
                canvas.drawPath(crown, cp);
            } else if (bit == MASK_VERIFIED) {
                canvas.drawCircle(cx, cy, s * 0.46f, paint);
                Path chk = new Path();
                chk.moveTo(x0 + s * 0.29f, cy + s * 0.02f);
                chk.lineTo(x0 + s * 0.44f, y0 + s * 0.66f);
                chk.lineTo(x0 + s * 0.72f, y0 + s * 0.34f);
                canvas.drawPath(chk, iconPaint);
            } else if (bit == MASK_HERTOK) {
                RectF r = new RectF(x0 + s * 0.06f, y0 + s * 0.06f, x0 + s * 0.94f, y0 + s * 0.94f);
                canvas.drawRoundRect(r, s * 0.30f, s * 0.30f, paint);
                Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG);
                txt.setColor(Color.WHITE);
                txt.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));
                txt.setTextAlign(Paint.Align.CENTER);
                txt.setTextSize(s * 0.52f);
                Paint.FontMetrics fm = txt.getFontMetrics();
                canvas.drawText("H", cx, cy - (fm.ascent + fm.descent) * 0.5f, txt);
            } else if (bit == MASK_FRIEND) {
                canvas.drawCircle(cx, cy, s * 0.46f, paint);
                Path star = new Path();
                double angle = -Math.PI / 2.0;
                for (int i = 0; i < 10; i++) {
                    double rad = (i % 2 == 0) ? (s * 0.30f) : (s * 0.13f);
                    float px = (float) (cx + Math.cos(angle) * rad);
                    float py = (float) (cy + Math.sin(angle) * rad);
                    if (i == 0) star.moveTo(px, py);
                    else star.lineTo(px, py);
                    angle += Math.PI / 5.0;
                }
                star.close();
                Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
                sp.setColor(Color.WHITE);
                canvas.drawPath(star, sp);
            } else {
                canvas.drawCircle(cx, cy, s * 0.46f, paint);
                Path gem = new Path();
                gem.moveTo(x0 + s * 0.30f, y0 + s * 0.34f);
                gem.lineTo(x0 + s * 0.70f, y0 + s * 0.34f);
                gem.lineTo(x0 + s * 0.78f, y0 + s * 0.48f);
                gem.lineTo(cx, y0 + s * 0.74f);
                gem.lineTo(x0 + s * 0.22f, y0 + s * 0.48f);
                gem.close();
                Paint gp = new Paint(Paint.ANTI_ALIAS_FLAG);
                gp.setColor(Color.WHITE);
                canvas.drawPath(gem, gp);
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            iconPaint.setAlpha(alpha);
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
