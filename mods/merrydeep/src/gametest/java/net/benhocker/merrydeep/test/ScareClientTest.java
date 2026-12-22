package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.MerrydeepClientTest.carrying;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.talkToNan;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.where;

import java.io.IOException;
import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

import net.benhocker.merrydeep.Config;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.Mission;
import net.benhocker.merrydeep.ScareClock;
import net.benhocker.merrydeep.Scares;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.TitleCard;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.client.ScareEffects;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.FeltArmEntity;
import net.benhocker.merrydeep.entity.SetPieceEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;

/** The scares in a real client: when they may and may not come, that they show up, and that they leave nothing behind. */
public class ScareClientTest implements FabricClientGameTest {
    /** Every Merrydeep sound the client has started, in order. */
    private static final List<SoundInstance> HEARD = new CopyOnWriteArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        context.runOnClient(c -> c.getSoundManager().addListener((sound, events, range, loaded) -> {
            if (sound.getIdentifier().getNamespace().equals(Merrydeep.MOD_ID)) HEARD.add(sound);
        }));
        // The file is written with the defaults, and that's what's in use.
        check(Files.exists(Config.path()), "config/merrydeep.json should have been written");
        check(Config.get().equals(new Config(ScareClock.Level.HIGH, 1f, true)), "the defaults should be high, 1.0, true: " + Config.get());

        TestWorldSave save;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            TestServerContext server = world.getServer();
            context.waitTicks(60);
            server.runCommand("gamemode survival @a");
            server.runCommand("merrydeep enable");
            context.waitTicks(140);

            // The letter, opened.
            context.runOnClient(c -> c.player.getInventory().setSelectedSlot(0));
            server.runOnServer(s -> {
                var inventory = player(s).getInventory();
                check(inventory.getItem(0).is(Items.WRITTEN_BOOK), "the letter should be in the first slot");
            });
            context.waitTicks(5);
            context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
            context.waitForScreen(BookViewScreen.class);
            context.waitTicks(5);
            context.takeScreenshot("letter");
            context.setScreen(() -> null);
            context.waitTicks(5);

            // First scare: at least a minute of play after arriving, two at most.
            int left = server.computeOnServer(s -> Scares.clock(player(s)).left());
            check(left >= 1100 && left <= 2400, "the first scare should be one to two minutes off: " + left);

            // The post office is safe, and time there doesn't count.
            context.waitTicks(100);
            check(server.computeOnServer(s -> Scares.clock(player(s)).left()) == left, "the clock should stand still in the post office");
            server.runOnServer(s -> due(s));
            quiet(context, server, 60, "in the post office");

            // Outside with a title card up: nothing. The moment it's gone: something.
            server.runOnServer(s -> {
                TitleCard.show(player(s), "TEST CARD", "please ignore");
                at(s, 20.5, 0.5, -90);
            });
            context.waitTicks(3);
            while (context.computeOnClient(c -> TitleCardHud.showing()) != null) quiet(context, server, 1, "during a title card");
            String first = await(context, server, ScareClock.PATIENCE + 40);
            log("after the card: " + first);
            over(context, server);

            // A menu that doesn't pause the game, before and during a scare.
            context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
            context.waitTicks(5);
            left = server.computeOnServer(s -> Scares.clock(player(s)).left());
            server.runOnServer(s -> due(s));
            quiet(context, server, 60, "in a menu");
            context.setScreen(() -> null);
            String second = await(context, server, ScareClock.PATIENCE + 40);
            check(!second.equals(first), "the same scare twice in a row: " + second);
            context.waitTicks(5);
            context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
            context.waitTicks(4);
            clean(context, server, "opening a menu");
            context.setScreen(() -> null);

            // Left to itself: never the same one twice, and the next is always one to two minutes away.
            String last = second, before2 = first;
            Set<String> played = new HashSet<>();
            for (int i = 0; i < 12; i++) {
                context.waitTicks(5);
                server.runOnServer(s -> {
                    at(s, 8.5, 0.5, -90);
                    due(s);
                });
                String now = await(context, server, ScareClock.PATIENCE + 40);
                check(!now.equals(last) && !now.equals(before2), "one of the last two again: " + now);
                played.add(now);
                before2 = last;
                last = now;
                int next = server.computeOnServer(s -> Scares.clock(player(s)).left());
                check(next >= 1200 - 1 && next <= 2400, "the next scare is " + next + " ticks off");
                over(context, server);
            }

            check(played.size() >= 4, "it should draw on all of them, not just " + played);

            // "Hold for laughs", carrying a pudding, jumping and running the whole time.
            talkToNan(server);
            context.waitTicks(220);   // the title card, and long enough for the chat to fade
            check(carrying(server), "Nan should hand over a pudding");
            server.runOnServer(s -> at(s, 24.5, 0.5, -128));
            context.waitTicks(20);
            HEARD.clear();
            float health = server.computeOnServer(s -> player(s).getHealth());
            server.runCommand("execute as @p run merrydeep scare " + Scares.LAUGHS);
            await(context, server, 40);
            context.waitTicks(3);
            check(context.computeOnClient(c -> ScareEffects.musicCut()), "the music should cut out");
            check(moods(server).contains("FROZEN"), "the Audience should freeze: " + moods(server));
            context.waitTicks(Scares.TURN + 3);
            check(moods(server).contains("STARING"), "the Audience should turn: " + moods(server));
            context.takeScreenshot("scare-laughs-1-staring");
            while (count(server) == 0 && Scares.LAUGHS.equals(running(server))) context.waitTick();
            context.waitTicks(4);
            context.takeScreenshot("scare-laughs-2-face");
            check(count(server) == 1, "one face, right in front of you");
            check(heard("sting.hold_for_laughs") == 1, "the sting should play once");
            check(context.computeOnClient(c -> ScareEffects.lastSting().getVolume()) == 1f, "at the volume in the config");
            context.getInput().holdKeyFor(o -> o.keyJump, 4);
            server.runOnServer(s -> player(s).setSprinting(true));
            context.waitTicks(3);
            server.runOnServer(s -> player(s).setSprinting(false));
            over(context, server);
            clean(context, server, "the scare ending");
            check(carrying(server), "a scare should never cost you the pudding");
            check(server.computeOnServer(s -> player(s).getHealth()) == health, "or any health");

            // "Special delivery", at a mailbox. It gives the pudding back too, and doesn't push.
            // A breather, whatever the small ones had planned.
            HEARD.clear();
            context.waitTicks(100);
            check(HEARD.stream().allMatch(x -> x.getIdentifier().getPath().startsWith("music.")), "nothing should happen right after a scare: " + HEARD);
            server.runOnServer(s -> at(s, 23, -1.2, -140));
            context.waitTicks(20);
            context.takeScreenshot("mailbox");
            String before = server.computeOnServer(s -> where(s));
            server.runCommand("execute as @p run merrydeep scare " + Scares.DELIVERY);
            await(context, server, 40);
            context.waitTicks(9);
            context.takeScreenshot("scare-mailbox-arm");
            check(count(server) == 1, "one arm");
            check(heard("sting.special_delivery") == 1, "the sting should play once");
            over(context, server);
            clean(context, server, "the arm going back in");
            check(server.computeOnServer(s -> where(s)).equals(before), "the arm shouldn't move you");
            check(carrying(server), "the arm shouldn't take the pudding");

            // Nowhere near a mailbox, one turns up.
            server.runOnServer(s -> at(s, 40.5, 0.5, 90));
            context.waitTicks(20);
            server.runCommand("execute as @p run merrydeep scare " + Scares.DELIVERY);
            await(context, server, 40);
            context.waitTicks(9);
            context.takeScreenshot("scare-mailbox-from-nowhere");
            over(context, server);

            newScares(context, server);

            // Flicker: never three times in a second, and none at all with flashing off.
            for (int i = 0; i < 5; i++) {
                int flickers = flickers(context, server);
                check(flickers == 2, "a slip with flashing on should come and go twice, not " + flickers);
                context.waitTicks(3);
            }
            context.takeScreenshot("after-slip");
            config("{\"scare_level\": \"low\", \"scare_volume\": 0.3, \"flashing\": false}");
            check(flickers(context, server) == 1, "with flashing off it should come and go once");
            check(blackouts(context, server) == 1, "without flashing there's one blackout, and it's a slow one");
            server.runCommand("execute as @p run merrydeep scare color_slip");
            for (int i = 0; i < 60 && !context.computeOnClient(c -> ScareEffects.slipped()); i++) context.waitTick();
            context.takeScreenshot("color-slip");
            server.runCommand("execute as @p run merrydeep scare " + Scares.LAUGHS);
            await(context, server, 60);
            left = server.computeOnServer(s -> Scares.clock(player(s)).left());
            check(left >= 8 * 1200 - 1 && left <= 15 * 1200, "low should be every 8 to 15 minutes: " + left);
            while (count(server) == 0 && Scares.LAUGHS.equals(running(server))) context.waitTick();
            context.waitTicks(3);
            check(context.computeOnClient(c -> ScareEffects.lastSting().getVolume()) == 0.3f, "the sting should keep to the limit");

            // Switched off right in the middle: home, and nothing left behind.
            server.runCommand("merrydeep disable");
            context.waitTicks(5);
            clean(context, server, "switching off");
            check(!context.computeOnClient(c -> ScareEffects.slipped() || ScareEffects.musicCut()), "the picture and sound should be back");
            server.runCommand("merrydeep enable");
            context.waitTicks(110);

            // Dying in the middle of one.
            server.runOnServer(s -> at(s, 20.5, 0.5, -90));
            server.runCommand("execute as @p run merrydeep scare " + Scares.LAUGHS);
            await(context, server, 60);
            server.runCommand("kill @a");
            context.waitTicks(5);
            clean(context, server, "dying");
            context.waitTicks(100);
            for (String scare : List.of(Scares.SUN, Scares.BLACKOUT)) {
                server.runOnServer(s -> at(s, 40.5, 0.5, -90));
                play(context, server, scare);
                context.waitTicks(scare.equals(Scares.SUN) ? 10 : 75);
                server.runCommand("kill @a");
                context.waitTicks(5);
                clean(context, server, "dying in " + scare);
                context.waitTicks(100);
            }

            // The laugh track: at you when things are fine, from behind you when they aren't.
            server.runOnServer(s -> at(s, 40.5, 0.5, -90));
            context.waitTicks(10);
            HEARD.clear();
            server.runCommand("execute as @p run merrydeep scare laugh");
            context.waitTicks(20);
            check(heard("laugh") == 1, "a laugh");
            check(Math.abs(behind(context, "laugh")) < 0.3, "should come from all around: " + behind(context, "laugh"));
            server.runOnServer(s -> ShowState.get(s).with(ShowState.get(s).progress().withStep(Mission.JUST_DESSERTS, 5)).save(s));
            server.runCommand("execute as @p run merrydeep scare laugh");
            context.waitTicks(20);
            check(heard("laugh_wrong") == 1, "by the last pudding it should be the wrong laugh");
            check(behind(context, "laugh_wrong") > 1.3, "and right behind you: " + behind(context, "laugh_wrong"));
            for (int i = 0; i < 12; i++) {
                server.runCommand("execute as @p run merrydeep scare creepy");
                context.waitTicks(10);
            }
            long kinds = HEARD.stream().map(x -> x.getIdentifier().getPath()).filter(p -> p.startsWith("creepy.")).distinct().count();
            check(kinds >= 2, "a mix of creepy noises, not " + kinds);

            // Only for cheats.
            server.runOnServer(s -> s.getCommands().performPrefixedCommand(
                    player(s).createCommandSourceStack().withPermission(PermissionSet.NO_PERMISSIONS), "merrydeep scare " + Scares.LAUGHS));
            quiet(context, server, 40, "for a player without cheats");

            // A town from before there were mailboxes gets them, and only where there's room.
            server.runOnServer(s -> {
                for (BlockPos p : Town.MAILBOXES) ShowState.level(s).setBlockAndUpdate(p, Blocks.WATER.defaultBlockState());
                ShowState.level(s).setBlockAndUpdate(Town.MAILBOXES[0], Blocks.STONE.defaultBlockState());
            });

            // Quit in the middle of one.
            server.runCommand("execute as @p run merrydeep scare " + Scares.LAUGHS);
            await(context, server, 60);
        }

        config("{\"scare_level\": \"normal\", \"scare_volume\": 1, \"flashing\": true}", false);
        try (TestSingleplayerContext world = save.open()) {
            TestServerContext server = world.getServer();
            context.waitTicks(100);
            clean(context, server, "quitting");
            check(Config.get().scareLevel() == ScareClock.Level.NORMAL, "the config should be read again on joining");
            String boxes = server.computeOnServer(s -> {
                int mailboxes = 0;
                for (BlockPos p : Town.MAILBOXES) if (ShowState.level(s).getBlockState(p).is(Merrydeep.MAILBOX)) mailboxes++;
                return mailboxes + " " + ShowState.level(s).getBlockState(Town.MAILBOXES[0]).is(Blocks.STONE);
            });
            check(boxes.equals("11 true"), "an older town should get its mailboxes: " + boxes);

            // Quit while the Audience is standing round you.
            server.runOnServer(s -> at(s, 40.5, 0.5, -90));
            play(context, server, Scares.BLACKOUT);
            while (count(server) == 0) context.waitTick();
        }
        try (TestSingleplayerContext world = save.open()) {
            context.waitTicks(100);
            TestServerContext server = world.getServer();
            clean(context, server, "quitting in a ring");

            // The town falls apart, and they still work.
            for (int fuses = 1; fuses <= 4; fuses++) {
                server.runCommand("execute as @p run merrydeep fuses " + fuses);
                server.runCommand("execute as @p run merrydeep letters post");
                context.waitTicks(20);
                for (String scare : Scares.SCARES) {
                    spot(server, scare);
                    context.waitTicks(10);
                    HEARD.clear();
                    play(context, server, scare);
                    if (fuses == 4) {
                        for (int i = 0; i < 300 && heard("sting." + scare) == 0; i++) context.waitTick();
                        context.waitTicks(4);
                        context.takeScreenshot("fuses-4-" + scare);
                    }
                    after(context, server, scare);
                }
            }
        } finally {
            config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
        log("ScareClientTest finished");
    }

    /** Somewhere that scare can happen. */
    private static void spot(TestServerContext server, String scare) {
        server.runOnServer(s -> {
            if (scare.equals(Scares.HOUSE)) at(s, 20.5, 1.5, 165);
            else if (scare.equals(Scares.FULL_HOUSE) || scare.equals(Scares.SANDBAG)) at(s, 94.8, 18.5, -90);
            else at(s, 40.5, 0.5, -90);
        });
    }

    /** The ten that came later, one at a time, still carrying Nan's pudding. */
    private static void newScares(ClientGameTestContext context, TestServerContext server) {
        // None of them where they shouldn't be.
        for (boolean menu : new boolean[] {false, true}) {
            server.runOnServer(s -> at(s, menu ? 40.5 : -8.5, 0.5, -90));
            if (menu) context.setScreen(() -> new InventoryScreen(context.computeOnClient(c -> c.player)));
            context.waitTicks(5);
            for (String scare : Scares.SCARES) {
                server.runCommand("execute as @p run merrydeep scare " + scare);
                quiet(context, server, 8, menu ? "in a menu" : "in the post office");
            }
            server.runOnServer(s -> at(s, 40.5, 0.5, -90));
            context.setScreen(() -> null);
            await(context, server, 60);     // the last one asked for was only waiting
            over(context, server);
        }
        check(carrying(server), "the pudding should still be there");

        // The wrong house, passing the Roller Skate.
        server.runOnServer(s -> at(s, 20.5, 1.5, 165));
        watch(context, server, Scares.HOUSE, "scare-wrong-house", () -> count(server) > 0, 7);

        // The understudy: first far off, then not.
        server.runOnServer(s -> at(s, 40.5, 0.5, -90));
        context.waitTicks(10);
        HEARD.clear();
        play(context, server, Scares.DOUBLE);
        context.waitTicks(12);
        check(count(server) == 1 && twin(server) > 25, "somebody a long way off: " + twin(server));
        context.takeScreenshot("scare-understudy-1-far");
        for (int i = 0; i < 300 && twin(server) > 6; i++) context.waitTick();
        context.takeScreenshot("scare-understudy-2-running");
        for (int i = 0; i < 60 && heard("sting.understudy") == 0; i++) context.waitTick();
        context.waitTicks(3);
        context.takeScreenshot("scare-understudy-3-here");
        check(twin(server) < 2.5, "he should get to arm's length: " + twin(server));
        after(context, server, Scares.DOUBLE);

        // Cut to black.
        int calm = moodCount(server, AudienceEntity.Mood.CALM);
        watch(context, server, Scares.BLACKOUT, "scare-cut-to-black", () -> count(server) >= 5
                && context.computeOnClient(c -> ScareEffects.darkness(0)) == 0, 6);
        check(moodCount(server, AudienceEntity.Mood.CALM) == calm, "the Audience should be back where it was");
        check(blackouts(context, server) == 2, "the lights go out twice");

        // Pudding surprise: out of a real cold one, and out of nowhere.
        server.runOnServer(s -> {
            Town.leaveOldPuddings(ShowState.level(s), 2);
            at(s, 41.5, 2.3, 0);
        });
        int puddings = puddings(server);
        check(puddings > 0, "there should be old puddings by the Alarm Clock");
        watch(context, server, Scares.PUDDING, "scare-pudding", () -> heard("sting.pudding_surprise") > 0, 9);
        check(puddings(server) == puddings, "the puddings themselves shouldn't change");
        server.runOnServer(s -> at(s, 27.5, 0.5, 90));
        watch(context, server, Scares.PUDDING, "scare-pudding-from-nowhere", () -> heard("sting.pudding_surprise") > 0, 9);

        // The sun, hanging straight and hanging by one rope.
        for (boolean slipped : new boolean[] {false, true}) {
            if (slipped) server.runOnServer(s -> Town.hangSun(ShowState.level(s), true, false));
            server.runOnServer(s -> at(s, 55.5, 0.5, -90));
            context.waitTicks(20);
            String sun = sun(server);
            play(context, server, Scares.SUN);
            context.waitTicks(4);
            check(sunSeen(context, server) == 0, "the real sun should be out of sight");
            if (!slipped) context.takeScreenshot("scare-sun-1-gone");
            check(sun(server).equals(sun), "but only for you");
            over(context, server);
            check(sunSeen(context, server) == 2, "and back afterwards");
            watch(context, server, Scares.SUN, slipped ? "scare-sun-slipped" : "scare-sun-2-here", () -> heard("sting.sun_drop") > 0, 5);
            check(sun(server).equals(sun), "the sun should be hanging just as it was");
        }

        // Behind you: nobody, then somebody. Then without looking at all.
        server.runOnServer(s -> at(s, 40.5, 0.5, -90));
        context.waitTicks(10);
        HEARD.clear();
        play(context, server, Scares.BEHIND);
        context.waitTicks(20);
        check(behind(context, "laugh_wrong") > 1, "the laugh should be behind you");
        server.runOnServer(s -> at(s, 40.5, 0.5, 90));
        context.waitTicks(20);
        check(count(server) == 0 && heard("sting.behind_you") == 0, "there should be nobody there");
        server.runOnServer(s -> at(s, 40.5, 0.5, -90));
        for (int i = 0; i < 20 && heard("sting.behind_you") == 0; i++) context.waitTick();
        context.waitTicks(4);
        context.takeScreenshot("scare-behind-you");
        check(count(server) == 1, "until you turn back");
        after(context, server, Scares.BEHIND);
        play(context, server, Scares.BEHIND);
        after(context, server, Scares.BEHIND);

        // The two behind the set only happen there.
        server.runCommand("execute as @p run merrydeep letters post");
        spot(server, Scares.EXIT);
        context.waitTicks(10);
        for (String scare : List.of(Scares.FULL_HOUSE, Scares.SANDBAG)) {
            server.runCommand("execute as @p run merrydeep scare " + scare);
            quiet(context, server, 8, "from behind the set, out on the street");
        }
        spot(server, Scares.FULL_HOUSE);
        await(context, server, 60);
        over(context, server);
        watch(context, server, Scares.FULL_HOUSE, "scare-full-house", () -> heard("sting.full_house") > 0, 6);
        watch(context, server, Scares.SANDBAG, "scare-sandbag", () -> heard("sting.sandbag") > 0, 4);
        spot(server, Scares.EXIT);
        context.waitTicks(20);
        HEARD.clear();
        play(context, server, Scares.EXIT);
        while (count(server) > 0 && nearest(server) > 12) context.waitTick();
        context.takeScreenshot("scare-early-exit-1-running");
        for (int i = 0; i < 100 && heard("sting.early_exit") == 0; i++) context.waitTick();
        context.waitTicks(3);
        context.takeScreenshot("scare-early-exit-2-here");
        check(nearest(server) > 0.8 && nearest(server) < 2.6, "one of them should stop right in front of you: " + nearest(server));
        after(context, server, Scares.EXIT);
        watch(context, server, Scares.CUTOUT, "scare-cutout", () -> heard("sting.cutout") > 0, 11);
        check(carrying(server), "none of them should cost you the pudding");

        // Switched off in the middle of each, late enough for something to be there.
        for (String scare : List.of(Scares.HOUSE, Scares.DOUBLE, Scares.BLACKOUT, Scares.PUDDING, Scares.SUN, Scares.BEHIND, Scares.FULL_HOUSE, Scares.SANDBAG, Scares.EXIT, Scares.CUTOUT)) {
            spot(server, scare);
            play(context, server, scare);
            for (int i = 0; i < 300 && count(server) == 0; i++) context.waitTick();
            context.waitTicks(2);
            check(count(server) > 0, scare + " should have something to clear up");
            server.runCommand("merrydeep disable");
            context.waitTicks(5);
            clean(context, server, "switching off in " + scare);
            check(context.computeOnClient(c -> ScareEffects.darkness(0)) == 0, "the lights should be on");
            server.runCommand("merrydeep enable");
            context.waitTicks(20);
            while (context.computeOnClient(c -> TitleCardHud.showing()) != null) context.waitTick();
            context.waitTicks(10);
        }
        server.runOnServer(s -> at(s, 40.5, 0.5, -90));
        context.waitTicks(5);
    }

    /** Plays one, waits for the moment it's about, takes its picture, and sees it out. */
    private static void watch(ClientGameTestContext context, TestServerContext server, String scare, String picture, BooleanSupplier moment, int later) {
        context.waitTicks(20);
        HEARD.clear();
        String where = server.computeOnServer(s -> where(s));
        play(context, server, scare);
        for (int i = 0; i < 200 && !moment.getAsBoolean(); i++) context.waitTick();
        check(moment.getAsBoolean(), scare + " never got to the point");
        context.waitTicks(later);
        context.takeScreenshot(picture);
        after(context, server, scare);
        check(server.computeOnServer(s -> where(s)).equals(where), scare + " shouldn't move you");
    }

    private static void play(ClientGameTestContext context, TestServerContext server, String scare) {
        server.runCommand("execute as @p run merrydeep scare " + scare);
        for (int i = 0; i < 60 && !scare.equals(running(server)); i++) context.waitTick();
        check(scare.equals(running(server)), scare + " didn't start, " + running(server) + " is on, at " + server.computeOnServer(s -> where(s)));
    }

    private static void after(ClientGameTestContext context, TestServerContext server, String scare) {
        over(context, server);
        clean(context, server, scare);
        check(heard("sting." + scare) == 1, scare + " should have its own sting, once: " + heard("sting." + scare));
        HEARD.clear();
        check(server.computeOnServer(s -> player(s).getHealth()) == 20f, scare + " shouldn't hurt");
    }

    /** How far off the understudy is, or a long way if there isn't one. */
    private static double twin(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.UNDERSTUDY, e -> true).stream()
                .mapToDouble(e -> e.distanceTo(player(s))).min().orElse(999));
    }

    private static double nearest(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE_RING, e -> true).stream()
                .mapToDouble(e -> e.distanceTo(player(s))).min().orElse(999));
    }

    private static int moodCount(TestServerContext server, AudienceEntity.Mood mood) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE, e -> e.getMood() == mood).size());
    }

    private static int puddings(TestServerContext server) {
        return server.computeOnServer(s -> {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(36, Town.FLOOR + 1, 3, 48, Town.FLOOR + 1, 8)) if (ShowState.level(s).getBlockState(p).is(Merrydeep.STALE_PUDDING)) n++;
            return n;
        });
    }

    private static String sun(TestServerContext server) {
        return server.computeOnServer(s -> {
            StringBuilder sun = new StringBuilder();
            for (BlockPos p : Town.sunBlocks(ShowState.level(s))) sun.append(p.toShortString()).append(ShowState.level(s).getBlockState(p));
            return sun.length() + "/" + sun.toString().hashCode();
        });
    }

    /** What the player's own client has where the sun is: 0 only water, 1 some of it, 2 all of it. */
    private static int sunSeen(ClientGameTestContext context, TestServerContext server) {
        List<BlockPos> blocks = server.computeOnServer(s -> Town.sunBlocks(ShowState.level(s)));
        long seen = context.computeOnClient(c -> blocks.stream().filter(p -> !c.level.getBlockState(p).is(Blocks.WATER)).count());
        return seen == 0 ? 0 : seen == blocks.size() ? 2 : 1;
    }

    /** How many times one "Cut to black" darkens the screen. Checks they're a second apart or, without flashing, gradual. */
    private static int blackouts(ClientGameTestContext context, TestServerContext server) {
        play(context, server, Scares.BLACKOUT);
        boolean flashing = Config.get().flashing();
        int times = 0, since = 99;
        float was = 0;
        while (running(server) != null) {
            float now = context.computeOnClient(c -> ScareEffects.darkness(0));
            if (now > 0 && was == 0) {
                times++;
                check(since > 20, "the blackouts are only " + since + " ticks apart");
                since = 0;
            }
            check(flashing || Math.abs(now - was) < 0.15, "the light should change slowly: " + was + " to " + now);
            was = now;
            since++;
            context.waitTick();
        }
        clean(context, server, "blackouts");
        return times;
    }

    // ---------------------------------------------------------------- helpers

    static void config(String json) {
        config(json, true);
    }

    private static void config(String json, boolean load) {
        try {
            Files.writeString(Config.path(), json);
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        if (load) Config.load();
    }

    static void at(MinecraftServer s, double x, double z, float yaw) {
        player(s).teleportTo(ShowState.level(s), x, Town.FLOOR + 1, z, Set.of(), yaw, 0f, true);
    }

    /** Winds this player's clock on until the next scare is due. */
    static void due(MinecraftServer s) {
        ScareClock clock = Scares.clock(player(s));
        clock.advance(clock.left());
    }

    private static String running(TestServerContext server) {
        String running = server.computeOnServer(s -> String.valueOf(Scares.running(player(s))));
        return running.equals("null") ? null : running;
    }

    private static String await(ClientGameTestContext context, TestServerContext server, int ticks) {
        for (int i = 0; i < ticks; i++) {
            String running = running(server);
            if (running != null) return running;
            context.waitTick();
        }
        throw new AssertionError("no scare in " + ticks + " ticks, at " + server.computeOnServer(s -> where(s)));
    }

    private static void quiet(ClientGameTestContext context, TestServerContext server, int ticks, String when) {
        for (int i = 0; i < ticks; i++) {
            check(running(server) == null, "no scares " + when);
            context.waitTick();
        }
    }

    private static void over(ClientGameTestContext context, TestServerContext server) {
        for (int i = 0; i < 450; i++) {
            if (running(server) == null) return;
            context.waitTick();
        }
        throw new AssertionError("the scare never ended");
    }

    /** Everything in town that only a scare puts there. */
    private static int count(TestServerContext server) {
        return server.computeOnServer(s -> {
            ServerLevel town = ShowState.level(s);
            return town.getEntities(EntityTypeTest.forClass(Entity.class), e -> e instanceof FeltArmEntity || e instanceof SetPieceEntity
                    || e instanceof AudienceEntity && e.getType() != Merrydeep.AUDIENCE).size();
        });
    }

    private static String moods(TestServerContext server) {
        return server.computeOnServer(s -> ShowState.level(s).getEntities(Merrydeep.AUDIENCE, e -> true).stream()
                .map(AudienceEntity::getMood).distinct().sorted().toList().toString());
    }

    private static void clean(ClientGameTestContext context, TestServerContext server, String after) {
        context.waitTicks(2);
        String moods = moods(server);
        check(running(server) == null && count(server) == 0 && (moods.equals("[CALM]") || moods.equals("[]")),
                "after " + after + ": running " + running(server) + ", " + count(server) + " left over, " + moods);
    }

    private static long heard(String sound) {
        return HEARD.stream().filter(s -> s.getIdentifier().getPath().equals(sound)).count();
    }

    /** How far behind the player a sound was, in blocks. */
    private static double behind(ClientGameTestContext context, String sound) {
        SoundInstance heard = HEARD.stream().filter(s -> s.getIdentifier().getPath().equals(sound)).findFirst().orElseThrow();
        return context.computeOnClient(c -> new Vec3(heard.getX(), heard.getY(), heard.getZ()).subtract(c.player.getEyePosition())
                .dot(Vec3.directionFromRotation(0, c.player.getYRot())) * -1);
    }

    /** How many times one color slip comes on. It lasts a second. */
    private static int flickers(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("execute as @p run merrydeep scare color_slip");
        int times = 0;
        boolean was = false;
        for (int i = 0; i < 50; i++) {
            boolean now = context.computeOnClient(c -> ScareEffects.slipped());
            if (now && !was) times++;
            was = now;
            context.waitTick();
        }
        return times;
    }
}
