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
import net.minecraft.util.Mth;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.render.model.MeshAsset;
import com.avatarbending.spirit.library.WanShiTong;

/**
 * Draws Wan Shi Tong (decision 128) from his Blender meshes ({@code tools/blender/build_wan_shi_tong.py}): breathing and
 * turning his head at rest ({@code wan_shi_tong_idle}, 16 frames of 3 ticks), turning to the listener with his beak
 * moving while he speaks ({@code _talk}, 12 frames of 1.5 ticks, from the tick it began), beating his wings in flight
 * ({@code _fly}, 12 frames a tick). The animation's start is in game time, so every client shows the same frame. His
 * head follows the player he watches: the whole body turns slowly, the head further.
 */
public class WanShiTongRenderer extends EntityRenderer<WanShiTong, WanShiTongRenderer.State> {
	private static final Identifier IDLE = mesh("wan_shi_tong_idle"), TALK = mesh("wan_shi_tong_talk"), FLY = mesh("wan_shi_tong_fly");
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/wan_shi_tong/wan_shi_tong.png");
	private static final float SCALE = 2.2f;

	public static class State extends EntityRenderState {
		int anim;
		float yaw, frame;
	}

	private static Identifier mesh(String name) {
		return AvatarBending.id("models/mesh/" + name + ".abm");
	}

	public WanShiTongRenderer(EntityRendererProvider.Context context) {
		super(context);
		this.shadowRadius = 1.4f;
	}

	@Override
	public State createRenderState() {
		return new State();
	}

	@Override
	public void extractRenderState(WanShiTong owl, State state, float partialTick) {
		super.extractRenderState(owl, state, partialTick);
		state.anim = owl.anim();
		// the body turns with the head, so the model (one piece) faces where he looks
		state.yaw = Mth.rotLerp(partialTick, owl.yHeadRotO, owl.yHeadRot);
		float since = (float) (owl.level().getGameTime() - owl.animAt()) + partialTick;
		state.frame = switch (state.anim) {
			case WanShiTong.TALK -> Math.min(11f, Math.max(0f, since / 1.5f));
			case WanShiTong.FLY -> (Math.max(0f, since) / 1f) % 12f;
			default -> ((owl.tickCount + partialTick) / 3f) % 16f;
		};
	}

	@Override
	public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
		MeshAsset mesh = MeshAsset.get(switch (st.anim) {
			case WanShiTong.TALK -> TALK;
			case WanShiTong.FLY -> FLY;
			default -> IDLE;
		});
		if (mesh != null) {
			pose.pushPose();
			WindModels.rotate(pose, Axis.YP.rotationDegrees(-st.yaw));
			pose.scale(SCALE, SCALE, SCALE);
			float frame = st.frame;
			int light = st.lightCoords;
			collector.order(0).submitCustomGeometry(pose, RenderTypes.entityCutoutCull(TEXTURE),
					(p, b) -> mesh.submit(p, b, frame, 0f, 0f, 0xFFFFFF, 1f, light));
			pose.popPose();
		}
		super.submit(st, pose, collector, camera);
	}
}
