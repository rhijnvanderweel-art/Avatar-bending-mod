package com.avatarbending.ability.fire;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;

/**
 * Fire 5 (tap): the arm slashes from low to high and a five-block wall of fire runs along the ground in front. It leans
 * a little to one side and sways, carving a thin, crooked cut into the terrain like a knife (no explosion), cutting
 * soft blocks in its way, hurting and burning entities and lighting wood.
 */
final class RisingSlash extends ActiveAbility {
	RisingSlash(Bender bender) {
		super(bender, Abilities.RISING_SLASH);
	}

	@Override
	protected void onStart() {
		playAnim("fire/rising_slash");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		Vec3 dir = lookFlat();
		Vec3 pos = entity().position().add(dir.scale(1.2));
		float lean = c.f("leanDegrees") * (0.6f + 0.4f * level().getRandom().nextFloat()) * (level().getRandom().nextBoolean() ? 1 : -1);
		FireProjectile p = FireProjectile.spawn(bender, def, harmless(), FireProjectile.RISING, pos, dir, c.d("speed"), c.f("height"),
				c.f("damage"), c.f("igniteSeconds"), c.f("knockback"), c.f("knockbackUp"), c.d("range"), lean);
		if (c.b("cutsBlocks")) p.cutting(c.i("maxBlocksCut"), c.i("cutDepth"), FireCombat.hardnessLimit(c));
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}
}
