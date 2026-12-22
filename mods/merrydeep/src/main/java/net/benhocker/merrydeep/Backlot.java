package net.benhocker.merrydeep;

import net.benhocker.merrydeep.entity.PuppetEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;

import static net.benhocker.merrydeep.Town.FLOOR;
import static net.benhocker.merrydeep.Town.WATER;
import static net.benhocker.merrydeep.Town.felt;
import static net.benhocker.merrydeep.Town.paint;

/** Coco's salon in a hatbox, Mr. Thimble's shop in a clock case, Gale's weather stage, and the rigging up to the sun. */
final class Backlot {
    private static final int SALON_X = 36, SALON_Z = -13, SHOP_X = 51;
    /** The three chairs under the dryers. */
    static final Vec3[] CHAIRS = {new Vec3(33.5, FLOOR + 2, -14.5), new Vec3(36.5, FLOOR + 2, -16.5), new Vec3(39.5, FLOOR + 2, -14.5)};
    /** Where each wig has got to. It sits on a post, so this is the block above that. */
    static final BlockPos[] WIGS = {new BlockPos(4, FLOOR + 2, 7), new BlockPos(61, FLOOR + 2, -8), new BlockPos(86, FLOOR + 2, -9)};
    /** Smudges on the sun, on spots that are part of it whether or not it has slipped. */
    static final BlockPos[] SMUDGES = {smudge(18, -1), smudge(19, 5), smudge(21, -2), smudge(23, 2), smudge(22, 6)};
    static final int CATWALK = FLOOR + 19;

    private final Town town;

    Backlot(Town town) {
        this.town = town;
    }

    private static BlockPos smudge(int up, int z) {
        return new BlockPos(Town.SUN_X - 1, FLOOR + up, z);
    }

    void blocks() {
        salon();
        shop();
        stage();
        rigging();
        for (BlockPos p : WIGS) {
            town.fill(p.getX() - 1, FLOOR + 1, p.getZ() - 1, p.getX() + 1, FLOOR + 6, p.getZ() + 1, WATER);
            town.set(p.getX(), FLOOR + 1, p.getZ(), paint(DyeColor.WHITE));
        }
    }

    /** A round striped hatbox with a bow on the lid, open at the front. */
    private void salon() {
        town.fill(30, FLOOR + 1, -20, 42, FLOOR + 13, -6, WATER);
        for (int u = -7; u <= 7; u++) {
            for (int w = -7; w <= 7; w++) {
                double r = Math.hypot(u, w);
                int x = SALON_X + u, z = SALON_Z + w;
                if (r <= 6.4) town.set(x, FLOOR, z, Math.floorMod(u + w, 2) == 0 ? Merrydeep.SHELL_CREAM : Merrydeep.SHELL_TEAL);
                for (int v = 0; v <= 6; v++) {
                    boolean arch = w > 0 && Math.abs(u) <= (v < 4 ? 3 : 2) && v <= 4;
                    int stripe = Math.floorMod((int) Math.round(Math.atan2(w, u) / (Math.PI / 10)), 2);
                    if (r > 5.3 && r <= 6.4 && !arch) town.set(x, FLOOR + 1 + v, z, felt(stripe == 0 ? DyeColor.MAGENTA : DyeColor.WHITE));
                }
                if (r <= 6.9) {
                    boolean light = Math.abs(u) == 3 && Math.abs(w) == 2;
                    town.set(x, FLOOR + 8, z, light ? Blocks.SEA_LANTERN : paint(DyeColor.PURPLE));
                    town.set(x, FLOOR + 9, z, r > 5.9 ? paint(DyeColor.PURPLE) : felt(DyeColor.PINK));
                }
                int loop = Math.abs(u);                                                                // the bow
                for (int v = 0; v <= 3; v++) {
                    if (Math.abs(w) <= 1 && loop >= 1 && loop <= 4 && Math.abs(v - 1.5) <= loop * 0.45) town.set(x, FLOOR + 10 + v, z, felt(DyeColor.YELLOW));
                    if (u == 0 && Math.abs(w) <= 1 && (v == 1 || v == 2)) town.set(x, FLOOR + 10 + v, z, paint(DyeColor.ORANGE));
                }
            }
        }
        for (Vec3 chair : CHAIRS) {
            int x = (int) Math.floor(chair.x), z = (int) Math.floor(chair.z);
            town.set(x, FLOOR + 1, z, felt(DyeColor.PURPLE));
            for (int d = -1; d <= 1; d++) {                                                            // the hood
                town.set(x + d, FLOOR + 5, z, paint(DyeColor.CYAN));
                town.set(x, FLOOR + 5, z + d, paint(DyeColor.CYAN));
            }
            town.set(x, FLOOR + 6, z, paint(DyeColor.CYAN));
            town.set(x, FLOOR + 7, z, paint(DyeColor.WHITE));
        }
        town.text(36.5, FLOOR + 6.05, -5.9, 0, 2.6f, "COCO'S", "light_purple");
    }

    /** A tall clock in a case, with the workbench in front so he can see over it. */
    private void shop() {
        town.fill(49, FLOOR + 1, 5, 53, FLOOR + 15, 11, WATER);
        for (int u = -3; u <= 3; u++) {
            for (int v = 0; v <= 13; v++) {
                for (int z = 7; z <= 10; z++) {
                    boolean front = z == 7;
                    Block block = null;
                    if (v <= 10 && Math.abs(u) <= 2) {
                        block = paint(DyeColor.GREEN);
                        if (Math.abs(u) == 2 || v == 0 || v == 5 || v == 10) block = paint(DyeColor.BROWN);
                        if (front && Math.abs(u) <= 1 && v >= 6 && v <= 9) block = u == 0 && v >= 7 && v <= 8 || u == 1 && v == 7 ? paint(DyeColor.BLACK) : paint(DyeColor.WHITE);
                        if (front && Math.abs(u) <= 1 && v >= 1 && v <= 4) block = u == 0 ? (v == 1 ? Blocks.GOLD_BLOCK : Merrydeep.ROPE) : paint(DyeColor.BLACK);
                    } else if (v > 10 && Math.abs(u) <= 13 - v) {
                        block = paint(DyeColor.RED);
                    }
                    if (block != null) town.set(SHOP_X + u, FLOOR + 1 + v, z, block);
                }
            }
        }
        town.set(SHOP_X, FLOOR + 1, 5, paint(DyeColor.GREEN));
        town.text(SHOP_X + 0.5, FLOOR + 12.1, 6.9, 180, 2f, "MENDED", "yellow");
        town.text(SHOP_X + 0.5, FLOOR + 11.2, 6.9, 180, 2f, "(HARD)", "yellow");
    }

    /** A little stage with curtains and a map with nothing on it but suns. */
    private void stage() {
        town.fill(70, FLOOR + 1, 5, 78, FLOOR + 11, 6, WATER);     // coral grows in front of it otherwise
        town.fill(70, FLOOR + 1, 7, 79, FLOOR + 11, 15, WATER);
        for (int x = 70; x <= 79; x++) {
            for (int z = 8; z <= 15; z++) town.set(x, FLOOR, z, paint(DyeColor.BROWN));
            for (int v = 0; v <= 7; v++) {
                boolean edge = v == 0 || v == 7;
                double sun = Math.min(Math.hypot(x - 72.5, v - 5), Math.min(Math.hypot(x - 76.5, v - 4.5), Math.hypot(x - 74, v - 2)));
                town.set(x, FLOOR + 1 + v, 15, edge ? paint(DyeColor.WHITE) : sun < 0.8 ? paint(DyeColor.ORANGE) : sun < 1.5 ? paint(DyeColor.YELLOW) : paint(DyeColor.LIGHT_BLUE));
            }
            fill(x, 8, 8, 8, 9, paint(DyeColor.BLUE));
        }
        for (int x : new int[] {70, 79}) {
            for (int z = 8; z <= 14; z++) fill(x, 1, z, 7, z, felt(z % 2 == 0 ? DyeColor.RED : DyeColor.ORANGE));
        }
        for (int x : new int[] {72, 77}) town.set(x, FLOOR + 8, 10, Blocks.SEA_LANTERN);
        town.text(75, FLOOR + 8.3, 7.9, 180, 2.4f, "WEATHER", "yellow");
    }

    private void fill(int x, int v0, int z0, int v1, int z1, Block block) {
        town.fill(x, FLOOR + v0, z0, x, FLOOR + v1, z1, block);
    }

    /** Two masts, a ladder up one of them, and a walkway across in front of the sun, hung from the beam. */
    private void rigging() {
        Block wood = paint(DyeColor.BROWN);
        for (int x = 80; x <= 81; x++) {
            town.fill(x, FLOOR + 1, 8, x, CATWALK + 3, 13, WATER);
            for (int v = 1; v <= 20; v++) {
                town.set(x, FLOOR + v, 13, v % 6 == 2 ? Blocks.SEA_LANTERN : wood);
                town.level.setBlock(new BlockPos(x, FLOOR + v, 12), Blocks.LADDER.defaultBlockState()
                        .setValue(LadderBlock.FACING, Direction.NORTH).setValue(LadderBlock.WATERLOGGED, true), Town.FLAGS);
            }
            town.fill(x, FLOOR + 1, -8, x, CATWALK, -8, wood);
            town.fill(x, CATWALK, -8, x, CATWALK, 11, wood);
        }
        for (int z : new int[] {-7, 2, 10}) {
            town.fill(80, CATWALK + 1, z, 80, Town.BEAM_Y - 1, z, Merrydeep.ROPE);
            town.fill(80, Town.BEAM_Y, z, 82, Town.BEAM_Y, z, wood);
        }
    }

    void people() {
        add(Merrydeep.COCO, 0, 38.2, FLOOR + 1, -7.6, 0);
        add(Merrydeep.THIMBLE, 0, SHOP_X + 0.5, FLOOR + 2, 5.5, 180);
        add(Merrydeep.GALE, 0, 74.5, FLOOR + 1, 9.5, 180);
        for (int i = 0; i < CHAIRS.length; i++) add(Merrydeep.CUSTOMER, i, CHAIRS[i].x, CHAIRS[i].y, CHAIRS[i].z, 0);
    }

    private void add(EntityType<PuppetEntity> type, int variant, double x, double y, double z, float yaw) {
        PuppetEntity puppet = type.create(town.level, EntitySpawnReason.EVENT);
        puppet.setVariant(variant);
        for (Mission m : Mission.values()) if (type == Missions.giver(m)) puppet.setCustomName(Component.literal(m.giver));
        town.place(puppet, x, y, z, yaw);
    }
}
