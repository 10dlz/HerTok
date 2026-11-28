# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""CLI entry point for building HerTok cleanly from a base APK."""

from __future__ import annotations

import argparse
from pathlib import Path
import time

from .pipeline import BuildPaths, build_hertok_apk


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Build clean-room HerTok APK (All Rights Reserved, @dlz10.xyz)")
    parser.add_argument("input_apk", type=Path, help="Path to base TikTok APK")
    parser.add_argument("-o", "--output", type=Path, default=Path("build/HerTok.apk"), help="Output signed APK path")
    parser.add_argument("--label", default="HerTok", help="Application display label")
    parser.add_argument("--package-name", default=None, help="Optional replacement package name")
    parser.add_argument("--workers", type=int, default=2, help="Parallel DEX worker threads")
    parser.add_argument("--skip-dex-hooks", action="store_true", help="Build runtime/manifest/icons only (fast test)")
    args = parser.parse_args(argv)

    root_dir = Path(__file__).resolve().parent.parent
    paths = BuildPaths.from_root(root_dir)
    t0 = time.time()
    result = build_hertok_apk(
        args.input_apk,
        args.output,
        paths,
        app_label=args.label,
        package_override=args.package_name,
        max_workers=args.workers,
        skip_dex_hooks=args.skip_dex_hooks,
    )
    elapsed = time.time() - t0
    print(f"HerTok build completed in {elapsed:.1f}s -> {result.output_apk}")
    print(f"  Runtime DEX: {result.runtime_dex_name} ({result.runtime_dex_bytes} bytes)")
    print(f"  Icons updated: {result.icon_files_replaced} files")
    print(f"  Hooked DEXes: {result.dex_report.modified_dexes}")
    print(f"  Hook counts: {result.dex_report.hook_counts}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
