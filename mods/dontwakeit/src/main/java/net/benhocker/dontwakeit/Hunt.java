package net.benhocker.dontwakeit;

import java.util.List;

import net.benhocker.dontwakeit.entity.MinerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.Vec3;

/**
 * When the miner comes for you outside the mine. Most nights he doesn't. On a bad one you hear the pick first, getting
 * closer, and then he's there. There's never more than one of him.
 */
public final class Hunt {
    /** Signs there have to have been before he comes to the base himself. */
    private static final int WARNED = 6;
    private static final int STRIKES = 5;

    private Hunt() {}

    /** At the quicker pace, whether he may come any time you're deep underground. */
    static boolean may(ServerPlayer player, HauntState state) {
        return player.level().getGameTime() >= state.nextCatch && !player.isCreative();
    }

    static void tick(ServerPlayer player, HauntState state) {
        MinecraftServer server = player.level().getServer();
        if (server.getTickCount() % 20 != 0 || !Haunt.inOverworld(player) || !Haunt.active(server)) return;
        long clock = Haunt.clock(server), day = clock / Haunt.DAY, time = clock % Haunt.DAY;
        boolean action = Pace.action();
        if (time >= 13000 && state.rolledNight != day) {
            state.rolledNight = day;
            state.huntAt = state.signs >= (action ? 1 : WARNED) && player.getRandom().nextFloat() < (action ? 0.85f : 0.3f + 0.1f * state.level())
                    ? day * Haunt.DAY + 14000 + player.getRandom().nextInt(action ? 3000 : 6000) : -1;
        }
        if (state.huntAt < 0) return;
        if (time < 13000 || clock > state.huntAt + 3000) {
            state.huntAt = -1;
        } else if (clock >= state.huntAt && player.level().getGameTime() >= state.nextCatch && Haunt.ready(player) && !player.isCreative() && !Others.taken(player)) {
            state.huntAt = -1;
            begin(player);
        }
    }

    /** The pick, closer each time, and then him. */
    static void begin(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        Vec3 way = Vec3.directionFromRotation(0, player.getRandom().nextFloat() * 360);
        Others.coming(server, STRIKES * 30 + 21);
        Haunt.happened("hunt");
        for (int i = 0; i < STRIKES; i++) {
            double far = 30 - i * 5;
            Haunt.later(server, 1 + i * 30, () -> Haunt.hear(player, Things.PICK, player.position().add(way.scale(far)), 2.2f, 0.9f));
        }
        Haunt.later(server, STRIKES * 30 + 20, () -> {
            if (!Haunt.active(server) || !Haunt.ready(player)) return;
            if (spawn(player, MinerEntity.Mode.HUNT, 20, 28, 100, true) == null) spawn(player, MinerEntity.Mode.HUNT, 12, 28, 180, true);
        });
    }

    /** Puts him near a player, looking at them. Null if there's nowhere to stand. */
    static MinerEntity spawn(ServerPlayer player, MinerEntity.Mode mode, double min, double max, double spread, boolean behind) {
        BlockPos at = Spots.stand(player.level(), player, min, max, spread, behind);
        return at == null ? null : spawnAt(player, mode, Vec3.atBottomCenterOf(at));
    }

    static MinerEntity spawnAt(ServerPlayer player, MinerEntity.Mode mode, Vec3 at) {
        ServerLevel level = player.level();
        clear(level.getServer());
        MinerEntity miner = Things.MINER.create(level, EntitySpawnReason.EVENT);
        if (miner == null) return null;
        float yaw = (float) Math.toDegrees(Math.atan2(player.getZ() - at.z, player.getX() - at.x)) - 90;
        miner.snapTo(at.x, at.y, at.z, yaw, 0);
        miner.setYHeadRot(yaw);
        miner.setYBodyRot(yaw);
        miner.after(player, mode);
        level.addFreshEntity(miner);
        return miner;
    }

    public static List<MinerEntity> all(ServerLevel level) {
        return List.copyOf(level.getEntities(Things.MINER, e -> e.isAlive()));
    }

    static void clear(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) all(level).forEach(MinerEntity::vanish);
    }
}
