package com.avatarbending.bender;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Stamina rules: abilities spend it, hold abilities drain it per tick, it regenerates after a short delay.
 * Values: config section {@code stamina}.
 */
public final class Stamina {
	private static final float EMPTY_EPSILON = 0.5f;

	private Stamina() {
	}

	public static float max() {
		return BendingConfig.get().f("stamina.max");
	}

	/** Per-tick regeneration; call once per server tick for every bender. */
	public static void tick(Bender b) {
		RuntimeState r = b.runtime();
		float max = max();
		if (r.stamina() < 0 || (TestModes.noStamina(b) && r.stamina() < max)) {
			r.setStamina(max);
			return;
		}
		if (r.stamina() >= max || b.now() < r.regenBlockedUntil()) return;
		ConfigTree c = BendingConfig.get();
		float perTick = c.f("stamina.regenPerSecond") / 20f;
		if (b.inAvatarState()) perTick *= c.f("stamina.avatarStateRegenMultiplier");
		r.setStamina(Math.min(max, r.stamina() + perTick));
	}

	public static boolean canAfford(Bender b, float cost) {
		return TestModes.noStamina(b) || b.runtime().stamina() + 1e-4f >= cost;
	}

	/** Spends {@code cost} if the bender has it. Returns false (and spends nothing) otherwise. */
	public static boolean spend(Bender b, float cost) {
		if (cost <= 0 || TestModes.noStamina(b)) return true;
		RuntimeState r = b.runtime();
		if (!canAfford(b, cost)) return false;
		r.setStamina(Math.max(0, r.stamina() - cost));
		afterUse(b);
		return true;
	}

	/** Drains up to {@code amount}; returns false when the bender ran dry (the caller ends the ability). */
	public static boolean drain(Bender b, float amount) {
		if (amount <= 0 || TestModes.noStamina(b)) return true;
		RuntimeState r = b.runtime();
		boolean enough = r.stamina() >= amount;
		r.setStamina(Math.max(0, r.stamina() - amount));
		afterUse(b);
		return enough;
	}

	private static void afterUse(Bender b) {
		RuntimeState r = b.runtime();
		r.blockRegenUntil(b.now() + BendingConfig.get().i("stamina.regenDelayTicks"));
		if (r.stamina() < EMPTY_EPSILON) Achievements.fire(b.player(), Achievements.STAMINA_EMPTY);
	}

	public static void refill(Bender b) {
		b.runtime().setStamina(max());
	}
}
