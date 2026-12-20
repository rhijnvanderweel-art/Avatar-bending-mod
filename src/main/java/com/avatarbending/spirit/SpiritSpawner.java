package com.avatarbending.spirit;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.npc.Spirit;
import com.avatarbending.spirit.wilds.WildsEntities;

/**
 * Brings the wild spirits round players in the spirit wilds (decision 128): every {@code spirits.spawnEveryTicks}, a
 * player with fewer than {@code perPlayer} spirits round them gets one more, {@code minDistance} to {@code maxDistance}
 * blocks away. Which kind depends on the land: on the plains mostly wisps, stags and crabs, in the dunes crabs and
 * serpents, in the Fog of Lost Souls watchers and wisps ({@code spirits.weights}).
 */
public final class SpiritSpawner {
	private SpiritSpawner() {
	}

	public static void tick(ServerLevel wilds) {
		ConfigTree.Section c = BendingConfig.get().section("spirits");
		if (wilds.getGameTime() % Math.max(1, c.i("spawnEveryTicks")) != 0) return;
		for (ServerPlayer p : wilds.players()) {
			if (p.isSpectator()) continue;
			int near = wilds.getEntitiesOfClass(Spirit.class, p.getBoundingBox().inflate(c.d("maxDistance") + 16)).size();
			if (near >= c.i("perPlayer") || wilds.getRandom().nextFloat() >= c.f("spawnChance")) continue;
			trySpawn(wilds, p.position(), c);
		}
	}

	/**
	 * One try to bring a wild spirit {@code minDistance} to {@code maxDistance} blocks from {@code from} (the world test
	 * calls it too, decision 129); the spirit, or null where the spot would not do.
	 */
	public static Spirit trySpawn(ServerLevel wilds, Vec3 from, ConfigTree.Section c) {
		double a = wilds.getRandom().nextDouble() * Math.PI * 2;
		double d = c.d("minDistance") + wilds.getRandom().nextDouble() * (c.d("maxDistance") - c.d("minDistance"));
		int x = Mth.floor(from.x + Math.cos(a) * d), z = Mth.floor(from.z + Math.sin(a) * d);
		// the column is asked at the height it is tried from: Level.isLoaded is false for any y outside the world, and
		// the spirit wilds span -384 to -1 (round 20 asked at y 0, so no spirit was ever made: decision 129)
		BlockPos column = new BlockPos(x, Mth.floor(from.y), z);
		if (!wilds.isLoaded(column)) return null;
		int y = wilds.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
		BlockPos at = new BlockPos(x, y, z);
		// the heightmap stops under plants (the plains are full of ghost grass): a spot a creature can stand in is enough
		if (y < wilds.getMinY() + 8 || !wilds.getBlockState(at).getCollisionShape(wilds, at).isEmpty()) return null;
		// the Fog of Lost Souls holds only lost souls (decision 130)
		if (Insanity.inFog(wilds, at)) return null;
		Spirit.Kind kind = pick(wilds, at, c);
		double sy = y + (kind.floats ? kind.hover : 0);
		if (kind == Spirit.Kind.LURKER) {
			// the bog lurker waits in the water with its eyes at the surface, never on dry mud
			if (!wilds.getFluidState(at.below()).is(FluidTags.WATER)) return null;
			sy = y - 1.6;
		}
		Spirit s = WildsEntities.spiritType(kind).create(wilds, EntitySpawnReason.NATURAL);
		if (s == null) return null;
		s.snapTo(x + 0.5, sy, z + 0.5, wilds.getRandom().nextFloat() * 360f, 0f);
		s.configure();
		wilds.addFreshEntity(s);
		return s;
	}

	/** A kind for the land at {@code at}, by the weights of its biome. */
	private static Spirit.Kind pick(ServerLevel level, BlockPos at, ConfigTree.Section c) {
		String biome = level.getBiome(at).unwrapKey().map(k -> k.identifier().getPath()).orElse("spirit_plains");
		ConfigTree.Section w = c.sub("weights").sub(c.sub("weights").has(biome + ".lantern_wisp") ? biome : "spirit_plains");
		int total = 0;
		for (Spirit.Kind k : Spirit.Kind.values()) total += Math.max(0, w.i(k.id));
		int roll = level.getRandom().nextInt(Math.max(1, total));
		for (Spirit.Kind k : Spirit.Kind.values()) {
			roll -= Math.max(0, w.i(k.id));
			if (roll < 0) return k;
		}
		return Spirit.Kind.WISP;
	}
}
