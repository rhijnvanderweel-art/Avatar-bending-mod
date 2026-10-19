package com.avatarbending.client.input;

import com.mojang.blaze3d.platform.InputConstants;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import net.minecraft.client.KeyMapping;

import com.avatarbending.AvatarBending;

/** Vanilla key mappings (Controls screen, category "Avatar Bending"). Slot keys are per player, see FightingInput. */
public final class Keys {
	public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(AvatarBending.id("bending"));
	public static KeyMapping FIGHTING_MODE;
	public static KeyMapping SKILL_TREE;
	public static KeyMapping CHOOSE_ELEMENT;

	private Keys() {
	}

	public static void register() {
		FIGHTING_MODE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.fighting_mode", InputConstants.KEY_R, CATEGORY));
		SKILL_TREE = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.skill_tree", InputConstants.KEY_K, CATEGORY));
		CHOOSE_ELEMENT = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.avatarbending.choose_element", InputConstants.KEY_G, CATEGORY));
	}
}
