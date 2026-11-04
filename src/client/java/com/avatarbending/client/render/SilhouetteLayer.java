package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * The white figures of the silhouette impact frames (decision 119): while they last, the bender and the target are
 * drawn again over themselves in pure white, unlit, so they stand out of the black picture. Added to every creature's
 * renderer; the render state says whether this one is shown ({@link #SHOWN}, set in LivingEntityRendererMixin).
 */
public class SilhouetteLayer<S extends LivingEntityRenderState, M extends EntityModel<? super S>> extends RenderLayer<S, M> {
	public static final RenderStateDataKey<Boolean> SHOWN = RenderStateDataKey.create(() -> "avatarbending:silhouette");
	private static final Identifier WHITE = AvatarBending.id("textures/entity/white.png");

	public SilhouetteLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void attach(LivingEntityRenderer<?, ?, ?> renderer, LivingEntityRenderLayerRegistrationCallback.RegistrationHelper helper) {
		helper.register(new SilhouetteLayer((RenderLayerParent) renderer));
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		Boolean shown = state.getData(SHOWN);
		if (shown == null || !shown) return;
		for (int k = 0; k < 2; k++) {
			collector.order(4).submitModel(getParentModel(), state, pose, RenderTypes.eyes(WHITE), WindModels.FULL_BRIGHT,
					OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, null, EntityRenderState.NO_OUTLINE);
		}
	}
}
