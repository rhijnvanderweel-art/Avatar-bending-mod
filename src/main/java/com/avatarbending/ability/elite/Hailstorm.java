package com.avatarbending.ability.elite;

import java.util.List;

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
	/** Giant ice spears on their way down: where they land and when. */
	private final java.util.List<Object[]> falling = new java.util.ArrayList<>();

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
		int t = age - started;
		if (t % 30 == 0) BendingSounds.play(level(), centre.add(0, 3, 0), "elite.hail_loop", 1.6f);
		// thunder in the cloud (decision 120)
		if (t > 0 && t % c.i("thunderEvery") == 0) {
			Vec3 flash = centre.add(level().getRandom().nextGaussian() * c.d("radius") * 0.4, c.d("cloudHeight"), level().getRandom().nextGaussian() * c.d("radius") * 0.4);
			Fx.send(level(), "elite.storm_flash", flash, Vec3.ZERO, (float) c.d("radius"), WaterCombat.ICE);
			BendingSounds.play(level(), flash, "elite.storm_thunder", 3f);
		}
		// now and then a giant spear of ice drops out of the cloud, aimed near someone under it
		if (t > 10 && t % c.i("spearEvery") == 0 && t < c.i("durationTicks") - c.i("spearFallTicks")) {
			List<LivingEntity> under = around(centre, c.d("radius"));
			Vec3 aim = under.isEmpty() || level().getRandom().nextFloat() < 0.35f
					? centre.add((level().getRandom().nextDouble() * 2 - 1) * c.d("radius") * 0.8, 0, (level().getRandom().nextDouble() * 2 - 1) * c.d("radius") * 0.8)
					: under.get(level().getRandom().nextInt(under.size())).position().add(level().getRandom().nextGaussian(), 0, level().getRandom().nextGaussian());
			Vec3 land = groundUnder(aim.add(0, 2, 0), 12);
			falling.add(new Object[] {land, age + c.i("spearFallTicks")});
			Fx.send(level(), "elite.hail_spear", land, new Vec3(0, c.d("cloudHeight"), c.i("spearFallTicks")), (float) c.d("spearRadius"), WaterCombat.ICE);
		}
		for (java.util.Iterator<Object[]> it = falling.iterator(); it.hasNext(); ) {
			Object[] f = it.next();
			if (age < (Integer) f[1]) continue;
			it.remove();
			crash(c, (Vec3) f[0]);
		}
		for (LivingEntity e : around(centre, c.d("radius"))) {
			if (level().getRandom().nextFloat() >= c.f("hitChance")) continue;
			if (!level().canSeeSky(e.blockPosition().above())) continue; // a roof keeps the hail off
			anyHit |= hit(e, BendingDamage.Kind.ICE, c.f("damage"), new Vec3(0, -1, 0), 0, 0) > 0;
			WaterCombat.soak(e, c.f("wetSeconds"), harmless());
			Fx.send(level(), "elite.hail_hit", e.position().add(0, e.getBbHeight(), 0), Vec3.ZERO, 1f, WaterCombat.ICE);
		}
	}

	/** A giant ice spear lands: it shatters in a burst of frost, hurting and slowing everyone round it. */
	private void crash(ConfigTree.Section c, Vec3 at) {
		Fx.send(level(), "elite.hail_crash", at, Vec3.ZERO, (float) c.d("spearRadius"), WaterCombat.ICE);
		BendingSounds.play(level(), at, "elite.hail_crash", 2f);
		shake(at, 18, 0.35f, 8);
		for (LivingEntity e : around(at.add(0, 0.5, 0), c.d("spearRadius"))) {
			anyHit |= hit(e, BendingDamage.Kind.ICE, c.f("spearDamage"), e.position().subtract(at), 0.6, 0.35) > 0;
			if (!harmless()) e.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SLOWNESS, 60, 2));
		}
	}
}
