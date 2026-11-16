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
 * The glowing eyes of the Avatar State (decisions 110, 112, 121: neon, like eyes in a shader). All emissive and
 * additive, so they shine in the dark for everyone: the four white-hot eye pixels themselves over the skin, then in
 * front of the face three glows per eye shaped like the eye itself, a 2 x 1 pixel bar (not an oval): a tight bright
 * halo hugging the pixels like a neon tube, a blue glow round it and a faint wide haze, each falling off with the
 * distance from the bar's edge, the way bloom spreads from a lit shape. The textures are premultiplied, as the eyes
 * render type adds colour and ignores alpha. The light hums: a slow breath with a faint, quick neon flicker on top.
 */
public class AvatarEyesLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final Identifier EYES = AvatarBending.id("textures/entity/avatar/eyes.png");
	private static final Identifier NEON_CORE = AvatarBending.id("textures/entity/avatar/eye_neon_core.png");
	private static final Identifier NEON_MID = AvatarBending.id("textures/entity/avatar/eye_neon_mid.png");
	private static final Identifier NEON_WIDE = AvatarBending.id("textures/entity/avatar/eye_neon_wide.png");
	/** Eye centres on the face, in model pixels (x across, y down from the top of the head). */
	private static final float[] EYE_X = {-2f, 2f};
	private static final float EYE_Y = -3.5f;
	/** The glows, widest first: their texture, how far they reach past the eye (model pixels), colour, strength. */
	private static final Bloom[] BLOOMS = {
			new Bloom(NEON_WIDE, 3.5f, 0x1F6BFF, 0.32f),
			new Bloom(NEON_MID, 1.5f, 0x3FA8FF, 0.8f),
			new Bloom(NEON_CORE, 0.5f, 0xE6F8FF, 0.95f)};

	private record Bloom(Identifier texture, float margin, int rgb, float strength) {
	}

	public AvatarEyesLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null || !pub.avatarState() || state.isInvisible) return;
		float t = state.ageInTicks;
		// a slow breath, and over it the faint quick flicker of a neon tube
		float pulse = 0.9f + 0.1f * (float) Math.sin(t * 0.15f) + 0.035f * (float) Math.sin(t * 2.7f) * (float) Math.sin(t * 0.9f);
		collector.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(EYES), WindModels.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, FireModels.scale(0xFFFFFF, pulse), null, EntityRenderState.NO_OUTLINE);
		pose.pushPose();
		getParentModel().head.translateAndRotate(pose);
		// just in front of the face (model space: 1/16 block per pixel, the face at z = -4)
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		pose.translate(0, 0, -4.1f);
		for (Bloom b : BLOOMS) {
			// each glow is the eye's 2 x 1 bar grown by its margin on every side, so its shape follows the pixels
			float w = 2f + 2f * b.margin(), h = 1f + 2f * b.margin();
			collector.order(2).submitCustomGeometry(pose, RenderTypes.eyes(b.texture()), (p, buffer) -> {
				for (float x : EYE_X) quad(p, buffer, x, EYE_Y, w, h, FireModels.scale(b.rgb(), b.strength() * pulse));
			});
		}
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
