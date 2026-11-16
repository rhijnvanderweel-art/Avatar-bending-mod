package com.avatarbending.ability.blood;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;

import com.avatarbending.ability.Aim;
import com.avatarbending.ability.Restraints;
import com.avatarbending.ability.avatar.AvatarState;
import com.avatarbending.ability.water.WaterAbilities;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.TestModes;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.world.TimeConditions;

/** Shared rules of bloodbending: full moon only, a living target in the aim, and the burn-out it costs afterwards. */
final class Bloodbending {
	private Bloodbending() {
	}

	static LivingEntity target(Bender b, String section) {
		var c = BendingConfig.get().section(section);
		return Aim.entity(b.entity(), c.d("range"), c.d("aimDegrees"), e -> !(e instanceof ArmorStand) && !Restraints.isRestrained(e));
	}

	/**
	 * Puppet Master's start check: as {@link #check}, and a player's target must be one they may possess (decision 107).
	 */
	static String checkPossession(Bender b, String section) {
		if (b.player() == null) return check(b, section);
		if (!b.bloodbendsAnytime() && !TimeConditions.isFullMoon(b.level())) return "needs_full_moon";
		var c = BendingConfig.get().section(section);
		LivingEntity aimed = Aim.entity(b.entity(), c.d("range"), c.d("aimDegrees"), e -> !(e instanceof ArmorStand));
		if (aimed == null) return "no_target";
		return Possession.canPossess(aimed) ? null : "cant_possess";
	}

	/** Start check: full moon (also with /bending debug moon force; Hama needs none) and someone to bend. */
	static String check(Bender b, String section) {
		if (!b.bloodbendsAnytime() && !TimeConditions.isFullMoon(b.level())) return "needs_full_moon";
		return target(b, section) == null ? "no_target" : null;
	}

	/**
	 * A Tide Shield held up against the bloodbender keeps the water in their body their own, and nobody bloodbends an
	 * avatar in the Avatar State.
	 */
	static boolean shieldStops(Bender b, LivingEntity target) {
		return AvatarState.active(target) || WaterAbilities.shieldTakes(target, b.entity().getEyePosition(), 6f);
	}

	/**
	 * Bloodbending takes everything out of the bender: no bending for a while (game rule do_burn_out). NPC benders
	 * (Hama) recover faster: {@code npc.bloodBurnOutScale} of it. The endless Avatar State test mode skips it
	 * (decision 111).
	 */
	static void burnOut(LivingEntity e, int ticks) {
		if (TestModes.endlessAvatarState(e)) return;
		if (Benders.of(e) instanceof com.avatarbending.npc.NpcBender) ticks = Math.round(ticks * BendingConfig.get().f("npc.bloodBurnOutScale"));
		if (ticks > 0) e.addEffect(new MobEffectInstance(ModEffects.BURN_OUT, ticks, 0, false, true, true));
	}
}
