"""Reproducible pixel-art texture generator for SpeedForce.

Run from the repo root:  python tools/gen_textures.py [preview_path]

Generates:
  src/main/resources/assets/speedforce/textures/item/philosophers_stone.png
  src/main/resources/assets/speedforce/textures/item/philosophers_stone.png.mcmeta

Every pixel is placed by hand from a character map + palette (no shape
drawing, no anti-aliasing). All animation frames share the identical
silhouette; only a few "live" palette slots (heart, halo, fissures) and a
drifting mote of light change from frame to frame.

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
# Philosopher's Stone: a rough, uncut lump of pale moonstone-like rock with a
# heart of white light inside it. Light leaks out through thin, jagged
# fissures that run from the heart towards the surface. Light falls from the
# upper left: lit top face, pale left face, mid-tone front, shadowed right and
# underside.
#
# Two hand-drawn layers: STONE_ROCK (silhouette + stone shading) and
# STONE_LIGHT (heart, halo and fissures, drawn over the rock).
# --------------------------------------------------------------------------
STONE_PALETTE = {
    ".": (0, 0, 0, 0),           # transparent
    "O": (44, 50, 68, 255),      # outline, cold dark slate
    "1": (88, 100, 124, 255),    # deep slate shadow
    "2": (118, 130, 154, 255),   # blue-grey shadow
    "3": (150, 162, 182, 255),   # cool mid stone
    "4": (182, 192, 208, 255),   # pale stone
    "5": (212, 220, 230, 255),   # lit stone
    "6": (234, 239, 245, 255),   # sunlit ridge highlight
    "W": (255, 255, 255, 255),   # the white heart, always pure white
}

# Live slots, indexed by pulse level 0..3 (dim -> bright):
#   X = inner glow that turns fully white at the peak (the heart "grows")
#   g = halo around the heart (ice blue -> near white)
#   k = faint ice-blue light bleeding into the surrounding stone
#   c = fissure close to the heart
#   d = fissure tip near the surface (dimmest; catches up at the peak)
STONE_LIVE = {
    "X": [(200, 224, 255, 255), (220, 236, 255, 255), (240, 248, 255, 255), (255, 255, 255, 255)],
    "g": [(166, 194, 234, 255), (182, 208, 244, 255), (200, 222, 252, 255), (218, 234, 255, 255)],
    "k": [(138, 160, 194, 255), (148, 171, 208, 255), (160, 184, 222, 255), (172, 196, 234, 255)],
    "c": [(176, 204, 240, 255), (196, 220, 250, 255), (220, 236, 255, 255), (240, 248, 255, 255)],
    "d": [(146, 170, 208, 255), (162, 188, 226, 255), (186, 210, 244, 255), (210, 230, 255, 255)],
}

# Rock spans cols 2..14 (13 px) and rows 2..13 (12 px): a broad lump on the
# upper left, a smaller broken-off crag on the upper right with a crevice
# between them, a chipped left flank and a slanted, flat-ish underside.
STONE_ROCK = [
    "................",  # 0
    "................",  # 1
    "....OOOOO.......",  # 2   main lump
    "...O56654O.OOO..",  # 3   crevice | crag
    "...O655443O54O..",  # 4
    "..O4554443243O..",  # 5
    "..O44334333322O.",  # 6   facet seam across the front
    "..O43433333321O.",  # 7
    "...O4333332321O.",  # 8   chip on the left flank
    "..O34333222221O.",  # 9
    "..O3322223211O..",  # 10  small ledge in the shadow
    "...O222121111O..",  # 11
    "....O121111OO...",  # 12
    ".....OOOOOO.....",  # 13  underside
    "................",  # 14
    "................",  # 15
]

STONE_LIGHT = [
    "................",  # 0
    "................",  # 1
    "................",  # 2
    "................",  # 3
    "................",  # 4
    ".....d....d.....",  # 5   hairline into the lit top; fissure up to the crevice
    "......d..c......",  # 6
    ".......XWk......",  # 7   heart
    "......gWWgc.....",  # 8
    "......cgX..d....",  # 9   fissures down-left and right
    ".....c......d...",  # 10
    "....d...........",  # 11
    "................",  # 12
    "................",  # 13
    "................",  # 14
    "................",  # 15
]

# Pulse level per frame (8 frames, 3 ticks each = 1.2 s loop).
STONE_PULSE = [0, 1, 2, 3, 3, 2, 1, 0]

MOTE = (255, 255, 255, 255)
MOTE_DIM = (214, 232, 255, 255)
# frame -> list of (x, y, colour): around the peak a mote of light drifts out
# along the lower-left fissure, and the crevice fissure flickers once.
STONE_MOTES = {
    2: [(6, 9, MOTE_DIM)],
    3: [(5, 10, MOTE), (10, 5, MOTE_DIM)],
    4: [(4, 11, MOTE), (10, 5, MOTE)],
    5: [(4, 11, MOTE_DIM)],
}

STONE_CORE = [(8, 7), (7, 8), (8, 8)]


def merge_layers(rock: list[str], light: list[str]) -> list[str]:
    assert len(rock) == SIZE and len(light) == SIZE, "layers must have 16 rows"
    rows = []
    for y, (r, l) in enumerate(zip(rock, light)):
        assert len(r) == SIZE and len(l) == SIZE, f"row {y} is not 16 wide"
        out = []
        for x, (a, b) in enumerate(zip(r, l)):
            if b != ".":
                assert a not in ".O", f"light at ({x},{y}) is not inside the rock"
                out.append(b)
            else:
                out.append(a)
        rows.append("".join(out))
    return rows


STONE_MAP = merge_layers(STONE_ROCK, STONE_LIGHT)


def check_map(rows: list[str], palette: dict, live: dict) -> None:
    assert len(rows) == SIZE, f"map has {len(rows)} rows"
    for y, row in enumerate(rows):
        assert len(row) == SIZE, f"row {y} has {len(row)} chars: {row!r}"
        for ch in row:
            assert ch in palette or ch in live, f"unknown char {ch!r} in row {y}"
    solid = {(x, y) for y, row in enumerate(rows) for x, ch in enumerate(row) if ch != "."}
    xs = [x for x, _ in solid]
    ys = [y for _, y in solid]
    # 1 px clear margin, silhouette 12-13 px in each direction
    assert min(xs) >= 1 and max(xs) <= SIZE - 2 and min(ys) >= 1 and max(ys) <= SIZE - 2, "no margin"
    for span in (max(xs) - min(xs) + 1, max(ys) - min(ys) + 1):
        assert 12 <= span <= 13, f"silhouette span {span}"
    # closed outline: every solid pixel touching transparency (4-neighbour) is O,
    # and every O touches transparency (no stray interior outline pixels)
    for x, y in solid:
        edge = any((x + dx, y + dy) not in solid for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))
        ch = rows[y][x]
        assert edge == (ch == "O"), f"outline wrong at ({x},{y}) {ch!r}"
    for x, y in STONE_CORE:
        assert rows[y][x] == "W", f"core pixel ({x},{y}) is not W"


def render_frame(rows, palette, live, level, overlay=()) -> Image.Image:
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            px[x, y] = live[ch][level] if ch in live else palette[ch]
    for x, y, col in overlay:
        assert rows[y][x] in live, f"mote at ({x},{y}) is not on a glowing pixel"
        px[x, y] = col
    return img


def build_stone() -> list[Image.Image]:
    check_map(STONE_MAP, STONE_PALETTE, STONE_LIVE)
    frames = [
        render_frame(STONE_MAP, STONE_PALETTE, STONE_LIVE, lvl, STONE_MOTES.get(i, ()))
        for i, lvl in enumerate(STONE_PULSE)
    ]
    mask = frames[0].getchannel("A").tobytes()
    for f in frames:
        assert f.getchannel("A").tobytes() == mask, "frames must share one silhouette"
        assert all(f.getpixel(p) == (255, 255, 255, 255) for p in STONE_CORE), "core must be #FFFFFF"
    return frames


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
