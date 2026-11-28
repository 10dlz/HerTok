# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""Clean-room ResTable reader and HerTok launcher icon / vector asset builder."""

from __future__ import annotations

import io
import math
from pathlib import Path
import struct
import zipfile

from PIL import Image

from .binary_xml import build_vector_axml, decode_string_pool, parse_axml

CHUNK_TABLE = 0x0002
CHUNK_TABLE_PACKAGE = 0x0200
CHUNK_TABLE_TYPE = 0x0201
TYPE_REFERENCE = 0x01
TYPE_STRING = 0x03

FLAG_COMPLEX = 0x0001


def resolve_resource_paths(arsc: bytes, res_id: int) -> list[str]:
    """Return sorted APK zip paths resolving a 0x7f...... resource ID from resources.arsc."""
    pkg_id = (res_id >> 24) & 0xFF
    type_id = (res_id >> 16) & 0xFF
    entry_id = res_id & 0xFFFF

    ctype, hdr_size, _total_size, _pkg_cnt = struct.unpack_from("<HHII", arsc, 0)
    if ctype != CHUNK_TABLE:
        return []

    off = hdr_size
    global_pool: list[str] = []
    paths: list[str] = []

    while off + 8 <= len(arsc):
        ct, chs, cs = struct.unpack_from("<HHI", arsc, off)
        if cs < 8:
            break
        if ct == 0x0001 and not global_pool:
            global_pool, _ = decode_string_pool(arsc, off)
        elif ct == CHUNK_TABLE_PACKAGE:
            pid = struct.unpack_from("<I", arsc, off + 8)[0]
            if pid == pkg_id:
                sub = off + chs
                end = min(len(arsc), off + cs)
                while sub + 8 <= end:
                    sct, schs, scs = struct.unpack_from("<HHI", arsc, sub)
                    if scs < 8:
                        break
                    if sct == CHUNK_TABLE_TYPE and arsc[sub + 8] == type_id:
                        ecnt, estart = struct.unpack_from("<II", arsc, sub + 12)
                        if entry_id < ecnt:
                            e_off = struct.unpack_from("<I", arsc, sub + schs + entry_id * 4)[0]
                            if e_off != 0xFFFFFFFF:
                                eb = sub + estart + e_off
                                if eb + 16 <= end:
                                    esz, eflags, _ekey = struct.unpack_from("<HHI", arsc, eb)
                                    if not (eflags & FLAG_COMPLEX):
                                        _vsz, _vr0, vt, vd = struct.unpack_from("<HBBI", arsc, eb + esz)
                                        if vt == TYPE_STRING and 0 <= vd < len(global_pool):
                                            paths.append(global_pool[vd])
                    sub += scs
        off += cs

    return sorted(set(paths))


def generate_icon_overrides(apk_path: Path, master_icon_png: Path) -> dict[str, bytes]:
    """Locate @application/icon and adaptive XML layers inside apk_path and emit HerTok assets."""
    master = Image.open(master_icon_png).convert("RGBA")
    overrides: dict[str, bytes] = {}

    with zipfile.ZipFile(apk_path, "r") as zf:
        am_doc = parse_axml(zf.read("AndroidManifest.xml"))
        app = next((c for c in am_doc.root.children if c.name == "application"), None)
        if app is None:
            return overrides

        icon_res_ids: list[int] = []
        for attr_name in ("icon", "roundIcon"):
            attr = app.get_attr(attr_name)
            if attr and attr.data_type == TYPE_REFERENCE and isinstance(attr.data_value, int):
                icon_res_ids.append(attr.data_value)

        if not icon_res_ids or "resources.arsc" not in zf.namelist():
            return overrides

        arsc = zf.read("resources.arsc")
        seen_paths: set[str] = set()
        adaptive_refs: set[int] = set()

        for rid in icon_res_ids:
            for p in resolve_resource_paths(arsc, rid):
                if p in seen_paths:
                    continue
                seen_paths.add(p)
                if p.endswith(".png"):
                    overrides[p] = _resize_png_matching(zf.read(p), master)
                elif p.endswith(".xml"):
                    adaptive_refs.update(_extract_adaptive_layers(zf.read(p)))

        for ref_id, role in adaptive_refs:
            for p in resolve_resource_paths(arsc, ref_id):
                if p in overrides:
                    continue
                if p.endswith(".png"):
                    overrides[p] = _resize_png_matching(zf.read(p), master)
                elif p.endswith(".xml"):
                    overrides[p] = build_adaptive_layer_vector(role)

    return overrides


def _resize_png_matching(orig_bytes: bytes, master: Image.Image) -> bytes:
    with Image.open(io.BytesIO(orig_bytes)) as orig:
        w, h = orig.size
    resized = master.resize((w, h), Image.Resampling.LANCZOS)
    buf = io.BytesIO()
    resized.save(buf, format="PNG", optimize=True)
    return buf.getvalue()


def _extract_adaptive_layers(xml_bytes: bytes) -> list[tuple[int, str]]:
    doc = parse_axml(xml_bytes)
    layers: list[tuple[int, str]] = []
    for child in doc.root.children:
        if child.name in ("background", "foreground", "monochrome"):
            attr = child.get_attr("drawable")
            if attr and attr.data_type == TYPE_REFERENCE and isinstance(attr.data_value, int):
                layers.append((attr.data_value, child.name))
    return layers


def build_adaptive_layer_vector(role: str) -> bytes:
    """Create classic HerTok Material You 3 Duotone vector XML (#4D2F8B / #F3ECFF)."""
    if role == "background":
        return build_vector_axml(
            108.0,
            108.0,
            108.0,
            108.0,
            [("M0,0 h108 v108 h-108 z", 0xFF4D2F8B)],
        )

    scallop_path = (
        "M54.00,23.20 L55.59,23.67 L57.05,24.97 L58.31,26.76 L59.40,28.60 L60.42,30.06 "
        "L61.53,30.84 L62.88,30.86 L64.56,30.28 L66.52,29.43 L68.59,28.72 L70.54,28.53 "
        "L72.10,29.08 L73.11,30.40 L73.53,32.31 L73.50,34.50 L73.30,36.63 L73.26,38.40 "
        "L73.70,39.68 L74.79,40.50 L76.49,41.02 L78.57,41.48 L80.67,42.13 L82.35,43.12 "
        "L83.29,44.48 L83.33,46.14 L82.55,47.93 L81.24,49.69 L79.82,51.29 L78.75,52.70 "
        "L78.35,54.00 L78.75,55.30 L79.82,56.71 L81.24,58.31 L82.55,60.07 L83.33,61.86 "
        "L83.29,63.52 L82.35,64.88 L80.67,65.87 L78.57,66.52 L76.49,66.98 L74.79,67.50 "
        "L73.70,68.32 L73.26,69.60 L73.30,71.37 L73.50,73.50 L73.53,75.69 L73.11,77.60 "
        "L72.10,78.92 L70.54,79.47 L68.59,79.28 L66.52,78.57 L64.56,77.72 L62.88,77.14 "
        "L61.53,77.16 L60.42,77.94 L59.40,79.40 L58.31,81.24 L57.05,83.03 L55.59,84.33 "
        "L54.00,84.80 L52.41,84.33 L50.95,83.03 L49.69,81.24 L48.60,79.40 L47.58,77.94 "
        "L46.47,77.16 L45.12,77.14 L43.44,77.72 L41.48,78.57 L39.41,79.28 L37.46,79.47 "
        "L35.90,78.92 L34.89,77.60 L34.47,75.69 L34.50,73.50 L34.70,71.37 L34.74,69.60 "
        "L34.30,68.32 L33.21,67.50 L31.51,66.98 L29.43,66.52 L27.33,65.87 L25.65,64.88 "
        "L24.71,63.52 L24.67,61.86 L25.45,60.07 L26.76,58.31 L28.18,56.71 L29.25,55.30 "
        "L29.65,54.00 L29.25,52.70 L28.18,51.29 L26.76,49.69 L25.45,47.93 L24.67,46.14 "
        "L24.71,44.48 L25.65,43.12 L27.33,42.13 L29.43,41.48 L31.51,41.02 L33.21,40.50 "
        "L34.30,39.68 L34.74,38.40 L34.70,36.63 L34.50,34.50 L34.47,32.31 L34.89,30.40 "
        "L35.90,29.08 L37.46,28.53 L39.41,28.72 L41.48,29.43 L43.44,30.28 L45.12,30.86 "
        "L46.47,30.84 L47.58,30.06 L48.60,28.60 L49.69,26.76 L50.95,24.97 L52.41,23.67 Z"
    )
    note_path = (
        "M57.00,63.00 L56.86,64.25 L56.46,65.46 L55.79,66.60 L54.89,67.63 L53.79,68.52 "
        "L52.50,69.24 L51.08,69.77 L49.56,70.09 L48.00,70.20 L46.44,70.09 L44.92,69.77 "
        "L43.50,69.24 L42.21,68.52 L41.11,67.63 L40.21,66.60 L39.54,65.46 L39.14,64.25 "
        "L39.00,63.00 L39.14,61.75 L39.54,60.54 L40.21,59.40 L41.11,58.37 L42.21,57.48 "
        "L43.50,56.76 L44.92,56.23 L46.44,55.91 L48.00,55.80 L49.56,55.91 L51.08,56.23 "
        "L52.50,56.76 L53.79,57.48 L54.89,58.37 L55.79,59.40 L56.46,60.54 L56.86,61.75 Z "
        "M51.60,40.20 L51.65,39.67 L51.81,39.17 L52.06,38.70 L52.39,38.29 L52.80,37.96 "
        "L53.27,37.71 L53.77,37.55 L54.30,37.50 L55.35,37.74 L56.37,38.02 L57.36,38.36 "
        "L58.33,38.74 L59.27,39.18 L60.18,39.66 L61.07,40.19 L61.92,40.78 L62.76,41.41 "
        "L63.56,42.09 L64.33,42.82 L65.08,43.59 L65.80,44.42 L66.50,45.30 L67.16,46.22 "
        "L67.80,47.20 L68.54,48.43 L68.45,49.42 L67.99,50.30 L67.22,50.94 L66.27,51.24 "
        "L65.28,51.15 L64.40,50.69 L63.76,49.92 L63.74,49.71 L63.28,49.24 L62.82,48.79 "
        "L62.36,48.36 L61.91,47.95 L61.45,47.57 L61.00,47.20 L60.55,46.85 L60.10,46.52 "
        "L59.65,46.22 L59.21,45.93 L58.76,45.66 L58.32,45.42 L57.88,45.19 L57.44,44.99 "
        "L57.00,44.80 L57.00,60.80 L56.79,61.83 L56.21,62.71 L55.33,63.29 L54.30,63.50 "
        "L53.27,63.29 L52.39,62.71 L51.81,61.83 L51.60,60.80 Z"
    )
    paths: list[tuple[str, int]] = []
    if role != "monochrome":
        paths.append((scallop_path, 0xFFF3ECFF))
        paths.append((note_path, 0xFF4D2F8B))
    else:
        paths.append((scallop_path, 0xFFFFFFFF))
    return build_vector_axml(108.0, 108.0, 108.0, 108.0, paths)
