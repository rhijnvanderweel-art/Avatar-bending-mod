package com.avatarbending.ability.elite;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite air 1, Sky Lance (tap, short cooldown): the bender points where they look ({@code range}) and a beam of wind
 * comes down out of the sky onto that spot: everyone within {@code radius} is hit and driven down and outwards. A small
 * shake for those around, no impact frames.
 */
final class SkyLance extends EliteAbility {
	private boolean struck;

	SkyLance(Bender bender) {
		super(bender, Abilities.ELITE_SKY_LANCE);
	}

	@Override
	protected void onStart() {
		playAnim("elite/air_lance");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || struck) return;
		struck = true;
		ConfigTree.Section c = cfg();
		Vec3 at = aimedGround(c.d("range"));
		Fx.send(level(), "elite.sky_lance", at, Vec3.ZERO, (float) c.d("radius"), 0xE8F4FF);
		BendingSounds.play(level(), at, "elite.sky_lance", 1.5f);
		shake(at, c.d("shakeRadius"), c.f("shake"), 10);
		boolean any = false;
		for (LivingEntity e : around(at.add(0, 0.5, 0), c.d("radius"))) {
			any |= hit(e, BendingDamage.Kind.AIR, c.f("damage"), e.position().subtract(at), c.d("knockback"), -0.2) > 0;
		}
		fired(any);
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (struck && age > 12 || age > 40) finish(EndReason.FINISHED);
	}
}
