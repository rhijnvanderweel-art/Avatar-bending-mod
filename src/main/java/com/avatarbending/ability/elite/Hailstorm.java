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
import com.avatarbending.water.WaterCombat;

/**
 * Elite water 4, Hailstorm (tap): the bender raises their hands to the sky over where they look ({@code range}) and a
 * cloud breaks into rain over a circle of {@code radius}; the bender freezes the drops as they fall, so it rains ice
 * spikes for {@code durationTicks}. Every creature under it is struck again and again ({@code hitChance} per tick,
 * {@code damage} each) and soaked. Everyone around sees the cloud, the rain and the falling spikes.
 */
final class Hailstorm extends EliteAbility {
	private Vec3 centre;
	private int started = -1;
	private boolean anyHit;

	Hailstorm(Bender bender) {
		super(bender, Abilities.ELITE_HAILSTORM);
	}

	@Override
	protected void onStart() {
		playAnim("elite/water_hail");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || started >= 0) return;
		ConfigTree.Section c = cfg();
		centre = aimedGround(c.d("range"));
		started = age;
		Fx.send(level(), "elite.hailstorm", centre, new Vec3(c.i("durationTicks"), c.d("cloudHeight"), 0), (float) c.d("radius"), WaterCombat.ICE);
		BendingSounds.play(level(), centre.add(0, 4, 0), "elite.hailstorm", 1.6f);
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (started < 0) {
			if (age > 40) finish(EndReason.FINISHED);
			return;
		}
		ConfigTree.Section c = cfg();
		if (age - started > c.i("durationTicks")) {
			fired(anyHit);
			finish(EndReason.FINISHED);
			return;
		}
		if ((age - started) % 30 == 0) BendingSounds.play(level(), centre.add(0, 3, 0), "elite.hail_loop", 1.2f);
		for (LivingEntity e : around(centre, c.d("radius"))) {
			if (level().getRandom().nextFloat() >= c.f("hitChance")) continue;
			if (!level().canSeeSky(e.blockPosition().above())) continue; // a roof keeps the hail off
			anyHit |= hit(e, BendingDamage.Kind.ICE, c.f("damage"), new Vec3(0, -1, 0), 0, 0) > 0;
			WaterCombat.soak(e, c.f("wetSeconds"), harmless());
			Fx.send(level(), "elite.hail_hit", e.position().add(0, e.getBbHeight(), 0), Vec3.ZERO, 1f, WaterCombat.ICE);
		}
	}
}
