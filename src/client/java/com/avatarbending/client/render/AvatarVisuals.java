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
 * The Avatar State around its avatar, in world space (so it also shows in first person): when the state begins, a
 * sphere of light that bursts outwards with the shockwave, and for the first 20 seconds the four elements around the
 * avatar ({@link #intro}). After that only the glowing eyes and the aura particles show (decision 112: the element
 * orbs and the ring of light that used to circle the avatar for the whole state are gone).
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
		if (pub.visual(com.avatarbending.ability.avatar.AvatarState.INTRO_VISUAL) != 0) intro(pose, collector, e, at, age, self);
	}

	/**
	 * The opening of the Avatar State (decisions 110, 112), as in the classic picture: a great bubble of air around the
	 * avatar, a ring of water circling them on a steep slant, a ring of fire blazing round their waist, and rocks
	 * tumbling around them. The avatar's own first-person view stays clear: no bubble in front of their eyes, and the
	 * rings and rocks circle wide and low, below the line of sight, so they only frame the bottom of the screen.
	 */
	private static void intro(PoseStack pose, SubmitNodeCollector collector, LivingEntity e, Vec3 at, float age, boolean self) {
		float cy = e.getBbHeight() * (self ? 0.3f : 0.55f);
		EntityRenderState st = state(age);
		if (!self) {
			// the bubble of air: a swirling translucent sphere
			pose.pushPose();
			pose.translate(at.x, at.y + cy, at.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f % 360f));
			float bubble = 2.5f / 0.5f;
			pose.scale(bubble, bubble, bubble);
			WindModels.submit(collector, WindModels.ball(), st, pose, 0x50FFFFFF);
			pose.scale(1.03f, 1.03f, 1.03f);
			FireModels.glow(collector, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0xE8F4FF, 0.18f);
			pose.popPose();
		}
		// the ring of water on a steep slant (in first person a gentle one, so it never sweeps across the view)
		pose.pushPose();
		pose.translate(at.x, at.y + cy, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(25f + age * 0.6f % 360f));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(self ? 14f : 62f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 9f % 360f));
		float ring = (self ? 3.2f : 2.2f) / 0.5f;
		pose.scale(ring, 0.55f, ring);
		WaterModels.water(collector, WindModels.ring(), st, pose, WindModels.FULL_BRIGHT, 0xF0FFFFFF);
		pose.popPose();
		// the ring of fire round the waist
		pose.pushPose();
		pose.translate(at.x, at.y + cy - 0.15f, at.z);
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-8f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-age * 11f % 360f));
		float fire = (self ? 3.6f : 2.7f) / 0.5f;
		pose.scale(fire, self ? 0.6f : 0.9f, fire);
		FireModels.fire(collector, WindModels.ring(), st, pose, false, 0xF5FFFFFF);
		pose.scale(1.08f, 1.6f, 1.08f);
		FireModels.glow(collector, WindModels.ring(), st, pose, FireModels.FIRE, FireModels.glowColor(false), self ? 0.35f : 0.6f);
		pose.popPose();
		// rocks tumbling around on a tilted orbit (in first person a flatter, wider one at waist height)
		for (int k = 0; k < 9; k++) {
			double a = age * 0.05 + k * Math.PI * 2 / 9;
			float r = (self ? 3.6f : 2.5f) + (k % 3) * 0.35f;
			float y = (float) Math.sin(a + 1.1) * (self ? 0.35f : 1.1f);
			pose.pushPose();
			pose.translate(at.x + Math.cos(a) * r, at.y + cy + y, at.z + Math.sin(a) * r);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(age * (5f + k) % 360f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f + k * 40f));
			float size = 0.35f + (k % 4) * 0.12f;
			pose.scale(size, size, size);
			EarthModels.rock(collector, EarthModels.chunk(), st, pose, WindModels.FULL_BRIGHT);
			pose.popPose();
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
