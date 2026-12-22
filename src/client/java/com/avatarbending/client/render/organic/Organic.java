package com.avatarbending.client.render.organic;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * A smooth round tube along a curve (decision 130), its radius changing along it and the texture running along it so what
 * it is made of flows. See-through and brighter where its surface is seen edge-on (a rim, as real water looks), which
 * needs the eye's position in the shape's own coordinates ({@code eye}). Rebuilt every frame, so it can move. Vertices
 * are quads (the entity render types). Its other shapes went when the basic moves got their own looks (decision 139).
 */
public final class Organic {
	public static final Identifier FLOW = AvatarBending.id("textures/entity/water/flow.png");
	public static final Identifier FOAM = AvatarBending.id("textures/entity/water/foam.png");

	private Organic() {
	}

	/** A colour brightened towards white and made more solid where the surface is seen edge-on. */
	static int shade(int argb, float rim, float nx, float ny, float nz, float vx, float vy, float vz) {
		if (rim <= 0f) return argb;
		float vl = Mth.sqrt(vx * vx + vy * vy + vz * vz);
		float edge = vl < 1e-4f ? 0f : 1f - Math.abs((nx * vx + ny * vy + nz * vz) / vl);
		float k = rim * edge * edge;
		int a = argb >>> 24, r = (argb >> 16) & 255, g = (argb >> 8) & 255, bl = argb & 255;
		a = Math.min(255, (int) (a * (0.7f + 0.3f * edge) + 90 * k));
		r = (int) (r + (255 - r) * k);
		g = (int) (g + (255 - g) * k);
		bl = (int) (bl + (255 - bl) * k);
		return a << 24 | r << 16 | g << 8 | bl;
	}

	private static void vertex(PoseStack.Pose p, VertexConsumer b, float x, float y, float z, float u, float v, int argb, int light,
			float nx, float ny, float nz) {
		b.addVertex(p, x, y, z).setColor(argb).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, nx, ny, nz);
	}

	/**
	 * A tube along {@code pts} (at least two), radius {@code radii[i]} at each. Around it the texture's u runs
	 * {@code uRepeat} times; along it v = distance * {@code vScale} + {@code vOffset} (scroll vOffset to make it flow).
	 */
	public static void tube(PoseStack.Pose p, VertexConsumer b, Vec3[] pts, float[] radii, int sides, float uRepeat, float vScale,
			float vOffset, int argb, float rim, Vec3 eye, int light) {
		int n = pts.length;
		if (n < 2) return;
		Vec3[] tan = new Vec3[n], nor = new Vec3[n], bin = new Vec3[n];
		for (int i = 0; i < n; i++) {
			Vec3 d = pts[Math.min(n - 1, i + 1)].subtract(pts[Math.max(0, i - 1)]);
			tan[i] = d.lengthSqr() < 1e-10 ? (i > 0 ? tan[i - 1] : new Vec3(0, 0, 1)) : d.normalize();
		}
		// parallel transport: the frame turns with the curve, never flipping
		Vec3 up = Math.abs(tan[0].y) < 0.9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
		nor[0] = up.subtract(tan[0].scale(up.dot(tan[0]))).normalize();
		for (int i = 1; i < n; i++) {
			Vec3 m = nor[i - 1].subtract(tan[i].scale(nor[i - 1].dot(tan[i])));
			nor[i] = m.lengthSqr() < 1e-10 ? nor[i - 1] : m.normalize();
		}
		for (int i = 0; i < n; i++) bin[i] = tan[i].cross(nor[i]);
		float[] along = new float[n];
		for (int i = 1; i < n; i++) along[i] = along[i - 1] + (float) pts[i].distanceTo(pts[i - 1]);
		for (int i = 0; i < n - 1; i++) {
			for (int k = 0; k < sides; k++) {
				ring(p, b, pts, radii, nor, bin, along, i, k, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i, k + 1, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i + 1, k + 1, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
				ring(p, b, pts, radii, nor, bin, along, i + 1, k, sides, uRepeat, vScale, vOffset, argb, rim, eye, light);
			}
		}
	}

	private static void ring(PoseStack.Pose p, VertexConsumer b, Vec3[] pts, float[] radii, Vec3[] nor, Vec3[] bin, float[] along, int i,
			int k, int sides, float uRepeat, float vScale, float vOffset, int argb, float rim, Vec3 eye, int light) {
		double a = 2 * Math.PI * k / sides;
		double c = Math.cos(a), s = Math.sin(a);
		float nx = (float) (nor[i].x * c + bin[i].x * s), ny = (float) (nor[i].y * c + bin[i].y * s), nz = (float) (nor[i].z * c + bin[i].z * s);
		float r = radii[i];
		float x = (float) pts[i].x + nx * r, y = (float) pts[i].y + ny * r, z = (float) pts[i].z + nz * r;
		int col = shade(argb, rim, nx, ny, nz, (float) eye.x - x, (float) eye.y - y, (float) eye.z - z);
		vertex(p, b, x, y, z, uRepeat * k / sides, along[i] * vScale + vOffset, col, light, nx, ny, nz);
	}
}
