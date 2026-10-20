package com.avatarbending.net;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.config.BendingConfig;

/** Sends a client effect burst (see Payloads.Fx) to every player near a position. */
public final class Fx {
	private Fx() {
	}

	public static void send(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color) {
		Payloads.Fx fx = new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z, scale, color,
				level.getRandom().nextInt());
		ServerNet.sendAround(level, pos, BendingConfig.get().d("sound.fxRange"), fx);
	}

	/** Like {@link #send}, and also to {@code alsoTo} if that player is too far away (the caster of a long-range move). */
	public static void sendAlsoTo(ServerLevel level, net.minecraft.server.level.ServerPlayer alsoTo, String id, Vec3 pos, Vec3 dir,
			float scale, int color) {
		Payloads.Fx fx = new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z, scale, color,
				level.getRandom().nextInt());
		double range = BendingConfig.get().d("sound.fxRange");
		ServerNet.sendAround(level, pos, range, fx);
		if (alsoTo != null && alsoTo.level() == level && alsoTo.position().distanceToSqr(pos) > range * range) ServerNet.send(alsoTo, fx);
	}

	public static void send(ServerLevel level, String id, Vec3 pos, float scale) {
		send(level, id, pos, Vec3.ZERO, scale, 0xFFFFFF);
	}
}
