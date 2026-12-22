package net.benhocker.merrydeep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RulesTest {
    @Test
    void laughingRunsOutWhenYouStopAndFasterInTheLight() {
        int still = 0, lit = 0;
        for (int i = 0; i < 20; i++) {
            still = Rules.still(still, 0, false);
            lit = Rules.still(lit, 0.2, true);
        }
        assertEquals(20, still);
        assertEquals(Rules.LIMIT, lit);
        assertEquals(18, Rules.still(20, 0.2, false));
        assertEquals(0, Rules.still(0, 0.2, false));
    }

    @Test
    void onlySneakingAndStandingStillAreQuiet() {
        assertEquals(9, Rules.noise(10, 0.06, true, false));
        assertEquals(9, Rules.noise(10, 0, false, false));
        assertTrue(Rules.noise(10, 0.2, false, true) > Rules.noise(10, 0.2, false, false));
        assertEquals(Rules.LIMIT, Rules.noise(Rules.LIMIT, 0.2, false, true));
    }

    @Test
    void hittingEveryOtherBeatHoldsTheShell() {
        assertTrue(Rules.CLAP > 2 * Rules.BEAT * Rules.CLOSING);
        // Two seconds to notice, half to turn, and the run from the furthest socket: 13 blocks away, 4 of them in reach.
        assertTrue(Rules.LIT > 40 + 10 + 9 / 0.28);
        assertTrue(Rules.BEAT > Rules.LIT && Rules.LIT > Rules.FADE);
        // Off the beat never costs as much as a hit gives back, and there are minutes, not seconds, before it shuts.
        assertTrue(Rules.OFF_BEAT < Rules.CLAP / 2);
        assertTrue(Rules.SHELL / Rules.CLOSING > 10 * Rules.BEAT);
        assertEquals(0, Rules.teeth(Rules.SHELL));
        assertEquals(4, Rules.teeth(0));
    }

    @Test
    void neverTheSameDrumTwice() {
        for (int last = 0; last < 4; last++) for (int r = 0; r < 12; r++) {
            int next = Rules.drum(last, r);
            assertNotEquals(last, next);
            assertTrue(next >= 0 && next < 4);
        }
    }

    @Test
    void pointsTheShortWayRoundToTheDrum() {
        assertTrue(Rules.way(10).contains("\u25b2") && Rules.way(-350).contains("\u25b2"));
        assertTrue(Rules.way(180).contains("BEHIND") && Rules.way(-540).contains("BEHIND"));
        assertTrue(Rules.way(-90).startsWith("\u25c0") && Rules.way(270).startsWith("\u25c0"));
        assertTrue(Rules.way(90).endsWith("\u25b6") && Rules.way(-270).endsWith("\u25b6"));
    }
}
