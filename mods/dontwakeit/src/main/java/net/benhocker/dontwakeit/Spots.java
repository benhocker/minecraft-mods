package net.benhocker.dontwakeit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Finding places near a player: out of sight, on the ground, in the same cave. */
public final class Spots {
    private Spots() {}

    public static boolean underground(ServerLevel level, Player player) {
        return !level.canSeeSky(player.blockPosition().above());
    }

    /** In a cave or a mine rather than a house: well below the surface. */
    public static boolean deep(ServerLevel level, Player player) {
        return player.getY() < level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ()) - 8;
    }

    /**
     * Somewhere a person could stand, min to max blocks from the player, or null.
     *
     * @param spread how far from straight ahead (or straight behind) it may be, in degrees; 180 is anywhere
     */
    public static BlockPos stand(ServerLevel level, Player player, double min, double max, double spread, boolean behind) {
        double facing = Math.toRadians(player.getYRot() + (behind ? -90 : 90));
        boolean under = underground(level, player);
        for (int i = 0; i < 40; i++) {
            double angle = facing + Math.toRadians((level.getRandom().nextDouble() * 2 - 1) * spread);
            double distance = min + level.getRandom().nextDouble() * (max - min);
            int x = Mth.floor(player.getX() + Math.cos(angle) * distance), z = Mth.floor(player.getZ() + Math.sin(angle) * distance);
            BlockPos pos = under ? floorNear(level, x, player.getBlockY(), z, 6) : surface(level, x, z);
            if (pos != null && canStand(level, pos) && Math.abs(pos.getY() - player.getY()) < 12) return pos;
        }
        return null;
    }

    public static BlockPos surface(ServerLevel level, int x, int z) {
        return level.hasChunkAt(new BlockPos(x, 0, z)) ? new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z) : null;
    }

    public static BlockPos floorNear(ServerLevel level, int x, int y, int z, int range) {
        for (int dy = 0; dy <= range; dy++) {
            for (int sign : new int[] {-1, 1}) {
                BlockPos pos = new BlockPos(x, y + dy * sign, z);
                if (canStand(level, pos)) return pos;
            }
        }
        return null;
    }

    /** Two blocks with nothing in the way, something to stand on, and nothing wet or burning. */
    public static boolean canStand(ServerLevel level, BlockPos pos) {
        BlockPos below = pos.below();
        return level.hasChunkAt(pos) && open(level, pos) && open(level, pos.above())
                && !level.getBlockState(below).getCollisionShape(level, below).isEmpty() && level.getFluidState(below).isEmpty();
    }

    private static boolean open(Level level, BlockPos pos) {
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty() && level.getFluidState(pos).isEmpty()
                && !level.getBlockState(pos).is(net.minecraft.tags.BlockTags.FIRE);
    }

    /** The nearest safe place to stand to this one, itself included, or null. */
    public static BlockPos safe(ServerLevel level, BlockPos around, int range) {
        for (BlockPos pos : BlockPos.withinManhattan(around, range)) if (canStand(level, pos)) return pos.immutable();
        return null;
    }

    /** Whether the player could be looking at this right now: roughly ahead of them, with nothing solid between. */
    public static boolean seen(Player player, Vec3 point) {
        return ahead(player, point) > 0.4 && !blocked(player, point);
    }

    public static boolean blocked(Player player, Vec3 point) {
        return player.level().clip(new ClipContext(player.getEyePosition(), point, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, player))
                .getType() != HitResult.Type.MISS;
    }

    /** 1 for straight ahead, 0 for square to one side, -1 for right behind. */
    public static double ahead(Player player, Vec3 point) {
        Vec3 way = point.subtract(player.getEyePosition());
        return way.lengthSqr() < 1e-4 ? 1 : way.normalize().dot(player.getViewVector(1f));
    }

    /** A sideways direction with a solid face to put something flat on, or null. The decal goes at pos, facing the result. */
    public static Direction wallBehind(ServerLevel level, BlockPos pos) {
        for (Direction way : Direction.Plane.HORIZONTAL.shuffledCopy(level.getRandom())) {
            BlockPos wall = pos.relative(way.getOpposite());
            if (level.getBlockState(wall).isFaceSturdy(level, wall, way)) return way;
        }
        return null;
    }

    /** Where the player lives: their bed if it's near, or else wherever they are. */
    public static BlockPos home(ServerPlayer player) {
        ServerPlayer.RespawnConfig respawn = player.getRespawnConfig();
        if (respawn != null && respawn.respawnData().dimension().equals(player.level().dimension())
                && respawn.respawnData().pos().closerThan(player.blockPosition(), 48)) return respawn.respawnData().pos();
        return player.blockPosition();
    }
}
