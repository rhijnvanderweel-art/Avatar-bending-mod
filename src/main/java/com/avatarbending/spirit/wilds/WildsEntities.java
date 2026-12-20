package com.avatarbending.spirit.wilds;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import com.avatarbending.npc.LostSoul;
import com.avatarbending.npc.Spirit;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.spirit.koh.Koh;
import com.avatarbending.spirit.library.WanShiTong;

/** The spirit wilds' creatures (decision 128; part of their extension, decision 138). */
public final class WildsEntities {
	/** A lost soul of the Fog of Lost Souls (decision 128): wanders, head down, never saved. */
	public static final EntityType<LostSoul> LOST_SOUL = ModEntities.register("lost_soul",
			FabricEntityType.Builder.<LostSoul>createMob(LostSoul::new, MobCategory.CREATURE,
					b -> b.defaultAttributes(LostSoul::createAttributes)).sized(0.6f, 1.8f).clientTrackingRange(10).noSave());
	// the spirits of the spirit wilds (decision 128): one class, five kinds, each its own model and attack
	public static final EntityType<Spirit> LANTERN_WISP = spirit("lantern_wisp", Spirit.Kind.WISP, 0.8f, 1.8f);
	public static final EntityType<Spirit> HOLLOW_STAG = spirit("hollow_stag", Spirit.Kind.STAG, 1.2f, 2.2f);
	public static final EntityType<Spirit> INK_SERPENT = spirit("ink_serpent", Spirit.Kind.SERPENT, 1.0f, 1.2f);
	public static final EntityType<Spirit> MASK_WATCHER = spirit("mask_watcher", Spirit.Kind.WATCHER, 0.8f, 2.4f);
	public static final EntityType<Spirit> STONE_CRAB = spirit("stone_crab", Spirit.Kind.CRAB, 1.6f, 1.1f);
	// decision 129: the spirits of the Lantern Marsh, the Elder Grove and the Petal Drifts
	public static final EntityType<Spirit> BOG_LURKER = spirit("bog_lurker", Spirit.Kind.LURKER, 0.9f, 2.4f);
	public static final EntityType<Spirit> ROOT_WARDEN = spirit("root_warden", Spirit.Kind.WARDEN, 1.4f, 3.2f);
	public static final EntityType<Spirit> PETAL_SWARM = spirit("petal_swarm", Spirit.Kind.SWARM, 1.2f, 1.2f);

	private static EntityType<Spirit> spirit(String id, Spirit.Kind kind, float width, float height) {
		return ModEntities.register(id, FabricEntityType.Builder.<Spirit>createMob(
				(type, level) -> new Spirit(type, level, kind), MobCategory.MONSTER,
				b -> b.defaultAttributes(() -> Spirit.attributes(kind))).sized(width, height).clientTrackingRange(10).noSave());
	}

	/** The spirit of each kind. */
	public static EntityType<Spirit> spiritType(Spirit.Kind kind) {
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
	public static final EntityType<WanShiTong> WAN_SHI_TONG = ModEntities.register("wan_shi_tong",
			FabricEntityType.Builder.<WanShiTong>createMob(WanShiTong::new,
					MobCategory.MISC, b -> b.defaultAttributes(WanShiTong::createAttributes))
					.sized(2.4f, 5.2f).clientTrackingRange(10).fireImmune());
	/** Koh, the Face Stealer (decision 128): saved with the world; his hit box is his head and front, his body trails. */
	public static final EntityType<Koh> KOH = ModEntities.register("koh",
			FabricEntityType.Builder.<Koh>createMob(Koh::new, MobCategory.MONSTER,
					b -> b.defaultAttributes(Koh::createAttributes)).sized(3.2f, 2.6f).clientTrackingRange(12).fireImmune());

	private WildsEntities() {
	}

	/** Registers the types (loading the class is enough). */
	public static void init() {
	}
}
