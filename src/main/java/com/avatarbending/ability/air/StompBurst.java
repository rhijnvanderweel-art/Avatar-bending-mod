package com.avatarbending.ability.air;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ChargedAbility;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.net.Fx;

/**
 * Air 5 (charge), revamped in decision 121: stamp the ground and it cracks open all round, following every step of
 * the ground; {@code sprayDelayTicks} later (decision 122) white dust bursts out of the cracks and sprays without a
 * break for {@code dustTicks}, a thick cloud nobody can see through (but the bender). Everyone
 * caught in it is stunned (cannot move, attack or bend) and takes {@code minDamage}..{@code maxDamage} every
 * {@code hitEvery} ticks. Charge scales the radius ({@code minRadius}..{@code maxRadius}) and the damage. The cloud is a
 * {@link DustCloud} ({@link DustCloud#spawnStomp}), so mobs lose sight in it like in Dust Veil.
 */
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
		float radius = (float) (c.d("minRadius") + (c.d("maxRadius") - c.d("minRadius")) * power);
		float damage = (float) (c.d("minDamage") + (c.d("maxDamage") - c.d("minDamage")) * power);
		Vec3 center = user.position();
		int ticks = c.i("dustTicks");
		int delay = c.i("sprayDelayTicks");
		// dx: how long the cracks stay open (until the dust settles); dy: when the dust bursts out of them
		Fx.send(level(), "air.stomp", center, new Vec3(delay + ticks, delay, 0), radius, 0xFFFFFF);
		DustCloud.spawnStomp(bender, def, center, radius, (float) c.d("dustHeight"), (float) c.d("visibility"), delay, ticks, damage,
				c.i("hitEvery"), c.i("stunTicks"), harmless());
		if (harmless()) return;
		// whoever stands in it when the ground cracks counts as hit (the dust does the rest)
		hitSomething = !level().getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(radius, 2.5, radius),
				e -> e != user && e.isAlive() && !e.isSpectator() && e.distanceToSqr(center) <= radius * radius && !BendingDamage.sameRide(user, e))
				.isEmpty();
		if (hitSomething && bender.player() != null) com.avatarbending.bender.Progression.awardHit(bender.player(), def);
	}
}
