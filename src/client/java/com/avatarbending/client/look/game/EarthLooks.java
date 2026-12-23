package com.avatarbending.client.look.game;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import org.joml.Vector3f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.client.anim.PoseLayer;
import com.avatarbending.client.fx.Cinema;
import com.avatarbending.client.fx.FxPlayer;
import com.avatarbending.client.look.Paint;
import com.avatarbending.client.look.Path;
import com.avatarbending.client.look.Rand;
import com.avatarbending.client.look.Stage;
import com.avatarbending.client.look.air.Swish;
import com.avatarbending.client.look.earth.Boulder;
import com.avatarbending.client.look.earth.Chips;
import com.avatarbending.client.look.earth.Fists;
import com.avatarbending.client.look.earth.Grit;
import com.avatarbending.client.look.earth.Lift;
import com.avatarbending.client.look.earth.Pillar;
import com.avatarbending.client.look.earth.Soil;
import com.avatarbending.client.look.earth.Upheaval;
import com.avatarbending.client.look.earth.Wall;
import com.avatarbending.client.look.earth.Wave;
import com.avatarbending.client.render.EarthMaterial;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.EarthBoulder;
import com.avatarbending.entity.EarthWaveMount;
import com.avatarbending.entity.LiftedEarth;
import com.avatarbending.net.Payloads;
import com.avatarbending.registry.ModEntities;

/**
 * Earth's basic moves in the game (decision 139): which look belongs to which flag, entity, animation and server burst.
 * Everything is made of the real blocks of its ground ({@link Soils}); the colour of a burst is the state of the block it
 * came out of. The suit and the fists are drawn on the body by {@link StoneLayer}; what they are made of is kept here. The
 * loop sounds stay in {@code EarthClientFx}, Dust Veil's cloud is one of the clouds of {@link AirLooks}.
 */
final class EarthLooks {
	private EarthLooks() {
	}

	static void register() {
		Looks.entity(ModEntities.EARTH_BOULDER, new Stone());
		Looks.entity(ModEntities.EARTH_WAVE, new Surf());
		Looks.entity(ModEntities.LIFTED_EARTH, new Mass());
		Looks.worn(StoneLayer.ARMOR, 1, 2, 300, new Stones());
		Looks.worn(StoneLayer.FISTS, 1, 2, 300, new Stones());
		Looks.moving(StoneLayer.PUNCH, 1, 8, new Punches());

		FxPlayer.register("earth.rise", (level, fx, q) -> {
			Upheaval open = new Upheaval(1.5f * fx.scale(), 0.62f * fx.scale(), soil(level, fx), 40f);
			Looks.play(fx.dx() > 0f ? open.under(fx.dx()) : open, fx.x(), fx.y(), fx.z());
			Cinema.localShake(at(fx), 0.10f + 0.08f * fx.scale(), 6);
		});
		FxPlayer.register("earth.dust", (level, fx, q) -> Grit.dust(Looks.stage(), fx.x(), fx.y(), fx.z(), soil(level, fx).dust(), 6, 0.5f * fx.scale(), 0.07f, 0.02f, 0.18f + 0.10f * fx.scale(), 16));
		FxPlayer.register("earth.shatter", (level, fx, q) -> {
			Looks.play(new Boulder.Shatter(fx.scale() * 0.5f, soil(level, fx)), fx.x(), fx.y(), fx.z());
			Cinema.localShake(at(fx), 0.35f, 8);
		});
		// Stone Wall: the ground along it, its pillars, and the push
		FxPlayer.register("earth.wall", (level, fx, q) -> {
			Looks.play(new Wall.Sweep(fx.dx(), fx.dz(), fx.scale()), fx.x(), fx.y(), fx.z()); // scale: how wide it is
			Cinema.localShake(at(fx), 0.22f, 8);
		});
		FxPlayer.register("earth.column", EarthLooks::column);
		FxPlayer.register("earth.wall_push", (level, fx, q) -> {
			Wall.Column c = Looks.stage().find(Wall.Column.class, w -> w.standsAt(fx.x(), fx.y(), fx.z()));
			if (c != null) c.push(Math.round(fx.dx()), Math.round(fx.dz()));
		});
		// Rising Pillar, and the bridge
		FxPlayer.register("earth.pillar", (level, fx, q) -> {
			Block stone = EarthMaterial.of(fx.color()).getBlock();
			int x = Mth.floor(fx.x()), y = Mth.floor(fx.y() + 0.01), z = Mth.floor(fx.z());
			Looks.play(new Pillar(plain(level, fx), (dx, dy, dz) -> level.getBlockState(new BlockPos(x + dx, y + dy, z + dz)).is(stone)), x, y, z);
		});
		FxPlayer.register("earth.bridge", (level, fx, q) -> {
			Block stone = EarthMaterial.of(fx.color()).getBlock();
			int x = Mth.floor(fx.x()), y = Mth.floor(fx.y() + 0.01), z = Mth.floor(fx.z());
			float pace = Math.max(0.25f, BendingConfig.get().f("abilities.earth.rising_pillar.bridgeBlocksPerTick"));
			Looks.play(new Pillar.Bridge(fx.dx(), fx.dz(), fx.scale(), pace, fx.x(), fx.z(), plain(level, fx), (dx, dy, dz) -> level.getBlockState(new BlockPos(x + dx, y + dy, z + dz)).is(stone)), x, y, z);
		});
		// Earth Wave: the ground bursting open; the wave itself follows its mount
		FxPlayer.register("earth.wave_rise", (level, fx, q) -> Looks.play(new Upheaval(2f * fx.scale(), 0.64f * fx.scale(), soil(level, fx), 36f), fx.x(), fx.y(), fx.z()));
		// Earth Lift: the ring, the ground coming out of it, and the landing
		FxPlayer.register("earth.lift_mark", EarthLooks::mark);
		FxPlayer.register("earth.lift_rip", (level, fx, q) -> {
			Lift.Mark ring = ring(fx.x(), fx.y(), fx.z());
			if (ring != null) ring.done();
			double y = tree(fx.color()) ? fx.y() - 0.5 : fx.y() + 0.5;
			Looks.play(new Lift.Rip(fx.scale(), ground(level, fx)), fx.x(), y, fx.z());
			Cinema.localShake(at(fx), 0.25f + 0.05f * fx.scale(), 12);
		});
		// its middle came to lie at (x, y, z); its lowest blocks are dy below that
		FxPlayer.register("earth.lift_land", (level, fx, q) -> Looks.play(new Lift.Crash(fx.scale(), ground(level, fx)), fx.x(), fx.y() - 0.5 + fx.dy(), fx.z()));
		// what is worn
		FxPlayer.register("earth.chip", (level, fx, q) -> Looks.play(new Chips(stones(level, fx, 6), fx.scale(), fx.dx(), fx.dy(), fx.dz()), fx.x(), fx.y(), fx.z()));
		FxPlayer.register("earth.armor_off", (level, fx, q) -> Looks.play(new Chips.Shed(stones(level, fx, 2), 0.36f, 1.8f, 26, fx.scale() > 1.2f ? 1f : 0.35f), fx.x(), fx.y() + 0.05, fx.z()));
		FxPlayer.register("earth.fists_drop", EarthLooks::drop);
	}

	private static Vec3 at(Payloads.Fx fx) {
		return new Vec3(fx.x(), fx.y(), fx.z());
	}

	/** The ground a burst comes out of: the block it names, or what lies there. */
	private static Soil soil(ClientLevel level, Payloads.Fx fx) {
		return fx.color() > 0 ? Soils.under(level, fx.color(), fx.x(), fx.y() - 0.5, fx.z()) : Soils.at(level, fx.x(), fx.y(), fx.z());
	}

	/** One block all through: what a pillar and a bridge are made of. */
	private static Soil plain(ClientLevel level, Payloads.Fx fx) {
		return Soils.plain(level, EarthMaterial.of(fx.color()), BlockPos.containing(fx.x(), fx.y(), fx.z()));
	}

	/**
	 * Draws a body that a Rising Pillar is carrying up on the pillar's top: the server sets it a block higher every tick, and
	 * the picture of anyone else but the player themselves follows that a few ticks late, inside the stone.
	 */
	static void carry(LivingEntity e, LivingEntityRenderState state, float partial) {
		Pillar on = Looks.stage().find(Pillar.class, p -> p.carries(e.getX(), state.y, e.getZ(), e.getBbWidth()));
		if (on == null || state.y >= on.top(partial)) return;
		state.y = on.top(partial);
		BlockPos at = BlockPos.containing(state.x, state.y + 0.5, state.z);
		state.lightCoords = e.level().getBrightness(LightLayer.BLOCK, at) << 4 | e.level().getBrightness(LightLayer.SKY, at) << 20;
	}

	// ------------------------------------------------------------------ the wall

	/** One pillar of a Stone Wall: {@code dx} blocks from its middle, {@code dy} blocks high. */
	private static void column(ClientLevel level, Payloads.Fx fx, float q) {
		int x = Mth.floor(fx.x()), y = Mth.floor(fx.y() + 0.01), z = Mth.floor(fx.z());
		Looks.play(new Wall.Column(Math.round(fx.dy()), fx.dx(), soil(level, fx), (dx, dy, dz) -> level.getBlockState(new BlockPos(x + dx, y + dy, z + dz)).isSolid(), x * 31 + z * 17 & 0x7FFF),
				x + 0.5, y, z + 0.5);
	}

	// ------------------------------------------------------------------ Earth Lift

	private static boolean tree(int id) {
		BlockState state = EarthMaterial.of(id);
		return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES);
	}

	/** The soil of what is lifted: a tree brings the ground it stood in. */
	private static Soil ground(ClientLevel level, Payloads.Fx fx) {
		return tree(fx.color()) ? Soils.under(level, Blocks.GRASS_BLOCK.defaultBlockState(), BlockPos.containing(at(fx))) : soil(level, fx);
	}

	private static Lift.Mark ring(double x, double y, double z) {
		return Looks.stage().find(Lift.Mark.class, m -> m.life > 1e8f && Math.abs(m.y - y) < 4 && (m.x - x) * (m.x - x) + (m.z - z) * (m.z - z) < 36);
	}

	/** Sent every few ticks while the button is held: the ring is here now, this wide (a tree has none of its own). */
	private static void mark(ClientLevel level, Payloads.Fx fx, float q) {
		boolean tree = fx.scale() <= 0f;
		double y = tree ? fx.y() - 0.5 : fx.y() + 0.5;
		Lift.Mark ring = ring(fx.x(), y, fx.z());
		if (ring == null) {
			ring = new Lift.Mark(ground(level, fx));
			Looks.play(ring, fx.x(), y, fx.z());
		}
		ring.again(fx.x(), y, fx.z(), tree ? 1.2f : fx.scale());
	}

	/** The ground (or the tree) in the air, block for block. */
	private static final class Mass implements Looks.EntityLook<LiftedEarth> {
		private static final class Kept {
			List<int[]> blocks;
			Lift.Mass look;
			float hang, before;
		}

		private final Map<LiftedEarth, Kept> masses = new WeakHashMap<>();

		private Kept of(LiftedEarth e) {
			Kept k = masses.computeIfAbsent(e, x -> new Kept());
			List<int[]> blocks = e.blocks();
			if (k.blocks != blocks) {
				k.blocks = blocks;
				boolean tree = false;
				for (int[] b : blocks) tree |= tree(b[3]);
				ClientLevel level = (ClientLevel) e.level();
				BlockPos at = e.blockPosition();
				BlockState top = tree || blocks.isEmpty() ? Blocks.GRASS_BLOCK.defaultBlockState() : EarthMaterial.of(blocks.get(0)[3]);
				k.look = blocks.isEmpty() ? null : new Lift.Mass(blocks, e.radius(), Soils.faces(at), Soils.under(level, top, at), tree, e.getId() & 0x7FFF);
			}
			return k;
		}

		@Override
		public void draw(Paint p, LiftedEarth e, float x, float y, float z, float t, float partial) {
			Kept k = of(e);
			if (k.look == null) return;
			int state = e.state();
			// held, it heaves a little, as if it were a strain
			float heave = state == LiftedEarth.HELD ? 0.06f * (float) Math.sin((t + e.getId()) * 0.18f) : 0f;
			k.look.draw(p, x, y + heave, z, state == LiftedEarth.RISING ? 3 : state == LiftedEarth.HELD ? 1 : 2, Rand.lerp(k.before, k.hang, partial),
					state == LiftedEarth.FALLING ? (float) Math.max(0, e.yo - e.getY()) : 0f, t);
		}

		@Override
		public void tick(Stage s, LiftedEarth e) {
			Kept k = of(e);
			k.before = k.hang;
			k.hang = Rand.clamp01(k.hang + (e.state() == LiftedEarth.FALLING ? -0.12f : 0.05f));
			if (k.look != null && e.state() != LiftedEarth.FALLING) k.look.tick(s, e.getX(), e.getY(), e.getZ());
		}
	}

	// ------------------------------------------------------------------ Boulder Throw

	/** The great square stone: hanging before its bender, thrown, or let go and sinking back. */
	private static final class Stone implements Looks.EntityLook<EarthBoulder> {
		private static final class Kept {
			int id = -1;
			Soil soil;
			float flown, before;
			/** In its own bender's eyes: how near it hangs and how far down, so they can look over it. */
			float near = -1f, nearBefore, low, lowBefore;
		}

		private final Map<EarthBoulder, Kept> stones = new WeakHashMap<>();

		private Kept of(EarthBoulder e) {
			Kept k = stones.computeIfAbsent(e, x -> new Kept());
			if (k.soil == null || k.id != e.material()) {
				k.id = e.material();
				k.soil = Soils.under((ClientLevel) e.level(), k.id, e.getX(), e.getY(), e.getZ());
			}
			return k;
		}

		private static boolean flies(EarthBoulder e) {
			return e.state() == EarthBoulder.FLYING || e.state() == EarthBoulder.FALLING;
		}

		@Override
		public void draw(Paint p, EarthBoulder e, float x, float y, float z, float t, float partial) {
			Kept k = of(e);
			float h = e.size() * 0.5f * Boulder.seen(Rand.lerp(k.nearBefore, Math.max(0f, k.near), partial));
			y -= Rand.lerp(k.lowBefore, k.low, partial);
			int seed = e.getId() & 0x7FFF;
			Vec3 v = e.getDeltaMovement();
			if (flies(e) && v.lengthSqr() > 1e-4) Boulder.thrown(p, x, y, z, (float) v.x, (float) v.y, (float) v.z, h, k.soil, Rand.lerp(k.before, k.flown, partial), seed);
			else Boulder.held(p, x, y, z, h, k.soil, e.state() == EarthBoulder.RISING ? Rand.clamp01(t / 8f) : 1f, t, seed);
		}

		@Override
		public void tick(Stage s, EarthBoulder e) {
			Kept k = of(e);
			Vec3 v = e.getDeltaMovement();
			k.before = k.flown;
			if (flies(e)) k.flown += (float) v.length();
			duck(e, k);
			Boulder.tick(s, e.getX(), e.getY() - k.low, e.getZ(), v.x, v.y, v.z, e.size() * 0.5f * Boulder.seen(k.near), k.soil, flies(e));
		}

		/** Out of its own bender's sight line while it waits; thrown, it comes up to the line it really flies. */
		private static void duck(EarthBoulder e, Kept k) {
			float near = 0f, low = 0f;
			if (!flies(e) && e.ownerEntity() instanceof LivingEntity owner && Looks.eyes(owner)) {
				Vec3 to = e.position().subtract(owner.getEyePosition()), look = owner.getViewVector(1f);
				near = Boulder.near((float) to.length());
				if (near > 0f) {
					double floor = Looks.ground().floor(e.getX(), e.getY(), e.getZ());
					low = near * Boulder.duck((float) to.x, (float) to.y, (float) to.z, e.size() * 0.5f * Boulder.seen(near), (float) look.x, (float) look.y, (float) look.z,
							Double.isNaN(floor) ? e.size() : (float) (e.getY() - floor));
				}
			}
			if (k.near < 0f) {
				k.near = near;
				k.low = low;
			}
			k.nearBefore = k.near;
			k.lowBefore = k.low;
			// while it comes up it is held down at once, or it would rise past the crosshair first
			float ease = e.state() == EarthBoulder.RISING ? 0.9f : 0.42f;
			k.near += (near - k.near) * ease;
			k.low += (low - k.low) * ease;
		}
	}

	// ------------------------------------------------------------------ Earth Wave

	/** The wave of pillars under its rider: a look of its own that is steered every tick and settles when nobody does. */
	private static final class Surf implements Looks.EntityLook<EarthWaveMount> {
		private final Map<EarthWaveMount, Wave> waves = new WeakHashMap<>();

		@Override
		public void draw(Paint p, EarthWaveMount e, float x, float y, float z, float t, float partial) {
			// the wave stands in the world by itself
		}

		@Override
		public void tick(Stage s, EarthWaveMount e) {
			ClientLevel level = (ClientLevel) e.level();
			Wave wave = waves.get(e);
			if (wave == null || wave.life < 1e8f) {
				wave = new Wave((x, y, z) -> Soils.at(level, x, y, z));
				waves.put(e, wave);
				Looks.play(wave, e.getX(), e.getY(), e.getZ());
			}
			double vx = e.driftX(), vz = e.driftZ(), v = Math.sqrt(vx * vx + vz * vz), yaw = Math.toRadians(e.getYRot());
			boolean goes = v > 0.04;
			float dx = goes ? (float) (vx / v) : (float) -Math.sin(yaw), dz = goes ? (float) (vz / v) : (float) Math.cos(yaw);
			wave.steer(e.getX(), e.getY(), e.getZ(), dx, dz, (float) (v / Math.max(0.05, BendingConfig.get().d("abilities.earth.earth_wave.rideSpeed"))), e.height());
			Minecraft mc = Minecraft.getInstance();
			wave.own = mc.options.getCameraType().isFirstPerson() && mc.getCameraEntity() != null && mc.getCameraEntity().getVehicle() == e;
		}
	}

	// ------------------------------------------------------------------ stone on the body

	/** What a wearer's stones are made of, and how far the plates of the fists are out. */
	static final class Gear {
		final Soil soil;
		float guard, before;

		Gear(Soil soil) {
			this.soil = soil;
		}
	}

	/** A wearer's stones; made of the ground they stood on when they called them up. */
	static Gear gear(Worn w) {
		if (w.memory instanceof Gear had) return had;
		Gear g = new Gear(Soils.at((ClientLevel) w.entity.level(), w.entity.getX(), w.entity.getY(), w.entity.getZ()));
		w.memory = g;
		return g;
	}

	/** The stones of whoever wears any near a burst; the ground there when nobody does. */
	private static Soil stones(ClientLevel level, Payloads.Fx fx, double within) {
		Worn best = null;
		double least = within * within;
		for (Worn w : Looks.all()) {
			if (!(w.memory instanceof Gear)) continue;
			double d = w.entity.distanceToSqr(fx.x(), fx.y(), fx.z());
			if (d < least) {
				least = d;
				best = w;
			}
		}
		return best != null ? gear(best).soil : Soils.at(level, fx.x(), fx.y(), fx.z());
	}

	/** Stone Armor and Stone Fists: {@link StoneLayer} draws them, this only keeps them. */
	private static final class Stones implements Looks.WornLook {
		@Override
		public void draw(Paint p, Worn w) {
		}

		@Override
		public void tick(Stage s, Worn w) {
			Gear g = gear(w);
			g.before = g.guard;
			g.guard = Rand.clamp01(g.guard + (w.on && w.value == 2 ? 0.25f : -0.25f));
		}
	}

	/** Stone Fists let go: the stones fall off both hands ({@code color} says whose). */
	private static void drop(ClientLevel level, Payloads.Fx fx, float q) {
		Worn w = null;
		for (Worn k : Looks.all()) {
			if (k.entity.getId() == fx.color() && k.memory instanceof Gear && k.is(StoneLayer.FISTS)) w = k;
		}
		Soil soil = w != null ? gear(w).soil : Soils.at(level, fx.x(), fx.y(), fx.z());
		Entity e = level.getEntity(fx.color());
		for (int side = -1; side <= 1; side += 2) {
			Vec3 at;
			if (w != null && !w.self) at = w.cam.add(side < 0 ? w.right.x : w.left.x, side < 0 ? w.right.y : w.left.y, side < 0 ? w.right.z : w.left.z);
			else {
				double yaw = Math.toRadians(e == null ? 0 : e.getYRot());
				at = new Vec3(fx.x() + Math.cos(yaw) * 0.36 * side - Math.sin(yaw) * 0.35, fx.y() + 0.95, fx.z() + Math.sin(yaw) * 0.36 * side + Math.cos(yaw) * 0.35);
			}
			Looks.play(new Chips.Shed(soil, 0.15f, 0.35f, 8, 0.25f), at.x, at.y - 0.15, at.z);
		}
	}

	/**
	 * What the stone fists do to the air as they punch: the stroke each draws behind it, and the ring thrown off as the blow
	 * lands. In one's own view only a small ring where the fist points, for the fists fill it already.
	 */
	private static final class Punches implements Looks.WornLook {
		private static final class Hands {
			final Swish.Trail right = new Swish.Trail(), left = new Swish.Trail();
			/** How far the punch was a tick ago. */
			float before = 1e6f;
		}

		private static Hands hands(Worn w) {
			if (w.memory instanceof Hands had) return had;
			Hands h = new Hands();
			w.memory = h;
			return h;
		}

		@Override
		public void tick(Stage s, Worn w) {
			Hands h = hands(w);
			PoseLayer.Playing move = PoseLayer.playing(w.entity, StoneLayer.PUNCH, 1f);
			if (move == null) {
				h.before = 1e6f;
				return;
			}
			float hit = move.def().event("hit"), now = move.time(), before = h.before;
			h.before = now;
			if (now < hit || before >= hit) return;
			boolean left = move.def().id.endsWith("2");
			Vec3 look = w.entity.getLookAngle();
			if (w.self) {
				Looks.play(new Fists.Blow((float) look.x, (float) look.y, (float) look.z, 0.55f), w.cam.x + w.eye.x + look.x * 1.5, w.cam.y + w.eye.y + look.y * 1.5, w.cam.z + w.eye.z + look.z * 1.5);
				return;
			}
			// the way the fist has just come
			Path line = (left ? h.left : h.right).line(w.cam.x, w.cam.y, w.cam.z, w.t);
			float dx = (float) look.x, dy = (float) look.y, dz = (float) look.z;
			if (line != null && line.length() > 0.25f) {
				int e = line.size - 1, b = Math.max(0, e - 6);
				float x = line.x[e] - line.x[b], y = line.y[e] - line.y[b], z = line.z[e] - line.z[b], l = (float) Math.sqrt(x * x + y * y + z * z);
				if (l > 0.08f) {
					dx = dx * 0.5f + x / l;
					dy = dy * 0.5f + y / l;
					dz = dz * 0.5f + z / l;
				}
			}
			float l = Math.max(1e-3f, (float) Math.sqrt(dx * dx + dy * dy + dz * dz));
			Vector3f fist = left ? w.left : w.right;
			Looks.play(new Fists.Blow(dx / l, dy / l, dz / l, w.height / 1.8f), w.cam.x + fist.x + dx / l * 0.3, w.cam.y + fist.y + dy / l * 0.3, w.cam.z + fist.z + dz / l * 0.3);
		}

		@Override
		public void draw(Paint p, Worn w) {
			if (w.self) return;
			Hands h = hands(w);
			if (w.on) {
				h.right.add(w.cam.x + w.right.x, w.cam.y + w.right.y, w.cam.z + w.right.z, w.t);
				h.left.add(w.cam.x + w.left.x, w.cam.y + w.left.y, w.cam.z + w.left.z, w.t);
			}
			float wide = 0.17f * w.height / 1.8f, life = w.on ? 1f : w.grow;
			stroke(p, h.right.line(w.cam.x, w.cam.y, w.cam.z, w.t), wide, life, w.seed);
			stroke(p, h.left.line(w.cam.x, w.cam.y, w.cam.z, w.t), wide, life, w.seed + 1);
		}

		private static void stroke(Paint p, Path line, float wide, float life, int seed) {
			// the guard's slow bob leaves nothing
			if (line != null) Grit.leaf(p, line, wide, life * Rand.smooth(0.45f, 1.3f, line.length()), seed);
		}
	}
}
