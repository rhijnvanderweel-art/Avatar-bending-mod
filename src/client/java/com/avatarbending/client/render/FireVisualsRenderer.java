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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.client.render.WindModels.WindModel;

/**
 * Fire and lightning drawn in world space (so they also show in first person): the flowing cones of Flame Stream and
 * Inferno Blast (enormous at noon), the Flame Guard disc, the fireball gathered for Fire Slam, the arcs around the
 * fingers while Lightning Strike charges, and short-lived shapes started by server bursts: explosion fireballs and
 * rings, the wall of fire of a blast wave, and the lightning bolts themselves (jagged, forked, flickering).
 */
public final class FireVisualsRenderer {
	private static final int SHOCK = 0;
	private static final int BALL = 1;
	private static final int BOLT = 2;
	private static final int WALL = 3;

	private record Transient(int kind, Vec3 a, Vec3 b, float size, float life, long start, int seed, int color, boolean blue) {
	}

	private static final List<Transient> TRANSIENTS = new ArrayList<>();

	private FireVisualsRenderer() {
	}

	// ------------------------------------------------------------------ started by server bursts

	public static void fireShockwave(Vec3 pos, float radius, float life, boolean blue) {
		add(new Transient(SHOCK, pos, pos, radius, life, now(), 0, 0, blue));
	}

	/**
	 * A wall of fire racing outwards at a steady pace to {@code radius} over {@code life} ticks (decision 125: the front
	 * of Phoenix Dive's blast wave, in step with the blocks the server tears down).
	 */
	public static void fireWall(Vec3 pos, float radius, float life, boolean blue) {
		add(new Transient(WALL, pos, pos, radius, life, now(), 0, 0, blue));
	}

	public static void fireball(Vec3 pos, float radius, float life, boolean blue) {
		add(new Transient(BALL, pos, pos, radius, life, now(), 0, 0, blue));
	}

	public static void bolt(Vec3 from, Vec3 to, int seed, int color, float life) {
		add(new Transient(BOLT, from, to, 1f, life, now(), seed, color, false));
	}

	private static void add(Transient t) {
		if (TRANSIENTS.size() > 32) TRANSIENTS.remove(0);
		TRANSIENTS.add(t);
	}

	private static long now() {
		ClientLevel level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	public static void clear() {
		TRANSIENTS.clear();
	}

	// ------------------------------------------------------------------ per bender

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt, boolean self) {
		boolean blue = pub.blueFire();
		float age = e.tickCount + pt;
		if (pub.visual("fire.flame_stream") != 0) cone(pose, c, e, cam, pt, age, blue, self, 7.5, 1.5, 0.75, 0.42f, 1.0);
		// in a beam clash (decision 115) the clash draws the blast instead
		int inferno = ClashRenderer.inClash(e) ? 0 : pub.visual("fire.inferno_blast");
		if (inferno == 1) cone(pose, c, e, cam, pt, age, blue, self, 14, 3, 1.15, 0.6f, 1.0);
		if (inferno == 2) {
			// noon (decision 115): a narrow jet that flares out into the enormous blast, sized like the server's
			var noon = BendingConfig.get().section("abilities.fire.inferno_blast").variant("noon");
			cone(pose, c, e, cam, pt, age, blue, self, noon.d("range"), noon.d("coneRadius"), 2.0, 0.9f, noon.d("flare"));
		}
		if (pub.visual("fire.flame_guard") != 0) guard(pose, c, e, cam, pt, age, blue, self);
		if (pub.visual("fire.fire_slam") != 0) gathered(pose, c, e, cam, pt, age, blue);
		if (pub.visual("lightning.lightning_strike") != 0) chargeArcs(pose, c, e, cam, pt, age, blue);
	}

	/**
	 * Ball-shaped flames pouring out of the fists, growing along the aim into a cone and fading at its end. The width
	 * grows as {@code f^flare}; where it is wide, a ring of extra balls around the axis fills the flared blast.
	 */
	private static void cone(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue, boolean self,
			double range, double radius, double spacing, float speed, double flare) {
		Vec3 eye = e.getEyePosition(pt);
		Vec3 dir = e.getViewVector(pt);
		double yaw = Math.toRadians(e.getViewYRot(pt));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		double flow = (age * speed / spacing) % 1.0;
		int count = (int) Math.ceil(range / spacing);
		int glow = FireModels.glowColor(blue);
		for (int k = 0; k < count; k++) {
			double d = (k + flow) * spacing;
			if (d > range || (self && d < 1.4)) continue;
			double f = d / range;
			double merge = Math.min(1.0, d / 2.5); // the two fists' flames merge after a couple of blocks
			Vec3 fist = right.scale(0.3 * (k % 2 == 0 ? 1 : -1) * (1 - merge));
			Vec3 p = eye.add(dir.scale(d)).add(fist).add(0, -0.3 * (1 - f), 0).subtract(cam);
			double r = 0.22 + radius * Math.pow(f, flare);
			float size = (float) (r * 2.0 * 0.85);
			if (flare > 1 && r > 3) ring(pose, c, p, dir, r, age, k, blue, f, self);
			int alpha = (int) (235 * (1 - f * f * 0.75) * (self ? 0.75 : 1));
			EntityRenderState st = state(age + k * 7);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 47f + age * 9f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(k * 23f));
			pose.scale(size, size, size);
			FireModels.fire(c, WindModels.ball(), st, pose, blue, alpha << 24 | 0xFFFFFF);
			if (k % 2 == 0) {
				pose.scale(1.3f, 1.3f, 1.3f);
				FireModels.glow(c, WindModels.ball(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, glow, 0.45f * (float) (1 - f));
			}
			pose.popPose();
		}
	}

	/** Six flame balls around the blast's axis at one slice of a flared cone, spinning along it. */
	private static void ring(PoseStack pose, SubmitNodeCollector c, Vec3 center, Vec3 dir, double r, float age, int k, boolean blue,
			double f, boolean self) {
		Vec3 side = Math.abs(dir.y) > 0.95 ? new Vec3(1, 0, 0) : dir.cross(new Vec3(0, 1, 0)).normalize();
		Vec3 up = side.cross(dir).normalize();
		float size = (float) (r * 0.9);
		int alpha = (int) (200 * (1 - f * f * 0.7) * (self ? 0.7 : 1));
		for (int n = 0; n < 6; n++) {
			double a = n * Math.PI / 3 + k * 0.6 + age * 0.05;
			Vec3 p = center.add(side.scale(Math.cos(a) * r * 0.55)).add(up.scale(Math.sin(a) * r * 0.55));
			EntityRenderState st = state(age + k * 7 + n * 13);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 31f + n * 60f + age * 7f));
			pose.scale(size, size, size);
			FireModels.fire(c, WindModels.ball(), st, pose, blue, alpha << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	/** A spinning ring of fire with a translucent disc in front of the chest, facing the aim. */
	private static void guard(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue, boolean self) {
		Vec3 p = e.getEyePosition(pt).add(e.getViewVector(pt).scale(self ? 1.0 : 0.75)).add(0, -0.35, 0).subtract(cam);
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(p.x, p.y, p.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-e.getViewYRot(pt)));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(e.getViewXRot(pt)));
		pose.pushPose();
		WindModels.rotate(pose, Axis.XP.rotationDegrees(90f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 24f));
		pose.scale(1.8f, 1.6f, 1.8f);
		FireModels.fire(c, WindModels.ring(), st, pose, blue, 0xF0FFFFFF);
		FireModels.glow(c, WindModels.ring(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(blue), 0.6f);
		pose.popPose();
		pose.scale(1.5f, 1.5f, 0.22f);
		FireModels.fire(c, WindModels.ball(), st, pose, blue, (self ? 0x60 : 0xA0) << 24 | 0xFFFFFF);
		pose.popPose();
	}

	/** The fireball held overhead between the gather and slam frames of Fire Slam. */
	private static void gathered(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue) {
		Vec3 at = e.getPosition(pt).add(0, e.getBbHeight() + 0.7, 0).subtract(cam);
		EntityRenderState st = state(age);
		float pulse = 1.1f + 0.08f * (float) Math.sin(age * 0.9f);
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 15f));
		pose.scale(pulse, pulse, pulse);
		FireModels.fire(c, WindModels.ball(), st, pose, blue, 0xF5FFFFFF);
		pose.scale(1.4f, 1.4f, 1.4f);
		FireModels.glow(c, WindModels.ball(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(blue), 0.7f);
		pose.popPose();
	}

	/** Small arcs jumping around both hands while lightning charges (new shape every two ticks). */
	private static void chargeArcs(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue) {
		Vec3 eye = e.getEyePosition(pt);
		Vec3 dir = e.getViewVector(pt);
		double yaw = Math.toRadians(e.getViewYRot(pt));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		int color = blue ? 0x7A6CFF : 0xD8ECFF;
		RandomSource rnd = RandomSource.create(e.getId() * 31L + (long) (age / 2));
		for (int side = -1; side <= 1; side += 2) {
			Vec3 hand = eye.add(dir.scale(0.5)).add(right.scale(0.3 * side)).add(0, -0.35, 0);
			for (int k = 0; k < 3; k++) {
				Vec3 to = hand.add((rnd.nextDouble() - 0.5) * 0.7, (rnd.nextDouble() - 0.5) * 0.7, (rnd.nextDouble() - 0.5) * 0.7);
				drawBolt(pose, c, hand.subtract(cam), to.subtract(cam), rnd.nextInt(), color, 0.6f, age, 3);
			}
		}
	}

	// ------------------------------------------------------------------ transients

	static void transients(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam) {
		Iterator<Transient> it = TRANSIENTS.iterator();
		while (it.hasNext()) {
			Transient t = it.next();
			float f = (float) ((now - t.start) / t.life);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float age = (float) (now % 24000.0);
			switch (t.kind) {
				case SHOCK -> shock(pose, c, t, f, age, cam);
				case BALL -> blast(pose, c, t, f, age, cam);
				case WALL -> wall(pose, c, t, f, age, cam);
				case BOLT -> {
					int flicker = (int) ((now - t.start) / 2); // re-shape every two ticks, like real lightning
					float fade = 1f - f * f;
					drawBolt(pose, c, t.a.subtract(cam), t.b.subtract(cam), t.seed + flicker * 7919, t.color, fade, age, 0);
				}
				default -> {
				}
			}
		}
	}

	private static void shock(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		float ease = 1f - (1f - f) * (1f - f);
		Vec3 rel = t.a.subtract(cam);
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 7f));
		float s = (0.5f + ease * (t.size - 0.5f)) / 0.5f;
		pose.scale(s, 1.4f + (1f - f) * 2f, s);
		FireModels.fire(c, WindModels.ring(), st, pose, t.blue, (int) ((1f - f * f) * 230) << 24 | 0xFFFFFF);
		FireModels.glow(c, WindModels.ring(), st, pose, t.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(t.blue), 0.6f * (1f - f));
		pose.popPose();
	}

	/** The blast wave's front: a tall ring of fire growing at a steady pace, a second lower ring just behind it. */
	private static void wall(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		Vec3 rel = t.a.subtract(cam);
		EntityRenderState st = state(age);
		// it burns out over the last third of its run
		float fade = f < 0.66f ? 1f : 1f - (f - 0.66f) / 0.34f;
		for (int k = 0; k < 2; k++) {
			float r = Math.max(1f, t.size * f - k * 5f);
			float s = r / 0.5f;
			pose.pushPose();
			pose.translate(rel.x, rel.y + 1.5f, rel.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (k == 0 ? 5f : -4f)));
			pose.scale(s, (k == 0 ? 20f : 11f) * (0.6f + 0.4f * fade), s);
			FireModels.fire(c, WindModels.ring(), st, pose, t.blue, (int) (fade * (k == 0 ? 225 : 170)) << 24 | 0xFFFFFF);
			FireModels.glow(c, WindModels.ring(), st, pose, t.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(t.blue), 0.7f * fade);
			pose.popPose();
		}
	}

	private static void blast(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		float ease = 1f - (1f - f) * (1f - f) * (1f - f);
		Vec3 rel = t.a.subtract(cam);
		EntityRenderState st = state(age);
		float s = (0.3f + 0.7f * ease) * t.size * 2f;
		pose.pushPose();
		pose.translate(rel.x, rel.y + s * 0.25f, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 11f));
		pose.scale(s, s * 0.8f, s);
		// it fades slowly at first, then quickly, so a big blast stays on screen
		float fade = 1f - f * f;
		FireModels.fire(c, WindModels.ball(), st, pose, t.blue, (int) (fade * 235) << 24 | 0xFFFFFF);
		pose.scale(1.2f, 1.2f, 1.2f);
		FireModels.glow(c, WindModels.ball(), st, pose, t.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(t.blue), 0.8f * fade);
		pose.popPose();
	}

	/**
	 * A jagged lightning bolt from {@code a} to {@code b} (camera-relative): a bright core and a coloured glow along
	 * randomly displaced points, plus forks. {@code forks} caps the number of branches (0 = by length).
	 */
	static void drawBolt(PoseStack pose, SubmitNodeCollector c, Vec3 a, Vec3 b, int seed, int color, float strength, float age, int small) {
		RandomSource rnd = RandomSource.create(seed);
		double len = a.distanceTo(b);
		if (len < 0.05) return;
		int n = Math.max(3, (int) (len / 1.3));
		double jitter = small > 0 ? 0.12 : 0.25 + len * 0.02;
		Vec3 dir = b.subtract(a).normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		List<Vec3> pts = new ArrayList<>();
		pts.add(a);
		for (int i = 1; i < n; i++) {
			Vec3 base = a.add(b.subtract(a).scale(i / (double) n));
			pts.add(base.add(side.scale((rnd.nextDouble() - 0.5) * 2 * jitter)).add(up.scale((rnd.nextDouble() - 0.5) * 2 * jitter)));
		}
		pts.add(b);
		float thick = small > 0 ? 0.035f : 0.07f;
		for (int i = 0; i + 1 < pts.size(); i++) segment(pose, c, pts.get(i), pts.get(i + 1), thick, color, strength, age);
		if (small > 0) return;
		int forks = Math.min(4, 1 + (int) (len / 8));
		for (int k = 0; k < forks; k++) {
			Vec3 start = pts.get(1 + rnd.nextInt(Math.max(1, pts.size() - 2)));
			Vec3 fdir = dir.add(side.scale((rnd.nextDouble() - 0.5) * 1.6)).add(up.scale((rnd.nextDouble() - 0.5) * 1.6)).normalize();
			Vec3 p = start;
			int steps = 2 + rnd.nextInt(3);
			for (int s = 0; s < steps; s++) {
				Vec3 q = p.add(fdir.scale(0.9 + rnd.nextDouble())).add(side.scale((rnd.nextDouble() - 0.5) * 0.5));
				segment(pose, c, p, q, thick * 0.6f, color, strength * 0.7f, age);
				p = q;
			}
		}
	}

	/** One straight piece of a bolt: a thin bright core and a wider tinted glow, both additive. */
	private static void segment(PoseStack pose, SubmitNodeCollector c, Vec3 from, Vec3 to, float thick, int color, float strength, float age) {
		Vec3 d = to.subtract(from);
		double len = d.length();
		if (len < 1e-3) return;
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) Math.toDegrees(-Math.atan2(d.y, Math.sqrt(d.x * d.x + d.z * d.z)));
		EntityRenderState st = state(age);
		WindModel seg = FireModels.segment();
		pose.pushPose();
		pose.translate(from.x, from.y, from.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
		pose.pushPose();
		pose.scale(thick * 16f, thick * 16f, (float) len);
		FireModels.glow(c, seg, st, pose, FireModels.LIGHTNING, 0xFFFFFF, strength);
		pose.popPose();
		pose.scale(thick * 16f * 3.2f, thick * 16f * 3.2f, (float) len);
		FireModels.glow(c, seg, st, pose, FireModels.LIGHTNING, color, strength * 0.7f);
		pose.popPose();
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
