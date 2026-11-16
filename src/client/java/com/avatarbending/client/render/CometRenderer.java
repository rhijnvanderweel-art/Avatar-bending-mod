package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.entity.CometEntity;

/**
 * Comet Fall's meteor (decisions 109, 115): the rock modelled in Blender ({@code models/mesh/comet.abm}, dark basalt
 * with molten cracks), tumbling, its cracks and a ragged mantle of flame glowing on top ({@code comet_glow.abm}, drawn
 * emissive), and a tail of the same flame stretched out behind it, fading. No rings any more: the fire shell made of
 * the shared wind ball read as rings around the rock. Without the meshes it falls back to that old look.
 */
public class CometRenderer extends EntityRenderer<CometEntity, CometRenderer.State> {
	private static final Identifier ROCK_MESH = AvatarBending.id("models/mesh/comet.abm");
	private static final Identifier GLOW_MESH = AvatarBending.id("models/mesh/comet_glow.abm");
	private static final Identifier ROCK_TEX = AvatarBending.id("textures/entity/comet/rock.png");
	private static final Identifier GLOW_TEX = AvatarBending.id("textures/entity/comet/glow.png");

	public static class State extends EntityRenderState {
		float size;
		float yaw;
		float pitch;
	}

	public CometRenderer(EntityRendererProvider.Context context) {
		super(context);
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(CometEntity entity, State state, float partialTick) {
		super.extractRenderState(entity, state, partialTick);
		state.size = entity.size();
		Vec3 v = entity.getDeltaMovement();
		if (v.lengthSqr() > 1e-6) {
			state.yaw = (float) Math.toDegrees(Math.atan2(-v.x, v.z));
			state.pitch = (float) Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, v.normalize().y))));
		}
	}

	@Override
	protected boolean affectedByCulling(CometEntity entity) {
		return false;
	}

	@Override
	public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		MeshAsset rock = MeshAsset.get(ROCK_MESH);
		MeshAsset glow = MeshAsset.get(GLOW_MESH);
		if (rock != null && glow != null) {
			meshes(state, pose, collector, rock, glow);
			super.submit(state, pose, collector, camera);
			return;
		}
		float t = state.ageInTicks;
		float s = state.size;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-state.pitch));
		// the rock, slowly tumbling
		pose.pushPose();
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 2f % 360f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 1.3f % 360f));
		pose.scale(s * 0.9f, s * 0.9f, s * 0.9f);
		EarthModels.rock(collector, EarthModels.boulder(), state, pose, WindModels.FULL_BRIGHT, 0xFFFF9A6A);
		pose.popPose();
		// the burning shell and the bow wave in front
		pose.pushPose();
		WindModels.rotate(pose, Axis.ZP.rotationDegrees(t * 9f % 360f));
		pose.scale(s * 1.15f, s * 1.15f, s * 1.15f);
		FireModels.fire(collector, WindModels.ball(), state, pose, false, 0xE6FFFFFF);
		pose.popPose();
		pose.pushPose();
		pose.translate(0, 0, s * 0.45f);
		pose.scale(s * 1.4f, s * 1.4f, s * 0.6f);
		FireModels.glow(collector, WindModels.ball(), state, pose, WindModels.WIND_TEXTURE, 0xFFF4D8, 0.55f);
		pose.popPose();
		// the tail
		for (int k = 1; k <= 6; k++) {
			pose.pushPose();
			float w = s * (1.1f - k * 0.13f);
			pose.translate((float) Math.sin(t * 0.2f + k) * 0.6f, 0, -s * 0.55f * k);
			pose.scale(w, w, s * 0.9f);
			FireModels.fire(collector, WindModels.ball(), state, pose, false, (int) (220 - k * 28) << 24 | 0xFFFFFF);
			FireModels.glow(collector, WindModels.ball(), state, pose, FireModels.FIRE, FireModels.glowColor(false), 0.5f - k * 0.06f);
			pose.popPose();
		}
		pose.popPose();
		super.submit(state, pose, collector, camera);
	}

	/** The Blender comet: the rock, its glowing cracks and flame mantle, and a fading flame tail behind. */
	private static void meshes(State state, PoseStack pose, SubmitNodeCollector collector, MeshAsset rock, MeshAsset glow) {
		float t = state.ageInTicks;
		float s = state.size;
		pose.pushPose();
		WindModels.rotate(pose, Axis.YP.rotationDegrees(-state.yaw));
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-state.pitch));
		// the tail first: stretched copies of the flame mantle streaming back along the fall, dimmer and wider
		for (int k = 1; k <= 5; k++) {
			float a = 0.75f - k * 0.13f;
			pose.pushPose();
			pose.translate((float) Math.sin(t * 0.17f + k) * s * 0.03f, 0, -s * 0.42f * k);
			WindModels.rotate(pose, Axis.ZP.rotationDegrees((t * (6f + k) + k * 50f) % 360f));
			float w = s * (1.05f + k * 0.06f);
			pose.scale(w, w, s * 1.1f);
			collector.submitCustomGeometry(pose, RenderTypes.eyes(GLOW_TEX), (p, buffer) -> glow.submit(p, buffer, 0f, 0f, -t * 0.03f, 0xFFFFFF, a,
					WindModels.FULL_BRIGHT));
			pose.popPose();
		}
		// the rock and its molten cracks, slowly tumbling
		pose.pushPose();
		WindModels.rotate(pose, Axis.XP.rotationDegrees(t * 1.6f % 360f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees(t * 1.1f % 360f));
		pose.scale(s, s, s);
		collector.submitCustomGeometry(pose, RenderTypes.entityCutoutCull(ROCK_TEX), (p, buffer) -> rock.submit(p, buffer, 0f, 0f, 0f, 0xFFFFFF, 1f,
				WindModels.FULL_BRIGHT));
		float flicker = 0.85f + 0.15f * (float) Math.sin(t * 0.9f);
		collector.submitCustomGeometry(pose, RenderTypes.eyes(GLOW_TEX), (p, buffer) -> glow.submit(p, buffer, 0f, 0f, -t * 0.02f, 0xFFFFFF, flicker,
				WindModels.FULL_BRIGHT));
		pose.popPose();
		pose.popPose();
	}
}
