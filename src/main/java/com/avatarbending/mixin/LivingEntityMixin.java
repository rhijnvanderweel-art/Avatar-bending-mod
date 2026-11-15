package com.avatarbending.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.ability.blood.Possession;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.DamageReducers;

/**
 * Stone Armor, Stone Fists blocking and the full-moon ice reduce or change every hit, vanilla or bending (see
 * {@link DamageReducers}). Hooked into {@code actuallyHurt}, which only runs for hits that land (after invulnerability
 * frames, fire resistance, shields and Fabric's damage events), so armour wear and block effects match real hits.
 * Also keeps a mob possessed through Puppet Master from being pushed or picked.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityMixin {
	@ModifyVariable(method = "actuallyHurt", at = @At("HEAD"), argsOnly = true)
	private float avatarbending$reduceDamage(float amount, ServerLevel level, DamageSource source) {
		return DamageReducers.apply((LivingEntity) (Object) this, source, amount);
	}

	/**
	 * A mob possessed through Puppet Master is only the look of the bloodbender inside it (decision 107): on both sides
	 * it neither pushes nor can be picked or shot, so clicks and arrows land on the bloodbender.
	 */
	/** Decision 128: whatever a player finishes eating or drinking calms the Fog of Lost Souls' insanity. */
	@Inject(method = "completeUsingItem", at = @At("HEAD"))
	private void avatarbending$ateOrDrank(CallbackInfo ci) {
		LivingEntity self = (LivingEntity) (Object) this;
		if (!(self instanceof net.minecraft.server.level.ServerPlayer p)) return;
		net.minecraft.world.item.ItemStack used = self.getUseItem();
		if (used.isEmpty() || !used.has(net.minecraft.core.component.DataComponents.CONSUMABLE)) return;
		com.avatarbending.spirit.Insanity.consumed(p, used.copy());
	}

	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private void avatarbending$possessedNotPushable(CallbackInfoReturnable<Boolean> cir) {
		if (Benders.publicState((LivingEntity) (Object) this).visual(Possession.BODY_VISUAL) != 0) cir.setReturnValue(false);
	}

	@Inject(method = "isPickable", at = @At("HEAD"), cancellable = true)
	private void avatarbending$possessedNotPickable(CallbackInfoReturnable<Boolean> cir) {
		if (Benders.publicState((LivingEntity) (Object) this).visual(Possession.BODY_VISUAL) != 0) cir.setReturnValue(false);
	}
}
