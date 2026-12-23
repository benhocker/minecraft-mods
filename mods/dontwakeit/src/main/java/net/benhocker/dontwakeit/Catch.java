package net.benhocker.dontwakeit;

import java.util.ArrayList;
import java.util.List;

import net.benhocker.dontwakeit.entity.MinerEntity;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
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
    /** He stops taking things once he has this many, however often you're caught. */
    private static final int MOST = 5;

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
        Nightmare.caught(player);
        state.nextCatch = server.overworld().getGameTime() + Pace.get().gap;
        state.save(server);
        Haunt.happened("catch");
        Hunt.clear(server);
        Hunt.spawnAt(player, MinerEntity.Mode.FACE, player.position());
        Cue.send(player, Cue.Kind.STING, 0);
        Haunt.later(server, 16, () -> {
            Cue.send(player, Cue.Kind.BLACKOUT, 60);
            Haunt.hear(player, Things.CAUGHT, player.position(), 1f, 1f);
        });
        Haunt.later(server, 36, () -> wake(player));
    }

    /** Whether he had this player only a moment ago. Then he doesn't come again, even in the mine. */
    static boolean resting(ServerPlayer player) {
        Pace pace = Pace.get();
        return player.level().getServer().overworld().getGameTime() < HauntState.get(player.level().getServer()).nextCatch - pace.gap + pace.rest;
    }

    /** One thing goes from the bag into his keeping: the best of three at random. */
    private static void steal(ServerPlayer player) {
        Inventory bag = player.getInventory();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < Inventory.INVENTORY_SIZE; i++) if (stealable(bag.getItem(i))) slots.add(i);
        if (slots.isEmpty() || taken(player).size() >= MOST) return;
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
        if (Nightmare.in(player)) Nightmare.leave(player, null);       // so the way out of the mine is the real bed
        Helpers.lost(player);
        Mine.drag(player);
        Haunt.tell(player, taken(player).isEmpty() ? "You wake up on cold rock, a long way down. He found nothing he wanted. There's a lift somewhere."
                : "You wake up on cold rock, a long way down. Your " + taken(player).getLast().getHoverName().getString() + " is gone. He keeps things at the bottom. There's a lift somewhere.");
    }

    /** With the mod switched off he has no business keeping anything. */
    static void tick(ServerPlayer player, HauntState state) {
        if (player.level().getServer().getTickCount() % 20 != 0 || !player.isAlive() || taken(player).isEmpty()) return;
        if (!state.enabled) giveBack(player);
    }
}
