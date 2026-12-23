package com.avatarbending.client.look.game;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.water.FrostBarrage;
import com.avatarbending.anim.AnimationDef.Channel;
import com.avatarbending.bender.Passives;
import com.avatarbending.bender.PublicBenderState;
import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.water.Barrage;
import com.avatarbending.client.look.water.Cannon;
import com.avatarbending.client.look.water.Drops;
import com.avatarbending.client.look.water.Flow;
import com.avatarbending.client.look.water.Freeze;
import com.avatarbending.client.look.water.Ice;
import com.avatarbending.client.look.water.Icefall;
import com.avatarbending.client.look.water.Shield;
import com.avatarbending.client.look.water.Splash;
import com.avatarbending.client.look.water.Spout;
import com.avatarbending.client.look.water.Tentacle;
import com.avatarbending.client.look.water.Wave;
import com.avatarbending.client.look.water.Whip;
import com.avatarbending.client.render.ClashRenderer;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.IceSpike;
import com.avatarbending.entity.WaterBlob;
import com.avatarbending.entity.WaterSpout;
import com.avatarbending.entity.WaterWave;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModEntities;

/**
 * Water's basic moves in the game (decision 139): which look belongs to which flag, entity and server burst, and the
 * numbers it takes from the config. Under the full moon everything is drawn in the moon's violet with gold stars, and the
 * moves that change get their own shapes. The loop sounds and bloodbending stay in {@code WaterClientFx}.
 */
final class WaterLooks {
	private static final Vector3f A = new Vector3f(), B = new Vector3f(), C = new Vector3f(), AHEAD = new Vector3f(), OUT = new Vector3f();
	private static final Path LINE = new Path();

	private WaterLooks() {
	}

	static void register() {
		Looks.worn("water.water_whip", 10, 6, new Arms());
		Looks.worn("water.tide_shield", 5, 1, WaterLooks::shield);
		Looks.worn("water.frozen", 1, 1, new Frozen());
		Looks.worn("water.crashing_wave", 6, 5, new Swell());
		Looks.worn("water.frost_barrage", 12, 4, new Spikes());
		Looks.worn("water.water_cannon", 4, 4, 96, new Jet());
		Looks.entity(ModEntities.WATER_WAVE, new Breaker());
		Looks.entity(ModEntities.WATER_BLOB, new Whirl());
		Looks.entity(ModEntities.ICE_SPIKE, new Lance());
		Looks.entity(ModEntities.WATER_SPOUT, new Column());

		FxPlayer.register("water.draw", (level, fx, q) -> Looks.play(new Drops.Draw(water(level, fx), fx.dx(), fx.dy(), fx.dz()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.gather", (level, fx, q) -> Drops.gather(Looks.stage(), fx.x(), fx.y(), fx.z(), 0.9f + 0.5f * fx.scale(), Math.max(1, Math.round((2 + 3 * fx.scale()) * q)), ink(fx.color() == 1)));
		FxPlayer.register("water.splash", (level, fx, q) -> splash(level, at(fx), dir(fx), 0.85f * fx.scale(), water(level, fx), true));
		// Icefall's water drips by itself (Whirl)
		FxPlayer.register("water.drip", (level, fx, q) -> {
		});
		FxPlayer.register("water.steam", (level, fx, q) -> Drops.steam(Looks.stage(), fx.x(), fx.y(), fx.z(), 0.45f * fx.scale(), Math.max(2, Math.round(7 * q * fx.scale())), fx.seed() & 0xFFFF));
		FxPlayer.register("water.whip_lash", WaterLooks::lash);
		FxPlayer.register("water.tentacle_slap", WaterLooks::slap);
		FxPlayer.register("water.shield_hit", (level, fx, q) -> Looks.play(new Shield.Hit(ink(moonShield(fx)), fx.dx(), fx.dy(), fx.dz(), fx.scale(), fx.color() == 1), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.shield_burst", (level, fx, q) -> Looks.play(new Shield.Gone(moonShield(fx), fx.dx(), fx.dy(), fx.dz(), fx.scale(), true), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.shield_fall", (level, fx, q) -> Looks.play(new Shield.Gone(moonShield(fx), fx.dx(), fx.dy(), fx.dz(), fx.scale(), false), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.freeze_beam", (level, fx, q) -> Looks.play(new Freeze.Ray(moon(level, fx), fx.dx(), fx.dy(), fx.dz(), 8f), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.freeze", (level, fx, q) -> Looks.play(new Freeze.Bloom(moon(level, fx), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.freeze_water", (level, fx, q) -> Looks.play(new Freeze.Over(moon(level, fx), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.ice_shatter", (level, fx, q) -> Looks.play(new Freeze.Shatter(moon(level, fx), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.ice_melt", (level, fx, q) -> Looks.play(new Freeze.Melt(moon(level, fx), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.freeze_burst", (level, fx, q) -> Looks.play(new Icefall.Burst(moon(level, fx), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.icefall_target", (level, fx, q) -> Looks.play(new Icefall.Mark(moon(level, fx), fx.scale(), Math.max(10, fx.color())), fx.x(), fx.y() + 0.01, fx.z()));
		FxPlayer.register("water.spike_launch", (level, fx, q) -> Looks.play(new Ice.Loose(fx.scale() >= 1.5f, fx.dx(), fx.dy(), fx.dz(), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.spike_shatter", WaterLooks::shatter);
		FxPlayer.register("water.wave_full", (level, fx, q) -> splash(level, at(fx).add(0, -0.95, 0), new Vec3(0, 1, 0), fx.scale(), Ink.MOON_WATER, true));
		FxPlayer.register("water.wave_trail", (level, fx, q) -> Looks.play(new Wave.Wet(ink(fx.color() == 1 || moon(level, fx)), fx.dx(), fx.dz(), fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("water.wave_crash", WaterLooks::crash);
		FxPlayer.register("water.cannon_charge", (level, fx, q) -> Drops.gather(Looks.stage(), fx.x(), fx.y() - 0.6, fx.z(), 0.7f + 0.3f * fx.scale(), Math.max(1, Math.round(3 * q)), ink(fx.color() == 1)));
		FxPlayer.register("water.cannon_burst", (level, fx, q) -> {
			Looks.play(new Cannon.Fire(ink(fx.color() == 1), fx.dx(), fx.dy(), fx.dz(), 0.8f * fx.scale()), fx.x(), fx.y(), fx.z());
			Cinema.localShake(at(fx), 0.12f + 0.08f * fx.scale(), 6);
		});
		FxPlayer.register("water.cannon_splash", (level, fx, q) -> splash(level, at(fx), dir(fx).scale(-1), 0.5f + 0.6f * fx.scale(), ink(fx.color() == 1), false));
		FxPlayer.register("water.cannon_end", (level, fx, q) -> Looks.play(new Splash(ink(fx.color() == 1), 0.5f, fx.dx(), fx.dy(), fx.dz(), false, false), fx.x(), fx.y(), fx.z()));
	}

	// ------------------------------------------------------------------ whose water it is

	static Ink ink(boolean moon) {
		return moon ? Ink.MOON_WATER : Ink.WATER;
	}

	/** True while whoever it belongs to bends under the full moon. */
	private static boolean moon(Entity owner) {
		return owner instanceof LivingEntity bender && Passives.moonlit(bender);
	}

	/** A burst names nobody, but the full moon stands over every waterbender alike: is one near who bends under it? */
	private static boolean moon(ClientLevel level, Payloads.Fx fx) {
		for (Entity e : level.entitiesForRendering()) {
			if (!(e instanceof LivingEntity bender) || e.distanceToSqr(fx.x(), fx.y(), fx.z()) > 48 * 48) continue;
			PublicBenderState pub = bender.getAttached(ModAttachments.PUBLIC);
			if (pub != null && pub.visual(Passives.MOONLIT) != 0) return true;
		}
		return false;
	}

	private static Ink water(ClientLevel level, Payloads.Fx fx) {
		return ink(moon(level, fx));
	}

	/** The full moon's shield is the bigger one; a shield that just broke is known by its size alone. */
	private static boolean moonShield(Payloads.Fx fx) {
		ConfigTree.Section c = BendingConfig.get().section("abilities.water.tide_shield");
		return fx.scale() > (c.f("radius") + c.variant("fullMoon").f("radius")) * 0.5f;
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static Vec3 dir(Payloads.Fx fx) {
		return new Vec3(fx.dx(), fx.dy(), fx.dz());
	}

	private static ConfigTree.Section numbers(String ability, boolean moon) {
		ConfigTree.Section c = BendingConfig.get().section("abilities.water." + ability);
		return moon ? c.variant("fullMoon") : c;
	}

	// ------------------------------------------------------------------ bursts

	/** Water landing: a crown standing off what it struck, or thrown back the way it came when that was no block. */
	private static void splash(ClientLevel level, Vec3 at, Vec3 back, float size, Ink ink, boolean glint) {
		Vec3 out = back.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : back, face = Struck.face(at, out);
		double y = at.y;
		if (face != null && face.y > 0) {
			double floor = Looks.ground().floor(at.x, at.y + 0.3, at.z);
			if (Math.abs(floor - y) < 0.7) y = floor + 0.02;
		}
		Vec3 n = face != null ? face : out;
		Looks.play(new Splash(ink, size, (float) n.x, (float) n.y, (float) n.z, face != null, glint), at.x, y, at.z);
	}

	/** The whip strikes: whoever wears it there lashes out at what the server aimed for, or at the wall before it. */
	private static void lash(ClientLevel level, Payloads.Fx fx, float q) {
		Worn w = Looks.near("water.water_whip", fx.x(), fx.y() - 1, fx.z(), 3);
		if (w == null) return;
		Strike s = Strike.of(w);
		Vec3 from = at(fx), to = from.add(dir(fx).scale(fx.scale()));
		BlockHitResult wall = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, w.entity));
		s.target = wall.getType() == HitResult.Type.MISS ? to : wall.getLocation();
		s.start = level.getGameTime();
		s.hit = Math.max(2, fx.color() >> 4);
		s.cracked = false;
	}

	/** An arm of water has come down on a spot (see {@code WaterWhip.slap}): 1 right, 2 left, 3 both, 8 the sweep. */
	private static void slap(ClientLevel level, Payloads.Fx fx, float q) {
		Vec3 at = at(fx), feet = at.subtract(dir(fx));
		Worn w = Looks.near("water.water_whip", feet.x, feet.y, feet.z, 3);
		if (w != null) {
			Strike s = Strike.of(w);
			s.target = at;
			s.landed = true;
		}
		if (fx.color() == 8) {
			// where the two tips tear over the ground
			for (int i = 0; i < 8; i++) {
				double a = i * Math.PI / 4 + Rand.f(fx.seed(), i) * 0.5, x = feet.x + Math.cos(a) * fx.scale() * 0.8, z = feet.z + Math.sin(a) * fx.scale() * 0.8, floor = Looks.ground().floor(x, feet.y + 1.2, z);
				if (Double.isNaN(floor)) continue;
				Looks.play(new Splash(Ink.MOON_WATER, 1.0f, (float) Math.cos(a) * 0.7f, 1f, (float) Math.sin(a) * 0.7f, true, false), x, floor + 0.02, z);
			}
			Cinema.localShake(feet, 0.25f, 7);
			return;
		}
		boolean slam = fx.color() == 3;
		Vec3 eye = w == null ? feet.add(0, 1.6, 0) : w.entity.getEyePosition();
		splash(level, at, down(at, eye), fx.scale() * (slam ? 0.95f : 0.85f), Ink.MOON_WATER, true);
		Cinema.localShake(at, slam ? 0.45f : 0.2f, slam ? 9 : 6);
	}

	/** Which way a slap comes back off a place: up from the ground right below it, else back to the bender. */
	private static Vec3 down(Vec3 at, Vec3 eye) {
		double floor = Looks.ground().floor(at.x, at.y + 0.3, at.z);
		return !Double.isNaN(floor) && at.y - floor < 0.6 ? new Vec3(0, 1, 0) : eye.subtract(at);
	}

	private static void shatter(ClientLevel level, Payloads.Fx fx, float q) {
		boolean fell = fx.color() == IceSpike.FALL, big = fx.scale() >= 1.5f;
		Vec3 at = at(fx), back = fell ? new Vec3(0, 1, 0) : dir(fx).scale(-1), face = Struck.face(at, back), n = face != null ? face : back;
		double y = at.y;
		if (fell) {
			double floor = Looks.ground().floor(at.x, at.y + 0.5, at.z);
			if (Math.abs(floor - y) < 1.2) {
				y = floor;
				n = back;
				face = back;
			}
		}
		Looks.play(new Ice.Break(big, fx.scale(), (float) n.x, (float) n.y, (float) n.z, face != null && face.y > 0), at.x, y, at.z);
		if (fell && big) Cinema.localShake(at, 0.5f, 10);
	}

	/** The wave breaks on a wall: it throws itself down before it, and spray climbs the wall. */
	private static void crash(ClientLevel level, Payloads.Fx fx, float q) {
		Ink ink = ink(fx.color() == 1 || moon(level, fx));
		double floor = Looks.ground().floor(fx.x() - fx.dx(), fx.y(), fx.z() - fx.dz()), y = Double.isNaN(floor) ? fx.y() - 1 : floor;
		Looks.play(new Wave.Crash(ink, fx.dx(), fx.dz(), fx.scale()), fx.x(), y, fx.z());
		int n = Math.max(1, Math.round(fx.scale() / 2.6f));
		for (int i = 0; i < n; i++) {
			double u = n == 1 ? 0 : (i / (n - 1.0) - 0.5) * fx.scale() * 0.7;
			Looks.play(new Splash(ink, 1.1f + 0.14f * fx.scale(), -fx.dx() * 0.45f, 1f, -fx.dz() * 0.45f, false, i == n / 2), fx.x() - fx.dz() * u + fx.dx() * 0.3, fx.y(), fx.z() + fx.dx() * u + fx.dz() * 0.3);
		}
		Cinema.localShake(at(fx), Math.min(0.9f, 0.15f + 0.06f * fx.scale()), 9);
	}

	// ------------------------------------------------------------------ the whip, and the arms of the full moon

	/** Where a strike goes and when it lands; kept with the whip its bender wears. */
	private static final class Strike {
		Vec3 target = Vec3.ZERO;
		long start = Long.MIN_VALUE / 2;
		float hit = 5f;
		boolean cracked, landed;
		int step = Tentacle.IDLE;

		static Strike of(Worn w) {
			if (w.memory instanceof Strike s) return s;
			Strike s = new Strike();
			w.memory = s;
			return s;
		}
	}

	/** The Water Whip: wound round the right arm, or under the full moon an arm of water out of either hand. */
	private static final class Arms implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			boolean moon = w.value >= 2;
			Ink ink = ink(moon);
			Strike s = Strike.of(w);
			double yaw = Math.toRadians(w.yaw);
			AHEAD.set((float) -Math.sin(yaw), 0f, (float) Math.cos(yaw));
			OUT.set((float) -Math.cos(yaw), 0f, (float) -Math.sin(yaw));
			float round = w.self ? 0.10f : 0.17f;
			Whip.sleeve(p, w.rightShoulder, w.right, round, 2.5f, w.grow, ink, w.seed);
			if (!moon) {
				float t = w.since(s.start), away = 0f;
				if (t >= 0f && t < s.hit + Whip.BACK) away = Whip.lash(p, w.right, w.at(s.target, A), t, s.hit, 1f, w.self ? 0.8f : 1f, ink, w.seed);
				// home again it uncoils from the hand once more
				if (away <= 0f) Whip.rest(p, w.right, OUT, AHEAD, w.self ? 0.38f : 1f, w.grow * Rand.smooth(-1.5f, 4f, t - s.hit - Whip.BACK), ink, w.seed);
				return;
			}
			Whip.sleeve(p, w.leftShoulder, w.left, round, 2.5f, w.grow, ink, w.seed + 1);
			PoseLayer.Playing play = strike(w.entity, w.partial);
			int step = step(play);
			float t = play == null ? 0f : play.time(), hit = play == null ? 5f : Math.max(3f, play.def().event("hit"));
			if (s.target == Vec3.ZERO) s.target = aim(w.entity);
			w.at(s.target, A);
			B.set(w.feet).add(0f, w.height * 0.56f, 0f);
			float reach = numbers("water_whip", true).f("spinRadius"), size = w.self ? 0.45f : 1f;
			Tentacle.draw(p, w.right, AHEAD, 1f, size, w.grow, step, t, hit, A, B, reach, ink, w.seed);
			Tentacle.draw(p, w.left, AHEAD, -1f, size, w.grow, step, t, hit, A, B, reach, ink, w.seed + 5);
		}

		@Override
		public void tick(Stage s, Worn w) {
			Strike strike = Strike.of(w);
			boolean moon = w.value >= 2;
			if (moon) {
				PoseLayer.Playing play = strike(w.entity, 1f);
				int step = step(play);
				if (step != strike.step) {
					strike.step = step;
					strike.landed = false;
				}
				// until it lands it follows the look, as the server will
				if (step >= 0 && !strike.landed && play.time() < play.def().event("hit") + 1f) strike.target = aim(w.entity);
			} else if (!strike.cracked && w.since(strike.start) >= strike.hit) {
				strike.cracked = true;
				if (w.since(strike.start) < strike.hit + 4) {
					Vec3 back = w.entity.getEyePosition().subtract(strike.target).normalize();
					Looks.play(new Splash(ink(false), 0.35f, (float) back.x, (float) back.y, (float) back.z, false, true), strike.target.x, strike.target.y, strike.target.z);
				}
			}
			int q = s.seed();
			if (w.on && Rand.f(q, 0) < 0.35f) {
				s.motes.add(Motes.Kind.DROP, ink(moon), w.cam.x + w.right.x + Rand.s(q, 1) * 0.2, w.cam.y + w.right.y, w.cam.z + w.right.z + Rand.s(q, 2) * 0.2, 0, -0.02, 0, 0.035f, 16);
			}
		}

		private static PoseLayer.Playing strike(LivingEntity e, float partial) {
			PoseLayer.Playing upper = PoseLayer.playing(e, Channel.UPPER, partial);
			return step(upper) >= 0 ? upper : PoseLayer.playing(e, Channel.FULL, partial);
		}

		/** Which strike of the combo an animation is: 0 to 3, or -1. */
		private static int step(PoseLayer.Playing play) {
			if (play == null) return Tentacle.IDLE;
			String id = play.def().id;
			int at = id.indexOf("tentacle_combo_");
			return at < 0 ? Tentacle.IDLE : id.charAt(id.length() - 1) - '1';
		}

		/** Where a strike would land now, found the way {@code WaterWhip.slap} finds it. */
		private static Vec3 aim(LivingEntity user) {
			Vec3 eye = user.getEyePosition(), dir = user.getLookAngle(), to = eye.add(dir.scale(numbers("water_whip", true).d("reach")));
			BlockHitResult wall = user.level().clip(new ClipContext(eye, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, user));
			Vec3 at = wall.getType() == HitResult.Type.MISS ? to : wall.getLocation();
			double best = at.distanceTo(eye);
			for (LivingEntity e : user.level().getEntitiesOfClass(LivingEntity.class, new AABB(eye, at).inflate(1.5), e -> e != user && e.isAlive() && !e.isSpectator())) {
				Vec3 center = e.position().add(0, e.getBbHeight() * 0.5, 0);
				double along = center.subtract(eye).dot(dir);
				if (along <= 0 || along >= best || center.distanceTo(eye.add(dir.scale(along))) > 1.2 + e.getBbWidth() * 0.5) continue;
				best = along;
				at = center;
			}
			return at;
		}
	}

	// ------------------------------------------------------------------ the shield

	/** Tide Shield; its flag is 1, or 2 under the full moon, + 10 for every step it is worn. */
	private static void shield(Paint p, Worn w) {
		// it does not shrink away: the server says whether it bursts or falls
		if (!w.on) return;
		boolean moon = w.value % 10 == 2;
		ConfigTree.Section c = numbers("tide_shield", moon);
		float ahead = c.f("distance");
		A.set(w.eye).add(w.dir.x * ahead, w.dir.y * ahead - 0.3f, w.dir.z * ahead);
		Shield.draw(p, A, w.dir, c.f("radius"), w.grow, Math.min(3, w.value / 10), moon, w.self, ink(moon), w.seed);
	}

	// ------------------------------------------------------------------ what is frozen

	/** A creature held in ice; its flag is 1 in ice of its own, else the number of the full-moon block it shares. */
	private static final class Frozen implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			if (!w.on) return;
			boolean moon = w.value >= 2;
			float wide = w.entity.getBbWidth();
			Freeze.cocoon(p, w.feet.x, w.feet.y, w.feet.z, wide, w.height, w.t, w.self, moon, w.seed);
			if (!moon) return;
			// the crystals round them all belong to one of them
			AABB all = w.entity.getBoundingBox();
			for (Worn o : Looks.all()) {
				if (o == w || !o.on || o.kind != w.kind || o.value != w.value) continue;
				if (o.entity.getId() < w.entity.getId()) return;
				all = all.minmax(o.entity.getBoundingBox());
			}
			Vec3 middle = all.getCenter();
			w.at(new Vec3(middle.x, all.minY, middle.z), A);
			float radius = Math.max(wide * 1.5f, (float) Math.hypot(all.getXsize(), all.getZsize()) * 0.62f);
			Freeze.cluster(p, A.x, A.y, A.z, radius, Math.max(1.1f, (float) all.getYsize()), w.t, w.value & 0x7FFF);
		}

		@Override
		public void tick(Stage s, Worn w) {
			int q = s.seed();
			if (w.on && Rand.f(q, 0) < 0.3f) Ice.breath(s, w.entity.getX(), w.entity.getY() + w.height * Rand.f(q, 1), w.entity.getZ(), Math.max(0.5f, w.entity.getBbWidth()), Ice.ink(w.value >= 2));
		}
	}

	// ------------------------------------------------------------------ the wave

	/** Crashing Wave while it is charged: the sea rising behind the bender. Let go, it sinks away under the wave that rolls. */
	private static final class Swell implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			boolean moon = Passives.moonlit(w.entity);
			float power = w.memory instanceof Float f ? f : 0f;
			if (w.on) w.memory = power = Rand.clamp01(w.t / Math.max(1f, numbers("crashing_wave", moon).f("maxChargeTicks")));
			double yaw = Math.toRadians(w.yaw);
			float ax = (float) -Math.sin(yaw), az = (float) Math.cos(yaw), on = w.on ? 0f : 1f - w.grow;
			A.set(w.feet).add(ax * on * 2.4f, 0f, az * on * 2.4f);
			Wave.charge(p, A, ax, az, w.right, w.left, power, w.grow, w.value == 2, moon, w.self, ink(moon), w.seed);
		}
	}

	/** The wave rolling, breaking on a wall, or running out. */
	private static final class Breaker implements Looks.EntityLook<WaterWave> {
		/** Ridden by the player who looks at it through their own eyes. */
		private static boolean ownRide(WaterWave e) {
			return e.getFirstPassenger() instanceof LivingEntity r && OwnArms.self(r) != null && !Minecraft.getInstance().gameRenderer.mainCamera().isDetached();
		}

		@Override
		public void draw(Paint p, WaterWave e, float x, float y, float z, float t, float partial) {
			double yaw = Math.toRadians(Mth.rotLerp(partial, e.yRotO, e.getYRot()));
			float dx = (float) -Math.sin(yaw), dz = (float) Math.cos(yaw), width = e.size(), height = e.height(), grow = Rand.smooth(0f, 5f, t), age = e.stateAge() + partial;
			float fall = e.state() == WaterWave.ROLLING ? 0f : Rand.smooth(0f, e.state() == WaterWave.CRASHING ? WaterWave.CRASH_TICKS * 0.8f : WaterWave.FADE_TICKS * 0.9f, age);
			Ink ink = ink(e.big() || moon(e.ownerEntity()));
			int seed = e.getId() & 0x7FFF;
			if (e.big()) Wave.draw(p, x - dx * height * 0.95f, y, z - dz * height * 0.95f, dx, dz, width * 0.86f, height * 0.72f * (1f - fall) * grow, 1f, 1f - fall, ink, seed + 4);
			// it breathes as it rolls: the lip hangs a little lower, then gathers itself again
			float curl = grow * (0.95f + 0.08f * (float) Math.sin(t * 0.32f));
			if (ownRide(e)) {
				Wave.ride(p, x + dx * fall * height * 0.8f, y, z + dz * fall * height * 0.8f, dx, dz, width, height, Math.min(1.25f, curl + fall * 0.5f), grow * (1f - 0.92f * fall), 1f - fall * 0.9f, ink, seed);
				return;
			}
			Wave.draw(p, x + dx * fall * height * 0.8f, y, z + dz * fall * height * 0.8f, dx, dz, width, height * (1f - 0.92f * fall) * grow, Math.min(1.25f, curl + fall * 0.5f), 1f - fall * 0.9f, ink, seed);
		}

		@Override
		public void tick(Stage s, WaterWave e) {
			double yaw = Math.toRadians(e.getYRot());
			float dx = (float) -Math.sin(yaw), dz = (float) Math.cos(yaw);
			Ink ink = ink(e.big() || moon(e.ownerEntity()));
			if (e.state() == WaterWave.ROLLING) {
				float speed = (float) Math.hypot(e.getX() - e.xo, e.getZ() - e.zo);
				Wave.spray(s, e.getX(), e.getY(), e.getZ(), dx, dz, e.size(), e.height(), speed, ink);
				if (ownRide(e)) {
					Vec3 eye = e.getFirstPassenger().getEyePosition();
					Wave.past(s, eye.x, eye.y, eye.z, dx, dz, speed, ink);
				}
			} else if (e.state() == WaterWave.FADING && e.stateAge() == 1) {
				// rolled out, it breaks
				Looks.play(new Wave.Crash(ink, dx, dz, e.size()), e.getX() + dx * e.height() * 0.5, e.getY(), e.getZ() + dz * e.height() * 0.5);
			}
		}
	}

	// ------------------------------------------------------------------ Icefall

	/** Icefall's water: a whirl on a rope of water, which its ice grows out of. */
	private static final class Whirl implements Looks.EntityLook<WaterBlob> {
		/** Where one has been, and since when it hangs. */
		private static final class Way {
			final List<Vec3> points = new ArrayList<>();
			int hangs = -1;
			long seen;
		}

		private static final Map<Integer, Way> WAYS = new HashMap<>();

		@Override
		public void draw(Paint p, WaterBlob e, float x, float y, float z, float t, float partial) {
			boolean moon = moon(e.ownerEntity());
			ConfigTree.Section c = numbers("icefall", moon);
			Way way = WAYS.get(e.getId());
			float hung = way == null || way.hangs < 0 ? 0f : t - way.hangs, rope = 1f - Rand.clamp01(hung / 6f);
			Path trail = null;
			if (way != null && way.points.size() > 1 && rope > 0f) {
				Vec3 now = e.getPosition(partial);
				trail = LINE;
				LINE.clear();
				for (Vec3 v : way.points) LINE.add((float) (v.x - now.x) + x, (float) (v.y - now.y) + y, (float) (v.z - now.z) + z);
				LINE.add(x, y, z);
				LINE.done();
			}
			Icefall.water(p, trail, rope, x, y, z, e.size(), Rand.clamp01((t + 1f) / 6f), Rand.clamp01(hung / Math.max(1f, c.f("hangTicks"))), c.i("spikes"), c.f("spikeSize"), moon, e.getId() & 0x7FFF);
		}

		@Override
		public void tick(Stage s, WaterBlob e) {
			long now = e.level().getGameTime();
			WAYS.values().removeIf(w -> Math.abs(now - w.seen) > 40);
			Way way = WAYS.computeIfAbsent(e.getId(), k -> new Way());
			way.seen = now;
			if (e.state() == WaterBlob.HANGING && way.hangs < 0) way.hangs = e.tickCount;
			if (way.hangs < 0 && way.points.size() < 60) way.points.add(new Vec3(e.xo, e.yo, e.zo));
			Icefall.tick(s, e.getX(), e.getY(), e.getZ(), e.size(), moon(e.ownerEntity()));
		}
	}

	// ------------------------------------------------------------------ ice

	/** An ice spike: shot (Frost Barrage), falling (Icefall), or left over: dropped, lying there and melting. */
	private static final class Lance implements Looks.EntityLook<IceSpike> {
		private static boolean moonIce(IceSpike e) {
			return e.size() >= 1.5f;
		}

		@Override
		public void draw(Paint p, IceSpike e, float x, float y, float z, float t, float partial) {
			boolean moon = moonIce(e);
			float size = e.size();
			int seed = e.getId() & 0x7FFF;
			double yaw = Math.toRadians(Mth.rotLerp(partial, e.yRotO, e.getYRot())), pitch = Math.toRadians(Mth.lerp(partial, e.xRotO, e.getXRot()));
			if (e.kind() == IceSpike.DROPPED) {
				float lying = e.restingFor() < 0 ? -1f : e.restingFor() + partial, stay = BendingConfig.get().f("abilities.water.frost_barrage.groundTicks");
				float melt = Rand.clamp01((lying - stay) / IceSpike.MELT_TICKS);
				// it tips over as it drops, and lies flat
				pitch = lying < 0f ? pitch + Math.toRadians(Math.min(50f, t * 6f)) : 0.05;
				float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)), dy = (float) -Math.sin(pitch), dz = (float) (Math.cos(yaw) * Math.cos(pitch));
				if (melt > 0f) Flow.puddle(p, x, y - 0.02f, z, 0f, 1f, 0f, size * (0.35f + 0.5f * Rand.out(melt, 2f)), 1f - Rand.smooth(0.5f, 1f, melt), ink(moon), seed);
				if (melt < 1f) Ice.lance(p, x, y + (lying < 0f ? 0f : 0.09f * size), z, dx, dy, dz, size * (1f - 0.55f * melt), 1f, 1f - melt, Ice.ink(moon), seed);
				return;
			}
			float dx = (float) (-Math.sin(yaw) * Math.cos(pitch)), dy = (float) -Math.sin(pitch), dz = (float) (Math.cos(yaw) * Math.cos(pitch));
			float speed = (float) e.getDeltaMovement().length();
			if (e.kind() == IceSpike.FALL) {
				dx = 0f;
				dy = -1f;
				dz = 0f;
			}
			Ice.lance(p, x, y, z, dx, dy, dz, size, 1f, 1f, Ice.ink(moon), seed);
			Ice.wake(p, x, y, z, dx, dy, dz, size, Math.min(3.4f * (0.7f + 0.3f * size), speed * t), ink(moon), seed);
		}

		@Override
		public void tick(Stage s, IceSpike e) {
			int q = s.seed();
			if (e.kind() == IceSpike.DROPPED ? e.restingFor() < 0 && (q & 3) == 0 : (q & 1) == 0) Ice.breath(s, e.getX(), e.getY(), e.getZ(), 0.25f * e.size(), Ice.ink(moonIce(e)));
		}
	}

	/** Frost Barrage: the lances round the bender; its flag is how many are left, + 100 for the full moon's great ones. */
	private static final class Spikes implements Looks.WornLook {
		/** The ring as it was before the last one left it, so the others close up smoothly. */
		private static final class Ring {
			int now, before, gone;
			float since = -100f;
		}

		private static void place(Worn w, int i, int n, boolean big, Vector3f out) {
			LivingEntity e = w.entity;
			Vec3 o = FrostBarrage.orbit(e, i, n, e.level().getGameTime() + (double) w.partial, big, e.getViewYRot(w.partial)).subtract(e.position());
			out.set(w.feet).add((float) o.x, (float) o.y, (float) o.z);
		}

		@Override
		public void draw(Paint p, Worn w) {
			boolean big = w.value >= 100;
			int n = w.value % 100;
			A.set(w.feet).add(0f, w.height * 0.83f, 0f);
			Barrage.wheel(p, A, w.dir, w.grow, big, w.self, w.seed);
			// put away, the ones left over fall as things of their own
			if (!w.on || n == 0) return;
			Ring r;
			if (w.memory instanceof Ring known) r = known;
			else {
				w.memory = r = new Ring();
				r.now = n;
			}
			if (n != r.now) {
				r.before = r.now;
				r.now = n;
				r.since = w.t;
				r.gone = nearest(w, r.before, big);
			}
			float closed = r.before == n + 1 ? Rand.smooth(0f, 7f, w.t - r.since) : 1f;
			for (int i = 0; i < n; i++) {
				place(w, i, n, big, B);
				if (closed < 1f) {
					place(w, i < r.gone ? i : i + 1, r.before, big, C);
					B.lerp(C, 1f - closed);
				}
				float grow = Rand.clamp01(w.grow * 1.6f - i * 0.6f / n);
				Barrage.spike(p, B.x, B.y, B.z, w.dir, big ? 1.9f : 1f, grow, i, big, w.self, w.seed);
			}
		}

		/** The one that was shot: the nearest to the crosshair, as the server picks it. */
		private static int nearest(Worn w, int n, boolean big) {
			int pick = 0;
			float best = -2f;
			for (int i = 0; i < n; i++) {
				place(w, i, n, big, C);
				C.sub(w.eye);
				float d = C.dot(w.dir) / Math.max(1e-3f, C.length());
				if (d > best) {
					best = d;
					pick = i;
				}
			}
			return pick;
		}

		@Override
		public void tick(Stage s, Worn w) {
			int q = s.seed();
			if (w.on && Rand.f(q, 0) < 0.4f) Ice.breath(s, w.entity.getX(), w.entity.getY() + w.height * 0.75, w.entity.getZ(), 1.1f, Ice.ink(w.value >= 100));
		}
	}

	// ------------------------------------------------------------------ Water Cannon

	/** Water Cannon: its flag is 1 to 101 while it is charged, 200 + twice its length while it fires, + 1000 under the full moon. */
	private static final class Jet implements Looks.WornLook {
		private static final class Water {
			float power, before, length, was, fired = -1f;
		}

		private static Water of(Worn w) {
			if (w.memory instanceof Water f) return f;
			Water f = new Water();
			w.memory = f;
			return f;
		}

		@Override
		public void draw(Paint p, Worn w) {
			// in a beam clash (decision 115) the clash draws the jet instead
			if (ClashRenderer.inClash(w.entity)) return;
			boolean moon = w.value >= 1000;
			Ink ink = ink(moon);
			Water f = of(w);
			if (f.fired < 0f) {
				float power = Rand.lerp(f.before, f.power, w.partial) * (w.on ? 1f : w.grow);
				if (w.grow > 0.05f) Cannon.charge(p, w.right, w.left, w.dir, power * Math.min(1f, w.grow * 1.2f), moon, w.self, ink, w.seed);
				return;
			}
			float length = 0.8f + Rand.lerp(f.was, f.length, w.partial), grow = Rand.clamp01((w.t - f.fired) / 3f);
			// it runs dry: thinner and thinner, and the last of it flies on
			float radius = numbers("water_cannon", moon).f("radius") * (w.on ? 1f : Rand.smooth(0f, 1f, w.grow));
			if (radius < 0.04f) return;
			A.set(w.eye).add(w.dir.x * length * grow, w.dir.y * length * grow - 0.25f, w.dir.z * length * grow);
			Cannon.jet(p, w.right, w.left, w.dir, A, radius, grow, moon, w.self, ink, w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			int v = w.value % 1000;
			Water f = of(w);
			f.before = f.power;
			f.was = f.length;
			if (v < 200) {
				f.power += (Rand.clamp01((v - 1) / 100f) - f.power) * 0.4f;
				return;
			}
			f.length = (v - 200) * 0.5f;
			if (f.fired < 0f) {
				f.fired = w.age;
				f.was = f.length;
			}
			if (!w.on || ClashRenderer.inClash(w.entity)) return;
			boolean moon = w.value >= 1000;
			Vec3 eye = w.entity.getEyePosition();
			Cannon.tick(s, eye.x, eye.y - 0.25, eye.z, w.dir, f.length, numbers("water_cannon", moon).f("radius"), ink(moon));
		}
	}

	// ------------------------------------------------------------------ Water Spout

	/** The column of water a bender rides; its middle is dragged behind as it moves. */
	private static final class Column implements Looks.EntityLook<WaterSpout> {
		@Override
		public void draw(Paint p, WaterSpout e, float x, float y, float z, float t, float partial) {
			boolean moon = moon(e.ownerEntity());
			Spout.draw(p, x, y, z, e.currentHeight(partial), Mth.clamp((float) -e.driftX() * 10f, -1.8f, 1.8f), Mth.clamp((float) -e.driftZ() * 10f, -1.8f, 1.8f), moon, ink(moon), e.getId() & 0x7FFF);
		}

		@Override
		public void tick(Stage s, WaterSpout e) {
			Ink ink = ink(moon(e.ownerEntity()));
			if (e.tickCount == 1) Looks.play(new Splash(ink, 1.6f, 0f, 1f, 0f, false, true), e.getX(), e.getY() + 0.05, e.getZ());
			Spout.tick(s, e.getX(), e.getY(), e.getZ(), e.currentHeight(1f), ink);
		}
	}
}
