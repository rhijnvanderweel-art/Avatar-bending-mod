package com.avatarbending.ability.elite;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.earth.EarthCombat;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;

/**
 * Elite earth 4, Crushing Walls (tap): two walls of rock ({@code wallLength} long, {@code wallHeight} high) tear out of
 * the ground {@code distance} blocks in front of the bender, {@code gap} apart on either side of where they look, then
 * the bender claps them together: whoever stands between them is crushed ({@code damage}). The slam shakes the ground,
 * and the bender and every player caught see silhouette impact frames.
 */
final class CrushingWalls extends EliteAbility {
	private Vec3 centre;
	private Vec3 dir;
	private int risen = -1;
	private boolean slammed;

	CrushingWalls(Bender bender) {
		super(bender, Abilities.ELITE_CRUSHING_WALLS);
	}

	@Override
	protected void onStart() {
		playAnim("elite/earth_walls");
	}

	@Override
	protected void onEvent(String event) {
		ConfigTree.Section c = cfg();
		if (event.equals("rise") && risen < 0) {
			// the walls are real blocks on the world's grid (decision 120): they face the nearest compass direction
			Vec3 look = lookFlat();
			dir = Math.abs(look.x) > Math.abs(look.z) ? new Vec3(Math.signum(look.x), 0, 0) : new Vec3(0, 0, Math.signum(look.z) == 0 ? 1 : Math.signum(look.z));
			centre = groundUnder(entity().position().add(dir.scale(c.d("distance"))).add(0, 1, 0), 6);
			risen = age;
			int ground = EarthCombat.stateId(level().getBlockState(BlockPos.containing(centre).below()));
			Fx.send(level(), "elite.crush_walls", centre, dir, (float) c.d("gap"), ground);
			BendingSounds.play(level(), centre, "elite.walls_rise", 1.5f);
		} else if (event.equals("release") && risen >= 0 && !slammed) {
			slam(c);
		}
	}

	private void slam(ConfigTree.Section c) {
		slammed = true;
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		double halfLen = c.d("wallLength") / 2, half = c.d("gap");
		AABB box = new AABB(centre, centre).inflate(Math.abs(side.x) * half + Math.abs(dir.x) * halfLen + 0.5, 0,
				Math.abs(side.z) * half + Math.abs(dir.z) * halfLen + 0.5).expandTowards(0, c.d("wallHeight"), 0);
		BendingSounds.play(level(), centre, "elite.walls_slam", 2.6f);
		shake(centre, 36, c.f("shake"), 16);
		List<LivingEntity> caught = new ArrayList<>();
		for (LivingEntity e : level().getEntitiesOfClass(LivingEntity.class, box, e -> e != entity() && e.isAlive())) {
			Vec3 rel = e.position().subtract(centre);
			if (Math.abs(rel.dot(side)) > half + 0.5 || Math.abs(rel.dot(dir)) > halfLen + 0.5) continue;
			if (hit(e, BendingDamage.Kind.EARTH, c.f("damage"), dir, 0.2, 0.3) > 0) caught.add(e);
		}
		// silhouette impact frames for the bender and every player caught between the walls
		if (!harmless()) {
			int frames = c.i("impactFrames");
			for (LivingEntity e : caught.isEmpty() ? List.<LivingEntity>of() : caught) {
				Vec3 at = entity().position();
				Payloads.Fx fx = new Payloads.Fx("elite.silhouette", at.x, at.y, at.z, 0, 0, 0, frames, e.getId(), entity().getId());
				if (bender.player() != null) ServerNet.send(bender.player(), fx);
				if (e instanceof ServerPlayer p) ServerNet.send(p, fx);
			}
			if (caught.isEmpty()) silhouette(null, frames);
		}
		fired(!caught.isEmpty());
		startCooldown();
	}

	@Override
	protected void onTick() {
		if (slammed && age > 20 || age > 80) finish(EndReason.FINISHED);
	}
}
