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
import com.avatarbending.entity.KoiWaterEntity;
import com.avatarbending.entity.WhirlpoolEntity;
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
import com.avatarbending.entity.KoiBody;
import com.avatarbending.entity.KoiChunk;
import com.avatarbending.entity.KoizillaEntity;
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
	/**
	 * Keeps Ocean's Wrath's tsunami loaded and ticking wherever it rolls (decision 124), like an ender pearl's ticket: the
	 * wave's centre is hundreds of blocks out, beyond the simulation distance, where entities stop ticking. It loads and
	 * simulates, and runs out 40 ticks after the wave stops renewing it.
	 */
	public static final net.minecraft.server.level.TicketType TSUNAMI_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE,
			AvatarBending.id("tsunami"),
			new net.minecraft.server.level.TicketType(40L, net.minecraft.server.level.TicketType.FLAG_LOADING
					| net.minecraft.server.level.TicketType.FLAG_SIMULATION));
	/** A block the tsunami tore away and carries (decision 121). */
	public static final EntityType<TsunamiDebris> TSUNAMI_DEBRIS = register("tsunami_debris",
			EntityType.Builder.<TsunamiDebris>of(TsunamiDebris::new, MobCategory.MISC).sized(0.9f, 0.9f).clientTrackingRange(16)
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

	// the Koizilla (decision 126): its body is ridden (so it is not noSave, like the spout), seen from as far as chunks load
	public static final EntityType<KoizillaEntity> KOIZILLA = register("koizilla",
			EntityType.Builder.<KoizillaEntity>of(KoizillaEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(32)
					.updateInterval(1).fireImmune());
	/** A piece of the Koizilla's body that can be hit. */
	public static final EntityType<KoiBody> KOI_BODY = register("koi_body",
			FabricEntityType.Builder.<KoiBody>createMob(KoiBody::new, MobCategory.MISC, b -> b.defaultAttributes(KoiBody::createAttributes))
					.sized(1.0f, 1.0f).clientTrackingRange(32).updateInterval(2).noSave().fireImmune());
	/** A lost soul of the Fog of Lost Souls (decision 128): wanders, head down, never saved. */
	public static final EntityType<com.avatarbending.npc.LostSoul> LOST_SOUL = register("lost_soul",
			FabricEntityType.Builder.<com.avatarbending.npc.LostSoul>createMob(com.avatarbending.npc.LostSoul::new, MobCategory.CREATURE,
					b -> b.defaultAttributes(com.avatarbending.npc.LostSoul::createAttributes)).sized(0.6f, 1.8f).clientTrackingRange(10).noSave());
	// the spirits of the spirit wilds (decision 128): one class, five kinds, each its own model and attack
	public static final EntityType<com.avatarbending.npc.Spirit> LANTERN_WISP = spirit("lantern_wisp", com.avatarbending.npc.Spirit.Kind.WISP, 0.8f, 1.8f);
	public static final EntityType<com.avatarbending.npc.Spirit> HOLLOW_STAG = spirit("hollow_stag", com.avatarbending.npc.Spirit.Kind.STAG, 1.2f, 2.2f);
	public static final EntityType<com.avatarbending.npc.Spirit> INK_SERPENT = spirit("ink_serpent", com.avatarbending.npc.Spirit.Kind.SERPENT, 1.0f, 1.2f);
	public static final EntityType<com.avatarbending.npc.Spirit> MASK_WATCHER = spirit("mask_watcher", com.avatarbending.npc.Spirit.Kind.WATCHER, 0.8f, 2.4f);
	public static final EntityType<com.avatarbending.npc.Spirit> STONE_CRAB = spirit("stone_crab", com.avatarbending.npc.Spirit.Kind.CRAB, 1.6f, 1.1f);
	// decision 129: the spirits of the Lantern Marsh, the Elder Grove and the Petal Drifts
	public static final EntityType<com.avatarbending.npc.Spirit> BOG_LURKER = spirit("bog_lurker", com.avatarbending.npc.Spirit.Kind.LURKER, 0.9f, 2.4f);
	public static final EntityType<com.avatarbending.npc.Spirit> ROOT_WARDEN = spirit("root_warden", com.avatarbending.npc.Spirit.Kind.WARDEN, 1.4f, 3.2f);
	public static final EntityType<com.avatarbending.npc.Spirit> PETAL_SWARM = spirit("petal_swarm", com.avatarbending.npc.Spirit.Kind.SWARM, 1.2f, 1.2f);

	private static EntityType<com.avatarbending.npc.Spirit> spirit(String id, com.avatarbending.npc.Spirit.Kind kind, float width, float height) {
		return register(id, FabricEntityType.Builder.<com.avatarbending.npc.Spirit>createMob(
				(type, level) -> new com.avatarbending.npc.Spirit(type, level, kind), MobCategory.MONSTER,
				b -> b.defaultAttributes(() -> com.avatarbending.npc.Spirit.attributes(kind))).sized(width, height).clientTrackingRange(10).noSave());
	}

	/** The spirit of each kind. */
	public static EntityType<com.avatarbending.npc.Spirit> spiritType(com.avatarbending.npc.Spirit.Kind kind) {
		return switch (kind) {
			case WISP -> LANTERN_WISP;
			case STAG -> HOLLOW_STAG;
			case SERPENT -> INK_SERPENT;
			case WATCHER -> MASK_WATCHER;
			case CRAB -> STONE_CRAB;
			case LURKER -> BOG_LURKER;
			case WARDEN -> ROOT_WARDEN;
			case SWARM -> PETAL_SWARM;
		};
	}

	/** Wan Shi Tong, the guardian of the library (decision 128): saved with the world, five blocks tall. */
	public static final EntityType<com.avatarbending.spirit.library.WanShiTong> WAN_SHI_TONG = register("wan_shi_tong",
			FabricEntityType.Builder.<com.avatarbending.spirit.library.WanShiTong>createMob(com.avatarbending.spirit.library.WanShiTong::new,
					MobCategory.MISC, b -> b.defaultAttributes(com.avatarbending.spirit.library.WanShiTong::createAttributes))
					.sized(2.4f, 5.2f).clientTrackingRange(10).fireImmune());
	/** Koh, the Face Stealer (decision 128): saved with the world; his hit box is his head and front, his body trails. */
	public static final EntityType<com.avatarbending.spirit.koh.Koh> KOH = register("koh",
			FabricEntityType.Builder.<com.avatarbending.spirit.koh.Koh>createMob(com.avatarbending.spirit.koh.Koh::new, MobCategory.MONSTER,
					b -> b.defaultAttributes(com.avatarbending.spirit.koh.Koh::createAttributes)).sized(3.2f, 2.6f).clientTrackingRange(12).fireImmune());
	/** The Koizilla's water form (decision 128): follows its player, who moves themselves. */
	public static final EntityType<KoiWaterEntity> KOI_WATER = register("koi_water",
			EntityType.Builder.<KoiWaterEntity>of(KoiWaterEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(16)
					.updateInterval(1).noSave().fireImmune());
	/** The Koizilla's whirlpool (decision 128). */
	public static final EntityType<WhirlpoolEntity> WHIRLPOOL = register("whirlpool",
			EntityType.Builder.<WhirlpoolEntity>of(WhirlpoolEntity::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(24)
					.updateInterval(2).noSave().fireImmune());
	/** The piece of ground a Koizilla threw. */
	/** Decision 131: a mass of ground or a whole tree held up by Earth Lift (real blocks, set down again where it lands). */
	public static final EntityType<com.avatarbending.entity.LiftedEarth> LIFTED_EARTH = register("lifted_earth",
			EntityType.Builder.<com.avatarbending.entity.LiftedEarth>of(com.avatarbending.entity.LiftedEarth::new, MobCategory.MISC).sized(1.0f, 1.0f)
					.clientTrackingRange(32).updateInterval(1).noSave().fireImmune());

	/** Decision 135: the white orb of the Avatar trials (made again whenever its player comes into a room; never saved). */
	public static final EntityType<com.avatarbending.entity.TrialOrb> TRIAL_ORB = register("trial_orb",
			EntityType.Builder.<com.avatarbending.entity.TrialOrb>of(com.avatarbending.entity.TrialOrb::new, MobCategory.MISC).sized(0.8f, 0.8f)
					.clientTrackingRange(10).updateInterval(5).noSave().fireImmune());
	/** Decision 135: a ring of the air trial's course, seen from across the whole course. */
	public static final EntityType<com.avatarbending.entity.TrialRing> TRIAL_RING = register("trial_ring",
			EntityType.Builder.<com.avatarbending.entity.TrialRing>of(com.avatarbending.entity.TrialRing::new, MobCategory.MISC).sized(1.0f, 1.0f)
					.clientTrackingRange(16).updateInterval(20).noSave().fireImmune());
	/**
	 * Decision 135: keeps the air trial's course loaded and ticking while its player flies it (renewed every couple of
	 * seconds; it runs out 100 ticks after the trial stops renewing it).
	 */
	public static final net.minecraft.server.level.TicketType TRIAL_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE,
			AvatarBending.id("trial"),
			new net.minecraft.server.level.TicketType(100L, net.minecraft.server.level.TicketType.FLAG_LOADING
					| net.minecraft.server.level.TicketType.FLAG_SIMULATION));

	public static final EntityType<KoiChunk> KOI_CHUNK = register("koi_chunk",
			EntityType.Builder.<KoiChunk>of(KoiChunk::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(32)
					.updateInterval(1).noSave().fireImmune());

	/** Tui and La: saved with the structure they live in (the oasis, the Spirit World island). */
	public static final EntityType<SpiritFish> SPIRIT_FISH = register("spirit_fish",
			EntityType.Builder.<SpiritFish>of(SpiritFish::new, MobCategory.MISC).sized(1.4f, 0.8f).clientTrackingRange(8)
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
