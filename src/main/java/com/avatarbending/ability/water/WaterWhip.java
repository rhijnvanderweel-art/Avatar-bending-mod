package com.avatarbending.ability.water;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.water.WaterCombat;
import com.avatarbending.water.WaterDraw;

/**
 * Water 3 (toggle): water pulled from a source winds around the bender's arm as a whip (drawn for everyone). Left click
 * lashes out where the bender looks; the lash leaves from the hand it is wound around (decision 115: it used to start at
 * the face), lands after a short delay ({@code strikeDelayTicks}) and soaks whoever it hits (Wet). While the whip is out
 * no other ability can be used. Its cooldown starts when it is put away.
 * <p>
 * Full moon (decision 115): instead of a whip, water tentacles coil around both arms and reach far out, like an
 * octopus's. Left click runs a four-strike combo made in Blender (right slap, left backhand, double slam, spinning sweep):
 * the tentacles do not pierce a line like the whip but slap down where the bender looks, hitting everyone around that
 * spot ({@code slapRadius}) hard and throwing them; the last strike sweeps everyone within {@code spinRadius}.
 */
final class WaterWhip extends ActiveAbility {
	private int nextReady;
	private int pendingAt = -1;
	private Vec3 pendingDir;
	private boolean rightArm = true;
	private int strikes;
	private boolean hitAny;
	/** Full moon: the next combo strike (0-3), when the last one was, and the one waiting for its "hit" frame. */
	private int comboStep;
	private int lastStrike = -1000;
	private int pendingStep = -1;

	WaterWhip(Bender bender) {
		super(bender, Abilities.WATER_WHIP);
	}

	@Override
	public boolean exclusive() {
		return true;
	}

	@Override
	public boolean wantsLeftClick() {
		return true;
	}

	private boolean tentacles() {
		return cfg().b("tentacles");
	}

	@Override
	protected void onStart() {
		playAnim("water/water_whip_on");
		WaterDraw.draw(bender, def, armHand(true));
		setVisual(tentacles() ? 3 : 1);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim(tentacles() ? "water/tentacle_loop" : "water/water_whip_loop");
		if (event.equals("hit") && pendingStep >= 0) {
			int step = pendingStep;
			pendingStep = -1;
			slap(step);
		}
	}

	/** Where the whip leaves the bender: the hand of the arm it is wound around, not the face. */
	private Vec3 armHand(boolean right) {
		LivingEntity e = entity();
		double yaw = Math.toRadians(e.yBodyRot);
		Vec3 forward = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		Vec3 side = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		return e.position().add(0, e.getBbHeight() * 0.7, 0).add(side.scale(right ? 0.38 : -0.38)).add(forward.scale(0.35));
	}

	/** From the hand towards the spot the bender looks at, {@code reach} away. */
	private Vec3 aimFrom(Vec3 hand, double reach) {
		Vec3 target = entity().getEyePosition().add(look().scale(reach));
		Vec3 d = target.subtract(hand);
		return d.lengthSqr() < 1e-4 ? look() : d.normalize();
	}

	@Override
	protected void onInput(InputAction action) {
		if (action != InputAction.LEFT_PRESS || age < nextReady || pendingAt >= 0 || pendingStep >= 0) return;
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("strikeCost"))) return;
		strikes++;
		if (tentacles()) {
			// the combo goes on while the strikes keep coming; a pause starts it again from the first
			if (age - lastStrike > c.i("comboResetTicks")) comboStep = 0;
			pendingStep = comboStep;
			comboStep = (comboStep + 1) % 4;
			lastStrike = age;
			nextReady = age + c.i("comboTicks");
			playAnim("water/tentacle_combo_" + (pendingStep + 1));
			return;
		}
		Vec3 hand = armHand(rightArm);
		pendingDir = aimFrom(hand, c.d("reach"));
		pendingAt = age + c.i("strikeDelayTicks");
		nextReady = age + c.i("strikeTicks");
		playAnim(rightArm ? "water/water_whip_strike_r" : "water/water_whip_strike_l");
		// the lash itself is drawn by every client from this burst: it uncoils from the hand towards where the bender looks
		Fx.send(level(), "water.whip_lash", hand, pendingDir, (float) c.d("reach"), (rightArm ? 1 : 2) | (c.i("strikeDelayTicks") << 4));
	}

	/**
	 * A tentacle strike lands: steps 0-2 slap the spot the bender looks at (the first creature along the look, or the
	 * ground or wall it meets, within reach), hitting everyone around it; step 3 sweeps everyone around the bender.
	 */
	private void slap(int step) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 dir = look();
		double reach = c.d("reach");
		Vec3 impact;
		double radius;
		float damage = c.f("slapDamage");
		if (step == 3) {
			impact = user.position().add(0, 1, 0);
			radius = c.d("spinRadius");
		} else {
			Vec3 to = eye.add(dir.scale(reach));
			BlockHitResult wall = level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			impact = wall.getType() == HitResult.Type.MISS ? to : wall.getLocation();
			double best = impact.distanceTo(eye);
			for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, impact).inflate(1.5),
					e -> e != user && e.isAlive() && !e.isSpectator())) {
				Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
				double along = center.subtract(eye).dot(dir);
				if (along <= 0 || along >= best || distanceToSegment(center, eye, impact) > 1.2 + e.getBbWidth() * 0.5) continue;
				best = along;
				impact = center;
			}
			radius = c.d("slapRadius") * (step == 2 ? 1.5 : 1.0);
			if (step == 2) damage *= c.f("slamMultiplier");
		}
		// which arms' tentacles strike, for the clients: 1 right, 2 left, 3 both, 8 the spin
		int arms = switch (step) {
			case 0 -> 1;
			case 1 -> 2;
			case 2 -> 3;
			default -> 8;
		};
		Fx.send(level(), "water.tentacle_slap", impact, impact.subtract(user.position()), (float) radius, arms);
		cue(step == 3 ? "water.tentacle_sweep" : "water.tentacle_slap");
		boolean hit = false;
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(impact, impact).inflate(radius + 1),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			if (center.distanceTo(impact) > radius + e.getBbWidth() * 0.5) continue;
			// slaps throw sideways the way the arm swings; the slam bounces up; the spin throws outwards
			Vec3 push = switch (step) {
				case 0 -> side.scale(-1).add(dir.scale(0.5));
				case 1 -> side.add(dir.scale(0.5));
				case 2 -> dir;
				default -> center.subtract(user.position());
			};
			push = new Vec3(push.x, 0, push.z);
			if (push.lengthSqr() < 1e-4) push = dir;
			if (WaterCombat.hit(bender, e, def, damage, push.normalize(), c.d("slapKnockback"), c.d("slapLift") * (step == 2 ? 1.6 : 1),
					harmless()) > 0) {
				WaterCombat.soak(e, c.f("wetSeconds"), harmless());
				hit = true;
			}
		}
		if (!harmless()) WaterCombat.quench(level(), new AABB(impact, impact).inflate(radius));
		if (hit && !hitAny) {
			hitAny = true;
			if (bender.player() != null) Progression.awardHit(bender.player(), def);
		}
	}

	@Override
	protected void onTick() {
		if (age > cfg().i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (pendingAt >= 0 && age >= pendingAt) {
			pendingAt = -1;
			lash(pendingDir);
		}
	}

	/** The tip of the whip arrives: everyone along it is hit and soaked; a wall stops it short. */
	private void lash(Vec3 dir) {
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 from = armHand(rightArm);
		Vec3 to = from.add(dir.scale(c.d("reach")));
		BlockHitResult wall = level().clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
		if (wall.getType() != HitResult.Type.MISS) to = wall.getLocation();
		double r = c.d("hitRadius");
		boolean hit = false;
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(r + 0.5),
				e -> e != user && e.isAlive() && !e.isSpectator())) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			if (distanceToSegment(center, from, to) > r + e.getBbWidth() * 0.5) continue;
			if (WaterCombat.hit(bender, e, def, c.f("damage"), dir, c.d("knockback"), c.d("knockbackUp"), harmless()) > 0) {
				WaterCombat.soak(e, c.f("wetSeconds"), harmless());
				Fx.send(level(), "water.splash", center, dir.scale(-1), 1f, 0);
				cue("water.whip_hit");
				hit = true;
			}
		}
		if (!harmless()) WaterCombat.quench(level(), new AABB(from, to).inflate(0.6));
		if (wall.getType() != HitResult.Type.MISS) Fx.send(level(), "water.splash", to, dir.scale(-1), 0.7f, 0);
		if (hit && !hitAny) {
			hitAny = true;
			if (bender.player() != null) Progression.awardHit(bender.player(), def);
		}
	}

	private static double distanceToSegment(Vec3 p, Vec3 a, Vec3 b) {
		Vec3 ab = b.subtract(a);
		double len = ab.lengthSqr();
		if (len < 1e-6) return p.distanceTo(a);
		double t = Math.max(0, Math.min(1, p.subtract(a).dot(ab) / len));
		return p.distanceTo(a.add(ab.scale(t)));
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("overlay");
		stopAnim("upper");
		playAnim("water/water_whip_off");
		cue("water.whip_off");
		Fx.send(level(), "water.splash", entity().position().add(0, 0.2, 0), new Vec3(0, 1, 0), 1f, 0);
		if (strikes > 0) fired(hitAny);
		startCooldown();
	}
}
