package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ConfigTest {
    @Test
    void readsEveryValue() {
        assertEquals(new Config(ScareClock.Level.LOW, 0.25f, false, false, Pace.SLOW, false, false),
                Config.parse("{\"pace\": \"slow\", \"scare_level\": \"low\", \"scare_volume\": 0.25, \"flashing\": false, \"spread\": false, \"helpersCanTurnOnYou\": false, \"monsters\": false}"));
    }

    @Test
    void badOrMissingValuesFallBackOneByOne() {
        assertEquals(Config.DEFAULT, Config.parse("{}"));
        assertEquals(Config.DEFAULT, Config.parse("not json"));
        assertEquals(Config.DEFAULT, Config.parse(""));
        assertEquals(new Config(ScareClock.Level.HIGH, 0.5f, true, true, Pace.ACTION, true, true),
                Config.parse("{\"pace\": \"warp\", \"scare_level\": \"extreme\", \"scare_volume\": 0.5, \"flashing\": [], \"helpersCanTurnOnYou\": [], \"monsters\": []}"));
        assertEquals(1f, Config.parse("{\"scare_volume\": 40}").scareVolume());
        assertEquals(0f, Config.parse("{\"scare_volume\": -1}").scareVolume());
    }
}
