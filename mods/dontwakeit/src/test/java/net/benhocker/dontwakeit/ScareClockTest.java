package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ScareClockTest {
    private static final List<String> SCARES = List.of("a", "b", "c", "d");

    /** Played tick by tick, whether a good moment comes at once or never, every gap keeps to the level's limits. */
    @ParameterizedTest
    @EnumSource(ScareClock.Level.class)
    void gapsStayWithinTheLimitsAndNothingRepeats(ScareClock.Level level) {
        for (double scale : new double[] {1, 0.6}) for (boolean patient : new boolean[] {false, true}) {
            Random random = new Random(7);
            String last = null, before = null;
            ScareClock clock = new ScareClock(SCARES, level, random::nextInt, List.of(), scale);
            int shortest = Integer.MAX_VALUE, longest = 0;
            for (int i = 0; i < 1000; i++) {
                int gap = 0;
                while (!(patient ? clock.overdue() : clock.due())) {
                    clock.advance(1);
                    gap++;
                }
                assertTrue(gap >= (int) (level.min * scale) && gap <= level.max * scale, level + " gap of " + gap + " ticks");
                for (String choice : clock.choices()) {
                    assertNotEquals(last, choice);
                    assertNotEquals(before, choice);
                }
                assertEquals(patient ? 2 + (i == 0 ? 2 : i == 1 ? 1 : 0) : 1, clock.choices().size());
                assertEquals(clock.next(), clock.choices().getFirst());
                before = last;
                last = clock.next();
                clock.restart(level, last);
                shortest = Math.min(shortest, gap);
                longest = Math.max(longest, gap);
            }
            assertTrue(longest - shortest > (level.max - level.min) * scale - ScareClock.PATIENCE - 30, "the gaps should vary");
        }
    }

    @Test
    void highIsEveryOneToTwoMinutesAndNoLevelIsSooner() {
        assertEquals(1200, ScareClock.Level.HIGH.min);
        assertEquals(2400, ScareClock.Level.HIGH.max);
        assertEquals(2400, ScareClock.Level.NORMAL.min);
        assertEquals(4800, ScareClock.Level.NORMAL.max);
        for (ScareClock.Level level : ScareClock.Level.values()) assertTrue(level.min >= ScareClock.MINUTE);
    }

    @Test
    void scaresRememberedFromLastTimeAreNotRepeated() {
        for (int seed = 0; seed < 50; seed++) {
            assertEquals("c", new ScareClock(List.of("a", "b", "c"), ScareClock.Level.HIGH, new Random(seed)::nextInt, List.of("b", "a"), 1).next());
        }
    }
}
