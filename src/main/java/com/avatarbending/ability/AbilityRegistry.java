package com.avatarbending.ability;

import java.util.HashMap;
import java.util.Map;

/** Ability implementations by id. Elements register theirs in their own phase. */
public final class AbilityRegistry {
	private static final Map<String, Ability> ABILITIES = new HashMap<>();

	private AbilityRegistry() {
	}

	public static void register(Ability ability) {
		ABILITIES.put(ability.def().id(), ability);
	}

	public static Ability get(String id) {
		return ABILITIES.get(id);
	}

	public static boolean implemented(String id) {
		return ABILITIES.containsKey(id);
	}
}
