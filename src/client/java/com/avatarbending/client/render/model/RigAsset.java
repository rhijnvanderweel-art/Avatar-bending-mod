package com.avatarbending.client.render.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * A rigged mesh modelled in Blender (decisions 126, 127): one mesh, a skeleton, and for every vertex up to four bones
 * that carry it, written by {@code tools/blender/build_koizilla.py} as a gzipped {@code .abr} file ("ABR2") under
 * {@code assets/avatarbending/models/rig/}. Unlike a {@link MeshAsset} it has no frames: the game poses the bones itself
 * and {@link #skin} moves the vertices with them. Markers are named points that ride on a bone (the eyes, the palms).
 * The triangles come in named groups (the opaque body, the part of it that shines, the translucent skirt and skin over
 * the chest), each drawn its own way. Loaded once on first use; a file that cannot be read is reported once and
 * {@link #get} returns null.
 */
public final class RigAsset {
	private static final Map<Identifier, RigAsset> CACHE = new HashMap<>();
	private static final int[] NONE = new int[0];

	public final int bones;
	public final String[] boneNames;
	public final int[] parent;
	/** Each bone's resting place (its head), 3 per bone. */
	public final float[] head;
	public final String[] markerNames;
	public final int[] markerBone;
	public final float[] markerPos;
	public final int vertices;
	/** Resting positions and normals, 3 per vertex. */
	public final float[] pos, nrm;
	public final float[] u, v;
	public final int[] color;
	/** Four bones per vertex and their weights (summing to 1), the heaviest first. */
	public final int[] bone;
	public final float[] weight;
	/** How much the surface ripples at each vertex (0..1). */
	public final float[] flow;
	/** Triangles by group name: 3 vertex indices each. */
	public final Map<String, int[]> groups = new HashMap<>();

	private RigAsset(DataInputStream in) throws IOException {
		byte[] magic = new byte[4];
		in.readFully(magic);
		if (magic[0] != 'A' || magic[1] != 'B' || magic[2] != 'R' || magic[3] != '2') throw new IOException("not an ABR2 rig");
		bones = in.readInt();
		if (bones < 1 || bones > 255) throw new IOException("bad bone count");
		boneNames = new String[bones];
		parent = new int[bones];
		head = new float[bones * 3];
		for (int i = 0; i < bones; i++) {
			boneNames[i] = in.readUTF();
			parent[i] = in.readShort();
			if (parent[i] >= i) throw new IOException("a bone before its parent");
			for (int c = 0; c < 3; c++) head[i * 3 + c] = in.readFloat();
		}
		int markers = in.readInt();
		if (markers < 0 || markers > 255) throw new IOException("bad marker count");
		markerNames = new String[markers];
		markerBone = new int[markers];
		markerPos = new float[markers * 3];
		for (int i = 0; i < markers; i++) {
			markerNames[i] = in.readUTF();
			markerBone[i] = in.readShort();
			if (markerBone[i] < 0 || markerBone[i] >= bones) throw new IOException("marker on no bone");
			for (int c = 0; c < 3; c++) markerPos[i * 3 + c] = in.readFloat();
		}
		vertices = in.readInt();
		if (vertices < 3 || vertices > 1_000_000) throw new IOException("bad vertex count");
		pos = new float[vertices * 3];
		nrm = new float[vertices * 3];
		u = new float[vertices];
		v = new float[vertices];
		color = new int[vertices];
		bone = new int[vertices * 4];
		weight = new float[vertices * 4];
		flow = new float[vertices];
		for (int i = 0; i < vertices; i++) {
			for (int c = 0; c < 3; c++) pos[i * 3 + c] = in.readFloat();
			for (int c = 0; c < 3; c++) nrm[i * 3 + c] = in.readByte() / 127f;
			u[i] = in.readFloat();
			v[i] = in.readFloat();
			color[i] = in.readInt();
			for (int k = 0; k < 4; k++) {
				bone[i * 4 + k] = in.readUnsignedByte();
				if (bone[i * 4 + k] >= bones) throw new IOException("vertex on no bone");
			}
			for (int k = 0; k < 4; k++) weight[i * 4 + k] = in.readUnsignedByte() / 255f;
			flow[i] = in.readUnsignedByte() / 255f;
		}
		int count = in.readInt();
		for (int g = 0; g < count; g++) {
			String name = in.readUTF();
			int n = in.readInt();
			if (n < 0 || n % 3 != 0 || n > 6_000_000) throw new IOException("bad group " + name);
			int[] tris = new int[n];
			for (int i = 0; i < n; i++) {
				tris[i] = in.readInt();
				if (tris[i] < 0 || tris[i] >= vertices) throw new IOException("triangle index out of range");
			}
			groups.put(name, tris);
		}
	}

	/** The rig at {@code assets/<namespace>/<path>}, or null when it cannot be read. */
	public static RigAsset get(Identifier id) {
		if (CACHE.containsKey(id)) return CACHE.get(id);
		RigAsset rig = null;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
			rig = new RigAsset(new DataInputStream(new BufferedInputStream(new GZIPInputStream(in))));
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the rig {}: {}", id, e.toString());
		}
		CACHE.put(id, rig);
		return rig;
	}

	/** Triangles of a group (3 indices each), empty if the rig has no such group. */
	public int[] group(String name) {
		return groups.getOrDefault(name, NONE);
	}

	public int bone(String name) {
		for (int i = 0; i < bones; i++) {
			if (boneNames[i].equals(name)) return i;
		}
		return -1;
	}

	public int marker(String name) {
		for (int i = 0; i < markerNames.length; i++) {
			if (markerNames[i].equals(name)) return i;
		}
		return -1;
	}

	/** A bone's resting head as a vector. */
	public Vector3f headOf(int bone) {
		return new Vector3f(head[bone * 3], head[bone * 3 + 1], head[bone * 3 + 2]);
	}

	/** A marker's resting place as a vector. */
	public Vector3f markerRest(int index) {
		return new Vector3f(markerPos[index * 3], markerPos[index * 3 + 1], markerPos[index * 3 + 2]);
	}

	/**
	 * Moves every vertex with its bones. {@code world} holds each bone's matrix in the pose (where its head is and how
	 * it is turned); the results go into {@code outPos} and {@code outNrm} (3 per vertex).
	 */
	public void skin(Matrix4f[] world, float[] outPos, float[] outNrm) {
		Matrix4f[] sk = new Matrix4f[bones];
		for (int b = 0; b < bones; b++) sk[b] = new Matrix4f(world[b]).translate(-head[b * 3], -head[b * 3 + 1], -head[b * 3 + 2]);
		Vector3f a = new Vector3f(), c = new Vector3f(), na = new Vector3f(), nc = new Vector3f();
		for (int i = 0; i < vertices; i++) {
			int k = i * 3, q = i * 4;
			a.zero();
			na.zero();
			for (int j = 0; j < 4; j++) {
				float w = weight[q + j];
				if (w <= 0f) continue;
				Matrix4f m = sk[bone[q + j]];
				m.transformPosition(pos[k], pos[k + 1], pos[k + 2], c);
				m.transformDirection(nrm[k], nrm[k + 1], nrm[k + 2], nc);
				a.fma(w, c);
				na.fma(w, nc);
			}
			outPos[k] = a.x;
			outPos[k + 1] = a.y;
			outPos[k + 2] = a.z;
			float n = na.length();
			if (n > 1e-6f) na.div(n);
			outNrm[k] = na.x;
			outNrm[k + 1] = na.y;
			outNrm[k + 2] = na.z;
		}
	}

	/** Where a marker is in the pose. */
	public Vector3f marker(int index, Matrix4f[] world, Vector3f out) {
		int b = markerBone[index];
		return world[b].transformPosition(markerPos[index * 3] - head[b * 3], markerPos[index * 3 + 1] - head[b * 3 + 1],
				markerPos[index * 3 + 2] - head[b * 3 + 2], out);
	}
}
