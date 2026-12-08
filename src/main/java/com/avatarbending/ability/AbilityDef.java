package com.avatarbending.ability;

import com.avatarbending.bender.Element;
import com.avatarbending.bender.SubElement;

/**
 * Static description of an ability: everything the UI, the input layer and the runner need to know before the
 * ability's own class runs. Numbers (cooldowns, costs, damage ...) are not here; they live in the config section
 * {@code abilities.<id>}.
 *
 * @param id         stable id, e.g. {@code air.gust}; also the config section and the translation key suffix
 * @param element    owning element (for sub-element abilities: the parent element)
 * @param sub        sub-element, or null
 * @param number     ability number: the order it is unlocked in (0 = passive, item, free or Avatar State move; 1 is
 *                   always in the base slot and always free, decision 135)
 * @param activation how the ability is driven by input
 * @param baseInput  for the base-slot abilities (slot 1): which click triggers it
 * @param permanent  (P)/(P*): always available in fighting mode, cannot be removed from the layout
 * @param needsWater (W): requires a water source
 * @param waterskin  whether a worn waterskin can be the source
 */
public record AbilityDef(String id, Element element, SubElement sub, int number, ActivationType activation,
		BaseInput baseInput, boolean permanent, boolean needsWater, WaterskinUse waterskin) {

	public enum ActivationType {
		/** Right click, released quickly. */
		TAP,
		/** Hold right click; runs while held (drains stamina per tick). */
		HOLD,
		/** Hold right click to charge, release to fire; strength scales with charge. */
		CHARGE,
		/** Right click toggles on and off; while on, left click is the toggle's own action. */
		TOGGLE,
		/** Not bound to a click (e.g. double jump in water). */
		TRIGGER,
		/** Always on, no input. */
		PASSIVE
	}

	public enum BaseInput {
		NONE, TAP, HOLD
	}

	public enum WaterskinUse {
		/** The waterskin cannot provide water for this ability. */
		NONE,
		/** The waterskin provides water and stays full. */
		REUSABLE,
		/** The waterskin provides water and is emptied. */
		EMPTIES
	}

	/** An ability that comes from an item (the wind staff's slash), not from the skill tree. */
	public boolean isItem() {
		return number == 0 && activation != ActivationType.PASSIVE && activation != ActivationType.TRIGGER;
	}

	/**
	 * An ability that comes with its element, like a passive (decision 135: Water Spout, started by a double jump): it
	 * needs no exp, has no number and no hotbar slot.
	 */
	public boolean isFree() {
		return activation == ActivationType.TRIGGER;
	}

	public boolean isPassive() {
		return activation == ActivationType.PASSIVE;
	}

	public boolean isSub() {
		return sub != null;
	}

	public boolean isBase() {
		return baseInput != BaseInput.NONE;
	}

	public String translationKey() {
		return "ability.avatarbending." + id;
	}

	public String descriptionKey() {
		return "ability.avatarbending." + id + ".desc";
	}

	/** GUI sprite of the ability symbol: {@code avatarbending:ability/<id with / instead of .>}. */
	public String iconPath() {
		return "ability/" + id.replace('.', '/');
	}

	/** Config section with this ability's numbers. */
	public String configSection() {
		return "abilities." + id;
	}
}
