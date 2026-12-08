package com.avatarbending.block;

import java.util.Locale;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A floor tile of the fire trial's grid (decision 135): dark stone with a faint ember seam ({@code idle}), flickering
 * red when the fire is about to rise from it ({@code warn}; its texture is animated), and burning white-hot while the
 * flames stand over it ({@code burn}). The fire trial ({@link com.avatarbending.trials.FireTrial}) sets every tile of a
 * square together; the flames themselves are drawn by everyone's client from the trial's effects and from this block's
 * own display ticks. Indestructible.
 */
public class TrialTileBlock extends Block {
	public enum Phase implements StringRepresentable {
		IDLE, WARN, BURN;

		@Override
		public String getSerializedName() {
			return name().toLowerCase(Locale.ROOT);
		}
	}

	public static final EnumProperty<Phase> PHASE = EnumProperty.create("phase", Phase.class);

	public TrialTileBlock(Properties properties) {
		super(properties);
		registerDefaultState(this.stateDefinition.any().setValue(PHASE, Phase.IDLE));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(PHASE);
	}

	/** Warned tiles spit sparks and smoke; burning ones send up a sheet of flame. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		Phase phase = state.getValue(PHASE);
		if (phase == Phase.IDLE || !level.getBlockState(pos.above()).isAir()) return;
		double x = pos.getX() + random.nextDouble(), z = pos.getZ() + random.nextDouble(), y = pos.getY() + 1.02;
		if (phase == Phase.WARN) {
			if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.SMALL_FLAME, x, y, z, 0, 0.02, 0);
			if (random.nextInt(5) == 0) level.addParticle(ParticleTypes.SMOKE, x, y, z, 0, 0.03, 0);
			return;
		}
		for (int k = 0; k < 4; k++) {
			level.addParticle(ParticleTypes.FLAME, pos.getX() + random.nextDouble(), y, pos.getZ() + random.nextDouble(),
					(random.nextDouble() - 0.5) * 0.02, 0.12 + random.nextDouble() * 0.18, (random.nextDouble() - 0.5) * 0.02);
		}
		if (random.nextInt(3) == 0) level.addParticle(ParticleTypes.LAVA, x, y, z, 0, 0, 0);
		if (random.nextInt(2) == 0) level.addParticle(ParticleTypes.LARGE_SMOKE, x, y + 1.5, z, 0, 0.05, 0);
	}
}
