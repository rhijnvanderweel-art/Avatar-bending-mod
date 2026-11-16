package com.avatarbending.ability.air;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.sound.BendingSounds;

/**
 * Every Wind Sphere in the world, by the entity inside it (the bender or whoever they gave it to). The sphere absorbs
 * bending hits and ordinary attacks by shrinking (earth hits count double) and pops when it no longer fits its holder.
 * It never blocks fall damage, the void, starving, drowning or suffocation.
 */
public final class WindSpheres {
	private static final Map<UUID, WindSphere> BY_HOLDER = new HashMap<>();

	private WindSpheres() {
	}

	public static void init() {
		BendingDamage.addDefense((target, attacker, ability, kind, amount, from) -> {
			WindSphere s = BY_HOLDER.get(target.getUUID());
			if (s == null) return amount;
			s.absorb(kind == BendingDamage.Kind.EARTH ? amount * s.earthMultiplier() : amount);
			return 0;
		});
		BendingDamage.addKnockbackGuard(e -> BY_HOLDER.containsKey(e.getUUID()));
	}

	/** One sphere per holder: a new one (their own, or one given to them) replaces the sphere they had. */
	static void put(LivingEntity holder, WindSphere sphere) {
		WindSphere old = BY_HOLDER.get(holder.getUUID());
		if (old != null && old != sphere) old.finish(EndReason.REPLACED);
		BY_HOLDER.put(holder.getUUID(), sphere);
	}

	static void remove(LivingEntity holder, WindSphere sphere) {
		BY_HOLDER.remove(holder.getUUID(), sphere);
	}

	public static boolean has(LivingEntity e) {
		return BY_HOLDER.containsKey(e.getUUID());
	}

	/** Vanilla damage to a sphere holder (called from the ALLOW_DAMAGE event). Returns false to cancel the damage. */
	public static boolean allowDamage(LivingEntity e, DamageSource source, float amount) {
		WindSphere s = BY_HOLDER.get(e.getUUID());
		if (s == null) return true;
		if (source.is(DamageTypeTags.IS_FALL) || source.is(DamageTypes.FELL_OUT_OF_WORLD) || source.is(DamageTypes.STARVE)
				|| source.is(DamageTypes.DROWN) || source.is(DamageTypes.IN_WALL) || source.is(DamageTypes.GENERIC_KILL)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(BendingDamage.BENDING_TAG)) {
			return true;
		}
		s.absorb(amount);
		return false;
	}

	public static void clear() {
		for (WindSphere s : BY_HOLDER.values().toArray(WindSphere[]::new)) s.finish(EndReason.LOGOUT);
		BY_HOLDER.clear();
	}

	static void popSound(ServerLevel level, LivingEntity holder) {
		BendingSounds.play(level, holder.position().add(0, holder.getBbHeight() * 0.5, 0), "air.sphere_end", 1f);
	}

	static void setVisual(LivingEntity holder, int value) {
		Benders.setPublic(holder, Benders.publicState(holder).withVisual("air.wind_sphere", value));
	}
}
