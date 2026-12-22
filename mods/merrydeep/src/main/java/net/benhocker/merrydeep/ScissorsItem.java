package net.benhocker.merrydeep;

import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Coco's good scissors: they cut plywood, and only plywood. */
public class ScissorsItem extends Item {
    public ScissorsItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        BlockState state = context.getLevel().getBlockState(context.getClickedPos());
        if (!state.is(Merrydeep.PLYWOOD)) return InteractionResult.PASS;
        if (context.getLevel() instanceof ServerLevel level) {
            // In Merrydeep the gap fills with sea; anywhere else it's just a gap.
            level.setBlockAndUpdate(context.getClickedPos(), (level.dimension().equals(Merrydeep.LEVEL) ? Blocks.WATER : Blocks.AIR).defaultBlockState());
            level.playSound(null, context.getClickedPos(), SoundEvents.SHEARS_SNIP, SoundSource.BLOCKS, 1f, 0.8f);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), context.getClickedPos().getX() + 0.5, context.getClickedPos().getY() + 0.5,
                    context.getClickedPos().getZ() + 0.5, 12, 0.3, 0.3, 0.3, 0);
        }
        return InteractionResult.SUCCESS;
    }
}
