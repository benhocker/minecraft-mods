package net.benhocker.merrydeep;

import static net.benhocker.merrydeep.Mission.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

class ProgressTest {
    private static final Codec<Progress> CODEC = Progress.CODEC.codec();

    private static Progress read(String json) {
        return CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
    }

    @Test
    void readsWorldsFromWhenNanWasTheOnlyOne() {
        assertEquals(Progress.NONE, read("{\"met_nan\": false, \"delivered\": 0, \"fuse\": false}"));
        Progress half = read("{\"met_nan\": true, \"delivered\": 3, \"fuse\": false}");
        assertTrue(half.isActive(JUST_DESSERTS));
        assertEquals(3, half.step(JUST_DESSERTS));
        assertEquals(0, half.fuses());
        Progress finished = read("{\"met_nan\": true, \"delivered\": 6, \"fuse\": true}");
        assertTrue(finished.isDone(JUST_DESSERTS));
        assertEquals(Optional.empty(), finished.active());
        assertEquals(1, finished.fuses());
    }

    @Test
    void survivesSaving() {
        Progress p = Progress.NONE.finish(WRONG_OCLOCK).start(BIG_HAIR_DAY).withStep(BIG_HAIR_DAY, 3);
        assertEquals(p, CODEC.parse(JsonOps.INSTANCE, CODEC.encodeStart(JsonOps.INSTANCE, p).getOrThrow()).getOrThrow());
    }

    @Test
    void everyOrderEndsWithFourFuses() {
        for (Mission a : values()) for (Mission b : values()) for (Mission c : values()) for (Mission d : values()) {
            if (List.of(a, b, c, d).stream().distinct().count() < 4) continue;
            Progress p = Progress.NONE;
            int fuses = 0;
            for (Mission m : List.of(a, b, c, d)) {
                p = p.start(m).withStep(m, m.size);
                assertEquals(fuses, p.fuses());
                p = p.finish(m);
                assertEquals(++fuses, p.fuses());
                assertTrue(p.active().isEmpty());
            }
            assertEquals(List.of(a, b, c, d), p.done());
        }
    }

    @Test
    void puttingOneAsideKeepsItsProgress() {
        Progress p = Progress.NONE.start(WRONG_OCLOCK).withStep(WRONG_OCLOCK, 2).start(BIG_HAIR_DAY);
        assertFalse(p.isActive(WRONG_OCLOCK));
        assertEquals(2, p.start(WRONG_OCLOCK).step(WRONG_OCLOCK));
        assertEquals(0, p.reset(WRONG_OCLOCK).step(WRONG_OCLOCK));
        assertTrue(p.reset(WRONG_OCLOCK).isActive(BIG_HAIR_DAY));
    }

    @Test
    void settingTheFuseCount() {
        Progress p = Progress.NONE.finish(SUNNY_FOREVER);
        assertEquals(List.of(SUNNY_FOREVER, JUST_DESSERTS, BIG_HAIR_DAY), p.withFuses(3).done());
        assertEquals(List.of(SUNNY_FOREVER), p.withFuses(3).withFuses(1).done());
        assertEquals(0, p.withFuses(0).fuses());
        assertEquals(4, p.withFuses(4).fuses());
    }

    @Test
    void theLaughTrackDriftsOverNansRoundAsItAlwaysDid() {
        int[] want = {0, 0, 1, 1, 2, 3, 3};
        for (int i = 0; i <= 6; i++) assertEquals(want[i], Progress.NONE.start(JUST_DESSERTS).withStep(JUST_DESSERTS, i).laughs(), "after " + i);
        assertEquals(3, Progress.NONE.finish(JUST_DESSERTS).laughs());
        assertEquals(0, Progress.NONE.laughs());
    }
}
