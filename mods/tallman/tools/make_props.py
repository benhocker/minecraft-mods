"""Draws the prop textures and writes their block/item models and blockstates.

Run from the repo root:  python3 tools/make_props.py
All art here is drawn by this script. Models may point at vanilla textures by name
(minecraft:block/...), which the game supplies; nothing from Mojang is copied.
"""
import os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))  # paths below are relative to mods/tallman
import json
import math
import os
import random

from PIL import Image, ImageDraw

ROOT = "src/main/resources/assets/tallman"
TEX = f"{ROOT}/textures"
rng = random.Random(1890)

BLOOD = (120, 6, 10)
BLOOD_DARK = (70, 2, 6)
BLOOD_WET = (168, 18, 22)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write_json(path, data):
    path = f"{ROOT}/{path}"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def blob(draw, cx, cy, r, color, points=14):
    pts = []
    for i in range(points):
        a = i / points * math.tau
        rr = r * rng.uniform(0.65, 1.25)
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    draw.polygon(pts, fill=color)


def shade(img):
    """Darken blood edges and add a few wet highlights."""
    px = img.load()
    w, h = img.size
    out = img.copy()
    op = out.load()
    for y in range(h):
        for x in range(w):
            if px[x, y][3] == 0:
                continue
            edge = any(
                0 <= x + dx < w and 0 <= y + dy < h and px[x + dx, y + dy][3] == 0
                for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))
            )
            r, g, b, a = px[x, y]
            if edge:
                op[x, y] = BLOOD_DARK + (230,)
            elif rng.random() < 0.03:
                op[x, y] = BLOOD_WET + (255,)
            else:
                d = rng.randint(-10, 10)
                op[x, y] = (max(0, min(255, r + d)), g, b, a)
    return out


# ---------------------------------------------------------------- floor blood
def splatter(seed, size=64, pool=False):
    global rng
    rng = random.Random(seed)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    c = size / 2
    if pool:
        blob(d, c, c, size * 0.42, BLOOD + (245,), 22)
    else:
        blob(d, c + rng.uniform(-6, 6), c + rng.uniform(-6, 6), size * 0.22, BLOOD + (240,))
        for _ in range(5):
            a = rng.uniform(0, math.tau)
            dist = rng.uniform(size * 0.15, size * 0.42)
            blob(d, c + math.cos(a) * dist, c + math.sin(a) * dist, rng.uniform(2, 6), BLOOD + (240,), 9)
            # a streak back toward the middle
            d.line([(c, c), (c + math.cos(a) * dist, c + math.sin(a) * dist)], fill=BLOOD + (240,), width=rng.randint(2, 4))
    for _ in range(14):
        x, y = rng.uniform(2, size - 3), rng.uniform(2, size - 3)
        d.ellipse([x, y, x + rng.uniform(1, 3), y + rng.uniform(1, 3)], fill=BLOOD + (240,))
    return shade(img)


save(splatter(1), f"{TEX}/block/blood_1.png")
save(splatter(2), f"{TEX}/block/blood_2.png")
save(splatter(3, pool=True), f"{TEX}/block/blood_pool.png")

# ---------------------------------------------------------------- wall blood: smears and drips
rng = random.Random(4)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
d = ImageDraw.Draw(img)
for _ in range(3):  # hand smears
    x0, y0 = rng.uniform(6, 40), rng.uniform(4, 30)
    for k in range(4):
        d.line([(x0 + k * 4, y0), (x0 + k * 4 + rng.uniform(4, 12), y0 + rng.uniform(10, 22))], fill=BLOOD + (235,), width=3)
for _ in range(9):  # drips
    x = rng.uniform(4, 60)
    y0 = rng.uniform(4, 34)
    y1 = min(63, y0 + rng.uniform(10, 30))
    d.line([(x, y0), (x, y1)], fill=BLOOD + (235,), width=rng.choice([1, 2, 2, 3]))
    d.ellipse([x - 2, y1 - 1, x + 2, y1 + 2], fill=BLOOD + (235,))
save(shade(img), f"{TEX}/block/wall_blood.png")

# ---------------------------------------------------------------- corpse (64x64, 4 px per model pixel)
rng = random.Random(5)
img = Image.new("RGBA", (64, 64), (0, 0, 0, 255))
px = img.load()
SKIN = (172, 176, 160)      # grey-green, long dead
SHIRT = (88, 72, 54)
PANTS = (46, 48, 60)
HAIR = (54, 38, 26)


def region(x0, y0, w, h, color, amt=8):
    for y in range(y0, y0 + h):
        for x in range(x0, x0 + w):
            dd = rng.randint(-amt, amt)
            px[x, y] = tuple(max(0, min(255, v + dd)) for v in color) + (255,)


region(0, 0, 28, 28, SKIN)                 # face (head top), uv 0,0 -> 7,7
region(28, 0, 32, 48, SHIRT)               # torso top, uv 7,0 -> 15,12
region(0, 28, 12, 36, SHIRT)               # arm top, uv 0,7 -> 3,16
region(12, 28, 16, 36, PANTS)              # leg top, uv 3,7 -> 7,16
region(28, 48, 16, 16, SHIRT)              # cloth side, uv 7,12 -> 11,16
region(44, 48, 8, 16, SKIN)                # skin side, uv 11,12 -> 13,16
region(52, 48, 12, 16, HAIR)               # hair side, uv 13,12 -> 16,16
d = ImageDraw.Draw(img)
d.rectangle([0, 0, 27, 6], fill=HAIR + (255,))                       # hairline
for ex in (6, 17):                                                   # sunken closed eyes
    d.rectangle([ex, 10, ex + 5, 13], fill=(70, 70, 62, 255))
    d.line([(ex, 12), (ex + 5, 12)], fill=(30, 28, 26, 255), width=1)
d.rectangle([9, 19, 18, 22], fill=(40, 10, 12, 255))                  # slack mouth
for _ in range(6):                                                   # blood on face and shirt
    blob(d, rng.uniform(2, 26), rng.uniform(14, 27), rng.uniform(2, 4), BLOOD + (255,), 8)
for _ in range(10):
    blob(d, rng.uniform(30, 58), rng.uniform(4, 44), rng.uniform(3, 7), BLOOD + (255,), 10)
d.line([(30, 20), (56, 24)], fill=BLOOD_DARK + (255,), width=3)       # the wound
for _ in range(4):
    blob(d, rng.uniform(1, 26), rng.uniform(30, 62), rng.uniform(2, 4), BLOOD + (255,), 8)
save(img, f"{TEX}/block/corpse.png")

# ---------------------------------------------------------------- bloody sign boards (96x40 = 24x10 model px at 4x)
STROKES = {  # each letter: polylines in a 4-wide, 6-tall grid
    "A": [[(0, 6), (2, 0), (4, 6)], [(1, 3.5), (3, 3.5)]],
    "B": [[(0, 6), (0, 0), (3, 0), (3.6, 1.4), (3, 3), (0, 3)], [(3, 3), (4, 4.5), (3, 6), (0, 6)]],
    "C": [[(4, 0.5), (1, 0), (0, 3), (1, 6), (4, 5.5)]],
    "D": [[(0, 0), (0, 6), (3, 5.5), (4, 3), (3, 0.5), (0, 0)]],
    "E": [[(4, 0), (0, 0), (0, 6), (4, 6)], [(0, 3), (3, 3)]],
    "G": [[(4, 0.5), (1, 0), (0, 3), (1, 6), (4, 6), (4, 3.5), (2.2, 3.5)]],
    "H": [[(0, 0), (0, 6)], [(4, 0), (4, 6)], [(0, 3), (4, 3)]],
    "I": [[(2, 0), (2, 6)]],
    "K": [[(0, 0), (0, 6)], [(4, 0), (0, 3.5), (4, 6)]],
    "L": [[(0, 0), (0, 6), (4, 6)]],
    "M": [[(0, 6), (0, 0), (2, 3), (4, 0), (4, 6)]],
    "N": [[(0, 6), (0, 0), (4, 6), (4, 0)]],
    "O": [[(2, 0), (0, 1.5), (0, 4.5), (2, 6), (4, 4.5), (4, 1.5), (2, 0)]],
    "R": [[(0, 6), (0, 0), (3, 0), (4, 1.5), (3, 3), (0, 3), (4, 6)]],
    "S": [[(4, 0.5), (1, 0), (0, 1.5), (4, 4.5), (3, 6), (0, 5.5)]],
    "T": [[(0, 0), (4, 0)], [(2, 0), (2, 6)]],
    "U": [[(0, 0), (0, 5), (2, 6), (4, 5), (4, 0)]],
    "Y": [[(0, 0), (2, 3), (4, 0)], [(2, 3), (2, 6)]],
}


def wood_board(w, h):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    p = img.load()
    plank_h = h // 3
    for y in range(h):
        for x in range(w):
            plank = y // plank_h
            base = (186 - plank * 10, 168 - plank * 9, 136 - plank * 8)   # bleached, weathered wood
            grain = int(7 * math.sin(x * 0.3 + plank * 2.1 + math.sin(y * 0.7) * 0.6))
            dd = rng.randint(-6, 6) + grain
            c = tuple(max(0, min(255, v + dd)) for v in base)
            if y % plank_h == 0:
                c = (96, 82, 62)
            p[x, y] = c + (255,)
    d = ImageDraw.Draw(img)
    for (x, y) in ((3, 3), (w - 6, 3), (3, h - 6), (w - 6, h - 6)):   # rusty nails
        d.rectangle([x, y, x + 2, y + 2], fill=(90, 60, 44, 255))
    # rot only at the very edges, away from the writing
    for _ in range(14):
        x = rng.choice([rng.uniform(0, 2), rng.uniform(w - 3, w - 1)])
        y = rng.uniform(0, h - 1)
        d.ellipse([x, y, x + 2, y + 2], fill=(110, 92, 68, 255))
    return img


def scrawl(img, text, seed):
    """Write text in shaky, dripping blood, fitted to the board."""
    r = random.Random(seed)
    d = ImageDraw.Draw(img)
    w, h = img.size
    words = text.split()
    lines = [text]
    if len(text) > 7:
        best = min(range(1, len(words)), key=lambda k: abs(len(" ".join(words[:k])) - len(" ".join(words[k:]))))
        lines = [" ".join(words[:best]), " ".join(words[best:])]
    line_h = (h - 6) / len(lines)
    for li, line in enumerate(lines):
        n = len(line)
        cell = min((w - 8) / max(n, 1), line_h * 0.95)
        sx = cell / 5.0
        sy = line_h * 0.72 / 6.0
        x0 = (w - n * cell) / 2 + cell * 0.06
        y0 = 3 + li * line_h + line_h * 0.1
        slant = r.uniform(-0.03, 0.03) * cell
        for i, ch in enumerate(line):
            if ch == " ":
                continue
            ox = x0 + i * cell + r.uniform(-0.8, 0.8)
            oy = y0 + r.uniform(-1.0, 1.0) + (i - n / 2) * slant
            width = max(3, int(cell / 3.6))
            for stroke in STROKES[ch]:
                pts = [(ox + x * sx + r.uniform(-0.7, 0.7), oy + y * sy + r.uniform(-0.7, 0.7)) for x, y in stroke]
                d.line(pts, fill=BLOOD_DARK + (255,), width=width + 2, joint="curve")   # soaked-in edge
                d.line(pts, fill=BLOOD + (255,), width=width, joint="curve")
                if r.random() < 0.25:   # a short drip off the bottom of a stroke
                    bx, by = max(pts, key=lambda p: p[1])
                    length = r.uniform(2, line_h * 0.18)
                    d.line([(bx, by), (bx, min(h - 2, by + length))], fill=BLOOD + (255,), width=2)
                    d.ellipse([bx - 1.5, min(h - 3, by + length), bx + 1.5, min(h - 1, by + length + 3)], fill=BLOOD + (255,))
    return img


MESSAGES = ["GET OUT", "TURN BACK", "HE SEES YOU", "RUN", "HE IS HOME", "DONT LOOK AT HIM"]
for i, msg in enumerate(MESSAGES):
    rng = random.Random(100 + i)
    save(scrawl(wood_board(128, 64), msg, 200 + i), f"{TEX}/block/bloody_sign_{i}.png")

# ---------------------------------------------------------------- items
rng = random.Random(7)
hat = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
hp = hat.load()
for y in range(32):
    for x in range(32):
        dd = rng.randint(-5, 5)
        hp[x, y] = (18 + dd, 18 + dd, 20 + dd, 255)
for y in range(12, 16):
    for x in range(32):
        hp[x, y] = (150 + rng.randint(-10, 10), 16, 18, 255)   # ribbon band (rows 12-15)
save(hat, f"{TEX}/item/top_hat.png")

# pocket watch: tarnished gold case, cracked face, hands near midnight
w = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(w)
d.ellipse([2, 3, 13, 14], fill=(150, 118, 46, 255), outline=(90, 66, 22, 255))
d.ellipse([4, 5, 11, 12], fill=(222, 214, 190, 255))
d.rectangle([6, 0, 9, 2], fill=(150, 118, 46, 255))
d.line([(7.5, 8.5), (7.5, 5.5)], fill=(20, 20, 20, 255))
d.line([(7.5, 8.5), (6, 7)], fill=(20, 20, 20, 255))
d.line([(9, 6), (10, 10)], fill=(120, 110, 96, 255))     # crack
w.putpixel((5, 10), BLOOD + (255,))
w.putpixel((6, 11), BLOOD + (255,))
save(w, f"{TEX}/item/pocket_watch.png")

# diary page: torn yellowed paper, scribbles, a bloody thumbprint
pg = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(pg)
d.polygon([(2, 1), (13, 2), (14, 9), (12, 11), (13, 15), (3, 14), (2, 8)], fill=(214, 198, 156, 255), outline=(150, 132, 92, 255))
for y in (4, 6, 8, 10):
    d.line([(4, y), (11 - (y % 3), y)], fill=(60, 50, 44, 255))
d.ellipse([9, 10, 12, 13], fill=BLOOD + (255,))
save(pg, f"{TEX}/item/diary_page.png")

# ---------------------------------------------------------------- models and blockstates
def face(tex, uv=None, cull=None):
    f = {"texture": tex}
    if uv:
        f["uv"] = uv
    if cull:
        f["cullface"] = cull
    return f


# blood: random splatter and rotation
write_json("models/block/blood_1.json", {
    "parent": "minecraft:block/block", "ambientocclusion": False,
    "textures": {"particle": "tallman:block/blood_1", "blood": "tallman:block/blood_1"},
    "elements": [{"from": [0, 0.25, 0], "to": [16, 0.25, 16],
                  "faces": {"up": face("#blood"), "down": face("#blood")}}]})
write_json("models/block/blood_2.json", {"parent": "tallman:block/blood_1",
                                         "textures": {"particle": "tallman:block/blood_2", "blood": "tallman:block/blood_2"}})
write_json("blockstates/blood.json", {"variants": {"": [
    {"model": f"tallman:block/blood_{n}", "y": r} for n in (1, 2) for r in (0, 90, 180, 270)]}})
write_json("items/blood.json", {"model": {"type": "minecraft:model", "model": "tallman:item/blood"}})
write_json("models/item/blood.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tallman:block/blood_1"}})

HORIZONTAL = {"north": 0, "east": 90, "south": 180, "west": 270}

# wall blood: a plane just in front of the wall, facing out
write_json("models/block/wall_blood.json", {
    "parent": "minecraft:block/block", "ambientocclusion": False,
    "textures": {"particle": "tallman:block/wall_blood", "blood": "tallman:block/wall_blood"},
    "elements": [{"from": [0, 0, 15.75], "to": [16, 16, 15.75],
                  "faces": {"north": face("#blood"), "south": face("#blood")}}]})
write_json("blockstates/wall_blood.json", {"variants": {
    f"facing={f}": {"model": "tallman:block/wall_blood", "y": r} for f, r in HORIZONTAL.items()}})
write_json("items/wall_blood.json", {"model": {"type": "minecraft:model", "model": "tallman:item/wall_blood"}})
write_json("models/item/wall_blood.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tallman:block/wall_blood"}})

# corpse: lying on its back, head in this block, legs reaching one block north (before rotation)
C = "#corpse"
cloth, skin, hair = [7, 12, 11, 16], [11, 12, 13, 16], [13, 12, 16, 16]


def part(frm, to, top_uv, side_uv):
    return {"from": frm, "to": to, "faces": {
        "up": face(C, top_uv), "north": face(C, side_uv), "south": face(C, side_uv),
        "east": face(C, side_uv), "west": face(C, side_uv), "down": face(C, side_uv)}}


write_json("models/block/corpse.json", {
    "parent": "minecraft:block/block",
    "textures": {"particle": "tallman:block/corpse", "corpse": "tallman:block/corpse", "pool": "tallman:block/blood_pool"},
    "elements": [
        {"from": [-6, 0.2, -16], "to": [22, 0.2, 18], "faces": {"up": {"texture": "#pool", "uv": [0, 0, 16, 16]}}},
        {"from": [4.5, 0, 8.5], "to": [11.5, 6, 15.5], "faces": {
            "up": face(C, [0, 0, 7, 7]), "north": face(C, skin), "south": face(C, hair),
            "east": face(C, hair), "west": face(C, hair), "down": face(C, hair)}},
        part([4, 0, -3.5], [12, 4, 8.5], [7, 0, 15, 12], cloth),
        part([1, 0, -2.5], [4, 3, 8.5], [0, 7, 3, 16], cloth),
        part([12, 0, -1], [15, 3, 9.5], [0, 7, 3, 16], cloth),
        part([4, 0, -15.5], [7.8, 4, -3.5], [3, 7, 7, 16], cloth),
        part([8.2, 0, -15], [12, 4, -3.5], [3, 7, 7, 16], cloth),
    ]})
write_json("blockstates/corpse.json", {"variants": {
    f"facing={f}": {"model": "tallman:block/corpse", "y": r} for f, r in HORIZONTAL.items()}})
write_json("items/corpse.json", {"model": {"type": "minecraft:model", "model": "tallman:item/corpse"}})
write_json("models/item/corpse.json", {"parent": "tallman:block/corpse", "display": {
    "gui": {"rotation": [30, 225, 0], "translation": [0, 1, 0], "scale": [0.4, 0.4, 0.4]},
    "ground": {"translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
    "fixed": {"scale": [0.4, 0.4, 0.4]},
    "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.3, 0.3, 0.3]},
    "firstperson_righthand": {"rotation": [0, 45, 0], "scale": [0.3, 0.3, 0.3]}}})

# bloody signs: a board 2 blocks wide and 1 high, either on a post or flat against a wall
PLANK = "minecraft:block/dark_oak_planks"
for i in range(len(MESSAGES)):
    board = lambda frm, to: {"from": frm, "to": to, "faces": {
        "north": face("#front", uv=[0, 0, 16, 16]), "south": face("#wood"), "east": face("#wood"), "west": face("#wood"),
        "up": face("#wood"), "down": face("#wood")}}
    write_json(f"models/block/bloody_sign_{i}.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": PLANK, "wood": PLANK, "front": f"tallman:block/bloody_sign_{i}", "post": "minecraft:block/dark_oak_log"},
        "elements": [
            {"from": [7, 0, 8.5], "to": [9, 16, 10.5], "faces": {d: face("#post") for d in ("north", "south", "east", "west", "up", "down")}},
            board([-8, 10, 7.5], [24, 26, 8.5]),
        ]})
    write_json(f"models/block/bloody_wall_sign_{i}.json", {
        "parent": "minecraft:block/block",
        "textures": {"particle": PLANK, "wood": PLANK, "front": f"tallman:block/bloody_sign_{i}"},
        "elements": [board([-8, 0, 14.75], [24, 16, 15.75])]})
for kind in ("bloody_sign", "bloody_wall_sign"):
    write_json(f"blockstates/{kind}.json", {"variants": {
        f"facing={f},message={i}": {"model": f"tallman:block/{kind}_{i}", "y": r}
        for f, r in HORIZONTAL.items() for i in range(len(MESSAGES))}})
    write_json(f"items/{kind}.json", {"model": {"type": "minecraft:model", "model": f"tallman:item/{kind}"}})
    write_json(f"models/item/{kind}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tallman:block/bloody_sign_0"}})

# hollow bookshelf: just the vanilla bookshelf look
write_json("blockstates/hollow_bookshelf.json", {"variants": {"": {"model": "tallman:block/hollow_bookshelf"}}})
write_json("models/block/hollow_bookshelf.json", {"parent": "minecraft:block/bookshelf"})
write_json("items/hollow_bookshelf.json", {"model": {"type": "minecraft:model", "model": "tallman:block/hollow_bookshelf"}})

# items
write_json("items/pocket_watch.json", {"model": {"type": "minecraft:model", "model": "tallman:item/pocket_watch"}})
write_json("models/item/pocket_watch.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tallman:item/pocket_watch"}})
write_json("items/diary_page.json", {"model": {"type": "minecraft:model", "model": "tallman:item/diary_page"}})
write_json("models/item/diary_page.json", {"parent": "minecraft:item/generated", "textures": {"layer0": "tallman:item/diary_page"}})

# top hat: a real 3D hat, so it sits on your head when worn
H = "#hat"
write_json("items/top_hat.json", {"model": {"type": "minecraft:model", "model": "tallman:item/top_hat"}})
write_json("models/item/top_hat.json", {
    "textures": {"particle": "tallman:item/top_hat", "hat": "tallman:item/top_hat"},
    "elements": [
        {"from": [2, 0, 2], "to": [14, 1, 14], "faces": {d: face(H, [0, 0, 16, 2] if d not in ("up", "down") else [0, 0, 16, 16]) for d in ("north", "south", "east", "west", "up", "down")}},
        {"from": [4.5, 1, 4.5], "to": [11.5, 10, 11.5], "faces": {d: face(H, [0, 0, 16, 16]) for d in ("north", "south", "east", "west", "up")}},
        {"from": [4.3, 1, 4.3], "to": [11.7, 3, 11.7], "faces": {d: face(H, [0, 6, 16, 8]) for d in ("north", "south", "east", "west")}},
    ],
    "display": {
        "head": {"translation": [0, 14.5, 0], "scale": [1.1, 1.1, 1.1]},
        "gui": {"rotation": [25, 45, 0], "translation": [0, -1, 0], "scale": [0.9, 0.9, 0.9]},
        "ground": {"translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
        "fixed": {"translation": [0, -2, 0]},
        "thirdperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 1, 0], "scale": [0.5, 0.5, 0.5]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 2, 0], "scale": [0.5, 0.5, 0.5]},
    }})
# ---------------------------------------------------------------- locked door (slams shut when he catches you)
door = Image.new("RGBA", (16, 16))
r = random.Random(7)
for y in range(16):
    for x in range(16):
        v = 46 + r.randint(-6, 6) + (8 if x % 4 == 0 else 0) * -1
        door.putpixel((x, y), (v, int(v * 0.68), int(v * 0.48), 255))
d = ImageDraw.Draw(door)
for y in (2, 13):
    d.rectangle([0, y, 15, y + 1], fill=(48, 48, 52, 255))
    for x in (2, 7, 12):
        door.putpixel((x, y), (110, 110, 116, 255))
d.rectangle([11, 7, 13, 9], fill=(30, 30, 32, 255))       # lock plate
door.putpixel((12, 8), (0, 0, 0, 255))
for (x, y) in ((4, 9), (5, 10), (4, 11), (6, 6)):
    door.putpixel((x, y), BLOOD + (255,))
save(door, f"{TEX}/block/locked_door.png")
write_json("blockstates/locked_door.json", {"variants": {"": {"model": "tallman:block/locked_door"}}})
write_json("models/block/locked_door.json", {"parent": "minecraft:block/cube_all", "textures": {"all": "tallman:block/locked_door"}})
write_json("items/locked_door.json", {"model": {"type": "minecraft:model", "model": "tallman:block/locked_door"}})

# ---------------------------------------------------------------- the map four diary pages make
# Parchment with a red needle: 16 frames, one per direction, like a compass.
FRAMES = 16
for i in range(FRAMES):
    m = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    d = ImageDraw.Draw(m)
    d.polygon([(1, 2), (6, 1), (8, 2), (14, 1), (15, 8), (14, 14), (9, 15), (7, 14), (2, 15), (1, 9)],
              fill=(206, 188, 144, 255), outline=(120, 98, 62, 255))
    for (a, b2) in (((3, 4), (6, 6)), ((10, 11), (13, 12)), ((3, 12), (5, 10))):
        d.line([a, b2], fill=(150, 128, 90, 255))
    d.line([(8, 1), (8, 15)], fill=(176, 156, 112, 255))            # fold
    d.line([(1, 8), (15, 8)], fill=(176, 156, 112, 255))
    ang = i / FRAMES * 2 * math.pi                                   # 0 = straight up (ahead)
    cx, cy = 7.5, 8.0
    tip = (cx + math.sin(ang) * 5.5, cy - math.cos(ang) * 5.5)
    tail = (cx - math.sin(ang) * 3.0, cy + math.cos(ang) * 3.0)
    d.line([tail, (cx, cy)], fill=(40, 34, 30, 255), width=1)
    d.line([(cx, cy), tip], fill=BLOOD_WET + (255,), width=2)
    m.putpixel((round(tip[0]), round(tip[1])), BLOOD + (255,))
    save(m, f"{TEX}/item/mansion_map_{i:02d}.png")
    write_json(f"models/item/mansion_map_{i:02d}.json", {"parent": "minecraft:item/generated",
                                                         "textures": {"layer0": f"tallman:item/mansion_map_{i:02d}"}})
# Same shape as the vanilla compass: points at the lodestone target the mod sets on the map.
entries = [{"threshold": 0.0, "model": {"type": "minecraft:model", "model": "tallman:item/mansion_map_00"}}]
for i in range(1, FRAMES):
    entries.append({"threshold": i - 0.5, "model": {"type": "minecraft:model", "model": f"tallman:item/mansion_map_{i:02d}"}})
entries.append({"threshold": FRAMES - 0.5, "model": {"type": "minecraft:model", "model": "tallman:item/mansion_map_00"}})
spin = {"type": "minecraft:range_dispatch", "property": "minecraft:compass", "target": "none", "scale": float(FRAMES),
        "entries": entries}
write_json("items/mansion_map.json", {"model": {
    "type": "minecraft:condition", "property": "minecraft:has_component", "component": "minecraft:lodestone_tracker",
    "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:compass", "target": "lodestone",
                "scale": float(FRAMES), "entries": entries},
    "on_false": spin}})

print("props written")
