package net.benhocker.mimic.haunt;

import net.benhocker.mimic.MimicState;
import net.benhocker.mimic.ModContent;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * What the mimic armor shows, each piece on its own, only to the one wearing it:
 * <ul>
 *   <li>helmet: fake chat lines are purple and marked "(not you)" ({@link Fakes#chat})</li>
 *   <li>chestplate: blocks it built, and doors it opened, give off purple sparks</li>
 *   <li>leggings: a fake sound bursts purple where it came from, and you're told it wasn't real</li>
 *   <li>boots: your own footsteps are silent (see the step-sound mixins)</li>
 * </ul>
 */
public final class Marks {
	/** The chestplate shows builds this close. */
	private static final double BUILD_RANGE = 40.0;

	private Marks() {
	}

	public static boolean seesFakeChat(ServerPlayer player) {
		return ModContent.wears(player, ModContent.MIMIC_HELMET);
	}

	public static void fakeSound(ServerPlayer player, double x, double y, double z) {
		if (!ModContent.wears(player, ModContent.MIMIC_LEGGINGS)) {
			return;
		}
		player.level().sendParticles(player, ParticleTypes.WITCH, true, true, x, y + 0.5, z, 10, 0.3, 0.4, 0.3, 0.0);
		player.sendSystemMessage(Component.literal("That sound isn't real.").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC), true);
	}

	/** Once a second: sparks on its builds and opened doors, for anyone in the chestplate. */
	public static void tick(MinecraftServer server, MimicState state) {
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!ModContent.wears(player, ModContent.MIMIC_CHESTPLATE) || player.level() != server.overworld()) {
				continue;
			}
			for (BlockPos pos : state.fakeBuilds) {
				spark(player, pos);
			}
			for (Haunt.Lure lure : Haunt.lures(player)) {
				if (lure.kind() == Haunt.Kind.DOOR) {
					spark(player, lure.pos());
					spark(player, lure.pos().above());
				}
			}
		}
	}

	private static void spark(ServerPlayer player, BlockPos pos) {
		if (pos.closerToCenterThan(player.position(), BUILD_RANGE)) {
			player.level().sendParticles(player, ParticleTypes.WITCH, true, true,
				pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.3, 0.3, 0.3, 0.0);
		}
	}
}
