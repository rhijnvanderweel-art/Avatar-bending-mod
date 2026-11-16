package com.avatarbending.ability.air;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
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
import com.avatarbending.util.Motion;

/**
 * Air 2 (hold, empty hand): a horizontal vortex along the bender's aim. Creatures and items it catches are held on the
 * beam where they were caught and swing along with it when the bender looks elsewhere. Since decision 121 it no longer
 * drags them in by itself: the mouse wheel moves them along the beam (up: further away, down: closer, {@code scrollStep}
 * blocks a notch), never closer than {@code holdDistance} nor further than the beam reaches ({@code range}).
 */
final class VortexBeam extends ActiveAbility {
	private final List<Entity> caught = new ArrayList<>();
	/** How far along the beam each caught one is held. */
	private final Map<Entity, Double> holdAt = new HashMap<>();
	private boolean looping;

	VortexBeam(Bender bender) {
		super(bender, Abilities.VORTEX_BEAM);
	}

	@Override
	protected void onStart() {
		playAnim("air/vortex_beam_start");
		setVisual(1);
	}

	@Override
	protected void onEvent(String event) {
		if (event.equals("ready") && !looping) {
			looping = true;
			playAnim("air/vortex_beam_loop");
		}
	}

	@Override
	protected void onInput(InputAction action) {
		if (action != InputAction.SCROLL_UP && action != InputAction.SCROLL_DOWN) return;
		ConfigTree.Section c = cfg();
		double step = (action == InputAction.SCROLL_UP ? 1 : -1) * c.d("scrollStep");
		boolean moved = false;
		for (Entity e : caught) {
			double before = holdAt.getOrDefault(e, c.d("holdDistance"));
			double after = Math.max(c.d("holdDistance"), Math.min(c.d("range"), before + step));
			holdAt.put(e, after);
			moved |= after != before;
		}
		if (moved) cue(step > 0 ? "air.vortex_push" : "air.vortex_pull");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		LivingEntity user = entity();
		Vec3 eye = user.getEyePosition();
		Vec3 dir = look();
		double range = c.d("range");
		double radius = c.d("radius");
		caught.removeIf(e -> !e.isAlive() || e.distanceTo(user) > range + 3);
		if (caught.size() < c.i("maxTargets")) {
			Vec3 end = eye.add(dir.scale(range));
			for (Entity e : level().getEntities(user, new AABB(eye, end).inflate(radius),
					e -> (e instanceof LivingEntity || e instanceof ItemEntity) && e.isAlive() && !e.isSpectator() && !caught.contains(e)
							&& !BendingDamage.sameRide(user, e))) {
				Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
				double along = center.subtract(eye).dot(dir);
				if (along < 0 || along > range) continue;
				if (center.distanceTo(eye.add(dir.scale(along))) > radius + e.getBbWidth() * 0.5) continue;
				if (blocked(eye, center)) continue; // walls (a Stone Wall too) stop the beam
				caught.add(e);
				// held where it was caught, on the beam
				holdAt.put(e, Math.max(c.d("holdDistance"), Math.min(range, along)));
				if (caught.size() >= c.i("maxTargets")) break;
			}
		}
		double speed = c.d("pullSpeed");
		caught.removeIf(e -> blocked(eye, e.position().add(0, e.getBbHeight() * 0.5, 0)));
		holdAt.keySet().retainAll(caught);
		if (harmless()) return; // the animtest loop shows the beam, it moves nobody
		for (Entity e : caught) {
			Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
			double dist = holdAt.getOrDefault(e, center.distanceTo(eye));
			Vec3 goal = eye.add(dir.scale(dist));
			Vec3 delta = goal.subtract(center);
			double len = delta.length();
			Vec3 v = len > speed * 1.6 ? delta.scale(speed * 1.6 / len) : delta.scale(0.6);
			Motion.set(e, v);
			e.resetFallDistance();
		}
	}
	private boolean blocked(Vec3 eye, Vec3 to) {
		return level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity())).getType()
				!= HitResult.Type.MISS;
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("upper");
		playAnim("air/vortex_beam_end");
		cue("air.vortex_end");
		if (age > 4) fired(!caught.isEmpty());
		startCooldown();
	}
}
