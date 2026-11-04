package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import org.joml.Quaternionf;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Element;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Everything elite mode draws in the world (decision 119), for every viewer: the four entry scenes (water drops
 * gathering round the bender, the beam of wind striking down on them, the fire wrapping them, the spikes and boulders
 * burying them), the Tide Bubble round its holder, the Ring Tide's wave, ice and rock spikes of real blocks
 * ({@link BlockShapes}, decision 120), the Hailstorm's cloud and falling spikes, the Sky Lance, the Hand Cannon's
 * blast through its target, the Tempest Wall, the Undertow Strike's pull, the Fire Geyser, the Crushing Walls and the
 * Fair Duel's platform rising and sinking. Each is a short-lived record started by a server burst (see EliteFx) and
 * drawn from its age, so it needs nothing more from the server.
 */
public final class EliteRenderer {
	public enum Kind {
		ENTRY, RING_TIDE, ICE_SPIKE, ROCK_SPIKE, HAILSTORM, SKY_LANCE, PALM_BLAST, TEMPEST_WALL, PULL, GEYSER, WALLS, PLATFORM,
		BUBBLE_BURST, HAIL_SPEAR, STORM_FLASH, SKY_MARK, PALM_CHARGE, CHEST_BURST, GRAB, FIST
	}

	/** One effect: where, which way, how big, how long; {@code a}/{@code b} are kind-specific numbers; {@code entity} what it follows. */
	public record Effect(Kind kind, Vec3 pos, Vec3 dir, float size, float life, long start, int seed, float a, float b, int entity) {
	}

	private static final List<Effect> EFFECTS = new ArrayList<>();
	private static final float TAU = (float) (Math.PI * 2);

	private EliteRenderer() {
	}

	public static void add(Effect e) {
		if (EFFECTS.size() > 192) EFFECTS.remove(0);
		EFFECTS.add(e);
	}

	public static List<Effect> effects() {
		return EFFECTS;
	}

	public static void clear() {
		EFFECTS.clear();
	}

	private static EntityRenderState st(float age) {
		EntityRenderState s = new EntityRenderState();
		s.ageInTicks = age;
		return s;
	}

	private static float ease(float f) {
		f = Mth.clamp(f, 0f, 1f);
		return f * f * (3 - 2 * f);
	}

	// ------------------------------------------------------------------ per bender: the Tide Bubble

	/**
	 * The Tide Bubble (decision 120: bigger and alive): a thick ball of sea water round the whole holder, wobbling,
	 * with rings of current racing round it on three tilted paths and a skin of foam, thinner as it wears.
	 */
	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt, boolean self) {
		int bubble = pub.visual("water.elite_tide_bubble");
		if (bubble == 0) return;
		float health = Mth.clamp((bubble - 1) / 100f, 0f, 1f);
		float age = e.tickCount + pt;
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()) + e.getBbHeight() * 0.5, Mth.lerp(pt, e.zo, e.getZ()))
				.subtract(cam);
		float r = Math.max(e.getBbWidth(), e.getBbHeight()) * 0.85f + 0.6f;
		int light = EarthVisualsRenderer.lightAt(e.level(), e.position());
		int alpha = (int) ((self ? 60 : 150) * (0.55f + 0.45f * health));
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f));
		// it wobbles like a drop: squashed one way, then the other
		float wob = 0.05f * Mth.sin(age * 0.23f);
		pose.scale(r * 2 * (1 + wob), r * 2 * (1 - wob), r * 2 * (1 + wob));
		WaterModels.water(c, WaterModels.blob(), st(age), pose, light, alpha << 24 | 0xFFFFFF);
		pose.scale(1.05f, 1.05f, 1.05f);
		WaterModels.foam(c, WaterModels.blob(), st(age * 1.7f), pose, light, (int) (alpha * 0.55f) << 24 | 0xFFFFFF);
		pose.popPose();
		for (int k = 0; k < 3; k++) {
			pose.pushPose();
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 60f + age * (6f + k * 2f)));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(55f + k * 35f));
			float s = r * 1.02f / 0.5f;
			pose.scale(s, 0.6f, s);
			WaterModels.foam(c, WindModels.ring(), st(age), pose, light, (int) (alpha * 1.2f) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	// ------------------------------------------------------------------ every frame

	static void render(PoseStack pose, SubmitNodeCollector c, double now, Vec3 cam, ClientLevel level) {
		float pt = (float) (now - Math.floor(now));
		float age = (float) (now % 24000.0);
		Iterator<Effect> it = EFFECTS.iterator();
		while (it.hasNext()) {
			Effect e = it.next();
			float t = (float) (now - e.start);
			if (t > e.life || t < -2) {
				it.remove();
				continue;
			}
			if (t < 0) continue;
			switch (e.kind) {
				case ENTRY -> entry(pose, c, e, t, cam, level, pt, age);
				case RING_TIDE -> ringTide(pose, c, e, t, cam, level, age);
				case ICE_SPIKE -> spike(pose, c, e, t, cam, level, true);
				case ROCK_SPIKE -> spike(pose, c, e, t, cam, level, false);
				case HAILSTORM -> hail(pose, c, e, t, cam, level, age);
				case SKY_LANCE -> lance(pose, c, e, t, cam, age);
				case PALM_BLAST -> palm(pose, c, e, t, cam, age);
				case TEMPEST_WALL -> tempest(pose, c, e, t, cam, age);
				case PULL -> pull(pose, c, e, t, cam, level, pt, age);
				case GEYSER -> geyser(pose, c, e, t, cam, age);
				case WALLS -> walls(pose, c, e, t, cam, level);
				case PLATFORM -> platform(pose, c, e, t, cam, level);
				case BUBBLE_BURST -> bubbleBurst(pose, c, e, t, cam, level, age);
				case HAIL_SPEAR -> hailSpear(pose, c, e, t, cam, level, age);
				case SKY_MARK -> skyMark(pose, c, e, t, cam, age);
				case PALM_CHARGE -> palmCharge(pose, c, e, t, cam, age);
				case CHEST_BURST -> chestBurst(pose, c, e, t, cam, age);
				case GRAB -> grab(pose, c, e, t, cam, level, pt, age);
				case FIST -> fist(pose, c, e, t, cam, level, pt, age);
				case STORM_FLASH -> glow(pose, c, e.pos.subtract(cam), e.size * (0.6f + 0.4f * (t % 2)), 0xDDEBFF, 0.9f * (1 - t / e.life), age);
			}
		}
	}

	/** Where an effect's entity is now (interpolated), or its starting point if it is gone. */
	private static Vec3 follow(Effect e, ClientLevel level, float pt) {
		Entity en = e.entity < 0 ? null : level.getEntity(e.entity);
		if (en == null) return e.pos;
		return new Vec3(Mth.lerp(pt, en.xo, en.getX()), Mth.lerp(pt, en.yo, en.getY()), Mth.lerp(pt, en.zo, en.getZ()));
	}

	private static void glow(PoseStack pose, SubmitNodeCollector c, Vec3 rel, float size, int rgb, float strength, float age) {
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		pose.scale(size, size, size);
		FireModels.glow(c, WindModels.ball(), st(age), pose, WindModels.WIND_TEXTURE, rgb, strength);
		pose.popPose();
	}

	private static void ring(PoseStack pose, SubmitNodeCollector c, Vec3 rel, float radius, float thick, int alpha, float age) {
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 17f % 360f));
		pose.scale(radius / 0.5f, thick, radius / 0.5f);
		WindModels.submit(c, WindModels.ring(), st(age), pose, Mth.clamp(alpha, 0, 255) << 24 | 0xFFFFFF);
		pose.popPose();
	}

	/** Turns the pose so +Z runs along {@code d}. */
	private static void along(PoseStack pose, Vec3 d) {
		Vec3 n = d.lengthSqr() < 1e-8 ? new Vec3(0, 0, 1) : d.normalize();
		float yaw = (float) Math.toDegrees(Math.atan2(-n.x, n.z));
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(n.y, -1, 1)));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-pitch));
	}

	/** A shaft of wind from {@code from} (camera-relative) along {@code d}, {@code length} long, {@code radius} thick. */
	private static void shaft(PoseStack pose, SubmitNodeCollector c, Vec3 from, Vec3 d, float length, float radius, float strength, float age) {
		if (length < 0.05f || strength <= 0) return;
		pose.pushPose();
		pose.translate(from.x, from.y, from.z);
		along(pose, d);
		pose.pushPose();
		pose.translate(0, 0, length * 0.5f);
		pose.scale(radius, radius, length);
		FireModels.glow(c, WindModels.ball(), st(age), pose, WindModels.WIND_TEXTURE, 0xFFFFFF, 0.95f * strength);
		pose.scale(1.7f, 1.7f, 1f);
		FireModels.glow(c, WindModels.ball(), st(age), pose, WindModels.WIND_TEXTURE, 0x9FE0FF, 0.5f * strength);
		pose.popPose();
		float step = Math.max(0.6f, radius * 2.2f);
		for (float z = step; z < length; z += step) {
			pose.pushPose();
			pose.translate(0, 0, (z + age * radius * 1.5f) % length);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 25f + z * 30f));
			float s = radius * 1.4f / 0.5f;
			pose.scale(s, 0.7f, s);
			WindModels.submit(c, WindModels.ring(), st(age), pose, (int) (180 * strength) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	}

	// ------------------------------------------------------------------ the entry scenes

	private static void entry(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float pt, float age) {
		Element el = Element.values()[Math.max(0, Math.min(Element.values().length - 1, (int) e.a))];
		float climax = e.b;
		Vec3 feet = follow(e, level, pt);
		Vec3 rel = feet.subtract(cam);
		Random rnd = new Random(e.seed);
		int light = EarthVisualsRenderer.lightAt(level, feet.add(0, 1, 0));
		switch (el) {
			case WATER -> {
				// drops of water gather out of the air and circle, growing; at the climax they fly apart
				for (int k = 0; k < 16; k++) {
					double a0 = rnd.nextDouble() * Math.PI * 2, r = 1.4 + rnd.nextDouble() * 1.1, y = 0.3 + rnd.nextDouble() * 2.1;
					float grow = ease(t / Math.max(1, climax - 6));
					double a = a0 + t * (0.05 + 0.08 * grow) * (k % 2 == 0 ? 1 : -1);
					float burst = t > climax ? (t - climax) / 8f : 0f;
					if (burst >= 1f) continue;
					double rr = r * (1 + burst * 3);
					Vec3 p = rel.add(Math.cos(a) * rr, y + Math.sin(t * 0.1 + k) * 0.15, Math.sin(a) * rr);
					float s = (0.08f + 0.3f * grow) * (1 - burst);
					pose.pushPose();
					pose.translate(p.x, p.y, p.z);
					pose.scale(s, s, s);
					WaterModels.water(c, WaterModels.blob(), st(age + k), pose, light, 0xD8FFFFFF);
					pose.popPose();
				}
			}
			case AIR -> {
				// a beam of wind strikes down onto the bender from high above and roars on, until the stamp stops it dead
				if (t > 3 && t < climax) {
					float in = Math.min(1f, (t - 3) / 3f);
					Vec3 top = rel.add(0, 70, 0);
					shaft(pose, c, top, new Vec3(0, -1, 0), 70f, 1.5f * in, in, age);
					ring(pose, c, rel.add(0, 0.1, 0), 1.8f + 0.4f * Mth.sin(t * 0.7f), 0.8f, 200, age);
				}
			}
			case FIRE -> fireEntry(pose, c, rel, t, climax, rnd, age);
			case EARTH -> earthEntry(pose, c, feet, cam, t, climax, rnd, level, light);
			default -> {
			}
		}
	}

	/**
	 * Fire entry (decision 120): flames catch at the feet and spread out of them, tongues of fire curling up and out in
	 * a widening spiral and a ring of fire running out over the ground, until they wrap the bender five blocks high; at
	 * the climax the sweep of the arms flings every tongue outwards and the fire is gone.
	 */
	private static void fireEntry(PoseStack pose, SubmitNodeCollector c, Vec3 rel, float t, float climax, Random rnd, float age) {
		float grow = (float) Math.pow(Mth.clamp(t / Math.max(1f, climax - 8), 0f, 1f), 0.75);
		float fling = t > climax ? (t - climax) / 7f : 0f;
		if (fling >= 1f) return;
		float height = 5.2f * grow;
		int tongues = 14;
		for (int k = 0; k < tongues; k++) {
			float a0 = k * TAU / tongues + rnd.nextFloat() * 0.3f;
			float tall = height * (0.7f + 0.3f * rnd.nextFloat()) * (0.92f + 0.08f * Mth.sin(age * 0.9f + k * 1.7f));
			int balls = 9;
			for (int b = 0; b < balls; b++) {
				float u = (b + 0.5f) / balls;
				float y = tall * u;
				// out of the feet and widening as it climbs, twisting round; flung far out at the climax
				float r = 0.15f + 0.42f * y * (1 - 0.35f * u) + fling * (2.5f + y);
				float a = a0 + y * 0.55f + age * 0.09f;
				float size = (0.55f + 0.5f * (1 - u)) * (0.4f + 0.6f * grow) * (1 - fling);
				if (size <= 0.02f) continue;
				pose.pushPose();
				pose.translate(rel.x + Mth.cos(a) * r, rel.y + 0.15 + y + fling * 0.8f, rel.z + Mth.sin(a) * r);
				WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 14f + k * 40f + b * 25f));
				pose.scale(size, size * 1.45f, size);
				FireModels.glow(c, WindModels.ball(), st(age + k), pose, FireModels.FIRE, u < 0.35f ? 0xFFD27A : 0xFF7A26, 0.85f * (1 - fling));
				pose.popPose();
			}
		}
		// the ring of fire running out from the feet, and the heat round the body
		float ring = Math.min(1f, t / 14f) * (1 - fling);
		for (int k = 0; k < 18; k++) {
			float a = k * TAU / 18 + age * 0.05f;
			float r = 0.4f + 1.6f * ring + fling * 3f;
			pose.pushPose();
			pose.translate(rel.x + Mth.cos(a) * r, rel.y + 0.2, rel.z + Mth.sin(a) * r);
			float sz = 0.45f * ring + 0.1f;
			pose.scale(sz, sz * 1.6f, sz);
			FireModels.glow(c, WindModels.ball(), st(age + k * 3), pose, FireModels.FIRE, 0xFF8A2A, 0.8f * ring);
			pose.popPose();
		}
		if (grow > 0.3f) glow(pose, c, rel.add(0, 1.2 + height * 0.25, 0), 1.2f + height * 0.3f, 0xFF7A26, 0.35f * grow * (1 - fling), age);
	}

	/** Where piece {@code k} of the earth entry flies once the mound blasts apart: outwards and up, spinning. */
	private static void blastPiece(PoseStack pose, Vec3 out, float tb, int k) {
		Random r = new Random(k * 7919L);
		double speed = 0.45 + r.nextDouble() * 0.45, up = 0.3 + r.nextDouble() * 0.35;
		pose.translate(out.x * speed * tb, up * tb - 0.035 * tb * tb, out.z * speed * tb);
		float spin = (8f + r.nextFloat() * 14f) * tb;
		WindModels.rotate(pose, new Quaternionf().rotateAxis((float) Math.toRadians(spin), r.nextFloat() - 0.5f, r.nextFloat() * 0.4f, r.nextFloat() - 0.5f).normalize());
		float shrink = tb > 14 ? Math.max(0f, 1 - (tb - 14) / 10f) : 1f;
		pose.scale(shrink, shrink, shrink);
	}

	/**
	 * Earth entry (decision 120): spikes of the ground's own blocks rise round the bender, each leaning in, until their
	 * tips close over the bender's head and wall them in; boulders of the same blocks crash down onto that cone until
	 * a mound covers it; it trembles; at the climax every spike and boulder is flung away, spinning.
	 */
	private static void earthEntry(PoseStack pose, SubmitNodeCollector c, Vec3 feet, Vec3 cam, float t, float climax, Random rnd, ClientLevel level,
			int light) {
		BlockPos under = BlockPos.containing(feet.x, feet.y - 0.05, feet.z);
		BlockCubes.Material[] bands = bands(Block.getId(level.getBlockState(under)), false, under);
		float tb = t > climax ? t - climax : -1f;
		if (tb > 26) return;
		float tremble = tb < 0 && t > climax - 16 ? 0.07f * (t - (climax - 16)) / 16f : 0f;
		Vec3 rel = feet.subtract(cam);
		int spikes = 11;
		float radius = 2.7f;
		for (int k = 0; k < spikes; k++) {
			// every random number is drawn before anything is skipped, so the pieces keep their shapes from frame to frame
			float a = k * TAU / spikes + (rnd.nextFloat() - 0.5f) * 0.2f;
			int h = 6 + rnd.nextInt(2);
			float rise = backOut((t - 1 - k * 1.6f) / 9f);
			if (t - 1 - k * 1.6f <= 0) continue;
			BlockShapes.Shape shape = BlockShapes.spike(h, k, k * 101 + 7);
			// leaning in so the tip ends up over the bender's head
			float lean = (float) Math.atan2(radius, h - 0.8);
			pose.pushPose();
			pose.translate(rel.x + Mth.cos(a) * radius + jitter(tremble, k, t), rel.y + jitter(tremble, k + 50, t), rel.z + Mth.sin(a) * radius);
			if (tb >= 0) blastPiece(pose, new Vec3(Mth.cos(a), 0, Mth.sin(a)), tb, k);
			WindModels.rotate(pose, new Quaternionf().rotateAxis(lean, -Mth.sin(a), 0, Mth.cos(a)));
			pose.translate(0, -(h + 1) * (1 - Math.min(1f, rise)), 0);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(90f * (k % 4)));
			pose.translate(-0.5f, 0, -0.5f);
			BlockShapes.submit(c, pose, shape, bands, light);
			pose.popPose();
		}
		int boulders = 14;
		for (int k = 0; k < boulders; k++) {
			float start = 30 + k * 2.3f;
			float a = rnd.nextFloat() * TAU;
			float hy = 2.2f + rnd.nextFloat() * 3.6f;
			float rr = radius * (1 - hy / 6.6f) + 0.9f + rnd.nextFloat() * 0.4f;
			int size = 2 + rnd.nextInt(2);
			float turn = rnd.nextInt(4) * 90f + rnd.nextFloat() * 20f, tilt = (rnd.nextFloat() - 0.5f) * 30f;
			if (t < start) continue;
			float fall = Math.min(1f, (t - start) / 7f);
			float drop = (1 - fall * fall) * 18f;
			float bounce = fall >= 1f ? Math.max(0f, 0.25f * Mth.sin((t - start - 7) * 0.9f) * (1 - (t - start - 7) / 6f)) : 0f;
			pose.pushPose();
			pose.translate(rel.x + Mth.cos(a) * rr + jitter(tremble, k + 20, t), rel.y + hy + drop + bounce, rel.z + Mth.sin(a) * rr);
			if (tb >= 0) blastPiece(pose, new Vec3(Mth.cos(a), 0, Mth.sin(a)), tb, k + 40);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(turn));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(tilt));
			BlockShapes.submit(c, pose, BlockShapes.boulder(size, k * 13 + 3), bands, light);
			pose.popPose();
		}
	}

	private static float jitter(float amount, int k, float t) {
		return amount == 0 ? 0 : amount * Mth.sin(t * 2.7f + k * 1.3f);
	}

	// ------------------------------------------------------------------ water

	/** The Tide Bubble let go: a dome of water thrown out to {@code size} and a column of spray, fading as it goes. */
	private static void bubbleBurst(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float f = t / e.life;
		float r = 1.6f + (e.size - 1.6f) * (1 - (1 - f) * (1 - f) * (1 - f));
		Vec3 rel = e.pos.subtract(cam);
		int light = EarthVisualsRenderer.lightAt(level, e.pos);
		pose.pushPose();
		pose.translate(rel.x, rel.y - 0.6, rel.z);
		pose.pushPose();
		pose.scale(r * 2, r * 1.2f, r * 2);
		WaterModels.water(c, WaterModels.blob(), st(age), pose, light, (int) (190 * (1 - f)) << 24 | 0xFFFFFF);
		pose.scale(1.03f, 1.03f, 1.03f);
		WaterModels.foam(c, WaterModels.blob(), st(age), pose, light, (int) (150 * (1 - f)) << 24 | 0xFFFFFF);
		pose.popPose();
		// the column of water shot up out of the middle: blobs stacked ever higher, thinning
		float col = Math.min(1f, t / 4f) * (1 - f);
		float top = 9f * Math.min(1f, t / 5f);
		for (int k = 0; k < 7; k++) {
			float u = k / 6f;
			pose.pushPose();
			pose.translate(0, top * u + 0.6f, 0);
			float w = (1.8f - 1.1f * u) * col + 0.15f;
			pose.scale(w, 1.6f, w);
			WaterModels.water(c, WaterModels.blob(), st(age + k), pose, light, (int) (200 * col) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		pose.popPose();
	}

	/** A ring of wave rolling outwards from the centre: wave slices round a circle whose radius grows. */
	private static void ringTide(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float expand = Math.max(1, e.a);
		float f = Math.min(1f, t / expand);
		float r = 1f + (e.size - 1f) * (1 - (1 - f) * (1 - f));
		float fade = t > expand ? 1 - (t - expand) / (e.life - expand) : 1f;
		// a towering ring of sea (decision 120): highest as it rises round the bender, still a wall when it breaks
		float height = (3.2f + 3.4f * (1 - f)) * Math.min(1f, t / 4f) * fade;
		if (height <= 0.02f) return;
		int slices = Math.max(20, (int) (r * 3.2f));
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, 1, 0));
		for (int k = 0; k < slices; k++) {
			double a = k * Math.PI * 2 / slices;
			Vec3 p = e.pos.add(Math.cos(a) * r, 0, Math.sin(a) * r).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			// face outwards: the crest leans the way it rolls
			WindModels.rotate(pose, Axis.YP.rotationDegrees((float) -Math.toDegrees(a) + 90f));
			float width = (float) (Math.PI * 2 * r / slices) * 1.25f;
			pose.scale(width, height, height);
			WaterModels.water(c, WaterModels.waveBody(), st(age), pose, light, (int) (220 * fade) << 24 | 0xFFFFFF);
			WaterModels.foam(c, WaterModels.waveFoam(), st(age), pose, light, (int) (230 * fade) << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	/** Eased out with an overshoot: a spike bursts up a little past its height and settles back. */
	private static float backOut(float f) {
		f = Mth.clamp(f, 0f, 1f) - 1f;
		return 1f + f * f * (2.7f * f + 1.7f);
	}

	/** The block bands of a rock piece torn from the ground state {@code stateId}, or of the elite ice. */
	static BlockCubes.Material[] bands(int stateId, boolean ice, BlockPos at) {
		BlockState[] layers = ice ? BlockCubes.iceLayers() : BlockCubes.layers(BlockCubes.state(stateId, Blocks.STONE.defaultBlockState()));
		return new BlockCubes.Material[] {BlockCubes.material(layers[0], at), BlockCubes.material(layers[1], at), BlockCubes.material(layers[2], at)};
	}

	/**
	 * A spike of real blocks bursting out of the ground (decision 120): one of the block spike families, picked and
	 * shaped by the burst's seed, on the world's grid and turned a quarter turn or more, so a field of them never
	 * repeats. It shoots up past its height and settles, stands, then sinks back into the ground. {@code a} is the
	 * ground's block state id (rock spikes take their blocks from it).
	 */
	private static void spike(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, boolean ice) {
		int h = Math.max(1, Math.round(e.size));
		BlockShapes.Shape shape = BlockShapes.spike(h, Math.floorMod(e.seed >> 8, BlockShapes.SPIKE_KINDS), e.seed);
		float riseTicks = 2.5f + h * 0.22f;
		float rise = backOut(t / riseTicks);
		float sinkTicks = 12f;
		float sink = t > e.life - sinkTicks ? ease((t - (e.life - sinkTicks)) / sinkTicks) : 0f;
		BlockPos ground = BlockPos.containing(e.pos.x, e.pos.y - 0.05, e.pos.z);
		double y = ground.getY() + 1 - (h + 1) * (1 - rise) - (h + 1) * sink;
		int light = EarthVisualsRenderer.lightAt(level, Vec3.atCenterOf(ground.above()));
		pose.pushPose();
		pose.translate(ground.getX() + 0.5 - cam.x, y - cam.y, ground.getZ() + 0.5 - cam.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(90f * Math.floorMod(e.seed, 4)));
		pose.translate(-0.5f, 0f, -0.5f);
		BlockShapes.submit(c, pose, shape, bands((int) e.a, ice, ground), light);
		pose.popPose();
	}

	/**
	 * The Hailstorm (decision 120): a storm cloud wheeling over the circle in dark spiral arms, its underside heavy and
	 * low, and under it a hard rain of ice spears.
	 */
	private static void hail(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float fade = Math.min(1f, Math.min(t / 14f, (e.life - t) / 18f));
		Vec3 sky = e.pos.add(0, e.b, 0);
		Random rnd = new Random(e.seed);
		int arms = 3, per = 12;
		for (int arm = 0; arm < arms; arm++) {
			for (int k = 0; k < per; k++) {
				float u = (k + 0.5f) / per;
				double a = arm * Math.PI * 2 / arms + u * 3.2 + t * 0.012 * (1.2 - u);
				double r = e.size * (0.12 + 0.95 * u);
				Vec3 p = sky.add(Math.cos(a) * r, rnd.nextDouble() * 1.8 - u * 1.2, Math.sin(a) * r).subtract(cam);
				pose.pushPose();
				pose.translate(p.x, p.y, p.z);
				WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (k % 2 == 0 ? 1.5f : -1.5f) + k * 30f));
				float sz = (float) (3.5 + rnd.nextDouble() * 3.5) * (0.6f + 0.6f * (1 - u)) * (0.5f + 0.5f * fade);
				pose.scale(sz, sz * 0.5f, sz);
				WindModels.submit(c, WindModels.ball(), st(age), pose, (int) (190 * fade) << 24 | (k % 3 == 0 ? 0x3A4252 : 0x525C6E));
				pose.popPose();
			}
		}
		// the ice spears: a hard rain of them, falling fast
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, 2, 0));
		for (int k = 0; k < 40; k++) {
			float period = 7 + rnd.nextInt(6);
			float phase = rnd.nextFloat() * period;
			double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * e.size;
			float f = ((t + phase) % period) / period;
			int cycle = (int) ((t + phase) / period);
			double jitter = ((cycle * 7919 + k * 104729) % 1000) / 1000.0;
			a += jitter * 2.0;
			Vec3 p = e.pos.add(Math.cos(a) * r, e.b * (1 - f * f), Math.sin(a) * r).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90f));
			pose.scale(0.9f, 0.9f, 1.3f);
			WaterModels.ice(c, WaterModels.spike(), st(age), pose, light, (int) (235 * fade) << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	/** A giant spear of ice dropping out of the storm onto {@code pos} over {@code b} ticks, faster and faster. */
	private static void hailSpear(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float f = Math.min(1f, t / Math.max(1f, e.b));
		Vec3 at = e.pos.add(0, e.a * (1 - f * f) + 1.5, 0).subtract(cam);
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, 2, 0));
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		WindModels.rotate(pose, Axis.XP.rotationDegrees(90f));
		pose.scale(3.2f, 3.2f, 4.2f);
		WaterModels.ice(c, WaterModels.spike(), st(age), pose, light, 0xF0FFFFFF);
		pose.popPose();
		// its frosty wake
		shaft(pose, c, at, new Vec3(0, 1, 0), Math.min(12f, e.a * f), 0.6f, 0.4f, age);
	}

	// ------------------------------------------------------------------ air

	/** Before the Sky Lance falls: the clouds wheel open high over the spot and the wind whirls on the ground under it. */
	private static void skyMark(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = Mth.clamp(t / Math.max(1f, e.a), 0f, 1f);
		Vec3 ground = e.pos.subtract(cam);
		ring(pose, c, ground.add(0, 0.15, 0), e.size * (2.4f - 1.4f * f), 0.6f, (int) (120 + 120 * f), age * 3);
		ring(pose, c, ground.add(0, 0.6, 0), e.size * (1.8f - 0.9f * f), 0.5f, (int) (80 + 120 * f), -age * 4);
		Vec3 sky = ground.add(0, 42, 0);
		for (int k = 0; k < 14; k++) {
			double a = k * Math.PI * 2 / 14 + age * 0.08;
			double r = e.size * (1.2 + 2.6 * f);
			pose.pushPose();
			pose.translate(sky.x + Math.cos(a) * r, sky.y, sky.z + Math.sin(a) * r);
			pose.scale(3.5f, 1.4f, 3.5f);
			WindModels.submit(c, WindModels.ball(), st(age), pose, (int) (150 * f) << 24 | 0xC8D2E0);
			pose.popPose();
		}
		glow(pose, c, sky, e.size * 2.2f * f, 0xFFFFFF, 0.7f * f, age);
	}

	/** The Sky Lance (decision 120: heavier): a thick shaft of wind out of the opened sky, a blinding foot and a ring of dust. */
	private static void lance(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = t / e.life;
		float in = Math.min(1f, t / 2f);
		float thick = (1 - f) * (1 - f) * in;
		Vec3 ground = e.pos.subtract(cam);
		shaft(pose, c, ground.add(0, 90, 0), new Vec3(0, -1, 0), 90f, e.size * 0.9f * thick + 0.2f, 1 - f, age);
		glow(pose, c, ground.add(0, 0.5, 0), e.size * (1.2f + 1.5f * f), 0xE8F4FF, 0.95f * (1 - f), age);
		ring(pose, c, ground.add(0, 0.1, 0), e.size * (0.6f + f * 2.6f), 0.8f, (int) (240 * (1 - f)), age);
		ring(pose, c, ground.add(0, 0.4, 0), e.size * (0.4f + f * 1.6f), 1.2f, (int) (200 * (1 - f)), -age);
	}

	/**
	 * Under the Hand Cannon's palm, through the slow motion (decision 120): the wind drawn in from all round into a knot
	 * at the palm, rings closing on it ever tighter and faster, brighter and brighter until the blast.
	 */
	private static void palmCharge(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = Mth.clamp(t / Math.max(1f, e.life), 0f, 1f);
		Vec3 at = e.pos.subtract(cam);
		for (int k = 0; k < 4; k++) {
			float u = ((t * (0.04f + 0.08f * f) + k / 4f) % 1f);
			float r = 1.6f * (1 - u) + 0.15f;
			pose.pushPose();
			pose.translate(at.x, at.y, at.z);
			along(pose, e.dir);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (8 + 20 * f) + k * 45));
			float s = r / 0.5f;
			pose.scale(s, 0.5f, s);
			WindModels.submit(c, WindModels.ring(), st(age), pose, (int) (60 + 160 * u * (0.4f + 0.6f * f)) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		glow(pose, c, at, 0.25f + 0.45f * f, 0xFFFFFF, 0.4f + 0.6f * f, age);
	}

	/**
	 * The wind out of the Hand Cannon's target's chest, in slow motion (decision 120): a cone of wind punching out
	 * along {@code dir}, rings of shock riding out on it one after another, slowly, as if time itself were held.
	 */
	private static void chestBurst(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = Mth.clamp(t / e.life, 0f, 1f);
		float slow = 1 - (1 - f) * (1 - f);
		Vec3 d = e.dir.normalize();
		Vec3 from = e.pos.subtract(cam);
		float len = e.size * (0.25f + 0.75f * slow);
		shaft(pose, c, from, d, len, 0.25f + 0.55f * slow, 1 - f * f, age * 0.3f);
		glow(pose, c, from, 0.6f + 0.6f * (1 - f), 0xFFFFFF, 1 - f, age);
		for (int k = 0; k < 5; k++) {
			float u = Mth.clamp(slow * 1.3f - k * 0.16f, 0f, 1f);
			if (u <= 0) continue;
			Vec3 p = from.add(d.scale(0.2 + u * e.size * 0.8));
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			along(pose, d);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			float s = (0.4f + u * 2.4f) / 0.5f;
			pose.scale(s, 0.8f, s);
			WindModels.submit(c, WindModels.ring(), st(age), pose, (int) (230 * (1 - u) * (1 - f * 0.5f)) << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	/** Undertow Strike's grab (decision 120): streamers of wind racing out from the hand and coiling round the far target. */
	private static void grab(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float pt, float age) {
		Vec3 target = follow(e, level, pt).add(0, 1.0, 0);
		Vec3 d = target.subtract(e.pos);
		float reach = Math.min(1f, t / 5f);
		float fade = 1 - Mth.clamp((t - e.life + 6) / 6f, 0f, 1f);
		for (int k = 0; k < 3; k++) {
			Vec3 off = new Vec3(Mth.sin(age * 0.3f + k * 2.1f) * 0.25, Mth.cos(age * 0.25f + k * 2.1f) * 0.25, 0);
			shaft(pose, c, e.pos.add(off).subtract(cam), d, (float) d.length() * reach, 0.12f, 0.6f * fade, age + k * 9);
		}
		if (reach >= 1f) {
			ring(pose, c, target.subtract(cam).add(0, -0.4, 0), 0.8f, 1.0f, (int) (220 * fade), age * 3);
			ring(pose, c, target.subtract(cam).add(0, 0.3, 0), 0.7f, 0.8f, (int) (200 * fade), -age * 3);
		}
	}

	/** The wind coiling round the bender's cocked fist through the Undertow Strike's slow motion (decision 120). */
	private static void fist(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float pt, float age) {
		Vec3 body = follow(e, level, pt);
		Vec3 d = e.dir.normalize();
		Vec3 right = new Vec3(-d.z, 0, d.x);
		Vec3 fist = body.add(0, 1.05, 0).subtract(d.scale(0.35)).subtract(right.scale(0.45)).subtract(cam);
		float f = Mth.clamp(t / Math.max(1f, e.life), 0f, 1f);
		for (int k = 0; k < 3; k++) {
			pose.pushPose();
			pose.translate(fist.x, fist.y, fist.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (10 + 15 * f) + k * 120));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(60 + k * 20));
			float s = (0.5f - 0.25f * f + k * 0.08f) / 0.5f;
			pose.scale(s, 0.6f, s);
			WindModels.submit(c, WindModels.ring(), st(age), pose, (int) (120 + 120 * f) << 24 | 0xFFFFFF);
			pose.popPose();
		}
		glow(pose, c, fist, 0.2f + 0.3f * f, 0xFFFFFF, 0.3f + 0.6f * f, age);
	}

	/** The Hand Cannon's blast into the back: a short, blinding flash at the palm, rings slammed into the target. */
	private static void palm(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = t / e.life;
		Vec3 from = e.pos.subtract(e.dir.normalize().scale(0.8)).subtract(cam);
		shaft(pose, c, from, e.dir, e.size * (0.4f + 0.6f * Math.min(1, t / 2f)), 0.35f + 0.25f * (1 - f), 1 - f, age);
		glow(pose, c, e.pos.subtract(cam), 0.9f * (1 - f) + 0.3f, 0xFFFFFF, 1 - f, age);
		for (int k = 0; k < 3; k++) {
			Vec3 p = e.pos.add(e.dir.normalize().scale(0.6 + k * 0.9 + f * 2)).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			along(pose, e.dir);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90));
			float s = (0.5f + k * 0.4f + f * 1.5f) / 0.5f;
			pose.scale(s, 0.8f, s);
			WindModels.submit(c, WindModels.ring(), st(age), pose, (int) (230 * (1 - f)) << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	/** How far the Tempest Wall's front has run {@code t} ticks after the release (the server's own formula). */
	public static float tempestFront(float len, float t) {
		float grow = BendingConfig.get().f("abilities.air.elite_tempest_wall.growTicks");
		return len * (float) Math.pow(Math.min(1f, (t + 1) / Math.max(1f, grow)), 0.7);
	}

	/** Half the Tempest Wall's width {@code along} blocks out from the fists. */
	public static float tempestHalfWidth(float width, float along) {
		ConfigTree.Section cfg = BendingConfig.get().section("abilities.air.elite_tempest_wall");
		float start = cfg.f("startWidth") / 2, full = width / 2;
		return start + (full - start) * Mth.clamp(along / Math.max(1f, cfg.f("spreadDistance")), 0f, 1f);
	}

	/**
	 * The Tempest Wall (decision 120): the blast leaves the joined fists as a blinding knot of wind and fans out, lanes
	 * of wind spreading apart and climbing until, {@code spreadDistance} out, they are a wall {@code size} wide; its
	 * front races out along {@code dir} (its length) in a fraction of a second, then it roars on for its life.
	 */
	private static void tempest(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		ConfigTree.Section cfg = BendingConfig.get().section("abilities.air.elite_tempest_wall");
		float spread = Math.max(2f, cfg.f("spreadDistance"));
		float fade = Mth.clamp((e.life - t) / 10f, 0f, 1f);
		float len = (float) e.dir.length();
		Vec3 d = e.dir.normalize();
		Vec3 side = new Vec3(-d.z, 0, d.x);
		float front = tempestFront(len, t);
		Vec3 fists = e.pos.add(0, 1.2, 0).add(d.scale(0.8));
		int lanes = 11, rows = 3;
		for (int k = 0; k < lanes; k++) {
			float across = (k + 0.5f) / lanes - 0.5f;
			for (int row = 0; row < rows; row++) {
				Vec3 bend = e.pos.add(d.scale(spread)).add(side.scale(across * e.size)).add(0, 1.5 + row * 5.5, 0);
				Vec3 seg = bend.subtract(fists);
				float reach1 = Mth.clamp((front - 0.8f) / (spread - 0.8f), 0f, 1f);
				shaft(pose, c, fists.subtract(cam), seg, (float) seg.length() * reach1, 1.1f + row * 0.2f, 0.6f * fade, age + k * 7 + row * 3);
				if (front > spread) {
					shaft(pose, c, bend.subtract(cam), d, front - spread, 2.3f, 0.55f * fade, age + k * 5 + row * 11);
				}
			}
		}
		// the knot of wind at the fists, brightest as it leaves them
		float burst = Math.max(0f, 1 - t / 10f);
		glow(pose, c, fists.subtract(cam), 1.2f + 2.5f * burst, 0xFFFFFF, 0.6f * burst + 0.2f * fade, age);
		ring(pose, c, fists.subtract(cam), 1.5f + t * 0.8f, 1.0f, (int) (230 * burst), age);
		// the front, rolling ahead as wide as the fan is there
		float half = tempestHalfWidth(e.size, front);
		Vec3 f = e.pos.add(d.scale(front)).subtract(cam);
		pose.pushPose();
		pose.translate(f.x, f.y + 1 + 6 * Math.min(1f, front / spread), f.z);
		along(pose, d);
		pose.scale(half * 2, 2 + 12 * Math.min(1f, front / spread), 3f);
		WindModels.submit(c, WindModels.ball(), st(age), pose, (int) (130 * fade) << 24 | 0xFFFFFF);
		pose.popPose();
	}

	/** The Undertow Strike's pull: streaks of wind from the bender's hand to the target as it is dragged in. */
	private static void pull(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float pt, float age) {
		Vec3 target = follow(e, level, pt).add(0, 1.0, 0);
		Vec3 hand = e.pos;
		Vec3 d = target.subtract(hand);
		float fade = 1 - t / e.life;
		shaft(pose, c, hand.subtract(cam), d, (float) d.length(), 0.25f, 0.7f * fade, age);
		ring(pose, c, target.subtract(cam), 0.9f, 1.2f, (int) (200 * fade), age * 2);
	}

	// ------------------------------------------------------------------ fire

	/** Where lava bomb {@code k} of a geyser is {@code tb} ticks after the eruption (null once it has landed). */
	public static Vec3 lavaBomb(Effect e, int k, float tb) {
		Random r = new Random(e.seed * 31L + k + (long) (e.pos.x * 73856093) ^ (long) (e.pos.z * 19349663));
		double a = r.nextDouble() * Math.PI * 2, out = 0.18 + r.nextDouble() * 0.22, up = 0.75 + r.nextDouble() * 0.45;
		double y = e.pos.y + e.size * 0.6 + up * tb - 0.05 * tb * tb;
		if (tb < 0 || y < e.pos.y && tb > 4) return null;
		return new Vec3(e.pos.x + Math.cos(a) * out * tb, y, e.pos.z + Math.sin(a) * out * tb);
	}

	/**
	 * The Fire Geyser (decision 120: a real eruption): glowing cracks run out over the ground from the spot while it
	 * rumbles, then a column of fire roars up {@code size} high, wide at its foot, with a ring of flame round it, and
	 * throws lava bombs out in arcs that splash down in fire.
	 */
	private static void geyser(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float rumble = e.a, erupt = e.b;
		Vec3 g = e.pos.subtract(cam);
		boolean blue = FireModels.isBlue(e.seed);
		int rgb = blue ? 0x5FA8FF : 0xFF8A2A;
		Identifier tex = blue ? FireModels.FIRE_BLUE : FireModels.FIRE;
		float te = t - rumble;
		float fade = te > erupt ? Math.max(0f, 1 - (te - erupt) / 10f) : 1f;
		// the cracks: lines of glow running out over the ground
		Random rnd = new Random(e.seed);
		float crack = Mth.clamp(t / Math.max(1f, rumble), 0f, 1f) * fade;
		for (int k = 0; k < 7; k++) {
			double a = k * Math.PI * 2 / 7 + rnd.nextDouble() * 0.5;
			float len = (2.5f + rnd.nextFloat() * 2.5f) * crack;
			for (float d = 0.4f; d < len; d += 0.45f) {
				double wob = Math.sin(d * 2.1 + k) * 0.25;
				pose.pushPose();
				pose.translate(g.x + Math.cos(a + wob / Math.max(1, d)) * d, g.y + 0.04, g.z + Math.sin(a + wob / Math.max(1, d)) * d);
				pose.scale(0.32f, 0.06f, 0.32f);
				FireModels.glow(c, WindModels.ball(), st(age), pose, tex, rgb, 0.9f * crack);
				pose.popPose();
			}
		}
		if (t < rumble) {
			glow(pose, c, g.add(0, 0.05, 0), 0.8f + 1.2f * t / rumble, rgb, 0.5f + 0.4f * t / rumble, age);
			return;
		}
		float h = e.size * Math.min(1f, te / 3f) * fade;
		for (float y = 0; fade > 0 && y < h; y += 0.65f) {
			float u = y / Math.max(1, e.size);
			float w = 1.9f - 0.7f * u + 0.18f * Mth.sin(age * 0.8f + y * 2);
			pose.pushPose();
			pose.translate(g.x, g.y + y, g.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 20f + y * 35f));
			pose.scale(w, 1.15f, w);
			FireModels.glow(c, WindModels.ball(), st(age), pose, tex, u < 0.3f ? 0xFFD27A : rgb, 0.95f * fade);
			pose.popPose();
		}
		// the crown where it spills over, and the ring of flame at its foot
		if (fade > 0) glow(pose, c, g.add(0, h, 0), 2.6f * fade, rgb, 0.7f * fade, age);
		for (int k = 0; fade > 0 && k < 16; k++) {
			double a = k * Math.PI * 2 / 16 + age * 0.06;
			pose.pushPose();
			pose.translate(g.x + Math.cos(a) * 2.6, g.y + 0.3, g.z + Math.sin(a) * 2.6);
			pose.scale(0.6f, 1.1f, 0.6f);
			FireModels.glow(c, WindModels.ball(), st(age + k), pose, tex, rgb, 0.8f * fade);
			pose.popPose();
		}
		for (int k = 0; k < 10; k++) {
			Vec3 b = lavaBomb(e, k, te - k * 2.5f);
			if (b == null) continue;
			glow(pose, c, b.subtract(cam), 0.55f, rgb, 0.95f, age + k);
		}
	}

	// ------------------------------------------------------------------ earth

	/**
	 * Crushing Walls (decision 120): two walls of the ground's own blocks, {@code wallLength} long and up to
	 * {@code wallHeight} high with broken tops, tear up out of the ground {@code size} blocks either side of the line
	 * (which runs along a compass direction, so they sit on the block grid), then slam together on it; a moment later
	 * they sink back. {@code a}: the tick of the slam; {@code b}: the ground's block state id.
	 */
	private static void walls(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level) {
		ConfigTree.Section cfg = BendingConfig.get().section("abilities.earth.elite_crushing_walls");
		int length = Math.max(2, cfg.i("wallLength")), height = Math.max(2, cfg.i("wallHeight")), thick = 2;
		Vec3 d = e.dir.normalize();
		float rise = backOut(t / 7f);
		float slam = t < e.a ? 0 : Mth.clamp((t - e.a) / 3f, 0f, 1f);
		slam = slam * slam;
		float sink = t > e.life - 14 ? ease((t - (e.life - 14)) / 14f) : 0f;
		BlockPos origin = BlockPos.containing(e.pos.x, e.pos.y + 0.05, e.pos.z);
		BlockCubes.Material[] bands = bands((int) e.b, false, origin.below());
		int light = EarthVisualsRenderer.lightAt(level, Vec3.atCenterOf(origin));
		float phi = (float) Math.atan2(-d.z, d.x);
		for (int s = -1; s <= 1; s += 2) {
			float off = e.size * (1 - slam);
			pose.pushPose();
			pose.translate(origin.getX() - cam.x, origin.getY() - cam.y - (height + 1) * (1 - Math.min(1f, rise)) - (height + 1) * sink, origin.getZ() - cam.z);
			WindModels.rotate(pose, new Quaternionf().rotationY(phi));
			pose.translate(0f, 0f, s > 0 ? off : -(off + thick));
			BlockShapes.submit(c, pose, BlockShapes.wall(length, height, thick, e.seed + s), bands, light);
			pose.popPose();
		}
	}

	/**
	 * The Fair Duel's platform moving (decision 120): the very duel stone the real platform is built of, block by block
	 * on the arena's grid, its top going from {@code pos.y} by {@code a} blocks over its life with the same easing the
	 * fighters ride, so it meets the real platform exactly at the top and leaves it exactly when it sinks.
	 */
	private static void platform(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level) {
		float f = ease(t / Math.max(1f, e.b));
		double top = e.pos.y + e.a * f;
		BlockShapes.Shape slab = BlockShapes.slab(Math.max(2, (int) e.size));
		BlockPos at = BlockPos.containing(e.pos.x, top, e.pos.z);
		BlockCubes.Material m = BlockCubes.material(com.avatarbending.registry.ModBlocks.ARENA_STONE.defaultBlockState(), at);
		pose.pushPose();
		pose.translate(e.pos.x - cam.x, top - 1 - cam.y, e.pos.z - cam.z);
		BlockShapes.submit(c, pose, slab, new BlockCubes.Material[] {m}, EarthVisualsRenderer.lightAt(level, new Vec3(e.pos.x, top + 0.5, e.pos.z)));
		pose.popPose();
	}
}
