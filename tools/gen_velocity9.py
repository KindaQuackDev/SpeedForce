"""Generate the 16x16 Velocity 9 texture: an upright corked glass vial of vivid red serum (original pixel art).

Usage: python tools/gen_velocity9.py [preview.png]
"""
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/speedforce/textures/item/velocity_9.png"

# O outline, K cork (k dark, c light), W glass rim highlight, g glass, G glass lit, w glass glint,
# R serum mid, r serum dark, L serum light, P serum highlight, M meniscus, b bubble
MAP = [
    "................",
    "......OOOO......",
    ".....OcKKkO.....",
    ".....OcKkkO.....",
    "....OWwgggGO....",
    ".....OwgggO.....",
    ".....OwgggO.....",
    "....OwMMMMgO....",
    "...OwPLRRRrO....",
    "...OwLRRbRrrO...",
    "...OPLRRRRrrO...",
    "...OwLRRRbRrO...",
    "...OgLLRRRrrO...",
    "....OgLRRRrO....",
    ".....OOOOOO.....",
    "................",
]

PAL = {
    "O": (40, 12, 20),
    "K": (150, 104, 62), "k": (110, 72, 40), "c": (188, 142, 92),
    "W": (236, 244, 250), "g": (178, 196, 212), "G": (214, 228, 240), "w": (250, 252, 255),
    "R": (222, 20, 46), "r": (150, 6, 28), "L": (255, 78, 96), "P": (255, 170, 182),
    "M": (255, 120, 136), "b": (255, 196, 204),
}


def render():
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    px = img.load()
    for y, row in enumerate(MAP):
        assert len(row) == 16, (y, row)
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = PAL[ch] + (255,)
    return img


def preview(img, path):
    bgs = [(139, 139, 139), (198, 198, 198), (34, 34, 44)]
    scales, pad = [1, 2, 4, 8], 6
    sheet = Image.new("RGBA", (pad + sum(16 * s + pad for s in scales), pad + len(bgs) * (128 + pad)), (60, 60, 60, 255))
    for r, bg in enumerate(bgs):
        x = pad
        for s in scales:
            t = Image.new("RGBA", (16 * s, 16 * s), bg + (255,))
            t.alpha_composite(img.resize((16 * s, 16 * s), Image.NEAREST))
            sheet.paste(t, (x, pad + r * (128 + pad)))
            x += 16 * s + pad
    sheet.save(path)


def main():
    img = render()
    img.save(OUT)
    print("wrote", OUT, img.size)
    if len(sys.argv) > 1:
        preview(img, sys.argv[1])


if __name__ == "__main__":
    main()
