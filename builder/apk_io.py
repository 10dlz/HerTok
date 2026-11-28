# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""Clean-room APK ZIP reader/writer with 4-byte alignment for STORED entries."""

from __future__ import annotations

from dataclasses import dataclass
from pathlib import Path
from typing import Iterable
import zipfile

ALIGN_BYTES = 4
# ZIP signature sizes: Local file header fixed part is 30 bytes
_LFH_FIXED_SIZE = 30
# Skip old META-INF signatures since modified APKs are re-signed cleanly
_SIG_PREFIX = "META-INF/"
_SIG_EXTS = (".SF", ".RSA", ".DSA", ".EC", ".MF")


@dataclass(frozen=True)
class ApkEntrySpec:
    """Explicit override or addition entry for an APK archive."""

    name: str
    data: bytes
    compress_type: int | None = None


def is_signature_entry(name: str) -> bool:
    """Return True for APK v1 signature files stripped prior to re-signing."""
    if not name.startswith(_SIG_PREFIX):
        return False
    return name == "META-INF/MANIFEST.MF" or name.endswith(_SIG_EXTS)


def compute_align_padding(offset: int, filename_len: int, alignment: int = ALIGN_BYTES) -> int:
    """Return extra-field length in [0, alignment-1] aligning stored payload start."""
    data_start = offset + _LFH_FIXED_SIZE + filename_len
    rem = data_start % alignment
    return (alignment - rem) % alignment


def list_dex_entries(apk_path: Path) -> list[str]:
    """Return sorted classes*.dex entry names inside an APK."""
    def dex_key(name: str) -> int:
        stem = name[len("classes"):-len(".dex")]
        return int(stem) if stem.isdigit() else 1

    with zipfile.ZipFile(apk_path, "r") as zf:
        dexes = [
            n for n in zf.namelist()
            if "/" not in n and n.startswith("classes") and n.endswith(".dex")
        ]
    return sorted(dexes, key=dex_key)


def next_dex_name(dex_entries: Iterable[str]) -> str:
    """Return next sequential DEX name (e.g. classes54.dex after classes53.dex)."""
    max_idx = 0
    for name in dex_entries:
        stem = name[len("classes"):-len(".dex")]
        idx = int(stem) if stem.isdigit() else 1
        if idx > max_idx:
            max_idx = idx
    return "classes.dex" if max_idx == 0 else f"classes{max_idx + 1}.dex"


def rebuild_apk(
    src_apk: Path,
    dst_apk: Path,
    overrides: dict[str, bytes | ApkEntrySpec] | None = None,
    additions: Iterable[ApkEntrySpec] = (),
    strip_signatures: bool = True,
) -> dict[str, int]:
    """Copy src_apk to dst_apk with overrides/additions and 4-byte aligned STORED data."""
    dst_apk.parent.mkdir(parents=True, exist_ok=True)
    ov_map: dict[str, ApkEntrySpec] = {}
    for k, v in (overrides or {}).items():
        ov_map[k] = v if isinstance(v, ApkEntrySpec) else ApkEntrySpec(k, v, None)

    written = 0
    replaced = 0
    added = 0
    seen: set[str] = set()

    with zipfile.ZipFile(src_apk, "r") as zin, zipfile.ZipFile(dst_apk, "w") as zout:
        for info in zin.infolist():
            name = info.filename
            if name.endswith("/"):
                continue
            if strip_signatures and is_signature_entry(name):
                continue

            seen.add(name)
            if name in ov_map:
                spec = ov_map[name]
                data = spec.data
                ctype = info.compress_type if spec.compress_type is None else spec.compress_type
                replaced += 1
            else:
                data = zin.read(name)
                ctype = info.compress_type

            _write_entry(zout, name, data, ctype, info.date_time)
            written += 1

        for spec in additions:
            if spec.name in seen:
                continue
            ctype = zipfile.ZIP_DEFLATED if spec.compress_type is None else spec.compress_type
            _write_entry(zout, spec.name, spec.data, ctype, (2026, 1, 1, 0, 0, 0))
            added += 1
            written += 1

    return {"written": written, "replaced": replaced, "added": added}


def _write_entry(
    zout: zipfile.ZipFile,
    name: str,
    data: bytes,
    compress_type: int,
    date_time: tuple[int, int, int, int, int, int],
) -> None:
    zi = zipfile.ZipInfo(filename=name, date_time=date_time)
    zi.compress_type = compress_type
    zi.create_system = 0
    zi.external_attr = 0o644 << 16

    if compress_type == zipfile.ZIP_STORED:
        cur_offset = zout.fp.tell()
        fname_len = len(name.encode("utf-8"))
        pad = compute_align_padding(cur_offset, fname_len, ALIGN_BYTES)
        if pad:
            # Standard zero padding inside local header extra field
            zi.extra = b"\x00" * pad
    zout.writestr(zi, data, compress_type=compress_type, compresslevel=6 if compress_type == zipfile.ZIP_DEFLATED else None)


def verify_stored_alignment(apk_path: Path, alignment: int = ALIGN_BYTES) -> list[str]:
    """Return any ZIP_STORED entry names whose payload is not N-byte aligned."""
    unaligned: list[str] = []
    with zipfile.ZipFile(apk_path, "r") as zf:
        with open(apk_path, "rb") as fp:
            for info in zf.infolist():
                if info.compress_type != zipfile.ZIP_STORED or info.file_size == 0:
                    continue
                fp.seek(info.header_offset)
                lfh = fp.read(_LFH_FIXED_SIZE)
                _, _, _, _, _, _, _, _, _, fname_len, extra_len = _unpack_lfh(lfh)
                data_offset = info.header_offset + _LFH_FIXED_SIZE + fname_len + extra_len
                if data_offset % alignment != 0:
                    unaligned.append(info.filename)
    return unaligned


def _unpack_lfh(header: bytes):
    import struct
    return struct.unpack("<IHHHHHIIIHH", header)
