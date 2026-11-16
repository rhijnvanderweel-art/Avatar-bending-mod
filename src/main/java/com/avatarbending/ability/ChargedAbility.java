package com.avatarbending.ability;

import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;

/**
 * Shared flow of the charge abilities (Gale Slash, Stomp Burst, Lightning Strike): a held charge pose, release on button up (or automatically after
 * {@code input.maxChargeHoldTicks}), stamina paid on release scaled by the charge (at least
 * {@code stamina.chargeMinFraction} of the cost), then the release animation whose "release" frame does the work.
 */
public abstract class ChargedAbility extends ActiveAbility {
	protected float power;
	/** Set by {@link #unleash()} when the attack hit a living target (exp hit bonus). */
	protected boolean hitSomething;
	protected boolean released;

	protected ChargedAbility(Bender bender, AbilityDef def) {
		super(bender, def);
	}

	protected abstract String chargeAnim();

	protected abstract String releaseAnim();

	/** Pose layer channel of the charge animation ("upper" or "lower"), stopped if the charge is cut short. */
	protected abstract String chargeChannel();

	/** The release frame: do the attack with {@link #power} (0..1). */
	protected abstract void unleash();

	@Override
	protected void onStart() {
		playAnim(chargeAnim());
	}

	@Override
	protected void onTick() {
		if (!released && age > BendingConfig.get().i("input.maxChargeHoldTicks")) onRelease();
	}

	@Override
	protected void onRelease() {
		if (released || ended()) return;
		holding = false;
		float minFraction = BendingConfig.get().f("stamina.chargeMinFraction");
		power = Math.max(minFraction, charge());
		float cost = cfg().f("staminaCost") * power;
		if (!harmless() && !spend(cost)) {
			// not enough left for the full charge: release at the minimum; if a toggle's upkeep or other attacks drained
			// even that during the charge, the charge fizzles (nothing is free)
			power = minFraction;
			if (!spend(cfg().f("staminaCost") * power)) {
				finish(EndReason.NO_STAMINA);
				return;
			}
		}
		released = true;
		playAnim(releaseAnim());
	}

	@Override
	protected void onEvent(String event) {
		if (!released || !event.equals("release")) return;
		unleash();
		fired(hitSomething);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		if (!released) stopAnim(chargeChannel());
	}
}
