package com.avatarbending.water;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.sound.BendingSounds;

/**
 * Shared rules of waterbending: water and ice hits, soaking (the Wet effect Deep Freeze needs), and water against fire
 * (burning targets are put out, fire blocks in the way go out, fireballs and fire slashes are quenched with steam).
 */
public final class WaterCombat {
	/** Water colour used by every water visual (tinted further by the textures). */
	public static final int WATER = 0x3F8FE8;
	public static final int ICE = 0xBFE6FF;

	private WaterCombat() {
	}

	/** Water hit: armor-ignoring water damage and fixed knockback; puts the target out. Returns the damage dealt. */
	public static float hit(Bender attacker, LivingEntity target, AbilityDef def, float damage, Vec3 dir, double knockback,
			double knockbackUp, boolean harmless) {
		return hit(attacker, target, def, BendingDamage.Kind.WATER, damage, dir, knockback, knockbackUp, harmless);
	}

	/** Ice hit (spikes, Icefall): the same, with the ice damage type. */
	public static float iceHit(Bender attacker, LivingEntity target, AbilityDef def, float damage, Vec3 dir, double knockback,
			double knockbackUp, boolean harmless) {
		return hit(attacker, target, def, BendingDamage.Kind.ICE, damage, dir, knockback, knockbackUp, harmless);
	}

	private static float hit(Bender attacker, LivingEntity target, AbilityDef def, BendingDamage.Kind kind, float damage, Vec3 dir,
			double knockback, double knockbackUp, boolean harmless) {
		if (harmless) return 0;
		douse(target);
		float dealt = BendingDamage.hurt(attacker, target, def, kind, damage);
		if (dealt > 0 && (knockback > 0 || knockbackUp > 0)) BendingDamage.knockback(attacker, target, dir, knockback, knockbackUp);
		return dealt;
	}

	/** Soaks a target for {@code seconds} (drips water for everyone; Deep Freeze can freeze it). */
	public static void soak(LivingEntity target, float seconds, boolean harmless) {
		if (harmless || seconds <= 0 || !target.isAlive()) return;
		int ticks = Math.round(seconds * 20);
		MobEffectInstance current = target.getEffect(ModEffects.WET);
		if (current != null && current.getDuration() >= ticks) return;
		target.addEffect(new MobEffectInstance(ModEffects.WET, ticks, 0, false, true, true));
		douse(target);
	}

	public static boolean isWet(LivingEntity e) {
		return e.hasEffect(ModEffects.WET);
	}

	/** Water puts out a burning target (with a hiss of steam). */
	public static void douse(LivingEntity target) {
		if (!BendingConfig.get().b("water.extinguishBurning") || !target.isOnFire()) return;
		target.clearFire();
		if (target.level() instanceof ServerLevel level) steam(level, target.position().add(0, target.getBbHeight() * 0.6, 0), 1f);
	}

	/** Fire blocks in a box go out; fireballs and fire slashes inside it are quenched. Returns true if anything hissed. */
	public static boolean quench(ServerLevel level, AABB box) {
		boolean any = false;
		if (BendingConfig.get().b("water.extinguishFireBlocks")) {
			int budget = 24;
			for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
					BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
				BlockState s = level.getBlockState(p);
				if (s.getBlock() instanceof BaseFireBlock) {
					level.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
					if (!any) steam(level, Vec3.atCenterOf(p), 0.8f);
					any = true;
					if (--budget <= 0) break;
				}
			}
		}
		if (BendingConfig.get().b("water.fireProjectilesQuenched")) {
			List<FireProjectile> fires = level.getEntitiesOfClass(FireProjectile.class, box);
			for (FireProjectile f : fires) {
				steam(level, f.position(), Math.max(1f, f.size()));
				f.discard();
				any = true;
			}
		}
		return any;
	}

	/** A puff of steam and its hiss, heard by everyone nearby. */
	public static void steam(ServerLevel level, Vec3 at, float scale) {
		Fx.send(level, "water.steam", at, Vec3.ZERO, scale, 0xFFFFFF);
		BendingSounds.play(level, at, "water.steam", Math.min(1f, 0.5f + scale * 0.25f));
	}
}
