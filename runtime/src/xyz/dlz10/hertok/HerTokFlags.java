/*
 * Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.
 */
package xyz.dlz10.hertok;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import xyz.dlz10.hertok.plugins.HerPluginBus;

/**
 * TikTok 48.0.3 A/B SettingsManager, Experiment Reader, and PlayerSettingService override table.
 * Returns null in O(1) when a key is not explicitly overridden so TikTok's default server logic runs intact.
 */
public final class HerTokFlags {
    private static final String TELEPROMPTER_LIGHT_JSON =
            "{\"support_selfie_light_adjust\":true,\"selfie_fill_light_persist_memory\":true,"
                    + "\"selfie_fill_light_tab_memory\":true,\"selfie_fill_light_shutter_ring_shadow_order_fix\":true,"
                    + "\"lazy_load_flash_front_scene\":true,\"auto_adjust_full_brightness\":true}";

    private static final Set<String> OVERRIDE_KEYS = new HashSet<>(Arrays.asList(
            "enable_normal_splash_ad",
            "enable_normal_splash_ad_ab",
            "splash_ad_enable",
            "enable_live_splash",
            "search_ad_refactor_enable",
            "search_enable_mix_adgap",
            "commerce_enable",
            "profile_left_align",
            "profile_bg_in_allow_list",
            "profile_bg_enable_consumption_group",
            "long_press_speed_up_lock",
            "audio_comment_publish",
            "comment_multi_photo_group",
            "tt_comment_repost",
            "tt_comment_repost_interaction",
            "tt_audio_comment_repost",
            "enable_self_repost",
            "comment_auto_translation_enabled",
            "comment_auto_translation_display_button_under_dnt",
            "comment_auto_translation_consumer_style",
            "comment_auto_translation_creator_style",
            "tt_comment_auto_translation_v2",
            "studio_publish_limit_hashtag_switch",
            "camera_teleprompter_mode",
            "circle_search_block",
            "studio_selfie_fill_light_config",
            "dm_voice_call_private_chat",
            "force_disable_voice_call_android",
            "im_voice_call_kit_compatible_mode",
            "im_voice_message",
            "im_voice_message_transcript",
            "im_voice_message_transcript_highlight",
            "im_voice_streaming_playback_enable",
            "im_enable_group_invite_entry",
            "im_enable_qr_code_create_group",
            "im_enable_related_friends_in_create_group_chat_panel",
            "im_expand_read_receipt_to_group_chat",
            "im_expand_typing_indicator_to_group_chat",
            "im_game_challenge_group_chat",
            "im_group_invite_card_join_button_title_enabled",
            "im_guide_share_video_when_create_group",
            "im_camera_in_group_chat",
            "im_typing_indicator_bubble_group_chat",
            "im_group_max_members",
            "im_group_chat_config",
            "account_login_signup_unification_experiment_new",
            "account_login_signup_unification_experiment_did",
            "google_one_tap_login_opt"
    ));

    private static final String GROUP_CHAT_CONFIG_JSON =
            "{\"group_member_limit\":{\"default\":100,\"fan_group\":300,\"campus_group\":300},"
                    + "\"group_number_limit\":{\"default\":2147483647,\"fan_group\":50,\"campus_group\":20},"
                    + "\"group_admin_limit\":{\"default\":10,\"fan_group\":10,\"campus_group\":10}}";

    private static final ConcurrentHashMap<String, Object> BUILT_OBJECTS = new ConcurrentHashMap<>();
    private static volatile Object sGson;
    private static volatile Method sGsonFromJson;

    private HerTokFlags() {}

    public static Object resolveOverride(String key) {
        if (key == null) return null;
        if (HerPluginBus.hasActivePlugins()) {
            Object pluginVal = HerPluginBus.dispatchFlag(key);
            if (pluginVal != null) return pluginVal;
        }
        if (!OVERRIDE_KEYS.contains(key)) return null;

        // 0. Hardened Google Login: disable OneTap/Passkey unification path that breaks on re-signed APK
        if (HerTokConfig.isGoogleAuthFallback()) {
            if ("account_login_signup_unification_experiment_new".equals(key)
                    || "account_login_signup_unification_experiment_did".equals(key)
                    || "google_one_tap_login_opt".equals(key)) {
                return 0;
            }
        }

        // 1. Splash, Search & Commerce ad suppression
        if (HerTokConfig.isAdBlockEnabled()) {
            if ("enable_normal_splash_ad".equals(key)
                    || "enable_normal_splash_ad_ab".equals(key)
                    || "splash_ad_enable".equals(key)
                    || "enable_live_splash".equals(key)
                    || "search_ad_refactor_enable".equals(key)
                    || "search_enable_mix_adgap".equals(key)
                    || "commerce_enable".equals(key)) {
                return Boolean.FALSE;
            }
        }

        // 2. Modern left-aligned profile & banner unlocks
        if ("profile_left_align".equals(key)) {
            return HerTokConfig.isNewProfile() ? 1 : 0;
        }
        if ("profile_bg_in_allow_list".equals(key) || "profile_bg_enable_consumption_group".equals(key)) {
            return HerTokConfig.isProfileBanner() ? 1 : null;
        }

        // 3. Playback long-press 2x speed lock
        if ("long_press_speed_up_lock".equals(key)) {
            return HerTokConfig.isSpeedLock() ? 1 : 0;
        }

        // 4. Comments upgrades: voice, multi-photo, repost, auto-translate
        if ("audio_comment_publish".equals(key)) {
            return HerTokConfig.isVoiceComments() ? 1 : null;
        }
        if ("comment_multi_photo_group".equals(key)) {
            return HerTokConfig.isCommentPhotos() ? 2 : null;
        }
        if ("tt_comment_repost".equals(key)
                || "tt_comment_repost_interaction".equals(key)
                || "tt_audio_comment_repost".equals(key)) {
            return HerTokConfig.isCommentRepost() ? 1 : null;
        }
        if ("enable_self_repost".equals(key)) {
            return HerTokConfig.isSelfRepost() ? 1 : null;
        }
        if ("comment_auto_translation_enabled".equals(key)
                || "comment_auto_translation_display_button_under_dnt".equals(key)) {
            return HerTokConfig.isTranslateComments() ? 1 : null;
        }
        if ("comment_auto_translation_consumer_style".equals(key)
                || "comment_auto_translation_creator_style".equals(key)) {
            return HerTokConfig.isTranslateComments() ? 2 : null;
        }
        if ("tt_comment_auto_translation_v2".equals(key)) {
            return HerTokConfig.isTranslateComments() ? 0 : null;
        }

        // 5. Creation & General UX improvements
        if ("studio_publish_limit_hashtag_switch".equals(key)) {
            return HerTokConfig.isHashtagsUnlimited() ? 0 : null;
        }
        if ("camera_teleprompter_mode".equals(key)) {
            return 1;
        }
        if ("circle_search_block".equals(key)) {
            return 0;
        }
        if ("studio_selfie_fill_light_config".equals(key)) {
            return TELEPROMPTER_LIGHT_JSON;
        }
        if (HerTokConfig.isUnlockCallsAndGroups()) {
            if ("dm_voice_call_private_chat".equals(key)) return 1;
            if ("force_disable_voice_call_android".equals(key)) return 0;
            if ("im_group_max_members".equals(key)) return 100;
            if ("im_group_chat_config".equals(key)) return GROUP_CHAT_CONFIG_JSON;
            if ("im_voice_call_kit_compatible_mode".equals(key)
                    || "im_voice_message".equals(key)
                    || "im_voice_message_transcript".equals(key)
                    || "im_voice_message_transcript_highlight".equals(key)
                    || "im_voice_streaming_playback_enable".equals(key)
                    || "im_enable_group_invite_entry".equals(key)
                    || "im_enable_qr_code_create_group".equals(key)
                    || "im_enable_related_friends_in_create_group_chat_panel".equals(key)
                    || "im_expand_read_receipt_to_group_chat".equals(key)
                    || "im_expand_typing_indicator_to_group_chat".equals(key)
                    || "im_game_challenge_group_chat".equals(key)
                    || "im_group_invite_card_join_button_title_enabled".equals(key)
                    || "im_guide_share_video_when_create_group".equals(key)
                    || "im_camera_in_group_chat".equals(key)
                    || "im_typing_indicator_bubble_group_chat".equals(key)) {
                return Boolean.TRUE;
            }
        }

        return null;
    }

    /**
     * PlayerSettingService (LX/0nY8;->LIZ) override: disables SurfaceControl composition when live glass
     * backdrop is active so video frames remain capturable behind frosted bottom bars.
     */
    public static Object resolvePlayerFlag(String key, Type type) {
        try {
            if ("surfaceview_use_surface_control".equals(key) && isGlassVideoCaptureActive()) {
                return Boolean.FALSE;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public static boolean isGlassVideoCaptureActive() {
        if (HerTokConfig.isWeakPhoneMode()) return false;
        if (HerTokConfig.isAmbientGlow()) return true;
        if (!HerTokConfig.isLiveGlass()) return false;
        if (!HerTokConfig.isGlassTabHomeEnabled() && !HerTokConfig.isGlassTabFriendsEnabled()) return false;
        if (HerTokConfig.isLiquidGlassActive()) return true;
        String mode = HerTokConfig.getDesignMode();
        return "glass".equalsIgnoreCase(mode) || "ios_glass".equalsIgnoreCase(mode)
                || "ios_split".equalsIgnoreCase(mode) || "fluent".equalsIgnoreCase(mode)
                || HerTokConfig.isNavGlass();
    }

    public static Boolean getBooleanOverride(String key) {
        Object val = resolveOverride(key);
        if (val instanceof Boolean) return (Boolean) val;
        if (val instanceof Number) return ((Number) val).intValue() != 0;
        return null;
    }

    public static Integer getIntOverride(String key) {
        Object val = resolveOverride(key);
        if (val instanceof Number) return ((Number) val).intValue();
        if (val instanceof Boolean) return ((Boolean) val) ? 1 : 0;
        return null;
    }

    public static Long getLongOverride(String key) {
        Object val = resolveOverride(key);
        if (val instanceof Number) return ((Number) val).longValue();
        if (val instanceof Boolean) return ((Boolean) val) ? 1L : 0L;
        return null;
    }

    public static Float getFloatOverride(String key) {
        Object val = resolveOverride(key);
        if (val instanceof Number) return ((Number) val).floatValue();
        return null;
    }

    public static Double getDoubleOverride(String key) {
        Object val = resolveOverride(key);
        if (val instanceof Number) return ((Number) val).doubleValue();
        return null;
    }

    public static String getStringOverride(String key) {
        Object val = resolveOverride(key);
        return val instanceof String ? (String) val : null;
    }

    public static Object getObjectOverride(String key, Class<?> expectedType) {
        Object val = resolveOverride(key);
        if (val == null || expectedType == null) return null;
        if (expectedType.isInstance(val)) return val;
        if (!(val instanceof String) || String.class == expectedType) return null;

        String cacheKey = key + ":" + expectedType.getName();
        Object cached = BUILT_OBJECTS.get(cacheKey);
        if (cached != null) return cached;

        try {
            Object built = decodeNativeJson((String) val, expectedType);
            if (built != null && expectedType.isInstance(built)) {
                BUILT_OBJECTS.putIfAbsent(cacheKey, built);
                return built;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object decodeNativeJson(String json, Class<?> type) throws Exception {
        if (sGson == null || sGsonFromJson == null) {
            synchronized (HerTokFlags.class) {
                if (sGson == null || sGsonFromJson == null) {
                    Class<?> gsonCls = Class.forName("com.google.gson.Gson");
                    Object inst = gsonCls.getConstructor().newInstance();
                    Method fromJson = null;
                    try {
                        Method m = gsonCls.getMethod("fromJson", String.class, Class.class);
                        if (m.getReturnType() == Object.class) fromJson = m;
                    } catch (NoSuchMethodException ignored) {
                    }
                    if (fromJson == null) {
                        for (Method c : gsonCls.getMethods()) {
                            if (Modifier.isStatic(c.getModifiers()) || c.getReturnType() != Object.class) continue;
                            Class<?>[] pt = c.getParameterTypes();
                            if (pt.length == 2 && pt[0] == String.class && pt[1] == Class.class) {
                                fromJson = c;
                                break;
                            }
                        }
                    }
                    if (fromJson == null) return null;
                    sGson = inst;
                    sGsonFromJson = fromJson;
                }
            }
        }
        return sGsonFromJson.invoke(sGson, json, type);
    }
}
