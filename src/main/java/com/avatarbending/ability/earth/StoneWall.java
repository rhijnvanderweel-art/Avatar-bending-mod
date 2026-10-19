package com.avatarbending.ability.earth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.bender.Bender;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.world.TempBlocks;

/**
 * Earth 1 (hold, base slot): both palms push up and a wall of the ground's own material rises row by row from the
 * ground {@code distance} blocks in front, {@code width} wide and {@code height} tall. As real (temporary) blocks it
 * stops every projectile, wave, flame and walker; only lightning passes. Released, it crumbles top-down and every
 * block goes back to exactly what was there.
 */
final class StoneWall extends ActiveAbility {
	private final List<List<BlockPos>> rows = new ArrayList<>();
	private final List<BlockPos> placed = new ArrayList<>();
	private final Map<BlockPos, BlockState> materials = new HashMap<>();
	private int raised;
	private int nextRowAt = -1;
	private boolean looping;

	StoneWall(Bender bender) {
		super(bender, Abilities.STONE_WALL);
	}

	@Override
	protected void onStart() {
		playAnim("earth/stone_wall_start");
	}

	@Override
	protected void onEvent(String event) {
		if (!event.equals("release") || nextRowAt >= 0) return;
		plan();
		nextRowAt = age;
		fired(false);
	}

	/** Columns across the facing direction, each standing on its own ground. */
	private void plan() {
		ConfigTree.Section c = cfg();
		ServerLevel level = level();
		Vec3 dir = lookFlat();
		Vec3 side = new Vec3(-dir.z, 0, dir.x);
		Vec3 center = entity().position().add(dir.scale(c.d("distance")));
		int width = c.i("width");
		int height = c.i("height");
		for (int h = 0; h < height; h++) rows.add(new ArrayList<>());
		for (int i = 0; i < width; i++) {
			double off = i - (width - 1) / 2.0;
			BlockPos col = BlockPos.containing(center.add(side.scale(off)));
			BlockPos ground = EarthCombat.groundNear(level, col, 4);
			if (ground == null) continue;
			BlockState mat = EarthCombat.material(level.getBlockState(ground));
			for (int h = 0; h < height; h++) {
				BlockPos p = ground.above(h + 1);
				rows.get(h).add(p);
				materials.put(p, mat);
			}
			Fx.send(level, "earth.rise", Vec3.atCenterOf(ground.above()), Vec3.ZERO, 1f, EarthCombat.stateId(level.getBlockState(ground)));
		}
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (age > c.i("maxTicks")) {
			finish(EndReason.FINISHED);
			return;
		}
		if (nextRowAt < 0 || raised >= rows.size() || age < nextRowAt) return;
		ServerLevel level = level();
		for (BlockPos p : rows.get(raised)) {
			BlockState mat = materials.get(p);
			if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) continue; // never bury anyone
			if (TempBlocks.place(level, p, mat)) placed.add(p);
		}
		raised++;
		nextRowAt = age + Math.max(1, c.i("riseTicks") / Math.max(1, rows.size()));
		if (raised == 1) {
			stopAnim("upper");
			playAnim("earth/stone_wall_loop");
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		stopAnim("upper");
		playAnim("earth/stone_wall_end");
		ServerLevel level = level();
		if (!placed.isEmpty()) {
			cue("earth.wall_crumble");
			// crumble from the top down over a few ticks
			List<BlockPos> order = new ArrayList<>(placed);
			order.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
			int perTick = Math.max(1, order.size() / Math.max(1, cfg().i("crumbleTicks")));
			for (int i = 0; i < order.size(); i++) {
				BlockPos p = order.get(i);
				com.avatarbending.world.Scheduler.later(1 + i / perTick, () -> TempBlocks.remove(level, p, true));
			}
		}
		startCooldown();
	}
}
