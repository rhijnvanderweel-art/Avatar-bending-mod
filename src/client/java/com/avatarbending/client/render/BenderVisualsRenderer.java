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
import com.avatarbending.client.extension.ClientExtensions;

/**
 * 3D effects drawn around benders from their public visual flags, in world space so they also show in first person:
 * the Air Scooter ball the bender rides, the Wind Sphere shell, and the rings of the Vortex Beam (fire and lightning:
 * {@link FireVisualsRenderer}). Also short-lived shockwave rings (Air Stomp, Wind Sphere pop) started by server bursts.
 * Particles from AirClientFx and FireClientFx add detail on top.
 *
 * <p>Decision 128 redrew the air: the scooter ball and the Wind Sphere are the soft edge of a ball of air with whirls
 * and bands of wind wheeling round it (no boxes), the Vortex Beam a spiralling tunnel of wind with whirls drifting
 * down it to the bender, and Sky Tempest got a storm under the hovering bender and a vortex that throws them into the
 * sky. The shockwave rings (Stomp Burst, the Koizilla) keep their look.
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

	/** Sky Tempest launches: the vortex standing under a bender thrown into the sky (decision 128). */
	private record Launch(Vec3 ground, float height, long start) {
	}

	private static final List<Launch> LAUNCHES = new ArrayList<>();
	private static final float LAUNCH_TICKS = 30f;
	private static final int AIR_LIGHT = 0xE6F6FF;

	/** Starts the vortex of a Sky Tempest launch from {@code ground}, {@code height} blocks tall. */
	public static void tempestLaunch(Vec3 ground, float height) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		if (LAUNCHES.size() > 8) LAUNCHES.remove(0);
		LAUNCHES.add(new Launch(ground, height, level.getGameTime()));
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
			LAUNCHES.clear();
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
			if (pub.visual("air.sky_tempest") != 0) tempest(pose, collector, at.subtract(cam), age, self);
			FireVisualsRenderer.bender(pose, collector, le, pub, cam, pt, self);
			EarthVisualsRenderer.bender(pose, collector, le, pub, cam, pt);
			WaterVisualsRenderer.bender(pose, collector, le, pub, cam, pt, self);
			AvatarVisuals.bender(pose, collector, le, pub, cam, pt, self);
		}
		double now = level.getGameTime() + (double) pt;
		shockwaves(pose, collector, now, cam);
		launches(pose, collector, now, cam);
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

	/**
	 * The ball under the rider's feet, bouncing with them (decision 128): the soft edge of a ball of air, a whirl spinning
	 * flat under the rider, another rolling the way they face, a band of wind wheeling round it, and a faint light.
	 */
	private static void scooter(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, Vec3 rel, float bodyYaw,
			boolean self) {
		float r = ScooterRide.ballRadius();
		float age = state.ageInTicks;
		float k = self ? 0.55f : 1f;
		Vec3 c = rel.add(0, r + ScooterRide.bounce(age), 0);
		float x = (float) c.x, y = (float) c.y, z = (float) c.z;
		double yaw = Math.toRadians(bodyYaw);
		Vec3 fwd = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
		Vfx.Quads rim = new Vfx.Quads();
		rim.billboard(x, y, z, r * 1.3f, r * 1.3f, age * 0.3f, Vfx.matter(0xFFFFFF, 0.75f * k));
		rim.submit(collector, pose, Vfx.RIM, 2);
		Vfx.Quads whirl = new Vfx.Quads();
		whirl.flat(x, y, z, 0f, 1f, 0f, r * 1.25f, age * 0.9f, Vfx.matter(0xFFFFFF, 0.55f * k));
		whirl.flat(x, y, z, (float) side.x, 0f, (float) side.z, r * 1.15f, -age * 0.8f, Vfx.matter(0xFFFFFF, 0.42f * k));
		whirl.submit(collector, pose, Vfx.SWIRL, 2);
		Vfx.Quads band = new Vfx.Quads();
		double roll = age * 0.35;
		Vec3 up = new Vec3(0, 1, 0);
		band.band(c, fwd.scale(Math.cos(roll)).add(up.scale(Math.sin(roll))), side, r * 1.08f, r * 0.55f, 20, 2f, -age * 0.1f,
				Vfx.matter(0xFFFFFF, 0.5f * k));
		band.submit(collector, pose, Vfx.WIND_BAND, 2);
		Vfx.Quads light = new Vfx.Quads();
		light.billboard(x, y, z, r * 1.8f, r * 1.8f, 0f, Vfx.light(AIR_LIGHT, 0.2f * k));
		light.submit(collector, pose, Vfx.GLOW, 3);
	}

	/**
	 * Wind Sphere (decisions 121, 128): the world shows through the ball of air; only its edge shimmers (the soft rim of
	 * a ball, seen from anywhere), and three bands of wind wheel round its surface on tilted paths, each streaming along
	 * itself. Fainter for its own bender in first person.
	 */
	private static void sphere(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, Vec3 rel, float radius, boolean self) {
		float age = state.ageInTicks;
		float k = self ? 0.4f : 1f;
		float x = (float) rel.x, y = (float) rel.y, z = (float) rel.z;
		Vfx.Quads rim = new Vfx.Quads();
		rim.billboard(x, y, z, radius * 1.04f, radius * 1.04f, age * 0.02f, Vfx.matter(0xFFFFFF, 0.6f * k));
		rim.submit(collector, pose, Vfx.RIM, 2);
		Vfx.Quads bands = new Vfx.Quads();
		for (int b = 0; b < 3; b++) {
			double tilt = 0.45 + 0.5 * b, turn = age * (0.02 + 0.012 * b) + b * 2.1;
			Vec3 n = new Vec3(Math.sin(tilt) * Math.cos(turn), Math.cos(tilt), Math.sin(tilt) * Math.sin(turn));
			Vec3 a = n.cross(new Vec3(0, 1, 0));
			if (a.lengthSqr() < 1e-4) a = new Vec3(1, 0, 0);
			a = a.normalize();
			Vec3 bb = n.cross(a).normalize();
			bands.band(rel, a, bb, radius * (0.98f + 0.03f * b), radius * 0.32f, 32, 3f, age * (b % 2 == 0 ? 0.05f : -0.06f),
					Vfx.matter(0xFFFFFF, 0.45f * k));
		}
		bands.submit(collector, pose, Vfx.WIND_BAND, 2);
		Vfx.Quads light = new Vfx.Quads();
		light.billboard(x, y, z, radius * 1.35f, radius * 1.35f, 0f, Vfx.light(AIR_LIGHT, 0.12f * k));
		light.submit(collector, pose, Vfx.GLOW, 3);
	}

	/**
	 * Vortex Beam (decision 128): a spiralling tunnel of wind from the hands along the aim, widening towards its end,
	 * its strands streaming towards the bender as the beam pulls, whirls drifting down it, and a ring at its mouth.
	 */
	private static void vortex(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, LivingEntity e, Vec3 cam,
			float pt, boolean self) {
		double range = BendingConfig.get().d("abilities.air.vortex_beam.range");
		Vec3 eye = e.getEyePosition(pt).add(0, -0.2, 0).subtract(cam);
		Vec3 dir = e.getViewVector(pt);
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
		Vec3 up = side.cross(dir).normalize();
		float t = state.ageInTicks;
		float k = self ? 0.6f : 1f;
		double start = self ? 1.3 : 0.6;
		Vfx.Quads strands = new Vfx.Quads();
		int steps = 20;
		for (int s = 0; s < 4; s++) {
			Vec3[] pts = new Vec3[steps + 1];
			float[] widths = new float[steps + 1];
			int[] colors = new int[steps + 1];
			for (int i = 0; i <= steps; i++) {
				float f = i / (float) steps;
				double d = start + f * (range - start);
				double r = 0.18 + 1.1 * f;
				double a = s * Math.PI / 2 + f * 9.0 + t * 0.45;
				pts[i] = eye.add(dir.scale(d)).add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
				widths[i] = 0.05f + 0.17f * f;
				colors[i] = Vfx.matter(0xFFFFFF, (0.25f + 0.5f * (float) Math.sin(Math.PI * f)) * k);
			}
			strands.ribbon(pts, widths, colors, t * 0.12f + s * 0.25f, 0.4f);
		}
		strands.submit(collector, pose, Vfx.WIND_BAND, 2);
		Vfx.Quads whirls = new Vfx.Quads();
		float nx = (float) dir.x, ny = (float) dir.y, nz = (float) dir.z;
		int i = 0;
		for (double d = start + 0.4; d < range; d += 1.6, i++) {
			double dd = d - (t * 0.1 % 1.6);
			if (dd < start) continue;
			float f = (float) (dd / range);
			Vec3 p = eye.add(dir.scale(dd));
			whirls.flat((float) p.x, (float) p.y, (float) p.z, nx, ny, nz, 0.3f + 1.0f * f, t * 0.5f * (i % 2 == 0 ? 1 : -1),
					Vfx.matter(0xFFFFFF, Mth.clamp(1.25f - f, 0.2f, 0.9f) * 0.5f * k));
		}
		whirls.submit(collector, pose, Vfx.SWIRL, 2);
		Vec3 mouth = eye.add(dir.scale(range));
		Vfx.Quads ring = new Vfx.Quads();
		ring.flat((float) mouth.x, (float) mouth.y, (float) mouth.z, nx, ny, nz, 1.45f, -t * 0.2f, Vfx.matter(0xFFFFFF, 0.4f * k));
		ring.submit(collector, pose, Vfx.RING, 2);
	}

	/**
	 * Sky Tempest while the bender hangs in the sky (decision 128): a storm turns under them (two great whirls turning
	 * opposite ways, a band of wind round their body) and a vortex funnel hangs down from them, tapering.
	 */
	private static void tempest(PoseStack pose, SubmitNodeCollector collector, Vec3 feet, float t, boolean self) {
		float k = self ? 0.6f : 1f;
		float x = (float) feet.x, y = (float) feet.y, z = (float) feet.z;
		Vfx.Quads whirls = new Vfx.Quads();
		whirls.flat(x, y - 0.3f, z, 0f, 1f, 0f, 3.8f, t * 0.22f, Vfx.matter(0xFFFFFF, 0.5f * k));
		whirls.flat(x, y - 0.5f, z, 0f, 1f, 0f, 2.3f, -t * 0.38f, Vfx.matter(0xFFFFFF, 0.42f * k));
		whirls.submit(collector, pose, Vfx.SWIRL, 2);
		Vfx.Quads band = new Vfx.Quads();
		band.band(feet.add(0, 0.9, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1), 1.4f, 0.55f, 28, 3f, t * 0.12f, Vfx.matter(0xFFFFFF, 0.5f * k));
		band.band(feet.add(0, 0.2, 0), new Vec3(0, 0, 1), new Vec3(1, 0, 0), 2.2f, 0.45f, 32, 4f, -t * 0.09f, Vfx.matter(0xFFFFFF, 0.35f * k));
		funnel(band, feet.add(0, -0.4, 0), -5.5f, 2.8f, 0.25f, 5, t, 0.55f * k);
		band.submit(collector, pose, Vfx.WIND_BAND, 2);
		Vfx.Quads light = new Vfx.Quads();
		light.billboard(x, y + 0.5f, z, 2.6f, 2.6f, 0f, Vfx.light(AIR_LIGHT, 0.16f * k));
		light.submit(collector, pose, Vfx.GLOW, 3);
	}

	/**
	 * Spiralling ribbons of wind from {@code base} over {@code height} blocks (negative: hanging down), {@code r0} wide
	 * at the base and {@code r1} at the other end, turning with time; {@code alpha} their strength.
	 */
	private static void funnel(Vfx.Quads quads, Vec3 base, float height, float r0, float r1, int strands, float t, float alpha) {
		int steps = 14;
		for (int s = 0; s < strands; s++) {
			Vec3[] pts = new Vec3[steps + 1];
			float[] widths = new float[steps + 1];
			int[] colors = new int[steps + 1];
			for (int i = 0; i <= steps; i++) {
				float f = i / (float) steps;
				double r = r0 + (r1 - r0) * f;
				double a = s * Math.PI * 2 / strands + f * 5.5 - t * 0.4;
				pts[i] = base.add(Math.cos(a) * r, height * f, Math.sin(a) * r);
				widths[i] = (float) (0.12 + 0.18 * r);
				colors[i] = Vfx.matter(0xFFFFFF, alpha * (float) Math.sin(Math.PI * (0.1 + 0.85 * f)));
			}
			quads.ribbon(pts, widths, colors, -t * 0.1f + s * 0.31f, 0.3f);
		}
	}

	/** Sky Tempest launches: the vortex rises with the bender, stands a moment and blows away. */
	private static void launches(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Iterator<Launch> it = LAUNCHES.iterator();
		Vfx.Quads wind = new Vfx.Quads();
		while (it.hasNext()) {
			Launch l = it.next();
			float f = (float) ((now - l.start) / LAUNCH_TICKS);
			if (f >= 1f || f < -1f) {
				it.remove();
				continue;
			}
			if (f < 0f) continue;
			float rise = Mth.clamp(f * 3.2f, 0f, 1f);
			float fade = f < 0.45f ? 1f : 1f - (f - 0.45f) / 0.55f;
			float t = (float) (now % 24000.0);
			Vec3 base = l.ground.subtract(cam);
			funnel(wind, base, l.height * (0.25f + 0.85f * rise), 0.7f, 2.6f, 7, t * 1.6f, 0.75f * fade);
			funnel(wind, base, l.height * 0.55f * (0.3f + 0.7f * rise), 1.6f, 0.6f, 4, -t * 1.2f, 0.45f * fade);
		}
		wind.submit(collector, pose, Vfx.WIND_BAND, 2);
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
