package com.avatarbending.combat;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/**
 * Damage reductions from abilities that soften every hit, not just bending (Stone Armor, blocking with Stone Fists).
 * Applied at the start of {@code LivingEntity.actuallyHurt} (see LivingEntityMixin): only for hits that land, vanilla
 * and bending alike. Damage that ignores invulnerability (void, /kill) is never touched.
 */
public final class DamageReducers {
	/** Returns the damage left after this reducer. */
	public interface Reducer {
		float apply(LivingEntity target, DamageSource source, float amount);
	}

	private static final List<Reducer> REDUCERS = new ArrayList<>();

	private DamageReducers() {
	}

	public static void add(Reducer reducer) {
		REDUCERS.add(reducer);
	}

	public static float apply(LivingEntity target, DamageSource source, float amount) {
		if (amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		for (Reducer r : REDUCERS) {
			amount = r.apply(target, source, amount);
			if (amount <= 0) return 0;
		}
		return amount;
	}
}
