package com.avatarbending.client.fire;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.ClientState;
import com.avatarbending.client.render.Vfx;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;

/**
 * The client side of Fire Jet (decision 128). The flyer's own client pushes them where they look every tick while the
 * jet is on (its public visual), faster the longer they fly up to the cap, so the flight is as smooth as walking; the
 * server only keeps track and finds the crashes. Every client draws the jets of every flyer (a player or a bender NPC):
 * two roaring tongues of fire out of the flyer's feet, pointing back along the flight, white-hot where they leave the feet, with embers and a trail of smoke;
 * blue for a blue-fire bender.
 */
public final class FireJetClient {
	private static final String VISUAL = "fire.fire_jet";
	private static final RandomSource RANDOM = RandomSource.create();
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
		Vec3 cam = mc.gameRenderer.mainCamera().position();
		for (Entity e : mc.level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity flyer) || flyer.isSpectator()) continue;
			PublicBenderState pub = Benders.publicState(flyer);
			if (pub.visual(VISUAL) == 0 || flyer.position().distanceToSqr(cam) > 128 * 128) continue;
			jets(flyer, pub.blueFire());
		}
	}

	/**
	 * Fire out of both feet: pointing back along the flight and down (straight down while hovering) while upright, and
	 * straight back out of the soles behind once the flyer lies along the flight (decision 134, {@link FireJetPose}).
	 */
	private static void jets(LivingEntity p, boolean blue) {
		Vec3 motion = new Vec3(p.getX() - p.xo, p.getY() - p.yo, p.getZ() - p.zo);
		double speed = motion.length();
		double[] feet = FireJetPose.feet(p, motion);
		Vec3 back = new Vec3(feet[3], feet[4], feet[5]);
		double yaw = Math.toRadians(p.yBodyRot);
		double sx = Math.cos(yaw) * 0.16, sz = Math.sin(yaw) * 0.16;
		// round 20's in-game pictures: the first jets were wisps a hand long; these roar a block or two out of each foot
		float strength = (float) Mth.clamp(0.75 + speed * 0.7, 0.75, 2.0);
		int hot = blue ? 0xE8F4FF : 0xFFF2C0, mid = blue ? 0x3F8CF0 : 0xFF7A1A, cool = blue ? 0x1A3FA0 : 0xA0200A;
		for (int side = -1; side <= 1; side += 2) {
			double fx = feet[0] + sx * side, fy = feet[1], fz = feet[2] + sz * side;
			for (int k = 0; k < 5; k++) {
				double jitter = 0.08;
				Vec3 vel = back.scale(0.42 * strength + RANDOM.nextDouble() * 0.15).add(motion.scale(0.6))
						.add((RANDOM.nextDouble() - 0.5) * jitter, (RANDOM.nextDouble() - 0.5) * jitter, (RANDOM.nextDouble() - 0.5) * jitter);
				Vfx.spawn(Vfx.Kind.flame(blue), fx, fy, fz, 7 + RANDOM.nextInt(5)).vel(vel).drag(0.84f, 0.004f).size(0.22f * strength, 2.4f)
						.aspect(1.6f).color(hot, mid).alpha(0.95f).fade(0.04f, 0.4f);
			}
			// the white-hot heart of the jet, right at the sole, and its core shooting out of it
			Vfx.spawn(Vfx.Kind.GLOW, fx, fy, fz, 3).size(0.5f * strength, 1.3f).color(hot, mid).alpha(0.85f);
			Vfx.spawn(Vfx.Kind.SPARK, fx, fy, fz, 4).vel(back.scale(0.55 * strength).add(motion.scale(0.6))).drag(0.9f, 0f)
					.size(0.14f * strength, 1.0f).color(hot, mid).alpha(0.9f).stretch(2.6f);
			if (RANDOM.nextInt(3) == 0) {
				Vfx.spawn(Vfx.Kind.SPARK, fx, fy, fz, 8 + RANDOM.nextInt(6))
						.vel(back.scale(0.25 + RANDOM.nextDouble() * 0.2).add((RANDOM.nextDouble() - 0.5) * 0.15, -0.05, (RANDOM.nextDouble() - 0.5) * 0.15))
						.drag(0.92f, -0.02f).size(0.04f, 0.6f).color(hot, cool).stretch(1.4f);
			}
			if (RANDOM.nextInt(2) == 0) {
				Vfx.spawn(Vfx.Kind.SMOKE, fx + back.x * 1.2, fy + back.y * 1.2, fz + back.z * 1.2, 18 + RANDOM.nextInt(10))
						.vel(back.scale(0.08)).drag(0.9f, 0.01f).size(0.25f, 3.0f).color(0x3A3430, 0x6A6460).alpha(0.35f).fade(0.15f, 0.3f);
			}
		}
	}
}
