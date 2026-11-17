package com.avatarbending.client.render.organic;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * Water bodies drawn with {@link Organic}'s shapes (decision 130), each in two layers: the water itself (see-through,
 * the flow texture running along it, brighter where seen edge-on) and over it a skin of foam streaks running faster,
 * so the water looks alive and churning rather than glassy. Coordinates are relative to the camera (the eye at the
 * origin), the pose the plain world pose the transients are drawn with.
 */
public final class WaterShapes {
	private WaterShapes() {
	}

	/**
	 * The light bending water is drawn with: never darker than block light 7 (decision 130: under the night sky the
	 * screenshots showed it nearly black; water held up by a bender catches what light there is).
	 */
	public static int lit(int light) {
		int block = (light >> 4) & 0xF;
		return block >= 7 ? light : (light & ~0xF0) | (7 << 4);
	}

	/** A tube of water along {@code pts} with {@code radii}; {@code flow} scrolls it (ticks), foam over it if {@code foam}. */
	public static void tube(SubmitNodeCollector c, PoseStack pose, Vec3[] pts, float[] radii, float flow, int alpha, int light, boolean foam) {
		tube(c, pose, pts, radii, flow, alpha, light, foam, Vec3.ZERO, 0.9f);
	}

	/** The same, the eye at {@code eye} in the pose's coordinates (for the rim), {@code rim} how bright the rim gets. */
	public static void tube(SubmitNodeCollector c, PoseStack pose, Vec3[] pts, float[] radii, float flow, int alpha, int rawLight, boolean foam,
			Vec3 eye, float rim) {
		int light = lit(rawLight);
		Vec3[] p = pts.clone();
		float[] r = radii.clone();
		int a = Math.max(0, Math.min(255, alpha));
		c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.FLOW), (pp, b) ->
				Organic.tube(pp, b, p, r, 10, 2f, 0.45f, -flow * 0.035f, a << 24 | 0xFFFFFF, rim, eye, light));
		if (!foam) return;
		float[] r2 = new float[r.length];
		for (int i = 0; i < r.length; i++) r2[i] = r[i] * 1.07f;
		int fa = Math.max(0, Math.min(255, (int) (a * 0.45f)));
		c.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.FOAM), (pp, b) ->
				Organic.tube(pp, b, p, r2, 10, 1f, 0.3f, -flow * 0.07f, fa << 24 | 0xFFFFFF, rim * 0.5f, eye, light));
	}

	/** A ball of water at {@code at} whose surface heaves, foam swirling over it. */
	public static void blob(SubmitNodeCollector c, PoseStack pose, Vec3 at, float radius, float wobble, float time, int seed, int alpha,
			int light, boolean foam) {
		blob(c, pose, at, radius, wobble, time, seed, alpha, light, foam, Vec3.ZERO);
	}

	/** The same, the eye at {@code eye} in the pose's coordinates. */
	public static void blob(SubmitNodeCollector c, PoseStack pose, Vec3 at, float radius, float wobble, float time, int seed, int alpha,
			int rawLight, boolean foam, Vec3 eye) {
		int light = lit(rawLight);
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		int a = Math.max(0, Math.min(255, alpha));
		c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.FLOW), (pp, b) ->
				Organic.blob(pp, b, x, y, z, radius, wobble, time, seed, 10, 16, 2f, -time * 0.02f, a << 24 | 0xFFFFFF, 0.9f, eye, light));
		if (!foam) return;
		int fa = (int) (a * 0.4f);
		c.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.FOAM), (pp, b) ->
				Organic.blob(pp, b, x, y, z, radius * 1.05f, wobble * 1.2f, time * 1.3f, seed + 7, 8, 14, 1f, -time * 0.05f,
						fa << 24 | 0xFFFFFF, 0.4f, eye, light));
	}

	/** A churning ball of white foam (a jet's head, a splash's heart): foam only, brighter. */
	public static void foamBall(SubmitNodeCollector c, PoseStack pose, Vec3 at, float radius, float time, int seed, int alpha, int rawLight) {
		int light = lit(rawLight);
		float x = (float) at.x, y = (float) at.y, z = (float) at.z;
		int a = Math.max(0, Math.min(255, alpha));
		c.order(2).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.FOAM), (pp, b) ->
				Organic.blob(pp, b, x, y, z, radius, 0.35f, time * 2f, seed, 8, 14, 1f, -time * 0.08f, a << 24 | 0xFFFFFF, 0.3f, Vec3.ZERO, light));
	}

	/** A crystal of ice (already placed and turned by the pose) in see-through ice, its edges catching light. */
	public static void crystal(SubmitNodeCollector c, PoseStack pose, float len, float radius, int alpha, int rawLight) {
		int light = lit(rawLight);
		int a = Math.max(0, Math.min(255, alpha));
		c.order(1).submitCustomGeometry(pose, RenderTypes.entityTranslucent(Organic.CRYSTAL), (pp, b) ->
				Organic.crystal(pp, b, len, radius, 6, a << 24 | 0xFFFFFF, light));
	}

	/** Points of a smooth curve from {@code a} to {@code b}, bowed up by {@code lift}, {@code n + 1} of them, relative to {@code cam}. */
	public static Vec3[] arc(Vec3 a, Vec3 b, double lift, int n, Vec3 cam) {
		Vec3[] out = new Vec3[n + 1];
		for (int i = 0; i <= n; i++) {
			double u = i / (double) n;
			out[i] = a.add(b.subtract(a).scale(u)).add(0, Math.sin(u * Math.PI) * lift, 0).subtract(cam);
		}
		return out;
	}

	/** Radii tapering from {@code base} to {@code tip} over {@code n + 1} points. */
	public static float[] taper(float base, float tip, int n) {
		float[] r = new float[n + 1];
		for (int i = 0; i <= n; i++) {
			float u = i / (float) n;
			r[i] = base + (tip - base) * u;
		}
		return r;
	}
}
