package com.avatarbending.client.mixin;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.AvatarMovesClientFx;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.render.ClashRenderer;

/**
 * The Avatar State's camera work (decisions 109, 113, 114): after vanilla placed the camera, a running cutscene moves
 * it along its Blender track (detaching it, so the player's body is drawn), rolls it and sets its field of view; while
 * the player flies a phoenix it sits on the bird with the player's own look; in a beam clash it shows the clash from
 * the side (decision 115); screen shakes jolt it. On the Air Scooter the view widens with speed, and so it does gliding
 * on the wind staff (decision 121; the glide itself uses vanilla's third-person camera since decision 122).
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	@Final
	private static Vector3fc FORWARDS;

	@Shadow
	@Final
	private static Vector3fc UP;

	@Shadow
	@Final
	private static Vector3fc LEFT;

	@Shadow
	private boolean detached;

	@Shadow
	@Final
	private Quaternionf rotation;

	@Shadow
	@Final
	private Vector3f forwards;

	@Shadow
	@Final
	private Vector3f up;

	@Shadow
	@Final
	private Vector3f left;

	@Shadow
	private int matrixPropertiesDirty;

	@Shadow
	protected abstract void setPosition(Vec3 position);

	@Shadow
	protected abstract void setRotation(float yRot, float xRot);

	@Shadow
	public abstract Vec3 position();

	@Shadow
	public abstract float yRot();

	@Shadow
	public abstract float xRot();

	@Inject(method = "alignWithEntity", at = @At("TAIL"))
	private void avatarbending$cinema(float partialTicks, CallbackInfo ci) {
		Cinema.Pose scene = Cinema.camera(partialTicks, position(), yRot(), xRot());
		if (scene != null) {
			setRotation(scene.yaw(), scene.pitch());
			if (Math.abs(scene.roll()) > 0.01f) avatarbending$roll(scene.roll());
			setPosition(scene.pos());
			detached = scene.detached();
		}
		// Phoenix Dive: the camera rides the bird but keeps the player's own look, which steers it (decision 114)
		Vec3 ride = scene == null ? AvatarMovesClientFx.phoenixCamera(partialTicks, avatarbending$look()) : null;
		if (ride != null) {
			setPosition(ride);
			detached = true;
		}
		// beam clash: a side view of the whole clash (decision 115)
		Vec3[] clash = scene == null && ride == null ? ClashRenderer.camera(partialTicks, position()) : null;
		if (clash != null) {
			Vec3 d = clash[1].subtract(clash[0]);
			double len = Math.max(1e-4, d.length());
			setRotation((float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) Math.toDegrees(-Math.asin(d.y / len)));
			setPosition(clash[0]);
			detached = true;
		}
		// the Koizilla: third person stands far behind the giant, not four blocks behind the figure in its chest (decision 126)
		Vec3 koi = scene == null && ride == null && clash == null
				? com.avatarbending.client.koizilla.KoizillaClient.camera(partialTicks, avatarbending$look()) : null;
		if (koi != null) {
			setPosition(koi);
			detached = true;
		}
		// the Koizilla turning into water or back, or melting as the form ends: seen from as far as the giant's camera
		// (decision 129)
		Vec3 turn = scene == null && ride == null && clash == null && koi == null
				? com.avatarbending.client.koizilla.KoizillaClient.transitionCamera(partialTicks, avatarbending$look(), position()) : null;
		if (turn != null) {
			setPosition(turn);
			detached = true;
		}
		float[] shake = Cinema.shake(position(), partialTicks);
		if (shake != null) {
			setRotation(yRot() + shake[0], xRot() + shake[1]);
			if (scene != null && Math.abs(scene.roll()) > 0.01f) avatarbending$roll(scene.roll());
			setPosition(position().add(shake[2], shake[3], shake[4]));
		}
	}

	/** Where the camera looks (from its yaw and pitch). */
	private Vec3 avatarbending$look() {
		double yaw = Math.toRadians(yRot()), pitch = Math.toRadians(xRot());
		return new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
	}

	/** Turns the camera about its own view axis, after vanilla's yaw and pitch. */
	private void avatarbending$roll(float degrees) {
		rotation.rotateZ((float) Math.toRadians(degrees));
		FORWARDS.rotate(rotation, forwards);
		UP.rotate(rotation, up);
		LEFT.rotate(rotation, left);
		matrixPropertiesDirty |= 3;
	}

	@Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
	private void avatarbending$cinemaFov(float partialTicks, CallbackInfoReturnable<Float> cir) {
		Float fov = Cinema.fov(cir.getReturnValue());
		if (fov != null) cir.setReturnValue(fov);
		else cir.setReturnValue(com.avatarbending.client.air.GliderFlight.fov(
				com.avatarbending.client.air.ScooterRide.fov(cir.getReturnValue(), partialTicks), partialTicks));
	}
}
