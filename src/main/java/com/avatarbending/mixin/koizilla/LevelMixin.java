package com.avatarbending.mixin.koizilla;

import java.util.List;
import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;

import com.avatarbending.entity.KoiBody;

/**
 * Lets everything that searches a box for entities find the pieces of a Koizilla's body (decision 126). The game looks
 * entities up by the 16-block cube their position is in and only two blocks beyond the box it searches, which misses a
 * piece twenty blocks wide whose box reaches into the search; the game itself adds the ender dragon's parts by hand in
 * these same two methods, and this does the same for the Koizilla. With no Koizilla about it costs one check.
 */
@Mixin(Level.class)
public abstract class LevelMixin {
	@Inject(method = "getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",
			at = @At("RETURN"))
	private void avatarbending$koiParts(Entity except, AABB box, Predicate<? super Entity> predicate, CallbackInfoReturnable<List<Entity>> cir) {
		KoiBody.addParts((Level) (Object) this, except, box, predicate, cir.getReturnValue());
	}

	@Inject(method = "getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V",
			at = @At("RETURN"))
	private <T extends Entity> void avatarbending$koiPartsTyped(EntityTypeTest<Entity, T> test, AABB box, Predicate<? super T> predicate,
			List<? super T> output, int max, CallbackInfo ci) {
		KoiBody.addParts((Level) (Object) this, test, box, predicate, output, max);
	}
}
