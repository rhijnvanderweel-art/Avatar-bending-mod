package com.avatarbending.debug;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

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
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.SpiritWorld;

/**
 * A start-up check for CI (only when the environment variable {@code AVATARBENDING_SMOKE_TEST} is set): a dedicated
 * server starts with the mod, which loads every data-pack file (dimension, biome, structures, loot tables,
 * advancements) and the server half of the mod; then this builds the Spirit World island, checks what it can and
 * stops the server. The CI job fails unless the log says "SMOKE TEST PASSED" and shows no mod errors.
 */
public final class SmokeTest {
	private static final List<String> STRUCTURES = List.of("fire_temple", "northern_water_tribe", "hamas_village", "irohs_tea_camp");

	private SmokeTest() {
	}

	public static void register() {
		if (System.getenv("AVATARBENDING_SMOKE_TEST") == null) return;
		AvatarBending.LOGGER.info("Smoke test enabled: the server stops once it has started and been checked");
		ServerLifecycleEvents.SERVER_STARTED.register(server -> server.execute(() -> run(server)));
	}

	private static void run(MinecraftServer server) {
		List<String> problems = new ArrayList<>();
		try {
			check(server, problems);
		} catch (RuntimeException e) {
			AvatarBending.LOGGER.error("Smoke test crashed", e);
			problems.add("crash: " + e);
		}
		if (problems.isEmpty()) {
			AvatarBending.LOGGER.info("SMOKE TEST PASSED");
		} else {
			for (String p : problems) AvatarBending.LOGGER.error("SMOKE TEST PROBLEM: {}", p);
			AvatarBending.LOGGER.error("SMOKE TEST FAILED ({} problems)", problems.size());
		}
		server.halt(false);
	}

	private static void check(MinecraftServer server, List<String> problems) {
		List<String> templates = new ArrayList<>(STRUCTURES);
		templates.add("spirit_island");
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
		for (String name : List.of("chests/fire_temple", "chests/hama_house", "chests/irohs_tea_camp")) {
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
		// where did the island's blocks land? (log the first spirit water and grass found, and a column through the middle)
		int water = 0;
		BlockPos firstWater = null;
		for (BlockPos q : BlockPos.betweenClosed(-20, y - 20, -20, 20, y + 20, 20)) {
			if (spirit.getBlockState(q).is(ModBlocks.SPIRIT_WATER)) {
				if (firstWater == null) firstWater = q.immutable();
				water++;
			}
		}
		AvatarBending.LOGGER.info("Smoke test: {} spirit water blocks, first at {}", water, firstWater);
		StringBuilder column = new StringBuilder();
		for (int dy = -16; dy <= 2; dy++) column.append(dy + y).append('=').append(spirit.getBlockState(new BlockPos(0, y + dy, 0)).getBlock()).append(' ');
		AvatarBending.LOGGER.info("Smoke test: column at 0,0: {}", column);
		// a vanilla block of the template (a birch log of the first tree) and a plain setBlock in this dimension
		AvatarBending.LOGGER.info("Smoke test: tree log at -8,{},-6: {}; sea lantern at -10,{},3: {}", y + 1,
				spirit.getBlockState(new BlockPos(-8, y + 1, -6)).getBlock(), y, spirit.getBlockState(new BlockPos(-10, y, 3)).getBlock());
		BlockPos probe = new BlockPos(40, y, 40);
		boolean set = spirit.setBlock(probe, ModBlocks.SPIRIT_STONE.defaultBlockState(), 3);
		AvatarBending.LOGGER.info("Smoke test: setBlock spirit stone at {}: {} -> {}", probe, set, spirit.getBlockState(probe).getBlock());
		spirit.setBlock(probe, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
		if (!spirit.getBlockState(new BlockPos(0, y, 0)).is(ModBlocks.SPIRIT_WATER)) problems.add("no spirit water in the island's pond");
		if (!spirit.getBlockState(new BlockPos(0, y, 7)).is(ModBlocks.SPIRIT_GRASS)) problems.add("no spirit grass where arrivals stand");
		int fish = spirit.getEntitiesOfClass(SpiritFish.class, new AABB(-16, y - 8, -16, 16, y + 8, 16)).size();
		if (fish != 2) problems.add("expected 2 spirit fish on the island, found " + fish);
		AvatarBending.LOGGER.info("Smoke test: {} structure templates, Spirit World island at y {}, {} spirit fish", templates.size(), y, fish);
	}
}
