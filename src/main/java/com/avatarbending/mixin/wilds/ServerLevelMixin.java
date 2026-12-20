package com.avatarbending.mixin.wilds;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

import com.avatarbending.spirit.SpiritWilds;

/**
 * The spirit wilds' build limits (decision 128): above {@code spiritWilds.buildMax} (the sky) and below
 * {@code buildMin} (the floor) nobody may break, place or use a block, as nobody may outside a world's border. The game
 * asks this before every break and every placement.
 */
@Mixin(ServerLevel.class)
public abstract class ServerLevelMixin {
	@Inject(method = "mayInteract", at = @At("HEAD"), cancellable = true)
	private void avatarbending$spiritWildsLimits(Entity entity, BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
		if (!SpiritWilds.mayBuild((ServerLevel) (Object) this, pos)) cir.setReturnValue(false);
	}
}
