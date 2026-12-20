package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.registry.ModBlocks;
import com.avatarbending.world.oasis.OasisSeals;

/**
 * The moon seal (decision 118): a wall of carved ice closing the doorway of the shrine in the Northern Water Tribe's
 * palace hall, behind which the tunnel winds down to the spirit oasis. {@code facing} points out of the shrine, into
 * the hall. Closed it is solid and shows the moon carved in it; open it is gone (no shape, nothing drawn). The block
 * with {@code key} (the middle of the bottom row) keeps the seal's state ({@link OasisSealBlockEntity}); the other parts
 * hold an idle one (decision 138: world generation gives every block of an entity block a block entity, and warned for
 * each part that made none). From outside a right click reads the riddle; from inside it opens the seal, so nobody is ever shut in. Indestructible.
 */
public class OasisSealBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
	public static final BooleanProperty KEY = BooleanProperty.create("key");

	public OasisSealBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(OPEN, false).setValue(KEY, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, OPEN, KEY);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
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
		return true;
	}

	@Override
	protected boolean skipRendering(BlockState state, BlockState neighbour, Direction direction) {
		return (neighbour.is(this) && !neighbour.getValue(OPEN)) || super.skipRendering(state, neighbour, direction);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new OasisSealBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModBlocks.OASIS_SEAL_ENTITY || !state.getValue(KEY)) return null; // only the key counts
		return (l, p, s, be) -> OasisSealBlockEntity.serverTick(l, p, s, (OasisSealBlockEntity) be);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		if (state.getValue(OPEN)) return InteractionResult.PASS;
		if (inside(pos, state, player.position())) OasisSeals.openFromInside(server, pos);
		else OasisSeals.riddle(p);
		return InteractionResult.SUCCESS;
	}

	/** True when {@code at} is behind the seal, on the tunnel's side. */
	public static boolean inside(BlockPos pos, BlockState seal, Vec3 at) {
		Direction out = seal.getValue(FACING);
		Vec3 rel = at.subtract(Vec3.atCenterOf(pos));
		return rel.x * out.getStepX() + rel.z * out.getStepZ() < 0;
	}
}
