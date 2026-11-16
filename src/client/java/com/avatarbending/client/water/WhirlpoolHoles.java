package com.avatarbending.client.water;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

import com.avatarbending.entity.WhirlpoolEntity;

/**
 * Where the sea's own surface is not drawn because a whirlpool's funnel is there instead (decision 129). Every client
 * tick the open whirlpools in view are gathered; the fluid renderer's mixin asks {@link #hides} for every block of water
 * it is about to draw (on the section builder's threads, so the holes are handed over as one immutable array), and the
 * sections round a whirlpool are rebuilt when it opens and when it is gone.
 */
public final class WhirlpoolHoles {
	/** A cylinder of water not drawn: its axis, radius squared and the layers it spans. */
	private record Hole(int id, double x, double z, double r2, int minY, int maxY) {
	}

	private static volatile Hole[] holes = new Hole[0];
	private static final Map<Integer, Hole> LAST = new HashMap<>();

	private WhirlpoolHoles() {
	}

	/** True if the water at {@code pos} is inside an open whirlpool (its funnel is drawn instead). */
	public static boolean hides(BlockPos pos) {
		Hole[] hs = holes;
		if (hs.length == 0) return false;
		for (Hole h : hs) {
			if (pos.getY() < h.minY || pos.getY() > h.maxY) continue;
			double dx = pos.getX() + 0.5 - h.x, dz = pos.getZ() + 0.5 - h.z;
			if (dx * dx + dz * dz < h.r2) return true;
		}
		return false;
	}

	/** Every client tick: which whirlpools are open, and the sections to rebuild where that changed. */
	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Map<Integer, Hole> now = new HashMap<>();
		if (level != null) {
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof WhirlpoolEntity w) || !w.isAlive() || w.strength(0f) <= 0.02f) continue;
				double r = w.radius() * 1.02;
				int top = (int) Math.floor(w.getY()) + 1;
				int bottom = (int) Math.floor(w.getY() - w.depth() * 1.6) - 2;
				Hole old = LAST.get(w.getId());
				// once open, a hole keeps its first place and size (a new one only if the whirlpool moved)
				Hole h = old != null && Math.abs(old.x - w.getX()) < 0.5 && Math.abs(old.z - w.getZ()) < 0.5 ? old
						: new Hole(w.getId(), w.getX(), w.getZ(), r * r, bottom, top);
				now.put(w.getId(), h);
			}
		}
		if (now.equals(LAST)) return;
		for (Map.Entry<Integer, Hole> e : LAST.entrySet()) {
			if (!e.getValue().equals(now.get(e.getKey()))) dirty(level, e.getValue());
		}
		for (Map.Entry<Integer, Hole> e : now.entrySet()) {
			if (!e.getValue().equals(LAST.get(e.getKey()))) dirty(level, e.getValue());
		}
		LAST.clear();
		LAST.putAll(now);
		holes = now.values().toArray(new Hole[0]);
	}

	private static void dirty(ClientLevel level, Hole h) {
		if (level == null) return;
		double r = Math.sqrt(h.r2) + 1;
		level.setSectionRangeDirty((int) Math.floor(h.x - r) >> 4, h.minY >> 4, (int) Math.floor(h.z - r) >> 4, (int) Math.floor(h.x + r) >> 4,
				h.maxY >> 4, (int) Math.floor(h.z + r) >> 4);
	}
}
