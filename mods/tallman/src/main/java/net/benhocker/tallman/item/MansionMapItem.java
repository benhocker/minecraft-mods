package net.benhocker.tallman.item;

import java.util.Optional;
import net.benhocker.tallman.mansion.MansionManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import org.jspecify.annotations.Nullable;

/** Four diary pages pieced together. The needle points to the mansion, like a compass to a lodestone. */
public class MansionMapItem extends Item {
	public MansionMapItem(Properties properties) {
		super(properties);
	}

	@Override
	public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
		if (owner.tickCount % 20 != 0) {
			return;
		}
		BlockPos center = MansionManager.mansionCenter(level);
		if (center == null) {
			return;
		}
		GlobalPos target = GlobalPos.of(Level.OVERWORLD, center);
		LodestoneTracker current = stack.get(DataComponents.LODESTONE_TRACKER);
		if (current == null || !current.target().equals(Optional.of(target))) {
			stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(Optional.of(target), false));
		}
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return false;
	}
}
