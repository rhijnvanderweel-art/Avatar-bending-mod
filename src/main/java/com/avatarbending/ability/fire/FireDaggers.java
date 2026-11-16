package com.avatarbending.ability.fire;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;

/**
 * Fire 7 (toggle): a dagger of fire in each hand (drawn on the hands for everyone from the public visual flag). Left
 * click strikes; quick strikes chain into a three-hit combo (right slash, left slash, double thrust finisher with more
 * damage and knockback). Holding the left button keeps striking. Hits burn and knock back. Each strike costs a little
 * stamina on top of the toggle's upkeep.
 */
final class FireDaggers extends ActiveAbility {
	private int combo = -1;
	private int lastStrike = -1000;
	private int nextReady;
	private int pendingIndex = -1;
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
		if (event.equals("ready")) {
			playAnim("fire/fire_daggers_loop");
		} else if (event.equals("hit") && pendingIndex >= 0) {
			strike(pendingIndex);
			pendingIndex = -1;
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
		if (age < nextReady || pendingIndex >= 0) return;
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("strikeCost"))) return;
		combo = age - lastStrike <= c.i("comboResetTicks") && combo < 2 ? combo + 1 : 0;
		lastStrike = age;
		nextReady = age + c.i("strikeTicks") + (combo == 2 ? 5 : 0);
		pendingIndex = combo;
		strikes++;
		playAnim("fire/fire_daggers_combo_" + (combo + 1));
	}

	/** The strike's hit frame: everything in the arc in front, within reach and not behind a wall. */
	private void strike(int index) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 dir = look();
		double reach = c.d("reach");
		double halfArc = Math.toRadians(c.d("arcDegrees") * 0.5);
		boolean finisher = index == 2;
		Fx.send(level(), "fire.dagger_swing", handPos(0.9), dir, index, FireCombat.color(bender));
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(reach + 1),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 to = center.subtract(eye);
			if (to.length() > reach + e.getBbWidth() * 0.5) continue;
			if (Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(dir)))) > halfArc) continue;
			HitResult wall = level().clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			if (wall.getType() != HitResult.Type.MISS) continue;
			float dealt = FireCombat.burn(bender, e, def, finisher ? c.f("finisherDamage") : c.f("damage"), c.f("igniteSeconds"), dir,
					finisher ? c.d("finisherKnockback") : c.d("knockback"), finisher ? 0.35 : 0.15, harmless());
			if (dealt > 0) {
				Fx.send(level(), "fire.burst", center, dir, 0.8f, FireCombat.color(bender));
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
