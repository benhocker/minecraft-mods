"""Paints every Don't Wake It texture (our own art) and writes the model, item, language and sound JSON.

Run:  python3 tools/make_assets.py      (needs: pip install pillow)
Box layouts must match MinerModel.
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
A = "src/main/resources/assets/dontwakeit/"
rng = random.Random(41)

COAL, SOOT, BONE, RUST = (26, 24, 26), (44, 40, 40), (206, 196, 172), (120, 72, 44)
IRON, BRASS, FLAME, PAPER = (92, 92, 98), (186, 142, 62), (255, 206, 110), (222, 206, 166)
CLOTH, OAK, CHALK = (66, 58, 50), (122, 92, 58), (226, 226, 218)


def save(img, path):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    img.save(A + path)


def write_json(path, obj):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    with open(A + path, "w") as f:
        f.write(json.dumps(obj, indent=2) + "\n")


def shade(c, d, a=255):
    return tuple(max(0, min(255, int(v + d))) for v in c[:3]) + (a,)


def grain(img, rect, color, amount):
    x0, y0, w, h = rect
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            img.putpixel((x, y), shade(color, rng.randint(-amount, amount)))


def tile(color, amount=4):
    img = Image.new("RGBA", (16, 16))
    grain(img, (0, 0, 16, 16), color, amount)
    return img


def blank(w=16, h=16):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    return img, ImageDraw.Draw(img)


def art(rows, colors):
    """A 16x16 picture from letters."""
    img, _ = blank()
    for y, row in enumerate(rows):
        for x, c in enumerate(row):
            if c in colors:
                img.putpixel((x, y), shade(colors[c], rng.randint(-5, 5)))
    return img


LANG = {}


def flat_item(name, img, title):
    save(img, f"textures/item/{name}.png")
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"dontwakeit:item/{name}"}})
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"dontwakeit:item/{name}"}})
    LANG[f"item.dontwakeit.{name}"] = title


FACES = ("north", "south", "east", "west", "up", "down")
TURN = {"north": 0, "east": 90, "south": 180, "west": 270}


def element(x0, y0, z0, x1, y1, z1, texture, faces=FACES, uv=None):
    return {"from": [x0, y0, z0], "to": [x1, y1, z1], "faces": {f: {"texture": f"#{texture}", **({"uv": uv} if uv else {})} for f in faces}}


def model(name, textures, elements, **more):
    textures = {k: f"dontwakeit:block/{v}" for k, v in textures.items()}
    write_json(f"models/block/{name}.json", {"parent": "minecraft:block/block", "textures": {**textures, "particle": next(iter(textures.values()))},
                                             "elements": elements, **more})


def turned(name, title):
    write_json(f"blockstates/{name}.json", {"variants": {f"facing={f}": {"model": f"dontwakeit:block/{name}", **({"y": r} if r else {})} for f, r in TURN.items()}})
    LANG[f"block.dontwakeit.{name}"] = title


# ---------------------------------------------------------------- signs: flat things on floors and walls
def smear(img, amount=0.35):
    """Coal dust doesn't have clean edges."""
    for y in range(img.height):
        for x in range(img.width):
            if img.getpixel((x, y))[3] and rng.random() < amount * 0.35:
                img.putpixel((x, y), (0, 0, 0, 0))
    return img


def boot(img, cx, cy, flip):
    d = ImageDraw.Draw(img)
    d.ellipse((cx - 4, cy - 9, cx + 4, cy + 2), fill=COAL + (255,))
    d.rectangle((cx - 3, cy + 4, cx + 3, cy + 9), fill=COAL + (255,))
    d.ellipse((cx - 3, cy + 5, cx + 3, cy + 11), fill=COAL + (255,))
    for y in range(cy - 7, cy + 1, 3):                  # hobnails
        for x in (cx - 2, cx + 1):
            img.putpixel((x + flip, y), (0, 0, 0, 0))


prints, _ = blank(32, 32)
boot(prints, 9, 21, 0)
boot(prints, 22, 11, 0)
save(smear(prints), "textures/block/coal_prints.png")
model("coal_prints", {"flat": "coal_prints"}, [element(0, 0.1, 0, 16, 0.1, 16, "flat", ("up", "down"), [0, 0, 16, 16])], ambientocclusion=False)
turned("coal_prints", "Coal Dust Footprints")


def wall(name, img, title):
    save(img, f"textures/block/{name}.png")
    model(name, {"flat": name}, [element(0, 0, 15.9, 16, 16, 15.9, "flat", ("north", "south"), [0, 0, 16, 16])], ambientocclusion=False)
    turned(name, title)


tally, d = blank(32, 32)
for row, count in ((4, 5), (13, 5), (22, 3)):
    for i in range(min(count, 4)):
        x = 6 + i * 5 + rng.randint(-1, 1)
        d.line((x, row, x + rng.randint(-1, 1), row + 6), fill=CHALK + (255,))
    if count == 5:
        d.line((3, row + 5, 25, row + 1), fill=CHALK + (255,))
wall("tally_marks", smear(tally, 0.3), "Tally Marks")

hand, d = blank(32, 32)
d.ellipse((10, 14, 22, 27), fill=COAL + (255,))
for x0, y0, x1, y1 in ((11, 17, 8, 5), (14, 15, 13, 2), (17, 15, 18, 2), (20, 17, 23, 6), (12, 23, 4, 16)):   # fingers too long
    d.line((x0, y0, x1, y1), fill=COAL + (255,), width=3)
d.line((14, 27, 13, 31), fill=COAL + (255,), width=2)
wall("coal_hand", smear(hand), "Coal Handprint")


# ---------------------------------------------------------------- lamps and the parcel
def lamp_textures(name, glass, cage):
    side = tile(cage, 8)
    for y in range(4, 12):
        for x in range(3, 13):
            if x not in (5, 10):
                r = math.hypot(x - 7.5, (y - 8.5) * 0.8)
                side.putpixel((x, y), shade(glass, 18 - r * 12 + rng.randint(-5, 5)))
    save(side, f"textures/block/{name}_side.png")
    save(tile(cage, 8), f"textures/block/{name}_top.png")


def lamp(name, title, **more):
    model(name, {"side": f"{name}_side", "top": f"{name}_top"}, [
        element(4.5, 0, 4.5, 11.5, 1.5, 11.5, "top"),
        element(5.5, 1.5, 5.5, 10.5, 7.5, 10.5, "side", ("north", "south", "east", "west"), [2, 3, 14, 13]) | more,
        element(5, 7.5, 5, 11, 9, 11, "top"),
        element(6.5, 9, 7.5, 9.5, 12, 8.5, "top", ("north", "south", "east", "west", "up"))])
    turned(name, title)


lamp_textures("old_lamp", FLAME, RUST)
lamp_textures("cold_lamp", (52, 60, 66), IRON)
lamp("old_lamp", "Old Lamp", light_emission=12)
lamp("cold_lamp", "Cold Lamp")

wrap = tile((150, 118, 78), 6)
for i in range(16):
    for p in ((i, 7), (i, 8), (7, i), (8, i)):
        wrap.putpixel(p, shade((214, 196, 150), -30 if (i % 3 == 0) else 0))
save(wrap, "textures/block/parcel.png")
model("parcel", {"wrap": "parcel"}, [element(3, 0, 4, 13, 6, 12, "wrap", uv=[0, 0, 16, 16]),
                                     element(6, 6, 7, 10, 7.2, 9, "wrap", uv=[7, 7, 9, 9])])
turned("parcel", "Parcel")

# ---------------------------------------------------------------- his things
flat_item("letter", art(["", "", "  pppppppppppp  ", "  pPPPPPPPPPPp  ", "  pPiiiiiiiPPp  ", "  pPPPPPPPPPPp  ", "  pPiiiiiPPPPp  ", "  pPPPPPPPPPPp  ",
                         "  pPiiiiiiiiPp  ", "  pPPPPPPPPkkp  ", "  pPiiiiPPkkkp  ", "  pPPPPPPPkkPp  ", "  pppppppppppp  "],
                        {"p": shade(PAPER, -50), "P": PAPER, "i": (92, 78, 70), "k": COAL}), "Unposted Letter")
flat_item("lunch_tin", art(["", "", "", "     hhhhhh     ", "    h      h    ", "    h      h    ", "  tttttttttttt  ", "  tTTTTTTTTTTt  ", "  tTTTTTTTTrTt  ",
                            "  bbbbbbbbbbbb  ", "  tTTTTTTTTTTt  ", "  tTrTTTTTTTTt  ", "  tTTTTTTTTTTt  ", "  tttttttttttt  "],
                           {"h": shade(IRON, -20), "t": shade(IRON, -34), "T": shade(IRON, 26), "b": shade(IRON, -50), "r": RUST}), "Lunch Tin")
flat_item("old_lamp", art(["      cccc      ", "     c    c     ", "     c    c     ", "     cccccc     ", "    cccccccc    ", "    cgfFFfgc    ", "    cgfFFfgc    ",
                           "    cfFWWFfc    ", "    cfFWWFfc    ", "    cfFWWFfc    ", "    cgfFFfgc    ", "    cgfFFfgc    ", "    cccccccc    ", "   cccccccccc   ", "   cccccccccc   "],
                          {"c": RUST, "g": (150, 96, 50), "f": (222, 150, 70), "F": FLAME, "W": (255, 246, 214)}), "The Miner's Lamp")
flat_item("brass_tally", art(["", "", "      bbbb      ", "    bbB  Bbb    ", "   bBB    BBb   ", "   bBBBBBBBBb   ", "  bBBdBBBdBBBb  ", "  bBddBBddBBBb  ", "  bBdddBBdBBBb  ",
                              "  bBBdBBBdBBBb  ", "  bBBdBBdddBBb  ", "   bBBBBBBBBb   ", "   bBBBBBBBBb   ", "    bbBBBBbb    ", "      bbbb      "],
                             {"b": shade(BRASS, -50), "B": BRASS, "d": shade(BRASS, -100)}), "Brass Tally")
flat_item("photograph", art(["", "  wwwwwwwwwwww  ", "  wssssssssssw  ", "  wssssaassssw  ", "  wsdsaaaasdsw  ", "  wsdsaaaasdsw  ", "  wddddffddddw  ", "  wdddmffeddkw  ",
                             "  wddmmMMeedkw  ", "  wdMmmMMeedkw  ", "  wdmmmmmeecdw  ", "  wdmmmmmeecdw  ", "  wwwwwwwwwwww  ", "  wwwwwwwwwwww  "],
                            {"w": PAPER, "s": (172, 158, 130), "a": (96, 82, 66), "d": (120, 106, 86), "f": (200, 180, 150), "m": (60, 50, 42), "M": (214, 196, 164),
                             "e": (142, 124, 100), "c": (222, 206, 176), "k": (40, 34, 30)}), "Photograph")
flat_item("tin_whistle", art(["", "", "            tt  ", "           tTt  ", "          tTt   ", "         tdt    ", "        tTt     ", "       tdt      ", "      tTt       ",
                              "     tdt        ", "    tTt         ", "   rrr          ", "  rRr           ", "  rr            "],
                             {"t": shade(IRON, -10), "T": shade(IRON, 60), "d": COAL, "r": (120, 40, 36), "R": (170, 60, 50)}), "Tin Whistle")

# ---------------------------------------------------------------- the miner: every model pixel is 4x4 texels
S = 4


class Skin:
    def __init__(self, w, h):
        self.img = Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.img)

    def box(self, u, v, w, h, d, color, amount=7, grime=0.0):
        f = {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
             "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + 2 * d + w, v + d, w, h)}
        f = {k: tuple(int(n * S) for n in r) for k, r in f.items()}
        for r in f.values():
            grain(self.img, r, color, amount)
            x0, y0, rw, rh = r
            for _ in range(int(rw * rh * grime / 40)):  # coal, in blots and runs
                x, y, n = rng.randrange(rw), rng.randrange(rh), rng.randint(2, 7)
                for i in range(n):
                    if y + i < rh:
                        self.img.putpixel((x0 + x, y0 + y + i), shade(COAL, rng.randint(-6, 10)))
                        if x + 1 < rw and i < n - 2:
                            self.img.putpixel((x0 + x + 1, y0 + y + i), shade(COAL, rng.randint(-6, 14)))
        return f


SKIN = (150, 144, 134)
miner, glow = Skin(128, 128), Skin(128, 128)
x0, y0, w, h = miner.box(0, 0, 8, 8, 8, SKIN, 7, 0.9)["front"]
for side in (0, 1):                                     # two holes with a point of light a long way in
    cx, cy = x0 + (9 if side == 0 else 23), y0 + 15
    miner.d.ellipse((cx - 6, cy - 5, cx + 6, cy + 6), fill=shade(COAL, 8))
    miner.d.ellipse((cx - 5, cy - 4, cx + 5, cy + 5), fill=(4, 3, 4, 255))
    miner.d.line((cx - 2, cy + 6, cx - 3 + side * 2, cy + 14), fill=shade(COAL, 0), width=2)     # and what ran out of them
    glow.d.rectangle((cx - 1, cy, cx, cy + 1), fill=(255, 240, 200, 255))
miner.d.polygon((x0 + 14, y0 + 20, x0 + 17, y0 + 20, x0 + 18, y0 + 24, x0 + 13, y0 + 24), fill=shade(COAL, 6))
miner.d.rectangle((x0 + 4, y0 + 26, x0 + 27, y0 + 31), fill=(6, 3, 4, 255))                      # the top of the mouth
for i in range(7):
    if i != 4:
        tx = x0 + 5 + i * 3
        miner.d.polygon((tx, y0 + 26, tx + 2, y0 + 26, tx + 1, y0 + 29 + i % 2), fill=shade(BONE, rng.randint(-50, -10)))
f = miner.box(0, 20, 7, 3, 7, SKIN, 7, 1.2)
x0, y0, w, h = f["top"]
miner.d.rectangle((x0, y0, x0 + w - 1, y0 + h - 1), fill=(10, 4, 5, 255))
for i in range(6):
    miner.d.polygon((x0 + 2 + i * 4, y0 + h - 1, x0 + 5 + i * 4, y0 + h - 1, x0 + 3 + i * 4, y0 + h - 5), fill=shade(BONE, rng.randint(-60, -20)))
x0, y0, w, h = f["front"]
miner.d.rectangle((x0 + 2, y0, x0 + w - 3, y0 + 1), fill=(6, 3, 4, 255))
for y in range(y0 + 3, y0 + h):                         # stubble
    for x in range(x0, x0 + w):
        if rng.random() < 0.35:
            miner.img.putpixel((x, y), shade(SOOT, 0))
HAT = (104, 84, 50)
miner.box(36, 0, 9, 4, 9, HAT, 8, 0.8)
miner.box(36, 14, 11, 1, 12, shade(HAT, -20), 8, 0.8)
x0, y0, w, h = miner.box(74, 0, 3, 3, 2, BRASS, 10, 0.3)["front"]
miner.d.ellipse((x0 + 2, y0 + 2, x0 + 9, y0 + 9), fill=FLAME + (255,))
glow.d.ellipse((x0 + 2, y0 + 2, x0 + 9, y0 + 9), fill=(255, 214, 130, 255))
f = miner.box(0, 40, 9, 15, 5, CLOTH, 7, 0.9)
x0, y0, w, h = f["front"]
miner.d.rectangle((x0 + 12, y0, x0 + 23, y0 + h - 1), fill=shade((112, 104, 92), -10))            # shirt, and what it's stuck to
for i in range(5):
    miner.d.line((x0 + 12, y0 + 10 + i * 7, x0 + 23, y0 + 8 + i * 7), fill=shade(SOOT, 10), width=2)
for x in (8, 26):                                       # braces
    miner.d.rectangle((x0 + x, y0, x0 + x + 2, y0 + h - 1), fill=shade(RUST, -40))
miner.box(0, 62, 10, 8, 6, shade(CLOTH, -12), 7, 1.0)
for r in miner.box(40, 40, 3, 18, 3, shade(CLOTH, -4), 7, 0.9).items():
    if r[0] in ("front", "back", "left", "right"):      # hands, black to the wrist
        bx, by, bw, bh = r[1]
        grain(miner.img, (bx, by + bh - 16, bw, 16), COAL, 8)
        for x in range(bx + 2, bx + bw, 4):
            miner.d.line((x, by + bh - 9, x, by + bh - 1), fill=(8, 8, 8, 255))
for r in miner.box(56, 40, 4, 15, 4, shade(CLOTH, -22), 7, 0.9).items():
    if r[0] in ("front", "back", "left", "right"):      # boots
        bx, by, bw, bh = r[1]
        grain(miner.img, (bx, by + bh - 16, bw, 16), (34, 28, 26), 6)
miner.box(90, 0, 1, 17, 1, OAK, 9, 0.5)
miner.box(74, 8, 1, 2, 16, IRON, 12, 0.6)
for r in miner.box(96, 0, 4, 6, 4, RUST, 9, 0.5).items():
    if r[0] in ("front", "back", "left", "right"):
        bx, by, bw, bh = r[1]
        miner.d.rectangle((bx + 3, by + 5, bx + bw - 4, by + bh - 6), fill=FLAME + (255,))
        miner.d.line((bx + 7, by + 5, bx + 7, by + bh - 6), fill=RUST + (255,))
        glow.d.rectangle((bx + 3, by + 5, bx + bw - 4, by + bh - 6), fill=(235, 176, 90, 255))
        glow.d.line((bx + 7, by + 5, bx + 7, by + bh - 6), fill=(0, 0, 0, 0))
miner.box(96, 12, 3, 2, 1, RUST, 9)
save(miner.img, "textures/entity/miner.png")
save(glow.img, "textures/entity/miner_glow.png")
LANG["entity.dontwakeit.miner"] = "The Lost Miner"

# ---------------------------------------------------------------- icon, words, sounds
icon = Image.new("RGBA", (128, 128), (8, 7, 9, 255))
d = ImageDraw.Draw(icon)
lamp_glow = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
ImageDraw.Draw(lamp_glow).ellipse((30, 26, 98, 94), fill=(255, 180, 80, 120))
icon = Image.alpha_composite(icon, lamp_glow.filter(ImageFilter.GaussianBlur(16)))
icon.alpha_composite(Image.open(A + "textures/item/old_lamp.png").resize((80, 80), Image.NEAREST), (24, 20))
d = ImageDraw.Draw(icon)
for x, r in ((26, 7), (102, 7)):                        # and something looking back
    d.ellipse((x - r, 106 - r // 2, x + r, 106 + r // 2), fill=(214, 206, 180, 255))
    d.ellipse((x - 2, 104, x + 2, 108), fill=(8, 7, 9, 255))
save(icon, "icon.png")

# name: (category, how many files, subtitle)
SOUNDS = {"groan": ("hostile", 1, "Something shifts, far below"), "pick": ("hostile", 3, "Pick strikes rock"), "heartbeat": ("hostile", 1, "Your heart pounds"),
          "breath": ("hostile", 3, "Somebody breathes out dust"), "sob": ("hostile", 1, "The miner weeps"), "caught": ("hostile", 1, "You are carried down"),
          "step": ("hostile", 3, "Heavy boots"), "dust": ("block", 1, "Dust settles"), "sting.face": ("hostile", 1, "HE HAS YOU")}
write_json("sounds.json", {key: {"category": category, "subtitle": f"subtitles.dontwakeit.{key}",
                                 "sounds": [f"dontwakeit:{key.replace('.', '/')}" + (f"_{n + 1}" if count > 1 else "") for n in range(count)]}
                           for key, (category, count, _) in SOUNDS.items()})
LANG.update({f"subtitles.dontwakeit.{key}": words for key, (_, _, words) in SOUNDS.items()})
LANG["tag.item.dontwakeit.keepsakes"] = "The Miner's Keepsakes"
write_json("lang/en_us.json", dict(sorted(LANG.items())))
