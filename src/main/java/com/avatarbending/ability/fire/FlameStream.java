package com.avatarbending.ability.fire;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.world.TempLights;

/**
 * Fire 2 (hold, base slot): a flamethrower from both fists for up to {@code maxTicks}. Everything in the cone of fire
 * takes damage every {@code hitInterval} ticks and catches fire; blocks are not set alight (only snow and ice melt).
 */
final class FlameStream extends ActiveAbility {
	private boolean flowing;
	private boolean hitAny;

	FlameStream(Bender bender) {
		super(bender, Abilities.FLAME_STREAM);
	}

	@Override
	protected void onStart() {
		playAnim("fire/flame_stream_start");
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("release") && !flowing) {
			flowing = true;
			setVisual(1);
			playAnim("fire/flame_stream_loop");
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (!flowing) return;
		LivingEntity user = entity();
		Vec3 origin = handPos(0.7);
		Vec3 dir = look();
		double range = c.d("range");
		BlockHitResult wall = level().clip(new ClipContext(origin, origin.add(dir.scale(range)), ClipContext.Block.COLLIDER,
				ClipContext.Fluid.NONE, user));
		double reach = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(origin);
		if (age % Math.max(1, BendingConfig.get().i("world.lightsPerSourceTicks")) == 0) {
			TempLights.light(level(), origin.add(dir.scale(Math.min(1.5, reach))), FireCombat.lightLevel());
			TempLights.light(level(), origin.add(dir.scale(reach * 0.8)), FireCombat.lightLevel());
		}
		if (age % 4 == 0 && wall.getType() != HitResult.Type.MISS && !harmless()) FireCombat.touchBlock(level(), wall.getBlockPos(), false);
		if (age % Math.max(1, c.i("hitInterval")) != 0) return;
		for (LivingEntity target : FireCombat.cone(level(), user, origin, dir, reach, c.d("coneRadius"))) {
			float dealt = FireCombat.burn(bender, target, def, c.f("damage"), c.f("igniteSeconds"), dir, c.d("push"), 0, harmless());
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (bender.player() != null) Progression.awardHit(bender.player(), def);
			}
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("upper");
		playAnim("fire/flame_stream_end");
		cue("fire.stream_end");
		if (flowing) fired(hitAny);
		startCooldown();
	}
}
