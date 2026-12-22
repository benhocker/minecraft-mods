package net.benhocker.dontwakeit;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.IntPredicate;

/**
 * One floor of the mine: a square of cells, and which of the tunnels between neighbors are open. Tunnels can swap, but every
 * cell can always be walked to from every other. Knows nothing about Minecraft, so that can be tested over thousands of swaps.
 *
 * <p>A cell is z * SIZE + x. A tunnel is a number too: first all the ones going east, then all the ones going south.
 */
public final class Maze {
    public static final int SIZE = 9, CELLS = SIZE * SIZE, EAST = SIZE * (SIZE - 1), TUNNELS = 2 * EAST;
    /** The most steps there should be from one chest to the next. */
    public static final int FAR = 7;

    private final BitSet open;

    public Maze(BitSet open) {
        this.open = open;
    }

    /** A new floor: one way everywhere, and some more, so there's usually a way round. */
    public static Maze dig(Random random, int extra) {
        BitSet open = new BitSet(TUNNELS);
        boolean[] seen = new boolean[CELLS];
        ArrayDeque<Integer> path = new ArrayDeque<>();
        path.push(random.nextInt(CELLS));
        seen[path.peek()] = true;
        while (!path.isEmpty()) {
            List<Integer> ways = new ArrayList<>(tunnels(path.peek()));
            int cell = path.peek();
            ways.removeIf(t -> seen[other(t, cell)]);
            if (ways.isEmpty()) {
                path.pop();
                continue;
            }
            int tunnel = ways.get(random.nextInt(ways.size())), next = other(tunnel, cell);
            open.set(tunnel);
            seen[next] = true;
            path.push(next);
        }
        for (int i = 0; i < extra; i++) open.set(random.nextInt(TUNNELS));
        return new Maze(open);
    }

    public BitSet tunnels() {
        return open;
    }

    public boolean isOpen(int tunnel) {
        return open.get(tunnel);
    }

    /** The cell a tunnel starts from: the one to its west, or north. */
    public static int from(int tunnel) {
        return tunnel < EAST ? tunnel / (SIZE - 1) * SIZE + tunnel % (SIZE - 1) : tunnel - EAST;
    }

    public static int to(int tunnel) {
        return from(tunnel) + (tunnel < EAST ? 1 : SIZE);
    }

    public static int other(int tunnel, int cell) {
        return from(tunnel) == cell ? to(tunnel) : from(tunnel);
    }

    /** The tunnels, open or not, on every side of a cell. */
    public static List<Integer> tunnels(int cell) {
        int x = cell % SIZE, z = cell / SIZE;
        List<Integer> list = new ArrayList<>(4);
        if (x > 0) list.add(z * (SIZE - 1) + x - 1);
        if (x < SIZE - 1) list.add(z * (SIZE - 1) + x);
        if (z > 0) list.add(EAST + cell - SIZE);
        if (z < SIZE - 1) list.add(EAST + cell);
        return list;
    }

    /** The tunnel between two neighbors, or -1. */
    public static int between(int a, int b) {
        for (int tunnel : tunnels(a)) if (other(tunnel, a) == b) return tunnel;
        return -1;
    }

    /** Steps from a cell to every other, -1 for no way. */
    public int[] steps(int start) {
        int[] steps = new int[CELLS];
        java.util.Arrays.fill(steps, -1);
        steps[start] = 0;
        ArrayDeque<Integer> queue = new ArrayDeque<>(List.of(start));
        while (!queue.isEmpty()) {
            int cell = queue.poll();
            for (int tunnel : tunnels(cell)) {
                int next = other(tunnel, cell);
                if (!open.get(tunnel) || steps[next] >= 0) continue;
                steps[next] = steps[cell] + 1;
                queue.add(next);
            }
        }
        return steps;
    }

    public boolean whole() {
        for (int steps : steps(0)) if (steps < 0) return false;
        return true;
    }

    /**
     * Cells spread evenly over the floor: from any one the next is at least five steps off, however the tunnels go, and as many
     * as possible are no more than {@link #FAR} as they go now.
     */
    public List<Integer> spread(IntPredicate taken) {
        List<Integer> best = List.of();
        double most = -1;
        for (int way = 0; way < 26; way++) {
            // Every thirteenth cell, and eight along for each row down: the closest that five apart can be packed.
            List<Integer> cells = new ArrayList<>();
            for (int cell = 0; cell < CELLS; cell++) {
                int x = way < 13 ? cell % SIZE : SIZE - 1 - cell % SIZE;
                if ((x + 8 * (cell / SIZE)) % 13 == way % 13 && !taken.test(cell)) cells.add(cell);
            }
            double good = cells.stream().filter(cell -> next(cell, cells) <= FAR).count() / (double) cells.size() + cells.size() / 100.0;
            if (cells.size() < 4 || good <= most) continue;
            most = good;
            best = cells;
        }
        return best;
    }

    /** Steps from one of these cells to the nearest other. */
    public int next(int cell, List<Integer> cells) {
        int[] steps = steps(cell);
        // Somewhere cut off is further than anywhere.
        return cells.stream().filter(c -> c != cell).mapToInt(c -> steps[c] < 0 ? CELLS : steps[c]).min().orElse(0);
    }

    private int farthest(List<Integer> cells) {
        return cells.stream().mapToInt(cell -> next(cell, cells)).max().orElse(0);
    }

    /**
     * Shuts one open tunnel, and opens another if that would cut anything off.
     *
     * @param shut   the open tunnel to shut
     * @param change which other tunnels may be opened
     * @param more   whether to open another even if nothing's cut off, so there are never fewer and fewer
     * @param stops  cells that mustn't end up further than {@link #FAR} from the next of them, or no further than they are already
     * @return the tunnel that was opened, -1 if none was needed, or -2 if it couldn't be done and nothing has changed
     */
    public int swap(int shut, IntPredicate change, boolean more, Random random, List<Integer> stops) {
        if (!open.get(shut)) return -2;
        int far = Math.max(FAR, farthest(stops));
        open.clear(shut);
        boolean whole = whole() && farthest(stops) <= far;
        if (whole && !more) return -1;
        List<Integer> others = new ArrayList<>();
        for (int tunnel = 0; tunnel < TUNNELS; tunnel++) if (tunnel != shut && !open.get(tunnel) && change.test(tunnel)) others.add(tunnel);
        Collections.shuffle(others, random);
        for (int tunnel : others) {
            open.set(tunnel);
            if (whole || whole() && farthest(stops) <= far) return tunnel;
            open.clear(tunnel);
        }
        if (whole) return -1;
        open.set(shut);
        return -2;
    }
}
