package com.avatarbending.client.mixin.koizilla;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.FluidRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

import com.avatarbending.client.water.WhirlpoolHoles;

/**
 * Leaves the sea undrawn inside an open whirlpool (decision 129): its funnel ({@code WhirlpoolRenderer}) is drawn in
 * its place, a real hole turning down into the water instead of a disc lying on it.
 */
@Mixin(FluidRenderer.class)
public class FluidRendererMixin {
	@Inject(method = "tesselate", at = @At("HEAD"), cancellable = true)
	private void avatarbending$whirlpoolHole(BlockAndTintGetter level, BlockPos pos, FluidRenderer.Output output, BlockState state, FluidState fluid,
			CallbackInfo ci) {
		if (WhirlpoolHoles.hides(pos)) ci.cancel();
	}
}
