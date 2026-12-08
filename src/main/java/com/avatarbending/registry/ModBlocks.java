package com.avatarbending.registry;

import java.util.Set;
import java.util.function.Function;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Element;
import com.avatarbending.block.DoorBarrierBlock;
import com.avatarbending.block.DoorMarkerBlock;
import com.avatarbending.block.EntranceCrystalBlock;
import com.avatarbending.block.EntranceLightBlock;
import com.avatarbending.block.EntranceSealBlock;
import com.avatarbending.block.KohLairBlock;
import com.avatarbending.block.LibraryChestBlock;
import com.avatarbending.block.LibraryGuardianBlock;
import com.avatarbending.block.HamasChestBlock;
import com.avatarbending.block.InvisibleBarrierBlock;
import com.avatarbending.block.MeditationMatBlock;
import com.avatarbending.block.MoonDialBlock;
import com.avatarbending.block.MoonIceBlock;
import com.avatarbending.block.OasisSealBlock;
import com.avatarbending.block.OasisSealBlockEntity;
import com.avatarbending.block.PrismCrystalBlock;
import com.avatarbending.block.SanctuaryDoorBlock;
import com.avatarbending.block.SanctuaryDoorBlockEntity;
import com.avatarbending.block.MoonLotusBlock;
import com.avatarbending.block.SpiritPlantBlock;
import com.avatarbending.block.SpiritWaterBlock;
import com.avatarbending.block.StatueBlock;
import com.avatarbending.block.StatueBlockEntity;
import com.avatarbending.block.StatuePedestalBlock;
import com.avatarbending.block.StatuePedestalBlockEntity;
import com.avatarbending.block.SunLensBlock;
import com.avatarbending.block.SunLensBlockEntity;

/**
 * Hama's locked chest, and the sacred blocks of the structures: the spirit oasis (stone, grass, water), the Spirit World island (grass, stone),
 * the Fire Temple's meditation mat, and the air temple sanctuary (decision 115: its stone, the Avatar statues, their
 * pedestals and invisible bodies, the great doors and the doorway's invisible barrier), and the way down to the oasis
 * (decision 118: the moon ice window, the moon seal and its moon dials). All of them are indestructible like bedrock (no mining, blast-proof, pistons
 * cannot move them, bending cannot break them) and drop nothing. They have items for creative builders and
 * {@code /give}, but are not in the creative tabs.
 * <p>
 * Also the blocks of the spirit wilds, the spirit world under the bedrock (decision 128): its ground, stone, plants,
 * Wan Shi Tong's library and Koh's lair. These are ordinary survival blocks that drop themselves and are in the
 * creative tabs ({@link ModItems}).
 */
public final class ModBlocks {
	public static final Block SPIRIT_OASIS_STONE = register("spirit_oasis_stone", Block::new,
			sacred().mapColor(MapColor.SNOW).sound(SoundType.STONE));
	public static final Block SPIRIT_OASIS_GRASS = register("spirit_oasis_grass", Block::new,
			sacred().mapColor(MapColor.GRASS).sound(SoundType.GRASS));
	public static final Block SPIRIT_WATER = register("spirit_water", SpiritWaterBlock::new,
			sacred().mapColor(MapColor.WATER).sound(SoundType.WET_GRASS).noCollision().noOcclusion().lightLevel(s -> 8));
	public static final Block SPIRIT_GRASS = register("spirit_grass", Block::new,
			sacred().mapColor(MapColor.COLOR_CYAN).sound(SoundType.MOSS).lightLevel(s -> 4));
	public static final Block SPIRIT_STONE = register("spirit_stone", Block::new,
			sacred().mapColor(MapColor.COLOR_PURPLE).sound(SoundType.AMETHYST));
	// decision 121: the Spirit World's own trees, plants, lights and carved stone (it used overworld blocks before)
	public static final Block SPIRIT_LOG = register("spirit_log", RotatedPillarBlock::new,
			sacred().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.CHERRY_WOOD).lightLevel(s -> 3));
	public static final Block SPIRIT_LEAVES = register("spirit_leaves", Block::new,
			sacred().mapColor(MapColor.COLOR_CYAN).sound(SoundType.CHERRY_LEAVES).noOcclusion().lightLevel(s -> 7)
					.isValidSpawn((s, l, p, t) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final Block SPIRIT_BLOOM = register("spirit_bloom", SpiritPlantBlock::new,
			sacred().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.AZALEA).noCollision().noOcclusion().lightLevel(s -> 11));
	public static final Block SPIRIT_VINE = register("spirit_vine", SpiritPlantBlock::new,
			sacred().mapColor(MapColor.COLOR_CYAN).sound(SoundType.CAVE_VINES).noCollision().noOcclusion().lightLevel(s -> 6));
	public static final Block SPIRIT_LANTERN = register("spirit_lantern", Block::new,
			sacred().mapColor(MapColor.COLOR_LIGHT_BLUE).sound(SoundType.AMETHYST).lightLevel(s -> 15));
	public static final Block SPIRIT_BRICKS = register("spirit_bricks", Block::new,
			sacred().mapColor(MapColor.COLOR_PURPLE).sound(SoundType.DEEPSLATE_BRICKS));
	public static final Block MEDITATION_MAT = register("meditation_mat", MeditationMatBlock::new,
			sacred().mapColor(MapColor.COLOR_RED).sound(SoundType.WOOL).noOcclusion());
	/** Golden glass over the Fire Temple's mat; draws the noon sunbeam (sacred like the mat). */
	public static final Block SUN_LENS = register("sun_lens", SunLensBlock::new,
			sacred().mapColor(MapColor.GOLD).sound(SoundType.GLASS).noOcclusion().isValidSpawn((s, l, p, t) -> false)
					.isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final BlockEntityType<SunLensBlockEntity> SUN_LENS_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			AvatarBending.id("sun_lens"), new BlockEntityType<>(SunLensBlockEntity::new, Set.of(SUN_LENS)));
	/**
	 * Hama's locked chest: opened only with her key (it then becomes a normal chest with her loot); breaking it gives
	 * nothing. Hard to break, blast-proof.
	 */
	public static final Block HAMAS_CHEST = register("hamas_chest", HamasChestBlock::new,
			BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BROWN).sound(SoundType.WOOD).strength(4f, 1200f).noLootTable()
					.noOcclusion());

	// ------------------------------------------------------------------ the sanctuary (decision 115)
	public static final Block SANCTUARY_STONE = register("sanctuary_stone", Block::new, sacred().mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block SANCTUARY_BRICKS = register("sanctuary_bricks", Block::new, sacred().mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block SANCTUARY_TILES = register("sanctuary_tiles", Block::new, sacred().mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final Block SANCTUARY_PILLAR = register("sanctuary_pillar", RotatedPillarBlock::new,
			sacred().mapColor(MapColor.SAND).sound(SoundType.STONE));
	/** An Avatar statue: its plinth; the statue is drawn from its block entity. */
	public static final Block STATUE = register("statue", StatueBlock::new, sacred().mapColor(MapColor.STONE).sound(SoundType.STONE).noOcclusion()
			.isViewBlocking((s, l, p, a) -> false).isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false));
	public static final BlockEntityType<StatueBlockEntity> STATUE_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			AvatarBending.id("statue"), new BlockEntityType<>(StatueBlockEntity::new, Set.of(STATUE)));
	/** The invisible, solid body of a statue. */
	public static final Block STATUE_BARRIER = register("statue_barrier", InvisibleBarrierBlock::new, sacred().mapColor(MapColor.NONE)
			.sound(SoundType.STONE).noOcclusion().isViewBlocking((s, l, p, a) -> false).isSuffocating((s, l, p) -> false)
			.isRedstoneConductor((s, l, p) -> false).isValidSpawn((s, l, p, t) -> false));
	/** The pedestal with the statue's plaque. */
	public static final Block STATUE_PEDESTAL = register("statue_pedestal", StatuePedestalBlock::new,
			sacred().mapColor(MapColor.SAND).sound(SoundType.STONE));
	public static final BlockEntityType<StatuePedestalBlockEntity> STATUE_PEDESTAL_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			AvatarBending.id("statue_pedestal"), new BlockEntityType<>(StatuePedestalBlockEntity::new, Set.of(STATUE_PEDESTAL)));
	/** The hinge of one leaf of the great doors; the leaf is drawn from its block entity. */
	public static final Block SANCTUARY_DOOR = register("sanctuary_door", SanctuaryDoorBlock::new, sacred().mapColor(MapColor.WOOD)
			.sound(SoundType.WOOD).noOcclusion().isViewBlocking((s, l, p, a) -> false).isSuffocating((s, l, p) -> false)
			.isRedstoneConductor((s, l, p) -> false).isValidSpawn((s, l, p, t) -> false));
	public static final BlockEntityType<SanctuaryDoorBlockEntity> SANCTUARY_DOOR_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			AvatarBending.id("sanctuary_door"), new BlockEntityType<>(SanctuaryDoorBlockEntity::new, Set.of(SANCTUARY_DOOR)));
	/** The invisible rest of the doorway, solid while the doors are shut. */
	public static final Block DOOR_BARRIER = register("door_barrier", DoorBarrierBlock::new, sacred().mapColor(MapColor.NONE)
			.sound(SoundType.WOOD).noOcclusion().isViewBlocking((s, l, p, a) -> false).isSuffocating((s, l, p) -> false)
			.isRedstoneConductor((s, l, p) -> false).isValidSpawn((s, l, p, t) -> false));

	// ------------------------------------------------------------------ the way down to the spirit oasis (decision 118)
	/** The clear window in the palace hall's floor over the oasis. */
	public static final Block MOON_ICE = register("moon_ice", MoonIceBlock::new, sacred().mapColor(MapColor.ICE).sound(SoundType.GLASS)
			.noOcclusion().lightLevel(s -> 3).isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false)
			.isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	/** The carved ice closing the shrine's doorway; melts away when the moon dials are right. */
	public static final Block OASIS_SEAL = register("oasis_seal", OasisSealBlock::new, sacred().mapColor(MapColor.ICE).sound(SoundType.GLASS)
			.noOcclusion().lightLevel(s -> s.getValue(OasisSealBlock.OPEN) ? 0 : 5).isValidSpawn((s, l, p, t) -> false)
			.isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false));
	public static final BlockEntityType<OasisSealBlockEntity> OASIS_SEAL_ENTITY = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,
			AvatarBending.id("oasis_seal"), new BlockEntityType<>(OasisSealBlockEntity::new, Set.of(OASIS_SEAL)));
	/** A carved moon disc beside the seal, turned by hand through the moon's eight faces. */
	public static final Block MOON_DIAL = register("moon_dial", MoonDialBlock::new, sacred().mapColor(MapColor.SNOW).sound(SoundType.STONE));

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
	/** The glowing symbol in each entrance's ceiling, right over its seal. */
	public static final Block FIRE_GLYPH = register("fire_glyph", p -> new EntranceLightBlock(Element.FIRE, 0.4f, p), glow(MapColor.FIRE, 12));
	public static final Block WATER_GLYPH = register("water_glyph", p -> new EntranceLightBlock(Element.WATER, 0.4f, p), glow(MapColor.WATER, 12));
	public static final Block EARTH_GLYPH = register("earth_glyph", p -> new EntranceLightBlock(Element.EARTH, 0.4f, p), glow(MapColor.EMERALD, 12));
	public static final Block AIR_GLYPH = register("air_glyph", p -> new EntranceLightBlock(Element.AIR, 0.4f, p), glow(MapColor.GOLD, 12));
	/** Rune stones: round the glyph and in rings down the shafts' walls. */
	public static final Block FIRE_RUNE = register("fire_rune", p -> new EntranceLightBlock(Element.FIRE, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block WATER_RUNE = register("water_rune", p -> new EntranceLightBlock(Element.WATER, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block EARTH_RUNE = register("earth_rune", p -> new EntranceLightBlock(Element.EARTH, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	public static final Block AIR_RUNE = register("air_rune", p -> new EntranceLightBlock(Element.AIR, 0.12f, p), glow(MapColor.COLOR_BLACK, 8));
	/** Crystal clusters growing out of the shafts' walls. */
	public static final Block FIRE_CRYSTAL = register("fire_crystal", p -> new EntranceCrystalBlock(Element.FIRE, p), crystal(MapColor.FIRE));
	public static final Block WATER_CRYSTAL = register("water_crystal", p -> new EntranceCrystalBlock(Element.WATER, p), crystal(MapColor.WATER));
	public static final Block EARTH_CRYSTAL = register("earth_crystal", p -> new EntranceCrystalBlock(Element.EARTH, p), crystal(MapColor.EMERALD));
	public static final Block AIR_CRYSTAL = register("air_crystal", p -> new EntranceCrystalBlock(Element.AIR, p), crystal(MapColor.GOLD));
	/** The dark rock lining the shafts, unbreakable, so the only way down is through the seal. */
	public static final Block PASSAGE_STONE = register("passage_stone", Block::new, sacred().mapColor(MapColor.DEEPSLATE).sound(SoundType.DEEPSLATE));

	// decision 135: the Avatar trials
	/** The veil in each gate of the trials hall and over the water room's way out: closed, open or sealed. */
	public static final Block TRIAL_VEIL = register("trial_veil", com.avatarbending.block.TrialVeilBlock::new,
			sacred().mapColor(MapColor.QUARTZ).sound(SoundType.AMETHYST).noOcclusion()
					.lightLevel(s -> switch (s.getValue(com.avatarbending.block.TrialVeilBlock.GATE)) {
						case OPEN -> 11;
						case CLOSED -> 6;
						case SEALED -> 2;
					})
					.isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
					.isViewBlocking((s, l, p, a) -> false));
	/** The ankle-deep still water of the water trial. */
	public static final Block TRIAL_WATER = register("trial_water", com.avatarbending.block.TrialWaterBlock::new,
			sacred().mapColor(MapColor.WATER).sound(SoundType.WET_GRASS).noCollision().noOcclusion().lightLevel(s -> 3)
					.isValidSpawn((s, l, p, t) -> false).isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false)
					.isViewBlocking((s, l, p, a) -> false));
	/** A floor tile of the fire trial's grid: idle, warning red, burning. */
	public static final Block TRIAL_TILE = register("trial_tile", com.avatarbending.block.TrialTileBlock::new,
			sacred().mapColor(MapColor.COLOR_BLACK).sound(SoundType.DEEPSLATE)
					.lightLevel(s -> switch (s.getValue(com.avatarbending.block.TrialTileBlock.PHASE)) {
						case IDLE -> 1;
						case WARN -> 7;
						case BURN -> 15;
					})
					.isValidSpawn((s, l, p, t) -> false));

	public static Block seal(Element e) {
		return switch (e) {
			case FIRE -> FIRE_SEAL;
			case WATER -> WATER_SEAL;
			case EARTH -> EARTH_SEAL;
			default -> AIR_SEAL;
		};
	}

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

	private ModBlocks() {
	}

	/** Unbreakable like bedrock (pistons never move blocks with a destroy time of -1), blast-proof, no drops. */
	private static BlockBehaviour.Properties sacred() {
		return BlockBehaviour.Properties.of().strength(-1f, 3600000f).noLootTable();
	}

	/** decision 130: an entrance's seal: unbreakable, see-through for neighbours (it is drawn away when open), never spawned on. */
	private static BlockBehaviour.Properties seal(MapColor color) {
		return sacred().mapColor(color).sound(SoundType.STONE).noOcclusion()
				.lightLevel(s -> s.getValue(EntranceSealBlock.OPEN) ? 0 : 3).isValidSpawn((s, l, p, t) -> false)
				.isRedstoneConductor((s, l, p) -> false).isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p, a) -> false);
	}

	/** decision 130: an entrance's glowing stone (its glyph, its rune stones). */
	private static BlockBehaviour.Properties glow(MapColor color, int light) {
		return sacred().mapColor(color).sound(SoundType.STONE).lightLevel(s -> light).isValidSpawn((s, l, p, t) -> false);
	}

	/** decision 130: a crystal cluster in a shaft's wall: unbreakable, glowing, not a full block. */
	private static BlockBehaviour.Properties crystal(MapColor color) {
		return sacred().mapColor(color).sound(SoundType.AMETHYST_CLUSTER).noOcclusion().forceSolidOn().lightLevel(s -> 10)
				.isValidSpawn((s, l, p, t) -> false);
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

	private static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, AvatarBending.id(name));
		T block = Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, AvatarBending.id(name));
		Registry.register(BuiltInRegistries.ITEM, itemKey, new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix()));
		return block;
	}

	/** True for the oasis family (the Northern Water Tribe's pond and its island), not the Spirit World's blocks. */
	public static boolean isOasis(net.minecraft.world.level.block.state.BlockState state) {
		return state.is(SPIRIT_OASIS_STONE) || state.is(SPIRIT_OASIS_GRASS) || state.is(SPIRIT_WATER);
	}

	public static void init() {
		// 26.3 builds a block state's cache (its solidity among other things) only for vanilla's own blocks, in Blocks'
		// static block; without it every block of this mod counts as not solid, so heightmaps look through it (spirits
		// and lost souls were placed under the ground) and water washes it away like a flower (decision 128)
		for (Block block : BuiltInRegistries.BLOCK) {
			if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(AvatarBending.MOD_ID)) continue;
			for (net.minecraft.world.level.block.state.BlockState state : block.getStateDefinition().getPossibleStates()) state.initCache();
		}
	}
}
