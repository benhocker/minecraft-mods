"""Paints Tallman's 128x64 skin (our own art, no Mojang textures).

Run from the repo root:  python3 tools/make_texture.py
Box layout must match TallmanModel.createBodyLayer().
"""
import os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))  # paths below are relative to mods/tallman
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

# ---- jaw plate (7x5x1 at 0,48): skin edges, painted in HD below
box(0, 48, 7, 5, 1, SKIN, 4)

# ---------------------------------------------------------------- HD pass
# The model still uses 128x64 UV units, but the image is 4x larger, so every
# model pixel holds 4x4 texels. That's where the face and teeth get their detail.
S = 4
hd = img.resize((W * S, H * S), Image.NEAREST)
hp = hd.load()

# fine grain on everything so the suit isn't flat
for y in range(H * S):
    for x in range(W * S):
        r, g, b, a = hp[x, y]
        if a:
            d = rng.randint(-5, 5)
            hp[x, y] = (max(0, min(255, r + d)), max(0, min(255, g + d)), max(0, min(255, b + d)), a)


def hd_rect(rect):
    x0, y0, w, h = rect
    return x0 * S, y0 * S, w * S, h * S


def hput(x, y, c):
    hp[x, y] = (c[0], c[1], c[2], 255)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


MOUTH = (10, 2, 3)
MOUTH_DEEP = (20, 3, 5)
TOOTH = (232, 226, 206)
TOOTH_SHADE = (176, 166, 140)
SOCKET = (8, 6, 6)

# --- face: 32x32 texels
fx, fy, fw, fh = hd_rect(faces(0, 0, 8, 8, 8)["front"])
for y in range(fh):
    for x in range(fw):
        # grimy pale skin, darker toward the edges and under the cheekbones
        edge = min(x, fw - 1 - x, y, fh - 1 - y)
        t = max(0.0, 0.35 - edge * 0.05) + (0.18 if 13 <= y <= 17 and (x < 7 or x > 24) else 0.0)
        hput(fx + x, fy + y, jitter(mix(SKIN, SKIN_DARK, min(1.0, t)), 6))

# messy black hair: fringe plus strands down the sides
for x in range(fw):
    depth = 5 + (rng.randint(0, 3) if 3 < x < fw - 4 else 0)
    for y in range(depth):
        hput(fx + x, fy + y, jitter(HAIR, 4))
for x in list(range(0, 3)) + list(range(fw - 3, fw)):
    for y in range(0, 18 + rng.randint(0, 6)):
        hput(fx + x, fy + y, jitter(HAIR, 4))

# sunken eye sockets with tiny pale pinprick eyes
for cx in (9, 22):
    cy = 11
    for y in range(-5, 6):
        for x in range(-5, 6):
            d = (x * x) / 25.0 + (y * y) / 16.0
            if d <= 1.0:
                c = SOCKET if d < 0.55 else mix(SOCKET, SKIN_DARK, (d - 0.55) / 0.45)
                hput(fx + cx + x, fy + cy + y, jitter(c, 3))
    hput(fx + cx, fy + cy, (214, 210, 200))   # a single pale pinprick staring out
    hput(fx + cx, fy + cy + 1, (90, 86, 80))

# nostrils
for (x, y) in ((14, 16), (17, 16), (14, 17), (17, 17)):
    hput(fx + x, fy + y, (40, 30, 28))

# gaping grin: wide black mouth that curls up at the corners and runs off the bottom of the face
top = 20
for x in range(2, fw - 2):
    curl = 0
    if x < 6:
        curl = 6 - x
    if x > fw - 7:
        curl = x - (fw - 7)
    for y in range(top - curl, fh):
        deep = y > top + 3 and 7 < x < fw - 8
        hput(fx + x, fy + y, jitter(MOUTH_DEEP if deep else MOUTH, 3))

# upper teeth: many thin, uneven fangs hanging from the top of the mouth
x = 3
while x < fw - 3:
    width = 1 if rng.random() < 0.6 else 2
    length = rng.randint(4, 9)
    curl = (6 - x) if x < 6 else ((x - (fw - 7)) if x > fw - 7 else 0)
    start = top - max(0, curl)
    for dx in range(width):
        for dy in range(length):
            if x + dx < fw - 2:
                taper = dy >= length - 2 and dx == width - 1 and width == 2
                hput(fx + x + dx, fy + start + dy, TOOTH_SHADE if taper or dy == 0 else TOOTH)
    x += width + 1

# --- jaw plate hanging below the head: rest of the open mouth and the lower teeth
jx, jy, jw, jh = hd_rect(faces(0, 48, 7, 5, 1)["front"])
for y in range(jh):
    for x in range(jw):
        if x < 2 or x > jw - 3 or y > jh - 4:
            hput(jx + x, jy + y, jitter(SKIN if y < jh - 2 else SKIN_DARK, 6))   # lips and chin
        else:
            hput(jx + x, jy + y, jitter(MOUTH_DEEP if y < 8 else MOUTH, 3))
x = 2
while x < jw - 2:
    width = 1 if rng.random() < 0.55 else 2
    length = rng.randint(4, 8)
    for dx in range(width):
        for dy in range(length):
            if x + dx < jw - 2:
                hput(jx + x + dx, jy + jh - 4 - dy, TOOTH_SHADE if dy == 0 else TOOTH)
    x += width + 1

hd.save("src/main/resources/assets/tallman/textures/entity/tallman.png")

# Mod icon: the face with its jaw, scaled up.
icon = Image.new("RGBA", (32, 52), (0, 0, 0, 0))
icon.paste(hd.crop((fx, fy, fx + fw, fy + fh)), (0, 0))
icon.paste(hd.crop((jx, jy, jx + jw, jy + jh)), (2, 32))
icon.resize((128, 208), Image.NEAREST).crop((0, 0, 128, 128)).save("src/main/resources/assets/tallman/icon.png")
print("wrote tallman.png and icon.png")
