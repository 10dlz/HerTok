# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""Clean-room unit & provenance tests for builder modules."""

from __future__ import annotations

from pathlib import Path
import shutil
import subprocess
import tempfile
import unittest
import zipfile

from builder.apk_io import ApkEntrySpec, list_dex_entries, next_dex_name, rebuild_apk, verify_stored_alignment
from builder.binary_xml import ANDROID_NS, build_vector_axml, parse_axml, patch_manifest
from builder.dex_hooks import (
    patch_account_impl_smali,
    patch_acl_common_share_smali,
    patch_author_date_smali,
    patch_card_corners_smali,
    patch_clipboard_smali,
    patch_comment_cell_smali,
    patch_desc_date_smali,
    patch_edge_speedup_smali,
    patch_experiment_reader_smali,
    patch_feed_item_list_smali,
    patch_field_reads_smali,
    patch_ghost_profile_smali,
    patch_ghost_read_smali,
    patch_ghost_recall_smali,
    patch_ghost_story_smali,
    patch_ghost_typing_smali,
    patch_google_auth_smali,
    patch_logo_watermark_smali,
    patch_music_smali,
    patch_pink_accent_smali,
    patch_player_config_smali,
    patch_player_controller_smali,
    patch_player_settings_smali,
    patch_player_view_config_smali,
    patch_post_date_smali,
    patch_push_guide_smali,
    patch_rail_assem_smali,
    patch_settings_group_smali,
    patch_settings_manager_smali,
    patch_settings_rows_smali,
    patch_streak_service_smali,
    patch_subscription_smali,
    patch_telephony_smali,
    patch_textview_settext_smali,
    patch_texture_updated_smali,
    patch_tux_icon_accent_smali,
    patch_tux_text_view_smali,
    patch_user_profile_info_smali,
    patch_im_contact_smali,
    patch_user_smali,
    patch_video_smali,
    patch_wavy_seekbar_smali,
)
from builder.res_icons import build_adaptive_layer_vector

ROOT_DIR = Path(__file__).resolve().parent.parent


class BuilderTests(unittest.TestCase):
    def test_vector_axml_roundtrip(self) -> None:
        raw = build_adaptive_layer_vector("foreground")
        doc = parse_axml(raw)
        self.assertEqual(doc.root.name, "vector")
        self.assertGreaterEqual(len(doc.root.children), 2)
        w_attr = doc.root.get_attr("width", ns=ANDROID_NS)
        self.assertIsNotNone(w_attr)
        self.assertEqual(w_attr.res_id, 0x01010159)

    def test_manifest_patch_and_idempotency(self) -> None:
        sample_apk = Path(
            r"C:\Users\Home\.gemini\antigravity\brain\b1fd5a37-f856-47d4-ac2e-ce142cf2a2f4\scratch\tiktok-47-2-41.apk"
        )
        if not sample_apk.exists():
            self.skipTest("Base APK fixture absent in scratch")

        with zipfile.ZipFile(sample_apk, "r") as zf:
            orig = zf.read("AndroidManifest.xml")

        patched_once = patch_manifest(orig)
        patched_twice = patch_manifest(patched_once)
        doc = parse_axml(patched_twice)

        app = next(c for c in doc.root.children if c.name == "application")
        self.assertEqual(app.get_attr("label").data_value, "HerTok")

        providers = [
            c
            for c in app.children
            if c.name == "provider" and c.get_attr("name") and c.get_attr("name").data_value == "xyz.dlz10.hertok.HerTokProvider"
        ]
        activities = [
            c
            for c in app.children
            if c.name == "activity" and c.get_attr("name") and c.get_attr("name").data_value == "xyz.dlz10.hertok.HerTokStudioActivity"
        ]
        self.assertEqual(len(providers), 1)
        self.assertEqual(len(activities), 1)
        self.assertEqual(providers[0].get_attr("authorities").data_value, "com.zhiliaoapp.musically.hertok.provider")

        perm_names = {
            c.get_attr("name").data_value
            for c in doc.root.children
            if c.name == "uses-permission" and c.get_attr("name") is not None
        }
        self.assertIn("android.permission.POST_NOTIFICATIONS", perm_names)
        self.assertIn("android.permission.REQUEST_INSTALL_PACKAGES", perm_names)

    def test_apk_io_alignment_and_signature_strip(self) -> None:
        tmp = Path(tempfile.mkdtemp(prefix="ht_apkio_"))
        try:
            src = tmp / "in.apk"
            dst = tmp / "out.apk"
            with zipfile.ZipFile(src, "w") as zf:
                zf.writestr("META-INF/MANIFEST.MF", b"Manifest-Version: 1.0\n", compress_type=zipfile.ZIP_DEFLATED)
                zf.writestr("META-INF/CERT.RSA", b"\x30\x82", compress_type=zipfile.ZIP_DEFLATED)
                zf.writestr("odd.txt", b"123", compress_type=zipfile.ZIP_STORED)
                zf.writestr("resources.arsc", b"ARSC_DATA_012345", compress_type=zipfile.ZIP_STORED)
                zf.writestr("classes.dex", b"dex\n035\x00", compress_type=zipfile.ZIP_DEFLATED)
                zf.writestr("classes2.dex", b"dex\n035\x00", compress_type=zipfile.ZIP_DEFLATED)

            self.assertEqual(list_dex_entries(src), ["classes.dex", "classes2.dex"])
            self.assertEqual(next_dex_name(list_dex_entries(src)), "classes3.dex")

            res = rebuild_apk(
                src,
                dst,
                overrides={"classes.dex": b"NEW_DEX"},
                additions=[ApkEntrySpec("classes3.dex", b"RT_DEX", zipfile.ZIP_DEFLATED)],
            )
            self.assertEqual(res["replaced"], 1)
            self.assertEqual(res["added"], 1)
            self.assertEqual(verify_stored_alignment(dst), [])

            with zipfile.ZipFile(dst, "r") as zf:
                names = set(zf.namelist())
                self.assertNotIn("META-INF/MANIFEST.MF", names)
                self.assertNotIn("META-INF/CERT.RSA", names)
                self.assertIn("classes3.dex", names)
                self.assertEqual(zf.read("classes.dex"), b"NEW_DEX")
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    def test_smali_hooks_and_real_assemble(self) -> None:
        feed_smali = """.class public Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;
.super Ljava/lang/Object;
.method public getItems()Ljava/util/List;
    .registers 3
    iget-object v0, p0, Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;->items:Ljava/util/List;
    return-object v0
.end method
"""
        acl_smali = """.class public final Lcom/ss/android/ugc/aweme/feed/model/ACLCommonShare;
.super Ljava/lang/Object;
.method public final getCode()I
    .registers 2
    const/4 v0, 0x1
    return v0
.end method
.method public final getMute()Z
    .registers 2
    const/4 v0, 0x1
    return v0
.end method
"""
        tel_smali = """.class public final LX/FakeRegion;
.super Ljava/lang/Object;
.method public static readIso(Landroid/telephony/TelephonyManager;)Ljava/lang/String;
    .registers 2
    invoke-virtual {p0}, Landroid/telephony/TelephonyManager;->getSimCountryIso()Ljava/lang/String;
    move-result-object v0
    invoke-virtual/range {p0 .. p0}, Landroid/telephony/TelephonyManager;->getNetworkCountryIso()Ljava/lang/String;
    move-result-object v0
    const/4 v0, 0x1
    invoke-virtual {p0, v0}, Landroid/telephony/TelephonyManager;->createForSubscriptionId(I)Landroid/telephony/TelephonyManager;
    move-result-object v0
    return-object v0
.end method
"""
        patched_feed, n_feed = patch_feed_item_list_smali(feed_smali)
        patched_feed_2, n_feed_2 = patch_feed_item_list_smali(patched_feed)
        self.assertEqual(n_feed, 1)
        self.assertEqual(n_feed_2, 0)
        self.assertIn("HerTokHooks;->filterFeedItems", patched_feed)

        patched_acl, n_acl = patch_acl_common_share_smali(acl_smali)
        self.assertEqual(n_acl, 2)
        self.assertIn("HerTokHooks;->aclCode", patched_acl)
        self.assertIn("HerTokHooks;->aclMute", patched_acl)

        patched_user, n_user = patch_user_smali(
            ".method public getDownloadSetting()I\n    .registers 2\n    const/4 v0, 0x3\n    return v0\n.end method\n"
        )
        self.assertEqual(n_user, 1)
        self.assertIn("HerTokHooks;->userDownloadSetting", patched_user)

        patched_vid, n_vid = patch_video_smali(
            ".method public final getDownloadAddr()Lcom/ss/android/ugc/aweme/base/model/UrlModel;\n"
            "    .registers 2\n    const/4 v0, 0x0\n    return-object v0\n.end method\n"
            ".method public final getPlayAddr()Lcom/ss/android/ugc/aweme/feed/model/VideoUrlModel;\n"
            "    .registers 3\n    const/4 v0, 0x0\n    return-object v0\n.end method\n"
        )
        self.assertEqual(n_vid, 2)
        self.assertIn("HerTokHooks;->resolveDownloadAddr", patched_vid)
        self.assertIn("HerTokHooks;->observePlayAddr", patched_vid)

        patched_tel, n_tel = patch_telephony_smali(tel_smali)
        self.assertEqual(n_tel, 3)
        self.assertIn("invoke-static {p0}, Lxyz/dlz10/hertok/HerTokHooks;->getSimCountryIso", patched_tel)
        self.assertIn("invoke-static/range {p0 .. p0}, Lxyz/dlz10/hertok/HerTokHooks;->getNetworkCountryIso", patched_tel)
        self.assertIn("invoke-static {p0, v0}, Lxyz/dlz10/hertok/HerTokHooks;->createForSubscriptionId", patched_tel)

        desc_smali = """.class public final LX/FakeDesc;
.super Ljava/lang/Object;
.method public final formatDesc(Lcom/ss/android/ugc/aweme/feed/model/Aweme;)Ljava/lang/String;
    .registers 3
    invoke-virtual {p1}, Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getDesc()Ljava/lang/String;
    move-result-object v0
    return-object v0
.end method
"""
        patched_desc, n_desc = patch_desc_date_smali(desc_smali)
        self.assertEqual(n_desc, 1)
        self.assertIn("HerTokHooks;->descWithDate", patched_desc)

        rail_smali = """.class public final LX/FakeRail;
.super Ljava/lang/Object;
.method public final onViewCreated(Landroid/view/View;)V
    .registers 20
    return-void
.end method
"""
        patched_rail, n_rail = patch_rail_assem_smali(rail_smali, "bindRailDigg")
        self.assertEqual(n_rail, 1)
        self.assertIn("invoke-static/range {p1 .. p1}, Lxyz/dlz10/hertok/HerTokHooks;->bindRailDigg", patched_rail)

        corners_smali = """.class public LX/FakeCorners;
.super Landroid/widget/FrameLayout;
.method public constructor <init>(Landroid/content/Context;)V
    .registers 3
    invoke-direct {p0, p1}, Landroid/widget/FrameLayout;-><init>(Landroid/content/Context;)V
    return-void
.end method
"""
        patched_corners, n_corners = patch_card_corners_smali(corners_smali)
        self.assertEqual(n_corners, 1)
        self.assertIn("HerTokHooks;->applyCardCorners", patched_corners)

        push_smali = """.class public final Lcom/ss/android/ugc/aweme/unifiedauth/push/UniAuthGuidePopupServiceImpl;
.super Ljava/lang/Object;
.method public final LIZ()Z
    .registers 5
    const/4 v0, 0x1
    return v0
.end method
.method public final LJI(Landroid/content/Context;LX/1HCC;Lcom/ss/android/ugc/aweme/unifiedauthapi/model/UnifiedAuthPopupConfig;)V
    .registers 6
    return-void
.end method
"""
        patched_push, n_push = patch_push_guide_smali(push_smali)
        self.assertEqual(n_push, 2)
        self.assertIn("ht_push_liz_allow", patched_push)
        self.assertIn("ht_push_allow", patched_push)

        pc_smali = """.class public LX/FakePlayerController;
.super Ljava/lang/Object;
.method public final onPlayCompleted(Ljava/lang/String;)V
    .registers 3
    return-void
.end method
.method public final onPlayProgressChange(Ljava/lang/String;JJ)V
    .registers 20
    return-void
.end method
"""
        patched_pc, n_pc = patch_player_controller_smali(pc_smali)
        self.assertEqual(n_pc, 2)
        self.assertIn("onPlayerCompleted", patched_pc)
        self.assertIn("onPlayerProgress", patched_pc)

        spd_smali = """.class public final LX/FakeSpeed;
.super Ljava/lang/Object;
.method public final zq(F)V
    .registers 4
    return-void
.end method
"""
        patched_spd, n_spd = patch_edge_speedup_smali(spd_smali)
        self.assertEqual(n_spd, 1)
        self.assertIn("resolveHoldSpeed", patched_spd)

        hdr_smali = """.class public LX/FakePlayerCfg;
.super Ljava/lang/Object;
.method public isForceHdrOff()Z
    .registers 4
    const/4 v0, 0x0
    return v0
.end method
"""
        patched_hdr, n_hdr = patch_player_config_smali(hdr_smali)
        self.assertEqual(n_hdr, 1)
        self.assertIn("shouldForceHdrOff", patched_hdr)

        wavy_smali = """.class public final LX/FakeSeek;
.super Landroid/widget/SeekBar;
.method public final onDraw(Landroid/graphics/Canvas;)V
    .registers 4
    invoke-super {p0, p1}, Landroid/widget/SeekBar;->onDraw(Landroid/graphics/Canvas;)V
    return-void
.end method
"""
        patched_wavy, n_wavy = patch_wavy_seekbar_smali(wavy_smali)
        self.assertEqual(n_wavy, 1)
        self.assertIn("drawWavySeek", patched_wavy)

        cmt_smali = """.class public LX/FakeCommentCell;
.super Ljava/lang/Object;
.method public final onItemViewCreated()V
    .registers 4
    invoke-virtual {v0, v1}, Landroid/view/View;->setOnLongClickListener(Landroid/view/View$OnLongClickListener;)V
    return-void
.end method
.method public g7(LX/0oPU;)V
    .registers 20
    return-void
.end method
"""
        patched_cmt, n_cmt = patch_comment_cell_smali(cmt_smali)
        self.assertEqual(n_cmt, 2)
        self.assertIn("attachCommentLongClick", patched_cmt)
        self.assertIn("bindCommentCell", patched_cmt)

        streak_smali = """.class public final Lcom/ss/android/ugc/aweme/im/streak/impl/StreakService;
.super Ljava/lang/Object;
.method public final LJIJJLI(Ljava/lang/String;Z)Lcom/ss/android/ugc/aweme/im/streak/api/StreakData;
    .registers 4
    const/4 v0, 0x0
    return-object v0
.end method
"""
        patched_streak, n_streak = patch_streak_service_smali(streak_smali)
        self.assertEqual(n_streak, 1)
        self.assertIn("observeStreak", patched_streak)

        typing_smali = """.class public final LX/FakeTyping;
.super Ljava/lang/Object;
.method public final LIZ(Ljava/lang/String;)V
    .registers 4
    return-void
.end method
"""
        patched_typing, n_typing = patch_ghost_typing_smali(typing_smali)
        self.assertEqual(n_typing, 1)
        self.assertIn("shouldGhostTyping", patched_typing)

        read_smali = """.class public final LX/0RcG;
.super Ljava/lang/Object;
.method public final LJIIJJI(ILcom/bytedance/im/core/proto/MarkConversationReadRequestBody;Ljava/lang/String;I)V
    .registers 7
    return-void
.end method
"""
        patched_read, n_read = patch_ghost_read_smali(read_smali)
        self.assertEqual(n_read, 1)
        self.assertIn("shouldGhostRead", patched_read)

        recall_smali = """.class public final LX/0RdK;
.super Ljava/lang/Object;
.method public final LIZ(Lcom/bytedance/im/core/proto/MessageBody;)LX/0Rdv;
    .registers 6
    new-instance v0, LX/0RZz;
    invoke-direct {v0}, LX/0RZz;-><init>()V
    return-object v0
.end method
"""
        patched_recall, n_recall = patch_ghost_recall_smali(recall_smali)
        self.assertEqual(n_recall, 1)
        self.assertIn("shouldKeepRecalled", patched_recall)
        self.assertIn("recordRecallSuppressed", patched_recall)

        pv_smali = """.class public final LX/FakePV;
.super Ljava/lang/Object;
.method public final w43()V
    .registers 12
    sget-object v7, Lcom/ss/android/ugc/profile/business/ci/viewer/api/ProfileViewerApiService;->LIZIZ:Lcom/ss/android/ugc/profile/business/ci/viewer/api/ProfileViewerApiService;
    invoke-virtual {v7, v1, v2, v3}, Lcom/ss/android/ugc/profile/business/ci/viewer/api/ProfileViewerApiService;->reportView(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)LX/19ZK;
    move-result-object v8
    invoke-virtual {v8, v1, v2}, LX/19ZK;->LJJZ(LX/05DQ;LX/05DQ;)LX/014K;
    return-void
.end method
"""
        patched_pv, n_pv = patch_ghost_profile_smali(pv_smali)
        self.assertEqual(n_pv, 1)
        self.assertIn("shouldGhostProfile", patched_pv)
        self.assertIn("ht_pv_skip_0", patched_pv)

        story_smali = """.class public final LX/FakeStats;
.super Ljava/lang/Object;
.method public static LIZIZ(LX/1KxI;)V
    .registers 6
    return-void
.end method
"""
        patched_story, n_story = patch_ghost_story_smali(story_smali)
        self.assertEqual(n_story, 1)
        self.assertIn("shouldGhostStoryStats", patched_story)

        gauth_smali = """.class public final Lcom/bytedance/lobby/google/GoogleAuth;
.super Ljava/lang/Object;
.method public final isAvailable()Z
    .registers 4
    const/4 v0, 0x1
    return v0
.end method
"""
        patched_gauth, n_gauth = patch_google_auth_smali(gauth_smali)
        self.assertEqual(n_gauth, 1)
        self.assertIn("shouldUseBrowserGoogleAuth", patched_gauth)

        tux_smali = """.class public final Lcom/bytedance/tux/icon/TuxIconView;
.super Landroid/widget/ImageView;
.method public final setTintColor(I)V
    .registers 3
    return-void
.end method
.method public final setTintColorStateList$tux_theme_release(Landroid/content/res/ColorStateList;)V
    .registers 3
    return-void
.end method
"""
        patched_tux, n_tux = patch_tux_icon_accent_smali(tux_smali)
        self.assertEqual(n_tux, 2)
        self.assertIn("remapAccentColor", patched_tux)
        self.assertIn("remapColorStateList", patched_tux)

        pink_smali = """.class public final LX/FakePink;
.super Ljava/lang/Object;
.method public static colorIt()Landroid/content/res/ColorStateList;
    .registers 2
    const v0, -0x1d3ab
    invoke-static {v0}, Landroid/content/res/ColorStateList;->valueOf(I)Landroid/content/res/ColorStateList;
    move-result-object v0
    return-object v0
.end method
"""
        patched_pink, n_pink = patch_pink_accent_smali(pink_smali)
        self.assertEqual(n_pink, 2)
        self.assertIn("resolveAccentColor", patched_pink)
        self.assertIn("valueOfColorStateList", patched_pink)

        sm_smali = """.class public Lcom/bytedance/ies/abmock/SettingsManager;
.super Ljava/lang/Object;
.method public static LIZ(Ljava/lang/String;Z)Z
    .registers 5
    .prologue
    const/4 v0, 0x0
    return v0
.end method
.method public static LJFF(Ljava/lang/String;J)J
    .registers 6
    .prologue
    const-wide/16 v0, 0x0
    return-wide v0
.end method
.method public final LJIIIIZZ(Ljava/lang/String;Ljava/lang/Class;Ljava/lang/Object;)Ljava/lang/Object;
    .registers 6
    return-object p3
.end method
"""
        patched_sm, n_sm = patch_settings_manager_smali(sm_smali)
        self.assertEqual(n_sm, 3)
        self.assertIn("HerTokFlags;->getBooleanOverride", patched_sm)
        self.assertIn("HerTokFlags;->getLongOverride", patched_sm)
        self.assertIn("HerTokFlags;->getObjectOverride", patched_sm)

        er_smali = """.class public LX/09tK;
.super Ljava/lang/Object;
.method public final LJIILL(IILjava/lang/String;Ljava/lang/String;Z)Ljava/lang/String;
    .registers 12
    .prologue
    return-object p4
.end method
.method public final LJIJJLI(ZLjava/lang/String;ILjava/lang/Class;Ljava/lang/Object;I)Ljava/lang/Object;
    .registers 14
    return-object p5
.end method
"""
        patched_er, n_er = patch_experiment_reader_smali(er_smali)
        self.assertEqual(n_er, 2)
        self.assertIn("invoke-static {p3}, Lxyz/dlz10/hertok/HerTokFlags;->getStringOverride", patched_er)
        self.assertIn("invoke-static {p2, p4}, Lxyz/dlz10/hertok/HerTokFlags;->getObjectOverride", patched_er)

        field_smali = """.class public final LX/FakeCaller;
.super Ljava/lang/Object;
.method public final readAll(Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;Lcom/ss/android/ugc/aweme/feed/model/VideoControl;Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;Landroid/telephony/SubscriptionManager;Landroid/content/ClipboardManager;Landroid/content/ClipData;)V
    .registers 12
    iget-object v0, p1, Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;->items:Ljava/util/List;
    iget-object v1, p2, Lcom/ss/android/ugc/aweme/feed/model/PhotoModeImageUrlModel;->ownerWatermarkImage:Lcom/ss/android/ugc/aweme/base/model/UrlModel;
    iget-object v2, p3, Lcom/ss/android/ugc/aweme/feed/model/VideoControl;->allowDownload:Ljava/lang/Boolean;
    iget-object v3, p4, Lcom/ss/android/ugc/aweme/search/pages/result/topsearch/core/model/SearchMixFeedList;->mItems:Ljava/util/List;
    invoke-static {}, Landroid/telephony/SubscriptionManager;->getDefaultDataSubscriptionId()I
    invoke-virtual {p5}, Landroid/telephony/SubscriptionManager;->getActiveSubscriptionInfoCount()I
    invoke-virtual {p6, p7}, Landroid/content/ClipboardManager;->setPrimaryClip(Landroid/content/ClipData;)V
    return-void
.end method
"""
        f1, nf = patch_field_reads_smali(field_smali)
        f2, ns = patch_subscription_smali(f1)
        f3, nc = patch_clipboard_smali(f2)
        self.assertEqual((nf, ns, nc), (4, 2, 1))
        self.assertIn("HerTokHooks;->rawFeedItems", f3)
        self.assertIn("HerTokHooks;->cleanPhotoWatermark", f3)
        self.assertIn("HerTokHooks;->allowDownload", f3)
        self.assertIn("HerTokHooks;->filterSearchItems", f3)
        self.assertIn("HerTokHooks;->getDefaultDataSubscriptionId", f3)
        self.assertIn("HerTokHooks;->subInfoCount", f3)
        self.assertIn("HerTokHooks;->setPrimaryClip", f3)

        # Verify patched smali actually assembles cleanly via tools/smali.jar
        smali_jar = ROOT_DIR / "tools" / "smali.jar"
        tmp = Path(tempfile.mkdtemp(prefix="ht_smali_"))
        try:
            (tmp / "com" / "ss" / "android" / "ugc" / "aweme" / "feed" / "model").mkdir(parents=True)
            (tmp / "com" / "bytedance" / "ies" / "abmock").mkdir(parents=True)
            (tmp / "LX").mkdir(parents=True)
            (tmp / "com" / "ss" / "android" / "ugc" / "aweme" / "feed" / "model" / "FeedItemList.smali").write_text(
                patched_feed, encoding="utf-8"
            )
            (tmp / "com" / "bytedance" / "ies" / "abmock" / "SettingsManager.smali").write_text(
                patched_sm, encoding="utf-8"
            )
            (tmp / "LX" / "09tK.smali").write_text(patched_er, encoding="utf-8")
            (tmp / "LX" / "FakeRegion.smali").write_text(patched_tel, encoding="utf-8")
            (tmp / "LX" / "FakeCaller.smali").write_text(f3, encoding="utf-8")
            (tmp / "LX" / "FakeDesc.smali").write_text(patched_desc, encoding="utf-8")
            (tmp / "LX" / "FakeRail.smali").write_text(patched_rail, encoding="utf-8")
            (tmp / "LX" / "FakeCorners.smali").write_text(patched_corners, encoding="utf-8")
            (tmp / "com" / "ss" / "android" / "ugc" / "aweme" / "unifiedauth" / "push").mkdir(parents=True)
            (tmp / "com" / "ss" / "android" / "ugc" / "aweme" / "unifiedauth" / "push" / "UniAuthGuidePopupServiceImpl.smali").write_text(
                patched_push, encoding="utf-8"
            )
            (tmp / "LX" / "FakePlayerController.smali").write_text(patched_pc, encoding="utf-8")
            (tmp / "LX" / "FakeSpeed.smali").write_text(patched_spd, encoding="utf-8")
            (tmp / "LX" / "FakePlayerCfg.smali").write_text(patched_hdr, encoding="utf-8")
            (tmp / "LX" / "FakeSeek.smali").write_text(patched_wavy, encoding="utf-8")
            (tmp / "LX" / "FakeCommentCell.smali").write_text(patched_cmt, encoding="utf-8")
            (tmp / "LX" / "FakeStreak.smali").write_text(patched_streak, encoding="utf-8")
            (tmp / "LX" / "FakeTyping.smali").write_text(patched_typing, encoding="utf-8")
            (tmp / "LX" / "0RcG.smali").write_text(patched_read, encoding="utf-8")
            (tmp / "LX" / "0RdK.smali").write_text(patched_recall, encoding="utf-8")
            (tmp / "LX" / "FakePV.smali").write_text(patched_pv, encoding="utf-8")
            (tmp / "LX" / "FakeStats.smali").write_text(patched_story, encoding="utf-8")
            (tmp / "LX" / "FakeGoogleAuth.smali").write_text(patched_gauth, encoding="utf-8")
            (tmp / "LX" / "FakeTuxIcon.smali").write_text(patched_tux, encoding="utf-8")
            (tmp / "LX" / "FakePink.smali").write_text(patched_pink, encoding="utf-8")
            out_dex = tmp / "test.dex"
            subprocess.run(
                [
                    "java",
                    "-cp",
                    str(smali_jar),
                    "com.android.tools.smali.smali.Main",
                    "a",
                    "-a",
                    "23",
                    str(tmp),
                    "-o",
                    str(out_dex),
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            self.assertTrue(out_dex.exists() and out_dex.read_bytes().startswith(b"dex\n"))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    def test_new_glass_region_settings_hooks_assemble(self) -> None:
        feed_smali = "\n".join(
            [
                ".class public Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;",
                ".super Ljava/lang/Object;",
                ".field public items:Ljava/util/List;",
                ".method public getItems()Ljava/util/List;",
                "    .registers 2",
                "    iget-object v0, p0, Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;->items:Ljava/util/List;",
                "    return-object v0",
                ".end method",
                ".method public setItems(Ljava/util/List;)V",
                "    .registers 2",
                "    iput-object p1, p0, Lcom/ss/android/ugc/aweme/feed/model/FeedItemList;->items:Ljava/util/List;",
                "    return-void",
                ".end method",
            ]
        )
        patched_feed, fn = patch_feed_item_list_smali(feed_smali)
        self.assertEqual(fn, 2)
        self.assertIn("->filterFeedItems(Ljava/util/List;)Ljava/util/List;", patched_feed)
        self.assertIn("->filterFeedAdsOnly(Ljava/util/List;)Ljava/util/List;", patched_feed)

        ps_smali = "\n".join(
            [
                ".class public LX/0nY8;",
                ".super Ljava/lang/Object;",
                ".method public static LIZ(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;",
                "    .registers 4",
                "    const/4 v0, 0x0",
                "    return-object v0",
                ".end method",
            ]
        )
        patched_ps, psn = patch_player_settings_smali(ps_smali)
        self.assertEqual(psn, 1)
        self.assertIn("->resolvePlayerFlag(Ljava/lang/String;Ljava/lang/reflect/Type;)Ljava/lang/Object;", patched_ps)

        pv_smali = "\n".join(
            [
                ".class public LX/0qS5;",
                ".super Ljava/lang/Object;",
                ".method public final isUseSurfaceView()Z",
                "    .registers 2",
                "    const/4 v0, 0x1",
                "    return v0",
                ".end method",
            ]
        )
        patched_pv, pvn = patch_player_view_config_smali(pv_smali)
        self.assertEqual(pvn, 1)
        self.assertIn("->shouldUseTextureVideo()Z", patched_pv)

        tex_smali = "\n".join(
            [
                ".class public LX/0FakeTex;",
                ".super Ljava/lang/Object;",
                ".method public final onSurfaceTextureUpdated(Landroid/graphics/SurfaceTexture;)V",
                "    .registers 2",
                "    return-void",
                ".end method",
            ]
        )
        patched_tex, txn = patch_texture_updated_smali(tex_smali)
        self.assertEqual(txn, 1)
        self.assertIn("->onTextureUpdated(Landroid/graphics/SurfaceTexture;)V", patched_tex)

        rows_smali = "\n".join(
            [
                ".class public final LX/0MUp;",
                ".super Ljava/lang/Object;",
                ".method public static final LIZ(LX/0MUl;ZZLX/0Lx7;I)V",
                "    .registers 14",
                "    const v0, 0x7f121234",
                "    .line 10",
                "    invoke-static {v0, v6}, LX/0L52;->LIZIZ(ILX/0Lx7;)Ljava/lang/String;",
                "    sget-object v0, LX/0LMt;->n:LX/0LPz;",
                "    new-instance v0, Lkotlin/jvm/internal/AwS1S0121000_8;",
                "    move-object v7, v5",
                "    invoke-direct/range {v6 .. v11}, Lkotlin/jvm/internal/AwS1S0121000_8;-><init>(LX/0MUl;ZZII)V",
                "    return-void",
                ".end method",
            ]
        )
        patched_rows, rn = patch_settings_rows_smali(rows_smali)
        self.assertEqual(rn, 1)
        self.assertIn(".method public static final hertok(LX/0MUl;ZZLX/0Lx7;I)V", patched_rows)
        self.assertIn("HerSettingsCell;->title()", patched_rows)
        self.assertIn("HerSettingsCell;->again(", patched_rows)

        grp_smali = "\n".join(
            [
                ".class public final LX/1Htf;",
                ".super Ljava/lang/Object;",
                ".method public static final LIZ(LX/0Lx7;I)V",
                "    .registers 16",
                "    const/4 v9, 0x1",
                "    const/4 v6, 0x0",
                "    invoke-static/range {v9 .. v14}, LX/1HtZ;->LIZIZ(ZZLcom/ss/android/ugc/aweme/setting/ui/rvmpcompose/group/top/cell/ManagePostsVM;LX/0Lx7;II)V",
                "    return-void",
                ".end method",
            ]
        )
        patched_grp, gn = patch_settings_group_smali(grp_smali)
        self.assertEqual(gn, 1)
        self.assertIn("HerSettingsCell;->draw(ZLjava/lang/Object;)Z", patched_grp)

        acc_smali = "\n".join(
            [
                ".class public LX/14IT;",
                ".super Ljava/lang/Object;",
                ".method public getCurUser()Lcom/ss/android/ugc/aweme/profile/model/User;",
                "    .registers 2",
                "    const/4 v0, 0x0",
                "    return-object v0",
                ".end method",
                ".method public getCurUserId()Ljava/lang/String;",
                "    .registers 2",
                "    const/4 v0, 0x0",
                "    return-object v0",
                ".end method",
            ]
        )
        patched_acc, an = patch_account_impl_smali(acc_smali)
        self.assertEqual(an, 2)

        author_smali = "\n".join(
            [
                ".class public Lcom/ss/android/ugc/aweme/feed/assem/videoauthorinfo/VideoAuthorInfoRelationAssem;",
                ".super Ljava/lang/Object;",
                ".method public final onViewCreated(Landroid/view/View;)V",
                "    .registers 3",
                "    return-void",
                ".end method",
            ]
        )
        patched_author, aun = patch_author_date_smali(author_smali)
        self.assertEqual(aun, 1)
        self.assertIn("->bindAuthorDate(Ljava/lang/Object;)V", patched_author)

        post_smali = "\n".join(
            [
                ".class public Lcom/ss/android/ugc/aweme/feed/assem/desc/VideoDescAssem;",
                ".super Ljava/lang/Object;",
                ".method public final a2(ILcom/ss/android/ugc/aweme/feed/model/Aweme;)V",
                "    .registers 5",
                "    const-string v0, \"onHolderSelected: awemeId=\"",
                "    invoke-virtual {v1}, Lcom/ss/android/ugc/aweme/feed/model/Aweme;->getAid()Ljava/lang/String;",
                "    move-result-object v1",
                "    if-eqz v1, :cond_0",
                "    :cond_0",
                "    return-void",
                ".end method",
            ]
        )
        patched_post, pn = patch_post_date_smali(post_smali)
        self.assertEqual(pn, 1)
        self.assertIn("->bindPostDate(Ljava/lang/Object;Ljava/lang/Object;)V", patched_post)

        tux_tv_smali = "\n".join(
            [
                ".class public Lcom/bytedance/tux/input/TuxTextView;",
                ".super Landroidx/appcompat/widget/AppCompatTextView;",
                ".method public setText(Ljava/lang/CharSequence;Landroid/widget/TextView$BufferType;)V",
                "    .registers 6",
                "    invoke-super {p0, p1, p2}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;Landroid/widget/TextView$BufferType;)V",
                "    return-void",
                ".end method",
            ]
        )
        patched_tux, tn = patch_tux_text_view_smali(tux_tv_smali)
        self.assertEqual(tn, 1)
        self.assertIn("->processBadgeText(Ljava/lang/Object;Ljava/lang/CharSequence;)Ljava/lang/CharSequence;", patched_tux)

        tv_caller_smali = "\n".join(
            [
                ".class public LX/FakeTvCaller;",
                ".super Ljava/lang/Object;",
                ".method public bind(Landroid/widget/TextView;Ljava/lang/CharSequence;)V",
                "    .registers 4",
                "    invoke-virtual {p1, p2}, Landroid/widget/TextView;->setText(Ljava/lang/CharSequence;)V",
                "    return-void",
                ".end method",
            ]
        )
        patched_tv, tvn = patch_textview_settext_smali(tv_caller_smali)
        self.assertEqual(tvn, 1)
        self.assertIn("->setText(Landroid/widget/TextView;Ljava/lang/CharSequence;)V", patched_tv)

        info_smali = "\n".join(
            [
                ".class public final Lcom/ss/android/ugc/profile/platform/base/data/UserProfileInfo;",
                ".super Ljava/lang/Object;",
                ".method public final getNickname()Ljava/lang/String;",
                "    .registers 2",
                "    const/4 v0, 0x0",
                "    return-object v0",
                ".end method",
            ]
        )
        patched_info, infon = patch_user_profile_info_smali(info_smali)
        self.assertEqual(infon, 1)
        self.assertIn("->onProfileNicknameRead(", patched_info)

        contact_smali = "\n".join(
            [
                ".class public Lcom/ss/android/ugc/aweme/im/contacts/api/model/IMUser;",
                ".super Ljava/lang/Object;",
                ".method public getDisplayName()Ljava/lang/String;",
                "    .registers 2",
                "    const/4 v0, 0x0",
                "    return-object v0",
                ".end method",
            ]
        )
        patched_contact, cn = patch_im_contact_smali(contact_smali)
        self.assertEqual(cn, 1)
        self.assertIn("->onContactNickRead(Ljava/lang/Object;Ljava/lang/String;)Ljava/lang/String;", patched_contact)

        smali_jar = ROOT_DIR / "tools" / "smali.jar"
        if not smali_jar.exists():
            return
        tmp = Path(tempfile.mkdtemp(prefix="ht_new_smali_"))
        try:
            (tmp / "LX").mkdir()
            (tmp / "LX" / "FakePS.smali").write_text(patched_ps, encoding="utf-8")
            (tmp / "LX" / "FakePV.smali").write_text(patched_pv, encoding="utf-8")
            (tmp / "LX" / "FakeTex.smali").write_text(patched_tex, encoding="utf-8")
            (tmp / "LX" / "FakeRows.smali").write_text(patched_rows, encoding="utf-8")
            (tmp / "LX" / "FakeGrp.smali").write_text(patched_grp, encoding="utf-8")
            (tmp / "LX" / "FakeAcc.smali").write_text(patched_acc, encoding="utf-8")
            (tmp / "FeedItemList.smali").write_text(patched_feed, encoding="utf-8")
            (tmp / "Author.smali").write_text(patched_author, encoding="utf-8")
            (tmp / "Post.smali").write_text(patched_post, encoding="utf-8")
            (tmp / "TuxTextView.smali").write_text(patched_tux, encoding="utf-8")
            (tmp / "FakeTvCaller.smali").write_text(patched_tv, encoding="utf-8")
            (tmp / "UserProfileInfo.smali").write_text(patched_info, encoding="utf-8")
            (tmp / "IMUser.smali").write_text(patched_contact, encoding="utf-8")
            out_dex = tmp / "new.dex"
            subprocess.run(
                ["java", "-cp", str(smali_jar), "com.android.tools.smali.smali.Main", "a", "-a", "23", str(tmp), "-o", str(out_dex)],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )
            self.assertTrue(out_dex.exists() and out_dex.read_bytes().startswith(b"dex\n"))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    def test_clean_room_provenance_audit(self) -> None:
        forbidden = ("margyt", "margygram", "narezany", "tilcayo", "gpl-3", "gplv3", "general public license")
        checked = 0
        for p in ROOT_DIR.rglob("*"):
            if not p.is_file():
                continue
            rel = p.relative_to(ROOT_DIR)
            if rel.parts[0] in ("tools", "build", "__pycache__", ".git") or p.suffix in (".png", ".jar", ".dex", ".apk", ".pyc"):
                continue
            if p.name == "test_builder.py":
                continue
            checked += 1
            low = p.read_text(encoding="utf-8").lower()
            for token in forbidden:
                self.assertNotIn(token, low, f"Forbidden provenance token {token!r} in {rel}")
        self.assertGreater(checked, 15)

    def test_strict_license_audit(self) -> None:
        license_text = (ROOT_DIR / "LICENSE").read_text(encoding="utf-8")
        notice_text = (ROOT_DIR / "NOTICE").read_text(encoding="utf-8")
        readme_text = (ROOT_DIR / "README.md").read_text(encoding="utf-8")
        for doc_name, text in (("LICENSE", license_text), ("NOTICE", notice_text), ("README.md", readme_text)):
            self.assertIn("All Rights Reserved", text, f"Missing All Rights Reserved in {doc_name}")
            self.assertIn("LicenseRef-HerTok-AllRightsReserved-ReadOnly", text, f"Missing SPDX ID in {doc_name}")

        disallowed_license_tokens = (
            "polyform",
            "mit license",
            "(mit,",
            "лицензия mit",
            "spdx-license-identifier: mit",
        )
        source_checked = 0
        for p in ROOT_DIR.rglob("*"):
            if not p.is_file():
                continue
            rel = p.relative_to(ROOT_DIR)
            if rel.parts[0] in ("tools", "build", "__pycache__", ".git") or p.suffix in (".png", ".jar", ".dex", ".apk", ".pyc"):
                continue
            if p.name == "test_builder.py":
                continue
            low = p.read_text(encoding="utf-8").lower()
            for tok in disallowed_license_tokens:
                self.assertNotIn(tok, low, f"Disallowed permissive license token {tok!r} in {rel}")
            if p.suffix in (".py", ".java", ".bat"):
                source_checked += 1
                self.assertIn("all rights reserved", low, f"Missing All Rights Reserved header in {rel}")
                self.assertIn("licenseref-hertok-allrightsreserved-readonly", low, f"Missing strict SPDX ID in {rel}")
        self.assertGreaterEqual(source_checked, 35)


if __name__ == "__main__":
    unittest.main()
