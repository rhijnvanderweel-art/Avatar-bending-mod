package com.avatarbending.ability.lightning;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.Restraints;
import com.avatarbending.ability.fire.FireCombat;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.net.Fx;

/**
 * Lightning 2 (sub-element hotbar, tap): the bender opens a short window ({@code windowTicks}) in which a lightning bolt
 * that would hit them is caught and sent on where they look. No cooldown, but if no lightning comes the energy turns
 * on the bender: stunned for {@code stunTicks} (cannot bend, can barely move).
 */
final class Redirect extends ActiveAbility {
	private boolean caught;
	private boolean stunned;

	Redirect(Bender bender) {
		super(bender, Abilities.REDIRECT);
	}

	@Override
	protected void onStart() {
		playAnim("lightning/redirect");
		setVisual(1);
		Redirects.open(entity(), this);
	}

	/** A bolt was caught: the window closes successfully. */
	void caught() {
		caught = true;
		fired(true);
		finish(EndReason.FINISHED);
	}

	double range() {
		return cfg().d("range");
	}

	@Override
	protected void onTick() {
		if (age <= cfg().i("windowTicks")) return;
		stun();
		finish(EndReason.FINISHED);
	}

	/** No bolt came: the bender is left open (also when they try to dodge that by leaving fighting mode). */
	private void stun() {
		stunned = true;
		if (!harmless()) {
			int ticks = cfg().i("stunTicks");
			Restraints.restrain(entity(), Restraints.Kind.STUNNED, ticks);
			entity().addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks, 4, false, true));
		}
		Fx.send(level(), "lightning.stunned", entity().position().add(0, entity().getBbHeight() * 0.6, 0), Vec3.ZERO, 1f,
				FireCombat.lightningColor(bender));
		cue("lightning.stunned");
		AnimationSync.play(entity(), "lightning/stunned");
	}

	@Override
	protected void onEnd(EndReason reason) {
		Redirects.close(entity(), this);
		// put away on purpose before the window ran out: still no free tries
		if (!caught && !stunned && (reason == EndReason.LEFT_FIGHTING || reason == EndReason.RELEASED
				|| reason == EndReason.TOGGLED_OFF || reason == EndReason.REPLACED)) {
			stun();
		}
		if (!caught && reason != EndReason.FINISHED) stopAnim("upper");
		startCooldown();
	}
}
