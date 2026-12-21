# Copyright (c) 2026 HerMax (@dlz10.xyz) - HerTok. All Rights Reserved.

"""Official HerTok Plugin SDK CLI: compiles a plugin folder into a ready-to-install .htp package.

Usage:
    py -3 -m builder.plugin_sdk build examples/hello_plugin
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile


def build_htp_plugin(plugin_dir: Path, out_file: Path | None = None, min_api: int = 23) -> Path:
    plugin_dir = plugin_dir.resolve()
    manifest_path = plugin_dir / "plugin.json"
    if not manifest_path.is_file():
        raise FileNotFoundError(f"Missing plugin.json in {plugin_dir}")

    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    plugin_id = str(manifest.get("id", "")).strip()
    entry = str(manifest.get("entry", "")).strip()
    if not plugin_id or not entry:
        raise ValueError("plugin.json must declare non-empty 'id' and 'entry'")

    java_dir = plugin_dir / "java"
    java_files = sorted(str(p) for p in java_dir.rglob("*.java")) if java_dir.is_dir() else []
    if not java_files:
        raise FileNotFoundError(f"No Java sources found under {java_dir}")

    repo_root = Path(__file__).resolve().parent.parent
    android_jar = repo_root / "tools" / "android.jar"
    r8_jar = repo_root / "tools" / "r8.jar"
    api_dir = repo_root / "runtime" / "src" / "xyz" / "dlz10" / "hertok" / "api"
    api_files = sorted(str(p) for p in api_dir.rglob("*.java"))

    if not android_jar.is_file() or not r8_jar.is_file():
        raise FileNotFoundError("tools/android.jar and tools/r8.jar are required")

    tmp = Path(tempfile.mkdtemp(prefix="hertok_sdk_"))
    api_cls = tmp / "api_cls"
    plug_cls = tmp / "plug_cls"
    dex_out = tmp / "dex_out"
    api_cls.mkdir()
    plug_cls.mkdir()
    dex_out.mkdir()

    try:
        # 1. Compile HerTok public API classes into compile-only classpath (NOT bundled into plugin DEX!)
        subprocess.run(
            [
                "javac",
                "--release",
                "17",
                "-encoding",
                "UTF-8",
                "-cp",
                str(android_jar),
                "-d",
                str(api_cls),
                *api_files,
            ],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )

        # 2. Compile plugin Java sources against android.jar + HerTok API
        sep = ";" if sys.platform == "win32" else ":"
        subprocess.run(
            [
                "javac",
                "--release",
                "17",
                "-encoding",
                "UTF-8",
                "-cp",
                f"{android_jar}{sep}{api_cls}",
                "-d",
                str(plug_cls),
                *java_files,
            ],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )

        # 3. Dex ONLY plugin classes (excluding xyz.dlz10.hertok.api.* which live in host APK)
        class_files = sorted(str(p) for p in plug_cls.rglob("*.class"))
        subprocess.run(
            [
                "java",
                "-cp",
                str(r8_jar),
                "com.android.tools.r8.D8",
                "--release",
                "--min-api",
                str(min_api),
                "--lib",
                str(android_jar),
                "--classpath",
                str(api_cls),
                "--output",
                str(dex_out),
                *class_files,
            ],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )

        dex_bytes = (dex_out / "classes.dex").read_bytes()
        target = out_file.resolve() if out_file else (plugin_dir / f"{plugin_id}.htp")
        target.parent.mkdir(parents=True, exist_ok=True)
        with zipfile.ZipFile(target, "w", compression=zipfile.ZIP_DEFLATED) as zf:
            zf.writestr("plugin.json", manifest_path.read_bytes())
            zf.writestr("module.dex", dex_bytes)
            icon_path = plugin_dir / "icon.png"
            if icon_path.is_file():
                zf.writestr("icon.png", icon_path.read_bytes())
        return target
    except subprocess.CalledProcessError as exc:
        se = exc.stderr.decode("utf-8", errors="replace") if exc.stderr else ""
        so = exc.stdout.decode("utf-8", errors="replace") if exc.stdout else ""
        raise RuntimeError(f"Plugin SDK build failed:\n{so}\n{se}") from exc
    finally:
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="HerTok Plugin SDK (.htp builder)")
    sub = parser.add_subparsers(dest="cmd", required=True)
    b = sub.add_parser("build", help="Compile a plugin directory into a .htp package")
    b.add_argument("plugin_dir", type=Path, help="Directory containing plugin.json and java/")
    b.add_argument("-o", "--output", type=Path, default=None, help="Output .htp path")
    args = parser.parse_args(argv)

    if args.cmd == "build":
        out = build_htp_plugin(args.plugin_dir, args.output)
        print(f"Built HerTok plugin: {out} ({out.stat().st_size} bytes)")
        return 0
    return 1


if __name__ == "__main__":
    raise SystemExit(main())
