package net.benhocker.veinminer.test;

import net.benhocker.veinminer.VeinMiner;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Builds ore veins and a tree in the sky, breaks one block of each as a survival player, and checks the rest. */
public class VeinMinerClientTest implements FabricClientGameTest {
	private static final int Y = 200;

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			TestServerContext server = world.getServer();
			context.waitTicks(100);
			server.runCommand("time set 6000");
			server.runCommand("gamerule advance_time false");
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a resistance infinite 4 true");
			server.runCommand("tp @a 1 " + (Y + 1) + " -6 0 20");
			server.runCommand("fill -5 " + (Y - 1) + " -8 40 " + (Y - 1) + " 8 glass");

			// Standing up: only the block you hit breaks, like vanilla.
			server.runCommand("fill 0 " + Y + " 0 2 " + Y + " 0 iron_ore");
			hold(server, "iron_pickaxe");
			mine(server, new BlockPos(0, Y, 0), false);
			context.waitTicks(20);
			check(server, "standing: iron ore left of 3", count(server, new BlockPos(0, Y, 0), new BlockPos(2, Y, 0), Blocks.IRON_ORE), 2);
			server.runCommand("fill 0 " + Y + " 0 2 " + Y + " 0 air");
			server.runCommand("kill @e[type=item]");

			// Switched off, crouching breaks one block too.
			plainPauseScreen(context);
			type(context, server, "veinminer disable");
			server.runCommand("fill 0 " + Y + " 0 2 " + Y + " 0 iron_ore");
			mine(server, new BlockPos(0, Y, 0));
			context.waitTicks(20);
			check(server, "switched off: iron ore left of 3", count(server, new BlockPos(0, Y, 0), new BlockPos(2, Y, 0), Blocks.IRON_ORE), 2);
			type(context, server, "veinminer enable");
			server.runCommand("fill 0 " + Y + " 0 2 " + Y + " 0 air");
			server.runCommand("kill @e[type=item]");

			everyOreAndLog(context, server);
			context.waitTicks(60);   // let the chunks back at the start load again

			// Ore vein: a 3x3x3 cube of iron ore, one deepslate iron ore touching only at a corner,
			// and one iron ore two blocks away that must stay.
			server.runCommand("fill 0 " + Y + " 0 2 " + (Y + 2) + " 2 iron_ore");
			server.runCommand("setblock 3 " + (Y + 3) + " 3 deepslate_iron_ore");
			server.runCommand("setblock 6 " + Y + " 0 iron_ore");
			hold(server, "iron_pickaxe");
			mine(server, new BlockPos(0, Y, 0));
			context.waitTicks(40);
			check(server, "iron vein: ores left in the vein", count(server, new BlockPos(0, Y, 0), new BlockPos(3, Y + 3, 3), Blocks.IRON_ORE) + count(server, new BlockPos(0, Y, 0), new BlockPos(3, Y + 3, 3), Blocks.DEEPSLATE_IRON_ORE), 0);
			check(server, "iron vein: separate ore untouched", count(server, new BlockPos(6, Y, 0), new BlockPos(6, Y, 0), Blocks.IRON_ORE), 1);
			check(server, "iron vein: raw iron at the first block", items(server, new BlockPos(0, Y, 0), Items.RAW_IRON), 28);
			check(server, "iron vein: pickaxe damage", server.computeOnServer(s -> player(s).getMainHandItem().getDamageValue()), 28);
			server.runCommand("kill @e[type=item]");
			server.runCommand("kill @e[type=experience_orb]");

			// Cap: a 4x4x4 cube of coal ore loses exactly 32.
			server.runCommand("fill 10 " + Y + " 0 13 " + (Y + 3) + " 3 coal_ore");
			hold(server, "iron_pickaxe");
			mine(server, new BlockPos(10, Y, 0));
			context.waitTicks(40);
			check(server, "cap: coal ore left of 64", count(server, new BlockPos(10, Y, 0), new BlockPos(13, Y + 3, 3), Blocks.COAL_ORE), 64 - VeinMiner.MAX_BLOCKS);

			// Wrong tool: bare hand on coal ore breaks only that block.
			server.runCommand("fill 10 " + Y + " 0 13 " + (Y + 3) + " 3 air");
			server.runCommand("fill 10 " + Y + " 0 10 " + (Y + 3) + " 0 coal_ore");
			server.runCommand("item replace entity @a weapon.mainhand with air");
			mine(server, new BlockPos(10, Y, 0));
			context.waitTicks(20);
			check(server, "bare hand: coal ore left", count(server, new BlockPos(10, Y, 0), new BlockPos(10, Y + 3, 0), Blocks.COAL_ORE), 3);
			server.runCommand("kill @e[type=item]");

			// Tree: a big oak, cut from the bottom log with an axe.
			server.runCommand("fill 20 " + (Y - 1) + " -3 26 " + (Y - 1) + " 3 grass_block");
			server.runCommand("place feature minecraft:oak 23 " + Y + " 0");
			server.runCommand("tp @a 23 " + (Y + 3) + " -7 facing 23 " + (Y + 3) + " 0");
			context.waitTicks(20);
			int logs = countTag(server, new BlockPos(15, Y, -8), new BlockPos(31, Y + 20, 8), BlockTags.LOGS);
			int leaves = countTag(server, new BlockPos(15, Y, -8), new BlockPos(31, Y + 20, 8), BlockTags.LEAVES);
			VeinMiner.LOGGER.info("[test] tree has {} logs and {} leaves", logs, leaves);
			context.takeScreenshot("veinminer-tree-before");
			hold(server, "netherite_axe");
			mine(server, new BlockPos(23, Y, 0));
			context.waitTicks(3);
			context.takeScreenshot("veinminer-tree-falling");
			context.waitTicks(60);
			context.takeScreenshot("veinminer-tree-after");
			int logsLeft = countTag(server, new BlockPos(15, Y, -8), new BlockPos(31, Y + 20, 8), BlockTags.LOGS);
			int leavesLeft = countTag(server, new BlockPos(15, Y, -8), new BlockPos(31, Y + 20, 8), BlockTags.LEAVES);
			VeinMiner.LOGGER.info("[test] after: {} logs and {} leaves left", logsLeft, leavesLeft);
			check(server, "tree: logs left", logsLeft, Math.max(0, logs - VeinMiner.MAX_BLOCKS));
			check(server, "tree: oak logs dropped", items(server, new BlockPos(23, Y, 0), Items.OAK_LOG), Math.min(logs, VeinMiner.MAX_BLOCKS));
			int saplings = server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(0, Y - 5, -20, 40, Y + 30, 20), e -> e.getItem().is(ItemTags.SAPLINGS)).size());
			check(server, "tree: sapling drops", saplings, 0);
			if (leavesLeft > leaves / 4) {
				throw new AssertionError("tree: expected most leaves gone, " + leavesLeft + " of " + leaves + " left");
			}
		}
	}

	/**
	 * Every block in c:ores and minecraft:logs: a row of 3, broken from one end with the right
	 * netherite tool. Standing up must leave 2; crouching must leave none.
	 */
	private static void everyOreAndLog(ClientGameTestContext context, TestServerContext server) {
		List<Block> blocks = server.computeOnServer(s -> BuiltInRegistries.BLOCK.stream()
			.filter(b -> b.defaultBlockState().is(ConventionalBlockTags.ORES) || b.defaultBlockState().is(BlockTags.LOGS))
			.toList());
		List<String> wrong = new ArrayList<>();
		int z = -40;
		for (boolean crouching : new boolean[] {false, true}) {
			for (Block block : blocks) {
				BlockPos first = new BlockPos(0, Y, z);
				int rowZ = z;
				server.runOnServer(s -> {
					var level = s.overworld();
					for (int x = 0; x < 3; x++) {
						level.setBlockAndUpdate(first.offset(x, -1, 0), Blocks.GLASS.defaultBlockState());
						level.setBlockAndUpdate(first.offset(x, 0, 0), block.defaultBlockState());
					}
					ServerPlayer player = player(s);
					player.teleportTo(1.5, Y + 1, rowZ - 2.5);
					boolean log = block.defaultBlockState().is(BlockTags.LOGS);
					player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(log ? Items.NETHERITE_AXE : Items.NETHERITE_PICKAXE));
				});
				mine(server, first, crouching);
				context.waitTicks(3);
				int left = server.computeOnServer(s -> (int) BlockPos.betweenClosedStream(first, first.offset(2, 0, 0))
					.filter(p -> s.overworld().getBlockState(p).is(block)).count());
				int expected = crouching ? 0 : 2;
				if (left != expected) {
					wrong.add(BuiltInRegistries.BLOCK.getKey(block) + (crouching ? " crouching" : " standing") + ": " + left + " left");
				}
				server.runCommand("fill 0 " + Y + " " + z + " 2 " + Y + " " + z + " air");
				z -= 3;
			}
		}
		server.runCommand("kill @e[type=item]");
		server.runCommand("kill @e[type=experience_orb]");
		server.runCommand("tp @a 1 " + (Y + 1) + " -6 0 20");
		VeinMiner.LOGGER.info("[test] every ore and log ({} blocks) checked crouching and standing: {}", blocks.size(),
			wrong.isEmpty() ? "all fine" : wrong);
		VeinMiner.LOGGER.info("[test] blocks: {}", blocks.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).toList());
		if (!wrong.isEmpty()) {
			throw new AssertionError("Vein mining wrong for: " + wrong);
		}
	}

	private static void hold(TestServerContext server, String item) {
		server.runCommand("item replace entity @a weapon.mainhand with " + item);
	}

	/** Breaks a block while crouching, which is what turns vein mining on. */
	private static void mine(TestServerContext server, BlockPos pos) {
		mine(server, pos, true);
	}

	private static void mine(TestServerContext server, BlockPos pos, boolean crouching) {
		server.runOnServer(s -> {
			ServerPlayer player = player(s);
			player.setShiftKeyDown(crouching);
			player.gameMode.destroyBlock(pos);
			player.setShiftKeyDown(false);
		});
	}

	/** Types it as the world's owner with cheats off. */
	private static void type(ClientGameTestContext context, TestServerContext server, String command) {
		server.runOnServer(s -> s.getWorldData().setAllowCommands(false));
		context.runOnClient(c -> c.player.connection.sendCommand(command));
		context.waitTicks(10);
		server.runOnServer(s -> s.getWorldData().setAllowCommands(true));
	}

	/** The pause screen has Minecraft's own buttons and nothing else. Its own labels are all translatable; ours never were. */
	private static void plainPauseScreen(ClientGameTestContext context) {
		context.setScreen(() -> new net.minecraft.client.gui.screens.PauseScreen(true));
		context.waitTicks(10);
		context.takeScreenshot("pause-screen");
		String extra = context.computeOnClient(c -> net.fabricmc.fabric.api.client.screen.v1.Screens.getWidgets(c.gui.screen()).stream()
				.filter(w -> !(w.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents))
				.map(w -> w.getMessage().getString()).toList().toString());
		if (!extra.equals("[]")) {
			throw new AssertionError("the pause screen should only have Minecraft's own buttons, but has " + extra);
		}
		context.setScreen(() -> null);
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().get(0);
	}

	private static int count(TestServerContext server, BlockPos from, BlockPos to, Block block) {
		return server.computeOnServer(s -> (int) BlockPos.betweenClosedStream(from, to).filter(p -> s.overworld().getBlockState(p).is(block)).count());
	}

	private static int countTag(TestServerContext server, BlockPos from, BlockPos to, net.minecraft.tags.TagKey<Block> tag) {
		return server.computeOnServer(s -> (int) BlockPos.betweenClosedStream(from, to).filter(p -> s.overworld().getBlockState(p).is(tag)).count());
	}

	private static int items(TestServerContext server, BlockPos at, Item item) {
		return server.computeOnServer(s -> s.overworld().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1.5), e -> e.getItem().is(item))
			.stream().mapToInt(e -> e.getItem().getCount()).sum());
	}

	private static void check(TestServerContext server, String what, int actual, int expected) {
		VeinMiner.LOGGER.info("[test] {}: {} (expected {})", what, actual, expected);
		if (actual != expected) {
			throw new AssertionError(what + ": expected " + expected + " but was " + actual);
		}
	}
}
