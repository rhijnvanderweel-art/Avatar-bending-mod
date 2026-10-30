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
import com.avatarbending.block.StatueBlock;
import com.avatarbending.block.StatueBlockEntity;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.world.sanctuary.Statues;

/**
 * The Avatar statues (decision 115): each statue block draws its Blender mesh ({@code models/mesh/statue_<mesh>.abm},
 * exported at a quarter of its size like the sanctuary doors) with its stone texture, standing on the block's lower
 * half and looking towards the block's facing. While the statue is lit its glow mask (eyes, or Roku's gem) is drawn
 * again on top with the emissive render type, fading in and out. Drawn even when the block itself is off screen,
 * since the statue rises far above it.
 */
public class StatueRenderer implements BlockEntityRenderer<StatueBlockEntity, StatueRenderer.State> {
	private static final float EXPORT_SCALE = 4f;
	private static final int FADE_TICKS = 20;

	public static class State extends BlockEntityRenderState {
		Statues.Info info;
		Direction facing = Direction.SOUTH;
		float glow;
	}

	public StatueRenderer(BlockEntityRendererProvider.Context context) {
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(StatueBlockEntity statue, State state, float partialTick, Vec3 camera,
			ModelFeatureRenderer.CrumblingOverlay breakProgress) {
		BlockEntityRenderer.super.extractRenderState(statue, state, partialTick, camera, breakProgress);
		state.info = Statues.get(statue.statue());
		state.facing = statue.getBlockState().getValue(StatueBlock.FACING);
		state.glow = 0f;
		Level level = statue.getLevel();
		if (level == null || state.info == null || state.info.glow() == Statues.Glow.NONE) return;
		double t = level.getGameTime() + partialTick;
		if (t >= statue.litUntil()) return;
		float in = (float) Math.min(1.0, (t - statue.litSince()) / FADE_TICKS);
		float out = (float) Math.min(1.0, (statue.litUntil() - t) / FADE_TICKS);
		state.glow = Math.max(0f, Math.min(in, out));
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		Statues.Info info = state.info;
		if (info == null) return;
		MeshAsset mesh = MeshAsset.get(AvatarBending.id("models/mesh/statue_" + info.mesh() + ".abm"));
		if (mesh == null) return;
		Identifier texture = AvatarBending.id("textures/entity/statue/" + info.mesh() + ".png");
		int light = state.lightCoords;
		pose.pushPose();
		pose.translate(0.5f, 0.5f, 0.5f);
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.facing.toYRot()));
		float s = EXPORT_SCALE * info.scale();
		pose.scale(s, s, s);
		collector.submitCustomGeometry(pose, RenderTypes.entitySolid(texture), (p, buffer) -> mesh.submit(p, buffer, 0f, 0f, 0f, 0xFFFFFF, 1f, light));
		if (state.glow > 0.01f) {
			Identifier glowTex = AvatarBending.id("textures/entity/statue/" + info.mesh() + "_glow.png");
			int g = Math.round(255 * state.glow);
			int tint = g << 16 | g << 8 | g;
			collector.order(1).submitCustomGeometry(pose, RenderTypes.eyes(glowTex), (p, buffer) -> mesh.submit(p, buffer, 0f, 0f, 0f, tint, 1f,
					WindModels.FULL_BRIGHT));
		}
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
