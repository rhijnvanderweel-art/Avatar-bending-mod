package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import com.avatarbending.bender.KeyBindings;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.fx.DustClouds;
import com.avatarbending.client.input.FightingInput;
import com.avatarbending.client.input.Keys;
import com.avatarbending.client.water.LocalRestraint;

/** In fighting mode, clicks bend instead of using items or attacking (see FightingInput for the exceptions). */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
	@Inject(method = "handleKeybinds", at = @At("HEAD"))
	private void avatarbending$drainHotbarKeys(CallbackInfo ci) {
		Minecraft mc = (Minecraft) (Object) this;
		// spectators have no fighting HUD: their number keys stay the spectator menu's
		if (!ClientState.fighting || mc.gui.screen() != null || mc.player == null || mc.player.isSpectator()) return;
		// the keys that select ability slots while fighting must not also switch the held item; hotbar keys the slots
		// do not use (after rebinding them) keep switching items
		java.util.Set<String> slotKeys = new java.util.HashSet<>();
		for (String binding : KeyBindings.SLOT_BINDINGS) slotKeys.add(Keys.keyName(binding));
		for (String binding : KeyBindings.SUB_BINDINGS) slotKeys.add(Keys.keyName(binding));
		for (var key : mc.options.keyHotbarSlots) {
			if (!slotKeys.contains(key.saveString())) continue;
			while (key.consumeClick()) {
			}
		}
	}

	@Inject(method = "startUseItem", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockUse(CallbackInfo ci) {
		// gliding on the wind staff, right click boosts the glider instead (decision 121)
		if (FightingInput.blocksUse((Minecraft) (Object) this) || LocalRestraint.restrained()
				|| com.avatarbending.client.air.GliderFlight.blocksUse((Minecraft) (Object) this)) ci.cancel();
	}

	@Inject(method = "startAttack", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockAttack(CallbackInfoReturnable<Boolean> cir) {
		if (FightingInput.blocksAttack((Minecraft) (Object) this) || LocalRestraint.restrained()) cir.setReturnValue(false);
	}

	/** Dust Veil: the cloud's owner sees everyone inside it outlined, like the glowing effect, only for them. */
	@Inject(method = "shouldEntityAppearGlowing", at = @At("HEAD"), cancellable = true)
	private void avatarbending$dustSight(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		// and earth's seismic sense outlines whoever it feels through the ground (decision 115)
		if (DustClouds.outlined(entity) || com.avatarbending.client.earth.SeismicClient.felt(entity)) cir.setReturnValue(true);
	}

	@Inject(method = "continueAttack", at = @At("HEAD"), cancellable = true)
	private void avatarbending$blockContinueAttack(boolean down, CallbackInfo ci) {
		if (FightingInput.blocksAttack((Minecraft) (Object) this) || LocalRestraint.restrained()) ci.cancel();
	}
}
