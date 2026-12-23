package com.avatarbending.client.look.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.air.ScooterRide;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.look.Haze;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Blade;
import com.avatarbending.client.look.air.Breeze;
import com.avatarbending.client.look.air.Funnel;
import com.avatarbending.client.look.air.Gust;
import com.avatarbending.client.look.air.Scooter;
import com.avatarbending.client.look.air.Sphere;
import com.avatarbending.client.look.air.Stomp;
import com.avatarbending.client.look.air.Swish;
import com.avatarbending.client.look.air.Tempest;
import com.avatarbending.client.look.air.Vortex;
import com.avatarbending.client.look.earth.Soil;
import com.avatarbending.client.look.earth.Veil;
import com.avatarbending.client.render.ClashRenderer;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.AirProjectile;
import com.avatarbending.entity.DustCloud;
import com.avatarbending.entity.TwisterEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModEntities;

/**
 * Air's basic moves in the game (decision 139): which look belongs to which flag, entity, animation and server burst, and
 * the numbers it takes from the config. The animations of the moves also leave the strokes of their hands behind. The loop
 * sounds stay in {@code AirClientFx}; the dust cloud here is Stomp Burst's and Dust Veil's alike.
 */
final class AirLooks {
	/** The animations whose hands leave strokes in the air (not the glider's, a door's or the quiet loops). */
	private static final String[] SWEEPING = {"gust", "gale_slash", "stomp_burst", "twister", "vortex_beam_start", "wind_sphere", "sky_tempest", "staff_slash"};
	private static final Vector3f A = new Vector3f(), FOOT = new Vector3f();

	private AirLooks() {
	}

	static void register() {
		Looks.worn("air.vortex_beam", 5, 4, new Beam());
		Looks.worn("air.air_scooter", 6, 2, new Ball());
		Looks.worn("air.wind_sphere", 8, 1, new Bubble());
		Looks.worn("air.sky_tempest", 8, 10, new Storm());
		Strokes strokes = new Strokes();
		for (String move : SWEEPING) Looks.moving("air/" + move, 1, 8, strokes);
		Looks.moving("air/gale_slash_charge", 4, 2, (p, w) -> Blade.charge(p, w.feet, w.height, w.right, held(w, "gale_slash"), w.grow, w.self, w.seed));
		Looks.moving("air/stomp_burst_charge", 4, 2, AirLooks::raised);
		Looks.entity(ModEntities.AIR_PROJECTILE, new Flying());
		Looks.entity(ModEntities.TWISTER, new Whirl());
		Looks.entity(ModEntities.DUST_CLOUD, new Cloud());

		FxPlayer.register("air.burst", (level, fx, q) -> {
			Vec3 at = at(fx), dir = dir(fx), face = Struck.face(level, at, dir), n = face != null ? face : dir;
			Looks.play(new Gust.Burst(size(fx, 0.8f), (float) n.x, (float) n.y, (float) n.z, dust(level, fx)), fx.x(), fx.y(), fx.z());
		});
		FxPlayer.register("air.fade", (level, fx, q) -> Looks.play(new Gust.Fade(size(fx, 0.9f), fx.dx(), fx.dy(), fx.dz()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("air.stomp", (level, fx, q) -> {
			Looks.play(new Stomp.Crash(fx.scale(), Math.round(fx.dy()), fx.dx() + 25f, dust(level, fx)), fx.x(), ground(fx), fx.z());
			Cinema.localShake(at(fx), 0.12f + 0.025f * fx.scale(), 7);
		});
		FxPlayer.register("air.sphere_hit", (level, fx, q) -> Looks.play(new Sphere.Hit(fx.scale()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("air.sphere_pop", (level, fx, q) -> Looks.play(new Sphere.Pop(fx.scale(), dust(level, fx)), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("air.tempest_launch", (level, fx, q) -> {
			Looks.play(new Tempest.Launch(Math.max(4f, fx.scale()), dust(level, fx)), fx.x(), ground(fx), fx.z());
			Cinema.localShake(at(fx), 0.4f, 8);
		});
		FxPlayer.register("air.light_step", (level, fx, q) -> Looks.play(new Swish.Landing(dust(level, fx)), fx.x(), ground(fx), fx.z()));
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	private static Vec3 dir(Payloads.Fx fx) {
		Vec3 d = new Vec3(fx.dx(), fx.dy(), fx.dz());
		return d.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : d.normalize();
	}

	/** How big a burst is drawn: a wide blade does not make a burst as wide as itself. */
	private static float size(Payloads.Fx fx, float share) {
		return 0.35f + share * 0.7f * Math.min(4f, Math.max(0.4f, fx.scale()));
	}

	private static int dust(ClientLevel level, Payloads.Fx fx) {
		return Hue.of(level, fx.x(), fx.y(), fx.z());
	}

	/** The ground right under a burst that begins at someone's feet. */
	private static double ground(Payloads.Fx fx) {
		double y = Looks.ground().floor(fx.x(), fx.y() + 0.4, fx.z());
		return Math.abs(y - fx.y()) < 2.5 ? y : fx.y();
	}

	private static ConfigTree.Section numbers(String ability) {
		return BendingConfig.get().section("abilities.air." + ability);
	}

	/** How far a charge has come, 0 to 1. */
	private static float held(Worn w, String ability) {
		return Rand.clamp01(w.t / Math.max(1f, numbers(ability).f("maxChargeTicks")));
	}

	/** Stomp Burst held: the right foot is raised before the body. */
	private static void raised(Paint p, Worn w) {
		double yaw = Math.toRadians(w.yaw);
		float ax = (float) -Math.sin(yaw), az = (float) Math.cos(yaw), k = w.height / 1.8f;
		FOOT.set(w.feet).add((ax * 0.66f - az * 0.12f) * k, 0.58f * k, (az * 0.66f + ax * 0.12f) * k);
		A.set(w.feet);
		double floor = Looks.ground().floor(w.cam.x + A.x, w.cam.y + A.y + 0.4, w.cam.z + A.z);
		if (!Double.isNaN(floor)) A.y = (float) (floor - w.cam.y);
		Stomp.charge(p, A, FOOT, held(w, "stomp_burst"), w.grow, w.self, w.seed);
	}

	// ------------------------------------------------------------------ the strokes of the hands

	/** What both hands leave in the air as they sweep; not in one's own view, where they are not seen. */
	private static final class Strokes implements Looks.WornLook {
		private static final class Hand {
			final Swish.Trail right = new Swish.Trail(), left = new Swish.Trail();
		}

		@Override
		public void draw(Paint p, Worn w) {
			if (w.self) return;
			Hand h = w.memory instanceof Hand had ? had : new Hand();
			w.memory = h;
			float now = w.t;
			if (w.on) {
				h.right.add(w.cam.x + w.right.x, w.cam.y + w.right.y, w.cam.z + w.right.z, now);
				h.left.add(w.cam.x + w.left.x, w.cam.y + w.left.y, w.cam.z + w.left.z, now);
			}
			float wide = 0.11f * w.height / 1.8f, life = w.on ? 1f : w.grow;
			h.right.draw(p, w.cam.x, w.cam.y, w.cam.z, now, life, wide, w.seed);
			h.left.draw(p, w.cam.x, w.cam.y, w.cam.z, now, life, wide, w.seed + 1);
		}
	}

	// ------------------------------------------------------------------ the vortex

	/** Vortex Beam: a tunnel of wind from the hands out to the wall or as far as it reaches, and rings round what hangs in it. */
	private static final class Beam implements Looks.WornLook {
		private static final class Catch {
			final List<Entity> held = new ArrayList<>();
			float length, before;
		}

		private static Catch of(Worn w) {
			if (w.memory instanceof Catch c) return c;
			Catch c = new Catch();
			w.memory = c;
			c.length = c.before = reach(w, 1f);
			return c;
		}

		/** How far it reaches before a wall. */
		private static float reach(Worn w, float partial) {
			float range = numbers("vortex_beam").f("range");
			Vec3 eye = w.entity.getEyePosition(partial), end = eye.add(w.entity.getViewVector(partial).scale(range));
			BlockHitResult wall = w.entity.level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, w.entity));
			return wall.getType() == HitResult.Type.MISS ? range : Math.max(1.5f, (float) wall.getLocation().distanceTo(eye));
		}

		private static float mouth(float length) {
			ConfigTree.Section c = numbers("vortex_beam");
			return c.f("radius") * (0.45f + 0.55f * length / Math.max(1f, c.f("range")));
		}

		@Override
		public void draw(Paint p, Worn w) {
			if (ClashRenderer.inClash(w.entity)) return;
			Catch c = of(w);
			float length = Rand.lerp(c.before, c.length, w.partial);
			A.set(w.eye).add(w.dir.x * length, w.dir.y * length - 0.12f, w.dir.z * length);
			Vortex.draw(p, w.right, w.left, A, mouth(length), w.grow, w.self, w.seed);
			for (Entity e : c.held) {
				if (e.isRemoved()) continue;
				Vec3 at = e.getPosition(w.partial);
				Vortex.caught(p, (float) (at.x - w.cam.x), (float) (at.y - w.cam.y), (float) (at.z - w.cam.z), Math.max(0.35f, e.getBbWidth() * 0.9f), Math.max(0.5f, e.getBbHeight()), w.grow,
						e.getId() & 0x7FFF);
			}
		}

		@Override
		public void tick(Stage s, Worn w) {
			Catch c = of(w);
			c.held.clear();
			if (!w.on) return;
			float to = reach(w, 1f);
			c.before = c.length;
			c.length += (to - c.length) * (to < c.length ? 0.8f : 0.35f);
			ConfigTree.Section n = numbers("vortex_beam");
			Vec3 eye = w.entity.getEyePosition(), dir = w.entity.getLookAngle(), end = eye.add(dir.scale(c.length));
			double wide = n.d("radius");
			for (Entity e : w.entity.level().getEntities(w.entity, new AABB(eye, end).inflate(wide),
					e -> (e instanceof LivingEntity || e instanceof ItemEntity) && e.isAlive() && !e.isSpectator() && !BendingDamage.sameRide(w.entity, e))) {
				Vec3 middle = e.position().add(0, e.getBbHeight() * 0.5, 0);
				double along = middle.subtract(eye).dot(dir);
				if (along < 0 || along > c.length || middle.distanceTo(eye.add(dir.scale(along))) > wide + e.getBbWidth() * 0.5) continue;
				c.held.add(e);
				if (c.held.size() >= n.i("maxTargets")) break;
			}
			Vortex.tick(s, end.x, end.y, end.z, (float) dir.x, (float) dir.y, (float) dir.z, mouth(c.length));
		}
	}

	// ------------------------------------------------------------------ the scooter

	/** Air Scooter: the ball under the rider rolls as fast as they really go and comes undone when they step off. */
	private static final class Ball implements Looks.WornLook {
		private static final class Roll {
			float turned, before, speed, was;
			double hx, hz = 1;
			boolean gone;
		}

		private static Roll of(Worn w) {
			if (w.memory instanceof Roll r) return r;
			Roll r = new Roll();
			w.memory = r;
			double yaw = Math.toRadians(w.entity.yBodyRot);
			r.hx = -Math.sin(yaw);
			r.hz = Math.cos(yaw);
			return r;
		}

		@Override
		public void draw(Paint p, Worn w) {
			if (!w.on) return;
			Roll m = of(w);
			float r = ScooterRide.ballRadius(), up = r + ScooterRide.bounce(w.entity.tickCount + w.partial);
			Scooter.draw(p, w.feet.x, w.feet.y + up, w.feet.z, (float) m.hx, (float) m.hz, r, Rand.lerp(m.before, m.turned, w.partial), Rand.lerp(m.was, m.speed, w.partial), w.grow, w.self, w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			Roll m = of(w);
			float r = ScooterRide.ballRadius();
			if (!w.on) {
				if (!m.gone) Looks.play(new Scooter.Unwind(r * 1.2f), w.entity.getX(), w.entity.getY() + r, w.entity.getZ());
				m.gone = true;
				return;
			}
			double vx = w.entity.getX() - w.entity.xo, vz = w.entity.getZ() - w.entity.zo, v = Math.sqrt(vx * vx + vz * vz);
			m.before = m.turned;
			m.was = m.speed;
			// standing still it goes on spinning a little
			m.turned += (float) Math.max(0.18, v / r);
			if (m.turned > 1000f) {
				m.turned -= 1000f;
				m.before -= 1000f;
			}
			m.speed += (Rand.clamp01((float) (v / Math.max(0.05, numbers("air_scooter").d("maxSpeed")))) - m.speed) * 0.3f;
			if (v > 0.06) {
				// it turns towards where it goes
				double k = 0.4, hx = m.hx + (vx / v - m.hx) * k, hz = m.hz + (vz / v - m.hz) * k, l = Math.sqrt(hx * hx + hz * hz);
				if (l > 0.05) {
					m.hx = hx / l;
					m.hz = hz / l;
				}
			}
			ClientLevel level = (ClientLevel) w.entity.level();
			Scooter.tick(s, w.entity.getX(), w.entity.getY(), w.entity.getZ(), vx, vz, w.entity.onGround(), Hue.of(level, w.entity.getX(), w.entity.getY() - 0.2, w.entity.getZ()));
		}
	}

	// ------------------------------------------------------------------ the sphere

	/** Wind Sphere round whoever holds it; its flag is its radius in hundredths of a block. */
	private static final class Bubble implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			// the server says how it ends: it bursts
			if (w.on) Sphere.draw(p, w.feet.x, w.feet.y + w.height * 0.5f, w.feet.z, w.value / 100f, w.grow, w.self, w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			if (w.on) Sphere.tick(s, w.entity.getX(), w.entity.getY() + w.height * 0.5, w.entity.getZ(), w.value / 100f, w.self);
		}
	}

	// ------------------------------------------------------------------ the tempest

	/** Sky Tempest: the great pinwheel of wind its bender hangs in. */
	private static final class Storm implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			Tempest.draw(p, w.feet.x, w.feet.y, w.feet.z, w.height, w.grow, !w.on, w.self, w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			if (w.on) Tempest.tick(s, w.entity.getX(), w.entity.getY(), w.entity.getZ());
		}
	}

	// ------------------------------------------------------------------ what flies

	/** A gust, or a blade of wind: Gale Slash's level one, the wind staff's slanted sweep, Sky Tempest's slices. */
	private static final class Flying implements Looks.EntityLook<AirProjectile> {
		private static int blade(AirProjectile e) {
			return e.kind() == AirProjectile.SLICE ? Blade.SLICE : e.roll() == 0f ? Blade.GALE : Blade.STAFF;
		}

		@Override
		public void draw(Paint p, AirProjectile e, float x, float y, float z, float t, float partial) {
			Vec3 v = e.getDeltaMovement();
			double speed = v.length();
			if (speed < 1e-4) return;
			float dx = (float) (v.x / speed), dy = (float) (v.y / speed), dz = (float) (v.z / speed), flown = (float) speed * t;
			int seed = e.getId() & 0x7FFF;
			if (e.kind() == AirProjectile.GUST) Gust.draw(p, x, y, z, dx, dy, dz, e.size() * 0.5f, flown, t, seed);
			else Blade.draw(p, x, y, z, dx, dy, dz, (float) Math.toRadians(e.roll()), e.size() * 0.5f, blade(e), flown, t, seed);
		}

		@Override
		public void tick(Stage s, AirProjectile e) {
			Vec3 v = e.getDeltaMovement();
			int rgb = Hue.of((ClientLevel) e.level(), e.getX(), e.getY(), e.getZ());
			if (e.kind() == AirProjectile.GUST) {
				if (e.tickCount == 1) {
					Vec3 d = v.normalize();
					Looks.play(new Gust.Loose((float) d.x, (float) d.y, (float) d.z, e.size() * 0.45f), e.xo, e.yo, e.zo);
				}
				Gust.tick(s, e.getX(), e.getY(), e.getZ(), v.x, v.y, v.z, e.size() * 0.5f, rgb);
			} else Blade.tick(s, e.getX(), e.getY(), e.getZ(), v.x, v.y, v.z, e.size() * 0.5f, rgb);
		}
	}

	// ------------------------------------------------------------------ the twister

	/** The Twister drifting over the ground; it winds itself up, and comes undone when it ends. */
	private static final class Whirl implements Looks.EntityLook<TwisterEntity> {
		@Override
		public void draw(Paint p, TwisterEntity e, float x, float y, float z, float t, float partial) {
			Funnel.draw(p, x, y, z, e.size(), Rand.clamp01(t / 12f), 0f, e.getId() & 0x7FFF);
		}

		@Override
		public void tick(Stage s, TwisterEntity e) {
			Funnel.tick(s, e.getX(), e.getY(), e.getZ(), e.size(), Hue.of((ClientLevel) e.level(), e.getX(), e.getY(), e.getZ()));
		}

		@Override
		public void gone(Stage s, TwisterEntity e) {
			Funnel.Gone end = new Funnel.Gone(e.size());
			end.seed = Math.max(1, e.getId() & 0x7FFF);
			Looks.play(end, e.getX(), e.getY(), e.getZ());
		}
	}

	// ------------------------------------------------------------------ dust

	/** Stomp Burst's white dust and Dust Veil's cloud of the ground's own; whoever raised it sees through it. */
	private static final class Cloud implements Looks.EntityLook<DustCloud> {
		private final Map<DustCloud, Soil> grounds = new WeakHashMap<>();
		private final Map<DustCloud, Boolean> stamped = new WeakHashMap<>();

		@Override
		public void draw(Paint p, DustCloud e, float x, float y, float z, float t, float partial) {
			float apart = e.dispersing() < 0 ? 0f : Rand.clamp01((e.dispersing() + partial) / DustCloud.DISPERSE_TICKS);
			float full = (e.stomp() ? Rand.clamp01(e.sprayAge(partial) / 8f) : Rand.smooth(0f, 14f, t)) * (1f - apart);
			boolean through = e.ownerEntity() != null && e.ownerEntity() == Minecraft.getInstance().getCameraEntity();
			int seed = e.getId() & 0x7FFF;
			if (e.stomp()) {
				Haze.draw(p, x, y, z, e.size(), e.height(), e.sprayAge(partial), full, apart, Ink.CLOUD, 0xFFFFFF, through, seed);
				return;
			}
			Haze.draw(p, x, y, z, e.size(), e.height(), t, full, apart, Ink.HAZE, Veil.hue(ground(e).dust()), through, seed);
			Veil.swirls(p, x, y, z, e.size(), e.height(), t, full, through, seed);
		}

		/** Dust Veil is the dust of the ground it was stamped out of. */
		private Soil ground(DustCloud e) {
			return grounds.computeIfAbsent(e, c -> Soils.at((ClientLevel) c.level(), c.getX(), c.getY(), c.getZ()));
		}

		@Override
		public void tick(Stage s, DustCloud e) {
			// it begins with the stamp; whoever comes near later finds it standing
			if (e.stomp() || stamped.put(e, true) != null || e.tickCount > 5) return;
			Looks.play(new Veil.Stamp(e.size(), ground(e)), e.getX(), e.getY(), e.getZ());
			Cinema.localShake(e.position(), 0.25f, 9);
		}
	}
}
