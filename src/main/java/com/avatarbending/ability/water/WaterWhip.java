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
 * Water 3 (toggle): water pulled from a source winds around the bender's arm as a whip (both arms at full moon, drawn
 * for everyone). Left click lashes out where the bender looks; the lash lands after a short delay
 * ({@code strikeDelayTicks}) and soaks whoever it hits (Wet). While the whip is out no other ability can be used. Its
 * cooldown starts when it is put away.
 */
final class WaterWhip extends ActiveAbility {
	private int nextReady;
	private int pendingAt = -1;
	private Vec3 pendingDir;
	private boolean rightArm = true;
	private int strikes;
	private boolean hitAny;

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

	@Override
	protected void onStart() {
		playAnim("water/water_whip_on");
		WaterDraw.draw(bender, def, handPos(0.4));
		setVisual(cfg().b("bothArms") ? 2 : 1);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready")) playAnim("water/water_whip_loop");
	}

	@Override
	protected void onInput(InputAction action) {
		if (action != InputAction.LEFT_PRESS || age < nextReady || pendingAt >= 0) return;
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("strikeCost"))) return;
		boolean both = c.b("bothArms");
		if (both) rightArm = !rightArm;
		pendingDir = look();
		pendingAt = age + c.i("strikeDelayTicks");
		nextReady = age + c.i("strikeTicks");
		strikes++;
		playAnim(rightArm ? "water/water_whip_strike_r" : "water/water_whip_strike_l");
		// the lash itself is drawn by every client from this burst: it uncoils towards where the bender looks
		Fx.send(level(), "water.whip_lash", handPos(0.3), pendingDir, (float) c.d("reach"),
				(rightArm ? 1 : 2) | (fullMoon ? 4 : 0) | (c.i("strikeDelayTicks") << 4));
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
		Vec3 from = user.getEyePosition().add(0, -0.3, 0);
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
