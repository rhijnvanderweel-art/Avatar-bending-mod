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
 * Water on the body, for every viewer: the Water Whip wound around the forearm while it is out (both arms at full moon).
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
			pose.popPose();
		}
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
