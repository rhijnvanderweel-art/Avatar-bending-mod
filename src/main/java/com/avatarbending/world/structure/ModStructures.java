package com.avatarbending.world.structure;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import com.avatarbending.AvatarBending;
import com.avatarbending.world.feature.SpiritTreeFeature;

/**
 * The structure type {@code avatarbending:parts} and its piece type (every structure of the mod uses it), the element
 * entrances' shaft piece (decision 130), and the feature types of the spirit wilds (decision 129).
 */
public final class ModStructures {
	public static final StructureType<PartsStructure> PARTS = Registry.register(BuiltInRegistries.STRUCTURE_TYPE,
			AvatarBending.id("parts"), (StructureType<PartsStructure>) () -> PartsStructure.CODEC);
	public static final StructurePieceType PART_PIECE = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
			AvatarBending.id("part"), (StructurePieceType.StructureTemplateType) PartPiece::new);
	/** decision 130: the rough shaft under an element entrance's seal, down into the void. */
	public static final StructurePieceType ENTRANCE_SHAFT = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
			AvatarBending.id("entrance_shaft"), (StructurePieceType.ContextlessType) com.avatarbending.world.entrance.EntranceShaftPiece::new);
	/** decision 129: the spirit wilds' grown trees (the Elder Grove's giants, the Petal Drifts' blossom trees). */
	public static final MapCodec<SpiritTreeFeature> SPIRIT_TREE = Registry.register(BuiltInRegistries.FEATURE_TYPE,
			AvatarBending.id("spirit_tree"), SpiritTreeFeature.CODEC);
	/** decision 130: the new lands' formations (crystal spires, ink towers, pearl arches, the floating islands' dressing). */
	public static final MapCodec<com.avatarbending.world.feature.WildsFormationFeature> WILDS_FORMATION = Registry.register(
			BuiltInRegistries.FEATURE_TYPE, AvatarBending.id("wilds_formation"), com.avatarbending.world.feature.WildsFormationFeature.CODEC);

	private ModStructures() {
	}

	public static void init() {
	}
}
