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
import com.avatarbending.block.DoorBarrierBlock;
import com.avatarbending.block.HamasChestBlock;
import com.avatarbending.block.InvisibleBarrierBlock;
import com.avatarbending.block.MeditationMatBlock;
import com.avatarbending.block.MoonDialBlock;
import com.avatarbending.block.MoonIceBlock;
import com.avatarbending.block.OasisSealBlock;
import com.avatarbending.block.OasisSealBlockEntity;
import com.avatarbending.block.SanctuaryDoorBlock;
import com.avatarbending.block.SanctuaryDoorBlockEntity;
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
 * The extensions' blocks are registered by the extensions themselves (decision 138), through {@link #register}.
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

	private ModBlocks() {
	}

	/** Unbreakable like bedrock (pistons never move blocks with a destroy time of -1), blast-proof, no drops. */
	public static BlockBehaviour.Properties sacred() {
		return BlockBehaviour.Properties.of().strength(-1f, 3600000f).noLootTable();
	}

	/** Registers a block of the mod and its item (the extensions' blocks too, decision 138). */
	public static <T extends Block> T register(String name, Function<BlockBehaviour.Properties, T> factory, BlockBehaviour.Properties props) {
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
