package com.avatarbending.ability.lightning;

import java.util.Comparator;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.fire.FireCombat;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.TempBlocks;
import com.avatarbending.world.TempLights;

/**
 * A lightning bolt: instant, along a line from the fingertips to the first creature or block. Nothing blocks it
 * (shields, spheres and Flame Guard are skipped, see {@link BendingDamage}); the only answer is Redirect, which catches
 * the bolt and sends it on along the redirector's own aim.
 */
public final class LightningBolts {
	private static final int MAX_REDIRECTS = 3;

	private LightningBolts() {
	}

	/** Fires a bolt. Returns true if it hit a living target (directly or after redirects). */
	public static boolean strike(Bender caster, AbilityDef def, ConfigTree.Section c, Vec3 from, Vec3 dir, double range,
			float damage, boolean harmless) {
		return strike(caster, def, c, from, dir, range, damage, harmless, 0, FireCombat.lightningColor(caster));
	}

	private static boolean strike(Bender caster, AbilityDef def, ConfigTree.Section c, Vec3 from, Vec3 dir, double range,
			float damage, boolean harmless, int depth, int color) {
		ServerLevel level = caster.level();
		LivingEntity user = caster.entity();
		Vec3 far = from.add(dir.scale(range));
		BlockHitResult block = level.clip(new ClipContext(from, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		for (int pass = 0; pass < 8 && block.getType() != HitResult.Type.MISS && TempBlocks.isTemp(level, block.getBlockPos()); pass++) {
			// lightning goes straight through earth walls (they block everything else)
			Vec3 past = block.getLocation().add(dir.normalize().scale(0.6));
			block = level.clip(new ClipContext(past, far, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		}
		Vec3 end = block.getType() == HitResult.Type.MISS ? far : block.getLocation();
		double hitRadius = c.d("hitRadius");
		List<LivingEntity> list = level.getEntitiesOfClass(LivingEntity.class, new AABB(from, end).inflate(hitRadius + 1),
				e -> e != user && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(user, e));
		list.sort(Comparator.comparingDouble(e -> e.distanceToSqr(from)));
		LivingEntity target = null;
		for (LivingEntity e : list) {
			AABB box = e.getBoundingBox().inflate(hitRadius);
			if (box.contains(from) || box.clip(from, end).isPresent()) {
				target = e;
				break;
			}
		}
		if (target != null) end = target.position().add(0, target.getBbHeight() * 0.55, 0);

		Fx.send(level, "lightning.bolt", from, end.subtract(from), 1f, color);
		BendingSounds.play(level, from, "lightning.strike", 1f);
		BendingSounds.play(level, end, "lightning.impact", 1f);
		double length = end.distanceTo(from);
		for (double d = 1.5; d < length; d += 5) TempLights.light(level, from.add(end.subtract(from).normalize().scale(d)), 15, 6);
		TempLights.light(level, end, 15, 8);

		if (target == null) {
			if (block.getType() != HitResult.Type.MISS && !harmless) FireCombat.touchBlock(level, block.getBlockPos(), true);
			return false;
		}
		Redirect redirect = depth < MAX_REDIRECTS ? Redirects.catchBolt(target) : null;
		if (redirect != null) {
			Bender catcher = Benders.of(target);
			if (catcher != null) {
				Vec3 aim = target.getLookAngle();
				Vec3 out = target.getEyePosition().add(aim.scale(0.8)).add(0, -0.3, 0);
				redirect.caught();
				Fx.send(level, "lightning.redirect", target.position().add(0, target.getBbHeight() * 0.55, 0), aim, 1f, color);
				BendingSounds.play(level, target.position(), "lightning.redirect", 1f);
				return strike(catcher, def, c, out, aim, redirect.range(), damage, harmless || redirect.harmless(), depth + 1, color);
			}
		}
		if (harmless) return false;
		float dealt = BendingDamage.hurt(caster, target, def, BendingDamage.Kind.LIGHTNING, damage);
		if (dealt <= 0) return false;
		BendingDamage.ignite(target, c.f("igniteSeconds"));
		BendingDamage.knockback(caster, target, dir, c.d("knockback"), c.d("knockbackUp"));
		if (caster.player() != null) Progression.awardHit(caster.player(), def);
		return true;
	}
}
