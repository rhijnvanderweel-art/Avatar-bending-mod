package com.avatarbending.combat;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.ActiveAbility;

/**
 * The beams that can clash (decision 115): Gale Cannon, Inferno Blast and Water Cannon report their beam here every
 * tick they fire. When two beams of different benders meet head-on, a {@link BeamClash} starts; while it lasts the
 * clash decides both beams' direction (straight at each other) and length (up to the clash point), and holds both
 * abilities on (no release, no stamina upkeep, no running out).
 */
public final class Beams {
	/** One live beam; {@code owner} is the running ability that fires it. */
	public static final class Beam {
		final ActiveAbility owner;
		LivingEntity user;
		AbilityDef def;
		Vec3 origin;
		Vec3 dir;
		double length;
		double radius;
		boolean empowered;
		long updated;
		BeamClash clash;

		Beam(ActiveAbility owner) {
			this.owner = owner;
		}

		public LivingEntity user() {
			return user;
		}

		public AbilityDef def() {
			return def;
		}

		public boolean empowered() {
			return empowered;
		}
	}

	private static final Map<ActiveAbility, Beam> LIVE = new IdentityHashMap<>();

	private Beams() {
	}

	/**
	 * A beam fired this tick. Starts a clash if it meets another bender's beam head-on; returns true if this beam is
	 * (now) in a clash.
	 */
	public static boolean update(ActiveAbility owner, LivingEntity user, AbilityDef def, Vec3 origin, Vec3 dir, double length,
			double radius, boolean empowered) {
		Beam b = LIVE.computeIfAbsent(owner, Beam::new);
		b.user = user;
		b.def = def;
		b.origin = origin;
		b.dir = dir;
		b.length = length;
		b.radius = radius;
		b.empowered = empowered;
		b.updated = user.level().getGameTime();
		if (b.clash == null && !owner.harmless() && user.level() instanceof ServerLevel level) {
			for (Beam other : new ArrayList<>(LIVE.values())) {
				if (other == b || other.clash != null || other.user == user || other.user.level() != level || other.owner.ended()) continue;
				if (meets(b, other)) {
					BeamClash.start(level, other, b);
					break;
				}
			}
		}
		return b.clash != null;
	}

	/** True if two beams point roughly at each other and touch somewhere along both. */
	private static boolean meets(Beam a, Beam b) {
		if (a.dir.dot(b.dir) > -0.35) return false;
		// closest points of the two segments
		Vec3 w = a.origin.subtract(b.origin);
		double d1 = a.dir.dot(b.dir), e1 = a.dir.dot(w), e2 = b.dir.dot(w);
		double denom = 1 - d1 * d1;
		double s = denom < 1e-6 ? 0 : (d1 * e2 - e1) / denom;
		double t = denom < 1e-6 ? e2 : (e2 - d1 * e1) / denom;
		s = Math.max(0, Math.min(a.length, s));
		t = Math.max(0, Math.min(b.length, t));
		Vec3 pa = a.origin.add(a.dir.scale(s));
		Vec3 pb = b.origin.add(b.dir.scale(t));
		return pa.distanceTo(pb) <= a.radius + b.radius + 0.75;
	}

	/** True if {@code user} fired a beam within the last few ticks. */
	public static boolean hasBeam(LivingEntity user) {
		for (Beam b : LIVE.values()) {
			if (b.user == user && !b.owner.ended()) return true;
		}
		return false;
	}

	/** True while the beam of {@code owner} is held in a clash. */
	public static boolean clashing(ActiveAbility owner) {
		Beam b = LIVE.get(owner);
		return b != null && b.clash != null;
	}

	/** Where the beam goes: in a clash, straight at the other bender; otherwise {@code aim}. */
	public static Vec3 direction(ActiveAbility owner, Vec3 aim) {
		Beam b = LIVE.get(owner);
		return b != null && b.clash != null ? b.clash.axisFor(b) : aim;
	}

	/** How long the beam is: in a clash, up to the clash point; otherwise {@code length}. */
	public static double clip(ActiveAbility owner, Vec3 origin, double length) {
		Beam b = LIVE.get(owner);
		if (b == null || b.clash == null) return length;
		return Math.max(0.5, Math.min(length + 64, b.clash.point().distanceTo(origin)));
	}

	/** The beam stopped (its ability ended): a clash it was in is lost by its side. */
	public static void remove(ActiveAbility owner) {
		Beam b = LIVE.remove(owner);
		if (b != null && b.clash != null) b.clash.forfeit(b);
	}

	/** Every server tick: clashes advance; beams nobody updated for a while are dropped. */
	public static void tick(MinecraftServer server) {
		BeamClash.tickAll();
		LIVE.values().removeIf(b -> b.clash == null && (b.owner.ended() || b.user.level().getGameTime() - b.updated > 3));
	}

	public static void clear() {
		BeamClash.clear();
		LIVE.clear();
	}
}
