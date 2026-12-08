package com.avatarbending.client.fx;

import java.util.Random;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * The Avatar trials' bursts (decision 135), for everyone around: the orb popping in or out (a puff of white motes), a
 * gate flaring in its element's colour, ripples spreading on the water trial's water and its splash, fire roaring up
 * from a square of the fire trial and the glimmer on its safe square, a ring of the air trial flown through, the gust
 * that puts a flyer back on the platform, and the four elements spiralling round a new Avatar.
 */
public final class TrialsClientFx {
	private static final Random RANDOM = new Random();

	private TrialsClientFx() {
	}

	public static void register() {
		FxPlayer.register("trials.orb", TrialsClientFx::orb);
		FxPlayer.register("trials.gate", TrialsClientFx::gate);
		FxPlayer.register("trials.ripple", TrialsClientFx::ripple);
		FxPlayer.register("trials.splash", TrialsClientFx::splash);
		FxPlayer.register("trials.flame", TrialsClientFx::flame);
		FxPlayer.register("trials.safe", TrialsClientFx::safe);
		FxPlayer.register("trials.ring", TrialsClientFx::ring);
		FxPlayer.register("trials.reset", TrialsClientFx::reset);
		FxPlayer.register("trials.avatar", TrialsClientFx::avatar);
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	/** The element a colour stands for: its own particle. */
	private static ParticleOptions elementMote(int color) {
		return switch (color) {
			case 0x5FB8FF, 0x9FD8FF -> ModParticles.SPRAY;
			case 0x7FD36A -> ModParticles.DUST;
			case 0xFF6A2A -> ModParticles.FLAME;
			default -> ModParticles.AIR_PUFF;
		};
	}

	private static void orb(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(10, (int) (36 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			Vec3 d = new Vec3(r1(1), r1(1), r1(1)).normalize().scale(0.05 + RANDOM.nextDouble() * 0.12 * fx.scale());
			AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x(), fx.y(), fx.z(), d.x, d.y, d.z);
		}
		for (int k = 0; k < n / 3; k++) {
			AirClientFx.spawn(level, ModParticles.AIR_PUFF, fx.x() + r1(0.4), fx.y() + r1(0.4), fx.z() + r1(0.4), r1(0.03), 0.02, r1(0.03));
		}
	}

	private static void gate(ClientLevel level, Payloads.Fx fx, float q) {
		ParticleOptions mote = elementMote(fx.color());
		int n = Math.max(12, (int) (40 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			double c = Math.cos(a), s = Math.sin(a);
			double sp = 0.08 * fx.scale();
			AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x() + c * 0.8, fx.y() + s * 1.4, fx.z() + r1(0.3), c * sp, s * sp, r1(0.02));
			if (k % 2 == 0) AirClientFx.spawn(level, mote, fx.x() + r1(1.2), fx.y() + r1(2), fx.z() + r1(1.2), r1(0.04), 0.04, r1(0.04));
		}
	}

	/** A ring spreading over the water: the bigger the scale, the wider and the more drops. */
	private static void ripple(ClientLevel level, Payloads.Fx fx, float q) {
		float s = fx.scale();
		int n = Math.max(8, (int) (14 * q * s));
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n + r1(0.1);
			double c = Math.cos(a), sn = Math.sin(a);
			double sp = 0.05 + 0.04 * s;
			AirClientFx.spawn(level, ModParticles.SPRAY, fx.x() + c * 0.3, fx.y(), fx.z() + sn * 0.3, c * sp, 0.005, sn * sp);
			if (s > 1.2 && k % 2 == 0) AirClientFx.spawn(level, ParticleTypes.SPLASH, fx.x() + c * 0.5, fx.y() + 0.05, fx.z() + sn * 0.5, c * 0.1, 0.1, sn * 0.1);
		}
	}

	private static void splash(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(16, (int) (60 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double sp = 0.1 + RANDOM.nextDouble() * 0.25;
			AirClientFx.spawn(level, ModParticles.WATER_DROP, fx.x() + r1(0.5), fx.y(), fx.z() + r1(0.5), Math.cos(a) * sp, 0.3 + RANDOM.nextDouble() * 0.4,
					Math.sin(a) * sp);
			if (k % 2 == 0) AirClientFx.spawn(level, ParticleTypes.SPLASH, fx.x() + r1(1.2), fx.y() + 0.1, fx.z() + r1(1.2), 0, 0.2, 0);
			if (k % 3 == 0) AirClientFx.spawn(level, ModParticles.SPRAY, fx.x() + r1(0.8), fx.y() + RANDOM.nextDouble() * 1.5, fx.z() + r1(0.8), r1(0.05), 0.05,
					r1(0.05));
		}
	}

	/** Fire roaring up from a square of the fire trial (scale: its width). */
	private static void flame(ClientLevel level, Payloads.Fx fx, float q) {
		double half = fx.scale() * 0.5;
		int n = Math.max(10, (int) (30 * q * fx.scale() / 3f));
		for (int k = 0; k < n; k++) {
			double x = fx.x() + r1(half), z = fx.z() + r1(half);
			AirClientFx.spawn(level, ModParticles.FLAME, x, fx.y(), z, r1(0.02), 0.18 + RANDOM.nextDouble() * 0.25, r1(0.02));
			if (k % 3 == 0) AirClientFx.spawn(level, ModParticles.EMBER, x, fx.y() + RANDOM.nextDouble(), z, r1(0.05), 0.2 + RANDOM.nextDouble() * 0.2, r1(0.05));
			if (k % 4 == 0) AirClientFx.spawn(level, ModParticles.SMOKE, x, fx.y() + 1.5 + RANDOM.nextDouble() * 1.5, z, r1(0.02), 0.06, r1(0.02));
		}
		for (int k = 0; k < n / 5; k++) AirClientFx.spawn(level, ParticleTypes.LAVA, fx.x() + r1(half), fx.y(), fx.z() + r1(half), 0, 0, 0);
	}

	private static void safe(ClientLevel level, Payloads.Fx fx, float q) {
		double half = fx.scale() * 0.5;
		int n = Math.max(6, (int) (18 * q));
		for (int k = 0; k < n; k++) {
			AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x() + r1(half), fx.y() + RANDOM.nextDouble() * 0.3, fx.z() + r1(half), 0, 0.03 + RANDOM.nextDouble() * 0.03,
					0);
		}
	}

	/** A ring flown through: sparkles flung out round its rim in its plane (dx, dy, dz: the way through; scale: its radius). */
	private static void ring(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 n = new Vec3(fx.dx(), fx.dy(), fx.dz());
		if (n.lengthSqr() < 1e-6) n = new Vec3(0, 0, 1);
		n = n.normalize();
		Vec3 u = Math.abs(n.y) > 0.9 ? new Vec3(1, 0, 0) : n.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 v = n.cross(u).normalize();
		int count = Math.max(16, (int) (48 * q));
		for (int k = 0; k < count; k++) {
			double a = k * Math.PI * 2 / count;
			Vec3 out = u.scale(Math.cos(a)).add(v.scale(Math.sin(a)));
			Vec3 at = out.scale(fx.scale());
			Vec3 vel = out.scale(0.12).add(n.scale(0.05));
			AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x() + at.x, fx.y() + at.y, fx.z() + at.z, vel.x, vel.y, vel.z);
			if (k % 3 == 0) AirClientFx.spawn(level, ModParticles.AIR_PUFF, fx.x() + at.x, fx.y() + at.y, fx.z() + at.z, vel.x, vel.y, vel.z);
		}
	}

	private static void reset(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(10, (int) (28 * q));
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			AirClientFx.spawn(level, ModParticles.AIR_PUFF, fx.x(), fx.y() + r1(0.8), fx.z(), Math.cos(a) * 0.2, r1(0.04), Math.sin(a) * 0.2);
			if (k % 2 == 0) AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x() + r1(0.5), fx.y() + r1(1), fx.z() + r1(0.5), r1(0.05), 0.05, r1(0.05));
		}
	}

	/** The four elements spiralling up round a new Avatar, and a flash of white. */
	private static void avatar(ClientLevel level, Payloads.Fx fx, float q) {
		ParticleOptions[] motes = {ModParticles.AIR_PUFF, ModParticles.SPRAY, ModParticles.DUST, ModParticles.FLAME};
		int n = Math.max(16, (int) (40 * q));
		for (int e = 0; e < 4; e++) {
			for (int k = 0; k < n; k++) {
				double t = k / (double) n;
				double a = e * Math.PI / 2 + t * Math.PI * 4;
				double r = 1.4 - t * 0.6;
				AirClientFx.spawn(level, motes[e], fx.x() + Math.cos(a) * r, fx.y() - 1 + t * 3, fx.z() + Math.sin(a) * r, -Math.sin(a) * 0.05, 0.06,
						Math.cos(a) * 0.05);
			}
		}
		for (int k = 0; k < n; k++) {
			Vec3 d = new Vec3(r1(1), r1(1), r1(1)).normalize().scale(0.2 + RANDOM.nextDouble() * 0.2);
			AirClientFx.spawn(level, ParticleTypes.END_ROD, fx.x(), fx.y() + 0.5, fx.z(), d.x, d.y, d.z);
		}
	}
}
