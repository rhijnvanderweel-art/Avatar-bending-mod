package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;

import com.avatarbending.entity.IceSpike;

/**
 * An ice spike (decision 130: a faceted crystal of see-through ice), point first along its flight; a dropped one lies on the
 * ground and shrinks as it melts.
 */
public class IceSpikeRenderer extends EntityRenderer<IceSpike, IceSpikeRenderer.State> {
	public static class State extends EntityRenderState {
		float size;
		float yaw;
		float pitch;
		int kind;
		int resting;
		int seed;
	}

	public IceSpikeRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(IceSpike entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		state.yaw = net.minecraft.util.Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
		state.pitch = net.minecraft.util.Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		state.kind = entity.kind();
		state.resting = entity.restingFor();
		state.seed = entity.getId();
	}

	@Override
	protected boolean affectedByCulling(IceSpike entity) {
		return entity.size() < 2f;
	}

	@Override
	public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float scale = s.size;
		int alpha = 230;
		if (s.kind == IceSpike.DROPPED && s.resting >= 0) {
			// lying flat on the ground, then melting away
			int melt = Math.max(0, s.resting - groundTicks());
			float m = Math.min(1f, melt / (float) IceSpike.MELT_TICKS);
			scale *= 1f - m * 0.8f;
			alpha = (int) (230 * (1f - m));
		}
		if (alpha <= 4) return;
		pose.pushPose();
		pose.translate(0f, 0.15f * s.size, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-s.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(s.kind == IceSpike.DROPPED && s.resting >= 0 ? 4f : s.pitch));
		if (s.kind == IceSpike.SHOT) WindModels.rotate(pose, Axis.ZP.rotationDegrees((s.ageInTicks * 25f) % 360f));
		// the model's base sits at the origin; centre the spike on the entity
		pose.translate(0f, 0f, -0.6f * scale);
		// decision 130: a real crystal of ice, six flat faces and long points (round 21: a box spike)
		com.avatarbending.client.render.organic.WaterShapes.crystal(collector, pose, 1.25f * scale, 0.15f * scale, alpha, s.lightCoords);
		pose.popPose();
		super.submit(s, pose, collector, camera);
	}

	private static int groundTicks() {
		return com.avatarbending.config.BendingConfig.get().i("abilities.water.frost_barrage.groundTicks");
	}
}
