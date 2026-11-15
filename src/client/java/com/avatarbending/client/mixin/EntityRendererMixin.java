package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;

import com.avatarbending.ability.blood.PossessionData;
import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.registry.ModAttachments;

/** Dust Veil: name tags of everyone inside a dust cloud are hidden. Puppet Master: a bloodbender inside a mob is hidden. */
@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
	/** Puppet Master possession: a bloodbender inside a mob is not drawn; the mob is their body (decision 107). */
	@Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
	private void avatarbending$hideInBody(Entity entity, Frustum frustum, double x, double y, double z, float partialTicks,
			CallbackInfoReturnable<Boolean> cir) {
		PossessionData.Disguise d = entity.getAttached(ModAttachments.DISGUISE);
		if (d != null && d.bodyId() != 0) cir.setReturnValue(false);
		// a Koizilla's water form (decision 128): the player is the water, drawn by KoiWaterRenderer, never themselves
		if (com.avatarbending.ability.koizilla.Koizilla.inWater(entity)) cir.setReturnValue(false);
		// and in first person the bloodbender does not see the inside of the creature's head they look out of
		var mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player != null && mc.options.getCameraType().isFirstPerson()) {
			PossessionData.Disguise own = mc.player.getAttached(ModAttachments.DISGUISE);
			if (own != null && own.bodyId() == entity.getId()) cir.setReturnValue(false);
		}
	}

	@Inject(method = "shouldShowName", at = @At("HEAD"), cancellable = true)
	private void avatarbending$hideInDust(Entity entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if (DustClouds.hidesName(entity)) cir.setReturnValue(false);
		else if (com.avatarbending.client.earth.SeismicClient.felt(entity)) cir.setReturnValue(true);
	}

	/** Seismic sense: those felt through the ground are outlined in green (decision 115). */
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/client/renderer/entity/state/EntityRenderState;F)V",
			at = @At("TAIL"))
	private void avatarbending$seismicOutline(Entity entity, EntityRenderState state, float partialTick, CallbackInfo ci) {
		if (com.avatarbending.client.earth.SeismicClient.felt(entity)) state.outlineColor = 0x3CFF64;
	}
}
