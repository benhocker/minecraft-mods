package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.impl.client.gametest.world.TestWorldSaveImpl;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * Everything saved has to survive closing the whole game, not just the world: what a world has saved under a name nobody
 * has registered yet is thrown away. So this runs first, opens the world the last run of the game left behind, checks it,
 * and then leaves one for the next run. Run the tests twice for a full check.
 */
public class RestartClientTest implements FabricClientGameTest {
    private static final Path KEPT = Path.of("").toAbsolutePath().getParent().getParent().resolve("restart");
    private static final BlockPos MARK = new BlockPos(3, 77, 3);

    @Override
    public void runTest(ClientGameTestContext context) {
        try {
            if (Files.exists(KEPT.resolve("level.dat"))) {
                String floors = Files.readString(KEPT.resolve("floors.txt"));
                Path save = context.computeOnClient(c -> c.getLevelSource().getBaseDir()).resolve("restarted");
                copy(KEPT, save);
                try (TestSingleplayerContext world = new TestWorldSaveImpl(context, save).open()) {
                    context.waitTicks(20);
                    world.getServer().runOnServer(s -> {
                        HauntState state = state(s);
                        check(state.enabled && state.awake && state.wake >= 345 && state.wake < 380, "the haunting was forgotten: " + state.wake);
                        check(state.signs == 5 && state.marks.contains(MARK), "the signs were forgotten");
                        List<ItemStack> taken = Catch.taken(player(s));
                        check(taken.size() == 1 && taken.getFirst().is(Items.DIAMOND_PICKAXE) && taken.getFirst().getHoverName().getString().equals("Mine"),
                                "what he took was lost: " + taken);
                        check(Mine.in(player(s)) && player(s).hasAttached(Mine.WAY_OUT), "they should still be in the mine, with a way out");
                        check(Mine.state(s).floors.stream().map(f -> f.tunnels().toString()).toList().toString().equals(floors), "the mine should be the way it was left");
                        check(Mine.state(s).toolsTaken, "the tools should still be gone from the chest");
                        Mine.leave(player(s), null);
                        check(player(s).level() == s.overworld(), "the lift should still work");
                    });
                }
                log("RestartClientTest: what the last run of the game saved is all here");
            } else {
                log("RestartClientTest: nothing from an earlier run to check yet; run the tests again");
            }
            Path left;
            String floors;
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                context.waitTicks(40);
                left = world.getWorldSave().getSaveDirectory();
                world.getServer().runOnServer(s -> {
                    Haunt.setEnabled(s, true);
                    HauntState state = state(s);
                    state.awake = true;
                    state.wake = 345;
                    state.signs = 5;
                    state.signIn = state.baitIn = 100000;
                    state.marks.add(MARK);
                    state.quietUntil = Haunt.clock(s) + Haunt.DAY;      // so the mine keeps still
                    state.nextCatch = s.overworld().getGameTime() + Catch.GAP;
                    state.save(s);
                    ItemStack mine = new ItemStack(Items.DIAMOND_PICKAXE);
                    mine.set(DataComponents.CUSTOM_NAME, Component.literal("Mine"));
                    player(s).setAttached(Catch.TAKEN, List.of(mine));
                });
                floors = world.getServer().computeOnServer(s -> {
                    Mine.drag(player(s));
                    MineState mine = Mine.state(s);
                    mine.toolsTaken = true;
                    for (int tunnel = 0; tunnel < Maze.TUNNELS; tunnel++) Mine.shut(Mine.level(s), mine, Mine.TOP, tunnel);
                    return mine.floors.stream().map(f -> f.tunnels().toString()).toList().toString();
                });
                context.waitTicks(20);
            }
            if (Files.exists(KEPT)) delete(KEPT);
            copy(left, KEPT);
            Files.writeString(KEPT.resolve("floors.txt"), floors);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        log("RestartClientTest finished");
    }

    private static void copy(Path from, Path to) throws IOException {
        try (Stream<Path> files = Files.walk(from)) {
            for (Path file : files.toList()) {
                Path at = to.resolve(from.relativize(file).toString());
                if (Files.isDirectory(file)) Files.createDirectories(at);
                else if (!file.endsWith("session.lock")) Files.copy(file, at);
            }
        }
    }

    private static void delete(Path folder) throws IOException {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(file);
        }
    }
}
