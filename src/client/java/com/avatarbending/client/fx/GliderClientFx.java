package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/** Gliding on the wind staff, for everyone nearby: the rush of wind (louder the faster) and streaks off the wing tips. */
public final class GliderClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private GliderClientFx() {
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
				if (RANDOM.nextFloat() < 0.6f * q && !FxPlayer.culled(le)) {
					double yaw = Math.toRadians(le.getYRot());
					Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
					Vec3 mid = le.position().add(le.getLookAngle().scale(0.85)).add(0, 1.0, 0);
					for (int s = -1; s <= 1; s += 2) {
						Vec3 tip = mid.add(side.scale(1.3 * s));
						Vec3 v = le.getDeltaMovement().scale(-0.3);
						AirClientFx.spawn(level, ModParticles.WIND_STREAK, tip.x, tip.y, tip.z, v.x, v.y, v.z);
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
}
