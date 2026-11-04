package com.avatarbending.ability.elite;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.water.Freezes;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.water.WaterCombat;

/**
 * Elite water 3, Glacier Path (tap): the bender stamps towards where they look, and ice spikes burst out of the ground
 * in a line running that way, small at first and taller the further the line runs ({@code stepTicks} per
 * {@code step} blocks, up to {@code range}). When the line reaches a creature, one huge spike erupts under it: a heavy
 * blow ({@code damage}) and it is frozen solid for {@code freezeTicks}.
 */
final class GlacierPath extends EliteAbility {
	private Vec3 at;
	private Vec3 dir;
	private double travelled = -1;
	private int nextStep;

	GlacierPath(Bender bender) {
		super(bender, Abilities.ELITE_GLACIER_PATH);
	}

	@Override
	protected void onStart() {
		playAnim("elite/water_stamp");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || travelled >= 0) return;
		at = entity().position();
		dir = lookFlat();
		travelled = 0;
		nextStep = age;
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (travelled < 0) {
			if (age > 40) finish(EndReason.FINISHED);
			return;
		}
		if (age < nextStep) return;
		ConfigTree.Section c = cfg();
		nextStep = age + c.i("stepTicks");
		travelled += c.d("step");
		Vec3 point = groundUnder(at.add(dir.scale(travelled)).add(0, 1, 0), 6);
		float f = (float) Math.min(1, travelled / c.d("range"));
		float size = (float) (c.d("startSize") + (c.d("endSize") - c.d("startSize")) * f);
		Fx.send(level(), "elite.ice_spike", point, dir, size, WaterCombat.ICE);
		if (((int) Math.round(travelled / c.d("step"))) % 2 == 0) BendingSounds.play(level(), point, "elite.ice_crack", 0.6f + f * 0.6f);
		for (LivingEntity e : around(point.add(0, 0.6, 0), c.d("hitRadius") + size * 0.3)) {
			erupt(e, c);
			return;
		}
		if (travelled >= c.d("range")) {
			fired(false);
			finish(EndReason.FINISHED);
		}
	}

	/** The line found someone: a huge spike under them, a heavy blow, frozen solid. */
	private void erupt(LivingEntity target, ConfigTree.Section c) {
		Vec3 under = groundUnder(target.position().add(0, 0.5, 0), 6);
		Fx.send(level(), "elite.ice_spike", under, dir, c.f("finalSize"), WaterCombat.ICE);
		// a crown of smaller spires bursts up round the great one (decision 120)
		int crown = c.i("crownSpikes");
		for (int k = 0; k < crown; k++) {
			double a = k * Math.PI * 2 / crown + level().getRandom().nextDouble() * 0.5;
			double r = c.d("crownRadius") * (0.8 + level().getRandom().nextDouble() * 0.4);
			Vec3 p = groundUnder(under.add(Math.cos(a) * r, 1, Math.sin(a) * r), 4);
			Fx.send(level(), "elite.ice_spike", p, dir, c.f("finalSize") * (0.35f + level().getRandom().nextFloat() * 0.2f), WaterCombat.ICE);
		}
		BendingSounds.play(level(), under, "elite.ice_spike_big", 2.4f);
		shake(under, 32, c.f("shake"), 14);
		flash(under, 40, c.i("flash"));
		float dealt = hit(target, BendingDamage.Kind.ICE, c.f("damage"), dir, 0.2, c.d("launch"));
		if (dealt > 0 && !harmless()) Freezes.freeze(target, c.i("freezeTicks"), 0, 1f);
		fired(dealt > 0);
		finish(EndReason.FINISHED);
	}
}
