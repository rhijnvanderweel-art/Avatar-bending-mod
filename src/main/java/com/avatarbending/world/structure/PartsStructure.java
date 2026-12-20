package com.avatarbending.world.structure;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.codec.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/**
 * A structure made of several template parts, each placed at its own ground height instead of on one flat platform
 * (decision 101). The layout is turned by a random rotation as a whole; every part then meets the ground its own way
 * ({@link Part.Mode}): buildings get their ground filled and cut to their floor with a slope back to the natural
 * terrain ({@link PartPiece}), ground parts (paths, walls) follow the terrain column by column, natural parts (the
 * volcano) are filled underneath.
 * <p>
 * The site is skipped where the ground does not suit it: a building whose footprint varies by more than its
 * {@code max_slope}, building or natural parts whose ground heights differ by more than the structure's
 * {@code max_slope}, a building standing mostly in water, or (decision 129) one of the structure's {@code avoid_biomes}
 * within {@code avoid_radius} blocks of its middle.
 * <p>
 * Decision 130: a structure with a {@code shaft} also gets the rough shaft under its seal, down through the bedrock, made
 * by the piece maker an extension sets ({@link #shaftPieces}; decision 138).
 */
public final class PartsStructure extends Structure {
	public static final MapCodec<PartsStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
			settingsCodec(i),
			Codec.INT.optionalFieldOf("max_slope", 12).forGetter(s -> s.maxSlope),
			Part.CODEC.listOf().fieldOf("parts").forGetter(s -> s.parts),
			RegistryCodecs.holderSet(Registries.BIOME).optionalFieldOf("avoid_biomes").forGetter(s -> s.avoidBiomes),
			Codec.INT.optionalFieldOf("avoid_radius", 0).forGetter(s -> s.avoidRadius),
			Shaft.CODEC.optionalFieldOf("shaft").forGetter(s -> s.shaft)
	).apply(i, PartsStructure::new));

	/**
	 * Decision 130: a shaft under a seal. {@code x, y, z}: the seal's middle block in the first rigid part's template;
	 * the shaft runs from right under it down to the bottom of the world.
	 */
	public record Shaft(int x, int y, int z, String element) {
		public static final Codec<Shaft> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("x").forGetter(Shaft::x),
				Codec.INT.fieldOf("y").forGetter(Shaft::y),
				Codec.INT.fieldOf("z").forGetter(Shaft::z),
				Codec.STRING.fieldOf("element").forGetter(Shaft::element)
		).apply(i, Shaft::new));
	}

	/** Makes the piece under a seal ({@code x, y, z}: just under its middle; down to {@code worldBottom}). */
	@FunctionalInterface
	public interface ShaftPieces {
		StructurePiece make(int x, int y, int z, int worldBottom, String element, long seed);
	}

	private static ShaftPieces shaftPieces;

	/** Sets who makes the shafts' pieces (an extension, during start-up; decision 138). Without one no shaft is dug. */
	public static void shaftPieces(ShaftPieces maker) {
		shaftPieces = maker;
	}

	/** The gameplay test places structures on whatever ground it has: the site checks are skipped while this is set. */
	public static volatile boolean ignoreSiteChecks;

	private final int maxSlope;
	private final List<Part> parts;
	private final Optional<HolderSet<Biome>> avoidBiomes;
	private final int avoidRadius;
	private final Optional<Shaft> shaft;

	private PartsStructure(StructureSettings settings, int maxSlope, List<Part> parts, Optional<HolderSet<Biome>> avoidBiomes, int avoidRadius,
			Optional<Shaft> shaft) {
		super(settings);
		this.maxSlope = maxSlope;
		this.parts = List.copyOf(parts);
		this.avoidBiomes = avoidBiomes;
		this.avoidRadius = avoidRadius;
		this.shaft = shaft;
	}

	/**
	 * Whether one of the biomes to avoid lies within {@code avoid_radius} of the site (decision 129: the Fog of Lost
	 * Souls round Wan Shi Tong's library or Koh's lair): the middle and three rings of twelve points are looked at.
	 */
	private boolean nearAvoided(GenerationContext context, int x, int y, int z) {
		if (avoidBiomes.isEmpty() || avoidRadius <= 0) return false;
		HolderSet<Biome> avoid = avoidBiomes.get();
		int qy = QuartPos.fromBlock(y);
		if (avoid.contains(context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(x), qy, QuartPos.fromBlock(z)))) return true;
		for (int ring = 1; ring <= 3; ring++) {
			double r = avoidRadius * ring / 3.0;
			for (int k = 0; k < 12; k++) {
				double a = k * Math.PI / 6 + ring * 0.4;
				int px = x + (int) Math.round(Math.cos(a) * r), pz = z + (int) Math.round(Math.sin(a) * r);
				if (avoid.contains(context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(px), qy, QuartPos.fromBlock(pz)))) return true;
			}
		}
		return false;
	}

	private record Placed(Part part, Rotation rotation, BlockPos origin) {
	}

	@Override
	protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
		ChunkPos chunk = context.chunkPos();
		int cx = chunk.getMiddleBlockX();
		int cz = chunk.getMiddleBlockZ();
		Rotation layout = Rotation.getRandom(context.random());
		boolean check = !ignoreSiteChecks;
		List<Placed> rigid = new ArrayList<>();
		List<Placed> ground = new ArrayList<>();
		int lowest = Integer.MAX_VALUE;
		int highest = Integer.MIN_VALUE;
		int centreY = Integer.MIN_VALUE;
		for (Part part : parts) {
			StructureTemplate template = context.structureTemplateManager().getOrCreate(part.template());
			Rotation rotation = layout.getRotated(part.rotation());
			// the part turns around its centre: put that centre on its (turned) layout position
			BlockPos centre = new BlockPos(part.x(), 0, part.z()).rotate(layout);
			BlockPos localCentre = new BlockPos(template.getSize().getX() / 2, 0, template.getSize().getZ() / 2).rotate(rotation);
			int ox = cx + centre.getX() - localCentre.getX();
			int oz = cz + centre.getZ() - localCentre.getZ();
			if (part.mode() == Part.Mode.GROUND) {
				// its height comes later, column by column; its box only needs to be near the ground (set below)
				ground.add(new Placed(part, rotation, new BlockPos(ox, 0, oz)));
				continue;
			}
			BoundingBox box = template.getBoundingBox(new BlockPos(ox, 0, oz), rotation, BlockPos.ZERO, Mirror.NONE);
			Ground g = ground(context, box);
			if (check && part.mode() == Part.Mode.BUILDING && (g.spread > part.maxSlope() || g.wet > 2)) return Optional.empty();
			int base = g.median;
			if (part.mode() == Part.Mode.SEA) {
				// an island needs open sea: nearly all samples under water, the middle at least a little deep
				int sea = context.chunkGenerator().getSeaLevel();
				if (check && (g.wet < 7 || g.centreFloor > sea - 4)) return Optional.empty();
				base = sea;
			} else if (part.mode() == Part.Mode.SEABED) {
				base = g.floorMedian;
			}
			lowest = Math.min(lowest, base);
			highest = Math.max(highest, base);
			if (centreY == Integer.MIN_VALUE) centreY = base;
			rigid.add(new Placed(part, rotation, new BlockPos(ox, base - part.ground(), oz)));
		}
		if (check && !rigid.isEmpty() && highest - lowest > maxSlope) return Optional.empty();
		if (centreY == Integer.MIN_VALUE) {
			centreY = context.chunkGenerator().getFirstOccupiedHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG,
					context.heightAccessor(), context.randomState());
		}
		if (check && nearAvoided(context, cx, centreY, cz)) return Optional.empty();
		var templates = context.structureTemplateManager();
		int groundY = centreY;
		// decision 130: the seal's middle block, where the first rigid part put it; its shaft is carved after the parts
		BlockPos seal = shaft.isPresent() && !rigid.isEmpty()
				? rigid.get(0).origin().offset(new BlockPos(shaft.get().x(), shaft.get().y(), shaft.get().z()).rotate(rigid.get(0).rotation()))
				: null;
		long shaftSeed = context.random().nextLong();
		int worldBottom = context.heightAccessor().getMinY();
		ShaftPieces maker = shaftPieces;
		return Optional.of(new GenerationStub(new BlockPos(cx, centreY, cz), builder -> {
			// buildings and natural parts first: the ground parts then follow the reshaped ground
			for (Placed p : rigid) builder.addPiece(new PartPiece(templates, p.part(), p.rotation(), p.origin()));
			for (Placed p : ground) {
				builder.addPiece(new PartPiece(templates, p.part(), p.rotation(), p.origin().atY(groundY - p.part().ground())));
			}
			if (seal != null && maker != null) {
				builder.addPiece(maker.make(seal.getX(), seal.getY() - 1, seal.getZ(), worldBottom, shaft.get().element(), shaftSeed));
			}
		}));
	}

	/**
	 * Median, spread and wet samples of the natural ground over a footprint (corners, edge middles, centre), and the
	 * median and centre of the sea floor under it (the same as the ground on land).
	 */
	private record Ground(int median, int spread, int wet, int floorMedian, int centreFloor) {
	}

	private static Ground ground(GenerationContext context, BoundingBox box) {
		ChunkGenerator gen = context.chunkGenerator();
		int[] xs = {box.minX(), (box.minX() + box.maxX()) / 2, box.maxX()};
		int[] zs = {box.minZ(), (box.minZ() + box.maxZ()) / 2, box.maxZ()};
		int[] tops = new int[9];
		int[] floors = new int[9];
		int wet = 0;
		int n = 0;
		int centreFloor = 0;
		for (int x : xs) {
			for (int z : zs) {
				int surface = gen.getFirstOccupiedHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
				int floor = gen.getFirstOccupiedHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
				if (surface > floor) wet++;
				if (n == 4) centreFloor = floor;
				floors[n] = floor;
				tops[n++] = surface;
			}
		}
		Arrays.sort(tops);
		Arrays.sort(floors);
		return new Ground(tops[4], tops[8] - tops[0], wet, floors[4], centreFloor);
	}

	@Override
	public StructureType<?> type() {
		return ModStructures.PARTS;
	}
}
