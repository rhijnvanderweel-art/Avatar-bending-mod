package com.avatarbending.npc;

import java.util.Locale;

import com.avatarbending.bender.Element;
import com.avatarbending.bender.SubElement;

/**
 * The NPC benders: the hostile family (one per element, plus the Fire Nation soldier in armour), the two characters
 * Hama and Iroh, and the peaceful benders of the Northern Water Tribe.
 */
public enum NpcVariant {
	AIR(Element.AIR, null, Kind.HOSTILE, 3),
	WATER(Element.WATER, null, Kind.HOSTILE, 3),
	FIRE(Element.FIRE, null, Kind.HOSTILE, 3),
	EARTH(Element.EARTH, null, Kind.HOSTILE, 3),
	SOLDIER(Element.FIRE, null, Kind.HOSTILE, 3),
	/** Hama, in her house in Hama's village: water and bloodbending, hostile to every player she notices. */
	HAMA(Element.WATER, SubElement.BLOOD, Kind.CHARACTER, 1),
	/** Iroh, at his tea camp: fire and lightning; talks, or fights a player whose evil meter is high. */
	IROH(Element.FIRE, SubElement.LIGHTNING, Kind.CHARACTER, 1),
	/** The benders of the Northern Water Tribe: peaceful until someone attacks one of them. */
	TRIBE(Element.WATER, null, Kind.PEACEFUL, 3),
	/** The Air Nomads of the air temples (decision 115): peaceful airbenders who stand together when attacked. */
	AIR_NOMAD(Element.AIR, null, Kind.PEACEFUL, 3),
	/**
	 * The Kyoshi Warriors of Kyoshi Island (decision 115): neutral, and no benders: they fight with their war fans (an
	 * iron blade in hand), close in, and stand together when one of them is attacked.
	 */
	KYOSHI_WARRIOR(Element.EARTH, null, Kind.PEACEFUL, 3);

	public enum Kind {
		/** Hunts players it notices; despawns like any monster. */
		HOSTILE,
		/** A named character living in a structure: never despawns, stays near home. */
		CHARACTER,
		/** Fights back only when attacked; never despawns, stays near home. */
		PEACEFUL
	}

	/** The most skins any variant has (textures/entity/npc/<id>_<n>.png). */
	public static final int MAX_SKINS = 3;

	private final Element element;
	private final SubElement sub;
	private final Kind kind;
	private final int skins;

	NpcVariant(Element element, SubElement sub, Kind kind, int skins) {
		this.element = element;
		this.sub = sub;
		this.kind = kind;
		this.skins = skins;
	}

	public Element element() {
		return element;
	}

	/** The sub-element this bender knows (Hama: blood, Iroh: lightning), or null. */
	public SubElement sub() {
		return sub;
	}

	public Kind kind() {
		return kind;
	}

	public boolean hostile() {
		return kind == Kind.HOSTILE;
	}

	/** Lives at one place (its home) and never despawns: the characters and the peaceful tribe. */
	public boolean resident() {
		return kind != Kind.HOSTILE;
	}

	public int skins() {
		return skins;
	}

	/** False for the Kyoshi Warriors, who fight hand to hand instead of bending. */
	public boolean bends() {
		return this != KYOSHI_WARRIOR;
	}

	/** Uses the slim player model (3-pixel arms). */
	public boolean slim() {
		return this == HAMA || this == KYOSHI_WARRIOR;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Entity type id: air_bender, ..., fire_nation_soldier, hama, iroh, water_tribe_bender, air_nomad, kyoshi_warrior. */
	public String entityId() {
		return switch (this) {
			case SOLDIER -> "fire_nation_soldier";
			case HAMA, IROH, AIR_NOMAD, KYOSHI_WARRIOR -> id();
			case TRIBE -> "water_tribe_bender";
			default -> id() + "_bender";
		};
	}
}
