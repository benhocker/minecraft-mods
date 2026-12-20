package net.benhocker.veinminer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Crouch and break an ore or a log with the right tool, and every connected block of the same kind
 * (corners count) breaks too, a few per tick. Trees also lose their connected leaves.
 * All drops land where the first block was. Each extra ore or log costs one point of tool
 * durability; the chain stops before the tool would break. No extra hunger.
 */
public class VeinMiner implements ModInitializer {
	public static final String MOD_ID = "veinminer";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	/** Most ores or logs one break can take, counting the one you broke. */
	public static final int MAX_BLOCKS = 32;
	/** Leaves are extra and don't count toward MAX_BLOCKS. */
	public static final int MAX_LEAVES = 128;
	/** Vanilla leaves decay more than 6 blocks from a log, so never look further than that. */
	public static final int LEAF_REACH = 6;
	public static final int BLOCKS_PER_TICK = 4;
	public static final int LEAVES_PER_TICK = 16;

	private static final Map<UUID, Job> JOBS = new HashMap<>();

	@Override
	public void onInitialize() {
		PlayerBlockBreakEvents.AFTER.register(VeinMiner::afterBreak);
		ServerTickEvents.END_SERVER_TICK.register(VeinMiner::tick);
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> JOBS.clear());
		CommandRegistrationCallback.EVENT.register((dispatcher, context, selection) -> dispatcher.register(
			Commands.literal("veinminer")
				.then(Commands.literal("enable").executes(c -> switchCommand(c.getSource(), true)))
				.then(Commands.literal("disable").executes(c -> switchCommand(c.getSource(), false)))
				.then(Commands.literal("status").executes(c -> {
					c.getSource().sendSuccess(() -> Component.literal("Vein Miner is " + (VeinSwitch.enabled() ? "on." : "off.")
						+ " Switch with /veinminer enable or /veinminer disable, or the button in the pause menu."), false);
					return 1;
				}))));
		LOGGER.info("Vein Miner ready: up to {} blocks per break.", MAX_BLOCKS);
	}

	/** Turn vein mining on or off, now and on later launches. Call on the server thread. */
	public static void setEnabled(boolean on) {
		VeinSwitch.set(on);
		if (!on) {
			JOBS.clear();   // stop chains that are halfway through
		}
	}

	/** Works without cheats in your own single-player world, or for ops. */
	private static boolean canSwitch(CommandSourceStack source) {
		if (Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS).test(source)) {
			return true;
		}
		ServerPlayer player = source.getPlayer();
		return player != null && source.getServer().isSingleplayerOwner(player.nameAndId());
	}

	private static int switchCommand(CommandSourceStack source, boolean on) {
		if (!canSwitch(source)) {
			source.sendFailure(Component.literal("Only the world's owner or an op can switch Vein Miner on or off."));
			return 0;
		}
		setEnabled(on);
		source.sendSuccess(() -> Component.literal(on ? "Vein Miner is on." : "Vein Miner is off: blocks break one at a time."), true);
		return 1;
	}

	private static void afterBreak(Level level, Player player, BlockPos origin, BlockState state, BlockEntity blockEntity) {
		if (!(level instanceof ServerLevel serverLevel) || !(player instanceof ServerPlayer serverPlayer)) {
			return;
		}
		// Only while crouching (holding sneak). Standing up, blocks break one at a time like vanilla.
		if (!VeinSwitch.enabled() || !player.isShiftKeyDown() || JOBS.containsKey(player.getUUID())) {
			return;
		}
		Predicate<BlockState> sameKind = sameKind(state);
		if (sameKind == null) {
			return;
		}
		ItemStack tool = player.getMainHandItem();
		if (tool.isEmpty() || !tool.isCorrectToolForDrops(state)) {
			return;
		}

		BlockPos start = origin.immutable();
		List<BlockPos> vein = VeinFinder.find(List.of(start), p -> sameKind.test(level.getBlockState(p)), MAX_BLOCKS - 1, Integer.MAX_VALUE);
		List<BlockPos> leaves = List.of();
		boolean isLog = state.is(BlockTags.LOGS);
		if (isLog) {
			List<BlockPos> trunk = new ArrayList<>(vein);
			trunk.add(start);
			leaves = VeinFinder.find(trunk, p -> isNaturalLeaves(level.getBlockState(p)), MAX_LEAVES, LEAF_REACH);
		}
		if (vein.isEmpty() && leaves.isEmpty()) {
			return;
		}
		JOBS.put(player.getUUID(), new Job(serverPlayer, serverLevel, start, tool, sameKind, new ArrayDeque<>(vein), new ArrayDeque<>(leaves)));
	}

	/** What counts as "the same resource" as {@code state}, or null if it is not an ore or a log. */
	static Predicate<BlockState> sameKind(BlockState state) {
		if (state.is(ConventionalBlockTags.ORES)) {
			// Iron ore and deepslate iron ore are the same resource: both are in c:ores/iron.
			Optional<TagKey<Block>> oreTag = state.tags()
				.filter(t -> t.location().getNamespace().equals("c") && t.location().getPath().startsWith("ores/"))
				.findFirst();
			if (oreTag.isPresent()) {
				TagKey<Block> tag = oreTag.get();
				return other -> other.is(tag);
			}
			Block block = state.getBlock();
			return other -> other.is(block);
		}
		if (state.is(BlockTags.LOGS)) {
			Block block = state.getBlock();
			return other -> other.is(block);
		}
		return null;
	}

	/** Leaves that grew on a tree, not ones a player placed. */
	static boolean isNaturalLeaves(BlockState state) {
		return state.getBlock() instanceof LeavesBlock
			&& state.hasProperty(LeavesBlock.PERSISTENT)
			&& !state.getValue(LeavesBlock.PERSISTENT);
	}

	private static void tick(MinecraftServer server) {
		Iterator<Job> it = JOBS.values().iterator();
		while (it.hasNext()) {
			if (!it.next().step()) {
				it.remove();
			}
		}
	}

	private static final class Job {
		final ServerPlayer player;
		final ServerLevel level;
		final BlockPos origin;
		final ItemStack tool;
		final Predicate<BlockState> sameKind;
		final ArrayDeque<BlockPos> vein;
		final ArrayDeque<BlockPos> leaves;

		Job(ServerPlayer player, ServerLevel level, BlockPos origin, ItemStack tool, Predicate<BlockState> sameKind,
			ArrayDeque<BlockPos> vein, ArrayDeque<BlockPos> leaves) {
			this.player = player;
			this.level = level;
			this.origin = origin;
			this.tool = tool;
			this.sameKind = sameKind;
			this.vein = vein;
			this.leaves = leaves;
		}

		/** Breaks the next few blocks. Returns false when the job is finished. */
		boolean step() {
			if (player.isRemoved() || player.level() != level) {
				return false;
			}
			for (int i = 0; i < BLOCKS_PER_TICK && !vein.isEmpty(); i++) {
				// Swapped tools, or about to break it: stop here.
				if (player.getMainHandItem() != tool || tool.isEmpty() || tool.nextDamageWillBreak()) {
					return false;
				}
				BlockPos pos = vein.poll();
				BlockState state = level.getBlockState(pos);
				if (!sameKind.test(state) || !tool.isCorrectToolForDrops(state)) {
					continue;
				}
				breakBlock(pos, state, false);
				if (!player.hasInfiniteMaterials()) {
					tool.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
				}
			}
			if (!vein.isEmpty()) {
				return true;
			}
			for (int i = 0; i < LEAVES_PER_TICK && !leaves.isEmpty(); i++) {
				BlockPos pos = leaves.poll();
				BlockState state = level.getBlockState(pos);
				if (isNaturalLeaves(state)) {
					breakBlock(pos, state, true);
				}
			}
			return !leaves.isEmpty();
		}

		private void breakBlock(BlockPos pos, BlockState state, boolean isLeaves) {
			BlockEntity blockEntity = level.getBlockEntity(pos);
			if (!level.destroyBlock(pos, false, player)) {
				return;
			}
			player.awardStat(Stats.BLOCK_MINED.get(state.getBlock()));
			if (player.preventsBlockDrops()) {
				return;
			}
			ItemStack usedTool = isLeaves ? ItemStack.EMPTY : tool;
			for (ItemStack drop : Block.getDrops(state, level, pos, blockEntity, player, usedTool)) {
				if (isLeaves && drop.is(ItemTags.SAPLINGS)) {
					continue;
				}
				Block.popResource(level, origin, drop);
			}
			// Experience from ores (with Silk Touch this drops none, like vanilla).
			state.spawnAfterBreak(level, origin, usedTool, true, player);
		}
	}
}
