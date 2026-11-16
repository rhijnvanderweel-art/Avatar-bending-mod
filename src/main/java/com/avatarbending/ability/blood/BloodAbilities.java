package com.avatarbending.ability.blood;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityImpl;
import com.avatarbending.ability.AbilityRegistry;

/** Registers bloodbending (phase 7): only during a full moon, for water benders who learned it and traded avatars. */
public final class BloodAbilities {
	private BloodAbilities() {
	}

	public static void register() {
		Possession.init();
		AbilityRegistry.register(new AbilityImpl(Abilities.PUPPET_MASTER,
				b -> Bloodbending.checkPossession(b, Abilities.PUPPET_MASTER.configSection()), PuppetMaster::new));
		AbilityRegistry.register(new AbilityImpl(Abilities.DISARM,
				b -> Bloodbending.check(b, Abilities.DISARM.configSection()), Disarm::new));
	}
}
