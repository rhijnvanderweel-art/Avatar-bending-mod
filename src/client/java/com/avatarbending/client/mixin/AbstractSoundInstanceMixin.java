package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.sound.BendingVolume;

/** Applies the mod's volume slider to every avatarbending sound, whoever played it (server cues, UI, loops). */
@Mixin(AbstractSoundInstance.class)
public abstract class AbstractSoundInstanceMixin {
	@Shadow
	@Final
	protected Identifier identifier;

	@Inject(method = "getVolume", at = @At("RETURN"), cancellable = true)
	private void avatarbending$applyModVolume(CallbackInfoReturnable<Float> cir) {
		if (identifier != null && AvatarBending.MOD_ID.equals(identifier.getNamespace())) {
			cir.setReturnValue(cir.getReturnValueF() * BendingVolume.get());
		}
	}
}
