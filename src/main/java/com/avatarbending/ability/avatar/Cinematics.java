package com.avatarbending.ability.avatar;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * The big-screen side of the Avatar State moves (decision 109), sent as effect bursts the client turns into camera
 * work: a cutscene on one player's screen ({@code cutscene.<id>}; the camera flies a scripted path around them while
 * nobody else sees anything special), a screen shake for everyone around a point ({@code avatar.shake}) and impact
 * frames ({@code avatar.impact_frame}: a few frames of stark black and white, as in anime when a huge blow lands).
 */
public final class Cinematics {
	private Cinematics() {
	}

	/** A cutscene of {@code ticks} on {@code player}'s screen, around where they stand and look now. */
	public static void cutscene(ServerPlayer player, String id, int ticks) {
		Vec3 at = player.position();
		Vec3 look = player.getLookAngle();
		ServerNet.send(player, new Payloads.Fx("cutscene." + id, at.x, at.y, at.z, (float) look.x, (float) look.y, (float) look.z,
				ticks, 0, player.getRandom().nextInt()));
	}

	/**
	 * Shakes the screen of everyone within {@code radius}: {@code strength} at the centre (1 = a strong shake), fading
	 * with distance, for {@code ticks}.
	 */
	public static void shake(ServerLevel level, Vec3 pos, double radius, float strength, int ticks) {
		ServerNet.sendAround(level, pos, radius, new Payloads.Fx("avatar.shake", pos.x, pos.y, pos.z, (float) radius, ticks, 0,
				strength, 0, level.getRandom().nextInt()));
	}

	/** Impact frames for everyone within {@code radius} who can see the point: {@code frames} flashes of black and white. */
	public static void impactFrame(ServerLevel level, Vec3 pos, double radius, int frames) {
		ServerNet.sendAround(level, pos, radius, new Payloads.Fx("avatar.impact_frame", pos.x, pos.y, pos.z, (float) radius, frames, 0,
				1f, 0, level.getRandom().nextInt()));
	}
}
