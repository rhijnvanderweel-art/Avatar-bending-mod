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
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.entity.TsunamiDebris;

/**
 * A block the tsunami carries (decision 121), drawn as the real block it was torn from (BlockCubes), tumbling over and
 * over about its own slanted axis, a little smaller than a full block.
 */
public class TsunamiDebrisRenderer extends EntityRenderer<TsunamiDebris, TsunamiDebrisRenderer.State> {
	public static class State extends EntityRenderState {
		BlockState block = Blocks.OAK_LOG.defaultBlockState();
		BlockPos at = BlockPos.ZERO;
		int seed;
	}

	public TsunamiDebrisRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(TsunamiDebris entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.block = BlockCubes.state(entity.blockId(), Blocks.OAK_LOG.defaultBlockState());
		state.at = entity.blockPosition();
		state.seed = entity.getId();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		float t = state.ageInTicks;
		float s = 0.85f;
		pose.pushPose();
		pose.translate(0f, 0.45f, 0f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees((state.seed * 37) % 360 + t * (5 + state.seed % 7)));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * (9 + state.seed % 5)));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(t * (3 + state.seed % 4)));
		BlockCubes.Material m = BlockCubes.material(state.block, state.at);
		BlockCubes.submit(collector, pose, List.of(new BlockCubes.Cube(-s / 2, -s / 2, -s / 2, s, s, s, m, BlockCubes.ALL)), state.lightCoords);
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}
}
