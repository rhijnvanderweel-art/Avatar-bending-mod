package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.ability.blood.Possession;

/** A creature possessed by Puppet Master picks nothing up (decision 115), so nothing has to drop when it is let go. */
@Mixin(ItemEntity.class)
public abstract class ItemEntityMixin {
	@Inject(method = "playerTouch", at = @At("HEAD"), cancellable = true)
	private void avatarbending$noPickupInBody(Player player, CallbackInfo ci) {
		if (Possession.isPossessingMob(player)) ci.cancel();
	}
}
