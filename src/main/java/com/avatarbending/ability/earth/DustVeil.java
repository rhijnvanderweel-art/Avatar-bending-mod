package com.avatarbending.ability.earth;

import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.DustCloud;

/**
 * Earth 6 (toggle): a stamp and a sweep of both arms kick up a big dust cloud around the bender. Everyone else inside
 * sees no further than {@code visibility} blocks and loses their name tag; the bender sees through it, with an
 * outline around everyone inside (all client side, from the synced cloud entity). Toggled off, the bender pulls the
 * cloud apart.
 */
final class DustVeil extends ActiveAbility {
	private DustCloud cloud;

	DustVeil(Bender bender) {
		super(bender, Abilities.DUST_VEIL);
	}

	@Override
	protected void onStart() {
		playAnim("earth/dust_veil_on");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || cloud != null) return;
		ConfigTree.Section c = cfg();
		cloud = DustCloud.spawn(bender, def, entity().position(), c.f("radius"), c.f("height"), c.f("visibility"), c.i("maxTicks"));
		setVisual(1);
		fired(false);
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (cloud != null && c.b("followsBender")) cloud.moveTo(entity().position());
		if (cloud != null && cloud.isRemoved()) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("upper");
		playAnim("earth/dust_veil_off");
		if (cloud != null && !cloud.isRemoved()) {
			cloud.disperse();
			cue("earth.dust_off");
		}
		startCooldown();
	}
}
