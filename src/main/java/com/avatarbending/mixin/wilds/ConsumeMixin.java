package com.avatarbending.mixin.wilds;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import com.avatarbending.spirit.Insanity;

/** Decision 128: whatever a player finishes eating or drinking calms the Fog of Lost Souls' insanity. */
@Mixin(LivingEntity.class)
public abstract class ConsumeMixin {
	@Inject(method = "completeUsingItem", at = @At("HEAD"))
	private void avatarbending$ateOrDrank(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof ServerPlayer p)) return;
		ItemStack used = self.getUseItem();
		if (used.isEmpty() || !used.has(DataComponents.CONSUMABLE)) return;
		Insanity.consumed(p, used.copy());
	}
}
