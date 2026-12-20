package com.avatarbending.registry;

import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.equipment.EquipmentAsset;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.level.block.Block;

import com.avatarbending.AvatarBending;
import com.avatarbending.item.ScrollItem;
import com.avatarbending.item.WaterskinItem;
import com.avatarbending.item.WindStaffItem;
import com.avatarbending.sound.ModSounds;

/**
 * The mod's items (waterskin and its {@code avatarbending:water} component, wind staff, the three scrolls, Hama's key,
 * the revenge potion, the benders' blessing, the hidden achievement icon item) and their places in the creative tabs.
 * The extensions register their own items and tab entries through {@link #register} and {@link #addToTab} (decision
 * 138).
 */
public final class ModItems {
	/** Marks a full waterskin (the item model switches on it). */
	public static final DataComponentType<Unit> WATER = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, AvatarBending.id("water"),
			DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());

	/** The waterskin worn on the body: a strap across the chest and the bag at the hip (equipment/waterskin.json). */
	public static final ResourceKey<EquipmentAsset> WATERSKIN_ASSET = ResourceKey.create(EquipmentAssets.ROOT_ID, AvatarBending.id("waterskin"));

	/**
	 * Not obtainable: only used as the icon of the Bending achievements. Its item model picks a texture from the
	 * {@code custom_model_data} string, so each achievement has its own pixel icon.
	 */
	public static final Item ACHIEVEMENT_ICON = register("achievement_icon", Item::new, new Item.Properties());

	public static final Item WATERSKIN = register("waterskin", WaterskinItem::new, new Item.Properties().stacksTo(1)
			.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST).setAsset(WATERSKIN_ASSET)
					.setEquipSound(ModSounds.get("item.waterskin_equip")).setDamageOnHurt(false).build()));

	/**
	 * Worn in the chest-plate slot, where it glides from (decision 121): the vanilla glider component plus a chest
	 * equippable without an asset, so nothing shows on the body (right click puts it on); it only shows as the glider.
	 */
	public static final Item WIND_STAFF = register("wind_staff", WindStaffItem::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)
			.component(DataComponents.GLIDER, Unit.INSTANCE)
			.component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.CHEST).setDamageOnHurt(false)
					.setEquipSound(ModSounds.get("item.staff_equip")).build()));

	public static final Item BLOODBENDING_SCROLL = scroll("bloodbending_scroll", ScrollItem.Kind.BLOODBENDING);
	public static final Item FIREBENDING_SCROLL = scroll("firebending_scroll", ScrollItem.Kind.FIREBENDING);
	public static final Item LIGHTNING_SCROLL = scroll("lightning_scroll", ScrollItem.Kind.LIGHTNING);
	/** Hama drops it when she is defeated; it opens her locked chest (used up). */
	public static final Item HAMAS_KEY = register("hamas_key", Item::new, new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON));
	/** The benders' blessing necklace (decision 115): only by command; carried, it turns aside players' non-bending damage. */
	/** Dropped now and then by a defeated Fire Nation soldier; drunk among the nomads or the warriors it calls a raid. */
	public static final Item FIRE_NATION_REVENGE_POTION = register("fire_nation_revenge_potion", com.avatarbending.item.RevengePotionItem::new,
			new Item.Properties().stacksTo(16).rarity(Rarity.RARE)
					.component(DataComponents.CONSUMABLE, net.minecraft.world.item.component.Consumables.DEFAULT_DRINK));
	public static final Item BENDERS_BLESSING = register("benders_blessing", Item::new, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC));

	private ModItems() {
	}

	private static Item scroll(String name, ScrollItem.Kind kind) {
		return register(name, p -> new ScrollItem(kind, p), new Item.Properties().stacksTo(1).rarity(Rarity.RARE));
	}

	/** Registers an item of the mod (the extensions' items too, decision 138). */
	public static <T extends Item> T register(String name, Function<Item.Properties, T> factory, Item.Properties props) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, AvatarBending.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(props.setId(key)));
	}

	public static void init() {
		WaterskinItem.install();
		addToTab("tools_and_utilities", List.of(WATERSKIN, WIND_STAFF));
		addToTab("ingredients", List.of(BLOODBENDING_SCROLL, FIREBENDING_SCROLL, LIGHTNING_SCROLL, HAMAS_KEY, FIRE_NATION_REVENGE_POTION));
	}

	/** The items of these blocks. */
	public static List<Item> blockItems(Block... blocks) {
		return Arrays.stream(blocks).map(Block::asItem).toList();
	}

	/** Puts the items at the end of one of vanilla's creative tabs (the extensions' items too, decision 138). */
	public static void addToTab(String vanillaTab, List<Item> items) {
		ResourceKey<CreativeModeTab> tab = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace(vanillaTab));
		CreativeModeTabEvents.modifyOutputEvent(tab).register(output -> {
			for (Item item : items) output.accept(new ItemStack(item), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
		});
	}
}
