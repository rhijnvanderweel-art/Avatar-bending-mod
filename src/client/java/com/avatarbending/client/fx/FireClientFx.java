package com.avatarbending.client.fx;

import java.util.HashSet;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.fire.FireBow;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.render.ClashRenderer;
import com.avatarbending.client.render.DaggerVisuals;
import com.avatarbending.client.render.FireBowVisuals;
import com.avatarbending.client.render.FireModels;
import com.avatarbending.client.render.FireVisualsRenderer;
import com.avatarbending.client.render.Vfx;
import com.avatarbending.client.sound.ClientSounds;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModParticles;

/**
 * Fire and lightning effects on the client. Like the air effects, everything comes from synced state that every
 * client sees: benders' public visual flags (Flame Stream, Inferno Blast, Flame Guard, Fire Daggers, the Fire Bow, the
 * Fire Slam fireball, a charging Lightning Strike, an open Redirect), fire projectiles, and server bursts.
 *
 * <p>Decision 128 rebuilt the fire out of soft sprites ({@link Vfx}): licking flames that play a flipbook, lean
 * against their flight, grow and cool from white-hot to red as they burn out; dark smoke rolling up after them; embers
 * that streak and fall; flashes, glows and scorch marks where fire lands. A stream is a torrent of flames leaving the
 * fists every tick (each one already on its way, so there are no gaps), an explosion a flash, a mushrooming fireball, a
 * ring of fire racing over the ground, rising smoke, a rain of embers and a shake. Blue-fire benders get the same in
 * blue. The Fire Bow, lightning and Crescent Kick keep their own effects.
 */
public final class FireClientFx {
	private static final RandomSource RANDOM = RandomSource.create();
	private static final Set<String> liveLoops = new HashSet<>();
	/** Fire's colours: the glow round it, its white-hot heart, what a flame cools to, embers new and old, its smoke. */
	public static final int GLOW = 0xFF7A1E, GLOW_BLUE = 0x3F7CFF;
	public static final int HOT = 0xFFF0C8, HOT_BLUE = 0xDCF2FF;
	private static final int COOL = 0xFF7448, COOL_BLUE = 0x6A82FF;
	private static final int EMBER_NEW = 0xFFE29A, EMBER_NEW_BLUE = 0xCDEBFF;
	private static final int EMBER_OLD = 0xFF4610, EMBER_OLD_BLUE = 0x3060FF;
	private static final int SMOKE_NEW = 0x2B2826, SMOKE_OLD = 0x5C5854;

	private FireClientFx() {
	}

	public static void register() {
		FxPlayer.register("fire.burst", FireClientFx::burst);
		// Fire Jet (decision 128): the take-off and the crash
		FxPlayer.register("fire.jet_start", FireClientFx::jetStart);
		FxPlayer.register("fire.jet_crash", (level, fx, q) -> {
			explosion(level, fx, q);
			com.avatarbending.client.render.GroundCracks.add(level, new Vec3(fx.x(), fx.y(), fx.z()), fx.scale() * 1.6f, 160, fx.seed());
		});
		FxPlayer.register("fire.fade", FireClientFx::fade);
		FxPlayer.register("fire.cut", FireClientFx::cut);
		FxPlayer.register("fire.explosion", FireClientFx::explosion);
		FxPlayer.register("fire.gather", FireClientFx::gather);
		FxPlayer.register("fire.guard_block", FireClientFx::guardBlock);
		FxPlayer.register("fire.dagger_swing", FireClientFx::daggerSwing);
		// Fire Bow (decision 121): the shot, where it stopped, the bow forming and being put away
		FxPlayer.register("fire.bow_beam", FireClientFx::bowBeam);
		FxPlayer.register("fire.bow_impact", FireClientFx::bowImpact);
		FxPlayer.register("fire.bow_form", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			Vec3 c = new Vec3(fx.x(), fx.y() + 1.2, fx.z());
			for (int k = 0; k < Math.max(6, (int) (16 * q)); k++) {
				double a = RANDOM.nextDouble() * Math.PI * 2;
				Vec3 p = c.add(Math.cos(a) * 0.7, rnd(0.6), Math.sin(a) * 0.7);
				spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), p.x, p.y, p.z, (c.x - p.x) * 0.12, 0.02, (c.z - p.z) * 0.12);
			}
		});
		FxPlayer.register("fire.bow_off", (level, fx, q) -> {
			boolean blue = FireModels.isBlue(fx.color());
			for (int k = 0; k < Math.max(5, (int) (14 * q)); k++) {
				spawn(level, k % 3 == 0 ? ModParticles.SMOKE : spark(blue), fx.x() + rnd(0.5), fx.y() + 1.0 + rnd(0.5), fx.z() + rnd(0.5),
						rnd(0.12), 0.05 + RANDOM.nextDouble() * 0.06, rnd(0.12));
			}
		});
		FxPlayer.register("lightning.bolt", FireClientFx::bolt);
		FxPlayer.register("lightning.redirect", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(6, (int) (24 * q)); k++) {
				double a = k * 0.5;
				spawn(level, spark(blue), fx.x() + Math.cos(a) * 0.7, fx.y() + (k % 8 - 4) * 0.15, fx.z() + Math.sin(a) * 0.7,
						-Math.sin(a) * 0.2, 0.02, Math.cos(a) * 0.2);
			}
		});
		FxPlayer.register("lightning.fizzle", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(3, (int) (8 * q)); k++) {
				spawn(level, spark(blue), fx.x(), fx.y(), fx.z(), rnd(0.15), rnd(0.15), rnd(0.15));
			}
			spawn(level, ModParticles.SMOKE, fx.x(), fx.y(), fx.z(), 0, 0.02, 0);
		});
		FxPlayer.register("lightning.stunned", (level, fx, q) -> {
			boolean blue = isBlueLightning(fx.color());
			for (int k = 0; k < Math.max(6, (int) (18 * q)); k++) {
				spawn(level, spark(blue), fx.x() + rnd(0.5), fx.y() + rnd(0.8), fx.z() + rnd(0.5), rnd(0.1), rnd(0.1), rnd(0.1));
			}
		});
	}

	// ================================================================== the sprites fire is made of (decision 128)

	/** A licking flame of half width {@code size}: it grows by {@code grow}, rises a little and cools from white-hot. */
	public static Vfx.Sprite fireSprite(boolean blue, Vec3 at, float size, float grow, int life) {
		return Vfx.spawn(Vfx.Kind.flame(blue), at, life).size(size, grow).aspect(1.3f).drag(0.9f, 0.01f).color(0xFFFFFF, blue ? COOL_BLUE : COOL)
				.fade(0.06f, 0.45f).spin(RANDOM.nextFloat() * 6.283f, 0.35f);
	}

	/** Dark smoke rolling up and spreading; {@code alpha} its thickness. */
	public static Vfx.Sprite smokeSprite(boolean blue, Vec3 at, float size, int life, float alpha) {
		return Vfx.spawn(Vfx.Kind.SMOKE, at, life).size(size, 2.8f).drag(0.92f, 0.005f).color(blue ? 0x282A30 : SMOKE_NEW, blue ? 0x585C66 : SMOKE_OLD)
				.alpha(alpha).fade(0.18f, 0.35f).spin(RANDOM.nextFloat() * 6.283f, (RANDOM.nextFloat() - 0.5f) * 0.08f);
	}

	/** An ember: a streak of light flying off and slowly falling, cooling to red. */
	public static Vfx.Sprite emberSprite(boolean blue, Vec3 at, Vec3 vel, int life) {
		return Vfx.spawn(Vfx.Kind.SPARK, at, life).vel(vel).size(0.028f + RANDOM.nextFloat() * 0.025f, 0.7f).stretch(1.6f).drag(0.93f, -0.006f)
				.color(blue ? EMBER_NEW_BLUE : EMBER_NEW, blue ? EMBER_OLD_BLUE : EMBER_OLD).fade(0f, 0.4f);
	}

	/** Soft light of fire's colour. */
	public static Vfx.Sprite glowSprite(int rgb, Vec3 at, float size, int life, float strength) {
		return Vfx.spawn(Vfx.Kind.GLOW, at, life).size(size, 1.25f).color(rgb, rgb).alpha(strength).fade(0.05f, 0.25f);
	}

	/** A dark scorch mark left on the face whose outward normal is {@code normal}. */
	public static Vfx.Sprite scorchSprite(Vec3 at, Vec3 normal, float size, int life) {
		return Vfx.spawn(Vfx.Kind.SCORCH, at.add(normal.normalize().scale(0.03)), life).normal(normal).size(size, 1.08f)
				.color(0xFFFFFF, 0xFFFFFF).alpha(0.82f).fade(0.04f, 0.6f).spin(RANDOM.nextFloat() * 6.283f, 0f);
	}

	private static int glow(boolean blue) {
		return blue ? GLOW_BLUE : GLOW;
	}

	private static int hot(boolean blue) {
		return blue ? HOT_BLUE : HOT;
	}

	/** A random unit vector. */
	private static Vec3 any() {
		double u = RANDOM.nextDouble() * 2 - 1, a = RANDOM.nextDouble() * Math.PI * 2, s = Math.sqrt(1 - u * u);
		return new Vec3(s * Math.cos(a), u, s * Math.sin(a));
	}

	/** The top of the ground under {@code at} (up to {@code depth} blocks down), or null if there is none. */
	static Vec3 ground(ClientLevel level, Vec3 at, int depth) {
		for (int d = 0; d <= depth; d++) {
			BlockPos p = BlockPos.containing(at.x, at.y - d, at.z);
			if (!level.getBlockState(p).isAir()) return new Vec3(at.x, p.getY() + 1.0, at.z);
		}
		return null;
	}

	// ================================================================== per tick (after AirClientFx reset the budget)

	public static void tick(Minecraft mc) {
		ClientLevel level = mc.level;
		Set<String> wanted = new HashSet<>();
		if (level != null) {
			Vec3 cam = mc.gameRenderer.mainCamera().position();
			double cull = BendingConfig.local().d("client.fxCullDistance");
			float q = FxPlayer.quality();
			boolean run = !mc.isPaused();
			for (Entity e : level.entitiesForRendering()) {
				if (!(e instanceof LivingEntity le) || e.distanceToSqr(cam) > cull * cull) continue;
				PublicBenderState pub = le.getAttached(ModAttachments.PUBLIC);
				if (pub != null) FireBowVisuals.track(le, pub);
				if (pub == null || pub.visuals().isEmpty()) continue;
				benderVisuals(level, le, pub, q, wanted, run);
			}
		}
		if (level != null && level.getGameTime() % 20 == 0) {
			FireBowVisuals.prune(level);
			DaggerVisuals.prune(level);
		}
		for (String key : liveLoops) {
			if (!wanted.contains(key)) ClientSounds.stopLoop(key);
		}
		liveLoops.clear();
		liveLoops.addAll(wanted);
	}

	/** True if {@code e} is the camera in first person (its own flames must not fill the view). */
	static boolean self(Entity e) {
		Minecraft mc = Minecraft.getInstance();
		return e == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
	}

	private static void benderVisuals(ClientLevel level, LivingEntity e, PublicBenderState pub, float q, Set<String> loops, boolean run) {
		boolean blue = pub.blueFire();
		boolean self = self(e);
		if (pub.visual("fire.flame_stream") != 0) {
			ConfigTree.Section c = BendingConfig.get().section("abilities.fire.flame_stream");
			if (run) torrent(e, blue, c.d("range"), c.d("coneRadius"), self, 1f);
			loop(loops, "stream:" + e.getId(), e, "fire.stream_loop", 1f, 1f);
		}
		int inferno = pub.visual("fire.inferno_blast");
		if (inferno != 0) {
			boolean huge = inferno == 2;
			// in a beam clash (decision 115) the clash draws the blast instead
			if (run && !ClashRenderer.inClash(e)) {
				ConfigTree.Section c = BendingConfig.get().section("abilities.fire.inferno_blast");
				if (huge) c = c.variant("noon");
				torrent(e, blue, c.d("range"), c.d("coneRadius"), self, huge ? 1.6f : 1.3f);
			}
			loop(loops, "inferno:" + e.getId(), e, "fire.inferno_loop", huge ? 1.4f : 1f, huge ? 0.75f : 1f);
		}
		if (run && pub.visual("fire.flame_guard") != 0) guardFlames(e, blue, self);
		int bow = pub.visual(FireBowVisuals.ID);
		if (bow != 0) {
			// embers drift off the bow; while a new arrow forms, flames spiral into the right palm
			if (RANDOM.nextFloat() < 0.6f * q) {
				Vec3 h = hand(e, -1);
				spawn(level, RANDOM.nextFloat() < 0.5f ? ember(blue) : flame(blue), h.x + rnd(0.1), h.y + rnd(0.6), h.z + rnd(0.1), 0, 0.02, 0);
			}
			if (bow == FireBow.RELOADING) {
				Vec3 palm = hand(e, 1).add(0, -0.3, 0);
				for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
					double a = RANDOM.nextDouble() * Math.PI * 2;
					Vec3 p = palm.add(Math.cos(a) * 0.45, rnd(0.25), Math.sin(a) * 0.45);
					Vec3 in = palm.subtract(p).scale(0.16);
					spawn(level, k % 2 == 0 ? flame(blue) : ember(blue), p.x, p.y, p.z, in.x - in.z * 0.6, in.y + 0.01, in.z + in.x * 0.6);
				}
			}
			if (bow == FireBow.DRAWING && RANDOM.nextFloat() < 0.5f * q) {
				Vec3 h = hand(e, 1);
				spawn(level, spark(blue), h.x + rnd(0.1), h.y + rnd(0.1), h.z + rnd(0.1), rnd(0.02), 0.03, rnd(0.02));
			}
		}
		if (pub.visual("fire.fire_daggers") != 0) {
			if (run && !self) daggerFlames(e, blue);
			loop(loops, "daggers:" + e.getId(), e, "fire.daggers_loop", 0.6f, 1f);
		}
		if (run && pub.visual("fire.fire_slam") != 0) gathering(e, blue);
		if (pub.visual("lightning.lightning_strike") != 0) {
			for (int side = -1; side <= 1; side += 2) {
				Vec3 h = hand(e, side);
				for (int k = 0; k < Math.max(1, (int) (3 * q)); k++) {
					spawn(level, spark(blue), h.x + rnd(0.25), h.y + rnd(0.25), h.z + rnd(0.25), rnd(0.05), rnd(0.05), rnd(0.05));
				}
			}
			loop(loops, "charge:" + e.getId(), e, "lightning.charge_loop", 0.8f, 1f);
		}
		if (pub.visual("lightning.redirect") != 0) {
			Vec3 c = e.position().add(0, e.getBbHeight() * 0.6, 0);
			double a = e.tickCount * 0.9;
			for (int k = 0; k < Math.max(1, (int) (4 * q)); k++) {
				double b = a + k * Math.PI / 2;
				spawn(level, spark(blue), c.x + Math.cos(b) * 0.6, c.y + Math.sin(a * 0.7 + k) * 0.5, c.z + Math.sin(b) * 0.6, 0, 0, 0);
			}
		}
	}

	/**
	 * A torrent of fire (Flame Stream, Inferno Blast): every tick flames leave both fists along the aim, spread into the
	 * cone, and reach its end ({@code range}) as they burn out, growing to fill it ({@code radius}); each starts somewhere
	 * along its first tick of flight, so the stream is unbroken. Embers fly with it and smoke rolls off its far half.
	 * {@code weight} makes the flames bigger and the smoke heavier.
	 */
	private static void torrent(LivingEntity e, boolean blue, double range, double radius, boolean self, float weight) {
		Vec3 dir = e.getLookAngle();
		int life = Mth.clamp((int) Math.round(6 + range * 0.3), 8, 26);
		double speed = range / life;
		float endSize = (float) Math.max(0.5, radius * 0.75);
		int n = Math.min(30, Vfx.count((float) (7 + radius * 1.2) * weight));
		for (int k = 0; k < n; k++) {
			Vec3 from = hand(e, k % 2 == 0 ? 1 : -1);
			double a = RANDOM.nextDouble() * Math.PI * 2;
			double spread = radius / range * Math.sqrt(RANDOM.nextDouble()) * 0.85;
			Vec3 d = dir.add(perp(dir, a).scale(spread)).normalize();
			Vec3 v = d.scale(speed * (0.75 + 0.45 * RANDOM.nextDouble()));
			Vec3 at = from.add(v.scale(RANDOM.nextDouble())).add(dir.scale(self ? 0.8 : 0.05));
			float s0 = 0.11f + 0.04f * weight;
			fireSprite(blue, at, s0, endSize / s0 * (0.7f + 0.5f * RANDOM.nextFloat()), life + RANDOM.nextInt(4)).vel(v).drag(0.97f, 0.008f)
					.alpha(0.95f);
		}
		int embers = Vfx.count((float) (2 + radius * 0.4));
		for (int k = 0; k < embers; k++) {
			Vec3 from = hand(e, k % 2 == 0 ? 1 : -1);
			Vec3 d = dir.add(perp(dir, RANDOM.nextDouble() * Math.PI * 2).scale(radius / range * RANDOM.nextDouble())).normalize();
			emberSprite(blue, from.add(dir.scale(0.4)), d.scale(speed * (0.6 + 0.6 * RANDOM.nextDouble())).add(0, 0.04, 0), 12 + RANDOM.nextInt(14));
		}
		// smoke rolls off the far half and the edges
		int smokes = Vfx.count((float) (0.6 + radius * 0.25) * weight);
		for (int k = 0; k < smokes; k++) {
			double f = 0.5 + 0.5 * RANDOM.nextDouble();
			Vec3 at = e.getEyePosition().add(dir.scale(range * f)).add(perp(dir, RANDOM.nextDouble() * Math.PI * 2).scale(radius * f * 0.8));
			smokeSprite(blue, at, (float) (0.25 + radius * 0.35), 26 + RANDOM.nextInt(18), 0.32f + 0.1f * weight).vel(dir.scale(speed * 0.15).add(0, 0.04, 0));
		}
	}

	/** Flame Guard: flames licking off the rim of the spinning shield, and embers flung off it. */
	private static void guardFlames(LivingEntity e, boolean blue, boolean self) {
		Vec3 look = e.getLookAngle();
		Vec3 c = e.getEyePosition().add(look.scale(self ? 1.0 : 0.8)).add(0, -0.35, 0);
		double spin = e.tickCount * 0.42;
		int n = Vfx.count(6);
		for (int k = 0; k < n; k++) {
			double a = spin + k * Math.PI * 2 / n + RANDOM.nextDouble() * 0.5;
			Vec3 out = perp(look, a);
			Vec3 tangent = perp(look, a + Math.PI / 2);
			Vec3 at = c.add(out.scale(0.85 + RANDOM.nextDouble() * 0.12));
			fireSprite(blue, at, 0.15f + RANDOM.nextFloat() * 0.06f, 1.4f, 6 + RANDOM.nextInt(4))
					.vel(tangent.scale(0.12).add(out.scale(0.05)).add(look.scale(0.04)).add(0, 0.03, 0));
		}
		if (RANDOM.nextFloat() < 0.7f) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			emberSprite(blue, c.add(perp(look, a).scale(0.9)), perp(look, a + Math.PI / 2).scale(0.25).add(perp(look, a).scale(0.12)), 10 + RANDOM.nextInt(8));
		}
	}

	/** Fire Daggers: small flames lick up off both blades (where the renderer last drew them) and embers drift off. */
	private static void daggerFlames(LivingEntity e, boolean blue) {
		for (int side = 0; side < 2; side++) {
			double[] blade = DaggerVisuals.points(e.getId(), side == 0);
			if (blade == null) continue;
			int n = Vfx.count(2);
			for (int k = 0; k < n; k++) {
				double t = RANDOM.nextDouble();
				Vec3 at = new Vec3(blade[0] + (blade[3] - blade[0]) * t, blade[1] + (blade[4] - blade[1]) * t, blade[2] + (blade[5] - blade[2]) * t);
				fireSprite(blue, at.add(rnd(0.03), rnd(0.03), rnd(0.03)), 0.06f + 0.05f * (float) (1 - t), 1.3f, 5 + RANDOM.nextInt(4)).vel(rnd(0.01), 0.035, rnd(0.01))
						.alpha(0.85f);
			}
			if (RANDOM.nextFloat() < 0.3f) {
				emberSprite(blue, new Vec3(blade[3], blade[4], blade[5]), new Vec3(rnd(0.03), 0.05, rnd(0.03)), 10 + RANDOM.nextInt(8));
			}
		}
	}

	/** Fire Slam, while the fireball is held overhead: flames spiral in from all round and lick up off its top. */
	private static void gathering(LivingEntity e, boolean blue) {
		Vec3 c = e.position().add(0, e.getBbHeight() + 0.7, 0);
		int n = Vfx.count(4);
		for (int k = 0; k < n; k++) {
			Vec3 out = any();
			Vec3 swirl = out.cross(new Vec3(0, 1, 0));
			Vec3 at = c.add(out.scale(1.5 + RANDOM.nextDouble() * 0.6));
			fireSprite(blue, at, 0.2f, 0.45f, 8).vel(out.scale(-0.17).add(swirl.scale(0.1))).drag(1f, 0f).fade(0.25f, 0.7f);
		}
		int licks = Vfx.count(3);
		for (int k = 0; k < licks; k++) {
			fireSprite(blue, c.add(rnd(0.35), 0.3 + rnd(0.15), rnd(0.35)), 0.26f, 0.5f, 7 + RANDOM.nextInt(4)).vel(rnd(0.02), 0.08, rnd(0.02));
		}
		if (RANDOM.nextFloat() < 0.6f) {
			Vec3 out = any();
			emberSprite(blue, c.add(out.scale(1.8)), out.scale(-0.22), 9);
		}
	}

	private static void loop(Set<String> loops, String key, Entity e, String sound, float volume, float pitch) {
		loops.add(key);
		ClientSounds.loop(key, e, sound, volume, pitch);
	}

	// ================================================================== fire projectiles

	public static void effectTick(FireProjectile p) {
		ClientLevel level = Minecraft.getInstance().level;
		if (level == null) return;
		Vec3 cam = Minecraft.getInstance().gameRenderer.mainCamera().position();
		double cull = BendingConfig.local().d("client.fxCullDistance");
		if (p.distanceToSqr(cam) > cull * cull) return;
		float q = FxPlayer.quality();
		boolean blue = FireModels.isBlue(p.color());
		Vec3 v = p.getDeltaMovement();
		Vec3 dir = v.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : v.normalize();
		Vec3 back = v.scale(-0.12);
		switch (p.kind()) {
			case FireProjectile.CRESCENT -> {
				Vec3 side = dir.cross(new Vec3(0, 1, 0));
				side = side.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : side.normalize();
				double half = p.size() * 0.5;
				for (int k = 0; k < Math.max(2, (int) (8 * q)); k++) {
					double t = RANDOM.nextDouble() * 2 - 1;
					Vec3 pos = p.position().add(side.scale(t * half)).add(dir.scale(-(1 - t * t) * 0.3));
					spawn(level, k % 4 == 0 ? ember(blue) : flame(blue), pos.x, pos.y, pos.z, back.x, back.y + 0.02, back.z);
				}
			}
			default -> cometTail(p, blue, v);
		}
		if (p.tickCount == 1) ClientSounds.loop("firep:" + p.getId(), p, "fire.projectile_loop", 0.7f, 1f);
	}

	/**
	 * Fireball and Fire Slam's ball in flight (decision 128): flames shed all along the path it flew this tick, so the
	 * tail is unbroken, hanging back and burning out; smoke curling off further back; a few embers.
	 */
	private static void cometTail(FireProjectile p, boolean blue, Vec3 v) {
		boolean slam = p.kind() == FireProjectile.SLAM;
		float r = Math.max(0.25f, p.size() * 0.5f) * (slam ? 1.3f : 1f);
		Vec3 pos = p.position();
		int n = Vfx.count(slam ? 8 : 6);
		for (int k = 0; k < n; k++) {
			double t = RANDOM.nextDouble();
			Vec3 at = pos.subtract(v.scale(t)).add(rnd(r * 0.3), rnd(r * 0.3), rnd(r * 0.3));
			fireSprite(blue, at, r * (0.75f - 0.25f * (float) t), 0.3f, 7 + RANDOM.nextInt(4)).vel(v.scale(0.18).add(rnd(0.02), 0.02, rnd(0.02)))
					.drag(0.85f, 0.01f);
		}
		if (RANDOM.nextFloat() < 0.7f) {
			smokeSprite(blue, pos.subtract(v.scale(1.2)), r * 0.8f, 24 + RANDOM.nextInt(12), 0.3f).vel(v.scale(0.05).add(0, 0.03, 0)).fade(0.3f, 0.4f);
		}
		if (RANDOM.nextFloat() < 0.6f) emberSprite(blue, pos, v.scale(0.2).add(rnd(0.08), 0.06, rnd(0.08)), 10 + RANDOM.nextInt(10));
	}

	// ================================================================== bursts from the server

	/**
	 * Fire landing (a fireball's hit, a dagger's hit; scale = size): a flash, a ball of flame thrown off the point,
	 * embers, smoke, and where it struck a block a scorch mark on that face.
	 */
	private static void burst(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : dir.normalize();
		float s = Mth.clamp(fx.scale(), 0.5f, 2.5f);
		Vfx.spawn(Vfx.Kind.FLARE, c, 5).size(0.7f * s, 1.6f).color(hot(blue), hot(blue)).alpha(0.9f).fade(0f, 0.2f).spin(RANDOM.nextFloat() * 6.283f, 0f);
		glowSprite(glow(blue), c, 1.3f * s, 9, 0.85f);
		int n = Vfx.count(9 * s);
		for (int k = 0; k < n; k++) {
			Vec3 v = any().scale(0.07 + 0.08 * RANDOM.nextDouble()).scale(s).add(dir.scale(0.06)).add(0, 0.03, 0);
			fireSprite(blue, c.add(v), 0.17f * s, 1.9f, 8 + RANDOM.nextInt(5)).vel(v).drag(0.84f, 0.012f);
		}
		int embers = Vfx.count(9 * s);
		for (int k = 0; k < embers; k++) {
			emberSprite(blue, c, any().scale(0.18 + 0.25 * RANDOM.nextDouble()).add(dir.scale(0.12)).add(0, 0.1, 0), 12 + RANDOM.nextInt(14))
					.drag(0.94f, -0.022f);
		}
		int smokes = Vfx.count(2.5f * s);
		for (int k = 0; k < smokes; k++) {
			smokeSprite(blue, c.add(rnd(0.2 * s), rnd(0.2 * s), rnd(0.2 * s)), 0.3f * s, 30 + RANDOM.nextInt(14), 0.4f).vel(rnd(0.02), 0.035, rnd(0.02));
		}
		// the dir points back the way it came: a solid block just beyond the point means it struck that face
		Vec3 beyond = c.subtract(dir.scale(0.4));
		if (!level.getBlockState(BlockPos.containing(beyond.x, beyond.y, beyond.z)).isAir()) scorchSprite(c, dir, 0.55f * s, 160);
	}

	/** Fire burning out at the end of its range (scale = size): its last flames, smoke drifting on, embers. */
	private static void fade(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 drift = new Vec3(fx.dx(), fx.dy(), fx.dz()).scale(0.06);
		float s = Mth.clamp(fx.scale(), 0.4f, 4f);
		int n = Vfx.count(4 * s);
		for (int k = 0; k < n; k++) {
			fireSprite(blue, c.add(rnd(0.3 * s), rnd(0.2 * s), rnd(0.3 * s)), 0.16f * s, 0.4f, 6 + RANDOM.nextInt(4)).vel(drift.add(0, 0.03, 0));
		}
		int smokes = Vfx.count(3 * s);
		for (int k = 0; k < smokes; k++) {
			smokeSprite(blue, c.add(rnd(0.4 * s), rnd(0.2 * s), rnd(0.4 * s)), 0.28f * s, 30 + RANDOM.nextInt(16), 0.38f).vel(drift.add(rnd(0.02), 0.035, rnd(0.02)));
		}
		int embers = Vfx.count(3 * s);
		for (int k = 0; k < embers; k++) emberSprite(blue, c, drift.add(rnd(0.08), 0.07, rnd(0.08)), 12 + RANDOM.nextInt(12));
	}

	private static void cut(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
			spawn(level, k % 2 == 0 ? ember(blue) : ModParticles.SMOKE, fx.x() + rnd(0.4), fx.y() + rnd(0.4), fx.z() + rnd(0.4),
					rnd(0.08), 0.06, rnd(0.08));
		}
	}

	/**
	 * Fire Slam's blast (scale = radius): a white flash, a fireball that bursts out and mushrooms up, a ring of fire
	 * racing over the ground, a scorch mark, smoke climbing after it, a rain of embers, and a shake for those near.
	 */
	/** Fire Jet's take-off: fire bursts down out of the feet and a ring of it runs over the ground. */
	private static void jetStart(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 c = new Vec3(fx.x(), fx.y() + 0.1, fx.z());
		Vfx.spawn(Vfx.Kind.FLARE, c, 5).size(1.4f, 1.6f).color(hot(blue), hot(blue)).alpha(0.9f).fade(0f, 0.2f);
		Vfx.spawn(Vfx.Kind.RING_LIGHT, c.add(0, 0.05, 0), 9).normal(0, 1, 0).size(0.6f, 6f).color(hot(blue), hot(blue)).alpha(0.8f);
		int n = Vfx.count(18);
		for (int k = 0; k < n; k++) {
			double a = RANDOM.nextDouble() * Math.PI * 2;
			Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
			fireSprite(blue, c.add(out.scale(0.2)), 0.18f, 2.2f, 8 + RANDOM.nextInt(5)).vel(out.scale(0.22 + 0.1 * RANDOM.nextDouble()).add(0, 0.02, 0))
					.drag(0.84f, 0.004f);
		}
		int smokes = Vfx.count(6);
		for (int k = 0; k < smokes; k++) {
			smokeSprite(blue, c.add(rnd(0.6), 0.2, rnd(0.6)), 0.4f, 30 + RANDOM.nextInt(15), 0.4f).vel(rnd(0.05), 0.04, rnd(0.05));
		}
	}

	private static void explosion(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		float r = Math.max(1f, fx.scale());
		Vec3 c = new Vec3(fx.x(), fx.y() + 0.2, fx.z());
		Vec3 floor = ground(level, c.add(0, 0.5, 0), 3);
		FireVisualsRenderer.fireball(c.add(0, r * 0.15, 0), r * 0.9f, 9f, blue);
		FireVisualsRenderer.fireShockwave(floor != null ? floor.add(0, 0.05, 0) : c, r * 1.5f, 11f, blue);
		Vfx.spawn(Vfx.Kind.FLARE, c.add(0, r * 0.3, 0), 6).size(r * 1.1f, 1.5f).color(hot(blue), hot(blue)).alpha(1f).fade(0f, 0.15f);
		glowSprite(glow(blue), c.add(0, r * 0.4, 0), r * 1.9f, 14, 0.9f);
		int n = Vfx.count(30);
		for (int k = 0; k < n; k++) {
			Vec3 out = any();
			if (out.y < -0.2) out = new Vec3(out.x, -out.y * 0.5, out.z);
			Vec3 v = out.scale(r * (0.1 + 0.08 * RANDOM.nextDouble()));
			fireSprite(blue, c.add(out.scale(r * 0.2)), r * 0.2f, 2.3f, 13 + RANDOM.nextInt(8)).vel(v).drag(0.8f, 0.018f);
		}
		// over the ground: flames race outwards with the ring
		if (floor != null) {
			int ring = Vfx.count(22);
			for (int k = 0; k < ring; k++) {
				double a = k * Math.PI * 2 / ring + RANDOM.nextDouble() * 0.2;
				Vec3 out = new Vec3(Math.cos(a), 0, Math.sin(a));
				fireSprite(blue, floor.add(out.scale(r * 0.3)).add(0, 0.3, 0), r * 0.13f, 2.2f, 9 + RANDOM.nextInt(4)).vel(out.scale(r * 0.16)).drag(0.82f, 0.004f);
			}
			scorchSprite(floor, new Vec3(0, 1, 0), r * 1.05f, 240);
		}
		int smokes = Vfx.count(12);
		for (int k = 0; k < smokes; k++) {
			Vec3 at = c.add(rnd(r * 0.6), r * (0.2 + 0.5 * RANDOM.nextDouble()), rnd(r * 0.6));
			smokeSprite(blue, at, r * 0.32f, 45 + RANDOM.nextInt(25), 0.5f).vel(rnd(0.03), 0.05 + RANDOM.nextDouble() * 0.04, rnd(0.03)).fade(0.3f, 0.45f);
		}
		int embers = Vfx.count(30);
		for (int k = 0; k < embers; k++) {
			Vec3 out = any();
			emberSprite(blue, c.add(0, r * 0.2, 0), new Vec3(out.x, Math.abs(out.y) + 0.4, out.z).scale(0.25 + 0.3 * RANDOM.nextDouble()), 18 + RANDOM.nextInt(18))
					.drag(0.95f, -0.03f);
		}
		Cinema.localShake(c, Math.min(1.2f, 0.25f + r * 0.08f), 10);
	}

	/** Fire Slam's gathering begins: a ring of flames rushes in towards the overhead ball. */
	private static void gather(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		int n = Vfx.count(16);
		for (int k = 0; k < n; k++) {
			double a = k * Math.PI * 2 / n;
			Vec3 out = new Vec3(Math.cos(a), (RANDOM.nextDouble() - 0.5) * 0.6, Math.sin(a));
			fireSprite(blue, c.add(out.scale(2.0)), 0.24f, 0.4f, 10).vel(out.scale(-0.19)).drag(1f, 0f).fade(0.15f, 0.7f);
		}
		glowSprite(glow(blue), c, 1.4f, 12, 0.6f).fade(0.5f, 0.6f);
	}

	/** Flame Guard turned something aside: a flash on the shield, flame and sparks splashing off it, a ring of heat. */
	private static void guardBlock(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 c = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
		Vfx.spawn(Vfx.Kind.FLARE, c, 5).size(0.8f, 1.5f).color(hot(blue), hot(blue)).alpha(0.95f).fade(0f, 0.2f);
		Vfx.spawn(Vfx.Kind.RING_LIGHT, c, 8).normal(dir).size(0.3f, 4.5f).color(glow(blue), glow(blue)).alpha(0.8f).fade(0f, 0.3f);
		int n = Vfx.count(8);
		for (int k = 0; k < n; k++) {
			Vec3 v = dir.scale(0.12).add(any().scale(0.12));
			fireSprite(blue, c, 0.16f, 1.6f, 7 + RANDOM.nextInt(4)).vel(v).drag(0.85f, 0.01f);
		}
		int sparks = Vfx.count(12);
		for (int k = 0; k < sparks; k++) {
			emberSprite(blue, c, dir.scale(0.2 + 0.2 * RANDOM.nextDouble()).add(any().scale(0.22)), 8 + RANDOM.nextInt(8)).drag(0.9f, -0.02f);
		}
	}

	/**
	 * A Fire Daggers strike (decision 125; the scale is the strike: 0 lead stab, 1 lunge, 2 plunge, 3 the finisher's
	 * double thrust, 4 its rip). Decision 128: fire is thrown along the blade's path as a slash of flame with a streak of
	 * light at its edge and sparks: stabs drive a spear of flame straight ahead, the plunge comes down from above into the
	 * target, the finisher drives two spears, the rip tears two fans of fire out to the sides.
	 */
	private static void daggerSwing(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 dir = new Vec3(fx.dx(), fx.dy(), fx.dz());
		dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 0, 1) : dir.normalize();
		Vec3 at = new Vec3(fx.x(), fx.y(), fx.z());
		int index = Math.round(fx.scale());
		if (index == 4) {
			for (int side = -1; side <= 1; side += 2) {
				int n = Vfx.count(9);
				for (int k = 0; k < n; k++) {
					double t = k / (double) Math.max(1, n - 1);
					Vec3 out = rotateY(dir, side * (0.25 + 1.15 * t));
					Vec3 p = at.add(out.scale(1.0 + 0.4 * t));
					fireSprite(blue, p, 0.16f, 1.6f, 7 + RANDOM.nextInt(4)).vel(out.scale(0.2).add(0, 0.02, 0)).drag(0.82f, 0.01f);
					emberSprite(blue, p, out.scale(0.35 + 0.2 * RANDOM.nextDouble()).add(0, 0.05, 0), 8 + RANDOM.nextInt(6));
				}
			}
			glowSprite(glow(blue), at.add(dir.scale(0.8)), 1.4f, 8, 0.7f);
			return;
		}
		double reach = index == 0 ? 1.7 : index == 2 ? 1.5 : 2.4;
		spear(blue, index == 2 ? at.add(0, 1.2, 0) : at, index == 2 ? at.add(dir.scale(reach)).subtract(at.add(0, 1.2, 0)).normalize() : dir, reach);
		if (index == 3) {
			// both blades: a second spear beside the first
			Vec3 side = rotateY(dir, Math.PI / 2).scale(0.35);
			spear(blue, at.add(side), dir, reach);
		}
	}

	/** One thrust of flame along {@code dir} for {@code reach} blocks: flames racing out, a streak of light, sparks. */
	private static void spear(boolean blue, Vec3 from, Vec3 dir, double reach) {
		int n = Vfx.count(8);
		for (int k = 0; k < n; k++) {
			double t = k / (double) Math.max(1, n - 1);
			Vec3 p = from.add(dir.scale(t * reach));
			fireSprite(blue, p, 0.1f + 0.08f * (float) t, 1.7f, 6 + RANDOM.nextInt(4)).vel(dir.scale(0.12 + 0.2 * t).add(0, 0.015, 0)).drag(0.8f, 0.01f);
		}
		Vfx.spawn(Vfx.Kind.SPARK, from.add(dir.scale(reach * 0.6)), 5).vel(dir.scale(0.6)).size(0.07f, 0.4f).stretch(reach > 2 ? 3.2f : 2.4f)
				.color(hot(blue), glow(blue)).alpha(1f).drag(0.6f, 0f).fade(0f, 0.2f);
		int sparks = Vfx.count(6);
		for (int k = 0; k < sparks; k++) {
			emberSprite(blue, from.add(dir.scale(reach * RANDOM.nextDouble())), dir.scale(0.3 + 0.25 * RANDOM.nextDouble()).add(any().scale(0.08)), 7 + RANDOM.nextInt(6));
		}
	}

	private static void bolt(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = isBlueLightning(fx.color());
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 delta = new Vec3(fx.dx(), fx.dy(), fx.dz());
		FireVisualsRenderer.bolt(from, from.add(delta), fx.seed(), fx.color(), 6f);
		Vec3 end = from.add(delta);
		for (int k = 0; k < Math.max(6, (int) (22 * q)); k++) {
			spawn(level, spark(blue), end.x, end.y, end.z, rnd(0.35), rnd(0.35) + 0.1, rnd(0.35));
		}
		for (int k = 0; k < Math.max(2, (int) (6 * q)); k++) {
			Vec3 p = from.add(delta.scale(RANDOM.nextDouble()));
			spawn(level, spark(blue), p.x, p.y, p.z, rnd(0.1), rnd(0.1), rnd(0.1));
		}
		spawn(level, ModParticles.SMOKE, end.x, end.y, end.z, 0, 0.03, 0);
	}

	/** The Fire Bow's shot: the beam (drawn by FireBowVisuals), flames and embers along it, sparks off the bow. */
	private static void bowBeam(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 from = new Vec3(fx.x(), fx.y(), fx.z());
		Vec3 span = new Vec3(fx.dx(), fx.dy(), fx.dz());
		FireBowVisuals.beam(from, span, fx.scale(), blue);
		double len = span.length();
		if (len < 1e-3) return;
		Vec3 dir = span.scale(1 / len);
		int n = (int) Math.max(4, len * 1.4 * q);
		for (int k = 0; k < n; k++) {
			Vec3 p = from.add(span.scale(RANDOM.nextDouble()));
			spawn(level, k % 3 == 0 ? ember(blue) : flame(blue), p.x + rnd(0.1), p.y + rnd(0.1), p.z + rnd(0.1), rnd(0.012),
					0.015 + RANDOM.nextDouble() * 0.03, rnd(0.012));
		}
		for (int k = 0; k < Math.max(4, (int) (10 * q)); k++) {
			spawn(level, spark(blue), from.x, from.y, from.z, dir.x * 0.35 + rnd(0.12), dir.y * 0.35 + rnd(0.12), dir.z * 0.35 + rnd(0.12));
		}
	}

	/** Where the beam met a block: a splash of sparks and flame thrown back off the surface, and smoke. */
	private static void bowImpact(ClientLevel level, Payloads.Fx fx, float q) {
		boolean blue = FireModels.isBlue(fx.color());
		Vec3 back = new Vec3(fx.dx(), fx.dy(), fx.dz());
		int n = Math.max(6, (int) (20 * q * fx.scale()));
		for (int k = 0; k < n; k++) {
			Vec3 v = back.scale(0.12 + RANDOM.nextDouble() * 0.2).add(rnd(0.18), rnd(0.18) + 0.05, rnd(0.18));
			spawn(level, k % 3 == 0 ? spark(blue) : k % 3 == 1 ? flame(blue) : ember(blue), fx.x(), fx.y(), fx.z(), v.x, v.y, v.z);
		}
		for (int k = 0; k < Math.max(2, (int) (5 * q)); k++) {
			spawn(level, ModParticles.SMOKE, fx.x() + rnd(0.3), fx.y() + rnd(0.3), fx.z() + rnd(0.3), back.x * 0.03, 0.05, back.z * 0.03);
		}
	}

	// ================================================================== helpers

	private static ParticleOptions flame(boolean blue) {
		return blue ? ModParticles.FLAME_BLUE : ModParticles.FLAME;
	}

	private static ParticleOptions ember(boolean blue) {
		return blue ? ModParticles.EMBER_BLUE : ModParticles.EMBER;
	}

	private static ParticleOptions spark(boolean blue) {
		return blue ? ModParticles.SPARK_BLUE : ModParticles.SPARK;
	}

	/** Blue-fire benders' lightning is blue-violet ({@code FireCombat.LIGHTNING_BLUE}). */
	public static boolean isBlueLightning(int rgb) {
		return (rgb & 0xFFFFFF) == 0x7A6CFF;
	}

	/** Approximate fist position of an entity (side 1 = right, -1 = left), in front of the chest. */
	static Vec3 hand(LivingEntity e, int side) {
		double yaw = Math.toRadians(e.yBodyRot);
		Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
		return e.getEyePosition().add(e.getLookAngle().scale(0.55)).add(right.scale(0.32 * side)).add(0, -0.35, 0);
	}

	/** A unit vector perpendicular to {@code dir}, at angle {@code a} around it. */
	static Vec3 perp(Vec3 dir, double a) {
		Vec3 side = dir.cross(new Vec3(0, 1, 0));
		if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
		side = side.normalize();
		Vec3 up = side.cross(dir).normalize();
		return side.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
	}

	private static Vec3 rotateY(Vec3 v, double a) {
		double c = Math.cos(a), s = Math.sin(a);
		return new Vec3(v.x * c - v.z * s, v.y, v.x * s + v.z * c);
	}

	private static double rnd(double r) {
		return (RANDOM.nextDouble() * 2 - 1) * r;
	}

	private static void spawn(ClientLevel level, ParticleOptions type, double x, double y, double z, double vx, double vy, double vz) {
		AirClientFx.spawn(level, type, x, y, z, vx, vy, vz);
	}
}
