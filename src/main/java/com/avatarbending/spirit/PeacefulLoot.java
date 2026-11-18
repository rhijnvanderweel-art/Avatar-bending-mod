package com.avatarbending.spirit;

import java.util.Set;

import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.functions.SetPotionFunction;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModPotions;

/**
 * The Potion of Peaceful in the game's own shipwrecks (decision 128): their supply and treasure chests sometimes hold
 * one ({@code fogOfLostSouls.shipwreckPotionChance}). The mod's own seaside chests (Hama's village, Kyoshi Island, the
 * Fire Nation wreck, the Water Tribe's houses) have it in their loot tables ({@code tools/gen_structures.py}).
 */
public final class PeacefulLoot {
	private static final Set<ResourceKey<LootTable>> SHIPWRECKS = Set.of(
			ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/shipwreck_supply")),
			ResourceKey.create(Registries.LOOT_TABLE, Identifier.withDefaultNamespace("chests/shipwreck_treasure")));

	private PeacefulLoot() {
	}

	public static void register() {
		if (com.avatarbending.Edition.lite()) return; // decision 132: no Potion of Peaceful in the lite jar
		LootTableEvents.MODIFY.register((key, builder, source, registries) -> {
			if (!source.isBuiltin() || !SHIPWRECKS.contains(key)) return;
			float chance = BendingConfig.get().f("fogOfLostSouls.shipwreckPotionChance");
			// one roll (a pool's default), and only now and then
			builder.withPool(LootPool.lootPool().when(LootItemRandomChanceCondition.randomChance(chance))
					.add(LootItem.lootTableItem(Items.POTION).apply(SetPotionFunction.setPotion(ModPotions.PEACEFUL))));
		});
	}
}
