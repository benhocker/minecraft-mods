package net.benhocker.merrydeep;

import java.util.ArrayList;
import java.util.List;

import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.NanEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Builds Merrydeep with plain setBlock calls: the post office in the west, main street running east
 * with six houses either side, and a plywood wall where the set ends. The other three neighbors'
 * places are in {@link Backlot}, and what goes wrong with it all is in {@link Decay}.
 */
public final class Town {
    /** Top of the seabed; you stand at FLOOR + 1. Matches the layers in dimension/merrydeep.json. */
    public static final int FLOOR = 31;
    public static final Vec3 LOBBY = new Vec3(-12.5, FLOOR + 1, 0.5);
    public static final int STREET_END = 90;
    static final int SUN_X = 83, SUN_Y = FLOOR + 24, BEAM_Y = FLOOR + 40;
    static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** @param side which side of the street: 1 south, -1 north */
    public record House(String name, int x, int side) {
        public BlockPos mat() {
            return new BlockPos(x, FLOOR, side * 5);
        }

        int z() {
            return side * 13;
        }
    }

    /** In delivery order. */
    public static final House[] HOUSES = {
            new House("Kettle", 12, 1), new House("Roller Skate", 22, -1), new House("Alarm Clock", 42, 1),
            new House("Lampshade", 50, -1), new House("Pudding Molds", 62, 1), new House("Thimble", 72, -1)};
    /** Cold puddings already waiting at each house when you get there. */
    public static final int[] OLD_PUDDINGS = {0, 0, 2, 5, 9, 14};

    /** Where the mailboxes stand, either side of the path and clear of doors, lamps and people. */
    public static final BlockPos[] MAILBOXES = {
            box(11, -4), box(15, 4), box(19, -4), box(25, -4), box(33, -4), box(45, 4), box(48, 4), box(53, -4),
            box(65, 4), box(69, -4), box(75, -4), box(84, 4)};

    private static BlockPos box(int x, int z) {
        return new BlockPos(x, FLOOR + 1, z);
    }

    public static boolean onRigging(Entity entity) {
        return entity.getX() > 78 && entity.getX() < 86 && entity.getY() > FLOOR + 3;
    }

    public static boolean inPostOffice(Entity entity) {
        return entity.getX() > -18 && entity.getX() < -1 && Math.abs(entity.getZ() - 0.5) < 9.5 && entity.getY() < FLOOR + 12;
    }

    static final Block WATER = Blocks.WATER;

    final ServerLevel level;
    /** The first time: signs and people too, which would double up if put in again. */
    private final boolean fresh;
    /** Houses are drawn as empty shells with the front off. */
    private boolean hollow;

    Town(ServerLevel level, boolean fresh) {
        this.level = level;
        this.fresh = fresh;
        // Generate every chunk the town touches before placing anything in it.
        for (int cx = -2; cx <= 6; cx++) {
            for (int cz = -3; cz <= 2; cz++) level.getChunk(cx, cz);
        }
    }

    public static void build(ServerLevel level) {
        Town t = new Town(level, true);
        t.blocks();
        t.people();
        new Backlot(t).people();
    }

    /** Adds what a town from before the other three neighbors is missing. */
    public static void upgrade(ServerLevel level) {
        Backlot backlot = new Backlot(new Town(level, true));
        backlot.blocks();
        backlot.people();
    }

    /** Every block as it was on the first day. Puddings, people and signs are left alone. */
    static void restore(ServerLevel level) {
        Town t = new Town(level, false);
        t.fill(-20, FLOOR, -30, STREET_END - 1, FLOOR, 30, Merrydeep.BUTTER_SAND);
        t.fill(SUN_X, FLOOR + 6, -14, SUN_X + 1, BEAM_Y - 1, 14, WATER);
        t.blocks();
        addMailboxes(level);
    }

    static void hollowOut(ServerLevel level) {
        Town t = new Town(level, false);
        t.hollow = true;
        t.houses();
    }

    private void blocks() {
        pompoms();
        street();
        postOffice();
        houses();
        cart();
        backdrop();
        sun(false, false, true);
        new Backlot(this).blocks();
    }

    private void houses() {
        kettle(HOUSES[0]);
        rollerSkate(HOUSES[1]);
        alarmClock(HOUSES[2]);
        lampshade(HOUSES[3]);
        puddingMolds(HOUSES[4]);
        thimble(HOUSES[5]);
    }

    /** Also for towns built before there were any, so only where there's still open water. */
    public static void addMailboxes(ServerLevel level) {
        for (BlockPos pos : MAILBOXES) {
            if (level.getBlockState(pos).is(WATER)) level.setBlock(pos, Merrydeep.MAILBOX.defaultBlockState(), FLAGS);
        }
    }

    // ---------------------------------------------------------------- changes during the round

    public static void servePudding(ServerLevel level, House house) {
        level.setBlock(house.mat().offset(0, 1, house.side()), Merrydeep.PUDDING.defaultBlockState(), FLAGS);
    }

    /** The cold ones, in rows either side of the door, spreading as there are more of them. */
    public static void leaveOldPuddings(ServerLevel level, int houseIndex) {
        House house = HOUSES[houseIndex];
        for (int i = 0; i < OLD_PUDDINGS[houseIndex]; i++) {
            int step = i / 4 + 1;
            int dx = i % 2 == 0 ? step : -step;
            int out = i % 4 < 2 ? 1 : 0;
            level.setBlock(house.mat().offset(dx, 1, house.side() * out), Merrydeep.STALE_PUDDING.defaultBlockState(), FLAGS);
        }
    }

    /** Takes every pudding off the doorsteps again. */
    static void clearPuddings(ServerLevel level) {
        for (House house : HOUSES) {
            for (BlockPos p : BlockPos.betweenClosed(house.mat().offset(-5, 1, -1), house.mat().offset(5, 1, 1))) {
                if (level.getBlockState(p).is(Merrydeep.PUDDING) || level.getBlockState(p).is(Merrydeep.STALE_PUDDING)) level.setBlock(p, WATER.defaultBlockState(), FLAGS);
            }
        }
    }

    /** @param slipped one of its ropes has given way, so it hangs low and crooked
     *  @param out     the light has gone, and so has its smile */
    public static void hangSun(ServerLevel level, boolean slipped, boolean out) {
        Town t = new Town(level, false);
        t.fill(SUN_X, FLOOR + 6, -14, SUN_X + 1, BEAM_Y - 1, 14, WATER);
        t.sun(slipped, out, true);
    }

    /** After the last episode: ordinary lamps, and a sun that doesn't have to smile. What fell off stays off. */
    static void settle(ServerLevel level) {
        swap(level, Merrydeep.RED_LIGHT, Blocks.SEA_LANTERN);
        Town t = new Town(level, false);
        t.fill(SUN_X, FLOOR + 6, -14, SUN_X + 1, BEAM_Y - 1, 14, WATER);
        t.sun(true, false, false);
    }

    /** Before it again. */
    static void stir(ServerLevel level) {
        swap(level, Blocks.SEA_LANTERN, Merrydeep.RED_LIGHT);
        hangSun(level, true, false);
    }

    private static void swap(ServerLevel level, Block from, Block to) {
        for (BlockPos p : BlockPos.betweenClosed(0, FLOOR + 1, -20, STREET_END, FLOOR + 22, 20)) {
            if (level.getBlockState(p).is(from)) level.setBlock(p, to.defaultBlockState(), FLAGS);
        }
    }

    /** The middle of a front door, on the street side of it. */
    static Vec3 door(House h) {
        return new Vec3(h.x() + 0.5, FLOOR + 1, h.side() > 0 ? 8 : -7);
    }

    /** Every block of the hanging sun, its ropes and any smudges, wherever it's hanging now. */
    public static List<BlockPos> sunBlocks(ServerLevel level) {
        List<BlockPos> blocks = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(SUN_X - 1, FLOOR + 6, -14, SUN_X + 1, BEAM_Y - 1, 14)) {
            if (!level.getBlockState(p).is(WATER)) blocks.add(p.immutable());
        }
        return blocks;
    }

    // ---------------------------------------------------------------- helpers

    void set(int x, int y, int z, Block block) {
        level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), FLAGS);
    }

    void fill(int x0, int y0, int z0, int x1, int y1, int z1, Block block) {
        for (int x = x0; x <= x1; x++) {
            for (int y = y0; y <= y1; y++) {
                for (int z = z0; z <= z1; z++) set(x, y, z, block);
            }
        }
    }

    static Block paint(DyeColor color) {
        return Merrydeep.PAINT.get(color);
    }

    static Block felt(DyeColor color) {
        return Merrydeep.FELT.get(color);
    }

    /** What block goes at a spot in a house, or null for none. u along the street, v up, w toward the street. */
    private interface Shape {
        Block at(int u, int v, int w);
    }

    private void house(House h, Shape shape) {
        for (int u = -10; u <= 10; u++) {
            for (int v = 0; v <= 18; v++) {
                for (int w = -7; w <= 7; w++) {
                    Block block = shape.at(u, v, w);
                    if (block != null) put(h, u, v, w, hollow ? shell(shape, u, v, w, block) : block);
                }
            }
        }
    }

    /** What's left of a block once the front has fallen off: a painted skin, plywood behind it, and nothing at all inside. */
    private static Block shell(Shape shape, int u, int v, int w, Block block) {
        if (w > 0) return WATER;
        if (skin(shape, u, v, w)) return block;
        for (int[] d : SIDES) if (skin(shape, u + d[0], v + d[1], w + d[2])) return Merrydeep.PLYWOOD;
        return WATER;
    }

    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, 0, 1}, {0, 0, -1}};

    private static boolean skin(Shape shape, int u, int v, int w) {
        if (shape.at(u, v, w) == null) return false;
        for (int[] d : SIDES) if (shape.at(u + d[0], v + d[1], w + d[2]) == null) return true;
        return false;
    }

    private void put(House h, int u, int v, int w, Block block) {
        set(h.x() + u, FLOOR + 1 + v, h.z() - h.side() * w, block);
    }

    /** A round front door on a short porch, its shell path, and the doormat. */
    private void door(House h, DyeColor frame, DyeColor door) {
        for (int u = -3; u <= 3; u++) {
            for (int v = 0; v <= 5; v++) {
                double r = Math.hypot(u, v - 2);
                if (r > 3.3) continue;
                for (int w = 1; w <= 6; w++) put(h, u, v, w, r > 2.3 ? paint(frame) : w == 6 ? WATER : paint(door));
            }
        }
        put(h, 1, 2, 5, Blocks.GOLD_BLOCK);
        for (int u = -1; u <= 1; u++) {
            set(h.x() + u, FLOOR, h.side() * 4, Merrydeep.SHELL_CREAM);
            set(h.x() + u, FLOOR, h.side() * 5, Merrydeep.DOORMAT);
            set(h.x() + u, FLOOR, h.side() * 6, Merrydeep.SHELL_CREAM);
        }
    }

    // ---------------------------------------------------------------- street and scenery

    private void street() {
        for (int x = -1; x < STREET_END; x++) {
            for (int z = -3; z <= 3; z++) {
                set(x, FLOOR, z, Math.floorMod(x / 2 + Math.floorDiv(z + 4, 2), 2) == 0 ? Merrydeep.SHELL_CREAM : Merrydeep.SHELL_TEAL);
            }
        }
        for (int x : new int[] {3, 17, 36, 56, 79}) {  // lamps, clear of every door
            for (int side = -1; side <= 1; side += 2) {
                fill(x, FLOOR + 1, side * 4, x, FLOOR + 4, side * 4, paint(DyeColor.WHITE));
                set(x, FLOOR + 5, side * 4, Blocks.SEA_LANTERN);
                set(x, FLOOR + 6, side * 4, paint(DyeColor.ORANGE));
            }
        }
    }

    /** Pom-pom coral: fluffy balls on stalks, scattered where nothing else will stand. */
    private void pompoms() {
        RandomSource random = RandomSource.create(9);
        for (int i = 0; i < 90; i++) {
            int x = -20 + random.nextInt(108);
            int z = (6 + random.nextInt(30)) * (random.nextBoolean() ? 1 : -1);
            int height = 2 + random.nextInt(5);
            double r = 1.2 + random.nextDouble() * 1.4;
            boolean clear = !(x < 1 && Math.abs(z) < 13) && !(x > 24 && x < 36 && z > 0 && z < 13);
            for (House h : HOUSES) {
                if (h.side() * z > 0 && Math.abs(x - h.x()) < 13 && Math.abs(z) < 23) clear = false;
            }
            if (!clear) continue;
            Block fluff = random.nextBoolean() ? Merrydeep.POMPOM_PINK : Merrydeep.POMPOM_TANGERINE;
            fill(x, FLOOR + 1, z, x, FLOOR + height, z, paint(DyeColor.WHITE));
            int reach = (int) Math.ceil(r);
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dy = -reach; dy <= reach; dy++) {
                    for (int dz = -reach; dz <= reach; dz++) {
                        if (dx * dx + dy * dy + dz * dz <= r * r) set(x + dx, FLOOR + 1 + height + reach + dy - 1, z + dz, fluff);
                    }
                }
            }
        }
    }

    /** The end of the set: a plywood wall on props, with hills painted along the bottom. */
    private void backdrop() {
        for (int z = -36; z <= 36; z++) {
            int far = (int) Math.round(9 + 3 * Math.sin(z * 0.21) + 1.5 * Math.sin(z * 0.5));
            int near = (int) Math.round(5 + 2 * Math.sin(z * 0.33 + 2));
            for (int v = 0; v < 30; v++) {
                boolean frame = v == 29 || Math.abs(z) == 36;
                Block block = frame ? paint(DyeColor.BROWN) : v < near ? paint(DyeColor.LIME) : v < far ? paint(DyeColor.CYAN) : Merrydeep.PLYWOOD;
                set(STREET_END, FLOOR + 1 + v, z, block);
            }
            if (z % 12 == 0) {
                for (int i = 0; i < 12; i++) set(STREET_END + 1 + i, FLOOR + 12 - i, z, paint(DyeColor.BROWN));
            }
        }
    }

    /** The painted wooden sun, on two ropes from a beam. Slipped, it hangs from one. */
    private void sun(boolean slipped, boolean out, boolean smiling) {
        fill(SUN_X, BEAM_Y, -16, SUN_X, BEAM_Y + 1, 16, paint(DyeColor.BROWN));
        double turn = slipped ? 0.45 : 0;
        int cy = slipped ? SUN_Y - 7 : SUN_Y, cz = slipped ? 3 : 0;
        for (int dy = -10; dy <= 10; dy++) {
            for (int dz = -10; dz <= 10; dz++) {
                // z grows to the right as you look down the street; turn the drawing, not the blocks
                double a = dz * Math.cos(turn) + dy * Math.sin(turn);
                double b = -dz * Math.sin(turn) + dy * Math.cos(turn);
                double r = Math.hypot(a, b);
                boolean ray = Math.floorMod((int) Math.round(Math.atan2(b, a) / (Math.PI / 12)), 2) == 0;
                if (r > (ray ? 9.6 : 7.2)) continue;
                boolean eye = smiling ? Math.hypot((Math.abs(a) - 2.6) / 1.15, (b - 2) / 1.9) < 1 : Math.abs(Math.abs(a) - 2.8) < 1.6 && Math.abs(b - 1.4) < 0.6;  // shut, at last
                boolean smile = smiling ? r > 3.4 && r < 5 && b < -1.4 : Math.abs(a) < 2.4 && b <= -2.6 && b > -3.6;
                boolean cheek = Math.hypot(Math.abs(a) - 4.6, b + 0.4) < 1.2;
                set(SUN_X, cy + dy, cz + dz, out ? paint(eye || r > 6.6 ? DyeColor.BLACK : DyeColor.GRAY) : eye || smile ? paint(DyeColor.BLACK) : cheek ? paint(DyeColor.PINK)
                        : r > 6.6 ? paint(DyeColor.ORANGE) : paint(DyeColor.YELLOW));
                set(SUN_X + 1, cy + dy, cz + dz, Merrydeep.PLYWOOD);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            int z = side * 5;
            int bottom = slipped && side > 0 ? BEAM_Y - 5 : SUN_Y;  // the snapped one is a stub
            for (int y = BEAM_Y - 1; y >= bottom; y--) {
                if (level.getBlockState(new BlockPos(SUN_X, y, z)).is(WATER)) set(SUN_X, y, z, Merrydeep.ROPE);
                else if (y < BEAM_Y - 1) break;
            }
        }
    }

    // ---------------------------------------------------------------- post office

    private void postOffice() {
        Block cream = paint(DyeColor.WHITE), teal = paint(DyeColor.CYAN), red = paint(DyeColor.RED);
        for (int x = -17; x <= -2; x++) {
            for (int z = -8; z <= 8; z++) {
                boolean wall = x == -17 || x == -2 || Math.abs(z) == 8;
                set(x, FLOOR, z, Math.floorMod(x + z, 2) == 0 ? Merrydeep.SHELL_CREAM : Merrydeep.SHELL_TEAL);
                for (int v = 0; v < 9; v++) set(x, FLOOR + 1 + v, z, !wall ? WATER : v == 0 || v == 8 ? red : v == 4 ? teal : cream);
                set(x, FLOOR + 10, z, red);
                if (x > -17 && x < -2 && Math.abs(z) < 7) set(x, FLOOR + 11, z, cream);
            }
        }
        // round doorway onto the street, and round windows
        for (int z = -3; z <= 3; z++) {
            for (int v = 0; v <= 5; v++) {
                double r = Math.hypot(z, v - 2);
                if (r <= 3.3) set(-2, FLOOR + 1 + v, z, r <= 2.4 ? WATER : red);
            }
        }
        for (int side = -1; side <= 1; side += 2) {
            for (int c : new int[] {-13, -6}) {
                for (int dx = -1; dx <= 1; dx++) fill(c + dx, FLOOR + 3, side * 8, c + dx, FLOOR + 5, side * 8, Blocks.GLASS);
            }
        }
        for (int x : new int[] {-14, -9, -5}) {
            for (int z : new int[] {-4, 4}) set(x, FLOOR + 9, z, Blocks.SEA_LANTERN);
        }
        // counter, with a gap at one end
        fill(-14, FLOOR + 1, -5, -14, FLOOR + 1, 7, teal);
        fill(-14, FLOOR + 2, -5, -14, FLOOR + 2, 7, Merrydeep.PLYWOOD);
        set(-14, FLOOR + 3, 3, Merrydeep.PUDDING);
        // sorting shelves on the back wall: pigeonholes, a few with something in them
        for (int z = -7; z <= 7; z++) {
            for (int v = 0; v < 6; v++) {
                boolean board = z % 2 != 0 || v % 2 == 0;
                Block parcel = Math.floorMod(z * 7 + v * 5, 4) == 0 ? felt(DyeColor.PINK) : Math.floorMod(z * 7 + v * 5, 4) == 1 ? felt(DyeColor.YELLOW) : WATER;
                set(-16, FLOOR + 1 + v, z, board ? Merrydeep.PLYWOOD : parcel);
            }
        }
        // the screen over the door, which is what you wake up looking at
        fill(-3, FLOOR + 6, -5, -3, FLOOR + 9, 5, paint(DyeColor.BLACK));
        text(-3.05, FLOOR + 7.9, 0.5, 90, 1.7f, "Episode 0:", "yellow");
        text(-3.05, FLOOR + 6.9, 0.5, 90, 1.7f, "The New Mail Carrier", "white");
        text(-0.95, FLOOR + 7.0, 0.5, -90, 4f, "POST OFFICE", "red");
        // a letter box by the door
        fill(0, FLOOR + 1, 5, 0, FLOOR + 2, 5, red);
        set(0, FLOOR + 3, 5, paint(DyeColor.YELLOW));
    }

    /** Glowing lettering, as a text display facing the given way. */
    void text(double x, double y, double z, int yaw, float size, String text, String color) {
        if (!fresh) return;
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(level).withSuppressedOutput(),
                "summon minecraft:text_display " + x + " " + y + " " + z + " {Rotation:[" + yaw + "f,0f],background:0,brightness:{sky:15,block:15},"
                        + "line_width:1000,view_range:3f,text:{text:\"" + text + "\",color:\"" + color + "\",bold:true},transformation:{translation:[0f,0f,0f],"
                        + "left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],scale:[" + size + "f," + size + "f," + size + "f]}}");
    }

    // ---------------------------------------------------------------- houses

    private void kettle(House h) {
        house(h, (u, v, w) -> {
            double body = Math.pow(u / 6.4, 2) + Math.pow((v - 4) / 5.2, 2) + Math.pow(w / 5.6, 2);
            if (body <= 1) return v == 5 ? paint(DyeColor.WHITE) : paint(DyeColor.LIGHT_BLUE);
            if (Math.hypot(u, w) < 2.6 && v == 9) return paint(DyeColor.WHITE);                       // lid
            if (Math.hypot(u, w) < 1.2 && v <= 11 && v > 9) return paint(DyeColor.RED);              // knob
            double along = (u - 5) + (v - 3);                                                          // spout
            if (u >= 5 && Math.abs((v - 3) - (u - 5)) <= 1 && along <= 9 && Math.abs(w) <= 1) return along >= 8 ? paint(DyeColor.YELLOW) : paint(DyeColor.LIGHT_BLUE);
            double arc = Math.hypot(u, v - 8);                                                         // handle
            return v >= 8 && arc > 5.4 && arc < 6.6 && w == 0 ? paint(DyeColor.BROWN) : null;
        });
        door(h, DyeColor.WHITE, DyeColor.RED);
    }

    private void rollerSkate(House h) {
        house(h, (u, v, w) -> {
            if (Math.abs(w) > 4) return null;
            for (int c = -5; c <= 5; c += 10) {                                                        // wheels
                if (Math.hypot(u - c, v - 1.5) < 2.2 && Math.abs(w) >= 3) return Math.hypot(u - c, v - 1.5) < 1 ? paint(DyeColor.WHITE) : paint(DyeColor.ORANGE);
            }
            if (Math.abs(w) > 3) return null;
            if (v == 3 && u >= -8 && u <= 7) return paint(DyeColor.GRAY);                              // plate
            if (v < 3) return u == -8 && v == 2 && Math.abs(w) < 2 ? paint(DyeColor.RED) : null;
            boolean toe = Math.pow((u + 1) / 7.5, 2) + Math.pow((v - 4) / 4.4, 2) <= 1 && u <= 1;
            boolean ankle = u >= 0 && u <= 7 && v <= 13;
            if (!toe && !ankle) return null;
            if (v >= 12) return felt(DyeColor.YELLOW);                                                 // cuff
            if (u <= 1 && u >= -1 && v >= 6 && v % 2 == 0) return felt(DyeColor.WHITE);                // laces
            return u == 7 || v == 4 ? paint(DyeColor.WHITE) : paint(DyeColor.MAGENTA);
        });
        door(h, DyeColor.WHITE, DyeColor.YELLOW);
    }

    private void alarmClock(House h) {
        house(h, (u, v, w) -> {
            double r = Math.hypot(u, v - 7);
            if (Math.abs(w) <= 3 && r <= 6.5) {
                if (r > 5.4 || w < 3) return paint(DyeColor.LIME);
                boolean tick = r > 4.2 && (u == 0 || v == 7);
                boolean hands = u == 0 && v >= 7 && v <= 11 || v - 7 == u && u >= 0 && u <= 2;
                return tick || hands ? paint(DyeColor.BLACK) : paint(DyeColor.WHITE);
            }
            if (Math.abs(w) <= 2 && v >= 13 && Math.hypot(Math.abs(u) - 4, v - 13) < 2.6) return Blocks.GOLD_BLOCK;  // bells
            if (w == 0 && u == 0 && v >= 13 && v <= 16) return v == 16 ? paint(DyeColor.RED) : paint(DyeColor.GRAY); // hammer
            return Math.abs(w) <= 1 && v <= 2 && Math.abs(Math.abs(u) - 6 + v / 2) < 1 ? paint(DyeColor.GRAY) : null;
        });
        door(h, DyeColor.GREEN, DyeColor.ORANGE);
    }

    private void lampshade(House h) {
        house(h, (u, v, w) -> {
            double r = Math.hypot(u, w);
            if (v < 5) return r <= 4.2 ? paint(DyeColor.WHITE) : null;                                 // base
            double shade = 6.9 - (v - 5) * 0.42;
            if (v <= 14 && r <= shade) {
                if (v == 5) return r > shade - 1.2 ? felt(DyeColor.YELLOW) : Blocks.SEA_LANTERN;       // fringe, and the light
                int stripe = Math.floorMod((int) Math.round(Math.atan2(w, u) / (Math.PI / 8)), 2);
                return stripe == 0 ? felt(DyeColor.PINK) : felt(DyeColor.WHITE);
            }
            return v > 14 && v <= 16 && r < 1.2 ? Blocks.GOLD_BLOCK : null;
        });
        door(h, DyeColor.PINK, DyeColor.PURPLE);
    }

    private void puddingMolds(House h) {
        DyeColor[] tiers = {DyeColor.ORANGE, DyeColor.PINK, DyeColor.YELLOW};
        house(h, (u, v, w) -> {
            int tier = v / 5;
            double r = Math.hypot(u, w);
            if (tier < 3) {
                double wide = 6.8 - tier * 1.7 - (v % 5) * 0.25 + 0.45 * Math.cos(8 * Math.atan2(w, u));
                return r > wide ? null : v % 5 == 4 ? paint(DyeColor.WHITE) : paint(tiers[tier]);
            }
            return Math.sqrt(r * r + Math.pow(v - 16, 2)) < 1.8 ? paint(DyeColor.RED) : null;          // cherry
        });
        door(h, DyeColor.WHITE, DyeColor.LIGHT_BLUE);
    }

    private void thimble(House h) {
        house(h, (u, v, w) -> {
            double r = Math.hypot(u, w);
            double wide = v <= 10 ? 6.2 - v * 0.16 : Math.sqrt(Math.max(0, 21 - Math.pow((v - 10) * 1.15, 2)));
            if (r > wide || v > 13) return null;
            if (v == 0 || v == 6) return Blocks.GOLD_BLOCK;
            boolean dimple = v > 6 && Math.floorMod(v, 2) == 0 && Math.floorMod((int) Math.round(Math.atan2(w, u) * 6) + v / 2, 2) == 0;
            return dimple ? paint(DyeColor.CYAN) : paint(DyeColor.LIGHT_GRAY);
        });
        door(h, DyeColor.YELLOW, DyeColor.BLUE);
    }

    // ---------------------------------------------------------------- Nan's cart and the neighbors

    private void cart() {
        int y = FLOOR + 1;
        fill(28, y, 7, 33, y, 8, paint(DyeColor.PINK));
        fill(28, y + 1, 7, 33, y + 1, 8, Merrydeep.PLYWOOD);
        for (int x : new int[] {28, 33}) {
            set(x, y, 6, paint(DyeColor.ORANGE));                                                      // wheels
            fill(x, y + 2, 8, x, y + 4, 8, Merrydeep.ROPE);                                            // awning posts
        }
        for (int x = 27; x <= 34; x++) fill(x, y + 5, 6, x, y + 5, 9, felt(x % 2 == 0 ? DyeColor.PINK : DyeColor.WHITE));
        for (int x : new int[] {29, 30, 32}) set(x, y + 2, 7, Merrydeep.PUDDING);
    }

    private void people() {
        NanEntity nan = Merrydeep.NAN.create(level, EntitySpawnReason.EVENT);
        nan.setCustomName(Component.literal("Nan Dollop"));
        place(nan, 30.5, FLOOR + 1, 4.5, 180);
        double[][] spots = {{7.5, -4.5}, {20.5, 4.5}, {28.5, -4.5}, {39.5, -4.5}, {53.5, 4.5}, {59.5, -4.5}, {68.5, 4.5}, {81.5, -4.5}};
        for (int i = 0; i < spots.length; i++) {
            AudienceEntity a = Merrydeep.AUDIENCE.create(level, EntitySpawnReason.EVENT);
            a.setVariant(i % AudienceEntity.VARIANTS);
            place(a, spots[i][0], FLOOR + 1, spots[i][1], spots[i][1] > 0 ? 180 : 0);
        }
    }

    void place(Mob mob, double x, double y, double z, float yaw) {
        mob.snapTo(x, y, z, yaw, 0f);
        mob.setYHeadRot(yaw);
        mob.setYBodyRot(yaw);
        mob.setPermanentlyInvulnerable(true);
        mob.setPersistenceRequired();
        level.addFreshEntity(mob);
    }
}
