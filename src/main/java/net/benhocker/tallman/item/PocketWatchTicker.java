package net.benhocker.tallman.item;

import net.benhocker.tallman.ModContent;
import net.benhocker.tallman.Tallman;
import net.benhocker.tallman.entity.TallmanEntity;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

/** Plays the pocket watch's tick for anyone holding one. Faster when Tallman is near. */
public final class PocketWatchTicker {
	private PocketWatchTicker() {
	}

	public static void tick(ServerLevel level) {
		for (ServerPlayer player : level.players()) {
			if (!player.getMainHandItem().is(ModContent.POCKET_WATCH) && !player.getOffhandItem().is(ModContent.POCKET_WATCH)) {
				continue;
			}
			double nearest = 64.0;
			for (TallmanEntity tallman : level.getEntities(Tallman.TALLMAN, e -> e.isAlive() && e.distanceTo(player) < 64.0)) {
				nearest = Math.min(nearest, tallman.distanceTo(player));
			}
			// 64+ blocks away: once every 2 seconds. Right next to you: 5 times a second.
			int interval = (int) Math.max(4, Math.round(nearest / 64.0 * 40.0));
			if (level.getGameTime() % interval == 0) {
				float pitch = nearest < 64.0 ? 1.4F + (float) (1.0 - nearest / 64.0) * 0.6F : 1.4F;
				level.playSound(null, player, SoundEvents.NOTE_BLOCK_HAT, SoundSource.PLAYERS, 0.35F, pitch);
			}
		}
	}
}
