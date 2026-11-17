package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.bender.Element;
import com.avatarbending.world.entrance.Entrances;

/**
 * The seal of an element entrance (decision 130): nine of these are the 3 x 3 floor of the small temple's well, the
 * official symbol of their element spread over them. {@code part} picks the tile (row by row from the north-west corner)
 * and {@code facing} turns the picture with the temple, so a temple built turned still shows the emblem whole.
 * <p>
 * Closed it is solid; {@code open} it has no shape and draws nothing, and whoever stands on it drops into the shaft
 * beneath. It opens through {@link Entrances} (a bender of its element who looks straight up and uses their first
 * slot's ability) and closes by itself after a while: a scheduled tick, so it closes after a restart too, and never on
 * someone still inside it. Indestructible like bedrock. Stepping on a closed one tells how it opens.
 */
public class EntranceSealBlock extends HorizontalDirectionalBlock {
	public static final IntegerProperty PART = IntegerProperty.create("part", 0, 8);
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN;

	private final Element element;

	public EntranceSealBlock(Element element, Properties properties) {
		super(properties);
		this.element = element;
		registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(PART, 4));
	}

	public Element element() {
		return element;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, OPEN, PART);
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return state.getValue(OPEN) ? RenderShape.INVISIBLE : RenderShape.MODEL;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return state.getValue(OPEN) ? Shapes.empty() : Shapes.block();
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return state.getValue(OPEN);
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
		return (neighbour.is(this) && !neighbour.getValue(OPEN)) || super.skipRendering(state, neighbour, direction);
	}

	/** The seal closes again (scheduled when it opened), unless someone is still in its block: then a moment later. */
	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (state.getValue(OPEN)) Entrances.closeTile(level, pos, state);
	}

	@Override
	public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
		if (!state.getValue(OPEN) && entity instanceof ServerPlayer p) Entrances.hint(p, element);
		super.stepOn(level, pos, state, entity);
	}
}
