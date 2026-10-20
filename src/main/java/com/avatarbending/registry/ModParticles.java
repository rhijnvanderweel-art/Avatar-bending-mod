package com.avatarbending.registry;

import net.fabricmc.fabric.api.particle.v1.FabricParticleTypes;

import net.minecraft.core.Registry;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;

import com.avatarbending.AvatarBending;

/** Particle types. Textures: assets/avatarbending/particles/*.json -> textures/particle/*.png (placeholders). */
public final class ModParticles {
	/** Soft swirl of air that grows and fades (gusts, impacts, the scooter ball, the sphere shell). */
	public static final SimpleParticleType AIR_PUFF = register("air_puff");
	/** Thin fast streak that flies along its velocity (wind lines, blades, tailwind). */
	public static final SimpleParticleType WIND_STREAK = register("wind_streak");
	/** Flat ring that expands (stomp burst shock ring, sphere pop). */
	public static final SimpleParticleType AIR_RING = register("air_ring");
	/** Rising tongue of flame (orange / blue fire): trails, streams, explosions. */
	public static final SimpleParticleType FLAME = register("flame");
	public static final SimpleParticleType FLAME_BLUE = register("flame_blue");
	/** Glowing ember that drifts up and flickers. */
	public static final SimpleParticleType EMBER = register("ember");
	public static final SimpleParticleType EMBER_BLUE = register("ember_blue");
	/** Grey smoke puff that rises and grows (after fire). */
	public static final SimpleParticleType SMOKE = register("smoke");
	/** Short lightning spark (white-blue / blue-violet for blue-fire benders). */
	public static final SimpleParticleType SPARK = register("spark");
	public static final SimpleParticleType SPARK_BLUE = register("spark_blue");
	/** Sandy dust puff that billows out and settles (earthbending). */
	public static final SimpleParticleType DUST = register("dust");
	/** Water droplet that falls and stretches. */
	public static final SimpleParticleType WATER_DROP = register("water_drop");
	/** Spray of water that bursts out and fades (splashes, the whip, waves). */
	public static final SimpleParticleType SPRAY = register("spray");
	/** White steam rising where water meets fire. */
	public static final SimpleParticleType STEAM = register("steam");
	/** Ice shard that tumbles and falls (shattered spikes and ice). */
	public static final SimpleParticleType ICE_SHARD = register("ice_shard");
	/** Faint dark-red mote of bloodbending. */
	public static final SimpleParticleType BLOOD_MOTE = register("blood_mote");

	private ModParticles() {
	}

	private static SimpleParticleType register(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, AvatarBending.id(name), FabricParticleTypes.simple());
	}

	public static void init() {
	}
}
