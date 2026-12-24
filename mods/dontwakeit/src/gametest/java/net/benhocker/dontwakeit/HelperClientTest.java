package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.count;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.List;

import net.benhocker.dontwakeit.Answers.Ask;
import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.dialog.DialogScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** The helpers: following, staying, fighting, carrying, what they say, the one that isn't, and never losing what they hold. */
public class HelperClientTest implements FabricClientGameTest {
    private static final List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> heard.add(message.getString()));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            run(context, world.getServer());
        }
        log("HelperClientTest finished");
    }

    private static Member member(MinecraftServer server, int who) {
        return HelpState.get(server).member(who);
    }

    private static boolean here(MinecraftServer server, int who) {
        Member member = member(server, who);
        return member != null && member.body != null && !member.body.isRemoved();
    }

    private static void run(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(40);
        server.runCommand("gamemode survival @a");
        server.runCommand("gamerule spawn_mobs false");
        server.runCommand("time set 1000");
        BlockPos start = server.computeOnServer(s -> player(s).blockPosition());
        server.runOnServer(s -> {
            Haunt.setEnabled(s, true);
            state(s).awake = true;
            state(s).signIn = state(s).baitIn = 1000000;
            HelpState.get(s).next = 40;
        });
        until(context, server, 200, "the first to turn up by themselves", s -> here(s, 0));
        until(context, server, 300, "them to come over", s -> member(s, 0).body.distanceTo(player(s)) < 6);
        server.runOnServer(s -> {
            check(HelpState.get(s).fake < 0, "the first is always real");
            check(member(s, 0).body.getMainHandItem().is(Items.STONE_SWORD), "with a sword in their hand");
            face(s, member(s, 0).body);
        });
        context.waitTicks(80);
        server.runOnServer(s -> face(s, member(s, 0).body));
        context.waitTicks(5);
        context.takeScreenshot("helper-hello");

        // Following, on foot and when it's too far to walk; and staying.
        server.runOnServer(s -> goTo(s, start.getX() + 18.5, start.getY(), start.getZ() + 0.5, 0, 0));
        log("caught up on foot in " + until(context, server, 200, "them to follow", s -> member(s, 0).body.distanceTo(player(s)) < 6) + " ticks");
        server.runOnServer(s -> goTo(s, start.getX() + 90.5, start.getY(), start.getZ() + 0.5, 0, 0));
        until(context, server, 300, "them to follow a long way", s -> here(s, 0) && member(s, 0).body.distanceTo(player(s)) < 8);
        BlockPos stay = server.computeOnServer(s -> {
            check(Helpers.told(player(s), 0, "wait"), "they should be listening");
            return member(s, 0).body.blockPosition();
        });
        server.runOnServer(s -> goTo(s, start.getX() + 60.5, start.getY(), start.getZ() + 0.5, 0, 0));
        context.waitTicks(100);
        server.runOnServer(s -> {
            check(member(s, 0).body.blockPosition().closerThan(stay, 3), "they should have stayed");
            goTo(s, start.getX() + 700.5, start.getY(), start.getZ() + 0.5, 0, 0);
        });
        until(context, server, 400, "them to be out of the world", s -> !here(s, 0));
        server.runOnServer(s -> goTo(s, stay.getX() + 4.5, start.getY(), stay.getZ() + 0.5, 0, 0));
        until(context, server, 200, "them to be where they were told", s -> here(s, 0) && member(s, 0).body.blockPosition().closerThan(stay, 3));
        server.runOnServer(s -> Helpers.told(player(s), 0, "follow"));

        carrying(context, server);
        fighting(context, server);
        answers(context, server);
        talking(context, server);
        others(context, server);
        endings(context, server);
    }

    private static void face(MinecraftServer server, Entity at) {
        var p = player(server);
        p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        goTo(server, p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
    }

    private static Entity put(ServerLevel level, EntityType<? extends Entity> type, double x, double y, double z) {
        Entity entity = type.create(level, EntitySpawnReason.EVENT);
        entity.snapTo(x, y, z, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    private static void carrying(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            Member dan = member(s, 0);
            dan.bag.addItem(new ItemStack(Items.IRON_CHESTPLATE));
            dan.bag.addItem(new ItemStack(Items.LEATHER_CHESTPLATE));
            dan.bag.addItem(new ItemStack(Items.IRON_HELMET));
            dan.bag.addItem(new ItemStack(Items.DIAMOND_SWORD));
            dan.bag.addItem(new ItemStack(Items.EMERALD, 5));
        });
        context.waitTicks(30);
        server.runOnServer(s -> {
            HelperEntity dan = member(s, 0).body;
            check(dan.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && dan.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && dan.getMainHandItem().is(Items.DIAMOND_SWORD),
                    "they should wear the best they have");
        });
    }

    private static void fighting(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("difficulty normal");
        server.runCommand("time set 14000");
        // It's their fight that's being looked at, and whoever stands there in a shirt loses to three monsters one time in four.
        server.runCommand("effect give @a resistance 120 4 true");
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            var p = player(s);
            for (int i = 0; i < 3; i++) put(level, i == 2 ? EntityTypes.SPIDER : EntityTypes.HUSK, p.getX() + 9, p.getY(), p.getZ() - 3 + i * 3);
        });
        int took = until(context, server, 900, "them to win", s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.Monster.class, player(s).getBoundingBox().inflate(40), e -> e.isAlive()).isEmpty());
        server.runOnServer(s -> log("three monsters in " + took + " ticks, their health " + member(s, 0).health + ", ours " + player(s).getHealth()));
        server.runOnServer(s -> {
            var p = player(s);
            Entity creeper = put(s.overworld(), EntityTypes.CREEPER, p.getX() + 7, p.getY(), p.getZ());
            ((net.minecraft.world.entity.Mob) creeper).setNoAi(true);
        });
        context.waitTicks(60);
        server.runOnServer(s -> {
            check(member(s, 0).body.getTarget() == null, "they should leave creepers alone");
            float health = member(s, 0).body.getHealth();
            player(s).attack(member(s, 0).body);
            check(member(s, 0).body.getHealth() == health, "you can't hurt them by accident");
        });
        server.runCommand("effect clear @a resistance");
        server.runCommand("difficulty peaceful");
        server.runCommand("time set 1000");
        context.waitTicks(5);
    }

    private static String truth(MinecraftServer s, Ask ask) {
        return Answers.say(ask, Helpers.facts(player(s), member(s, 0)));
    }

    /** What the last question got, as it's shown in the chat. */
    private static void answers(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            for (Ask ask : Ask.values()) log(ask.words + " " + truth(s, ask));
            check(truth(s, Ask.BAG).contains("5 emerald") || truth(s, Ask.BAG).contains("other bits"), "the bag should be what's in the bag");
            check(truth(s, Ask.DAY).startsWith("day " + Haunt.clock(s) / Haunt.DAY + "."), "the day should be the day");
        });
        // A real one never gets one wrong, and the fake does before long.
        int[] wrong = new int[2];
        for (int fake = 0; fake < 2; fake++) {
            int is = fake;
            for (Ask ask : Ask.values()) for (int i = 0; i < 6; i++) {
                String truth = server.computeOnServer(s -> {
                    HelpState.get(s).fake = is == 1 ? 0 : -1;
                    HelpState.get(s).lead = 1000000;
                    check(Helpers.told(player(s), 0, ask.name().toLowerCase(java.util.Locale.ROOT)), "they should answer");
                    return truth(s, ask);
                });
                context.waitTicks(3);
                context.waitForScreen(DialogScreen.class);
                if (!said(context).endsWith("> " + truth)) wrong[fake]++;
            }
        }
        context.setScreen(() -> null);
        log("wrong answers out of 42: the real one " + wrong[0] + ", the fake " + wrong[1]);
        check(wrong[0] == 0, "a real one should never be wrong");
        check(wrong[1] >= 8 && wrong[1] <= 32, "the fake should be wrong sometimes");
        server.runOnServer(s -> HelpState.get(s).fake = -1);
    }

    private static String said(ClientGameTestContext context) {
        return heard.isEmpty() ? "" : heard.getLast();
    }

    /** With the mouse, the way a player would. */
    private static void talking(ClientGameTestContext context, TestServerContext server) {
        until(context, server, 200, "them to be close", s -> member(s, 0).body.distanceTo(player(s)) < 5.5);
        server.runOnServer(s -> {
            HelperEntity dan = member(s, 0).body;
            dan.setNoAi(true);
            goTo(s, dan.getX() + 2, dan.getY(), dan.getZ(), 90, 5);
        });
        context.waitTicks(10);
        context.takeScreenshot("helper-armor");
        context.getInput().pressKey(options -> options.keyUse);
        context.waitForScreen(DialogScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("helper-talk");
        press(context, "I have a question");
        context.waitTicks(5);
        context.waitForScreen(DialogScreen.class);
        press(context, "What are you carrying?");
        context.waitTicks(5);
        context.waitForScreen(DialogScreen.class);
        context.takeScreenshot("helper-questions");
        press(context, "Never mind");
        context.waitTicks(3);
        context.getInput().pressKey(options -> options.keyUse);
        context.waitForScreen(DialogScreen.class);
        context.waitTicks(2);
        press(context, "Show me your bag");
        context.waitForScreen(ContainerScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("helper-bag");
        context.setScreen(() -> null);
        server.runOnServer(s -> {
            player(s).closeContainer();
            member(s, 0).body.setNoAi(false);
        });
    }

    /** Moves the mouse to a button, however deep in the screen it is, and clicks. */
    private static void press(ClientGameTestContext context, String label) {
        double[] at = context.computeOnClient(c -> {
            var button = find(c.gui.screen(), label);
            check(button != null, "no button says " + label);
            double scale = c.getWindow().getGuiScale();
            return new double[] {(button.getX() + button.getWidth() / 2.0) * scale, (button.getY() + button.getHeight() / 2.0) * scale};
        });
        context.getInput().setCursorPos(at[0], at[1]);
        context.waitTick();
        context.getInput().pressMouse(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
        context.waitTicks(4);
    }

    private static net.minecraft.client.gui.components.AbstractWidget find(net.minecraft.client.gui.components.events.ContainerEventHandler in, String label) {
        for (var child : in.children()) {
            if (child instanceof net.minecraft.client.gui.components.AbstractButton button && button.getMessage().getString().equals(label)) return button;
            if (child instanceof net.minecraft.client.gui.components.events.ContainerEventHandler more && find(more, label) != null) return find(more, label);
        }
        return null;
    }

    /** The other two, and dying, and being caught. */
    private static void others(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("execute as @p run dontwakeit helper");
        server.runCommand("execute as @p run dontwakeit helper");
        until(context, server, 300, "all three", s -> here(s, 0) && here(s, 1) && here(s, 2));
        server.runOnServer(s -> {
            HelpState.get(s).fake = -1;
            check(HelpState.get(s).members.size() == 3 && Helpers.join(player(s), HelpState.get(s)) == null, "never more than three");
        });
        until(context, server, 400, "all three to come over", s -> HelpState.get(s).members.stream().allMatch(m -> m.body != null && m.body.distanceTo(player(s)) < 7));
        server.runOnServer(s -> {
            var level = s.overworld();
            BlockPos at = player(s).blockPosition();
            goTo(s, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            for (int i = 0; i < 3; i++) {
                member(s, i).body.setNoAi(true);
                member(s, i).body.snapTo(at.getX() - 1 + i * 1.5, at.getY(), at.getZ() + 3.5, 180, 0);
                member(s, i).body.setYHeadRot(180);
                member(s, i).body.setYBodyRot(180);
            }
        });
        context.waitTicks(10);
        context.runOnClient(c -> c.gui.hud.getChat().clearMessages(true));
        context.waitTicks(2);
        context.takeScreenshot("helper-three");
        server.runOnServer(s -> {
            for (int i = 0; i < 3; i++) member(s, i).body.setNoAi(false);
            member(s, 0).body.kill(s.overworld());
        });
        context.waitTicks(5);
        server.runOnServer(s -> {
            check(!here(s, 0) && member(s, 0).away > 5000, "they should be gone for a while");
            check(s.overworld().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player(s).getBoundingBox().inflate(30), e -> !e.getItem().is(Items.ROTTEN_FLESH) && !e.getItem().is(Items.STRING) && !e.getItem().is(Items.SPIDER_EYE)).isEmpty(), "and drop nothing");
            check(member(s, 0).bag.countItem(Items.EMERALD) == 5 && member(s, 0).bag.countItem(Items.DIAMOND_SWORD) == 1, "because they still have it");
            member(s, 0).away = 1;
        });
        until(context, server, 100, "them to be back", s -> here(s, 0));

        server.runOnServer(s -> {
            HelpState.get(s).fake = -1;
            Catch.take(player(s));
        });
        until(context, server, 200, "waking in the mine", s -> Mine.in(player(s)));
        context.waitTicks(40);
        server.runOnServer(s -> {
            check(!here(s, 0) && !here(s, 1) && !here(s, 2), "he takes only you");
            for (Member member : HelpState.get(s).members) member.away = 1;
        });
        until(context, server, 300, "them to come down after", s -> here(s, 0) && here(s, 1) && here(s, 2));
        until(context, server, 900, "one of them to find you", s -> HelpState.get(s).members.stream().anyMatch(m -> m.body != null && m.body.distanceTo(player(s)) < 7));
        server.runOnServer(s -> {
            String way = truth(s, Ask.WAY);
            check(way.contains("lift"), "down here it's the lift they'd know: " + way);
        });
    }

    /** The fake, both ways it can end; a real one accused; and being sent home. */
    private static void endings(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            state(s).quietUntil = 0;
            HelpState.get(s).fake = -1;
        });
        // He comes, and only the fake says he doesn't.
        for (boolean fake : new boolean[] {false, true}) {
            server.runOnServer(s -> {
                Helpers.forget();
                HelpState.get(s).fake = -1;
                if (fake) for (int i = 1; i < 3; i++) if (member(s, i).body != null) member(s, i).body.discard();
                if (fake) Helpers.pretend(player(s), HelpState.get(s), member(s, 0));
                Hunt.clear(s);
            });
            until(context, server, 900, "company", s -> here(s, 0) && member(s, 0).body.distanceTo(player(s)) < 12);
            server.runOnServer(s -> {
                if (fake) for (int i = 1; i < 3; i++) {
                    if (member(s, i).body != null) member(s, i).body.discard();
                    member(s, i).away = 100000;
                }
                check(Hunt.spawn(player(s), MinerEntity.Mode.HUNT, 10, 26, 180, false) != null, "him");
            });
            context.waitTicks(14);
            String line = said(context);
            log((fake ? "the fake says " : "a real one says ") + line);
            server.runOnServer(s -> Hunt.clear(s));
        }

        // It takes you to him.
        // There isn't always a way to where it first thinks of. It has another go every so often by itself, too.
        until(context, server, 400, "it to want to show you something", s -> here(s, 0) && (member(s, 0).body.leading() || s.getTickCount() % 40 == 0 && Helpers.lead(player(s), member(s, 0))));
        int[] tries = {0};
        until(context, server, 1800, "it to stop pretending", s -> {
            Member dan = member(s, 0);
            if (dan.body == null) return true;
            // Come along behind it, and never on the other side of a wall: it waits until it can see you.
            if (++tries[0] % 20 == 0 && (dan.body.distanceTo(player(s)) > 6 || !dan.body.hasLineOfSight(player(s)))) goTo(s, dan.body.getX(), dan.body.getY(), dan.body.getZ(), 0, 0);
            return false;
        });
        server.runOnServer(s -> {
            player(s).level().getEntities(Things.HELPER, HelperEntity::isHollow).forEach(e -> {
                var in = e.position().add(e.getViewVector(1).scale(2.2));
                BlockPos at = Spots.safe(player(s).level(), BlockPos.containing(in), 2);
                if (at != null) goTo(s, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                face(s, e);
            });
            Member dan = member(s, 0);
            check(HelpState.get(s).fake < 0 && dan.replaced && dan.away > 11000 && dan.bag.countItem(Items.EMERALD) == 5, "the real one should still have everything");
        });
        context.waitTicks(12);
        context.takeScreenshot("helper-hollow");
        until(context, server, 60, "him", s -> !Hunt.all(player(s).level()).isEmpty());
        server.runOnServer(s -> {
            double far = Hunt.all(player(s).level()).getFirst().distanceTo(player(s));
            log("he starts " + far + " blocks away");
            check(far > 5, "too close to get away from: " + far);
            check(player(s).level().getEntities(Things.HELPER, HelperEntity::isHollow).isEmpty(), "and it should be gone");
            Hunt.clear(s);
            member(s, 0).away = 1;
        });
        until(context, server, 200, "the real one", s -> here(s, 0));
        context.waitTicks(70);
        log("the real one says " + said(context));

        // Told to its face.
        until(context, server, 900, "them to be close", s -> here(s, 0) && member(s, 0).body.distanceTo(player(s)) < 7);
        server.runOnServer(s -> {
            state(s).wake = 300;
            Helpers.pretend(player(s), HelpState.get(s), member(s, 0));
            check(Helpers.told(player(s), 0, "accuse"), "it should be listening");
            check(state(s).wake == 240 && HelpState.get(s).fake < 0 && member(s, 0).replaced, "it should be found out");
        });
        context.waitTicks(60);
        server.runOnServer(s -> {
            check(Hunt.all(player(s).level()).isEmpty(), "and he shouldn't come");
            member(s, 0).away = 1;
        });
        until(context, server, 1200, "them to be close again", s -> here(s, 0) && member(s, 0).body.distanceTo(player(s)) < 7);
        server.runOnServer(s -> {
            HelpState.get(s).fake = -1;
            Helpers.told(player(s), 0, "accuse");
            check(!here(s, 0) && member(s, 0).away == Haunt.DAY, "a real one should be hurt, and go");
        });

        // Not wanted: everything comes back.
        server.runCommand("execute as @p run dontwakeit helpers off");
        context.waitTicks(5);
        server.runOnServer(s -> {
            check(HelpState.get(s).members.isEmpty() && player(s).level().getEntities(Things.HELPER, e -> e.isAlive()).isEmpty(), "they should all have gone");
            check(count(player(s), Items.EMERALD) == 5 && count(player(s), Items.DIAMOND_SWORD) == 1 && count(player(s), Items.IRON_CHESTPLATE) == 1 && count(player(s), Items.STONE_SWORD) == 3,
                    "and left everything with you: " + player(s).getInventory().getNonEquipmentItems());
        });
    }
}
