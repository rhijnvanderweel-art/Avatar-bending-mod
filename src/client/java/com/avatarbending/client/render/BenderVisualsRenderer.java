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
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.air.ScooterRide;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModAttachments;

/**
 * 3D effects drawn around benders from their public visual flags, in world space so they also show in first person:
 * the Air Scooter ball the bender rides, the Wind Sphere shell, and the rings of the Vortex Beam (fire and lightning:
 * {@link FireVisualsRenderer}). Also short-lived shockwave rings (Air Stomp, Wind Sphere pop) started by server bursts.
 * Particles from AirClientFx and FireClientFx add detail on top.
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
			KoizillaVisuals.clear();
			KoizillaRenderer.clear();
			KoiWaterRenderer.clear();
			com.avatarbending.client.fx.SanctuaryDoorFx.clear();
		}
		float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		Entity viewer = mc.getCameraEntity();
		boolean firstPerson = mc.options.getCameraType().isFirstPerson();
		WaterVisualsRenderer.beginFrame();
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
			PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
			// a glider that closed unfolds again next time (decision 121)
			GliderVisuals.update(le, pub);
			if (pub == null || (pub.visuals().isEmpty() && !pub.avatarState())) continue;
			boolean self = firstPerson && e == viewer;
			Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()), Mth.lerp(pt, e.zo, e.getZ()));
			float age = e.tickCount + pt;
			if (pub.visual("air.air_scooter") != 0) {
				scooter(pose, collector, state(age), at.subtract(cam), Mth.rotLerp(pt, le.yBodyRotO, le.yBodyRot), self);
			}
			int sphere = pub.visual("air.wind_sphere");
			if (sphere != 0) sphere(pose, collector, state(age), at.add(0, e.getBbHeight() * 0.5, 0).subtract(cam), sphere / 100f, self);
			if (pub.visual("air.vortex_beam") != 0) vortex(pose, collector, state(age), le, cam, pt, self);
			FireVisualsRenderer.bender(pose, collector, le, pub, cam, pt, self);
			EarthVisualsRenderer.bender(pose, collector, le, pub, cam, pt);
			WaterVisualsRenderer.bender(pose, collector, le, pub, cam, pt, self);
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
		KoizillaVisuals.render(pose, collector, now, cam, level);
		FireBowVisuals.render(pose, collector, now, cam);
		com.avatarbending.client.fx.SanctuaryDoorFx.render(pose, collector, now, cam);
		com.avatarbending.client.earth.SeismicClient.render(pose, collector, now, cam);
		ClashRenderer.render(pose, collector, cam, pt, level);
		// decision 128: the soft sprites fire, air and clashes are made of
		Vfx.render(pose, collector, cam, pt);
	}

	/** Submitted models are posed later, when the frame is drawn, so every submit needs its own state. */
	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}

	/** The ball under the rider's feet, bouncing with them, rolling the way the rider faces and spinning on its own axes. */
	private static void scooter(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, Vec3 rel, float bodyYaw,
			boolean self) {
		float r = ScooterRide.ballRadius();
		pose.pushPose();
		pose.translate(rel.x, rel.y + r + ScooterRide.bounce(state.ageInTicks), rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-bodyYaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(state.ageInTicks * 20f % 360f));
		float s = r * 2f;
		pose.scale(s, s, s);
		WindModels.submit(collector, WindModels.ball(), state, pose, self ? 0xB0FFFFFF : 0xE6FFFFFF);
		pose.popPose();
	}

	/** A wide, faint wind shell around the bender (fainter in first person, so it doesn't hide the view). */
	/**
	 * Wind Sphere (decision 121: easier to see through): the ball of air itself is only a faint haze, and three thin
	 * rings of wind wheel round its surface on tilted paths, so its edge is plain while the world shows through it.
	 */
	private static void sphere(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, Vec3 rel, float radius, boolean self) {
		float age = state.ageInTicks;
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		pose.pushPose();
		float s = radius * 2f;
		pose.scale(s, s, s);
		WindModels.submit(collector, WindModels.ball(), state, pose, self ? 0x14FFFFFF : 0x38FFFFFF);
		pose.popPose();
		for (int k = 0; k < 3; k++) {
			pose.pushPose();
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 60f + age * (5f + k * 2f)));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(35f + k * 45f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (14f + k * 4f) * (k % 2 == 0 ? 1 : -1)));
			float r = radius / 0.5f;
			pose.scale(r, 0.35f, r);
			WindModels.submit(collector, WindModels.ring(), state, pose, (self ? 0x70 : 0xB0) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	/** Spinning rings along the aim, small near the bender and widening towards the end of the beam. */
	private static void vortex(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, LivingEntity e, Vec3 cam,
			float pt, boolean self) {
		double range = BendingConfig.get().d("abilities.air.vortex_beam.range");
		Vec3 eye = e.getEyePosition(pt);
		Vec3 dir = e.getViewVector(pt);
		float yaw = e.getViewYRot(pt);
		float pitch = e.getViewXRot(pt);
		float t = state.ageInTicks;
		int i = 0;
		for (double d = self ? 1.6 : 1.0; d < range; d += 1.1, i++) {
			// the rings drift towards the bender, the way the beam pulls
			double dd = d - (t * 0.08 % 1.1);
			if (dd < 0.8) continue;
			Vec3 p = eye.add(dir.scale(dd)).add(0, -0.2, 0).subtract(cam);
			float f = (float) (dd / range);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(pitch));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(t * (16f + i * 3f) * (i % 2 == 0 ? 1 : -1)));
			float s = (0.25f + f * 0.9f) / 0.5f;
			pose.scale(s, 0.8f, s);
			int alpha = (int) (Mth.clamp(1.3f - f, 0.25f, 1f) * (self ? 150 : 210));
			WindModels.submit(collector, WindModels.ring(), state, pose, alpha << 24 | 0xFFFFFF);
			pose.popPose();
		}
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
