package com.avatarbending.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;

import com.avatarbending.entity.LiftedEarth;

/**
 * Ground or a tree held up by Earth Lift (decision 131): its real blocks exactly as they lay, upright and square to the
 * world (so they can be set down block for block), the faces between two of its blocks left out. While it is held it
 * hangs with a slow heave, as if the bender strained to keep it up.
 */
public class LiftedEarthRenderer extends EntityRenderer<LiftedEarth, LiftedEarthRenderer.State> {
	public static class State extends EntityRenderState {
		List<int[]> blocks = List.of();
		BlockPos at = BlockPos.ZERO;
		int stage;
		int seed;
	}

	public LiftedEarthRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(LiftedEarth entity) {
		return false;
	}

	@Override
	public void extractRenderState(LiftedEarth entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.blocks = entity.blocks();
		state.at = entity.blockPosition();
		state.stage = entity.state();
		state.seed = entity.getId();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.blocks.isEmpty()) {
			pose.pushPose();
			if (state.stage == LiftedEarth.HELD) {
				float t = state.ageInTicks + state.seed;
				pose.translate(0f, 0.06f * (float) Math.sin(t * 0.18f), 0f);
			}
			BlockCubes.submit(collector, pose, LumpCubes.of(state.blocks, state.at), state.lightCoords);
			pose.popPose();
		}
		super.submit(state, pose, collector, camera);
	}
}
