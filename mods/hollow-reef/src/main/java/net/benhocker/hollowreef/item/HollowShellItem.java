package net.benhocker.hollowreef.item;

import java.util.Set;

import net.benhocker.hollowreef.HollowReef;
import net.benhocker.hollowreef.world.Story;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/** Right-click to sink into the Hollow Reef; right-click again there to surface in the Overworld. */
public class HollowShellItem extends Item {
    public static final ResourceKey<Level> REEF =
            ResourceKey.create(Registries.DIMENSION, HollowReef.id("hollow_reef"));

    public HollowShellItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player user, InteractionHand hand) {
        if (level.isClientSide() || !(user instanceof ServerPlayer player)) {
            return InteractionResult.SUCCESS;
        }

        if (!net.benhocker.hollowreef.HollowSwitch.enabled()) {
            player.sendOverlayMessage(Component.literal("The shell is silent. (Hollow Reef is off: /hollowreef enable)"));
            return InteractionResult.FAIL;
        }

        boolean inReef = level.dimension().equals(REEF);
        ServerLevel target = player.level().getServer().getLevel(inReef ? Level.OVERWORLD : REEF);
        if (target == null) {
            player.sendOverlayMessage(Component.literal("The reef does not answer."));
            return InteractionResult.FAIL;
        }

        if (!inReef && !Story.started(player)) {
            Story.visit(player, target);
            player.getCooldowns().addCooldown(player.getItemInHand(hand), 100);
            return InteractionResult.SUCCESS;
        }

        int x = player.getBlockX();
        int z = player.getBlockZ();
        Heightmap.Types map = inReef ? Heightmap.Types.MOTION_BLOCKING_NO_LEAVES : Heightmap.Types.OCEAN_FLOOR;
        // Load the chunk first: an unloaded chunk reports the bottom of the world, and you'd fall into the void.
        target.getChunk(x >> 4, z >> 4);
        int y = target.getHeight(map, x, z);

        player.teleportTo(target, x + 0.5, y, z + 0.5, Set.of(), player.getYRot(), player.getXRot(), true);
        player.getCooldowns().addCooldown(player.getItemInHand(hand), 100);
        return InteractionResult.SUCCESS;
    }
}
