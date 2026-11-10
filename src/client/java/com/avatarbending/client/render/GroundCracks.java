package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

/**
 * Cracks torn into the ground (decision 121: Stomp Burst): jagged dark lines running out from a point in every
 * direction, forking, narrowing towards their ends, laid on the ground's surface. They race out in a few ticks, stay,
 * then fade. Each crack is worked out once from the burst's seed, with the ground's height under every point, so
 * every client draws the same cracks. Stomp Burst's dust sprays out of them ({@link #points}).
 */
public final class GroundCracks {
	/** One crack line: its points (on the ground), and its width at the start. */
	private record Line(List<Vec3> pts, float width) {
	}

	private record Cracks(Vec3 centre, float radius, long start, float life, List<Line> lines) {
	}

	private static final List<Cracks> ALL = new ArrayList<>();
	private static final float GROW_TICKS = 5f, FADE_TICKS = 20f;

	private GroundCracks() {
	}

	public static void clear() {
		ALL.clear();
	}

	/** Cracks round {@code centre}, out to {@code radius}, lasting {@code life} ticks (the last of them fading). */
	public static void add(ClientLevel level, Vec3 centre, float radius, float life, int seed) {
		Random rnd = new Random(seed);
		List<Line> lines = new ArrayList<>();
		int main = 7 + rnd.nextInt(4);
		for (int k = 0; k < main; k++) {
			double a = k * Math.PI * 2 / main + (rnd.nextDouble() - 0.5) * 0.5;
			float len = radius * (0.75f + rnd.nextFloat() * 0.35f);
			List<Vec3> pts = walk(level, centre, a, len, rnd);
			lines.add(new Line(pts, 0.32f));
			// a fork or two off the main crack
			for (int f = 0; f < 2; f++) {
				if (pts.size() < 4 || rnd.nextFloat() < 0.35f) continue;
				Vec3 from = pts.get(1 + rnd.nextInt(pts.size() - 2));
				double fa = a + (rnd.nextBoolean() ? 1 : -1) * (0.5 + rnd.nextDouble() * 0.5);
				lines.add(new Line(walk(level, from, fa, len * (0.25f + rnd.nextFloat() * 0.25f), rnd), 0.18f));
			}
		}
		if (ALL.size() > 24) ALL.remove(0);
		ALL.add(new Cracks(centre, radius, level.getGameTime(), life, lines));
	}

	/** A crooked line from {@code from} heading {@code angle}, {@code len} long, each point on the ground under it. */
	private static List<Vec3> walk(ClientLevel level, Vec3 from, double angle, float len, Random rnd) {
		List<Vec3> pts = new ArrayList<>();
		double x = from.x, z = from.z, a = angle;
		pts.add(ground(level, x, z, from.y));
		for (float d = 0; d < len; d += 0.7f) {
			a += (rnd.nextDouble() - 0.5) * 0.7;
			x += Math.cos(a) * 0.7;
			z += Math.sin(a) * 0.7;
			pts.add(ground(level, x, z, from.y));
		}
		return pts;
	}

	/** The top of the ground at (x, z) near height {@code near} (the surface, if it is close; else that height). */
	private static Vec3 ground(ClientLevel level, double x, double z, double near) {
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
		double y = Math.abs(top - near) < 3 ? top : near;
		return new Vec3(x, y + 0.03, z);
	}

	/** Points along the cracks round {@code centre} still standing (for the dust that sprays out of them). */
	public static List<Vec3> points(Vec3 centre, double within) {
		List<Vec3> out = new ArrayList<>();
		for (Cracks c : ALL) {
			if (c.centre.distanceToSqr(centre) > within * within) continue;
			for (Line l : c.lines) out.addAll(l.pts);
		}
		return out;
	}

	static void render(PoseStack pose, SubmitNodeCollector collector, double now, Vec3 cam, ClientLevel level) {
		Iterator<Cracks> it = ALL.iterator();
		while (it.hasNext()) {
			Cracks c = it.next();
			float t = (float) (now - c.start);
			if (t > c.life) {
				it.remove();
				continue;
			}
			float grow = Mth.clamp(t / GROW_TICKS, 0f, 1f);
			float fade = Mth.clamp((c.life - t) / FADE_TICKS, 0f, 1f);
			int light = EarthVisualsRenderer.lightAt(level, c.centre.add(0, 1, 0));
			int color = (int) (fade * 235) << 24 | 0x1A1714;
			pose.pushPose();
			pose.translate(-cam.x, -cam.y, -cam.z);
			collector.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(EarthModels.ROCK), (p, buffer) -> {
				for (Line l : c.lines) {
					int shown = Math.max(1, (int) ((l.pts.size() - 1) * grow));
					for (int i = 0; i < shown; i++) {
						float w = l.width * (1f - i / (float) l.pts.size()) + 0.04f;
						quad(p, buffer, l.pts.get(i), l.pts.get(i + 1), w, color, light);
					}
				}
			});
			pose.popPose();
		}
	}

	/** A flat strip on the ground from {@code a} to {@code b}, {@code w} wide. */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, Vec3 a, Vec3 b, float w, int color, int light) {
		Vec3 d = b.subtract(a);
		Vec3 side = new Vec3(-d.z, 0, d.x);
		if (side.lengthSqr() < 1e-6) return;
		side = side.normalize().scale(w * 0.5);
		Vec3[] v = {a.subtract(side), a.add(side), b.add(side), b.subtract(side)};
		float[][] uv = {{0, 0}, {0.25f, 0}, {0.25f, 1}, {0, 1}};
		for (int k = 0; k < 4; k++) {
			buffer.addVertex(p, (float) v[k].x, (float) v[k].y, (float) v[k].z).setColor(color).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
		}
		// and the underside, so it shows whichever way the quad's winding faces
		for (int k = 3; k >= 0; k--) {
			buffer.addVertex(p, (float) v[k].x, (float) v[k].y, (float) v[k].z).setColor(color).setUv(uv[k][0], uv[k][1])
					.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0, 1, 0);
		}
	}
}
