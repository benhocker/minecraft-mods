package net.benhocker.mimic.client;

import java.util.HashMap;
import java.util.Map;
import net.benhocker.mimic.Mimic;
import net.benhocker.mimic.entity.DoubleEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** Keeps one {@link DoubleStandIn} per double in sight, posed like the double and dressed like you. */
public final class DoubleBodies {
	private static final Map<Integer, DoubleStandIn> BODIES = new HashMap<>();
	private static @Nullable ClientLevel lastLevel;

	private DoubleBodies() {
	}

	public static @Nullable DoubleStandIn get(DoubleEntity copy) {
		return BODIES.get(copy.getId());
	}

	public static void tick(ClientLevel level) {
		if (level != lastLevel) {
			BODIES.clear();
			lastLevel = level;
		}
		BODIES.keySet().removeIf(id -> !(level.getEntity(id) instanceof DoubleEntity d) || d.isRemoved());
		for (Entity e : level.entitiesForRendering()) {
			if (e instanceof DoubleEntity copy && e.getType() == Mimic.DOUBLE) {
				DoubleStandIn body = BODIES.computeIfAbsent(copy.getId(), id -> {
					DoubleStandIn b = new DoubleStandIn(level);
					b.setId(-2_000_000 - id);
					b.snapTo(copy.getX(), copy.getY(), copy.getZ(), copy.getYRot(), copy.getXRot());
					return b;
				});
				pose(copy, body);
			}
		}
	}

	private static void pose(DoubleEntity copy, DoubleStandIn body) {
		body.copies = copy.getCopied();
		body.xo = copy.xo;
		body.yo = copy.yo;
		body.zo = copy.zo;
		body.xOld = copy.xOld;
		body.yOld = copy.yOld;
		body.zOld = copy.zOld;
		body.setPos(copy.getX(), copy.getY(), copy.getZ());
		body.yRotO = copy.yRotO;
		body.xRotO = copy.xRotO;
		body.setYRot(copy.getYRot());
		body.setXRot(copy.getXRot());
		body.yBodyRotO = copy.yBodyRotO;
		body.yBodyRot = copy.yBodyRot;
		body.yHeadRotO = copy.yHeadRotO;
		body.yHeadRot = copy.yHeadRot;
		body.tickCount = copy.tickCount;
		body.setOnGround(copy.onGround());
		double dx = copy.getX() - copy.xo;
		double dz = copy.getZ() - copy.zo;
		float moved = (float) Math.sqrt(dx * dx + dz * dz);
		body.walkAnimation.update(Math.min(moved * 4.0F, 1.0F), 0.4F, 1.0F);
		// It wears what you wear and holds what you hold.
		Player you = copy.copiedPlayer();
		if (you != null && copy.tickCount % 5 == 0) {
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				if (slot.getType() == EquipmentSlot.Type.HUMANOID_ARMOR || slot.getType() == EquipmentSlot.Type.HAND) {
					ItemStack yours = you.getItemBySlot(slot);
					if (!ItemStack.matches(yours, body.getItemBySlot(slot))) {
						body.setItemSlot(slot, yours.copy());
					}
				}
			}
			body.setMainArm(you.getMainArm());
		}
	}
}
