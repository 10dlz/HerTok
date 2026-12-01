/*
 * Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
 */
package xyz.dlz10.hertok;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Persistent settings store and frozen-startup SIM/region state for HerTok.
 */
public final class HerTokConfig {
    private static final String PREFS_NAME = "hertok_prefs";

    // Feed & Visual Filters
    public static final String KEY_AD_BLOCK = "feed_ad_block";
    public static final String KEY_HIDE_LIVE = "feed_hide_live";
    public static final String KEY_HIDE_PHOTOS = "feed_hide_photos";
    public static final String KEY_HIDE_STORIES = "feed_hide_stories";
    public static final String KEY_HIDE_REPOSTS = "feed_hide_reposts";
    public static final String KEY_MAX_AGE_HOURS = "feed_max_age_hours";
    public static final String KEY_BLACKLIST = "feed_blacklist";
    public static final String KEY_MIN_DURATION_SEC = "feed_min_dur_sec";
    public static final String KEY_MAX_DURATION_SEC = "feed_max_dur_sec";
    public static final String KEY_MIN_LIKES = "feed_min_likes";
    public static final String KEY_ANTI_REPEAT = "feed_anti_repeat";
    public static final String KEY_WATCH_HISTORY = "feed_watch_history";
    public static final String KEY_SHOW_DATES = "feed_show_dates";
    public static final String KEY_ZEN_FEED = "feed_zen_mode";
    public static final String KEY_HIDE_DIGG = "rail_hide_digg";
    public static final String KEY_HIDE_COMMENT_BTN = "rail_hide_comment";
    public static final String KEY_HIDE_FAV_BTN = "rail_hide_fav";
    public static final String KEY_HIDE_SHARE_BTN = "rail_hide_share";
    public static final String KEY_CARD_CORNERS = "ui_card_corners";

    // Download & Links
    public static final String KEY_WATERMARK_FREE = "dl_watermark_free";
    public static final String KEY_UNLOCK_DOWNLOADS = "dl_unlock";
    public static final String KEY_REMOVE_PHOTO_WM = "dl_photo_no_wm";
    public static final String KEY_REMOVE_COMMENT_WM = "dl_comment_no_wm";
    public static final String KEY_UNLOCK_MUSIC = "dl_unlock_music";
    public static final String KEY_CLEAN_LINKS = "share_clean_links";

    // Playback, Gestures, SeekBar & Eye Comfort
    public static final String KEY_LOCK_HIGH_HZ = "ui_max_hz";
    public static final String KEY_AUTO_SCROLL = "vid_auto_scroll";
    public static final String KEY_SPEED_LOCK = "flag_speed_lock";
    public static final String KEY_DEFAULT_SPEED = "play_default_speed";
    public static final String KEY_HOLD_SPEED = "play_hold_speed";
    public static final String KEY_WAVY_SEEK = "play_wavy_seek";
    public static final String KEY_ALWAYS_SEEKBAR = "play_always_seekbar";
    public static final String KEY_EDGE_SWIPES = "play_edge_swipes";
    public static final String KEY_AMBIENT_GLOW = "play_ambient_glow";
    public static final String KEY_DISABLE_HDR = "play_disable_hdr";
    public static final String KEY_BURN_EYE = "play_burn_eye";
    public static final String KEY_BURN_EYE_LEVEL = "play_burn_eye_level";
    public static final String KEY_SPONSOR_SKIP = "play_sponsor_skip";
    public static final String KEY_SPONSOR_TOAST = "play_sponsor_toast";
    public static final String KEY_SKIP_INTRO_SEC = "play_skip_intro_sec";
    public static final String KEY_FLOATING_TOOL = "ui_floating_tool";

    // Comments, Privacy & Streaks
    public static final String KEY_COMMENT_COPY = "cmt_copy_enabled";
    public static final String KEY_SAVE_STICKERS = "cmt_save_stickers";
    public static final String KEY_GHOST_READ = "ghost_hide_read";
    public static final String KEY_GHOST_TYPING = "ghost_hide_typing";
    public static final String KEY_GHOST_PROFILE = "ghost_hide_profile";
    public static final String KEY_GHOST_STORY = "ghost_hide_story";
    public static final String KEY_KEEP_RECALLED = "ghost_keep_recalled";
    public static final String KEY_STREAKS_MONITOR = "streaks_monitor";
    public static final String KEY_STREAK_AUTO_EXTEND = "streaks_auto_extend";
    public static final String KEY_STREAK_REMIND = "streaks_remind";
    public static final String KEY_STREAK_MSG = "streaks_auto_msg";
    public static final String KEY_STREAK_3DAY_TARGETS = "streaks_3day_json";

    // App Features
    public static final String KEY_NEW_PROFILE = "flag_new_profile";
    public static final String KEY_PROFILE_BANNER = "flag_profile_banner";
    public static final String KEY_VOICE_COMMENTS = "flag_voice";
    public static final String KEY_COMMENT_PHOTOS = "flag_comment_photos";
    public static final String KEY_COMMENT_REPOST = "flag_comment_repost";
    public static final String KEY_SELF_REPOST = "flag_self_repost";
    public static final String KEY_TRANSLATE_COMMENTS = "flag_translate_comments";
    public static final String KEY_HASHTAGS_UNLIMITED = "flag_hashtags_unlimited";
    public static final String KEY_BLOCK_PUSH_NAG = "ui_block_push_nag";

    // Glass UI, Custom Dock, Colors, Edit Mode & Performance
    public static final String KEY_NAV_CAPSULE = "ui_nav_capsule";
    public static final String KEY_NAV_GLASS = "ui_nav_glass";
    public static final String KEY_LIVE_GLASS = "ui_live_glass";
    public static final String KEY_TOTAL_GLASS = "ui_total_glass";
    public static final String KEY_GLASS_ALPHA = "ui_glass_alpha";
    public static final String KEY_GLASS_RADIUS = "ui_glass_radius";
    public static final String KEY_DOCK_HEIGHT = "ui_dock_height";
    public static final String KEY_DOCK_HIDE_FRIENDS = "dock_hide_friends";
    public static final String KEY_DOCK_HIDE_CREATE = "dock_hide_create";
    public static final String KEY_DOCK_HIDE_INBOX = "dock_hide_inbox";
    public static final String KEY_DOCK_HIDE_OTHER = "dock_hide_other";
    public static final String KEY_DOCK_LABELS = "dock_show_labels";
    public static final String KEY_DOCK_ORDER = "dock_tab_order";
    public static final String KEY_DESIGN_MODE = "ui_design_mode";
    public static final String KEY_NAV_KEEP_DIMMED = "ui_nav_keep_dimmed";
    public static final String KEY_STUDIO_ROW = "ui_studio_row";
    public static final String KEY_ACCENT_ENABLED = "ui_accent_enabled";
    public static final String KEY_SYS_BARS = "ui_sys_bars";
    public static final String KEY_UI_ZOOM = "ui_zoom_pct";
    public static final String KEY_HAPTIC_ENGINE = "ui_haptics";
    public static final String KEY_CUSTOM_ACCENT_RGB = "ui_custom_accent_rgb";
    public static final String KEY_CUSTOM_SURFACE_RGB = "ui_custom_surface_rgb";
    public static final String KEY_CUSTOM_SEEK_RGB = "ui_custom_seek_rgb";
    public static final String KEY_CUSTOM_TEXT_ACCENT_RGB = "ui_custom_text_accent_rgb";
    public static final String KEY_HIDDEN_VIEWS = "ui_hidden_views_json";
    public static final String KEY_WEAK_PHONE = "sys_weak_phone";
    public static final String KEY_GOOGLE_AUTH_FALLBACK = "auth_google_browser";
    public static final String KEY_THEME_PRESET = "ui_theme_preset";
    public static final String KEY_THEME_MODE = "ui_theme_mode";

    // Region Spoofing
    public static final String KEY_REGION_ENABLED = "reg_enabled";
    public static final String KEY_REGION_ISO = "reg_iso";
    public static final String KEY_REGION_OPERATOR = "reg_operator";
    public static final String KEY_REGION_CARRIER = "reg_carrier";

    // Cloud Badges & Custom Profile Style
    public static final String KEY_BADGES_ENABLED = "badges_enabled";
    public static final String KEY_BADGE_SERVER = "badges_server";
    public static final String KEY_BADGES_JSON = "badges_json";
    public static final String KEY_BADGES_CACHE = "badges_rtdb_cache";
    public static final String KEY_BADGES_SYNC_TS = "badges_sync_ts";
    public static final String KEY_BADGES_ETAG = "badges_etag";
    public static final String KEY_PROF_NICK_FONT = "prof_nick_font";
    public static final String KEY_PROF_NICK_COLOR = "prof_nick_color";
    public static final String KEY_PROF_FRAME = "prof_frame";
    public static final String KEY_PROF_FRAME_COLOR = "prof_frame_color";
    public static final String KEY_PROF_VIBE = "prof_vibe";
    public static final String KEY_CUR_UID = "cur_uid";
    public static final String KEY_CUR_SEC_UID = "cur_sec_uid";
    public static final String KEY_CUR_HANDLE = "cur_handle";
    public static final String KEY_CUR_NICK = "cur_nick";
    public static final String KEY_CUR_AVATAR = "cur_avatar";

    public static final String RTDB_BASE = "https://hermax-app-default-rtdb.europe-west1.firebasedatabase.app/hertok";
    public static final String DEFAULT_BADGE_SERVER = RTDB_BASE;
    public static final String DEFAULT_REGION_ISO = "nl";
    public static final String DEFAULT_REGION_OPERATOR = "20408";
    public static final String DEFAULT_REGION_CARRIER = "KPN";

    public static final class RegionPreset {
        public final String iso;
        public final String operatorCode;
        public final String carrierName;
        public final String label;

        public RegionPreset(String iso, String operatorCode, String carrierName, String label) {
            this.iso = iso;
            this.operatorCode = operatorCode;
            this.carrierName = carrierName;
            this.label = label;
        }

        public String displayName() {
            return localizedCountryName(iso, label);
        }

        public String flag() {
            return flagEmoji(iso);
        }
    }

    private static final String[][] RAW_COUNTRIES = {
        {"nl", "20408", "KPN", "Netherlands"},
        {"us", "310410", "AT&T", "United States"},
        {"gb", "23430", "EE", "United Kingdom"},
        {"de", "26201", "Telekom", "Germany"},
        {"fr", "20801", "Orange", "France"},
        {"es", "21401", "Movistar", "Spain"},
        {"it", "22201", "TIM", "Italy"},
        {"se", "24001", "Telia", "Sweden"},
        {"pl", "26003", "Orange", "Poland"},
        {"ua", "25503", "Kyivstar", "Ukraine"},
        {"kz", "40101", "Beeline", "Kazakhstan"},
        {"ru", "25001", "MTS", "Russia"},
        {"tr", "28601", "Turkcell", "Turkey"},
        {"br", "72406", "Vivo", "Brazil"},
        {"mx", "33403", "Telcel", "Mexico"},
        {"ca", "302220", "Telus", "Canada"},
        {"au", "50501", "Telstra", "Australia"},
        {"jp", "44010", "NTT Docomo", "Japan"},
        {"kr", "45005", "SK Telecom", "South Korea"},
        {"in", "40410", "Airtel", "India"},
        {"id", "51010", "Telkomsel", "Indonesia"},
        {"vn", "45201", "Viettel", "Vietnam"},
        {"th", "52001", "AIS", "Thailand"},
        {"ph", "51502", "Globe", "Philippines"},
        {"by", "25701", "A1", "Belarus"},
        {"md", "25901", "Orange", "Moldova"},
        {"ge", "28201", "Geocell", "Georgia"},
        {"am", "28301", "Beeline", "Armenia"},
        {"az", "40001", "Azercell", "Azerbaijan"},
        {"uz", "43404", "Beeline", "Uzbekistan"},
        {"kg", "43701", "Beeline", "Kyrgyzstan"},
        {"tj", "43601", "Babilon", "Tajikistan"},
        {"lt", "24601", "Telia", "Lithuania"},
        {"lv", "24701", "LMT", "Latvia"},
        {"ee", "24801", "Telia", "Estonia"},
        {"fi", "24491", "Elisa", "Finland"},
        {"no", "24201", "Telenor", "Norway"},
        {"dk", "23801", "TDC", "Denmark"},
        {"ie", "27201", "Vodafone", "Ireland"},
        {"pt", "26801", "Vodafone", "Portugal"},
        {"gr", "20201", "Cosmote", "Greece"},
        {"cz", "23001", "T-Mobile", "Czechia"},
        {"sk", "23101", "Orange", "Slovakia"},
        {"hu", "21630", "Telekom", "Hungary"},
        {"ro", "22601", "Vodafone", "Romania"},
        {"bg", "28401", "A1", "Bulgaria"},
        {"rs", "22003", "Telekom", "Serbia"},
        {"hr", "21901", "T-Mobile", "Croatia"},
        {"at", "23201", "A1", "Austria"},
        {"ch", "22801", "Swisscom", "Switzerland"},
        {"be", "20601", "Proximus", "Belgium"},
        {"il", "42501", "Partner", "Israel"},
        {"ae", "42402", "Etisalat", "United Arab Emirates"},
        {"sa", "42001", "STC", "Saudi Arabia"},
        {"eg", "60201", "Orange", "Egypt"},
        {"za", "65510", "Vodacom", "South Africa"},
        {"ng", "62130", "MTN", "Nigeria"},
        {"ar", "72234", "Personal", "Argentina"},
        {"cl", "73001", "Entel", "Chile"},
        {"co", "73201", "Claro", "Colombia"},
        {"pe", "71606", "Movistar", "Peru"},
        {"nz", "53001", "Vodafone", "New Zealand"},
        {"my", "50212", "Maxis", "Malaysia"},
        {"sg", "52501", "Singtel", "Singapore"},
        {"pk", "41001", "Mobilink", "Pakistan"},
        {"bd", "47001", "Grameenphone", "Bangladesh"},
        {"cn", "46000", "China Mobile", "China"},
        {"tw", "46692", "Chunghwa", "Taiwan"},
        {"hk", "45400", "CSL", "Hong Kong"},
        {"mo", "45501", "CTM", "Macau"},
        {"mn", "42899", "Mobicom", "Mongolia"},
        {"lk", "41302", "Dialog", "Sri Lanka"},
        {"np", "42901", "Nepal Telecom", "Nepal"},
        {"mm", "41401", "MPT", "Myanmar"},
        {"kh", "45601", "Cellcard", "Cambodia"},
        {"la", "45701", "LTC", "Laos"},
        {"af", "41201", "AWCC", "Afghanistan"},
        {"ir", "43211", "MCI", "Iran"},
        {"iq", "41820", "Zain", "Iraq"},
        {"jo", "41601", "Zain", "Jordan"},
        {"lb", "41501", "Alfa", "Lebanon"},
        {"sy", "41701", "Syriatel", "Syria"},
        {"kw", "41902", "Zain", "Kuwait"},
        {"qa", "42701", "Ooredoo", "Qatar"},
        {"bh", "42601", "Batelco", "Bahrain"},
        {"om", "42202", "Omantel", "Oman"},
        {"ye", "42101", "SabaFon", "Yemen"},
        {"cy", "28001", "Cytamobile", "Cyprus"},
        {"mt", "27801", "Vodafone", "Malta"},
        {"is", "27401", "Siminn", "Iceland"},
        {"lu", "27001", "POST", "Luxembourg"},
        {"si", "29341", "Telekom", "Slovenia"},
        {"ba", "21890", "BH Telecom", "Bosnia and Herzegovina"},
        {"me", "29701", "One", "Montenegro"},
        {"mk", "29401", "Telekom", "North Macedonia"},
        {"al", "27601", "One", "Albania"},
        {"ma", "60400", "Orange", "Morocco"},
        {"dz", "60301", "Mobilis", "Algeria"},
        {"tn", "60502", "Tunisie Telecom", "Tunisia"},
        {"ly", "60600", "Libyana", "Libya"},
        {"sd", "63401", "Zain", "Sudan"},
        {"et", "63601", "Ethio Telecom", "Ethiopia"},
        {"ke", "63902", "Safaricom", "Kenya"},
        {"tz", "64004", "Vodacom", "Tanzania"},
        {"ug", "64101", "Airtel", "Uganda"},
        {"rw", "63510", "MTN", "Rwanda"},
        {"gh", "62001", "MTN", "Ghana"},
        {"ci", "61203", "Orange", "Cote d'Ivoire"},
        {"sn", "60801", "Orange", "Senegal"},
        {"cm", "62401", "MTN", "Cameroon"},
        {"ao", "63102", "Unitel", "Angola"},
        {"zm", "64501", "Airtel", "Zambia"},
        {"zw", "64804", "Econet", "Zimbabwe"},
        {"mz", "64304", "Vodacom", "Mozambique"},
        {"mg", "64604", "Telma", "Madagascar"},
        {"cd", "63001", "Vodacom", "DR Congo"},
        {"ve", "73404", "Movistar", "Venezuela"},
        {"ec", "74000", "Movistar", "Ecuador"},
        {"bo", "73602", "Entel", "Bolivia"},
        {"py", "74402", "Claro", "Paraguay"},
        {"uy", "74801", "Antel", "Uruguay"},
        {"cr", "71201", "Kolbi", "Costa Rica"},
        {"pa", "71401", "+Movil", "Panama"},
        {"gt", "70401", "Claro", "Guatemala"},
        {"hn", "70802", "Tigo", "Honduras"},
        {"sv", "70601", "Claro", "El Salvador"},
        {"ni", "71021", "Claro", "Nicaragua"},
        {"do", "37002", "Claro", "Dominican Republic"},
        {"cu", "36801", "Cubacel", "Cuba"},
        {"jm", "338050", "Digicel", "Jamaica"},
        {"pr", "330110", "Claro", "Puerto Rico"},
        {"tt", "37412", "bmobile", "Trinidad and Tobago"},
        {"fj", "54201", "Vodafone", "Fiji"},
        {"pg", "53703", "Digicel", "Papua New Guinea"},
        {"tm", "43801", "MTS", "Turkmenistan"},
        {"mv", "47201", "Dhiraagu", "Maldives"},
        {"bt", "40211", "B-Mobile", "Bhutan"},
        {"bn", "52811", "DST", "Brunei"},
        {"gl", "29001", "Tusass", "Greenland"},
        {"ad", "21303", "Andorra Telecom", "Andorra"},
        {"mc", "21201", "Monaco Telecom", "Monaco"},
        {"li", "29501", "Swisscom", "Liechtenstein"},
        {"sm", "29201", "TIM", "San Marino"},
        {"aq", "00103", "Penguin Mobile", "Antarctica"},
        {"xx", "00101", "TestNet", "Test Region"},
        {"xa", "00102", "Poseidon", "Atlantis"},
        {"xp", "99999", "Corsair", "Free Waters"},
    };

    public static final List<RegionPreset> REGION_PRESETS;
    static {
        List<RegionPreset> list = new ArrayList<>(RAW_COUNTRIES.length);
        for (String[] row : RAW_COUNTRIES) {
            list.add(new RegionPreset(row[0], row[1], row[2], row[3]));
        }
        REGION_PRESETS = Collections.unmodifiableList(list);
    }

    private static volatile SharedPreferences sPrefs;
    private static volatile Context sAppContext;
    private static final CopyOnWriteArrayList<Runnable> sListeners = new CopyOnWriteArrayList<>();

    // Frozen-at-startup region values so telephony hooks stay invariant per process
    private static volatile Boolean sFrozenRegionEnabled;
    private static volatile String sFrozenRegionIso;
    private static volatile String sFrozenRegionOperator;
    private static volatile String sFrozenRegionCarrier;
    private static volatile boolean sPendingRestart = false;

    private static volatile boolean sAdBlock = true;
    private static volatile boolean sHideLive = false;
    private static volatile boolean sHidePhotos = false;
    private static volatile boolean sHideStories = false;
    private static volatile boolean sHideReposts = false;
    private static volatile int sMaxAgeHours = 0;
    private static volatile String sBlacklistRaw = "";
    private static volatile String[] sBlacklistTokens = new String[0];
    private static volatile int sMinDurationSec = 0;
    private static volatile int sMaxDurationSec = 0;
    private static volatile int sMinLikes = 0;
    private static volatile boolean sAntiRepeat = false;
    private static volatile boolean sWatchHistory = true;
    private static volatile boolean sShowDates = true;
    private static volatile boolean sZenFeed = false;
    private static volatile boolean sHideDigg = false;
    private static volatile boolean sHideCommentBtn = false;
    private static volatile boolean sHideFavBtn = false;
    private static volatile boolean sHideShareBtn = false;
    private static volatile boolean sCardCorners = true;

    private static volatile boolean sWatermarkFree = true;
    private static volatile boolean sUnlockDownloads = true;
    private static volatile boolean sRemovePhotoWm = true;
    private static volatile boolean sRemoveCommentWm = true;
    private static volatile boolean sUnlockMusic = true;
    private static volatile boolean sCleanLinks = true;

    private static volatile boolean sLockHighHz = true;
    private static volatile boolean sAutoScroll = false;
    private static volatile boolean sSpeedLock = true;
    private static volatile float sDefaultSpeed = 1.0f;
    private static volatile float sHoldSpeed = 2.0f;
    private static volatile boolean sWavySeek = true;
    private static volatile boolean sAlwaysSeekbar = true;
    private static volatile boolean sEdgeSwipes = true;
    private static volatile boolean sAmbientGlow = true;
    private static volatile boolean sDisableHdr = true;
    private static volatile boolean sBurnEye = false;
    private static volatile int sBurnEyeLevel = 30;
    private static volatile boolean sSponsorSkip = false;
    private static volatile boolean sSponsorToast = true;
    private static volatile int sSkipIntroSec = 0;
    private static volatile boolean sFloatingTool = true;

    private static volatile boolean sCommentCopy = true;
    private static volatile boolean sSaveStickers = true;
    private static volatile boolean sGhostRead = false;
    private static volatile boolean sGhostTyping = false;
    private static volatile boolean sGhostProfile = false;
    private static volatile boolean sGhostStory = false;
    private static volatile boolean sKeepRecalled = true;
    private static volatile boolean sStreaksMonitor = true;
    private static volatile boolean sStreakAutoExtend = false;
    private static volatile boolean sStreakRemind = true;
    private static volatile String sStreakMsg = "\uD83D\uDD25";
    private static volatile String sStreak3DayTargets = "[]";

    private static volatile boolean sNewProfile = true;
    private static volatile boolean sProfileBanner = true;
    private static volatile boolean sVoiceComments = true;
    private static volatile boolean sCommentPhotos = true;
    private static volatile boolean sCommentRepost = true;
    private static volatile boolean sSelfRepost = false;
    private static volatile boolean sTranslateComments = true;
    private static volatile boolean sHashtagsUnlimited = true;
    private static volatile boolean sBlockPushNag = true;

    private static volatile boolean sNavCapsule = true;
    private static volatile boolean sNavGlass = true;
    private static volatile boolean sLiveGlass = true;
    private static volatile boolean sTotalGlass = true;
    private static volatile int sGlassAlpha = 68;
    private static volatile int sGlassRadius = 22;
    private static volatile int sDockHeight = 56;
    private static volatile boolean sDockHideFriends = false;
    private static volatile boolean sDockHideCreate = false;
    private static volatile boolean sDockHideInbox = false;
    private static volatile boolean sDockHideOther = false;
    private static volatile boolean sDockLabels = true;
    private static volatile String sDockOrder = "home,friends,create,inbox,profile";
    private static volatile String sDesignMode = "glass";
    private static volatile boolean sNavKeepDimmed = false;
    private static volatile boolean sStudioRow = true;
    private static volatile boolean sAccentEnabled = true;
    private static volatile boolean sSysBars = true;
    private static volatile int sUiZoom = 100;
    private static volatile boolean sHapticEngine = true;
    private static volatile int sCustomAccentRgb = 0;
    private static volatile int sCustomSurfaceRgb = 0;
    private static volatile int sCustomSeekRgb = 0;
    private static volatile int sCustomTextAccentRgb = 0;
    private static volatile String sHiddenViewsJson = "[]";
    private static volatile boolean sWeakPhone = false;
    private static volatile boolean sGoogleAuthFallback = true;

    // Region spoof ON by default (NL) so TikTok does not fall back to the frozen local feed.
    private static volatile boolean sRegionEnabled = true;
    private static volatile String sRegionIso = DEFAULT_REGION_ISO;
    private static volatile String sRegionOperator = DEFAULT_REGION_OPERATOR;
    private static volatile String sRegionCarrier = DEFAULT_REGION_CARRIER;
    private static volatile String sThemePreset = "violet";
    private static volatile String sThemeMode = "dark";
    private static volatile boolean sBadgesEnabled = true;
    private static volatile String sProfNickFont = "normal";
    private static volatile String sProfNickColor = "";
    private static volatile String sProfFrame = "none";
    private static volatile String sProfFrameColor = "theme";
    private static volatile String sProfVibe = "";

    private static volatile String sCurUid = "";
    private static volatile String sCurSecUid = "";
    private static volatile String sCurHandle = "";
    private static volatile String sCurNick = "";
    private static volatile String sCurAvatar = "";

    private HerTokConfig() {}

    public static void ensureInit() {
        if (sPrefs != null) return;
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method m = at.getMethod("currentApplication");
            Object app = m.invoke(null);
            if (app instanceof Application) {
                init((Application) app);
            }
        } catch (Throwable ignored) {
        }
    }

    public static void init(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app == null) app = context;
        sAppContext = app;
        if (sPrefs == null) {
            synchronized (HerTokConfig.class) {
                if (sPrefs == null) {
                    sPrefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
                    reloadCache();
                }
            }
        }
    }

    public static Context getAppContext() {
        ensureInit();
        return sAppContext;
    }

    public static void addChangeListener(Runnable r) {
        if (r != null && !sListeners.contains(r)) sListeners.add(r);
    }

    public static void removeChangeListener(Runnable r) {
        if (r != null) sListeners.remove(r);
    }

    private static void notifyListeners() {
        for (Runnable r : sListeners) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void reloadCache() {
        SharedPreferences p = sPrefs;
        if (p == null) return;
        sAdBlock = p.getBoolean(KEY_AD_BLOCK, true);
        sHideLive = p.getBoolean(KEY_HIDE_LIVE, false);
        sHidePhotos = p.getBoolean(KEY_HIDE_PHOTOS, false);
        sHideStories = p.getBoolean(KEY_HIDE_STORIES, false);
        sHideReposts = p.getBoolean(KEY_HIDE_REPOSTS, false);
        sMaxAgeHours = p.getInt(KEY_MAX_AGE_HOURS, 0);
        setBlacklistInternal(p.getString(KEY_BLACKLIST, ""));
        sMinDurationSec = p.getInt(KEY_MIN_DURATION_SEC, 0);
        sMaxDurationSec = p.getInt(KEY_MAX_DURATION_SEC, 0);
        sMinLikes = p.getInt(KEY_MIN_LIKES, 0);
        sAntiRepeat = p.getBoolean(KEY_ANTI_REPEAT, false);
        sWatchHistory = p.getBoolean(KEY_WATCH_HISTORY, true);
        sShowDates = p.getBoolean(KEY_SHOW_DATES, true);
        sZenFeed = p.getBoolean(KEY_ZEN_FEED, false);
        sHideDigg = p.getBoolean(KEY_HIDE_DIGG, false);
        sHideCommentBtn = p.getBoolean(KEY_HIDE_COMMENT_BTN, false);
        sHideFavBtn = p.getBoolean(KEY_HIDE_FAV_BTN, false);
        sHideShareBtn = p.getBoolean(KEY_HIDE_SHARE_BTN, false);
        sCardCorners = p.getBoolean(KEY_CARD_CORNERS, true);

        sWatermarkFree = p.getBoolean(KEY_WATERMARK_FREE, true);
        sUnlockDownloads = p.getBoolean(KEY_UNLOCK_DOWNLOADS, true);
        sRemovePhotoWm = p.getBoolean(KEY_REMOVE_PHOTO_WM, true);
        sRemoveCommentWm = p.getBoolean(KEY_REMOVE_COMMENT_WM, true);
        sUnlockMusic = p.getBoolean(KEY_UNLOCK_MUSIC, true);
        sCleanLinks = p.getBoolean(KEY_CLEAN_LINKS, true);

        sLockHighHz = p.getBoolean(KEY_LOCK_HIGH_HZ, true);
        sAutoScroll = p.getBoolean(KEY_AUTO_SCROLL, false);
        sSpeedLock = p.getBoolean(KEY_SPEED_LOCK, true);
        sDefaultSpeed = p.getFloat(KEY_DEFAULT_SPEED, 1.0f);
        sHoldSpeed = p.getFloat(KEY_HOLD_SPEED, 2.0f);
        sWavySeek = p.getBoolean(KEY_WAVY_SEEK, true);
        sAlwaysSeekbar = p.getBoolean(KEY_ALWAYS_SEEKBAR, true);
        sEdgeSwipes = p.getBoolean(KEY_EDGE_SWIPES, true);
        sAmbientGlow = p.getBoolean(KEY_AMBIENT_GLOW, true);
        sDisableHdr = p.getBoolean(KEY_DISABLE_HDR, true);
        sBurnEye = p.getBoolean(KEY_BURN_EYE, false);
        sBurnEyeLevel = p.getInt(KEY_BURN_EYE_LEVEL, 30);
        sSponsorSkip = p.getBoolean(KEY_SPONSOR_SKIP, false);
        sSponsorToast = p.getBoolean(KEY_SPONSOR_TOAST, true);
        sSkipIntroSec = p.getInt(KEY_SKIP_INTRO_SEC, 0);
        sFloatingTool = p.getBoolean(KEY_FLOATING_TOOL, true);

        sCommentCopy = p.getBoolean(KEY_COMMENT_COPY, true);
        sSaveStickers = p.getBoolean(KEY_SAVE_STICKERS, true);
        sGhostRead = p.getBoolean(KEY_GHOST_READ, false);
        sGhostTyping = p.getBoolean(KEY_GHOST_TYPING, false);
        sGhostProfile = p.getBoolean(KEY_GHOST_PROFILE, false);
        sGhostStory = p.getBoolean(KEY_GHOST_STORY, false);
        sKeepRecalled = p.getBoolean(KEY_KEEP_RECALLED, true);
        sStreaksMonitor = p.getBoolean(KEY_STREAKS_MONITOR, true);
        sStreakAutoExtend = p.getBoolean(KEY_STREAK_AUTO_EXTEND, false);
        sStreakRemind = p.getBoolean(KEY_STREAK_REMIND, true);
        sStreakMsg = p.getString(KEY_STREAK_MSG, "\uD83D\uDD25");
        if (sStreakMsg == null || sStreakMsg.trim().isEmpty()) sStreakMsg = "\uD83D\uDD25";
        sStreak3DayTargets = nonNull(p.getString(KEY_STREAK_3DAY_TARGETS, "[]"));
        if (sStreak3DayTargets.isEmpty()) sStreak3DayTargets = "[]";

        sNewProfile = p.getBoolean(KEY_NEW_PROFILE, true);
        sProfileBanner = p.getBoolean(KEY_PROFILE_BANNER, true);
        sVoiceComments = p.getBoolean(KEY_VOICE_COMMENTS, true);
        sCommentPhotos = p.getBoolean(KEY_COMMENT_PHOTOS, true);
        sCommentRepost = p.getBoolean(KEY_COMMENT_REPOST, true);
        sSelfRepost = p.getBoolean(KEY_SELF_REPOST, false);
        sTranslateComments = p.getBoolean(KEY_TRANSLATE_COMMENTS, true);
        sHashtagsUnlimited = p.getBoolean(KEY_HASHTAGS_UNLIMITED, true);
        sBlockPushNag = p.getBoolean(KEY_BLOCK_PUSH_NAG, true);

        sNavCapsule = p.getBoolean(KEY_NAV_CAPSULE, true);
        sNavGlass = p.getBoolean(KEY_NAV_GLASS, true);
        sLiveGlass = p.getBoolean(KEY_LIVE_GLASS, true);
        sTotalGlass = p.getBoolean(KEY_TOTAL_GLASS, true);
        sGlassAlpha = Math.max(20, Math.min(95, p.getInt(KEY_GLASS_ALPHA, 68)));
        sGlassRadius = Math.max(8, Math.min(34, p.getInt(KEY_GLASS_RADIUS, 22)));
        sDockHeight = Math.max(44, Math.min(68, p.getInt(KEY_DOCK_HEIGHT, 56)));
        sDockHideFriends = p.getBoolean(KEY_DOCK_HIDE_FRIENDS, false);
        sDockHideCreate = p.getBoolean(KEY_DOCK_HIDE_CREATE, false);
        sDockHideInbox = p.getBoolean(KEY_DOCK_HIDE_INBOX, false);
        sDockHideOther = p.getBoolean(KEY_DOCK_HIDE_OTHER, false);
        sDockLabels = p.getBoolean(KEY_DOCK_LABELS, true);
        sDockOrder = nonNull(p.getString(KEY_DOCK_ORDER, "home,friends,create,inbox,profile"));
        if (sDockOrder.isEmpty()) sDockOrder = "home,friends,create,inbox,profile";
        String dm = p.getString(KEY_DESIGN_MODE, sNavGlass ? "glass" : "md3");
        sDesignMode = dm == null || dm.isEmpty() ? "glass" : dm;
        sNavKeepDimmed = p.getBoolean(KEY_NAV_KEEP_DIMMED, false);
        sStudioRow = p.getBoolean(KEY_STUDIO_ROW, true);
        sAccentEnabled = p.getBoolean(KEY_ACCENT_ENABLED, true);
        sSysBars = p.getBoolean(KEY_SYS_BARS, true);
        sUiZoom = Math.max(85, Math.min(120, p.getInt(KEY_UI_ZOOM, 100)));
        sHapticEngine = p.getBoolean(KEY_HAPTIC_ENGINE, true);
        sCustomAccentRgb = p.getInt(KEY_CUSTOM_ACCENT_RGB, 0);
        sCustomSurfaceRgb = p.getInt(KEY_CUSTOM_SURFACE_RGB, 0);
        sCustomSeekRgb = p.getInt(KEY_CUSTOM_SEEK_RGB, 0);
        sCustomTextAccentRgb = p.getInt(KEY_CUSTOM_TEXT_ACCENT_RGB, 0);
        sHiddenViewsJson = nonNull(p.getString(KEY_HIDDEN_VIEWS, "[]"));
        if (sHiddenViewsJson.isEmpty()) sHiddenViewsJson = "[]";
        sWeakPhone = p.getBoolean(KEY_WEAK_PHONE, false);
        sGoogleAuthFallback = p.getBoolean(KEY_GOOGLE_AUTH_FALLBACK, true);

        sRegionEnabled = p.getBoolean(KEY_REGION_ENABLED, true);
        String iso = p.getString(KEY_REGION_ISO, DEFAULT_REGION_ISO);
        RegionPreset fallbackPreset = findRegionByIso(iso);
        if (fallbackPreset == null) fallbackPreset = REGION_PRESETS.get(0);
        sRegionIso = fallbackPreset.iso;
        String op = p.getString(KEY_REGION_OPERATOR, fallbackPreset.operatorCode);
        sRegionOperator = (op == null || op.isEmpty()) ? fallbackPreset.operatorCode : op;
        String car = p.getString(KEY_REGION_CARRIER, fallbackPreset.carrierName);
        sRegionCarrier = (car == null || car.isEmpty()) ? fallbackPreset.carrierName : car;

        sThemePreset = p.getString(KEY_THEME_PRESET, "violet");
        sThemeMode = p.getString(KEY_THEME_MODE, "dark");
        sBadgesEnabled = p.getBoolean(KEY_BADGES_ENABLED, true);
        sProfNickFont = nonNull(p.getString(KEY_PROF_NICK_FONT, "normal"));
        if (sProfNickFont.isEmpty()) sProfNickFont = "normal";
        sProfNickColor = nonNull(p.getString(KEY_PROF_NICK_COLOR, ""));
        sProfFrame = nonNull(p.getString(KEY_PROF_FRAME, "none"));
        if (sProfFrame.isEmpty()) sProfFrame = "none";
        sProfFrameColor = nonNull(p.getString(KEY_PROF_FRAME_COLOR, "theme"));
        if (sProfFrameColor.isEmpty()) sProfFrameColor = "theme";
        sProfVibe = nonNull(p.getString(KEY_PROF_VIBE, ""));

        sCurUid = nonNull(p.getString(KEY_CUR_UID, ""));
        sCurSecUid = nonNull(p.getString(KEY_CUR_SEC_UID, ""));
        sCurHandle = nonNull(p.getString(KEY_CUR_HANDLE, ""));
        sCurNick = nonNull(p.getString(KEY_CUR_NICK, ""));
        sCurAvatar = nonNull(p.getString(KEY_CUR_AVATAR, ""));

        freezeRegionOnce();
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    private static void freezeRegionOnce() {
        if (sAppContext == null || sPrefs == null) return;
        if (sFrozenRegionEnabled == null) {
            sFrozenRegionEnabled = sRegionEnabled;
            sFrozenRegionIso = sRegionIso;
            sFrozenRegionOperator = sRegionOperator;
            sFrozenRegionCarrier = sRegionCarrier;
        }
    }

    private static void setBlacklistInternal(String raw) {
        sBlacklistRaw = raw == null ? "" : raw;
        String[] split = sBlacklistRaw.toLowerCase(Locale.ROOT).split("[,;\\n]");
        List<String> clean = new ArrayList<>();
        for (String tok : split) {
            String t = tok.trim();
            if (!t.isEmpty()) clean.add(t);
        }
        sBlacklistTokens = clean.toArray(new String[0]);
    }

    private static boolean requiresRestart(String key) {
        if (key == null) return false;
        if (key.startsWith("reg_") || key.startsWith("flag_")) return true;
        return KEY_AD_BLOCK.equals(key)
                || KEY_STUDIO_ROW.equals(key)
                || KEY_NAV_GLASS.equals(key)
                || KEY_NAV_CAPSULE.equals(key)
                || KEY_LIVE_GLASS.equals(key)
                || KEY_DESIGN_MODE.equals(key)
                || KEY_CARD_CORNERS.equals(key)
                || KEY_GOOGLE_AUTH_FALLBACK.equals(key);
    }

    public static boolean hasPendingRestart() {
        ensureInit();
        if (sPendingRestart) return true;
        if (sFrozenRegionEnabled != null) {
            if (sFrozenRegionEnabled.booleanValue() != sRegionEnabled) return true;
            if (!sRegionIso.equalsIgnoreCase(nonNull(sFrozenRegionIso))) return true;
        }
        return false;
    }

    public static void markPendingRestart() {
        sPendingRestart = true;
    }

    public static void clearPendingRestart() {
        sPendingRestart = false;
    }

    public static void setBoolean(String key, boolean value) {
        ensureInit();
        boolean changed = true;
        if (sPrefs != null && sPrefs.contains(key)) {
            changed = sPrefs.getBoolean(key, value) != value;
        }
        if (sPrefs != null) {
            SharedPreferences.Editor ed = sPrefs.edit().putBoolean(key, value);
            if (KEY_REGION_ENABLED.equals(key)) ed.commit();
            else ed.apply();
        }
        if (KEY_AD_BLOCK.equals(key)) sAdBlock = value;
        else if (KEY_HIDE_LIVE.equals(key)) sHideLive = value;
        else if (KEY_HIDE_PHOTOS.equals(key)) sHidePhotos = value;
        else if (KEY_HIDE_STORIES.equals(key)) sHideStories = value;
        else if (KEY_HIDE_REPOSTS.equals(key)) sHideReposts = value;
        else if (KEY_ANTI_REPEAT.equals(key)) sAntiRepeat = value;
        else if (KEY_WATCH_HISTORY.equals(key)) sWatchHistory = value;
        else if (KEY_SHOW_DATES.equals(key)) sShowDates = value;
        else if (KEY_ZEN_FEED.equals(key)) sZenFeed = value;
        else if (KEY_HIDE_DIGG.equals(key)) sHideDigg = value;
        else if (KEY_HIDE_COMMENT_BTN.equals(key)) sHideCommentBtn = value;
        else if (KEY_HIDE_FAV_BTN.equals(key)) sHideFavBtn = value;
        else if (KEY_HIDE_SHARE_BTN.equals(key)) sHideShareBtn = value;
        else if (KEY_CARD_CORNERS.equals(key)) sCardCorners = value;
        else if (KEY_WATERMARK_FREE.equals(key)) sWatermarkFree = value;
        else if (KEY_UNLOCK_DOWNLOADS.equals(key)) sUnlockDownloads = value;
        else if (KEY_REMOVE_PHOTO_WM.equals(key)) sRemovePhotoWm = value;
        else if (KEY_REMOVE_COMMENT_WM.equals(key)) sRemoveCommentWm = value;
        else if (KEY_UNLOCK_MUSIC.equals(key)) sUnlockMusic = value;
        else if (KEY_CLEAN_LINKS.equals(key)) sCleanLinks = value;
        else if (KEY_LOCK_HIGH_HZ.equals(key)) sLockHighHz = value;
        else if (KEY_AUTO_SCROLL.equals(key)) sAutoScroll = value;
        else if (KEY_SPEED_LOCK.equals(key)) sSpeedLock = value;
        else if (KEY_WAVY_SEEK.equals(key)) sWavySeek = value;
        else if (KEY_ALWAYS_SEEKBAR.equals(key)) sAlwaysSeekbar = value;
        else if (KEY_EDGE_SWIPES.equals(key)) sEdgeSwipes = value;
        else if (KEY_AMBIENT_GLOW.equals(key)) sAmbientGlow = value;
        else if (KEY_DISABLE_HDR.equals(key)) sDisableHdr = value;
        else if (KEY_BURN_EYE.equals(key)) sBurnEye = value;
        else if (KEY_SPONSOR_SKIP.equals(key)) sSponsorSkip = value;
        else if (KEY_SPONSOR_TOAST.equals(key)) sSponsorToast = value;
        else if (KEY_FLOATING_TOOL.equals(key)) sFloatingTool = value;
        else if (KEY_COMMENT_COPY.equals(key)) sCommentCopy = value;
        else if (KEY_SAVE_STICKERS.equals(key)) sSaveStickers = value;
        else if (KEY_GHOST_READ.equals(key)) sGhostRead = value;
        else if (KEY_GHOST_TYPING.equals(key)) sGhostTyping = value;
        else if (KEY_GHOST_PROFILE.equals(key)) sGhostProfile = value;
        else if (KEY_GHOST_STORY.equals(key)) sGhostStory = value;
        else if (KEY_KEEP_RECALLED.equals(key)) sKeepRecalled = value;
        else if (KEY_STREAKS_MONITOR.equals(key)) sStreaksMonitor = value;
        else if (KEY_STREAK_AUTO_EXTEND.equals(key)) sStreakAutoExtend = value;
        else if (KEY_STREAK_REMIND.equals(key)) sStreakRemind = value;
        else if (KEY_NEW_PROFILE.equals(key)) sNewProfile = value;
        else if (KEY_PROFILE_BANNER.equals(key)) sProfileBanner = value;
        else if (KEY_VOICE_COMMENTS.equals(key)) sVoiceComments = value;
        else if (KEY_COMMENT_PHOTOS.equals(key)) sCommentPhotos = value;
        else if (KEY_COMMENT_REPOST.equals(key)) sCommentRepost = value;
        else if (KEY_SELF_REPOST.equals(key)) sSelfRepost = value;
        else if (KEY_TRANSLATE_COMMENTS.equals(key)) sTranslateComments = value;
        else if (KEY_HASHTAGS_UNLIMITED.equals(key)) sHashtagsUnlimited = value;
        else if (KEY_BLOCK_PUSH_NAG.equals(key)) sBlockPushNag = value;
        else if (KEY_NAV_CAPSULE.equals(key)) sNavCapsule = value;
        else if (KEY_NAV_GLASS.equals(key)) sNavGlass = value;
        else if (KEY_LIVE_GLASS.equals(key)) sLiveGlass = value;
        else if (KEY_TOTAL_GLASS.equals(key)) sTotalGlass = value;
        else if (KEY_DOCK_HIDE_FRIENDS.equals(key)) sDockHideFriends = value;
        else if (KEY_DOCK_HIDE_CREATE.equals(key)) sDockHideCreate = value;
        else if (KEY_DOCK_HIDE_INBOX.equals(key)) sDockHideInbox = value;
        else if (KEY_DOCK_HIDE_OTHER.equals(key)) sDockHideOther = value;
        else if (KEY_DOCK_LABELS.equals(key)) sDockLabels = value;
        else if (KEY_NAV_KEEP_DIMMED.equals(key)) sNavKeepDimmed = value;
        else if (KEY_STUDIO_ROW.equals(key)) sStudioRow = value;
        else if (KEY_ACCENT_ENABLED.equals(key)) sAccentEnabled = value;
        else if (KEY_SYS_BARS.equals(key)) sSysBars = value;
        else if (KEY_HAPTIC_ENGINE.equals(key)) sHapticEngine = value;
        else if (KEY_WEAK_PHONE.equals(key)) sWeakPhone = value;
        else if (KEY_GOOGLE_AUTH_FALLBACK.equals(key)) sGoogleAuthFallback = value;
        else if (KEY_REGION_ENABLED.equals(key)) sRegionEnabled = value;
        else if (KEY_BADGES_ENABLED.equals(key)) sBadgesEnabled = value;

        if (changed && requiresRestart(key)) sPendingRestart = true;
        notifyListeners();
    }

    public static void setInt(String key, int value) {
        ensureInit();
        if (sPrefs != null) sPrefs.edit().putInt(key, value).apply();
        if (KEY_MAX_AGE_HOURS.equals(key)) sMaxAgeHours = value;
        else if (KEY_MIN_DURATION_SEC.equals(key)) sMinDurationSec = Math.max(0, value);
        else if (KEY_MAX_DURATION_SEC.equals(key)) sMaxDurationSec = Math.max(0, value);
        else if (KEY_MIN_LIKES.equals(key)) sMinLikes = Math.max(0, value);
        else if (KEY_BURN_EYE_LEVEL.equals(key)) sBurnEyeLevel = value;
        else if (KEY_SKIP_INTRO_SEC.equals(key)) sSkipIntroSec = value;
        else if (KEY_GLASS_ALPHA.equals(key)) sGlassAlpha = Math.max(20, Math.min(95, value));
        else if (KEY_GLASS_RADIUS.equals(key)) sGlassRadius = Math.max(8, Math.min(34, value));
        else if (KEY_DOCK_HEIGHT.equals(key)) sDockHeight = Math.max(44, Math.min(68, value));
        else if (KEY_UI_ZOOM.equals(key)) sUiZoom = Math.max(85, Math.min(120, value));
        else if (KEY_CUSTOM_ACCENT_RGB.equals(key)) sCustomAccentRgb = value;
        else if (KEY_CUSTOM_SURFACE_RGB.equals(key)) sCustomSurfaceRgb = value;
        else if (KEY_CUSTOM_SEEK_RGB.equals(key)) sCustomSeekRgb = value;
        else if (KEY_CUSTOM_TEXT_ACCENT_RGB.equals(key)) sCustomTextAccentRgb = value;
        notifyListeners();
    }

    public static void setFloat(String key, float value) {
        ensureInit();
        if (sPrefs != null) sPrefs.edit().putFloat(key, value).apply();
        if (KEY_DEFAULT_SPEED.equals(key)) sDefaultSpeed = value;
        else if (KEY_HOLD_SPEED.equals(key)) sHoldSpeed = value;
        notifyListeners();
    }

    public static void setString(String key, String value) {
        ensureInit();
        String safe = value == null ? "" : value;
        boolean changed = true;
        if (sPrefs != null && sPrefs.contains(key)) {
            changed = !safe.equals(sPrefs.getString(key, ""));
        }
        if (sPrefs != null) {
            SharedPreferences.Editor ed = sPrefs.edit().putString(key, safe);
            if (key.startsWith("reg_")) ed.commit();
            else ed.apply();
        }
        if (KEY_REGION_ISO.equals(key)) sRegionIso = safe.toLowerCase(Locale.ROOT);
        else if (KEY_REGION_OPERATOR.equals(key)) sRegionOperator = safe;
        else if (KEY_REGION_CARRIER.equals(key)) sRegionCarrier = safe;
        else if (KEY_THEME_PRESET.equals(key)) sThemePreset = safe;
        else if (KEY_THEME_MODE.equals(key)) sThemeMode = safe;
        else if (KEY_DOCK_ORDER.equals(key)) sDockOrder = safe.isEmpty() ? "home,friends,create,inbox,profile" : safe;
        else if (KEY_HIDDEN_VIEWS.equals(key)) sHiddenViewsJson = safe.isEmpty() ? "[]" : safe;
        else if (KEY_STREAK_MSG.equals(key)) sStreakMsg = safe.trim().isEmpty() ? "\uD83D\uDD25" : safe.trim();
        else if (KEY_STREAK_3DAY_TARGETS.equals(key)) sStreak3DayTargets = safe.isEmpty() ? "[]" : safe;
        else if (KEY_PROF_NICK_FONT.equals(key)) sProfNickFont = safe.isEmpty() ? "normal" : safe;
        else if (KEY_PROF_NICK_COLOR.equals(key)) sProfNickColor = safe;
        else if (KEY_PROF_FRAME.equals(key)) sProfFrame = safe.isEmpty() ? "none" : safe;
        else if (KEY_PROF_FRAME_COLOR.equals(key)) sProfFrameColor = safe.isEmpty() ? "theme" : safe;
        else if (KEY_PROF_VIBE.equals(key)) sProfVibe = safe;
        else if (KEY_DESIGN_MODE.equals(key)) {
            sDesignMode = safe.isEmpty() ? "glass" : safe;
            boolean glass = "glass".equalsIgnoreCase(sDesignMode);
            sNavGlass = glass;
            if (sPrefs != null) sPrefs.edit().putBoolean(KEY_NAV_GLASS, glass).apply();
        } else if (KEY_BLACKLIST.equals(key)) setBlacklistInternal(safe);

        if (changed && requiresRestart(key)) sPendingRestart = true;
        notifyListeners();
    }

    public static RegionPreset findRegionByIso(String iso) {
        if (iso == null) return null;
        for (RegionPreset p : REGION_PRESETS) {
            if (p.iso.equalsIgnoreCase(iso)) return p;
        }
        return null;
    }

    public static void applyRegionPreset(String iso) {
        RegionPreset p = findRegionByIso(iso);
        if (p == null) return;
        ensureInit();
        boolean changed = !sRegionEnabled || !p.iso.equalsIgnoreCase(sRegionIso);
        if (sPrefs != null) {
            sPrefs.edit()
                    .putBoolean(KEY_REGION_ENABLED, true)
                    .putString(KEY_REGION_ISO, p.iso)
                    .putString(KEY_REGION_OPERATOR, p.operatorCode)
                    .putString(KEY_REGION_CARRIER, p.carrierName)
                    .commit();
        }
        sRegionEnabled = true;
        sRegionIso = p.iso;
        sRegionOperator = p.operatorCode;
        sRegionCarrier = p.carrierName;
        if (changed) sPendingRestart = true;
        notifyListeners();
    }

    public static String localizedCountryName(String iso, String fallbackLabel) {
        if (iso == null) return fallbackLabel == null ? "" : fallbackLabel;
        String lower = iso.toLowerCase(Locale.ROOT);
        if ("xx".equals(lower)) return "Страна невыученных уроков";
        if ("xa".equals(lower)) return "Атлантида";
        if ("xp".equals(lower)) return "Пиратская республика";
        if ("aq".equals(lower)) return "Антарктида";
        try {
            String display = new Locale("", lower.toUpperCase(Locale.ROOT)).getDisplayCountry(Locale.getDefault());
            if (display != null && !display.isEmpty() && !display.equalsIgnoreCase(lower)) {
                return display;
            }
        } catch (Throwable ignored) {
        }
        return fallbackLabel == null ? lower.toUpperCase(Locale.ROOT) : fallbackLabel;
    }

    public static String flagEmoji(String iso) {
        if (iso == null) return "\uD83C\uDF0D";
        String lower = iso.toLowerCase(Locale.ROOT);
        if ("xx".equals(lower)) return "\uD83D\uDCDD";
        if ("xa".equals(lower)) return "\uD83D\uDD31";
        if ("xp".equals(lower)) return "\uD83C\uDFF4\u200D\u2620\uFE0F";
        String upper = lower.toUpperCase(Locale.ROOT);
        if (upper.length() == 2) {
            char a = upper.charAt(0);
            char b = upper.charAt(1);
            if (a >= 'A' && a <= 'Z' && b >= 'A' && b <= 'Z') {
                int c1 = 0x1F1E6 + (a - 'A');
                int c2 = 0x1F1E6 + (b - 'A');
                return new String(Character.toChars(c1)) + new String(Character.toChars(c2));
            }
        }
        return "\uD83C\uDF0D";
    }

    public static String getString(String key, String fallback) {
        ensureInit();
        if (sPrefs == null) return fallback;
        String val = sPrefs.getString(key, fallback);
        return val != null ? val : fallback;
    }

    public static boolean getBoolean(String key, boolean fallback) {
        ensureInit();
        return sPrefs != null ? sPrefs.getBoolean(key, fallback) : fallback;
    }

    // Frozen per-process region accessors (used by Telephony / Subscription hooks)
    public static boolean isFrozenRegionEnabled() {
        ensureInit();
        if (sAppContext == null || sPrefs == null) return false;
        freezeRegionOnce();
        return sFrozenRegionEnabled != null ? sFrozenRegionEnabled.booleanValue() : sRegionEnabled;
    }

    public static String getFrozenRegionIso() {
        ensureInit();
        freezeRegionOnce();
        return sFrozenRegionIso != null ? sFrozenRegionIso : sRegionIso;
    }

    public static String getFrozenRegionOperator() {
        ensureInit();
        freezeRegionOnce();
        return sFrozenRegionOperator != null ? sFrozenRegionOperator : sRegionOperator;
    }

    public static String getFrozenRegionCarrier() {
        ensureInit();
        freezeRegionOnce();
        return sFrozenRegionCarrier != null ? sFrozenRegionCarrier : sRegionCarrier;
    }

    public static boolean isAdBlockEnabled() { ensureInit(); return sAdBlock; }
    public static boolean isHideLive() { ensureInit(); return sHideLive; }
    public static boolean isHidePhotos() { ensureInit(); return sHidePhotos; }
    public static boolean isHideStories() { ensureInit(); return sHideStories; }
    public static boolean isHideReposts() { ensureInit(); return sHideReposts; }
    public static int getMaxAgeHours() { ensureInit(); return sMaxAgeHours; }
    public static String getBlacklistRaw() { ensureInit(); return sBlacklistRaw; }
    public static String[] getBlacklistTokens() { ensureInit(); return sBlacklistTokens; }
    public static int getMinDurationSec() { ensureInit(); return sMinDurationSec; }
    public static int getMaxDurationSec() { ensureInit(); return sMaxDurationSec; }
    public static int getMinLikes() { ensureInit(); return sMinLikes; }
    public static boolean isAntiRepeat() { ensureInit(); return sAntiRepeat; }
    public static boolean isWatchHistoryEnabled() { ensureInit(); return sWatchHistory; }
    public static boolean isShowDates() { ensureInit(); return sShowDates; }
    public static boolean isZenFeed() { ensureInit(); return sZenFeed; }
    public static boolean isHideDigg() { ensureInit(); return sHideDigg; }
    public static boolean isHideCommentBtn() { ensureInit(); return sHideCommentBtn; }
    public static boolean isHideFavBtn() { ensureInit(); return sHideFavBtn; }
    public static boolean isHideShareBtn() { ensureInit(); return sHideShareBtn; }
    public static boolean isCardCorners() { ensureInit(); return sCardCorners; }

    public static boolean isWatermarkFree() { ensureInit(); return sWatermarkFree; }
    public static boolean isUnlockDownloads() { ensureInit(); return sUnlockDownloads; }
    public static boolean isRemovePhotoWm() { ensureInit(); return sRemovePhotoWm; }
    public static boolean isRemoveCommentWm() { ensureInit(); return sRemoveCommentWm; }
    public static boolean isUnlockMusic() { ensureInit(); return sUnlockMusic; }
    public static boolean isCleanLinks() { ensureInit(); return sCleanLinks; }

    public static boolean isLockHighHz() { ensureInit(); return sLockHighHz; }
    public static boolean isAutoScroll() { ensureInit(); return sAutoScroll; }
    public static boolean isSpeedLock() { ensureInit(); return sSpeedLock; }
    public static float getDefaultSpeed() { ensureInit(); return sDefaultSpeed; }
    public static float getHoldSpeed() { ensureInit(); return sHoldSpeed; }
    public static boolean isWavySeek() { ensureInit(); return sWavySeek && !sWeakPhone; }
    public static boolean isAlwaysSeekbar() { ensureInit(); return sAlwaysSeekbar; }
    public static boolean isEdgeSwipes() { ensureInit(); return sEdgeSwipes; }
    public static boolean isAmbientGlow() { ensureInit(); return sAmbientGlow && !sWeakPhone; }
    public static boolean isDisableHdr() { ensureInit(); return sDisableHdr; }
    public static boolean isBurnEye() { ensureInit(); return sBurnEye; }
    public static int getBurnEyeLevel() { ensureInit(); return sBurnEyeLevel; }
    public static boolean isSponsorSkip() { ensureInit(); return sSponsorSkip; }
    public static boolean isSponsorToast() { ensureInit(); return sSponsorToast; }
    public static int getSkipIntroSec() { ensureInit(); return sSkipIntroSec; }
    public static boolean isFloatingTool() { ensureInit(); return sFloatingTool; }
    public static boolean isCommentCopy() { ensureInit(); return sCommentCopy; }
    public static boolean isSaveStickers() { ensureInit(); return sSaveStickers; }
    public static boolean isGhostRead() { ensureInit(); return sGhostRead; }
    public static boolean isGhostTyping() { ensureInit(); return sGhostTyping; }
    public static boolean isGhostProfile() { ensureInit(); return sGhostProfile; }
    public static boolean isGhostStory() { ensureInit(); return sGhostStory; }
    public static boolean isKeepRecalled() { ensureInit(); return sKeepRecalled; }
    public static boolean isStreaksMonitor() { ensureInit(); return sStreaksMonitor; }
    public static boolean isStreakAutoExtend() { ensureInit(); return sStreakAutoExtend; }
    public static boolean isStreakRemind() { ensureInit(); return sStreakRemind; }
    public static String getStreakMsg() { ensureInit(); return sStreakMsg; }
    public static String getStreak3DayTargetsJson() { ensureInit(); return sStreak3DayTargets; }

    public static boolean isNewProfile() { ensureInit(); return sNewProfile; }
    public static boolean isProfileBanner() { ensureInit(); return sProfileBanner; }
    public static boolean isVoiceComments() { ensureInit(); return sVoiceComments; }
    public static boolean isCommentPhotos() { ensureInit(); return sCommentPhotos; }
    public static boolean isCommentRepost() { ensureInit(); return sCommentRepost; }
    public static boolean isSelfRepost() { ensureInit(); return sSelfRepost; }
    public static boolean isTranslateComments() { ensureInit(); return sTranslateComments; }
    public static boolean isHashtagsUnlimited() { ensureInit(); return sHashtagsUnlimited; }
    public static boolean isBlockPushNag() { ensureInit(); return sBlockPushNag; }

    public static boolean isNavCapsule() { ensureInit(); return sNavCapsule; }
    public static boolean isNavGlass() { ensureInit(); return sNavGlass; }
    public static boolean isLiveGlass() { ensureInit(); return sLiveGlass && !sWeakPhone; }
    public static boolean isTotalGlass() { ensureInit(); return sTotalGlass; }
    public static int getGlassAlpha() { ensureInit(); return sGlassAlpha; }
    public static int getGlassRadiusDp() { ensureInit(); return sGlassRadius; }
    public static int getDockHeightDp() { ensureInit(); return sDockHeight; }
    public static boolean isDockTabHidden(int kind) {
        ensureInit();
        switch (kind) {
            case 1: return sDockHideFriends;
            case 2: return sDockHideCreate;
            case 3: return sDockHideInbox;
            case 5: return sDockHideOther;
            default: return false;
        }
    }
    public static boolean isDockLabels() { ensureInit(); return sDockLabels; }
    public static String getDockOrder() { ensureInit(); return sDockOrder; }
    public static String getDesignMode() { ensureInit(); return sDesignMode; }
    public static boolean isNavKeepDimmed() { ensureInit(); return sNavKeepDimmed; }
    public static boolean isStudioRowEnabled() { ensureInit(); return sStudioRow; }
    public static boolean isAccentEnabled() { ensureInit(); return sAccentEnabled; }
    public static boolean isSysBars() { ensureInit(); return sSysBars; }
    public static int getUiZoomPct() { ensureInit(); return sUiZoom; }
    public static float getUiZoomScale() { ensureInit(); return sUiZoom / 100f; }
    public static boolean isHapticsEnabled() { ensureInit(); return sHapticEngine && !sWeakPhone; }
    public static int getCustomAccentRgb() { ensureInit(); return sCustomAccentRgb; }
    public static int getCustomSurfaceRgb() { ensureInit(); return sCustomSurfaceRgb; }
    public static int getCustomSeekRgb() { ensureInit(); return sCustomSeekRgb; }
    public static int getCustomTextAccentRgb() { ensureInit(); return sCustomTextAccentRgb; }
    public static String getHiddenViewsJson() { ensureInit(); return sHiddenViewsJson; }
    public static boolean isWeakPhoneMode() { ensureInit(); return sWeakPhone; }
    public static boolean isGoogleAuthFallback() { ensureInit(); return sGoogleAuthFallback; }
    public static boolean isRegionEnabled() { ensureInit(); return sRegionEnabled; }
    public static String getRegionIso() { ensureInit(); return sRegionIso; }
    public static String getRegionOperator() { ensureInit(); return sRegionOperator; }
    public static String getRegionCarrier() { ensureInit(); return sRegionCarrier; }
    public static String getThemePreset() { ensureInit(); return sThemePreset; }
    public static String getThemeMode() { ensureInit(); return sThemeMode; }
    public static boolean isBadgesEnabled() { ensureInit(); return sBadgesEnabled; }
    public static String getProfNickFont() { ensureInit(); return sProfNickFont; }
    public static String getProfNickColor() { ensureInit(); return sProfNickColor; }
    public static String getProfFrame() { ensureInit(); return sProfFrame; }
    public static String getProfFrameColor() { ensureInit(); return sProfFrameColor; }
    public static String getProfVibe() { ensureInit(); return sProfVibe; }

    public static String getCurUid() { ensureInit(); return sCurUid; }
    public static String getCurSecUid() { ensureInit(); return sCurSecUid; }
    public static String getCurHandle() { ensureInit(); return sCurHandle; }
    public static String getCurNick() { ensureInit(); return sCurNick; }
    public static String getCurAvatar() { ensureInit(); return sCurAvatar; }

    public static void addHiddenViewRule(String key, String label) {
        if (key == null || key.trim().isEmpty()) return;
        ensureInit();
        try {
            JSONArray arr = new JSONArray(sHiddenViewsJson);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && key.equals(o.optString("k"))) return;
            }
            JSONObject item = new JSONObject();
            item.put("k", key);
            item.put("l", label == null ? key : label);
            arr.put(item);
            setString(KEY_HIDDEN_VIEWS, arr.toString());
        } catch (Throwable ignored) {
            setString(KEY_HIDDEN_VIEWS, "[]");
        }
    }

    public static void removeHiddenViewRule(String key) {
        ensureInit();
        try {
            JSONArray arr = new JSONArray(sHiddenViewsJson);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !key.equals(o.optString("k"))) out.put(o);
            }
            setString(KEY_HIDDEN_VIEWS, out.toString());
        } catch (Throwable ignored) {
        }
    }

    public static String exportSettingsJson() {
        ensureInit();
        JSONObject root = new JSONObject();
        try {
            root.put("format", "hertok-v4");
            JSONObject data = new JSONObject();
            data.put(KEY_AD_BLOCK, sAdBlock);
            data.put(KEY_HIDE_LIVE, sHideLive);
            data.put(KEY_HIDE_PHOTOS, sHidePhotos);
            data.put(KEY_HIDE_STORIES, sHideStories);
            data.put(KEY_HIDE_REPOSTS, sHideReposts);
            data.put(KEY_MAX_AGE_HOURS, sMaxAgeHours);
            data.put(KEY_BLACKLIST, sBlacklistRaw);
            data.put(KEY_MIN_DURATION_SEC, sMinDurationSec);
            data.put(KEY_MAX_DURATION_SEC, sMaxDurationSec);
            data.put(KEY_MIN_LIKES, sMinLikes);
            data.put(KEY_ANTI_REPEAT, sAntiRepeat);
            data.put(KEY_WATCH_HISTORY, sWatchHistory);
            data.put(KEY_SHOW_DATES, sShowDates);
            data.put(KEY_ZEN_FEED, sZenFeed);
            data.put(KEY_HIDE_DIGG, sHideDigg);
            data.put(KEY_HIDE_COMMENT_BTN, sHideCommentBtn);
            data.put(KEY_HIDE_FAV_BTN, sHideFavBtn);
            data.put(KEY_HIDE_SHARE_BTN, sHideShareBtn);
            data.put(KEY_CARD_CORNERS, sCardCorners);
            data.put(KEY_WATERMARK_FREE, sWatermarkFree);
            data.put(KEY_UNLOCK_DOWNLOADS, sUnlockDownloads);
            data.put(KEY_REMOVE_PHOTO_WM, sRemovePhotoWm);
            data.put(KEY_REMOVE_COMMENT_WM, sRemoveCommentWm);
            data.put(KEY_UNLOCK_MUSIC, sUnlockMusic);
            data.put(KEY_CLEAN_LINKS, sCleanLinks);
            data.put(KEY_LOCK_HIGH_HZ, sLockHighHz);
            data.put(KEY_AUTO_SCROLL, sAutoScroll);
            data.put(KEY_SPEED_LOCK, sSpeedLock);
            data.put(KEY_DEFAULT_SPEED, (double) sDefaultSpeed);
            data.put(KEY_HOLD_SPEED, (double) sHoldSpeed);
            data.put(KEY_WAVY_SEEK, sWavySeek);
            data.put(KEY_ALWAYS_SEEKBAR, sAlwaysSeekbar);
            data.put(KEY_EDGE_SWIPES, sEdgeSwipes);
            data.put(KEY_AMBIENT_GLOW, sAmbientGlow);
            data.put(KEY_DISABLE_HDR, sDisableHdr);
            data.put(KEY_BURN_EYE, sBurnEye);
            data.put(KEY_BURN_EYE_LEVEL, sBurnEyeLevel);
            data.put(KEY_SPONSOR_SKIP, sSponsorSkip);
            data.put(KEY_SPONSOR_TOAST, sSponsorToast);
            data.put(KEY_SKIP_INTRO_SEC, sSkipIntroSec);
            data.put(KEY_FLOATING_TOOL, sFloatingTool);
            data.put(KEY_COMMENT_COPY, sCommentCopy);
            data.put(KEY_SAVE_STICKERS, sSaveStickers);
            data.put(KEY_GHOST_READ, sGhostRead);
            data.put(KEY_GHOST_TYPING, sGhostTyping);
            data.put(KEY_GHOST_PROFILE, sGhostProfile);
            data.put(KEY_GHOST_STORY, sGhostStory);
            data.put(KEY_KEEP_RECALLED, sKeepRecalled);
            data.put(KEY_STREAKS_MONITOR, sStreaksMonitor);
            data.put(KEY_STREAK_AUTO_EXTEND, sStreakAutoExtend);
            data.put(KEY_STREAK_REMIND, sStreakRemind);
            data.put(KEY_STREAK_MSG, sStreakMsg);
            data.put(KEY_NEW_PROFILE, sNewProfile);
            data.put(KEY_PROFILE_BANNER, sProfileBanner);
            data.put(KEY_VOICE_COMMENTS, sVoiceComments);
            data.put(KEY_COMMENT_PHOTOS, sCommentPhotos);
            data.put(KEY_COMMENT_REPOST, sCommentRepost);
            data.put(KEY_SELF_REPOST, sSelfRepost);
            data.put(KEY_TRANSLATE_COMMENTS, sTranslateComments);
            data.put(KEY_HASHTAGS_UNLIMITED, sHashtagsUnlimited);
            data.put(KEY_BLOCK_PUSH_NAG, sBlockPushNag);
            data.put(KEY_NAV_CAPSULE, sNavCapsule);
            data.put(KEY_NAV_GLASS, sNavGlass);
            data.put(KEY_LIVE_GLASS, sLiveGlass);
            data.put(KEY_TOTAL_GLASS, sTotalGlass);
            data.put(KEY_GLASS_ALPHA, sGlassAlpha);
            data.put(KEY_GLASS_RADIUS, sGlassRadius);
            data.put(KEY_DOCK_HEIGHT, sDockHeight);
            data.put(KEY_DOCK_HIDE_FRIENDS, sDockHideFriends);
            data.put(KEY_DOCK_HIDE_CREATE, sDockHideCreate);
            data.put(KEY_DOCK_HIDE_INBOX, sDockHideInbox);
            data.put(KEY_DOCK_HIDE_OTHER, sDockHideOther);
            data.put(KEY_DOCK_LABELS, sDockLabels);
            data.put(KEY_DOCK_ORDER, sDockOrder);
            data.put(KEY_DESIGN_MODE, sDesignMode);
            data.put(KEY_NAV_KEEP_DIMMED, sNavKeepDimmed);
            data.put(KEY_STUDIO_ROW, sStudioRow);
            data.put(KEY_ACCENT_ENABLED, sAccentEnabled);
            data.put(KEY_SYS_BARS, sSysBars);
            data.put(KEY_UI_ZOOM, sUiZoom);
            data.put(KEY_HAPTIC_ENGINE, sHapticEngine);
            data.put(KEY_CUSTOM_ACCENT_RGB, sCustomAccentRgb);
            data.put(KEY_CUSTOM_SURFACE_RGB, sCustomSurfaceRgb);
            data.put(KEY_CUSTOM_SEEK_RGB, sCustomSeekRgb);
            data.put(KEY_CUSTOM_TEXT_ACCENT_RGB, sCustomTextAccentRgb);
            data.put(KEY_HIDDEN_VIEWS, sHiddenViewsJson);
            data.put(KEY_WEAK_PHONE, sWeakPhone);
            data.put(KEY_GOOGLE_AUTH_FALLBACK, sGoogleAuthFallback);
            data.put(KEY_THEME_PRESET, sThemePreset);
            data.put(KEY_THEME_MODE, sThemeMode);
            data.put(KEY_REGION_ENABLED, sRegionEnabled);
            data.put(KEY_REGION_ISO, sRegionIso);
            data.put(KEY_REGION_OPERATOR, sRegionOperator);
            data.put(KEY_REGION_CARRIER, sRegionCarrier);
            data.put(KEY_BADGES_ENABLED, sBadgesEnabled);
            data.put(KEY_PROF_NICK_FONT, sProfNickFont);
            data.put(KEY_PROF_NICK_COLOR, sProfNickColor);
            data.put(KEY_PROF_FRAME, sProfFrame);
            data.put(KEY_PROF_FRAME_COLOR, sProfFrameColor);
            data.put(KEY_PROF_VIBE, sProfVibe);
            root.put("settings", data);
            return root.toString(2);
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static int importSettingsJson(String raw) throws Exception {
        ensureInit();
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Empty JSON");
        }
        JSONObject root = new JSONObject(raw);
        JSONObject src = root.optJSONObject("settings");
        if (src == null) src = root;
        if (sPrefs == null) {
            throw new IllegalStateException("Preferences not initialized");
        }
        SharedPreferences.Editor ed = sPrefs.edit();
        int applied = 0;
        Iterator<String> keys = src.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            Object v = src.opt(k);
            if (v == null || v == JSONObject.NULL || "format".equals(k)) continue;
            if (v instanceof Boolean) {
                ed.putBoolean(k, (Boolean) v);
                applied++;
            } else if (KEY_DEFAULT_SPEED.equals(k) || KEY_HOLD_SPEED.equals(k)) {
                if (v instanceof Number) {
                    float f = Math.max(0.5f, Math.min(4.0f, ((Number) v).floatValue()));
                    ed.putFloat(k, f);
                    applied++;
                }
            } else if (v instanceof Number) {
                ed.putInt(k, ((Number) v).intValue());
                applied++;
            } else if (v instanceof String) {
                ed.putString(k, (String) v);
                applied++;
            }
        }
        ed.commit();
        reloadCache();
        sPendingRestart = true;
        notifyListeners();
        return applied;
    }

    public static void updateCurrentUser(String uid, String handle, String nick) {
        updateCurrentUser(uid, null, handle, nick, null);
    }

    public static void updateCurrentUser(String uid, String secUid, String handle, String nick, String avatarUrl) {
        ensureInit();
        if (sPrefs == null) return;
        SharedPreferences.Editor ed = sPrefs.edit();
        boolean changed = false;
        if (uid != null && !uid.isEmpty() && !uid.equals(sCurUid)) {
            sCurUid = uid;
            ed.putString(KEY_CUR_UID, uid);
            changed = true;
        }
        if (secUid != null && !secUid.isEmpty() && !secUid.equals(sCurSecUid)) {
            sCurSecUid = secUid;
            ed.putString(KEY_CUR_SEC_UID, secUid);
            changed = true;
        }
        if (handle != null && !handle.isEmpty() && !handle.equals(sCurHandle)) {
            sCurHandle = handle;
            ed.putString(KEY_CUR_HANDLE, handle);
            changed = true;
        }
        if (nick != null && !nick.isEmpty() && !nick.equals(sCurNick)) {
            sCurNick = nick;
            ed.putString(KEY_CUR_NICK, nick);
            changed = true;
        }
        if (avatarUrl != null && !avatarUrl.isEmpty() && !avatarUrl.equals(sCurAvatar)) {
            sCurAvatar = avatarUrl;
            ed.putString(KEY_CUR_AVATAR, avatarUrl);
            changed = true;
        }
        if (changed) {
            ed.apply();
            notifyListeners();
        }
    }
}
