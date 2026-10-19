package com.avatarbending.ability.fire;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.BendingDamage;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Who is guarding with Flame Guard right now. While the guard is up every firebending hit (any fire ability, from
 * players and NPCs) is blocked completely: no damage, no burning, no knockback. Lightning is not fire and goes through.
 */
public final class FlameGuards {
	private static final Map<UUID, Long> UNTIL = new HashMap<>();
	private static final Map<UUID, Integer> COLOR = new HashMap<>();

	private FlameGuards() {
	}

	public static void init() {
		BendingDamage.addDefense((target, attacker, ability, kind, amount, from) -> {
			if (kind != BendingDamage.Kind.FIRE || !guarding(target)) return amount;
			blocked(target, from);
			return 0;
		});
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
