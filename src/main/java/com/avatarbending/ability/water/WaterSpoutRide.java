package com.avatarbending.ability.water;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.water.WaterSources;

/**
 * Water 1 (trigger: double jump in fighting mode in a big body of water): a column of water rises under the bender
 * and carries them above the water; they steer it with their movement keys. Other abilities still work on top. It never
 * runs out; it ends when the bender stands still for {@code stillTicks}, leaves the water, sneaks off or leaves
 * fighting mode. Full moon: everyone the column bumps into is hurt.
 */
final class WaterSpoutRide extends ActiveAbility {
	private WaterSpout spout;
	private Vec3 lastPos;
	private int still;
	private boolean hitAny;
	private final Map<UUID, Integer> lastHit = new HashMap<>();

	WaterSpoutRide(Bender bender) {
		super(bender, Abilities.WATER_SPOUT);
	}

	/** In (or on) a big body of water, not already riding something. */
	static String check(Bender b) {
		LivingEntity e = b.entity();
		if (e.isPassenger()) return "condition";
		BlockPos water = WaterSources.waterAtFeet(b.level(), e);
		if (water == null) return "not_on_water";
		int min = BendingConfig.get().i("water.spoutMinBodySize");
		BlockPos src = WaterSources.isSourceBlock(b.level(), water) ? water : water.below();
		return WaterSources.bodySize(b.level(), src, min) < min ? "small_water" : null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		BlockPos water = WaterSources.waterAtFeet(level(), e);
		double surface = water == null ? e.getY() : top(level(), water);
		spout = WaterSpout.spawn(bender, def, harmless(), new Vec3(e.getX(), surface, e.getZ()), c.f("height"), c.i("maxTicks"));
		lastPos = spout.position();
		playAnim("water/water_spout_start");
		setVisual(1);
		fired(false);
	}

	private static double top(ServerLevel level, BlockPos water) {
		BlockPos p = water;
		while (level.getFluidState(p.above()).isSource() && p.getY() < water.getY() + 8) p = p.above();
		return p.getY() + (double) level.getFluidState(p).getHeight(level, p);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("water/water_spout_loop");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		if (spout == null || spout.isRemoved() || user.getVehicle() != spout || age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (age > 5 && !spout.overWater()) {
			finish(EndReason.FINISHED);
			return;
		}
		Vec3 now = spout.position();
		double moved = Math.hypot(now.x - lastPos.x, now.z - lastPos.z);
		lastPos = now;
		still = moved < c.d("stillSpeed") ? still + 1 : 0;
		if (still > c.i("stillTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (!harmless() && age % 5 == 0) WaterCombat.quench(level(), columnBox(c.d("hitRadius")));
		float damage = c.f("damage");
		if (damage > 0) bump(c, damage);
	}

	/** Full moon: the spinning column hurts whoever it runs into. */
	private void bump(ConfigTree.Section c, float damage) {
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, columnBox(c.d("hitRadius")),
				e -> e != entity() && e.isAlive() && !e.isSpectator())) {
			Integer last = lastHit.get(e.getUUID());
			if (last != null && age - last < c.i("hitInterval")) continue;
			lastHit.put(e.getUUID(), age);
			Vec3 away = e.position().subtract(spout.position());
			if (WaterCombat.hit(bender, e, def, damage, away, c.d("knockback"), 0.2, harmless()) > 0 && !hitAny) {
				hitAny = true;
				if (bender.player() != null) Progression.awardHit(bender.player(), def);
			}
		}
	}

	private AABB columnBox(double radius) {
		Vec3 p = spout.position();
		return new AABB(p.x - radius, p.y - 0.5, p.z - radius, p.x + radius, p.y + spout.height(), p.z + radius);
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		if (spout != null) {
			if (e.getVehicle() == spout) e.stopRiding();
			spout.discard();
		}
		FallGuard.grant(e, 80);
		stopAnim("full");
		playAnim("water/water_spout_end");
		cue("water.spout_end");
		startCooldown();
	}
}
