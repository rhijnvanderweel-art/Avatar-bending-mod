package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;

import com.avatarbending.entity.WaterSpout;

/**
 * The Water Spout as a water tornado (reference img. 3 and 4), kept simple: a swirl opens on the water first, then the
 * column rises out of it (the rider rising on top, see {@link WaterSpout#currentHeight}): narrow low down and widening
 * towards the top, spinning, with two bands of white foam winding up around it, and a shallow cup of water around the
 * rider's feet with a few splashes thrown off its rim. The column sways, and when the spout moves its lower part bends
 * and trails behind, like a tornado.
 */
public class WaterSpoutRenderer extends EntityRenderer<WaterSpout, WaterSpoutRenderer.State> {
	/** Radius of the tube model's ring of slabs at scale 1 (7 pixels). */
	private static final float TUBE_RADIUS = 7f / 16f;
	private static final float TWO_PI = (float) (Math.PI * 2);

	public static class State extends EntityRenderState {
		/** Height right now (it grows while the spout forms) and its full height. */
		float height, fullHeight;
		float driftX, driftZ;
		/** The camera relative to the spout's foot (decision 130). */
		net.minecraft.world.phys.Vec3 eye = net.minecraft.world.phys.Vec3.ZERO;
	}

	public WaterSpoutRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WaterSpout entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.currentHeight(partialTick);
		state.fullHeight = entity.height();
		state.driftX = (float) entity.driftX();
		state.driftZ = (float) entity.driftZ();
		net.minecraft.world.phys.Vec3 cam = net.minecraft.client.Minecraft.getInstance().gameRenderer.mainCamera().position();
		state.eye = cam.subtract(Mth.lerp(partialTick, entity.xo, entity.getX()), Mth.lerp(partialTick, entity.yo, entity.getY()),
				Mth.lerp(partialTick, entity.zo, entity.getZ()));
	}

	@Override
	protected boolean affectedByCulling(WaterSpout entity) {
		return false;
	}

	/** Radius of the column at height fraction {@code f} (0 = water, 1 = the rider's feet): a tornado funnel. */
	private static float radius(float f) {
		return 0.42f + 0.5f * (float) Math.pow(f, 1.7) + 0.22f * (float) Math.pow(1f - f, 5);
	}

	/** Where the column's middle is at height fraction {@code f}, relative to the rider straight above the foot. */
	private static float[] centre(State s, float f, float t) {
		// the top stays under the rider; lower down the column lags behind the movement and sways on its own
		float lag = (float) Math.pow(1f - f, 1.4);
		float lagX = Mth.clamp(-s.driftX * 10f, -1.8f, 1.8f) * lag;
		float lagZ = Mth.clamp(-s.driftZ * 10f, -1.8f, 1.8f) * lag;
		float sway = (float) Math.sin(f * Math.PI) * 0.15f;
		return new float[] {lagX + sway * (float) Math.sin(t * 0.07f + f * 3.4f), lagZ + sway * (float) Math.cos(t * 0.06f + f * 2.9f)};
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		int light = com.avatarbending.client.render.organic.WaterShapes.lit(s.lightCoords);
		float h = s.height;
		float formed = s.fullHeight <= 0 ? 1f : Mth.clamp(h / s.fullHeight, 0f, 1f);
		// decision 130: one smooth twisting column of water (round 21's stack of box rings), the water running up it
		int n = Math.max(6, Math.round(h * 3f));
		net.minecraft.world.phys.Vec3[] axis = new net.minecraft.world.phys.Vec3[n + 1];
		float[] radii = new float[n + 1];
		for (int k = 0; k <= n; k++) {
			float f = k / (float) n;
			float[] c = centre(s, f, t);
			axis[k] = new net.minecraft.world.phys.Vec3(c[0], f * h, c[1]);
			radii[k] = radius(f) + 0.04f * (float) Math.sin(t * 0.45f + k * 0.9f);
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, axis, radii, -t * 4f, 0xC8, light, true, s.eye, 0.9f);
		// the foot: a swirl opening on the water
		float[] foot = centre(s, 0f, t);
		float open = Math.min(1f, t / 6f);
		float w = 0.5f + 0.9f * open + 0.06f * (float) Math.sin(t * 0.3f);
		pose.pushPose();
		pose.translate(foot[0], -0.04f, foot[1]);
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-90f));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees((t * 14f) % 360f));
		collector.order(1).submitCustomGeometry(pose,
				net.minecraft.client.renderer.rendertype.RenderTypes.entityTranslucent(com.avatarbending.client.render.organic.Organic.FOAM),
				(pp, b) -> com.avatarbending.client.render.organic.Organic.lens(pp, b, w, 0.15f, 0.08f, 0.15f, t * 2f, 6, 24, 0xB0FFFFFF, 0f,
						net.minecraft.world.phys.Vec3.ZERO, light));
		pose.popPose();
		// two bands of foam winding up round the column
		int steps = Math.max(8, Math.round(h * 5f));
		for (int band = 0; band < 2; band++) {
			float phase = band * TWO_PI / 2f - t * 0.22f;
			net.minecraft.world.phys.Vec3[] pts = new net.minecraft.world.phys.Vec3[steps + 1];
			float[] thin = new float[steps + 1];
			for (int k = 0; k <= steps; k++) {
				float f = k / (float) steps;
				float[] c = centre(s, f, t);
				float a = phase + f * TWO_PI * 2f;
				float r = radius(f) + 0.06f;
				pts[k] = new net.minecraft.world.phys.Vec3(c[0] + Math.cos(a) * r, f * h, c[1] + Math.sin(a) * r);
				thin[k] = 0.06f;
			}
			com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, pts, thin, -t * 6f, 0xC0, light, false, s.eye, 0.5f);
		}
		// the cup round the rider's feet: a rolling ring of water at the top
		int m = 28;
		float cup = radius(1f) + 0.25f;
		net.minecraft.world.phys.Vec3[] ring = new net.minecraft.world.phys.Vec3[m + 1];
		float[] fat = new float[m + 1];
		for (int k = 0; k <= m; k++) {
			double a = k * Math.PI * 2 / m - t * 0.3;
			ring[k] = new net.minecraft.world.phys.Vec3(Math.cos(a) * cup, h - 0.05 + 0.08 * Math.sin(a * 3 + t * 0.4), Math.sin(a) * cup);
			fat[k] = 0.16f;
		}
		com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, ring, fat, t * 3f, 0xC8, light, true, s.eye, 0.9f);
		// splashes thrown off the rim once the column stands
		if (formed > 0.8f) {
			for (int k = 0; k < 4; k++) {
				float a = k * TWO_PI / 4f + t * 0.3f;
				float lift = 0.25f + 0.2f * (float) Math.sin(t * 0.5f + k * 1.7f);
				float r0 = cup + 0.2f;
				net.minecraft.world.phys.Vec3 from = new net.minecraft.world.phys.Vec3(Math.cos(a) * r0, h, Math.sin(a) * r0);
				net.minecraft.world.phys.Vec3 to = new net.minecraft.world.phys.Vec3(Math.cos(a + 0.45f) * (r0 + 0.5f), h + lift, Math.sin(a + 0.45f) * (r0 + 0.5f));
				net.minecraft.world.phys.Vec3[] arc = com.avatarbending.client.render.organic.WaterShapes.arc(from, to, 0.2, 5,
						net.minecraft.world.phys.Vec3.ZERO);
				com.avatarbending.client.render.organic.WaterShapes.tube(collector, pose, arc,
						com.avatarbending.client.render.organic.WaterShapes.taper(0.07f, 0.02f, 5), t * 4f, 0xC0, light, false, s.eye, 0.5f);
			}
		}
		super.submit(s, pose, collector, camera);
	}

	/** A strand of water or foam from {@code a} to {@code b} (the segment model is half a block long along +Z). */
	private static void link(PoseStack pose, SubmitNodeCollector collector, State s, int light, float[] a, float[] b, float thick, int argb) {
		float dx = b[0] - a[0];
		float dy = b[1] - a[1];
		float dz = b[2] - a[2];
		float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (len < 1e-3f) return;
		pose.pushPose();
		pose.translate(a[0], a[1], a[2]);
		WindModels.rotate(pose, Axis.YP.rotation((float) Math.atan2(dx, dz)));
		WindModels.rotate(pose, Axis.XP.rotation((float) -Math.atan2(dy, Math.sqrt(dx * dx + dz * dz))));
		pose.scale(thick, thick, len / 0.5f * 1.1f);
		WaterModels.foam(collector, WaterModels.segment(), s, pose, light, argb);
		pose.popPose();
	}
}
