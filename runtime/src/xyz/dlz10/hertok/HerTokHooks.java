/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.SurfaceTexture;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.telephony.TelephonyManager;
import android.view.MotionEvent;
import android.view.View;
import com.ss.android.ugc.aweme.IAccountUserService;
import com.ss.android.ugc.aweme.base.model.UrlModel;
import com.ss.android.ugc.aweme.feed.model.Aweme;
import com.ss.android.ugc.aweme.feed.model.BitRate;
import com.ss.android.ugc.aweme.feed.model.FeedItemList;
import com.ss.android.ugc.aweme.feed.model.PhotoModeImageUrlModel;
import com.ss.android.ugc.aweme.feed.model.Video;
import com.ss.android.ugc.aweme.feed.model.VideoUrlModel;
import com.ss.android.ugc.aweme.profile.model.User;
import com.ss.android.ugc.aweme.share.base.download.configuration.protocol.WaterMarkAbilityProtocol;
import com.ss.android.ugc.profile.platform.base.data.UserProfileInfo;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import xyz.dlz10.hertok.plugins.HerPluginBus;

/**
 * Static bytecode hook entrypoints across Feed, Search, Download, Watermarks,
 * Region/SIM, Account/Avatar, Video Surface, Playback, Comments, and UI Styling.
 */
public final class HerTokHooks {
    private static final int AWEME_LIVE = 101;
    private static final int AWEME_PHOTO_MODE = 150;
    private static final AtomicInteger BLOCKED_ADS_COUNT = new AtomicInteger(0);
    private static final ThreadLocal<Boolean> BYPASS_DL_INTERCEPT = new ThreadLocal<>();
    private static final Set<FeedItemList> PROFILE_FEED_LISTS =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<FeedItemList, Boolean>()));

    private HerTokHooks() {}

    public static int getBlockedAdsCount() {
        return BLOCKED_ADS_COUNT.get();
    }

    // ---- Feed & Search Filters (Non-Mutating & Profile-Safe) ----

    /** Marks a FeedItemList returned by Profile/Locate APIs (LX/090B) so For-You filters never touch it. */
    public static FeedItemList markProfileFeedList(FeedItemList feedList) {
        if (feedList != null) {
            try {
                PROFILE_FEED_LISTS.add(feedList);
                HerProfileSort.onProfileFeedList(feedList);
                indexItemsOnly(feedList.items);
            } catch (Throwable t) {
                HerLog.w("Hooks", "markProfileFeedList failed", t);
            }
        }
        return feedList;
    }

    /** Propagates profile-list protection across FeedItemList.clone(). */
    public static FeedItemList markClonedProfileList(FeedItemList source, FeedItemList copy) {
        if (copy != null && isProtectedProfileList(source)) {
            return markProfileFeedList(copy);
        }
        return copy;
    }

    private static boolean isAllOwnPosts(List items) {
        if (items == null || items.isEmpty()) return false;
        try {
            int n = Math.min(items.size(), 40);
            int ownCount = 0;
            for (int i = 0; i < n; i++) {
                Object entry = items.get(i);
                if (entry == null) continue;
                Aweme a = extractAwemeReflect(entry);
                if (a == null || !isOwnPost(a)) return false;
                ownCount++;
            }
            return ownCount > 0;
        } catch (Throwable t) {
            HerLog.w("HerTokHooks", "isAllOwnPosts failed", t);
            return false;
        }
    }

    /**
     * Direct backing-list accessor for Profile Aweme Model (LX/0PNY).
     * Guarantees in-place list mutations (.addAll / publishing placeholders / JustWatched locate merge)
     * operate on the exact backing List of FeedItemList without losing items.
     */
    @SuppressWarnings("rawtypes")
    public static List getProfileFeedItems(FeedItemList feedList) {
        if (feedList == null) return null;
        try {
            PROFILE_FEED_LISTS.add(feedList);
            HerProfileSort.trackFeedList(feedList);
            List raw = feedList.items;
            indexItemsOnly(raw);
            return raw;
        } catch (Throwable ignored) {
            return feedList.items;
        }
    }

    private static boolean isProtectedProfileList(FeedItemList feedList) {
        if (feedList == null) return false;
        try {
            if (PROFILE_FEED_LISTS.contains(feedList)) return true;
            if (feedList.hasLocateItem || feedList.hasMoreUp != 0) return true;
            if (feedList.dataUserId != null && !feedList.dataUserId.isEmpty()) return true;
            if (feedList.loadLatestInsertCount > 0 || feedList.placeHolderRemovedCount > 0) return true;
            if (feedList.maxCursor > 100000000000L || feedList.minCursor > 100000000000L) return true;
            if (isAllOwnPosts(feedList.items)) return true;
        } catch (Throwable t) {
            HerLog.w("HerTokHooks", "isProtectedProfileList failed", t);
        }
        return false;
    }

    @SuppressWarnings("rawtypes")
    private static final ExecutorService PROFILE_INDEX_POOL = Executors.newSingleThreadExecutor();
    private static volatile List<HerTokDownloader.CapturedMedia> sLastProfileMedia = Collections.emptyList();
    private static volatile String sLastDispatchedUid = "";

    public static List<HerTokDownloader.CapturedMedia> snapshotLastProfileMedia() {
        return sLastProfileMedia;
    }

    private static void indexItemsOnly(List items) {
        if (items == null || items.isEmpty()) return;
        final List<Aweme> copy = new ArrayList<>();
        try {
            int n = Math.min(items.size(), 80);
            for (int i = 0; i < n; i++) {
                Object entry = items.get(i);
                if (entry instanceof Aweme) {
                    copy.add((Aweme) entry);
                }
            }
        } catch (Throwable ignored) {
        }
        if (copy.isEmpty()) return;
        PROFILE_INDEX_POOL.execute(() -> {
            List<HerTokDownloader.CapturedMedia> snap = new ArrayList<>(copy.size());
            for (int i = 0; i < copy.size(); i++) {
                try {
                    Aweme a = copy.get(i);
                    HerTokDownloader.cacheAwemeQuiet(a);
                    HerTokDownloader.CapturedMedia cm = HerTokDownloader.buildMediaSnapshot(a);
                    if (cm != null && cm.videoUrls != null && !cm.videoUrls.isEmpty()) {
                        snap.add(cm);
                    }
                } catch (Throwable ignored) {
                }
            }
            if (!snap.isEmpty()) {
                sLastProfileMedia = Collections.unmodifiableList(snap);
            }
        });
    }

    @SuppressWarnings("rawtypes")
    public static List filterFeedItems(FeedItemList feedList, List items) {
        if (isProtectedProfileList(feedList)) {
            indexItemsOnly(items);
            return items;
        }
        return filterFeedItems(items);
    }

    @SuppressWarnings("rawtypes")
    public static List filterFeedSetItems(FeedItemList feedList, List items) {
        if (isProtectedProfileList(feedList)) {
            indexItemsOnly(items);
            return items;
        }
        return filterFeedAdsAndPromo(items);
    }

    /**
     * Full preference-aware feed filter for FeedItemList.getItems().
     * Returns the exact input list instance untouched when nothing is filtered out,
     * never mutating TikTok's backing storage in place.
     */
    @SuppressWarnings("unchecked")
    public static List filterFeedItems(List items) {
        if (items == null || items.isEmpty()) return items;
        if (isAllOwnPosts(items)) {
            indexItemsOnly(items);
            return items;
        }
        if (HerPluginBus.hasActivePlugins()) {
            items = HerPluginBus.dispatchFeedPage(items);
            if (items == null || items.isEmpty()) return items;
        }
        boolean adBlock = HerTokConfig.isAdBlockEnabled();
        boolean hideLive = HerTokConfig.isHideLive();
        boolean hidePhotos = HerTokConfig.isHidePhotos();
        boolean hideStories = HerTokConfig.isHideStories();
        boolean hideReposts = HerTokConfig.isHideReposts();
        int maxAge = HerTokConfig.getMaxAgeHours();
        int minDur = HerTokConfig.getMinDurationSec();
        int maxDur = HerTokConfig.getMaxDurationSec();
        int minLikes = HerTokConfig.getMinLikes();
        boolean antiRepeat = HerTokConfig.isAntiRepeat();
        String[] bl = HerTokConfig.getBlacklistTokens();

        if (!adBlock && !hideLive && !hidePhotos && !hideStories && !hideReposts
                && maxAge <= 0 && minDur <= 0 && maxDur <= 0 && minLikes <= 0
                && !antiRepeat && bl.length == 0) {
            return items;
        }

        List<Object> kept = null;
        int blocked = 0;
        try {
            int n = items.size();
            for (int i = 0; i < n; i++) {
                Object entry = items.get(i);
                if (entry == null) continue;
                Aweme a = (entry instanceof Aweme) ? (Aweme) entry : extractAwemeReflect(entry);
                if (a != null) {
                    HerTokDownloader.cacheAwemeQuiet(a);
                }
                if (shouldHideEntry(entry, a, adBlock, hideLive, hidePhotos, hideStories, hideReposts,
                        maxAge, minDur, maxDur, minLikes, antiRepeat, bl)) {
                    if (kept == null) {
                        kept = new ArrayList<>(n);
                        kept.addAll(items.subList(0, i));
                    }
                    blocked++;
                } else if (kept != null) {
                    kept.add(entry);
                }
            }
        } catch (Throwable ignored) {
            return items;
        }
        if (blocked > 0) {
            BLOCKED_ADS_COUNT.addAndGet(blocked);
        }
        return kept == null ? items : kept;
    }

    /**
     * Ad-only non-mutating filter used at FeedItemList.setItems() ingress and direct
     * FeedItemList.items field reads so structural lists are never wiped in place.
     */
    @SuppressWarnings("unchecked")
    public static List filterFeedAdsOnly(List items) {
        return filterFeedAdsInternal(items, false);
    }

    @SuppressWarnings("rawtypes")
    public static List filterFeedAdsAndPromo(List items) {
        return filterFeedAdsInternal(items, true);
    }

    @SuppressWarnings("unchecked")
    private static List filterFeedAdsInternal(List items, boolean checkPromoText) {
        if (items == null || items.isEmpty() || !HerTokConfig.isAdBlockEnabled()) return items;
        if (isAllOwnPosts(items)) {
            indexItemsOnly(items);
            return items;
        }
        List<Object> kept = null;
        int blocked = 0;
        try {
            int n = items.size();
            for (int i = 0; i < n; i++) {
                Object item = items.get(i);
                Object post = (item instanceof Aweme) ? item : reflectInvoke0(item, "getAweme");
                boolean own = isOwnPostObj(post);
                boolean adCard = !own && !(item instanceof Aweme)
                        && (reflectInvoke0(item, "getPreciseAd") != null
                                || reflectInvoke0(item, "getAiAdCard") != null);
                boolean hidden = !own && (isExplicitAd(post) || adCard
                        || (checkPromoText && isPromoAdSpam(post)));
                if (hidden) {
                    if (kept == null) {
                        kept = new ArrayList<>(n);
                        kept.addAll(items.subList(0, i));
                    }
                    blocked++;
                } else if (kept != null) {
                    kept.add(item);
                }
            }
        } catch (Throwable ignored) {
            return items;
        }
        if (blocked > 0) {
            BLOCKED_ADS_COUNT.addAndGet(blocked);
        }
        return kept == null ? items : kept;
    }

    /** Called after reading FeedItemList.items field directly. Non-mutating ad-only strip. */
    @SuppressWarnings("rawtypes")
    public static List rawFeedItems(FeedItemList feedList, List items) {
        if (isProtectedProfileList(feedList)) {
            indexItemsOnly(items);
            return items;
        }
        return filterFeedAdsOnly(items);
    }

    public static List rawFeedItems(List items) {
        if (isAllOwnPosts(items)) {
            indexItemsOnly(items);
            return items;
        }
        return filterFeedAdsOnly(items);
    }

    /** Filters SearchMixFeedList.mItems without mutating input collections in place. */
    public static List filterSearchItems(List items) {
        return filterFeedAdsOnly(items);
    }

    private static boolean shouldHideEntry(
            Object entry,
            Aweme a,
            boolean adBlock,
            boolean hideLive,
            boolean hidePhotos,
            boolean hideStories,
            boolean hideReposts,
            int maxAgeHours,
            int minDurSec,
            int maxDurSec,
            int minLikes,
            boolean antiRepeat,
            String[] bl) {
        if (a == null) {
            if (adBlock && (reflectInvoke0(entry, "getPreciseAd") != null
                    || reflectInvoke0(entry, "getAiAdCard") != null)) {
                return true;
            }
            return false;
        }
        try {
            if (isOwnPost(a)) return false;
            if (adBlock && (isExplicitAd(a) || isPromoAdSpam(a))) return true;

            boolean live = isLiveRoom(a);
            if (hideLive && live) return true;
            if (live) return false;

            if (hidePhotos && (a.getAwemeType() == AWEME_PHOTO_MODE || a.getPhotoModeImageInfo() != null)) {
                return true;
            }
            if (hideStories && a.getIsTikTokStory() && !isSocialRepost(a)) {
                return true;
            }
            if (hideReposts && a.getForwardItem() != null) {
                return true;
            }
            if (maxAgeHours > 0) {
                long created = a.getCreateTime();
                if (created > 100000000000L) created /= 1000L;
                if (created > 0L) {
                    long ageSec = (System.currentTimeMillis() / 1000L) - created;
                    if (ageSec > maxAgeHours * 3600L) return true;
                }
            }
            if (antiRepeat && HerTokHistory.isSeen(a.getAid())) {
                return true;
            }
            if (minDurSec > 0 || maxDurSec > 0) {
                com.ss.android.ugc.aweme.feed.model.Video v = a.getVideo();
                int rawDur = v != null ? v.getDuration() : 0;
                int durSec = rawDur >= 1000 ? rawDur / 1000 : (rawDur > 0 ? 1 : 0);
                if (durSec > 0) {
                    if (minDurSec > 0 && durSec < minDurSec) return true;
                    if (maxDurSec > 0 && durSec > maxDurSec) return true;
                }
            }
            if (minLikes > 0) {
                com.ss.android.ugc.aweme.feed.model.AwemeStatistics st = a.getStatistics();
                if (st != null && st.getDiggCount() < minLikes) {
                    return true;
                }
            }
            if (bl.length > 0) {
                String desc = safeLower(a.getDesc());
                User u = a.getAuthor();
                String authorHandle = u != null ? safeLower(u.getUniqueId()) : "";
                String authorNick = u != null ? safeLower(u.getNickname()) : "";
                for (String tok : bl) {
                    if (desc.contains(tok) || authorHandle.contains(tok) || authorNick.contains(tok)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isOwnPostObj(Object post) {
        return (post instanceof Aweme) && isOwnPost((Aweme) post);
    }

    private static final String[] PROMO_SPAM_NEEDLES = {
        "erid:", "erid=", "#реклама", "#sponsored", "#paidpartnership",
        "1win", "1xbet", "melbet", "mostbet", "fonbet", "betboom",
        "vavada", "pin-up", "joycasino", "catcasino",
        "dragonmoney", "bc.game", "roobet",
        "фриспин", "бездепозит", "казино бонус", "занос в слот"
    };

    private static boolean isPromoAdSpam(Object post) {
        if (!(post instanceof Aweme)) return false;
        Aweme a = (Aweme) post;
        try {
            String desc = a.getDesc();
            User u = a.getAuthor();
            String uid = u != null ? u.getUniqueId() : null;
            String nick = u != null ? u.getNickname() : null;
            if ((desc == null || desc.isEmpty()) && (uid == null || uid.isEmpty()) && (nick == null || nick.isEmpty())) {
                return false;
            }
            if (desc != null && !desc.isEmpty()) {
                String dl = desc.toLowerCase(java.util.Locale.ROOT);
                for (String needle : PROMO_SPAM_NEEDLES) {
                    if (dl.contains(needle)) return true;
                }
                if (hasHashtagToken(dl, "#ad") || hasHashtagToken(dl, "#promo")) return true;
            }
            if (uid != null && !uid.isEmpty()) {
                String ul = uid.toLowerCase(java.util.Locale.ROOT);
                for (String needle : PROMO_SPAM_NEEDLES) {
                    if (ul.contains(needle)) return true;
                }
            }
            if (nick != null && !nick.isEmpty()) {
                String nl = nick.toLowerCase(java.util.Locale.ROOT);
                for (String needle : PROMO_SPAM_NEEDLES) {
                    if (nl.contains(needle)) return true;
                }
            }
            return false;
        } catch (Throwable t) {
            HerLog.w("HerTokHooks", "isPromoAdSpam failed", t);
            return false;
        }
    }

    private static boolean hasHashtagToken(String lower, String tag) {
        int idx = lower.indexOf(tag);
        while (idx >= 0) {
            int end = idx + tag.length();
            boolean startOk = (idx == 0) || Character.isWhitespace(lower.charAt(idx - 1));
            boolean endOk = (end >= lower.length()) || !Character.isLetterOrDigit(lower.charAt(end));
            if (startOk && endOk) return true;
            idx = lower.indexOf(tag, end);
        }
        return false;
    }

    private static boolean isExplicitAd(Object post) {
        if (!(post instanceof Aweme)) return false;
        Aweme a = (Aweme) post;
        if (a.isAd()) return true;
        if (Boolean.TRUE.equals(reflectField(a, "_isAd"))) return true;
        if (Boolean.TRUE.equals(reflectField(a, "_isSoftAd"))) return true;
        if (Boolean.TRUE.equals(reflectBoolNoArgs(a, "isSoftAd"))) return true;
        if (Boolean.TRUE.equals(reflectBoolNoArgs(a, "isPseudoAd"))) return true;
        if (reflectObjNoArgs(a, "getAwemeRawAd") != null) return true;
        if (reflectObjNoArgs(a, "getLinkAdData") != null) return true;
        Object pm = reflectObjNoArgs(a, "getPromoteModel");
        if (pm != null && Boolean.TRUE.equals(reflectField(pm, "isPromoteAdLabel"))) return true;
        return false;
    }

    private static Boolean reflectBoolNoArgs(Object target, String method) {
        Object res = reflectObjNoArgs(target, method);
        return res instanceof Boolean ? (Boolean) res : null;
    }

    private static Object reflectObjNoArgs(Object target, String method) {
        if (target == null || method == null) return null;
        try {
            return target.getClass().getMethod(method).invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isLiveRoom(Aweme a) {
        try {
            if (a.getAwemeType() == AWEME_LIVE) return true;
            if (a.getLiveId() != 0L) return true;
            return reflectInvoke0(a, "getRoomFeedCellStruct") != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isOwnPost(Aweme a) {
        if (a == null) return false;
        try {
            String aid = a.getAid();
            String authorUid = a.getAuthorUid();
            User u = a.getAuthor();
            // Protect local/optimistic publishing placeholders so newly uploaded videos never disappear
            if ((aid == null || aid.isEmpty()) && (authorUid == null || authorUid.isEmpty()) && u == null) {
                return true;
            }
            if (Boolean.TRUE.equals(reflectInvoke0(a, "isFakeResponse"))) {
                return true;
            }
            String me = HerTokConfig.getCurUid();
            if (me != null && !me.isEmpty()) {
                if (me.equals(authorUid)) return true;
                if (u != null && me.equals(u.getUid())) return true;
            }
            String mySec = HerTokConfig.getCurSecUid();
            if (mySec != null && !mySec.isEmpty() && u != null && mySec.equals(u.getSecUid())) {
                return true;
            }
            String myHandle = HerTokConfig.getCurHandle();
            if (myHandle != null && !myHandle.isEmpty() && u != null) {
                String uh = u.getUniqueId();
                if (uh != null && myHandle.equalsIgnoreCase(uh)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static boolean isSocialRepost(Aweme a) {
        return reflectInvoke0(a, "getUpvoteReason") != null
                || reflectInvoke0(a, "getUpvoteInfo") != null
                || reflectInvoke0(a, "getUpvotePreload") != null;
    }

    private static Aweme extractAwemeReflect(Object obj) {
        if (obj instanceof Aweme) return (Aweme) obj;
        Object v = reflectInvoke0(obj, "getAweme");
        return v instanceof Aweme ? (Aweme) v : null;
    }

    private static Object reflectInvoke0(Object obj, String method) {
        if (obj == null) return null;
        try {
            return obj.getClass().getMethod(method).invoke(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object reflectField(Object obj, String fieldName) {
        if (obj == null) return null;
        try {
            Field f = obj.getClass().getField(fieldName);
            f.setAccessible(true);
            return f.get(obj);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String safeLower(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    // ---- Downloads, Permissions, Watermarks & Music ----

    public static int aclCode(int original) {
        return HerTokConfig.isUnlockDownloads() ? 0 : original;
    }

    public static int aclShowType(int original) {
        return HerTokConfig.isUnlockDownloads() ? 2 : original;
    }

    public static int aclTranscode(int original) {
        return HerTokConfig.isUnlockDownloads() ? 2 : original;
    }

    public static boolean aclMute(boolean original) {
        return !HerTokConfig.isUnlockDownloads() && original;
    }

    public static int userDownloadSetting(int original) {
        return HerTokConfig.isUnlockDownloads() ? 0 : original;
    }

    public static boolean preventDownload(boolean original) {
        return !HerTokConfig.isUnlockDownloads() && original;
    }

    public static boolean downloadWithoutWatermark(boolean original) {
        return HerTokConfig.isWatermarkFree() || original;
    }

    public static boolean needTtsWatermark(boolean original) {
        return !HerTokConfig.isWatermarkFree() && original;
    }

    public static WaterMarkAbilityProtocol stripWaterMarkProtocol(WaterMarkAbilityProtocol original) {
        return HerTokConfig.isWatermarkFree() ? null : original;
    }

    public static boolean tryInterceptDownload(Object dlCtx) {
        if (Boolean.TRUE.equals(BYPASS_DL_INTERCEPT.get())) return false;
        if (dlCtx == null || !HerTokConfig.isDlChooserEnabled()) return false;
        try {
            Object rawAweme = reflectField(dlCtx, "LJFF");
            if (!(rawAweme instanceof Aweme)) return false;
            Aweme aweme = (Aweme) rawAweme;
            HerTokDownloader.indexAweme(aweme);

            Context ctx = null;
            Object rawCtx = reflectField(dlCtx, "LIZ");
            if (rawCtx instanceof Context) ctx = (Context) rawCtx;
            Activity act = unwrapActivity(ctx);
            if (act == null || act.isFinishing()) act = HerTokProvider.getTopActivity();
            if (act == null || act.isFinishing()) return false;

            final Activity targetAct = act;
            final Aweme targetAweme = aweme;
            final Handler mainH = new Handler(Looper.getMainLooper());
            final Runnable nativeFallback = () -> mainH.post(() -> {
                BYPASS_DL_INTERCEPT.set(Boolean.TRUE);
                try {
                    Class<?> factoryCls = Class.forName("X.1V5c");
                    for (Class<?> c = dlCtx.getClass(); c != null; c = c.getSuperclass()) {
                        try {
                            Method m = factoryCls.getDeclaredMethod("LIZIZ", c);
                            m.setAccessible(true);
                            m.invoke(null, dlCtx);
                            return;
                        } catch (NoSuchMethodException ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                } finally {
                    BYPASS_DL_INTERCEPT.remove();
                }
            });

            if (Looper.myLooper() == Looper.getMainLooper()) {
                HerTokDownloader.showDownloadChooserSheet(targetAct, targetAweme, nativeFallback);
            } else {
                mainH.post(() -> HerTokDownloader.showDownloadChooserSheet(targetAct, targetAweme, nativeFallback));
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static Activity unwrapActivity(Context ctx) {
        int guard = 0;
        while (ctx instanceof ContextWrapper && guard++ < 12) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
        }
        return ctx instanceof Activity ? (Activity) ctx : null;
    }

    public static Boolean allowDownload(Boolean original) {
        return HerTokConfig.isUnlockDownloads() ? Boolean.TRUE : original;
    }

    public static UrlModel resolveDownloadAddr(Video video, UrlModel original) {
        if (video == null) return original;
        HerTokDownloader.observeVideoStream(video, null);
        if (!HerTokConfig.isWatermarkFree()) return original;
        try {
            UrlModel noWm = video.getDownloadNoWatermarkAddr();
            if (hasCleanUrls(noWm)) return noWm;
            UrlModel bestRaw = HerTokDownloader.pickBestH264UrlModel(video);
            if (hasCleanUrls(bestRaw)) return bestRaw;
            VideoUrlModel h264 = video.getPlayAddrH264();
            if (hasCleanUrls(h264)) return h264;
            VideoUrlModel play = video.getPlayAddr();
            if (hasCleanUrls(play)) return play;
            VideoUrlModel bytevc1 = video.getPlayAddrBytevc1();
            if (hasCleanUrls(bytevc1)) return bytevc1;
            if (hasUrls(noWm)) return noWm;
            if (hasUrls(h264)) return h264;
            if (hasUrls(play)) return play;
        } catch (Throwable ignored) {
        }
        return original;
    }

    private static boolean hasCleanUrls(UrlModel model) {
        if (!hasUrls(model)) return false;
        List<String> urls = model.getUrlList();
        for (String u : urls) {
            if (u != null && !u.isEmpty() && !u.contains("watermark=1")) return true;
        }
        return false;
    }

    public static UrlModel passthroughUrl(UrlModel original) {
        return original;
    }

    public static VideoUrlModel observePlayAddr(Video video, VideoUrlModel result) {
        if (video != null && result != null && !HerTokDownloader.isExtracting()) {
            HerTokDownloader.observeVideoStream(video, result);
        }
        return result;
    }

    public static UrlModel cleanPhotoWatermark(PhotoModeImageUrlModel model, UrlModel orig) {
        if (!HerTokConfig.isRemovePhotoWm() || model == null) return orig;
        return model.displayImageNoWatermark != null ? model.displayImageNoWatermark : orig;
    }

    public static void drawWatermarkBitmap(Canvas canvas, Bitmap bitmap, float left, float top, Paint paint) {
        if (HerTokConfig.isRemovePhotoWm()) return;
        if (canvas != null && bitmap != null) {
            canvas.drawBitmap(bitmap, left, top, paint);
        }
    }

    public static UrlModel cleanCommentImageUrl(UrlModel orig) {
        return HerTokComments.cleanCommentImageUrl(orig);
    }

    public static boolean musicAvailable(boolean original) {
        return HerTokConfig.isUnlockMusic() || original;
    }

    public static int musicStatus(int original) {
        return HerTokConfig.isUnlockMusic() ? 1 : original;
    }

    public static boolean musicMuteShare(boolean original) {
        return !HerTokConfig.isUnlockMusic() && original;
    }

    public static int musicMuteType(int original) {
        return HerTokConfig.isUnlockMusic() ? 0 : original;
    }

    private static boolean hasUrls(UrlModel model) {
        if (model == null) return false;
        List<String> urls = model.getUrlList();
        return urls != null && !urls.isEmpty();
    }

    // ---- TelephonyManager & SubscriptionManager Region Spoofing (Process-Frozen + Real-SIM Guard) ----

    private static boolean hasRealSim(TelephonyManager tm) {
        if (tm == null) return false;
        try {
            if (tm.hasIccCard()) return true;
            return tm.getSimState() == TelephonyManager.SIM_STATE_READY;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean shouldSpoofRegionNow() {
        if (!HerTokConfig.isFrozenRegionEnabled()) return false;
        if (HerTokConfig.isSafeLoginMode() && HerTokProvider.isOnAuthScreen()) return false;
        return true;
    }

    public static String getSimCountryIso(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionIso();
        } else {
            try {
                String v = tm != null ? tm.getSimCountryIso() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("sim_country", out) : out;
    }

    public static String getSimCountryIso(TelephonyManager tm, int slotIndex) {
        return getSimCountryIso(tm);
    }

    public static String getNetworkCountryIso(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionIso();
        } else {
            try {
                String v = tm != null ? tm.getNetworkCountryIso() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("network_country", out) : out;
    }

    public static String getNetworkCountryIso(TelephonyManager tm, int slotIndex) {
        return getNetworkCountryIso(tm);
    }

    public static String getSimOperator(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionOperator();
        } else {
            try {
                String v = tm != null ? tm.getSimOperator() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("sim_operator", out) : out;
    }

    public static String getNetworkOperator(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionOperator();
        } else {
            try {
                String v = tm != null ? tm.getNetworkOperator() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("network_operator", out) : out;
    }

    public static String getSimOperatorName(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionCarrier();
        } else {
            try {
                String v = tm != null ? tm.getSimOperatorName() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("sim_operator_name", out) : out;
    }

    public static String getNetworkOperatorName(TelephonyManager tm) {
        String out;
        if (shouldSpoofRegionNow()) {
            out = HerTokConfig.getFrozenRegionCarrier();
        } else {
            try {
                String v = tm != null ? tm.getNetworkOperatorName() : "";
                out = v != null ? v : "";
            } catch (Throwable ignored) {
                out = "";
            }
        }
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchRegion("network_operator_name", out) : out;
    }

    public static int getSimState(TelephonyManager tm) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                return tm != null ? tm.getSimState() : TelephonyManager.SIM_STATE_UNKNOWN;
            } catch (Throwable ignored) {
                return TelephonyManager.SIM_STATE_UNKNOWN;
            }
        }
        return TelephonyManager.SIM_STATE_READY;
    }

    public static int getSimState(TelephonyManager tm, int slotIndex) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                if (tm != null && Build.VERSION.SDK_INT >= 26) return tm.getSimState(slotIndex);
                return tm != null ? tm.getSimState() : TelephonyManager.SIM_STATE_UNKNOWN;
            } catch (Throwable ignored) {
                return TelephonyManager.SIM_STATE_UNKNOWN;
            }
        }
        return slotIndex == 0 ? TelephonyManager.SIM_STATE_READY : TelephonyManager.SIM_STATE_UNKNOWN;
    }

    public static boolean hasIccCard(TelephonyManager tm) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                return tm != null && tm.hasIccCard();
            } catch (Throwable ignored) {
                return false;
            }
        }
        return true;
    }

    public static boolean isNetworkRoaming(TelephonyManager tm) {
        if (HerTokConfig.isFrozenRegionEnabled()) return false;
        try {
            return tm != null && tm.isNetworkRoaming();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static int getSimCarrierId(TelephonyManager tm) {
        if (HerTokConfig.isFrozenRegionEnabled()) {
            return TelephonyManager.UNKNOWN_CARRIER_ID;
        }
        try {
            return tm != null ? tm.getSimCarrierId() : -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int getPhoneCount(TelephonyManager tm) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                return tm != null ? tm.getPhoneCount() : 0;
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return 1;
    }

    public static int getActiveModemCount(TelephonyManager tm) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                return tm != null ? tm.getActiveModemCount() : 0;
            } catch (Throwable ignored) {
                return 0;
            }
        }
        return 1;
    }

    public static int getPhoneType(TelephonyManager tm) {
        if (!HerTokConfig.isFrozenRegionEnabled() || hasRealSim(tm)) {
            try {
                return tm != null ? tm.getPhoneType() : TelephonyManager.PHONE_TYPE_NONE;
            } catch (Throwable ignored) {
                return TelephonyManager.PHONE_TYPE_NONE;
            }
        }
        return TelephonyManager.PHONE_TYPE_GSM;
    }

    public static int subInfoCount(Object sm) {
        if (HerTokConfig.isFrozenRegionEnabled()) return 1;
        if (sm == null) return 0;
        try {
            Method m = sm.getClass().getMethod("getActiveSubscriptionInfoCount");
            Object v = m.invoke(sm);
            return v instanceof Integer ? (Integer) v : 0;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static int getDefaultDataSubscriptionId() {
        if (HerTokConfig.isFrozenRegionEnabled()) return 1;
        try {
            return android.telephony.SubscriptionManager.getDefaultDataSubscriptionId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int getActiveDataSubscriptionId() {
        if (HerTokConfig.isFrozenRegionEnabled()) return 1;
        try {
            return android.telephony.SubscriptionManager.getActiveDataSubscriptionId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int getDefaultVoiceSubscriptionId() {
        if (HerTokConfig.isFrozenRegionEnabled()) return 1;
        try {
            return android.telephony.SubscriptionManager.getDefaultVoiceSubscriptionId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static int getDefaultSmsSubscriptionId() {
        if (HerTokConfig.isFrozenRegionEnabled()) return 1;
        try {
            return android.telephony.SubscriptionManager.getDefaultSmsSubscriptionId();
        } catch (Throwable ignored) {
            return -1;
        }
    }

    public static TelephonyManager createForSubscriptionId(TelephonyManager tm, int subId) {
        if (tm == null) return null;
        if (Build.VERSION.SDK_INT >= 24) {
            try {
                TelephonyManager sub = tm.createForSubscriptionId(subId);
                if (sub != null || !HerTokConfig.isFrozenRegionEnabled()) return sub;
            } catch (Throwable ignored) {
            }
        }
        return HerTokConfig.isFrozenRegionEnabled() ? tm : null;
    }

    public static UrlModel cleanPhotoWatermarkNull(UrlModel orig) {
        return HerTokConfig.isRemovePhotoWm() ? null : orig;
    }

    // ---- Account & Avatar Observation ----

    private static final ThreadLocal<Boolean> IN_CUR_USER = new ThreadLocal<>();

    public static User onCurUserReturned(User u) {
        if (u == null || Boolean.TRUE.equals(IN_CUR_USER.get())) return u;
        IN_CUR_USER.set(Boolean.TRUE);
        try {
            String uid = u.getUid();
            if (uid != null && !uid.isEmpty()) {
                String handle = u.getUniqueId();
                String prevUid = HerTokConfig.getCurUid();
                String prevHandle = HerTokConfig.getCurHandle();
                String prevAv = HerTokConfig.getCurAvatar();
                if (!uid.equals(prevUid) || (handle != null && !handle.isEmpty() && !handle.equals(prevHandle))
                        || prevAv == null || prevAv.isEmpty()) {
                    String nick = u.nickname != null ? HerTokBadges.stripMarkers(u.nickname) : null;
                    String avatar = firstValidHttpsUrl(u.getAvatarLarger());
                    if (avatar == null) avatar = firstValidHttpsUrl(u.getAvatar300());
                    if (avatar == null) avatar = firstValidHttpsUrl(u.getAvatarMedium());
                    HerTokConfig.updateCurrentUser(uid, null, handle, nick, avatar);
                }
            }
        } catch (Throwable ignored) {
        } finally {
            IN_CUR_USER.remove();
        }
        return u;
    }

    public static String onCurUserIdReturned(String uid) {
        try {
            String norm = uid != null ? uid : "";
            if (!norm.isEmpty()) {
                HerTokConfig.updateCurrentUser(norm, null, null, null, null);
            }
            if (!norm.equals(sLastDispatchedUid)) {
                sLastDispatchedUid = norm;
                HerPluginBus.dispatchAccountChanged(norm);
            }
        } catch (Throwable ignored) {
        }
        return uid;
    }

    public static UrlModel onAvatarRead(User u, UrlModel model) {
        if (u != null) {
            HerTokBadges.observeAccount(u.getUid(), u.getUniqueId(), u.nickname);
            if (model != null) {
                captureUserAvatar(u, model);
            }
        }
        return model;
    }

    public static User observeCurUser(IAccountUserService svc) {
        if (svc == null) return null;
        User u = svc.getCurUser();
        try {
            if (u != null) {
                String uid = u.getUid();
                String handle = u.getUniqueId();
                String nick = HerTokBadges.stripMarkers(u.nickname != null ? u.nickname : u.getNickname());
                String avatar = firstValidHttpsUrl(u.getAvatarLarger());
                if (avatar == null) avatar = firstValidHttpsUrl(u.getAvatar300());
                if (avatar == null) avatar = firstValidHttpsUrl(u.getAvatarMedium());
                HerTokConfig.updateCurrentUser(uid, null, handle, nick, avatar);
                HerTokBadges.observeAccount(uid, handle, nick);
            }
        } catch (Throwable ignored) {
        }
        return u;
    }

    public static String observeCurUserId(IAccountUserService svc) {
        if (svc == null) return null;
        String uid = svc.getCurUserId();
        try {
            if (uid != null && !uid.isEmpty()) {
                HerTokConfig.updateCurrentUser(uid, null, null, null, null);
            }
        } catch (Throwable ignored) {
        }
        return uid;
    }

    public static String observeCurSecUserId(IAccountUserService svc) {
        if (svc == null) return null;
        String sec = svc.getCurSecUserId();
        try {
            if (sec != null && !sec.isEmpty()) {
                HerTokConfig.updateCurrentUser(null, sec, null, null, null);
            }
        } catch (Throwable ignored) {
        }
        return sec;
    }

    public static void observeProfileInfo(UserProfileInfo info) {
        if (info == null) return;
        try {
            String uid = info.getUid();
            String nick = HerTokBadges.stripMarkers(info.getNickname());
            String handle = info.getUsername();
            HerTokBadges.observeAccount(uid, handle, nick);
            String me = HerTokConfig.getCurUid();
            if (uid != null && (me.isEmpty() || uid.equals(me))) {
                HerTokConfig.updateCurrentUser(uid, null, handle, nick, null);
            }
        } catch (Throwable ignored) {
        }
    }

    public static UrlModel observeAvatarLarger(User u) {
        if (u == null) return null;
        UrlModel m = u.getAvatarLarger();
        captureUserAvatar(u, m);
        return m;
    }

    public static UrlModel observeAvatar300(User u) {
        if (u == null) return null;
        UrlModel m = u.getAvatar300();
        captureUserAvatar(u, m);
        return m;
    }

    public static UrlModel observeAvatarMedium(User u) {
        if (u == null) return null;
        UrlModel m = u.getAvatarMedium();
        captureUserAvatar(u, m);
        return m;
    }

    public static UrlModel observeAvatarThumb(User u) {
        if (u == null) return null;
        UrlModel m = u.getAvatarThumb();
        captureUserAvatar(u, m);
        return m;
    }

    private static void captureUserAvatar(User u, UrlModel model) {
        try {
            String uid = u.getUid();
            String me = HerTokConfig.getCurUid();
            if (uid == null || uid.isEmpty() || (!me.isEmpty() && !uid.equals(me))) return;
            String url = firstValidHttpsUrl(model);
            if (url != null && !url.equals(HerTokConfig.getCurAvatar())) {
                String nick = u.nickname != null ? HerTokBadges.stripMarkers(u.nickname) : null;
                HerTokConfig.updateCurrentUser(uid, null, u.getUniqueId(), nick, url);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String firstValidHttpsUrl(UrlModel model) {
        if (model == null) return null;
        List<String> list = model.getUrlList();
        if (list == null) return null;
        for (int i = 0; i < list.size(); i++) {
            String s = list.get(i);
            if (s != null && s.startsWith("https://")) return s;
        }
        return null;
    }

    // ---- Share Links, Playback, Video Backdrop & Popups ----

    public static void setPrimaryClip(ClipboardManager cm, ClipData clip) {
        HerTokShareCleaner.setPrimaryClip(cm, clip);
    }

    public static void onPlayerCompleted(Object playerController) {
        HerTokPlayer.onPlayCompleted(playerController);
    }

    public static boolean shouldBlockPushNag() {
        return HerTokConfig.isBlockPushNag();
    }

    public static boolean shouldUseTextureVideo() {
        try {
            if (HerGlassEngine.isInLiveRoom()) return false;
            return HerTokFlags.isGlassVideoCaptureActive();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Object resolvePlayerFlag(String key, Type type) {
        return HerTokFlags.resolvePlayerFlag(key, type);
    }

    public static void onPlayerResumed(Object playerController, String aid) {
        HerTokDownloader.markAidActive(aid);
        HerGlassEngine.onPlayerResumed(playerController, aid);
        HerSpeedControl.onPlaying(playerController, aid);
    }

    public static void onPlayerPaused(Object playerController, String aid) {
        HerGlassEngine.onPlayerPaused(playerController, aid);
    }

    public static void onTextureUpdated(SurfaceTexture texture) {
        HerGlassEngine.onTextureUpdated(texture);
    }

    // ---- Stage 1 Feed UI, Non-Destructive Dates, Rail Visibility & Card Corners ----

    public static String descWithDate(Aweme aweme) {
        return HerTokFeedUI.formatDescWithDate(aweme);
    }

    public static void bindAuthorDate(Object holder) {
        HerTokFeedUI.bindAuthorDate(holder);
    }

    public static void bindAuthorDateItem(Object holder, Object item) {
        HerTokFeedUI.bindAuthorDate(holder, item);
    }

    public static void bindPostDate(Object holder, Object post) {
        HerTokFeedUI.bindPostDate(holder, post);
    }

    public static void bindPostDatePair(Object holder, Object argPost, Object vmPost) {
        HerTokFeedUI.bindPostDatePair(holder, argPost, vmPost);
    }

    public static void keepPostTimeVisible(Object holder) {
        HerTokFeedUI.keepPostTimeVisible(holder);
    }

    public static boolean interceptFeedDoubleTap(MotionEvent ev) {
        return HerFeedGestures.interceptFeedDoubleTap(ev);
    }

    public static void bindRailDigg(Object target) {
        HerTokFeedUI.bindRailView(target, HerTokFeedUI.SLOT_DIGG);
    }

    public static void bindRailComment(Object target) {
        HerTokFeedUI.bindRailView(target, HerTokFeedUI.SLOT_COMMENT);
    }

    public static void bindRailFavorite(Object target) {
        HerTokFeedUI.bindRailView(target, HerTokFeedUI.SLOT_FAVORITE);
    }

    public static void bindRailShare(Object target) {
        HerTokFeedUI.bindRailView(target, HerTokFeedUI.SLOT_SHARE);
    }

    public static void applyCardCorners(View view) {
        HerTokFeedUI.applyCardCorners(view);
    }

    // ---- Stage 2 Playback Speed, Segment Skip, Custom Seekbar & Night Filter ----

    public static float resolveHoldSpeed(float nativeSpeed) {
        return HerSpeedControl.resolveHoldSpeed(nativeSpeed);
    }

    private static volatile String sLastRecordedHistoryAid = "";

    public static void onPlayerProgress(Object playerController, String aid, long posMs, long durMs) {
        HerTokDownloader.markAidActive(aid);
        HerSeekBar.onPlayerProgress(playerController, posMs, durMs);
        HerSpeedControl.onProgress(playerController, aid, posMs, durMs);
        HerSegmentSkip.onProgress(playerController, aid, posMs, durMs);
        HerTokPlayer.onAudioProgress(playerController, aid);
        HerTokWellbeing.onPlayerProgress(aid);
        HerGlassEngine.onPlayerProgress(playerController, aid, posMs);
        if (aid != null && !aid.isEmpty() && posMs >= 1500L && !aid.equals(sLastRecordedHistoryAid)) {
            sLastRecordedHistoryAid = aid;
            HerTokHistory.recordWatched(HerTokDownloader.findByAid(aid));
        }
    }

    public static boolean drawSeekOverlay(View seekBar, Canvas canvas) {
        return HerSeekBar.drawCustomSeekBar(seekBar, canvas);
    }

    public static boolean shouldForceHdrOff() {
        return HerNightFilter.shouldForceHdrOff();
    }

    // ---- Stage 3 Comments, Ghost Privacy & Streaks ----

    public static void bindCommentCell(Object cell) {
        HerTokComments.bindCommentCell(cell);
    }

    public static void attachCommentLongClick(View view, View.OnLongClickListener orig) {
        HerTokComments.attachCommentLongClick(view, orig);
    }

    public static boolean shouldGhostRead() {
        return HerTokGhost.shouldGhostRead();
    }

    public static boolean shouldGhostTyping() {
        return HerTokGhost.shouldGhostTyping();
    }

    public static boolean shouldGhostProfile() {
        return HerTokGhost.shouldGhostProfile();
    }

    public static boolean shouldGhostStoryView(int awemeType) {
        return HerTokGhost.shouldGhostStoryView(awemeType);
    }

    public static boolean shouldGhostStoryStats(Object statsReq) {
        return HerTokGhost.shouldGhostStoryStats(statsReq);
    }

    public static boolean shouldKeepRecalled() {
        return HerTokGhost.shouldKeepRecalled();
    }

    public static void recordRecallSuppressed(Object messageBody) {
        HerTokGhost.recordRecallSuppressed(messageBody);
    }

    public static void recordRecallSuppressed(
            Object updater, String serverMsgId, String recallUid, Object messageBody) {
        HerTokGhost.recordRecallSuppressed(updater, serverMsgId, recallUid, messageBody);
    }

    public static boolean shouldSuppressExtRecall(
            Object updater, Object extMap, Object dJg, long version, Object messageBody) {
        return HerTokGhost.shouldSuppressExtRecall(updater, extMap, dJg, version, messageBody);
    }

    public static void recordRecalledMsgObj(Object feature, Object dJg, String tag) {
        HerTokGhost.recordRecalledMsgObj(feature, dJg, tag);
    }

    public static void recordSenderRecalledMsgObj(Object feature, Object dJg, String tag) {
        HerTokGhost.recordSenderRecalledMsgObj(feature, dJg, tag);
    }

    public static void onChatBubbleBind(Object assem, Object item) {
        try {
            HerTokGhost.onChatBubbleBind(assem, item);
        } catch (Throwable t) {
            HerLog.w("Hooks", "onChatBubbleBind error", t);
        }
    }

    public static Object observeStreak(String convId, Object streakData) {
        return HerTokStreaks.observeStreak(convId, streakData);
    }

    // ---- Stage 4 Material You 3 Accent & Google Auth Fallback ----

    public static int resolveAccentColor() {
        return HerTokAccent.resolveAccentColor();
    }

    public static int remapAccentColor(int argb) {
        int out = HerTokAccent.remapColor(argb);
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchColor(out) : out;
    }

    public static ColorStateList remapColorStateList(ColorStateList csl) {
        return HerTokAccent.remapColorStateList(csl);
    }

    public static ColorStateList valueOfColorStateList(int color) {
        return HerTokAccent.valueOfColorStateList(color);
    }

    public static Integer remapAccentInteger(Integer argb) {
        return HerTokAccent.remapColorObject(argb);
    }

    public static Drawable tintLikedHeartDrawable(Drawable drawable) {
        return HerTokAccent.tintLikedHeartDrawable(drawable);
    }

    public static void syncDiggHeartAccent(Object view, boolean liked) {
        HerTokAccent.syncDiggHeartAccent(view, liked);
    }

    public static void syncDiggHeartAweme(Object view, Object aweme) {
        HerTokAccent.syncDiggHeartAweme(view, aweme);
    }

    public static void tintLottieView(Object view) {
        HerTokAccent.tintLottieView(view);
    }

    public static void bindProfileProtocol(Object protocol) {
        HerTokBadges.bindProfileProtocol(protocol);
    }

    public static CharSequence bindProfileCharSequence(Object protocol, CharSequence cs) {
        return HerTokBadges.bindProfileCharSequence(protocol, cs);
    }

    public static boolean shouldUseBrowserGoogleAuth() {
        return HerTokConfig.isGoogleAuthFallback();
    }

    // ---- Stage 5 Live Cloud Badges ----

    public static String onNicknameRead(User user, String raw) {
        String base = raw;
        if (HerPluginBus.hasActivePlugins() && user != null) {
            base = HerPluginBus.dispatchUserName(user.getUid(), base);
        }
        return HerTokBadges.decorateUserNickname(user, base);
    }

    public static String onNicknameFieldRead(User user, String raw) {
        return HerTokBadges.decorateUserNickname(user, raw);
    }

    public static String onProfileNicknameRead(UserProfileInfo info, String raw) {
        return HerTokBadges.decorateProfileNickname(info, raw);
    }

    public static String onContactNickRead(Object contact, String raw) {
        return HerTokBadges.decorateContactNickname(contact, raw);
    }

    public static CharSequence processBadgeText(Object view, CharSequence text) {
        CharSequence out = HerTokGhost.decorateRecalledText(view, text);
        out = HerTokBadges.processText(view, out);
        return HerPluginBus.hasActivePlugins() ? HerPluginBus.dispatchText(out) : out;
    }

    public static void setText(android.widget.TextView tv, CharSequence text) {
        if (tv == null) return;
        CharSequence out = HerTokGhost.decorateRecalledText(tv, text);
        tv.setText(HerTokBadges.processText(tv, out));
    }

    public static void setText(
            android.widget.TextView tv, CharSequence text, android.widget.TextView.BufferType type) {
        if (tv == null) return;
        CharSequence out = HerTokGhost.decorateRecalledText(tv, text);
        tv.setText(HerTokBadges.processText(tv, out), type);
    }

    public static String safeGetString(android.content.Context ctx, int resId) {
        if (ctx != null) {
            try {
                return ctx.getString(resId);
            } catch (Throwable ignored) {
            }
        }
        return resId == 0x7f1140b9 ? HerLang.tr("Ответить", "Reply") : "OK";
    }

    // ---- Stage 6 Material You Avatar Shapes & Native Settings Tab ----

    public static boolean shouldRoundAvatarAsCircle() {
        return HerAvatarShapes.shouldRoundAsCircle();
    }

    public static void drawAvatarCircle(
            Canvas canvas, float cx, float cy, float radius, Paint paint) {
        HerAvatarShapes.drawAvatarCircle(canvas, cx, cy, radius, paint);
    }

    public static void drawAvatarRingArc(
            Canvas canvas, android.graphics.RectF oval, float startAngle, float sweepAngle, boolean useCenter, Paint paint) {
        HerAvatarShapes.drawAvatarRingArc(canvas, oval, startAngle, sweepAngle, useCenter, paint);
    }

    public static int clipAvatarCanvas(View view, Canvas canvas) {
        return HerAvatarShapes.clipAvatarCanvas(view, canvas);
    }

    public static void restoreAvatarCanvas(Canvas canvas, int saveCount) {
        HerAvatarShapes.restoreAvatarCanvas(canvas, saveCount);
    }

    public static View wrapSettingsView(Object fragment, View composeView) {
        return HerTokEntryRow.wrapSettingsView(fragment, composeView);
    }

    // ---- Calls, Voice Messages & Group Chat Global Unlock ----

    private static volatile Object sAllowedFeatureResult;
    private static volatile java.lang.reflect.Constructor<?> sVoiceCallInfoCtor;
    private static volatile java.lang.reflect.Constructor<?> sGroupPermInfoCtor;
    private static volatile java.lang.reflect.Field sVoiceFeatureField;
    private static volatile java.lang.reflect.Field sGroupFeatureField;
    private static volatile java.lang.reflect.Field sGroupPermMapField;
    private static volatile java.lang.reflect.Field sFrStatusField;
    private static volatile java.lang.reflect.Field sFrGrayField;
    private static volatile java.lang.reflect.Field sTpscShowTypeField;
    private static volatile Object sIa6ShowEnum;

    public static boolean unlockGroupChat(boolean orig) {
        return HerTokConfig.isUnlockCallsAndGroups() || orig;
    }

    public static Object onPrivacyRestrictionRead(String key, Object item) {
        if (item == null || !"group_chat".equals(key) || !HerTokConfig.isUnlockCallsAndGroups()) {
            return item;
        }
        try {
            java.lang.reflect.Field f = sTpscShowTypeField;
            if (f == null) {
                f = item.getClass().getDeclaredField("showType");
                f.setAccessible(true);
                sTpscShowTypeField = f;
            }
            if (f.getInt(item) == 2) {
                f.setInt(item, 0);
            }
        } catch (Throwable ignored) {
        }
        return item;
    }

    private static Object getAllowedFeatureResult(ClassLoader cl) {
        Object cached = sAllowedFeatureResult;
        if (cached != null) return cached;
        try {
            Class<?> frCls = Class.forName(
                    "com.ss.android.ugc.aweme.im.contacts.api.model.FeatureResult", false, cl);
            java.lang.reflect.Field fs = frCls.getDeclaredField("featureStatus");
            fs.setAccessible(true);
            sFrStatusField = fs;
            java.lang.reflect.Field fg = frCls.getDeclaredField("displayGrayEntrance");
            fg.setAccessible(true);
            sFrGrayField = fg;
            java.lang.reflect.Constructor<?> c = frCls.getDeclaredConstructor(
                    Integer.class, Boolean.class, String.class);
            c.setAccessible(true);
            Object res = c.newInstance(Integer.valueOf(1), Boolean.FALSE, "");
            sAllowedFeatureResult = res;
            return res;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isAlreadyAllowed(Object fr) {
        if (fr == null) return false;
        try {
            java.lang.reflect.Field fs = sFrStatusField;
            java.lang.reflect.Field fg = sFrGrayField;
            if (fs == null || fg == null) {
                fs = fr.getClass().getDeclaredField("featureStatus");
                fs.setAccessible(true);
                sFrStatusField = fs;
                fg = fr.getClass().getDeclaredField("displayGrayEntrance");
                fg.setAccessible(true);
                sFrGrayField = fg;
            }
            Object st = fs.get(fr);
            Object gray = fg.get(fr);
            return (st instanceof Integer && ((Integer) st).intValue() == 1)
                    && !Boolean.TRUE.equals(gray);
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Object onVoiceCallInfoRead(Object owner, Object orig) {
        if (!HerTokConfig.isUnlockCallsAndGroups()) return orig;
        ClassLoader cl = owner != null ? owner.getClass().getClassLoader() : HerTokHooks.class.getClassLoader();
        try {
            if (orig != null) {
                java.lang.reflect.Field ff = sVoiceFeatureField;
                if (ff == null) {
                    ff = orig.getClass().getDeclaredField("featureResult");
                    ff.setAccessible(true);
                    sVoiceFeatureField = ff;
                }
                if (isAlreadyAllowed(ff.get(orig))) return orig;
            }
            Object fr = getAllowedFeatureResult(cl);
            if (fr == null) return orig;
            java.lang.reflect.Constructor<?> c = sVoiceCallInfoCtor;
            if (c == null) {
                Class<?> infoCls = Class.forName(
                        "com.ss.android.ugc.aweme.im.contacts.api.model.IMUserVoiceCallInfo", false, cl);
                Class<?> frCls = fr.getClass();
                c = infoCls.getDeclaredConstructor(frCls);
                c.setAccessible(true);
                sVoiceCallInfoCtor = c;
            }
            return c.newInstance(fr);
        } catch (Throwable ignored) {
            return orig;
        }
    }

    public static Object onGroupChatPermissionInfoRead(Object owner, Object orig) {
        if (!HerTokConfig.isUnlockCallsAndGroups()) return orig;
        ClassLoader cl = owner != null ? owner.getClass().getClassLoader() : HerTokHooks.class.getClassLoader();
        try {
            Object condMap = null;
            if (orig != null) {
                java.lang.reflect.Field ff = sGroupFeatureField;
                if (ff == null) {
                    ff = orig.getClass().getDeclaredField("featureResult");
                    ff.setAccessible(true);
                    sGroupFeatureField = ff;
                }
                java.lang.reflect.Field mf = sGroupPermMapField;
                if (mf == null) {
                    mf = orig.getClass().getDeclaredField("groupPermissionConditionCheckResult");
                    mf.setAccessible(true);
                    sGroupPermMapField = mf;
                }
                condMap = mf.get(orig);
                if (isAlreadyAllowed(ff.get(orig))) return orig;
            }
            Object fr = getAllowedFeatureResult(cl);
            if (fr == null) return orig;
            if (condMap == null) condMap = java.util.Collections.emptyMap();
            java.lang.reflect.Constructor<?> c = sGroupPermInfoCtor;
            if (c == null) {
                Class<?> infoCls = Class.forName(
                        "com.ss.android.ugc.aweme.im.contacts.api.model.IMGroupChatPermissionInfo", false, cl);
                Class<?> frCls = fr.getClass();
                c = infoCls.getDeclaredConstructor(frCls, java.util.Map.class);
                c.setAccessible(true);
                sGroupPermInfoCtor = c;
            }
            return c.newInstance(fr, condMap);
        } catch (Throwable ignored) {
            return orig;
        }
    }

    public static void onConversationFeatureProto(Object msg) {
        if (msg == null || !HerTokConfig.isUnlockCallsAndGroups()) return;
        try {
            Class<?> cls = msg.getClass();
            Object showEnum = sIa6ShowEnum;
            if (showEnum == null) {
                java.lang.reflect.Field f = cls.getDeclaredField("voice_call_entrance_status");
                Object[] constants = f.getType().getEnumConstants();
                if (constants != null) {
                    for (Object c : constants) {
                        if ("FEATURE_STATUS_SHOW".equals(String.valueOf(c))) {
                            showEnum = c;
                            sIa6ShowEnum = c;
                            break;
                        }
                    }
                }
            }
            if (showEnum == null) return;
            for (String fn : new String[]{
                    "voice_call_entrance_status",
                    "voice_message_entrance_status",
                    "voice_message_display_status"}) {
                try {
                    java.lang.reflect.Field f = cls.getDeclaredField(fn);
                    f.setAccessible(true);
                    f.set(msg, showEnum);
                } catch (Throwable ignored) {
                }
            }
            for (String tf : new String[]{"voice_call_disabled_tips", "voice_disabled_tips"}) {
                try {
                    java.lang.reflect.Field f = cls.getDeclaredField(tf);
                    f.setAccessible(true);
                    f.set(msg, "");
                } catch (Throwable ignored) {
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void unlockSingleGroupEntrance(Object ent) {
        if (ent == null) return;
        try {
            Class<?> cls = ent.getClass();
            java.lang.reflect.Field fc = cls.getDeclaredField("canCreate");
            fc.setAccessible(true);
            fc.setBoolean(ent, true);
            java.lang.reflect.Field fCnt = cls.getDeclaredField("groupCntLimit");
            fCnt.setAccessible(true);
            if (fCnt.getType() == long.class) {
                if (fCnt.getLong(ent) < 50L) fCnt.setLong(ent, 50L);
            } else if (fCnt.getInt(ent) < 50) {
                fCnt.setInt(ent, 50);
            }
            try {
                java.lang.reflect.Field fMem = cls.getDeclaredField("groupMemberLimit");
                fMem.setAccessible(true);
                if (fMem.getInt(ent) < 100) fMem.setInt(ent, 100);
            } catch (Throwable ignored) {
            }
        } catch (Throwable ignored) {
        }
    }

    public static Object onGroupEntranceMap(Object mapObj) {
        if (!HerTokConfig.isUnlockCallsAndGroups() || !(mapObj instanceof java.util.Map)) return mapObj;
        try {
            for (Object v : ((java.util.Map<?, ?>) mapObj).values()) {
                unlockSingleGroupEntrance(v);
            }
        } catch (Throwable ignored) {
        }
        return mapObj;
    }

    public static Object onGroupEntranceSummary(Object guiObj) {
        if (guiObj == null || !HerTokConfig.isUnlockCallsAndGroups()) return guiObj;
        try {
            Class<?> cls = guiObj.getClass();
            java.lang.reflect.Field fList = cls.getDeclaredField("LIZ");
            fList.setAccessible(true);
            Object listObj = fList.get(guiObj);
            if (listObj instanceof Iterable) {
                for (Object item : (Iterable<?>) listObj) {
                    unlockSingleGroupEntrance(item);
                }
            }
            java.lang.reflect.Field fCommon = cls.getDeclaredField("LIZJ");
            fCommon.setAccessible(true);
            unlockSingleGroupEntrance(fCommon.get(guiObj));
        } catch (Throwable ignored) {
        }
        return guiObj;
    }

    public static void onImMessagePersisted(Object msgDao, Object msgObj) {
        try {
            if (msgDao != null) {
                HerDmFeed.cacheImMsgDao(msgDao);
                HerTokGhost.cacheImMsgDao(msgDao);
            }
            if (msgObj != null) {
                HerTokGhost.interceptRecalledPersistence(msgDao, msgObj);
                HerDmFeed.observeMessageObjectAsync(msgObj);
                xyz.dlz10.hertok.plugins.builtin.HerBuiltinModules.observeChatMediaMessage(msgObj);
            }
        } catch (Throwable t) {
            HerLog.w("Hooks", "onImMessagePersisted error", t);
        }
    }

    public static void onMainTabStripUpdated(Object strip) {
        try {
            HerTopBarStyler.onMainTabStripUpdated(strip);
        } catch (Throwable t) {
            HerLog.w("Hooks", "onMainTabStripUpdated failed", t);
        }
    }

    public static void onProfileBioBound(Object bioComp) {
        try {
            HerProfilePro.onProfileBioBound(bioComp);
        } catch (Throwable t) {
            HerLog.w("Hooks", "onProfileBioBound failed", t);
        }
    }

    public static void enhanceProfileSortPopup(
            Object popupHolder, View rootView, Context ctx, Object pagerVm) {
        try {
            HerProfileSort.enhancePopup(popupHolder, rootView, ctx, pagerVm);
        } catch (Throwable t) {
            HerLog.w("Hooks", "enhanceProfileSortPopup failed", t);
        }
    }

    public static boolean drawCustomLoader(View view, Canvas canvas) {
        try {
            return HerLoadingRenderer.drawCustomLoader(view, canvas);
        } catch (Throwable t) {
            HerLog.w("Hooks", "drawCustomLoader failed", t);
            return false;
        }
    }

    public static void syncDiggHeartBind(Object assem, Object videoItemParams) {
        try {
            HerTokAccent.syncDiggHeartBind(assem, videoItemParams);
        } catch (Throwable t) {
            HerLog.w("Hooks", "syncDiggHeartBind failed", t);
        }
    }

    public static void syncDiggHeartToggle(Object assem, boolean unusedFlag) {
        try {
            HerTokAccent.syncDiggHeartToggle(assem);
        } catch (Throwable t) {
            HerLog.w("Hooks", "syncDiggHeartToggle failed", t);
        }
    }
}
