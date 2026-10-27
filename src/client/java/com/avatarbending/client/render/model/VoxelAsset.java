package com.avatarbending.client.render.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * A shape modelled in Blender and turned into blocks (decision 113): the cells of a grid, written by
 * {@code tools/blender/abx.py} as a {@code .abv} file under {@code assets/avatarbending/models/voxel/}. Per cell its
 * position, a build order (0-255: the shape grows by showing every cell up to a threshold), a material region (0-255,
 * smooth noise) and its depth below the surface. {@link #faces} lists the faces that show at a build threshold: those
 * whose neighbour is not built yet. Loaded once; null when the file cannot be read.
 */
public final class VoxelAsset {
	private static final Map<Identifier, VoxelAsset> CACHE = new HashMap<>();
	/** Neighbour offsets, in the order of {@link net.minecraft.core.Direction}: down, up, north, south, west, east. */
	public static final int[][] DIRS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

	public final int size;
	/** The radius the shape was modelled at, in cells. */
	public final float radius;
	public final int count;
	public final int[] x;
	public final int[] y;
	public final int[] z;
	public final int[] order;
	public final int[] region;
	public final int[] depth;
	/** Cell index + 1 at each grid position (0 = empty). */
	private final int[] grid;
	private int cachedThreshold = -1;
	private int[] cachedFaces = new int[0];

	private VoxelAsset(int size, float radius, int count, int[] x, int[] y, int[] z, int[] order, int[] region, int[] depth) {
		this.size = size;
		this.radius = radius;
		this.count = count;
		this.x = x;
		this.y = y;
		this.z = z;
		this.order = order;
		this.region = region;
		this.depth = depth;
		this.grid = new int[size * size * size];
		for (int i = 0; i < count; i++) grid[(x[i] * size + y[i]) * size + z[i]] = i + 1;
	}

	public static VoxelAsset get(Identifier id) {
		if (CACHE.containsKey(id)) return CACHE.get(id);
		VoxelAsset shape = null;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
			shape = read(new DataInputStream(new BufferedInputStream(in)));
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the voxel shape {}: {}", id, e.toString());
		}
		CACHE.put(id, shape);
		return shape;
	}

	private static VoxelAsset read(DataInputStream in) throws IOException {
		byte[] magic = new byte[4];
		in.readFully(magic);
		if (magic[0] != 'A' || magic[1] != 'B' || magic[2] != 'V' || magic[3] != '1') throw new IOException("not an ABV1 shape");
		int size = in.readInt();
		float radius = in.readFloat();
		int count = in.readInt();
		if (size < 2 || size > 255 || count < 1 || count > size * size * size) throw new IOException("bad shape header");
		int[] x = new int[count], y = new int[count], z = new int[count], order = new int[count], region = new int[count], depth = new int[count];
		for (int i = 0; i < count; i++) {
			x[i] = in.readUnsignedByte();
			y[i] = in.readUnsignedByte();
			z[i] = in.readUnsignedByte();
			order[i] = in.readUnsignedByte();
			region[i] = in.readUnsignedByte();
			depth[i] = in.readUnsignedByte();
			if (x[i] >= size || y[i] >= size || z[i] >= size) throw new IOException("cell outside the grid");
		}
		return new VoxelAsset(size, radius, count, x, y, z, order, region, depth);
	}

	private boolean built(int cx, int cy, int cz, int threshold) {
		if (cx < 0 || cy < 0 || cz < 0 || cx >= size || cy >= size || cz >= size) return false;
		int i = grid[(cx * size + cy) * size + cz];
		return i != 0 && order[i - 1] <= threshold;
	}

	/**
	 * The faces showing with every cell up to {@code threshold} built, each packed as cell index * 8 + direction
	 * (a {@link #DIRS} index). Cached for the last threshold asked.
	 */
	public int[] faces(int threshold) {
		if (threshold == cachedThreshold) return cachedFaces;
		int[] out = new int[1024];
		int n = 0;
		for (int i = 0; i < count; i++) {
			if (order[i] > threshold) continue;
			for (int d = 0; d < 6; d++) {
				if (built(x[i] + DIRS[d][0], y[i] + DIRS[d][1], z[i] + DIRS[d][2], threshold)) continue;
				if (n == out.length) out = java.util.Arrays.copyOf(out, n * 2);
				out[n++] = i * 8 + d;
			}
		}
		cachedThreshold = threshold;
		cachedFaces = java.util.Arrays.copyOf(out, n);
		return cachedFaces;
	}
}
