package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Benders;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.client.render.DaggerLayer;
import com.avatarbending.client.render.FrozenPoses;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;

/**
 * Samples the entity's bending animation once per frame and stores it (and the public bender state) on the render state;
 * hides name tags inside dust clouds.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL"))
	private void avatarbending$samplePose(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		// Deep Freeze: a frozen creature keeps the exact pose (and bending animation frame) it froze in
		FrozenPoses.apply(entity, state);
		long frozenAt = FrozenPoses.frozenAt(entity);
		if (state instanceof HumanoidRenderState humanoid) {
			state.setData(PoseLayer.POSE, frozenAt >= 0 ? PoseLayer.sampleAt(entity, frozenAt, 0f) : PoseLayer.sample(entity, partialTick));
			state.setData(DaggerLayer.PUBLIC, Benders.publicState(entity));
			// riding a Water Spout or a Crashing Wave: standing on it, not sitting (applied at the model, see HumanoidModelMixin)
			boolean standing = entity.getVehicle() instanceof WaterSpout || entity.getVehicle() instanceof WaterWave;
			humanoid.setData(FrozenPoses.HUMANOID, FrozenPoses.humanoid(entity, standing));
		}
		// Dust Veil: no name tag inside a dust cloud (LivingEntityRenderer decides name tags itself, so this is the place)
		if (DustClouds.hidesName(entity)) {
			state.nameTag = null;
			state.scoreText = null;
		}
	}
}
