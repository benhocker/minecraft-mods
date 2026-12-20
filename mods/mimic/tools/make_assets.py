"""Draws every texture of The Mimic and writes the item models.

Run from anywhere:  python3 mods/mimic/tools/make_assets.py
All art is drawn here (our own pixels, no Mojang or mod textures). It writes the same files
on every run, so rerun it after a change and commit the output.
"""
import json
import math
import os
import random

from PIL import Image, ImageDraw

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))  # paths below are relative to mods/mimic
ROOT = "src/main/resources/assets/mimic"
TEX = f"{ROOT}/textures"

FRAME = (34, 24, 44)
FRAME_HI = (70, 52, 86)
GLASS = (168, 186, 204)
GLASS_HI = (220, 232, 244)
GLASS_DARK = (96, 112, 134)
CRACK = (36, 34, 44)
PURPLE = (120, 40, 170)
PURPLE_HI = (176, 96, 226)
PAPER = (196, 192, 180)
PAPER_DARK = (140, 134, 122)
INK = (52, 30, 70)


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path)


def write_json(path, data):
    path = f"{ROOT}/{path}"
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def simple_item(name, texture=None):
    texture = texture or name
    write_json(f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"mimic:item/{name}"}})
    write_json(f"models/item/{name}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"mimic:item/{texture}"}})


def rgba(c, a=255):
    return tuple(c) + (a,)


def jitter(rng, c, amt=8):
    d = rng.randint(-amt, amt)
    return tuple(max(0, min(255, v + d)) for v in c) + (255,)


def crack(d, rng, start, steps, length, color):
    x, y = start
    ang = rng.uniform(0, 2 * math.pi)
    for _ in range(steps):
        ang += rng.uniform(-0.9, 0.9)
        nx, ny = x + math.cos(ang) * length, y + math.sin(ang) * length
        d.line([(x, y), (nx, ny)], fill=rgba(color))
        x, y = nx, ny


# ---------------------------------------------------------------- mod icon (64x64)
rng = random.Random(4242)
icon = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
d = ImageDraw.Draw(icon)
d.ellipse([8, 2, 55, 61], fill=rgba(FRAME), outline=rgba(FRAME_HI))
d.ellipse([13, 7, 50, 56], fill=rgba(GLASS_DARK))
for y in range(8, 56):
    for x in range(14, 50):
        if icon.getpixel((x, y))[:3] == GLASS_DARK:
            t = (y - 8) / 48
            icon.putpixel((x, y), jitter(rng, tuple(int(GLASS[i] * (1 - t) + GLASS_DARK[i] * t) for i in range(3)), 4))
# a figure in the glass that isn't you
d.ellipse([25, 16, 38, 30], fill=rgba((40, 40, 52)))
d.polygon([(19, 50), (22, 36), (31, 31), (41, 36), (44, 50)], fill=rgba((40, 40, 52)))
icon.putpixel((29, 23), (240, 240, 255, 255))
icon.putpixel((34, 23), (240, 240, 255, 255))
d.line([(18, 12), (22, 9)], fill=rgba(GLASS_HI), width=2)
crack(d, rng, (40, 18), 6, 4, CRACK)
crack(d, rng, (40, 18), 5, 4, CRACK)
crack(d, rng, (40, 18), 4, 3, CRACK)
save(icon, f"{ROOT}/icon.png")

# ---------------------------------------------------------------- cracked mirror (the trophy)
rng = random.Random(77)
m = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(m)
d.line([(4, 15), (7, 10)], fill=rgba(FRAME), width=2)          # handle
d.ellipse([5, 1, 14, 11], fill=rgba(FRAME), outline=rgba(FRAME_HI))
d.ellipse([6, 2, 13, 10], fill=rgba(GLASS))
d.point([(7, 3), (8, 3), (7, 4)], fill=rgba(GLASS_HI))
d.line([(10, 3), (9, 6), (11, 8)], fill=rgba(CRACK))
d.line([(9, 6), (7, 8)], fill=rgba(CRACK))
save(m, f"{TEX}/item/cracked_mirror.png")
simple_item("cracked_mirror")

# ---------------------------------------------------------------- name page
p = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
d = ImageDraw.Draw(p)
d.polygon([(2, 2), (12, 1), (14, 6), (13, 14), (8, 13), (3, 15), (2, 9)], fill=rgba(PAPER), outline=rgba(PAPER_DARK))
for y, (x0, x1) in zip((4, 6, 8, 10), ((4, 11), (4, 9), (5, 12), (4, 8))):
    d.line([(x0, y), (x1, y)], fill=rgba(INK))
d.line([(6, 11), (10, 12)], fill=rgba(PURPLE_HI))
save(p, f"{TEX}/item/name_page.png")
simple_item("name_page")

# ---------------------------------------------------------------- shrine map: one 32x32 drawing, four torn quarters
rng = random.Random(1313)
full = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
d = ImageDraw.Draw(full)
d.rectangle([1, 1, 30, 30], fill=rgba((200, 184, 146)))
for _ in range(60):
    x, y = rng.randint(1, 30), rng.randint(1, 30)
    full.putpixel((x, y), jitter(rng, (184, 166, 126), 10))
d.line([(3, 28), (8, 22), (12, 21), (15, 17), (16, 15)], fill=rgba((120, 60, 40)))   # the path
d.line([(28, 4), (24, 9), (20, 12), (16, 15)], fill=rgba((120, 60, 40)))
for (x, y) in ((6, 6), (9, 4), (25, 25), (22, 27), (27, 20)):                         # trees
    d.point([(x, y), (x - 1, y + 1), (x + 1, y + 1)], fill=rgba((60, 90, 50)))
d.rectangle([14, 13, 18, 17], fill=rgba(FRAME))                                        # the shrine
d.point([(15, 14), (16, 15), (17, 16)], fill=rgba(GLASS_HI))
d.line([(13, 12), (19, 18)], fill=rgba(PURPLE_HI))
d.line([(19, 12), (13, 18)], fill=rgba(PURPLE_HI))
PIECES = {"nw": (0, 0), "ne": (16, 0), "sw": (0, 16), "se": (16, 16)}
for name, (ox, oy) in PIECES.items():
    q = full.crop((ox, oy, ox + 16, oy + 16))
    # tear the two inside edges
    tr = random.Random(name)
    for i in range(16):
        inner_x = 15 if ox == 0 else 0
        inner_y = 15 if oy == 0 else 0
        for k in range(tr.randint(0, 2)):
            xx = inner_x - k if ox == 0 else inner_x + k
            q.putpixel((xx, i), (0, 0, 0, 0))
        for k in range(tr.randint(0, 2)):
            yy = inner_y - k if oy == 0 else inner_y + k
            q.putpixel((i, yy), (0, 0, 0, 0))
    save(q, f"{TEX}/item/map_piece_{name}.png")
    simple_item(f"map_piece_{name}")

# the whole map: parchment with a purple needle, 16 frames like a compass
FRAMES = 16
for i in range(FRAMES):
    mm = full.resize((16, 16), Image.NEAREST).copy()
    d = ImageDraw.Draw(mm)
    ang = i / FRAMES * 2 * math.pi
    cx, cy = 7.5, 8.0
    tip = (cx + math.sin(ang) * 5.5, cy - math.cos(ang) * 5.5)
    tail = (cx - math.sin(ang) * 3.0, cy + math.cos(ang) * 3.0)
    d.line([tail, (cx, cy)], fill=rgba((40, 34, 30)))
    d.line([(cx, cy), tip], fill=rgba(PURPLE_HI), width=2)
    mm.putpixel((round(tip[0]), round(tip[1])), rgba(PURPLE))
    save(mm, f"{TEX}/item/shrine_map_{i:02d}.png")
    write_json(f"models/item/shrine_map_{i:02d}.json", {"parent": "minecraft:item/generated",
                                                        "textures": {"layer0": f"mimic:item/shrine_map_{i:02d}"}})
entries = [{"threshold": 0.0, "model": {"type": "minecraft:model", "model": "mimic:item/shrine_map_00"}}]
for i in range(1, FRAMES):
    entries.append({"threshold": i - 0.5, "model": {"type": "minecraft:model", "model": f"mimic:item/shrine_map_{i:02d}"}})
entries.append({"threshold": FRAMES - 0.5, "model": {"type": "minecraft:model", "model": "mimic:item/shrine_map_00"}})
write_json("items/shrine_map.json", {"model": {
    "type": "minecraft:condition", "property": "minecraft:has_component", "component": "minecraft:lodestone_tracker",
    "on_true": {"type": "minecraft:range_dispatch", "property": "minecraft:compass", "target": "lodestone",
                "scale": float(FRAMES), "entries": entries},
    "on_false": {"type": "minecraft:range_dispatch", "property": "minecraft:compass", "target": "none",
                 "scale": float(FRAMES), "entries": entries}}})

# ---------------------------------------------------------------- mimic armor: mirror-silver with purple glints
rng = random.Random(909)


def mirror_fill(img, box, seed):
    r = random.Random(seed)
    x0, y0, x1, y1 = box
    for y in range(y0, y1):
        for x in range(x0, x1):
            t = ((x - x0) + (y - y0)) % 9
            base = GLASS_HI if t < 2 else GLASS if t < 6 else GLASS_DARK
            img.putpixel((x, y), jitter(r, base, 6))
    for _ in range(max(1, (x1 - x0) * (y1 - y0) // 40)):
        img.putpixel((r.randrange(x0, x1), r.randrange(y0, y1)), rgba(PURPLE_HI))


def item_icon(name, shape):
    img = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    mask = Image.new("L", (16, 16), 0)
    ImageDraw.Draw(mask).polygon(shape, fill=255)
    fill = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    mirror_fill(fill, (0, 0, 16, 16), name)
    img.paste(fill, (0, 0), mask)
    d = ImageDraw.Draw(img)
    d.polygon(shape, outline=rgba(FRAME))
    save(img, f"{TEX}/item/{name}.png")
    simple_item(name)


item_icon("mimic_helmet", [(3, 4), (5, 2), (10, 2), (12, 4), (12, 10), (10, 10), (10, 7), (5, 7), (5, 10), (3, 10)])
item_icon("mimic_chestplate", [(2, 2), (6, 2), (8, 4), (9, 2), (13, 2), (14, 7), (12, 7), (12, 14), (3, 14), (3, 7), (1, 7)])
item_icon("mimic_leggings", [(3, 2), (12, 2), (12, 14), (9, 14), (8, 6), (7, 6), (6, 14), (3, 14)])
item_icon("mimic_boots", [(2, 7), (5, 7), (5, 11), (7, 12), (7, 14), (1, 14)])
# boots: two of them
img = Image.open(f"{TEX}/item/mimic_boots.png")
img.paste(img.crop((0, 0, 8, 16)), (8, -2), img.crop((0, 0, 8, 16)))
save(img, f"{TEX}/item/mimic_boots.png")

# worn armor: the vanilla 64x32 humanoid layout. Head (0..32, 0..16) for the helmet; body, arms and
# legs (0..56, 16..32). The hat overlay (32..64, 0..16) stays empty.
for layer, boxes in {"humanoid": [(0, 0, 32, 16), (0, 16, 56, 32)],
                     "humanoid_leggings": [(0, 16, 40, 32)]}.items():
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    for i, box in enumerate(boxes):
        mirror_fill(img, box, f"{layer}{i}")
    # a dark seam along the cube edges so it reads as plates
    d = ImageDraw.Draw(img)
    if layer == "humanoid":
        d.rectangle([8, 0, 23, 7], outline=rgba(FRAME_HI))   # head top/bottom
        d.line([(0, 15), (31, 15)], fill=rgba(FRAME))         # helmet rim
    save(img, f"{TEX}/entity/equipment/{layer}/mimic.png")
write_json("equipment/mimic.json", {"layers": {
    "humanoid": [{"texture": "mimic:mimic"}],
    "humanoid_leggings": [{"texture": "mimic:mimic"}],
}})

print("mimic assets written")
