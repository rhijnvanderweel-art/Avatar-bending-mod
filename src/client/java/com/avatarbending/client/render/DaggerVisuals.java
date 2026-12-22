package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.fire.Daggers;
import com.avatarbending.client.look.game.Looks;
import com.avatarbending.config.BendingConfig;

/**
 * Fire Daggers' blades (decision 125): how grown they are, and where each one points. The blade is not fixed in the fist:
 * every Fire Daggers animation says where it points through the pose layer's blade tracks ({@code right_blade},
 * {@code left_blade}: swing, plane, roll, stretch, flare): in the guard it trails back along the outside of the forearm
 * like in the owner's reference picture, and for a stab it whips round to point at the target and stays on it while the
 * arm drives it in. With no animation it rests in the trailing guard. It grows out of the fist when the daggers are lit,
 * its length breathes, it flares when it strikes, and it shrinks back into the fist when they are put out.
 *
 * <p>Every client times the lighting and putting out itself from the bender's public visual flag. The blade itself is
 * drawn by the looks ({@link Daggers}, decision 139).
 */
public final class DaggerVisuals {
	public static final String ID = "fire.fire_daggers";
	/** The blade at rest: trailing back along the outside of the forearm (keep in sync with tools/gen_combat_anims.py). */
	private static final float[] REST = {152f, 62f, 0f, 0f, 0f};
	/** The blade at rest in first person: swept outwards and a little forward from the fist (swing, plane). */
	private static final float[] FP_REST = {60f, 30f};
	private static final float DEG = (float) (Math.PI / 180.0);

	/** Where one blade points this frame (degrees) and how stretched and hot it is. */
	public record Blade(float swing, float plane, float roll, float stretch, float flare) {
	}

	/** The daggers of one bender this frame: how grown (0..1), their age in ticks, blue fire, and the two blades. */
	public record Sample(float grow, float age, boolean blue, Blade right, Blade left) {
	}

	/** Carried on the render state from extraction to the layer. */
	public static final RenderStateDataKey<Sample> SAMPLE = RenderStateDataKey.create(() -> "avatarbending:fire_daggers");

	/** Game time the daggers were lit, and put out (-1 while they burn). */
	private record Track(long on, long off, boolean blue) {
	}

	private static final Map<Integer, Track> TRACKS = new HashMap<>();

	private DaggerVisuals() {
	}

	public static void clear() {
		TRACKS.clear();
	}

	/** Forgets the daggers of entities that are gone (once a second). */
	public static void prune(ClientLevel level) {
		TRACKS.keySet().removeIf(id -> level.getEntity(id) == null);
	}

	private static float num(String key) {
		return BendingConfig.get().f("abilities.fire.fire_daggers." + key);
	}

	/** This frame's daggers of {@code e} (growing, burning or going out), or null if it has none. */
	public static Sample sample(LivingEntity e, PublicBenderState pub, PoseLayer.Pose pose, float pt) {
		boolean on = pub != null && pub.visual(ID) != 0;
		long now = e.level().getGameTime();
		Track t = TRACKS.get(e.getId());
		if (on && (t == null || t.off >= 0)) {
			t = new Track(now, -1, pub.blueFire());
			TRACKS.put(e.getId(), t);
		} else if (!on && t != null && t.off < 0) {
			t = new Track(t.on, now, t.blue);
			TRACKS.put(e.getId(), t);
		}
		if (t == null) return null;
		float grow;
		if (t.off < 0) {
			// lighting: a quick swell with a little overshoot, like a flame catching
			float f = Mth.clamp((now - t.on + pt) / Math.max(1f, num("igniteTicks")), 0f, 1f);
			grow = f >= 1f ? 1f : (float) (1 - Math.pow(1 - f, 3) * Math.cos(f * 4.0));
		} else {
			float f = (now - t.off + pt) / Math.max(1f, num("snuffTicks"));
			if (f >= 1f) {
				TRACKS.remove(e.getId());
				return null;
			}
			grow = (1f - f) * (1f - f);
		}
		return new Sample(grow, e.tickCount + pt, t.blue, blade(pose, true), blade(pose, false));
	}

	/**
	 * The same daggers as the player holding them sees them: the animations' blade tracks are made for a body seen from
	 * outside (trailing along the forearm, the blade would run off the bottom of the picture), so in first person each
	 * blade rests swept outwards from its fist, low and to the side, and whips forward to point at the crosshair as
	 * far as its arm's stab has gone ({@code thrust} 0..1, from CombatArms).
	 */
	public static Sample firstPerson(Sample s, float rightThrust, float leftThrust) {
		return new Sample(s.grow, s.age, s.blue, firstPersonBlade(rightThrust), firstPersonBlade(leftThrust));
	}

	private static Blade firstPersonBlade(float thrust) {
		float k = Mth.clamp(thrust, 0f, 1f);
		return new Blade(FP_REST[0] * (1f - k), FP_REST[1], 0f, 0.32f * k, k);
	}

	/** The blade the playing animations ask for, blended over the resting blade by how strongly they pose it. */
	private static Blade blade(PoseLayer.Pose pose, boolean right) {
		float[] v = REST.clone();
		if (pose != null) {
			float[] a = new float[5];
			float w = Mth.clamp(pose.blade(right, a), 0f, 1f);
			for (int k = 0; k < 5; k++) v[k] += (a[k] - v[k]) * w;
		}
		return new Blade(v[0], v[1], v[2], v[3], v[4]);
	}

	/**
	 * Draws one blade. The pose must be the arm's own space (after {@code translateToHand} or the arm part's
	 * {@code translateAndRotate}): y runs down the arm to the fist, z to its little-finger side.
	 */
	public static void draw(PoseStack pose, SubmitNodeCollector collector, Sample s, boolean right) {
		Blade b = right ? s.right : s.left;
		float age = s.age + (right ? 0f : 7.3f);
		// the fire breathes: its length is never quite the same from one moment to the next
		float breath = 1f + 0.045f * Mth.sin(age * 0.9f) + 0.03f * Mth.sin(age * 2.3f + 1.1f);
		float len = num("bladeLength") * (1f + b.stretch) * s.grow * breath;
		if (len < 0.02f) return;
		pose.pushPose();
		place(pose, right, b);
		Looks.held(pose, collector, p -> Daggers.draw(p, len, s.grow, b.flare, age, s.blue ? Ink.BLUE_FIRE : Ink.FIRE, right ? 5 : 11));
		pose.popPose();
	}

	/** From the arm's space to the blade's: the fist at the origin, z along the blade, y towards its back. */
	private static void place(PoseStack pose, boolean right, Blade b) {
		float o = right ? -1f : 1f;
		float phi = b.swing * DEG, psi = b.plane * DEG;
		// the side of the fist the blade swings to: from the little-finger side (+z) round to the outside of the arm
		Vector3f side = new Vector3f(o * Mth.sin(psi), 0f, Mth.cos(psi));
		Vector3f d = new Vector3f(side).mul(Mth.sin(phi)).add(0f, Mth.cos(phi), 0f);
		Vector3f back = new Vector3f(side).mul(-Mth.cos(phi)).add(0f, Mth.sin(phi), 0f);
		if (b.roll != 0f) back.rotateAxis(b.roll * DEG, d.x, d.y, d.z);
		Vector3f thin = new Vector3f(back).cross(d);
		// it leaves the end of the fist when it runs on along the arm, and the fist's side when it trails back
		float w = Mth.clamp((b.swing - 30f) / 80f, 0f, 1f);
		w = w * w * (3f - 2f * w);
		pose.translate((o + side.x * 2.3f * w) / 16f, (10f - 0.9f * w) / 16f, side.z * 2.3f * w / 16f);
		pose.mulPose(new Matrix4f(thin.x, thin.y, thin.z, 0f, back.x, back.y, back.z, 0f, d.x, d.y, d.z, 0f, 0f, 0f, 0f, 1f));
	}
}
