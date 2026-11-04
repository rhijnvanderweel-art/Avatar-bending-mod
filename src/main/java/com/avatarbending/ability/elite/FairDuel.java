package com.avatarbending.ability.elite;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.world.arena.DuelArenas;

/**
 * Elite earth 3, Fair Duel (tap): the bender stamps at the creature they look at ({@code range}) and the two of them
 * are raised into the sky on a platform of stone for a one-on-one fight ({@link DuelArenas}). The bender leaves elite
 * mode for the fight: they fight with their own hotbar.
 */
final class FairDuel extends EliteAbility {
	private boolean started;

	FairDuel(Bender bender) {
		super(bender, Abilities.ELITE_FAIR_DUEL);
	}

	static String check(Bender b) {
		LivingEntity t = com.avatarbending.ability.Aim.entity(b.entity(),
				com.avatarbending.config.BendingConfig.get().d("abilities.earth.elite_fair_duel.range"), 6, e -> e.isAlive());
		if (t == null) return "no_target";
		return DuelArenas.fighting(b.entity()) || DuelArenas.fighting(t) ? "duel_busy" : null;
	}

	@Override
	protected void onStart() {
		playAnim("elite/earth_duel");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || started) return;
		started = true;
		LivingEntity target = aimedEntity(cfg().d("range"), 6);
		if (target == null || harmless()) {
			finish(EndReason.FINISHED);
			return;
		}
		if (DuelArenas.start(bender, target)) {
			fired(true);
			startCooldown();
			// the fight is with the bender's own hotbar
			if (bender.player() instanceof ServerPlayer p) EliteMode.leave(p, false);
		}
		finish(EndReason.FINISHED);
	}

	@Override
	protected void onTick() {
		if (age > 40) finish(EndReason.FINISHED);
	}
}
