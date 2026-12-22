package com.avatarbending.client.look.water;

import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * Frost Barrage waiting to be shot (decision 139): lances of ice hanging round the bender with their points where they
 * look, joined by a thin turning ring of frozen water. Under the full moon there are three great ones, and a gold star
 * with eight shards pointing outward turns behind the bender's head, as in the symbol.
 */
public final class Barrage {
	private static final Path LINE = new Path();

	private Barrage() {
	}

	/** One lance at its place on the ring. {@code grow}: how far it has frozen. */
	public static void spike(Paint p, float x, float y, float z, Vector3f dir, float size, float grow, int i, boolean moon, boolean self, int seed) {
		if (grow <= 0.02f) return;
		if (self) {
			// one floating by before its bender's own eyes dips under the crosshair
			float on = x * dir.x + y * dir.y + z * dir.z, l = (float) Math.sqrt(dir.x * dir.x + dir.z * dir.z);
			if (on > 0.2f && l > 1e-3f) {
				float rx = -dir.z / l, rz = dir.x / l, ux = -rz * dir.y, uy = rz * dir.x - rx * dir.z, uz = rx * dir.y;
				float down = Math.max(0f, x * ux + y * uy + z * uz + (0.34f + 0.12f * size) * on) * (1f - Rand.smooth(0.55f, 1.0f, Math.abs(x * rx + z * rz) / on));
				x -= ux * down;
				y -= uy * down;
				z -= uz * down;
			}
		}
		// it comes up out of a drop of water, then snaps into ice
		if (grow < 0.55f) {
			float r = 0.13f * size * Rand.smooth(0f, 0.35f, grow);
			Flow.ball(p, x, y, z, r, 0.2f, 1f, 1f, 0, moon ? Ink.MOON_WATER : Ink.WATER, seed + i);
		}
		float ice = Rand.smooth(0.35f, 1f, grow);
		float near = (float) Math.sqrt(x * x + y * y + z * z);
		// in one's own eyes the ones beside the head stay out of the way
		float s = self ? size * (0.55f + 0.30f * Rand.smooth(0.7f, 1.5f, near)) : size;
		if (ice > 0.02f) Ice.lance(p, x, y, z, dir.x, dir.y, dir.z, s, ice, 1f, Ice.ink(moon), seed + i * 13);
	}

	/** The ring the lances ride on, round the bender's middle ({@code at}); under the moon the star behind the head. */
	public static void wheel(Paint p, Vector3f at, Vector3f dir, float grow, boolean moon, boolean self, int seed) {
		// through one's own eyes it would only lie across the view
		if (grow <= 0.02f || self) return;
		Ink water = moon ? Ink.MOON_WATER : Ink.WATER;
		float t = p.time, r = (moon ? 1.25f : 0.95f) * Rand.back(grow);
		for (int k = 0; k < 2; k++) {
			LINE.clear();
			float from = t * 0.11f * (k == 0 ? 1f : -0.8f) + k * 2.2f, span = 2.6f;
			for (int i = 0; i <= 26; i++) {
				float f = i / 26f, a = from - f * span;
				LINE.add(at.x + (float) Math.sin(a) * r, at.y - 0.28f + 0.10f * (float) Math.sin(a * 2f + t * 0.1f) + (k == 0 ? 0f : 0.16f), at.z + (float) Math.cos(a) * r);
			}
			LINE.done();
			float w = 0.034f * (moon ? 1.5f : 1f);
			Flow.strand(p, LINE, w, f -> w * (1f - f) + 0.003f, 0.8f, 1f, 1f, water, seed + k);
		}
		if (!moon) return;
		// the symbol: a gold star, eight shards round it pointing out
		float bx = at.x - dir.x * 0.62f, by = at.y + 0.42f, bz = at.z - dir.z * 0.62f, l = (float) Math.sqrt(dir.x * dir.x + dir.z * dir.z);
		if (l < 1e-3f) return;
		float rx = -dir.z / l, rz = dir.x / l, g = Rand.back(Rand.clamp01(grow * 1.4f - 0.4f));
		if (g < 0.05f) return;
		Flow.star(p, bx, by, bz, 0.55f * g * (0.9f + 0.1f * (float) Math.sin(t * 0.3f)), 0f, water);
		for (int i = 0; i < 8; i++) {
			float a = i * 0.7854f + t * 0.03f, c = (float) Math.cos(a), s = (float) Math.sin(a), q = 0.56f * g, len = (i % 2 == 0 ? 0.72f : 0.48f) * g;
			Ice.crystal(p, bx + rx * c * q, by + s * q, bz + rz * c * q, rx * c * len, s * len, rz * c * len, 0.085f, 5, 0f, 1f, Ink.MOON_ICE, seed + 50 + i, 0.15f, 0.34f);
		}
	}
}
