package com.avatarbending.ability;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.avatarbending.ability.AbilityDef.ActivationType;
import com.avatarbending.ability.AbilityDef.BaseInput;
import com.avatarbending.ability.AbilityDef.WaterskinUse;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.SubElement;

/** The catalog of every ability and passive in the spec, in spec order. */
public final class Abilities {
	private static final Map<String, AbilityDef> BY_ID = new LinkedHashMap<>();
	private static final Map<Element, List<AbilityDef>> BY_ELEMENT = new EnumMap<>(Element.class);
	private static final Map<SubElement, List<AbilityDef>> BY_SUB = new EnumMap<>(SubElement.class);
	private static final Map<Element, AbilityDef> PASSIVES = new EnumMap<>(Element.class);
	private static final List<AbilityDef> AVATAR_MOVES = new ArrayList<>();

	// ---------------------------------------------------------------- air
	public static final AbilityDef LIGHT_STEP = passive("air.light_step", Element.AIR);
	public static final AbilityDef GUST = base("air.gust", Element.AIR, 1, ActivationType.TAP, BaseInput.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef VORTEX_BEAM = base("air.vortex_beam", Element.AIR, 2, ActivationType.HOLD, BaseInput.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef AIR_SCOOTER = slot("air.air_scooter", Element.AIR, 3, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef GALE_SLASH = slot("air.gale_slash", Element.AIR, 4, ActivationType.CHARGE, false, WaterskinUse.NONE);
	public static final AbilityDef STOMP_BURST = slot("air.stomp_burst", Element.AIR, 5, ActivationType.CHARGE, false, WaterskinUse.NONE);
	public static final AbilityDef TWISTER = slot("air.twister", Element.AIR, 6, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef WIND_SPHERE = slot("air.wind_sphere", Element.AIR, 7, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef SKY_TEMPEST = slot("air.sky_tempest", Element.AIR, 8, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef TAILWIND = slot("air.tailwind", Element.AIR, 9, ActivationType.TAP, false, WaterskinUse.NONE);
	/** Wind staff weapon mode: not in the skill tree or hotbar; used with the staff in hand (see WindStaffItem). */
	public static final AbilityDef STAFF_SLASH = item("air.staff_slash", Element.AIR);

	// ---------------------------------------------------------------- water
	public static final AbilityDef WATER_BOND = passive("water.water_bond", Element.WATER);
	public static final AbilityDef WATER_SPOUT = register(new AbilityDef("water.water_spout", Element.WATER, null, 1,
			ActivationType.TRIGGER, BaseInput.NONE, true, true, WaterskinUse.NONE));
	public static final AbilityDef TIDE_SHIELD = base("water.tide_shield", Element.WATER, 2, ActivationType.HOLD, BaseInput.HOLD, true, WaterskinUse.REUSABLE);
	public static final AbilityDef WATER_WHIP = slot("water.water_whip", Element.WATER, 3, ActivationType.TOGGLE, true, WaterskinUse.REUSABLE);
	public static final AbilityDef DEEP_FREEZE = slot("water.deep_freeze", Element.WATER, 4, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef CRASHING_WAVE = slot("water.crashing_wave", Element.WATER, 5, ActivationType.CHARGE, true, WaterskinUse.NONE);
	public static final AbilityDef ICEFALL = slot("water.icefall", Element.WATER, 6, ActivationType.TAP, true, WaterskinUse.EMPTIES);
	public static final AbilityDef FROST_BARRAGE = slot("water.frost_barrage", Element.WATER, 7, ActivationType.TOGGLE, true, WaterskinUse.EMPTIES);
	/** Water 8 (decision 115): a charged ball of water bursting out as a high-pressure jet. */
	public static final AbilityDef WATER_CANNON = slot("water.water_cannon", Element.WATER, 8, ActivationType.CHARGE, true, WaterskinUse.REUSABLE);
	public static final AbilityDef PUPPET_MASTER = sub("blood.puppet_master", SubElement.BLOOD, 1, ActivationType.TAP);
	public static final AbilityDef DISARM = sub("blood.disarm", SubElement.BLOOD, 2, ActivationType.TAP);

	// ---------------------------------------------------------------- fire
	public static final AbilityDef EMBER_SKIN = passive("fire.ember_skin", Element.FIRE);
	public static final AbilityDef FIREBALL = base("fire.fireball", Element.FIRE, 1, ActivationType.TAP, BaseInput.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FLAME_STREAM = base("fire.flame_stream", Element.FIRE, 2, ActivationType.HOLD, BaseInput.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef CRESCENT_KICK = slot("fire.crescent_kick", Element.FIRE, 3, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FLAME_GUARD = slot("fire.flame_guard", Element.FIRE, 4, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef RISING_SLASH = slot("fire.rising_slash", Element.FIRE, 5, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FIRE_SLAM = slot("fire.fire_slam", Element.FIRE, 6, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FIRE_DAGGERS = slot("fire.fire_daggers", Element.FIRE, 7, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef INFERNO_BLAST = slot("fire.inferno_blast", Element.FIRE, 8, ActivationType.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef LIGHTNING_STRIKE = sub("lightning.lightning_strike", SubElement.LIGHTNING, 1, ActivationType.CHARGE);
	public static final AbilityDef REDIRECT = sub("lightning.redirect", SubElement.LIGHTNING, 2, ActivationType.TAP);

	// ---------------------------------------------------------------- earth
	public static final AbilityDef GROUNDED = passive("earth.grounded", Element.EARTH);
	public static final AbilityDef STONE_WALL = base("earth.stone_wall", Element.EARTH, 1, ActivationType.HOLD, BaseInput.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef BOULDER_THROW = base("earth.boulder_throw", Element.EARTH, 2, ActivationType.TAP, BaseInput.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef RISING_PILLAR = slot("earth.rising_pillar", Element.EARTH, 3, ActivationType.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef STONE_ARMOR = slot("earth.stone_armor", Element.EARTH, 4, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef STONE_FISTS = slot("earth.stone_fists", Element.EARTH, 5, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef DUST_VEIL = slot("earth.dust_veil", Element.EARTH, 6, ActivationType.TOGGLE, false, WaterskinUse.NONE);
	public static final AbilityDef SKY_CRASH = slot("earth.sky_crash", Element.EARTH, 7, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef EARTH_WAVE = slot("earth.earth_wave", Element.EARTH, 8, ActivationType.TOGGLE, false, WaterskinUse.NONE);

	// ---------------------------------------------------------------- avatar
	public static final AbilityDef AVATAR_STATE = passive("avatar.avatar_state", Element.AVATAR);

	// ---------------------------------------------------------------- Avatar State moves (decision 109)
	// What a fighting slot becomes while the avatar is in the Avatar State (see avatar/AvatarMoves): never in a skill
	// tree, never unlocked one by one; the slot's own ability decides which one.
	public static final AbilityDef SKY_MAELSTROM = avatarMove("air.sky_maelstrom", Element.AIR, ActivationType.TAP);
	public static final AbilityDef GALE_CANNON = avatarMove("air.gale_cannon", Element.AIR, ActivationType.TOGGLE);
	public static final AbilityDef OCEANS_WRATH = avatarMove("water.oceans_wrath", Element.WATER, ActivationType.TAP);
	public static final AbilityDef BLOOD_FRENZY = avatarMove("blood.blood_frenzy", Element.WATER, ActivationType.TAP);
	public static final AbilityDef MOON_CALL = avatarMove("blood.moon_call", Element.WATER, ActivationType.TAP);
	public static final AbilityDef PHOENIX_DIVE = avatarMove("fire.phoenix_dive", Element.FIRE, ActivationType.TOGGLE);
	public static final AbilityDef COMET_FALL = avatarMove("fire.comet_fall", Element.FIRE, ActivationType.TAP);
	public static final AbilityDef SKY_SPLITTER = avatarMove("lightning.sky_splitter", Element.FIRE, ActivationType.TAP);
	public static final AbilityDef TITAN_WALL = avatarMove("earth.titan_wall", Element.EARTH, ActivationType.TAP);
	public static final AbilityDef EARTHEN_MOON = avatarMove("earth.earthen_moon", Element.EARTH, ActivationType.TAP);

	// ---------------------------------------------------------------- elite mode (decision 119)
	// What the fighting hotbar becomes while a bender of the four elements is in elite mode (see elite/EliteMode): in no
	// skill tree, never unlocked one by one, in this order on the elite hotbar.
	private static final Map<Element, List<AbilityDef>> ELITE = new EnumMap<>(Element.class);
	public static final AbilityDef ELITE_TIDE_BUBBLE = elite("water.elite_tide_bubble", Element.WATER, ActivationType.TOGGLE);
	public static final AbilityDef ELITE_RING_TIDE = elite("water.elite_ring_tide", Element.WATER, ActivationType.TAP);
	public static final AbilityDef ELITE_GLACIER_PATH = elite("water.elite_glacier_path", Element.WATER, ActivationType.TAP);
	public static final AbilityDef ELITE_HAILSTORM = elite("water.elite_hailstorm", Element.WATER, ActivationType.TAP);
	public static final AbilityDef ELITE_SKY_LANCE = elite("air.elite_sky_lance", Element.AIR, ActivationType.TAP);
	public static final AbilityDef ELITE_HAND_CANNON = elite("air.elite_hand_cannon", Element.AIR, ActivationType.TAP);
	public static final AbilityDef ELITE_TEMPEST_WALL = elite("air.elite_tempest_wall", Element.AIR, ActivationType.CHARGE);
	public static final AbilityDef ELITE_UNDERTOW_STRIKE = elite("air.elite_undertow_strike", Element.AIR, ActivationType.TAP);
	public static final AbilityDef ELITE_FIRE_GEYSER = elite("fire.elite_fire_geyser", Element.FIRE, ActivationType.TAP);
	public static final AbilityDef ELITE_BOULDER_STORM = elite("earth.elite_boulder_storm", Element.EARTH, ActivationType.TAP);
	public static final AbilityDef ELITE_SPIKE_FIELD = elite("earth.elite_spike_field", Element.EARTH, ActivationType.TAP);
	public static final AbilityDef ELITE_FAIR_DUEL = elite("earth.elite_fair_duel", Element.EARTH, ActivationType.TAP);
	public static final AbilityDef ELITE_CRUSHING_WALLS = elite("earth.elite_crushing_walls", Element.EARTH, ActivationType.TAP);

	private Abilities() {
	}

	/** An elite ability: number 0 like an item ability (always "unlocked"), in no element's list, on its element's elite hotbar. */
	private static AbilityDef elite(String id, Element element, ActivationType activation) {
		AbilityDef def = new AbilityDef(id, element, null, 0, activation, BaseInput.NONE, false, false, WaterskinUse.NONE);
		BY_ID.put(def.id(), def);
		ELITE.computeIfAbsent(element, e -> new ArrayList<>()).add(def);
		return def;
	}

	/** The elite hotbar of an element, in slot order (empty for the avatar). */
	public static List<AbilityDef> eliteOf(Element element) {
		return element == null ? List.of() : Collections.unmodifiableList(ELITE.getOrDefault(element, List.of()));
	}

	public static boolean isElite(AbilityDef def) {
		return def != null && def.element() != null && ELITE.getOrDefault(def.element(), List.of()).contains(def);
	}

	private static AbilityDef passive(String id, Element element) {
		AbilityDef def = register(new AbilityDef(id, element, null, 0, ActivationType.PASSIVE, BaseInput.NONE, true, false, WaterskinUse.NONE));
		PASSIVES.put(element, def);
		return def;
	}

	private static AbilityDef base(String id, Element element, int number, ActivationType activation, BaseInput input,
			boolean needsWater, WaterskinUse waterskin) {
		return register(new AbilityDef(id, element, null, number, activation, input, true, needsWater, waterskin));
	}

	private static AbilityDef slot(String id, Element element, int number, ActivationType activation, boolean needsWater,
			WaterskinUse waterskin) {
		return register(new AbilityDef(id, element, null, number, activation, BaseInput.NONE, false, needsWater, waterskin));
	}

	private static AbilityDef sub(String id, SubElement sub, int number, ActivationType activation) {
		AbilityDef def = register(new AbilityDef(id, sub.parent(), sub, number, activation, BaseInput.NONE, false, false, WaterskinUse.NONE));
		BY_SUB.computeIfAbsent(sub, s -> new ArrayList<>()).add(def);
		return def;
	}

	/** An ability that comes from an item: number 0, never in an element's list, always "unlocked". */
	private static AbilityDef item(String id, Element element) {
		AbilityDef def = new AbilityDef(id, element, null, 0, ActivationType.TAP, BaseInput.NONE, false, false, WaterskinUse.NONE);
		BY_ID.put(def.id(), def);
		return def;
	}

	/** An Avatar State move: number 0 like an item ability (always "unlocked"), in no element's list. */
	private static AbilityDef avatarMove(String id, Element element, ActivationType activation) {
		AbilityDef def = new AbilityDef(id, element, null, 0, activation, BaseInput.NONE, false, false, WaterskinUse.NONE);
		BY_ID.put(def.id(), def);
		AVATAR_MOVES.add(def);
		return def;
	}

	/** Every Avatar State move. */
	public static List<AbilityDef> avatarMoves() {
		return Collections.unmodifiableList(AVATAR_MOVES);
	}

	public static boolean isAvatarMove(AbilityDef def) {
		return def != null && AVATAR_MOVES.contains(def);
	}

	private static AbilityDef register(AbilityDef def) {
		BY_ID.put(def.id(), def);
		if (def.sub() == null && !def.isPassive()) {
			BY_ELEMENT.computeIfAbsent(def.element(), e -> new ArrayList<>()).add(def);
		}
		return def;
	}

	public static AbilityDef byId(String id) {
		return BY_ID.get(id);
	}

	public static Iterable<AbilityDef> all() {
		return Collections.unmodifiableCollection(BY_ID.values());
	}

	/** Numbered abilities of an element in spec order (no passive, no sub-elements). */
	public static List<AbilityDef> ofElement(Element element) {
		return Collections.unmodifiableList(BY_ELEMENT.getOrDefault(element, List.of()));
	}

	public static List<AbilityDef> ofSub(SubElement sub) {
		return Collections.unmodifiableList(BY_SUB.getOrDefault(sub, List.of()));
	}

	public static AbilityDef passiveOf(Element element) {
		return PASSIVES.get(element);
	}

	public static AbilityDef number(Element element, int number) {
		for (AbilityDef def : ofElement(element)) {
			if (def.number() == number) return def;
		}
		return null;
	}

	/** The two base-slot abilities of an element: [tap, hold] (either may be null, e.g. water has no tap). */
	public static AbilityDef[] baseOf(Element element) {
		AbilityDef tap = null, hold = null;
		for (AbilityDef def : ofElement(element)) {
			if (def.baseInput() == BaseInput.TAP) tap = def;
			if (def.baseInput() == BaseInput.HOLD) hold = def;
		}
		return new AbilityDef[] {tap, hold};
	}

	/** Abilities that go in fighting slots 2-7 for a single-element bender (everything not base and not a trigger). */
	public static List<AbilityDef> slotAbilities(Element element) {
		List<AbilityDef> out = new ArrayList<>();
		for (AbilityDef def : ofElement(element)) {
			if (!def.isBase() && def.activation() != ActivationType.TRIGGER) out.add(def);
		}
		return out;
	}

	/**
	 * Avatar slot choices. Slot 1 is the main element (its base abilities); slots 2-7 map to ability numbers 3-8 of
	 * each element, and slot 7 additionally offers Air 9 (Tailwind). Since decision 115 water has an ability 8 (Water Cannon) too.
	 */
	public static List<AbilityDef> avatarOptions(int slot) {
		List<AbilityDef> out = new ArrayList<>();
		if (slot < 2 || slot > 7) return out;
		int number = slot + 1;
		for (Element e : Element.CLASSIC) {
			AbilityDef def = number(e, number);
			if (def != null) out.add(def);
			if (slot == 7 && e == Element.AIR) out.add(number(Element.AIR, 9));
		}
		return out;
	}

	/** Base slot abilities [tap, hold] of a player (avatar: of the main element; [null, null] before it is chosen). */
	public static AbilityDef[] baseFor(BenderData d) {
		Element e = d.mainElement();
		return e == null || e == Element.AVATAR ? new AbilityDef[2] : baseOf(e);
	}

	/** Abilities of the 2-slot sub-element hotbar (empty without a sub-element). */
	public static List<AbilityDef> subAbilitiesFor(BenderData d) {
		for (SubElement s : SubElement.values()) {
			if (d.hasSub(s)) return ofSub(s);
		}
		return List.of();
	}

	/**
	 * Abilities a player may put into fighting slots 2-7: unlocked slot abilities of their element, or for the avatar
	 * the abilities chosen for avatar slots 2-7.
	 */
	public static List<AbilityDef> slottableFor(BenderData d) {
		List<AbilityDef> out = new ArrayList<>();
		if (d.element() == null) return out;
		if (d.element() == Element.AVATAR) {
			for (int slot = 2; slot <= BenderData.SLOTS; slot++) {
				String id = d.avatarChoice(slot);
				AbilityDef def = id == null ? null : byId(id);
				if (def != null) out.add(def);
			}
			return out;
		}
		for (AbilityDef def : slotAbilities(d.element())) {
			if (d.isUnlocked(def.id())) out.add(def);
		}
		return out;
	}

	/** Forces class loading so every static def above is registered. */
	public static void bootstrap() {
	}
}
