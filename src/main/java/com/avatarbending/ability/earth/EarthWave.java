package com.avatarbending.ability.earth;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.util.Attr;

/**
 * Earth 8 (toggle): the ground under the bender rises into a rolling wave of earth that carries them (much faster,
 * steps up blocks, no fall damage); it is drawn for everyone under the rider. Anyone the wave runs into takes damage
 * and is thrown back hard. It cannot be ridden on water: in water it collapses.
 */
final class EarthWave extends ActiveAbility {
	private static final Identifier SPEED = AvatarBending.id("earth_wave_speed");
	private static final Identifier STEP = AvatarBending.id("earth_wave_step");
	private final Map<UUID, Integer> lastHit = new HashMap<>();
	private boolean hitAny;
	/** Position last tick: players move on their client, so the server sees their motion only as position changes. */
	private Vec3 lastPos;

	EarthWave(Bender bender) {
		super(bender, Abilities.EARTH_WAVE);
	}

	/** Start check: not in water, ground right below. */
	static String check(Bender b) {
		LivingEntity e = b.entity();
		if (e.isInWater()) return "not_in_water";
		return EarthCombat.groundBelow(b.level(), e.blockPosition().below(), 2) == null ? "no_ground" : null;
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		Attr.set(e, Attributes.MOVEMENT_SPEED, SPEED, c.d("speedBonus"), AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		Attr.set(e, Attributes.STEP_HEIGHT, STEP, c.d("stepHeight") - 0.6, AttributeModifier.Operation.ADD_VALUE);
		playAnim("earth/earth_wave_start");
		setVisual(1);
		fired(false);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("earth/earth_wave_loop");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		if (age > c.i("maxTicks") || user.isInWater()) {
			finish(EndReason.FINISHED);
			return;
		}
		FallGuard.grant(user, 30);
		Vec3 now = user.position();
		Vec3 moved = lastPos == null ? Vec3.ZERO : now.subtract(lastPos);
		lastPos = now;
		Vec3 flat = new Vec3(moved.x, 0, moved.z);
		if (flat.lengthSqr() < 0.004) return; // standing still: the wave only rolls (and hits) while moving
		Vec3 dir = flat.normalize();
		Vec3 front = user.position().add(dir.scale(1.1));
		AABB box = new AABB(front, front).inflate(1.0, 1.2, 1.0).move(0, 0.8, 0);
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, e -> e != user && e.isAlive() && !e.isSpectator())) {
			Integer last = lastHit.get(e.getUUID());
			if (last != null && age - last < c.i("hitCooldownTicks")) continue;
			lastHit.put(e.getUUID(), age);
			float dealt = EarthCombat.hit(bender, e, def, c.f("damage"), dir, c.d("knockback"), c.d("knockbackUp"), harmless());
			com.avatarbending.net.Fx.send(level(), "earth.chip", e.position().add(0, 0.5, 0), dir, 1.5f, 0);
			cue("earth.wave_hit");
			if (dealt > 0 && !hitAny) {
				hitAny = true;
				if (bender.player() != null) Progression.awardHit(bender.player(), def);
			}
		}
		if (age % 3 == 0) {
			BlockPos below = user.blockPosition().below();
			com.avatarbending.net.Fx.send(level(), "earth.wave_trail", user.position(), dir, 1f,
					EarthCombat.stateId(level().getBlockState(below)));
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		Attr.clear(e, Attributes.MOVEMENT_SPEED, SPEED);
		Attr.clear(e, Attributes.STEP_HEIGHT, STEP);
		FallGuard.grant(e, 40);
		stopAnim("lower");
		playAnim("earth/earth_wave_end");
		cue("earth.wave_end");
		startCooldown();
	}
}
