package com.avatarbending.ability.fire;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;
import com.avatarbending.world.TempLights;

/**
 * Fire 6 (tap): both hands gather a fireball overhead ("gather" frame), then slam it down ("release" frame) onto the
 * ground {@code reach} blocks ahead. Where it hits a block or a creature it explodes (never in mid-air): damage with falloff, burning and knockback in
 * {@code radius}, a crater of broken soft blocks and scattered fires (both only if griefing is allowed).
 */
final class FireSlam extends ActiveAbility {
	FireSlam(Bender bender) {
		super(bender, Abilities.FIRE_SLAM);
	}

	@Override
	protected void onStart() {
		playAnim("fire/fire_slam");
	}

	@Override
	protected void onEvent(String event) {
		LivingEntity user = entity();
		Vec3 overhead = user.position().add(0, user.getBbHeight() + 0.7, 0).add(lookFlat().scale(0.2));
		if (event.equals("gather")) {
			setVisual(1);
			Fx.send(level(), "fire.gather", overhead, Vec3.ZERO, 1f, FireCombat.color(bender));
			return;
		}
		if (!event.equals("release")) return;
		setVisual(0);
		ConfigTree.Section c = cfg();
		Vec3 ahead = user.position().add(lookFlat().scale(c.d("reach"))).add(0, 1.5, 0);
		BlockHitResult ground = level().clip(new ClipContext(ahead, ahead.add(0, -8, 0), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, user));
		Vec3 target = ground.getType() == HitResult.Type.MISS ? ahead.add(0, -1.5, 0) : ground.getLocation();
		Vec3 path = target.subtract(overhead);
		boolean harmless = harmless();
		Bender owner = bender;
		AbilityDef ability = def;
		// it explodes only where it hits a block or a creature: over a drop it flies on down until it lands
		FireProjectile.spawn(bender, def, harmless, FireProjectile.SLAM, overhead, path, 1.2, 1.3f, 0, 0, 0, 0,
				path.length() + 16, 0f).onImpact(at -> explode(owner, ability, harmless, c, at));
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	/** The explosion where the slammed fireball lands. */
	static void explode(Bender b, AbilityDef def, boolean harmless, ConfigTree.Section c, Vec3 at) {
		ServerLevel level = b.level();
		float r = c.f("radius");
		Fx.send(level, "fire.explosion", at, Vec3.ZERO, r, FireCombat.color(b));
		BendingSounds.play(level, at, "fire.slam", 1f);
		TempLights.light(level, at.add(0, 1, 0), 15, 14);
		boolean hitAny = false;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(r),
				e -> e != b.entity() && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(b.entity(), e))) {
			double d = e.position().add(0, e.getBbHeight() * 0.5, 0).distanceTo(at);
			if (d > r) continue;
			float falloff = (float) (1 - 0.5 * d / r);
			Vec3 away = e.position().subtract(at);
			float dealt = FireCombat.burn(b, e, def, c.f("damage") * falloff, c.f("igniteSeconds"), away,
					c.d("knockback") * falloff, c.d("knockbackUp") * falloff, harmless);
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (b.player() != null) Progression.awardHit(b.player(), def);
			}
		}
		if (harmless) return;
		BlockPos center = BlockPos.containing(at);
		RandomSource rnd = level.getRandom();
		int ri = (int) Math.ceil(r);
		float hardness = FireCombat.hardnessLimit(c);
		boolean destroy = c.b("destroyBlocks");
		// first the crater, then the fires (the queue applies them in this order)
		for (int dx = -ri; dx <= ri; dx++) {
			for (int dy = -ri; dy <= ri; dy++) {
				for (int dz = -ri; dz <= ri; dz++) {
					double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
					if (dist > r) continue;
					BlockPos p = center.offset(dx, dy, dz);
					BlockState s = level.getBlockState(p);
					if (BlockJobs.meltable(s)) BlockJobs.melt(level, p);
					else if (destroy && dist <= r * 0.62 + rnd.nextDouble() * r * 0.25) BlockJobs.blast(level, p, hardness);
				}
			}
		}
		double fireChance = c.d("fireChance");
		for (int dx = -ri; dx <= ri; dx++) {
			for (int dy = -ri; dy <= ri; dy++) {
				for (int dz = -ri; dz <= ri; dz++) {
					if (dx * dx + dy * dy + dz * dz <= r * r && rnd.nextDouble() < fireChance * 0.5) {
						BlockJobs.ignite(level, center.offset(dx, dy, dz));
					}
				}
			}
		}
	}
}
