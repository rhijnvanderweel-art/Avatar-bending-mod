package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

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
 * The glowing eyes of the Avatar State: the eye pixels drawn again over the bender's head with the emissive eyes
 * render type, so they shine in the dark, seen by everyone. They flare up when the state begins and then pulse slowly.
 */
public class AvatarEyesLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	private static final Identifier EYES = AvatarBending.id("textures/entity/avatar/eyes.png");

	public AvatarEyesLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null || !pub.avatarState() || state.isInvisible) return;
		float pulse = 0.82f + 0.18f * (float) Math.sin(state.ageInTicks * 0.15f);
		collector.order(1).submitModel(getParentModel(), state, pose, RenderTypes.eyes(EYES), WindModels.FULL_BRIGHT,
				OverlayTexture.NO_OVERLAY, FireModels.scale(0xFFFFFF, pulse), null, EntityRenderState.NO_OUTLINE);
	}
}
