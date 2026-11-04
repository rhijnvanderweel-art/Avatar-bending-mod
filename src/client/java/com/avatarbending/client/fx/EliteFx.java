package com.avatarbending.client.fx;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.render.BlockCubes;
import com.avatarbending.client.render.EarthVisualsRenderer;
import com.avatarbending.client.render.EliteRenderer;
import com.avatarbending.client.render.EliteRenderer.Effect;
import com.avatarbending.client.render.EliteRenderer.Kind;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * The client side of elite mode's bursts (decision 119): each server burst becomes an effect for
 * {@link EliteRenderer} (shapes drawn in the world) plus particles, every tick while it lasts: spray and mist for
 * water, wind streaks and puffs for air, flames, embers and smoke for fire, dust and flying rock for earth. A bender in
 * elite mode trails a faint glow of their element for everyone.
 */
public final class EliteFx {
	private static final Random RANDOM = new Random();

	private EliteFx() {
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	private static Vec3 pos(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static Vec3 dir(Payloads.Fx fx) {
		return new Vec3(fx.dx(), fx.dy(), fx.dz());
	}

	private static long now(ClientLevel level) {
		return level.getGameTime();
	}

	private static void add(ClientLevel level, Kind kind, Vec3 pos, Vec3 dir, float size, float life, int seed, float a, float b, int entity) {
		EliteRenderer.add(new Effect(kind, pos, dir, size, life, now(level), seed, a, b, entity));
	}

	public static void register() {
		FxPlayer.register("elite.enter", (level, fx, q) -> {
			Element el = Element.values()[Math.max(0, Math.min(Element.values().length - 1, fx.color()))];
			float climax = BendingConfig.get().f("elite.entry." + el.name().toLowerCase(java.util.Locale.ROOT) + ".climax");
			add(level, Kind.ENTRY, pos(fx), dir(fx), 1f, fx.scale(), fx.seed(), el.ordinal(), climax, fx.seed());
		});
		FxPlayer.register("elite.leave", (level, fx, q) -> burst(level, pos(fx).add(0, 1, 0), fx.color(), 40, 0.25));
		FxPlayer.register("elite.bubble_hit", (level, fx, q) -> {
			for (int k = 0; k < 10; k++) AirClientFx.spawn(level, ModParticles.SPRAY, fx.x() + r1(0.8), fx.y() + r1(0.8), fx.z() + r1(0.8), r1(0.1), 0.05, r1(0.1));
		});
		FxPlayer.register("elite.bubble_pop", (level, fx, q) -> {
			for (int k = 0; k < 40 * fx.scale(); k++) {
				AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPRAY : ModParticles.WATER_DROP, fx.x() + r1(1), fx.y() + r1(1), fx.z() + r1(1),
						r1(0.2), RANDOM.nextDouble() * 0.15, r1(0.2));
			}
		});
		FxPlayer.register("elite.bubble_burst", (level, fx, q) -> {
			// decision 120: a dome of water thrown out, a ring wave racing over the ground and a storm of spray
			add(level, Kind.BUBBLE_BURST, pos(fx), Vec3.ZERO, fx.scale(), 16, fx.seed(), 0, 0, -1);
			add(level, Kind.RING_TIDE, pos(fx).add(0, -1, 0), Vec3.ZERO, fx.scale() * 1.3f, 30, fx.seed(), 14, 0, -1);
			BenderVisualsRenderer.shockwave(pos(fx).add(0, -0.9, 0), fx.scale() * 1.5f, 14);
			for (int k = 0; k < 220; k++) {
				Vec3 v = new Vec3(r1(1), r1(0.7) + 0.2, r1(1)).normalize().scale(0.6 + RANDOM.nextDouble() * 0.9);
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
		});
		FxPlayer.register("elite.ring_tide", (level, fx, q) -> add(level, Kind.RING_TIDE, pos(fx), Vec3.ZERO, fx.scale(), fx.dx() + 16,
				fx.seed(), fx.dx(), 0, -1));
		FxPlayer.register("elite.ice_spike", (level, fx, q) -> {
			add(level, Kind.ICE_SPIKE, pos(fx), dir(fx), fx.scale(), 40 + fx.scale() * 4, fx.seed(), 0, 0, -1);
			ParticleOptions ice = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
			for (int k = 0; k < 6 + fx.scale() * 5; k++) {
				AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.ICE_SHARD : ice, fx.x() + r1(0.4 + fx.scale() * 0.25), fx.y() + 0.2,
						fx.z() + r1(0.4 + fx.scale() * 0.25), r1(0.15), 0.15 + RANDOM.nextDouble() * 0.3, r1(0.15));
			}
			if (fx.scale() >= 6) {
				// the glacier's last spike: a frost burst and a ring of mist
				BenderVisualsRenderer.shockwave(pos(fx).add(0, 0.1, 0), fx.scale() * 1.2f, 16);
				for (int k = 0; k < 60; k++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					AirClientFx.spawn(level, ModParticles.STEAM, fx.x(), fx.y() + 0.3, fx.z(), Math.cos(a) * 0.45, 0.04, Math.sin(a) * 0.45);
				}
			}
		});
		FxPlayer.register("elite.hailstorm", (level, fx, q) -> add(level, Kind.HAILSTORM, pos(fx), Vec3.ZERO, fx.scale(), fx.dx(), fx.seed(),
				0, fx.dy(), -1));
		FxPlayer.register("elite.storm_flash", (level, fx, q) -> add(level, Kind.STORM_FLASH, pos(fx), Vec3.ZERO, fx.scale() * 0.9f, 6, fx.seed(), 0, 0, -1));
		FxPlayer.register("elite.hail_spear", (level, fx, q) -> add(level, Kind.HAIL_SPEAR, pos(fx), Vec3.ZERO, fx.scale(), fx.dz() + 1, fx.seed(),
				fx.dy(), fx.dz(), -1));
		FxPlayer.register("elite.hail_crash", (level, fx, q) -> {
			// the spear shatters: ice everywhere, a ring of frost, and a stump of ice left standing in the ground
			add(level, Kind.ICE_SPIKE, pos(fx), Vec3.ZERO, 3f, 50, fx.seed(), 0, 0, -1);
			BenderVisualsRenderer.shockwave(pos(fx).add(0, 0.1, 0), fx.scale() * 1.6f, 12);
			ParticleOptions ice = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState());
			for (int k = 0; k < 70; k++) {
				Vec3 v = new Vec3(r1(1), RANDOM.nextDouble() * 0.9, r1(1)).normalize().scale(0.3 + RANDOM.nextDouble() * 0.5);
				AirClientFx.spawn(level, k % 3 == 0 ? ice : k % 3 == 1 ? ModParticles.ICE_SHARD : ModParticles.STEAM, fx.x(), fx.y() + 0.4, fx.z(), v.x, v.y, v.z);
			}
		});
		FxPlayer.register("elite.hail_hit", (level, fx, q) -> {
			for (int k = 0; k < 6; k++) AirClientFx.spawn(level, ModParticles.ICE_SHARD, fx.x(), fx.y(), fx.z(), r1(0.15), 0.1, r1(0.15));
		});
		FxPlayer.register("elite.sky_lance", (level, fx, q) -> {
			add(level, Kind.SKY_LANCE, pos(fx), Vec3.ZERO, fx.scale(), 16, fx.seed(), 0, 0, -1);
			BenderVisualsRenderer.shockwave(pos(fx).add(0, 0.1, 0), fx.scale() * 3.5f, 16);
			EarthVisualsRenderer.dustRing(pos(fx).add(0, 0.1, 0), fx.scale() * 2.2f, 22);
			BlockState under = level.getBlockState(net.minecraft.core.BlockPos.containing(fx.x(), fx.y() - 0.05, fx.z()));
			ParticleOptions block = new BlockParticleOption(ParticleTypes.BLOCK, under.isAir() ? Blocks.DIRT.defaultBlockState() : under);
			for (int k = 0; k < 40; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				AirClientFx.spawn(level, block, fx.x() + Math.cos(a) * fx.scale(), fx.y() + 0.2, fx.z() + Math.sin(a) * fx.scale(), Math.cos(a) * 0.4,
						0.3 + RANDOM.nextDouble() * 0.3, Math.sin(a) * 0.4);
			}
			for (int k = 0; k < 90; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, fx.x(), fx.y() + 0.2, fx.z(),
						Math.cos(a) * 0.6, 0.05, Math.sin(a) * 0.6);
			}
		});
		FxPlayer.register("elite.sky_lance_mark", (level, fx, q) -> add(level, Kind.SKY_MARK, pos(fx), Vec3.ZERO, fx.scale(), fx.dx() + 2, fx.seed(),
				fx.dx(), 0, -1));
		FxPlayer.register("elite.gust_step", (level, fx, q) -> {
			Vec3 from = pos(fx), d = dir(fx);
			for (int k = 0; k < 24; k++) {
				Vec3 p = from.add(d.scale(k / 24.0));
				AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x + r1(0.3), p.y + r1(0.5), p.z + r1(0.3), d.x * 0.05, 0, d.z * 0.05);
			}
		});
		FxPlayer.register("elite.palm_charge", (level, fx, q) -> add(level, Kind.PALM_CHARGE, pos(fx), dir(fx), 1, fx.scale(), fx.seed(), 0, 0, -1));
		FxPlayer.register("elite.chest_burst", (level, fx, q) -> {
			// slow motion: the wind comes out of the chest and everything it throws drifts, barely moving
			add(level, Kind.CHEST_BURST, pos(fx), dir(fx), fx.scale(), 26, fx.seed(), 0, 0, -1);
			Vec3 d = dir(fx).normalize();
			for (int k = 0; k < 90; k++) {
				Vec3 v = d.scale(0.08 + RANDOM.nextDouble() * 0.2).add(r1(0.06), r1(0.06), r1(0.06));
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.AIR_RING : k % 3 == 1 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF,
						fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
			BenderVisualsRenderer.shockwave(pos(fx), 4f, 20);
		});
		FxPlayer.register("elite.undertow_grab", (level, fx, q) -> add(level, Kind.GRAB, pos(fx), dir(fx), 1, fx.scale() + 12, fx.seed(), 0, 0,
				fx.seed()));
		FxPlayer.register("elite.fist_charge", (level, fx, q) -> add(level, Kind.FIST, pos(fx), dir(fx), 1, fx.scale() + 1, fx.seed(), 0, 0,
				fx.seed()));
		FxPlayer.register("elite.palm_blast", (level, fx, q) -> {
			add(level, Kind.PALM_BLAST, pos(fx), dir(fx), fx.scale(), 12, fx.seed(), 0, 0, -1);
			Vec3 d = dir(fx).normalize();
			for (int k = 0; k < 70; k++) {
				Vec3 v = d.scale(0.6 + RANDOM.nextDouble() * 0.9).add(r1(0.15), r1(0.15), r1(0.15));
				AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
			AirClientFx.spawn(level, ModParticles.AIR_RING, fx.x(), fx.y(), fx.z(), d.x * 0.4, d.y * 0.4, d.z * 0.4);
		});
		FxPlayer.register("elite.tempest_charge", (level, fx, q) -> add(level, Kind.PULL, pos(fx).add(0, 1.3, 0), dir(fx), 0, 0, fx.seed(), 0, 0,
				-2));
		FxPlayer.register("elite.tempest_wall", (level, fx, q) -> add(level, Kind.TEMPEST_WALL, pos(fx), dir(fx), fx.scale(), fx.color(),
				fx.seed(), 0, 0, -1));
		FxPlayer.register("elite.undertow_pull", (level, fx, q) -> add(level, Kind.PULL, pos(fx), dir(fx), 1, fx.scale() + 4, fx.seed(), 0, 0,
				fx.seed()));
		FxPlayer.register("elite.undertow_punch", (level, fx, q) -> {
			BenderVisualsRenderer.shockwave(pos(fx), 3.5f, 10);
			Vec3 d = dir(fx).normalize();
			for (int k = 0; k < 60; k++) {
				Vec3 v = d.scale(0.4 + RANDOM.nextDouble() * 0.8).add(r1(0.3), r1(0.3), r1(0.3));
				AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.AIR_PUFF : ModParticles.WIND_STREAK, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
		});
		// the geyser's seed is its colour (blue fire or not); it lives on after the eruption while its lava bombs come down
		FxPlayer.register("elite.fire_geyser", (level, fx, q) -> add(level, Kind.GEYSER, pos(fx), Vec3.ZERO, fx.scale(),
				fx.dx() + fx.dy() + 50, fx.color(), fx.dx(), fx.dy(), -1));
		FxPlayer.register("elite.rock_spike", (level, fx, q) -> {
			add(level, Kind.ROCK_SPIKE, pos(fx), dir(fx), fx.scale(), 60, fx.seed(), fx.color(), 0, -1);
			EarthVisualsRenderer.dustRing(pos(fx).add(0, 0.1, 0), fx.scale() * 0.7f, 18);
			ParticleOptions block = new BlockParticleOption(ParticleTypes.BLOCK, BlockCubes.state(fx.color(), Blocks.STONE.defaultBlockState()));
			for (int k = 0; k < 10 + fx.scale() * 6; k++) {
				AirClientFx.spawn(level, block, fx.x() + r1(0.6 + fx.scale() * 0.2), fx.y() + 0.2, fx.z() + r1(0.6 + fx.scale() * 0.2), r1(0.2),
						0.25 + RANDOM.nextDouble() * 0.35, r1(0.2));
			}
			for (int k = 0; k < 3 + fx.scale(); k++) {
				EarthVisualsRenderer.chunk(pos(fx).add(r1(0.8), 0.4, r1(0.8)), new Vec3(r1(0.3), 0.4 + RANDOM.nextDouble() * 0.4, r1(0.3)),
						0.3f + RANDOM.nextFloat() * 0.3f, 34, RANDOM.nextInt());
			}
		});
		FxPlayer.register("elite.crush_walls", (level, fx, q) -> {
			float slamAfter = BendingConfig.get().f("abilities.earth.elite_crushing_walls.slamAfter");
			add(level, Kind.WALLS, pos(fx), dir(fx), fx.scale(), slamAfter + 40, fx.seed(), slamAfter, fx.color(), -1);
			ParticleOptions block = new BlockParticleOption(ParticleTypes.BLOCK, BlockCubes.state(fx.color(), Blocks.STONE.defaultBlockState()));
			Vec3 side = new Vec3(-fx.dz(), 0, fx.dx());
			for (int k = 0; k < 60; k++) {
				Vec3 p = pos(fx).add(side.scale((k % 2 == 0 ? 1 : -1) * (fx.scale() + 1))).add(dir(fx).scale(r1(3.5)));
				AirClientFx.spawn(level, block, p.x, p.y + 0.2, p.z, r1(0.15), 0.3 + RANDOM.nextDouble() * 0.3, r1(0.15));
			}
		});
		// the duel platform moving: pos is its top's start on the arena's grid, dx the climb (or drop), dy the ticks, dz
		// how long it stays at the end (so the real blocks are there before it goes)
		FxPlayer.register("elite.duel_platform", (level, fx, q) -> add(level, Kind.PLATFORM, pos(fx), Vec3.ZERO, fx.scale(),
				fx.dy() + fx.dz(), fx.seed(), fx.dx(), fx.dy(), -1));
		// this player is a duel fighter: their own client carries them up (or down) smoothly to where the server says
		FxPlayer.register("elite.duel_lift", (level, fx, q) -> {
			var player = Minecraft.getInstance().player;
			if (player == null) return;
			liftFrom = player.position();
			liftTo = pos(fx);
			liftStart = level.getGameTime();
			liftTicks = Math.max(1, (int) fx.scale());
		});
		FxPlayer.register("elite.resume", (level, fx, q) -> burst(level, pos(fx).add(0, 1, 0), fx.color(), 50, 0.3));
	}

	private static Vec3 liftFrom, liftTo;
	private static long liftStart;
	private static int liftTicks;

	/**
	 * Before the player ticks: their velocity is set to reach the next point of the eased path, worked out from where
	 * their own client knows they are, so they glide up with the platform without bobbing (decision 120).
	 */
	private static void lift(Minecraft mc, ClientLevel level) {
		var player = mc.player;
		if (liftTo == null || player == null) return;
		long t = level.getGameTime() - liftStart;
		if (t > liftTicks + 2 || t < 0) {
			liftTo = null;
			return;
		}
		float f = Math.min(1f, (t + 1) / (float) liftTicks);
		float e = f * f * (3 - 2 * f);
		Vec3 at = liftFrom.add(liftTo.subtract(liftFrom).scale(e));
		player.setDeltaMovement(at.subtract(player.position()));
		player.resetFallDistance();
	}

	private static void burst(ClientLevel level, Vec3 at, int rgb, int n, double speed) {
		ParticleOptions type = particleFor(rgb);
		for (int k = 0; k < n; k++) {
			Vec3 v = new Vec3(r1(1), r1(1), r1(1)).normalize().scale(speed * (0.5 + RANDOM.nextDouble()));
			AirClientFx.spawn(level, type, at.x, at.y, at.z, v.x, v.y, v.z);
		}
	}

	private static ParticleOptions particleFor(int rgb) {
		if (rgb == Element.WATER.color()) return ModParticles.SPRAY;
		if (rgb == Element.FIRE.color()) return ModParticles.FLAME;
		if (rgb == Element.EARTH.color()) return ModParticles.DUST;
		return ModParticles.AIR_PUFF;
	}

	// ------------------------------------------------------------------ every tick

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			liftTo = null;
			return;
		}
		lift(mc, level);
		long now = level.getGameTime();
		for (Effect e : EliteRenderer.effects()) {
			float t = now - e.start();
			if (t < 0 || t > e.life()) continue;
			switch (e.kind()) {
				case ENTRY -> entryParticles(level, e, t);
				case HAILSTORM -> {
					for (int k = 0; k < 10; k++) {
						double a = RANDOM.nextDouble() * Math.PI * 2, r = Math.sqrt(RANDOM.nextDouble()) * e.size();
						AirClientFx.spawn(level, ModParticles.WATER_DROP, e.pos().x + Math.cos(a) * r, e.pos().y + e.b(), e.pos().z + Math.sin(a) * r,
								0, -1.2, 0);
					}
				}
				case GEYSER -> {
					boolean blue = com.avatarbending.client.render.FireModels.isBlue(e.seed());
					ParticleOptions flame = blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME;
					if (t < e.a()) {
						for (int k = 0; k < 3; k++) {
							AirClientFx.spawn(level, k == 0 ? ModParticles.SMOKE : ModParticles.EMBER, e.pos().x + r1(1.5), e.pos().y + 0.1, e.pos().z + r1(1.5),
									0, 0.06, 0);
						}
					} else if (t < e.a() + e.b()) {
						for (int k = 0; k < 14; k++) {
							AirClientFx.spawn(level, flame, e.pos().x + r1(1.4), e.pos().y + 0.2, e.pos().z + r1(1.4), r1(0.08),
									0.7 + RANDOM.nextDouble() * 0.7, r1(0.08));
						}
						for (int k = 0; k < 4; k++) {
							AirClientFx.spawn(level, blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER, e.pos().x + r1(1),
									e.pos().y + e.size() * RANDOM.nextDouble(), e.pos().z + r1(1), r1(0.2), 0.25, r1(0.2));
						}
						if (RANDOM.nextFloat() < 0.5f) AirClientFx.spawn(level, ModParticles.SMOKE, e.pos().x + r1(1), e.pos().y + e.size(), e.pos().z + r1(1), 0, 0.1, 0);
					}
					// the lava bombs' trails, and fire where they come down
					for (int k = 0; k < 10; k++) {
						float tb = t - e.a() - k * 2.5f;
						Vec3 b = com.avatarbending.client.render.EliteRenderer.lavaBomb(e, k, tb);
						if (b != null) {
							AirClientFx.spawn(level, flame, b.x, b.y, b.z, 0, 0.02, 0);
						} else if (tb > 4 && com.avatarbending.client.render.EliteRenderer.lavaBomb(e, k, tb - 1) != null) {
							Vec3 land = com.avatarbending.client.render.EliteRenderer.lavaBomb(e, k, tb - 1);
							for (int n = 0; n < 12; n++) {
								AirClientFx.spawn(level, n % 3 == 0 ? ModParticles.SMOKE : flame, land.x, e.pos().y + 0.2, land.z, r1(0.15), 0.12 + RANDOM.nextDouble() * 0.2, r1(0.15));
							}
						}
					}
				}
				case RING_TIDE -> {
					// spray thrown off the crest all the way round as it rolls out
					float expand = Math.max(1, e.a());
					if (t > expand + 4) break;
					float f = Math.min(1f, t / expand);
					double r = 1 + (e.size() - 1) * (1 - (1 - f) * (1 - f));
					for (int k = 0; k < 14; k++) {
						double a = RANDOM.nextDouble() * Math.PI * 2;
						AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPRAY : ModParticles.WATER_DROP, e.pos().x + Math.cos(a) * r,
								e.pos().y + 2.5 + RANDOM.nextDouble() * 3 * (1 - f), e.pos().z + Math.sin(a) * r, Math.cos(a) * 0.35, 0.15, Math.sin(a) * 0.35);
					}
				}
				case TEMPEST_WALL -> {
					// streaks only where the fanning wind has reached
					Vec3 d = e.dir().normalize(), side = new Vec3(-d.z, 0, d.x);
					float front = EliteRenderer.tempestFront((float) e.dir().length(), t);
					for (int k = 0; k < 24; k++) {
						float along = (float) (RANDOM.nextDouble() * front);
						float half = EliteRenderer.tempestHalfWidth(e.size(), along);
						Vec3 p = e.pos().add(side.scale(r1(half))).add(d.scale(along)).add(0, 0.5 + RANDOM.nextDouble() * 14 * Math.min(1, along / 18 + 0.1), 0);
						AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.AIR_PUFF : ModParticles.WIND_STREAK, p.x, p.y, p.z, d.x * 1.6, 0, d.z * 1.6);
					}
				}
				case PULL -> {
					if (e.entity() == -2) {
						// the Tempest Wall's charge: wind streaming into the bender's hands from all round
						if (t > 60) break;
						for (int k = 0; k < 4; k++) {
							Vec3 off = new Vec3(r1(1), r1(0.6), r1(1)).normalize().scale(4 + RANDOM.nextDouble() * 3);
							Vec3 p = e.pos().add(e.dir().scale(0.8)).add(off);
							Vec3 v = off.scale(-0.12);
							AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, v.x, v.y, v.z);
						}
					}
				}
				case WALLS -> {
					if ((int) t == (int) e.a() + 3) {
						// the slam: a burst of the walls' own blocks, dust and flying rock out of the seam
						Vec3 d = e.dir().normalize(), side = new Vec3(-d.z, 0, d.x);
						ParticleOptions block = new BlockParticleOption(ParticleTypes.BLOCK, BlockCubes.state((int) e.b(), Blocks.STONE.defaultBlockState()));
						for (int k = 0; k < 90; k++) {
							Vec3 p = e.pos().add(d.scale(r1(3.5))).add(0, RANDOM.nextDouble() * 5, 0);
							Vec3 v = d.scale(r1(0.5)).add(side.scale(r1(0.2))).add(0, 0.2 + RANDOM.nextDouble() * 0.4, 0);
							AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.DUST : block, p.x, p.y, p.z, v.x, v.y, v.z);
						}
						for (int k = 0; k < 10; k++) {
							EarthVisualsRenderer.chunk(e.pos().add(d.scale(r1(3))).add(0, 2 + RANDOM.nextDouble() * 3, 0),
									new Vec3(r1(0.5), 0.5 + RANDOM.nextDouble() * 0.3, r1(0.5)), 0.35f + RANDOM.nextFloat() * 0.3f, 34, RANDOM.nextInt());
						}
						BenderVisualsRenderer.shockwave(e.pos().add(0, 0.1, 0), 9f, 14);
						EarthVisualsRenderer.dustRing(e.pos().add(0, 0.1, 0), 7f, 22);
					}
				}
				default -> {
				}
			}
		}
		// decision 120: a bender in elite mode is wreathed in their element for everyone to see: motes circling them at
		// three heights and their element streaming off them
		for (Entity en : level.entitiesForRendering()) {
			if (!(en instanceof LivingEntity le)) continue;
			int v = Benders.publicState(le).visual(com.avatarbending.ability.elite.EliteMode.VISUAL);
			if (v <= 0 || v >= 100) continue;
			Element el = Element.values()[Math.min(Element.values().length - 1, v - 1)];
			ParticleOptions type = aura(el, level, le);
			for (int k = 0; k < 3; k++) {
				double a = now * 0.25 + k * Math.PI * 2 / 3;
				double r = 0.75 + 0.1 * Math.sin(now * 0.1 + k);
				double y = le.getY() + le.getBbHeight() * (0.2 + 0.32 * k);
				AirClientFx.spawn(level, type, le.getX() + Math.cos(a) * r, y, le.getZ() + Math.sin(a) * r, -Math.sin(a) * 0.08, el == Element.FIRE ? 0.06 : 0.01,
						Math.cos(a) * 0.08);
			}
			if (now % 3 == 0) {
				AirClientFx.spawn(level, type, le.getX() + r1(0.5), le.getY() + 0.05, le.getZ() + r1(0.5), r1(0.04), el == Element.EARTH ? 0.12 : 0.05, r1(0.04));
			}
		}
	}

	/** The element's mote: spray, a wind streak, an ember, or a bit of the ground under an earthbender. */
	private static ParticleOptions aura(Element el, ClientLevel level, LivingEntity le) {
		if (el == Element.EARTH) {
			BlockState under = level.getBlockState(le.blockPosition().below());
			return under.isAir() ? ModParticles.DUST : new BlockParticleOption(ParticleTypes.BLOCK, under);
		}
		return aura(el);
	}

	private static ParticleOptions aura(Element el) {
		return switch (el) {
			case WATER -> ModParticles.SPRAY;
			case FIRE -> ModParticles.EMBER;
			case EARTH -> ModParticles.DUST;
			default -> ModParticles.WIND_STREAK;
		};
	}

	private static void entryParticles(ClientLevel level, Effect e, float t) {
		Element el = Element.values()[Math.max(0, Math.min(Element.values().length - 1, (int) e.a()))];
		Entity en = level.getEntity(e.entity());
		Vec3 at = en == null ? e.pos() : en.position();
		float climax = e.b();
		boolean atClimax = (int) t == (int) climax;
		switch (el) {
			case WATER -> {
				if (t < climax && RANDOM.nextFloat() < 0.6f) {
					Vec3 off = new Vec3(r1(1), RANDOM.nextDouble() * 1.2, r1(1)).normalize().scale(3);
					Vec3 p = at.add(off).add(0, 1, 0);
					AirClientFx.spawn(level, ModParticles.WATER_DROP, p.x, p.y, p.z, -off.x * 0.08, -off.y * 0.05, -off.z * 0.08);
				}
				if (atClimax) {
					for (int k = 0; k < 200; k++) {
						Vec3 v = new Vec3(r1(1), RANDOM.nextDouble() * 0.7, r1(1)).normalize().scale(0.4 + RANDOM.nextDouble() * 0.7);
						AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPRAY : ModParticles.WATER_DROP, at.x, at.y + 1.2, at.z, v.x, v.y, v.z);
					}
					// decision 120: the stamp throws the shattered water out in a ring wave
					add(level, Kind.RING_TIDE, at, Vec3.ZERO, 10f, 30, e.seed(), 14, 0, -1);
					add(level, Kind.BUBBLE_BURST, at.add(0, 1, 0), Vec3.ZERO, 5f, 14, e.seed(), 0, 0, -1);
					BenderVisualsRenderer.shockwave(at.add(0, 0.1, 0), 9f, 14);
				}
			}
			case AIR -> {
				if (t > 3 && t < climax) {
					for (int k = 0; k < 4; k++) {
						double a = RANDOM.nextDouble() * Math.PI * 2;
						AirClientFx.spawn(level, ModParticles.WIND_STREAK, at.x + Math.cos(a) * 1.4, at.y + RANDOM.nextDouble() * 12, at.z + Math.sin(a) * 1.4,
								0, -1.2, 0);
						AirClientFx.spawn(level, ModParticles.AIR_PUFF, at.x, at.y + 0.1, at.z, Math.cos(a) * 0.5, 0.02, Math.sin(a) * 0.5);
					}
				}
				if (atClimax) {
					BenderVisualsRenderer.shockwave(at.add(0, 0.1, 0), 6f, 12);
					for (int k = 0; k < 60; k++) {
						double a = k / 60.0 * Math.PI * 2;
						AirClientFx.spawn(level, ModParticles.AIR_PUFF, at.x, at.y + 0.2, at.z, Math.cos(a) * 0.7, 0.03, Math.sin(a) * 0.7);
					}
				}
			}
			case FIRE -> {
				if (t < climax) {
					// flames along the cone spreading out of the feet (decision 120)
					float h = 5.2f * Math.min(1f, t / Math.max(1, climax - 8));
					for (int k = 0; k < 8; k++) {
						double y = RANDOM.nextDouble() * h, a = RANDOM.nextDouble() * Math.PI * 2, r = 0.15 + 0.42 * y * (1 - 0.35 * y / 5.2);
						AirClientFx.spawn(level, k % 4 == 0 ? ModParticles.EMBER : ModParticles.FLAME, at.x + Math.cos(a) * r, at.y + y, at.z + Math.sin(a) * r,
								Math.cos(a) * 0.04, 0.14, Math.sin(a) * 0.04);
					}
					if (RANDOM.nextFloat() < 0.3f) AirClientFx.spawn(level, ModParticles.SMOKE, at.x + r1(0.8), at.y + h, at.z + r1(0.8), 0, 0.08, 0);
				}
				if (atClimax) {
					for (int k = 0; k < 120; k++) {
						Vec3 v = new Vec3(r1(1), r1(0.4), r1(1)).normalize().scale(0.4 + RANDOM.nextDouble() * 0.4);
						AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.EMBER : ModParticles.FLAME, at.x, at.y + RANDOM.nextDouble() * 5, at.z, v.x, v.y, v.z);
					}
				}
			}
			case EARTH -> {
				if (t < 30 && RANDOM.nextFloat() < 0.5f) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					AirClientFx.spawn(level, ModParticles.DUST, at.x + Math.cos(a) * 2, at.y + 0.2, at.z + Math.sin(a) * 2, 0, 0.05, 0);
				}
				if (atClimax) {
					BlockState under = level.getBlockState(net.minecraft.core.BlockPos.containing(at.x, at.y - 0.05, at.z));
					ParticleOptions block = new BlockParticleOption(ParticleTypes.BLOCK, under.isAir() ? Blocks.STONE.defaultBlockState() : under);
					for (int k = 0; k < 160; k++) {
						Vec3 v = new Vec3(r1(1), RANDOM.nextDouble() * 0.8, r1(1)).normalize().scale(0.4 + RANDOM.nextDouble() * 0.6);
						AirClientFx.spawn(level, block, at.x + v.x * 2, at.y + 1 + RANDOM.nextDouble() * 4, at.z + v.z * 2, v.x, v.y, v.z);
					}
					BenderVisualsRenderer.shockwave(at.add(0, 0.1, 0), 10f, 16);
					for (int k = 0; k < 14; k++) {
						double a = k / 14.0 * Math.PI * 2;
						EarthVisualsRenderer.chunk(at.add(Math.cos(a) * 2, 1 + RANDOM.nextDouble() * 3, Math.sin(a) * 2),
								new Vec3(Math.cos(a) * 0.6, 0.5 + RANDOM.nextDouble() * 0.3, Math.sin(a) * 0.6), 0.5f + RANDOM.nextFloat() * 0.4f, 40,
								RANDOM.nextInt());
					}
					EarthVisualsRenderer.dustRing(at.add(0, 0.1, 0), 7f, 20);
				}
			}
			default -> {
			}
		}
	}
}
