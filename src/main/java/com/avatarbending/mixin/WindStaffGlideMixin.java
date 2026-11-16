package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.item.WindStaffItem;

/**
 * The wind staff, worn in the chest-plate slot, glides like elytra (vanilla glider component), but only for air benders
 * and the avatar: if the staff is the only thing someone could glide with and they cannot use it, they cannot glide. Runs on both sides (the
 * client starts gliding, the server confirms it every tick).
 */
@Mixin({LivingEntity.class, Player.class})
public abstract class WindStaffGlideMixin {
	@Inject(method = "canGlide", at = @At("RETURN"), cancellable = true)
	private void avatarbending$staffGlide(CallbackInfoReturnable<Boolean> cir) {
		if (!cir.getReturnValueZ()) return;
		LivingEntity self = (LivingEntity) (Object) this;
		if (!WindStaffItem.worn(self) || WindStaffItem.canUse(self)) return;
		for (EquipmentSlot slot : EquipmentSlot.values()) {
			if (slot == EquipmentSlot.CHEST) continue;
			if (LivingEntity.canGlideUsing(self.getItemBySlot(slot), slot)) return; // elytra or the like
		}
		cir.setReturnValue(false);
	}
}
