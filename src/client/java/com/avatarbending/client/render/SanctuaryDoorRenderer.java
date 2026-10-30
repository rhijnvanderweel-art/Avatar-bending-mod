package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.block.SanctuaryDoorBlock;
import com.avatarbending.block.SanctuaryDoorBlockEntity;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;

/**
 * The sanctuary's great doors (decision 115): each hinge block draws its leaf, the Minecraft-style Blender mesh
 * ({@code models/mesh/sanctuary_door_left/right.abm}, exported at a quarter of its size: 4 blocks wide, 12 high), and
 * swings it inwards about the hinge over {@code world.sanctuary.doorSwingTicks} when the doorway opens, back when it
 * shuts. The mesh's outside (+Z) faces the block's facing, the way visitors come.
 */
public class SanctuaryDoorRenderer implements BlockEntityRenderer<SanctuaryDoorBlockEntity, SanctuaryDoorRenderer.State> {
	private static final Identifier LEFT = AvatarBending.id("models/mesh/sanctuary_door_left.abm");
	private static final Identifier RIGHT = AvatarBending.id("models/mesh/sanctuary_door_right.abm");
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/sanctuary/door.png");
	private static final float EXPORT_SCALE = 4f;

	public static class State extends BlockEntityRenderState {
		Direction facing = Direction.NORTH;
		boolean left = true;
		/** 0 shut, 1 wide open. */
		float swing;
	}

	public SanctuaryDoorRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(SanctuaryDoorBlockEntity door, State state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(door, state, partialTick, camera, breakProgress);
		state.facing = door.getBlockState().getValue(SanctuaryDoorBlock.FACING);
		state.left = door.getBlockState().getValue(SanctuaryDoorBlock.SIDE) == SanctuaryDoorBlock.Side.LEFT;
		Level level = door.getLevel();
		double t = level == null ? 0 : level.getGameTime() + partialTick;
		float p = (float) Math.max(0.0, Math.min(1.0, (t - door.changedAt()) / Math.max(1, BendingConfig.get().i("world.sanctuary.doorSwingTicks"))));
		// heavy doors: slow to start, slow to settle
		float eased = p * p * (3f - 2f * p);
		state.swing = door.open() ? eased : 1f - eased;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		MeshAsset mesh = MeshAsset.get(state.left ? LEFT : RIGHT);
		if (mesh == null) return;
		int light = state.lightCoords;
		pose.pushPose();
		pose.translate(0.5f, 0f, 0.5f);
		// local +Z = out of the sanctuary, local +X = the visitor's right
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.facing.toYRot()));
		// to the hinge corner, then swing inwards (towards -Z)
		pose.translate(state.left ? -0.5f : 0.5f, 0f, 0f);
		float angle = 90f * state.swing;
		WindModels.rotate(pose, Axis.YP.rotationDegrees(state.left ? angle : -angle));
		pose.scale(EXPORT_SCALE, EXPORT_SCALE, EXPORT_SCALE);
		// the mesh's hinges sit at x = -1 (left leaf) and x = +1 (right leaf)
		pose.translate(state.left ? 1f : -1f, 0f, 0f);
		collector.submitCustomGeometry(pose, RenderTypes.entitySolid(TEXTURE), (p, buffer) -> mesh.submit(p, buffer, 0f, 0f, 0f, 0xFFFFFF, 1f, light));
		pose.popPose();
	}

	@Override
	public boolean shouldRenderOffScreen() {
		return true;
	}

	@Override
	public int getViewDistance() {
		return BendingConfig.get().i("world.sanctuary.statueViewDistance");
	}
}
