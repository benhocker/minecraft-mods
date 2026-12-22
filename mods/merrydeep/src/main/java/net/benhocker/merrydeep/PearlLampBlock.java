package net.benhocker.merrydeep;

import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/** The pearl, retired: a lamp that plays the town theme, over and over, until you ask it to stop. */
public class PearlLampBlock extends Block implements SimpleWaterloggedBlock {
    public static final BooleanProperty PLAYING = BooleanProperty.create("playing");
    private static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 13, 14);
    /** As long as the tune: 36 bars at 120 beats a minute. */
    private static final int LENGTH = 72 * 20;

    public PearlLampBlock(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(PLAYING, false).setValue(WATERLOGGED, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PLAYING, WATERLOGGED);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).is(Fluids.WATER));
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level instanceof ServerLevel server) {
            boolean play = !state.getValue(PLAYING);
            level.setBlockAndUpdate(pos, state.setValue(PLAYING, play));
            if (play) play(server, pos);
            else stop(server, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** Dropped things float off and out of reach in Merrydeep, and there's only one of these. */
    @Override
    public void playerDestroy(ServerLevel level, ServerPlayer player, BlockPos pos, BlockState state, @Nullable BlockEntity entity, ItemStack tool) {
        if (level.dimension().equals(Merrydeep.LEVEL)) Show.give(player, new ItemStack(this));
        else super.playerDestroy(level, player, pos, state, entity, tool);
    }

    private void play(ServerLevel level, BlockPos pos) {
        level.playSound(null, pos, Merrydeep.PEARL_THEME, SoundSource.RECORDS, 1.5f, 1f);
        level.scheduleTick(pos, this, LENGTH);
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!state.getValue(PLAYING)) return;
        // shortcut: switched off and on again, the first tick asked for still counts, so the tune starts over early once
        stop(level, pos);
        play(level, pos);
    }

    @Override
    protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
        if (state.getValue(PLAYING)) stop(level, pos);
    }

    private static void stop(ServerLevel level, BlockPos pos) {
        level.getServer().getPlayerList().broadcast(null, pos.getX(), pos.getY(), pos.getZ(), 40, level.dimension(),
                new ClientboundStopSoundPacket(Merrydeep.id("pearl.theme"), SoundSource.RECORDS));
    }
}
