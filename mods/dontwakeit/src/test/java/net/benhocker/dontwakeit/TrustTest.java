package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.benhocker.dontwakeit.Trust.Next;
import org.junit.jupiter.api.Test;

class TrustTest {
    @Test
    void neverWithoutTwoWarnings() {
        for (int each : new int[] {3, 8, 15, 60}) {
            int trust = Trust.START, warned = 0, things = 0;
            Next next;
            do {
                trust = Trust.add(trust, -each);
                things++;
                next = Trust.next(trust, warned, 1000);
                if (next == Next.WORDS) assertEquals(0, warned++);
                if (next == Next.STEEL) assertEquals(1, warned++);
            } while (next != Next.FIGHT);
            assertEquals(2, warned);
            assertTrue(things >= 3, "one thing should never do it");
        }
        assertEquals(Next.NOTHING, Trust.next(0, 2, 20), "not before anybody could have read it");
    }

    @Test
    void wordsAloneNeverDoIt() {
        int trust = Trust.START;
        for (int i = 0; i < 100; i++) trust = Trust.said(trust, -2);
        assertEquals(Trust.TALK, trust);
        assertTrue(trust >= Trust.STEEL);
        assertEquals(10, Trust.said(10, -2), "and they don't mend it either");
        assertEquals(0, Trust.forgive(60, 2));
        assertEquals(2, Trust.forgive(20, 2));
    }
}
