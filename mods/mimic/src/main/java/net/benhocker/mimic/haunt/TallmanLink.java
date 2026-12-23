package net.benhocker.mimic.haunt;

import java.util.Optional;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jspecify.annotations.Nullable;

/**
 * The optional link with the Tallman mod: when he's somewhere near, the mimic's fake sounds come
 * from his direction, so following them walks you toward him. Found by name in the entity
 * registry, so neither mod needs the other.
 */
public final class TallmanLink {
	private static final Identifier TALLMAN = Identifier.fromNamespaceAndPath("tallman", "tallman");
	/** How far away Tallman can be and still be used as bait. He stalks from 30 to 60 blocks. */
	public static final double RANGE = 90.0;
	/** How often a lure goes toward him when he is around. */
	public static final float CHANCE = 0.75F;

	private static @Nullable Boolean loaded;

	private TallmanLink() {
	}

	public static boolean loaded() {
		if (loaded == null) {
			loaded = FabricLoader.getInstance().isModLoaded("tallman");
		}
		return loaded;
	}

	/** The nearest Tallman within {@link #RANGE} of the player, if the mod is there. */
	public static @Nullable Entity find(ServerLevel level, Player player) {
		if (!loaded()) {
			return null;
		}
		Optional<EntityType<?>> type = BuiltInRegistries.ENTITY_TYPE.getOptional(TALLMAN);
		if (type.isEmpty()) {
			return null;
		}
		Entity nearest = null;
		double best = RANGE * RANGE;
		AABB box = player.getBoundingBox().inflate(RANGE);
		for (Entity e : level.getEntities((Entity) null, box, e -> e.getType() == type.get() && e.isAlive())) {
			double d = e.distanceToSqr(player);
			if (d < best) {
				best = d;
				nearest = e;
			}
		}
		return nearest;
	}

	/**
	 * Where to put a lure so that walking to it leads toward Tallman: a standing spot a few
	 * blocks on the player's side of him. If he isn't around, the way to the mine (see
	 * {@link MineLink}). Null if there's neither or the dice say no.
	 */
	public static @Nullable BlockPos lureSpot(ServerLevel level, ServerPlayer player) {
		Entity tallman = find(level, player);
		if (tallman == null) {
			return MineLink.lureSpot(player);
		}
		if (level.getRandom().nextFloat() >= CHANCE) {
			return null;
		}
		Vec3 toPlayer = player.position().subtract(tallman.position());
		double dist = toPlayer.horizontalDistance();
		// close to him, but never closer to him than the player already is
		double back = Math.min(8.0, dist * 0.5);
		Vec3 at = dist < 1.0 ? tallman.position() : tallman.position().add(toPlayer.scale(back / dist));
		int x = (int) Math.floor(at.x);
		int z = (int) Math.floor(at.z);
		BlockPos spot = Spots.underground(level, player)
			? Spots.floorNear(level, x, (int) Math.floor(at.y), z, 6)
			: Spots.surface(level, x, z);
		return spot != null && Spots.canStand(level, spot) ? spot : null;
	}
}
