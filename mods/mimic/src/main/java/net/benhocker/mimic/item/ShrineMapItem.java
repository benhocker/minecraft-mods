package net.benhocker.mimic.item;

import java.util.Optional;
import net.benhocker.mimic.Mimic;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.Structure;
import org.jspecify.annotations.Nullable;

/**
 * Four map pieces put together. The first time it's in an overworld inventory it finds the
 * nearest mirror shrine; from then on its needle points there, like a compass to a lodestone.
 * Carried more than 1500 blocks from where it looked, it looks again.
 */
public class ShrineMapItem extends Item {
	public static final TagKey<Structure> SHRINES = TagKey.create(Registries.STRUCTURE, Mimic.id("mirror_shrine"));
	/** How far to look, in chunks (like an explorer map). */
	private static final int SEARCH_CHUNKS = 100;
	private static final double LOOK_AGAIN = 1500.0;

	public ShrineMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (owner.tickCount % 20 != 0 || level.dimension() != Level.OVERWORLD) {
			return;
		}
		CompoundTag data = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		if (data.getBooleanOr("Searched", false)) {
			double dx = owner.getX() - data.getIntOr("FromX", 0);
			double dz = owner.getZ() - data.getIntOr("FromZ", 0);
			if (dx * dx + dz * dz < LOOK_AGAIN * LOOK_AGAIN) {
				return;
			}
		}
		locate(stack, level, owner.blockPosition());
	}

	/** Find the nearest shrine from {@code from} and point the needle at it. Returns it, or null. */
	public static @Nullable BlockPos locate(ItemStack stack, ServerLevel level, BlockPos from) {
		BlockPos shrine = level.findNearestMapStructure(SHRINES, from, SEARCH_CHUNKS, false);
		CompoundTag data = new CompoundTag();
		data.putBoolean("Searched", true);
		data.putInt("FromX", from.getX());
		data.putInt("FromZ", from.getZ());
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(data));
		if (shrine != null) {
			stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(GlobalPos.of(Level.OVERWORLD, shrine)), false));
		} else {
			stack.remove(DataComponents.LODESTONE_TRACKER);
		}
		return shrine;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel) {
			ItemStack stack = player.getItemInHand(hand);
			LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
			Component text;
			if (level.dimension() != Level.OVERWORLD) {
				text = Component.literal("The map is blank here. The shrine is in the Overworld.");
			} else if (tracker == null || tracker.target().isEmpty()) {
				text = Component.literal("No mirror shrine anywhere near. Try far from here.");
			} else {
				BlockPos to = tracker.target().get().pos();
				double dist = Math.sqrt(player.blockPosition().distSqr(new BlockPos(to.getX(), player.getBlockY(), to.getZ())));
				text = dist < 24
					? Component.literal("It's right here. Under your feet: look for the glass.")
					: Component.literal("The needle points " + direction(player.blockPosition(), to) + ", about " + Math.round(dist / 10.0) * 10 + " blocks.");
			}
			if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
				sp.sendSystemMessage(text.copy().withStyle(ChatFormatting.LIGHT_PURPLE), true);
			}
		}
		return InteractionResult.SUCCESS;
	}

	static String direction(BlockPos from, BlockPos to) {
		String[] names = {"east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast"};
		double angle = Math.toDegrees(Math.atan2(to.getZ() - from.getZ(), to.getX() - from.getX()));
		return names[(int) Math.floorMod(Math.round(angle / 45.0), 8)];
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return false;
	}
}
