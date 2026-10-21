package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import com.avatarbending.AvatarBending;
import com.avatarbending.block.SunLensBlock;
import com.avatarbending.block.SunLensBlockEntity;
import com.avatarbending.registry.ModBlocks;

/**
 * The Fire Temple's noon sunbeam: from each sun lens a column of warm light falls straight down to the first thing
 * below (the meditation mat), fading in and out around noon ({@link SunLensBlock#beamStrength}). Neighbouring lenses
 * form one wide beam: only the outer faces of the group are drawn. Same for every player (time of day and the blocks
 * are the same for all).
 */
public class SunLensRenderer implements BlockEntityRenderer<SunLensBlockEntity, SunLensRenderer.State> {
	private static final Identifier BEAM = AvatarBending.id("textures/misc/sun_beam.png");
	private static final int MAX_LENGTH = 24;
	private static final float INSET = 0.02f;

	public static class State extends BlockEntityRenderState {
		float strength;
		float length;
		float time;
		/** Bit per horizontal side (north, south, west, east) that faces away from the lens group. */
		int sides;
	}

	public SunLensRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SunLensBlockEntity lens, State state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(lens, state, partialTick, camera, breakProgress);
		Level level = lens.getLevel();
		state.strength = 0f;
		if (level == null) return;
		BlockPos pos = lens.getBlockPos();
		state.strength = SunLensBlock.beamStrength(level, pos, partialTick);
		if (state.strength <= 0f) return;
		state.time = (level.getGameTime() % 24000L) + partialTick;
		state.length = length(level, pos);
		int sides = 0;
		Direction[] dirs = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
		for (int k = 0; k < 4; k++) {
			if (!level.getBlockState(pos.relative(dirs[k])).is(ModBlocks.SUN_LENS)) sides |= 1 << k;
		}
		state.sides = sides;
	}

	/** Down to the top of the first thing under the lens. */
	private static float length(Level level, BlockPos lens) {
		BlockPos.MutableBlockPos p = lens.mutable();
		for (int k = 1; k <= MAX_LENGTH; k++) {
			p.move(Direction.DOWN);
			BlockState s = level.getBlockState(p);
			if (s.isAir()) continue;
			VoxelShape shape = s.getShape(level, p);
			double top = shape.isEmpty() ? 0.0 : shape.max(Direction.Axis.Y);
			return (float) (k - top);
		}
		return MAX_LENGTH;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		if (state.strength <= 0f || state.length <= 0f) return;
		int alpha = Math.round(state.strength * 200f);
		int color = alpha << 24 | 0xFFE6A8;
		float bottom = -state.length;
		float v0 = state.time * 0.004f;
		float v1 = v0 + state.length / 4f;
		int sides = state.sides;
		collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(BEAM, true), (p, buffer) -> {
			float a = INSET, b = 1f - INSET;
			if ((sides & 1) != 0) quad(p, buffer, color, a, a, b, a, bottom, v0, v1); // north
			if ((sides & 2) != 0) quad(p, buffer, color, b, b, a, b, bottom, v0, v1); // south
			if ((sides & 4) != 0) quad(p, buffer, color, a, b, a, a, bottom, v0, v1); // west
			if ((sides & 8) != 0) quad(p, buffer, color, b, a, b, b, bottom, v0, v1); // east
		});
	}

	/** One vertical face of the beam from (x0, z0) to (x1, z1), from the lens's underside (y 0) down to {@code bottom}. */
	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int color, float x0, float z0, float x1, float z1, float bottom,
			float v0, float v1) {
		vertex(pose, buffer, color, x0, 0f, z0, 0f, v0);
		vertex(pose, buffer, color, x0, bottom, z0, 0f, v1);
		vertex(pose, buffer, color, x1, bottom, z1, 1f, v1);
		vertex(pose, buffer, color, x1, 0f, z1, 1f, v0);
		// and the back of it, so the far side of the beam shows through the near side
		vertex(pose, buffer, color, x1, 0f, z1, 1f, v0);
		vertex(pose, buffer, color, x1, bottom, z1, 1f, v1);
		vertex(pose, buffer, color, x0, bottom, z0, 0f, v1);
		vertex(pose, buffer, color, x0, 0f, z0, 0f, v0);
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, int color, float x, float y, float z, float u, float v) {
		buffer.addVertex(pose, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(0xF000F0)
				.setNormal(pose, 0f, 1f, 0f);
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return 96;
	}
}
