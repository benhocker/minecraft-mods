package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

class AnswersTest {
    private static Answers.Facts facts(double[] way, List<Answers.Pile> bag, long day, int close, List<String> taken) {
        return new Answers.Facts(true, way, bag, day, 0, close, taken, Math.max(1, day - 1));
    }

    @Test
    void directionsAreTheGames() {
        assertEquals("north", Answers.point(new double[] {0, -30}));
        assertEquals("east", Answers.point(new double[] {30, 0}));
        assertEquals("south", Answers.point(new double[] {0, 30}));
        assertEquals("west", Answers.point(new double[] {-30, 0}));
        assertEquals("north-east", Answers.point(new double[] {30, -30}));
        assertEquals("south-west", Answers.point(new double[] {-30, 30}));
    }

    @Test
    void aTwistedAnswerIsAlwaysWrong() {
        Random random = new Random(4);
        for (int i = 0; i < 5000; i++) {
            Answers.Facts facts = facts(new double[] {random.nextInt(160) - 80, random.nextInt(160) - 80}, random.nextBoolean() ? List.of() : List.of(new Answers.Pile(1 + random.nextInt(64), "Torch")),
                    1 + random.nextInt(9), random.nextInt(5), random.nextBoolean() ? List.of() : List.of("Diamond Pickaxe"));
            for (Answers.Ask ask : Answers.Ask.values()) assertNotEquals(Answers.say(ask, facts), Answers.say(ask, Answers.twist(ask, facts, random)), ask.name());
        }
    }
}
