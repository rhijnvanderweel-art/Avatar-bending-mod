package com.avatarbending.ability.lightning;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ChargedAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;

/**
 * Lightning 1 (sub-element hotbar, charge): energy gathers around the fingers while the button is held (crackling arcs
 * for everyone), released, a bolt leaves the fingertips. Damage scales with the charge; releasing before
 * {@code minChargeTicks} only fizzles (short cooldown). Nothing can block it, only Redirect.
 */
final class LightningStrike extends ChargedAbility {
	private boolean fizzled;

	LightningStrike(Bender bender) {
		super(bender, Abilities.LIGHTNING_STRIKE);
	}

	@Override
	protected void onStart() {
		super.onStart();
		setVisual(1);
	}

	@Override
	protected String chargeAnim() {
		return "lightning/lightning_strike_charge";
	}

	@Override
	protected String releaseAnim() {
		return "lightning/lightning_strike_release";
	}

	@Override
	protected String chargeChannel() {
		return "upper";
	}

	@Override
	protected void onRelease() {
		fizzled = heldTicks < cfg().i("minChargeTicks");
		super.onRelease();
	}

	@Override
	protected void unleash() {
		setVisual(0);
		ConfigTree.Section c = cfg();
		Vec3 from = handPos(0.9);
		if (fizzled) {
			Fx.send(level(), "lightning.fizzle", from, look(), 1f, com.avatarbending.ability.fire.FireCombat.lightningColor(bender));
			cue("lightning.fizzle");
			return;
		}
		float damage = c.f("minDamage") + (c.f("maxDamage") - c.f("minDamage")) * power;
		hitSomething = LightningBolts.strike(bender, def, c, from, look(), c.d("range"), damage, harmless());
	}

	@Override
	protected void onEvent(String event) {
		if (!released || !event.equals("release")) return;
		unleash();
		if (fizzled) {
			if (!harmless() && !com.avatarbending.bender.TestModes.noCooldowns(bender)) bender.runtime().startCooldown(def.id(), bender.now(), 20);
		} else {
			fired(hitSomething);
			startCooldown();
		}
		finish(EndReason.FINISHED);
	}
}
