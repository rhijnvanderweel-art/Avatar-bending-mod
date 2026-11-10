package com.avatarbending.client.fx;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.gui.Ui;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModParticles;

/**
 * The client side of the sanctuary and of the spirits of past Avatars (decision 115): the wind bursting from the air
 * statues when they wake, the blackout that follows (the screen goes black, holds, and slowly comes back), the beam
 * of the setting sun on Roku's gem, the mist Kyoshi rises from, and the glow in which the spirits appear and fade.
 * Also the burst when a boss (Hama, Iroh) gets its second wind.
 */
public final class SanctuaryClientFx {
	private static final Random RANDOM = new Random();
	private static final int BLACK_IN = 8, BLACK_OUT = 30;

	/** A sunbeam still shining: from {@code from} to {@code to}, until game time {@code until}. */
	private record Beam(Vec3 from, Vec3 to, long until) {
	}

	private static final List<Beam> BEAMS = new ArrayList<>();
	private static long blackStart = -1, blackEnd = -1;

	private SanctuaryClientFx() {
	}

	public static void register() {
		FxPlayer.register("sanctuary.air_burst", SanctuaryClientFx::airBurst);
		FxPlayer.register("sanctuary.blackout", (level, fx, q) -> blackout(level, (int) fx.dx()));
		FxPlayer.register("spirit.sunbeam", SanctuaryClientFx::sunbeam);
		FxPlayer.register("spirit.kyoshi_mist", SanctuaryClientFx::mist);
		FxPlayer.register("spirit.avatar_appear", (level, fx, q) -> glow(level, fx, q, true));
		FxPlayer.register("spirit.avatar_fade", (level, fx, q) -> glow(level, fx, q, false));
		FxPlayer.register("npc.boss_enrage", SanctuaryClientFx::enrage);
		// decision 121: the bosses' own attacks and the marks that warn of them
		FxPlayer.register("npc.boss_mark", SanctuaryClientFx::bossMark);
		FxPlayer.register("npc.boss_ring", SanctuaryClientFx::bossRing);
		FxPlayer.register("npc.boss_glow", (level, fx, q) -> {
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) {
				AirClientFx.spawn(level, ModParticles.FLAME, fx.x() + r1(0.5), fx.y() - 0.3 + r1(0.3), fx.z() + r1(0.5), r1(0.03), 0.04, r1(0.03));
			}
		});
		FxPlayer.register("npc.boss_breath", SanctuaryClientFx::bossBreath);
		FxPlayer.register("npc.boss_ice", SanctuaryClientFx::bossIce);
		FxPlayer.register("npc.boss_whirlpool", SanctuaryClientFx::bossWhirlpool);
	}

	/** Particles for a boss attack's colour: fire, lightning, blood or ice/water. */
	private static net.minecraft.core.particles.ParticleOptions bossParticle(int rgb) {
		return switch (rgb & 0xFFFFFF) {
			case 0xFF7A1E -> ModParticles.FLAME;
			case 0xB8D8FF -> ModParticles.SPARK_BLUE;
			case 0x8A1A3A -> ModParticles.BLOOD_MOTE;
			default -> ModParticles.SPRAY;
		};
	}

	/** A warning circle on the ground where a boss attack will land. */
	private static void bossMark(ClientLevel level, Payloads.Fx fx, float q) {
		float r = Math.max(0.6f, fx.scale());
		int n = Math.max(10, (int) (r * 10 * q));
		var particle = bossParticle(fx.color());
		for (int k = 0; k < n; k++) {
			double a = k / (double) n * Math.PI * 2 + RANDOM.nextDouble() * 0.2;
			AirClientFx.spawn(level, particle, fx.x() + Math.cos(a) * r, fx.y() + 0.15, fx.z() + Math.sin(a) * r, 0, 0.02, 0);
		}
	}

	/** A ring bursting outwards along the ground (Iroh's Ring of Fire, Hama's slam). */
	private static void bossRing(ClientLevel level, Payloads.Fx fx, float q) {
		float r = Math.max(0.5f, fx.scale());
		int n = Math.max(12, (int) (r * 9 * q));
		var particle = bossParticle(fx.color());
		for (int k = 0; k < n; k++) {
			double a = k / (double) n * Math.PI * 2;
			double x = fx.x() + Math.cos(a) * r, z = fx.z() + Math.sin(a) * r;
			AirClientFx.spawn(level, particle, x, fx.y() + RANDOM.nextDouble() * 0.8, z, Math.cos(a) * 0.12, 0.08, Math.sin(a) * 0.12);
			if (k % 4 == 0) AirClientFx.spawn(level, ModParticles.SMOKE, x, fx.y() + 0.3, z, Math.cos(a) * 0.05, 0.04, Math.sin(a) * 0.05);
		}
	}

	/** Iroh's Dragon's Breath: a roaring cone of flame. */
	private static void bossBreath(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
		double range = fx.scale();
		for (int k = 0; k < Math.max(6, (int) (22 * q)); k++) {
			double s = 0.4 + RANDOM.nextDouble() * 0.6;
			Vec3 v = dir.scale(range * 0.06 * s).add(r1(0.12), r1(0.12), r1(0.12));
			AirClientFx.spawn(level, k % 5 == 0 ? ModParticles.EMBER : ModParticles.FLAME, from.x, from.y, from.z, v.x, v.y, v.z);
		}
		if (RANDOM.nextFloat() < 0.4f * q) AirClientFx.spawn(level, ModParticles.SMOKE, from.x, from.y, from.z, dir.x * 0.3, 0.05, dir.z * 0.3);
	}

	/** Hama's Ice Field erupting: shards and spray burst up out of the frost. */
	private static void bossIce(ClientLevel level, Payloads.Fx fx, float q) {
		float r = Math.max(1f, fx.scale());
		for (int k = 0; k < Math.max(10, (int) (34 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * r;
			AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.SPRAY : ModParticles.ICE_SHARD, fx.x() + Math.cos(a) * d, fx.y() + 0.1,
					fx.z() + Math.sin(a) * d, r1(0.08), 0.35 + RANDOM.nextDouble() * 0.3, r1(0.08));
		}
	}

	/** Hama's Whirlpool: water circling round her and drawing inwards. */
	private static void bossWhirlpool(ClientLevel level, Payloads.Fx fx, float q) {
		float r = Math.max(2f, fx.scale());
		for (int k = 0; k < Math.max(8, (int) (26 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = 1 + RANDOM.nextDouble() * (r - 1);
			double x = fx.x() + Math.cos(a) * d, z = fx.z() + Math.sin(a) * d;
			double vx = -Math.sin(a) * 0.35 - Math.cos(a) * 0.08, vz = Math.cos(a) * 0.35 - Math.sin(a) * 0.08;
			AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, x, fx.y() + RANDOM.nextDouble() * 0.6, z, vx, 0.02, vz);
		}
	}

	/** Hama or Iroh gets a second wind: a ring of sparks and smoke bursting out round them. */
	private static void enrage(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < 48; k++) {
			double a = k / 48.0 * Math.PI * 2;
			AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPARK : ModParticles.SMOKE, fx.x(), fx.y(), fx.z(), Math.cos(a) * 0.35, 0.05,
					Math.sin(a) * 0.35);
		}
	}

	private static double r1(double s) {
		return (RANDOM.nextDouble() * 2 - 1) * s;
	}

	/** Wind pours out of a waking statue's face and swirls up round it. */
	private static void airBurst(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		if (dir.lengthSqr() < 1e-4) dir = new Vec3(0, 0, 1);
		dir = dir.normalize();
		for (int k = 0; k < Math.max(20, (int) (90 * q)); k++) {
			Vec3 v = dir.scale(0.4 + RANDOM.nextDouble() * 0.6).add(r1(0.25), r1(0.15), r1(0.25));
			AirClientFx.spawn(level, k % 3 == 0 ? ModParticles.WIND_STREAK : ModParticles.AIR_PUFF, c.x, c.y, c.z, v.x, v.y, v.z);
		}
		for (int k = 0; k < Math.max(12, (int) (50 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = 1.5 + RANDOM.nextDouble() * 1.5;
			AirClientFx.spawn(level, ModParticles.AIR_PUFF, c.x + Math.cos(a) * r, c.y - 4 + RANDOM.nextDouble() * 5, c.z + Math.sin(a) * r,
					-Math.sin(a) * 0.3, 0.15 + RANDOM.nextDouble() * 0.2, Math.cos(a) * 0.3);
		}
		AirClientFx.spawn(level, ModParticles.AIR_RING, c.x, c.y, c.z, dir.x * 0.3, dir.y * 0.3, dir.z * 0.3);
	}

	/** Everyone in the room blacks out for {@code ticks}. */
	private static void blackout(ClientLevel level, int ticks) {
		long now = level.getGameTime();
		blackStart = now;
		blackEnd = now + Math.max(BLACK_IN + BLACK_OUT, ticks);
	}

	/** The setting sun strikes Roku's gem through the temple window. */
	private static void sunbeam(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 gem = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
		double length = Math.max(4, fx.scale());
		Vec3 from = gem.add(dir.scale(length)).add(0, length * 0.18, 0);
		BEAMS.add(new Beam(from, gem, level.getGameTime() + BendingConfig.get().i("spirit.avatars.gemTicks")));
	}

	/** A pale green mist rises where Kyoshi will stand. */
	private static void mist(ClientLevel level, Payloads.Fx fx, float q) {
		for (int k = 0; k < Math.max(20, (int) (70 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, r = RANDOM.nextDouble() * 2.5;
			AirClientFx.spawn(level, ModParticles.STEAM, fx.x() + Math.cos(a) * r, fx.y() + 0.1, fx.z() + Math.sin(a) * r, 0,
					0.03 + RANDOM.nextDouble() * 0.05, 0);
		}
	}

	/** Sparks of light gather where a spirit appears, or scatter where it fades. */
	private static void glow(ClientLevel level, Payloads.Fx fx, float q, boolean appear) {
		for (int k = 0; k < Math.max(16, (int) (60 * q)); k++) {
			Vec3 v = new Vec3(r1(1), r1(1), r1(1)).normalize().scale(appear ? -0.12 : 0.18);
			double d = appear ? 1.8 : 0.3;
			Vec3 at = new Vec3(fx.x(), fx.y(), fx.z()).subtract(v.normalize().scale(appear ? d : 0)).add(appear ? Vec3.ZERO : new Vec3(r1(d), r1(1), r1(d)));
			AirClientFx.spawn(level, k % 2 == 0 ? ModParticles.SPARK : ModParticles.STEAM, at.x, at.y, at.z, v.x, v.y, v.z);
		}
	}

	/** Every tick: motes drifting in the sunbeams. */
	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		if (level == null) {
			BEAMS.clear();
			blackStart = blackEnd = -1;
			return;
		}
		long now = level.getGameTime();
		Iterator<Beam> it = BEAMS.iterator();
		while (it.hasNext()) {
			Beam b = it.next();
			if (now > b.until) {
				it.remove();
				continue;
			}
			Vec3 d = b.to.subtract(b.from);
			for (int k = 0; k < 4; k++) {
				Vec3 p = b.from.add(d.scale(RANDOM.nextDouble())).add(r1(0.15), r1(0.15), r1(0.15));
				AirClientFx.spawn(level, ModParticles.DUST, p.x, p.y, p.z, 0, -0.005, 0);
			}
			AirClientFx.spawn(level, ModParticles.SPARK, b.to.x + r1(0.1), b.to.y + r1(0.1), b.to.z + r1(0.1), r1(0.04), r1(0.04), r1(0.04));
		}
	}

	/** The blackout over the whole screen. */
	public static void hud(GuiGraphicsExtractor g, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || blackStart < 0) return;
		double t = mc.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false);
		if (t >= blackEnd) {
			blackStart = blackEnd = -1;
			return;
		}
		double a;
		if (t < blackStart + BLACK_IN) a = (t - blackStart) / BLACK_IN;
		else if (t > blackEnd - BLACK_OUT) a = (blackEnd - t) / BLACK_OUT;
		else a = 1;
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), Ui.alpha(0x000000, (float) Math.max(0, Math.min(1, a))));
	}
}
