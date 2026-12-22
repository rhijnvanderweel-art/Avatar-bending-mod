package com.avatarbending.client.look;

/**
 * The small things that fly off a bending move (decision 139): embers, licks of flame, smoke, drops, foam, mist, shards of
 * ice, frost, glints, dust, crumbs of ground and wisps of wind. Each is a few numbers that are moved every tick and drawn as
 * one or two shapes, so a move can throw hundreds. The oldest make room when there are too many.
 */
public final class Motes {
	/** What a mote is; how it falls, slows and how it is drawn. */
	public enum Kind {
		/** gravity (blocks/tick2), drag (kept speed per tick), bounces off the ground. */
		EMBER(0.006f, 0.93f, false, false),
		LICK(-0.012f, 0.90f, false, false),
		SMOKE(-0.004f, 0.90f, false, false),
		DROP(0.045f, 0.985f, true, true),
		FOAM(0.02f, 0.92f, true, true),
		MIST(-0.002f, 0.90f, false, true),
		SHARD(0.045f, 0.98f, true, false),
		FROST(0.004f, 0.90f, false, true),
		STAR(0f, 0.86f, false, true),
		DUST(-0.002f, 0.88f, false, false),
		CRUMB(0.055f, 0.98f, true, false),
		WISP(0f, 0.94f, false, true),
		LEAF(0.006f, 0.95f, true, false);

		final float gravity, drag;
		/** Stops or bounces on the ground; blends with the picture (and so has to know what it is seen through). */
		final boolean lands, blended;

		Kind(float gravity, float drag, boolean lands, boolean blended) {
			this.gravity = gravity;
			this.drag = drag;
			this.lands = lands;
			this.blended = blended;
		}
	}

	private static final int MOST = 4096;
	private static final Kind[] KINDS = Kind.values();
	private static final Ink[] INKS = Ink.values();

	private final double[] x = new double[MOST], y = new double[MOST], z = new double[MOST];
	private final float[] vx = new float[MOST], vy = new float[MOST], vz = new float[MOST];
	private final double[] ox = new double[MOST], oy = new double[MOST], oz = new double[MOST];
	private final float[] size = new float[MOST], life = new float[MOST];
	private final int[] age = new int[MOST], what = new int[MOST], seed = new int[MOST], tint = new int[MOST];
	private final float[] light = new float[MOST];
	private final boolean[] veiled = new boolean[MOST];
	private int count, next, seeds;
	/** The share of the motes that is really thrown (the player's effect quality). */
	public float share = 1f;

	public void clear() {
		count = 0;
		next = 0;
	}

	public int count() {
		return count;
	}

	/** Throws one mote. {@code life} in ticks, {@code size} in blocks (half its width). */
	public void add(Kind kind, Ink ink, double px, double py, double pz, double sx, double sy, double sz, float size, float life) {
		add(kind, ink, 0xFFFFFF, px, py, pz, sx, sy, sz, size, life);
	}

	/** The same in a colour (dust and crumbs take the ground's). */
	public void add(Kind kind, Ink ink, int rgb, double px, double py, double pz, double sx, double sy, double sz, float size, float life) {
		seeds++;
		if (share < 1f && Rand.f(seeds, 11) > share) return;
		int i;
		if (count < MOST) i = count++;
		else {
			i = next;
			next = (next + 1) % MOST;
		}
		x[i] = ox[i] = px;
		y[i] = oy[i] = py;
		z[i] = oz[i] = pz;
		vx[i] = (float) sx;
		vy[i] = (float) sy;
		vz[i] = (float) sz;
		this.size[i] = size;
		this.life[i] = Math.max(1f, life);
		age[i] = 0;
		what[i] = kind.ordinal() | ink.ordinal() << 8;
		tint[i] = rgb;
		seed[i] = Rand.i(seeds, 5) & 0x7FFF;
		light[i] = -1f;
	}

	public void tick(Ground ground) {
		for (int i = count - 1; i >= 0; i--) {
			if (++age[i] >= life[i]) {
				int last = --count;
				if (i != last) move(last, i);
				if (next > count) next = 0;
				continue;
			}
			Kind k = KINDS[what[i] & 255];
			if (ground != null && (light[i] < 0f || (age[i] + i & 7) == 0)) {
				light[i] = ground.light(x[i], y[i], z[i]);
				veiled[i] = k.blended && ground.veiledRoughly(x[i], y[i], z[i]);
			}
			ox[i] = x[i];
			oy[i] = y[i];
			oz[i] = z[i];
			vy[i] -= k.gravity;
			vx[i] *= k.drag;
			vy[i] *= k.drag;
			vz[i] *= k.drag;
			if (k == Kind.EMBER || k == Kind.LEAF || k == Kind.WISP) {
				float w = (age[i] + seed[i]) * 0.35f, m = k == Kind.EMBER ? 0.006f : 0.012f;
				vx[i] += (float) Math.sin(w) * m;
				vz[i] += (float) Math.cos(w * 1.3f) * m;
			}
			x[i] += vx[i];
			y[i] += vy[i];
			z[i] += vz[i];
			if (k.lands && ground != null && vy[i] < 0f && ground.solid(x[i], y[i], z[i])) {
				double top = ground.floor(ox[i], oy[i] + 0.1, oz[i]);
				y[i] = Double.isNaN(top) ? oy[i] : top + 0.01;
				if (k == Kind.DROP || k == Kind.FOAM) {
					life[i] = Math.min(life[i], age[i] + 2);
					vx[i] = vy[i] = vz[i] = 0f;
				} else {
					vy[i] *= -0.35f;
					vx[i] *= 0.6f;
					vz[i] *= 0.6f;
				}
			}
		}
	}

	private void move(int from, int to) {
		x[to] = x[from];
		y[to] = y[from];
		z[to] = z[from];
		ox[to] = ox[from];
		oy[to] = oy[from];
		oz[to] = oz[from];
		vx[to] = vx[from];
		vy[to] = vy[from];
		vz[to] = vz[from];
		size[to] = size[from];
		life[to] = life[from];
		age[to] = age[from];
		what[to] = what[from];
		seed[to] = seed[from];
		tint[to] = tint[from];
		light[to] = light[from];
		veiled[to] = veiled[from];
	}

	public void draw(Paint clear, Paint behind, float partial, double camX, double camY, double camZ) {
		for (int i = 0; i < count; i++) {
			Kind k = KINDS[what[i] & 255];
			Paint p = veiled[i] ? behind : clear;
			p.light = light[i] < 0f ? 1f : light[i];
			Ink ink = INKS[what[i] >> 8];
			float px = (float) (ox[i] + (x[i] - ox[i]) * partial - camX), py = (float) (oy[i] + (y[i] - oy[i]) * partial - camY),
					pz = (float) (oz[i] + (z[i] - oz[i]) * partial - camZ);
			float t = (age[i] + partial) / life[i];
			if (t >= 1f) continue;
			float s = size[i], left = 1f - t;
			// right before the eye they would only stand in the way: they fade out there
			float close = Rand.smooth(0.45f + s, 1.5f + s * 2f, (float) Math.sqrt(px * px + py * py + pz * pz));
			if (close < 0.05f) continue;
			int sd = seed[i];
			switch (k) {
				case EMBER -> p.use(Layer.FLAME, 3, ink).grain(Paint.G32).tone(0.5f + left * 0.2f, 0.5f, 0.5f).life(Math.min(1f, left * 1.6f))
						.face(px, py, pz, s, s, 0f);
				case LICK -> {
					float w = s * (0.45f + 0.55f * Rand.hump(t * 0.98f + 0.01f, 0.25f));
					p.use(Layer.FLAME, 1, ink).grain(Paint.G24).seed(sd).tone(0.55f - t * 0.25f, 0.55f, 0.3f).life(Math.min(1f, left * 1.35f));
					lean(p, px, py, pz, vx[i], vy[i] + 0.06f, vz[i], w, w * 3.1f);
				}
				case SMOKE -> p.use(Layer.DUST, 0, ink).grain(Paint.G16).seed(sd).tone(1f, 1f, 1f).life(Math.min(left, close))
						.face(px, py, pz, s * (0.5f + t * 0.9f), s * (0.5f + t * 0.9f), 0f);
				case DUST -> {
					float w = s * (0.45f + 0.75f * Rand.out(t, 2.2f));
					tint(p.use(Layer.DUST, 0, ink), tint[i], p.light).grain(w < 0.42f ? Paint.G24 : Paint.G16).seed(sd).life(Math.min(left, close));
					p.face(px, py, pz, w, w, 0f);
				}
				case MIST -> {
					float w = s * (0.6f + 0.9f * Rand.out(t, 2f));
					p.use(Layer.WIND, 3, ink).grain(w < 0.5f ? Paint.G24 : Paint.G16).seed(sd).tone(p.light, 1f, 0.5f).life(left * close).face(px, py, pz, w, w, 0f);
				}
				case DROP -> {
					float v = (float) Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);
					float w = s * (0.6f + 0.4f * left);
					p.use(Layer.WATER, 3, ink).grain(Paint.G32).seed(sd).tone(p.light, 0.3f, 0.5f);
					lean(p, px, py, pz, vx[i], vy[i], vz[i], w, w * (2f + Math.min(3f, v * 5f)));
				}
				case FOAM -> p.use(Layer.WATER, 4, ink).grain(Paint.G24).seed(sd).tone(p.light, 1f, 0.5f).life(Math.min(left, close)).face(px, py, pz, s, s, 0f);
				case SHARD -> {
					float a = sd * 0.37f + (age[i] + partial) * 0.32f * (1f + (sd & 3) * 0.2f) * Math.min(1f, Math.abs(vx[i]) + Math.abs(vy[i]) + Math.abs(vz[i]) > 0.03f ? 1f : 0f);
					float cx = (float) (Math.cos(a) * Math.cos(sd)), cy = (float) Math.sin(a), cz = (float) (Math.cos(a) * Math.sin(sd));
					Crystal.draw(p.use(Layer.ICE, 0, ink).grain(Paint.G32).seed(sd).tone(p.light, 0.5f, 0.5f), px - cx * s, py - cy * s, pz - cz * s,
							cx * s * 2f, cy * s * 2f, cz * s * 2f, s * 0.42f * Math.min(1f, left * 3f), 4, sd);
				}
				case FROST -> {
					float tw = 0.6f + 0.4f * (float) Math.sin((age[i] + partial) * 0.9f + sd);
					p.use(Layer.GLOW, 1, ink).grain(Paint.G48).tone(p.light, p.light, p.light).life(left * tw).face(px, py, pz, s * tw, s * tw, 0f);
				}
				case STAR -> {
					float g = s * Rand.hump(t * 0.96f + 0.03f, 0.3f);
					p.use(Layer.GLOW, 1, ink).grain(Paint.G32).life(1f).face(px, py, pz, g, g, 0f);
				}
				case CRUMB -> {
					tint(p.use(Layer.DUST, 2, ink), tint[i], p.light).grain(Paint.G16).seed(sd);
					cube(p, px, py, pz, s * Math.min(1f, left * 4f), sd + (age[i] + partial) * 0.25f);
				}
				case WISP -> {
					p.use(Layer.WIND, 0, ink).grain(Paint.G24).seed(sd).tone(p.light, 0.5f, 0.5f).life(left);
					lean(p, px, py, pz, vx[i], vy[i], vz[i], s * 0.35f, s * 4f);
				}
				case LEAF -> {
					float a = (age[i] + partial) * 0.4f + sd;
					tint(p.use(Layer.DUST, 3, ink), tint[i], p.light).grain(Paint.G24).seed(sd);
					float c = (float) Math.cos(a), n = (float) Math.sin(a);
					p.card(px, py, pz, c * s, 0.4f * n * s, n * s, -n * s * 0.5f, s * 0.8f, c * s * 0.5f);
				}
			}
		}
	}

	private static Paint tint(Paint p, int rgb, float light) {
		return p.tone((rgb >> 16 & 255) / 255f * light, (rgb >> 8 & 255) / 255f * light, (rgb & 255) / 255f * light);
	}

	/** A long shape pointing the way it flies, its middle at the mote. */
	private static void lean(Paint p, float px, float py, float pz, float dx, float dy, float dz, float half, float len) {
		float l = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
		if (l < 1e-4f) {
			dx = 0f;
			dy = 1f;
			dz = 0f;
			l = 1f;
		}
		float k = len / l;
		p.stand(px - dx * k * 0.5f, py - dy * k * 0.5f, pz - dz * k * 0.5f, dx * k, dy * k, dz * k, half);
	}

	/** A small tumbling cube of ground. */
	private static void cube(Paint p, float x, float y, float z, float s, float a) {
		float c = (float) Math.cos(a), n = (float) Math.sin(a), c2 = (float) Math.cos(a * 0.7f), n2 = (float) Math.sin(a * 0.7f);
		// three square directions
		float ax = c, ay = 0f, az = -n, bx = n * n2, by = c2, bz = c * n2, dx = n * c2, dy = -n2, dz = c * c2;
		side(p, x, y, z, ax, ay, az, bx, by, bz, dx, dy, dz, s);
		side(p, x, y, z, -ax, -ay, -az, bx, by, bz, -dx, -dy, -dz, s);
		side(p, x, y, z, dx, dy, dz, bx, by, bz, -ax, -ay, -az, s);
		side(p, x, y, z, -dx, -dy, -dz, bx, by, bz, ax, ay, az, s);
		side(p, x, y, z, ax, ay, az, -dx, -dy, -dz, bx, by, bz, s);
		side(p, x, y, z, ax, ay, az, dx, dy, dz, -bx, -by, -bz, s);
	}

	private static void side(Paint p, float x, float y, float z, float rx, float ry, float rz, float ux, float uy, float uz, float nx, float ny, float nz,
			float s) {
		p.card(x + nx * s, y + ny * s, z + nz * s, rx * s, ry * s, rz * s, ux * s, uy * s, uz * s);
	}
}
