package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.PublicBenderState;

/**
 * A face Koh has taken (decision 128): over the front of the head, in front of the hat layer too, a plate of smooth
 * skin with nothing on it, faint hollows where the eyes and mouth were. Everyone sees it (the public visual
 * {@code koh.faceless}). The skin is the same pale tone for everyone: the game gives no way to read a player's own skin
 * colour on every client, and the blankness is what matters.
 */
public class FacelessLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final Identifier FACELESS = AvatarBending.id("textures/entity/koh/faceless.png");

	public FacelessLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null || pub.visual("koh.faceless") == 0 || state.isInvisible) return;
		pose.pushPose();
		getParentModel().head.translateAndRotate(pose);
		// model pixels: the face is the square x -4..4, y -8..0 at z = -4; the hat layer stands half a pixel out
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		pose.translate(0, 0, -4.56f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityCutout(FACELESS), (p, b) -> quad(p, b, light));
		pose.popPose();
	}

	private static void quad(PoseStack.Pose p, VertexConsumer b, int light) {
		float x0 = -4.55f, x1 = 4.55f, y0 = -8.55f, y1 = 0.05f;
		vertex(p, b, x0, y0, 0f, 0f, light);
		vertex(p, b, x0, y1, 0f, 1f, light);
		vertex(p, b, x1, y1, 1f, 1f, light);
		vertex(p, b, x1, y0, 1f, 0f, light);
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer b, float x, float y, float u, float v, int light) {
		b.addVertex(p, x, y, 0f).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0f, 0f, -1f);
	}
}
