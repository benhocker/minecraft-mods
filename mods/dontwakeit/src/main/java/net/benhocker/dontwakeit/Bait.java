package net.benhocker.dontwakeit;

import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Prediction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Things of the miner's that turn up where you'll find them: a lamp still burning in a cave, a parcel at your door. The first
 * one you take wakes the haunting. After that they're worth having, so they go on turning up, less often. There's only
 * ever one lying about, and leaving it alone is free.
 */
public final class Bait {
    /** Ticks of play before the first, between tries while there's nowhere good, and between them. */
    static final int FIRST = 6000, RETRY = 600, AGAIN = 12000, AWAKE_AGAIN = 30000;

    private Bait() {}

    static void tick(ServerPlayer player, HauntState state) {
        ServerLevel level = player.level();
        state.baitIn = Math.min(state.baitIn, state.awake ? Pace.get().baitAwake : Pace.get().bait);
        if (!Haunt.inOverworld(player) || --state.baitIn > 0) return;
        if (state.bait != null) {
            if (level.isLoaded(state.bait) && isBait(level.getBlockState(state.bait)) && state.bait.closerThan(player.blockPosition(), 40)) {
                state.baitIn = RETRY;       // still here, still waiting
                return;
            }
            remove(level.getServer(), state);
        }
        state.baitIn = place(player, state) ? state.awake ? AWAKE_AGAIN : AGAIN : RETRY;
    }

    /** Puts something where this player will come across it. False if there's nowhere good. */
    static boolean place(ServerPlayer player, HauntState state) {
        ServerLevel level = player.level();
        BlockPos at;
        BlockState what;
        if (Spots.deep(level, player)) {
            at = Spots.stand(level, player, 8, 18, 180, false);
            what = Things.OLD_LAMP.defaultBlockState();
        } else {
            at = doorstep(level, player);
            if (at == null && Pace.action()) at = Spots.stand(level, player, 6, 14, 180, false);      // no house yet: by the way, then
            what = Things.PARCEL.defaultBlockState();
        }
        if (at == null || !level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)
                || Spots.seen(player, Vec3.atCenterOf(at))) return false;
        level.setBlockAndUpdate(at, what);
        state.bait = at;
        Haunt.happened("bait");
        if (Pace.action()) Haunt.hear(player, Things.STEP, Vec3.atCenterOf(at), 1f, 0.8f);
        state.save(level.getServer());
        return true;
    }

    /** The outside of the nearest wooden door, or null. */
    private static BlockPos doorstep(ServerLevel level, ServerPlayer player) {
        BlockPos home = Spots.home(player);
        for (BlockPos pos : BlockPos.withinBoxByManhattanDistance(home, 14, 6, 14)) {
            BlockState state = level.getBlockState(pos);
            if (!state.is(BlockTags.WOODEN_DOORS) || !state.getValue(DoorBlock.HALF).getSerializedName().equals("lower")) continue;
            Direction facing = state.getValue(DoorBlock.FACING);
            BlockPos best = null;
            for (Direction way : new Direction[] {facing, facing.getOpposite()}) {
                // Beside the way through, so opening the door doesn't knock into it.
                for (BlockPos step : new BlockPos[] {pos.relative(way).relative(way.getClockWise()), pos.relative(way)}) {
                    if (!Spots.canStand(level, step) || !level.getBlockState(step).isAir()) continue;
                    // Out under the sky if it can be, or else whichever side is further from the bed.
                    if (level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, step.getX(), step.getZ()) <= step.getY()) return step;
                    if (best == null || step.distSqr(home) > best.distSqr(home)) best = step;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static boolean isBait(BlockState state) {
        return state.is(Things.OLD_LAMP) || state.is(Things.PARCEL);
    }

    /** A player has picked it up, by hand or by breaking it. */
    public static void take(ServerPlayer player, BlockPos pos, BlockState what) {
        ServerLevel level = player.level();
        MinecraftServer server = level.getServer();
        HauntState state = HauntState.get(server);
        level.removeBlock(pos, false);
        player.getInventory().placeItemBackInInventory(what.is(Things.OLD_LAMP) ? new ItemStack(Things.OLD_LAMP_ITEM) : KeepsakeItem.random(level.getRandom()),
                Prediction.SERVER_ONLY);
        if (pos.equals(state.bait)) state.bait = null;
        if (state.awake) Haunt.stir(server, 10);
        else Haunt.rouse(player);
        state.save(server);
    }

    static void remove(MinecraftServer server, HauntState state) {
        if (state.bait != null && isBait(server.overworld().getBlockState(state.bait))) server.overworld().removeBlock(state.bait, false);
        state.bait = null;
    }
}
