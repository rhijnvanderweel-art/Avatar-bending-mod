package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * Particle bursts of beam clashes (decision 115): the flash when two beams meet, sparks spitting from the clash point
 * while it lasts, the winner's beam tearing through, and the burst of a draw.
 */
public final class ClashFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private ClashFx() {
	}

	public static void register() {
		FxPlayer.register("clash.start", ClashFx::start);
		FxPlayer.register("clash.point", ClashFx::point);
		FxPlayer.register("clash.win", ClashFx::win);
		FxPlayer.register("clash.draw", ClashFx::draw);
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}

	private static Vec3 rnd(double r) {
		return new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize().scale(r * (0.4 + RANDOM.nextDouble() * 0.6));
	}

	private static void start(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < Math.max(20, (int) (70 * q)); k++) {
			Vec3 v = rnd(0.9);
			spawn(level, k % 3 == 0 ? ModParticles.SPARK_BLUE : ModParticles.SPARK, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
		}
		puff(level, new Vec3(fx.x(), fx.y(), fx.z()), 2.5, q);
	}

	/** A ball of smoke and flash thrown outwards (an explosion's look without the vanilla explosion). */
	private static void puff(ClientLevel level, Vec3 at, double r, float q) {
		for (int k = 0; k < Math.max(10, (int) (36 * q)); k++) {
			Vec3 v = rnd(r * 0.25);
			spawn(level, ModParticles.SMOKE, at.x, at.y, at.z, v.x, v.y, v.z);
			if (k % 3 == 0) spawn(level, ParticleTypes.END_ROD, at.x, at.y, at.z, v.x * 1.5, v.y * 1.5, v.z * 1.5);
		}
	}

	private static void point(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < Math.max(4, (int) (14 * q)); k++) {
			Vec3 v = rnd(0.6);
			spawn(level, k % 2 == 0 ? ModParticles.SPARK : ModParticles.AIR_PUFF, fx.x() + v.x, fx.y() + v.y, fx.z() + v.z, v.x, v.y, v.z);
		}
		if (RANDOM.nextFloat() < 0.25f * q) puff(level, new Vec3(fx.x(), fx.y(), fx.z()), 1.2, q * 0.4f);
	}

	/** The winner's beam blasts through: a line of bursts from its origin (pos) along dir for scale blocks. */
	private static void win(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		if (dir.lengthSqr() < 1e-4) return;
		dir = dir.normalize();
		for (double d = 0; d < fx.scale(); d += 0.8) {
			Vec3 p = from.add(dir.scale(d));
			Vec3 v = rnd(0.25);
			spawn(level, ModParticles.SPARK, p.x, p.y, p.z, v.x + dir.x * 0.5, v.y + dir.y * 0.5, v.z + dir.z * 0.5);
		}
		Vec3 end = from.add(dir.scale(fx.scale() - 8));
		puff(level, end, 4, q);
	}

	private static void draw(ClientLevel level, Payloads.Fx fx, float q) {
		start(level, fx, q);
		for (int k = 0; k < Math.max(12, (int) (40 * q)); k++) {
			Vec3 v = rnd(1.4);
			spawn(level, ModParticles.SMOKE, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
		}
	}
}
