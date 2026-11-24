package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.air.ScooterRide;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.FrozenPoses;

/**
 * Applies bending animations on top of vanilla's pose for every humanoid model (players, NPC benders, their armor
 * layers). Runs after vanilla set up walking/sneaking/swimming, so unowned bones keep their normal motion.
 */
@Mixin(HumanoidModel.class)
public abstract class HumanoidModelMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("HEAD"))
	private void avatarbending$frozenAndRiders(HumanoidRenderState state, CallbackInfo ci) {
		FrozenPoses.applyToModel(state);
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void avatarbending$applyPose(HumanoidRenderState state, CallbackInfo ci) {
		PoseLayer.Pose pose = state.getData(PoseLayer.POSE);
		if (pose != null) PoseLayer.apply((HumanoidModel<?>) (Object) this, pose);
		// Fire Jet: the whole body lies along the flight (decision 134)
		com.avatarbending.client.fire.FireJetPose.apply((HumanoidModel<?>) (Object) this, state);
		// Air Scooter: the rider stands on top of the ball (and bounces with it); the model is reset every frame
		PublicBenderState pub = state.getData(DaggerLayer.PUBLIC);
		if (pub != null && pub.visual(ScooterRide.VISUAL) != 0) {
			((HumanoidModel<?>) (Object) this).root().y -= ScooterRide.liftPixels(state.ageInTicks);
		}
		// gliding on the wind staff: both arms reach up and hold the glider's staff (decision 115)
		if (pub != null && state.isFallFlying && pub.visual(com.avatarbending.item.WindStaffItem.GLIDE_VISUAL) != 0) {
			HumanoidModel<?> model = (HumanoidModel<?>) (Object) this;
			model.rightArm.xRot = (float) -Math.PI;
			model.leftArm.xRot = (float) -Math.PI;
			model.rightArm.yRot = 0f;
			model.leftArm.yRot = 0f;
			model.rightArm.zRot = 0.32f;
			model.leftArm.zRot = -0.32f;
		}
	}
}
