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

/**
 * Samples the entity's bending animation once per frame and stores it (and the public bender state) on the render state;
 * hides name tags inside dust clouds.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class LivingEntityRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
			at = @At("TAIL"))
	private void avatarbending$samplePose(LivingEntity entity, LivingEntityRenderState state, float partialTick, CallbackInfo ci) {
		if (state instanceof HumanoidRenderState) {
			state.setData(PoseLayer.POSE, PoseLayer.sample(entity, partialTick));
			state.setData(DaggerLayer.PUBLIC, Benders.publicState(entity));
		}
		// Dust Veil: no name tag inside a dust cloud (LivingEntityRenderer decides name tags itself, so this is the place)
		if (DustClouds.hidesName(entity)) {
			state.nameTag = null;
			state.scoreText = null;
		}
	}
}
