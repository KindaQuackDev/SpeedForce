"""Generate the 32x32 Velocity 9 item texture (a syringe of glowing blue serum).

The syringe is laid out along the classic Minecraft item diagonal (needle bottom-left, plunger top-right). Every pixel
is classified by its centre's position in a local frame: u runs along the syringe axis from the needle tip, v across
it (negative v = upper-left = lit side). That gives clean 45-degree edges without hand-placing hundreds of pixels.

Usage: python tools/gen_velocity9.py [preview.png]
"""
import math
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "src/main/resources/assets/speedforce/textures/item/velocity_9.png"
SIZE = 32

# Axis: from the needle tip (bottom-left) to the thumb pad (top-right).
TIP = (2.0, 29.6)
AXIS = (1 / math.sqrt(2), -1 / math.sqrt(2))
PERP = (1 / math.sqrt(2), 1 / math.sqrt(2))  # +v points down-right (shadow side)

# Palette
OUTLINE_GLASS = (16, 26, 58)
OUTLINE_METAL = (44, 48, 60)
STEEL = [(70, 76, 92), (118, 126, 142), (170, 178, 192), (222, 228, 236), (250, 252, 255)]
RUBBER = [(30, 32, 40), (58, 60, 72), (92, 94, 108)]
GLASS_EDGE_LIT = (214, 236, 252)
GLASS_EDGE = (150, 186, 220)
GLASS_EMPTY = (190, 214, 236)
SERUM = [(14, 34, 110), (22, 64, 178), (34, 106, 236), (70, 156, 255), (140, 206, 255), (226, 246, 255)]
TICK = (60, 96, 160)


def frame(u, v):
    """Return the colour of the syringe at local coords (u along axis, v across), or None for empty."""
    av = abs(v)
    # Needle: 1px wide bevelled spike
    if 0.0 <= u < 9.0:
        if av <= 0.55:
            if u < 1.2:
                return STEEL[4]
            return STEEL[3] if v < 0 else STEEL[1]
        return None
    # Hub collar
    if 9.0 <= u < 11.2:
        if av <= 1.6:
            return STEEL[3] if v < -0.2 else (STEEL[2] if v < 0.6 else STEEL[1])
        return None
    # Barrel
    if 11.2 <= u < 29.0:
        if av > 3.3:
            return None
        if av > 2.45:  # glass wall thickness
            return GLASS_EDGE_LIT if v < 0 else GLASS_EDGE
        # inside
        if u < 12.4:  # barrel's needle-end cap (glass)
            return GLASS_EDGE
        if 24.2 <= u < 26.0:  # rubber stopper
            return RUBBER[2] if v < -0.8 else (RUBBER[1] if v < 0.8 else RUBBER[0])
        if u >= 26.0:  # empty barrel behind the stopper
            return GLASS_EMPTY if v < 0 else GLASS_EDGE
        # Serum, shaded across the barrel: bright on the lit side, deep on the shadow side
        # Bands >= 1.4px wide so the 45-degree stepping reads as smooth stripes, not a checkerboard.
        if v < -1.0:
            c = SERUM[4]
        elif v < 0.4:
            c = SERUM[3]
        elif v < 1.7:
            c = SERUM[2]
        else:
            c = SERUM[1]
        if 23.2 <= u < 24.2:  # meniscus just under the stopper
            c = SERUM[4] if v < 0 else SERUM[3]
        return c
    # Finger flange
    if 29.0 <= u < 30.8:
        if av <= 5.0:
            return STEEL[4] if v < -2.5 else (STEEL[3] if v < 0 else (STEEL[2] if v < 2.5 else STEEL[1]))
        return None
    # Plunger rod
    if 30.8 <= u < 36.2:
        if av <= 1.05:
            return STEEL[3] if v < 0 else STEEL[1]
        return None
    # Thumb pad
    if 36.2 <= u < 38.6:
        if av <= 2.9:
            return STEEL[3] if v < 0 else STEEL[2]
        return None
    return None


def render():
    img = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    px = img.load()
    for y in range(SIZE):
        for x in range(SIZE):
            dx, dy = x + 0.5 - TIP[0], y + 0.5 - TIP[1]
            u = dx * AXIS[0] + dy * AXIS[1]
            v = dx * PERP[0] + dy * PERP[1]
            c = frame(u, v)
            if c is not None:
                px[x, y] = c + (255,)

    # Details placed on top in local coordinates.
    def put(u, v, c):
        x = TIP[0] + u * AXIS[0] + v * PERP[0]
        y = TIP[1] + u * AXIS[1] + v * PERP[1]
        xi, yi = int(math.floor(x)), int(math.floor(y))
        if 0 <= xi < SIZE and 0 <= yi < SIZE and px[xi, yi][3]:
            px[xi, yi] = c + (255,)

    # Graduation ticks on the lit glass wall
    for u in (14.5, 17.0, 19.5, 22.0):
        put(u, -2.55, TICK)
    # Specular streak along the lit side of the serum
    for u in (13.5, 14.2, 15.6, 16.3, 18.4, 20.6):
        put(u, -1.8, SERUM[5])
    # Bubbles
    put(21.2, 0.2, SERUM[4])
    put(17.6, 0.9, SERUM[3])
    put(19.0, -0.3, SERUM[5])
    # Needle tip glint
    put(0.6, 0.0, STEEL[4])

    # Selective 1px outline derived from the silhouette: every empty pixel 4-adjacent to the syringe becomes outline.
    # Dark on the shadow side (below/right of the shape), softer on the lit side (above/left), navy around the glass.
    glass = set(SERUM) | {GLASS_EDGE_LIT, GLASS_EDGE, GLASS_EMPTY} | set(RUBBER)
    out = img.copy()
    po = out.load()
    for y in range(SIZE):
        for x in range(SIZE):
            if px[x, y][3]:
                continue
            nbrs = {}
            for dx, dy, side in ((0, -1, "shadow"), (-1, 0, "shadow"), (0, 1, "lit"), (1, 0, "lit")):
                xx, yy = x + dx, y + dy
                if 0 <= xx < SIZE and 0 <= yy < SIZE and px[xx, yy][3]:
                    nbrs[side] = px[xx, yy][:3]
            if not nbrs:
                continue
            # A neighbour above/left means this empty pixel sits on the shape's lower-right (shadow) side.
            shadow = "shadow" in nbrs
            ref = nbrs.get("shadow", nbrs.get("lit"))
            if ref in glass:
                po[x, y] = (OUTLINE_GLASS if shadow else (40, 64, 118)) + (255,)
            else:
                po[x, y] = (OUTLINE_METAL if shadow else (92, 98, 114)) + (255,)
    return out


def preview(img, path):
    bgs = [(139, 139, 139), (198, 198, 198), (34, 34, 44)]
    scales = [1, 2, 4, 8]
    pad = 8
    w = sum(SIZE * s + pad for s in scales) + pad
    h = len(bgs) * (SIZE * 8 + pad) + pad
    sheet = Image.new("RGBA", (w, h), (60, 60, 60, 255))
    y = pad
    for bg in bgs:
        x = pad
        for s in scales:
            tile = Image.new("RGBA", (SIZE * s, SIZE * s), bg + (255,))
            tile.alpha_composite(img.resize((SIZE * s, SIZE * s), Image.NEAREST))
            sheet.paste(tile, (x, y))
            x += SIZE * s + pad
        y += SIZE * 8 + pad
    sheet.save(path)


def main():
    img = render()
    OUT.parent.mkdir(parents=True, exist_ok=True)
    img.save(OUT)
    mcmeta = OUT.with_suffix(".png.mcmeta")
    if mcmeta.exists():
        mcmeta.unlink()
    print("wrote", OUT, img.size)
    if len(sys.argv) > 1:
        preview(img, sys.argv[1])
        print("preview", sys.argv[1])


if __name__ == "__main__":
    main()
