package net.benhocker.merrydeep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class CreepTest {
    @Test
    void seesWhatsAheadAndNotWhatsBehind() {
        assertTrue(Creep.inView(0, 10, 0));       // yaw 0 faces south, +z
        assertFalse(Creep.inView(0, -10, 0));
        assertTrue(Creep.inView(-10, 0, 90));     // yaw 90 faces west, -x
        assertFalse(Creep.inView(10, 0, 90));
        assertTrue(Creep.inView(7, 10, 0));       // 35 degrees off is on the edge of the screen
        assertFalse(Creep.inView(10, 0, 0));      // square to the side isn't
        assertTrue(Creep.inView(0, 0.1, 180));    // right on top of you counts either way
    }

    @Test
    void comesNoNearerThanItShould() {
        double distance = 20;
        for (int i = 0; i < 1000; i++) distance -= Creep.step(distance, 0.1, 2.2, 0);
        assertEquals(2.2, distance, 1e-9);
    }

    @Test
    void backsAwayFromTheLamp() {
        double distance = 3;
        for (int i = 0; i < 1000; i++) distance -= Creep.step(distance, 0.1, 2.2, 9);
        assertEquals(9, distance, 1e-9);
        distance = 20;
        for (int i = 0; i < 1000; i++) distance -= Creep.step(distance, 0.1, 2.2, 9);
        assertEquals(9, distance, 1e-9);
    }
}
