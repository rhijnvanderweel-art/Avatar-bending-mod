package com.avatarbending.registry;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.entity.CometEntity;
import com.avatarbending.entity.EarthenMoonEntity;
import com.avatarbending.entity.MaelstromEntity;
import com.avatarbending.entity.PhoenixEntity;
import com.avatarbending.entity.TitanWallEntity;
import com.avatarbending.entity.TsunamiDebris;
import com.avatarbending.entity.TsunamiEntity;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.entity.EarthWaveMount;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.entity.TwisterEntity;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.spirit.AvatarSpirit;

/**
 * Effect entities (none of them are saved; all update every tick so other players see them move smoothly) and the
 * spirit fish.
 */
public final class ModEntities {
	public static final EntityType<AirProjectile> AIR_PROJECTILE = register("air_projectile",
			EntityType.Builder.<AirProjectile>of(AirProjectile::new, MobCategory.MISC).sized(0.6f, 0.6f).clientTrackingRange(8)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<TwisterEntity> TWISTER = register("twister",
			EntityType.Builder.<TwisterEntity>of(TwisterEntity::new, MobCategory.MISC).sized(2.0f, 6.0f).clientTrackingRange(10)
					.updateInterval(2).noSave().fireImmune());
	public static final EntityType<FireProjectile> FIRE_PROJECTILE = register("fire_projectile",
			EntityType.Builder.<FireProjectile>of(FireProjectile::new, MobCategory.MISC).sized(0.6f, 0.6f).clientTrackingRange(8)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<EarthBoulder> EARTH_BOULDER = register("earth_boulder",
			EntityType.Builder.<EarthBoulder>of(EarthBoulder::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(10)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<DustCloud> DUST_CLOUD = register("dust_cloud",
			EntityType.Builder.<DustCloud>of(DustCloud::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(10)
					.updateInterval(2).noSave().fireImmune());

	// Players can ride these (and the earth wave below). Minecraft refuses to let a player ride an entity type that cannot be saved, so they
	// are not marked noSave(); they still never end up in a save (BendingEffectEntity.shouldBeSaved).
	public static final EntityType<WaterSpout> WATER_SPOUT = register("water_spout",
			EntityType.Builder.<WaterSpout>of(WaterSpout::new, MobCategory.MISC).sized(1.0f, 4.0f).clientTrackingRange(10)
					.updateInterval(1).fireImmune());
	public static final EntityType<WaterWave> WATER_WAVE = register("water_wave",
			EntityType.Builder.<WaterWave>of(WaterWave::new, MobCategory.MISC).sized(3.0f, 2.0f).clientTrackingRange(10)
					.updateInterval(1).fireImmune());
	public static final EntityType<EarthWaveMount> EARTH_WAVE = register("earth_wave",
			// a narrow collision box: the mound is moved by its rider's client, and the server refuses a vehicle move whose
			// box runs into a block, so a 3-block-wide box could never roll up a step or down a ledge (it is drawn 3 wide)
			EntityType.Builder.<EarthWaveMount>of(EarthWaveMount::new, MobCategory.MISC).sized(0.3f, 1.3f).clientTrackingRange(10)
					.updateInterval(1).fireImmune());
	public static final EntityType<IceSpike> ICE_SPIKE = register("ice_spike",
			EntityType.Builder.<IceSpike>of(IceSpike::new, MobCategory.MISC).sized(0.4f, 0.4f).clientTrackingRange(8)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<WaterBlob> WATER_BLOB = register("water_blob",
			EntityType.Builder.<WaterBlob>of(WaterBlob::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(10)
					.updateInterval(1).noSave().fireImmune());

	// the Avatar State's giant moves (decision 109): huge and seen from far away
	public static final EntityType<MaelstromEntity> MAELSTROM = register("maelstrom",
			EntityType.Builder.<MaelstromEntity>of(MaelstromEntity::new, MobCategory.MISC).sized(6.0f, 8.0f).clientTrackingRange(20)
					.updateInterval(2).noSave().fireImmune());
	public static final EntityType<TsunamiEntity> TSUNAMI = register("tsunami",
			EntityType.Builder.<TsunamiEntity>of(TsunamiEntity::new, MobCategory.MISC).sized(4.0f, 4.0f).clientTrackingRange(40)
					.updateInterval(1).noSave().fireImmune());
	/** A block the tsunami tore away and carries (decision 121). */
	public static final EntityType<TsunamiDebris> TSUNAMI_DEBRIS = register("tsunami_debris",
			EntityType.Builder.<TsunamiDebris>of(TsunamiDebris::new, MobCategory.MISC).sized(0.9f, 0.9f).clientTrackingRange(10)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<PhoenixEntity> PHOENIX = register("phoenix",
			EntityType.Builder.<PhoenixEntity>of(PhoenixEntity::new, MobCategory.MISC).sized(1.2f, 1.2f).clientTrackingRange(16)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<CometEntity> COMET = register("comet",
			EntityType.Builder.<CometEntity>of(CometEntity::new, MobCategory.MISC).sized(4.0f, 4.0f).clientTrackingRange(32)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<TitanWallEntity> TITAN_WALL = register("titan_wall",
			EntityType.Builder.<TitanWallEntity>of(TitanWallEntity::new, MobCategory.MISC).sized(4.0f, 4.0f).clientTrackingRange(24)
					.updateInterval(1).noSave().fireImmune());
	public static final EntityType<EarthenMoonEntity> EARTHEN_MOON = register("earthen_moon",
			EntityType.Builder.<EarthenMoonEntity>of(EarthenMoonEntity::new, MobCategory.MISC).sized(4.0f, 4.0f).clientTrackingRange(24)
					.updateInterval(1).noSave().fireImmune());

	/** Tui and La: saved with the structure they live in (the oasis, the Spirit World island). */
	public static final EntityType<SpiritFish> SPIRIT_FISH = register("spirit_fish",
			EntityType.Builder.<SpiritFish>of(SpiritFish::new, MobCategory.MISC).sized(0.9f, 0.45f).clientTrackingRange(8)
					.updateInterval(20).fireImmune());

	private ModEntities() {
	}

	/** Roku's and Kyoshi's spirits (decision 115): seen only by avatars, never saved. */
	public static final EntityType<AvatarSpirit> AVATAR_SPIRIT = register("avatar_spirit",
			FabricEntityType.Builder.<AvatarSpirit>createMob(AvatarSpirit::new, MobCategory.MISC, b -> b.defaultAttributes(AvatarSpirit::createAttributes))
					.sized(0.6f, 1.8f).eyeHeight(1.62f).clientTrackingRange(10).noSave().fireImmune());

	private static <T extends Entity> EntityType<T> register(String name, EntityType.Builder<T> builder) {
		ResourceKey<EntityType<?>> key = ResourceKey.create(Registries.ENTITY_TYPE, AvatarBending.id(name));
		return Registry.register(BuiltInRegistries.ENTITY_TYPE, key, builder.build(key));
	}

	public static void init() {
	}
}
