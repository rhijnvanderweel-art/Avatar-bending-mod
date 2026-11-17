package com.avatarbending.client.render.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * An animated mesh modelled in Blender (decision 113): frames of one mesh with the same vertices and triangles, written
 * by {@code tools/blender/abx.py} as a {@code .abm} file under {@code assets/avatarbending/models/mesh/}. Per vertex a
 * UV and a colour (with alpha); per frame a position and a normal. Drawing blends two neighbouring frames, so the
 * shape flows between Blender's keys. Loaded once on first use; a file that cannot be read is reported once and
 * {@link #get} returns null, so the caller can fall back to its old look.
 */
public final class MeshAsset {
	private static final Map<Identifier, MeshAsset> CACHE = new HashMap<>();
	/** A triangle sent as a quad: its last corner twice. */
	private static final int[] QUAD_CORNERS = {0, 1, 2, 2};

	public final int frames;
	public final int vertices;
	private final float[] u;
	private final float[] v;
	private final int[] color;
	/** frames x vertices x 3, in 1/8192 model units. */
	private final short[] pos;
	/** frames x vertices x 3, in 1/127. */
	private final byte[] nrm;
	private final int[] tris;
	/** The blended frame, reused between draws (render thread only). */
	private final float[] scratch;

	private MeshAsset(int frames, int vertices, float[] u, float[] v, int[] color, short[] pos, byte[] nrm, int[] tris) {
		this.frames = frames;
		this.vertices = vertices;
		this.u = u;
		this.v = v;
		this.color = color;
		this.pos = pos;
		this.nrm = nrm;
		this.tris = tris;
		this.scratch = new float[vertices * 6];
	}

	/** The mesh at {@code assets/<namespace>/<path>}, or null when it cannot be read. */
	public static MeshAsset get(Identifier id) {
		if (CACHE.containsKey(id)) return CACHE.get(id);
		MeshAsset mesh = null;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
			mesh = read(new DataInputStream(new BufferedInputStream(in)));
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the mesh {}: {}", id, e.toString());
		}
		CACHE.put(id, mesh);
		return mesh;
	}

	private static MeshAsset read(DataInputStream in) throws IOException {
		byte[] magic = new byte[4];
		in.readFully(magic);
		if (magic[0] != 'A' || magic[1] != 'B' || magic[2] != 'M' || magic[3] != '1') throw new IOException("not an ABM1 mesh");
		int frames = in.readInt(), vertices = in.readInt(), triangles = in.readInt();
		if (frames < 1 || vertices < 3 || triangles < 1 || vertices > 65535) throw new IOException("bad mesh header");
		float[] u = new float[vertices], v = new float[vertices];
		int[] color = new int[vertices];
		for (int i = 0; i < vertices; i++) {
			u[i] = in.readFloat();
			v[i] = in.readFloat();
			color[i] = in.readInt();
		}
		short[] pos = new short[frames * vertices * 3];
		byte[] nrm = new byte[frames * vertices * 3];
		for (int f = 0; f < frames; f++) {
			for (int i = 0; i < vertices; i++) {
				int k = (f * vertices + i) * 3;
				pos[k] = in.readShort();
				pos[k + 1] = in.readShort();
				pos[k + 2] = in.readShort();
				nrm[k] = in.readByte();
				nrm[k + 1] = in.readByte();
				nrm[k + 2] = in.readByte();
			}
		}
		int[] tris = new int[triangles * 3];
		for (int i = 0; i < tris.length; i++) {
			tris[i] = in.readUnsignedShort();
			if (tris[i] >= vertices) throw new IOException("triangle index out of range");
		}
		return new MeshAsset(frames, vertices, u, v, color, pos, nrm, tris);
	}

	/**
	 * Draws the mesh at {@code frame} (0 .. frames-1, fractions blend two frames) in the pose's space. The UVs move by
	 * ({@code du}, {@code dv}); every colour is multiplied by {@code tint} (RGB) and its alpha by {@code alpha}.
	 */
	public void submit(PoseStack.Pose p, VertexConsumer buffer, float frame, float du, float dv, int tint, float alpha, int light) {
		float f = Math.max(0f, Math.min(frames - 1, frame));
		int a = Math.min(frames - 1, (int) f), b = Math.min(frames - 1, a + 1);
		float t = f - a;
		int baseA = a * vertices * 3, baseB = b * vertices * 3;
		for (int i = 0; i < vertices; i++) {
			int ka = baseA + i * 3, kb = baseB + i * 3, s = i * 6;
			for (int c = 0; c < 3; c++) {
				scratch[s + c] = (pos[ka + c] + (pos[kb + c] - pos[ka + c]) * t) / 8192f;
				scratch[s + 3 + c] = (nrm[ka + c] + (nrm[kb + c] - nrm[ka + c]) * t) / 127f;
			}
		}
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int i = 0; i < tris.length; i += 3) {
			// the buffer takes quads: each triangle is a quad with its last corner doubled
			vertex(p, buffer, tris[i], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[i + 1], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[i + 2], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[i + 2], du, dv, tr, tg, tb, alpha, light);
		}
	}

	/** Moves one vertex and turns its normal (model space: x y z in {@code v[0..2]}, the normal in {@code n[0..2]}). */
	@FunctionalInterface
	public interface Bend {
		void apply(float[] v, float[] n);
	}

	/**
	 * Like {@link #submit}, but every vertex is moved and its normal turned by {@code bend} first (decision 130: Koh's
	 * long body follows the path his head took, round corners and up walls, instead of trailing straight behind his head
	 * into the rock).
	 */
	public void submitBent(PoseStack.Pose p, VertexConsumer buffer, float frame, int tint, float alpha, int light, Bend bend) {
		float f = Math.max(0f, Math.min(frames - 1, frame));
		int a = Math.min(frames - 1, (int) f), b = Math.min(frames - 1, a + 1);
		float t = f - a;
		int baseA = a * vertices * 3, baseB = b * vertices * 3;
		float[] v = new float[3], n = new float[3];
		for (int i = 0; i < vertices; i++) {
			int ka = baseA + i * 3, kb = baseB + i * 3, s = i * 6;
			for (int c = 0; c < 3; c++) {
				v[c] = (pos[ka + c] + (pos[kb + c] - pos[ka + c]) * t) / 8192f;
				n[c] = (nrm[ka + c] + (nrm[kb + c] - nrm[ka + c]) * t) / 127f;
			}
			bend.apply(v, n);
			scratch[s] = v[0];
			scratch[s + 1] = v[1];
			scratch[s + 2] = v[2];
			scratch[s + 3] = n[0];
			scratch[s + 4] = n[1];
			scratch[s + 5] = n[2];
		}
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int i = 0; i < tris.length; i += 3) {
			for (int k : QUAD_CORNERS) vertex(p, buffer, tris[i + k], 0f, 0f, tr, tg, tb, alpha, light);
		}
	}

	/** Moves one vertex (model space, x y z in {@code v[0..2]}) before it is drawn. */
	@FunctionalInterface
	public interface Warp {
		void apply(float[] v);
	}

	/**
	 * Like {@link #submit}, but every vertex is first moved by {@code warp} (decision 121: the tsunami sinks where it hit
	 * a cliff and its foot reaches down into gaps). Normals stay as modelled.
	 */
	public void submitWarped(PoseStack.Pose p, VertexConsumer buffer, float frame, float du, float dv, int tint, float alpha, int light,
			Warp warp) {
		submitWarped(p, buffer, frame, du, dv, tint, alpha, light, warp, Float.NEGATIVE_INFINITY, Float.POSITIVE_INFINITY);
	}

	/**
	 * Like the other, but only the part of the mesh whose model x lies between {@code xMin} and {@code xMax} is
	 * drawn (decision 125: the tsunami is thousands of blocks wide and only the stretch within sight is worth sending
	 * to the graphics card). Vertices outside are not even warped; a triangle with a corner outside is left out.
	 */
	public void submitWarped(PoseStack.Pose p, VertexConsumer buffer, float frame, float du, float dv, int tint, float alpha, int light,
			Warp warp, float xMin, float xMax) {
		float f = Math.max(0f, Math.min(frames - 1, frame));
		int a = Math.min(frames - 1, (int) f), b = Math.min(frames - 1, a + 1);
		float t = f - a;
		int baseA = a * vertices * 3, baseB = b * vertices * 3;
		float[] v = new float[3];
		for (int i = 0; i < vertices; i++) {
			int ka = baseA + i * 3, kb = baseB + i * 3, s = i * 6;
			v[0] = (pos[ka] + (pos[kb] - pos[ka]) * t) / 8192f;
			if (v[0] < xMin || v[0] > xMax) {
				scratch[s] = Float.NaN;
				continue;
			}
			for (int c = 0; c < 3; c++) {
				v[c] = (pos[ka + c] + (pos[kb + c] - pos[ka + c]) * t) / 8192f;
				scratch[s + 3 + c] = (nrm[ka + c] + (nrm[kb + c] - nrm[ka + c]) * t) / 127f;
			}
			warp.apply(v);
			scratch[s] = v[0];
			scratch[s + 1] = v[1];
			scratch[s + 2] = v[2];
		}
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int i = 0; i < tris.length; i += 3) {
			if (Float.isNaN(scratch[tris[i] * 6]) || Float.isNaN(scratch[tris[i + 1] * 6]) || Float.isNaN(scratch[tris[i + 2] * 6])) continue;
			for (int k : QUAD_CORNERS) vertex(p, buffer, tris[i + k], du, dv, tr, tg, tb, alpha, light);
		}
	}

	/**
	 * Draws a looping animation (decision 121: the Fire Bow's flames): {@code frame} wraps round, and the last frame
	 * blends into the first. With {@code premultiply} each vertex's colour is also scaled by its alpha, for additive
	 * render types that ignore alpha (a tongue of flame that fades out to its tip then also fades in the glow).
	 */
	public void submitLoop(PoseStack.Pose p, VertexConsumer buffer, float frame, float du, float dv, int tint, float alpha, int light,
			boolean premultiply) {
		float f = ((frame % frames) + frames) % frames;
		int a = (int) f, b = (a + 1) % frames;
		float t = f - a;
		int baseA = a * vertices * 3, baseB = b * vertices * 3;
		for (int i = 0; i < vertices; i++) {
			int ka = baseA + i * 3, kb = baseB + i * 3, s = i * 6;
			for (int c = 0; c < 3; c++) {
				scratch[s + c] = (pos[ka + c] + (pos[kb + c] - pos[ka + c]) * t) / 8192f;
				scratch[s + 3 + c] = (nrm[ka + c] + (nrm[kb + c] - nrm[ka + c]) * t) / 127f;
			}
		}
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int i = 0; i < tris.length; i += 3) {
			for (int k : QUAD_CORNERS) {
				int v = tris[i + k];
				if (!premultiply) {
					vertex(p, buffer, v, du, dv, tr, tg, tb, alpha, light);
					continue;
				}
				float va = ((color[v] >>> 24) & 0xFF) / 255f * alpha;
				vertex(p, buffer, v, du, dv, tr * va, tg * va, tb * va, alpha, light);
			}
		}
	}

	/**
	 * Draws a mix of two looping stretches of frames of the same mesh (decision 125: the phoenix's wing beat and its
	 * stoop): frames {@code startA .. startA + countA - 1} at {@code frameA} (wrapping round, as in {@link #submitLoop})
	 * and likewise for B, blended by {@code mix} (0: all A, 1: all B).
	 */
	public void submitLoops(PoseStack.Pose p, VertexConsumer buffer, int startA, int countA, float frameA, int startB, int countB, float frameB,
			float mix, float du, float dv, int tint, float alpha, int light, boolean premultiply) {
		countA = Math.max(1, Math.min(countA, frames - startA));
		countB = Math.max(1, Math.min(countB, frames - startB));
		float fa = ((frameA % countA) + countA) % countA, fb = ((frameB % countB) + countB) % countB;
		int ia = (int) fa, ib = (int) fb;
		float ta = fa - ia, tb = fb - ib;
		float m = Math.max(0f, Math.min(1f, mix));
		int[] base = {(startA + ia) * vertices * 3, (startA + (ia + 1) % countA) * vertices * 3, (startB + ib) * vertices * 3,
				(startB + (ib + 1) % countB) * vertices * 3};
		float[] w = {(1 - m) * (1 - ta), (1 - m) * ta, m * (1 - tb), m * tb};
		for (int i = 0; i < vertices; i++) {
			int s = i * 6;
			for (int c = 0; c < 3; c++) {
				float x = 0f, n = 0f;
				for (int k = 0; k < 4; k++) {
					if (w[k] == 0f) continue;
					x += pos[base[k] + i * 3 + c] * w[k];
					n += nrm[base[k] + i * 3 + c] * w[k];
				}
				scratch[s + c] = x / 8192f;
				scratch[s + 3 + c] = n / 127f;
			}
		}
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb2 = (tint & 0xFF) / 255f;
		for (int i = 0; i < tris.length; i += 3) {
			for (int k : QUAD_CORNERS) {
				int v = tris[i + k];
				if (!premultiply) {
					vertex(p, buffer, v, du, dv, tr, tg, tb2, alpha, light);
					continue;
				}
				float va = ((color[v] >>> 24) & 0xFF) / 255f * alpha;
				vertex(p, buffer, v, du, dv, tr * va, tg * va, tb2 * va, alpha, light);
			}
		}
	}

	/**
	 * Like {@link #submit}, but the triangles go out from the farthest to the nearest as seen from the camera (decision
	 * 118), so a see-through mesh with faces inside it (the freeze ice) blends right from every side. The camera is the
	 * origin of the pose's space.
	 */
	public void submitSorted(PoseStack.Pose p, VertexConsumer buffer, float frame, float du, float dv, int tint, float alpha, int light) {
		float f = Math.max(0f, Math.min(frames - 1, frame));
		int a = Math.min(frames - 1, (int) f), b = Math.min(frames - 1, a + 1);
		float t = f - a;
		int baseA = a * vertices * 3, baseB = b * vertices * 3;
		for (int i = 0; i < vertices; i++) {
			int ka = baseA + i * 3, kb = baseB + i * 3, s = i * 6;
			for (int c = 0; c < 3; c++) {
				scratch[s + c] = (pos[ka + c] + (pos[kb + c] - pos[ka + c]) * t) / 8192f;
				scratch[s + 3 + c] = (nrm[ka + c] + (nrm[kb + c] - nrm[ka + c]) * t) / 127f;
			}
		}
		org.joml.Vector3f cam = new org.joml.Matrix4f(p.pose()).invert().transformPosition(new org.joml.Vector3f());
		int n = tris.length / 3;
		long[] order = new long[n];
		for (int k = 0; k < n; k++) {
			float d = 0;
			for (int c = 0; c < 3; c++) {
				int s = tris[k * 3 + c] * 6;
				float dx = scratch[s] - cam.x, dy = scratch[s + 1] - cam.y, dz = scratch[s + 2] - cam.z;
				d += dx * dx + dy * dy + dz * dz;
			}
			// the bits of a positive float sort like the float: distance in the high bits, the triangle in the low ones
			order[k] = (long) Float.floatToIntBits(d) << 32 | k;
		}
		java.util.Arrays.sort(order);
		float tr = ((tint >> 16) & 0xFF) / 255f, tg = ((tint >> 8) & 0xFF) / 255f, tb = (tint & 0xFF) / 255f;
		for (int o = n - 1; o >= 0; o--) { // farthest first
			int k = (int) (order[o] & 0xFFFFFFFFL);
			vertex(p, buffer, tris[k * 3], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[k * 3 + 1], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[k * 3 + 2], du, dv, tr, tg, tb, alpha, light);
			vertex(p, buffer, tris[k * 3 + 2], du, dv, tr, tg, tb, alpha, light);
		}
	}

	private void vertex(PoseStack.Pose p, VertexConsumer buffer, int i, float du, float dv, float tr, float tg, float tb, float alpha, int light) {
		int s = i * 6;
		int c = color[i];
		int ca = Math.min(255, (int) (((c >>> 24) & 0xFF) * alpha));
		int cr = (int) (((c >> 16) & 0xFF) * tr), cg = (int) (((c >> 8) & 0xFF) * tg), cb = (int) ((c & 0xFF) * tb);
		buffer.addVertex(p, scratch[s], scratch[s + 1], scratch[s + 2]).setColor(ca << 24 | cr << 16 | cg << 8 | cb).setUv(u[i] + du, v[i] + dv)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, scratch[s + 3], scratch[s + 4], scratch[s + 5]);
	}
}
