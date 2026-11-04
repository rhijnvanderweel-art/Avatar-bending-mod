package com.avatarbending.ability.elite;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterCombat;

/**
 * Elite water 2, Ring Tide (tap): the bender brings both arms down and a wave rises all round them and rolls outwards
 * in every direction at once, a ring growing to {@code radius} over {@code expandTicks}. Whoever the wave front passes
 * is hit once, soaked and carried outwards.
 */
final class RingTide extends EliteAbility {
	private Vec3 centre;
	private int started = -1;
	private final Set<UUID> hitOnce = new HashSet<>();

	RingTide(Bender bender) {
		super(bender, Abilities.ELITE_RING_TIDE);
	}

	@Override
	protected void onStart() {
		playAnim("elite/water_ring");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || started >= 0) return;
		ConfigTree.Section c = cfg();
		centre = groundUnder(entity().position(), 4);
		started = age;
		Fx.send(level(), "elite.ring_tide", centre, new Vec3(c.i("expandTicks"), 0, 0), (float) c.d("radius"), WaterCombat.WATER);
		com.avatarbending.sound.BendingSounds.play(level(), centre, "elite.ring_tide", 2.4f);
		shake(centre, c.d("radius") * 1.6, c.f("shake"), c.i("expandTicks"));
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (started < 0) {
			if (age > 40) finish(EndReason.FINISHED);
			return;
		}
		ConfigTree.Section c = cfg();
		float f = Math.min(1f, (age - started) / (float) Math.max(1, c.i("expandTicks")));
		double r = 1.0 + (c.d("radius") - 1.0) * (1 - (1 - f) * (1 - f));
		for (LivingEntity e : around(centre, r + 0.8)) {
			if (e.position().distanceTo(centre) < r - 1.6 || !hitOnce.add(e.getUUID())) continue;
			Vec3 out = e.position().subtract(centre);
			hit(e, BendingDamage.Kind.WATER, c.f("damage"), out, c.d("knockback"), c.d("knockbackUp"));
			WaterCombat.soak(e, c.f("wetSeconds"), harmless());
		}
		if (f >= 1f) {
			fired(!hitOnce.isEmpty());
			finish(EndReason.FINISHED);
		}
	}
}
