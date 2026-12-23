package com.avatarbending.client.render;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;

/**
 * Fire Bow in the hands (decision 121), for every humanoid (players and NPC firebenders): the bow of fire stands
 * upright across the left fist with its back along the arm, so it points wherever the bow arm points (the Fire Bow
 * animations aim the arms where the bender looks). The string runs to the right fist while drawing; while reloading a
 * new arrow grows in the right palm. First person is drawn by OwnArms.
 */
public class FireBowLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/** Degrees the bow leans over towards the right, like an archer's cant. */
	private static final float CANT = -10f;
	/** Where the arrow lies over the grip, in bow space. */
	private static final Vector3f REST = new Vector3f(0.035f, 0.03f, 0.05f);

	public FireBowLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		FireBowVisuals.Sample s = state.getData(FireBowVisuals.SAMPLE);
		if (s == null || state.isInvisible) return;
		M model = getParentModel();
		// the bow's frame (from the model root) and the drawing fist in it
		PoseStack bowFrame = new PoseStack();
		toBow(model, state, bowFrame);
		PoseStack handFrame = new PoseStack();
		model.translateToHand(state, HumanoidArm.RIGHT, handFrame);
		handFrame.translate(-1f / 16f, 10f / 16f, 0f);
		Vector3f fist = handFrame.last().pose().transformPosition(new Vector3f());
		Vector3f drawHand = new Matrix4f(bowFrame.last().pose()).invert().transformPosition(fist);

		pose.pushPose();
		toBow(model, state, pose);
		FireBowVisuals.drawBow(pose, collector, s, drawHand, REST);
		pose.popPose();

		float forming = FireBowVisuals.arrowInHand(s);
		if (forming > 0f) {
			// the new arrow lies along the right hand, point forward, growing out of the palm
			pose.pushPose();
			model.translateToHand(state, HumanoidArm.RIGHT, pose);
			pose.translate(-1f / 16f, 11f / 16f, 0f);
			pose.mulPose(new Matrix4f().rotation(new Quaternionf().rotationTo(0f, 0f, 1f, 0f, 1f, 0f)));
			FireBowVisuals.arrow(pose, collector, s, forming);
			pose.popPose();
		}
	}

	/** From the model root to bow space: the left fist, then the bow upright across it, its back along the arm. */
	private static <S extends HumanoidRenderState> void toBow(HumanoidModel<S> model, S state, PoseStack pose) {
		model.translateToHand(state, HumanoidArm.LEFT, pose);
		pose.translate(1f / 16f, 10f / 16f, 0f);
		// the hand's -z (up, with the arm held out) becomes the bow's y, the arm's own line (+y) the bow's z
		pose.rotateDegrees(Axis.XP, -90f);
		pose.rotateDegrees(Axis.ZP, CANT);
	}
}
