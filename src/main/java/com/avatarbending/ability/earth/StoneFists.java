package com.avatarbending.ability.earth;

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
 * Earth 5 (toggle): stone gauntlets form around both hands (drawn for everyone). A quick left click punches; quick
 * punches chain into a three-hit combo (right cross, left hook, uppercut finisher that lifts the target). Holding the
 * left button raises the stone fists as a block: hits from the front lose {@code blockReduction} of their damage while
 * it costs stamina. Toggled off, the rock falls from the arms to the ground.
 */
final class StoneFists extends ActiveAbility {
	private static final int HOLD_TO_BLOCK_TICKS = 5;
	private int combo = -1;
	private int lastStrike = -1000;
	private int nextReady;
	private int pendingIndex = -1;
	private int pressedAt = -1;
	private boolean leftDown;
	private boolean blocking;
	private int strikes;
	private boolean hitAny;

	StoneFists(Bender bender) {
		super(bender, Abilities.STONE_FISTS);
	}

	@Override
	public boolean wantsLeftClick() {
		return true;
	}

	@Override
	protected void onStart() {
		playAnim("earth/stone_fists_on");
		setVisual(1);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) {
			playAnim("earth/stone_fists_loop");
		} else if (event.equals("hit") && pendingIndex >= 0) {
			strike(pendingIndex);
			pendingIndex = -1;
		}
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.LEFT_PRESS) {
			leftDown = true;
			pressedAt = age;
		} else if (action == InputAction.LEFT_RELEASE) {
			leftDown = false;
			if (blocking) stopBlocking();
			else punch();
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (leftDown && !blocking && age - pressedAt >= HOLD_TO_BLOCK_TICKS) startBlocking();
		if (blocking && !harmless() && !spend(c.f("blockStaminaPerTick"))) {
			leftDown = false; // out of stamina: the guard drops until the button is pressed again
			stopBlocking();
		}
	}

	private void startBlocking() {
		blocking = true;
		setVisual(2);
		EarthGuards.blocking(entity(), this);
		playAnim("earth/stone_fists_block");
		cue("earth.fists_block");
	}

	private void stopBlocking() {
		blocking = false;
		setVisual(1);
		EarthGuards.blocking(entity(), null);
		stopAnim("overlay");
	}

	/** A hit from the front while blocking: returns what gets through. */
	float block(float amount) {
		Fx.send(level(), "earth.chip", handPos(0.7), look(), 1f, 0);
		cue("earth.fists_blocked");
		return amount * (1f - cfg().f("blockReduction"));
	}

	private void punch() {
		if (age < nextReady || pendingIndex >= 0) return;
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("strikeCost"))) return;
		combo = age - lastStrike <= c.i("comboResetTicks") && combo < 2 ? combo + 1 : 0;
		lastStrike = age;
		nextReady = age + c.i("strikeTicks") + (combo == 2 ? 5 : 0);
		pendingIndex = combo;
		strikes++;
		playAnim("earth/stone_fists_combo_" + (combo + 1));
	}

	private void strike(int index) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 dir = look();
		double reach = c.d("reach");
		double halfArc = Math.toRadians(c.d("arcDegrees") * 0.5);
		boolean finisher = index == 2;
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, user.getBoundingBox().inflate(reach + 1),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 to = center.subtract(eye);
			if (to.length() > reach + e.getBbWidth() * 0.5) continue;
			if (Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(dir)))) > halfArc) continue;
			HitResult wall = level().clip(new ClipContext(eye, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			if (wall.getType() != HitResult.Type.MISS) continue;
			float dealt = EarthCombat.hit(bender, e, def, finisher ? c.f("finisherDamage") : c.f("damage"), dir,
					finisher ? c.d("finisherKnockback") : c.d("knockback"), finisher ? c.d("finisherKnockbackUp") : 0.12, harmless());
			if (dealt > 0) {
				Fx.send(level(), "earth.chip", center, dir, 1f, 0);
				cue(finisher ? "earth.fist_finisher" : "earth.fist_hit");
				if (!hitAny && bender.player() != null) Progression.awardHit(bender.player(), def);
				hitAny = true;
			}
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		EarthGuards.blocking(entity(), null);
		stopAnim("overlay");
		stopAnim("upper");
		playAnim("earth/stone_fists_off");
		Fx.send(level(), "earth.fists_drop", entity().position(), Vec3.ZERO, 1f, entity().getId());
		cue("earth.fists_off");
		if (strikes > 0) fired(hitAny);
		startCooldown();
	}
}
