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
		// decision 129: the sea is not drawn inside an open whirlpool (its funnel is)
		net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(com.avatarbending.client.water.WhirlpoolHoles::tick);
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
		// decision 128: the water form, the whirlpool, Spirit Regeneration
		FxPlayer.register("koizilla.to_water", (level, fx, q) -> {
			// the giant falls into itself: a wall of water crashing down and out round its foot
			Vec3 at = at(fx);
			KoizillaVisuals.burst(level, at, fx.scale() * 0.4f, 0.9f, WATER, 30);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(at, fx.scale() * 0.5f, 24);
			spray(level, at.add(0, 4, 0), fx.scale() * 0.12, (int) (220 * q), 1.4);
			spray(level, at, fx.scale() * 0.25, (int) (120 * q), 0.6);
		});
		FxPlayer.register("koizilla.regrow", (level, fx, q) -> {
			// the water climbs: a column of spray rising round the player
			Vec3 at = at(fx);
			KoizillaVisuals.burst(level, at, 8f, 0.7f, WATER, 40);
			for (int k = 0; k < Math.max(10, (int) (160 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = 1 + RANDOM.nextDouble() * 6;
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, at.x + Math.cos(a) * d, at.y + RANDOM.nextDouble() * 3,
						at.z + Math.sin(a) * d, Math.cos(a) * 0.08, 0.8 + RANDOM.nextDouble() * 1.4, Math.sin(a) * 0.08);
			}
		});
		FxPlayer.register("koizilla.water_off", (level, fx, q) -> spray(level, at(fx), 2.5, (int) (70 * q), 0.7));
		FxPlayer.register("koizilla.whirlpool_stir", (level, fx, q) -> {
			// where the hand stirs: the sea starts to turn, a ring of spray
			Vec3 c = at(fx);
			for (int k = 0; k < Math.max(8, (int) (60 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = fx.scale() * (0.2 + 0.6 * RANDOM.nextDouble());
				AirClientFx.spawn(level, ModParticles.SPRAY, c.x + Math.cos(a) * d, c.y + 0.3, c.z + Math.sin(a) * d, -Math.sin(a) * 0.5, 0.25,
						Math.cos(a) * 0.5);
			}
		});
		FxPlayer.register("koizilla.whirlpool_open", (level, fx, q) -> {
			Vec3 c = at(fx);
			KoizillaVisuals.burst(level, c, fx.scale() * 0.6f, 0.6f, WATER, 24);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(c, fx.scale() * 1.3f, 26);
			spray(level, c, fx.scale() * 0.9, (int) (200 * q), 1.1);
		});
		FxPlayer.register("koizilla.regen_draw", (level, fx, q) -> regenStreams(level, fx, q));
		FxPlayer.register("koizilla.regen_flare", (level, fx, q) -> {
			Vec3 c = at(fx);
			KoizillaVisuals.burst(level, c, 10f, 0.8f, 0xCFF2FF, 18);
			KoizillaVisuals.burst(level, c, 22f, 0.35f, WATER, 30);
			com.avatarbending.client.render.BenderVisualsRenderer.shockwave(c, 30f, 20);
			spray(level, c, 6, (int) (120 * q), 1.2);
		});
	}

	/**
	 * Spirit Regeneration: streams of water rising from the water round the one who regenerates and pouring into the
	 * light in their chest (or into the water form). Each call adds drops all along a few streams, flying towards the light.
	 */
	private static void regenStreams(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 core = at(fx);
		net.minecraft.world.entity.Entity who = level.getEntity(fx.color());
		double foot = core.y - 3;
		com.avatarbending.entity.KoizillaEntity body = who == null ? null : com.avatarbending.entity.KoizillaEntity.of(who);
		if (body != null) foot = body.swimming() ? body.waterY() : body.baseY(1f);
		else if (who != null) foot = who.getY();
		double radius = Math.max(4, fx.scale());
		// decision 129: the streams themselves are drawn whole (KoizillaRegenVisuals); here the water round them answers:
		// rings of light drawn in over the water towards the one drinking it, and spray where the streams leave it
		// a giant's streams go in at the front of its chest (its light shows through the window there)
		Vec3 front = Vec3.ZERO;
		if (body != null) {
			double yaw = Math.toRadians(body.getYRot());
			front = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)).scale(body.fullHeight() * 0.05);
		}
		com.avatarbending.client.render.KoizillaRegenVisuals.refresh(fx.color(), core, foot, radius, front, level.getGameTime());
		Vec3 centre = new Vec3(core.x, foot + 0.15, core.z);
		com.avatarbending.client.render.Vfx.spawn(com.avatarbending.client.render.Vfx.Kind.RING_LIGHT, centre, 22).normal(0, 1, 0)
				.size((float) radius * 2.2f, 0.08f).color(0xBFF0FF, 0x3F9EEF).alpha(0.5f);
		com.avatarbending.client.render.Vfx.spawn(com.avatarbending.client.render.Vfx.Kind.RING, centre, 22).normal(0, 1, 0)
				.size((float) radius * 1.6f, 0.1f).color(0xE8F8FF, 0x5FA8D8).alpha(0.35f);
		int spouts = Math.max(3, (int) (6 * q));
		for (int s = 0; s < spouts; s++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = radius * (0.45 + 0.5 * RANDOM.nextDouble());
			Vec3 from = new Vec3(core.x + Math.cos(a) * d, foot + 0.2, core.z + Math.sin(a) * d);
			for (int k = 0; k < 6; k++) {
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, from.x + rnd(1.5), from.y, from.z + rnd(1.5),
						rnd(0.15), 0.4 + RANDOM.nextDouble() * 0.5, rnd(0.15));
			}
		}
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
		} else if (e instanceof com.avatarbending.entity.KoiWaterEntity w) {
			if (w.position().distanceToSqr(cam) > 160 * 160) return;
			waterForm(level, w);
		} else if (e instanceof com.avatarbending.entity.WhirlpoolEntity pool) {
			if (pool.position().distanceToSqr(cam) > 320 * 320) return;
			whirlpool(level, pool);
		}
	}

	/** The water form's own: drops shaken off it and spray thrown up while it moves on land, bubbles in water. */
	private static void waterForm(ClientLevel level, com.avatarbending.entity.KoiWaterEntity w) {
		net.minecraft.world.entity.LivingEntity p = w.player();
		if (p == null || w.phase() == com.avatarbending.entity.KoiWaterEntity.FADING) return;
		var shape = w.shape();
		double r = Math.max(1.0, Math.min(shape.halfWidth, shape.halfLength));
		double speed = p.getDeltaMovement().horizontalDistance();
		if (p.isInWater()) {
			if (RANDOM.nextInt(3) == 0) {
				AirClientFx.spawn(level, ParticleTypes.BUBBLE, p.getX() + rnd(r), p.getY() + RANDOM.nextDouble() * shape.height, p.getZ() + rnd(r), 0, 0.05, 0);
			}
			return;
		}
		int drops = 1 + (int) (speed * 12) + (int) (r * 0.3);
		for (int k = 0; k < drops; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double d = shape.reach(a - Math.toRadians(w.getYRot())) * (0.6 + 0.4 * RANDOM.nextDouble());
			double dx = -Math.sin(Math.toRadians(w.getYRot()) + a) * d, dz = Math.cos(Math.toRadians(w.getYRot()) + a) * d;
			AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, p.getX() + dx, p.getY() + 0.2 + RANDOM.nextDouble() * shape.height * 0.7,
					p.getZ() + dz, rnd(0.05) + p.getDeltaMovement().x * 0.4, 0.05 + RANDOM.nextDouble() * 0.15 * (1 + speed * 4), rnd(0.05) + p.getDeltaMovement().z * 0.4);
		}
	}

	/** The whirlpool's spray: thrown off the rim and swept round with it, mist over the eye. */
	private static void whirlpool(ClientLevel level, com.avatarbending.entity.WhirlpoolEntity pool) {
		float k = pool.strength(0f);
		if (k <= 0.05f) return;
		Vec3 c = pool.position();
		double R = pool.radius();
		for (int i = 0; i < (int) (10 * k); i++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = R * (0.85 + 0.25 * RANDOM.nextDouble());
			// thrown up off the rim, going round
			AirClientFx.spawn(level, ModParticles.SPRAY, c.x + Math.cos(a) * d, c.y + 0.6, c.z + Math.sin(a) * d, -Math.sin(a) * 0.6 * k, 0.3 + RANDOM.nextDouble() * 0.4,
					Math.cos(a) * 0.6 * k);
		}
		if (RANDOM.nextInt(2) == 0) {
			AirClientFx.spawn(level, ModParticles.STEAM, c.x + rnd(R * 0.15), c.y + 0.5, c.z + rnd(R * 0.15), rnd(0.05), 0.04, rnd(0.05));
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
