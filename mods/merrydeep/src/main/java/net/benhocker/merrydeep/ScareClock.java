package net.benhocker.merrydeep;

import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * When the next big scare is due, and which. Counts ticks of active play and knows nothing about
 * Minecraft, so the limits can be tested over hours of pretend play.
 *
 * <p>It starts on arrival and the shortest wait is two minutes, so nobody is scared in their first two.
 */
public final class ScareClock {
    public static final int MINUTE = 20 * 60;
    /** The last part of the wait is spent looking for a good moment; after it, any moment will do. */
    public static final int PATIENCE = 20 * 20;

    public enum Level {
        LOW(8, 15), NORMAL(4, 8), HIGH(2, 4);

        public final int min, max;

        Level(int minMinutes, int maxMinutes) {
            this.min = minMinutes * MINUTE;
            this.max = maxMinutes * MINUTE;
        }
    }

    private final List<String> scares;
    private final IntUnaryOperator random;
    private String next;
    private int left;

    /**
     * @param random a number from 0 up to but not including its argument
     * @param last   the scare that played last, or null
     */
    public ScareClock(List<String> scares, Level level, IntUnaryOperator random, String last) {
        this.scares = scares;
        this.random = random;
        restart(level, last);
    }

    /** A scare has just started: wait again, for a different one. */
    public void restart(Level level, String last) {
        this.left = level.min + random.applyAsInt(level.max - level.min - PATIENCE + 1);
        List<String> others = scares.stream().filter(s -> !s.equals(last)).toList();
        this.next = others.get(random.applyAsInt(others.size()));
    }

    /** Let some active play go by. */
    public void advance(int ticks) {
        left -= ticks;
    }

    public String next() {
        return next;
    }

    /** Ticks until the scare is due; zero or less once it is. */
    public int left() {
        return left;
    }

    public boolean due() {
        return left <= 0;
    }

    public boolean overdue() {
        return left <= -PATIENCE;
    }
}
