package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
 * over about its own slanted axis, a little smaller than a full block. A whole tree (decision 122) is drawn block by
 * block, its logs and leaves as they stood (the faces between two of its blocks left out), rolling over slowly about
 * its middle.
 */
public class TsunamiDebrisRenderer extends EntityRenderer<TsunamiDebris, TsunamiDebrisRenderer.State> {
	public static class State extends EntityRenderState {
		BlockState block = Blocks.OAK_LOG.defaultBlockState();
		BlockPos at = BlockPos.ZERO;
		int seed;
		List<int[]> tree = List.of();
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
		state.tree = entity.blocks();
	}

	@Override
	protected boolean affectedByCulling(TsunamiDebris entity) {
		return entity.blocks().isEmpty();
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (!state.tree.isEmpty()) {
			tree(state, pose, collector);
			super.submit(state, pose, collector, camera);
			return;
		}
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

	/** A whole tree: every block where it stood in the tree, rolling over slowly about the middle. */
	private static void tree(State state, PoseStack pose, SubmitNodeCollector collector) {
		float t = state.ageInTicks;
		Set<Long> filled = new HashSet<>();
		for (int[] b : state.tree) filled.add(BlockPos.asLong(b[0], b[1], b[2]));
		List<BlockCubes.Cube> cubes = new ArrayList<>(state.tree.size());
		for (int[] b : state.tree) {
			// the faces against another block of the tree are hidden
			int faces = 0;
			for (int d = 0; d < 6; d++) {
				int[] n = NEIGHBOURS[d];
				if (!filled.contains(BlockPos.asLong(b[0] + n[0], b[1] + n[1], b[2] + n[2]))) faces |= 1 << d;
			}
			if (faces == 0) continue;
			BlockState block = BlockCubes.state(b[3], Blocks.OAK_LEAVES.defaultBlockState());
			cubes.add(new BlockCubes.Cube(b[0] - 0.5f, b[1] - 0.5f, b[2] - 0.5f, 1f, 1f, 1f, BlockCubes.material(block, state.at), faces));
		}
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees((state.seed * 37) % 360 + t * 0.8f));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * (1.6f + state.seed % 3 * 0.4f)));
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(20f + t * 0.5f));
		BlockCubes.submit(collector, pose, cubes, state.lightCoords);
		pose.popPose();
	}

	/** The six neighbours in BlockCubes' face order: down, up, north, south, west, east. */
	private static final int[][] NEIGHBOURS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
}
