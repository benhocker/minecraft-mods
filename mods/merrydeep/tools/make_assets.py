"""Paints every Merrydeep texture (our own art) and writes the model, item and sound JSON.

Run:  python3 tools/make_assets.py      (needs: pip install pillow)
Box layouts must match NanModel and AudienceModel.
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

# ---------------------------------------------------------------- sounds and names
write_json("sounds.json", {
    key: {"category": "music", "subtitle": f"subtitles.merrydeep.{key}", "sounds": [{"name": f"merrydeep:{key.replace('.', '/')}", "stream": True}]}
    for key in ("music.main_street", "music.main_street_missing")})
write_json("lang/en_us.json", {
    "item.merrydeep.wobbling_pudding": "Wobbling Pudding", "item.merrydeep.nans_pudding": "Nan's Pudding",
    "item.merrydeep.broadcast_fuse": "Broadcast Fuse",
    "entity.merrydeep.nan_dollop": "Nan Dollop", "entity.merrydeep.audience": "Audience",
    "block.merrydeep.butter_sand": "Butter Sand", "block.merrydeep.shell_cream": "Cream Shell Tile",
    "block.merrydeep.shell_teal": "Teal Shell Tile", "block.merrydeep.pompom_pink": "Pink Pom-pom Coral",
    "block.merrydeep.pompom_tangerine": "Tangerine Pom-pom Coral", "block.merrydeep.plywood": "Plywood",
    "block.merrydeep.doormat": "Doormat", "block.merrydeep.rope": "Rope", "block.merrydeep.pudding": "Pudding",
    "block.merrydeep.stale_pudding": "Old Pudding",
    **{f"block.merrydeep.{kind}_{c}": f"{c.replace('_', ' ').title()} {label}" for kind, label in (("paint", "Painted Wood"), ("felt", "Felt")) for c in PAINTS},
    "subtitles.merrydeep.music.main_street": "A cheerful band plays",
    "subtitles.merrydeep.music.main_street_missing": "The band plays on, one short"})
print("wrote Merrydeep's assets")
