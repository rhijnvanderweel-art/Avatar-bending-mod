package com.avatarbending.client.look.game;

import java.util.HashMap;
import java.util.Map;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.look.OwnArm;

/**
 * Where every bender's fists really are this frame (decision 139), so fire, water and wind leave the hands of the
 * animation and not a guessed spot beside the body. {@link HandsLayer} notes them while the bodies are drawn; the looks are
 * drawn right after. In first person the fists are where {@link OwnArms} draws them, or the two low corners of the view
 * when they do nothing; a bender whose body was not drawn gets a fair guess.
 */
public final class Hands {
	/** Which entity a render state is of, put there by LivingEntityRendererMixin. */
	public static final RenderStateDataKey<Integer> ENTITY = RenderStateDataKey.create(() -> "avatarbending:entity");
	/** Entity id * 2, +1 for the right: {fist x, y, z, frame, shoulder x, y, z}. */
	private static final Map<Integer, double[]> FISTS = new HashMap<>();
	private static int frame;

	private Hands() {
	}

	/** The next frame begins: what was noted before is a frame old. */
	static void frame() {
		if ((++frame & 255) == 0) FISTS.values().removeIf(f -> frame - f[3] > 2);
	}

	static void clear() {
		FISTS.clear();
	}

	static void note(int entity, boolean right, Vec3 cam, Vector3f fist, Vector3f shoulder) {
		double[] f = FISTS.computeIfAbsent(entity * 2 + (right ? 1 : 0), k -> new double[7]);
		f[0] = cam.x + fist.x;
		f[1] = cam.y + fist.y;
		f[2] = cam.z + fist.z;
		f[3] = frame;
		f[4] = cam.x + shoulder.x;
		f[5] = cam.y + shoulder.y;
		f[6] = cam.z + shoulder.z;
	}

	/** The top of an arm, for what is wound round it: as noted, or a fair guess; in first person just outside the view. */
	static Vector3f shoulder(LivingEntity e, boolean right, boolean self, Vec3 cam, Vector3f eye, Vector3f dir, float partial, Vector3f out) {
		float side = right ? 1f : -1f;
		if (self) return seen(e, right, true, eye, dir, partial, corner(e, side, eye, dir, partial, 0.10f, 0.55f, 0.67f, out));
		double[] f = FISTS.get(e.getId() * 2 + (right ? 1 : 0));
		if (f != null && frame - f[3] <= 1) {
			out.set((float) (f[4] - cam.x), (float) (f[5] - cam.y), (float) (f[6] - cam.z));
			if (out.distanceSquared(eye) < 9f * e.getScale() * e.getScale()) return out;
		}
		double yaw = Math.toRadians(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
		return out.set(eye.x - (float) Math.cos(yaw) * 0.32f * side, eye.y - 0.28f, eye.z - (float) Math.sin(yaw) * 0.32f * side);
	}

	/** A place in the view: ahead of the eye, to a side, and below its middle. */
	private static Vector3f corner(LivingEntity e, float side, Vector3f eye, Vector3f dir, float partial, float ahead, float wide, float low, Vector3f out) {
		// the view's own directions, so it stays in its corner whichever way it looks
		double yaw = Math.toRadians(e.getViewYRot(partial));
		float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw);
		float ux = -rz * dir.y, uy = rz * dir.x - rx * dir.z, uz = rx * dir.y;
		return out.set(eye.x + dir.x * ahead + rx * wide * side - ux * low, eye.y + dir.y * ahead - uy * low, eye.z + dir.z * ahead + rz * wide * side - uz * low);
	}

	private static final Matrix4f ARM = new Matrix4f();
	private static final Vector3f SEEN = new Vector3f(), THERE = new Vector3f();

	/** In first person: from {@code out}, a corner of the view, to where the player's own arm is drawn doing its move. */
	private static Vector3f seen(LivingEntity e, boolean right, boolean shoulder, Vector3f eye, Vector3f dir, float partial, Vector3f out) {
		LocalPlayer p = OwnArms.self(e);
		float w = p == null ? 0f : OwnArms.arm(p, right, 0f, partial, ARM);
		if (w <= 0f) return out;
		if (shoulder) OwnArm.shoulder(ARM, SEEN);
		else OwnArm.fist(ARM, right, SEEN);
		float pitch = (float) Math.toDegrees(Math.asin(Mth.clamp(-dir.y, -1f, 1f)));
		OwnArm.world(SEEN, OwnArms.wide(), e.getViewYRot(partial), pitch, THERE).add(eye);
		return out.lerp(THERE, Math.min(1f, w * 3f));
	}

	private static final Vector3f EYE = new Vector3f(), LOOK = new Vector3f(), FIST = new Vector3f();
	/** Further from the hands than this nothing was thrown by them. */
	private static final float REACH = 1.7f;

	/**
	 * From a place (relative to the camera) to the nearer fist of {@code e}, into {@code out}: the server lets a thrown thing
	 * go from a spot of its own, this is how far that is from the hand that threw it. Zero when no hand is near.
	 */
	static Vector3f from(LivingEntity e, float x, float y, float z, float partial, Vector3f out) {
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position(), at = e.getEyePosition(partial).subtract(cam), look = e.getViewVector(partial);
		EYE.set((float) at.x, (float) at.y, (float) at.z);
		LOOK.set((float) look.x, (float) look.y, (float) look.z);
		boolean self = Looks.eyes(e);
		float least = REACH * REACH * e.getScale() * e.getScale();
		out.set(0f);
		for (int side = 0; side < 2; side++) {
			fist(e, side == 1, self, cam, EYE, LOOK, partial, FIST).sub(x, y, z);
			if (FIST.lengthSquared() >= least) continue;
			least = FIST.lengthSquared();
			out.set(FIST);
		}
		return out;
	}

	/**
	 * A fist of {@code e}, relative to the camera, into {@code out}. {@code eye} and {@code dir} are its eye (relative to
	 * the camera) and look this frame.
	 */
	static Vector3f fist(LivingEntity e, boolean right, boolean self, Vec3 cam, Vector3f eye, Vector3f dir, float partial, Vector3f out) {
		float side = right ? 1f : -1f;
		if (self) return seen(e, right, false, eye, dir, partial, corner(e, side, eye, dir, partial, 0.95f, 0.40f, 0.42f, out));
		double[] f = FISTS.get(e.getId() * 2 + (right ? 1 : 0));
		if (f != null && frame - f[3] <= 1) {
			out.set((float) (f[0] - cam.x), (float) (f[1] - cam.y), (float) (f[2] - cam.z));
			if (out.distanceSquared(eye) < 9f * e.getScale() * e.getScale()) return out;
		}
		double yaw = Math.toRadians(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
		return out.set(eye.x + dir.x * 0.55f - (float) Math.cos(yaw) * 0.32f * side, eye.y + dir.y * 0.55f - 0.35f, eye.z + dir.z * 0.55f - (float) Math.sin(yaw) * 0.32f * side);
	}
}
