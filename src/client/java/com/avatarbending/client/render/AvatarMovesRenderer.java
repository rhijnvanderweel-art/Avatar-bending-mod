package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.phys.Vec3;

/**
 * Short-lived world-space pictures of the Avatar State moves (decision 109), started by server bursts: the Gale
 * Cannon's beam (a white-hot core of wind with spiralling rings, 100 blocks long), the pillar of fire that stabs down
 * from the sky where a phoenix strikes, Sky Splitter's colossal bolt, and the summoned full moon hanging in the sky (drawn by SummonedMoonRenderer);
 * also the props of a running cutscene (Comet Fall's star).
 */
public final class AvatarMovesRenderer {
	private enum Kind {
		BEAM, PILLAR, SPLITTER, CRATER_GLOW, GATHER
	}

	private record Transient(Kind kind, Vec3 a, Vec3 dir, float size, float life, long start, int seed, int color) {
	}

	private static final List<Transient> TRANSIENTS = new ArrayList<>();
	/** The comet (Comet Fall's afterglow) burning in this client's sky, until this game time. */
	private static long cometUntil = -1;

	private AvatarMovesRenderer() {
	}

	private static long now() {
		var level = Minecraft.getInstance().level;
		return level == null ? 0 : level.getGameTime();
	}

	private static void add(Transient t) {
		if (TRANSIENTS.size() > 24) TRANSIENTS.remove(0);
		TRANSIENTS.add(t);
	}

	public static void beam(Vec3 from, Vec3 dir, float length) {
		add(new Transient(Kind.BEAM, from, dir, length, 22, now(), 0, 0xFFFFFF));
	}

	/** A pillar of fire stabbing down from the sky onto {@code ground} and staying there for {@code life} ticks. */
	public static void pillar(Vec3 ground, float radius, int color, float life) {
		add(new Transient(Kind.PILLAR, ground, Vec3.ZERO, radius, life, now(), 0, color));
	}

	public static void splitter(Vec3 ground, float radius, int seed) {
		add(new Transient(Kind.SPLITTER, ground, Vec3.ZERO, radius, 16, now(), seed, 0xBFE8FF));
	}

	/**
	 * Gale Cannon's gathering (decision 121) round the hands of entity {@code entityId} (starting at {@code hands}):
	 * {@code charge} ticks of air dragged in from all round, then {@code aim} ticks of the knot straining.
	 */
	public static void gather(Vec3 hands, int entityId, float charge, float aim) {
		add(new Transient(Kind.GATHER, hands, new Vec3(charge, aim, 0), 30f, charge + aim + 4, now(), entityId, 0xE8F4FF));
	}

	public static void craterGlow(Vec3 ground, float radius, int color, float life) {
		add(new Transient(Kind.CRATER_GLOW, ground, Vec3.ZERO, radius, life, now(), 0, color));
	}

	/** The server says a summoned moon hangs in this world's sky for {@code seconds} more (0: it is gone). */
	public static void moon(float seconds) {
		SummonedMoonRenderer.update(seconds);
	}

	/** The server says the comet burns in this world's sky for {@code seconds} more (0: it is gone). */
	public static void comet(float seconds) {
		cometUntil = seconds <= 0 ? -1 : now() + (long) (seconds * 20) + 120;
	}

	public static boolean moonUp() {
		return SummonedMoonRenderer.up();
	}

	public static void clear() {
		TRANSIENTS.clear();
		SummonedMoonRenderer.clear();
		cometUntil = -1;
	}

	static void transients(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam) {
		if (SummonedMoonRenderer.visible()) SummonedMoonRenderer.render(pose, c, now);
		if (cometUntil > now()) comet(pose, c, now);
		float[] star = com.avatarbending.client.fx.Cinema.prop("comet", Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
		if (star != null && star[3] > 0.05f) cometStar(pose, c, new Vec3(star[0], star[1], star[2]).subtract(cam), star[3], now);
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
				case BEAM -> beam(pose, c, t, f, age, cam);
				case PILLAR -> pillar(pose, c, t, f, age, cam);
				case SPLITTER -> {
					int flicker = (int) ((now - t.start) / 2);
					Vec3 ground = t.a.subtract(cam);
					Vec3 sky = ground.add(0, 260, 0);
					float fade = 1f - f * f;
					for (int k = 0; k < 3; k++) {
						Vec3 off = new Vec3((k - 1) * 0.6, 0, (k % 2) * 0.5);
						FireVisualsRenderer.drawBolt(pose, c, sky.add(off.scale(4)), ground.add(off), t.seed + k * 104729 + flicker * 7919,
								t.color, fade * (k == 1 ? 1f : 0.7f), age, 0);
					}
					glowBall(pose, c, ground, t.size * (0.5f + f), 0xBFE8FF, 0.9f * (1f - f), age);
				}
				case CRATER_GLOW -> glowBall(pose, c, t.a.subtract(cam), t.size, t.color, 0.7f * (1f - f), age);
				case GATHER -> gather(pose, c, t, (float) (now - t.start), age, cam);
			}
		}
	}

	/** Where the gathering's hands are now: the avatar's, if it is in view, else where it started. */
	private static Vec3 gatherHands(Transient t) {
		var level = Minecraft.getInstance().level;
		var e = level == null ? null : level.getEntity(t.seed);
		if (e == null) return t.a;
		float pt = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return e.getEyePosition(pt).add(e.getViewVector(pt).scale(0.6)).add(0, -0.25, 0);
	}

	/**
	 * Gale Cannon's gathering (decision 121): all the air round the avatar dragged into their hands. Sixteen streams
	 * of wind spiral in from {@code size} blocks away, pieces of wind flowing along them all the time, thicker and
	 * brighter as the charge grows; rings of wind keep collapsing onto the hands; in the hands a knot of air grows,
	 * and through the aim it strains, pulsing brighter and brighter, with tight rings whipping round it.
	 */
	private static void gather(PoseStack pose, SubmitNodeCollector c, Transient t, float ticks, float age, Vec3 cam) {
		float charge = (float) t.dir.x, aim = (float) t.dir.y;
		boolean aiming = ticks >= charge;
		float f = Math.min(1f, ticks / Math.max(1f, charge));
		float a = aiming ? Math.min(1f, (ticks - charge) / Math.max(1f, aim)) : 0f;
		Vec3 hands = gatherHands(t).subtract(cam);
		EntityRenderState st = state(age);
		float streams = aiming ? 0.35f : Math.min(1f, f * 2.5f);
		int lanes = 16, pieces = 14;
		for (int i = 0; i < lanes; i++) {
			double a0 = i * Math.PI * 2 / lanes;
			double h = ((i * 7 % 5) - 1.5) * 2.2 + 3;
			for (int k = 0; k < pieces; k++) {
				// u: 0 far out, 1 in the hands; the pieces flow inward faster as the charge grows
				float u = ((k / (float) pieces) + ticks * (0.012f + 0.02f * f) + i * 0.031f) % 1f;
				float u2 = Math.min(1f, u + 0.035f);
				Vec3 p = spiral(hands, t.size, a0, h, u);
				Vec3 q = spiral(hands, t.size, a0, h, u2);
				Vec3 d = q.subtract(p);
				double len = d.length();
				if (len < 1e-3) continue;
				float thick = (0.5f - 0.38f * u) * (0.5f + 0.5f * f);
				pose.pushPose();
				pose.translate(p.x, p.y, p.z);
				float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
				float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, d.y / len))));
				WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
				WindModels.rotate(pose, Axis.XP.rotationDegrees(-pitch));
				pose.translate(0, 0, (float) len * 0.5f);
				pose.scale(thick, thick, (float) len * 1.6f);
				FireModels.glow(c, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0xE8F4FF, 0.75f * streams * (0.4f + 0.6f * u));
				pose.popPose();
			}
		}
		// rings of wind collapsing onto the hands
		for (int j = 0; j < 3; j++) {
			float u = (ticks * (0.02f + 0.02f * f) + j / 3f) % 1f;
			float r = aiming ? 0.6f + 0.8f * (1 - u) : 24f * (1 - u) + 0.5f;
			pose.pushPose();
			pose.translate(hands.x, hands.y, hands.z);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(aiming ? j * 60f + age * 25f : 0f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (aiming ? 40f : 12f) + j * 120f));
			float sc = r / 0.5f;
			pose.scale(sc, aiming ? 0.5f : 1.2f, sc);
			WindModels.submit(c, WindModels.ring(), st, pose, (int) (Math.min(1f, f * 1.5f) * (aiming ? 230 : 60 + 170 * u)) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		// the knot of air in the hands
		float core = aiming ? 0.8f + 0.25f * (float) Math.sin(age * (1.2f + a * 2f)) * a + 0.3f * a : 0.15f + 0.65f * f;
		glowBall(pose, c, hands, core, 0xFFFFFF, 0.6f + 0.4f * Math.max(f, a), age);
		glowBall(pose, c, hands, core * 1.8f, 0x9FE0FF, 0.35f + 0.4f * a, age);
	}

	/** A point on gathering stream {@code a0} (height {@code h} at its far end), {@code u} of the way into the hands. */
	private static Vec3 spiral(Vec3 hands, float radius, double a0, double h, float u) {
		double r = radius * (1 - u) * (1 - u * 0.15);
		double ang = a0 + u * 2.6;
		return hands.add(Math.cos(ang) * r, h * (1 - u) * (1 - u), Math.sin(ang) * r);
	}

	/** The cannon: a straight shaft of wind, thick and white at first, thinning as it fades, with rings spinning along it. */
	private static void beam(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		Vec3 from = t.a.subtract(cam);
		Vec3 d = t.dir.normalize();
		float len = t.size;
		float thick = (1f - f) * (1f - f);
		float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z));
		float pitch = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, d.y))));
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(from.x, from.y, from.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-pitch));
		// the core: a ball stretched along the beam (z)
		pose.pushPose();
		pose.translate(0, 0, len * 0.5f);
		float r = 3.2f * thick + 0.3f;
		pose.scale(r, r, len);
		FireModels.glow(c, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0xFFFFFF, 0.95f * (1f - f));
		pose.scale(1.6f, 1.6f, 1.0f);
		FireModels.glow(c, WindModels.ball(), st, pose, WindModels.WIND_TEXTURE, 0x9FE0FF, 0.55f * (1f - f));
		pose.popPose();
		// rings rushing along it
		for (float z = 2; z < len; z += 4.5f) {
			pose.pushPose();
			pose.translate(0, 0, z + (age * 3f) % 4.5f);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 30f + z * 13f));
			float s = (2.6f * thick + 0.6f) / 0.5f;
			pose.scale(s, 0.8f, s);
			WindModels.submit(c, WindModels.ring(), st, pose, (int) (200 * (1f - f)) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	/** A column of fire from high in the sky down onto the ground. */
	/**
	 * Phoenix Dive's beam (decision 115): its tip drives down from high in the sky to the ground in the first moments,
	 * then the beam stands there stabbing into the earth, throbbing, for most of its life before it fades.
	 */
	private static void pillar(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		Vec3 ground = t.a.subtract(cam);
		boolean blue = FireModels.isBlue(t.color);
		float height = 240f;
		float down = Math.min(1f, f / 0.1f);
		float fade = f < 0.75f ? 1f : 1f - (f - 0.75f) / 0.25f;
		float bottom = height * (1f - down);
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(ground.x, ground.y + (height + bottom) * 0.5f, ground.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 9f));
		float r = t.size * 0.55f * (0.75f + 0.25f * fade) * (1f + 0.06f * (float) Math.sin(age * 1.3f));
		pose.scale(r, height - bottom, r);
		FireModels.fire(c, WindModels.ball(), st, pose, blue, (int) (230 * fade) << 24 | 0xFFFFFF);
		pose.scale(1.5f, 1f, 1.5f);
		FireModels.glow(c, WindModels.ball(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(blue), 0.8f * fade);
		pose.popPose();
	}

	private static void glowBall(PoseStack pose, SubmitNodeCollector c, Vec3 at, float radius, int color, float alpha, float age) {
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 5f));
		float s = Math.max(0.2f, radius) * 2f;
		pose.scale(s, s * 0.7f, s);
		FireModels.glow(c, WindModels.ball(), state(age), pose, WindModels.WIND_TEXTURE, color, alpha);
		pose.popPose();
	}

	/** The comet in the sky: a burning head with a long fiery tail, like Sozin's comet. */
	private static void comet(PoseStack pose, SubmitNodeCollector c, double now) {
		float age = (float) (now % 24000.0);
		Vec3 dir = new Vec3(-0.6, 0.55, 0.3).normalize();
		Vec3 at = dir.scale(170);
		EntityRenderState st = state(age);
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(35));
		pose.pushPose();
		pose.scale(6f, 6f, 6f);
		FireModels.fire(c, WindModels.ball(), st, pose, false, 0xF0FFFFFF);
		pose.popPose();
		pose.translate(14f, 0, 0);
		pose.scale(30f, 4f, 4f);
		FireModels.glow(c, WindModels.ball(), st, pose, FireModels.FIRE, FireModels.glowColor(false), 0.7f);
		pose.popPose();
	}

	/**
	 * Comet Fall's cutscene (decision 113): the comet the avatar calls, a burning star high above them that swells
	 * while they drag it down (only on the caster's screen; everyone sees the real comet once it falls).
	 */
	private static void cometStar(PoseStack pose, SubmitNodeCollector c, Vec3 at, float radius, double now) {
		float age = (float) (now % 24000.0);
		EntityRenderState st = state(age);
		// far stars are drawn nearer and smaller, so they stay inside the view distance and look the same
		double dist = at.length();
		double k = dist > 150 ? 150 / dist : 1;
		pose.pushPose();
		pose.translate(at.x * k, at.y * k, at.z * k);
		float r = (float) (radius * k);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f));
		pose.pushPose();
		pose.scale(r * 2f, r * 2f, r * 2f);
		FireModels.fire(c, WindModels.ball(), st, pose, false, 0xF0FFFFFF);
		pose.popPose();
		pose.scale(r * 3.4f, r * 3.4f, r * 3.4f);
		FireModels.glow(c, WindModels.ball(), st, pose, FireModels.FIRE, FireModels.glowColor(false), 0.75f);
		pose.popPose();
	}

	private static EntityRenderState state(float age) {
		EntityRenderState state = new EntityRenderState();
		state.ageInTicks = age;
		return state;
	}
}
