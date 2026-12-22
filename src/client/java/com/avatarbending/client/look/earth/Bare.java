package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Ground;

/**
 * The ground as it is without the blocks that were just bent up out of it (decision 139): a wall's first row may stand
 * there already when its cracks are laid over the ground, and they must run on under it, not up its face.
 */
final class Bare implements Ground {
	/** Which columns the bent blocks stand in. */
	interface Taken {
		boolean at(double x, double z);
	}

	private final Ground real;
	private final double foot;
	private final Taken taken;

	Bare(Ground real, double foot, Taken taken) {
		this.real = real;
		this.foot = foot;
		this.taken = taken;
	}

	@Override
	public double floor(double x, double y, double z) {
		double f = real.floor(x, y, z);
		return f > foot + 0.5 && taken.at(x, z) ? foot : f;
	}

	@Override
	public boolean solid(double x, double y, double z) {
		return real.solid(x, y, z);
	}

	@Override
	public float light(double x, double y, double z) {
		return real.light(x, y, z);
	}
}
