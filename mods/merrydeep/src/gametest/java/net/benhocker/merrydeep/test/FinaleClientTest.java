package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.ErrandClientTest.has;
import static net.benhocker.merrydeep.test.ErrandClientTest.hold;
import static net.benhocker.merrydeep.test.ErrandClientTest.use;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.track;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.view;
import static net.benhocker.merrydeep.test.ScareClientTest.at;

import java.util.List;
import java.util.Set;

import net.benhocker.merrydeep.Finale;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.PearlLampBlock;
import net.benhocker.merrydeep.Rules;
import net.benhocker.merrydeep.Scares;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.client.ScareEffects;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/** The Big Applause from the stage door to the credits, dying in every cue and quitting in the middle of one. */
public class FinaleClientTest implements FabricClientGameTest {
    private static final BlockPos DOOR = new BlockPos(Town.STREET_END, 33, 0), CABLE = new BlockPos(144, 33, 0);
    private static final BlockPos[] SOCKETS = {new BlockPos(128, 33, -10), new BlockPos(128, 33, 10), new BlockPos(135, 33, -8), new BlockPos(135, 33, 8)};
    private static final BlockPos[] DRUMS = {new BlockPos(125, 31, -3), new BlockPos(130, 31, -3), new BlockPos(130, 31, 2), new BlockPos(125, 31, 2)};
    // What Finale.look() says, by place
    private static final int CUE = 0, STAND_BY = 1, FIRST = 2, SECOND = 3, SNIPS = 4, SHELL = 5, METER = 6, DRUM = 7;

    @Override
    public void runTest(ClientGameTestContext context) {
        ScareClientTest.config("{\"scare_level\": \"low\", \"scare_volume\": 1, \"flashing\": true}");
        try {
            TestWorldSave save;
            try (TestSingleplayerContext world = context.worldBuilder().create()) {
                save = world.getWorldSave();
                TestServerContext server = world.getServer();
                ErrandClientTest.arrive(context, server);
                door(context, server);
                laugh(context, server);
                // On to the second cue, and quit in the middle of it.
                standBy(context, server, Finale.CLAP);
                until(context, server, 40, "the drums should start", l -> l[DRUM] >= 0);
                jam(context, server, 2, false);
            }
            try (TestSingleplayerContext world = save.open()) {
                TestServerContext server = world.getServer();
                context.waitTicks(40);      // you're still on the set, so it's already saying "stand by"
                check(phase(server) == Finale.CLAP, "quitting should keep your place");
                int[] look = look(server);
                check(look != null && look[STAND_BY] > 0 && look[FIRST] == 0, "and start the cue again from its warning");
                check(fuses(server) == 2, "with the fuses it needs: " + fuses(server));
                clap(context, server);
                quiet(context, server);
                ending(context, server);
            }
            try (TestSingleplayerContext world = save.open()) {
                TestServerContext server = world.getServer();
                context.waitTicks(100);
                afterwards(context, server);
            }
            log("FinaleClientTest finished");
        } finally {
            ScareClientTest.config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
    }

    private static void door(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("execute as @p run merrydeep fuses 3");
        server.runOnServer(s -> at(s, 87.5, 0.5, -90));
        server.runOnServer(s -> use(s, null, DOOR));
        check(phase(server) == Finale.NOT_YET, "three fuses shouldn't open anything");
        server.runCommand("execute as @p run merrydeep fuses 4");
        context.waitTicks(10);
        server.runOnServer(s -> use(s, null, DOOR));
        context.waitTicks(10);
        check(phase(server) == Finale.LAUGH && server.computeOnServer(s -> ShowState.level(s).getBlockState(DOOR).is(Blocks.WATER)), "four should open the stage door");
        view(context, server, 84, 34, 0.5, -90, 0, "finale-door");
        view(context, server, 93, 42, -20, -68, 10, "clam-outside");
        view(context, server, 99, 35, 0.5, -90, -4, "clam-mouth");
        view(context, server, 113, 40, 0.5, -90, 18, "clam-inside-empty");
        check(look(server) == null, "nothing should start for a spectator");
        server.runCommand("gamemode survival @a");
    }

    private static void laugh(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> at(s, 112.5, 0.5, -90));
        context.waitTicks(25);
        check("THE BIG APPLAUSE".equals(context.computeOnClient(c -> TitleCardHud.showing())), "the finale should have a title card");
        context.takeScreenshot("finale-title");
        check(seated(server) > 15, "the Audience should be in their seats: " + seated(server));
        check(fuses(server) == 4, "you should have four fuses, whatever you've done with them: " + fuses(server));
        standBy(context, server, Finale.LAUGH);
        check(health(server) == 20, "nothing should hurt before the cue");
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        context.waitTicks(20);
        context.takeScreenshot("laugh-1");

        // Moving is safe, as long as it isn't into a light.
        context.getInput().holdKeyFor(o -> o.keyUp, 15);
        check(look(server)[METER] < 25, "moving should keep them happy: " + look(server)[METER]);

        // Standing still isn't.
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        int waited = 0;
        while (health(server) == 20 && ++waited < 150) context.waitTick();
        log("caught after " + waited + " ticks");
        check(waited > 15 && health(server) == 15, "standing still should cost two and a half hearts, not at once: " + waited + ", " + health(server));
        context.takeScreenshot("laugh-2-caught");
        context.waitTicks(12);
        check(health(server) >= 15, "and only once: " + health(server));

        // With real clicks, then dying with one in.
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), 128.5, 32, 7.5, Set.of(), 0f, 0f, true));
        context.waitTicks(3);
        context.getInput().holdKeyFor(o -> o.keyUse, 50);
        log("held right-click: " + java.util.Arrays.toString(look(server)));
        check(look(server)[SECOND] == 5, "holding right-click should jam the socket: " + look(server)[SECOND]);
        context.takeScreenshot("laugh-3-jammed");
        check(fuses(server) == 3, "and use up a fuse");
        die(context, server, Finale.LAUGH, 4);

        jam(context, server, 0, true);
        jam(context, server, 1, true);
        check(phase(server) == Finale.CLAP, "two jammed sockets should bring on the next cue");
    }

    private static void clap(ClientGameTestContext context, TestServerContext server) {
        standBy(context, server, Finale.CLAP);
        server.runOnServer(s -> at(s, 128.5, 0.5, -90));
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), 128.5, 32, 0.5, Set.of(), -90f, 25f, true));
        until(context, server, 40, "a drum should light", l -> l[DRUM] >= 0);
        context.waitTicks(5);
        context.takeScreenshot("clap-1-which-way");
        int[] first = look(server);
        server.runOnServer(s -> {
            BlockPos lit = DRUMS[Finale.look()[DRUM]];
            player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(lit.getX() + 1, 32, lit.getZ() + 1));
        });
        context.waitTicks(Rules.LIT - Rules.FADE);
        check(look(server)[DRUM] == first[DRUM] && server.computeOnServer(s -> ShowState.level(s).getBlockState(DRUMS[first[DRUM]]).is(Merrydeep.FLOOR_DRUM_FADING)), "it should dim before it goes out");
        context.takeScreenshot("clap-1-going-out");
        until(context, server, Rules.LIT, "the drum should go out", l -> l[DRUM] < 0);
        // Too late by a whisker is free. The wrong drum isn't.
        int shell = look(server)[SHELL];
        server.runOnServer(s -> use(s, null, DRUMS[first[DRUM]]));
        check(look(server)[SHELL] >= shell - 1, "just missing it shouldn't cost anything: " + shell + " to " + look(server)[SHELL]);
        until(context, server, 40, "another drum should light", l -> l[DRUM] >= 0);
        server.runOnServer(s -> {
            BlockPos lit = DRUMS[Finale.look()[DRUM]];
            player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(lit.getX() + 1, 32, lit.getZ() + 1));
        });
        context.waitTicks(6);
        context.takeScreenshot("clap-1");
        // Doing nothing brings the shell down, and then them.
        int waited = 0;
        while (health(server) == 20 && ++waited < 2000) {
            context.waitTick();
            if (waited == 1200) context.takeScreenshot("clap-2-closing");
        }
        log("the shell shut after " + waited + " ticks");
        check(waited > 200 && health(server) == 15, "a shut shell should hurt once, and not soon: " + waited);
        jam(context, server, 2, false);
        die(context, server, Finale.CLAP, 2);
        slowly(context, server);

        // On the beat it opens up again; off the beat it doesn't.
        server.runOnServer(s -> at(s, 128.5, 0.5, -90));
        until(context, server, 500, "the shell should be closing", l -> l[SHELL] < 80 && l[DRUM] >= 0);
        int before = look(server)[SHELL];
        beat(context, server);
        check(look(server)[SHELL] > before + 10, "a hit on the beat should open it: " + before + " to " + look(server)[SHELL]);
        until(context, server, 40, "the drum should go out", l -> l[DRUM] < 0);
        context.waitTicks(Rules.GRACE + 2);
        before = look(server)[SHELL];
        server.runOnServer(s -> use(s, null, DRUMS[0]));
        check(look(server)[SHELL] <= before - Rules.OFF_BEAT, "a hit off the beat shouldn't: " + before + " to " + look(server)[SHELL]);
        // With a real punch, from the middle of the stage.
        until(context, server, Rules.BEAT, "another drum should light", l -> l[DRUM] >= 0);
        BlockPos lit = DRUMS[look(server)[DRUM]];
        before = look(server)[SHELL];
        server.runOnServer(s -> {
            double x = lit.getX() + 1 - player(s).getX(), y = lit.getY() + 1 - player(s).getEyeY(), z = lit.getZ() + 1 - player(s).getZ();
            player(s).teleportTo(player(s).level(), player(s).getX(), 32, player(s).getZ(), Set.of(), (float) Math.toDegrees(Math.atan2(z, x)) - 90, (float) -Math.toDegrees(Math.atan2(y, Math.hypot(x, z))), true);
        });
        context.waitTicks(2);
        context.getInput().holdKeyFor(o -> o.keyAttack, 2);
        context.waitTicks(1);
        check(look(server)[SHELL] > before + 8, "punching it from the middle of the stage should count: " + before + " to " + look(server)[SHELL]);
        for (int i = 0; i < 3; i++) beat(context, server);
        jam(context, server, 2, false);
        beat(context, server);
        jam(context, server, 3, false);
        check(phase(server) == Finale.QUIET && fuses(server) == 0, "the last two should bring on QUIET: " + phase(server));
    }

    /** Two seconds late every time, then half a second to turn round, and over there on foot. From the opposite drum, and from the last sockets at a run. */
    private static void slowly(ClientGameTestContext context, TestServerContext server) {
        for (int i = 0; i < 6; i++) {
            boolean run = i >= 3;
            until(context, server, Rules.BEAT, "the last drum should go out", l -> l[DRUM] < 0);
            until(context, server, Rules.BEAT, "a drum should light", l -> l[DRUM] >= 0);
            BlockPos lit = DRUMS[look(server)[DRUM]], far = DRUMS[(look(server)[DRUM] + 2) % 4];
            double x = run ? 135.5 : far.getX() + 1, z = run ? lit.getZ() < 0 ? 6 : -5 : far.getZ() + 1;
            server.runOnServer(s -> player(s).teleportTo(player(s).level(), x, 32, z, Set.of(), -90f, 0f, true));
            context.waitTicks(40);
            server.runOnServer(s -> player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(lit.getX() + 1, 32, lit.getZ() + 1)));
            context.waitTicks(10);
            int before = look(server)[SHELL], walked = 0;
            if (run) context.getInput().holdKey(o -> o.keySprint);
            context.getInput().holdKey(o -> o.keyUp);
            while (++walked < 60 && server.computeOnServer(s -> Math.hypot(player(s).getX() - lit.getX() - 1, player(s).getZ() - lit.getZ() - 1)) > 3.4) context.waitTick();
            context.getInput().releaseKey(o -> o.keyUp);
            if (run) context.getInput().releaseKey(o -> o.keySprint);
            server.runOnServer(s -> player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, new net.minecraft.world.phys.Vec3(lit.getX() + 1, 32, lit.getZ() + 1)));
            context.waitTick();
            context.getInput().holdKeyFor(o -> o.keyAttack, 2);
            context.waitTicks(1);
            log("slowly, " + (run ? "from a socket: " : "from the far drum: ") + walked + " ticks on foot, shell " + before + " to " + look(server)[SHELL]);
            check(look(server)[DRUM] < 0 && look(server)[SHELL] > Math.min(before, 85) + 8, "two seconds late should still be in time: " + java.util.Arrays.toString(look(server)));
        }
        check(health(server) == 20 && look(server)[SHELL] > 75, "and enough to hold the shell: " + look(server)[SHELL]);
    }

    /** Waits for the next drum and hits it. */
    private static void beat(ClientGameTestContext context, TestServerContext server) {
        until(context, server, Rules.BEAT + 10, "a drum should light", l -> l[DRUM] >= 0);
        server.runOnServer(s -> use(s, null, DRUMS[Finale.look()[DRUM]]));
        context.waitTicks(6);
    }

    private static void quiet(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(5);
        check(has(server, Merrydeep.SET_SCISSORS), "without Coco's scissors there should be a spare pair");
        standBy(context, server, Finale.QUIET);
        context.waitTicks(5);
        check(context.computeOnClient(c -> ScareEffects.musicCut()), "it should go quiet");
        server.runCommand("clear @a merrydeep:set_scissors");
        context.waitTicks(25);
        check(has(server, Merrydeep.SET_SCISSORS), "and another if you lose those");

        server.runOnServer(s -> at(s, 130.5, 0.5, -90));
        context.waitTicks(5);
        check(look(server)[METER] == 0, "standing still should be silent");
        float before = health(server);
        context.getInput().holdKeyFor(o -> o.keyUp, 12);
        context.takeScreenshot("quiet-1-heard");
        check(look(server)[METER] > 15 && health(server) == before, "walking should be heard, with time to stop: " + look(server)[METER]);
        die(context, server, Finale.QUIET, 0);

        server.runOnServer(s -> at(s, 130.5, 0.5, -90));
        context.waitTicks(10);
        double from = server.computeOnServer(s -> player(s).getX());
        context.getInput().holdKey(o -> o.keyShift);
        context.getInput().holdKeyFor(o -> o.keyUp, 170);
        context.takeScreenshot("quiet-2-sneaking");
        double to = server.computeOnServer(s -> player(s).getX());
        int[] look = look(server);
        log("sneaked " + (to - from) + " blocks, noise " + look[METER]);
        check(to - from > 6 && look[METER] == 0 && health(server) == 20, "sneaking across the seats should work, silently: " + (to - from) + ", " + look[METER]);
        for (int i = 0; i < 40 && server.computeOnServer(s -> player(s).getX()) < 142; i++) context.getInput().holdKeyFor(o -> o.keyUp, 10);
        check(server.computeOnServer(s -> player(s).getX()) > 141.5, "all the way to the pearl: " + server.computeOnServer(s -> player(s).getX()));
        context.takeScreenshot("quiet-3-pearl");
        // Bare hands won't do it.
        server.runOnServer(s -> {
            var bag = player(s).getInventory();
            int slot = bag.findSlotMatchingItem(new ItemStack(Merrydeep.SET_SCISSORS));
            ItemStack scissors = bag.getItem(slot);
            bag.setItem(slot, ItemStack.EMPTY);
            bag.setItem(20, scissors);
            use(s, null, CABLE);
        });
        check(look(server)[SNIPS] == 0, "the cable should need the scissors");
        server.runOnServer(s -> hold(s, Merrydeep.SET_SCISSORS));
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), 141.9, 32, 0.5, Set.of(), -90f, 0f, true));
        for (int i = 1; i <= 2; i++) {
            context.waitTicks(25);
            server.runOnServer(s -> use(s, null, CABLE));
            check(look(server)[SNIPS] == i, "snip " + i + ": " + look(server)[SNIPS]);
        }
        check(health(server) == 20, "two careful snips shouldn't wake them");
        context.waitTicks(25);
        // The last one with a real click.
        context.getInput().releaseKey(o -> o.keyShift);
        context.getInput().holdKeyFor(o -> o.keyUse, 3);
        context.waitTicks(3);
        check(phase(server) == Finale.OFF_THE_AIR, "the third should end the show: " + phase(server));
    }

    private static void ending(ClientGameTestContext context, TestServerContext server) {
        check(look(server) == null && seated(server) == 0, "the set should be struck");
        check(has(server, Merrydeep.PEARL_LAMP_ITEM), "the pearl should be yours straight away");
        context.waitTicks(80);
        check(server.computeOnServer(s -> Math.abs(player(s).getX() - 30.5) < 1 && health(s) == 20), "you should come round on the street");
        check(context.computeOnClient(c -> ScareEffects.looks()).isEmpty(), "in ordinary light");
        context.waitTicks(30);
        context.takeScreenshot("ending-1-nan");
        for (int i = 0; i < 500 && !"MERRYDEEP".equals(context.computeOnClient(c -> TitleCardHud.showing())); i++) context.waitTick();
        context.waitTicks(30);
        check("MERRYDEEP".equals(context.computeOnClient(c -> TitleCardHud.showing())), "there should be credits");
        context.takeScreenshot("ending-2-credits");
        context.waitTicks(320);
        check(server.computeOnServer(s -> Finale.ending()) == -1 && context.computeOnClient(c -> TitleCardHud.showing()) == null, "and an end to them");
    }

    private static void afterwards(ClientGameTestContext context, TestServerContext server) {
        check(phase(server) == Finale.OFF_THE_AIR && track(context) == Merrydeep.OFF_AIR_MUSIC, "it should stay off the air");
        view(context, server, 4, 35, 0.5, -90, -8, "calm-street");
        view(context, server, 58, 38, 0.5, -90, -14, "calm-sun");
        view(context, server, 30.5, 33.4, 1.6, 0, 5, "calm-nan");
        view(context, server, 38.2, 33.6, -3.8, 180, 6, "calm-coco");
        view(context, server, 51.5, 33.6, 2.8, 0, 14, "calm-thimble");
        view(context, server, 74.5, 33.3, 5.8, 0, 8, "calm-gale");
        view(context, server, 113, 40, 0.5, -90, 18, "calm-clam");
        server.runCommand("gamemode survival @a");
        for (var who : List.of(Merrydeep.COCO, Merrydeep.THIMBLE, Merrydeep.GALE)) ErrandClientTest.talk(server, who);
        MerrydeepClientTest.talkToNan(server);
        check(server.computeOnServer(s -> ShowState.get(s).progress()).active().isEmpty(), "nobody should have an errand for you any more");

        // Nothing jumps out any more, unless you ask it to.
        server.runOnServer(s -> {
            at(s, 40.5, 0.5, -90);
            ScareClientTest.due(s);
        });
        for (int i = 0; i < 200; i++) {
            context.waitTick();
            check(server.computeOnServer(s -> Scares.running(player(s))) == null, "no more scares");
        }
        server.runCommand("execute as @p run merrydeep scare " + Scares.BEHIND);
        context.waitTicks(5);
        check(Scares.BEHIND.equals(server.computeOnServer(s -> Scares.running(player(s)))), "except by request");
        context.waitTicks(260);

        // The pearl: down, on, off, and up again, here and in the ordinary world.
        for (boolean town : new boolean[] {true, false}) {
            if (!town) {
                server.runCommand("merrydeep disable");
                context.waitTicks(40);
            }
            BlockPos at = server.computeOnServer(s -> {
                if (town) at(s, 40.5, 0.5, -90);
                BlockPos ground = player(s).blockPosition().offset(2, -1, 0);
                ServerLevel level = player(s).level();
                if (!town) {
                    level.setBlockAndUpdate(ground, Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(ground.above(), Blocks.AIR.defaultBlockState());
                }
                hold(s, Merrydeep.PEARL_LAMP_ITEM);
                player(s).gameMode.useItemOn(player(s), level, player(s).getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        net.minecraft.world.phys.Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false));
                return ground.above();
            });
            check(server.computeOnServer(s -> player(s).level().getBlockState(at).is(Merrydeep.PEARL_LAMP)), "the pearl should go down");
            if (town) check(server.computeOnServer(s -> !player(s).level().getFluidState(at).isEmpty()), "and not in a pocket of air");
            server.runOnServer(s -> use(s, null, at));
            context.waitTicks(10);
            check(server.computeOnServer(s -> player(s).level().getBlockState(at).getValue(PearlLampBlock.PLAYING)), "it should play");
            server.runOnServer(s -> player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, net.minecraft.world.phys.Vec3.atCenterOf(at)));
            context.waitTicks(10);
            context.takeScreenshot(town ? "pearl-lamp-town" : "pearl-lamp-home");
            server.runOnServer(s -> use(s, null, at));
            check(server.computeOnServer(s -> !player(s).level().getBlockState(at).getValue(PearlLampBlock.PLAYING)), "and stop");
            server.runOnServer(s -> player(s).gameMode.destroyBlock(at));
            for (int i = 0; i < 60 && !has(server, Merrydeep.PEARL_LAMP_ITEM); i++) {
                server.runOnServer(s -> player(s).teleportTo(player(s).level(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, Set.of(), 0f, 0f, true));
                context.waitTick();
            }
            check(has(server, Merrydeep.PEARL_LAMP_ITEM), "and come up again");
        }

        // The command puts the show back on.
        server.runCommand("merrydeep enable");
        context.waitTicks(130);
        server.runCommand("execute as @p run merrydeep finale start");
        context.waitTicks(10);
        check(phase(server) == Finale.LAUGH && track(context) == Merrydeep.MUSIC.get(4), "the finale should be ready to go again");
        check(context.computeOnClient(c -> ScareEffects.looks()).equals(List.of(ScareEffects.EMERGENCY)), "with the emergency lights back on");
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        context.waitTicks(10);
        check(look(server) != null && fuses(server) == 4, "and four fuses");
        // Turning the whole thing off in the middle, and taking the fuses back, both leave it clean.
        server.runCommand("merrydeep disable");
        context.waitTicks(20);
        check(look(server) == null && seated(server) == 0, "switching off should clear the set");
        server.runCommand("merrydeep enable");
        context.waitTicks(130);
        server.runCommand("execute as @p run merrydeep finale finish");
        context.waitTicks(700);
        check(phase(server) == Finale.OFF_THE_AIR, "the command can skip to the end");
        server.runCommand("execute as @p run merrydeep fuses 2");
        context.waitTicks(10);
        check(phase(server) == Finale.NOT_YET && track(context) == Merrydeep.MUSIC.get(2), "and two fuses is two fuses");
        check(server.computeOnServer(s -> !ShowState.level(s).getBlockState(DOOR).is(Blocks.WATER)), "with the wall whole again");
    }

    // ---------------------------------------------------------------- helpers

    private static int[] look(TestServerContext server) {
        return server.computeOnServer(s -> Finale.look());
    }

    private static int phase(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.get(s).finale());
    }

    private static float health(net.minecraft.server.MinecraftServer s) {
        return player(s).getHealth();
    }

    private static float health(TestServerContext server) {
        return server.computeOnServer(s -> health(s));
    }

    private static int fuses(TestServerContext server) {
        return server.computeOnServer(s -> player(s).getInventory().countItem(Merrydeep.BROADCAST_FUSE));
    }

    private static int seated(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE_SEATED, e -> true).size());
    }

    private static void until(ClientGameTestContext context, TestServerContext server, int ticks, String what, java.util.function.Predicate<int[]> done) {
        for (int i = 0; i < ticks; i++) {
            int[] look = look(server);
            if (look != null && done.test(look)) return;
            context.waitTick();
        }
        throw new AssertionError(what + ": " + java.util.Arrays.toString(look(server)));
    }

    /** From wherever you are on the set to the moment the sign changes, unhurt. */
    private static void standBy(ClientGameTestContext context, TestServerContext server, int cue) {
        float before = health(server);
        until(context, server, 10, "cue " + cue + " should be next", l -> l[CUE] == cue && l[STAND_BY] > 0);
        until(context, server, 200, "the sign should change", l -> l[STAND_BY] == 0);
        check(health(server) >= before, "the warning shouldn't hurt");
    }

    /** Stands by a socket and leans on right-click until the fuse is in. */
    private static void jam(ClientGameTestContext context, TestServerContext server, int i, boolean last) {
        BlockPos socket = SOCKETS[i];
        int before = phase(server);
        server.runOnServer(s -> {
            if (last) player(s).setHealth(20);
            player(s).teleportTo(player(s).level(), socket.getX() + 0.5, 32, socket.getZ() + (socket.getZ() > 0 ? -2 : 3), Set.of(), socket.getZ() > 0 ? 0f : 180f, 0f, true);
        });
        for (int t = 0; t < 60 && phase(server) == before && look(server) != null && look(server)[FIRST + i % 2] < 5; t++) {
            server.runOnServer(s -> use(s, null, socket));
            context.waitTick();
        }
        check(phase(server) != before || look(server)[FIRST + i % 2] == 5, "socket " + i + " should jam");
    }

    /** Runs out of health on the set, the hard way, and walks back in. */
    private static void die(ClientGameTestContext context, TestServerContext server, int cue, int wanted) {
        server.runOnServer(s -> player(s).getInventory().setItem(30, new ItemStack(net.minecraft.world.item.Items.DIAMOND, 7)));
        for (int i = 0; i < 1500 && server.computeOnServer(s -> player(s).getX()) > 0; i++) {
            server.runOnServer(s -> player(s).setHealth(1));      // or it grows back while you wait
            if (cue == Finale.QUIET) context.getInput().holdKeyFor(o -> o.keyUp, 1);
            else context.waitTick();
        }
        context.waitTicks(5);
        check(server.computeOnServer(s -> player(s).getX()) < 0 && health(server) == 20, "you should wake up in the post office, whole");
        check(server.computeOnServer(s -> player(s).getInventory().countItem(net.minecraft.world.item.Items.DIAMOND)) == 7, "with everything you had");
        check(look(server) == null && seated(server) == 0 && phase(server) == cue, "and the cue should wait for you: " + phase(server));
        context.waitTicks(110);
        server.runOnServer(s -> at(s, 120.5, 0.5, -90));
        context.waitTicks(3);
        int[] look = look(server);
        check(look[CUE] == cue && look[STAND_BY] > 0 && look[FIRST] == 0 && look[SECOND] == 0 && look[SHELL] == 100, "starting over: " + java.util.Arrays.toString(look));
        check(fuses(server) == wanted, "with " + wanted + " fuses: " + fuses(server));
        standBy(context, server, cue);
    }
}
