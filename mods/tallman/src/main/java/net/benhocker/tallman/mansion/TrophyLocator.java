package net.benhocker.tallman.mansion;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * For /tallman locate hat|watch, a testing and cheat helper: says where one of his one-time
 * trophies is right now. Both start in the chest in his tower study.
 */
public final class TrophyLocator {
	private TrophyLocator() {
	}

	public static Component locate(ServerLevel overworld, Item item, String name) {
		for (ServerPlayer player : overworld.getServer().getPlayerList().getPlayers()) {
			if (player.getInventory().contains(stack -> stack.is(item))) {
				return Component.literal("His " + name + " is in " + player.getName().getString() + "'s inventory.");
			}
		}
		MansionState state = MansionManager.state(overworld);
		if (state == null || !state.placed()) {
			return Component.literal("His mansion isn't built yet. Once it is, his " + name
				+ " waits in the chest in his study, at the top of the tower. (/tallman mansion builds one near you.)");
		}
		BlockPos study = state.toWorld(MansionLayout.STUDY_CHEST);
		if (overworld.isLoaded(study) && overworld.getBlockEntity(study) instanceof RandomizableContainerBlockEntity chest
			&& (chest.getLootTable() != null || chest.hasAnyMatching(stack -> stack.is(item)))) {
			return found("His " + name + " is in the chest in his study, at the top of the tower", study);
		}
		if (!overworld.isLoaded(study)) {
			return found("His " + name + " should still be in the chest in his study (too far away to check)", study);
		}
		// moved: look through the mansion's containers and the floor
		BlockPos o = state.origin();
		BlockPos far = o.offset(MansionLayout.SIZE_X, MansionLayout.SIZE_Y, MansionLayout.SIZE_Z);
		for (int cx = o.getX() >> 4; cx <= far.getX() >> 4; cx++) {
			for (int cz = o.getZ() >> 4; cz <= far.getZ() >> 4; cz++) {
				if (!overworld.hasChunk(cx, cz)) {
					continue;
				}
				LevelChunk chunk = overworld.getChunk(cx, cz);
				for (BlockEntity be : chunk.getBlockEntities().values()) {
					if (be instanceof Container container && container.hasAnyMatching(stack -> stack.is(item))) {
						return found("His " + name + " is in a container in the mansion", be.getBlockPos());
					}
				}
			}
		}
		for (ItemEntity dropped : overworld.getEntitiesOfClass(ItemEntity.class, new AABB(Vec3.atLowerCornerOf(o), Vec3.atLowerCornerOf(far)).inflate(32.0),
				e -> e.getItem().is(item))) {
			return found("His " + name + " is lying on the ground", dropped.blockPosition());
		}
		return Component.literal("His " + name + " has left the mansion, and no one online is carrying it.")
			.withStyle(ChatFormatting.GRAY);
	}

	private static Component found(String text, BlockPos at) {
		String tp = "/tp @s " + at.getX() + " " + (at.getY() + 1) + " " + at.getZ();
		MutableComponent coords = Component.literal("[" + at.getX() + ", " + at.getY() + ", " + at.getZ() + "]")
			.withStyle(style -> style.withColor(ChatFormatting.GREEN).withUnderlined(true).withClickEvent(new ClickEvent.RunCommand(tp)));
		return Component.literal(text + " at ").append(coords).append(Component.literal(" (click to go there)."));
	}
}
