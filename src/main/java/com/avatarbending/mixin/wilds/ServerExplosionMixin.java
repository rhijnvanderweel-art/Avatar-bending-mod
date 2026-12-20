package com.avatarbending.mixin.wilds;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ServerExplosion;

import com.avatarbending.world.entrance.Entrances;

/**
 * The element entrances stand through any explosion (decision 131): the blocks an explosion would break are worked out
 * first, and the ones that belong to an entrance's temple or shaft are taken off that list before anything breaks.
 */
@Mixin(ServerExplosion.class)
public abstract class ServerExplosionMixin {
	@Shadow
	@Final
	private ServerLevel level;

	@Inject(method = "calculateExplodedPositions", at = @At("RETURN"), cancellable = true)
	private void avatarbending$spareEntrances(CallbackInfoReturnable<List<BlockPos>> cir) {
		List<BlockPos> hit = cir.getReturnValue();
		if (hit == null || hit.isEmpty()) return;
		List<BlockPos> kept = new ArrayList<>(hit.size());
		for (BlockPos p : hit) {
			if (!Entrances.protects(level, p)) kept.add(p);
		}
		if (kept.size() != hit.size()) cir.setReturnValue(kept);
	}
}
