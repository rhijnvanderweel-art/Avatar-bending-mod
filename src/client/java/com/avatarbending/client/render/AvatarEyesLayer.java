package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.PublicBenderState;

/**
 * The glowing eyes of the Avatar State (decision 110: brighter, as if through a shader). Three layers, all emissive and
 * additive, so they shine in the dark for everyone: the eye pixels themselves over the skin, then in front of the face
 * a soft blue bloom around each eye (white-hot at the heart) and a thin horizontal lens streak through it. They flare
 * when the state begins and then breathe slowly.
 */
public class AvatarEyesLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final Identifier EYES = AvatarBending.id("textures/entity/avatar/eyes.png");
	private static final Identifier GLOW = AvatarBending.id("textures/entity/avatar/eye_glow.png");
	private static final Identifier STREAK = AvatarBending.id("textures/entity/avatar/eye_streak.png");
	/** Eye centres on the face, in model pixels (x across, y down from the top of the head). */
	private static final float[] EYE_X = {-2f, 2f};
	private static final float EYE_Y = -3.5f;

	public AvatarEyesLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null || !pub.avatarState() || state.isInvisible) return;
		float pulse = 0.85f + 0.15f * (float) Math.sin(state.ageInTicks * 0.15f);
		collector.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(EYES), WindModels.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, FireModels.scale(0xFFFFFF, pulse), null, EntityRenderState.NO_OUTLINE);
		pose.pushPose();
		getParentModel().head.translateAndRotate(pose);
		// just in front of the face (model space: 1/16 block per pixel, the face at z = -4)
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		pose.translate(0, 0, -4.15f);
		float halo = 5.5f + 0.8f * (float) Math.sin(state.ageInTicks * 0.15f);
		int haloColor = FireModels.scale(0x6FC4FF, pulse);
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(GLOW), (p, buffer) -> {
			for (float x : EYE_X) {
				quad(p, buffer, x, EYE_Y, halo, halo, haloColor);
				quad(p, buffer, x, EYE_Y, 2.2f, 2.2f, FireModels.scale(0xFFFFFF, pulse));
			}
		});
		int streakColor = FireModels.scale(0x9FDCFF, pulse * 0.9f);
		collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(STREAK), (p, buffer) -> {
			for (float x : EYE_X) quad(p, buffer, x, EYE_Y, 9f * pulse, 1.3f, streakColor);
		});
		pose.popPose();
	}

	/** A flat glow centred on (x, y), {@code w} by {@code h} pixels, facing out of the face. */
	private static void quad(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float w, float h, int rgb) {
		int color = 0xFF000000 | rgb;
		float x0 = x - w * 0.5f, x1 = x + w * 0.5f, y0 = y - h * 0.5f, y1 = y + h * 0.5f;
		vertex(p, buffer, x0, y0, 0f, 0f, color);
		vertex(p, buffer, x0, y1, 0f, 1f, color);
		vertex(p, buffer, x1, y1, 1f, 1f, color);
		vertex(p, buffer, x1, y0, 1f, 0f, color);
		// and the other side, so it shows whichever way the quad's winding faces
		vertex(p, buffer, x1, y0, 1f, 0f, color);
		vertex(p, buffer, x1, y1, 1f, 1f, color);
		vertex(p, buffer, x0, y1, 0f, 1f, color);
		vertex(p, buffer, x0, y0, 0f, 0f, color);
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float u, float v, int color) {
		buffer.addVertex(p, x, y, 0f).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(WindModels.FULL_BRIGHT)
				.setNormal(p, 0f, 0f, -1f);
	}
}
