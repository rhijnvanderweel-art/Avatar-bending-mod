package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.AirProjectile;

/**
 * Gust: a swirling ball of wind stretched along its flight. Gale Slash blade and Sky Tempest slice: a crescent blade
 * across the flight direction (slices tilted by their roll). Particles from AirClientFx trail behind.
 */
public class AirProjectileRenderer extends EntityRenderer<AirProjectile, AirProjectileRenderer.State> {
	public static class State extends EntityRenderState {
		int kind;
		float size;
		float roll;
		float yaw;
		float pitch;
	}

	public AirProjectileRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(AirProjectile entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.kind = entity.kind();
		state.size = entity.size();
		state.roll = entity.roll();
		state.yaw = entity.getYRot();
		state.pitch = entity.getXRot();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(state.pitch));
		if (state.kind == AirProjectile.GUST) {
			float s = state.size * 0.7f;
			pose.scale(s, s, s * 1.4f);
			WindModels.submit(collector, WindModels.ball(), state, pose, 0xE6FFFFFF);
		} else {
			WindModels.rotate(pose, Axis.ZP.rotationDegrees(state.roll));
			float s = state.size / 1.08f;
			pose.scale(s, s * 1.6f, s);
			WindModels.submit(collector, WindModels.blade(), state, pose, 0xF0FFFFFF);
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
