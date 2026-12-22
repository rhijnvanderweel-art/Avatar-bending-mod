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

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.DaggerVisuals;
import com.avatarbending.client.render.FireBowVisuals;
import com.avatarbending.client.render.FireVisualsRenderer;
import com.avatarbending.client.render.Vfx;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Lightning's effects on the client, and the sounds of the fire moves that go on while a bender holds them (Flame
 * Stream, Inferno Blast, the Fire Daggers, a fireball in flight). Everything comes from synced state that every client
 * sees: benders' public visual flags, fire projectiles and server bursts. Also keeps the clocks of the Fire Bow and the
 * Fire Daggers. The fire itself is drawn by the looks (decision 139, {@code FireLooks}).
 */
public final class FireClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();
	/** Fire's colours: the glow round it, its white-hot heart, what a flame cools to, embers new and old, its smoke. */
	public static final int GLOW = 0xFF7A1E, GLOW_BLUE = 0x3F7CFF;
	public static final int HOT = 0xFFF0C8, HOT_BLUE = 0xDCF2FF;
	private static final int COOL = 0xFF7448, COOL_BLUE = 0x6A82FF;
	private static final int EMBER_NEW = 0xFFE29A, EMBER_NEW_BLUE = 0xCDEBFF;
	private static final int EMBER_OLD = 0xFF4610, EMBER_OLD_BLUE = 0x3060FF;
	private static final int SMOKE_NEW = 0x2B2826, SMOKE_OLD = 0x5C5854;

	private FireClientFx() {
	}

	public static void register() {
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

	// ================================================================== the sprites fire is made of (decision 128)

	/** A licking flame of half width {@code size}: it grows by {@code grow}, rises a little and cools from white-hot. */
	public static Vfx.Sprite fireSprite(boolean blue, Vec3 at, float size, float grow, int life) {
		return Vfx.spawn(Vfx.Kind.flame(blue), at, life).size(size, grow).aspect(1.3f).drag(0.9f, 0.01f).color(0xFFFFFF, blue ? COOL_BLUE : COOL)
				.fade(0.06f, 0.45f).spin(RANDOM.nextFloat() * 6.283f, 0.35f);
	}

	/** Dark smoke rolling up and spreading; {@code alpha} its thickness. */
	public static Vfx.Sprite smokeSprite(boolean blue, Vec3 at, float size, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.SMOKE, at, life).size(size, 2.8f).drag(0.92f, 0.005f).color(blue ? 0x282A30 : SMOKE_NEW, blue ? 0x585C66 : SMOKE_OLD)
				.alpha(alpha).fade(0.18f, 0.35f).spin(RANDOM.nextFloat() * 6.283f, (RANDOM.nextFloat() - 0.5f) * 0.08f);
	}

	/** An ember: a streak of light flying off and slowly falling, cooling to red. */
	public static Vfx.Sprite emberSprite(boolean blue, Vec3 at, Vec3 vel, int life) {
		return Vfx.spawn(Vfx.Kind.SPARK, at, life).vel(vel).size(0.028f + RANDOM.nextFloat() * 0.025f, 0.7f).stretch(1.6f).drag(0.93f, -0.006f)
				.color(blue ? EMBER_NEW_BLUE : EMBER_NEW, blue ? EMBER_OLD_BLUE : EMBER_OLD).fade(0f, 0.4f);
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
			DaggerVisuals.prune(level);
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	/** True if {@code e} is the camera in first person (its own flames must not fill the view). */
	static boolean self(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
	}

	private static void benderVisuals(ClientLevel level, LivingEntity e, PublicBenderState pub, float q, Set<String> loops) {
		boolean blue = pub.blueFire();
		// the fire itself is drawn by the looks (decision 139); here only its sounds
		if (pub.visual("fire.flame_stream") != 0) loop(loops, "stream:" + e.getId(), e, "fire.stream_loop", 1f, 1f);
		int inferno = pub.visual("fire.inferno_blast");
		if (inferno != 0) {
			boolean huge = inferno == 2;
			loop(loops, "inferno:" + e.getId(), e, "fire.inferno_loop", huge ? 1.4f : 1f, huge ? 0.75f : 1f);
		}
		if (pub.visual("fire.fire_daggers") != 0) loop(loops, "daggers:" + e.getId(), e, "fire.daggers_loop", 0.6f, 1f);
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

	private static void loop(Set<String> loops, String key, Entity e, String sound, float volume, float pitch) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, volume, pitch);
	}

	/** A fireball in flight: its roar (its look is {@code FireLooks}'). */
	public static void effectTick(FireProjectile p) {
		if (p.tickCount == 1 && !FxPlayer.culled(p)) ClientSounds.loop("firep:" + p.getId(), p, "fire.projectile_loop", 0.7f, 1f);
	}

	// ================================================================== bursts from the server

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

	// ================================================================== helpers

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

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
