package com.avatarbending.client.look.fire;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.avatarbending.client.look.Rand;

/**
 * The Fire Bow as its own archer sees it (decision 139), in the view's space (x to the right, y up, looking down -z): the
 * left fist on the grip, the bow leaning over and turned a little so its curve is seen and not just its edge, the right
 * fist on the string. As the string comes back to the jaw the bow swings round until the arrow points at what is in the
 * middle of the picture.
 */
public final class OwnBow {
	/** The left fist at rest and with the string drawn, and where the right one brings the string. */
	private static final Vector3f GRIP = new Vector3f(-0.24f, -0.25f, -0.82f), AIMED = new Vector3f(-0.07f, -0.22f, -0.86f), JAW = new Vector3f(-0.03f, -0.21f, -0.42f);
	/** The right fist waits this far from the string. */
	private static final Vector3f WAITS = new Vector3f(0.20f, -0.07f, 0.02f);
	private static final Vector3f LEFT = new Vector3f(0.42f, 0.55f, -0.72f).normalize(), ELBOW = new Vector3f(0.52f, -0.72f, -0.20f);
	private static final float SCALE = 0.86f, REACH = 10f / 16f, LEAN = 38f;

	private OwnBow() {
	}

	/** From the bow's space to the view's; {@code pull} 0 at rest .. 1 fully drawn. */
	public static Matrix4f frame(float pull, Matrix4f out) {
		Vector3f g = new Vector3f(GRIP).lerp(AIMED, pull);
		// its z at rest off to the left, drawn at the middle of the picture; its y up, then leaning over to the left
		Vector3f z = new Vector3f(-0.66f, 0.08f, -0.75f).lerp(new Vector3f(0f, 0f, -12f).sub(g).normalize(), pull).normalize();
		Vector3f x = new Vector3f(0f, 1f, 0f).cross(z).normalize(), y = new Vector3f(z).cross(x);
		out.set(x.x, x.y, x.z, 0f, y.x, y.y, y.z, 0f, z.x, z.y, z.z, 0f, g.x, g.y, g.z, 1f);
		return out.rotateZ(-LEAN * 0.017453292f).scale(SCALE);
	}

	/** Where the string is brought to when it is fully drawn, in the view's space. */
	public static Vector3f jaw() {
		return new Vector3f(JAW);
	}

	/** Where the arrow lies over the grip, in the bow's space: on top of the fist, where it is seen. */
	public static Vector3f rest() {
		return new Vector3f(0.155f, 0.105f, 0.05f);
	}

	/** An arm on the bow, from the arm's space (its pivot, y down the arm) to the view's. */
	public static Matrix4f arm(boolean right, float pull, Matrix4f out) {
		Matrix4f bow = frame(pull, new Matrix4f());
		Vector3f fist = bow.transformPosition(new Vector3f(0f, 0f, right ? Bow.TIP_Z : 0f));
		if (right) {
			float waits = 1f - Rand.smooth(0f, 0.3f, pull);
			fist.add(WAITS.x * waits, WAITS.y * waits, WAITS.z * waits).lerp(JAW, pull);
		}
		Vector3f along = right ? new Vector3f(fist).sub(ELBOW).normalize() : LEFT;
		float m = right ? -1f / 16f : 1f / 16f;
		return out.translation(fist).rotate(new Quaternionf().rotationTo(0f, 1f, 0f, along.x, along.y, along.z)).translate(-m, -REACH, 0f);
	}
}
