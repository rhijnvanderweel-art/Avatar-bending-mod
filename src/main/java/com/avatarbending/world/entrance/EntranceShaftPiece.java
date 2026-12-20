package com.avatarbending.world.entrance;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.stones.ElementStones;
import com.avatarbending.spirit.wilds.WildsWorldgen;

/**
 * The shaft under an element entrance's seal (decision 130), down through the bedrock into the void: the way into the
 * spirit wilds. Its shape is {@link ShaftShape}; this piece carves it chunk by chunk and dresses it:
 * <ul>
 * <li>the wall is passage stone (unbreakable: the only way in is through the seal), its inner layer broken up with
 * the element's own stones (magma and gilded blackstone for fire, packed ice, prismarine and sea lanterns for water,
 * moss and jade for earth, calcite, diorite and pearl froglights for air);</li>
 * <li>rings of glowing rune stones every few blocks, and right under the seal;</li>
 * <li>the element's crystals growing out of the walls, glow lichen, glow berry vines hanging off the overhangs;</li>
 * <li>near the bottom of the world many more crystals and runes, a glow from below like the light at the end.</li>
 * </ul>
 * Nothing is ever put in the 3 x 3 column under the seal: a fall is never stopped. The shaft goes through the world's
 * last layer of bedrock too (decision 131), and nobody can break any of it ({@link Entrances#protects}).
 */
public class EntranceShaftPiece extends StructurePiece {
	private final int cx, cz, top, bottom;
	private final Element element;
	private final long seed;
	/** The shape, made once: its layers are worked out when first asked for, then kept for every chunk and query. */
	private volatile ShaftShape shape;

	public EntranceShaftPiece(int cx, int top, int cz, int bottom, Element element, long seed) {
		super(WildsWorldgen.ENTRANCE_SHAFT, 0, box(cx, top, cz, bottom));
		this.cx = cx;
		this.cz = cz;
		this.top = top;
		this.bottom = bottom;
		this.element = element;
		this.seed = seed;
		setOrientation(null);
	}

	public EntranceShaftPiece(CompoundTag tag) {
		super(WildsWorldgen.ENTRANCE_SHAFT, tag);
		this.cx = tag.getIntOr("CX", 0);
		this.cz = tag.getIntOr("CZ", 0);
		this.top = tag.getIntOr("Top", 0);
		this.bottom = tag.getIntOr("Bottom", 0);
		this.element = Element.byName(tag.getStringOr("Element", "fire"));
		this.seed = tag.getLongOr("Seed", 0L);
		setOrientation(null);
	}

	private static BoundingBox box(int cx, int top, int cz, int bottom) {
		int h = ShaftShape.halfWidth();
		return new BoundingBox(cx - h, bottom, cz - h, cx + h, top, cz + h);
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putInt("CX", cx);
		tag.putInt("CZ", cz);
		tag.putInt("Top", top);
		tag.putInt("Bottom", bottom);
		tag.putString("Element", element.id());
		tag.putLong("Seed", seed);
	}

	public ShaftShape shape() {
		ShaftShape s = shape;
		if (s == null) shape = s = new ShaftShape(cx, cz, top, bottom, seed, BendingConfig.get().section("entrances"));
		return s;
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
			BoundingBox chunkBox, ChunkPos chunk, BlockPos pivot) {
		ConfigTree.Section c = BendingConfig.get().section("entrances");
		ShaftShape shape = shape();
		int x0 = Math.max(chunkBox.minX(), boundingBox.minX()), x1 = Math.min(chunkBox.maxX(), boundingBox.maxX());
		int z0 = Math.max(chunkBox.minZ(), boundingBox.minZ()), z1 = Math.min(chunkBox.maxZ(), boundingBox.maxZ());
		// vanilla hands structures each chunk only from one above the world's bottom (ChunkGenerator.getWritableArea): the
		// shaft carves that last layer too, or a floor of bedrock closes it (round 22's shafts did, decision 131)
		int floor = chunkBox.minY() == level.getMinY() + 1 ? level.getMinY() : chunkBox.minY();
		int y0 = Math.max(floor, bottom), y1 = Math.min(chunkBox.maxY(), top);
		if (x0 > x1 || z0 > z1 || y0 > y1) return;
		BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
		BlockState stone = ElementStones.PASSAGE_STONE.defaultBlockState();
		BlockState air = Blocks.AIR.defaultBlockState();
		int band = Math.max(3, c.i("runeBandSpacing"));
		int glowZone = c.i("bottomGlowDepth");
		// first the rock and the air
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				for (int y = y0; y <= y1; y++) {
					int kind = shape.kind(x, y, z);
					if (kind == ShaftShape.OUTSIDE) continue;
					at.set(x, y, z);
					BlockState s = switch (kind) {
						case ShaftShape.OPEN -> air;
						case ShaftShape.SKIN -> skin(shape, x, y, z, band, glowZone, c);
						default -> stone;
					};
					level.setBlock(at, s, Block.UPDATE_CLIENTS);
				}
			}
		}
		// then the lights growing on it: crystals, lichen, vines (never in the falling column)
		for (int x = x0; x <= x1; x++) {
			for (int z = z0; z <= z1; z++) {
				if (shape.freeColumn(x, z)) continue;
				for (int y = y0; y <= y1; y++) {
					if (top - y < c.i("shaftCollar") || shape.kind(x, y, z) != ShaftShape.OPEN) continue;
					decorate(level, shape, at, x, y, z, glowZone, c);
				}
			}
		}
	}

	/** The inner layer of the wall: rune rings, the element's stones, passage stone. */
	private BlockState skin(ShaftShape shape, int x, int y, int z, int band, int glowZone, ConfigTree.Section c) {
		int depth = top - y;
		boolean low = y < bottom + glowZone;
		if (depth == 1 || depth % band == band / 2 || (low && (y - bottom) % 3 == 0)) return ElementStones.rune(element).defaultBlockState();
		double h = shape.hash(x, y, z, 1);
		if (h < c.d("runeChance")) return ElementStones.rune(element).defaultBlockState();
		if (h < c.d("runeChance") + c.d("accentChance")) return accent(shape.hash(x, y, z, 2));
		return ElementStones.PASSAGE_STONE.defaultBlockState();
	}

	/** The element's own stones in the wall (one in eight of them a light). */
	private BlockState accent(double h) {
		return switch (element) {
			case FIRE -> (h < 0.45 ? Blocks.MAGMA_BLOCK : h < 0.8 ? Blocks.BLACKSTONE : Blocks.GILDED_BLACKSTONE).defaultBlockState();
			case WATER -> (h < 0.45 ? Blocks.PACKED_ICE : h < 0.875 ? Blocks.PRISMARINE : Blocks.SEA_LANTERN).defaultBlockState();
			case EARTH -> (h < 0.5 ? Blocks.MOSS_BLOCK : h < 0.875 ? Blocks.MOSSY_COBBLESTONE : Blocks.DEEPSLATE_EMERALD_ORE).defaultBlockState();
			default -> (h < 0.55 ? Blocks.CALCITE : h < 0.875 ? Blocks.DIORITE : Blocks.PEARLESCENT_FROGLIGHT).defaultBlockState();
		};
	}

	/** An open block next to the wall may hold a crystal, glow lichen, or the top of a hanging vine. */
	private void decorate(WorldGenLevel level, ShaftShape shape, BlockPos.MutableBlockPos at, int x, int y, int z, int glowZone,
			ConfigTree.Section c) {
		Direction wall = null;
		for (Direction d : WALL_ORDER) {
			int k = shape.kind(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
			if (k == ShaftShape.SKIN || k == ShaftShape.SHELL) {
				wall = d;
				break;
			}
		}
		if (wall == null) return;
		boolean low = y < bottom + glowZone;
		double h = shape.hash(x, y, z, 3);
		double crystal = c.d("crystalChance") * (low ? 4 : 1);
		at.set(x, y, z);
		if (h < crystal) {
			level.setBlock(at, ElementStones.crystal(element).defaultBlockState().setValue(AmethystClusterBlock.FACING, wall.getOpposite()),
					Block.UPDATE_CLIENTS);
			return;
		}
		if (wall == Direction.UP && element != Element.FIRE && h < crystal + c.d("vineChance") * (element == Element.EARTH ? 2 : 1)) {
			vine(level, shape, at, x, y, z, 1 + (int) (shape.hash(x, y, z, 4) * 4));
			return;
		}
		if (element != Element.FIRE && h < crystal + c.d("vineChance") * 2 + c.d("lichenChance")) {
			level.setBlock(at, Blocks.GLOW_LICHEN.defaultBlockState().setValue(MultifaceBlock.getFaceProperty(wall), true), Block.UPDATE_CLIENTS);
		}
	}

	private static final Direction[] WALL_ORDER = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

	/** Glow berry vines hanging from an overhang: down through open blocks only, ending in a grown head. */
	private void vine(WorldGenLevel level, ShaftShape shape, BlockPos.MutableBlockPos at, int x, int y, int z, int length) {
		int n = 0;
		while (n < length && y - n >= bottom && !shape.freeColumn(x, z) && shape.kind(x, y - n, z) == ShaftShape.OPEN) n++;
		if (n == 0) return;
		BlockState plant = Blocks.CAVE_VINES_PLANT.defaultBlockState().setValue(CaveVines.BERRIES, true);
		BlockState head = Blocks.CAVE_VINES.defaultBlockState().setValue(CaveVines.BERRIES, true);
		Property<?> age = head.getBlock().getStateDefinition().getProperty("age");
		if (age instanceof IntegerProperty ip) {
			try {
				head = head.setValue(ip, 25); // fully grown: it does not creep on down the shaft
			} catch (IllegalArgumentException ignored) {
				// another maximum: the vine just keeps its age
			}
		}
		for (int i = 0; i < n; i++) {
			at.set(x, y - i, z);
			level.setBlock(at, i == n - 1 ? head : plant, Block.UPDATE_CLIENTS);
		}
	}
}
