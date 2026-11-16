package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.TwisterEntity;

/**
 * The tornado: stacked spinning rings of wind, narrow at the ground and wide at the top, each tier turning at its own
 * speed and swaying a little, so the funnel looks alive. Dust and streak particles come from AirClientFx.
 */
public class TwisterRenderer extends EntityRenderer<TwisterEntity, TwisterRenderer.State> {
	private static final int TIERS = 10;

	public static class State extends EntityRenderState {
		float height;
	}

	public TwisterRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TwisterEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.height = entity.size();
	}

	@Override
	protected boolean affectedByCulling(TwisterEntity entity) {
		return false; // the funnel is much taller and wider than the entity's box
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		for (int i = 0; i < TIERS; i++) {
			float f = i / (float) (TIERS - 1);
			float y = f * state.height;
			float radius = 0.35f + f * f * 2.2f + f * 0.4f;
			float sway = (float) Math.sin(t * 0.09f + i * 0.7f) * 0.25f * f;
			pose.pushPose();
			pose.translate(sway, y, (float) Math.cos(t * 0.07f + i) * 0.2f * f);
			WindModels.rotate(pose, Axis.YP.rotationDegrees(t * (14f + i * 2.5f) * (i % 2 == 0 ? 1 : -1)));
			WindModels.rotate(pose, Axis.XP.rotationDegrees((float) Math.sin(t * 0.05f + i) * 6f));
			float s = radius / 0.5f;
			pose.scale(s, 1.2f + f * 1.6f, s);
			WindModels.submit(collector, WindModels.ring(), state, pose, f > 0.85f ? 0xB0FFFFFF : 0xE0FFFFFF);
			pose.popPose();
		}
		super.submit(state, pose, collector, camera);
	}
}
