"""Builds The Mimic's structures as structure templates (.nbt), block by block.

Run from anywhere:  python3 mods/mimic/tools/make_structures.py

Writes src/main/resources/data/mimic/structure/{victim_camp,victim_lean_to,victim_mirror_camp,mirror_shrine}.nbt.
The same files every run; commit the output.

Camps: template y=0 is the ground layer (placed one block below the surface).
Shrine: y=GROUND is the ground layer; everything under it is the buried chamber and the shaft.
"""
import os
import random

os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))  # paths below are relative to mods/mimic
import nbt  # noqa: E402  (tools/ is on the path because this file lives there)

DATA_VERSION = 5141
OUT = "src/main/resources/data/mimic/structure"


class Build:
    def __init__(self, sx, sy, sz, seed):
        self.size = (sx, sy, sz)
        self.blocks = {}
        self.nbts = {}
        self.rng = random.Random(seed)

    def set(self, x, y, z, block, **props):
        sx, sy, sz = self.size
        if 0 <= x < sx and 0 <= y < sy and 0 <= z < sz:
            self.blocks[(x, y, z)] = (block if ":" in block else "minecraft:" + block, tuple(sorted(props.items())))
            self.nbts.pop((x, y, z), None)

    def get(self, x, y, z):
        b = self.blocks.get((x, y, z))
        return b[0] if b else None

    def fill(self, x0, y0, z0, x1, y1, z1, block, **props):
        for x in range(min(x0, x1), max(x0, x1) + 1):
            for y in range(min(y0, y1), max(y0, y1) + 1):
                for z in range(min(z0, z1), max(z0, z1) + 1):
                    self.set(x, y, z, block, **props)

    def air(self, x0, y0, z0, x1, y1, z1):
        self.fill(x0, y0, z0, x1, y1, z1, "air")

    def chest(self, x, y, z, facing, table):
        self.set(x, y, z, "chest", facing=facing, type="single", waterlogged="false")
        self.nbts[(x, y, z)] = {"id": "minecraft:chest", "LootTable": "mimic:chests/" + table}

    def barrel(self, x, y, z, table):
        self.set(x, y, z, "barrel", facing="up", open="false")
        self.nbts[(x, y, z)] = {"id": "minecraft:barrel", "LootTable": "mimic:chests/" + table}

    def sign(self, x, y, z, rotation, *lines, wood="spruce"):
        """A waxed standing sign with up to four lines (so it can't be edited by accident)."""
        lines = list(lines) + [""] * (4 - len(lines))
        self.set(x, y, z, f"{wood}_sign", rotation=str(rotation), waterlogged="false")
        self.nbts[(x, y, z)] = {
            "id": "minecraft:sign",
            "front_text": {"messages": lines, "color": "black", "has_glowing_text": False},
            "back_text": {"messages": ["", "", "", ""], "color": "black", "has_glowing_text": False},
            "is_waxed": True,
        }

    def scatter(self, x0, z0, x1, z1, y, block, chance, **props):
        """Put block on empty spots of layer y with the given chance."""
        for x in range(x0, x1 + 1):
            for z in range(z0, z1 + 1):
                if self.get(x, y, z) in (None, "minecraft:air") and self.rng.random() < chance:
                    self.set(x, y, z, block, **props)

    def save(self, name, clear_above=0):
        """clear_above: every unused spot from this y up becomes air (clears grass and trees in the footprint)."""
        sx, sy, sz = self.size
        if clear_above:
            for x in range(sx):
                for z in range(sz):
                    for y in range(clear_above, sy):
                        self.blocks.setdefault((x, y, z), ("minecraft:air", ()))
        palette, index, blocks = [], {}, []
        for pos, (block, props) in sorted(self.blocks.items()):
            key = (block, props)
            if key not in index:
                index[key] = len(palette)
                entry = {"id": block}
                if props:
                    entry["properties"] = {k: str(v) for k, v in props}
                palette.append(entry)
            b = {"pos": list(pos), "state": index[key]}
            if pos in self.nbts:
                b["nbt"] = self.nbts[pos]
            blocks.append(b)
        os.makedirs(OUT, exist_ok=True)
        nbt.write(f"{OUT}/{name}.nbt", {
            "DataVersion": DATA_VERSION,
            "size": list(self.size),
            "palette": palette,
            "blocks": blocks,
            "entities": [],
        })
        print(f"{name}: {len(blocks)} blocks, size {self.size}")


def ground_patches(b, x0, z0, x1, z1):
    """Trampled ground around a camp: coarse dirt and path in the ground layer."""
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            r = b.rng.random()
            if r < 0.35:
                b.set(x, 0, z, "coarse_dirt")
            elif r < 0.5:
                b.set(x, 0, z, "dirt_path")


# ====================================================================== camp 1: a torn tent
def victim_camp():
    b = Build(11, 5, 11, 101)
    ground_patches(b, 1, 1, 9, 9)
    b.set(5, 1, 5, "campfire", lit="false", facing="north", signal_fire="false", waterlogged="false")
    b.set(5, 0, 5, "coarse_dirt")
    b.set(3, 1, 5, "stripped_spruce_log", axis="z")
    b.set(7, 1, 4, "stripped_spruce_log", axis="x")
    # the tent: white wool A-frame along x, half fallen in
    for x in range(1, 5):
        for (y, z) in ((1, 7), (1, 9), (2, 8)):
            if b.rng.random() < 0.8:
                b.set(x, y, z, "white_wool")
    b.set(1, 1, 8, "white_wool")
    b.set(2, 1, 8, "red_bed", facing="west", part="head", occupied="false")
    b.set(3, 1, 8, "red_bed", facing="west", part="foot", occupied="false")
    b.chest(4, 1, 8, "east", "victim_camp")
    b.set(5, 1, 9, "cobweb")
    b.set(4, 2, 8, "cobweb")
    # a lantern on a post, and a hand mirror propped on a fence
    b.set(8, 1, 7, "spruce_fence")
    b.set(8, 2, 7, "soul_lantern", hanging="false", waterlogged="false")
    b.set(8, 1, 2, "spruce_fence")
    b.set(8, 2, 2, "glass_pane", north="false", south="false", east="false", west="false", waterlogged="false")
    b.sign(6, 1, 7, 8, "", "IT HAD", "MY FACE")
    b.scatter(0, 0, 10, 10, 1, "dead_bush", 0.04)
    b.save("victim_camp", clear_above=1)


# ====================================================================== camp 2: a lean-to
def victim_lean_to():
    b = Build(9, 5, 9, 202)
    ground_patches(b, 1, 1, 7, 7)
    # two posts and a sloped roof of spruce stairs
    for x in (1, 6):
        b.fill(x, 1, 6, x, 2, 6, "spruce_log", axis="y")
    for x in range(1, 7):
        b.set(x, 3, 6, "spruce_slab", type="bottom", waterlogged="false")
        b.set(x, 2, 5, "spruce_stairs", facing="south", half="bottom", shape="straight", waterlogged="false")
        b.set(x, 1, 4, "spruce_stairs", facing="south", half="bottom", shape="straight", waterlogged="false")
    for x in (2, 4):
        b.set(x, 1, 4, "air")
    b.set(2, 1, 5, "hay_block", axis="x")
    b.set(3, 1, 5, "hay_block", axis="x")
    b.barrel(5, 1, 5, "victim_camp")
    b.set(4, 1, 2, "campfire", lit="false", facing="north", signal_fire="false", waterlogged="false")
    b.set(6, 1, 2, "skeleton_skull", rotation="10", powered="false")
    b.set(1, 1, 1, "spruce_fence")
    b.set(1, 2, 1, "lantern", hanging="false", waterlogged="false")
    b.sign(3, 1, 1, 8, "DON'T ANSWER", "IT WHEN IT", "TALKS IN", "YOUR NAME")
    b.scatter(0, 0, 8, 8, 1, "short_grass", 0.05)
    b.save("victim_lean_to", clear_above=1)


# ====================================================================== camp 3: a broken mirror
def victim_mirror_camp():
    b = Build(9, 5, 9, 303)
    ground_patches(b, 1, 1, 7, 7)
    # a tumbled ring of cobblestone
    for (x, z) in ((1, 1), (2, 1), (3, 1), (5, 1), (7, 1), (7, 2), (7, 4), (7, 6), (7, 7), (5, 7), (4, 7), (1, 7), (1, 5), (1, 4), (1, 3)):
        b.set(x, 1, z, "mossy_cobblestone" if b.rng.random() < 0.4 else "cobblestone")
        if b.rng.random() < 0.3:
            b.set(x, 2, z, "cobblestone_wall", up="true", north="none", south="none", east="none", west="none", waterlogged="false")
    # the mirror: a dark frame, glass inside, one pane smashed
    b.set(4, 1, 5, "polished_blackstone")
    b.set(4, 4, 5, "polished_blackstone_slab", type="bottom", waterlogged="false")
    for x in (3, 5):
        b.fill(x, 1, 5, x, 3, 5, "polished_blackstone_wall", up="true", north="none", south="none", east="none", west="none", waterlogged="false")
    b.set(4, 2, 5, "glass_pane", east="true", west="true", north="false", south="false", waterlogged="false")
    b.set(4, 3, 5, "air")
    b.set(4, 1, 4, "glass_pane", east="false", west="false", north="false", south="false", waterlogged="false")
    b.chest(4, 1, 3, "south", "victim_camp")
    b.set(2, 1, 3, "candle", candles="3", lit="false", waterlogged="false")
    b.set(6, 1, 3, "cobweb")
    b.sign(5, 1, 2, 8, "", "STOP", "COPYING ME")
    b.save("victim_mirror_camp", clear_above=1)


# ====================================================================== the mirror shrine
GROUND = 16       # template y of the ground layer
SIZE_Y = GROUND + 5


def mirror_shrine():
    b = Build(15, SIZE_Y, 15, 404)
    # the buried chamber: an obsidian shell, a hollow inside
    b.fill(0, 0, 0, 14, 8, 14, "obsidian")
    b.air(1, 1, 1, 13, 7, 13)
    # checkered floor
    for x in range(1, 14):
        for z in range(1, 14):
            b.set(x, 0, z, "obsidian" if (x + z) % 2 else "polished_blackstone_bricks")
    # crying obsidian pillars in the corners
    for (x, z) in ((2, 2), (12, 2), (2, 12), (12, 12)):
        b.fill(x, 1, z, x, 7, z, "crying_obsidian")
    # mirrors: glass panels in front of the walls, so you see yourself all around
    for i in (3, 4, 5, 9, 10, 11):
        for y in range(2, 6):
            b.set(i, y, 1, "glass")
            b.set(1, y, i, "glass")
            b.set(13, y, i, "glass")
            if i not in (9, 10, 11):
                b.set(i, y, 13, "glass")
    # the great mirror on the far (north) wall
    b.fill(5, 1, 1, 9, 6, 1, "obsidian")
    b.fill(6, 2, 1, 8, 5, 1, "tinted_glass")
    # light: soul lanterns hanging from the ceiling
    for (x, z) in ((4, 4), (10, 4), (4, 10), (10, 10), (7, 7)):
        b.set(x, 7, z, "soul_lantern", hanging="true", waterlogged="false")
    # the altar and the chests
    b.fill(6, 1, 6, 8, 1, 8, "polished_blackstone")
    b.set(7, 1, 7, "crying_obsidian")
    b.chest(7, 2, 7, "south", "mirror_shrine_armor")
    b.chest(3, 1, 7, "east", "mirror_shrine")
    b.chest(11, 1, 7, "west", "mirror_shrine")
    b.set(7, 1, 4, "candle", candles="4", lit="true", waterlogged="false")
    for (x, z) in ((5, 11), (9, 11), (3, 9), (11, 5)):
        b.set(x, 1, z, "cobweb")
    # the shaft: a ladder from the surface down the south wall, walled in obsidian
    for y in range(8, GROUND):
        for (x, z) in ((6, 12), (7, 12), (8, 12), (6, 13), (8, 13), (6, 14), (7, 14), (8, 14)):
            b.set(x, y, z, "obsidian")
        b.set(7, y, 13, "ladder", facing="north", waterlogged="false")
    for y in range(1, 8):
        b.set(7, y, 13, "ladder", facing="north", waterlogged="false")
    b.set(7, GROUND, 13, "ladder", facing="north", waterlogged="false")
    # on the surface: a little glass-roofed porch over the hole, and two standing mirrors
    b.fill(5, GROUND, 11, 9, GROUND, 14, "polished_blackstone")
    b.set(7, GROUND, 13, "ladder", facing="north", waterlogged="false")
    b.set(7, GROUND, 14, "obsidian")
    for (x, z) in ((6, 12), (8, 12), (6, 14), (8, 14)):
        b.fill(x, GROUND + 1, z, x, GROUND + 3, z, "crying_obsidian")
    b.air(7, GROUND + 1, 12, 7, GROUND + 3, 14)
    b.air(6, GROUND + 1, 13, 8, GROUND + 3, 13)
    for x in (6, 8):
        b.fill(x, GROUND + 1, 13, x, GROUND + 2, 13, "glass_pane", north="true", south="true", east="false", west="false", waterlogged="false")
    b.fill(7, GROUND + 1, 14, 7, GROUND + 2, 14, "glass_pane", east="true", west="true", north="false", south="false", waterlogged="false")
    b.fill(6, GROUND + 4, 12, 8, GROUND + 4, 14, "tinted_glass")
    for x in (3, 11):
        b.set(x, GROUND + 1, 12, "obsidian")
        b.set(x, GROUND + 2, 12, "glass_pane", east="true", west="true", north="false", south="false", waterlogged="false")
        b.set(x, GROUND + 3, 12, "obsidian")
    b.sign(7, GROUND + 1, 10, 8, "LOOK INTO", "IT LONG", "ENOUGH AND", "IT LOOKS BACK", wood="dark_oak")
    b.save("mirror_shrine")


victim_camp()
victim_lean_to()
victim_mirror_camp()
mirror_shrine()
