package net.benhocker.hollowreef.item;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import net.benhocker.hollowreef.world.StructureBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The three map pieces joined: a compass map whose needle points at the Heirloom Spatula. On the
 * seabed it points at the cave's entrance (the lantern cairn); once you're underground it points
 * at the chest itself. Drawn with the vanilla recovery-compass needle.
 */
public class SpatulaMapItem extends Item {
    public SpatulaMapItem(Properties properties) {
        super(properties);
    }

    /** Where the needle should point for this player: the cave mouth, or the chest once underground. */
    public static BlockPos target(Player player) {
        Level level = player.level();
        int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, player.getBlockX(), player.getBlockZ());
        boolean underground = player.getY() < top - 2;
        return underground
                ? new BlockPos(StructureBuilder.SPATULA_X, 0, StructureBuilder.SPATULA_Z)
                : new BlockPos(StructureBuilder.CAVE_X, 0, StructureBuilder.CAVE_Z);
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof ServerPlayer player)) return;
        BlockPos target = target(player);
        LodestoneTracker now = stack.get(DataComponents.LODESTONE_TRACKER);
        if (now == null || now.target().isEmpty() || !now.target().get().pos().equals(target)) {
            stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(
                    Optional.of(GlobalPos.of(HollowShellItem.REEF, target)), false));
        }
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) return;
        if (!level.dimension().equals(HollowShellItem.REEF)) return;
        if (level.getGameTime() % 10 != 0) return;
        player.sendOverlayMessage(readout(player));
    }

    private static Component readout(Player player) {
        BlockPos t = target(player);
        boolean chest = t.getX() == StructureBuilder.SPATULA_X;
        String name = chest ? "Heirloom Spatula" : "Cave entrance (spatula below)";
        return Component.literal("Spatula Map: ").withStyle(ChatFormatting.GOLD)
                .append(ReefCompassItem.describe(player, name, t.getX(), t.getZ()).withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (level.isClientSide() || !(user instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        if (!level.dimension().equals(HollowShellItem.REEF)) {
            player.sendOverlayMessage(Component.literal("The needle spins. The spatula is down in the reef.")
                    .withStyle(ChatFormatting.GOLD));
            return InteractionResult.SUCCESS;
        }
        player.sendSystemMessage(Component.literal("The map shows a lantern on a cairn, a hole beside it, and an X at the bottom."
                + " Two shapes are drawn next to the X. Don't look away from them.").withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(readout(player));
        return InteractionResult.SUCCESS;
    }
}
