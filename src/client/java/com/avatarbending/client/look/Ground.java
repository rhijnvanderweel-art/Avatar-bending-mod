package com.avatarbending.client.look;

/** What the looks may ask about the world (decision 139): where the ground is and how light a place is. */
public interface Ground {
	/** The height of the ground under a point, looking at most a few blocks down; NaN when there is none. */
	double floor(double x, double y, double z);

	/** True inside something solid. */
	boolean solid(double x, double y, double z);

	/** How light it is there, 0 to 1. */
	float light(double x, double y, double z);

	/**
	 * True when something see-through (water, ice, glass) stands between the eye and that place: what blends with the
	 * picture must then be drawn before it instead of after.
	 */
	default boolean veiled(double x, double y, double z) {
		return false;
	}

	/** The same, asked for the many small {@link Motes}: a quick guess will do. */
	default boolean veiledRoughly(double x, double y, double z) {
		return false;
	}
}
