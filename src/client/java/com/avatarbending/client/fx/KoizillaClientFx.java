package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.BlockCubes;
import com.avatarbending.client.render.KoizillaVisuals;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * The Koizilla's bursts (decision 126): what its transformation and its blows look like on every client. The big
 * shapes (La's swim, the burst of light, the crowns of water its blows throw up) are drawn at their real size by
 * {@link KoizillaVisuals}, because the giant's own player watches from far off; spray, ice and bits of the broken
 * ground are added as particles for whoever stands near.
 */
public final class KoizillaClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final int WATER = 0x9FD8FF, ICE = 0xE6F6FF;

	private KoizillaClientFx() {
	}

	public static void register() {
		FxPlayer.register("koizilla.transform", (level, fx, q) -> KoizillaVisuals.swim(level, fx.color(), at(fx), (int) fx.scale()));
		FxPlayer.register("koizilla.flash", (level, fx, q) -> {
			KoizillaVisuals.flash(level, at(fx), (int) fx.scale());
			spray(level, at(fx), 4, (int) (60 * q), 0.9);
		});
		FxPlayer.register("koizilla.rise", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 0.45f, 0.5f, WATER, 30);
			spray(level, at(fx), 8, (int) (120 * q), 1.2);
		});
		FxPlayer.register("koizilla.revert", (level, fx, q) -> {
			// the body falls as water
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 0.35f, 0.9f, WATER, 26);
			spray(level, at(fx).add(0, 6, 0), 10, (int) (160 * q), 0.8);
		});
		FxPlayer.register("koizilla.punch_hit", (level, fx, q) -> {
			Vec3 at = at(fx);
			KoizillaVisuals.burst(level, at, fx.scale() * 1.7f, 0.35f, WATER, 11);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(at, fx.scale() * 3.2f, 14);
			if (fx.color() != 0) {
				com.avatarbending.client.render.GroundCracks.add(level, at, fx.scale() * 1.8f, 160, fx.seed());
				rubble(level, fx, fx.scale() * 0.8f, (int) (90 * q));
			}
			spray(level, at, fx.scale() * 0.6, (int) (50 * q), 1.0);
		});
		FxPlayer.register("koizilla.smash_hit", (level, fx, q) -> {
			Vec3 at = at(fx);
			KoizillaVisuals.burst(level, at, fx.scale() * 1.25f, 0.45f, WATER, 20);
			KoizillaVisuals.burst(level, at, fx.scale() * 0.6f, 1.1f, 0xFFFFFF, 12);
			// the ground takes it: a ring of force racing out, cracks, rubble and dust thrown up all round
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(at, fx.scale() * 4.5f, 22);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(at, fx.scale() * 2.5f, 12);
			com.avatarbending.client.render.GroundCracks.add(level, at, fx.scale() * 2.4f, 220, fx.seed());
			if (fx.color() != 0) rubble(level, fx, fx.scale() * 1.1f, (int) (180 * q));
			dust(level, at, fx.scale() * 1.4, (int) (70 * q));
			spray(level, at, fx.scale() * 0.5, (int) (110 * q), 1.3);
		});
		FxPlayer.register("koizilla.tear", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 1.4f, 0.3f, 0xC8B89A, 12);
			com.avatarbending.client.render.GroundCracks.add(level, at(fx), fx.scale() * 1.6f, 200, fx.seed());
			rubble(level, fx, fx.scale(), (int) (90 * q));
			dust(level, at(fx), fx.scale(), (int) (40 * q));
		});
		FxPlayer.register("koizilla.chunk_impact", (level, fx, q) -> {
			Vec3 at = at(fx);
			KoizillaVisuals.burst(level, at, fx.scale() * 1.3f, 0.6f, 0xD8CCB0, 18);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(at, fx.scale() * 3.5f, 18);
			com.avatarbending.client.render.GroundCracks.add(level, at, fx.scale() * 1.8f, 200, fx.seed());
			rubble(level, fx, fx.scale() * 0.8f, (int) (160 * q));
			dust(level, at, fx.scale() * 1.2, (int) (60 * q));
		});
		FxPlayer.register("koizilla.spike_burst", (level, fx, q) -> {
			Vec3 c = at(fx);
			KoizillaVisuals.burst(level, c, fx.scale() * 2.6f, 0.55f, ICE, 10);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(c, fx.scale() * 3.5f, 12);
			com.avatarbending.client.render.GroundCracks.add(level, c, fx.scale() * 2.0f, 180, fx.seed());
			for (int k = 0; k < Math.max(8, (int) (34 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.ICE_SHARD, c.x + rnd(fx.scale()), c.y + RANDOM.nextDouble() * 2, c.z + rnd(fx.scale()),
						fx.dx() * 0.6 + rnd(0.35), fx.dy() * 0.7 + RANDOM.nextDouble() * 0.6, fx.dz() * 0.6 + rnd(0.35));
			}
			// cold mist rolling off the new ice
			for (int k = 0; k < Math.max(4, (int) (16 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.STEAM, c.x + rnd(fx.scale() * 1.5), c.y + RANDOM.nextDouble() * 1.5, c.z + rnd(fx.scale() * 1.5),
						rnd(0.08), 0.02, rnd(0.08));
			}
		});
		FxPlayer.register("koizilla.frost_line", (level, fx, q) -> {
			// the ice running through the ground towards the spot: a crack of frost and a puff of shards
			Vec3 c = at(fx);
			com.avatarbending.client.render.GroundCracks.add(level, c, 2.6f, 120, fx.seed());
			KoizillaVisuals.burst(level, c, 2.4f, 0.25f, ICE, 7);
			for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.ICE_SHARD, c.x + rnd(1.2), c.y + 0.2, c.z + rnd(1.2), rnd(0.15), 0.25 + RANDOM.nextDouble() * 0.3,
						rnd(0.15));
			}
		});
		FxPlayer.register("koizilla.spike_shatter", (level, fx, q) -> {
			Vec3 c = at(fx);
			for (int k = 0; k < Math.max(6, (int) (24 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.ICE_SHARD, c.x, c.y, c.z, rnd(0.5) + fx.dx() * 0.3, RANDOM.nextDouble() * 0.5, rnd(0.5) + fx.dz() * 0.3);
			}
		});
		FxPlayer.register("koizilla.domain_burn", (level, fx, q) -> spray(level, at(fx), 0.6, (int) (14 * q), 0.4));
	}

	/** Every client tick of a Koizilla's body or of a lump it threw. */
	public static void effectTick(com.avatarbending.entity.BendingEffectEntity e) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) return;
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		if (e instanceof com.avatarbending.entity.KoizillaEntity k) {
			if (k.position().distanceToSqr(cam) > 260 * 260) return;
			giant(level, k);
		} else if (e instanceof com.avatarbending.entity.KoiChunk c) {
			if (c.position().distanceToSqr(cam) > 200 * 200) return;
			chunk(level, c);
		}
	}

	/** The giant's own: the lump in its hand crumbling and dripping, spray and dust at its foot, foam round it in water. */
	private static void giant(ClientLevel level, com.avatarbending.entity.KoizillaEntity k) {
		if (k.growing() || k.ending()) return;
		float q = FxPlayer.quality();
		Vec3 hand = k.holdPoint();
		if (k.hold() == com.avatarbending.entity.KoizillaEntity.HOLD_LUMP && !k.lump().isEmpty() && k.tickCount % 2 == 0) {
			int[] b = k.lump().get(RANDOM.nextInt(k.lump().size()));
			var state = BlockCubes.state(b[3], Blocks.DIRT.defaultBlockState());
			for (int i = 0; i < Math.max(1, (int) (4 * q)); i++) {
				AirClientFx.spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, state), hand.x + rnd(4), hand.y + 1 + RANDOM.nextDouble() * 3,
						hand.z + rnd(4), rnd(0.05), -0.1, rnd(0.05));
			}
			AirClientFx.spawn(level, ModParticles.WATER_DROP, hand.x + rnd(3), hand.y, hand.z + rnd(3), 0, -0.2, 0);
		}
		double r = k.fullHeight() * 0.13;
		double speed = Math.sqrt((k.getX() - k.xo) * (k.getX() - k.xo) + (k.getZ() - k.zo) * (k.getZ() - k.zo));
		if (k.swimming()) {
			// a wake of foam round its waist, more when it moves
			double y = k.waterY() + 0.1;
			int n = Math.max(2, (int) ((3 + speed * 6) * q));
			for (int i = 0; i < n; i++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				AirClientFx.spawn(level, ModParticles.SPRAY, k.getX() + Math.cos(a) * r, y, k.getZ() + Math.sin(a) * r, Math.cos(a) * 0.3, 0.2 + speed * 0.2,
						Math.sin(a) * 0.3);
			}
			return;
		}
		// on land the column of water churns where it meets the ground: spray, and dust when it moves
		double foot = k.baseY(1f) + 0.3;
		int n = Math.max(1, (int) ((2 + speed * 5) * q));
		for (int i = 0; i < n; i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double x = k.getX() + Math.cos(a) * r * 1.4, z = k.getZ() + Math.sin(a) * r * 1.4;
			AirClientFx.spawn(level, ModParticles.SPRAY, x, foot, z, Math.cos(a) * 0.25, 0.25 + RANDOM.nextDouble() * 0.2, Math.sin(a) * 0.25);
			if (speed > 0.25) AirClientFx.spawn(level, ModParticles.DUST, x, foot, z, Math.cos(a) * 0.2, 0.06, Math.sin(a) * 0.2);
		}
	}

	/** A thrown lump: its blocks shedding bits, water streaming off it. */
	private static void chunk(ClientLevel level, com.avatarbending.entity.KoiChunk c) {
		if (c.blocks().isEmpty()) return;
		float q = FxPlayer.quality();
		Vec3 p = c.position();
		for (int i = 0; i < Math.max(1, (int) (3 * q)); i++) {
			int[] b = c.blocks().get(RANDOM.nextInt(c.blocks().size()));
			var state = BlockCubes.state(b[3], Blocks.DIRT.defaultBlockState());
			AirClientFx.spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, state), p.x + b[0], p.y + b[1], p.z + b[2], rnd(0.1), -0.05, rnd(0.1));
		}
		AirClientFx.spawn(level, ModParticles.SPRAY, p.x + rnd(c.radius()), p.y + rnd(c.radius()), p.z + rnd(c.radius()), 0, 0, 0);
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spray(ClientLevel level, Vec3 c, double radius, int count, double speed) {
		for (int k = 0; k < Math.max(4, count); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * radius;
			AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, c.x + Math.cos(a) * d, c.y + RANDOM.nextDouble() * 1.5,
					c.z + Math.sin(a) * d, Math.cos(a) * 0.25 * speed, (0.2 + RANDOM.nextDouble() * 0.5) * speed, Math.sin(a) * 0.25 * speed);
		}
	}

	/** Dust rolling out low over the ground. */
	private static void dust(ClientLevel level, Vec3 c, double radius, int count) {
		for (int k = 0; k < Math.max(4, count); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * radius;
			AirClientFx.spawn(level, ModParticles.DUST, c.x + Math.cos(a) * d, c.y + 0.3 + RANDOM.nextDouble(), c.z + Math.sin(a) * d,
					Math.cos(a) * 0.35, 0.04 + RANDOM.nextDouble() * 0.1, Math.sin(a) * 0.35);
		}
	}

	/** Bits of the ground that broke (the block whose id the burst carries, stone when it carries none). */
	private static void rubble(ClientLevel level, Payloads.Fx fx, float radius, int count) {
		var state = BlockCubes.state(fx.color(), Blocks.STONE.defaultBlockState());
		if (state.isAir()) state = Blocks.STONE.defaultBlockState();
		for (int k = 0; k < Math.max(6, count); k++) {
			AirClientFx.spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, state), fx.x() + rnd(radius), fx.y() + RANDOM.nextDouble() * radius * 0.6,
					fx.z() + rnd(radius), rnd(0.3), 0.2 + RANDOM.nextDouble() * 0.4, rnd(0.3));
		}
	}
}
