package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.WaterSpout;

/**
 * The Water Spout: a column of water from the surface up to its rider's feet, made of storeys that spin against each
 * other and narrow towards the top, a swirling cap under the rider and a wide churning foot on the water.
 */
public class WaterSpoutRenderer extends EntityRenderer<WaterSpout, WaterSpoutRenderer.State> {
	public static class State extends EntityRenderState {
		float height;
		boolean ridden;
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
		state.ridden = entity.getFirstPassenger() != null;
	}

	@Override
	protected boolean affectedByCulling(WaterSpout entity) {
		return false;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = s.ageInTicks;
		int light = s.lightCoords;
		// rises out of the water during the first ticks
		float grow = Math.min(1f, t / 8f);
		float h = s.height * grow;
		int storeys = Math.max(2, Math.round(h));
		float storey = h / storeys;
		for (int i = 0; i < storeys; i++) {
			float f = i / (float) storeys;
			float w = 1.35f - f * 0.55f + 0.06f * (float) Math.sin(t * 0.4f + i);
			pose.pushPose();
			pose.translate(0.08f * Math.sin(t * 0.21f + i * 0.9f), i * storey, 0.08f * Math.cos(t * 0.17f + i * 1.1f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees((t * (14f + i * 4f) * (i % 2 == 0 ? 1 : -1)) % 360f));
			pose.scale(w, storey * 1.04f, w);
			WaterModels.water(collector, WaterModels.tube(), s, pose, light, 0xD8FFFFFF);
			pose.popPose();
		}
		// cap: a swirling ball of water under the rider's feet
		pose.pushPose();
		pose.translate(0f, h - 0.1f, 0f);
		pose.scale(1.15f, 0.55f, 1.15f);
		WaterModels.water(collector, WaterModels.blob(), s, pose, light, 0xE0FFFFFF);
		pose.popPose();
		// foot: a wide churning ring on the surface
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees((t * 9f) % 360f));
		pose.scale(2.2f, 0.25f, 2.2f);
		WaterModels.water(collector, WaterModels.tube(), s, pose, light, 0xB0E8F4FF);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}
}
