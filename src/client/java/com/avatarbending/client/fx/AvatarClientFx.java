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
import com.avatarbending.client.hud.AvatarHud;
import com.avatarbending.client.render.AvatarVisuals;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Avatar State particles and sounds on the client: the burst when it begins (a light sphere, a ground shockwave,
 * sparks and the four elements thrown outwards, a flash on the screen of anyone close), the fade when it ends, the
 * aura and hum while it lasts, and the light-blue flare ("avatar.boost") the server adds to every effect of an avatar
 * in the state. Effect entities of such an avatar (gusts, fireballs, boulders, waves) also trail light-blue sparks.
 */
public final class AvatarClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private AvatarClientFx() {
	}

	public static void register() {
		FxPlayer.register("avatar.state_start", AvatarClientFx::start);
		FxPlayer.register("avatar.state_end", AvatarClientFx::end);
		FxPlayer.register("avatar.boost", AvatarClientFx::boost);
	}

	private static void start(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float radius = fx.scale();
		AvatarVisuals.burst(c, radius);
		BenderVisualsRenderer.shockwave(c.add(0, -0.85, 0), radius, 14);
		for (int k = 0; k < Math.max(16, (int) (70 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double sp = 0.35 + RANDOM.nextDouble() * 0.55;
			spawn(level, ModParticles.SPARK_BLUE, c.x, c.y, c.z, Math.cos(a) * sp, (RANDOM.nextDouble() - 0.3) * 0.35, Math.sin(a) * sp);
		}
		// a pillar of light
		for (int k = 0; k < Math.max(6, (int) (26 * q)); k++) {
			spawn(level, ModParticles.SPARK_BLUE, c.x + rnd(0.3), c.y - 0.9 + k * 0.22, c.z + rnd(0.3), 0, 0.3 + RANDOM.nextDouble() * 0.2, 0);
		}
		elements(level, c, Math.max(8, (int) (32 * q)), 0.5);
		Minecraft mc = Minecraft.getInstance();
		if (mc.player != null) {
			double d = mc.player.position().distanceTo(c);
			if (d < radius * 3) AvatarHud.flash((float) (1 - d / (radius * 3)));
		}
	}

	private static void end(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		for (int k = 0; k < Math.max(8, (int) (30 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			spawn(level, ModParticles.SPARK_BLUE, c.x + Math.cos(a) * 0.5, c.y + rnd(0.8), c.z + Math.sin(a) * 0.5,
					Math.cos(a) * 0.05, -0.05, Math.sin(a) * 0.05);
		}
		for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) {
			spawn(level, ModParticles.AIR_PUFF, c.x + rnd(0.5), c.y + rnd(0.6), c.z + rnd(0.5), 0, 0.03, 0);
		}
	}

	/** The flare on top of an effect of an avatar in the Avatar State; {@code scale} is the effect's size (0.5-4). */
	private static void boost(ClientLevel level, Payloads.Fx fx, float q) {
		float s = fx.scale();
		int n = Math.max(2, (int) ((4 + 6 * s) * q));
		for (int k = 0; k < n; k++) {
			double r = s * 0.6;
			spawn(level, ModParticles.SPARK_BLUE, fx.x() + rnd(r), fx.y() + rnd(r), fx.z() + rnd(r),
					fx.dx() * 0.15 + rnd(0.12), fx.dy() * 0.15 + rnd(0.12), fx.dz() * 0.15 + rnd(0.12));
		}
		if (RANDOM.nextFloat() < 0.5f) spawn(level, ModParticles.AIR_RING, fx.x(), fx.y(), fx.z(), 0, 0, 0);
	}

	/** Air, fire, water and earth motes thrown outwards in a ring. */
	private static void elements(ClientLevel level, Vec3 c, int n, double speed) {
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n + rnd(0.1);
			ParticleOptions type = switch (k % 4) {
				case 0 -> ModParticles.AIR_PUFF;
				case 1 -> ModParticles.FLAME;
				case 2 -> ModParticles.SPRAY;
				default -> ModParticles.DUST;
			};
			spawn(level, type, c.x, c.y, c.z, Math.cos(a) * speed, 0.05 + RANDOM.nextDouble() * 0.1, Math.sin(a) * speed);
		}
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
				if (e.distanceToSqr(cam) > cull * cull) continue;
				if (e instanceof LivingEntity le) {
					PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
					if (pub != null && pub.avatarState()) aura(level, le, q, wanted);
				} else if (e instanceof BendingEffectEntity fx && fx.ownerEntity() instanceof LivingEntity owner) {
					PublicBenderState pub = owner.getAttached(ModAttachments.PUBLIC);
					if (pub != null && pub.avatarState()) trail(level, fx, q);
				}
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void aura(ClientLevel level, LivingEntity e, float q, Set<String> loops) {
		Minecraft mc = Minecraft.getInstance();
		boolean self = e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
		for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = (self ? 0.75 : 0.45) + RANDOM.nextDouble() * 0.2;
			spawn(level, ModParticles.SPARK_BLUE, e.getX() + Math.cos(a) * r, e.getY() + RANDOM.nextDouble() * e.getBbHeight(),
					e.getZ() + Math.sin(a) * r, 0, 0.04 + RANDOM.nextDouble() * 0.04, 0);
		}
		if (RANDOM.nextFloat() < 0.25f * q) {
			spawn(level, ModParticles.AIR_PUFF, e.getX() + rnd(0.3), e.getY() + 0.05, e.getZ() + rnd(0.3), rnd(0.08), 0.01, rnd(0.08));
		}
		String key = "avatar_state:" + e.getId();
		loops.add(key);
		ClientSounds.loop(key, e, "avatar.state_loop", 1f, 1f);
	}

	private static void trail(ClientLevel level, BendingEffectEntity e, float q) {
		float s = Math.max(0.4f, Math.min(3f, e.size()));
		if (RANDOM.nextFloat() > 0.7f * q) return;
		for (int k = 0; k < 1 + (int) s; k++) {
			spawn(level, ModParticles.SPARK_BLUE, e.getX() + rnd(s * 0.5), e.getY() + e.getBbHeight() * 0.5 + rnd(s * 0.5),
					e.getZ() + rnd(s * 0.5), rnd(0.03), rnd(0.03), rnd(0.03));
		}
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
