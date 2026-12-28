# Copyright (c) 2026 HerMax (@dlz10.xyz) — HerTok.

"""Selective DEX scanner and Baksmali/Smali hook injector for TikTok 48.0.3."""

from __future__ import annotations

from concurrent.futures import ThreadPoolExecutor, as_completed
from dataclasses import dataclass
import hashlib
import json
from pathlib import Path
import re
import shutil
import struct
import subprocess
import tempfile
import zipfile

HERTOK_HOOKS_DESC = "Lxyz/dlz10/hertok/HerTokHooks;"
HERTOK_FLAGS_DESC = "Lxyz/dlz10/hertok/HerTokFlags;"

TELEPHONY_DESC = "Landroid/telephony/TelephonyManager;"
SUBSCRIPTION_DESC = "Landroid/telephony/SubscriptionManager;"
CLIPBOARD_DESC = "Landroid/content/ClipboardManager;"
SETTINGS_MGR_DESC = "Lcom/bytedance/ies/abmock/SettingsManager;"
EXP_READER_DESC = "LX/07Tq;"

TELEPHONY_METHODS = (
    "getSimCountryIso",
    "getNetworkCountryIso",
    "getSimOperator",
    "getNetworkOperator",
    "getSimOperatorName",
    "getNetworkOperatorName",
    "getSimState",
    "hasIccCard",
    "isNetworkRoaming",
    "getSimCarrierId",
    "getPhoneCount",
    "getActiveModemCount",
    "getPhoneType",
    "createForSubscriptionId",
)

SUBSCRIPTION_STATIC_METHODS = (
    "getDefaultDataSubscriptionId",
    "getActiveDataSubscriptionId",
    "getDefaultVoiceSubscriptionId",
    "getDefaultSmsSubscriptionId",
)

MODEL_TARGET_CLASSES = {
    SETTINGS_MGR_DESC: "settings_manager",
    EXP_READER_DESC: "exp_reader",
    "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;": "feed_item_list",
    "Lcom/ss/android/ugc/aweme/feed/model/ACLCommonShare;": "acl_common_share",
    "Lcom/ss/android/ugc/aweme/feed/model/Video;": "video",
    "Lcom/ss/android/ugc/aweme/feed/model/Aweme;": "aweme",
    "Lcom/ss/android/ugc/aweme/profile/model/User;": "user",
    "Lcom/ss/android/ugc/aweme/music/model/Music;": "music",
    "Lcom/ss/android/ugc/aweme/comment/model/CommentImageStruct;": "comment_image",
    "Lcom/ss/android/ugc/aweme/feed/controller/PlayerController;": "player_controller",
    "Lcom/ss/android/ugc/aweme/unifiedauth/push/UniAuthGuidePopupServiceImpl;": "push_guide",
    "Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;": "author_date",
    "Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;": "post_date",
    "Lcom/ss/android/ugc/aweme/feed/assem/digg/VideoDiggAssem;": "rail_digg",
    "Lcom/ss/android/ugc/aweme/feed/assem/videocomment/VideoCommentAssem;": "rail_comment",
    "Lcom/ss/android/ugc/aweme/feed/favorite/VideoFavoriteAssem;": "rail_favorite",
    "Lcom/ss/android/ugc/aweme/feed/assem/share/VideoShareAssem;": "rail_share",
    "Lcom/ss/android/ugc/aweme/base/widget/FixedRatioFrameLayout;": "card_corners",
    "Lcom/ss/android/ugc/aweme/feed/longvideo/edgespeedup/EdgeSpeedupAssem;": "edge_speedup",
    "Lcom/ss/android/ugc/aweme/video/simplayer/PlayerConfigImpl;": "player_config",
    "Lcom/ss/android/ugc/aweme/video/simplayer/PlayerSettingServiceImpl;": "player_settings",
    "LX/06of;": "player_view_config",
    "LX/04w7;": "account_impl",
    "LX/06Qw;": "custom_seekbar",
    "Lcom/ss/android/ugc/aweme/commentv2/commentlist/powercell/BaseCommentCell;": "comment_cell",
    "Lcom/ss/android/ugc/aweme/im/streak/impl/StreakService;": "streak_service",
    "Lcom/ss/android/ugc/aweme/im/typingindicator/timer/TypingStatusSenderTimer;": "ghost_typing",
    "LX/0GLH;": "ghost_read",
    "LX/0ome;": "ghost_read",
    "LX/0owE;": "ghost_recall",
    "LX/0ouo;": "ghost_ext_recall",
    "LX/0GIl;": "ghost_recall_db",
    "Lcom/ss/android/ugc/profile/platform/base/viewmodel/ProfilePlatformViewModel;": "ghost_profile",
    "Lcom/ss/android/ugc/aweme/feed/api/AwemeStatsApi;": "ghost_story",
    "LX/0Exa;": "im_msg_dao",
    "Lcom/bytedance/tux/icon/TuxIconView;": "tux_icon_accent",
    "Lcom/bytedance/lobby/google/GoogleAuth;": "google_auth",
    "Lcom/bytedance/tux/input/TuxTextView;": "tux_text_view",
    "Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;": "user_profile_info",
    "Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;": "im_user",
    "Lcom/ss/android/ugc/aweme/im/common/model/BaseContact;": "base_contact",
    "LX/1V5c;": "download_factory",
    "Lcom/ss/android/ugc/trill/download/configuration/AwemeVideoDownloadConfiguration;": "download_config",
    "Lcom/ss/android/ugc/trill/download/configuration/IMPrivateVideoDownloadConfiguration;": "download_config",
    "LX/07cD;": "avatar_shape",
    "LX/0OUy;": "avatar_shape",
    "LX/08mU;": "avatar_shape",
    "LX/09BH;": "avatar_shape",
    "Lcom/ss/android/ugc/aweme/setting/ui/rvmpcompose/SettingsComposeRvmpFragment;": "settings_entry",
    "LX/0BAe;": "feed_double_tap",
    "LX/1NGR;": "feed_double_tap",
    "LX/1IQd;": "feed_double_tap",
    "LX/1IQf;": "feed_double_tap",
    "Lcom/ss/android/ugc/feed/platform/panel/digg/DiggPanelComponent;": "feed_double_tap",
    "LX/02xP;": "tux_color_resolver",
    "Lcom/bytedance/tux/drawable/TuxIconDrawable;": "tux_icon_drawable",
    "Lcom/bytedance/tux/tag/TuxTag;": "tux_tag_accent",
    "LX/08uT;": "digg_heart_drawable",
    "LX/01e3;": "lottie_accent",
    "Lcom/ss/android/ugc/profile/business/ur/nickname/ProfileInfoNicknameProtocol;": "profile_nickname",
    "Lcom/ss/android/ugc/profile/business/ur/nickname/ProfileInfoOtherNicknameProtocol;": "profile_nickname",
    "Lcom/ss/android/ugc/profile/business/ur/ProfileNavbarNickNameProtocol;": "profile_nickname",
    "Lcom/ss/android/ugc/profile/business/ur/ProfileNavbarOtherNicknameProtocol;": "profile_nickname",
    "Lcom/ss/android/ugc/profile/business/ur/platform/AccountUserNameProtocol;": "profile_nickname",
    "LX/0GEh;": "group_chat_gate",
    "LX/0GTj;": "group_entrance_repo",
    "Lcom/ss/android/ugc/aweme/im/saas/host/impl/feature/privacy/IMPrivacySettingsImpl;": "im_privacy_settings",
    "Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUserBizInfo;": "im_user_biz_info",
    "LX/0IA4;": "im_conv_feature_proto",
    "LX/090B;": "profile_post_api",
    "LX/091S;": "profile_cache_consumer",
    "LX/0PNY;": "profile_aweme_model",
    "Lcom/ss/android/ugc/profile/platform/business/header/business/bio/container/ProfileHeaderBioBaseComponent;": "profile_bio",
    "Lcom/ss/android/ugc/aweme/homepage/ui/view/tab/top/MainTabStrip;": "top_tab_strip",
    "LX/0je4;": "profile_sort_popup",
    "LX/07SV;": "loading_dual_ball",
    "Lcom/ss/android/ugc/tools/view/widget/DoubleColorBallAnimationView;": "loading_dual_ball",
    "Lcom/bytedance/tux/status/loading/TuxSpinner;": "loading_tux_spinner",
    "Lcom/ss/android/ugc/aweme/im/sdk/chat/messagelist/skeleton/cell/IMSkeletonLayoutReusedUISlotAssem;": "im_chat_bubble",
    "Lcom/ss/android/ugc/aweme/im/sdk/chat/messagelist/skeleton/cell/SkeletonLayoutReusedUISlotAssem;": "im_chat_bubble",
}

TARGET_FIELDS = {
    ("Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;", "items"),
    ("Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;", "mItems"),
    ("Lcom/ss/android/ugc/aweme/feed/model/VideoControl;", "allowDownload"),
    ("Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;", "ownerWatermarkImage"),
    ("Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;", "userWatermarkImage"),
    ("Lcom/ss/android/ugc/aweme/profile/model/User;", "nickname"),
    ("Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;", "nickname"),
}

_TEXTVIEW_SETTEXT_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/widget/TextView;->"
    r"setText\((Ljava/lang/CharSequence;(?:Landroid/widget/TextView\$BufferType;)?)\)V\s*$"
)

_TELEPHONY_INVOKE_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/telephony/TelephonyManager;->"
    r"(getSimCountryIso|getNetworkCountryIso|getSimOperator|getNetworkOperator|"
    r"getSimOperatorName|getNetworkOperatorName|getSimState|hasIccCard|isNetworkRoaming|"
    r"getSimCarrierId|getPhoneCount|getActiveModemCount|getPhoneType|createForSubscriptionId)\((I?)\)([^\s]+)\s*$"
)
_AWEME_DESC_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+"
    r"Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getDesc\(\)Ljava/lang/String;\s*$"
)
_CMT_LONG_CLICK_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+"
    r"Landroid/view/View;->setOnLongClickListener\(Landroid/view/View\$OnLongClickListener;\)V\s*$"
)
_PV_SGET_RE = re.compile(
    r"^(\s*)sget-object\s+([vp]\d+),\s+"
    r"Lcom/ss/android/ugc/profile/business/ci/viewer/api/ProfileViewerApiService;->LIZIZ:"
    r"Lcom/ss/android/ugc/profile/business/ci/viewer/api/ProfileViewerApiService;\s*$"
)
_PINK_HEX_LITERALS = (
    "-0x1d3ab",
    "-0xc4a4",
    "-0xb3c6",
    "-0xe89c",
    "-0xffb1",
    "-0xd2ab",
    "-0x15d7b2",
)
_PINK_CONST_RE = re.compile(
    r"^(\s*)const\s+([vp]\d+),\s+(?:-0x1d3ab|-0xc4a4|-0xb3c6|-0xe89c|-0xffb1|-0xd2ab|-0x15d7b2)\s*$"
)
_PINK_LE_PATTERNS = (
    b"\x55\x2c\xfe\xff",
    b"\x5c\x3b\xff\xff",
    b"\x3a\x4c\xff\xff",
    b"\x64\x17\xff\xff",
    b"\x4f\x00\xff\xff",
    b"\x55\x2d\xff\xff",
    b"\x4e\x28\xea\xff",
)
_CSL_VALUE_OF_RE = re.compile(
    r"^(\s*)invoke-static(/range)?\s+\{([^}]+)\},\s+"
    r"Landroid/content/res/ColorStateList;->valueOf\(I\)Landroid/content/res/ColorStateList;\s*$"
)
_SUB_STATIC_RE = re.compile(
    r"^(\s*)invoke-static\s+\{\},\s+Landroid/telephony/SubscriptionManager;->"
    r"(getDefaultDataSubscriptionId|getActiveDataSubscriptionId|"
    r"getDefaultVoiceSubscriptionId|getDefaultSmsSubscriptionId)\(\)I\s*$"
)
_SUB_INFO_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/telephony/SubscriptionManager;->"
    r"getActiveSubscriptionInfoCount\(\)I\s*$"
)
_CLIPBOARD_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/content/ClipboardManager;->"
    r"setPrimaryClip\(Landroid/content/ClipData;\)V\s*$"
)
_CTX_GET_STRING_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/content/Context;->"
    r"getString\(I\)Ljava/lang/String;\s*$"
)
_LOGO_DRAW_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/graphics/Canvas;->"
    r"drawBitmap\(Landroid/graphics/Bitmap;FFLandroid/graphics/Paint;\)V\s*$"
)
_IGET_RE = re.compile(
    r"^(\s*)iget-object\s+([vp]\d+),\s+([vp]\d+),\s+([^->]+)->([^:]+):([^\s]+)\s*$"
)
_RETURN_RE = re.compile(r"^(\s*)(return(?:-object|-void)?)(?:\s+([vp]\d+))?\s*$")
_REGISTERS_RE = re.compile(r"^\s*\.registers\s+(\d+)\s*$")
_METHOD_SIG_RE = re.compile(r"^\.method\s+([^\(]+)\(([^)]*)\)([^\s]+)\s*$")


@dataclass
class DexPatchReport:
    """Summary of hooked classes and methods across modified DEX entries."""

    modified_dexes: list[str]
    hook_counts: dict[str, int]


def _read_uleb128(data: bytes, pos: int) -> tuple[int, int]:
    value = 0
    shift = 0
    while True:
        byte = data[pos]
        pos += 1
        value |= (byte & 0x7F) << shift
        if not (byte & 0x80):
            return value, pos
        shift += 7


def _split_descriptor_params(desc_params: str) -> list[str]:
    out: list[str] = []
    i = 0
    while i < len(desc_params):
        start = i
        while i < len(desc_params) and desc_params[i] == "[":
            i += 1
        if i < len(desc_params) and desc_params[i] == "L":
            end = desc_params.index(";", i) + 1
            out.append(desc_params[start:end])
            i = end
        else:
            out.append(desc_params[start : i + 1])
            i += 1
    return out


def inspect_dex_targets(dex_bytes: bytes) -> dict[str, object]:
    """Scan DEX class defs, field opcodes, and framework call opcodes cleanly."""
    result: dict[str, object] = {
        "models": [],
        "has_logo_anchor": b"[tiktok_logo]" in dex_bytes,
        "has_fields": False,
        "has_telephony": False,
        "has_subscription": False,
        "has_clipboard": False,
        "has_pink_literal": any(p in dex_bytes for p in _PINK_LE_PATTERNS),
        "has_texture_defs": False,
        "has_textview_settext": False,
    }
    if len(dex_bytes) < 0x70 or dex_bytes[:4] != b"dex\n":
        return result

    (
        s_sz,
        s_off,
        t_sz,
        t_off,
        _p_sz,
        _p_off,
        f_sz,
        f_off,
        m_sz,
        m_off,
        c_sz,
        c_off,
    ) = struct.unpack_from("<12I", dex_bytes, 0x38)

    s_offs = struct.unpack_from(f"<{s_sz}I", dex_bytes, s_off)
    t_s = struct.unpack_from(f"<{t_sz}I", dex_bytes, t_off)

    def get_str(idx: int) -> str:
        _, p = _read_uleb128(dex_bytes, s_offs[idx])
        end = dex_bytes.index(0, p)
        return dex_bytes[p:end].decode("utf-8", errors="replace")

    needed_models = set(MODEL_TARGET_CLASSES.keys())
    if any(k.encode("ascii") in dex_bytes for k in needed_models):
        found_models: list[str] = []
        for ci in range(c_sz):
            t_idx = struct.unpack_from("<I", dex_bytes, c_off + ci * 32)[0]
            desc = get_str(t_s[t_idx])
            if desc in needed_models:
                found_models.append(desc)
        result["models"] = found_models

    # Pre-index target field_ids and method_ids for fast code_item opcode scan
    watch_fids: set[int] = set()
    if any(c.encode("ascii") in dex_bytes for c, _f in TARGET_FIELDS):
        for fi in range(f_sz):
            ci, _ti, ni = struct.unpack_from("<HHI", dex_bytes, f_off + fi * 8)
            if (get_str(t_s[ci]), get_str(ni)) in TARGET_FIELDS:
                watch_fids.add(fi)

    tel_mids: set[int] = set()
    sub_mids: set[int] = set()
    clip_mids: set[int] = set()
    tex_mids: set[int] = set()
    tv_mids: set[int] = set()

    has_tel_str = TELEPHONY_DESC.encode("ascii") in dex_bytes
    has_sub_str = SUBSCRIPTION_DESC.encode("ascii") in dex_bytes
    has_clip_str = CLIPBOARD_DESC.encode("ascii") in dex_bytes and b"setPrimaryClip" in dex_bytes
    has_tex_str = b"onSurfaceTextureUpdated" in dex_bytes
    has_tv_str = b"Landroid/widget/TextView;" in dex_bytes and b"setText" in dex_bytes

    if has_tel_str or has_sub_str or has_clip_str or has_tex_str or has_tv_str:
        tel_names = set(TELEPHONY_METHODS)
        sub_names = set(SUBSCRIPTION_STATIC_METHODS) | {"getActiveSubscriptionInfoCount"}
        for mi in range(m_sz):
            ci, _pi, ni = struct.unpack_from("<HHI", dex_bytes, m_off + mi * 8)
            cls_name = get_str(t_s[ci])
            mname = get_str(ni)
            if cls_name == TELEPHONY_DESC and mname in tel_names:
                tel_mids.add(mi)
            elif cls_name == SUBSCRIPTION_DESC and mname in sub_names:
                sub_mids.add(mi)
            elif cls_name == CLIPBOARD_DESC and mname == "setPrimaryClip":
                clip_mids.add(mi)
            elif cls_name == "Landroid/widget/TextView;" and mname == "setText":
                tv_mids.add(mi)
            if has_tex_str and mname == "onSurfaceTextureUpdated":
                tex_mids.add(mi)

    if watch_fids or tel_mids or sub_mids or clip_mids or tex_mids or tv_mids:
        watch_mids = tel_mids | sub_mids | clip_mids | tv_mids
        for ci in range(c_sz):
            cdo = struct.unpack_from("<I", dex_bytes, c_off + ci * 32 + 24)[0]
            if not cdo:
                continue
            p = cdo
            sf, p = _read_uleb128(dex_bytes, p)
            if_, p = _read_uleb128(dex_bytes, p)
            dm, p = _read_uleb128(dex_bytes, p)
            vm, p = _read_uleb128(dex_bytes, p)
            for _ in range(sf + if_):
                _, p = _read_uleb128(dex_bytes, p)
                _, p = _read_uleb128(dex_bytes, p)
            mid = 0
            for idx in range(dm + vm):
                if idx == dm:
                    mid = 0
                delta, p = _read_uleb128(dex_bytes, p)
                mid += delta
                _, p = _read_uleb128(dex_bytes, p)
                co, p = _read_uleb128(dex_bytes, p)
                if not co:
                    continue
                if tex_mids and mid in tex_mids:
                    result["has_texture_defs"] = True
                isz = struct.unpack_from("<I", dex_bytes, co + 12)[0]
                cb = dex_bytes[co + 16 : co + 16 + isz * 2]
                for pc in range(0, len(cb) - 3, 2):
                    op = cb[pc]
                    if watch_fids and op == 0x54:
                        if struct.unpack_from("<H", cb, pc + 2)[0] in watch_fids:
                            result["has_fields"] = True
                    elif watch_mids and op in (0x6E, 0x6F, 0x70, 0x71, 0x72, 0x74, 0x75, 0x76, 0x77, 0x78) and pc <= len(cb) - 6:
                        idx2 = struct.unpack_from("<H", cb, pc + 2)[0]
                        if idx2 in tel_mids:
                            result["has_telephony"] = True
                        elif idx2 in sub_mids:
                            result["has_subscription"] = True
                        elif idx2 in clip_mids:
                            result["has_clipboard"] = True
                        elif idx2 in tv_mids and op in (0x6E, 0x74):
                            result["has_textview_settext"] = True
    return result


def patch_smali_directory(smali_dir: Path, targets: dict[str, object]) -> dict[str, int]:
    """Apply all matching bytecode hooks inside a disassembled DEX folder."""
    counts: dict[str, int] = {
        "flags_ab": 0,
        "feed_filter": 0,
        "feed_fields": 0,
        "acl_unlock": 0,
        "user_unlock": 0,
        "video_streams": 0,
        "music_unlock": 0,
        "photo_watermark": 0,
        "comment_watermark": 0,
        "telephony_region": 0,
        "subscription_region": 0,
        "share_links": 0,
        "player_autoscroll": 0,
        "push_suppress": 0,
        "desc_dates": 0,
        "feed_rail": 0,
        "card_corners": 0,
        "edge_speedup": 0,
        "player_config": 0,
        "custom_seekbar": 0,
        "comment_cell": 0,
        "streaks": 0,
        "ghost_privacy": 0,
        "accent": 0,
        "google_auth": 0,
        "glass_video": 0,
        "account_info": 0,
        "badges": 0,
        "im_inner_push_fix": 0,
        "dl_watermark": 0,
        "avatar_shape": 0,
        "settings_entry": 0,
        "double_tap_seek": 0,
        "unlock_calls_groups": 0,
        "profile_feed_guard": 0,
        "profile_bio": 0,
        "top_tab_strip": 0,
        "profile_sort_popup": 0,
        "im_msg_dao": 0,
        "loading_view": 0,
        "im_chat_bubble": 0,
    }

    # 1. Defining model & A/B flag classes
    for desc in targets.get("models", []):  # type: ignore[union-attr]
        sp = _resolve_smali_path(smali_dir, desc)
        if sp is None:
            continue
        raw = sp.read_text(encoding="utf-8")
        role = MODEL_TARGET_CLASSES[desc]
        patched = raw
        if role == "settings_manager":
            patched, n = patch_settings_manager_smali(raw)
            counts["flags_ab"] += n
        elif role == "exp_reader":
            patched, n = patch_experiment_reader_smali(raw)
            counts["flags_ab"] += n
        elif role == "feed_item_list":
            patched, n = patch_feed_item_list_smali(raw)
            counts["feed_filter"] += n
        elif role == "acl_common_share":
            patched, n = patch_acl_common_share_smali(raw)
            counts["acl_unlock"] += n
        elif role == "user":
            patched, n = patch_user_smali(raw)
            counts["user_unlock"] += n
        elif role == "aweme":
            patched, n = patch_aweme_smali(raw)
            counts["user_unlock"] += n
        elif role == "video":
            patched, n = patch_video_smali(raw)
            counts["video_streams"] += n
        elif role == "music":
            patched, n = patch_music_smali(raw)
            counts["music_unlock"] += n
        elif role == "comment_image":
            patched, n = patch_comment_image_smali(raw)
            counts["comment_watermark"] += n
        elif role == "player_controller":
            patched, n = patch_player_controller_smali(raw)
            counts["player_autoscroll"] += n
        elif role == "push_guide":
            patched, n = patch_push_guide_smali(raw)
            counts["push_suppress"] += n
        elif role == "author_date":
            patched, n = patch_author_date_smali(raw)
            counts["desc_dates"] += n
        elif role == "post_date":
            patched, n = patch_post_date_smali(raw)
            counts["desc_dates"] += n
        elif role == "rail_digg":
            patched, n = patch_rail_digg_smali(raw)
            counts["feed_rail"] += n
        elif role == "rail_comment":
            patched, n = patch_rail_assem_smali(raw, "bindRailComment")
            counts["feed_rail"] += n
        elif role == "rail_favorite":
            patched, n = patch_rail_assem_smali(raw, "bindRailFavorite")
            counts["feed_rail"] += n
        elif role == "rail_share":
            patched, n = patch_rail_assem_smali(raw, "bindRailShare")
            counts["feed_rail"] += n
        elif role == "card_corners":
            patched, n = patch_card_corners_smali(raw)
            counts["card_corners"] += n
        elif role == "edge_speedup":
            patched, n = patch_edge_speedup_smali(raw)
            counts["edge_speedup"] += n
        elif role == "player_config":
            patched, n = patch_player_config_smali(raw)
            counts["player_config"] += n
        elif role == "player_settings":
            patched, n = patch_player_settings_smali(raw)
            counts["glass_video"] += n
        elif role == "player_view_config":
            patched, n = patch_player_view_config_smali(raw)
            counts["glass_video"] += n
        elif role == "account_impl":
            patched, n = patch_account_impl_smali(raw)
            counts["account_info"] += n
        elif role == "custom_seekbar":
            patched, n = patch_custom_seekbar_smali(raw)
            counts["custom_seekbar"] += n
        elif role == "comment_cell":
            patched, n = patch_comment_cell_smali(raw)
            counts["comment_cell"] += n
        elif role == "streak_service":
            patched, n = patch_streak_service_smali(raw)
            counts["streaks"] += n
        elif role == "ghost_typing":
            patched, n = patch_ghost_typing_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_read":
            patched, n = patch_ghost_read_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_recall":
            patched, n = patch_ghost_recall_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_ext_recall":
            patched, n = patch_ghost_ext_recall_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_recall_db":
            patched, n = patch_ghost_recall_db_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_profile":
            patched, n = patch_ghost_profile_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "ghost_story":
            patched, n = patch_ghost_story_smali(raw)
            counts["ghost_privacy"] += n
        elif role == "im_msg_dao":
            patched, n = patch_im_msg_dao_smali(raw)
            counts["im_msg_dao"] += n
        elif role == "tux_icon_accent":
            patched, n = patch_tux_icon_accent_smali(raw)
            counts["accent"] += n
        elif role == "google_auth":
            patched, n = patch_google_auth_smali(raw)
            counts["google_auth"] += n
        elif role == "tux_text_view":
            patched, n = patch_tux_text_view_smali(raw)
            counts["badges"] += n
        elif role == "user_profile_info":
            patched, n = patch_user_profile_info_smali(raw)
            counts["badges"] += n
        elif role in ("im_user", "base_contact"):
            patched, n = patch_im_contact_smali(raw)
            counts["badges"] += n
        elif role == "im_inner_push_fix":
            patched, n = patch_im_inner_push_smali(raw)
            counts["im_inner_push_fix"] += n
        elif role == "download_factory":
            patched, n = patch_download_factory_smali(raw)
            counts["dl_watermark"] += n
        elif role == "download_config":
            patched, n = patch_download_config_smali(raw)
            counts["dl_watermark"] += n
        elif role == "avatar_shape":
            patched, n = patch_avatar_shape_smali(raw)
            counts["avatar_shape"] += n
        elif role == "settings_entry":
            patched, n = patch_settings_entry_smali(raw)
            counts["settings_entry"] += n
        elif role == "feed_double_tap":
            patched, n = patch_feed_double_tap_smali(raw)
            counts["double_tap_seek"] += n
        elif role == "tux_color_resolver":
            patched, n = patch_tux_color_resolver_smali(raw)
            counts["accent"] += n
        elif role == "tux_icon_drawable":
            patched, n = patch_tux_icon_drawable_smali(raw)
            counts["accent"] += n
        elif role == "tux_tag_accent":
            patched, n = patch_tux_tag_accent_smali(raw)
            counts["accent"] += n
        elif role == "digg_heart_drawable":
            patched, n = patch_digg_heart_drawable_smali(raw)
            counts["accent"] += n
        elif role == "lottie_accent":
            patched, n = patch_lottie_accent_smali(raw)
            counts["accent"] += n
        elif role == "profile_nickname":
            patched, n = patch_profile_nickname_smali(raw)
            counts["badges"] += n
        elif role == "group_chat_gate":
            patched, n = patch_group_chat_gate_smali(raw)
            counts["unlock_calls_groups"] += n
        elif role == "group_entrance_repo":
            patched, n = patch_group_entrance_repo_smali(raw)
            counts["unlock_calls_groups"] += n
        elif role == "im_privacy_settings":
            patched, n = patch_im_privacy_settings_smali(raw)
            counts["unlock_calls_groups"] += n
        elif role == "im_user_biz_info":
            patched, n = patch_im_user_biz_info_smali(raw)
            counts["unlock_calls_groups"] += n
        elif role == "im_conv_feature_proto":
            patched, n = patch_im_conv_feature_proto_smali(raw)
            counts["unlock_calls_groups"] += n
        elif role == "profile_post_api":
            patched, n = patch_profile_post_api_smali(raw)
            counts["profile_feed_guard"] += n
        elif role == "profile_cache_consumer":
            patched, n = patch_profile_cache_consumer_smali(raw)
            counts["profile_feed_guard"] += n
        elif role == "profile_aweme_model":
            patched, n = patch_profile_aweme_model_smali(raw)
            counts["profile_feed_guard"] += n
        elif role == "profile_bio":
            patched, n = patch_profile_bio_smali(raw)
            counts["profile_bio"] += n
        elif role == "top_tab_strip":
            patched, n = patch_top_tab_strip_smali(raw)
            counts["top_tab_strip"] += n
        elif role == "profile_sort_popup":
            patched, n = patch_profile_sort_popup_smali(raw)
            counts["profile_sort_popup"] += n
        elif role in ("loading_dual_ball", "loading_tux_spinner"):
            patched, n = patch_loading_view_smali(raw)
            counts["loading_view"] += n
        elif role == "im_chat_bubble":
            patched, n = patch_im_chat_bubble_smali(raw)
            counts["im_chat_bubble"] += n

        if patched != raw:
            sp.write_text(patched, encoding="utf-8")

    # 2. Cross-class field reads & framework invokes & [tiktok_logo] canvas hook
    scan_fields = bool(targets.get("has_fields"))
    scan_tel = bool(targets.get("has_telephony"))
    scan_sub = bool(targets.get("has_subscription"))
    scan_clip = bool(targets.get("has_clipboard"))
    scan_logo = bool(targets.get("has_logo_anchor"))
    scan_pink = bool(targets.get("has_pink_literal"))
    scan_tex = bool(targets.get("has_texture_defs"))
    scan_tv = bool(targets.get("has_textview_settext"))

    if scan_fields or scan_tel or scan_sub or scan_clip or scan_logo or scan_pink or scan_tex or scan_tv:
        for sp in smali_dir.rglob("*.smali"):
            raw = sp.read_text(encoding="utf-8")
            cur = raw
            if scan_tex and "onSurfaceTextureUpdated(Landroid/graphics/SurfaceTexture;)V" in cur:
                cur, gn = patch_texture_updated_smali(cur)
                counts["glass_video"] += gn
            if scan_logo and "[tiktok_logo]" in cur:
                cur, n = patch_logo_watermark_smali(cur)
                counts["photo_watermark"] += n
            if scan_pink and any(k in cur for k in _PINK_HEX_LITERALS):
                cur, pn = patch_pink_accent_smali(cur)
                counts["accent"] += pn
            if scan_fields and (
                "FeedItemList;->items:" in cur
                or "SearchMixFeedList;->mItems:" in cur
                or "VideoControl;->allowDownload:" in cur
                or "PhotoModeImageUrlModel;->" in cur
                or "model/User;->nickname:" in cur
                or "UserProfileInfo;->nickname:" in cur
            ):
                cur, fn = patch_field_reads_smali(cur)
                counts["feed_fields"] += fn
            if scan_tel and TELEPHONY_DESC in cur:
                cur, tn = patch_telephony_smali(cur)
                counts["telephony_region"] += tn
            if scan_sub and SUBSCRIPTION_DESC in cur:
                cur, sn = patch_subscription_smali(cur)
                counts["subscription_region"] += sn
            if scan_clip and CLIPBOARD_DESC in cur:
                cur, cn = patch_clipboard_smali(cur)
                counts["share_links"] += cn
            if scan_tv and "Landroid/widget/TextView;->setText(" in cur:
                cur, bn = patch_textview_settext_smali(cur)
                counts["badges"] += bn

            if cur != raw:
                sp.write_text(cur, encoding="utf-8")

    return counts


def _resolve_smali_path(smali_dir: Path, descriptor: str) -> Path | None:
    rel = descriptor[1:-1] + ".smali"
    direct = smali_dir / rel
    if direct.exists() and _first_class_line(direct) == descriptor:
        return direct
    # Handle case-insensitive Windows suffixes like LX/09tK.1.smali
    parent = direct.parent
    if not parent.is_dir():
        return None
    stem_low = direct.stem.lower()
    for entry in parent.iterdir():
        if entry.suffix == ".smali" and (entry.stem.lower() == stem_low or entry.stem.lower().startswith(stem_low + ".")):
            if _first_class_line(entry) == descriptor:
                return entry
    return None


def _first_class_line(path: Path) -> str:
    with path.open("r", encoding="utf-8", errors="replace") as fp:
        first = fp.readline()
    toks = first.split()
    return toks[-1] if toks else ""


def patch_settings_manager_smali(text: str) -> tuple[str, int]:
    """Hook SettingsManager static/instance flag readers via HerTokFlags."""
    specs = {
        "LIZ(Ljava/lang/String;Z)Z": ("getBooleanOverride", "Ljava/lang/Boolean;", "booleanValue()Z", False),
        "LIZIZ(Ljava/lang/String;D)D": ("getDoubleOverride", "Ljava/lang/Double;", "doubleValue()D", True),
        "LIZJ(Ljava/lang/String;F)F": ("getFloatOverride", "Ljava/lang/Float;", "floatValue()F", False),
        "LJ(Ljava/lang/String;I)I": ("getIntOverride", "Ljava/lang/Integer;", "intValue()I", False),
        "LJFF(Ljava/lang/String;J)J": ("getLongOverride", "Ljava/lang/Long;", "longValue()J", True),
        "LJI(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;": ("getStringOverride", "Ljava/lang/String;", None, False),
    }
    out_lines: list[str] = []
    lines = text.splitlines()
    i = 0
    hits = 0

    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method "):
            m = _METHOD_SIG_RE.match(line.strip())
            if m:
                sig = f"{line.strip().split()[-1]}"
                body, i = _collect_method_body(lines, i + 1)
                if not any(HERTOK_FLAGS_DESC in b for b in body):
                    if sig in specs:
                        fn, box, unbox, wide = specs[sig]
                        hook = _build_flag_prologue("p0", None, fn, box, unbox, wide, f"sm_{hits}", True)
                        body = _insert_at_first_insn(body, hook)
                        hits += 1
                    elif sig == "LJII(Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/Object;":
                        hook = _build_flag_prologue("p0", "p1", "getObjectOverride", "Ljava/lang/Object;", None, False, f"sm_{hits}")
                        body = _insert_at_first_insn(body, hook)
                        hits += 1
                    elif sig == "LJIIIIZZ(Ljava/lang/String;Ljava/lang/Class;Ljava/lang/Object;)Ljava/lang/Object;":
                        hook = _build_flag_prologue("p1", "p2", "getObjectOverride", "Ljava/lang/Object;", None, False, f"sm_{hits}")
                        body = _insert_at_first_insn(body, hook)
                        hits += 1
                out_lines.extend(body)
                if i < len(lines):
                    out_lines.append(lines[i])
        i += 1

    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_experiment_reader_smali(text: str) -> tuple[str, int]:
    """Hook obfuscated experiment reader methods taking a String flag key."""
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0

    ret_map = {
        "Z": ("getBooleanOverride", "Ljava/lang/Boolean;", "booleanValue()Z", False),
        "D": ("getDoubleOverride", "Ljava/lang/Double;", "doubleValue()D", True),
        "F": ("getFloatOverride", "Ljava/lang/Float;", "floatValue()F", False),
        "I": ("getIntOverride", "Ljava/lang/Integer;", "intValue()I", False),
        "J": ("getLongOverride", "Ljava/lang/Long;", "longValue()J", True),
        "Ljava/lang/String;": ("getStringOverride", "Ljava/lang/String;", None, False),
    }

    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method "):
            m = _METHOD_SIG_RE.match(line.strip())
            if m:
                head_prefix, params_raw, ret_type = m.groups()
                body, i = _collect_method_body(lines, i + 1)
                method_name = head_prefix.strip().split()[-1]
                if method_name == "contains" or method_name.startswith("<"):
                    out_lines.extend(body)
                    if i < len(lines):
                        out_lines.append(lines[i])
                    i += 1
                    continue
                if not any(HERTOK_FLAGS_DESC in b for b in body) and "Ljava/lang/String;" in params_raw:
                    params = _split_descriptor_params(params_raw)
                    is_static = " static " in head_prefix
                    slot = 0 if is_static else 1
                    key_reg = None
                    cls_reg = None
                    for pt in params:
                        if pt == "Ljava/lang/String;" and key_reg is None:
                            key_reg = f"p{slot}"
                        elif pt == "Ljava/lang/Class;" and cls_reg is None:
                            cls_reg = f"p{slot}"
                        slot += 2 if pt in ("J", "D") else 1
                    reg_count = _read_register_count(body)
                    need_locals = 2 if ret_type in ("J", "D") else 1
                    param_base = reg_count - slot
                    key_true = (param_base + int(key_reg[1:])) if key_reg else 999
                    cls_true = (param_base + int(cls_reg[1:])) if cls_reg else 0
                    if key_reg and param_base >= need_locals:
                        if ret_type in ret_map:
                            fn, box, unbox, wide = ret_map[ret_type]
                            hook = _build_flag_prologue(
                                key_reg, None, fn, box, unbox, wide, f"er_{hits}", key_true > 15
                            )
                            body = _insert_at_first_insn(body, hook)
                            hits += 1
                        elif ret_type == "Ljava/lang/Object;":
                            use_cls = cls_reg is not None and key_true <= 15 and cls_true <= 15
                            if use_cls or cls_reg is None:
                                fn = "getObjectOverride" if use_cls else "resolveOverride"
                                hook = _build_flag_prologue(
                                    key_reg,
                                    cls_reg if use_cls else None,
                                    fn,
                                    "Ljava/lang/Object;",
                                    None,
                                    False,
                                    f"er_{hits}",
                                    (not use_cls) and key_true > 15,
                                )
                                body = _insert_at_first_insn(body, hook)
                                hits += 1
                out_lines.extend(body)
                if i < len(lines):
                    out_lines.append(lines[i])
        i += 1

    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def _build_flag_prologue(
    key_reg: str,
    cls_reg: str | None,
    fn_name: str,
    box_type: str,
    unbox_method: str | None,
    wide_ret: bool,
    label_suffix: str,
    use_range: bool = False,
) -> list[str]:
    lbl = f":ht_flag_miss_{label_suffix}"
    if cls_reg:
        call = f"    invoke-static {{{key_reg}, {cls_reg}}}, {HERTOK_FLAGS_DESC}->{fn_name}(Ljava/lang/String;Ljava/lang/Class;){box_type}"
    elif use_range:
        call = f"    invoke-static/range {{{key_reg} .. {key_reg}}}, {HERTOK_FLAGS_DESC}->{fn_name}(Ljava/lang/String;){box_type}"
    else:
        call = f"    invoke-static {{{key_reg}}}, {HERTOK_FLAGS_DESC}->{fn_name}(Ljava/lang/String;){box_type}"

    out = [call, "    move-result-object v0", f"    if-eqz v0, {lbl}"]
    if unbox_method:
        out.append(f"    invoke-virtual {{v0}}, {box_type}->{unbox_method}")
        out.append("    move-result-wide v0" if wide_ret else "    move-result v0")
        out.append("    return-wide v0" if wide_ret else "    return v0")
    else:
        out.append("    return-object v0")
    out.append(f"    {lbl}")
    return out


def patch_feed_item_list_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="getItems()Ljava/util/List;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->filterFeedItems("
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;Ljava/util/List;)Ljava/util/List;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else [
                f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->filterFeedItems(Ljava/util/List;)Ljava/util/List;",
                f"    move-result-object {reg}",
            ]
        ),
    )
    total += n1

    lines = out.splitlines()
    out_lines: list[str] = []
    i = 0
    setter_sig = "setItems(Ljava/util/List;)V"
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and line.strip().endswith(setter_sig):
            body, i = _collect_method_body(lines, i + 1)
            reg_cnt = _read_register_count(body)
            if not any("->filterFeed" in b for b in body):
                if reg_cnt <= 16:
                    hook = [
                        f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->filterFeedSetItems("
                        "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;Ljava/util/List;)Ljava/util/List;",
                        "    move-result-object p1",
                    ]
                else:
                    hook = [
                        f"    invoke-static/range {{p1 .. p1}}, {HERTOK_HOOKS_DESC}->filterFeedAdsOnly(Ljava/util/List;)Ljava/util/List;",
                        "    move-result-object p1",
                    ]
                body = _insert_at_first_insn(body, hook)
                total += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    out_text = "\n".join(out_lines) + trailing
    out_text, n3 = _inject_before_return(
        out_text,
        method_sig="clone()Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->markClonedProfileList("
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;)"
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )
    total += n3
    return out_text, total


_FEED_GET_ITEMS_RE = re.compile(
    r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+"
    r"Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;->getItems\(\)Ljava/util/List;\s*$"
)


def patch_profile_post_api_smali(text: str) -> tuple[str, int]:
    """Tag every FeedItemList returned by Profile/Locate API client (LX/090B) so For-You filters skip it."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    ret_suffix = ")Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and line.strip().endswith(ret_suffix):
            body, i = _collect_method_body(lines, i + 1)
            if any("->markProfileFeedList(" in b for b in body):
                out.extend(body)
            else:
                for b in body:
                    rm = _RETURN_RE.match(b)
                    if rm and (rm.group(3) or ""):
                        reg = rm.group(3)
                        out.append(
                            f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->markProfileFeedList("
                            "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;)"
                            "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
                        )
                        out.append(f"    move-result-object {reg}")
                        hits += 1
                    out.append(b)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits

_PROFILE_CACHE_SPUT_RE = re.compile(
    r"^(\s*)sput-object\s+([vp]\d+),\s+LX/0919;->LIZJ:Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;\s*$"
)


def patch_profile_cache_consumer_smali(text: str) -> tuple[str, int]:
    """Tag cached profile FeedItemList objects stored into LX/0919.LIZJ so For-You filters never drop own videos."""
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for idx, line in enumerate(lines):
        m = _PROFILE_CACHE_SPUT_RE.match(line)
        if m and (idx == 0 or "->markProfileFeedList(" not in lines[idx - 1]):
            indent, reg = m.groups()
            out.append(
                f"{indent}invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->markProfileFeedList("
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;)"
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
            )
            out.append(f"{indent}move-result-object {reg}")
            hits += 1
        out.append(line)
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits


def patch_loading_view_smali(text: str) -> tuple[str, int]:
    """Route TikTok TuxDualBallView / DoubleColorBallAnimationView / TuxSpinner onDraw through HerLoadingRenderer."""
    return _inject_early_return_guard(
        text,
        sig_suffixes=("onDraw(Landroid/graphics/Canvas;)V",),
        check_invoke=f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->drawCustomLoader(Landroid/view/View;Landroid/graphics/Canvas;)Z",
        return_insns=["    return-void"],
        label_prefix="ht_loader_orig",
        marker="->drawCustomLoader(",
        min_regs=3,
        max_regs=None,
    )


def patch_profile_aweme_model_smali(text: str) -> tuple[str, int]:
    """Ensure LX/0PNY (Profile posts, Locate/JustWatched, Publish merge) always gets raw mutable backing lists."""
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _FEED_GET_ITEMS_RE.match(line)
        if m:
            indent, rng, regs = m.groups()
            suffix = rng or ""
            out.append(
                f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->getProfileFeedItems("
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;)Ljava/util/List;"
            )
            hits += 1
        else:
            out.append(line)
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_acl_common_share_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig, fn in (
        ("getCode()I", "aclCode(I)I"),
        ("getMute()Z", "aclMute(Z)Z"),
        ("getShowType()I", "aclShowType(I)I"),
        ("getTranscode()I", "aclTranscode(I)I"),
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, _regs, target=fn: [
                f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->{target}",
                f"    move-result {reg}",
            ],
        )
        total += n
    return out, total


def patch_user_profile_info_smali(text: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="getNickname()Ljava/lang/String;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->onProfileNicknameRead("
                "Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;"
                "Ljava/lang/String;)Ljava/lang/String;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )


def patch_im_contact_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig in (
        "getDisplayName()Ljava/lang/String;",
        "getNickName()Ljava/lang/String;",
        "getDisplayUserName()Ljava/lang/String;",
        "getContactName()Ljava/lang/String;",
        "getRawNickNameForDisplay()Ljava/lang/String;",
        "getRemarkName()Ljava/lang/String;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->onContactNickRead("
                    "Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;",
                    f"    move-result-object {reg}",
                ]
                if (total_regs <= 16 and reg and reg != "p0")
                else []
            ),
        )
        total += n
    return out, total


def patch_group_chat_gate_smali(text: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="LIZ()Z",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->unlockGroupChat(Z)Z",
                f"    move-result {reg}",
            ]
            if reg
            else []
        ),
    )


def patch_group_entrance_repo_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="LJIIIIZZ(Ljava/util/List;)Ljava/util/Map;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->onGroupEntranceMap(Ljava/lang/Object;)Ljava/lang/Object;",
                f"    move-result-object {reg}",
                f"    check-cast {reg}, Ljava/util/Map;",
            ]
            if reg
            else []
        ),
    )
    total += n1
    out, n2 = _inject_before_return(
        out,
        method_sig="LJII(Ljava/util/List;)LX/0GUI;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->onGroupEntranceSummary(Ljava/lang/Object;)Ljava/lang/Object;",
                f"    move-result-object {reg}",
                f"    check-cast {reg}, LX/0GUI;",
            ]
            if reg
            else []
        ),
    )
    return out, total + n2


def patch_im_privacy_settings_smali(text: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="LJJIIJ(ILjava/lang/String;)Lcom/ss/android/ugc/tiktok/tpsc/model/PrivacySettingsRestrictionItem;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p2, {reg}}}, {HERTOK_HOOKS_DESC}->onPrivacyRestrictionRead(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;",
                f"    move-result-object {reg}",
                f"    check-cast {reg}, Lcom/ss/android/ugc/tiktok/tpsc/model/PrivacySettingsRestrictionItem;",
            ]
            if (total_regs <= 16 and reg and reg not in ("p0", "p1", "p2"))
            else []
        ),
    )


def patch_im_user_biz_info_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="getVoiceCallInfo()Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUserVoiceCallInfo;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->onVoiceCallInfoRead(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                f"    move-result-object {reg}",
                f"    check-cast {reg}, Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUserVoiceCallInfo;",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )
    total += n1
    out, n2 = _inject_before_return(
        out,
        method_sig="getGroupChatPermissionInfo()Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMGroupChatPermissionInfo;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->onGroupChatPermissionInfoRead(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;",
                f"    move-result-object {reg}",
                f"    check-cast {reg}, Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMGroupChatPermissionInfo;",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )
    return out, total + n2


def patch_im_conv_feature_proto_smali(text: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="<init>(LX/0IA6;Ljava/lang/String;Lim_conversation_info_proto/BulletinInfo;LX/0IA6;LX/0IA6;LX/0IA6;LX/0IA6;LX/0IA6;Ljava/lang/String;LX/0IA6;LX/0IA6;LX/0IA6;LX/0IA6;Ljava/lang/String;LX/0IA6;Lokio/ByteString;)V",
        hook_fn=lambda reg, total_regs: [
            f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->onConversationFeatureProto(Ljava/lang/Object;)V",
        ],
    )


def patch_tux_text_view_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    target_call = "Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;Landroid/widget/TextView$BufferType;)V"

    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and line.strip().endswith(
            "setText(Ljava/lang/CharSequence;Landroid/widget/TextView$BufferType;)V"
        ):
            body, i = _collect_method_body(lines, i + 1)
            reg_count = _read_register_count(body)
            already = any(HERTOK_HOOKS_DESC in b for b in body)
            if already or reg_count > 16:
                out.extend(body)
            else:
                for b in body:
                    s = b.strip()
                    if s.startswith("invoke-super") and target_call in s:
                        indent = b[: len(b) - len(b.lstrip())]
                        out.append(
                            f"{indent}invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->processBadgeText("
                            "Ljava/lang/Object;Ljava/lang/CharSequence;)Ljava/lang/CharSequence;"
                        )
                        out.append(f"{indent}move-result-object p1")
                        hits += 1
                    out.append(b)
            if i < len(lines):
                out.append(lines[i])
        i += 1

    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_textview_settext_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _TEXTVIEW_SETTEXT_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs, params = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, "
            f"{HERTOK_HOOKS_DESC}->setText(Landroid/widget/TextView;{params})V"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_user_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="getDownloadSetting()I",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->userDownloadSetting(I)I",
            f"    move-result {reg}",
        ],
    )
    total += n1
    out, n2 = _inject_before_return(
        out,
        method_sig="isPreventDownload()Z",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->preventDownload(Z)Z",
            f"    move-result {reg}",
        ],
    )
    total += n2
    # Note: User.nickname iget-object is already hooked by TARGET_FIELDS -> onNicknameFieldRead;
    # avoid double-decorating inside getNickname() which calls onNicknameFieldRead + onNicknameRead back-to-back.
    for sig in (
        "getAvatarLarger()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getAvatar300()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getAvatarMedium()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getAvatarThumb()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->onAvatarRead("
                    "Lcom/ss/android/ugc/aweme/profile/model/User;"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;)"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
                    f"    move-result-object {reg}",
                ]
                if (total_regs <= 16 and reg and reg != "p0")
                else []
            ),
        )
        total += n
    return out, total

def patch_account_impl_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="getCurUser()Lcom/ss/android/ugc/aweme/profile/model/User;",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->onCurUserReturned("
            "Lcom/ss/android/ugc/aweme/profile/model/User;)"
            "Lcom/ss/android/ugc/aweme/profile/model/User;",
            f"    move-result-object {reg}",
        ],
    )
    total += n1
    out, n2 = _inject_before_return(
        out,
        method_sig="getCurUserId()Ljava/lang/String;",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->onCurUserIdReturned("
            "Ljava/lang/String;)Ljava/lang/String;",
            f"    move-result-object {reg}",
        ],
    )
    return out, total + n2


def patch_aweme_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="isPreventDownload()Z",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->preventDownload(Z)Z",
            f"    move-result {reg}",
        ],
    )
    total += n1
    out, n2 = _inject_before_return(
        out,
        method_sig="getDownloadWithoutWatermark()Z",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->downloadWithoutWatermark(Z)Z",
            f"    move-result {reg}",
        ],
    )
    total += n2
    out, n3 = _inject_before_return(
        out,
        method_sig="needTTSWatermarkWhenDownload()Z",
        hook_fn=lambda reg, _regs: [
            f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->needTtsWatermark(Z)Z",
            f"    move-result {reg}",
        ],
    )
    return out, total + n3


def patch_music_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig, fn in (
        ("available()Z", "musicAvailable(Z)Z"),
        ("getMusicStatus()I", "musicStatus(I)I"),
        ("isMuteShare()Z", "musicMuteShare(Z)Z"),
        ("getMuteType()I", "musicMuteType(I)I"),
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, _regs, target=fn: [
                f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->{target}",
                f"    move-result {reg}",
            ],
        )
        total += n
    return out, total

def patch_comment_image_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig in (
        "getOriginUrl()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getCropUrl()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, _regs: [
                f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->cleanCommentImageUrl(Lcom/ss/android/ugc/aweme/base/model/UrlModel;)Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
                f"    move-result-object {reg}",
            ],
        )
        total += n
    return out, total

def patch_video_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig in (
        "getDownloadAddr()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getNewDownloadAddr()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
        "getUIAlikeDownloadAddr()Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
    ):
        out, n1 = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->resolveDownloadAddr("
                    "Lcom/ss/android/ugc/aweme/feed/model/Video;"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;)"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;",
                    f"    move-result-object {reg}",
                ]
                if (total_regs <= 16 and reg and reg != "p0")
                else []
            ),
        )
        total += n1
    for sig in (
        "getPlayAddr()Lcom/ss/android/ugc/aweme/feed/model/VideoUrlModel;",
        "getPlayAddrH264()Lcom/ss/android/ugc/aweme/feed/model/VideoUrlModel;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->observePlayAddr("
                    "Lcom/ss/android/ugc/aweme/feed/model/Video;"
                    "Lcom/ss/android/ugc/aweme/feed/model/VideoUrlModel;)"
                    "Lcom/ss/android/ugc/aweme/feed/model/VideoUrlModel;",
                    f"    move-result-object {reg}",
                ]
                if (total_regs <= 16 and reg and reg != "p0")
                else []
            ),
        )
        total += n
    return out, total


def patch_download_config_smali(text: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="LJFF(LX/1V5X;)Lcom/ss/android/ugc/aweme/share/base/download/configuration/protocol/WaterMarkAbilityProtocol;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->stripWaterMarkProtocol("
                "Lcom/ss/android/ugc/aweme/share/base/download/configuration/protocol/WaterMarkAbilityProtocol;)"
                "Lcom/ss/android/ugc/aweme/share/base/download/configuration/protocol/WaterMarkAbilityProtocol;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else [
                f"    invoke-static/range {{{reg} .. {reg}}}, {HERTOK_HOOKS_DESC}->stripWaterMarkProtocol("
                "Lcom/ss/android/ugc/aweme/share/base/download/configuration/protocol/WaterMarkAbilityProtocol;)"
                "Lcom/ss/android/ugc/aweme/share/base/download/configuration/protocol/WaterMarkAbilityProtocol;",
                f"    move-result-object {reg}",
            ]
            if (reg and reg != "p0")
            else []
        ),
    )


def patch_download_factory_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    sig = "LIZIZ(LX/1V5X;)V"
    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and line.strip().endswith(sig):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->tryInterceptDownload(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->tryInterceptDownload(Ljava/lang/Object;)Z",
                    "    move-result v0",
                    "    if-eqz v0, :hertok_dl_pass",
                    "    return-void",
                    ":hertok_dl_pass",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits


def patch_player_controller_smali(text: str) -> tuple[str, int]:
    total = 0
    out, n1 = _inject_before_return(
        text,
        method_sig="onPlayCompleted(Ljava/lang/String;)V",
        hook_fn=lambda _reg, _regs: [
            f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->onPlayerCompleted(Ljava/lang/Object;)V",
        ],
    )
    total += n1

    resume_re = re.compile(
        r"^\.method\s+public\s+(?:final\s+)?(?:synthetic\s+)?"
        r"(?:onResumePlay|onPlaying|onRenderFirstFrameFromResume)\(Ljava/lang/String;\)V$"
    )
    pause_re = re.compile(
        r"^\.method\s+public\s+(?:final\s+)?(?:synthetic\s+)?"
        r"(?:onPausePlay\(Ljava/lang/String;(?:LX/[^;]+;)?\)|onPlayPause\(Ljava/lang/String;\)|onPlayStop\(Ljava/lang/String;(?:Z)?\))V$"
    )

    lines = out.splitlines()
    out_lines: list[str] = []
    i = 0
    prog_sig = "onPlayProgressChange(Ljava/lang/String;JJ)V"
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        s = line.strip()
        if line.startswith(".method ") and s.endswith(prog_sig):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->onPlayerProgress(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p0 .. p5}}, {HERTOK_HOOKS_DESC}->onPlayerProgress("
                    "Ljava/lang/Object;Ljava/lang/String;JJ)V",
                ]
                body = _insert_at_first_insn(body, hook)
                total += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        elif line.startswith(".method ") and resume_re.match(s):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->onPlayerResumed(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->onPlayerResumed("
                    "Ljava/lang/Object;Ljava/lang/String;)V",
                ]
                body = _insert_at_first_insn(body, hook)
                total += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        elif line.startswith(".method ") and pause_re.match(s):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->onPlayerPaused(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->onPlayerPaused("
                    "Ljava/lang/Object;Ljava/lang/String;)V",
                ]
                body = _insert_at_first_insn(body, hook)
                total += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    out_text = "\n".join(out_lines) + trailing
    out_text, n3 = _inject_before_return(
        out_text,
        method_sig="clone()Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->markClonedProfileList("
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;"
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;)"
                "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )
    total += n3
    return out_text, total


def patch_edge_speedup_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and (line.strip().endswith("Xr(F)V") or line.strip().endswith("zq(F)V")):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->resolveHoldSpeed(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->resolveHoldSpeed(F)F",
                    "    move-result p1",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_player_config_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and line.strip().endswith("isForceHdrOff()Z"):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->shouldForceHdrOff(" in b for b in body) and _read_register_count(body) >= 2:
                hook = [
                    f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldForceHdrOff()Z",
                    "    move-result v0",
                    "    if-eqz v0, :ht_hdr_allow",
                    "    const/4 v0, 0x1",
                    "    return v0",
                    "    :ht_hdr_allow",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_custom_seekbar_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and line.strip().endswith("onDraw(Landroid/graphics/Canvas;)V"):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->drawSeekOverlay(" in b for b in body) and _read_register_count(body) <= 15:
                new_body: list[str] = []
                hooked = False
                for b in body:
                    if not hooked and "invoke-super {p0, p1}," in b and "->onDraw(Landroid/graphics/Canvas;)V" in b:
                        new_body.extend([
                            f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->drawSeekOverlay("
                            "Landroid/view/View;Landroid/graphics/Canvas;)Z",
                            "    move-result v0",
                            "    if-eqz v0, :ht_seek_off",
                            "    return-void",
                            "    :ht_seek_off",
                        ])
                        hooked = True
                        hits += 1
                    new_body.append(b)
                body = new_body
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def _inject_early_return_guard(
    text: str,
    sig_suffixes: tuple[str, ...],
    check_invoke: str,
    return_insns: list[str],
    label_prefix: str,
    marker: str,
    min_regs: int = 2,
    max_regs: int | None = None,
) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and any(line.strip().endswith(s) for s in sig_suffixes):
            body, i = _collect_method_body(lines, i + 1)
            rc = _read_register_count(body)
            ok_regs = rc >= min_regs and (max_regs is None or rc <= max_regs)
            if ok_regs and not any(marker in b for b in body):
                lbl = f":{label_prefix}_{hits}"
                hook = [check_invoke, "    move-result v0", f"    if-eqz v0, {lbl}", *return_insns, f"    {lbl}"]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_comment_cell_smali(text: str) -> tuple[str, int]:
    out = text
    hits = 0
    for sig in ("e7(LX/0IXJ;)V", "f7(LX/0IXJ;Ljava/util/List;)V", "g7(LX/0oPU;)V"):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->bindCommentCell(Ljava/lang/Object;)V",
            ],
        )
        hits += n
    lines = out.splitlines()
    final_lines: list[str] = []
    for line in lines:
        m = _CMT_LONG_CLICK_RE.match(line)
        if m:
            indent, rng, regs = m.groups()
            suffix = rng or ""
            final_lines.append(
                f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->attachCommentLongClick("
                "Landroid/view/View;Landroid/view/View$OnLongClickListener;)V"
            )
            hits += 1
        else:
            final_lines.append(line)
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(final_lines) + trailing, hits


def patch_streak_service_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig in (
        "R2(Ljava/lang/String;Z)Lcom/ss/android/ugc/aweme/im/streak/api/StreakData;",
        "LJIJJLI(Ljava/lang/String;Z)Lcom/ss/android/ugc/aweme/im/streak/api/StreakData;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{p1, {reg}}}, {HERTOK_HOOKS_DESC}->observeStreak(Ljava/lang/String;Ljava/lang/Object;)Ljava/lang/Object;",
                    f"    move-result-object {reg}",
                    f"    check-cast {reg}, Lcom/ss/android/ugc/aweme/im/streak/api/StreakData;",
                ]
                if (total_regs <= 16 and reg and reg != "p1")
                else []
            ),
        )
        total += n
    return out, total


def patch_ghost_typing_smali(text: str) -> tuple[str, int]:
    return _inject_early_return_guard(
        text,
        sig_suffixes=("LIZ(Ljava/lang/String;)V",),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldGhostTyping()Z",
        return_insns=["    return-void"],
        label_prefix="ht_typing_allow",
        marker="->shouldGhostTyping(",
    )


def patch_ghost_read_smali(text: str) -> tuple[str, int]:
    return _inject_early_return_guard(
        text,
        sig_suffixes=(
            "LJI(Ljava/lang/String;Ljava/lang/Long;LX/0GbG;LX/03CM;)Ljava/lang/Object;",
            "LIZ(Ljava/util/List;LX/0CBk;LX/03CM;)Ljava/lang/Object;",
        ),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldGhostRead()Z",
        return_insns=[
            "    sget-object v0, Lkotlin/Unit;->LIZ:Lkotlin/Unit;",
            "    return-object v0",
        ],
        label_prefix="ht_read_allow",
        marker="->shouldGhostRead(",
    )


def patch_ghost_recall_smali(text: str) -> tuple[str, int]:
    """Intercept RecallMessageUpdater (LX/0owE;->LIZJ) after server_message_id & recall_uid decode.

    Passing (this, serverMsgId, recallUid, messageBody) lets HerTokGhost look up the real original
    message text from TikTok's IM DAO before suppressing the recall with LX/0otl(null).
    """
    return _inject_early_return_guard(
        text,
        sig_suffixes=(
            "LIZJ(Ljava/lang/String;Ljava/lang/String;Lcom/bytedance/im/core/proto/MessageBody;I)LX/0owP;",
        ),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldKeepRecalled()Z",
        return_insns=[
            (
                f"    invoke-static/range {{p0 .. p3}}, {HERTOK_HOOKS_DESC}->recordRecallSuppressed("
                "Ljava/lang/Object;Ljava/lang/String;Ljava/lang/String;Ljava/lang/Object;)V"
            ),
            "    const/4 v1, 0x0",
            "    new-instance v0, LX/0otl;",
            "    invoke-direct {v0, v1}, LX/0otl;-><init>(Ljava/lang/Integer;)V",
            "    return-object v0",
        ],
        label_prefix="ht_recall_allow",
        marker="->shouldKeepRecalled(",
        max_regs=24,
    )


def patch_ghost_ext_recall_smali(text: str) -> tuple[str, int]:
    """Intercept MessageExtUpdater (LX/0ouo;->LJFF) when incoming ext carries recall flags."""
    return _inject_early_return_guard(
        text,
        sig_suffixes=(
            "LJFF(Ljava/util/Map;LX/0DJg;JLcom/bytedance/im/core/proto/MessageBody;)LX/0owP;",
        ),
        check_invoke=(
            f"    invoke-static/range {{p0 .. p5}}, {HERTOK_HOOKS_DESC}->shouldSuppressExtRecall("
            "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;JLjava/lang/Object;)Z"
        ),
        return_insns=[
            "    const/4 v1, 0x0",
            "    new-instance v0, LX/0otl;",
            "    invoke-direct {v0, v1}, LX/0otl;-><init>(Ljava/lang/Integer;)V",
            "    return-object v0",
        ],
        label_prefix="ht_ext_recall_allow",
        marker="->shouldSuppressExtRecall(",
        min_regs=8,
        max_regs=24,
    )


def patch_ghost_recall_db_smali(text: str) -> tuple[str, int]:
    """Intercept RecallMsgUseCase (LX/0GIl;) DB recall state updates and content wipes."""
    out, n1 = _inject_early_return_guard(
        text,
        sig_suffixes=("LJIIIIZZ(LX/0DJg;Ljava/lang/String;LX/03CM;)Ljava/lang/Object;",),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldKeepRecalled()Z",
        return_insns=[
            (
                f"    invoke-static {{p0, p1, p2}}, {HERTOK_HOOKS_DESC}->recordRecalledMsgObj("
                "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"
            ),
            "    sget-object v1, Ljava/lang/Boolean;->FALSE:Ljava/lang/Boolean;",
            "    new-instance v0, Lkotlin/Pair;",
            "    invoke-direct {v0, p1, v1}, Lkotlin/Pair;-><init>(Ljava/lang/Object;Ljava/lang/Object;)V",
            "    return-object v0",
        ],
        label_prefix="ht_recall_db_allow",
        marker="->recordRecalledMsgObj(",
        min_regs=5,
        max_regs=15,
    )
    out, n2 = _inject_early_return_guard(
        out,
        sig_suffixes=("LIZLLL(Ljava/lang/String;LX/03CM;)Ljava/lang/Object;",),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldKeepRecalled()Z",
        return_insns=[
            "    sget-object v0, Lkotlin/Unit;->LIZ:Lkotlin/Unit;",
            "    return-object v0",
        ],
        label_prefix="ht_recall_wipe_allow",
        marker="->shouldKeepRecalled(",
        min_regs=4,
        max_regs=15,
    )
    out, n3 = _inject_early_return_guard(
        out,
        sig_suffixes=("LIZJ(LX/0DJg;Ljava/lang/String;LX/03CM;)Ljava/lang/Object;",),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldKeepRecalled()Z",
        return_insns=[
            (
                f"    invoke-static {{p0, p1, p2}}, {HERTOK_HOOKS_DESC}->recordSenderRecalledMsgObj("
                "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"
            ),
            "    sget-object v1, Ljava/lang/Boolean;->FALSE:Ljava/lang/Boolean;",
            "    new-instance v0, Lkotlin/Pair;",
            "    invoke-direct {v0, p1, v1}, Lkotlin/Pair;-><init>(Ljava/lang/Object;Ljava/lang/Object;)V",
            "    return-object v0",
        ],
        label_prefix="ht_recall_sender_allow",
        marker="->recordSenderRecalledMsgObj(",
        min_regs=5,
        max_regs=15,
    )
    return out, n1 + n2 + n3


def patch_im_chat_bubble_smali(text: str) -> tuple[str, int]:
    """Hook TikTok DM message bubble Assem bind methods for unsent trash UI."""
    total = 0
    out = text
    for sig in ("Hr(LX/0OFq;LX/1H4u;)V", "T1(Ljava/lang/Object;)V"):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, total_regs: (
                [
                    f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->onChatBubbleBind(Ljava/lang/Object;Ljava/lang/Object;)V",
                ]
                if total_regs <= 16
                else [
                    f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->onChatBubbleBind(Ljava/lang/Object;Ljava/lang/Object;)V",
                ]
            ),
        )
        total += n
    return out, total


def patch_ghost_story_smali(text: str) -> tuple[str, int]:
    return _inject_early_return_guard(
        text,
        sig_suffixes=("LIZIZ(LX/097T;)V", "LIZIZ(LX/1KxI;)V"),
        check_invoke=f"    invoke-static {{p0}}, {HERTOK_HOOKS_DESC}->shouldGhostStoryStats(Ljava/lang/Object;)Z",
        return_insns=["    return-void"],
        label_prefix="ht_story_stats_allow",
        marker="->shouldGhostStoryStats(",
        max_regs=15,
    )


def patch_im_msg_dao_smali(text: str) -> tuple[str, int]:
    """Observe persisted/updated IM messages (LX/0DJg) and cache decrypted IMMsgDao (LX/0Exa)."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    sigs = (
        "LJJLIIIJLLLLLLLZ(LX/0DJg;)Z",
        "LJJIIJZLJL(LX/0DJg;LX/0oxY;Ljava/util/Map;Ljava/util/Set;ZZ)Z",
    )
    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and any(line.strip().endswith(s) for s in sigs):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->onImMessagePersisted(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->onImMessagePersisted(Ljava/lang/Object;Ljava/lang/Object;)V",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_ghost_profile_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    if any("->shouldGhostProfile(" in l for l in lines):
        return text, 0
    out: list[str] = []
    hits = 0
    i = 0
    while i < len(lines):
        line = lines[i]
        m = _PV_SGET_RE.match(line)
        if m:
            indent, reg = m.groups()
            end_idx = None
            has_report = False
            for j in range(i + 1, min(len(lines), i + 45)):
                if "->reportView(" in lines[j]:
                    has_report = True
                if has_report and ("LX/03B3;->LJL(" in lines[j] or "LX/19ZK;->LJJZ(" in lines[j]):
                    end_idx = j
                    if j + 1 < len(lines) and lines[j + 1].strip().startswith("move-result"):
                        end_idx = j + 1
                    break
            if end_idx is not None:
                allow_lbl = f":ht_pv_allow_{hits}"
                skip_lbl = f":ht_pv_skip_{hits}"
                out.extend([
                    f"{indent}invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldGhostProfile()Z",
                    f"{indent}move-result {reg}",
                    f"{indent}if-eqz {reg}, {allow_lbl}",
                    f"{indent}goto {skip_lbl}",
                    f"{indent}{allow_lbl}",
                ])
                out.extend(lines[i : end_idx + 1])
                out.append(f"{indent}{skip_lbl}")
                hits += 1
                i = end_idx + 1
                continue
        out.append(line)
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_google_auth_smali(text: str) -> tuple[str, int]:
    return _inject_early_return_guard(
        text,
        sig_suffixes=("isAvailable()Z",),
        check_invoke=f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldUseBrowserGoogleAuth()Z",
        return_insns=["    const/4 v0, 0x0", "    return v0"],
        label_prefix="ht_gauth_allow",
        marker="->shouldUseBrowserGoogleAuth(",
    )


def patch_tux_icon_accent_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method "):
            s = line.strip()
            if s.endswith("setTintColor(I)V"):
                body, i = _collect_method_body(lines, i + 1)
                if not any("->remapAccentColor(" in b for b in body) and _read_register_count(body) <= 15:
                    hook = [
                        f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->remapAccentColor(I)I",
                        "    move-result p1",
                    ]
                    body = _insert_at_first_insn(body, hook)
                    hits += 1
                out_lines.extend(body)
                if i < len(lines):
                    out_lines.append(lines[i])
            elif s.endswith("setTintColorStateList$tux_theme_release(Landroid/content/res/ColorStateList;)V"):
                body, i = _collect_method_body(lines, i + 1)
                if not any("->remapColorStateList(" in b for b in body) and _read_register_count(body) <= 15:
                    hook = [
                        f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->remapColorStateList("
                        "Landroid/content/res/ColorStateList;)Landroid/content/res/ColorStateList;",
                        "    move-result-object p1",
                    ]
                    body = _insert_at_first_insn(body, hook)
                    hits += 1
                out_lines.extend(body)
                if i < len(lines):
                    out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_pink_accent_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m1 = _PINK_CONST_RE.match(line)
        if m1:
            indent, reg = m1.groups()
            out.append(f"{indent}invoke-static {{}}, {HERTOK_HOOKS_DESC}->resolveAccentColor()I")
            out.append(f"{indent}move-result {reg}")
            hits += 1
            continue
        m2 = _CSL_VALUE_OF_RE.match(line)
        if m2:
            indent, rng, regs = m2.groups()
            suffix = rng or ""
            out.append(
                f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->valueOfColorStateList("
                "I)Landroid/content/res/ColorStateList;"
            )
            hits += 1
            continue
        out.append(line)
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_push_guide_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    show_re = re.compile(r"LJI\(Landroid/content/Context;LX/[^;]+;Lcom/ss/android/ugc/aweme/unifiedauthapi/model/UnifiedAuthPopupConfig;\)V$")
    check_sig = "LIZ()Z"
    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and show_re.search(line.strip()):
            body, i = _collect_method_body(lines, i + 1)
            if not any(HERTOK_HOOKS_DESC in b for b in body):
                hook = [
                    f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldBlockPushNag()Z",
                    "    move-result v0",
                    "    if-eqz v0, :ht_push_allow",
                    "    return-void",
                    "    :ht_push_allow",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        elif line.startswith(".method ") and line.strip().endswith(check_sig):
            body, i = _collect_method_body(lines, i + 1)
            if not any(HERTOK_HOOKS_DESC in b for b in body) and _read_register_count(body) >= 2:
                hook = [
                    f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldBlockPushNag()Z",
                    "    move-result v0",
                    "    if-eqz v0, :ht_push_liz_allow",
                    "    const/4 v0, 0x0",
                    "    return v0",
                    "    :ht_push_liz_allow",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_desc_date_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _AWEME_DESC_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, "
            f"{HERTOK_HOOKS_DESC}->descWithDate(Lcom/ss/android/ugc/aweme/feed/model/Aweme;)Ljava/lang/String;"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_author_date_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    out, n_vc = _inject_before_return(
        out,
        method_sig="onViewCreated(Landroid/view/View;)V",
        hook_fn=lambda _reg, _regs: [
            f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->bindAuthorDate(Ljava/lang/Object;)V",
        ],
    )
    total += n_vc
    for sig in (
        "a7(Ljava/lang/Object;)V",
        "s4(Ljava/lang/Object;)V",
        "T1(Ljava/lang/Object;)V",
        "Kr(Lcom/ss/android/ugc/aweme/feed/model/VideoItemParams;)V",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, total_regs: (
                [
                    f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->bindAuthorDateItem(Ljava/lang/Object;Ljava/lang/Object;)V",
                ]
                if total_regs <= 16
                else [
                    f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->bindAuthorDate(Ljava/lang/Object;)V",
                ]
            ),
        )
        total += n
    for vis_sig in ("es()V", "onViewAttached(Landroid/view/View;)V"):
        out, n_es = _inject_before_return(
            out,
            method_sig=vis_sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->keepPostTimeVisible(Ljava/lang/Object;)V",
            ],
        )
        total += n_es
    return out, total


def patch_feed_double_tap_smali(text: str) -> tuple[str, int]:
    """Intercept left/right edge double-tap in feed gesture & digg listeners before liking."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    dt_sig = "onDoubleTap(Landroid/view/MotionEvent;)Z"
    click_sig = "handleDoubleClick(Landroid/view/MotionEvent;)V"
    while i < len(lines):
        line = lines[i]
        out.append(line)
        s = line.strip()
        if line.startswith(".method ") and s.endswith(dt_sig):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->interceptFeedDoubleTap(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->interceptFeedDoubleTap(Landroid/view/MotionEvent;)Z",
                    "    move-result v0",
                    "    if-eqz v0, :ht_dt_allow",
                    "    const/4 v0, 0x1",
                    "    return v0",
                    "    :ht_dt_allow",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        elif line.startswith(".method ") and s.endswith(click_sig):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->interceptFeedDoubleTap(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->interceptFeedDoubleTap(Landroid/view/MotionEvent;)Z",
                    "    move-result v0",
                    "    if-eqz v0, :ht_dc_allow",
                    "    return-void",
                    "    :ht_dc_allow",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_tux_color_resolver_smali(text: str) -> tuple[str, int]:
    """Remap TikTok brand pink colors returned by LX/02xP; theme resolver."""
    total = 0
    out = text
    for sig in (
        "LIZ(ILandroid/content/Context;)Ljava/lang/Integer;",
        "LIZJ(ILandroid/content/Context;)Ljava/lang/Integer;",
        "LIZLLL(ILandroid/content/Context;[I)Ljava/lang/Integer;",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda reg, total_regs: (
                [
                    f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->remapAccentInteger("
                    "Ljava/lang/Integer;)Ljava/lang/Integer;",
                    f"    move-result-object {reg}",
                ]
                if (total_regs <= 16 and reg)
                else []
            ),
        )
        total += n
    return out, total


def patch_tux_icon_drawable_smali(text: str) -> tuple[str, int]:
    """Remap brand pink colors passed directly into TuxIconDrawable setters."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    target_sigs = (
        "LJ(I)V",
        "LJFF(I)V",
        "LJII(I)V",
        "LJIIIIZZ(Landroid/graphics/drawable/Drawable;I)V",
    )
    while i < len(lines):
        line = lines[i]
        out.append(line)
        s = line.strip()
        if line.startswith(".method ") and any(s.endswith(sig) for sig in target_sigs):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->remapAccentColor(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->remapAccentColor(I)I",
                    "    move-result p1",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_tux_tag_accent_smali(text: str) -> tuple[str, int]:
    """Remap brand pink backgrounds/text/icons on TuxTag components."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    target_sigs = ("setTagBackgroundColor(I)V", "setTagTextColor(I)V", "setIconTintColor(I)V")
    while i < len(lines):
        line = lines[i]
        out.append(line)
        s = line.strip()
        if line.startswith(".method ") and any(s.endswith(sig) for sig in target_sigs):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->remapAccentColor(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p1}}, {HERTOK_HOOKS_DESC}->remapAccentColor(I)I",
                    "    move-result p1",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out.extend(body)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_digg_heart_drawable_smali(text: str) -> tuple[str, int]:
    """Tint liked heart drawable & Lottie DiggAnimationView states to match Material You accent."""
    total = 0
    out, n = _inject_before_return(
        text,
        method_sig="LJII(Landroid/content/Context;Lcom/ss/android/ugc/aweme/feed/model/Aweme;)Landroid/graphics/drawable/Drawable;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{{reg}}}, {HERTOK_HOOKS_DESC}->tintLikedHeartDrawable("
                "Landroid/graphics/drawable/Drawable;)Landroid/graphics/drawable/Drawable;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg)
            else []
        ),
    )
    total += n
    out, n_bind = _inject_before_return(
        out,
        method_sig="LJFF(Lcom/ss/android/ugc/aweme/feed/model/Aweme;)V",
        hook_fn=lambda _reg, total_regs: (
            [
                f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->syncDiggHeartAweme(Ljava/lang/Object;Ljava/lang/Object;)V",
            ]
            if total_regs <= 15
            else []
        ),
    )
    total += n_bind
    for sig, flag in (
        ("LJIIZILJ()V", "0x1"),
        ("LJIJ(Lcom/ss/android/ugc/aweme/feed/model/Aweme;)V", "0x1"),
        ("LJIILL()V", "0x0"),
        ("LJIILLIIL(Lcom/ss/android/ugc/aweme/feed/model/Aweme;)V", "0x0"),
    ):
        out, n_s = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, total_regs, f=flag: (
                [
                    f"    const/4 v0, {f}",
                    f"    invoke-static {{p0, v0}}, {HERTOK_HOOKS_DESC}->syncDiggHeartAccent(Ljava/lang/Object;Z)V",
                ]
                if total_regs <= 15
                else []
            ),
        )
        total += n_s
    return out, total


def patch_lottie_accent_smali(text: str) -> tuple[str, int]:
    """Attach Material You accent color callbacks whenever a UI Lottie animation is bound."""
    total = 0
    out = text
    for sig in ("setAnimation(Ljava/lang/String;)V", "setAnimation(I)V"):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->tintLottieView(Ljava/lang/Object;)V",
            ],
        )
        total += n
    return out, total


def patch_profile_nickname_smali(text: str) -> tuple[str, int]:
    """Bind UID & refresh HerTok badges/styles on Profile header, username, and navbar views."""
    total = 0
    out = text
    for sig in (
        "LJJLIIIJLLLLLLLZ()Z",
        "LLF(Landroid/text/SpannableStringBuilder;Lcom/bytedance/tux/input/TuxTextView;)V",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->bindProfileProtocol(Ljava/lang/Object;)V",
            ],
        )
        total += n
    out, n_cs = _inject_before_return(
        out,
        method_sig="LJLJJL(Ljava/lang/String;)Ljava/lang/CharSequence;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->bindProfileCharSequence("
                "Ljava/lang/Object;Ljava/lang/CharSequence;)Ljava/lang/CharSequence;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )
    total += n_cs
    return out, total

def patch_post_date_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    aid_re = re.compile(
        r"invoke-virtual\s+\{([vp]\d+)\},\s+Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getAid\(\)Ljava/lang/String;"
    )
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method "):
            body, i = _collect_method_body(lines, i + 1)
            body_txt = "\n".join(body)
            rc = _read_register_count(body)
            if (
                "onHolderSelected: awemeId=" in body_txt
                and "->bindPostDate" not in body_txt
                and rc <= 16
            ):
                am = aid_re.search(body_txt)
                if am:
                    reg = am.group(1)
                    if_re = re.compile(rf"^(\s*if-eqz\s+{re.escape(reg)},\s+:[^\s]+)")
                    patched_body: list[str] = []
                    inserted = False
                    for b in body:
                        if not inserted and if_re.match(b):
                            if "f4(ILcom/ss/android/ugc/aweme/feed/model/Aweme;)V" in line:
                                patched_body.append(
                                    f"    invoke-static {{p0, {reg}, p2}}, {HERTOK_HOOKS_DESC}->bindPostDatePair("
                                    "Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"
                                )
                            else:
                                patched_body.append(
                                    f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->bindPostDate("
                                    "Ljava/lang/Object;Ljava/lang/Object;)V"
                                )
                            inserted = True
                            hits += 1
                        patched_body.append(b)
                    body = patched_body
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    out_txt = "\n".join(out_lines) + ("\n" if text.endswith("\n") else "")
    return out_txt, hits


def patch_player_settings_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    sig_48 = "get(Ljava/lang/String;Ljava/lang/reflect/Type;Ljava/lang/Object;ZZ)Ljava/lang/Object;"
    sig_old = "LIZ(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;"
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and line.strip().endswith(sig_48) and " static " not in line:
            body, i = _collect_method_body(lines, i + 1)
            if not any("->resolvePlayerFlag(" in b for b in body):
                rc = _read_register_count(body)
                # sig_48 has 6 params (this + 5 args): requires >= 7 registers so v0 does not clobber p0 (this)
                if rc >= 7:
                    if rc <= 15:
                        hook = [
                            f"    invoke-static {{p1, p2}}, {HERTOK_HOOKS_DESC}->resolvePlayerFlag("
                            "Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;",
                            "    move-result-object v0",
                            "    if-eqz v0, :ht_player_flag",
                            "    return-object v0",
                            "    :ht_player_flag",
                        ]
                    else:
                        hook = [
                            f"    invoke-static/range {{p1 .. p2}}, {HERTOK_HOOKS_DESC}->resolvePlayerFlag("
                            "Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;",
                            "    move-result-object v0",
                            "    if-eqz v0, :ht_player_flag",
                            "    return-object v0",
                            "    :ht_player_flag",
                        ]
                    body = _insert_at_first_insn(body, hook)
                    hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        elif line.startswith(".method ") and line.strip().endswith(sig_old) and " static " in line:
            body, i = _collect_method_body(lines, i + 1)
            if not any("->resolvePlayerFlag(" in b for b in body) and _read_register_count(body) <= 15:
                hook = [
                    f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->resolvePlayerFlag("
                    "Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;",
                    "    move-result-object v0",
                    "    if-eqz v0, :ht_player_flag",
                    "    return-object v0",
                    "    :ht_player_flag",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_player_view_config_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        s = line.strip()
        if line.startswith(".method ") and (s.endswith("isUseSurfaceView()Z") or s.endswith("isUseSurfaceControl()Z")):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->shouldUseTextureVideo(" in b for b in body) and _read_register_count(body) >= 2:
                lbl = f":ht_surface_view_{hits}"
                hook = [
                    f"    invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldUseTextureVideo()Z",
                    "    move-result v0",
                    f"    if-eqz v0, {lbl}",
                    "    const/4 v0, 0x0",
                    "    return v0",
                    f"    {lbl}",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_avatar_shape_smali(text: str) -> tuple[str, int]:
    """Hook LX/07cD; avatars and LX/0OUy;, LX/08mU;, LX/09BH; Story/Live rings to match Material You shapes."""
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    draw_circle_re = re.compile(
        r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/graphics/Canvas;->"
        r"drawCircle\(FFFLandroid/graphics/Paint;\)V\s*$"
    )
    draw_arc_re = re.compile(
        r"^(\s*)invoke-virtual(/range)?\s+\{([^}]+)\},\s+Landroid/graphics/Canvas;->"
        r"drawArc\(Landroid/graphics/RectF;FFZLandroid/graphics/Paint;\)V\s*$"
    )
    round_field_re = re.compile(r"^(\s*)iput-boolean\s+([vp]\d+),\s+([vp]\d+),\s+LX/08Wi;->LIZIZ:Z\s*$")
    super_ondraw_re = re.compile(
        r"^(\s*)invoke-super\s+\{p0,\s+p1\},\s+Lcom/bytedance/lighten/loader/SmartImageView;->onDraw\(Landroid/graphics/Canvas;\)V\s*$"
    )
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        s = line.strip()
        if line.startswith(".method ") and s.endswith("LIZJ()V"):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->shouldRoundAvatarAsCircle(" in b for b in body):
                nb: list[str] = []
                for b in body:
                    rm = round_field_re.match(b)
                    if rm:
                        indent, vreg, _obj = rm.groups()
                        nb.append(f"{indent}invoke-static {{}}, {HERTOK_HOOKS_DESC}->shouldRoundAvatarAsCircle()Z")
                        nb.append(f"{indent}move-result {vreg}")
                        hits += 1
                    nb.append(b)
                body = nb
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        elif line.startswith(".method ") and (
            s.endswith("LJIIIZ(Landroid/graphics/Canvas;)V")
            or s.endswith("onDraw(Landroid/graphics/Canvas;)V")
        ):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->drawAvatarCircle(" in b for b in body):
                nb = []
                is_07cd = s.endswith("LJIIIZ(Landroid/graphics/Canvas;)V")
                for b in body:
                    dm = draw_circle_re.match(b)
                    if dm:
                        indent, rng, regs = dm.groups()
                        suffix = rng or ""
                        nb.append(
                            f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->drawAvatarCircle("
                            "Landroid/graphics/Canvas;FFFLandroid/graphics/Paint;)V"
                        )
                        hits += 1
                        continue
                    if is_07cd:
                        sm = super_ondraw_re.match(b)
                        if sm and _read_register_count(body) <= 15:
                            indent = sm.group(1)
                            nb.append(f"{indent}invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->clipAvatarCanvas(Landroid/view/View;Landroid/graphics/Canvas;)I")
                            nb.append(f"{indent}move-result v0")
                            nb.append(b)
                            nb.append(f"{indent}invoke-static {{p1, v0}}, {HERTOK_HOOKS_DESC}->restoreAvatarCanvas(Landroid/graphics/Canvas;I)V")
                            hits += 1
                            continue
                    nb.append(b)
                body = nb
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        elif line.startswith(".method ") and (
            s.endswith("LJFF(Landroid/graphics/Canvas;)V")
            or s.endswith("LIZJ(Landroid/graphics/Canvas;)V")
        ):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->drawAvatarRingArc(" in b for b in body):
                nb = []
                for b in body:
                    am = draw_arc_re.match(b)
                    if am:
                        indent, rng, regs = am.groups()
                        suffix = rng or ""
                        nb.append(
                            f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->drawAvatarRingArc("
                            "Landroid/graphics/Canvas;Landroid/graphics/RectF;FFZLandroid/graphics/Paint;)V"
                        )
                        hits += 1
                        continue
                    nb.append(b)
                body = nb
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_settings_entry_smali(text: str) -> tuple[str, int]:
    """Wrap SettingsComposeRvmpFragment.onCreateView() to embed the native HerTok Settings tab."""
    return _inject_before_return(
        text,
        method_sig="onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;",
        hook_fn=lambda reg, total_regs: (
            [
                f"    invoke-static {{p0, {reg}}}, {HERTOK_HOOKS_DESC}->wrapSettingsView("
                "Ljava/lang/Object;Landroid/view/View;)Landroid/view/View;",
                f"    move-result-object {reg}",
            ]
            if (total_regs <= 16 and reg and reg != "p0")
            else []
        ),
    )


def patch_texture_updated_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out_lines: list[str] = []
    i = 0
    hits = 0
    sig_re = re.compile(
        r"^\.method\s+public\s+(?:(?:final|synthetic|synchronized|bridge)\s+)*"
        r"onSurfaceTextureUpdated\(Landroid/graphics/SurfaceTexture;\)V$"
    )
    while i < len(lines):
        line = lines[i]
        out_lines.append(line)
        if line.startswith(".method ") and sig_re.match(line.strip()):
            body, i = _collect_method_body(lines, i + 1)
            if not any("->onTextureUpdated(" in b for b in body):
                hook = [
                    f"    invoke-static/range {{p1 .. p1}}, {HERTOK_HOOKS_DESC}->onTextureUpdated("
                    "Landroid/graphics/SurfaceTexture;)V",
                ]
                body = _insert_at_first_insn(body, hook)
                hits += 1
            out_lines.extend(body)
            if i < len(lines):
                out_lines.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out_lines) + trailing, hits


def patch_rail_assem_smali(text: str, hook_method: str) -> tuple[str, int]:
    return _inject_before_return(
        text,
        method_sig="onViewCreated(Landroid/view/View;)V",
        hook_fn=lambda _reg, _regs: [
            f"    invoke-static/range {{p1 .. p1}}, {HERTOK_HOOKS_DESC}->{hook_method}(Ljava/lang/Object;)V",
        ],
    )


def patch_rail_digg_smali(text: str) -> tuple[str, int]:
    """Hook VideoDiggAssem view creation, Aweme rebind (T1), and like toggle (gs) to prevent recycled red hearts."""
    out, total = patch_rail_assem_smali(text, "bindRailDigg")
    out, n_bind = _inject_before_return(
        out,
        method_sig="T1(Ljava/lang/Object;)V",
        hook_fn=lambda _reg, total_regs: [
            (
                f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->syncDiggHeartBind("
                "Ljava/lang/Object;Ljava/lang/Object;)V"
                if total_regs <= 16
                else f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->syncDiggHeartBind("
                "Ljava/lang/Object;Ljava/lang/Object;)V"
            ),
        ],
    )
    total += n_bind
    out, n_tog = _inject_before_return(
        out,
        method_sig="gs(Z)V",
        hook_fn=lambda _reg, total_regs: [
            (
                f"    invoke-static {{p0, p1}}, {HERTOK_HOOKS_DESC}->syncDiggHeartToggle("
                "Ljava/lang/Object;Z)V"
                if total_regs <= 16
                else f"    invoke-static/range {{p0 .. p1}}, {HERTOK_HOOKS_DESC}->syncDiggHeartToggle("
                "Ljava/lang/Object;Z)V"
            ),
        ],
    )
    return out, total + n_tog


def patch_card_corners_smali(text: str) -> tuple[str, int]:
    total = 0
    out = text
    for sig in (
        "<init>(Landroid/content/Context;)V",
        "<init>(Landroid/content/Context;Landroid/util/AttributeSet;)V",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->applyCardCorners(Landroid/view/View;)V",
            ],
        )
        total += n
    return out, total


def patch_profile_bio_smali(text: str) -> tuple[str, int]:
    """Hook ProfileHeaderBioBaseComponent.Gb(ProfileComponents) to attach Profile Anthem, Account Age & Watch History inside the real Bio LinearLayout."""
    return _inject_before_return(
        text,
        method_sig="Gb(Lcom/ss/android/ugc/profile/platform/base/data/ProfileComponents;)V",
        hook_fn=lambda _reg, _regs: [
            f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->onProfileBioBound(Ljava/lang/Object;)V",
        ],
    )


def patch_top_tab_strip_smali(text: str) -> tuple[str, int]:
    """Hook MainTabStrip setup and page-selection updates to apply live Top Bar tab hiding & container styling."""
    total = 0
    out = text
    for sig in (
        "<init>(Landroid/widget/FrameLayout;)V",
        "LIZIZ(Z)V",
        "onPageSelected(I)V",
    ):
        out, n = _inject_before_return(
            out,
            method_sig=sig,
            hook_fn=lambda _reg, _regs: [
                f"    invoke-static/range {{p0 .. p0}}, {HERTOK_HOOKS_DESC}->onMainTabStripUpdated(Ljava/lang/Object;)V",
            ],
        )
        total += n
    return out, total

def patch_logo_watermark_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _LOGO_DRAW_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->drawWatermarkBitmap("
            "Landroid/graphics/Canvas;Landroid/graphics/Bitmap;FFLandroid/graphics/Paint;)V"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_profile_sort_popup_smali(text: str) -> tuple[str, int]:
    """Hook LX/0je4.LIZIZ(Context, AwemePagerVM) right before returning the inflated popup view."""
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    hits = 0
    sig = "LIZIZ(Landroid/content/Context;Lcom/ss/android/ugc/profile/platform/framework/aweme/profile/widget/awemepager/AwemePagerVM;)Landroid/view/View;"
    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and sig in line:
            body, i = _collect_method_body(lines, i + 1)
            if any("->enhanceProfileSortPopup(" in b for b in body):
                out.extend(body)
            else:
                for b in body:
                    rm = _RETURN_RE.match(b)
                    if rm and rm.group(2) == "return-object" and (rm.group(3) or ""):
                        reg = rm.group(3)
                        out.append(
                            f"    invoke-static {{p0, {reg}, p1, p2}}, {HERTOK_HOOKS_DESC}->enhanceProfileSortPopup("
                            "Ljava/lang/Object;Landroid/view/View;Landroid/content/Context;Ljava/lang/Object;)V"
                        )
                        hits += 1
                    out.append(b)
            if i < len(lines):
                out.append(lines[i])
        i += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_field_reads_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for idx, line in enumerate(lines):
        out.append(line)
        m = _IGET_RE.match(line)
        if not m:
            continue
        # Guard against already-hooked adjacent line
        if idx + 1 < len(lines) and HERTOK_HOOKS_DESC in lines[idx + 1]:
            continue
        indent, dst_reg, obj_reg, owner, field_name, field_type = m.groups()
        if owner == "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;" and field_name == "items":
            if dst_reg != obj_reg:
                out.append(
                    f"{indent}invoke-static {{{obj_reg}, {dst_reg}}}, {HERTOK_HOOKS_DESC}->rawFeedItems("
                    "Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;Ljava/util/List;)Ljava/util/List;"
                )
            else:
                out.append(f"{indent}invoke-static {{{dst_reg}}}, {HERTOK_HOOKS_DESC}->rawFeedItems(Ljava/util/List;)Ljava/util/List;")
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1
        elif owner == "Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;" and field_name == "mItems":
            out.append(f"{indent}invoke-static {{{dst_reg}}}, {HERTOK_HOOKS_DESC}->filterSearchItems(Ljava/util/List;)Ljava/util/List;")
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1
        elif owner == "Lcom/ss/android/ugc/aweme/feed/model/VideoControl;" and field_name == "allowDownload":
            out.append(f"{indent}invoke-static {{{dst_reg}}}, {HERTOK_HOOKS_DESC}->allowDownload(Ljava/lang/Boolean;)Ljava/lang/Boolean;")
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1
        elif owner == "Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;" and field_name in (
            "ownerWatermarkImage",
            "userWatermarkImage",
        ):
            if dst_reg != obj_reg:
                out.append(
                    f"{indent}invoke-static {{{obj_reg}, {dst_reg}}}, {HERTOK_HOOKS_DESC}->cleanPhotoWatermark("
                    "Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;)"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;"
                )
            else:
                out.append(
                    f"{indent}invoke-static {{{dst_reg}}}, {HERTOK_HOOKS_DESC}->cleanPhotoWatermarkNull("
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;)"
                    "Lcom/ss/android/ugc/aweme/base/model/UrlModel;"
                )
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1
        elif owner == "Lcom/ss/android/ugc/aweme/profile/model/User;" and field_name == "nickname" and dst_reg != obj_reg:
            out.append(
                f"{indent}invoke-static {{{obj_reg}, {dst_reg}}}, {HERTOK_HOOKS_DESC}->onNicknameFieldRead("
                "Lcom/ss/android/ugc/aweme/profile/model/User;Ljava/lang/String;)Ljava/lang/String;"
            )
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1
        elif owner == "Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;" and field_name == "nickname" and dst_reg != obj_reg:
            out.append(
                f"{indent}invoke-static {{{obj_reg}, {dst_reg}}}, {HERTOK_HOOKS_DESC}->onProfileNicknameRead("
                "Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;Ljava/lang/String;)Ljava/lang/String;"
            )
            out.append(f"{indent}move-result-object {dst_reg}")
            hits += 1

    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_telephony_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _TELEPHONY_INVOKE_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs, method, param_int, ret_type = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, "
            f"{HERTOK_HOOKS_DESC}->{method}({TELEPHONY_DESC}{param_int}){ret_type}"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_subscription_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m1 = _SUB_STATIC_RE.match(line)
        if m1:
            indent, method = m1.groups()
            out.append(f"{indent}invoke-static {{}}, {HERTOK_HOOKS_DESC}->{method}()I")
            hits += 1
            continue
        m2 = _SUB_INFO_RE.match(line)
        if m2:
            indent, rng, regs = m2.groups()
            suffix = rng or ""
            out.append(f"{indent}invoke-static{suffix} {{{regs}}}, {HERTOK_HOOKS_DESC}->subInfoCount(Ljava/lang/Object;)I")
            hits += 1
            continue
        out.append(line)
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_clipboard_smali(text: str) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _CLIPBOARD_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, "
            f"{HERTOK_HOOKS_DESC}->setPrimaryClip({CLIPBOARD_DESC}Landroid/content/ClipData;)V"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def patch_im_inner_push_smali(text: str) -> tuple[str, int]:
    """Guard stripped base-APK string resource IDs (e.g. 0x7f1140b9) in IM inner push compensation."""
    lines = text.splitlines()
    out: list[str] = []
    hits = 0
    for line in lines:
        m = _CTX_GET_STRING_RE.match(line)
        if not m:
            out.append(line)
            continue
        indent, rng, regs = m.groups()
        suffix = rng or ""
        out.append(
            f"{indent}invoke-static{suffix} {{{regs}}}, "
            f"{HERTOK_HOOKS_DESC}->safeGetString(Landroid/content/Context;I)Ljava/lang/String;"
        )
        hits += 1
    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, hits



def _collect_method_body(lines: list[str], start_idx: int) -> tuple[list[str], int]:
    body: list[str] = []
    i = start_idx
    while i < len(lines) and not lines[i].startswith(".end method"):
        body.append(lines[i])
        i += 1
    return body, i


def _read_register_count(body: list[str]) -> int:
    for line in body:
        m = _REGISTERS_RE.match(line)
        if m:
            return int(m.group(1))
    return 16


def _insert_at_first_insn(body: list[str], hook_lines: list[str]) -> list[str]:
    in_annotation = False
    in_param = False
    insert_at = len(body)
    for idx, ln in enumerate(body):
        s = ln.strip()
        if s.startswith(".annotation "):
            in_annotation = True
            continue
        if s == ".end annotation":
            in_annotation = False
            continue
        if in_annotation:
            continue
        if s.startswith(".param "):
            # Skip parameter sub-annotations until .end param if present
            if any(b.strip() == ".end param" for b in body[idx + 1 : idx + 15]):
                in_param = True
            continue
        if s == ".end param":
            in_param = False
            continue
        if in_param:
            continue
        if not s or s.startswith((".registers", ".locals", ".prologue", ".line", ".local")):
            continue
        insert_at = idx
        break
    return body[:insert_at] + hook_lines + body[insert_at:]


def _inject_before_return(text: str, method_sig: str, hook_fn) -> tuple[str, int]:
    lines = text.splitlines()
    out: list[str] = []
    i = 0
    injected = 0

    while i < len(lines):
        line = lines[i]
        out.append(line)
        if line.startswith(".method ") and line.strip().endswith(method_sig):
            body, i = _collect_method_body(lines, i + 1)
            reg_count = _read_register_count(body)
            already = any(HERTOK_HOOKS_DESC in b for b in body)
            if already:
                out.extend(body)
            else:
                for b in body:
                    rm = _RETURN_RE.match(b)
                    if rm:
                        reg = rm.group(3) or ""
                        extra = hook_fn(reg, reg_count)
                        if extra:
                            out.extend(extra)
                            injected += 1
                    out.append(b)
            if i < len(lines):
                out.append(lines[i])
        i += 1

    trailing = "\n" if text.endswith("\n") else ""
    return "\n".join(out) + trailing, injected


def patch_target_dexes(
    apk_path: Path,
    smali_jar: Path,
    min_api: int = 23,
    max_workers: int = 2,
    cache_dir: Path | None = None,
) -> tuple[dict[str, bytes], DexPatchReport]:
    """Scan all DEX entries dynamically, disassemble & patch matching DEXes, and reassemble."""
    hooks_ver = hashlib.sha256(Path(__file__).read_bytes()).hexdigest()[:12]
    if cache_dir is not None:
        cache_dir.mkdir(parents=True, exist_ok=True)

    targets: list[tuple[str, dict[str, object], str]] = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        dex_names = sorted(
            [n for n in zf.namelist() if "/" not in n and n.startswith("classes") and n.endswith(".dex")],
            key=lambda s: int(s[7:-4] or "1"),
        )
        for dn in dex_names:
            raw_dex = zf.read(dn)
            info = inspect_dex_targets(raw_dex)
            if (
                info["models"]
                or info["has_logo_anchor"]
                or info["has_fields"]
                or info["has_telephony"]
                or info["has_subscription"]
                or info["has_clipboard"]
                or info["has_pink_literal"]
                or info.get("has_texture_defs")
                or info.get("has_textview_settext")
            ):
                d_hash = hashlib.sha256(raw_dex).hexdigest()[:16]
                targets.append((dn, info, d_hash))

    tmp_dir = Path(tempfile.mkdtemp(prefix="hertok_dex_"))
    overrides: dict[str, bytes] = {}
    agg_counts: dict[str, int] = {}
    modified: list[str] = []

    def process_one(dn: str, info: dict[str, object], d_hash: str):
        meta_file = cache_dir / f"{dn}_{d_hash}_{hooks_ver}.json" if cache_dir else None
        dex_file = cache_dir / f"{dn}_{d_hash}_{hooks_ver}.dex" if cache_dir else None
        if meta_file is not None and meta_file.exists():
            try:
                cached_counts = json.loads(meta_file.read_text(encoding="utf-8"))
                if sum(cached_counts.values()) == 0:
                    return dn, None, cached_counts
                if dex_file is not None and dex_file.exists():
                    return dn, dex_file.read_bytes(), cached_counts
            except Exception:
                pass

        dex_work = tmp_dir / dn.replace(".", "_")
        smali_dir = dex_work / "smali"
        out_dex = dex_work / "out.dex"
        dex_work.mkdir(parents=True, exist_ok=True)
        try:
            subprocess.run(
                [
                    "java",
                    "-cp",
                    str(smali_jar),
                    "com.android.tools.smali.baksmali.Main",
                    "d",
                    f"{apk_path}/{dn}",
                    "--di",
                    "false",
                    "--ac",
                    "false",
                    "-j",
                    "2",
                    "-o",
                    str(smali_dir),
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            counts = patch_smali_directory(smali_dir, info)
            if sum(counts.values()) == 0:
                if meta_file is not None:
                    tmp_m = meta_file.with_suffix(".tmp")
                    tmp_m.write_text(json.dumps(counts), encoding="utf-8")
                    tmp_m.replace(meta_file)
                return dn, None, counts
            subprocess.run(
                [
                    "java",
                    "-cp",
                    str(smali_jar),
                    "com.android.tools.smali.smali.Main",
                    "a",
                    "-a",
                    str(min_api),
                    "-j",
                    "2",
                    str(smali_dir),
                    "-o",
                    str(out_dex),
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            patched = out_dex.read_bytes()
            if cache_dir is not None and dex_file is not None and meta_file is not None:
                tmp_d = dex_file.with_suffix(".tmp")
                tmp_d.write_bytes(patched)
                tmp_d.replace(dex_file)
                tmp_m = meta_file.with_suffix(".tmp")
                tmp_m.write_text(json.dumps(counts), encoding="utf-8")
                tmp_m.replace(meta_file)
            return dn, patched, counts
        finally:
            if dex_work.exists():
                subprocess.run(
                    ["cmd", "/c", "rmdir", "/s", "/q", str(dex_work)],
                    check=False,
                    stdout=subprocess.DEVNULL,
                    stderr=subprocess.DEVNULL,
                )

    try:
        workers = max(1, min(max_workers, len(targets) or 1))
        with ThreadPoolExecutor(max_workers=workers) as pool:
            futs = [pool.submit(process_one, dn, info, d_hash) for dn, info, d_hash in targets]
            for fut in as_completed(futs):
                dn, patched_bytes, counts = fut.result()
                for k, v in counts.items():
                    if v:
                        agg_counts[k] = agg_counts.get(k, 0) + v
                if patched_bytes is not None:
                    overrides[dn] = patched_bytes
                    modified.append(dn)
    finally:
        if tmp_dir.exists():
            subprocess.run(["cmd", "/c", "rmdir", "/s", "/q", str(tmp_dir)], check=False, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        shutil.rmtree(tmp_dir, ignore_errors=True)

    modified.sort(key=lambda s: int(s[7:-4] or "1"))
    return overrides, DexPatchReport(modified_dexes=modified, hook_counts=agg_counts)
