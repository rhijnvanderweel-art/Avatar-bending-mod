package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.EarthVisualsRenderer;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Earth particles, debris and loop sounds on the client: block debris of the actual ground (the Fx colour carries the
 * block state id), dust, and rock chunks that fly and fall (drawn by {@link EarthVisualsRenderer}). Sources are the
 * same as for the other elements: bender visual flags (Earth Wave), effect entities (boulders, dust clouds) and server
 * bursts.
 */
public final class EarthClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();

	private EarthClientFx() {
	}

	public static void register() {
		FxPlayer.register("earth.rise", (level, fx, q) -> {
			BlockState s = state(fx.color(), level, fx);
			for (int k = 0; k < Math.max(6, (int) (18 * q * Math.max(1, fx.scale()))); k++) {
				spawn(level, debris(s), fx.x() + rnd(fx.scale() * 0.7), fx.y(), fx.z() + rnd(fx.scale() * 0.7), rnd(0.12), 0.18 + RANDOM.nextDouble() * 0.15, rnd(0.12));
			}
			for (int k = 0; k < Math.max(2, (int) (5 * q)); k++) spawn(level, ModParticles.DUST, fx.x() + rnd(1), fx.y(), fx.z() + rnd(1), rnd(0.03), 0.02, rnd(0.03));
		});
		// decision 131: Earth Lift. The ground shaking in the circle that will come up (or round a tree's foot), then
		// tearing out, then the mass coming down
		FxPlayer.register("earth.lift_mark", (level, fx, q) -> {
			BlockState s = state(fx.color(), level, fx);
			float r = fx.scale();
			if (r <= 0f) {
				for (int k = 0; k < Math.max(2, (int) (5 * q)); k++) {
					spawn(level, debris(s), fx.x() + rnd(1.2), fx.y() + 0.5, fx.z() + rnd(1.2), rnd(0.04), 0.08, rnd(0.04));
				}
				return;
			}
			EarthVisualsRenderer.dustRing(new Vec3(fx.x(), fx.y() + 0.5, fx.z()), r, 6f);
			int n = Math.max(6, (int) (r * 5 * q));
			for (int k = 0; k < n; k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, debris(s), fx.x() + Math.cos(a) * r, fx.y() + 0.55, fx.z() + Math.sin(a) * r, rnd(0.02), 0.06 + RANDOM.nextDouble() * 0.08, rnd(0.02));
			}
			for (int k = 0; k < Math.max(1, (int) (r * q)); k++) {
				spawn(level, ModParticles.DUST, fx.x() + rnd(r), fx.y() + 0.6, fx.z() + rnd(r), rnd(0.02), 0.015, rnd(0.02));
			}
		});
		FxPlayer.register("earth.lift_rip", (level, fx, q) -> {
			BlockState s = state(fx.color(), level, fx);
			float size = fx.scale();
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			for (int k = 0; k < Math.max(10, (int) (30 * q * size)); k++) {
				spawn(level, debris(s), fx.x() + rnd(size * 1.6), fx.y() + rnd(0.6), fx.z() + rnd(size * 1.6), rnd(0.18), 0.2 + RANDOM.nextDouble() * 0.3, rnd(0.18));
			}
			for (int k = 0; k < Math.max(4, (int) (10 * q * size)); k++) {
				spawn(level, ModParticles.DUST, fx.x() + rnd(size * 1.8), fx.y(), fx.z() + rnd(size * 1.8), rnd(0.06), 0.03, rnd(0.06));
			}
			for (int k = 0; k < Math.max(3, (int) (6 * q * size)); k++) {
				EarthVisualsRenderer.chunk(c, new Vec3(rnd(0.3), 0.25 + RANDOM.nextDouble() * 0.35, rnd(0.3)), 0.25f + RANDOM.nextFloat() * 0.3f,
						30f, RANDOM.nextInt(1000));
			}
		});
		FxPlayer.register("earth.lift_land", (level, fx, q) -> {
			BlockState s = state(fx.color(), level, fx);
			float size = fx.scale();
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			EarthVisualsRenderer.dustRing(c, size * 2.2f, 18f);
			for (int k = 0; k < Math.max(12, (int) (34 * q * size)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, debris(s), fx.x() + Math.cos(a) * size, fx.y() + 0.2, fx.z() + Math.sin(a) * size, Math.cos(a) * 0.25, 0.2 + RANDOM.nextDouble() * 0.2,
						Math.sin(a) * 0.25);
			}
			for (int k = 0; k < Math.max(6, (int) (16 * q * size)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, ModParticles.DUST, fx.x() + Math.cos(a) * size * 1.2, fx.y() + 0.3, fx.z() + Math.sin(a) * size * 1.2, Math.cos(a) * 0.08, 0.03,
						Math.sin(a) * 0.08);
			}
			for (int k = 0; k < Math.max(4, (int) (8 * q * size)); k++) {
				EarthVisualsRenderer.chunk(c, new Vec3(rnd(0.4), 0.3 + RANDOM.nextDouble() * 0.4, rnd(0.4)), 0.25f + RANDOM.nextFloat() * 0.35f,
						30f, RANDOM.nextInt(1000));
			}
		});
		FxPlayer.register("earth.grind", (level, fx, q) -> {
			BlockState s = state(fx.color(), level, fx);
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, debris(s), fx.x() + Math.cos(a) * 1.2, fx.y(), fx.z() + Math.sin(a) * 1.2, Math.cos(a) * 0.1, 0.05, Math.sin(a) * 0.1);
			}
			spawn(level, ModParticles.DUST, fx.x() + rnd(1.2), fx.y(), fx.z() + rnd(1.2), rnd(0.03), -0.01, rnd(0.03));
		});
		FxPlayer.register("earth.dust", (level, fx, q) -> {
			for (int k = 0; k < Math.max(2, (int) (6 * q * Math.max(1, fx.scale()))); k++) {
				spawn(level, ModParticles.DUST, fx.x() + rnd(fx.scale()), fx.y() + rnd(0.3), fx.z() + rnd(fx.scale()), rnd(0.05), 0.02, rnd(0.05));
			}
		});
		FxPlayer.register("earth.shatter", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			for (int k = 0; k < Math.max(4, (int) (8 * q)); k++) {
				EarthVisualsRenderer.chunk(c, new Vec3(rnd(0.25), 0.15 + RANDOM.nextDouble() * 0.25, rnd(0.25)), 0.22f + RANDOM.nextFloat() * 0.18f,
						28f, RANDOM.nextInt(1000));
			}
			BlockState stone = Blocks.STONE.defaultBlockState();
			for (int k = 0; k < Math.max(8, (int) (24 * q)); k++) {
				spawn(level, debris(stone), c.x, c.y, c.z, rnd(0.35), rnd(0.3) + 0.1, rnd(0.35));
			}
			for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) spawn(level, ModParticles.DUST, c.x + rnd(1), c.y, c.z + rnd(1), rnd(0.06), 0.03, rnd(0.06));
		});
		FxPlayer.register("earth.crash", (level, fx, q) -> {
			Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
			float r = fx.scale();
			EarthVisualsRenderer.dustRing(c, r * 1.3f, 26f);
			for (int k = 0; k < Math.max(8, (int) (18 * q)); k++) {
				EarthVisualsRenderer.chunk(c.add(0, 0.5, 0), new Vec3(rnd(0.5), 0.3 + RANDOM.nextDouble() * 0.4, rnd(0.5)),
						0.3f + RANDOM.nextFloat() * 0.35f, 36f, RANDOM.nextInt(1000));
			}
			BlockState ground = level.getBlockState(BlockPos.containing(c).below());
			if (ground.isAir()) ground = Blocks.STONE.defaultBlockState();
			for (int k = 0; k < Math.max(16, (int) (60 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, sp = 0.2 + RANDOM.nextDouble() * 0.5;
				spawn(level, debris(ground), c.x, c.y + 0.3, c.z, Math.cos(a) * sp, 0.2 + RANDOM.nextDouble() * 0.5, Math.sin(a) * sp);
			}
			for (int k = 0; k < Math.max(8, (int) (30 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = RANDOM.nextDouble() * r;
				spawn(level, ModParticles.DUST, c.x + Math.cos(a) * d, c.y + RANDOM.nextDouble() * 2, c.z + Math.sin(a) * d, Math.cos(a) * 0.1, 0.03, Math.sin(a) * 0.1);
			}
		});
		FxPlayer.register("earth.target", (level, fx, q) -> {
			EarthVisualsRenderer.target(new Vec3(fx.x(), fx.y(), fx.z()), Math.max(1.5f, fx.scale() * 0.45f), 34f);
			for (int k = 0; k < Math.max(4, (int) (12 * q)); k++) {
				double a = k * Math.PI * 2 / 12;
				spawn(level, ModParticles.DUST, fx.x() + Math.cos(a) * 2, fx.y() + 0.1, fx.z() + Math.sin(a) * 2, -Math.sin(a) * 0.08, 0.02, Math.cos(a) * 0.08);
			}
		});
		FxPlayer.register("earth.chip", (level, fx, q) -> {
			BlockState stone = Blocks.STONE.defaultBlockState();
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) {
				spawn(level, debris(stone), fx.x(), fx.y(), fx.z(), rnd(0.2) + fx.dx() * 0.1, rnd(0.15) + 0.1, rnd(0.2) + fx.dz() * 0.1);
			}
			if (RANDOM.nextFloat() < 0.5f) {
				EarthVisualsRenderer.chunk(new Vec3(fx.x(), fx.y(), fx.z()), new Vec3(rnd(0.12), 0.12, rnd(0.12)), 0.12f, 20f, RANDOM.nextInt(1000));
			}
		});
		FxPlayer.register("earth.armor_off", (level, fx, q) -> {
			int n = Math.max(6, (int) (14 * q * fx.scale()));
			for (int k = 0; k < n; k++) {
				Vec3 p = new Vec3(fx.x() + rnd(0.35), fx.y() + 0.2 + RANDOM.nextDouble() * 1.6, fx.z() + rnd(0.35));
				EarthVisualsRenderer.chunk(p, new Vec3(rnd(0.08) * fx.scale(), 0.04, rnd(0.08) * fx.scale()), 0.16f + RANDOM.nextFloat() * 0.12f,
						26f, RANDOM.nextInt(1000));
			}
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) spawn(level, ModParticles.DUST, fx.x() + rnd(0.6), fx.y() + 0.2, fx.z() + rnd(0.6), rnd(0.04), 0.01, rnd(0.04));
		});
		FxPlayer.register("earth.fists_drop", (level, fx, q) -> {
			Entity e = level.getEntity(fx.color());
			if (!(e instanceof LivingEntity le)) return;
			for (int side = -1; side <= 1; side += 2) {
				Vec3 h = FireClientFx.hand(le, side);
				for (int k = 0; k < 5; k++) {
					EarthVisualsRenderer.chunk(h.add(rnd(0.1), rnd(0.1), rnd(0.1)), new Vec3(rnd(0.05), 0.02, rnd(0.05)), 0.1f + RANDOM.nextFloat() * 0.08f,
							24f, RANDOM.nextInt(1000));
				}
			}
		});
		FxPlayer.register("earth.wave_trail", (level, fx, q) -> {
			// the Earth Wave rolling on: earth sprays off its sides and settles behind it
			BlockState s = state(fx.color(), level, fx);
			for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) {
				spawn(level, debris(s), fx.x() + rnd(2.0), fx.y() + 0.2 + RANDOM.nextDouble() * 0.8, fx.z() + rnd(2.0),
						-fx.dx() * 0.2 + rnd(0.08), 0.15, -fx.dz() * 0.2 + rnd(0.08));
			}
			for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
				spawn(level, ModParticles.DUST, fx.x() - fx.dx() * 2.5 + rnd(1.5), fx.y() + 0.1, fx.z() - fx.dz() * 2.5 + rnd(1.5), rnd(0.03), 0.01, rnd(0.03));
			}
			if (RANDOM.nextFloat() < 0.5f * q) {
				EarthVisualsRenderer.chunk(new Vec3(fx.x() + rnd(1.6), fx.y() + 1.0, fx.z() + rnd(1.6)),
						new Vec3(-fx.dx() * 0.12 + rnd(0.08), 0.18, -fx.dz() * 0.12 + rnd(0.08)), 0.18f + RANDOM.nextFloat() * 0.14f, 22f, RANDOM.nextInt(1000));
			}
		});
		FxPlayer.register("earth.wave_rise", (level, fx, q) -> {
			// the ground bursts up into the mound
			BlockState s = state(fx.color(), level, fx);
			for (int k = 0; k < Math.max(8, (int) (24 * q)); k++) {
				spawn(level, debris(s), fx.x() + rnd(2.2), fx.y() + 0.3, fx.z() + rnd(2.2), rnd(0.15), 0.25 + RANDOM.nextDouble() * 0.2, rnd(0.15));
			}
			for (int k = 0; k < Math.max(4, (int) (10 * q)); k++) {
				EarthVisualsRenderer.chunk(new Vec3(fx.x() + rnd(1.8), fx.y() + 0.4, fx.z() + rnd(1.8)), new Vec3(rnd(0.12), 0.3 + RANDOM.nextDouble() * 0.15, rnd(0.12)),
						0.2f + RANDOM.nextFloat() * 0.2f, 26f, RANDOM.nextInt(1000));
			}
			EarthVisualsRenderer.dustRing(new Vec3(fx.x(), fx.y(), fx.z()), 3.5f, 30f);
		});
		FxPlayer.register("earth.wave_collapse", (level, fx, q) -> {
			// the mound falls apart: blocks of earth tumble down and a ring of dust spreads
			BlockState s = state(fx.color(), level, fx);
			for (int k = 0; k < Math.max(8, (int) (20 * q)); k++) {
				EarthVisualsRenderer.chunk(new Vec3(fx.x() + rnd(1.8), fx.y() + 0.4 + RANDOM.nextDouble() * fx.scale(), fx.z() + rnd(1.8)),
						new Vec3(rnd(0.14), 0.05 + RANDOM.nextDouble() * 0.12, rnd(0.14)), 0.22f + RANDOM.nextFloat() * 0.22f, 28f, RANDOM.nextInt(1000));
			}
			for (int k = 0; k < Math.max(6, (int) (16 * q)); k++) {
				spawn(level, debris(s), fx.x() + rnd(2.0), fx.y() + 0.2 + RANDOM.nextDouble(), fx.z() + rnd(2.0), rnd(0.12), 0.1, rnd(0.12));
			}
			EarthVisualsRenderer.dustRing(new Vec3(fx.x(), fx.y(), fx.z()), 4f, 34f);
		});
	}

	// ================================================================== per tick

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visual("earth.earth_wave") == 0) continue;
				String key = "earthwave:" + e.getId();
				wanted.add(key);
				ClientSounds.loop(key, e, "earth.wave_loop", 0.9f, 1f);
				if (RANDOM.nextFloat() < 0.6f * FxPlayer.quality()) {
					spawn(level, ModParticles.DUST, e.getX() + rnd(0.7), e.getY(), e.getZ() + rnd(0.7), rnd(0.03), 0.02, rnd(0.03));
				}
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	/** Effect entity ticks: boulders shed dust and debris, dust clouds swirl and hum. */
	public static void effectTick(BendingEffectEntity entity) {
		ClientLevel level = Minecraft.getInstance().level;
		// far away effects spend no particles (the budget is shared with what happens near the camera)
		if (level == null || FxPlayer.culled(entity)) return;
		float q = FxPlayer.quality();
		if (entity instanceof EarthBoulder b) {
			int s = b.state();
			if ((s == EarthBoulder.FLYING || s == EarthBoulder.FALLING) && RANDOM.nextFloat() < 0.7f * q) {
				spawn(level, ModParticles.DUST, b.getX() + rnd(b.size() * 0.4), b.getY() + b.size() * 0.5, b.getZ() + rnd(b.size() * 0.4), 0, 0, 0);
			}
			if (s == EarthBoulder.RISING && RANDOM.nextFloat() < 0.8f) {
				spawn(level, debris(Blocks.STONE.defaultBlockState()), b.getX() + rnd(0.5), b.getY(), b.getZ() + rnd(0.5), rnd(0.05), 0.1, rnd(0.05));
			}
			if (s == EarthBoulder.FALLING) ClientSounds.loop("skycrash:" + b.getId(), b, "earth.boulder_fall", 1.2f, 1f);
		} else if (entity instanceof DustCloud c && c.stomp()) {
			// Stomp Burst (decisions 121, 122): half a second of grit trickling from the cracks, then white dust bursts out of
			// them and keeps jetting up without a break, then settles
			if (c.dispersing() >= 0) {
				ClientSounds.stopLoop("dust:" + c.getId());
				return;
			}
			java.util.List<Vec3> cracks = com.avatarbending.client.render.GroundCracks.points(c.position(), 2);
			float spray = c.sprayAge(0f);
			if (spray < 0f) {
				for (int k = 0; k < Math.max(1, (int) (4 * q)) && !cracks.isEmpty(); k++) {
					Vec3 p = cracks.get(RANDOM.nextInt(cracks.size()));
					spawn(level, ModParticles.DUST, p.x + rnd(0.2), p.y + 0.05, p.z + rnd(0.2), rnd(0.02), 0.04 + RANDOM.nextDouble() * 0.05, rnd(0.02));
				}
				return;
			}
			boolean burst = spray < 3f;
			int n = Math.max(2, (int) ((burst ? 40 : 16) * q));
			for (int k = 0; k < n; k++) {
				Vec3 p = cracks.isEmpty() ? c.position().add(rnd(c.size()), 0, rnd(c.size())) : cracks.get(RANDOM.nextInt(cracks.size()));
				double up = (burst ? 0.8 : 0.4) + RANDOM.nextDouble() * (burst ? 0.6 : 0.35);
				spawn(level, k % 3 == 0 ? ModParticles.AIR_RING : ModParticles.AIR_PUFF, p.x + rnd(0.2), p.y + 0.1, p.z + rnd(0.2), rnd(0.05),
						up, rnd(0.05));
			}
			ClientSounds.loop("dust:" + c.getId(), c, "air.stomp_dust", 1f, 1f);
		} else if (entity instanceof DustCloud c) {
			float r = c.size();
			int n = c.dispersing() >= 0 ? (int) (8 * q) : (int) (3 * q);
			for (int k = 0; k < Math.max(1, n); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2, d = Math.sqrt(RANDOM.nextDouble()) * r;
				double out = c.dispersing() >= 0 ? 0.25 : 0.02;
				spawn(level, ModParticles.DUST, c.getX() + Math.cos(a) * d, c.getY() + RANDOM.nextDouble() * c.height(), c.getZ() + Math.sin(a) * d,
						Math.cos(a) * out, 0.01, Math.sin(a) * out);
			}
			if (c.dispersing() < 0) ClientSounds.loop("dust:" + c.getId(), c, "earth.dust_loop", 0.8f, 1f);
			else ClientSounds.stopLoop("dust:" + c.getId());
		}
	}

	// ================================================================== helpers

	private static BlockState state(int id, ClientLevel level, Payloads.Fx fx) {
		BlockState s = id > 0 ? Block.stateById(id) : null;
		if (s == null || s.isAir()) s = level.getBlockState(BlockPos.containing(fx.x(), fx.y(), fx.z()).below());
		return s.isAir() ? Blocks.DIRT.defaultBlockState() : s;
	}

	private static ParticleOptions debris(BlockState state) {
		return new BlockParticleOption(ParticleTypes.BLOCK, state);
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	/**
	 * Decision 129: dust is soft grainy puffs in the ground's own colour, and flying debris throws chips of rock with it
	 * ({@link MatterFx}), as fire and air were redrawn in round 20.
	 */
	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (type == ModParticles.DUST) {
			BlockState under = level.getBlockState(BlockPos.containing(x, y - 0.6, z));
			int colour = under.isAir() ? 0x9A8A70 : MatterFx.colour(level, under, x, y - 0.6, z);
			MatterFx.dust(level, x, y, z, vx, vy, vz, colour, 0.3f + RANDOM.nextFloat() * 0.15f);
			return;
		}
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
		if (type instanceof BlockParticleOption b && RANDOM.nextInt(3) == 0) {
			MatterFx.rock(level, x, y, z, vx * 1.2, vy + 0.08, vz * 1.2, MatterFx.colour(level, b.getState(), x, y, z));
		}
	}
}
