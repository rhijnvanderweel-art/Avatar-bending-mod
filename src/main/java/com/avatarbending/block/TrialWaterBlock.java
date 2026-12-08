package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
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
 * The still water of the water trial (decision 135): a film of clear water two pixels deep over the glowing floor, so
 * the player wades in it up to the ankles. It is a block, not a fluid (no swimming, nothing flows, bending finds no
 * source in it); one walks through it, a little held back. Whether the player moves too fast for it is the trial's
 * business ({@link com.avatarbending.trials.WaterTrial}), which also sends the ripples. Indestructible.
 */
public class TrialWaterBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 2, 16);

	public TrialWaterBlock(Properties properties) {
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

	@Override
	protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
		return adjacent.is(this) || super.skipRendering(state, adjacent, direction);
	}

	@Override
	protected boolean propagatesSkylightDown(BlockState state) {
		return true;
	}

	/** Wading: a little drag, and no fire survives it. */
	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity, InsideBlockEffectApplier effects, boolean intersects) {
		Vec3 v = entity.getDeltaMovement();
		entity.setDeltaMovement(v.x * 0.9, v.y, v.z * 0.9);
		if (!level.isClientSide() && entity.isOnFire()) entity.clearFire();
	}

	/** Now and then a glint on the surface. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(24) != 0 || !level.getBlockState(pos.above()).isAir()) return;
		level.addParticle(ParticleTypes.GLOW, pos.getX() + random.nextDouble(), pos.getY() + 0.14, pos.getZ() + random.nextDouble(), 0, 0.004, 0);
	}
}
