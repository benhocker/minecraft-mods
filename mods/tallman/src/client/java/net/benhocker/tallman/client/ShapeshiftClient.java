package net.benhocker.tallman.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Map;
import java.util.WeakHashMap;
import net.benhocker.tallman.shapeshift.Shapeshift;
import net.benhocker.tallman.shapeshift.ShapeshiftRequest;
import net.benhocker.tallman.shapeshift.ShapeshiftState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import org.jspecify.annotations.Nullable;

/** The shapeshift key, and the animal bodies that shifted players are drawn as. */
public final class ShapeshiftClient {
	public static final KeyMapping KEY = KeyMappingHelper.registerKeyMapping(
		new KeyMapping("key.tallman.shapeshift", InputConstants.KEY_H, KeyMapping.Category.MISC));

	/** Set while the game reads the local player for its hands and overlays: draw the real player then. */
	public static boolean extractingOwnPlayer;

	private static final Map<Player, LivingEntity> BODIES = new WeakHashMap<>();
	private static final RandomSource SHAKE = RandomSource.create();

	private ShapeshiftClient() {
	}

	public static void init() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (KEY.consumeClick()) {
				if (client.player != null && ClientPlayNetworking.canSend(ShapeshiftRequest.TYPE)) {
					ClientPlayNetworking.send(new ShapeshiftRequest());
				}
			}
			if (client.level == null) {
				BODIES.clear();
				return;
			}
			for (Player player : client.level.players()) {
				updateBody(player);
			}
		});
	}

	/** The animal to draw in this player's place, or null to draw the player. */
	public static @Nullable LivingEntity bodyFor(Player player) {
		return extractingOwnPlayer ? null : BODIES.get(player);
	}

	private static void updateBody(Player player) {
		ShapeshiftState state = Shapeshift.state(player);
		EntityType<? extends LivingEntity> wanted = switch (state.form()) {
			case 1 -> EntityTypes.SHEEP;
			case 2 -> EntityTypes.COW;
			case 3 -> EntityTypes.WOLF;
			default -> null;
		};
		if (wanted == null) {
			BODIES.remove(player);
			return;
		}
		LivingEntity body = BODIES.get(player);
		if (body == null || body.getType() != wanted) {
			body = wanted.create(player.level(), EntitySpawnReason.LOAD);
			if (body == null) {
				return;
			}
			body.setId(-2_000_000 - player.getId());   // never added to the level
			BODIES.put(player, body);
		}
		// the borrowed body never sits quite still
		double jx = (SHAKE.nextDouble() - 0.5) * 0.08, jz = (SHAKE.nextDouble() - 0.5) * 0.08;
		body.xo = player.xo + jx;
		body.yo = player.yo;
		body.zo = player.zo + jz;
		body.xOld = player.xOld + jx;
		body.yOld = player.yOld;
		body.zOld = player.zOld + jz;
		body.setPos(player.getX() + jx, player.getY(), player.getZ() + jz);
		body.yRotO = player.yRotO;
		body.xRotO = player.xRotO;
		body.setYRot(player.getYRot());
		body.setXRot(player.getXRot());
		body.yBodyRotO = player.yBodyRotO;
		body.yBodyRot = player.yBodyRot;
		body.yHeadRotO = player.yHeadRotO;
		body.yHeadRot = player.yHeadRot;
		body.tickCount = player.tickCount;
		body.setOnGround(player.onGround());
		double dx = player.getX() - player.xo, dz = player.getZ() - player.zo;
		body.walkAnimation.update(Math.min((float) Math.sqrt(dx * dx + dz * dz) * 4.0F, 1.0F), 0.4F, 1.0F);
	}
}
