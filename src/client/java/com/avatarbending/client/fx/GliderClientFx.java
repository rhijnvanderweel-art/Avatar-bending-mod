package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.air.GliderFlight;
import com.avatarbending.client.render.GliderVisuals;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Gliding on the wind staff, for everyone nearby: the rush of wind (louder the faster), streaks trailing off the open
 * glider's wing tips like contrails, and, the faster it flies, streaks of air rushing past the flyer. A charged boost
 * (decision 121) bursts a ring of air off the glider and leaves a long wake; on the flyer's own screen it also kicks
 * the view (GliderFlight).
 */
public final class GliderClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private GliderClientFx() {
	}

	public static void register() {
		FxPlayer.register("air.glider_charged", (level, fx, q) -> {
			Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
			Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
			if (dir.lengthSqr() < 1e-6) dir = new Vec3(0, 0, 1);
			dir = dir.normalize();
			Vec3 side = dir.cross(new Vec3(0, 1, 0));
			if (side.lengthSqr() < 1e-6) side = new Vec3(1, 0, 0);
			side = side.normalize();
			Vec3 up = side.cross(dir).normalize();
			// a ring of air thrown out round the glider, and a wake left behind
			int n = Math.max(10, (int) (28 * q));
			for (int k = 0; k < n; k++) {
				double a = Math.PI * 2 * k / n;
				Vec3 out = side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
				Vec3 p = at.add(out.scale(0.8));
				Vec3 v = out.scale(0.35 * fx.scale()).subtract(dir.scale(0.25));
				AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.AIR_PUFF : ModParticles.WIND_STREAK, p.x, p.y, p.z, v.x, v.y, v.z);
			}
			for (int k = 0; k < Math.max(6, (int) (16 * q)); k++) {
				Vec3 p = at.subtract(dir.scale(RANDOM.nextDouble() * 3.0)).add(rnd(0.4), rnd(0.4), rnd(0.4));
				Vec3 v = dir.scale(-0.4 - RANDOM.nextDouble() * 0.3);
				AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, v.x, v.y, v.z);
			}
			AirClientFx.spawn(level, ModParticles.AIR_RING, at.x, at.y, at.z, dir.x * 0.1, dir.y * 0.1, dir.z * 0.1);
			LocalPlayer me = Minecraft.getInstance().player;
			if (me != null && me.position().distanceToSqr(at) < 9.0) GliderFlight.kick(0.6f + 0.4f * Math.min(1f, fx.scale() - 0.6f));
		});
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			float q = FxPlayer.quality();
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || !le.isFallFlying()) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visual(WindStaffItem.GLIDE_VISUAL) == 0) continue;
				double speed = le.getDeltaMovement().length();
				String key = "glide:" + e.getId();
				wanted.add(key);
				ClientSounds.loop(key, le, "item.staff_glide_loop", (float) Math.min(1.0, 0.35 + speed), (float) (0.9 + Math.min(0.4, speed * 0.3)));
				if (FxPlayer.culled(le)) continue;
				// contrails off both wing tips, thicker the faster
				Vec3[] tips = GliderVisuals.wingTips(le, 1f);
				Vec3 v = le.getDeltaMovement().scale(-0.25);
				int per = speed > 0.9 ? 2 : 1;
				for (Vec3 tip : tips) {
					for (int k = 0; k < per; k++) {
						if (RANDOM.nextFloat() < 0.75f * q) AirClientFx.spawn(level, ModParticles.WIND_STREAK, tip.x, tip.y, tip.z, v.x, v.y, v.z);
					}
				}
				// fast: air rushing past the flyer
				if (speed > 1.0 && RANDOM.nextFloat() < Math.min(1.0, (speed - 1.0) * 0.8) * q) {
					Vec3 dir = le.getDeltaMovement().normalize();
					Vec3 p = le.position().add(0, 0.6, 0).add(dir.scale(3.0 + RANDOM.nextDouble() * 2)).add(rnd(1.6), rnd(1.2), rnd(1.6));
					Vec3 w = dir.scale(-speed * 0.9);
					AirClientFx.spawn(level, ModParticles.WIND_STREAK, p.x, p.y, p.z, w.x, w.y, w.z);
				}
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}
}
