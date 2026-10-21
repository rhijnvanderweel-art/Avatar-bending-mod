package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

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
 * Fire Daggers: a blade of fire in each fist, drawn for every viewer from the bender's public visual flag (and on the
 * player's own arm in first person). Works for any humanoid model, so NPC firebenders get the same daggers.
 *
 * <p>In third person the blade comes out of the end of the fist and runs on along the arm, leaning a little towards
 * the thumb, so it points wherever the arm points: forward in the guard and the thrust, and sweeping with the arm in
 * the slashes (the Fire Daggers animations are posed for this, see tools/gen_combat_anims.py). Its broad side faces
 * sideways, so it shows from the side. Across the fist instead (vanilla's sword grip), the raised guard and every
 * strike at shoulder height pointed the blades straight up in front of the face.
 */
public class DaggerLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** The bender's public state, stored on the render state when it is extracted (see LivingEntityRendererMixin). */
	public static final RenderStateDataKey<PublicBenderState> PUBLIC = RenderStateDataKey.create(() -> "avatarbending:public_state");
	/** Third person: degrees the blade is turned from across the fist (thumb side) towards the arm's own line (90). */
	private static final float BLADE_TILT = 80f;
	/** Third person: blade length against the model's (the blade continues the arm, so it is a little shorter). */
	private static final float BLADE_LENGTH = 0.8f;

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
			// the blade model points along -Z: turn it down the arm's line (out of the end of the fist), then about its
			// own length so the broad side faces the arm's sides (keep in sync with tools/pose_preview.py)
			pose.rotateDegrees(Axis.XP, BLADE_TILT);
			pose.rotateDegrees(Axis.ZP, 90f);
			pose.scale(1f, 1f, BLADE_LENGTH);
			drawDagger(pose, collector, state.ageInTicks + (arm == HumanoidArm.LEFT ? 13 : 0), pub.blueFire());
			pose.popPose();
		}
	}

	/**
	 * First person: the dagger on the visible arm, using the arm's final pose. The first-person arm is placed by
	 * CombatArms, not by the full-body animations, so the blade keeps its original place there: across the fist, out of
	 * the thumb side.
	 */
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
