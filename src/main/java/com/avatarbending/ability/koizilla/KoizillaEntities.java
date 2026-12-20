package com.avatarbending.ability.koizilla;

import net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityType;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;

import com.avatarbending.entity.KoiBody;
import com.avatarbending.entity.KoiChunk;
import com.avatarbending.entity.KoiWaterEntity;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.entity.WhirlpoolEntity;
import com.avatarbending.registry.ModEntities;

/** The Koizilla's entity types (decisions 126 and 128; part of its extension, decision 138). */
public final class KoizillaEntities {
	// the Koizilla (decision 126): its body is ridden (so it is not noSave, like the spout), seen from as far as chunks load
	public static final EntityType<KoizillaEntity> KOIZILLA = ModEntities.register("koizilla",
			EntityType.Builder.<KoizillaEntity>of(KoizillaEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(32)
					.updateInterval(1).fireImmune());
	/** A piece of the Koizilla's body that can be hit. */
	public static final EntityType<KoiBody> KOI_BODY = ModEntities.register("koi_body",
			FabricEntityType.Builder.<KoiBody>createMob(KoiBody::new, MobCategory.MISC, b -> b.defaultAttributes(KoiBody::createAttributes))
					.sized(1.0f, 1.0f).clientTrackingRange(32).updateInterval(2).noSave().fireImmune());
	/** The Koizilla's water form (decision 128): follows its player, who moves themselves. */
	public static final EntityType<KoiWaterEntity> KOI_WATER = ModEntities.register("koi_water",
			EntityType.Builder.<KoiWaterEntity>of(KoiWaterEntity::new, MobCategory.MISC).sized(0.5f, 0.5f).clientTrackingRange(16)
					.updateInterval(1).noSave().fireImmune());
	/** The Koizilla's whirlpool (decision 128). */
	public static final EntityType<WhirlpoolEntity> WHIRLPOOL = ModEntities.register("whirlpool",
			EntityType.Builder.<WhirlpoolEntity>of(WhirlpoolEntity::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(24)
					.updateInterval(2).noSave().fireImmune());
	/** The piece of ground a Koizilla threw. */
	public static final EntityType<KoiChunk> KOI_CHUNK = ModEntities.register("koi_chunk",
			EntityType.Builder.<KoiChunk>of(KoiChunk::new, MobCategory.MISC).sized(1.0f, 1.0f).clientTrackingRange(32)
					.updateInterval(1).noSave().fireImmune());

	private KoizillaEntities() {
	}

	/** Registers the types (loading the class is enough). */
	public static void init() {
	}
}
