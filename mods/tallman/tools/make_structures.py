"""Builds the haunted structures as structure templates (.nbt), block by block.

Run from the repo root:  python3 tools/make_structures.py

Writes:
  src/main/resources/data/tallman/structure/{haunted_cottage,ruined_chapel,boarded_cabin,mansion}.nbt
  src/main/java/net/benhocker/tallman/mansion/MansionLayout.java  (positions the mod needs)

Template y=0 is the ground layer for the small houses. For the mansion, y=GROUND is the
ground floor and everything below it is the crypt.
"""
import os
os.chdir(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))  # paths below are relative to mods/tallman
import os
import random

import nbt

DATA_VERSION = 5141
OUT = "src/main/resources/data/tallman/structure"


class Build:
    def __init__(self, sx, sy, sz, seed):
        self.size = (sx, sy, sz)
        self.blocks = {}
        self.nbts = {}
        self.rng = random.Random(seed)

    # -- placing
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

    def walls(self, x0, y0, z0, x1, y1, z1, block, **props):
        for y in range(y0, y1 + 1):
            for x in range(x0, x1 + 1):
                self.set(x, y, z0, block, **props)
                self.set(x, y, z1, block, **props)
            for z in range(z0, z1 + 1):
                self.set(x0, y, z, block, **props)
                self.set(x1, y, z, block, **props)

    def chest(self, x, y, z, facing, table):
        self.set(x, y, z, "chest", facing=facing, type="single", waterlogged="false")
        self.nbts[(x, y, z)] = {"id": "minecraft:chest", "LootTable": "tallman:chests/" + table}

    def barrel(self, x, y, z, table):
        self.set(x, y, z, "barrel", facing="up", open="false")
        self.nbts[(x, y, z)] = {"id": "minecraft:barrel", "LootTable": "tallman:chests/" + table}

    def blood(self, x, y, z):
        """Blood on the floor at (x, y, z), if that spot is empty."""
        if self.get(x, y, z) in (None, "minecraft:air"):
            self.set(x, y, z, "tallman:blood")

    def blood_trail(self, points, y):
        for (ax, az), (bx, bz) in zip(points, points[1:]):
            steps = max(abs(bx - ax), abs(bz - az))
            for i in range(steps + 1):
                if self.rng.random() < 0.6:
                    self.blood(round(ax + (bx - ax) * i / steps), y, round(az + (bz - az) * i / steps))

    def corpse(self, x, y, z, facing):
        self.set(x, y, z, "tallman:corpse", facing=facing)

    def sign(self, x, y, z, facing, message, wall=False):
        self.set(x, y, z, "tallman:bloody_wall_sign" if wall else "tallman:bloody_sign", facing=facing, message=str(message))

    def cobwebs(self, x0, y0, z0, x1, y1, z1, chance):
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                for z in range(z0, z1 + 1):
                    if self.get(x, y, z) == "minecraft:air" and self.rng.random() < chance:
                        self.set(x, y, z, "cobweb")

    # -- writing
    def save(self, name, clear_above_ground=True):
        # Everything above the ground layer that the house doesn't use becomes air, so placing
        # it clears whatever grew there first (trees, leaves, tall grass). The mansion skips
        # this: MansionManager clears its whole site before building it.
        sx, sy, sz = self.size
        for x in range(sx):
            for z in range(sz):
                for y in range(1, sy) if clear_above_ground else ():
                    if (x, y, z) not in self.blocks:
                        self.blocks[(x, y, z)] = ("minecraft:air", ())
        palette, index = [], {}
        blocks = []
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


def gable_roof(b, x0, x1, z0, z1, y, stairs, fill_block):
    """Roof along x: slopes rise from both z edges to a ridge in the middle."""
    k = 0
    while z0 + k <= z1 - k:
        for x in range(x0, x1 + 1):
            if z0 + k == z1 - k:
                b.set(x, y + k, z0 + k, stairs.replace("_stairs", "_slab"), type="bottom")
            else:
                b.set(x, y + k, z0 + k, stairs, facing="south", half="bottom", shape="straight")
                b.set(x, y + k, z1 - k, stairs, facing="north", half="bottom", shape="straight")
        # fill the gable ends
        for z in range(z0 + k + 1, z1 - k):
            b.set(x0 + 1, y + k, z, fill_block)
            b.set(x1 - 1, y + k, z, fill_block)
        k += 1
    return y + k


# ====================================================================== haunted cottage
def cottage():
    b = Build(13, 11, 12, 11)
    # foundation and floor
    b.fill(1, 0, 2, 11, 0, 10, "cobblestone")
    b.fill(2, 0, 3, 10, 0, 9, "spruce_planks")
    # walls
    b.walls(1, 1, 2, 11, 4, 10, "spruce_planks")
    for (x, z) in ((1, 2), (11, 2), (1, 10), (11, 10)):
        b.fill(x, 0, z, x, 4, z, "stripped_dark_oak_log", axis="y")
    b.air(2, 1, 3, 10, 4, 9)
    # door (missing) and broken windows
    b.air(6, 1, 2, 6, 2, 2)
    for (x, z) in ((3, 2), (9, 2)):
        b.set(x, 2, z, "glass_pane" if b.rng.random() < 0.4 else "air")
    for z in (5, 7):
        b.set(1, 2, z, "air")
        b.set(11, 2, z, "glass_pane", east="false", west="false", north="true", south="true")
    # roof
    gable_roof(b, 0, 12, 1, 11, 5, "minecraft:dark_oak_stairs", "spruce_planks")
    # inside: overturned table, the body, blood everywhere
    b.set(3, 1, 8, "spruce_fence")
    b.set(3, 2, 8, "spruce_pressure_plate")
    b.set(4, 1, 8, "spruce_stairs", facing="west", half="bottom", shape="straight")
    b.corpse(7, 1, 5, "north")
    for _ in range(10):
        b.blood(b.rng.randint(5, 9), 1, b.rng.randint(3, 8))
    b.blood_trail([(6, 3), (7, 5)], 1)
    b.set(10, 2, 6, "tallman:wall_blood", facing="west")
    b.set(6, 3, 9, "tallman:wall_blood", facing="north")
    b.sign(9, 3, 3, "south", 4, wall=True)          # HE IS HOME, inside above the window
    b.chest(9, 1, 9, "north", "haunted_house")
    b.set(2, 1, 9, "cauldron")
    b.cobwebs(2, 3, 3, 10, 4, 9, 0.15)
    # yard: GET OUT sign, dead bushes, blood leading out the door
    b.sign(6, 1, 0, "north", 0)
    b.set(2, 1, 0, "dead_bush")
    b.set(11, 1, 1, "dead_bush")
    b.blood_trail([(6, 1), (6, 2)], 1)
    b.fill(5, 0, 0, 7, 0, 1, "coarse_dirt")
    b.save("haunted_cottage")


# ====================================================================== ruined chapel and graveyard
def chapel():
    b = Build(19, 14, 25, 12)
    # chapel: x 1..11, z 1..17
    b.fill(1, 0, 1, 11, 0, 17, "cobblestone")
    b.fill(2, 0, 2, 10, 0, 16, "stone_bricks")
    for y in range(1, 8):
        for x in range(1, 12):
            for z in (1, 17):
                if b.rng.random() > (0.06 * y):  # the walls crumble toward the top
                    b.set(x, y, z, b.rng.choice(["stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"]))
        for z in range(1, 18):
            for x in (1, 11):
                if b.rng.random() > (0.06 * y):
                    b.set(x, y, z, b.rng.choice(["stone_bricks", "mossy_stone_bricks", "cracked_stone_bricks"]))
    b.air(2, 1, 2, 10, 9, 16)
    b.air(5, 1, 17, 7, 4, 17)                         # doorway (south)
    for z in (5, 9, 13):                              # tall broken windows
        b.air(1, 3, z, 1, 5, z)
        b.air(11, 3, z, 11, 5, z)
    # half-collapsed roof
    for z in range(1, 18):
        for k in range(0, 6):
            if b.rng.random() < 0.75:
                b.set(1 + k, 8 + k, z, "stone_brick_stairs", facing="east", half="bottom", shape="straight")
            if b.rng.random() < 0.55:
                b.set(11 - k, 8 + k, z, "stone_brick_stairs", facing="west", half="bottom", shape="straight")
    # pews, altar, body on the altar steps
    for z in range(8, 16, 2):
        for x in (3, 4, 8, 9):
            if b.rng.random() < 0.85:
                b.set(x, 1, z, "spruce_stairs", facing="south", half="bottom", shape="straight")
    b.fill(4, 1, 3, 8, 1, 4, "polished_andesite")
    b.fill(5, 2, 3, 7, 2, 3, "polished_andesite_slab", type="bottom")
    b.set(5, 3, 3, "candle", candles="3", lit="false")
    b.set(7, 3, 3, "candle", candles="2", lit="false")
    b.corpse(6, 1, 6, "south")
    for _ in range(9):
        b.blood(b.rng.randint(4, 8), 1, b.rng.randint(5, 10))
    b.blood_trail([(6, 7), (6, 16)], 1)
    b.set(6, 4, 2, "tallman:wall_blood", facing="south")
    b.sign(10, 3, 10, "west", 2, wall=True)           # HE SEES YOU
    b.cobwebs(2, 5, 2, 10, 8, 16, 0.08)
    # the chest sits hidden behind the altar
    b.chest(6, 1, 2, "south", "chapel")
    # graveyard: x 13..18 along the side and the front
    b.fill(12, 0, 0, 18, 0, 24, "coarse_dirt")
    for z in range(1, 24, 3):
        for x in (14, 17):
            if b.rng.random() < 0.8:
                b.set(x, 1, z, b.rng.choice(["mossy_cobblestone_wall", "cobblestone_wall", "stone_brick_wall"]))
                b.set(x, 2, z, "stone_button", face="floor", facing="north", powered="false")
    for z in range(19, 24):  # graves in front of the chapel
        for x in (2, 5, 8):
            if z in (20, 23):
                b.set(x, 1, z, "mossy_cobblestone_wall")
    # an open grave with a body beside it
    b.air(15, 0, 10, 15, 0, 11)
    b.corpse(16, 1, 13, "north")
    b.blood(16, 1, 14)
    b.sign(9, 1, 21, "south", 1)                       # TURN BACK
    b.set(13, 1, 4, "dead_bush")
    b.set(18, 1, 17, "dead_bush")
    b.save("ruined_chapel")


# ====================================================================== boarded-up cabin
def cabin():
    b = Build(11, 11, 11, 13)
    b.fill(1, 0, 1, 9, 0, 9, "cobblestone")
    b.fill(2, 0, 2, 8, 0, 8, "dark_oak_planks")
    for y in range(1, 5):
        for x in range(1, 10):
            for z in (1, 9):
                b.set(x, y, z, "dark_oak_log", axis="x")
        for z in range(1, 10):
            for x in (1, 9):
                b.set(x, y, z, "dark_oak_log", axis="z")
    b.air(2, 1, 2, 8, 4, 8)
    # windows boarded with trapdoors, door barricaded with planks crossed by fences
    for (x, z, f) in ((1, 4, "west"), (1, 6, "west"), (9, 5, "east"), (3, 1, "north"), (7, 1, "north")):
        b.set(x, 2, z, "spruce_trapdoor", facing=f, half="bottom", open="true")
    b.set(5, 1, 1, "air")
    b.set(5, 2, 1, "air")
    b.set(5, 1, 0, "spruce_fence")
    b.set(5, 2, 0, "spruce_slab", type="top")
    # roof
    gable_roof(b, 0, 10, 0, 10, 5, "minecraft:spruce_stairs", "dark_oak_planks")
    # inside: a body under the window, blood smeared on the walls, scrawled warning
    b.corpse(4, 1, 6, "east")
    for _ in range(8):
        b.blood(b.rng.randint(3, 7), 1, b.rng.randint(3, 7))
    b.set(8, 2, 4, "tallman:wall_blood", facing="west")
    b.set(2, 3, 7, "tallman:wall_blood", facing="east")
    b.sign(5, 3, 8, "north", 5, wall=True)             # DONT LOOK AT HIM
    b.chest(8, 1, 8, "west", "haunted_house")
    b.set(2, 1, 2, "barrel", facing="up", open="false")
    b.set(2, 1, 8, "red_bed", facing="east", part="foot", occupied="false")
    b.set(3, 1, 8, "red_bed", facing="east", part="head", occupied="false")
    b.cobwebs(2, 3, 2, 8, 4, 8, 0.2)
    b.sign(2, 1, 0, "north", 3)                        # RUN
    b.save("boarded_cabin")


# ====================================================================== the mansion
W, D = 57, 47                      # footprint (x, z)
GROUND = 9                         # template y of the ground floor
F1, F2, ATTIC = GROUND, GROUND + 8, GROUND + 16   # floor levels
HX0, HX1, HZ0, HZ1 = 8, 48, 10, 36                # house outer walls
TX0, TX1, TZ0, TZ1 = 40, 48, 28, 36               # tower outer walls (NE corner, at the back)
STUDY = ATTIC + 9                                 # study floor at the top of the tower
TOP = STUDY + 16


def mansion():
    b = Build(W, TOP + 1, D, 1888)
    rng = b.rng
    candles = []

    def door(x0, y0_, z0, x1, y1_, z1):
        """A doorway: open now, but it slams shut and locks when he catches you."""
        b.air(x0, y0_, z0, x1, y1_, z1)
        DOORWAYS.append((x0, y0_, z0, x1, y1_, z1))

    # ---------------- grounds: fence with stone pillars, gate, path, dead trees, graves
    for x in range(0, W):
        for z in (0, D - 1):
            b.set(x, GROUND + 1, z, "stone_bricks" if x % 4 == 0 else "dark_oak_fence")
    for z in range(0, D):
        for x in (0, W - 1):
            b.set(x, GROUND + 1, z, "stone_bricks" if z % 4 == 0 else "dark_oak_fence")
    for x in range(0, W, 4):
        b.set(x, GROUND + 2, 0, "stone_brick_wall")
    b.air(26, GROUND + 1, 0, 30, GROUND + 2, 0)          # the gate stands open
    b.fill(27, GROUND, 0, 29, GROUND, HZ0 - 1, "gravel")
    for (x, z) in ((5, 6), (50, 8), (4, 40), (52, 42), (17, 4), (40, 3)):
        h = rng.randint(4, 7)
        b.fill(x, GROUND + 1, z, x, GROUND + h, z, "dark_oak_log", axis="y")
        b.set(x + 1, GROUND + h - 1, z, "dark_oak_log", axis="x")
        b.set(x - 1, GROUND + h - 2, z, "dark_oak_log", axis="x")
        b.set(x, GROUND + h - 2, z + 1, "dark_oak_log", axis="z")
    for z in range(3, 9, 2):
        for x in (12, 15, 41, 44):
            b.set(x, GROUND + 1, z, rng.choice(["mossy_cobblestone_wall", "cobblestone_wall"]))
    b.sign(23, GROUND + 1, 2, "north", 0)               # GET OUT, just inside the gate
    b.sign(33, GROUND + 1, 4, "north", 1)               # TURN BACK
    b.corpse(31, GROUND + 1, 6, "east")
    b.blood_trail([(28, 1), (28, 5), (30, 6)], GROUND + 1)

    # ---------------- shell: foundation, floors, outer walls with windows
    b.fill(HX0, 0, HZ0, HX1, GROUND, HZ1, "deepslate_bricks")
    b.air(HX0 + 2, 1, HZ0 + 2, HX1 - 2, GROUND - 1, HZ1 - 2)           # crypt space
    for y in (F1, F2, ATTIC):
        b.fill(HX0 + 1, y, HZ0 + 1, HX1 - 1, y, HZ1 - 1, "dark_oak_planks")
    for y in range(F1, ATTIC + 1):
        for x in range(HX0, HX1 + 1):
            b.set(x, y, HZ0, "dark_oak_planks")
            b.set(x, y, HZ1, "dark_oak_planks")
        for z in range(HZ0, HZ1 + 1):
            b.set(HX0, y, z, "dark_oak_planks")
            b.set(HX1, y, z, "dark_oak_planks")
    for x in range(HX0, HX1 + 1, 8):                # timber posts
        for z in (HZ0, HZ1):
            b.fill(x, F1, z, x, ATTIC, z, "dark_oak_log", axis="y")
    for z in range(HZ0, HZ1 + 1, 8):
        for x in (HX0, HX1):
            b.fill(x, F1, z, x, ATTIC, z, "dark_oak_log", axis="y")
    for y in (F2, ATTIC):                            # floor beams showing outside
        for x in range(HX0, HX1 + 1):
            b.set(x, y, HZ0, "dark_oak_log", axis="x")
            b.set(x, y, HZ1, "dark_oak_log", axis="x")
    b.air(HX0 + 1, F1 + 1, HZ0 + 1, HX1 - 1, F2 - 1, HZ1 - 1)
    b.air(HX0 + 1, F2 + 1, HZ0 + 1, HX1 - 1, ATTIC - 1, HZ1 - 1)

    def window(x, y, z, along_x):
        for dy in range(4):
            for d in range(2):
                wx, wz = (x + d, z) if along_x else (x, z + d)
                if rng.random() < 0.15:
                    b.set(wx, y + dy, wz, "air")         # a broken pane
                elif along_x:
                    b.set(wx, y + dy, wz, "gray_stained_glass_pane", east="true", west="true", north="false", south="false", waterlogged="false")
                else:
                    b.set(wx, y + dy, wz, "gray_stained_glass_pane", north="true", south="true", east="false", west="false", waterlogged="false")

    for x in (11, 15, 19, 36, 40, 44):
        window(x, F1 + 2, HZ0, True)
        window(x, F2 + 2, HZ0, True)
        window(x, F2 + 2, HZ1, True)
    for x in (11, 15, 19, 24, 31):
        window(x, F1 + 2, HZ1, True)
    for z in (13, 18, 26, 31):
        window(HX0, F1 + 2, z, False)
        window(HX0, F2 + 2, z, False)
        window(HX1, F2 + 2, z, False)
    for z in (13, 18):
        window(HX1, F1 + 2, z, False)
    window(24, F2 + 2, HZ0, True)
    window(31, F2 + 2, HZ0, True)

    # candles in the upstairs front windows: lit when he's home
    for x in (11, 15, 19, 24, 31, 36, 40, 44):
        for d in range(2):
            b.set(x + d, F2 + 1, HZ0 + 1, "dark_oak_slab", type="top")
            b.set(x + d, F2 + 2, HZ0 + 1, "candle", candles=str(rng.randint(2, 4)), lit="false", waterlogged="false")
            candles.append((x + d, F2 + 2, HZ0 + 1))

    # front door: tall open arch, porch with columns
    door(27, F1 + 1, HZ0, 29, F1 + 7, HZ0)
    b.fill(22, F1, HZ0 - 4, 34, F1, HZ0 - 1, "dark_oak_planks")
    for x in (22, 26, 30, 34):
        b.fill(x, F1 + 1, HZ0 - 4, x, F1 + 7, HZ0 - 4, "dark_oak_log", axis="y")
    b.fill(22, F1 + 8, HZ0 - 4, 34, F1 + 8, HZ0 - 1, "dark_oak_slab", type="bottom")
    b.fill(27, F1, HZ0 - 5, 29, F1, HZ0 - 5, "dark_oak_stairs", facing="south", half="bottom", shape="straight")

    # ---------------- ground floor rooms
    y0 = F1 + 1
    # interior walls
    b.fill(21, y0, HZ0 + 1, 21, F2 - 1, HZ1 - 1, "dark_oak_planks")      # west wing
    b.fill(35, y0, HZ0 + 1, 35, F2 - 1, HZ1 - 1, "dark_oak_planks")      # east wing (library)
    b.fill(HX0 + 1, y0, 23, 34, F2 - 1, 23, "dark_oak_planks")           # front/back split
    # doorways, 3 wide and 6 tall so he fits
    door(21, y0, 15, 21, y0 + 5, 17)      # foyer - dining
    door(35, y0, 15, 35, y0 + 5, 17)      # foyer - library
    door(27, y0, 23, 29, y0 + 5, 23)      # foyer - stair hall
    door(14, y0, 23, 16, y0 + 5, 23)      # dining - kitchen
    door(21, y0, 28, 21, y0 + 5, 30)      # kitchen - stair hall

    # foyer (x 22..34, z 11..22): open to the floor above, chandelier, blood trail
    b.air(24, F2, 12, 32, F2, 20)
    for y in range(ATTIC - 1, ATTIC - 4, -1):
        b.set(28, y, 16, "iron_chain", axis="y")
    b.set(28, ATTIC - 4, 16, "lantern", hanging="true", waterlogged="false")
    b.blood_trail([(28, 11), (28, 18), (24, 22), (22, 16)], y0)
    b.corpse(32, y0, 20, "west")
    b.set(34, y0 + 2, 19, "tallman:wall_blood", facing="west")

    # dining hall (x 9..20, z 11..22): long table, chairs, a body under the table
    b.fill(11, y0, 16, 18, y0, 17, "dark_oak_fence")
    b.fill(11, y0 + 1, 16, 18, y0 + 1, 17, "dark_oak_pressure_plate")
    for x in range(11, 19, 2):
        b.set(x, y0, 15, "dark_oak_stairs", facing="south", half="bottom", shape="straight")
        b.set(x, y0, 18, "dark_oak_stairs", facing="north", half="bottom", shape="straight")
    for x in (12, 16):
        b.set(x, y0 + 2, 16, "candle", candles="3", lit="false", waterlogged="false")
    b.corpse(14, y0, 20, "east")
    b.set(9, y0 + 2, 16, "tallman:wall_blood", facing="east")
    for _ in range(8):
        b.blood(rng.randint(10, 19), y0, rng.randint(12, 21))
    b.cobwebs(9, y0 + 4, 11, 20, F2 - 1, 22, 0.08)

    # kitchen (x 9..20, z 24..35): butcher's hooks, blood, a chest by the stove
    b.fill(9, y0, 35, 20, y0, 35, "smooth_stone")
    b.set(12, y0, 35, "smoker", facing="north", lit="false")
    b.set(15, y0, 35, "cauldron")
    b.fill(9, y0, 25, 9, y0, 33, "smooth_stone")
    for x in (13, 16, 19):
        for y in range(F2 - 1, F2 - 4, -1):
            b.set(x, y, 29, "iron_chain", axis="y")
    b.corpse(15, y0, 27, "north")
    for _ in range(14):
        b.blood(rng.randint(10, 20), y0, rng.randint(24, 34))
    b.set(20, y0 + 2, 32, "tallman:wall_blood", facing="west")
    b.chest(10, y0, 34, "east", "mansion_kitchen")
    REFILL.append((10, y0, 34))

    # stair hall (x 22..34, z 24..35): grand stairs up, narrow stairs down to the crypt
    for i in range(8):                       # up: x 26..30, rising toward the back
        z = 34 - i
        b.fill(26, y0 + i, z, 30, y0 + i, z, "dark_oak_stairs", facing="north", half="bottom", shape="straight")
        if i > 0:
            b.fill(26, y0, z, 30, y0 + i - 1, z, "dark_oak_planks")
    b.air(26, F2, 27, 30, F2, 34)            # opening in the floor above the stairs
    for i in range(GROUND):                  # down: x 22..23, from z 25 toward the back
        z = 25 + i
        b.air(22, GROUND - i, z, 23, GROUND - i + 6, z)
        b.fill(22, GROUND - i - 1, z, 23, GROUND - i - 1, z, "deepslate_brick_stairs", facing="north", half="bottom", shape="straight")
    b.fill(22, GROUND, 25, 23, GROUND, 34, "air")
    b.sign(24, y0, 25, "west", 0)            # GET OUT, at the top of the crypt stairs
    b.set(34, y0 + 2, 26, "tallman:wall_blood", facing="west")

    # library (x 36..47, z 11..35): shelves, a reading nook, and a shelf that isn't a shelf
    for z in range(HZ0 + 1, HZ1):
        for y in range(y0, F2):
            b.set(44, y, z, "bookshelf")
    for x in range(37, 44):
        for y in range(y0, y0 + 4):
            b.set(x, y, HZ1 - 1, "bookshelf")
    for z in (14, 18, 22, 26):
        for x in range(38, 42):
            for y in range(y0, y0 + 3):
                b.set(x, y, z, "bookshelf")
    b.set(37, y0, 32, "lectern", facing="east", has_book="false", powered="false")
    b.corpse(39, y0, 30, "north")
    b.blood(40, y0, 31)
    b.blood(38, y0, 29)
    b.chest(36, y0, 12, "south", "mansion_library")
    REFILL.append((36, y0, 12))
    b.cobwebs(36, y0 + 3, 11, 43, F2 - 1, 35, 0.07)
    # the secret passage: behind the shelves at x=44, from the hollow shelf at z=20 down to z=11
    b.air(45, y0, HZ0 + 1, 47, y0 + 5, 27)
    b.set(44, y0, 20, "tallman:hollow_bookshelf")
    b.set(44, y0 + 1, 20, "tallman:hollow_bookshelf")
    b.fill(45, y0, 28, 47, F2 - 1, 28, "dark_oak_planks")
    for z in range(12, 27, 3):
        b.set(47, y0 + 2, z, "tallman:wall_blood", facing="west")
    b.blood_trail([(45, 20), (46, 15), (46, 12)], y0)
    b.corpse(46, y0, 14, "south")
    b.chest(46, y0, 11, "south", "mansion_secret")
    b.sign(45, y0 + 2, 11, "south", 5, wall=True)   # DONT LOOK AT HIM

    # ---------------- upstairs
    y1 = F2 + 1
    b.fill(21, y1, HZ0 + 1, 21, ATTIC - 1, HZ1 - 1, "dark_oak_planks")
    b.fill(HX0 + 1, y1, 23, 20, ATTIC - 1, 23, "dark_oak_planks")
    b.fill(35, y1, HZ0 + 1, 35, ATTIC - 1, HZ1 - 1, "dark_oak_planks")
    door(21, y1, 15, 21, y1 + 5, 17)        # landing - bloody bedroom
    door(21, y1, 28, 21, y1 + 5, 30)        # landing - nursery
    door(35, y1, 15, 35, y1 + 5, 17)        # landing - east hall
    # balcony railing around the foyer opening
    for x in range(24, 33):
        b.set(x, y1, 21, "dark_oak_fence")
    for z in range(12, 21):
        b.set(23, y1, z, "dark_oak_fence")
        b.set(33, y1, z, "dark_oak_fence")
    for z in range(27, 35):
        b.set(25, y1, z, "dark_oak_fence")
        b.set(31, y1, z, "dark_oak_fence")

    # the bloody bedroom (x 9..20, z 11..22)
    b.set(14, y1, 19, "red_bed", facing="south", part="head", occupied="false")
    b.set(14, y1, 20, "red_bed", facing="south", part="foot", occupied="false")
    b.set(15, y1, 19, "red_bed", facing="south", part="head", occupied="false")
    b.set(15, y1, 20, "red_bed", facing="south", part="foot", occupied="false")
    b.corpse(12, y1, 17, "west")
    for _ in range(25):
        b.blood(rng.randint(9, 20), y1, rng.randint(11, 22))
    for z in (13, 16, 20):
        b.set(9, y1 + 1 + rng.randint(0, 2), z, "tallman:wall_blood", facing="east")
    b.sign(14, y1 + 3, 22, "north", 4, wall=True)   # HE IS HOME, above the bed
    b.chest(14, y1, 21, "north", "mansion_bedroom")
    b.set(19, y1, 21, "spruce_trapdoor", facing="north", half="bottom", open="false")

    # the nursery (x 9..20, z 24..35)
    b.set(12, y1, 33, "white_bed", facing="north", part="head", occupied="false")
    b.set(12, y1, 34, "white_bed", facing="north", part="foot", occupied="false")
    b.set(17, y1, 34, "note_block", instrument="bell", note="0", powered="false")
    b.cobwebs(9, y1, 24, 20, ATTIC - 1, 35, 0.12)
    b.set(9, y1 + 2, 28, "tallman:wall_blood", facing="east")
    b.blood_trail([(20, 29), (15, 30), (12, 32)], y1)

    # east hall (x 36..47, z 11..27), leads to the tower ladder
    for z in range(13, 27, 4):
        b.set(47, y1 + 2, z, "tallman:wall_blood", facing="west")
    b.sign(36, y1 + 3, 20, "east", 2, wall=True)    # HE SEES YOU
    b.corpse(40, y1, 18, "south")
    b.blood_trail([(40, 20), (42, 25), (44, 28)], y1)

    # ---------------- crypt (below the ground floor)
    cy = 1
    for x in range(HX0 + 4, HX1 - 3, 6):
        for z in (HZ0 + 6, HZ1 - 6):
            b.fill(x, cy, z, x, GROUND - 1, z, "deepslate_tiles")     # pillars
    for i, x in enumerate(range(14, 44, 4)):                            # coffins in two rows
        for z in (17, 27):
            b.fill(x, cy, z, x + 1, cy, z, "dark_oak_slab", type="bottom")
            if rng.random() < 0.3:
                b.set(x, cy, z + 1, "tallman:blood")
    for x in range(12, 46, 5):
        b.set(x, GROUND - 1, 22, "soul_lantern", hanging="true", waterlogged="false")
    b.corpse(30, cy, 22, "east")
    for _ in range(18):
        b.blood(rng.randint(11, 45), cy, rng.randint(13, 33))
    # the chest behind the last coffin, in a niche in the back wall
    b.fill(44, cy, 31, 46, cy + 2, 34, "air")
    b.fill(44, cy, 31, 45, cy + 1, 31, "dark_oak_planks")
    b.chest(45, cy, 33, "west", "mansion_crypt")
    b.set(44, cy + 1, 33, "tallman:wall_blood", facing="west")
    b.sign(40, cy + 2, 34, "north", 3, wall=True)   # RUN
    b.cobwebs(HX0 + 2, GROUND - 2, HZ0 + 2, HX1 - 2, GROUND - 1, HZ1 - 2, 0.03)

    # ---------------- roof
    top = gable_roof(b, HX0 - 1, HX1 + 1, HZ0 - 1, HZ1 + 1, ATTIC + 1, "minecraft:deepslate_tile_stairs", "dark_oak_planks")
    b.cobwebs(HX0 + 2, ATTIC + 1, HZ0 + 2, HX1 - 2, top, HZ1 - 2, 0.03)

    # ---------------- tower (NE corner at the back), ladder from upstairs to the study
    for y in range(F2, TOP - 6):
        for x in range(TX0, TX1 + 1):
            for z in range(TZ0, TZ1 + 1):
                edge = x in (TX0, TX1) or z in (TZ0, TZ1)
                if edge:
                    b.set(x, y, z, "deepslate_bricks" if y % 6 else "polished_deepslate")
                elif y > F2:
                    b.set(x, y, z, "air")
    door(TX0, y1, 31, TX0, y1 + 5, 33)                      # doorway from the east hall
    door(45, y1, TZ0, 47, y1 + 5, TZ0)
    for y in range(y1, STUDY + 1):
        b.set(TX1 - 1, y, 32, "ladder", facing="west", waterlogged="false")
    b.fill(TX0 + 1, STUDY, TZ0 + 1, TX1 - 1, STUDY, TZ1 - 1, "dark_oak_planks")
    b.set(TX1 - 1, STUDY, 32, "ladder", facing="west", waterlogged="false")
    # the study: desk, his chair, candles in every window, the best chest in the house
    sy = STUDY + 1
    for (x, z, ax) in ((44, TZ0, True), (44, TZ1, True), (TX0, 32, False)):
        for dy in range(1, 4):
            if ax:
                b.set(x, sy + dy, z, "gray_stained_glass_pane", east="true", west="true", north="false", south="false", waterlogged="false")
            else:
                b.set(x, sy + dy, z, "gray_stained_glass_pane", north="true", south="true", east="false", west="false", waterlogged="false")
    for (x, z) in ((44, TZ0 + 1), (44, TZ1 - 1), (TX0 + 1, 32)):
        b.set(x, sy, z, "dark_oak_slab", type="top")
        b.set(x, sy + 1, z, "candle", candles="4", lit="false", waterlogged="false")
        candles.append((x, sy + 1, z))
    b.fill(42, sy, 30, 44, sy, 30, "dark_oak_slab", type="top")
    b.set(43, sy, 31, "dark_oak_stairs", facing="north", half="bottom", shape="straight")
    b.chest(42, sy, 34, "east", "mansion_study")
    global STUDY_CHEST
    STUDY_CHEST = (42, sy, 34)
    for _ in range(6):
        b.blood(rng.randint(41, 46), sy, rng.randint(29, 35))
    b.sign(46, sy + 2, TZ1 - 1, "north", 4, wall=True)   # HE IS HOME
    # tower roof: a steep spire
    ry = TOP - 6
    for k in range(5):
        for x in range(TX0 + k, TX1 - k + 1):
            for z in range(TZ0 + k, TZ1 - k + 1):
                if x in (TX0 + k, TX1 - k) or z in (TZ0 + k, TZ1 - k):
                    b.set(x, ry + k, z, "deepslate_tiles")
    b.set(44, ry + 5, 32, "deepslate_tile_wall")
    b.set(44, ry + 6, 32, "lightning_rod", facing="up", powered="false", waterlogged="false")

    # ---------------- crawlspaces: 2 blocks high, so he can't follow. Small finds only.
    # under the grand staircase, entered from the side of the stair hall
    b.air(28, y0, 28, 28, y0 + 1, 32)
    b.air(29, y0, 30, 30, y0 + 1, 30)
    b.barrel(28, y0, 28, "mansion_refill")
    b.blood(28, y0, 31)
    # a cupboard in the corner of the dining hall
    b.fill(9, y0, 19, 12, F2 - 1, 22, "dark_oak_planks")
    b.air(9, y0, 20, 11, y0 + 1, 22)
    b.air(12, y0, 21, 12, y0 + 1, 21)
    b.barrel(9, y0, 22, "mansion_refill")
    b.set(10, y0, 20, "candle", candles="1", lit="false", waterlogged="false")
    # behind the nursery wall
    b.fill(17, y1, 24, 20, ATTIC - 1, 27, "dark_oak_planks")
    b.air(18, y1, 24, 20, y1 + 1, 26)
    b.air(17, y1, 25, 17, y1 + 1, 25)
    b.barrel(20, y1, 24, "haunted_house")
    b.set(18, y1, 26, "tallman:blood")
    for pos in ((28, y0, 28), (9, y0, 22), (20, y1, 24)):
        REFILL.append(pos)

    b.save("mansion", clear_above_ground=False)
    return candles


STUDY_CHEST = None
DOORWAYS = []   # boxes in template coordinates, filled in by mansion()
REFILL = []     # containers that slowly refill with lesser loot


WANDER = [  # standing spots with room for him (template coordinates, feet level)
    (28, F1 + 1, 15), (14, F1 + 1, 13), (16, F1 + 1, 31), (31, F1 + 1, 29), (40, F1 + 1, 24),
    (28, F2 + 1, 23), (12, F2 + 1, 14), (15, F2 + 1, 28), (40, F2 + 1, 22),
]


def write_layout(candles):
    path = "src/main/java/net/benhocker/tallman/mansion/MansionLayout.java"
    os.makedirs(os.path.dirname(path), exist_ok=True)

    def arr(points):
        return ",\n\t\t".join(f"new BlockPos({x}, {y}, {z})" for x, y, z in points)

    boxes = ",\n\t\t".join("{" + ", ".join(str(v) for v in d) + "}" for d in DOORWAYS)
    with open(path, "w") as f:
        f.write(f"""package net.benhocker.tallman.mansion;

import net.minecraft.core.BlockPos;

/** Generated by tools/make_structures.py from the mansion template. Do not edit by hand. */
public final class MansionLayout {{
	private MansionLayout() {{
	}}

	/** Template size. */
	public static final int SIZE_X = {W}, SIZE_Y = {TOP + 1}, SIZE_Z = {D};
	/** Template y of the ground floor; the crypt is below it. */
	public static final int GROUND = {GROUND};
	/** The house itself (walls included), template coordinates. */
	public static final int HOUSE_X0 = {HX0}, HOUSE_X1 = {HX1}, HOUSE_Z0 = {HZ0}, HOUSE_Z1 = {HZ1};
	public static final int HOUSE_Y0 = 0, HOUSE_Y1 = {TOP};
	/** Just outside the open gate. */
	public static final BlockPos GATE = new BlockPos(28, {GROUND + 1}, -2);

	/** Candles that are lit while he's home. */
	public static final BlockPos[] CANDLES = {{
		{arr(candles)}
	}};

	/** Doorways (x0, y0, z0, x1, y1, z1) that slam shut when he catches you inside. */
	public static final int[][] DOORWAYS = {{
		{boxes}
	}};

	/** Containers that slowly refill with lesser loot. The study and crypt never do. */
	public static final BlockPos[] REFILL = {{
		{arr(REFILL)}
	}};

	/** The chest in his tower study: the only place the top hat and pocket watch are found. */
	public static final BlockPos STUDY_CHEST = new BlockPos({STUDY_CHEST[0]}, {STUDY_CHEST[1]}, {STUDY_CHEST[2]});

	/** Places he wanders between while he's home. */
	public static final BlockPos[] WANDER = {{
		{arr(WANDER)}
	}};
}}
""")
    print(f"wrote {path}")


def write_worldgen():
    """Jigsaw structures for the three small haunted places, and how often they show up."""
    import json
    data = "src/main/resources/data/tallman"

    def w(path, obj):
        os.makedirs(os.path.dirname(f"{data}/{path}"), exist_ok=True)
        with open(f"{data}/{path}", "w") as f:
            json.dump(obj, f, indent=2)
            f.write("\n")

    w("tags/worldgen/biome/has_haunted_places.json", {"values": [
        "#minecraft:is_forest", "#minecraft:is_taiga", "#minecraft:is_savanna",
        "minecraft:plains", "minecraft:sunflower_plains", "minecraft:meadow", "minecraft:swamp",
        "minecraft:snowy_plains", "minecraft:pale_garden", "minecraft:cherry_grove"]})
    names = ["haunted_cottage", "ruined_chapel", "boarded_cabin"]
    for n in names:
        w(f"worldgen/template_pool/{n}.json", {
            "elements": [{"element": {"element_type": "minecraft:single_pool_element", "location": f"tallman:{n}",
                                       "processors": {"processors": []}, "projection": "rigid"}, "weight": 1}],
            "fallback": "minecraft:empty"})
        w(f"worldgen/structure/{n}.json", {
            "type": "minecraft:jigsaw", "biomes": "#tallman:has_haunted_places",
            "max_distance_from_center": 32, "project_start_to_heightmap": "WORLD_SURFACE_WG", "size": 1,
            "spawn_overrides": {}, "start_height": {"absolute": -1}, "start_pool": f"tallman:{n}",
            "step": "top_layer_modification", "terrain_adaptation": "beard_thin", "use_expansion_hack": False})
    # Pillager outposts: a try every 32 chunks that works 1 time in 5. These: every 14 chunks, every time.
    w("worldgen/structure_set/haunted_places.json", {
        "placement": {"type": "minecraft:random_spread", "salt": 666131313, "spacing": 14, "separation": 5,
                      "exclusion_zone": {"chunk_count": 4, "other_set": "minecraft:villages"}},
        "structures": [{"structure": "tallman:haunted_cottage", "weight": 3},
                       {"structure": "tallman:ruined_chapel", "weight": 2},
                       {"structure": "tallman:boarded_cabin", "weight": 3}]})


if __name__ == "__main__":
    write_worldgen()
    cottage()
    chapel()
    cabin()
    write_layout(mansion())
