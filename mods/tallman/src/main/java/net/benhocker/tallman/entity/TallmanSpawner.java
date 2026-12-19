package net.benhocker.tallman.entity;

import net.benhocker.tallman.Tallman;
import net.benhocker.tallman.mansion.MansionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * Brings Tallman into the world. One at a time, never on Peaceful, never before day 3.
 * He prefers nights and caves, and he always arrives somewhere behind you.
 */
public final class TallmanSpawner {
	/** Tallman doesn't show up before this in-game day (day 0 is the first). */
	public static final long FIRST_DAY = 3;
	private static final int CHECK_EVERY = 100;

	private TallmanSpawner() {
	}

	public static void tick(ServerLevel level) {
		if (level.getGameTime() % CHECK_EVERY != 0 || level.getDifficulty() == Difficulty.PEACEFUL) {
			return;
		}
		if (level.getOverworldClockTime() / 24000L < FIRST_DAY) {
			return;
		}
		// One Tallman per world.
		if (!level.getEntities(Tallman.TALLMAN, e -> e.isAlive()).isEmpty()) {
			return;
		}
		RandomSource random = level.getRandom();
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || !player.isAlive()) {
				continue;
			}
			if (MansionManager.inTerritory(level, player.blockPosition())) {
				continue;   // near the mansion he's either home or out; he doesn't stalk here
			}
			if (level.getGameTime() < player.getAttachedOrCreate(Tallman.NEXT_VISIT)) {
				continue;
			}
			boolean underground = !level.canSeeSky(player.blockPosition());
			float chance = level.isDarkOutside() || underground ? 0.25F : 0.06F;
			if (random.nextFloat() >= chance) {
				continue;
			}
			if (trySpawnNear(level, player, underground, random)) {
				return;
			}
		}
	}

	private static boolean trySpawnNear(ServerLevel level, Player player, boolean underground, RandomSource random) {
		Vec3 look = player.getViewVector(1.0F);
		double behind = Math.atan2(-look.z, -look.x);
		for (int attempt = 0; attempt < 24; attempt++) {
			double angle = behind + (random.nextDouble() - 0.5) * Math.PI * 1.2;
			double dist = 38.0 + random.nextDouble() * 18.0;
			int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
			BlockPos pos = underground ? findCaveFloor(level, x, player.getBlockY(), z) : surface(level, x, z);
			if (pos == null || !canStandAt(level, pos)) {
				continue;
			}
			TallmanEntity tallman = Tallman.TALLMAN.create(level, EntitySpawnReason.EVENT);
			if (tallman == null) {
				return false;
			}
			float yaw = (float) (Mth.atan2(player.getZ() - pos.getZ(), player.getX() - pos.getX()) * Mth.RAD_TO_DEG) - 90.0F;
			tallman.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, yaw, 0.0F);
			tallman.setYHeadRot(yaw);
			level.addFreshEntity(tallman);
			Tallman.LOGGER.debug("Tallman arrived at {} for {}", pos, player.getName().getString());
			return true;
		}
		return false;
	}

	private static BlockPos surface(ServerLevel level, int x, int z) {
		return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	private static @Nullable BlockPos findCaveFloor(ServerLevel level, int x, int y, int z) {
		for (int dy = 10; dy >= -10; dy--) {
			BlockPos pos = new BlockPos(x, y + dy, z);
			if (canStandAt(level, pos)) {
				return pos;
			}
		}
		return null;
	}

	private static boolean canStandAt(ServerLevel level, BlockPos pos) {
		if (!level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty()) {
			return false;
		}
		BlockPos below = pos.below();
		if (level.getBlockState(below).getCollisionShape(level, below).isEmpty() || !level.getFluidState(below).isEmpty()) {
			return false;
		}
		return level.noCollision(Tallman.TALLMAN.getDimensions().makeBoundingBox(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5));
	}

	/** After he leaves, give the player a few quiet minutes before he comes back. */
	public static void scheduleNextVisit(ServerLevel level, Player player) {
		long wait = 2400 + level.getRandom().nextInt(3600);
		player.setAttached(Tallman.NEXT_VISIT, level.getGameTime() + wait);
	}
}
