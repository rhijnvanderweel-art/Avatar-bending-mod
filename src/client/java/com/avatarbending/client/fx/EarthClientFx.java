package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.registry.ModAttachments;

/**
 * The loop sounds of the basic earth moves: an Earth Wave rolling on, a boulder falling, the hum of a dust cloud. What
 * they look like is in {@code look/earth/} (decision 139).
 */
public final class EarthClientFx {
	private static final Set<String> liveLoops = new HashSet<>();

	private EarthClientFx() {
	}

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visual("earth.earth_wave") == 0) continue;
				String key = "earthwave:" + e.getId();
				wanted.add(key);
				ClientSounds.loop(key, e, "earth.wave_loop", 0.9f, 1f);
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	/** Effect entity ticks: a falling boulder roars, a dust cloud hums until it blows apart. */
	public static void effectTick(BendingEffectEntity entity) {
		if (Minecraft.getInstance().level == null || FxPlayer.culled(entity)) return;
		if (entity instanceof EarthBoulder b) {
			if (b.state() == EarthBoulder.FALLING) ClientSounds.loop("skycrash:" + b.getId(), b, "earth.boulder_fall", 1.2f, 1f);
		} else if (entity instanceof DustCloud c) {
			// Stomp Burst's is heard once the dust bursts out of the cracks
			String key = "dust:" + c.getId();
			if (c.dispersing() >= 0) ClientSounds.stopLoop(key);
			else if (!c.stomp()) ClientSounds.loop(key, c, "earth.dust_loop", 0.8f, 1f);
			else if (c.sprayAge(0f) >= 0f) ClientSounds.loop(key, c, "air.stomp_dust", 1f, 1f);
		}
	}
}
