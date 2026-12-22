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
import com.avatarbending.client.render.Vfx;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.TwisterEntity;
import com.avatarbending.registry.ModAttachments;

/**
 * Air's loop sounds on the client (Vortex Beam, Air Scooter, Wind Sphere and Sky Tempest follow the bender's public visual
 * flags, the Twister its entity; a loop stops with what it belongs to), and the budget of vanilla particles every element
 * shares ({@link #spawn}). What air looks like is drawn by {@code client.look.game.AirLooks} (decision 139).
 */
public final class AirClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static int budget;
	private static final Set<String> liveLoops = new HashSet<>();

	private AirClientFx() {
	}

	// ================================================================== the sprites wind is made of (decision 128)

	/** A curl of wind that opens up and fades. */
	public static Vfx.Sprite wisp(Vec3 at, float size, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.WISP, at, life).size(size, 1.9f).drag(0.9f, 0f).alpha(alpha).fade(0.12f, 0.4f)
				.spin(RANDOM.nextFloat() * 6.283f, (RANDOM.nextBoolean() ? 1 : -1) * (0.12f + RANDOM.nextFloat() * 0.15f));
	}

	/** A streak of wind flying along {@code vel}, longer the faster it goes. */
	public static Vfx.Sprite streak(Vec3 at, Vec3 vel, float width, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.STREAK, at, life).vel(vel).size(width, 1f).stretch(2.2f).drag(0.92f, 0f).alpha(alpha).fade(0.1f, 0.45f);
	}

	/** A shock ring racing out across {@code normal}: from {@code size} to {@code size * grow} in {@code life} ticks. */
	public static Vfx.Sprite ring(Vec3 at, Vec3 normal, float size, float grow, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.RING, at, life).normal(normal).size(size, grow).alpha(alpha).fade(0f, 0.3f).spin(RANDOM.nextFloat() * 6.283f, 0.05f);
	}

	// ================================================================== per tick

	/** Called once per client tick before entities tick: resets the particle budget and follows bender visuals. */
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
				benderVisuals(le, pub, wanted);
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void benderVisuals(LivingEntity e, PublicBenderState pub, Set<String> loops) {
		if (pub.visual("air.vortex_beam") != 0) loop(loops, "vortex:" + e.getId(), e, "air.vortex_loop");
		if (pub.visual("air.air_scooter") != 0) loop(loops, "scooter:" + e.getId(), e, "air.scooter_loop");
		if (pub.visual("air.wind_sphere") != 0) loop(loops, "sphere:" + e.getId(), e, "air.sphere_loop");
		if (pub.visual("air.sky_tempest") != 0) loop(loops, "tempest:" + e.getId(), e, "air.v_elytra");
	}

	private static void loop(Set<String> loops, String key, Entity e, String sound) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, 1f, 1f);
	}

	// ================================================================== effect entities

	public static void effectTick(BendingEffectEntity entity) {
		if (entity instanceof TwisterEntity t && !FxPlayer.culled(t)) ClientSounds.loop("twister:" + t.getId(), t, "air.twister_loop", 1f, 1f);
	}

	/** Spawns one particle if the per-tick budget (shared by all elements) allows it. */
	static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (budget <= 0) return;
		budget--;
		level.addParticle(type, x, y, z, vx, vy, vz);
	}
}
