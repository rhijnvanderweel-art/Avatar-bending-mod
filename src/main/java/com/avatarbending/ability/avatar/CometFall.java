package com.avatarbending.ability.avatar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.CometEntity;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.world.CelestialEvents;
import com.avatarbending.world.Craters;

/**
 * Comet Fall (Avatar State, fire 5-8; decision 109). The target is fixed the moment it is used: where the avatar
 * looks (up to {@code range}). A cutscene on their screen: they raise a burning hand to the sky, then drag it down as
 * if pulling something enormous, straining ({@code castTicks}), while a burning star swells in the sky above them. A
 * meteor {@code size} blocks across then falls from where that star was ({@code spawnHeight} above the avatar,
 * {@code spawnAhead} ahead and {@code spawnSide} to the right; decision 113), burning through the air
 * ({@link CometEntity}, {@code fallTicks}), and strikes: everything within {@code damageRadius} takes heavy damage
 * even without a direct hit, the ground is blasted into a giant crater {@code craterScale} times as wide as the meteor,
 * ringed with fire and cracked by fissures, an earthquake shakes everyone around (aftershocks included; decision 115)
 * and they see the impact frames, and for
 * {@code boostTicks} the comet empowers every fire bender in the world (noon variants, {@code boostDamageMultiplier}).
 */
final class CometFall extends AvatarMove {
	private Vec3 target;
	/** Where the avatar stood when they called it (the cutscene's star hangs above this). */
	private Vec3 start;
	private Vec3 startFacing;
	private CometEntity comet;
	private int landedAt = -1;

	CometFall(Bender bender) {
		super(bender, Abilities.COMET_FALL);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		target = aimPoint(c.d("range"));
		start = entity().position();
		startFacing = lookFlat();
		cutscene("comet_fall", c.i("castTicks"));
		holdStill(true);
		playAnim("avatar/comet_fall_call");
		cue("fire.comet_fall_call");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (comet == null) {
			if (age < c.i("castTicks")) return;
			summon(c);
			return;
		}
		// (a comet over unloaded ground never ticks: it lands on time anyway)
		if (landedAt < 0 && (comet.landed() || comet.isRemoved() || age > c.i("castTicks") + c.i("fallTicks") + 10)) {
			landedAt = age;
			impact(c);
			return;
		}
		if (landedAt >= 0 && age - landedAt > 20) finish(EndReason.FINISHED);
	}

	private void summon(ConfigTree.Section c) {
		ServerLevel level = level();
		comet = ModEntities.COMET.create(level, EntitySpawnReason.TRIGGERED);
		if (comet == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		// where the cutscene showed the star: high above the avatar, a little ahead and to the right (decision 113)
		Vec3 fwd = startFacing;
		Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
		Vec3 from = start.add(fwd.scale(c.d("spawnAhead"))).add(right.scale(c.d("spawnSide"))).add(0, c.d("spawnHeight"), 0);
		comet.init(bender, def, harmless());
		comet.setup(from, target, c.i("fallTicks"), c.f("size"));
		level.addFreshEntity(comet);
		holdStill(false);
		playAnim("avatar/comet_fall_release");
		farFx(level, "fire.comet_spawn", from, target.subtract(from).normalize(), c.f("size"), 0, 512);
		cue("fire.comet_fall_roar");
		Cinematics.shake(level, target, c.d("shakeRadius"), 0.35f, c.i("fallTicks"));
	}

	private void impact(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 at = target;
		double radius = c.d("damageRadius");
		double direct = c.d("size") * 0.5;
		boolean hit = false;
		if (!harmless()) {
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius),
					e -> e != entity() && e.isAlive() && !e.isSpectator())) {
				double d = e.position().distanceTo(at);
				if (d > radius) continue;
				// a direct hit is the full blow; beyond the rock's own size it falls off but stays heavy
				double f = d <= direct ? 1.0 : 1.0 - 0.7 * (d - direct) / Math.max(1, radius - direct);
				if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.FIRE, (float) (c.d("damage") * f)) > 0) hit = true;
				BendingDamage.ignite(e, 10f);
				BendingDamage.knockback(bender, e, e.position().subtract(at), 2.5 * f + 0.5, 1.0 * f + 0.3);
			}
			// the crater is craterScale times as wide as the meteor itself (decision 115)
			Craters.blast(level, BlockPos.containing(at), craterRadius(c), c.d("craterDepth"), (float) c.d("maxHardness"), true, c.i("fissures"));
			CelestialEvents.comet(level, c.i("boostTicks"));
		}
		if (comet != null) comet.discard();
		farFx(level, "fire.comet_impact", at, Vec3.ZERO, (float) craterRadius(c), 0, c.d("shakeRadius"));
		cue("fire.comet_fall_impact");
		Cinematics.quake(level, at, c.d("shakeRadius"), c);
		Cinematics.impactFrame(level, at, c.d("shakeRadius") * 0.7, 6);
		fired(hit);
		startCooldown();
	}

	private static double craterRadius(com.avatarbending.config.ConfigTree.Section c) {
		return c.d("size") * 0.5 * c.d("craterScale");
	}

	@Override
	protected void end(EndReason reason) {
		if (comet != null && !comet.isRemoved()) comet.discard();
	}
}
