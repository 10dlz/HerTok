/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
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
    public static final String KEY_MUTE_ON_LAUNCH = "play_mute_on_launch";

    // Comments, Privacy & Streaks
    public static final String KEY_COMMENT_COPY = "cmt_copy_enabled";
    public static final String KEY_SAVE_STICKERS = "cmt_save_stickers";
    public static final String KEY_GHOST_READ = "ghost_hide_read";
    public static final String KEY_GHOST_TYPING = "ghost_hide_typing";
    public static final String KEY_GHOST_PROFILE = "ghost_hide_profile";
    public static final String KEY_GHOST_STORY = "ghost_hide_story";
    public static final String KEY_KEEP_RECALLED = "ghost_keep_recalled";
    public static final String KEY_RECALLED_STYLE = "ghost_recalled_style";
    public static final String KEY_RECALLED_SHOW_TIME = "ghost_recalled_time";
    public static final String KEY_TOP_BAR_STYLE = "top_bar_style";
    public static final String KEY_TOP_HIDE_SHOP = "top_hide_shop";
    public static final String KEY_TOP_HIDE_EXPLORE = "top_hide_explore";
    public static final String KEY_TOP_HIDE_FOLLOWING = "top_hide_following";
    public static final String KEY_TOP_HIDE_FRIENDS = "top_hide_friends";
    public static final String KEY_TOP_HIDE_STEM = "top_hide_stem";
    public static final String KEY_TOP_HIDE_LIVE_BTN = "top_hide_live_btn";
    public static final String KEY_TOP_HIDE_SEARCH_BTN = "top_hide_search_btn";
    public static final String KEY_TOP_SHOW_DM_BTN = "top_show_dm_btn";
    public static final String KEY_SPONSOR_ACTION = "play_sponsor_action";
    public static final String KEY_SPONSOR_CLOUD = "play_sponsor_cloud";
    public static final String KEY_SPONSOR_BLOCKED_SOUNDS = "play_sponsor_blocked_sounds";
    public static final String KEY_BG_AUDIO = "play_bg_audio";
    public static final String KEY_PROF_ANTHEM_JSON = "prof_anthem_json";
    public static final String KEY_SHOW_ACCOUNT_AGE = "prof_show_account_age";
    public static final String KEY_PROFILE_HISTORY_BTN = "prof_history_btn";
    public static final String KEY_PROFILE_ANTHEM_BAR = "prof_anthem_bar";
    public static final String KEY_STREAKS_MONITOR = "streaks_monitor";
    public static final String KEY_STREAK_AUTO_EXTEND = "streaks_auto_extend";
    public static final String KEY_STREAK_REMIND = "streaks_remind";
    public static final String KEY_STREAK_MSG = "streaks_auto_msg";
    public static final String KEY_STREAK_3DAY_TARGETS = "streaks_3day_json";
    public static final String KEY_STREAK_USE_STICKER = "streaks_use_sticker";
    public static final String KEY_STREAK_STICKER_JSON = "streaks_sticker_json";
    public static final String KEY_STREAK_SCHED_ENABLED = "streaks_sched_enabled";
    public static final String KEY_STREAK_SCHED_HOUR = "streaks_sched_hour";
    public static final String KEY_STREAK_SCHED_MINUTE = "streaks_sched_minute";
    public static final String KEY_STREAK_SCHED_MODE = "streaks_sched_mode";
    public static final String KEY_STREAK_EXPIRY_HOURS = "streaks_expiry_hours";
    public static final String KEY_STREAK_SCHED_DAYS = "streaks_sched_days";
    public static final String KEY_STREAK_SCHED_JITTER = "streaks_sched_jitter";
    public static final String KEY_STREAK_SCHED_NOTIFY = "streaks_sched_notify";
    public static final String KEY_STREAK_LAST_RUN_SUMMARY = "streaks_last_run_summary";
    public static final String KEY_STREAK_LAST_RUN_YMD = "streaks_last_run_ymd";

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
    public static final String KEY_GLASS_TAB_HOME = "glass_tab_home";
    public static final String KEY_GLASS_TAB_FRIENDS = "glass_tab_friends";
    public static final String KEY_GLASS_TAB_INBOX = "glass_tab_inbox";
    public static final String KEY_GLASS_TAB_PROFILE = "glass_tab_profile";
    public static final String KEY_GLASS_SHEETS = "glass_sheets";
    public static final String KEY_GLASS_ACTIVE_DROPLET = "glass_active_droplet";
    public static final String KEY_GLASS_FEED_ORBS = "glass_feed_orbs";
    public static final String KEY_GLASS_RAINBOW = "glass_rainbow_pct";
    public static final String KEY_GLASS_REFRACTION = "glass_refraction_pct";
    public static final String KEY_GLASS_BLUR = "glass_blur_dp";
    public static final String KEY_GLASS_ALPHA = "ui_glass_alpha";
    public static final String KEY_GLASS_RADIUS = "ui_glass_radius";
    public static final String KEY_DOCK_HEIGHT = "ui_dock_height";
    public static final String KEY_DOCK_HIDE_FRIENDS = "dock_hide_friends";
    public static final String KEY_DOCK_HIDE_CREATE = "dock_hide_create";
    public static final String KEY_DOCK_HIDE_INBOX = "dock_hide_inbox";
    public static final String KEY_DOCK_HIDE_OTHER = "dock_hide_other";
    public static final String KEY_DOCK_DM_TAB = "dock_dm_tab";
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
    public static final String KEY_TONAL_CONTRAST = "ui_tonal_contrast";
    public static final String KEY_PRESET_SLOTS = "studio_preset_slots";
    public static final String KEY_UI_STYLE = "ui_style";
    public static final String KEY_BENTO_PALETTE = "ui_bento_palette";
    public static final String KEY_LOADING_STYLE = "ui_loading_style";

    // v2.2.0 Smart Player, Zones, Limiter, Wellbeing & Smart Downloads
    public static final String KEY_TOUCH_ZONES = "play_touch_zones";
    public static final String KEY_DTAP_SEEK_SEC = "play_dtap_seek_sec";
    public static final String KEY_EDGE_SAFE_ZONE = "play_safe_edges";
    public static final String KEY_AUDIO_LIMITER = "play_audio_limiter";
    public static final String KEY_AUDIO_LIMIT_PCT = "play_audio_limit_pct";
    public static final String KEY_AUDIO_FADE_IN = "play_audio_fade_in";
    public static final String KEY_BREAK_REMINDER_MIN = "wb_break_min";
    public static final String KEY_DL_SUBFOLDERS = "dl_smart_subfolders";
    public static final String KEY_DL_TO_DOWNLOADS = "dl_in_downloads";
    public static final String KEY_DL_NAME_TEMPLATE = "dl_name_tpl";
    public static final String KEY_DL_COPY_META = "dl_copy_meta";
    public static final String KEY_DL_CHOOSER = "dl_show_chooser";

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
    public static final String KEY_AVATAR_SHAPE = "prof_avatar_shape";
    public static final String KEY_DOCK_ICON_SIZE = "ui_dock_icon_size";
    public static final String KEY_PREFER_MAX_QUALITY = "play_prefer_max_quality";
    public static final String KEY_CUR_UID = "cur_uid";
    public static final String KEY_CUR_SEC_UID = "cur_sec_uid";
    public static final String KEY_CUR_HANDLE = "cur_handle";
    public static final String KEY_CUR_NICK = "cur_nick";
    public static final String KEY_CUR_AVATAR = "cur_avatar";

    // Interactive Physics Her-Cats Overlay
    public static final String KEY_CATS_UNLOCKED = "easter_cats_unlocked";
    public static final String KEY_CATS_ENABLED = "easter_cats_enabled";
    public static final String KEY_CATS_ZERO_G = "easter_cats_zero_g";
    public static final String KEY_CATS_COUNT = "easter_cats_count";
    public static final String KEY_CATS_SIZE = "easter_cats_size";
    public static final String KEY_CATS_SHAKE = "easter_cats_shake";

    public static final String RTDB_BASE = "https://api.herstore.fun/api/hertok";
    public static final String LEGACY_RTDB_BASE = "https://hermax-app-default-rtdb.europe-west1.firebasedatabase.app/hertok";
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

    // Компактный перечень поддерживаемых стран и кодов операторов (MCC+MNC)
    private static final String CARRIER_CATALOG =
            "nl:20408:KPN|us:310410:AT&T|gb:23430:EE|de:26201:Telekom|"
            + "ru:25001:MTS|by:25701:A1|kz:40101:Beeline|ua:25503:Kyivstar|"
            + "uz:43404:Beeline|ge:28201:Magti|am:28301:Team|az:40001:Azercell|"
            + "md:25901:Orange|kg:43701:Beeline|tj:43601:Tcell|tm:43801:TM-Cell|"
            + "fr:20801:Orange|es:21401:Movistar|it:22201:TIM|pl:26003:Orange|"
            + "tr:28601:Turkcell|se:24001:Telia|no:24201:Telenor|fi:24491:Elisa|"
            + "dk:23801:TDC|ch:22801:Swisscom|at:23201:A1|be:20601:Proximus|"
            + "cz:23001:T-Mobile|sk:23101:Orange|hu:21630:Telekom|ro:22601:Vodafone|"
            + "bg:28401:A1|gr:20201:Cosmote|pt:26801:Vodafone|rs:22003:Telekom|"
            + "lt:24601:Telia|lv:24701:LMT|ee:24801:Telia|ie:27201:Vodafone|"
            + "ca:302220:Telus|mx:33403:Telcel|br:72406:Vivo|ar:72234:Personal|"
            + "cl:73001:Entel|co:73201:Claro|au:50501:Telstra|nz:53001:One NZ|"
            + "jp:44010:Docomo|kr:45005:SKT|cn:46000:CMCC|tw:46692:Chunghwa|"
            + "hk:45400:CSL|sg:52501:Singtel|my:50212:Maxis|th:52001:AIS|"
            + "vn:45201:Viettel|id:51010:Telkomsel|ph:51502:Globe|in:40410:Airtel|"
            + "ae:42402:Etisalat|sa:42001:STC|il:42501:Partner|eg:60201:Orange|"
            + "za:65510:Vodacom";

    public static final List<RegionPreset> REGION_PRESETS;
    static {
        List<RegionPreset> presets = new ArrayList<>();
        for (String entry : CARRIER_CATALOG.split("\\|")) {
            String[] parts = entry.split(":");
            if (parts.length == 3) {
                String iso = parts[0];
                String englishName = new Locale("", iso.toUpperCase(Locale.ROOT)).getDisplayCountry(Locale.ENGLISH);
                presets.add(new RegionPreset(iso, parts[1], parts[2], englishName));
            }
        }
        REGION_PRESETS = Collections.unmodifiableList(presets);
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
    private static volatile boolean sEdgeSwipes = false;
    private static volatile boolean sAmbientGlow = true;
    private static volatile boolean sDisableHdr = true;
    private static volatile boolean sBurnEye = false;
    private static volatile int sBurnEyeLevel = 30;
    private static volatile boolean sSponsorSkip = true;
    private static volatile boolean sSponsorToast = true;
    private static volatile int sSkipIntroSec = 0;
    private static volatile boolean sFloatingTool = false;
    private static volatile boolean sMuteOnLaunch = false;

    private static volatile boolean sCommentCopy = false;
    private static volatile boolean sSaveStickers = true;
    private static volatile boolean sGhostRead = false;
    private static volatile boolean sGhostTyping = false;
    private static volatile boolean sGhostProfile = false;
    private static volatile boolean sGhostStory = false;
    private static volatile boolean sKeepRecalled = true;
    private static volatile String sRecalledStyle = "gray_trash";
    private static volatile boolean sRecalledShowTime = true;
    private static volatile String sTopBarStyle = "default";
    private static volatile boolean sTopHideShop = false;
    private static volatile boolean sTopHideExplore = false;
    private static volatile boolean sTopHideFollowing = false;
    private static volatile boolean sTopHideFriends = false;
    private static volatile boolean sTopHideStem = false;
    private static volatile boolean sTopHideLiveBtn = false;
    private static volatile boolean sTopHideSearchBtn = false;
    private static volatile boolean sTopShowDmBtn = false;
    private static volatile String sSponsorAction = "skip";
    private static volatile boolean sSponsorCloud = true;
    private static volatile String sSponsorBlockedSounds = "[]";
    private static volatile boolean sBgAudio = false;
    private static volatile String sProfAnthemJson = "";
    private static volatile boolean sShowAccountAge = true;
    private static volatile boolean sProfileHistoryBtn = true;
    private static volatile boolean sProfileAnthemBar = true;
    private static volatile boolean sStreaksMonitor = true;
    private static volatile boolean sStreakAutoExtend = false;
    private static volatile boolean sStreakRemind = true;
    private static volatile String sStreakMsg = "+";
    private static volatile String sStreak3DayTargets = "[]";
    private static volatile boolean sStreakUseSticker = true;
    private static volatile String sStreakStickerJson = "";
    private static volatile boolean sStreakSchedEnabled = false;
    private static volatile int sStreakSchedHour = 21;
    private static volatile int sStreakSchedMinute = 0;
    private static volatile String sStreakSchedMode = "both";
    private static volatile int sStreakExpiryHours = 6;
    private static volatile int sStreakSchedDays = 127; // bit 0 = Mon .. bit 6 = Sun
    private static volatile boolean sStreakSchedJitter = true;
    private static volatile boolean sStreakSchedNotify = true;
    private static volatile String sStreakLastRunSummary = "";
    private static volatile String sStreakLastRunYmd = "";

    private static volatile boolean sNewProfile = true;
    private static volatile boolean sProfileBanner = false;
    private static volatile boolean sVoiceComments = true;
    private static volatile boolean sCommentPhotos = true;
    private static volatile boolean sCommentRepost = true;
    private static volatile boolean sSelfRepost = false;
    private static volatile boolean sTranslateComments = true;
    private static volatile boolean sHashtagsUnlimited = true;
    private static volatile boolean sBlockPushNag = true;

    private static volatile boolean sNavCapsule = false;
    private static volatile boolean sNavGlass = false;
    private static volatile boolean sLiveGlass = false;
    private static volatile boolean sTotalGlass = false;
    private static volatile boolean sGlassTabHome = false;
    private static volatile boolean sGlassTabFriends = false;
    private static volatile boolean sGlassTabInbox = false;
    private static volatile boolean sGlassTabProfile = false;
    private static volatile boolean sGlassSheets = false;
    private static volatile boolean sGlassActiveDroplet = false;
    private static volatile boolean sGlassFeedOrbs = false;
    private static volatile int sGlassRainbowPct = 55;
    private static volatile int sGlassRefractionPct = 75;
    private static volatile int sGlassBlurDp = 4;
    private static volatile String sAppIconVariant = "classic";
    private static volatile String sActiveStylePack = "";
    private static volatile String sPluginCatalogUrl = "";
    private static volatile boolean sSafeLoginMode = true;
    private static volatile int sGlassAlpha = 68;
    private static volatile int sGlassRadius = 22;
    private static volatile int sDockHeight = 56;
    private static volatile boolean sDockHideFriends = false;
    private static volatile boolean sDockHideCreate = false;
    private static volatile boolean sDockHideInbox = false;
    private static volatile boolean sDockHideOther = false;
    private static volatile boolean sDockDmTab = true;
    private static volatile boolean sDockLabels = true;
    private static volatile String sDockOrder = "home,friends,create,inbox,profile";
    private static volatile String sDesignMode = "minimal";
    private static volatile int sDockIconSize = 23;
    private static volatile boolean sPreferMaxQuality = true;
    private static volatile String sAvatarShape = "circle";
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
    private static volatile String sTonalContrast = "standard";
    private static volatile String sPresetSlotsJson = "{}";
    private static volatile String sUiStyle = "material_you";
    private static volatile String sBentoPalette = "mint";
    private static volatile String sLoadingStyle = "m3_expressive";
    private static volatile boolean sTouchZones = false;
    private static volatile int sDtapSeekSec = 10;
    private static volatile boolean sEdgeSafeZone = true;
    private static volatile boolean sAudioLimiter = false;
    private static volatile int sAudioLimitPct = 65;
    private static volatile boolean sAudioFadeIn = false;
    private static volatile int sBreakReminderMin = 0;
    private static volatile boolean sDlSubfolders = true;
    private static volatile boolean sDlToDownloads = false;
    private static volatile String sDlNameTemplate = "author_id";
    private static volatile boolean sDlCopyMeta = false;
    private static volatile boolean sDlChooser = true;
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

    private static volatile boolean sCatsUnlocked = true;
    private static volatile boolean sCatsEnabled = false;
    private static volatile boolean sCatsZeroG = false;
    private static volatile int sCatsCount = 3;
    private static volatile int sCatsSize = 1;
    private static volatile boolean sCatsShake = true;

    private HerTokConfig() {}

    private static volatile Method sCurrentAppMethod;
    private static volatile long sLastEnsureTryMs = 0L;

    public static void ensureInit() {
        if (sPrefs != null) return;
        long now = android.os.SystemClock.uptimeMillis();
        if (now - sLastEnsureTryMs < 120L) return;
        sLastEnsureTryMs = now;
        try {
            Method m = sCurrentAppMethod;
            if (m == null) {
                Class<?> at = Class.forName("android.app.ActivityThread");
                m = at.getMethod("currentApplication");
                sCurrentAppMethod = m;
            }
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
        sEdgeSwipes = p.getBoolean(KEY_EDGE_SWIPES, false);
        sAmbientGlow = p.getBoolean(KEY_AMBIENT_GLOW, true);
        sDisableHdr = p.getBoolean(KEY_DISABLE_HDR, true);
        sBurnEye = p.getBoolean(KEY_BURN_EYE, false);
        sBurnEyeLevel = p.getInt(KEY_BURN_EYE_LEVEL, 30);
        sSponsorSkip = p.getBoolean(KEY_SPONSOR_SKIP, true);
        sSponsorToast = p.getBoolean(KEY_SPONSOR_TOAST, true);
        sSkipIntroSec = p.getInt(KEY_SKIP_INTRO_SEC, 0);
        sFloatingTool = p.getBoolean(KEY_FLOATING_TOOL, false);
        sMuteOnLaunch = p.getBoolean(KEY_MUTE_ON_LAUNCH, false);

        sCommentCopy = p.getBoolean(KEY_COMMENT_COPY, false);
        sSaveStickers = p.getBoolean(KEY_SAVE_STICKERS, true);
        sGhostRead = p.getBoolean(KEY_GHOST_READ, false);
        sGhostTyping = p.getBoolean(KEY_GHOST_TYPING, false);
        sGhostProfile = p.getBoolean(KEY_GHOST_PROFILE, false);
        sGhostStory = p.getBoolean(KEY_GHOST_STORY, false);
        sKeepRecalled = p.getBoolean(KEY_KEEP_RECALLED, true);
        sRecalledStyle = nonNull(p.getString(KEY_RECALLED_STYLE, "gray_trash"));
        if (sRecalledStyle.isEmpty()) sRecalledStyle = "gray_trash";
        sRecalledShowTime = p.getBoolean(KEY_RECALLED_SHOW_TIME, true);
        sTopBarStyle = nonNull(p.getString(KEY_TOP_BAR_STYLE, "default"));
        if (sTopBarStyle.isEmpty()) sTopBarStyle = "default";
        sTopHideShop = p.getBoolean(KEY_TOP_HIDE_SHOP, false);
        sTopHideExplore = p.getBoolean(KEY_TOP_HIDE_EXPLORE, false);
        sTopHideFollowing = p.getBoolean(KEY_TOP_HIDE_FOLLOWING, false);
        sTopHideFriends = p.getBoolean(KEY_TOP_HIDE_FRIENDS, false);
        sTopHideStem = p.getBoolean(KEY_TOP_HIDE_STEM, false);
        sTopHideLiveBtn = p.getBoolean(KEY_TOP_HIDE_LIVE_BTN, false);
        sTopHideSearchBtn = p.getBoolean(KEY_TOP_HIDE_SEARCH_BTN, false);
        sTopShowDmBtn = p.getBoolean(KEY_TOP_SHOW_DM_BTN, false);
        sSponsorAction = nonNull(p.getString(KEY_SPONSOR_ACTION, "skip"));
        if (sSponsorAction.isEmpty()) sSponsorAction = "skip";
        sSponsorCloud = p.getBoolean(KEY_SPONSOR_CLOUD, true);
        sSponsorBlockedSounds = nonNull(p.getString(KEY_SPONSOR_BLOCKED_SOUNDS, "[]"));
        if (sSponsorBlockedSounds.isEmpty()) sSponsorBlockedSounds = "[]";
        sBgAudio = p.getBoolean(KEY_BG_AUDIO, false);
        sProfAnthemJson = nonNull(p.getString(KEY_PROF_ANTHEM_JSON, ""));
        sShowAccountAge = p.getBoolean(KEY_SHOW_ACCOUNT_AGE, true);
        sProfileHistoryBtn = p.getBoolean(KEY_PROFILE_HISTORY_BTN, true);
        sProfileAnthemBar = p.getBoolean(KEY_PROFILE_ANTHEM_BAR, true);
        sStreaksMonitor = p.getBoolean(KEY_STREAKS_MONITOR, true);
        sStreakAutoExtend = p.getBoolean(KEY_STREAK_AUTO_EXTEND, false);
        sStreakRemind = p.getBoolean(KEY_STREAK_REMIND, true);
        sStreakMsg = p.getString(KEY_STREAK_MSG, "+");
        if (sStreakMsg == null || sStreakMsg.trim().isEmpty() || containsSurrogate(sStreakMsg)) {
            sStreakMsg = "+";
        }
        sStreak3DayTargets = nonNull(p.getString(KEY_STREAK_3DAY_TARGETS, "[]"));
        if (sStreak3DayTargets.isEmpty()) sStreak3DayTargets = "[]";
        sStreakUseSticker = p.getBoolean(KEY_STREAK_USE_STICKER, true);
        sStreakStickerJson = nonNull(p.getString(KEY_STREAK_STICKER_JSON, ""));
        sStreakSchedEnabled = p.getBoolean(KEY_STREAK_SCHED_ENABLED, false);
        sStreakSchedHour = Math.max(0, Math.min(23, p.getInt(KEY_STREAK_SCHED_HOUR, 21)));
        sStreakSchedMinute = Math.max(0, Math.min(59, p.getInt(KEY_STREAK_SCHED_MINUTE, 0)));
        sStreakSchedMode = nonNull(p.getString(KEY_STREAK_SCHED_MODE, "both"));
        if (sStreakSchedMode.isEmpty()) sStreakSchedMode = "both";
        sStreakExpiryHours = Math.max(2, Math.min(12, p.getInt(KEY_STREAK_EXPIRY_HOURS, 6)));
        int daysVal = p.getInt(KEY_STREAK_SCHED_DAYS, 127) & 127;
        sStreakSchedDays = daysVal == 0 ? 127 : daysVal;
        sStreakSchedJitter = p.getBoolean(KEY_STREAK_SCHED_JITTER, true);
        sStreakSchedNotify = p.getBoolean(KEY_STREAK_SCHED_NOTIFY, true);
        sStreakLastRunSummary = nonNull(p.getString(KEY_STREAK_LAST_RUN_SUMMARY, ""));
        sStreakLastRunYmd = nonNull(p.getString(KEY_STREAK_LAST_RUN_YMD, ""));

        sNewProfile = p.getBoolean(KEY_NEW_PROFILE, true);
        sProfileBanner = p.getBoolean(KEY_PROFILE_BANNER, false);
        sVoiceComments = p.getBoolean(KEY_VOICE_COMMENTS, true);
        sCommentPhotos = p.getBoolean(KEY_COMMENT_PHOTOS, true);
        sCommentRepost = p.getBoolean(KEY_COMMENT_REPOST, true);
        sSelfRepost = p.getBoolean(KEY_SELF_REPOST, false);
        sTranslateComments = p.getBoolean(KEY_TRANSLATE_COMMENTS, true);
        sHashtagsUnlimited = p.getBoolean(KEY_HASHTAGS_UNLIMITED, true);
        sBlockPushNag = p.getBoolean(KEY_BLOCK_PUSH_NAG, true);

        sNavCapsule = p.getBoolean(KEY_NAV_CAPSULE, false);
        sNavGlass = p.getBoolean(KEY_NAV_GLASS, false);
        sLiveGlass = p.getBoolean(KEY_LIVE_GLASS, false);
        sTotalGlass = p.getBoolean(KEY_TOTAL_GLASS, false);
        sGlassTabHome = p.getBoolean(KEY_GLASS_TAB_HOME, false);
        sGlassTabFriends = p.getBoolean(KEY_GLASS_TAB_FRIENDS, false);
        sGlassTabInbox = p.getBoolean(KEY_GLASS_TAB_INBOX, false);
        sGlassTabProfile = p.getBoolean(KEY_GLASS_TAB_PROFILE, false);
        sGlassSheets = p.getBoolean(KEY_GLASS_SHEETS, false);
        sGlassActiveDroplet = p.getBoolean(KEY_GLASS_ACTIVE_DROPLET, false);
        sGlassFeedOrbs = p.getBoolean(KEY_GLASS_FEED_ORBS, false);
        sGlassRainbowPct = Math.max(0, Math.min(100, p.getInt(KEY_GLASS_RAINBOW, 55)));
        sGlassRefractionPct = Math.max(0, Math.min(100, p.getInt(KEY_GLASS_REFRACTION, 75)));
        sGlassBlurDp = Math.max(0, Math.min(24, p.getInt(KEY_GLASS_BLUR, 4)));
        sAppIconVariant = nonNull(p.getString(KEY_APP_ICON_VARIANT, "classic"));
        if (sAppIconVariant.isEmpty()) sAppIconVariant = "classic";
        sActiveStylePack = nonNull(p.getString(KEY_ACTIVE_STYLE_PACK, ""));
        sPluginCatalogUrl = nonNull(p.getString(KEY_PLUGIN_CATALOG_URL, ""));
        sSafeLoginMode = p.getBoolean(KEY_SAFE_LOGIN_MODE, true);
        sGlassAlpha = Math.max(20, Math.min(95, p.getInt(KEY_GLASS_ALPHA, 68)));
        sGlassRadius = Math.max(8, Math.min(34, p.getInt(KEY_GLASS_RADIUS, 22)));
        sDockHeight = Math.max(44, Math.min(72, p.getInt(KEY_DOCK_HEIGHT, 64)));
        sDockHideFriends = p.getBoolean(KEY_DOCK_HIDE_FRIENDS, false);
        sDockHideCreate = p.getBoolean(KEY_DOCK_HIDE_CREATE, false);
        sDockHideInbox = p.getBoolean(KEY_DOCK_HIDE_INBOX, false);
        sDockHideOther = p.getBoolean(KEY_DOCK_HIDE_OTHER, false);
        sDockDmTab = p.getBoolean(KEY_DOCK_DM_TAB, true);
        sDockLabels = p.getBoolean(KEY_DOCK_LABELS, true);
        sDockOrder = nonNull(p.getString(KEY_DOCK_ORDER, "home,friends,create,inbox,profile"));
        if (sDockOrder.isEmpty()) sDockOrder = "home,friends,create,inbox,profile";
        String dm = p.getString(KEY_DESIGN_MODE, sNavGlass ? "ios_glass" : "minimal");
        sDesignMode = (dm == null || dm.isEmpty()) ? "minimal" : ("glass".equals(dm) ? "ios_glass" : dm);
        sDockIconSize = Math.max(18, Math.min(28, p.getInt(KEY_DOCK_ICON_SIZE, 23)));
        sPreferMaxQuality = p.getBoolean(KEY_PREFER_MAX_QUALITY, true);
        sAvatarShape = nonNull(p.getString(KEY_AVATAR_SHAPE, "circle"));
        if (sAvatarShape.isEmpty()) sAvatarShape = "circle";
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
        sTonalContrast = nonNull(p.getString(KEY_TONAL_CONTRAST, "standard"));
        if (sTonalContrast.isEmpty()) sTonalContrast = "standard";
        sPresetSlotsJson = nonNull(p.getString(KEY_PRESET_SLOTS, "{}"));
        if (sPresetSlotsJson.isEmpty()) sPresetSlotsJson = "{}";
        sUiStyle = normalizeUiStyle(p.getString(KEY_UI_STYLE, ""));
        sBentoPalette = normalizeBentoPalette(p.getString(KEY_BENTO_PALETTE, "mint"));
        sLoadingStyle = normalizeLoadingStyle(p.getString(KEY_LOADING_STYLE, "m3_expressive"));
        sAppLang = normalizeAppLang(p.getString(KEY_APP_LANG, "auto"));

        sTouchZones = p.getBoolean(KEY_TOUCH_ZONES, false);
        sDtapSeekSec = Math.max(3, Math.min(30, p.getInt(KEY_DTAP_SEEK_SEC, 10)));
        sEdgeSafeZone = p.getBoolean(KEY_EDGE_SAFE_ZONE, true);
        sAudioLimiter = p.getBoolean(KEY_AUDIO_LIMITER, false);
        sAudioLimitPct = Math.max(25, Math.min(100, p.getInt(KEY_AUDIO_LIMIT_PCT, 65)));
        sAudioFadeIn = p.getBoolean(KEY_AUDIO_FADE_IN, false);
        sBreakReminderMin = Math.max(0, Math.min(180, p.getInt(KEY_BREAK_REMINDER_MIN, 0)));
        sDlSubfolders = p.getBoolean(KEY_DL_SUBFOLDERS, true);
        sDlToDownloads = p.getBoolean(KEY_DL_TO_DOWNLOADS, false);
        sDlNameTemplate = nonNull(p.getString(KEY_DL_NAME_TEMPLATE, "author_id"));
        if (sDlNameTemplate.isEmpty()) sDlNameTemplate = "author_id";
        sDlCopyMeta = p.getBoolean(KEY_DL_COPY_META, false);
        sDlChooser = p.getBoolean(KEY_DL_CHOOSER, true);
        if (!p.getBoolean("ui_v22_defaults_migrated", false)) {
            sEdgeSwipes = false;
            sFloatingTool = false;
            sTotalGlass = false;
            if ("violet".equals(sThemePreset) || sThemePreset == null || sThemePreset.isEmpty()) {
                sThemePreset = "herstore";
            }
            p.edit()
                    .putBoolean(KEY_EDGE_SWIPES, false)
                    .putBoolean(KEY_FLOATING_TOOL, false)
                    .putBoolean(KEY_TOTAL_GLASS, false)
                    .putString(KEY_THEME_PRESET, sThemePreset)
                    .putBoolean("ui_v22_defaults_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v223_herstore_migrated", false)) {
            if ("pixel".equals(sThemePreset) || sThemePreset == null || sThemePreset.isEmpty()) {
                sThemePreset = "herstore";
            }
            p.edit()
                    .putString(KEY_THEME_PRESET, sThemePreset)
                    .putBoolean("ui_v223_herstore_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v23_m3_migrated", false)) {
            if ("herstore".equals(sThemePreset) || "pixel".equals(sThemePreset)
                    || sThemePreset == null || sThemePreset.isEmpty()) {
                sThemePreset = "system";
            }
            if ("glass".equals(sDesignMode)) {
                sDesignMode = "ios_glass";
            }
            p.edit()
                    .putString(KEY_THEME_PRESET, sThemePreset)
                    .putString(KEY_DESIGN_MODE, sDesignMode)
                    .putBoolean("ui_v23_m3_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v231_perf_migrated", false)) {
            // Keep hardware SurfaceView video decoding active by default for zero frame drops
            sLiveGlass = false;
            p.edit()
                    .putBoolean(KEY_LIVE_GLASS, false)
                    .putBoolean("ui_v231_perf_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v242_touch_zones_migrated", false)) {
            p.edit()
                    .putBoolean("ui_v242_touch_zones_migrated", true)
                    .apply();
        }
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

        sCatsUnlocked = p.getBoolean(KEY_CATS_UNLOCKED, true);
        sCatsEnabled = p.getBoolean(KEY_CATS_ENABLED, false);
        sCatsZeroG = p.getBoolean(KEY_CATS_ZERO_G, false);
        sCatsCount = Math.max(1, Math.min(8, p.getInt(KEY_CATS_COUNT, 3)));
        sCatsSize = Math.max(0, Math.min(2, p.getInt(KEY_CATS_SIZE, 1)));
        sCatsShake = p.getBoolean(KEY_CATS_SHAKE, true);

        if (!p.getBoolean("ui_v246_clean_defaults", false)) {
            sCommentCopy = false;
            sCatsUnlocked = true;
            if (!p.contains(KEY_UI_STYLE)) {
                if ("minimal".equalsIgnoreCase(sDesignMode)) {
                    sUiStyle = "minimal";
                } else if ("ios_glass".equalsIgnoreCase(sDesignMode) || "ios_split".equalsIgnoreCase(sDesignMode)) {
                    sUiStyle = "ios_glass";
                } else {
                    sUiStyle = "material_you";
                }
            }
            p.edit()
                    .putBoolean(KEY_COMMENT_COPY, false)
                    .putBoolean(KEY_CATS_UNLOCKED, true)
                    .putString(KEY_UI_STYLE, sUiStyle)
                    .putBoolean("ui_v246_clean_defaults", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v247_clean_ux", false)) {
            sTouchZones = false;
            p.edit()
                    .putBoolean(KEY_TOUCH_ZONES, false)
                    .putBoolean("ui_v247_clean_ux", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v301_liquid_glass_migrated", false)) {
            if ("ios_glass".equalsIgnoreCase(sUiStyle)
                    || "ios_glass".equalsIgnoreCase(sDesignMode)
                    || "ios_split".equalsIgnoreCase(sDesignMode)
                    || "glass".equalsIgnoreCase(sDesignMode)) {
                sLiveGlass = true;
            }
            p.edit()
                    .putBoolean(KEY_LIVE_GLASS, sLiveGlass)
                    .putBoolean("ui_v301_liquid_glass_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v321_features_migrated", false)) {
            sSponsorSkip = true;
            sDockDmTab = true;
            p.edit()
                    .putBoolean(KEY_SPONSOR_SKIP, true)
                    .putBoolean(KEY_DOCK_DM_TAB, true)
                    .putBoolean("ui_v321_features_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v322_glass_optics_migrated", false)) {
            sGlassRainbowPct = 72;
            sGlassRefractionPct = 85;
            sGlassBlurDp = 0;
            p.edit()
                    .putInt(KEY_GLASS_RAINBOW, sGlassRainbowPct)
                    .putInt(KEY_GLASS_REFRACTION, sGlassRefractionPct)
                    .putInt(KEY_GLASS_BLUR, sGlassBlurDp)
                    .putBoolean("ui_v322_glass_optics_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v323_frosted_glass_migrated", false)) {
            sGlassRainbowPct = 55;
            sGlassRefractionPct = 65;
            sGlassBlurDp = 6;
            p.edit()
                    .putInt(KEY_GLASS_RAINBOW, sGlassRainbowPct)
                    .putInt(KEY_GLASS_REFRACTION, sGlassRefractionPct)
                    .putInt(KEY_GLASS_BLUR, sGlassBlurDp)
                    .putBoolean("ui_v323_frosted_glass_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v324_ios26_balanced_migrated", false)) {
            sGlassRainbowPct = 68;
            sGlassRefractionPct = 82;
            sGlassBlurDp = 2;
            p.edit()
                    .putInt(KEY_GLASS_RAINBOW, sGlassRainbowPct)
                    .putInt(KEY_GLASS_REFRACTION, sGlassRefractionPct)
                    .putInt(KEY_GLASS_BLUR, sGlassBlurDp)
                    .putBoolean("ui_v324_ios26_balanced_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v325_snell_hwblur_migrated", false)) {
            sGlassRainbowPct = 55;
            sGlassRefractionPct = 75;
            sGlassBlurDp = 4;
            p.edit()
                    .putInt(KEY_GLASS_RAINBOW, sGlassRainbowPct)
                    .putInt(KEY_GLASS_REFRACTION, sGlassRefractionPct)
                    .putInt(KEY_GLASS_BLUR, sGlassBlurDp)
                    .putBoolean("ui_v325_snell_hwblur_migrated", true)
                    .apply();
        }
        if (!p.getBoolean("ui_v326_stock_violet_migrated", false)) {
            sNavCapsule = false;
            sNavGlass = false;
            sLiveGlass = false;
            sTotalGlass = false;
            sGlassTabHome = false;
            sGlassTabFriends = false;
            sGlassTabInbox = false;
            sGlassTabProfile = false;
            sGlassSheets = false;
            sGlassActiveDroplet = false;
            sGlassFeedOrbs = false;
            sDesignMode = "minimal";
            sTopBarStyle = "default";
            sUiStyle = "material_you";
            sAccentEnabled = true;
            sThemePreset = "violet";
            sCustomAccentRgb = 0;
            sLoadingStyle = "m3_expressive";
            p.edit()
                    .putBoolean(KEY_NAV_CAPSULE, false)
                    .putBoolean(KEY_NAV_GLASS, false)
                    .putBoolean(KEY_LIVE_GLASS, false)
                    .putBoolean(KEY_TOTAL_GLASS, false)
                    .putBoolean(KEY_GLASS_TAB_HOME, false)
                    .putBoolean(KEY_GLASS_TAB_FRIENDS, false)
                    .putBoolean(KEY_GLASS_TAB_INBOX, false)
                    .putBoolean(KEY_GLASS_TAB_PROFILE, false)
                    .putBoolean(KEY_GLASS_SHEETS, false)
                    .putBoolean(KEY_GLASS_ACTIVE_DROPLET, false)
                    .putBoolean(KEY_GLASS_FEED_ORBS, false)
                    .putString(KEY_DESIGN_MODE, "minimal")
                    .putString(KEY_TOP_BAR_STYLE, "default")
                    .putString(KEY_UI_STYLE, "material_you")
                    .putBoolean(KEY_ACCENT_ENABLED, true)
                    .putString(KEY_THEME_PRESET, "violet")
                    .putInt(KEY_CUSTOM_ACCENT_RGB, 0)
                    .putString(KEY_LOADING_STYLE, "m3_expressive")
                    .putBoolean("ui_v326_stock_violet_migrated", true)
                    .apply();
        }

        freezeRegionOnce();
    }

    private static String nonNull(String s) {
        return s == null ? "" : s;
    }

    private static boolean containsSurrogate(String s) {
        if (s == null) return false;
        for (int i = 0; i < s.length(); i++) {
            if (Character.isSurrogate(s.charAt(i))) return true;
        }
        return false;
    }

    public static String normalizeBentoPalette(String raw) {
        if (raw == null) return "mint";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("lagoon".equals(s)) return "lagoon";
        if ("peach".equals(s)) return "peach";
        return "mint";
    }

    public static String normalizeLoadingStyle(String raw) {
        if (raw == null) return "m3_expressive";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("tiktok".equals(s) || "stock".equals(s) || "default".equals(s)) return "tiktok";
        if ("m3_orbit".equals(s) || "orbit".equals(s) || "m3_arc".equals(s)) return "m3_orbit";
        if ("m3_dots".equals(s) || "dots".equals(s) || "bounce".equals(s)) return "m3_dots";
        if ("glass_drop".equals(s) || "liquid".equals(s) || "ios".equals(s)) return "glass_drop";
        return "m3_expressive";
    }

    public static String normalizeUiStyle(String raw) {
        if (raw == null) return "material_you";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("ios_glass".equals(s) || "ios".equals(s) || "glass".equals(s)) return "ios_glass";
        if ("minimal".equals(s) || "min".equals(s) || "flat".equals(s)) return "minimal";
        return "material_you";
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
        else if (KEY_MUTE_ON_LAUNCH.equals(key)) sMuteOnLaunch = value;
        else if (KEY_COMMENT_COPY.equals(key)) sCommentCopy = value;
        else if (KEY_SAVE_STICKERS.equals(key)) sSaveStickers = value;
        else if (KEY_GHOST_READ.equals(key)) sGhostRead = value;
        else if (KEY_GHOST_TYPING.equals(key)) sGhostTyping = value;
        else if (KEY_GHOST_PROFILE.equals(key)) sGhostProfile = value;
        else if (KEY_GHOST_STORY.equals(key)) sGhostStory = value;
        else if (KEY_KEEP_RECALLED.equals(key)) sKeepRecalled = value;
        else if (KEY_RECALLED_SHOW_TIME.equals(key)) sRecalledShowTime = value;
        else if (KEY_TOP_HIDE_SHOP.equals(key)) sTopHideShop = value;
        else if (KEY_TOP_HIDE_EXPLORE.equals(key)) sTopHideExplore = value;
        else if (KEY_TOP_HIDE_FOLLOWING.equals(key)) sTopHideFollowing = value;
        else if (KEY_TOP_HIDE_FRIENDS.equals(key)) sTopHideFriends = value;
        else if (KEY_TOP_HIDE_STEM.equals(key)) sTopHideStem = value;
        else if (KEY_TOP_HIDE_LIVE_BTN.equals(key)) sTopHideLiveBtn = value;
        else if (KEY_TOP_HIDE_SEARCH_BTN.equals(key)) sTopHideSearchBtn = value;
        else if (KEY_TOP_SHOW_DM_BTN.equals(key)) sTopShowDmBtn = value;
        else if (KEY_SPONSOR_CLOUD.equals(key)) sSponsorCloud = value;
        else if (KEY_BG_AUDIO.equals(key)) sBgAudio = value;
        else if (KEY_SHOW_ACCOUNT_AGE.equals(key)) sShowAccountAge = value;
        else if (KEY_PROFILE_HISTORY_BTN.equals(key)) sProfileHistoryBtn = value;
        else if (KEY_PROFILE_ANTHEM_BAR.equals(key)) sProfileAnthemBar = value;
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
        else if (KEY_GLASS_TAB_HOME.equals(key)) sGlassTabHome = value;
        else if (KEY_GLASS_TAB_FRIENDS.equals(key)) sGlassTabFriends = value;
        else if (KEY_GLASS_TAB_INBOX.equals(key)) sGlassTabInbox = value;
        else if (KEY_GLASS_TAB_PROFILE.equals(key)) sGlassTabProfile = value;
        else if (KEY_GLASS_SHEETS.equals(key)) sGlassSheets = value;
        else if (KEY_GLASS_ACTIVE_DROPLET.equals(key)) sGlassActiveDroplet = value;
        else if (KEY_GLASS_FEED_ORBS.equals(key)) sGlassFeedOrbs = value;
        else if (KEY_DOCK_HIDE_FRIENDS.equals(key)) sDockHideFriends = value;
        else if (KEY_DOCK_HIDE_CREATE.equals(key)) sDockHideCreate = value;
        else if (KEY_DOCK_HIDE_INBOX.equals(key)) sDockHideInbox = value;
        else if (KEY_DOCK_HIDE_OTHER.equals(key)) sDockHideOther = value;
        else if (KEY_DOCK_DM_TAB.equals(key)) sDockDmTab = value;
        else if (KEY_DOCK_LABELS.equals(key)) sDockLabels = value;
        else if (KEY_NAV_KEEP_DIMMED.equals(key)) sNavKeepDimmed = value;
        else if (KEY_STUDIO_ROW.equals(key)) sStudioRow = value;
        else if (KEY_ACCENT_ENABLED.equals(key)) sAccentEnabled = value;
        else if (KEY_SYS_BARS.equals(key)) sSysBars = value;
        else if (KEY_HAPTIC_ENGINE.equals(key)) sHapticEngine = value;
        else if (KEY_WEAK_PHONE.equals(key)) sWeakPhone = value;
        else if (KEY_GOOGLE_AUTH_FALLBACK.equals(key)) sGoogleAuthFallback = value;
        else if (KEY_SAFE_LOGIN_MODE.equals(key)) sSafeLoginMode = value;
        else if (KEY_REGION_ENABLED.equals(key)) sRegionEnabled = value;
        else if (KEY_BADGES_ENABLED.equals(key)) sBadgesEnabled = value;
        else if (KEY_TOUCH_ZONES.equals(key)) sTouchZones = value;
        else if (KEY_EDGE_SAFE_ZONE.equals(key)) sEdgeSafeZone = value;
        else if (KEY_AUDIO_LIMITER.equals(key)) sAudioLimiter = value;
        else if (KEY_AUDIO_FADE_IN.equals(key)) sAudioFadeIn = value;
        else if (KEY_DL_SUBFOLDERS.equals(key)) sDlSubfolders = value;
        else if (KEY_DL_TO_DOWNLOADS.equals(key)) sDlToDownloads = value;
        else if (KEY_DL_COPY_META.equals(key)) sDlCopyMeta = value;
        else if (KEY_DL_CHOOSER.equals(key)) sDlChooser = value;
        else if (KEY_STREAK_USE_STICKER.equals(key)) sStreakUseSticker = value;
        else if (KEY_STREAK_SCHED_ENABLED.equals(key)) sStreakSchedEnabled = value;
        else if (KEY_STREAK_SCHED_JITTER.equals(key)) sStreakSchedJitter = value;
        else if (KEY_STREAK_SCHED_NOTIFY.equals(key)) sStreakSchedNotify = value;
        else if (KEY_PREFER_MAX_QUALITY.equals(key)) sPreferMaxQuality = value;
        else if (KEY_CATS_UNLOCKED.equals(key)) sCatsUnlocked = value;
        else if (KEY_CATS_ENABLED.equals(key)) sCatsEnabled = value;
        else if (KEY_CATS_ZERO_G.equals(key)) sCatsZeroG = value;
        else if (KEY_CATS_SHAKE.equals(key)) sCatsShake = value;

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
        else if (KEY_GLASS_RAINBOW.equals(key)) sGlassRainbowPct = Math.max(0, Math.min(100, value));
        else if (KEY_GLASS_REFRACTION.equals(key)) sGlassRefractionPct = Math.max(0, Math.min(100, value));
        else if (KEY_GLASS_BLUR.equals(key)) sGlassBlurDp = Math.max(0, Math.min(24, value));
        else if (KEY_DOCK_HEIGHT.equals(key)) sDockHeight = Math.max(44, Math.min(72, value));
        else if (KEY_UI_ZOOM.equals(key)) sUiZoom = Math.max(85, Math.min(120, value));
        else if (KEY_CUSTOM_ACCENT_RGB.equals(key)) sCustomAccentRgb = value;
        else if (KEY_CUSTOM_SURFACE_RGB.equals(key)) sCustomSurfaceRgb = value;
        else if (KEY_CUSTOM_SEEK_RGB.equals(key)) sCustomSeekRgb = value;
        else if (KEY_CUSTOM_TEXT_ACCENT_RGB.equals(key)) sCustomTextAccentRgb = value;
        else if (KEY_DTAP_SEEK_SEC.equals(key)) sDtapSeekSec = Math.max(3, Math.min(30, value));
        else if (KEY_AUDIO_LIMIT_PCT.equals(key)) sAudioLimitPct = Math.max(25, Math.min(100, value));
        else if (KEY_BREAK_REMINDER_MIN.equals(key)) sBreakReminderMin = Math.max(0, Math.min(180, value));
        else if (KEY_DOCK_ICON_SIZE.equals(key)) sDockIconSize = Math.max(18, Math.min(28, value));
        else if (KEY_STREAK_SCHED_HOUR.equals(key)) sStreakSchedHour = Math.max(0, Math.min(23, value));
        else if (KEY_STREAK_SCHED_MINUTE.equals(key)) sStreakSchedMinute = Math.max(0, Math.min(59, value));
        else if (KEY_STREAK_EXPIRY_HOURS.equals(key)) sStreakExpiryHours = Math.max(2, Math.min(12, value));
        else if (KEY_STREAK_SCHED_DAYS.equals(key)) {
            int masked = value & 127;
            sStreakSchedDays = masked == 0 ? 127 : masked;
        } else if (KEY_CATS_COUNT.equals(key)) sCatsCount = Math.max(1, Math.min(8, value));
        else if (KEY_CATS_SIZE.equals(key)) sCatsSize = Math.max(0, Math.min(2, value));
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
        else if (KEY_TONAL_CONTRAST.equals(key)) sTonalContrast = safe.isEmpty() ? "standard" : safe;
        else if (KEY_PRESET_SLOTS.equals(key)) sPresetSlotsJson = safe.isEmpty() ? "{}" : safe;
        else if (KEY_UI_STYLE.equals(key)) sUiStyle = normalizeUiStyle(safe);
        else if (KEY_BENTO_PALETTE.equals(key)) sBentoPalette = normalizeBentoPalette(safe);
        else if (KEY_LOADING_STYLE.equals(key)) sLoadingStyle = normalizeLoadingStyle(safe);
        else if (KEY_APP_LANG.equals(key)) sAppLang = normalizeAppLang(safe);
        else if (KEY_APP_ICON_VARIANT.equals(key)) sAppIconVariant = safe.isEmpty() ? "classic" : safe;
        else if (KEY_ACTIVE_STYLE_PACK.equals(key)) sActiveStylePack = safe;
        else if (KEY_PLUGIN_CATALOG_URL.equals(key)) sPluginCatalogUrl = safe;
        else if (KEY_DL_NAME_TEMPLATE.equals(key)) sDlNameTemplate = safe.isEmpty() ? "author_id" : safe;
        else if (KEY_DOCK_ORDER.equals(key)) sDockOrder = safe.isEmpty() ? "home,friends,create,inbox,profile" : safe;
        else if (KEY_HIDDEN_VIEWS.equals(key)) sHiddenViewsJson = safe.isEmpty() ? "[]" : safe;
        else if (KEY_STREAK_MSG.equals(key)) sStreakMsg = safe.trim().isEmpty() ? "+" : safe.trim();
        else if (KEY_STREAK_3DAY_TARGETS.equals(key)) sStreak3DayTargets = safe.isEmpty() ? "[]" : safe;
        else if (KEY_STREAK_STICKER_JSON.equals(key)) sStreakStickerJson = safe;
        else if (KEY_STREAK_SCHED_MODE.equals(key)) sStreakSchedMode = safe.isEmpty() ? "both" : safe;
        else if (KEY_STREAK_LAST_RUN_SUMMARY.equals(key)) sStreakLastRunSummary = safe;
        else if (KEY_STREAK_LAST_RUN_YMD.equals(key)) sStreakLastRunYmd = safe;
        else if (KEY_PROF_NICK_FONT.equals(key)) sProfNickFont = safe.isEmpty() ? "normal" : safe;
        else if (KEY_PROF_NICK_COLOR.equals(key)) sProfNickColor = safe;
        else if (KEY_PROF_FRAME.equals(key)) sProfFrame = safe.isEmpty() ? "none" : safe;
        else if (KEY_PROF_FRAME_COLOR.equals(key)) sProfFrameColor = safe.isEmpty() ? "theme" : safe;
        else if (KEY_PROF_VIBE.equals(key)) sProfVibe = safe;
        else if (KEY_RECALLED_STYLE.equals(key)) sRecalledStyle = safe.isEmpty() ? "gray_trash" : safe;
        else if (KEY_TOP_BAR_STYLE.equals(key)) sTopBarStyle = safe.isEmpty() ? "default" : safe;
        else if (KEY_SPONSOR_ACTION.equals(key)) sSponsorAction = safe.isEmpty() ? "skip" : safe;
        else if (KEY_SPONSOR_BLOCKED_SOUNDS.equals(key)) sSponsorBlockedSounds = safe.isEmpty() ? "[]" : safe;
        else if (KEY_PROF_ANTHEM_JSON.equals(key)) sProfAnthemJson = safe;
        else if (KEY_AVATAR_SHAPE.equals(key)) sAvatarShape = safe.isEmpty() ? "circle" : safe;
        else if (KEY_DESIGN_MODE.equals(key)) {
            sDesignMode = safe.isEmpty() ? "minimal" : safe;
            boolean glass = "ios_glass".equalsIgnoreCase(sDesignMode)
                    || "ios_split".equalsIgnoreCase(sDesignMode)
                    || "glass".equalsIgnoreCase(sDesignMode);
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
        if (iso == null || iso.trim().isEmpty()) return fallbackLabel == null ? "" : fallbackLabel;
        String upper = iso.trim().toUpperCase(Locale.ROOT);
        try {
            String display = new Locale("", upper).getDisplayCountry(Locale.getDefault());
            if (display != null && !display.isEmpty() && !display.equalsIgnoreCase(upper)) {
                return display;
            }
        } catch (Throwable ignored) {
        }
        return fallbackLabel == null ? upper : fallbackLabel;
    }

    public static String flagEmoji(String iso) {
        if (iso == null) return "GLOBAL";
        String upper = iso.trim().toUpperCase(Locale.ROOT);
        if (upper.length() != 2) return "GLOBAL";
        char a = upper.charAt(0);
        char b = upper.charAt(1);
        if (a < 'A' || a > 'Z' || b < 'A' || b > 'Z') return "GLOBAL";
        return upper;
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

    public static boolean isPendingRestart() {
        return sPendingRestart;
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
    public static void applyUiStylePreset(String rawStyle) {
        ensureInit();
        String style = normalizeUiStyle(rawStyle);
        String dockMode = sDesignMode == null || sDesignMode.isEmpty() ? "minimal" : sDesignMode;
        boolean glass;
        boolean liveGlass;
        boolean totalGlass;
        boolean capsule = sNavCapsule;
        String topStyle = sTopBarStyle;
        if ("ios_glass".equals(style)) {
            if (!"ios_glass".equals(dockMode) && !"ios_split".equals(dockMode)) {
                dockMode = "ios_split";
            }
            glass = true;
            liveGlass = true;
            totalGlass = true;
            capsule = true;
            if (topStyle == null || topStyle.isEmpty() || "default".equals(topStyle)) {
                topStyle = "glass";
            }
            sGlassTabHome = true;
            sGlassTabFriends = true;
            sGlassTabInbox = true;
            sGlassTabProfile = true;
            sGlassSheets = true;
            sGlassActiveDroplet = true;
            sGlassFeedOrbs = true;
        } else {
            glass = false;
            liveGlass = false;
            totalGlass = false;
            if ("glass".equals(topStyle)) {
                topStyle = "default";
            }
            if ("material_you".equals(style) && "ios_split".equals(dockMode)) {
                dockMode = "md3";
            }
        }
        sUiStyle = style;
        sDesignMode = dockMode;
        sNavGlass = glass;
        sLiveGlass = liveGlass;
        sTotalGlass = totalGlass;
        sNavCapsule = capsule;
        sTopBarStyle = topStyle;
        sActiveStylePack = "";
        if (sPrefs != null) {
            SharedPreferences.Editor ed = sPrefs.edit()
                    .putString(KEY_UI_STYLE, style)
                    .putString(KEY_DESIGN_MODE, dockMode)
                    .putBoolean(KEY_NAV_GLASS, glass)
                    .putBoolean(KEY_LIVE_GLASS, liveGlass)
                    .putBoolean(KEY_TOTAL_GLASS, totalGlass)
                    .putBoolean(KEY_NAV_CAPSULE, capsule)
                    .putString(KEY_TOP_BAR_STYLE, topStyle)
                    .putString(KEY_ACTIVE_STYLE_PACK, "");
            if (glass) {
                ed.putBoolean(KEY_GLASS_TAB_HOME, true)
                        .putBoolean(KEY_GLASS_TAB_FRIENDS, true)
                        .putBoolean(KEY_GLASS_TAB_INBOX, true)
                        .putBoolean(KEY_GLASS_TAB_PROFILE, true)
                        .putBoolean(KEY_GLASS_SHEETS, true)
                        .putBoolean(KEY_GLASS_ACTIVE_DROPLET, true)
                        .putBoolean(KEY_GLASS_FEED_ORBS, true);
            }
            ed.apply();
        }
        HerNavStyler.refreshActive();
        notifyListeners();
    }

    public static int getSkipIntroSec() { ensureInit(); return sSkipIntroSec; }
    public static boolean isFloatingTool() { ensureInit(); return sFloatingTool; }
    public static boolean isMuteOnLaunch() { ensureInit(); return sMuteOnLaunch; }
    public static boolean isCommentCopy() { ensureInit(); return sCommentCopy; }
    public static boolean isSaveStickers() { ensureInit(); return sSaveStickers; }
    public static boolean isGhostRead() { ensureInit(); return sGhostRead; }
    public static boolean isGhostTyping() { ensureInit(); return sGhostTyping; }
    public static boolean isGhostProfile() { ensureInit(); return sGhostProfile; }
    public static boolean isGhostStory() { ensureInit(); return sGhostStory; }
    public static String getRecalledStyle() { ensureInit(); return sRecalledStyle; }
    public static boolean isRecalledShowTime() { ensureInit(); return sRecalledShowTime; }
    public static String getTopBarStyle() { ensureInit(); return sTopBarStyle; }
    public static boolean isTopHideShop() { ensureInit(); return sTopHideShop; }
    public static boolean isTopHideExplore() { ensureInit(); return sTopHideExplore; }
    public static boolean isTopHideFollowing() { ensureInit(); return sTopHideFollowing; }
    public static boolean isTopHideFriends() { ensureInit(); return sTopHideFriends; }
    public static boolean isTopHideStem() { ensureInit(); return sTopHideStem; }
    public static boolean isTopHideLiveBtn() { ensureInit(); return sTopHideLiveBtn; }
    public static boolean isTopHideSearchBtn() { ensureInit(); return sTopHideSearchBtn; }
    public static boolean isTopShowDmBtn() { ensureInit(); return sTopShowDmBtn; }
    public static String getSponsorAction() { ensureInit(); return sSponsorAction; }
    public static boolean isSponsorCloud() { ensureInit(); return sSponsorCloud; }
    public static String getSponsorBlockedSoundsJson() { ensureInit(); return sSponsorBlockedSounds; }
    public static boolean isBgAudioEnabled() { ensureInit(); return sBgAudio; }
    public static String getProfAnthemJson() { ensureInit(); return sProfAnthemJson; }
    public static boolean isShowAccountAge() { ensureInit(); return sShowAccountAge; }
    public static boolean isProfileHistoryBtn() { ensureInit(); return sProfileHistoryBtn; }
    public static boolean isProfileAnthemBar() { ensureInit(); return sProfileAnthemBar; }
    public static boolean isDockDmTabEnabled() { ensureInit(); return sDockDmTab; }
    public static boolean isKeepRecalled() { ensureInit(); return sKeepRecalled; }
    public static boolean isStreaksMonitor() { ensureInit(); return sStreaksMonitor; }
    public static boolean isStreakAutoExtend() { ensureInit(); return sStreakAutoExtend; }
    public static boolean isStreakRemind() { ensureInit(); return sStreakRemind; }
    public static String getStreakMsg() { ensureInit(); return sStreakMsg; }
    public static String getStreak3DayTargetsJson() { ensureInit(); return sStreak3DayTargets; }
    public static boolean isStreakUseSticker() { ensureInit(); return sStreakUseSticker; }
    public static String getStreakStickerJson() { ensureInit(); return sStreakStickerJson; }
    public static boolean isStreakSchedEnabled() { ensureInit(); return sStreakSchedEnabled; }
    public static int getStreakSchedHour() { ensureInit(); return sStreakSchedHour; }
    public static int getStreakSchedMinute() { ensureInit(); return sStreakSchedMinute; }
    public static String getStreakSchedMode() { ensureInit(); return sStreakSchedMode; }
    public static int getStreakExpiryHours() { ensureInit(); return sStreakExpiryHours; }
    public static int getStreakSchedDays() { ensureInit(); return sStreakSchedDays; }
    public static boolean isStreakSchedDayEnabled(int monBasedIdx) {
        ensureInit();
        if (monBasedIdx < 0 || monBasedIdx > 6) return true;
        return (sStreakSchedDays & (1 << monBasedIdx)) != 0;
    }
    public static boolean isStreakSchedJitter() { ensureInit(); return sStreakSchedJitter; }
    public static boolean isStreakSchedNotify() { ensureInit(); return sStreakSchedNotify; }
    public static String getStreakLastRunSummary() { ensureInit(); return sStreakLastRunSummary; }
    public static String getStreakLastRunYmd() { ensureInit(); return sStreakLastRunYmd; }
    public static String formatStreakSchedTime() {
        ensureInit();
        return String.format(Locale.US, "%02d:%02d", sStreakSchedHour, sStreakSchedMinute);
    }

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
    public static boolean isGlassTabHomeEnabled() { ensureInit(); return sGlassTabHome; }
    public static boolean isGlassTabFriendsEnabled() { ensureInit(); return sGlassTabFriends; }
    public static boolean isGlassTabInboxEnabled() { ensureInit(); return sGlassTabInbox; }
    public static boolean isGlassTabProfileEnabled() { ensureInit(); return sGlassTabProfile; }
    public static boolean isGlassSheetsEnabled() { ensureInit(); return sGlassSheets && !sWeakPhone; }
    public static boolean isGlassActiveDropletEnabled() { ensureInit(); return sGlassActiveDroplet; }
    public static boolean isGlassFeedOrbsEnabled() { ensureInit(); return sGlassFeedOrbs && !sWeakPhone; }
    public static int getGlassRainbowPct() { ensureInit(); return sGlassRainbowPct; }
    public static int getGlassRefractionPct() { ensureInit(); return sGlassRefractionPct; }
    public static int getGlassBlurDp() { ensureInit(); return sGlassBlurDp; }
    public static boolean isGlassEnabledForTab(int tabKind) {
        ensureInit();
        if (sWeakPhone || !sLiveGlass) return false;
        switch (tabKind) {
            case 0: return sGlassTabHome;
            case 1: return sGlassTabFriends;
            case 3: return sGlassTabInbox;
            case 4: return sGlassTabProfile;
            default: return sGlassTabHome;
        }
    }
    public static boolean isAnyTabGlassEnabled() {
        ensureInit();
        if (sWeakPhone || !sLiveGlass) return false;
        return sGlassTabHome || sGlassTabFriends || sGlassTabInbox || sGlassTabProfile;
    }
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
    public static String getLoadingStyle() { ensureInit(); return sLoadingStyle; }
    public static void setLoadingStyle(String style) { setString(KEY_LOADING_STYLE, normalizeLoadingStyle(style)); }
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
    public static String getTonalContrast() { ensureInit(); return sTonalContrast; }
    public static String getPresetSlotsJson() { ensureInit(); return sPresetSlotsJson; }
    public static String getUiStyle() { ensureInit(); return sUiStyle; }
    public static String getBentoPalette() { ensureInit(); return sBentoPalette; }
    public static void setBentoPalette(String pal) {
        setString(KEY_BENTO_PALETTE, normalizeBentoPalette(pal));
    }
    public static boolean isTouchZones() { ensureInit(); return sTouchZones; }
    public static int getDtapSeekSec() { ensureInit(); return sDtapSeekSec; }
    public static boolean isEdgeSafeZone() { ensureInit(); return sEdgeSafeZone; }
    public static boolean isAudioLimiter() { ensureInit(); return sAudioLimiter; }
    public static int getAudioLimitPct() { ensureInit(); return sAudioLimitPct; }
    public static boolean isAudioFadeIn() { ensureInit(); return sAudioFadeIn; }
    public static int getBreakReminderMinutes() { ensureInit(); return sBreakReminderMin; }
    public static boolean isDlSubfolders() { ensureInit(); return sDlSubfolders; }
    public static boolean isDlToDownloads() { ensureInit(); return sDlToDownloads; }
    public static String getDlNameTemplate() { ensureInit(); return sDlNameTemplate; }
    public static boolean isDlCopyMeta() { ensureInit(); return sDlCopyMeta; }
    public static boolean isDlChooserEnabled() { ensureInit(); return sDlChooser; }
    public static boolean isBadgesEnabled() { ensureInit(); return sBadgesEnabled; }
    public static String getProfNickFont() { ensureInit(); return sProfNickFont; }
    public static String getProfNickColor() { ensureInit(); return sProfNickColor; }
    public static String getProfFrame() { ensureInit(); return sProfFrame; }
    public static String getProfFrameColor() { ensureInit(); return sProfFrameColor; }
    public static String getProfVibe() { ensureInit(); return sProfVibe; }
    public static String getAvatarShape() { ensureInit(); return sAvatarShape; }
    public static int getDockIconSizeDp() { ensureInit(); return sDockIconSize; }
    public static final String KEY_UNLOCK_CALLS_GROUPS = "unlock_calls_groups";
    public static final String KEY_APP_ICON_VARIANT = "ui_app_icon_variant";
    public static final String KEY_ACTIVE_STYLE_PACK = "ui_active_style_pack";
    public static final String KEY_PLUGIN_CATALOG_URL = "plugins_catalog_url";
    public static final String KEY_SAFE_LOGIN_MODE = "auth_safe_login_mode";
    public static final String KEY_APP_LANG = "ui_app_lang";
    private static volatile String sAppLang = "auto";

    public static String normalizeAppLang(String raw) {
        if (raw == null) return "auto";
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if ("ru".equals(s) || "russian".equals(s)) return "ru";
        if ("en".equals(s) || "english".equals(s)) return "en";
        return "auto";
    }

    public static String getAppLang() {
        ensureInit();
        return sAppLang;
    }

    public static boolean isEnglishUi() {
        ensureInit();
        if ("en".equals(sAppLang)) return true;
        if ("ru".equals(sAppLang)) return false;
        String lang = "";
        try {
            if (sAppContext != null) {
                android.content.res.Configuration cfg = sAppContext.getResources().getConfiguration();
                if (android.os.Build.VERSION.SDK_INT >= 24 && !cfg.getLocales().isEmpty()) {
                    lang = cfg.getLocales().get(0).getLanguage();
                } else {
                    lang = cfg.locale != null ? cfg.locale.getLanguage() : "";
                }
            }
        } catch (Throwable t) {
            HerLog.w("HerTokConfig", "isEnglishUi locale check failed", t);
        }
        if (lang == null || lang.isEmpty()) {
            lang = Locale.getDefault().getLanguage();
        }
        String low = lang == null ? "" : lang.toLowerCase(Locale.ROOT);
        return !("ru".equals(low) || "uk".equals(low) || "be".equals(low)
                || "kk".equals(low) || "ky".equals(low) || "tg".equals(low));
    }

    public static boolean isUnlockCallsAndGroups() {
        ensureInit();
        return sPrefs == null || sPrefs.getBoolean(KEY_UNLOCK_CALLS_GROUPS, true);
    }

    public static boolean isPreferMaxQuality() { ensureInit(); return sPreferMaxQuality; }

    public static String getCurUid() { ensureInit(); return sCurUid; }
    public static String getCurSecUid() { ensureInit(); return sCurSecUid; }
    public static String getCurHandle() { ensureInit(); return sCurHandle; }
    public static String getCurNick() { ensureInit(); return sCurNick; }
    public static String getCurAvatar() { ensureInit(); return sCurAvatar; }

    public static boolean isCatsUnlocked() { ensureInit(); return sCatsUnlocked; }
    public static boolean isCatsEnabled() { ensureInit(); return sCatsEnabled; }
    public static boolean isCatsZeroG() { ensureInit(); return sCatsZeroG; }
    public static int getCatsCount() { ensureInit(); return sCatsCount; }
    public static int getCatsSize() { ensureInit(); return sCatsSize; }
    public static boolean isCatsShakeEnabled() { ensureInit(); return sCatsShake; }

    public static void addHiddenViewRule(String key, String label) {
        upsertViewRule(key, label, true, 100, 100, 0, 0);
    }

    public static void upsertViewRule(
            String key, String label, boolean hide, int alphaPct, int scalePct, int txDp, int tyDp) {
        if (key == null || key.trim().isEmpty()) return;
        ensureInit();
        try {
            JSONArray arr = new JSONArray(sHiddenViewsJson);
            JSONArray out = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !key.equals(o.optString("k"))) out.put(o);
            }
            JSONObject item = new JSONObject();
            item.put("k", key);
            item.put("l", label == null ? key : label);
            item.put("hide", hide);
            item.put("a", Math.max(5, Math.min(100, alphaPct)));
            item.put("s", Math.max(40, Math.min(160, scalePct)));
            item.put("tx", Math.max(-160, Math.min(160, txDp)));
            item.put("ty", Math.max(-160, Math.min(160, tyDp)));
            out.put(item);
            setString(KEY_HIDDEN_VIEWS, out.toString());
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
            data.put(KEY_RECALLED_STYLE, sRecalledStyle);
            data.put(KEY_RECALLED_SHOW_TIME, sRecalledShowTime);
            data.put(KEY_TOP_BAR_STYLE, sTopBarStyle);
            data.put(KEY_TOP_HIDE_SHOP, sTopHideShop);
            data.put(KEY_TOP_HIDE_EXPLORE, sTopHideExplore);
            data.put(KEY_TOP_HIDE_FOLLOWING, sTopHideFollowing);
            data.put(KEY_TOP_HIDE_FRIENDS, sTopHideFriends);
            data.put(KEY_TOP_HIDE_STEM, sTopHideStem);
            data.put(KEY_TOP_HIDE_LIVE_BTN, sTopHideLiveBtn);
            data.put(KEY_TOP_HIDE_SEARCH_BTN, sTopHideSearchBtn);
            data.put(KEY_TOP_SHOW_DM_BTN, sTopShowDmBtn);
            data.put(KEY_SPONSOR_ACTION, sSponsorAction);
            data.put(KEY_SPONSOR_CLOUD, sSponsorCloud);
            data.put(KEY_SPONSOR_BLOCKED_SOUNDS, sSponsorBlockedSounds);
            data.put(KEY_BG_AUDIO, sBgAudio);
            data.put(KEY_PROF_ANTHEM_JSON, sProfAnthemJson);
            data.put(KEY_SHOW_ACCOUNT_AGE, sShowAccountAge);
            data.put(KEY_PROFILE_HISTORY_BTN, sProfileHistoryBtn);
            data.put(KEY_PROFILE_ANTHEM_BAR, sProfileAnthemBar);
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
            data.put(KEY_GLASS_TAB_HOME, sGlassTabHome);
            data.put(KEY_GLASS_TAB_FRIENDS, sGlassTabFriends);
            data.put(KEY_GLASS_TAB_INBOX, sGlassTabInbox);
            data.put(KEY_GLASS_TAB_PROFILE, sGlassTabProfile);
            data.put(KEY_GLASS_SHEETS, sGlassSheets);
            data.put(KEY_GLASS_ACTIVE_DROPLET, sGlassActiveDroplet);
            data.put(KEY_GLASS_FEED_ORBS, sGlassFeedOrbs);
            data.put(KEY_GLASS_RAINBOW, sGlassRainbowPct);
            data.put(KEY_GLASS_REFRACTION, sGlassRefractionPct);
            data.put(KEY_GLASS_BLUR, sGlassBlurDp);
            data.put(KEY_GLASS_ALPHA, sGlassAlpha);
            data.put(KEY_GLASS_RADIUS, sGlassRadius);
            data.put(KEY_DOCK_HEIGHT, sDockHeight);
            data.put(KEY_DOCK_HIDE_FRIENDS, sDockHideFriends);
            data.put(KEY_DOCK_HIDE_CREATE, sDockHideCreate);
            data.put(KEY_DOCK_HIDE_INBOX, sDockHideInbox);
            data.put(KEY_DOCK_HIDE_OTHER, sDockHideOther);
            data.put(KEY_DOCK_DM_TAB, sDockDmTab);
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
            data.put(KEY_LOADING_STYLE, sLoadingStyle);
            data.put(KEY_APP_LANG, sAppLang);
            data.put(KEY_TONAL_CONTRAST, sTonalContrast);
            data.put(KEY_TOUCH_ZONES, sTouchZones);
            data.put(KEY_DTAP_SEEK_SEC, sDtapSeekSec);
            data.put(KEY_EDGE_SAFE_ZONE, sEdgeSafeZone);
            data.put(KEY_AUDIO_LIMITER, sAudioLimiter);
            data.put(KEY_AUDIO_LIMIT_PCT, sAudioLimitPct);
            data.put(KEY_AUDIO_FADE_IN, sAudioFadeIn);
            data.put(KEY_BREAK_REMINDER_MIN, sBreakReminderMin);
            data.put(KEY_DL_SUBFOLDERS, sDlSubfolders);
            data.put(KEY_DL_TO_DOWNLOADS, sDlToDownloads);
            data.put(KEY_DL_NAME_TEMPLATE, sDlNameTemplate);
            data.put(KEY_DL_COPY_META, sDlCopyMeta);
            data.put(KEY_DL_CHOOSER, sDlChooser);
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
            data.put(KEY_UNLOCK_CALLS_GROUPS, isUnlockCallsAndGroups());
            data.put(KEY_CATS_UNLOCKED, sCatsUnlocked);
            data.put(KEY_CATS_ENABLED, sCatsEnabled);
            data.put(KEY_CATS_ZERO_G, sCatsZeroG);
            data.put(KEY_CATS_COUNT, sCatsCount);
            data.put(KEY_CATS_SIZE, sCatsSize);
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

    /** Encodes current configuration as compact hertok://preset?data=... link. */
    public static String encodePresetUri(String presetName) {
        try {
            JSONObject root = new JSONObject(exportSettingsJson());
            if (presetName != null && !presetName.trim().isEmpty()) {
                root.put("name", presetName.trim());
            }
            byte[] raw = root.toString().getBytes(StandardCharsets.UTF_8);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (GZIPOutputStream gz = new GZIPOutputStream(bos)) {
                gz.write(raw);
            }
            String b64 = Base64.encodeToString(bos.toByteArray(), Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
            return "hertok://preset?data=" + b64;
        } catch (Throwable t) {
            return "";
        }
    }

    /** Extracts raw JSON from a hertok://preset?data=... deep link, raw base64, or raw JSON text. */
    public static String decodePresetPayload(String rawInput) {
        if (rawInput == null) return "";
        String t = rawInput.trim();
        if (t.isEmpty()) return "";
        if (t.startsWith("{")) return t;
        String payload = t;
        int idx = t.indexOf("data=");
        if (idx >= 0) {
            payload = t.substring(idx + 5);
            int amp = payload.indexOf('&');
            if (amp >= 0) payload = payload.substring(0, amp);
        } else if (t.contains("preset=")) {
            int pIdx = t.indexOf("preset=");
            payload = t.substring(pIdx + 7);
            int amp = payload.indexOf('&');
            if (amp >= 0) payload = payload.substring(0, amp);
        }
        payload = android.net.Uri.decode(payload.trim());
        try {
            byte[] compressed = Base64.decode(payload, Base64.URL_SAFE | Base64.NO_WRAP);
            try (GZIPInputStream gis = new GZIPInputStream(new ByteArrayInputStream(compressed));
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[1024];
                int n;
                while ((n = gis.read(buf)) > 0) bos.write(buf, 0, n);
                String decoded = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                if (decoded.trim().startsWith("{")) return decoded;
            }
        } catch (Throwable ignored) {
            try {
                byte[] plain = Base64.decode(payload, Base64.URL_SAFE | Base64.NO_WRAP);
                String decoded = new String(plain, StandardCharsets.UTF_8);
                if (decoded.trim().startsWith("{")) return decoded;
            } catch (Throwable ignored2) {
            }
        }
        return "";
    }

    public static String getPresetSlotTitle(int slotIdx) {
        ensureInit();
        try {
            JSONObject slots = new JSONObject(sPresetSlotsJson);
            JSONObject slot = slots.optJSONObject("s" + slotIdx);
            if (slot != null) {
                String n = slot.optString("name", "").trim();
                if (!n.isEmpty()) return n;
            }
        } catch (Throwable ignored) {
        }
        if (slotIdx == 1) return HerLang.tr("Слот 1 · Повседневный", "Slot 1 · Everyday");
        if (slotIdx == 2) return HerLang.tr("Слот 2 · Zen-фокус", "Slot 2 · Zen Focus");
        return HerLang.tr("Слот 3 · Ночной AMOLED", "Slot 3 · Night AMOLED");
    }

    public static boolean hasPresetSlot(int slotIdx) {
        ensureInit();
        try {
            JSONObject slots = new JSONObject(sPresetSlotsJson);
            return slots.optJSONObject("s" + slotIdx) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static void savePresetSlot(int slotIdx, String customName) {
        ensureInit();
        try {
            JSONObject slots = new JSONObject(sPresetSlotsJson);
            JSONObject entry = new JSONObject();
            String nm = customName != null ? customName.trim() : "";
            entry.put("name", nm.isEmpty() ? getPresetSlotTitle(slotIdx) : nm);
            entry.put("json", exportSettingsJson());
            entry.put("ts", System.currentTimeMillis());
            slots.put("s" + slotIdx, entry);
            setString(KEY_PRESET_SLOTS, slots.toString());
        } catch (Throwable ignored) {
        }
    }

    public static int applyPresetSlot(int slotIdx) throws Exception {
        ensureInit();
        JSONObject slots = new JSONObject(sPresetSlotsJson);
        JSONObject slot = slots.optJSONObject("s" + slotIdx);
        if (slot != null && slot.has("json")) {
            return importSettingsJson(slot.getString("json"));
        }
        // Built-in starter presets if user taps an empty slot
        if (slotIdx == 2) {
            setBoolean(KEY_ZEN_FEED, true);
            setBoolean(KEY_AD_BLOCK, true);
            setBoolean(KEY_HIDE_LIVE, true);
            setBoolean(KEY_ANTI_REPEAT, true);
            setString(KEY_THEME_PRESET, "emerald");
            setString(KEY_THEME_MODE, "dark");
            return 6;
        }
        if (slotIdx == 3) {
            setString(KEY_THEME_MODE, "amoled");
            setBoolean(KEY_DISABLE_HDR, true);
            setBoolean(KEY_BURN_EYE, true);
            setInt(KEY_BURN_EYE_LEVEL, 35);
            setBoolean(KEY_AUDIO_LIMITER, true);
            setInt(KEY_AUDIO_LIMIT_PCT, 55);
            return 6;
        }
        setBoolean(KEY_ZEN_FEED, false);
        setBoolean(KEY_BURN_EYE, false);
        setString(KEY_THEME_PRESET, "pixel");
        setString(KEY_THEME_MODE, "dark");
        return 4;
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

    // ---- HerTok v3.2.1 Plugin, Icon, Safe Login & Stock Reset helpers ----

    public static String getCurrentUid() {
        return getCurUid();
    }

    public static boolean isLiquidGlassActive() {
        ensureInit();
        return "ios_glass".equalsIgnoreCase(sUiStyle)
                || "ios_glass".equalsIgnoreCase(sDesignMode)
                || "ios_split".equalsIgnoreCase(sDesignMode)
                || "glass".equalsIgnoreCase(sDesignMode);
    }

    public static String getAppIconVariant() {
        ensureInit();
        return sAppIconVariant;
    }

    public static void setAppIconVariant(String id) {
        setString(KEY_APP_ICON_VARIANT, (id == null || id.isEmpty()) ? "classic" : id);
    }

    public static String getActiveStylePackId() {
        ensureInit();
        return sActiveStylePack;
    }

    public static void setActiveStylePackId(String id) {
        setString(KEY_ACTIVE_STYLE_PACK, id == null ? "" : id);
    }

    public static String getPluginCatalogUrl() {
        ensureInit();
        return sPluginCatalogUrl;
    }

    public static void setPluginCatalogUrl(String url) {
        setString(KEY_PLUGIN_CATALOG_URL, url == null ? "" : url.trim());
    }

    public static boolean isSafeLoginMode() {
        ensureInit();
        return sSafeLoginMode;
    }

    public static void setUiStyle(String style) {
        String norm = "glass".equalsIgnoreCase(style) ? "ios_glass"
                : ("material".equalsIgnoreCase(style) ? "material_you" : style);
        setString(KEY_UI_STYLE, norm);
    }

    public static void setDesignMode(String mode) {
        String norm = "glass".equalsIgnoreCase(mode) ? "ios_glass"
                : ("material".equalsIgnoreCase(mode) ? "md3" : mode);
        setString(KEY_DESIGN_MODE, norm);
    }

    public static void setGlassAlpha(int pct) {
        setInt(KEY_GLASS_ALPHA, Math.max(20, Math.min(95, pct)));
    }

    public static void setGlassRadiusDp(int dp) {
        setInt(KEY_GLASS_RADIUS, Math.max(8, Math.min(34, dp)));
    }

    /**
     * Resets visual customization, dock, accents, filters, and active plugins back to
     * stock TikTok defaults while automatically backing up the user's setup into Preset Slot #1.
     */
    public static void resetToStockTikTok() {
        ensureInit();
        try {
            savePresetSlot(1, HerLang.tr("Бэкап до сброса", "Pre-reset backup"));
        } catch (Throwable ignored) {
        }
        setBoolean(KEY_NAV_CAPSULE, false);
        setBoolean(KEY_NAV_GLASS, false);
        setBoolean(KEY_LIVE_GLASS, false);
        setBoolean(KEY_TOTAL_GLASS, false);
        setBoolean(KEY_GLASS_TAB_HOME, false);
        setBoolean(KEY_GLASS_TAB_FRIENDS, false);
        setBoolean(KEY_GLASS_TAB_INBOX, false);
        setBoolean(KEY_GLASS_TAB_PROFILE, false);
        setBoolean(KEY_GLASS_SHEETS, false);
        setBoolean(KEY_GLASS_ACTIVE_DROPLET, false);
        setBoolean(KEY_GLASS_FEED_ORBS, false);
        setBoolean(KEY_ACCENT_ENABLED, false);
        setBoolean(KEY_SYS_BARS, false);
        setBoolean(KEY_AD_BLOCK, false);
        setBoolean(KEY_HIDE_LIVE, false);
        setBoolean(KEY_HIDE_PHOTOS, false);
        setBoolean(KEY_HIDE_STORIES, false);
        setBoolean(KEY_HIDE_REPOSTS, false);
        setBoolean(KEY_ZEN_FEED, false);
        setBoolean(KEY_SHOW_DATES, false);
        setBoolean(KEY_HIDE_DIGG, false);
        setBoolean(KEY_HIDE_COMMENT_BTN, false);
        setBoolean(KEY_HIDE_FAV_BTN, false);
        setBoolean(KEY_HIDE_SHARE_BTN, false);
        setBoolean(KEY_FLOATING_TOOL, false);
        setBoolean(KEY_WAVY_SEEK, false);
        setBoolean(KEY_ALWAYS_SEEKBAR, false);
        setBoolean(KEY_AMBIENT_GLOW, false);
        setBoolean(KEY_BURN_EYE, false);
        setBoolean(KEY_CATS_ENABLED, false);
        setBoolean(KEY_PROFILE_BANNER, false);
        setBoolean(KEY_GHOST_READ, false);
        setBoolean(KEY_GHOST_TYPING, false);
        setBoolean(KEY_GHOST_PROFILE, false);
        setBoolean(KEY_GHOST_STORY, false);
        setBoolean(KEY_KEEP_RECALLED, false);
        setString(KEY_TOP_BAR_STYLE, "default");
        setString(KEY_DESIGN_MODE, "minimal");
        setString(KEY_LOADING_STYLE, "tiktok");
        setBoolean(KEY_TOP_HIDE_SHOP, false);
        setBoolean(KEY_TOP_HIDE_EXPLORE, false);
        setBoolean(KEY_TOP_HIDE_FOLLOWING, false);
        setBoolean(KEY_TOP_HIDE_FRIENDS, false);
        setBoolean(KEY_TOP_HIDE_STEM, false);
        setBoolean(KEY_TOP_HIDE_LIVE_BTN, false);
        setBoolean(KEY_TOP_HIDE_SEARCH_BTN, false);
        setBoolean(KEY_TOP_SHOW_DM_BTN, false);
        setBoolean(KEY_BG_AUDIO, false);
        setBoolean(KEY_SHOW_ACCOUNT_AGE, false);
        setBoolean(KEY_PROFILE_HISTORY_BTN, false);
        setBoolean(KEY_PROFILE_ANTHEM_BAR, false);
        setBoolean(KEY_DOCK_DM_TAB, false);
        setString(KEY_AVATAR_SHAPE, "circle");
        setString(KEY_PROF_FRAME, "none");
        setString(KEY_ACTIVE_STYLE_PACK, "");
        setString(KEY_HIDDEN_VIEWS, "[]");
        try {
            xyz.dlz10.hertok.plugins.HerPluginManager.disableAllForStockReset();
        } catch (Throwable ignored) {
        }
        HerNavStyler.refreshActive();
    }
}
