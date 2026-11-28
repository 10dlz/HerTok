# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""Clean-room compilation and DEX verification tests for HerTok runtime."""

from __future__ import annotations

from pathlib import Path
import unittest

from builder.pipeline import BuildPaths, compile_runtime_dex

ROOT_DIR = Path(__file__).resolve().parent.parent


class RuntimeCompileTests(unittest.TestCase):
    def test_compile_runtime_dex_clean(self) -> None:
        paths = BuildPaths.from_root(ROOT_DIR)
        dex_bytes = compile_runtime_dex(paths, min_api=23)
        self.assertTrue(dex_bytes.startswith(b"dex\n"))
        self.assertGreater(len(dex_bytes), 15000)

        expected_classes = (
            b"Lxyz/dlz10/hertok/HerTokProvider;",
            b"Lxyz/dlz10/hertok/HerTokStudioActivity;",
            b"Lxyz/dlz10/hertok/HerTokEntryRow;",
            b"Lxyz/dlz10/hertok/HerNavStyler;",
            b"Lxyz/dlz10/hertok/HerTokHooks;",
            b"Lxyz/dlz10/hertok/HerTokFlags;",
            b"Lxyz/dlz10/hertok/HerTokConfig;",
            b"Lxyz/dlz10/hertok/HerTokTheme;",
            b"Lxyz/dlz10/hertok/HerMaxShapes;",
            b"Lxyz/dlz10/hertok/HerMaxSwitch;",
            b"Lxyz/dlz10/hertok/HerTokDownloader;",
            b"Lxyz/dlz10/hertok/HerTokBadges;",
            b"Lxyz/dlz10/hertok/HerTokShareCleaner;",
            b"Lxyz/dlz10/hertok/HerTokPlayer;",
            b"Lxyz/dlz10/hertok/HerTokComments;",
            b"Lxyz/dlz10/hertok/HerTokFeedUI;",
            b"Lxyz/dlz10/hertok/HerSpeedControl;",
            b"Lxyz/dlz10/hertok/HerSponsorSkip;",
            b"Lxyz/dlz10/hertok/HerWavySeek;",
            b"Lxyz/dlz10/hertok/HerBurnEye;",
            b"Lxyz/dlz10/hertok/HerTokGhost;",
            b"Lxyz/dlz10/hertok/HerTokStreaks;",
            b"Lxyz/dlz10/hertok/HerTokAccent;",
            b"Lxyz/dlz10/hertok/HerGlassEngine;",
            b"Lxyz/dlz10/hertok/HerMotion;",
            b"Lxyz/dlz10/hertok/HerPlexusView;",
            b"Lxyz/dlz10/hertok/HerSettingsCell;",
        )
        for cls in expected_classes:
            self.assertIn(cls, dex_bytes, f"Missing runtime class {cls!r} in compiled DEX")

        # Verify stub class definitions did NOT leak into output runtime DEX
        # (method references exist in string pool, verify class_def count only matches xyz.dlz10.hertok)
        import struct
        c_sz, c_off = struct.unpack_from("<II", dex_bytes, 0x60)
        s_offs = struct.unpack_from(f"<{struct.unpack_from('<I', dex_bytes, 0x38)[0]}I", dex_bytes, struct.unpack_from("<I", dex_bytes, 0x3C)[0])
        t_s = struct.unpack_from(f"<{struct.unpack_from('<I', dex_bytes, 0x40)[0]}I", dex_bytes, struct.unpack_from("<I", dex_bytes, 0x44)[0])
        defined_classes = []
        for i in range(c_sz):
            t_idx = struct.unpack_from("<I", dex_bytes, c_off + i * 32)[0]
            p = s_offs[t_s[t_idx]] + 1
            defined_classes.append(dex_bytes[p:dex_bytes.index(0, p)].decode("utf-8"))
        for dc in defined_classes:
            self.assertTrue(dc.startswith("Lxyz/dlz10/hertok/"), f"Unexpected non-HerTok class_def {dc}")


if __name__ == "__main__":
    unittest.main()
