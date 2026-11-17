package com.avatarbending.world.entrance;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;

import com.avatarbending.bender.Element;
import com.avatarbending.registry.ModParticles;

/**
 * The motes of light that drift off an element entrance's glowing stones and crystals (decision 130), drawn where they
 * are (display ticks, so every player near sees their own): embers for fire, glowing droplets of light for water, green
 * sparks for earth, white glints for air. They drift slowly up the shaft, the way one falls down it.
 */
public final class EntranceMotes {
	private EntranceMotes() {
	}

	public static ParticleOptions particle(Element element) {
		return switch (element) {
			case FIRE -> ModParticles.EMBER;
			case WATER -> ParticleTypes.GLOW;
			case EARTH -> ParticleTypes.HAPPY_VILLAGER;
			default -> ParticleTypes.END_ROD;
		};
	}

	/** One mote off {@code face} of the block at {@code pos}, drifting outwards and up. */
	public static void drift(Level level, Element element, BlockPos pos, Direction face, RandomSource random) {
		double x = pos.getX() + 0.5 + face.getStepX() * 0.62 + (face.getStepX() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
		double y = pos.getY() + 0.5 + face.getStepY() * 0.62 + (face.getStepY() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
		double z = pos.getZ() + 0.5 + face.getStepZ() * 0.62 + (face.getStepZ() == 0 ? (random.nextDouble() - 0.5) * 0.8 : 0);
		double out = 0.012 + random.nextDouble() * 0.01;
		level.addParticle(particle(element), x, y, z, face.getStepX() * out, 0.012 + random.nextDouble() * 0.02, face.getStepZ() * out);
	}
}
