package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;

import com.avatarbending.ability.Restraints;

/**
 * A frozen or bloodbent mob's own goals may not move, jump or look (attack goals included, they need those too): the
 * freeze holds it still, Puppet Master steers it through its move and jump controls instead.
 */
@Mixin(Mob.class)
public abstract class MobMixin {
	@Shadow
	@Final
	protected GoalSelector goalSelector;

	@Inject(method = "updateControlFlags", at = @At("TAIL"))
	private void avatarbending$restrained(CallbackInfo ci) {
		Restraints.Kind kind = Restraints.kind((LivingEntity) (Object) this);
		if (kind != Restraints.Kind.FROZEN && kind != Restraints.Kind.PUPPETED) return;
		goalSelector.setControlFlag(Goal.Flag.MOVE, false);
		goalSelector.setControlFlag(Goal.Flag.JUMP, false);
		goalSelector.setControlFlag(Goal.Flag.LOOK, false);
	}
}
