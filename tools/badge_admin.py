# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.
# SPDX-License-Identifier: LicenseRef-HerTok-AllRightsReserved-ReadOnly
# Source-available for viewing and analysis only; see LICENSE.

"""PC Admin CLI & interactive tool for granting/revoking live HerTok badges."""

from __future__ import annotations

import argparse
import base64
import json
import pathlib
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

SECRET_FILE = pathlib.Path(__file__).with_name("badge_admin_secret.json")

BADGE_CATALOG = (
    (1, "owner", "Создатель"),
    (2, "verified", "Верификация"),
    (4, "hertok", "HerTok"),
    (8, "friend", "Друг"),
    (16, "vip", "VIP"),
)

NAME_TO_MASK = {
    "owner": 1,
    "creator": 1,
    "crown": 1,
    "verified": 2,
    "check": 2,
    "hertok": 4,
    "heart": 4,
    "friend": 8,
    "star": 8,
    "vip": 16,
    "gem": 16,
}


def load_secret() -> dict:
    if not SECRET_FILE.exists():
        raise FileNotFoundError(f"Missing secret config: {SECRET_FILE}")
    return json.loads(SECRET_FILE.read_text(encoding="utf-8"))


def b64u_encode(raw: bytes) -> str:
    return base64.urlsafe_b64encode(raw).decode("ascii").rstrip("=")


def b64u_decode(s: str) -> bytes:
    pad = "=" * ((4 - len(s) % 4) % 4)
    return base64.urlsafe_b64decode(s + pad)


def canonical_payload(uid: str, mask: int, ts: int, label: str, color: str) -> bytes:
    lb = (label or "").strip().replace("|", " ")
    cl = (color or "").strip().replace("|", "")
    msg = f"HTK1|{uid}|{mask}|{ts}|{lb}|{cl}"
    return msg.encode("utf-8")


def sign_grant(priv_b64: str, uid: str, mask: int, ts: int, label: str, color: str) -> str:
    priv = serialization.load_der_private_key(base64.b64decode(priv_b64), password=None)
    sig = priv.sign(canonical_payload(uid, mask, ts, label, color), ec.ECDSA(hashes.SHA256()))
    return b64u_encode(sig)


def verify_grant(pub_b64: str, uid: str, entry: dict) -> bool:
    try:
        mask = int(entry.get("m", 0))
        ts = int(entry.get("t", 0))
        label = str(entry.get("lb", "") or "")
        color = str(entry.get("cl", "") or "")
        sig_str = str(entry.get("sig", "") or "")
        if not sig_str:
            return False
        pub = serialization.load_der_public_key(base64.b64decode(pub_b64))
        pub.verify(b64u_decode(sig_str), canonical_payload(uid, mask, ts, label, color), ec.ECDSA(hashes.SHA256()))
        return True
    except Exception:
        return False


def http_json(url: str, method: str = "GET", body: dict | None = None) -> dict:
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        method=method,
        headers={
            "Content-Type": "application/json; charset=utf-8",
            "User-Agent": "HerTokAdminPC/2.0",
        },
    )
    with urllib.request.urlopen(req, timeout=12) as resp:
        raw = resp.read().decode("utf-8", errors="replace")
        return json.loads(raw) if raw.strip() else {}


def resolve_tiktok_uid(handle_or_uid: str, existing_grants: dict | None = None) -> tuple[str, str]:
    cleaned = handle_or_uid.strip().lstrip("@")
    if not cleaned:
        raise ValueError("Пустой UID или @username")
    if cleaned.isdigit():
        return cleaned, ""

    low = cleaned.lower()
    if existing_grants:
        for uid, entry in existing_grants.items():
            if isinstance(entry, dict) and str(entry.get("h", "")).strip().lstrip("@").lower() == low:
                return uid, cleaned

    url = f"https://www.tiktok.com/@{urllib.parse.quote(cleaned)}"
    req = urllib.request.Request(
        url,
        headers={
            "User-Agent": (
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
            ),
            "Accept-Language": "en-US,en;q=0.9",
        },
    )
    html = ""
    try:
        with urllib.request.urlopen(req, timeout=12) as resp:
            html = resp.read().decode("utf-8", errors="replace")
    except Exception as exc:
        raise RuntimeError(f"Не удалось получить профиль tiktok.com/@{cleaned}: {exc}") from exc

    patterns = [
        r'"userInfo"\s*:\s*\{\s*"user"\s*:\s*\{[^}]*?"id"\s*:\s*"(\d{5,25})"',
        r'"uniqueId"\s*:\s*"' + re.escape(cleaned) + r'"[^}]{0,400}?"id"\s*:\s*"(\d{5,25})"',
        r'"id"\s*:\s*"(\d{5,25})"[^}]{0,400}?"uniqueId"\s*:\s*"' + re.escape(cleaned) + r'"',
        r'"authorId"\s*:\s*"(\d{5,25})"',
    ]
    for pat in patterns:
        m = re.search(pat, html, re.IGNORECASE | re.DOTALL)
        if m:
            return m.group(1), cleaned
    raise RuntimeError(f"UID для @{cleaned} не найден на странице TikTok — введи числовой UID вручную.")


def parse_mask(spec: str) -> int:
    s = spec.strip().lower()
    if not s:
        return 0
    if s.isdigit():
        return int(s)
    mask = 0
    for part in re.split(r"[,+|\s]+", s):
        part = part.strip()
        if not part:
            continue
        if part.isdigit():
            mask |= int(part)
        elif part in NAME_TO_MASK:
            mask |= NAME_TO_MASK[part]
        else:
            raise ValueError(f"Неизвестный значок: {part}")
    return mask


def format_mask(mask: int) -> str:
    names = [f"{title}({bit})" for bit, _code, title in BADGE_CATALOG if mask & bit]
    return ", ".join(names) if names else "нет (снято)"


def push_grant(secret: dict, uid: str, handle: str, mask: int, label: str = "", color: str = "") -> dict:
    ts = int(time.time())
    lb = (label or "").strip()
    cl = (color or "").strip()
    sig = sign_grant(secret["private_key_pkcs8_b64"], uid, mask, ts, lb, cl)
    payload = {
        "m": mask,
        "t": ts,
        "ak": secret["ak"],
        "sig": sig,
    }
    if handle:
        payload["h"] = handle
    if lb:
        payload["lb"] = lb
    if cl:
        payload["cl"] = cl
    rtdb = secret["firebase_rtdb"].rstrip("/")
    url = f"{rtdb}/grants/{urllib.parse.quote(uid)}.json"
    return http_json(url, method="PUT", body=payload)


def fetch_all_grants(secret: dict) -> dict:
    rtdb = secret["firebase_rtdb"].rstrip("/")
    res = http_json(f"{rtdb}/grants.json")
    return res if isinstance(res, dict) else {}


def print_catalog() -> None:
    print("Доступные значки:")
    for bit, code, title in BADGE_CATALOG:
        print(f"  {bit:2d}  [{code:8s}]  {title}")


def cmd_list(secret: dict) -> None:
    grants = fetch_all_grants(secret)
    if not grants:
        print("В базе пока нет выданных значков.")
        return
    print(f"Всего записей в облаке: {len(grants)}")
    for uid, entry in sorted(grants.items()):
        if not isinstance(entry, dict):
            continue
        ok = verify_grant(secret["public_key_spki_b64"], uid, entry)
        mask = int(entry.get("m", 0))
        handle = entry.get("h", "")
        lb = entry.get("lb", "")
        cl = entry.get("cl", "")
        tag = f"@{handle}" if handle else "-"
        extra = ""
        if lb:
            extra += f" | текст: {lb}"
        if cl:
            extra += f" | цвет: {cl}"
        status = "OK" if ok else "BAD_SIG"
        print(f"  UID={uid:20s} {tag:18s} [{status}] m={mask:2d} ({format_mask(mask)}){extra}")


def interactive_loop(secret: dict) -> None:
    print("=== HerTok Badge Admin (PC) ===")
    print("Облако:", secret["firebase_rtdb"])
    while True:
        print("\n[1] Выдать/обновить значки")
        print("[2] Снять все значки у пользователя")
        print("[3] Список выданных значков")
        print("[4] Узнать UID по @username")
        print("[0] Выход")
        choice = input("Выбор> ").strip()
        if choice == "0":
            break
        try:
            if choice == "1":
                target = input("Введи @username или числовой UID: ").strip()
                grants = fetch_all_grants(secret)
                uid, handle = resolve_tiktok_uid(target, grants)
                print(f"Найден UID: {uid}" + (f" (@{handle})" if handle else ""))
                print_catalog()
                mask_in = input("Введи маску (сумма чисел, напр. 7) или имена через запятую (напр. owner,verified,hertok): ").strip()
                mask = parse_mask(mask_in)
                lb = input("Кастомная подпись (Enter чтобы пропустить): ").strip()
                cl = input("Цвет (напр. #A78BFA, Enter чтобы пропустить): ").strip()
                push_grant(secret, uid, handle, mask, lb, cl)
                print(f"[ГОТОВО] Выдано для UID={uid}: {format_mask(mask)}")
            elif choice == "2":
                target = input("Введи @username или числовой UID для снятия: ").strip()
                grants = fetch_all_grants(secret)
                uid, handle = resolve_tiktok_uid(target, grants)
                push_grant(secret, uid, handle, 0, "", "")
                print(f"[ГОТОВО] Все значки сняты для UID={uid}")
            elif choice == "3":
                cmd_list(secret)
            elif choice == "4":
                target = input("Введи @username: ").strip()
                uid, handle = resolve_tiktok_uid(target, None)
                print(f"@{handle} -> UID {uid}")
        except Exception as exc:
            print(f"[ОШИБКА] {exc}")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="HerTok PC Badge Manager")
    sub = parser.add_subparsers(dest="cmd")

    g = sub.add_parser("grant", help="Grant or update badges for @user or uid")
    g.add_argument("target", help="@username or numeric TikTok UID")
    g.add_argument("badges", help="Mask (e.g. 7) or names (e.g. owner,verified,hertok)")
    g.add_argument("--label", default="", help="Optional custom badge caption")
    g.add_argument("--color", default="", help="Optional hex tint (e.g. #A78BFA)")
    g.add_argument("--handle", default="", help="Optional explicit handle tag to save")

    r = sub.add_parser("revoke", help="Revoke all badges for @user or uid")
    r.add_argument("target", help="@username or numeric TikTok UID")

    sub.add_parser("list", help="List all cloud badge grants")

    lkp = sub.add_parser("lookup", help="Resolve @username -> numeric TikTok UID")
    lkp.add_argument("target", help="@username")

    args = parser.parse_args(argv)
    secret = load_secret()

    if not args.cmd:
        interactive_loop(secret)
        return 0

    if args.cmd == "list":
        cmd_list(secret)
        return 0

    if args.cmd == "lookup":
        uid, handle = resolve_tiktok_uid(args.target, None)
        print(f"@{handle} -> {uid}")
        return 0

    grants = fetch_all_grants(secret)
    uid, resolved_handle = resolve_tiktok_uid(args.target, grants)
    if args.cmd == "grant":
        mask = parse_mask(args.badges)
        handle = args.handle.strip().lstrip("@") or resolved_handle
        push_grant(secret, uid, handle, mask, args.label, args.color)
        print(f"OK uid={uid} handle=@{handle or '-'} mask={mask} ({format_mask(mask)})")
        return 0

    if args.cmd == "revoke":
        push_grant(secret, uid, resolved_handle, 0, "", "")
        print(f"REVOKED uid={uid} handle=@{resolved_handle or '-'}")
        return 0

    return 1


if __name__ == "__main__":
    raise SystemExit(main())
