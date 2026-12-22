package net.benhocker.merrydeep.test;

import static net.benhocker.merrydeep.test.MerrydeepClientTest.carrying;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.check;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.log;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.player;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.talkToNan;
import static net.benhocker.merrydeep.test.MerrydeepClientTest.where;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import net.benhocker.merrydeep.Config;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.ScareClock;
import net.benhocker.merrydeep.Scares;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.TitleCard;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.client.ScareEffects;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.FeltArmEntity;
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
            String last = second;
            for (int i = 0; i < 4; i++) {
                context.waitTicks(5);
                server.runOnServer(s -> {
                    at(s, 8.5, 0.5, -90);
                    due(s);
                });
                String now = await(context, server, ScareClock.PATIENCE + 40);
                check(!now.equals(last), "the same scare twice in a row: " + now);
                last = now;
                int next = server.computeOnServer(s -> Scares.clock(player(s)).left());
                check(next >= 1200 - 1 && next <= 2400, "the next scare is " + next + " ticks off");
                over(context, server);
            }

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

            // Flicker: never three times in a second, and none at all with flashing off.
            check(flickers(context, server) == 2, "a slip with flashing on should come and go twice");
            context.takeScreenshot("after-slip");
            config("{\"scare_level\": \"low\", \"scare_volume\": 0.3, \"flashing\": false}");
            check(flickers(context, server) == 1, "with flashing off it should come and go once");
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

            // The laugh track: at you when things are fine, from behind you when they aren't.
            server.runOnServer(s -> at(s, 40.5, 0.5, -90));
            context.waitTicks(10);
            HEARD.clear();
            server.runCommand("execute as @p run merrydeep scare laugh");
            context.waitTicks(20);
            check(heard("laugh") == 1, "a laugh");
            check(Math.abs(behind(context, "laugh")) < 0.3, "should come from all around: " + behind(context, "laugh"));
            server.runOnServer(s -> ShowState.get(s).withDelivered(5).save(s));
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
        } finally {
            config("{\"scare_level\": \"high\", \"scare_volume\": 1, \"flashing\": true}");
        }
    }

    // ---------------------------------------------------------------- helpers

    private static void config(String json) {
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

    private static void at(MinecraftServer s, double x, double z, float yaw) {
        player(s).teleportTo(ShowState.level(s), x, Town.FLOOR + 1, z, Set.of(), yaw, 0f, true);
    }

    /** Winds this player's clock on until the next scare is due. */
    private static void due(MinecraftServer s) {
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
        for (int i = 0; i < 100; i++) {
            if (running(server) == null) return;
            context.waitTick();
        }
        throw new AssertionError("the scare never ended");
    }

    /** Faces and arms in town. */
    private static int count(TestServerContext server) {
        return server.computeOnServer(s -> {
            ServerLevel town = ShowState.level(s);
            return town.getEntities(Merrydeep.AUDIENCE_FACE, e -> true).size() + town.getEntities(EntityTypeTest.forClass(FeltArmEntity.class), e -> true).size();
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
