package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;
import org.joml.Vector3fc;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.client.render.KoizillaRig.Arm;
import com.avatarbending.client.render.KoizillaRig.Pose;
import com.avatarbending.client.render.model.RigAsset;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;

/**
 * The Koizilla's animations (decisions 126, 127): what its skeleton does at every moment. There are no keyframe files;
 * every motion is written here as a few poses and the timing between them, because each one is aimed: the punch lands
 * on the point the player looked at, the smash on that spot of the ground, the grab closes on the thing itself.
 *
 * <p>The body always has a base pose, alive: it breathes, its shoulders rise and fall, its fingers flex, it glances
 * about. Moving, it heaves with every stride, leans into its walk and swings its arms against it; swimming, it lies
 * forward and pulls itself through the water with both arms. An action ({@link KoizillaEntity#action()}) plays over
 * that from the tick the server started it, with anticipation (a wind-up the other way), a fast drive, a moment held
 * on the impact (trembling with it), follow-through and recovery. The moments that matter are the server's numbers
 * ({@code punchHitTick}, {@code smashHitTick}, {@code grabTakeTick}, {@code throwReleaseTick}, {@code castTicks}), so the
 * fist arrives on the tick the damage and the broken ground do.
 *
 * <p>Round 19 (decision 127) added secondary motion, kept per giant on each client: its whiskers and crest are springs
 * that hang under their own weight, swing back when the giant surges forward and sway after a turn of the head; the
 * head follows its rider's eyes with a little lag; a hit makes it flinch. Every motion is continuous by itself; a
 * change that is not (a new action, something taken into the hand or let go, going into or out of the water) is
 * cross-faded from the pose last drawn over {@link #FADE} ticks. (Easing every frame instead made the fists arrive two
 * ticks after the blow had landed.)
 */
public final class KoizillaPoser {
	/** What one giant was doing in the last frame this client drew it. */
	private static final class Anim {
		float time = -1f;
		float speed, accel, stride;
		double x, z;
		float yaw, yawRate;
		float headYaw, headPitch;
		final float[] wsk = new float[12], wskV = new float[12];
		float crestX, crestXV, crestZ, crestZV;
		float flinch;
		int hurtSeen;
		float flinchSide = 1f;
		Pose last, from;
		float fade;
		int key = -1, start;
	}

	private static final Map<Integer, Anim> ANIMS = new HashMap<>();
	private static final float DEG = (float) (Math.PI / 180.0);
	/** Ticks a change of action, of what the hand holds or of walking and swimming is cross-faded over. */
	private static final float FADE = 4f;

	private KoizillaPoser() {
	}

	public static void clear() {
		ANIMS.clear();
	}

	private static float smooth(float x) {
		x = Mth.clamp(x, 0f, 1f);
		return x * x * (3f - 2f * x);
	}

	/** Fast at the end: the drive of a blow. */
	private static float snap(float x, float power) {
		return (float) Math.pow(Mth.clamp(x, 0f, 1f), power);
	}

	/** The pose of {@code k} right now. */
	public static Pose pose(RigAsset rig, KoizillaEntity k, float pt) {
		if (ANIMS.size() > 32) ANIMS.clear();
		Anim an = ANIMS.computeIfAbsent(k.getId(), id -> new Anim());
		float time = k.tickCount + pt;
		float dt = an.time < 0 ? 0f : Mth.clamp(time - an.time, 0f, 2f);
		an.time = time;
		motion(k, an, dt, pt);
		Pose base = base(k, an, time);
		Pose out = new Pose().set(base);
		int action = k.action();
		float age = action == KoizillaEntity.IDLE ? 0f : k.actionAge(pt);
		if (action != KoizillaEntity.IDLE) act(rig, k, action, age, base, out, time);
		look(k, an, out, dt, pt);
		flinch(k, an, out, dt);
		secondary(an, out, dt, time);
		// a change that jumps is cross-faded from the pose last drawn
		int key = action * 8 + k.hold() * 2 + (k.swimming() ? 1 : 0);
		int start = action == KoizillaEntity.IDLE ? 0 : Math.round(time - age);
		if (an.last != null && (key != an.key || start != an.start)) {
			an.from = new Pose().set(an.last);
			an.fade = 0f;
		}
		an.key = key;
		an.start = start;
		if (an.from != null) {
			an.fade += dt;
			float w = smooth(an.fade / FADE);
			if (w >= 1f) an.from = null;
			else out = new Pose().set(an.from).lerp(out, w);
		}
		an.last = new Pose().set(out);
		return out;
	}

	// ------------------------------------------------------------------ what the body is doing

	/** Speed (blocks a tick), acceleration and the stride's phase, from how the entity moved. */
	private static void motion(KoizillaEntity k, Anim an, float dt, float pt) {
		double x = Mth.lerp(pt, k.xo, k.getX()), z = Mth.lerp(pt, k.zo, k.getZ());
		float yaw = Mth.rotLerp(pt, k.yRotO, k.getYRot());
		if (dt > 0f) {
			float v = (float) (Math.sqrt((x - an.x) * (x - an.x) + (z - an.z) * (z - an.z)) / dt);
			float old = an.speed;
			an.speed += (Math.min(v, 4f) - an.speed) * (1f - (float) Math.exp(-dt * 0.4f));
			an.accel += ((an.speed - old) / dt - an.accel) * (1f - (float) Math.exp(-dt * 0.5f));
			float rate = Mth.wrapDegrees(yaw - an.yaw) / dt;
			an.yawRate += (rate - an.yawRate) * (1f - (float) Math.exp(-dt * 0.4f));
			ConfigTree.Section c = BendingConfig.get().section("koizilla");
			float stride = k.swimming() ? c.f("swimStrideBlocks") : c.f("walkStrideBlocks");
			an.stride += an.speed * dt / Math.max(1f, stride * k.scale(1f) / 33.3f) * (float) Math.PI;
		}
		an.x = x;
		an.z = z;
		an.yaw = yaw;
	}

	/** Standing, walking, swimming or holding: alive. */
	private static Pose base(KoizillaEntity k, Anim an, float time) {
		Pose p = new Pose();
		ConfigTree.Section c = BendingConfig.get().section("koizilla");
		float breath = Mth.sin(time * 0.045f);
		p.bow = 0.05f + 0.018f * breath;
		p.side = 0.012f * Mth.sin(time * 0.031f);
		p.sink = -0.008f * breath;
		p.jaw = 0.06f + 0.05f * Math.max(0f, Mth.sin(time * 0.021f));
		for (int s = 1; s >= -1; s -= 2) {
			Arm a = p.arm(s);
			float flex = Mth.sin(time * 0.07f + s * 1.3f);
			a.target.add(0f, 0.035f * breath, 0.03f * Mth.sin(time * 0.05f + s));
			a.curl = 0.35f + 0.12f * flex;
			a.thumb = 0.25f + 0.08f * flex;
		}
		float f;
		if (k.swimming()) {
			f = Mth.clamp(an.speed / Math.max(0.1f, c.f("swimSpeed")), 0f, 1f);
			p.bow += 0.32f * f;
			p.headPitch -= 0.32f * f;
			for (int s = 1; s >= -1; s -= 2) {
				// a breaststroke: reach forward and out, sweep wide and back, draw in
				float ph = an.stride + (s > 0 ? 0f : 0.25f);
				float reach = Mth.sin(ph), sweep = Mth.cos(ph);
				Arm a = p.arm(s);
				Vector3f stroke = new Vector3f(s * (0.75f + 0.35f * Math.max(0f, sweep)), 1.35f + 0.12f * reach, 0.25f + 0.55f * reach);
				a.target.lerp(stroke, f);
				a.hand.lerp(new Vector3f(s * 0.3f * sweep, -0.35f, 0.9f * reach - 0.2f), f);
				a.curl += (0.15f - a.curl) * f;
			}
			p.sink += 0.03f * f * Mth.sin(an.stride * 2f);
		} else {
			f = Mth.clamp(an.speed / Math.max(0.1f, c.f("walkSpeed")), 0f, 1f);
			// it heaves forward with every stride, leans into its walk, swings its arms against it
			float ph = an.stride;
			p.bow += 0.10f * f + 0.03f * f * Mth.sin(ph * 2f);
			p.sink += 0.035f * f * (0.5f - 0.5f * Mth.cos(ph * 2f));
			p.twist += 0.10f * f * Mth.sin(ph);
			p.side += 0.03f * f * Mth.sin(ph);
			p.headPitch -= 0.06f * f * Mth.sin(ph * 2f);
			for (int s = 1; s >= -1; s -= 2) {
				Arm a = p.arm(s);
				float swing = Mth.sin(ph + (s > 0 ? (float) Math.PI : 0f));
				a.target.add(0f, 0.12f * f * Math.max(0f, swing), 0.38f * f * swing);
				a.hand.add(0f, 0f, 0.5f * f * swing);
			}
		}
		// the body leans with acceleration and banks into its turns
		p.bow += Mth.clamp(an.accel * 0.6f, -0.08f, 0.12f);
		p.side += Mth.clamp(-an.yawRate * 0.004f, -0.08f, 0.08f);
		if (k.hold() != KoizillaEntity.HOLD_NONE) hold(p, k.hold() == KoizillaEntity.HOLD_LUMP, time);
		return p;
	}

	/** The right hand before the chest, palm up, carrying (it weighs: the arm bobs a little). */
	private static void hold(Pose p, boolean lump, float time) {
		p.bow += 0.07f;
		float bob = 0.012f * Mth.sin(time * 0.09f);
		p.right.set(KoizillaEntity.HOLD_X, KoizillaEntity.HOLD_Y + bob, KoizillaEntity.HOLD_Z, -1f, -0.5f, -0.4f, KoizillaEntity.HOLD_HAND_X,
				KoizillaEntity.HOLD_HAND_Y, KoizillaEntity.HOLD_HAND_Z, 0f, -1f, 0.3f, lump ? 0.75f : 1.15f);
		p.headPitch += 0.18f;
		p.headYaw -= 0.12f;
	}

	/** Both arms up and wide, fingers spread, the head thrown back, roaring. */
	private static void raised(Pose p, float spread) {
		p.bow = -0.14f;
		p.jaw = 0.75f;
		p.headPitch = -0.4f;
		p.crestX = -0.2f;
		for (int s = 1; s >= -1; s -= 2) {
			p.arm(s).set(s * 1.35f, 3.10f, 0.2f, s, -0.6f, -0.5f, s * 0.3f, 1f, 0.1f, 0f, 0f, -1f, 0.05f);
			p.arm(s).thumb = 0.0f;
		}
		p.left.target.x += spread * 0.1f;
		p.right.target.x -= spread * 0.1f;
	}

	/** A fist held up before the chest, guarding, on side {@code s}. */
	private static void guard(Pose p, int s) {
		p.arm(s).set(s * 0.55f, 1.80f, 0.55f, s, -0.3f, -0.8f, 0f, 0.6f, 1f, s, 0.3f, 0f, 1.5f);
	}

	/** The action's target in the model's own space. */
	private static Vector3f target(KoizillaEntity k) {
		Vector3fc rel = k.target();
		float s = Math.max(0.01f, k.scale(1f));
		double yaw = Math.toRadians(k.getYRot());
		float fx = (float) -Math.sin(yaw), fz = (float) Math.cos(yaw), lx = (float) Math.cos(yaw), lz = (float) Math.sin(yaw);
		return new Vector3f((rel.x() * lx + rel.z() * lz) / s, (rel.y() + (float) k.seat(1f)) / s, (rel.x() * fx + rel.z() * fz) / s);
	}

	private static Vector3f shoulderOf(RigAsset rig, int s) {
		return rig.headOf(rig.bone(s > 0 ? "upper_l" : "upper_r"));
	}

	private static void act(RigAsset rig, KoizillaEntity k, int action, float age, Pose base, Pose out, float time) {
		ConfigTree.Section fists = BendingConfig.get().section("abilities.koizilla.fists");
		switch (action) {
			case KoizillaEntity.PUNCH -> punch(rig, k, age, fists.i("punchHitTick"), fists.i("punchTicks"), base, out);
			case KoizillaEntity.SMASH -> smash(rig, k, age, fists.i("smashHitTick"), fists.i("smashTicks"), base, out);
			case KoizillaEntity.GRAB -> grab(rig, k, age, fists.i("grabTakeTick"), fists.i("grabTicks"), base, out);
			case KoizillaEntity.THROW -> throwIt(rig, k, age, fists.i("throwReleaseTick"), fists.i("throwTicks"), base, out);
			case KoizillaEntity.RAISE -> {
				Pose up = new Pose().set(base);
				raised(up, 0f);
				float call = Math.max(1f, BendingConfig.get().f("abilities.koizilla.oceans_wrath.callTicks"));
				// a slow, heavy lift, the hands clawing at the air as the sea answers
				float w = smooth(age / call);
				up.left.curl = up.right.curl = 0.1f + 0.5f * smooth((age - call * 0.6f) / (call * 0.4f));
				out.lerp(up, w);
			}
			case KoizillaEntity.PUSH -> push(age, base, out);
			case KoizillaEntity.DOMAIN -> {
				ConfigTree.Section d = BendingConfig.get().section("abilities.koizilla.domain");
				float cast = Math.max(1f, d.f("castTicks")), held = d.f("holdTicks");
				Pose up = new Pose().set(base);
				raised(up, 1f);
				// it strains to lift the walls: the arms tremble, the shoulders shudder, the head shakes as it roars
				float strain = age > cast * 0.7f ? 1f : 0f;
				up.left.target.add(strain * Mth.sin(age * 1.7f) * 0.012f, strain * Mth.sin(age * 1.3f) * 0.015f, 0f);
				up.right.target.add(-strain * Mth.sin(age * 1.9f) * 0.012f, strain * Mth.sin(age * 1.1f) * 0.015f, 0f);
				up.side = strain * 0.02f * Mth.sin(age * 0.9f);
				up.headRoll = strain * 0.05f * Mth.sin(age * 1.2f);
				// the hands open as the walls start to rise
				up.left.curl = up.right.curl = age < cast ? 0.9f * (1f - smooth(age / cast)) + 0.05f : 0.05f;
				float w = age < cast ? smooth(age / cast) : age < cast + held ? 1f : 1f - smooth((age - cast - held) / 20f);
				out.lerp(up, w);
			}
			case KoizillaEntity.SPIKES -> spikes(rig, k, age, BendingConfig.get().i("abilities.koizilla.ice_spikes.castTicks"), base, out);
			case KoizillaEntity.WHIRL -> whirl(age, BendingConfig.get().i("abilities.koizilla.whirlpool.castTicks"), base, out);
			case KoizillaEntity.REGEN -> regen(age, BendingConfig.get().i("abilities.koizilla.spirit_regeneration.channelTicks"), base, out);
			default -> {
			}
		}
	}

	private static void punch(RigAsset rig, KoizillaEntity k, float age, float hit, float total, Pose base, Pose out) {
		if (age >= total + 4f) return;
		int s = k.arm() == KoizillaEntity.LEFT ? 1 : -1;
		Vector3f t = target(k);
		float wind = Math.max(1f, hit * 0.48f);
		// cocked: the fist drawn back by the shoulder, that shoulder turned away, the other fist up on guard
		Pose cocked = new Pose().set(base);
		cocked.twist = s * 0.5f;
		cocked.bow = -0.06f;
		cocked.side = -s * 0.04f;
		cocked.jaw = 0.25f;
		cocked.arm(s).set(s * 0.64f, 2.02f, -0.30f, s, -0.2f, -0.6f, 0f, 0.2f, 1f, 0f, 1f, 0f, 1.6f);
		guard(cocked, -s);
		// struck: the palm on the point, the whole trunk turned into the blow, the jaw open
		Pose struck = new Pose().set(cocked);
		Vector3f line = new Vector3f(t).sub(shoulderOf(rig, s));
		KoizillaRig.reach(rig, struck, t, s, line, 1.6f, -s * 0.3f);
		struck.jaw = 0.65f;
		struck.side = s * 0.05f;
		struck.arm(-s).target.add(-s * 0.05f, -0.05f, -0.25f);
		if (age < wind) {
			out.lerp(cocked, smooth(age / wind));
		} else if (age < hit) {
			out.set(cocked).lerp(struck, snap((age - wind) / (hit - wind), 2.4f));
		} else if (age < hit + 3f) {
			// held on the impact, shaking with it
			out.set(struck);
			float shake = (1f - (age - hit) / 3f) * 0.02f;
			out.arm(s).target.add(shake * Mth.sin(age * 9f), shake * Mth.cos(age * 7f), 0f);
			out.sink -= 0.01f;
		} else {
			out.set(struck).lerp(base, smooth((age - hit - 3f) / Math.max(1f, total - hit - 3f)));
		}
	}

	private static void smash(RigAsset rig, KoizillaEntity k, float age, float hit, float total, Pose base, Pose out) {
		if (age >= total + 4f) return;
		Vector3f t = target(k);
		float lift = Math.max(1f, hit * 0.55f);
		Pose up = new Pose().set(base);
		up.bow = -0.28f;
		up.jaw = 0.75f;
		up.headPitch = -0.3f;
		up.crestX = -0.25f;
		up.sink = -0.03f;
		for (int s = 1; s >= -1; s -= 2) up.arm(s).set(s * 0.42f, 3.15f, 0.30f, s, -0.4f, -0.6f, 0f, 1f, 0.2f, 0f, 0f, -1f, 1.6f);
		Pose down = new Pose().set(base);
		Vector3f strike = new Vector3f(0f, -1f, 0.25f);
		// each fist into the middle of its own crater (the server's: smashCraterRadius x 0.75 to either side)
		float apart = BendingConfig.get().f("abilities.koizilla.fists.smashCraterRadius") * 0.75f / Math.max(0.01f, k.scale(1f));
		KoizillaRig.reach(rig, down, new Vector3f(t).add(-apart, 0f, 0f), -1, strike, 1.6f, 0f);
		float bowRight = down.bow, crouchRight = down.crouch;
		KoizillaRig.reach(rig, down, new Vector3f(t).add(apart, 0f, 0f), 1, strike, 1.6f, 0f);
		down.bow = Math.max(down.bow, bowRight) + 0.06f;
		down.crouch = Math.max(down.crouch, crouchRight);
		down.twist = Mth.clamp((float) Math.atan2(t.x, Math.max(0.2f, t.z)) * 0.7f, -0.7f, 0.7f);
		down.jaw = 0.85f;
		down.headPitch = 0.25f;
		down.sink = 0.05f;
		if (age < lift) {
			out.lerp(up, smooth(age / lift));
		} else if (age < hit) {
			out.set(up).lerp(down, snap((age - lift) / (hit - lift), 2.6f));
		} else if (age < hit + 5f) {
			// the ground takes the blow: the body bounces off it once
			out.set(down);
			float b = (age - hit) / 5f;
			out.sink += 0.03f * Mth.sin(b * (float) Math.PI) * (1f - b);
			out.bow -= 0.05f * Mth.sin(b * (float) Math.PI);
		} else {
			out.set(down).lerp(base, smooth((age - hit - 5f) / Math.max(1f, total - hit - 5f)));
		}
	}

	private static void grab(RigAsset rig, KoizillaEntity k, float age, float take, float total, Pose base, Pose out) {
		if (age >= total + 4f) return;
		Vector3f t = target(k);
		// the empty stance (the base already holds the catch once the hand has closed on it)
		Pose stance = new Pose().set(out);
		stance.right.rest(-1);
		Pose open = new Pose().set(stance);
		KoizillaRig.reach(rig, open, t, -1, null, 0.0f, 0f);
		open.right.thumb = -0.1f;
		open.jaw = 0.35f;
		open.headPitch = 0.3f;
		Pose closed = new Pose().set(open);
		closed.right.curl = 1.45f;
		closed.right.thumb = 1.2f;
		closed.jaw = 0.15f;
		if (age < take) {
			out.set(stance).lerp(open, smooth(age / take));
		} else if (age < take + 3f) {
			out.set(open).lerp(closed, smooth((age - take) / 3f));
		} else {
			// lifted, with the weight of it
			float l = (age - take - 3f) / Math.max(1f, total - take - 3f);
			out.set(closed).lerp(base, smooth(l));
			out.sink += 0.02f * Mth.sin(Mth.clamp(l, 0f, 1f) * (float) Math.PI);
		}
	}

	private static void throwIt(RigAsset rig, KoizillaEntity k, float age, float release, float total, Pose base, Pose out) {
		if (age >= total + 4f) return;
		Vector3f t = target(k);
		float wind = Math.max(1f, release * 0.62f);
		Pose back = new Pose().set(base);
		back.twist = -0.55f;
		back.bow = -0.12f;
		back.side = 0.05f;
		back.jaw = 0.35f;
		back.right.set(-0.9f, 2.85f, -0.55f, -1f, 0.2f, -0.3f, -0.1f, 0.6f, -0.7f, 0f, -0.4f, -1f, 0.9f);
		back.left.set(0.6f, 1.95f, 0.75f, 1f, -0.3f, -0.6f, 0.2f, 0.4f, 1f, 1f, 0.3f, 0f, 0.5f);
		Pose gone = new Pose().set(back);
		Vector3f sh = shoulderOf(rig, -1);
		Vector3f line = new Vector3f(t).sub(sh);
		if (line.lengthSquared() < 1e-6f) line.set(0f, 0f, 1f);
		line.normalize();
		// thrown a little upwards of the straight line, like the arc the lump flies
		line.add(0f, 0.25f, 0f).normalize();
		Vector3f end = new Vector3f(line).mul(1.42f).add(sh);
		gone.twist = 0.45f;
		gone.bow = 0.28f;
		gone.side = -0.05f;
		gone.jaw = 0.75f;
		gone.right.set(end.x, end.y, end.z, -1f, 0.3f, -0.6f, line.x, line.y, line.z, 0f, 1f, -0.2f, 0.1f);
		gone.left.set(0.75f, 1.55f, -0.2f, 1f, -0.2f, -1f, 0f, -1f, 0.2f, 1f, 0f, 0f, 0.4f);
		// the follow-through: the arm carries on down across the body
		Pose through = new Pose().set(gone);
		through.right.target.set(0.25f, 1.3f, 0.75f);
		through.right.hand.set(0.4f, -0.6f, 0.6f);
		through.bow = 0.35f;
		if (age < wind) {
			out.lerp(back, smooth(age / wind));
		} else if (age < release) {
			out.set(back).lerp(gone, snap((age - wind) / (release - wind), 2.2f));
		} else if (age < release + 4f) {
			out.set(gone).lerp(through, smooth((age - release) / 4f));
		} else {
			out.set(through).lerp(base, smooth((age - release - 4f) / Math.max(1f, total - release - 4f)));
		}
	}

	/** Ocean's Wrath let loose: from the raised arms both palms are thrown forward, and held there as the wave goes. */
	private static void push(float age, Pose base, Pose out) {
		if (age >= 36f) return;
		Pose up = new Pose().set(base);
		raised(up, 0f);
		Pose thrust = new Pose().set(base);
		thrust.bow = 0.32f;
		thrust.jaw = 0.85f;
		thrust.headPitch = -0.1f;
		thrust.left.set(0.45f, 1.95f, 1.45f, 1f, -0.2f, -0.5f, 0f, 0.9f, 0.35f, 0f, 0.3f, -1f, 0.05f);
		thrust.right.set(-0.45f, 1.95f, 1.45f, -1f, -0.2f, -0.5f, 0f, 0.9f, 0.35f, 0f, 0.3f, -1f, 0.05f);
		if (age < 6f) out.set(up).lerp(thrust, snap(age / 6f, 2f));
		else if (age < 20f) {
			out.set(thrust);
			// the sea's weight leaves through its arms: a shudder
			float sh = (1f - (age - 6f) / 14f) * 0.015f;
			out.left.target.add(0f, sh * Mth.sin(age * 5f), 0f);
			out.right.target.add(0f, sh * Mth.cos(age * 5f), 0f);
		} else out.set(thrust).lerp(base, smooth((age - 20f) / 16f));
	}

	private static void spikes(RigAsset rig, KoizillaEntity k, float age, float cast, Pose base, Pose out) {
		float total = cast + 30f;
		if (age >= total) return;
		Vector3f t = target(k);
		Vector3f sh = shoulderOf(rig, -1);
		Vector3f line = new Vector3f(t).sub(sh);
		if (line.lengthSquared() < 1e-6f) line.set(0f, 0f, 1f);
		line.normalize();
		// low: the hand sweeps out towards the spot, palm down, fingers clawed
		Pose low = new Pose().set(base);
		Vector3f lowLine = new Vector3f(line.x - 0.2f, Math.min(line.y, -0.6f), line.z).normalize();
		Vector3f lowEnd = new Vector3f(lowLine).mul(1.42f).add(sh);
		low.bow = 0.34f;
		low.crouch = 0.1f;
		low.headPitch = 0.3f;
		low.twist = Mth.clamp((float) Math.atan2(t.x, Math.max(0.2f, t.z)) * 0.6f, -0.6f, 0.6f) + 0.2f;
		low.right.set(lowEnd.x, lowEnd.y, lowEnd.z, -1f, 0.3f, -0.5f, lowLine.x, lowLine.y, lowLine.z, 0f, 1f, 0f, 0.9f);
		// up: it rips the hand skywards, palm up, and the ice comes with it
		Pose high = new Pose().set(low);
		// up beside the body, not across the face
		Vector3f highLine = new Vector3f(line.x - 0.45f, 0.8f, line.z * 0.7f).normalize();
		Vector3f highEnd = new Vector3f(highLine).mul(1.4f).add(sh);
		high.bow = -0.08f;
		high.crouch = 0f;
		high.jaw = 0.7f;
		high.headPitch = -0.2f;
		high.right.set(highEnd.x, highEnd.y, highEnd.z, -1f, -0.4f, -0.5f, highLine.x, highLine.y, highLine.z, 0f, -0.3f, -1f, 0.25f);
		if (age < cast) out.lerp(low, smooth(age / Math.max(1f, cast)));
		else if (age < cast + 4f) out.set(low).lerp(high, snap((age - cast) / 4f, 1.6f));
		else if (age < cast + 14f) out.set(high);
		else out.set(high).lerp(base, smooth((age - cast - 14f) / 16f));
	}

	/**
	 * Whirlpool (decision 128): the right hand reaches out low over the water and stirs it in wide circles, faster and
	 * faster, the body turning with it; then it presses down, palm flat, as the whirlpool opens, and comes back.
	 */
	private static void whirl(float age, float cast, Pose base, Pose out) {
		float total = cast + 34f;
		if (age >= total) return;
		cast = Math.max(4f, cast);
		Pose stir = new Pose().set(base);
		// the circles speed up: the angle grows with the square of the time
		float t = Math.min(age, cast) / cast;
		float theta = (float) (Math.PI * 2 * 2.2 * t * t) + 1.2f;
		float cx = -0.32f, cy = 1.22f, cz = 1.12f, rx = 0.36f, rz = 0.26f;
		float hx = cx + Mth.cos(theta) * rx, hz = cz + Mth.sin(theta) * rz;
		// the fingers lead along the circle, the palm down on the water
		float dx = -Mth.sin(theta) * rx, dz = Mth.cos(theta) * rz;
		float dl = Mth.sqrt(dx * dx + dz * dz);
		stir.bow = 0.26f;
		stir.crouch = 0.06f;
		stir.twist = -0.18f + 0.22f * Mth.sin(theta);
		stir.headPitch = 0.32f;
		stir.headYaw = -0.15f + 0.12f * Mth.sin(theta);
		stir.jaw = 0.25f + 0.25f * t;
		stir.right.set(hx, cy, hz, -1f, -0.3f, -0.6f, dx / dl, -0.15f, dz / dl, 0f, 1f, 0f, 0.35f);
		stir.left.set(0.95f, 1.85f, 0.15f, 1f, -0.4f, -0.5f, 0.4f, -0.2f, 0.6f, 0f, 0.3f, -1f, 0.6f);
		Pose press = new Pose().set(stir);
		press.bow = 0.34f;
		press.jaw = 0.8f;
		press.headPitch = 0.2f;
		press.right.set(-0.3f, 1.08f, 1.15f, -1f, -0.2f, -0.6f, 0f, -0.3f, 1f, 0f, 1f, 0f, 0.1f);
		if (age < 4f) out.lerp(stir, smooth(age / 4f));
		else if (age < cast) out.set(stir);
		else if (age < cast + 4f) out.set(stir).lerp(press, snap((age - cast) / 4f, 2f));
		else if (age < cast + 18f) {
			out.set(press);
			// the sea's turning runs up its arm: a shudder
			float sh = (1f - (age - cast - 4f) / 14f) * 0.012f;
			out.right.target.add(sh * Mth.sin(age * 4.3f), sh * Mth.cos(age * 5.1f), 0f);
		} else out.set(press).lerp(base, smooth((age - cast - 18f) / 16f));
	}

	/**
	 * Spirit Regeneration (decision 128): the arms sweep out low and wide, palms up, gathering the water, and draw it in
	 * to the light in the chest, the head lifting; when the water arrives the arms are thrown open and the light flares.
	 */
	private static void regen(float age, float channel, Pose base, Pose out) {
		channel = Math.max(10f, channel);
		float total = channel + 26f;
		if (age >= total) return;
		Pose wide = new Pose().set(base);
		wide.bow = 0.12f;
		wide.crouch = 0.08f;
		wide.headPitch = 0.15f;
		Pose gather = new Pose().set(base);
		gather.bow = -0.1f;
		gather.headPitch = -0.25f;
		gather.jaw = 0.3f;
		Pose flare = new Pose().set(base);
		flare.bow = -0.16f;
		flare.headPitch = -0.38f;
		flare.jaw = 0.75f;
		for (int s = 1; s >= -1; s -= 2) {
			wide.arm(s).set(s * 1.3f, 1.25f, 0.65f, s, -0.5f, -0.4f, s * 0.6f, -0.3f, 0.7f, 0f, -1f, 0f, 0.15f);
			gather.arm(s).set(s * 0.26f, 1.78f, 0.58f, s, -0.6f, -0.3f, -s * 0.6f, 0.2f, 0.7f, 0f, 0f, 1f, 0.45f);
			flare.arm(s).set(s * 1.2f, 2.55f, 0.3f, s, -0.5f, -0.5f, s * 0.5f, 0.8f, 0.2f, 0f, 0f, -1f, 0.05f);
		}
		float a = channel * 0.33f;
		if (age < a) out.lerp(wide, smooth(age / a));
		else if (age < channel) {
			// drawn in slowly, trembling with the weight of the water
			out.set(wide).lerp(gather, smooth((age - a) / (channel - a)));
			float sh = 0.008f;
			out.left.target.add(0f, sh * Mth.sin(age * 3.7f), 0f);
			out.right.target.add(0f, sh * Mth.cos(age * 3.3f), 0f);
		} else if (age < channel + 5f) out.set(gather).lerp(flare, snap((age - channel) / 5f, 1.8f));
		else if (age < channel + 10f) out.set(flare);
		else out.set(flare).lerp(base, smooth((age - channel - 10f) / 16f));
	}

	// ------------------------------------------------------------------ on top of every action

	/** The head follows its rider's eyes, a little behind them. */
	private static void look(KoizillaEntity k, Anim an, Pose out, float dt, float pt) {
		LivingEntity rider = k.rider();
		float wantYaw = 0f, wantPitch = 0f;
		if (rider != null) {
			float yaw = Mth.wrapDegrees(Mth.rotLerp(pt, rider.yRotO, rider.getYRot()) - Mth.rotLerp(pt, k.yRotO, k.getYRot()));
			wantYaw = -Mth.clamp(yaw, -40f, 40f) * DEG;
			wantPitch = Mth.clamp(Mth.lerp(pt, rider.xRotO, rider.getXRot()), -45f, 55f) * DEG * 0.5f;
		}
		float f = 1f - (float) Math.exp(-dt * 0.35f);
		an.headYaw += (wantYaw - an.headYaw) * f;
		an.headPitch += (wantPitch - an.headPitch) * f;
		out.headYaw += an.headYaw;
		out.headPitch += an.headPitch;
	}

	/** A hit makes it flinch: it rears back, its head snaps up and aside, it bares its mouth. */
	private static void flinch(KoizillaEntity k, Anim an, Pose out, float dt) {
		LivingEntity rider = k.rider();
		int hurt = rider == null ? 0 : rider.hurtTime;
		if (hurt > an.hurtSeen) {
			an.flinch = 1f;
			an.flinchSide = (k.tickCount & 1) == 0 ? 1f : -1f;
		}
		an.hurtSeen = hurt;
		an.flinch *= (float) Math.exp(-dt * 0.25f);
		float f = an.flinch;
		if (f < 0.01f) return;
		out.bow -= 0.16f * f;
		out.headPitch -= 0.22f * f;
		out.headRoll += 0.1f * f * an.flinchSide;
		out.side += 0.05f * f * an.flinchSide;
		out.jaw += 0.3f * f;
		out.left.target.add(-0.05f * f, 0f, 0.1f * f);
		out.right.target.add(0.05f * f, 0f, 0.1f * f);
	}

	/**
	 * The whiskers and the crest: springs that hang under their own weight (the whiskers keep pointing down however the
	 * head tilts), swing back when the giant surges forward, sway after a turn and stir in the air.
	 */
	private static void secondary(Anim an, Pose out, float dt, float time) {
		float pitch = 0.55f * out.bow + out.headPitch;
		float roll = out.side * 1.3f + out.headRoll;
		int steps = Math.max(1, (int) Math.ceil(dt / 0.25f));
		float h = dt / steps;
		for (int it = 0; it < steps; it++) {
			for (int s = 0; s < 2; s++) {
				for (int j = 0; j < 3; j++) {
					int ix = (s * 3 + j) * 2;
					float stir = 0.05f * Mth.sin(time * 0.11f + j * 1.3f + s * 2.1f);
					float tx = (j == 0 ? -pitch * 0.85f : 0f) - an.accel * (0.9f + 0.4f * j) + stir;
					float tz = (j == 0 ? -roll * 0.8f : 0f) + an.yawRate * 0.002f * (1 + j) + 0.04f * Mth.sin(time * 0.07f + j + s * 3f);
					float stiff = 0.11f - 0.025f * j, damp = 0.32f;
					an.wskV[ix] += (stiff * (tx - an.wsk[ix]) - damp * an.wskV[ix]) * h;
					an.wskV[ix + 1] += (stiff * (tz - an.wsk[ix + 1]) - damp * an.wskV[ix + 1]) * h;
					an.wsk[ix] += an.wskV[ix] * h;
					an.wsk[ix + 1] += an.wskV[ix + 1] * h;
				}
			}
			float cx = -an.accel * 0.6f + 0.03f * Mth.sin(time * 0.06f), cz = an.yawRate * 0.0025f + 0.04f * Mth.sin(time * 0.05f);
			an.crestXV += (0.16f * (cx - an.crestX) - 0.35f * an.crestXV) * h;
			an.crestZV += (0.16f * (cz - an.crestZ) - 0.35f * an.crestZV) * h;
			an.crestX += an.crestXV * h;
			an.crestZ += an.crestZV * h;
		}
		for (int s = 0; s < 2; s++) {
			for (int j = 0; j < 3; j++) {
				int ix = (s * 3 + j) * 2;
				out.whisker[s][j][0] += Mth.clamp(an.wsk[ix], -1.2f, 1.2f);
				out.whisker[s][j][1] += Mth.clamp(an.wsk[ix + 1], -0.8f, 0.8f);
			}
		}
		out.crestX += Mth.clamp(an.crestX, -0.5f, 0.5f);
		out.crestZ += Mth.clamp(an.crestZ, -0.4f, 0.4f);
	}
}
