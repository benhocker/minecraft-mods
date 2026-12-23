package net.benhocker.tallman.entity;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;
import net.benhocker.tallman.mansion.MansionManager;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * The optional link with The Mimic and Don't Wake It: when one of them is chasing you, Tallman may
 * be standing where you're running. He doesn't chase. Each of those mods leaves a function in the
 * loader's shared list that says whether it's after a player, so none of the three needs another.
 */
final class Ambush {
	private static final String[] CHASERS = {"dontwakeit:chasing", "mimic:chasing"};
	private static final int CHECK_EVERY = 20;
	/** How often he turns up in a chase. Decided once for each. */
	private static final float CHANCE = 0.6F;
	/** Blocks covered since the last look that count as running away. */
	private static final double RUNNING = 3.0;

	private static final class Chase {
		boolean wanted;
		Vec3 last;
	}

	private static final Map<UUID, Chase> CHASES = new HashMap<>();

	private Ambush() {
	}

	@SuppressWarnings("unchecked")
	static boolean chased(ServerPlayer player) {
		for (String name : CHASERS) {
			if (FabricLoader.getInstance().getObjectShare().get(name) instanceof Predicate<?> chasing
					&& ((Predicate<ServerPlayer>) chasing).test(player)) {
				return true;
			}
		}
		return false;
	}

	/** Called every tick for a level he may visit. */
	static void tick(ServerLevel level) {
		if (level.getGameTime() % CHECK_EVERY != 0) {
			return;
		}
		for (ServerPlayer player : level.players()) {
			if (player.isSpectator() || !player.isAlive() || !chased(player)) {
				CHASES.remove(player.getUUID());
				continue;
			}
			Chase chase = CHASES.get(player.getUUID());
			if (chase == null) {
				chase = new Chase();
				chase.wanted = level.getRandom().nextFloat() < CHANCE;
				chase.last = player.position();
				CHASES.put(player.getUUID(), chase);
				continue;
			}
			Vec3 run = player.position().subtract(chase.last).multiply(1.0, 0.0, 1.0);
			chase.last = player.position();
			if (chase.wanted && run.length() > RUNNING && run.length() < 20.0 && !TallmanSpawner.present(level)
					&& !MansionManager.inTerritory(level, player.blockPosition())) {
				BlockPos pos = TallmanSpawner.ahead(level, player, Math.atan2(run.z, run.x));
				TallmanEntity tallman = pos == null ? null : TallmanSpawner.arrive(level, player, pos);
				if (tallman != null) {
					tallman.waitFor(player);
					chase.wanted = false;
				}
			}
		}
	}
}
