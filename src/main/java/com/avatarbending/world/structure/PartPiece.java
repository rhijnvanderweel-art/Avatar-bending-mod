package com.avatarbending.world.structure;

import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.TemplateStructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockIgnoreProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;

import com.avatarbending.AvatarBending;
import com.avatarbending.mixin.StructureTemplateAccess;

/**
 * One part of a {@link PartsStructure}, placed chunk by chunk.
 * <ul>
 * <li>Building: before the template goes in, the ground under its pad (the columns where the template has a block on
 * its ground layer) is filled up to the floor with the local soil and cut down to it, and within {@code blend} blocks
 * around the pad the fill and cut follow a 1:1 slope back to the natural ground. Only natural ground is cut (soil,
 * stone, sand, snow, plants), so a neighbouring part's walls are never carved.</li>
 * <li>Ground: every column of the template moves to the ground of that column ({@link GroundProcessor}).</li>
 * <li>Natural: the template goes in rigidly; under its lowest block of each column the gap down to the ground is
 * filled with the part's fill block.</li>
 * <li>Mound (decision 129): like natural, but the columns of nothing but the fill block (the dunes round Wan Shi Tong's
 * library) shape the ground instead: up to their height deep inside, bent back to the natural ground towards the
 * template's edge.</li>
 * </ul>
 */
public class PartPiece extends TemplateStructurePiece {
	/** How deep under an island the sea is filled at most (deep ocean floors lie about 30 below sea level). */
	private static final int SEA_FILL = 48;
	private final Part.Mode mode;
	private final int ground;
	private final int blend;
	private final BlockState fill;

	PartPiece(StructureTemplateManager templates, Part part, Rotation rotation, BlockPos origin) {
		super(ModStructures.PART_PIECE, 0, templates, part.template(), part.template().toString(), settings(rotation), origin);
		this.mode = part.mode();
		this.ground = part.ground();
		this.blend = part.blend();
		this.fill = part.fill().defaultBlockState();
		this.boundingBox = grown(this.boundingBox);
	}

	public PartPiece(StructureTemplateManager templates, CompoundTag tag) {
		super(ModStructures.PART_PIECE, tag, templates, id -> settings(rotation(tag.getStringOr("Rot", "NONE"))));
		this.mode = mode(tag.getStringOr("Mode", "BUILDING"));
		this.ground = tag.getIntOr("Ground", 0);
		this.blend = tag.getIntOr("Blend", 6);
		Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(tag.getStringOr("Fill", "minecraft:stone")));
		this.fill = block.defaultBlockState();
		this.boundingBox = grown(this.boundingBox);
	}

	private static StructurePlaceSettings settings(Rotation rotation) {
		return new StructurePlaceSettings().setRotation(rotation).setMirror(Mirror.NONE)
				.addProcessor(BlockIgnoreProcessor.STRUCTURE_BLOCK)
				.setLiquidSettings(LiquidSettings.IGNORE_WATERLOGGING)
				.setFinalizeEntities(true);
	}

	private static Rotation rotation(String name) {
		try {
			return Rotation.valueOf(name);
		} catch (IllegalArgumentException e) {
			return Rotation.NONE;
		}
	}

	private static Part.Mode mode(String name) {
		try {
			return Part.Mode.valueOf(name);
		} catch (IllegalArgumentException e) {
			return Part.Mode.BUILDING;
		}
	}

	/** The box covers what the part changes: the slopes around a building, the ground a ground part follows. */
	private BoundingBox grown(BoundingBox box) {
		return switch (mode) {
			case BUILDING -> box.inflatedBy(blend, blend, blend);
			case GROUND -> box.inflatedBy(0, 24, 0);
			case NATURAL, MOUND -> new BoundingBox(box.minX(), box.minY() - 24, box.minZ(), box.maxX(), box.maxY(), box.maxZ());
			case SEA -> new BoundingBox(box.minX(), box.minY() - SEA_FILL, box.minZ(), box.maxX(), box.maxY(), box.maxZ());
			case SEABED -> box;
		};
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		super.addAdditionalSaveData(context, tag);
		tag.putString("Rot", this.placeSettings.getRotation().name());
		tag.putString("Mode", mode.name());
		tag.putInt("Ground", ground);
		tag.putInt("Blend", blend);
		tag.putString("Fill", BuiltInRegistries.BLOCK.getKey(fill.getBlock()).toString());
	}

	@Override
	protected void handleDataMarker(String markerId, BlockPos position, ServerLevelAccessor level, RandomSource random, BoundingBox chunkBB) {
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structureManager, ChunkGenerator generator, RandomSource random,
			BoundingBox chunkBB, ChunkPos chunkPos, BlockPos referencePos) {
		this.placeSettings.setBoundingBox(chunkBB);
		// in the sea (an island's quay, a wreck) bars, chests and stairs fill with the water around them
		if (mode == Part.Mode.SEA || mode == Part.Mode.SEABED) this.placeSettings.setLiquidSettings(LiquidSettings.APPLY_WATERLOGGING);
		switch (mode) {
			case BUILDING -> {
				shapeGround(level, chunkBB);
				this.template.placeInWorld(level, this.templatePosition, referencePos, this.placeSettings, random, 2);
			}
			case NATURAL, SEA -> {
				this.template.placeInWorld(level, this.templatePosition, referencePos, this.placeSettings, random, 2);
				fillUnder(level, chunkBB);
			}
			case MOUND -> {
				// the natural ground is read before the template goes in (its skin would hide it)
				Mound m = measureMound(level, chunkBB);
				this.template.placeInWorld(level, this.templatePosition, referencePos, this.placeSettings, random, 2);
				fillUnder(level, chunkBB);
				shapeMound(level, m);
			}
			case SEABED -> this.template.placeInWorld(level, this.templatePosition, referencePos, this.placeSettings, random, 2);
			case GROUND -> {
				StructurePlaceSettings settings = this.placeSettings.copy().addProcessor(new GroundProcessor(ground));
				this.template.placeInWorld(level, this.templatePosition, referencePos, settings, random, 2);
			}
		}
	}

	// ------------------------------------------------------------------ the template's footprint

	/**
	 * Per template column (local x, z): the lowest layer with a block (or -1), and for buildings the distance to the
	 * nearest pad column on a grid grown by {@code blend} on every side.
	 */
	private record Footprint(int sizeX, int sizeZ, int[] lowest, int margin, float[] distance) {
		int lowest(int lx, int lz) {
			if (lx < 0 || lz < 0 || lx >= sizeX || lz >= sizeZ) return -1;
			return lowest[lx * sizeZ + lz];
		}

		/** Distance from the pad, or +infinity outside the grown grid. */
		float distance(int lx, int lz) {
			int gx = lx + margin, gz = lz + margin, w = sizeZ + 2 * margin;
			if (gx < 0 || gz < 0 || gx >= sizeX + 2 * margin || gz >= w) return Float.POSITIVE_INFINITY;
			return distance[gx * w + gz];
		}
	}

	private record FootprintKey(StructureTemplate template, int ground, int margin) {
	}

	private static final Map<FootprintKey, Footprint> FOOTPRINTS = new java.util.HashMap<>();

	private Footprint footprint() {
		FootprintKey key = new FootprintKey(template, ground, mode == Part.Mode.BUILDING ? blend : 0);
		synchronized (FOOTPRINTS) {
			Footprint f = FOOTPRINTS.get(key);
			if (f == null) {
				f = computeFootprint(template, ground, key.margin());
				FOOTPRINTS.put(key, f);
			}
			return f;
		}
	}

	private static Footprint computeFootprint(StructureTemplate template, int ground, int margin) {
		int sx = template.getSize().getX(), sz = template.getSize().getZ();
		int[] lowest = new int[sx * sz];
		boolean[] pad = new boolean[sx * sz];
		java.util.Arrays.fill(lowest, -1);
		List<StructureTemplate.Palette> palettes = ((StructureTemplateAccess) template).avatarbending$palettes();
		if (!palettes.isEmpty()) {
			for (StructureTemplate.StructureBlockInfo info : palettes.getFirst().blocks()) {
				BlockPos p = info.pos();
				if (p.getX() < 0 || p.getZ() < 0 || p.getX() >= sx || p.getZ() >= sz || info.state().isAir()) continue;
				if (info.state().is(Blocks.STRUCTURE_VOID)) continue;
				int k = p.getX() * sz + p.getZ();
				if (lowest[k] < 0 || p.getY() < lowest[k]) lowest[k] = p.getY();
				if (p.getY() == ground) pad[k] = true;
			}
		}
		int gw = sx + 2 * margin, gd = sz + 2 * margin;
		float[] distance = new float[gw * gd];
		for (int gx = 0; gx < gw; gx++) {
			for (int gz = 0; gz < gd; gz++) {
				float best = Float.POSITIVE_INFINITY;
				int lx = gx - margin, lz = gz - margin;
				for (int dx = -margin; dx <= margin; dx++) {
					for (int dz = -margin; dz <= margin; dz++) {
						int x = lx + dx, z = lz + dz;
						if (x < 0 || z < 0 || x >= sx || z >= sz || !pad[x * sz + z]) continue;
						float d = (float) Math.sqrt(dx * dx + dz * dz);
						if (d < best) best = d;
					}
				}
				distance[gx * gd + gz] = best;
			}
		}
		return new Footprint(sx, sz, lowest, margin, distance);
	}

	/** The template-local column of a world column. */
	private int[] local(int wx, int wz) {
		BlockPos rel = new BlockPos(wx - templatePosition.getX(), 0, wz - templatePosition.getZ())
				.rotate(Part.inverse(this.placeSettings.getRotation()));
		return new int[] {rel.getX(), rel.getZ()};
	}

	// ------------------------------------------------------------------ building: fill and cut

	private void shapeGround(WorldGenLevel level, BoundingBox chunkBB) {
		Footprint f = footprint();
		int floor = templatePosition.getY() + ground;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int x0 = Math.max(chunkBB.minX(), boundingBox.minX()), x1 = Math.min(chunkBB.maxX(), boundingBox.maxX());
		int z0 = Math.max(chunkBB.minZ(), boundingBox.minZ()), z1 = Math.min(chunkBB.maxZ(), boundingBox.maxZ());
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				int[] l = local(x, z);
				float d = f.distance(l[0], l[1]);
				if (d > blend) continue;
				int allowed = (int) Math.floor(d);
				int top = level.getHeight(surface(level), x, z) - 1;
				int solid = level.getHeight(floor(level), x, z) - 1;
				boolean wet = top > solid;
				int target = Math.max(floor - allowed, Math.min(floor + allowed, top));
				BlockState surface = level.getBlockState(pos.set(x, solid, z));
				BlockState soil = level.getBlockState(pos.set(x, solid - 1, z));
				if (!isNaturalGround(surface)) surface = Blocks.DIRT.defaultBlockState();
				if (!isNaturalGround(soil) || soil.is(BlockTags.LEAVES) || soil.is(BlockTags.LOGS)) soil = Blocks.DIRT.defaultBlockState();
				if (target > solid) {
					// fill up from the solid ground (through water) to the target
					for (int y = solid + 1; y <= target; y++) {
						pos.set(x, y, z);
						BlockState here = level.getBlockState(pos);
						if (!here.isAir() && !here.canBeReplaced() && here.getFluidState().isEmpty()) continue;
						level.setBlock(pos, y == target ? surface : soil, 2);
					}
				} else if (target < top && !wet) {
					// cut the natural ground down to the target, then give it its surface back
					for (int y = top; y > target; y--) {
						pos.set(x, y, z);
						BlockState here = level.getBlockState(pos);
						if (here.isAir() || !isNaturalGround(here)) continue;
						level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
					}
					pos.set(x, target, z);
					if (isNaturalGround(level.getBlockState(pos))) level.setBlock(pos, surface, 2);
				}
				// anything natural standing right above the new ground (plants, snow) would float or be buried: clear it
				pos.set(x, target + 1, z);
				BlockState above = level.getBlockState(pos);
				if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}
	}

	/**
	 * The heightmaps of the natural ground: the worldgen ones while chunks generate, the live ones when a structure is
	 * placed into a finished world ({@code /place structure}, the gameplay test), which has no worldgen heightmaps.
	 */
	static Heightmap.Types surface(LevelReader level) {
		return level instanceof ServerLevel ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
	}

	static Heightmap.Types floor(LevelReader level) {
		return level instanceof ServerLevel ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG;
	}

	/** The spirit wilds' ground and plants (decision 129; the tag is written by tools/gen_structures.py). */
	private static final TagKey<Block> NATURAL_GROUND = TagKey.create(Registries.BLOCK, AvatarBending.id("natural_ground"));

	/**
	 * Natural terrain the shaping may cut or copy: soil, stone, sand, terracotta, gravel, snow, plants, trees. Turf counts
	 * as soil (decision 131: 26.3's {@code #minecraft:dirt} tag lost the grass block, so the shaping laid plain dirt round
	 * the structures in grassland and left turf standing where it cut the ground down).
	 */
	static boolean isNaturalGround(BlockState s) {
		return s.is(NATURAL_GROUND) || com.avatarbending.world.Soil.is(s) || s.is(BlockTags.SAND) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA)
				|| s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.SNOW) || s.is(Blocks.POWDER_SNOW)
				|| s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE) || s.is(Blocks.CALCITE) || s.is(Blocks.SMOOTH_BASALT)
				|| s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || (s.canBeReplaced() && s.getFluidState().isEmpty() && !s.isAir());
	}

	// ------------------------------------------------------------------ natural: fill under

	private void fillUnder(WorldGenLevel level, BoundingBox chunkBB) {
		Footprint f = footprint();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int x0 = Math.max(chunkBB.minX(), boundingBox.minX()), x1 = Math.min(chunkBB.maxX(), boundingBox.maxX());
		int z0 = Math.max(chunkBB.minZ(), boundingBox.minZ()), z1 = Math.min(chunkBB.maxZ(), boundingBox.maxZ());
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				int[] l = local(x, z);
				int lowest = f.lowest(l[0], l[1]);
				if (lowest < 0 || (mode == Part.Mode.MOUND && skin().top(l[0], l[1]) >= 0)) continue;
				int depth = mode == Part.Mode.SEA ? SEA_FILL : 32;
				for (int y = templatePosition.getY() + lowest - 1, n = 0; n < depth && y > level.getMinY(); y--, n++) {
					pos.set(x, y, z);
					BlockState here = level.getBlockState(pos);
					if (!here.isAir() && !here.canBeReplaced() && here.getFluidState().isEmpty()) break;
					level.setBlock(pos, fill, 2);
				}
			}
		}
	}

	// ------------------------------------------------------------------ mound: the skin bent into the land (decision 129)

	/** Per template column: the top layer of its skin (a column of nothing but the fill block), or -1. */
	private record Skin(int sizeX, int sizeZ, int[] top) {
		int top(int lx, int lz) {
			if (lx < 0 || lz < 0 || lx >= sizeX || lz >= sizeZ) return -1;
			return top[lx * sizeZ + lz];
		}
	}

	private record SkinKey(StructureTemplate template, Block fill) {
	}

	private static final Map<SkinKey, Skin> SKINS = new java.util.HashMap<>();

	private Skin skin() {
		SkinKey key = new SkinKey(template, fill.getBlock());
		synchronized (SKINS) {
			return SKINS.computeIfAbsent(key, k -> computeSkin(k.template(), k.fill()));
		}
	}

	private static Skin computeSkin(StructureTemplate template, Block fill) {
		int sx = template.getSize().getX(), sz = template.getSize().getZ();
		int[] top = new int[sx * sz];
		boolean[] other = new boolean[sx * sz];
		java.util.Arrays.fill(top, -1);
		List<StructureTemplate.Palette> palettes = ((StructureTemplateAccess) template).avatarbending$palettes();
		if (!palettes.isEmpty()) {
			for (StructureTemplate.StructureBlockInfo info : palettes.getFirst().blocks()) {
				BlockPos p = info.pos();
				if (p.getX() < 0 || p.getZ() < 0 || p.getX() >= sx || p.getZ() >= sz) continue;
				if (info.state().is(Blocks.STRUCTURE_VOID)) continue;
				int k = p.getX() * sz + p.getZ();
				if (info.state().is(fill)) {
					top[k] = Math.max(top[k], p.getY());
				} else {
					other[k] = true;  // air included: a column the building opens is not skin
				}
			}
		}
		for (int k = 0; k < top.length; k++) {
			if (other[k]) top[k] = -1;
		}
		return new Skin(sx, sz, top);
	}

	/** The natural ground of this chunk's skin columns before the template goes in: its top and its surface block. */
	private record Mound(int x0, int z0, int x1, int z1, int[] top, BlockState[] surface) {
	}

	private Mound measureMound(WorldGenLevel level, BoundingBox chunkBB) {
		int x0 = Math.max(chunkBB.minX(), boundingBox.minX()), x1 = Math.min(chunkBB.maxX(), boundingBox.maxX());
		int z0 = Math.max(chunkBB.minZ(), boundingBox.minZ()), z1 = Math.min(chunkBB.maxZ(), boundingBox.maxZ());
		int w = Math.max(0, x1 - x0 + 1), d = Math.max(0, z1 - z0 + 1);
		int[] top = new int[w * d];
		BlockState[] surface = new BlockState[w * d];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		Skin skin = skin();
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				int[] l = local(x, z);
				int k = (x - x0) * d + (z - z0);
				if (skin.top(l[0], l[1]) < 0) {
					top[k] = Integer.MIN_VALUE;
					continue;
				}
				int y = level.getHeight(floor(level), x, z) - 1;
				top[k] = y;
				surface[k] = level.getBlockState(pos.set(x, y, z));
			}
		}
		return new Mound(x0, z0, x1, z1, top, surface);
	}

	/**
	 * Decision 130: whether the mound's own block tops a column whose skin weighs {@code w} (0 at the template's edge, 1
	 * where the blend ends). Not one sharp line (round 21 changed from sand to turf where w passed 0.45, and the owner saw
	 * the library's sand end in a hard edge): over the whole blend the fill thins out into the land in patches (smooth
	 * noise six blocks across) with a grain of single blocks (a hash) at their rims.
	 */
	private static boolean fillWins(int x, int z, float w) {
		double p = Math.clamp((w - 0.08) / 0.84, 0.0, 1.0);
		p = p * p * (3 - 2 * p);
		double n = 0.7 * com.avatarbending.util.ValueNoise.noise(0x5A4D1E5L, x / 6.0, z / 6.0)
				+ 0.3 * com.avatarbending.util.ValueNoise.hash(0x5A4D1E6L, x, z);
		return n < p;
	}

	/**
	 * Each skin column becomes ground up to a height between the skin's (deep inside the template) and the natural
	 * ground's (at the template's edge), smoothly over {@code blend} blocks: filled with the fill block, or natural ground
	 * cut away; the top is the fill block where the mound has the upper hand, the natural surface block towards the edge,
	 * mixed in patches between ({@link #fillWins}).
	 */
	private void shapeMound(WorldGenLevel level, Mound m) {
		Skin skin = skin();
		int d = m.z1() - m.z0() + 1;
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		for (int x = m.x0(); x <= m.x1(); x++) {
			for (int z = m.z0(); z <= m.z1(); z++) {
				int k = (x - m.x0()) * d + (z - m.z0());
				int nat = m.top()[k];
				if (nat == Integer.MIN_VALUE) continue;
				int[] l = local(x, z);
				int skinTop = templatePosition.getY() + skin.top(l[0], l[1]);
				float edge = Math.min(Math.min(l[0], l[1]), Math.min(skin.sizeX() - 1 - l[0], skin.sizeZ() - 1 - l[1]));
				float s = Math.clamp(edge / Math.max(1f, blend), 0f, 1f);
				float w = s * s * (3f - 2f * s);
				int target = Math.round(nat + (skinTop - nat) * w);
				BlockState natural = m.surface()[k];
				if (natural == null || !isNaturalGround(natural) || natural.is(BlockTags.LEAVES) || natural.is(BlockTags.LOGS)) natural = fill;
				// the skin went in where the template has it: take away what lies above the new ground
				for (int y = Math.max(skinTop, nat + 1); y > target; y--) {
					pos.set(x, y, z);
					BlockState here = level.getBlockState(pos);
					if (here.is(fill.getBlock()) || isNaturalGround(here)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
				}
				for (int y = nat + 1; y < target; y++) level.setBlock(pos.set(x, y, z), fill, 2);
				level.setBlock(pos.set(x, target, z), fillWins(x, z, w) ? fill : natural, 2);
				// a plant left standing on cut ground or buried by the fill would float or show through: clear it
				pos.set(x, target + 1, z);
				BlockState above = level.getBlockState(pos);
				if (!above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
			}
		}
	}
}
