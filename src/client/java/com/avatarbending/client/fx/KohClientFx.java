package com.avatarbending.client.fx;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;
import com.avatarbending.net.Payloads;

/**
 * Koh's effects (decision 128): the dark flash when he changes faces, the smoke he leaves and comes out of when he
 * blinks somewhere else, the shock of his strikes, stone bursting up under his bender face's marks, and the darkness he
 * sinks into when he is beaten.
 */
public final class KohClientFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private KohClientFx() {
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	public static void register() {
		FxPlayer.register("koh.face_change", (level, fx, q) -> {
			Vec3 c = at(fx);
			Vfx.spawn(Vfx.Kind.SMOKE, c, 14).size(1.4f, 2.6f).color(0x0A0608, 0x1E1418).alpha(0.9f);
			Vfx.spawn(Vfx.Kind.RING, c, 10).normal(0, 1, 0).size(0.4f, 4f).color(0x2A1820, 0x100810).alpha(0.8f);
			for (int k = 0; k < Vfx.count(18); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(0.8), rnd(0.6), rnd(0.8)), 16 + RANDOM.nextInt(10)).vel(rnd(0.08), 0.03, rnd(0.08))
						.size(0.35f, 2.0f).color(0x140C10, 0x2A2026).alpha(0.75f);
			}
		});
		FxPlayer.register("koh.blink", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(26); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(1.4), rnd(1.0), rnd(1.4)), 18 + RANDOM.nextInt(14)).vel(rnd(0.06), 0.02, rnd(0.06)).drag(0.92f, 0f)
						.size(0.5f, 2.4f).color(0x0A0608, 0x241A20).alpha(0.85f);
			}
		});
		FxPlayer.register("koh.strike", (level, fx, q) -> {
			Vec3 c = at(fx);
			float s = Math.max(0.6f, fx.scale());
			Vfx.spawn(Vfx.Kind.RING, c, 8).normal(fx.dx(), fx.dy(), fx.dz()).size(0.3f, 3.5f * s).color(0xD8D0D8, 0x806878).alpha(0.7f);
			for (int k = 0; k < Vfx.count((int) (12 * s)); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(0.6), rnd(0.4), rnd(0.6)), 16 + RANDOM.nextInt(10)).vel(rnd(0.1), 0.04, rnd(0.1)).size(0.3f, 2f)
						.color(0x3A3036, 0x201A1E).alpha(0.5f);
			}
		});
		FxPlayer.register("koh.earth_burst", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			Vfx.spawn(Vfx.Kind.RING, c.add(0, 0.1, 0), 10).normal(0, 1, 0).size(0.4f, r * 2.2f).color(0xB09878, 0x6A5840).alpha(0.8f);
			for (int k = 0; k < Vfx.count(24); k++) {
				Vec3 p = c.add(rnd(r), 0.2, rnd(r));
				Vfx.spawn(Vfx.Kind.SMOKE, p, 20 + RANDOM.nextInt(12)).vel(rnd(0.05), 0.12 + RANDOM.nextDouble() * 0.1, rnd(0.05)).drag(0.9f, 0.01f)
						.size(0.4f, 2.4f).color(0x8A7458, 0x5A4A38).alpha(0.6f);
			}
			level.addParticle(net.minecraft.core.particles.ParticleTypes.EXPLOSION, c.x, c.y + 0.5, c.z, 0, 0, 0);
		});
		// decision 129: up on the ceiling over someone, dust and grit falling where he will land
		FxPlayer.register("koh.drop_dust", (level, fx, q) -> {
			Vec3 c = at(fx);
			Vec3 to = new Vec3(fx.dx(), fx.dy(), fx.dz());
			for (int i = 0; i < 6; i++) {
				Vec3 p = c.add(rnd(1.2), -0.2, rnd(1.2));
				Vfx.spawn(Vfx.Kind.SMOKE, p, 24 + RANDOM.nextInt(12)).vel(to.x * 0.02 + rnd(0.02), -0.12 - RANDOM.nextDouble() * 0.08, to.z * 0.02 + rnd(0.02))
						.drag(0.97f, -0.01f).size(0.25f, 2.4f).color(0x4A3E3A, 0x2A2224).alpha(0.55f).fade(0.1f, 0.5f);
			}
			for (int i = 0; i < 3; i++) {
				Vfx.spawn(Vfx.Kind.SPARK, c.add(rnd(1.0), -0.2, rnd(1.0)), 16 + RANDOM.nextInt(8)).vel(rnd(0.01), -0.3, rnd(0.01)).drag(0.99f, -0.02f)
						.size(0.05f, 1f).color(0x6A5A50, 0x3A3030).stretch(0.8f);
			}
		});
		// decision 129: he lands: a ring of dust and stone thrown up round him
		FxPlayer.register("koh.drop_land", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			Vfx.spawn(Vfx.Kind.RING, c.add(0, 0.15, 0), 12).normal(0, 1, 0).size(0.5f, r * 2.4f).color(0x6A5A50, 0x2A2020).alpha(0.85f);
			for (int i = 0; i < 26; i++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * r;
				Vec3 p = c.add(Math.cos(a) * d, 0.2, Math.sin(a) * d);
				Vfx.spawn(Vfx.Kind.SMOKE, p, 26 + RANDOM.nextInt(18)).vel(Math.cos(a) * 0.12, 0.05 + RANDOM.nextDouble() * 0.08, Math.sin(a) * 0.12)
						.drag(0.9f, 0.004f).size(0.6f, 3.2f).color(0x3E3434, 0x1E1818).alpha(0.75f).fade(0.05f, 0.4f);
			}
		});
		FxPlayer.register("koh.defeat", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(60); k++) {
				Vec3 p = c.add(rnd(5), rnd(1.5), rnd(5));
				Vfx.spawn(Vfx.Kind.SMOKE, p, 40 + RANDOM.nextInt(30)).vel(rnd(0.03), 0.04, rnd(0.03)).drag(0.96f, -0.002f).size(1.0f, 3.5f)
						.color(0x060406, 0x1A1218).alpha(0.9f);
			}
		});
	}
}
