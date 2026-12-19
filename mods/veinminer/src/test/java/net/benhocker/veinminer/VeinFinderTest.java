package net.benhocker.veinminer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

class VeinFinderTest {
	private static final BlockPos O = BlockPos.ZERO;

	@Test
	void findsFaceAndCornerNeighboursButNotTheStart() {
		Set<BlockPos> ore = Set.of(O, new BlockPos(1, 0, 0), new BlockPos(2, 1, 1), new BlockPos(5, 5, 5));
		List<BlockPos> found = VeinFinder.find(List.of(O), ore::contains, 100, 100);
		assertEquals(List.of(new BlockPos(1, 0, 0), new BlockPos(2, 1, 1)), found);
	}

	@Test
	void stopsAtTheLimitNearestFirst() {
		// A straight column of 100 logs above the start.
		List<BlockPos> found = VeinFinder.find(List.of(O), p -> p.getX() == 0 && p.getZ() == 0 && p.getY() > 0 && p.getY() <= 100, 31, 1000);
		assertEquals(31, found.size());
		assertEquals(new BlockPos(0, 1, 0), found.get(0));
		assertEquals(new BlockPos(0, 31, 0), found.get(30));
	}

	@Test
	void maxStepsLimitsHowFarLeavesSpread() {
		List<BlockPos> found = VeinFinder.find(List.of(O), p -> p.getY() == 0 && p.getZ() == 0 && p.getX() > 0, 1000, 6);
		assertEquals(6, found.size());
		assertFalse(found.contains(new BlockPos(7, 0, 0)));
	}

	@Test
	void spreadsFromSeveralStarts() {
		Set<BlockPos> leaves = Set.of(new BlockPos(0, 11, 0), new BlockPos(9, 1, 0));
		List<BlockPos> found = VeinFinder.find(List.of(new BlockPos(0, 10, 0), new BlockPos(9, 0, 0)), leaves::contains, 100, 6);
		assertTrue(found.containsAll(leaves));
		assertEquals(2, found.size());
	}
}
