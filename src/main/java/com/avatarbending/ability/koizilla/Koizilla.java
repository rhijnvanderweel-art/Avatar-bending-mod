package com.avatarbending.ability.koizilla;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.avatar.Cinematics;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.combat.CutsceneGuard;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.KoiBody;
import com.avatarbending.entity.KoizillaEntity;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.util.Attr;
import com.avatarbending.world.TempLights;

/**
 * The Koizilla form (decision 126): a bender and the ocean spirit La become one giant of glowing water.
 *
 * <p>Whoever was granted the form ({@code /bending creative koizilla}, the stat {@link #GRANTED}) transforms with the
 * Koizilla key. La circles them twice, swims up and dives into their head; the impact is a burst of light, and out of
 * the light the giant rises ({@link KoizillaEntity}) with the player in its chest, glowing like in the Avatar State.
 * As the giant they have four moves of their own in fighting slots 1-4 ({@link Abilities#koizillaMoves()}) and nothing
 * else: no bending, no Avatar State moves, no items (so no eating either). They take only part of every hit
 * ({@code koizilla.damageTaken}), have far more health and heal slowly; nothing freezes, holds, possesses or pushes
 * them. Sneaking three times quickly ends the form; so do death and leaving the game.
 *
 * <p>Everything here runs on the server. Clients know the form from the public visual {@link #VISUAL} (1 while
 * transforming, 2 in the form), which is what {@link #inForm} reads on both sides.
 */
public final class Koizilla {
	/** Bender stat: this player may transform. */
	public static final String GRANTED = "koizilla.granted";
	/** Public visual: 1 while La circles the player, 2 in the form. */
	public static final String VISUAL = "koizilla.form";
	private static final Identifier STILL = AvatarBending.id("koizilla_still");
	private static final Identifier NO_JUMP = AvatarBending.id("koizilla_no_jump");
	private static final Identifier HEALTH = AvatarBending.id("koizilla_health");
	private static final String CFG = "koizilla";

	private static final class Form {
		final ServerPlayer player;
		final ServerLevel level;
		final long start;
		KoizillaEntity body;
		/** Game times of the last sneak presses (three in a row end the form). */
		final long[] sneaks = {-1000, -1000, -1000};
		int unmounted;
		boolean flashed;

		Form(ServerPlayer player) {
			this.player = player;
			this.level = (ServerLevel) player.level();
			this.start = level.getGameTime();
		}
	}

	private static final Map<UUID, Form> FORMS = new HashMap<>();

	private Koizilla() {
	}

	// ------------------------------------------------------------------ queries

	public static boolean granted(ServerPlayer p) {
		return Benders.data(p).stat(GRANTED) > 0;
	}

	/** Gives or takes the power to transform; taking it ends a running form. */
	public static void grant(ServerPlayer p, boolean on) {
		BenderData d = Benders.data(p);
		d.setStat(GRANTED, on ? 1 : 0);
		Benders.syncData(p);
		if (!on) end(p, false);
	}

	/** True while {@code e} is a Koizilla (either side). */
	public static boolean inForm(Entity e) {
		return e instanceof net.minecraft.world.entity.player.Player && Benders.publicState(e).visual(VISUAL) == 2;
	}

	/** True while {@code e} is transforming or a Koizilla (either side). */
	public static boolean involved(Entity e) {
		return e instanceof net.minecraft.world.entity.player.Player && Benders.publicState(e).visual(VISUAL) != 0;
	}

	/** True for what nothing can freeze, hold, possess, carry or push: a Koizilla, someone becoming one, the body's pieces. */
	public static boolean unstoppable(Entity e) {
		return e instanceof KoiBody || involved(e);
	}

	/** Server: the body of a player in the form, or null. */
	public static KoizillaEntity body(Entity e) {
		Form f = e == null ? null : FORMS.get(e.getUUID());
		return f == null || f.body == null || f.body.isRemoved() ? null : f.body;
	}

	/** True if {@code target} is the Koizilla {@code owner} themselves or a piece of their body. */
	public static boolean own(Entity owner, Entity target) {
		return target == owner || (target instanceof KoiBody part && part.belongsTo(owner));
	}

	// ------------------------------------------------------------------ transforming

	/** The Koizilla key was pressed. */
	public static void request(ServerPlayer p) {
		if (FORMS.containsKey(p.getUUID())) return;
		String why = refusal(p);
		if (why != null) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.koizilla." + why));
			BendingSounds.play(p, "fail.generic");
			return;
		}
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		PlayerBender b = new PlayerBender(p);
		AbilityRunner.endAll(b, EndReason.INTERRUPTED);
		if (!b.fighting()) ServerNetworking.setFighting(p, true);
		Form f = new Form(p);
		FORMS.put(p.getUUID(), f);
		hold(p, true);
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 1));
		int swim = c.i("transformTicks"), flash = c.i("flashTicks");
		Cinematics.cutscene(p, "koizilla_transform", c.i("cutsceneTicks"));
		CutsceneGuard.protect(p, swim + flash + c.i("growTicks"));
		AnimationSync.play(p, "koizilla/transform");
		BendingSounds.play(p, "koizilla.transform", 2f);
		far(f.level, "koizilla.transform", p.position(), Vec3.ZERO, swim, p.getId());
	}

	/**
	 * Makes {@code p} the Koizilla at once, without La's swim and the light (the CI world test). Returns false if they
	 * already are one or the body could not be made.
	 */
	public static boolean becomeNow(ServerPlayer p) {
		if (FORMS.containsKey(p.getUUID())) return false;
		PlayerBender b = new PlayerBender(p);
		AbilityRunner.endAll(b, EndReason.INTERRUPTED);
		if (!b.fighting()) ServerNetworking.setFighting(p, true);
		Form f = new Form(p);
		FORMS.put(p.getUUID(), f);
		become(f, BendingConfig.get().section(CFG));
		if (f.body == null) return false;
		f.body.finishGrowing();
		return true;
	}

	/** Why {@code p} cannot transform right now (a message key), or null. */
	private static String refusal(ServerPlayer p) {
		if (!granted(p)) return "not_granted";
		if (!Benders.data(p).hasElement()) return "no_element";
		if (!p.isAlive() || p.isSpectator() || p.isPassenger() || com.avatarbending.ability.Restraints.isRestrained(p)
				|| com.avatarbending.ability.blood.Possession.involved(p) || CutsceneGuard.isProtected(p)) return "not_now";
		ServerLevel level = (ServerLevel) p.level();
		if (level.dimension() == com.avatarbending.spirit.SpiritWorld.LEVEL) return "not_here";
		// the giant needs the sky over it
		int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ());
		if (top > p.getBlockY() + 3) return "no_room";
		return null;
	}

	/** Keeps the player where they stand while La circles them. */
	private static void hold(ServerPlayer p, boolean on) {
		if (on) {
			Attr.set(p, Attributes.MOVEMENT_SPEED, STILL, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			Attr.set(p, Attributes.JUMP_STRENGTH, NO_JUMP, -1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		} else {
			Attr.clear(p, Attributes.MOVEMENT_SPEED, STILL);
			Attr.clear(p, Attributes.JUMP_STRENGTH, NO_JUMP);
		}
	}

	/** Every server tick. */
	public static void tick(MinecraftServer server) {
		if (FORMS.isEmpty()) return;
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		for (Form f : new ArrayList<>(FORMS.values())) {
			ServerPlayer p = f.player;
			if (p.isRemoved() || !p.isAlive() || p.level() != f.level) {
				end(p, false);
				continue;
			}
			long t = f.level.getGameTime() - f.start;
			int swim = c.i("transformTicks"), flash = c.i("flashTicks");
			if (f.body == null) {
				if (!f.flashed && t >= swim) {
					f.flashed = true;
					// La dives into the head: the burst of light
					Vec3 head = p.getEyePosition();
					BendingSounds.play(p, "koizilla.flash", 3f);
					far(f.level, "koizilla.flash", head, Vec3.ZERO, flash + c.i("flashFadeTicks"), p.getId());
					Cinematics.impactFrame(f.level, head, 48, 3);
					TempLights.light(f.level, head, 15, flash + c.i("flashFadeTicks"));
				}
				if (t >= swim + flash) become(f, c);
				continue;
			}
			upkeep(f, c);
		}
	}

	/** Out of the light: the body rises with the player in its chest. */
	private static void become(Form f, ConfigTree.Section c) {
		ServerPlayer p = f.player;
		KoizillaEntity body = ModEntities.KOIZILLA.create(f.level, EntitySpawnReason.TRIGGERED);
		if (body == null) {
			end(p, false);
			return;
		}
		PlayerBender b = new PlayerBender(p);
		body.init(b, Abilities.KOI_FISTS, false);
		body.setup(c.f("height"));
		body.setPos(p.getX(), p.getY() + 0.9, p.getZ());
		body.setYRot(p.getYRot());
		f.level.addFreshEntity(body);
		f.body = body;
		hold(p, false);
		AnimationSync.stop(p, "full");
		p.startRiding(body, true, true);
		// the giant's health: the same share of a far bigger whole
		float share = p.getHealth() / Math.max(1f, p.getMaxHealth());
		Attr.set(p, Attributes.MAX_HEALTH, HEALTH, c.d("bonusHealth"), AttributeModifier.Operation.ADD_VALUE);
		p.setHealth(Math.max(1f, share * p.getMaxHealth()));
		p.removeEffect(ModEffects.BURN_OUT);
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 2).withAvatarState(true));
		AbilityRunner.forceStart(b, Abilities.KOI_FISTS, false, false, false);
		BendingSounds.play(p, "koizilla.rise", 4f);
		Cinematics.shake(f.level, p.position(), c.d("farRadius") * 0.5, 0.8f, c.i("growTicks") + 10);
		far(f.level, "koizilla.rise", p.position(), Vec3.ZERO, c.f("height"), p.getId());
	}

	/** While the form lasts: the player stays in the chest, in fighting mode, with the fists ready, and heals slowly. */
	private static void upkeep(Form f, ConfigTree.Section c) {
		ServerPlayer p = f.player;
		if (f.body.isRemoved()) {
			end(p, false);
			return;
		}
		if (p.getVehicle() != f.body) {
			// thrown off (a teleport, another mod): back into the chest, or the form ends
			if (++f.unmounted > 20 || !p.startRiding(f.body, true, true)) {
				if (f.unmounted > 20) end(p, false);
				return;
			}
		} else f.unmounted = 0;
		PlayerBender b = new PlayerBender(p);
		if (!b.fighting()) ServerNetworking.setFighting(p, true);
		if (!AbilityRunner.isActive(b, Abilities.KOI_FISTS.id())) AbilityRunner.forceStart(b, Abilities.KOI_FISTS, false, false, false);
		if (f.level.getGameTime() % 20 == 0 && p.getHealth() < p.getMaxHealth()) p.heal(c.f("healPerSecond"));
	}

	/** A sneak press of a Koizilla: the third within {@code shiftWindowTicks} ends the form. */
	public static void sneak(ServerPlayer p) {
		Form f = FORMS.get(p.getUUID());
		if (f == null || f.body == null) return;
		long now = f.level.getGameTime();
		ConfigTree.Section c = BendingConfig.get().section(CFG);
		int need = Math.max(1, Math.min(f.sneaks.length, c.i("shiftPresses")));
		System.arraycopy(f.sneaks, 1, f.sneaks, 0, f.sneaks.length - 1);
		f.sneaks[f.sneaks.length - 1] = now;
		if (now - f.sneaks[f.sneaks.length - need] <= c.i("shiftWindowTicks")) end(p, true);
	}

	// ------------------------------------------------------------------ ending

	/**
	 * Ends the form (or a transformation that has not finished): everything the giant was doing stops, the body melts
	 * away and the player stands on the ground under it again. {@code show}: with its sound and splash.
	 */
	public static void end(ServerPlayer p, boolean show) {
		Form f = FORMS.remove(p.getUUID());
		if (f == null) return;
		AbilityRunner.endAll(new PlayerBender(p), EndReason.INTERRUPTED);
		Domains.closeOf(p.getUUID());
		IceSpikes.endOf(p.getUUID());
		hold(p, false);
		KoizillaEntity body = f.body;
		if (body != null) {
			Vec3 at = body.position();
			double foot = body.baseY(1f);
			if (!body.isRemoved()) body.dissolve();
			if (p.getVehicle() == body) p.stopRiding();
			if (!p.isRemoved() && p.isAlive() && p.level() == f.level) {
				// down to the ground the giant stood on (or the water it swam in)
				double y = ground(f.level, at.x, Math.max(foot, f.level.getMinY() + 1), at.z, body.swimming() ? body.waterY() : foot);
				p.teleportTo(at.x, y, at.z);
				p.resetFallDistance();
				FallGuard.grant(p, 100);
			}
			float share = p.getHealth() / Math.max(1f, p.getMaxHealth());
			Attr.clear(p, Attributes.MAX_HEALTH, HEALTH);
			if (p.isAlive()) p.setHealth(Math.max(1f, Math.min(p.getMaxHealth(), share * p.getMaxHealth())));
			if (show) {
				BendingSounds.play(f.level, at, "koizilla.revert", 3f);
				far(f.level, "koizilla.revert", new Vec3(at.x, foot, at.z), Vec3.ZERO, body.fullHeight(), p.getId());
			}
		} else {
			AnimationSync.stop(p, "full");
			CutsceneGuard.release(p);
		}
		Attr.clear(p, Attributes.MAX_HEALTH, HEALTH);
		Benders.setPublic(p, Benders.publicState(p).withVisual(VISUAL, 0));
		Benders.refreshPublic(p);
	}

	/** Where to stand in a column: on top of whatever is highest there (the ground, or the water's surface); {@code fallback} where it is not loaded. */
	private static double ground(ServerLevel level, double x, double from, double z, double fallback) {
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(net.minecraft.util.Mth.floor(x), 0, net.minecraft.util.Mth.floor(z));
		if (!level.isLoaded(pos)) return fallback;
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ());
	}

	/** A player logs out or dies. */
	public static void forget(ServerPlayer p) {
		end(p, false);
	}

	/** The server stops: every form ends, so nobody is saved as a giant. */
	public static void clear() {
		for (Form f : new ArrayList<>(FORMS.values())) end(f.player, false);
		FORMS.clear();
		Domains.clear();
		IceSpikes.clear();
	}

	// ------------------------------------------------------------------ helpers for the moves

	/** Sends a burst to everyone within {@code koizilla.farRadius}: the giant is seen from far away. */
	public static void far(ServerLevel level, String id, Vec3 pos, Vec3 dir, float scale, int color) {
		ServerNet.sendAround(level, pos, BendingConfig.get().d(CFG + ".farRadius"), new Payloads.Fx(id, pos.x, pos.y, pos.z, (float) dir.x,
				(float) dir.y, (float) dir.z, scale, color, level.getRandom().nextInt()));
	}

	/** Start check of every Koizilla move. */
	public static String check(com.avatarbending.bender.Bender b) {
		return inForm(b.entity()) && body(b.entity()) != null ? null : "koizilla_only";
	}

	/** True if {@code e} can be hurt, grabbed or thrown by the Koizilla {@code owner}. */
	public static boolean target(LivingEntity owner, LivingEntity e) {
		return e.isAlive() && !e.isSpectator() && !own(owner, e) && !CutsceneGuard.isProtected(e) && e.getVehicle() != body(owner);
	}
}
