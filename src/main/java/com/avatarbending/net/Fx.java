package com.avatarbending.net;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Bender;
import com.avatarbending.config.BendingConfig;

/**
 * Sends a client effect burst (see Payloads.Fx) to every player near a position. While a bender in the Avatar State
 * is bending (abilities and their effect entities set {@link #source}), every burst gets a second one on top: the
 * light-blue "avatar.boost" flare, so all of their effects look bigger and brighter.
 */
public final class Fx {
	/** The bender whose ability or effect entity is running right now (server thread only). */
	private static Bender source;

	private Fx() {
	}

	/** Sets the bender effects belong to and returns the previous one, to put back with the same method afterwards. */
	public static Bender swapSource(Bender bender) {
		Bender previous = source;
		source = bender;
		return previous;
	}

	public static void send(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color) {
		Payloads.Fx fx = new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z, scale, color,
				level.getRandom().nextInt());
		ServerNet.sendAround(level, pos, BendingConfig.get().d("sound.fxRange"), fx);
		boost(level, id, pos, dir, scale);
	}

	private static void boost(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale) {
		if (source == null || id.startsWith("avatar.") || !source.inAvatarState()) return;
		Payloads.Fx fx = new Payloads.Fx("avatar.boost", pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z,
				Math.max(0.5f, Math.min(4f, scale)), 0x7FD4FF, level.getRandom().nextInt());
		ServerNet.sendAround(level, pos, BendingConfig.get().d("sound.fxRange"), fx);
	}

	/** Like {@link #send}, and also to {@code alsoTo} if that player is too far away (the caster of a long-range move). */
	public static void sendAlsoTo(ServerLevel level, net.minecraft.server.level.ServerPlayer alsoTo, String id, Vec3 pos, Vec3 dir,
			float scale, int color) {
		Payloads.Fx fx = new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z, scale, color,
				level.getRandom().nextInt());
		double range = BendingConfig.get().d("sound.fxRange");
		ServerNet.sendAround(level, pos, range, fx);
		boost(level, id, pos, dir, scale);
		if (alsoTo != null && alsoTo.level() == level && alsoTo.position().distanceToSqr(pos) > range * range) ServerNet.send(alsoTo, fx);
	}

	/** A burst for one player only (their own HUD or screen effects). */
	public static void sendTo(net.minecraft.server.level.ServerPlayer player, String id, Vec3 pos, Vec3 dir, float scale, int color) {
		ServerNet.send(player, new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z, scale, color,
				player.getRandom().nextInt()));
	}

	/**
	 * A burst to everyone within {@code range} that carries a number of its own in the seed field (an entity id, a
	 * count): the elite moves send their bender and target this way (decision 119).
	 */
	public static void sendSeeded(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color, int seed, double range) {
		ServerNet.sendAround(level, pos, range, new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x, (float) dir.y, (float) dir.z,
				scale, color, seed));
	}

	public static void send(ServerLevel level, String id, Vec3 pos, float scale) {
		send(level, id, pos, Vec3.ZERO, scale, 0xFFFFFF);
	}
}
