package com.avatarbending.bender;

import java.util.List;

/**
 * Fighting key binding ids and their default keys. Since decision 115 the keys themselves are vanilla key mappings on
 * the client (Controls screen); {@link BenderData#keys()} only still holds keys chosen before that, which the client
 * moves into the mappings once.
 */
public final class KeyBindings {
	public static final List<String> SLOT_BINDINGS = List.of("slot1", "slot2", "slot3", "slot4", "slot5", "slot6", "slot7");
	/** The two sub-bending slots (decision 115): their own keys, 8 and 9 by default. */
	public static final List<String> SUB_BINDINGS = List.of("sub1", "sub2");
	public static final String SUB_UP = "sub_up";
	public static final String SUB_DOWN = "sub_down";
	public static final String SUB_LEFT = "sub_left";
	public static final String SUB_RIGHT = "sub_right";
	/** Every fighting key, in the order the Controls screen and the Keys tab list them. */
	public static final List<String> FIGHTING_ORDER = List.of("slot1", "slot2", "slot3", "slot4", "slot5", "slot6", "slot7",
			"sub1", "sub2", SUB_UP, SUB_DOWN, SUB_LEFT, SUB_RIGHT);

	private KeyBindings() {
	}

	/** Default key name for a binding (vanilla key names, resolved with InputConstants.getKey on the client). */
	public static String defaultKey(String binding) {
		return switch (binding) {
			case SUB_UP -> "key.keyboard.up";
			case SUB_DOWN -> "key.keyboard.down";
			case SUB_LEFT -> "key.keyboard.left";
			case SUB_RIGHT -> "key.keyboard.right";
			case "sub1" -> "key.keyboard.8";
			case "sub2" -> "key.keyboard.9";
			default -> "key.keyboard." + binding.substring(4);
		};
	}

	/** The form of vanilla's key names ({@code key.keyboard.z}, {@code key.mouse.4}), short. */
	public static boolean validKeyName(String name) {
		return name.length() <= 48 && name.matches("key\\.(keyboard|mouse)\\.[a-z0-9._]+");
	}
}
