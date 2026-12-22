package com.avatarbending.client.look.fire;

import org.joml.Vector3f;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Frame;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;

/**
 * An arrow loosed from the Fire Bow (decision 139): a white line of light struck through the air in two ticks, the arrow's
 * golden head at its front, crescents of flame opening round it like rings on water, and two flames winding along it. The
 * line thins, breaks and burns away into embers.
 */
public final class Shot extends Act {
	private static final Path LINE = new Path();
	private static final Frame F = new Frame();
	private static final Vector3f A = new Vector3f(), E = new Vector3f();
	private final Ink ink;
	private final float dx, dy, dz, len, k, linger;

	/** From its place along {@code (sx, sy, sz)} to where it stopped, charged {@code k} (0 .. 1), hanging {@code linger} ticks. */
	public Shot(Ink ink, float sx, float sy, float sz, float k, float linger) {
		this.ink = ink;
		len = Math.max(0.01f, (float) Math.sqrt(sx * sx + sy * sy + sz * sz));
		dx = sx / len;
		dy = sy / len;
		dz = sz / len;
		this.k = k;
		this.linger = linger;
		life = linger + 2f;
	}

	@Override
	public void tick(Stage s) {
		int n = age == 2 ? (int) Math.min(60, len * 1.6f) : age > 2 && age < linger * 0.7f ? 2 : 0;
		for (int i = 0; i < n; i++) {
			int q = age * 100 + i;
			float d = len * Rand.f(seed, q);
			s.motes.add(Motes.Kind.EMBER, ink, x + dx * d + Rand.s(seed, q + 11) * 0.12, y + dy * d + Rand.s(seed, q + 12) * 0.12, z + dz * d + Rand.s(seed, q + 13) * 0.12,
					dx * 0.12 + Rand.s(seed, q + 14) * 0.05, dy * 0.12 + 0.03, dz * 0.12 + Rand.s(seed, q + 15) * 0.05, 0.04f + 0.04f * Rand.f(seed, q + 16), 10 + 14 * Rand.f(seed, q + 17));
		}
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		float reach = Rand.clamp01(t / 2f), f = Rand.clamp01((t - 2f) / linger), end = len * reach;
		F.set(ox, oy, oz, dx, dy, dz);
		float w = (0.045f + 0.045f * k) * (1f - 0.8f * f);
		// the line of light, in lengths so its grain stays even
		F.at(end, 0f, 0f, A);
		Flames.strand(p, ox, oy, oz, A.x, A.y, A.z, w, 0.45f - 0.6f * f, 1f - Rand.smooth(0.35f, 1f, f), ink, seed);
		// the flame torn along behind the head, gone almost at once
		if (t < 8f) {
			float q = 1f - Rand.smooth(2f, 8f, t);
			LINE.clear();
			int n = Math.min(60, 10 + (int) (end * 2f));
			for (int i = 0; i <= n; i++) LINE.add(F.at(end * (1f - i / (float) n), 0f, 0f, A));
			LINE.done();
			Flames.stream(p, LINE, Flames.TORN, 0.05f + 0.05f * k, 0.15f + 0.13f * k, 0.25f, 0.05f, 0.62f, 0.25f + 0.75f * q, 0.75f * q, 6f, ink, seed + 3);
		}
		// two flames winding along it, opening as they burn away
		float open = 0.11f + 0.10f * k + 0.34f * Rand.out(f, 2f);
		for (int h = 0; h < 2; h++) {
			LINE.clear();
			int n = Math.min(Path.MAX - 1, 12 + (int) (end * 3f));
			for (int i = 0; i <= n; i++) {
				float g = i / (float) n, a = g * end * 1.35f - t * 0.35f + h * 3.1416f, r = open * Math.min(1f, g * end * 0.6f + 0.1f);
				F.at(end * g, r * (float) Math.cos(a), r * (float) Math.sin(a) + 0.35f * f * f, A);
				LINE.add(A);
			}
			LINE.done();
			float half = (0.10f + 0.06f * k) * (1f - 0.45f * f);
			p.use(Layer.FLAME, Flames.SHEET, ink).grain(Paint.G16).seed(seed + h * 7).tone(0.62f - 0.25f * f, 0.55f, 0.6f).life(1f - 0.85f * Rand.smooth(0.1f, 0.95f, f));
			p.ribbon(LINE, g -> half * Math.min(1f, g * 8f));
		}
		// crescents opening round it
		int rings = Math.min(7, 2 + (int) (len / 7f));
		for (int i = 0; i < rings; i++) {
			float at = len * (i + 0.55f) / rings, since = t - at / len * 2f;
			if (since < 0f || at > end) continue;
			float g = since / (9f + 3f * k);
			if (g >= 1f) continue;
			float r = (0.25f + 0.55f * k + 0.4f) * Rand.out(g, 2.4f);
			for (int h = 0; h < 2; h++) Flames.crescent(p, F, at, r, i * 1.3f + h * 3.1416f + t * 0.12f, 2.2f, r * 0.26f * (1f - g * 0.5f), 1f - Rand.smooth(0.3f, 1f, g), 0.25f - 0.5f * g, ink, seed + i * 3 + h);
		}
		// the head, while it flies
		if (t < 4.5f) {
			F.at(end, 0f, 0f, A);
			F.dir(0f, 0f, 1f, E);
			float life = 1f - Rand.smooth(2f, 4.5f, t);
			Flames.blade(p, A.x - dx * 0.5f, A.y - dy * 0.5f, A.z - dz * 0.5f, new Vector3f(dx, dy, dz), E, 0.75f, 0.12f + 0.07f * k, 0f, 0.4f, life, ink, seed);
			Flames.light(p, A.x, A.y, A.z, 0.9f + 0.8f * k, life, ink);
		}
		// the flash at the bow
		if (t < 5f) Flames.star(p, ox + dx * 0.3f, oy + dy * 0.3f, oz + dz * 0.3f, (0.45f + 0.5f * k) * Rand.hump(t / 5f + 0.1f, 0.35f), 1f, ink);
		int lights = Math.min(12, 2 + (int) (end / 3f));
		for (int i = 0; i < lights; i++) {
			F.at(end * (i + 0.5f) / lights, 0f, 0f, A);
			Flames.light(p, A.x, A.y, A.z, 0.8f + 0.7f * k, 0.4f * (1f - f), ink);
		}
	}
}
