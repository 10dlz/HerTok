# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.

"""AOSP binary XML (AXML / ResXMLTree) parser, DOM editor, and serializer."""

from __future__ import annotations

from dataclasses import dataclass, field
import struct
from typing import Iterable

# Chunk type constants from AOSP frameworks/base/libs/androidfw/include/androidfw/ResourceTypes.h
CHUNK_STRING_POOL = 0x0001
CHUNK_XML = 0x0003
CHUNK_XML_START_NS = 0x0100
CHUNK_XML_END_NS = 0x0101
CHUNK_XML_START_TAG = 0x0102
CHUNK_XML_END_TAG = 0x0103
CHUNK_XML_CDATA = 0x0104
CHUNK_XML_RES_MAP = 0x0180

# Res_value data types
TYPE_NULL = 0x00
TYPE_REFERENCE = 0x01
TYPE_STRING = 0x03
TYPE_FLOAT = 0x04
TYPE_DIMENSION = 0x05
TYPE_INT_DEC = 0x10
TYPE_INT_HEX = 0x11
TYPE_INT_BOOLEAN = 0x12
TYPE_INT_COLOR_ARGB8 = 0x1C

ANDROID_NS = "http://schemas.android.com/apk/res/android"

# Well-known Android framework attribute resource IDs (frameworks/base/core/res/res/values/attrs.xml)
ANDROID_ATTR_IDS: dict[str, int] = {
    "theme": 0x01010000,
    "label": 0x01010001,
    "icon": 0x01010002,
    "name": 0x01010003,
    "enabled": 0x0101000E,
    "exported": 0x01010010,
    "authorities": 0x01010018,
    "initOrder": 0x0101001A,
    "launchMode": 0x0101001D,
    "configChanges": 0x0101001F,
    "mimeType": 0x01010026,
    "scheme": 0x01010027,
    "host": 0x01010028,
    "pathPrefix": 0x0101002B,
    "pathPattern": 0x0101002C,
    "height": 0x01010155,
    "width": 0x01010159,
    "drawable": 0x01010199,
    "windowSoftInputMode": 0x0101022B,
    "maxSdkVersion": 0x01010271,
    "viewportWidth": 0x01010402,
    "viewportHeight": 0x01010403,
    "fillColor": 0x01010404,
    "pathData": 0x01010405,
    "roundIcon": 0x0101052C,
}


@dataclass
class XmlAttr:
    """Single compiled XML attribute."""

    ns: str | None
    name: str
    res_id: int | None
    raw_value: str | None
    data_type: int
    data_value: int | str  # str when data_type == TYPE_STRING


@dataclass
class XmlElement:
    """Compiled XML node with child elements."""

    ns: str | None
    name: str
    attrs: list[XmlAttr] = field(default_factory=list)
    children: list["XmlElement"] = field(default_factory=list)
    line: int = 1
    comment: str | None = None
    cdata: str | None = None

    def get_attr(self, name: str, ns: str | None = ANDROID_NS) -> XmlAttr | None:
        for a in self.attrs:
            if a.name == name and a.ns == ns:
                return a
        return None

    def set_attr(
        self,
        name: str,
        value: int | str | bool,
        *,
        ns: str | None = ANDROID_NS,
        res_id: int | None = None,
        data_type: int | None = None,
    ) -> None:
        resolved_rid = res_id if res_id is not None else (ANDROID_ATTR_IDS.get(name) if ns == ANDROID_NS else None)
        if isinstance(value, bool):
            dt = TYPE_INT_BOOLEAN if data_type is None else data_type
            dv: int | str = 0xFFFFFFFF if value else 0
            raw: str | None = None
        elif isinstance(value, int):
            dt = TYPE_INT_DEC if data_type is None else data_type
            dv = value & 0xFFFFFFFF
            raw = None
        else:
            dt = TYPE_STRING if data_type is None else data_type
            dv = value
            raw = value

        existing = self.get_attr(name, ns=ns)
        if existing is not None:
            existing.res_id = resolved_rid if resolved_rid is not None else existing.res_id
            existing.raw_value = raw
            existing.data_type = dt
            existing.data_value = dv
            return
        self.attrs.append(
            XmlAttr(
                ns=ns,
                name=name,
                res_id=resolved_rid,
                raw_value=raw,
                data_type=dt,
                data_value=dv,
            )
        )


@dataclass
class AxmlDocument:
    """Parsed compiled binary XML tree and its declared namespaces."""

    namespaces: list[tuple[str, str]]  # (prefix, uri)
    root: XmlElement


def decode_string_pool(buf: bytes, offset: int) -> tuple[list[str], int]:
    """Decode AOSP ResStringPool chunk starting at offset -> (strings, chunk_size)."""
    ctype, hdr_size, chunk_size = struct.unpack_from("<HHI", buf, offset)
    if ctype != CHUNK_STRING_POOL:
        raise ValueError(f"Expected CHUNK_STRING_POOL (0x0001), got 0x{ctype:04x}")
    str_count, _sty_count, flags, str_start, _sty_start = struct.unpack_from("<IIIII", buf, offset + 8)
    is_utf8 = bool(flags & (1 << 8))
    offsets = struct.unpack_from(f"<{str_count}I", buf, offset + hdr_size)
    pool_base = offset + str_start
    strings: list[str] = []

    for str_off in offsets:
        p = pool_base + str_off
        if is_utf8:
            char_len = buf[p]
            p += 2 if (char_len & 0x80) else 1
            byte_len = buf[p]
            if byte_len & 0x80:
                byte_len = ((byte_len & 0x7F) << 8) | buf[p + 1]
                p += 2
            else:
                p += 1
            strings.append(buf[p : p + byte_len].decode("utf-8", errors="replace"))
        else:
            char_len = struct.unpack_from("<H", buf, p)[0]
            p += 2
            if char_len & 0x8000:
                char_len = ((char_len & 0x7FFF) << 16) | struct.unpack_from("<H", buf, p)[0]
                p += 2
            strings.append(buf[p : p + char_len * 2].decode("utf-16-le", errors="replace"))
    return strings, chunk_size


def parse_axml(data: bytes) -> AxmlDocument:
    """Parse binary Android XML bytes into an editable AxmlDocument tree."""
    ctype, hdr_size, file_size = struct.unpack_from("<HHI", data, 0)
    if ctype != CHUNK_XML:
        raise ValueError(f"Not a valid binary XML (type=0x{ctype:04x})")

    off = hdr_size
    limit = min(len(data), file_size)
    strings: list[str] = []
    res_ids: list[int] = []
    namespaces: list[tuple[str, str]] = []
    seen_ns: set[tuple[str, str]] = set()
    stack: list[XmlElement] = []
    root: XmlElement | None = None

    def get_s(idx: int) -> str | None:
        return strings[idx] if 0 <= idx < len(strings) else None

    while off + 8 <= limit:
        ct, chs, cs = struct.unpack_from("<HHI", data, off)
        if cs < 8:
            raise ValueError(f"Corrupt XML chunk size {cs} at offset {off}")

        if ct == CHUNK_STRING_POOL:
            strings, _ = decode_string_pool(data, off)
        elif ct == CHUNK_XML_RES_MAP:
            count = (cs - chs) // 4
            res_ids = list(struct.unpack_from(f"<{count}I", data, off + chs))
        elif ct == CHUNK_XML_START_NS:
            pfx_i, uri_i = struct.unpack_from("<ii", data, off + chs)
            pair = (get_s(pfx_i) or "", get_s(uri_i) or "")
            if pair not in seen_ns:
                seen_ns.add(pair)
                namespaces.append(pair)
        elif ct == CHUNK_XML_START_TAG:
            line, cmt_i = struct.unpack_from("<Ii", data, off + 8)
            ns_i, name_i, at_st, at_sz, at_cnt = struct.unpack_from("<iiHHH", data, off + chs)
            elem = XmlElement(
                ns=get_s(ns_i),
                name=get_s(name_i) or "",
                line=line,
                comment=get_s(cmt_i),
            )
            ab = off + chs + at_st
            for k in range(at_cnt):
                a_ns, a_name, a_raw, _sz, _r0, dtype, dval = struct.unpack_from(
                    "<iiiHBBI", data, ab + k * at_sz
                )
                rid = res_ids[a_name] if 0 <= a_name < len(res_ids) else None
                val: int | str = (get_s(dval) or "") if dtype == TYPE_STRING else dval
                elem.attrs.append(
                    XmlAttr(
                        ns=get_s(a_ns),
                        name=get_s(a_name) or "",
                        res_id=rid,
                        raw_value=get_s(a_raw),
                        data_type=dtype,
                        data_value=val,
                    )
                )
            if stack:
                stack[-1].children.append(elem)
            else:
                root = elem
            stack.append(elem)
        elif ct == CHUNK_XML_CDATA:
            if stack:
                txt_i = struct.unpack_from("<i", data, off + chs)[0]
                stack[-1].cdata = get_s(txt_i)
        elif ct == CHUNK_XML_END_TAG:
            if stack:
                stack.pop()
        off += cs

    if root is None:
        raise ValueError("AXML document contained no root element")
    return AxmlDocument(namespaces=namespaces, root=root)


def serialize_axml(doc: AxmlDocument) -> bytes:
    """Serialize an AxmlDocument back into AOSP UTF-16LE binary XML."""
    # Step 1: Collect unique attribute (name -> res_id) pairs so ResMap stays 1:1 with string[0..K-1]
    attr_rids: dict[str, int] = {}
    other_strings: set[str] = set()

    for pfx, uri in doc.namespaces:
        other_strings.add(pfx)
        other_strings.add(uri)

    def collect(elem: XmlElement) -> None:
        if elem.ns:
            other_strings.add(elem.ns)
        other_strings.add(elem.name)
        if elem.comment:
            other_strings.add(elem.comment)
        if elem.cdata:
            other_strings.add(elem.cdata)
        for attr in elem.attrs:
            if attr.ns:
                other_strings.add(attr.ns)
            if attr.res_id is not None:
                if attr.name not in attr_rids:
                    attr_rids[attr.name] = attr.res_id
            else:
                other_strings.add(attr.name)
            if attr.raw_value is not None:
                other_strings.add(attr.raw_value)
            if attr.data_type == TYPE_STRING and isinstance(attr.data_value, str):
                other_strings.add(attr.data_value)
        for ch in elem.children:
            collect(ch)

    collect(doc.root)

    # ResID strings come first sorted ascending by res_id (matching aapt/aapt2 convention)
    rid_items = sorted(attr_rids.items(), key=lambda kv: (kv[1], kv[0]))
    pool_strings: list[str] = [name for name, _rid in rid_items]
    res_ids: list[int] = [rid for _name, rid in rid_items]
    rid_name_set = set(pool_strings)

    for s in sorted(other_strings):
        if s not in rid_name_set:
            pool_strings.append(s)

    str_to_idx = {s: idx for idx, s in enumerate(pool_strings)}

    def sidx(val: str | None) -> int:
        return -1 if val is None else str_to_idx[val]

    chunks: list[bytes] = [
        _encode_string_pool_utf16(pool_strings),
        _encode_res_map(res_ids),
    ]

    for pfx, uri in doc.namespaces:
        chunks.append(_encode_ns_chunk(CHUNK_XML_START_NS, 1, sidx(pfx), sidx(uri)))

    def emit(elem: XmlElement) -> None:
        # Sort attributes with res_id ascending, keeping non-res_id attrs after
        attrs_sorted = sorted(
            elem.attrs,
            key=lambda a: (0, a.res_id, a.name) if a.res_id is not None else (1, 0, a.name),
        )
        id_idx = 0
        class_idx = 0
        style_idx = 0
        for pos, a in enumerate(attrs_sorted, start=1):
            if a.ns is None:
                if a.name == "id":
                    id_idx = pos
                elif a.name == "class":
                    class_idx = pos
                elif a.name == "style":
                    style_idx = pos

        attr_bytes = bytearray()
        for a in attrs_sorted:
            if a.data_type == TYPE_STRING and isinstance(a.data_value, str):
                dval = sidx(a.data_value)
            else:
                dval = int(a.data_value) & 0xFFFFFFFF
            attr_bytes.extend(
                struct.pack(
                    "<iiiHBBI",
                    sidx(a.ns),
                    sidx(a.name),
                    sidx(a.raw_value),
                    8,  # sizeof(Res_value)
                    0,  # res0
                    a.data_type & 0xFF,
                    dval,
                )
            )

        ext = struct.pack(
            "<iiHHHHHH",
            sidx(elem.ns),
            sidx(elem.name),
            20,  # attrStart
            20,  # attrSize
            len(attrs_sorted),
            id_idx,
            class_idx,
            style_idx,
        )
        start_size = 16 + len(ext) + len(attr_bytes)
        chunks.append(
            struct.pack("<HHIii", CHUNK_XML_START_TAG, 16, start_size, elem.line, sidx(elem.comment))
            + ext
            + bytes(attr_bytes)
        )
        if elem.cdata is not None:
            cdata_chunk = struct.pack(
                "<HHIiiiHBBi",
                CHUNK_XML_CDATA,
                16,
                28,
                elem.line,
                -1,
                sidx(elem.cdata),
                8,
                0,
                TYPE_NULL,
                0,
            )
            chunks.append(cdata_chunk)
        for ch in elem.children:
            emit(ch)
        chunks.append(
            struct.pack(
                "<HHIiiii",
                CHUNK_XML_END_TAG,
                16,
                24,
                elem.line,
                sidx(elem.comment),
                sidx(elem.ns),
                sidx(elem.name),
            )
        )

    emit(doc.root)

    for pfx, uri in reversed(doc.namespaces):
        chunks.append(_encode_ns_chunk(CHUNK_XML_END_NS, doc.root.line, sidx(pfx), sidx(uri)))

    body = b"".join(chunks)
    return struct.pack("<HHI", CHUNK_XML, 8, 8 + len(body)) + body


def _encode_string_pool_utf16(strings: list[str]) -> bytes:
    header_size = 28
    offsets: list[int] = []
    blob = bytearray()
    for s in strings:
        offsets.append(len(blob))
        u16 = s.encode("utf-16-le")
        char_len = len(u16) // 2
        if char_len >= 0x8000:
            hi = 0x8000 | ((char_len >> 16) & 0x7FFF)
            lo = char_len & 0xFFFF
            blob.extend(struct.pack("<HH", hi, lo))
        else:
            blob.extend(struct.pack("<H", char_len))
        blob.extend(u16)
        blob.extend(b"\x00\x00")

    while len(blob) % 4 != 0:
        blob.extend(b"\x00")

    str_start = header_size + 4 * len(strings)
    total_size = str_start + len(blob)
    hdr = struct.pack(
        "<HHIIIIII",
        CHUNK_STRING_POOL,
        header_size,
        total_size,
        len(strings),
        0,  # styleCount
        0,  # UTF-16LE flags
        str_start,
        0,  # stylesStart
    )
    idx_bytes = struct.pack(f"<{len(offsets)}I", *offsets) if offsets else b""
    return hdr + idx_bytes + bytes(blob)


def _encode_res_map(res_ids: list[int]) -> bytes:
    chunk_size = 8 + 4 * len(res_ids)
    hdr = struct.pack("<HHI", CHUNK_XML_RES_MAP, 8, chunk_size)
    body = struct.pack(f"<{len(res_ids)}I", *res_ids) if res_ids else b""
    return hdr + body


def _encode_ns_chunk(ctype: int, line: int, prefix_idx: int, uri_idx: int) -> bytes:
    return struct.pack("<HHIiiii", ctype, 16, 24, line, -1, prefix_idx, uri_idx)


def patch_manifest(
    raw_xml: bytes,
    app_label: str = "HerTok",
    package_override: str | None = None,
    runtime_pkg: str = "xyz.dlz10.hertok",
    rename_shared_authorities: bool = True,
) -> bytes:
    """Apply HerTok manifest edits: label, permissions, provider, Studio activity & deep links."""
    doc = parse_axml(raw_xml)
    manifest = doc.root
    if manifest.name != "manifest":
        raise ValueError(f"Expected <manifest>, got <{manifest.name}>")

    if ("android", ANDROID_NS) not in doc.namespaces:
        doc.namespaces.append(("android", ANDROID_NS))

    pkg_attr = manifest.get_attr("package", ns=None)
    orig_pkg = str(pkg_attr.data_value) if pkg_attr is not None else "com.zhiliaoapp.musically"
    effective_pkg = package_override or orig_pkg
    if package_override and pkg_attr is not None:
        pkg_attr.data_value = package_override
        pkg_attr.raw_value = package_override

    app = next((c for c in manifest.children if c.name == "application"), None)
    if app is None:
        raise ValueError("<application> element missing in AndroidManifest.xml")

    # 1. Replace app display label
    app.set_attr("label", app_label)

    # 2. Ensure required runtime permissions exist cleanly
    existing_perms = {
        str(c.get_attr("name").data_value)
        for c in manifest.children
        if c.name == "uses-permission" and c.get_attr("name") is not None
    }
    wanted_perms: list[tuple[str, int | None]] = [
        ("android.permission.POST_NOTIFICATIONS", None),
        ("android.permission.RECEIVE_BOOT_COMPLETED", None),
        ("android.permission.REQUEST_INSTALL_PACKAGES", None),
        ("android.permission.WRITE_EXTERNAL_STORAGE", 28),
    ]
    for perm_name, max_sdk in wanted_perms:
        if perm_name in existing_perms:
            continue
        perm_elem = XmlElement(ns=None, name="uses-permission")
        perm_elem.set_attr("name", perm_name)
        if max_sdk is not None:
            perm_elem.set_attr("maxSdkVersion", max_sdk)
        manifest.children.insert(0, perm_elem)

    # 3. Isolate shared non-package provider authorities to prevent install conflicts
    hertok_provider_cls = f"{runtime_pkg}.HerTokProvider"
    studio_activity_cls = f"{runtime_pkg}.HerTokStudioActivity"
    streak_alarm_cls = f"{runtime_pkg}.HerStreakAlarmReceiver"
    plugin_import_cls = f"{runtime_pkg}.plugins.HerPluginImportActivity"
    plugin_editor_cls = f"{runtime_pkg}.plugins.HerPluginEditorActivity"

    # Remove any prior HerTok component definitions so edits are idempotent
    app.children = [
        c
        for c in app.children
        if not (
            (c.name == "provider" and c.get_attr("name") and c.get_attr("name").data_value == hertok_provider_cls)
            or (
                c.name == "activity"
                and c.get_attr("name")
                and c.get_attr("name").data_value in (studio_activity_cls, plugin_import_cls, plugin_editor_cls)
            )
            or (c.name == "receiver" and c.get_attr("name") and c.get_attr("name").data_value == streak_alarm_cls)
        )
    ]

    if rename_shared_authorities:
        for child in app.children:
            if child.name != "provider":
                continue
            auth_attr = child.get_attr("authorities")
            if auth_attr is None or not isinstance(auth_attr.data_value, str):
                continue
            parts = auth_attr.data_value.split(";")
            updated_parts: list[str] = []
            changed = False
            for part in parts:
                if package_override and orig_pkg in part:
                    updated_parts.append(part.replace(orig_pkg, effective_pkg))
                    changed = True
                elif effective_pkg not in part and not part.endswith(".hertok"):
                    updated_parts.append(f"{part}.hertok")
                    changed = True
                else:
                    updated_parts.append(part)
            if changed:
                new_auth = ";".join(updated_parts)
                auth_attr.data_value = new_auth
                auth_attr.raw_value = new_auth

    # 4. Inject HerTokProvider for process-startup lifecycle registration
    provider = XmlElement(ns=None, name="provider")
    provider.set_attr("name", hertok_provider_cls)
    provider.set_attr("enabled", True)
    provider.set_attr("exported", False)
    provider.set_attr("authorities", f"{effective_pkg}.hertok.provider")
    provider.set_attr("initOrder", 0x7FFFFFFF)
    app.children.append(provider)

    # 5. Inject HerTokStudioActivity (android:Theme.Material.NoActionBar = 0x0103022E) + Deep Links
    activity = XmlElement(ns=None, name="activity")
    activity.set_attr("theme", 0x0103022E, data_type=TYPE_REFERENCE)
    activity.set_attr("label", f"{app_label} Studio")
    activity.set_attr("name", studio_activity_cls)
    activity.set_attr("exported", True)
    activity.set_attr("launchMode", 1, data_type=TYPE_INT_DEC)
    # configChanges: orientation(0x80) | screenSize(0x400) | smallestScreenSize(0x800) | screenLayout(0x100) | keyboardHidden(0x20) = 0x0DA0
    activity.set_attr("configChanges", 0x0DA0, data_type=TYPE_INT_HEX)
    # windowSoftInputMode: adjustResize(0x10) | stateHidden(0x02) = 0x12
    activity.set_attr("windowSoftInputMode", 0x12, data_type=TYPE_INT_HEX)

    # hertok://redeem?code=... and https://herstore.fun/hertok?code=...
    deep_filter = XmlElement(ns=None, name="intent-filter")
    act_view = XmlElement(ns=None, name="action")
    act_view.set_attr("name", "android.intent.action.VIEW")
    cat_def = XmlElement(ns=None, name="category")
    cat_def.set_attr("name", "android.intent.category.DEFAULT")
    cat_bro = XmlElement(ns=None, name="category")
    cat_bro.set_attr("name", "android.intent.category.BROWSABLE")
    deep_filter.children.extend([act_view, cat_def, cat_bro])

    for scheme, host, prefix in (
        ("hertok", "redeem", None),
        ("hertok", "preset", None),
        ("hertok", "studio", None),
        ("hertok", "plugin", None),
        ("hertok", "plugins", None),
        ("https", "herstore.fun", "/hertok"),
        ("https", "www.herstore.fun", "/hertok"),
        ("https", "herstore.pages.dev", "/hertok"),
        ("https", "hermax-dihz.vercel.app", "/hertok"),
    ):
        d = XmlElement(ns=None, name="data")
        d.set_attr("scheme", scheme)
        d.set_attr("host", host)
        if prefix:
            d.set_attr("pathPrefix", prefix)
        deep_filter.children.append(d)

    activity.children.append(deep_filter)
    app.children.append(activity)

    # 5b. Inject HerPluginEditorActivity (on-device .htjs script editor, non-exported, zero intent-filters)
    ed_act = XmlElement(ns=None, name="activity")
    ed_act.set_attr("theme", 0x0103022E, data_type=TYPE_REFERENCE)
    ed_act.set_attr("label", f"{app_label} Script Editor")
    ed_act.set_attr("name", plugin_editor_cls)
    ed_act.set_attr("exported", False)
    ed_act.set_attr("configChanges", 0x0DA0, data_type=TYPE_INT_HEX)
    ed_act.set_attr("windowSoftInputMode", 0x12, data_type=TYPE_INT_HEX)
    app.children.append(ed_act)

    # 6. Inject HerStreakAlarmReceiver for scheduled Auto-Streak delivery & boot re-arm
    receiver = XmlElement(ns=None, name="receiver")
    receiver.set_attr("name", streak_alarm_cls)
    receiver.set_attr("enabled", True)
    receiver.set_attr("exported", False)
    boot_filter = XmlElement(ns=None, name="intent-filter")
    for act_name in (
        "android.intent.action.BOOT_COMPLETED",
        "android.intent.action.MY_PACKAGE_REPLACED",
    ):
        a = XmlElement(ns=None, name="action")
        a.set_attr("name", act_name)
        boot_filter.children.append(a)
    receiver.children.append(boot_filter)
    app.children.append(receiver)

    return serialize_axml(doc)


def build_vector_axml(
    width_dp: float,
    height_dp: float,
    viewport_w: float,
    viewport_h: float,
    paths: Iterable[tuple[str, int]],
) -> bytes:
    """Compile a minimal clean AOSP binary <vector> drawable (px/dp encoded)."""
    root = XmlElement(ns=None, name="vector")
    root.set_attr("width", _encode_dp(width_dp), data_type=TYPE_DIMENSION)
    root.set_attr("height", _encode_dp(height_dp), data_type=TYPE_DIMENSION)
    root.set_attr("viewportWidth", _encode_float_bits(viewport_w), data_type=TYPE_FLOAT)
    root.set_attr("viewportHeight", _encode_float_bits(viewport_h), data_type=TYPE_FLOAT)

    for path_data, argb_color in paths:
        p = XmlElement(ns=None, name="path")
        p.set_attr("fillColor", argb_color & 0xFFFFFFFF, data_type=TYPE_INT_COLOR_ARGB8)
        p.set_attr("pathData", path_data)
        root.children.append(p)

    doc = AxmlDocument(namespaces=[("android", ANDROID_NS)], root=root)
    return serialize_axml(doc)


def _encode_dp(val: float) -> int:
    """Encode a positive DP dimension into Android Res_value COMPLEX format."""
    # COMPLEX_UNIT_DP = 1, COMPLEX_RADIX_23p0 = 0 (mantissa in bits [8..31])
    if val == 0:
        return 1
    mantissa = int(round(val))
    radix = 0
    if abs(val - mantissa) > 1e-4:
        # Use 16p7 radix (bits 4..5 = 1, scale 2^7 = 128)
        mantissa = int(round(val * 128))
        radix = 1
    return ((mantissa & 0xFFFFFF) << 8) | (radix << 4) | 0x01


def _encode_float_bits(val: float) -> int:
    return struct.unpack("<I", struct.pack("<f", float(val)))[0]
