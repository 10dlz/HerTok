# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.

"""PC Admin CLI & interactive manager for HerTok live badges & promo codes."""

from __future__ import annotations

import argparse
import base64
import json
import pathlib
import re
import secrets
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec

SECRET_FILE = pathlib.Path(__file__).with_name("badge_admin_secret.json")
CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

# 32 unique HerTok badges (64-bit integer masks kept <= 2^52 for JSON compatibility)
BADGE_CATALOG = (
    (1 << 0, "owner", "Создатель"),
    (1 << 1, "verified", "Верификация"),
    (1 << 2, "hertok", "HerTok"),
    (1 << 3, "friend", "Друг"),
    (1 << 4, "vip", "VIP"),
    (1 << 5, "supporter", "Саппортер"),
    (1 << 6, "dev", "Разработчик"),
    (1 << 7, "designer", "Дизайнер"),
    (1 << 8, "og", "OG / Первопроходец"),
    (1 << 9, "beta", "Бета-тестер"),
    (1 << 10, "donor_gold", "Меценат"),
    (1 << 11, "fire", "Огонёк"),
    (1 << 12, "music", "Меломан"),
    (1 << 13, "kitty", "Китик"),
    (1 << 14, "moon", "Ночной"),
    (1 << 15, "spark", "Искра"),
    (1 << 16, "rocket", "Ракета"),
    (1 << 17, "bug_hunter", "Охотник за багами"),
    (1 << 18, "moderator", "Модератор"),
    (1 << 19, "hermax", "HerMax"),
    (1 << 20, "lightning", "Молния"),
    (1 << 21, "ghost", "Призрак"),
    (1 << 22, "infinity", "Вечность"),
    (1 << 23, "angel", "Ангел"),
    (1 << 24, "devil", "Демон"),
    (1 << 25, "cherry", "Вишня"),
    (1 << 26, "cyber", "Кибер"),
    (1 << 27, "creator_media", "Автор контента"),
    (1 << 28, "legend", "Легенда"),
    (1 << 29, "snowflake", "Снежинка"),
    (1 << 30, "clover", "Удача"),
    (1 << 31, "cosmic", "Космос"),
)

NAME_TO_MASK = {
    "owner": 1 << 0, "creator": 1 << 0, "crown": 1 << 0,
    "verified": 1 << 1, "check": 1 << 1,
    "hertok": 1 << 2, "h": 1 << 2,
    "friend": 1 << 3, "star": 1 << 3,
    "vip": 1 << 4, "gem": 1 << 4,
    "supporter": 1 << 5, "support": 1 << 5, "donator": 1 << 5, "donate": 1 << 5, "donor": 1 << 5, "heart": 1 << 5,
    "dev": 1 << 6, "developer": 1 << 6, "coder": 1 << 6,
    "designer": 1 << 7, "design": 1 << 7, "art": 1 << 7,
    "og": 1 << 8, "old": 1 << 8,
    "beta": 1 << 9, "tester": 1 << 9,
    "donor_gold": 1 << 10, "gold": 1 << 10, "patron": 1 << 10,
    "fire": 1 << 11, "streak": 1 << 11, "flame": 1 << 11,
    "music": 1 << 12, "dj": 1 << 12, "note": 1 << 12,
    "kitty": 1 << 13, "cat": 1 << 13, "neko": 1 << 13,
    "moon": 1 << 14, "night": 1 << 14,
    "spark": 1 << 15, "sparkle": 1 << 15,
    "rocket": 1 << 16, "boost": 1 << 16,
    "bug_hunter": 1 << 17, "bug": 1 << 17,
    "moderator": 1 << 18, "mod": 1 << 18, "shield": 1 << 18,
    "hermax": 1 << 19, "hergram": 1 << 19,
    "lightning": 1 << 20, "bolt": 1 << 20, "flash": 1 << 20,
    "ghost": 1 << 21, "phantom": 1 << 21,
    "infinity": 1 << 22, "inf": 1 << 22,
    "angel": 1 << 23, "halo": 1 << 23,
    "devil": 1 << 24, "demon": 1 << 24,
    "cherry": 1 << 25, "sakura": 1 << 25,
    "cyber": 1 << 26, "chip": 1 << 26,
    "creator_media": 1 << 27, "media": 1 << 27, "video": 1 << 27,
    "legend": 1 << 28, "trophy": 1 << 28,
    "snowflake": 1 << 29, "snow": 1 << 29, "ice": 1 << 29,
    "clover": 1 << 30, "luck": 1 << 30,
    "cosmic": 1 << 31, "space": 1 << 31, "saturn": 1 << 31,
}

# For legacy usage where numeric bit was typed directly: #idx selects badge index 1..32
IDX_TO_MASK = {i + 1: bit for i, (bit, _code, _title) in enumerate(BADGE_CATALOG)}
MASK_SUPPORTER = 1 << 5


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


def http_json(url: str, method: str = "GET", body: dict | None = None) -> dict | list:
    data = None if body is None else json.dumps(body, ensure_ascii=False).encode("utf-8")
    req = urllib.request.Request(
        url,
        data=data,
        method=method,
        headers={
            "Content-Type": "application/json; charset=utf-8",
            "User-Agent": "HerTokAdminPC/2.1",
        },
    )
    with urllib.request.urlopen(req, timeout=14) as resp:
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
    if s == "all":
        all_m = 0
        for bit, _, _ in BADGE_CATALOG:
            all_m |= bit
        return all_m
    if s.isdigit():
        return int(s)
    mask = 0
    for part in re.split(r"[,+|\s]+", s):
        part = part.strip()
        if not part:
            continue
        if part.startswith("#") and part[1:].isdigit():
            idx = int(part[1:])
            if idx in IDX_TO_MASK:
                mask |= IDX_TO_MASK[idx]
            else:
                raise ValueError(f"Номер значка вне диапазона 1..32: {part}")
        elif part.isdigit():
            mask |= int(part)
        elif part in NAME_TO_MASK:
            mask |= NAME_TO_MASK[part]
        else:
            raise ValueError(f"Неизвестный значок: {part}")
    return mask


def format_mask(mask: int) -> str:
    names = [f"{title}({code})" for bit, code, title in BADGE_CATALOG if mask & bit]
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
    res = http_json(url, method="PUT", body=payload)
    return res if isinstance(res, dict) else {}


def fetch_all_grants(secret: dict) -> dict:
    rtdb = secret["firebase_rtdb"].rstrip("/")
    res = http_json(f"{rtdb}/grants.json")
    return res if isinstance(res, dict) else {}


def print_catalog() -> None:
    print("Доступные значки (32 шт. — можно вводить коды, #номер или сумму чисел):")
    for idx in range(0, len(BADGE_CATALOG), 2):
        left = BADGE_CATALOG[idx]
        l_str = f"  #{idx+1:2d} [{left[1]:13s}] {left[2]:20s}"
        if idx + 1 < len(BADGE_CATALOG):
            right = BADGE_CATALOG[idx + 1]
            r_str = f"#{idx+2:2d} [{right[1]:13s}] {right[2]}"
        else:
            r_str = ""
        print(f"{l_str} | {r_str}")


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
        print(f"  UID={uid:20s} {tag:18s} [{status}] m={mask} ({format_mask(mask)}){extra}")


def canonical_voucher_payload(cid: str, mask: int, max_uses: int, ts: int, label: str, color: str) -> bytes:
    lb = (label or "").strip().replace("|", " ")
    cl = (color or "").strip().replace("|", "")
    msg = f"HTKV1|{cid}|{mask}|{max_uses}|{ts}|{lb}|{cl}"
    return msg.encode("utf-8")


def sign_voucher(priv_b64: str, cid: str, mask: int, max_uses: int, ts: int, label: str, color: str) -> str:
    priv = serialization.load_der_private_key(base64.b64decode(priv_b64), password=None)
    sig = priv.sign(canonical_voucher_payload(cid, mask, max_uses, ts, label, color), ec.ECDSA(hashes.SHA256()))
    return b64u_encode(sig)


def generate_complex_code(prefix: str = "SUPP", rand_len: int = 12) -> str:
    clean_prefix = re.sub(r"[^A-Z0-9]", "", prefix.upper()) or "HTK"
    body = "".join(secrets.choice(CODE_ALPHABET) for _ in range(rand_len))
    return f"{clean_prefix}_{body}"


def create_voucher_code(
    secret: dict,
    mask: int,
    max_uses: int = 1,
    prefix: str = "SUPP",
    label: str = "",
    color: str = "",
    custom_code: str = "",
) -> dict:
    if mask <= 0:
        raise ValueError("Маска значков должна быть > 0")
    if max_uses < 1 or max_uses > 500:
        raise ValueError("Число активаций должно быть от 1 до 500")

    code = custom_code.strip().upper() if custom_code.strip() else generate_complex_code(prefix)
    if not re.fullmatch(r"[A-Z0-9_-]{6,48}", code):
        raise ValueError("Код должен содержать 6..48 символов A-Z, 0-9, _ или -")

    cid = "v_" + "".join(secrets.choice(CODE_ALPHABET.lower()) for _ in range(14))
    ts = int(time.time())
    lb = (label or "").strip().replace("|", " ")
    cl = (color or "").strip().replace("|", "")
    sig = sign_voucher(secret["private_key_pkcs8_b64"], cid, mask, max_uses, ts, lb, cl)
    slots = {str(i): "".join(secrets.choice(CODE_ALPHABET) for _ in range(10)) for i in range(max_uses)}

    rtdb = secret["firebase_rtdb"].rstrip("/")
    ak = secret["ak"]

    vmeta = {"m": mask, "max": max_uses, "t": ts, "sig": sig, "ak": ak, "code_tag": code[:6] + "***"}
    if lb:
        vmeta["lb"] = lb
    if cl:
        vmeta["cl"] = cl
    http_json(f"{rtdb}/vmeta/{urllib.parse.quote(cid)}.json", method="PUT", body=vmeta)
    http_json(f"{rtdb}/vgates/{urllib.parse.quote(cid)}.json", method="PUT", body={"s": slots, "ak": ak})

    code_doc = {
        "cid": cid,
        "m": mask,
        "max": max_uses,
        "t": ts,
        "sig": sig,
        "s": slots,
        "ak": ak,
    }
    if lb:
        code_doc["lb"] = lb
    if cl:
        code_doc["cl"] = cl
    http_json(f"{rtdb}/codes/{urllib.parse.quote(code)}.json", method="PUT", body=code_doc)

    return {
        "code": code,
        "cid": cid,
        "mask": mask,
        "max_uses": max_uses,
        "app_link": f"hertok://redeem?code={code}",
        "web_link": f"https://herstore.pages.dev/hertok?code={code}",
    }


def _iter_slots(raw_slots) -> list[dict]:
    if isinstance(raw_slots, dict):
        return [v for v in raw_slots.values() if isinstance(v, dict)]
    if isinstance(raw_slots, list):
        return [v for v in raw_slots if isinstance(v, dict)]
    return []


def cmd_codes(secret: dict) -> None:
    rtdb = secret["firebase_rtdb"].rstrip("/")
    vmeta = http_json(f"{rtdb}/vmeta.json")
    vclaims = http_json(f"{rtdb}/vclaims.json")
    if not isinstance(vmeta, dict) or not vmeta:
        print("Созданных кодов / ссылок пока нет.")
        return
    print(f"Всего выпущенных кодов/ссылок: {len(vmeta)}")
    for cid, meta in sorted(vmeta.items()):
        if not isinstance(meta, dict):
            continue
        claims_raw = vclaims.get(cid, {}).get("s") if isinstance(vclaims, dict) else None
        claimed = _iter_slots(claims_raw)
        mx = int(meta.get("max", 1))
        mask = int(meta.get("m", 0))
        tag = meta.get("code_tag", "")
        who = ", ".join(
            ("@" + str(c.get("h")) if c.get("h") else str(c.get("u", "?")))
            for c in claimed[:5]
        )
        suffix = f" -> [{who}]" if who else ""
        print(f"  [{cid}] {tag:10s} | использовано {len(claimed)}/{mx} | {format_mask(mask)}{suffix}")


def interactive_loop(secret: dict) -> None:
    print("=== HerTok Badge & Promo Admin (PC Only) ===")
    print("Облако:", secret["firebase_rtdb"])
    while True:
        print("\n[1] Выдать/обновить значки напрямую по @username или UID")
        print("[2] Снять все значки у пользователя")
        print("[3] Список выданных значков")
        print("[4] Узнать UID по @username")
        print("[5] Сгенерировать сложный код и ссылку (на N активаций)")
        print("[6] Статус созданных кодов / ссылок")
        print("[0] Выход")
        choice = input("Выбор> ").strip()
        if choice == "0":
            break
        try:
            if choice == "5":
                print_catalog()
                mask_in = input("Значки (Enter = supporter [Саппортер], или напр. supporter,vip,#14): ").strip() or "supporter"
                mask = parse_mask(mask_in)
                uses_str = input("На сколько активаций? (1..500, Enter = 1): ").strip() or "1"
                uses = int(uses_str)
                prefix = input("Префикс кода (Enter = SUPP, напр. ABCD): ").strip() or "SUPP"
                custom = input("Свой точный код (или Enter для авто-генерации сложного кода): ").strip()
                lb = input("Откуда/повод (подпись в карточке значка, напр. Донат · Boosty): ").strip()
                cl = input("Цвет HEX (Enter чтобы использовать родные цвета значков): ").strip()
                res = create_voucher_code(secret, mask, uses, prefix, lb, cl, custom)
                print("\n[КОД И ССЫЛКА СОЗДАНЫ]")
                print("  Код активации :", res["code"])
                print("  Прямая ссылка :", res["app_link"])
                print("  Веб-ссылка    :", res["web_link"])
                print("  Активаций     :", res["max_uses"])
                print("  Значки        :", format_mask(res["mask"]))
            elif choice == "6":
                cmd_codes(secret)
            elif choice == "1":
                target = input("Введи @username или числовой UID: ").strip()
                grants = fetch_all_grants(secret)
                uid, handle = resolve_tiktok_uid(target, grants)
                print(f"Найден UID: {uid}" + (f" (@{handle})" if handle else ""))
                print_catalog()
                mask_in = input("Введи имена (напр. owner,verified,kitty), #номера (#1,#6) или all: ").strip()
                mask = parse_mask(mask_in)
                lb = input("Подпись откуда значок (Enter чтобы пропустить): ").strip()
                cl = input("Цвет HEX (Enter чтобы оставить родной цвет каждого значка): ").strip()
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
    parser = argparse.ArgumentParser(description="HerTok PC Badge & Promo Admin")
    sub = parser.add_subparsers(dest="cmd")

    g = sub.add_parser("grant", help="Grant or update badges for @user or uid")
    g.add_argument("target", help="@username or numeric TikTok UID")
    g.add_argument("badges", help="Names (e.g. supporter,vip), #index (#1,#6), 'all', or mask")
    g.add_argument("--label", default="", help="Optional badge origin caption")
    g.add_argument("--color", default="", help="Optional hex tint (e.g. #A78BFA)")
    g.add_argument("--handle", default="", help="Optional explicit handle tag to save")

    r = sub.add_parser("revoke", help="Revoke all badges for @user or uid")
    r.add_argument("target", help="@username or numeric TikTok UID")

    sub.add_parser("list", help="List all cloud badge grants")

    lkp = sub.add_parser("lookup", help="Resolve @username -> numeric TikTok UID")
    lkp.add_argument("target", help="@username")

    gc = sub.add_parser("gen-code", help="Generate complex redeemable badge code & link")
    gc.add_argument("--badges", default="supporter", help="Badge names/mask (default: supporter)")
    gc.add_argument("--uses", type=int, default=1, help="Max activations 1..500 (default: 1)")
    gc.add_argument("--prefix", default="SUPP", help="Code prefix (default: SUPP)")
    gc.add_argument("--code", default="", help="Optional exact custom code (e.g. ABCD_123FHG456)")
    gc.add_argument("--label", default="", help="Optional badge origin caption")
    gc.add_argument("--color", default="", help="Optional hex color")

    sub.add_parser("codes", help="Show issued voucher codes and activation counts")

    args = parser.parse_args(argv)
    secret = load_secret()

    if not args.cmd:
        interactive_loop(secret)
        return 0

    if args.cmd == "gen-code":
        mask = parse_mask(args.badges)
        res = create_voucher_code(secret, mask, args.uses, args.prefix, args.label, args.color, args.code)
        print(f"CODE={res['code']}")
        print(f"APP_LINK={res['app_link']}")
        print(f"WEB_LINK={res['web_link']}")
        print(f"USES=0/{res['max_uses']} BADGES={format_mask(res['mask'])}")
        return 0

    if args.cmd == "codes":
        cmd_codes(secret)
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
