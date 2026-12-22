package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

/** Puts Lull up: ten houses and a chapel round a hole in the ground. Everything's measured from the ground block in the middle. */
final class Village {
    /** Blocks from the middle that are touched at all, and that are made quite flat; between the two it slopes to meet the land. */
    static final int REACH = 40, FLAT = 31;

    /** Where a house stands, which way its door looks, and who lives there. Nobody, if they've already been given. */
    record House(int x, int z, Direction front, List<String> people) {
        Rotation turn() {
            return switch (front) {
                case WEST -> Rotation.CLOCKWISE_90;
                case NORTH -> Rotation.CLOCKWISE_180;
                case EAST -> Rotation.COUNTERCLOCKWISE_90;
                default -> Rotation.NONE;
            };
        }

        /** A place in the house, given as if its door looked south. */
        BlockPos at(BlockPos middle, int x, int y, int z) {
            return middle.offset(this.x, y, this.z).offset(new BlockPos(x, 0, z).rotate(turn()));
        }

        BlockPos door(BlockPos middle) {
            return at(middle, 0, 1, 3);
        }

        /** The block in front of the door. */
        BlockPos step(BlockPos middle) {
            return at(middle, 0, 1, 4);
        }
    }

    /** The miner's own house, empty since the day after he was. */
    static final int MARROWS = 2;
    static final List<House> HOUSES = List.of(
            new House(-14, -20, Direction.SOUTH, List.of("Reverend Ames")), new House(14, -20, Direction.SOUTH, List.of("Tam Hobb", "Elsie Hobb")),
            new House(-21, -8, Direction.EAST, List.of()), new House(21, -8, Direction.WEST, List.of("Ada Pell", "Joss Pell")),
            new House(-21, 4, Direction.EAST, List.of("Widow Crane")), new House(21, 4, Direction.WEST, List.of("Bram Tully", "Nell Tully")),
            new House(-21, 16, Direction.EAST, List.of("Old Hobb")), new House(21, 16, Direction.WEST, List.of()),
            new House(-8, 21, Direction.NORTH, List.of("Ida Vane", "Kit Vane")), new House(8, 21, Direction.NORTH, List.of("Mother Lorne")));
    private static final House CHAPEL = new House(0, -22, Direction.SOUTH, List.of());

    static final BlockPos CHAPEL_DOOR = CHAPEL.at(BlockPos.ZERO, 0, 1, 6);

    private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private final ServerLevel level;
    private final BlockPos middle;
    private final Random random;
    private final List<BlockPos> placed = new ArrayList<>();

    Village(ServerLevel level, BlockPos middle) {
        this.level = level;
        this.middle = middle;
        this.random = new Random(level.getSeed() ^ middle.asLong());
    }

    static BlockPos lectern(BlockPos middle) {
        return CHAPEL.at(middle, 0, 1, -4);
    }

    static BlockPos sign(BlockPos middle) {
        return middle.offset(3, 1, 28);
    }

    /** Where the road comes in. */
    static BlockPos gate(BlockPos middle) {
        return middle.offset(0, 1, 34);
    }

    /** The middling height of the ground there: the block, not the air over it. */
    static int ground(ServerLevel level, int x, int z) {
        List<Integer> heights = new ArrayList<>();
        for (int dx = -28; dx <= 28; dx += 7) for (int dz = -28; dz <= 28; dz += 7) heights.add(top(level, x + dx, z + dz));
        heights.sort(null);
        return Math.max(heights.get(heights.size() / 2), level.getMinY() + 3);
    }

    /** The highest block of actual ground: not trees, plants, snow or water. */
    private static int top(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), z);
        while (pos.getY() > level.getMinY() && soft(level.getBlockState(pos))) pos.move(Direction.DOWN);
        return pos.getY();
    }

    private static boolean soft(BlockState state) {
        return state.isAir() || state.canBeReplaced() || !state.getFluidState().isEmpty() || state.is(BlockTags.LEAVES) || state.is(BlockTags.LOGS) || !state.isSolid();
    }

    void build() {
        land();
        for (House house : HOUSES) path(house.step(middle));
        path(CHAPEL.at(middle, 0, 1, 7));
        path(gate(middle));
        for (House house : HOUSES) house(house);
        chapel();
        shaft();
        for (int x : new int[] {-9, 9}) for (int z : new int[] {-9, 9}) {
            for (int y = 1; y <= 3; y++) set(middle.offset(x, y, z), Blocks.DARK_OAK_FENCE.defaultBlockState());
            set(middle.offset(x, 4, z), Blocks.LANTERN.defaultBlockState());
        }
        for (int z : new int[] {-27, -24, -21, -18}) {           // who's in them, nobody will say
            set(middle.offset(-7, 0, z), Blocks.PODZOL.defaultBlockState());
            set(middle.offset(-7, 1, z - 1), Blocks.COBBLED_DEEPSLATE_WALL.defaultBlockState());
        }
        set(sign(middle), Blocks.DARK_OAK_SIGN.defaultBlockState());
        // Fences, panes and stairs settle into each other once everything's there.
        for (BlockPos pos : placed) {
            BlockState state = level.getBlockState(pos), settled = Block.updateFromNeighbourShapes(state, level, pos);
            if (settled != state && !settled.isAir()) level.setBlock(pos, settled, QUIETLY);
        }
    }

    private void set(BlockPos pos, BlockState state) {
        level.setBlock(pos, state, QUIETLY);
        placed.add(pos.immutable());
    }

    private void land() {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = -REACH; dx <= REACH; dx++) for (int dz = -REACH; dz <= REACH; dz++) {
            double far = Math.sqrt(dx * dx + dz * dz);
            if (far > REACH) continue;
            int x = middle.getX() + dx, z = middle.getZ() + dz, was = top(level, x, z);
            int now = far <= FLAT ? middle.getY() : (int) Math.round(middle.getY() + (was - middle.getY()) * (far - FLAT) / (REACH - FLAT));
            BlockState skin = level.getBlockState(pos.set(x, was, z));
            if (far <= FLAT || !skin.is(BlockTags.SAND)) skin = Blocks.GRASS_BLOCK.defaultBlockState();
            // Trees at the edge are cut with the neighbors told, so what's left of their leaves falls.
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z); y > now; y--) {
                if (!level.getBlockState(pos.set(x, y, z)).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), far > FLAT ? Block.UPDATE_ALL : Block.UPDATE_CLIENTS);
            }
            for (int y = Math.min(was, now); y < now; y++) level.setBlock(pos.set(x, y, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(pos.set(x, now, z), skin, Block.UPDATE_CLIENTS);
        }
    }

    /** Two blocks wide, from a doorstep to the ring round the shaft. */
    private void path(BlockPos from) {
        int dx = from.getX() - middle.getX(), dz = from.getZ() - middle.getZ(), steps = Math.max(Math.abs(dx), Math.abs(dz)) * 2;
        for (int i = 0; i <= steps; i++) {
            BlockPos at = middle.offset(Math.round(dx * (float) i / steps), 0, Math.round(dz * (float) i / steps));
            for (BlockPos pos : new BlockPos[] {at, at.east(), at.south()}) if (level.getBlockState(pos).is(Blocks.GRASS_BLOCK)) set(pos, Blocks.DIRT_PATH.defaultBlockState());
        }
    }

    private void put(House house, int x, int y, int z, BlockState state) {
        set(house.at(middle, x, y, z), state.rotate(house.turn()));
    }

    private void put(House house, int x, int y, int z, Block block) {
        put(house, x, y, z, block.defaultBlockState());
    }

    private static BlockState stair(Block block, Direction up) {
        return block.defaultBlockState().setValue(StairBlock.FACING, up);
    }

    private void door(House house, int z) {
        BlockState door = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        put(house, 0, 1, z, door);
        put(house, 0, 2, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
    }

    private void house(House house) {
        boolean empty = house.people.isEmpty();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
            put(house, x, 0, z, Blocks.SPRUCE_PLANKS);
            boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3, wall = Math.abs(x) == 3 || Math.abs(z) == 3;
            for (int y = 1; y <= 3; y++) if (wall) put(house, x, y, z, corner ? Blocks.DARK_OAK_LOG : y == 1 ? Blocks.COBBLESTONE : Blocks.DYED_TERRACOTTA.white());
            put(house, x, 4, z, wall ? Blocks.DYED_TERRACOTTA.white() : Blocks.DARK_OAK_PLANKS);
        }
        for (int x : new int[] {-3, 3}) for (int z = -2; z <= 2; z++) for (int y = 5; y < 8 - Math.abs(z); y++) put(house, x, y, z, Blocks.DYED_TERRACOTTA.white());
        for (int x = -4; x <= 4; x++) {
            for (int i = 0; i < 4; i++) {
                put(house, x, 4 + i, 4 - i, stair(Blocks.DARK_OAK_STAIRS, Direction.NORTH));
                put(house, x, 4 + i, i - 4, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
            }
            put(house, x, 8, 0, Blocks.DARK_OAK_SLAB);
        }
        door(house, 3);
        for (int[] window : new int[][] {{-3, 0}, {3, 0}, {-2, 3}, {2, 3}, {0, -3}}) put(house, window[0], 2, window[1], Blocks.GLASS_PANE);
        BlockState bed = Blocks.BED.gray().defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        put(house, -2, 1, -1, bed.setValue(BedBlock.PART, BedPart.FOOT));
        put(house, -2, 1, -2, bed.setValue(BedBlock.PART, BedPart.HEAD));
        put(house, 2, 1, -2, Blocks.DARK_OAK_FENCE);
        put(house, 2, 2, -2, Blocks.SPRUCE_PRESSURE_PLATE);
        put(house, 1, 1, -2, stair(Blocks.SPRUCE_STAIRS, Direction.WEST));
        put(house, -2, 1, 2, Blocks.BARREL);
        if (level.getBlockEntity(house.at(middle, -2, 1, 2)) instanceof BarrelBlockEntity barrel) {
            if (HOUSES.indexOf(house) == MARROWS) {
                barrel.setItem(11, KeepsakeItem.letter(2));
                barrel.setItem(13, new ItemStack(Things.PHOTOGRAPH));
                barrel.setItem(15, new ItemStack(Things.TIN_WHISTLE));
            } else for (int i = 0; i < 4; i++) {
                ItemStack[] pantry = {new ItemStack(Items.BREAD, 3), new ItemStack(Items.APPLE, 4), new ItemStack(Items.CANDLE, 2), new ItemStack(Items.POTATO, 5), new ItemStack(Items.EMERALD), new ItemStack(Items.COAL, 6)};
                barrel.setItem(random.nextInt(27), pantry[random.nextInt(pantry.length)]);
            }
        }
        if (empty) {
            put(house, 0, 2, 4, Things.CHALK_LINE.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
            put(house, 2, 3, 2, Blocks.COBWEB);
            put(house, -2, 3, -2, Blocks.COBWEB);
        } else {
            put(house, 0, 3, 0, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            put(house, 1, 3, 4, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
    }

    private void chapel() {
        House c = CHAPEL;
        for (int x = -4; x <= 4; x++) for (int z = -6; z <= 6; z++) {
            put(c, x, 0, z, Blocks.POLISHED_DEEPSLATE);
            if (Math.abs(x) == 4 || Math.abs(z) == 6) for (int y = 1; y <= 6; y++) put(c, x, y, z, random.nextInt(4) == 0 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS);
        }
        for (int z : new int[] {-6, 6}) for (int x = -3; x <= 3; x++) for (int y = 7; y < 11 - Math.abs(x); y++) put(c, x, y, z, Blocks.STONE_BRICKS);
        for (int z = -7; z <= 7; z++) {
            for (int i = 0; i < 5; i++) {
                put(c, 5 - i, 6 + i, z, stair(Blocks.DARK_OAK_STAIRS, Direction.WEST));
                put(c, i - 5, 6 + i, z, stair(Blocks.DARK_OAK_STAIRS, Direction.EAST));
            }
            put(c, 0, 11, z, Blocks.DARK_OAK_SLAB);
        }
        door(c, 6);
        for (int x : new int[] {-4, 4}) for (int z : new int[] {-3, 0, 3}) for (int y = 2; y <= 4; y++) put(c, x, y, z, Blocks.GLASS_PANE);
        for (int z : new int[] {-1, 1, 3}) for (int x : new int[] {-3, -2, 2, 3}) put(c, x, 1, z, stair(Blocks.DARK_OAK_STAIRS, Direction.SOUTH));
        for (int z : new int[] {-3, 2}) {
            for (int y = 7; y <= 10; y++) put(c, 0, y, z, Blocks.IRON_CHAIN);
            put(c, 0, 6, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        }
        for (int x : new int[] {-2, 2}) {
            put(c, x, 1, -5, Blocks.POLISHED_BLACKSTONE);
            put(c, x, 2, -5, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.CANDLES, 3).setValue(BlockStateProperties.LIT, true));
        }
        put(c, 0, 1, -4, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.SOUTH).setValue(LecternBlock.HAS_BOOK, true));
    }

    /** The shaft: a hole too deep to see the bottom of, a rail round it with a gap, and a winding frame over it. */
    private void shaft() {
        int bottom = Math.max(-14, level.getMinY() + 1 - middle.getY());
        for (int dx = -7; dx <= 7; dx++) for (int dz = -7; dz <= 7; dz++) {
            if (dx * dx + dz * dz > 52) continue;
            int n = random.nextInt(6);
            set(middle.offset(dx, 0, dz), (n < 3 ? Blocks.COBBLED_DEEPSLATE : n < 5 ? Blocks.COARSE_DIRT : Blocks.TUFF).defaultBlockState());
        }
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
            boolean rim = Math.abs(dx) == 2 || Math.abs(dz) == 2, corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
            for (int y = bottom; y <= 0; y++) set(middle.offset(dx, y, dz), (rim ? Blocks.DEEPSLATE_BRICKS : y == bottom ? Blocks.COAL_BLOCK : Blocks.AIR).defaultBlockState());
            if (corner) for (int y = 1; y <= 5; y++) set(middle.offset(dx, y, dz), Blocks.DARK_OAK_LOG.defaultBlockState());
            else if (rim && !(dx == 0 && dz == 2)) set(middle.offset(dx, 1, dz), Blocks.DARK_OAK_FENCE.defaultBlockState());
            if (rim || dx == 0) set(middle.offset(dx, 6, dz), Blocks.DARK_OAK_PLANKS.defaultBlockState());
        }
        for (int y = -3; y <= 5; y++) set(middle.offset(0, y, 0), Blocks.IRON_CHAIN.defaultBlockState());
        set(middle.offset(3, 1, 2), Things.LIFT_BELL.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
    }
}
