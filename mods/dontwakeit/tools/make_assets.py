"""Paints every Don't Wake It texture (our own art) and writes the model, item, language and sound JSON.

Run:  python3 tools/make_assets.py      (needs: pip install pillow)
Patches must match MinerModel, and boxes EyeRenderer.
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

hand, d = blank(64, 64)
d.ellipse((24, 40, 41, 60), fill=COAL + (255,))
for line in ((27, 44, 17, 30, 13, 12), (31, 42, 27, 24, 27, 3), (35, 42, 38, 23, 41, 4), (39, 45, 49, 31, 54, 15), (26, 53, 15, 47, 7, 38)):       # fingers too long, with too many joints
    d.line(line, fill=COAL + (255,), width=4)
    for x, y in zip(line[2::2], line[3::2]):
        d.ellipse((x - 3, y - 3, x + 3, y + 3), fill=COAL + (255,))
wall("coal_hand", smear(hand, 0.5), "Coal Handprint")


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

# ---------------------------------------------------------------- the mine
lamp_textures("mine_lamp_on", FLAME, IRON)
lamp_textures("mine_lamp_off", (40, 40, 44), IRON)
for lit in ("on", "off"):
    model(f"mine_lamp_{lit}", {"side": f"mine_lamp_{lit}_side", "top": f"mine_lamp_{lit}_top"}, [
        element(5, 6, 5, 11, 7, 11, "top"),
        element(5.5, 7, 5.5, 10.5, 12, 10.5, "side", ("north", "south", "east", "west"), [2, 3, 14, 13]) | ({"light_emission": 13} if lit == "on" else {}),
        element(5, 12, 5, 11, 13, 11, "top"),
        element(7.5, 13, 7.5, 8.5, 16, 8.5, "top", ("north", "south", "east", "west"))])
write_json("blockstates/mine_lamp.json", {"variants": {"lit=true": {"model": "dontwakeit:block/mine_lamp_on"}, "lit=false": {"model": "dontwakeit:block/mine_lamp_off"}}})
LANG["block.dontwakeit.mine_lamp"] = "Mine Lamp"

canvas = tile((96, 84, 62), 9)
for i in range(16):
    canvas.putpixel((i, 4), shade((60, 50, 36), rng.randint(-4, 4)))
for x, y in ((3, 7), (4, 8), (10, 11), (11, 11), (7, 13)):
    canvas.putpixel((x, y), COAL + (255,))
save(canvas, "textures/block/miners_bag.png")
model("miners_bag", {"canvas": "miners_bag"}, [element(4, 0, 5, 12, 7, 11, "canvas"), element(5, 7, 6, 11, 9, 10, "canvas"),
                                               element(7, 6, 4.5, 9, 9.2, 5, "canvas", uv=[0, 3, 2, 6])])
turned("miners_bag", "Miner's Bag")

save(tile(OAK, 8), "textures/block/bell_post.png")
bell = tile(BRASS, 10)
for x in range(16):
    bell.putpixel((x, 13), shade(BRASS, -60))
save(bell, "textures/block/bell.png")
for name in ("lift_bell", "false_bell"):                 # you can't tell by looking
    model(name, {"post": "bell_post", "bell": "bell"}, [
        element(7, 0, 9, 9, 16, 11, "post"), element(7, 14, 5, 9, 16, 9, "post"),
        element(5.5, 8, 4.5, 10.5, 13, 9.5, "bell"), element(5, 7, 4, 11, 8, 10, "bell"), element(7.5, 5.5, 6.5, 8.5, 7, 7.5, "post")])
    turned(name, "Lift Bell")

door = tile((84, 92, 88), 6)
d = ImageDraw.Draw(door)
d.rectangle((1, 0, 14, 15), outline=shade((84, 92, 88), -34))
for y in (3, 5, 7):
    d.line((4, y, 11, y), fill=shade((84, 92, 88), -44))
d.rectangle((11, 10, 12, 12), fill=BRASS + (255,))
for _ in range(16):
    door.putpixel((rng.randrange(16), rng.randrange(9, 16)), RUST + (255,))
save(door, "textures/block/locker_front.png")
save(tile((74, 82, 78), 7), "textures/block/locker_side.png")
model("locker", {"side": "locker_side", "front": "locker_front"}, [
    {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": "#front" if f == "north" else "#side", "cullface": f} for f in FACES}}])
turned("locker", "Locker")

lid = tile(shade(OAK, -40), 7)
d = ImageDraw.Draw(lid)
for x in (2, 13):
    d.line((x, 0, x, 15), fill=IRON + (255,))
d.rectangle((6, 6, 9, 10), fill=IRON + (255,))
d.rectangle((7, 8, 8, 9), fill=COAL + (255,))
save(lid, "textures/block/tool_chest.png")
model("tool_chest", {"wood": "tool_chest"}, [element(1, 0, 3, 15, 8, 13, "wood", uv=[0, 0, 16, 16]), element(0.5, 8, 2.5, 15.5, 11, 13.5, "wood", uv=[0, 0, 16, 5])])
turned("tool_chest", "The Miner's Tool Chest")

save(tile((86, 86, 92), 12), "textures/block/cairn.png")
model("cairn", {"stone": "cairn"}, [element(1, 0, 2, 9, 3, 11, "stone"), element(8, 0, 4, 15, 4, 14, "stone"), element(3, 3, 5, 12, 6, 12, "stone"),
                                    element(5, 6, 6, 11, 8, 10, "stone"), element(7, 8, 7, 9.5, 9, 9.5, "stone")])
turned("cairn", "Cairn")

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

flat_item("miners_pick", art(["", "     iiiiii     ", "    iIIIIIIii   ", "    iii  iIIIi  ", "          iIIIi ", "         oOiiIi ", "        oOo  iIi", "       oOo   iIi",
                              "      oOo    iIi", "     oOo      ii", "    oOo       i ", "   oOo          ", "  oOo           ", " rRo            ", " rr             "],
                             {"i": shade(IRON, -50), "I": (130, 124, 140), "o": shade(OAK, -50), "O": OAK, "r": (90, 20, 20), "R": (140, 30, 30)}), "The Miner's Pick")
write_json("models/item/miners_pick.json", {"parent": "minecraft:item/handheld", "textures": {"layer0": "dontwakeit:item/miners_pick"}})
flat_item("miners_lamp", art(["      kkkk      ", "     k    k     ", "     k    k     ", "     bbbbbb     ", "    bBBBBBBb    ", "    bggGGggb    ", "    bgGGGGgb    ",
                              "    bGGWWGGb    ", "    bGWWWWGb    ", "    bGGWWGGb    ", "    bgGGGGgb    ", "    bggGGggb    ", "    bBBBBBBb    ", "   bBBBBBBBBb   ", "   bbbbbbbbbb   "],
                             {"k": shade(IRON, -40), "b": shade(BRASS, -70), "B": BRASS, "g": (40, 90, 40), "G": (104, 214, 84), "W": (226, 255, 210)}), "The Miner's Good Lamp")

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



# He isn't boxes: MinerModel hangs smooth tubes on him, and each of these patches goes once round one, front in the middle.
class Blotches(list):
    def __getitem__(self, at):
        return super().__getitem__(at[1])[at[0]]


def rough(w, h, size, seed):
    """Soft blotches from 0 to 1 that meet up again at the left and right edges."""
    r = random.Random(seed)
    total = [[0.0] * w for _ in range(h)]
    for scale, weight in ((size, 0.6), (max(2, size // 3), 0.3), (max(1, size // 8), 0.1)):
        cw, ch = max(2, w // scale), max(2, h // scale)
        small = Image.new("F", (cw + 1, ch + 1))
        for y in range(ch + 1):
            for x in range(cw):
                small.putpixel((x, y), r.random() * weight)
            small.putpixel((cw, y), small.getpixel((0, y)))
        soft = small.resize((w, h), Image.BICUBIC).load()
        for y in range(h):
            for x in range(w):
                total[y][x] += soft[x, y]
    return Blotches(total)


def cloth_patch(w, h, color, seed, dirt=60):
    """Heavy cotton: a weave, folds running down it, and years of coal."""
    blot, fold, img = rough(w, h, 40, seed), rough(w, h * 4, 24, seed + 1), Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            n = 9 * ((x + y) % 2) + 7 * (y % 3 == 0) + 34 * (fold[x, y // 3] - 0.5) - dirt * max(0, blot[x, y] - 0.42) * 2 + rng.randint(-5, 5)
            img.putpixel((x, y), shade(color, n))
    return img


def tear(img, seed, depth, top=False):
    """Eats a ragged edge into the bottom (or top) of a patch, with threads left hanging."""
    r, w, h = random.Random(seed), img.width, img.height
    edge, x = [], 0
    while len(edge) < w:
        n, d = r.randint(3, 13), r.uniform(0.1, 1) ** 1.5 * depth
        edge += [d * (1 - abs(2 * k / n - 1)) + r.uniform(0, 3) for k in range(n)]
    for x in range(w):
        for y in range(int(edge[x])):
            if not (r.random() < 0.05):
                img.putpixel((x, y if top else h - 1 - y), (0, 0, 0, 0))
    return img


def holes(img, seed, count):
    r = random.Random(seed)
    d = ImageDraw.Draw(img)
    for _ in range(count):
        x, y, a, b = r.randrange(10, img.width - 10), r.randrange(8, img.height - 8), r.randint(3, 9), r.randint(3, 13)
        d.polygon([(x + a * math.cos(k) * r.uniform(0.5, 1), y + b * math.sin(k) * r.uniform(0.5, 1)) for k in (i * math.tau / 11 for i in range(11))], fill=(13, 12, 14, 255), outline=(150, 138, 116, 255))
    return img


def bone_face(gape):
    """The mask: old bone, two staring eyes a long way back in the dark, and the grin."""
    k = 2                                               # painted twice the size and shrunk, so the lines are smooth
    w, h = 512 * k, 384 * k
    img = Image.new("RGBA", (w, h))
    big, fine = rough(w, h, 150, 5), rough(w, h, 26, 6)
    for y in range(h):
        for x in range(w):
            n = 30 * (big[x, y] - 0.5) + 26 * (fine[x, y] - 0.5) - 80 * max(0, big[x, y] - 0.56) * 2
            side = abs(x / w - 0.5)
            img.putpixel((x, y), shade((214, 204, 180), n - 90 * max(0, side - 0.17) - 40 * max(0, y / h - 0.85) * 4))
    r = random.Random(77)

    def stain(points, color, width, soft):
        layer = Image.new("RGBA", (w, h), color + (0,))
        ImageDraw.Draw(layer).line([(x * k, y * k) for x, y in points], fill=color + (230,), width=int(width * k), joint="curve")
        img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(soft * k)))

    def blob(points, color, soft, alpha=255):
        layer = Image.new("RGBA", (w, h), color + (0,))
        ImageDraw.Draw(layer).polygon([(x * k, y * k) for x, y in points], fill=color + (alpha,))
        img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(soft * k)))

    dark = (9, 7, 8)
    for _ in range(30):                                 # cracks
        x, y = r.uniform(100, 410), r.uniform(60, 370)
        line = [(x, y)]
        for _ in range(r.randint(3, 7)):
            x, y = x + r.uniform(-9, 9), y + r.uniform(2, 12)
            line.append((x, y))
        stain(line, (96, 80, 62), 0.7, 0.4)
    for cx, tilt in ((221, -1), (291, 1)):              # sockets: not quite round, not quite the same
        for grow, soft, alpha in ((1.35, 8, 150), (1.0, 2, 255)):
            pts = []
            for i in range(28):
                a = i * math.tau / 28
                rag = 1 + 0.10 * math.sin(3 * a + cx) + r.uniform(-0.05, 0.05)
                pts.append((cx + 25 * grow * rag * math.cos(a), 193 + (30 if tilt > 0 else 27) * grow * rag * math.sin(a) - 4 * tilt * math.cos(a)))
            blob(pts, dark, soft, alpha)
        for _ in range(6):                              # and what's run out of them
            x = cx + r.uniform(-17, 17)
            stain([(x, 212), (x + r.uniform(-3, 3), 225), (x + r.uniform(-5, 5), r.uniform(235, 275))], dark, r.uniform(0.8, 2.4), 0.8)
    stain([(257, 212), (254, 224), (258, 233), (250, 238)], dark, 5, 1.6)                          # where a nose was
    stain([(258, 206), (256, 232)], dark, 2.5, 0.8)
    # The mouth, as a height for each place along it: low on the left, and up past the cheekbone on the right.
    left, right = 172, 360

    def middle(x):
        f = (x - left) / (right - left)
        return 266 + 14 * math.sin(math.pi * min(1, f * 1.25)) - 64 * max(0, f - 0.42) ** 1.6 * 2

    def half(x):
        f = (x - left) / (right - left)
        return (max(0.0, math.sin(math.pi * f)) ** 0.55) * (11 if not gape else 11 + 38 * math.sin(math.pi * f) ** 1.3)

    xs = [left + i * (right - left) / 60 for i in range(61)]
    drop = 0.45 if not gape else 1.35
    lips = [(x, middle(x) - half(x) - 4 - r.uniform(0, 2)) for x in xs] + [(x, middle(x) + half(x) * (0.6 + drop) + 4 + r.uniform(0, 3)) for x in reversed(xs)]
    blob(lips, dark, 3.5, 200)
    blob(lips, dark, 0.8)
    if gape:
        blob([(x, middle(x) + half(x) * 0.25) for x in xs[8:-8]] + [(x, middle(x) + half(x) * 1.5) for x in reversed(xs[8:-8])], (46, 8, 10), 5)

    def teeth(upper):
        x = left + 7
        while x < right - 9:
            wide = r.uniform(5.5, 9.5)
            c = x + wide / 2
            room_, gum = half(c), middle(c) - half(c) + 1 if upper else middle(c) + half(c) * (0.6 + drop) - 1
            long_ = min(room_ * 0.98, 12 if not gape else 17) * r.uniform(0.75, 1.08) * (1 if upper else 0.8)
            if room_ > 2.5 and r.random() > 0.07:
                way = 1 if upper else -1
                lean, tip = r.uniform(-1.3, 1.3), wide * r.uniform(0.28, 0.42)
                tone = shade((206, 188, 138), r.randint(-42, 16))[:3]
                blob([(x + 0.5, gum), (x + wide - 0.5, gum), (c + tip + lean, gum + way * long_ * 0.8), (c + lean, gum + way * long_), (c - tip + lean, gum + way * long_ * 0.8)], tone, 0.35)
                stain([(x + 1, gum), (x + wide - 1, gum)], (70, 40, 26), 1.6, 0.8)                 # dirt at the root
                stain([(c + r.uniform(-2, 2), gum), (c + lean, gum + way * long_ * 0.6)], (128, 104, 66), 0.5, 0.4)
            x += wide
    teeth(True)
    teeth(False)
    for x, y, dx in ((right - 4, middle(right - 4), 1), (left + 2, middle(left + 2), -1)):          # it goes on a bit further than it should
        stain([(x, y), (x + 9 * dx, y - 8), (x + 13 * dx, y - 19)], dark, 1.6, 0.7)
    for _ in range(16):
        x = r.uniform(left + 15, right - 15)
        y = middle(x) + half(x) * (0.6 + drop)
        stain([(x, y), (x + r.uniform(-2, 2), y + r.uniform(8, 34))], dark, r.uniform(0.6, 2), 0.7)
    return img.resize((512, 384), Image.LANCZOS)


miner, glow = Image.new("RGBA", (1024, 768)), Image.new("RGBA", (1024, 768))
miner.paste(bone_face(False), (0, 0))
miner.paste(bone_face(True), (512, 0))

SHIRT, DENIM, PITCH = (134, 122, 100), (62, 68, 82), (15, 14, 17)
shirt = holes(cloth_patch(512, 256, SHIRT, 11), 12, 9)
d = ImageDraw.Draw(shirt)
bib = holes(cloth_patch(150, 146, DENIM, 13), 14, 1)
shirt.paste(bib, (181, 110))                            # overalls: a bib, straps over the shoulders, and the waist all round
band = cloth_patch(512, 60, DENIM, 15)
shirt.paste(band, (0, 196))
for x0, x1 in ((190, 176), (306, 320)):
    for y in range(0, 118):
        x = int(x0 + (x1 - x0) * (118 - y) / 118)
        for i in range(15):
            shirt.putpixel((x + i, y), shade(DENIM, -16 + 20 * (i in (1, 13)) + rng.randint(-7, 7)))
for x0, x1 in ((40, 90), (456, 406)):                   # and crossed behind
    for y in range(0, 200):
        x = int(x0 + (x1 - x0) * y / 200) % 512
        for i in range(14):
            shirt.putpixel(((x + i) % 512, y), shade(DENIM, -22 + rng.randint(-7, 7)))
stitch = shade(DENIM, 62)
for x in range(186, 326, 6):
    d.line((x, 115, x + 3, 115), fill=stitch)
for y in range(118, 196, 6):
    d.line((185, y, 185, y + 3), fill=stitch)
    d.line((326, y, 326, y + 3), fill=stitch)
d.rectangle((226, 140, 286, 182), outline=shade(DENIM, -34), width=2)                              # a pocket, with his number on it
for x in (190, 308):
    d.ellipse((x, 112, x + 12, 124), fill=BRASS + (255,), outline=shade(BRASS, -80))
d.ellipse((244, 148, 268, 172), fill=shade(BRASS, -26), outline=shade(BRASS, -90))
d.line((251, 154, 249, 162, 255, 162), fill=(40, 28, 14, 255), width=2)
d.line((254, 156, 254, 167), fill=(40, 28, 14, 255), width=2)
d.line((261, 154, 261, 167), fill=(40, 28, 14, 255), width=2)
d.line((256, 4, 256, 108), fill=shade(SHIRT, -46), width=2)
for y in (22, 52, 82):
    d.ellipse((253, y, 260, y + 7), fill=(44, 38, 32, 255))
miner.paste(shirt, (0, 384))
miner.paste(holes(cloth_patch(256, 128, DENIM, 16), 17, 3), (512, 384))
thigh = holes(cloth_patch(256, 128, DENIM, 18, 80), 19, 4)
patch_ = cloth_patch(54, 46, (104, 84, 60), 20)
thigh.paste(patch_, (100, 74))
ImageDraw.Draw(thigh).rectangle((100, 74, 153, 119), outline=stitch)
miner.paste(thigh, (768, 384))
miner.paste(tear(holes(cloth_patch(256, 128, DENIM, 21, 90), 22, 4), 23, 62), (512, 512))
skin, vein = Image.new("RGBA", (256, 128)), rough(256, 512, 18, 24)
for y in range(128):                                    # black, dry, and grained like charred wood
    for x in range(256):
        n = vein[x, y // 2]
        skin.putpixel((x, y), shade(PITCH, 26 * max(0, n - 0.52) * 3 - 6 + rng.randint(-3, 3)))
miner.paste(skin, (768, 512))
miner.paste(tear(holes(cloth_patch(256, 128, SHIRT, 25, 80), 26, 5), 27, 50), (0, 640))
hat = Image.new("RGBA", (256, 128))
wear = rough(256, 128, 34, 28)
for y in range(128):
    for x in range(256):
        n = wear[x, y]
        hat.putpixel((x, y), shade((126, 98, 48) if n < 0.6 else (74, 62, 48), 40 * (0.5 - n) + rng.randint(-7, 7) - 16 * (y > 108)))
d = ImageDraw.Draw(hat)
for x in (0, 64, 192, 255):                             # ribs, and the band
    d.line((x, 0, x, 127), fill=shade((126, 98, 48), -46), width=2)
d.rectangle((0, 106, 255, 116), fill=(40, 30, 24, 255))
for _ in range(16):
    x, y = rng.randrange(256), rng.randrange(20, 100)
    d.line((x, y, x + rng.randint(-14, 14), y + rng.randint(-5, 9)), fill=shade((60, 46, 30), rng.randint(-10, 10)))
miner.paste(hat, (256, 640))
brim = Image.new("RGBA", (256, 128))
for y in range(128):
    for x in range(256):
        n = wear[x, y]
        brim.putpixel((x, y), shade((104, 80, 42) if y < 84 else (40, 32, 26), 40 * (0.5 - n) + rng.randint(-7, 7)))
miner.paste(brim, (512, 640))
grain(miner, (768, 640, 128, 64), shade(BRASS, -34)[:3], 14)
grain(miner, (896, 640, 64, 64), FLAME, 6)
eye = Image.new("RGBA", (64, 64), (222, 214, 196, 255))
d = ImageDraw.Draw(eye)
for _ in range(12):                                     # bloodshot
    x, y = rng.uniform(4, 60), rng.choice((rng.uniform(4, 18), rng.uniform(46, 60)))
    d.line((x, y, x + (32 - x) * 0.18, y + (32 - y) * 0.25), fill=(188, 128, 112, 255))
d.ellipse((29, 26, 35, 38), fill=(64, 52, 38, 255))    # twice as wide as it's tall on the ball, so narrow here
d.ellipse((30, 28, 34, 36), fill=(4, 3, 4, 255))
miner.paste(eye, (960, 640))
grain(miner, (768, 704, 64, 64), shade(OAK, -34)[:3], 12)
grain(miner, (832, 704, 64, 64), IRON, 16)
for _ in range(220):
    miner.putpixel((832 + rng.randrange(64), 704 + rng.randrange(64)), shade(RUST, rng.randint(-20, 20)))
miner.paste(cloth_patch(128, 64, (46, 36, 30), 29), (896, 704))
save(miner, "textures/entity/miner.png")
grain(glow, (896, 640, 64, 64), (255, 214, 130), 0)
glow.paste(Image.eval(eye.convert("RGB"), lambda v: int(v * 0.42)).convert("RGBA"), (960, 640))   # just enough to find you by in the dark
save(glow, "textures/entity/miner_glow.png")
LANG["entity.dontwakeit.miner"] = "The Lost Miner"

# ---------------------------------------------------------------- the eye: every model pixel is 2x2 texels, and the lids are rock
S = 2
eye = Skin(128, 128)
x0, y0, w, h = eye.box(0, 0, 48, 48, 1, (176, 148, 60), 6)["front"]
for y in range(h):
    for x in range(w):
        dx, dy = (x - w / 2) / (w / 2), (y - h / 2) / (h / 2)
        r, a = math.hypot(dx, dy), math.atan2(dy, dx)
        c = (214, 190, 96) if r < 0.34 else (188, 120, 34) if r < 0.62 + 0.05 * math.sin(a * 23) else (96, 40, 20)
        glow_ = 26 * math.sin(a * 41 + 3 * math.sin(a * 7)) * (r > 0.2) - 46 * max(0, r - 0.7)
        eye.img.putpixel((x0 + x, y0 + y), shade(c, glow_ + rng.randint(-8, 8)) if r < 1.12 + rng.uniform(0, 0.05) else (0, 0, 0, 0))
for _ in range(14):                                     # veins
    a = rng.uniform(0, math.tau)
    r = 1.3
    while r > 0.62:
        x, y = int(w / 2 + math.cos(a) * r * w / 2), int(h / 2 + math.sin(a) * r * h / 2)
        if 0 <= x < w and 0 <= y < h and r < 1.12:
            eye.img.putpixel((x0 + x, y0 + y), (120, 16, 12, 255))
        r -= 0.012
        a += rng.uniform(-0.05, 0.05)
x0, y0, w, h = eye.box(100, 0, 8, 30, 1, (6, 4, 6), 2)["front"]
for y in range(h):                                      # a slit, not a block
    half = w / 2 * math.sin(math.pi * (y + 0.5) / h) ** 0.8
    for x in range(w):
        if abs(x - w / 2 + 0.5) > half:
            eye.img.putpixel((x0 + x, y0 + y), (0, 0, 0, 0))
for v in (50, 76):
    x0, y0, w, h = eye.box(0, v, 48, 24, 1, (72, 72, 78), 10)["front"]
    for _ in range(60):
        x, y, n = rng.randrange(w - 8), rng.randrange(h), rng.randint(3, 8)
        eye.d.line((x0 + x, y0 + y, x0 + x + n, y0 + min(h - 1, y + rng.randint(-1, 1))), fill=shade((72, 72, 78), rng.choice((-26, -18, 12))))
    edge = y0 + h - 3 if v == 50 else y0
    eye.d.rectangle((x0, edge, x0 + w - 1, edge + 2), fill=(48, 26, 26, 255))       # where the lids meet, wet
save(eye.img, "textures/entity/eye.png")
LANG["entity.dontwakeit.eye"] = "The Sleeper"

# ---------------------------------------------------------------- the people of Lull: by day, with their hoods up, and after
S = 4


def limbs(skin, coat, legs, hands, boots, rough):
    for u, v in ((40, 16), (32, 48)):
        for side, (x, y, w, h) in skin.box(u, v, 4, 12, 4, coat, rough).items():
            if side in ("front", "back", "left", "right"):
                grain(skin.img, (x, y + h - 10, w, 10), hands, 5)
            elif side == "bottom":
                grain(skin.img, (x, y, w, h), hands, 5)
    for u, v in ((0, 16), (16, 48)):
        for side, (x, y, w, h) in skin.box(u, v, 4, 12, 4, legs, rough).items():
            if side != "top":
                grain(skin.img, (x, y + h - 14, w, 14) if h > 16 else (x, y, w, h), boots, 5)


def face(skin, x0, y0, tone, eye, smile):
    d = skin.d
    for x in (6, 20):
        d.rectangle((x0 + x, y0 + 15, x0 + x + 5, y0 + 18), fill=(236, 232, 222, 255))
        d.rectangle((x0 + x + 2, y0 + 15, x0 + x + 3, y0 + 18), fill=eye + (255,))
        d.line((x0 + x - 1, y0 + 12, x0 + x + 6, y0 + 12), fill=shade(tone, -70), width=2)
    d.rectangle((x0 + 14, y0 + 17, x0 + 17, y0 + 21), fill=shade(tone, -16))
    d.line((x0 + 10, y0 + 25, x0 + 21, y0 + 25), fill=shade(tone, -80), width=1)
    if smile:                                           # a little wider than it needs to be
        d.line((x0 + 7, y0 + 23, x0 + 10, y0 + 25), fill=shade(tone, -80))
        d.line((x0 + 21, y0 + 25, x0 + 24, y0 + 23), fill=shade(tone, -80))


PEOPLE = [((206, 168, 140), (70, 60, 54), (34, 32, 36), (40, 38, 42)), ((190, 146, 116), (104, 70, 44), (96, 104, 84), (72, 62, 52)),
          ((222, 184, 158), (150, 146, 140), (112, 72, 66), (64, 58, 60)), ((156, 112, 84), (38, 30, 28), (72, 88, 112), (66, 56, 48))]
ROBE = (40, 34, 38)
for n, (tone, hair, coat, legs) in enumerate(PEOPLE):
    for look in ("day", "night", "given"):
        who = Skin(64, 64)
        pale = tone if look == "day" else shade(tone, -30)[:3] if look == "night" else (142, 138, 132)
        head = who.box(0, 0, 8, 8, 8, pale, 5, 0.9 if look == "given" else 0)
        x0, y0, w, h = head["front"]
        for side, rows in (("top", 32), ("back", 24), ("left", 14), ("right", 14), ("front", 7)):
            x, y, bw, bh = head[side]
            grain(who.img, (x, y, bw, min(bh, rows)), hair if look != "given" else shade(hair, 30)[:3], 8)
        if look == "given":
            for x in (6, 20):                           # nothing in them at all
                who.d.rectangle((x0 + x, y0 + 13, x0 + x + 5, y0 + 19), fill=(4, 3, 4, 255))
                who.d.line((x0 + x + 2, y0 + 19, x0 + x + 2, y0 + 28), fill=shade(COAL, 0), width=2)
            who.d.rectangle((x0 + 11, y0 + 23, x0 + 20, y0 + 30), fill=(6, 3, 4, 255))
        else:
            face(who, x0, y0, pale, (60, 80, 70), True)
        grimy = 0.9 if look == "given" else 0
        body = who.box(16, 16, 8, 12, 4, ROBE if look == "night" else coat if look == "day" else shade(coat, -20)[:3], 6, grimy)
        x, y, bw, bh = body["front"]
        if look == "night":
            who.d.line((x + 16, y, x + 16, y + bh - 1), fill=shade(ROBE, -16), width=2)
            for a in range(0, 360, 30):                 # an eye on the breast, in chalk
                who.img.putpixel((int(x + 16 + 6 * math.cos(math.radians(a))), int(y + 14 + 3 * math.sin(math.radians(a)))), CHALK + (255,))
            who.d.line((x + 16, y + 12, x + 16, y + 16), fill=CHALK + (255,))
        elif n == 0:
            who.d.rectangle((x + 12, y, x + 19, y + 3), fill=(230, 228, 220, 255))                 # a dog collar
        else:
            who.d.rectangle((x + 7, y + 12, x + 24, y + bh - 1), fill=shade(PAPER, -20 if look == "day" else -90))   # an apron
            who.d.line((x + 7, y, x + 7, y + 12), fill=shade(PAPER, -40), width=2)
            who.d.line((x + 24, y, x + 24, y + 12), fill=shade(PAPER, -40), width=2)
        limbs(who, ROBE if look == "night" else coat, ROBE if look == "night" else legs, pale, (34, 28, 26), 6)
        if look == "night":                             # the hood: the hat layer, open at the face
            hood = who.box(32, 0, 8, 8, 8, ROBE, 6)
            x, y, bw, bh = hood["front"]
            who.d.polygon((x + 5, y + 31, x + 5, y + 12, x + 11, y + 6, x + 20, y + 6, x + 26, y + 12, x + 26, y + 31), fill=(0, 0, 0, 0))
            for yy in range(y0, y0 + 16):               # and what light there is stops at the nose
                for xx in range(x0, x0 + 32):
                    r, g, b, a = who.img.getpixel((xx, yy))
                    k = 0.25 + 0.4 * (yy - y0) / 16
                    who.img.putpixel((xx, yy), (int(r * k), int(g * k), int(b * k), a))
        save(who.img, f"textures/entity/townsfolk_{look}_{n}.png")
LANG["entity.dontwakeit.townsfolk"] = "Somebody from Lull"

line, d = blank(32, 32)
d.line((8, 17, 24, 14), fill=(14, 12, 14, 255), width=3)
d.line((9, 18, 23, 16), fill=(30, 28, 32, 255), width=1)
wall("chalk_line", smear(line, 0.2), "Black Chalk Line")
cloth = tile((44, 40, 46), 6)
for i in range(16):
    cloth.putpixel((i, 7), (150, 40, 40, 255))
    cloth.putpixel((7, i), (150, 40, 40, 255))
save(cloth, "textures/block/gift.png")
model("gift", {"cloth": "gift"}, [element(3, 0, 3, 13, 6, 13, "cloth", uv=[0, 0, 16, 16]), element(6, 6, 6, 10, 8, 10, "cloth", uv=[4, 4, 10, 10])])
turned("gift", "A Bundle on the Step")
flat_item("black_chalk", art(["", "", "", "          kk    ", "         kKKk   ", "        kKKKk   ", "       kKKKk    ", "      kKKKk     ", "     kKKKk      ", "    kKKKk       ", "    kKKk        ", "     kk         "],
                             {"k": (16, 14, 18), "K": (52, 48, 58)}), "Black Chalk")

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
          "step": ("hostile", 3, "Heavy boots"), "dust": ("block", 1, "Dust settles"), "lamp_pop": ("block", 1, "A lamp goes out"),
          "rock_shift": ("block", 2, "Rock moves"), "lift_bell": ("block", 1, "A bell rings"), "slap": ("hostile", 3, "A hand hits the wall"),
          "tool_hum": ("player", 1, "The tool hums"), "sleeping": ("ambient", 1, "Something breathes, very slowly"),
          "sting.face": ("hostile", 1, "HE HAS YOU"), "sting.runs": ("hostile", 1, "HE'S RUNNING"), "sting.behind": ("hostile", 1, "HE'S BEHIND YOU"),
          "sting.cave_in": ("hostile", 1, "THE ROOF GOES"), "sting.hands": ("hostile", 1, "EVERY HAND AT ONCE"), "sting.eye": ("hostile", 1, "IT LOOKS AT YOU"),
          "singing": ("hostile", 1, "A lullaby, a long way down"), "sting.crowd": ("hostile", 1, "THEY'RE ALL HERE"),
          "drag": ("hostile", 2, "Iron drags over stone"), "chitter": ("hostile", 3, "Something small clicks its teeth"), "whistle": ("hostile", 1, "A foreman's whistle")}
write_json("sounds.json", {key: {"category": category, "subtitle": f"subtitles.dontwakeit.{key}",
                                 "sounds": [f"dontwakeit:{key.replace('.', '/')}" + (f"_{n + 1}" if count > 1 else "") for n in range(count)]}
                           for key, (category, count, _) in SOUNDS.items()})
LANG.update({f"subtitles.dontwakeit.{key}": words for key, (_, _, words) in SOUNDS.items()})
LANG["tag.item.dontwakeit.keepsakes"] = "The Miner's Keepsakes"
# ---------------------------------------------------------------- the helpers: other players, and what one of them looks like when it stops trying
GAMERS = [((214, 176, 146), (92, 60, 36), (206, 104, 38), (58, 74, 110), (70, 100, 60)),          # skin, hair, top, legs, eyes
          ((228, 190, 166), (150, 58, 34), (44, 132, 128), (44, 42, 52), (58, 96, 140)),
          ((188, 146, 118), (176, 176, 178), (128, 40, 40), (84, 72, 54), (90, 70, 50))]
for n, (tone, hair, top, legs, eyes) in enumerate(GAMERS):
    for hollow in (False, True):
        who = Skin(64, 64)
        skin_ = (150, 146, 138) if hollow else tone
        head = who.box(0, 0, 8, 8, 8, skin_, 5, 0.6 if hollow else 0)
        x0, y0, w, h = head["front"]
        for side, rows in (("top", 32), ("back", 28), ("left", 16), ("right", 16), ("front", 8)):
            x, y, bw, bh = head[side]
            grain(who.img, (x, y, bw, min(bh, rows)), hair, 9)
        if hollow:                                      # nearly the same face
            for x in (5, 19):
                who.d.rectangle((x0 + x, y0 + 12, x0 + x + 7, y0 + 19), fill=(3, 2, 3, 255))
                who.d.point((x0 + x + 3, y0 + 16), fill=(230, 226, 214, 255))
            who.d.rectangle((x0 + 3, y0 + 23, x0 + 28, y0 + 28), fill=(6, 3, 4, 255))
            for x in range(4, 28, 3):
                who.d.line((x0 + x, y0 + 23, x0 + x, y0 + 28), fill=(196, 186, 160, 255))
        else:
            face(who, x0, y0, tone, eyes, False)
        body = who.box(16, 16, 8, 12, 4, top, 6)
        x, y, bw, bh = body["front"]
        if n == 0:                                      # a hoodie: strings and a pocket
            who.d.line((x + 12, y, x + 12, y + 12), fill=(236, 230, 220, 255))
            who.d.line((x + 19, y, x + 19, y + 14), fill=(236, 230, 220, 255))
            who.d.rectangle((x + 6, y + 28, x + 25, y + 40), outline=shade(top, -40))
        elif n == 1:                                    # a jacket: a zip, and a band across
            who.d.line((x + 16, y, x + 16, y + bh - 1), fill=shade(top, -60), width=2)
            who.d.rectangle((x, y + 16, x + bw - 1, y + 20), fill=(236, 216, 120, 255))
        else:                                           # a checked shirt
            for part in ("front", "back", "left", "right"):
                px, py, pw, ph = body[part]
                for k in range(2, ph, 8):
                    who.d.line((px, py + k, px + pw - 1, py + k), fill=shade(top, -44), width=2)
                for k in range(2, pw, 8):
                    who.d.line((px + k, py, px + k, py + ph - 1), fill=shade(top, 34))
        limbs(who, top, legs, skin_, (224, 224, 226) if n == 0 else (52, 44, 40), 6)
        hat = who.box(32, 0, 8, 8, 8, hair, 9)          # the hat layer: a fringe, long hair, or a beanie and a beard
        for side, (x, y, bw, bh) in hat.items():
            keep = {0: 6, 1: 32, 2: 10}[n] if side in ("back", "left", "right") else 32 if side == "top" else {0: 5, 1: 9, 2: 10}[n] if side == "front" else 0
            if keep < bh:
                who.img.paste((0, 0, 0, 0), (x, y + keep, x + bw, y + bh))
            if n == 2 and keep:
                grain(who.img, (x, y, bw, min(keep, bh)), (52, 60, 84), 7)
        if n == 1:
            x, y, bw, bh = hat["front"]
            for left in (x, x + bw - 4):
                grain(who.img, (left, y, 4, bh), hair, 9)
        if n == 2 and not hollow:
            grain(who.img, (x0 + 4, y0 + 23, 24, 9), hair, 9)
            who.d.line((x0 + 11, y0 + 26, x0 + 20, y0 + 26), fill=shade(hair, -90))
        save(who.img, f"textures/entity/helper_{n}{'_hollow' if hollow else ''}.png")
LANG["entity.dontwakeit.helper"] = "Another player"
LANG["entity.dontwakeit.given"] = "One of the Given"
LANG["entity.dontwakeit.snuffer"] = "Snuffer"
LANG["entity.dontwakeit.foreman"] = "The Foreman"
LANG["death.attack.dontwakeit.hurt"] = "%1$s was killed by %2$s"
LANG["death.attack.dontwakeit.hurt.item"] = "%1$s was killed by %2$s using %3$s"

# ---------------------------------------------------------------- the foreman, with a sack on his head, and the snuffer
who = Skin(64, 64)
SACK, WAIST = (150, 126, 88), (52, 50, 56)
head = who.box(0, 0, 8, 8, 8, SACK, 9, 0.5)
x, y, w, h = head["front"]
for k in range(3, 32, 5):                               # the weave
    for side in ("front", "back", "left", "right"):
        hx, hy, hw, hh = head[side]
        who.d.line((hx, hy + k, hx + hw - 1, hy + k), fill=shade(SACK, -22))
for ex in (9, 22):                                      # where eyes would push it in, and it's wet
    who.d.ellipse((x + ex - 4, y + 11, x + ex + 4, y + 19), fill=shade(SACK, -62))
    who.d.line((x + ex, y + 18, x + ex + 1, y + 27), fill=shade(SACK, -52), width=2)
who.d.line((x + 6, y + 24, x + 25, y + 26), fill=(18, 14, 12, 255), width=2)
for sx in range(7, 26, 3):                              # sewn shut
    who.d.line((x + sx, y + 22, x + sx + 1, y + 28), fill=(38, 30, 24, 255))
body = who.box(16, 16, 8, 12, 4, WAIST, 6, 0.7)
x, y, w, h = body["front"]
who.d.polygon((x + 10, y, x + 21, y, x + 16, y + 16), fill=shade(PAPER, -50))
for by in range(18, 44, 7):
    who.d.ellipse((x + 15, y + by, x + 17, y + by + 2), fill=BRASS + (255,))
who.d.line((x + 17, y + 22, x + 26, y + 27), fill=BRASS + (255,))                                 # a watch chain
for side in ("front", "back", "left", "right"):         # the rope round his neck
    hx, hy, hw, hh = body[side]
    who.d.line((hx, hy + 1, hx + hw - 1, hy + 1), fill=(128, 104, 66, 255), width=3)
limbs(who, WAIST, (40, 38, 42), (132, 126, 118), (30, 26, 26), 7)
save(who.img, "textures/entity/foreman.png")

snuffer, glow = Skin(64, 64), Skin(64, 64)
HIDE = (38, 34, 38)
body = snuffer.box(0, 0, 8, 5, 10, HIDE, 8, 0.4)
head = snuffer.box(0, 16, 9, 4, 6, HIDE, 8, 0.3)
jaw = snuffer.box(0, 27, 8, 2, 6, (54, 42, 44), 6)
for u, v, h_ in ((37, 0, 1), (37, 3, 7)):
    snuffer.box(u, v, 7 if h_ == 1 else 1, h_, 1, (28, 25, 28), 6)
HOT, WARM = (255, 224, 130, 255), (226, 112, 34, 255)
x, y, w, h = body["top"]                                # what it's eaten, showing through the cracks in its back
for k in range(5):
    cy = y + 5 + k * 7
    crack = [(x + 16 + rng.randint(-3, 3), cy)] + [(x + 16 + s_ * n_, cy + rng.randint(-3, 3)) for s_, n_ in ((1, 6), (1, 11))]
    left = [crack[0]] + [(x + 16 - n_, cy + rng.randint(-3, 3)) for n_ in (6, 11)]
    for line in (crack, left):
        for img in (snuffer, glow):
            img.d.line(line, fill=WARM, width=3)
            img.d.line(line, fill=HOT, width=1)
for part, up in ((head, False), (jaw, True)):           # teeth, and a furnace behind them
    x, y, w, h = part["front"]
    for img in (snuffer, glow):
        img.d.rectangle((x + 2, y if up else y + h - 7, x + w - 3, y + 5 if up else y + h - 1), fill=WARM)
    for tx in range(x + 1, x + w - 3, 4):
        tooth = (tx, y + 7, tx + 3, y + 7, tx + 1, y) if up else (tx, y + h - 9, tx + 3, y + h - 9, tx + 1, y + h - 1)
        snuffer.d.polygon(tooth, fill=(222, 212, 184, 255))
        glow.d.polygon(tooth, fill=(0, 0, 0, 0))
x, y, w, h = head["front"]
for ex in (7, 27):                                      # two pinprick eyes
    for img in (snuffer, glow):
        img.d.rectangle((x + ex, y + 2, x + ex + 1, y + 3), fill=HOT)
x, y, w, h = jaw["top"]
for img in (snuffer, glow):
    img.d.rectangle((x + 2, y + 2, x + w - 3, y + h - 3), fill=WARM)
save(snuffer.img, "textures/entity/snuffer.png")
save(glow.img, "textures/entity/snuffer_glow.png")
write_json("lang/en_us.json", dict(sorted(LANG.items())))
