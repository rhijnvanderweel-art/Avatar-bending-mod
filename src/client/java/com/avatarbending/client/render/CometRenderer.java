package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.entity.CometEntity;

/**
 * Comet Fall's meteor (decision 109): a huge ball of glowing rock wrapped in a shell of fire, a bow wave of white-hot
 * air in front where it tears through the atmosphere, and a long tail of fire and smoke streaming behind it.
 */
public class CometRenderer extends EntityRenderer<CometEntity, CometRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		float yaw;
		float pitch;
	}

	public CometRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CometEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		Vec3 v = entity.getDeltaMovement();
		if (v.lengthSqr() > 1e-6) {
			state.yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
			state.pitch = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, v.normalize().y))));
		}
	}

	@Override
	protected boolean affectedByCulling(CometEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		float s = state.size;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-state.pitch));
		// the rock, slowly tumbling
		pose.pushPose();
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 2f % 360f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 1.3f % 360f));
		pose.scale(s * 0.9f, s * 0.9f, s * 0.9f);
		EarthModels.rock(collector, EarthModels.boulder(), state, pose, WindModels.FULL_BRIGHT, 0xFFFF9A6A);
		pose.popPose();
		// the burning shell and the bow wave in front
		pose.pushPose();
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(t * 9f % 360f));
		pose.scale(s * 1.15f, s * 1.15f, s * 1.15f);
		FireModels.fire(collector, WindModels.ball(), state, pose, false, 0xE6FFFFFF);
		pose.popPose();
		pose.pushPose();
		pose.translate(0, 0, s * 0.45f);
		pose.scale(s * 1.4f, s * 1.4f, s * 0.6f);
		FireModels.glow(collector, WindModels.ball(), state, pose, WindModels.WIND_TEXTURE, 0xFFF4D8, 0.55f);
		pose.popPose();
		// the tail
		for (int k = 1; k <= 6; k++) {
			pose.pushPose();
			float w = s * (1.1f - k * 0.13f);
			pose.translate((float) Math.sin(t * 0.2f + k) * 0.6f, 0, -s * 0.55f * k);
			pose.scale(w, w, s * 0.9f);
			FireModels.fire(collector, WindModels.ball(), state, pose, false, (int) (220 - k * 28) << 24 | 0xFFFFFF);
			FireModels.glow(collector, WindModels.ball(), state, pose, FireModels.FIRE, FireModels.glowColor(false), 0.5f - k * 0.06f);
			pose.popPose();
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
