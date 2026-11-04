package com.avatarbending.ability.elite;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite fire 1, Fire Geyser (tap, short cooldown): the bender points at the ground where they look ({@code range}); it
 * cracks and glows for {@code rumbleTicks}, then a geyser of fire roars out of it, {@code height} blocks high, for
 * {@code eruptTicks}. Whoever stands in it ({@code radius}) is burned and thrown up, every {@code hitEvery} ticks.
 */
final class FireGeyser extends EliteAbility {
	private Vec3 at;
	private int placedAt = -1;
	private boolean anyHit;
	private final Set<UUID> launched = new HashSet<>();

	FireGeyser(Bender bender) {
		super(bender, Abilities.ELITE_FIRE_GEYSER);
	}

	@Override
	protected void onStart() {
		playAnim("elite/fire_geyser");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || placedAt >= 0) return;
		ConfigTree.Section c = cfg();
		at = aimedGround(c.d("range"));
		placedAt = age;
		int color = bender.blueFire() ? 0x3F8CF0 : 0xFF7A1A;
		Fx.send(level(), "elite.fire_geyser", at, new Vec3(c.i("rumbleTicks"), c.i("eruptTicks"), 0), (float) c.d("height"), color);
		BendingSounds.play(level(), at, "elite.geyser_rumble", 1.2f);
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (placedAt < 0) {
			if (age > 40) finish(EndReason.FINISHED);
			return;
		}
		ConfigTree.Section c = cfg();
		int t = age - placedAt - c.i("rumbleTicks");
		if (t == 0) {
			BendingSounds.play(level(), at, "elite.geyser_erupt", 2.6f);
			shake(at, 28, c.f("shake"), 16);
		}
		if (t > c.i("eruptTicks")) {
			fired(anyHit);
			finish(EndReason.FINISHED);
			return;
		}
		if (t < 0 || t % Math.max(1, c.i("hitEvery")) != 0) return;
		double r = c.d("radius");
		AABB column = new AABB(at.x - r, at.y - 0.5, at.z - r, at.x + r, at.y + c.d("height"), at.z + r);
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, column, e -> e != entity() && e.isAlive())) {
			if (Math.hypot(e.getX() - at.x, e.getZ() - at.z) > r) continue;
			float dealt = hit(e, BendingDamage.Kind.FIRE, c.f("damage"), e.position().subtract(at), 0.15,
					launched.add(e.getUUID()) ? c.d("launch") : 0.2);
			if (dealt > 0 && !harmless()) e.igniteForSeconds(c.f("igniteSeconds"));
			anyHit |= dealt > 0;
		}
	}
}
