package com.avatarbending.client.fx;

import java.util.Random;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;

import com.avatarbending.bender.Element;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModParticles;
import com.avatarbending.world.entrance.EntranceMotes;

/**
 * The element entrances' seals (decision 130), for everyone around. Opening: a ring of the element's light runs out
 * over the seal, a column of motes climbs to the glyph in the ceiling (dy: how high it is) and flares round it, the
 * seal's stone breaks into chips that tumble down the shaft, and a breath of the element rises out of the dark.
 * Refusing: a dull puff of dust over the seal. Closing: dust settling and a last glint.
 */
public final class EntranceClientFx {
	private static final Random RANDOM = new Random();

	private EntranceClientFx() {
	}

	public static void register() {
		FxPlayer.register("entrance.open", EntranceClientFx::open);
		FxPlayer.register("entrance.refuse", EntranceClientFx::refuse);
		FxPlayer.register("entrance.close", EntranceClientFx::close);
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	/** The element whose colour the server sent. */
	private static Element element(int color) {
		for (Element e : Element.CLASSIC) {
			if (e.color() == color) return e;
		}
		return Element.AIR;
	}

	/** A breath of the element rising out of the shaft: flame, frost, dust or wind. */
	private static ParticleOptions breath(Element e) {
		return switch (e) {
			case FIRE -> ModParticles.FLAME;
			case WATER -> ModParticles.STEAM;
			case EARTH -> ModParticles.DUST;
			default -> ModParticles.AIR_PUFF;
		};
	}

	/** x, y, z: just over the seal's middle; dy: the glyph's height above it. */
	private static void open(ClientLevel level, Payloads.Fx fx, float q) {
		Element e = element(fx.color());
		ParticleOptions mote = EntranceMotes.particle(e);
		int n = Math.max(12, (int) (48 * q));
		// a ring of light running out over the seal and the curb
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			double c = Math.cos(a), s = Math.sin(a);
			AirClientFx.spawn(level, mote, fx.x() + c * 1.2, fx.y() + 0.1, fx.z() + s * 1.2, c * 0.12, 0.02, s * 0.12);
		}
		// a column of motes climbing to the glyph, and a flare round it
		double h = Math.max(2, fx.dy());
		for (int k = 0; k < n; k++) {
			double t = RANDOM.nextDouble();
			AirClientFx.spawn(level, mote, fx.x() + r1(0.5), fx.y() + t * h, fx.z() + r1(0.5), r1(0.01), 0.06 + RANDOM.nextDouble() * 0.05, r1(0.01));
		}
		for (int k = 0; k < n / 2; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			AirClientFx.spawn(level, mote, fx.x() + Math.cos(a) * 0.6, fx.y() + h - 0.3, fx.z() + Math.sin(a) * 0.6,
					Math.cos(a) * 0.08, -0.01, Math.sin(a) * 0.08);
		}
		// the seal's stone breaking up and falling into the shaft
		ParticleOptions chips = new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.seal(e).defaultBlockState());
		for (int k = 0; k < n; k++) {
			AirClientFx.spawn(level, chips, fx.x() + r1(1.4), fx.y() - 0.2, fx.z() + r1(1.4), r1(0.05), -0.2 - RANDOM.nextDouble() * 0.3, r1(0.05));
		}
		// the shaft breathes out
		ParticleOptions breath = breath(e);
		for (int k = 0; k < n / 2; k++) {
			AirClientFx.spawn(level, breath, fx.x() + r1(1.2), fx.y() - 1.5 - RANDOM.nextDouble() * 2, fx.z() + r1(1.2), r1(0.02),
					0.12 + RANDOM.nextDouble() * 0.12, r1(0.02));
		}
	}

	private static void refuse(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < 14; k++) {
			AirClientFx.spawn(level, ModParticles.DUST, fx.x() + r1(1.2), fx.y() + 0.05, fx.z() + r1(1.2), r1(0.03), 0.02, r1(0.03));
		}
		AirClientFx.spawn(level, ParticleTypes.SMOKE, fx.x(), fx.y() + 0.2, fx.z(), 0, 0.02, 0);
	}

	private static void close(ClientLevel level, Payloads.Fx fx, float q) {
		Element e = element(fx.color());
		for (int k = 0; k < 16; k++) {
			AirClientFx.spawn(level, ModParticles.DUST, fx.x() + r1(1.4), fx.y() + 0.1, fx.z() + r1(1.4), r1(0.02), 0.01, r1(0.02));
		}
		for (int k = 0; k < 6; k++) {
			AirClientFx.spawn(level, EntranceMotes.particle(e), fx.x() + r1(1.2), fx.y() + 0.15, fx.z() + r1(1.2), 0, 0.03, 0);
		}
	}
}
