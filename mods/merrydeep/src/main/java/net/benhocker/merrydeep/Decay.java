package net.benhocker.merrydeep;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import static net.benhocker.merrydeep.Town.FLOOR;

/**
 * The town coming apart, a stage for every fuse out, whichever errand it came from. The colors
 * draining is done by each player's client.
 */
final class Decay {
    private static final String[] NEWS = {
            "Somewhere above, a rope is mended. It's a lovely day in Merrydeep.",
            "Something above the end of the street goes twang.",
            "The paint is coming off the street in strips. It was only ever paint.",
            "One after another, all down the street, the house fronts fall over. Nobody screams. Nobody was in.",
            "The lamps go red. At the far end of the street there's a door that wasn't there before.",
    };

    private Decay() {}

    /** Brings the town in line with the number of fuses out. */
    static void update(ServerLevel level) {
        MinecraftServer server = level.getServer();
        ShowState state = ShowState.get(server);
        int from = state.decay(), to = state.progress().fuses();
        if (from == to) return;
        if (to < Mission.values().length) {
            Finale.cancel(level);
            state = ShowState.get(server);
        }
        if (to < from) {
            command(level, "kill @e[type=minecraft:text_display,tag=merrydeep_decay]");
            Town.restore(level);
            from = 0;
        }
        for (int stage = from + 1; stage <= to; stage++) apply(level, stage);
        state.withDecay(to).save(server);
        Wick.place(level);
        for (ServerPlayer player : level.players()) {
            player.sendSystemMessage(Component.literal(NEWS[to]).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
            level.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.AMBIENT, 1f, 0.5f);
        }
    }

    private static void apply(ServerLevel level, int stage) {
        switch (stage) {
            case 1 -> Town.hangSun(level, true, false);
            case 2 -> peel(level);
            case 3 -> {
                Town.hollowOut(level);
                litter(level);
                peel(level);
            }
            default -> {
                redLights(level);
                stageDoor(level);
            }
        }
    }

    /** Paint comes off in patches, down to the plywood. */
    private static void peel(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(-18, FLOOR + 1, -30, Town.STREET_END, FLOOR + 32, 30)) {
            // Not the sun or the rigging, which are needed as they are.
            if (p.getX() >= 80 && p.getX() < Town.STREET_END) continue;
            int patch = (p.getX() >> 1) * 73428767 ^ (p.getY() >> 1) * 912931 ^ (p.getZ() >> 1) * 42317861;
            if (Math.floorMod(patch ^ patch >>> 13, 7) != 0) continue;
            BlockState state = level.getBlockState(p);
            if (Merrydeep.PAINT.containsValue(state.getBlock())) level.setBlock(p, Merrydeep.PLYWOOD.defaultBlockState(), Town.FLAGS);
        }
    }

    /** What fell off, lying flat in the sand either side of each path. */
    private static void litter(ServerLevel level) {
        for (Town.House h : Town.HOUSES) {
            for (int u = -8; u <= 8; u++) {
                for (int out = 5; out <= 9; out++) {
                    int hash = (u * 31 + out) * 1103515245 + h.x();
                    if (Math.abs(u) < 2 || Math.floorMod(hash >> 8, 5) > 1) continue;
                    BlockPos p = new BlockPos(h.x() + u, FLOOR, h.side() * out);
                    BlockPos from = p.above(4 + Math.floorMod(hash >> 4, 4)).offset(0, 0, h.side() * (13 - out));
                    Block fallen = level.getBlockState(from).getBlock();
                    if (level.getBlockState(p).is(Merrydeep.BUTTER_SAND)) {
                        level.setBlock(p, (Merrydeep.PAINT.containsValue(fallen) || Merrydeep.FELT.containsValue(fallen) ? fallen : Merrydeep.PLYWOOD).defaultBlockState(), Town.FLAGS);
                    }
                }
            }
        }
    }

    private static void redLights(ServerLevel level) {
        for (BlockPos p : BlockPos.betweenClosed(0, FLOOR + 1, -20, Town.STREET_END - 1, FLOOR + 22, 20)) {
            if (level.getBlockState(p).is(Blocks.SEA_LANTERN)) level.setBlock(p, Merrydeep.RED_LIGHT.defaultBlockState(), Town.FLAGS);
        }
    }

    /** In the plywood wall: a door, a socket for each fuse, and a sign. */
    private static void stageDoor(ServerLevel level) {
        Town t = new Town(level, true);
        for (int z = -4; z <= 4; z++) {
            for (int v = 0; v <= 6; v++) {
                boolean door = Math.abs(z) <= 1 && v <= 4, socket = Math.abs(z) == 3 && (v == 1 || v == 3);
                t.set(Town.STREET_END, FLOOR + 1 + v, z, door ? Merrydeep.STAGE_DOOR : socket ? Merrydeep.FUSE_SOCKET : Town.paint(DyeColor.GRAY));
            }
        }
        for (int z : new int[] {-4, 4}) t.set(Town.STREET_END, FLOOR + 7, z, Merrydeep.RED_LIGHT);
        t.text(Town.STREET_END - 0.05, FLOOR + 6.2, 0.5, 90, 2.4f, "STAGE DOOR", "red");
        command(level, "tag @e[type=minecraft:text_display,x=" + Town.STREET_END + ",y=" + (FLOOR + 6) + ",z=0,distance=..4] add merrydeep_decay");
    }

    private static void command(ServerLevel level, String command) {
        MinecraftServer server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(level).withSuppressedOutput(), command);
    }
}
