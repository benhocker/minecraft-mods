package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;

import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;

/**
 * Being caught. It never hurts: the lights go out, something is gone from your bag, and you come to somewhere else.
 *
 * <p>What he took is kept with the player, in the same file as their inventory, so the two are always saved together: no crash
 * can lose it or make a second one.
 */
public final class Catch {
    static final AttachmentType<List<ItemStack>> TAKEN = AttachmentRegistry.create(DontWakeIt.id("taken"),
            b -> b.persistent(ItemStack.CODEC.listOf()).copyOnDeath());
    /** Two in-game days of play between catches, so he doesn't keep getting in the way of building. */
    static final long GAP = 2 * Haunt.DAY;

    private Catch() {}

    static void register() {}

    public static List<ItemStack> taken(ServerPlayer player) {
        return player.getAttachedOrElse(TAKEN, List.of());
    }

    /** He has you. */
    public static void take(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        HauntState state = HauntState.get(server);
        player.closeContainer();
        player.stopRiding();
        if (player.isSleeping()) player.stopSleepInBed(true, true);
        steal(player);
        state.nextCatch = server.overworld().getGameTime() + GAP;
        state.save(server);
        Hunt.clear(server);
        Hunt.spawnAt(player, MinerEntity.Mode.FACE, player.position());
        Cue.send(player, Cue.Kind.STING, 0);
        Haunt.later(server, 16, () -> {
            Cue.send(player, Cue.Kind.BLACKOUT, 60);
            Haunt.hear(player, Things.CAUGHT, player.position(), 1f, 1f);
        });
        Haunt.later(server, 36, () -> wake(player));
    }

    /** One thing goes from the bag into his keeping: the best of three at random. */
    private static void steal(ServerPlayer player) {
        Inventory bag = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) if (stealable(bag.getItem(i))) slots.add(i);
        if (slots.isEmpty()) return;
        int best = -1;
        for (int i = 0; i < 3; i++) {
            int slot = slots.get(player.getRandom().nextInt(slots.size()));
            if (best < 0 || worth(bag.getItem(slot)) > worth(bag.getItem(best))) best = slot;
        }
        List<ItemStack> taken = new ArrayList<>(taken(player));
        taken.add(bag.removeItemNoUpdate(best));
        player.setAttached(TAKEN, List.copyOf(taken));
        bag.setChanged();
    }

    /** Not his own things, and not a box with half of somebody's life in it. */
    private static boolean stealable(ItemStack stack) {
        return !stack.isEmpty() && !stack.is(Things.KEEPSAKES) && !stack.has(DataComponents.CONTAINER) && !stack.has(DataComponents.BUNDLE_CONTENTS);
    }

    private static int worth(ItemStack stack) {
        return (stack.isEnchanted() ? 4 : 0) + (stack.isDamageableItem() ? 2 : 0) + (stack.getRarity() == Rarity.COMMON ? 0 : 1);
    }

    /** Puts back as much as there's room for. True if he has nothing left of theirs. */
    static boolean giveBack(ServerPlayer player) {
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack stack : taken(player)) {
            ItemStack copy = stack.copy();
            player.getInventory().add(copy);
            if (!copy.isEmpty()) left.add(copy);
        }
        if (left.isEmpty()) player.removeAttached(TAKEN);
        else player.setAttached(TAKEN, List.copyOf(left));
        return left.isEmpty();
    }

    private static void wake(ServerPlayer player) {
        if (player.isRemoved() || !player.isAlive()) return;
        player.resetFallDistance();
        player.clearFire();
        BlockPos near = Spots.stand(player.level(), player, 24, 40, 180, false);
        if (near != null) player.teleportTo(near.getX() + 0.5, near.getY(), near.getZ() + 0.5);
        Haunt.tell(player, taken(player).isEmpty() ? "You wake up on the cold ground. He found nothing he wanted."
                : "You wake up on the cold ground. Your " + taken(player).getLast().getHoverName().getString() + " is gone.");
    }

    /** With the mod switched off he has no business keeping anything. */
    static void tick(ServerPlayer player, HauntState state) {
        if (player.level().getServer().getTickCount() % 20 != 0 || !player.isAlive() || taken(player).isEmpty()) return;
        // shortcut: until there's a mine to win it back from, it turns up in your bag when he's next allowed to come
        if (!state.enabled || player.level().getServer().overworld().getGameTime() >= state.nextCatch - Haunt.DAY) giveBack(player);
    }
}
