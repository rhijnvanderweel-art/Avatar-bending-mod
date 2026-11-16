package com.avatarbending.client.render;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.bender.Benders;

/**
 * When the Stone Armor and the Deep Freeze ice of each creature began (decision 118), on this client: their Blender
 * meshes have growth frames (the rock climbing up the body, the ice growing out of the ground), played from the moment
 * the visual flag first shows. Watched every client tick over the rendered creatures; forgotten when the flag goes.
 */
public final class ShellGrowth {
	public static final String ARMOR = "earth.stone_armor";
	public static final String FROZEN = "water.frozen";
	private static final Map<Integer, Long> ARMOR_START = new HashMap<>();
	private static final Map<Integer, Long> FREEZE_START = new HashMap<>();
	private static ClientLevel lastLevel;

	private ShellGrowth() {
	}

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level != lastLevel) {
			ARMOR_START.clear();
			FREEZE_START.clear();
			lastLevel = level;
		}
		if (level == null) return;
		long now = level.getGameTime();
		Map<Integer, Boolean> armored = new HashMap<>(), frozen = new HashMap<>();
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity le)) continue;
			var pub = Benders.publicState(le);
			if (pub.visual(ARMOR) != 0) armored.put(e.getId(), true);
			if (pub.visual(FROZEN) != 0) frozen.put(e.getId(), true);
		}
		update(ARMOR_START, armored, now);
		update(FREEZE_START, frozen, now);
	}

	private static void update(Map<Integer, Long> starts, Map<Integer, Boolean> on, long now) {
		for (Iterator<Integer> it = starts.keySet().iterator(); it.hasNext(); ) {
			if (!on.containsKey(it.next())) it.remove();
		}
		for (Integer id : on.keySet()) starts.putIfAbsent(id, now);
	}

	/** Ticks since this creature's Stone Armor began (large when unknown: drawn fully grown). */
	public static float armorAge(Entity e, float partialTick) {
		return age(ARMOR_START, e, partialTick);
	}

	/** Ticks since this creature was frozen (large when unknown). */
	public static float freezeAge(Entity e, float partialTick) {
		return age(FREEZE_START, e, partialTick);
	}

	private static float age(Map<Integer, Long> starts, Entity e, float pt) {
		Long start = starts.get(e.getId());
		if (start == null || e.level() == null) return 1e6f;
		return e.level().getGameTime() - start + pt;
	}
}
