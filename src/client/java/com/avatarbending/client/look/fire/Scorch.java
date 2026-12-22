package com.avatarbending.client.look.fire;

import com.avatarbending.client.look.Act;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Layer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;

/** The soot fire leaves where it struck (decision 139): a black star on that face, its cracks glowing for a moment, slowly crumbling away. */
public final class Scorch extends Act {
	private final float size, nx, ny, nz;
	private final boolean blue;

	public Scorch(float size, float nx, float ny, float nz, boolean blue) {
		this.size = size;
		this.nx = nx;
		this.ny = ny;
		this.nz = nz;
		this.blue = blue;
		life = 150f;
	}

	@Override
	public void draw(Paint p, float x, float y, float z, float t) {
		p.use(Layer.MARK, 0, Ink.SMOKE).grain(Paint.G16).seed(seed).tone(p.light, Rand.out(t / 4f, 2f), blue ? 0f : 1f - Rand.smooth(4f, 34f, t)).life(1f - Rand.smooth(0.55f, 1f, t / life));
		float ax = Math.abs(ny) > 0.7f ? 1f : -nz, az = Math.abs(ny) > 0.7f ? 0f : nx, l = (float) Math.sqrt(ax * ax + az * az);
		ax /= l;
		az /= l;
		float bx = ny * az, by = nz * ax - nx * az, bz = -ny * ax;
		p.card(x + nx * 0.02f, y + ny * 0.02f, z + nz * 0.02f, ax * size, 0f, az * size, bx * size, by * size, bz * size);
	}
}
