package com.avatarbending.spirit.wilds;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.world.entrance.EntranceShaftPiece;
import com.avatarbending.world.feature.SpiritTreeFeature;
import com.avatarbending.world.feature.WildsFormationFeature;
import com.avatarbending.world.structure.PartsStructure;

/**
 * The spirit wilds' world generation types (part of their extension, decision 138): the element entrances' shaft piece
 * (decision 130) and the wilds' two feature types (decisions 129 and 130). The lands, biomes, structures and their
 * placement are data ({@code tools/gen_spirit_wilds.py}, {@code tools/gen_structures.py}).
 */
public final class WildsWorldgen {
	/** The rough shaft under an element entrance's seal, down into the void (decision 130). */
	public static final StructurePieceType ENTRANCE_SHAFT = Registry.register(BuiltInRegistries.STRUCTURE_PIECE,
			AvatarBending.id("entrance_shaft"), (StructurePieceType.ContextlessType) EntranceShaftPiece::new);
	/** The spirit wilds' grown trees (the Elder Grove's giants, the Petal Drifts' blossom trees; decision 129). */
	public static final MapCodec<SpiritTreeFeature> SPIRIT_TREE = Registry.register(BuiltInRegistries.FEATURE_TYPE,
			AvatarBending.id("spirit_tree"), SpiritTreeFeature.CODEC);
	/** The new lands' formations (crystal spires, ink towers, pearl arches, the floating islands' dressing; decision 130). */
	public static final MapCodec<WildsFormationFeature> WILDS_FORMATION = Registry.register(BuiltInRegistries.FEATURE_TYPE,
			AvatarBending.id("wilds_formation"), WildsFormationFeature.CODEC);

	private WildsWorldgen() {
	}

	/** Registers the types (loading the class does it) and digs the entrances' shafts from now on. */
	public static void init() {
		PartsStructure.shaftPieces((x, y, z, worldBottom, element, seed) -> new EntranceShaftPiece(x, y, z, worldBottom, Element.byName(element), seed));
	}
}
