package com.avatarbending.client.render;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.config.BendingConfig;

/**
 * Soft effect sprites (decision 128): smoke, wisps, glows, sparks and rings of light, and the quads the giant fire moves
 * of the Avatar State are drawn with. The basic moves were built of them until decision 139 gave those looks of their own
 * ({@code client/look}). Vanilla particles are small square sprites on one shared budget; these are the mod's own, drawn
 * in world space once a frame from {@link BenderVisualsRenderer}, so a spark can be a streak along its path, a ring a
 * flat disc that faces any way, and every kind of sprite is drawn in one batch.
 *
 * <p>Everything here is drawn with the translucent entity render type ({@link SoftGlow#over}, decision 133; it was
 * {@code eyes} until then, which see-through blocks such as ice and water painted over): it blends by alpha together
 * with those blocks and writes no depth (so soft sprites never cut holes in each other).
 * Light (glows, sparks, flares) goes in with its brightness as alpha ({@link SoftGlow#haze}), so it can only brighten;
 * smoke goes in with dark colours and darkens. That type culls nothing, so every quad is sent once. Layers are ordered:
 * smoke first, then wisps and flames, then light on top.
 *
 * <p>Sprites are spawned by the client effects (the server only sends what happened, see {@code FxPlayer}), live a
 * few ticks, move on their own (drag, lift), and are interpolated between ticks. Their number is capped by
 * {@code client.maxVfxSprites} for the effect-quality setting.
 */
public final class Vfx {
	public static final Identifier FLAME = tex("flame");
	public static final Identifier FLAME_BLUE = tex("flame_blue");
	public static final Identifier FIRE_BAND = tex("fire_band");
	public static final Identifier FIRE_BAND_BLUE = tex("fire_band_blue");
	public static final Identifier SMOKE = tex("smoke");
	public static final Identifier WISP = tex("wisp");
	public static final Identifier GLOW = tex("glow");
	public static final Identifier SPARK = tex("spark");
	public static final Identifier RING = tex("ring");
	public static final Identifier FLARE = tex("flare");

	private static Identifier tex(String name) {
		return AvatarBending.id("textures/entity/vfx/" + name + ".png");
	}

	/** How a sprite faces the camera. */
	private enum Face { BILLBOARD, STRETCH, FLAT }

	/** What a sprite is: its texture and frames, how it faces, which layer it is drawn in and whether it is light. */
	public enum Kind {
		/** A smoke puff (eight shapes), turning slowly; tinted dark it darkens what is behind it. */
		SMOKE(Vfx.SMOKE, 4, 2, Face.BILLBOARD, 1, false),
		/** A wispy curl (eight shapes). */
		WISP(Vfx.WISP, 4, 2, Face.BILLBOARD, 2, false),
		/** Soft round light. */
		GLOW(Vfx.GLOW, 1, 1, Face.BILLBOARD, 3, true),
		/** A star of light (a flash). */
		FLARE(Vfx.FLARE, 1, 1, Face.BILLBOARD, 3, true),
		/** A spark or ember, drawn as a streak along its flight. */
		SPARK(Vfx.SPARK, 1, 1, Face.STRETCH, 3, true),
		/** A shock ring lying flat across its normal. */
		RING(Vfx.RING, 1, 1, Face.FLAT, 2, false),
		/** A ring of light lying flat across its normal. */
		RING_LIGHT(Vfx.RING, 1, 1, Face.FLAT, 3, true);

		final Identifier texture;
		final int cols, rows;
		final Face face;
		final int order;
		final boolean light;

		Kind(Identifier texture, int cols, int rows, Face face, int order, boolean light) {
			this.texture = texture;
			this.cols = cols;
			this.rows = rows;
			this.face = face;
			this.order = order;
			this.light = light;
		}
	}

	/** One sprite. The setters return it, so a spawn reads as one line of what it does. */
	public static final class Sprite {
		Kind kind;
		double x, y, z, ox, oy, oz;
		double vx, vy, vz;
		float drag = 0.95f, lift;
		int age, life;
		float size = 0.5f, grow = 1f;
		float rot, spin;
		int rgb0 = 0xFFFFFF, rgb1 = 0xFFFFFF;
		float alpha = 1f, fadeIn = 0.08f, fadeOut = 0.55f;
		float stretch = 1f;
		float nx, ny = 1f, nz;
		int frame;

		/** Velocity in blocks per tick. */
		public Sprite vel(double x, double y, double z) {
			vx = x;
			vy = y;
			vz = z;
			return this;
		}

		public Sprite vel(Vec3 v) {
			return vel(v.x, v.y, v.z);
		}

		/** Velocity kept per tick (0..1), and upward acceleration per tick (buoyancy; negative falls). */
		public Sprite drag(float keep, float lift) {
			this.drag = keep;
			this.lift = lift;
			return this;
		}

		/** Size (blocks, half the quad's width) at birth, and the factor it has grown by at death. */
		public Sprite size(float size, float grow) {
			this.size = size;
			this.grow = grow;
			return this;
		}

		/** Turn (radians) at birth and per tick. */
		public Sprite spin(float rot, float spin) {
			this.rot = rot;
			this.spin = spin;
			return this;
		}

		/** Tint at birth and at death (rgb). */
		public Sprite color(int birth, int death) {
			this.rgb0 = birth;
			this.rgb1 = death;
			return this;
		}

		/** Peak opacity (light: brightness). */
		public Sprite alpha(float alpha) {
			this.alpha = alpha;
			return this;
		}

		/** Share of the life spent fading in, and the share at which it starts fading out. */
		public Sprite fade(float in, float outFrom) {
			this.fadeIn = in;
			this.fadeOut = outFrom;
			return this;
		}

		/** Stretched sprites: how many blocks long per block per tick of speed. */
		public Sprite stretch(float k) {
			this.stretch = k;
			return this;
		}

		/** Flat sprites: the direction the face looks. */
		public Sprite normal(double x, double y, double z) {
			double l = Math.sqrt(x * x + y * y + z * z);
			if (l < 1e-6) return this;
			nx = (float) (x / l);
			ny = (float) (y / l);
			nz = (float) (z / l);
			return this;
		}

		public Sprite normal(Vec3 n) {
			return normal(n.x, n.y, n.z);
		}
	}

	private static final List<Sprite> LIVE = new ArrayList<>();
	/** Handed out when the cap is reached: set up like any other, never drawn. */
	private static final Sprite SPARE = new Sprite();
	private static final RandomSource RANDOM = RandomSource.create();
	private static long lastTick = Long.MIN_VALUE;

	private Vfx() {
	}

	public static RandomSource random() {
		return RANDOM;
	}

	/** How many sprites may live at once at the current effect quality. */
	private static int cap() {
		String q = BendingConfig.local().s("client.effectQuality");
		return BendingConfig.local().i("client.maxVfxSprites." + (q.isEmpty() ? "normal" : q));
	}

	/** A new sprite of {@code kind} at a world position, living {@code life} ticks (one of its shapes, at random). */
	public static Sprite spawn(Kind kind, double x, double y, double z, int life) {
		Sprite s;
		if (LIVE.size() >= cap()) {
			s = SPARE;
		} else {
			s = new Sprite();
			LIVE.add(s);
		}
		s.kind = kind;
		s.x = s.ox = x;
		s.y = s.oy = y;
		s.z = s.oz = z;
		s.vx = s.vy = s.vz = 0;
		s.life = Math.max(1, life);
		s.age = 0;
		s.drag = 0.95f;
		s.lift = 0f;
		s.size = 0.5f;
		s.grow = 1f;
		s.rot = 0f;
		s.spin = 0f;
		s.rgb0 = s.rgb1 = 0xFFFFFF;
		s.alpha = 1f;
		s.fadeIn = 0.08f;
		s.fadeOut = 0.55f;
		s.stretch = 1f;
		s.nx = 0f;
		s.ny = 1f;
		s.nz = 0f;
		s.frame = RANDOM.nextInt(kind.cols * kind.rows);
		return s;
	}

	public static Sprite spawn(Kind kind, Vec3 at, int life) {
		return spawn(kind, at.x, at.y, at.z, life);
	}

	/** How many sprites a burst of {@code n} becomes at the current effect quality (at least one). */
	public static int count(float n) {
		return Math.max(1, Math.round(n * FxPlayer.quality()));
	}

	public static void clear() {
		LIVE.clear();
	}

	/** Once per client tick: everything moves on and ages; the dead go. Paused games and frozen levels stand still. */
	public static void tick(Minecraft mc) {
		if (mc.level == null) {
			LIVE.clear();
			return;
		}
		long now = mc.level.getGameTime();
		if (mc.isPaused() || now == lastTick) return;
		lastTick = now;
		int keep = 0;
		for (int i = 0; i < LIVE.size(); i++) {
			Sprite s = LIVE.get(i);
			s.ox = s.x;
			s.oy = s.y;
			s.oz = s.z;
			s.x += s.vx;
			s.y += s.vy;
			s.z += s.vz;
			s.vx *= s.drag;
			s.vy = s.vy * s.drag + s.lift;
			s.vz *= s.drag;
			s.rot += s.spin;
			if (++s.age < s.life) LIVE.set(keep++, s);
		}
		while (LIVE.size() > keep) LIVE.remove(LIVE.size() - 1);
	}

	// ------------------------------------------------------------------ drawing

	/** Quads of one texture in one layer, gathered for this frame (the lambda that draws them runs later). */
	private static final class Batch {
		float[] pos = new float[256];
		int[] col = new int[16];
		int quads;

		void add(float[] corners, int color) {
			if ((quads + 1) * 20 > pos.length) pos = Arrays.copyOf(pos, pos.length * 2);
			if (quads + 1 > col.length) col = Arrays.copyOf(col, col.length * 2);
			System.arraycopy(corners, 0, pos, quads * 20, 20);
			col[quads] = color;
			quads++;
		}
	}

	/** This frame's sprites, drawn in world space (the pose is the camera's; {@code cam} the camera's position). */
	public static void render(PoseStack pose, SubmitNodeCollector collector, Vec3 cam, float pt) {
		if (LIVE.isEmpty()) return;
		Batch[] batches = new Batch[Kind.values().length];
		float[] q = new float[20];
		for (Sprite s : LIVE) {
			float f = Math.min(1f, (s.age + pt) / s.life);
			float a = s.alpha * envelope(f, s.fadeIn, s.fadeOut);
			if (a <= 0.004f) continue;
			float x = (float) (s.ox + (s.x - s.ox) * pt - cam.x);
			float y = (float) (s.oy + (s.y - s.oy) * pt - cam.y);
			float z = (float) (s.oz + (s.z - s.oz) * pt - cam.z);
			float size = s.size * (1f + (s.grow - 1f) * easeOut(f));
			// decision 129: a sprite right at the camera filled the whole view (a bender's own flames in first person, which
			// the owner found weird): it fades out as it comes within about its own size of the eye
			float near = Mth.sqrt(x * x + y * y + z * z);
			// a streak reaches as far as its length (the CI's first-person pictures: drops flying past the eye were long
			// white needles across the view)
			float reach = size;
			if (s.kind.face == Face.STRETCH) {
				reach = Math.max(size, (size * 4f + Mth.sqrt((float) (s.vx * s.vx + s.vy * s.vy + s.vz * s.vz)) * s.stretch) * 0.8f);
			}
			float keep = Mth.clamp((near - 0.3f) / (0.7f + reach * 1.2f), 0f, 1f);
			a *= keep * keep * (3f - 2f * keep);
			if (a <= 0.004f) continue;
			int rgb = lerpRgb(s.rgb0, s.rgb1, f);
			int color = s.kind.light ? light(rgb, a) : ((int) (Math.min(1f, a) * 255) << 24 | (rgb & 0xFFFFFF));
			if (color >>> 24 == 0) continue;
			float u0 = (s.frame % s.kind.cols) / (float) s.kind.cols, v0 = (s.frame / s.kind.cols) / (float) s.kind.rows;
			float u1 = u0 + 1f / s.kind.cols, v1 = v0 + 1f / s.kind.rows;
			boolean ok = switch (s.kind.face) {
				case BILLBOARD -> billboard(q, x, y, z, 0f, 0f, 0f, size, size, s.rot + s.spin * pt, u0, v0, u1, v1);
				case STRETCH -> stretched(q, x, y, z, (float) s.vx, (float) s.vy, (float) s.vz, size, s.stretch, 0f, 0f, 0f);
				case FLAT -> flat(q, x, y, z, s.nx, s.ny, s.nz, size, s.rot + s.spin * pt);
			};
			if (!ok) continue;
			int k = s.kind.ordinal();
			if (batches[k] == null) batches[k] = new Batch();
			batches[k].add(q, color);
		}
		for (Kind kind : Kind.values()) {
			Batch b = batches[kind.ordinal()];
			if (b == null || b.quads == 0) continue;
			float[] pos = Arrays.copyOf(b.pos, b.quads * 20);
			int[] col = Arrays.copyOf(b.col, b.quads);
			collector.order(kind.order).submitCustomGeometry(pose, SoftGlow.over(kind.texture), (p, buffer) -> emit(p, buffer, pos, col));
		}
	}

	/** Opacity over life: a quick fade in, full, then fading out from {@code outFrom} to the end. */
	private static float envelope(float f, float in, float outFrom) {
		float a = in > 0f ? Math.min(1f, f / in) : 1f;
		if (f > outFrom) a *= Math.max(0f, 1f - (f - outFrom) / Math.max(1e-3f, 1f - outFrom));
		return a;
	}

	private static float easeOut(float f) {
		return 1f - (1f - f) * (1f - f);
	}

	/** Light's colour: full-strength hue, brightness carried as alpha (it can only brighten, see SoftGlow.haze). */
	public static int light(int rgb, float strength) {
		int h = SoftGlow.haze(rgb);
		int a = Math.round((h >>> 24) * Math.min(1f, Math.max(0f, strength)));
		return a << 24 | (h & 0xFFFFFF);
	}

	/** Matter's colour: the colour over the scene at {@code alpha}. */
	public static int matter(int rgb, float alpha) {
		return (int) (Math.min(1f, Math.max(0f, alpha)) * 255) << 24 | (rgb & 0xFFFFFF);
	}

	public static int lerpRgb(int a, int b, float t) {
		if (a == b) return a;
		int r = (int) (((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
		int g = (int) (((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
		int bl = (int) ((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
		return r << 16 | g << 8 | bl;
	}

	/**
	 * Sends gathered quads: corners are x, y, z, u, v four times. Each quad goes once: the render type culls nothing
	 * (decision 133; under {@code eyes}, which culled, every quad went both ways round), and twice would double it.
	 */
	static void emit(PoseStack.Pose p, VertexConsumer buffer, float[] pos, int[] col) {
		for (int qd = 0; qd < col.length; qd++) {
			int base = qd * 20;
			int c = col[qd];
			for (int k = 0; k < 4; k++) {
				int i = base + k * 5;
				buffer.addVertex(p, pos[i], pos[i + 1], pos[i + 2]).setColor(c).setUv(pos[i + 3], pos[i + 4]).setOverlay(OverlayTexture.NO_OVERLAY)
						.setLight(WindModels.FULL_BRIGHT).setNormal(p, 0f, 1f, 0f);
			}
		}
	}

	/** Writes one corner into a quad's array. */
	private static void corner(float[] q, int k, float x, float y, float z, float u, float v) {
		int i = k * 5;
		q[i] = x;
		q[i + 1] = y;
		q[i + 2] = z;
		q[i + 3] = u;
		q[i + 4] = v;
	}

	/**
	 * A quad facing the eye ({@code ex, ey, ez}, in the same space as the centre), {@code hw} by {@code hh} half sizes,
	 * turned by {@code rot}; the texture's top towards world up. False if it cannot be placed.
	 */
	public static boolean billboard(float[] q, float cx, float cy, float cz, float ex, float ey, float ez, float hw, float hh, float rot, float u0, float v0,
			float u1, float v1) {
		float fx = cx - ex, fy = cy - ey, fz = cz - ez;
		float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
		if (fl < 1e-4f) return false;
		fx /= fl;
		fy /= fl;
		fz /= fl;
		// right = f x up, up' = right x f
		float rx = -fz, ry = 0f, rz = fx;
		float rl = (float) Math.sqrt(rx * rx + rz * rz);
		if (rl < 1e-4f) {
			rx = 1f;
			rz = 0f;
			rl = 1f;
		}
		rx /= rl;
		rz /= rl;
		float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
		float c = (float) Math.cos(rot), s = (float) Math.sin(rot);
		float ax = rx * c + ux * s, ay = ry * c + uy * s, az = rz * c + uz * s;
		float bx = -rx * s + ux * c, by = -ry * s + uy * c, bz = -rz * s + uz * c;
		corner(q, 0, cx - ax * hw - bx * hh, cy - ay * hw - by * hh, cz - az * hw - bz * hh, u0, v1);
		corner(q, 1, cx + ax * hw - bx * hh, cy + ay * hw - by * hh, cz + az * hw - bz * hh, u1, v1);
		corner(q, 2, cx + ax * hw + bx * hh, cy + ay * hw + by * hh, cz + az * hw + bz * hh, u1, v0);
		corner(q, 3, cx - ax * hw + bx * hh, cy - ay * hw + by * hh, cz - az * hw + bz * hh, u0, v0);
		return true;
	}

	/**
	 * A streak along a velocity: head ahead, tail behind, its width across the view; {@code size} is the half width and
	 * the length is {@code size * 4 + speed * stretch}. The eye is at ({@code ex, ey, ez}).
	 */
	public static boolean stretched(float[] q, float x, float y, float z, float vx, float vy, float vz, float size, float stretch, float ex, float ey,
			float ez) {
		float sp = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
		if (sp < 1e-4f) return false;
		float dx = vx / sp, dy = vy / sp, dz = vz / sp;
		float fx = x - ex, fy = y - ey, fz = z - ez;
		// across: d x f
		float sx = dy * fz - dz * fy, sy = dz * fx - dx * fz, sz = dx * fy - dy * fx;
		float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
		if (sl < 1e-5f) return false;
		sx = sx / sl * size;
		sy = sy / sl * size;
		sz = sz / sl * size;
		float len = size * 4f + sp * stretch;
		float hx = x + dx * len * 0.2f, hy = y + dy * len * 0.2f, hz = z + dz * len * 0.2f;
		float bx = x - dx * len * 0.8f, by = y - dy * len * 0.8f, bz = z - dz * len * 0.8f;
		corner(q, 0, bx - sx, by - sy, bz - sz, 0f, 1f);
		corner(q, 1, hx - sx, hy - sy, hz - sz, 1f, 1f);
		corner(q, 2, hx + sx, hy + sy, hz + sz, 1f, 0f);
		corner(q, 3, bx + sx, by + sy, bz + sz, 0f, 0f);
		return true;
	}

	/** A square lying across the normal ({@code nx, ny, nz}), {@code r} from its centre to its edges, turned by {@code rot}. */
	public static boolean flat(float[] q, float x, float y, float z, float nx, float ny, float nz, float r, float rot) {
		// a: n x (up, or x when n is upright)
		float ax, ay, az;
		if (Math.abs(ny) < 0.95f) {
			ax = -nz;
			ay = 0f;
			az = nx;
		} else {
			ax = 0f;
			ay = nz;
			az = -ny;
		}
		float al = (float) Math.sqrt(ax * ax + ay * ay + az * az);
		ax /= al;
		ay /= al;
		az /= al;
		float bx = ny * az - nz * ay, by = nz * ax - nx * az, bz = nx * ay - ny * ax;
		float c = (float) Math.cos(rot), s = (float) Math.sin(rot);
		float px = (ax * c + bx * s) * r, py = (ay * c + by * s) * r, pz = (az * c + bz * s) * r;
		float qx = (-ax * s + bx * c) * r, qy = (-ay * s + by * c) * r, qz = (-az * s + bz * c) * r;
		corner(q, 0, x - px - qx, y - py - qy, z - pz - qz, 0f, 1f);
		corner(q, 1, x + px - qx, y + py - qy, z + pz - qz, 1f, 1f);
		corner(q, 2, x + px + qx, y + py + qy, z + pz + qz, 1f, 0f);
		corner(q, 3, x - px + qx, y - py + qy, z - pz + qz, 0f, 0f);
		return true;
	}

	// ------------------------------------------------------------------ continuous shapes (drawn every frame by renderers)

	/** Gathers quads for one texture this frame and submits them in one go (for shapes drawn every frame). */
	public static final class Quads {
		private final Batch batch = new Batch();
		private final float[] q = new float[20];

		public float[] corners() {
			return q;
		}

		/** Adds the quad last written into {@link #corners()}. */
		public void add(int color) {
			batch.add(q, color);
		}

		/** A camera-facing sprite (eye at the origin: world space relative to the camera). */
		public void billboard(float x, float y, float z, float hw, float hh, float rot, int color) {
			if (Vfx.billboard(q, x, y, z, 0f, 0f, 0f, hw, hh, rot, 0f, 0f, 1f, 1f)) add(color);
		}

		/** A camera-facing sprite showing one cell of a sheet {@code cols} by {@code rows}. */
		public void billboard(float x, float y, float z, float hw, float hh, float rot, int frame, int cols, int rows, int color) {
			float u0 = (frame % cols) / (float) cols, v0 = ((frame / cols) % rows) / (float) rows;
			if (Vfx.billboard(q, x, y, z, 0f, 0f, 0f, hw, hh, rot, u0, v0, u0 + 1f / cols, v0 + 1f / rows)) add(color);
		}

		/** A flat square across a normal. */
		public void flat(float x, float y, float z, float nx, float ny, float nz, float r, float rot, int color) {
			if (Vfx.flat(q, x, y, z, nx, ny, nz, r, rot)) add(color);
		}

		/** Submits what was gathered with {@code SoftGlow.over(texture)} in layer {@code order} (decision 133). */
		public void submit(SubmitNodeCollector collector, PoseStack pose, Identifier texture, int order) {
			if (batch.quads == 0) return;
			float[] pos = Arrays.copyOf(batch.pos, batch.quads * 20);
			int[] col = Arrays.copyOf(batch.col, batch.quads);
			batch.quads = 0;
			collector.order(order).submitCustomGeometry(pose, SoftGlow.over(texture), (p, buffer) -> emit(p, buffer, pos, col));
		}
	}
}
