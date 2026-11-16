package com.avatarbending.client.fx;

import java.util.Random;

import net.minecraft.client.multiplayer.ClientLevel;

import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * The moon seal of the oasis shrine (decision 118), for everyone around: when the riddle is solved the ice melts away
 * (mist rising off the doorway, meltwater and shards of ice falling); when it closes, frost gathers out of the air
 * and the ice grows back.
 */
public final class OasisClientFx {
	private static final Random RANDOM = new Random();

	private OasisClientFx() {
	}

	public static void register() {
		FxPlayer.register("oasis.seal_open", OasisClientFx::open);
		FxPlayer.register("oasis.seal_close", OasisClientFx::close);
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	/** The seal melts: x, y, z the middle of the doorway, d the way out of the shrine, scale the number of blocks. */
	private static void open(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(30, (int) (fx.scale() * 10));
		for (int k = 0; k < n; k++) {
			double x = fx.x() + r1(1.5), y = fx.y() + r1(1.5), z = fx.z() + r1(1.5);
			AirClientFx.spawn(level, ModParticles.STEAM, x, y, z, fx.dx() * 0.04 + r1(0.02), 0.04 + RANDOM.nextDouble() * 0.05, fx.dz() * 0.04 + r1(0.02));
			if (k % 3 == 0) AirClientFx.spawn(level, ModParticles.WATER_DROP, x, y, z, r1(0.05), -0.05, r1(0.05));
			if (k % 4 == 0) AirClientFx.spawn(level, ModParticles.ICE_SHARD, x, y, z, fx.dx() * 0.12 + r1(0.08), 0.1, fx.dz() * 0.12 + r1(0.08));
			if (k % 5 == 0) AirClientFx.spawn(level, ModParticles.SPARK_BLUE, x, y, z, r1(0.03), 0.03, r1(0.03));
		}
	}

	/** The ice grows back: frost streaming in to the doorway from all round. */
	private static void close(ClientLevel level, Payloads.Fx fx, float q) {
		int n = Math.max(24, (int) (fx.scale() * 6));
		for (int k = 0; k < n; k++) {
			double ox = r1(2.2), oy = r1(2.0), oz = r1(2.2);
			AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.ICE_SHARD : ModParticles.SPARK_BLUE, fx.x() + ox, fx.y() + oy, fx.z() + oz,
					-ox * 0.08, -oy * 0.08, -oz * 0.08);
		}
	}
}
