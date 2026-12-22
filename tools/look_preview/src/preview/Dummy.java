package preview;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonParser;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.anim.AnimationDef;
import com.avatarbending.anim.AnimationDef.Bone;

/** The stand-in player of the preview: the game's body and its pose layer's arithmetic, posed by real animation files. */
final class Dummy {
	static final Bone[] PARTS = {Bone.HEAD, Bone.BODY, Bone.RIGHT_ARM, Bone.LEFT_ARM, Bone.RIGHT_LEG, Bone.LEFT_LEG};
	private static final float[][] PIVOT = {{0, 0, 0}, {0, 0, 0}, {-5, 2, 0}, {5, 2, 0}, {-1.9f, 12, 0}, {1.9f, 12, 0}};

	private record Playing(AnimationDef def, float start, float stop) {
	}

	final Vector3f pos = new Vector3f();
	float yaw, headYaw, headPitch;
	int skin;
	boolean hidden;
	private final List<Playing> anims = new ArrayList<>();
	final Matrix4f[] part = new Matrix4f[PARTS.length];

	Dummy(float x, float y, float z, float yaw, int skin) {
		pos.set(x, y, z);
		this.yaw = yaw;
		this.skin = skin;
		for (int i = 0; i < part.length; i++) part[i] = new Matrix4f();
	}

	/** Plays an animation from {@code start} on (until {@code stop}). */
	Dummy play(String id, float start, float stop) {
		try {
			String raw = Files.readString(Path.of(System.getProperty("anims"), id + ".json"));
			anims.add(new Playing(AnimationDef.parse(id, raw, JsonParser.parseString(raw).getAsJsonObject()), start, stop));
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
		return this;
	}

	Dummy play(String id, float start) {
		return play(id, start, Float.MAX_VALUE);
	}

	void pose(float t) {
		float[][] rot = new float[Bone.values().length][3], off = new float[Bone.values().length][3];
		rot[Bone.HEAD.ordinal()][0] = headPitch;
		rot[Bone.HEAD.ordinal()][1] = headYaw;
		float attach = 0, aim = 0;
		float[] r = new float[3], p = new float[3];
		for (Playing a : anims) {
			float at = t - a.start;
			AnimationDef d = a.def;
			if (at < 0) continue;
			float w = d.blendIn <= 0 ? 1 : smooth(at / d.blendIn);
			if (!d.loop && !d.hold && at > d.length) w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - smooth((at - d.length) / d.blendOut));
			if (t > a.stop) w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - smooth((t - a.stop) / d.blendOut));
			if (w <= 0) continue;
			for (Bone b : d.bones.keySet()) {
				if (!d.sample(d.bones, b, at, r, p)) continue;
				int k = b.ordinal();
				if (b == Bone.BODY) r[1] = Math.max(-75, Math.min(75, r[1]));
				boolean add = d.additive.contains(b);
				for (int c = 0; c < 3; c++) {
					rot[k][c] = add ? rot[k][c] + r[c] * w : rot[k][c] + (r[c] - rot[k][c]) * w;
					off[k][c] = off[k][c] + (p[c] - off[k][c]) * w;
				}
			}
			if (d.attachArms) attach = Math.max(attach, w);
			if (d.aimArms) aim = Math.max(aim, w);
		}
		Matrix4f root = new Matrix4f().translate(pos).rotateY((float) Math.toRadians(180 - yaw)).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0);
		int rt = Bone.ROOT.ordinal();
		root.translate(off[rt][0] / 16f, off[rt][1] / 16f, off[rt][2] / 16f).rotateZYX(rad(rot[rt][2]), rad(rot[rt][1]), rad(rot[rt][0]));
		float by = rad(rot[Bone.BODY.ordinal()][1]);
		for (int i = 0; i < PARTS.length; i++) {
			int k = PARTS[i].ordinal();
			float px = PIVOT[i][0], py = PIVOT[i][1], pz = PIVOT[i][2];
			float x = rad(rot[k][0]), y = rad(rot[k][1]), z = rad(rot[k][2]);
			if (PARTS[i] == Bone.RIGHT_ARM || PARTS[i] == Bone.LEFT_ARM) {
				float s = PARTS[i] == Bone.RIGHT_ARM ? -1 : 1;
				px += (s * (float) Math.cos(by) * 5f - px) * attach;
				pz += (-s * (float) Math.sin(by) * 5f - pz) * attach;
				y += by * attach;
				x += rad(headPitch) * aim;
				y += rad(headYaw) * aim;
			}
			part[i].set(root).translate((px + off[k][0]) / 16f, (py + off[k][1]) / 16f, (pz + off[k][2]) / 16f).rotateZYX(z, y, x);
		}
	}

	/** Where a fist is. */
	Vector3f hand(boolean right) {
		return part[right ? 2 : 3].transformPosition(new Vector3f(right ? -1 / 16f : 1 / 16f, 10 / 16f, 0));
	}

	/** Which way the player looks. */
	Vector3f look() {
		float y = rad(yaw + headYaw), p = rad(headPitch);
		return new Vector3f(-(float) (Math.sin(y) * Math.cos(p)), -(float) Math.sin(p), (float) (Math.cos(y) * Math.cos(p)));
	}

	Vector3f eye() {
		return new Vector3f(pos).add(0, 1.62f, 0);
	}

	private static float rad(float d) {
		return d * (float) (Math.PI / 180);
	}

	private static float smooth(float t) {
		t = Math.max(0, Math.min(1, t));
		return t * t * (3 - 2 * t);
	}
}
