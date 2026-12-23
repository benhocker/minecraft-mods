package net.benhocker.dontwakeit;

import java.util.function.Function;
import java.util.function.Predicate;

import net.benhocker.dontwakeit.entity.MinerEntity.Mode;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Tallman and The Mimic, if they're here. None of the three needs another: each only leaves a function under a name in the
 * loader's shared list, and looks whether the others have. One chases at a time, and this one goes first.
 */
final class Others {
    private static final String MIMIC_CHASING = "mimic:chasing";
    /** The server tick until which he's on his way: the pick's been heard and he isn't here yet. */
    private static int coming;

    private Others() {}

    static void register() {
        var share = FabricLoader.getInstance().getObjectShare();
        share.put("dontwakeit:chasing", (Predicate<ServerPlayer>) Others::chasing);
        share.put("dontwakeit:lure", (Function<ServerPlayer, BlockPos>) Others::lure);
    }

    static void forget() {
        coming = 0;
    }

    static void coming(MinecraftServer server, int ticks) {
        coming = server.getTickCount() + ticks;
    }

    /** Whether he's after this player, or about to be. */
    static boolean chasing(ServerPlayer player) {
        return hunted(player) || !Monsters.near(player).isEmpty();
    }

    static boolean hunted(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        return HauntState.get(server).enabled && (Nightmare.in(player) || Helpers.fighting(player) || server.getTickCount() < coming
                || Hunt.all(player.level()).stream().anyMatch(m -> m.mode() == Mode.HUNT || m.mode() == Mode.KNEEL));
    }

    /** Whether somebody else is after this player, so he waits his turn. */
    @SuppressWarnings("unchecked")
    static boolean taken(ServerPlayer player) {
        return Helpers.fighting(player) || FabricLoader.getInstance().getObjectShare().get(MIMIC_CHASING) instanceof Predicate<?> chasing && ((Predicate<ServerPlayer>) chasing).test(player);
    }

    /** Where a voice should come from to bring this player to him: the way to the shaft, or down there, the bell that isn't the lift. */
    static BlockPos lure(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        if (!Haunt.active(server) || chasing(player)) return null;
        BlockPos to = null;
        if (Mine.in(player)) {
            int floor = Mine.floor(player.blockPosition());
            if (floor >= 0) to = Mine.middle(floor, Mine.state(server).fakeLift[floor]);
        } else if (Haunt.inOverworld(player) && LullState.get(server).built) {
            to = Lull.middle(server);
        }
        if (to == null) return null;
        Vec3 way = Vec3.atBottomCenterOf(to).subtract(player.position()).multiply(1, 0, 1);
        double far = way.length();
        boolean under = Spots.underground(player.level(), player);
        for (double step = Math.min(24, far - 4); step >= 10; step -= 2) {
            Vec3 at = player.position().add(way.scale(step / far));
            int x = Mth.floor(at.x), z = Mth.floor(at.z);
            BlockPos spot = under ? Spots.floorNear(player.level(), x, player.getBlockY(), z, 3) : Spots.surface(player.level(), x, z);
            if (spot != null && Spots.canStand(player.level(), spot)) return spot;
        }
        return null;
    }
}
