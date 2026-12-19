package net.benhocker.tallman.block;

import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * A crooked wooden board with a message scrawled in blood. Use it with an empty hand to
 * change the message. Comes as a standing sign on a post, or a board nailed to a wall.
 */
public class BloodySignBlock extends HorizontalDirectionalBlock {
	/** Must match the sign textures drawn by tools/make_props.py. */
	public static final String[] MESSAGES = {"GET OUT", "TURN BACK", "HE SEES YOU", "RUN", "HE IS HOME", "DONT LOOK AT HIM"};
	public static final IntegerProperty MESSAGE = IntegerProperty.create("message", 0, MESSAGES.length - 1);

	private static final VoxelShape POST = Block.column(3.0, 0.0, 16.0);
	private static final Map<Direction, VoxelShape> WALL = Shapes.rotateHorizontal(Block.boxZ(16.0, 2.0, 14.0, 13.0, 16.0));

	private final boolean onWall;

	public BloodySignBlock(Properties properties, boolean onWall) {
		super(properties);
		this.onWall = onWall;
		this.registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(MESSAGE, 0));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, MESSAGE);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return this.onWall ? WALL.get(state.getValue(FACING)) : POST;
	}

	@Override
	public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction facing = context.getHorizontalDirection().getOpposite();
		if (this.onWall && context.getClickedFace().getAxis().isHorizontal()) {
			facing = context.getClickedFace();
		}
		return this.defaultBlockState().setValue(FACING, facing);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
		level.setBlock(pos, state.cycle(MESSAGE), Block.UPDATE_ALL);
		return InteractionResult.SUCCESS;
	}
}
