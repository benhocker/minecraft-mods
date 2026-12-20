package net.benhocker.hollowreef.world;

import net.benhocker.hollowreef.HollowSwitch;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * While Hollow Reef is on, the Overworld is generated underwater: every new chunk is filled with
 * water from the ground up to {@link HollowSwitch#floodLevel()} (128 unless config/hollowreef.json
 * says otherwise). Only the open air above the ground is filled, so caves stay dry until you open
 * them. Chunks that already exist are left alone, and so are the Nether and the End.
 */
public final class Flood {
    private Flood() {}

    public static void flood(ServerLevel level, ChunkAccess chunk) {
        if (!level.dimension().equals(Level.OVERWORLD) || !HollowSwitch.enabled()) return;
        int top = Math.min(HollowSwitch.floodLevel(), chunk.getMaxY() + 1);
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                for (int y = top - 1; y >= chunk.getMinY(); y--) {
                    pos.set(x0 + dx, y, z0 + dz);
                    if (!chunk.getBlockState(pos).isAir()) break;
                    chunk.setBlockState(pos, water, 0);
                }
            }
        }
    }
}
