package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.DustCloud;

/**
 * The dust cloud seen from outside (and as haze from inside): big, slowly churning blobs of dust filling the
 * cylinder. When the bender pulls it apart, the blobs fly outwards and thin out.
 */
public class DustCloudRenderer extends EntityRenderer<DustCloud, DustCloudRenderer.State> {
	private static final int BLOBS = 9;

	public static class State extends EntityRenderState {
		float radius;
		float height;
		float density;
		int dispersing;
	}

	public DustCloudRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(DustCloud entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.radius = entity.size();
		state.height = entity.height();
		state.density = entity.density();
		state.dispersing = entity.dispersing();
	}

	@Override
	protected boolean affectedByCulling(DustCloud entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		float spread = s.dispersing < 0 ? 0f : s.dispersing / (float) DustCloud.DISPERSE_TICKS;
		int alpha = (int) (150 * s.density);
		if (alpha <= 2) return;
		for (int i = 0; i < BLOBS; i++) {
			double a = i * 2.39996 + t * 0.004 * (i % 2 == 0 ? 1 : -1); // golden-angle spread, slow churn
			float ring = (float) Math.sqrt((i + 0.5) / BLOBS);
			float r = s.radius * ring * (0.7f + spread * 1.4f);
			float y = s.height * (0.25f + 0.5f * ((i * 0.37f) % 1f)) + spread * 2f;
			float size = s.radius * (0.85f - ring * 0.25f) * 1.6f * (1f + spread * 0.5f);
			pose.pushPose();
			pose.translate((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(i * 40f + t * 0.6f));
			pose.scale(size, size * 0.7f, size);
			EarthModels.dust(collector, WindModels.ball(), s, pose, s.lightCoords, alpha << 24 | 0xFFFFFF);
			pose.popPose();
		}
		super.submit(s, pose, collector, camera);
	}
}
