package com.avatarbending.stones;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.bender.Element;

import static com.avatarbending.registry.ModBlocks.register;
import static com.avatarbending.registry.ModBlocks.sacred;

/**
 * The element stones (decision 130): each element's glowing glyph, its rune stones and crystal clusters, and the dark
 * passage stone, all unbreakable. The element entrances of the spirit wilds are lined with them, and the trials of the
 * Avatar (decision 135) build their rooms from them, so they are a library of both extensions (decision 138): a jar
 * holds them while it holds either.
 */
public final class ElementStones {
	/** An element's glowing symbol: in each entrance's ceiling right over its seal, over the trials' gates. */
	public static final Block FIRE_GLYPH = register("fire_glyph", p -> new ElementLightBlock(Element.FIRE, 0.4f, p), glow(MapColor.FIRE, 12));
	public static final Block WATER_GLYPH = register("water_glyph", p -> new ElementLightBlock(Element.WATER, 0.4f, p), glow(MapColor.WATER, 12));
	public static final Block EARTH_GLYPH = register("earth_glyph", p -> new ElementLightBlock(Element.EARTH, 0.4f, p), glow(MapColor.EMERALD, 12));
	public static final Block AIR_GLYPH = register("air_glyph", p -> new ElementLightBlock(Element.AIR, 0.4f, p), glow(MapColor.GOLD, 12));
	/** Rune stones: round the glyphs, in rings down the entrance shafts' walls, in the trials' rooms. */
	public static final Block FIRE_RUNE = register("fire_rune", p -> new ElementLightBlock(Element.FIRE, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block WATER_RUNE = register("water_rune", p -> new ElementLightBlock(Element.WATER, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block EARTH_RUNE = register("earth_rune", p -> new ElementLightBlock(Element.EARTH, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block AIR_RUNE = register("air_rune", p -> new ElementLightBlock(Element.AIR, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	/** Crystal clusters growing out of the entrance shafts' walls and the trials' rooms. */
	public static final Block FIRE_CRYSTAL = register("fire_crystal", p -> new ElementCrystalBlock(Element.FIRE, p), crystal(MapColor.FIRE));
	public static final Block WATER_CRYSTAL = register("water_crystal", p -> new ElementCrystalBlock(Element.WATER, p), crystal(MapColor.WATER));
	public static final Block EARTH_CRYSTAL = register("earth_crystal", p -> new ElementCrystalBlock(Element.EARTH, p), crystal(MapColor.EMERALD));
	public static final Block AIR_CRYSTAL = register("air_crystal", p -> new ElementCrystalBlock(Element.AIR, p), crystal(MapColor.GOLD));
	/** The dark unbreakable rock lining the entrance shafts (the only way down is through the seal) and the trials' rooms. */
	public static final Block PASSAGE_STONE = register("passage_stone", Block::new, sacred().mapColor(MapColor.DEEPSLATE).sound(SoundType.DEEPSLATE));

	public static Block glyph(Element e) {
		return switch (e) {
			case FIRE -> FIRE_GLYPH;
			case WATER -> WATER_GLYPH;
			case EARTH -> EARTH_GLYPH;
			default -> AIR_GLYPH;
		};
	}

	public static Block rune(Element e) {
		return switch (e) {
			case FIRE -> FIRE_RUNE;
			case WATER -> WATER_RUNE;
			case EARTH -> EARTH_RUNE;
			default -> AIR_RUNE;
		};
	}

	public static Block crystal(Element e) {
		return switch (e) {
			case FIRE -> FIRE_CRYSTAL;
			case WATER -> WATER_CRYSTAL;
			case EARTH -> EARTH_CRYSTAL;
			default -> AIR_CRYSTAL;
		};
	}

	private ElementStones() {
	}

	/** Registers the stones (loading the class is enough; both extensions call it). */
	public static void init() {
	}

	/** decision 130: a glowing element stone (a glyph, a rune stone). */
	private static BlockBehaviour.Properties glow(MapColor color, int light) {
		return sacred().mapColor(color).sound(SoundType.STONE).lightLevel(s -> light).isValidSpawn((s, l, p, t) -> false);
	}

	/** decision 130: a crystal cluster in a wall: unbreakable, glowing, not a full block. */
	private static BlockBehaviour.Properties crystal(MapColor color) {
		return sacred().mapColor(color).sound(SoundType.AMETHYST_CLUSTER).noOcclusion().forceSolidOn().lightLevel(s -> 10)
				.isValidSpawn((s, l, p, t) -> false);
	}
}
