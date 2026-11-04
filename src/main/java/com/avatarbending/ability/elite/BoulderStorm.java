package com.avatarbending.ability.elite;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.Aim;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite earth 1, Boulder Storm (tap): instead of one boulder, a stomp tears four out of the ground round the bender,
 * floating there ({@code floatTicks}). A left click sends the one nearest the crosshair flying where the bender looks;
 * holding left click ({@code volleyHoldTicks}) sends all that are left there at once. It ends when every boulder is
 * thrown and has landed, or the rest sink back.
 */
final class BoulderStorm extends EliteAbility {
	private final List<EarthBoulder> boulders = new ArrayList<>();
	private final List<EarthBoulder> thrown = new ArrayList<>();
	private int pressedAt = -1;
	private boolean volley;

	BoulderStorm(Bender bender) {
		super(bender, Abilities.ELITE_BOULDER_STORM);
	}

	@Override
	public boolean wantsLeftClick() {
		return !boulders.isEmpty();
	}

	@Override
	protected void onStart() {
		playAnim("elite/earth_boulders");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || !boulders.isEmpty() || !thrown.isEmpty()) return;
		ConfigTree.Section c = cfg();
		Vec3 f = lookFlat(), side = new Vec3(-f.z, 0, f.x);
		float size = c.f("size");
		double[][] spots = {{-1.6, 0.6, 1.9}, {1.6, 0.6, 1.9}, {-2.4, -0.8, 1.3}, {2.4, -0.8, 1.3}};
		for (double[] s : spots) {
			Vec3 spot = entity().position().add(side.scale(s[0])).add(f.scale(s[1]));
			Vec3 ground = groundUnder(level(), spot, 4);
			Vec3 anchor = ground.add(0, size * 0.5 + s[2], 0);
			boulders.add(EarthBoulder.raise(bender, def, harmless(), ground.add(0, -size * 0.5, 0), anchor, size, c.i("floatTicks")));
			Fx.send(level(), "earth.rise", ground, Vec3.ZERO, size,
					com.avatarbending.ability.earth.EarthCombat.stateId(level().getBlockState(net.minecraft.core.BlockPos.containing(ground).below())));
		}
		BendingSounds.play(level(), entity().position(), "elite.boulders_rise", 1.3f);
		setVisual(1);
	}

	@Override
	protected void onInput(InputAction action) {
		if (boulders.isEmpty()) return;
		if (action == InputAction.LEFT_PRESS) {
			pressedAt = age;
			volley = false;
		} else if (action == InputAction.LEFT_RELEASE && pressedAt >= 0) {
			if (!volley) throwOne(nearestToAim());
			pressedAt = -1;
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (pressedAt >= 0 && !volley && age - pressedAt >= c.i("volleyHoldTicks")) {
			volley = true;
			Vec3 point = aimPoint(c.d("range"));
			for (EarthBoulder b : new ArrayList<>(boulders)) throwAt(b, point);
			BendingSounds.play(level(), entity().position(), "elite.boulders_volley", 1.4f);
		}
		boulders.removeIf(b -> b.isRemoved() || !b.floating());
		thrown.removeIf(b -> b.isRemoved());
		if (boulders.isEmpty() && thrown.isEmpty() && age > 30) finish(EndReason.FINISHED);
	}

	private EarthBoulder nearestToAim() {
		Vec3 eye = entity().getEyePosition(), look = look();
		EarthBoulder best = null;
		double bestDot = -2;
		for (EarthBoulder b : boulders) {
			if (!b.floating()) continue;
			double dot = b.position().subtract(eye).normalize().dot(look);
			if (dot > bestDot) {
				bestDot = dot;
				best = b;
			}
		}
		return best;
	}

	private void throwOne(EarthBoulder b) {
		if (b == null) return;
		throwAt(b, aimPoint(cfg().d("range")));
		playAnim("earth/boulder_throw");
	}

	private void throwAt(EarthBoulder b, Vec3 point) {
		ConfigTree.Section c = cfg();
		boulders.remove(b);
		thrown.add(b);
		Vec3 dir = point.subtract(b.position());
		if (dir.lengthSqr() < 0.25) dir = look();
		cue("earth.boulder_throw");
		boolean harmless = harmless();
		b.launch(dir.normalize(), c.d("speed"), c.d("range"), (at, direct) -> impact(c, at, direct, harmless));
		fired(false);
		if (boulders.isEmpty()) setVisual(0);
	}

	/** Where the crosshair points: the first creature or block on the sight line, else the end of the reach. */
	private Vec3 aimPoint(double range) {
		Vec3 eye = entity().getEyePosition();
		Vec3 point = eye.add(look().scale(range));
		BlockHitResult block = Aim.block(entity(), range, false);
		if (block != null) point = block.getLocation();
		LivingEntity target = Aim.entity(entity(), range, 2.0, e -> true);
		if (target != null) {
			Vec3 centre = target.position().add(0, target.getBbHeight() * 0.5, 0);
			if (centre.distanceToSqr(eye) < point.distanceToSqr(eye)) point = centre;
		}
		return point;
	}

	private void impact(ConfigTree.Section c, Vec3 at, LivingEntity direct, boolean harmless) {
		Fx.send(level(), "earth.shatter", at, Vec3.ZERO, c.f("size"), 0);
		BendingSounds.play(level(), at, "earth.boulder_impact", 1.1f);
		if (harmless) return;
		if (direct != null) hit(direct, BendingDamage.Kind.EARTH, c.f("damage"), direct.position().subtract(entity().position()),
				c.d("knockback"), c.d("knockbackUp"));
		for (LivingEntity e : around(at, 1.8)) {
			if (e != direct) hit(e, BendingDamage.Kind.EARTH, c.f("damage") * 0.4f, e.position().subtract(at), c.d("knockback") * 0.5, 0.2);
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		for (EarthBoulder b : boulders) {
			if (!b.isRemoved()) b.sink();
		}
		startCooldown();
	}
}
