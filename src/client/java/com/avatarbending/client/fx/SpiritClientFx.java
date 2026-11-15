package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;
import com.avatarbending.net.Payloads;

/**
 * The wild spirits' bursts (decision 128), drawn with the mod's soft sprites: the lantern wisp's flare of light, the
 * hollow stag's blow, the ink serpent's spit flying and splashing, the mask watcher's blink and the life it draws in, the
 * stone crab's slam of crystals, and a spirit fading when it dies.
 */
public final class SpiritClientFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private SpiritClientFx() {
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	public static void register() {
		FxPlayer.register("spirit.wisp_flare", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			Vfx.spawn(Vfx.Kind.FLARE, c, 7).size(r * 0.9f, 1.6f).color(0xE8FBFF, 0x9FE0FF).alpha(1f).fade(0f, 0.2f);
			Vfx.spawn(Vfx.Kind.RING_LIGHT, c, 10).normal(0, 1, 0).size(0.4f, r * 2.4f).color(0xCFF6FF, 0x6FC8FF).alpha(0.9f);
			for (int k = 0; k < Vfx.count(22); k++) {
				Vec3 out = new Vec3(rnd(1), rnd(1), rnd(1)).normalize();
				Vfx.spawn(Vfx.Kind.SPARK, c, 8 + RANDOM.nextInt(6)).vel(out.scale(0.35 + RANDOM.nextDouble() * 0.25)).drag(0.88f, 0f).size(0.05f, 0.5f)
						.color(0xFFFFFF, 0x7FD8FF).stretch(1.6f);
			}
		});
		FxPlayer.register("spirit.stag_hit", (level, fx, q) -> {
			Vec3 c = at(fx);
			Vfx.spawn(Vfx.Kind.RING, c, 8).normal(fx.dx(), fx.dy(), fx.dz()).size(0.3f, 4f).color(0xD8D0C0, 0x908878).alpha(0.7f);
			for (int k = 0; k < Vfx.count(10); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(0.6), rnd(0.4), rnd(0.6)), 20 + RANDOM.nextInt(10)).vel(rnd(0.08), 0.03, rnd(0.08))
						.size(0.3f, 2.4f).color(0x8A8070, 0x5A5448).alpha(0.45f);
			}
		});
		FxPlayer.register("spirit.ink_spit", (level, fx, q) -> {
			// the ink flies the whole way in fx.scale() ticks
			Vec3 c = at(fx);
			int ticks = Math.max(2, (int) fx.scale());
			Vec3 v = new Vec3(fx.dx(), fx.dy(), fx.dz()).scale(1.0 / ticks);
			Vfx.spawn(Vfx.Kind.SMOKE, c, ticks).vel(v).drag(1f, 0f).size(0.28f, 1.1f).color(0x101018, 0x181828).alpha(0.95f).fade(0f, 0.95f);
			for (int k = 0; k < 4; k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c, ticks).vel(v.scale(0.92 - k * 0.04)).drag(1f, 0f).size(0.16f, 1f).color(0x14141c, 0x202030).alpha(0.7f)
						.fade(0f, 0.9f);
			}
		});
		FxPlayer.register("spirit.ink_splash", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(12); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c, 16 + RANDOM.nextInt(10)).vel(rnd(0.15), RANDOM.nextDouble() * 0.12, rnd(0.15)).drag(0.85f, -0.01f)
						.size(0.22f, 1.8f).color(0x0c0c14, 0x262636).alpha(0.85f);
			}
		});
		FxPlayer.register("spirit.watcher_blink", (level, fx, q) -> {
			Vec3 c = at(fx);
			Vfx.spawn(Vfx.Kind.RING, c, 8).normal(0, 1, 0).size(0.6f, 3f).color(0x2a1a30, 0x100810).alpha(0.8f);
			for (int k = 0; k < Vfx.count(14); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(0.5), rnd(1.0), rnd(0.5)), 18 + RANDOM.nextInt(8)).vel(rnd(0.05), 0.02, rnd(0.05)).size(0.35f, 1.8f)
						.color(0x1a1020, 0x302038).alpha(0.75f);
			}
		});
		FxPlayer.register("spirit.watcher_drain", (level, fx, q) -> {
			// life drawn out of the target towards the watcher: red threads along the line
			Vec3 c = at(fx), line = new Vec3(fx.dx(), fx.dy(), fx.dz());
			for (int k = 0; k < Vfx.count(16); k++) {
				double t = RANDOM.nextDouble();
				Vfx.spawn(Vfx.Kind.SPARK, c.add(line.scale(t)).add(rnd(0.15), rnd(0.15), rnd(0.15)), 8).vel(line.scale(0.09)).drag(1f, 0f)
						.size(0.05f, 0.6f).color(0xFF5A6A, 0x6A0A18).stretch(2f);
			}
			Vfx.spawn(Vfx.Kind.GLOW, c.add(line), 8).size(0.6f, 1.2f).color(0xFF4A5A, 0x6A0A18).alpha(0.7f);
		});
		FxPlayer.register("spirit.crab_slam", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			com.avatarbending.client.render.GroundCracks.add(level, c, r * 1.2f, 120, fx.seed());
			Vfx.spawn(Vfx.Kind.RING, c.add(0, 0.1, 0), 9).normal(0, 1, 0).size(0.4f, r * 2.6f).color(0xC8B8D8, 0x80708A).alpha(0.75f);
			for (int k = 0; k < Vfx.count(18); k++) {
				Vec3 out = new Vec3(rnd(1), 0.6 + RANDOM.nextDouble(), rnd(1)).normalize();
				Vfx.spawn(Vfx.Kind.SPARK, c, 10 + RANDOM.nextInt(8)).vel(out.scale(0.3 + RANDOM.nextDouble() * 0.2)).drag(0.9f, -0.03f).size(0.06f, 0.6f)
						.color(0xF0E0FF, 0xA080D0).stretch(1.2f);
			}
			var stone = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState());
			for (int k = 0; k < Vfx.count(20); k++) {
				level.addParticle(stone, c.x + rnd(r), c.y + 0.2, c.z + rnd(r), rnd(0.2), 0.25 + RANDOM.nextDouble() * 0.3, rnd(0.2));
			}
		});
		FxPlayer.register("spirit.fade", (level, fx, q) -> {
			Vec3 c = at(fx);
			Vfx.spawn(Vfx.Kind.GLOW, c, 14).size(0.8f + fx.scale() * 0.5f, 1.8f).color(0xDFF0FF, 0x5A7AA0).alpha(0.7f);
			for (int k = 0; k < Vfx.count(14); k++) {
				Vfx.spawn(Vfx.Kind.WISP, c.add(rnd(0.6), rnd(0.8), rnd(0.6)), 24 + RANDOM.nextInt(12)).vel(rnd(0.03), 0.05 + RANDOM.nextDouble() * 0.04, rnd(0.03))
						.size(0.25f, 2f).color(0xE8F4FF, 0x8FB0D8).alpha(0.7f);
			}
		});
	}
}
