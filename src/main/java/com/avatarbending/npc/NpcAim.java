package com.avatarbending.npc;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;

/** Turns an NPC (body, head and view) to look exactly at a point, the way a player aims with the mouse. */
public final class NpcAim {
	private NpcAim() {
	}

	public static void face(Mob mob, Vec3 at) {
		Vec3 eye = mob.getEyePosition();
		double dx = at.x - eye.x;
		double dy = at.y - eye.y;
		double dz = at.z - eye.z;
		double flat = Math.sqrt(dx * dx + dz * dz);
		float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90f;
		float pitch = (float) -Math.toDegrees(Math.atan2(dy, flat));
		mob.setYRot(yaw);
		mob.setYHeadRot(yaw);
		mob.setYBodyRot(yaw);
		mob.setXRot(pitch);
	}
}
