package com.avatarbending.ability.koizilla;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.bender.Bender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.net.Fx;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.TempBlocks;

/**
 * The Koizilla's fourth move (decision 126): massive spikes of ice out of the ground where the player looks. The giant
 * thrusts a hand at the spot ({@code castTicks}); then {@code count} spikes burst out one after another around it,
 * each a cone of real ice blocks 20 to 36 long, leaning any way it likes (up to {@code maxTilt} from upright), growing
 * from its foot to its point in {@code growTicks}. Whoever a spike grows into is hurt badly, once, and thrown the
 * way it points. The ice is temporary ({@link TempBlocks}: it only ever stands in air, plants or water): it crumbles
 * after {@code lingerTicks}, and at once if the form ends. Ten seconds' cooldown.
 */
final class KoizillaIceSpikes extends ActiveAbility {
	/** A block of a spike and how far along the spike it lies. */
	private record Piece(BlockPos pos, float along, BlockState state) {
	}

	private static final class Spike {
		Vec3 base, dir;
		double length, radius;
		int startAge;
		final List<Piece> pieces = new ArrayList<>();
		int next;
	}

	private KoizillaEntity body;
	private Vec3 aim = Vec3.ZERO;
	private boolean cast;
	private final List<Spike> spikes = new ArrayList<>();
	private final List<BlockPos> placed = new ArrayList<>();
	private final Set<UUID> struck = new HashSet<>();
	private int crumbled;
	private int doneAt = -1;

	KoizillaIceSpikes(Bender bender) {
		super(bender, Abilities.KOI_SPIKES);
	}

	@Override
	protected void onStart() {
		body = Koizilla.body(entity());
		if (body == null) {
			finish(EndReason.INTERRUPTED);
			return;
		}
		ConfigTree.Section c = cfg();
		LivingEntity e = entity();
		Vec3 eye = e.getEyePosition();
		Vec3 end = eye.add(e.getLookAngle().scale(c.d("range")));
		HitResult hit = level().clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, e));
		aim = ground(hit.getType() == HitResult.Type.MISS ? end : hit.getLocation().add(0, 1, 0), 256);
		body.act(KoizillaEntity.SPIKES, KoizillaEntity.RIGHT, aim);
		BendingSounds.play(e, "koizilla.spikes_cast", 2f);
		startCooldown();
	}

	/** The ground (or the water's surface) under a point. */
	private Vec3 ground(Vec3 at, int depth) {
		// (a clip needs an entity in 26.3: none at all throws)
		HitResult hit = level().clip(new ClipContext(at, at.add(0, -depth, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, entity()));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	@Override
	protected void onTick() {
		ConfigTree.Section c = cfg();
		if (!cast) {
			if (age < c.i("castTicks")) return;
			cast = true;
			plan(c);
			BendingSounds.play(level(), aim, "koizilla.spikes", 4f);
			Cinematics.shake(level(), aim, c.d("spread") * 8, 0.8f, c.i("growTicks") + 14);
			fired(true);
			return;
		}
		if (doneAt < 0) {
			if (grow(c)) doneAt = age;
			return;
		}
		// the ice stands a while, then crumbles from the points down
		if (age < doneAt + c.i("lingerTicks")) return;
		ServerLevel level = level();
		int perTick = Math.max(40, placed.size() / Math.max(1, c.i("crumbleTicks")));
		for (int k = 0; k < perTick && crumbled < placed.size(); k++, crumbled++) {
			TempBlocks.remove(level, placed.get(placed.size() - 1 - crumbled), crumbled % 9 == 0);
		}
		if (crumbled >= placed.size()) {
			placed.clear();
			finish(EndReason.FINISHED);
		}
	}

	/** Decides where the spikes stand, which way each leans and which blocks each is made of. */
	private void plan(ConfigTree.Section c) {
		RandomSource rnd = level().getRandom();
		int count = c.i("count");
		double spread = c.d("spread");
		Vec3 flat = lookFlat();
		for (int i = 0; i < count; i++) {
			Spike s = new Spike();
			Vec3 foot = aim;
			double tilt, turn;
			if (i == 0) {
				// the first one bursts out at the very spot, leaning away from the giant
				tilt = Math.toRadians(c.d("maxTilt") * 0.3);
				turn = Math.atan2(flat.z, flat.x);
			} else {
				double a = rnd.nextDouble() * Math.PI * 2, d = spread * (0.35 + 0.65 * Math.sqrt(rnd.nextDouble()));
				foot = ground(aim.add(Math.cos(a) * d, 24, Math.sin(a) * d), 64);
				tilt = Math.toRadians(c.d("maxTilt") * rnd.nextDouble());
				// mostly leaning outwards from the middle, but any way is possible
				turn = a + (rnd.nextDouble() - 0.5) * Math.PI * 1.4;
			}
			s.dir = new Vec3(Math.sin(tilt) * Math.cos(turn), Math.cos(tilt), Math.sin(tilt) * Math.sin(turn));
			s.length = Mth.lerp(rnd.nextDouble(), c.d("minLength"), c.d("maxLength")) * (i == 0 ? 1.15 : 1);
			s.radius = c.d("baseRadius") * (0.75 + rnd.nextDouble() * 0.5) * (i == 0 ? 1.2 : 1);
			// rooted a little under the surface, so no gap shows at its foot on a slope
			s.base = foot.subtract(s.dir.scale(2.5));
			s.startAge = age + i * c.i("stagger");
			build(s);
			spikes.add(s);
			if (!harmless()) Fx.send(level(), "koizilla.spike_burst", foot, s.dir, (float) s.radius, 0);
		}
	}

	/** The blocks of a spike: a cone round its line, blue ice at its heart, packed ice outside, clear ice at the point. */
	private static void build(Spike s) {
		Vec3 tip = s.base.add(s.dir.scale(s.length));
		AABB box = new AABB(s.base, tip).inflate(s.radius + 1);
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (int x = Mth.floor(box.minX); x <= Mth.floor(box.maxX); x++) {
			for (int y = Mth.floor(box.minY); y <= Mth.floor(box.maxY); y++) {
				for (int z = Mth.floor(box.minZ); z <= Mth.floor(box.maxZ); z++) {
					double rx = x + 0.5 - s.base.x, ry = y + 0.5 - s.base.y, rz = z + 0.5 - s.base.z;
					double along = rx * s.dir.x + ry * s.dir.y + rz * s.dir.z;
					if (along < 0 || along > s.length) continue;
					double px = rx - s.dir.x * along, py = ry - s.dir.y * along, pz = rz - s.dir.z * along;
					double off = Math.sqrt(px * px + py * py + pz * pz);
					double thick = s.radius * Math.pow(1 - along / s.length, 0.85) + 0.35;
					if (off > thick) continue;
					BlockState state = along > s.length * 0.86 ? Blocks.ICE.defaultBlockState()
							: off < thick * 0.5 ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
					s.pieces.add(new Piece(new BlockPos(x, y, z), (float) along, state));
				}
			}
		}
		s.pieces.sort((a, b) -> Float.compare(a.along, b.along));
	}

	/** One tick of growing: every spike places the blocks its point has passed and strikes who it reaches. True when all are grown. */
	private boolean grow(ConfigTree.Section c) {
		ServerLevel level = level();
		boolean done = true;
		int growTicks = Math.max(1, c.i("growTicks"));
		for (Spike s : spikes) {
			if (age < s.startAge) {
				done = false;
				continue;
			}
			// fast out of the ground, slowing as it reaches its length
			double t = Math.min(1.0, (age - s.startAge + 1) / (double) growTicks);
			double reached = s.length * (1 - (1 - t) * (1 - t));
			if (!harmless()) {
				while (s.next < s.pieces.size() && s.pieces.get(s.next).along <= reached) {
					Piece piece = s.pieces.get(s.next++);
					if (TempBlocks.place(level, piece.pos, piece.state)) placed.add(piece.pos);
				}
				strike(level, s, reached, c);
			} else {
				s.next = s.pieces.size();
			}
			if (t < 1 || s.next < s.pieces.size()) done = false;
		}
		return done;
	}

	/** Whoever the growing spike reaches is hurt once (however many spikes reach them) and thrown along it. */
	private void strike(ServerLevel level, Spike s, double reached, ConfigTree.Section c) {
		LivingEntity me = entity();
		Vec3 tip = s.base.add(s.dir.scale(reached));
		double reach = s.radius + c.d("hitRadius");
		for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(s.base, tip).inflate(reach), e -> Koizilla.target(me, e))) {
			if (struck.contains(e.getUUID())) continue;
			Vec3 rel = e.getBoundingBox().getCenter().subtract(s.base);
			double along = Mth.clamp(rel.dot(s.dir), 0, reached);
			double thick = s.radius * Math.pow(1 - along / s.length, 0.85) + c.d("hitRadius");
			if (Math.sqrt(e.getBoundingBox().distanceToSqr(s.base.add(s.dir.scale(along)))) > thick) continue;
			struck.add(e.getUUID());
			BendingDamage.pierce(bender, e, def, BendingDamage.Kind.ICE, c.f("damage"));
			Vec3 flat = new Vec3(s.dir.x, 0, s.dir.z);
			flat = flat.lengthSqr() < 1e-4 ? lookFlat() : flat.normalize();
			BendingDamage.knockback(bender, e, flat, c.d("knockback"), c.d("lift") * Math.max(0.3, s.dir.y));
			BendingSounds.play(e, "koizilla.spike_hit", 1.4f);
		}
	}

	@Override
	protected void onEnd(EndReason reason) {
		ServerLevel level = level();
		for (int i = crumbled; i < placed.size(); i++) TempBlocks.remove(level, placed.get(placed.size() - 1 - i), i % 12 == 0);
		placed.clear();
		spikes.clear();
	}
}
