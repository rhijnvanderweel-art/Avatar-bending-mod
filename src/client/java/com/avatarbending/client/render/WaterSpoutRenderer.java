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
 * The Water Spout as a water tornado (reference img. 3 and 4): a column that rises from a churning foot on the water,
 * narrow low down and widening towards the top, spinning, with bands of white foam winding up around it. At the top it
 * opens into a cup of water that the rider stands in up to the waist, its rim curling outwards. The column sways, and
 * when the spout moves its lower part bends and trails behind, like a tornado.
 */
public class WaterSpoutRenderer extends EntityRenderer<WaterSpout, WaterSpoutRenderer.State> {
	/** Radius of the tube model's ring of slabs at scale 1 (7 pixels). */
	private static final float TUBE_RADIUS = 7f / 16f;
	private static final float TWO_PI = (float) (Math.PI * 2);

	public static class State extends EntityRenderState {
		float height;
		float driftX, driftZ;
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
		state.height = entity.height();
		state.driftX = (float) entity.driftX();
		state.driftZ = (float) entity.driftZ();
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
		float sway = (float) Math.sin(f * Math.PI) * 0.18f;
		return new float[] {lagX + sway * (float) Math.sin(t * 0.07f + f * 3.4f), lagZ + sway * (float) Math.cos(t * 0.06f + f * 2.9f)};
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		int light = s.lightCoords;
		// it rises out of the water during the first half second
		float grow = Math.min(1f, t / 10f);
		float h = Math.max(0.5f, s.height * grow);

		// the spinning column: thin rings, each turning a little faster than the one above
		int rings = Math.max(4, Math.round(h * 2.5f));
		float ringH = h / rings;
		for (int i = 0; i < rings; i++) {
			float f = (i + 0.5f) / rings;
			float[] c = centre(s, f, t);
			float r = radius(f) + 0.04f * (float) Math.sin(t * 0.45f + i * 0.9f);
			pose.pushPose();
			pose.translate(c[0], i * ringH, c[1]);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((t * (26f - 10f * f) + i * 23f) % 360f));
			pose.scale(r / TUBE_RADIUS, ringH * 1.12f, r / TUBE_RADIUS);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, 0xD0FFFFFF);
			pose.popPose();
		}

		// bands of foam winding up around the column
		int steps = Math.max(8, Math.round(h * 5f));
		for (int band = 0; band < 3; band++) {
			float phase = band * TWO_PI / 3f - t * 0.22f;
			float[] prev = null;
			for (int k = 0; k <= steps; k++) {
				float f = k / (float) steps;
				float[] c = centre(s, f, t);
				float a = phase + f * TWO_PI * 2.3f;
				float r = radius(f) + 0.07f;
				float[] p = {c[0] + (float) Math.cos(a) * r, f * h, c[1] + (float) Math.sin(a) * r};
				if (prev != null) link(pose, collector, s, light, prev, p, 1.15f, 0xD8F2FBFF);
				prev = p;
			}
		}

		// the cup around the rider's legs: wider rings rising from the column's top, the rim curling outwards
		for (int i = 0; i < 4; i++) {
			float r = radius(1f) + 0.12f + i * 0.12f;
			pose.pushPose();
			pose.translate(0f, h - 0.25f + i * 0.28f, 0f);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((-t * (30f + i * 6f) + i * 40f) % 360f));
			pose.scale(r / TUBE_RADIUS, 0.32f, r / TUBE_RADIUS);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, i == 3 ? 0xC0FFFFFF : 0xD0FFFFFF);
			pose.popPose();
		}
		// water swirling around the legs inside the cup
		pose.pushPose();
		pose.translate(0f, h + 0.35f, 0f);
		pose.scale(1.35f, 0.95f, 1.35f);
		WaterModels.water(collector, WaterModels.blob(), s, pose, light, 0xA8FFFFFF);
		pose.popPose();
		// the rim: tongues of water and foam thrown up and out, turning with the cup
		for (int k = 0; k < 7; k++) {
			float a = k * TWO_PI / 7f + t * 0.3f;
			float lift = 0.3f + 0.25f * (float) Math.sin(t * 0.5f + k * 1.7f);
			float r0 = radius(1f) + 0.5f;
			float[] from = {(float) Math.cos(a) * r0, h + 0.85f, (float) Math.sin(a) * r0};
			float[] to = {(float) Math.cos(a + 0.5f) * (r0 + 0.45f), h + 0.85f + lift, (float) Math.sin(a + 0.5f) * (r0 + 0.45f)};
			link(pose, collector, s, light, from, to, 1.3f, 0xE0F2FBFF);
		}

		// the foot: a wide churning ring of foam where the column leaves the water
		float[] foot = centre(s, 0f, t);
		for (int i = 0; i < 2; i++) {
			pose.pushPose();
			pose.translate(foot[0], -0.05f + i * 0.12f, foot[1]);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((t * (i == 0 ? 11f : -17f)) % 360f));
			float w = (i == 0 ? 1.45f : 1.05f) + 0.08f * (float) Math.sin(t * 0.3f + i);
			pose.scale(w / TUBE_RADIUS, 0.22f, w / TUBE_RADIUS);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, i == 0 ? 0xA8E8F4FF : 0xC0FFFFFF);
			pose.popPose();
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
