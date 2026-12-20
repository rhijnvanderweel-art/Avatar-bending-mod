package com.avatarbending.ability.koizilla;

import java.util.List;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityDef.ActivationType;
import com.avatarbending.bender.Element;

/**
 * The Koizilla's own moves (decision 126), in slot order: like the Avatar State's moves they are in no element's list
 * and always "unlocked", and only someone in the form can start them ({@link Abilities#formMove}). They were in the
 * shared catalog until decision 138 moved them here, so a jar without the Koizilla does not know them.
 */
public final class KoizillaMoves {
	public static final AbilityDef FISTS = Abilities.formMove("koizilla.fists", Element.WATER, ActivationType.TOGGLE);
	public static final AbilityDef WRATH = Abilities.formMove("koizilla.oceans_wrath", Element.WATER, ActivationType.TAP);
	public static final AbilityDef DOMAIN = Abilities.formMove("koizilla.domain", Element.WATER, ActivationType.TAP);
	public static final AbilityDef SPIKES = Abilities.formMove("koizilla.ice_spikes", Element.WATER, ActivationType.TAP);
	// decision 128: the water form, the whirlpool and the spirit's regeneration
	public static final AbilityDef WATER = Abilities.formMove("koizilla.water_form", Element.WATER, ActivationType.TOGGLE);
	public static final AbilityDef WHIRLPOOL = Abilities.formMove("koizilla.whirlpool", Element.WATER, ActivationType.TAP);
	public static final AbilityDef REGEN = Abilities.formMove("koizilla.spirit_regeneration", Element.WATER, ActivationType.TAP);

	/** Fists, Ocean's Wrath, the domain, ice spikes, water form, whirlpool, regeneration: slots 1 to 7. */
	public static final List<AbilityDef> ALL = List.of(FISTS, WRATH, DOMAIN, SPIKES, WATER, WHIRLPOOL, REGEN);

	private KoizillaMoves() {
	}
}
