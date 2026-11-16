package com.avatarbending.ability.fire;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;

/** Fire 1 (tap, base slot): a fireball punched out of alternating fists on the animation's release frame. */
final class Fireball extends ActiveAbility {
	private static final Map<UUID, Boolean> LEFT_NEXT = new HashMap<>();
	private boolean left;

	Fireball(Bender bender) {
		super(bender, Abilities.FIREBALL);
	}

	/** A bender that is gone (logged out, despawned) no longer needs its next fist remembered. */
	static void forget(UUID id) {
		LEFT_NEXT.remove(id);
	}

	@Override
	protected void onStart() {
		UUID id = entity().getUUID();
		left = LEFT_NEXT.getOrDefault(id, false);
		LEFT_NEXT.put(id, !left);
		playAnim(left ? "fire/fireball_l" : "fire/fireball_r");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		Vec3 right = look().cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1e-4 ? Vec3.ZERO : right.normalize();
		Vec3 pos = handPos(0.8).add(right.scale(left ? -0.32 : 0.32));
		FireProjectile.spawn(bender, def, harmless(), FireProjectile.FIREBALL, pos, look(), c.d("speed"), c.f("radius") * 2,
				c.f("damage"), c.f("igniteSeconds"), c.f("knockback"), c.f("knockbackUp"), c.d("range"), 0f);
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
