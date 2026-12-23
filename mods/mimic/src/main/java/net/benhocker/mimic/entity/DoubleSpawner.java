package net.benhocker.mimic.entity;

import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicWorld;
import net.benhocker.mimic.haunt.MineLink;
import net.benhocker.mimic.haunt.Spots;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import org.jspecify.annotations.Nullable;

/**
 * Brings the double out in phase 2: one at a time, every few minutes, likelier at night and
 * underground. It watches the first few times, then starts spoiling things, then hunts.
 */
public final class DoubleSpawner {
	private static final int CHECK_EVERY = 100;
	/** Visits it only watches; then it sabotages until {@link #HUNT_AFTER}. */
	public static final int WATCH_VISITS = 3;
	public static final int HUNT_AFTER = 6;

	private DoubleSpawner() {
	}

	public static void tick(MinecraftServer server) {
		ServerLevel overworld = server.overworld();
		long now = overworld.getGameTime();
		if (now % CHECK_EVERY != 0) {
			return;
		}
		MimicState state = MimicWorld.get(server);
		if (state.banished || state.phase != MimicState.PHASE_DOUBLE || now < state.nextDouble) {
			return;
		}
		for (ServerLevel level : server.getAllLevels()) {
			if (!level.getEntities(Mimic.DOUBLE, e -> e.isAlive()).isEmpty()) {
				return;
			}
		}
		RandomSource random = overworld.getRandom();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (player.isSpectator() || !player.isAlive() || MineLink.busy(player)) {
				continue;
			}
			ServerLevel level = player.level();
			float chance = level.isDarkOutside() || Spots.underground(level, player) ? 0.35F : 0.12F;
			if (random.nextFloat() >= chance) {
				continue;
			}
			if (spawnFor(player, pickMode(state, level, player)) != null) {
				return;
			}
		}
	}

	public static int pickMode(MimicState state, ServerLevel level, ServerPlayer player) {
		if (state.stage != MimicState.STAGE_AUTO) {
			return state.stage;
		}
		if (state.encounters < WATCH_VISITS) {
			return DoubleEntity.MODE_WATCH;
		}
		if (state.encounters < HUNT_AFTER || level.getDifficulty() == Difficulty.PEACEFUL || !DoubleEntity.isAlone(level, player)) {
			return DoubleEntity.MODE_SABOTAGE;
		}
		return DoubleEntity.MODE_HUNT;
	}

	/** Put a double near the player: watching from far off, or sneaking up from behind. */
	public static @Nullable DoubleEntity spawnFor(ServerPlayer player, int mode) {
		ServerLevel level = player.level();
		BlockPos pos = switch (mode) {
			case DoubleEntity.MODE_WATCH -> Spots.standSpot(level, player, 24.0, 34.0, 50.0, false);
			case DoubleEntity.MODE_SABOTAGE -> Spots.standSpot(level, player, 16.0, 24.0, 80.0, true);
			default -> Spots.standSpot(level, player, 18.0, 26.0, 70.0, true);
		};
		if (pos == null) {
			pos = Spots.standSpot(level, player, 14.0, 30.0, 180.0, true);
		}
		if (pos == null) {
			return null;
		}
		DoubleEntity copy = Mimic.DOUBLE.create(level, EntitySpawnReason.EVENT);
		if (copy == null) {
			return null;
		}
		float yaw = (float) (Mth.atan2(player.getZ() - pos.getZ(), player.getX() - pos.getX()) * Mth.RAD_TO_DEG) - 90.0F;
		copy.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
		copy.setYHeadRot(yaw);
		copy.yBodyRot = yaw;
		copy.setCopied(player);
		copy.setMode(mode);
		level.addFreshEntity(copy);
		MimicState state = MimicWorld.get(level);
		state.encounters++;
		state.nextDouble = level.getServer().overworld().getGameTime() + 6000;   // until it leaves
		MimicWorld.save(level.getServer(), state);
		Mimic.LOGGER.info("The double came for {} ({}) at {}.", player.getName().getString(), DoubleEntity.MODE_NAMES[mode], pos);
		return copy;
	}
}
