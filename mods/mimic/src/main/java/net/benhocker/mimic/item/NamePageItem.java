package net.benhocker.mimic.item;

import java.util.List;
import java.util.Locale;
import net.benhocker.mimic.MimicName;
import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.MimicWorld;
import net.benhocker.mimic.ModContent;
import net.minecraft.ChatFormatting;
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
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;

/**
 * A page from a victim's notebook. Each holds one of the four parts of this world's mimic name
 * (which part is in the page's "Page" data, 1 to 4, set by the loot table). Right-click to read it;
 * after that the part is written on the page's tooltip too.
 */
public class NamePageItem extends Item {
	private static final String[] NOTES = {
		"Day 2. I heard myself walking behind me. I stopped. The steps didn't.",
		"It wrote in chat with my name. My friends answered it. They went to look.",
		"Don't open the doors it opens. Don't follow the digging. It's never anyone.",
		"It can copy everything but its own name. Write the whole name on a sign where it can see. Spell it right.",
	};

	public NamePageItem(Properties properties) {
		super(properties);
	}

	/** A page with this number (1 to 4), unread. */
	public static ItemStack page(int page) {
		ItemStack stack = new ItemStack(ModContent.NAME_PAGE);
		setPage(stack, page);
		return stack;
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel serverLevel) {
			ItemStack stack = player.getItemInHand(hand);
			int page = pageOf(stack);
			if (page == 0) {
				page = 1 + level.getRandom().nextInt(MimicName.PARTS);
				if (stack.getCount() > 1) {
					ItemStack one = stack.split(1);
					setPage(one, page);
					stack = one;
					player.getInventory().placeItemBackInInventory(one, Prediction.SERVER_ONLY);
				} else {
					setPage(stack, page);
				}
			}
			MimicState state = MimicWorld.get(serverLevel);
			String part = part(state, page);
			player.sendSystemMessage(Component.literal("Name page " + page + " of " + MimicName.PARTS).withStyle(ChatFormatting.DARK_GRAY));
			player.sendSystemMessage(Component.literal("\u201c" + NOTES[page - 1] + "\u201d").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
			player.sendSystemMessage(Component.literal("Underlined twice: the " + MimicName.ordinal(page) + " part of its name is ")
				.withStyle(ChatFormatting.DARK_PURPLE)
				.append(Component.literal(part).withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD)));
			stack.set(DataComponents.LORE, new ItemLore(List.of(
				Component.literal("Part " + page + " of " + MimicName.PARTS + ": " + part)
					.withStyle(style -> style.withItalic(false).withColor(ChatFormatting.LIGHT_PURPLE)))));
		}
		return InteractionResult.SUCCESS;
	}

	public static String part(MimicState state, int page) {
		return state.name.size() >= page ? state.name.get(page - 1).toUpperCase(Locale.ROOT) : "?";
	}

	public static int pageOf(ItemStack stack) {
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data == null ? 0 : Math.clamp(data.copyTag().getIntOr("Page", 0), 0, MimicName.PARTS);
	}

	static void setPage(ItemStack stack, int page) {
		CompoundTag tag = new CompoundTag();
		tag.putInt("Page", page);
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
	}
}
