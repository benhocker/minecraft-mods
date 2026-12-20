package net.benhocker.veinminer.test;

import net.benhocker.veinminer.VeinMiner;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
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
