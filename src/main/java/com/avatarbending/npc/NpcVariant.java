package com.avatarbending.npc;

import java.util.Locale;

import com.avatarbending.bender.Element;

/** The hostile bender family: one per element, plus the Fire Nation soldier (a firebender in armour). */
public enum NpcVariant {
	AIR(Element.AIR),
	WATER(Element.WATER),
	FIRE(Element.FIRE),
	EARTH(Element.EARTH),
	SOLDIER(Element.FIRE);

	/** Generated placeholder skins per variant (textures/entity/npc/<id>_<n>.png). */
	public static final int SKINS = 3;

	private final Element element;

	NpcVariant(Element element) {
		this.element = element;
	}

	public Element element() {
		return element;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Entity type id: air_bender, water_bender, fire_bender, earth_bender, fire_nation_soldier. */
	public String entityId() {
		return this == SOLDIER ? "fire_nation_soldier" : id() + "_bender";
	}
}
