package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerPlayer;

import com.avatarbending.bender.Progression;

/**
 * Decision 135: every point of vanilla experience a player picks up (orbs from mobs, ores, smelting, trading, breeding
 * and fishing, and the /xp command) also gives a bender bending exp, {@code exp.vanillaExpFactor} for each point (orbs
 * that mended a tool first only count what was left over, as vanilla does).
 */
@Mixin(ServerPlayer.class)
public abstract class ServerPlayerMixin {
	@Inject(method = "giveExperiencePoints", at = @At("HEAD"))
	private void avatarbending$bendingExp(int amount, CallbackInfo ci) {
		Progression.vanillaExp((ServerPlayer) (Object) this, amount);
	}

}
