# Copyright (c) 2026 @dlz10.xyz (HerTok). All Rights Reserved.

"""HerTok v3.0.0 launcher icon asset synchronizer (preserves approved Classic Violet master icon)."""

from __future__ import annotations

from pathlib import Path
from PIL import Image

OUT_DIR = Path(__file__).resolve().parent
BG_VIOLET = (0x37, 0x17, 0x58, 255)


def main() -> None:
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    master = OUT_DIR / "hertok_master_1024.png"
    fallback = OUT_DIR / "hertok_icons" / "classic.png"
    src = master if master.is_file() else (fallback if fallback.is_file() else None)
    if src is not None:
        img = Image.open(src).convert("RGBA")
        img.resize((512, 512), Image.Resampling.LANCZOS).save(OUT_DIR / "hertok_512.png", optimize=True)
        img.resize((432, 432), Image.Resampling.LANCZOS).save(OUT_DIR / "hertok_fg.png", optimize=True)
        Image.new("RGBA", (432, 432), BG_VIOLET).save(OUT_DIR / "hertok_bg.png", optimize=True)
        print("Synchronized approved HerTok v3.0.0 icon assets from", src)
    else:
        print("Master icon already present in", OUT_DIR)


if __name__ == "__main__":
    main()
