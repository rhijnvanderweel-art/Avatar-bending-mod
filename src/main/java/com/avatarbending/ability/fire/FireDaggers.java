package com.avatarbending.ability.fire;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.anim.AnimationDef;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.util.Motion;

/**
 * Fire 7 (toggle): a dagger of fire in each hand (drawn on the hands for everyone from the public visual flag). Left
 * click stabs; quick stabs chain into a four-hit combo (decision 125: knives, so stabs, not punches): a fast stab with
 * the lead hand, a lunge that drives the rear blade in low, an overhand plunge in a reverse grip, and a finisher that
 * drives both blades in and then tears them apart sideways (two hits: the thrust, then the rip that throws the target
 * off). Holding the left button keeps stabbing. Hits burn and knock back. Each strike costs a little stamina on top of
 * the toggle's upkeep. A strike takes as long as its animation ({@code comboPace} stretches that); the lunge and the
 * finisher carry the bender a step forward ({@code lungeImpulse}).
 */
final class FireDaggers extends ActiveAbility {
	/** The strikes of the combo, in order: animations {@code fire/fire_daggers_combo_1..4}. */
	private static final int STRIKES = 4;
	private static final int LUNGE = 1, FINISHER = 3;
	private int combo = -1;
	private int lastStrike = -1000;
	private int nextReady;
	private int pendingIndex = -1;
	private boolean ripPending;
	private boolean attackHeld;
	private int strikes;
	private boolean hitAny;

	FireDaggers(Bender bender) {
		super(bender, Abilities.FIRE_DAGGERS);
	}

	@Override
	public boolean wantsLeftClick() {
		return true;
	}

	@Override
	protected void onStart() {
		playAnim("fire/fire_daggers_start");
		setVisual(1);
	}

	@Override
	protected void onEvent(String event) {
		switch (event) {
			case "ready" -> playAnim("fire/fire_daggers_loop");
			case "lunge" -> lunge();
			case "hit" -> {
				if (pendingIndex < 0) return;
				ripPending = pendingIndex == FINISHER;
				strike(pendingIndex, false);
				pendingIndex = -1;
			}
			case "rip" -> {
				if (!ripPending) return;
				ripPending = false;
				strike(FINISHER, true);
			}
			default -> {
			}
		}
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.LEFT_PRESS) {
			attackHeld = true;
			tryStrike();
		} else if (action == InputAction.LEFT_RELEASE) {
			attackHeld = false;
		}
	}

	@Override
	protected void onTick() {
		if (age > cfg().i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (attackHeld) tryStrike();
	}

	private void tryStrike() {
		if (age < nextReady || pendingIndex >= 0 || ripPending) return;
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("strikeCost"))) return;
		combo = age - lastStrike <= c.i("comboResetTicks") && combo < STRIKES - 1 ? combo + 1 : 0;
		String anim = "fire/fire_daggers_combo_" + (combo + 1);
		AnimationDef strikeAnim = AnimationRegistry.get(anim);
		// the next strike can start when this one's animation is through
		int ticks = Math.max(4, Math.round((strikeAnim == null ? 10f : strikeAnim.length) * c.f("comboPace")));
		lastStrike = age + ticks;
		nextReady = age + ticks;
		pendingIndex = combo;
		strikes++;
		playAnim(anim);
	}

	/** The lunge and the finisher carry the bender a step towards the target (on the ground only). */
	private void lunge() {
		LivingEntity user = entity();
		if (harmless() || !user.onGround()) return;
		double impulse = cfg().d("lungeImpulse") * (pendingIndex == FINISHER ? 1.3 : 1.0);
		if (impulse > 0) Motion.add(user, lookFlat().scale(impulse));
	}

	/**
	 * A strike's hit frame: everything in front within reach and not behind a wall. A stab only reaches what is nearly
	 * straight ahead ({@code stabArcDegrees}); the finisher's {@code rip} tears through the whole arc in front.
	 */
	private void strike(int index, boolean rip) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 dir = look();
		boolean finisher = index == FINISHER;
		double reach = c.d("reach") + (index == LUNGE || finisher ? c.d("lungeReach") : 0);
		double halfArc = Math.toRadians((rip ? c.d("arcDegrees") : c.d("stabArcDegrees")) * 0.5);
		float damage = rip ? c.f("ripDamage") : finisher ? c.f("finisherDamage") : c.f("damage");
		// the thrust of the finisher holds the target on the blades; the rip throws it off
		double knockback = rip ? c.d("finisherKnockback") : finisher ? 0.05 : c.d("knockback");
		Fx.send(level(), "fire.dagger_swing", handPos(0.9), dir, rip ? STRIKES : index, FireCombat.color(bender));
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(reach + 1),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 to = center.subtract(eye);
			if (to.length() > reach + e.getBbWidth() * 0.5) continue;
			if (Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(dir)))) > halfArc) continue;
			HitResult wall = level().clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			if (wall.getType() != HitResult.Type.MISS) continue;
			float dealt = FireCombat.burn(bender, e, def, damage, c.f("igniteSeconds"), dir, knockback, rip ? 0.35 : 0.12, harmless());
			if (dealt > 0) {
				Fx.send(level(), "fire.burst", center, dir, rip || finisher ? 1.1f : 0.8f, FireCombat.color(bender));
				cue("fire.dagger_hit");
				if (!hitAny && bender.player() != null) Progression.awardHit(bender.player(), def);
				hitAny = true;
			}
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("overlay");
		stopAnim("upper");
		playAnim("fire/fire_daggers_end");
		if (strikes > 0) fired(hitAny);
		startCooldown();
	}
}
