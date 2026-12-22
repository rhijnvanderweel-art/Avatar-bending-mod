package com.avatarbending.client.look.game;

import java.util.HashMap;
import java.util.Map;

import org.joml.Vector3f;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Where every bender's fists really are this frame (decision 139), so fire, water and wind leave the hands of the
 * animation and not a guessed spot beside the body. {@link HandsLayer} notes them while the bodies are drawn; the looks are
 * drawn right after. In first person the fists are the two low corners of the view; a bender whose body was not drawn
 * gets a fair guess.
 */
public final class Hands {
	/** Which entity a render state is of, put there by LivingEntityRendererMixin. */
	public static final RenderStateDataKey<Integer> ENTITY = RenderStateDataKey.create(() -> "avatarbending:entity");
	/** Entity id * 2, +1 for the right: {x, y, z, frame}. */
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

	static void note(int entity, boolean right, double x, double y, double z) {
		double[] f = FISTS.computeIfAbsent(entity * 2 + (right ? 1 : 0), k -> new double[4]);
		f[0] = x;
		f[1] = y;
		f[2] = z;
		f[3] = frame;
	}

	/**
	 * A fist of {@code e}, relative to the camera, into {@code out}. {@code eye} and {@code dir} are its eye (relative to
	 * the camera) and look this frame.
	 */
	static Vector3f fist(LivingEntity e, boolean right, boolean self, Vec3 cam, Vector3f eye, Vector3f dir, float partial, Vector3f out) {
		float side = right ? 1f : -1f;
		if (self) {
			// the view's own directions: the fists sit low in its corners whichever way it looks
			double yaw = Math.toRadians(e.getViewYRot(partial));
			float rx = (float) -Math.cos(yaw), rz = (float) -Math.sin(yaw);
			float ux = -rz * dir.y, uy = rz * dir.x - rx * dir.z, uz = rx * dir.y;
			return out.set(eye.x + dir.x * 0.95f + rx * 0.40f * side - ux * 0.42f, eye.y + dir.y * 0.95f - uy * 0.42f, eye.z + dir.z * 0.95f + rz * 0.40f * side - uz * 0.42f);
		}
		double[] f = FISTS.get(e.getId() * 2 + (right ? 1 : 0));
		if (f != null && frame - f[3] <= 1) {
			out.set((float) (f[0] - cam.x), (float) (f[1] - cam.y), (float) (f[2] - cam.z));
			if (out.distanceSquared(eye) < 9f * e.getScale() * e.getScale()) return out;
		}
		double yaw = Math.toRadians(Mth.rotLerp(partial, e.yBodyRotO, e.yBodyRot));
		return out.set(eye.x + dir.x * 0.55f - (float) Math.cos(yaw) * 0.32f * side, eye.y + dir.y * 0.55f - 0.35f, eye.z + dir.z * 0.55f - (float) Math.sin(yaw) * 0.32f * side);
	}
}
