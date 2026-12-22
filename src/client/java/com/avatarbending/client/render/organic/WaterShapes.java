package com.avatarbending.client.render.organic;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;

/**
 * A tube of water drawn with {@link Organic} (decision 130) in two layers: the water itself (see-through, the flow
 * texture running along it, brighter where seen edge-on) and over it a skin of foam streaks running faster, so it looks
 * alive and churning rather than glassy. The Avatar's giant water moves roll out in it; the basic moves have their own
 * water since decision 139 ({@code client/look/water}). Coordinates are relative to the camera (the eye at the origin),
 * the pose the plain world pose the transients are drawn with.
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
}
