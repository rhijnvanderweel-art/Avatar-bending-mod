package com.avatarbending.world.structure;

import java.util.Locale;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;

/**
 * One template of a {@link PartsStructure}: where its centre lands in the layout ({@code x}, {@code z}, before the
 * structure's random rotation), its own extra rotation, and how it meets the ground ({@link Mode}).
 *
 * @param ground   the template layer that sits at ground level (it replaces the top surface block)
 * @param blend    building: how far around its pad the ground is sloped back to the natural terrain
 * @param maxSlope building: the most the natural ground under it may vary, or the site is skipped
 * @param fill     natural and sea: the block that fills the gap under it down to the ground
 */
public record Part(Identifier template, int x, int z, Rotation rotation, Mode mode, int ground, int blend, int maxSlope, Block fill) {
	public enum Mode {
		/** Rigid, at the median ground height of its footprint; the ground is filled and cut to meet its floor. */
		BUILDING,
		/** Column by column on the ground (paths, walls, gardens). */
		GROUND,
		/** Rigid like a building, nothing cut; the gap under it is filled with {@code fill} (the volcano). */
		NATURAL,
		/**
		 * An island (decision 115): its layer {@code ground} at sea level, the water under it filled with {@code fill} down
		 * to the sea floor; only on open sea.
		 */
		SEA,
		/** Rigid, sunk {@code ground} layers into the median sea floor, water allowed, nothing cut or filled (a wreck). */
		SEABED
	}

	private static final Codec<Mode> MODE_CODEC = Codec.STRING.xmap(s -> Mode.valueOf(s.toUpperCase(Locale.ROOT)),
			m -> m.name().toLowerCase(Locale.ROOT));
	private static final Codec<Rotation> ROTATION_CODEC = Codec.STRING.xmap(Part::rotation, Part::rotationName);

	public static final Codec<Part> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("template").forGetter(Part::template),
			Codec.INT.fieldOf("x").forGetter(Part::x),
			Codec.INT.fieldOf("z").forGetter(Part::z),
			ROTATION_CODEC.optionalFieldOf("rotation", Rotation.NONE).forGetter(Part::rotation),
			MODE_CODEC.fieldOf("mode").forGetter(Part::mode),
			Codec.INT.optionalFieldOf("ground", 0).forGetter(Part::ground),
			Codec.INT.optionalFieldOf("blend", 6).forGetter(Part::blend),
			Codec.INT.optionalFieldOf("max_slope", 6).forGetter(Part::maxSlope),
			BuiltInRegistries.BLOCK.byNameCodec().optionalFieldOf("fill", Blocks.STONE).forGetter(Part::fill)
	).apply(i, Part::new));

	/** Vanilla's names: none, clockwise_90, 180, counterclockwise_90. */
	static Rotation rotation(String name) {
		return switch (name) {
			case "clockwise_90" -> Rotation.CLOCKWISE_90;
			case "180" -> Rotation.CLOCKWISE_180;
			case "counterclockwise_90" -> Rotation.COUNTERCLOCKWISE_90;
			default -> Rotation.NONE;
		};
	}

	static String rotationName(Rotation r) {
		return switch (r) {
			case CLOCKWISE_90 -> "clockwise_90";
			case CLOCKWISE_180 -> "180";
			case COUNTERCLOCKWISE_90 -> "counterclockwise_90";
			default -> "none";
		};
	}

	static Rotation inverse(Rotation r) {
		return switch (r) {
			case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
			case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
			default -> r;
		};
	}
}
