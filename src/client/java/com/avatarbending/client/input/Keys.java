package com.avatarbending.client.input;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.KeyBindings;

/**
 * Vanilla key mappings (Controls screen, category "Avatar Bending"): fighting mode, skill tree and element keys, and
 * since decision 115 every fighting key too: ability slots 1-7 and the two sub-bending slots (defaults 1-9), and the
 * sub-element bar's arrow keys. They are saved in options.txt like any vanilla key; the skill tree's Keys tab edits the
 * same mappings. Sharing a key with the vanilla hotbar keys is intended: while fighting, those hotbar keys are drained
 * (see MinecraftMixin) so the held item does not change.
 */
public final class Keys {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(AvatarBending.id("bending"));
	public static KeyMapping FIGHTING_MODE;
	public static KeyMapping SKILL_TREE;
	public static KeyMapping CHOOSE_ELEMENT;
	public static KeyMapping SEISMIC_MENU;
	/** Decision 126: transforms into the Koizilla (for those granted the form). */
	public static KeyMapping KOIZILLA;
	/** The fighting keys by binding id ({@link KeyBindings}), in Controls order. */
	private static final Map<String, KeyMapping> FIGHTING = new LinkedHashMap<>();
	private static boolean migrated;

	private Keys() {
	}

	public static void register() {
		FIGHTING_MODE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.fighting_mode", InputConstants.KEY_R, CATEGORY));
		SKILL_TREE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.skill_tree", InputConstants.KEY_K, CATEGORY));
		CHOOSE_ELEMENT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.choose_element", InputConstants.KEY_G, CATEGORY));
		// decision 115: crouch and press it to choose who earth's seismic sense shows
		SEISMIC_MENU = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.seismic_menu", InputConstants.KEY_UP, CATEGORY));
		// decision 132: the lite jar has no Koizilla, so no key for it in the controls
		if (!com.avatarbending.Edition.lite()) {
			KOIZILLA = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.koizilla", InputConstants.KEY_B, CATEGORY));
		}
		int order = 10;
		for (String binding : KeyBindings.FIGHTING_ORDER) {
			InputConstants.Key key = FightingInput.key(KeyBindings.defaultKey(binding));
			KeyMapping m = new KeyMapping("key.avatarbending." + binding, key.getType(), key.getValue(), CATEGORY, order++);
			FIGHTING.put(binding, KeyMappingHelper.registerKeyMapping(m));
		}
	}

	public static KeyMapping fighting(String binding) {
		return FIGHTING.get(binding);
	}

	public static List<String> fightingBindings() {
		return KeyBindings.FIGHTING_ORDER;
	}

	/** The vanilla key name bound to a fighting key ({@code key.keyboard.1}), or unknown's name when unbound. */
	public static String keyName(String binding) {
		KeyMapping m = FIGHTING.get(binding);
		return m == null ? InputConstants.UNKNOWN.getName() : KeyMappingHelper.getBoundKeyOf(m).getName();
	}

	/** Forgets presses the fighting keys collected (their clicks are only read in the keys scheme). */
	public static void drainFightingClicks() {
		for (KeyMapping m : FIGHTING.values()) {
			while (m.consumeClick()) {
			}
		}
	}

	/** Binds a fighting key (Keys tab) and saves options.txt. */
	public static void bind(String binding, InputConstants.Key key) {
		KeyMapping m = FIGHTING.get(binding);
		if (m == null) return;
		m.setKey(key);
		KeyMapping.resetMapping();
		Minecraft.getInstance().options.save();
	}

	/**
	 * Keys chosen in the old per-player key list (before decision 115 they were saved with the player) move into the
	 * vanilla mappings once, where those are still at their defaults.
	 */
	public static void migrate(BenderData data) {
		if (migrated || data == null) return;
		migrated = true;
		boolean changed = false;
		for (Map.Entry<String, String> e : data.keys().entrySet()) {
			KeyMapping m = FIGHTING.get(e.getKey());
			if (m == null || !m.isDefault() || !KeyBindings.validKeyName(e.getValue())) continue;
			InputConstants.Key key = FightingInput.key(e.getValue());
			if (key == InputConstants.UNKNOWN) continue;
			m.setKey(key);
			changed = true;
		}
		if (changed) {
			KeyMapping.resetMapping();
			Minecraft.getInstance().options.save();
		}
	}
}
