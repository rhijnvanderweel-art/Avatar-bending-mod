package com.avatarbending.world.structure;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import com.avatarbending.AvatarBending;

/** The structure type {@code avatarbending:parts} and its piece type (the mod's four overworld structures use it). */
public final class ModStructures {
	public static final StructureType<PartsStructure> PARTS = Registry.register(BuiltInRegistries.STRUCTURE_TYPE,
			AvatarBending.id("parts"), (StructureType<PartsStructure>) () -> PartsStructure.CODEC);
	public static final StructurePieceType PART_PIECE = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
			AvatarBending.id("part"), (StructurePieceType.StructureTemplateType) PartPiece::new);

	private ModStructures() {
	}

	public static void init() {
	}
}
