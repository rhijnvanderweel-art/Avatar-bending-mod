package com.avatarbending.registry;

import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

import com.avatarbending.AvatarBending;

public final class ModItems {
	/**
	 * Not obtainable: only used as the icon of the Bending achievements. Its item model picks a texture from the
	 * {@code custom_model_data} string, so each achievement has its own pixel icon.
	 */
	public static final Item ACHIEVEMENT_ICON = register("achievement_icon", Item::new, new Item.Properties());

	private ModItems() {
	}

	private static <T extends Item> T register(String name, Function<Item.Properties, T> factory, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, AvatarBending.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
	}

	public static void init() {
	}
}
