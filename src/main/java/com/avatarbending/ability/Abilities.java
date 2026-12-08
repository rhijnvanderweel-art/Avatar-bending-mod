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
	private static final List<AbilityDef> KOI_MOVES = new ArrayList<>();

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
	/** Wind staff weapon mode: not in the skill tree or hotbar; used with the staff in hand (see WindStaffItem). */
	public static final AbilityDef STAFF_SLASH = item("air.staff_slash", Element.AIR);

	// ---------------------------------------------------------------- water
	public static final AbilityDef WATER_BOND = passive("water.water_bond", Element.WATER);
	/**
	 * Decision 135: Water Spout comes with the element, like its passive (double jump in deep water): it has no number,
	 * needs no exp and has no hotbar slot, so it no longer counts as water's first ability.
	 */
	public static final AbilityDef WATER_SPOUT = free("water.water_spout", Element.WATER, true, WaterskinUse.NONE);
	/** Decision 135: water's first ability, the base slot's toggle (Water Whip and Tide Shield swapped places). */
	public static final AbilityDef WATER_WHIP = base("water.water_whip", Element.WATER, 1, ActivationType.TOGGLE, BaseInput.TAP, true, WaterskinUse.REUSABLE);
	public static final AbilityDef TIDE_SHIELD = slot("water.tide_shield", Element.WATER, 2, ActivationType.HOLD, true, WaterskinUse.REUSABLE);
	public static final AbilityDef DEEP_FREEZE = slot("water.deep_freeze", Element.WATER, 3, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef CRASHING_WAVE = slot("water.crashing_wave", Element.WATER, 4, ActivationType.CHARGE, true, WaterskinUse.NONE);
	public static final AbilityDef ICEFALL = slot("water.icefall", Element.WATER, 5, ActivationType.TAP, true, WaterskinUse.EMPTIES);
	public static final AbilityDef FROST_BARRAGE = slot("water.frost_barrage", Element.WATER, 6, ActivationType.TOGGLE, true, WaterskinUse.EMPTIES);
	/** Water's last ability (decision 115; number 8 until decision 135): a charged ball of water bursting out as a jet. */
	public static final AbilityDef WATER_CANNON = slot("water.water_cannon", Element.WATER, 7, ActivationType.CHARGE, true, WaterskinUse.REUSABLE);
	public static final AbilityDef PUPPET_MASTER = sub("blood.puppet_master", SubElement.BLOOD, 1, ActivationType.TAP);
	public static final AbilityDef DISARM = sub("blood.disarm", SubElement.BLOOD, 2, ActivationType.TAP);

	// ---------------------------------------------------------------- fire
	public static final AbilityDef EMBER_SKIN = passive("fire.ember_skin", Element.FIRE);
	public static final AbilityDef FIREBALL = base("fire.fireball", Element.FIRE, 1, ActivationType.TAP, BaseInput.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FLAME_STREAM = base("fire.flame_stream", Element.FIRE, 2, ActivationType.HOLD, BaseInput.HOLD, false, WaterskinUse.NONE);
	// decision 128: Fire Jet replaced Crescent Kick (saved layouts move over, see RENAMED)
	public static final AbilityDef FIRE_JET = slot("fire.fire_jet", Element.FIRE, 3, ActivationType.HOLD, false, WaterskinUse.NONE);
	public static final AbilityDef FLAME_GUARD = slot("fire.flame_guard", Element.FIRE, 4, ActivationType.TAP, false, WaterskinUse.NONE);
	public static final AbilityDef FIRE_BOW = slot("fire.fire_bow", Element.FIRE, 5, ActivationType.TOGGLE, false, WaterskinUse.NONE);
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
	/** Decision 131: Earth Lift took Sky Crash's slot (earth 6): lift a piece of ground or a whole tree, carry it, drop it. */
	public static final AbilityDef EARTH_LIFT = slot("earth.earth_lift", Element.EARTH, 7, ActivationType.HOLD, false, WaterskinUse.NONE);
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

	// Koizilla (decision 126): the four moves of the ocean spirit's giant form. Like the Avatar State's moves they are in
	// no element's list and always "unlocked"; only someone in the form can start them (ability/koizilla/Koizilla).
	public static final AbilityDef KOI_FISTS = koiMove("koizilla.fists", ActivationType.TOGGLE);
	public static final AbilityDef KOI_WRATH = koiMove("koizilla.oceans_wrath", ActivationType.TAP);
	public static final AbilityDef KOI_DOMAIN = koiMove("koizilla.domain", ActivationType.TAP);
	public static final AbilityDef KOI_SPIKES = koiMove("koizilla.ice_spikes", ActivationType.TAP);
	// decision 128: the water form, the whirlpool and the spirit's regeneration
	public static final AbilityDef KOI_WATER = koiMove("koizilla.water_form", ActivationType.TOGGLE);
	public static final AbilityDef KOI_WHIRLPOOL = koiMove("koizilla.whirlpool", ActivationType.TAP);
	public static final AbilityDef KOI_REGEN = koiMove("koizilla.spirit_regeneration", ActivationType.TAP);

	private Abilities() {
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

	/**
	 * An ability that comes with its element (decision 135): started by its own trigger (a double jump), never by a slot;
	 * number 0, no exp needed.
	 */
	private static AbilityDef free(String id, Element element, boolean needsWater, WaterskinUse waterskin) {
		return register(new AbilityDef(id, element, null, 0, ActivationType.TRIGGER, BaseInput.NONE, true, needsWater, waterskin));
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

	/** A move of the Koizilla form (decision 126): number 0 (always "unlocked"), in no element's list. */
	private static AbilityDef koiMove(String id, ActivationType activation) {
		AbilityDef def = new AbilityDef(id, Element.WATER, null, 0, activation, BaseInput.NONE, false, false, WaterskinUse.NONE);
		BY_ID.put(def.id(), def);
		KOI_MOVES.add(def);
		return def;
	}

	/** The Koizilla's moves in slot order: fists, Ocean's Wrath, the domain, ice spikes, water form, whirlpool, regeneration. */
	public static List<AbilityDef> koizillaMoves() {
		return Collections.unmodifiableList(KOI_MOVES);
	}

	public static boolean isKoizillaMove(AbilityDef def) {
		return def != null && KOI_MOVES.contains(def);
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

	/** Old id, new id: abilities replaced by a new one under a new id (saved layouts and unlocks move over). */
	private static final String[][] RENAMED = {{"fire.rising_slash", "fire.fire_bow"}, {"fire.crescent_kick", "fire.fire_jet"},
			{"earth.sky_crash", "earth.earth_lift"}};

	/**
	 * The current id for an id from a save: a replaced ability's successor (decision 121: Rising Slash became Fire Bow;
	 * decision 128: Crescent Kick became Fire Jet; decision 131: Sky Crash became Earth Lift).
	 */
	public static String current(String id) {
		for (String[] r : RENAMED) {
			if (r[0].equals(id)) return r[1];
		}
		return id;
	}

	public static Iterable<AbilityDef> all() {
		return Collections.unmodifiableCollection(BY_ID.values());
	}

	/** Abilities of an element in tree order (no passive, no sub-elements): its free abilities, then numbers 1 up. */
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

	/** The abilities that come with an element (decision 135: Water Spout), unlocked with it. */
	public static List<AbilityDef> freeOf(Element element) {
		List<AbilityDef> out = new ArrayList<>();
		for (AbilityDef def : ofElement(element)) {
			if (def.isFree()) out.add(def);
		}
		return out;
	}

	/** The two base-slot abilities of an element: [tap, hold] (either may be null: water has only its whip, a tap). */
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
	 * Avatar slot choices. Slot 1 is the main element (its base abilities); slots 2-7 take each element's six slot
	 * abilities in order (numbers 3-8 of air, fire and earth; since decision 135 water's 2-7, Tide Shield first). (Air 9,
	 * Tailwind, was removed in decision 121.)
	 */
	public static List<AbilityDef> avatarOptions(int slot) {
		List<AbilityDef> out = new ArrayList<>();
		if (slot < 2 || slot > 7) return out;
		for (Element e : Element.CLASSIC) {
			List<AbilityDef> own = slotAbilities(e);
			if (slot - 2 < own.size()) out.add(own.get(slot - 2));
		}
		return out;
	}

	/** The avatar slot (2-7) a slot ability can be chosen for, or -1 (base, free and sub-element abilities). */
	public static int avatarSlotOf(AbilityDef def) {
		if (def == null || def.isSub()) return -1;
		int k = slotAbilities(def.element()).indexOf(def);
		return k < 0 ? -1 : k + 2;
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
