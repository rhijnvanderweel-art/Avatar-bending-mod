package com.avatarbending.ability.elite;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.earth.EarthCombat;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite earth 2, Earth Spikes (tap, low cooldown): a great spike of rock ({@code height} high) bursts out of the
 * ground under the creature the bender looks at, or wherever on the ground they look ({@code range}), with a ring of
 * smaller ones round it. Whoever stands on it ({@code radius}) is hit hard and thrown into the air.
 */
final class SpikeField extends EliteAbility {
	private boolean struck;

	SpikeField(Bender bender) {
		super(bender, Abilities.ELITE_SPIKE_FIELD);
	}

	@Override
	protected void onStart() {
		playAnim("elite/earth_spikes");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || struck) return;
		struck = true;
		ConfigTree.Section c = cfg();
		Vec3 at = aimedGround(c.d("range"));
		int ground = EarthCombat.stateId(level().getBlockState(BlockPos.containing(at).below()));
		Fx.send(level(), "elite.rock_spike", at, lookFlat(), (float) c.d("height"), ground);
		for (int k = 0; k < c.i("smallSpikes"); k++) {
			double a = k * Math.PI * 2 / c.i("smallSpikes") + level().getRandom().nextDouble() * 0.6;
			Vec3 p = groundUnder(level(), at.add(Math.cos(a) * c.d("ringRadius"), 1, Math.sin(a) * c.d("ringRadius")), 4);
			Fx.send(level(), "elite.rock_spike", p, new Vec3(Math.cos(a), 0, Math.sin(a)), (float) (c.d("height") * 0.45), ground);
		}
		BendingSounds.play(level(), at, "elite.spike_erupt", 1.5f);
		shake(at, 16, 0.3f, 8);
		boolean any = false;
		for (LivingEntity e : around(at.add(0, 0.6, 0), c.d("radius"))) {
			any |= hit(e, BendingDamage.Kind.EARTH, c.f("damage"), e.position().subtract(at), 0.3, c.d("launch")) > 0;
		}
		fired(any);
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (struck && age > 10 || age > 40) finish(EndReason.FINISHED);
	}
}
