"""Paints every Merrydeep texture (our own art) and writes the model, item and sound JSON.

Run:  python3 tools/make_assets.py      (needs: pip install pillow)
Box layouts must match NanModel, AudienceModel, FeltArmModel, SetPieceModel, UnderstudyRenderer and Cast.
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
A = "src/main/resources/assets/merrydeep/"
rng = random.Random(41)

CREAM, TEAL, PINK, TANGERINE = (252, 240, 210), (92, 200, 192), (255, 142, 178), (255, 160, 84)
BUTTER, PLY, CUSTARD, SAUCE = (250, 224, 148), (222, 184, 128), (255, 214, 110), (150, 74, 40)
RED, INK, WHITE = (222, 62, 72), (44, 36, 52), (255, 255, 255)


def save(img, path):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    img.save(A + path)


def write_json(path, obj):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    with open(A + path, "w") as f:
        f.write(json.dumps(obj, indent=2) + "\n")


def shade(c, d):
    return tuple(max(0, min(255, int(v + d))) for v in c[:3]) + (255,)


def grain(img, rect, color, amount):
    x0, y0, w, h = rect
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            img.putpixel((x, y), shade(color, rng.randint(-amount, amount)))


def tile(color, amount=4):
    img = Image.new("RGBA", (16, 16))
    grain(img, (0, 0, 16, 16), color, amount)
    return img


# ---------------------------------------------------------------- blocks
sand = tile(BUTTER, 4)
for _ in range(9):                                     # soft ripples
    x, y = rng.randrange(16), rng.randrange(16)
    for i in range(4):
        sand.putpixel(((x + i) % 16, (y + (i in (1, 2))) % 16), shade(BUTTER, -14))
save(sand, "textures/block/butter_sand.png")


def shell(color):
    img = tile(color, 3)
    for y in range(16):
        for x in range(16):
            dx, dy = x - 7.5, 15 - y
            r, a = math.hypot(dx, dy), math.atan2(dy, dx)
            if r < 14 and math.cos(a * 11) > 0.75 and r > 3:
                img.putpixel((x, y), shade(color, -16))
            if x in (0, 15) or y in (0, 15):
                img.putpixel((x, y), shade(color, -26))
    return img


save(shell(CREAM), "textures/block/shell_cream.png")
save(shell(TEAL), "textures/block/shell_teal.png")

for name, color in (("pompom_pink", PINK), ("pompom_tangerine", TANGERINE)):
    img = tile(color, 8)
    for _ in range(46):                                # yarn ends sticking every which way
        x, y = rng.randrange(16), rng.randrange(16)
        d = rng.choice((-26, 22, 34))
        dx, dy = rng.choice(((1, 0), (0, 1), (1, 1), (1, -1)))
        for i in range(rng.randint(2, 3)):
            img.putpixel(((x + dx * i) % 16, (y + dy * i) % 16), shade(color, d))
    save(img, f"textures/block/{name}.png")

ply = tile(PLY, 3)
for y in range(16):
    for x in range(16):
        g = math.sin((y + 1.6 * math.sin(x * math.pi / 8)) * math.pi / 2)
        if g > 0.8:
            ply.putpixel((x, y), shade(PLY, -13))
for x in range(16):
    ply.putpixel((x, 15), shade(PLY, -30))
ply.putpixel((2, 2), shade(PLY, -70)); ply.putpixel((13, 12), shade(PLY, -70))   # nails
save(ply, "textures/block/plywood.png")

mat = Image.new("RGBA", (16, 16))
for y in range(16):
    for x in range(16):
        c = RED if (x // 4) % 2 == 0 else CREAM
        if y in (0, 15):
            c = TANGERINE if x % 2 else CREAM
        mat.putpixel((x, y), shade(c, rng.randint(-6, 6)))
save(mat, "textures/block/doormat.png")

rope = Image.new("RGBA", (16, 16))
for y in range(16):
    for x in range(16):
        rope.putpixel((x, y), shade((206, 170, 110), -46 if (x + y) % 4 == 0 else 14 if (x + y) % 4 == 2 else 0))
save(rope, "textures/block/rope.png")


def pudding_texture(custard, sauce, amount):
    img = Image.new("RGBA", (16, 16))
    for y in range(16):
        for x in range(16):
            drip = 3 + (x * 5 % 7) // 2
            img.putpixel((x, y), shade(sauce if y < drip else custard, rng.randint(-amount, amount)))
    return img


save(pudding_texture(CUSTARD, SAUCE, 3), "textures/block/pudding_side.png")
save(tile(SAUCE, 4), "textures/block/pudding_top.png")
save(pudding_texture((168, 172, 120), (74, 70, 58), 12), "textures/block/stale_pudding_side.png")
save(tile((74, 70, 58), 12), "textures/block/stale_pudding_top.png")
save(tile((236, 244, 250), 3), "textures/block/plate.png")
save(tile(RED, 6), "textures/block/cherry.png")
save(tile((150, 156, 164), 5), "textures/block/spoon.png")

for name in ("butter_sand", "shell_cream", "shell_teal"):
    write_json(f"models/block/{name}.json", {"parent": "minecraft:block/cube_all", "textures": {"all": f"merrydeep:block/{name}"}})

# Painted wood and felt in every dye color, plus the other blocks things are built from. The game
# darkens the sides of blocks a lot; these turn that off and carry their own, gentler shading.
PAINTS = {"white": (255, 249, 234), "orange": (255, 158, 66), "magenta": (222, 96, 204), "light_blue": (96, 196, 244),
          "yellow": (255, 220, 78), "lime": (156, 222, 92), "pink": (255, 160, 192), "gray": (112, 112, 134),
          "light_gray": (208, 214, 226), "cyan": (74, 190, 196), "purple": (150, 104, 222), "blue": (84, 112, 224),
          "brown": (168, 112, 70), "green": (80, 172, 104), "red": (236, 78, 84), "black": (48, 42, 60)}


def shaded(name, img):
    for face, light in (("", 1.0), ("_ns", 0.92), ("_ew", 0.84)):
        out = img.copy()
        for y in range(16):
            for x in range(16):
                r, g, b, a = img.getpixel((x, y))
                out.putpixel((x, y), (int(r * light), int(g * light), int(b * light), a))
        save(out, f"textures/block/{name}{face}.png")
    faces = {f: {"texture": f"#{t}", "cullface": f} for f, t in (("up", "top"), ("down", "ew"), ("north", "ns"), ("south", "ns"), ("east", "ew"), ("west", "ew"))}
    write_json(f"models/block/{name}.json", {
        "parent": "minecraft:block/block",
        "textures": {"top": f"merrydeep:block/{name}", "ns": f"merrydeep:block/{name}_ns", "ew": f"merrydeep:block/{name}_ew", "particle": f"merrydeep:block/{name}"},
        "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "shade_direction_override": "up", "faces": faces}]})
    write_json(f"blockstates/{name}.json", {"variants": {"": {"model": f"merrydeep:block/{name}"}}})


for name in ("pompom_pink", "pompom_tangerine", "plywood"):
    shaded(name, Image.open(A + f"textures/block/{name}.png").convert("RGBA"))
for name, color in PAINTS.items():
    img = tile(color, 2)
    for _ in range(5):                                 # brush strokes
        x, y, n, k = rng.randrange(16), rng.randrange(16), rng.randint(4, 9), rng.choice((-7, 7))
        for i in range(n):
            img.putpixel(((x + i) % 16, y), shade(color, k))
    shaded(f"paint_{name}", img)
    img = tile(color, 7)
    for i in range(0, 16, 4):                          # a running stitch round the edge
        for j in (0, 1):
            for p in ((i + j, 0), (0, i + j)):
                img.putpixel(p, shade(color, -34))
    shaded(f"felt_{name}", img)
write_json("models/block/doormat.json", {"parent": "minecraft:block/cube_bottom_top", "textures": {
    "top": "merrydeep:block/doormat", "side": "merrydeep:block/butter_sand", "bottom": "merrydeep:block/butter_sand"}})


def element(x0, y0, z0, x1, y1, z1, side, top=None):
    faces = {f: {"texture": f"#{side}"} for f in ("north", "south", "east", "west")}
    faces.update({f: {"texture": f"#{top or side}"} for f in ("up", "down")})
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": faces}


write_json("models/block/rope.json", {"textures": {"rope": "merrydeep:block/rope", "particle": "merrydeep:block/rope"},
                                      "elements": [element(6, 0, 6, 10, 16, 10, "rope")]})
PLATE = element(3, 0, 3, 13, 1, 13, "plate")
write_json("models/block/pudding.json", {
    "textures": {"plate": "merrydeep:block/plate", "side": "merrydeep:block/pudding_side", "top": "merrydeep:block/pudding_top",
                 "cherry": "merrydeep:block/cherry", "particle": "merrydeep:block/pudding_side"},
    "elements": [PLATE, element(4, 1, 4, 12, 5, 12, "side", "top"), element(5, 5, 5, 11, 8, 11, "side", "top"),
                 element(7, 8, 7, 9, 10, 9, "cherry")]})
write_json("models/block/stale_pudding.json", {     # sunk, with the spoon still in it
    "textures": {"plate": "merrydeep:block/plate", "side": "merrydeep:block/stale_pudding_side", "top": "merrydeep:block/stale_pudding_top",
                 "spoon": "merrydeep:block/spoon", "particle": "merrydeep:block/stale_pudding_side"},
    "elements": [PLATE, element(4, 1, 4, 12, 4, 12, "side", "top"), element(5, 4, 5, 10, 6, 11, "side", "top"),
                 element(10, 3, 8, 11, 11, 9, "spoon")]})
for name in ("butter_sand", "shell_cream", "shell_teal", "doormat", "rope", "pudding", "stale_pudding"):
    write_json(f"blockstates/{name}.json", {"variants": {"": {"model": f"merrydeep:block/{name}"}}})

# ---------------------------------------------------------------- items


def draw_pudding(d, lean, oy=0):
    d.ellipse((1, 12 + oy, 14, 15 + oy), fill=(236, 244, 250, 255), outline=(150, 170, 186, 255))
    for y in range(4, 14):
        half = 2.6 + (y - 4) * 0.33
        cx = 7.5 + lean * (13 - y) / 9
        d.line((round(cx - half), y + oy, round(cx + half), y + oy), fill=(SAUCE if y < 7 else CUSTARD) + (255,))
        d.point((round(cx + half), y + oy), fill=(214, 160, 64, 255) if y >= 7 else (110, 50, 28, 255))
        if y in (7, 8):
            d.point((round(cx - 2), y + oy), fill=SAUCE + (255,))
    cx = 7.5 + lean
    d.rectangle((round(cx - 1), 2 + oy, round(cx), 3 + oy), fill=RED + (255,))


wobble = Image.new("RGBA", (16, 64), (0, 0, 0, 0))
for i, lean in enumerate((-2, 0, 2, 0)):
    frame = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    draw_pudding(ImageDraw.Draw(frame), lean)
    wobble.paste(frame, (0, 16 * i))
save(wobble, "textures/item/wobbling_pudding.png")
write_json("textures/item/wobbling_pudding.png.mcmeta", {"animation": {"frametime": 3, "interpolate": True}})

nans = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(nans)
draw_pudding(d, 0)
d.line((13, 1, 10, 7), fill=(170, 178, 188, 255)); d.rectangle((13, 0, 14, 2), fill=(206, 214, 222, 255))
save(nans, "textures/item/nans_pudding.png")

fuse = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(fuse)
d.rectangle((5, 2, 10, 13), fill=(188, 236, 232, 255), outline=(96, 140, 146, 255))
d.rectangle((5, 1, 10, 3), fill=(214, 160, 64, 255)); d.rectangle((5, 12, 10, 14), fill=(214, 160, 64, 255))
d.line((7, 4, 8, 6), fill=RED + (255,)); d.line((8, 6, 7, 9), fill=RED + (255,)); d.line((7, 9, 8, 11), fill=RED + (255,))
save(fuse, "textures/item/broadcast_fuse.png")

letter = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(letter)
d.rectangle((1, 3, 14, 13), fill=CREAM + (255,), outline=(170, 146, 110, 255))
d.line((1, 3, 7, 8), fill=(170, 146, 110, 255)); d.line((14, 3, 8, 8), fill=(170, 146, 110, 255))
d.rectangle((6, 7, 9, 10), fill=RED + (255,))
save(letter, "textures/item/letter.png")
for name in ("wobbling_pudding", "nans_pudding", "broadcast_fuse", "letter"):
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"merrydeep:item/{name}"}})
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"merrydeep:item/{name}"}})

# ---------------------------------------------------------------- entities: every model pixel is 4x4 texels
S = 4


class Skin:
    def __init__(self, w, h):
        self.img = Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    def box(self, u, v, w, h, d, color, amount=7, stitch=None):
        f = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
             "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
        f = {k: tuple(int(n * S) for n in r) for k, r in f.items()}
        for r in f.values():
            grain(self.img, r, color, amount)
            x0, y0, rw, rh = r
            for _ in range(rw * rh // 26):             # felt fibers
                x, y, s = x0 + rng.randrange(max(1, rw)), y0 + rng.randrange(max(1, rh)), rng.choice((-14, 12))
                for i in range(3):
                    if x + i < x0 + rw:
                        self.img.putpixel((x + i, y), shade(color, s))
            if stitch and rw > 8 and rh > 8:           # running stitch along the seams
                for i in range(2, rw - 3, 6):
                    self.d.line((x0 + i, y0 + 1, x0 + i + 2, y0 + 1), fill=stitch + (255,))
                    self.d.line((x0 + i, y0 + rh - 2, x0 + i + 2, y0 + rh - 2), fill=stitch + (255,))
                for i in range(2, rh - 3, 6):
                    self.d.line((x0 + 1, y0 + i, x0 + 1, y0 + i + 2), fill=stitch + (255,))
                    self.d.line((x0 + rw - 2, y0 + i, x0 + rw - 2, y0 + i + 2), fill=stitch + (255,))
        return f


HIDE, HIDE_DARK, APRON, STEEL = (172, 162, 196), (134, 122, 164), (150, 226, 200), (204, 212, 222)
nan = Skin(128, 128)
nan.box(0, 0, 16, 20, 14, HIDE, 6)
nan.box(60, 0, 12, 3, 10, HIDE, 6)
nan.box(46, 34, 12, 3, 12, HIDE_DARK, 6)
x0, y0, w, h = nan.box(0, 34, 14, 14, 1, APRON, 5, WHITE)["front"]
nan.d.rectangle((x0 + 16, y0 + 26, x0 + w - 17, y0 + h - 9), fill=PINK + (255,), outline=WHITE + (255,))   # pocket
for i in range(3):                                                                                  # custard spots
    cx, cy = x0 + (9, 44, 38)[i], y0 + (18, 12, 48)[i]
    nan.d.ellipse((cx, cy, cx + 5, cy + 4), fill=CUSTARD + (255,))
x0, y0, w, h = nan.box(0, 52, 12, 10, 11, HIDE, 6)["front"]
for side in (0, 1):
    ex = x0 + (7 if side == 0 else w - 15)
    nan.d.ellipse((ex, y0 + 8, ex + 8, y0 + 18), fill=INK + (255,))
    nan.d.rectangle((ex + 2, y0 + 10, ex + 3, y0 + 12), fill=WHITE + (255,))
    nan.d.arc((ex - 2, y0 + 3, ex + 10, y0 + 13), 200, 340, fill=HIDE_DARK + (255,))                 # brows
    nan.d.ellipse((ex - 4 + side * 8, y0 + 19, ex + 4 + side * 8, y0 + 23), fill=(236, 150, 178, 255))  # blush
x0, y0, w, h = nan.box(46, 52, 10, 5, 4, (192, 182, 212), 5)["front"]
nan.d.ellipse((x0 + 11, y0 + 3, x0 + 14, y0 + 6), fill=HIDE_DARK + (255,))
nan.d.ellipse((x0 + w - 15, y0 + 3, x0 + w - 12, y0 + 6), fill=HIDE_DARK + (255,))
nan.d.arc((x0 + 6, y0 + 2, x0 + w - 7, y0 + 16), 20, 160, fill=INK + (255,), width=1)
for i in range(6):
    nan.d.point((x0 + 5 + (i % 3) * 2 + (20 if i > 2 else 0), y0 + 10 + i % 2 * 2), fill=HIDE_DARK + (255,))
for r in list(nan.box(0, 73, 10, 4, 10, (250, 244, 230), 3).items()):                              # mixing bowl
    if r[0] in ("front", "back", "left", "right"):
        bx, by, bw, bh = r[1]
        nan.d.rectangle((bx, by + 5, bx + bw - 1, by + 8), fill=TEAL + (255,))
nan.box(40, 73, 12, 1, 12, (250, 244, 230), 3)
nan.box(96, 52, 1, 7, 1, STEEL, 8)
nan.box(102, 52, 3, 4, 1, STEEL, 8)
nan.box(76, 52, 3, 12, 6, HIDE_DARK, 6)
save(nan.img, "textures/entity/nan_dollop.png")

FELTS = [((240, 124, 96), (255, 214, 120)), ((108, 178, 226), (250, 240, 214)),
         ((158, 204, 104), (244, 140, 180)), ((214, 150, 220), (120, 220, 206))]
for i, (coat, trim) in enumerate(FELTS):
    s = Skin(64, 64)
    f = s.box(0, 0, 10, 14, 8, coat, 8, trim)
    x0, y0, w, h = f["front"]
    s.d.ellipse((x0 + 7, y0 + 32, x0 + w - 8, y0 + h + 8), fill=trim + (255,))                       # tummy patch
    grainy = s.img.crop((x0, y0 + 32, x0 + w, y0 + h))
    for y in range(grainy.height):
        for x in range(grainy.width):
            c = grainy.getpixel((x, y))
            s.img.putpixel((x0 + x, y0 + 32 + y), shade(c, rng.randint(-6, 6)))
    for face in ("back", "left", "right"):                                                           # scale patches
        bx, by, bw, bh = f[face]
        for row in range(3):
            for col in range(3):
                cx, cy = bx + 5 + col * 11 + (row % 2) * 4, by + 12 + row * 13
                if cx + 6 < bx + bw:
                    s.d.arc((cx, cy, cx + 6, cy + 6), 0, 180, fill=trim + (255,))
    s.box(36, 0, 1, 5, 9, trim, 8)
    s.box(0, 34, 10, 7, 1, trim, 8, coat)
    ex, ey, ew, eh = s.box(0, 22, 4, 4, 2, (255, 250, 238), 4)["front"]                              # white felt, sewn-on buttons
    s.d.ellipse((ex + 3, ey + 3, ex + 12, ey + 12), fill=(58, 48, 66, 255), outline=(110, 96, 120, 255))
    for px, py in ((6, 6), (9, 6), (6, 9), (9, 9)):
        s.d.point((ex + px, ey + py), fill=WHITE + (255,))
    lx, ly, lw, lh = s.box(0, 28, 5, 3, 2, (238, 110, 130), 5)["front"]
    s.d.line((lx + 3, ly + 6, lx + lw - 4, ly + 6), fill=(120, 40, 62, 255), width=2)
    s.box(14, 22, 4, 8, 1, trim, 8)
    s.box(32, 26, 3, 5, 4, (90, 70, 96) if i % 2 else (196, 84, 70), 6, CREAM)
    save(s.img, f"textures/entity/audience_{i}.png")

# ---------------------------------------------------------------- title card: 256x144, words drawn by the game
W, H = 256, 144
card = Image.new("RGBA", (W, H))
for y in range(H):
    for x in range(W):
        a = math.atan2(y - H / 2, x - W / 2)
        ray = math.floor(a / (math.pi / 12)) % 2 == 0
        card.putpixel((x, y), shade((255, 238, 198) if ray else (250, 226, 176), rng.randint(-3, 3)))
d = ImageDraw.Draw(card)
d.rounded_rectangle((26, 34, W - 27, 98), 14, fill=(255, 250, 234, 255), outline=(92, 200, 192, 255), width=2)
for i in range(0, W, 8):                               # scalloped border
    for y in (0, H - 1):
        d.ellipse((i - 1, y - 6, i + 8, y + 6), fill=TEAL + (255,) if i // 8 % 2 else PINK + (255,))
for i in range(0, H, 8):
    for x in (0, W - 1):
        d.ellipse((x - 6, i - 1, x + 6, i + 8), fill=TEAL + (255,) if i // 8 % 2 else PINK + (255,))
bare = card.copy()
big = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
draw_pudding(ImageDraw.Draw(big), 1)
big = big.resize((32, 32), Image.NEAREST)
card.alpha_composite(big, (112, 102))
for x, y in ((40, 14), (206, 14), (60, 110), (184, 110)):   # bubbles
    d.ellipse((x, y, x + 12, y + 12), outline=TEAL + (255,), width=2)
    d.ellipse((x + 14, y + 8, x + 19, y + 13), outline=TEAL + (255,), width=1)
save(card, "textures/gui/title_card.png")

icon = Image.new("RGBA", (128, 128), (127, 227, 224, 255))
icon.alpha_composite(big.resize((112, 112), Image.NEAREST), (8, 6))
save(icon, "icon.png")

# ---------------------------------------------------------------- the scares (after everything else, which keeps
# the random numbers, and so the older textures, the same)
BOX, HOLE = (244, 112, 92), (22, 14, 26)               # coral mailbox, and what's inside it


def mailbox_front(d, x0, y0, w, h):
    """The flap: a cream panel with an envelope and a brass pull, on a front w x h texels."""
    d.rectangle((x0, y0, x0 + w - 1, y0 + h - 1), fill=CREAM + (255,), outline=(190, 70, 62, 255))
    ex, ey = x0 + w // 4, y0 + h // 3
    d.rectangle((ex, ey, x0 + w - w // 4 - 1, ey + h // 3), fill=WHITE + (255,), outline=TEAL + (255,))
    d.line((ex, ey, x0 + w // 2, ey + h // 6), fill=TEAL + (255,)); d.line((x0 + w // 2, ey + h // 6, x0 + w - w // 4 - 1, ey), fill=TEAL + (255,))
    d.rectangle((x0 + w // 2 - 1, y0 + 1, x0 + w // 2, y0 + 2), fill=(214, 160, 64, 255))


save(tile(BOX, 6), "textures/block/mailbox.png")
save(tile(TEAL, 6), "textures/block/mailbox_lid.png")
front = tile(BOX, 6).resize((40, 48), Image.NEAREST)
mailbox_front(ImageDraw.Draw(front), 4, 8, 32, 36)
panel = Image.new("RGBA", (64, 64), BOX + (255,))      # a square sheet, with the front in its corner
panel.paste(front, (0, 0))
save(panel, "textures/block/mailbox_front.png")


def mailbox_box(x0, y0, z0, x1, y1, z1, side, front=None):
    e = element(x0, y0, z0, x1, y1, z1, side)
    for face in e["faces"].values():
        face["uv"] = [0, 0, 16, 16]
    if front:
        for f in ("north", "south"):
            e["faces"][f] = {"texture": f"#{front}", "uv": [0, 0, 10, 12]}
    e["shade_direction_override"] = "up"
    return e


write_json("models/block/mailbox.json", {
    "textures": {"box": "merrydeep:block/mailbox", "lid": "merrydeep:block/mailbox_lid", "front": "merrydeep:block/mailbox_front",
                 "post": "merrydeep:block/paint_white", "particle": "merrydeep:block/mailbox"},
    "elements": [mailbox_box(7, 0, 7, 9, 13, 9, "post"), mailbox_box(3, 13, 2, 13, 25, 14, "box", "front"),
                 mailbox_box(4, 25, 2, 12, 27, 14, "lid")]})
write_json("blockstates/mailbox.json", {"variants": {"": {"model": "merrydeep:block/mailbox"}}})

SLEEVE, MITT = (120, 96, 168), (240, 124, 96)
arm = Skin(64, 64)
x0, y0, w, h = arm.box(0, 0, 10, 12, 12, BOX, 6)["front"]
arm.d.rectangle((x0 + 3, y0 + 6, x0 + w - 4, y0 + h - 4), fill=HOLE + (255,), outline=(190, 70, 62, 255))
arm.box(0, 24, 8, 2, 12, TEAL, 6)
arm.box(56, 24, 2, 13, 2, (255, 249, 234), 3)
f = arm.box(44, 0, 8, 9, 1, CREAM, 4)
mailbox_front(arm.d, *f["front"])
arm.box(0, 38, 4, 4, 16, SLEEVE, 9)
for face, (x0, y0, w, h) in {"top": (16, 38, 4, 16), "bottom": (20, 38, 4, 16), "right": (0, 54, 16, 4), "left": (20, 54, 16, 4)}.items():
    for i in range(0, (h if face in ("top", "bottom") else w) * S, 16):   # knitted bands along the sleeve
        r0 = (x0 * S, y0 * S + i, (x0 + w) * S - 1, y0 * S + i + 5) if face in ("top", "bottom") else (x0 * S + i, y0 * S, x0 * S + i + 5, (y0 + h) * S - 1)
        arm.d.rectangle(r0, fill=(92, 70, 136, 255))
x0, y0, w, h = arm.box(40, 40, 8, 8, 3, MITT, 9, (120, 40, 62))["front"]
arm.d.ellipse((x0 + 9, y0 + 9, x0 + w - 10, y0 + h - 10), fill=(255, 214, 120, 255), outline=(120, 40, 62, 255))   # palm patch
for dx, dy in ((12, 12), (18, 12), (12, 18), (18, 18)):                    # a button sewn where a palm crease would be
    arm.d.rectangle((x0 + dx, y0 + dy, x0 + dx + 1, y0 + dy + 1), fill=INK + (255,))
arm.box(40, 51, 2.5, 2.5, 8, MITT, 9)
save(arm.img, "textures/entity/felt_arm.png")

for i, (coat, trim) in enumerate(FELTS):               # the Audience, close up: the same felt, with a mouth unpicked in it
    img = Image.open(A + f"textures/entity/audience_{i}.png").convert("RGBA")
    d = ImageDraw.Draw(img)
    x0, y0, w = 8 * S, 8 * S, 10 * S
    d.ellipse((x0 + 2, y0 + 20, x0 + w - 3, y0 + 45), fill=HOLE + (255,), outline=(120, 40, 62, 255), width=2)
    for k in range(7):                                 # felt teeth, cut by hand
        tx, drop = x0 + 6 + k * 4, (5, 8, 6, 9, 6, 8, 5)[k]
        top = y0 + 21 + abs(k - 3)
        d.polygon(((tx, top), (tx + 3, top), (tx + 1, top + drop)), fill=(255, 250, 238, 255))
        if 0 < k < 6:
            d.polygon(((tx, y0 + 43 - abs(k - 3)), (tx + 3, y0 + 43 - abs(k - 3)), (tx + 2, y0 + 37)), fill=(236, 226, 206, 255))
    for k in range(4):                                 # threads still holding the corners
        d.line((x0 + 2 + k, y0 + 27 + k * 3, x0 + 9 + k, y0 + 25 + k * 3), fill=(200, 50, 60, 255))
        d.line((x0 + w - 3 - k, y0 + 27 + k * 3, x0 + w - 10 - k, y0 + 25 + k * 3), fill=(200, 50, 60, 255))
    ex, ey = 2 * S, 24 * S                             # one button for both eyes, so big it fills the felt
    d.ellipse((ex, ey, ex + 15, ey + 15), fill=(24, 18, 30, 255), outline=(110, 96, 120, 255))
    d.line((ex + 5, ey + 5, ex + 10, ey + 10), fill=(222, 62, 72, 255), width=2); d.line((ex + 10, ey + 5, ex + 5, ey + 10), fill=(222, 62, 72, 255), width=2)
    save(img, f"textures/entity/audience_face_{i}.png")

# ---------------------------------------------------------------- more scares. The big ones are drawn larger than
# life, so their pixels are bigger too: half as many to a unit.
S = 2


def disc(img, cx, cy, r, keep=None):
    """Cuts a square sheet down to a circle, or to whatever keep(distance, angle) says stays."""
    for y in range(int(cy - r - 40), int(cy + r + 40)):
        for x in range(int(cx - r - 40), int(cx + r + 40)):
            if 0 <= x < img.width and 0 <= y < img.height and abs(x + .5 - cx) <= 20 * S and abs(y + .5 - cy) <= 20 * S:
                d_, a_ = math.hypot(x + .5 - cx, y + .5 - cy), math.atan2(cy - y - .5, x + .5 - cx)
                if not (keep(d_, a_) if keep else d_ <= r):
                    img.putpixel((x, y), (0, 0, 0, 0))


def button(d, rect, color, rim):
    x0, y0, w, h = rect
    d.ellipse((x0, y0, x0 + w - 1, y0 + h - 1), fill=color + (255,), outline=rim + (255,), width=2)
    for px in (-3, 2):
        for py in (-3, 2):
            d.rectangle((x0 + w // 2 + px, y0 + h // 2 + py, x0 + w // 2 + px + 1, y0 + h // 2 + py + 1), fill=(250, 240, 220, 255))
    d.line((x0 + w // 2 - 2, y0 + h // 2 - 2, x0 + w // 2 + 2, y0 + h // 2 + 2), fill=RED + (255,), width=1)
    d.line((x0 + w // 2 + 2, y0 + h // 2 - 2, x0 + w // 2 - 2, y0 + h // 2 + 2), fill=RED + (255,), width=1)


SKIN, SEAM = (236, 214, 178), (128, 40, 52)
s = Skin(176, 160)
grain(s.img, (0, 0, 40 * S, 40 * S), HOLE, 4)
for r in range(0, 36, 6):                              # a passage, going back a long way
    s.d.ellipse((r + 2, r + 2, 80 - r - 3, 80 - r - 3), outline=shade(HOLE, 10 - r // 3))
disc(s.img, 20 * S, 20 * S, 19 * S)
x0, y0, w, h = 80 * S, 0, 36 * S, 36 * S               # the cushion's front: unbleached felt, and a mouth that has been sewn up and has torn
grain(s.img, (x0, y0, w, h), SKIN, 9)
cx = x0 + w // 2
for k in range(-3, 4):                                 # puckers
    s.d.line((cx + k * 10, y0 + 4, cx + k * 7, y0 + 13), fill=shade(SKIN, -34))
s.d.line((x0 + 9, y0 + 14, x0 + 26, y0 + 9), fill=INK + (255,), width=2)
s.d.line((x0 + w - 27, y0 + 5, x0 + w - 8, y0 + 13), fill=INK + (255,), width=2)
mouth = [(cx - 27, y0 + 38), (cx - 14, y0 + 43), (cx, y0 + 44), (cx + 14, y0 + 43), (cx + 27, y0 + 38), (cx + 21, y0 + 54), (cx + 9, y0 + 64), (cx - 9, y0 + 64), (cx - 21, y0 + 54)]
s.d.polygon(mouth, fill=HOLE + (255,), outline=SEAM + (255,))
for k in range(8):                                     # clothes-peg teeth
    tx, top = cx - 22 + k * 6, y0 + 41 + (2 if 1 < k < 6 else 0)
    s.d.rectangle((tx, top, tx + 3, top + (7, 9, 8, 11, 9, 10, 8, 7)[k]), fill=(246, 232, 196, 255), outline=(170, 146, 110, 255))
    if 0 < k < 7:
        s.d.rectangle((tx - 1, y0 + 55 - abs(2 * k - 7), tx + 2, y0 + 62 - abs(2 * k - 7)), fill=(232, 214, 176, 255), outline=(170, 146, 110, 255))
for k in range(6):                                     # threads across the corners
    for side in (-1, 1):
        tx = cx + side * (28 - k * 2)
        if k < 3:
            s.d.line((tx, y0 + 34 + k * 2, tx - side * 3, y0 + 50 + k), fill=SEAM + (255,))
for a in range(0, 360, 12):                            # stitched round the edge
    p, q = math.radians(a), math.radians(a + 6)
    s.d.line((cx + 32 * math.cos(p), y0 + 36 + 32 * math.sin(p), cx + 32 * math.cos(q), y0 + 36 + 32 * math.sin(q)), fill=SEAM + (255,), width=2)
for y in range(h):
    for x in range(w):
        if math.hypot(x + .5 - w / 2, y + .5 - h / 2) > w / 2 - 0.5:
            s.img.putpixel((x0 + x, y0 + y), (0, 0, 0, 0))
s.box(84, 40, 34, 20, 8, shade(SKIN, -18)[:3], 8)
s.box(84, 68, 20, 34, 8, shade(SKIN, -18)[:3], 8)
s.box(0, 82, 28, 28, 8, shade(SKIN, -18)[:3], 8)
button(s.d, s.box(140, 68, 9, 9, 2, (60, 44, 66), 4)["front"], (28, 22, 34), (120, 104, 130))
button(s.d, s.box(140, 80, 11, 11, 2, (190, 60, 70), 4)["front"], (150, 36, 50), (232, 120, 120))
save(s.img, "textures/entity/wrong_house.png")

s = Skin(96, 48)                                       # the door in two halves, pale so the game can tint it; plywood on the back
for u, left in ((0, True), (42, False)):
    f = s.box(u, 0, 20, 40, 1, (246, 244, 240), 5)
    for face in ("front", "back"):
        x0, y0, w, h = f[face]
        if face == "back":
            grain(s.img, (x0, y0, w, h), PLY, 5)
        else:
            for k in range(6, h, 16):
                s.d.line((x0, y0 + k, x0 + w, y0 + k), fill=(214, 210, 204, 255))
            if not left:
                s.d.ellipse((x0 + 3, y0 + h // 2 - 4, x0 + 11, y0 + h // 2 + 4), fill=(255, 226, 120, 255), outline=(170, 130, 60, 255))
        hinge = x0 if left == (face == "front") else x0 + w      # the straight edge is the split; the round one is the hinge side
        mid = x0 + w if left == (face == "front") else x0
        for y in range(h):
            for x in range(w):
                if math.hypot(x0 + x + .5 - mid, y + .5 - h / 2) > 19 * S:
                    s.img.putpixel((x0 + x, y0 + y), (0, 0, 0, 0))
    for face in ("top", "bottom", "left", "right"):    # the sheet is round, so its square edges aren't there
        x0, y0, w, h = f[face]
        s.d.rectangle((x0, y0, x0 + w - 1, y0 + h - 1), fill=(0, 0, 0, 0))
save(s.img, "textures/entity/wrong_house_door.png")

s = Skin(96, 208)                                      # the sun, with its mouth open
f = s.box(0, 0, 40, 40, 2, (255, 214, 64), 5)
for face in ("top", "bottom", "left", "right"):
    x0, y0, w, h = f[face]
    s.d.rectangle((x0, y0, x0 + w - 1, y0 + h - 1), fill=(0, 0, 0, 0))
x0, y0, w, h = f["back"]
grain(s.img, (x0, y0, w, h), PLY, 6)
fx, fy, w, h = f["front"]
cx, cy = fx + w // 2, fy + h // 2
for y in range(h):
    for x in range(w):
        if math.hypot(x + .5 - w / 2, y + .5 - h / 2) > 28:
            s.img.putpixel((fx + x, fy + y), shade((255, 150, 56), rng.randint(-6, 6)))
s.d.ellipse((cx - 28, cy - 28, cx + 27, cy + 27), outline=(214, 120, 40, 255))
for side in (-1, 1):                                   # the same eyes, looking down now
    ex = cx + side * 10
    s.d.ellipse((ex - 6, cy - 21, ex + 5, cy - 5), fill=(255, 250, 234, 255), outline=INK + (255,), width=1)
    s.d.ellipse((ex - 3, cy - 13, ex + 2, cy - 6), fill=INK + (255,))
s.d.ellipse((cx - 20, cy - 3, cx + 19, cy + 25), fill=(58, 12, 22, 255), outline=INK + (255,), width=2)
s.d.ellipse((cx - 11, cy + 12, cx + 10, cy + 24), fill=(206, 62, 78, 255))
for k in range(7):                                     # plywood teeth, sawn by hand
    tx = cx - 17 + k * 5
    top = cy + round(11 - math.sqrt(max(0, 1 - ((tx + 2 - cx) / 20) ** 2)) * 13)
    s.d.polygon(((tx, top), (tx + 4, top), (tx + 2, top + (6, 8, 7, 9, 7, 8, 6)[k])), fill=(244, 222, 170, 255), outline=(150, 110, 60, 255))
for k in range(3):                                     # paint cracks
    s.d.line((cx - 26 + k * 24, cy - 24 + k * 3, cx - 22 + k * 22, cy - 14 + k * 2), fill=(206, 150, 40, 255))
rays = lambda d_, a_: d_ <= (38 if round(a_ / (math.pi / 12)) % 2 == 0 else 28.5)
for ox in (fx, x0):
    disc(s.img, ox + w // 2, fy + h // 2, 40, rays)
f = s.box(88, 0, 1, 200, 1, (206, 170, 110), 8)
for x0, y0, w, h in f.values():
    for y in range(y0, y0 + h, 4):
        s.d.line((x0, y, x0 + w - 1, y + 1), fill=(150, 116, 66, 255))
save(s.img, "textures/entity/falling_sun.png")

S = 4
s = Skin(64, 96)                                       # the arm again, and a cold pudding for it to come out of
s.img.paste(Image.open(A + "textures/entity/felt_arm.png"), (0, 0))
COLD, COLD_SAUCE = (168, 172, 120), (74, 70, 58)
s.box(0, 64, 10, 1, 10, (236, 244, 250), 3)
for u, v, w, h, d_ in ((0, 75, 8, 3, 8), (32, 75, 5, 2, 6)):
    f = s.box(u, v, w, h, d_, COLD, 10)
    grain(s.img, f["top"], COLD_SAUCE, 10)
    for face in ("front", "back", "left", "right"):
        x0, y0, fw, fh = f[face]
        for x in range(fw):
            grain(s.img, (x0 + x, y0, 1, 2 + (x * 5 % 7) // 2), COLD_SAUCE, 8)
s.box(56, 64, 1, 8, 1, (150, 156, 164), 6)
save(s.img, "textures/entity/pudding_hand.png")

s = Skin(64, 32)                                       # the mail cap
f = s.box(0, 0, 9.5, 4, 9.5, TEAL, 7, CREAM)
for face in ("front", "back", "left", "right"):
    x0, y0, w, h = f[face]
    s.d.rectangle((x0, y0 + h - 5, x0 + w - 1, y0 + h - 1), fill=(44, 112, 112, 255))
s.box(0, 14, 9, 0.7, 4, (44, 112, 112), 5)
x0, y0, w, h = s.box(28, 14, 3, 3, 0.6, (240, 196, 84), 4)["front"]
s.d.rectangle((x0 + 2, y0 + 4, x0 + w - 3, y0 + h - 4), fill=CREAM + (255,), outline=(150, 110, 40, 255))
save(s.img, "textures/entity/mail_cap.png")

# ---------------------------------------------------------------- the other three errands: blocks
light = tile((255, 74, 62), 4)
d = ImageDraw.Draw(light)
d.rectangle((0, 0, 15, 15), outline=(96, 26, 34, 255))
d.ellipse((2, 2, 13, 13), fill=(255, 112, 92, 255)); d.ellipse((5, 5, 9, 9), fill=(255, 206, 186, 255))
shaded("red_light", light)
door = tile((92, 38, 48), 4)
d = ImageDraw.Draw(door)
for y in (0, 8):                                       # riveted plates
    d.line((0, y, 15, y), fill=(58, 22, 32, 255)); d.line((0, y + 1, 15, y + 1), fill=(126, 60, 68, 255))
    for x in (2, 7, 13):
        d.point((x, y + 4), fill=(196, 150, 120, 255)); d.point((x, y + 5), fill=(54, 20, 28, 255))
shaded("stage_door", door)
socket = tile((104, 104, 124), 4)
d = ImageDraw.Draw(socket)
d.rectangle((0, 0, 15, 15), outline=(70, 68, 88, 255))
d.rectangle((4, 2, 11, 13), fill=(26, 20, 32, 255), outline=(214, 160, 64, 255))
d.rectangle((6, 3, 9, 4), fill=(255, 214, 110, 255)); d.rectangle((6, 11, 9, 12), fill=(255, 214, 110, 255))
d.point((7, 7), fill=(255, 74, 62, 255)); d.point((8, 8), fill=(255, 74, 62, 255))
shaded("fuse_socket", socket)

save(tile((92, 72, 40), 12), "textures/block/smudge.png")
SPLOTCH = ((4, 5, 12, 11), (6, 3, 10, 13), (2, 7, 5, 9), (11, 10, 14, 12), (3, 11, 5, 13), (10, 2, 12, 4))
write_json("models/block/smudge.json", {"textures": {"dirt": "merrydeep:block/smudge", "particle": "merrydeep:block/smudge"},
                                        "elements": [element(15.6 - 0.1 * i, y0, z0, 16, y1, z1, "dirt") for i, (z0, y0, z1, y1) in enumerate(SPLOTCH)]})
write_json("blockstates/smudge.json", {"variants": {"": {"model": "merrydeep:block/smudge"}}})

felt = lambda *names: {n: f"merrydeep:block/felt_{n}" for n in names}
WIGS = {
    # the Lighthouse: a striped beehive with the lamp still in it
    "wig_lighthouse": (felt("red", "white", "yellow", "black"), [
        element(3, 0, 3, 13, 3, 13, "red"), element(4, 3, 4, 12, 6, 12, "white"), element(4.5, 6, 4.5, 11.5, 9, 11.5, "red"),
        element(5, 9, 5, 11, 11, 11, "white"), element(4, 11, 4, 12, 12, 12, "black"), element(6, 12, 6, 10, 15, 10, "yellow"), element(5, 15, 5, 11, 16, 11, "red")]),
    # the Spill: supposed to look like that
    "wig_spill": (felt("purple", "magenta", "black"), [
        element(3, 4, 3, 13, 9, 13, "purple"), element(5, 9, 4, 11, 10, 12, "magenta"), element(2, 1, 5, 4, 7, 9, "purple"), element(12, 0, 6, 14, 7, 11, "magenta"),
        element(4, 0, 12, 7, 6, 14, "purple"), element(9, 1, 12, 12, 5, 15, "magenta"), element(1, 0, 1, 7, 0.6, 6, "purple"), element(8, 0, 1, 14, 0.4, 5, "magenta"),
        element(6, 0.2, 2, 8, 6, 4, "purple"), element(5, 0, 5, 11, 4, 11, "black")]),
    # the Wedding Cake: three tiers and a cherry
    "wig_wedding_cake": (felt("pink", "white", "red"), [
        element(2, 0, 2, 14, 4, 14, "pink"), element(1.5, 4, 1.5, 14.5, 5, 14.5, "white"), element(4, 5, 4, 12, 8, 12, "pink"), element(3.5, 8, 3.5, 12.5, 9, 12.5, "white"),
        element(6, 9, 6, 10, 12, 10, "pink"), element(5.5, 12, 5.5, 10.5, 13, 10.5, "white"), element(7, 13, 7, 9, 15, 9, "red")])}
for name, (textures, elements) in WIGS.items():
    write_json(f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {**textures, "particle": next(iter(textures.values()))}, "elements": elements})
    write_json(f"blockstates/{name}.json", {"variants": {"": {"model": f"merrydeep:block/{name}"}}})
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"merrydeep:block/{name}"}})

# ---------------------------------------------------------------- and what they pay with
BRASS, BRASS_DARK = (240, 196, 84), (168, 120, 44)
scissors = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(scissors)
for k in range(9):                                     # open wide
    d.line((7 - k // 3, 9 - k, 8 - k // 3, 9 - k), fill=(214, 224, 234, 255) if k % 8 else (255, 255, 255, 255))
    d.line((7 + k * 2 // 3, 9 - k, 8 + k * 2 // 3, 9 - k), fill=(170, 184, 200, 255))
d.ellipse((1, 9, 7, 15), outline=(222, 96, 204, 255), width=2); d.ellipse((8, 9, 14, 15), outline=(222, 96, 204, 255), width=2)
d.rectangle((7, 8, 8, 9), fill=BRASS + (255,))
save(scissors, "textures/item/set_scissors.png")

stopped = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(stopped)
d.ellipse((2, 1, 6, 5), fill=BRASS + (255,), outline=BRASS_DARK + (255,)); d.ellipse((9, 1, 13, 5), fill=BRASS + (255,), outline=BRASS_DARK + (255,))
d.line((3, 14, 5, 12), fill=BRASS_DARK + (255,), width=2); d.line((12, 14, 10, 12), fill=BRASS_DARK + (255,), width=2)
d.ellipse((1, 3, 14, 14), fill=(255, 249, 234, 255), outline=(80, 172, 104, 255), width=2)
d.line((7, 8, 7, 5), fill=INK + (255,)); d.line((7, 8, 7, 11), fill=INK + (255,))       # six o'clock
d.line((9, 5, 11, 8), fill=(150, 160, 180, 255)); d.line((11, 8, 10, 10), fill=(150, 160, 180, 255))   # punched
save(stopped, "textures/item/stopped_clock.png")

lamp = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(lamp)
for k in range(8):                                     # a little sun on a stand
    a = k * math.pi / 4
    d.line((7.5, 6, 7.5 + 7 * math.cos(a), 6 + 6.4 * math.sin(a)), fill=(255, 158, 66, 255), width=1)
d.ellipse((3, 2, 12, 11), fill=(255, 220, 78, 255), outline=(255, 158, 66, 255))
d.point((6, 5), fill=INK + (255,)); d.point((9, 5), fill=INK + (255,)); d.line((6, 8, 9, 8), fill=INK + (255,)); d.point((5, 7), fill=INK + (255,)); d.point((10, 7), fill=INK + (255,))
d.rectangle((7, 11, 8, 13), fill=BRASS_DARK + (255,)); d.rectangle((4, 14, 11, 15), fill=BRASS + (255,))
save(lamp, "textures/item/sun_lamp.png")
for name in ("set_scissors", "stopped_clock", "sun_lamp"):
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"merrydeep:item/{name}"}})
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"merrydeep:item/{name}"}})

wig = Image.new("RGBA", (16, 16), (0, 0, 0, 0))        # the Lighthouse, flat, for the title card
d = ImageDraw.Draw(wig)
for y0, y1, half, c in ((1, 1, 2, RED), (2, 4, 1, BUTTER), (5, 5, 3, INK), (6, 7, 2, WHITE), (8, 9, 3, RED), (10, 11, 4, WHITE), (12, 14, 5, RED)):
    d.rectangle((8 - half, y0, 7 + half, y1), fill=c + (255,))
for m, picture in (("big_hair_day", wig), ("wrong_oclock", stopped), ("sunny_forever", lamp)):
    c = bare.copy()
    c.alpha_composite(picture.resize((32, 32), Image.NEAREST), (112, 102))
    d = ImageDraw.Draw(c)
    for x, y in ((40, 14), (206, 14), (60, 110), (184, 110)):
        d.ellipse((x, y, x + 12, y + 12), outline=TEAL + (255,), width=2)
        d.ellipse((x + 14, y + 8, x + 19, y + 13), outline=TEAL + (255,), width=1)
    save(c, f"textures/gui/title_card_{m}.png")

# ---------------------------------------------------------------- the rest of the cast


def eye(d, x, y, w, h, look=(0, 0), lid=None):
    """A felt eye: white, ink pupil, a glint, and maybe a painted lid."""
    d.ellipse((x, y, x + w, y + h), fill=(255, 250, 238, 255), outline=INK + (255,))
    px, py = x + w // 2 + look[0], y + h // 2 + look[1]
    d.ellipse((px - w // 5, py - h // 4, px + w // 5, py + h // 4), fill=INK + (255,))
    d.point((px - 1, py - h // 6), fill=WHITE + (255,))
    if lid:
        d.pieslice((x, y, x + w, y + h), 180, 360, fill=lid + (255,), outline=INK + (255,))


def bands(s, f, color, every, thick, faces=("front", "back", "left", "right"), slope=0):
    """Stripes round a box, sloping if asked."""
    for n, face in enumerate(faces):
        x0, y0, w, h = f[face]
        for y in range(h):
            for x in range(w):
                if (y + int(x * slope)) % every < thick:
                    s.img.putpixel((x0 + x, y0 + y), shade(color, rng.randint(-7, 7)))


CORAL, MAGENTA, PLUM = (255, 138, 120), (222, 96, 204), (120, 62, 132)
s = Skin(128, 48)                                      # Coco Plume
f = s.box(0, 0, 10, 16, 10, (255, 246, 226), 6)
bands(s, f, MAGENTA, 16, 7, slope=0.4)
f = s.box(40, 0, 12, 2, 12, (150, 104, 222), 6, CREAM)
s.box(88, 0, 5, 10, 5, CORAL, 7)
x0, y0, w, h = s.box(0, 26, 8, 8, 8, CORAL, 7)["front"]
for side in (0, 1):
    ex = x0 + (3 if side == 0 else w - 14)
    eye(s.d, ex, y0 + 5, 10, 13, (1 - 2 * side, 2))
    s.d.pieslice((ex, y0 + 5, ex + 10, y0 + 18), 200, 340, fill=(74, 190, 196, 255))                # eye shadow
    for k in range(3):                                                                              # lashes
        lx = ex + (k * 3 if side == 0 else 10 - k * 3)
        s.d.line((lx, y0 + 6 - k, lx + (-2 if side == 0 else 2), y0 + 2 - k), fill=INK + (255,))
s.d.ellipse((x0 + 9, y0 + 20, x0 + w - 10, y0 + 29), fill=(120, 24, 48, 255), outline=RED + (255,), width=2)   # mid-sentence
s.d.rectangle((x0 + 12, y0 + 26, x0 + w - 13, y0 + 27), fill=(255, 160, 170, 255))
for u, c, tip in ((32, MAGENTA, (255, 196, 238)), (44, (255, 158, 66), (255, 232, 150))):           # feathers
    f = s.box(u, 26, 5, 14, 1, c, 8)
    for face in ("front", "back"):
        x0, y0, w, h = f[face]
        for y in range(h):
            for x in range(w):
                t = 1 - y / h
                if (x * (1 if x < w / 2 else -1) + y) % 4 < 2:
                    s.img.putpixel((x0 + x, y0 + y), shade(tuple(int(a + (b - a) * t) for a, b in zip(c, tip)), rng.randint(-8, 8)))
        s.d.line((x0 + w // 2, y0, x0 + w // 2, y0 + h - 1), fill=shade(c, -50), width=1)
        s.d.ellipse((x0 + 5, y0 + 4, x0 + w - 6, y0 + 13), fill=tip + (255,), outline=PLUM + (255,))
        s.d.ellipse((x0 + 8, y0 + 7, x0 + w - 9, y0 + 11), fill=(74, 190, 196, 255))
s.box(56, 26, 2, 9, 2, CORAL, 7)
s.box(64, 26, 1, 2, 5, STEEL, 8)
s.box(76, 26, 1, 4, 4, (74, 190, 196), 5)
save(s.img, "textures/entity/coco_plume.png")

SHRIMP, SPOT, FIST = (72, 186, 120), (255, 158, 66), (236, 78, 84)
s = Skin(64, 48)                                       # Mr. Thimble
f = s.box(0, 0, 6, 6, 5, SHRIMP, 7)
bands(s, f, (54, 146, 128), 8, 2)
x0, y0, w, h = f["front"]
s.d.rectangle((x0 + 5, y0 + 2, x0 + w - 6, y0 + h - 1), fill=(168, 112, 70, 255), outline=(255, 249, 234, 255))   # leather apron
s.d.rectangle((x0 + 9, y0 + 13, x0 + w - 10, y0 + 19), fill=(120, 76, 48, 255))
x0, y0, w, h = s.box(22, 0, 6, 4, 5, SHRIMP, 7)["front"]
s.d.line((x0 + 3, y0 + 1, x0 + 10, y0 + 5), fill=INK + (255,), width=2); s.d.line((x0 + w - 4, y0 + 1, x0 + w - 11, y0 + 5), fill=INK + (255,), width=2)
s.d.polygon(((x0 + 3, y0 + 9), (x0 + w // 2, y0 + 6), (x0 + w - 4, y0 + 9), (x0 + w - 7, y0 + 11), (x0 + 6, y0 + 11)), fill=(255, 249, 234, 255), outline=(170, 146, 110, 255))
s.d.rectangle((x0 + 7, y0 + 12, x0 + w - 8, y0 + 15), fill=(110, 26, 40, 255)); s.d.line((x0 + 8, y0 + 13, x0 + w - 9, y0 + 13), fill=WHITE + (255,))
f = s.box(44, 0, 3, 3, 3, (150, 104, 222), 6)
x0, y0, w, h = f["front"]
s.d.rectangle((x0, y0 + 3, x0 + w - 1, y0 + 8), fill=(255, 230, 120, 255)); s.d.rectangle((x0 + 4, y0 + 4, x0 + 7, y0 + 7), fill=INK + (255,))
s.box(56, 0, 1, 2, 1, SHRIMP, 6)
s.box(0, 11, 2, 5, 2, (54, 146, 128), 7)
for x0, y0, w, h in s.box(8, 11, 4, 4, 4, FIST, 7, (255, 220, 120)).values():
    s.d.rectangle((x0 + 4, y0 + 4, x0 + 7, y0 + 6), fill=(255, 150, 130, 255))                      # shine
f = s.box(24, 11, 5, 3, 7, SHRIMP, 7)
for face in ("top", "left", "right"):
    x0, y0, w, h = f[face]
    for k in range(0, (h if face == "top" else w), 7):
        s.d.rectangle((x0, y0 + k, x0 + w - 1, y0 + k + 1) if face == "top" else (x0 + k, y0, x0 + k + 1, y0 + h - 1), fill=(54, 146, 128, 255))
x0, y0, w, h = f["top"]
for k in range(3):
    s.d.ellipse((x0 + 7, y0 + 3 + k * 8, x0 + 12, y0 + 7 + k * 8), fill=SPOT + (255,))
s.box(48, 11, 1, 4, 1, SPOT, 6)
s.box(0, 24, 7, 1, 4, SPOT, 9, RED)
f = s.box(24, 24, 4, 4, 4, STEEL, 6)                   # a thimble, what else
for face in ("front", "back", "left", "right", "top"):
    x0, y0, w, h = f[face]
    for y in range(2, h - 3, 4):
        for x in range(2 + y % 8 // 2, w, 4):
            s.d.point((x0 + x, y0 + y), fill=(130, 142, 160, 255))
    if face != "top":
        s.d.rectangle((x0, y0 + h - 3, x0 + w - 1, y0 + h - 1), fill=BRASS + (255,))
save(s.img, "textures/entity/mr_thimble.png")

GALE_SKIN, GALE_SUIT = (158, 130, 184), (226, 158, 52)
s = Skin(128, 40)                                      # Gale Flatly
f = s.box(0, 0, 20, 18, 4, GALE_SKIN, 7)
for face in ("front", "back"):
    x0, y0, w, h = f[face]
    for _ in range(16):
        x, y, r = x0 + rng.randrange(2, w - 8), y0 + rng.randrange(2, 34), rng.randint(3, 6)
        s.d.ellipse((x, y, x + r, y + r), fill=(96, 74, 122, 255))
for face in ("front", "back", "left", "right"):        # the jacket, from the chin down
    x0, y0, w, h = f[face]
    top = y0 + 46
    grain(s.img, (x0, top, w, y0 + h - top), GALE_SUIT, 6)
    s.d.line((x0, top, x0 + w - 1, top), fill=shade(GALE_SUIT, -40))
x0, y0, w, h = f["front"]
s.d.polygon(((x0 + 28, y0 + 46), (x0 + 52, y0 + 46), (x0 + 40, y0 + h - 4)), fill=(255, 249, 234, 255))         # shirt and lapels
s.d.line((x0 + 26, y0 + 46, x0 + 40, y0 + h - 2), fill=(150, 90, 30, 255), width=3); s.d.line((x0 + 54, y0 + 46, x0 + 40, y0 + h - 2), fill=(150, 90, 30, 255), width=3)
s.d.line([(x0 + 22, y0 + 38), (x0 + 34, y0 + 41), (x0 + 48, y0 + 40), (x0 + 60, y0 + 33)], fill=(70, 30, 62, 255), width=2)   # a mouth that slid round with the eyes
for a, b, c in ((40, 22, 1), (42, 62, -1)):            # and a silver mustache, waxed for broadcast
    s.d.polygon(((x0 + a, y0 + 29), (x0 + b, y0 + 24), (x0 + b + c * 3, y0 + 31), (x0 + a, y0 + 36)), fill=(228, 232, 240, 255), outline=(150, 156, 176, 255))
s.d.ellipse((x0 + 8, y0 + 30, x0 + 16, y0 + 35), fill=(206, 120, 158, 255)); s.d.ellipse((x0 + 63, y0 + 28, x0 + 71, y0 + 33), fill=(206, 120, 158, 255))
f = s.box(20, 24, 10, 3, 5, (228, 232, 240), 6)
for face in ("front", "back", "top"):
    x0, y0, w, h = f[face]
    for x in range(0, w, 5):
        s.d.line((x0 + x, y0, x0 + min(w - 1, x + 3), y0 + h - 1), fill=(176, 182, 200, 255))
for u, v, n in ((48, 0, 5), (62, 0, 4)):
    x0, y0, w, h = s.box(u, v, n, n, 2, (255, 250, 238), 3)["front"]
    s.d.rectangle((x0, y0, x0 + w - 1, y0 + 3), fill=(96, 74, 122, 255))
    s.d.ellipse((x0 + w // 2 - 3, y0 + h // 2 - 3, x0 + w // 2 + 3, y0 + h // 2 + 4), fill=(240, 170, 50, 255), outline=INK + (255,))
    s.d.rectangle((x0 + w // 2 - 1, y0 + h // 2 - 1, x0 + w // 2 + 1, y0 + h // 2 + 1), fill=INK + (255,))
s.box(0, 24, 3, 7, 1, (108, 200, 170), 6, (255, 249, 234))
s.box(8, 24, 3, 4, 3, (48, 42, 60), 5)
f = s.box(48, 8, 5, 8, 1, GALE_SKIN, 7)
for face in ("front", "back"):
    x0, y0, w, h = f[face]
    for x in range(2, w, 5):
        s.d.line((x0 + x, y0, x0 + x, y0 + h - 1), fill=(96, 74, 122, 255))
s.box(84, 8, 1, 12, 1, (96, 74, 122), 6)
save(s.img, "textures/entity/gale_flatly.png")

for i, (coat, trim) in enumerate(((( 158, 204, 104), (255, 160, 192)), ((108, 178, 226), (255, 220, 78)), ((240, 150, 150), (250, 240, 214)))):
    s = Skin(128, 64)                                  # the three ladies, and all three wigs
    f = s.box(0, 0, 12, 11, 10, coat, 8, trim)
    x0, y0, w, h = f["front"]
    for y in range(8, h - 4, 10):
        for x in range(6 + y % 20 // 2, w - 6, 12):
            s.d.ellipse((x0 + x, y0 + y, x0 + x + 4, y0 + y + 4), fill=trim + (255,))
    s.d.rectangle((x0 + 8, y0 + 18, x0 + w - 9, y0 + 21), fill=(200, 160, 110, 255))                 # a handbag, held very tight
    s.d.rectangle((x0 + 14, y0 + 21, x0 + w - 15, y0 + 35), fill=(150, 60, 70, 255), outline=(90, 30, 44, 255)); s.d.rectangle((x0 + 22, y0 + 20, x0 + 25, y0 + 23), fill=BRASS + (255,))
    x0, y0, w, h = s.box(44, 0, 8, 8, 8, (250, 226, 196), 6)["front"]
    for side in (0, 1):                                                                              # eyes shut, sewn shut
        ex = x0 + (4 if side == 0 else w - 13)
        s.d.arc((ex, y0 + 8, ex + 8, y0 + 16), 0, 180, fill=INK + (255,), width=1)
        for k in range(3):
            s.d.line((ex + 1 + k * 3, y0 + 15, ex + k * 3 + (0 if k == 1 else k - 1), y0 + 18), fill=INK + (255,))
        s.d.ellipse((ex, y0 + 19, ex + 7, y0 + 23), fill=(255, 170, 170, 255))
    s.d.arc((x0 + 9, y0 + 17, x0 + w - 10, y0 + 27), 20, 160, fill=RED + (255,), width=2)
    for k in range(4):
        s.d.line((x0 + 11 + k * 3, y0 + 23 + (k in (1, 2)), x0 + 11 + k * 3, y0 + 27 + (k in (1, 2))), fill=(110, 30, 44, 255))
    s.box(76, 0, 6, 2, 6, (252, 250, 244), 14)
    s.box(100, 0, 3, 7, 3, coat, 8)
    for u, v, w, h, d_, c in ((0, 21, 9, 5, 9, RED), (36, 21, 6, 5, 6, (255, 249, 234)), (60, 21, 4, 5, 4, (255, 220, 78)),
                              (0, 36, 11, 4, 11, (150, 104, 222)), (44, 36, 4, 7, 2, (150, 104, 222)), (44, 45, 3, 4, 2, MAGENTA),
                              (56, 36, 10, 5, 10, (255, 160, 192)), (96, 21, 7, 4, 7, (255, 160, 192)), (0, 51, 4, 4, 4, (255, 160, 192))):
        f = s.box(u, v, w, h, d_, c, 9)
        if c == (255, 160, 192) or c == RED:                                                         # icing, or the next stripe
            for face in ("front", "back", "left", "right"):
                fx, fy, fw, fh = f[face]
                for x in range(fw):
                    grain(s.img, (fx + x, fy, 1, 4 + (x % 8 in (2, 3, 4)) * 3 if c != RED else 3), (255, 249, 234), 5)
    save(s.img, f"textures/entity/customer_{i}.png")

s = Skin(64, 32)                                       # a runaway clock, terrified
f = s.box(0, 0, 10, 10, 4, (255, 176, 60), 6)
x0, y0, w, h = f["front"]
s.d.ellipse((x0 + 3, y0 + 3, x0 + w - 4, y0 + h - 4), fill=(255, 250, 238, 255), outline=(190, 100, 40, 255), width=2)
for k in range(12):
    a = k * math.pi / 6
    s.d.point((x0 + w / 2 + 14 * math.cos(a), y0 + h / 2 + 14 * math.sin(a)), fill=INK + (255,))
eye(s.d, x0 + 9, y0 + 10, 9, 10, (-1, 0)); eye(s.d, x0 + 21, y0 + 10, 9, 10, (1, 0))
s.d.ellipse((x0 + 15, y0 + 23, x0 + 24, y0 + 31), fill=(120, 30, 44, 255), outline=INK + (255,))
s.d.ellipse((x0 + 32, y0 + 8, x0 + 35, y0 + 13), fill=(110, 200, 240, 255))                         # sweat
x0, y0, w, h = f["back"]
s.d.ellipse((x0 + 12, y0 + 14, x0 + 27, y0 + 29), fill=BRASS + (255,), outline=BRASS_DARK + (255,), width=2)
s.box(28, 0, 4, 3, 4, BRASS, 8)
s.box(44, 0, 1, 3, 1, RED, 6)
s.box(28, 8, 2, 4, 2, INK, 5)
s.box(36, 8, 3, 1, 4, RED, 6)
s.box(50, 8, 1, 4, 1, INK, 5)
save(s.img, "textures/entity/runaway_clock.png")

OLD_TEAL, GRAY_FELT = (70, 122, 124), (176, 170, 160)
s = Skin(64, 64)                                       # the last mail carrier: the uniform, washed out, and nobody's face
x0, y0, w, h = s.box(0, 0, 7, 8, 7, GRAY_FELT, 10)["front"]
for ex in (x0 + 4, x0 + 16):
    s.d.line((ex, y0 + 9, ex + 7, y0 + 16), fill=INK + (255,), width=2); s.d.line((ex + 7, y0 + 9, ex, y0 + 16), fill=INK + (255,), width=2)
s.d.line((x0 + 4, y0 + 24, x0 + w - 5, y0 + 24), fill=(80, 24, 36, 255), width=2)
for k in range(6):
    s.d.line((x0 + 5 + k * 3, y0 + 21, x0 + 6 + k * 3, y0 + 28), fill=(80, 24, 36, 255))
f = s.box(28, 0, 8, 3, 8, OLD_TEAL, 8, GRAY_FELT)
x0, y0, w, h = f["front"]
s.d.rectangle((x0 + 12, y0 + 2, x0 + 19, y0 + 9), fill=BRASS_DARK + (255,), outline=(96, 70, 30, 255))
s.box(0, 15, 8, 1, 3, (44, 70, 74), 6)
f = s.box(0, 20, 9, 15, 5, OLD_TEAL, 9, GRAY_FELT)
x0, y0, w, h = f["front"]
s.d.line((x0 + w // 2, y0, x0 + w // 2, y0 + h - 1), fill=(44, 70, 74, 255), width=2)
for k in range(4):
    s.d.ellipse((x0 + w // 2 + 3, y0 + 6 + k * 14, x0 + w // 2 + 6, y0 + 9 + k * 14), fill=BRASS_DARK + (255,))
s.d.line((x0 + 1, y0 + 2, x0 + w - 3, y0 + 40), fill=(120, 82, 52, 255), width=4)                   # the strap
s.d.polygon(((x0 + 4, y0 + h - 14), (x0 + 11, y0 + h - 17), (x0 + 9, y0 + h - 3), (x0 + 5, y0 + h - 5)), fill=(252, 250, 244, 255))   # coming unstuffed
f = s.box(28, 20, 3, 17, 3, OLD_TEAL, 9)
for face in ("front", "back", "left", "right"):
    x0, y0, w, h = f[face]
    grain(s.img, (x0, y0 + h - 14, w, 14), GRAY_FELT, 10)
f = s.box(40, 20, 4, 11, 4, (58, 60, 76), 8)
for face in ("front", "back", "left", "right"):
    x0, y0, w, h = f[face]
    grain(s.img, (x0, y0 + h - 9, w, 9), (40, 32, 40), 6)
f = s.box(0, 42, 3, 7, 6, (142, 98, 62), 8, CREAM)
x0, y0, w, h = f["left"]
s.d.rectangle((x0 + 3, y0 + 3, x0 + w - 4, y0 + 13), fill=HOLE + (255,))                            # open, and empty
save(s.img, "textures/entity/last_carrier.png")

s = Skin(64, 64)                                       # what's on the ropes, with the sun's smile on
f = s.box(0, 0, 14, 14, 2, (255, 220, 78), 6)
for face in ("top", "bottom", "left", "right"):
    x0, y0, w, h = f[face]
    s.d.rectangle((x0, y0, x0 + w - 1, y0 + h - 1), fill=(0, 0, 0, 0))
x0, y0, w, h = f["back"]
grain(s.img, (x0, y0, w, h), PLY, 6)
fx, fy, w, h = f["front"]
cx, cy = fx + w // 2, fy + h // 2                      # it hangs upside down, but it holds the face the right way up
for side in (-1, 1):
    s.d.ellipse((cx + side * 10 - 5, cy - 14, cx + side * 10 + 4, cy - 1), fill=HOLE + (255,), outline=(190, 120, 40, 255))
    s.d.rectangle((cx + side * 10 - 1, cy - 8, cx + side * 10, cy - 7), fill=(255, 74, 62, 255))    # something behind the holes
    s.d.ellipse((cx + side * 19 - 4, cy - 1, cx + side * 19 + 3, cy + 5), fill=(255, 160, 192, 255))
s.d.chord((cx - 20, cy - 14, cx + 19, cy + 22), 12, 168, fill=HOLE + (255,), outline=(190, 120, 40, 255))
for k in range(9):
    s.d.line((cx - 15 + k * 4, cy + 7, cx - 15 + k * 4, cy + 12 + (k % 3)), fill=(250, 240, 214, 255), width=2)
for ox in (fx, x0):
    for y in range(h):
        for x in range(w):
            if math.hypot(x + .5 - w / 2, y + .5 - h / 2) > w / 2:
                s.img.putpixel((ox + x, fy + y), (0, 0, 0, 0))
DARK = (62, 48, 74)
s.box(32, 0, 5, 14, 4, DARK, 8, (110, 88, 128))
f = s.box(0, 24, 12, 2, 2, DARK, 9)
bands(s, f, (86, 66, 100), 8, 2, ("front", "back", "top", "bottom"), 0)
s.box(0, 18, 3, 3, 1, (250, 232, 206), 6)
for x0, y0, w, h in s.box(60, 0, 1, 60, 1, (206, 170, 110), 8).values():
    for y in range(y0, y0 + h, 4):
        s.d.line((x0, y, x0 + w - 1, y + 1), fill=(150, 116, 66, 255))
save(s.img, "textures/entity/rope_thing.png")

# ---------------------------------------------------------------- the Big Applause
jam = Image.open(A + "textures/block/fuse_socket.png").convert("RGBA")
d = ImageDraw.Draw(jam)
d.polygon(((5, 1), (12, 3), (10, 14), (3, 12)), fill=(188, 236, 232, 255), outline=(96, 140, 146, 255))   # the wrong fuse, hammered in
d.line((5, 2, 11, 4), fill=(214, 160, 64, 255), width=2); d.line((4, 11, 9, 13), fill=(214, 160, 64, 255), width=2)
for x, y in ((1, 4), (2, 9), (13, 2), (14, 11), (13, 7)):
    d.point((x, y), fill=(255, 240, 150, 255))
shaded("fuse_socket_jammed", jam)
def drum(name, skin, ring):
    img = tile(skin, 4)
    d = ImageDraw.Draw(img)
    d.rectangle((0, 0, 15, 15), outline=ring + (255,), width=2)
    d.line((5, 5, 10, 10), fill=ring + (255,)); d.line((10, 5, 5, 10), fill=ring + (255,))
    shaded(name, img)
drum("floor_drum", (206, 186, 158), (112, 74, 60))
drum("floor_drum_lit", (255, 250, 190), (255, 158, 66))
img = tile((255, 246, 250), 3)
for y in range(16):
    for x in range(16):                                # a sheen that turns pink, then blue
        k = math.sin((x + y) * math.pi / 8)
        img.putpixel((x, y), (255, int(246 + 9 * k), int(250 - 14 * min(0, k)) if k > 0 else 255, 255))
shaded("pearl", img)
save(tile((58, 48, 66), 6), "textures/block/power_cable.png")
write_json("models/block/power_cable.json", {"textures": {"cable": "merrydeep:block/power_cable", "tape": "merrydeep:block/paint_yellow", "particle": "merrydeep:block/power_cable"},
           "elements": [element(5, 0, 5, 11, 16, 11, "cable"), element(4.5, 2, 4.5, 11.5, 4, 11.5, "tape"), element(4.5, 10, 4.5, 11.5, 12, 11.5, "tape")]})
write_json("models/block/clam_seat.json", {"textures": {"tooth": "merrydeep:block/paint_white", "gum": "merrydeep:block/felt_red", "particle": "merrydeep:block/paint_white"},
           "elements": [element(1, 0, 1, 15, 6, 15, "tooth"), element(2, 6, 2, 14, 8, 14, "gum")]})
write_json("models/block/pearl_lamp.json", {"parent": "minecraft:block/block", "textures": {"pearl": "merrydeep:block/pearl", "shell": "merrydeep:block/paint_purple", "lip": "merrydeep:block/paint_white", "particle": "merrydeep:block/pearl"},
           "elements": [element(3, 0, 3, 13, 2, 13, "shell"), element(2, 2, 2, 14, 3, 14, "lip"), element(5, 3, 5, 11, 12, 11, "pearl"), element(4, 4, 4, 12, 11, 12, "pearl"),
                        element(2, 3, 13, 14, 12, 14, "shell"), element(4, 12, 13, 12, 13, 14, "lip")]})
for name in ("power_cable", "clam_seat", "pearl_lamp"):
    write_json(f"blockstates/{name}.json", {"variants": {"": {"model": f"merrydeep:block/{name}"}}})
write_json("items/pearl_lamp.json", {"model": {"type": "minecraft:model", "model": "merrydeep:block/pearl_lamp"}})

light = Image.new("RGBA", (256, 256), (0, 0, 0, 0))    # a spotlight, all in dots: see-through things wash out under water
GLOW = (255, 246, 190, 255)
for y in range(64):
    for x in range(64):
        r = math.hypot(x - 31.5, y - 31.5)
        if r < 31 and (r > 28 or (x + y) % 2 == 0 or r < 6):
            for ox in (64, 128):
                light.putpixel((ox + x, y), GLOW if r <= 28 else (255, 226, 110, 255))
for y in range(160):
    half = 5 + 26 * y / 160
    for x in range(64):
        if abs(x - 31.5) < half and x % 4 == (y // 2 % 2) * 2 and y % 2 == 0:
            for ox in (0, 64):
                light.putpixel((ox + x, 64 + y), GLOW)
save(light, "textures/entity/spotlight.png")

c = Image.new("RGBA", (W, H))                          # the credits: the same card, with room for everybody
c.paste(bare, (0, 0))
d = ImageDraw.Draw(c)
d.rounded_rectangle((26, 12, W - 27, H - 13), 14, fill=(255, 250, 234, 255), outline=(92, 200, 192, 255), width=2)
save(c, "textures/gui/title_card_credits.png")

# The same four faces once nobody's telling them to smile. Drawn over the finished ones, at four texels to a unit.
S = 4
def unsmile(name, *marks):
    img = Image.open(A + f"textures/entity/{name}.png").convert("RGBA")
    d = ImageDraw.Draw(img)
    for kind, box, color in marks:
        box = tuple(int(n) for n in box)
        d.rectangle(box, fill=color + (255,)) if kind == "patch" else d.line(box, fill=color + (255,), width=2)
    save(img, f"textures/entity/{name}_off.png")

mx, my = (46 + 4) * S, (52 + 4) * S
unsmile("nan_dollop", ("patch", (mx + 5, my + 8, mx + 34, my + 18), (192, 182, 212)), ("line", (mx + 13, my + 13, mx + 26, my + 13), INK))
mx, my = 8 * S, (26 + 8) * S
unsmile("coco_plume", ("patch", (mx + 8, my + 19, mx + 23, my + 30), CORAL), ("line", (mx + 12, my + 25, mx + 19, my + 25), (170, 50, 70)))
mx, my = (22 + 5) * S, 5 * S
unsmile("mr_thimble", ("patch", (mx + 1, my, mx + 22, my + 5), SHRIMP), ("patch", (mx + 9, my + 5, mx + 11, my + 6), SHRIMP), ("line", (mx + 3, my + 4, mx + 9, my + 4), INK), ("line", (mx + 14, my + 4, mx + 20, my + 4), INK),
        ("patch", (mx + 7, my + 12, mx + 16, my + 15), SHRIMP), ("line", (mx + 9, my + 13, mx + 14, my + 13), (110, 26, 40)))
mx, my = 4 * S, 4 * S
unsmile("gale_flatly", ("patch", (mx + 21, my + 37, mx + 61, my + 43), GALE_SKIN), ("patch", (mx + 53, my + 34, mx + 62, my + 38), GALE_SKIN), ("line", (mx + 34, my + 40, mx + 48, my + 40), (70, 30, 62)))

# ---------------------------------------------------------------- behind the set
note = tile(CREAM, 3)
d = ImageDraw.Draw(note)
d.rectangle((3, 8, 12, 15), fill=CREAM + (255,), outline=(170, 146, 110, 255))
d.line((3, 8, 7, 12), fill=(170, 146, 110, 255)); d.line((12, 8, 8, 12), fill=(170, 146, 110, 255))
d.rectangle((7, 11, 8, 12), fill=(74, 190, 196, 255))
save(note, "textures/block/lost_letter.png")
write_json("models/block/lost_letter.json", {"textures": {"paper": "merrydeep:block/lost_letter", "particle": "merrydeep:block/lost_letter"},
           "elements": [{**element(3, 0, 7.6, 13, 8, 8.4, "paper"), "rotation": {"origin": [8, 0, 8], "axis": "x", "angle": -22.5}}]})
write_json("blockstates/lost_letter.json", {"variants": {"": {"model": "merrydeep:block/lost_letter"}}})
gap = Image.open(A + "textures/block/plywood.png").convert("RGBA")
d = ImageDraw.Draw(gap)
d.rectangle((1, 7, 14, 9), fill=HOLE + (255,)); d.line((1, 6, 14, 6), fill=(120, 86, 50, 255)); d.line((1, 10, 14, 10), fill=(232, 206, 158, 255))
d.point((5, 8), fill=(255, 236, 160, 255)); d.point((9, 8), fill=(255, 236, 160, 255))                 # somebody's in
for x, y in ((3, 12), (4, 13), (5, 12), (4, 12), (4, 14)):                                              # an arrow, scratched the wrong way up
    d.point((x, y - 10), fill=(110, 74, 40, 255))
shaded("mail_gap", gap)
way_out = tile((52, 128, 92), 4)
d = ImageDraw.Draw(way_out)
d.rectangle((0, 0, 15, 15), outline=(34, 88, 66, 255)); d.rectangle((1, 7, 14, 9), fill=(214, 224, 234, 255), outline=(120, 134, 150, 255))
shaded("emergency_door", way_out)
sign = tile((30, 150, 84), 3)
d = ImageDraw.Draw(sign)
for k, glyph in enumerate(("111100110100111", "101101010101101", "111010010010111", "111010010010010")):
    for i, on in enumerate(glyph):
        if on == "1":
            d.point((k * 4 + i % 3, 5 + i // 3), fill=(240, 255, 244, 255))
shaded("exit_sign", sign)

S = 4
DEEP, DEEP_DARK, HAT, RUBBER = (136, 150, 204), (96, 104, 156), (255, 196, 66), (92, 176, 120)
s = Skin(128, 64)                                      # Wick
f = s.box(0, 0, 14, 12, 12, DEEP, 8, DEEP_DARK)
for face in ("left", "right", "back", "top"):          # freckles, that would glow if anyone asked
    x0, y0, w, h = f[face]
    for _ in range(9):
        x, y = x0 + rng.randrange(3, w - 4), y0 + rng.randrange(3, h - 4)
        s.d.rectangle((x, y, x + 1, y + 1), fill=(132, 214, 220, 255))
x0, y0, w, h = f["front"]
for side in (0, 1):                                    # big eyes, looking at the floor
    ex = x0 + (5 if side == 0 else w - 25)
    s.d.ellipse((ex, y0 + 5, ex + 19, y0 + 25), fill=(250, 248, 236, 255), outline=INK + (255,))
    s.d.ellipse((ex + 6, y0 + 13, ex + 14, y0 + 23), fill=INK + (255,)); s.d.rectangle((ex + 8, y0 + 15, ex + 9, y0 + 16), fill=WHITE + (255,))
    s.d.line((ex + 1 + (0 if side else 2), y0 + 3 - (2 if side == 0 else -1) + (3 if side == 0 else -1), ex + 17, y0 + (1 if side == 0 else 4)), fill=INK + (255,), width=2)    # worried
    s.d.ellipse((ex + 6 - 9 + side * 18, y0 + 26, ex + 12 - 9 + side * 18, y0 + 29), fill=(150, 120, 170, 255))
f = s.box(0, 24, 13, 4, 9, DEEP_DARK, 7)
grain(s.img, f["top"], (120, 56, 84), 6)
s.box(44, 24, 1, 2, 1, (250, 240, 214), 5)
f = s.box(52, 0, 10, 4, 10, HAT, 5)
x0, y0, w, h = f["front"]
s.d.polygon(((x0 + 21, y0 + 2), (x0 + 15, y0 + 8), (x0 + 19, y0 + 8), (x0 + 17, y0 + 14), (x0 + 24, y0 + 6), (x0 + 20, y0 + 6)), fill=INK + (255,))    # a bolt
s.box(52, 14, 12, 1, 12, HAT, 5)
s.box(92, 0, 1, 9, 1, DEEP_DARK, 5)
f = s.box(96, 0, 4, 5, 4, (255, 246, 190), 3)
for face in ("front", "back", "left", "right"):
    x0, y0, w, h = f[face]
    s.d.line((x0 + 5, y0 + 2, x0 + 7, y0 + 10), fill=(255, 158, 66, 255)); s.d.line((x0 + 10, y0 + 2, x0 + 8, y0 + 10), fill=(255, 158, 66, 255))
s.box(96, 9, 3, 1, 3, (170, 178, 188), 5)
s.box(0, 37, 2, 8, 4, DEEP_DARK, 7)
s.box(12, 37, 2, 9, 7, DEEP_DARK, 7, (132, 214, 220))
s.box(30, 37, 4, 3, 5, RUBBER, 5)
f = s.box(48, 37, 15, 2, 13, (142, 98, 62), 6)
x0, y0, w, h = f["front"]
s.d.rectangle((x0 + w // 2 - 4, y0, x0 + w // 2 + 3, y0 + h - 1), fill=BRASS + (255,), outline=BRASS_DARK + (255,))
s.box(30, 45, 1, 5, 2, (190, 200, 212), 6)
save(s.img, "textures/entity/wick.png")

BURLAP = (196, 164, 112)
s = Skin(64, 164)                                      # the sandbag
f = s.box(0, 0, 14, 17, 11, BURLAP, 14, (120, 84, 50))
x0, y0, w, h = f["front"]
cx = x0 + w // 2
for side in (-1, 1):
    s.d.ellipse((cx + side * 14 - 8, y0 + 12, cx + side * 14 + 7, y0 + 27), fill=(252, 248, 236, 255), outline=INK + (255,), width=2)
    s.d.ellipse((cx + side * 14 - 2, y0 + 18, cx + side * 14 + 1, y0 + 21), fill=INK + (255,))
    s.d.line((cx + side * 14 + 1, y0 + 27, cx + side * 14 + 1, y0 + 34), fill=(252, 248, 236, 255))    # it ran
s.d.chord((cx - 22, y0 + 14, cx + 21, y0 + 60), 8, 172, fill=HOLE + (255,), outline=(150, 30, 44, 255), width=2)
for k in range(8):
    s.d.line((cx - 17 + k * 5, y0 + 39, cx - 17 + k * 5, y0 + 46 + k % 3), fill=(226, 200, 140, 255), width=2)       # sand
s.box(0, 30, 5, 4, 5, BURLAP, 14)
for x0, y0, w, h in s.box(56, 0, 1, 160, 1, (206, 170, 110), 8).values():
    for y in range(y0, y0 + h, 4):
        s.d.line((x0, y, x0 + w - 1, y + 1), fill=(150, 116, 66, 255))
save(s.img, "textures/entity/sandbag.png")

s = Skin(64, 64)                                       # the board: a mail carrier waving, with a hole for your face
f = s.box(0, 0, 28, 38, 1, PLY, 7)
x0, y0, w, h = f["front"]
grain(s.img, (x0 + 2, y0 + 2, w - 4, h - 4), (150, 226, 232), 4)
s.d.rectangle((x0 + 2, y0 + h - 26, x0 + w - 3, y0 + h - 3), fill=BUTTER + (255,))
cx, cy = x0 + w // 2, y0 + 48
s.d.rounded_rectangle((cx - 24, cy + 20, cx + 23, y0 + h - 14), 9, fill=TEAL + (255,), outline=INK + (255,), width=2)
s.d.line((cx + 22, cy + 30, cx + 40, cy - 2), fill=TEAL + (255,), width=10); s.d.ellipse((cx + 35, cy - 14, cx + 49, cy), fill=CREAM + (255,), outline=INK + (255,), width=2)     # hello!
for k in range(3):
    s.d.ellipse((cx - 3, cy + 30 + k * 16, cx + 2, cy + 35 + k * 16), fill=BRASS + (255,), outline=BRASS_DARK + (255,))
s.d.line((cx - 20, cy + 22, cx + 18, cy + 66), fill=(142, 98, 62, 255), width=5)
s.d.ellipse((cx - 26, cy - 26, cx + 25, cy + 25), fill=CREAM + (255,), outline=INK + (255,), width=2)
s.d.pieslice((cx - 28, cy - 40, cx + 27, cy + 8), 180, 360, fill=TEAL + (255,), outline=INK + (255,), width=2)
s.d.rectangle((cx - 32, cy - 18, cx + 31, cy - 13), fill=(44, 112, 112, 255), outline=INK + (255,))
for r, face in ((19, "front"), (19, "back")):
    fx, fy, w, h = f[face]
    for y in range(-r, r + 1):
        for x in range(-r, r + 1):
            if x * x + (y * 1.0) ** 2 <= r * r:
                s.img.putpixel((fx + w // 2 + x, fy + 48 + y), (0, 0, 0, 0))
f = s.box(0, 40, 10, 10, 9, (236, 214, 178), 9, (128, 40, 52))
x0, y0, w, h = f["front"]
cx = x0 + w // 2
s.d.ellipse((x0 + 2, y0 + 5, x0 + 17, y0 + 20), fill=(252, 248, 236, 255), outline=INK + (255,)); s.d.ellipse((x0 + 23, y0 + 8, x0 + 34, y0 + 19), fill=(252, 248, 236, 255), outline=INK + (255,))
s.d.rectangle((x0 + 9, y0 + 12, x0 + 10, y0 + 13), fill=INK + (255,)); s.d.rectangle((x0 + 28, y0 + 13, x0 + 29, y0 + 14), fill=INK + (255,))
s.d.rounded_rectangle((x0 + 3, y0 + 24, x0 + w - 4, y0 + 36), 4, fill=HOLE + (255,), outline=(150, 30, 44, 255))
for k in range(7):
    s.d.rectangle((x0 + 5 + k * 4, y0 + 25, x0 + 7 + k * 4, y0 + 29), fill=(246, 232, 196, 255)); s.d.rectangle((x0 + 6 + k * 4, y0 + 32, x0 + 8 + k * 4, y0 + 35), fill=(246, 232, 196, 255))
save(s.img, "textures/entity/cutout.png")

# ---------------------------------------------------------------- sounds and names
SOUNDS = {"laugh": ("ambient", 3, "An audience laughs"), "laugh_wrong": ("ambient", 2, "An audience laughs at nothing"),
          "creepy.rope_creak": ("ambient", 1, "A rope creaks"), "creepy.felt_drag": ("ambient", 1, "Felt drags on wood"),
          "creepy.studio_hum": ("ambient", 1, "Something hums"), "creepy.whisper": ("ambient", 1, "Whispering"),
          "sting.hold_for_laughs": ("hostile", 1, "It's right in front of you"), "sting.special_delivery": ("hostile", 1, "A mailbox bangs open"),
          "sting.wrong_house": ("hostile", 1, "Someone was home"), "sting.understudy": ("hostile", 1, "Someone runs at you"),
          "sting.cut_to_black": ("hostile", 1, "They're all around you"), "sting.pudding_surprise": ("hostile", 1, "Something comes out of a pudding"),
          "sting.sun_drop": ("hostile", 1, "The sun comes down"), "sting.behind_you": ("hostile", 1, "It was behind you"),
          "sting.full_house": ("hostile", 1, "Every seat is taken"), "sting.sandbag": ("hostile", 1, "Something drops from the ropes"),
          "sting.early_exit": ("hostile", 1, "One of them stops"), "sting.cutout": ("hostile", 1, "A board springs up"),
          "clock.ring": ("neutral", 1, "An alarm clock panics"), "clock.stop": ("neutral", 1, "Everything stops"),
          "pearl.theme": ("record", 1, "The pearl hums the town theme")}
MUSIC = {"music.main_street": "A cheerful band plays", "music.main_street_missing": "The band plays on, one short",
         "music.main_street_missing_2": "The band plays on, two short", "music.main_street_missing_3": "What's left of the band plays on",
         "music.main_street_missing_4": "One marimba plays on, a little flat",
         "music.off_air": "Someone plays a guitar, for nobody"}
write_json("sounds.json", {
    **{key: {"category": "music", "subtitle": f"subtitles.merrydeep.{key}", "sounds": [{"name": f"merrydeep:{key.replace('.', '/')}", "stream": True}]}
       for key in MUSIC},
    **{key: {"category": category, "subtitle": f"subtitles.merrydeep.{key}",
             "sounds": [{"name": "merrydeep:pearl/theme", "stream": True}] if key == "pearl.theme"
             else [f"merrydeep:{key.replace('.', '/')}" + (f"_{n + 1}" if count > 1 else "") for n in range(count)]}
       for key, (category, count, _) in SOUNDS.items()}})
write_json("lang/en_us.json", {
    "item.merrydeep.wobbling_pudding": "Wobbling Pudding", "item.merrydeep.nans_pudding": "Nan's Pudding",
    "item.merrydeep.broadcast_fuse": "Broadcast Fuse",
    "entity.merrydeep.nan_dollop": "Nan Dollop", "entity.merrydeep.audience": "Audience",
    "block.merrydeep.butter_sand": "Butter Sand", "block.merrydeep.shell_cream": "Cream Shell Tile",
    "block.merrydeep.shell_teal": "Teal Shell Tile", "block.merrydeep.pompom_pink": "Pink Pom-pom Coral",
    "block.merrydeep.pompom_tangerine": "Tangerine Pom-pom Coral", "block.merrydeep.plywood": "Plywood",
    "block.merrydeep.doormat": "Doormat", "block.merrydeep.rope": "Rope", "block.merrydeep.pudding": "Pudding",
    "block.merrydeep.stale_pudding": "Old Pudding", "block.merrydeep.mailbox": "Mailbox",
    "entity.merrydeep.audience_face": "Audience", "entity.merrydeep.felt_arm": "Special Delivery",
    "entity.merrydeep.audience_ring": "Audience", "entity.merrydeep.understudy": "Mail Carrier", "entity.merrydeep.wrong_house": "Nobody",
    "entity.merrydeep.pudding_hand": "Old Pudding", "entity.merrydeep.falling_sun": "Sun",
    **{f"subtitles.merrydeep.{key}": words for key, (_, _, words) in SOUNDS.items()},
    **{f"block.merrydeep.{kind}_{c}": f"{c.replace('_', ' ').title()} {label}" for kind, label in (("paint", "Painted Wood"), ("felt", "Felt")) for c in PAINTS},
    **{f"subtitles.merrydeep.{key}": words for key, words in MUSIC.items()},
    "item.merrydeep.set_scissors": "Set Scissors", "item.merrydeep.stopped_clock": "Stopped Clock", "item.merrydeep.sun_lamp": "Gale's Lamp",
    **{f"{kind}.merrydeep.{wig}": words for kind in ("item", "block") for wig, words in (("wig_lighthouse", "The Lighthouse"), ("wig_spill", "The Spill"), ("wig_wedding_cake", "The Wedding Cake"))},
    "block.merrydeep.red_light": "Emergency Light", "block.merrydeep.stage_door": "Stage Door", "block.merrydeep.fuse_socket": "Fuse Socket",
    "block.merrydeep.smudge": "Smudge",
    "block.merrydeep.fuse_socket_jammed": "Jammed Socket", "block.merrydeep.clam_seat": "Clam Seat", "block.merrydeep.floor_drum": "Floor Drum",
    "block.merrydeep.floor_drum_lit": "Floor Drum", "block.merrydeep.floor_drum_fading": "Floor Drum", "block.merrydeep.pearl": "The Pearl", "block.merrydeep.power_cable": "Power Cable",
    "block.merrydeep.pearl_lamp": "Pearl Lamp", "entity.merrydeep.audience_seated": "Audience", "entity.merrydeep.spotlight": "Spotlight",
    "entity.merrydeep.coco_plume": "Coco Plume", "entity.merrydeep.mr_thimble": "Mr. Thimble", "entity.merrydeep.gale_flatly": "Gale Flatly",
    "entity.merrydeep.customer": "Customer", "entity.merrydeep.runaway_clock": "Runaway Clock", "entity.merrydeep.last_carrier": "The Last Mail Carrier",
    "entity.merrydeep.rope_thing": "The Sun's Smile", "entity.merrydeep.wick": "Wick", "entity.merrydeep.sandbag": "Sandbag", "entity.merrydeep.cutout": "Photo Board",
    "block.merrydeep.lost_letter": "Lost Letter", "block.merrydeep.mail_gap": "Gap in the Plywood", "block.merrydeep.emergency_door": "Emergency Door", "block.merrydeep.exit_sign": "Exit Sign"})
drum("floor_drum_fading", (255, 138, 52), (150, 52, 40))         # last, or the grain of everything after it changes
print("wrote Merrydeep's assets")
