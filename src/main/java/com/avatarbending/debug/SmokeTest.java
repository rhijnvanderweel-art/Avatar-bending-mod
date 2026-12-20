package com.avatarbending.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

import com.avatarbending.AvatarBending;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.SpiritWorld;

/**
 * A start-up check for CI (only when the environment variable {@code AVATARBENDING_SMOKE_TEST} is set): a dedicated
 * server starts with the mod, which loads every data-pack file (dimension, biome, structures, loot tables,
 * advancements) and the server half of the mod; then this places every overworld structure ({@link WorldTest}), builds
 * the Spirit World island, runs the {@link GameplayTest} (NPC fights and every ability) and stops the server. The CI job fails
 * unless the log says "SMOKE TEST PASSED" and shows no mod errors.
 */
public final class SmokeTest {
	private static final List<String> STRUCTURES = List.of("fire_temple", "northern_water_tribe", "hamas_village", "irohs_tea_camp",
			"fire_temple_roku", "air_temple", "kyoshi_island", "fn_wreck");

	private SmokeTest() {
	}

	public static void register() {
		if (System.getenv("AVATARBENDING_SMOKE_TEST") == null) return;
		AvatarBending.LOGGER.info("Smoke test enabled ({}): the server stops once it has started and been checked",
				com.avatarbending.Edition.title());
		ServerLifecycleEvents.SERVER_STARTED.register(server -> server.execute(() -> run(server)));
	}

	private static void run(MinecraftServer server) {
		List<String> problems = new ArrayList<>();
		// decision 138: what this jar registers, for CI's check that nothing of what its edition leaves out is there
		try {
			EditionAudit.write(server, problems);
		} catch (RuntimeException e) {
			AvatarBending.LOGGER.error("Edition audit crashed", e);
			problems.add("edition audit crash: " + e);
		}
		try {
			check(server, problems);
		} catch (RuntimeException e) {
			AvatarBending.LOGGER.error("Smoke test crashed", e);
			problems.add("crash: " + e);
		}
		// every overworld structure placed for real, then Hama's key, Iroh's scroll and the evil meter
		try {
			WorldTest.run(server, problems);
		} catch (RuntimeException e) {
			AvatarBending.LOGGER.error("World test crashed", e);
			problems.add("world test crash: " + e);
		}
		ServerLevel spirit = SpiritWorld.level(server);
		if (spirit == null) {
			finish(server, problems);
			return;
		}
		// then the gameplay test (minutes of game time); it calls back when done
		try {
			new GameplayTest(server, spirit, problems, () -> finish(server, problems)).start();
		} catch (RuntimeException e) {
			AvatarBending.LOGGER.error("Gameplay test crashed", e);
			problems.add("gameplay test crash: " + e);
			finish(server, problems);
		}
	}

	private static void finish(MinecraftServer server, List<String> problems) {
		if (problems.isEmpty()) {
			AvatarBending.LOGGER.info("SMOKE TEST PASSED");
		} else {
			for (String p : problems) AvatarBending.LOGGER.error("SMOKE TEST PROBLEM: {}", p);
			AvatarBending.LOGGER.error("SMOKE TEST FAILED ({} problems)", problems.size());
		}
		server.halt(false);
	}

	private static void check(MinecraftServer server, List<String> problems) {
		// decision 138: settings an earlier jar's defaults had and this one's do not leave the file, the player's own stay
		JsonObject user = JsonParser.parseString("{\"a\": 1, \"b\": {\"c\": 2, \"d\": 3}, \"mine\": 4, \"gone\": {\"e\": 5}}").getAsJsonObject();
		JsonObject seen = JsonParser.parseString("{\"a\": 1, \"b\": {\"c\": 2, \"d\": 3}, \"gone\": {\"e\": 5}}").getAsJsonObject();
		JsonObject now = JsonParser.parseString("{\"a\": 1, \"b\": {\"c\": 2}}").getAsJsonObject();
		int dropped = ConfigTree.dropRetired(user, seen, now);
		if (dropped != 2 || user.has("gone") || user.getAsJsonObject("b").has("d") || !user.has("mine") || !user.has("a")) {
			problems.add("config: retired settings were not taken out right (" + dropped + " taken out, left " + user + ")");
		}
		// the overworld structures' part templates are checked by placing the structures (WorldTest)
		List<String> templates = List.of("spirit_island");
		for (String name : templates) {
			Optional<StructureTemplate> t = server.getStructureTemplateManager().get(AvatarBending.id(name));
			if (t.isEmpty()) problems.add("structure template missing: " + name);
			else if (t.get().getSize().getX() <= 0) problems.add("structure template empty: " + name);
		}
		var structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		for (String name : STRUCTURES) {
			if (structures.get(ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(name))).isEmpty()) {
				problems.add("structure not registered: " + name);
			}
		}
		for (String name : List.of("chests/fire_temple", "chests/hama_house", "chests/irohs_tea_camp", "chests/air_temple", "chests/kyoshi_island",
				"chests/fn_wreck", "chests/fn_wreck_treasure")) {
			LootTable table = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, AvatarBending.id(name)));
			if (table == LootTable.EMPTY) problems.add("loot table missing: " + name);
		}
		for (String name : List.of("choose_your_path", "grand_tour", "beyond_the_veil", "a_fair_trade", "ancient_knowledge")) {
			if (server.getAdvancements().get(AvatarBending.id("bending/" + name)) == null) problems.add("advancement missing: " + name);
		}
		ServerLevel spirit = SpiritWorld.level(server);
		if (spirit == null) {
			problems.add("Spirit World dimension missing");
			return;
		}
		if (!SpiritWorld.ensureIsland(spirit)) {
			problems.add("Spirit World island could not be placed");
			return;
		}
		int y = BendingConfig.get().i("spirit.islandY");
		int water = 0;
		for (BlockPos q : BlockPos.betweenClosed(-20, y - 20, -20, 20, y + 20, 20)) {
			if (spirit.getBlockState(q).is(ModBlocks.SPIRIT_WATER)) water++;
		}
		if (water < 20) problems.add("the island's pond has only " + water + " spirit water blocks");
		if (!spirit.getBlockState(new BlockPos(0, y, 0)).is(ModBlocks.SPIRIT_WATER)) problems.add("no spirit water in the island's pond");
		if (!spirit.getBlockState(new BlockPos(0, y, 7)).is(ModBlocks.SPIRIT_GRASS)) problems.add("no spirit grass where arrivals stand");
		int fish = spirit.getEntitiesOfClass(SpiritFish.class, new AABB(-16, y - 8, -16, 16, y + 8, 16)).size();
		if (fish != 2) problems.add("expected 2 spirit fish on the island, found " + fish);
		AvatarBending.LOGGER.info("Smoke test: {} structure templates, Spirit World island at y {}, {} spirit fish", templates.size(), y, fish);
	}
}
