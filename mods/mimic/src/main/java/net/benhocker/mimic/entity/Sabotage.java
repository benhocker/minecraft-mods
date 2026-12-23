package net.benhocker.mimic.entity;

import java.util.ArrayList;
import java.util.List;
import net.benhocker.mimic.haunt.MineLink;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jspecify.annotations.Nullable;

/** What the double spoils when it sneaks around your base: chests, torches, and doors at night. */
public final class Sabotage {
	/** Chests this far from the player are fair game. */
	private static final int CHEST_RANGE = 24;
	/** Torches and doors are looked for this far from the player. */
	private static final int BLOCK_RANGE = 12;

	private Sabotage() {
	}

	/** Something to do near the player, out of their sight if possible. Null if there's nothing. */
	public static @Nullable BlockPos findJob(ServerLevel level, DoubleEntity self, Player player) {
		if (MineLink.theirs(level)) {
			return null;
		}
		List<BlockPos> jobs = new ArrayList<>();
		BlockPos centre = player.blockPosition();
		int cx = centre.getX() >> 4;
		int cz = centre.getZ() >> 4;
		int r = (CHEST_RANGE >> 4) + 1;
		for (int x = cx - r; x <= cx + r; x++) {
			for (int z = cz - r; z <= cz + r; z++) {
				LevelChunk chunk = level.getChunkSource().getChunkNow(x, z);
				if (chunk == null) {
					continue;
				}
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if ((be instanceof ChestBlockEntity || be instanceof BarrelBlockEntity) && be instanceof Container c && !c.isEmpty()
							&& be.getBlockPos().closerThan(centre, CHEST_RANGE)) {
						jobs.add(be.getBlockPos());
					}
				}
			}
		}
		boolean night = level.isDarkOutside();
		for (BlockPos pos : BlockPos.betweenClosed(centre.offset(-BLOCK_RANGE, -4, -BLOCK_RANGE), centre.offset(BLOCK_RANGE, 4, BLOCK_RANGE))) {
			BlockState state = level.getBlockState(pos);
			if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof WallTorchBlock) {
				jobs.add(pos.immutable());
			} else if (night && state.getBlock() instanceof DoorBlock door && DoorBlock.isWoodenDoor(state)
					&& state.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && !door.isOpen(state)) {
				jobs.add(pos.immutable());
			}
		}
		// closest to the double first, with a little shuffle so it isn't predictable
		jobs.sort((a, b) -> Double.compare(a.distSqr(self.blockPosition()), b.distSqr(self.blockPosition())));
		if (jobs.isEmpty()) {
			return null;
		}
		return jobs.get(self.getRandom().nextInt(Math.min(3, jobs.size())));
	}

	public static void doJob(ServerLevel level, DoubleEntity self, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof TorchBlock || state.getBlock() instanceof WallTorchBlock) {
			level.destroyBlock(pos, false, self);
			return;
		}
		if (state.getBlock() instanceof DoorBlock door) {
			door.setOpen(self, level, state, pos, true);
			return;
		}
		if (level.getBlockEntity(pos) instanceof Container container) {
			boolean barrel = container instanceof BarrelBlockEntity;
			level.playSound(null, pos, barrel ? SoundEvents.BARREL_OPEN : SoundEvents.CHEST_OPEN, SoundSource.BLOCKS, 0.5F, 0.9F);
			int taken = 0;
			int want = 1 + self.getRandom().nextInt(2);
			List<Integer> slots = new ArrayList<>();
			for (int i = 0; i < container.getContainerSize(); i++) {
				if (!container.getItem(i).isEmpty()) {
					slots.add(i);
				}
			}
			java.util.Collections.shuffle(slots, new java.util.Random(self.getRandom().nextLong()));
			for (int slot : slots) {
				if (taken >= want) {
					break;
				}
				ItemStack stack = container.removeItemNoUpdate(slot);
				if (!stack.isEmpty()) {
					self.carry(stack);
					taken++;
				}
			}
			container.setChanged();
			level.playSound(null, pos, barrel ? SoundEvents.BARREL_CLOSE : SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 0.9F);
		}
	}
}
