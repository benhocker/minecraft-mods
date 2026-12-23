package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.house;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;

/** Counts what happens to somebody who stands in front of their house for half an hour, and in the mine for ten minutes, at each pace. */
public class PaceClientTest implements FabricClientGameTest {
    private static final int HALF_HOUR = 36000, TEN_MINUTES = 12000, ROUNDS = 5;
    /** What isn't something happening to you: the bait turning up counts, somebody coming along to help doesn't. */
    private static final List<String> NOT = List.of("helper", "catch");

    /** What happened when, in ticks. */
    private record Seen(Map<String, Integer> counts, List<Integer> at, List<Integer> hunts, List<Integer> catches) {
        int longest(int end) {
            int longest = 0, before = 0;
            for (int time : at) {
                longest = Math.max(longest, time - before);
                before = time;
            }
            return Math.max(longest, end - before);
        }
    }

    @Override
    public void runTest(ClientGameTestContext context) {
        Map<Pace, List<Seen>> above = new TreeMap<>(), below = new TreeMap<>();
        for (Pace pace : Pace.values()) {
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                TestServerContext server = world.getServer();
                context.waitTicks(40);
                for (String line : new String[] {"gamemode survival @a", "gamerule spawn_mobs false", "gamerule advance_time true", "difficulty peaceful", "time set 1000"}) server.runCommand(line);
                server.runOnServer(s -> {
                    Config.setPace(pace, false);
                    BlockPos corner = player(s).blockPosition().offset(-4, -1, -13);
                    house(player(s).level(), corner);
                    player(s).getInventory().add(new net.minecraft.world.item.ItemStack(Items.DIAMOND, 7));
                    // Waits left over from the slow pace, as in a world somebody's been playing.
                    Haunt.setEnabled(s, true);
                    state(s).nextCatch = s.overworld().getGameTime() + 2 * Haunt.DAY;
                    HelpState.get(s).next = 60000;
                });
                Seen bait = watch(context, server, 4800, false);
                log(pace + " before anything's touched, 4 minutes: " + bait.counts);
                check(bait.counts.keySet().stream().allMatch("bait"::equals), "only bait until it's woken: " + bait.counts);
                check((pace == Pace.ACTION) == bait.counts.containsKey("bait"), "bait within four minutes, only at the quicker pace");
                for (int round = 0; round < ROUNDS; round++) {
                    server.runOnServer(s -> {
                        state(s).awake = false;
                        state(s).signs = state(s).wake = 0;
                        state(s).rolledNight = state(s).huntAt = -1;
                        state(s).nextCatch = 0;
                        Haunt.rouse(player(s));
                    });
                    server.runCommand("time set 1000");
                    // Nothing's sprung on anybody with a screen up, and the one for coming back from the mine is, for a bit.
                    context.waitFor(c -> c.gui.screen() == null);
                    context.waitTicks(5);
                    Seen half = watch(context, server, HALF_HOUR, false);
                    above.computeIfAbsent(pace, p -> new ArrayList<>()).add(half);
                    log(pace + " above ground, 30 minutes: " + half.counts + ", longest wait " + half.longest(HALF_HOUR) / 20 + " s, hunts at " + seconds(half.hunts) + ", catches at " + seconds(half.catches));
                    server.runOnServer(s -> {
                        Hunt.clear(s);
                        Mine.enter(player(s));
                        state(s).nextCatch = 0;
                    });
                    Seen mine = watch(context, server, TEN_MINUTES, true);
                    below.computeIfAbsent(pace, p -> new ArrayList<>()).add(mine);
                    log(pace + " in the mine, 10 minutes: " + mine.counts + ", longest wait " + mine.longest(TEN_MINUTES) / 20 + " s, hunts at " + seconds(mine.hunts) + ", catches at " + seconds(mine.catches));
                    server.runOnServer(s -> {
                        Hunt.clear(s);
                        Mine.leave(player(s), null);
                    });
                }
                server.runOnServer(s -> Haunt.setEnabled(s, false));
            } finally {
                Config.setPace(Config.DEFAULT.pace(), false);
            }
        }
        for (Pace pace : Pace.values()) log(String.format(java.util.Locale.ROOT, "%s, on average: above ground %.1f in 30 minutes, %.1f of them hunts; in the mine %.1f in 10 minutes, %.1f of them hunts", pace,
                average(above.get(pace), false), average(above.get(pace), true), average(below.get(pace), false), average(below.get(pace), true)));
        check(average(above.get(Pace.ACTION), false) >= 9 && average(above.get(Pace.ACTION), false) <= 18, "something every two to four minutes");
        check(average(above.get(Pace.ACTION), false) >= 1.7 * average(above.get(Pace.SLOW), false), "a good deal more than the slow pace");
        check(average(above.get(Pace.ACTION), true) >= 0.4, "he should come most nights, and there's one in each half hour");
        check(average(below.get(Pace.ACTION), false) >= 6, "about once a minute in the mine");
        for (Seen fast : above.get(Pace.ACTION)) {
            check(fast.at.getFirst() <= 2400, "the first within two minutes: " + fast.at.getFirst());
            check(fast.longest(HALF_HOUR) <= 20 * 60 * 6, "never six minutes of nothing");
            for (int i = 1; i < fast.catches.size(); i++) check(fast.catches.get(i) - fast.catches.get(i - 1) > 13000, "not two catches close together above ground");
        }
        for (Seen mine : below.get(Pace.ACTION)) for (int i = 1; i < mine.catches.size(); i++) check(mine.catches.get(i) - mine.catches.get(i - 1) > Pace.ACTION.rest, "nor straight after one another in the mine");
        log("PaceClientTest finished");
    }

    private static double average(List<Seen> rounds, boolean hunts) {
        return rounds.stream().mapToInt(r -> (hunts ? r.hunts : r.at).size()).average().orElse(0);
    }

    private static List<Integer> seconds(List<Integer> ticks) {
        return ticks.stream().map(t -> t / 20).toList();
    }

    /** The server's whole tick, as fast as it can go: the test's own can't go faster than the game is played. */
    private static void tick(MinecraftServer server) {
        try {
            var tick = MinecraftServer.class.getDeclaredMethod("tickServer", java.util.function.BooleanSupplier.class);
            tick.setAccessible(true);
            tick.invoke(server, (java.util.function.BooleanSupplier) () -> true);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    /** Stands there. Whoever's caught is brought back to where they were, or left in the mine if that's where this is. */
    private static Seen watch(ClientGameTestContext context, TestServerContext server, int ticks, boolean mine) {
        Seen seen = new Seen(new TreeMap<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        Map<String, Integer> before = server.computeOnServer(s -> new TreeMap<String, Integer>(Haunt.COUNTS));
        int from = server.computeOnServer(MinecraftServer::getTickCount), now = 0;
        while (now < ticks) {
            if (now % 500 < 5) context.waitTick();       // the game on the other end has to keep up
            now = server.computeOnServer(s -> {
                for (int i = 0; i < 5; i++) tick(s);
                int time = s.getTickCount() - from;
                ServerPlayer player = player(s);
                Haunt.COUNTS.forEach((what, count) -> {
                    int more = count - before.getOrDefault(what, 0);
                    if (more == 0) return;
                    before.put(what, count);
                    seen.counts.merge(what, more, Integer::sum);
                    if (!NOT.contains(what)) seen.at.add(time);
                    if (what.equals("hunt")) seen.hunts.add(time);
                    if (what.equals("catch")) seen.catches.add(time);
                });
                if (!mine && Mine.in(player)) Mine.leave(player, null);
                // Looks about, or nothing could ever be put where they aren't looking.
                if (time % 400 < 5) goTo(s, player.getX(), player.getY(), player.getZ(), player.getRandom().nextInt(360), 0);
                return time;
            });
        }
        return seen;
    }
}
