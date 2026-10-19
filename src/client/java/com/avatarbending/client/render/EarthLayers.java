package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;

import com.avatarbending.bender.PublicBenderState;

/**
 * Earth on the body, for every viewer, from the bender's public visual flags: Stone Armor (a full suit of rock over
 * the body, darker and more cracked as it wears down) and Stone Fists (stone gauntlets on both hands). Works for any
 * humanoid model (players now, NPC benders later).
 */
public class EarthLayers<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	public EarthLayers(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null) return;
		int armor = pub.visual("earth.stone_armor");
		if (armor != 0) {
			int tint = armor >= 3 ? 0xFFA49A8E : armor == 2 ? 0xFFCFC8BE : 0xFFFFFFFF;
			collector.order(1).submitModel(EarthModels.armor(), state, pose, RenderTypes.armorCutoutNoCull(EarthModels.STONE_ARMOR), light,
					OverlayTexture.NO_OVERLAY, tint, null, state.outlineColor);
		}
		if (pub.visual("earth.stone_fists") != 0) {
			for (HumanoidArm arm : HumanoidArm.values()) {
				pose.pushPose();
				getParentModel().translateToHand(state, arm, pose);
				pose.translate((arm == HumanoidArm.LEFT ? 1f : -1f) / 16f, 8.5f / 16f, 0f);
				gauntlet(pose, collector, state, light);
				pose.popPose();
			}
		}
	}

	/** First person: the gauntlet on the visible arm. */
	public static void firstPersonFist(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, int light) {
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 8.5f / 16f, 0f);
		gauntlet(pose, collector, new EntityRenderState(), light);
		pose.popPose();
	}

	private static void gauntlet(PoseStack pose, SubmitNodeCollector collector, EntityRenderState state, int light) {
		EarthModels.rock(collector, EarthModels.gauntlet(), state, pose, light);
	}
}
