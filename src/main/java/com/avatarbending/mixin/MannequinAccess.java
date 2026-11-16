package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.decoration.Mannequin;
import net.minecraft.world.item.component.ResolvableProfile;

/** Lets Puppet Master's possession dress a mannequin as the bloodbender's own body (decision 107). */
@Mixin(Mannequin.class)
public interface MannequinAccess {
	@Invoker("setProfile")
	void avatarbending$setProfile(ResolvableProfile profile);

	@Invoker("setImmovable")
	void avatarbending$setImmovable(boolean immovable);

	@Invoker("setHideDescription")
	void avatarbending$setHideDescription(boolean hide);
}
