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

	public Act at(double x, double y, double z) {
		this.x = x;
		this.y = y;
		this.z = z;
		return this;
	}
}
