package com.avatarbending.client.look;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A bender's own arms in their own view (decision 139): both arms do the real animation of the move there too, framed the
 * way one's own hands are seen: the fists stay in the picture, low while they are near and never over the crosshair, a
 * blow drives them out ahead, and the arms run off the edge of the picture. Plain maths, shared by the game (OwnArms draws
 * the arms, Hands lets the effects leave from the fists) and the preview.
 *
 * <p>Everything is in the view's own space: x to the right, y up, looking down -z, in blocks round the eye. An arm's
 * matrix takes the arm's own space (pixels / 16 round its pivot, y down along the arm) there; {@link #girth} and
 * {@link #stretch} are for the arm itself, not for what it carries.
 */
public final class OwnArm {
	/** How far the shoulders are under the eye and ahead of it. */
	private static final float LOW = 0.29f, AHEAD = 0.02f;
	/** So near the eye a whole arm hides the move it makes: a posed one is drawn this much slimmer. */
	private static final float GIRTH = 0.76f;
	/** Where a posed fist may be: no nearer than this, and no further off the middle than these parts of its distance. */
	private static final float NEAR = 0.70f, LOWEST = 0.56f, HIGHEST = 0.32f, WIDEST = 0.90f;
	/** How far under the middle of the picture a fist right in front of the eye stays; the further out it is, the less. */
	private static final float OPEN = 0.40f;
	/** How far below its place an arm that swings back sinks, in parts of its distance: the fist just out of the picture. */
	private static final float SUNK = 0.26f;
	/** A blow is the shoulder driven forward: seen from this near by, it is driven this much further. */
	private static final float DRIVE = 1.6f;
	/** From the pivot to the fist and the length of the whole arm, in the arm's own space. */
	private static final float REACH = 10f / 16f, LONG = 12f / 16f;
	/** Half the width and height of the hands' picture at a distance of one, on a wide screen. */
	private static final float SIDE = 1.30f, EDGE = 0.72f;
	/** The effects see everything this much larger round the eye: at the same spot of the picture, but not so near. */
	public static final float DEEP = 1.5f;

	/** What the two fists are, for how they are held: {@code bulk} how big, {@code apart} how far a near one stays on its own side. */
	public enum Hold {
		/** Bare hands do as the animation says. */
		BARE(1f, 0f),
		/** A blade of fire stands up from each. */
		BLADES(1f, 0.44f),
		/** The great fists of stone are held further off. */
		STONES(1.30f, 0.50f);

		final float bulk, apart;

		Hold(float bulk, float apart) {
			this.bulk = bulk;
			this.apart = apart;
		}
	}

	private static final Matrix4f A = new Matrix4f(), B = new Matrix4f();
	private static final Quaternionf QA = new Quaternionf(), QB = new Quaternionf();
	private static final Vector3f VA = new Vector3f(), VB = new Vector3f();

	private OwnArm() {
	}

	/** The arm as an animation has it: its pivot in pixels and its turns in radians, as on the body's model. */
	public static Matrix4f posed(boolean right, float px, float py, float pz, float xr, float yr, float zr, Hold hold, Matrix4f out) {
		out.translation(0f, -LOW + 2f / 16f, -AHEAD).rotateZ((float) Math.PI).translate(px / 16f, py / 16f, pz * DRIVE / 16f).rotateZYX(zr, yr, xr);
		return shown(out, right, hold);
	}

	/**
	 * Turns and moves a posed arm so its fist can be seen: a body holds its hands at its belt or over its head, where its own
	 * eyes would not see them. A hanging arm becomes a forearm that reaches into the picture from below (a player's arm has no
	 * elbow to do that with); one that swings back sinks out of the picture below, or its shoulder would be seen ahead.
	 */
	private static Matrix4f shown(Matrix4f arm, boolean right, Hold hold) {
		// which way the arm points: its own y
		Vector3f d = VB.set(arm.m10(), arm.m11(), arm.m12());
		Vector3f f = arm.transformPosition(VA.set(0f, REACH, 0f));
		// one that is spread out sideways would come from the middle of the picture: it becomes a forearm reaching outwards
		float s = right ? 1f : -1f, back = step(0.05f, 0.55f, d.z), low = step(0.15f, 0.75f, -d.y), wide = step(0.30f, 0.80f, s * d.x) * (1f - back);
		float turn = Math.max(back, Math.max(low, wide));
		if (turn > 0f) {
			Vector3f to = new Vector3f(d.x * 0.35f + s * (-0.30f + 0.42f * wide), 0.42f + 0.20f * wide, -1f).normalize();
			to.set(d.x + (to.x - d.x) * turn, d.y + (to.y - d.y) * turn, d.z + (to.z - d.z) * turn);
			// right between two opposite ways lies nothing: over the top, then
			if (to.lengthSquared() < 0.04f) to.y += 0.5f;
			arm.rotateAroundLocal(QA.rotationTo(d, to.normalize()), f.x, f.y, f.z);
		}
		float near = NEAR * hold.bulk, z = most(-f.z, near, 0.10f);
		float out = hold.apart * (float) Math.pow(near / z, 3.0) * z;
		float x = s * -most(-(hold.apart > 0f ? most(s * f.x, out, 0.08f) : most(s * f.x, -WIDEST * z, 0.08f)), -WIDEST * z, 0.08f);
		// near the middle of the picture a fist stays under it, the more the nearer it is
		float open = OPEN * hold.bulk * (float) Math.pow(near / z, 1.5);
		float top = -open + (HIGHEST + open) * step(0.35f * open, 2f * open, Math.abs(x) / z);
		float y = -most(-most(f.y, -LOWEST * z, 0.08f), -top * z, 0.08f);
		return arm.translateLocal(x - f.x, y - f.y - back * SUNK * z, -z - f.z);
	}

	private static float step(float a, float b, float v) {
		float t = Math.clamp((v - a) / (b - a), 0f, 1f);
		return t * t * (3f - 2f * t);
	}

	/** The larger of the two, going over from one to the other within about {@code soft}. */
	private static float most(float a, float b, float soft) {
		float d = a - b;
		return 0.5f * (a + b + (float) Math.sqrt(d * d + soft * soft));
	}

	/** The arm where the game holds an empty hand; {@code down}: 0 in the picture, 1 just out of it below, 2 far below. */
	public static Matrix4f rest(boolean right, float down, Matrix4f out) {
		float s = right ? 1f : -1f;
		return out.translation(s * 0.64f, -0.6f - 0.6f * down, -0.72f).rotateY(rad(s * 45f)).translate(-s, 3.6f, 3.5f).rotateZ(rad(s * 120f)).rotateX(rad(200f)).rotateY(rad(s * -135f))
				.translate(s * 5.6f, 0f, 0f).mul(own(right, new Matrix4f()));
	}

	/** Where the game's model has the arm within its own drawing of a hand: what a matrix from here must be freed of. */
	private static Matrix4f own(boolean right, Matrix4f out) {
		float s = right ? 1f : -1f;
		return out.translation(s * -5f / 16f, 2f / 16f, 0f).rotateZ(s * 0.1f);
	}

	/** Between the resting arm and the posed one: the fist goes straight from one to the other while the arm turns. */
	private static Matrix4f between(Matrix4f rest, Matrix4f posed, float w, Matrix4f out) {
		rest.getNormalizedRotation(QA);
		posed.getNormalizedRotation(QB);
		rest.transformPosition(VA.set(0f, REACH, 0f));
		posed.transformPosition(VB.set(0f, REACH, 0f));
		QA.slerp(QB, w);
		VA.lerp(VB, w);
		return out.translation(VA).rotate(QA).translate(0f, -REACH, 0f);
	}

	/** The arm this moment: {@code w} of it does the animation; an arm that is not the main one comes up from below. */
	public static Matrix4f at(boolean right, boolean main, float down, float px, float py, float pz, float xr, float yr, float zr, Hold hold, float w, Matrix4f out) {
		rest(right, main ? down : 1.6f, A);
		return between(A, posed(right, px, py, pz, xr, yr, zr, hold, B), w, out);
	}

	/** How wide an arm is drawn that does {@code w} of its animation, 1 as wide as it is. */
	public static float girth(float w) {
		return 1f + (GIRTH - 1f) * w;
	}

	/**
	 * How much longer than it is an arm is drawn, from the fist back, so its other end is never seen: it has to reach past
	 * the edge of the picture or the eye.
	 */
	public static float stretch(Matrix4f arm) {
		Vector3f d = arm.transformDirection(VB.set(0f, 1f, 0f)).normalize();
		float most = 0f;
		// back along each of its four edges from the fist: how far to the eye's plane and to each edge of the picture
		for (int i = 0; i < 4; i++) {
			Vector3f f = arm.transformPosition(VA.set((i & 1) == 0 ? -0.15f : 0.15f, REACH, i < 2 ? -0.11f : 0.11f));
			if (f.z > -0.05f) continue;
			float far = out(-f.z, d.z);
			far = Math.min(far, out(SIDE * -f.z - f.x, SIDE * d.z + d.x));
			far = Math.min(far, out(SIDE * -f.z + f.x, SIDE * d.z - d.x));
			far = Math.min(far, out(EDGE * -f.z - f.y, EDGE * d.z + d.y));
			far = Math.min(far, out(EDGE * -f.z + f.y, EDGE * d.z - d.y));
			most = Math.max(most, far);
		}
		return Math.clamp((most + 0.14f) / LONG, 1f, 3f);
	}

	/** Where what is {@code left} and grows by {@code by} a block becomes nothing. */
	private static float out(float left, float by) {
		return left <= 0f ? 0f : by >= -1e-4f ? 9f : left / -by;
	}

	/** The arm itself: as {@code arm}, but {@code girth} wide and {@code stretch} long. */
	public static Matrix4f flesh(Matrix4f arm, boolean right, float girth, float stretch, Matrix4f out) {
		float m = right ? -1f / 16f : 1f / 16f;
		return out.set(arm).translate(m * (1f - girth), REACH * (1f - stretch), 0f).scale(girth, stretch, girth);
	}

	/** The fist of an arm, in the view's space. */
	public static Vector3f fist(Matrix4f arm, boolean right, Vector3f out) {
		return arm.transformPosition(out.set(right ? -1f / 16f : 1f / 16f, REACH, 0f));
	}

	/** The shoulder of an arm, in the view's space. */
	public static Vector3f shoulder(Matrix4f arm, Vector3f out) {
		return arm.transformPosition(out.set(0f, 0f, 0f));
	}

	/**
	 * A place of the hands' picture as a place in the world's: the hands are drawn with a field of view of their own, so what
	 * belongs at a fist is moved to where the fist is seen. {@code wide}: the tangent of half the world's field of view over
	 * that of the hands'. Relative to the eye; {@code yaw} and {@code pitch} of the look in degrees.
	 */
	public static Vector3f world(Vector3f seen, float wide, float yaw, float pitch, Vector3f out) {
		float x = seen.x * wide * DEEP, y = seen.y * wide * DEEP, z = -seen.z * DEEP;
		float sy = (float) Math.sin(rad(yaw)), cy = (float) Math.cos(rad(yaw)), sp = (float) Math.sin(rad(pitch)), cp = (float) Math.cos(rad(pitch));
		// right (-cos, 0, -sin), up (-sin sin, cos, cos sin), ahead (-sin cos, -sin, cos cos)
		return out.set(-cy * x - sy * sp * y - sy * cp * z, cp * y - sp * z, -sy * x + cy * sp * y + cy * cp * z);
	}

	private static float rad(float d) {
		return d * (float) (Math.PI / 180.0);
	}
}
