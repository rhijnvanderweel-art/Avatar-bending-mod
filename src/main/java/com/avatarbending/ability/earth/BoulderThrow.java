package com.avatarbending.ability.earth;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.BlockJobs;

/**
 * Earth 2 (tap, base slot): a stomp raises a boulder out of the ground where the bender stood; it floats there while
 * the bender moves around. Left click while looking at it throws it straight where the bender looks. Only one boulder
 * at a time: the ability stays active until the boulder is thrown or sinks back ({@code floatTicks}), then the
 * cooldown starts.
 */
final class BoulderThrow extends ActiveAbility {
	/** When the hands have heaved it up and go over to bearing it (decision 139), in ticks since the start. */
	private static final int BORNE = 14;
	private static final String HOLD = "earth/boulder_hold";
	private EarthBoulder boulder;
	private boolean thrown;

	BoulderThrow(Bender bender) {
		super(bender, Abilities.BOULDER_THROW);
	}

	@Override
	public boolean wantsLeftClick() {
		return boulder != null && !thrown;
	}

	@Override
	protected void onStart() {
		playAnim("earth/boulder_raise");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || boulder != null) return;
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		Vec3 spot = entity().position().add(lookFlat().scale(1.4));
		BlockPos ground = EarthCombat.groundNear(level, BlockPos.containing(spot), 4);
		Vec3 base = ground == null ? spot : new Vec3(spot.x, ground.getY() + 1.0, spot.z);
		float size = c.f("size");
		boulder = EarthBoulder.raise(bender, def, harmless(), base.add(0, -size * 0.5, 0), base.add(0, size * 0.5 + 0.8, 0), size,
				c.i("floatTicks"));
		// decision 131: made of the ground it came out of
		if (ground != null) boulder.setMaterial(EarthCombat.stateId(level.getBlockState(ground)));
		if (ground != null) Fx.send(level, "earth.rise", base, Vec3.ZERO, size, EarthCombat.stateId(level.getBlockState(ground)));
		setVisual(1);
	}

	@Override
	protected void onInput(InputAction action) {
		if (action != InputAction.LEFT_PRESS || boulder == null || thrown || !boulder.floating()) return;
		ConfigTree.Section c = cfg();
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 to = boulder.position().subtract(eye);
		if (to.length() > c.d("aimRange")) return;
		double angle = Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, to.normalize().dot(look())))));
		if (angle > c.d("aimDegrees") && !harmless()) return;
		thrown = true;
		setVisual(0);
		playAnim("earth/boulder_throw");
		cue("earth.boulder_throw");
		Bender owner = bender;
		boolean harmless = harmless();
		int material = boulder.material();
		boulder.launch(aimFrom(boulder.position(), c.d("range")), c.d("speed"), c.d("range"),
				(at, direct) -> impact(owner, harmless, c, at, direct, material));
		fired(false);
	}

	/**
	 * Direction from the boulder to what the crosshair points at (the first creature or block on the sight line), so
	 * the boulder flies exactly where the bender looks even though it starts beside their eyes.
	 */
	private Vec3 aimFrom(Vec3 from, double range) {
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 point = eye.add(look().scale(range));
		BlockHitResult block = Aim.block(user, range, false);
		if (block != null) point = block.getLocation();
		LivingEntity target = Aim.entity(user, range, 2.0, e -> true);
		if (target != null) {
			Vec3 center = target.position().add(0, target.getBbHeight() * 0.5, 0);
			if (center.distanceToSqr(eye) < point.distanceToSqr(eye)) point = center;
		}
		Vec3 dir = point.subtract(from);
		return dir.lengthSqr() < 0.25 ? look() : dir.normalize();
	}

	/** The thrown boulder shatters: a direct hit takes the full blow, a few blocks where it lands break. */
	private void impact(Bender owner, boolean harmless, ConfigTree.Section c, Vec3 at, LivingEntity direct, int material) {
		ServerLevel level = level();
		Fx.send(level, "earth.shatter", at, Vec3.ZERO, c.f("size"), material);
		BendingSounds.play(level, at, "earth.boulder_impact", 1f);
		if (direct != null) {
			Vec3 dir = direct.position().subtract(owner.entity().position());
			float dealt = EarthCombat.hit(owner, direct, def, c.f("damage"), dir, c.d("knockback"), c.d("knockbackUp"), harmless);
			if (dealt > 0 && owner.player() != null) Progression.awardHit(owner.player(), def);
		}
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(1.6),
				e -> e != direct && e != owner.entity() && e.isAlive())) {
			EarthCombat.hit(owner, e, def, c.f("damage") * 0.35f, e.position().subtract(at), c.d("knockback") * 0.5, 0.2, harmless);
		}
		if (harmless || !c.b("breaksBlocks")) return;
		BlockPos center = BlockPos.containing(at);
		int broken = 0;
		for (BlockPos p : BlockPos.betweenClosed(center.offset(-1, -1, -1), center.offset(1, 1, 1))) {
			if (broken >= c.i("blocksBroken")) break;
			if (level.getRandom().nextFloat() < 0.6f && BlockJobs.breakable(level, p, level.getBlockState(p), EarthCombat.hardnessLimit(c))) {
				BlockJobs.cut(level, p.immutable(), EarthCombat.hardnessLimit(c));
				broken++;
			}
		}
	}

	@Override
	protected void onTick() {
		if (boulder == null) {
			if (age > 30) finish(EndReason.FINISHED);
			return;
		}
		if (age == BORNE && !thrown) playAnim(HOLD);
		// one boulder at a time: the ability (and so the cooldown) waits until the thrown boulder has landed too
		if (thrown ? boulder.isRemoved() : boulder.isRemoved() || !boulder.floating()) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		if (!thrown) {
			AnimationSync.stopIfPlaying(entity(), HOLD);
			if (boulder != null && !boulder.isRemoved()) boulder.sink();
			if (boulder != null) fired(false);
		}
		startCooldown();
	}
}
