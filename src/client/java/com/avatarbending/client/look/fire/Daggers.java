package com.avatarbending.client.look.fire;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;

/**
 * A fire dagger (decision 139): a long thin blade of solid gold light with a ridge down its middle, two short horns for
 * a guard, a ragged edge of living flame blown off its back and a glint that runs up it. Drawn in the blade's own space:
 * the fist at the origin, z along the blade, y towards its back.
 */
public final class Daggers {
	private static final Vector3f ALONG = new Vector3f(0f, 0f, 1f), EDGE = new Vector3f(0f, -1f, 0f), HORN = new Vector3f(), OUT = new Vector3f(), FLAT = new Vector3f(-1f, 0f, 0f);
	private static final Path LINE = new Path();

	private static final float DEG = 0.017453292f;

	private Daggers() {
	}

	/**
	 * From the blade's space to its bender's own view: held up in front of the fist, leaning in, its flat side to the eye;
	 * the nearer the animation's {@code swing} comes to 0, a strike, the more it points at what is in the middle of the
	 * picture. {@code arm} as {@code OwnArm} has it.
	 */
	public static Matrix4f own(Matrix4f arm, boolean right, float swing, Matrix4f out) {
		float in = right ? -1f : 1f, k = 1f - Rand.smooth(20f, 130f, swing);
		Vector3f fist = arm.transformPosition(new Vector3f(right ? -1f / 16f : 1f / 16f, 10f / 16f, 0f));
		Vector3f d = new Vector3f(-0.06f * in, 0.78f, -0.62f).normalize(), hit = new Vector3f(0f, 0.30f, fist.z - 0.85f).sub(fist).normalize();
		d.lerp(hit, k).normalize();
		// seen from the eye: the flat side towards it, and from a little above while it is thrust
		Vector3f thin = new Vector3f(fist).negate().normalize().add(0.35f * in * k, 0.8f * k, 0f);
		thin.sub(new Vector3f(d).mul(thin.dot(d))).normalize().mul(-in);
		Vector3f back = new Vector3f(d).cross(thin);
		return out.set(thin.x, thin.y, thin.z, 0f, back.x, back.y, back.z, 0f, d.x, d.y, d.z, 0f, fist.x, fist.y, fist.z, 1f);
	}

	/**
	 * From the arm's space (y down the arm to the fist, z to its little-finger side) to the blade's: {@code swing} how far it
	 * is turned off the arm, 0 running on along it, {@code plane} to which side of the fist, {@code roll} about itself; degrees.
	 */
	public static Matrix4f place(boolean right, float swing, float plane, float roll, Matrix4f out) {
		float o = right ? -1f : 1f, phi = swing * DEG, psi = plane * DEG;
		// the side of the fist the blade swings to: from the little-finger side (+z) round to the outside of the arm
		Vector3f side = new Vector3f(o * (float) Math.sin(psi), 0f, (float) Math.cos(psi));
		Vector3f d = new Vector3f(side).mul((float) Math.sin(phi)).add(0f, (float) Math.cos(phi), 0f);
		Vector3f back = new Vector3f(side).mul(-(float) Math.cos(phi)).add(0f, (float) Math.sin(phi), 0f);
		if (roll != 0f) back.rotateAxis(roll * DEG, d.x, d.y, d.z);
		Vector3f thin = new Vector3f(back).cross(d);
		// it leaves the end of the fist when it runs on along the arm, and the fist's side when it trails back
		float w = Rand.smooth(30f, 110f, swing);
		return out.set(thin.x, thin.y, thin.z, 0f, back.x, back.y, back.z, 0f, d.x, d.y, d.z, 0f, (o + side.x * 2.3f * w) / 16f, (10f - 0.9f * w) / 16f, side.z * 2.3f * w / 16f, 1f);
	}

	/** {@code len} its length now, {@code grow} 0 .. 1 as it is lit, {@code flare} 0 .. 1 as it strikes, {@code age} in ticks. */
	public static void draw(Paint p, float len, float grow, float flare, float age, Ink ink, int seed) {
		if (grow < 0.02f) return;
		float half = 0.058f * (0.5f + 0.5f * grow) * (1f + 0.35f * flare);
		Flames.blade(p, 0f, 0f, 0.05f, ALONG, EDGE, len, half, 0.10f, 0.05f + 0.3f * flare, Math.min(1f, 0.2f + grow), ink, seed);
		// the guard: two horns curving forward
		for (int s = -1; s <= 1; s += 2) {
			HORN.set(0f, 0.86f * s, 0.51f);
			OUT.set(0f, 0.51f * s, -0.86f);
			Flames.blade(p, 0f, 0.012f * s, 0.045f, HORN, OUT, 0.155f * grow, 0.026f, -0.25f, 0.1f, 1f, ink, seed + 2 + s);
		}
		// living flame blown off its back, longest in the middle
		LINE.clear();
		for (int i = 0; i <= 12; i++) {
			float f = i / 12f, w = (float) Math.sin(age * 0.8f - f * 7f) * 0.012f * f;
			LINE.add(w, half * 0.6f * (1f - 0.7f * f * f) + 0.10f * len * f * f + 0.045f, 0.07f + len * (0.02f + 0.97f * f));
		}
		LINE.done();
		p.use(Layer.FLAME, Flames.MANE, ink).grain(Paint.G48).seed(seed + 9).tone(0.46f + 0.2f * flare, 0.62f, 0.9f).life(0.35f + 0.65f * grow);
		p.band(LINE, f -> 0.070f + 0.05f * flare, FLAT);
		// a glint running up the blade, and its light
		float run = age * 0.045f % 1.6f;
		if (run < 1f) Flames.star(p, 0f, 0.10f * len * run * run, 0.05f + len * run, 0.085f * Rand.hump(run, 0.5f) + 0.05f * flare, 0.9f, ink);
		Flames.light(p, 0f, 0.02f, 0.05f + len * 0.45f, 0.30f + 0.16f * flare, 0.42f * grow, ink);
		Flames.light(p, 0f, 0f, 0.06f, 0.16f, 0.6f * grow, ink);
	}
}
