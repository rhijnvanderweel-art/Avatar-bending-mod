package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.PhoenixEntity;

/**
 * Phoenix Dive's firebird (decision 109): a fiery body and head, two great wings of flame beating slowly, and a long
 * flowing tail, all glowing (blue for a blue-fire bender). Not drawn for the player whose camera rides it.
 */
public class PhoenixRenderer extends EntityRenderer<PhoenixEntity, PhoenixRenderer.State> {
	public static class State extends EntityRenderState {
		float yaw;
		float pitch;
		boolean blue;
		boolean riding;
	}

	public PhoenixRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(PhoenixEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.yaw = net.minecraft.util.Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.pitch = net.minecraft.util.Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		state.blue = FireModels.isBlue(entity.color());
		state.riding = com.avatarbending.client.fx.AvatarMovesClientFx.riding(entity) && Minecraft.getInstance().options.getCameraType().isFirstPerson();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.riding) return;
		float t = state.ageInTicks;
		pose.pushPose();
		pose.translate(0, 0.6f, 0);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(state.pitch));
		// body and head (forward = +z)
		part(pose, collector, state, 0, 0, 0, 0.9f, 0.8f, 2.2f, 0);
		part(pose, collector, state, 0, 0.35f, 1.3f, 0.6f, 0.6f, 0.7f, 0);
		// wings: beating
		float beat = (float) Math.sin(t * 0.45f) * 35f;
		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate(side * 0.4f, 0.1f, 0.2f);
			WindModels.rotate(pose, Axis.ZP.rotationDegrees(side * beat));
			part(pose, collector, state, side * 1.9f, 0, 0, 3.8f, 0.25f, 1.6f, side);
			part(pose, collector, state, side * 3.8f, -0.1f, -0.6f, 1.8f, 0.2f, 1.1f, side);
			pose.popPose();
		}
		// the tail: flowing behind
		for (int k = 0; k < 4; k++) {
			float sway = (float) Math.sin(t * 0.3f + k) * 0.25f * k;
			part(pose, collector, state, sway, -0.1f * k, -1.4f - k * 0.9f, 0.7f - k * 0.1f, 0.25f, 1.2f, 0);
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	private static void part(PoseStack pose, SubmitNodeCollector c, State st, float x, float y, float z, float sx, float sy, float sz, int side) {
		pose.pushPose();
		pose.translate(x, y, z);
		pose.scale(sx, sy, sz);
		FireModels.fire(c, WindModels.ball(), st, pose, st.blue, 0xF4FFFFFF);
		pose.scale(1.4f, 1.6f, 1.3f);
		FireModels.glow(c, WindModels.ball(), st, pose, st.blue ? FireModels.FIRE_BLUE : FireModels.FIRE, FireModels.glowColor(st.blue), 0.6f);
		pose.popPose();
	}
}
