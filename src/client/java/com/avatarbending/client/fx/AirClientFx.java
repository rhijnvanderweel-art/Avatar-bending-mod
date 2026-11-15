package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.BenderVisualsRenderer;
import com.avatarbending.client.render.Vfx;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.entity.TwisterEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Every air effect and loop sound on the client that is not a shape drawn every frame (those are in the renderers of
 * {@code client.render}). Three sources, all of them the same for every player who can see it: effect entities (gusts,
 * blades, twisters) tick here; benders' public visual flags (Vortex Beam, Air Scooter, Wind Sphere, Sky Tempest) are
 * followed each tick; and server bursts arrive as {@link Payloads.Fx}. Nothing is drawn beyond
 * {@code client.fxCullDistance}; loop sounds follow their entity and stop with the visual.
 *
 * <p>Decision 128 made the wind read as motion: streaks that fly along it and stretch with their speed, curls of wind
 * that open and fade, shock rings that race out across the line of a blow, dust kicked up from the ground, and for
 * Sky Tempest a vortex that throws the bender into the sky. The vanilla-particle budget ({@link #spawn}) is still
 * shared by all elements for the particles left (block debris, the Stomp Burst).
 */
public final class AirClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static int budget;
	private static final Set<String> liveLoops = new HashSet<>();
	/** The colour of dust kicked up by wind. */
	private static final int DUST = 0x9C8D78;

	private AirClientFx() {
	}

	public static void register() {
		FxPlayer.register("air.burst", AirClientFx::burst);
		FxPlayer.register("air.fade", AirClientFx::fade);
		FxPlayer.register("air.stomp", AirClientFx::stomp);
		FxPlayer.register("air.sphere_hit", AirClientFx::sphereHit);
		FxPlayer.register("air.sphere_pop", AirClientFx::spherePop);
		FxPlayer.register("air.tempest_launch", AirClientFx::tempestLaunch);
	}

	// ================================================================== the sprites wind is made of (decision 128)

	/** A curl of wind that opens up and fades. */
	public static Vfx.Sprite wisp(Vec3 at, float size, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.WISP, at, life).size(size, 1.9f).drag(0.9f, 0f).alpha(alpha).fade(0.12f, 0.4f)
				.spin(RANDOM.nextFloat() * 6.283f, (RANDOM.nextBoolean() ? 1 : -1) * (0.12f + RANDOM.nextFloat() * 0.15f));
	}

	/** A streak of wind flying along {@code vel}, longer the faster it goes. */
	public static Vfx.Sprite streak(Vec3 at, Vec3 vel, float width, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.STREAK, at, life).vel(vel).size(width, 1f).stretch(2.2f).drag(0.92f, 0f).alpha(alpha).fade(0.1f, 0.45f);
	}

	/** Dust kicked up off the ground. */
	public static Vfx.Sprite dust(Vec3 at, float size, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.SMOKE, at, life).size(size, 2.4f).drag(0.88f, -0.002f).color(DUST, 0xB8AC98).alpha(alpha).fade(0.1f, 0.35f)
				.spin(RANDOM.nextFloat() * 6.283f, (RANDOM.nextFloat() - 0.5f) * 0.1f);
	}

	/** A shock ring racing out across {@code normal}: from {@code size} to {@code size * grow} in {@code life} ticks. */
	public static Vfx.Sprite ring(Vec3 at, Vec3 normal, float size, float grow, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.RING, at, life).normal(normal).size(size, grow).alpha(alpha).fade(0f, 0.3f).spin(RANDOM.nextFloat() * 6.283f, 0.05f);
	}

	/** A unit vector perpendicular to {@code dir}, at angle {@code a} around it. */
	private static Vec3 perp(Vec3 dir, double a) {
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		return side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	/** The block under {@code at} within {@code depth} blocks that is not air, or null. */
	private static BlockPos groundBelow(ClientLevel level, Vec3 at, double depth) {
		for (int d = 0; d <= Math.ceil(depth); d++) {
			BlockPos p = BlockPos.containing(at.x, at.y - d, at.z);
			if (!level.getBlockState(p).isAir()) return p;
		}
		return null;
	}

	/** Dust and bits of the ground blown out radially from {@code at} on the ground block {@code ground}. */
	private static void kickDust(ClientLevel level, Vec3 at, BlockPos ground, int n, double speed, float size) {
		BlockState below = level.getBlockState(ground);
		double y = ground.getY() + 1.05;
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			dust(new Vec3(at.x, y, at.z).add(out.scale(0.3)), size, 22 + RANDOM.nextInt(14), 0.45f).vel(out.scale(speed * (0.6 + 0.6 * RANDOM.nextDouble())).add(0, 0.03, 0));
			if (k % 3 == 0 && !below.isAir()) {
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), at.x + out.x * 0.5, y, at.z + out.z * 0.5, out.x * speed, 0.2, out.z * speed);
			}
		}
	}

	// ================================================================== per tick

	/** Called once per client tick before entities tick: resets the particle budget and follows bender visuals. */
	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		String q = BendingConfig.local().s("client.effectQuality");
		budget = BendingConfig.local().i("client.maxParticlesPerTick." + (q.isEmpty() ? "normal" : q));
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			boolean run = !mc.isPaused();
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub == null || pub.visuals().isEmpty()) continue;
				benderVisuals(level, le, pub, wanted, run);
			}
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	private static void benderVisuals(ClientLevel level, LivingEntity e, PublicBenderState pub, Set<String> loops, boolean run) {
		boolean self = FireClientFx.self(e);
		if (pub.visual("air.vortex_beam") != 0) {
			if (run) vortexBeam(e, self);
			loop(loops, "vortex:" + e.getId(), e, "air.vortex_loop");
		}
		if (pub.visual("air.air_scooter") != 0) {
			if (run) scooterBall(level, e);
			loop(loops, "scooter:" + e.getId(), e, "air.scooter_loop");
		}
		int sphere = pub.visual("air.wind_sphere");
		if (sphere != 0) {
			if (run && RANDOM.nextFloat() < 0.8f) {
				double r = sphere / 100.0;
				Vec3 c = e.position().add(0, e.getBbHeight() * 0.5, 0);
				Vec3 n = new Vec3(rnd(1), rnd(1), rnd(1));
				if (n.lengthSqr() > 1e-4) {
					n = n.normalize();
					Vec3 t = n.cross(new Vec3(0, 1, 0));
					wisp(c.add(n.scale(r)), 0.28f, 14, self ? 0.18f : 0.38f).vel(t.scale(0.06));
				}
			}
			loop(loops, "sphere:" + e.getId(), e, "air.sphere_loop");
		}
		if (pub.visual("air.sky_tempest") != 0) {
			if (run) tempestStorm(e);
			loop(loops, "tempest:" + e.getId(), e, "air.v_elytra");
		}
	}

	private static void loop(Set<String> loops, String key, Entity e, String sound) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, 1f, 1f);
	}

	/** Vortex Beam: streaks of wind racing down the tunnel towards the bender, spiralling as they come, and a few curls. */
	private static void vortexBeam(LivingEntity e, boolean self) {
		double range = BendingConfig.get().d("abilities.air.vortex_beam.range");
		Vec3 eye = e.getEyePosition().add(0, -0.2, 0);
		Vec3 dir = e.getLookAngle();
		int n = Vfx.count(5);
		for (int k = 0; k < n; k++) {
			double f = 0.15 + 0.85 * RANDOM.nextDouble();
			double a = RANDOM.nextDouble() * Math.PI * 2;
			Vec3 out = perp(dir, a);
			Vec3 at = eye.add(dir.scale(range * f)).add(out.scale(0.18 + 1.1 * f));
			Vec3 v = dir.scale(-0.5).add(perp(dir, a + Math.PI / 2).scale(0.18)).add(out.scale(-0.04));
			streak(at, v, 0.035f, 6 + RANDOM.nextInt(4), self ? 0.45f : 0.75f);
		}
		if (RANDOM.nextFloat() < 0.6f) {
			wisp(eye.add(dir.scale(range * (0.4 + 0.6 * RANDOM.nextDouble()))), 0.35f, 12, 0.4f).vel(dir.scale(-0.3));
		}
	}

	/** Air Scooter: curls flung off the ball, streaks streaming off behind at speed, dust kicked up from the ground. */
	private static void scooterBall(ClientLevel level, LivingEntity e) {
		double r = BendingConfig.get().d("abilities.air.air_scooter.ballRadius");
		Vec3 c = e.position().add(0, r * 0.7, 0);
		if (RANDOM.nextFloat() < 0.8f) {
			double a = e.tickCount * 0.9 + RANDOM.nextDouble() * Math.PI;
			Vec3 out = new Vec3(Math.cos(a), rnd(0.6), Math.sin(a)).normalize();
			wisp(c.add(out.scale(r * 1.1)), 0.18f, 10, 0.5f).vel(new Vec3(-out.z, 0.02, out.x).scale(0.15));
		}
		double vx = e.getX() - e.xo, vz = e.getZ() - e.zo;
		double sp = Math.sqrt(vx * vx + vz * vz);
		if (sp > 0.18) {
			int streaks = Vfx.count((float) (sp * 6));
			for (int k = 0; k < streaks; k++) {
				Vec3 at = c.add(-vx * 1.2 + rnd(r * 0.9), rnd(r * 0.8), -vz * 1.2 + rnd(r * 0.9));
				streak(at, new Vec3(-vx * 0.4, 0.01, -vz * 0.4), 0.03f, 6 + RANDOM.nextInt(4), 0.7f);
			}
		}
		if (e.onGround() && sp > 0.1 && RANDOM.nextFloat() < 0.7f) {
			BlockPos g = BlockPos.containing(e.getX(), e.getY() - 0.2, e.getZ());
			BlockState below = level.getBlockState(g);
			if (!below.isAir()) {
				dust(new Vec3(e.getX() - vx * 2, g.getY() + 1.05, e.getZ() - vz * 2), 0.22f, 20, 0.35f).vel(rnd(0.04), 0.03, rnd(0.04));
				if (RANDOM.nextFloat() < 0.4f) {
					spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), e.getX(), e.getY() + 0.1, e.getZ(), rnd(0.1), 0.1, rnd(0.1));
				}
			}
		}
	}

	/** Sky Tempest's storm round the hovering bender: streaks wheeling round and under them, curls falling away. */
	private static void tempestStorm(LivingEntity e) {
		Vec3 c = e.position();
		int n = Vfx.count(4);
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double r = 1.4 + RANDOM.nextDouble() * 2.2;
			Vec3 at = c.add(Math.cos(a) * r, -0.3 + rnd(0.8), Math.sin(a) * r);
			streak(at, new Vec3(-Math.sin(a) * 0.45, -0.04, Math.cos(a) * 0.45), 0.045f, 7 + RANDOM.nextInt(4), 0.75f);
		}
		if (RANDOM.nextFloat() < 0.7f) wisp(c.add(rnd(1.5), -0.6, rnd(1.5)), 0.5f, 16, 0.4f).vel(rnd(0.03), -0.12, rnd(0.03));
	}

	// ================================================================== effect entities

	public static void effectTick(BendingEffectEntity entity) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		if (entity.distanceToSqr(cam) > cull * cull) return;
		if (entity instanceof AirProjectile p) projectileTrail(level, p);
		else if (entity instanceof TwisterEntity t) twister(level, t);
	}

	/**
	 * Behind air in flight: a gust leaves curls and streaks across its whole front and raises dust where it skims the
	 * ground; a blade sheds streaks off its edge that hang back behind it.
	 */
	private static void projectileTrail(ClientLevel level, AirProjectile p) {
		Vec3 v = p.getDeltaMovement();
		Vec3 dir = v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		double half = p.size() * 0.5;
		if (p.kind() == AirProjectile.GUST) {
			int n = Vfx.count(4);
			for (int k = 0; k < n; k++) {
				Vec3 out = perp(dir, RANDOM.nextDouble() * Math.PI * 2);
				Vec3 at = p.position().subtract(v.scale(RANDOM.nextDouble())).add(out.scale(half * (0.4 + 0.5 * RANDOM.nextDouble())));
				if (k % 2 == 0) streak(at, v.scale(0.55).add(out.scale(0.05)), 0.04f, 6 + RANDOM.nextInt(3), 0.7f);
				else wisp(at, (float) half * 0.4f, 10 + RANDOM.nextInt(5), 0.45f).vel(v.scale(0.12).add(out.scale(0.04)));
			}
			BlockPos g = groundBelow(level, p.position(), 1.6);
			if (g != null && RANDOM.nextFloat() < 0.8f) {
				dust(new Vec3(p.getX() + rnd(half), g.getY() + 1.05, p.getZ() + rnd(half)), 0.3f, 22, 0.4f).vel(v.scale(0.2).add(rnd(0.05), 0.04, rnd(0.05)));
			}
			return;
		}
		double roll = Math.toRadians(p.roll());
		Vec3 across = side.scale(Math.cos(roll)).add(up.scale(Math.sin(roll)));
		int n = Vfx.count(4);
		for (int k = 0; k < n; k++) {
			double t = RANDOM.nextDouble() * 2 - 1;
			Vec3 at = p.position().add(across.scale(t * half * 0.95)).add(dir.scale(-(t * t) * half * 0.55)).subtract(v.scale(RANDOM.nextDouble()));
			streak(at, v.scale(0.3), 0.03f, 6 + RANDOM.nextInt(4), 0.65f);
		}
		if (RANDOM.nextFloat() < 0.5f) wisp(p.position().subtract(v.scale(0.5)), (float) half * 0.35f, 9, 0.35f).vel(v.scale(0.1));
	}

	/**
	 * The tornado on the ground: dust swirling out of its foot, curls of wind climbing its sides, and bits of the
	 * ground torn up into it.
	 */
	private static void twister(ClientLevel level, TwisterEntity t) {
		Vec3 base = t.position();
		double height = t.size();
		double spin = t.tickCount * 0.35;
		int n = Vfx.count(3);
		for (int k = 0; k < n; k++) {
			double a = spin + RANDOM.nextDouble() * Math.PI * 2;
			double r = 1.0 + RANDOM.nextDouble() * 1.6;
			Vec3 tangent = new Vec3(-Math.sin(a), 0, Math.cos(a));
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			dust(base.add(out.scale(r)).add(0, 0.2, 0), 0.4f, 24 + RANDOM.nextInt(12), 0.42f).vel(tangent.scale(0.28).add(out.scale(0.05)).add(0, 0.05, 0));
		}
		int climb = Vfx.count(2);
		for (int k = 0; k < climb; k++) {
			double h = RANDOM.nextDouble() * height;
			double r = 0.32 + 2.5 * Math.pow(h / height, 1.45);
			double a = spin + RANDOM.nextDouble() * Math.PI * 2;
			Vec3 at = base.add(Math.cos(a) * r, h, Math.sin(a) * r);
			wisp(at, (float) (0.25 + r * 0.25), 12, 0.45f).vel(-Math.sin(a) * 0.3, 0.12, Math.cos(a) * 0.3);
		}
		if (RANDOM.nextFloat() < 0.6f) {
			BlockState below = level.getBlockState(BlockPos.containing(base.x, base.y - 0.3, base.z));
			if (!below.isAir()) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), base.x + Math.cos(a) * 1.2, base.y + 0.1,
						base.z + Math.sin(a) * 1.2, -Math.sin(a) * 0.2, 0.25, Math.cos(a) * 0.2);
			}
		}
		ClientSounds.loop("twister:" + t.getId(), t, "air.twister_loop", 1f, 1f);
	}

	// ================================================================== bursts from the server

	/**
	 * Air striking (scale = the wave's size; dir along the blow, or back off a wall): a shock ring racing out across the
	 * line of the blow and a second one after it, streaks flung out across it, curls of wind, dust off the ground.
	 */
	private static void burst(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : dir.normalize();
		float s = Mth.clamp(fx.scale(), 0.6f, 4f);
		ring(c, dir, 0.25f * s, 7f, 9, 0.8f);
		ring(c.add(dir.scale(0.2)), dir, 0.2f * s, 9f, 13, 0.45f).fade(0.25f, 0.5f);
		Vfx.spawn(Vfx.Kind.GLOW, c, 6).size(1.1f * s, 1.4f).color(0xE6F6FF, 0xE6F6FF).alpha(0.3f).fade(0f, 0.2f);
		int n = Vfx.count(12);
		for (int k = 0; k < n; k++) {
			Vec3 out = perp(dir, k * Math.PI * 2 / n + RANDOM.nextDouble() * 0.3);
			streak(c.add(out.scale(0.2 * s)), out.scale(0.3 + 0.3 * RANDOM.nextDouble()).add(dir.scale(0.12)), 0.045f, 7 + RANDOM.nextInt(4), 0.8f);
		}
		int w = Vfx.count(6);
		for (int k = 0; k < w; k++) {
			Vec3 out = perp(dir, RANDOM.nextDouble() * Math.PI * 2);
			wisp(c.add(out.scale(0.3 * s)), 0.25f * s, 14 + RANDOM.nextInt(6), 0.55f).vel(out.scale(0.08).add(dir.scale(0.05)));
		}
		BlockPos g = groundBelow(level, c, 1.8);
		if (g != null) kickDust(level, c, g, Vfx.count(6), 0.18, 0.35f * s);
	}

	/** Air running out of range: its last curls and streaks drifting on and fading. */
	private static void fade(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 drift = new Vec3(fx.dx(), fx.dy(), fx.dz()).scale(0.08);
		float s = Mth.clamp(fx.scale(), 0.5f, 4f);
		int n = Vfx.count(4 * s);
		for (int k = 0; k < n; k++) {
			Vec3 at = c.add(rnd(s * 0.5), rnd(s * 0.3), rnd(s * 0.5));
			if (k % 2 == 0) wisp(at, 0.25f * s, 14, 0.4f).vel(drift);
			else streak(at, drift.scale(3).add(rnd(0.05), 0, rnd(0.05)), 0.03f, 7, 0.5f);
		}
	}

	/** Something struck a Wind Sphere: its surface ripples (rings round it) and curls of wind skid off it. */
	private static void sphereHit(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = Math.max(0.5f, fx.scale());
		for (int k = 0; k < 2; k++) {
			Vec3 n = new Vec3(rnd(1), rnd(1), rnd(1));
			if (n.lengthSqr() < 1e-3) n = new Vec3(0, 1, 0);
			ring(c, n.normalize(), r * 0.95f, 1.12f, 7, 0.55f);
		}
		int w = Vfx.count(8);
		for (int k = 0; k < w; k++) {
			Vec3 n = new Vec3(rnd(1), rnd(1), rnd(1));
			if (n.lengthSqr() < 1e-3) continue;
			n = n.normalize();
			wisp(c.add(n.scale(r)), 0.3f, 12, 0.5f).vel(n.cross(new Vec3(0, 1, 0)).scale(0.12).add(n.scale(0.04)));
		}
	}

	/** A Wind Sphere bursting: rings racing out round it, its wind thrown outwards as streaks and curls. */
	private static void spherePop(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		float r = Math.max(0.5f, fx.scale());
		ring(c, new Vec3(0, 1, 0), r, 3.2f, 12, 0.85f);
		ring(c, new Vec3(1, 0, 0), r, 2.4f, 10, 0.5f);
		ring(c, new Vec3(0, 0, 1), r, 2.4f, 10, 0.5f);
		int n = Vfx.count(16);
		for (int k = 0; k < n; k++) {
			Vec3 out = new Vec3(rnd(1), rnd(0.6), rnd(1));
			if (out.lengthSqr() < 1e-3) continue;
			out = out.normalize();
			streak(c.add(out.scale(r)), out.scale(0.45 + 0.3 * RANDOM.nextDouble()), 0.05f, 8 + RANDOM.nextInt(4), 0.8f);
			if (k % 2 == 0) wisp(c.add(out.scale(r)), 0.35f, 14, 0.5f).vel(out.scale(0.15));
		}
		BlockPos g = groundBelow(level, c, r + 1.5);
		if (g != null) kickDust(level, c, g, Vfx.count(8), 0.3, 0.45f);
	}

	/**
	 * Sky Tempest's launch (decision 128; scale = how high it throws): the vortex rising under the bender
	 * (BenderVisualsRenderer), rings blasting out over the ground, a burst of dust and debris, streaks shooting up round
	 * the column, and a jolt for those near.
	 */
	private static void tempestLaunch(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 feet = new Vec3(fx.x(), fx.y(), fx.z());
		float height = Math.max(4f, fx.scale());
		BlockPos g = groundBelow(level, feet.add(0, 0.3, 0), 2);
		Vec3 ground = g != null ? new Vec3(feet.x, g.getY() + 1.0, feet.z) : feet;
		BenderVisualsRenderer.tempestLaunch(ground, height);
		ring(ground.add(0, 0.12, 0), new Vec3(0, 1, 0), 0.6f, 11f, 14, 0.85f);
		ring(ground.add(0, 0.2, 0), new Vec3(0, 1, 0), 0.4f, 8f, 18, 0.5f).fade(0.2f, 0.5f);
		if (g != null) kickDust(level, ground, g, Vfx.count(18), 0.45, 0.55f);
		int n = Vfx.count(18);
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			Vec3 at = ground.add(Math.cos(a) * 1.3, 0.3 + RANDOM.nextDouble(), Math.sin(a) * 1.3);
			streak(at, new Vec3(-Math.sin(a) * 0.25, 1.1 + 0.6 * RANDOM.nextDouble(), Math.cos(a) * 0.25), 0.06f, 10 + RANDOM.nextInt(5), 0.85f)
					.drag(0.9f, 0f);
		}
		int w = Vfx.count(8);
		for (int k = 0; k < w; k++) {
			wisp(ground.add(rnd(1.2), 0.5 + RANDOM.nextDouble() * 2, rnd(1.2)), 0.6f, 16, 0.5f).vel(rnd(0.05), 0.3, rnd(0.05));
		}
		Cinema.localShake(ground, 0.4f, 8);
	}

	private static void stomp(ClientLevel level, Payloads.Fx fx, float q) {
		double r = fx.scale();
		Vec3 c = new Vec3(fx.x(), fx.y() + 0.15, fx.z());
		spawn(level, ModParticles.AIR_RING, c.x, c.y, c.z, 0, 0, 0);
		BenderVisualsRenderer.shockwave(c, (float) r, 10f);
		// decision 121: the ground cracks open all round, for as long as the dust sprays out of it (dx: its ticks)
		com.avatarbending.client.render.GroundCracks.add(level, new Vec3(fx.x(), fx.y(), fx.z()), (float) r, fx.dx() + 25, fx.seed());
		int n = Math.max(6, (int) (24 * q));
		BlockState below = level.getBlockState(BlockPos.containing(c.x, c.y - 0.5, c.z));
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			double sp = 0.15 + r * 0.08;
			spawn(level, ModParticles.AIR_PUFF, c.x, c.y, c.z, Math.cos(a) * sp, 0.02, Math.sin(a) * sp);
			if (!below.isAir() && k % 3 == 0) {
				spawn(level, new BlockParticleOption(ParticleTypes.BLOCK, below), c.x + Math.cos(a) * 0.6, c.y, c.z + Math.sin(a) * 0.6,
						Math.cos(a) * sp, 0.2, Math.sin(a) * sp);
			}
		}
	}

	/** Spawns one particle if the per-tick budget (shared by all elements) allows it. */
	static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		if (budget <= 0) return;
		budget--;
		level.addParticle(type, x, y, z, vx, vy, vz);
	}
}
