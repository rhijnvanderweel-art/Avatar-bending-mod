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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.organic.WaterShapes;

/**
 * The glowing strings of Puppet Master, and the ring of water that rolls outward from the Avatar's giant water moves.
 * Water's basic moves are drawn by {@code client/look/game/WaterLooks} since decision 139.
 */
public final class WaterVisualsRenderer {
	private record Ring(Vec3 pos, float size, float life, long start) {
	}

	private static final List<Ring> RINGS = new ArrayList<>();

	private WaterVisualsRenderer() {
	}

	/** An expanding ring of water, thinning as it rolls outward. */
	public static void ring(Vec3 pos, float radius, float life) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (RINGS.size() > 16) RINGS.remove(0);
		RINGS.add(new Ring(pos, radius, life, level.getGameTime()));
	}

	public static void clear() {
		RINGS.clear();
	}

	// ------------------------------------------------------------------ per bender

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt) {
		int puppet = pub.visual("blood.puppet_master");
		if (puppet != 0) strings(pose, c, e, puppet, cam, pt);
	}

	private static Vec3 lerpPos(Entity e, float pt) {
		return new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
	}

	/** Puppet Master: glowing strings from the bender's hands to the head, hands and feet of the creature they control. */
	private static void strings(PoseStack pose, SubmitNodeCollector c, LivingEntity e, int targetId, Vec3 cam, float pt) {
		Entity target = e.level().getEntity(targetId);
		if (target == null) return;
		float t = e.tickCount + pt;
		Vec3 tp = lerpPos(target, pt);
		float h = target.getBbHeight();
		float w = target.getBbWidth();
		float yaw = target instanceof LivingEntity lt ? Mth.rotLerp(pt, lt.yBodyRotO, lt.yBodyRot) : target.getYRot();
		Vec3 side = sideOf(yaw);
		Vec3[] ends = {tp.add(0, h * 0.95, 0), tp.add(side.scale(w * 0.6)).add(0, h * 0.55, 0), tp.add(side.scale(-w * 0.6)).add(0, h * 0.55, 0),
				tp.add(side.scale(w * 0.25)).add(0, 0.1, 0), tp.add(side.scale(-w * 0.25)).add(0, 0.1, 0)};
		Vec3 bp = lerpPos(e, pt);
		Vec3 bside = sideOf(Mth.rotLerp(pt, e.yBodyRotO, e.yBodyRot));
		Vec3[] hands = {bp.add(bside.scale(0.45)).add(0, e.getBbHeight() * 0.72, 0), bp.add(bside.scale(-0.45)).add(0, e.getBbHeight() * 0.72, 0)};
		EntityRenderState st = state(t);
		for (int i = 0; i < ends.length; i++) {
			Vec3 from = hands[i % 2];
			Vec3 to = ends[i];
			// each string sags a little and trembles
			Vec3 mid = from.add(to).scale(0.5).add(0, -0.25 + 0.05 * Math.sin(t * 0.9 + i), 0);
			link(pose, c, st, from.subtract(cam), mid.subtract(cam));
			link(pose, c, st, mid.subtract(cam), to.subtract(cam));
		}
	}

	private static Vec3 sideOf(float yawDegrees) {
		double r = Math.toRadians(yawDegrees);
		return new Vec3(Math.cos(r), 0, Math.sin(r));
	}

	/** One length of string between two points: the thread model stretched and turned to fit. */
	private static void link(PoseStack pose, SubmitNodeCollector c, EntityRenderState st, Vec3 a, Vec3 b) {
		Vec3 d = b.subtract(a);
		double len = d.length();
		if (len < 1e-3) return;
		pose.pushPose();
		pose.translate(a.x, a.y, a.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(d.x, d.z))));
		WindModels.rotate(pose, Axis.XP.rotationDegrees((float) Math.toDegrees(-Math.asin(d.y / len))));
		pose.scale(1f, 1f, (float) len);
		WaterModels.blood(c, WaterModels.thread(), st, pose, 0xC0FFFFFF);
		pose.popPose();
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}

	// ------------------------------------------------------------------ the rolling rings

	static void transients(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam, ClientLevel level) {
		Iterator<Ring> it = RINGS.iterator();
		while (it.hasNext()) {
			Ring t = it.next();
			double age = now - t.start;
			float f = (float) (age / t.life);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float ease = 1f - (1f - f) * (1f - f);
			float r = 0.5f + ease * (t.size - 0.5f);
			int n = 40;
			Vec3[] ring = new Vec3[n + 1];
			float[] radii = new float[n + 1];
			for (int j = 0; j <= n; j++) {
				double a = j * Math.PI * 2 / n;
				ring[j] = t.pos.add(Math.cos(a) * r, 0.12 * (1 - f) + 0.05 * Math.sin(a * 6 + age * 0.5), Math.sin(a) * r).subtract(cam);
				radii[j] = 0.22f * (1f - f) + 0.04f;
			}
			WaterShapes.tube(c, pose, ring, radii, (float) age * 3f, (int) (220 * (1f - f)), EarthVisualsRenderer.lightAt(level, t.pos), true);
		}
	}
}
