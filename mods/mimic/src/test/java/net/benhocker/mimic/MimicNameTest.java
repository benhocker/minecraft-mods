package net.benhocker.mimic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class MimicNameTest {
	@Test
	void fourDifferentParts() {
		Random random = new Random(1);
		for (int i = 0; i < 500; i++) {
			List<String> parts = MimicName.generate(random);
			assertEquals(MimicName.PARTS, parts.size());
			assertEquals(MimicName.PARTS, new HashSet<>(parts).size(), parts.toString());
		}
	}

	@Test
	void joinCapitalises() {
		assertEquals("Velaeithmor", MimicName.join(List.of("vel", "ae", "ith", "mor")));
	}

	@Test
	void signTextMatchesWhateverTheLinesAndCase() {
		List<String> name = List.of("vel", "ae", "ith", "mor");
		assertTrue(MimicName.matches("Velaeithmor", name));
		assertTrue(MimicName.matches("VEL AE ITH MOR", name));
		assertTrue(MimicName.matches("vel-ae ith\nmor ", name));
		assertFalse(MimicName.matches("Velaeith", name));
		assertFalse(MimicName.matches("Morithaevel", name));
		assertFalse(MimicName.matches("", name));
	}
}
