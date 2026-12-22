package com.avatarbending.client.look;

import java.util.Arrays;

/**
 * The corners of one {@link Layer}'s quads in a frame (decision 139), four to a quad, kept in plain arrays that are used
 * again every frame. Each corner: where it is, where it lies on its surface in blocks ({@code u} across, {@code v} along),
 * its colour (the light on it, and its life as alpha), the half width and length of the shape it belongs to, a code (ink,
 * shape, texels per block), a seed and the surface's direction.
 */
public final class Mesh {
	/** x, y, z, u, v, nx, ny, nz. */
	public static final int FLOATS = 8;
	/** argb, width and length (two shorts), code and seed (two shorts). */
	public static final int INTS = 3;

	private float[] f = new float[4 * 64 * FLOATS];
	private int[] n = new int[4 * 64 * INTS];
	private int count;

	public void clear() {
		count = 0;
	}

	public boolean isEmpty() {
		return count == 0;
	}

	/** Corners so far (four to a quad). */
	public int count() {
		return count;
	}

	public void corner(float x, float y, float z, float u, float v, int argb, int size, int code, float nx, float ny, float nz) {
		int a = count * FLOATS, b = count * INTS;
		if (a + FLOATS > f.length) {
			f = Arrays.copyOf(f, f.length * 2);
			n = Arrays.copyOf(n, n.length * 2);
		}
		f[a] = x;
		f[a + 1] = y;
		f[a + 2] = z;
		f[a + 3] = u;
		f[a + 4] = v;
		f[a + 5] = nx;
		f[a + 6] = ny;
		f[a + 7] = nz;
		n[b] = argb;
		n[b + 1] = size;
		n[b + 2] = code;
		count++;
	}

	public float[] floats() {
		return f;
	}

	public int[] ints() {
		return n;
	}
}
