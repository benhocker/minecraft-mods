package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How to get from what's in a bag to what's wanted, one thing made at a time. Only counts things and never touches any, so it can
 * be tested without the game; {@link Crafts} is what does it.
 */
public final class Making<T> {
    /** Tries at most this many things before it decides there's no way. */
    private static final int ENOUGH = 20000;

    /** One recipe: what goes in each place, whether it takes a table, and how many ticks in a furnace if it's that kind. */
    public record Way<T>(T makes, int count, List<Set<T>> needs, boolean table, int cook, Object recipe) {}

    /** One go at a recipe with exactly these. Goal is which of the things asked for it is, or -1 if it's only on the way there. */
    public record Step<T>(Way<T> way, List<T> uses, int goal) {}

    record Goal<T>(T item, int count) {}

    /** What to do, in order, and what would be left. */
    record Plan<T>(List<Step<T>> steps, Map<T, Integer> left) {}

    private final Map<T, List<Way<T>>> ways = new HashMap<>();
    private Set<T> can;
    private int tries;

    /** Earlier ways are liked better than later ones. */
    Making(Collection<Way<T>> all) {
        for (Way<T> way : all) ways.computeIfAbsent(way.makes, t -> new ArrayList<>()).add(way);
    }

    boolean knows(T item) {
        return ways.containsKey(item);
    }

    /** Whether there's no making it without one. */
    boolean takesTable(T item) {
        return knows(item) && ways.get(item).stream().allMatch(Way::table);
    }

    /** The fewest that come at once. */
    int batch(T item) {
        return ways.get(item).stream().mapToInt(Way::count).min().orElse(1);
    }

    /** Null if it can't be done with this. */
    Plan<T> plan(Map<T, Integer> stock, List<Goal<T>> goals) {
        Map<T, Integer> left = new HashMap<>(stock);
        List<Step<T>> steps = new ArrayList<>();
        reach(stock);
        tries = 0;
        for (int i = 0; i < goals.size(); i++) {
            Goal<T> goal = goals.get(i);
            // What's made for somebody isn't there to be used up by the next thing.
            for (int made = 0; made < goal.count; ) {
                if (!make(goal.item, left, steps, new HashSet<>())) return null;
                Step<T> last = steps.removeLast();
                steps.add(new Step<>(last.way, last.uses, i));
                take(left, goal.item, last.way.count);
                made += last.way.count;
            }
        }
        return new Plan<>(steps, left);
    }

    /** Everything that could be made from this if there were enough of it. Keeps the search away from what's hopeless. */
    private void reach(Map<T, Integer> stock) {
        can = new HashSet<>();
        stock.forEach((item, count) -> {
            if (count > 0) can.add(item);
        });
        for (boolean more = true; more; ) {
            more = false;
            for (var entry : ways.entrySet()) if (!can.contains(entry.getKey()) && entry.getValue().stream().anyMatch(this::hope)) more = can.add(entry.getKey());
        }
    }

    private boolean hope(Way<T> way) {
        for (Set<T> need : way.needs) if (need.stream().noneMatch(can::contains)) return false;
        return true;
    }

    private boolean make(T item, Map<T, Integer> stock, List<Step<T>> steps, Set<T> busy) {
        if (++tries > ENOUGH || busy.size() > 6 || !busy.add(item)) return false;
        for (Way<T> way : ways.getOrDefault(item, List.of())) {
            if (!hope(way)) continue;
            Map<T, Integer> trial = new HashMap<>(stock);
            int before = steps.size();
            List<T> uses = new ArrayList<>();
            for (Set<T> need : way.needs) {
                T use = find(need, trial, steps, busy);
                if (use == null) break;
                uses.add(use);
            }
            if (uses.size() == way.needs.size()) {
                stock.clear();
                stock.putAll(trial);
                stock.merge(item, way.count, Integer::sum);
                steps.add(new Step<>(way, uses, -1));
                busy.remove(item);
                return true;
            }
            steps.subList(before, steps.size()).clear();
        }
        busy.remove(item);
        return false;
    }

    /** One of these out of what there is, or made; null if there's no way to have one. */
    private T find(Set<T> need, Map<T, Integer> stock, List<Step<T>> steps, Set<T> busy) {
        T use = most(need, stock);
        if (use == null) for (T option : need) if (can.contains(option) && make(option, stock, steps, busy)) {
            use = option;
            break;
        }
        if (use != null) take(stock, use, 1);
        return use;
    }

    private T most(Set<T> need, Map<T, Integer> stock) {
        T best = null;
        for (T option : need) if (stock.getOrDefault(option, 0) > (best == null ? 0 : stock.get(best))) best = option;
        return best;
    }

    private static <T> void take(Map<T, Integer> stock, T item, int count) {
        stock.merge(item, -count, (a, b) -> a + b <= 0 ? null : a + b);
    }

    /** What would still have to be found: which things would do, and how many. By whichever recipe is nearest to done. */
    Map<Set<T>, Integer> missing(Map<T, Integer> stock, List<Goal<T>> goals) {
        Map<T, Integer> left = new HashMap<>(stock);
        Map<Set<T>, Integer> all = new LinkedHashMap<>();
        reach(stock);
        tries = 0;
        for (Goal<T> goal : goals) {
            Map<Set<T>, Integer> least = null;
            Map<T, Integer> after = left;
            for (Way<T> way : ways.getOrDefault(goal.item, List.of())) {
                Map<T, Integer> trial = new HashMap<>(left);
                Map<Set<T>, Integer> lacks = new LinkedHashMap<>();
                for (int made = 0; made < goal.count; made += way.count) for (Set<T> need : way.needs) if (find(need, trial, new ArrayList<>(), new HashSet<>())== null) lacks.merge(need, 1, Integer::sum);
                if (least != null && sum(lacks) >= sum(least)) continue;
                least = lacks;
                after = trial;
            }
            if (least != null) least.forEach((need, count) -> all.merge(need, count, Integer::sum));
            left = after;
        }
        return all;
    }

    private static int sum(Map<?, Integer> all) {
        return all.values().stream().mapToInt(Integer::intValue).sum();
    }

    /** Shortest names first of all the ways, so "stick" comes before "stick_from_bamboo_item". */
    static Comparator<String> plainFirst() {
        return Comparator.<String>comparingInt(String::length).thenComparing(Comparator.naturalOrder());
    }
}
