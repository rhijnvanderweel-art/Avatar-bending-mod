package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * Spirit Regeneration drawn as the giant (or its water form) drinking in the water round it (decision 129; round 20
 * scattered drops along lines, which the owner found weak): thick streams of glowing water rise out of the sea at
 * points all round it, one after another, arc up and spiral into La's light in its chest. Beads of light run along
 * them towards the chest, the light there swells as more of them arrive, and where each stream leaves the water a ring
 * of foam turns. The ability's own effect ({@code koizilla.regen_draw}, every few ticks) keeps a channel alive here;
 * the streams sink back when it stops.
 */
public final class KoizillaRegenVisuals {
	private static final Identifier WATER = AvatarBending.id("textures/entity/water/tsunami.png");
	private static final int STREAMS = 9, ALONG = 22, AROUND = 7;
	/** How long a stream takes to reach the chest, and how long after the last refresh the channel lasts, in ticks. */
	private static final float REACH_TICKS = 18f, LINGER = 9f;

	private static final class Channel {
		Vec3 core, front = Vec3.ZERO;
		double foot, radius;
		double started, seen;
		final float[] angle = new float[STREAMS], dist = new float[STREAMS], phase = new float[STREAMS];
	}

	private static final Map<Integer, Channel> CHANNELS = new HashMap<>();
	private static final RandomSource RANDOM = RandomSource.create();

	private KoizillaRegenVisuals() {
	}

	/**
	 * The channel of entity {@code id} goes on (or begins): the light it pours into, the water's height, how far out, and
	 * {@code front}: from the light to where the streams go in (the front of a giant's chest; zero for the water form).
	 */
	public static void refresh(int id, Vec3 core, double foot, double radius, Vec3 front, double now) {
		Channel c = CHANNELS.get(id);
		if (c == null || now - c.seen > LINGER) {
			c = new Channel();
			c.started = now;
			for (int k = 0; k < STREAMS; k++) {
				c.angle[k] = (float) (k * Math.PI * 2 / STREAMS + RANDOM.nextDouble() * 0.5);
				c.dist[k] = 0.8f + 0.35f * RANDOM.nextFloat();
				c.phase[k] = RANDOM.nextFloat() * 6.28f;
			}
			CHANNELS.put(id, c);
		}
		c.core = core;
		c.front = front;
		c.foot = foot;
		c.radius = radius;
		c.seen = now;
	}

	public static void clear() {
		CHANNELS.clear();
	}

	/** What is being drawn now (the CI's screenshots log it). */
	public static String describe() {
		StringBuilder out = new StringBuilder(CHANNELS.size() + " channels");
		for (Map.Entry<Integer, Channel> e : CHANNELS.entrySet()) {
			Channel c = e.getValue();
			out.append(String.format(" | %d: core %.1f %.1f %.1f, foot %.1f, radius %.1f, front %.1f %.1f, started %.0f, seen %.0f", e.getKey(), c.core.x,
					c.core.y, c.core.z, c.foot, c.radius, c.front.x, c.front.z, c.started, c.seen));
		}
		return out.toString();
	}

	public static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam) {
		Iterator<Map.Entry<Integer, Channel>> it = CHANNELS.entrySet().iterator();
		while (it.hasNext()) {
			Channel c = it.next().getValue();
			double since = now - c.seen;
			if (since > LINGER + REACH_TICKS) {
				it.remove();
				continue;
			}
			// the streams drain back down once the channel stops
			float fade = since <= LINGER ? 1f : 1f - (float) ((since - LINGER) / REACH_TICKS);
			float age = (float) (now - c.started);
			float thick = (float) Mth.clamp(c.radius * 0.04, 0.25, 2.0);
			Vec3 core = c.core.subtract(cam);
			collector.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WATER), (p, buffer) -> {
				for (int k = 0; k < STREAMS; k++) stream(p, buffer, c, k, core, cam, age, fade, thick);
			});
			collector.order(4).submitCustomGeometry(pose, SoftGlow.type(), (p, buffer) -> {
				// beads of light running in along every stream that has arrived, and the light in the chest swelling
				int arrived = 0;
				for (int k = 0; k < STREAMS; k++) {
					float front = front(age, k);
					if (front <= 0f) continue;
					if (front >= 1f) arrived++;
					// a soft glow all along what has risen: from far off (a giant's camera stands far back) the stream reads as
					// glowing water against the giant and the sky (the CI's pictures: the bare pale tubes hardly showed)
					for (int j = 0; j <= 6; j++) {
						float t = front * j / 6f;
						Vec3 q = point(c, k, t, core, cam, age);
						SoftGlow.blob(p, buffer, (float) q.x, (float) q.y, (float) q.z, thick * (2.4f - 0.9f * t), KoizillaRenderer.scale(0x5FD0FF, 0.4f * fade));
					}
					for (int i = 0; i < 4; i++) {
						float t = (float) ((now * 0.05 + i / 4.0 + c.phase[k] * 0.1) % 1.0);
						if (t > front) continue;
						Vec3 q = point(c, k, t, core, cam, age);
						SoftGlow.blob(p, buffer, (float) q.x, (float) q.y, (float) q.z, thick * (1.3f + 0.6f * t),
								KoizillaRenderer.scale(0xBFF4FF, 0.75f * fade));
					}
				}
				float swell = fade * (0.35f + 0.65f * arrived / (float) STREAMS) * (0.85f + 0.15f * Mth.sin(age * 0.4f));
				SoftGlow.blob(p, buffer, (float) core.x, (float) core.y, (float) core.z, thick * 4f, KoizillaRenderer.scale(0xE8FBFF, swell));
				SoftGlow.blob(p, buffer, (float) core.x, (float) core.y, (float) core.z, thick * 10f, KoizillaRenderer.scale(0x4FB8FF, 0.5f * swell));
			});
		}
	}

	/** How far stream {@code k} has reached (0 not yet out of the water, 1 into the chest): they set out one by one. */
	private static float front(float age, int k) {
		return Mth.clamp((age - k * 3.5f) / REACH_TICKS, 0f, 1f);
	}

	/**
	 * A point of stream {@code k} at {@code t} (0 the water, 1 the chest), relative to the camera. A cubic arc that bulges
	 * out and up away from the body and comes in to the front of the chest from above and outside: the CI's pictures
	 * showed round 21's first arcs (straight up close by, then into the light at the body's middle) running inside a
	 * hundred-block giant's solid body, where nothing of them showed.
	 */
	private static Vec3 point(Channel c, int k, float t, Vec3 core, Vec3 cam, float age) {
		double a = c.angle[k] + age * 0.012;
		double d = c.radius * c.dist[k];
		Vec3 from = new Vec3(c.core.x + Math.cos(a) * d - cam.x, c.foot - cam.y, c.core.z + Math.sin(a) * d - cam.z);
		Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
		Vec3 to = core.add(c.front);
		// it climbs at least half as high as it is far out (the water form's light is near the water), and bulges out the
		// more, the higher it climbs: round a giant well clear of its body, round the water form a gentle fountain
		double h = Math.max(d * 0.5, to.y - from.y);
		double bulge = d * Math.min(0.6, 0.3 * h / d);
		Vec3 p1 = from.add(out.scale(bulge)).add(0, h * 0.6, 0);
		Vec3 p2 = to.add(out.scale(bulge * 1.25)).add(0, h * 0.35, 0);
		double u = 1 - t;
		Vec3 q = from.scale(u * u * u).add(p1.scale(3 * u * u * t)).add(p2.scale(3 * u * t * t)).add(to.scale(t * t * t));
		// it twists round its own path as it goes, less near the chest
		Vec3 side = new Vec3(-out.z, 0, out.x);
		double wob = Math.sin(t * 9.0 + age * 0.25 + c.phase[k]) * d * 0.04 * (1 - t);
		return q.add(side.scale(wob)).add(0, Math.cos(t * 7.0 + age * 0.2 + c.phase[k]) * d * 0.02 * (1 - t), 0);
	}

	/** One stream as a tube of flowing water, thinning towards the chest, drawn up to how far it has reached. */
	private static void stream(PoseStack.Pose p, VertexConsumer buffer, Channel c, int k, Vec3 core, Vec3 cam, float age, float fade, float thick) {
		float front = front(age, k);
		if (front <= 0f) return;
		Vec3[] pts = new Vec3[ALONG + 1];
		float[] rad = new float[ALONG + 1];
		for (int i = 0; i <= ALONG; i++) {
			float t = front * i / ALONG;
			pts[i] = point(c, k, t, core, cam, age);
			// thick where it leaves the water, thinner as it pours into the chest, a rounded head while it is still climbing
			float head = front < 1f ? Mth.clamp((front - t) / 0.08f, 0.25f, 1f) : 1f;
			rad[i] = thick * (1.25f - 0.75f * t) * head * fade;
		}
		float flow = age * 0.06f;
		int alpha = (int) (235 * fade);
		for (int i = 0; i < ALONG; i++) {
			Vec3 a = pts[i], b = pts[i + 1];
			Vec3 tan = b.subtract(a);
			if (tan.lengthSqr() < 1e-8) continue;
			tan = tan.normalize();
			Vec3 n = Math.abs(tan.y) < 0.95 ? tan.cross(new Vec3(0, 1, 0)).normalize() : tan.cross(new Vec3(1, 0, 0)).normalize();
			Vec3 m = tan.cross(n);
			for (int s = 0; s < AROUND; s++) {
				double g0 = s * Math.PI * 2 / AROUND, g1 = (s + 1) * Math.PI * 2 / AROUND;
				vert(p, buffer, a, n, m, g0, rad[i], s / (float) AROUND, i * 0.25f - flow, alpha);
				vert(p, buffer, a, n, m, g1, rad[i], (s + 1) / (float) AROUND, i * 0.25f - flow, alpha);
				vert(p, buffer, b, n, m, g1, rad[i + 1], (s + 1) / (float) AROUND, (i + 1) * 0.25f - flow, alpha);
				vert(p, buffer, b, n, m, g0, rad[i + 1], s / (float) AROUND, (i + 1) * 0.25f - flow, alpha);
			}
		}
	}

	private static void vert(PoseStack.Pose p, VertexConsumer buffer, Vec3 c, Vec3 n, Vec3 m, double g, float r, float u, float v, int alpha) {
		double cos = Math.cos(g), sin = Math.sin(g);
		float x = (float) (c.x + (n.x * cos + m.x * sin) * r), y = (float) (c.y + (n.y * cos + m.y * sin) * r),
				z = (float) (c.z + (n.z * cos + m.z * sin) * r);
		// bright where it faces up, a deeper blue below
		float up = (float) Math.max(0, n.y * cos + m.y * sin);
		int rgb = 0x48B4F4 + ((int) (90 * up) << 16) + ((int) (60 * up) << 8);
		buffer.addVertex(p, x, y, z).setColor(Mth.clamp(alpha, 0, 255) << 24 | rgb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
				.setLight(WindModels.FULL_BRIGHT).setNormal(p, (float) (n.x * cos + m.x * sin), (float) (n.y * cos + m.y * sin),
						(float) (n.z * cos + m.z * sin));
	}
}
