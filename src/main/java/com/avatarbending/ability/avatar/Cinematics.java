package com.avatarbending.ability.avatar;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * The big-screen side of the Avatar State moves (decision 109), sent as effect bursts the client turns into camera
 * work: a cutscene on one player's screen ({@code cutscene.<id>}; the camera flies a scripted path around them while
 * nobody else sees anything special), a screen shake for everyone around a point ({@code avatar.shake}) and impact
 * frames ({@code avatar.impact_frame}: a few frames of stark black and white, as in anime when a huge blow lands).
 * Whoever watches a cutscene cannot be hurt until it ends (decision 118).
 */
public final class Cinematics {
	private Cinematics() {
	}

	/**
	 * A cutscene of {@code ticks} on {@code player}'s screen, around where they stand and look now. They cannot be hurt
	 * until it ends ({@link CutsceneGuard}, decision 118).
	 */
	public static void cutscene(ServerPlayer player, String id, int ticks) {
		cutscene(player, id, ticks, player.position(), player.getLookAngle());
	}

	/** A cutscene of {@code ticks} on {@code player}'s screen, shot around {@code at} facing {@code look}. */
	public static void cutscene(ServerPlayer player, String id, int ticks, Vec3 at, Vec3 look) {
		CutsceneGuard.protect(player, ticks);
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

	/**
	 * An earthquake after a giant impact (decision 115): a violent shake for everyone within {@code radius}, then
	 * {@code aftershocks} more, each {@code gap} ticks apart and weaker, with a deep rumble, so the ground keeps heaving
	 * as if it were coming apart. The section {@code c} holds {@code quakeStrength}, {@code quakeTicks},
	 * {@code aftershocks} and {@code aftershockGap}.
	 */
	public static void quake(ServerLevel level, Vec3 pos, double radius, com.avatarbending.config.ConfigTree.Section c) {
		float strength = c.f("quakeStrength");
		shake(level, pos, radius, strength, c.i("quakeTicks"));
		int shocks = c.i("aftershocks");
		for (int k = 1; k <= shocks; k++) {
			float s = strength * (1f - (float) k / (shocks + 1)) * 0.8f;
			com.avatarbending.world.Scheduler.later(k * c.i("aftershockGap"), () -> {
				shake(level, pos, radius, s, c.i("aftershockGap") + 10);
				com.avatarbending.sound.BendingSounds.play(level, pos, "avatar.quake_rumble", Math.max(0.4f, s / strength) * 2f);
			});
		}
	}

	/** Impact frames for everyone within {@code radius} who can see the point: {@code frames} flashes of black and white. */
	public static void impactFrame(ServerLevel level, Vec3 pos, double radius, int frames) {
		ServerNet.sendAround(level, pos, radius, new Payloads.Fx("avatar.impact_frame", pos.x, pos.y, pos.z, (float) radius, frames, 0,
				1f, 0, level.getRandom().nextInt()));
	}
}
