package net.benhocker.tallman.world;

import java.util.Set;
import net.benhocker.tallman.Tallman;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Trees from a neighbouring chunk are decorated after a haunted place is built and can push
 * leaves into it. When a chunk is first generated (by then all its neighbours' trees are in),
 * clear leaves, and logs the houses don't use, out of the buildings in it. Only on generation,
 * so anything a player places there later stays.
 */
public final class HauntedPlaceCleanup {
	private static final String[] PLACES = {"haunted_cottage", "ruined_chapel", "boarded_cabin"};
	/** Logs the houses are built from; any other log inside is a tree that grew in. */
	private static final Set<Block> HOUSE_LOGS = Set.of(Blocks.STRIPPED_DARK_OAK_LOG, Blocks.DARK_OAK_LOG);

	private HauntedPlaceCleanup() {
	}

	public static void init() {
		ServerChunkEvents.CHUNK_LOAD.register((level, chunk, generated) -> {
			if (generated) {
				clean(level, chunk);
			}
		});
	}

	static void clean(ServerLevel level, LevelChunk chunk) {
		ChunkPos cp = chunk.getPos();
		var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		for (String name : PLACES) {
			Structure structure = registry.getValue(Tallman.id(name));
			if (structure == null) {
				continue;
			}
			for (StructureStart start : level.structureManager().startsForStructure(cp.x(), cp.z(), structure)) {
				for (StructurePiece piece : start.getPieces()) {
					BoundingBox box = piece.getBoundingBox();
					int x0 = Math.max(box.minX(), cp.getMinBlockX()), x1 = Math.min(box.maxX(), cp.getMaxBlockX());
					int z0 = Math.max(box.minZ(), cp.getMinBlockZ()), z1 = Math.min(box.maxZ(), cp.getMaxBlockZ());
					if (x0 > x1 || z0 > z1) {
						continue;
					}
					for (BlockPos pos : BlockPos.betweenClosed(x0, box.minY() + 1, z0, x1, box.maxY(), z1)) {
						BlockState state = chunk.getBlockState(pos);
						if (state.is(BlockTags.LEAVES) || (state.is(BlockTags.LOGS) && !HOUSE_LOGS.contains(state.getBlock()))) {
							chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), 0);
						}
					}
				}
			}
		}
	}
}
