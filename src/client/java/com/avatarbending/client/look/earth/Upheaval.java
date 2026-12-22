package com.avatarbending.client.look.earth;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Decal;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Rift;
import com.avatarbending.client.look.Stage;

/**
 * The ground breaking open where earth is torn out of it (decision 139): cracks run out over the blocks with the light of
 * the bending in them, loose blocks jump up, dust rolls away, and the light dies in the cracks before they close.
 */
public final class Upheaval extends Act {
	private final float r, force;
	private final Soil soil;
	/** Blocks bent up out of it stand within this many blocks of its middle. */
	private float under;
	private Decal ground;

	/** {@code r} how far the cracks run, {@code force} how much is thrown up (1 for a boulder torn out). */
	public Upheaval(float r, float force, Soil soil, float life) {
		this.r = r;
		this.force = force;
		this.soil = soil;
		this.life = life;
	}

	/** Something of real blocks is coming up here, {@code half} blocks to each side: the cracks run on under it. */
	public Upheaval under(float half) {
		under = half;
		return this;
	}

	@Override
	public void tick(Stage s) {
		if (age != 1) return;
		ground = new Decal(under > 0f ? new Bare(s.ground, y, (px, pz) -> Math.abs(px - x) < under && Math.abs(pz - z) < under) : s.ground, x, y, z, r);
		int n = Math.max(3, Math.round(9 * force));
		Grit.blocks(s, x, y, z, soil, n, r * 0.45f, 0.10f + 0.04f * force, 0.26f + 0.08f * force, 0.10f, 26);
		Grit.dust(s, x, y + 0.15, z, soil.dust(), Math.max(4, Math.round(8 * force)), r * 0.45f, 0.10f + 0.02f * r, 0.03f, 0.26f + 0.06f * force, 20);
	}

	@Override
	public void draw(Paint p, float ox, float oy, float oz, float t) {
		if (ground == null) return;
		float spread = Rand.out((t + 0.5f) / 6f, 2f), hot = 1f - Rand.smooth(life * 0.25f, life * 0.65f, t);
		p.use(Layer.MARK, Rift.FORM, Ink.JADE).grain(Paint.G16).seed(seed).tone(p.light, spread, hot).life(1f - Rand.smooth(0.75f, 1f, t / life));
		ground.draw(p, ox, oy, oz, r, r * spread);
	}
}
