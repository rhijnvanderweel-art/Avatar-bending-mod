package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.model.MeshAsset;

/**
 * Everything elite mode draws in the world (decision 119), for every viewer: the four entry scenes (water drops
 * gathering round the bender, the beam of wind striking down on them, the fire wrapping them, the spikes and boulders
 * burying them), the Tide Bubble round its holder, the Ring Tide's wave, ice and rock spikes (Blender meshes, see
 * {@code tools/blender/build_shells.py}), the Hailstorm's cloud and falling spikes, the Sky Lance, the Hand Cannon's
 * blast through its target, the Tempest Wall, the Undertow Strike's pull, the Fire Geyser, the Crushing Walls and the
 * Fair Duel's platform rising and sinking. Each is a short-lived record started by a server burst (see EliteFx) and
 * drawn from its age, so it needs nothing more from the server.
 */
public final class EliteRenderer {
	public enum Kind {
		ENTRY, RING_TIDE, ICE_SPIKE, ROCK_SPIKE, HAILSTORM, SKY_LANCE, PALM_BLAST, TEMPEST_WALL, PULL, GEYSER, WALLS, PLATFORM,
		BUBBLE_BURST
	}

	/** One effect: where, which way, how big, how long; {@code a}/{@code b} are kind-specific numbers; {@code entity} what it follows. */
	public record Effect(Kind kind, Vec3 pos, Vec3 dir, float size, float life, long start, int seed, float a, float b, int entity) {
	}

	private static final List<Effect> EFFECTS = new ArrayList<>();
	private static final Identifier ROCK_SPIKE = AvatarBending.id("models/mesh/elite_rock_spike.abm");
	private static final Identifier ICE_SPIKE = AvatarBending.id("models/mesh/elite_ice_spike.abm");
	private static final Identifier ROCK_TEX = AvatarBending.id("textures/entity/earth/stone_armor_rock.png");
	private static final Identifier ICE_TEX = AvatarBending.id("textures/entity/water/freeze_ice.png");

	private EliteRenderer() {
	}

	public static void add(Effect e) {
		if (EFFECTS.size() > 96) EFFECTS.remove(0);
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

	static void bender(PoseStack pose, SubmitNodeCollector c, LivingEntity e, PublicBenderState pub, Vec3 cam, float pt, boolean self) {
		int bubble = pub.visual("water.elite_tide_bubble");
		if (bubble == 0) return;
		float health = Mth.clamp((bubble - 1) / 100f, 0f, 1f);
		float age = e.tickCount + pt;
		Vec3 at = new Vec3(Mth.lerp(pt, e.xo, e.getX()), Mth.lerp(pt, e.yo, e.getY()) + e.getBbHeight() * 0.5, Mth.lerp(pt, e.zo, e.getZ()))
				.subtract(cam);
		float r = Math.max(e.getBbWidth(), e.getBbHeight()) * 0.75f + 0.35f + 0.04f * Mth.sin(age * 0.2f);
		int light = EarthVisualsRenderer.lightAt(e.level(), e.position());
		pose.pushPose();
		pose.translate(at.x, at.y, at.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 3f));
		pose.scale(r * 2, r * 2, r * 2);
		int alpha = (int) ((self ? 70 : 140) * (0.55f + 0.45f * health));
		WaterModels.water(c, WaterModels.blob(), st(age), pose, light, alpha << 24 | 0xFFFFFF);
		pose.scale(1.04f, 1.04f, 1.04f);
		WaterModels.foam(c, WaterModels.blob(), st(age), pose, light, (int) (alpha * 0.5f) << 24 | 0xFFFFFF);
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

	private static void mesh(PoseStack pose, SubmitNodeCollector c, Identifier id, Identifier tex, boolean ice, float frame, float alpha, int light) {
		MeshAsset m = MeshAsset.get(id);
		if (m == null) return;
		if (ice) {
			c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(tex), (p, buffer) -> m.submitSorted(p, buffer, frame, 0, 0, 0xFFFFFF, alpha, light));
		} else {
			c.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(tex), (p, buffer) -> m.submit(p, buffer, frame, 0, 0, 0xFFFFFF, 1f, light));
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
			case FIRE -> {
				// fire catches at the feet and climbs until it wraps the bender five blocks high; the arms sweep it away
				float h = t < climax ? 5.2f * (float) Math.pow(Math.min(1f, t / (climax - 8)), 0.8) : 5.2f * Math.max(0f, 1 - (t - climax) / 4f);
				if (h > 0.05f) {
					for (float y = 0; y < h; y += 0.55f) {
						float w = 1.05f - 0.12f * (y / 5.2f) + 0.08f * Mth.sin(age * 0.6f + y * 3);
						pose.pushPose();
						pose.translate(rel.x, rel.y + y + 0.3, rel.z);
						WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 12f + y * 40f));
						pose.scale(w, 0.9f, w);
						FireModels.glow(c, WindModels.ball(), st(age), pose, FireModels.FIRE, 0xFF8A2A, 0.9f);
						pose.popPose();
					}
				}
			}
			case EARTH -> earthEntry(pose, c, rel, t, climax, rnd, light, age);
			default -> {
			}
		}
	}

	/** Spikes close in round the bender, boulders bury it all, then everything flies apart. */
	private static void earthEntry(PoseStack pose, SubmitNodeCollector c, Vec3 rel, float t, float climax, Random rnd, int light, float age) {
		int spikes = 10;
		float blast = t > climax ? (t - climax) : -1;
		for (int k = 0; k < spikes; k++) {
			double a = k * Math.PI * 2 / spikes;
			float rise = ease((t - 2 - k) / 18f);
			if (rise <= 0) continue;
			Vec3 base = rel.add(Math.cos(a) * 2.0, 0, Math.sin(a) * 2.0);
			pose.pushPose();
			if (blast >= 0) {
				float f = blast / 20f;
				if (f >= 1f) {
					pose.popPose();
					continue;
				}
				base = base.add(Math.cos(a) * blast * 0.6, blast * 0.5 - blast * blast * 0.03, Math.sin(a) * blast * 0.6);
			}
			pose.translate(base.x, base.y, base.z);
			// leaning in over the bender
			WindModels.rotate(pose, Axis.YP.rotationDegrees((float) Math.toDegrees(-a) - 90f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(blast >= 0 ? -30f - blast * 9f : -24f));
			float s = 3.6f * rise;
			pose.scale(s * 0.55f, s, s * 0.55f);
			mesh(pose, c, ROCK_SPIKE, ROCK_TEX, false, 0, 1f, light);
			pose.popPose();
		}
		for (int k = 0; k < 9; k++) {
			float start = 30 + k * 3.5f;
			if (t < start) continue;
			double a = rnd.nextDouble() * Math.PI * 2, r = rnd.nextDouble() * 1.4;
			float fall = Math.min(1f, (t - start) / 8f);
			Vec3 rest = rel.add(Math.cos(a) * r, 2.6 + rnd.nextDouble() * 1.2, Math.sin(a) * r);
			Vec3 at = rest.add(0, (1 - fall * fall) * 16, 0);
			if (blast >= 0) {
				float f = blast / 20f;
				if (f >= 1f) continue;
				at = at.add(Math.cos(a) * blast * 0.8, blast * 0.7 - blast * blast * 0.04, Math.sin(a) * blast * 0.8);
			}
			pose.pushPose();
			pose.translate(at.x, at.y, at.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(k * 47f + (blast >= 0 ? blast * 20 : 0)));
			float s = 1.3f + (k % 3) * 0.3f;
			pose.scale(s, s, s);
			EarthModels.rock(c, EarthModels.boulder(), st(age), pose, light);
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ water

	private static void bubbleBurst(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float f = t / e.life;
		float r = 1.2f + (e.size - 1.2f) * (1 - (1 - f) * (1 - f));
		Vec3 rel = e.pos.subtract(cam);
		pose.pushPose();
		pose.translate(rel.x, rel.y, rel.z);
		pose.scale(r * 2, r * 1.4f, r * 2);
		WaterModels.water(c, WaterModels.blob(), st(age), pose, EarthVisualsRenderer.lightAt(level, e.pos), (int) (170 * (1 - f)) << 24 | 0xFFFFFF);
		pose.popPose();
	}

	/** A ring of wave rolling outwards from the centre: wave slices round a circle whose radius grows. */
	private static void ringTide(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float expand = Math.max(1, e.a);
		float f = Math.min(1f, t / expand);
		float r = 1f + (e.size - 1f) * (1 - (1 - f) * (1 - f));
		float fade = t > expand ? 1 - (t - expand) / (e.life - expand) : 1f;
		float height = (1.1f + 0.9f * (1 - f)) * fade;
		if (height <= 0.02f) return;
		int slices = Math.max(16, (int) (r * 5));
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

	/** An ice or rock spike bursting out of the ground: up fast, stands, sinks back. */
	private static void spike(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, boolean ice) {
		float rise = ease(t / 3f);
		float sink = t > e.life - 10 ? (t - (e.life - 10)) / 10f : 0f;
		Vec3 rel = e.pos.subtract(cam).add(0, -sink * e.size, 0);
		Random rnd = new Random(e.seed);
		pose.pushPose();
		pose.translate(rel.x, rel.y - 0.3, rel.z);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(rnd.nextFloat() * 360f));
		WindModels.rotate(pose, Axis.XP.rotationDegrees((rnd.nextFloat() - 0.5f) * 16f));
		float s = e.size * rise;
		pose.scale(s * (ice ? 0.5f : 0.6f), s, s * (ice ? 0.5f : 0.6f));
		mesh(pose, c, ice ? ICE_SPIKE : ROCK_SPIKE, ice ? ICE_TEX : ROCK_TEX, ice, 0, 0.9f, EarthVisualsRenderer.lightAt(level, e.pos.add(0, 1, 0)));
		pose.popPose();
	}

	/** The Hailstorm: a dark cloud over the circle, rain, and ice spikes falling everywhere under it. */
	private static void hail(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level, float age) {
		float fade = Math.min(1f, Math.min(t / 10f, (e.life - t) / 15f));
		Vec3 sky = e.pos.add(0, e.b, 0);
		Random rnd = new Random(e.seed);
		// the cloud: dark wind balls in a flat sheet
		for (int k = 0; k < 14; k++) {
			double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * e.size;
			Vec3 p = sky.add(Math.cos(a) * r, rnd.nextDouble() * 1.5, Math.sin(a) * r).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * (k % 2 == 0 ? 1.5f : -1.5f)));
			float s = (float) (3 + rnd.nextDouble() * 3);
			pose.scale(s, s * 0.45f, s);
			WindModels.submit(c, WindModels.ball(), st(age), pose, (int) (150 * fade) << 24 | 0x5A6478);
			pose.popPose();
		}
		// falling spikes
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, 2, 0));
		for (int k = 0; k < 26; k++) {
			float period = 10 + rnd.nextInt(8);
			float phase = rnd.nextFloat() * period;
			double a = rnd.nextDouble() * Math.PI * 2, r = Math.sqrt(rnd.nextDouble()) * e.size;
			float f = ((t + phase) % period) / period;
			int cycle = (int) ((t + phase) / period);
			double jitter = ((cycle * 7919 + k * 104729) % 1000) / 1000.0;
			a += jitter * 2.0;
			Vec3 p = e.pos.add(Math.cos(a) * r, e.b * (1 - f), Math.sin(a) * r).subtract(cam);
			pose.pushPose();
			pose.translate(p.x, p.y, p.z);
			WindModels.rotate(pose, Axis.XP.rotationDegrees(90f));
			pose.scale(0.7f, 0.7f, 0.9f);
			WaterModels.ice(c, WaterModels.spike(), st(age), pose, light, (int) (230 * fade) << 24 | 0xFFFFFF);
			pose.popPose();
		}
	}

	// ------------------------------------------------------------------ air

	private static void lance(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float f = t / e.life;
		float in = Math.min(1f, t / 2f);
		float thick = (1 - f) * (1 - f) * in;
		Vec3 ground = e.pos.subtract(cam);
		shaft(pose, c, ground.add(0, 80, 0), new Vec3(0, -1, 0), 80f, e.size * 0.6f * thick + 0.15f, 1 - f, age);
		glow(pose, c, ground.add(0, 0.4, 0), e.size * (0.8f + f), 0xE8F4FF, 0.8f * (1 - f), age);
		ring(pose, c, ground.add(0, 0.1, 0), e.size * (0.6f + f * 1.6f), 0.7f, (int) (230 * (1 - f)), age);
	}

	/** The Hand Cannon: a short, blinding shaft out of the palm through the target and out of its chest. */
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

	/** The Tempest Wall: a wall of wind as wide as {@code size}, running {@code dir}'s length ahead, for its life. */
	private static void tempest(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float fade = Math.min(1f, Math.min(t / 4f, (e.life - t) / 10f));
		double len = e.dir.length();
		Vec3 d = e.dir.normalize();
		Vec3 side = new Vec3(-d.z, 0, d.x);
		float half = e.size / 2;
		int lanes = 9;
		for (int k = 0; k < lanes; k++) {
			float across = -half + e.size * (k + 0.5f) / lanes;
			for (int row = 0; row < 3; row++) {
				Vec3 from = e.pos.add(side.scale(across)).add(0, 1.5 + row * 5, 0).subtract(cam);
				shaft(pose, c, from, d, (float) len, 2.2f, 0.55f * fade, age + k * 7);
			}
		}
		// the front, rolling ahead
		float run = Math.min(1f, t / 8f);
		Vec3 front = e.pos.add(d.scale(len * run)).subtract(cam);
		pose.pushPose();
		pose.translate(front.x, front.y + 7, front.z);
		along(pose, d);
		pose.scale(e.size, 14f, 3f);
		WindModels.submit(c, WindModels.ball(), st(age), pose, (int) (120 * fade * (1 - run * 0.5f)) << 24 | 0xFFFFFF);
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

	/** The Fire Geyser: the ground cracks and glows, then a column of fire roars up out of it. */
	private static void geyser(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, float age) {
		float rumble = e.a, erupt = e.b;
		Vec3 g = e.pos.subtract(cam);
		boolean blue = FireModels.isBlue(e.seed);
		int rgb = blue ? 0x5FA8FF : 0xFF8A2A;
		if (t < rumble) {
			glow(pose, c, g.add(0, 0.05, 0), 0.6f + 0.6f * t / rumble, rgb, 0.4f + 0.4f * t / rumble, age);
			return;
		}
		float te = t - rumble;
		float fade = te > erupt ? Math.max(0f, 1 - (te - erupt) / 8f) : 1f;
		float h = e.size * Math.min(1f, te / 4f) * fade;
		for (float y = 0; y < h; y += 0.7f) {
			float w = 1.0f + 0.5f * (y / Math.max(1, e.size)) + 0.15f * Mth.sin(age * 0.8f + y * 2);
			pose.pushPose();
			pose.translate(g.x, g.y + y, g.z);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(age * 20f + y * 35f));
			pose.scale(w, 1.0f, w);
			FireModels.glow(c, WindModels.ball(), st(age), pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE, rgb, 0.95f * fade);
			pose.popPose();
		}
		glow(pose, c, g.add(0, 0.2, 0), 1.6f * fade, rgb, 0.7f * fade, age);
	}

	// ------------------------------------------------------------------ earth

	/** Two walls of rock tear out of the ground on either side of the line, then slam together. */
	private static void walls(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level) {
		float slamAt = e.a;
		Vec3 d = e.dir.normalize();
		Vec3 side = new Vec3(-d.z, 0, d.x);
		float rise = ease(t / 8f);
		float slam = t < slamAt ? 0 : ease((t - slamAt) / 3f);
		float sink = t > e.life - 12 ? (t - (e.life - 12)) / 12f : 0f;
		float length = 5f, height = 4f;
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, 1, 0));
		for (int s = -1; s <= 1; s += 2) {
			double off = s * (e.size * (1 - slam) + 0.5f);
			Vec3 base = e.pos.add(side.scale(off)).add(0, -height * (1 - rise) - height * sink, 0).subtract(cam);
			for (int i = 0; i < 5; i++) {
				for (int j = 0; j < 4; j++) {
					Vec3 p = base.add(d.scale(-length / 2 + i + 0.5)).add(0, j + 0.5, 0);
					pose.pushPose();
					pose.translate(p.x, p.y, p.z);
					along(pose, d);
					WindModels.rotate(pose, Axis.YP.rotationDegrees(((i * 31 + j * 17) % 9) - 4f));
					EarthModels.rock(c, EarthModels.slab(), st(0), pose, light);
					pose.popPose();
				}
			}
		}
	}

	/** The Fair Duel's platform rising into the sky ({@code a} > 0) or sinking back ({@code a} < 0) over its life. */
	private static void platform(PoseStack pose, SubmitNodeCollector c, Effect e, float t, Vec3 cam, ClientLevel level) {
		float f = ease(t / e.life);
		float y = e.b * f;
		int tiles = 8;
		float tile = e.size / tiles;
		int light = EarthVisualsRenderer.lightAt(level, e.pos.add(0, y + 1, 0));
		for (int i = 0; i < tiles; i++) {
			for (int k = 0; k < tiles; k++) {
				Vec3 p = e.pos.add(-e.size / 2 + (i + 0.5) * tile, y - (e.a > 0 ? 0.5 : -0.5), -e.size / 2 + (k + 0.5) * tile).subtract(cam);
				pose.pushPose();
				pose.translate(p.x, p.y, p.z);
				pose.scale(tile, 1f, tile);
				EarthModels.rock(c, EarthModels.slab(), st(0), pose, light);
				pose.popPose();
			}
		}
	}
}
