package com.avatarbending.client.look;

import org.joml.Vector3f;

/** A place with a front, a right and an up (decision 139), so a look can be laid out in its own directions. */
public final class Frame {
	public float x, y, z, fx, fy, fz, rx, ry, rz, ux, uy, uz;

	/** At a place, facing the unit {@code (dx, dy, dz)}, its right level. */
	public Frame set(float x, float y, float z, float dx, float dy, float dz) {
		this.x = x;
		this.y = y;
		this.z = z;
		fx = dx;
		fy = dy;
		fz = dz;
		rx = -dz;
		ry = 0f;
		rz = dx;
		float l = (float) Math.sqrt(rx * rx + rz * rz);
		if (l < 1e-3f) {
			rx = 1f;
			rz = 0f;
			l = 1f;
		}
		rx /= l;
		rz /= l;
		// up = right x front
		ux = ry * fz - rz * fy;
		uy = rz * fx - rx * fz;
		uz = rx * fy - ry * fx;
		return this;
	}

	public Frame set(Vector3f at, Vector3f dir) {
		return set(at.x, at.y, at.z, dir.x, dir.y, dir.z);
	}

	/** The point {@code f} blocks ahead, {@code r} to the right and {@code u} up. */
	public Vector3f at(float f, float r, float u, Vector3f out) {
		return out.set(x + fx * f + rx * r + ux * u, y + fy * f + ry * r + uy * u, z + fz * f + rz * r + uz * u);
	}

	/** The same as a direction. */
	public Vector3f dir(float f, float r, float u, Vector3f out) {
		return out.set(fx * f + rx * r + ux * u, fy * f + ry * r + uy * u, fz * f + rz * r + uz * u);
	}

	/** A point on the circle of radius {@code q} round the front line, {@code f} ahead. */
	public Vector3f round(float f, float q, float angle, Vector3f out) {
		return at(f, q * (float) Math.cos(angle), q * (float) Math.sin(angle), out);
	}
}
