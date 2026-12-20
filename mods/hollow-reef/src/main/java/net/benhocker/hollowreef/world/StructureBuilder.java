package net.benhocker.hollowreef.world;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.entity.DrifterEntity;
import net.benhocker.hollowreef.entity.ModEntities;
import net.benhocker.hollowreef.entity.ReefFolkEntity;
import net.benhocker.hollowreef.entity.TalkingFishEntity;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;

/** Builds the starter house, the diner and the spatula cave with plain setBlockState calls. */
public final class StructureBuilder {
    public static final int DINER_X = 30;
    public static final int DINER_Z = -6;
    public static final int CAVE_X = -40;
    public static final int CAVE_Z = 36;
    /** The spatula's chest sits in the chamber at the bottom of the cave, this far east of the entrance. */
    public static final int SPATULA_X = CAVE_X + 13;
    public static final int SPATULA_Z = CAVE_Z;

    // The three places holding a piece of the spatula map.
    public static final int SHIP_X = -52;
    public static final int SHIP_Z = -30;
    public static final int RUINS_X = 62;
    public static final int RUINS_Z = 42;
    public static final int LIGHTHOUSE_X = 8;
    public static final int LIGHTHOUSE_Z = -64;

    private static final int FLAGS = Block.UPDATE_CLIENTS;
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private StructureBuilder() {}

    /** Builds everything once and returns the spawn position inside the house. */
    public static BlockPos buildAll(ServerLevel w) {
        BlockPos marker = new BlockPos(0, -58, 0);
        if (!w.getBlockState(marker).is(Blocks.REINFORCED_DEEPSLATE)) {
            buildHouse(w, 0, 0, surface(w, 0, 0));
            buildDiner(w, DINER_X, DINER_Z, surface(w, DINER_X + 8, DINER_Z + 5));
            buildCave(w, CAVE_X, CAVE_Z, surface(w, CAVE_X, CAVE_Z));
            buildAquarium(w, DINER_X, DINER_Z + 14, surface(w, DINER_X + 4, DINER_Z + 17));
            spawnFolk(w, 1, 6.5, surface(w, 6, 11) + 1, 11.5);
            spawnFolk(w, 2, CAVE_X - 2.5, surface(w, CAVE_X - 3, CAVE_Z + 3) + 1, CAVE_Z + 3.5);
            w.setBlock(marker, Blocks.REINFORCED_DEEPSLATE.defaultBlockState(), FLAGS);
        }
        buildMapSites(w);
        return new BlockPos(0, findHouseFloor(w) + 1, 0);
    }

    /**
     * Builds the shipwreck, the coral ruins and the lighthouse once, each with a piece of the
     * spatula map. Has its own marker so reefs built before the map existed get them too.
     */
    public static void buildMapSites(ServerLevel w) {
        BlockPos marker = new BlockPos(0, -58, 1);
        if (w.getBlockState(marker).is(Blocks.REINFORCED_DEEPSLATE)) return;
        buildShipwreck(w, SHIP_X, SHIP_Z, surface(w, SHIP_X, SHIP_Z));
        buildRuins(w, RUINS_X, RUINS_Z, surface(w, RUINS_X, RUINS_Z));
        buildLighthouse(w, LIGHTHOUSE_X, LIGHTHOUSE_Z, surface(w, LIGHTHOUSE_X, LIGHTHOUSE_Z));
        w.setBlock(marker, Blocks.REINFORCED_DEEPSLATE.defaultBlockState(), FLAGS);
    }

    /** Y of the diner's checkered floor, or Integer.MIN_VALUE if it hasn't been built. */
    public static int dinerFloorY(ServerLevel w) {
        int x = DINER_X + 8, z = DINER_Z + 5;
        for (int y = w.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z); y > w.getMinY(); y--) {
            BlockState s = w.getBlockState(new BlockPos(x, y, z));
            if (s.is(Blocks.CONCRETE.pick(DyeColor.WHITE)) || s.is(Blocks.CONCRETE.pick(DyeColor.RED))) return y;
        }
        return Integer.MIN_VALUE;
    }

    private static int surface(ServerLevel w, int x, int z) {
        // Generate the chunk first: an unloaded chunk reports the bottom of the world.
        w.getChunk(x >> 4, z >> 4);
        return w.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z) - 1;
    }

    private static int findHouseFloor(ServerLevel w) {
        w.getChunk(0, 0);
        int y = w.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
        for (; y > w.getMinY(); y--) {
            if (w.getBlockState(new BlockPos(0, y, 0)).is(Blocks.OAK_PLANKS)) return y;
        }
        return surface(w, 0, 0);
    }

    private static void set(ServerLevel w, int x, int y, int z, BlockState s) {
        w.setBlock(new BlockPos(x, y, z), s, FLAGS);
    }

    private static void fillChest(ServerLevel w, BlockPos p, ItemStack... stacks) {
        if (w.getBlockEntity(p) instanceof ChestBlockEntity chest) {
            for (int i = 0; i < stacks.length; i++) chest.setItem(i, stacks[i]);
        }
    }

    // ---------------------------------------------------------------- house

    private static void buildHouse(ServerLevel w, int cx, int cz, int base) {
        BlockState yellow = Blocks.DYED_TERRACOTTA.pick(DyeColor.YELLOW).defaultBlockState();
        BlockState orange = Blocks.DYED_TERRACOTTA.pick(DyeColor.ORANGE).defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState plank = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState leaf = Blocks.WOOL.pick(DyeColor.GREEN).defaultBlockState();

        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                for (int dy = 0; dy <= 22; dy++) {
                    double nx = dx / 6.0, nz = dz / 6.0, ny = (dy - 6) / 9.0;
                    double r2 = nx * nx + nz * nz + ny * ny;
                    BlockState s = null;
                    if (dy >= 15) {
                        // spiky leaf crown
                        double rho = (22 - dy) / 2.8;
                        if (dx * dx + dz * dz <= rho * rho && Math.floorMod(dx + dz, 2) == 0) s = leaf;
                    } else if (dy == 0) {
                        if (r2 <= 1.0) s = plank;
                    } else if (r2 <= 0.55) {
                        s = AIR;
                    } else if (r2 <= 1.0) {
                        boolean window = dy == 7 && (dx == 0 || dz == 0);
                        s = window ? glass : (Math.floorMod(dx + dy + dz, 3) == 0 ? orange : yellow);
                    }
                    if (s != null) set(w, cx + dx, base + dy, cz + dz, s);
                }
            }
        }

        // Doorway on the +z side.
        int zDoor = 0;
        for (int z = 0; z <= 7; z++) {
            double nz = z / 6.0, ny = -5 / 9.0;
            double r2 = nz * nz + ny * ny;
            if (r2 > 0.55 && r2 <= 1.0) zDoor = z;
        }
        for (int z = 0; z < zDoor; z++) {
            set(w, cx, base + 1, cz + z, AIR);
            set(w, cx, base + 2, cz + z, AIR);
        }
        for (int z = zDoor + 1; z <= zDoor + 3; z++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = 1; dy <= 3; dy++) set(w, cx + dx, base + dy, cz + z, AIR);
            }
        }
        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        set(w, cx, base + 1, cz + zDoor, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(w, cx, base + 2, cz + zDoor, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        // Furnishings.
        BlockState lantern = Blocks.SEA_LANTERN.defaultBlockState();
        set(w, cx, base + 11, cz, lantern);
        set(w, cx + 4, base + 6, cz, lantern);
        set(w, cx - 4, base + 6, cz, lantern);
        set(w, cx, base + 6, cz - 4, lantern);
        set(w, cx - 2, base + 1, cz, Blocks.CRAFTING_TABLE.defaultBlockState());
        set(w, cx, base + 1, cz - 2, Blocks.FURNACE.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH));
        BlockPos chest = new BlockPos(cx + 2, base + 1, cz);
        w.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST), FLAGS);
        fillChest(w, chest,
                new ItemStack(Items.COD, 8),
                new ItemStack(Items.KELP, 16),
                new ItemStack(Items.DRIED_KELP, 16),
                new ItemStack(Items.BREAD, 8),
                new ItemStack(Items.COAL, 16));
    }

    // ---------------------------------------------------------------- diner

    private static void buildDiner(ServerLevel w, int x0, int z0, int base) {
        final int W = 17, D = 11, H = 5;
        BlockState red = Blocks.CONCRETE.pick(DyeColor.RED).defaultBlockState();
        BlockState white = Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState();
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState roof = Blocks.DARK_OAK_PLANKS.defaultBlockState();

        for (int dx = 0; dx < W; dx++) {
            for (int dz = 0; dz < D; dz++) {
                for (int dy = 0; dy <= H; dy++) {
                    boolean edge = dx == 0 || dx == W - 1 || dz == 0 || dz == D - 1;
                    BlockState s;
                    if (dy == 0) {
                        s = ((dx + dz) & 1) == 0 ? white : red;
                    } else if (dy == H) {
                        s = roof;
                    } else if (edge) {
                        boolean frontBack = dz == 0 || dz == D - 1;
                        boolean window = dy == 3 && (frontBack
                                ? (dx % 2 == 1 && dx >= 2 && dx <= W - 3)
                                : dz % 2 == 1);
                        s = window ? glass : (dy == 2 ? white : red);
                    } else {
                        s = AIR;
                    }
                    set(w, x0 + dx, base + dy, z0 + dz, s);
                }
            }
        }

        // Front door (south face), centered.
        BlockState door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH);
        int dxDoor = x0 + W / 2;
        set(w, dxDoor, base + 1, z0 + D - 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
        set(w, dxDoor, base + 2, z0 + D - 1, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));

        // Ceiling lights.
        for (int lx : new int[] {3, 8, 13}) {
            for (int lz : new int[] {3, 7}) set(w, x0 + lx, base + H, z0 + lz, Blocks.SEA_LANTERN.defaultBlockState());
        }

        // Service counter with a gap in the middle.
        for (int dx = 2; dx <= W - 3; dx++) {
            if (dx == W / 2) continue;
            set(w, x0 + dx, base + 1, z0 + 5, Blocks.DARK_OAK_PLANKS.defaultBlockState());
            set(w, x0 + dx, base + 2, z0 + 5, Blocks.DARK_OAK_SLAB.defaultBlockState());
        }

        // Kitchen: three smokers, a crafting table, two supply chests.
        BlockState smoker = Blocks.SMOKER.defaultBlockState().setValue(AbstractFurnaceBlock.FACING, Direction.SOUTH);
        for (int sx : new int[] {3, 5, 7}) set(w, x0 + sx, base + 1, z0 + 1, smoker);
        set(w, x0 + 10, base + 1, z0 + 1, Blocks.CRAFTING_TABLE.defaultBlockState());

        BlockState chestState = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH);
        BlockPos c1 = new BlockPos(x0 + 14, base + 1, z0 + 1);
        BlockPos c2 = new BlockPos(x0 + 15, base + 1, z0 + 1);
        w.setBlock(c1, chestState, FLAGS);
        w.setBlock(c2, chestState, FLAGS);
        fillChest(w, c1,
                new ItemStack(Items.COD, 32),
                new ItemStack(Items.KELP, 32),
                new ItemStack(Items.DRIED_KELP, 32),
                new ItemStack(Items.BREAD, 32));
        fillChest(w, c2,
                new ItemStack(Items.COAL, 64),
                new ItemStack(Items.CHARCOAL, 32),
                new ItemStack(HollowReef.RAW_PATTY, 8));

        // Dining area: three tables with stools.
        for (int tx : new int[] {3, 8, 13}) {
            set(w, x0 + tx, base + 1, z0 + 8, Blocks.OAK_FENCE.defaultBlockState());
            set(w, x0 + tx, base + 2, z0 + 8, Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
            set(w, x0 + tx - 1, base + 1, z0 + 8, Blocks.OAK_SLAB.defaultBlockState());
            set(w, x0 + tx + 1, base + 1, z0 + 8, Blocks.OAK_SLAB.defaultBlockState());
        }

        // Diner regulars.
        spawnFolk(w, 0, x0 + 8.5, base + 1, z0 + 2.5);
        spawnFolk(w, 3, x0 + 5.5, base + 1, z0 + 9.5);
    }

    // ------------------------------------------------------------ residents

    private static void spawnFolk(ServerLevel w, int variant, double x, double y, double z) {
        ReefFolkEntity e = ModEntities.REEF_FOLK.create(w, EntitySpawnReason.STRUCTURE);
        if (e == null) return;
        e.setVariant(variant);
        e.snapTo(x, y, z, 0f, 0f);
        e.setCustomName(Component.literal(e.persona().name()));
        e.setCustomNameVisible(true);
        e.setPersistenceRequired();
        w.addFreshEntity(e);
    }

    private static void spawnFish(ServerLevel w, int variant, double x, double y, double z) {
        TalkingFishEntity e = ModEntities.TALKING_FISH.create(w, EntitySpawnReason.STRUCTURE);
        if (e == null) return;
        e.setVariant(variant);
        e.snapTo(x, y, z, 0f, 0f);
        e.setCustomName(Component.literal(e.persona().name()));
        e.setCustomNameVisible(true);
        e.setPersistenceRequired();
        w.addFreshEntity(e);
    }

    /**
     * Glass tank so the fish always have water, wherever the seabed is. It has a glass lid: the
     * reef floor is underwater, and with an open top the fish swim off into the sea.
     */
    private static void buildAquarium(ServerLevel w, int x0, int z0, int base) {
        final int W = 9, D = 7;
        BlockState glass = Blocks.GLASS.defaultBlockState();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int dx = 0; dx < W; dx++) {
            for (int dz = 0; dz < D; dz++) {
                boolean edge = dx == 0 || dx == W - 1 || dz == 0 || dz == D - 1;
                set(w, x0 + dx, base, z0 + dz, Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                for (int dy = 1; dy <= 5; dy++) {
                    BlockState s = edge || dy == 5 ? glass : water;
                    set(w, x0 + dx, base + dy, z0 + dz, s);
                }
            }
        }
        set(w, x0 + W / 2, base + 1, z0 + D / 2, Blocks.SEA_LANTERN.defaultBlockState());
        set(w, x0 + 2, base + 1, z0 + 2, Blocks.KELP_PLANT.defaultBlockState());
        set(w, x0 + 6, base + 1, z0 + 4, Blocks.KELP_PLANT.defaultBlockState());

        for (int i = 0; i < 3; i++) {
            spawnFish(w, i, x0 + 2.5 + i * 2, base + 3, z0 + 3.5);
        }
    }

    // ----------------------------------------------------------------- cave

    private static void buildCave(ServerLevel w, int cx, int cz, int base) {
        // Diagonal tunnel heading +x and down.
        for (int i = 0; i <= 12; i++) {
            for (int dz = -1; dz <= 1; dz++) {
                for (int dy = -1; dy <= 2; dy++) set(w, cx + i, base - i + dy, cz + dz, AIR);
            }
        }

        // Entrance marker: a lone sea lantern on a cobblestone cairn, just west of the tunnel
        // mouth (the tunnel used to carve it away).
        set(w, cx - 2, base + 1, cz, Blocks.COBBLESTONE.defaultBlockState());
        set(w, cx - 2, base + 2, cz, Blocks.SEA_LANTERN.defaultBlockState());

        // Round chamber at the end.
        int rx = cx + 13, ry = base - 12, rz = cz;
        for (int dx = -4; dx <= 4; dx++) {
            for (int dy = -4; dy <= 4; dy++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= 12.25) set(w, rx + dx, ry + dy, rz + dz, AIR);
                }
            }
        }
        set(w, rx, ry + 3, rz, Blocks.SEA_LANTERN.defaultBlockState());

        BlockPos chest = new BlockPos(rx, ry - 3, rz);
        w.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.WEST), FLAGS);
        fillChest(w, chest, new ItemStack(HollowReef.SPATULA));

        // Two guardians that never despawn.
        for (int i = 0; i < 2; i++) {
            DrifterEntity d = ModEntities.DRIFTER.create(w, EntitySpawnReason.STRUCTURE);
            if (d == null) continue;
            d.snapTo(rx - 2 + i * 4, ry - 3, rz + 1, 0f, 0f);
            d.setPersistenceRequired();
            w.addFreshEntity(d);
        }
    }

    // ------------------------------------------------------------ map sites

    private static void mapChest(ServerLevel w, BlockPos p, Direction facing, ItemStack... stacks) {
        w.setBlock(p, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), FLAGS);
        fillChest(w, p, stacks);
    }

    /** A dark oak hull lying on the seabed, tilted mast, the chest in the hold. Map piece 1. */
    private static void buildShipwreck(ServerLevel w, int cx, int cz, int base) {
        BlockState hull = Blocks.DARK_OAK_PLANKS.defaultBlockState();
        BlockState rail = Blocks.DARK_OAK_FENCE.defaultBlockState();
        BlockState mast = Blocks.STRIPPED_DARK_OAK_LOG.defaultBlockState();
        // Hull along x: 13 long, 5 wide at the middle, narrowing to a point at the bow (+x).
        for (int dx = -6; dx <= 6; dx++) {
            int half = dx >= 4 ? 6 - dx : 2;
            for (int dz = -half; dz <= half; dz++) {
                boolean side = Math.abs(dz) == half || dx == -6;
                set(w, cx + dx, base + 1, cz + dz, hull);
                for (int dy = 2; dy <= 3; dy++) {
                    // A broken gap in the port side so you can swim in.
                    boolean hole = dz == -half && (dx == -1 || dx == 0);
                    set(w, cx + dx, base + dy, cz + dz, side && !hole ? hull : AIR);
                }
                if (side && Math.floorMod(dx, 2) == 0) set(w, cx + dx, base + 4, cz + dz, rail);
            }
        }
        // Half a deck at the stern.
        for (int dx = -5; dx <= -3; dx++) {
            for (int dz = -1; dz <= 1; dz++) set(w, cx + dx, base + 4, cz + dz, Blocks.DARK_OAK_SLAB.defaultBlockState());
        }
        // Snapped mast leaning toward the bow.
        for (int i = 0; i < 7; i++) set(w, cx + 1 + i / 2, base + 2 + i, cz, mast);
        set(w, cx + 4, base + 9, cz + 1, Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState());
        set(w, cx + 4, base + 8, cz + 1, Blocks.WOOL.pick(DyeColor.WHITE).defaultBlockState());
        set(w, cx - 4, base + 2, cz + 1, Blocks.SEA_LANTERN.defaultBlockState());
        set(w, cx + 2, base + 2, cz + 1, Blocks.BARREL.defaultBlockState());
        mapChest(w, new BlockPos(cx - 2, base + 2, cz + 1), Direction.NORTH,
                new ItemStack(HollowReef.MAP_PIECES[0]),
                new ItemStack(Items.DIAMOND, 3),
                new ItemStack(Items.GOLD_INGOT, 8),
                new ItemStack(Items.IRON_INGOT, 12),
                new ItemStack(Items.EMERALD, 6),
                new ItemStack(Items.GOLDEN_APPLE, 2),
                new ItemStack(Items.COOKED_SALMON, 12),
                new ItemStack(Items.COOKED_COD, 12),
                new ItemStack(HollowReef.REEF_BURGER, 4),
                new ItemStack(Items.TURTLE_HELMET));
    }

    /** A ring of broken prismarine pillars around a coral bed, chest on an altar. Map piece 2. */
    private static void buildRuins(ServerLevel w, int cx, int cz, int base) {
        BlockState floor = Blocks.PRISMARINE_BRICKS.defaultBlockState();
        BlockState pillar = Blocks.PRISMARINE.defaultBlockState();
        BlockState top = Blocks.DARK_PRISMARINE.defaultBlockState();
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                int r2 = dx * dx + dz * dz;
                if (r2 <= 36) set(w, cx + dx, base, cz + dz, floor);
                if (r2 <= 36) for (int dy = 1; dy <= 6; dy++) set(w, cx + dx, base + dy, cz + dz, AIR);
            }
        }
        // Eight pillars of different heights, some fallen short.
        int[] heights = {5, 2, 4, 6, 3, 5, 1, 4};
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            int px = cx + (int) Math.round(Math.cos(a) * 5), pz = cz + (int) Math.round(Math.sin(a) * 5);
            for (int dy = 1; dy <= heights[i]; dy++) set(w, px, base + dy, pz, pillar);
            if (heights[i] >= 4) set(w, px, base + heights[i] + 1, pz, top);
        }
        // Coral garden.
        BlockState[] coral = {Blocks.BRAIN_CORAL_BLOCK.defaultBlockState(), Blocks.TUBE_CORAL_BLOCK.defaultBlockState(),
                Blocks.FIRE_CORAL_BLOCK.defaultBlockState(), Blocks.HORN_CORAL_BLOCK.defaultBlockState()};
        int[][] spots = {{-3, 1}, {2, -3}, {3, 2}, {-2, -2}, {0, 3}, {-3, -1}};
        for (int i = 0; i < spots.length; i++) set(w, cx + spots[i][0], base + 1, cz + spots[i][1], coral[i % 4]);
        // Altar.
        set(w, cx, base + 1, cz, Blocks.CHISELED_STONE_BRICKS.defaultBlockState());
        set(w, cx + 1, base + 1, cz, Blocks.SEA_LANTERN.defaultBlockState());
        set(w, cx - 1, base + 1, cz, Blocks.SEA_LANTERN.defaultBlockState());
        mapChest(w, new BlockPos(cx, base + 2, cz), Direction.SOUTH,
                new ItemStack(HollowReef.MAP_PIECES[1]),
                new ItemStack(Items.DIAMOND, 4),
                new ItemStack(Items.EMERALD, 8),
                new ItemStack(Items.TRIDENT),
                new ItemStack(Items.HEART_OF_THE_SEA),
                new ItemStack(Items.GOLDEN_APPLE, 3),
                new ItemStack(Items.GOLDEN_CARROT, 16),
                new ItemStack(Items.COOKED_BEEF, 12),
                new ItemStack(Items.PUMPKIN_PIE, 8));
    }

    /** A drowned lighthouse with its top broken off; the chest is at the top. Map piece 3. */
    private static void buildLighthouse(ServerLevel w, int cx, int cz, int base) {
        BlockState white = Blocks.CONCRETE.pick(DyeColor.WHITE).defaultBlockState();
        BlockState red = Blocks.CONCRETE.pick(DyeColor.RED).defaultBlockState();
        BlockState stone = Blocks.STONE_BRICKS.defaultBlockState();
        final int H = 18;
        for (int dy = 0; dy <= H; dy++) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    int r2 = dx * dx + dz * dz;
                    if (r2 > 10) continue;
                    BlockState s;
                    if (dy == 0 || dy == H) s = stone;
                    else if (r2 >= 7) {
                        // The broken top: the wall is missing on one side.
                        if (dy > H - 4 && dx > 0) s = AIR;
                        else s = (dy / 3) % 2 == 0 ? white : red;
                    } else s = AIR;
                    set(w, cx + dx, base + dy, cz + dz, s);
                }
            }
        }
        // Doorway on the south side, and a ladder up the north wall.
        set(w, cx, base + 1, cz + 3, AIR);
        set(w, cx, base + 2, cz + 3, AIR);
        BlockState ladder = Blocks.LADDER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.LadderBlock.FACING, Direction.SOUTH);
        for (int dy = 1; dy < H; dy++) set(w, cx, base + dy, cz - 2, ladder);
        set(w, cx, base + H, cz - 2, AIR);
        // The lamp room: a dead lantern and the chest.
        set(w, cx + 1, base + H + 1, cz, Blocks.SEA_LANTERN.defaultBlockState());
        set(w, cx - 1, base + H + 1, cz + 1, Blocks.COBBLESTONE_WALL.defaultBlockState());
        set(w, cx - 1, base + 1, cz, Blocks.SEA_LANTERN.defaultBlockState());
        mapChest(w, new BlockPos(cx - 1, base + H + 1, cz - 1), Direction.EAST,
                new ItemStack(HollowReef.MAP_PIECES[2]),
                new ItemStack(Items.DIAMOND, 5),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE),
                new ItemStack(Items.DIAMOND_CHESTPLATE),
                new ItemStack(Items.EXPERIENCE_BOTTLE, 16),
                new ItemStack(Items.COOKED_PORKCHOP, 12),
                new ItemStack(Items.BREAD, 16),
                new ItemStack(HollowReef.REEF_BURGER, 6),
                new ItemStack(Items.CAKE));
    }
}
