package com.avatarbending.client.render;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.client.render.KoizillaRig.Arm;
import com.avatarbending.client.render.KoizillaRig.Pose;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;

/**
 * The Koizilla's animations (decision 126): what its skeleton does at every moment. There are no keyframe files; each
 * motion is written here as a few poses and the timing between them, because every one of them is aimed: the punch
 * lands on the point the player looked at, the smash on that spot of ground, the grab closes on the thing itself.
 *
 * <p>The body always has a base pose: standing (it breathes, its crest and barbels sway, it leans into its walk and
 * lies forward when it swims fast) or holding something in its right hand. An action ({@link KoizillaEntity#action()})
 * plays over that from the tick the server started it: it eases out of the base pose, through its own poses, and back.
 * The moments that matter are the server's numbers ({@code punchHitTick}, {@code smashHitTick}, {@code grabTakeTick},
 * {@code throwReleaseTick}, {@code castTicks}), so the fist arrives on the tick the damage and the broken ground do.
 *
 * <ul>
 * <li><b>Punch</b>: the fist is cocked at the shoulder as the trunk winds back, then driven out along a straight line
 * with the whole trunk turning into it (slow start, fast end), held for a breath on the point, and drawn back.</li>
 * <li><b>Smash</b>: both fists go up over the head as it leans back, then come down together, the trunk folding over
 * them.</li>
 * <li><b>Grab</b>: the open right hand reaches down to the spot, closes, and lifts what it took in front of the chest.</li>
 * <li><b>Throw</b>: the hand swings up and back behind the shoulder, then whips forward at the target and follows through.</li>
 * <li><b>Raise / push</b> (Ocean's Wrath): both arms rise wide, then both palms are thrown forward.</li>
 * <li><b>Domain</b>: the arms rise slowly to the sky and stay there while the walls come up.</li>
 * <li><b>Spikes</b>: the right hand sweeps low towards the spot, palm down, then jerks up as the ice bursts out.</li>
 * </ul>
 * The head follows its rider's eyes throughout.
 */
public final class KoizillaPoser {
	private static final float DEG = (float) (Math.PI / 180.0);

	private KoizillaPoser() {
	}

	private static float smooth(float x) {
		x = Mth.clamp(x, 0f, 1f);
		return x * x * (3f - 2f * x);
	}

	private static float snap(float x, float power) {
		return (float) Math.pow(Mth.clamp(x, 0f, 1f), power);
	}

	/** The pose of {@code k} right now. */
	public static Pose pose(KoizillaEntity k, float pt) {
		float time = k.tickCount + pt;
		Pose base = base(k, time, pt);
		Pose out = new Pose().set(base);
		int action = k.action();
		if (action != KoizillaEntity.IDLE) act(k, action, k.actionAge(pt), base, out);
		// the head follows the rider's eyes
		LivingEntity rider = k.rider();
		if (rider != null) {
			float yaw = Mth.wrapDegrees(Mth.rotLerp(pt, rider.yRotO, rider.getYRot()) - Mth.rotLerp(pt, k.yRotO, k.getYRot()));
			out.headYaw += -Mth.clamp(yaw, -60f, 60f) * DEG;
			out.headPitch += Mth.clamp(Mth.lerp(pt, rider.xRotO, rider.getXRot()), -50f, 60f) * DEG * 0.55f;
		}
		return out;
	}

	/** Standing or holding, alive: breathing, swaying, leaning into its walk. */
	private static Pose base(KoizillaEntity k, float time, float pt) {
		Pose p = new Pose();
		float breath = Mth.sin(time * 0.045f);
		p.bow = 0.03f + 0.015f * breath;
		p.side = 0.012f * Mth.sin(time * 0.031f);
		p.sway = Mth.sin(time * 0.06f) + 0.4f * Mth.sin(time * 0.17f);
		p.jaw = 0.08f + 0.06f * Math.max(0f, Mth.sin(time * 0.02f));
		for (int s = 1; s >= -1; s -= 2) {
			Arm a = p.arm(s);
			a.target.add(0f, 0.04f * breath, 0.03f * Mth.sin(time * 0.05f + s));
		}
		// moving: it leans into its walk, and lies forward on the water when it swims fast
		double vx = k.getX() - k.xo, vz = k.getZ() - k.zo;
		float speed = (float) Math.sqrt(vx * vx + vz * vz);
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		if (k.swimming()) {
			float f = Mth.clamp(speed / Math.max(0.1f, c.f("swimSpeed")), 0f, 1f);
			p.bow += 0.32f * f;
			p.headPitch -= 0.3f * f;
			for (int s = 1; s >= -1; s -= 2) {
				// the arms trail back along the body, sculling
				Arm a = p.arm(s);
				float stroke = Mth.sin(time * 0.22f + (s > 0 ? 0f : 1.6f));
				a.target.lerp(new Vector3f(s * (0.95f + 0.1f * stroke), 1.25f, -0.35f + 0.25f * stroke), f);
				a.hand.lerp(new Vector3f(s * 0.2f, -0.5f, -1f), f);
			}
		} else {
			float f = Mth.clamp(speed / Math.max(0.1f, c.f("walkSpeed")), 0f, 1f);
			p.bow += 0.07f * f;
			p.side += 0.035f * f * Mth.sin(time * 0.16f);
			p.twist += 0.06f * f * Mth.sin(time * 0.16f);
		}
		if (k.hold() != KoizillaEntity.HOLD_NONE) hold(p, k.hold() == KoizillaEntity.HOLD_LUMP);
		return p;
	}

	/** The right hand flat in front of the chest, palm up, carrying. */
	private static void hold(Pose p, boolean lump) {
		p.bow += 0.07f;
		p.right.set(KoizillaEntity.HOLD_X, KoizillaEntity.HOLD_Y, KoizillaEntity.HOLD_Z, -1f, -0.5f, -0.4f, KoizillaEntity.HOLD_HAND_X,
				KoizillaEntity.HOLD_HAND_Y, KoizillaEntity.HOLD_HAND_Z, 0f, -1f, 0.3f, lump ? 0.7f : 1.15f);
	}

	/** Both arms up and wide, the head back, the mouth open: calling the sea, raising the domain. */
	private static void raised(Pose p) {
		p.bow = -0.12f;
		p.jaw = 0.7f;
		p.headPitch = -0.35f;
		p.left.set(1.25f, 3.0f, 0.15f, 1f, -0.6f, -0.5f, 0.3f, 1f, 0.1f, 0f, 0f, -1f, 0.1f);
		p.right.set(-1.25f, 3.0f, 0.15f, -1f, -0.6f, -0.5f, -0.3f, 1f, 0.1f, 0f, 0f, -1f, 0.1f);
	}

	/** A fist held up before the chest, guarding, on side {@code s}. */
	private static void guard(Pose p, int s) {
		p.arm(s).set(s * 0.6f, 1.6f, 0.4f, s, -0.3f, -0.8f, 0f, 0.6f, 1f, s, 0.3f, 0f, 1.5f);
	}

	/** The action's target in the model's own space. */
	private static Vector3f target(KoizillaEntity k) {
		Vector3fc rel = k.target();
		float s = Math.max(0.01f, k.scale(1f));
		double yaw = Math.toRadians(k.getYRot());
		float fx = (float) -Math.sin(yaw), fz = (float) Math.cos(yaw), lx = (float) Math.cos(yaw), lz = (float) Math.sin(yaw);
		return new Vector3f((rel.x() * lx + rel.z() * lz) / s, (rel.y() + (float) k.seat(1f)) / s, (rel.x() * fx + rel.z() * fz) / s);
	}

	private static Vector3f shoulder(int s) {
		return new Vector3f(KoizillaEntity.SHOULDER_X * s, KoizillaEntity.SHOULDER_Y, 0f);
	}

	private static void act(KoizillaEntity k, int action, float age, Pose base, Pose out) {
		ConfigTree.Section fists = BendingConfig.get().section("abilities.koizilla.fists");
		switch (action) {
			case KoizillaEntity.PUNCH -> punch(k, age, fists.i("punchHitTick"), fists.i("punchTicks"), base, out);
			case KoizillaEntity.SMASH -> smash(k, age, fists.i("smashHitTick"), fists.i("smashTicks"), base, out);
			case KoizillaEntity.GRAB -> grab(k, age, fists.i("grabTakeTick"), fists.i("grabTicks"), base, out);
			case KoizillaEntity.THROW -> throwIt(k, age, fists.i("throwReleaseTick"), fists.i("throwTicks"), base, out);
			case KoizillaEntity.RAISE -> {
				Pose up = new Pose().set(base);
				raised(up);
				out.lerp(up, smooth(age / Math.max(1f, BendingConfig.get().f("abilities.koizilla.oceans_wrath.callTicks"))));
			}
			case KoizillaEntity.PUSH -> push(age, base, out);
			case KoizillaEntity.DOMAIN -> {
				ConfigTree.Section d = BendingConfig.get().section("abilities.koizilla.domain");
				float cast = Math.max(1f, d.f("castTicks")), held = d.f("holdTicks");
				Pose up = new Pose().set(base);
				raised(up);
				// the arms tremble with the effort while the walls rise
				float strain = age > cast ? Mth.sin(age * 1.3f) * 0.012f : 0f;
				up.left.target.add(strain, strain, 0f);
				up.right.target.add(-strain, strain, 0f);
				float w = age < cast ? smooth(age / cast) : age < cast + held ? 1f : 1f - smooth((age - cast - held) / 20f);
				out.lerp(up, w);
			}
			case KoizillaEntity.SPIKES -> spikes(k, age, BendingConfig.get().i("abilities.koizilla.ice_spikes.castTicks"), base, out);
			default -> {
			}
		}
	}

	private static void punch(KoizillaEntity k, float age, float hit, float total, Pose base, Pose out) {
		if (age >= total) return;
		int s = k.arm() == KoizillaEntity.LEFT ? 1 : -1;
		Vector3f t = target(k);
		float wind = hit * 0.5f;
		// cocked: the fist by the shoulder, that shoulder drawn back, the other fist up on guard
		Pose cocked = new Pose().set(base);
		cocked.twist = s * 0.42f;
		cocked.bow = -0.05f;
		cocked.jaw = 0.2f;
		cocked.arm(s).set(s * 0.62f, 1.95f, -0.25f, s, -0.2f, -0.6f, 0f, 0.2f, 1f, 0f, 1f, 0f, 1.5f);
		guard(cocked, -s);
		// struck: the palm on the point, the trunk turned into the blow
		Pose struck = new Pose().set(cocked);
		Vector3f line = new Vector3f(t).sub(shoulder(s));
		KoizillaRig.reach(struck, t, s, line, 1.5f, -s * 0.28f);
		struck.jaw = 0.6f;
		if (age < wind) out.lerp(cocked, smooth(age / wind));
		else if (age < hit) out.set(cocked).lerp(struck, snap((age - wind) / (hit - wind), 2.2f));
		else if (age < hit + 2f) out.set(struck);
		else out.set(struck).lerp(base, smooth((age - hit - 2f) / Math.max(1f, total - hit - 2f)));
	}

	private static void smash(KoizillaEntity k, float age, float hit, float total, Pose base, Pose out) {
		if (age >= total) return;
		Vector3f t = target(k);
		float lift = hit * 0.55f;
		Pose up = new Pose().set(base);
		up.bow = -0.22f;
		up.jaw = 0.6f;
		up.headPitch = -0.2f;
		up.left.set(0.5f, 3.0f, 0.3f, 1f, -0.4f, -0.6f, 0f, 1f, 0.2f, 0f, 0f, -1f, 1.5f);
		up.right.set(-0.5f, 3.0f, 0.3f, -1f, -0.4f, -0.6f, 0f, 1f, 0.2f, 0f, 0f, -1f, 1.5f);
		Pose down = new Pose().set(base);
		Vector3f strike = new Vector3f(0f, -1f, 0.25f);
		KoizillaRig.reach(down, new Vector3f(t).add(-0.22f, 0f, 0f), -1, strike, 1.5f, 0f);
		float bowRight = down.bow;
		KoizillaRig.reach(down, new Vector3f(t).add(0.22f, 0f, 0f), 1, strike, 1.5f, 0f);
		down.bow = Math.max(down.bow, bowRight);
		down.twist = Mth.clamp((float) Math.atan2(t.x, Math.max(0.2f, t.z)) * 0.7f, -0.7f, 0.7f);
		down.jaw = 0.75f;
		if (age < lift) out.lerp(up, smooth(age / lift));
		else if (age < hit) out.set(up).lerp(down, snap((age - lift) / (hit - lift), 2.4f));
		else if (age < hit + 3f) out.set(down);
		else out.set(down).lerp(base, smooth((age - hit - 3f) / Math.max(1f, total - hit - 3f)));
	}

	private static void grab(KoizillaEntity k, float age, float take, float total, Pose base, Pose out) {
		if (age >= total) return;
		Vector3f t = target(k);
		// base already holds the catch once the hand has closed on it; the reach starts from the empty stance
		Pose open = new Pose().set(out);
		KoizillaRig.reach(open, t, -1, null, 0.05f, 0f);
		open.jaw = 0.3f;
		Pose closed = new Pose().set(open);
		closed.right.curl = 1.4f;
		if (age < take) out.lerp(open, smooth(age / take));
		else if (age < take + 3f) out.set(open).lerp(closed, (age - take) / 3f);
		else out.set(closed).lerp(base, smooth((age - take - 3f) / Math.max(1f, total - take - 3f)));
	}

	private static void throwIt(KoizillaEntity k, float age, float release, float total, Pose base, Pose out) {
		if (age >= total) return;
		Vector3f t = target(k);
		float wind = release * 0.6f;
		Pose back = new Pose().set(base);
		back.twist = -0.45f;
		back.bow = -0.1f;
		back.jaw = 0.3f;
		back.right.set(-0.85f, 2.7f, -0.45f, -1f, 0.2f, -0.3f, -0.1f, 0.6f, -0.7f, 0f, -0.4f, -1f, 0.9f);
		guard(back, 1);
		Pose gone = new Pose().set(back);
		Vector3f line = new Vector3f(t).sub(shoulder(-1));
		if (line.lengthSquared() < 1e-6f) line.set(0f, 0f, 1f);
		line.normalize();
		// thrown a little upwards of the straight line, like the arc the lump flies
		line.add(0f, 0.25f, 0f).normalize();
		Vector3f end = new Vector3f(line).mul(1.45f).add(shoulder(-1));
		gone.twist = 0.35f;
		gone.bow = 0.25f;
		gone.jaw = 0.65f;
		gone.right.set(end.x, end.y, end.z, -1f, 0.3f, -0.6f, line.x, line.y, line.z, 0f, 1f, -0.2f, 0.1f);
		if (age < wind) out.lerp(back, smooth(age / wind));
		else if (age < release) out.set(back).lerp(gone, snap((age - wind) / (release - wind), 2f));
		else if (age < release + 2f) out.set(gone);
		else out.set(gone).lerp(base, smooth((age - release - 2f) / Math.max(1f, total - release - 2f)));
	}

	/** Ocean's Wrath let loose: from the raised arms both palms are thrown forward, and held there as the wave goes. */
	private static void push(float age, Pose base, Pose out) {
		if (age >= 34f) return;
		Pose up = new Pose().set(base);
		raised(up);
		Pose thrust = new Pose().set(base);
		thrust.bow = 0.3f;
		thrust.jaw = 0.8f;
		thrust.left.set(0.45f, 1.95f, 1.45f, 1f, -0.2f, -0.5f, 0f, 0.9f, 0.35f, 0f, 0.3f, -1f, 0.05f);
		thrust.right.set(-0.45f, 1.95f, 1.45f, -1f, -0.2f, -0.5f, 0f, 0.9f, 0.35f, 0f, 0.3f, -1f, 0.05f);
		if (age < 6f) out.set(up).lerp(thrust, snap(age / 6f, 2f));
		else if (age < 18f) out.set(thrust);
		else out.set(thrust).lerp(base, smooth((age - 18f) / 16f));
	}

	private static void spikes(KoizillaEntity k, float age, float cast, Pose base, Pose out) {
		float total = cast + 30f;
		if (age >= total) return;
		Vector3f t = target(k);
		Vector3f line = new Vector3f(t).sub(shoulder(-1));
		if (line.lengthSquared() < 1e-6f) line.set(0f, 0f, 1f);
		line.normalize();
		// low: the hand sweeps out towards the spot, palm down
		Pose low = new Pose().set(base);
		Vector3f lowLine = new Vector3f(line.x, Math.min(line.y, -0.35f), line.z).normalize();
		Vector3f lowEnd = new Vector3f(lowLine).mul(1.25f).add(shoulder(-1));
		low.bow = 0.22f;
		low.twist = Mth.clamp((float) Math.atan2(t.x, Math.max(0.2f, t.z)) * 0.6f, -0.6f, 0.6f) + 0.2f;
		low.right.set(lowEnd.x, lowEnd.y, lowEnd.z, -1f, 0.3f, -0.5f, lowLine.x, lowLine.y, lowLine.z, 0f, 1f, 0f, 0.3f);
		// up: it jerks the hand skywards, palm up, and the ice comes with it
		Pose high = new Pose().set(low);
		Vector3f highLine = new Vector3f(line.x, 0.75f, line.z).normalize();
		Vector3f highEnd = new Vector3f(highLine).mul(1.4f).add(shoulder(-1));
		high.bow = -0.05f;
		high.jaw = 0.6f;
		high.right.set(highEnd.x, highEnd.y, highEnd.z, -1f, -0.4f, -0.5f, highLine.x, highLine.y, highLine.z, 0f, -0.3f, -1f, 0.7f);
		if (age < cast) out.lerp(low, smooth(age / Math.max(1f, cast)));
		else if (age < cast + 4f) out.set(low).lerp(high, snap((age - cast) / 4f, 1.6f));
		else if (age < cast + 14f) out.set(high);
		else out.set(high).lerp(base, smooth((age - cast - 14f) / 16f));
	}
}
