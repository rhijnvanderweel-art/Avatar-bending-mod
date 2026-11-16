package com.avatarbending.ability.fire;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Who is guarding with Flame Guard right now. While the guard is up every attack is blocked completely (no damage, no
 * burning, no knockback) and turned back on the attacker, who takes exactly the damage they meant to deal: every
 * bending hit except Lightning Strike, and every other attack that has an attacker (arrows, swords and crits, a mace,
 * a creeper). Falls, lava, drowning and the like have no attacker and go through.
 */
public final class FlameGuards {
	private static final Map<UUID, Long> UNTIL = new HashMap<>();
	private static final Map<UUID, Integer> COLOR = new HashMap<>();

	private FlameGuards() {
	}

	public static void init() {
		// bending hits (Lightning Strike never reaches the defenses)
		BendingDamage.addDefense((target, attacker, ability, kind, amount, from) -> {
			if (!guarding(target)) return amount;
			blocked(target, from);
			reflect(target, attacker.entity(), amount);
			return 0;
		});
	}

	/** Every other damage to a guard (called from the ALLOW_DAMAGE event). Returns false to cancel it. */
	public static boolean allowDamage(LivingEntity e, DamageSource source, float amount) {
		if (!guarding(e) || source.is(BendingDamage.BENDING_TAG) || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		Entity attacker = source.getEntity();
		if (attacker == null || attacker == e) return true; // no attacker: falls, lava, drowning ... are not attacks
		blocked(e, attacker.position());
		if (attacker instanceof LivingEntity living) reflect(e, living, amount);
		return false;
	}

	/** The blocked attack's damage, back at whoever dealt it. */
	private static void reflect(LivingEntity guard, LivingEntity attacker, float amount) {
		Bender b = Benders.of(guard);
		if (b != null) BendingDamage.reflect(b, attacker, amount);
	}

	static void guard(LivingEntity e, int ticks, int color) {
		UNTIL.put(e.getUUID(), e.level().getGameTime() + ticks);
		COLOR.put(e.getUUID(), color);
	}

	static void stop(LivingEntity e) {
		UNTIL.remove(e.getUUID());
		COLOR.remove(e.getUUID());
	}

	public static boolean guarding(LivingEntity e) {
		Long until = UNTIL.get(e.getUUID());
		return until != null && e.level().getGameTime() <= until;
	}

	/** The guard swallowed a fire attack coming from {@code from}: a burst of flame on the guard and its sound. */
	public static void blocked(LivingEntity e, Vec3 from) {
		if (!(e.level() instanceof ServerLevel level)) return;
		Vec3 chest = e.position().add(0, e.getBbHeight() * 0.6, 0);
		Vec3 dir = from.subtract(chest);
		dir = dir.lengthSqr() < 1e-4 ? e.getLookAngle() : dir.normalize();
		Fx.send(level, "fire.guard_block", chest.add(dir.scale(0.6)), dir, 1f, COLOR.getOrDefault(e.getUUID(), FireCombat.ORANGE));
		BendingSounds.play(level, chest, "fire.guard_block", 1f);
	}

	public static void clear() {
		UNTIL.clear();
		COLOR.clear();
	}
}
