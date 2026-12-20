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
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The Spatula Map, a compass map torn in three. Until you've found all three pieces its needle
 * points at the nearest piece still missing (Sunken Ship, Coral Ruins, Broken Lighthouse). With
 * all three it points at the Heirloom Spatula: on the seabed at the cave entrance (the lantern
 * cairn), and once you're underground at the chest itself. Which pieces you've found is kept on
 * the player, so a lost map (craft: compass + paper) remembers them. Drawn with the vanilla
 * recovery-compass needle; outside the reef it spins.
 */
public class SpatulaMapItem extends Item {
    public record Site(String name, int x, int z) {}

    public static final Site[] SITES = {
            new Site("Sunken Ship", StructureBuilder.SHIP_X, StructureBuilder.SHIP_Z),
            new Site("Coral Ruins", StructureBuilder.RUINS_X, StructureBuilder.RUINS_Z),
            new Site("Broken Lighthouse", StructureBuilder.LIGHTHOUSE_X, StructureBuilder.LIGHTHOUSE_Z),
    };

    public SpatulaMapItem(Properties properties) {
        super(properties);
    }

    public static String pieceTag(int piece) {
        return "hollowreef_piece_" + (piece + 1);
    }

    public static boolean hasPiece(Player player, int piece) {
        return player.entityTags().contains(pieceTag(piece));
    }

    public static int pieces(Player player) {
        int n = 0;
        for (int i = 0; i < SITES.length; i++) if (hasPiece(player, i)) n++;
        return n;
    }

    /** The missing piece nearest the player, or -1 once all three are found. */
    private static int nextPiece(Player player) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < SITES.length; i++) {
            if (hasPiece(player, i)) continue;
            double dx = SITES[i].x() - player.getX(), dz = SITES[i].z() - player.getZ();
            double d = dx * dx + dz * dz;
            if (d < bestD) {
                bestD = d;
                best = i;
            }
        }
        return best;
    }

    /** Where the needle should point for this player right now. */
    public static BlockPos target(Player player) {
        int next = nextPiece(player);
        if (next >= 0) return new BlockPos(SITES[next].x(), 0, SITES[next].z());
        Level level = player.level();
        int top = level.getHeight(Heightmap.Types.OCEAN_FLOOR, player.getBlockX(), player.getBlockZ());
        boolean underground = player.getY() < top - 2;
        return underground
                ? new BlockPos(StructureBuilder.SPATULA_X, 0, StructureBuilder.SPATULA_Z)
                : new BlockPos(StructureBuilder.CAVE_X, 0, StructureBuilder.CAVE_Z);
    }

    private static String targetName(Player player) {
        int next = nextPiece(player);
        if (next >= 0) return SITES[next].name() + " (piece " + (pieces(player) + 1) + " of 3)";
        return target(player).getX() == StructureBuilder.SPATULA_X ? "Heirloom Spatula" : "Cave entrance (spatula below)";
    }

    @Override
    public void inventoryTick(ItemStack stack, ServerLevel level, Entity owner, @Nullable EquipmentSlot slot) {
        if (!(owner instanceof ServerPlayer player)) return;
        BlockPos target = target(player);
        LodestoneTracker now = stack.get(DataComponents.LODESTONE_TRACKER);
        if (now == null || now.target().isEmpty() || !now.target().get().pos().equals(target)) {
            // Only x and z matter to the needle. tracked=false: no lodestone block is needed.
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
        return Component.literal("Spatula Map: ").withStyle(ChatFormatting.GOLD)
                .append(describe(player, targetName(player), t.getX(), t.getZ()).withStyle(ChatFormatting.YELLOW));
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (level.isClientSide() || !(user instanceof ServerPlayer player)) return InteractionResult.SUCCESS;
        if (!level.dimension().equals(HollowShellItem.REEF)) {
            player.sendOverlayMessage(Component.literal("The needle spins. The spatula is down in the reef.")
                    .withStyle(ChatFormatting.GOLD));
            return InteractionResult.SUCCESS;
        }
        player.sendSystemMessage(Component.literal("~ Spatula Map: " + pieces(player) + " of 3 pieces ~")
                .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        for (int i = 0; i < SITES.length; i++) {
            Site s = SITES[i];
            MutableComponent line = hasPiece(player, i)
                    ? Component.literal(" ✔ " + s.name() + ": found").withStyle(ChatFormatting.GREEN)
                    : Component.literal(" ✘ ").append(describe(player, s.name(), s.x(), s.z())).withStyle(ChatFormatting.GRAY);
            player.sendSystemMessage(line);
        }
        if (pieces(player) == SITES.length) {
            player.sendSystemMessage(Component.literal("The map is whole: a lantern on a cairn, a hole beside it, and an X at the bottom."
                    + " Two shapes are drawn next to the X. Don't look away from them.").withStyle(ChatFormatting.YELLOW));
        } else {
            player.sendSystemMessage(Component.literal("The needle points at the nearest missing piece.")
                    .withStyle(ChatFormatting.DARK_GRAY, ChatFormatting.ITALIC));
        }
        return InteractionResult.SUCCESS;
    }

    /** "Coral Ruins: 42 blocks, ahead on your right". */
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
