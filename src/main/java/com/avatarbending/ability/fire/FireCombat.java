package com.avatarbending.ability.fire;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.world.BlockJobs;

/** Shared rules of fire bending: colours (blue fire), burning hits, cone targeting and what fire does to blocks. */
public final class FireCombat {
	public static final int ORANGE = 0xFF7A1E;
	public static final int BLUE = 0x3F8CF0;
	public static final int LIGHTNING_WHITE = 0xD8ECFF;
	public static final int LIGHTNING_BLUE = 0x7A6CFF;

	private FireCombat() {
	}

	/** Fire colour of a bender: orange, or blue for blue-fire benders (sent with every effect, so everyone sees it). */
	public static int color(Bender b) {
		return b.blueFire() ? BLUE : ORANGE;
	}

	/** Lightning colour: white-blue, or deep blue-violet for blue-fire benders. */
	public static int lightningColor(Bender b) {
		return b.blueFire() ? LIGHTNING_BLUE : LIGHTNING_WHITE;
	}

	public static float hardnessLimit(ConfigTree.Section c) {
		return c.has("hardnessLimit") ? c.f("hardnessLimit") : BendingConfig.get().f("fire.blockHardnessLimit");
	}

	public static int lightLevel() {
		return BendingConfig.get().i("fire.lightLevel");
	}

	/**
	 * Damages, ignites and pushes a target hit by fire bending. Returns the damage dealt (0 if a defense blocked it, in
	 * which case nothing else happens either).
	 */
	public static float burn(Bender attacker, LivingEntity target, AbilityDef ability, float damage, float igniteSeconds,
			Vec3 dir, double knockback, double knockbackUp, boolean harmless) {
		if (harmless) return 0;
		float dealt = BendingDamage.hurt(attacker, target, ability, BendingDamage.Kind.FIRE, damage);
		if (dealt <= 0) return 0;
		BendingDamage.ignite(target, igniteSeconds);
		if (knockback > 0 || knockbackUp > 0) BendingDamage.knockback(attacker, target, dir, knockback, knockbackUp);
		return dealt;
	}

	/**
	 * Living entities inside a cone that starts at {@code origin}, runs {@code range} blocks along {@code dir} and is
	 * {@code radius} wide at the far end, which the fire can reach (no wall in between).
	 */
	public static List<LivingEntity> cone(ServerLevel level, LivingEntity user, Vec3 origin, Vec3 dir, double range, double radius) {
		return cone(level, user, origin, dir, range, radius, 1.0);
	}

	/**
	 * A cone whose width grows as {@code (along / range)^flare}: 1 is a straight cone, above 1 it stays narrow near the
	 * bender and flares out wide at the far end (Inferno Blast at noon, decision 115).
	 */
	public static List<LivingEntity> cone(ServerLevel level, LivingEntity user, Vec3 origin, Vec3 dir, double range, double radius, double flare) {
		List<LivingEntity> out = new ArrayList<>();
		Vec3 end = origin.add(dir.scale(range));
		AABB box = new AABB(origin, end).inflate(radius + 1);
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e != user && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(user, e))) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			Vec3 rel = center.subtract(origin);
			double along = rel.dot(dir);
			if (along < 0 || along > range) continue;
			double allowed = 0.35 + radius * Math.pow(along / range, flare) + e.getBbWidth() * 0.5;
			if (rel.subtract(dir.scale(along)).length() > allowed) continue;
			HitResult wall = level.clip(new ClipContext(origin, center, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			if (wall.getType() != HitResult.Type.MISS && wall.getLocation().distanceToSqr(origin) < center.distanceToSqr(origin) - 0.5) continue;
			out.add(e);
		}
		return out;
	}

	/** Fire touches a block: snow and ice melt; flammable blocks (wood, wool, leaves ...) catch fire if {@code ignite}. */
	public static void touchBlock(ServerLevel level, BlockPos pos, boolean ignite) {
		BlockState state = level.getBlockState(pos);
		if (BlockJobs.meltable(state)) BlockJobs.melt(level, pos);
		else if (ignite && state.ignitedByLava()) BlockJobs.igniteAround(level, pos);
	}

	/** A point inside the cone, for fire blocks and particles: random direction within the cone's angle. */
	public static Vec3 randomConeDir(Vec3 dir, double range, double radius, net.minecraft.util.RandomSource random) {
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		double a = random.nextDouble() * Math.PI * 2;
		double r = Math.sqrt(random.nextDouble()) * radius / range;
		return dir.add(side.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r)).normalize();
	}
}
