"""Reproducible pixel-art texture generator for SpeedForce.

Run from the repo root:  python tools/gen_textures.py [preview_path]

Generates:
  src/main/resources/assets/speedforce/textures/item/philosophers_stone.png
  src/main/resources/assets/speedforce/textures/item/philosophers_stone.png.mcmeta

Every pixel is placed by hand from a character map + palette (no shape
drawing, no anti-aliasing). All animation frames share the identical
silhouette; only a few "live" palette slots (inner glow, highlight) and a
travelling spark change from frame to frame.

If a preview path is given, a 4x upscaled frame 0 plus a contact sheet of
all frames (8x, on light and dark backgrounds) is written there.
"""
from __future__ import annotations

import json
import os
import random
import sys

from PIL import Image

SEED = 1121
random.seed(SEED)  # nothing is random right now; kept so future additions stay reproducible

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ITEM_DIR = os.path.join(ROOT, "src", "main", "resources", "assets", "speedforce", "textures", "item")

SIZE = 16

# --------------------------------------------------------------------------
# Philosopher's Stone
# --------------------------------------------------------------------------
# Static palette (RGBA). Light comes from the upper left.
STONE_PALETTE = {
    ".": (0, 0, 0, 0),           # transparent
    "O": (42, 50, 68, 255),      # outline, cold dark slate
    "1": (106, 120, 144, 255),   # deepest blue-grey (shadow facets)
    "2": (138, 152, 176, 255),   # dark blue-grey
    "3": (169, 182, 200, 255),   # cool mid grey
    "4": (203, 213, 226, 255),   # cool light grey
    "5": (233, 238, 245, 255),   # pearl white
    "6": (247, 250, 253, 255),   # near-white highlight
    "W": (255, 255, 255, 255),   # specular glint
}

# Live slots, indexed by pulse level 0..3:
#   h = highlight pixels that brighten with the pulse
#   a = outer ring of the inner glow (faint ice blue)
#   b = glowing core (ice blue -> white)
STONE_LIVE = {
    "h": [(232, 238, 247, 255), (240, 245, 252, 255), (248, 251, 255, 255), (255, 255, 255, 255)],
    "a": [(180, 198, 222, 255), (192, 211, 235, 255), (206, 224, 247, 255), (220, 236, 255, 255)],
    "b": [(208, 224, 246, 255), (222, 236, 253, 255), (236, 245, 255, 255), (250, 253, 255, 255)],
}

# 16x16 map. Gem occupies cols 2..13 (12 px) and rows 2..14 (13 px).
#   rows 2-5  crown: table in the middle, lit left facets, shadowed right
#   row  6    girdle
#   rows 7-14 pavilion converging on the culet; glowing core seen through it
STONE_MAP = [
    "................",  # 0
    "................",  # 1
    ".....OOOOOO.....",  # 2   flat top of the table
    "....O5Wh442O....",  # 3   lit crown facet | table + glint | shadow facet
    "...O56h44421O...",  # 4
    "..O4543332221O..",  # 5   lower crown facets
    "..O5665554432O..",  # 6   girdle: bright edge band
    "...O35aaaa31O...",  # 7   pavilion: lit facet | edge | glow kite | edge | shadow
    "...O35abba31O...",  # 8
    "....O35aa31O....",  # 9
    "....O242231O....",  # 10
    ".....O2431O.....",  # 11
    ".....O1321O.....",  # 12
    "......O21O......",  # 13
    ".......OO.......",  # 14  culet
    "................",  # 15
]

# Pulse level per frame (8 frames, 3 ticks each = 1.2 s loop).
STONE_PULSE = [0, 1, 2, 3, 3, 2, 1, 0]

SPARK_HEAD = (255, 255, 255, 255)
SPARK_TRAIL = (186, 218, 255, 255)
# frame -> list of (x, y, colour); the spark runs down the lit pavilion facet.
STONE_SPARK = {
    3: [(5, 7, SPARK_HEAD)],
    4: [(5, 8, SPARK_TRAIL), (6, 9, SPARK_HEAD)],
    5: [(6, 10, SPARK_TRAIL), (7, 11, SPARK_HEAD)],
    6: [(7, 11, SPARK_TRAIL)],
}


def check_map(rows: list[str], palette: dict, live: dict) -> None:
    assert len(rows) == SIZE, f"map has {len(rows)} rows"
    for y, row in enumerate(rows):
        assert len(row) == SIZE, f"row {y} has {len(row)} chars: {row!r}"
        for ch in row:
            assert ch in palette or ch in live, f"unknown char {ch!r} in row {y}"


def render_frame(rows, palette, live, level, overlay=()) -> Image.Image:
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            px[x, y] = live[ch][level] if ch in live else palette[ch]
    for x, y, col in overlay:
        assert rows[y][x] not in ".O", f"spark at ({x},{y}) is off the gem"
        px[x, y] = col
    return img


def build_stone() -> list[Image.Image]:
    check_map(STONE_MAP, STONE_PALETTE, STONE_LIVE)
    return [
        render_frame(STONE_MAP, STONE_PALETTE, STONE_LIVE, lvl, STONE_SPARK.get(i, ()))
        for i, lvl in enumerate(STONE_PULSE)
    ]


def strip(frames: list[Image.Image]) -> Image.Image:
    out = Image.new("RGBA", (SIZE, SIZE * len(frames)), (0, 0, 0, 0))
    for i, f in enumerate(frames):
        out.paste(f, (0, SIZE * i))
    return out


def preview(frames: list[Image.Image], path: str) -> None:
    """Frame 0 at 4x, then every frame at 8x on light and dark backgrounds."""
    big0 = frames[0].resize((SIZE * 4, SIZE * 4), Image.NEAREST)
    s = 8
    cell = SIZE * s
    pad = 8
    n = len(frames)
    w = max(pad + 64 + pad, pad + n * (cell + pad))
    h = pad + 64 + pad + 2 * (cell + pad)
    sheet = Image.new("RGBA", (w, h), (60, 60, 60, 255))
    sheet.paste(Image.new("RGBA", (64, 64), (139, 139, 139, 255)), (pad, pad))
    sheet.alpha_composite(big0, (pad, pad))
    for row, bg in enumerate([(198, 198, 198, 255), (32, 32, 40, 255)]):
        y = pad + 64 + pad + row * (cell + pad)
        for i, f in enumerate(frames):
            x = pad + i * (cell + pad)
            sheet.paste(Image.new("RGBA", (cell, cell), bg), (x, y))
            sheet.alpha_composite(f.resize((cell, cell), Image.NEAREST), (x, y))
    sheet.save(path)


def main() -> None:
    os.makedirs(ITEM_DIR, exist_ok=True)
    frames = build_stone()
    png = os.path.join(ITEM_DIR, "philosophers_stone.png")
    strip(frames).save(png)
    with open(png + ".mcmeta", "w", encoding="utf-8", newline="\n") as fh:
        json.dump({"animation": {"frametime": 3, "interpolate": False}}, fh, indent=2)
        fh.write("\n")
    print(f"wrote {png} ({len(frames)} frames)")
    if len(sys.argv) > 1:
        preview(frames, sys.argv[1])
        print(f"wrote preview {sys.argv[1]}")


if __name__ == "__main__":
    main()
