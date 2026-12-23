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
import com.avatarbending.anim.AnimationDef.Channel;
import com.avatarbending.client.look.OwnArm;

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
	/** Seen through its own eyes: its arms are drawn as in the game's own view, and its hands are where they are seen. */
	boolean own;
	/** The right and left arm in the view's space, once posed, and those as they are drawn. */
	final Matrix4f[] arm = {new Matrix4f(), new Matrix4f()}, flesh = {new Matrix4f(), new Matrix4f()};
	/** What it has in its fists. */
	OwnArm.Hold hold = OwnArm.Hold.BARE;
	private final List<Playing> anims = new ArrayList<>();
	final Matrix4f[] part = new Matrix4f[PARTS.length];
	/** What the animations say of the right and the left blade: swing, plane, roll, stretch, flare. */
	final float[][] blade = new float[2][5];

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

	/** How long an animation is. */
	float length(String id) {
		try {
			String raw = Files.readString(Path.of(System.getProperty("anims"), id + ".json"));
			return AnimationDef.parse(id, raw, JsonParser.parseString(raw).getAsJsonObject()).length;
		} catch (java.io.IOException e) {
			throw new java.io.UncheckedIOException(e);
		}
	}

	void pose(float t) {
		float[][] rot = new float[Bone.values().length][3], off = new float[Bone.values().length][3];
		rot[Bone.HEAD.ordinal()][0] = headPitch;
		rot[Bone.HEAD.ordinal()][1] = headYaw;
		float attach = 0, aim = 0, hips = 0;
		float[] r = new float[3], p = new float[3], shown = new float[2];
		boolean[] posed = new boolean[Bone.values().length];
		for (Playing a : anims) {
			float at = t - a.start;
			AnimationDef d = a.def;
			if (at < 0) continue;
			// one that another took the place of stays as strong as it stood then, until the other has blended in (PoseLayer.under)
			Playing next = next(a, t);
			float over = next == null ? 0 : weight(next, t);
			float whole = weight(a, next == null ? t : next.start);
			if (whole <= 0 || over >= 1) continue;
			for (Bone b : d.bones.keySet()) {
				if (!d.sample(d.bones, b, at, r, p)) continue;
				int k = b.ordinal();
				float w = next != null && !next.def.bones.containsKey(b) ? whole * (1 - over) : whole;
				if (b == Bone.RIGHT_ARM || b == Bone.LEFT_ARM) shown[b == Bone.RIGHT_ARM ? 0 : 1] = Math.max(shown[b == Bone.RIGHT_ARM ? 0 : 1], w);
				if (b == Bone.RIGHT_ARM) aim += (d.aim(at) - aim) * w;
				if (b == Bone.BODY) r[1] = Math.max(-75, Math.min(75, r[1]));
				if (b == Bone.BODY) hips += ((d.overHips ? 1f : 0f) - hips) * (hips > 0 ? w : 1f);
				boolean add = d.additive.contains(b), limb = b == Bone.RIGHT_ARM || b == Bone.LEFT_ARM || b == Bone.RIGHT_LEG || b == Bone.LEFT_LEG;
				if (limb && posed[k]) {
					float[] n = {rad(rot[k][0]), rad(rot[k][1]), rad(rot[k][2])};
					com.avatarbending.client.anim.Limb.blend(n, rad(r[0]), rad(r[1]), rad(r[2]), w);
					for (int c = 0; c < 3; c++) r[c] = (float) Math.toDegrees(n[c]);
				}
				for (int c = 0; c < 3; c++) {
					rot[k][c] = add ? rot[k][c] + r[c] * w : limb && posed[k] ? r[c] : rot[k][c] + (r[c] - rot[k][c]) * w;
					off[k][c] = off[k][c] + (p[c] - off[k][c]) * w;
				}
				posed[k] = true;
			}
			if (d.attachArms) attach += (1 - attach) * whole;
		}
		for (int i = 0; i < 2; i++) {
			int k = (i == 0 ? Bone.RIGHT_BLADE : Bone.LEFT_BLADE).ordinal();
			System.arraycopy(rot[k], 0, blade[i], 0, 3);
			System.arraycopy(off[k], 0, blade[i], 3, 2);
		}
		Matrix4f root = new Matrix4f().translate(pos).rotateY((float) Math.toRadians(180 - yaw)).scale(-0.9375f, -0.9375f, 0.9375f).translate(0, -1.501f, 0);
		int rt = Bone.ROOT.ordinal();
		// a torso that aims bows a little as the look does (PoseLayer.NOD)
		rot[Bone.BODY.ordinal()][0] += headPitch * aim * 0.3f * hips;
		root.translate(off[rt][0] / 16f, off[rt][1] / 16f, off[rt][2] / 16f).rotateZYX(rad(rot[rt][2]), rad(rot[rt][1]), rad(rot[rt][0]));
		float by = rad(rot[Bone.BODY.ordinal()][1]);
		// a torso that bends at the hips takes the head and the arms along (PoseLayer.bendAtHips)
		Vector3f bend = new Vector3f(0, 12, 0).sub(new Matrix4f().rotateZYX(rad(rot[Bone.BODY.ordinal()][2]), by, rad(rot[Bone.BODY.ordinal()][0])).transformPosition(new Vector3f(0, 12, 0))).mul(hips / 16f);
		for (int i = 0; i < PARTS.length; i++) {
			int k = PARTS[i].ordinal();
			float px = PIVOT[i][0], py = PIVOT[i][1], pz = PIVOT[i][2];
			float x = rad(rot[k][0]), y = rad(rot[k][1]), z = rad(rot[k][2]);
			if (PARTS[i] == Bone.RIGHT_ARM || PARTS[i] == Bone.LEFT_ARM) {
				float s = PARTS[i] == Bone.RIGHT_ARM ? -1 : 1;
				float ox = px + (s * (float) Math.cos(by) * 5f - px) * attach, oz = pz + (-s * (float) Math.sin(by) * 5f - pz) * attach;
				y += by * attach;
				boolean right = PARTS[i] == Bone.RIGHT_ARM;
				OwnArm.at(right, right, 0f, ox + off[k][0], py + off[k][1], oz + off[k][2] + off[rt][2], x, y, z, hold, shown[right ? 0 : 1], arm[right ? 0 : 1]);
				OwnArm.flesh(arm[right ? 0 : 1], right, OwnArm.girth(shown[right ? 0 : 1]), OwnArm.stretch(arm[right ? 0 : 1]), flesh[right ? 0 : 1]);
				if (aim > 0) {
					Vector3f e = new org.joml.Matrix3f().rotationY(rad(headYaw) * aim).rotateX(rad(headPitch) * aim).rotateZ(z).rotateY(y).rotateX(x).getEulerAnglesZYX(new Vector3f());
					x = e.x;
					y = e.y;
					z = e.z;
				}
				// the shoulder hangs where the torso's turn takes it (PoseLayer.shoulder)
				Vector3f on = new Matrix4f().rotateZYX(rad(rot[Bone.BODY.ordinal()][2]), by, rad(rot[Bone.BODY.ordinal()][0])).transformPosition(new Vector3f(s * 5f, 2f, 0f));
				px += (on.x - px) * attach;
				py += (on.y - py) * attach;
				pz += (on.z - pz) * attach;
			}
			part[i].set(root);
			if (PARTS[i] != Bone.RIGHT_LEG && PARTS[i] != Bone.LEFT_LEG) part[i].translate(bend);
			part[i].translate((px + off[k][0]) / 16f, (py + off[k][1]) / 16f, (pz + off[k][2]) / 16f).rotateZYX(z, y, x);
		}
	}

	/** How strongly an animation poses the body at a moment, on its own. */
	private static float weight(Playing a, float t) {
		AnimationDef d = a.def;
		float at = t - a.start;
		if (at < 0) return 0;
		float w = d.blendIn <= 0 ? 1 : smooth(at / d.blendIn);
		if (!d.loop && !d.hold && at > d.length) w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - smooth((at - d.length) / d.blendOut));
		if (t > a.stop) w = Math.min(w, d.blendOut <= 0 ? 0 : 1 - smooth((t - a.stop) / d.blendOut));
		return w;
	}

	/** The animation that has taken the place of another by now, or null. */
	private Playing next(Playing a, float t) {
		Playing found = null;
		for (Playing b : anims) {
			if (b == a || b.start < a.start || b.start == a.start && anims.indexOf(b) < anims.indexOf(a) || b.start > t) continue;
			boolean same = b.def.channel == a.def.channel || b.def.channel == Channel.FULL && a.def.channel != Channel.OVERLAY || a.def.channel == Channel.FULL && b.def.channel != Channel.OVERLAY;
			if (same && (found == null || b.start < found.start)) found = b;
		}
		return found;
	}

	/** Where a fist is. */
	Vector3f hand(boolean right) {
		if (own) return OwnArm.world(OwnArm.fist(arm[right ? 0 : 1], right, new Vector3f()), 1f, yaw + headYaw, headPitch, new Vector3f()).add(eye());
		return part[right ? 2 : 3].transformPosition(new Vector3f(right ? -1 / 16f : 1 / 16f, 10 / 16f, 0));
	}

	/** Where a shoulder is. */
	Vector3f shoulder(boolean right) {
		return part[right ? 2 : 3].transformPosition(new Vector3f());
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
