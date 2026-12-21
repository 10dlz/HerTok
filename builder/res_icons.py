# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.

"""Android ResTable reader and HerTok launcher icon asset builder."""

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
    """Create approved HerTok v3.0.0 scalloped seal + violet note + bold white H adaptive XML layers."""
    if role == "background":
        return build_vector_axml(
            108.0,
            108.0,
            108.0,
            108.0,
            [("M0,0 h108 v108 h-108 z", 0xFF371758)],
        )

    # 10-lobe scalloped lavender medallion matching approved master icon (centered in 108dp safe zone)
    medallion_pts: list[str] = []
    steps = 120
    for i in range(steps):
        ang = (2.0 * math.pi * i) / steps - math.pi / 2.0
        r = 28.8 + 2.4 * math.cos(10.0 * ang)
        x = 54.0 + r * math.cos(ang)
        y = 54.0 + r * math.sin(ang)
        medallion_pts.append(f"{'M' if i == 0 else 'L'}{x:.2f},{y:.2f}")
    medallion_path = " ".join(medallion_pts) + " Z"

    # Outer dark outline around scalloped medallion
    outline_pts: list[str] = []
    for i in range(steps):
        ang = (2.0 * math.pi * i) / steps - math.pi / 2.0
        r = 30.2 + 2.4 * math.cos(10.0 * ang)
        x = 54.0 + r * math.cos(ang)
        y = 54.0 + r * math.sin(ang)
        outline_pts.append(f"{'M' if i == 0 else 'L'}{x:.2f},{y:.2f}")
    outline_path = " ".join(outline_pts) + " Z"

    # Rounded chunky musical note silhouette (matching approved master)
    note_outline = (
        "M55.2,34.4 C57.9,34.1 60.2,36.2 60.5,39.2 L60.8,41.6 "
        "C62.2,43.2 64.9,44.4 67.5,45.2 C70.2,46.0 71.1,49.5 68.7,51.2 "
        "C66.7,52.6 63.4,52.2 61.1,51.0 L61.7,61.8 "
        "C62.0,67.6 58.2,71.4 51.8,71.9 L44.6,72.4 "
        "C38.6,72.8 35.1,69.1 34.7,63.2 L34.4,57.4 "
        "C34.1,51.9 37.9,48.2 43.8,47.8 L51.4,47.3 L50.9,39.6 "
        "C50.7,36.6 52.5,34.7 55.2,34.4 Z"
    )
    note_fill = (
        "M55.3,35.6 C57.3,35.4 59.1,37.0 59.3,39.3 L59.6,42.3 "
        "C61.3,44.1 64.2,45.3 66.9,46.2 C68.8,46.8 69.3,49.1 67.7,50.2 "
        "C65.8,51.4 62.6,50.8 60.0,49.4 L60.6,61.7 "
        "C60.9,66.7 57.6,70.0 51.7,70.5 L44.7,71.0 "
        "C39.5,71.3 36.4,68.2 36.1,63.1 L35.8,57.5 "
        "C35.5,52.8 38.7,49.6 43.9,49.2 L52.7,48.6 L52.1,39.5 "
        "C51.9,37.2 53.3,35.8 55.3,35.6 Z"
    )

    # Bold rounded white letter H centered inside the note body
    h_outline = (
        "M41.3,54.2 C41.3,52.9 42.3,51.9 43.6,51.9 C44.9,51.9 45.9,52.9 45.9,54.2 "
        "L45.9,58.6 L51.3,58.3 L51.3,53.9 C51.3,52.6 52.3,51.6 53.6,51.6 "
        "C54.9,51.6 55.9,52.6 55.9,53.9 L55.9,65.5 C55.9,66.8 54.9,67.8 53.6,67.8 "
        "C52.3,67.8 51.3,66.8 51.3,65.5 L51.3,62.3 L45.9,62.6 L45.9,65.8 "
        "C45.9,67.1 44.9,68.1 43.6,68.1 C42.3,68.1 41.3,67.1 41.3,65.8 Z"
    )
    h_fill = (
        "M42.2,54.3 C42.2,53.5 42.8,52.8 43.6,52.8 C44.4,52.8 45.0,53.5 45.0,54.3 "
        "L45.0,59.4 L52.2,59.1 L52.2,54.0 C52.2,53.2 52.8,52.5 53.6,52.5 "
        "C54.4,52.5 55.0,53.2 55.0,54.0 L55.0,65.4 C55.0,66.2 54.4,66.9 53.6,66.9 "
        "C52.8,66.9 52.2,66.2 52.2,65.4 L52.2,61.6 L45.0,61.9 L45.0,65.7 "
        "C45.0,66.5 44.4,67.2 43.6,67.2 C42.8,67.2 42.2,66.5 42.2,65.7 Z"
    )

    paths: list[tuple[str, int]] = []
    if role != "monochrome":
        paths.append((outline_path, 0xFF220B3A))
        paths.append((medallion_path, 0xFFE6DCF5))
        paths.append((note_outline, 0xFF220B3A))
        paths.append((note_fill, 0xFF471C7A))
        paths.append((h_outline, 0xFF220B3A))
        paths.append((h_fill, 0xFFFFFFFF))
    else:
        paths.append((medallion_path, 0xFFFFFFFF))
        paths.append((note_fill, 0xFF000000))
        paths.append((h_fill, 0xFFFFFFFF))
    return build_vector_axml(108.0, 108.0, 108.0, 108.0, paths)
