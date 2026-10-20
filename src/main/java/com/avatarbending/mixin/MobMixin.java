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
 * A frozen or bloodbent mob does not think for itself: its whole AI step (sensing, targeting, goals, the brain of
 * piglins, wardens, breezes and the like, navigation and its move/look/jump controls) is skipped. The freeze holds it
 * still; Puppet Master runs its move and jump controls itself. Its goals also may not move, jump or look, so no goal
 * keeps running from before the hold.
 */
@Mixin(Mob.class)
public abstract class MobMixin {
	@Shadow
	@Final
	protected GoalSelector goalSelector;

	@Inject(method = "serverAiStep", at = @At("HEAD"), cancellable = true)
	private void avatarbending$held(CallbackInfo ci) {
		Restraints.Kind kind = Restraints.kind((LivingEntity) (Object) this);
		if (kind == Restraints.Kind.FROZEN || kind == Restraints.Kind.PUPPETED) ci.cancel();
	}

	@Inject(method = "updateControlFlags", at = @At("TAIL"))
	private void avatarbending$restrained(CallbackInfo ci) {
		Restraints.Kind kind = Restraints.kind((LivingEntity) (Object) this);
		if (kind != Restraints.Kind.FROZEN && kind != Restraints.Kind.PUPPETED) return;
		goalSelector.setControlFlag(Goal.Flag.MOVE, false);
		goalSelector.setControlFlag(Goal.Flag.JUMP, false);
		goalSelector.setControlFlag(Goal.Flag.LOOK, false);
	}
}
