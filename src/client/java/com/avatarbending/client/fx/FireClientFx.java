package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.fire.FireBow;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.FireBowVisuals;
import com.avatarbending.client.render.FireModels;
import com.avatarbending.client.render.FireVisualsRenderer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Fire and lightning particles and loop sounds on the client (the 3D flames are drawn by the renderers in
 * {@code client.render}). Like the air effects, everything comes from synced state that every client sees: benders'
 * public visual flags (Flame Stream, Inferno Blast, Flame Guard, Fire Daggers, the Fire Bow, the Fire Slam fireball, a charging
 * Lightning Strike, an open Redirect), fire projectiles, and server bursts. Blue-fire benders get the blue palette.
 */
public final class FireClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private FireClientFx() {
	}

	public static void register() {
		FxPlayer.register("fire.burst", FireClientFx::burst);
		FxPlayer.register("fire.fade", FireClientFx::fade);
		FxPlayer.register("fire.cut", FireClientFx::cut);
		FxPlayer.register("fire.explosion", FireClientFx::explosion);
		FxPlayer.register("fire.gather", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			for (int k = 0; k < Math.max(4, (int) (14 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, flame(blue), fx.x() + Math.cos(a) * 0.9, fx.y() + (RANDOM.nextDouble() - 0.5) * 0.6, fx.z() + Math.sin(a) * 0.9,
						-Math.cos(a) * 0.12, 0.02, -Math.sin(a) * 0.12);
			}
		});
		FxPlayer.register("fire.guard_block", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			for (int k = 0; k < Math.max(6, (int) (20 * q)); k++) {
				Vec3 v = new Vec3(fx.dx(), fx.dy(), fx.dz()).scale(0.15).add(rnd(0.25), rnd(0.25), rnd(0.25));
				spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
			}
		});
		FxPlayer.register("fire.dagger_swing", FireClientFx::daggerSwing);
		// Fire Bow (decision 121): the shot, where it stopped, the bow forming and being put away
		FxPlayer.register("fire.bow_beam", FireClientFx::bowBeam);
		FxPlayer.register("fire.bow_impact", FireClientFx::bowImpact);
		FxPlayer.register("fire.bow_form", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			Vec3 c = new Vec3(fx.x(), fx.y() + 1.2, fx.z());
			for (int k = 0; k < Math.max(6, (int) (16 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				Vec3 p = c.add(Math.cos(a) * 0.7, rnd(0.6), Math.sin(a) * 0.7);
				spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), p.x, p.y, p.z, (c.x - p.x) * 0.12, 0.02, (c.z - p.z) * 0.12);
			}
		});
		FxPlayer.register("fire.bow_off", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			for (int k = 0; k < Math.max(5, (int) (14 * q)); k++) {
				spawn(level, k % 3 == 0 ? ModParticles.SMOKE : spark(blue), fx.x() + rnd(0.5), fx.y() + 1.0 + rnd(0.5), fx.z() + rnd(0.5),
						rnd(0.12), 0.05 + RANDOM.nextDouble() * 0.06, rnd(0.12));
			}
		});
		FxPlayer.register("lightning.bolt", FireClientFx::bolt);
		FxPlayer.register("lightning.redirect", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(6, (int) (24 * q)); k++) {
				double a = k * 0.5;
				spawn(level, spark(blue), fx.x() + Math.cos(a) * 0.7, fx.y() + (k % 8 - 4) * 0.15, fx.z() + Math.sin(a) * 0.7,
						-Math.sin(a) * 0.2, 0.02, Math.cos(a) * 0.2);
			}
		});
		FxPlayer.register("lightning.fizzle", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) {
				spawn(level, spark(blue), fx.x(), fx.y(), fx.z(), rnd(0.15), rnd(0.15), rnd(0.15));
			}
			spawn(level, ModParticles.SMOKE, fx.x(), fx.y(), fx.z(), 0, 0.02, 0);
		});
		FxPlayer.register("lightning.stunned", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(6, (int) (18 * q)); k++) {
				spawn(level, spark(blue), fx.x() + rnd(0.5), fx.y() + rnd(0.8), fx.z() + rnd(0.5), rnd(0.1), rnd(0.1), rnd(0.1));
			}
		});
	}

	// ================================================================== per tick (after AirClientFx reset the budget)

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
				if (pub != null) FireBowVisuals.track(le, pub);
				if (pub == null || pub.visuals().isEmpty()) continue;
				benderVisuals(level, le, pub, q, wanted);
			}
		}
		if (level != null && level.getGameTime() % 20 == 0) {
			FireBowVisuals.prune(level);
			com.avatarbending.client.render.DaggerVisuals.prune(level);
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void benderVisuals(ClientLevel level, LivingEntity e, PublicBenderState pub, float q, Set<String> loops) {
		boolean blue = pub.blueFire();
		if (pub.visual("fire.flame_stream") != 0) {
			cone(level, e, blue, 7.5, 1.5, Math.max(2, (int) (6 * q)), 0.55);
			loop(loops, "stream:" + e.getId(), e, "fire.stream_loop", 1f, 1f);
		}
		int inferno = pub.visual("fire.inferno_blast");
		if (inferno != 0) {
			boolean huge = inferno == 2;
			cone(level, e, blue, huge ? 40 : 14, huge ? 10 : 3, Math.max(3, (int) ((huge ? 22 : 12) * q)), huge ? 1.6 : 0.9);
			loop(loops, "inferno:" + e.getId(), e, "fire.inferno_loop", huge ? 1.4f : 1f, huge ? 0.75f : 1f);
		}
		if (pub.visual("fire.flame_guard") != 0) {
			Vec3 c = e.getEyePosition().add(e.getLookAngle().scale(0.8)).add(0, -0.35, 0);
			for (int k = 0; k < Math.max(2, (int) (7 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				Vec3 p = c.add(perp(e.getLookAngle(), a).scale(0.75));
				spawn(level, flame(blue), p.x, p.y, p.z, rnd(0.02), 0.03, rnd(0.02));
			}
		}
		int bow = pub.visual(FireBowVisuals.ID);
		if (bow != 0) {
			// embers drift off the bow; while a new arrow forms, flames spiral into the right palm
			if (RANDOM.nextFloat() < 0.6f * q) {
				Vec3 h = hand(e, -1);
				spawn(level, RANDOM.nextFloat() < 0.5f ? ember(blue) : flame(blue), h.x + rnd(0.1), h.y + rnd(0.6), h.z + rnd(0.1), 0, 0.02, 0);
			}
			if (bow == FireBow.RELOADING) {
				Vec3 palm = hand(e, 1).add(0, -0.3, 0);
				for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					Vec3 p = palm.add(Math.cos(a) * 0.45, rnd(0.25), Math.sin(a) * 0.45);
					Vec3 in = palm.subtract(p).scale(0.16);
					spawn(level, k % 2 == 0 ? flame(blue) : ember(blue), p.x, p.y, p.z, in.x - in.z * 0.6, in.y + 0.01, in.z + in.x * 0.6);
				}
			}
			if (bow == FireBow.DRAWING && RANDOM.nextFloat() < 0.5f * q) {
				Vec3 h = hand(e, 1);
				spawn(level, spark(blue), h.x + rnd(0.1), h.y + rnd(0.1), h.z + rnd(0.1), rnd(0.02), 0.03, rnd(0.02));
			}
		}
		if (pub.visual("fire.fire_daggers") != 0) {
			for (int side = -1; side <= 1; side += 2) {
				if (RANDOM.nextFloat() < 0.5f * q) {
					Vec3 h = hand(e, side);
					spawn(level, RANDOM.nextFloat() < 0.4f ? ember(blue) : flame(blue), h.x + rnd(0.08), h.y, h.z + rnd(0.08), 0, 0.02, 0);
				}
			}
			loop(loops, "daggers:" + e.getId(), e, "fire.daggers_loop", 0.6f, 1f);
		}
		if (pub.visual("fire.fire_slam") != 0) {
			Vec3 c = e.position().add(0, e.getBbHeight() + 0.7, 0);
			for (int k = 0; k < Math.max(2, (int) (8 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, flame(blue), c.x + Math.cos(a) * 0.6, c.y + rnd(0.3), c.z + Math.sin(a) * 0.6,
						-Math.sin(a) * 0.1, 0.03, Math.cos(a) * 0.1);
			}
		}
		if (pub.visual("lightning.lightning_strike") != 0) {
			for (int side = -1; side <= 1; side += 2) {
				Vec3 h = hand(e, side);
				for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
					spawn(level, spark(blue), h.x + rnd(0.25), h.y + rnd(0.25), h.z + rnd(0.25), rnd(0.05), rnd(0.05), rnd(0.05));
				}
			}
			loop(loops, "charge:" + e.getId(), e, "lightning.charge_loop", 0.8f, 1f);
		}
		if (pub.visual("lightning.redirect") != 0) {
			Vec3 c = e.position().add(0, e.getBbHeight() * 0.6, 0);
			double a = e.tickCount * 0.9;
			for (int k = 0; k < Math.max(1, (int) (4 * q)); k++) {
				double b = a + k * Math.PI / 2;
				spawn(level, spark(blue), c.x + Math.cos(b) * 0.6, c.y + Math.sin(a * 0.7 + k) * 0.5, c.z + Math.sin(b) * 0.6, 0, 0, 0);
			}
		}
	}

	/** Flames flowing out of the fists along the aim, spreading into a cone, with embers and some smoke. */
	private static void cone(ClientLevel level, LivingEntity e, boolean blue, double range, double radius, int n, double speedScale) {
		Vec3 dir = e.getLookAngle();
		for (int k = 0; k < n; k++) {
			Vec3 from = hand(e, k % 2 == 0 ? 1 : -1);
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double spread = radius / range * Math.sqrt(RANDOM.nextDouble());
			Vec3 d = dir.add(perp(dir, a).scale(spread)).normalize();
			double speed = (0.5 + RANDOM.nextDouble() * 0.4) * speedScale * (range / 8);
			ParticleOptions type = k % 5 == 0 ? ember(blue) : flame(blue);
			Vec3 v = d.scale(speed);
			spawn(level, type, from.x, from.y, from.z, v.x, v.y, v.z);
		}
		if (RANDOM.nextFloat() < 0.3f) {
			Vec3 end = e.getEyePosition().add(dir.scale(range * 0.8));
			spawn(level, ModParticles.SMOKE, end.x + rnd(radius * 0.5), end.y, end.z + rnd(radius * 0.5), 0, 0.03, 0);
		}
	}

	private static void loop(Set<String> loops, String key, Entity e, String sound, float volume, float pitch) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, volume, pitch);
	}

	// ================================================================== fire projectiles

	public static void effectTick(FireProjectile p) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		if (p.distanceToSqr(cam) > cull * cull) return;
		float q = FxPlayer.quality();
		boolean blue = FireModels.isBlue(p.color());
		Vec3 v = p.getDeltaMovement();
		Vec3 dir = v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
		Vec3 back = v.scale(-0.12);
		switch (p.kind()) {
			case FireProjectile.CRESCENT -> {
				Vec3 side = dir.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
				double half = p.size() * 0.5;
				for (int k = 0; k < Math.max(2, (int) (8 * q)); k++) {
					double t = RANDOM.nextDouble() * 2 - 1;
					Vec3 pos = p.position().add(side.scale(t * half)).add(dir.scale(-(1 - t * t) * 0.3));
					spawn(level, k % 4 == 0 ? ember(blue) : flame(blue), pos.x, pos.y, pos.z, back.x, back.y + 0.02, back.z);
				}
			}
			default -> {
				double r = p.size() * (p.kind() == FireProjectile.SLAM ? 0.7 : 0.5);
				for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
					spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), p.getX() + rnd(r), p.getY() + rnd(r), p.getZ() + rnd(r),
							back.x + rnd(0.03), back.y + rnd(0.03), back.z + rnd(0.03));
				}
				if (RANDOM.nextFloat() < 0.35f * q) spawn(level, ModParticles.SMOKE, p.getX(), p.getY(), p.getZ(), back.x, 0.01, back.z);
			}
		}
		if (p.tickCount == 1) ClientSounds.loop("firep:" + p.getId(), p, "fire.projectile_loop", 0.7f, 1f);
	}

	// ================================================================== bursts from the server

	private static void burst(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		int n = Math.max(4, (int) (16 * q * Math.max(1, fx.scale())));
		for (int k = 0; k < n; k++) {
			double vx = rnd(0.25) + fx.dx() * 0.05, vy = rnd(0.25) + 0.05, vz = rnd(0.25) + fx.dz() * 0.05;
			spawn(level, k % 4 == 0 ? ember(blue) : flame(blue), fx.x(), fx.y(), fx.z(), vx, vy, vz);
		}
		for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) spawn(level, ModParticles.SMOKE, fx.x(), fx.y(), fx.z(), rnd(0.05), 0.04, rnd(0.05));
	}

	private static void fade(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		for (int k = 0; k < Math.max(2, (int) (6 * q * fx.scale())); k++) {
			spawn(level, k % 2 == 0 ? ModParticles.SMOKE : ember(blue), fx.x() + rnd(fx.scale() * 0.5), fx.y() + rnd(0.3),
					fx.z() + rnd(fx.scale() * 0.5), fx.dx() * 0.05, 0.03, fx.dz() * 0.05);
		}
	}

	private static void cut(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
			spawn(level, k % 2 == 0 ? ember(blue) : ModParticles.SMOKE, fx.x() + rnd(0.4), fx.y() + rnd(0.4), fx.z() + rnd(0.4),
					rnd(0.08), 0.06, rnd(0.08));
		}
	}

	private static void explosion(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		double r = fx.scale();
		Vec3 c = new Vec3(fx.x(), fx.y() + 0.2, fx.z());
		FireVisualsRenderer.fireShockwave(c, (float) r * 1.3f, 9f, blue);
		FireVisualsRenderer.fireball(c, (float) r * 0.9f, 7f, blue);
		int n = Math.max(12, (int) (60 * q));
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, u = RANDOM.nextDouble();
			double sp = 0.15 + RANDOM.nextDouble() * 0.25 * r / 3;
			Vec3 v = new Vec3(Math.cos(a) * sp, 0.05 + u * 0.35, Math.sin(a) * sp);
			spawn(level, k % 5 == 0 ? ember(blue) : flame(blue), c.x, c.y, c.z, v.x, v.y, v.z);
		}
		for (int k = 0; k < Math.max(4, (int) (14 * q)); k++) {
			spawn(level, ModParticles.SMOKE, c.x + rnd(r * 0.6), c.y + RANDOM.nextDouble() * r * 0.5, c.z + rnd(r * 0.6), rnd(0.04), 0.06, rnd(0.04));
		}
	}

	/**
	 * A Fire Daggers strike (decision 125; the scale is the strike: 0 lead stab, 1 lunge, 2 plunge, 3 the finisher's
	 * double thrust, 4 its rip): fire thrown along the blade's path. Stabs shoot a short spear of flame and sparks
	 * straight ahead, the plunge a streak from above down into the target, the rip two fans tearing out to the sides.
	 */
	private static void daggerSwing(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
		int index = Math.round(fx.scale());
		// the particle count follows the quality setting; the reach of the streak does not
		int count = Math.max(5, (int) (14 * q));
		if (index == 4) {
			for (int side = -1; side <= 1; side += 2) {
				for (int k = 0; k < count; k++) {
					double t = k / (double) (count - 1);
					Vec3 out = rotateY(dir, side * (0.25 + 1.15 * t));
					Vec3 p = at.add(out.scale(1.3));
					spawn(level, k % 3 == 0 ? spark(blue) : flame(blue), p.x, p.y + rnd(0.1), p.z, out.x * 0.22, 0.03, out.z * 0.22);
				}
			}
			return;
		}
		double reach = index == 0 ? 1.7 : index == 2 ? 1.5 : 2.4;
		for (int k = 0; k < count; k++) {
			double t = k / (double) (count - 1);
			Vec3 p = at.add(dir.scale(t * reach));
			// the plunge comes down from over the head
			if (index == 2) p = p.add(0, (1 - t) * 1.2, 0);
			double speed = 0.12 + 0.2 * t;
			spawn(level, k % 3 == 0 ? ember(blue) : k % 3 == 1 ? spark(blue) : flame(blue), p.x + rnd(0.05), p.y + rnd(0.05), p.z + rnd(0.05),
					dir.x * speed, dir.y * speed - (index == 2 ? 0.1 : 0), dir.z * speed);
		}
		if (index == 3) {
			// both blades: a second spear beside the first
			Vec3 side = rotateY(dir, Math.PI / 2).scale(0.35);
			for (int k = 0; k < count; k++) {
				double t = k / (double) (count - 1);
				Vec3 p = at.add(dir.scale(t * reach)).add(side.scale(k % 2 == 0 ? 1 : -1));
				spawn(level, k % 2 == 0 ? spark(blue) : flame(blue), p.x, p.y, p.z, dir.x * 0.3, dir.y * 0.3, dir.z * 0.3);
			}
		}
	}

	private static void bolt(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = isBlueLightning(fx.color());
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 delta = new Vec3(fx.dx(), fx.dy(), fx.dz());
		FireVisualsRenderer.bolt(from, from.add(delta), fx.seed(), fx.color(), 6f);
		Vec3 end = from.add(delta);
		for (int k = 0; k < Math.max(6, (int) (22 * q)); k++) {
			spawn(level, spark(blue), end.x, end.y, end.z, rnd(0.35), rnd(0.35) + 0.1, rnd(0.35));
		}
		for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
			Vec3 p = from.add(delta.scale(RANDOM.nextDouble()));
			spawn(level, spark(blue), p.x, p.y, p.z, rnd(0.1), rnd(0.1), rnd(0.1));
		}
		spawn(level, ModParticles.SMOKE, end.x, end.y, end.z, 0, 0.03, 0);
	}

	/** The Fire Bow's shot: the beam (drawn by FireBowVisuals), flames and embers along it, sparks off the bow. */
	private static void bowBeam(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 span = new Vec3(fx.dx(), fx.dy(), fx.dz());
		FireBowVisuals.beam(from, span, fx.scale(), blue);
		double len = span.length();
		if (len < 1e-3) return;
		Vec3 dir = span.scale(1 / len);
		int n = (int) Math.max(4, len * 1.4 * q);
		for (int k = 0; k < n; k++) {
			Vec3 p = from.add(span.scale(RANDOM.nextDouble()));
			spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), p.x + rnd(0.1), p.y + rnd(0.1), p.z + rnd(0.1), rnd(0.012),
					0.015 + RANDOM.nextDouble() * 0.03, rnd(0.012));
		}
		for (int k = 0; k < Math.max(4, (int) (10 * q)); k++) {
			spawn(level, spark(blue), from.x, from.y, from.z, dir.x * 0.35 + rnd(0.12), dir.y * 0.35 + rnd(0.12), dir.z * 0.35 + rnd(0.12));
		}
	}

	/** Where the beam met a block: a splash of sparks and flame thrown back off the surface, and smoke. */
	private static void bowImpact(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 back = new Vec3(fx.dx(), fx.dy(), fx.dz());
		int n = Math.max(6, (int) (20 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			Vec3 v = back.scale(0.12 + RANDOM.nextDouble() * 0.2).add(rnd(0.18), rnd(0.18) + 0.05, rnd(0.18));
			spawn(level, k % 3 == 0 ? spark(blue) : k % 3 == 1 ? flame(blue) : ember(blue), fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
		}
		for (int k = 0; k < Math.max(2, (int) (5 * q)); k++) {
			spawn(level, ModParticles.SMOKE, fx.x() + rnd(0.3), fx.y() + rnd(0.3), fx.z() + rnd(0.3), back.x * 0.03, 0.05, back.z * 0.03);
		}
	}

	// ================================================================== helpers

	private static ParticleOptions flame(boolean blue) {
		return blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME;
	}

	private static ParticleOptions ember(boolean blue) {
		return blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER;
	}

	private static ParticleOptions spark(boolean blue) {
		return blue ? ModParticles.SPARK_BLUE : ModParticles.SPARK;
	}

	/** Blue-fire benders' lightning is blue-violet ({@code FireCombat.LIGHTNING_BLUE}). */
	public static boolean isBlueLightning(int rgb) {
		return (rgb & 0xFFFFFF) == 0x7A6CFF;
	}

	/** Approximate fist position of an entity (side 1 = right, -1 = left), in front of the chest. */
	static Vec3 hand(LivingEntity e, int side) {
		double yaw = Math.toRadians(e.yBodyRot);
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		return e.getEyePosition().add(e.getLookAngle().scale(0.55)).add(right.scale(0.32 * side)).add(0, -0.35, 0);
	}

	/** A unit vector perpendicular to {@code dir}, at angle {@code a} around it. */
	private static Vec3 perp(Vec3 dir, double a) {
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		return side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
	}

	private static Vec3 rotateY(Vec3 v, double a) {
		double c = Math.cos(a), s = Math.sin(a);
		return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
