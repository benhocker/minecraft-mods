package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.count;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.benhocker.dontwakeit.client.Effects;
import net.benhocker.dontwakeit.client.Outlines;
import net.benhocker.dontwakeit.entity.EyeEntity;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** The mine: that it can always be got through and out of, that it changes and what it never changes, his tools, and the scares. */
public class MineClientTest implements FabricClientGameTest {
    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            server.runCommand("gamemode survival @a");
            BlockPos start = server.computeOnServer(s -> {
                Haunt.setEnabled(s, true);
                state(s).signIn = state(s).baitIn = 1000000;
                return player(s).blockPosition();
            });

            // Down in the lift, and straight back up.
            long took = server.computeOnServer(s -> {
                long before = System.nanoTime();
                Mine.enter(player(s));
                return (System.nanoTime() - before) / 1000000;
            });
            log("the mine took " + took + " ms to build");
            server.runOnServer(s -> check(state(s).awake && Mine.in(player(s)), "going into the mine should wake it"));
            face(server, Mine.TOP, st -> st.lift, new Vec3(0, 0, 2.6), 180, 10);
            context.waitTicks(60);
            context.takeScreenshot("mine-lift");
            BlockPos bell = server.computeOnServer(s -> Mine.middle(Mine.TOP, Mine.state(s).lift));
            click(context, bell);
            until(context, server, 40, "the lift", s -> !Mine.in(player(s)));
            check(server.computeOnServer(s -> player(s).blockPosition().closerThan(start, 3)), "the lift should bring you back to where you were");

            // Dragged there: the middle floor, away from the lift.
            server.runOnServer(s -> {
                player(s).getInventory().clearContent();
                player(s).getInventory().add(new ItemStack(Items.DIAMOND_AXE));
                Catch.take(player(s));
            });
            until(context, server, 60, "being dragged down", s -> Mine.in(player(s)));
            context.waitTicks(90);
            context.takeScreenshot("mine-woken");
            server.runOnServer(s -> {
                check(Mine.floor(player(s).blockPosition()) == Mine.MIDDLE, "you should wake on the middle floor");
                check(MineState.apart(Mine.cell(player(s).blockPosition()), Mine.state(s).lift) >= 4, "and not next to the lift");
                check(count(player(s), Items.DIAMOND_AXE) == 0 && Catch.taken(player(s)).size() == 1, "the axe should be gone");
                Scares.clock(player(s));
                walkable(s, "as it was dug");
                chests(s, "as it was dug");
            });

            // A mine from before there were chests, with something of a player's where one would go: it stays, and the chests come once.
            server.runOnServer(s -> {
                ServerLevel mine = Mine.level(s);
                MineState state = Mine.state(s);
                List<BlockPos> were = state.chests;
                for (BlockPos pos : were) mine.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 256);
                BlockPos theirs = were.getFirst();
                mine.setBlockAndUpdate(theirs, Blocks.CRAFTING_TABLE.defaultBlockState());
                state.chests = null;
                Mine.state(s);
                check(mine.getBlockState(theirs).is(Blocks.CRAFTING_TABLE), "what a player built should stay");
                check(state.chests.size() == were.size() && !state.chests.contains(theirs), "the chests should go round it: " + state.chests);
                chests(s, "added to an old mine");
                String full = Kit.chests(s);
                state.chests = null;                // as if the game went down before that was saved
                Mine.state(s);
                check(Kit.chests(s).equals(full), "the same chests, not more of them");
            });
            // One of them, to look at.
            server.runOnServer(s -> {
                BlockPos chest = Mine.state(s).chests.getLast();
                BlockPos middle = Mine.middle(Mine.BOTTOM, Mine.cell(chest));
                Mine.level(s).setBlockAndUpdate(Mine.lampAt(Mine.BOTTOM, Mine.cell(chest)), Things.MINE_LAMP.defaultBlockState().setValue(net.benhocker.dontwakeit.block.MineLampBlock.LIT, true));
                Vec3 from = Vec3.atBottomCenterOf(middle).add(Integer.signum(middle.getX() - chest.getX()), 0, Integer.signum(middle.getZ() - chest.getZ())), to = Vec3.atCenterOf(chest).subtract(from.add(0, 1.62, 0));
                player(s).teleportTo(Mine.level(s), from.x, from.y, from.z, Set.of(), (float) Math.toDegrees(Math.atan2(to.z, to.x)) - 90, (float) -Math.toDegrees(Math.atan2(to.y, Math.hypot(to.x, to.z))), true);
            });
            context.waitTicks(30);
            context.takeScreenshot("mine-chest");
            click(context, server.computeOnServer(s -> Mine.state(s).chests.getLast()));
            context.waitTicks(15);
            context.takeScreenshot("mine-chest-open");
            check(context.computeOnClient(c -> c.player.containerMenu.slots.size()) == 63, "the chest should open");
            server.runOnServer(s -> player(s).closeContainer());
            context.waitTicks(5);

            // It changes, hundreds of times, and can always be walked through. What a player has touched stays.
            server.runOnServer(s -> {
                ServerLevel mine = Mine.level(s);
                MineState state = Mine.state(s);
                Maze maze = state.floors.get(Mine.BOTTOM);
                int torch = -1, dug = -1;
                for (int t = 0; t < Maze.TUNNELS; t++) {
                    if (maze.isOpen(t) && torch < 0) torch = t;
                    if (!maze.isOpen(t) && dug < 0) dug = t;
                }
                mine.setBlockAndUpdate(Mine.tunnelMiddle(Mine.BOTTOM, torch).below(), Blocks.TORCH.defaultBlockState());
                mine.setBlockAndUpdate(Mine.tunnelMiddle(Mine.BOTTOM, dug), Blocks.AIR.defaultBlockState());
                int changed = 0;
                String full = Kit.chests(s);
                for (int i = 0; i < 600; i++) {
                    for (int floor = 0; floor < Mine.FLOORS; floor++) if (Mine.shut(mine, state, floor, mine.getRandom().nextInt(Maze.TUNNELS))) changed++;
                    if (i % 100 == 99) walkable(s, "after " + changed + " changes");
                }
                log("the mine changed " + changed + " times");
                chests(s, "after " + changed + " changes");
                check(Kit.chests(s).equals(full), "nothing should have happened to the chests");
                check(changed > 200, "the mine hardly changed: " + changed);
                check(maze.isOpen(torch) && mine.getBlockState(Mine.tunnelMiddle(Mine.BOTTOM, torch).below()).is(Blocks.TORCH), "a tunnel with a torch in should have been left alone");
                check(!maze.isOpen(dug) && mine.getBlockState(Mine.tunnelMiddle(Mine.BOTTOM, dug)).isAir(), "rock somebody has dug into should have been left alone");
                // What you're looking at never changes, nor what you're standing in.
                for (int t = 0; t < Maze.TUNNELS; t++) {
                    if (!maze.isOpen(t) || t == torch) continue;
                    BlockPos in = Mine.tunnelMiddle(Mine.BOTTOM, t).below();
                    player(s).teleportTo(mine, in.getX() + 0.5, in.getY(), in.getZ() + 0.5, Set.of(), 0, 0, true);
                    check(!Mine.mayChange(mine, state, Mine.BOTTOM, t), "a tunnel mustn't shut on a player");
                    break;
                }
            });

            // By itself, while a player wanders about.
            server.runOnServer(s -> Mine.drag(player(s)));
            String before = tunnels(server);
            server.runOnServer(s -> player(s).setGameMode(net.minecraft.world.level.GameType.SPECTATOR));
            server.runOnServer(s -> player(s).setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
            context.waitTicks(500);
            check(!tunnels(server).equals(before), "it should change by itself");

            // To the bottom: the locker gives everything back, once there's room.
            face(server, Mine.BOTTOM, st -> st.grave, new Vec3(0, 0, 2.4), 180, 12);
            context.waitTicks(30);
            context.takeScreenshot("mine-grave");
            BlockPos grave = server.computeOnServer(s -> Mine.middle(Mine.BOTTOM, Mine.state(s).grave));
            server.runOnServer(s -> {
                state(s).quietUntil = Haunt.clock(s) + 100000;      // no miner for this part
                for (int i = 0; i < 36; i++) player(s).getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
                Mine.locker(player(s));
                check(Catch.taken(player(s)).size() == 1, "with a full bag it should stay in the locker");
                player(s).getInventory().clearContent();
            });
            context.waitTicks(5);
            click(context, grave.offset(3, 0, 1));
            until(context, server, 20, "the locker", s -> count(player(s), Items.DIAMOND_AXE) == 1 && Catch.taken(player(s)).isEmpty());
            click(context, grave.offset(-3, 0, 1));
            until(context, server, 20, "the tools", s -> count(player(s), Things.MINERS_PICK) == 1 && count(player(s), Things.MINERS_LAMP) == 1);
            context.waitTicks(10);
            click(context, grave.offset(-3, 0, 1));
            context.waitTicks(10);
            check(server.computeOnServer(s -> count(player(s), Things.MINERS_PICK)) == 1, "there's only one of each");

            // A keepsake at the cairn buys a day; it won't take more than about three.
            server.runOnServer(s -> {
                state(s).quietUntil = 0;
                state(s).wake = 500;
                player(s).getInventory().clearContent();
                player(s).getInventory().setSelectedSlot(0);
                player(s).getInventory().setItem(0, new ItemStack(Things.TIN_WHISTLE, 5));
            });
            for (int i = 0; i < 5; i++) {
                context.waitTicks(6);
                click(context, grave.offset(0, 0, -2));
            }
            context.waitTicks(6);
            server.runOnServer(s -> {
                double days = (state(s).quietUntil - Haunt.clock(s)) / (double) Haunt.DAY;
                check(days > 2.9 && days <= 3 && count(player(s), Things.TIN_WHISTLE) == 2, "three whistles should buy three days: " + days + ", left " + count(player(s), Things.TIN_WHISTLE));
                check(state(s).wake < 330, "and settle it: " + state(s).wake);
            });

            // His tools, and what each use costs.
            use(context, server, Things.MINERS_PICK);
            check(context.computeOnClient(c -> Outlines.count()) > 0, "the pick should find some ore down here");
            context.takeScreenshot("mine-ore-sense");
            face(server, Mine.TOP, st -> st.fakeLift[0], new Vec3(0, 0, 2.6), 180, 10);
            context.waitTicks(20);
            server.runOnServer(s -> {
                state(s).quietUntil = 0;
                state(s).wake = 100;
            });
            use(context, server, Things.MINERS_LAMP);
            check(context.computeOnClient(c -> Outlines.count()) > 0, "the lamp should show the false bell");
            check(server.computeOnServer(s -> state(s).wake) >= 104, "using it should stir the sleeper");
            context.takeScreenshot("mine-false-lift");
            click(context, server.computeOnServer(s -> Mine.middle(Mine.TOP, Mine.state(s).fakeLift[0])));
            until(context, server, 300, "the false bell to call him", s -> !Hunt.all(Mine.level(s)).isEmpty());
            check(server.computeOnServer(s -> Mine.in(player(s))), "a false bell goes nowhere");
            server.runOnServer(s -> Hunt.clear(s));

            // Every scare, in a place that suits it.
            for (String name : Scares.ALL) {
                boolean played = false;
                for (int i = 0; i < 40 && !played; i++) {
                    server.runOnServer(s -> {
                        Mine.drag(player(s));
                        int cell = Mine.cell(player(s).blockPosition());
                        Maze maze = Mine.state(s).floors.get(Mine.MIDDLE);
                        // Look down a tunnel: an open one, or for the eye a shut one.
                        for (int t : Maze.tunnels(cell)) if (maze.isOpen(t) != name.equals("eye")) {
                            Vec3 way = Vec3.atCenterOf(Mine.tunnelMiddle(Mine.MIDDLE, t)).subtract(Vec3.atCenterOf(Mine.middle(Mine.MIDDLE, cell)));
                            Vec3 at = Vec3.atBottomCenterOf(Mine.middle(Mine.MIDDLE, cell));
                            float yaw = (float) Math.toDegrees(Math.atan2(way.z, way.x)) - 90;
                            Vec3 back = new Vec3(way.x, 0, way.z).normalize().scale(name.equals("eye") ? -1.2 : 0);
                            player(s).teleportTo(Mine.level(s), at.x + back.x, at.y, at.z + back.z, Set.of(), yaw, 0, true);
                        }
                    });
                    context.waitTicks(4);
                    played = server.computeOnServer(s -> Scares.play(player(s), name));
                }
                check(played, "nowhere for " + name + " in forty tries");
                if (name.equals("behind")) {
                    context.waitTicks(40);
                    server.runOnServer(s -> check(Hunt.all(Mine.level(s)).size() == 1, "he should be behind you"));
                    server.runOnServer(s -> player(s).teleportTo(Mine.level(s), player(s).getX(), player(s).getY(), player(s).getZ(), Set.of(), player(s).getYRot() + 180, 0, true));
                    context.waitTicks(4);
                } else context.waitTicks(switch (name) {
                    case "lights" -> 0;
                    case "runs" -> 12;
                    case "hands" -> 65;
                    case "crowd" -> 52;
                    case "eye" -> EyeEntity.OPENS + 20;
                    default -> 6;
                });
                if (name.equals("lights")) until(context, server, 140, "the lights to finish", s -> !Hunt.all(Mine.level(s)).isEmpty());
                context.takeScreenshot("scare-" + name);
                context.waitTicks(130);
                check(context.computeOnClient(c -> Effects.lastSting()) != null, "no sting for " + name);
                server.runOnServer(s -> {
                    check(Hunt.all(Mine.level(s)).isEmpty(), "he should be gone after " + name);
                    check(Mine.level(s).getEntities(EntityTypeTest.forClass(EyeEntity.class), e -> true).isEmpty(), "the eye should be gone after " + name);
                });
            }

            // He finds you down here, and three catches later you've still got the rest.
            server.runOnServer(s -> {
                player(s).getInventory().clearContent();
                for (Item item : new Item[] {Items.IRON_AXE, Items.IRON_HOE, Items.IRON_SHOVEL, Items.IRON_SWORD, Items.IRON_PICKAXE, Items.IRON_HELMET, Items.BOW}) player(s).getInventory().add(new ItemStack(item));
                Mine.drag(player(s));
                MinerEntity miner = Hunt.spawn(player(s), MinerEntity.Mode.HUNT, 10, 25, 180, false);
                check(miner != null, "there should be somewhere for him to stand");
            });
            log("he found you in the mine after " + until(context, server, 900, "him to find you in the mine", s -> !Catch.taken(player(s)).isEmpty()) + " ticks");
            context.waitTicks(100);
            server.runOnServer(s -> {
                for (int i = 0; i < 8; i++) Catch.take(player(s));
                check(Catch.taken(player(s)).size() == 5, "he should stop at five things: " + Catch.taken(player(s)).size());
            });
            context.waitTicks(100);

            // Dying down here: back where you went in, with everything you had.
            server.runOnServer(s -> player(s).hurtServer(player(s).level(), player(s).damageSources().lava(), 1000));
            until(context, server, 20, "coming round", s -> !Mine.in(player(s)));
            server.runOnServer(s -> {
                ServerPlayer p = player(s);
                check(p.isAlive() && p.blockPosition().closerThan(start, 6), "you should come round where you went down: " + p.blockPosition() + " not " + start);
                check(p.getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).count() == 2, "with what you had left");
            });

            // Switched off while you're in it: out at once, everything back.
            server.runOnServer(s -> Mine.enter(player(s)));
            context.waitTicks(10);
            server.runOnServer(s -> Haunt.setEnabled(s, false));
            until(context, server, 30, "being let out", s -> !Mine.in(player(s)) && Catch.taken(player(s)).isEmpty());
            check(server.computeOnServer(s -> player(s).getInventory().getNonEquipmentItems().stream().filter(i -> !i.isEmpty()).count()) == 7, "everything should be back");
        }
        log("MineClientTest finished");
    }

    private static String tunnels(TestServerContext server) {
        return server.computeOnServer(s -> Mine.state(s).floors.stream().map(f -> f.tunnels().toString()).toList().toString());
    }

    private static void face(TestServerContext server, int floor, java.util.function.ToIntFunction<MineState> cell, Vec3 off, float yaw, float pitch) {
        server.runOnServer(s -> {
            Vec3 at = Vec3.atBottomCenterOf(Mine.middle(floor, cell.applyAsInt(Mine.state(s)))).add(off);
            player(s).teleportTo(Mine.level(s), at.x, at.y, at.z, Set.of(), yaw, pitch, true);
        });
    }

    private static void click(ClientGameTestContext context, BlockPos pos) {
        context.runOnClient(c -> c.gameMode.useItemOn(c.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false)));
        context.waitTicks(2);
    }

    private static void use(ClientGameTestContext context, TestServerContext server, Item item) {
        server.runOnServer(s -> {
            player(s).getInventory().setSelectedSlot(0);
            player(s).getInventory().setItem(0, new ItemStack(item));
        });
        context.waitTicks(5);
        context.runOnClient(c -> c.gameMode.useItem(c.player, InteractionHand.MAIN_HAND));
        context.waitTicks(8);
    }

    /** How far it is on foot, block by block, from each chest to the nearest other, and what's in them all. */
    private static void chests(MinecraftServer server, String when) {
        ServerLevel mine = Mine.level(server);
        List<Integer> walks = new java.util.ArrayList<>();
        java.util.Map<Item, Integer> found = new java.util.TreeMap<>(java.util.Comparator.comparing(Item::toString));
        for (int floor = 0; floor < Mine.FLOORS; floor++) {
            int on = floor, armored = 0;
            List<BlockPos> chests = Mine.state(server).chests.stream().filter(pos -> Mine.floor(pos) == on).toList();
            check(chests.size() >= 4, "only " + chests.size() + " chests on floor " + floor);
            for (BlockPos chest : chests) {
                var inside = (net.minecraft.world.level.block.entity.ChestBlockEntity) mine.getBlockEntity(chest);
                int things = 0;
                boolean armor = false;
                for (ItemStack stack : inside) if (!stack.isEmpty()) {
                    things++;
                    found.merge(stack.getItem(), stack.getCount(), Integer::sum);
                    armor |= stack.has(net.minecraft.core.component.DataComponents.EQUIPPABLE) && stack.isEnchanted();
                    check(!stack.is(Things.MINERS_PICK) && !stack.is(Things.MINERS_LAMP), "his tools don't belong in here");
                }
                check(things >= 3, "hardly anything in the chest at " + chest);
                if (armor) armored++;
                java.util.Map<BlockPos, Integer> far = new java.util.HashMap<>(java.util.Map.of(chest, 0));
                ArrayDeque<BlockPos> queue = new ArrayDeque<>(far.keySet());
                int walk = -1;
                while (!queue.isEmpty() && walk < 0) {
                    BlockPos pos = queue.poll();
                    for (Direction way : Direction.Plane.HORIZONTAL) {
                        BlockPos next = pos.relative(way);
                        if (!next.equals(chest) && chests.contains(next)) walk = far.get(pos) + 1;
                        if (Mine.floor(next) == floor && !far.containsKey(next) && Spots.canStand(mine, next)) {
                            far.put(next, far.get(pos) + 1);
                            queue.add(next);
                        }
                    }
                }
                check(walk > 0, "there's no way from the chest at " + chest);
                walks.add(walk);
            }
            log("floor " + floor + " " + when + ": " + chests.size() + " chests, " + armored + " with armor");
        }
        java.util.Collections.sort(walks);
        log("from each chest to the next, " + when + ": " + walks);
        log("in them: " + found);
        check(walks.stream().filter(w -> w < 45 || w > 75).count() <= 1, "the chests should be 45 to 75 blocks apart: " + walks);
    }

    /** Walks every block of every floor from the lift, and goes down every ladder. Nowhere may be cut off. */
    private static void walkable(MinecraftServer server, String when) {
        ServerLevel mine = Mine.level(server);
        MineState state = Mine.state(server);
        for (int floor = 0; floor < Mine.FLOORS; floor++) {
            BlockPos start = Mine.middle(floor, state.lift).south();
            Set<BlockPos> seen = new HashSet<>(List.of(start));
            ArrayDeque<BlockPos> queue = new ArrayDeque<>(seen);
            while (!queue.isEmpty()) {
                BlockPos pos = queue.poll();
                for (Direction way : Direction.Plane.HORIZONTAL) for (int up = -1; up <= 1; up++) {
                    BlockPos next = pos.relative(way).above(up);
                    if (Mine.floor(next) == floor && !seen.contains(next) && Spots.canStand(mine, next)) {
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
            for (int cell = 0; cell < Maze.CELLS; cell++) {
                BlockPos middle = Mine.middle(floor, cell);
                check(seen.contains(middle) || seen.contains(middle.south()), "cell " + cell + " of floor " + floor + " is cut off " + when);
            }
            if (floor == Mine.BOTTOM) continue;
            BlockPos ladder = Mine.middle(floor, state.down[floor]).offset(2, -2, 0);
            for (int i = 0; i < 18; i++) check(mine.getBlockState(ladder.below(i)).is(Blocks.LADDER), "the ladder down from floor " + floor + " is broken at " + i);
        }
    }
}
