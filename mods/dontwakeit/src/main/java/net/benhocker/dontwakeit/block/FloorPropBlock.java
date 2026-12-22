package net.benhocker.dontwakeit.block;

import net.benhocker.dontwakeit.Bait;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A small thing on the floor, facing some way. The takeable ones are bait. */
public class FloorPropBlock extends HorizontalDirectionalBlock {
    private final VoxelShape shape;
    private final boolean bait;

    public FloorPropBlock(Properties properties, VoxelShape shape, boolean bait) {
        super(properties);
        this.shape = shape;
        this.bait = bait;
        registerDefaultState(defaultBlockState().setValue(FACING, net.minecraft.core.Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return shape;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!bait) return InteractionResult.PASS;
        if (player instanceof ServerPlayer taker) Bait.take(taker, pos, state);
        return InteractionResult.SUCCESS;
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (bait && player instanceof ServerPlayer taker) Bait.take(taker, pos, state);
        return super.playerWillDestroy(level, pos, state, player);
    }
}
