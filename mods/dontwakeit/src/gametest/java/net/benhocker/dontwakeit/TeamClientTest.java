package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** With Tallman and The Mimic there as well (gradle's -Pteam): one chases at a time, one waits ahead, one calls you down. */
public class TeamClientTest implements FabricClientGameTest {
    private static final List<String> heard = new CopyOnWriteArrayList<>();

    @Override
    public void runTest(ClientGameTestContext context) {
        if (!FabricLoader.getInstance().isModLoaded("tallman") || !FabricLoader.getInstance().isModLoaded("mimic")) {
            log("TeamClientTest skipped: run with -Pteam to have the other two there");
            return;
        }
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> heard.add(message.getString()));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            for (String line : new String[] {"gamemode survival @a", "gamerule spawn_mobs false", "difficulty normal", "time set 110000", "effect give @a resistance infinite 4 true", "effect give @a saturation infinite 0 true"}) server.runCommand(line);
            server.runOnServer(s -> {
                Haunt.setEnabled(s, true);
                state(s).awake = true;
                state(s).signIn = state(s).baitIn = 1000000;
                HelpState.get(s).off = true;
            });
            turns(context, server);
            ambush(context, server);
            voices(context, server);
        }
        log("TeamClientTest finished");
    }

    private static void run(TestServerContext server, String line) {
        server.runCommand("execute as @p at @s run " + line);
    }

    private static List<? extends Entity> all(MinecraftServer server, String type) {
        return player(server).level().getEntities((Entity) null, player(server).getBoundingBox().inflate(120), e -> e.isAlive() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals(type));
    }

    private static boolean hunting(MinecraftServer server) {
        return Hunt.all(player(server).level()).stream().anyMatch(m -> m.mode() == MinerEntity.Mode.HUNT);
    }

    /** One chases at a time, and the miner goes first. */
    private static void turns(ClientGameTestContext context, TestServerContext server) {
        run(server, "mimic double hunt");
        until(context, server, 20, "the double to be hunting", s -> Others.taken(player(s)));
        server.runOnServer(s -> {
            state(s).rolledNight = Haunt.clock(s) / Haunt.DAY;
            state(s).huntAt = Haunt.clock(s);
        });
        context.waitTicks(60);
        server.runOnServer(s -> check(Others.taken(player(s)) && state(s).huntAt >= 0 && !Others.chasing(player(s)), "he should wait while the double hunts"));
        run(server, "mimic clear");
        until(context, server, 60, "him to take his turn", s -> Others.chasing(player(s)));
        run(server, "mimic double hunt");
        until(context, server, 10, "the double to leave when it hears the pick", s -> all(s, "mimic:double").isEmpty());
        until(context, server, 260, "him to come", TeamClientTest::hunting);
        run(server, "mimic double hunt");
        until(context, server, 10, "the double to leave him to it", s -> all(s, "mimic:double").isEmpty());
        server.runOnServer(s -> {
            check(hunting(s), "he should still be there");
            Hunt.clear(s);
            Others.forget();
            check(!Others.chasing(player(s)), "it should be over");
        });
        log("they take turns");
    }

    /** Tallman stands where you're running, and it goes dark when you run into him. */
    private static void ambush(ClientGameTestContext context, TestServerContext server) {
        context.getInput().holdKey(o -> o.keyUp);
        context.getInput().holdKey(o -> o.keySprint);
        int tries = 0;
        boolean there = false;
        while (!there && tries++ < 12) {
            run(server, "tallman clear");
            server.runOnServer(s -> check(Hunt.spawn(player(s), MinerEntity.Mode.HUNT, 20, 28, 60, true) != null, "room for him"));
            for (int i = 0; i < 80 && !there; i++) {
                context.waitTick();
                there = server.computeOnServer(s -> all(s, "tallman:tallman").stream().anyMatch(t -> ahead(player(s), t) > 0.85));
            }
            if (!there) server.runOnServer(s -> Hunt.clear(s));
            context.waitTicks(25);      // long enough to count as another chase
        }
        context.getInput().releaseKey(o -> o.keyUp);
        context.getInput().releaseKey(o -> o.keySprint);
        check(there, "Tallman should have been waiting in one of twelve chases");
        log("Tallman was waiting in chase " + tries);
        server.runOnServer(s -> {
            Entity tallman = all(s, "tallman:tallman").getFirst();
            player(s).lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, tallman.getEyePosition());
        });
        context.waitTicks(5);
        context.takeScreenshot("team-tallman");
        Vec3 stood = server.computeOnServer(s -> all(s, "tallman:tallman").getFirst().position());
        context.waitTicks(20);
        server.runOnServer(s -> {
            check(hunting(s), "the miner should still be coming");
            Entity tallman = all(s, "tallman:tallman").getFirst();
            check(tallman.position().distanceTo(stood) < 0.5, "he shouldn't chase");
            check(!player(s).hasEffect(MobEffects.DARKNESS), "no darkness yet");
            goTo(s, tallman.getX() + 5, tallman.getY(), tallman.getZ(), 90, -10);
        });
        until(context, server, 20, "the lights to go out", s -> player(s).hasEffect(MobEffects.DARKNESS));
        until(context, server, 60, "Tallman to be gone", s -> all(s, "tallman:tallman").isEmpty());
        server.runOnServer(s -> {
            Hunt.clear(s);
            player(s).removeEffect(MobEffects.DARKNESS);
        });
    }

    private static double ahead(ServerPlayer player, Entity other) {
        Vec3 way = other.position().subtract(player.position()).multiply(1, 0, 1).normalize();
        return way.dot(Vec3.directionFromRotation(0, player.getYRot()));
    }

    /** The mimic calls you to the shaft, and down there to the wrong lift. It leaves the mine itself alone. */
    private static void voices(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            LullState lull = LullState.get(s);
            check(Others.lure(player(s)) == null, "no voices from a village that isn't there");
            BlockPos site = lull.site;
            lull.site = player(s).blockPosition().offset(500, -1, 0);
            lull.built = true;
            BlockPos spot = Others.lure(player(s));
            lull.site = site;
            lull.built = false;
            check(spot != null && spot.getX() - player(s).getX() > 20 && Math.abs(spot.getZ() - player(s).getZ()) < 3, "the way to Lull, not " + spot);
            Mine.enter(player(s));
        });
        context.waitTicks(40);
        int led = 0;
        for (int i = 0; i < 20; i++) led += server.computeOnServer(s -> {
            Mine.drag(player(s));
            BlockPos spot = Others.lure(player(s)), bell = Mine.middle(Mine.MIDDLE, Mine.state(s).fakeLift[Mine.MIDDLE]);
            if (spot == null) return 0;
            check(spot.distSqr(bell) < player(s).blockPosition().distSqr(bell), "a voice should lead toward the wrong lift");
            return 1;
        });
        log("somewhere to call from in " + led + " of 20 places in the mine");
        check(led >= 8, "there should usually be somewhere to call from");
        String chests = server.computeOnServer(s -> {
            BlockPos chest = Mine.state(s).chests.getFirst();
            goTo(s, chest.getX() + 0.5, chest.getY() + 1, chest.getZ() + 0.5, 0, 0);
            return Kit.chests(s);
        });
        heard.clear();
        for (int i = 0; i < 40; i++) {
            run(server, "mimic fake chat");
            run(server, "mimic fake build");
        }
        context.waitTicks(20);
        String line = heard.stream().filter(l -> l.contains("lift") || l.contains("way out")).findFirst().orElse(null);
        check(line != null, "it should have said something about the lift: " + heard);
        log("in the mine it said: " + line);
        run(server, "mimic double sabotage");
        context.waitTicks(300);
        server.runOnServer(s -> {
            Set<Block> builds = Set.of(Blocks.TORCH, Blocks.CRAFTING_TABLE, Blocks.FURNACE, Blocks.OAK_SIGN, Blocks.COBBLESTONE, Blocks.DIRT, Blocks.OAK_PLANKS);
            for (BlockPos pos : BlockPos.betweenClosed(player(s).blockPosition().offset(-18, -4, -18), player(s).blockPosition().offset(18, 4, 18))) check(!builds.contains(Mine.level(s).getBlockState(pos).getBlock()), "it shouldn't build in the mine");
            check(Kit.chests(s).equals(chests), "it shouldn't empty the mine's chests");
        });
        run(server, "mimic clear");
    }
}
