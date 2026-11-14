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
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 1.7f, 0.35f, WATER, 11);
			spray(level, at(fx), fx.scale() * 0.6, (int) (50 * q), 1.0);
		});
		FxPlayer.register("koizilla.smash_hit", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 1.25f, 0.45f, WATER, 20);
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 0.6f, 1.1f, 0xFFFFFF, 12);
			spray(level, at(fx), fx.scale() * 0.5, (int) (110 * q), 1.3);
		});
		FxPlayer.register("koizilla.tear", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 1.4f, 0.3f, 0xC8B89A, 12);
			rubble(level, fx, fx.scale(), (int) (70 * q));
		});
		FxPlayer.register("koizilla.chunk_impact", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 1.3f, 0.6f, 0xD8CCB0, 18);
			rubble(level, fx, fx.scale() * 0.7f, (int) (120 * q));
		});
		FxPlayer.register("koizilla.spike_burst", (level, fx, q) -> {
			KoizillaVisuals.burst(level, at(fx), fx.scale() * 2.4f, 0.5f, ICE, 10);
			Vec3 c = at(fx);
			for (int k = 0; k < Math.max(6, (int) (26 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.ICE_SHARD, c.x + rnd(fx.scale()), c.y + RANDOM.nextDouble() * 2, c.z + rnd(fx.scale()),
						fx.dx() * 0.5 + rnd(0.3), fx.dy() * 0.6 + RANDOM.nextDouble() * 0.5, fx.dz() * 0.5 + rnd(0.3));
			}
		});
		FxPlayer.register("koizilla.domain_burn", (level, fx, q) -> spray(level, at(fx), 0.6, (int) (14 * q), 0.4));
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
