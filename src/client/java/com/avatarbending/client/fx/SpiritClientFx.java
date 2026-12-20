package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;
import com.avatarbending.net.Payloads;
import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * The wild spirits' bursts (decision 128), drawn with the mod's soft sprites: the lantern wisp's flare of light, the
 * hollow stag's blow, the ink serpent's spit flying and splashing, the mask watcher's blink and the life it draws in, the
 * stone crab's slam of crystals, and a spirit fading when it dies. Decision 129: the bog lurker's splashes, the root
 * warden waking, slamming, its cracks running ahead of the roots and the roots bursting, and the petal swarm's moths,
 * stings and splits.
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

	/**
	 * The petal swarms' moths (decision 129): each tick a few glowing petal-moths are born on orbits round every swarm
	 * in sight, flying along them for a moment; together they make the swirling cloud. Tighter and faster while it is
	 * settled on someone (its attack), smaller after each split.
	 */
	public static void tickSwarms(net.minecraft.client.Minecraft mc) {
		if (mc.level == null || mc.player == null || mc.isPaused()) return;
		long time = mc.level.getGameTime();
		for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof com.avatarbending.npc.Spirit sp) || sp.kind() != com.avatarbending.npc.Spirit.Kind.SWARM || !sp.isAlive()) continue;
			if (e.distanceToSqr(mc.player) > 64 * 64) continue;
			float scale = (float) Math.pow(0.72, sp.generation());
			boolean settled = sp.anim() == com.avatarbending.npc.Spirit.ATTACK;
			double r = (settled ? 0.85 : 1.3) * scale;
			Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0);
			int n = Math.max(2, (int) (Vfx.count(7) * scale));
			for (int k = 0; k < n; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, b = (RANDOM.nextDouble() - 0.5) * 1.6;
				Vec3 off = new Vec3(Math.cos(a) * Math.cos(b), Math.sin(b) * 0.7, Math.sin(a) * Math.cos(b)).scale(r * (0.5 + RANDOM.nextDouble() * 0.6));
				// along the orbit (round the vertical axis), a little up or down
				Vec3 along = new Vec3(-Math.sin(a), rnd(0.4), Math.cos(a)).scale((settled ? 0.16 : 0.09) * scale);
				boolean pale = ((time + k) & 3) == 0;
				Vfx.spawn(Vfx.Kind.FLARE, c.add(off), 9 + RANDOM.nextInt(6)).vel(along).drag(0.97f, 0f).size(0.13f * scale, 0.8f)
						.color(pale ? 0xFFF4FB : 0xFFB8E4, 0xB060A8).alpha(0.95f);
			}
			if (RANDOM.nextInt(3) == 0) {
				Vfx.spawn(Vfx.Kind.GLOW, c, 10).size(1.6f * scale, 1.1f).color(0xFF9AD8, 0x602050).alpha(0.22f);
			}
		}
	}

	public static void register() {
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(SpiritClientFx::tickSwarms);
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
		// decision 129: the bog lurker, the root warden and the petal swarm
		FxPlayer.register("spirit.lurker_splash", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(0.5f, fx.scale());
			Vfx.spawn(Vfx.Kind.RING, c.add(0, 0.15, 0), 12).normal(0, 1, 0).size(0.3f, r * 3f).color(0xB8E8DC, 0x4F8A7A).alpha(0.7f);
			for (int k = 0; k < Vfx.count(26 * r); k++) {
				level.addParticle(ParticleTypes.SPLASH, c.x + rnd(r), c.y + 0.4, c.z + rnd(r), rnd(0.2), 0.3 + RANDOM.nextDouble() * 0.3, rnd(0.2));
			}
			for (int k = 0; k < Vfx.count(10 * r); k++) {
				level.addParticle(ParticleTypes.BUBBLE, c.x + rnd(r * 0.6), c.y + rnd(0.6), c.z + rnd(r * 0.6), 0, 0.1, 0);
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(r), 0.2, rnd(r)), 18 + RANDOM.nextInt(10)).vel(rnd(0.05), 0.04, rnd(0.05)).size(0.3f, 1.8f)
						.color(0x2f4a3a, 0x1a2a20).alpha(0.5f);
			}
		});
		FxPlayer.register("spirit.warden_wake", (level, fx, q) -> {
			// bark dust and leaves shaken off as the stump stirs
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(16); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(0.8), rnd(1.4), rnd(0.8)), 22 + RANDOM.nextInt(10)).vel(rnd(0.05), -0.01, rnd(0.05)).size(0.3f, 2f)
						.color(0x6a5a48, 0x3a3028).alpha(0.5f);
				Vfx.spawn(Vfx.Kind.SPARK, c.add(rnd(0.9), 1.4 + rnd(0.5), rnd(0.9)), 26).vel(rnd(0.04), -0.04, rnd(0.04)).drag(0.95f, -0.004f)
						.size(0.08f, 1f).color(0x8ff0d8, 0x2f6f62);
			}
		});
		FxPlayer.register("spirit.warden_slam", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			com.avatarbending.client.render.GroundCracks.add(level, c, r * 1.1f, 100, fx.seed());
			Vfx.spawn(Vfx.Kind.RING, c.add(0, 0.1, 0), 9).normal(0, 1, 0).size(0.4f, r * 2.4f).color(0x9a8a70, 0x5a4a38).alpha(0.7f);
			for (int k = 0; k < Vfx.count(14); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(r), 0.2, rnd(r)), 22 + RANDOM.nextInt(10)).vel(rnd(0.08), 0.05, rnd(0.08)).size(0.4f, 2.4f)
						.color(0x7a6a58, 0x4a4036).alpha(0.55f);
			}
		});
		FxPlayer.register("spirit.warden_cracks", (level, fx, q) -> {
			// the telegraph: cracks and puffs of dust all along the way from its fists to where the roots will burst
			Vec3 c = at(fx), line = new Vec3(fx.dx(), fx.dy(), fx.dz());
			int steps = Math.max(2, (int) (line.length() / 1.5));
			for (int i = 1; i <= steps; i++) {
				Vec3 p = c.add(line.scale(i / (double) steps));
				com.avatarbending.client.render.GroundCracks.add(level, p, 0.9f, 20 + Math.max(10, fx.seed()), fx.seed() + i);
				Vfx.spawn(Vfx.Kind.SMOKE, p.add(0, 0.2, 0), 14 + i).vel(0, 0.05, 0).size(0.25f, 1.8f).color(0x6a5a48, 0x3a3028).alpha(0.45f);
			}
			Vec3 end = c.add(line);
			Vfx.spawn(Vfx.Kind.RING, end.add(0, 0.12, 0), Math.max(8, fx.seed())).normal(0, 1, 0).size(fx.scale() * 2f, 0.8f).color(0x8ff0d8, 0x2f6f62)
					.alpha(0.6f);
		});
		FxPlayer.register("spirit.warden_roots", (level, fx, q) -> {
			Vec3 c = at(fx);
			float r = Math.max(1f, fx.scale());
			var bark = new BlockParticleOption(ParticleTypes.BLOCK, WildsBlocks.KOH_ROOTS.defaultBlockState());
			for (int k = 0; k < Vfx.count(30); k++) {
				level.addParticle(bark, c.x + rnd(r), c.y + 0.3, c.z + rnd(r), rnd(0.25), 0.3 + RANDOM.nextDouble() * 0.4, rnd(0.25));
			}
			for (int k = 0; k < Vfx.count(12); k++) {
				Vfx.spawn(Vfx.Kind.SMOKE, c.add(rnd(r), 0.3, rnd(r)), 20 + RANDOM.nextInt(10)).vel(rnd(0.06), 0.08, rnd(0.06)).size(0.35f, 2f)
						.color(0x6a5a48, 0x3a3028).alpha(0.55f);
			}
		});
		FxPlayer.register("spirit.swarm_sting", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(10); k++) {
				Vec3 out = new Vec3(rnd(1), rnd(1), rnd(1)).normalize();
				Vfx.spawn(Vfx.Kind.SPARK, c.add(out.scale(0.4)), 8).vel(out.scale(-0.08)).drag(0.9f, 0f).size(0.06f, 0.6f).color(0xFFD8F0, 0xC060A0)
						.stretch(1.4f);
			}
			Vfx.spawn(Vfx.Kind.GLOW, c, 8).size(0.9f, 1.4f).color(0xFFB8E0, 0x803060).alpha(0.5f);
		});
		FxPlayer.register("spirit.swarm_split", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Vfx.count(24); k++) {
				Vec3 out = new Vec3(rnd(1), rnd(0.6), rnd(1)).normalize();
				Vfx.spawn(Vfx.Kind.FLARE, c, 14 + RANDOM.nextInt(8)).vel(out.scale(0.25)).drag(0.85f, 0f).size(0.12f, 0.6f)
						.color(0xFFE0F4, 0xD070B0).alpha(0.9f);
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
