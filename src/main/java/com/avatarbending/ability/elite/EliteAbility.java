package com.avatarbending.ability.elite;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.TestModes;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.registry.ModEffects;

/**
 * Base of the elite moves (decision 119): aiming at a creature or a spot on the ground, hits of the move's own element,
 * the burn-out and slowness some of them leave, and the two-person cutscenes of the air moves (both see the same shot
 * and neither can be hurt by anyone else until it ends) with their black-and-white silhouette impact frames.
 */
abstract class EliteAbility extends ActiveAbility {
	protected EliteAbility(Bender bender, AbilityDef def) {
		super(bender, def);
	}

	/** The creature in the crosshair within {@code range}, or null. */
	protected LivingEntity aimedEntity(double range, double degrees) {
		return Aim.entity(entity(), range, degrees, e -> e.isAlive() && !BendingDamage.sameRide(entity(), e));
	}

	/** Where the crosshair meets the ground within {@code range} (a creature there: its feet), else that far ahead on the ground. */
	protected Vec3 aimedGround(double range) {
		LivingEntity target = aimedEntity(range, 4);
		if (target != null) return target.position();
		BlockHitResult hit = Aim.block(entity(), range, false);
		Vec3 at = hit != null ? hit.getLocation() : entity().getEyePosition().add(look().scale(range));
		return groundUnder(at, 24);
	}

	/** The top of the ground under {@code at} (up to {@code depth} below; just above it when it is in the ground). */
	protected Vec3 groundUnder(Vec3 at, int depth) {
		Vec3 from = at.add(0, 1.5, 0);
		// ClipContext needs an entity for its collision context (a null one throws): the bender's
		HitResult hit = level().clip(new ClipContext(from, from.add(0, -depth - 1.5, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY,
				entity()));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	/** A hit of this move: its element's damage and fixed knockback. Returns the damage dealt. */
	protected float hit(LivingEntity target, BendingDamage.Kind kind, float damage, Vec3 dir, double knockback, double up) {
		if (harmless() || target == entity() || !target.isAlive()) return 0;
		float dealt = BendingDamage.hurt(bender, target, def, kind, damage);
		if (dealt > 0 && (knockback > 0 || up > 0)) BendingDamage.knockback(bender, target, dir, knockback, up);
		return dealt;
	}

	/** The creatures within {@code radius} of {@code at}, not the bender. */
	protected List<LivingEntity> around(Vec3 at, double radius) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius),
				e -> e != entity() && e.isAlive() && !e.isSpectator() && e.position().distanceTo(at) <= radius)) {
			out.add(e);
		}
		return out;
	}

	/** The move took everything out of the bender: burned out for {@code ticks} and slowed for {@code slowTicks}. */
	protected void exhaust(int ticks, int slowTicks, int slowLevel) {
		LivingEntity e = entity();
		if (harmless() || TestModes.noStamina(bender)) return;
		if (ticks > 0) e.addEffect(new MobEffectInstance(ModEffects.BURN_OUT, ticks, 0, false, true, true));
		if (slowTicks > 0) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, slowTicks, slowLevel, false, true, true));
	}

	/** A cutscene for the bender and their target (if a player), both shot from the bender's spot and facing. */
	protected void sharedCutscene(String id, int ticks, LivingEntity target, Vec3 at, Vec3 look) {
		ServerPlayer p = bender.player();
		if (harmless()) return;
		if (p != null) Cinematics.cutscene(p, id, ticks, at, look);
		else com.avatarbending.combat.CutsceneGuard.protect(entity(), ticks);
		if (target instanceof ServerPlayer tp) Cinematics.cutscene(tp, id, ticks, at, look);
		else if (target != null) com.avatarbending.combat.CutsceneGuard.protect(target, ticks);
	}

	/**
	 * Silhouette impact frames (decision 119) for the bender and the target: for {@code frames} frames the whole picture
	 * goes black but for the two of them (and the blast), drawn in white.
	 */
	protected void silhouette(LivingEntity target, int frames) {
		if (harmless()) return;
		Vec3 at = entity().position();
		Payloads.Fx fx = new Payloads.Fx("elite.silhouette", at.x, at.y, at.z, 0, 0, 0, frames, target == null ? -1 : target.getId(),
				entity().getId());
		if (bender.player() != null) ServerNet.send(bender.player(), fx);
		if (target instanceof ServerPlayer tp && tp != bender.player()) ServerNet.send(tp, fx);
	}

	/**
	 * The impact flash of the giant moves, smaller (decision 120): {@code frames} black-and-white flashes for everyone
	 * within {@code radius} who can see the point, for the elite moves' biggest blows.
	 */
	protected void flash(Vec3 at, double radius, int frames) {
		if (!harmless() && frames > 0) Cinematics.impactFrame(level(), at, radius, frames);
	}

	/** A short shake for everyone around (no impact frames). */
	protected void shake(Vec3 at, double radius, float strength, int ticks) {
		if (!harmless()) Cinematics.shake(level(), at, radius, strength, ticks);
	}

	protected static BlockPos block(Vec3 v) {
		return BlockPos.containing(v);
	}
}
