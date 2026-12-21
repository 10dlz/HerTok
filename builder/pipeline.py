# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.

"""End-to-end HerTok APK build pipeline."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import zipfile

from .apk_io import ApkEntrySpec, list_dex_entries, next_dex_name, rebuild_apk, verify_stored_alignment
from .binary_xml import parse_axml, patch_manifest
from .dex_hooks import DexPatchReport, patch_target_dexes
from .res_icons import generate_icon_overrides


@dataclass
class BuildPaths:
    """Locations of HerTokClean workspace tools, runtime sources, and assets."""

    root_dir: Path
    android_jar: Path
    r8_jar: Path
    smali_jar: Path
    signer_jar: Path
    runtime_src_dir: Path
    stubs_src_dir: Path
    master_icon_png: Path

    @classmethod
    def from_root(cls, root_dir: Path) -> "BuildPaths":
        return cls(
            root_dir=root_dir,
            android_jar=root_dir / "tools" / "android.jar",
            r8_jar=root_dir / "tools" / "r8.jar",
            smali_jar=root_dir / "tools" / "smali.jar",
            signer_jar=root_dir / "tools" / "uber-apk-signer.jar",
            runtime_src_dir=root_dir / "runtime" / "src",
            stubs_src_dir=root_dir / "runtime" / "stubs",
            master_icon_png=root_dir / "assets" / "hertok_512.png",
        )


@dataclass
class BuildResult:
    """Summary of a completed APK build."""

    output_apk: Path
    runtime_dex_name: str
    runtime_dex_bytes: int
    icon_files_replaced: int
    dex_report: DexPatchReport


def detect_min_sdk(apk_path: Path, default: int = 23) -> int:
    """Extract minSdkVersion from APK AndroidManifest.xml."""
    with zipfile.ZipFile(apk_path, "r") as zf:
        doc = parse_axml(zf.read("AndroidManifest.xml"))
    uses_sdk = next((c for c in doc.root.children if c.name == "uses-sdk"), None)
    if uses_sdk is not None:
        attr = uses_sdk.get_attr("minSdkVersion")
        if attr and isinstance(attr.data_value, int) and 14 <= attr.data_value <= 36:
            return attr.data_value
    return default


def compile_runtime_dex(paths: BuildPaths, min_api: int = 23) -> bytes:
    """Compile runtime/src/*.java with D8 against android.jar + stubs."""
    stub_files = sorted(str(p) for p in paths.stubs_src_dir.rglob("*.java"))
    rt_files = sorted(str(p) for p in paths.runtime_src_dir.rglob("*.java"))
    if not rt_files:
        raise FileNotFoundError(f"No Java runtime sources found in {paths.runtime_src_dir}")

    tmp_dir = Path(tempfile.mkdtemp(prefix="hertok_rt_"))
    stubs_cls = tmp_dir / "stubs_cls"
    rt_cls = tmp_dir / "rt_cls"
    dex_out = tmp_dir / "dex_out"
    stubs_cls.mkdir()
    rt_cls.mkdir()
    dex_out.mkdir()

    try:
        if stub_files:
            subprocess.run(
                [
                    "javac",
                    "--release",
                    "17",
                    "-encoding",
                    "UTF-8",
                    "-cp",
                    str(paths.android_jar),
                    "-d",
                    str(stubs_cls),
                    *stub_files,
                ],
                check=True,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
            )

        cp = f"{paths.android_jar}{';' if sys.platform == 'win32' else ':'}{stubs_cls}"
        subprocess.run(
            [
                "javac",
                "--release",
                "17",
                "-encoding",
                "UTF-8",
                "-cp",
                cp,
                "-d",
                str(rt_cls),
                *rt_files,
            ],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )

        class_files = sorted(str(p) for p in rt_cls.rglob("*.class"))
        d8_cmd = [
            "java",
            "-cp",
            str(paths.r8_jar),
            "com.android.tools.r8.D8",
            "--release",
            "--min-api",
            str(min_api),
            "--lib",
            str(paths.android_jar),
            "--classpath",
            str(stubs_cls),
            "--output",
            str(dex_out),
            *class_files,
        ]
        subprocess.run(d8_cmd, check=True, stdout=subprocess.PIPE, stderr=subprocess.PIPE)
        return (dex_out / "classes.dex").read_bytes()
    except subprocess.CalledProcessError as exc:
        stderr = exc.stderr.decode("utf-8", errors="replace") if exc.stderr else ""
        stdout = exc.stdout.decode("utf-8", errors="replace") if exc.stdout else ""
        raise RuntimeError(f"Runtime compile failed:\n{stdout}\n{stderr}") from exc
    finally:
        shutil.rmtree(tmp_dir, ignore_errors=True)


def build_hertok_apk(
    input_apk: Path,
    output_apk: Path,
    paths: BuildPaths,
    *,
    app_label: str = "HerTok",
    package_override: str | None = None,
    max_workers: int = 2,
    skip_dex_hooks: bool = False,
) -> BuildResult:
    """Build and sign the HerTok APK from a stock TikTok base APK."""
    input_apk = input_apk.resolve()
    output_apk = output_apk.resolve()
    if not input_apk.exists():
        raise FileNotFoundError(f"Base APK not found: {input_apk}")

    if not paths.master_icon_png.exists():
        subprocess.run([sys.executable, str(paths.root_dir / "assets" / "make_hertok_assets.py")], check=True)

    min_sdk = detect_min_sdk(input_apk)
    existing_dexes = list_dex_entries(input_apk)
    runtime_dex_name = next_dex_name(existing_dexes)
    runtime_dex_bytes = compile_runtime_dex(paths, min_api=min_sdk)

    with zipfile.ZipFile(input_apk, "r") as zf:
        patched_manifest = patch_manifest(
            zf.read("AndroidManifest.xml"),
            app_label=app_label,
            package_override=package_override,
        )

    icon_overrides = generate_icon_overrides(input_apk, paths.master_icon_png)

    overrides: dict[str, bytes | ApkEntrySpec] = {
        "AndroidManifest.xml": patched_manifest,
    }
    for path_key, payload in icon_overrides.items():
        overrides[path_key] = payload

    if skip_dex_hooks:
        dex_report = DexPatchReport(modified_dexes=[], hook_counts={})
    else:
        dex_overrides, dex_report = patch_target_dexes(
            input_apk,
            paths.smali_jar,
            min_api=min_sdk,
            max_workers=max_workers,
            cache_dir=paths.root_dir / "build" / ".dex_cache",
        )
        for dn, db in dex_overrides.items():
            overrides[dn] = db

    additions = [
        ApkEntrySpec(
            name=runtime_dex_name,
            data=runtime_dex_bytes,
            compress_type=zipfile.ZIP_DEFLATED,
        )
    ]
    cats_assets_dir = paths.root_dir / "assets" / "hertok_cats"
    if cats_assets_dir.is_dir():
        for cat_asset in sorted(cats_assets_dir.glob("*.webp")):
            additions.append(
                ApkEntrySpec(
                    name=f"assets/hertok_cats/{cat_asset.name}",
                    data=cat_asset.read_bytes(),
                    compress_type=zipfile.ZIP_DEFLATED,
                )
            )
    icons_assets_dir = paths.root_dir / "assets" / "hertok_icons"
    if icons_assets_dir.is_dir():
        for icon_asset in sorted(icons_assets_dir.glob("*.png")):
            additions.append(
                ApkEntrySpec(
                    name=f"assets/hertok_icons/{icon_asset.name}",
                    data=icon_asset.read_bytes(),
                    compress_type=zipfile.ZIP_DEFLATED,
                )
            )

    work_dir = Path(tempfile.mkdtemp(prefix="hertok_apk_"))
    try:
        unsigned_apk = work_dir / "HerTok-unsigned.apk"

        rebuild_apk(input_apk, unsigned_apk, overrides=overrides, additions=additions, strip_signatures=True)
        unaligned = verify_stored_alignment(unsigned_apk)
        if unaligned:
            raise RuntimeError(f"Alignment violation in unsigned APK: {unaligned[:5]}")

        subprocess.run(
            [
                "java",
                "-jar",
                str(paths.signer_jar),
                "-a",
                str(unsigned_apk),
                "--allowResign",
                "--overwrite",
            ],
            check=True,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
        )

        if not unsigned_apk.exists():
            raise RuntimeError("uber-apk-signer did not emit a signed APK")
        output_apk.parent.mkdir(parents=True, exist_ok=True)
        shutil.move(str(unsigned_apk), str(output_apk))
    finally:
        shutil.rmtree(work_dir, ignore_errors=True)

    return BuildResult(
        output_apk=output_apk,
        runtime_dex_name=runtime_dex_name,
        runtime_dex_bytes=len(runtime_dex_bytes),
        icon_files_replaced=len(icon_overrides),
        dex_report=dex_report,
    )
