package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.ErrandClientTest.use;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.view;
import static net.benhocker.merrydeep.test.ScareClientTest.at;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import net.benhocker.merrydeep.Finale;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.Wick;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** The lost letters, Wick, the way behind the set and the emergency door, before the finale and after it. */
public class WickClientTest implements FabricClientGameTest {
    private static final List<String> SAID = new CopyOnWriteArrayList<>();
    private static final BlockPos DOOR = new BlockPos(Town.STREET_END, 33, 0);

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> ClientReceiveMessageEvents.GAME.register((message, overlay) -> SAID.add(message.getString())));
        ScareClientTest.config("{\"scare_level\": \"low\", \"scare_volume\": 1, \"flashing\": true}");
        try {
            TestWorldSave save;
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                save = world.getWorldSave();
                TestServerContext server = world.getServer();
                ErrandClientTest.arrive(context, server);
                check(letters(server) == 5, "five letters should be about: " + letters(server));
                for (int i = 0; i < 5; i++) {
                    BlockPos p = Wick.SPOTS[i];
                    boolean south = p.getZ() > 0;
                    view(context, server, p.getX() + 0.5, p.getY() + 0.8, p.getZ() + (i == 0 ? -2.2 : south ? 3.2 : -2.2), i != 0 && south ? 180 : 0, 30, "letter-" + (i + 1));
                }
                view(context, server, 85, 34, 7.5, -90, 4, "gap");
                server.runCommand("gamemode survival @a");
                post(context, server);
                check(said("wide enough for a letter"), "an empty-handed visit should get a hint");
                for (int i : new int[] {0, 3, 4}) pick(context, server, i);
                check(books(server) == 3 && letters(server) == 2, "three found: " + books(server) + ", " + letters(server));
                read(context);
                post(context, server);
                check(books(server) == 0 && said("(3 of 5)"), "three posted");
                check(wicks(server) == 0, "nobody should come out for three");
            }
            try (TestSingleplayerContext world = save.open()) {
                TestServerContext server = world.getServer();
                context.waitTicks(100);
                check(letters(server) == 2 && wicks(server) == 0, "a reload should keep what's been found: " + letters(server));
                pick(context, server, 1);
                pick(context, server, 2);
                server.runCommand("clear @a minecraft:written_book");        // thrown away, and it doesn't matter
                post(context, server);
                context.waitTicks(10);
                check(wicks(server) == 1 && server.computeOnServer(s -> ShowState.get(s).wick()), "all five should bring Wick out");
                behind(context, server);
                rescued(context, server);
            }
            try (TestSingleplayerContext world = save.open()) {
                TestServerContext server = world.getServer();
                context.waitTicks(100);
                // Afterwards, with a friend.
                check(wicks(server) == 1, "Wick should still be there");
                talk(context, server);
                talk(context, server);
                check(said("switched it off at the wall") || said("came round the back with soup") || said("one lamp out in the street"), "with something new to say: " + SAID);

                // And for somebody who finishes first and finds the letters later.
                server.runCommand("execute as @p run merrydeep letters reset");
                context.waitTicks(10);
                check(wicks(server) == 0 && letters(server) == 5 && server.computeOnServer(s -> ShowState.level(s).getBlockState(Wick.GAP).is(Merrydeep.MAIL_GAP)), "reset should put it all back");
                server.runCommand("execute as @p run merrydeep finale finish");
                until(context, 700, "credits", () -> "MERRYDEEP".equals(context.computeOnClient(c -> TitleCardHud.showing())));
                context.waitTicks(30);
                context.takeScreenshot("credits-without-wick");
                context.waitTicks(320);
                for (int i = 0; i < 5; i++) pick(context, server, i);
                post(context, server);
                context.waitTicks(10);
                check(wicks(server) == 1, "Wick should come out after the finale too");
                SAID.clear();
                talk(context, server);
                check(said("I'm Wick"), "and say hello");
                // The town can fall apart and be mended round it.
                server.runCommand("execute as @p run merrydeep fuses 3");
                context.waitTicks(10);
                server.runCommand("execute as @p run merrydeep fuses 0");
                context.waitTicks(10);
                check(wicks(server) == 1 && server.computeOnServer(s -> ShowState.level(s).getBlockState(Wick.GAP).is(Blocks.WATER)), "mending the town should leave the way in open");
            }
            log("WickClientTest finished");
        } finally {
            ScareClientTest.config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
    }

    private static void behind(ClientGameTestContext context, TestServerContext server) {
        view(context, server, 85, 34, 7.5, -90, 4, "gap-open");
        view(context, server, 92, 37, 6, -40, 14, "behind-the-set");
        server.runCommand("gamemode survival @a");
        // In through the gap on foot, and meet Wick.
        server.runOnServer(s -> at(s, 88.5, 7.5, -90));
        context.waitTicks(5);
        context.getInput().holdKeyFor(o -> o.keyUp, 16);
        check(server.computeOnServer(s -> player(s).getX()) > Wick.WEST, "you should be able to walk in: " + server.computeOnServer(s -> player(s).getX()));
        server.runOnServer(s -> look(s));
        context.waitTicks(20);
        context.takeScreenshot("wick-1-shy");
        SAID.clear();
        talk(context, server);
        check(said("I'm Wick"), "Wick should say hello: " + SAID);
        server.runOnServer(s -> look(s));
        context.waitTicks(10);
        context.takeScreenshot("wick-2-hello");
        double[] w = server.computeOnServer(s -> new double[] {wick(s).getX(), wick(s).getZ()});
        view(context, server, w[0] + 1.5, 32.6, w[1] - 2.2, 34, 26, "wick-portrait");
        server.runCommand("gamemode survival @a");
        // Wick keeps ahead, and the lamps come on.
        for (int z = 10; z <= 24; z += 2) {
            int at = z;
            server.runOnServer(s -> at(s, 93.5, at, 0));
            context.waitTicks(16);
            if (z == 16) context.takeScreenshot("wick-3-lighting-the-way");
        }
        context.waitTicks(40);
        check(server.computeOnServer(s -> wick(s).getZ()) > 27, "Wick should lead you to the emergency door: " + server.computeOnServer(s -> wick(s).getZ()));
        check(server.computeOnServer(s -> ShowState.level(s).getBlockState(new BlockPos(Wick.WEST, Town.FLOOR + 5, 26)).is(Blocks.SEA_LANTERN)), "with all the lamps on");
        SAID.clear();
        talk(context, server);
        check(said("emergency door"), "and tell you what it's for: " + SAID);
        server.runOnServer(s -> at(s, 93.5, 23.5, 0));
        context.waitTicks(30);
        context.takeScreenshot("wick-4-emergency-door");
    }

    private static void rescued(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("execute as @p run merrydeep fuses 4");
        context.waitTicks(10);
        server.runOnServer(s -> use(s, null, DOOR));
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        until(context, 300, "the first cue", () -> server.computeOnServer(s -> Finale.look() != null && Finale.look()[1] == 0));
        SAID.clear();
        until(context, 700, "Wick at the door", () -> {
            server.runOnServer(s -> player(s).setHealth(1));
            return said("Got you!");
        });
        context.waitTicks(1);
        double[] now = server.computeOnServer(s -> new double[] {player(s).getX(), player(s).getHealth(), ShowState.get(s).finale(), Finale.look() == null ? 0 : 1, wick(s).distanceTo(player(s))});
        check(now[0] > 110 && now[0] < 114 && now[1] >= 1 && now[2] == Finale.LAUGH && now[3] == 1, "a rescue should leave you in the clam with the cue running: " + java.util.Arrays.toString(now));
        check(now[4] < 5, "with Wick at the door: " + now[4]);
        server.runOnServer(s -> {
            player(s).setHealth(10);
            look(s);
        });
        context.waitTicks(12);
        context.takeScreenshot("wick-5-rescue");
        context.waitTicks(100);
        check(server.computeOnServer(s -> ShowState.level(s).getBlockState(new BlockPos(111, 33, -6)).is(Merrydeep.EMERGENCY_DOOR)), "the door should shut again");
        // Only once.
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        until(context, 900, "the second time should be the post office", () -> {
            server.runOnServer(s -> player(s).setHealth(1));
            return server.computeOnServer(s -> player(s).getX()) < 0;
        });
        context.waitTicks(110);
        server.runCommand("execute as @p run merrydeep finale finish");
        until(context, 700, "credits", () -> "MERRYDEEP".equals(context.computeOnClient(c -> TitleCardHud.showing())));
        context.waitTicks(30);
        context.takeScreenshot("credits-with-wick");
        context.waitTicks(320);
    }

    // ---------------------------------------------------------------- helpers

    private static PuppetEntity wick(net.minecraft.server.MinecraftServer s) {
        return ShowState.level(s).getEntities(Merrydeep.WICK, e -> true).getFirst();
    }

    private static int wicks(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.WICK, e -> true).size());
    }

    private static void look(net.minecraft.server.MinecraftServer s) {
        player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, wick(s).position().add(0, 1, 0));
    }

    private static void talk(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            PuppetEntity wick = wick(s);
            player(s).teleportTo(player(s).level(), wick.getX(), Town.FLOOR + 1, wick.getZ() - 2, Set.of(), 0f, 0f, true);
            player(s).interactOn(wick, InteractionHand.MAIN_HAND, wick.position());
        });
        context.waitTicks(4);
    }

    /** Right-clicks a letter, where it is. */
    private static void pick(ClientGameTestContext context, TestServerContext server, int i) {
        server.runOnServer(s -> {
            BlockPos p = Wick.SPOTS[i];
            check(ShowState.level(s).getBlockState(p).is(Merrydeep.LOST_LETTER), "letter " + (i + 1) + " should be there");
            player(s).teleportTo(player(s).level(), p.getX() + 0.5, p.getY(), p.getZ() + 0.5, Set.of(), 0f, 60f, true);
            use(s, null, p);
        });
        context.waitTicks(4);
    }

    private static void post(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            at(s, 88.5, 7.5, -90);
            use(s, null, Wick.GAP);
        });
        context.waitTicks(4);
    }

    /** The last one found, opened. */
    private static void read(ClientGameTestContext context) {
        int slot = context.computeOnClient(c -> {
            for (int i = 0; i < 9; i++) if (c.player.getInventory().getItem(i).is(Items.WRITTEN_BOOK) && c.player.getInventory().getItem(i).getHoverName().getString().startsWith("Lost Letter")) return i;
            return -1;
        });
        check(slot >= 0, "a found letter should go in your hotbar");
        context.runOnClient(c -> c.player.getInventory().setSelectedSlot(slot));
        context.waitTicks(3);
        context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
        context.waitTicks(10);
        context.takeScreenshot("letter-open");
        context.setScreen(() -> null);
        context.waitTicks(3);
    }

    private static int books(TestServerContext server) {
        return server.computeOnServer(s -> {
            int n = 0;
            for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) {
                if (player(s).getInventory().getItem(i).getHoverName().getString().startsWith("Lost Letter")) n++;
            }
            return n;
        });
    }

    private static int letters(TestServerContext server) {
        return server.computeOnServer(s -> {
            int n = 0;
            for (BlockPos p : Wick.SPOTS) if (ShowState.level(s).getBlockState(p).is(Merrydeep.LOST_LETTER)) n++;
            return n;
        });
    }

    private static boolean said(String text) {
        return SAID.stream().anyMatch(line -> line.contains(text));
    }

    private static void until(ClientGameTestContext context, int ticks, String what, java.util.function.BooleanSupplier done) {
        for (int i = 0; i < ticks; i++) {
            if (done.getAsBoolean()) return;
            context.waitTick();
        }
        throw new AssertionError(what + ", not in " + ticks + " ticks: " + SAID);
    }
}
