package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

/**
 * When the next big scare is due, and which. Counts ticks of active play and knows nothing about
 * Minecraft, so the limits can be tested over hours of pretend play.
 *
 * <p>It starts on arrival, so nobody is scared in the first minute, or the first half of one at the quicker pace.
 */
public final class ScareClock {
    public static final int MINUTE = 20 * 60;
    /** The last part of the wait is spent looking for a good moment; after it, any moment will do. */
    public static final int PATIENCE = 20 * 20;

    public enum Level {
        LOW(8, 15), NORMAL(2, 4), HIGH(1, 2);

        public final int min, max;

        Level(int minMinutes, int maxMinutes) {
            this.min = minMinutes * MINUTE;
            this.max = maxMinutes * MINUTE;
        }
    }

    private final List<String> scares;
    private final IntUnaryOperator random;
    /** How much of the level's wait there really is. */
    private final double scale;
    /** The last two that played, oldest first. */
    private final List<String> recent = new ArrayList<>();
    private String next;
    private int left;

    /**
     * @param random a number from 0 up to but not including its argument
     * @param recent the scares that played last, oldest first
     * @param scale  1 for the level's own wait, less for a shorter one
     */
    public ScareClock(List<String> scares, Level level, IntUnaryOperator random, List<String> recent, double scale) {
        this.scale = scale;
        this.scares = scares;
        this.random = random;
        this.recent.addAll(recent);
        wait(level);
    }

    /** A scare has just started: wait again, for one that isn't either of the last two. */
    public void restart(Level level, String started) {
        recent.add(started);
        if (recent.size() > 2) recent.removeFirst();
        wait(level);
    }

    private void wait(Level level) {
        int min = (int) (level.min * scale), max = (int) (level.max * scale);
        this.left = min + random.applyAsInt(max - min - PATIENCE + 1);
        List<String> fresh = fresh();
        this.next = fresh.get(random.applyAsInt(fresh.size()));
    }

    /** Let some active play go by. */
    public void advance(int ticks) {
        left -= ticks;
    }

    public String next() {
        return next;
    }

    public List<String> recent() {
        return List.copyOf(recent);
    }

    /** What may play now: the next one, or once it has waited too long for its moment, any other as well. */
    public List<String> choices() {
        if (!overdue()) return List.of(next);
        List<String> choices = new ArrayList<>(fresh());
        for (int i = choices.size(); i > 1; i--) choices.add(choices.remove(random.applyAsInt(i)));
        choices.remove(next);
        choices.addFirst(next);
        return choices;
    }

    private List<String> fresh() {
        return scares.stream().filter(s -> !recent.contains(s)).toList();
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
