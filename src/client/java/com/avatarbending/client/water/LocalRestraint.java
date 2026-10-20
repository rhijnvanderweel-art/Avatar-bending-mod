package com.avatarbending.client.water;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec2;

import com.avatarbending.bender.Benders;
import com.avatarbending.client.mixin.ClientInputAccess;
import com.avatarbending.net.Payloads;

/**
 * The local player's own body when someone else holds it. Frozen by Deep Freeze: no movement, no turning, no attacking
 * or using items (the server enforces the same). Controlled by Puppet Master: the bloodbender's keys (sent every tick)
 * replace the player's own, the body faces where the bloodbender looks, and the player cannot turn or act. If the
 * bloodbender's packets stop, control lapses after a few ticks.
 */
public final class LocalRestraint {
	private static final int PUPPET_TIMEOUT_TICKS = 6;
	private static boolean puppeted;
	private static float puppetYaw;
	private static int puppetKeys;
	private static int sincePacket;

	private LocalRestraint() {
	}

	public static void onPuppet(Payloads.Puppet p) {
		puppeted = p.active();
		puppetYaw = p.yaw();
		puppetKeys = p.keys();
		sincePacket = 0;
	}

	/** Frozen solid (the local player's own visual flag, synced by the server). */
	public static boolean frozen() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && Benders.publicState(p).visual("water.frozen") != 0;
	}

	public static boolean puppeted() {
		return puppeted;
	}

	/** True while the player may not attack, use items or turn their head. */
	public static boolean restrained() {
		return frozen() || puppeted;
	}

	/** Once per client tick: expire stale control and turn the body the way the bloodbender looks. */
	public static void tick(Minecraft mc) {
		if (puppeted && ++sincePacket > PUPPET_TIMEOUT_TICKS) puppeted = false;
		LocalPlayer p = mc.player;
		if (p == null) {
			puppeted = false;
			return;
		}
		if (puppeted && !frozen()) {
			p.setYRot(puppetYaw);
			p.setYHeadRot(puppetYaw);
			p.setYBodyRot(puppetYaw);
		}
	}

	/**
	 * The local player is controlling a puppet (their own Puppet Master visual flag holds the target's id): their keys
	 * still go to the server, which walks the puppet with them, but their own body does not move (not even swimming
	 * or flying, which the server's speed modifier cannot stop).
	 */
	public static boolean controlling() {
		LocalPlayer p = Minecraft.getInstance().player;
		return p != null && Benders.publicState(p).visual("blood.puppet_master") > 0;
	}

	/** After the keyboard was read: replace the movement keys (see KeyboardInputMixin). */
	public static void adjust(ClientInput input) {
		if (controlling() && !frozen() && !puppeted) {
			((ClientInputAccess) input).avatarbending$setMoveVector(Vec2.ZERO);
			return;
		}
		if (frozen()) {
			input.keyPresses = Input.EMPTY;
			((ClientInputAccess) input).avatarbending$setMoveVector(Vec2.ZERO);
		} else if (puppeted) {
			boolean f = (puppetKeys & Payloads.Puppet.FORWARD) != 0;
			boolean b = (puppetKeys & Payloads.Puppet.BACK) != 0;
			boolean l = (puppetKeys & Payloads.Puppet.LEFT) != 0;
			boolean r = (puppetKeys & Payloads.Puppet.RIGHT) != 0;
			boolean j = (puppetKeys & Payloads.Puppet.JUMP) != 0;
			input.keyPresses = new Input(f, b, l, r, j, false, false);
			float fwd = (f ? 1f : 0f) - (b ? 1f : 0f);
			float side = (l ? 1f : 0f) - (r ? 1f : 0f);
			Vec2 v = new Vec2(side, fwd);
			float len = (float) Math.sqrt(side * side + fwd * fwd);
			((ClientInputAccess) input).avatarbending$setMoveVector(len > 1f ? new Vec2(side / len, fwd / len) : v);
		}
	}
}
