package net.benhocker.dontwakeit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.BitSet;
import java.util.Random;

import org.junit.jupiter.api.Test;

class MazeTest {
    @Test
    void tunnelsJoinNeighbors() {
        for (int cell = 0; cell < Maze.CELLS; cell++) {
            for (int tunnel : Maze.tunnels(cell)) {
                int next = Maze.other(tunnel, cell);
                assertEquals(tunnel, Maze.between(cell, next));
                assertEquals(1, Math.abs(cell % Maze.SIZE - next % Maze.SIZE) + Math.abs(cell / Maze.SIZE - next / Maze.SIZE));
            }
        }
    }

    /** A chest every 50 to 70 blocks, with ten blocks to a step, and it stays that way. */
    @Test
    void chestsStayEvenlySpread() {
        int far = 0, all = 0;
        for (int seed = 0; seed < 60; seed++) {
            Random random = new Random(seed);
            Maze maze = Maze.dig(random, 22);
            java.util.Set<Integer> taken = java.util.Set.of(random.nextInt(20), 20 + random.nextInt(20), 40 + random.nextInt(20), 60 + random.nextInt(21));
            java.util.List<Integer> stops = maze.spread(taken::contains);
            assertTrue(stops.size() >= 4 && stops.stream().noneMatch(taken::contains), "stops: " + stops);
            int[] first = stops.stream().mapToInt(stop -> maze.next(stop, stops)).toArray();
            int worst = Math.max(Maze.FAR, java.util.Arrays.stream(first).max().getAsInt()), swaps = 0;
            for (int i = 0; i < 300; i++) {
                if (maze.swap(random.nextInt(Maze.TUNNELS), t -> true, true, random, stops) != -2) swaps++;
                assertTrue(maze.whole());
                for (int stop : stops) {
                    int next = maze.next(stop, stops);
                    assertTrue(next >= 5 && next <= worst, "from " + stop + " the next is " + next);
                }
            }
            assertTrue(swaps > 100, "only " + swaps + " swaps");
            for (int next : first) if (next > Maze.FAR) far++;
            all += first.length;
        }
        assertTrue(far * 50 < all, far + " of " + all + " start out too far from the next");
    }

    /** However often it changes, and however little of it may change, there's always a way to everywhere. */
    @Test
    void neverCutsAnythingOff() {
        for (int seed = 0; seed < 40; seed++) {
            Random random = new Random(seed);
            Maze maze = Maze.dig(random, 20);
            assertTrue(maze.whole());
            int most = 0, least = Maze.TUNNELS, swaps = 0;
            for (int i = 0; i < 2000; i++) {
                int shut = random.nextInt(Maze.TUNNELS), near = random.nextInt(Maze.TUNNELS), reach = 5 + random.nextInt(60);
                BitSet before = (BitSet) maze.tunnels().clone();
                int opened = maze.swap(shut, t -> Math.abs(t - near) < reach, true, random, java.util.List.of());
                assertTrue(maze.whole());
                if (opened == -2) assertEquals(before, maze.tunnels());
                else swaps++;
                if (opened >= 0) assertTrue(Math.abs(opened - near) < reach && maze.isOpen(opened) && !maze.isOpen(shut));
                most = Math.max(most, maze.tunnels().cardinality());
                least = Math.min(least, maze.tunnels().cardinality());
            }
            assertTrue(swaps > 200, "only " + swaps + " swaps");
            assertTrue(least >= Maze.CELLS - 1 && most <= Maze.CELLS + 25, least + " to " + most);
        }
    }
}
