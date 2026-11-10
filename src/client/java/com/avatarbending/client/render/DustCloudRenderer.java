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
		boolean stomp;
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
		state.stomp = entity.stomp();
	}

	@Override
	protected boolean affectedByCulling(DustCloud entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (s.stomp) {
			stomp(s, pose, collector);
			super.submit(s, pose, collector, camera);
			return;
		}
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

	/**
	 * Stomp Burst's dust (decision 121): white, thick, never still: plumes keep boiling up out of the ground, swelling
	 * as they climb and rolling over at the top, so it looks sprayed out of the cracks the whole time; dispersing, it
	 * spreads and thins.
	 */
	private static void stomp(State s, PoseStack pose, SubmitNodeCollector collector) {
		float t = s.ageInTicks;
		float spread = s.dispersing < 0 ? 0f : s.dispersing / (float) DustCloud.DISPERSE_TICKS;
		int base = (int) (235 * s.density);
		if (base <= 2) return;
		int plumes = 34;
		for (int i = 0; i < plumes; i++) {
			double a = i * 2.39996;
			float ring = (float) Math.sqrt((i + 0.5) / plumes);
			float r = s.radius * ring * (1f + spread * 0.8f);
			// each plume climbs from the ground and starts again, phases spread so the cloud never stops moving
			float phase = ((t * 0.045f + i * 0.137f) % 1f);
			float y = phase * s.height * 1.1f + spread * 2f;
			float size = (0.9f + phase * 1.6f) * (0.75f + 0.5f * ((i * 0.61f) % 1f)) * (1f + spread);
			int alpha = (int) (base * (phase < 0.85f ? 1f : (1f - phase) / 0.15f));
			if (alpha <= 2) continue;
			pose.pushPose();
			pose.translate((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(i * 47f + t * 2f));
			pose.scale(size, size * 0.85f, size);
			WindModels.submit(collector, WindModels.ball(), s, pose, alpha << 24 | 0xF4F4F0);
			pose.popPose();
		}
	}
}
