package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.count;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Nightmares: that the real house is never touched, that nothing can be carried out of the copy, and that every sort of house works. */
public class NightmareClientTest implements FabricClientGameTest {
    private static BlockPos corner;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            server.runCommand("gamemode survival @a");
            server.runCommand("difficulty peaceful");
            server.runCommand("gamerule random_tick_speed 0");
            server.runCommand("gamerule advance_time true");
            server.runOnServer(NightmareClientTest::build);
            context.waitTicks(20);
            String real = server.computeOnServer(NightmareClientTest::real);

            // Asleep in the ordinary way, on a night when it's due.
            server.runCommand("time set 13500");
            server.runOnServer(s -> {
                Haunt.setEnabled(s, true);
                state(s).awake = true;
                state(s).signs = 5;
                state(s).signIn = state(s).baitIn = 10000000;
                state(s).huntAt = -1;
                state(s).rolledNight = 1000000;
                state(s).save(s);
                give(player(s));
                goTo(s, corner.getX() + 2.5, corner.getY() + 1, corner.getZ() + 3.5, 0, 0);
            });
            context.waitTicks(5);
            use(context, corner.offset(2, 1, 2));
            long before = System.nanoTime();
            until(context, server, 200, "the nightmare", s -> Nightmare.in(player(s)));
            check(server.computeOnServer(s -> Haunt.clock(s) % Haunt.DAY < 1000), "the night should be over outside");
            context.waitTicks(90);
            context.takeScreenshot("nightmare-start");

            // The copy, and what was left out of it.
            server.runOnServer(s -> {
                Nightmare.Dream d = Nightmare.dream;
                ServerLevel level = d.copy.dream;
                BlockPos c = corner.offset(d.copy.offset);
                check(level.getBlockState(c.offset(4, 0, 4)).is(Blocks.OAK_PLANKS) && level.getBlockState(c.offset(2, 1, 1)).is(Blocks.BED.red()), "it should be the same house");
                int full = 0, boxes = 0;
                for (BlockPos pos : BlockPos.betweenClosed(d.copy.box.minX(), d.copy.box.minY(), d.copy.box.minZ(), d.copy.box.maxX(), d.copy.box.maxY(), d.copy.box.maxZ())) {
                    BlockEntity e = level.getBlockEntity(pos);
                    if (e instanceof Container held) {
                        boxes++;
                        if (!held.isEmpty()) full++;
                    }
                }
                check(boxes >= 2 && full == 0, boxes + " chests and such came with it, " + full + " with something in");
                check(level.getBlockState(c.offset(7, 1, 7)).isAir(), "the portal should be gone");
                check(level.getBlockState(c.offset(12, 0, 4)).is(Blocks.OBSIDIAN), "the lava should be cold");
                check(frames(level) == 1, "the picture should be on the wall: " + frames(level));
                log("home spots " + d.home.size() + ", all " + d.copy.spots.size() + ", to find " + d.need + ", lights " + d.lit);
                check(d.need == 3, "three to find in a house like this, not " + d.need);
                check(d.copy.spots.stream().anyMatch(p -> p.pos().getY() < c.getY() - 2), "the cellar should be part of it");
            });

            // Nothing can be broken, opened, placed or taken.
            server.runOnServer(s -> {
                Nightmare.dream.minerAt = 1000000;
                BlockPos c = corner.offset(Nightmare.dream.copy.offset);
                goTo(s, c.getX() + 4.5, c.getY() + 1, c.getZ() + 4.5, 0, 30);
            });
            context.waitTicks(5);
            BlockPos chest = server.computeOnServer(s -> corner.offset(Nightmare.dream.copy.offset).offset(5, 1, 6));
            use(context, chest);
            context.waitTicks(5);
            check(context.computeOnClient(c -> c.gui.screen()) == null, "the chest shouldn't open");
            context.runOnClient(c -> c.gameMode.startDestroyBlock(chest, Direction.UP));
            context.runOnClient(c -> {
                for (Entity e : c.level.entitiesForRendering()) if (e instanceof ItemFrame) c.gameMode.attack(c.player, e);
            });
            server.runOnServer(s -> {
                player(s).getInventory().setSelectedSlot(2);          // dirt
            });
            context.waitTicks(5);
            use(context, chest.offset(-2, -1, 0));
            context.waitTicks(10);
            server.runOnServer(s -> {
                ServerLevel level = Nightmare.dream.copy.dream;
                check(level.getBlockState(chest).is(Blocks.CHEST) && level.getBlockState(chest.offset(-2, 0, 0)).isAir(), "nothing in there should change");
                check(frames(level) == 1 && count(player(s), Items.DIAMOND) == 7 && count(player(s), Items.DIRT) == 32, "nothing should have been taken out or put down");
                // What they drop comes back with them.
                player(s).drop(new ItemStack(Items.EMERALD, 3), true, net.minecraft.util.Prediction.SERVER_ONLY);
            });

            // Him: looking, not knowing. He's slow at first.
            server.runOnServer(s -> Nightmare.dream.minerAt = 0);
            until(context, server, 200, "him", s -> !Hunt.all(s.getLevel(Nightmare.LEVEL)).isEmpty());
            check(server.computeOnServer(s -> !Spots.seen(player(s), Hunt.all(s.getLevel(Nightmare.LEVEL)).getFirst().getEyePosition())), "he shouldn't come out of the air in front of you");

            // Each one found: fewer lights, and him quicker.
            for (int i = 0; i < 3; i++) {
                int found = i;
                double pace = server.computeOnServer(s -> Nightmare.dream.pace());
                int lights = server.computeOnServer(s -> Nightmare.dream.copy.lights.size());
                BlockPos wrong = server.computeOnServer(s -> {
                    BlockPos at = Nightmare.dream.wrong.keySet().iterator().next();
                    Vec3 from = beside(at);
                    Vec3 way = Vec3.atCenterOf(at).subtract(from.add(0, 1.62, 0));
                    goTo(s, from.x, from.y, from.z, (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90, (float) -Math.toDegrees(Math.atan2(way.y, Math.hypot(way.x, way.z))));
                    log("wrong: " + Nightmare.dream.kind + " at " + at.toShortString());
                    return at;
                });
                context.waitTicks(12);
                context.takeScreenshot("nightmare-wrong-" + (i + 1));
                use(context, wrong);
                context.waitTicks(3);
                if (i == 2) break;
                server.runOnServer(s -> {
                    check(Nightmare.dream.found == found + 1 && !Nightmare.dream.wrong.containsKey(wrong), "touching it should count, once");
                    check(Nightmare.dream.pace() > pace && Nightmare.dream.copy.lights.size() < lights, "it should get worse");
                });
            }
            until(context, server, 20, "waking up", s -> player(s).level() == s.overworld());
            context.waitTicks(10);
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                check(p.blockPosition().closerThan(corner.offset(2, 1, 2), 4), "beside their own bed, not at " + p.blockPosition());
                check(count(p, Items.DIAMOND) == 7 && count(p, Items.DIAMOND_PICKAXE) == 1 && count(p, Items.DIRT) == 32 && count(p, Items.EMERALD) == 3, "with exactly what they had");
                check(p.getInventory().contains(i -> i.is(Things.KEEPSAKES)), "and something in their hand");
                check(!p.hasAttached(Nightmare.BED) && Nightmare.dream == null && empty(s), "and nothing left behind");
                check(state(s).nextNightmare > Haunt.clock(s) + Haunt.DAY, "not again tomorrow");
            });
            check(server.computeOnServer(NightmareClientTest::real).equals(real), "the real house should be exactly as it was");
            log("the first night took " + (System.nanoTime() - before) / 1000000 + " ms");

            // It moves if it isn't found, and shows itself first. Then he finds you: you wake in the mine, and the lift goes to the real bed.
            server.runOnServer(s -> {
                player(s).getInventory().clearContent();
                give(player(s));
                check(Nightmare.begin(player(s)), "again");
                Nightmare.dream.minerAt = 1000000;
                Nightmare.dream.placed = -Nightmare.MOVES - 5;
            });
            BlockPos first = server.computeOnServer(s -> Nightmare.dream.wrong.keySet().iterator().next());
            server.runOnServer(s -> {
                Vec3 away = Vec3.atCenterOf(first).subtract(player(s).position());
                player(s).teleportTo(player(s).level(), player(s).getX(), player(s).getY(), player(s).getZ(), Set.of(), (float) Math.toDegrees(Math.atan2(away.z, away.x)) + 90, 0, true);
            });
            until(context, server, 60, "it to move", s -> !Nightmare.dream.wrong.containsKey(first));
            server.runOnServer(s -> {
                MinerEntity miner = Hunt.spawn(player(s), MinerEntity.Mode.HUNT, 3, 8, 180, false);
                check(miner != null, "somewhere for him to stand");
                miner.search(1);
            });
            // He looks round the house at random, and they stand still: mostly under 30 seconds, now and then over 40.
            until(context, server, 2400, "him to find them", s -> !Catch.taken(player(s)).isEmpty());
            context.waitTicks(6);
            context.takeScreenshot("nightmare-caught");
            until(context, server, 100, "waking in the mine", s -> Mine.in(player(s)));
            server.runOnServer(s -> {
                check(Catch.taken(player(s)).size() == 1 && Nightmare.dream == null && empty(s), "one thing gone, and the dream with it");
                Mine.leave(player(s), null);
                check(player(s).level() == s.overworld() && player(s).blockPosition().closerThan(corner.offset(2, 1, 2), 5), "the lift should come up at the real bed: " + player(s).blockPosition());
                check(Catch.giveBack(player(s)) && count(player(s), Items.DIAMOND) == 7 && count(player(s), Items.DIAMOND_PICKAXE) == 1, "nothing lost");
            });

            // Dying in it is being caught, and switching the mod off ends it.
            server.runOnServer(s -> check(Nightmare.begin(player(s)), "a third"));
            context.waitTicks(20);
            check(server.computeOnServer(s -> Scares.play(player(s), "crowd") | Scares.play(player(s), "hands")), "there should be a scare that suits a house");
            context.waitTicks(52);
            context.takeScreenshot("nightmare-scare");
            context.waitTicks(100);
            server.runOnServer(s -> {
                player(s).hurtServer(player(s).level(), player(s).damageSources().lava(), 1000);
                check(player(s).isAlive() && Catch.taken(player(s)).size() == 1, "dying there is being caught");
            });
            until(context, server, 100, "waking in the mine", s -> Mine.in(player(s)));
            server.runOnServer(s -> {
                Mine.leave(player(s), null);
                check(Nightmare.begin(player(s)), "a fourth");
                Haunt.setEnabled(s, false);
            });
            until(context, server, 60, "waking when it's switched off", s -> player(s).level() == s.overworld() && Catch.taken(player(s)).isEmpty() && empty(s));
            check(server.computeOnServer(NightmareClientTest::real).equals(real), "the real house should still be exactly as it was");

            // All sorts of houses.
            server.runOnServer(s -> {
                Haunt.setEnabled(s, true);
                ServerLevel level = s.overworld();
                BlockPos at = corner.offset(100, 0, 0);
                level.getChunk(at);
                box(level, at, at.offset(4, 4, 4), Blocks.STONE);
                box(level, at.offset(1, 1, 1), at.offset(3, 2, 3), Blocks.AIR);
                level.setBlockAndUpdate(at.offset(1, 1, 1), Blocks.TORCH.defaultBlockState());
                sleepsIn(s, "three by three and shut", at.offset(2, 1, 2), true);
                box(level, at.offset(1, 1, 1), at.offset(3, 1, 3), Blocks.CARPET.red());
                sleepsIn(s, "the same, all carpet", at.offset(2, 1, 2), true);
                box(level, at.offset(1, 1, 1), at.offset(3, 2, 3), Blocks.STONE);
                box(level, at.offset(2, 1, 2), at.offset(2, 2, 2), Blocks.AIR);
                sleepsIn(s, "a hole one block wide", at.offset(2, 1, 2), false);
                box(level, at.offset(0, 0, 6), at.offset(40, 12, 46), Blocks.STONE_BRICKS);
                for (int floor = 0; floor < 2; floor++) {
                    box(level, at.offset(1, 1 + 6 * floor, 7), at.offset(39, 5 + 6 * floor, 45), Blocks.AIR);
                    for (int x = 4; x < 40; x += 6) for (int z = 10; z < 45; z += 6) level.setBlockAndUpdate(at.offset(x, 1 + 6 * floor, z), Blocks.LANTERN.defaultBlockState());
                }
                sleepsIn(s, "a hall forty blocks long", at.offset(20, 1, 26), true);
                sleepsIn(s, "out in the open", new BlockPos(at.getX() - 30, -60, at.getZ()), true);
            });
        }

        // Real ground: hills, trees, water, caves.
        try (TestSingleplayerContext world = context.worldBuilder().setUseConsistentSettings(false).create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(60);
            server.runCommand("difficulty peaceful");
            server.runOnServer(s -> {
                Haunt.setEnabled(s, true);
                state(s).awake = true;
                state(s).signIn = state(s).baitIn = 10000000;
            });
            int slept = 0;
            for (int i = 0; i < 8; i++) {
                int go = i;
                boolean caves = i % 2 == 1;
                if (server.computeOnServer(s -> {
                    ServerLevel level = s.overworld();
                    int x = 40 * go, z = -30 * go;
                    level.getChunk(new BlockPos(x, 0, z));
                    BlockPos at = Spots.surface(level, x, z);
                    // Dry land, however far it is.
                    for (int far = 1; !caves && far < 60 && Spots.safe(level, at, 3) == null; far++) {
                        level.getChunk(new BlockPos(x + 100 * far, 0, z));
                        at = Spots.surface(level, x + 100 * far, z);
                    }
                    if (caves) {
                        // A dug-out: a room, a crooked passage, and whatever caves are down there.
                        at = new BlockPos(x, 20, z);
                        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-3, 0, -2), at.offset(3, 2, 2))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                        for (BlockPos pos : BlockPos.betweenClosed(at.offset(-4, -1, -3), at.offset(4, -1, 3))) level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), 2);
                        for (int dx = 4; dx < 20; dx++) for (int up = 0; up < 2; up++) level.setBlock(at.offset(dx, up, dx / 5), Blocks.AIR.defaultBlockState(), 2);
                        for (int dx : new int[] {-2, 2, 8, 14}) level.setBlockAndUpdate(at.offset(dx, 0, Math.max(0, dx / 5)), Blocks.TORCH.defaultBlockState());
                    }
                    BlockPos bed = Spots.safe(level, at, 6);
                    return bed != null && sleepsIn(s, (caves ? "dug-out " : "hillside ") + go, bed, null);
                })) slept++;
                context.waitTicks(5);
            }
            check(slept >= 5, "it should work in most places: " + slept);
        }
        log("NightmareClientTest finished");
    }

    /** Falls asleep somewhere and tries every kind of wrong thing there many times. Everything has to be put right each time, and be in reach. */
    private static boolean sleepsIn(MinecraftServer server, String what, BlockPos bed, Boolean should) {
        ServerPlayer p = player(server);
        p.teleportTo(server.overworld(), bed.getX() + 0.5, bed.getY(), bed.getZ() + 0.5, Set.of(), 0, 0, true);
        long before = System.nanoTime();
        boolean asleep = Nightmare.begin(p);
        long took = (System.nanoTime() - before) / 1000000;
        if (!asleep) {
            DreamCopy copy = new DreamCopy(server.overworld(), server.getLevel(Nightmare.LEVEL), bed, "test");
            log(what + " at " + bed + ", player at " + p.position() + " in " + p.level().dimension() + ": " + copy.spots.size() + " spots, dream " + Nightmare.dream + ", there " + server.overworld().getBlockState(bed) + " on " + server.overworld().getBlockState(bed.below()));
        }
        check(should == null || asleep == should, what + (asleep ? " shouldn't have worked" : " should have worked"));
        if (!asleep) {
            check(p.level() == server.overworld() && !p.hasAttached(Nightmare.BED), what + ": they should be left where they were");
            log(what + ": no nightmare here");
            return false;
        }
        Nightmare.Dream d = Nightmare.dream;
        String clean = null;
        Set<Nightmare.Kind> seen = new java.util.TreeSet<>();
        for (int i = 0; i < 60; i++) {
            check(!d.wrong.isEmpty(), what + ": nothing's wrong");
            seen.add(d.kind);
            BlockPos at = d.wrong.keySet().iterator().next();
            check(d.copy.spots.stream().anyMatch(s -> Vec3.atBottomCenterOf(s.pos()).add(0, 1.62, 0).distanceTo(Vec3.atCenterOf(at)) < 3), what + ": out of reach: " + d.kind + " at " + at);
            String now = blocks(d, true);
            if (clean == null) clean = now;
            check(now.equals(clean), what + ": something wasn't put right after " + d.kind);
            check(Nightmare.place(p), what + ": nowhere for the next one");
        }
        log(what + ": " + d.need + " to find, " + d.home.size() + " home spots of " + d.copy.spots.size() + ", " + d.lit + " lights, " + took + " ms, kinds " + seen);
        Nightmare.leave(p, null);
        check(p.level() == server.overworld(), what + ": they should wake");
        return true;
    }

    /** All the blocks in the dream as a number, with what's wrong now counted as what was there before. */
    private static String blocks(Nightmare.Dream d, boolean right) {
        long sum = 0;
        for (Nightmare.Dream dream : List.of(d)) for (BlockPos pos : BlockPos.betweenClosed(dream.copy.box.minX(), dream.copy.box.minY(), dream.copy.box.minZ(), dream.copy.box.maxX(), dream.copy.box.maxY(), dream.copy.box.maxZ())) {
            var state = right && dream.wrong.containsKey(pos) ? dream.wrong.get(pos) : dream.copy.dream.getBlockState(pos);
            sum = sum * 31 + net.minecraft.world.level.block.Block.getId(state);
        }
        return Long.toString(sum);
    }

    private static Vec3 beside(BlockPos wrong) {
        return Nightmare.dream.copy.spots.stream().map(DreamCopy.Spot::pos).filter(p -> !p.equals(wrong) && !p.equals(wrong.above()) && !p.equals(wrong.below()))
                .min(java.util.Comparator.comparingDouble(p -> Math.abs(p.distSqr(wrong) - 4))).map(Vec3::atBottomCenterOf).orElseThrow();
    }

    private static void give(ServerPlayer player) {
        player.getInventory().clearContent();
        player.getInventory().setItem(0, new ItemStack(Items.DIAMOND_PICKAXE));
        player.getInventory().setItem(1, new ItemStack(Items.DIAMOND, 7));
        player.getInventory().setItem(2, new ItemStack(Items.DIRT, 32));
    }

    private static boolean empty(MinecraftServer server) {
        for (Entity e : server.getLevel(Nightmare.LEVEL).getAllEntities()) if (!e.isRemoved()) return false;
        return true;
    }

    private static int frames(ServerLevel level) {
        int n = 0;
        for (Entity e : level.getAllEntities()) if (e instanceof ItemFrame frame && frame.getItem().is(Items.DIAMOND)) n++;
        return n;
    }

    private static void use(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
    }

    /** Every block round the real house, and everything in its chests and on its walls. */
    private static String real(MinecraftServer server) {
        ServerLevel level = server.overworld();
        List<String> all = new ArrayList<>();
        long sum = 0;
        for (BlockPos pos : BlockPos.betweenClosed(corner.offset(-30, -4, -30), corner.offset(38, 25, 38))) {
            sum = sum * 31 + net.minecraft.world.level.block.Block.getId(level.getBlockState(pos));
            if (level.getBlockEntity(pos) instanceof Container held) for (int i = 0; i < held.getContainerSize(); i++) all.add(held.getItem(i).toString());
        }
        for (Entity e : level.getEntities((Entity) null, new AABB(corner).inflate(30), e -> e instanceof ItemFrame)) all.add(e.getStringUUID() + ((ItemFrame) e).getItem());
        return sum + " " + all;
    }

    /** A house with one of everything that could go wrong. */
    private static void build(MinecraftServer server) {
        ServerLevel level = server.overworld();
        corner = player(server).blockPosition().offset(8, 5, 8);
        box(level, corner.offset(-8, -6, -8), corner.offset(16, 0, 16), Blocks.DIRT);     // a mound, with room for a cellar in it
        Kit.house(level, corner);
        level.setBlockAndUpdate(corner.offset(7, 1, 1), Blocks.TORCH.defaultBlockState());
        level.setBlockAndUpdate(corner.offset(7, 1, 4), Blocks.LANTERN.defaultBlockState());
        var bed = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH);
        level.setBlock(corner.offset(2, 1, 2), bed.setValue(BedBlock.PART, BedPart.FOOT), 2 | 16);
        level.setBlock(corner.offset(2, 1, 1), bed.setValue(BedBlock.PART, BedPart.HEAD), 2 | 16);
        level.setBlockAndUpdate(corner.offset(5, 1, 6), Blocks.CHEST.defaultBlockState());
        ((Container) level.getBlockEntity(corner.offset(5, 1, 6))).setItem(4, new ItemStack(Items.DIAMOND, 20));
        level.setBlockAndUpdate(corner.offset(1, 1, 7), Blocks.BARREL.defaultBlockState());
        ((Container) level.getBlockEntity(corner.offset(1, 1, 7))).setItem(0, new ItemStack(Items.NETHERITE_SWORD));
        level.setBlock(corner.offset(7, 1, 7), Blocks.NETHER_PORTAL.defaultBlockState(), 2 | 16);
        level.setBlock(corner.offset(12, 0, 4), Blocks.LAVA.defaultBlockState(), 2 | 16);
        // Dynamite that's one nudge from going off, and sand with nothing under it.
        level.setBlock(corner.offset(-6, 1, 4), Blocks.TNT.defaultBlockState(), 2 | 16 | 512);
        level.setBlock(corner.offset(-7, 1, 4), Blocks.REDSTONE_BLOCK.defaultBlockState(), 2 | 16 | 512);
        level.setBlock(corner.offset(-6, 6, 8), Blocks.SAND.defaultBlockState(), 2 | 16 | 512);
        ItemFrame frame = new ItemFrame(level, corner.offset(4, 2, 1), Direction.SOUTH);
        frame.setItem(new ItemStack(Items.DIAMOND));
        level.addFreshEntity(frame);
        var stand = EntityTypes.ARMOR_STAND.create(level, EntitySpawnReason.EVENT);
        stand.snapTo(corner.getX() + 6.5, corner.getY() + 1, corner.getZ() + 1.5, 0, 0);
        level.addFreshEntity(stand);
        // A cellar, down a ladder.
        box(level, corner.offset(3, -5, 2), corner.offset(9, -1, 8), Blocks.STONE_BRICKS);
        box(level, corner.offset(4, -4, 3), corner.offset(8, -2, 7), Blocks.AIR);
        level.setBlockAndUpdate(corner.offset(8, -4, 7), Blocks.TORCH.defaultBlockState());
        for (int up = -4; up <= 0; up++) level.setBlock(corner.offset(4, up, 3), Blocks.LADDER.defaultBlockState().setValue(LadderBlock.FACING, Direction.EAST), 2 | 16);
    }
}
