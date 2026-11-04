package com.avatarbending.ability;

import java.util.function.Predicate;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * "The creature you are looking at": the living entity closest to the crosshair within {@code range} blocks and
 * {@code degrees} of the aim, that the user can see (no wall in between). Forgiving on purpose, so abilities that
 * need a target (Deep Freeze, bloodbending) do not demand pixel-perfect aim. Someone watching a cutscene is never
 * picked (decision 118).
 */
public final class Aim {
	private Aim() {
	}

	public static LivingEntity entity(LivingEntity user, double range, double degrees, Predicate<LivingEntity> filter) {
		Vec3 eye = user.getEyePosition();
		Vec3 look = user.getLookAngle();
		double cos = Math.cos(Math.toRadians(Math.max(0.5, degrees)));
		LivingEntity best = null;
		double bestDot = -1;
		AABB box = user.getBoundingBox().expandTowards(look.scale(range)).inflate(range * Math.sin(Math.toRadians(degrees)) + 1.5);
		for (LivingEntity e : user.level().getEntitiesOfClass(LivingEntity.class, box,
				e -> e != user && e.isAlive() && !e.isSpectator() && !com.avatarbending.combat.CutsceneGuard.isProtected(e) && filter.test(e))) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 to = center.subtract(eye);
			double dist = to.length();
			if (dist > range + e.getBbWidth() || dist < 1e-3) continue;
			// the angle to the nearest point of the body, so big targets count as soon as the aim touches them
			double dot = look.dot(to.scale(1 / dist));
			double slack = Math.atan2(Math.max(e.getBbWidth(), e.getBbHeight()) * 0.5, dist);
			double effective = Math.cos(Math.max(0, Math.acos(Math.min(1, dot)) - slack));
			if (effective < cos || effective <= bestDot) continue;
			if (!canSee(user, eye, center) && !canSee(user, eye, e.getEyePosition())) continue;
			best = e;
			bestDot = effective;
		}
		return best;
	}

	/** First block the user's aim hits within range (fluids included), or null. */
	public static BlockHitResult block(LivingEntity user, double range, boolean fluids) {
		Vec3 eye = user.getEyePosition();
		Vec3 end = eye.add(user.getLookAngle().scale(range));
		BlockHitResult hit = user.level().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
				fluids ? ClipContext.Fluid.ANY : ClipContext.Fluid.NONE, user));
		return hit.getType() == HitResult.Type.MISS ? null : hit;
	}

	private static boolean canSee(LivingEntity user, Vec3 from, Vec3 to) {
		BlockHitResult hit = user.level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		return hit.getType() == HitResult.Type.MISS;
	}

	/** Small helper for abilities that look at blocks: the state at the hit position. */
	public static BlockState stateAt(LivingEntity user, BlockHitResult hit) {
		return user.level().getBlockState(hit.getBlockPos());
	}
}
