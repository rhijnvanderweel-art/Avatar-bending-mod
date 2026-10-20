package com.avatarbending.client.air;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec2;

import com.avatarbending.bender.Benders;
import com.avatarbending.config.BendingConfig;

/**
 * Riding the Air Scooter: the rider stands on top of the ball (the model is lifted by the ball's height), and rider
 * and ball bounce together in small hops. For the local rider the view banks into turns and sideways steering, leans
 * a little into the ride, and bobs with the bounce.
 */
public final class ScooterRide {
	public static final String VISUAL = "air.air_scooter";
	private static float roll, rollO, lean, leanO;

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

	/** Once per client tick: the bank and lean of the local rider's view ease towards where they are steering. */
	public static void tick(Minecraft mc) {
		rollO = roll;
		leanO = lean;
		LocalPlayer p = mc.player;
		float targetRoll = 0f;
		float targetLean = 0f;
		if (p != null && Benders.publicState(p).visual(VISUAL) != 0) {
			Vec2 move = p.input.getMoveVector();
			float turn = Mth.wrapDegrees(p.getYRot() - p.yRotO);
			// bank into turns and sideways steering, like leaning on a board
			targetRoll = Mth.clamp(-move.x * 9f + turn * 0.9f, -16f, 16f);
			targetLean = move.y > 0 ? 2.5f : move.y < 0 ? -1.5f : 0f;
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
