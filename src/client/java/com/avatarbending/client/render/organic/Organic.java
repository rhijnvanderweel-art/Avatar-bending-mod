package com.avatarbending.client.render.organic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * Smooth, living shapes for the water and earth moves (decision 130: the owner asked for water and earth to be revamped,
 * not just given new effects). Until round 21 every water and earth body was built from boxes; these are real surfaces,
 * rebuilt every frame so they can move:
 * <ul>
 * <li>{@link #tube}: a round tube along a curve, its radius changing along it (a whip, a jet, a stream, a spout), the
 * texture running along it so the water flows;</li>
 * <li>{@link #blob}: a ball whose surface heaves (water gathering, a hanging drop, a jet's churning head);</li>
 * <li>{@link #lens}: a round sheet bulging forward with rings rippling out over it (the Tide Shield);</li>
 * <li>{@link #sheet}: a sheet through a grid of points (the Crashing Wave's curl);</li>
 * <li>{@link #crystal}: a long pointed crystal of ice with flat faces;</li>
 * <li>{@link #rock}: a rough rock, lumpy and faceted, its texture wrapped round it.</li>
 * </ul>
 * Water is see-through and brighter where its surface is seen edge-on (a rim, as real water looks), which needs the
 * eye's position in the shape's own coordinates ({@code eye}). Vertices are quads (the entity render types).
 */
public final class Organic {
	public static final Identifier FLOW = AvatarBending.id("textures/entity/water/flow.png");
	public static final Identifier FOAM = AvatarBending.id("textures/entity/water/foam.png");
	public static final Identifier CRYSTAL = AvatarBending.id("textures/entity/water/crystal.png");
	public static final Identifier BOULDER = AvatarBending.id("textures/entity/earth/boulder.png");

	private Organic() {
	}

	/** A colour brightened towards white and made more solid where the surface is seen edge-on. */
	static int shade(int argb, float rim, float nx, float ny, float nz, float vx, float vy, float vz) {
		if (rim <= 0f) return argb;
		float vl = Mth.sqrt(vx * vx + vy * vy + vz * vz);
		float edge = vl < 1e-4f ? 0f : 1f - Math.abs((nx * vx + ny * vy + nz * vz) / vl);
		float k = rim * edge * edge;
		int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
		a = Math.min(255, (int) (a * (0.7f + 0.3f * edge) + 90 * k));
		r = (int) (r + (255 - r) * k);
		g = (int) (g + (255 - g) * k);
		bl = (int) (bl + (255 - bl) * k);
		return a << 24 | r << 16 | g << 8 | bl;
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer b, float x, float y, float z, float u, float v, int argb, int light,
			float nx, float ny, float nz) {
		b.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	// ------------------------------------------------------------------ tube

	/**
	 * A tube along {@code pts} (at least two), radius {@code radii[i]} at each. Around it the texture's u runs
	 * {@code uRepeat} times; along it v = distance * {@code vScale} + {@code vOffset} (scroll vOffset to make it flow).
	 */
	public static void tube(PoseStack.Pose p, VertexConsumer b, Vec3[] pts, float[] radii, int sides, float uRepeat, float vScale,
			float vOffset, int argb, float rim, Vec3 eye, int light) {
		int n = pts.length;
		if (n < 2) return;
		Vec3[] tan = new Vec3[n], nor = new Vec3[n], bin = new Vec3[n];
		for (int i = 0; i < n; i++) {
			Vec3 d = pts[Math.min(n - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
			tan[i] = d.lengthSqr() < 1e-10 ? (i > 0 ? tan[i - 1] : new Vec3(0, 0, 1)) : d.normalize();
		}
		// parallel transport: the frame turns with the curve, never flipping
		Vec3 up = Math.abs(tan[0].y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		nor[0] = up.subtract(tan[0].scale(up.dot(tan[0]))).normalize();
		for (int i = 1; i < n; i++) {
			Vec3 m = nor[i - 1].subtract(tan[i].scale(nor[i - 1].dot(tan[i])));
			nor[i] = m.lengthSqr() < 1e-10 ? nor[i - 1] : m.normalize();
		}
		for (int i = 0; i < n; i++) bin[i] = tan[i].cross(nor[i]);
		float[] along = new float[n];
		for (int i = 1; i < n; i++) along[i] = along[i - 1] + (float) pts[i].distanceTo(pts[i - 1]);
		for (int i = 0; i < n - 1; i++) {
			for (int k = 0; k < sides; k++) {
				ring(p, b, pts, radii, nor, bin, along, i, k, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i, k + 1, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i + 1, k + 1, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i + 1, k, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
			}
		}
	}

	private static void ring(PoseStack.Pose p, VertexConsumer b, Vec3[] pts, float[] radii, Vec3[] nor, Vec3[] bin, float[] along, int i,
			int k, int sides, float uRepeat, float vScale, float vOffset, int argb, float rim, Vec3 eye, int light) {
		double a = 2 * Math.PI * k / sides;
		double c = Math.cos(a), s = Math.sin(a);
		float nx = (float) (nor[i].x * c + bin[i].x * s), ny = (float) (nor[i].y * c + bin[i].y * s), nz = (float) (nor[i].z * c + bin[i].z * s);
		float r = radii[i];
		float x = (float) pts[i].x + nx * r, y = (float) pts[i].y + ny * r, z = (float) pts[i].z + nz * r;
		int col = shade(argb, rim, nx, ny, nz, (float) eye.x - x, (float) eye.y - y, (float) eye.z - z);
		vertex(p, b, x, y, z, uRepeat * k / sides, along[i] * vScale + vOffset, col, light, nx, ny, nz);
	}

	// ------------------------------------------------------------------ blob

	/**
	 * A ball round (cx, cy, cz) whose surface heaves: radius {@code radius} times one plus {@code wobble} times a few
	 * travelling bumps (their pattern from {@code seed}, moving with {@code time}).
	 */
	public static void blob(PoseStack.Pose p, VertexConsumer b, float cx, float cy, float cz, float radius, float wobble, float time,
			int seed, int rings, int segs, float uRepeat, float vOffset, int argb, float rim, Vec3 eye, int light) {
		float[][][] pos = new float[rings + 1][segs + 1][];
		for (int i = 0; i <= rings; i++) {
			double th = Math.PI * i / rings;
			for (int j = 0; j <= segs; j++) {
				double ph = 2 * Math.PI * j / segs;
				double sx = Math.sin(th) * Math.cos(ph), sy = Math.cos(th), sz = Math.sin(th) * Math.sin(ph);
				double bump = Math.sin(3 * ph + time * 0.21 + seed) * Math.sin(2 * th + time * 0.17)
						+ 0.6 * Math.sin(5 * ph - time * 0.33 + seed * 1.7) * Math.sin(4 * th + time * 0.27 + seed)
						+ 0.4 * Math.sin(7 * th + 2 * ph + time * 0.4);
				double r = radius * (1 + wobble * bump / 2.0);
				pos[i][j] = new float[]{(float) (cx + sx * r), (float) (cy + sy * r), (float) (cz + sz * r), (float) sx, (float) sy, (float) sz};
			}
		}
		grid(p, b, pos, rings, segs, uRepeat, 1f, vOffset, argb, rim, eye, light, true);
	}

	/** Quads through a grid of {x, y, z, (nx, ny, nz)} points; normals from the grid when {@code given} is false. */
	private static void grid(PoseStack.Pose p, VertexConsumer b, float[][][] pos, int rows, int cols, float uRepeat, float vRepeat,
			float vOffset, int argb, float rim, Vec3 eye, int light, boolean given) {
		for (int i = 0; i < rows; i++) {
			for (int j = 0; j < cols; j++) {
				corner(p, b, pos, i, j, rows, cols, uRepeat, vRepeat, vOffset, argb, rim, eye, light, given);
				corner(p, b, pos, i + 1, j, rows, cols, uRepeat, vRepeat, vOffset, argb, rim, eye, light, given);
				corner(p, b, pos, i + 1, j + 1, rows, cols, uRepeat, vRepeat, vOffset, argb, rim, eye, light, given);
				corner(p, b, pos, i, j + 1, rows, cols, uRepeat, vRepeat, vOffset, argb, rim, eye, light, given);
			}
		}
	}

	private static void corner(PoseStack.Pose p, VertexConsumer b, float[][][] pos, int i, int j, int rows, int cols, float uRepeat,
			float vRepeat, float vOffset, int argb, float rim, Vec3 eye, int light, boolean given) {
		float[] q = pos[i][j];
		float nx, ny, nz;
		if (given) {
			nx = q[3];
			ny = q[4];
			nz = q[5];
		} else {
			float[] a = pos[Math.min(rows, i + 1)][j], c = pos[Math.max(0, i - 1)][j];
			float[] d = pos[i][Math.min(cols, j + 1)], e = pos[i][Math.max(0, j - 1)];
			float ux = a[0] - c[0], uy = a[1] - c[1], uz = a[2] - c[2];
			float vx = d[0] - e[0], vy = d[1] - e[1], vz = d[2] - e[2];
			nx = uy * vz - uz * vy;
			ny = uz * vx - ux * vz;
			nz = ux * vy - uy * vx;
			float l = Mth.sqrt(nx * nx + ny * ny + nz * nz);
			if (l < 1e-6f) {
				nx = 0;
				ny = 1;
				nz = 0;
			} else {
				nx /= l;
				ny /= l;
				nz /= l;
			}
		}
		int col = shade(argb, rim, nx, ny, nz, (float) eye.x - q[0], (float) eye.y - q[1], (float) eye.z - q[2]);
		vertex(p, b, q[0], q[1], q[2], uRepeat * j / cols, vRepeat * i / rows + vOffset, col, light, nx, ny, nz);
	}

	// ------------------------------------------------------------------ lens

	/**
	 * A round sheet of radius {@code radius} facing +Z, bulging forward by {@code bulge} in its middle, with rings of
	 * height {@code ripple} running out from the middle as {@code time} goes on, and its rim torn by {@code ragged} (0 for a
	 * clean edge).
	 */
	public static void lens(PoseStack.Pose p, VertexConsumer b, float radius, float bulge, float ripple, float ragged, float time, int rings,
			int segs, int argb, float rim, Vec3 eye, int light) {
		float[][][] pos = new float[rings + 1][segs + 1][];
		for (int i = 0; i <= rings; i++) {
			float t = i / (float) rings;
			for (int j = 0; j <= segs; j++) {
				double a = 2 * Math.PI * j / segs;
				float tear = ragged > 0 && i == rings ? 1f - ragged * (0.5f + 0.5f * Mth.sin((float) (a * 7 + time * 0.13))) : 1f;
				float r = radius * t * tear;
				float z = bulge * (1 - t * t) + ripple * Mth.sin(t * 14f - time * 0.35f) * (1 - t) ;
				pos[i][j] = new float[]{(float) Math.cos(a) * r, (float) Math.sin(a) * r, z};
			}
		}
		grid(p, b, pos, rings, segs, 2f, 2f, time * 0.01f, argb, rim, eye, light, false);
	}

	// ------------------------------------------------------------------ sheet

	/** A sheet through {@code pts[row][col]} ({x, y, z} each), normals from the grid; v scrolls by {@code vOffset}. */
	public static void sheet(PoseStack.Pose p, VertexConsumer b, float[][][] pts, float uRepeat, float vRepeat, float vOffset, int argb,
			float rim, Vec3 eye, int light) {
		int rows = pts.length - 1, cols = pts[0].length - 1;
		if (rows < 1 || cols < 1) return;
		grid(p, b, pts, rows, cols, uRepeat, vRepeat, vOffset, argb, rim, eye, light, false);
	}

	// ------------------------------------------------------------------ crystal

	/**
	 * An ice crystal along +Z from 0 to {@code len}: {@code sides} flat faces, widest a third of the way, a long point at
	 * the far end and a short one at the near end.
	 */
	public static void crystal(PoseStack.Pose p, VertexConsumer b, float len, float radius, int sides, int argb, int light) {
		float[] zs = {0f, len * 0.22f, len * 0.62f, len};
		float[] rs = {0f, radius, radius * 0.82f, 0f};
		for (int s = 0; s < 3; s++) {
			for (int k = 0; k < sides; k++) {
				double a0 = 2 * Math.PI * k / sides, a1 = 2 * Math.PI * (k + 1) / sides, am = (a0 + a1) / 2;
				float nx = (float) Math.cos(am), ny = (float) Math.sin(am);
				float dz = (rs[s] - rs[s + 1]) / Math.max(1e-3f, zs[s + 1] - zs[s]);
				float nl = Mth.sqrt(1 + dz * dz);
				float fnx = nx / nl, fny = ny / nl, fnz = dz / nl;
				float u0 = k / (float) sides, u1 = (k + 1) / (float) sides;
				vertex(p, b, (float) Math.cos(a0) * rs[s], (float) Math.sin(a0) * rs[s], zs[s], u0, zs[s] / len, argb, light, fnx, fny, fnz);
				vertex(p, b, (float) Math.cos(a1) * rs[s], (float) Math.sin(a1) * rs[s], zs[s], u1, zs[s] / len, argb, light, fnx, fny, fnz);
				vertex(p, b, (float) Math.cos(a1) * rs[s + 1], (float) Math.sin(a1) * rs[s + 1], zs[s + 1], u1, zs[s + 1] / len, argb, light, fnx, fny, fnz);
				vertex(p, b, (float) Math.cos(a0) * rs[s + 1], (float) Math.sin(a0) * rs[s + 1], zs[s + 1], u0, zs[s + 1] / len, argb, light, fnx, fny, fnz);
			}
		}
	}

	// ------------------------------------------------------------------ rock

	/**
	 * A rough rock of about {@code radius}: a ball pushed in and out by a few lumps (from {@code seed}) and cut into
	 * facets by rounding its radius in steps of {@code facet}; the texture wraps round it {@code uvScale} times.
	 */
	public static void rock(PoseStack.Pose p, VertexConsumer b, float radius, int seed, float rough, float facet, float uvScale, int argb,
			int light) {
		int rings = 9, segs = 14;
		float[][][] pos = new float[rings + 1][segs + 1][];
		for (int i = 0; i <= rings; i++) {
			double th = Math.PI * i / rings;
			for (int j = 0; j <= segs; j++) {
				double ph = 2 * Math.PI * (j % segs) / segs;
				double sx = Math.sin(th) * Math.cos(ph), sy = Math.cos(th), sz = Math.sin(th) * Math.sin(ph);
				double lump = Math.sin(2.3 * sx * 3 + seed) * Math.cos(1.9 * sy * 3 + seed * 0.7) * Math.sin(2.7 * sz * 3 + seed * 1.3)
						+ 0.5 * Math.sin(5.1 * sx + 4.3 * sz + seed) * Math.cos(4.7 * sy + seed * 0.3);
				double r = radius * (1 + rough * lump);
				if (facet > 0) r = Math.round(r / facet) * facet * 0.5 + r * 0.5;
				pos[i][j] = new float[]{(float) (sx * r), (float) (sy * r), (float) (sz * r)};
			}
		}
		grid(p, b, pos, rings, segs, uvScale * 2, uvScale, 0f, argb, 0f, Vec3.ZERO, light, false);
	}

	/**
	 * A rough block of earth or rock one block across (half size 0.5 round the origin): a box with rounded edges (a
	 * superellipsoid) whose faces bulge and dip, each {@code seed} its own shape; {@code rough} how lumpy. The Earth
	 * Wave's heaved blocks and the Titan Wall's quarried ones (decision 130: they were plain boxes).
	 */
	public static void block(PoseStack.Pose p, VertexConsumer b, int seed, float rough, float uvScale, int argb, int light) {
		int rings = 10, segs = 16;
		float[][][] pos = new float[rings + 1][segs + 1][];
		for (int i = 0; i <= rings; i++) {
			double th = Math.PI * i / rings;
			for (int j = 0; j <= segs; j++) {
				// the corners on the diagonals, so each face gets a column of the grid
				double ph = 2 * Math.PI * (j % segs) / segs + Math.PI / segs;
				double sx = Math.sin(th) * Math.cos(ph), sy = Math.cos(th), sz = Math.sin(th) * Math.sin(ph);
				double box = Math.pow(Math.pow(Math.abs(sx), 6) + Math.pow(Math.abs(sy), 6) + Math.pow(Math.abs(sz), 6), -1.0 / 6);
				double lump = Math.sin(6.1 * sx + seed) * Math.cos(5.3 * sy + seed * 0.7) * Math.sin(5.7 * sz + seed * 1.3)
						+ 0.4 * Math.sin(11.3 * sx + 9.1 * sz + seed * 2.1) * Math.cos(10.7 * sy + seed);
				double r = 0.5 * box * (1 + rough * lump);
				pos[i][j] = new float[]{(float) (sx * r), (float) (sy * r), (float) (sz * r)};
			}
		}
		grid(p, b, pos, rings, segs, uvScale * 2, uvScale, 0f, argb, 0f, Vec3.ZERO, light, false);
	}
}
