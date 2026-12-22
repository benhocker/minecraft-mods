package net.benhocker.merrydeep;

import static net.benhocker.merrydeep.Town.FLOOR;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * The Big Applause: a theater inside a clam, behind the plywood wall. You come in through its mouth in
 * the west, past a lip lined with seats, to a round stage; more seats go all the way round it, and the
 * pearl that powers the show is at the back, in the east.
 */
final class Clam {
    /** The middle of the stage. */
    static final int X = 128;
    static final Vec3 STAGE = new Vec3(X + 0.5, FLOOR + 1, 0.5);
    private static final int LONG = 25, WIDE = 22, HIGH = 18, LIP = 11;
    private static final double INSIDE = 0.8;
    /** Two for the first cue, two for the second. Each is a post with the socket at eye height. */
    static final BlockPos[] SOCKETS = {new BlockPos(X, FLOOR + 2, -10), new BlockPos(X, FLOOR + 2, 10), new BlockPos(X + 7, FLOOR + 2, -8), new BlockPos(X + 7, FLOOR + 2, 8)};
    /** The low corner of each floor drum, two blocks square. */
    static final BlockPos[] DRUMS = {new BlockPos(X - 3, FLOOR, -3), new BlockPos(X + 2, FLOOR, -3), new BlockPos(X + 2, FLOOR, 2), new BlockPos(X - 3, FLOOR, 2)};
    static final BlockPos CABLE = new BlockPos(X + 16, FLOOR + 1, 0);
    /** Just inside the emergency door. */
    static final Vec3 WINGS = new Vec3(X - 16, FLOOR + 1, -2.5);
    private static final int CABLE_HIGH = 4, SIGN_BACK = X + 12, SIGN_FRONT = X - 12;
    /** The bottom of each. The front one is up out of the way, or it's all you'd see on the way in. */
    private static final int BACK_Y = FLOOR + 7, FRONT_Y = FLOOR + 11;

    private Clam() {}

    static boolean inside(Entity e) {
        return e.getX() > X - LONG + 1 && e.getX() < X + LONG && Math.abs(e.getZ()) < WIDE && e.getY() < FLOOR + HIGH;
    }

    /** All of it, as it is when the curtain goes up. */
    static void build(ServerLevel level) {
        for (int cx = 5; cx <= 9; cx++) for (int cz = -2; cz <= 1; cz++) level.getChunk(cx, cz);
        Town t = new Town(level, true);
        for (int x = X - LONG; x <= X + LONG; x++) {
            for (int z = -WIDE; z <= WIDE; z++) {
                double flat = sq((x - X) / (double) LONG) + sq(z / (double) WIDE), r = Math.hypot(x - X, z);
                if (flat > 1) continue;
                t.set(x, FLOOR, z, r < 9.5 ? Math.floorMod(x + z, 2) == 0 ? Merrydeep.SHELL_CREAM : Merrydeep.SHELL_TEAL
                        : r < 10.5 ? Blocks.GOLD_BLOCK : Math.abs(z) <= 2 && x < X ? Town.felt(DyeColor.RED) : Town.felt(DyeColor.MAGENTA));
                for (int v = 0; v <= HIGH; v++) {
                    double d = flat + sq(v / (double) HIGH);
                    if (d > 1) break;
                    t.set(x, FLOOR + 1 + v, z, d < INSIDE || mouth(x, v, z) ? Town.WATER : d < 0.9 ? Town.paint(DyeColor.PINK) : rib(x, z));
                }
                if (seat(x, z, r)) t.set(x, FLOOR + 1, z, Merrydeep.CLAM_SEAT);
            }
        }
        for (int z = -LIP; z <= LIP; z++) {
            if (Math.abs(z) < 3) continue;
            t.set(lip(z) + 1, FLOOR + 1, z, Merrydeep.CLAM_SEAT);         // the lower teeth
            t.set(lip(z) + 2, FLOOR + 1, z, Merrydeep.CLAM_SEAT);
        }
        teeth(level, 0);
        for (BlockPos p : SOCKETS) t.set(p.getX(), FLOOR + 1, p.getZ(), Town.paint(DyeColor.GRAY));
        jammed(level, 0);
        drum(level, -1, false);
        exit(level, false);
        pearl(t);
        for (int x : new int[] {SIGN_BACK, SIGN_FRONT}) {
            int bottom = x == SIGN_BACK ? BACK_Y : FRONT_Y;
            t.fill(x, bottom, -6, x, bottom + 3, 6, Town.paint(DyeColor.BLACK));
            for (int z = -5; z <= 5; z += 10) {
                for (int y = bottom + 4; level.getBlockState(new BlockPos(x, y, z)).is(Town.WATER); y++) t.set(x, y, z, Merrydeep.ROPE);
            }
        }
    }

    private static double sq(double d) {
        return d * d;
    }

    /** Fanning out from the hinge at the back. */
    private static Block rib(int x, int z) {
        double angle = Math.atan2(z, X + LONG + 4 - x);
        return Math.floorMod((int) Math.floor(angle / (Math.PI / 26)), 2) == 0 ? Town.paint(DyeColor.PURPLE) : Town.paint(DyeColor.WHITE);
    }

    private static boolean mouth(int x, int v, int z) {
        return x < X - 14 && Math.abs(z) <= LIP && v <= roof(z);
    }

    /** How high the mouth is, by how far from the middle. */
    private static int roof(int z) {
        return 9 - z * z / 30;
    }

    /** The front edge of the shell. */
    private static int lip(int z) {
        return X - (int) Math.round(LONG * Math.sqrt(1 - sq(z / (double) WIDE)));
    }

    /** Three rows, with nothing in the way in or round the pearl. */
    private static boolean seat(int x, int z, double r) {
        long row = Math.round(r);
        return (row == 12 || row == 14 || row == 16) && !(x < X && Math.abs(z) < 5) && !(x > X + 13 && Math.abs(z) < 4);
    }

    /** Where the Audience sit: every other row, and not in the straight line to the pearl. */
    static List<Vec3> places() {
        List<Vec3> places = new ArrayList<>();
        for (int r = 12; r <= 16; r += 4) {
            for (int a = -130; a <= 130; a += 20) {
                double x = X + r * Math.cos(Math.toRadians(a + r)), z = r * Math.sin(Math.toRadians(a + r));
                if (Math.abs(z) > 2.5) places.add(new Vec3(Math.floor(x) + 0.5, FLOOR + 1.5, Math.floor(z) + 0.5));
            }
        }
        return places;
    }

    /** The upper teeth, further down the more the shell has closed: 0 to 4. */
    static void teeth(ServerLevel level, int down) {
        for (int z = -LIP + 1; z < LIP; z++) {
            int top = roof(z), length = 1 + down + Math.floorMod(z, 2);
            for (int i = 0; i < 7; i++) {
                level.setBlock(new BlockPos(lip(z) + 2, FLOOR + 1 + top - i, z), (i < length ? Town.paint(DyeColor.WHITE) : Town.WATER).defaultBlockState(), Town.FLAGS);
            }
        }
    }

    /** The first so many sockets have the wrong fuse in them. */
    static void jammed(ServerLevel level, int count) {
        for (int i = 0; i < SOCKETS.length; i++) socket(level, i, i < count);
    }

    static void socket(ServerLevel level, int i, boolean jammed) {
        level.setBlock(SOCKETS[i], (jammed ? Merrydeep.FUSE_SOCKET_JAMMED : Merrydeep.FUSE_SOCKET).defaultBlockState(), Town.FLAGS);
        level.setBlock(SOCKETS[i].above(), (jammed ? Town.paint(DyeColor.BLACK) : Merrydeep.RED_LIGHT).defaultBlockState(), Town.FLAGS);
    }

    /** Lights one drum, or none. */
    static void drum(ServerLevel level, int lit, boolean fading) {
        for (int i = 0; i < DRUMS.length; i++) {
            for (BlockPos p : BlockPos.betweenClosed(DRUMS[i], DRUMS[i].offset(1, 0, 1))) {
                level.setBlock(p, (i != lit ? Merrydeep.FLOOR_DRUM : fading ? Merrydeep.FLOOR_DRUM_FADING : Merrydeep.FLOOR_DRUM_LIT).defaultBlockState(), Town.FLAGS);
            }
        }
    }

    /** Which drum a block is part of, or -1. */
    static int drumAt(BlockPos p) {
        for (int i = 0; i < DRUMS.length; i++) {
            BlockPos d = p.subtract(DRUMS[i]);
            if (d.getY() == 0 && d.getX() >= 0 && d.getX() < 2 && d.getZ() >= 0 && d.getZ() < 2) return i;
        }
        return -1;
    }

    /** The emergency door, beside the aisle. It takes an electrician to open it. */
    static void exit(ServerLevel level, boolean open) {
        Town t = new Town(level, false);
        t.fill(X - 19, FLOOR + 1, -6, X - 15, FLOOR + 4, -6, Town.felt(DyeColor.BLACK));
        t.fill(X - 18, FLOOR + 1, -6, X - 16, FLOOR + 3, -6, open ? Town.WATER : Merrydeep.EMERGENCY_DOOR);
        t.set(X - 17, FLOOR + 4, -6, Merrydeep.EXIT_SIGN);
    }

    private static void pearl(Town t) {
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                if (Math.hypot(dx, dz) < 2.6) t.fill(X + 19 + dx, FLOOR + 1, dz, X + 19 + dx, FLOOR + 3, dz, dx == -2 ? Blocks.GOLD_BLOCK : Town.paint(DyeColor.PURPLE));
                for (int dy = -2; dy <= 2; dy++) if (Math.sqrt(dx * dx + dy * dy + dz * dz) < 2.5) t.set(X + 19 + dx, FLOOR + 6 + dy, dz, Merrydeep.PEARL);
            }
        }
        t.fill(CABLE.getX(), CABLE.getY(), 0, CABLE.getX(), CABLE.getY() + CABLE_HIGH - 1, 0, Merrydeep.POWER_CABLE);
        t.fill(CABLE.getX(), FLOOR + 5, 0, CABLE.getX(), FLOOR + 5, 0, Merrydeep.POWER_CABLE);
    }

    /** The power's off: no cable, no pearl. */
    static void unplug(ServerLevel level) {
        Town t = new Town(level, false);
        for (BlockPos p : BlockPos.betweenClosed(CABLE.getX(), FLOOR + 1, -2, X + 21, FLOOR + 8, 2)) {
            if (level.getBlockState(p).is(Merrydeep.PEARL) || level.getBlockState(p).is(Merrydeep.POWER_CABLE)) t.set(p.getX(), p.getY(), p.getZ(), Town.WATER);
        }
    }

    /** What both signs say. */
    static void sign(ServerLevel level, String words, String color) {
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(level).withSuppressedOutput(), "kill @e[type=minecraft:text_display,tag=merrydeep_sign]");
        Town t = new Town(level, true);
        float size = Math.min(9, 54f / words.length());
        double middle = 2 - size * 0.125;
        t.text(SIGN_BACK - 0.05, BACK_Y + middle, 0.5, 90, size, words, color);
        t.text(SIGN_FRONT + 1.05, FRONT_Y + middle, 0.5, -90, size, words, color);
        for (int x : new int[] {SIGN_BACK, SIGN_FRONT + 1}) {
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(level).withSuppressedOutput(),
                    "tag @e[type=minecraft:text_display,x=" + x + ",y=" + (x == SIGN_BACK ? BACK_Y + 1 : FRONT_Y + 1) + ",z=0,distance=..4] add merrydeep_sign");
        }
    }
}
