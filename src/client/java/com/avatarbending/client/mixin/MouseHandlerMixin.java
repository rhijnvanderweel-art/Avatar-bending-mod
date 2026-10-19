package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import net.minecraft.client.MouseHandler;
import net.minecraft.world.entity.player.Inventory;

import com.avatarbending.client.input.FightingInput;

/** Mouse wheel cycles ability slots in fighting mode; Alt + wheel still changes the held item. */
@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin {
	@Redirect(method = "onScroll", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/player/Inventory;setSelectedSlot(I)V"))
	private void avatarbending$scrollSlots(Inventory inventory, int newSlot) {
		int current = inventory.getSelectedSlot();
		int direction = Math.floorMod(newSlot - current, 9) == 1 ? 1 : -1;
		if (!FightingInput.onScroll(direction)) inventory.setSelectedSlot(newSlot);
	}
}
