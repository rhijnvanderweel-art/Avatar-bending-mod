package com.avatarbending.client.look.game;

import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Vector3f;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Passives;
import com.avatarbending.client.fire.FireJetPose;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.look.Ink;
import com.avatarbending.client.look.Motes;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.fire.Boom;
import com.avatarbending.client.look.fire.Comet;
import com.avatarbending.client.look.fire.Crown;
import com.avatarbending.client.look.fire.Guard;
import com.avatarbending.client.look.fire.Jets;
import com.avatarbending.client.look.fire.Puffs;
import com.avatarbending.client.look.fire.Scorch;
import com.avatarbending.client.look.fire.Shot;
import com.avatarbending.client.look.fire.Skin;
import com.avatarbending.client.look.fire.Torrent;
import com.avatarbending.client.render.ClashRenderer;
import com.avatarbending.client.render.FireModels;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.FireProjectile;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModEntities;

/**
 * Fire's basic moves in the game (decision 139): which look belongs to which flag, entity and server burst, and the
 * numbers it takes from the config. The Fire Daggers and the Fire Bow are held in the hands and drawn there
 * ({@code DaggerVisuals}, {@code FireBowVisuals}); lightning keeps its own effects ({@code FireClientFx}).
 */
final class FireLooks {
	private static final Vector3f A = new Vector3f(), B = new Vector3f();

	private FireLooks() {
	}

	static void register() {
		Looks.entity(ModEntities.FIRE_PROJECTILE, new Ball());
		Looks.worn("fire.flame_stream", 5, 4, new Stream(false));
		Looks.worn("fire.inferno_blast", 6, 5, 96, new Stream(true));
		Looks.worn("fire.flame_guard", 4, 5, (p, w) -> {
			float out = w.self ? 1.0f : 0.75f;
			A.set(w.eye).add(w.dir.x * out, w.dir.y * out - 0.35f, w.dir.z * out);
			Guard.draw(p, A, w.dir, 1.05f, w.grow, Looks.fire(w.blue), w.self, w.seed);
		});
		// the ball is thrown the moment the flag goes: nothing of it stays in the air behind it
		Looks.worn("fire.fire_slam", 9, 1, (p, w) -> {
			if (!w.on) return;
			if (w.self) {
				// one's own is seen between the fists that raise it
				float flat = (float) Math.sqrt(Math.max(0.01f, 1f - w.dir.y * w.dir.y)), up = 0.30f, ahead = 0.15f;
				A.set(w.right).add(w.left).mul(0.5f).add(w.dir.x * ahead - w.dir.x * w.dir.y / flat * up, w.dir.y * ahead + flat * up, w.dir.z * ahead - w.dir.z * w.dir.y / flat * up);
				Puffs.held(p, A.x, A.y, A.z, 0.30f, w.grow, Looks.fire(w.blue), w.seed);
			} else {
				// over the fists, on the line the arms point along: it goes with the coil and the leap
				A.set(w.right).add(w.left).mul(0.5f);
				B.set(w.rightShoulder).add(w.leftShoulder).mul(-0.5f).add(A);
				float far = B.length();
				if (far > 0.05f) A.add(B.mul(0.52f / far));
				Puffs.held(p, A.x, A.y, A.z, 0.7f, w.grow, Looks.fire(w.blue), w.seed);
			}
		});
		Looks.worn("fire.fire_jet", 3, 3, 128, new Flight());
		Looks.worn(Passives.EMBER_SKIN, 1, 8, new Unburnt());

		FxPlayer.register("fire.burst", FireLooks::burst);
		FxPlayer.register("fire.explosion", FireLooks::explosion);
		FxPlayer.register("fire.jet_crash", FireLooks::explosion);
		FxPlayer.register("fire.fade", (level, fx, q) -> Looks.play(new Puffs.Out(ink(fx), Mth.clamp(fx.scale(), 0.4f, 4f)), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("fire.cut", (level, fx, q) -> Looks.play(new Puffs.Cut(ink(fx), 0.9f, (float) fx.dx(), (float) fx.dy(), (float) fx.dz(), 0.5f), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("fire.gather", (level, fx, q) -> Looks.play(new Puffs.Gather(ink(fx), 0.7f), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("fire.guard_block", (level, fx, q) -> Looks.play(new Guard.Block(ink(fx), (float) fx.dx(), (float) fx.dy(), (float) fx.dz()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("fire.jet_start", (level, fx, q) -> Looks.play(new Jets.Start(ink(fx)), fx.x(), fx.y() + 0.05, fx.z()));
		// decision 130: the daggers' only fire is the blades themselves
		FxPlayer.register("fire.dagger_swing", (level, fx, q) -> {
		});
		FxPlayer.register("fire.bow_form", (level, fx, q) -> Looks.play(new Puffs.Gather(ink(fx), 0.45f), fx.x(), fx.y() + 1.2, fx.z()));
		FxPlayer.register("fire.bow_off", (level, fx, q) -> Looks.play(new Puffs.Out(ink(fx), 0.6f), fx.x(), fx.y() + 1.0, fx.z()));
		FxPlayer.register("fire.bow_beam", (level, fx, q) -> {
			float linger = BendingConfig.get().f("abilities.fire.fire_bow.lingerTicks");
			Looks.play(new Shot(ink(fx), (float) fx.dx(), (float) fx.dy(), (float) fx.dz(), fx.scale(), Math.max(4f, linger)), fx.x(), fx.y(), fx.z());
		});
		FxPlayer.register("fire.bow_impact", (level, fx, q) -> {
			Looks.play(new Boom(ink(fx), 0.7f + 0.5f * fx.scale(), (float) fx.dx(), (float) fx.dy(), (float) fx.dz(), false), fx.x(), fx.y(), fx.z());
			scorch(level, fx, 0.6f * fx.scale());
		});
	}

	private static Ink ink(Payloads.Fx fx) {
		return Looks.fire(FireModels.isBlue(fx.color()));
	}

	// ------------------------------------------------------------------ bursts

	/** Fire landing: a fireball's hit, a dagger's hit (scale = its size; the direction points back the way it came). */
	private static void burst(ClientLevel level, Payloads.Fx fx, float q) {
		float s = Mth.clamp(fx.scale(), 0.5f, 2.5f) * 0.95f;
		boolean struck = scorch(level, fx, s);
		Looks.play(new Boom(ink(fx), s, (float) fx.dx(), (float) fx.dy(), (float) fx.dz(), struck), fx.x(), fx.y(), fx.z());
	}

	/** Leaves a scorch mark if there is a block right behind the point; true if there is. */
	private static boolean scorch(ClientLevel level, Payloads.Fx fx, float size) {
		Vec3 n = Struck.face(new Vec3(fx.x(), fx.y(), fx.z()), new Vec3(fx.dx(), fx.dy(), fx.dz()));
		if (n == null) return false;
		Looks.play(new Scorch(size * 1.05f, (float) n.x, (float) n.y, (float) n.z, FireModels.isBlue(fx.color())), fx.x(), fx.y(), fx.z());
		return true;
	}

	/** Fire Slam's blast and Fire Jet's crash (scale = radius). */
	private static void explosion(ClientLevel level, Payloads.Fx fx, float q) {
		Ink ink = ink(fx);
		float r = Math.max(1f, fx.scale());
		double floor = Looks.ground().floor(fx.x(), fx.y() + 0.6, fx.z());
		boolean ground = !Double.isNaN(floor) && fx.y() - floor < 3;
		double y = ground ? floor + 0.05 : fx.y();
		Looks.play(new Boom(ink, r, 0f, 1f, 0f, ground), fx.x(), y, fx.z());
		if (ground) {
			Looks.play(new Crown(ink, r), fx.x(), floor, fx.z());
			Looks.play(new Scorch(r * 0.9f, 0f, 1f, 0f, FireModels.isBlue(fx.color())), fx.x(), floor, fx.z());
		}
		Cinema.localShake(new Vec3(fx.x(), fx.y(), fx.z()), Math.min(1.2f, 0.25f + r * 0.08f), 10);
	}

	// ------------------------------------------------------------------ what flies

	/** Fireball, and the ball of a Fire Slam. */
	private static final class Ball implements Looks.EntityLook<FireProjectile> {
		/** How far from the hand that threw it a ball was let go. */
		private final Map<FireProjectile, Vector3f> thrown = new WeakHashMap<>();

		private static float radius(FireProjectile e) {
			return Math.max(0.25f, e.size() * 0.5f) * (e.kind() == FireProjectile.SLAM ? 1.3f : 1f);
		}

		@Override
		public void draw(Paint p, FireProjectile e, float x, float y, float z, float t, float partial) {
			Vec3 v = e.getDeltaMovement();
			Ink ink = Looks.fire(FireModels.isBlue(e.color()));
			if (e.kind() != FireProjectile.SLAM) {
				Vector3f off = thrown.get(e);
				if (off == null) {
					off = new Vector3f();
					// one that only now comes into sight left its hand long ago
					if (t < 2f && e.ownerEntity() instanceof LivingEntity owner) Hands.from(owner, x, y, z, partial, off);
					thrown.put(e, off);
				}
				Comet.thrown(p, x, y, z, off, (float) v.x, (float) v.y, (float) v.z, radius(e), ink, e.getId() & 0x7FFF, t);
				return;
			}
			float sp = (float) v.length(), k = sp < 1e-4f ? 0f : 1f / sp;
			Comet.draw(p, x, y, z, (float) v.x * k, (float) v.y * k, sp < 1e-4f ? 1f : (float) v.z * k, radius(e) * Rand.out(0.5f + t * 0.25f, 2f), Rand.clamp01(t / 3f), sp * t,
					ink, e.getId() & 0x7FFF, t);
		}

		@Override
		public void tick(Stage s, FireProjectile e) {
			Vec3 v = e.getDeltaMovement();
			Ink ink = Looks.fire(FireModels.isBlue(e.color()));
			float r = radius(e);
			int q = s.seed();
			// what it sheds lies on the way it came, never behind the hand it left
			double way = Math.max(0, e.tickCount - 0.6);
			for (int i = 0; i < 2; i++) {
				double back = Math.min(way, 1.5 + Rand.f(q, i) * 1.2);
				s.motes.add(Motes.Kind.LICK, ink, e.getX() - v.x * back + Rand.s(q, i + 2) * r * 0.5, e.getY() - v.y * back + Rand.s(q, i + 4) * r * 0.5, e.getZ() - v.z * back + Rand.s(q, i + 6) * r * 0.5,
						v.x * 0.16, v.y * 0.16 + 0.015, v.z * 0.16, r * Rand.in(q, i + 8, 0.25f, 0.45f), 6 + 5 * Rand.f(q, i + 10));
			}
			double near = Math.min(way, 1);
			s.motes.add(Motes.Kind.EMBER, ink, e.getX() - v.x * near, e.getY() - v.y * near, e.getZ() - v.z * near, v.x * 0.2 + Rand.s(q, 12) * 0.08, v.y * 0.2 + 0.04, v.z * 0.2 + Rand.s(q, 13) * 0.08,
					0.045f + 0.04f * Rand.f(q, 14), 12 + 10 * Rand.f(q, 15));
			if (way >= 3 && (q & 1) == 0) {
				s.motes.add(Motes.Kind.SMOKE, Ink.SMOKE, e.getX() - v.x * 3, e.getY() - v.y * 3, e.getZ() - v.z * 3, v.x * 0.04, 0.025, v.z * 0.04, r * 0.75f, 16 + 10 * Rand.f(q, 16));
			}
		}
	}

	// ------------------------------------------------------------------ what a bender wears

	/** Flame Stream and Inferno Blast (its flag is 2 at noon). */
	private static final class Stream implements Looks.WornLook {
		private final boolean inferno;

		Stream(boolean inferno) {
			this.inferno = inferno;
		}

		private ConfigTree.Section numbers(Worn w) {
			ConfigTree.Section c = BendingConfig.get().section(inferno ? "abilities.fire.inferno_blast" : "abilities.fire.flame_stream");
			return inferno && w.value == 2 ? c.variant("noon") : c;
		}

		private Torrent.Kind kind(Worn w) {
			return !inferno ? Torrent.Kind.STREAM : w.value == 2 ? Torrent.Kind.NOON : Torrent.Kind.INFERNO;
		}

		private static Ink ink(Worn w, Torrent.Kind kind) {
			return w.blue ? Ink.BLUE_FIRE : kind == Torrent.Kind.NOON ? Ink.SUN_FIRE : Ink.FIRE;
		}

		/** In a beam clash (decision 115) the clash draws the blast instead. */
		private boolean hidden(Worn w) {
			return inferno && ClashRenderer.inClash(w.entity);
		}

		@Override
		public void draw(Paint p, Worn w) {
			if (hidden(w)) return;
			ConfigTree.Section c = numbers(w);
			Torrent.Kind kind = kind(w);
			// letting go: it thins and burns out from the fists on
			float grow = w.on ? w.grow : 1f, radius = c.f("coneRadius") * (w.on ? 1f : Rand.smooth(0f, 1f, w.grow));
			if (radius < 0.05f) return;
			Torrent.draw(p, w.right, w.left, w.eye, w.dir, c.f("range"), radius, grow, kind, ink(w, kind), w.self, w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			if (!w.on || w.age < 4 || hidden(w)) return;
			ConfigTree.Section c = numbers(w);
			Torrent.Kind kind = kind(w);
			Vec3 eye = w.entity.getEyePosition();
			Torrent.tick(s, eye.x, eye.y, eye.z, w.dir, c.f("range"), c.f("coneRadius"), kind, ink(w, kind), w.self, w.age);
		}
	}

	/** Ember Skin: fire running off a firebender who stands in it. The flag is always there; the fire is what counts. */
	private static final class Unburnt implements Looks.WornLook {
		/** How much of it is running up them, this tick and the last. */
		private static final class Heat {
			float now, before;
		}

		private static float heat(Worn w) {
			return w.memory instanceof Heat h ? Mth.lerp(w.partial, h.before, h.now) * w.grow : 0f;
		}

		@Override
		public void draw(Paint p, Worn w) {
			float heat = heat(w);
			if (heat > 0.03f) Skin.draw(p, w.feet, w.height, heat, w.self ? w.dir : null, Looks.fire(w.blue), w.seed);
		}

		@Override
		public void tick(Stage s, Worn w) {
			Heat h = w.memory instanceof Heat had ? had : new Heat();
			w.memory = h;
			boolean burning = w.entity.isInLava() || w.entity.level().getBlockState(w.entity.blockPosition()).is(BlockTags.FIRE);
			h.before = h.now;
			h.now = Mth.clamp(h.now + (burning ? 0.2f : -0.08f), 0f, 1f);
			if (h.now > 0f) Skin.tick(s, w.entity.getX(), w.entity.getY(), w.entity.getZ(), w.entity.getBbHeight(), h.now, Looks.fire(w.blue));
		}
	}

	/** Fire Jet: fire out of both soles, and in fast flight a bow wave of flame off the leading fist. */
	private static final class Flight implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
			Vec3 motion = motion(w);
			double[] feet = FireJetPose.feet(w.entity, motion);
			float speed = (float) motion.length(), power = power(speed) * (0.3f + 0.7f * w.grow);
			// the feet are worked out where the flyer stands this tick: carried on to where they are this frame
			Vec3 now = w.entity.position();
			B.set((float) feet[3], (float) feet[4], (float) feet[5]);
			double yaw = Math.toRadians(w.yaw);
			Ink ink = Looks.fire(w.blue);
			for (int side = -1; side <= 1; side += 2) {
				A.set((float) (feet[0] - now.x + Math.cos(yaw) * 0.14 * side) + w.feet.x, (float) (feet[1] - now.y) + w.feet.y, (float) (feet[2] - now.z + Math.sin(yaw) * 0.14 * side) + w.feet.z);
				Jets.jet(p, A, B, power, ink, w.self, w.seed + side);
			}
			float flying = FireJetPose.weight(w.entity) * w.grow;
			if (flying > 0.05f && !w.self) {
				float reach = w.height * 0.72f;
				A.set(w.feet.x + w.dir.x * reach, w.feet.y + 0.75f + w.dir.y * reach, w.feet.z + w.dir.z * reach);
				Jets.wave(p, A, w.dir, flying, ink, w.seed + 5);
			}
		}

		@Override
		public void tick(Stage s, Worn w) {
			if (!w.on) return;
			Vec3 motion = motion(w);
			double[] feet = FireJetPose.feet(w.entity, motion);
			B.set((float) feet[3], (float) feet[4], (float) feet[5]);
			double yaw = Math.toRadians(w.yaw);
			for (int side = -1; side <= 1; side += 2) {
				Jets.trail(s, feet[0] + Math.cos(yaw) * 0.14 * side, feet[1], feet[2] + Math.sin(yaw) * 0.14 * side, B, power((float) motion.length()), Looks.fire(w.blue));
			}
		}

		private static float power(float speed) {
			return Mth.clamp(0.5f + speed * 0.85f, 0.5f, 2f);
		}

		private static Vec3 motion(Worn w) {
			return new Vec3(w.entity.getX() - w.entity.xo, w.entity.getY() - w.entity.yo, w.entity.getZ() - w.entity.zo);
		}
	}
}
