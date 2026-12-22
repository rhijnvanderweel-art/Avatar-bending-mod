package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * The loop sounds of water's moves, and bloodbending's faint red motes. Water and ice themselves are drawn by
 * {@code client/look/game/WaterLooks} since decision 139. Sources are the same as for the other elements: bender visual
 * flags (shield, whip, barrage, charging wave, bloodbending) and effect entities (spout, wave, Icefall's water).
 */
public final class WaterClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private WaterClientFx() {
	}

	public static void register() {
		FxPlayer.register("blood.seize", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (20 * q), -0.06));
		FxPlayer.register("blood.pulse", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (6 * q), -0.03));
		FxPlayer.register("blood.release", (level, fx, q) -> motes(level, pos(fx), fx.scale(), (int) (14 * q), 0.08));
		FxPlayer.register("blood.disarm", (level, fx, q) -> {
			motes(level, pos(fx), 0.8f, (int) (12 * q), 0.06);
			AirClientFx.spawn(level, ParticleTypes.CRIT, fx.x(), fx.y(), fx.z(), 0, 0.1, 0);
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
				if (pub.visual("water.tide_shield") != 0) loop(wanted, "shield:" + e.getId(), e, "water.shield_loop", 0.8f);
				if (pub.visual("water.water_whip") != 0) loop(wanted, "whip:" + e.getId(), e, "water.whip_loop", 0.5f);
				if (pub.visual("water.frost_barrage") != 0) loop(wanted, "barrage:" + e.getId(), e, "water.barrage_loop", 0.5f);
				if (pub.visual("water.crashing_wave") != 0) loop(wanted, "gather:" + e.getId(), e, "water.gather_loop", 0.8f);
				int puppet = pub.visual("blood.puppet_master");
				if (puppet != 0) {
					loop(wanted, "blood:" + e.getId(), e, "blood.loop", 0.9f);
					Entity target = level.getEntity(puppet);
					if (target != null && RANDOM.nextFloat() < 0.6f * q) {
						AirClientFx.spawn(level, ModParticles.BLOOD_MOTE, target.getX() + rnd(target.getBbWidth()), target.getY() + RANDOM.nextDouble() * target.getBbHeight(),
								target.getZ() + rnd(target.getBbWidth()), 0, 0.01, 0);
					}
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

	/** Effect entity ticks: the spout roars, a wave rushes, Icefall's water churns. */
	public static void effectTick(BendingEffectEntity entity) {
		// what is far away spends nothing
		if (Minecraft.getInstance().level == null || FxPlayer.culled(entity)) return;
		if (entity instanceof WaterSpout s) ClientSounds.loop("spout:" + s.getId(), s, "water.spout_loop", 0.9f, 1f);
		else if (entity instanceof WaterWave w) ClientSounds.loop("wave:" + w.getId(), w, "water.wave_loop", w.big() ? 1.4f : 1f, w.big() ? 0.8f : 1f);
		else if (entity instanceof WaterBlob b) ClientSounds.loop("blob:" + b.getId(), b, "water.blob_loop", 0.7f, 1f);
	}

	// ================================================================== shapes of particles

	private static void motes(ClientLevel level, Vec3 p, float size, int n, double outward) {
		for (int k = 0; k < Math.max(3, n); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = size * (0.4 + RANDOM.nextDouble() * 0.6);
			double y = rnd(size * 0.5);
			AirClientFx.spawn(level, ModParticles.BLOOD_MOTE, p.x + Math.cos(a) * r, p.y + y, p.z + Math.sin(a) * r,
					Math.cos(a) * outward, rnd(0.02), Math.sin(a) * outward);
		}
	}

	private static Vec3 pos(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}
}
