package com.avatarbending.ability.air;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ChargedAbility;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;

/** Air 5 (charge): stamp the ground; everything within the (charge-scaled) radius is blasted away and hurt. */
final class StompBurst extends ChargedAbility {
	StompBurst(Bender bender) {
		super(bender, Abilities.STOMP_BURST);
	}

	@Override
	protected String chargeAnim() {
		return "air/stomp_burst_charge";
	}

	@Override
	protected String releaseAnim() {
		return "air/stomp_burst_release";
	}

	@Override
	protected String chargeChannel() {
		return "lower";
	}

	@Override
	protected void unleash() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		double radius = c.d("minRadius") + (c.d("maxRadius") - c.d("minRadius")) * power;
		float damage = (float) (c.d("minDamage") + (c.d("maxDamage") - c.d("minDamage")) * power);
		Vec3 center = user.position();
		Fx.send(level(), "air.stomp", center, Vec3.ZERO, (float) radius, 0xFFFFFF);
		if (harmless()) return;
		boolean hit = false;
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, 2.5, radius),
				e -> e != user && e.isAlive() && !e.isSpectator() && e.distanceToSqr(center) <= radius * radius
						&& !BendingDamage.sameRide(user, e))) {
			Vec3 away = e.position().subtract(center);
			double falloff = 1.0 - Math.min(1.0, away.length() / radius) * 0.5;
			// a hit that was refused (no pvp, a team mate, a shield, creative) pushes nobody either
			if (BendingDamage.hurt(bender, e, def, BendingDamage.Kind.AIR, (float) (damage * falloff)) <= 0) continue;
			hit = true;
			BendingDamage.knockback(bender, e, away, c.d("knockback") * falloff, c.d("knockbackUp"));
		}
		if (hit && bender.player() != null) com.avatarbending.bender.Progression.awardHit(bender.player(), def);
	}
}
