package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

import com.avatarbending.bender.PublicBenderState;

/**
 * Water on the body, for every viewer: the Water Whip wound around the forearm while it is out (both arms at full moon,
 * with one tentacle out of each hand).
 * Works for any humanoid model.
 */
public class WaterLayers<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	public WaterLayers(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub == null) return;
		int whip = pub.visual("water.water_whip");
		if (whip == 0) return;
		for (HumanoidArm arm : HumanoidArm.values()) {
			if (arm == HumanoidArm.LEFT && whip < 2) continue;
			pose.pushPose();
			getParentModel().translateToHand(state, arm, pose);
			pose.translate((arm == HumanoidArm.LEFT ? 1f : -1f) / 16f, 5f / 16f, 0f);
			sleeve(pose, collector, state.ageInTicks, light);
			if (whip == 3) tentacles(pose, collector, state.ageInTicks, light, arm == HumanoidArm.RIGHT, 9);
			pose.popPose();
		}
	}

	/**
	 * Full moon (decisions 115, 129): one water tentacle growing out of each hand, curling and swaying like an
	 * octopus's, {@code links} pieces long (round 21: the owner asked for one on each arm, not two). Drawn in the arm's own
	 * frame, so it follows every move of the combo.
	 */
	private static void tentacles(PoseStack pose, SubmitNodeCollector collector, float age, int light, boolean right, int links) {
		EntityRenderState st = new EntityRenderState();
		st.ageInTicks = age;
		pose.pushPose();
		// out of the hand, down the arm, leaning a little outwards
		WindModels.rotate(pose, Axis.XP.rotationDegrees(-90f));
		WindModels.rotate(pose, Axis.YP.rotationDegrees((right ? -1 : 1) * 14f));
		for (int i = 0; i < links; i++) {
			float thick = 0.28f - 0.018f * i;
			float len = 0.38f;
			pose.pushPose();
			pose.scale(thick / 0.2f, thick / 0.2f, len / 0.5f);
			WaterModels.water(collector, WaterModels.segment(), st, pose, light, 0xE0FFFFFF);
			pose.popPose();
			pose.translate(0f, 0f, len * 0.92f);
			float wave = (float) Math.sin(age * 0.18f + i * 0.7f + (right ? 0f : 2.1f));
			WindModels.rotate(pose, Axis.XP.rotationDegrees(7f + wave * 9f));
			WindModels.rotate(pose, Axis.YP.rotationDegrees(wave * 7f * (right ? 1 : -1)));
		}
		pose.popPose();
	}

	/** First person (full moon): a shorter tentacle on the visible arm. */
	public static void firstPersonTentacles(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, float age, int light) {
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 10f / 16f, 0f);
		tentacles(pose, collector, age, light, right, 5);
		pose.popPose();
	}

	/** First person: the water on the visible arm. */
	public static void firstPersonSleeve(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, float age, int light) {
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 5f / 16f, 0f);
		sleeve(pose, collector, age, light);
		pose.popPose();
	}

	private static void sleeve(PoseStack pose, SubmitNodeCollector collector, float age, int light) {
		WindModels.rotate(pose, Axis.YP.rotationDegrees((age * 12f) % 360f));
		EntityRenderState st = new EntityRenderState();
		st.ageInTicks = age;
		WaterModels.water(collector, WaterModels.sleeve(), st, pose, light, 0xE0FFFFFF);
	}
}
