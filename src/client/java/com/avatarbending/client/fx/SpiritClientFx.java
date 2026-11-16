package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * Spirit World and meditation effects: soft motes drifting up around a meditating bender (orange embers in the Fire
 * Temple, moon-blue sparks at the oasis), the shimmer of the veil when someone crosses it, the light the firebending
 * scroll appears in, the moon blessing, the red threads of the bloodbending trade and the column of the element's own
 * motes that rises around an avatar who learns an element's full potential (decision 115).
 */
public final class SpiritClientFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private SpiritClientFx() {
	}

	public static void register() {
		FxPlayer.register("spirit.meditate", SpiritClientFx::meditate);
		FxPlayer.register("spirit.veil", SpiritClientFx::veil);
		FxPlayer.register("spirit.scroll", SpiritClientFx::scroll);
		FxPlayer.register("spirit.moon", SpiritClientFx::moon);
		FxPlayer.register("spirit.trade", SpiritClientFx::trade);
		FxPlayer.register("spirit.full_potential", SpiritClientFx::fullPotential);
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}

	/** A few motes rising around the bender; more as the meditation goes on (scale = progress). */
	private static void meditate(ClientLevel level, Payloads.Fx fx, float q) {
		boolean fire = (fx.color() & 0xFF0000) > 0xC00000 && (fx.color() & 0xFF) < 0x80;
		int n = Math.max(1, (int) ((2 + fx.scale() * 6) * q));
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = 0.6 + RANDOM.nextDouble() * 0.5;
			spawn(level, fire ? ModParticles.EMBER : ModParticles.SPARK_BLUE, fx.x() + Math.cos(a) * r, fx.y() - 0.4 + RANDOM.nextDouble() * 0.4,
					fx.z() + Math.sin(a) * r, -Math.cos(a) * 0.01, 0.03 + RANDOM.nextDouble() * 0.03, -Math.sin(a) * 0.01);
		}
	}

	/** Crossing the veil: a column of pale light and motes swirling up. */
	private static void veil(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(10, (int) (46 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			double a = k * 0.5 + RANDOM.nextDouble() * 0.3;
			double r = 0.4 + RANDOM.nextDouble() * 0.6;
			double y = fx.y() - 1 + RANDOM.nextDouble() * 2.4;
			spawn(level, ModParticles.SPARK_BLUE, fx.x() + Math.cos(a) * r, y, fx.z() + Math.sin(a) * r,
					-Math.sin(a) * 0.06, 0.05 + RANDOM.nextDouble() * 0.05, Math.cos(a) * 0.06);
		}
		for (int k = 0; k < Math.max(4, (int) (14 * q)); k++) {
			spawn(level, ParticleTypes.END_ROD, fx.x() + rnd(0.5), fx.y() - 0.8 + RANDOM.nextDouble() * 2, fx.z() + rnd(0.5), 0, 0.04, 0);
		}
	}

	/** The firebending scroll appears: a ring of flame closing in and a puff of sparks. */
	private static void scroll(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(10, (int) (36 * q));
		for (int k = 0; k < n; k++) {
			double a = k / (double) n * Math.PI * 2;
			spawn(level, ModParticles.FLAME, fx.x() + Math.cos(a) * 0.9, fx.y(), fx.z() + Math.sin(a) * 0.9, -Math.cos(a) * 0.07, 0.02,
					-Math.sin(a) * 0.07);
		}
		for (int k = 0; k < Math.max(6, (int) (20 * q)); k++) {
			spawn(level, ModParticles.SPARK, fx.x() + rnd(0.2), fx.y() + rnd(0.2), fx.z() + rnd(0.2), rnd(0.12), 0.1 + RANDOM.nextDouble() * 0.1,
					rnd(0.12));
		}
	}

	/** The moon blessing: pale light falling down around the avatar like moonbeams. */
	private static void moon(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < Math.max(12, (int) (40 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = RANDOM.nextDouble() * 1.4;
			spawn(level, ModParticles.SPARK_BLUE, fx.x() + Math.cos(a) * r, fx.y() + 1.5 + RANDOM.nextDouble() * 1.5, fx.z() + Math.sin(a) * r,
					0, -0.08 - RANDOM.nextDouble() * 0.05, 0);
		}
		for (int k = 0; k < Math.max(4, (int) (12 * q)); k++) {
			spawn(level, ParticleTypes.END_ROD, fx.x() + rnd(0.8), fx.y() + rnd(0.6), fx.z() + rnd(0.8), 0, 0.02, 0);
		}
	}

	/** The trade: red threads flowing from the spirits to the avatar (dir points at the avatar). */
	private static void trade(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z()).subtract(dir.scale(0.5));
		int n = Math.max(12, (int) (50 * q));
		for (int k = 0; k < n; k++) {
			double t = RANDOM.nextDouble();
			Vec3 p = from.add(dir.scale(t)).add(rnd(0.3), Math.sin(t * Math.PI) * 0.6 + rnd(0.15), rnd(0.3));
			spawn(level, ModParticles.BLOOD_MOTE, p.x, p.y, p.z, dir.x * 0.04, 0.01, dir.z * 0.04);
		}
		for (int k = 0; k < Math.max(6, (int) (18 * q)); k++) {
			spawn(level, ModParticles.SPARK_BLUE, fx.x() + rnd(1), fx.y() + rnd(0.6), fx.z() + rnd(1), 0, 0.05, 0);
		}
	}

	/** Full potential learned: a spiral of the element's motes climbing around the avatar and a ring at their feet (scale: element 0-3). */
	private static void fullPotential(ClientLevel level, Payloads.Fx fx, float q) {
		ParticleOptions[] motes = {ModParticles.AIR_PUFF, ModParticles.SPRAY, ModParticles.FLAME, ModParticles.DUST};
		ParticleOptions mote = motes[Math.clamp((int) fx.scale(), 0, 3)];
		int n = Math.max(24, (int) (90 * q));
		for (int k = 0; k < n; k++) {
			double t = k / (double) n;
			double a = t * Math.PI * 8;
			double r = 1.3 - t * 0.7;
			spawn(level, mote, fx.x() + Math.cos(a) * r, fx.y() + t * 3.2, fx.z() + Math.sin(a) * r, -Math.sin(a) * 0.05, 0.06, Math.cos(a) * 0.05);
		}
		for (int k = 0; k < Math.max(16, (int) (40 * q)); k++) {
			double a = k / 40.0 * Math.PI * 2;
			spawn(level, ModParticles.SPARK_BLUE, fx.x() + Math.cos(a) * 1.6, fx.y() + 0.1, fx.z() + Math.sin(a) * 1.6, Math.cos(a) * 0.08, 0.01,
					Math.sin(a) * 0.08);
		}
		for (int k = 0; k < Math.max(6, (int) (16 * q)); k++) {
			spawn(level, ParticleTypes.END_ROD, fx.x() + rnd(0.4), fx.y() + 0.5 + RANDOM.nextDouble() * 2.5, fx.z() + rnd(0.4), 0, 0.05, 0);
		}
	}
}
