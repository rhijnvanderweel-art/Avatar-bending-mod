package com.avatarbending.ability.avatar;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.advancement.Achievements;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.ability.water.Freezes;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.RuntimeState;
import com.avatarbending.bender.TestModes;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Fx;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;

/**
 * The Avatar State. When an avatar in fighting mode takes a blow that would kill them and the state is ready (once
 * every 5 Minecraft days of game time), the death is cancelled: full health, fire and harmful effects gone, a freeze
 * shattered, a shockwave that throws everyone nearby back, and for 3 minutes glowing eyes, an aura, more damage
 * and knockback, faster stamina, bigger effects, and no bloodbending can take hold of them. Ends by itself (with its
 * own sound and effect), or silently on death, respawn and an element change.
 * <p>
 * While it lasts the avatar's fighting slots are the state's own giant moves ({@link AvatarMoves}, decision 109),
 * and it opens with 20 seconds of the four elements around the avatar (decisions 110, 112). A testing switch keeps it
 * running for good ({@link TestModes}, decision 111).
 * <p>
 * The end time is in the runtime state (game time, saved with the player), so it survives a relog; the public flag
 * that every client draws from is derived from it every tick.
 */
public final class AvatarState {
	public static final int COLOR = 0x7FD4FF;
	/** Public visual flag while the avatar floats in the elements at the start of the state (decision 110). */
	public static final String INTRO_VISUAL = "avatar.intro";
	/** The avatar's main element (its number + 1) for the faint glow round them in the state (decision 121). */
	public static final String MAIN_VISUAL = "avatar.main";
	private static final Map<UUID, Long> INTRO_UNTIL = new HashMap<>();

	private AvatarState() {
	}

	public static void init() {
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer p)) return true;
			// /kill and the void are not blows the Avatar State can answer
			if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return true;
			if (!ready(p)) return true;
			start(p, false);
			return false;
		});
	}

	/** True while the entity is in the Avatar State (any side: read from the synced public state). */
	public static boolean active(LivingEntity e) {
		return Benders.publicState(e).avatarState();
	}

	/** An avatar in fighting mode, not in the state already, cooldown over. */
	public static boolean ready(ServerPlayer p) {
		BenderData d = Benders.data(p);
		RuntimeState r = Benders.runtime(p);
		long now = p.level().getGameTime();
		return d.element() == Element.AVATAR && r.fighting() && r.avatarStateUntil() <= now && now >= d.avatarStateReadyAt();
	}

	/** Game ticks until the state can trigger again (0 = ready). */
	public static long cooldownLeft(ServerPlayer p) {
		return Math.max(0, Benders.data(p).avatarStateReadyAt() - p.level().getGameTime());
	}

	/** Enters the Avatar State. {@code debug} (the command) leaves the 5-day cooldown alone. */
	public static void start(ServerPlayer p, boolean debug) {
		ServerLevel level = p.level();
		ConfigTree c = BendingConfig.get();
		long now = level.getGameTime();

		p.setHealth(p.getMaxHealth());
		p.clearFire();
		for (MobEffectInstance e : List.copyOf(p.getActiveEffects())) {
			if (e.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) p.removeEffect(e.getEffect());
		}
		Freezes.thaw(p, true);
		FallGuard.grant(p, 100);

		Benders.runtime(p).setAvatarStateUntil(now + c.i("avatar.stateDurationTicks"));
		if (!debug) {
			Benders.data(p).setAvatarStateReadyAt(now + c.l("avatar.stateCooldownTicks"));
			Benders.syncData(p);
		}
		Benders.refreshPublic(p);
		ServerNetworking.syncRuntime(p, true);

		// the main element's faint glow round the body, for everyone (decision 121): which element it is
		var main = Benders.data(p).mainElement();
		Benders.setPublic(p, Benders.publicState(p).withVisual(MAIN_VISUAL, main == null ? 0 : main.ordinal() + 1));
		AvatarMoves.reset(p); // all the state's power is there again (decision 109)
		if (!debug) Achievements.fire(p, Achievements.AVATAR_STATE); // Glowing Eyes: survived certain death
		entrance(p, c);
	}

	/**
	 * The entrance (decision 121): the avatar watches a short cutscene (and cannot be hurt meanwhile): the eyes ignite
	 * and the light gathers round them while the ground shakes harder and harder for everyone near, then at
	 * {@code avatar.entranceBurstTick} it bursts: the shockwave throws everyone back, a column of light shoots into
	 * the sky, impact frames flash for all who see it, and the four elements of the opening start circling.
	 */
	private static void entrance(ServerPlayer p, ConfigTree c) {
		ServerLevel level = p.level();
		Vec3 center = p.position().add(0, p.getBbHeight() * 0.5, 0);
		int burst = c.i("avatar.entranceBurstTick");
		Cinematics.cutscene(p, "avatar_state", c.i("avatar.entranceTicks"));
		AnimationSync.play(p, "avatar/state_start");
		BendingSounds.play(p, "avatar.state_ignite");
		Fx.send(level, "avatar.state_ignite", center, Vec3.ZERO, burst, p.getId());
		float shake = c.f("avatar.entranceShake");
		double reach = c.d("avatar.entranceShakeRadius");
		for (int t = 0; t < burst; t += 4) {
			float f = (t + 4) / (float) burst;
			Scheduler.later(t, () -> Cinematics.shake(level, center, reach, shake * 0.5f * f * f, 6));
		}
		UUID id = p.getUUID();
		Scheduler.later(burst, () -> {
			ServerPlayer q = level.getServer().getPlayerList().getPlayer(id);
			if (q == null || !q.isAlive() || Benders.runtime(q).avatarStateUntil() == 0) return;
			Vec3 at = q.position().add(0, q.getBbHeight() * 0.5, 0);
			BendingSounds.play(q, "avatar.state_start");
			Fx.send(level, "avatar.state_start", at, Vec3.ZERO, (float) c.d("avatar.shockwaveRadius"), COLOR);
			Fx.send(level, "avatar.state_pillar", q.position(), Vec3.ZERO, 60, Benders.publicState(q).visual(MAIN_VISUAL));
			shockwave(q, c);
			Cinematics.shake(level, at, reach, shake, 24);
			Cinematics.impactFrame(level, at, reach * 0.6, c.i("avatar.entranceImpactFrames"));
			q.sendOverlayMessage(Component.translatable("message.avatarbending.avatar_state_start"));
			startIntro(q, c);
		});
	}

	/** Everyone around is thrown back, harder the closer they stand. No damage: the state answers a blow, it doesn't strike. */
	private static void shockwave(ServerPlayer p, ConfigTree c) {
		double radius = c.d("avatar.shockwaveRadius");
		PlayerBender b = new PlayerBender(p);
		for (LivingEntity e : p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(radius),
				e -> e != p && e.isAlive() && !e.isSpectator() && e.distanceTo(p) <= radius)) {
			Vec3 away = e.position().subtract(p.position());
			double close = 1 - Math.min(1, away.length() / radius);
			BendingDamage.knockback(b, e, away, c.d("avatar.shockwaveStrength") * (0.45 + 0.55 * close), c.d("avatar.shockwaveLift"));
		}
	}

	/**
	 * The first {@code avatar.introTicks} of the state (decisions 110, 112): the four elements around the avatar (a
	 * bubble of air, a ring of water, a ring of fire and circling rocks, drawn by every client from the
	 * {@link #INTRO_VISUAL} flag). The avatar keeps moving and bending freely meanwhile.
	 */
	private static void startIntro(ServerPlayer p, ConfigTree c) {
		int ticks = c.i("avatar.introTicks");
		if (ticks <= 0) return;
		INTRO_UNTIL.put(p.getUUID(), p.level().getGameTime() + ticks);
		Benders.setPublic(p, Benders.publicState(p).withVisual(INTRO_VISUAL, 1));
	}

	/** The elements of the opening fade (on time, or early when the avatar uses a state move). */
	static void endIntro(ServerPlayer p) {
		if (INTRO_UNTIL.remove(p.getUUID()) == null) return;
		Benders.setPublic(p, Benders.publicState(p).withVisual(INTRO_VISUAL, 0));
	}

	/** Ends the state; {@code silent} skips the sound and effect (death, respawn, element change). */
	public static void end(ServerPlayer p, boolean silent) {
		RuntimeState r = Benders.runtime(p);
		endIntro(p);
		if (Benders.publicState(p).visual(MAIN_VISUAL) != 0) Benders.setPublic(p, Benders.publicState(p).withVisual(MAIN_VISUAL, 0));
		if (r.avatarStateUntil() == 0) return;
		r.setAvatarStateUntil(0);
		// leaving the state lifts any burn-out it left (decision 115)
		if (p.hasEffect(ModEffects.BURN_OUT)) p.removeEffect(ModEffects.BURN_OUT);
		Benders.refreshPublic(p);
		ServerNetworking.syncRuntime(p, true);
		if (silent) return;
		BendingSounds.play(p, "avatar.state_end");
		AnimationSync.play(p, "avatar/state_end");
		Fx.send(p.level(), "avatar.state_end", p.position().add(0, p.getBbHeight() * 0.5, 0), Vec3.ZERO, 1f, COLOR);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.avatar_state_end"));
	}

	/** Per player, every server tick: ends the state on time and keeps the public flag in line with the end time. */
	public static void tick(ServerPlayer p) {
		RuntimeState r = Benders.runtime(p);
		if (TestModes.endlessAvatarState(p)) keepEndless(p, r);
		long until = r.avatarStateUntil();
		Long intro = INTRO_UNTIL.get(p.getUUID());
		if (intro != null && (until == 0 || p.level().getGameTime() >= intro)) endIntro(p);
		if (until == 0) return;
		if (Benders.data(p).element() != Element.AVATAR) {
			end(p, true);
		} else if (p.level().getGameTime() >= until) {
			end(p, false);
		} else if (!active(p)) {
			Benders.refreshPublic(p); // after a relog: the state is still running
		}
	}

	/**
	 * Testing (decision 111, {@code /bending creative avatarstate true}): an avatar's state is started if it is not
	 * running and pushed back before it would end; no burn-out can hold them.
	 */
	private static void keepEndless(ServerPlayer p, RuntimeState r) {
		if (Benders.data(p).element() != Element.AVATAR || !p.isAlive()) return;
		long now = p.level().getGameTime();
		if (r.avatarStateUntil() == 0) {
			start(p, true);
		} else if (r.avatarStateUntil() - now < 200) {
			r.setAvatarStateUntil(now + BendingConfig.get().i("avatar.stateDurationTicks"));
			ServerNetworking.syncRuntime(p, true);
		}
		if (p.hasEffect(ModEffects.BURN_OUT)) p.removeEffect(ModEffects.BURN_OUT);
	}

	/** Death or respawn: the state is over without a show (the runtime state is copied to the new player). */
	public static void reset(ServerPlayer p) {
		INTRO_UNTIL.remove(p.getUUID());
		Benders.runtime(p).setAvatarStateUntil(0);
		Benders.refreshPublic(p);
	}
}
