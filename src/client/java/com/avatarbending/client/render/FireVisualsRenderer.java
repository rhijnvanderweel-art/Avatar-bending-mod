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
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.fx.FireClientFx;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.client.render.WindModels.WindModel;

/**
 * Fire and lightning drawn in world space (so they also show in first person): the white-hot jets at the fists of
 * Flame Stream and Inferno Blast (enormous at noon), the Flame Guard shield, the fireball gathered for Fire Slam, the
 * arcs around the fingers while Lightning Strike charges, and short-lived shapes started by server bursts: explosion
 * fireballs and rings of fire, the wall of fire of a blast wave, and the lightning bolts themselves (jagged, forked,
 * flickering).
 *
 * <p>Decision 128 replaced the boxes of flame texture with soft shapes ({@link Vfx}): the streams themselves are
 * torrents of flame sprites spawned by FireClientFx, and this class adds what has to follow the bender every frame
 * (the jet's white-hot root, the glow along the cone, the shield, the held fireball). A fireball is a churning cluster
 * of flipbook flames round a white heart in a halo of light; a ring of fire is a curtain of flame (a band of the flame
 * texture standing on the ground) racing outwards over a flat ring of light. Lightning keeps its drawing.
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
		add(new Transient(BALL, pos, pos, radius, life, now(), (int) (pos.x * 31 + pos.z * 17 + now()), 0, blue));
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

	private static int glow(boolean blue) {
		return blue ? FireClientFx.GLOW_BLUE : FireClientFx.GLOW;
	}

	private static int hot(boolean blue) {
		return blue ? FireClientFx.HOT_BLUE : FireClientFx.HOT;
	}

	// ------------------------------------------------------------------ per bender

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt, boolean self) {
		boolean blue = pub.blueFire();
		float age = e.tickCount + pt;
		if (pub.visual("fire.flame_stream") != 0) {
			ConfigTree.Section s = BendingConfig.get().section("abilities.fire.flame_stream");
			jet(pose, c, e, cam, pt, age, blue, self, s.d("range"), s.d("coneRadius"), 1f);
		}
		// in a beam clash (decision 115) the clash draws the blast instead
		int inferno = ClashRenderer.inClash(e) ? 0 : pub.visual("fire.inferno_blast");
		if (inferno != 0) {
			ConfigTree.Section s = BendingConfig.get().section("abilities.fire.inferno_blast");
			if (inferno == 2) s = s.variant("noon");
			jet(pose, c, e, cam, pt, age, blue, self, s.d("range"), s.d("coneRadius"), inferno == 2 ? 2.2f : 1.5f);
		}
		if (pub.visual("fire.flame_guard") != 0) guard(pose, c, e, cam, pt, age, blue, self);
		if (pub.visual("fire.fire_slam") != 0) gathered(pose, c, e, cam, pt, age, blue);
		if (pub.visual("lightning.lightning_strike") != 0) chargeArcs(pose, c, e, cam, pt, age, blue);
	}

	/**
	 * What follows the fists of a stream every frame (the flames themselves are sprites from FireClientFx): from each
	 * fist a white-hot root of flame streaming along the aim, a bright glow at the fists, and soft light all down the
	 * cone. {@code weight} is how big the fire is (Inferno Blast more than Flame Stream).
	 */
	private static void jet(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue, boolean self,
			double range, double radius, float weight) {
		Vec3 eye = e.getEyePosition(pt);
		Vec3 dir = e.getViewVector(pt);
		double yaw = Math.toRadians(e.getViewYRot(pt));
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		// the view's own up (decision 129: in first person the fists sit low in the corners of the view whichever way it
		// looks; world up put them in the middle of it looking down)
		Vec3 up = right.cross(dir);
		Vfx.Quads band = new Vfx.Quads();
		Vfx.Quads light = new Vfx.Quads();
		double rootLen = Math.min(range * 0.45, 1.6 + 0.9 * weight);
		float flow = age * 0.21f;
		// in first person the fire roots are slimmer, so the view along the stream stays open
		float thin = self ? 0.6f : 1f;
		for (int side = -1; side <= 1; side += 2) {
			Vec3 fist = self ? eye.add(dir.scale(0.95)).add(right.scale(0.4 * side)).add(up.scale(-0.42)).subtract(cam)
					: eye.add(dir.scale(0.5)).add(right.scale(0.3 * side)).add(0, -0.35, 0).subtract(cam);
			Vec3 to = fist.add(dir.scale(rootLen)).add(right.scale(-0.3 * side * 0.8)).add(self ? up.scale(0.3) : Vec3.ZERO);
			int steps = 4;
			if (self) {
				// a strip along the aim is seen end-on from the eye: in the CI's first-person pictures each root was a flat
				// pale wedge in the middle of the view. Soft glows along the root instead (decision 129)
				for (int i = 0; i <= steps; i++) {
					float f = i / (float) steps;
					Vec3 q = fist.add(to.subtract(fist).scale(f));
					float r = (0.07f + 0.15f * f) * weight;
					light.billboard((float) q.x, (float) q.y, (float) q.z, r, r, 0f, Vfx.light(hot(blue), 0.5f * (1f - 0.6f * f)));
				}
			} else {
				for (int i = 0; i < steps; i++) {
					float f0 = i / (float) steps, f1 = (i + 1) / (float) steps;
					Vec3 a = fist.add(to.subtract(fist).scale(f0)), b = fist.add(to.subtract(fist).scale(f1));
					float w0 = (0.1f + 0.28f * f0) * weight * thin, w1 = (0.1f + 0.28f * f1) * weight * thin;
					int ca = Vfx.matter(0xFFFFFF, 0.95f * (1f - 0.6f * f0)), cb = Vfx.matter(0xFFFFFF, 0.95f * (1f - 0.6f * f1));
					// v along the jet, scrolling out: the curtain's tongues lick forward
					band.strip(a, b, w0, w1, 0f, 1f, 1f - f0 * 0.9f + flow, 1f - f1 * 0.9f + flow, ca, cb);
				}
			}
			float glowSize = (self ? 0.2f : 0.32f) * weight;
			light.billboard((float) fist.x, (float) fist.y, (float) fist.z, glowSize, glowSize, 0f, Vfx.light(hot(blue), self ? 0.45f : 0.9f));
		}
		// light down the cone, wider as it goes
		int n = 6;
		for (int k = 1; k <= n; k++) {
			double f = k / (double) n;
			Vec3 p = eye.add(dir.scale(range * f * 0.92)).add(0, -0.3 * (1 - f), 0).subtract(cam);
			float r = (float) (0.4 + radius * 1.05 * f);
			float flicker = 0.85f + 0.15f * Mth.sin(age * 1.3f + k * 2.1f);
			light.billboard((float) p.x, (float) p.y, (float) p.z, r, r, 0f, Vfx.light(glow(blue), 0.3f * flicker * (float) (1 - f * 0.55)));
		}
		band.submit(c, pose, blue ? Vfx.FIRE_BAND_BLUE : Vfx.FIRE_BAND, 2);
		light.submit(c, pose, Vfx.GLOW, 3);
	}

	/**
	 * Flame Guard (decision 128): a whirling shield of fire across the aim: two whirls of flame light spinning opposite
	 * ways, a bright rim, flames licking up all round it, and a hot heart. Fainter for its own bender in first person, so
	 * the view stays clear.
	 */
	private static void guard(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue, boolean self) {
		Vec3 look = e.getViewVector(pt);
		Vec3 p = e.getEyePosition(pt).add(look.scale(self ? 1.0 : 0.75)).add(0, -0.35, 0).subtract(cam);
		float k = self ? 0.5f : 1f;
		float x = (float) p.x, y = (float) p.y, z = (float) p.z;
		float nx = (float) look.x, ny = (float) look.y, nz = (float) look.z;
		Vfx.Quads whirl = new Vfx.Quads();
		whirl.flat(x, y, z, nx, ny, nz, 1.05f, age * 0.42f, Vfx.light(glow(blue), 0.75f * k));
		whirl.flat(x, y, z, nx, ny, nz, 0.7f, -age * 0.6f, Vfx.light(hot(blue), 0.5f * k));
		whirl.submit(c, pose, Vfx.SWIRL, 2);
		Vfx.Quads rim = new Vfx.Quads();
		rim.flat(x, y, z, nx, ny, nz, 1.12f, age * 0.2f, Vfx.light(glow(blue), 0.85f * k));
		rim.submit(c, pose, Vfx.RING, 3);
		Vfx.Quads flames = new Vfx.Quads();
		Vec3 side = look.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(look).normalize();
		int n = 12;
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / n + age * 0.42;
			Vec3 q = p.add(side.scale(Math.cos(a) * 0.95)).add(up.scale(Math.sin(a) * 0.95));
			int frame = (int) (age * 0.6f + i * 3) & 7;
			flames.billboard((float) q.x, (float) q.y + 0.08f, (float) q.z, 0.2f, 0.27f, 0f, frame, 4, 2, Vfx.matter(0xFFFFFF, 0.9f * k));
		}
		flames.submit(c, pose, blue ? Vfx.FLAME_BLUE : Vfx.FLAME, 2);
		Vfx.Quads heart = new Vfx.Quads();
		heart.billboard(x, y, z, 0.55f, 0.55f, 0f, Vfx.light(hot(blue), 0.6f * k));
		heart.submit(c, pose, Vfx.GLOW, 3);
	}

	/** The fireball held overhead between the gather and slam frames of Fire Slam: churning flames round a white heart. */
	private static void gathered(PoseStack pose, SubmitNodeCollector c, LivingEntity e, Vec3 cam, float pt, float age, boolean blue) {
		Vec3 at = e.getPosition(pt).add(0, e.getBbHeight() + 0.7, 0).subtract(cam);
		float pulse = 1.1f + 0.08f * (float) Math.sin(age * 0.9f);
		fireCluster(c, pose, at, 0.75f * pulse, age, e.getId(), blue, 1f);
	}

	/**
	 * A ball of fire of radius {@code r} at {@code at} (camera-relative): flipbook flames churning round a white-hot heart,
	 * in a halo of fire's light. {@code strength} fades it.
	 */
	static void fireCluster(SubmitNodeCollector c, PoseStack pose, Vec3 at, float r, float age, int seed, boolean blue, float strength) {
		RandomSource rnd = RandomSource.create(seed * 7919L);
		Vfx.Quads flames = new Vfx.Quads();
		int n = 9;
		for (int k = 0; k < n; k++) {
			double u = rnd.nextDouble() * 2 - 1, a = rnd.nextDouble() * Math.PI * 2 + age * (0.05 + 0.04 * k % 3), s = Math.sqrt(1 - u * u);
			float off = r * 0.42f;
			float x = (float) (at.x + s * Math.cos(a) * off), y = (float) (at.y + u * off * 0.8), z = (float) (at.z + s * Math.sin(a) * off);
			int frame = (int) (age * 0.55f + k * 5) & 7;
			float size = r * (0.62f + 0.18f * rnd.nextFloat());
			flames.billboard(x, y, z, size, size * 1.15f, (rnd.nextFloat() - 0.5f) * 0.9f, frame, 4, 2, Vfx.matter(0xFFFFFF, 0.92f * strength));
		}
		flames.submit(c, pose, blue ? Vfx.FLAME_BLUE : Vfx.FLAME, 2);
		Vfx.Quads light = new Vfx.Quads();
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		light.billboard(x, y, z, r * 0.75f, r * 0.75f, 0f, Vfx.light(hot(blue), 0.9f * strength));
		light.billboard(x, y, z, r * 2.1f, r * 2.1f, 0f, Vfx.light(glow(blue), 0.55f * strength));
		light.submit(c, pose, Vfx.GLOW, 3);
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

	/** A ring of fire racing out over the ground: a curtain of flame on a flat ring of light, lower as it spreads. */
	private static void shock(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		float ease = 1f - (1f - f) * (1f - f);
		Vec3 rel = t.a.subtract(cam);
		float r = 0.5f + ease * (t.size - 0.5f);
		float fade = 1f - f * f;
		curtain(c, pose, rel, r, (0.5f + 0.12f * t.size) * (1f - 0.7f * f), age, t.blue, fade, 0.15f);
		Vfx.Quads ring = new Vfx.Quads();
		ring.flat((float) rel.x, (float) rel.y + 0.05f, (float) rel.z, 0f, 1f, 0f, r * 1.12f, age * 0.03f, Vfx.light(glow(t.blue), 0.85f * fade));
		ring.submit(c, pose, Vfx.RING, 3);
	}

	/** The blast wave's front (Phoenix Dive): a tall curtain of fire growing at a steady pace, a lower one just behind. */
	private static void wall(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		Vec3 rel = t.a.subtract(cam);
		// it burns out over the last third of its run
		float fade = f < 0.66f ? 1f : 1f - (f - 0.66f) / 0.34f;
		for (int k = 0; k < 2; k++) {
			float r = Math.max(1f, t.size * f - k * 5f);
			curtain(c, pose, rel, r, (k == 0 ? 14f : 8f) * (0.6f + 0.4f * fade), age + k * 37f, t.blue, fade * (k == 0 ? 1f : 0.8f), 0.6f);
		}
		Vfx.Quads ring = new Vfx.Quads();
		ring.flat((float) rel.x, (float) rel.y + 0.1f, (float) rel.z, 0f, 1f, 0f, Math.max(1f, t.size * f) * 1.08f, 0f, Vfx.light(glow(t.blue), 0.7f * fade));
		ring.submit(c, pose, Vfx.RING, 3);
	}

	/**
	 * A standing ring of flame: the curtain texture round a circle of radius {@code r} (camera-relative centre), its
	 * tongues {@code height} high and licking upwards as the texture scrolls, leaning out by {@code lean} of its height.
	 */
	static void curtain(SubmitNodeCollector c, PoseStack pose, Vec3 centre, float r, float height, float age, boolean blue, float alpha, float lean) {
		if (alpha <= 0.01f || height <= 0.02f) return;
		Vfx.Quads band = new Vfx.Quads();
		int n = Mth.clamp((int) (r * 3.2f), 16, 96);
		float repeats = Math.max(2f, Math.round(r * 0.9f));
		float scroll = (age * 0.045f) % 1f;
		float[] q = band.corners();
		int color = Vfx.matter(0xFFFFFF, alpha);
		for (int i = 0; i < n; i++) {
			double a0 = i * Math.PI * 2 / n, a1 = (i + 1) * Math.PI * 2 / n;
			float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
			float rt = r + height * lean;
			float u0 = i * repeats / n, u1 = (i + 1) * repeats / n;
			float x = (float) centre.x, y = (float) centre.y, z = (float) centre.z;
			put(q, 0, x + c0 * r, y, z + s0 * r, u0, 1f + scroll);
			put(q, 1, x + c1 * r, y, z + s1 * r, u1, 1f + scroll);
			put(q, 2, x + c1 * rt, y + height, z + s1 * rt, u1, scroll);
			put(q, 3, x + c0 * rt, y + height, z + s0 * rt, u0, scroll);
			band.add(color);
		}
		band.submit(c, pose, blue ? Vfx.FIRE_BAND_BLUE : Vfx.FIRE_BAND, 2);
	}

	private static void put(float[] q, int k, float x, float y, float z, float u, float v) {
		q[k * 5] = x;
		q[k * 5 + 1] = y;
		q[k * 5 + 2] = z;
		q[k * 5 + 3] = u;
		q[k * 5 + 4] = v;
	}

	/** An explosion's fireball: it swells fast, churns, rises a little and fades (slowly at first, so a big one lasts). */
	private static void blast(PoseStack pose, SubmitNodeCollector c, Transient t, float f, float age, Vec3 cam) {
		float ease = 1f - (1f - f) * (1f - f) * (1f - f);
		float s = (0.3f + 0.7f * ease) * t.size;
		Vec3 rel = t.a.subtract(cam).add(0, s * 0.25f + f * t.size * 0.3f, 0);
		float fade = 1f - f * f;
		fireCluster(c, pose, rel, s, age, t.seed, t.blue, fade);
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
