package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;
import com.avatarbending.net.Payloads;

/**
 * Bursts of beam clashes (decisions 115, 128): the flash when two beams meet, the light pulsing at the clash point while
 * it lasts (the sprays thrown off it every tick are ClashRenderer's), the winner's beam tearing through, and the burst
 * of a draw. Soft sprites ({@link Vfx}): flares, rings of light, showers of sparks and smoke.
 */
public final class ClashFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int HOT = 0xFFF4DC, SPARK = 0xFFE2A8, SPARK_OLD = 0xFF7A30;

	private ClashFx() {
	}

	public static void register() {
		FxPlayer.register("clash.start", ClashFx::start);
		FxPlayer.register("clash.point", ClashFx::point);
		FxPlayer.register("clash.win", ClashFx::win);
		FxPlayer.register("clash.draw", ClashFx::draw);
	}

	private static Vec3 rnd(double r) {
		return new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize().scale(r * (0.4 + RANDOM.nextDouble() * 0.6));
	}

	/** A shower of {@code n} sparks from {@code at} at up to {@code speed} blocks a tick. */
	private static void sparks(Vec3 at, int n, double speed) {
		for (int k = 0; k < n; k++) {
			Vfx.spawn(Vfx.Kind.SPARK, at, 10 + RANDOM.nextInt(12)).vel(rnd(speed)).size(0.045f, 0.6f).stretch(2.2f).drag(0.92f, -0.015f)
					.color(SPARK, SPARK_OLD).fade(0f, 0.4f);
		}
	}

	/** A ball of smoke thrown out (an explosion's look without the vanilla explosion). */
	private static void puff(Vec3 at, double r, int n) {
		for (int k = 0; k < n; k++) {
			Vfx.spawn(Vfx.Kind.SMOKE, at.add(rnd(r * 0.4)), 40 + RANDOM.nextInt(20)).vel(rnd(r * 0.08).add(0, 0.03, 0)).size((float) r * 0.35f, 2.6f)
					.drag(0.9f, 0.004f).color(0x3A3836, 0x6A6662).alpha(0.45f).fade(0.15f, 0.35f).spin(RANDOM.nextFloat() * 6.283f, 0.03f);
		}
	}

	/** The beams meet: a blinding flash, rings of light bursting out, a shower of sparks, smoke. */
	private static void start(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
		Vfx.spawn(Vfx.Kind.FLARE, at, 9).size(4.5f, 1.4f).color(HOT, HOT).alpha(1f).fade(0f, 0.2f);
		Vfx.spawn(Vfx.Kind.GLOW, at, 12).size(5f, 1.3f).color(HOT, SPARK_OLD).alpha(0.8f).fade(0f, 0.25f);
		Vfx.spawn(Vfx.Kind.RING_LIGHT, at, 12).normal(0, 1, 0).size(1f, 9f).color(SPARK, SPARK).alpha(0.9f).fade(0f, 0.3f);
		Vfx.spawn(Vfx.Kind.RING_LIGHT, at, 14).normal(rnd(1)).size(0.8f, 7f).color(HOT, HOT).alpha(0.6f).fade(0f, 0.3f);
		sparks(at, Vfx.count(40), 0.9);
		puff(at, 2.5, Vfx.count(8));
	}

	/** While it lasts, every few ticks: the point pulses and spits a few sparks. */
	private static void point(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
		Vfx.spawn(Vfx.Kind.GLOW, at, 6).size(Math.max(1f, fx.scale()) * 1.4f, 1.3f).color(HOT, HOT).alpha(0.4f).fade(0f, 0.3f);
		sparks(at, Vfx.count(5), 0.6);
	}

	/** The winner's beam blasts through: bursts of light and sparks along its path (pos along dir for scale blocks). */
	private static void win(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		if (dir.lengthSqr() < 1e-4) return;
		dir = dir.normalize();
		int i = 0;
		for (double d = 0; d < fx.scale(); d += 1.2, i++) {
			Vec3 p = from.add(dir.scale(d));
			Vfx.spawn(Vfx.Kind.SPARK, p, 8 + RANDOM.nextInt(6)).vel(dir.scale(0.9).add(rnd(0.25))).size(0.05f, 0.6f).stretch(2.6f).drag(0.9f, 0f)
					.color(SPARK, SPARK_OLD).fade(0f, 0.4f);
			if (i % 3 == 0) Vfx.spawn(Vfx.Kind.GLOW, p, 8).size(1.6f, 1.4f).color(HOT, SPARK_OLD).alpha(0.45f).fade(0f, 0.3f);
		}
		Vec3 end = from.add(dir.scale(Math.max(0, fx.scale() - 8)));
		Vfx.spawn(Vfx.Kind.FLARE, end, 8).size(3.5f, 1.5f).color(HOT, HOT).alpha(1f).fade(0f, 0.2f);
		sparks(end, Vfx.count(24), 0.8);
		puff(end, 4, Vfx.count(10));
	}

	/** A draw: both blasts burst where they met, twice the flash and smoke. */
	private static void draw(ClientLevel level, Payloads.Fx fx, float q) {
		start(level, fx, q);
		Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
		Vfx.spawn(Vfx.Kind.RING_LIGHT, at, 18).normal(rnd(1)).size(1.2f, 10f).color(SPARK, SPARK_OLD).alpha(0.8f).fade(0.1f, 0.4f);
		puff(at, 4, Vfx.count(12));
	}
}
