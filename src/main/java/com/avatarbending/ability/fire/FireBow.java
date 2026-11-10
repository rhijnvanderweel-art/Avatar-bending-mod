package com.avatarbending.ability.fire;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.TempLights;

/**
 * Fire 5, Fire Bow (toggle; decision 121, replaces Rising Slash). The bender pulls a bow of living fire out of a flame
 * in the left hand, and an arrow of fire with it. Hold right click to draw (the longer, up to {@code maxChargeTicks},
 * the harder and farther the shot), let go to loose it: no arc, a thin straight beam of fire that runs out to its
 * range in an instant, through every creature in its way (each is hurt once and set alight) but not through blocks,
 * and it never lights a block. The beam hangs in the air for a moment and burns away. A new arrow then takes
 * {@code reloadTicks} to form in the right hand and be set on the string: there is no cooldown between shots, the
 * reload is the limit. Sneak + right click puts the bow away. Drawn for everyone from the visual flag
 * ({@link #FORMING} .. {@link #RELOADING}); blue-fire benders draw a blue bow.
 */
public final class FireBow extends ActiveAbility {
	/** The visual flag: the bow forms, an arrow sits on the string, the string is drawn, a new arrow is forming. */
	public static final int FORMING = 1, NOCKED = 2, DRAWING = 3, RELOADING = 4;
	private int state;
	private int drawStart;
	private int reloadAt;
	private boolean nocking;
	/** The right button is down (a press during the reload draws as soon as the new arrow is on the string). */
	private boolean rightHeld;
	private boolean fullCued;
	private float shotCharge;

	FireBow(Bender bender) {
		super(bender, Abilities.FIRE_BOW);
	}

	@Override
	public boolean wantsRightPress(boolean sneaking) {
		return !sneaking;
	}

	@Override
	public int pressHoldTicks() {
		// the gameplay test and animtest hold the string this long before they let go
		return cfg().i("maxChargeTicks") * 3 / 4;
	}

	@Override
	protected void onStart() {
		state = FORMING;
		setVisual(FORMING);
		playAnim("fire/fire_bow_form");
		Fx.send(level(), "fire.bow_form", entity().position(), Vec3.ZERO, cfg().i("formTicks"), FireCombat.color(bender));
	}

	@Override
	protected void onEvent(String event) {
		switch (event) {
			case "release" -> loose();
			case "recover" -> {
				if (state == RELOADING) playAnim("fire/fire_bow_reload");
			}
			case "nock" -> nocked();
			default -> {
			}
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (state == FORMING && age >= c.i("formTicks")) nocked();
		if (state == RELOADING && !nocking && age >= reloadAt - c.i("nockTicks")) {
			nocking = true;
			playAnim("fire/fire_bow_nock");
		}
		if (state == DRAWING && !fullCued && age - drawStart >= c.i("maxChargeTicks")) {
			fullCued = true;
			cue("fire.bow_full");
		}
	}

	private void nocked() {
		if (state != FORMING && state != RELOADING) return;
		nocking = false;
		state = NOCKED;
		setVisual(NOCKED);
		if (rightHeld) draw();
		else playAnim("fire/fire_bow_hold");
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.RIGHT_PRESS) {
			rightHeld = true;
			if (state == NOCKED) draw();
		} else if (action == InputAction.RIGHT_RELEASE) {
			rightHeld = false;
			if (state == DRAWING) letGo();
		}
	}

	private void draw() {
		state = DRAWING;
		drawStart = age;
		fullCued = false;
		setVisual(DRAWING);
		playAnim("fire/fire_bow_draw");
	}

	/** Let go of the string: a short draw puts the arrow back at rest, a real one looses it. */
	private void letGo() {
		ConfigTree.Section c = cfg();
		int drawn = age - drawStart;
		if (drawn < c.i("minChargeTicks")) {
			state = NOCKED;
			setVisual(NOCKED);
			playAnim("fire/fire_bow_hold");
			return;
		}
		if (!harmless() && !spend(c.f("shotStaminaCost"))) {
			// too tired to loose it: the arrow stays on the string
			state = NOCKED;
			setVisual(NOCKED);
			cue("fire.bow_fizzle");
			playAnim("fire/fire_bow_hold");
			return;
		}
		int span = Math.max(1, c.i("maxChargeTicks") - c.i("minChargeTicks"));
		shotCharge = Mth.clamp((drawn - c.i("minChargeTicks")) / (float) span, 0f, 1f);
		state = RELOADING;
		reloadAt = age + c.i("reloadTicks");
		nocking = false;
		setVisual(RELOADING);
		playAnim("fire/fire_bow_release");
	}

	/** The shot (on the release animation's frame): a straight beam out to the range or the first block. */
	private void loose() {
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		LivingEntity user = entity();
		float k = shotCharge;
		Vec3 dir = look();
		Vec3 eye = user.getEyePosition();
		Vec3 from = eye.add(dir.scale(0.7)).add(0, -0.12, 0);
		double range = Mth.lerp(k, c.d("minRange"), c.d("maxRange"));
		HitResult wall = level.clip(new ClipContext(eye, eye.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		boolean blocked = wall.getType() != HitResult.Type.MISS;
		double length = blocked ? wall.getLocation().distanceTo(eye) : range;
		Vec3 end = eye.add(dir.scale(length));
		boolean hit = false;
		if (!harmless()) {
			double radius = c.d("beamRadius");
			float damage = Mth.lerp(k, c.f("minDamage"), c.f("maxDamage"));
			List<LivingEntity> struck = new ArrayList<>();
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(eye, end).inflate(radius + 1),
					e -> e != user && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(user, e))) {
				// the nearest point of the beam to the creature's body
				AABB box = e.getBoundingBox().inflate(radius);
				if (box.contains(eye) || box.clip(eye, end).isPresent()) struck.add(e);
			}
			// it runs through them front to back (each one once)
			struck.sort(Comparator.comparingDouble(e -> e.distanceToSqr(eye)));
			for (LivingEntity e : struck) {
				if (FireCombat.burn(bender, e, def, damage, c.f("igniteSeconds"), dir, c.d("knockback"), 0.05, false) > 0) hit = true;
			}
		}
		Fx.send(level, "fire.bow_beam", from, end.subtract(from), k, FireCombat.color(bender));
		if (blocked) {
			Fx.send(level, "fire.bow_impact", end, dir.scale(-1), 0.6f + 0.6f * k, FireCombat.color(bender));
			BendingSounds.play(level, end, "fire.bow_hit", 0.6f + 0.4f * k);
			TempLights.light(level, end.subtract(dir.scale(0.4)), FireCombat.lightLevel(), c.i("lingerTicks") + 10);
		}
		TempLights.light(level, eye.add(dir.scale(Math.min(length, 3))), FireCombat.lightLevel(), c.i("lingerTicks"));
		fired(hit);
	}

	@Override
	protected void onToggleOff() {
		finish(EndReason.TOGGLED_OFF);
	}

	@Override
	protected void onEnd(EndReason reason) {
		playAnim("fire/fire_bow_off");
		Fx.send(level(), "fire.bow_off", entity().position(), Vec3.ZERO, 1f, FireCombat.color(bender));
		startCooldown();
	}
}
