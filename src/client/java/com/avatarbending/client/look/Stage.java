package com.avatarbending.client.look;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * Everything of the looks that lives on by itself for a moment: the {@link Act}s being played, the small flying
 * {@link Motes} and the loose pieces of ground, {@link Rubble} (decision 139). Ticked with the game, drawn every frame;
 * the offline preview runs the very same class.
 */
public final class Stage {
	private static final int MOST = 256;

	private final List<Act> acts = new ArrayList<>();
	private final List<Act> coming = new ArrayList<>();
	public final Motes motes = new Motes();
	public final Rubble rubble = new Rubble();
	public Ground ground;
	private int seeds = 1;
	private boolean ticking;

	public Stage(Ground ground) {
		this.ground = ground;
	}

	public <T extends Act> T play(T act) {
		if (act.seed == 0) act.seed = seed();
		act.veiled = ground.veiled(act.x, act.y, act.z);
		if (acts.size() + coming.size() < MOST) (ticking ? coming : acts).add(act);
		return act;
	}

	/** The newest act of a kind that is still going on and is the one meant; null when there is none. */
	public <T extends Act> T find(Class<T> kind, Predicate<T> which) {
		for (int k = 0; k < 2; k++) {
			List<Act> from = k == 0 ? coming : acts;
			for (int i = from.size() - 1; i >= 0; i--) {
				Act a = from.get(i);
				if (kind.isInstance(a) && a.age < a.life && which.test(kind.cast(a))) return kind.cast(a);
			}
		}
		return null;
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
			else if (a.age >= 0) {
				if ((a.age & 3) == 0) a.veiled = ground.veiled(a.x, a.y, a.z);
				a.tick(this);
			}
		}
		ticking = false;
		acts.addAll(coming);
		coming.clear();
		motes.tick(ground);
		rubble.tick(ground);
	}

	/** Draws everything: with {@code clear} what stands free, with {@code veiled} what is seen through water, ice or glass. */
	public void draw(Paint clear, Paint veiled, float partial, double camX, double camY, double camZ) {
		for (Act a : acts) {
			float t = a.age + partial;
			if (t < 0f || t > a.life) continue;
			Paint p = a.veiled ? veiled : clear;
			p.light = a.light(ground);
			a.draw(p, (float) (a.x - camX), (float) (a.y - camY), (float) (a.z - camZ), t);
		}
		motes.draw(clear, veiled, partial, camX, camY, camZ);
		rubble.draw(clear, partial, camX, camY, camZ);
	}

	public void clear() {
		acts.clear();
		coming.clear();
		motes.clear();
		rubble.clear();
	}
}
