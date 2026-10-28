package com.avatarbending.client.air;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.client.mixin.ClientInputAccess;
import com.avatarbending.client.water.LocalRestraint;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * Riding the Air Scooter: the rider stands on top of the ball (the model is lifted by the ball's height), and rider
 * and ball bounce together in small hops. For the local rider the view banks into turns and sideways steering, leans
 * a little into the ride, and bobs with the bounce.
 * <p>
 * Driving (decision 115): like vanilla walking, the local player's own movement is worked out on their client, so the
 * ball's handling lives here, with every number from the server's config. It has momentum: forward accelerates up
 * to {@code maxSpeed} (sprint boosts it), back brakes and then rolls slowly backwards, letting go coasts. The ball
 * heads where the rider looks, but the faster it goes the slower it turns, so fast turns carve wide and slide; the
 * strafe keys carve harder. At speed it runs up walls for a moment and skims across water, and the view widens with
 * speed.
 */
public final class ScooterRide {
	public static final String VISUAL = "air.air_scooter";
	private static float roll, rollO, lean, leanO;
	private static boolean riding;
	private static double speed, heading;
	private static int wallTicks;
	private static float fovKick, fovKickO;

	private ScooterRide() {
	}

	public static float ballRadius() {
		return (float) BendingConfig.get().d("abilities.air.air_scooter.ballRadius");
	}

	/** Height of the bounce (blocks) at time {@code t} (ticks): small hops, the ball never quite touching down. */
	public static float bounce(float t) {
		return 0.07f * Math.abs(Mth.sin(t * 0.21f));
	}

	/** How far the rider's model is lifted (model pixels) so they stand on top of the ball. */
	public static float liftPixels(float t) {
		return (2f * ballRadius() + bounce(t)) * 16f;
	}

	/**
	 * Called right after the keyboard was read (KeyboardInputMixin), before the player moves: turns the keys into the
	 * ball's velocity and clears the walking input so vanilla adds nothing of its own.
	 */
	public static void drive(ClientInput input) {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer p = mc.player;
		if (p == null || p.input != input) return;
		if (Benders.publicState(p).visual(VISUAL) == 0 || LocalRestraint.restrained()) {
			riding = false;
			speed = 0;
			return;
		}
		ConfigTree.Section c = BendingConfig.get().section("abilities.air.air_scooter");
		Vec2 move = input.getMoveVector();
		Vec3 d = p.getDeltaMovement();
		if (!riding) {
			riding = true;
			heading = Math.toRadians(p.getYRot());
			speed = Math.sqrt(d.horizontalDistanceSqr());
			wallTicks = 0;
		}
		double top = c.d("maxSpeed");
		boolean boost = mc.options.keySprint.isDown() && move.y > 0.1f;
		double max = top * (boost ? c.d("boostMultiplier") : 1);
		if (move.y > 0.1f) {
			speed = speed < max ? Math.min(max, speed + c.d("acceleration") * (boost ? c.d("boostAcceleration") : 1)) : Math.max(max, speed * 0.97);
		} else if (move.y < -0.1f) {
			speed = Math.max(-c.d("reverseSpeed"), speed - c.d("braking"));
		} else {
			speed *= c.d("coastFriction");
			if (Math.abs(speed) < 0.005) speed = 0;
		}
		boolean grounded = p.onGround() || p.isInWater();
		// the faster the ball, the slower it turns towards the view: fast turns carve wide and slide
		double f = Math.min(1, Math.abs(speed) / top);
		double turn = Mth.lerp(f, c.d("turnRateSlow"), c.d("turnRateFast")) * (grounded ? 1 : c.d("airControl"));
		double diff = Mth.wrapDegrees(p.getYRot() - Math.toDegrees(heading));
		heading += Math.toRadians(Mth.clamp(diff, -turn, turn));
		heading -= Math.toRadians(move.x * c.d("carveRate") * (grounded ? 1 : c.d("airControl")));
		double vx = -Math.sin(heading) * speed;
		double vz = Math.cos(heading) * speed;
		double vy = d.y;
		if (p.horizontalCollision) {
			if (speed > c.d("wallRideMinSpeed") && wallTicks < c.i("wallRideTicks")) {
				// fast enough: the ball rolls up the wall for a moment
				vy = Math.max(vy, c.d("wallRideClimb"));
				wallTicks++;
			} else {
				speed *= c.d("bumpKeep");
			}
		} else if (p.onGround()) {
			wallTicks = 0;
		}
		// over water the ball bobs back up and skims along the surface
		if (p.isInWater()) vy = Math.max(vy, c.d("waterSkim"));
		p.setDeltaMovement(vx, vy, vz);
		((ClientInputAccess) input).avatarbending$setMoveVector(Vec2.ZERO);
	}

	/** Speed of the local rider's ball relative to its top speed (0 when not riding). */
	public static float speedFraction() {
		return riding ? (float) Math.min(1.5, Math.abs(speed) / BendingConfig.get().d("abilities.air.air_scooter.maxSpeed")) : 0f;
	}

	/** The rider's view widens with speed (CameraMixin). */
	public static float fov(float fov, float partialTick) {
		float k = Mth.lerp(partialTick, fovKickO, fovKick);
		return k > 0.001f ? fov * (1f + k) : fov;
	}

	/** Once per client tick: the bank and lean of the local rider's view ease towards where they are steering. */
	public static void tick(Minecraft mc) {
		rollO = roll;
		leanO = lean;
		fovKickO = fovKick;
		float targetKick = (float) (speedFraction() * BendingConfig.get().d("abilities.air.air_scooter.fovKick"));
		fovKick += (targetKick - fovKick) * 0.15f;
		LocalPlayer p = mc.player;
		float targetRoll = 0f;
		float targetLean = 0f;
		if (p != null && Benders.publicState(p).visual(VISUAL) != 0) {
			Vec2 move = p.input.getMoveVector();
			float turn = Mth.wrapDegrees(p.getYRot() - p.yRotO);
			// bank into turns and sideways steering, like leaning on a board, harder the faster it goes
			float sp = speedFraction();
			targetRoll = Mth.clamp((-move.x * 9f + turn * 0.9f) * (0.6f + sp), -22f, 22f);
			targetLean = 1.5f + sp * 3.5f;
		}
		roll += (targetRoll - roll) * 0.18f;
		lean += (targetLean - lean) * 0.12f;
	}

	/** Applied to the camera's view (see GameRendererMixin): the bank, the lean and the bounce. */
	public static void applyView(PoseStack pose, float partialTick) {
		float r = Mth.lerp(partialTick, rollO, roll);
		float l = Mth.lerp(partialTick, leanO, lean);
		if (Math.abs(r) > 0.01f) pose.rotateDegrees(Axis.ZP, r);
		if (Math.abs(l) > 0.01f) pose.rotateDegrees(Axis.XP, l);
		LocalPlayer p = Minecraft.getInstance().player;
		if (p != null && Benders.publicState(p).visual(VISUAL) != 0) {
			pose.translate(0f, -bounce(p.tickCount + partialTick) * 0.5f, 0f);
		}
	}
}
