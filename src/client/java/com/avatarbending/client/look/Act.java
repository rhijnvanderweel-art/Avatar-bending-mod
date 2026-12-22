package com.avatarbending.client.look;

/**
 * A look that plays once and is over (decision 139): a burst, a crash, a lash. It stands at a place in the world and is
 * drawn from its age alone, with its place already taken relative to the eye. {@link Stage} keeps and ages them.
 */
public abstract class Act {
	public double x, y, z;
	/** Ticks since it began; a negative age waits. */
	public int age;
	/** Ticks until it is gone. */
	public float life = 20f;
	public int seed;
	/** Seen through water, ice or glass (kept up by {@link Stage}). */
	boolean veiled;

	/** Draws it with its place at {@code (ox, oy, oz)} in the brush's space, {@code t} ticks old. */
	public abstract void draw(Paint p, float ox, float oy, float oz, float t);

	/** Once a tick: a chance to throw motes or start further acts. */
	public void tick(Stage stage) {
	}

	/** How light it is where it is. What stands round real blocks asks beside them: it is dark inside one. */
	protected float light(Ground ground) {
		return Math.max(ground.light(x, y, z), ground.light(x, y + 0.6, z));
	}

	/** The lightest place right round a block or a stack of them, {@code r} blocks off its middle and at its top. */
	protected static float beside(Ground ground, double x, double y, double z, double r, double top) {
		float l = ground.light(x, y + top, z);
		for (int i = 0; i < 4; i++) l = Math.max(l, ground.light(x + (i == 0 ? r : i == 1 ? -r : 0), y + 0.5, z + (i == 2 ? r : i == 3 ? -r : 0)));
		return l;
	}

	public Act at(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}
}
