package com.avatarbending.client.render.model;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import com.avatarbending.AvatarBending;

/**
 * A rigged mesh modelled in Blender (decision 126): one mesh, a skeleton, and for every vertex the one or two bones
 * that carry it, written by {@code tools/blender/build_koizilla.py} as an {@code .abr} file under
 * {@code assets/avatarbending/models/rig/}. Unlike a {@link MeshAsset} it has no frames: the game poses the bones
 * itself and {@link #skin} moves the vertices with them. Markers are named points that ride on a bone (the eyes, the
 * palms). Loaded once on first use; a file that cannot be read is reported once and {@link #get} returns null.
 */
public final class RigAsset {
	private static final Map<Identifier, RigAsset> CACHE = new HashMap<>();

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
	public final int[] bone0, bone1;
	/** The first bone's share of each vertex (the second has the rest). */
	public final float[] weight;
	/** How much the surface ripples at each vertex (0..1). */
	public final float[] flow;
	public final int[] tris;

	private RigAsset(DataInputStream in) throws IOException {
		byte[] magic = new byte[4];
		in.readFully(magic);
		if (magic[0] != 'A' || magic[1] != 'B' || magic[2] != 'R' || magic[3] != '1') throw new IOException("not an ABR1 rig");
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
		int triangles = in.readInt();
		if (vertices < 3 || vertices > 65535 || triangles < 1) throw new IOException("bad mesh header");
		pos = new float[vertices * 3];
		nrm = new float[vertices * 3];
		u = new float[vertices];
		v = new float[vertices];
		color = new int[vertices];
		bone0 = new int[vertices];
		bone1 = new int[vertices];
		weight = new float[vertices];
		flow = new float[vertices];
		for (int i = 0; i < vertices; i++) {
			for (int c = 0; c < 3; c++) pos[i * 3 + c] = in.readFloat();
			for (int c = 0; c < 3; c++) nrm[i * 3 + c] = in.readByte() / 127f;
			u[i] = in.readFloat();
			v[i] = in.readFloat();
			color[i] = in.readInt();
			bone0[i] = in.readUnsignedByte();
			bone1[i] = in.readUnsignedByte();
			weight[i] = in.readUnsignedByte() / 255f;
			flow[i] = in.readUnsignedByte() / 255f;
			if (bone0[i] >= bones || bone1[i] >= bones) throw new IOException("vertex on no bone");
		}
		tris = new int[triangles * 3];
		for (int i = 0; i < tris.length; i++) {
			tris[i] = in.readUnsignedShort();
			if (tris[i] >= vertices) throw new IOException("triangle index out of range");
		}
	}

	/** The rig at {@code assets/<namespace>/<path>}, or null when it cannot be read. */
	public static RigAsset get(Identifier id) {
		if (CACHE.containsKey(id)) return CACHE.get(id);
		RigAsset rig = null;
		try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
			rig = new RigAsset(new DataInputStream(new BufferedInputStream(in)));
		} catch (IOException | RuntimeException e) {
			AvatarBending.LOGGER.warn("Could not read the rig {}: {}", id, e.toString());
		}
		CACHE.put(id, rig);
		return rig;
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

	/**
	 * Moves every vertex with its bones. {@code world} holds each bone's matrix in the pose (where its head is and how
	 * it is turned); the results go into {@code outPos} and {@code outNrm} (3 per vertex).
	 */
	public void skin(Matrix4f[] world, float[] outPos, float[] outNrm) {
		Matrix4f[] sk = new Matrix4f[bones];
		for (int b = 0; b < bones; b++) sk[b] = new Matrix4f(world[b]).translate(-head[b * 3], -head[b * 3 + 1], -head[b * 3 + 2]);
		Vector3f a = new Vector3f(), c = new Vector3f();
		for (int i = 0; i < vertices; i++) {
			int k = i * 3;
			float w = weight[i];
			Matrix4f m0 = sk[bone0[i]];
			m0.transformPosition(pos[k], pos[k + 1], pos[k + 2], a);
			if (w < 0.999f) {
				Matrix4f m1 = sk[bone1[i]];
				m1.transformPosition(pos[k], pos[k + 1], pos[k + 2], c);
				a.lerp(c, 1f - w);
			}
			outPos[k] = a.x;
			outPos[k + 1] = a.y;
			outPos[k + 2] = a.z;
			m0.transformDirection(nrm[k], nrm[k + 1], nrm[k + 2], a);
			if (w < 0.999f) {
				sk[bone1[i]].transformDirection(nrm[k], nrm[k + 1], nrm[k + 2], c);
				a.lerp(c, 1f - w);
			}
			float n = a.length();
			if (n > 1e-6f) a.div(n);
			outNrm[k] = a.x;
			outNrm[k + 1] = a.y;
			outNrm[k + 2] = a.z;
		}
	}

	/** Where a marker is in the pose. */
	public Vector3f marker(int index, Matrix4f[] world, Vector3f out) {
		int b = markerBone[index];
		return world[b].transformPosition(markerPos[index * 3] - head[b * 3], markerPos[index * 3 + 1] - head[b * 3 + 1],
				markerPos[index * 3 + 2] - head[b * 3 + 2], out);
	}
}
