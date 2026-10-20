package com.avatarbending.ability.earth;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.DamageReducers;

/**
 * Damage softening of the earth toggles: Stone Armor (a fixed share of every hit, the absorbed part wears the armor
 * down) and blocking with Stone Fists (hits from the front). Registered once with {@link DamageReducers}.
 */
public final class EarthGuards {
	private static final Map<UUID, StoneArmor> ARMOR = new HashMap<>();
	private static final Map<UUID, StoneFists> BLOCKING = new HashMap<>();

	private EarthGuards() {
	}

	public static void init() {
		DamageReducers.add(EarthGuards::reduce);
	}

	static void armor(LivingEntity e, StoneArmor a) {
		if (a == null) ARMOR.remove(e.getUUID());
		else ARMOR.put(e.getUUID(), a);
	}

	static void blocking(LivingEntity e, StoneFists f) {
		if (f == null) BLOCKING.remove(e.getUUID());
		else BLOCKING.put(e.getUUID(), f);
	}

	public static boolean hasArmor(LivingEntity e) {
		return ARMOR.containsKey(e.getUUID());
	}

	private static float reduce(LivingEntity target, DamageSource source, float amount) {
		StoneFists fists = BLOCKING.get(target.getUUID());
		if (fists != null && !fists.ended() && fromFront(target, source)) amount = fists.block(amount);
		StoneArmor armor = ARMOR.get(target.getUUID());
		if (armor != null && !armor.ended()) amount = armor.absorb(amount);
		return amount;
	}

	/** True if the hit comes from in front of the target. Damage without a source position (falling, fire, drowning) is never blocked. */
	private static boolean fromFront(LivingEntity target, DamageSource source) {
		Vec3 from = source.getSourcePosition();
		if (from == null) return false;
		Vec3 to = from.subtract(target.getEyePosition());
		Vec3 look = target.getLookAngle();
		return to.lengthSqr() < 1e-4 || new Vec3(to.x, 0, to.z).normalize().dot(new Vec3(look.x, 0, look.z).normalize()) > 0.1;
	}

	public static void clear() {
		ARMOR.clear();
		BLOCKING.clear();
	}
}
