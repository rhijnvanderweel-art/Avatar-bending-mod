package com.avatarbending.combat;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Benders;

/**
 * Holds an entity still in the air: Sky Tempest's hover, a target frozen mid-jump by Deep Freeze. Players get
 * temporary flight with zero flying speed (they move client-side, so this is what keeps them up without the server
 * kicking them for flying); everything else simply loses gravity. Several holds on one entity stack; the original
 * state comes back when the last one ends, and on the next join if the server stopped in between.
 */
public final class Hover {
	/** Saved with the player while a hover holds them: 1 = flight was granted, 2 = only the flying speed was changed. */
	private static final String FLAG = "hover_flight";
	private static final String OLD_FLAG = "sky_tempest_flight";

	private static final class Hold {
		int count;
		boolean grantedMayfly;
		float flySpeed;
		boolean hadNoGravity;
	}

	private static final Map<UUID, Hold> HOLDS = new HashMap<>();

	private Hover() {
	}

	public static void start(LivingEntity e) {
		Hold h = HOLDS.get(e.getUUID());
		if (h != null) {
			h.count++;
			return;
		}
		h = new Hold();
		h.count = 1;
		if (e instanceof ServerPlayer p) {
			var abilities = p.getAbilities();
			if (!abilities.mayfly) {
				abilities.mayfly = true;
				h.grantedMayfly = true;
			}
			Benders.data(p).setStat(FLAG, h.grantedMayfly ? 1 : 2);
			h.flySpeed = abilities.getFlyingSpeed();
			abilities.flying = true;
			abilities.setFlyingSpeed(0f);
			p.onUpdateAbilities();
		} else {
			h.hadNoGravity = e.isNoGravity();
			e.setNoGravity(true);
		}
		HOLDS.put(e.getUUID(), h);
	}

	public static void stop(LivingEntity e) {
		Hold h = HOLDS.get(e.getUUID());
		if (h == null || --h.count > 0) return;
		HOLDS.remove(e.getUUID());
		if (e instanceof ServerPlayer p) {
			restore(p, h.grantedMayfly, h.flySpeed);
		} else {
			e.setNoGravity(h.hadNoGravity);
		}
	}

	public static boolean hovering(LivingEntity e) {
		return HOLDS.containsKey(e.getUUID());
	}

	/** True if a hovering player turned their flight off themselves (double jump). */
	public static boolean droppedOut(LivingEntity e) {
		Hold h = HOLDS.get(e.getUUID());
		return h != null && h.grantedMayfly && e instanceof ServerPlayer p && !p.getAbilities().flying;
	}

	private static void restore(ServerPlayer p, boolean removeMayfly, float flySpeed) {
		var abilities = p.getAbilities();
		if (removeMayfly && !p.isCreative() && !p.isSpectator()) {
			abilities.mayfly = false;
			abilities.flying = false;
		}
		abilities.setFlyingSpeed(flySpeed > 0 ? flySpeed : 0.05f);
		p.onUpdateAbilities();
		Benders.data(p).setStat(FLAG, 0);
		Benders.data(p).setStat(OLD_FLAG, 0);
	}

	/** On join: undo a hover left over from a server stop (also the flag of older versions of Sky Tempest). */
	public static void repair(ServerPlayer p) {
		HOLDS.remove(p.getUUID());
		int flag = (int) Benders.data(p).stat(FLAG);
		if (flag > 0 || Benders.data(p).stat(OLD_FLAG) > 0) restore(p, flag != 2, 0.05f);
	}

	public static void forget(UUID id) {
		HOLDS.remove(id);
	}
}
