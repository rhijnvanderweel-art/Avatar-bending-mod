package com.avatarbending.client.render;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;

import com.avatarbending.entity.KoiChunk;

/**
 * The piece of ground a Koizilla threw (decision 126): its real blocks, joined as they lay, turning over slowly as
 * the lump flies.
 */
public class KoiChunkRenderer extends EntityRenderer<KoiChunk, KoiChunkRenderer.State> {
	public static class State extends EntityRenderState {
		List<int[]> blocks = List.of();
		BlockPos at = BlockPos.ZERO;
		int seed;
	}

	public KoiChunkRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	protected boolean affectedByCulling(KoiChunk entity) {
		return false;
	}

	@Override
	public void extractRenderState(KoiChunk entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.blocks = entity.blocks();
		state.at = entity.blockPosition();
		state.seed = entity.getId();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.blocks.isEmpty()) {
			float t = state.ageInTicks;
			pose.pushPose();
			WindModels.rotate(pose, Axis.YP.rotationDegrees((state.seed * 37) % 360 + t * 2.2f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 5.5f));
			WindModels.rotate(pose, Axis.ZP.rotationDegrees(15f + t * 1.3f));
			BlockCubes.submit(collector, pose, LumpCubes.of(state.blocks, state.at), state.lightCoords);
			pose.popPose();
		}
		super.submit(state, pose, collector, camera);
	}
}
