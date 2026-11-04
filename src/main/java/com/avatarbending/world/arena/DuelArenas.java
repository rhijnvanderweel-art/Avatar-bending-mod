package com.avatarbending.world.arena;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.bender.Bender;
import com.avatarbending.bender.Benders;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.combat.Hover;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.TempBlocks;

/**
 * The Fair Duel (elite earth 3, decision 119): the earthbender and the one creature they looked at are raised into
 * the sky on a {@code size} x {@code size} platform of arena stone, one block thick, {@code height} blocks over the
 * highest ground under it (more if the hills are higher). Nobody else can stand on it: the stone is only solid for the
 * two fighters. Up there a countdown runs ({@code countdownTicks}); until it reaches zero neither can move (eating,
 * the hotbar, the inventory all still work) and nobody can hurt them. Then they fight. Nobody else can hurt either of
 * them, no ender pearl or chorus fruit works for them, and whoever leaves the platform by any means (jumping off,
 * flying, a pearl stasis far away) is put straight back on it. The platform cannot be broken. When one of them is
 * defeated (or after {@code maxTicks}, {@code npcMaxTicks} for a bender without a player), the platform sinks back to
 * the ground with whoever is left on it.
 * <p>
 * The platform is made of temporary blocks ({@link TempBlocks}), so a crash cannot leave it hanging in the sky. The
 * platform rising and sinking is drawn by the clients ({@code elite.duel_platform}); the real blocks exist only at the
 * top.
 */
public final class DuelArenas {
	public static final String VISUAL = "earth.duel";

	private enum Phase {
		RISING, COUNTDOWN, FIGHT, LOWERING
	}

	private static final class Arena {
		final ServerLevel level;
		final LivingEntity user;
		final LivingEntity target;
		final Vec3 startUser;
		final Vec3 startTarget;
		final BlockPos centre;
		final int half;
		final Vec3 spotUser;
		final Vec3 spotTarget;
		final boolean players;
		final List<BlockPos> blocks = new ArrayList<>();
		/** This phase's path of each fighter (user, target): from, to. */
		final Vec3[] from = new Vec3[2], to = new Vec3[2];
		Phase phase = Phase.RISING;
		long phaseStart;
		final long started;

		Arena(ServerLevel level, LivingEntity user, LivingEntity target, BlockPos centre, int half, Vec3 spotUser, Vec3 spotTarget, long now) {
			this.level = level;
			this.user = user;
			this.target = target;
			this.startUser = user.position();
			this.startTarget = target.position();
			this.centre = centre;
			this.half = half;
			this.spotUser = spotUser;
			this.spotTarget = spotTarget;
			this.players = user instanceof ServerPlayer;
			this.phaseStart = now;
			this.started = now;
		}

		boolean has(Entity e) {
			return e == user || e == target;
		}

		LivingEntity other(Entity e) {
			return e == user ? target : user;
		}
	}

	private static final List<Arena> ARENAS = new ArrayList<>();

	private DuelArenas() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("abilities.earth.elite_fair_duel");
	}

	/** True while {@code e} is one of the fighters of a duel (from the rise to the end of the fight). */
	public static boolean fighting(Entity e) {
		for (Arena a : ARENAS) {
			if (a.has(e) && a.phase != Phase.LOWERING) return true;
		}
		return false;
	}

	/** Starts a duel between {@code user} and {@code target}; false if either is already in one. */
	public static boolean start(Bender user, LivingEntity target) {
		LivingEntity u = user.entity();
		if (fighting(u) || fighting(target) || target == u) return false;
		ConfigTree.Section c = cfg();
		ServerLevel level = user.level();
		int half = c.i("size") / 2;
		Vec3 mid = u.position().add(target.position()).scale(0.5);
		int top = u.getBlockY();
		for (int dx = -half; dx <= half; dx += Math.max(1, half / 4)) {
			for (int dz = -half; dz <= half; dz += Math.max(1, half / 4)) {
				top = Math.max(top, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) mid.x + dx, (int) mid.z + dz));
			}
		}
		int y = Math.min(level.getMaxY() - 12, Math.max(top + c.i("clearance"), u.getBlockY() + c.i("height")));
		BlockPos centre = BlockPos.containing(mid.x, y, mid.z);
		Vec3 axis = u.position().subtract(target.position()).multiply(1, 0, 1);
		axis = axis.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : axis.normalize();
		Vec3 base = Vec3.atBottomCenterOf(centre).add(0, 1, 0);
		Arena a = new Arena(level, u, target, centre, half, base.add(axis.scale(c.d("spotOffset"))), base.subtract(axis.scale(c.d("spotOffset"))),
				level.getGameTime());
		ARENAS.add(a);
		a.from[0] = a.startUser;
		a.from[1] = a.startTarget;
		a.to[0] = a.spotUser;
		a.to[1] = a.spotTarget;
		for (LivingEntity e : List.of(u, target)) {
			Benders.setPublic(e, Benders.publicState(e).withVisual(VISUAL, 1));
			CutsceneGuard.protect(e, c.i("riseTicks") + c.i("countdownTicks"));
			Hover.start(e);
		}
		lift(u, a.spotUser, c.i("riseTicks"));
		lift(target, a.spotTarget, c.i("riseTicks"));
		// the platform's top comes up out of the ground under the lower fighter to the arena's height
		double ground = Math.floor(Math.min(u.getY(), target.getY()));
		platform(a, ground, y + 1, c.i("riseTicks"));
		BendingSounds.play(level, mid, "elite.duel_rise", 2f);
		return true;
	}

	// ------------------------------------------------------------------ every tick

	public static void tick(MinecraftServer server) {
		for (Iterator<Arena> it = ARENAS.iterator(); it.hasNext(); ) {
			Arena a = it.next();
			if (tick(a)) it.remove();
		}
	}

	/** Returns true when the arena is over. */
	private static boolean tick(Arena a) {
		ConfigTree.Section c = cfg();
		long t = a.level.getGameTime() - a.phaseStart;
		switch (a.phase) {
			case RISING -> {
				float f = Math.min(1f, t / (float) Math.max(1, c.i("riseTicks")));
				follow(a, f);
				if (f >= 1f) {
					build(a);
					for (LivingEntity le : List.of(a.user, a.target)) {
						Hover.stop(le);
						hold(le, true);
					}
					place(a.user, a.spotUser);
					place(a.target, a.spotTarget);
					next(a, Phase.COUNTDOWN);
				}
			}
			case COUNTDOWN -> {
				// 3, 2, 1 spread over the countdown, then FIGHT on the very tick they can move
				int step = Math.max(1, c.i("countdownTicks") / 3);
				int n = 3 - (int) (t / step);
				if (t < c.i("countdownTicks") && t % step == 0 && n > 0) {
					title(a, Component.literal(Integer.toString(n)), n == 3 ? Component.translatable("message.avatarbending.duel.subtitle") : Component.empty());
					BendingSounds.play(a.level, Vec3.atCenterOf(a.centre), "elite.duel_count", 1.6f);
				}
				if (t >= c.i("countdownTicks")) {
					title(a, Component.translatable("message.avatarbending.duel.fight"), Component.empty());
					BendingSounds.play(a.level, Vec3.atCenterOf(a.centre), "elite.duel_fight", 1.6f);
					hold(a.user, false);
					hold(a.target, false);
					next(a, Phase.FIGHT);
				}
			}
			case FIGHT -> {
				LivingEntity loser = !alive(a.user) ? a.user : !alive(a.target) ? a.target : null;
				long max = a.players ? c.i("maxTicks") : c.i("npcMaxTicks");
				if (loser != null || a.level.getGameTime() - a.started > max) {
					end(a, loser);
					return false;
				}
				if (t % 2 == 0) {
					keepOn(a, a.user, a.spotUser);
					keepOn(a, a.target, a.spotTarget);
				}
			}
			case LOWERING -> {
				float f = Math.min(1f, t / (float) Math.max(1, c.i("lowerTicks")));
				follow(a, f);
				if (f >= 1f) {
					LivingEntity[] both = {a.user, a.target};
					for (int i = 0; i < 2; i++) {
						LivingEntity le = both[i];
						Hover.stop(le);
						le.resetFallDistance();
						Benders.setPublic(le, Benders.publicState(le).withVisual(VISUAL, 0));
						// a player's own client brought them down; only someone far off their path is put in place
						if (alive(le) && a.to[i] != null && le.position().distanceToSqr(a.to[i]) > 2.25) place(le, a.to[i]);
					}
					// the bender's elite mode comes back (decision 120)
					if (a.user instanceof ServerPlayer p && alive(p)) com.avatarbending.ability.elite.EliteMode.resume(p);
					return true;
				}
			}
		}
		return false;
	}

	private static void next(Arena a, Phase phase) {
		a.phase = phase;
		a.phaseStart = a.level.getGameTime();
	}

	private static boolean alive(LivingEntity e) {
		return e.isAlive() && !e.isRemoved() && e.level() != null;
	}

	/**
	 * Carries both fighters along this phase's paths ({@code f} 0 to 1, eased). A player is moved by their own client,
	 * which was sent the path ({@link #lift}): steering a player by velocity from the server, which only learns where
	 * they are a moment late, made them bob up and down all the way (decision 120). Anyone else is set on the path.
	 */
	private static void follow(Arena a, float f) {
		float e = f * f * (3 - 2 * f);
		LivingEntity[] both = {a.user, a.target};
		for (int i = 0; i < 2; i++) {
			LivingEntity le = both[i];
			if (!alive(le) || a.from[i] == null) continue;
			le.resetFallDistance();
			if (le instanceof ServerPlayer) continue;
			Vec3 at = a.from[i].add(a.to[i].subtract(a.from[i]).scale(e));
			le.snapTo(at.x, at.y, at.z, le.getYRot(), le.getXRot());
			le.setDeltaMovement(Vec3.ZERO);
		}
	}

	/** Tells a player fighter's client to carry them smoothly to {@code to} over {@code ticks} (the eased path of {@link #follow}). */
	private static void lift(LivingEntity e, Vec3 to, int ticks) {
		if (e instanceof ServerPlayer p) Fx.sendTo(p, "elite.duel_lift", to, Vec3.ZERO, ticks, 0);
	}

	/**
	 * The platform moving between two heights over {@code ticks}, drawn by every client out of the same duel stone the
	 * real platform is built of: its top from {@code fromTop} to {@code toTop}, on the arena's own block grid.
	 */
	private static void platform(Arena a, double fromTop, double toTop, int ticks) {
		// rising, it stays a moment at the top so the real platform is there before the drawn one goes
		int hold = toTop > fromTop ? 6 : 0;
		Fx.sendSeeded(a.level, "elite.duel_platform", new Vec3(a.centre.getX(), fromTop, a.centre.getZ()), new Vec3(toTop - fromTop, ticks, hold),
				a.half * 2, 0, a.half, BendingConfig.get().d("sound.fxRange") + a.half * 2);
	}

	private static void place(LivingEntity e, Vec3 at) {
		if (!alive(e)) return;
		if (e instanceof ServerPlayer p) p.teleportTo(at.x, at.y, at.z);
		else e.snapTo(at.x, at.y, at.z, e.getYRot(), e.getXRot());
		e.setDeltaMovement(Vec3.ZERO);
		e.resetFallDistance();
	}

	private static void hold(LivingEntity e, boolean on) {
		if (on) {
			com.avatarbending.util.Attr.set(e, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, HOLD, -1.0,
					net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			com.avatarbending.util.Attr.set(e, net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH, HOLD_JUMP, -1.0,
					net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			com.avatarbending.util.Attr.clear(e, net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED, HOLD);
			com.avatarbending.util.Attr.clear(e, net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH, HOLD_JUMP);
		}
	}

	private static final net.minecraft.resources.Identifier HOLD = com.avatarbending.AvatarBending.id("duel_countdown");
	private static final net.minecraft.resources.Identifier HOLD_JUMP = com.avatarbending.AvatarBending.id("duel_countdown_jump");

	/** The platform of arena stone at the top. */
	private static void build(Arena a) {
		for (int dx = -a.half; dx < a.half; dx++) {
			for (int dz = -a.half; dz < a.half; dz++) {
				BlockPos p = a.centre.offset(dx, 0, dz);
				if (TempBlocks.place(a.level, p, ModBlocks.ARENA_STONE.defaultBlockState())) a.blocks.add(p);
			}
		}
	}

	/** A fighter off the platform (fallen, flown, pearled, carried away) is put straight back on their spot. */
	private static void keepOn(Arena a, LivingEntity e, Vec3 spot) {
		if (!alive(e)) return;
		boolean away = e.level() != a.level
				|| Math.abs(e.getX() - (a.centre.getX() + 0.5)) > a.half + 1 || Math.abs(e.getZ() - (a.centre.getZ() + 0.5)) > a.half + 1
				|| e.getY() < a.centre.getY() - 1.5 || e.getY() > a.centre.getY() + cfg().d("ceiling");
		if (!away) return;
		if (e.level() != a.level) return; // another dimension: the fight is lost (checked as not alive next tick)
		place(e, spot);
		if (e instanceof ServerPlayer p) p.sendOverlayMessage(Component.translatable("message.avatarbending.duel.no_escape"));
	}

	private static void title(Arena a, Component title, Component subtitle) {
		for (LivingEntity e : List.of(a.user, a.target)) {
			if (e instanceof ServerPlayer p) {
				p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 18, 4));
				p.connection.send(new ClientboundSetSubtitleTextPacket(subtitle));
				p.connection.send(new ClientboundSetTitleTextPacket(title));
			}
		}
	}

	/** One of them lost (null: time ran out): the platform goes and sinks back to the ground with whoever is left. */
	private static void end(Arena a, LivingEntity loser) {
		LivingEntity winner = loser == null ? null : a.other(loser);
		if (winner != null && alive(winner)) {
			title(a, Component.translatable("message.avatarbending.duel.won", winner.getDisplayName()), Component.empty());
		} else if (loser == null) {
			title(a, Component.translatable("message.avatarbending.duel.draw"), Component.empty());
		}
		for (BlockPos p : a.blocks) TempBlocks.remove(a.level, p, false);
		a.blocks.clear();
		int ticks = cfg().i("lowerTicks");
		double ground = a.level.getHeight(Heightmap.Types.MOTION_BLOCKING, a.centre.getX(), a.centre.getZ());
		platform(a, a.centre.getY() + 1, ground, ticks);
		BendingSounds.play(a.level, Vec3.atCenterOf(a.centre), "elite.duel_lower", 2f);
		LivingEntity[] both = {a.user, a.target};
		for (int i = 0; i < 2; i++) {
			LivingEntity le = both[i];
			hold(le, false);
			a.from[i] = null;
			a.to[i] = null;
			if (!alive(le)) {
				Benders.setPublic(le, Benders.publicState(le).withVisual(VISUAL, 0));
				continue;
			}
			Hover.start(le);
			a.from[i] = le.position();
			a.to[i] = new Vec3(le.getX(), a.level.getHeight(Heightmap.Types.MOTION_BLOCKING, le.getBlockX(), le.getBlockZ()), le.getZ());
			lift(le, a.to[i], ticks);
		}
		next(a, Phase.LOWERING);
	}

	// ------------------------------------------------------------------ the rules

	/** Damage to a fighter from anyone but their opponent does not count (ALLOW_DAMAGE). */
	public static boolean allowDamage(LivingEntity victim, DamageSource source) {
		for (Arena a : ARENAS) {
			if (!a.has(victim) || a.phase == Phase.LOWERING) continue;
			Entity by = source.getEntity();
			return by == null || by == a.other(victim) || source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY);
		}
		return true;
	}

	/** No ender pearls or chorus fruit for a fighter. */
	public static boolean blocksItem(Player p, ItemStack stack) {
		if (!fighting(p)) return false;
		if (!stack.is(Items.ENDER_PEARL) && !stack.is(Items.CHORUS_FRUIT)) return false;
		if (p instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.avatarbending.duel.no_escape"));
		return true;
	}

	/** Server stopping: every platform goes (the temporary blocks are cleared anyway), every fighter is let go. */
	public static void clear() {
		for (Arena a : ARENAS) {
			for (LivingEntity le : List.of(a.user, a.target)) {
				hold(le, false);
				Hover.stop(le);
			}
		}
		ARENAS.clear();
	}
}
