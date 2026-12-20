package com.avatarbending.mixin.wilds;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

import com.avatarbending.spirit.wilds.WildsBlocks;

/**
 * The spirit wilds' rivers and pools are water at every depth (decision 129). Vanilla's noise generator fills every
 * fluid below {@code min(-54, sea level)} with lava; the wilds lie hundreds of blocks under that (sea level -340), so
 * their rivers and the Lantern Marsh's pools came out of the generator as lava (the CI's screenshots). The wilds'
 * settings are known by their default block, wild stone.
 */
@Mixin(NoiseBasedChunkGenerator.class)
public abstract class NoiseBasedChunkGeneratorMixin {
	@Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
	private static void avatarbending$waterInTheWilds(NoiseGeneratorSettings settings, CallbackInfoReturnable<Aquifer.FluidPicker> cir) {
		if (!settings.defaultBlock().is(WildsBlocks.WILD_STONE)) return;
		Aquifer.FluidStatus sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
		cir.setReturnValue((x, y, z) -> sea);
	}
}
