"""Paints Tallman's 128x64 skin (our own art, no Mojang textures).

Run from the repo root:  python3 tools/make_texture.py
Box layout must match TallmanModel.createBodyLayer().
"""
import random
from PIL import Image

W, H = 128, 64
img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
px = img.load()
rng = random.Random(1888)

SKIN = (214, 208, 198)
SKIN_DARK = (176, 168, 158)
HAIR = (14, 12, 12)
SUIT = (20, 20, 22)
SUIT_HI = (34, 34, 38)
SHIRT = (226, 222, 214)
RED = (150, 16, 18)
RED_DARK = (104, 10, 12)
TEETH = (238, 234, 222)
GUM = (46, 8, 10)
EYE = (6, 4, 4)
SHOE = (8, 8, 8)


def jitter(c, amt=6):
    d = rng.randint(-amt, amt)
    return tuple(max(0, min(255, v + d)) for v in c) + (255,)


def faces(u, v, w, h, d):
    """Return dict face -> (x0, y0, width, height) for a cube's UV layout."""
    return {
        "top": (u + d, v, w, d),
        "bottom": (u + d + w, v, w, d),
        "right": (u, v + d, d, h),
        "front": (u + d, v + d, w, h),
        "left": (u + d + w, v + d, d, h),
        "back": (u + 2 * d + w, v + d, w, h),
    }


def fill(rect, color, amt=6):
    x0, y0, w, h = rect
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            px[x, y] = jitter(color, amt)


def put(rect, x, y, color):
    x0, y0, _, _ = rect
    px[x0 + x, y0 + y] = color + (255,)


def box(u, v, w, h, d, color, amt=6):
    f = faces(u, v, w, h, d)
    for r in f.values():
        fill(r, color, amt)
    return f


# ---- head (8x8x8 at 0,0): pale face, black hair, dark eyes, big toothy grimace
head = box(0, 0, 8, 8, 8, SKIN, 4)
fill(head["top"], HAIR, 3)
fill(head["back"], HAIR, 3)
for side in ("left", "right"):
    x0, y0, w, h = head[side]
    fill((x0, y0, w, 3), HAIR, 3)
    fill((x0 + (w - 3 if side == "right" else 0), y0 + 3, 3, 3), HAIR, 3)  # hair down the back of the sides
fr = head["front"]
fill((fr[0], fr[1], 8, 2), HAIR, 3)          # fringe
put(fr, 0, 2, HAIR); put(fr, 7, 2, HAIR)
for x in (1, 2, 5, 6):                         # brows
    put(fr, x, 2, SKIN_DARK)
for x in (1, 2, 5, 6):                         # deep dark eyes
    put(fr, x, 3, EYE)
put(fr, 2, 3, (40, 4, 6)); put(fr, 5, 3, (40, 4, 6))
put(fr, 3, 4, SKIN_DARK); put(fr, 4, 4, SKIN_DARK)   # nose shadow
put(fr, 0, 4, GUM); put(fr, 7, 4, GUM)               # grin corners curl up
for x in range(0, 8):                                # two rows of teeth
    put(fr, x, 5, TEETH if x % 2 == 0 else (200, 196, 184))
for x in range(1, 7):
    put(fr, x, 6, TEETH if x % 2 == 1 else (200, 196, 184))
put(fr, 0, 6, GUM); put(fr, 7, 6, GUM)
for x in range(1, 7):
    put(fr, x, 7, GUM if x in (1, 6) else SKIN_DARK)

# ---- top hat: brim (12x1x12 at 0,32), crown (7x9x7 at 48,32), red ribbon band (7x2x7 at 80,32)
box(0, 32, 12, 1, 12, (16, 16, 18), 3)
crown = box(48, 32, 7, 9, 7, (18, 18, 20), 3)
band = box(80, 32, 7, 2, 7, RED, 8)
for name in ("top", "bottom"):
    fill(band[name], (0, 0, 0), 0)
    x0, y0, w, h = band[name]
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            px[x, y] = (0, 0, 0, 0)
for name in ("front", "back", "left", "right"):
    x0, y0, w, h = band[name]
    for x in range(x0, x0 + w):
        px[x, y0 + 1] = jitter(RED_DARK, 4)

# ---- body (8x16x4 at 32,0): black frock coat, white shirt, red cravat
body = box(32, 0, 8, 16, 4, SUIT, 4)
bf = body["front"]
for y in range(0, 6):                         # shirt V narrowing down
    half = max(0, 3 - y // 2)
    for x in range(4 - half, 4 + half):
        put(bf, x, y, SHIRT)
put(bf, 3, 0, RED); put(bf, 4, 0, RED); put(bf, 3, 1, RED_DARK); put(bf, 4, 1, RED_DARK)
for y in range(0, 9):                         # lapels
    put(bf, 1 + min(y // 3, 1), y, SUIT_HI)
    put(bf, 6 - min(y // 3, 1), y, SUIT_HI)
for y in (8, 11, 14):                         # buttons
    put(bf, 4, y, (60, 60, 64))
for x in range(8):                            # coat hem
    put(bf, x, 15, (10, 10, 12))

# ---- arms (3x22x3 at 56,0): black sleeves, pale long-fingered hands
arm = box(56, 0, 3, 22, 3, SUIT, 4)
for name in ("front", "back", "left", "right"):
    x0, y0, w, h = arm[name]
    fill((x0, y0 + h - 4, w, 4), SKIN, 4)
    fill((x0, y0 + h - 5, w, 1), SHIRT, 2)    # cuff
fill(arm["bottom"], SKIN, 4)

# ---- legs (3x24x3 at 68,0): black trousers, polished shoes
leg = box(68, 0, 3, 24, 3, (16, 16, 18), 4)
for name in ("front", "back", "left", "right"):
    x0, y0, w, h = leg[name]
    fill((x0, y0 + h - 2, w, 2), SHOE, 2)
put(leg["front"], 1, 22, (70, 70, 76))
fill(leg["bottom"], SHOE, 2)

img.save("src/main/resources/assets/tallman/textures/entity/tallman.png")

# Mod icon: the face, scaled up.
face = img.crop((8, 8, 16, 16)).resize((128, 128), Image.NEAREST)
face.save("src/main/resources/assets/tallman/icon.png")
print("wrote tallman.png and icon.png")
