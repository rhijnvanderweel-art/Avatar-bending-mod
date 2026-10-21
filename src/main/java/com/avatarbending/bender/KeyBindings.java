package com.avatarbending.bender;

import java.util.List;
import java.util.Set;

/** Per-player key binding ids (stored in {@link BenderData#keys()}) and their defaults. */
public final class KeyBindings {
	public static final List<String> SLOT_BINDINGS = List.of("slot1", "slot2", "slot3", "slot4", "slot5", "slot6", "slot7");
	public static final String SUB_UP = "sub_up";
	public static final String SUB_DOWN = "sub_down";
	public static final String SUB_LEFT = "sub_left";
	public static final String SUB_RIGHT = "sub_right";
	public static final Set<String> KEY_BINDINGS = Set.of("slot1", "slot2", "slot3", "slot4", "slot5", "slot6", "slot7",
			SUB_UP, SUB_DOWN, SUB_LEFT, SUB_RIGHT);

	private KeyBindings() {
	}

	/** Default key name for a binding (vanilla key names, resolved with InputConstants.getKey on the client). */
	public static String defaultKey(String binding) {
		return switch (binding) {
			case SUB_UP -> "key.keyboard.up";
			case SUB_DOWN -> "key.keyboard.down";
			case SUB_LEFT -> "key.keyboard.left";
			case SUB_RIGHT -> "key.keyboard.right";
			default -> "key.keyboard." + binding.substring(4);
		};
	}

	/** The form of vanilla's key names ({@code key.keyboard.z}, {@code key.mouse.4}), short. */
	public static boolean validKeyName(String name) {
		return name.length() <= 48 && name.matches("key\\.(keyboard|mouse)\\.[a-z0-9._]+");
	}

	public static String keyOf(BenderData d, String binding) {
		return d.keys().getOrDefault(binding, defaultKey(binding));
	}
}
