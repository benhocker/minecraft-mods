package net.benhocker.mimic.haunt;

import java.util.function.Function;
import java.util.function.Predicate;
import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.MimicSwitch;
import net.benhocker.mimic.entity.DoubleEntity;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ObjectShare;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * The optional link with Don't Wake It: the mimic's voice calls you to the mine, and only one of
 * them hunts you at a time. Each mod leaves a function in the loader's shared list, so neither
 * needs the other.
 */
public final class MineLink {
	/** How often a lure goes toward the mine when there's one to go to. */
	private static final float CHANCE = 0.5F;

	private MineLink() {
	}

	/** Tell the others when the double is hunting somebody. */
	public static void init() {
		share().put("mimic:chasing", (Predicate<ServerPlayer>) player -> MimicSwitch.enabled()
			&& !player.level().getEntities(Mimic.DOUBLE, d -> d.isAlive() && d.getMode() == DoubleEntity.MODE_HUNT
				&& player.getUUID().equals(d.getCopied())).isEmpty());
	}

	/** The miner has this player, so the mimic keeps out of it. */
	@SuppressWarnings("unchecked")
	public static boolean busy(ServerPlayer player) {
		return share().get("dontwakeit:chasing") instanceof Predicate<?> chasing && ((Predicate<ServerPlayer>) chasing).test(player);
	}

	/** Somewhere on the way to the mine for a lure, or null: no mine, no need, or the dice say no. */
	@SuppressWarnings("unchecked")
	static @Nullable BlockPos lureSpot(ServerPlayer player) {
		return player.getRandom().nextFloat() < CHANCE && share().get("dontwakeit:lure") instanceof Function<?, ?> lure
			? ((Function<ServerPlayer, BlockPos>) lure).apply(player) : null;
	}

	/** Inside the mine or a nightmare. Nothing there is the mimic's to build on or steal. */
	public static boolean theirs(ServerLevel level) {
		return level.dimension().identifier().getNamespace().equals("dontwakeit");
	}

	private static ObjectShare share() {
		return FabricLoader.getInstance().getObjectShare();
	}
}
