package com.avatarbending.ability.elite;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.AABB;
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
 * Elite air 2, Hand Cannon (tap): the bender looks at a creature ({@code range}) and is behind it in a gust, their
 * palm on its back; the target cannot move. A small blast of enormous force leaves the palm and the wind bursts out of
 * the target's chest. Both see it as a cutscene ({@code cutscene/elite_hand_cannon.json}, 96 ticks since decision
 * 120: the arrival, the palm laid on, a slow-motion close-up while the wind gathers under it, the blast into the back
 * with the first silhouette impact frames, then the wind out of the chest seen from the front with the second, then the
 * target thrown away) and nobody else can hurt either until it ends. It does {@code damage} through every defense when
 * the wind leaves the chest, then the bender is burned out for {@code burnOutTicks} and slowed.
 */
final class HandCannon extends EliteAbility {
	private LivingEntity target;
	private boolean blasted;

	HandCannon(Bender bender) {
		super(bender, Abilities.ELITE_HAND_CANNON);
	}

	/** Start check: a creature in the crosshair. */
	static String check(Bender b) {
		return com.avatarbending.ability.Aim.entity(b.entity(), com.avatarbending.config.BendingConfig.get().d("abilities.air.elite_hand_cannon.range"),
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
		// behind the target, facing its back
		Vec3 back = target.getLookAngle();
		back = new Vec3(back.x, 0, back.z);
		if (back.lengthSqr() < 1e-4) back = target.position().subtract(entity().position()).multiply(1, 0, 1);
		back = back.normalize();
		Vec3 spot = target.position().subtract(back.scale(c.d("behind")));
		AABB box = entity().getDimensions(entity().getPose()).makeBoundingBox(spot);
		if (!level().noCollision(entity(), box)) {
			back = target.position().subtract(entity().position()).multiply(1, 0, 1).normalize();
			spot = target.position().subtract(back.scale(c.d("behind")));
		}
		float yaw = (float) Math.toDegrees(Math.atan2(-back.x, back.z));
		Fx.send(level(), "elite.gust_step", entity().position().add(0, 1, 0), spot.subtract(entity().position()), 1f, 0xE8F4FF);
		if (!harmless()) {
			if (entity() instanceof ServerPlayer p) p.teleport(new TeleportTransition(level(), spot, Vec3.ZERO, yaw, 0f, TeleportTransition.DO_NOTHING));
			else entity().snapTo(spot.x, spot.y, spot.z, yaw, 0f);
			EliteEntry.hold(entity(), true);
			EliteEntry.hold(target, true);
			target.setDeltaMovement(Vec3.ZERO);
		}
		sharedCutscene("elite_hand_cannon", c.i("cutsceneTicks"), target, spot, back);
		playAnim("elite/air_hand_cannon");
		BendingSounds.play(level(), spot, "elite.gust_step", 1f);
	}

	/**
	 * The cutscene's beats (decision 120): the palm is laid on the back and the wind gathers under it through the slow
	 * motion ({@code palm}); the blast goes into the back with the first impact frames ({@code blast}); a moment later the
	 * wind bursts out of the chest with the second, and that is when the blow lands ({@code exit}).
	 */
	@Override
	protected void onEvent(String event) {
		if (target == null) return;
		ConfigTree.Section c = cfg();
		Vec3 dir = target.position().subtract(entity().position()).multiply(1, 0, 1);
		dir = dir.lengthSqr() < 1e-4 ? lookFlat() : dir.normalize();
		Vec3 chest = target.position().add(0, target.getBbHeight() * 0.6, 0);
		Vec3 back = chest.subtract(dir.scale(target.getBbWidth() * 0.5 + 0.05));
		switch (event) {
			case "palm" -> {
				Fx.sendSeeded(level(), "elite.palm_charge", back, dir, c.i("chargeTicks"), 0xFFFFFF, entity().getId(), 96);
				BendingSounds.play(level(), back, "elite.palm_charge", 1.4f);
				BendingSounds.play(level(), back, "elite.slowmo", 1.6f);
			}
			case "blast" -> {
				Fx.sendSeeded(level(), "elite.palm_blast", back, dir, 1.5f, 0xFFFFFF, entity().getId(), 96);
				BendingSounds.play(level(), back, "elite.hand_cannon", 2.2f);
				shake(chest, 32, c.f("shake") * 0.7f, 10);
				silhouette(target, c.i("impactFrames"));
			}
			case "exit" -> {
				if (blasted) return;
				blasted = true;
				Fx.sendSeeded(level(), "elite.chest_burst", chest.add(dir.scale(target.getBbWidth() * 0.5)), dir, (float) c.d("blastLength"),
						0xFFFFFF, entity().getId(), 96);
				BendingSounds.play(level(), chest, "elite.chest_burst", 2.4f);
				shake(chest, 40, c.f("shake"), 18);
				silhouette(target, c.i("exitFrames"));
				// the cutscene's own blow lands; everyone else still cannot touch the target
				int left = CutsceneGuard.left(target);
				CutsceneGuard.release(target);
				EliteEntry.hold(target, false);
				float dealt = harmless() ? 0 : BendingDamage.pierce(bender, target, def, BendingDamage.Kind.AIR, c.f("damage"));
				if (dealt > 0) BendingDamage.knockback(bender, target, dir, c.d("knockback"), c.d("knockbackUp"));
				if (left > 0 && target.isAlive()) CutsceneGuard.protect(target, left);
				fired(dealt > 0);
				startCooldown();
			}
			default -> {
			}
		}
	}

	@Override
	protected void onTick() {
		if (target == null) return;
		if (!blasted && !harmless()) target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
		if (blasted && age > cfg().i("cutsceneTicks") || age > cfg().i("cutsceneTicks") + 40) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		EliteEntry.hold(entity(), false);
		if (target != null) EliteEntry.hold(target, false);
		if (blasted) {
			ConfigTree.Section c = cfg();
			exhaust(c.i("burnOutTicks"), c.i("slowTicks"), c.i("slowLevel"));
		}
	}
}
