package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.RandomSource;

import com.avatarbending.entity.TitanWallEntity;

/**
 * Titan Wall (decision 109): a colossal slab of layered rock built from great blocks (so it looks quarried out of the
 * mountain, not smooth), rising out of the ground and then hinging forward on its foot until it lies flat. Once down it
 * cracks apart and sinks into the ground.
 */
public class TitanWallRenderer extends EntityRenderer<TitanWallEntity, TitanWallRenderer.State> {
	private static final float BLOCK = 8f;

	public static class State extends EntityRenderState {
		float width;
		float fullHeight;
		float raised;
		float tilt;
		float crumble;
		float yaw;
	}

	public TitanWallRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TitanWallEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.width = entity.width();
		state.fullHeight = entity.fullHeight();
		state.raised = entity.size();
		state.tilt = entity.tilt();
		state.crumble = entity.crumble();
		state.yaw = entity.getYRot();
	}

	@Override
	protected boolean affectedByCulling(TitanWallEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.raised < 0.2f) return;
		float thick = Math.max(4f, state.width * 0.12f);
		int cols = Math.max(1, Math.round(state.width / BLOCK));
		int rows = Math.max(1, Math.round(state.fullHeight / BLOCK));
		float cw = state.width / cols, rh = state.fullHeight / rows;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		// rises out of the ground: everything below the surface is simply hidden by it
		pose.translate(0, state.raised - state.fullHeight, 0);
		// hinge on the front foot, tipping forward (+z)
		pose.translate(0, 0, thick * 0.5f);
		WindModels.rotate(pose, Axis.XP.rotationDegrees(state.tilt));
		pose.translate(0, 0, -thick * 0.5f);
		pose.translate(0, -state.crumble * 6f, 0);
		RandomSource rnd = RandomSource.create(42);
		for (int r = 0; r < rows; r++) {
			for (int k = 0; k < cols; k++) {
				float jitter = rnd.nextFloat();
				float crack = state.crumble * (0.5f + jitter) * 3f;
				pose.pushPose();
				pose.translate(-state.width * 0.5f + (k + 0.5f) * cw + (jitter - 0.5f) * crack, (r + 0.5f) * rh,
						(jitter - 0.5f) * thick * 0.25f);
				pose.scale(cw * 1.04f, rh * 1.04f, thick * (0.85f + 0.3f * jitter));
				int shade = 0xFF000000 | (int) (0x8A * (0.85f + 0.3f * jitter)) << 16 | (int) (0x78 * (0.85f + 0.3f * jitter)) << 8
						| (int) (0x66 * (0.85f + 0.3f * jitter));
				EarthModels.rock(collector, EarthModels.slab(), state, pose, state.lightCoords, shade);
				pose.popPose();
			}
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
