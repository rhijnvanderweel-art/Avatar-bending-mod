package com.avatarbending.ability.koizilla;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * The shape of the Koizilla's water form (decision 128), worked out the same way on the server (where it can be hit)
 * and on every client (where it is drawn). It is a mass of water lying round the player's feet, longer along the way
 * it faces. It is as big as the player chose with the mouse wheel, but never bigger than the space round it allows.
 *
 * <p>{@link #DIRS} rays from its middle, at two heights, find the walls round it. In each direction the water reaches
 * no further than the first wall, so in a tunnel it lies along the tunnel, and in a gap a block high it squeezes
 * flat. The player inside always fits, lying down, through any gap one block wide and one high. Clients also cut the
 * drawn water away wherever a block stands, so the water takes the shape of the space it is in.
 */
public final class WaterShape {
	/** Directions the space is measured in, evenly round the yaw (direction 0 is straight ahead). */
	public static final int DIRS = 16;
	/** How far the water reaches in each direction (blocks from the middle), and what it would without walls. */
	public final float[] radius = new float[DIRS], nominal = new float[DIRS];
	/** How tall it is above the feet, and what it would be under an open sky. */
	public float height, nominalHeight;
	/** Half its length and half its width without walls; the yaw (degrees) it was measured facing. */
	public float halfLength, halfWidth, yaw;

	private static final String CFG = "abilities.koizilla.water_form";

	/** Its length (along the way it faces), width and height without walls, for a size of 0..1. */
	public static float length(float size) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		return Mth.lerp(Mth.clamp(size, 0f, 1f), c.f("minLength"), c.f("maxLength"));
	}

	public static float width(float size) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		return Mth.lerp(Mth.clamp(size, 0f, 1f), c.f("minWidth"), c.f("maxWidth"));
	}

	public static float height(float size) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		return Mth.lerp(Mth.clamp(size, 0f, 1f), c.f("minHeight"), c.f("maxHeight"));
	}

	/** The world direction (x, z) of measuring direction {@code i} for a body facing {@code yawDeg}. */
	public static double dirX(int i, float yawDeg) {
		double a = Math.toRadians(yawDeg) + i * (Math.PI * 2 / DIRS);
		return -Math.sin(a);
	}

	public static double dirZ(int i, float yawDeg) {
		double a = Math.toRadians(yawDeg) + i * (Math.PI * 2 / DIRS);
		return Math.cos(a);
	}

	/**
	 * Measures the space round {@code feet} for water of {@code size} (0..1) facing {@code yawDeg}. Blocks that are not
	 * loaded count as walls (the server must never load a chunk for this).
	 */
	public void measure(Level level, Vec3 feet, float yawDeg, float size) {
		halfLength = length(size) * 0.5f;
		halfWidth = width(size) * 0.5f;
		nominalHeight = height(size);
		yaw = yawDeg;
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		double low = feet.y + 0.3, high = feet.y + Math.min(nominalHeight * 0.5, 2.5);
		for (int i = 0; i < DIRS; i++) {
			// the free reach of an ellipse halfLength long and halfWidth wide in this direction
			double a = i * (Math.PI * 2 / DIRS);
			double ca = Math.cos(a), sa = Math.sin(a);
			float nom = (float) (1.0 / Math.sqrt(ca * ca / (halfLength * halfLength) + sa * sa / (halfWidth * halfWidth)));
			nominal[i] = nom;
			double dx = dirX(i, yawDeg), dz = dirZ(i, yawDeg);
			// over a low wall the water spills on: the higher ray decides when it runs further
			float reach = Math.max(ray(level, p, feet.x, low, feet.z, dx, dz, nom), ray(level, p, feet.x, high, feet.z, dx, dz, nom));
			radius[i] = Math.max(0.45f, reach);
		}
		float up = 0.6f;
		for (double y = feet.y + 0.6; y < feet.y + nominalHeight; y += 0.5, up += 0.5f) {
			p.set(Mth.floor(feet.x), Mth.floor(y), Mth.floor(feet.z));
			if (solid(level, p)) break;
		}
		height = Math.max(0.6f, Math.min(nominalHeight, up));
	}

	/** How far from ({@code x}, {@code y}, {@code z}) along ({@code dx}, {@code dz}) the space is open, up to {@code max}. */
	private static float ray(Level level, BlockPos.MutableBlockPos p, double x, double y, double z, double dx, double dz, float max) {
		float t = 0.5f;
		for (; t < max; t += 0.5f) {
			p.set(Mth.floor(x + dx * t), Mth.floor(y), Mth.floor(z + dz * t));
			if (solid(level, p)) return Math.max(0f, t - 0.25f);
		}
		return max;
	}

	/** True where the water cannot be: a block it bumps into, or a place that is not loaded. */
	public static boolean solid(Level level, BlockPos p) {
		if (!level.isLoaded(p)) return true;
		return !level.getBlockState(p).getCollisionShape(level, p).isEmpty();
	}

	/** How far the water reaches at an angle {@code a} (radians from straight ahead), between the measured directions. */
	public float reach(double a) {
		double step = Math.PI * 2 / DIRS;
		double f = Math.floorMod((long) Math.floor(a / step), (long) DIRS);
		double t = a / step - Math.floor(a / step);
		int i = (int) f, j = (i + 1) % DIRS;
		// between two directions the reach blends as an ellipse does (by the inverse square), smoothly
		double s = t * t * (3 - 2 * t);
		double inv = (1 - s) / (radius[i] * radius[i]) + s / (radius[j] * radius[j]);
		return (float) (1.0 / Math.sqrt(inv));
	}

	/** The box round the water standing at {@code feet}: where it can be hit. */
	public AABB box(Vec3 feet) {
		double minX = -0.3, maxX = 0.3, minZ = -0.3, maxZ = 0.3;
		for (int i = 0; i < DIRS; i++) {
			double x = dirX(i, yaw) * radius[i], z = dirZ(i, yaw) * radius[i];
			minX = Math.min(minX, x);
			maxX = Math.max(maxX, x);
			minZ = Math.min(minZ, z);
			maxZ = Math.max(maxZ, z);
		}
		return new AABB(feet.x + minX, feet.y - 0.1, feet.z + minZ, feet.x + maxX, feet.y + height, feet.z + maxZ);
	}

	/** Copies another measure (clients keep the last one to blend from). */
	public void set(WaterShape o) {
		System.arraycopy(o.radius, 0, radius, 0, DIRS);
		System.arraycopy(o.nominal, 0, nominal, 0, DIRS);
		height = o.height;
		nominalHeight = o.nominalHeight;
		halfLength = o.halfLength;
		halfWidth = o.halfWidth;
		yaw = o.yaw;
	}

	/** Moves this shape {@code t} of the way towards {@code o} (clients smooth the water's changes of shape). */
	public void approach(WaterShape o, float t) {
		for (int i = 0; i < DIRS; i++) {
			radius[i] = Mth.lerp(t, radius[i], o.radius[i]);
			nominal[i] = o.nominal[i];
		}
		height = Mth.lerp(t, height, o.height);
		nominalHeight = o.nominalHeight;
		halfLength = o.halfLength;
		halfWidth = o.halfWidth;
		yaw = o.yaw;
	}
}
