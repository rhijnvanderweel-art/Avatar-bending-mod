package com.avatarbending.block;

import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModParticles;
import com.avatarbending.sound.ModSounds;
import com.avatarbending.world.TimeConditions;

/**
 * The sun lens: golden glass in the Fire Temple's ceiling, at the bottom of the hidden shaft above the meditation mat
 * (decision 105). Sky light passes through it like glass; around noon, while it sees the sky, its block entity
 * renderer draws a beam of sunlight straight down onto the mat, with motes drifting in it. Indestructible like the mat.
 */
public class SunLensBlock extends TransparentBlock implements EntityBlock {

	public SunLensBlock(Properties properties) {
		super(properties);
	}


	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new SunLensBlockEntity(pos, state);
	}

	/**
	 * How strong the beam is now, 0 to 1: full at noon, fading in and out over {@code world.sunBeamFadeTicks} around
	 * the noon window, weaker in rain, none without open sky above the lens.
	 */
	public static float beamStrength(Level level, BlockPos pos, float partialTick) {
		var c = BendingConfig.get();
		long t = TimeConditions.timeOfDay(level);
		float off = Math.abs(t + partialTick - c.l("world.noonCenterTime"));
		float window = c.l("world.noonWindow");
		float fade = Math.max(1f, c.l("world.sunBeamFadeTicks"));
		float s = off <= window ? 1f : 1f - (off - window) / fade;
		if (s <= 0f) return 0f;
		s = s * s * (3f - 2f * s);
		s *= 1f - 0.75f * level.getRainLevel(partialTick);
		int sky = level.getBrightness(LightLayer.SKY, pos);
		if (sky < 15) s *= sky / 15f * 0.3f;
		return Mth.clamp(s, 0f, 1f);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		float s = beamStrength(level, pos, 0f);
		if (s <= 0.05f) return;
		// motes drifting down the beam
		if (random.nextFloat() < s * 0.8f) {
			double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
			double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
			double y = pos.getY() - random.nextDouble() * 4.0;
			level.addParticle(ModParticles.DUST, x, y, z, (random.nextDouble() - 0.5) * 0.01, -0.01, (random.nextDouble() - 0.5) * 0.01);
		}
		var shimmer = ModSounds.get("block.sun_lens.shimmer");
		if (shimmer != null && random.nextInt(120) == 0) {
			level.playLocalSound(pos.below(2), shimmer.value(), SoundSource.BLOCKS, 0.4f * s, 0.9f + random.nextFloat() * 0.2f, false);
		}
	}
}
