package com.avatarbending.spirit.wilds;

import java.util.Set;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.block.DoorMarkerBlock;
import com.avatarbending.block.EntranceSealBlock;
import com.avatarbending.block.KohLairBlock;
import com.avatarbending.block.LibraryChestBlock;
import com.avatarbending.block.LibraryGuardianBlock;
import com.avatarbending.block.MoonLotusBlock;
import com.avatarbending.block.PrismCrystalBlock;
import com.avatarbending.block.SpiritPlantBlock;
import com.avatarbending.registry.ModItems;

import static com.avatarbending.registry.ModBlocks.register;
import static com.avatarbending.registry.ModBlocks.sacred;

/**
 * The blocks of the spirit wilds, the spirit world under the bedrock (decision 128): its ground, stone, plants, Wan Shi
 * Tong's library, Koh's lair and the seals of the element entrances (decision 130; their glyphs, runes, crystals and
 * passage stone are {@link com.avatarbending.stones.ElementStones}). Most are ordinary survival blocks that drop
 * themselves and are in the creative tabs; the markers, the library's seal and chests and the seals are sacred. Part of
 * the spirit wilds' extension (decision 138): {@link #init()} loads the class, which registers them.
 */
public final class WildsBlocks {
	// ------------------------------------------------------------------ the spirit wilds (decision 128)
	// The spirit world under the overworld's bedrock: its plains, the Fog of Lost Souls, the dunes round Wan Shi Tong's
	// library and Koh's lair. Unlike the sacred blocks these are ordinary survival blocks: each drops itself
	// (loot_table/blocks) and its tool mines it fast (the minecraft:mineable tags); stone drops only to a pickaxe.
	public static final Block SPIRIT_TURF = register("spirit_turf", Block::new, wild(0.6f, 0.6f).mapColor(MapColor.COLOR_CYAN).sound(SoundType.GRASS));
	public static final Block SPIRIT_LOAM = register("spirit_loam", Block::new,
			wild(0.5f, 0.5f).mapColor(MapColor.TERRACOTTA_PURPLE).sound(SoundType.GRAVEL));
	/** The main stone of the spirit wilds. */
	public static final Block WILD_STONE = register("wild_stone", Block::new, rock(1.5f).mapColor(MapColor.COLOR_LIGHT_GRAY).sound(SoundType.STONE));
	public static final Block WILD_STONE_BRICKS = register("wild_stone_bricks", Block::new,
			rock(1.5f).mapColor(MapColor.COLOR_LIGHT_GRAY).sound(SoundType.DEEPSLATE_BRICKS));
	public static final Block CHISELED_WILD_STONE = register("chiseled_wild_stone", Block::new,
			rock(1.5f).mapColor(MapColor.COLOR_LIGHT_GRAY).sound(SoundType.DEEPSLATE_BRICKS));
	/** The floor of the Fog of Lost Souls. */
	public static final Block ASHEN_STONE = register("ashen_stone", Block::new,
			rock(1.5f).mapColor(MapColor.TERRACOTTA_LIGHT_GRAY).sound(SoundType.TUFF));
	public static final Block SOUL_ASH = register("soul_ash", Block::new, wild(0.5f, 0.5f).mapColor(MapColor.COLOR_LIGHT_GRAY).sound(SoundType.SAND));
	/** The ridged stone of the fog valley's curled horns; it lies along an axis like a log. */
	public static final Block HORN_STONE = register("horn_stone", RotatedPillarBlock::new,
			rock(2f).mapColor(MapColor.TERRACOTTA_BROWN).sound(SoundType.BASALT));
	public static final Block SPIRIT_SAND = register("spirit_sand", Block::new, wild(0.5f, 0.5f).mapColor(MapColor.SAND).sound(SoundType.SAND));
	public static final Block LIBRARY_SANDSTONE = register("library_sandstone", Block::new, rock(1.5f).mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block LIBRARY_BRICKS = register("library_bricks", Block::new, rock(1.5f).mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block LIBRARY_CARVED = register("library_carved", Block::new, rock(1.5f).mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block LIBRARY_TILES = register("library_tiles", Block::new, rock(1.5f).mapColor(MapColor.COLOR_CYAN).sound(SoundType.STONE));
	public static final Block LIBRARY_PILLAR = register("library_pillar", RotatedPillarBlock::new,
			rock(1.5f).mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block LIBRARY_GOLD = register("library_gold", Block::new, rock(2f).mapColor(MapColor.GOLD).sound(SoundType.METAL));
	public static final Block LIBRARY_DARK_WOOD = register("library_dark_wood", Block::new,
			wild(2f, 3f).mapColor(MapColor.COLOR_BROWN).sound(SoundType.WOOD));
	public static final Block LIBRARY_BOOKSHELF = register("library_bookshelf", Block::new,
			wild(1.5f, 1.5f).mapColor(MapColor.COLOR_BROWN).sound(SoundType.WOOD));
	/** The library's green lamp. */
	public static final Block LIBRARY_LAMP = register("library_lamp", Block::new,
			wild(1f, 1f).mapColor(MapColor.COLOR_LIGHT_GREEN).sound(SoundType.GLASS).lightLevel(s -> 14));
	public static final Block KOH_STONE = register("koh_stone", Block::new, rock(2f).mapColor(MapColor.DEEPSLATE).sound(SoundType.DEEPSLATE));
	/** The bark of the dead tree in Koh's lair; it lies along an axis like a log. */
	public static final Block KOH_BARK = register("koh_bark", RotatedPillarBlock::new,
			wild(2f, 2f).mapColor(MapColor.TERRACOTTA_GRAY).sound(SoundType.WOOD));
	public static final Block KOH_ROOTS = register("koh_roots", Block::new, wild(2f, 2f).mapColor(MapColor.TERRACOTTA_GRAY).sound(SoundType.WOOD));
	// the markers the library and the lair leave for the game (decision 128): invisible, open, indestructible
	public static final Block LIBRARY_ENTRANCE = register("library_entrance", DoorMarkerBlock::new, marker());
	public static final Block LIBRARY_DOME_ENTRANCE = register("library_dome_entrance", DoorMarkerBlock::new, marker());
	public static final Block LIBRARY_GUARDIAN = register("library_guardian", LibraryGuardianBlock::new, marker());
	public static final Block KOH_LAIR_CENTER = register("koh_lair_center", KohLairBlock::new, marker());
	/** One of the library's four treasure chests as the structure leaves it: it becomes a filled chest at once. */
	public static final Block LIBRARY_CHEST = register("library_chest", LibraryChestBlock::new,
			sacred().mapColor(MapColor.COLOR_BROWN).sound(SoundType.WOOD).noOcclusion());
	/** Wan Shi Tong's seal: glowing glyph stone that closes the library's openings while its treasure is out. */
	public static final Block LIBRARY_SEAL = register("library_seal", Block::new,
			sacred().mapColor(MapColor.GOLD).sound(SoundType.STONE).lightLevel(s -> 9).isValidSpawn((s, l, p, t) -> false));
	public static final BlockEntityType<com.avatarbending.spirit.library.LibraryBlockEntity> LIBRARY_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, AvatarBending.id("library"),
			new BlockEntityType<>(com.avatarbending.spirit.library.LibraryBlockEntity::new, Set.of(LIBRARY_GUARDIAN)));
	public static final BlockEntityType<com.avatarbending.spirit.library.LibraryChestBlockEntity> LIBRARY_CHEST_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, AvatarBending.id("library_chest"),
			new BlockEntityType<>(com.avatarbending.spirit.library.LibraryChestBlockEntity::new, Set.of(LIBRARY_CHEST)));
	public static final BlockEntityType<com.avatarbending.spirit.koh.KohLairBlockEntity> KOH_LAIR_ENTITY = Registry.register(
			BuiltInRegistries.BLOCK_ENTITY_TYPE, AvatarBending.id("koh_lair"),
			new BlockEntityType<>(com.avatarbending.spirit.koh.KohLairBlockEntity::new, Set.of(KOH_LAIR_CENTER)));
	public static final Block PALE_MOSS = register("pale_moss", Block::new, wild(0.2f, 0.2f).mapColor(MapColor.TERRACOTTA_WHITE).sound(SoundType.MOSS));
	public static final Block SPIRIT_LILY = register("spirit_lily", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.GRASS).lightLevel(s -> 8));
	public static final Block GHOST_GRASS = register("ghost_grass", SpiritPlantBlock::new, plant().mapColor(MapColor.PLANT).sound(SoundType.GRASS));
	public static final Block WISP_CAP = register("wisp_cap", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_CYAN).sound(SoundType.GRASS).lightLevel(s -> 10));
	public static final Block SOUL_REED = register("soul_reed", SpiritPlantBlock::new, plant().mapColor(MapColor.COLOR_LIGHT_GRAY).sound(SoundType.GRASS));
	// decision 129: the new lands of the spirit wilds: the Lantern Marsh, the Elder Grove and the Petal Drifts
	public static final Block SPIRIT_MUD = register("spirit_mud", Block::new, wild(0.5f, 0.5f).mapColor(MapColor.COLOR_CYAN).sound(SoundType.MUD));
	public static final Block BLOSSOM_TURF = register("blossom_turf", Block::new, wild(0.6f, 0.6f).mapColor(MapColor.COLOR_PINK).sound(SoundType.GRASS));
	public static final Block ELDER_LOG = register("elder_log", RotatedPillarBlock::new,
			wild(2f, 2f).mapColor(MapColor.TERRACOTTA_CYAN).sound(SoundType.WOOD));
	public static final Block ELDER_LEAVES = register("elder_leaves", Block::new,
			wild(0.2f, 0.2f).mapColor(MapColor.COLOR_CYAN).sound(SoundType.AZALEA_LEAVES).noOcclusion().lightLevel(s -> 6)
					.isValidSpawn((s, l, p, t) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final Block BLOSSOM_LEAVES = register("blossom_leaves", Block::new,
			wild(0.2f, 0.2f).mapColor(MapColor.COLOR_PINK).sound(SoundType.CHERRY_LEAVES).noOcclusion().lightLevel(s -> 3)
					.isValidSpawn((s, l, p, t) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final Block ELDER_VINE = register("elder_vine", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_CYAN).sound(SoundType.CAVE_VINES).lightLevel(s -> 7));
	public static final Block LANTERN_REED = register("lantern_reed", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_YELLOW).sound(SoundType.GRASS).lightLevel(s -> 11));
	public static final Block MOON_LOTUS = register("moon_lotus", MoonLotusBlock::new,
			wild(0f, 0f).noOcclusion().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.LILY_PAD).lightLevel(s -> 9));

	// decision 130: the spirit wilds' five new lands. The Still Mirror:
	public static final Block PEARL_SAND = register("pearl_sand", Block::new, wild(0.5f, 0.5f).mapColor(MapColor.QUARTZ).sound(SoundType.SAND));
	public static final Block PEARL_STONE = register("pearl_stone", Block::new, rock(1.5f).mapColor(MapColor.QUARTZ).sound(SoundType.CALCITE));
	// the Drifting Isles' undersides
	public static final Block SKYSTONE = register("skystone", Block::new, rock(1.5f).mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.STONE));
	// the Prism Garden
	public static final Block PRISM_CRYSTAL = register("prism_crystal", PrismCrystalBlock::new,
			wild(1.2f, 1.2f).mapColor(MapColor.COLOR_PINK).sound(SoundType.AMETHYST).noOcclusion().lightLevel(s -> 7)
					.isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
					.isViewBlocking((s, l, p, a) -> false));
	public static final Block OPAL_GROUND = register("opal_ground", Block::new, wild(0.8f, 0.8f).mapColor(MapColor.TERRACOTTA_WHITE).sound(SoundType.CALCITE));
	public static final Block PRISM_BLOOM = register("prism_bloom", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_PINK).sound(SoundType.SMALL_AMETHYST_BUD).lightLevel(s -> 7));
	// the Glowcap Hollows
	public static final Block GLOWCAP_STEM = register("glowcap_stem", RotatedPillarBlock::new,
			wild(1.5f, 1.5f).mapColor(MapColor.TERRACOTTA_LIGHT_BLUE).sound(SoundType.STEM).lightLevel(s -> 4));
	public static final Block GLOWCAP_CAP = register("glowcap_cap", Block::new,
			wild(0.4f, 0.4f).mapColor(MapColor.COLOR_CYAN).sound(SoundType.WART_BLOCK).lightLevel(s -> 13));
	public static final Block GLOWCAP_GILLS = register("glowcap_gills", Block::new,
			wild(0.4f, 0.4f).mapColor(MapColor.COLOR_PURPLE).sound(SoundType.WART_BLOCK).lightLevel(s -> 7));
	public static final Block SPORE_MOSS = register("spore_moss", Block::new,
			wild(0.6f, 0.6f).mapColor(MapColor.COLOR_BLUE).sound(SoundType.MOSS).lightLevel(s -> 3));
	// the Ink-Wash Vale
	public static final Block PAPER_TURF = register("paper_turf", Block::new, wild(0.6f, 0.6f).mapColor(MapColor.SNOW).sound(SoundType.GRASS));
	public static final Block INK_STONE = register("ink_stone", Block::new, rock(1.5f).mapColor(MapColor.COLOR_BLACK).sound(SoundType.DEEPSLATE));
	public static final Block INK_WOOD = register("ink_wood", RotatedPillarBlock::new, wild(2f, 2f).mapColor(MapColor.COLOR_BLACK).sound(SoundType.WOOD));
	public static final Block INK_NEEDLES = register("ink_needles", Block::new,
			wild(0.2f, 0.2f).mapColor(MapColor.COLOR_GRAY).sound(SoundType.AZALEA_LEAVES).noOcclusion()
					.isValidSpawn((s, l, p, t) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final Block VERMILION_LILY = register("vermilion_lily", SpiritPlantBlock::new,
			plant().mapColor(MapColor.COLOR_RED).sound(SoundType.GRASS).lightLevel(s -> 2));

	// ------------------------------------------------------------------ the element entrances (decision 130)
	/** The four seals: the 3 x 3 floor of an entrance's well, opened by a bender of their element looking up. */
	public static final Block FIRE_SEAL = register("fire_seal", p -> new EntranceSealBlock(Element.FIRE, p), seal(MapColor.NETHER));
	public static final Block WATER_SEAL = register("water_seal", p -> new EntranceSealBlock(Element.WATER, p), seal(MapColor.ICE));
	public static final Block EARTH_SEAL = register("earth_seal", p -> new EntranceSealBlock(Element.EARTH, p), seal(MapColor.COLOR_GREEN));
	public static final Block AIR_SEAL = register("air_seal", p -> new EntranceSealBlock(Element.AIR, p), seal(MapColor.SAND));


	public static Block seal(Element e) {
		return switch (e) {
			case FIRE -> FIRE_SEAL;
			case WATER -> WATER_SEAL;
			case EARTH -> EARTH_SEAL;
			default -> AIR_SEAL;
		};
	}

	private WildsBlocks() {
	}

	/**
	 * Registers the blocks (loading the class does it) and puts the ordinary survival ones in the creative tabs (decision
	 * 128: unlike the sacred ones they are in the tabs).
	 */
	public static void init() {
		ModItems.addToTab("natural_blocks", ModItems.blockItems(SPIRIT_TURF, SPIRIT_LOAM, WILD_STONE, ASHEN_STONE,
				SOUL_ASH, HORN_STONE, SPIRIT_SAND, KOH_STONE, KOH_BARK, KOH_ROOTS,
				PALE_MOSS, SPIRIT_LILY, GHOST_GRASS, WISP_CAP, SOUL_REED,
				SPIRIT_MUD, BLOSSOM_TURF, ELDER_LOG, ELDER_LEAVES, BLOSSOM_LEAVES,
				ELDER_VINE, LANTERN_REED, MOON_LOTUS,
				// decision 130: the new lands
				PEARL_SAND, SKYSTONE, OPAL_GROUND, PRISM_CRYSTAL, PRISM_BLOOM,
				GLOWCAP_STEM, GLOWCAP_CAP, GLOWCAP_GILLS, SPORE_MOSS, PAPER_TURF,
				INK_STONE, INK_WOOD, INK_NEEDLES, VERMILION_LILY));
		ModItems.addToTab("building_blocks", ModItems.blockItems(WILD_STONE_BRICKS, CHISELED_WILD_STONE, LIBRARY_SANDSTONE,
				LIBRARY_BRICKS, LIBRARY_CARVED, LIBRARY_TILES, LIBRARY_PILLAR, LIBRARY_GOLD,
				LIBRARY_DARK_WOOD, PEARL_STONE));
		ModItems.addToTab("functional_blocks", ModItems.blockItems(LIBRARY_BOOKSHELF, LIBRARY_LAMP));
	}

	/** decision 130: an entrance's seal: unbreakable, see-through for neighbours (it is drawn away when open), never spawned on. */
	private static BlockBehaviour.Properties seal(MapColor color) {
		return sacred().mapColor(color).sound(SoundType.STONE).noOcclusion()
				.lightLevel(s -> s.getValue(EntranceSealBlock.OPEN) ? 0 : 3).isValidSpawn((s, l, p, t) -> false)
				.isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false);
	}

	/** A structure's marker (decision 128): unbreakable, nothing to bump into, never spawned on, no drops. */
	private static BlockBehaviour.Properties marker() {
		return sacred().noCollision().noOcclusion().isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false)
				.isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false);
	}

	/** An ordinary survival block of the spirit wilds (decision 128): mined at this hardness, it drops itself. */
	private static BlockBehaviour.Properties wild(float hardness, float resistance) {
		return BlockBehaviour.Properties.of().strength(hardness, resistance);
	}

	/** Stone of the spirit wilds: like vanilla's stone it drops only when mined with a pickaxe. */
	private static BlockBehaviour.Properties rock(float hardness) {
		return wild(hardness, 6f).requiresCorrectToolForDrops();
	}

	/** A plant of the spirit wilds: breaks at once, nothing to bump into. */
	private static BlockBehaviour.Properties plant() {
		return wild(0f, 0f).noCollision().noOcclusion();
	}

}
