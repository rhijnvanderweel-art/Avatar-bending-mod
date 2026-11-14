package com.avatarbending.ability.koizilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;

/**
 * The Koizilla's spikes of ice once they are cast (decision 127). The move itself is over the moment the giant's hand
 * comes up ({@link KoizillaIceSpikes}), so it can be cast again half a second later; the ice lives on here: it grows,
 * strikes whoever it grows into, stands a while and crumbles.
 *
 * <p>Each cast is a handful of crystal clusters: a main spike, a six-sided crystal tapering to a point and leaning its
 * own way, with smaller crystals bursting out round its foot, all of real blocks (blue ice at the heart, packed ice
 * round it: neither melts, so nothing is left behind), and the ground round them frosted with snow. A line of frost
 * runs through the ground from the giant to the spot first. The ice is temporary ({@link TempBlocks}: it only ever
 * stands in air, plants or water). To keep a giant casting twice a second from burying the world in ice, all of it
 * together is held under {@code maxBlocks}: past that, the oldest casts crumble early.
 */
public final class IceSpikes {
	private static final String CFG = "abilities.koizilla.ice_spikes";

	/** A block of a spike and how far along the spike it lies. */
	private record Piece(BlockPos pos, float along, BlockState state) {
	}

	private static final class Spike {
		Vec3 base, dir;
		double length, radius, turn;
		int startAge;
		final List<Piece> pieces = new ArrayList<>();
		int next;
		boolean main;
	}

	private static final class Cast {
		final ServerLevel level;
		final Bender bender;
		final AbilityDef def;
		final UUID owner;
		final boolean harmless;
		final List<Spike> spikes = new ArrayList<>();
		final List<BlockPos> placed = new ArrayList<>();
		final Set<UUID> struck = new HashSet<>();
		int age;
		int grownAt = -1;
		int crumbled;
		boolean early;

		Cast(ServerLevel level, Bender bender, AbilityDef def, boolean harmless) {
			this.level = level;
			this.bender = bender;
			this.def = def;
			this.owner = bender.entity().getUUID();
			this.harmless = harmless;
		}
	}

	private static final List<Cast> CASTS = new ArrayList<>();

	private IceSpikes() {
	}

	/** The ground (or the water's surface) under a point. */
	private static Vec3 ground(ServerLevel level, LivingEntity by, Vec3 at, int depth) {
		HitResult hit = level.clip(new ClipContext(at, at.add(0, -depth, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, by));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	/** Casts the spikes round {@code aim}, the frost running there from {@code from} along the ground. */
	public static void cast(ServerLevel level, Bender b, AbilityDef def, boolean harmless, Vec3 from, Vec3 aim, Vec3 flat) {
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		Cast cast = new Cast(level, b, def, harmless);
		RandomSource rnd = level.getRandom();
		LivingEntity by = b.entity();
		// the frost runs through the ground first, a burst every few blocks, reaching the spot as the ice bursts out
		Vec3 run = aim.subtract(from);
		double len = Math.sqrt(run.x * run.x + run.z * run.z);
		int steps = Math.max(1, (int) (len / Math.max(2.0, c.d("frostLineStep"))));
		int lead = Math.max(1, c.i("frostLineTicks"));
		for (int i = 1; i <= steps; i++) {
			double f = i / (double) steps;
			Vec3 p = ground(level, by, from.add(run.scale(f)).add(0, 24, 0), 64);
			int delay = (int) Math.round(f * lead);
			Scheduler.later(delay, () -> Koizilla.far(level, "koizilla.frost_line", p, flat, 1f, 0));
		}
		int count = c.i("count");
		double spread = c.d("spread");
		for (int i = 0; i < count; i++) {
			Spike s = new Spike();
			s.main = true;
			Vec3 foot = aim;
			double tilt, turn;
			if (i == 0) {
				// the first one bursts out at the very spot, leaning away from the giant
				tilt = Math.toRadians(c.d("maxTilt") * 0.3);
				turn = Math.atan2(flat.z, flat.x);
			} else {
				double a = rnd.nextDouble() * Math.PI * 2, d = spread * (0.35 + 0.65 * Math.sqrt(rnd.nextDouble()));
				foot = ground(level, by, aim.add(Math.cos(a) * d, 24, Math.sin(a) * d), 64);
				tilt = Math.toRadians(c.d("maxTilt") * rnd.nextDouble());
				// mostly leaning outwards from the middle, but any way is possible
				turn = a + (rnd.nextDouble() - 0.5) * Math.PI * 1.4;
			}
			s.dir = new Vec3(Math.sin(tilt) * Math.cos(turn), Math.cos(tilt), Math.sin(tilt) * Math.sin(turn));
			s.length = Mth.lerp(rnd.nextDouble(), c.d("minLength"), c.d("maxLength")) * (i == 0 ? 1.15 : 1);
			s.radius = c.d("baseRadius") * (0.75 + rnd.nextDouble() * 0.5) * (i == 0 ? 1.2 : 1);
			s.turn = rnd.nextDouble() * Math.PI;
			// rooted a little under the surface, so no gap shows at its foot on a slope
			s.base = foot.subtract(s.dir.scale(2.5));
			s.startAge = lead + i * c.i("stagger");
			build(s, rnd);
			cast.spikes.add(s);
			// smaller crystals bursting out round its foot, leaning further out
			int sats = c.i("satellites");
			for (int j = 0; j < sats; j++) {
				Spike t = new Spike();
				double a = turn + (j + rnd.nextDouble() * 0.6) * Math.PI * 2 / Math.max(1, sats);
				Vec3 at = ground(level, by, foot.add(Math.cos(a) * s.radius * 1.1, 12, Math.sin(a) * s.radius * 1.1), 30);
				double ttilt = tilt * 0.5 + Math.toRadians(25 + 30 * rnd.nextDouble());
				t.dir = new Vec3(Math.sin(ttilt) * Math.cos(a), Math.cos(ttilt), Math.sin(ttilt) * Math.sin(a));
				t.length = s.length * (0.3 + 0.25 * rnd.nextDouble());
				t.radius = s.radius * (0.4 + 0.2 * rnd.nextDouble());
				t.turn = rnd.nextDouble() * Math.PI;
				t.base = at.subtract(t.dir.scale(1.5));
				t.startAge = s.startAge + 1 + rnd.nextInt(3);
				build(t, rnd);
				cast.spikes.add(t);
			}
			if (!harmless) Scheduler.later(s.startAge, () -> burst(level, s));
			if (!harmless) frost(level, cast, by, foot, s.radius * c.d("frostRadius"), c.d("frostChance"), rnd);
		}
		CASTS.add(cast);
		budget(c);
	}

	private static void burst(ServerLevel level, Spike s) {
		Vec3 foot = s.base.add(s.dir.scale(2.5));
		Fx.send(level, "koizilla.spike_burst", foot, s.dir, (float) s.radius, 0);
		BendingSounds.play(level, foot, "koizilla.spike_grow", 1.6f);
	}

	/**
	 * The blocks of a crystal: a six-sided spike round its line, turned its own way, tapering to a point; blue ice at
	 * its heart, packed ice round it (neither melts, so nothing is ever left behind as water).
	 */
	private static void build(Spike s, RandomSource rnd) {
		Vec3 tip = s.base.add(s.dir.scale(s.length));
		AABB box = new AABB(s.base, tip).inflate(s.radius + 1);
		// two axes across the spike, to measure the angle round it
		Vec3 ax = s.dir.cross(new Vec3(0, 0, 1));
		if (ax.lengthSqr() < 1e-4) ax = s.dir.cross(new Vec3(1, 0, 0));
		ax = ax.normalize();
		Vec3 ay = s.dir.cross(ax).normalize();
		double sector = Math.PI / 3;
		double[] facet = new double[6];
		for (int k = 0; k < 6; k++) facet[k] = 0.85 + 0.25 * rnd.nextDouble();
		for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
			for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					double rx = x + 0.5 - s.base.x, ry = y + 0.5 - s.base.y, rz = z + 0.5 - s.base.z;
					double along = rx * s.dir.x + ry * s.dir.y + rz * s.dir.z;
					if (along < 0 || along > s.length) continue;
					double px = rx - s.dir.x * along, py = ry - s.dir.y * along, pz = rz - s.dir.z * along;
					double u = px * ax.x + py * ax.y + pz * ax.z, v = px * ay.x + py * ay.y + pz * ay.z;
					double r = Math.sqrt(u * u + v * v);
					double ang = Math.atan2(v, u) + s.turn;
					int face = Math.floorMod((int) Math.floor(ang / sector), 6);
					double local = ang - Math.floor(ang / sector) * sector - sector / 2;
					// the distance to a flat face of the hexagon at this angle, each face a little in or out
					double hex = Math.cos(sector / 2) / Math.cos(local) * facet[face];
					double taper = Math.pow(1 - along / s.length, 0.9);
					double thick = (s.radius * hex) * taper + 0.35;
					if (r > thick) continue;
					BlockState state = r < thick * 0.5 && along < s.length * 0.8 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
					s.pieces.add(new Piece(new BlockPos(x, y, z), (float) along, state));
				}
			}
		}
		s.pieces.sort((a, b) -> Float.compare(a.along, b.along));
	}

	/** Snow frosting the ground round a spike's foot (only on top of solid ground, only in air). */
	private static void frost(ServerLevel level, Cast cast, LivingEntity by, Vec3 foot, double radius, double chance, RandomSource rnd) {
		int r = (int) Math.ceil(radius);
		BlockPos centre = BlockPos.containing(foot);
		for (int dx = -r; dx <= r; dx++) {
			for (int dz = -r; dz <= r; dz++) {
				double d = Math.sqrt(dx * dx + dz * dz);
				if (d > radius || rnd.nextDouble() > chance * (1 - 0.5 * d / radius)) continue;
				// find the top of the ground near the foot's height
				BlockPos p = centre.offset(dx, 3, dz);
				for (int k = 0; k < 7; k++, p = p.below()) {
					BlockState below = level.getBlockState(p.below());
					if (!below.isCollisionShapeFullBlock(level, p.below())) continue;
					if (!level.getBlockState(p).isAir()) break;
					int layers = d < radius * 0.5 ? 2 + rnd.nextInt(2) : 1;
					if (TempBlocks.place(level, p, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers))) cast.placed.add(p);
					break;
				}
			}
		}
	}

	/** Every server tick: grow, strike, stand, crumble. */
	public static void tick(MinecraftServer server) {
		if (CASTS.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		for (Cast cast : new ArrayList<>(CASTS)) {
			cast.age++;
			if (cast.grownAt < 0) {
				if (grow(cast, c)) cast.grownAt = cast.age;
				continue;
			}
			if (!cast.early && cast.age < cast.grownAt + c.i("lingerTicks")) continue;
			// the ice crumbles from the points down
			int perTick = Math.max(60, cast.placed.size() / Math.max(1, c.i("crumbleTicks")));
			for (int k = 0; k < perTick && cast.crumbled < cast.placed.size(); k++, cast.crumbled++) {
				TempBlocks.remove(cast.level, cast.placed.get(cast.placed.size() - 1 - cast.crumbled), cast.crumbled % 9 == 0);
			}
			if (cast.crumbled >= cast.placed.size()) CASTS.remove(cast);
		}
	}

	/** One tick of growing: every spike places the blocks its point has passed and strikes who it reaches. True when all are grown. */
	private static boolean grow(Cast cast, ConfigTree.Section c) {
		boolean done = true;
		int growTicks = Math.max(1, c.i("growTicks"));
		for (Spike s : cast.spikes) {
			if (cast.age < s.startAge) {
				done = false;
				continue;
			}
			// fast out of the ground, slowing as it reaches its length
			double t = Math.min(1.0, (cast.age - s.startAge + 1) / (double) growTicks);
			double reached = s.length * (1 - (1 - t) * (1 - t));
			if (!cast.harmless) {
				while (s.next < s.pieces.size() && s.pieces.get(s.next).along <= reached) {
					Piece piece = s.pieces.get(s.next++);
					if (TempBlocks.place(cast.level, piece.pos, piece.state)) cast.placed.add(piece.pos);
				}
				strike(cast, s, reached, c);
			} else {
				s.next = s.pieces.size();
			}
			if (t < 1 || s.next < s.pieces.size()) done = false;
		}
		return done;
	}

	/** Whoever a growing spike reaches is hurt once (however many spikes reach them), thrown along it and slowed by the cold. */
	private static void strike(Cast cast, Spike s, double reached, ConfigTree.Section c) {
		LivingEntity me = cast.bender.entity();
		Vec3 tip = s.base.add(s.dir.scale(reached));
		double reach = s.radius + c.d("hitRadius");
		for (LivingEntity e : cast.level.getEntitiesOfClass(LivingEntity.class, new AABB(s.base, tip).inflate(reach), e -> Koizilla.target(me, e))) {
			if (cast.struck.contains(e.getUUID())) continue;
			Vec3 rel = e.getBoundingBox().getCenter().subtract(s.base);
			double along = Mth.clamp(rel.dot(s.dir), 0, reached);
			double thick = s.radius * Math.pow(1 - along / s.length, 0.9) + c.d("hitRadius");
			if (Math.sqrt(e.getBoundingBox().distanceToSqr(s.base.add(s.dir.scale(along)))) > thick) continue;
			cast.struck.add(e.getUUID());
			float damage = c.f("damage") * (s.main ? 1f : c.f("satelliteDamage"));
			BendingDamage.pierce(cast.bender, e, cast.def, BendingDamage.Kind.ICE, damage);
			Vec3 flat = new Vec3(s.dir.x, 0, s.dir.z);
			flat = flat.lengthSqr() < 1e-4 ? e.position().subtract(me.position()).multiply(1, 0, 1).normalize() : flat.normalize();
			BendingDamage.knockback(cast.bender, e, flat, c.d("knockback"), c.d("lift") * Math.max(0.3, s.dir.y));
			if (!Koizilla.unstoppable(e)) e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, c.i("slowTicks"), 1));
			BendingSounds.play(e, "koizilla.spike_hit", 1.4f);
			Fx.send(cast.level, "koizilla.spike_shatter", e.getBoundingBox().getCenter(), s.dir, 1f, 0);
		}
	}

	/** Past the block budget the oldest casts start to crumble at once. */
	private static void budget(ConfigTree.Section c) {
		int total = 0;
		for (Cast cast : CASTS) total += cast.placed.size() + estimate(cast);
		int max = c.i("maxBlocks");
		for (Cast cast : CASTS) {
			if (total <= max) break;
			if (cast.early) continue;
			cast.early = true;
			if (cast.grownAt < 0) cast.grownAt = cast.age;
			total -= cast.placed.size() + estimate(cast);
		}
	}

	/** Blocks a cast will still place. */
	private static int estimate(Cast cast) {
		int n = 0;
		for (Spike s : cast.spikes) n += s.pieces.size() - s.next;
		return n;
	}

	/** The form ended (or its maker left): every spike of theirs crumbles now. */
	public static void endOf(UUID owner) {
		for (Cast cast : new ArrayList<>(CASTS)) {
			if (!cast.owner.equals(owner)) continue;
			for (int i = cast.crumbled; i < cast.placed.size(); i++) {
				TempBlocks.remove(cast.level, cast.placed.get(cast.placed.size() - 1 - i), i % 12 == 0);
			}
			CASTS.remove(cast);
		}
	}

	/** The server stops: every spike goes (TempBlocks puts back what is left anyway). */
	public static void clear() {
		for (Cast cast : CASTS) {
			for (int i = cast.crumbled; i < cast.placed.size(); i++) TempBlocks.remove(cast.level, cast.placed.get(cast.placed.size() - 1 - i), false);
		}
		CASTS.clear();
	}

	/** How many casts are standing (the CI test). */
	public static int count() {
		return CASTS.size();
	}

	/** Shakes the ground where a cast happened (big casts are felt far away). */
	static void shake(ServerLevel level, Vec3 at, ConfigTree.Section c) {
		Cinematics.shake(level, at, c.d("spread") * 8, 0.8f, c.i("growTicks") + 14);
	}
}
