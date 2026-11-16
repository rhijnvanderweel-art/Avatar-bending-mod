package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.WaterBlob;

/** Icefall's water: a wobbling ball of water that squashes and stretches, frosting over while it hangs. */
public class WaterBlobRenderer extends EntityRenderer<WaterBlob, WaterBlobRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		int stage;
	}

	public WaterBlobRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WaterBlob entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		state.stage = entity.state();
	}

	@Override
	protected boolean affectedByCulling(WaterBlob entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		float wob = 0.12f * (float) Math.sin(t * 0.7f);
		pose.pushPose();
		pose.translate(0f, s.size * 0.5f, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((t * 6f) % 360f));
		pose.scale(s.size * (1f + wob), s.size * (1f - wob), s.size * (1f + wob));
		WaterModels.water(collector, WaterModels.blob(), s, pose, s.lightCoords, 0xE0FFFFFF);
		if (s.stage == WaterBlob.HANGING) {
			// frost creeping over it before it breaks into spikes
			pose.scale(1.06f, 1.06f, 1.06f);
			WaterModels.ice(collector, WaterModels.blob(), s, pose, s.lightCoords, 0x70FFFFFF);
		}
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
