package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.look.game.OwnArms;

/**
 * Fire Daggers: a blade of fire from each fist, drawn for every viewer from the bender's public visual flag (and on
 * the player's own arms in first person). Works for any humanoid model, so NPC firebenders get the same daggers.
 *
 * <p>Decision 125: the blades are {@link DaggerVisuals}' animated flame mesh, and where each one points comes from the
 * playing animation's blade track: trailing back along the outside of the forearm in the guard (the owner's reference
 * picture), whipping round to point at the target for a stab. The layer only moves to each arm and draws.
 */
public class DaggerLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** The bender's public state, stored on the render state when it is extracted (see LivingEntityRendererMixin). */
	public static final RenderStateDataKey<PublicBenderState> PUBLIC = RenderStateDataKey.create(() -> "avatarbending:public_state");

	public DaggerLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		DaggerVisuals.Sample s = state.getData(DaggerVisuals.SAMPLE);
		if (s == null || state.isInvisible) return;
		for (HumanoidArm arm : HumanoidArm.values()) {
			pose.pushPose();
			getParentModel().translateToHand(state, arm, pose);
			DaggerVisuals.draw(pose, collector, s, arm == HumanoidArm.RIGHT);
			pose.popPose();
		}
	}

	/** First person: the blade on a visible arm. */
	public static void firstPerson(PoseStack pose, SubmitNodeCollector collector, ModelPart arm, boolean right, DaggerVisuals.Sample s) {
		if (OwnArms.drawing()) {
			DaggerVisuals.own(pose, collector, s, right, OwnArms.arm());
			return;
		}
		pose.pushPose();
		arm.translateAndRotate(pose);
		DaggerVisuals.draw(pose, collector, s, right);
		pose.popPose();
	}
}
