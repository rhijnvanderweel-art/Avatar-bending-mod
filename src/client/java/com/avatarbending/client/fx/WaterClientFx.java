package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.WaterVisualsRenderer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Water, ice and blood particles and loop sounds on the client: splashes, spray and droplets, steam where water meets
 * fire, shards of breaking ice, frost and snowflakes, the faint red motes of bloodbending. Decision 129 drew the spray,
 * drops, steam, ice shards and splashes with soft sprites ({@link MatterFx}), as fire and air were in round 20. Sources are the same as for
 * the other elements: bender visual flags (shield, whip, barrage, charging wave, bloodbending, frozen creatures),
 * effect entities (spout, wave, spikes, Icefall's water) and server bursts.
 */
public final class WaterClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private WaterClientFx() {
	}

	public static void register() {
		FxPlayer.register("water.draw", (level, fx, q) -> {
			Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
			Vec3 vec = new Vec3(fx.dx(), fx.dy(), fx.dz());
			WaterVisualsRenderer.stream(from, vec, 10f + (float) Math.min(10, vec.length()));
			splash(level, from, 0.6f, q, new Vec3(0, 1, 0));
		});
		FxPlayer.register("water.steam", (level, fx, q) -> {
			for (int k = 0; k < Math.max(3, (int) (10 * q * fx.scale())); k++) {
				spawn(level, ModParticles.STEAM, fx.x() + rnd(0.4 * fx.scale()), fx.y() + rnd(0.3), fx.z() + rnd(0.4 * fx.scale()), rnd(0.03), 0.04, rnd(0.03));
			}
		});
		FxPlayer.register("water.splash", (level, fx, q) -> splash(level, pos(fx), fx.scale(), q, dir(fx)));
		FxPlayer.register("water.shield_hit", (level, fx, q) -> {
			splash(level, pos(fx).add(dir(fx).scale(0.3)), fx.scale() * 0.6f, q, dir(fx));
			if (fx.color() == 1) {
				for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) spawn(level, ModParticles.STEAM, fx.x() + rnd(0.5), fx.y() + rnd(0.5), fx.z() + rnd(0.5), 0, 0.03, 0);
			}
		});
		FxPlayer.register("water.shield_burst", (level, fx, q) -> {
			Vec3 p = pos(fx);
			splash(level, p, fx.scale() * 1.6f, q, dir(fx));
			drops(level, p, fx.scale(), (int) (24 * q));
			WaterVisualsRenderer.ring(p.add(0, -0.8, 0), fx.scale() * 1.5f, 12);
		});
		FxPlayer.register("water.shield_fall", (level, fx, q) -> drops(level, pos(fx), fx.scale(), (int) (18 * q)));
		FxPlayer.register("water.tentacle_slap", (level, fx, q) -> {
			WaterVisualsRenderer.tentacles(pos(fx), new Vec3(fx.dx(), fx.dy(), fx.dz()), fx.scale(), fx.color());
			if ((fx.color() & 8) == 0) {
				splash(level, pos(fx), fx.scale(), q, new Vec3(0, 1, 0));
				WaterVisualsRenderer.ring(pos(fx).add(0, -0.4, 0), fx.scale() * 1.2f, 10);
			} else {
				WaterVisualsRenderer.ring(pos(fx).add(0, -0.6, 0), fx.scale(), 12);
			}
		});
		FxPlayer.register("water.whip_lash", (level, fx, q) -> {
			WaterVisualsRenderer.lash(pos(fx), dir(fx), fx.scale(), fx.color());
			splash(level, pos(fx), 0.3f, q, dir(fx));
		});
		FxPlayer.register("water.freeze", (level, fx, q) -> {
			Vec3 p = pos(fx);
			float s = fx.scale();
			for (int k = 0; k < Math.max(8, (int) (26 * q * s)); k++) {
				spawn(level, ParticleTypes.SNOWFLAKE, p.x + rnd(s * 0.6), p.y + rnd(s * 0.6), p.z + rnd(s * 0.6), rnd(0.05), rnd(0.05), rnd(0.05));
			}
			for (int k = 0; k < Math.max(4, (int) (10 * q * s)); k++) spawn(level, ModParticles.SPRAY, p.x + rnd(s * 0.5), p.y + rnd(s * 0.5), p.z + rnd(s * 0.5), 0, 0, 0);
		});
		FxPlayer.register("water.ice_shatter", (level, fx, q) -> shatter(level, pos(fx), fx.scale(), q));
		FxPlayer.register("water.ice_melt", (level, fx, q) -> drops(level, pos(fx), fx.scale() * 0.6f, (int) (16 * q)));
		FxPlayer.register("water.freeze_beam", (level, fx, q) -> WaterVisualsRenderer.frost(pos(fx), new Vec3(fx.dx(), fx.dy(), fx.dz())));
		FxPlayer.register("water.freeze_water", (level, fx, q) -> {
			float r = fx.scale();
			for (int k = 0; k < Math.max(10, (int) (r * r * 2 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = Math.sqrt(RANDOM.nextDouble()) * r;
				spawn(level, ParticleTypes.SNOWFLAKE, fx.x() + Math.cos(a) * d, fx.y() + RANDOM.nextDouble() * 0.6, fx.z() + Math.sin(a) * d, 0, 0.03, 0);
			}
			WaterVisualsRenderer.ring(pos(fx), r, 14);
		});
		FxPlayer.register("water.wave_trail", (level, fx, q) -> {
			Vec3 p = pos(fx);
			Vec3 d = dir(fx);
			Vec3 side = new Vec3(-d.z, 0, d.x);
			float w = fx.scale();
			for (int k = 0; k < Math.max(2, (int) (w * 2 * q)); k++) {
				Vec3 s = p.add(side.scale(rnd(w * 0.5))).add(d.scale(0.8));
				spawn(level, ModParticles.SPRAY, s.x, s.y + 0.3 + RANDOM.nextDouble() * (fx.color() == 1 ? 3 : 1.5), s.z, d.x * 0.1, 0.06, d.z * 0.1);
				spawn(level, ModParticles.WATER_DROP, s.x, s.y + 1.2, s.z, d.x * 0.2 + rnd(0.05), 0.15, d.z * 0.2 + rnd(0.05));
			}
		});
		FxPlayer.register("water.wave_crash", (level, fx, q) -> {
			Vec3 p = pos(fx);
			float w = fx.scale();
			for (int k = 0; k < Math.max(10, (int) (w * 8 * q)); k++) {
				spawn(level, ModParticles.SPRAY, p.x + rnd(w * 0.5), p.y + rnd(1), p.z + rnd(w * 0.5), rnd(0.15), 0.25 + RANDOM.nextDouble() * 0.3, rnd(0.15));
			}
			drops(level, p.add(0, 1, 0), w * 0.6f, (int) (w * 10 * q));
			WaterVisualsRenderer.ring(p.add(0, -0.8, 0), w * 0.9f, 14);
		});
		FxPlayer.register("water.gather", (level, fx, q) -> {
			Vec3 p = pos(fx);
			for (int k = 0; k < Math.max(2, (int) (5 * q * fx.scale())); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				double r = 1.2 + RANDOM.nextDouble() * 0.6;
				spawn(level, ModParticles.SPRAY, p.x + Math.cos(a) * r, p.y + 0.2, p.z + Math.sin(a) * r, -Math.sin(a) * 0.12, 0.05, Math.cos(a) * 0.12);
			}
		});
		FxPlayer.register("water.wave_full", (level, fx, q) -> {
			Vec3 p = pos(fx);
			WaterVisualsRenderer.ring(p.add(0, -0.9, 0), 3.5f, 12);
			splash(level, p, 2f, q, new Vec3(0, 1, 0));
		});
		// Water Cannon (decision 115): droplets drawn into the ball, the burst from the hands, spray where the jet hits
		FxPlayer.register("water.cannon_charge", (level, fx, q) -> {
			Vec3 p = pos(fx);
			for (int k = 0; k < Math.max(3, (int) (8 * q * fx.scale())); k++) {
				Vec3 off = new Vec3(RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5, RANDOM.nextDouble() - 0.5).normalize().scale(1.4 + RANDOM.nextDouble());
				spawn(level, ModParticles.WATER_DROP, p.x + off.x, p.y + off.y, p.z + off.z, -off.x * 0.12, -off.y * 0.12, -off.z * 0.12);
			}
		});
		FxPlayer.register("water.cannon_burst", (level, fx, q) -> {
			Vec3 p = pos(fx);
			Vec3 d = dir(fx);
			for (int k = 0; k < Math.max(10, (int) (26 * q * fx.scale())); k++) {
				spawn(level, ModParticles.SPRAY, p.x, p.y, p.z, d.x * 0.6 + (RANDOM.nextDouble() - 0.5) * 0.4, d.y * 0.6 + (RANDOM.nextDouble() - 0.5) * 0.4,
						d.z * 0.6 + (RANDOM.nextDouble() - 0.5) * 0.4);
			}
			WaterVisualsRenderer.ring(p, 1.2f * fx.scale(), 8);
		});
		FxPlayer.register("water.cannon_splash", (level, fx, q) -> splash(level, pos(fx), fx.scale(), q, dir(fx).scale(-1)));
		FxPlayer.register("water.cannon_end", (level, fx, q) -> drops(level, pos(fx), 0.6f, (int) (14 * q)));
		FxPlayer.register("water.drip", (level, fx, q) -> drops(level, pos(fx), fx.scale() * 0.4f, (int) (3 * q)));
		FxPlayer.register("water.freeze_burst", (level, fx, q) -> {
			Vec3 p = pos(fx);
			for (int k = 0; k < Math.max(8, (int) (20 * q)); k++) {
				spawn(level, ParticleTypes.SNOWFLAKE, p.x + rnd(fx.scale()), p.y + rnd(fx.scale()), p.z + rnd(fx.scale()), rnd(0.08), rnd(0.08), rnd(0.08));
			}
			shatter(level, p, fx.scale() * 0.5f, q);
		});
		FxPlayer.register("water.icefall_target", (level, fx, q) -> WaterVisualsRenderer.target(pos(fx), fx.scale(), Math.max(10, fx.color())));
		FxPlayer.register("water.spike_shatter", (level, fx, q) -> {
			shatter(level, pos(fx), fx.scale() * (fx.color() == IceSpike.FALL ? 1.4f : 0.8f), q);
			if (fx.color() == IceSpike.FALL) WaterVisualsRenderer.ring(pos(fx), 1.2f + fx.scale(), 10);
		});
		FxPlayer.register("water.spike_launch", (level, fx, q) -> {
			for (int k = 0; k < Math.max(2, (int) (5 * q)); k++) {
				spawn(level, ParticleTypes.SNOWFLAKE, fx.x() + rnd(0.2), fx.y() + rnd(0.2), fx.z() + rnd(0.2), fx.dx() * 0.2, fx.dy() * 0.2, fx.dz() * 0.2);
			}
		});
		FxPlayer.register("blood.seize", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (20 * q), -0.06));
		FxPlayer.register("blood.pulse", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (6 * q), -0.03));
		FxPlayer.register("blood.release", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (14 * q), 0.08));
		FxPlayer.register("blood.disarm", (level, fx, q) -> {
			motes(level, pos(fx), 0.8f, (int) (12 * q), 0.06);
			spawn(level, ParticleTypes.CRIT, fx.x(), fx.y(), fx.z(), 0, 0.1, 0);
		});
	}

	// ================================================================== per tick

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			float q = FxPlayer.quality();
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visuals().isEmpty()) continue;
				Vec3 at = e.position();
				if (pub.visual("water.tide_shield") != 0) {
					loop(wanted, "shield:" + e.getId(), e, "water.shield_loop", 0.8f);
					if (RANDOM.nextFloat() < 0.5f * q) {
						Vec3 c = le.getEyePosition().add(le.getLookAngle().scale(1.4)).add(rnd(0.9), -0.3 + rnd(0.9), rnd(0.9));
						spawn(level, ModParticles.WATER_DROP, c.x, c.y, c.z, 0, -0.02, 0);
					}
				}
				if (pub.visual("water.water_whip") != 0) {
					loop(wanted, "whip:" + e.getId(), e, "water.whip_loop", 0.5f);
					if (RANDOM.nextFloat() < 0.3f * q) spawn(level, ModParticles.WATER_DROP, at.x + rnd(0.4), at.y + 0.9, at.z + rnd(0.4), 0, -0.02, 0);
				}
				if (pub.visual("water.frost_barrage") != 0) {
					loop(wanted, "barrage:" + e.getId(), e, "water.barrage_loop", 0.5f);
					if (RANDOM.nextFloat() < 0.4f * q) spawn(level, ParticleTypes.SNOWFLAKE, at.x + rnd(1), at.y + 1.3 + rnd(0.5), at.z + rnd(1), 0, -0.01, 0);
				}
				if (pub.visual("water.crashing_wave") != 0) {
					loop(wanted, "gather:" + e.getId(), e, "water.gather_loop", 0.8f);
				}
				int puppet = pub.visual("blood.puppet_master");
				if (puppet != 0) {
					loop(wanted, "blood:" + e.getId(), e, "blood.loop", 0.9f);
					Entity target = level.getEntity(puppet);
					if (target != null && RANDOM.nextFloat() < 0.6f * q) {
						spawn(level, ModParticles.BLOOD_MOTE, target.getX() + rnd(target.getBbWidth()), target.getY() + RANDOM.nextDouble() * target.getBbHeight(),
								target.getZ() + rnd(target.getBbWidth()), 0, 0.01, 0);
					}
				}
				if (pub.visual("water.frozen") != 0 && RANDOM.nextFloat() < 0.25f * q) {
					spawn(level, ParticleTypes.SNOWFLAKE, at.x + rnd(e.getBbWidth()), at.y + RANDOM.nextDouble() * e.getBbHeight(), at.z + rnd(e.getBbWidth()), 0, -0.01, 0);
				}
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void loop(Set<String> wanted, String key, Entity e, String sound, float volume) {
		wanted.add(key);
		ClientSounds.loop(key, e, sound, volume, 1f);
	}

	/** Effect entity ticks: the spout sprays and roars, waves throw spray, spikes trail frost, Icefall's water drips. */
	public static void effectTick(BendingEffectEntity entity) {
		ClientLevel level = Minecraft.getInstance().level;
		// far away effects spend no particles (the budget is shared with what happens near the camera)
		if (level == null || FxPlayer.culled(entity)) return;
		float q = FxPlayer.quality();
		if (entity instanceof WaterSpout s) {
			ClientSounds.loop("spout:" + s.getId(), s, "water.spout_loop", 0.9f, 1f);
			double h = s.currentHeight(0f);
			if (s.tickCount == 1) {
				// the water is torn up where the spout forms: a ring of spray thrown outwards
				for (int k = 0; k < Math.max(6, (int) (18 * q)); k++) {
					double a = k * Math.PI * 2 / Math.max(6, (int) (18 * q));
					spawn(level, ModParticles.SPRAY, s.getX() + Math.cos(a) * 0.8, s.getY() + 0.1, s.getZ() + Math.sin(a) * 0.8,
							Math.cos(a) * 0.22, 0.12 + RANDOM.nextDouble() * 0.08, Math.sin(a) * 0.22);
				}
			}
			if (s.rising()) {
				// while it rises: water spiralling up the forming column
				for (int k = 0; k < Math.max(1, (int) (4 * q)); k++) {
					double f = RANDOM.nextDouble();
					double a = s.tickCount * 0.6 + f * Math.PI * 4;
					double r = 0.5 + f * 0.5;
					spawn(level, ModParticles.SPRAY, s.getX() + Math.cos(a) * r, s.getY() + f * h, s.getZ() + Math.sin(a) * r,
							-Math.sin(a) * 0.12, 0.18, Math.cos(a) * 0.12);
				}
			}
			for (int k = 0; k < Math.max(1, (int) (2 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, ModParticles.SPRAY, s.getX() + Math.cos(a) * 1.1, s.getY() + 0.1, s.getZ() + Math.sin(a) * 1.1, Math.cos(a) * 0.08, 0.05, Math.sin(a) * 0.08);
			}
			if (RANDOM.nextFloat() < 0.6f * q) {
				spawn(level, ModParticles.WATER_DROP, s.getX() + rnd(0.6), s.getY() + RANDOM.nextDouble() * h, s.getZ() + rnd(0.6), rnd(0.08), 0, rnd(0.08));
			}
			// a little spray off the cup's rim around the rider
			if (!s.rising() && RANDOM.nextFloat() < 0.7f * q) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, ModParticles.SPRAY, s.getX() + Math.cos(a) * 1.2, s.getY() + h + 0.5, s.getZ() + Math.sin(a) * 1.2,
						Math.cos(a) * 0.12 - Math.sin(a) * 0.05, 0.05 + RANDOM.nextDouble() * 0.05, Math.sin(a) * 0.12 + Math.cos(a) * 0.05);
			}
		} else if (entity instanceof WaterWave w) {
			ClientSounds.loop("wave:" + w.getId(), w, "water.wave_loop", w.big() ? 1.4f : 1f, w.big() ? 0.8f : 1f);
			if (RANDOM.nextFloat() < 0.9f * q) {
				spawn(level, ModParticles.WATER_DROP, w.getX() + rnd(w.size() * 0.5), w.getY() + w.height() * 0.9, w.getZ() + rnd(w.size() * 0.5), rnd(0.1), 0.1, rnd(0.1));
			}
		} else if (entity instanceof IceSpike sp) {
			if (sp.kind() != IceSpike.DROPPED && RANDOM.nextFloat() < 0.6f * q) {
				spawn(level, ParticleTypes.SNOWFLAKE, sp.getX(), sp.getY(), sp.getZ(), 0, 0, 0);
			}
			if (sp.kind() == IceSpike.DROPPED && sp.restingFor() > 0 && RANDOM.nextFloat() < 0.08f) {
				spawn(level, ModParticles.WATER_DROP, sp.getX() + rnd(0.3), sp.getY() + 0.1, sp.getZ() + rnd(0.3), 0, 0, 0);
			}
		} else if (entity instanceof WaterBlob b) {
			ClientSounds.loop("blob:" + b.getId(), b, "water.blob_loop", 0.7f, 1f);
			if (RANDOM.nextFloat() < 0.7f * q) {
				spawn(level, ModParticles.WATER_DROP, b.getX() + rnd(b.size() * 0.4), b.getY() + b.size() * 0.2, b.getZ() + rnd(b.size() * 0.4), 0, -0.05, 0);
			}
		}
	}

	// ================================================================== shapes of particles

	private static void splash(ClientLevel level, Vec3 p, float scale, float q, Vec3 dir) {
		Vec3 d = dir.lengthSqr() < 1e-4 ? new Vec3(0, 1, 0) : dir.normalize();
		// decision 129: a crown of water thrown up where it lands
		MatterFx.splash(level, p, scale);
		for (int k = 0; k < Math.max(3, (int) (10 * q * scale)); k++) {
			spawn(level, ModParticles.SPRAY, p.x + rnd(0.3 * scale), p.y + rnd(0.3 * scale), p.z + rnd(0.3 * scale),
					d.x * 0.12 + rnd(0.08), d.y * 0.12 + 0.05 + rnd(0.05), d.z * 0.12 + rnd(0.08));
		}
		for (int k = 0; k < Math.max(2, (int) (8 * q * scale)); k++) {
			spawn(level, ModParticles.WATER_DROP, p.x, p.y, p.z, d.x * 0.2 + rnd(0.15), d.y * 0.2 + 0.15 + rnd(0.1), d.z * 0.2 + rnd(0.15));
		}
	}

	private static void drops(ClientLevel level, Vec3 p, float spread, int n) {
		for (int k = 0; k < Math.max(3, n); k++) {
			spawn(level, ModParticles.WATER_DROP, p.x + rnd(spread), p.y + rnd(spread * 0.5), p.z + rnd(spread), rnd(0.04), 0.02, rnd(0.04));
		}
	}

	private static void shatter(ClientLevel level, Vec3 p, float scale, float q) {
		for (int k = 0; k < Math.max(6, (int) (18 * q * Math.max(0.6f, scale))); k++) {
			spawn(level, ModParticles.ICE_SHARD, p.x + rnd(0.3 * scale), p.y + rnd(0.3 * scale), p.z + rnd(0.3 * scale),
					rnd(0.25), 0.1 + RANDOM.nextDouble() * 0.25, rnd(0.25));
		}
		for (int k = 0; k < Math.max(4, (int) (10 * q)); k++) {
			spawn(level, ParticleTypes.SNOWFLAKE, p.x + rnd(0.6 * scale), p.y + rnd(0.6 * scale), p.z + rnd(0.6 * scale), rnd(0.06), 0.02, rnd(0.06));
		}
	}

	private static void motes(ClientLevel level, Vec3 p, float size, int n, double outward) {
		for (int k = 0; k < Math.max(3, n); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = size * (0.4 + RANDOM.nextDouble() * 0.6);
			double y = rnd(size * 0.5);
			spawn(level, ModParticles.BLOOD_MOTE, p.x + Math.cos(a) * r, p.y + y, p.z + Math.sin(a) * r,
					Math.cos(a) * outward, rnd(0.02), Math.sin(a) * outward);
		}
	}

	private static Vec3 pos(com.avatarbending.net.Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static Vec3 dir(com.avatarbending.net.Payloads.Fx fx) {
		return new Vec3(fx.dx(), fx.dy(), fx.dz());
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	/** Decision 129: water's spray, drops, steam and ice are soft sprites now ({@link MatterFx}); the rest stay particles. */
	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (type == ModParticles.SPRAY) MatterFx.spray(level, x, y, z, vx, vy, vz);
		else if (type == ModParticles.WATER_DROP) MatterFx.drop(level, x, y, z, vx, vy, vz);
		else if (type == ModParticles.ICE_SHARD) MatterFx.shard(level, x, y, z, vx, vy, vz);
		else if (type == ModParticles.STEAM) MatterFx.steam(level, x, y, z, vx, vy, vz);
		else AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
