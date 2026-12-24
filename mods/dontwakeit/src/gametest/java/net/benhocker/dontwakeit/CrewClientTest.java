package net.benhocker.dontwakeit;

import static net.benhocker.dontwakeit.Kit.box;
import static net.benhocker.dontwakeit.Kit.check;
import static net.benhocker.dontwakeit.Kit.goTo;
import static net.benhocker.dontwakeit.Kit.log;
import static net.benhocker.dontwakeit.Kit.player;
import static net.benhocker.dontwakeit.Kit.state;
import static net.benhocker.dontwakeit.Kit.until;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.benhocker.dontwakeit.HelpState.Member;
import net.benhocker.dontwakeit.entity.HelperEntity;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Helpers who listen to the chat, dig, feed themselves, fight properly, and have had enough of you. */
public class CrewClientTest implements FabricClientGameTest {
    private static final List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static BlockPos start;

    @Override
    public void runTest(ClientGameTestContext context) {
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> heard.add(message.getString()));
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            context.waitTicks(40);
            for (String line : new String[] {"gamemode survival @a", "gamerule spawn_mobs false", "gamerule advance_time false", "difficulty peaceful", "time set 1000"}) server.runCommand(line);
            start = server.computeOnServer(s -> player(s).blockPosition());
            server.runOnServer(s -> {
                Haunt.setEnabled(s, true);
                state(s).awake = true;
                state(s).signIn = state(s).baitIn = 1000000;
                state(s).quietUntil = Haunt.clock(s) + 5 * Haunt.DAY;
                Helpers.join(player(s), HelpState.get(s));
                HelpState.get(s).next = 1000000;
            });
            until(context, server, 400, "them to come over", s -> dan(s).body != null && dan(s).body.distanceTo(player(s)) < 6);
            context.waitTicks(80);
            chat(context, server);
            digging(context, server);
            trees(context, server);
            eating(context, server);
            fighting(context, server);
            tempers(context, server);
            liar(context, server);
            others(context, server);
        } finally {
            Config.setTurning(true);
        }
        log("CrewClientTest finished");
    }

    private static Member dan(MinecraftServer server) {
        return HelpState.get(server).member(0);
    }

    private static void type(ClientGameTestContext context, String line) {
        context.runOnClient(c -> c.getConnection().sendChat(line));
    }

    /** Types it and waits for what they say. */
    private static String say(ClientGameTestContext context, String line) {
        int before = heard.size();
        type(context, line);
        for (int i = 0; i < 160; i++) {
            context.waitTick();
            for (int j = before; j < heard.size(); j++) if (heard.get(j).startsWith("<biscuit_dan> ")) return heard.get(j).substring(14);
        }
        return null;
    }

    private static void near(ClientGameTestContext context, TestServerContext server) {
        until(context, server, 600, "them to be close", s -> dan(s).body != null && dan(s).body.distanceTo(player(s)) < 7);
    }

    private static Entity put(ServerLevel level, EntityType<? extends Entity> type, double x, double y, double z) {
        Entity entity = type.create(level, EntitySpawnReason.EVENT);
        entity.snapTo(x, y, z, 0, 0);
        level.addFreshEntity(entity);
        return entity;
    }

    // ----------------------------------------------------------------

    private static void chat(ClientGameTestContext context, TestServerContext server) {
        log("wiat here -> " + say(context, "wiat here"));
        server.runOnServer(s -> check(dan(s).waiting != null, "they should be waiting"));
        // Somebody else's line in the chat, put there the way The Mimic does it. It isn't one.
        server.runOnServer(s -> player(s).sendSystemMessage(Component.translatable("chat.type.text", player(s).getDisplayName(), Component.literal("dan follow me"))));
        context.waitTicks(60);
        server.runOnServer(s -> check(dan(s).waiting != null, "a line nobody typed shouldn't be obeyed"));
        log("ok dan come with me -> " + say(context, "ok dan come with me"));
        server.runOnServer(s -> check(dan(s).waiting == null, "they should be coming"));
        String day = say(context, "what day is it");
        server.runOnServer(s -> check(("day " + Haunt.clock(s) / Haunt.DAY + ". i've been counting").equals(day), "the day: " + day));
        for (String line : new String[] {"dan what are you carrying", "are you hungry", "wheres the miner", "thanks dan", "hello", "dan flibbertigibbet"}) {
            String answer = say(context, line);
            log(line + " -> " + answer);
            check(answer != null, "no answer to " + line);
        }
        // Not everything is for them.
        int[] answered = {0};
        for (String line : new String[] {"my house needs a roof", "the sky is blue", "i got some iron yesterday", "this pickaxe is bad", "we got attacked last night", "i like pizza"}) if (say(context, line) != null) answered[0]++;
        log("said something to " + answered[0] + " of 6 lines that weren't to anybody");
        check(answered[0] <= 2, "they shouldn't answer everything");
        // It takes two to accuse somebody.
        log("youre not dan -> " + say(context, "youre not dan"));
        log("no jk -> " + say(context, "no im kidding"));
        server.runOnServer(s -> {
            check(dan(s).body != null && !dan(s).left, "only a joke, so they stay");
            // With something in your hand.
            player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_CHESTPLATE));
        });
        int trust = server.computeOnServer(s -> dan(s).trust);
        log("here take this -> " + say(context, "here take this"));
        server.runOnServer(s -> {
            check(player(s).getMainHandItem().isEmpty() && dan(s).bag.countItem(Items.IRON_CHESTPLATE) == 1, "it should be in their bag, once");
            check(dan(s).trust > trust, "and be liked");
            dan(s).bag.addItem(new ItemStack(Items.LAPIS_LAZULI, 9));
            dan(s).bag.addItem(new ItemStack(Items.REDSTONE, 5));
        });
        near(context, server);
        log("give me the lapis -> " + say(context, "give me the lapis"));
        server.runOnServer(s -> check(Kit.count(player(s), Items.LAPIS_LAZULI) == 9 && dan(s).bag.countItem(Items.REDSTONE) == 5, "only what was asked for"));
        log("giv me ur stuff -> " + say(context, "giv me ur stuff"));
        server.runOnServer(s -> check(Kit.count(player(s), Items.REDSTONE) == 5 && dan(s).bag.countItem(Items.STONE_SWORD) == 1 && dan(s).bag.countItem(Items.BREAD) > 0, "what they've found, not what they need"));
    }

    private static Map<BlockPos, BlockState> snapshot(ServerLevel level, BlockPos a, BlockPos b) {
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (BlockPos pos : BlockPos.betweenClosed(a, b)) all.put(pos.immutable(), level.getBlockState(pos));
        return all;
    }

    private static void digging(ClientGameTestContext context, TestServerContext server) {
        BlockPos hill = start.offset(7, 0, -8), top = hill.offset(12, 8, 16);
        BlockPos[] ore = {hill.offset(0, 1, 4), hill.offset(0, 2, 4), hill.offset(1, 1, 7), hill.offset(0, 1, 11)};
        BlockPos mine = hill.offset(0, 1, 13), wet = hill.offset(0, 2, 8), wall = start.offset(-6, 0, 6);
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            box(level, hill, top, Blocks.STONE);
            for (BlockPos pos : ore) level.setBlockAndUpdate(pos, Blocks.IRON_ORE.defaultBlockState());
            // Lava behind this one, so nobody touches it.
            level.setBlockAndUpdate(wet, Blocks.IRON_ORE.defaultBlockState());
            level.setBlockAndUpdate(wet.east(), Blocks.LAVA.defaultBlockState());
            // A wall somebody built, with an ore in it.
            box(level, wall, wall.offset(4, 3, 0), Blocks.STONE);
            level.setBlockAndUpdate(wall.offset(2, 1, 0), Blocks.IRON_ORE.defaultBlockState());
            // One the player puts back where it was, with their own hand.
            ServerPlayer player = player(s);
            goTo(s, mine.getX() - 2.5, mine.getY() - 1, mine.getZ() + 0.5, -90, 0);
            level.setBlockAndUpdate(mine, Blocks.AIR.defaultBlockState());
            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_ORE));
            var hit = new BlockHitResult(Vec3.atCenterOf(mine.east()).add(-0.5, 0, 0), Direction.WEST, mine.east(), false);
            player.gameMode.useItemOn(player, level, player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            check(level.getBlockState(mine).is(Blocks.IRON_ORE), "it should have gone down");
        });
        context.waitTicks(5);
        server.runOnServer(s -> {
            check(Digs.placedByHand(s.overworld(), mine), "and be known for the player's");
            goTo(s, start.getX() + 3.5, start.getY(), start.getZ() + 0.5, -90, 0);
        });
        near(context, server);
        BlockPos a = start.offset(-10, -1, -12), b = start.offset(20, 9, 12);
        Map<BlockPos, BlockState> before = server.computeOnServer(s -> snapshot(s.overworld(), a, b));

        server.runCommand("gamerule mob_griefing false");
        log("not allowed: get me some iron -> " + say(context, "get me some iron"));
        server.runOnServer(s -> check(dan(s).job == null, "not when nothing may be broken"));
        server.runCommand("gamerule mob_griefing true");

        log("gte me some irn plz -> " + say(context, "gte me some irn plz"));
        server.runOnServer(s -> check(dan(s).job != null && dan(s).job.want == Hearing.Want.IRON, "they should be after iron"));
        context.waitTicks(60);
        context.takeScreenshot("helper-digging");
        int took = until(context, server, 2400, "four pieces of iron", s -> dan(s).bag.countItem(Items.RAW_IRON) >= 4);
        context.waitTicks(400);
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            Member dan = dan(s);
            int broken = 0;
            for (var entry : before.entrySet()) {
                BlockState now = level.getBlockState(entry.getKey());
                if (now == entry.getValue() || !entry.getValue().isSolidRender() || !now.isAir()) continue;
                broken++;
                check(entry.getKey().closerThan(ore[0], 3) || entry.getKey().closerThan(ore[2], 3) || entry.getKey().closerThan(ore[3], 3), "they broke " + entry.getValue() + " at " + entry.getKey().subtract(start));
            }
            check(dan.bag.countItem(Items.RAW_IRON) == 4, "four and no more: " + dan.bag.countItem(Items.RAW_IRON));
            check(level.getBlockState(mine).is(Blocks.IRON_ORE) && level.getBlockState(wet).is(Blocks.IRON_ORE) && level.getBlockState(wall.offset(2, 1, 0)).is(Blocks.IRON_ORE), "the player's, the wall's and the one by the lava should all be there");
            ItemStack pick = dan.bag.getItems().stream().filter(i -> i.is(Items.STONE_PICKAXE)).findFirst().orElseThrow();
            log("four pieces of iron in " + took + " ticks, " + broken + " blocks broken, pick worn by " + pick.getDamageValue());
            check(pick.getDamageValue() == broken, "one use for each");
            check(!level.getBlockState(player(s).blockPosition().below()).isAir(), "and never the ground under you");
        });
        log("stop mining -> " + say(context, "stop mining"));
        // A pick that's nearly gone goes.
        server.runOnServer(s -> {
            check(dan(s).job == null, "they should have stopped");
            dan(s).bag.getItems().stream().filter(i -> i.is(Items.STONE_PICKAXE)).forEach(i -> i.setDamageValue(i.getMaxDamage() - 2));
        });
        log("dig some stone -> " + say(context, "dig some stone"));
        until(context, server, 1200, "the pick to give out", s -> dan(s).bag.countItem(Items.STONE_PICKAXE) == 0);
        context.waitTicks(60);
        say(context, "dan stop");
        log("with no pick: mine with me -> " + say(context, "mine with me"));
        server.runOnServer(s -> {
            check(dan(s).job == null, "not with bare hands");
            dan(s).bag.addItem(new ItemStack(Items.IRON_PICKAXE));
        });
    }

    private static void trees(ClientGameTestContext context, TestServerContext server) {
        BlockPos tree = start.offset(-4, 0, -12), house = start.offset(-26, -1, -16);
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
            for (BlockPos pos : BlockPos.betweenClosed(tree.offset(-2, 3, -2), tree.offset(2, 5, 2))) level.setBlock(pos, leaves, 2 | 16);
            box(level, tree, tree.above(4), Blocks.OAK_LOG);
            Kit.house(level, house);
            box(level, house.offset(8, 1, 8), house.offset(8, 4, 8), Blocks.OAK_LOG);
            // A tree right up against the house stays too.
            box(level, house.offset(11, 1, 4), house.offset(11, 4, 4), Blocks.OAK_LOG);
            level.setBlock(house.offset(11, 5, 4), leaves, 2 | 16);
            goTo(s, start.getX() - 8.5, start.getY(), start.getZ() - 10.5, 180, 0);
        });
        near(context, server);
        log("chop down that tree -> " + say(context, "chop down that tree"));
        int took = until(context, server, 2400, "the tree to be down", s -> dan(s).bag.countItem(Items.OAK_LOG) >= 5);
        context.waitTicks(300);
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            for (int i = 1; i <= 4; i++) check(level.getBlockState(house.offset(8, i, 8)).is(Blocks.OAK_LOG) && level.getBlockState(house.offset(11, i, 4)).is(Blocks.OAK_LOG), "the house, and what's by it, should be as it was");
            log("a tree in " + took + " ticks");
        });
        say(context, "stop");
    }

    private static void eating(ClientGameTestContext context, TestServerContext server) {
        BlockPos field = start.offset(0, 0, 40);
        Entity[] beasts = new Entity[4];
        server.runOnServer(s -> {
            ServerLevel level = s.overworld();
            goTo(s, field.getX() + 0.5, field.getY(), field.getZ() + 0.5, 0, 0);
            // One in a pen, one with a name, one that's young, and one that's nobody's.
            box(level, field.offset(-16, 0, 4), field.offset(-12, 0, 8), Blocks.OAK_FENCE);
            box(level, field.offset(-15, 0, 5), field.offset(-13, 0, 7), Blocks.AIR);
            beasts[0] = put(level, EntityTypes.PIG, field.getX() - 13.5, field.getY(), field.getZ() + 6.5);
            beasts[1] = put(level, EntityTypes.COW, field.getX() + 4.5, field.getY(), field.getZ() + 5.5);
            beasts[1].setCustomName(Component.literal("Clover"));
            beasts[2] = put(level, EntityTypes.COW, field.getX() + 6.5, field.getY(), field.getZ() + 5.5);
            ((net.minecraft.world.entity.AgeableMob) beasts[2]).setAge(-20000);
            beasts[3] = put(level, EntityTypes.PIG, field.getX() + 9.5, field.getY(), field.getZ() + 8.5);
            Member dan = dan(s);
            for (int i = 0; i < 27; i++) if (Meals.plain(dan.bag.getItem(i))) dan.bag.setItem(i, ItemStack.EMPTY);
            dan.food = 5;
            level.setBlockAndUpdate(field.offset(12, 0, -4), Blocks.CAMPFIRE.defaultBlockState());
        });
        int took = until(context, server, 1500, "them to find their own dinner", s -> !beasts[3].isAlive());
        int trust = server.computeOnServer(s -> dan(s).trust);
        took += until(context, server, 600, "and eat it", s -> dan(s).food > 7);
        int ticks = took;
        server.runOnServer(s -> {
            check(beasts[0].isAlive() && beasts[1].isAlive() && beasts[2].isAlive(), "nobody's else's");
            log("caught and ate it in " + ticks + " ticks, food " + dan(s).food);
            // By a fire, what's raw doesn't stay raw.
            dan(s).food = 20;
            dan(s).bag.addItem(new ItemStack(Items.BEEF, 2));
            goTo(s, field.getX() + 12.5, field.getY(), field.getZ() - 6.5, 0, 0);
        });
        until(context, server, 600, "them to cook it", s -> dan(s).bag.countItem(Items.COOKED_BEEF) == 2);

        // Nothing at all to be had. They say so once, and that's all that happens.
        heard.clear();
        server.runOnServer(s -> {
            for (int i = 0; i < 27; i++) if (dan(s).bag.getItem(i).has(net.minecraft.core.component.DataComponents.FOOD)) dan(s).bag.setItem(i, ItemStack.EMPTY);
            goTo(s, field.getX() + 0.5, field.getY(), field.getZ() + 60.5, 0, 0);
            dan(s).food = 0;
        });
        context.waitTicks(1200);
        long moans = heard.stream().filter(line -> line.startsWith("<biscuit_dan>") && line.contains("hungry")).count();
        server.runOnServer(s -> {
            check(moans == 1, "said once: " + heard);
            check(dan(s).trust >= trust && dan(s).body != null && dan(s).body.isAlive() && dan(s).body.distanceTo(player(s)) < 12, "and still with you, no less friendly");
            player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BREAD, 3));
        });
        near(context, server);
        log("eat this -> " + say(context, "eat this"));
        until(context, server, 200, "them to eat it", s -> dan(s).food > 4 && dan(s).trust > trust);
        server.runOnServer(s -> {
            dan(s).food = 9;
            dan(s).bag.addItem(new ItemStack(Items.COOKED_BEEF, 8));
            HelperEntity body = dan(s).body;
            goTo(s, body.getX() + 2, body.getY(), body.getZ(), 90, 5);
            Helpers.talk(player(s), body);
        });
        context.waitForScreen(net.minecraft.client.gui.screens.dialog.DialogScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("helper-hunger");
        context.setScreen(() -> null);
    }

    private static void fighting(ClientGameTestContext context, TestServerContext server) {
        server.runCommand("difficulty normal");
        server.runCommand("time set 18000");
        server.runOnServer(s -> {
            Member dan = dan(s);
            for (Item item : new Item[] {Items.IRON_SWORD, Items.SHIELD, Items.BOW, Items.IRON_HELMET}) dan.bag.addItem(new ItemStack(item));
            dan.bag.addItem(new ItemStack(Items.ARROW, 20));
            dan.food = 20;
            var p = player(s);
            put(s.overworld(), EntityTypes.HUSK, p.getX() + 13, p.getY(), p.getZ() + 1);
        });
        until(context, server, 100, "them to draw a bow", s -> dan(s).body.getMainHandItem().is(Items.BOW) && dan(s).body.isUsingItem());
        context.takeScreenshot("helper-bow");
        until(context, server, 600, "it to be dead", s -> monsters(s) == 0);
        // They hold their fire if you're in the way, so it may take more than one.
        int tries = 1;
        for (; tries < 4 && server.computeOnServer(s -> dan(s).bag.countItem(Items.ARROW) == 20); tries++) {
            server.runOnServer(s -> put(s.overworld(), EntityTypes.HUSK, player(s).getX() + 13, player(s).getY(), player(s).getZ() + 1));
            until(context, server, 600, "it to be dead", s -> monsters(s) == 0);
        }
        log("shot at something with a bow in " + tries + " tries");
        server.runOnServer(s -> {
            check(dan(s).bag.countItem(Items.ARROW) < 20, "with arrows out of their own bag");
            check(dan(s).bag.countItem(Items.BOW) == 1 && dan(s).bag.countItem(Items.SHIELD) == 1, "and nothing gone");
            var p = player(s);
            // Dressed for it, like anybody would be: this one only stands there.
            p.setHealth(20);
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
            for (int i = 0; i < 4; i++) put(s.overworld(), EntityTypes.HUSK, p.getX() + 5, p.getY(), p.getZ() - 3 + i * 2);
        });
        boolean[] up = {false};
        int[] saved = {0};
        int took = until(context, server, 2400, "four at once to be dead", s -> {
            up[0] |= dan(s).body != null && dan(s).body.isBlocking();
            // The player only stands there and takes it, which nobody would. How often that would have been the end is worth knowing.
            if (player(s).getHealth() < 6) {
                saved[0]++;
                player(s).setHealth(20);
            }
            return monsters(s) == 0;
        });
        server.runOnServer(s -> log("four in " + took + " ticks, shield up: " + up[0] + ", their health " + dan(s).health + ", ours " + player(s).getHealth() + ", nearly dead " + saved[0] + " times"));
        check(up[0], "the shield should have been up");
        server.runOnServer(s -> {
            check(dan(s).body != null && saved[0] <= 3, "they're meant to look after you");
            player(s).setHealth(20);
            for (var slot : new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.CHEST, net.minecraft.world.entity.EquipmentSlot.LEGS}) player(s).setItemSlot(slot, ItemStack.EMPTY);
        });
        // Badly hurt, they get out of it.
        server.runOnServer(s -> {
            check(dan(s).body != null, "alive");
            for (Item item : new Item[] {Items.BOW, Items.COOKED_BEEF}) for (int i = 0; i < 27; i++) if (dan(s).bag.getItem(i).is(item)) dan(s).bag.setItem(i, ItemStack.EMPTY);
            var p = dan(s).body;
            put(s.overworld(), EntityTypes.HUSK, p.getX() + 1.5, p.getY(), p.getZ());
            // As if it had just hit them. Left to itself it may never get to: they back off from a low health as it is.
            p.setLastHurtByMob((net.minecraft.world.entity.LivingEntity) husks(s).getFirst());
            p.setHealth(5);
        });
        context.waitTicks(50);
        server.runOnServer(s -> {
            double far = monsters(s) == 0 ? 99 : husks(s).getFirst().distanceTo(dan(s).body);
            log("hurt, and " + far + " blocks from it two seconds later");
            check(dan(s).body != null && far > 3, "they should be getting away: " + far);
            husks(s).forEach(Entity::discard);
            player(s).setHealth(20);
            dan(s).body.setHealth(20);
        });
        log("fight! -> " + say(context, "attack!"));
        server.runCommand("difficulty peaceful");
        server.runCommand("time set 1000");
        context.waitTicks(10);
    }

    private static List<? extends Entity> husks(MinecraftServer s) {
        return s.overworld().getEntities(EntityTypes.HUSK, Entity::isAlive);
    }

    private static int monsters(MinecraftServer s) {
        return husks(s).size();
    }

    /** Hits them, over and over, until something gives. How many it took, or -1. */
    private static int annoy(ClientGameTestContext context, TestServerContext server, int most) {
        for (int i = 1; i <= most; i++) {
            boolean angry = server.computeOnServer(s -> {
                if (dan(s).body == null) return true;
                goTo(s, dan(s).body.getX() + 1.5, dan(s).body.getY(), dan(s).body.getZ(), 90, 10);
                player(s).attack(dan(s).body);
                return dan(s).body == null || dan(s).body.angry();
            });
            if (angry) return i;
            context.waitTicks(30);
        }
        return -1;
    }

    private static void calm(MinecraftServer s) {
        dan(s).trust = Trust.START;
        dan(s).warned = 0;
        dan(s).hitAt = -10000;
        player(s).setHealth(20);
    }

    private static void tempers(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(CrewClientTest::calm);
        near(context, server);
        heard.clear();
        check(annoy(context, server, 1) < 0, "one hit is an accident");
        server.runOnServer(s -> check(dan(s).trust == Trust.START, "and costs nothing"));
        context.waitTicks(20);
        log("one hit: " + heard);
        // Rude, but only rude.
        for (int i = 0; i < 4; i++) type(context, "dan you are useless");
        context.waitTicks(60);
        server.runOnServer(s -> check(!dan(s).body.angry() && dan(s).warned == 0, "words never start one"));

        heard.clear();
        int hits = annoy(context, server, 30);
        log("then " + hits + " more before they'd had enough, saying: " + heard);
        check(hits >= 4 && hits < 25, "not for a few, and not for ever: " + hits);
        long warnings = heard.stream().filter(l -> l.contains("stop hitting me") || l.contains("on purpose") || l.contains("last time i'm saying it")).count();
        check(warnings == 2, "warned twice first: " + heard);
        context.waitTicks(15);
        context.takeScreenshot("helper-angry");
        server.runOnServer(s -> {
            check(Helpers.fighting(player(s)) && Others.chasing(player(s)) && Others.taken(player(s)), "and nobody else comes while it's on");
            goTo(s, player(s).getX(), player(s).getY(), player(s).getZ(), 0, 0);
        });
        int hurt = until(context, server, 200, "it to hurt, peaceful or not", s -> player(s).getHealth() < 20);
        context.waitTicks(100);
        server.runOnServer(s -> {
            log("hurt after " + hurt + " ticks; five seconds later " + player(s).getHealth() + " left of 20");
            check(player(s).getHealth() > 5, "there should be time to do something about it");
            // A present, dropped at their feet.
            var gift = player(s).drop(new ItemStack(Items.GOLD_INGOT), true, net.minecraft.util.Prediction.SERVER_ONLY);
            gift.snapTo(dan(s).body.position());
        });
        until(context, server, 100, "them to take it and stop", s -> !dan(s).body.angry());
        server.runOnServer(s -> {
            check(dan(s).bag.countItem(Items.GOLD_INGOT) == 1, "and keep it");
            calm(s);
        });
        context.waitTicks(60);
        log("given something: " + heard.getLast());

        // Walked away from.
        check(annoy(context, server, 30) > 0, "again");
        server.runOnServer(s -> goTo(s, player(s).getX() + 45, player(s).getY(), player(s).getZ(), 0, 0));
        until(context, server, 60, "them to let it go", s -> dan(s).body == null || !dan(s).body.angry());

        // Beaten.
        server.runOnServer(CrewClientTest::calm);
        near(context, server);
        check(annoy(context, server, 30) > 0, "and again");
        server.runOnServer(s -> player(s).getInventory().setItem(player(s).getInventory().getSelectedSlot(), new ItemStack(Items.DIAMOND_SWORD)));
        int gold = server.computeOnServer(s -> dan(s).bag.countItem(Items.RAW_IRON) + dan(s).bag.countItem(Items.GOLD_INGOT));
        int[] tries = {0}, swings = {0, 0};
        until(context, server, 600, "them to give in", s -> {
            if (dan(s).body == null) return true;
            player(s).setHealth(20);
            // Not every 20 ticks: that's how often the shield goes up, so it would meet every one of them or none.
            if (++tries[0] % 17 == 0) {
                goTo(s, dan(s).body.getX() + 1.5, dan(s).body.getY(), dan(s).body.getZ(), 90, 10);
                swings[0]++;
                if (dan(s).body.isBlocking()) swings[1]++;
                player(s).attack(dan(s).body);
            }
            return false;
        });
        server.runOnServer(s -> {
            check(dan(s).left && dan(s).away > 20000 && dan(s).bag.countItem(Items.RAW_IRON) + dan(s).bag.countItem(Items.GOLD_INGOT) == gold, "gone for a day, with everything still theirs");
            log("beaten in " + swings[0] + " swings, " + swings[1] + " of them at a raised shield: away for " + dan(s).away + " ticks");
            // Not if it's switched off.
            calm(s);
            dan(s).away = 1;
            Config.setTurning(false);
        });
        near(context, server);
        server.runOnServer(CrewClientTest::calm);
        annoy(context, server, 25);
        server.runOnServer(s -> {
            check(!Helpers.fighting(player(s)), "never, when that's switched off");
            Config.setTurning(true);
            calm(s);
            dan(s).away = 1;
        });
    }

    /** More than one of them; being left behind; what you did to that door; and going home. */
    private static void others(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> {
            Hunt.clear(s);
            dan(s).away = 1;
            dan(s).replaced = false;
            Helpers.join(player(s), HelpState.get(s));
            Helpers.join(player(s), HelpState.get(s));
        });
        until(context, server, 1200, "all three", s -> HelpState.get(s).members.size() == 3 && HelpState.get(s).members.stream().allMatch(m -> m.body != null && m.body.distanceTo(player(s)) < 7));
        context.waitTicks(80);
        heard.clear();
        type(context, "everyone wait here");
        context.waitTicks(130);
        server.runOnServer(s -> check(HelpState.get(s).members.stream().allMatch(m -> m.waiting != null), "an order's for everybody"));
        check(heard.stream().filter(l -> l.contains("i'll be here")).count() == 3, "and they all say so: " + heard);
        heard.clear();
        type(context, "what day is it");
        context.waitTicks(130);
        check(heard.stream().filter(l -> l.contains("i've been counting")).count() == 1, "a question's for one: " + heard);
        type(context, "wren follow me");
        context.waitTicks(80);
        server.runOnServer(s -> {
            HelpState state = HelpState.get(s);
            check(state.member(1).waiting == null && state.member(0).waiting != null && state.member(2).waiting != null, "and a name's for whoever has it");
            // One that likes you, one that doesn't much, and one that's had enough.
            state.fake = -1;
            state.member(1).trust = 80;
            state.member(2).trust = 40;
            calm(s);
            dan(s).trust = 13;
            dan(s).warned = 2;
            dan(s).hitAt = s.getTickCount();
            heard.clear();
            Helpers.hit(player(s), dan(s), true);
            check(dan(s).body.angry() && state.member(1).body.getTarget() == dan(s).body && state.member(2).body.getTarget() == null, "a friend steps in, the other stays out of it");
        });
        until(context, server, 900, "it to be over", s -> !Helpers.fighting(player(s)));
        server.runOnServer(s -> check(HelpState.get(s).members.stream().noneMatch(m -> m.body != null && !m.body.isAlive()), "with nobody dead"));
        context.waitTicks(30);
        log("a fight with company: " + heard);

        // Their own opinion of what you did to that door.
        server.runOnServer(s -> {
            Member wren = HelpState.get(s).member(1);
            wren.waiting = null;
            int was = wren.trust;
            Helpers.saw(player(s));
            check(wren.trust == was - 10, "they saw");
            // Down the mine together, and up again without them.
            Mine.enter(player(s));
        });
        until(context, server, 900, "them to come down", s -> HelpState.get(s).member(1).body != null && Mine.in(HelpState.get(s).member(1).body));
        server.runOnServer(s -> {
            Member wren = HelpState.get(s).member(1);
            wren.waiting = net.minecraft.core.GlobalPos.of(Mine.LEVEL, wren.body.blockPosition());
            wren.far = 40;
            int was = wren.trust;
            heard.clear();
            Mine.leave(player(s), null);
            Helpers.tick(player(s), state(s));
            check(wren.trust == was - 12 && wren.waiting == null, "left behind, and they mind: " + wren.trust + " from " + was);
        });
        until(context, server, 900, "them to be back", s -> HelpState.get(s).member(1).body != null && HelpState.get(s).member(1).body.distanceTo(player(s)) < 12);
        log("left in the mine: " + heard);
        BlockPos home = server.computeOnServer(s -> s.overworld().getRespawnData().pos());
        type(context, "wren go home");
        context.waitTicks(60);
        server.runOnServer(s -> {
            BlockPos to = HelpState.get(s).member(1).waiting.pos();
            check(to.getX() == home.getX() && to.getZ() == home.getZ() && Spots.safe(s.overworld(), to, 3) != null, "off home: " + to + " for " + home);
            BlockPos by = Spots.surface(s.overworld(), home.getX() + 6, home.getZ());
            goTo(s, by.getX() + 0.5, by.getY(), by.getZ() + 0.5, 0, 0);
        });
        until(context, server, 1200, "them to be there", s -> HelpState.get(s).member(1).body != null && HelpState.get(s).member(1).waiting.pos().closerThan(HelpState.get(s).member(1).body.blockPosition(), 6));
        // From a long way off, "come here" still gets there.
        server.runOnServer(s -> goTo(s, home.getX() + 300.5, player(s).getY(), home.getZ() + 0.5, 0, 0));
        context.waitTicks(100);
        type(context, "wren come here");
        until(context, server, 900, "them to come from far away", s -> HelpState.get(s).member(1).body != null && HelpState.get(s).member(1).body.distanceTo(player(s)) < 12);
    }

    /** The one that isn't who they say, picking a fight. */
    private static void liar(ClientGameTestContext context, TestServerContext server) {
        near(context, server);
        heard.clear();
        server.runOnServer(s -> {
            calm(s);
            Helpers.pretend(player(s), HelpState.get(s), dan(s));
            Helpers.pick(player(s), dan(s));
        });
        context.waitTicks(200);
        server.runOnServer(s -> check(!dan(s).body.angry(), "still only talking"));
        until(context, server, 200, "it to start", s -> dan(s).body.angry());
        log("a fake picks a fight: " + heard);
        server.runOnServer(s -> {
            goTo(s, dan(s).body.getX() + 1.5, dan(s).body.getY(), dan(s).body.getZ(), 90, 10);
            Helpers.settled(player(s), dan(s).body, Helpers.End.BEATEN);
            check(HelpState.get(s).fake < 0 && dan(s).replaced, "and then it isn't anybody");
        });
        context.waitTicks(10);
        context.takeScreenshot("helper-liar");
        context.waitTicks(60);
    }
}
