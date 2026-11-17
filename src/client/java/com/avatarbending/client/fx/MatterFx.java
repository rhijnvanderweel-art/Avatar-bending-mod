package com.avatarbending.client.fx;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.render.Vfx;

/**
 * Water and earth drawn with the soft sprites fire and air got in round 20 (decision 129, the owner's request): spray
 * as soft mist, flying drops stretched along their flight, splashes thrown up, foam, steam, shards of ice tumbling, puffs
 * of grainy dust in the ground's own colour and chips of rock. The water and earth effects send their old particles
 * here ({@code WaterClientFx}, {@code EarthClientFx}); matter is not light, so it is dimmed where it is dark.
 */
public final class MatterFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private MatterFx() {
	}

	/** 0.3 (in the dark) to 1 (in full light): how lit the spot is. */
	static float lit(ClientLevel level, double x, double y, double z) {
		BlockPos p = BlockPos.containing(x, y, z);
		int l = Math.max(level.getBrightness(LightLayer.SKY, p), level.getBrightness(LightLayer.BLOCK, p));
		return 0.3f + 0.7f * l / 15f;
	}

	static int shade(int rgb, float k) {
		int r = Math.min(255, (int) (((rgb >> 16) & 0xFF) * k)), g = Math.min(255, (int) (((rgb >> 8) & 0xFF) * k)),
				b = Math.min(255, (int) ((rgb & 0xFF) * k));
		return r << 16 | g << 8 | b;
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	/** Spray: a soft cloud of fine water, rising a little as it spreads and thins. */
	public static void spray(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.SMOKE, x, y, z, 14 + RANDOM.nextInt(10)).vel(vx, vy, vz).drag(0.9f, 0.004f).size(0.18f, 2.4f)
				.color(shade(0xEAF7FF, k), shade(0xB8DCEE, k)).alpha(0.45f).fade(0.05f, 0.4f);
		if (RANDOM.nextInt(3) == 0) {
			Vfx.spawn(Vfx.Kind.FOAM, x, y, z, 10 + RANDOM.nextInt(8)).vel(vx * 0.8, vy * 0.8, vz * 0.8).drag(0.9f, -0.01f).size(0.12f, 1.4f)
					.color(shade(0xFFFFFF, k), shade(0xD8EEF8, k)).alpha(0.8f);
		}
	}

	/** A flying drop of water, falling, drawn stretched along its flight. */
	public static void drop(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.DROP, x, y, z, 16 + RANDOM.nextInt(12)).vel(vx, vy, vz).drag(0.985f, -0.035f).size(0.07f + RANDOM.nextFloat() * 0.04f, 1f)
				.stretch(1.8f).color(shade(0xE8F8FF, k), shade(0x9FD0F0, k)).alpha(0.9f).fade(0f, 0.7f);
	}

	/** Steam: a white puff rising and spreading. */
	public static void steam(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.SMOKE, x, y, z, 24 + RANDOM.nextInt(14)).vel(vx, vy + 0.02, vz).drag(0.92f, 0.008f).size(0.25f, 3f)
				.color(shade(0xF6FAFF, k), shade(0xD4E0E8, k)).alpha(0.42f).fade(0.1f, 0.35f);
	}

	/** A shard of ice, tumbling and falling. */
	public static void shard(ClientLevel level, double x, double y, double z, double vx, double vy, double vz) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.SHARD, x, y, z, 18 + RANDOM.nextInt(12)).vel(vx, vy, vz).drag(0.97f, -0.03f).size(0.12f + RANDOM.nextFloat() * 0.08f, 1f)
				.spin(RANDOM.nextFloat() * 6.28f, (RANDOM.nextFloat() - 0.5f) * 0.6f).color(shade(0xF4FCFF, k), shade(0xA8D8F0, k)).alpha(0.95f)
				.fade(0f, 0.75f);
	}

	/** A splash thrown up where water lands: an upright crown of water, a ring spreading on the surface, drops flying. */
	public static void splash(ClientLevel level, Vec3 at, float scale) {
		float k = lit(level, at.x, at.y, at.z);
		float s = Math.max(0.3f, scale);
		Vfx.spawn(Vfx.Kind.SPLASH, at, 9 + RANDOM.nextInt(4)).size(0.55f * s, 1.5f).color(shade(0xF4FBFF, k), shade(0xB8DCF0, k)).alpha(0.9f)
				.fade(0.05f, 0.4f);
		Vfx.spawn(Vfx.Kind.RING, at.add(0, 0.05, 0), 12).normal(0, 1, 0).size(0.3f * s, 3.2f).color(shade(0xE8F6FF, k), shade(0x8FC4E0, k))
				.alpha(0.55f);
		for (int i = 0; i < Vfx.count(5 * s); i++) {
			drop(level, at.x + rnd(0.2 * s), at.y + 0.1, at.z + rnd(0.2 * s), rnd(0.18 * s), 0.25 + RANDOM.nextDouble() * 0.3 * s, rnd(0.18 * s));
		}
	}

	/** A puff of dust in the colour {@code rgb} (the ground's), spreading and settling slowly. */
	public static void dust(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, int rgb, float size) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.DUST, x, y, z, 26 + RANDOM.nextInt(16)).vel(vx, vy, vz).drag(0.9f, 0.003f).size(size, 2.3f)
				.spin(RANDOM.nextFloat() * 6.28f, (RANDOM.nextFloat() - 0.5f) * 0.05f).color(shade(rgb, k), shade(rgb, k * 0.75f)).alpha(0.6f)
				.fade(0.06f, 0.45f);
	}

	/** A chip of rock in the colour {@code rgb}, tumbling and falling. */
	public static void rock(ClientLevel level, double x, double y, double z, double vx, double vy, double vz, int rgb) {
		float k = lit(level, x, y, z);
		Vfx.spawn(Vfx.Kind.ROCK, x, y, z, 22 + RANDOM.nextInt(14)).vel(vx, vy, vz).drag(0.985f, -0.045f).size(0.1f + RANDOM.nextFloat() * 0.12f, 1f)
				.spin(RANDOM.nextFloat() * 6.28f, (RANDOM.nextFloat() - 0.5f) * 0.8f).color(shade(rgb, k), shade(rgb, k * 0.85f)).alpha(1f)
				.fade(0f, 0.8f);
	}

	/** The colour of a block, as dust or rock of it. */
	public static int colour(ClientLevel level, BlockState state, double x, double y, double z) {
		MapColor map = state.getMapColor(level, BlockPos.containing(x, y, z));
		// a grassy block shows its grass on the map, but what flies off it is the earth under it (the CI's pictures had
		// lime green chips of rock)
		if (map == MapColor.GRASS || map == MapColor.PLANT) map = MapColor.DIRT;
		int c = map.col;
		return c == 0 ? 0x8A7A64 : c;
	}
}
