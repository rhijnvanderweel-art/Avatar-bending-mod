package com.avatarbending.client.fx;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.hud.AvatarHud;
import com.avatarbending.client.render.AvatarMovesRenderer;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.render.EarthVisualsRenderer;
import com.avatarbending.client.render.FireVisualsRenderer;
import com.avatarbending.client.render.WaterVisualsRenderer;
import com.avatarbending.entity.PhoenixEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Particles, flashes and sky states of the Avatar State moves (decision 109) on the client, and the Phoenix Dive
 * camera: while the local player flies a phoenix (their public visual flag holds its entity id) the camera sits on the
 * bird (at its head, or behind it in third person) but keeps looking where the player looks. The player stays the
 * camera entity, so their look keeps reaching the server, which steers the bird by it (decision 114: switching the
 * camera entity to the bird stopped the client sending the player's rotation, and the bird could not be steered).
 */
public final class AvatarMovesClientFx {
	private static final RandomSource RANDOM = RandomSource.create();

	private AvatarMovesClientFx() {
	}

	public static void register() {
		FxPlayer.register("air.gale_cannon_gather", AvatarMovesClientFx::gather);
		// decision 121: the whole gathering, following the avatar's hands (seed: who, colour: charge ticks, scale: aim ticks)
		FxPlayer.register("air.gale_cannon_vortex", (level, fx, q) -> AvatarMovesRenderer.gather(new Vec3(fx.x(), fx.y(), fx.z()), fx.seed(),
				fx.color(), fx.scale()));
		FxPlayer.register("air.gale_cannon_beam", AvatarMovesClientFx::cannon);
		FxPlayer.register("air.maelstrom_dust", AvatarMovesClientFx::maelstromDust);
		FxPlayer.register("air.maelstrom_rise", AvatarMovesClientFx::maelstromRise);
		FxPlayer.register("water.tsunami_spray", AvatarMovesClientFx::tsunamiSpray);
		FxPlayer.register("water.tsunami_rise", AvatarMovesClientFx::tsunamiRise);
		// decision 121: the tsunami slamming into rising ground and spraying over it, and its debris breaking up
		FxPlayer.register("water.tsunami_slam", AvatarMovesClientFx::tsunamiSlam);
		FxPlayer.register("water.debris_break", (level, fx, q) -> {
			var state = com.avatarbending.client.render.BlockCubes.state(fx.color(), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState());
			for (int k = 0; k < Math.max(4, (int) (14 * q)); k++) {
				spawn(level, new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state),
						fx.x() + rnd1(0.4), fx.y() + rnd1(0.4), fx.z() + rnd1(0.4), rnd1(0.15), RANDOM.nextDouble() * 0.15, rnd1(0.15));
			}
			for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
				spawn(level, ModParticles.SPRAY, fx.x() + rnd1(0.5), fx.y() + rnd1(0.5), fx.z() + rnd1(0.5), rnd1(0.1), 0.1, rnd1(0.1));
			}
		});
		FxPlayer.register("blood.frenzy", AvatarMovesClientFx::frenzy);
		FxPlayer.register("blood.moon_call", (level, fx, q) -> moonBurst(level, fx, q, true));
		FxPlayer.register("blood.moon_dismiss", (level, fx, q) -> moonBurst(level, fx, q, false));
		FxPlayer.register("sky.moon", (level, fx, q) -> AvatarMovesRenderer.moon(fx.scale() > 0 ? fx.dx() : 0));
		FxPlayer.register("sky.comet", (level, fx, q) -> AvatarMovesRenderer.comet(fx.scale() > 0 ? fx.dx() : 0));
		FxPlayer.register("lightning.sky_splitter_charge", AvatarMovesClientFx::splitterCharge);
		FxPlayer.register("lightning.sky_splitter", AvatarMovesClientFx::splitter);
		FxPlayer.register("fire.phoenix_impact", AvatarMovesClientFx::phoenixImpact);
		FxPlayer.register("fire.comet_trail", AvatarMovesClientFx::cometTrail);
		FxPlayer.register("fire.comet_spawn", AvatarMovesClientFx::cometSpawn);
		FxPlayer.register("fire.comet_impact", AvatarMovesClientFx::cometImpact);
		FxPlayer.register("earth.titan_wall_rise", AvatarMovesClientFx::wallRise);
		FxPlayer.register("earth.titan_wall_impact", AvatarMovesClientFx::wallImpact);
		FxPlayer.register("earth.earthen_moon_chunk", AvatarMovesClientFx::moonChunk);
		FxPlayer.register("earth.earthen_moon_impact", AvatarMovesClientFx::earthImpact);
		Cinema.register();
	}

	// ================================================================== the phoenix camera

	/** The phoenix the local player flies right now, or null. */
	private static PhoenixEntity riddenBird;

	/** After the phoenix explodes, the camera stays on the blast a while (decision 121): where, and until when. */
	private static Vec3 lingerAt;
	private static long lingerUntil = -1;

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null) {
			riddenBird = null;
			lingerUntil = -1;
			return;
		}
		PublicBenderState pub = mc.player.getAttached(ModAttachments.PUBLIC);
		int id = pub == null ? 0 : pub.visual(Abilities.PHOENIX_DIVE.id());
		PhoenixEntity was = riddenBird;
		riddenBird = id > 0 && mc.level.getEntity(id) instanceof PhoenixEntity bird ? bird : null;
		if (was != null && riddenBird == null) {
			// the bird is gone (it exploded): pull back and up from where it was and watch the blast before going home
			double back = com.avatarbending.config.BendingConfig.get().d("abilities.fire.phoenix_dive.lingerDistance");
			Vec3 look = mc.player.getLookAngle();
			lingerAt = was.position().subtract(look.scale(back)).add(0, back * 0.45, 0);
			lingerUntil = mc.level.getGameTime() + com.avatarbending.config.BendingConfig.get().i("abilities.fire.phoenix_dive.lingerTicks");
		}
		if (lingerUntil >= 0 && mc.level.getGameTime() >= lingerUntil) lingerUntil = -1;
		// the camera entity must stay the player (only then does the client send where they look)
		if (mc.getCameraEntity() instanceof PhoenixEntity) mc.setCameraEntity(mc.player);
		if (!mc.isPaused()) phoenixTrail(mc.level);
	}

	/**
	 * Every phoenix in sight sheds fire as it flies (decision 125): flames off the whole spread of its wings and embers
	 * and smoke along its train, left hanging in the air behind it, so its path stays written in the sky for a moment.
	 */
	private static void phoenixTrail(ClientLevel level) {
		float q = FxPlayer.quality();
		float scale = com.avatarbending.config.BendingConfig.get().f("abilities.fire.phoenix_dive.birdScale");
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof PhoenixEntity bird)) continue;
			boolean blue = com.avatarbending.client.render.FireModels.isBlue(bird.color());
			double yaw = Math.toRadians(bird.getYRot()), pitch = Math.toRadians(bird.getXRot());
			Vec3 fwd = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
			Vec3 side = new Vec3(Math.cos(yaw), 0, Math.sin(yaw));
			Vec3 at = bird.position().add(0, 0.6, 0);
			int n = Math.max(2, (int) (6 * q));
			for (int k = 0; k < n; k++) {
				Vec3 wing = at.add(side.scale(rnd1(1.3) * scale)).add(fwd.scale(-RANDOM.nextDouble() * 0.4 * scale)).add(0, rnd1(0.5), 0);
				spawn(level, k % 3 == 0 ? (blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER) : (blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME),
						wing.x, wing.y, wing.z, rnd1(0.03), 0.01 + rnd1(0.02), rnd1(0.03));
				Vec3 train = at.add(fwd.scale(-(0.5 + 1.7 * RANDOM.nextDouble()) * scale)).add(rnd1(0.6), rnd1(0.5), rnd1(0.6));
				spawn(level, k % 4 == 0 ? ModParticles.SMOKE : (blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER), train.x, train.y, train.z,
						rnd1(0.02), -0.01 + rnd1(0.02), rnd1(0.02));
			}
		}
	}

	/** True while the local player flies this bird. */
	public static boolean riding(Entity bird) {
		return bird != null && bird == riddenBird;
	}

	/** True while the local player flies a phoenix. */
	public static boolean ridingPhoenix() {
		return riddenBird != null && !riddenBird.isRemoved() || lingerUntil >= 0;
	}

	/**
	 * Where the camera sits this frame while the local player flies a phoenix ({@code look}: where they look), or
	 * null: at the bird's head in first person, a little behind and above it otherwise.
	 */
	public static Vec3 phoenixCamera(float pt, Vec3 look) {
		PhoenixEntity bird = riddenBird;
		if ((bird == null || bird.isRemoved()) && lingerUntil >= 0 && lingerAt != null) return lingerAt;
		if (bird == null || bird.isRemoved()) return null;
		Vec3 at = new Vec3(Mth.lerp(pt, bird.xo, bird.getX()), Mth.lerp(pt, bird.yo, bird.getY()) + 0.6, Mth.lerp(pt, bird.zo, bird.getZ()));
		// always behind the bird, a little further back than vanilla's third person, so the flyer sees all round it
		double back = com.avatarbending.config.BendingConfig.get().d("abilities.fire.phoenix_dive.cameraDistance");
		return at.subtract(look.scale(back)).add(0, back * 0.22, 0);
	}

	// ================================================================== air

	/** Streams of air rushing in from all around into the hands. */
	private static void gather(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		int n = Math.max(4, (int) (14 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			Vec3 from = c.add(rnd(1).normalize().scale(4 + RANDOM.nextDouble() * 5));
			Vec3 v = c.subtract(from).scale(0.09);
			spawn(level, k % 3 == 0 ? ModParticles.AIR_PUFF : ModParticles.WIND_STREAK, from.x, from.y, from.z, v.x, v.y, v.z);
		}
		if (RANDOM.nextFloat() < 0.6f) spawn(level, ModParticles.AIR_RING, c.x, c.y, c.z, 0, 0, 0);
		// decision 121: dust, grass and leaves torn off the ground all round and dragged in too
		for (int k = 0; k < Math.max(2, (int) (10 * q * fx.scale())); k++) {
			double ang = RANDOM.nextDouble() * Math.PI * 2, d = 8 + RANDOM.nextDouble() * 16;
			double x = c.x + Math.cos(ang) * d, z = c.z + Math.sin(ang) * d;
			net.minecraft.core.BlockPos ground = net.minecraft.core.BlockPos.containing(x, c.y - 1.5, z);
			for (int up = 0; up < 6 && level.getBlockState(ground).isAir(); up++) ground = ground.below();
			var state = level.getBlockState(ground);
			Vec3 from = new Vec3(x, ground.getY() + 1.1, z);
			Vec3 v = c.subtract(from).scale(0.06).add(0, 0.12, 0);
			spawn(level, state.isAir() ? ModParticles.DUST : new net.minecraft.core.particles.BlockParticleOption(
					net.minecraft.core.particles.ParticleTypes.BLOCK, state), from.x, from.y, from.z, v.x, v.y, v.z);
			if (k % 2 == 0) spawn(level, ModParticles.DUST, from.x, from.y, from.z, v.x * 1.2, v.y, v.z * 1.2);
		}
	}

	private static void cannon(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz()).normalize();
		AvatarMovesRenderer.beam(from, dir, fx.scale());
		BenderVisualsRenderer.shockwave(from.add(0, -1.4, 0), 9f, 16);
		for (float t = 0; t < fx.scale(); t += 2.5f / Math.max(0.3f, q)) {
			Vec3 p = from.add(dir.scale(t));
			spawn(level, ModParticles.AIR_PUFF, p.x, p.y, p.z, rnd1(0.25), rnd1(0.25), rnd1(0.25));
			if (RANDOM.nextFloat() < 0.3f) spawn(level, ModParticles.DUST, p.x, p.y, p.z, rnd1(0.4), rnd1(0.2), rnd1(0.4));
		}
		flashNear(from, 40, 0.6f);
	}

	private static void maelstromDust(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = fx.scale();
		for (int k = 0; k < Math.max(4, (int) (16 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double d = r * (0.6 + RANDOM.nextDouble() * 1.4);
			double x = c.x + Math.cos(a) * d, z = c.z + Math.sin(a) * d;
			spawn(level, ModParticles.DUST, x, c.y + RANDOM.nextDouble() * 3, z, -Math.sin(a) * 0.6, 0.25 + RANDOM.nextDouble() * 0.3,
					Math.cos(a) * 0.6);
		}
	}

	private static void maelstromRise(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			spawn(level, ModParticles.WIND_STREAK, c.x + Math.cos(a) * 2, c.y + RANDOM.nextDouble() * 2, c.z + Math.sin(a) * 2,
					-Math.sin(a) * 0.8, 0.6, Math.cos(a) * 0.8);
		}
	}

	// ================================================================== water and blood

	private static void tsunamiSpray(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), 0, fx.dz());
		Vec3 right = new Vec3(-dir.z, 0, dir.x);
		float half = fx.scale();
		// decision 125: the front is thousands of blocks long; the spray goes up along the stretch nearest the viewer
		Minecraft mc = Minecraft.getInstance();
		double near = mc.player == null ? 0 : Mth.clamp(mc.player.position().subtract(c).dot(right), -half, half);
		double spread = Math.min(half, 90.0);
		for (int k = 0; k < Math.max(6, (int) (30 * q)); k++) {
			double s = Mth.clamp(near + (RANDOM.nextDouble() * 2 - 1) * spread, -half, half);
			Vec3 p = c.add(right.scale(s));
			spawn(level, k % 3 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, p.x, p.y + RANDOM.nextDouble() * 4, p.z,
					dir.x * 0.6 + rnd1(0.2), 0.4 + RANDOM.nextDouble() * 0.5, dir.z * 0.6 + rnd1(0.2));
		}
	}

	/**
	 * The tsunami slams into rising ground (decision 121): a sheet of spray shoots up the face of it and over the top, as
	 * high as the water that was still above the ground there ({@code scale}), with white mist and falling drops.
	 */
	private static void tsunamiSlam(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), 0, fx.dz());
		Vec3 right = new Vec3(-dir.z, 0, dir.x);
		float high = fx.scale();
		double up = Math.sqrt(2 * 0.04 * Math.min(60f, high)) * 1.1;
		for (int k = 0; k < Math.max(8, (int) (36 * q)); k++) {
			Vec3 p = c.add(right.scale(rnd1(8.0))).add(0, RANDOM.nextDouble() * 2, 0);
			double vy = up * (0.5 + RANDOM.nextDouble() * 0.6);
			spawn(level, k % 4 == 0 ? ModParticles.WATER_DROP : ModParticles.SPRAY, p.x, p.y, p.z,
					dir.x * (0.3 + RANDOM.nextDouble() * 0.4) + rnd1(0.15), vy, dir.z * (0.3 + RANDOM.nextDouble() * 0.4) + rnd1(0.15));
		}
		for (int k = 0; k < Math.max(3, (int) (10 * q)); k++) {
			Vec3 p = c.add(right.scale(rnd1(10.0))).add(dir.scale(RANDOM.nextDouble() * 3)).add(0, RANDOM.nextDouble() * Math.min(high, 20f), 0);
			spawn(level, ModParticles.AIR_PUFF, p.x, p.y, p.z, dir.x * 0.1, 0.05, dir.z * 0.1);
		}
	}

	private static void tsunamiRise(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		WaterVisualsRenderer.ring(c, fx.scale() * 0.5f, 40);
		tsunamiSpray(level, fx, q * 2);
	}

	private static void frenzy(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = fx.scale();
		for (int k = 0; k < Math.max(10, (int) (60 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double d = RANDOM.nextDouble() * r;
			spawn(level, ModParticles.BLOOD_MOTE, c.x + Math.cos(a) * d, c.y + RANDOM.nextDouble() * 3, c.z + Math.sin(a) * d,
					-Math.cos(a) * 0.3, 0.05, -Math.sin(a) * 0.3);
		}
	}

	private static void moonBurst(ClientLevel level, Payloads.Fx fx, float q, boolean rising) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		for (int k = 0; k < Math.max(8, (int) (40 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			spawn(level, rising ? ModParticles.SPARK_BLUE : ModParticles.BLOOD_MOTE, c.x + Math.cos(a) * 0.6, c.y, c.z + Math.sin(a) * 0.6,
					Math.cos(a) * 0.05, rising ? 0.6 + RANDOM.nextDouble() * 0.4 : -0.1, Math.sin(a) * 0.05);
		}
		if (rising) flashNear(c, 60, 0.35f);
	}

	// ================================================================== fire and lightning

	private static void splitterCharge(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		for (int k = 0; k < Math.max(4, (int) (16 * q)); k++) {
			spawn(level, ModParticles.SPARK_BLUE, c.x + rnd1(0.4), c.y + rnd1(0.4), c.z + rnd1(0.4), rnd1(0.1), 0.4, rnd1(0.1));
		}
	}

	private static void splitter(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		AvatarMovesRenderer.splitter(c, fx.scale(), fx.seed());
		BenderVisualsRenderer.shockwave(c.add(0, 0.1, 0), fx.scale() * 2.5f, 18);
		for (int k = 0; k < Math.max(16, (int) (80 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double sp = 0.3 + RANDOM.nextDouble() * 0.8;
			spawn(level, k % 4 == 0 ? ModParticles.DUST : ModParticles.SPARK_BLUE, c.x, c.y + 0.3, c.z, Math.cos(a) * sp,
					0.2 + RANDOM.nextDouble() * 0.6, Math.sin(a) * sp);
		}
		flashNear(c, 120, 1f);
	}

	/**
	 * The phoenix's explosion (decision 121: it was over too fast and seen from too far): a fireball half again the
	 * blast's radius that fades slowly, a white-hot core that lingers, a column of fire and smoke boiling up into a
	 * cloud, three shock rings racing out, dust and flying rock, embers raining down and the crater glowing.
	 *
	 * <p>Decision 125: it wrecks far more, and shows it. The burst's direction carries how far and how long the blast
	 * wave runs: a wall of fire races out with it, in step with the trees and walls the server tears down, with dust
	 * rolling out under it; second fireballs burst up round the first; far more rock is thrown, and further; and a
	 * rain of burning debris comes down over the whole scorched ground.
	 */
	private static void phoenixImpact(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		boolean blue = com.avatarbending.client.render.FireModels.isBlue(fx.color());
		float r = fx.scale();
		float waveRadius = Math.max(r, fx.dx());
		float waveTicks = Math.max(10f, fx.dy());
		FireVisualsRenderer.fireball(c, r * 1.5f, 70, blue);
		FireVisualsRenderer.fireball(c.add(0, r * 0.2, 0), r * 0.7f, 100, blue);
		FireVisualsRenderer.fireball(c.add(0, r * 1.1, 0), r * 0.9f, 120, blue);
		// the cloud: fire boiling up and spreading into a cap far above
		FireVisualsRenderer.fireball(c.add(0, r * 2.0, 0), r * 1.2f, 150, blue);
		for (int k = 0; k < 5; k++) {
			double a = k * Math.PI * 2 / 5 + RANDOM.nextDouble();
			FireVisualsRenderer.fireball(c.add(Math.cos(a) * r * 0.9, r * 0.15, Math.sin(a) * r * 0.9), r * (0.45f + 0.2f * RANDOM.nextFloat()), 60 + k * 8, blue);
		}
		FireVisualsRenderer.fireShockwave(c, r * 2f, 26, blue);
		FireVisualsRenderer.fireShockwave(c, r * 3.2f, 40, blue);
		FireVisualsRenderer.fireWall(c, waveRadius, waveTicks, blue);
		BenderVisualsRenderer.shockwave(c.add(0, 0.3, 0), waveRadius * 1.3f, waveTicks * 1.2f);
		EarthVisualsRenderer.dustRing(c, r * 2.2f, 90);
		EarthVisualsRenderer.dustRing(c, waveRadius, waveTicks * 1.6f);
		AvatarMovesRenderer.craterGlow(c, r * 1.4f, blue ? 0x4F9CFF : 0xFF6A20, 320);
		// the beam from the sky lingers, stabbing into the ground (seed: its life in ticks)
		AvatarMovesRenderer.pillar(c, r * 0.6f, fx.color(), Math.max(30, fx.seed()));
		for (int k = 0; k < Math.min(84, Math.max(30, (int) (80 * q))); k++) {
			Vec3 v = rnd(1).normalize().scale(1.0 + RANDOM.nextDouble() * 2.2);
			EarthVisualsRenderer.chunk(c.add(0, 2, 0), new Vec3(v.x, Math.abs(v.y) + 0.9, v.z), 0.7f + RANDOM.nextFloat() * 2.2f, 90, RANDOM.nextInt());
		}
		for (int k = 0; k < Math.max(60, (int) (260 * q)); k++) {
			Vec3 v = rnd(1).normalize().scale(0.5 + RANDOM.nextDouble() * 1.6);
			spawn(level, blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME, c.x, c.y + 1, c.z, v.x, Math.abs(v.y) * 0.9, v.z);
			if (k % 2 == 0) spawn(level, ModParticles.SMOKE, c.x + rnd1(r * 0.3), c.y + 2, c.z + rnd1(r * 0.3), v.x * 0.3, 0.5 + Math.abs(v.y) * 0.5, v.z * 0.3);
		}
		// the boiling column: fire and smoke climbing far above the blast
		for (int k = 0; k < Math.max(60, (int) (240 * q)); k++) {
			double up = 0.8 + RANDOM.nextDouble() * 2.6;
			spawn(level, k % 3 == 0 ? (blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME) : ModParticles.SMOKE, c.x + rnd1(r * 0.25), c.y + 1,
					c.z + rnd1(r * 0.25), rnd1(0.2), up, rnd1(0.2));
		}
		// burning debris raining down over all the scorched ground
		for (int k = 0; k < Math.max(60, (int) (260 * q)); k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2, d = Math.sqrt(RANDOM.nextDouble()) * waveRadius;
			spawn(level, blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER, c.x + Math.cos(a) * d, c.y + r * (0.5 + RANDOM.nextDouble()), c.z + Math.sin(a) * d,
					rnd1(0.1), -0.15, rnd1(0.1));
		}
		flashNear(c, waveRadius * 2.0, 1f);
	}

	private static void cometTrail(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = fx.scale() * 0.5f;
		for (int k = 0; k < Math.max(6, (int) (24 * q)); k++) {
			Vec3 p = c.add(rnd(1).normalize().scale(r * (0.7 + RANDOM.nextDouble() * 0.5)));
			spawn(level, k % 3 == 0 ? ModParticles.SMOKE : ModParticles.FLAME, p.x, p.y, p.z, -fx.dx() * 0.6 + rnd1(0.2),
					-fx.dy() * 0.6 + 0.1, -fx.dz() * 0.6 + rnd1(0.2));
		}
	}

	private static void cometSpawn(ClientLevel level, Payloads.Fx fx, float q) {
		AvatarMovesRenderer.craterGlow(new Vec3(fx.x(), fx.y(), fx.z()), fx.scale(), 0xFFB060, 30);
	}

	private static void cometImpact(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = fx.scale();
		FireVisualsRenderer.fireball(c, r * 1.3f, 50, false);
		FireVisualsRenderer.fireShockwave(c, r * 3f, 40, false);
		BenderVisualsRenderer.shockwave(c.add(0, 0.2, 0), r * 4f, 50);
		EarthVisualsRenderer.dustRing(c, r * 2.5f, 80);
		AvatarMovesRenderer.craterGlow(c, r, 0xFF6A20, 200);
		for (int k = 0; k < Math.max(12, (int) (40 * q)); k++) {
			Vec3 v = rnd(1).normalize().scale(0.6 + RANDOM.nextDouble());
			EarthVisualsRenderer.chunk(c.add(0, 2, 0), new Vec3(v.x, Math.abs(v.y) + 0.6, v.z), 0.6f + RANDOM.nextFloat() * 1.4f, 60,
					RANDOM.nextInt());
		}
		for (int k = 0; k < Math.max(30, (int) (150 * q)); k++) {
			Vec3 v = rnd(1).normalize().scale(0.5 + RANDOM.nextDouble() * 1.5);
			spawn(level, k % 2 == 0 ? ModParticles.FLAME : ModParticles.SMOKE, c.x, c.y + 2, c.z, v.x, Math.abs(v.y), v.z);
		}
		// a towering column of fire and smoke over the crater, and embers raining down all round (decision 115)
		for (int k = 0; k < Math.max(40, (int) (180 * q)); k++) {
			double up = 0.9 + RANDOM.nextDouble() * 1.8;
			spawn(level, k % 3 == 0 ? ModParticles.FLAME : ModParticles.SMOKE, c.x + rnd1(r * 0.4), c.y + 1, c.z + rnd1(r * 0.4), rnd1(0.25),
					up, rnd1(0.25));
		}
		for (int k = 0; k < Math.max(30, (int) (120 * q)); k++) {
			spawn(level, ModParticles.EMBER, c.x + rnd1(r * 2), c.y + 18 + RANDOM.nextDouble() * 25, c.z + rnd1(r * 2), rnd1(0.05), -0.25, rnd1(0.05));
		}
		flashNear(c, 260, 1f);
	}

	// ================================================================== earth

	private static void wallRise(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), 0, fx.dz());
		Vec3 right = new Vec3(-dir.z, 0, dir.x);
		float half = fx.scale() * 0.5f;
		for (int k = 0; k < Math.max(8, (int) (30 * q)); k++) {
			Vec3 p = c.add(right.scale((RANDOM.nextDouble() * 2 - 1) * half)).add(dir.scale(rnd1(1.5)));
			spawn(level, ModParticles.DUST, p.x, p.y + 0.3, p.z, rnd1(0.2), 0.2 + RANDOM.nextDouble() * 0.3, rnd1(0.2));
			if (k % 6 == 0) EarthVisualsRenderer.chunk(p, new Vec3(rnd1(0.2), 0.5, rnd1(0.2)), 0.5f + RANDOM.nextFloat(), 30, RANDOM.nextInt());
		}
	}

	private static void wallImpact(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 base = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), 0, fx.dz());
		Vec3 right = new Vec3(-dir.z, 0, dir.x);
		float half = fx.scale() * 0.5f;
		for (float z = 6; z < 200; z += 12) {
			EarthVisualsRenderer.dustRing(base.add(dir.scale(z)), half * 1.2f, 70);
		}
		for (int k = 0; k < Math.max(40, (int) (200 * q)); k++) {
			Vec3 p = base.add(dir.scale(RANDOM.nextDouble() * 200)).add(right.scale((RANDOM.nextDouble() * 2 - 1) * half));
			spawn(level, ModParticles.DUST, p.x, p.y + 1, p.z, rnd1(0.5), 0.3 + RANDOM.nextDouble() * 0.6, rnd1(0.5));
			if (k % 8 == 0) EarthVisualsRenderer.chunk(p.add(0, 1, 0), new Vec3(rnd1(0.4), 0.6, rnd1(0.4)), 0.6f + RANDOM.nextFloat(), 40, RANDOM.nextInt());
		}
		flashNear(base.add(dir.scale(100)), 200, 0.7f);
	}

	private static void moonChunk(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 to = new Vec3(fx.dx(), fx.dy(), fx.dz());
		EarthVisualsRenderer.chunk(c, to.scale(1 / 30.0), 0.7f + RANDOM.nextFloat() * 0.6f, 30, RANDOM.nextInt());
		spawn(level, ModParticles.DUST, c.x, c.y, c.z, rnd1(0.1), 0.2, rnd1(0.1));
	}

	private static void earthImpact(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = fx.scale();
		EarthVisualsRenderer.dustRing(c, r * 3f, 90);
		BenderVisualsRenderer.shockwave(c.add(0, 0.2, 0), r * 4f, 50);
		for (int k = 0; k < Math.max(16, (int) (60 * q)); k++) {
			Vec3 v = rnd(1).normalize().scale(0.6 + RANDOM.nextDouble() * 1.2);
			EarthVisualsRenderer.chunk(c.add(0, 2, 0), new Vec3(v.x, Math.abs(v.y) + 0.7, v.z), 0.8f + RANDOM.nextFloat() * 1.6f, 70,
					RANDOM.nextInt());
		}
		for (int k = 0; k < Math.max(30, (int) (160 * q)); k++) {
			Vec3 v = rnd(1).normalize().scale(0.4 + RANDOM.nextDouble() * 1.4);
			spawn(level, ModParticles.DUST, c.x, c.y + 1, c.z, v.x, Math.abs(v.y) * 0.8, v.z);
		}
		flashNear(c, 200, 0.6f);
	}

	// ================================================================== helpers

	/** A flash on the local screen, stronger the closer the player stands. */
	private static void flashNear(Vec3 at, double range, float strength) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) return;
		double d = mc.player.position().distanceTo(at);
		if (d < range) AvatarHud.flash((float) (strength * (1 - d / range)));
	}

	private static Vec3 rnd(double r) {
		return new Vec3(rnd1(r), rnd1(r), rnd1(r));
	}

	private static double rnd1(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
