package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.registry.ModBlocks;

/**
 * The hinge of one leaf of the sanctuary's great doors (decision 115). The doorway is 8 blocks wide and 12 high: two
 * leaves of 4, each drawn as a Blender mesh by its hinge block's renderer, the rest of the opening filled with
 * invisible {@link DoorBarrierBlock}s. {@code facing} points out of the sanctuary; {@code side} says which leaf it is
 * for a visitor facing the doors. From outside only an airbending player opens them, through a cutscene (decision
 * 118, {@link com.avatarbending.world.sanctuary.DoorCutscene}); from inside a right click opens them. Indestructible.
 */
public class SanctuaryDoorBlock extends HorizontalDirectionalBlock implements EntityBlock {
	public enum Side implements StringRepresentable {
		LEFT, RIGHT;

		@Override
		public String getSerializedName() {
			return this == LEFT ? "left" : "right";
		}
	}

	public static final EnumProperty<Side> SIDE = EnumProperty.create("side", Side.class);
	public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
	public static final int WIDTH = 8, HEIGHT = 12;

	public SanctuaryDoorBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(SIDE, Side.LEFT).setValue(OPEN, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FACING, SIDE, OPEN);
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
	}

	@Override
	protected RenderShape getRenderShape(BlockState state) {
		return RenderShape.INVISIBLE;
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
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SanctuaryDoorBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModBlocks.SANCTUARY_DOOR_ENTITY) return null;
		return (l, p, s, be) -> SanctuaryDoorBlockEntity.serverTick(l, p, s, (SanctuaryDoorBlockEntity) be);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		return tryOpen(level, pos, state, player);
	}

	// ------------------------------------------------------------------ the doorway

	/** The visitor's right, looking at the doors from outside. */
	static Direction right(BlockState door) {
		return door.getValue(FACING).getOpposite().getClockWise();
	}

	/** The left leaf's hinge (the doorway's corner on the visitor's left). */
	static BlockPos leftHinge(BlockPos pos, BlockState door) {
		return door.getValue(SIDE) == Side.LEFT ? pos : pos.relative(right(door), -(WIDTH - 1));
	}

	/** The whole opening, as one box. */
	static AABB doorwayBox(BlockPos pos, BlockState door) {
		BlockPos a = leftHinge(pos, door);
		BlockPos b = a.relative(right(door), WIDTH - 1).above(HEIGHT - 1);
		return AABB.encapsulatingFullBlocks(a, b);
	}

	/** The whole opening, as one box (for the door cutscene, decision 118). */
	public static AABB doorway(BlockPos pos, BlockState door) {
		return doorwayBox(pos, door);
	}

	/** The middle of the doorway's floor, on the line of the hinges. */
	public static Vec3 doorwayFloorCentre(BlockPos pos, BlockState door) {
		Direction right = right(door);
		return Vec3.atBottomCenterOf(leftHinge(pos, door)).add(right.getStepX() * (WIDTH - 1) / 2.0, 0, right.getStepZ() * (WIDTH - 1) / 2.0);
	}

	/** Opens both leaves and the barriers (the door cutscene's last step). */
	public static void openDoorway(ServerLevel level, BlockPos pos, BlockState door) {
		setDoorway(level, pos, door, true);
	}

	/** True when {@code at} is on the sanctuary's side of the doors. */
	public static boolean isInside(BlockPos pos, BlockState door, Vec3 at) {
		return inside(pos, door, at);
	}

	static boolean doorwayOccupied(ServerLevel level, BlockPos pos, BlockState door) {
		return !level.getEntitiesOfClass(LivingEntity.class, doorwayBox(pos, door).deflate(0.05)).isEmpty();
	}

	/** Opens or shuts both leaves and every barrier block of the doorway. */
	static void setDoorway(ServerLevel level, BlockPos pos, BlockState door, boolean open) {
		BlockPos a = leftHinge(pos, door);
		Direction right = right(door);
		for (int i = 0; i < WIDTH; i++) {
			for (int h = 0; h < HEIGHT; h++) {
				BlockPos p = a.relative(right, i).above(h);
				BlockState s = level.getBlockState(p);
				if ((s.is(ModBlocks.DOOR_BARRIER) || s.is(ModBlocks.SANCTUARY_DOOR)) && s.getValue(OPEN) != open) {
					level.setBlock(p, s.setValue(OPEN, open), Block.UPDATE_CLIENTS);
				}
				if (h == 0 && level.getBlockEntity(p) instanceof SanctuaryDoorBlockEntity leaf) leaf.set(open);
			}
		}
	}

	/** True when {@code at} is on the sanctuary's side of the doors. */
	static boolean inside(BlockPos pos, BlockState door, Vec3 at) {
		Direction out = door.getValue(FACING);
		Vec3 rel = at.subtract(Vec3.atCenterOf(pos));
		return rel.x * out.getStepX() + rel.z * out.getStepZ() < 0;
	}

	/** A right click on the doors: from inside they open; from outside only wind moves them. */
	static InteractionResult tryOpen(Level level, BlockPos pos, BlockState door, Player player) {
		if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
		if (door.getValue(OPEN)) return InteractionResult.PASS;
		if (inside(pos, door, player.position())) setDoorway(server, pos, door, true);
		else p.sendOverlayMessage(Component.translatable("message.avatarbending.sanctuary_door.locked"));
		return InteractionResult.SUCCESS;
	}
}
