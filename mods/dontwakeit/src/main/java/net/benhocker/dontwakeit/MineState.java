package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** What's saved about the mine: its floors as they are right now. The rest (which room is what) follows from the seed. */
final class MineState {
    private static final Codec<Maze> FLOOR = Codec.LONG.listOf().xmap(
            longs -> new Maze(BitSet.valueOf(longs.stream().mapToLong(Long::longValue).toArray())),
            maze -> java.util.Arrays.stream(maze.tunnels().toLongArray()).boxed().toList());
    private static final Codec<MineState> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("seed").forGetter(s -> s.seed),
            FLOOR.listOf().fieldOf("floors").forGetter(s -> s.floors),
            Codec.BOOL.optionalFieldOf("tools_taken", false).forGetter(s -> s.toolsTaken),
            BlockPos.CODEC.listOf().optionalFieldOf("chests").forGetter(s -> Optional.ofNullable(s.chests))).apply(i, MineState::new));
    static final AttachmentType<MineState> TYPE = AttachmentRegistry.create(DontWakeIt.id("mine"), b -> b.persistent(CODEC));

    final long seed;
    final List<Maze> floors;
    boolean toolsTaken;
    /** Where the chests are. Null in a mine from before there were any. */
    List<BlockPos> chests;
    /** The cell the lift stops at, the same on every floor, and one on each floor that only looks like it. */
    final int lift;
    final int[] fakeLift = new int[Mine.FLOORS];
    /** Where the ladder down from each floor is. It comes out in the same cell on the next. */
    final int[] down = new int[Mine.FLOORS - 1];
    /** Where he died. */
    final int grave;

    private MineState(long seed, List<Maze> floors, boolean toolsTaken, Optional<List<BlockPos>> chests) {
        this.seed = seed;
        this.floors = new ArrayList<>(floors);
        this.toolsTaken = toolsTaken;
        this.chests = chests.orElse(null);
        Random random = new Random(seed);
        lift = pick(random, 0);
        down[0] = pick(random, 4, lift);
        down[1] = pick(random, 4, lift, down[0]);
        grave = pick(random, 5, lift, down[1]);
        for (int floor = 0; floor < Mine.FLOORS; floor++) {
            fakeLift[floor] = floor == 0 ? pick(random, 3, lift, down[0]) : floor == 1 ? pick(random, 3, lift, down[0], down[1]) : pick(random, 3, lift, down[1], grave);
        }
    }

    static MineState dig(long seed) {
        Random random = new Random(seed ^ 41);
        List<Maze> floors = new ArrayList<>();
        for (int i = 0; i < Mine.FLOORS; i++) floors.add(Maze.dig(random, 22));
        return new MineState(seed, floors, false, Optional.empty());
    }

    /** The cells on a floor with a chest in. */
    List<Integer> stops(int floor) {
        return chests == null ? List.of() : chests.stream().filter(pos -> Mine.floor(pos) == floor).map(Mine::cell).toList();
    }

    /** A cell at least this far from the others. With these numbers there's always one. */
    private static int pick(Random random, int far, int... from) {
        while (true) {
            int cell = random.nextInt(Maze.CELLS);
            boolean good = true;
            for (int other : from) if (apart(cell, other) < far) good = false;
            if (good) return cell;
        }
    }

    static int apart(int a, int b) {
        return Math.abs(a % Maze.SIZE - b % Maze.SIZE) + Math.abs(a / Maze.SIZE - b / Maze.SIZE);
    }

    static void register() {}

    void save(ServerLevel mine) {
        mine.setAttached(TYPE, this);
    }
}
