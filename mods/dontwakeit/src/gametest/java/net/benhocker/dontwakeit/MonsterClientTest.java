package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.benhocker.dontwakeit.block.MineLampBlock;
import net.benhocker.dontwakeit.entity.MinerEntity;
import net.benhocker.dontwakeit.entity.PitEntity;
import net.benhocker.dontwakeit.entity.PitEntity.Kind;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** The ones that can be killed, in a peaceful world, where nothing else would be there at all. */
public class MonsterClientTest implements FabricClientGameTest {
    private static BlockPos floor;

    @Override
    public void runTest(ClientGameTestContext context) {
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            for (String line : new String[] {"gamemode survival @a", "gamerule spawn_mobs false", "gamerule advance_time false", "gamerule natural_health_regeneration false", "difficulty peaceful", "time set 18000"}) server.runCommand(line);
            server.runOnServer(s -> {
                Config.setMonsters(true);
                Haunt.setEnabled(s, true);
                state(s).awake = true;
                state(s).signIn = state(s).baitIn = 100000000;
                state(s).nextCatch = Long.MAX_VALUE / 2;
                HelpState.get(s).next = 1000000000;
                // A room of our own, with a roof, and no light in it.
                floor = player(s).blockPosition().offset(0, 40, 0);
                box(player(s).level(), floor.offset(-12, -1, -12), floor.offset(12, 5, 12), Blocks.STONE);
                box(player(s).level(), floor.offset(-11, 0, -11), floor.offset(11, 4, 11), Blocks.AIR);
                goTo(s, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, 0, 0);
            });
            context.waitTicks(20);
            given(context, server);
            snuffer(context, server);
            foreman(context, server);
            helped(context, server);
            him(context, server);
            above(context, server);
            mine(context, server);
            often(context, server);
        } finally {
            Config.setMonsters(false);
            Config.setPace(Pace.SLOW, false);
        }
        log("MonsterClientTest finished");
    }

    private static PitEntity put(MinecraftServer server, Kind kind, double x, double z) {
        PitEntity monster = Monsters.type(kind).create(player(server).level(), EntitySpawnReason.EVENT);
        monster.snapTo(floor.getX() + x, floor.getY(), floor.getZ() + z, 180, 0);
        monster.dress(1);
        player(server).level().addFreshEntity(monster);
        return monster;
    }

    /** Turns to face it, without moving. */
    private static void look(ClientGameTestContext context, TestServerContext server, PitEntity at) {
        server.runOnServer(s -> {
            var way = at.getBoundingBox().getCenter().subtract(player(s).getEyePosition());
            goTo(s, player(s).getX(), player(s).getY(), player(s).getZ(), (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
        });
        context.waitTicks(3);
    }

    private static void fresh(TestServerContext server) {
        server.runOnServer(s -> {
            Monsters.clear(s);
            player(s).setHealth(20);
            player(s).setShiftKeyDown(false);
            player(s).getInventory().clearContent();
            for (ItemEntity item : player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(40))) item.discard();
            goTo(s, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, 0, 0);
        });
    }

    /** How much one blow takes off, in this state. */
    private static float blow(MinecraftServer server, PitEntity monster) {
        monster.setHealth(monster.getMaxHealth());
        monster.setInvulnerableTime(0);
        monster.hurtServer(player(server).level(), player(server).damageSources().playerAttack(player(server)), 2);
        return monster.getMaxHealth() - monster.getHealth();
    }

    private static String dropped(ServerPlayer player) {
        Map<String, Integer> all = new TreeMap<>();
        for (ItemEntity item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(40))) all.merge(item.getItem().getItem().toString(), item.getItem().getCount(), Integer::sum);
        // Or in your pockets already.
        for (ItemStack stack : player.getInventory()) if (!stack.isEmpty()) all.merge(stack.getItem().toString(), stack.getCount(), Integer::sum);
        return all.toString();
    }

    // ----------------------------------------------------------------

    private static void given(ClientGameTestContext context, TestServerContext server) {
        PitEntity[] one = {null};
        server.runOnServer(s -> one[0] = put(s, Kind.GIVEN, 0.5, 9.5));
        context.waitTicks(30);
        context.takeScreenshot("monster-given-far");
        int ticks = until(context, server, 400, "one of the given to get to you", s -> player(s).getHealth() < 20);
        server.runOnServer(s -> {
            check(one[0].isAlive(), "still there, peaceful or not");
            check(player(s).getHealth() == 18, "a gentle one: " + player(s).getHealth());
            check(!one[0].helpless(), "it's dark");
        });
        context.waitTicks(100);
        log("the given: first blow after " + ticks + " ticks, five seconds later " + server.computeOnServer(s -> player(s).getHealth()) + " of 20 left, in a peaceful world");
        server.runCommand("effect give @a minecraft:night_vision infinite 0 true");
        server.runOnServer(s -> {
            one[0].discard();
            one[0] = put(s, Kind.GIVEN, 0.5, 4.5);
        });
        context.waitTicks(20);
        look(context, server, one[0]);
        context.takeScreenshot("monster-given");
        // In the dark, and then with a torch in your hand.
        server.runOnServer(s -> check(blow(s, one[0]) == 2, "an ordinary blow"));
        server.runOnServer(s -> player(s).setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH)));
        until(context, server, 200, "it to come near the torch", s -> one[0].helpless());
        context.takeScreenshot("monster-given-light");
        server.runOnServer(s -> {
            check(blow(s, one[0]) == 4, "twice as bad in the light");
            one[0].hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 100);
        });
        context.waitTicks(30);
        String loot = server.computeOnServer(s -> dropped(player(s)));
        log("the given dropped " + loot);
        check(loot.contains("coal") && loot.contains("raw_iron"), "it should leave something: " + loot);
        fresh(server);
    }

    private static void snuffer(ClientGameTestContext context, TestServerContext server) {
        PitEntity[] one = {null};
        server.runOnServer(s -> {
            one[0] = put(s, Kind.SNUFFER, 0.5, 5.5);
            player(s).level().setBlockAndUpdate(floor.offset(3, 0, 3), Blocks.TORCH.defaultBlockState());
        });
        context.waitTicks(25);
        look(context, server, one[0]);
        context.takeScreenshot("monster-snuffer");
        until(context, server, 400, "it to nip", s -> player(s).getHealth() < 20);
        server.runOnServer(s -> check(player(s).getHealth() == 19 && one[0].isAlive(), "a small bite: " + player(s).getHealth()));
        // What fell out of somebody isn't bait. What's thrown is.
        server.runOnServer(s -> player(s).level().addFreshEntity(new ItemEntity(player(s).level(), floor.getX() + 5.5, floor.getY(), floor.getZ() + 0.5, new ItemStack(Items.TORCH, 5))));
        context.waitTicks(80);
        server.runOnServer(s -> {
            check(!one[0].helpless() && dropped(player(s)).contains("torch=5"), "it leaves your things alone: " + dropped(player(s)));
            for (ItemEntity item : player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(40))) item.discard();
            goTo(s, floor.getX() + 0.5, floor.getY(), floor.getZ() + 0.5, 0, 25);
            player(s).drop(new ItemStack(Items.TORCH, 3), true, Prediction.SERVER_ONLY);
        });
        until(context, server, 200, "it to go for the torch", s -> one[0].helpless());
        context.waitTicks(4);
        look(context, server, one[0]);
        context.takeScreenshot("monster-snuffer-torch");
        server.runOnServer(s -> {
            check(dropped(player(s)).contains("torch=2"), "it takes one: " + dropped(player(s)));
            float took = blow(s, one[0]);
            check(took == 6, "helpless while it chews: " + took);
            check(player(s).level().getBlockState(floor.offset(3, 0, 3)).is(Blocks.TORCH), "a torch you've put up isn't for eating");
            one[0].hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 100);
            one[0].setInvulnerableTime(0);
            one[0].hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 100);
        });
        context.waitTicks(30);
        String loot = server.computeOnServer(s -> dropped(player(s)));
        log("the snuffer dropped " + loot);
        check(loot.contains("glowstone_dust"), "it should leave something: " + loot);
        server.runOnServer(s -> player(s).level().setBlockAndUpdate(floor.offset(3, 0, 3), Blocks.AIR.defaultBlockState()));
        fresh(server);
    }

    private static void foreman(ClientGameTestContext context, TestServerContext server) {
        PitEntity[] one = {null};
        server.runOnServer(s -> one[0] = put(s, Kind.FOREMAN, 0.5, 6.5));
        context.waitTicks(150);
        look(context, server, one[0]);
        context.takeScreenshot("monster-foreman");
        server.runOnServer(s -> {
            check(player(s).getHealth() == 20 && one[0].helpless(), "stand still and he can't find you");
            float took = blow(s, one[0]);
            check(took == 6, "a blow he didn't hear coming: " + took);
            one[0].discard();
            one[0] = put(s, Kind.FOREMAN, 0.5, 8.5);
        });
        // Creeping.
        context.getInput().holdKey(options -> options.keyShift);
        context.waitTicks(45);
        context.getInput().holdKey(options -> options.keyLeft);
        context.waitTicks(40);
        context.getInput().releaseKey(options -> options.keyLeft);
        server.runOnServer(s -> check(one[0].helpless(), "creeping makes no noise"));
        context.getInput().releaseKey(options -> options.keyShift);
        // And then not creeping.
        context.getInput().holdKey(options -> options.keyRight);
        until(context, server, 60, "him to hear", s -> !one[0].helpless());
        context.getInput().releaseKey(options -> options.keyRight);
        for (int i = 0; i < 12 && server.computeOnServer(s -> player(s).getHealth() == 20); i++) {
            context.getInput().holdKey(i % 2 == 0 ? options -> options.keyLeft : options -> options.keyRight);
            context.waitTicks(12);
            context.getInput().releaseKey(i % 2 == 0 ? options -> options.keyLeft : options -> options.keyRight);
        }
        context.takeScreenshot("monster-foreman-near");
        log("the foreman, once he'd heard: " + server.computeOnServer(s -> player(s).getHealth()) + " of 20 left");
        server.runOnServer(s -> {
            check(player(s).getHealth() < 20 && player(s).getHealth() >= 13, "he should have hit once or twice: " + player(s).getHealth());
            one[0].setInvulnerableTime(0);
            one[0].hurtServer(player(s).level(), player(s).damageSources().playerAttack(player(s)), 200);
        });
        context.waitTicks(30);
        String loot = server.computeOnServer(s -> dropped(player(s)));
        log("the foreman dropped " + loot);
        check(loot.contains("diamond") && loot.contains("gold_ingot"), "he's worth it: " + loot);
        fresh(server);
    }

    /** Helpers take them on. */
    private static void helped(ClientGameTestContext context, TestServerContext server) {
        PitEntity[] all = {null, null};
        server.runOnServer(s -> {
            Helpers.join(player(s), HelpState.get(s));
            HelpState.get(s).member(0).bag.addItem(new ItemStack(Items.IRON_SWORD));
            HelpState.get(s).next = 1000000000;
        });
        until(context, server, 400, "them to turn up", s -> HelpState.get(s).member(0).body != null);
        server.runOnServer(s -> {
            HelpState.get(s).member(0).body.teleportTo(floor.getX() - 1.5, floor.getY(), floor.getZ() + 0.5);
            all[0] = put(s, Kind.GIVEN, 0.5, 8.5);
            all[1] = put(s, Kind.SNUFFER, 3.5, 8.5);
        });
        int ticks = until(context, server, 1200, "them to deal with it", s -> !all[0].isAlive() && !all[1].isAlive());
        log("biscuit_dan saw off two in " + ticks + " ticks, with " + server.computeOnServer(s -> HelpState.get(s).member(0).body == null ? "nothing" : HelpState.get(s).member(0).body.getHealth()) + " health left");
        server.runOnServer(s -> HelpState.get(s).off = true);
        context.waitTicks(20);
        fresh(server);
    }

    /** One hunter at a time: when he's here they stop, and neither starts a hunt or sends more. */
    private static void him(ClientGameTestContext context, TestServerContext server) {
        PitEntity[] one = {null};
        server.runOnServer(s -> {
            check(!Others.chasing(player(s)), "nobody's after you");
            one[0] = put(s, Kind.GIVEN, 0.5, 9.5);
            check(Others.chasing(player(s)) && !Others.hunted(player(s)), "The Mimic waits for these too");
            Hunt.spawnAt(player(s), MinerEntity.Mode.BEHIND, player(s).position().add(0, 0, -6));
        });
        context.waitTicks(70);
        double before = server.computeOnServer(s -> one[0].getZ());
        context.waitTicks(60);
        server.runOnServer(s -> {
            check(Math.abs(one[0].getZ() - before) < 0.3 && player(s).getHealth() == 20, "they should wait while he's here");
            Hunt.clear(s);
        });
        until(context, server, 300, "it to come on again", s -> player(s).getHealth() < 20);
        // Paid off, or by day, or switched off: gone.
        server.runOnServer(s -> state(s).quietUntil = Haunt.clock(s) + Haunt.DAY);
        until(context, server, 10, "a quiet to send them away", s -> !one[0].isAlive());
        server.runOnServer(s -> {
            state(s).quietUntil = 0;
            one[0] = put(s, Kind.GIVEN, 0.5, 9.5);
        });
        context.waitTicks(5);
        server.runOnServer(s -> check(one[0].isAlive(), "it's still night"));
        server.runCommand("time set 1000");
        until(context, server, 10, "morning to send them away", s -> !one[0].isAlive());
        server.runCommand("time set 18000");
        server.runOnServer(s -> {
            one[0] = put(s, Kind.GIVEN, 0.5, 9.5);
            Config.setMonsters(false);
        });
        until(context, server, 10, "the switch to send them away", s -> !one[0].isAlive());
        server.runOnServer(s -> Config.setMonsters(true));
        fresh(server);
    }

    /** Outside your house, and in Lull after dark. */
    private static void above(ClientGameTestContext context, TestServerContext server) {
        BlockPos ground = server.computeOnServer(s -> Spots.surface(player(s).level(), floor.getX() + 60, floor.getZ()));
        server.runOnServer(s -> {
            goTo(s, ground.getX() + 0.5, ground.getY(), ground.getZ() + 0.5, 0, 0);
            check(Monsters.place(player(s)) == null, "nobody lives here");
            Kit.house(player(s).level(), ground.offset(-4, -1, -4));
        });
        context.waitTicks(5);
        server.runCommand("execute as @p at @p run spawnpoint @p ~2 ~ ~2");
        server.runCommand("time set 6000");
        context.waitTicks(2);
        server.runOnServer(s -> check(Monsters.place(player(s)) == null, "not by day"));
        server.runCommand("time set 18000");
        context.waitTicks(2);
        server.runOnServer(s -> {
            check(Monsters.place(player(s)) == Monsters.Place.HOME, "home, at night");
            int came = 0;
            for (int i = 0; i < 20; i++) {
                PitEntity one = Monsters.spawn(player(s), Kind.GIVEN);
                if (one == null) continue;
                came++;
                check(one.distanceTo(player(s)) > 12 && player(s).level().canSeeSky(one.blockPosition()) && player(s).level().getBlockState(one.blockPosition().below()).is(Blocks.GRASS_BLOCK),
                        "out on the grass, not on the roof: " + one.blockPosition() + " from " + ground);
                one.discard();
            }
            check(came >= 15, "there's all that grass: " + came);
        });
        // It can't get in, and it doesn't break in.
        PitEntity[] one = {null};
        server.runOnServer(s -> one[0] = Monsters.spawn(player(s), Kind.GIVEN));
        context.waitTicks(400);
        server.runOnServer(s -> {
            check(player(s).getHealth() == 20 && one[0].isAlive() && !new net.minecraft.world.phys.AABB(ground).inflate(3).contains(one[0].position()), "a shut door keeps it out");
            log("at home: it waited outside, " + one[0].distanceTo(player(s)) + " blocks away, for twenty seconds");
            one[0].discard();
            check(Lull.visit(player(s)), "no room for Lull");
        });
        context.waitTicks(10);
        server.runOnServer(s -> {
            check(Monsters.place(player(s)) == Monsters.Place.LULL, "Lull, after dark");
            int came = 0;
            for (int i = 0; i < 20; i++) if (Monsters.spawn(player(s), Kind.GIVEN) != null) came++;
            check(came >= 10, "they should find somewhere in Lull: " + came);
            log("in Lull: " + came + " of 20 tries found somewhere");
            Monsters.clear(s);
        });
    }

    /** The one that eats lamps, where there are some. */
    private static void mine(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> Mine.enter(player(s)));
        context.waitTicks(60);
        BlockPos[] lamp = {null};
        server.runOnServer(s -> {
            MineState mine = Mine.state(s);
            int cell = 0;
            while (Mine.special(mine, 0, cell) || !Spots.canStand(Mine.level(s), Mine.middle(0, cell))) cell++;
            lamp[0] = Mine.lampAt(0, cell);
            BlockPos at = Mine.middle(0, cell);
            goTo(s, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        });
        context.waitTicks(20);
        server.runOnServer(s -> {
            Mine.level(s).setBlockAndUpdate(lamp[0], Things.MINE_LAMP.defaultBlockState().setValue(MineLampBlock.LIT, true));
            PitEntity one = Things.SNUFFER.create(Mine.level(s), EntitySpawnReason.EVENT);
            one.snapTo(player(s).getX() + 1, player(s).getY(), player(s).getZ(), 0, 0);
            Mine.level(s).addFreshEntity(one);
        });
        int ticks = until(context, server, 300, "the lamp to go out", s -> !Mine.level(s).getBlockState(lamp[0]).getValue(MineLampBlock.LIT));
        log("a lamp put out after " + ticks + " ticks");
        server.runOnServer(s -> {
            BlockPos lift = Mine.lampAt(0, Mine.state(s).lift);
            BlockPos by = Mine.lampNear(Mine.level(s), lift.below(2));
            check(!lift.equals(by), "never the one over the lift");
            Monsters.clear(s);
        });
    }

    /** How often they come by themselves, at both paces, with a player who sees every one of them off. */
    private static void often(ClientGameTestContext context, TestServerContext server) {
        for (Pace pace : new Pace[] {Pace.ACTION, Pace.SLOW}) for (int level = 0; level < Mine.FLOORS; level += 2) {
            int floor = level;
            server.runOnServer(s -> {
                Config.setPace(pace, false);
                Monsters.forget();
                state(s).nextCatch = 0;
                BlockPos at = Mine.middle(floor, Mine.state(s).lift);
                goTo(s, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            });
            context.waitTicks(20);
            server.runOnServer(s -> {
                List<String> came = new ArrayList<>();
                List<PitEntity> seen = new ArrayList<>();
                int most = 0, lots = 0;
                for (int tick = 0; tick < 12000; tick += 20) {
                    // Only this part's clock. The rest of the haunting has a test of its own.
                    clock(s);
                    Monsters.tick(player(s));
                    List<PitEntity> now = Monsters.near(player(s));
                    most = Math.max(most, now.size());
                    boolean fresh = false;
                    for (PitEntity one : now) if (!seen.contains(one)) {
                        seen.add(one);
                        came.add(one.kind().name());
                        fresh = true;
                    }
                    if (fresh) lots++;
                    if (tick % 1200 == 0) Monsters.clear(s);
                }
                log(pace + ", floor " + (floor + 1) + ": in ten minutes " + lots + " lots, " + came.size() + " monsters, never more than " + most + " at once: "
                        + came.stream().collect(java.util.stream.Collectors.groupingBy(k -> k, TreeMap::new, java.util.stream.Collectors.counting())));
                check(pace == Pace.ACTION ? lots >= 4 && lots <= 10 : lots >= 1 && lots <= 4, "too many or too few: " + lots);
                check(most <= 4, "too many at once: " + most);
                Monsters.clear(s);
            });
        }
    }

    /** The clock only looks once a second, on the second. */
    private static void clock(MinecraftServer server) {
        try {
            var field = MinecraftServer.class.getDeclaredField("tickCount");
            field.setAccessible(true);
            field.setInt(server, field.getInt(server) / 20 * 20 + 20);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
