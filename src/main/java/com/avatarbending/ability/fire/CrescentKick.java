package com.avatarbending.ability.fire;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;

/**
 * Fire 3 (tap): a spinning kick with a burning foot sends a horizontal crescent of fire at waist height. It cuts a slot
 * through soft blocks on its way (up to {@code maxBlocksCut}), lights wood and stops at hard blocks.
 */
final class CrescentKick extends ActiveAbility {
	CrescentKick(Bender bender) {
		super(bender, Abilities.CRESCENT_KICK);
	}

	@Override
	protected void onStart() {
		playAnim("fire/crescent_kick");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		Vec3 l = look();
		Vec3 dir = new Vec3(l.x, Mth.clamp(l.y, -0.3, 0.3), l.z).normalize();
		Vec3 pos = entity().position().add(0, entity().getBbHeight() * 0.5, 0).add(lookFlat().scale(0.7));
		float roll = (level().getRandom().nextFloat() - 0.5f) * 14f;
		FireProjectile p = FireProjectile.spawn(bender, def, harmless(), FireProjectile.CRESCENT, pos, dir, c.d("speed"), c.f("width"),
				c.f("damage"), c.f("igniteSeconds"), c.f("knockback"), c.f("knockbackUp"), c.d("range"), roll);
		if (c.b("cutsBlocks")) p.cutting(c.i("maxBlocksCut"), 0, FireCombat.hardnessLimit(c));
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
