package com.avatarbending.ability.avatar;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.Beams;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.world.BlockJobs;

/**
 * Gale Cannon (Avatar State, air 7-9; decisions 109, 121). Pressed once, a cutscene on the avatar's screen shows all the
 * air around being dragged into their hands ({@code chargeTicks}): streams spiralling in from far off, rings of wind
 * collapsing on them, a knot of air growing in the hands, seen by everyone near. Then they have {@code aimTicks} (two
 * seconds) to turn where they want it while the ground shakes harder and harder ({@code aimShake}), and it fires by
 * itself. The beam is almost instant: {@code range} blocks in any
 * direction, straight through shields, guards and blocks, tearing out everything but the hardest blocks along its
 * {@code blockRadius} and slamming whatever stands in its {@code beamRadius}. The whole area shakes.
 * <p>
 * The beam then stays in the air for {@code beamTicks} (decision 115) as one of the clashing beams: if another bender's
 * beam meets it (or is already coming at the avatar when they fire, in which case the instant blast is held back), a
 * {@link Beams beam clash} decides it.
 */
final class GaleCannon extends AvatarMove {
	private boolean aiming;
	private boolean firing;
	private int fireStart;
	private Vec3 fireDir;

	GaleCannon(Bender bender) {
		super(bender, Abilities.GALE_CANNON);
	}

	@Override
	protected void begin() {
		ConfigTree.Section c = cfg();
		cutscene("gale_cannon", c.i("chargeTicks"));
		holdStill(true);
		playAnim("avatar/gale_cannon_charge");
		setVisual(1);
		// the gathering everyone sees, following the avatar's hands (seed: who; colour: the charge, scale: the aim)
		farFx(level(), "air.gale_cannon_vortex", handPos(0.6), Vec3.ZERO, c.i("aimTicks"), c.i("chargeTicks"), 96, entity().getId());
		cue("air.gale_cannon_gather");
	}

	@Override
	public boolean wantsRightPress(boolean sneaking) {
		return true;
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (firing) {
			if (age - fireStart > c.i("beamTicks") && !Beams.clashing(this)) {
				finish(EndReason.FINISHED);
				return;
			}
			Vec3 dir = Beams.direction(this, fireDir);
			Vec3 from = entity().getEyePosition().add(dir.scale(0.8));
			Beams.update(this, entity(), def, from, dir, c.d("range"), c.d("beamRadius"), false);
			if (Beams.clashing(this)) setVisual(4);
			return;
		}
		if (!aiming) {
			if (age % 3 == 0) {
				farFx(level(), "air.gale_cannon_gather", handPos(0.6), Vec3.ZERO, 1f + age / (float) c.i("chargeTicks"), 0, 64);
			}
			if (age >= c.i("chargeTicks")) {
				aiming = true;
				holdStill(false);
				playAnim("avatar/gale_cannon_aim");
				setVisual(2);
			}
		} else if (age >= c.i("chargeTicks") + c.i("aimTicks")) {
			fire();
		} else if ((age - c.i("chargeTicks")) % 4 == 0) {
			// the shaking builds from nothing to the moment it fires (decision 121)
			float f = (age - c.i("chargeTicks")) / (float) Math.max(1, c.i("aimTicks"));
			if (!harmless()) Cinematics.shake(level(), entity().position(), c.d("shakeRadius") * 0.5, c.f("aimShake") * f * f, 6);
			if (age - c.i("chargeTicks") == 0) cue("air.gale_cannon_ready");
		}
	}

	@Override
	protected void onInput(InputAction action) {
		// it fires by itself once the aim time is up (decision 121): a press changes nothing
	}

	@Override
	protected void onToggleOff() {
		// pressing again changes nothing either: the gathered air goes off at the end of the aim time
	}

	private void fire() {
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		LivingEntity user = entity();
		Vec3 dir = look();
		Vec3 from = user.getEyePosition().add(dir.scale(0.8));
		double range = c.d("range");
		Vec3 to = from.add(dir.scale(range));
		boolean hit = false;
		firing = true;
		fireStart = age;
		fireDir = dir;
		setVisual(3);
		// another beam already coming at the avatar: the two clash instead of the blast going off
		boolean clash = Beams.update(this, user, def, from, dir, range, c.d("beamRadius"), false);
		if (!harmless() && !clash) {
			double beam = c.d("beamRadius");
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(from, to).inflate(beam),
					e -> e != user && e.isAlive() && !e.isSpectator())) {
				Vec3 mid = e.position().add(0, e.getBbHeight() * 0.5, 0);
				double t = Math.max(0, Math.min(range, mid.subtract(from).dot(dir)));
				if (mid.distanceTo(from.add(dir.scale(t))) > beam + e.getBbWidth() * 0.5) continue;
				// the beam goes through every shield and guard: lightning-like damage, but air's own damage type
				if (BendingDamage.pierce(bender, e, def, BendingDamage.Kind.AIR, c.f("damage")) > 0) hit = true;
				BendingDamage.knockback(bender, e, dir, c.d("knockback"), Math.max(0.3, dir.y * c.d("knockback")));
			}
			double r = c.d("blockRadius");
			float hard = (float) c.d("maxHardness");
			int ri = (int) Math.ceil(r);
			for (double t = 1; t <= range; t += 1.0) {
				BlockPos center = BlockPos.containing(from.add(dir.scale(t)));
				for (int dx = -ri; dx <= ri; dx++) {
					for (int dy = -ri; dy <= ri; dy++) {
						for (int dz = -ri; dz <= ri; dz++) {
							if (dx * dx + dy * dy + dz * dz > r * r) continue;
							BlockPos p = center.offset(dx, dy, dz);
							if (!level.getBlockState(p).isAir()) BlockJobs.blast(level, p, hard);
						}
					}
				}
			}
		}
		playAnim("avatar/gale_cannon_fire");
		if (!clash) farFx(level, "air.gale_cannon_beam", from, dir, (float) range, 0, c.d("shakeRadius"));
		cue("air.gale_cannon_fire");
		Cinematics.shake(level, user.position(), c.d("shakeRadius"), 1.4f, 40);
		if (!clash) Cinematics.shake(level, to, c.d("shakeRadius") * 0.6, 1.0f, 30);
		Cinematics.impactFrame(level, user.position(), c.d("shakeRadius") * 0.5, 3);
		fired(hit);
		startCooldown();
	}

	@Override
	protected void end(EndReason reason) {
		Beams.remove(this);
	}
}
