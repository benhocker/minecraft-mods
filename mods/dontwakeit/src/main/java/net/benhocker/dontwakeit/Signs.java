package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;

import net.benhocker.dontwakeit.block.WallMarkBlock;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Small things at the player's base that weren't there before: coal dust footprints, a tally scratched on a wall, a cold
 * lamp, knocking. Each is a little nearer than the last. They only ever go in empty air, never where the player can see
 * them arrive, and never touch anything the player built.
 */
public final class Signs {
    static final int FIRST = 3600;
    /** Ticks of play between signs, at level 0. */
    private static final int MIN = 4800, MAX = 9600;
    private static final int MOST_MARKS = 30;
    /** How far from home each one is. After the last they stay that close. */
    private static final int[] REACH = {24, 20, 15, 12, 9, 7, 4, 2};
    public static final List<String> KINDS = List.of("prints", "tally", "strikes", "lamp", "hand", "knock", "figure");

    /** At the quicker pace: what may come next, wherever you are. The last five jump out at you. */
    private static final List<String> OUT = List.of("prints", "tally", "strikes", "lamp", "hand", "knock", "figure", "runs", "behind", "crowd");
    private static final List<String> DEEP = List.of("strikes", "figure", "runs", "behind", "hands", "crowd");
    private static final List<String> SCARES = List.of("runs", "behind", "hands", "crowd");
    private static String last = "";

    private Signs() {}

    /**
     * The quicker pace: something you'd notice every two to four minutes, round you and not only round your bed. The first two
     * are only signs. Deep underground, one in four is him.
     */
    private static void soon(ServerPlayer player, HauntState state) {
        ServerLevel level = player.level();
        state.signIn = Math.min(state.signIn, state.signs == 0 ? Pace.ACTION.firstSign : Pace.ACTION.sign);
        if (--state.signIn > 0) return;
        if (Others.chasing(player) || Others.taken(player) || !Hunt.all(level).isEmpty() || Lull.cult(level) && Lull.near(player, 48)) {
            state.signIn = 1200;      // there's enough going on
            return;
        }
        if (!Haunt.ready(player)) {
            state.signIn = 100;
            return;
        }
        boolean deep = Spots.deep(level, player);
        String what = null;
        if (deep && state.signs >= 2 && Hunt.may(player, state) && player.getRandom().nextInt(4) == 0) {
            Hunt.begin(player);
            what = "hunt";
        } else {
            List<String> kinds = new ArrayList<>(deep ? DEEP : OUT);
            kinds.remove(last);
            if (state.signs < 2) kinds.removeAll(SCARES);
            while (what == null && !kinds.isEmpty()) {
                String kind = kinds.remove(player.getRandom().nextInt(kinds.size()));
                if (SCARES.contains(kind) ? Scares.play(player, kind) : leave(player, state, kind)) what = kind;
            }
            if (what != null) Haunt.happened(what);
        }
        if (what != null) {
            last = what;
            state.signs++;
        }
        state.signIn = what == null ? 40 : Haunt.between(player, 2400, Pace.ACTION.sign);
        state.save(level.getServer());
    }

    static void tick(ServerPlayer player, HauntState state) {
        if (!Haunt.active(player.level().getServer()) || !Haunt.inOverworld(player)) return;
        if (Pace.action()) {
            soon(player, state);
            return;
        }
        if (--state.signIn > 0) return;
        if (!Haunt.ready(player) || Spots.deep(player.level(), player) || !leave(player, state, pick(player, state.signs))) {
            state.signIn = 200;
            return;
        }
        Haunt.happened("sign");
        state.signs++;
        state.signIn = Haunt.between(player, MIN, MAX) * (8 - state.level()) / 8;
        state.save(player.level().getServer());
    }

    private static String pick(ServerPlayer player, int count) {
        return switch (count) {
            case 0, 1 -> "prints";
            case 2 -> "tally";
            case 3 -> "strikes";
            case 4 -> "lamp";
            case 5 -> "hand";
            case 6 -> "knock";
            default -> KINDS.get(player.getRandom().nextInt(KINDS.size()));
        };
    }

    /** Leaves one. False if there's no good place just now. */
    static boolean leave(ServerPlayer player, HauntState state, String kind) {
        ServerLevel level = player.level();
        boolean action = Pace.action();
        BlockPos home = action ? player.blockPosition() : Spots.home(player);
        int reach = Math.max(REACH[Math.min(state.signs, REACH.length - 1)], action ? 7 : 0);
        switch (kind) {
            case "strikes" -> {
                Vec3 at = Vec3.atCenterOf(home).add(level.getRandom().nextInt(9) - 4, -reach, level.getRandom().nextInt(9) - 4);
                for (int i = 0; i < 3; i++) Haunt.later(level.getServer(), 1 + i * 24, () -> Haunt.hear(player, Things.PICK, at, 1.6f, 0.8f));
                return true;
            }
            case "knock" -> {
                Vec3 at = Vec3.atCenterOf(home).add(level.getRandom().nextBoolean() ? reach : -reach, 1, level.getRandom().nextInt(5) - 2);
                for (int i = 0; i < 3; i++) Haunt.later(level.getServer(), 1 + i * 9, () -> Haunt.hear(player, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, at, 0.5f, 0.6f));
                return true;
            }
            case "figure" -> {
                MinerEntity miner = Hunt.spawn(player, MinerEntity.Mode.WATCH, 18, 30, 60, false);
                if (miner != null && action) Haunt.hear(player, Things.PICK, miner.position(), 2f, 0.8f);
                return miner != null;
            }
            case "prints" -> {
                return prints(level, player, state, home, reach) && heard(player, state, Things.STEP);
            }
            default -> {
                return mark(level, player, state, home, reach, kind) && heard(player, state, kind.equals("hand") ? Things.SLAP : Things.STEP);
            }
        }
    }

    /** At the quicker pace you hear them being left, so you look. Always true. */
    private static boolean heard(ServerPlayer player, HauntState state, SoundEvent sound) {
        if (Pace.action()) for (int i = 0; i < 3; i++) {
            Vec3 at = Vec3.atCenterOf(state.marks.getLast());
            Haunt.later(player.level().getServer(), 1 + i * 9, () -> Haunt.hear(player, sound, at, 1.4f, 0.8f));
        }
        return true;
    }

    /** A few bootprints, one after another, heading for home. */
    private static boolean prints(ServerLevel level, ServerPlayer player, HauntState state, BlockPos home, int reach) {
        for (int attempt = 0; attempt < 24; attempt++) {
            double angle = level.getRandom().nextDouble() * Math.PI * 2;
            Vec3 way = new Vec3(-Math.cos(angle), 0, -Math.sin(angle));
            Direction facing = Direction.getApproximateNearest(way);
            List<BlockPos> steps = new ArrayList<>();
            for (int i = 0; i < 4 && reach - i * 1.5 > 0; i++) {
                Vec3 at = Vec3.atCenterOf(home).subtract(way.scale(reach - i * 1.5));
                BlockPos pos = Spots.floorNear(level, (int) Math.floor(at.x), home.getY(), (int) Math.floor(at.z), 6);
                if (pos != null && free(level, player, pos)) steps.add(pos);
            }
            if (steps.size() < Math.min(3, reach)) continue;
            for (BlockPos pos : steps) put(level, state, pos, Things.PRINTS.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, facing));
            return true;
        }
        return false;
    }

    private static boolean mark(ServerLevel level, ServerPlayer player, HauntState state, BlockPos home, int reach, String kind) {
        for (int attempt = 0; attempt < 60; attempt++) {
            BlockPos near = home.offset(level.getRandom().nextInt(reach * 2 + 1) - reach, 0, level.getRandom().nextInt(reach * 2 + 1) - reach);
            BlockPos floor = Spots.floorNear(level, near.getX(), near.getY(), near.getZ(), 5);
            if (floor == null) continue;
            if (kind.equals("lamp")) {
                if (!free(level, player, floor)) continue;
                put(level, state, floor, Things.COLD_LAMP.defaultBlockState());
                return true;
            }
            BlockPos at = floor.above();
            Direction facing = Spots.wallBehind(level, at);
            if (facing == null || !level.getBlockState(at).isAir() || Spots.seen(player, Vec3.atCenterOf(at))) continue;
            put(level, state, at, (kind.equals("hand") ? Things.HAND : Things.TALLY).defaultBlockState().setValue(WallMarkBlock.FACING, facing));
            return true;
        }
        return false;
    }

    private static boolean free(ServerLevel level, ServerPlayer player, BlockPos pos) {
        return level.getBlockState(pos).isAir() && level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP)
                && !Spots.seen(player, Vec3.atCenterOf(pos));
    }

    private static void put(ServerLevel level, HauntState state, BlockPos pos, BlockState what) {
        level.setBlockAndUpdate(pos, what);
        state.marks.add(pos.immutable());
        if (state.marks.size() > MOST_MARKS) wipe(level, state.marks.removeFirst());
    }

    private static void wipe(ServerLevel level, BlockPos pos) {
        BlockState there = level.getBlockState(pos);
        if (there.is(Things.PRINTS) || there.is(Things.TALLY) || there.is(Things.HAND) || there.is(Things.COLD_LAMP)) level.removeBlock(pos, false);
    }

    static void removeAll(MinecraftServer server, HauntState state) {
        state.marks.forEach(pos -> wipe(server.overworld(), pos));
        state.marks.clear();
    }
}
