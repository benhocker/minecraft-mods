package net.benhocker.hollowreef.item;

import java.util.Optional;

import org.jspecify.annotations.Nullable;

import net.benhocker.hollowreef.world.StructureBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.LodestoneTracker;
import net.minecraft.world.level.Level;

/**
 * Points at one of the reef's landmarks. Right-click to switch landmark; sneak and right-click
 * for the "map", a list of every landmark with its distance and which way to turn. While held,
 * the action bar shows where it points. The needle uses the vanilla lodestone-compass rendering,
 * so it spins outside the reef.
 */
public class ReefCompassItem extends Item {
    public record Landmark(String name, int x, int z) {}

    public static final Landmark[] LANDMARKS = {
            new Landmark("Pineapple House", 0, 0),
            new Landmark("The Diner", StructureBuilder.DINER_X + 8, StructureBuilder.DINER_Z + 5),
            new Landmark("Fish Tank", StructureBuilder.DINER_X + 4, StructureBuilder.DINER_Z + 17),
            // Each holds a piece of the Spatula Map. (The Old Cave used to be here: now the map
            // is what leads you to it.)
            new Landmark("Sunken Ship", StructureBuilder.SHIP_X, StructureBuilder.SHIP_Z),
            new Landmark("Coral Ruins", StructureBuilder.RUINS_X, StructureBuilder.RUINS_Z),
            new Landmark("Broken Lighthouse", StructureBuilder.LIGHTHOUSE_X, StructureBuilder.LIGHTHOUSE_Z),
    };

    public ReefCompassItem(Properties properties) {
        super(properties);
    }

    /** A compass already pointing at the given landmark. */
    public static ItemStack pointingAt(Item item, int landmark) {
        ItemStack stack = new ItemStack(item);
        setTarget(stack, landmark);
        return stack;
    }

    public static int target(ItemStack stack) {
        LodestoneTracker tracker = stack.get(DataComponents.LODESTONE_TRACKER);
        if (tracker == null || tracker.target().isEmpty()) return -1;
        BlockPos p = tracker.target().get().pos();
        for (int i = 0; i < LANDMARKS.length; i++) {
            if (LANDMARKS[i].x() == p.getX() && LANDMARKS[i].z() == p.getZ()) return i;
        }
        return -1;
    }

    public static void setTarget(ItemStack stack, int landmark) {
        Landmark l = LANDMARKS[Math.floorMod(landmark, LANDMARKS.length)];
        // Only x and z matter to the needle. tracked=false: no lodestone block is needed.
        stack.set(DataComponents.LODESTONE_TRACKER, new LodestoneTracker(
                Optional.of(GlobalPos.of(HollowShellItem.REEF, new BlockPos(l.x(), 0, l.z()))), false));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (level.isClientSide() || !(user instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        ItemStack stack = player.getItemInHand(hand);

        if (!level.dimension().equals(HollowShellItem.REEF)) {
            player.sendOverlayMessage(Component.literal("The needle spins. It only knows the reef.")
                    .withStyle(ChatFormatting.DARK_AQUA));
            return InteractionResult.SUCCESS;
        }

        if (player.isShiftKeyDown()) {
            showMap(player, target(stack));
            return InteractionResult.SUCCESS;
        }

        int next = Math.floorMod(target(stack) + 1, LANDMARKS.length);
        setTarget(stack, next);
        level.playSound(null, player.blockPosition(), SoundEvents.LODESTONE_COMPASS_LOCK, SoundSource.PLAYERS, 0.6f, 1.2f);
        player.sendOverlayMessage(readout(player, next));
        return InteractionResult.SUCCESS;
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (target(stack) < 0) setTarget(stack, 0);
        if (!(owner instanceof ServerPlayer player)) return;
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) return;
        if (!level.dimension().equals(HollowShellItem.REEF)) return;
        if (level.getGameTime() % 10 != 0) return;
        player.sendOverlayMessage(readout(player, target(stack)));
    }

    private static void showMap(ServerPlayer player, int current) {
        player.sendSystemMessage(Component.literal("~ Reef Map ~").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD));
        for (int i = 0; i < LANDMARKS.length; i++) {
            MutableComponent line = Component.literal(i == current ? " > " : "   ")
                    .append(describe(player, i));
            player.sendSystemMessage(line.withStyle(i == current ? ChatFormatting.WHITE : ChatFormatting.GRAY));
        }
        player.sendSystemMessage(Component.literal("Right-click the compass to point it somewhere else.")
                .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
    }

    private static Component readout(Player player, int landmark) {
        return Component.literal("Compass: ").withStyle(ChatFormatting.DARK_AQUA)
                .append(describe(player, landmark).withStyle(ChatFormatting.AQUA));
    }

    /** "The Diner: 42 blocks, to your right". */
    private static MutableComponent describe(Player player, int landmark) {
        Landmark l = LANDMARKS[Math.floorMod(landmark, LANDMARKS.length)];
        return describe(player, l.name(), l.x(), l.z());
    }

    public static MutableComponent describe(Player player, String name, int x, int z) {
        double dx = x + 0.5 - player.getX();
        double dz = z + 0.5 - player.getZ();
        int dist = (int) Math.round(Math.sqrt(dx * dx + dz * dz));
        if (dist < 6) return Component.literal(name + ": you're here");
        return Component.literal(name + ": " + dist + " blocks, " + way(player, dx, dz));
    }

    private static String way(Player player, double dx, double dz) {
        float targetYaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        float rel = Mth.wrapDegrees(targetYaw - player.getYRot());
        if (Math.abs(rel) <= 30) return "straight ahead";
        if (Math.abs(rel) >= 150) return "behind you";
        if (rel > 0) return rel < 90 ? "ahead on your right" : "behind you on the right";
        return rel > -90 ? "ahead on your left" : "behind you on the left";
    }
}
