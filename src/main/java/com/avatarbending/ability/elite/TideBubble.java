package com.avatarbending.ability.elite;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.water.WaterCombat;

/**
 * Elite water 1, Tide Bubble (toggle): a ball of water closes round the bender and takes every hit (bending or not,
 * knockback too) until its {@code durability} is used up. Using any other ability makes it fall apart; letting go of it
 * (the toggle again) makes it burst outwards: everyone within {@code burstRadius} is hit and thrown back. Shown for
 * everyone from the visual flag: 1 + how much of it is left, in percent.
 */
final class TideBubble extends EliteAbility {
	private static final Map<UUID, TideBubble> BY_HOLDER = new HashMap<>();
	private float health;

	TideBubble(Bender bender) {
		super(bender, Abilities.ELITE_TIDE_BUBBLE);
	}

	static void init() {
		BendingDamage.addDefense((target, attacker, ability, kind, amount, from) -> {
			TideBubble b = BY_HOLDER.get(target.getUUID());
			return b == null ? amount : b.absorb(amount);
		});
		BendingDamage.addKnockbackGuard(e -> BY_HOLDER.containsKey(e.getUUID()));
	}

	/** Non-bending damage to a bubble holder (ALLOW_DAMAGE). Returns false to cancel it. */
	static boolean allowDamage(LivingEntity e, DamageSource source, float amount) {
		TideBubble b = BY_HOLDER.get(e.getUUID());
		if (b == null || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
		return b.absorb(amount) > 0;
	}

	/** Another ability started: the bubble falls apart quietly. */
	static void onOtherAbility(Bender b, AbilityDef started) {
		if (started == Abilities.ELITE_TIDE_BUBBLE) return;
		TideBubble bubble = BY_HOLDER.get(b.entity().getUUID());
		if (bubble != null) bubble.collapse();
	}

	@Override
	protected void onStart() {
		health = cfg().f("durability");
		playAnim("elite/water_bubble");
		BY_HOLDER.put(entity().getUUID(), this);
		setVisual(101);
		BendingSounds.play(level(), entity().position(), "elite.bubble_form", 1f);
		fired(false);
	}

	/** Takes a hit; returns what gets through (nothing while it holds; it breaks when used up). */
	private float absorb(float amount) {
		if (ended()) return amount;
		health -= amount;
		Fx.send(level(), "elite.bubble_hit", entity().position().add(0, 1, 0), Vec3.ZERO, 1f, WaterCombat.WATER);
		if (health <= 0) {
			Fx.send(level(), "elite.bubble_pop", entity().position().add(0, 1, 0), Vec3.ZERO, 1f, WaterCombat.WATER);
			BendingSounds.play(level(), entity().position(), "elite.bubble_pop", 1f);
			finish(EndReason.FINISHED);
			return 0;
		}
		setVisual(1 + Math.round(100 * Math.max(0, health) / cfg().f("durability")));
		return 0;
	}

	private void collapse() {
		Fx.send(level(), "elite.bubble_pop", entity().position().add(0, 1, 0), Vec3.ZERO, 0.6f, WaterCombat.WATER);
		finish(EndReason.INTERRUPTED);
	}

	@Override
	protected void onTick() {
		entity().clearFire();
		if (age > cfg().i("maxTicks")) collapse();
	}

	@Override
	protected void onToggleOff() {
		// let go: it bursts outwards
		ConfigTree.Section c = cfg();
		Vec3 at = entity().position().add(0, 1, 0);
		playAnim("elite/water_bubble_burst");
		Fx.send(level(), "elite.bubble_burst", at, Vec3.ZERO, (float) c.d("burstRadius"), WaterCombat.WATER);
		BendingSounds.play(level(), at, "elite.bubble_burst", 1.4f);
		boolean any = false;
		for (LivingEntity e : around(at, c.d("burstRadius"))) {
			// the nearer, the harder the water hits (decision 120)
			float near = (float) (1 - 0.5 * Math.min(1, e.position().distanceTo(at) / c.d("burstRadius")));
			any |= hit(e, BendingDamage.Kind.WATER, c.f("burstDamage") * near, e.position().subtract(at), c.d("burstKnockback") * near, 0.55) > 0;
			WaterCombat.soak(e, c.f("wetSeconds"), harmless());
		}
		shake(at, c.d("burstRadius") * 3, c.f("burstShake"), 16);
		flash(at, c.d("burstRadius") * 2.5, c.i("burstFlash"));
		fired(any);
		finish(EndReason.TOGGLED_OFF);
	}

	@Override
	protected void onEnd(EndReason reason) {
		BY_HOLDER.remove(entity().getUUID(), this);
		startCooldown();
	}
}
