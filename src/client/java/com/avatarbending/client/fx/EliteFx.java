package com.avatarbending.client.fx;

import java.util.Random;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.client.render.BenderVisualsRenderer;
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
			add(level, Kind.BUBBLE_BURST, pos(fx), Vec3.ZERO, fx.scale(), 12, fx.seed(), 0, 0, -1);
			for (int k = 0; k < 90; k++) {
				Vec3 v = new Vec3(r1(1), r1(0.6), r1(1)).normalize().scale(0.5 + RANDOM.nextDouble() * 0.5);
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
		});
		FxPlayer.register("elite.ring_tide", (level, fx, q) -> add(level, Kind.RING_TIDE, pos(fx), Vec3.ZERO, fx.scale(), fx.dx() + 16,
				fx.seed(), fx.dx(), 0, -1));
		FxPlayer.register("elite.ice_spike", (level, fx, q) -> {
			add(level, Kind.ICE_SPIKE, pos(fx), dir(fx), fx.scale(), 34 + fx.scale() * 3, fx.seed(), 0, 0, -1);
			for (int k = 0; k < 6 + fx.scale() * 4; k++) {
				AirClientFx.spawn(level, ModParticles.ICE_SHARD, fx.x() + r1(0.5), fx.y() + 0.2, fx.z() + r1(0.5), r1(0.12), 0.1 + RANDOM.nextDouble() * 0.2, r1(0.12));
			}
		});
		FxPlayer.register("elite.hailstorm", (level, fx, q) -> add(level, Kind.HAILSTORM, pos(fx), Vec3.ZERO, fx.scale(), fx.dx(), fx.seed(),
				0, fx.dy(), -1));
		FxPlayer.register("elite.hail_hit", (level, fx, q) -> {
			for (int k = 0; k < 6; k++) AirClientFx.spawn(level, ModParticles.ICE_SHARD, fx.x(), fx.y(), fx.z(), r1(0.15), 0.1, r1(0.15));
		});
		FxPlayer.register("elite.sky_lance", (level, fx, q) -> {
			add(level, Kind.SKY_LANCE, pos(fx), Vec3.ZERO, fx.scale(), 14, fx.seed(), 0, 0, -1);
			BenderVisualsRenderer.shockwave(pos(fx).add(0, 0.1, 0), fx.scale() * 2.5f, 14);
			for (int k = 0; k < 60; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, fx.x(), fx.y() + 0.2, fx.z(),
						Math.cos(a) * 0.6, 0.05, Math.sin(a) * 0.6);
			}
		});
		FxPlayer.register("elite.gust_step", (level, fx, q) -> {
			Vec3 from = pos(fx), d = dir(fx);
			for (int k = 0; k < 24; k++) {
				Vec3 p = from.add(d.scale(k / 24.0));
				AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x + r1(0.3), p.y + r1(0.5), p.z + r1(0.3), d.x * 0.05, 0, d.z * 0.05);
			}
		});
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
		FxPlayer.register("elite.fire_geyser", (level, fx, q) -> add(level, Kind.GEYSER, pos(fx), Vec3.ZERO, fx.scale(),
				fx.dx() + fx.dy() + 12, fx.color(), fx.dx(), fx.dy(), -1));
		FxPlayer.register("elite.rock_spike", (level, fx, q) -> {
			add(level, Kind.ROCK_SPIKE, pos(fx), dir(fx), fx.scale(), 46, fx.seed(), 0, 0, -1);
			EarthVisualsRenderer.dustRing(pos(fx).add(0, 0.1, 0), fx.scale() * 0.6f, 16);
			for (int k = 0; k < 5; k++) {
				EarthVisualsRenderer.chunk(pos(fx).add(r1(0.6), 0.3, r1(0.6)), new Vec3(r1(0.25), 0.3 + RANDOM.nextDouble() * 0.3, r1(0.25)),
						0.25f + RANDOM.nextFloat() * 0.2f, 30, RANDOM.nextInt());
			}
		});
		FxPlayer.register("elite.crush_walls", (level, fx, q) -> {
			float slamAfter = BendingConfig.get().f("abilities.earth.elite_crushing_walls.slamAfter");
			add(level, Kind.WALLS, pos(fx), dir(fx), fx.scale(), slamAfter + 40, fx.seed(), slamAfter, 0, -1);
		});
		FxPlayer.register("elite.duel_platform", (level, fx, q) -> add(level, Kind.PLATFORM, pos(fx), Vec3.ZERO, fx.scale(), fx.dy(),
				fx.seed(), fx.dz(), fx.dx(), -1));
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
		if (level == null) return;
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
					if (t < e.a()) {
						AirClientFx.spawn(level, ModParticles.SMOKE, e.pos().x + r1(0.6), e.pos().y + 0.1, e.pos().z + r1(0.6), 0, 0.05, 0);
					} else if (t < e.a() + e.b()) {
						boolean blue = com.avatarbending.client.render.FireModels.isBlue(e.seed());
						for (int k = 0; k < 6; k++) {
							AirClientFx.spawn(level, blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME, e.pos().x + r1(0.7), e.pos().y + 0.2,
									e.pos().z + r1(0.7), r1(0.05), 0.5 + RANDOM.nextDouble() * 0.5, r1(0.05));
						}
						AirClientFx.spawn(level, ModParticles.EMBER, e.pos().x + r1(0.5), e.pos().y + e.size() * RANDOM.nextDouble(), e.pos().z + r1(0.5),
								r1(0.1), 0.2, r1(0.1));
					}
				}
				case TEMPEST_WALL -> {
					Vec3 d = e.dir().normalize(), side = new Vec3(-d.z, 0, d.x);
					for (int k = 0; k < 16; k++) {
						Vec3 p = e.pos().add(side.scale(r1(e.size() / 2))).add(d.scale(RANDOM.nextDouble() * e.dir().length() * 0.5))
								.add(0, RANDOM.nextDouble() * 14, 0);
						AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, d.x * 1.4, 0, d.z * 1.4);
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
					if ((int) t == (int) e.a()) {
						Vec3 d = e.dir().normalize();
						for (int k = 0; k < 30; k++) {
							Vec3 p = e.pos().add(d.scale(r1(2.5))).add(0, RANDOM.nextDouble() * 4, 0);
							AirClientFx.spawn(level, ModParticles.DUST, p.x, p.y, p.z, r1(0.3), 0.1, r1(0.3));
						}
						for (int k = 0; k < 6; k++) {
							EarthVisualsRenderer.chunk(e.pos().add(d.scale(r1(2.5))).add(0, 2 + RANDOM.nextDouble() * 2, 0),
									new Vec3(r1(0.4), 0.4, r1(0.4)), 0.3f, 30, RANDOM.nextInt());
						}
					}
				}
				default -> {
				}
			}
		}
		// a bender in elite mode trails a faint glow of their element
		if (now % 2 == 0) {
			for (Entity en : level.entitiesForRendering()) {
				if (!(en instanceof LivingEntity le)) continue;
				int v = Benders.publicState(le).visual(com.avatarbending.ability.elite.EliteMode.VISUAL);
				if (v <= 0 || v >= 100) continue;
				Element el = Element.values()[Math.min(Element.values().length - 1, v - 1)];
				AirClientFx.spawn(level, aura(el), le.getX() + r1(0.4), le.getY() + RANDOM.nextDouble() * le.getBbHeight(), le.getZ() + r1(0.4),
						0, 0.03, 0);
			}
		}
	}

	private static ParticleOptions aura(Element el) {
		return switch (el) {
			case WATER -> ModParticles.SPRAY;
			case FIRE -> ModParticles.EMBER;
			case EARTH -> ModParticles.DUST;
			default -> ModParticles.AIR_PUFF;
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
					for (int k = 0; k < 120; k++) {
						Vec3 v = new Vec3(r1(1), RANDOM.nextDouble() * 0.6, r1(1)).normalize().scale(0.35 + RANDOM.nextDouble() * 0.5);
						AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPRAY : ModParticles.WATER_DROP, at.x, at.y + 1.2, at.z, v.x, v.y, v.z);
					}
					BenderVisualsRenderer.shockwave(at.add(0, 0.1, 0), 5f, 12);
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
					float h = 5.2f * Math.min(1f, t / Math.max(1, climax - 8));
					for (int k = 0; k < 5; k++) {
						AirClientFx.spawn(level, ModParticles.FLAME, at.x + r1(0.9), at.y + RANDOM.nextDouble() * h, at.z + r1(0.9), r1(0.03), 0.12, r1(0.03));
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
