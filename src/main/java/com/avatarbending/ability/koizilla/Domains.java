package com.avatarbending.ability.koizilla;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.ability.Abilities;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Motion;

/**
 * The Koizilla's domains (decision 126): rings of glowing water, 200 blocks out and 150 high by default, that stand
 * round the place where the giant raised its hands. The wall is far too big to be made of blocks (it would be half a
 * million of them), so it is a thing of its own: this class keeps it on the server and decides what it does, and the
 * clients are sent it ({@link Payloads.KoiDomain}) and draw it.
 *
 * <p>Whoever is in the water of the wall (other than the giant that made it) is hurt for every tick they stay and pushed back
 * towards the middle, so nobody swims out through it or climbs it. A domain lasts {@code durationTicks}, or until its
 * maker stops being a Koizilla; then the wall falls. While someone stands in a domain no tsunami can be raised there
 * ({@link #inside}).
 */
public final class Domains {
	private static final String CFG = "abilities.koizilla.domain";

	private static final class Domain {
		final int id;
		final ServerLevel level;
		final ServerPlayer owner;
		final Vec3 center;
		final float radius, height, depth;
		final long born;
		final int life;
		long closedAt = -1;

		Domain(int id, ServerLevel level, ServerPlayer owner, Vec3 center, float radius, float height, float depth, int life) {
			this.id = id;
			this.level = level;
			this.owner = owner;
			this.center = center;
			this.radius = radius;
			this.height = height;
			this.depth = depth;
			this.born = level.getGameTime();
			this.life = life;
		}

		Payloads.KoiDomain packet() {
			long now = level.getGameTime();
			return new Payloads.KoiDomain(id, center.x, center.y, center.z, radius, height, depth, (int) (now - born), life,
					closedAt < 0 ? -1 : (int) (now - closedAt));
		}
	}

	private static final List<Domain> ALL = new ArrayList<>();
	private static int nextId = 1;

	private Domains() {
	}

	/** Raises a domain round {@code center} (the foot of the giant) for {@code owner}; their older domain falls. */
	public static void open(ServerLevel level, ServerPlayer owner, Vec3 center) {
		closeOf(owner.getUUID());
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		Domain d = new Domain(nextId++, level, owner, center, c.f("radius"), c.f("height"), c.f("depth"), c.i("durationTicks"));
		ALL.add(d);
		send(d, c);
	}

	private static void send(Domain d, ConfigTree.Section c) {
		ServerNet.sendAround(d.level, d.center, d.radius + c.d("syncRadius"), d.packet());
	}

	/** True if {@code pos} lies within a standing domain of this level. */
	public static boolean inside(Level level, Vec3 pos) {
		for (Domain d : ALL) {
			if (d.level != level || d.closedAt >= 0) continue;
			double dx = pos.x - d.center.x, dz = pos.z - d.center.z;
			if (dx * dx + dz * dz <= (double) d.radius * d.radius && pos.y <= d.center.y + d.height) return true;
		}
		return false;
	}

	/** The walls of this player's domain fall. */
	public static void closeOf(UUID owner) {
		for (Domain d : ALL) {
			if (d.closedAt < 0 && d.owner.getUUID().equals(owner)) close(d);
		}
	}

	private static void close(Domain d) {
		d.closedAt = d.level.getGameTime();
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		send(d, c);
		BendingSounds.play(d.level, d.center, "koizilla.domain_fall", 4f);
	}

	/** Every server tick. */
	public static void tick(MinecraftServer server) {
		if (ALL.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		int fall = c.i("fallTicks"), rise = c.i("riseTicks");
		for (Domain d : new ArrayList<>(ALL)) {
			long now = d.level.getGameTime();
			long age = now - d.born;
			if (d.closedAt >= 0) {
				if (now - d.closedAt > fall) ALL.remove(d);
				continue;
			}
			if (age >= d.life || d.owner.isRemoved() || !d.owner.isAlive() || !Koizilla.inForm(d.owner) || d.owner.level() != d.level) {
				close(d);
				continue;
			}
			// late joiners and those who walk into range are told once a second
			if (age % 20 == 0) send(d, c);
			float up = Math.min(1f, (age + 1) / (float) Math.max(1, rise));
			wall(d, c, d.height * up, age);
		}
	}

	/** The wall's water hurts and pushes back whoever is in it. */
	private static void wall(Domain d, ConfigTree.Section c, float height, long age) {
		double thick = c.d("wallThickness");
		double inner = d.radius - thick, outer = d.radius + thick * 0.5;
		AABB box = new AABB(d.center.x - outer, d.center.y - d.depth, d.center.z - outer, d.center.x + outer, d.center.y + height, d.center.z + outer);
		PlayerBender maker = new PlayerBender(d.owner);
		for (LivingEntity e : d.level.getEntitiesOfClass(LivingEntity.class, box,
				e -> e.isAlive() && !e.isSpectator() && !Koizilla.own(d.owner, e) && !CutsceneGuard.isProtected(e))) {
			double dx = e.getX() - d.center.x, dz = e.getZ() - d.center.z;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < inner || dist > outer || dist < 1e-3) continue;
			// back in: towards the middle, harder the further into the wall they are
			double into = (dist - inner) / (outer - inner);
			Vec3 back = new Vec3(-dx / dist, 0, -dz / dist);
			if (!Koizilla.unstoppable(e)) {
				Vec3 v = e.getDeltaMovement();
				double outward = -(v.x * back.x + v.z * back.z);
				Vec3 push = back.scale(c.d("wallPush") * (0.5 + into) + Math.max(0, outward));
				Motion.set(e, new Vec3(v.x * 0.5 + push.x, Math.min(v.y, 0.1) - 0.04, v.z * 0.5 + push.z));
			}
			// a creature that was just hurt shrugs off the next half second of hits, so a tick's worth each tick would mostly
			// be lost: the same damage is dealt in one piece every ten ticks
			if ((age + e.getId()) % 10 == 0) {
				BendingDamage.pierce(maker, e, Abilities.KOI_DOMAIN, BendingDamage.Kind.WATER, c.f("wallDamagePerTick") * 10);
				BendingSounds.play(e, "koizilla.domain_burn", 1f);
				Fx.send(d.level, "koizilla.domain_burn", e.position().add(0, e.getBbHeight() * 0.5, 0), back, 1f, 0);
			}
		}
	}

	public static void clear() {
		ALL.clear();
	}
}
