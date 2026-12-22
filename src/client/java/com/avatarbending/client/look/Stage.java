package com.avatarbending.client.look;

import java.util.ArrayList;
import java.util.List;

/**
 * Everything of the looks that lives on by itself for a moment: the {@link Act}s being played and the small flying
 * {@link Motes} (decision 139). Ticked with the game, drawn every frame; the offline preview runs the very same class.
 */
public final class Stage {
	private static final int MOST = 256;

	private final List<Act> acts = new ArrayList<>();
	private final List<Act> coming = new ArrayList<>();
	public final Motes motes = new Motes();
	public Ground ground;
	private int seeds = 1;
	private boolean ticking;

	public Stage(Ground ground) {
		this.ground = ground;
	}

	public <T extends Act> T play(T act) {
		if (act.seed == 0) act.seed = seed();
		if (acts.size() + coming.size() < MOST) (ticking ? coming : acts).add(act);
		return act;
	}

	/** A fresh seed. */
	public int seed() {
		return Rand.i(seeds++, 77) & 0x7FFF;
	}

	public void tick() {
		ticking = true;
		for (int i = acts.size() - 1; i >= 0; i--) {
			Act a = acts.get(i);
			a.age++;
			if (a.age > a.life) acts.remove(i);
			else if (a.age >= 0) a.tick(this);
		}
		ticking = false;
		acts.addAll(coming);
		coming.clear();
		motes.tick(ground);
	}

	public void draw(Paint p, float partial, double camX, double camY, double camZ) {
		for (Act a : acts) {
			float t = a.age + partial;
			if (t < 0f || t > a.life) continue;
			p.light = ground.light(a.x, a.y, a.z);
			a.draw(p, (float) (a.x - camX), (float) (a.y - camY), (float) (a.z - camZ), t);
		}
		motes.draw(p, partial, camX, camY, camZ, ground);
	}

	public void clear() {
		acts.clear();
		coming.clear();
		motes.clear();
	}
}
