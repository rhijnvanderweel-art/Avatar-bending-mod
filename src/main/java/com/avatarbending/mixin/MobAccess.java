package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Mob;

/** Lets Deep Freeze and Puppet Master switch a mob's AI movement off at once instead of within five ticks. */
@Mixin(Mob.class)
public interface MobAccess {
	@Invoker("updateControlFlags")
	void avatarbending$updateControlFlags();
}
