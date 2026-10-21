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
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import com.avatarbending.AvatarBending;
import com.avatarbending.block.HamasChestBlock;
import com.avatarbending.block.MeditationMatBlock;
import com.avatarbending.block.SpiritWaterBlock;
import com.avatarbending.block.SunLensBlock;
import com.avatarbending.block.SunLensBlockEntity;

/**
 * Hama's locked chest, and the sacred blocks of the structures: the spirit oasis (stone, grass, water), the Spirit World island (grass, stone)
 * and the Fire Temple's meditation mat. All of them are indestructible like bedrock (no mining, blast-proof, pistons
 * cannot move them, bending cannot break them) and drop nothing. They have items for creative builders and
 * {@code /give}, but are not in the creative tabs.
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

	private ModBlocks() {
	}

	/** Unbreakable like bedrock (pistons never move blocks with a destroy time of -1), blast-proof, no drops. */
	private static BlockBehaviour.Properties sacred() {
		return BlockBehaviour.Properties.of().strength(-1f, 3600000f).noLootTable();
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
	}
}
