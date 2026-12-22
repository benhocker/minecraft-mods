package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.count;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.house;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.List;

import net.benhocker.dontwakeit.entity.TownsfolkEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Lull, by day and by night; giving somebody; and what it does to a village of the player's own. */
public class LullClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).create()) {
            realLand(context, world.getServer());
        }
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            ownVillage(context, world.getServer());
        }
        log("LullClientTest finished");
    }

    /** Ordinary ground: hills, trees and all. */
    private static void realLand(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(40);
        server.runCommand("gamemode survival @a");
        server.runCommand("difficulty peaceful");
        time(server, 1000);
        server.runOnServer(s -> {
            Haunt.setEnabled(s, true);
            state(s).signIn = state(s).baitIn = 100000000;
        });
        int found = until(context, server, 2000, "somewhere for the village", s -> LullState.get(s).site != null);
        BlockPos site = server.computeOnServer(s -> LullState.get(s).site);
        log("found a place for Lull after " + found + " ticks: " + site.toShortString());
        server.runOnServer(s -> {
            check(Math.hypot(site.getX() - s.overworld().getRespawnData().pos().getX(), site.getZ() - s.overworld().getRespawnData().pos().getZ()) >= 595, "it should be a good way from spawn");
            check(Lull.bearing(player(s)).orElse("").contains("Lull"), "his letters should say which way");
        });

        // Walking up to it builds it, before it could be seen.
        server.runOnServer(s -> {
            player(s).setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player(s).getAbilities().flying = true;
            player(s).onUpdateAbilities();
            goTo(s, site.getX() + 250, 200, site.getZ(), 90, 30);
        });
        int took = until(context, server, 1200, "Lull to be built", s -> LullState.get(s).built);
        log("Lull was up " + took + " ticks after coming within range");
        server.runOnServer(s -> {
            BlockPos at = LullState.get(s).site;
            goTo(s, at.getX() + 5, at.getY() + 26, at.getZ() + 40, 173, 35);
        });
        context.waitTicks(200);
        context.takeScreenshot("lull-above");
        server.runOnServer(s -> {
            LullState lull = LullState.get(s);
            ServerLevel level = s.overworld();
            check(Lull.PEOPLE == 12 && Lull.left(lull) == 12, "there should be twelve people");
            check(level.getEntities(Things.TOWNSFOLK, p -> true).size() == 12, "and all of them there: " + level.getEntities(Things.TOWNSFOLK, p -> true).size());
            for (Village.House house : Village.HOUSES) {
                check(level.getBlockState(house.door(lull.site)).getBlock() instanceof DoorBlock, "no door on " + house);
                check(Spots.canStand(level, house.step(lull.site)), "can't get to the door of " + house);
            }
            check(sign(s).equals("12 souls"), "the sign should say so: " + sign(s));
            check(level.getBlockState(Village.lectern(lull.site)).is(Blocks.LECTERN), "no list in the chapel");
            player(s).setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            goTo(s, lull.site.getX(), lull.site.getY() + 1, lull.site.getZ() + 30, 180, 0);
        });
        context.waitTicks(80);
        context.takeScreenshot("lull-day");

        // The Reverend hands over the chalk, once.
        server.runOnServer(s -> {
            TownsfolkEntity reverend = Lull.living(s.overworld(), 0).getFirst();
            check(reverend.getName().getString().equals("Reverend Ames"), "wrong man: " + reverend.getName().getString());
            reverend.mobInteract(player(s), InteractionHand.MAIN_HAND);
            check(count(player(s), Things.BLACK_CHALK) == 2, "he should give you chalk");
            reverend.mobInteract(player(s), InteractionHand.MAIN_HAND);
            check(count(player(s), Things.BLACK_CHALK) == 2, "but not twice");
            for (int i = 1; i < 10; i++) for (TownsfolkEntity person : Lull.living(s.overworld(), i)) person.mobInteract(player(s), InteractionHand.MAIN_HAND);
            TownsfolkEntity vane = Lull.living(s.overworld(), 8).getFirst();
            vane.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 1000);
            check(vane.isAlive(), "they can't be hurt");
            // By day a line can't be drawn.
            check(!Doors.mark(player(s), Village.HOUSES.get(3).door(LullState.get(s).site), Direction.WEST), "not in daylight");
        });

        // After dark they come out in hoods, and if they see you, you go down.
        time(server, 13500);
        server.runOnServer(s -> {
            state(s).quietUntil = Haunt.clock(s) + 20000;       // calm, so they only sing
            goTo(s, LullState.get(s).site.getX() + 3, LullState.get(s).site.getY() + 1, LullState.get(s).site.getZ() + 12, 166, 5);
        });
        context.waitTicks(500);
        context.takeScreenshot("lull-night");
        server.runOnServer(s -> {
            List<? extends TownsfolkEntity> all = s.overworld().getEntities(Things.TOWNSFOLK, p -> true);
            check(all.stream().allMatch(p -> p.look() == TownsfolkEntity.Look.NIGHT), "hoods up, everybody");
            long round = all.stream().filter(p -> p.blockPosition().closerThan(Lull.middle(s), 8)).count();
            check(round >= 9, "they should be round the shaft: " + round);
            check(!Mine.in(player(s)), "while it's quiet they leave you alone");
            state(s).quietUntil = 0;
        });
        log("pushed down the shaft after " + until(context, server, 900, "them to come for you", s -> Mine.in(player(s))) + " ticks");
        server.runOnServer(s -> {
            check(Catch.taken(player(s)).isEmpty() && count(player(s), Things.BLACK_CHALK) == 2, "they don't take anything");
            check(state(s).awake, "that would wake it");
            Mine.leave(player(s), null);
            check(player(s).blockPosition().closerThan(Village.gate(LullState.get(s).site), 8), "you should come up by the road");
        });

        // Draw a line on the Pells' door and look away.
        time(server, 13500);
        server.runOnServer(s -> {
            LullState lull = LullState.get(s);
            state(s).quietUntil = Haunt.clock(s) + 100;
            state(s).wake = 700;
            check(!Doors.mark(player(s), Village.HOUSES.get(7).door(lull.site), Direction.WEST), "nobody lives in the Sextons' house");
            check(Doors.mark(player(s), Village.HOUSES.get(3).door(lull.site), Direction.WEST), "the Pells' door should take a line");
            check(!Doors.mark(player(s), Village.HOUSES.get(5).door(lull.site), Direction.WEST), "one at a time");
            check(lull.doors.getFirst().due() % Haunt.DAY == 18000, "at midnight");
            player(s).setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            goTo(s, lull.site.getX() + 60, lull.site.getY() + 20, lull.site.getZ(), -90, 0);
        });
        context.waitTicks(60);
        check(server.computeOnServer(s -> Lull.living(s.overworld(), 3).size()) == 2, "not before midnight");
        time(server, 18010);
        until(context, server, 200, "the Pells to be gone", s -> Lull.living(s.overworld(), 3).isEmpty());
        context.waitTicks(40);
        server.runOnServer(s -> {
            LullState lull = LullState.get(s);
            double days = (state(s).quietUntil - Haunt.clock(s)) / (double) Haunt.DAY;
            check(days > 6.9 && days < 7.1, "a week of quiet: " + days);
            check(state(s).wake <= 201, "and it should be settled: " + state(s).wake);
            check(sign(s).equals("10 souls"), "the sign should keep count: " + sign(s));
            check(lull.doors.isEmpty() && s.overworld().getBlockState(Village.HOUSES.get(3).step(lull.site)).is(Things.GIFT), "there should be something on the step");
            goTo(s, Village.HOUSES.get(3).step(lull.site).getX() - 4.5, lull.site.getY() + 1, Village.HOUSES.get(3).step(lull.site).getZ() + 1.5, -105, 5);
        });
        time(server, 1000);
        context.waitTicks(60);
        context.takeScreenshot("lull-given");
        server.runOnServer(s -> {
            Doors.gift(player(s), Village.HOUSES.get(3).step(LullState.get(s).site));
            check(count(player(s), Items.DIAMOND) >= 4 && count(player(s), Items.NETHERITE_SCRAP) >= 1, "it should be worth having");
            // Into the hole of your own accord.
            BlockPos at = Lull.middle(s);
            goTo(s, at.getX() + 0.8, at.getY() - 4, at.getZ() + 0.8, 0, 0);
        });
        until(context, server, 60, "the fall", s -> Mine.in(player(s)));
        server.runOnServer(s -> {
            Mine.leave(player(s), null);
            goTo(s, Village.CHAPEL_DOOR.offset(LullState.get(s).site).getX() + 0.5, LullState.get(s).site.getY() + 1, Village.CHAPEL_DOOR.offset(LullState.get(s).site).getZ() - 3.5, 180, 10);
        });
        context.waitTicks(40);
        context.takeScreenshot("lull-chapel");
    }

    /** Three villagers in three houses, and it finds them. */
    private static void ownVillage(ClientGameTestContext context, TestServerContext server) {
        context.waitTicks(40);
        time(server, 1000);
        server.runOnServer(s -> {
            Haunt.setEnabled(s, true);
            state(s).signIn = state(s).baitIn = 100000000;
            Haunt.rouse(player(s));
            state(s).wake = 500;
            ServerLevel level = s.overworld();
            BlockPos at = new BlockPos(player(s).getBlockX() + 14, -61, player(s).getBlockZ());
            for (int i = 0; i < 4; i++) {
                BlockPos corner = at.offset(i * 10, 0, 0);
                house(level, corner);
                level.setBlockAndUpdate(corner.offset(2, 1, 2), Blocks.HAY_BLOCK.defaultBlockState());
                Villager villager = EntityTypes.VILLAGER.create(level, EntitySpawnReason.EVENT);
                villager.snapTo(corner.getX() + 4.5, corner.getY() + 1, corner.getZ() + 4.5, 0, 0);
                villager.setNoAi(true);
                villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(Level.OVERWORLD, corner.offset(2, 1, 2)));
                if (i == 0) villager.setCustomName(Component.literal("Biscuit"));
                level.addFreshEntity(villager);
            }
            box(level, at.offset(-6, 1, 14), at.offset(-6, 5, 22), Blocks.STONE);
            goTo(s, at.getX() - 4, -60, at.getZ() + 18, 90, 0);
        });
        until(context, server, 300, "it to find the village", s -> LullState.get(s).doors.size() == 1);
        server.runOnServer(s -> {
            LullState lull = LullState.get(s);
            LullState.Door door = lull.doors.getFirst();
            check(door.due() - Haunt.clock(s) >= 2 * Haunt.DAY, "two days' warning at least: " + (door.due() - Haunt.clock(s)));
            check(s.overworld().getBlockState(door.mark()).is(Things.CHALK_LINE), "the line should be there to see");
            check(door.door().getX() > player(s).getX() + 14, "not Biscuit's");
            // Wiping it off puts it off.
            s.overworld().removeBlock(door.mark(), false);
        });
        context.waitTicks(140);
        server.runOnServer(s -> {
            check(LullState.get(s).doors.isEmpty() && LullState.get(s).reached.getFirst().drawAt() > Haunt.clock(s) + 20000, "wiped off, it should wait a day");
            check(Doors.reach(player(s), LullState.get(s), true), "and then draw another");
            state(s).quietUntil = Haunt.clock(s) + 1000;
            Doors.hurry(s);
        });
        context.waitTicks(60);
        server.runOnServer(s -> {
            check(villagers(s) == 4, "nobody goes while it's quiet");
            check(LullState.get(s).doors.getFirst().due() > Haunt.clock(s) + 20000, "it's put off instead");
            state(s).quietUntil = 0;
            Doors.hurry(s);
        });
        until(context, server, 100, "somebody to go", s -> villagers(s) == 3);
        server.runOnServer(s -> {
            check(Doors.reach(player(s), LullState.get(s), true) == false, "two without names is as low as it goes");
        });
        // The player gives one of the two. The other knows.
        time(server, 13500);
        context.waitTicks(10);
        server.runOnServer(s -> {
            Villager one = s.overworld().getEntities(EntityTypes.VILLAGER, v -> !v.hasCustomName()).getFirst();
            BlockPos corner = one.getBrain().getMemory(MemoryModuleType.HOME).orElseThrow().pos().offset(-2, -1, -2);
            check(Doors.mark(player(s), corner.offset(4, 1, 8), Direction.SOUTH), "their door should take a line");
            Doors.hurry(s);
        });
        until(context, server, 100, "your one to go", s -> villagers(s) == 2);
        server.runOnServer(s -> {
            for (Villager v : s.overworld().getEntities(EntityTypes.VILLAGER, v -> true)) check(v.getPlayerReputation(player(s)) == -60, "the neighbors should know: " + v.getPlayerReputation(player(s)));
            check(s.overworld().getEntities(EntityTypes.VILLAGER, v -> v.hasCustomName()).size() == 1, "Biscuit's fine");
            state(s).quietUntil = 0;
            LullState lull = LullState.get(s);
            // A line left when the mod's switched off goes with it.
            BlockPos mark = player(s).blockPosition().above();
            s.overworld().setBlockAndUpdate(mark, Things.CHALK_LINE.defaultBlockState());
            lull.doors.add(new LullState.Door(mark, mark, false, Long.MAX_VALUE));
            Haunt.setEnabled(s, false);
            check(s.overworld().getBlockState(mark).isAir() && lull.doors.isEmpty(), "switched off, the lines go");
        });
    }

    private static int villagers(MinecraftServer s) {
        return s.overworld().getEntities(EntityTypes.VILLAGER, v -> v.isAlive()).size();
    }

    private static String sign(MinecraftServer s) {
        return ((SignBlockEntity) s.overworld().getBlockEntity(Village.sign(LullState.get(s).site))).getText(SignTextSlot.FRONT).getMessages(false).get(3).getString();
    }

    private static void time(TestServerContext server, int time) {
        server.runCommand("time set " + time);
    }
}
