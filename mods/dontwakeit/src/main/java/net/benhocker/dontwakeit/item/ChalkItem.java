package net.benhocker.dontwakeit.item;

import net.benhocker.dontwakeit.Doors;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.DoorBlock;

/** Sneak and draw on a door with it, after dark. */
public class ChalkItem extends Item {
    public ChalkItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof DoorBlock)) return InteractionResult.PASS;
        if (context.getPlayer() instanceof ServerPlayer player && Doors.mark(player, context.getClickedPos(), context.getClickedFace())) context.getItemInHand().shrink(1);
        return InteractionResult.SUCCESS;
    }
}
