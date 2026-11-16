package com.avatarbending.client.fx;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.entity.DustCloud;

/**
 * Client view of Dust Veil clouds, refreshed every tick: who is veiled (thick dust fog for everyone inside except the
 * cloud's owner), whom the owner sees outlined, and whose name tag is hidden (anyone inside a cloud).
 */
public final class DustClouds {
	private static final List<DustCloud> CLOUDS = new ArrayList<>();

	private DustClouds() {
	}

	public static void tick(Minecraft mc) {
		CLOUDS.clear();
		if (mc.level == null) return;
		for (Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof DustCloud c && !c.isRemoved()) CLOUDS.add(c);
		}
	}

	/** The cloud whose fog applies to the camera right now (not the camera entity's own cloud), or null. */
	public static DustCloud veiling(Entity cameraEntity, Vec3 cameraPos) {
		for (DustCloud c : CLOUDS) {
			if (c.contains(cameraPos) && c.ownerEntity() != cameraEntity) return c;
		}
		return null;
	}

	/** True if the local player owns a cloud that {@code e} is inside: the owner sees them outlined. */
	public static boolean outlined(Entity e) {
		if (CLOUDS.isEmpty()) return false;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || e == mc.player || e instanceof DustCloud) return false;
		for (DustCloud c : CLOUDS) {
			if (c.ownerEntity() == mc.player && c.contains(e)) return true;
		}
		return false;
	}

	/** True if {@code e} is inside any dust cloud: its name tag is hidden for everyone. */
	public static boolean hidesName(Entity e) {
		for (DustCloud c : CLOUDS) {
			if (c.contains(e)) return true;
		}
		return false;
	}
}
