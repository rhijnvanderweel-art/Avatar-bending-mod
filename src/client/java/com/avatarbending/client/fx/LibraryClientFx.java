package com.avatarbending.client.fx;

import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;
import com.avatarbending.net.Payloads;

/**
 * Wan Shi Tong's library (decision 128): his seal closing over an opening (a sheet of gold glyph light drawn across
 * the doorway, sparks and dust shaken from the frame) and opening again (the light breaking up and drifting away),
 * and the feathers he sheds when he takes off and lands.
 */
public final class LibraryClientFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private LibraryClientFx() {
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	public static void register() {
		FxPlayer.register("library.seal", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			Vec3 out = new Vec3(fx.dx(), 0, fx.dz());
			Vec3 across = new Vec3(-out.z, 0, out.x);
			Vfx.spawn(Vfx.Kind.FLARE, c, 8).size(2.6f, 1.4f).color(0xFFF2C0, 0xFFB040).alpha(0.9f).fade(0f, 0.3f);
			Vfx.spawn(Vfx.Kind.RING_LIGHT, c, 12).normal(out.x, 0, out.z).size(0.6f, 5f).color(0xFFE6A0, 0xD08A20).alpha(0.9f);
			for (int k = 0; k < Vfx.count(46); k++) {
				// a sheet of glyph light filling the 3 x 4 opening
				double a = rnd(1.5), e = rnd(2.0);
				Vec3 p = c.add(across.scale(a)).add(0, e, 0);
				Vfx.spawn(Vfx.Kind.GLOW, p, 10 + RANDOM.nextInt(12)).size(0.16f, 0.4f).color(0xFFE9A8, 0xE09A30).alpha(0.85f).fade(0.1f, 0.4f);
				if (RANDOM.nextInt(3) == 0) {
					Vfx.spawn(Vfx.Kind.SPARK, p, 8 + RANDOM.nextInt(6)).vel(out.scale(0.1 + RANDOM.nextDouble() * 0.15).add(rnd(0.05), rnd(0.05), rnd(0.05)))
							.drag(0.9f, 0.01f).size(0.04f, 0.4f).color(0xFFF6D0, 0xF0A040).stretch(1.4f);
				}
			}
			for (int k = 0; k < Vfx.count(10); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(across.scale(rnd(1.8))).add(0, 2.2 + rnd(0.4), 0), 24 + RANDOM.nextInt(12)).vel(rnd(0.02), -0.04, rnd(0.02))
						.size(0.3f, 2.2f).color(0xA89070, 0x786450).alpha(0.4f);
			}
		});
		FxPlayer.register("library.unseal", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			Vec3 out = new Vec3(fx.dx(), 0, fx.dz());
			Vec3 across = new Vec3(-out.z, 0, out.x);
			for (int k = 0; k < Vfx.count(36); k++) {
				Vec3 p = c.add(across.scale(rnd(1.5))).add(0, rnd(2.0), 0);
				Vfx.spawn(Vfx.Kind.GLOW, p, 18 + RANDOM.nextInt(16)).vel(rnd(0.02), 0.03 + RANDOM.nextDouble() * 0.03, rnd(0.02)).drag(0.96f, 0f)
						.size(0.14f, 0.2f).color(0xFFE9A8, 0xC07A20).alpha(0.8f).fade(0.05f, 0.8f);
			}
		});
		FxPlayer.register("owl.feathers", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			float s = Math.max(0.3f, fx.scale());
			for (int k = 0; k < Vfx.count((int) (18 * s)); k++) {
				Vec3 p = c.add(rnd(1.6 * s), rnd(1.2 * s), rnd(1.6 * s));
				Vfx.spawn(Vfx.Kind.WISP, p, 30 + RANDOM.nextInt(20)).vel(rnd(0.05), -0.02 - RANDOM.nextDouble() * 0.02, rnd(0.05)).drag(0.95f, 0.002f)
						.size(0.18f, 0.9f).color(0x5A4632, 0x2E2418).alpha(0.85f).fade(0f, 0.6f);
			}
			Vfx.spawn(Vfx.Kind.SMOKE, c, 20).size(1.2f * s, 3f).color(0x6A5A48, 0x3A3028).alpha(0.3f);
		});
	}
}
