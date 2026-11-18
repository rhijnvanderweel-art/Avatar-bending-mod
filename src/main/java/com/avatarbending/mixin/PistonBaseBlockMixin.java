package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

import com.avatarbending.world.TempBlocks;

/**
 * Temporary bending blocks (Stone Wall) cannot be pushed by pistons: a pushed block would escape cleanup. Neither can the
 * element entrances' blocks (decision 131: nothing of an entrance moves or breaks).
 */
@Mixin(PistonBaseBlock.class)
public abstract class PistonBaseBlockMixin {
	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private static void avatarbending$keepTempBlocks(BlockState state, Level level, BlockPos pos, Direction direction, boolean allowDestroy,
			Direction pistonFacing, CallbackInfoReturnable<Boolean> cir) {
		if (!level.isClientSide() && (TempBlocks.isTemp(level, pos) || com.avatarbending.world.entrance.Entrances.protects(level, pos))) {
			cir.setReturnValue(false);
		}
	}
}
