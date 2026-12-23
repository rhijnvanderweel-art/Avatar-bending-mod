package com.avatarbending.client.anim;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turning an arm or a leg from one pose into another (decision 139). A limb's turn is three numbers, and the same turn can
 * be written in more than one way: mixing the numbers themselves can send an arm the long way round, or through the chest.
 * This goes the way a body goes, straight from the one place to the other. Plain Java, so the preview uses the same.
 */
public final class Limb {
	private static final float HALF = (float) Math.PI, WHOLE = HALF * 2f;

	private Limb() {
	}

	/**
	 * Turns {@code rot} (radians about x, y and z, applied z, y, x) by the share {@code w} towards the turn x, y, z. The
	 * numbers it leaves are those nearest to the ones it goes to, so nothing jumps when it arrives.
	 */
	public static void blend(float[] rot, float x, float y, float z, float w) {
		if (w >= 1f) {
			rot[0] = x;
			rot[1] = y;
			rot[2] = z;
			return;
		}
		if (w <= 0f) return;
		Vector3f e = new Quaternionf().rotationZYX(rot[2], rot[1], rot[0]).slerp(new Quaternionf().rotationZYX(z, y, x), w).getEulerAnglesZYX(new Vector3f());
		float ax = near(e.x, x), ay = near(e.y, y), az = near(e.z, z);
		float bx = near(e.x + HALF, x), by = near(HALF - e.y, y), bz = near(e.z + HALF, z);
		boolean other = Math.abs(bx - x) + Math.abs(by - y) + Math.abs(bz - z) < Math.abs(ax - x) + Math.abs(ay - y) + Math.abs(az - z);
		rot[0] = other ? bx : ax;
		rot[1] = other ? by : ay;
		rot[2] = other ? bz : az;
	}

	/** The same direction as {@code a}, written as near to {@code to} as it goes. */
	private static float near(float a, float to) {
		return a - WHOLE * Math.round((a - to) / WHOLE);
	}
}
