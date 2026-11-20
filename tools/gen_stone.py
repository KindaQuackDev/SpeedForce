"""Generate the 32x32 animated Philosopher's Stone texture: a rough, uncut stone with a heart of white light.

Pipeline (deterministic):
  1. a hand-shaped lopsided silhouette (polygon) rasterised without anti-aliasing;
  2. a height map (distance to the edge, plus a few hand-placed lumps and a ledge) lit from the upper-left and
     quantised into 8 hue-shifted rock tones;
  3. a 1px selective outline (dark on the shadow side, lighter on lit edges);
  4. the glowing core, its stepped halo and light bleeding into the stone, and lit fissures branching to the edge;
  5. 8 frames in which the core, halo and fissures pulse (silhouette identical in every frame).

Usage: python tools/gen_stone.py [preview.png]
"""
import math
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import binary_closing, binary_opening, distance_transform_edt, gaussian_filter

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/speedforce/textures/item/philosophers_stone.png"
S = 32
FRAMES = 8
PULSE = [0.0, 0.35, 0.7, 1.0, 1.0, 0.7, 0.35, 0.0]

# Lopsided rock silhouette (clockwise), roughly 27x25 px with a chipped left flank and a lower right crag.
OUTLINE_POLY = [(7, 7), (9, 5), (12, 3), (15, 4), (18, 3), (21, 4), (23, 6), (26, 5), (28, 7), (29, 10), (28, 13),
                (29, 16), (27, 19), (28, 22), (26, 25), (23, 27), (19, 28), (16, 29), (12, 28), (9, 27), (6, 25),
                (5, 22), (3, 20), (4, 17), (3, 14), (4, 11), (5, 9)]

# Rock tones from deepest shadow to highlight (cool, hue-shifted: shadows lean blue-violet, lights lean warm white).
ROCK = [(52, 56, 84), (70, 78, 108), (92, 102, 132), (118, 128, 156), (146, 156, 180), (176, 186, 204),
        (206, 214, 228), (232, 238, 246)]
OUTLINE_DARK = (30, 32, 52)
OUTLINE_LIT = (88, 96, 124)
CORE = (255, 255, 255)
HALO = [(236, 246, 255), (204, 228, 255), (168, 204, 250)]
FISSURE = [(150, 190, 245), (196, 224, 255), (240, 248, 255)]

CORE_C = (15.5, 16.5)


def silhouette():
    m = Image.new("1", (S, S), 0)
    ImageDraw.Draw(m).polygon(OUTLINE_POLY, fill=1)
    mask = np.array(m, dtype=bool)
    # Clean pixel-art edges: drop 1px spurs left by polygon corners, fill 1px notches.
    cross = np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]], dtype=bool)
    mask = binary_opening(mask, structure=cross)
    mask = binary_closing(mask, structure=cross)
    # Remove remaining 1px bumps: any pixel with at most one orthogonal neighbour, until none are left.
    while True:
        p = np.pad(mask, 1)
        n = p[:-2, 1:-1].astype(int) + p[2:, 1:-1] + p[1:-1, :-2] + p[1:-1, 2:]
        spurs = mask & (n <= 1)
        if not spurs.any():
            break
        mask &= ~spurs
    return mask


def height_map(mask):
    d = distance_transform_edt(mask)
    h = np.sqrt(np.minimum(d, 7.0) / 7.0)  # rounded dome that flattens on top
    yy, xx = np.mgrid[0:S, 0:S]
    # Lumps and a ledge so the surface reads as rough rock, not a smooth pebble.
    for cx, cy, r, a in [(11, 10, 5, 0.25), (21, 9, 4, 0.18), (23, 20, 5, 0.22), (9, 21, 4, 0.15)]:
        h += a * np.exp(-((xx - cx) ** 2 + (yy - cy) ** 2) / (2 * r * r))
    # A few shallow pits/chips break up the surface.
    for cx, cy, r, a in [(19, 13, 1.6, 0.22), (8, 15, 1.4, 0.2), (21, 24, 1.5, 0.2), (13, 25, 1.3, 0.18)]:
        h -= a * np.exp(-((xx - cx) ** 2 + (yy - cy) ** 2) / (2 * r * r))
    h = gaussian_filter(h, 0.6)
    return np.where(mask, h, 0.0)


def shade(mask, h):
    gy, gx = np.gradient(h)
    nx, ny, nz = -gx * 6, -gy * 6, np.ones_like(h)
    n = np.sqrt(nx ** 2 + ny ** 2 + nz ** 2)
    lx, ly, lz = -0.55, -0.65, 0.55
    ll = math.sqrt(lx * lx + ly * ly + lz * lz)
    lam = (nx * lx + ny * ly + nz * lz) / (n * ll)
    # Mostly mid/dark stone so the glowing heart carries the image; highlights only on the most lit ridges.
    lam = np.clip(lam * 0.95 + h * 0.12 - 0.22, 0, 1) ** 1.15
    idx = np.clip((lam * (len(ROCK) - 0.01)).astype(int), 0, len(ROCK) - 1)
    return np.where(mask, idx, -1)


def fissure_paths():
    """Hand-placed jagged cracks from the core towards the surface (pixel coordinates)."""
    # Irregular, kinked paths (not straight spokes) so they read as cracks through rock.
    return [
        [(17, 15), (18, 14), (18, 12), (20, 11), (21, 9), (23, 8), (24, 6)],          # up-right, to the crag gap
        [(14, 15), (13, 14), (12, 14), (11, 12), (9, 11)],                            # up-left, short
        [(14, 18), (13, 19), (13, 21), (11, 22), (10, 24), (8, 25)],                  # down-left, long
        [(18, 17), (20, 17), (21, 19), (23, 19), (25, 21)],                           # right
        [(16, 19), (17, 21), (16, 23), (17, 25)],                                     # down, short
    ]


def line(p, q):
    (x0, y0), (x1, y1) = p, q
    pts = []
    dx, dy = abs(x1 - x0), -abs(y1 - y0)
    sx, sy = (1 if x0 < x1 else -1), (1 if y0 < y1 else -1)
    err = dx + dy
    while True:
        pts.append((x0, y0))
        if x0 == x1 and y0 == y1:
            break
        e2 = 2 * err
        if e2 >= dy:
            err += dy
            x0 += sx
        if e2 <= dx:
            err += dx
            y0 += sy
    return pts


def render_frame(mask, tones, k):
    img = np.zeros((S, S, 4), dtype=np.uint8)
    yy, xx = np.mgrid[0:S, 0:S]
    dist = np.sqrt((xx + 0.5 - CORE_C[0]) ** 2 + (yy + 0.5 - CORE_C[1]) ** 2)

    # Rock, with light bleeding into nearby stone (translucent moonstone feel).
    for y in range(S):
        for x in range(S):
            if not mask[y, x]:
                continue
            t = tones[y, x]
            bleed = max(0.0, 1.0 - dist[y, x] / (5.5 + 1.2 * k))
            t = min(len(ROCK) - 1, t + int(round(bleed * (2.5 + k))))
            img[y, x] = (*ROCK[t], 255)

    # Fissures: lit cracks, brightest near the core, with a dark lip on their shadow side for depth.
    for path in fissure_paths():
        pts = []
        for a, b in zip(path, path[1:]):
            pts += line(a, b)[:-1]
        pts.append(path[-1])
        n = len(pts)
        for i, (x, y) in enumerate(pts):
            if not mask[y, x]:
                continue
            f = 1 - i / n
            level = 2 if f > 0.66 else (1 if f > 0.33 else 0)
            level = min(2, level + (1 if k > 0.6 and f > 0.2 else 0))
            img[y, x] = (*FISSURE[level], 255)
            sx, sy = x + 1, y + 1  # shadow lip below-right of the crack
            if 0 <= sx < S and 0 <= sy < S and mask[sy, sx] and tuple(img[sy, sx][:3]) in ROCK:
                ti = ROCK.index(tuple(img[sy, sx][:3]))
                img[sy, sx] = (*ROCK[max(0, ti - 2)], 255)

    # Core and stepped halo.
    r0, r1, r2, r3 = 1.2 + 0.4 * k, 2.2 + 0.6 * k, 3.2 + 0.8 * k, 4.3 + 1.0 * k
    for y in range(S):
        for x in range(S):
            if not mask[y, x]:
                continue
            d = dist[y, x]
            if d < r0:
                img[y, x] = (*CORE, 255)
            elif d < r1:
                img[y, x] = (*HALO[0], 255)
            elif d < r2:
                img[y, x] = (*HALO[1], 255)
            elif d < r3 and (x + y) % 2 == 0 and k > 0.3:
                img[y, x] = (*HALO[2], 255)  # sparse outer shimmer at the peak of the pulse

    # Selective outline (computed on the silhouette, identical in every frame).
    for y in range(S):
        for x in range(S):
            if not mask[y, x]:
                continue
            edge_lit = edge_shadow = False
            for dx, dy in ((-1, 0), (0, -1), (1, 0), (0, 1)):
                xx2, yy2 = x + dx, y + dy
                if not (0 <= xx2 < S and 0 <= yy2 < S) or not mask[yy2, xx2]:
                    if dx < 0 or dy < 0:
                        edge_lit = True
                    else:
                        edge_shadow = True
            if edge_shadow:
                img[y, x] = (*OUTLINE_DARK, 255)
            elif edge_lit:
                img[y, x] = (*OUTLINE_LIT, 255)
    return img


def preview(strip, path):
    bgs = [(139, 139, 139), (198, 198, 198), (34, 34, 44)]
    pad = 8
    big = 8
    w = pad + (S * big + pad) + FRAMES * (S * 2 + pad)
    h = pad + len(bgs) * (S * big + pad)
    sheet = Image.new("RGBA", (w, h), (60, 60, 60, 255))
    for row, bg in enumerate(bgs):
        y = pad + row * (S * big + pad)
        f0 = strip.crop((0, 0, S, S))
        tile = Image.new("RGBA", (S * big, S * big), bg + (255,))
        tile.alpha_composite(f0.resize((S * big, S * big), Image.NEAREST))
        sheet.paste(tile, (pad, y))
        for i in range(FRAMES):
            fr = strip.crop((0, i * S, S, (i + 1) * S))
            for sc, oy in ((2, 0), (1, S * 2 + 4)):
                t = Image.new("RGBA", (S * sc, S * sc), bg + (255,))
                t.alpha_composite(fr.resize((S * sc, S * sc), Image.NEAREST))
                sheet.paste(t, (pad + S * big + pad + i * (S * 2 + pad), y + oy))
    sheet.save(path)


def main():
    mask = silhouette()
    tones = shade(mask, height_map(mask))
    strip = Image.new("RGBA", (S, S * FRAMES), (0, 0, 0, 0))
    for i, k in enumerate(PULSE):
        strip.paste(Image.fromarray(render_frame(mask, tones, k), "RGBA"), (0, i * S))
    strip.save(OUT)
    print("wrote", OUT, strip.size, "silhouette px:", int(mask.sum()))
    if len(sys.argv) > 1:
        preview(strip, sys.argv[1])
        print("preview", sys.argv[1])


if __name__ == "__main__":
    main()
