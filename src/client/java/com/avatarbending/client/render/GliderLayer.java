package com.avatarbending.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

/**
 * The open wind-staff glider on a gliding bender's model (decision 122): attached to the body, so it follows every turn,
 * pitch and bank of the vanilla glide pose exactly instead of being placed from the view in world space (which let the
 * body drift out from under it in turns). The staff runs along the body over its back, where the fists of
 * {@code air/staff_glide} meet; the wings spread over it.
 */
public class GliderLayer<S extends HumanoidRenderState, M extends HumanoidModel<S>> extends RenderLayer<S, M> {
	/**
	 * The grips in model space (pixels): the fists of the glide pose meet 0.26 px below the shoulders' line and 9.4 px
	 * out of the back; the staff (0.045 below the grips in glider space) passes through them a little short of their
	 * ends.
	 */
	private static final float GRIP_Y = 0.26f, GRIP_Z = 9.0f;

	public GliderLayer(RenderLayerParent<S, M> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
		GliderVisuals.Sample s = state.getData(GliderVisuals.SAMPLE);
		if (s == null || state.isInvisible) return;
		pose.pushPose();
		getParentModel().root().translateAndRotate(pose);
		pose.translate(0f, GRIP_Y / 16f, GRIP_Z / 16f);
		// glider space to model space: its up (y) out of the back (+z), its forward (z) towards the head (-y)
		pose.rotateDegrees(Axis.XP, 90f);
		GliderVisuals.draw(pose, collector, s, light);
		pose.popPose();
	}
}
