package net.benhocker.tallman.item;

import net.benhocker.tallman.mansion.MansionManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/** A torn page from someone who found the mansion. Reading it tells you roughly where it is. */
public class DiaryPageItem extends Item {
	private static final String[] ENTRIES = {
		"Day 4. The tall man was standing at the treeline again. He never blinks.",
		"I followed the candlelight. I should not have followed the candlelight.",
		"When the windows are dark he is out walking. That is the only time to go in.",
		"He wore my brother's face for a while. Then a sheep's. Then nothing at all.",
		"Don't look away from him. Don't. Look. Away.",
		"The crypt is under the stairs. Whatever he keeps there, he keeps it close.",
		"There's a shelf in the library that isn't a shelf.",
	};

	public DiaryPageItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult use(Level level, Player player, InteractionHand hand) {
		if (level instanceof ServerLevel serverLevel) {
			String entry = ENTRIES[level.getRandom().nextInt(ENTRIES.length)];
			player.sendSystemMessage(Component.literal("\u201c" + entry + "\u201d").withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY));
			BlockPos mansion = MansionManager.mansionCenter(serverLevel);
			if (mansion != null) {
				player.sendSystemMessage(Component.literal(hint(player.blockPosition(), mansion)).withStyle(ChatFormatting.DARK_RED));
			}
		}
		return InteractionResult.SUCCESS;
	}

	static String hint(BlockPos from, BlockPos to) {
		double dx = to.getX() - from.getX();
		double dz = to.getZ() - from.getZ();
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist < 40) {
			return "Scrawled underneath: \"You're already here.\"";
		}
		// Minecraft: -z is north, +x is east.
		String[] names = {"east", "southeast", "south", "southwest", "west", "northwest", "north", "northeast"};
		double angle = Math.toDegrees(Math.atan2(dz, dx));
		int index = (int) Math.floorMod(Math.round(angle / 45.0), 8);
		String far = dist < 150 ? "close now" : dist < 400 ? "a few hundred steps" : "a long walk";
		return "Scrawled underneath: \"The house is to the " + names[index] + ", " + far + ".\"";
	}
}
