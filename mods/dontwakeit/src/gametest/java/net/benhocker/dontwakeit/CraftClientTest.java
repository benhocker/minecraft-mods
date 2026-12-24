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
import java.util.Map;
import java.util.TreeMap;

import net.benhocker.dontwakeit.HelpState.Member;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.world.TestWorldSave;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

/** Helpers making things, with every item counted before and after. */
public class CraftClientTest implements FabricClientGameTest {
    private static final List<String> heard = new java.util.concurrent.CopyOnWriteArrayList<>();
    private static BlockPos start;

    @Override
    public void runTest(ClientGameTestContext context) {
        net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents.GAME.register((message, overlay) -> heard.add(message.getString()));
        TestWorldSave save;
        try (TestSingleplayerContext world = context.worldBuilder().create()) {
            TestServerContext server = world.getServer();
            save = world.getWorldSave();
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
            fromNothing(context, server);
            counts(context, server);
            fullUp(context, server);
            askingFirst(context, server);
            fetching(context, server);
            stopping(context, server);
            ownTools(context, server);
            company(context, server);
            begin(context, server);
        }
        // Shut in the middle of it, with their table standing there.
        try (TestSingleplayerContext world = save.open()) {
            TestServerContext server = world.getServer();
            until(context, server, 3000, "the pickaxe, after all that", s -> count(player(s), Items.IRON_PICKAXE) == 1);
            tidied(context, server);
            server.runOnServer(s -> check(all(s).equals(Map.of("iron_pickaxe", 1, "crafting_table", 1, "furnace", 1, "coal", 1)), "nothing twice and nothing lost over a restart: " + all(s)));
            log("carried on after the world was shut in the middle");
        }
        log("CraftClientTest finished");
    }

    private static Member dan(MinecraftServer server) {
        return HelpState.get(server).member(0);
    }

    private static String say(ClientGameTestContext context, String line) {
        int before = heard.size();
        context.runOnClient(c -> c.getConnection().sendChat(line));
        for (int i = 0; i < 200; i++) {
            context.waitTick();
            for (int j = before; j < heard.size(); j++) if (heard.get(j).startsWith("<")) {
                log(line + " -> " + heard.get(j));
                return heard.get(j).replaceAll("^<\\w+> ", "");
            }
        }
        throw new AssertionError("no answer to " + line);
    }

    /** Everything there is of anything: on the player, in the bag, on the ground, and any table or furnace standing about. */
    private static Map<String, Integer> all(MinecraftServer s) {
        Map<String, Integer> all = new TreeMap<>();
        var level = player(s).level();
        for (int i = 0; i < player(s).getInventory().getContainerSize(); i++) add(all, player(s).getInventory().getItem(i));
        for (Member member : HelpState.get(s).members) for (ItemStack stack : member.bag.getItems()) add(all, stack);
        for (ItemEntity item : level.getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(40), ItemEntity::isAlive)) add(all, item.getItem());
        for (BlockPos pos : BlockPos.betweenClosed(player(s).blockPosition().offset(-12, -4, -12), player(s).blockPosition().offset(12, 4, 12))) {
            var state = level.getBlockState(pos);
            if (state.is(Blocks.CRAFTING_TABLE) || state.is(Blocks.FURNACE)) add(all, new ItemStack(state.getBlock()));
        }
        return all;
    }

    private static void add(Map<String, Integer> all, ItemStack stack) {
        if (!stack.isEmpty()) all.merge(Crafts.id(stack.getItem()), stack.getCount(), Integer::sum);
    }

    /** Only these in the bag, and nothing on the player. */
    private static void only(ClientGameTestContext context, TestServerContext server, Object... what) {
        tidied(context, server);
        server.runOnServer(s -> {
            player(s).level().getEntitiesOfClass(ItemEntity.class, player(s).getBoundingBox().inflate(40)).forEach(ItemEntity::discard);
            player(s).getInventory().clearContent();
            for (Member member : HelpState.get(s).members) {
                member.bag.removeAllItems();
                member.food = 20;
                member.craft = null;
                member.job = null;
                member.worn = null;
            }
            for (int i = 0; i < what.length; i += 2) dan(s).bag.addItem(new ItemStack((Item) what[i], (Integer) what[i + 1]));
        });
    }

    private static void tidied(ClientGameTestContext context, TestServerContext server) {
        until(context, server, 200, "them to put their table away", s -> HelpState.get(s).members.stream().allMatch(m -> m.station == null));
    }

    private static void done(ClientGameTestContext context, TestServerContext server, int ticks) {
        until(context, server, ticks, "them to finish", s -> dan(s).craft == null);
        tidied(context, server);
    }

    private static void is(TestServerContext server, String what, Object... expected) {
        Map<String, Integer> want = new TreeMap<>();
        for (int i = 0; i < expected.length; i += 2) want.put(Crafts.id((Item) expected[i]), (Integer) expected[i + 1]);
        server.runOnServer(s -> check(all(s).equals(want), what + ": " + all(s) + ", not " + want));
    }

    // ----------------------------------------------------------------

    private static void fromNothing(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.RAW_IRON, 3, Items.COAL, 1, Items.OAK_LOG, 3, Items.COBBLESTONE, 9);
        // Somebody's chest, right there, full of what they could do with.
        BlockPos chest = start.offset(2, 0, 2);
        server.runOnServer(s -> {
            s.overworld().setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
            ((net.minecraft.world.Container) s.overworld().getBlockEntity(chest)).setItem(0, new ItemStack(Items.IRON_INGOT, 20));
        });
        check(say(context, "dan craft me an iron pickaxe").contains("smelt"), "it needs smelting");
        int took = until(context, server, 400, "the furnace", s -> dan(s).station != null && s.overworld().getBlockState(dan(s).station.pos()).is(Blocks.FURNACE));
        server.runOnServer(s -> {
            // From where they're both in it.
            BlockPos furnace = dan(s).station.pos();
            var body = dan(s).body.position();
            double x = (furnace.getX() + 0.5 + body.x) / 2, z = (furnace.getZ() + 0.5 + body.z) / 2, dx = furnace.getX() + 0.5 - body.x, dz = furnace.getZ() + 0.5 - body.z, far = Math.max(0.1, Math.hypot(dx, dz));
            goTo(s, x - dz / far * 3.5, body.y, z + dx / far * 3.5, (float) Math.toDegrees(Math.atan2(-dx / far, dz / far)) - 90, 15);
        });
        context.waitTicks(40);
        context.takeScreenshot("helper-crafting");
        took += 40 + until(context, server, 1500, "the pickaxe", s -> count(player(s), Items.IRON_PICKAXE) == 1);
        log("an iron pickaxe from logs, raw iron and cobblestone in " + took + " ticks");
        done(context, server, 100);
        is(server, "exactly what it takes", Items.IRON_PICKAXE, 1, Items.OAK_LOG, 1, Items.OAK_PLANKS, 2, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1, Items.COBBLESTONE, 1);
        server.runOnServer(s -> {
            check(((net.minecraft.world.Container) s.overworld().getBlockEntity(chest)).countItem(Items.IRON_INGOT) == 20, "and the chest's left alone");
            s.overworld().removeBlock(chest, false);
        });
    }

    private static void counts(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.COAL, 5, Items.STICK, 5);
        say(context, "make 16 torches");
        done(context, server, 400);
        is(server, "four of each", Items.TORCH, 16, Items.COAL, 1, Items.STICK, 1);
        server.runOnServer(s -> check(count(player(s), Items.TORCH) == 16, "handed over"));

        // The buckets the milk was in stay behind.
        only(context, server, Items.WHEAT, 3, Items.SUGAR, 2, Items.EGG, 1, Items.CRAFTING_TABLE, 1);
        server.runOnServer(s -> {
            for (int i = 0; i < 3; i++) dan(s).bag.addItem(new ItemStack(Items.MILK_BUCKET));
        });
        say(context, "make me a cake");
        done(context, server, 400);
        is(server, "a cake", Items.CAKE, 1, Items.BUCKET, 3, Items.CRAFTING_TABLE, 1);

        only(context, server, Items.IRON_INGOT, 24, Items.CRAFTING_TABLE, 1);
        say(context, "make me iron armor");
        done(context, server, 1200);
        is(server, "a suit", Items.IRON_HELMET, 1, Items.IRON_CHESTPLATE, 1, Items.IRON_LEGGINGS, 1, Items.IRON_BOOTS, 1, Items.CRAFTING_TABLE, 1);
        server.runOnServer(s -> check(count(player(s), Items.IRON_CHESTPLATE) == 1 && count(player(s), Items.IRON_BOOTS) == 1, "all handed over"));

        only(context, server, Items.RAW_IRON, 2, Items.OAK_LOG, 2, Items.FURNACE, 1);
        say(context, "smelt the iron");
        done(context, server, 1000);
        // No coal, so wood: two logs burn long enough for both.
        is(server, "both of them", Items.IRON_INGOT, 2, Items.FURNACE, 1);
    }

    private static void fullUp(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.OAK_PLANKS, 8, Items.CRAFTING_TABLE, 1);
        server.runOnServer(s -> {
            for (int i = 0; i < 36; i++) player(s).getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        });
        say(context, "can you make a chest");
        done(context, server, 400);
        is(server, "at your feet, if there's no room", Items.CHEST, 1, Items.DIRT, 36 * 64, Items.CRAFTING_TABLE, 1);

        only(context, server, Items.OAK_LOG, 64);
        server.runOnServer(s -> {
            for (int i = 0; i < 26; i++) dan(s).bag.addItem(new ItemStack(Items.DIRT, 64));
        });
        say(context, "make 12 planks");
        done(context, server, 400);
        is(server, "straight to you, if there's no room in the bag", Items.OAK_LOG, 61, Items.OAK_PLANKS, 12, Items.DIRT, 26 * 64);
        server.runOnServer(s -> check(count(player(s), Items.OAK_PLANKS) == 12, "all twelve"));
    }

    private static void askingFirst(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.OAK_PLANKS, 8, Items.DIAMOND, 1, Items.CRAFTING_TABLE, 1);
        check(say(context, "make a jukebox").contains("1 diamond"), "it should say what it would use");
        context.waitTicks(60);
        is(server, "and wait", Items.OAK_PLANKS, 8, Items.DIAMOND, 1, Items.CRAFTING_TABLE, 1);
        say(context, "no");
        say(context, "make a jukebox");
        say(context, "yes");
        done(context, server, 400);
        is(server, "once you've said so", Items.JUKEBOX, 1, Items.CRAFTING_TABLE, 1);

        only(context, server, Items.OAK_PLANKS, 8, Items.CRAFTING_TABLE, 1);
        server.runOnServer(s -> {
            ItemStack kept = new ItemStack(Items.DIAMOND);
            kept.set(DataComponents.CUSTOM_NAME, Component.literal("First one"));
            dan(s).bag.addItem(kept);
        });
        check(say(context, "make a jukebox").startsWith("i need 1 diamond"), "one with a name isn't for using");
        only(context, server, Items.DIAMOND, 3, Items.STICK, 2, Items.CRAFTING_TABLE, 1);
        check(say(context, "make a pickaxe").startsWith("i need"), "only a pickaxe isn't a diamond one");
        say(context, "make a diamond pickaxe");
        done(context, server, 400);
        is(server, "a diamond one is", Items.DIAMOND_PICKAXE, 1, Items.CRAFTING_TABLE, 1);
        only(context, server);
        String needs = say(context, "dan craft me an iron pickaxe");
        check(needs.contains("3 iron") && needs.contains("2 sticks"), "exactly what's missing: " + needs);
    }

    private static void fetching(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1, Items.COAL, 1, Items.STONE_PICKAXE, 1);
        BlockPos hill = start.offset(7, 0, -8);
        server.runOnServer(s -> {
            box(s.overworld(), hill, hill.offset(12, 8, 16), Blocks.STONE);
            for (int i = 0; i < 3; i++) s.overworld().setBlockAndUpdate(hill.offset(0, 1, 5 + i), Blocks.IRON_ORE.defaultBlockState());
            goTo(s, start.getX() + 2.5, start.getY(), start.getZ() - 1.5, -90, 0);
        });
        String offer = say(context, "craft an iron pickaxe");
        check(offer.contains("3 iron") && offer.contains("want me to"), "it should offer: " + offer);
        say(context, "yes");
        until(context, server, 4000, "them to dig it up and make it", s -> count(player(s), Items.IRON_PICKAXE) == 1);
        tidied(context, server);
        server.runOnServer(s -> check(dan(s).bag.countItem(Items.RAW_IRON) == 0 && dan(s).bag.countItem(Items.STONE_PICKAXE) == 1 && dan(s).bag.countItem(Items.CRAFTING_TABLE) == 1 && dan(s).bag.countItem(Items.FURNACE) == 1, "with nothing over: " + all(s)));
    }

    private static void stopping(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.RAW_IRON, 3, Items.COAL, 1, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1);
        say(context, "make me an iron pickaxe");
        until(context, server, 600, "one of them smelted", s -> dan(s).bag.countItem(Items.IRON_INGOT) == 1);
        context.waitTicks(50);
        check(say(context, "dan stop").contains("stopping"), "it should stop");
        tidied(context, server);
        is(server, "one done, two not", Items.RAW_IRON, 2, Items.IRON_INGOT, 1, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1);

        // You take their table while they're at it: you've got it, they haven't, and that's all.
        only(context, server, Items.OAK_PLANKS, 8, Items.CRAFTING_TABLE, 1);
        say(context, "make a chest");
        until(context, server, 200, "the table", s -> dan(s).station != null);
        server.runOnServer(s -> s.overworld().destroyBlock(dan(s).station.pos(), true, player(s)));
        until(context, server, 400, "them to notice", s -> dan(s).craft == null || dan(s).station == null);
        context.waitTicks(200);
        server.runOnServer(s -> {
            Map<String, Integer> now = all(s);
            int wood = now.getOrDefault("oak_planks", 0) + 8 * now.getOrDefault("chest", 0) + 4 * now.getOrDefault("crafting_table", 0);
            check(wood == 12, "the same wood as before: " + now);
        });
    }

    private static void ownTools(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.COBBLESTONE, 3, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.DIAMOND, 3);
        server.runOnServer(s -> {
            ItemStack pick = new ItemStack(Items.STONE_PICKAXE);
            pick.setDamageValue(pick.getMaxDamage() - 10);
            dan(s).bag.addItem(pick);
        });
        say(context, "dan dig some stone");
        int took = until(context, server, 2400, "a new pickaxe", s -> dan(s).bag.getItems().stream().anyMatch(i -> i.is(Items.STONE_PICKAXE) && i.getMaxDamage() - i.getDamageValue() > 100));
        server.runOnServer(s -> check(dan(s).bag.countItem(Items.DIAMOND) == 3 && dan(s).bag.countItem(Items.DIAMOND_PICKAXE) == 0, "never out of diamonds"));
        log("a new pickaxe before the old one gave out, after " + took + " ticks");
        say(context, "dan stop");
    }

    private static void company(ClientGameTestContext context, TestServerContext server) {
        server.runOnServer(s -> Helpers.join(player(s), HelpState.get(s)));
        until(context, server, 1200, "somebody else", s -> HelpState.get(s).members.stream().allMatch(m -> m.body != null && m.body.distanceTo(player(s)) < 8));
        context.waitTicks(80);
        only(context, server, Items.COAL, 1, Items.STICK, 1);
        server.runOnServer(s -> {
            HelpState.get(s).member(1).bag.addItem(new ItemStack(Items.COAL));
            HelpState.get(s).member(1).bag.addItem(new ItemStack(Items.STICK));
        });
        say(context, "make some torches");
        until(context, server, 400, "one lot", s -> count(player(s), Items.TORCH) == 4);
        context.waitTicks(100);
        is(server, "one of them, not both", Items.TORCH, 4, Items.COAL, 1, Items.STICK, 1);

        // The one that isn't who they say gets the words wrong, now and then, and nothing else.
        only(context, server, Items.COAL, 8, Items.STICK, 8);
        server.runOnServer(s -> Helpers.pretend(player(s), HelpState.get(s), dan(s)));
        heard.clear();
        for (int i = 1; i <= 8; i++) {
            say(context, "dan make some torches");
            done(context, server, 400);
        }
        is(server, "always the right thing", Items.TORCH, 32);
        long wrong = heard.stream().filter(line -> line.contains("> here.") && !line.contains("torch")).count();
        log("a fake called it something else " + wrong + " times in 8");
        server.runOnServer(s -> {
            HelpState.get(s).fake = -1;
            HelpState.get(s).members.removeIf(m -> {
                if (m.who != 1) return false;
                m.body.discard();
                return true;
            });
        });
        only(context, server, Items.RAW_IRON, 3, Items.COAL, 1, Items.OAK_LOG, 3, Items.COBBLESTONE, 9);
        server.runOnServer(s -> {
            goTo(s, dan(s).body.getX() + 2, dan(s).body.getY(), dan(s).body.getZ(), 90, 5);
            check(Helpers.told(player(s), 0, "make"), "there's a button for it");
        });
        context.waitForScreen(net.minecraft.client.gui.screens.dialog.DialogScreen.class);
        context.waitTicks(3);
        context.takeScreenshot("helper-make");
        context.setScreen(() -> null);
    }

    private static void begin(ClientGameTestContext context, TestServerContext server) {
        only(context, server, Items.RAW_IRON, 3, Items.COAL, 2, Items.STICK, 2, Items.CRAFTING_TABLE, 1, Items.FURNACE, 1);
        say(context, "make me an iron pickaxe");
        until(context, server, 600, "one of them smelted", s -> dan(s).bag.countItem(Items.IRON_INGOT) == 1 && dan(s).station != null);
        context.waitTicks(30);
    }
}
