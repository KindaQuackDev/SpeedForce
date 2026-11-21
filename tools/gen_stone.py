"""Generate the 16x16 animated Philosopher's Stone texture: a coal-like lump of dark rock with glowing blue cracks.

Original pixel art (not traced from any game asset): a chunky, irregular rounded lump in the spirit of a coal item,
shaded in dark charcoal-blue tones lit from the upper-left, with a white-blue core and branching cracks that glow and
pulse over 8 frames. The silhouette is identical in every frame.

Usage: python tools/gen_stone.py [preview.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/speedforce/textures/item/philosophers_stone.png"
S = 16
PULSE = [0, 1, 2, 3, 3, 2, 1, 0]  # glow level per frame

SHAPE = [
    "................",
    "................",
    "......#####.....",
    "....#########...",
    "...###########..",
    "..############..",
    "..#############.",
    ".##############.",
    ".##############.",
    ".#############..",
    "..###########...",
    "..##########....",
    "...########.....",
    "....#####.......",
    "................",
    "................",
]

# Rock: dark charcoal with a cool blue cast (shadow -> highlight)
ROCK = [(20, 22, 34), (30, 34, 52), (42, 48, 70), (56, 64, 90), (76, 86, 116), (104, 116, 150)]
OUTLINE = (10, 11, 18)
OUTLINE_LIT = (40, 44, 64)
# Glow ramps indexed by pulse level 0..3
CORE = [(190, 222, 255), (215, 236, 255), (236, 246, 255), (255, 255, 255)]
HALO = [(70, 130, 230), (90, 152, 245), (116, 176, 255), (150, 200, 255)]
VEIN = [(36, 86, 190), (48, 104, 214), (62, 124, 236), (84, 150, 255)]
VEIN_TIP = [(30, 56, 120), (36, 70, 150), (44, 86, 180), (54, 104, 210)]

CORE_PX = [(7, 8), (8, 8), (8, 7)]
# Cracks from the core to the surface: (x, y, is_tip)
VEINS = [
    (9, 6, 0), (10, 5, 0), (11, 4, 1),          # up-right
    (6, 7, 0), (5, 6, 1),                        # up-left
    (6, 9, 0), (5, 10, 0), (4, 10, 1),           # down-left
    (9, 9, 0), (10, 9, 0), (11, 10, 1),          # down-right
    (8, 10, 0), (8, 11, 1),                      # down
]


def mask_at(x, y):
    return 0 <= x < S and 0 <= y < S and SHAPE[y][x] == "#"


def rock_tone(x, y):
    """Dome shading lit from the upper-left, plus a couple of hand-placed facet highlights/pits."""
    cx, cy, r = 7.8, 7.6, 7.2
    dx, dy = (x + 0.5 - cx) / r, (y + 0.5 - cy) / r
    nz = math.sqrt(max(0.05, 1 - dx * dx - dy * dy))
    lx, ly, lz = -0.6, -0.65, 0.47
    lam = (dx * lx + dy * ly + nz * lz) / math.sqrt(lx * lx + ly * ly + lz * lz)
    t = int(round((lam * 0.5 + 0.5) ** 1.3 * (len(ROCK) - 1)))
    facets = {(5, 4): 2, (6, 4): 1, (4, 5): 1, (9, 3): 1, (12, 6): -1, (11, 11): -1, (6, 12): -1, (3, 8): 1}
    return max(0, min(len(ROCK) - 1, t + facets.get((x, y), 0)))


def frame(level):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = img.load()
    for y in range(S):
        for x in range(S):
            if not mask_at(x, y):
                continue
            edge_shadow = not mask_at(x + 1, y) or not mask_at(x, y + 1)
            edge_lit = not mask_at(x - 1, y) or not mask_at(x, y - 1)
            if edge_shadow:
                px[x, y] = OUTLINE + (255,)
            elif edge_lit:
                px[x, y] = OUTLINE_LIT + (255,)
            else:
                px[x, y] = ROCK[rock_tone(x, y)] + (255,)
    # Light bleeding into the rock around the core (stronger at the peak of the pulse)
    for (x, y) in [(7, 7), (9, 8), (7, 9), (9, 7), (6, 8), (8, 9)]:
        if level >= 2:
            px[x, y] = HALO[level - 1] + (255,)
    for (x, y, tip) in VEINS:
        if mask_at(x, y) and px[x, y][:3] not in (OUTLINE,):
            px[x, y] = (VEIN_TIP if tip else VEIN)[level] + (255,)
    for (x, y) in CORE_PX:
        px[x, y] = CORE[level] + (255,)
    for (x, y) in [(8, 8)]:
        px[x, y] = (255, 255, 255, 255)
    return img


def preview(strip, path):
    bgs = [(139, 139, 139), (198, 198, 198), (34, 34, 44)]
    n = len(PULSE)
    sc, pad = 8, 6
    sheet = Image.new("RGBA", (pad + n * (S * sc + pad), pad + len(bgs) * (S * sc + pad)), (60, 60, 60, 255))
    for r, bg in enumerate(bgs):
        for i in range(n):
            t = Image.new("RGBA", (S * sc, S * sc), bg + (255,))
            t.alpha_composite(strip.crop((0, i * S, S, (i + 1) * S)).resize((S * sc, S * sc), Image.NEAREST))
            sheet.paste(t, (pad + i * (S * sc + pad), pad + r * (S * sc + pad)))
    sheet.save(path)


def main():
    strip = Image.new("RGBA", (S, S * len(PULSE)), (0, 0, 0, 0))
    for i, level in enumerate(PULSE):
        strip.paste(frame(level), (0, i * S))
    strip.save(OUT)
    print("wrote", OUT, strip.size)
    if len(sys.argv) > 1:
        preview(strip, sys.argv[1])


if __name__ == "__main__":
    main()
