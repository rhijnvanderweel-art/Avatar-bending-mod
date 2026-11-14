package com.avatarbending.client.render;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.avatarbending.client.render.model.RigAsset;

/**
 * Poses the Koizilla's skeleton (decisions 126, 127). The same sums as {@code solve} in
 * {@code tools/blender/build_koizilla.py}, where the previews are made: keep the two in step.
 *
 * <p>A {@link Pose} says how the trunk bows, twists and leans, where the head looks and how it tilts, how far the jaw is
 * open, how the crest and the three joints of each whisker bend, and for each arm the point its wrist reaches for, the
 * side its elbow points to, the hand's direction, where the back of the hand faces and how far the fingers and the
 * thumb curl. {@link #solve} turns that into one matrix per bone: the spine is a chain of turns; each arm is solved from
 * shoulder to wrist as a two-bone reach (the elbow lies on the circle the two lengths allow, on the pole's side), which
 * is what lets the giant put a fist on any point it is told to. Every resting place is read from the rig file.
 *
 * <p>The giant can also crouch into its own water (decision 127): the column it stands on, carried by the root, is
 * squashed down and the hips come down with it, the two meeting exactly at the hips. A reach that bowing alone cannot
 * make (the ground right before it) is made with a crouch.
 *
 * <p>Model space: y up, z forward, +x the giant's left, 3 units tall.
 */
public final class KoizillaRig {
	/** From the wrist to the middle of the palm. */
	public static final float PALM = 0.16f;
	/** How far the trunk can bow, and how far the giant can sink into its column, to reach something. */
	private static final float MAX_BOW = (float) Math.toRadians(64.0), MAX_CROUCH = 0.42f;
	private static final Vector3f REST_POLE = new Vector3f(0f, 0f, -1f);

	private KoizillaRig() {
	}

	/** One arm of a pose. */
	public static final class Arm {
		public final Vector3f target = new Vector3f(), pole = new Vector3f(), hand = new Vector3f(), back = new Vector3f();
		public float curl, thumb;

		public Arm set(float tx, float ty, float tz, float px, float py, float pz, float hx, float hy, float hz, float bx, float by, float bz,
				float curl) {
			target.set(tx, ty, tz);
			pole.set(px, py, pz);
			hand.set(hx, hy, hz);
			back.set(bx, by, bz);
			this.curl = curl;
			this.thumb = curl * 0.8f;
			return this;
		}

		public Arm set(Arm o) {
			target.set(o.target);
			pole.set(o.pole);
			hand.set(o.hand);
			back.set(o.back);
			curl = o.curl;
			thumb = o.thumb;
			return this;
		}

		void lerp(Arm o, float t) {
			target.lerp(o.target, t);
			pole.lerp(o.pole, t);
			hand.lerp(o.hand, t);
			back.lerp(o.back, t);
			curl += (o.curl - curl) * t;
			thumb += (o.thumb - thumb) * t;
		}

		/** An arm hanging loose on side {@code s} (+1 left, -1 right): a little forward, the elbow out and back. */
		public Arm rest(int s) {
			set(s * 0.98f, 0.80f, 0.27f, s * 0.5f, -0.1f, -1f, s * 0.06f, -1f, 0.24f, s, 0f, 0f, 0.35f);
			thumb = 0.25f;
			return this;
		}
	}

	/** Everything that can be posed. Angles in radians. */
	public static final class Pose {
		public float sink, crouch, bow, twist, side, headYaw, headPitch, headRoll, jaw, crestX, crestZ;
		/** Each whisker's three joints: [side 0 = left, 1 = right][joint][0 = x, 1 = z]. */
		public final float[][][] whisker = new float[2][3][2];
		public final Arm left = new Arm().rest(1), right = new Arm().rest(-1);

		public Arm arm(int s) {
			return s > 0 ? left : right;
		}

		public Pose set(Pose o) {
			sink = o.sink;
			crouch = o.crouch;
			bow = o.bow;
			twist = o.twist;
			side = o.side;
			headYaw = o.headYaw;
			headPitch = o.headPitch;
			headRoll = o.headRoll;
			jaw = o.jaw;
			crestX = o.crestX;
			crestZ = o.crestZ;
			for (int s = 0; s < 2; s++) {
				for (int j = 0; j < 3; j++) {
					whisker[s][j][0] = o.whisker[s][j][0];
					whisker[s][j][1] = o.whisker[s][j][1];
				}
			}
			left.set(o.left);
			right.set(o.right);
			return this;
		}

		/** Moves this pose {@code t} of the way to {@code o}. */
		public Pose lerp(Pose o, float t) {
			if (t <= 0f) return this;
			if (t >= 1f) return set(o);
			sink += (o.sink - sink) * t;
			crouch += (o.crouch - crouch) * t;
			bow += (o.bow - bow) * t;
			twist += (o.twist - twist) * t;
			side += (o.side - side) * t;
			headYaw += (o.headYaw - headYaw) * t;
			headPitch += (o.headPitch - headPitch) * t;
			headRoll += (o.headRoll - headRoll) * t;
			jaw += (o.jaw - jaw) * t;
			crestX += (o.crestX - crestX) * t;
			crestZ += (o.crestZ - crestZ) * t;
			for (int s = 0; s < 2; s++) {
				for (int j = 0; j < 3; j++) {
					whisker[s][j][0] += (o.whisker[s][j][0] - whisker[s][j][0]) * t;
					whisker[s][j][1] += (o.whisker[s][j][1] - whisker[s][j][1]) * t;
				}
			}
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

	private static Matrix4f at(Matrix3f turn, Vector3f place) {
		return new Matrix4f().translation(place).mul(new Matrix4f(turn));
	}

	/**
	 * The trunk's chain (root, hips, belly, chest) for a pose; the rest of {@code ms} is left alone. A crouch squashes the
	 * root's column (its head is the foot of the body) and lowers the hips by as much, so both meet at the hips.
	 */
	private static void trunk(RigAsset rig, Matrix4f[] ms, float sink, float crouch, float bow, float twist, float side) {
		int root = rig.bone("root"), hips = rig.bone("hips");
		float ox = rig.head[hips * 3] - rig.head[root * 3], oy = rig.head[hips * 3 + 1] - rig.head[root * 3 + 1],
				oz = rig.head[hips * 3 + 2] - rig.head[root * 3 + 2];
		float squash = oy > 0.05f ? Math.max(0.3f, 1f - Math.max(0f, crouch) / oy) : 1f;
		Matrix4f foot = new Matrix4f().translation(rig.head[root * 3], rig.head[root * 3 + 1] - sink, rig.head[root * 3 + 2]);
		ms[root] = new Matrix4f(foot).scale(1f, squash, 1f);
		ms[hips] = new Matrix4f(foot).translate(ox, oy * squash, oz).mul(new Matrix4f().rotationX(bow * 0.5f).rotateZ(side * 0.3f));
		child(rig, ms, rig.bone("belly"), new Matrix4f().rotationY(twist * 0.4f).rotateX(bow * 0.3f));
		child(rig, ms, rig.bone("chest"), new Matrix4f().rotationY(twist * 0.6f).rotateX(bow * 0.2f).rotateZ(side));
	}

	/** The matrix of every bone of {@code rig} in {@code pose}. */
	public static Matrix4f[] solve(RigAsset rig, Pose pose) {
		Matrix4f[] ms = new Matrix4f[rig.bones];
		for (int i = 0; i < ms.length; i++) ms[i] = new Matrix4f();
		trunk(rig, ms, pose.sink, pose.crouch, pose.bow, pose.twist, pose.side);
		child(rig, ms, rig.bone("neck"), new Matrix4f().rotationY(pose.headYaw * 0.35f).rotateX(-pose.bow * 0.45f + pose.headPitch * 0.35f));
		child(rig, ms, rig.bone("head"), new Matrix4f().rotationY(pose.headYaw * 0.65f).rotateX(pose.headPitch * 0.65f).rotateZ(pose.headRoll));
		child(rig, ms, rig.bone("jaw"), new Matrix4f().rotationX(pose.jaw));
		child(rig, ms, rig.bone("crest"), new Matrix4f().rotationX(pose.crestX).rotateZ(pose.crestZ));
		for (int s = 0; s < 2; s++) {
			String sd = s == 0 ? "l" : "r";
			String[] names = {"barbel_" + sd, "barbel_" + sd + "2", "barbel_" + sd + "3"};
			for (int j = 0; j < 3; j++) {
				int b = rig.bone(names[j]);
				if (b >= 0) child(rig, ms, b, new Matrix4f().rotationX(pose.whisker[s][j][0]).rotateZ(pose.whisker[s][j][1]));
			}
		}
		int chest = rig.bone("chest");
		Vector3f chest0 = rig.headOf(chest);
		for (int s = 1; s >= -1; s -= 2) {
			String sd = s > 0 ? "l" : "r";
			Arm a = pose.arm(s);
			int upper = rig.bone("upper_" + sd), fore = rig.bone("fore_" + sd), hand = rig.bone("hand_" + sd), fingers = rig.bone("fingers_" + sd),
					thumb = rig.bone("thumb_" + sd);
			Vector3f sh0 = rig.headOf(upper), el0 = rig.headOf(fore), wr0 = rig.headOf(hand), kn0 = rig.headOf(fingers), th0 = rig.headOf(thumb);
			float lUpper = sh0.distance(el0), lFore = el0.distance(wr0);
			Vector3f shoulder = ms[chest].transformPosition(new Vector3f(sh0).sub(chest0));
			Vector3f to = new Vector3f(a.target).sub(shoulder);
			float dist = Math.min(Math.max(to.length(), 0.25f), lUpper + lFore - 0.01f);
			Vector3f d = to.lengthSquared() < 1e-12f ? new Vector3f(0f, -1f, 0f) : new Vector3f(to).normalize();
			Vector3f wrist = new Vector3f(d).mul(dist).add(shoulder);
			float cosa = (lUpper * lUpper + dist * dist - lFore * lFore) / (2 * lUpper * dist);
			float ang = (float) Math.acos(Math.max(-1f, Math.min(1f, cosa)));
			Vector3f perp = new Vector3f(a.pole).sub(new Vector3f(d).mul(a.pole.dot(d)));
			if (perp.lengthSquared() < 1e-12f) perp.set(0f, 1f, 0f);
			perp.normalize();
			Vector3f elbow = new Vector3f(d).mul(lUpper * (float) Math.cos(ang)).add(new Vector3f(perp).mul(lUpper * (float) Math.sin(ang))).add(shoulder);
			Matrix3f ru = basis(new Vector3f(elbow).sub(shoulder), perp).mul(basis(new Vector3f(el0).sub(sh0), REST_POLE).transpose());
			Matrix3f rf = basis(new Vector3f(wrist).sub(elbow), perp).mul(basis(new Vector3f(wr0).sub(el0), REST_POLE).transpose());
			Matrix3f rh = basis(a.hand, a.back).mul(basis(new Vector3f(kn0).sub(wr0), new Vector3f(s, 0f, 0f)).transpose());
			ms[upper] = at(ru, shoulder);
			ms[fore] = at(rf, elbow);
			ms[hand] = at(rh, wrist);
			// fingers and thumb curl towards the palm (which faces the body at rest)
			Vector3f palm = new Vector3f(-s, 0f, 0f);
			Vector3f fAxis = new Vector3f(kn0).sub(wr0).normalize().cross(palm);
			ms[fingers] = new Matrix4f(ms[hand]).translate(new Vector3f(kn0).sub(wr0)).rotate(a.curl, fAxis.normalize());
			int tm = rig.marker("thumb_dir_" + sd);
			Vector3f tDir = tm >= 0 ? rig.markerRest(tm).sub(th0).normalize() : new Vector3f(-s * 0.4f, -0.6f, 0.6f).normalize();
			Vector3f tAxis = new Vector3f(tDir).cross(palm);
			if (tAxis.lengthSquared() < 1e-9f) tAxis.set(0f, 0f, 1f);
			ms[thumb] = new Matrix4f(ms[hand]).translate(new Vector3f(th0).sub(wr0)).rotate(a.thumb, tAxis.normalize());
		}
		return ms;
	}

	/** Where the shoulder on side {@code s} is with the trunk bowed, twisted and crouched this far. */
	public static Vector3f shoulder(RigAsset rig, float bow, float twist, float crouch, int s) {
		Matrix4f[] ms = new Matrix4f[rig.bones];
		trunk(rig, ms, 0f, crouch, bow, twist, 0f);
		int chest = rig.bone("chest");
		return ms[chest].transformPosition(rig.headOf(rig.bone(s > 0 ? "upper_l" : "upper_r")).sub(rig.headOf(chest)));
	}

	/** How far an arm reaches from its shoulder to the middle of its palm. */
	public static float reachLength(RigAsset rig) {
		Vector3f sh = rig.headOf(rig.bone("upper_l")), el = rig.headOf(rig.bone("fore_l")), wr = rig.headOf(rig.bone("hand_l"));
		return sh.distance(el) + el.distance(wr) + PALM;
	}

	/**
	 * Poses the arm on side {@code s} so that its palm lies on {@code target}, striking along {@code strike} (null: along
	 * the arm): the trunk bows and turns as far as the reach needs, {@code extraTwist} more, and if bowing is not enough
	 * the giant crouches into its column as little as it can. Only the trunk and that arm of {@code pose} are changed.
	 */
	public static void reach(RigAsset rig, Pose pose, Vector3f target, int s, Vector3f strike, float curl, float extraTwist) {
		float twist = Math.max(-0.7f, Math.min(0.7f, (float) Math.atan2(target.x, Math.max(0.2f, target.z)) * 0.7f)) + extraTwist;
		float bow = 0f, crouch = 0f;
		Vector3f shoulder = shoulder(rig, 0f, twist, 0f, s);
		float max = reachLength(rig) - 0.06f;
		search:
		for (int c = 0; c <= 14; c++) {
			crouch = MAX_CROUCH * c / 14f;
			for (int i = 0; i <= 32; i++) {
				bow = MAX_BOW * i / 32f;
				shoulder = shoulder(rig, bow, twist, crouch, s);
				if (shoulder.distance(target) <= max) break search;
			}
		}
		pose.bow = bow;
		pose.crouch = crouch;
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
		a.thumb = curl * 0.8f;
	}
}
