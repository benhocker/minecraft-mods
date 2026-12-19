package net.benhocker.tallman.item;

import net.benhocker.tallman.mansion.MansionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;

/**
 * A torn page from someone who went looking for the mansion. Each page has one creepy entry and
 * one hint. Four pages make a map that points the way (see the mansion_map recipe).
 */
public class DiaryPageItem extends Item {
	private static final String[] ENTRIES = {
		"Day 4. The tall man was standing at the treeline again. He never blinks.",
		"I followed the candlelight. I should not have followed the candlelight.",
		"He wore my brother's face for a while. Then a sheep's. Then nothing at all.",
		"Don't look away from him. Don't. Look. Away.",
	};

	public DiaryPageItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel serverLevel) {
			ItemStack stack = player.getItemInHand(hand);
			int page = pageOf(stack);
			if (page == 0) {
				page = 1 + level.getRandom().nextInt(ENTRIES.length);
				if (stack.getCount() > 1) {
					// a stack of unread pages: tear off the top one so each page keeps its own number
					ItemStack one = stack.split(1);
					setPage(one, page);
					player.getInventory().placeItemBackInInventory(one, Prediction.SERVER_ONLY);
				} else {
					setPage(stack, page);
				}
			}
			player.sendSystemMessage(Component.literal("Page " + page + " of 4").withStyle(ChatFormatting.DARK_GRAY));
			player.sendSystemMessage(Component.literal("\u201c" + ENTRIES[page - 1] + "\u201d").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
			player.sendSystemMessage(Component.literal("Scrawled underneath: \u201c" + hint(page, serverLevel, player.blockPosition()) + "\u201d")
				.withStyle(ChatFormatting.DARK_RED));
		}
		return InteractionResult.SUCCESS;
	}

	static int pageOf(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? 0 : data.copyTag().getIntOr("Page", 0);
	}

	static void setPage(ItemStack stack, int page) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("Page", page);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
	}

	/** Each page gives away one thing. */
	static String hint(int page, ServerLevel level, BlockPos from) {
		BlockPos to = MansionManager.mansionCenter(level);
		return switch (page) {
			case 1 -> to == null ? "The house is out there. I can't tell you where." : "The house is to the " + direction(from, to) + ".";
			case 2 -> to == null ? "It is further than you think." : distance(from, to);
			case 3 -> "When the candles burn upstairs, he is home. When the windows are dark, go in.";
			default -> "He can't follow you where the ceiling is low. But he keeps his best things where he can reach them.";
		};
	}

	static String direction(BlockPos from, BlockPos to) {
		// Minecraft: -z is north, +x is east.
		String[] names = {"east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast"};
		double angle = Math.toDegrees(Math.atan2(to.getZ() - from.getZ(), to.getX() - from.getX()));
		return names[(int) Math.floorMod(Math.round(angle / 45.0), 8)];
	}

	static String distance(BlockPos from, BlockPos to) {
		double dx = to.getX() - from.getX(), dz = to.getZ() - from.getZ();
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist < 60) {
			return "You're already here.";
		}
		long hundreds = Math.max(1, Math.round(dist / 100.0));
		return "About " + hundreds + " hundred steps from where you stand.";
	}
}
