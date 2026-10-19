package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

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
 * Fire Daggers: a blade of fire in each fist, pointing forward when the arm hangs and upwards when it strikes, drawn
 * for every viewer from the bender's public visual flag (and on the player's own arm in first person). Works for any
 * humanoid model, so NPC firebenders get the same daggers.
 */
public class DaggerLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** The bender's public state, stored on the render state when it is extracted (see LivingEntityRendererMixin). */
	public static final RenderStateDataKey<PublicBenderState> PUBLIC = RenderStateDataKey.create(() -> "avatarbending:public_state");

	public DaggerLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		PublicBenderState pub = state.getData(PUBLIC);
		if (pub == null || pub.visual("fire.fire_daggers") == 0) return;
		for (HumanoidArm arm : HumanoidArm.values()) {
			pose.pushPose();
			getParentModel().translateToHand(state, arm, pose);
			pose.translate((arm == HumanoidArm.LEFT ? 1f : -1f) / 16f, 10f / 16f, 0f);
			drawDagger(pose, collector, state.ageInTicks + (arm == HumanoidArm.LEFT ? 13 : 0), pub.blueFire());
			pose.popPose();
		}
	}

	/** First person: the dagger on the visible arm, using the arm's final pose. */
	public static void firstPerson(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, float age, boolean blue) {
		pose.pushPose();
		arm.translateAndRotate(pose);
		pose.translate((right ? -1f : 1f) / 16f, 10f / 16f, 0f);
		drawDagger(pose, collector, age, blue);
		pose.popPose();
	}

	private static void drawDagger(PoseStack pose, SubmitNodeCollector collector, float age, boolean blue) {
		EntityRenderState st = new EntityRenderState();
		st.ageInTicks = age;
		FireModels.fire(collector, FireModels.dagger(), st, pose, blue, 0xF5FFFFFF);
		pose.scale(1.7f, 1.7f, 1.12f);
		FireModels.glow(collector, FireModels.dagger(), st, pose, blue ? FireModels.FIRE_BLUE : FireModels.FIRE,
				FireModels.glowColor(blue), 0.65f);
	}
}
