package com.avatarbending.ability.earth;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Progression;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.world.TempBlocks;

/**
 * Earth 1 (hold, base slot): both palms push up and a wall of the ground's own material rises row by row from the
 * ground {@code distance} blocks in front, {@code width} wide and {@code height} tall. As real (temporary) blocks it
 * stops every projectile, wave, flame and walker; only lightning passes. Released, it stands {@code pushWindowTicks}
 * longer, then crumbles top-down and every block goes back to exactly what was there.
 * <p>
 * A left click while it stands (held, or just after letting go) pushes it: the wall slides forward block by block for
 * {@code pushDistance} blocks, each column following the ground one block up or down, hitting and knocking back
 * whoever is in its way, and crumbles where it stops (at its distance, or at anything it cannot pass).
 */
final class StoneWall extends ActiveAbility {
	private final List<List<BlockPos>> rows = new ArrayList<>();
	private final List<BlockPos> placed = new ArrayList<>();
	private final Map<BlockPos, BlockState> materials = new HashMap<>();
	private int raised;
	private int nextRowAt = -1;
	/** After the release: the wall stands until this age (a push is still possible), then crumbles. */
	private int standUntil = -1;

	/** One column of a pushed wall: its blocks bottom to top, standing on the ground at {@code bottom} - 1. */
	private static final class Column {
		int x, z, bottom;
		final List<BlockState> blocks = new ArrayList<>();
		final List<BlockPos> at = new ArrayList<>();
	}

	private List<Column> pushing;
	private int stepX, stepZ;
	private int pushed;
	private int nextStepAt;
	private final Set<UUID> pushHit = new HashSet<>();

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
		// where its pillars stand, and how far each is from the middle one (seen slantwise two may share a block)
		Map<BlockPos, Double> feet = new LinkedHashMap<>();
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
			feet.merge(ground, Math.abs(off), Math::min);
		}
		// decision 139: every pillar is drawn by itself, the middle one shooting up first and highest
		Vec3 middle = null;
		double nearest = Double.MAX_VALUE;
		for (Map.Entry<BlockPos, Double> foot : feet.entrySet()) {
			BlockPos ground = foot.getKey();
			double off = foot.getValue();
			Vec3 at = new Vec3(ground.getX() + 0.5, ground.getY() + 1, ground.getZ() + 0.5);
			Fx.send(level, "earth.column", at, new Vec3(off, height, 0), 1f, EarthCombat.stateId(level.getBlockState(ground)));
			if (off < nearest) {
				nearest = off;
				middle = at;
			}
		}
		if (middle != null) Fx.send(level, "earth.wall", middle, dir, width, 0);
	}

	@Override
	public boolean wantsLeftClick() {
		return pushing == null && !placed.isEmpty();
	}

	@Override
	protected void onInput(InputAction action) {
		if (action == InputAction.LEFT_PRESS && wantsLeftClick()) push();
	}

	@Override
	protected void onRelease() {
		if (pushing != null) return;
		if (placed.isEmpty()) {
			finish(EndReason.RELEASED);
			return;
		}
		// it stands a moment longer: a left click in that time still pushes it
		standUntil = age + cfg().i("pushWindowTicks");
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (pushing != null) {
			if (age >= nextStepAt) step(c);
			return;
		}
		if (age > c.i("maxTicks") || (standUntil >= 0 && age >= standUntil)) {
			finish(EndReason.RELEASED);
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
			setVisual(1); // the left button pushes the wall now (no mining, no attacking)
		}
	}

	// ------------------------------------------------------------------ the push

	private void push() {
		ConfigTree.Section c = cfg();
		if (!harmless() && !spend(c.f("pushCost"))) return;
		Vec3 dir = lookFlat();
		boolean alongX = Math.abs(dir.x) >= Math.abs(dir.z);
		stepX = alongX ? (dir.x >= 0 ? 1 : -1) : 0;
		stepZ = alongX ? 0 : (dir.z >= 0 ? 1 : -1);
		Map<Long, Column> columns = new HashMap<>();
		List<BlockPos> sorted = new ArrayList<>(placed);
		sorted.sort((a, b) -> Integer.compare(a.getY(), b.getY()));
		for (BlockPos p : sorted) {
			Column col = columns.computeIfAbsent(((long) p.getX() << 32) ^ (p.getZ() & 0xffffffffL), k -> {
				Column n = new Column();
				n.x = p.getX();
				n.z = p.getZ();
				n.bottom = p.getY();
				return n;
			});
			col.blocks.add(materials.getOrDefault(p, level().getBlockState(p)));
			col.at.add(p);
		}
		pushing = new ArrayList<>(columns.values());
		for (Column col : pushing) Fx.send(level(), "earth.wall_push", new Vec3(col.x + 0.5, col.bottom, col.z + 0.5), new Vec3(stepX, 0, stepZ), 1f, 0);
		holding = false; // pushed: no more upkeep, and letting go of the button no longer matters
		setVisual(0);
		nextStepAt = age;
		stopAnim("upper");
		playAnim("earth/boulder_throw");
		cue("earth.wave_start");
	}

	/** One block forward: every column moves on (or crumbles where it cannot), hitting whoever is in its way. */
	private void step(ConfigTree.Section c) {
		ServerLevel level = level();
		Vec3 dir = new Vec3(stepX, 0, stepZ);
		List<Column> stopped = new ArrayList<>();
		for (Column col : pushing) {
			for (BlockPos p : col.at) {
				TempBlocks.remove(level, p, false);
				placed.remove(p);
			}
			col.at.clear();
			int nx = col.x + stepX, nz = col.z + stepZ;
			// the next spot's ground, at most one block higher or lower
			BlockPos ground = EarthCombat.groundNear(level, new BlockPos(nx, col.bottom - 2, nz), 1);
			if (ground == null || Math.abs(ground.getY() + 1 - col.bottom) > 1) {
				stopped.add(col);
				continue;
			}
			int bottom = ground.getY() + 1;
			AABB space = new AABB(nx, bottom, nz, nx + 1, bottom + col.blocks.size(), nz + 1);
			for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, space.inflate(0.4),
					e -> e != entity() && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(entity(), e))) {
				if (!pushHit.add(e.getUUID())) {
					// already hit: just keep it ahead of the stone
					BendingDamage.knockback(bender, e, dir, c.d("pushKnockback") * 0.5, 0.1);
					continue;
				}
				if (EarthCombat.hit(bender, e, def, c.f("pushDamage"), dir, c.d("pushKnockback"), c.d("pushKnockbackUp"), harmless()) > 0) {
					cue("earth.wave_hit");
					if (bender.player() != null && pushHit.size() == 1) Progression.awardHit(bender.player(), def);
				}
			}
			boolean blocked = false;
			for (int h = 0; h < col.blocks.size(); h++) {
				BlockPos p = new BlockPos(nx, bottom + h, nz);
				if (!TempBlocks.canPlace(level, p)) {
					blocked = true; // a tree, a house: the column breaks up against it
					break;
				}
				if (!level.getEntitiesOfClass(LivingEntity.class, new AABB(p)).isEmpty()) continue; // never bury anyone
				if (TempBlocks.place(level, p, col.blocks.get(h))) {
					col.at.add(p);
					placed.add(p);
				}
			}
			col.x = nx;
			col.z = nz;
			col.bottom = bottom;
			if (blocked) stopped.add(col);
		}
		for (Column col : stopped) {
			for (BlockPos p : col.at) {
				TempBlocks.remove(level, p, true);
				placed.remove(p);
			}
			pushing.remove(col);
		}
		pushed++;
		nextStepAt = age + Math.max(1, c.i("pushTicksPerBlock"));
		if (pushed >= c.i("pushDistance") || pushing.isEmpty()) finish(EndReason.FINISHED);
	}

	@Override
	protected void onEnd(EndReason reason) {
		if (pushing == null) {
			stopAnim("upper");
			playAnim("earth/stone_wall_end");
		}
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
