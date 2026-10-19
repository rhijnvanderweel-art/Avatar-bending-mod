package com.avatarbending.ability.air;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.util.Attr;

/**
 * Air 3 (toggle): ride a spinning ball of air. Faster, higher jumps, rolls up blocks, no fall damage. Ends when it runs
 * out, when the rider is hit, on sneak + jump, or when toggled off. Cannot be started mid-air. The ball itself is
 * drawn by every client from the rider's public state.
 */
final class AirScooter extends ActiveAbility {
	static final Identifier SPEED = AvatarBending.id("air_scooter_speed");
	static final Identifier JUMP = AvatarBending.id("air_scooter_jump");
	static final Identifier STEP = AvatarBending.id("air_scooter_step");
	private Vec3 lastPos;
	private double distance;
	private boolean looping;

	AirScooter(Bender bender) {
		super(bender, Abilities.AIR_SCOOTER);
	}

	@Override
	protected void onStart() {
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		playAnim("air/air_scooter_start");
		cue("air.scooter_start");
		setVisual(1);
		Attr.set(e, Attributes.MOVEMENT_SPEED, SPEED, c.d("speedBonus"), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		Attr.set(e, Attributes.JUMP_STRENGTH, JUMP, c.d("jumpBonus"), AttributeModifier.Operation.ADD_VALUE);
		Attr.set(e, Attributes.STEP_HEIGHT, STEP, c.d("stepHeight"), AttributeModifier.Operation.ADD_VALUE);
		lastPos = e.position();
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready") && !looping) {
			looping = true;
			playAnim("air/air_scooter_loop");
		}
	}

	@Override
	protected void onTick() {
		LivingEntity e = entity();
		if (age > cfg().i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		FallGuard.grant(e, 10);
		Vec3 now = e.position();
		distance += Math.sqrt(Math.pow(now.x - lastPos.x, 2) + Math.pow(now.z - lastPos.z, 2));
		lastPos = now;
		if (age % 20 == 0 && e instanceof ServerPlayer p && !harmless()) {
			double total = Benders.data(p).addStat("scooter_distance", distance);
			distance = 0;
			Achievements.fire(p, Achievements.SCOOTER_DISTANCE, total);
		}
		if (age == 10) fired(false);
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.JUMP && entity().isShiftKeyDown()) finish(EndReason.TOGGLED_OFF);
	}

	@Override
	protected void onBenderHurt(DamageSource source, float amount) {
		if (amount > 0 && !source.is(net.minecraft.tags.DamageTypeTags.IS_FALL)) finish(EndReason.INTERRUPTED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		LivingEntity e = entity();
		Attr.clear(e, Attributes.MOVEMENT_SPEED, SPEED);
		Attr.clear(e, Attributes.JUMP_STRENGTH, JUMP);
		Attr.clear(e, Attributes.STEP_HEIGHT, STEP);
		FallGuard.grant(e, 40);
		stopAnim("lower");
		playAnim("air/air_scooter_end");
		cue("air.scooter_end");
		if (e instanceof ServerPlayer p && distance > 0 && !harmless()) {
			Achievements.fire(p, Achievements.SCOOTER_DISTANCE, Benders.data(p).addStat("scooter_distance", distance));
		}
		startCooldown();
	}
}
