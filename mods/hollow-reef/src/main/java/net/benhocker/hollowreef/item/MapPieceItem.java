package net.benhocker.hollowreef.item;

import org.jspecify.annotations.Nullable;

import net.benhocker.hollowreef.HollowReef;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One of three torn pieces of the Spatula Map. The moment it's in your inventory it's pasted
 * into your map (the piece is used up, and you get a map if you had none).
 */
public class MapPieceItem extends Item {
    private final int index;

    public MapPieceItem(Properties properties, int index) {
        super(properties);
        this.index = index;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof ServerPlayer player)) return;
        stack.shrink(1);
        player.addTag(SpatulaMapItem.pieceTag(index));
        if (!player.getInventory().contains(s -> s.is(HollowReef.SPATULA_MAP))) {
            ItemStack map = new ItemStack(HollowReef.SPATULA_MAP);
            if (!player.getInventory().add(map)) player.drop(map, false, Prediction.SERVER_ONLY);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.8f);
        int found = SpatulaMapItem.pieces(player);
        if (found < 3) {
            player.sendSystemMessage(Component.literal("You paste the " + SpatulaMapItem.SITES[index].name()
                    + " piece into your Spatula Map. " + found + " of 3. The needle swings toward the next one.")
                    .withStyle(ChatFormatting.GOLD));
        } else {
            level.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 0.8f, 0.7f);
            player.sendSystemMessage(Component.literal("The last piece fits. The map is whole, and the needle turns toward the Heirloom Spatula.")
                    .withStyle(ChatFormatting.GOLD));
        }
    }
}
