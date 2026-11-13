package com.avatarbending.ability.koizilla;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.sound.BendingSounds;

/**
 * The Koizilla's third move (decision 126): Koizilla's Domain. A cutscene plays on the player's own screen: the giant
 * raises its hands, and as they come up ({@code castTicks}) walls of glowing water rise in a ring round it
 * ({@link Domains}: 200 blocks out, 150 high). The giant stands rooted while it casts. The move itself is over when the
 * hands come down; the walls stay for their own time. A minute's cooldown, from the cast.
 */
final class KoizillaDomain extends ActiveAbility {
	private KoizillaEntity body;
	private boolean raised;

	KoizillaDomain(Bender bender) {
		super(bender, Abilities.KOI_DOMAIN);
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		ConfigTree.Section c = cfg();
		body.act(KoizillaEntity.DOMAIN, KoizillaEntity.BOTH, body.position());
		ServerPlayer p = bender.player();
		if (p != null && !harmless()) {
			// shot round the giant's chest, facing the way the giant faces
			double yaw = Math.toRadians(body.getYRot());
			Cinematics.cutscene(p, "koizilla_domain", c.i("cutsceneTicks"), body.position(), new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)));
		}
		BendingSounds.play(entity(), "koizilla.domain_cast", 3f);
		startCooldown();
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (body == null || body.isRemoved()) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		if (!raised && age >= c.i("castTicks")) {
			raised = true;
			ServerLevel level = level();
			Vec3 foot = new Vec3(body.getX(), body.swimming() ? body.waterY() : body.baseY(1f), body.getZ());
			ServerPlayer p = bender.player();
			if (p != null && !harmless()) Domains.open(level, p, foot);
			BendingSounds.play(level, foot, "koizilla.domain_rise", 5f);
			Cinematics.shake(level, foot, c.d("radius") + 60, 0.7f, c.i("riseTicks"));
			fired(true);
		}
		if (age >= c.i("castTicks") + c.i("holdTicks")) finish(EndReason.FINISHED);
	}
}
