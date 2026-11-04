package com.avatarbending.ability.elite;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite air 4, Undertow Strike (tap): the bender looks at a creature ({@code range}) and rips it towards them with
 * the wind, very fast ({@code pullTicks}); as it arrives, they punch it with all of its own speed behind the blow. Both
 * see it as a cutscene ({@code cutscene/elite_undertow.json}) and nobody else can hurt either meanwhile; the punch
 * lands with a screen shake and silhouette impact frames. Less damage than Hand Cannon, and a shorter burn-out.
 */
final class UndertowStrike extends EliteAbility {
	private LivingEntity target;
	private Vec3 start;
	private int pullFrom = -1;
	private boolean punched;

	UndertowStrike(Bender bender) {
		super(bender, Abilities.ELITE_UNDERTOW_STRIKE);
	}

	static String check(Bender b) {
		return com.avatarbending.ability.Aim.entity(b.entity(), com.avatarbending.config.BendingConfig.get().d("abilities.air.elite_undertow_strike.range"),
				6, e -> e.isAlive()) == null ? "no_target" : null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		target = aimedEntity(c.d("range"), 6);
		if (target == null) {
			finish(EndReason.FINISHED);
			return;
		}
		Vec3 to = target.position().subtract(entity().position()).multiply(1, 0, 1);
		Vec3 look = to.lengthSqr() < 1e-4 ? lookFlat() : to.normalize();
		if (!harmless()) {
			EliteEntry.hold(entity(), true);
			EliteEntry.hold(target, true);
		}
		sharedCutscene("elite_undertow", c.i("cutsceneTicks"), target, entity().position(), look);
		playAnim("elite/air_undertow");
	}

	@Override
	protected void onEvent(String event) {
		if (target == null) return;
		if (event.equals("pull") && pullFrom < 0) {
			pullFrom = age;
			start = target.position();
			BendingSounds.play(level(), target.position(), "elite.undertow_pull", 1.4f);
			Fx.sendSeeded(level(), "elite.undertow_pull", entity().position().add(0, 1.2, 0), start.subtract(entity().position()),
					cfg().i("pullTicks"), 0xE8F4FF, target.getId(), 96);
		} else if (event.equals("punch") && !punched) {
			punch();
		}
	}

	@Override
	protected void onTick() {
		if (target == null) return;
		ConfigTree.Section c = cfg();
		if (pullFrom >= 0 && !punched && !harmless()) {
			// rushed in along the line to a step in front of the bender, faster and faster
			float f = Math.min(1f, (age - pullFrom) / (float) Math.max(1, c.i("pullTicks")));
			f = f * f;
			Vec3 front = entity().position().add(lookFlat().scale(c.d("strikeDistance")));
			Vec3 at = start.add(front.subtract(start).scale(f)).add(0, Math.sin(f * Math.PI) * 0.8, 0);
			if (target instanceof ServerPlayer tp) tp.teleportTo(at.x, at.y, at.z);
			else target.snapTo(at.x, at.y, at.z, target.getYRot(), target.getXRot());
			target.setDeltaMovement(Vec3.ZERO);
			target.resetFallDistance();
		}
		if (punched && age > c.i("cutsceneTicks") || age > c.i("cutsceneTicks") + 40) finish(EndReason.FINISHED);
	}

	private void punch() {
		punched = true;
		ConfigTree.Section c = cfg();
		Vec3 dir = target.position().subtract(entity().position()).multiply(1, 0, 1);
		dir = dir.lengthSqr() < 1e-4 ? lookFlat() : dir.normalize();
		Vec3 at = target.position().add(0, target.getBbHeight() * 0.55, 0);
		Fx.sendSeeded(level(), "elite.undertow_punch", at, dir, 1f, 0xFFFFFF, entity().getId(), 96);
		BendingSounds.play(level(), at, "elite.undertow_punch", 1.8f);
		shake(at, 32, c.f("shake"), 16);
		silhouette(target, c.i("impactFrames"));
		int left = CutsceneGuard.left(target);
		CutsceneGuard.release(target);
		EliteEntry.hold(target, false);
		float dealt = harmless() ? 0 : BendingDamage.pierce(bender, target, def, BendingDamage.Kind.AIR, c.f("damage"));
		if (dealt > 0) BendingDamage.knockback(bender, target, dir, c.d("knockback"), c.d("knockbackUp"));
		if (left > 0 && target.isAlive()) CutsceneGuard.protect(target, left);
		fired(dealt > 0);
		startCooldown();
	}

	@Override
	protected void onEnd(EndReason reason) {
		EliteEntry.hold(entity(), false);
		if (target != null) EliteEntry.hold(target, false);
		if (punched) {
			ConfigTree.Section c = cfg();
			exhaust(c.i("burnOutTicks"), c.i("slowTicks"), c.i("slowLevel"));
		}
	}
}
