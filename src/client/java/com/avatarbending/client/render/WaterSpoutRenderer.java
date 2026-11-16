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
		int light = s.lightCoords;
		float h = s.height;
		// 0 while the swirl opens on the water, 1 once the column stands at full height
		float formed = s.fullHeight <= 0 ? 1f : Mth.clamp(h / s.fullHeight, 0f, 1f);

		// the foot: the swirl opens on the water first, then churns where the column leaves it
		float[] foot = centre(s, 0f, t);
		float open = Math.min(1f, t / 6f);
		pose.pushPose();
		pose.translate(foot[0], -0.04f, foot[1]);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((t * 14f) % 360f));
		float w = 0.5f + 0.9f * open + 0.06f * (float) Math.sin(t * 0.3f);
		pose.scale(w / TUBE_RADIUS, 0.2f, w / TUBE_RADIUS);
		WaterModels.water(collector, WaterModels.tube(), s, pose, light, 0xB0E8F4FF);
		pose.popPose();

		// the spinning column: rings, each turning a little faster than the one above
		int rings = Math.max(3, Math.round(h * 2f));
		float ringH = h / rings;
		for (int i = 0; i < rings; i++) {
			float f = (i + 0.5f) / rings;
			float[] c = centre(s, f, t);
			float r = radius(f) + 0.03f * (float) Math.sin(t * 0.45f + i * 0.9f);
			pose.pushPose();
			pose.translate(c[0], i * ringH, c[1]);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((t * (26f - 10f * f) + i * 23f) % 360f));
			pose.scale(r / TUBE_RADIUS, ringH * 1.12f, r / TUBE_RADIUS);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, 0xC8FFFFFF);
			pose.popPose();
		}

		// two bands of foam winding up around the column
		int steps = Math.max(6, Math.round(h * 4f));
		for (int band = 0; band < 2; band++) {
			float phase = band * TWO_PI / 2f - t * 0.22f;
			float[] prev = null;
			for (int k = 0; k <= steps; k++) {
				float f = k / (float) steps;
				float[] c = centre(s, f, t);
				float a = phase + f * TWO_PI * 2f;
				float r = radius(f) + 0.06f;
				float[] p = {c[0] + (float) Math.cos(a) * r, f * h, c[1] + (float) Math.sin(a) * r};
				if (prev != null) link(pose, collector, s, light, prev, p, 0.9f, 0xC8F2FBFF);
				prev = p;
			}
		}

		// the cup around the rider's feet: two wider rings at the top of the column
		for (int i = 0; i < 2; i++) {
			float r = radius(1f) + 0.15f + i * 0.2f;
			pose.pushPose();
			pose.translate(0f, h - 0.2f + i * 0.3f, 0f);
			WindModels.rotate(pose, Axis.YP.rotationDegrees((-t * (30f + i * 8f) + i * 40f) % 360f));
			pose.scale(r / TUBE_RADIUS, 0.3f, r / TUBE_RADIUS);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, i == 1 ? 0xB8FFFFFF : 0xC8FFFFFF);
			pose.popPose();
		}
		// a few splashes thrown off the rim once the column stands
		if (formed > 0.8f) {
			for (int k = 0; k < 4; k++) {
				float a = k * TWO_PI / 4f + t * 0.3f;
				float lift = 0.2f + 0.18f * (float) Math.sin(t * 0.5f + k * 1.7f);
				float r0 = radius(1f) + 0.5f;
				float[] from = {(float) Math.cos(a) * r0, h + 0.4f, (float) Math.sin(a) * r0};
				float[] to = {(float) Math.cos(a + 0.45f) * (r0 + 0.35f), h + 0.4f + lift, (float) Math.sin(a + 0.45f) * (r0 + 0.35f)};
				link(pose, collector, s, light, from, to, 1.1f, 0xD0F2FBFF);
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
