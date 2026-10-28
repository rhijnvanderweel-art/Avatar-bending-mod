package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.TailwindEntity;
import com.avatarbending.entity.TwisterEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Every air particle and loop sound on the client (the 3D wind shapes are drawn by the renderers in
 * {@code client.render}; particles add detail around them). Three sources, all of them the same for every player who
 * can see it: effect entities (gusts, blades, twisters, tailwind) tick here; benders' public visual flags (Vortex Beam,
 * Air Scooter, Wind Sphere, Sky Tempest) are drawn around them each tick; and server bursts arrive as {@link Payloads.Fx}.
 * Particle counts scale with the effect quality setting and stop at a per-tick budget; nothing is drawn beyond
 * {@code client.fxCullDistance}. Loop sounds follow their entity and stop with the visual.
 */
public final class AirClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static int budget;
	private static final Set<String> liveLoops = new HashSet<>();

	private AirClientFx() {
	}

	public static void register() {
		FxPlayer.register("air.burst", AirClientFx::burst);
		FxPlayer.register("air.fade", AirClientFx::fade);
		FxPlayer.register("air.stomp", AirClientFx::stomp);
		FxPlayer.register("air.sphere_hit", (level, fx, q) -> shell(level, new Vec3(fx.x(), fx.y(), fx.z()), fx.scale(), (int) (14 * q), 0.12));
		FxPlayer.register("air.sphere_pop", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			shell(level, c, fx.scale(), (int) (24 * q), 0.25);
			spawn(level, ModParticles.AIR_RING, c.x, c.y, c.z, 0, 0, 0);
			BenderVisualsRenderer.shockwave(c, fx.scale() * 1.8f, 8f);
		});
	}

	// ================================================================== per tick

	/** Called once per client tick before entities tick: resets the particle budget and draws bender visuals. */
	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		String q = BendingConfig.local().s("client.effectQuality");
		budget = BendingConfig.local().i("client.maxParticlesPerTick." + (q.isEmpty() ? "normal" : q));
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visuals().isEmpty()) continue;
				benderVisuals(level, le, pub, wanted);
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void benderVisuals(ClientLevel level, LivingEntity e, PublicBenderState pub, Set<String> loops) {
		float q = FxPlayer.quality();
		if (pub.visual("air.vortex_beam") != 0) {
			vortexBeam(level, e, q);
			loop(loops, "vortex:" + e.getId(), e, "air.vortex_loop");
		}
		if (pub.visual("air.air_scooter") != 0) {
			scooterBall(level, e, q);
			loop(loops, "scooter:" + e.getId(), e, "air.scooter_loop");
		}
		int sphere = pub.visual("air.wind_sphere");
		if (sphere != 0) {
			Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0);
			shell(level, c, sphere / 100.0, Math.max(1, (int) (2 * q)), 0.02);
			loop(loops, "sphere:" + e.getId(), e, "air.sphere_loop");
		}
		if (pub.visual("air.sky_tempest") != 0) {
			Vec3 c = e.position();
			for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, ModParticles.WIND_STREAK, c.x + Math.cos(a) * 1.2, c.y - 0.2 + RANDOM.nextDouble() * 0.4,
						c.z + Math.sin(a) * 1.2, -Math.sin(a) * 0.15, -0.05, Math.cos(a) * 0.15);
			}
			loop(loops, "tempest:" + e.getId(), e, "air.v_elytra");
		}
	}

	private static void loop(Set<String> loops, String key, Entity e, String sound) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, 1f, 1f);
	}

	private static void vortexBeam(ClientLevel level, LivingEntity e, float q) {
		double range = BendingConfig.get().d("abilities.air.vortex_beam.range");
		Vec3 eye = e.getEyePosition();
		Vec3 dir = e.getLookAngle();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		double spin = (e.tickCount % 40) / 40.0 * Math.PI * 2;
		int n = Math.max(1, (int) (4 * q));
		for (int k = 0; k < n; k++) {
			double d = 1.0 + RANDOM.nextDouble() * (range - 1.0);
			double r = 0.25 + d / range * 0.9;
			double a = spin + d * 1.3 + RANDOM.nextDouble() * 0.4;
			Vec3 p = eye.add(dir.scale(d)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r)).add(0, -0.2, 0);
			Vec3 v = dir.scale(-0.35); // the air flows towards the bender
			spawn(level, k % 2 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, p.x, p.y, p.z, v.x, v.y, v.z);
		}
	}

	private static void scooterBall(ClientLevel level, LivingEntity e, float q) {
		double r = BendingConfig.get().d("abilities.air.air_scooter.ballRadius");
		// puffs flung off the surface of the 3D ball
		Vec3 c = e.position().add(0, r * 0.7, 0);
		double spin = e.tickCount * 0.9;
		int n = Math.max(1, (int) (3 * q));
		for (int k = 0; k < n; k++) {
			double a = spin + k * (Math.PI * 2 / n);
			double tilt = RANDOM.nextDouble() * Math.PI - Math.PI / 2;
			double x = Math.cos(a) * Math.cos(tilt) * r, y = Math.sin(tilt) * r, z = Math.sin(a) * Math.cos(tilt) * r;
			spawn(level, ModParticles.AIR_PUFF, c.x + x * 1.1, c.y + y * 1.1, c.z + z * 1.1, -z * 0.3, 0.01, x * 0.3);
		}
		// at speed (decision 115): wind streaks stream off behind the ball, more the faster it rolls
		double vx = e.getX() - e.xo, vz = e.getZ() - e.zo;
		double sp = Math.sqrt(vx * vx + vz * vz);
		if (sp > 0.22) {
			int streaks = Math.max(1, (int) (sp * 5 * q));
			for (int k = 0; k < streaks; k++) {
				spawn(level, ModParticles.WIND_STREAK, c.x - vx * 1.5 + (RANDOM.nextDouble() - 0.5) * r * 1.6, c.y + (RANDOM.nextDouble() - 0.5) * r * 1.4,
						c.z - vz * 1.5 + (RANDOM.nextDouble() - 0.5) * r * 1.6, -vx * 0.35, 0.01, -vz * 0.35);
			}
		}
		if (e.onGround() && sp > 0.1 && RANDOM.nextFloat() < 0.5f * q) {
			BlockState below = level.getBlockState(BlockPos.containing(e.getX(), e.getY() - 0.2, e.getZ()));
			if (!below.isAir()) {
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), e.getX(), e.getY() + 0.1, e.getZ(),
						(RANDOM.nextDouble() - 0.5) * 0.2, 0.1, (RANDOM.nextDouble() - 0.5) * 0.2);
			}
		}
	}

	/** Particles on a sphere shell, drifting along it. */
	private static void shell(ClientLevel level, Vec3 c, double r, int n, double speed) {
		for (int k = 0; k < n; k++) {
			double u = RANDOM.nextDouble() * 2 - 1, a = RANDOM.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - u * u);
			Vec3 p = new Vec3(s * Math.cos(a), u, s * Math.sin(a));
			Vec3 t = new Vec3(-p.z, 0, p.x).scale(speed + 0.03);
			spawn(level, ModParticles.AIR_PUFF, c.x + p.x * r, c.y + p.y * r, c.z + p.z * r, t.x + p.x * speed, t.y, t.z + p.z * speed);
		}
	}

	// ================================================================== effect entities

	public static void effectTick(BendingEffectEntity entity) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		if (entity.distanceToSqr(cam) > cull * cull) return;
		float q = FxPlayer.quality();
		if (entity instanceof AirProjectile p) projectileTrail(level, p, q);
		else if (entity instanceof TwisterEntity t) twister(level, t, q);
		else if (entity instanceof TailwindEntity w) tailwind(level, w, q);
	}

	private static void projectileTrail(ClientLevel level, AirProjectile p, float q) {
		Vec3 v = p.getDeltaMovement();
		Vec3 dir = v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		if (p.kind() == AirProjectile.SLICE) {
			double roll = Math.toRadians(p.roll());
			Vec3 s2 = side.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
			up = up.scale(Math.cos(roll)).subtract(side.scale(Math.sin(roll)));
			side = s2;
		}
		double half = p.size() * 0.5;
		boolean wave = p.kind() == AirProjectile.GUST;
		int n = Math.max(1, (int) ((wave ? 3 : 5) * q * Math.max(1, half)));
		for (int k = 0; k < n; k++) {
			double t = RANDOM.nextDouble() * 2 - 1;
			Vec3 pos;
			if (wave) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				pos = p.position().add(side.scale(Math.cos(a) * half * RANDOM.nextDouble())).add(up.scale(Math.sin(a) * half * RANDOM.nextDouble()));
			} else {
				// shed from the edge of the blade, trailing behind it
				pos = p.position().add(side.scale(t * half)).add(dir.scale(-(1 - t * t) * 0.4 - 0.3));
			}
			Vec3 vel = v.scale(0.15);
			spawn(level, wave || k % 2 == 0 ? ModParticles.AIR_PUFF : ModParticles.WIND_STREAK, pos.x, pos.y, pos.z, vel.x, vel.y, vel.z);
		}
	}

	private static void twister(ClientLevel level, TwisterEntity t, float q) {
		Vec3 base = t.position();
		double height = t.size();
		double spin = t.tickCount * 0.45;
		int n = Math.max(2, (int) (7 * q));
		for (int k = 0; k < n; k++) {
			double h = RANDOM.nextDouble() * height;
			double r = 0.35 + (h / height) * 1.9;
			double a = spin + h * 0.8 + RANDOM.nextDouble() * 0.6;
			double x = base.x + Math.cos(a) * r, z = base.z + Math.sin(a) * r;
			spawn(level, k % 4 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, x, base.y + h, z,
					-Math.sin(a) * 0.3, 0.05, Math.cos(a) * 0.3);
		}
		if (RANDOM.nextFloat() < 0.6f * q) {
			BlockState below = level.getBlockState(BlockPos.containing(base.x, base.y - 0.3, base.z));
			if (!below.isAir()) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), base.x + Math.cos(a) * 1.2, base.y + 0.1,
						base.z + Math.sin(a) * 1.2, -Math.sin(a) * 0.2, 0.25, Math.cos(a) * 0.2);
			}
		}
		ClientSounds.loop("twister:" + t.getId(), t, "air.twister_loop", 1f, 1f);
	}

	private static void tailwind(ClientLevel level, TailwindEntity w, float q) {
		Vec3 dir = w.windDirection();
		double r = w.size();
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		int n = Math.max(1, (int) (6 * q));
		for (int k = 0; k < n; k++) {
			// streaks near the viewer inside the zone, so the wind is visible without filling the whole area
			double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * Math.min(r, 12);
			Vec3 p = new Vec3(cam.x + Math.cos(a) * d, cam.y - 1 + RANDOM.nextDouble() * 3, cam.z + Math.sin(a) * d);
			if (p.distanceToSqr(w.position().x, p.y, w.position().z) > r * r) continue;
			spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, dir.x * 0.8, 0, dir.z * 0.8);
		}
		ClientSounds.loop("tailwind:" + w.getId(), w, "air.v_elytra", 0.8f, 0.7f);
	}

	// ================================================================== bursts from the server

	private static void burst(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(3, (int) (12 * q * Math.max(1, fx.scale())));
		for (int k = 0; k < n; k++) {
			double vx = (RANDOM.nextDouble() - 0.5) * 0.4 + fx.dx() * 0.1;
			double vy = (RANDOM.nextDouble() - 0.5) * 0.4 + fx.dy() * 0.1;
			double vz = (RANDOM.nextDouble() - 0.5) * 0.4 + fx.dz() * 0.1;
			spawn(level, ModParticles.AIR_PUFF, fx.x(), fx.y(), fx.z(), vx, vy, vz);
		}
	}

	private static void fade(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(2, (int) (5 * q));
		for (int k = 0; k < n; k++) {
			spawn(level, ModParticles.AIR_PUFF, fx.x() + (RANDOM.nextDouble() - 0.5) * fx.scale(), fx.y(),
					fx.z() + (RANDOM.nextDouble() - 0.5) * fx.scale(), fx.dx() * 0.05, 0.02, fx.dz() * 0.05);
		}
	}

	private static void stomp(ClientLevel level, Payloads.Fx fx, float q) {
		double r = fx.scale();
		Vec3 c = new Vec3(fx.x(), fx.y() + 0.15, fx.z());
		spawn(level, ModParticles.AIR_RING, c.x, c.y, c.z, 0, 0, 0);
		BenderVisualsRenderer.shockwave(c, (float) r, 10f);
		int n = Math.max(6, (int) (24 * q));
		BlockState below = level.getBlockState(BlockPos.containing(c.x, c.y - 0.5, c.z));
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			double sp = 0.15 + r * 0.08;
			spawn(level, ModParticles.AIR_PUFF, c.x, c.y, c.z, Math.cos(a) * sp, 0.02, Math.sin(a) * sp);
			if (!below.isAir() && k % 3 == 0) {
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), c.x + Math.cos(a) * 0.6, c.y, c.z + Math.sin(a) * 0.6,
						Math.cos(a) * sp, 0.2, Math.sin(a) * sp);
			}
		}
	}

	/** Spawns one particle if the per-tick budget (shared by all elements) allows it. */
	static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (budget <= 0) return;
		budget--;
		level.addParticle(type, x, y, z, vx, vy, vz);
	}
}
