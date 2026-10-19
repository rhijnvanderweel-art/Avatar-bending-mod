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
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;

/**
 * Earth drawn in world space: the rolling wave of rock under an Earth Wave rider, and short-lived shapes started by
 * server bursts: rock chunks that fly and fall (shattered boulders, armour and gauntlets falling off), the dust ring
 * marking where a Sky Crash boulder will land, and expanding rings of dust on impact.
 */
public final class EarthVisualsRenderer {
	private static final int CHUNK = 0;
	private static final int TARGET = 1;
	private static final int DUST_RING = 2;
	private static final double GRAVITY = 0.04;

	private record Transient(int kind, Vec3 pos, Vec3 vel, float size, float life, long start, int seed) {
	}

	private static final List<Transient> TRANSIENTS = new ArrayList<>();

	private EarthVisualsRenderer() {
	}

	/** A rock chunk thrown from {@code pos} with velocity {@code vel} (blocks per tick), falling under gravity. */
	public static void chunk(Vec3 pos, Vec3 vel, float size, float life, int seed) {
		add(new Transient(CHUNK, pos, vel, size, life, now(), seed));
	}

	/** A ring of swirling dust on the ground where a Sky Crash boulder will land. */
	public static void target(Vec3 pos, float radius, float life) {
		add(new Transient(TARGET, pos, Vec3.ZERO, radius, life, now(), 0));
	}

	/** A ring of dust that spreads over the ground (impacts). */
	public static void dustRing(Vec3 pos, float radius, float life) {
		add(new Transient(DUST_RING, pos, Vec3.ZERO, radius, life, now(), 0));
	}

	private static void add(Transient t) {
		if (TRANSIENTS.size() > 96) TRANSIENTS.remove(0);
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

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt) {
		if (pub.visual("earth.earth_wave") != 0) wave(pose, c, e, cam, pt);
	}

	/** A crest of rocks rolling under and behind the rider, rising and falling like a wave. */
	private static void wave(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt) {
		Vec3 at = e.getPosition(pt);
		double yaw = Math.toRadians(e.getViewYRot(pt));
		Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
		float t = e.tickCount + pt;
		int light = lightAt(e.level(), at);
		for (int k = 0; k < 9; k++) {
			double across = (k % 3 - 1) * 0.55;
			double along = 0.3 - (k / 3) * 0.6;
			double crest = Math.sin(t * 0.5 - k * 0.8);
			Vec3 p = at.add(fwd.scale(along)).add(side.scale(across)).add(0, -0.35 + 0.18 * crest - (k / 3) * 0.12, 0).subtract(cam);
			float size = (float) (0.55 + 0.1 * crest - (k / 3) * 0.08);
			EntityRenderState st = state(t);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 51f + t * 3f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(k * 23f + t * 6f));
			pose.scale(size, size, size);
			EarthModels.rock(c, EarthModels.chunk(), st, pose, light);
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ transients

	static void transients(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam, ClientLevel level) {
		Iterator<Transient> it = TRANSIENTS.iterator();
		while (it.hasNext()) {
			Transient t = it.next();
			double age = now - t.start;
			float f = (float) (age / t.life);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			switch (t.kind) {
				case CHUNK -> {
					Vec3 p = t.pos.add(t.vel.scale(age)).add(0, -0.5 * GRAVITY * age * age, 0);
					float size = t.size * (f > 0.8f ? (1f - f) / 0.2f : 1f); // shrink away at the end
					pose.pushPose();
					Vec3 rel = p.subtract(cam);
					pose.translate(rel.x, rel.y, rel.z);
					WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (t.seed * 47 + age * 13)));
					WindModels.rotate(pose, Axis.XP.rotationDegrees((float) (t.seed * 19 + age * 17)));
					pose.scale(size, size, size);
					EarthModels.rock(c, EarthModels.chunk(), state((float) age), pose, lightAt(level, p));
					pose.popPose();
				}
				case TARGET -> {
					Vec3 rel = t.pos.subtract(cam);
					float pulse = 1f + 0.06f * (float) Math.sin(age * 0.8);
					pose.pushPose();
					pose.translate(rel.x, rel.y + 0.1, rel.z);
					WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (age * 8 % 360)));
					float s = t.size * pulse / 0.5f;
					pose.scale(s, 0.8f, s);
					EarthModels.dust(c, WindModels.ring(), state((float) age), pose, lightAt(level, t.pos), (int) (200 * Math.min(1f, f * 4f)) << 24 | 0xFFFFFF);
					pose.popPose();
				}
				case DUST_RING -> {
					float ease = 1f - (1f - f) * (1f - f);
					Vec3 rel = t.pos.subtract(cam);
					pose.pushPose();
					pose.translate(rel.x, rel.y + 0.2, rel.z);
					WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (age * 4 % 360)));
					float s = (0.5f + ease * (t.size - 0.5f)) / 0.5f;
					pose.scale(s, 2.6f * (1f - f) + 0.5f, s);
					EarthModels.dust(c, WindModels.ring(), state((float) age), pose, lightAt(level, t.pos), (int) (220 * (1f - f)) << 24 | 0xFFFFFF);
					pose.popPose();
				}
				default -> {
				}
			}
		}
	}

	/** Packed light at a point from the level's block and sky light, so rocks are dark in caves and at night. */
	static int lightAt(net.minecraft.world.level.Level level, Vec3 p) {
		BlockPos bp = BlockPos.containing(p);
		int block = level.getBrightness(LightLayer.BLOCK, bp);
		int sky = level.getBrightness(LightLayer.SKY, bp);
		return block << 4 | sky << 20;
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
