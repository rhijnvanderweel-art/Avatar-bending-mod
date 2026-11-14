package com.avatarbending.client.render;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.render.model.RigAsset;

/**
 * Poses the Koizilla's skeleton (decision 126). The same sums as {@code solve} in
 * {@code tools/blender/build_koizilla.py}, where the previews are made: keep the two in step.
 *
 * <p>A {@link Pose} says how the trunk bows, twists and leans, where the head looks, how far the jaw is open, and for
 * each arm the point its wrist reaches for, the side its elbow points to, the hand's direction, where the back of the
 * hand faces and how far the fingers curl. {@link #solve} turns that into one matrix per bone: the spine is a chain of
 * turns; each arm is solved from shoulder to wrist as a two-bone reach (the elbow lies on the circle the two lengths
 * allow, on the pole's side), which is what lets the giant put a fist on any point it is told to.
 *
 * <p>Model space: y up, z forward, +x the giant's left, 3 units tall.
 */
public final class KoizillaRig {
	// rest places of the left arm's joints (the right arm mirrors x); as in the build script
	static final float[] SHOULDER = {0.58f, 2.12f, 0f}, ELBOW = {0.74f, 1.34f, 0f}, WRIST = {0.82f, 0.55f, 0.06f}, KNUCKLE = {0.84f, 0.33f, 0.08f};
	static final float[] CHEST = {0f, 1.78f, 0f};
	static final float L_UPPER = dist(SHOULDER, ELBOW), L_FORE = dist(ELBOW, WRIST);
	/** From the wrist to the middle of the palm. */
	public static final float PALM = 0.2f;
	private static final Vector3f REST_POLE = new Vector3f(0f, 0f, -1f);

	private KoizillaRig() {
	}

	private static float dist(float[] a, float[] b) {
		float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
		return (float) Math.sqrt(x * x + y * y + z * z);
	}

	/** One arm of a pose. */
	public static final class Arm {
		public final Vector3f target = new Vector3f(), pole = new Vector3f(), hand = new Vector3f(), back = new Vector3f();
		public float curl;

		public Arm set(float tx, float ty, float tz, float px, float py, float pz, float hx, float hy, float hz, float bx, float by, float bz,
				float curl) {
			target.set(tx, ty, tz);
			pole.set(px, py, pz);
			hand.set(hx, hy, hz);
			back.set(bx, by, bz);
			this.curl = curl;
			return this;
		}

		public Arm set(Arm o) {
			target.set(o.target);
			pole.set(o.pole);
			hand.set(o.hand);
			back.set(o.back);
			curl = o.curl;
			return this;
		}

		void lerp(Arm o, float t) {
			target.lerp(o.target, t);
			pole.lerp(o.pole, t);
			hand.lerp(o.hand, t);
			back.lerp(o.back, t);
			curl += (o.curl - curl) * t;
		}

		/** An arm hanging loose on side {@code s} (+1 left, -1 right): a little forward, the elbow out and back. */
		public Arm rest(int s) {
			return set(s * 0.86f, 0.72f, 0.2f, s * 0.5f, -0.1f, -1f, s * 0.05f, -1f, 0.25f, s, 0f, 0f, 0.35f);
		}
	}

	/** Everything that can be posed. Angles in radians. */
	public static final class Pose {
		public float sink, bow, twist, side, headYaw, headPitch, jaw, sway;
		public final Arm left = new Arm().rest(1), right = new Arm().rest(-1);

		public Arm arm(int s) {
			return s > 0 ? left : right;
		}

		public Pose set(Pose o) {
			sink = o.sink;
			bow = o.bow;
			twist = o.twist;
			side = o.side;
			headYaw = o.headYaw;
			headPitch = o.headPitch;
			jaw = o.jaw;
			sway = o.sway;
			left.set(o.left);
			right.set(o.right);
			return this;
		}

		/** Moves this pose {@code t} of the way to {@code o}. */
		public Pose lerp(Pose o, float t) {
			if (t <= 0f) return this;
			if (t >= 1f) return set(o);
			sink += (o.sink - sink) * t;
			bow += (o.bow - bow) * t;
			twist += (o.twist - twist) * t;
			side += (o.side - side) * t;
			headYaw += (o.headYaw - headYaw) * t;
			headPitch += (o.headPitch - headPitch) * t;
			jaw += (o.jaw - jaw) * t;
			sway += (o.sway - sway) * t;
			left.lerp(o.left, t);
			right.lerp(o.right, t);
			return this;
		}
	}

	private static Matrix4f child(RigAsset rig, Matrix4f[] ms, int bone, Matrix4f turn) {
		int parent = rig.parent[bone];
		Matrix4f m = new Matrix4f(ms[parent]).translate(rig.head[bone * 3] - rig.head[parent * 3], rig.head[bone * 3 + 1] - rig.head[parent * 3 + 1],
				rig.head[bone * 3 + 2] - rig.head[parent * 3 + 2]);
		if (turn != null) m.mul(turn);
		ms[bone] = m;
		return m;
	}

	/** Three axes for a limb: its direction, the pole's side of it, and across (columns of the result). */
	private static Matrix3f basis(Vector3f direction, Vector3f pole) {
		Vector3f x = new Vector3f(direction);
		if (x.lengthSquared() < 1e-12f) x.set(0f, 1f, 0f);
		x.normalize();
		Vector3f y = new Vector3f(pole).sub(new Vector3f(x).mul(pole.dot(x)));
		if (y.lengthSquared() < 1e-12f) y.set(0f, 1f, 0f);
		y.normalize();
		Vector3f z = new Vector3f(x).cross(y);
		return new Matrix3f(x, y, z);
	}

	private static Vector3f vec(float[] a, int s) {
		return new Vector3f(a[0] * s, a[1], a[2]);
	}

	private static Matrix4f at(Matrix3f turn, Vector3f place) {
		return new Matrix4f().translation(place).mul(new Matrix4f(turn));
	}

	/** The matrix of every bone of {@code rig} in {@code pose}. */
	public static Matrix4f[] solve(RigAsset rig, Pose pose) {
		Matrix4f[] ms = new Matrix4f[rig.bones];
		int root = rig.bone("root"), hips = rig.bone("hips"), belly = rig.bone("belly"), chest = rig.bone("chest"), neck = rig.bone("neck"),
				head = rig.bone("head"), jaw = rig.bone("jaw"), crest = rig.bone("crest");
		ms[root] = new Matrix4f().translation(0f, -pose.sink, 0f);
		child(rig, ms, hips, new Matrix4f().rotationX(pose.bow * 0.5f));
		child(rig, ms, belly, new Matrix4f().rotationY(pose.twist * 0.4f).rotateX(pose.bow * 0.3f));
		child(rig, ms, chest, new Matrix4f().rotationY(pose.twist * 0.6f).rotateX(pose.bow * 0.2f).rotateZ(pose.side));
		child(rig, ms, neck, new Matrix4f().rotationX(-pose.bow * 0.55f + pose.headPitch * 0.4f));
		child(rig, ms, head, new Matrix4f().rotationY(pose.headYaw).rotateX(pose.headPitch * 0.6f));
		child(rig, ms, jaw, new Matrix4f().rotationX(pose.jaw));
		child(rig, ms, crest, new Matrix4f().rotationZ(0.12f * pose.sway));
		for (int s = 1; s >= -1; s -= 2) {
			String sd = s > 0 ? "l" : "r";
			child(rig, ms, rig.bone("barbel_" + sd), new Matrix4f().rotationZ(s * 0.15f * pose.sway).rotateX(0.1f * pose.sway));
			child(rig, ms, rig.bone("barbel_" + sd + "2"), new Matrix4f().rotationZ(s * 0.25f * pose.sway).rotateX(-0.2f * pose.sway));
		}
		for (int s = 1; s >= -1; s -= 2) {
			String sd = s > 0 ? "l" : "r";
			Arm a = pose.arm(s);
			Vector3f sh0 = vec(SHOULDER, s), el0 = vec(ELBOW, s), wr0 = vec(WRIST, s), kn0 = vec(KNUCKLE, s);
			Vector3f shoulder = ms[chest].transformPosition(new Vector3f(sh0).sub(CHEST[0], CHEST[1], CHEST[2]));
			Vector3f to = new Vector3f(a.target).sub(shoulder);
			float dist = Math.min(Math.max(to.length(), 0.25f), L_UPPER + L_FORE - 0.01f);
			Vector3f d = to.lengthSquared() < 1e-12f ? new Vector3f(0f, -1f, 0f) : new Vector3f(to).normalize();
			Vector3f wrist = new Vector3f(d).mul(dist).add(shoulder);
			float cosa = (L_UPPER * L_UPPER + dist * dist - L_FORE * L_FORE) / (2 * L_UPPER * dist);
			float ang = (float) Math.acos(Math.max(-1f, Math.min(1f, cosa)));
			Vector3f perp = new Vector3f(a.pole).sub(new Vector3f(d).mul(a.pole.dot(d)));
			if (perp.lengthSquared() < 1e-12f) perp.set(0f, 1f, 0f);
			perp.normalize();
			Vector3f elbow = new Vector3f(d).mul(L_UPPER * (float) Math.cos(ang)).add(new Vector3f(perp).mul(L_UPPER * (float) Math.sin(ang))).add(shoulder);
			Matrix3f ru = basis(new Vector3f(elbow).sub(shoulder), perp).mul(basis(new Vector3f(el0).sub(sh0), REST_POLE).transpose());
			Matrix3f rf = basis(new Vector3f(wrist).sub(elbow), perp).mul(basis(new Vector3f(wr0).sub(el0), REST_POLE).transpose());
			Matrix3f rh = basis(a.hand, a.back).mul(basis(new Vector3f(kn0).sub(wr0), new Vector3f(s, 0f, 0f)).transpose());
			int upper = rig.bone("upper_" + sd), fore = rig.bone("fore_" + sd), hand = rig.bone("hand_" + sd), fingers = rig.bone("fingers_" + sd);
			ms[upper] = at(ru, shoulder);
			ms[fore] = at(rf, elbow);
			ms[hand] = at(rh, wrist);
			ms[fingers] = new Matrix4f(ms[hand]).translate(new Vector3f(kn0).sub(wr0)).rotateZ(-s * a.curl);
		}
		return ms;
	}

	/** Where the shoulder on side {@code s} is with the trunk bowed and twisted this far. */
	private static Vector3f shoulder(float bow, float twist, int s) {
		// hips, belly, chest: the same chain as solve, with nothing else posed
		Matrix4f m = new Matrix4f().translation(0f, 1.05f, 0f).rotateX(bow * 0.5f).translate(0f, 0.35f, 0f).rotateY(twist * 0.4f).rotateX(bow * 0.3f)
				.translate(0f, 0.38f, 0f).rotateY(twist * 0.6f).rotateX(bow * 0.2f);
		return m.transformPosition(new Vector3f(SHOULDER[0] * s - CHEST[0], SHOULDER[1] - CHEST[1], SHOULDER[2] - CHEST[2]));
	}

	/**
	 * Poses the arm on side {@code s} so that its palm lies on {@code target}, striking along {@code strike} (null: along
	 * the arm): the trunk bows and turns as far as the reach needs, {@code extraTwist} more. Only the trunk and that arm
	 * of {@code pose} are changed.
	 */
	public static void reach(Pose pose, Vector3f target, int s, Vector3f strike, float curl, float extraTwist) {
		float twist = Math.max(-0.7f, Math.min(0.7f, (float) Math.atan2(target.x, Math.max(0.2f, target.z)) * 0.7f)) + extraTwist;
		float bow = 0f;
		Vector3f shoulder = shoulder(0f, twist, s);
		float max = L_UPPER + L_FORE + PALM - 0.06f;
		for (int i = 0; i <= 32; i++) {
			bow = (float) Math.toRadians(64.0) * i / 32f;
			shoulder = shoulder(bow, twist, s);
			if (shoulder.distance(target) <= max) break;
		}
		pose.bow = bow;
		pose.twist = twist;
		Vector3f hand = strike == null ? new Vector3f(target).sub(shoulder) : new Vector3f(strike);
		if (hand.lengthSquared() < 1e-12f) hand.set(0f, 0f, 1f);
		hand.normalize();
		Arm a = pose.arm(s);
		a.target.set(target).sub(new Vector3f(hand).mul(PALM));
		a.pole.set(s, 0.3f, -0.6f);
		a.hand.set(hand);
		a.back.set(0f, 1f, -0.2f);
		a.curl = curl;
	}
}
