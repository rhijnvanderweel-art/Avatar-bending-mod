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

	private ModParticles() {
	}

	private static SimpleParticleType register(String name) {
		return Registry.register(BuiltInRegistries.PARTICLE_TYPE, AvatarBending.id(name), FabricParticleTypes.simple());
	}

	public static void init() {
	}
}
