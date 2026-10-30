package com.avatarbending.npc;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

import com.avatarbending.AvatarBending;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Registers the NPC benders: one entity type and spawn egg per variant; natural spawns for the hostile ones (rare,
 * overworld, never on Peaceful; element by biome through the biome tags {@code avatarbending:npc_spawns/<variant>})
 * while Hama, Iroh and the Water Tribe only come with their structures; the "Duel" and "Outnumbered" achievements and
 * the evil meter's kill points.
 */
public final class Npcs {
	public static final Map<NpcVariant, EntityType<BenderNpc>> TYPES = new EnumMap<>(NpcVariant.class);
	public static final Map<NpcVariant, Item> EGGS = new EnumMap<>(NpcVariant.class);
	private static final Map<UUID, Deque<Long>> KILLS = new HashMap<>();

	private Npcs() {
	}

	public static void init() {
		for (NpcVariant v : NpcVariant.values()) {
			ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, AvatarBending.id(v.entityId()));
			// the characters and the tribe live in their structures: not monsters for the mob caps, and kept on Peaceful
			MobCategory category = v == NpcVariant.IROH || v.kind() == NpcVariant.Kind.PEACEFUL ? MobCategory.CREATURE : MobCategory.MONSTER;
			EntityType.Builder<BenderNpc> builder = FabricEntityType.Builder.<BenderNpc>createMob((t, level) -> new BenderNpc(t, level, v),
							category, b -> b
									.spawnPlacement(SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
											Monster::checkAnyLightMonsterSpawnRules)
									.defaultAttributes(() -> BenderNpc.createAttributes(v)))
					.sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(8);
			if (v.hostile()) builder = builder.notInPeaceful();
			EntityType<BenderNpc> type = builder.build(key);
			TYPES.put(v, Registry.register(BuiltInRegistries.ENTITY_TYPE, key, type));

			ResourceKey<Item> eggKey = ResourceKey.create(Registries.ITEM, AvatarBending.id(v.entityId() + "_spawn_egg"));
			Item egg = new SpawnEggItem(new Item.Properties().spawnEgg(type).setId(eggKey));
			EGGS.put(v, Registry.register(BuiltInRegistries.ITEM, eggKey, egg));
		}
		ResourceKey<CreativeModeTab> spawnEggs = ResourceKey.create(Registries.CREATIVE_MODE_TAB, Identifier.withDefaultNamespace("spawn_eggs"));
		CreativeModeTabEvents.modifyOutputEvent(spawnEggs).register(output -> {
			for (Item egg : EGGS.values()) output.accept(new ItemStack(egg), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
		});
		registerSpawns();

		ServerLivingEntityEvents.AFTER_DEATH.register((entity, source) -> {
			if (!(source.getEntity() instanceof ServerPlayer p)) return;
			if (entity instanceof BenderNpc npc) {
				defeated(p);
				if (npc.variant() == NpcVariant.SOLDIER) {
					Benders.data(p).addStat(Progression.SOLDIERS_DEFEATED, 1);
					Benders.syncData(p);
				}
			}
			EvilMeter.onKill(p, entity);
		});
	}

	private static void registerSpawns() {
		ConfigTree c = BendingConfig.get();
		for (NpcVariant v : NpcVariant.values()) {
			if (v.resident()) continue; // they live in their structures
			int weight = c.i("npc.spawnWeight." + v.id());
			if (weight <= 0) continue;
			if (v == NpcVariant.SOLDIER) {
				// anywhere in the overworld at a low weight; the Fire Temple spawns its own (an extra fire-lands weight is off by default)
				BiomeModifications.addSpawn(BiomeSelectors.foundInOverworld(), MobCategory.MONSTER, TYPES.get(v), weight, 1, 2);
				int extra = c.i("npc.spawnWeight.soldierFireLands");
				if (extra > 0) BiomeModifications.addSpawn(BiomeSelectors.tag(biomes("fire")), MobCategory.MONSTER, TYPES.get(v), extra, 1, 2);
			} else {
				BiomeModifications.addSpawn(BiomeSelectors.tag(biomes(v.id())), MobCategory.MONSTER, TYPES.get(v), weight, 1, 1);
			}
		}
	}

	private static TagKey<Biome> biomes(String variant) {
		return TagKey.create(Registries.BIOME, AvatarBending.id("npc_spawns/" + variant));
	}

	/** A player defeated a hostile bender: "Duel", and "Outnumbered" for five within a minute. */
	private static void defeated(ServerPlayer p) {
		Achievements.fire(p, Achievements.DEFEAT_BENDER);
		ConfigTree c = BendingConfig.get();
		long now = p.level().getGameTime();
		Deque<Long> kills = KILLS.computeIfAbsent(p.getUUID(), u -> new ArrayDeque<>());
		kills.addLast(now);
		long window = c.l("npc.outnumberedWindowTicks");
		while (!kills.isEmpty() && now - kills.peekFirst() > window) kills.removeFirst();
		if (kills.size() >= c.i("npc.outnumberedCount")) Achievements.fire(p, Achievements.OUTNUMBERED);
	}

	public static void forget(UUID player) {
		KILLS.remove(player);
	}

	public static void clear() {
		KILLS.clear();
	}
}
