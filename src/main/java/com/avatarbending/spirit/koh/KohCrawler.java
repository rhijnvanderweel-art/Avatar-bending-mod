package com.avatarbending.spirit.koh;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * How Koh gets about (decision 129): he crawls on anything in his cave, the floor, the walls and the ceiling, the way a
 * centipede does, and he is never inside a block.
 *
 * <p>He clings to one surface at a time ({@link Koh#surface()}: the way its face looks, {@code UP} for the floor,
 * {@code DOWN} for the ceiling, a side for a wall). Each step goes along that surface towards where he wants to be; a
 * wall in his way becomes the surface he climbs, and at the edge of a surface he wraps round onto the next one (up the
 * wall and over its top, along the ceiling and down). Where no surface holds him he drops. Further than a crawl, he
 * leaps: a fast arc from one surface to another ({@link #leap}). Every place he moves to is first checked to be free,
 * and {@link #spotNear} finds the nearest free place on any surface round a point (his blinks use it, so a blink into a
 * wall puts him on the wall instead).
 *
 * <p>{@link #spotInView} finds a place on a surface in front of someone's eyes that they can see: Koh keeps himself
 * there, in their sight, most of the time (the owner's wish), unless the cave gives him nowhere.
 */
final class KohCrawler {
	/** A place he can cling: where he stands (his entity position) and the surface he holds on to. */
	record Spot(Vec3 pos, Direction normal) {
	}

	private final Koh koh;
	/** The way he heads, turned a little each step (decision 130: a crawl that snapped round every tick looked like a glitch). */
	private Vec3 heading;
	/** Ticks since he last changed surfaces: he does not flip from floor to wall and back again tick after tick. */
	private int sinceSurfaceChange = 100;
	// a leap in progress
	private Spot leapTo;
	private Vec3 leapFrom;
	private int leapTicks, leapAge;
	private double fallSpeed;

	KohCrawler(Koh koh) {
		this.koh = koh;
	}

	boolean leaping() {
		return leapTo != null;
	}

	/** The box he crawls in, its feet at {@code pos} ({@link Koh#CRAWL_WIDTH} by {@link Koh#CRAWL_HEIGHT}). */
	private static AABB box(Vec3 pos) {
		double w = Koh.CRAWL_WIDTH * 0.5;
		return new AABB(pos.x - w, pos.y, pos.z - w, pos.x + w, pos.y + Koh.CRAWL_HEIGHT, pos.z + w);
	}

	/** True if he fits at {@code pos}: no block in his box. */
	boolean fits(ServerLevel level, Vec3 pos) {
		return level.noCollision(koh, box(pos));
	}

	/** True if a surface holds him at {@code pos}: something solid right under him on that side. */
	boolean held(ServerLevel level, Vec3 pos, Direction normal) {
		Vec3 n = unit(normal);
		AABB touch = box(pos).move(n.scale(-0.35));
		return !level.noCollision(koh, touch);
	}

	static Vec3 unit(Direction d) {
		return new Vec3(d.getStepX(), d.getStepY(), d.getStepZ());
	}

	/** The axis direction nearest to {@code v}. */
	static Direction nearest(Vec3 v) {
		double ax = Math.abs(v.x), ay = Math.abs(v.y), az = Math.abs(v.z);
		if (ay >= ax && ay >= az) return v.y >= 0 ? Direction.UP : Direction.DOWN;
		if (ax >= az) return v.x >= 0 ? Direction.EAST : Direction.WEST;
		return v.z >= 0 ? Direction.SOUTH : Direction.NORTH;
	}

	/**
	 * One step towards {@code goal}, at most {@code speed} blocks, along the surface he holds (see the class comment).
	 * Returns how far he really moved.
	 */
	double crawl(ServerLevel level, Vec3 goal, double speed) {
		if (leapTo != null) return leapTick(level);
		sinceSurfaceChange++;
		Direction n = koh.surface();
		Vec3 pos = koh.position();
		// inside the stone (blocks placed on him, a reload): out onto the nearest free spot first, or no step of his could
		// ever fit and he would only turn from surface to surface where he is (decision 130)
		if (!fits(level, pos)) {
			Spot free = spotNear(level, pos, 5);
			if (free != null) place(free);
			return 0;
		}
		if (!held(level, pos, n)) return fall(level);
		fallSpeed = 0;
		Vec3 nv = unit(n);
		Vec3 to = goal.subtract(pos);
		Vec3 plane = to.subtract(nv.scale(to.dot(nv)));
		double len = plane.length();
		if (len < 0.05) return 0;
		Vec3 want = plane.scale(1 / len);
		// he turns towards his way a little each step (his heading kept in the plane of the surface he holds)
		Vec3 h = heading == null ? want : heading.subtract(nv.scale(heading.dot(nv)));
		Vec3 dir = h.lengthSqr() < 0.25 ? want : h.normalize().scale(0.6).add(want.scale(0.4));
		dir = dir.lengthSqr() < 1e-6 ? want : dir.normalize();
		heading = dir;
		double step = Math.min(speed, len);
		Vec3 next = pos.add(dir.scale(step));
		if (fits(level, next)) {
			if (held(level, next, n)) {
				move(next, dir, n);
				return step;
			}
			// the surface ends here: round its edge onto the next face (over the top of a wall, down off the ceiling...)
			Direction wrap = nearest(dir);
			Vec3 around = next.subtract(nv.scale(0.9)).add(dir.scale(0.4));
			if (wrap != n && wrap != n.getOpposite() && fits(level, around) && held(level, around, wrap)) {
				koh.setSurface(wrap);
				sinceSurfaceChange = 0;
				heading = null;
				move(around, dir, wrap);
				return step;
			}
			// the floor stepping down
			if (n == Direction.UP) {
				for (double down = 0.5; down <= 2.0; down += 0.5) {
					Vec3 lower = next.add(0, -down, 0);
					if (!fits(level, lower)) break;
					if (held(level, lower, Direction.UP)) {
						move(lower, dir, n);
						return step;
					}
				}
			}
			// nothing holds him past it: he stays at the edge
			return 0;
		}
		// something in the way: a step up on the floor, a step round it to either side, otherwise (and not just after
		// another change) its face is the surface he climbs
		if (n == Direction.UP) {
			for (double up = 0.5; up <= 1.5; up += 0.5) {
				Vec3 higher = next.add(0, up, 0);
				if (fits(level, higher) && held(level, higher, Direction.UP)) {
					move(higher, dir, n);
					return step;
				}
			}
		}
		for (double turn : SIDESTEPS) {
			Vec3 aside = turn(dir, nv, turn);
			Vec3 alt = pos.add(aside.scale(step));
			if (fits(level, alt) && held(level, alt, n)) {
				heading = aside;
				move(alt, aside, n);
				return step;
			}
		}
		if (sinceSurfaceChange < 10) return 0;
		Direction climb = nearest(dir.scale(-1));
		if (climb != n && climb != n.getOpposite() && held(level, pos, climb)) {
			koh.setSurface(climb);
			sinceSurfaceChange = 0;
			heading = null;
			face(dir, climb);
		}
		return 0;
	}

	/** Side steps round something in his way: turns of his heading about the surface's normal, the smaller first. */
	private static final double[] SIDESTEPS = {0.55, -0.55, 1.1, -1.1};

	/** {@code v} turned by {@code angle} radians round the unit axis {@code axis}. */
	private static Vec3 turn(Vec3 v, Vec3 axis, double angle) {
		double c = Math.cos(angle), s = Math.sin(angle);
		return v.scale(c).add(axis.cross(v).scale(s)).add(axis.scale(axis.dot(v) * (1 - c))).normalize();
	}

	private double fall(ServerLevel level) {
		fallSpeed = Math.min(1.2, fallSpeed + 0.08);
		Vec3 pos = koh.position();
		koh.setSurface(Direction.UP);
		for (double d = fallSpeed; d > 0.01; d -= 0.1) {
			Vec3 lower = pos.add(0, -d, 0);
			if (fits(level, lower)) {
				koh.setPos(lower.x, lower.y, lower.z);
				return d;
			}
		}
		// on the ground (or caught on something): settle on the nearest spot
		Spot s = spotNear(level, pos, 3);
		if (s != null) place(s);
		fallSpeed = 0;
		return 0;
	}

	private void move(Vec3 to, Vec3 dir, Direction normal) {
		koh.setPos(to.x, to.y, to.z);
		face(dir, normal);
	}

	/** Turns his body to crawl along {@code dir} on a surface facing {@code normal} (yaw and pitch of his heading). */
	void face(Vec3 dir, Direction normal) {
		Vec3 nv = unit(normal);
		Vec3 flat = dir.subtract(nv.scale(dir.dot(nv)));
		if (flat.lengthSqr() < 1e-6) return;
		flat = flat.normalize();
		float yaw = (float) (Mth.atan2(flat.z, flat.x) * (180 / Math.PI)) - 90f;
		float pitch = (float) -(Math.asin(Mth.clamp(flat.y, -1, 1)) * (180 / Math.PI));
		// straight up or down a wall the yaw would be undefined: keep the one he had
		if (Math.abs(flat.y) > 0.98) yaw = koh.getYRot();
		koh.setYRot(yaw);
		koh.setXRot(pitch);
		koh.setYHeadRot(yaw);
		koh.setYBodyRot(yaw);
	}

	/** Puts him on a spot at once, his body along it. */
	void place(Spot s) {
		koh.setSurface(s.normal());
		koh.setPos(s.pos().x, s.pos().y, s.pos().z);
		leapTo = null;
		heading = null;
		sinceSurfaceChange = 0;
	}

	/** A leap from where he is to {@code to} over {@code ticks}, in an arc (the scare of a sudden rush). */
	void leap(Spot to, int ticks) {
		leapFrom = koh.position();
		leapTo = to;
		leapTicks = Math.max(2, ticks);
		leapAge = 0;
	}

	private double leapTick(ServerLevel level) {
		leapAge++;
		float t = Math.min(1f, leapAge / (float) leapTicks);
		Vec3 a = leapFrom, b = leapTo.pos();
		double arc = Math.min(4.0, a.distanceTo(b) * 0.25) * Math.sin(Math.PI * t);
		Vec3 p = a.add(b.subtract(a).scale(t)).add(0, arc, 0);
		Vec3 before = koh.position();
		if (fits(level, p)) koh.setPos(p.x, p.y, p.z);
		Vec3 dir = b.subtract(a);
		if (dir.lengthSqr() > 1e-4) face(dir.normalize(), t < 0.5f ? Direction.UP : leapTo.normal());
		if (t >= 1f) {
			Spot s = leapTo;
			leapTo = null;
			if (fits(level, s.pos())) place(s);
			else {
				Spot near = spotNear(level, s.pos(), 4);
				if (near != null) place(near);
			}
		}
		return koh.position().distanceTo(before);
	}

	/**
	 * The nearest free spot on any surface round {@code at}, within {@code radius} blocks: where he fits with something
	 * solid on one side to cling to (the floor first, then walls, then the ceiling). Null if the cave has no room there.
	 */
	Spot spotNear(ServerLevel level, Vec3 at, int radius) {
		BlockPos base = BlockPos.containing(at);
		int limit = radius * radius + 1;
		for (int[] o : OFFSETS) {
			if (o[3] > limit) break;
			Vec3 p = new Vec3(base.getX() + o[0] + 0.5, base.getY() + o[1], base.getZ() + o[2] + 0.5);
			if (!fits(level, p)) continue;
			for (Direction n : CLING_ORDER) {
				Vec3 snug = snug(level, p, n);
				if (snug != null) return new Spot(snug, n);
			}
		}
		return null;
	}

	private static final Direction[] CLING_ORDER = {Direction.UP, Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH, Direction.DOWN};
	/** Offsets round a block out to five blocks, nearest first: x, y, z and the squared distance. */
	private static final int[][] OFFSETS = offsets(5);

	private static int[][] offsets(int r) {
		java.util.List<int[]> list = new java.util.ArrayList<>();
		for (int dy = -r; dy <= r; dy++) {
			for (int dx = -r; dx <= r; dx++) {
				for (int dz = -r; dz <= r; dz++) list.add(new int[] {dx, dy, dz, dx * dx + dy * dy + dz * dz});
			}
		}
		list.sort(java.util.Comparator.comparingInt(o -> o[3]));
		return list.toArray(new int[0][]);
	}

	/** {@code p} pushed against the surface on the {@code normal} side (within a block and a half), or null. */
	private Vec3 snug(ServerLevel level, Vec3 p, Direction normal) {
		Vec3 back = unit(normal).scale(-0.25);
		Vec3 q = p;
		for (int i = 0; i < 7; i++) {
			if (held(level, q, normal)) return q;
			Vec3 next = q.add(back);
			if (!fits(level, next)) return held(level, q, normal) ? q : null;
			q = next;
		}
		return null;
	}

	/**
	 * A spot on a surface in front of {@code p}'s eyes, {@code minD} to {@code maxD} blocks off, that they can see:
	 * within {@code cone} degrees of where they look (closer to the middle is better), Koh's whole face in sight. Null if
	 * the cave in front of them has no room for him.
	 */
	Spot spotInView(ServerLevel level, ServerPlayer p, double minD, double maxD, double cone) {
		Vec3 eye = p.getEyePosition();
		Vec3 look = p.getViewVector(1f);
		Spot best = null;
		double bestScore = -1e9;
		for (int i = 0; i < 28; i++) {
			// a ray somewhere in the view, more of them near its middle
			double spread = Math.toRadians(cone) * Math.sqrt(koh.getRandom().nextDouble());
			double around = koh.getRandom().nextDouble() * Math.PI * 2;
			Vec3 ray = rotate(look, spread, around);
			double reach = maxD + 2;
			BlockHitResult hit = level.clip(new ClipContext(eye, eye.add(ray.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
			double dist = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceTo(eye) : reach;
			if (dist < minD) continue;
			// on the surface the ray found, or (in the open) on the floor under where it ends
			Vec3 at = eye.add(ray.scale(Math.min(dist, maxD) - 0.5));
			Spot s = spotNear(level, at, 3);
			if (s == null) continue;
			double d = s.pos().distanceTo(eye);
			if (d < minD || d > maxD + 2) continue;
			Vec3 head = s.pos().add(0, Koh.CRAWL_HEIGHT * 0.8, 0);
			BlockHitResult sight = level.clip(new ClipContext(eye, head, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
			if (sight.getType() == HitResult.Type.BLOCK && sight.getLocation().distanceTo(head) > 1.6) continue;
			double off = Math.acos(Mth.clamp(look.dot(head.subtract(eye).normalize()), -1, 1));
			double score = -off * 3 - Math.abs(d - (minD + maxD) * 0.5) * 0.15 + (s.normal() == Direction.UP ? 0 : 0.35);
			if (score > bestScore) {
				bestScore = score;
				best = s;
			}
		}
		return best;
	}

	/** {@code v} turned away from itself by {@code angle}, round it by {@code around}. */
	private static Vec3 rotate(Vec3 v, double angle, double around) {
		Vec3 side = Math.abs(v.y) < 0.95 ? v.cross(new Vec3(0, 1, 0)).normalize() : v.cross(new Vec3(1, 0, 0)).normalize();
		Vec3 up = side.cross(v).normalize();
		Vec3 off = side.scale(Math.cos(around)).add(up.scale(Math.sin(around)));
		return v.scale(Math.cos(angle)).add(off.scale(Math.sin(angle))).normalize();
	}

	/** True if {@code p} can see his face now: in front of them, within {@code cone} degrees, nothing in between. */
	static boolean seenBy(ServerLevel level, Koh koh, ServerPlayer p, double cone) {
		Vec3 eye = p.getEyePosition();
		Vec3 head = koh.position().add(0, Koh.CRAWL_HEIGHT * 0.8, 0);
		Vec3 to = head.subtract(eye);
		if (to.lengthSqr() < 1e-4) return true;
		if (p.getViewVector(1f).dot(to.normalize()) < Math.cos(Math.toRadians(cone))) return false;
		BlockHitResult sight = level.clip(new ClipContext(eye, head, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
		return sight.getType() != HitResult.Type.BLOCK || sight.getLocation().distanceTo(head) < 1.6;
	}
}
