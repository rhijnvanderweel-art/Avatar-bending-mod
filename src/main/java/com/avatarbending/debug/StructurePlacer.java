package com.avatarbending.debug;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

import com.avatarbending.AvatarBending;
import com.avatarbending.world.structure.PartsStructure;

/**
 * Places one of the mod's structures for real at a chosen spot, whatever the ground there (site checks off), for the
 * tests: the CI world test and the screenshots (decision 128). Unlike {@code /place structure}, which refuses a
 * structure reaching into chunks that are not loaded (the library and Koh's lair are that big), this generates every
 * chunk the structure covers first.
 */
public final class StructurePlacer {
	private StructurePlacer() {
	}

	/** Places {@code avatarbending:<name>} in {@code level} with its start in the chunk of x, z; its box, or null. */
	public static BoundingBox place(MinecraftServer server, ServerLevel level, String name, int x, int z) {
		var registry = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Optional<Holder.Reference<Structure>> holder = registry.get(ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(name)));
		if (holder.isEmpty()) return null;
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		var randomState = level.getChunkSource().randomState();
		PartsStructure.ignoreSiteChecks = true;
		try {
			StructureStart start = holder.get().value().generate(holder.get(), level.dimension(), server.registryAccess(), generator,
					generator.getBiomeSource(), randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED), randomState,
					level.getStructureTemplateManager(), level.getSeed(), new ChunkPos(x >> 4, z >> 4), 0, level, b -> true);
			if (!start.isValid()) return null;
			BoundingBox box = start.getBoundingBox();
			for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
				for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.getChunk(cx, cz);
			}
			for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
				for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
					ChunkPos cp = new ChunkPos(cx, cz);
					start.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
							new BoundingBox(cp.getMinBlockX(), level.getMinY(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxY(), cp.getMaxBlockZ()), cp);
				}
			}
			return box;
		} finally {
			PartsStructure.ignoreSiteChecks = false;
		}
	}
}
