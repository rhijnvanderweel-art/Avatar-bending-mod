package com.avatarbending.client.render;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.client.extension.ClientExtensions;

/**
 * Where everything bending draws in world space comes together, once a frame: what benders wear by their public visual
 * flags (sub-bending, the Avatar's moves, the glider), what stands or flies for a moment, and last of all the basic moves
 * ({@link com.avatarbending.client.look.game.Looks}, decision 139). It keeps the shockwave rings itself: flat rings that
 * race out over the ground under the Avatar's and the Koizilla's blows.
 */
public final class BenderVisualsRenderer {
	private static final List<Shockwave> SHOCKWAVES = new ArrayList<>();

	private BenderVisualsRenderer() {
	}

	/** An expanding, fading flat ring on the ground. */
	private record Shockwave(Vec3 pos, float radius, float life, long start) {
	}

	/** Starts a ground shockwave ring that grows to {@code radius} blocks over {@code life} ticks. */
	public static void shockwave(Vec3 pos, float radius, float life) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (SHOCKWAVES.size() > 16) SHOCKWAVES.remove(0);
		SHOCKWAVES.add(new Shockwave(pos, radius, life, level.getGameTime()));
	}

	/** The level the transient effects belong to (weak: a level left behind must not stay in memory through this). */
	private static WeakReference<ClientLevel> lastLevel = new WeakReference<>(null);

	public static void submit(PoseStack pose, SubmitNodeCollector collector) {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null) return;
		// a new level (dimension change, another server): bolts, chunks and rings started in the old one are gone
		if (lastLevel.get() != level) {
			lastLevel = new WeakReference<>(level);
			SHOCKWAVES.clear();
			FireVisualsRenderer.clear();
			ClashRenderer.clear();
			EarthVisualsRenderer.clear();
			WaterVisualsRenderer.clear();
			AvatarVisuals.clear();
			AvatarMovesRenderer.clear();
			GroundCracks.clear();
			FireBowVisuals.clear();
			Vfx.clear();
			DaggerVisuals.clear();
			GliderVisuals.clear();
			ClientExtensions.clearVisuals();
			com.avatarbending.client.fx.SanctuaryDoorFx.clear();
		}
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		Entity viewer = mc.getCameraEntity();
		boolean firstPerson = mc.options.getCameraType().isFirstPerson();
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
			PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
			// a glider that closed unfolds again next time (decision 121)
			GliderVisuals.update(le, pub);
			if (pub == null || (pub.visuals().isEmpty() && !pub.avatarState())) continue;
			boolean self = firstPerson && e == viewer;
			FireVisualsRenderer.bender(pose, collector, le, pub, cam, pt, self);
			EarthVisualsRenderer.bender(pose, collector, le, pub, cam, pt);
			WaterVisualsRenderer.bender(pose, collector, le, pub, cam, pt);
			AvatarVisuals.bender(pose, collector, le, pub, cam, pt, self);
		}
		double now = level.getGameTime() + (double) pt;
		shockwaves(pose, collector, now, cam);
		FireVisualsRenderer.transients(pose, collector, now, cam);
		EarthVisualsRenderer.transients(pose, collector, now, cam, level);
		WaterVisualsRenderer.transients(pose, collector, now, cam, level);
		AvatarVisuals.transients(pose, collector, now, cam);
		AvatarMovesRenderer.transients(pose, collector, now, cam);
		GroundCracks.render(pose, collector, now, cam, level);
		com.avatarbending.client.water.TsunamiClient.render(pose, collector, cam, pt);
		ClientExtensions.renderVisuals(pose, collector, now, cam, level);
		com.avatarbending.client.fx.SanctuaryDoorFx.render(pose, collector, now, cam);
		com.avatarbending.client.earth.SeismicClient.render(pose, collector, now, cam);
		ClashRenderer.render(pose, collector, cam, pt, level);
		// decision 128: the soft sprites fire, air and clashes are made of
		Vfx.render(pose, collector, cam, pt);
		// decision 139: the basic moves
		com.avatarbending.client.look.game.Looks.draw(pose, collector, level, pt, cam);
	}

	/** Submitted models are posed later, when the frame is drawn, so every submit needs its own state. */
	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}

	private static void shockwaves(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Iterator<Shockwave> it = SHOCKWAVES.iterator();
		while (it.hasNext()) {
			Shockwave w = it.next();
			float f = (float) ((now - w.start) / w.life);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float ease = 1f - (1f - f) * (1f - f);
			Vec3 rel = w.pos.subtract(cam);
			pose.pushPose();
			pose.translate(rel.x, rel.y, rel.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((float) (now * 9.0 % 360.0)));
			float s = (0.4f + ease * (w.radius - 0.4f)) / 0.5f;
			pose.scale(s, 0.6f + (1f - f) * 0.8f, s);
			int alpha = (int) ((1f - f * f) * 220);
			WindModels.submit(collector, WindModels.ring(), state((float) (now % 24000.0)), pose, alpha << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}
}
