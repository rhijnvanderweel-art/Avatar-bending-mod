package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * The benders' blessing necklace on an NPC (decision 115), drawn only when it has been made visible with
 * {@code /bending blessing}: a golden chain hanging down the chest with a pendant of the four elements, a flat picture
 * just in front of the body that moves with it.
 */
public class BlessingLayer extends RenderLayer<NpcRenderer.State, HumanoidModel<NpcRenderer.State>> {
	private static final Identifier TEXTURE = AvatarBending.id("textures/entity/npc/blessing.png");

	public BlessingLayer(RenderLayerParent<NpcRenderer.State, HumanoidModel<NpcRenderer.State>> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, NpcRenderer.State state, float yRot, float xRot) {
		if (!state.blessing || state.isInvisible) return;
		pose.pushPose();
		getParentModel().body.translateAndRotate(pose);
		// model space: 1/16 block per pixel, the chest's front at z = -2 (a hair further out, over the shirt layer)
		pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
		pose.translate(0, 0, -2.35f);
		collector.order(1).submitCustomGeometry(pose, RenderTypes.entityCutout(TEXTURE), (p, buffer) -> {
			vertex(p, buffer, -4f, 0f, 0f, 0f, light);
			vertex(p, buffer, -4f, 8f, 0f, 1f, light);
			vertex(p, buffer, 4f, 8f, 1f, 1f, light);
			vertex(p, buffer, 4f, 0f, 1f, 0f, light);
			vertex(p, buffer, 4f, 0f, 1f, 0f, light);
			vertex(p, buffer, 4f, 8f, 1f, 1f, light);
			vertex(p, buffer, -4f, 8f, 0f, 1f, light);
			vertex(p, buffer, -4f, 0f, 0f, 0f, light);
		});
		pose.popPose();
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer buffer, float x, float y, float u, float v, int light) {
		buffer.addVertex(p, x, y, 0f).setColor(0xFFFFFFFF).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
				.setNormal(p, 0f, 0f, -1f);
	}
}
