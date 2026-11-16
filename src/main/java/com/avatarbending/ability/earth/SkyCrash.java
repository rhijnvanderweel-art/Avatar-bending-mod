package com.avatarbending.ability.earth;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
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
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;

/**
 * Earth 7 (tap): arms reach to the sky and pull down; a huge boulder drops out of the sky onto the spot the bender
 * looks at (a dust ring marks it for everyone). A direct hit does heavy damage; the impact throws everyone around
 * back, raises a cloud of dust and blasts a crater (if griefing is allowed).
 */
final class SkyCrash extends ActiveAbility {
	SkyCrash(Bender bender) {
		super(bender, Abilities.SKY_CRASH);
	}

	@Override
	protected void onStart() {
		playAnim("earth/sky_crash");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release")) return;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		BlockHitResult aim = level.clip(new ClipContext(eye, eye.add(look().scale(c.d("targetRange"))), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.ANY, user));
		Vec3 target = aim.getType() == HitResult.Type.MISS ? eye.add(look().scale(c.d("targetRange"))) : aim.getLocation();
		BlockPos ground = EarthCombat.groundBelow(level, BlockPos.containing(target), 48);
		if (ground != null) target = new Vec3(target.x, ground.getY() + 1.0, target.z);
		Fx.sendAlsoTo(level, bender.player(), "earth.target", target, Vec3.ZERO, c.f("radius"), 0);
		Bender owner = bender;
		boolean harmless = harmless();
		AbilityDef ability = def;
		EarthBoulder.drop(bender, def, harmless, target.add(0, dropHeight(level, target, c.d("dropHeight"), c.f("size")), 0), c.f("size"),
				c.d("fallSpeed"),
				(at, direct) -> crash(level, owner, ability, harmless, c, at, direct));
		fired(false);
		startCooldown();
		finish(EndReason.FINISHED);
	}

	/**
	 * How high above the target the boulder appears: {@code dropHeight} in the open, just under the ceiling in a cave,
	 * the Nether or under an overhang (spawned inside rock, it would land at once up there).
	 */
	private static double dropHeight(ServerLevel level, Vec3 target, double dropHeight, float size) {
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		int reach = (int) Math.ceil(dropHeight + size);
		for (int dy = 1; dy <= reach; dy++) {
			p.set(target.x, target.y + dy, target.z);
			if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty()) {
				// the ceiling block's underside is at the target's height + dy (the target sits on a block top)
				return Math.max(size * 0.5 + 0.1, Math.floor(target.y + dy) - target.y - size * 0.5 - 0.1);
			}
		}
		return dropHeight;
	}

	/** Impact: direct hit, knockback ring, dust and crater. */
	static void crash(ServerLevel level, Bender owner, AbilityDef def, boolean harmless, ConfigTree.Section c, Vec3 at,
			LivingEntity direct) {
		double radius = c.d("radius");
		Fx.sendAlsoTo(level, owner.player(), "earth.crash", at, Vec3.ZERO, (float) radius, 0);
		BendingSounds.play(level, at, "earth.sky_crash", 1f);
		boolean hitAny = false;
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius),
				e -> e.isAlive() && !e.isSpectator() && e != owner.entity())) {
			Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
			double d = mid.distanceTo(at);
			if (d > radius) continue;
			boolean directHit = e == direct || d <= c.d("directRadius");
			float damage = directHit ? c.f("directDamage") : c.f("splashDamage") * (float) (1 - d / radius * 0.6);
			double fall = 1 - d / radius * 0.5;
			float dealt = EarthCombat.hit(owner, e, def, damage, e.position().subtract(at), c.d("knockback") * fall, c.d("knockbackUp") * fall, harmless);
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (owner.player() != null) Progression.awardHit(owner.player(), def);
			}
		}
		if (harmless || !c.b("destroyBlocks")) return;
		double cr = c.d("craterRadius");
		int ri = (int) Math.ceil(cr);
		BlockPos center = BlockPos.containing(at);
		RandomSource rnd = level.getRandom();
		float hardness = EarthCombat.hardnessLimit(c);
		for (int dx = -ri; dx <= ri; dx++) {
			for (int dy = -ri; dy <= 1; dy++) {
				for (int dz = -ri; dz <= ri; dz++) {
					double dist = Math.sqrt(dx * dx + dy * dy * 1.6 + dz * dz);
					if (dist <= cr * (0.75 + rnd.nextDouble() * 0.3)) BlockJobs.blast(level, center.offset(dx, dy, dz), hardness);
				}
			}
		}
	}
}
