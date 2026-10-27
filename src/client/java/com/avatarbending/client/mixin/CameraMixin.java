package com.avatarbending.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.fx.Cinema;

/**
 * The Avatar State's camera work (decision 109): after vanilla placed the camera, a running cutscene moves it along its
 * own path (and detaches it, so the player's body is drawn), and screen shakes jolt it.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@Shadow
	private boolean detached;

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
		Cinema.Pose scene = Cinema.camera(partialTicks);
		if (scene != null) {
			setRotation(scene.yaw(), scene.pitch());
			setPosition(scene.pos());
			detached = true;
		}
		float[] shake = Cinema.shake(position(), partialTicks);
		if (shake != null) {
			setRotation(yRot() + shake[0], xRot() + shake[1]);
			setPosition(position().add(shake[2], shake[3], shake[4]));
		}
	}
}
