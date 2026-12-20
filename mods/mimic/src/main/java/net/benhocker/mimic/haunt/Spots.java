package net.benhocker.mimic.haunt;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/** Finding places near a player: behind them, on the ground, in the same cave. */
public final class Spots {
	private Spots() {
	}

	/** Is the player under a roof (a cave, a house, a mine)? */
	public static boolean underground(ServerLevel level, Player player) {
		return !level.canSeeSky(player.blockPosition().above());
	}

	/**
	 * A spot a person could stand on, {@code min}..{@code max} blocks from the player.
	 * {@code spread} is how far from straight behind them it may be, in degrees (180 = anywhere).
	 * Underground it stays near the player's height; outside it's on the surface.
	 */
	public static @Nullable BlockPos standSpot(ServerLevel level, Player player, double min, double max, double spread, boolean behind) {
		RandomSource random = level.getRandom();
		Vec3 look = player.getViewVector(1.0F);
		double facing = Math.atan2(look.z, look.x);
		double centre = behind ? facing + Math.PI : facing;
		boolean under = underground(level, player);
		for (int attempt = 0; attempt < 24; attempt++) {
			double angle = centre + Math.toRadians((random.nextDouble() * 2.0 - 1.0) * spread);
			double dist = min + random.nextDouble() * (max - min);
			int x = Mth.floor(player.getX() + Math.cos(angle) * dist);
			int z = Mth.floor(player.getZ() + Math.sin(angle) * dist);
			BlockPos pos = under ? floorNear(level, x, player.getBlockY(), z, 6) : surface(level, x, z);
			if (pos != null && canStand(level, pos) && Math.abs(pos.getY() - player.getY()) < 12) {
				return pos;
			}
		}
		return null;
	}

	/** Somewhere solid {@code min}..{@code max} blocks away, for mining noises: a stone wall, a floor. */
	public static @Nullable BlockPos solidSpot(ServerLevel level, Player player, double min, double max) {
		RandomSource random = level.getRandom();
		for (int attempt = 0; attempt < 32; attempt++) {
			double angle = random.nextDouble() * Math.PI * 2.0;
			double dist = min + random.nextDouble() * (max - min);
			BlockPos pos = BlockPos.containing(player.getX() + Math.cos(angle) * dist, player.getY() + random.nextInt(7) - 3,
				player.getZ() + Math.sin(angle) * dist);
			if (!level.hasChunkAt(pos)) {
				continue;
			}
			BlockState state = level.getBlockState(pos);
			if (!state.isAir() && state.getFluidState().isEmpty() && state.getDestroySpeed(level, pos) > 0.0F) {
				return pos;
			}
		}
		return null;
	}

	public static @Nullable BlockPos surface(ServerLevel level, int x, int z) {
		BlockPos probe = new BlockPos(x, 0, z);
		if (!level.hasChunkAt(probe)) {
			return null;
		}
		return new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
	}

	public static @Nullable BlockPos floorNear(ServerLevel level, int x, int y, int z, int range) {
		for (int dy = 0; dy <= range; dy++) {
			for (int sign : new int[] {-1, 1}) {
				BlockPos pos = new BlockPos(x, y + dy * sign, z);
				if (canStand(level, pos)) {
					return pos;
				}
			}
		}
		return null;
	}

	/** Two blocks of air with something solid underneath, and no water. */
	public static boolean canStand(ServerLevel level, BlockPos pos) {
		if (!level.hasChunkAt(pos)) {
			return false;
		}
		BlockPos below = pos.below();
		return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()
			&& level.getBlockState(pos.above()).getCollisionShape(level, pos.above()).isEmpty()
			&& level.getFluidState(pos).isEmpty()
			&& !level.getBlockState(below).getCollisionShape(level, below).isEmpty()
			&& level.getFluidState(below).isEmpty();
	}

	/** Is this point roughly in front of the player (within about 60 degrees of where they look)? */
	public static boolean inView(Player player, Vec3 point) {
		Vec3 to = point.subtract(player.getEyePosition());
		if (to.lengthSqr() < 1.0E-4) {
			return true;
		}
		return to.normalize().dot(player.getViewVector(1.0F)) > 0.5;
	}
}
