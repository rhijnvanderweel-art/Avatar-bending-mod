package com.avatarbending.debug;

import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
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
 * chunk the structure covers first. Like world generation it hands the structure each chunk from one above the world's
 * bottom ({@code ChunkGenerator.getWritableArea}; decision 131: placing down to the bottom hid the bedrock that real worlds
 * left under the entrance shafts), and it records the structure in its chunks as world generation does, so what looks
 * structures up (the entrances' and the library's protections) finds it.
 */
public final class StructurePlacer {
	private StructurePlacer() {
	}

	/** A chunk's position packed as world generation packs it in structure references (x low, z high). */
	private static long pack(int cx, int cz) {
		return (cx & 0xFFFFFFFFL) | (cz & 0xFFFFFFFFL) << 32;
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
							new BoundingBox(cp.getMinBlockX(), level.getMinY() + 1, cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxY(), cp.getMaxBlockZ()), cp);
				}
			}
			// recorded as world generation records it: the start in its own chunk, a reference to it in every chunk it covers
			Structure structure = holder.get().value();
			int sx = start.getChunkPos().getMinBlockX() >> 4, sz = start.getChunkPos().getMinBlockZ() >> 4;
			ChunkAccess home = level.getChunk(sx, sz);
			home.setStartForStructure(structure, start);
			home.markUnsaved();
			long reference = pack(sx, sz);
			for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
				for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
					ChunkAccess chunk = level.getChunk(cx, cz);
					chunk.addReferenceForStructure(structure, reference);
					chunk.markUnsaved();
				}
			}
			return box;
		} finally {
			PartsStructure.ignoreSiteChecks = false;
		}
	}
}
