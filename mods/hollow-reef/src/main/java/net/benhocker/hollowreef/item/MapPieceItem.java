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
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * One of three torn pieces of the Spatula Map. As soon as one player carries all three, they
 * join into a {@link SpatulaMapItem}.
 */
public class MapPieceItem extends Item {
    private static final String[] SITES = {"Sunken Ship", "Coral Ruins", "Broken Lighthouse"};

    private final int index;

    public MapPieceItem(Properties properties, int index) {
        super(properties);
        this.index = index;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof ServerPlayer player)) return;
        if (tryJoin(player)) return;
        if ((slot == EquipmentSlot.MAINHAND || slot == EquipmentSlot.OFFHAND) && level.getGameTime() % 10 == 0) {
            player.sendOverlayMessage(Component.literal("Map piece " + (index + 1) + " of 3. Still missing: " + missing(player)
                    + ". They're on your Reef Compass.").withStyle(ChatFormatting.GOLD));
        }
    }

    private static String missing(ServerPlayer player) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 3; i++) {
            Item piece = HollowReef.MAP_PIECES[i];
            if (player.getInventory().contains(s -> s.is(piece))) continue;
            if (!out.isEmpty()) out.append(", ");
            out.append(SITES[i]);
        }
        return out.toString();
    }

    /** If the player has all three pieces, takes one of each and gives them the Spatula Map. */
    public static boolean tryJoin(ServerPlayer player) {
        Inventory inv = player.getInventory();
        int[] slots = new int[3];
        for (int i = 0; i < 3; i++) {
            slots[i] = -1;
            for (int s = 0; s < inv.getContainerSize(); s++) {
                if (inv.getItem(s).is(HollowReef.MAP_PIECES[i])) {
                    slots[i] = s;
                    break;
                }
            }
            if (slots[i] < 0) return false;
        }
        for (int s : slots) inv.getItem(s).shrink(1);
        ItemStack map = new ItemStack(HollowReef.SPATULA_MAP);
        if (!inv.add(map)) player.drop(map, false, Prediction.SERVER_ONLY);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1f, 0.8f);
        player.level().playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 0.8f, 0.7f);
        player.sendSystemMessage(Component.literal("The three pieces fit together. A needle is drawn in the middle, and it moves.")
                .withStyle(ChatFormatting.GOLD));
        player.sendSystemMessage(Component.literal("Hold the Spatula Map: its needle points at the Heirloom Spatula.")
                .withStyle(ChatFormatting.YELLOW));
        return true;
    }
}
