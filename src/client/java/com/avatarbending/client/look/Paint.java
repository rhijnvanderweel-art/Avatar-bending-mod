package com.avatarbending.client.look;

import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * One frame's brush (decision 139): a look picks a {@link Layer}, a form and an ink, and strokes shapes with it; the
 * corners go into one {@link Mesh} per layer. It knows where the eye is, what time it is and how light the place is, and
 * nothing of the game, so the same looks run in the offline preview (tools/look_preview).
 *
 * <p>What the colour means depends on the layer (see the shaders): for fire how hot, ragged and fast it is; for water its
 * light, foam and speed; for dust and light a tint. The alpha is how much is left of the shape: 1 whole, 0 gone.
 */
public final class Paint {
	/** Texels to a block, as the shaders know them. */
	public static final int G8 = 0, G12 = 1, G16 = 2, G24 = 3, G32 = 4, G48 = 5, G64 = 6, G96 = 7;

	/** A width (or radius) along a line: {@code f} 0 at its start to 1 at its end. */
	public interface Along {
		float at(float f);
	}

	/** A radius that also changes round the line: {@code a} 0 to 1 once round. */
	public interface Around {
		float at(float f, float a);
	}

	private final Mesh[] meshes = new Mesh[Layer.values().length];
	/** Where the eye is, in the space the look is drawn in. */
	public final Vector3f cam = new Vector3f();
	/** Ticks, running on smoothly between ticks. */
	public float time;
	/** How light it is here, 0 to 1 (fire and light ignore it). */
	public float light = 1f;
	/** What a hand or an arm carries: it never breaks up for being near the eye. */
	public boolean held;

	private Layer layer = Layer.FLAME;
	private int form, ink, grain = G16, seed, sheer;
	private boolean closed;
	private float twist, spin;
	private Stuff stuff;
	private float r = 0.5f, g = 0.5f, b = 0.5f, a0 = 1f, a1 = 1f;

	public Paint() {
		for (int i = 0; i < meshes.length; i++) meshes[i] = new Mesh();
	}

	public Paint begin(float cx, float cy, float cz, float time, float light) {
		for (Mesh m : meshes) m.clear();
		cam.set(cx, cy, cz);
		this.time = time;
		this.light = light;
		held = false;
		return this;
	}

	/**
	 * How big something round at this place may be, if it would like to be {@code size}, for whoever stands right beside
	 * it: never so big that nothing else is left to see. The others see all of it.
	 */
	public float room(float x, float y, float z, float size) {
		float dx = x - cam.x, dy = y - cam.y, dz = z - cam.z;
		return Math.min(size, 0.42f * (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
	}

	public Mesh mesh(Layer layer) {
		return meshes[layer.ordinal()];
	}

	/** Hands over what was drawn in a layer and goes on with {@code fresh} (the game draws a mesh later in the frame). */
	public Mesh take(Layer layer, Mesh fresh) {
		Mesh full = meshes[layer.ordinal()];
		meshes[layer.ordinal()] = fresh;
		fresh.clear();
		return full;
	}

	// ------------------------------------------------------------------ the pen

	/** Picks what to draw with; the rest of the pen goes back to plain. */
	public Paint use(Layer layer, int form, Ink ink) {
		this.layer = layer;
		this.form = form;
		this.ink = ink.ordinal();
		grain = G16;
		seed = sheer = 0;
		closed = false;
		twist = spin = 0f;
		r = g = b = 0.5f;
		if (layer == Layer.GLOW || layer == Layer.DUST) r = g = b = 1f;
		a0 = a1 = 1f;
		return this;
	}

	/**
	 * Picks blocks of the world to draw with ({@link Layer#BLOCK}): {@code form} as in the block shader, {@code glow} the ink
	 * of the light in its cracks and {@code heat} how much of it there is, 0 none to 3. The colour starts as the light here.
	 */
	public Paint block(int form, Stuff stuff, Ink glow, int heat) {
		use(Layer.BLOCK, form, glow);
		this.stuff = stuff;
		sheer = heat;
		r = g = b = light;
		return this;
	}

	public Paint grain(int grain) {
		this.grain = grain;
		return this;
	}

	public Paint seed(int seed) {
		this.seed = seed & 0x7FFF;
		return this;
	}

	/** How well one sees through it (water and wind): 0 hardly .. 3 almost not there. */
	public Paint sheer(int sheer) {
		this.sheer = Math.max(0, Math.min(3, sheer));
		return this;
	}

	public Paint tone(float r, float g, float b) {
		this.r = r;
		this.g = g;
		this.b = b;
		return this;
	}

	/** How much is left of it: 1 whole, 0 gone. */
	public Paint life(float a) {
		a0 = a1 = a;
		return this;
	}

	/** The same, changing from the start of a line to its end. */
	public Paint life(float start, float end) {
		a0 = start;
		a1 = end;
		return this;
	}

	/** Turns a body about its line: {@code twist} radians from its start to its end, and {@code spin} all of it. */
	public Paint twist(float twist, float spin) {
		this.twist = twist;
		this.spin = spin;
		return this;
	}

	private int argb(float a) {
		return b8(a) << 24 | b8(r) << 16 | b8(g) << 8 | b8(b);
	}

	private static int b8(float v) {
		return v <= 0f ? 0 : v >= 1f ? 255 : (int) (v * 255f + 0.5f);
	}

	private int code() {
		return (held ? 1 << 15 : 0) | sheer << 13 | (closed ? 1 << 12 : 0) | grain << 9 | form << 4 | ink;
	}

	private static int size(float half, float len) {
		return s16(half) | s16(len) << 16;
	}

	private static int s16(float v) {
		return Math.max(0, Math.min(32767, Math.round(v * 256f)));
	}

	private void corner(Mesh m, float x, float y, float z, float u, float v, float a, int size, float nx, float ny, float nz) {
		if (move != null) {
			P.set(x, y, z).mulPosition(move);
			N.set(nx, ny, nz).mulDirection(move).normalize();
			m.corner(P.x, P.y, P.z, u, v, argb(a), size, code() | seed << 16, N.x, N.y, N.z);
			return;
		}
		m.corner(x, y, z, u, v, argb(a), size, code() | seed << 16, nx, ny, nz);
	}

	// ------------------------------------------------------------------ a space of its own

	private final Vector3f P = new Vector3f(), N = new Vector3f();
	private Matrix4f move;

	/** Drawing in a space of its own (a hand's, a bow's) until {@link #back}. */
	public final class Move {
		private final Matrix4f was;
		private final Vector3f eye = new Vector3f();

		private Move(Matrix4f to) {
			was = move;
			eye.set(cam);
			move = was == null ? to : new Matrix4f(was).mul(to);
			new Matrix4f(move).invert().transformPosition(cam.set(0f, 0f, 0f));
		}

		public void back() {
			move = was;
			cam.set(eye);
		}
	}

	/**
	 * From here on the look is drawn in the space {@code to} carries into the one it is drawn in now (at first the brush's
	 * own, whose origin is the eye).
	 */
	public Move move(Matrix4f to) {
		return new Move(new Matrix4f(to));
	}

	public Move move(float x, float y, float z) {
		return new Move(new Matrix4f().translation(x, y, z));
	}

	// ------------------------------------------------------------------ flat shapes

	/** A flat card: its middle, its half sides (r across, u along; v runs from -u to +u). */
	public void card(float x, float y, float z, float rx, float ry, float rz, float ux, float uy, float uz) {
		Mesh m = mesh(layer);
		float hw = len(rx, ry, rz), hh = len(ux, uy, uz);
		if (hw < 1e-4f || hh < 1e-4f) return;
		float nx = ry * uz - rz * uy, ny = rz * ux - rx * uz, nz = rx * uy - ry * ux;
		float nl = 1f / Math.max(1e-6f, len(nx, ny, nz));
		nx *= nl;
		ny *= nl;
		nz *= nl;
		int size = size(hw, hh * 2f);
		corner(m, x - rx - ux, y - ry - uy, z - rz - uz, -hw, 0f, a0, size, nx, ny, nz);
		corner(m, x + rx - ux, y + ry - uy, z + rz - uz, hw, 0f, a0, size, nx, ny, nz);
		corner(m, x + rx + ux, y + ry + uy, z + rz + uz, hw, hh * 2f, a1, size, nx, ny, nz);
		corner(m, x - rx + ux, y - ry + uy, z - rz + uz, -hw, hh * 2f, a1, size, nx, ny, nz);
	}

	/** A card always facing the eye, turned by {@code roll} (radians). */
	public void face(float x, float y, float z, float hw, float hh, float roll) {
		float fx = cam.x - x, fy = cam.y - y, fz = cam.z - z;
		float fl = len(fx, fy, fz);
		if (fl < 1e-4f) return;
		fx /= fl;
		fy /= fl;
		fz /= fl;
		// the card's right: level, square to the line to the eye
		float rx = fz, rz = -fx;
		float rl = (float) Math.sqrt(rx * rx + rz * rz);
		if (rl < 1e-3f) {
			rx = 1f;
			rz = 0f;
			rl = 1f;
		}
		rx /= rl;
		rz /= rl;
		float ux = fy * rz, uy = fz * rx - fx * rz, uz = -fy * rx;
		float c = (float) Math.cos(roll), s = (float) Math.sin(roll);
		card(x, y, z, (rx * c + ux * s) * hw, uy * s * hw, (rz * c + uz * s) * hw, (ux * c - rx * s) * hh, uy * c * hh, (uz * c - rz * s) * hh);
	}

	/** A card standing on its root {@code (x, y, z)} and growing along {@code (dx, dy, dz)}, turned to the eye about that line. */
	public void stand(float x, float y, float z, float dx, float dy, float dz, float hw) {
		float ex = cam.x - (x + dx * 0.5f), ey = cam.y - (y + dy * 0.5f), ez = cam.z - (z + dz * 0.5f);
		float rx = dy * ez - dz * ey, ry = dz * ex - dx * ez, rz = dx * ey - dy * ex;
		float l = len(rx, ry, rz);
		if (l < 1e-5f) return;
		l = hw / l;
		card(x + dx * 0.5f, y + dy * 0.5f, z + dz * 0.5f, rx * l, ry * l, rz * l, dx * 0.5f, dy * 0.5f, dz * 0.5f);
	}

	/** A flat card lying level on the ground, turned by {@code yaw}. */
	public void flat(float x, float y, float z, float hw, float hh, float yaw) {
		float c = (float) Math.cos(yaw), s = (float) Math.sin(yaw);
		card(x, y, z, c * hw, 0f, -s * hw, -s * hh, 0f, -c * hh);
	}

	/**
	 * One piece of a picture that lies over many blocks ({@link Decal}): four corners (x, y, z of each) with the place each
	 * has in the picture, in blocks from its middle; {@code reach} is half the picture's width.
	 */
	public void patch(float[] at, float[] uv, float reach, float nx, float ny, float nz) {
		Mesh m = mesh(layer);
		int size = size(reach, reach * 2f);
		for (int i = 0; i < 4; i++) corner(m, at[i * 3], at[i * 3 + 1], at[i * 3 + 2], uv[i * 2], uv[i * 2 + 1], a0, size, nx, ny, nz);
	}

	/**
	 * One flat side of a piece of earth, drawn with the picture of that side ({@link Stuff#TOP}, ...) of the blocks picked by
	 * {@link #block}: four corners (x, y, z of each) and their places on the picture in blocks, v upwards; the picture
	 * repeats every block, so its pixels are as big as those of the ground.
	 */
	public void tile(float[] at, float[] uv, int side, float nx, float ny, float nz) {
		Mesh m = mesh(Layer.BLOCK);
		int t = stuff.tint[side], where = stuff.at[side], code = code(), sd = (seed & 0x7FF) << 4 | stuff.log[side];
		int argb = b8(a0) << 24 | b8(r * (t >> 16 & 255) / 255f) << 16 | b8(g * (t >> 8 & 255) / 255f) << 8 | b8(b * (t & 255) / 255f);
		if (move != null) {
			N.set(nx, ny, nz).mulDirection(move).normalize();
			nx = N.x;
			ny = N.y;
			nz = N.z;
		}
		for (int i = 0; i < 4; i++) {
			P.set(at[i * 3], at[i * 3 + 1], at[i * 3 + 2]);
			if (move != null) P.mulPosition(move);
			m.corner(P.x, P.y, P.z, uv[i * 2], uv[i * 2 + 1], argb, where, code | sd << 16, nx, ny, nz);
		}
	}

	// ------------------------------------------------------------------ along a line

	/** A band along a line, always turned to the eye. */
	public void ribbon(Path p, Along half) {
		band(p, half, null);
	}

	/**
	 * A band along a line whose flat side faces {@code normal} (or, with null, the eye). Its corners carry the direction
	 * across the band (towards x = 1), so a shader can light it as if it were round.
	 */
	public void band(Path p, Along half, Vector3f normal) {
		if (p.size < 2) return;
		Mesh m = mesh(layer);
		float len = p.length();
		float lx = 0, ly = 0, lz = 0, lsx = 0, lsy = 0, lsz = 0, lu = 0, lv = 0, la = 0;
		float ox = 0, oy = 0, oz = 0;
		for (int i = 0; i < p.size; i++) {
			float f = len < 1e-6f ? 0f : p.at[i] / len;
			float ex, ey, ez;
			if (normal == null) {
				ex = cam.x - p.x[i];
				ey = cam.y - p.y[i];
				ez = cam.z - p.z[i];
			} else {
				ex = normal.x;
				ey = normal.y;
				ez = normal.z;
			}
			float sx = p.ty[i] * ez - p.tz[i] * ey, sy = p.tz[i] * ex - p.tx[i] * ez, sz = p.tx[i] * ey - p.ty[i] * ex;
			float l = len(sx, sy, sz);
			if (l < 1e-5f) {
				sx = ox;
				sy = oy;
				sz = oz;
			} else {
				sx /= l;
				sy /= l;
				sz /= l;
			}
			ox = sx;
			oy = sy;
			oz = sz;
			float w = half.at(f), a = a0 + (a1 - a0) * f;
			if (i > 0 && (w > 1e-4f || lu > 1e-4f)) {
				int s0 = size(lu, len), s1 = size(w, len);
				corner(m, lx - lsx * lu, ly - lsy * lu, lz - lsz * lu, -lu, lv, la, s0, lsx, lsy, lsz);
				corner(m, lx + lsx * lu, ly + lsy * lu, lz + lsz * lu, lu, lv, la, s0, lsx, lsy, lsz);
				corner(m, p.x[i] + sx * w, p.y[i] + sy * w, p.z[i] + sz * w, w, p.at[i], a, s1, sx, sy, sz);
				corner(m, p.x[i] - sx * w, p.y[i] - sy * w, p.z[i] - sz * w, -w, p.at[i], a, s1, sx, sy, sz);
			}
			lx = p.x[i];
			ly = p.y[i];
			lz = p.z[i];
			lsx = sx;
			lsy = sy;
			lsz = sz;
			lu = w;
			lv = p.at[i];
			la = a;
		}
	}

	// ------------------------------------------------------------------ closed bodies

	private static final int ROWS = Path.MAX, COLS = 40;
	private final float[] gx = new float[ROWS * (COLS + 1)], gy = new float[ROWS * (COLS + 1)], gz = new float[ROWS * (COLS + 1)];
	private final float[] gn = new float[ROWS * (COLS + 1) * 3];

	/**
	 * A closed body round a line: {@code radius} gives how far its skin lies from the line at each point along and round.
	 * {@code girth} is the radius its pixels are laid out for (its widest, usually), so the grain stays even.
	 */
	public void body(Path p, int sides, float girth, Around radius) {
		if (p.size < 2) return;
		closed = true;
		sides = Math.min(COLS, sides);
		int rows = p.size, w = sides + 1;
		float len = Math.max(1e-4f, p.length());
		for (int i = 0; i < rows; i++) {
			float f = p.at[i] / len;
			for (int j = 0; j < sides; j++) {
				float a = j / (float) sides, t = a * TAU + twist * f + spin;
				float c = (float) Math.cos(t), s = (float) Math.sin(t), rr = radius.at(f, a);
				int k = i * w + j;
				gx[k] = p.x[i] + (p.nx[i] * c + p.bx[i] * s) * rr;
				gy[k] = p.y[i] + (p.ny[i] * c + p.by[i] * s) * rr;
				gz[k] = p.z[i] + (p.nz[i] * c + p.bz[i] * s) * rr;
			}
			int k = i * w;
			gx[k + sides] = gx[k];
			gy[k + sides] = gy[k];
			gz[k + sides] = gz[k];
		}
		float around = girth * TAU;
		skin(rows, sides, true, around, len, p.at);
	}

	private static final float TAU = (float) (Math.PI * 2.0);

	/** A free sheet: the caller fills the grid ({@link #point}) of rows by columns, then calls this. */
	public void sheet(int rows, int cols, float width, float length) {
		closed = false;
		skin(rows, cols, false, width, length, null);
	}

	/** The same, seen from both sides (water shows only its outside otherwise). */
	public void curtain(int rows, int cols, float width, float length) {
		closed = false;
		both = true;
		skin(rows, cols, false, width, length, null);
		both = false;
	}

	private boolean both;

	/** Sets one point of the sheet {@link #sheet} is about to draw. */
	public void point(int row, int col, int cols, float x, float y, float z) {
		int k = row * (cols + 1) + col;
		gx[k] = x;
		gy[k] = y;
		gz[k] = z;
	}

	private void skin(int rows, int cols, boolean wrap, float around, float len, float[] at) {
		int w = cols + 1;
		Mesh m = mesh(layer);
		for (int i = 0; i < rows; i++) {
			int up = Math.min(rows - 1, i + 1) * w, dn = Math.max(0, i - 1) * w;
			for (int j = 0; j <= cols; j++) {
				int jr = wrap ? (j + 1 > cols ? 1 : j + 1) : Math.min(cols, j + 1);
				int jl = wrap ? (j == 0 ? cols - 1 : j - 1) : Math.max(0, j - 1);
				float ax = gx[i * w + jr] - gx[i * w + jl], ay = gy[i * w + jr] - gy[i * w + jl], az = gz[i * w + jr] - gz[i * w + jl];
				if (ax * ax + ay * ay + az * az < 1e-9f) {
					// a pole: use the ring next to it
					int o = (i == 0 ? 1 : i - 1) * w;
					ax = gx[o + jr] - gx[o + jl];
					ay = gy[o + jr] - gy[o + jl];
					az = gz[o + jr] - gz[o + jl];
				}
				float bx = gx[up + j] - gx[dn + j], by = gy[up + j] - gy[dn + j], bz = gz[up + j] - gz[dn + j];
				float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
				float l = len(nx, ny, nz);
				l = l < 1e-9f ? 0f : 1f / l;
				int k = (i * w + j) * 3;
				gn[k] = nx * l;
				gn[k + 1] = ny * l;
				gn[k + 2] = nz * l;
			}
		}
		int size = size(around * 0.5f, len);
		for (int i = 0; i < rows - 1; i++) {
			float v0 = at != null ? at[i] : len * i / (rows - 1), v1 = at != null ? at[i + 1] : len * (i + 1) / (rows - 1);
			float al = a0 + (a1 - a0) * v0 / len, ah = a0 + (a1 - a0) * v1 / len;
			for (int j = 0; j < cols; j++) {
				float u0 = (j / (float) cols - 0.5f) * around, u1 = ((j + 1) / (float) cols - 0.5f) * around;
				grid(m, i * w + j, u0, v0, al, size);
				grid(m, i * w + j + 1, u1, v0, al, size);
				grid(m, i * w + w + j + 1, u1, v1, ah, size);
				grid(m, i * w + w + j, u0, v1, ah, size);
				if (!both) continue;
				back(m, i * w + j + 1, u1, v0, al, size);
				back(m, i * w + j, u0, v0, al, size);
				back(m, i * w + w + j, u0, v1, ah, size);
				back(m, i * w + w + j + 1, u1, v1, ah, size);
			}
		}
	}

	private void grid(Mesh m, int k, float u, float v, float a, int size) {
		corner(m, gx[k], gy[k], gz[k], u, v, a, size, gn[k * 3], gn[k * 3 + 1], gn[k * 3 + 2]);
	}

	private void back(Mesh m, int k, float u, float v, float a, int size) {
		corner(m, gx[k], gy[k], gz[k], u, v, a, size, -gn[k * 3], -gn[k * 3 + 1], -gn[k * 3 + 2]);
	}

	/** One flat triangle or quad of a cut body with its own direction; {@code half} is its half width at each end. */
	public void facet(float[] q, float half0, float half1, float v0, float v1, float len) {
		Mesh m = mesh(layer);
		float ax = q[3] - q[0], ay = q[4] - q[1], az = q[5] - q[2], bx = q[9] - q[0], by = q[10] - q[1], bz = q[11] - q[2];
		float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
		float l = 1f / Math.max(1e-9f, len(nx, ny, nz));
		nx *= l;
		ny *= l;
		nz *= l;
		int s0 = size(half0, len), s1 = size(half1, len);
		corner(m, q[0], q[1], q[2], -half0, v0, a0, s0, nx, ny, nz);
		corner(m, q[3], q[4], q[5], half0, v0, a0, s0, nx, ny, nz);
		corner(m, q[6], q[7], q[8], half1, v1, a1, s1, nx, ny, nz);
		corner(m, q[9], q[10], q[11], -half1, v1, a1, s1, nx, ny, nz);
	}

	private static float len(float x, float y, float z) {
		return (float) Math.sqrt(x * x + y * y + z * z);
	}
}
