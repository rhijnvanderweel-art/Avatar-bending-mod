package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The water of the spirit oases. It looks like still water (translucent, animated, a little lower than a full block)
 * but it is a block, not a fluid: buckets cannot pick it up, it never flows or drains, and bending does not see it as a
 * water source (water sources are fluid blocks). It cannot be broken. Wading through it slows you a little and puts
 * out fire. Decision 121: it holds you up like water, so whoever falls into a deep pond can get out again: you float up
 * through it (sneak to sink), and pushing against the bank lifts you over it, as climbing out of water does.
 */
public class SpiritWaterBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 14, 16);

	public SpiritWaterBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return Shapes.empty();
	}

	/** No faces between two water blocks, like vanilla water. */
	@Override
	protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
		return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean intersects) {
		Vec3 v = entity.getDeltaMovement();
		double vy = v.y;
		// float: up through the water until the head is out (not while sneaking)
		double surface = pos.getY() + 0.875;
		if (!entity.isShiftKeyDown() && entity.getY() + entity.getBbHeight() * 0.45 < surface) vy = Math.max(vy, 0.09);
		// climb out over the bank, as out of water
		if (entity.horizontalCollision) vy = Math.max(vy, 0.3);
		entity.setDeltaMovement(v.x * 0.8, vy, v.z * 0.8);
		entity.resetFallDistance();
		if (!level.isClientSide() && entity.isOnFire()) entity.clearFire();
	}
}
