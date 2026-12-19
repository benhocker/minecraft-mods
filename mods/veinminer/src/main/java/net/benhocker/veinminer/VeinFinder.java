package net.benhocker.veinminer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;

/** Flood fill over the 26 blocks around each block (faces, edges and corners), nearest first. */
public final class VeinFinder {
	private VeinFinder() {}

	/**
	 * Blocks connected to any of {@code starts} for which {@code matches} holds, nearest first.
	 * The starts themselves are not returned. Stops after {@code limit} blocks, and does not go
	 * further than {@code maxSteps} blocks away from the nearest start.
	 */
	public static List<BlockPos> find(Collection<BlockPos> starts, Predicate<BlockPos> matches, int limit, int maxSteps) {
		List<BlockPos> found = new ArrayList<>();
		Map<BlockPos, Integer> steps = new HashMap<>();
		ArrayDeque<BlockPos> queue = new ArrayDeque<>();
		for (BlockPos start : starts) {
			BlockPos s = start.immutable();
			if (steps.putIfAbsent(s, 0) == null) {
				queue.add(s);
			}
		}
		while (!queue.isEmpty() && found.size() < limit) {
			BlockPos pos = queue.poll();
			int step = steps.get(pos);
			if (step >= maxSteps) {
				continue;
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dy = -1; dy <= 1; dy++) {
					for (int dz = -1; dz <= 1; dz++) {
						if (dx == 0 && dy == 0 && dz == 0) {
							continue;
						}
						BlockPos next = pos.offset(dx, dy, dz);
						if (steps.containsKey(next)) {
							continue;
						}
						steps.put(next, step + 1);
						if (matches.test(next)) {
							found.add(next);
							queue.add(next);
							if (found.size() >= limit) {
								return found;
							}
						}
					}
				}
			}
		}
		return found;
	}
}
