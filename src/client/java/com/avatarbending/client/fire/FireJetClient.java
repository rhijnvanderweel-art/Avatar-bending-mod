package com.avatarbending.client.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.ClientState;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * The client side of Fire Jet (decision 128). The flyer's own client pushes them where they look every tick while the
 * jet is on (its public visual), faster the longer they fly up to the cap, so the flight is as smooth as walking; the
 * server only keeps track and finds the crashes. The jets themselves are drawn by the looks ({@code FireLooks}, decision
 * 139), the flyer's pose by {@link FireJetPose}.
 */
public final class FireJetClient {
	private static final String VISUAL = "fire.fire_jet";
	private static int startTick = -1;

	private FireJetClient() {
	}

	public static void tick(Minecraft mc) {
		LocalPlayer me = mc.player;
		if (me == null || mc.level == null || mc.isPaused()) {
			startTick = -1;
			return;
		}
		ConfigTree.Section c = BendingConfig.get().section("abilities.fire.fire_jet");
		if (ClientState.publicState().visual(VISUAL) != 0) {
			if (startTick < 0) startTick = me.tickCount;
			int age = me.tickCount - startTick;
			double speed = Math.min(c.d("maxSpeed"), c.d("startSpeed") + c.d("acceleration") * age);
			Vec3 want = me.getLookAngle().scale(speed);
			Vec3 v = me.getDeltaMovement();
			Vec3 next = v.add(want.subtract(v).scale(c.d("steer")));
			// the jets hold the bender up: gravity is paid back before the game takes it again
			me.setDeltaMovement(next.x, next.y + 0.08, next.z);
		} else {
			startTick = -1;
		}
	}
}
