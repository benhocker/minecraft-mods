package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.count;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.benhocker.dontwakeit.client.Effects;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.item.KeepsakeItem;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Bait, signs at the base, the miner, and being caught. Screenshots go to build/run/clientGameTest/screenshots. */
public class HauntClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(60);
            server.runCommand("gamemode survival @a");
            server.runCommand("gamerule spawn_mobs false");
            server.runCommand("time set noon");

            // Off by default, and off means off.
            server.runOnServer(s -> {
                check(!state(s).enabled, "it should be off in a new world");
                state(s).baitIn = 1;
            });
            context.waitTicks(20);
            check(server.computeOnServer(s -> state(s).bait == null && state(s).baitIn == 1), "nothing should happen while it's off");
            server.runCommand("execute as @p run dontwakeit enable");
            check(server.computeOnServer(s -> state(s).enabled), "the command should switch it on");

            // A house to haunt.
            BlockPos corner = server.computeOnServer(s -> {
                BlockPos at = player(s).blockPosition().offset(-4, -1, -4);
                Kit.house(s.overworld(), at);
                s.overworld().setBlockAndUpdate(at.offset(6, 1, 2), Blocks.CRAFTING_TABLE.defaultBlockState());
                return at;
            });
            int x = corner.getX(), y = corner.getY() + 1, z = corner.getZ();
            Map<BlockPos, BlockState> before = server.computeOnServer(s -> around(s, corner));

            // The parcel comes to the door, once the player isn't looking that way.
            server.runOnServer(s -> {
                goTo(s, x + 4.5, y, z + 4.5, 180, 0);
                state(s).baitIn = 1;
            });
            until(context, server, 40, "a parcel at the door", s -> state(s).bait != null);
            BlockPos parcel = server.computeOnServer(s -> state(s).bait);
            check(server.computeOnServer(s -> s.overworld().getBlockState(parcel).is(Things.PARCEL)), "it should be a parcel");
            check(parcel.distManhattan(new BlockPos(x + 4, y, z + 9)) <= 1, "it should be outside the door, not at " + parcel);
            server.runOnServer(s -> goTo(s, x + 2.5, y, z + 12.5, 200, 25));
            context.waitTicks(20);
            context.takeScreenshot("parcel-at-the-door");
            check(server.computeOnServer(s -> !state(s).awake), "looking at it is free");
            context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(parcel), Direction.UP, parcel, false)));
            until(context, server, 20, "taking the parcel to wake it", s -> state(s).awake);
            check(server.computeOnServer(s -> player(s).getInventory().contains(i -> i.is(Things.KEEPSAKES))), "there should be something of his in it");
            check(server.computeOnServer(s -> s.overworld().getBlockState(parcel).isAir() && state(s).bait == null), "the parcel should be gone");

            // Signs: each kind, and never in place of anything that was there.
            server.runOnServer(s -> {
                goTo(s, x + 4.5, y, z + 4.5, 180, 0);
                player(s).getInventory().clearContent();
                state(s).signIn = state(s).baitIn = 1000000;
            });
            for (String kind : Signs.KINDS) {
                if (kind.equals("figure")) continue;
                server.runOnServer(s -> {
                    state(s).signs = 6;
                    boolean left = false;
                    for (int i = 0; i < 10 && !left; i++) left = Signs.leave(player(s), state(s), kind);
                    check(left, "no " + kind + " could be left");
                });
            }
            server.runOnServer(s -> {
                List<BlockPos> marks = state(s).marks;
                check(marks.size() >= 5, "there should be prints, a tally, a lamp and a hand: " + marks);
                Map<BlockPos, BlockState> now = around(s, corner);
                before.forEach((pos, was) -> {
                    if (!was.isAir()) check(now.get(pos).equals(was), "a sign changed " + was + " at " + pos);
                });
                // One of each where a camera can see them.
                ServerLevel level = s.overworld();
                var facing = net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING;
                level.setBlockAndUpdate(new BlockPos(x + 2, y + 1, z + 1), Things.TALLY.defaultBlockState().setValue(facing, Direction.SOUTH));
                level.setBlockAndUpdate(new BlockPos(x + 4, y + 1, z + 1), Things.HAND.defaultBlockState().setValue(facing, Direction.SOUTH));
                for (int i = 0; i < 3; i++) level.setBlockAndUpdate(new BlockPos(x + 4, y, z + 2 + i), Things.PRINTS.defaultBlockState().setValue(facing, Direction.SOUTH));
                level.setBlockAndUpdate(new BlockPos(x + 2, y, z + 2), Things.COLD_LAMP.defaultBlockState());
                level.setBlockAndUpdate(new BlockPos(x + 5, y, z + 2), Things.OLD_LAMP.defaultBlockState());
                goTo(s, x + 4.5, y, z + 7.3, 180, 20);
            });
            context.waitTicks(20);
            context.takeScreenshot("signs");
            server.runOnServer(s -> box(s.overworld(), new BlockPos(x + 1, y, z + 1), new BlockPos(x + 5, y + 1, z + 4), Blocks.AIR));

            // A quiet that's been bought stops signs, and the sleeper settles a little.
            server.runOnServer(s -> {
                state(s).wake = 300;
                Haunt.calm(s, 2, 60);
                check(Haunt.quiet(s) && !Haunt.active(s) && state(s).wake == 240, "two quiet days should start");
                long until = state(s).quietUntil;
                Haunt.stir(s, 10);
                check(state(s).quietUntil == until - 600 && state(s).wake == 240, "stirring it should use up the quiet first");
                state(s).signIn = 1;
            });
            context.waitTicks(10);
            check(server.computeOnServer(s -> state(s).signIn == 1), "no signs during a quiet");
            server.runOnServer(s -> {
                state(s).quietUntil = 0;
                state(s).signIn = 1000000;
            });

            // The miner, posed.
            server.runCommand("time set midnight");
            server.runOnServer(s -> {
                goTo(s, x + 4.5, y, z + 14.5, 0, 0);
                miner(s, MinerEntity.Mode.STILL, x + 4.5, y, z + 18);
            });
            context.waitTicks(20);
            context.takeScreenshot("miner");
            daylight(context, server, x, y, z);
            server.runOnServer(s -> {
                MinerEntity miner = Hunt.all(s.overworld()).getFirst();
                miner.hurtServer(s.overworld(), player(s).damageSources().playerAttack(player(s)), 1000);
                s.overworld().explode(null, miner.getX(), miner.getY() + 1, miner.getZ(), 1, net.minecraft.world.level.Level.ExplosionInteraction.NONE);
                check(miner.isAlive() && miner.getHealth() == miner.getMaxHealth(), "nothing should hurt him");
                player(s).setHealth(20);
                miner(s, MinerEntity.Mode.WATCH, x + 4.5, y, z + 18);
            });
            until(context, server, 10, "a watcher to go when you're near", s -> Hunt.all(s.overworld()).isEmpty());

            // He's slower than a sprint and quicker than a walk.
            server.runOnServer(s -> {
                goTo(s, x + 4.5, y, z + 60.5, 180, 0);
                player(s).setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                state(s).wake = 0;
                miner(s, MinerEntity.Mode.HUNT, x + 4.5, y, z + 14.5);
            });
            context.waitTicks(40);
            double from = server.computeOnServer(s -> Hunt.all(s.overworld()).getFirst().getZ());
            context.waitTicks(40);
            double speed = (server.computeOnServer(s -> Hunt.all(s.overworld()).getFirst().getZ()) - from) / 2;
            log("he does " + speed + " blocks a second");
            context.takeScreenshot("miner-hunting");
            check(speed > 4.4 && speed < 5.4, "he should be between a walk (4.3) and a sprint (5.6): " + speed);

            // A keepsake on the ground stops him, and he takes it with him.
            server.runOnServer(s -> {
                MinerEntity miner = Hunt.all(s.overworld()).getFirst();
                s.overworld().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(s.overworld(), miner.getX() + 4, miner.getY(), miner.getZ() + 5, new ItemStack(Things.TIN_WHISTLE)));
            });
            until(context, server, 80, "him to kneel over it", s -> Hunt.all(s.overworld()).getFirst().mode() == MinerEntity.Mode.KNEEL);
            server.runOnServer(s -> {
                MinerEntity miner = Hunt.all(s.overworld()).getFirst();
                goTo(s, miner.getX(), miner.getY(), miner.getZ() + 3.5, 180, 15);
            });
            context.waitTicks(15);
            context.takeScreenshot("miner-kneeling");
            until(context, server, MinerEntity.KNEELS + 20, "him to leave", s -> Hunt.all(s.overworld()).isEmpty());

            // Caught: he opens the door to get to you, takes one thing, hurts nothing, and you wake up somewhere else.
            server.runOnServer(s -> {
                player(s).setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player(s).getInventory().clearContent();
                player(s).getInventory().add(new ItemStack(Items.DIAMOND_PICKAXE));
                player(s).getInventory().add(KeepsakeItem.letter(2));
                goTo(s, x + 2.5, y, z + 2.5, 0, 0);
                miner(s, MinerEntity.Mode.HUNT, x + 4.5, y, z + 20.5);
            });
            int took = until(context, server, 400, "him to catch a player who stands still indoors", s -> !Catch.taken(player(s)).isEmpty());
            log("caught after " + took + " ticks");
            context.waitTicks(5);
            context.takeScreenshot("caught");
            check(context.computeOnClient(c -> Effects.lastSting() != null), "there should have been a sting");
            context.waitTicks(20);
            check(context.computeOnClient(c -> Effects.darkness(0)) == 1, "the lights should be out");
            context.waitTicks(110);
            server.runOnServer(s -> {
                check(player(s).isAlive() && player(s).getHealth() == player(s).getMaxHealth(), "being caught shouldn't hurt");
                check(count(player(s), Items.DIAMOND_PICKAXE) == 0 && Catch.taken(player(s)).getFirst().is(Items.DIAMOND_PICKAXE), "the pickaxe should be the thing he has");
                check(count(player(s), Things.LETTER) == 1, "he shouldn't take his own letter");
                check(!player(s).blockPosition().closerThan(new BlockPos(x + 2, y, z + 2), 15), "you should wake up somewhere else: " + player(s).blockPosition());
                check(state(s).nextCatch > s.overworld().getGameTime() + Haunt.DAY, "there should be a long gap before the next one");
                check(Hunt.all(s.overworld()).isEmpty(), "he should be gone");
            });
            context.takeScreenshot("woken");

            // Dying before it comes back loses nothing.
            server.runCommand("kill @a");
            context.waitTicks(30);
            context.runOnClient(c -> {
                if (c.player.isDeadOrDying()) c.player.respawn();
            });
            until(context, server, 100, "respawning", s -> player(s).isAlive());
            check(server.computeOnServer(s -> Catch.taken(player(s)).size()) == 1, "dying shouldn't lose what he took");
            // Switching the mod off gives it back at once, with no room it waits, and it cleans up after itself.
            server.runOnServer(s -> {
                for (int i = 0; i < 36; i++) player(s).getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
            });
            server.runCommand("execute as @p run dontwakeit disable");
            context.waitTicks(45);
            check(server.computeOnServer(s -> Catch.taken(player(s)).size()) == 1, "with a full bag it should wait");
            server.runOnServer(s -> player(s).getInventory().setItem(5, ItemStack.EMPTY));
            until(context, server, 45, "it to come back", s -> count(player(s), Items.DIAMOND_PICKAXE) == 1 && Catch.taken(player(s)).isEmpty());
            server.runOnServer(s -> {
                check(state(s).marks.isEmpty(), "switched off, no marks should be left");
                check(around(s, corner).equals(before), "switched off, the base should be exactly as it was");
            });
        }
        log("HauntClientTest finished");
    }

    /** All of him, where he can be seen; and how he manages under things. */
    private static void daylight(ClientGameTestContext context, TestServerContext server, int x, int y, int z) {
        server.runCommand("time set noon");
        server.runOnServer(s -> {
            goTo(s, x + 4.5, y, z + 14.1, 0, 2);
            miner(s, MinerEntity.Mode.STILL, x + 4.5, y, z + 18);
        });
        context.waitTicks(70);
        check(stoop(context) == 0, "he should stand up straight out here: " + stoop(context));
        context.takeScreenshot("miner-daylight");
        server.runOnServer(s -> goTo(s, x + 4.5, y, z + 16.6, 0, -18));
        context.waitTicks(10);
        context.takeScreenshot("miner-close");
        server.runOnServer(s -> {
            goTo(s, x + 4.5, y, z + 14.1, 0, 2);
            miner(s, MinerEntity.Mode.HUNT, x + 4.5, y, z + 26);
        });
        until(context, server, 60, "him to come close", s -> Hunt.all(s.overworld()).getFirst().distanceTo(player(s)) < 5.5);
        context.takeScreenshot("miner-daylight-hunting");
        server.runOnServer(s -> miner(s, MinerEntity.Mode.STILL, x + 4.5, y, z + 18));
        // A tunnel three high, then a doorway two high.
        for (int high = 3; high >= 2; high--) {
            int roof = y + high;
            server.runOnServer(s -> {
                for (int dx = 2; dx <= 6; dx++) for (int dz = 16; dz <= 20; dz++) s.overworld().setBlockAndUpdate(new BlockPos(x + dx, roof, z + dz), Blocks.OAK_PLANKS.defaultBlockState());
                goTo(s, x + 1.2, y, z + 14.5, -43, 5);
            });
            context.waitTicks(30);
            float stoop = stoop(context);
            check(high == 3 ? stoop == 0 : stoop > 0.8, "under " + high + " blocks he's folded " + stoop);
            context.takeScreenshot("miner-under-" + high);
        }
        server.runOnServer(s -> {
            for (int dx = 2; dx <= 6; dx++) for (int dz = 16; dz <= 20; dz++) for (int up = 2; up <= 3; up++) s.overworld().removeBlock(new BlockPos(x + dx, y + up, z + dz), false);
            goTo(s, x + 4.5, y, z + 14.5, 0, 0);
        });
        server.runCommand("time set midnight");
        context.waitTicks(20);
    }

    private static float stoop(ClientGameTestContext context) {
        return context.computeOnClient(c -> {
            for (var e : c.level.entitiesForRendering()) if (e instanceof MinerEntity miner) return miner.stoop(1);
            throw new AssertionError("he isn't there");
        });
    }

    private static void miner(MinecraftServer server, MinerEntity.Mode mode, double x, double y, double z) {
        check(Hunt.spawnAt(player(server), mode, new Vec3(x, y, z)) != null, "he should be there");
    }

    private static Map<BlockPos, BlockState> around(MinecraftServer server, BlockPos corner) {
        Map<BlockPos, BlockState> map = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-20, -3, -20), corner.offset(28, 8, 28))) {
            BlockState state = server.overworld().getBlockState(pos);
            map.put(pos.immutable(), state.is(Blocks.OAK_DOOR) ? Blocks.OAK_DOOR.defaultBlockState() : state);
        }
        return map;
    }
}
