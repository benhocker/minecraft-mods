package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.dim;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.track;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.view;
import static net.benhocker.merrydeep.test.ScareClientTest.at;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.Mission;
import net.benhocker.merrydeep.Progress;
import net.benhocker.merrydeep.ScareClock;
import net.benhocker.merrydeep.Scares;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.StoppedClockItem;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.client.ScareEffects;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.PuppetEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;

/** Coco's, Mr. Thimble's and Gale's errands in two different orders, their rewards, and the town coming apart. */
public class ErrandClientTest implements FabricClientGameTest {
    private static final BlockPos[] WIGS = {new BlockPos(4, 33, 7), new BlockPos(61, 33, -8), new BlockPos(86, 33, -9)};

    @Override
    public void runTest(ClientGameTestContext context) {
        ScareClientTest.config("{\"scare_level\": \"low\", \"scare_volume\": 1, \"flashing\": true}");
        try {
            hairThenClocksThenSun(context);
            sunThenClocksThenHair(context);
            log("ErrandClientTest finished");
        } finally {
            ScareClientTest.config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
    }

    /** With everything that can go wrong on the way, and every stage of the town looked at. */
    private static void hairThenClocksThenSun(ClientGameTestContext context) {
        TestWorldSave save;
        Map<BlockPos, BlockState> fresh;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            TestServerContext server = world.getServer();
            arrive(context, server);
            fresh = server.computeOnServer(ErrandClientTest::town);

            view(context, server, 38.5, 34, -0.5, 170, 0, "salon");
            view(context, server, 36.5, 34.5, -8.5, 180, 6, "salon-inside");
            view(context, server, 38.2, 33.6, -3.8, 180, 6, "coco");
            view(context, server, 51.5, 37, -5.5, 0, -8, "clock-shop");
            view(context, server, 51.5, 33.6, 2.8, 0, 14, "thimble");
            view(context, server, 74.5, 35, -2.5, 0, -2, "weather-stage");
            view(context, server, 74.5, 33.3, 5.8, 0, 8, "gale");
            view(context, server, 66, 45, 4, -85, -8, "rigging");
            survive(context, server);

            // Coco first. Nobody else will have you until she's done.
            talk(server, Merrydeep.COCO);
            context.waitTicks(25);
            check(Mission.BIG_HAIR_DAY.title.equals(context.computeOnClient(c -> TitleCardHud.showing())), "Coco's title card should be up");
            context.takeScreenshot("title-card-hair");
            talk(server, Merrydeep.THIMBLE);
            check(progress(server).isActive(Mission.BIG_HAIR_DAY), "one errand at a time: " + progress(server));
            context.waitTicks(100);
            fetch(context, server, 0);
            view(context, server, 2, 34.5, 3.5, -30, 12, "wig-post");     // empty now
            survive(context, server);

            // Dying with a wig in your bag: you still have it, and she still wants it.
            server.runCommand("kill @a");
            context.waitTicks(20);
            check(has(server, Merrydeep.WIG_ITEMS.get(0)) && step(server, Mission.BIG_HAIR_DAY) == 1, "dying shouldn't cost you the wig");
            // Switching off leaves it in town, back on its post.
            server.runCommand("merrydeep disable");
            context.waitTicks(20);
            check(!has(server, Merrydeep.WIG_ITEMS.get(0)), "the wig should stay in Merrydeep");
            server.runCommand("merrydeep enable");
            context.waitTicks(120);
            check(step(server, Mission.BIG_HAIR_DAY) == 0, "and be waiting to be fetched again: " + progress(server));
            fetch(context, server, 0);
            fit(context, server, 1, false);
            fit(context, server, 0, true);
            fetch(context, server, 1);
        }

        // Quit with the second one in hand.
        try (TestSingleplayerContext world = save.open()) {
            TestServerContext server = world.getServer();
            context.waitTicks(100);
            check(has(server, Merrydeep.WIG_ITEMS.get(1)) && step(server, Mission.BIG_HAIR_DAY) == 3, "the errand should survive leaving the world: " + progress(server));
            fit(context, server, 1, true);
            view(context, server, 36.5, 34, -9.5, 180, 8, "customers-stuffing");
            survive(context, server);
            fetch(context, server, 2);

            // She's behind you, but only when you aren't looking.
            server.runOnServer(s -> at(s, 55.5, 0.5, -90));
            context.waitTicks(140);
            double close = customer(server, 2);
            check(close < 3.5 && close > 1, "she should have followed you up the street: " + close);
            server.runOnServer(s -> at(s, 55.5, 0.5, 90));
            context.waitTicks(10);
            context.takeScreenshot("customer-followed");
            double seen = customer(server, 2);
            context.waitTicks(40);
            check(customer(server, 2) == seen, "she shouldn't move while you're looking");
            fit(context, server, 2, true);
            check(server.computeOnServer(s -> puppet(s, Merrydeep.CUSTOMER, 2).position().distanceTo(new Vec3(39.5, 33, -14.5))) < 0.2, "and she should be back in her chair");
            talk(server, Merrydeep.COCO);
            paid(context, server, Mission.BIG_HAIR_DAY, Merrydeep.SET_SCISSORS, 1);
            view(context, server, 58, 38, 0.5, -90, -14, "fuses-1-sun");
            survive(context, server);

            // The scissors cut plywood, and nothing else.
            String cut = server.computeOnServer(s -> {
                BlockPos ply = new BlockPos(Town.STREET_END, 55, 0), paint = new BlockPos(3, 33, 4);
                use(s, Merrydeep.SET_SCISSORS, ply);
                use(s, Merrydeep.SET_SCISSORS, paint);
                String result = ShowState.level(s).getBlockState(ply).is(Blocks.WATER) + " " + ShowState.level(s).getBlockState(paint).is(Blocks.WATER);
                ShowState.level(s).setBlockAndUpdate(ply, Merrydeep.PLYWOOD.defaultBlockState());
                return result;
            });
            check(cut.equals("true false"), "the scissors should cut plywood and only plywood: " + cut);

            clocks(context, server, true);
            talk(server, Merrydeep.THIMBLE);
            paid(context, server, Mission.WRONG_OCLOCK, Merrydeep.STOPPED_CLOCK, 2);
            context.waitTicks(20);
            check(context.computeOnClient(c -> ScareEffects.looks()).equals(List.of(ScareEffects.DRAINED)), "the colors should have drained");
            view(context, server, 4, 35, 0.5, -90, -8, "fuses-2-street");
            survive(context, server);
            crowd(context, server);

            sun(context, server, true);
            talk(server, Merrydeep.GALE);
            paid(context, server, Mission.SUNNY_FOREVER, Merrydeep.SUN_LAMP, 3);
            view(context, server, 4, 35, 0.5, -90, -8, "fuses-3-street");
            view(context, server, 42, 37, -4.5, 0, 0, "fuses-3-house");
            survive(context, server);
            lamp(context, server);

            server.runCommand("execute as @p run merrydeep mission just_desserts finish");
            check(progress(server).fuses() == 4, "that should be all four: " + progress(server));
            context.waitTicks(20);
            check(track(context) == Merrydeep.MUSIC.get(4), "only the marimba should be left");
            check(context.computeOnClient(c -> ScareEffects.looks()).equals(List.of(ScareEffects.EMERGENCY)), "the emergency lights should be on");
            check(server.computeOnServer(s -> ShowState.level(s).getBlockState(new BlockPos(Town.STREET_END, 33, 0)).is(Merrydeep.STAGE_DOOR)), "there should be a stage door");
            server.runOnServer(s -> {
                at(s, 87.5, 0.5, -90);
                use(s, null, new BlockPos(Town.STREET_END, 33, 0));
            });
            check(server.computeOnServer(s -> ShowState.level(s).getBlockState(new BlockPos(Town.STREET_END, 33, 0)).is(Merrydeep.STAGE_DOOR)), "and it should stay shut");
            view(context, server, 4, 35, 0.5, -90, -8, "fuses-4-street");
            view(context, server, 80, 35, 0.5, -90, 0, "fuses-4-stage-door");
            view(context, server, 38.5, 34, -0.5, 170, 0, "fuses-4-salon");
            survive(context, server);
        }

        // Still in ruins next time, and only one of everything.
        try (TestSingleplayerContext world = save.open()) {
            TestServerContext server = world.getServer();
            context.waitTicks(100);
            check(progress(server).fuses() == 4 && track(context) == Merrydeep.MUSIC.get(4), "it should stay that way");
            people(server);

            // Every stage can be taken back, and the first day is exactly the first day.
            for (int fuses : new int[] {2, 3, 1, 4, 0}) {
                server.runCommand("execute as @p run merrydeep fuses " + fuses);
                context.waitTicks(10);
                check(progress(server).fuses() == fuses && track(context) == Merrydeep.MUSIC.get(fuses), "it should be " + fuses + " fuses");
            }
            Map<BlockPos, BlockState> now = server.computeOnServer(ErrandClientTest::town);
            List<String> changed = fresh.keySet().stream().filter(p -> !fresh.get(p).equals(now.get(p))).limit(5).map(p -> p.toShortString() + " " + fresh.get(p) + " is " + now.get(p)).toList();
            check(changed.isEmpty(), "the town should be as good as new: " + changed);

            // Older towns, with only Nan in them, get the rest without anything else changing.
            server.runCommand("merrydeep disable");
            server.runOnServer(s -> {
                ServerLevel town = ShowState.level(s);
                for (PuppetEntity p : puppets(s)) p.discard();
                for (BlockPos p : BlockPos.betweenClosed(30, 32, -20, 42, 44, -6)) town.setBlock(p, Blocks.WATER.defaultBlockState(), 2);
                ShowState state = ShowState.get(s);
                state.with(Progress.NONE.start(Mission.JUST_DESSERTS).withStep(Mission.JUST_DESSERTS, 4)).withBuilt(1).save(s);
            });
            server.runCommand("merrydeep enable");
            context.waitTicks(40);
            people(server);
            check(server.computeOnServer(s -> ShowState.level(s).getBlockState(new BlockPos(36, 40, -13)).is(Merrydeep.FELT.get(net.minecraft.world.item.DyeColor.PINK))
                    || !ShowState.level(s).getBlockState(new BlockPos(36, 39, -13)).is(Blocks.WATER)), "the salon should be there");
            check(progress(server).isActive(Mission.JUST_DESSERTS) && step(server, Mission.JUST_DESSERTS) == 4, "and Nan's round where it was: " + progress(server));
        }
    }

    /** The other way round, straight through, with the ways of stopping halfway that the first go didn't try. */
    private static void sunThenClocksThenHair(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            arrive(context, server);
            sun(context, server, false);
            talk(server, Merrydeep.GALE);
            paid(context, server, Mission.SUNNY_FOREVER, Merrydeep.SUN_LAMP, 1);
            clocks(context, server, false);
            talk(server, Merrydeep.THIMBLE);
            paid(context, server, Mission.WRONG_OCLOCK, Merrydeep.STOPPED_CLOCK, 2);
            talk(server, Merrydeep.COCO);
            context.waitTicks(100);
            for (int i = 0; i < 3; i++) {
                fetch(context, server, i);
                fit(context, server, i, true);
            }
            talk(server, Merrydeep.COCO);
            paid(context, server, Mission.BIG_HAIR_DAY, Merrydeep.SET_SCISSORS, 3);
            check(server.computeOnServer(s -> player(s).getHealth()) == 20f, "none of it should hurt");
        }
    }

    // ---------------------------------------------------------------- Coco

    private static void fetch(ClientGameTestContext context, TestServerContext server, int wig) {
        for (int i = 0; i < 40 && !server.computeOnServer(s -> ShowState.level(s).getBlockState(WIGS[wig]).is(Merrydeep.WIGS.get(wig))); i++) context.waitTick();
        server.runOnServer(s -> at(s, WIGS[wig].getX() + 0.5, WIGS[wig].getZ() + (WIGS[wig].getZ() > 0 ? -2.5 : 3.5), WIGS[wig].getZ() > 0 ? 0 : 180));
        context.waitTicks(15);
        context.takeScreenshot("wig-" + wig);
        server.runOnServer(s -> use(s, null, WIGS[wig]));
        context.waitTicks(12);
        check(has(server, Merrydeep.WIG_ITEMS.get(wig)) && step(server, Mission.BIG_HAIR_DAY) == wig * 2 + 1, "you should have wig " + wig + ": " + progress(server));
        check(server.computeOnServer(s -> ShowState.level(s).getBlockState(WIGS[wig]).is(Blocks.WATER)), "and the post should be empty");
    }

    private static void fit(ClientGameTestContext context, TestServerContext server, int customer, boolean hers) {
        int before = step(server, Mission.BIG_HAIR_DAY);
        server.runOnServer(s -> {
            PuppetEntity puppet = puppet(s, Merrydeep.CUSTOMER, customer);
            player(s).teleportTo(player(s).level(), puppet.getX(), Town.FLOOR + 1, puppet.getZ() + 2, Set.of(), 180f, 0f, true);
            click(s, puppet);
        });
        context.waitTicks(12);
        check(step(server, Mission.BIG_HAIR_DAY) == before + (hers ? 1 : 0), "customer " + customer + " should " + (hers ? "" : "not ") + "take the wig: " + progress(server));
        if (hers) check(server.computeOnServer(s -> puppet(s, Merrydeep.CUSTOMER, customer).getMood() & PuppetEntity.WIG) != 0, "and be wearing it");
    }

    private static double customer(TestServerContext server, int variant) {
        return server.computeOnServer(s -> puppet(s, Merrydeep.CUSTOMER, variant).position().distanceTo(player(s).position()));
    }

    // ---------------------------------------------------------------- Mr. Thimble

    private static void clocks(ClientGameTestContext context, TestServerContext server, boolean look) {
        talk(server, Merrydeep.THIMBLE);
        context.waitTicks(25);
        check(Mission.WRONG_OCLOCK.title.equals(context.computeOnClient(c -> TitleCardHud.showing())), "Mr. Thimble's title card should be up");
        context.waitTicks(80);
        double last = 99;
        for (int caught = 0; caught < 5; caught++) {
            int want = 5 - caught;
            check(server.computeOnServer(s -> all(s, Merrydeep.RUNAWAY_CLOCK).size()) == want, want + " clocks should be loose");
            if (look && caught == 0) {
                server.runOnServer(s -> {
                    PuppetEntity clock = all(s, Merrydeep.RUNAWAY_CLOCK).getFirst();
                    at(s, clock.getX() - 3, 0.5, -90);
                });
                context.waitTicks(4);
                context.takeScreenshot("clock-running");
            }
            if (look && caught == 2) {
                // Off and on again: the ones you've caught stay caught.
                server.runCommand("merrydeep disable");
                context.waitTicks(20);
                server.runCommand("merrydeep enable");
                context.waitTicks(120);
                check(step(server, Mission.WRONG_OCLOCK) == 2, "caught clocks should stay caught: " + progress(server));
            }
            // In the middle of the street, so there's room up it for whoever's coming.
            server.runOnServer(s -> {
                at(s, 30.5, 0.5, -90);
                all(s, Merrydeep.RUNAWAY_CLOCK).getFirst().pose(31, Town.FLOOR + 1, 0.5, 0f);
            });
            for (int i = 0; i < 20 && all(server, Merrydeep.LAST_CARRIER) == 0; i++) context.waitTick();
            check(step(server, Mission.WRONG_OCLOCK) == caught + 1, "walking into a clock should catch it: " + progress(server));
            check(all(server, Merrydeep.LAST_CARRIER) == 1, "and somebody should still be moving");
            context.waitTicks(4);
            check(context.computeOnClient(c -> ScareEffects.musicCut()), "the music should stop");
            check(moods(server).equals("[FROZEN]"), "and so should the Audience: " + moods(server));
            double before = carrier(server);
            context.waitTicks(20);
            if (look) context.takeScreenshot("carrier-" + (caught + 1));
            double after = carrier(server);
            log("carrier " + (caught + 1) + ": " + before + " then " + after);
            check(after < before - 0.3 && before < last, "he should be walking, and nearer than last time: " + last + ", " + before + ", " + after);
            last = before;
            for (int i = 0; i < 80 && all(server, Merrydeep.LAST_CARRIER) > 0; i++) context.waitTick();
            context.waitTicks(3);
            check(moods(server).equals("[CALM]") && all(server, Merrydeep.LAST_CARRIER) == 0, "then it all starts again: " + moods(server));
        }
    }

    private static double carrier(TestServerContext server) {
        return server.computeOnServer(s -> all(s, Merrydeep.LAST_CARRIER).getFirst().position().distanceTo(player(s).position()));
    }

    // ---------------------------------------------------------------- Gale

    private static void sun(ClientGameTestContext context, TestServerContext server, boolean fall) {
        talk(server, Merrydeep.GALE);
        context.waitTicks(25);
        check(Mission.SUNNY_FOREVER.title.equals(context.computeOnClient(c -> TitleCardHud.showing())), "Gale's title card should be up");
        context.waitTicks(85);
        check(server.computeOnServer(s -> player(s).getAttributeValue(Attributes.GRAVITY)) > 0.9, "the weather boots should be on");
        climb(context, server);
        if (fall) {
            server.runOnServer(s -> player(s).teleportTo(player(s).level(), 78.5, 51, 0.5, Set.of(), 90f, 0f, true));
            for (int i = 0; i < 200 && server.computeOnServer(s -> player(s).getY()) > 32.1; i++) context.waitTick();
            check(server.computeOnServer(s -> player(s).getY() < 32.1 && player(s).getHealth() == 20f), "a fall should reach the bottom, and not hurt");
        }
        List<BlockPos> smudges = server.computeOnServer(s -> BlockPos.betweenClosedStream(82, 40, -14, 82, 66, 14)
                .filter(p -> ShowState.level(s).getBlockState(p).is(Merrydeep.SMUDGE)).map(BlockPos::immutable).toList());
        check(smudges.size() == 5, "there should be five smudges: " + smudges);
        for (int i = 0; i < 5; i++) {
            BlockPos smudge = smudges.get(i);
            if (fall && i == 3) {
                // Dying up there costs the climb, not the work.
                server.runCommand("kill @a");
                context.waitTicks(20);
                check(step(server, Mission.SUNNY_FOREVER) == 3, "three rubbed off should stay rubbed off: " + progress(server));
                context.waitTicks(100);
            }
            server.runOnServer(s -> player(s).teleportTo(player(s).level(), 80.8, 51, smudge.getZ() + 0.5, Set.of(), -90f, 0f, true));
            context.waitTicks(8);
            if (i == 0) context.takeScreenshot("smudges");
            double reach = server.computeOnServer(s -> player(s).getEyePosition().distanceTo(Vec3.atCenterOf(smudge)));
            check(reach < 4.5, "the smudge should be in reach from the walkway: " + reach);
            server.runOnServer(s -> use(s, null, smudge));
        }
        // Out it goes.
        context.waitTicks(30);
        check(step(server, Mission.SUNNY_FOREVER) == 5, "the sun should be out: " + progress(server));
        check(server.computeOnServer(s -> player(s).getAttributeValue(Attributes.GRAVITY)) < 0.1, "and the boots off");
        check(server.computeOnServer(s -> player(s).hasEffect(MobEffects.DARKNESS)), "it should be dark");
        check(all(server, Merrydeep.ROPE_THING) == 1, "with something above you");
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), 80.8, 51, 0.5, Set.of(), -90f, -70f, true));
        context.waitTicks(220);
        context.takeScreenshot("rope-thing-above");
        double above = server.computeOnServer(s -> all(s, Merrydeep.ROPE_THING).getFirst().getY() - player(s).getY());
        check(above > 1 && above < 6, "it should have come down after you: " + above);
        if (fall) {
            // Switching off in the dark puts the lights on; it's dark again when you come back.
            server.runCommand("merrydeep disable");
            context.waitTicks(20);
            check(server.computeOnServer(s -> !player(s).hasEffect(MobEffects.DARKNESS)), "the dark should stay in Merrydeep");
            server.runCommand("merrydeep enable");
            context.waitTicks(60);
        } else {
            server.runOnServer(s -> player(s).teleportTo(player(s).level(), 78.5, 34, 0.5, Set.of(), 90f, 0f, true));
            for (int i = 0; i < 200 && server.computeOnServer(s -> all(s, Merrydeep.ROPE_THING).stream().noneMatch(e -> e.getMood() == 1)); i++) context.waitTick();
            context.waitTicks(4);
            context.takeScreenshot("rope-thing-here");
            context.waitTicks(40);
        }
        check(step(server, Mission.SUNNY_FOREVER) == 6 && all(server, Merrydeep.ROPE_THING) == 0, "the sun should be back on: " + progress(server));
        check(server.computeOnServer(s -> !player(s).hasEffect(MobEffects.DARKNESS)), "and the dark gone");
    }

    /** On foot, all the way. */
    private static void climb(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), 81, 32, 10.8, Set.of(), 0f, 0f, true));
        context.waitTicks(5);
        context.takeScreenshot("ladder");
        for (int i = 0; i < 40 && server.computeOnServer(s -> player(s).getY()) < 51; i++) context.getInput().holdKeyFor(o -> o.keyUp, 10);
        double top = server.computeOnServer(s -> player(s).getY());
        check(top >= 51, "you should be able to climb the ladder: " + top);
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), player(s).getX(), player(s).getY(), player(s).getZ(), Set.of(), 180f, 0f, true));
        context.getInput().holdKeyFor(o -> o.keyUp, 25);
        context.waitTicks(10);
        String up = server.computeOnServer(s -> player(s).getY() + " " + player(s).getZ());
        check(server.computeOnServer(s -> Math.abs(player(s).getY() - 51) < 0.1 && player(s).getZ() < 11), "and step off onto the walkway: " + up);
    }

    // ---------------------------------------------------------------- the rest of the town

    /** Two fuses out: they come closer behind your back, stop when you look, and stop for Mr. Thimble's clock. */
    private static void crowd(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(40);
        server.runOnServer(s -> at(s, 47.5, 0.5, -90));       // the nearest is at 39.5, behind you
        double far = audience(server, 39.5);
        context.waitTicks(60);
        double near = audience(server, 39.5);
        check(near < far - 1.5, "the Audience should creep up on you: " + far + " to " + near);
        server.runOnServer(s -> at(s, 47.5, 0.5, 90));
        context.waitTicks(5);
        context.takeScreenshot("audience-crept");
        double seen = audience(server, 39.5);
        context.waitTicks(30);
        check(audience(server, 39.5) == seen, "but not while you're looking");
        server.runOnServer(s -> {
            at(s, 47.5, 0.5, -90);
            hold(s, Merrydeep.STOPPED_CLOCK);
            player(s).gameMode.useItem(player(s), player(s).level(), player(s).getMainHandItem(), InteractionHand.MAIN_HAND);
        });
        check(moods(server).contains("FROZEN"), "the clock should hold them");
        check(server.computeOnServer(s -> player(s).getCooldowns().isOnCooldown(player(s).getMainHandItem())), "and need a rest");
        seen = audience(server, 39.5);
        context.waitTicks(StoppedClockItem.HOLD - 10);
        check(audience(server, 39.5) == seen, "for three seconds");
        context.waitTicks(15);
        check(moods(server).equals("[CALM]"), "and no more: " + moods(server));
        context.waitTicks(200);
        check(server.computeOnServer(s -> player(s).getHealth()) == 20f, "they never hurt you");
        for (AudienceEntity.Mood mood : AudienceEntity.Mood.values()) if (mood != AudienceEntity.Mood.CALM) check(!moods(server).contains(mood.name()), "all calm");
    }

    private static void lamp(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            at(s, 47.5, 0.5, -90);
            hold(s, Merrydeep.STOPPED_CLOCK);
        });
        context.waitTicks(150);
        double near = nearest(server);
        server.runOnServer(s -> hold(s, Merrydeep.SUN_LAMP));
        context.waitTicks(120);
        double away = nearest(server);
        log("lamp: " + near + " to " + away);
        check(near < 5 && away > near + 2, "they should back away from the lamp: " + near + " to " + away);
    }

    private static double nearest(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE, e -> true).stream().mapToDouble(e -> e.distanceTo(player(s))).min().orElse(99));
    }

    /** How far off the one of the Audience is who is closest to a spot on the street. */
    private static double audience(TestServerContext server, double x) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE, e -> e.getX() > x - 2 && e.getX() < 47.5).stream()
                .mapToDouble(e -> e.position().subtract(player(s).position()).horizontalDistance()).min().orElse(99));
    }

    private static void paid(ClientGameTestContext context, TestServerContext server, Mission mission, Item reward, int fuses) {
        context.waitTicks(5);
        Progress p = progress(server);
        check(p.isDone(mission) && p.active().isEmpty() && p.fuses() == fuses, mission.id + " should be done: " + p);
        check(server.computeOnServer(s -> player(s).getInventory().countItem(Merrydeep.BROADCAST_FUSE)) == fuses && has(server, reward), "and paid for");
        check(server.computeOnServer(s -> ShowState.get(s).decay()) == fuses, "and the town should be " + fuses + " stages worse");
        check(track(context) == Merrydeep.MUSIC.get(fuses), "with " + fuses + " instruments missing");
        check(moods(server).equals("[CALM]"), "and nobody left staring: " + moods(server));
    }

    private static void people(TestServerContext server) {
        String who = server.computeOnServer(s -> "coco=" + all(s, Merrydeep.COCO).size() + " thimble=" + all(s, Merrydeep.THIMBLE).size() + " gale=" + all(s, Merrydeep.GALE).size()
                + " customers=" + all(s, Merrydeep.CUSTOMER).size() + " others=" + (puppets(s).size() - 6));
        check(who.equals("coco=1 thimble=1 gale=1 customers=3 others=0"), "one of each: " + who);
    }

    // ---------------------------------------------------------------- helpers

    private static void arrive(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(60);
        server.runCommand("gamemode survival @a");
        server.runCommand("merrydeep enable");
        context.waitTicks(120);
        check(server.computeOnServer(s -> dim(s)).equals("merrydeep:merrydeep"), "you should be in Merrydeep");
        people(server);
    }

    /** Back from taking pictures, and with no scare about to butt in. */
    private static void survive(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("gamemode survival @a");
        server.runOnServer(s -> {
            at(s, 40.5, 0.5, -90);
            Scares.clock(player(s)).restart(ScareClock.Level.LOW, Scares.LAUGHS);
        });
        context.waitTicks(5);
    }

    private static void talk(TestServerContext server, EntityType<PuppetEntity> who) {
        server.runOnServer(s -> {
            PuppetEntity puppet = all(s, who).getFirst();
            double toStreet = puppet.getZ() > 0 ? -2 : 2;
            player(s).teleportTo(player(s).level(), puppet.getX(), Town.FLOOR + 1, puppet.getZ() + toStreet, Set.of(), toStreet < 0 ? 0f : 180f, 0f, true);
            click(s, puppet);
        });
    }

    /** The way the game does it: events first, then the click itself. */
    private static void click(MinecraftServer s, PuppetEntity puppet) {
        ServerPlayer p = player(s);
        if (UseEntityCallback.EVENT.invoker().interact(p, p.level(), InteractionHand.MAIN_HAND, puppet, new EntityHitResult(puppet)) == InteractionResult.PASS) {
            p.interactOn(puppet, InteractionHand.MAIN_HAND, puppet.position());
        }
    }

    /** Right-clicks a block, with an item from their bag or with nothing in particular. */
    private static void use(MinecraftServer s, Item item, BlockPos pos) {
        ServerPlayer p = player(s);
        if (item != null) hold(s, item);
        p.gameMode.useItemOn(p, p.level(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.WEST, pos, false));
    }

    private static void hold(MinecraftServer s, Item item) {
        ServerPlayer p = player(s);
        int slot = p.getInventory().findSlotMatchingItem(new ItemStack(item));
        check(slot >= 0, "you should have " + item);
        ItemStack stack = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, p.getMainHandItem());
        p.setItemInHand(InteractionHand.MAIN_HAND, stack);
    }

    private static boolean has(TestServerContext server, Item item) {
        return server.computeOnServer(s -> player(s).getInventory().countItem(item)) > 0;
    }

    private static Progress progress(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.get(s).progress());
    }

    private static int step(TestServerContext server, Mission m) {
        return progress(server).step(m);
    }

    private static List<PuppetEntity> all(MinecraftServer s, EntityType<PuppetEntity> type) {
        return ShowState.level(s).getEntities(type, e -> e.isAlive()).stream().map(e -> (PuppetEntity) e).toList();
    }

    private static int all(TestServerContext server, EntityType<PuppetEntity> type) {
        return server.computeOnServer(s -> all(s, type).size());
    }

    private static List<PuppetEntity> puppets(MinecraftServer s) {
        return List.copyOf(ShowState.level(s).getEntities(net.minecraft.world.level.entity.EntityTypeTest.forClass(PuppetEntity.class), e -> true));
    }

    private static PuppetEntity puppet(MinecraftServer s, EntityType<PuppetEntity> type, int variant) {
        return all(s, type).stream().filter(p -> p.getVariant() == variant).findFirst().orElseThrow();
    }

    private static String moods(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE, e -> true).stream()
                .map(AudienceEntity::getMood).distinct().sorted().toList().toString());
    }

    /** Every block of the set, apart from the water. */
    private static Map<BlockPos, BlockState> town(MinecraftServer s) {
        Map<BlockPos, BlockState> town = new HashMap<>();
        ServerLevel level = ShowState.level(s);
        for (BlockPos p : BlockPos.betweenClosed(-20, Town.FLOOR, -37, Town.STREET_END + 13, Town.FLOOR + 42, 37)) {
            BlockState state = level.getBlockState(p);
            town.put(p.immutable(), state);
        }
        return town;
    }
}
