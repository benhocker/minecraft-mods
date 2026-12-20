package net.benhocker.mimic;

import java.util.List;
import net.benhocker.mimic.entity.DoubleEntity;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.phys.Vec3;

/**
 * Writing on a sign near the double. The exact name (all four parts, in order; case, spaces and
 * lines don't matter) banishes it from the world for good. Anything else, and it attacks at once,
 * and the sign now says your name.
 */
public final class Banishing {
	/** The double must be this close to the sign to read it. */
	public static final double RANGE = 16.0;

	private Banishing() {
	}

	public static void onSignWritten(ServerLevel level, SignBlockEntity sign, ServerPlayer player, SignTextSlot slot) {
		MimicState state = MimicWorld.get(level);
		if (state.banished) {
			return;
		}
		StringBuilder written = new StringBuilder();
		for (Component line : sign.getText(slot).getMessages(false)) {
			written.append(line.getString()).append(' ');
		}
		if (MimicName.normalize(written.toString()).isEmpty()) {
			return;
		}
		DoubleEntity copy = DoubleEntity.nearest(level, Vec3.atCenterOf(sign.getBlockPos()), RANGE);
		if (copy == null) {
			return;
		}
		if (MimicName.matches(written.toString(), state.name)) {
			banish(level, copy, player, state);
		} else {
			wrongName(level, copy, sign, player, slot);
		}
	}

	private static void banish(ServerLevel level, DoubleEntity copy, ServerPlayer player, MimicState state) {
		copy.shatter(level);
		state.banished = true;
		List<ItemStack> back = List.copyOf(state.stolen);
		state.stolen.clear();
		MimicWorld.save(level.getServer(), state);
		ItemStack trophy = new ItemStack(ModContent.CRACKED_MIRROR);
		player.getInventory().placeItemBackInInventory(trophy, Prediction.SERVER_ONLY);
		for (ItemStack stack : back) {
			player.getInventory().placeItemBackInInventory(stack, Prediction.SERVER_ONLY);
		}
		level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6F, 0.5F);
		for (ServerPlayer p : level.getServer().getPlayerList().getPlayers()) {
			p.sendSystemMessage(Component.literal("Your double cracks like a mirror. " + state.fullName() + " is gone from this world.")
				.withStyle(ChatFormatting.LIGHT_PURPLE));
		}
		if (!back.isEmpty()) {
			player.sendSystemMessage(Component.literal("Everything it took is back.").withStyle(ChatFormatting.GRAY));
		}
		Mimic.LOGGER.info("{} banished the mimic {}.", player.getName().getString(), state.fullName());
	}

	private static void wrongName(ServerLevel level, DoubleEntity copy, SignBlockEntity sign, ServerPlayer player, SignTextSlot slot) {
		copy.enrage(player);
		Component empty = Component.empty();
		SignText old = sign.getText(slot);
		sign.setText(new SignText(List.of(empty, player.getName().copy(), empty, empty), List.of(empty, empty, empty, empty),
			old.getColor(), old.hasGlowingText()), slot);
		level.playSound(null, sign.getBlockPos(), SoundEvents.GLASS.breakSound().orElseThrow(), SoundSource.HOSTILE, 1.0F, 0.5F);
		net.benhocker.mimic.haunt.Fakes.chat(player, "that's not my name", false);
	}
}
