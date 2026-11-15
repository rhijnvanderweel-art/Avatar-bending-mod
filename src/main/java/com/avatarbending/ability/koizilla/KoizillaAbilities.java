package com.avatarbending.ability.koizilla;

import net.minecraft.server.MinecraftServer;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.DamageReducers;
import com.avatarbending.config.BendingConfig;

/**
 * Registers the Koizilla's seven moves (decisions 126, 128) and what the form itself does to damage: a Koizilla takes only
 * {@code koizilla.damageTaken} of every hit, and bending cannot knock it (or the pieces of its body) about. Only
 * someone in the form can start the moves, and Ocean's Wrath not inside a domain.
 */
public final class KoizillaAbilities {
	private KoizillaAbilities() {
	}

	public static void register() {
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_FISTS, Koizilla::check, KoizillaFists::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_WRATH, b -> {
			String why = Koizilla.check(b);
			if (why != null) return why;
			return Domains.inside(b.level(), b.entity().position()) ? "koizilla_domain" : null;
		}, KoizillaWrath::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_DOMAIN, Koizilla::check, KoizillaDomain::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_SPIKES, Koizilla::check, KoizillaIceSpikes::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_WATER, Koizilla::checkAny, KoizillaWaterForm::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_WHIRLPOOL, Koizilla::check, KoizillaWhirlpool::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.KOI_REGEN, Koizilla::checkAny, KoizillaRegeneration::new));
		DamageReducers.add((target, source, amount) -> Koizilla.inForm(target) ? amount * BendingConfig.get().f("koizilla.damageTaken") : amount);
		BendingDamage.addKnockbackGuard(Koizilla::unstoppable);
	}

	/** Every server tick. */
	public static void tick(MinecraftServer server) {
		Koizilla.tick(server);
		Domains.tick(server);
		IceSpikes.tick(server);
	}
}
