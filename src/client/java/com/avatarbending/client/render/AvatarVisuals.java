package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;

/**
 * The Avatar State around its avatar, in world space (so it also shows in first person): the four elements as small
 * orbs circling the body (a wind ball, a fireball, a water drop and a stone), a slowly turning ring of light-blue
 * light at the waist, and, when the state begins, a sphere of light that bursts outwards with the shockwave.
 */
public final class AvatarVisuals {
	private static final int GLOW = 0x7FD4FF;
	private static final List<Burst> BURSTS = new ArrayList<>();

	private AvatarVisuals() {
	}

	private record Burst(Vec3 pos, float radius, long start) {
	}

	/** Client: the light sphere of the Avatar State's start, growing to {@code radius} blocks. */
	public static void burst(Vec3 pos, float radius) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (BURSTS.size() > 8) BURSTS.remove(0);
		BURSTS.add(new Burst(pos, radius, level.getGameTime()));
	}

	public static void clear() {
		BURSTS.clear();
	}

	public static void bender(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt,
			boolean self) {
		if (!pub.avatarState()) return;
		float age = e.tickCount + pt;
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ())).subtract(cam);
		// in first person the orbs circle lower and wider, below the view
		float orbitY = e.getBbHeight() * (self ? 0.32f : 0.55f);
		float orbitR = self ? 1.15f : 0.85f;
		for (int k = 0; k < 4; k++) {
			double a = age * 0.09 + k * Math.PI / 2;
			float bob = 0.12f * (float) Math.sin(age * 0.13f + k * 1.7f);
			pose.pushPose();
			pose.translate(at.x + Math.cos(a) * orbitR, at.y + orbitY + bob, at.z + Math.sin(a) * orbitR);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 7f % 360f));
			orb(pose, collector, k, age);
			pose.popPose();
		}
		// the ring of light at the waist
		pose.pushPose();
		pose.translate(at.x, at.y + e.getBbHeight() * 0.42f, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-age * 4f % 360f));
		float s = (self ? 1.5f : 1.25f) / 0.5f;
		pose.scale(s, 0.35f, s);
		FireModels.glow(collector, WindModels.ring(), state(age), pose, WindModels.WIND_TEXTURE, GLOW, 0.45f + 0.1f * (float) Math.sin(age * 0.2f));
		pose.popPose();
	}

	/** One element orb: 0 air, 1 fire, 2 water, 3 earth. */
	private static void orb(PoseStack pose, SubmitNodeCollector collector, int element, float age) {
		EntityRenderState st = state(age + element * 11);
		switch (element) {
			case 0 -> {
				pose.scale(0.28f, 0.28f, 0.28f);
				WindModels.submit(collector, WindModels.ball(), st, pose, 0xE6FFFFFF);
			}
			case 1 -> {
				pose.scale(0.26f, 0.26f, 0.26f);
				FireModels.fire(collector, WindModels.ball(), st, pose, false, 0xF5FFFFFF);
				pose.scale(1.5f, 1.5f, 1.5f);
				FireModels.glow(collector, WindModels.ball(), st, pose, FireModels.FIRE, FireModels.glowColor(false), 0.5f);
			}
			case 2 -> {
				pose.scale(0.3f, 0.3f, 0.3f);
				WaterModels.water(collector, WaterModels.blob(), st, pose, WindModels.FULL_BRIGHT, 0xE0FFFFFF);
			}
			default -> {
				WindModels.rotate(pose, Axis.XP.rotationDegrees(age * 5f % 360f));
				pose.scale(0.3f, 0.3f, 0.3f);
				EarthModels.rock(collector, EarthModels.chunk(), st, pose, WindModels.FULL_BRIGHT);
			}
		}
	}

	public static void transients(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Iterator<Burst> it = BURSTS.iterator();
		while (it.hasNext()) {
			Burst b = it.next();
			float f = (float) ((now - b.start) / 12.0);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float ease = 1f - (1f - f) * (1f - f);
			Vec3 rel = b.pos.subtract(cam);
			pose.pushPose();
			pose.translate(rel.x, rel.y, rel.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (now * 6.0 % 360.0)));
			float s = (0.5f + ease * (b.radius - 0.5f)) * 2f;
			pose.scale(s, s * 0.8f, s);
			FireModels.glow(collector, WindModels.ball(), state((float) (now % 24000.0)), pose, WindModels.WIND_TEXTURE, GLOW, 0.9f * (1f - f));
			pose.popPose();
		}
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
