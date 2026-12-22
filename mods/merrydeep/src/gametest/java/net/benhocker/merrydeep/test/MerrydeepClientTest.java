package net.benhocker.merrydeep.test;

import java.util.List;

import net.benhocker.merrydeep.JustDesserts;
import net.benhocker.merrydeep.Merrydeep;
import net.benhocker.merrydeep.Mission;
import net.benhocker.merrydeep.ShowState;
import net.benhocker.merrydeep.Town;
import net.benhocker.merrydeep.client.TitleCardHud;
import net.benhocker.merrydeep.client.TownMusic;
import net.benhocker.merrydeep.entity.AudienceEntity;
import net.benhocker.merrydeep.entity.NanEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.entity.EntityTypeTest;

/**
 * Plays episode 0 in a real client: off by default, the switch both ways, the lobby, dying, the
 * whole pudding round, and coming back to a saved world. Screenshots go to
 * build/run/clientGameTest/screenshots.
 */
public class MerrydeepClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        TestWorldSave save;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            save = world.getWorldSave();
            TestServerContext server = world.getServer();
            context.waitTicks(60);

            // Off by default: a new world is left alone.
            String fresh = server.computeOnServer(s -> dim(s) + " on=" + ShowState.get(s).enabled() + " built=" + ShowState.get(s).built()
                    + " items=" + player(s).getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).count());
            log("new world: " + fresh);
            check(fresh.equals("minecraft:overworld on=false built=0 items=0"), "a new world should be untouched: " + fresh);
            check(track(context) == null, "no town music in the Overworld");

            // The pause menu button, clear of every other widget at two window sizes.
            server.runCommand("gamemode survival @a");
            server.runOnServer(s -> player(s).getInventory().add(new ItemStack(Items.DIAMOND, 5)));
            String before = server.computeOnServer(MerrydeepClientTest::where);
            pause(context);
            context.takeScreenshot("pause-menu-off");
            click(context, "Merrydeep: Off");
            context.waitTicks(100);
            String lobby = server.computeOnServer(MerrydeepClientTest::where);
            log("from " + before + " to " + lobby);
            check(lobby.startsWith("merrydeep:merrydeep -13 32 0"), "switching on should put you in the post office: " + lobby);
            check(server.computeOnServer(s -> player(s).getInventory().countItem(Items.WRITTEN_BOOK)) == 1, "the letter should be in your bag");
            check(track(context) == Merrydeep.MUSIC.getFirst(), "the town theme should be playing");
            context.takeScreenshot("post-office");

            // Breathing: ten seconds more under water costs nothing.
            context.waitTicks(200);
            String gills = server.computeOnServer(s -> "health=" + player(s).getHealth() + " wet=" + player(s).isUnderWater()
                    + " short of air=" + (player(s).getMaxAirSupply() - player(s).getAirSupply() > 5)
                    + " effects=" + player(s).getActiveEffects().size());
            log("breathing: " + gills);
            check(gills.equals("health=20.0 wet=true short of air=false effects=0"), "you should breathe in Merrydeep: " + gills);

            // Off again: back to the same spot, gills gone. Then on, for the rest.
            server.runCommand("merrydeep disable");
            context.waitTicks(40);
            String after = server.computeOnServer(MerrydeepClientTest::where);
            check(after.equals(before), "switching off should return you to " + before + ", not " + after);
            check(server.computeOnServer(s -> player(s).getAttributeValue(Attributes.OXYGEN_BONUS)) == 0.0, "the gills should be gone");
            check(track(context) == null, "the music should stop when you leave");
            server.runCommand("merrydeep enable");
            context.waitTicks(100);
            check(server.computeOnServer(s -> player(s).getInventory().countItem(Items.WRITTEN_BOOK)) == 1, "only one letter, ever");

            // Pictures of the place.
            view(context, server, -10.5, 33, 0.5, 90, 5, "post-office-counter");
            view(context, server, 4, 35, 0.5, -90, -8, "main-street");
            view(context, server, 16, 36, 0.5, 90, 0, "post-office-outside");
            view(context, server, 58, 38, 0.5, -90, -18, "sun");
            view(context, server, 45, 75, -34, -20, 45, "town-from-above");
            for (Town.House h : Town.HOUSES) {
                view(context, server, h.x(), 36, h.side() * -7.5, h.side() > 0 ? 0 : 180, -8, "house-" + h.name().toLowerCase().replace(' ', '-'));
            }
            view(context, server, 30.5, 33, 0.2, 0, 3, "nan");
            server.runCommand("gamemode survival @a");
            server.runOnServer(s -> player(s).teleportTo(player(s).level(), 28.5, 32, -1.5, java.util.Set.of(), 180f, 10f, true));
            context.waitTicks(40);
            context.takeScreenshot("audience-waving");

            String people = server.computeOnServer(s -> {
                ServerLevel town = ShowState.level(s);
                return "nan=" + town.getEntities(EntityTypeTest.forClass(NanEntity.class), e -> true).size()
                        + " audience=" + town.getEntities(EntityTypeTest.forClass(AudienceEntity.class), e -> true).size()
                        + " hostile=" + town.getEntities(EntityTypeTest.forClass(Mob.class), e -> e instanceof Enemy).size();
            });
            log("people: " + people);
            check(people.equals("nan=1 audience=8 hostile=0"), "one Nan, eight Audience, nothing hostile: " + people);

            // Nan hands over the first pudding and the title card comes up.
            talkToNan(server);
            check(carrying(server), "Nan should hand over a pudding");
            context.waitTicks(25);
            check("JUST DESSERTS".equals(context.computeOnClient(c -> TitleCardHud.showing())), "the title card should be up");
            context.takeScreenshot("title-card");
            talkToNan(server);
            check(server.computeOnServer(s -> player(s).getInventory().countItem(Merrydeep.WOBBLING_PUDDING)) == 1, "one pudding at a time");
            context.waitTicks(100);
            context.takeScreenshot("carrying");

            // Jumping, sprinting and getting hurt each drop it.
            context.getInput().holdKeyFor(o -> o.keyJump, 4);
            context.waitTicks(5);
            check(!carrying(server), "jumping should drop the pudding");
            talkToNan(server);
            check(carrying(server), "Nan should have another");
            server.runOnServer(s -> player(s).setSprinting(true));
            context.waitTicks(3);
            check(!carrying(server), "sprinting should drop the pudding");
            server.runOnServer(s -> player(s).setSprinting(false));
            talkToNan(server);
            server.runOnServer(s -> player(s).hurtServer(player(s).level(), player(s).damageSources().cactus(), 2));
            check(!carrying(server), "getting hurt should drop the pudding");
            check(server.computeOnServer(s -> delivered(s)) == 0, "a dropped pudding isn't a delivery");

            // Dying: awake in the lobby with everything but the pudding, and no rule changed.
            talkToNan(server);
            server.runCommand("kill @a");
            context.waitTicks(40);
            String woke = server.computeOnServer(s -> where(s) + " diamonds=" + player(s).getInventory().countItem(Items.DIAMOND)
                    + " health=" + player(s).getHealth());
            log("after dying: " + woke);
            check(woke.startsWith("merrydeep:merrydeep -13 32 0") && woke.endsWith("diamonds=5 health=20.0"), "dying should wake you in the lobby with your things: " + woke);
            check(!carrying(server), "the errand restarts, so the pudding is gone");
            context.waitTicks(90);

            // Deliver three, on foot for the last couple of steps.
            for (int i = 0; i < 3; i++) deliver(context, server, i);
            view(context, server, 42.5, 34, -1.5, 0, 10, "old-puddings-3");
        }

        // Quit and come back: still on, still in town, three delivered.
        try (TestSingleplayerContext world = save.open()) {
            TestServerContext server = world.getServer();
            context.waitTicks(100);
            String back = server.computeOnServer(s -> dim(s) + " on=" + ShowState.get(s).enabled() + " delivered=" + delivered(s));
            log("reopened: " + back);
            check(back.equals("merrydeep:merrydeep on=true delivered=3"), "progress should survive leaving the world: " + back);
            check(track(context) == Merrydeep.MUSIC.getFirst(), "the theme should start again");
            check(server.computeOnServer(s -> player(s).getAttributeValue(Attributes.OXYGEN_BONUS)) > 0, "the gills should come back");
            server.runCommand("gamemode survival @a");

            for (int i = 3; i < 6; i++) deliver(context, server, i);
            view(context, server, 72.5, 35, 0.5, 180, 12, "old-puddings-6");
            server.runCommand("gamemode survival @a");
            talkToNan(server);
            context.waitTicks(60);
            String done = server.computeOnServer(s -> "fuse=" + player(s).getInventory().countItem(Merrydeep.BROADCAST_FUSE)
                    + " puddings=" + player(s).getInventory().countItem(Merrydeep.NANS_PUDDING) + " finished=" + ShowState.get(s).progress().isDone(Mission.JUST_DESSERTS));
            log("reward: " + done);
            check(done.equals("fuse=1 puddings=6 finished=true"), "Nan should pay up: " + done);
            check(track(context) == Merrydeep.MUSIC.get(1), "an instrument should be missing now");
            talkToNan(server);
            check(server.computeOnServer(s -> player(s).getInventory().countItem(Merrydeep.BROADCAST_FUSE)) == 1, "only one fuse");
            context.waitTicks(20);
            context.takeScreenshot("nan-after");
            view(context, server, 58, 38, 0.5, -90, -14, "sun-slipped");
            server.runCommand("gamemode survival @a");

            // Nan's pudding heals.
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                p.setHealth(6);
                new ItemStack(Merrydeep.NANS_PUDDING).finishUsingItem(p.level(), p);
            });
            context.waitTicks(120);
            float health = server.computeOnServer(s -> player(s).getHealth());
            check(health > 7, "Nan's pudding should heal: " + health);

            // Off with a half-finished errand elsewhere: outside, dying is ordinary dying.
            server.runCommand("merrydeep disable");
            context.waitTicks(40);
            check(server.computeOnServer(MerrydeepClientTest::dim).equals("minecraft:overworld"), "off should take you home");
            server.runCommand("kill @a");
            context.waitTicks(20);
            check(server.computeOnServer(s -> player(s).isDeadOrDying()), "outside Merrydeep you die as usual");
            // Looked at while dead: you respawn on the same spot and would pick them straight up again.
            check(server.computeOnServer(s -> player(s).getInventory().countItem(Items.DIAMOND)) == 0, "and drop your things as usual");
            context.runOnClient(c -> c.player.respawn());
            context.waitTicks(20);
        }
        log("MerrydeepClientTest finished");
    }

    // ---------------------------------------------------------------- helpers

    static void talkToNan(TestServerContext server) {
        server.runOnServer(s -> {
            ServerPlayer p = player(s);
            NanEntity nan = ShowState.level(s).getEntities(EntityTypeTest.forClass(NanEntity.class), e -> true).getFirst();
            p.teleportTo(p.level(), nan.getX(), Town.FLOOR + 1, nan.getZ() - 3, java.util.Set.of(), 0f, 0f, true);
            p.interactOn(nan, InteractionHand.MAIN_HAND, nan.position());
        });
    }

    private static void deliver(ClientGameTestContext context, TestServerContext server, int i) {
        Town.House house = Town.HOUSES[i];
        talkToNan(server);
        check(carrying(server), "Nan should hand over pudding " + (i + 1));
        // Four blocks from the mat, facing it, then walk.
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), house.x() + 0.5, Town.FLOOR + 1, house.side() + 0.5,
                java.util.Set.of(), house.side() > 0 ? 0f : 180f, 10f, true));
        context.waitTicks(10);
        check(carrying(server), "standing still shouldn't drop or deliver it");
        context.getInput().holdKeyFor(o -> o.keyUp, 40);
        context.waitTicks(5);
        String result = server.computeOnServer(s -> {
            ServerLevel town = ShowState.level(s);
            int old = 0;
            for (BlockPos p : BlockPos.betweenClosed(house.mat().offset(-6, 1, -3), house.mat().offset(6, 1, 3))) {
                if (town.getBlockState(p).is(Merrydeep.STALE_PUDDING)) old++;
            }
            return "delivered=" + delivered(s) + " served=" + town.getBlockState(house.mat().offset(0, 1, house.side())).is(Merrydeep.PUDDING)
                    + " old=" + old;
        });
        log(house.name() + ": " + result);
        check(result.equals("delivered=" + (i + 1) + " served=true old=" + Town.OLD_PUDDINGS[i]), house.name() + " delivery went wrong: " + result);
        check(!carrying(server), "the pudding should be on the doorstep, not on you");
    }

    /** A picture without the HUD, floating as a spectator. */
    static void view(ClientGameTestContext context, TestServerContext server, double x, double y, double z, float yaw, float pitch, String name) {
        server.runCommand("gamemode spectator @a");
        server.runOnServer(s -> player(s).teleportTo(player(s).level(), x, y, z, java.util.Set.of(), yaw, pitch, true));
        context.runOnClient(c -> c.gui.hud.toggle());
        context.waitTicks(40);
        context.takeScreenshot(name);
        context.runOnClient(c -> c.gui.hud.toggle());
    }

    private static void pause(ClientGameTestContext context) {
        context.setScreen(() -> new PauseScreen(true));
        context.waitTicks(5);
        String overlap = context.computeOnClient(c -> {
            List<AbstractWidget> widgets = Screens.getWidgets(c.gui.screen());
            AbstractWidget mine = widgets.stream().filter(w -> w.getMessage().getString().startsWith("Merry")).findFirst().orElse(null);
            if (mine == null) return "no button";
            // The other mods' buttons aren't loaded here; theirs end at y = 96.
            if (mine.getY() < 96) return "the other mods' buttons";
            for (AbstractWidget w : widgets) {
                if (w != mine && mine.getRight() > w.getX() && w.getRight() > mine.getX() && mine.getBottom() > w.getY() && w.getBottom() > mine.getY()) {
                    return w.getMessage().getString();
                }
            }
            return "";
        });
        check(overlap.isEmpty(), "the pause button overlaps: " + overlap);
    }

    private static void click(ClientGameTestContext context, String label) {
        context.runOnClient(c -> {
            for (AbstractWidget w : Screens.getWidgets(c.gui.screen())) {
                if (w.getMessage().getString().equals(label) && w instanceof net.minecraft.client.gui.components.Button b) {
                    b.onPress(null);
                    return;
                }
            }
            throw new AssertionError("no button " + label);
        });
    }

    static SoundEvent track(ClientGameTestContext context) {
        return context.computeOnClient(c -> TownMusic.track());
    }

    private static int delivered(MinecraftServer s) {
        return ShowState.get(s).progress().step(Mission.JUST_DESSERTS);
    }

    static boolean carrying(TestServerContext server) {
        return server.computeOnServer(s -> JustDesserts.carrying(player(s)));
    }

    static ServerPlayer player(MinecraftServer s) {
        return s.getPlayerList().getPlayers().getFirst();
    }

    static String dim(MinecraftServer s) {
        return player(s).level().dimension().identifier().toString();
    }

    static String where(MinecraftServer s) {
        BlockPos p = player(s).blockPosition();
        return dim(s) + " " + p.getX() + " " + p.getY() + " " + p.getZ();
    }

    static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    static void log(String line) {
        System.out.println("[merrydeep-test] " + line);
    }
}
