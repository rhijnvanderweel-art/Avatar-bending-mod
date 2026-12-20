package com.avatarbending.trials;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.EndReason;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.Progression;
import com.avatarbending.block.TrialVeilBlock;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.entity.TrialOrb;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.spirit.Meditation;
import com.avatarbending.talk.Talk;
import com.avatarbending.world.Scheduler;

/**
 * The Avatar trials (decision 135): what the Potion of Trials starts. Drinking it takes everything the player carries
 * (and every effect on them) into keeping and brings them into their own instance of the trials dimension
 * ({@code avatarbending:trials}): the hall, an old, holy square room with four gates, where the white orb greets them
 * after a moment ({@code greetDelayTicks}) with a conversation they cannot walk away from. Saying no takes them home
 * with their things (the potion is gone, the dragon egg goes back onto the End's fountain); saying yes opens the gates.
 * Each gate leads to one trial ({@link AirTrial}, {@link WaterTrial}, {@link EarthTrial}, {@link FireTrial}); a passed
 * trial's gate is sealed. In every trial the orb waits at the start: talking to it leaves the trial for the hall or
 * quits the trials. When all four are passed the player goes home with their things as the Avatar: bending exp back to
 * zero, their old element their main one (its passive and its first ability).
 * <p>
 * The rules while in the trials: no bending, no building, breaking or using blocks (creative or not), no hunger, no
 * harm but the kind nothing stops ({@code /kill}); dying, logging out or a restart bring the player back to their hall,
 * their progress and their things kept (the progress of the trial they were in is not). What the air trial lends never
 * leaves it ({@link TrialGear}). Positions come from {@link TrialLayout}; the rooms are placed from their templates
 * whenever a player goes in, so they are always fresh.
 * <p>
 * The classic jars (decision 137) have no trials: a potion is refused there and kept, and a player saved inside the
 * trials by another jar is sent home with their things ({@link #available}).
 */
public final class Trials {
	/** The trials' achievement events (decision 135): the Potion of Trials drunk, "trial_passed.<trial>" for each trial, all four. */
	private static final String TRIALS_BEGIN = "trials_entered";
	private static final String TRIAL_PASSED = "trial_passed";
	private static final String AVATAR_REBORN = "trials_avatar";

	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, AvatarBending.id("trials"));
	/** The four trials, in the order the hall lists its gates. */
	public static final List<String> TRIALS = List.of("air", "water", "earth", "fire");

	/** The trial each player is playing (not saved: a trial starts over). */
	private static final Map<UUID, TrialSession> SESSIONS = new HashMap<>();
	/** Each player's orb (one at a time). */
	private static final Map<UUID, TrialOrb> ORBS = new HashMap<>();
	/** When the orb's greeting opens (game time), for players in the hall who have not answered it. */
	private static final Map<UUID, Long> GREET_AT = new HashMap<>();
	/** Which conversation with the orb is open: "intro", "hall", "trial" or "info". */
	private static final Map<UUID, String> TALKING = new HashMap<>();
	/** Players who closed the greeting without answering (the orb remarks on it). */
	private static final Set<UUID> SNUBBED = new HashSet<>();
	/** The orb's explanation of the trial just started, shown above the hotbar line by line. */
	private static final Map<UUID, Explanation> EXPLAIN = new HashMap<>();
	/** Players the air trial's course is being looked for (the search runs in the background). */
	static final Set<UUID> SEARCHING = new HashSet<>();
	/** Where each player's orb belongs: it is made again there if it goes without being sent away ({@link #keepOrb}). */
	private static final Map<UUID, OrbSpot> ORB_SPOTS = new HashMap<>();
	/** The room of the trials' dimension each player's chunk ticket keeps loaded ({@link #holdRoom}). */
	private static final Map<UUID, RoomHold> HOLDS = new HashMap<>();

	private record Explanation(String trial, long start) {
	}

	private record OrbSpot(ResourceKey<Level> level, String room, Vec3 at) {
	}

	private record RoomHold(ChunkPos center, int radius) {
	}

	private Trials() {
	}

	// ================================================================== who is where

	public static TrialState state(Player p) {
		return p.getAttachedOrCreate(TrialsRegistry.TRIAL_STATE);
	}

	/** In the trials now, wherever (the trials' rooms or the air trial's course out in the overworld). Server only. */
	public static boolean active(Player p) {
		return p.hasAttached(TrialsRegistry.TRIAL_STATE) && state(p).active;
	}

	public static boolean inTrialsLevel(Entity e) {
		return e.level().dimension() == LEVEL;
	}

	/** The player's orb, wherever it waits (null when they have none). */
	public static TrialOrb orbOf(Player p) {
		return ORBS.get(p.getUUID());
	}

	/** Whether a course for the player's trial of air is being looked for. */
	public static boolean searching(Player p) {
		return SEARCHING.contains(p.getUUID());
	}

	public static boolean inAirTrial(Player p) {
		TrialSession s = SESSIONS.get(p.getUUID());
		return s != null && "air".equals(s.trial());
	}

	public static ServerLevel level(MinecraftServer server) {
		return server.getLevel(LEVEL);
	}

	/**
	 * Whether the trials are here at all: their layout loaded and their dimension made. Not in the classic jars (decision
	 * 137), nor when a data pack took them away; a player saved inside them by another jar is then sent home.
	 */
	static boolean available(MinecraftServer server) {
		return TrialLayout.loaded() && level(server) != null;
	}

	static ConfigTree.Section cfg() {
		return BendingConfig.get().section("trials");
	}

	/** An element's colour, for the gates' and the orb's light. */
	static int color(String trial) {
		return switch (trial) {
			case "air" -> 0xFFE6A8;
			case "water" -> 0x5FB8FF;
			case "earth" -> 0x7FD36A;
			case "fire" -> 0xFF6A2A;
			default -> 0xFFFFFF;
		};
	}

	// ================================================================== the potion

	/** Why a player cannot go in now (a lang key under {@code message.avatarbending.trials.}), or null. */
	private static String refusal(ServerPlayer p) {
		if (!available(p.level().getServer())) return "missing";
		if (active(p) || inTrialsLevel(p)) return "already_in";
		BenderData d = Benders.data(p);
		if (!d.hasElement()) return "no_element";
		if (d.element() == Element.AVATAR) return "already_avatar";
		// a transformation of another extension leaves no hands for the bottle (decision 138: the Koizilla's)
		if (com.avatarbending.ability.blood.Possession.involved(p) || com.avatarbending.extension.Extensions.handsTaken(p)
				|| com.avatarbending.combat.CutsceneGuard.isProtected(p)) return "not_now";
		return null;
	}

	/**
	 * The Potion of Trials was drunk. If the player may go in, the bottle is used up (before their things are taken into
	 * keeping, so it is not among them) and they are taken to their hall; otherwise they are told why and keep it.
	 */
	public static void drink(ServerPlayer p, ItemStack stack) {
		String why = refusal(p);
		if (why != null) {
			if ("missing".equals(why)) AvatarBending.LOGGER.error("The trials cannot open: their layout or dimension {} is missing", LEVEL.identifier());
			p.sendOverlayMessage(Component.translatable("message.avatarbending.trials." + why));
			BendingSounds.play(p, "trials.refuse");
			return;
		}
		MinecraftServer server = p.level().getServer();
		stack.shrink(1);
		TrialState s = state(p);
		if (s.instance < 0) s.instance = Saved.of(server).allocate();
		s.clear();
		s.active = true;
		s.room = "hall";
		s.element = Benders.data(p).element().id();
		s.back = new TrialState.Return(p.level().dimension(), p.position(), p.getYRot(), p.getXRot());
		Fx.send((ServerLevel) p.level(), "trials.orb", p.position().add(0, 1, 0), Vec3.ZERO, 1.6f, 0xFFFFFF);
		BendingSounds.play(p, "trials.drink");
		AbilityRunner.endAll(p, EndReason.INTERRUPTED);
		Meditation.stop(p);
		if (Benders.runtime(p).fighting()) ServerNetworking.setFighting(p, false);
		p.stopRiding();
		p.stopFallFlying();
		stow(p, s);
		p.setAttached(TrialsRegistry.TRIAL_STATE, s);
		AvatarBending.LOGGER.info("{} drank the Potion of Trials (instance {})", p.getName().getString(), s.instance);
		enterHall(p, true);
		Achievements.fire(p, TRIALS_BEGIN);
	}

	/** Takes everything the player carries, and every effect on them, into keeping. */
	private static void stow(ServerPlayer p, TrialState s) {
		Inventory inv = p.getInventory();
		List<ItemStack> items = new ArrayList<>(inv.getContainerSize());
		for (int k = 0; k < inv.getContainerSize(); k++) items.add(inv.getItem(k).copy());
		s.items = items;
		inv.clearContent();
		List<MobEffectInstance> effects = new ArrayList<>();
		for (MobEffectInstance e : List.copyOf(p.getActiveEffects())) effects.add(new MobEffectInstance(e));
		s.effects = effects;
		p.removeAllEffects();
		p.clearFire();
		p.containerMenu.broadcastChanges();
	}

	/** Gives back what was kept. Anything else they hold now (never much) is kept too, after their own things. */
	private static void unstow(ServerPlayer p, TrialState s) {
		TrialGear.strip(p);
		Inventory inv = p.getInventory();
		List<ItemStack> extra = new ArrayList<>();
		for (int k = 0; k < inv.getContainerSize(); k++) {
			if (!inv.getItem(k).isEmpty()) extra.add(inv.getItem(k).copy());
		}
		inv.clearContent();
		for (int k = 0; k < s.items.size(); k++) {
			ItemStack stack = s.items.get(k);
			if (stack.isEmpty()) continue;
			if (k < inv.getContainerSize()) inv.setItem(k, stack.copy());
			else extra.add(stack.copy());
		}
		for (ItemStack stack : extra) {
			if (!inv.add(stack)) p.spawnAtLocation((ServerLevel) p.level(), stack);
		}
		for (MobEffectInstance e : s.effects) p.addEffect(new MobEffectInstance(e));
		s.items = new ArrayList<>();
		s.effects = new ArrayList<>();
		p.containerMenu.broadcastChanges();
	}

	// ================================================================== the rooms

	/** Places a room of the player's instance from its template (the room is then as new). */
	static boolean place(ServerLevel level, int instance, String room) {
		TrialLayout.Room r = TrialLayout.room(room);
		Optional<StructureTemplate> template = r == null ? Optional.empty() : level.getServer().getStructureTemplateManager().get(r.template());
		if (template.isEmpty()) {
			AvatarBending.LOGGER.error("The trials' room {} has no template", room);
			return false;
		}
		BlockPos origin = TrialLayout.origin(instance, room);
		template.get().placeInWorld(level, origin, origin, new StructurePlaceSettings(), level.getRandom(), Block.UPDATE_CLIENTS);
		return true;
	}

	/** A box of a room's layout ({@code key} under the room, or a path like "gates.air.box") in the world. */
	static AABB box(int instance, String room, JsonArray box) {
		return TrialLayout.Box.of(box).world(TrialLayout.origin(instance, room));
	}

	static JsonObject gate(String trial) {
		return TrialLayout.room("hall").json().getAsJsonObject("gates").getAsJsonObject(trial);
	}

	static BlockPos at(int instance, String room, JsonArray xyz) {
		return TrialLayout.origin(instance, room).offset(xyz.get(0).getAsInt(), xyz.get(1).getAsInt(), xyz.get(2).getAsInt());
	}

	/** The hall's gates as the player's progress has them: closed before they agree, then open, sealed when passed. */
	static void setGates(ServerLevel level, TrialState s) {
		for (String trial : TRIALS) {
			TrialVeilBlock.Gate want = s.passed(trial) ? TrialVeilBlock.Gate.SEALED : s.accepted ? TrialVeilBlock.Gate.OPEN : TrialVeilBlock.Gate.CLOSED;
			JsonArray plane = gate(trial).getAsJsonArray("plane");
			BlockPos a = at(s.instance, "hall", plane.get(0).getAsJsonArray()), b = at(s.instance, "hall", plane.get(1).getAsJsonArray());
			for (BlockPos q : BlockPos.betweenClosed(a, b)) {
				BlockState st = level.getBlockState(q);
				if (st.is(TrialBlocks.TRIAL_VEIL) && st.getValue(TrialVeilBlock.GATE) != want) {
					level.setBlock(q, st.setValue(TrialVeilBlock.GATE, want), Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	private static Vec3 seal(int instance, String trial) {
		return Vec3.atCenterOf(at(instance, "hall", gate(trial).getAsJsonArray("seal")));
	}

	static void teleport(ServerPlayer p, ServerLevel level, Vec3 pos, float yaw, float pitch) {
		p.stopFallFlying();
		p.teleport(new TeleportTransition(level, pos, Vec3.ZERO, yaw, pitch, TeleportTransition.DO_NOTHING));
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
	}

	/** Back to the start of a room of the player's instance. */
	static void toStart(ServerPlayer p, String room) {
		TrialState s = state(p);
		TrialLayout.Room r = TrialLayout.room(room);
		teleport(p, level(p.level().getServer()), TrialLayout.world(s.instance, room, r.start()), r.startYaw(), 0f);
	}

	/**
	 * Brings the player into their hall. {@code arriving}: they come from outside (the potion, a join, a respawn) and the
	 * hall is placed again first; otherwise they come back from a trial.
	 */
	static void enterHall(ServerPlayer p, boolean arriving) {
		TrialState s = state(p);
		ServerLevel level = level(p.level().getServer());
		endSession(p);
		boolean wasHere = inTrialsLevel(p);
		holdRoom(p, level, s.instance, "hall");
		if (arriving) place(level, s.instance, "hall");
		s.room = "hall";
		setGates(level, s);
		toStart(p, "hall");
		if (arriving || !wasHere) ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", List.of("enter")));
		TrialLayout.Room r = TrialLayout.room("hall");
		spawnOrb(p, level, "hall", TrialLayout.world(s.instance, "hall", r.orb()));
		BendingSounds.play(p, "trials.arrive");
		if (!s.accepted) GREET_AT.put(p.getUUID(), p.level().getGameTime() + cfg().i("greetDelayTicks"));
	}

	/**
	 * Keeps a room of the player's instance loaded while they are in it. A teleport within a level moves the player's
	 * own chunk ticket only once their client has answered it; until then the room they were put in (256 blocks from
	 * the last) was held only by the one-tick tickets of placing it, its chunks unloaded, and the orb went with them, as
	 * it is never saved (the in-game pictures showed no orb at all). Renewed every two seconds while they are in the
	 * room ({@link #tickPlayer}); it runs out by itself 100 ticks after that stops, and goes at once when they leave.
	 */
	static void holdRoom(ServerPlayer p, ServerLevel level, int instance, String room) {
		TrialLayout.Room r = TrialLayout.room(room);
		if (r == null) return;
		BlockPos o = TrialLayout.origin(instance, room);
		int x0 = o.getX() >> 4, z0 = o.getZ() >> 4;
		int x1 = (o.getX() + r.size().getX() - 1) >> 4, z1 = (o.getZ() + r.size().getZ() - 1) >> 4;
		int cx = Math.floorDiv(x0 + x1, 2), cz = Math.floorDiv(z0 + z1, 2);
		// every chunk of the room within the ticket's reach, one more round it
		int radius = Math.max(Math.max(cx - x0, x1 - cx), Math.max(cz - z0, z1 - cz)) + 1;
		RoomHold hold = new RoomHold(new ChunkPos(cx, cz), radius);
		RoomHold old = HOLDS.put(p.getUUID(), hold);
		if (old != null && !old.equals(hold)) level.getChunkSource().removeTicketWithRadius(TrialsRegistry.TRIAL_TICKET, old.center(), old.radius());
		level.getChunkSource().addTicketWithRadius(TrialsRegistry.TRIAL_TICKET, hold.center(), hold.radius());
	}

	/** The player's room is no longer held (they left the trials, or went out to the air trial's course). */
	private static void releaseRoom(MinecraftServer server, UUID id) {
		RoomHold old = HOLDS.remove(id);
		ServerLevel level = level(server);
		if (old != null && level != null) level.getChunkSource().removeTicketWithRadius(TrialsRegistry.TRIAL_TICKET, old.center(), old.radius());
	}

	/** Puts the player's orb at a spot (their old orb, wherever it was, goes), with a flash and its chime. */
	static TrialOrb spawnOrb(ServerPlayer p, ServerLevel level, String room, Vec3 at) {
		TrialOrb orb = placeOrb(p, level, room, at);
		Vec3 middle = at.add(0, orb.getBbHeight() * 0.5, 0);
		Fx.send(level, "trials.orb", middle, Vec3.ZERO, 1f, 0xFFFFFF);
		BendingSounds.play(level, middle, "trials.orb_appear", 1f);
		return orb;
	}

	/** The orb itself, made and put at its spot, its chunk loaded first (an orb put in a chunk that is not waits unseen). */
	private static TrialOrb placeOrb(ServerPlayer p, ServerLevel level, String room, Vec3 at) {
		dropOrb(p.getUUID());
		BlockPos spot = BlockPos.containing(at);
		level.getChunk(spot.getX() >> 4, spot.getZ() >> 4);
		TrialOrb orb = new TrialOrb(TrialsRegistry.TRIAL_ORB, level);
		orb.setup(p.getUUID(), room);
		orb.setPos(at.x, at.y, at.z);
		if (!level.addFreshEntity(orb)) AvatarBending.LOGGER.warn("Trial orb of {} could not be added in {}", p.getName().getString(), room);
		ORBS.put(p.getUUID(), orb);
		ORB_SPOTS.put(p.getUUID(), new OrbSpot(level.dimension(), room, at));
		return orb;
	}

	/**
	 * Makes the player's orb again where it belongs if it went without being sent away: an orb is never saved, so a chunk
	 * unloading under it takes it for good. Quietly: no flash, no chime. Checked every second.
	 */
	private static void keepOrb(ServerPlayer p) {
		UUID id = p.getUUID();
		OrbSpot spot = ORB_SPOTS.get(id);
		TrialOrb orb = ORBS.get(id);
		if (spot == null || (orb != null && !orb.isRemoved())) return;
		ServerLevel level = (ServerLevel) p.level();
		if (level.dimension() != spot.level() || !level.isLoaded(BlockPos.containing(spot.at()))) return;
		AvatarBending.LOGGER.info("Trial orb of {} was gone ({}): made again in {}", p.getName().getString(),
				orb == null ? "none" : orb.getRemovalReason(), spot.room());
		placeOrb(p, level, spot.room(), spot.at());
	}

	private static void dropOrb(UUID id) {
		ORB_SPOTS.remove(id);
		TrialOrb orb = ORBS.remove(id);
		if (orb != null && !orb.isRemoved()) orb.discard();
	}

	/** Whether an orb is still its player's (an orb that is not goes away by itself). */
	public static boolean orbWanted(TrialOrb orb) {
		return orb.owner() != null && ORBS.get(orb.owner()) == orb;
	}

	private static void orbTalking(UUID id, boolean talking) {
		TrialOrb orb = ORBS.get(id);
		if (orb != null && !orb.isRemoved()) orb.setTalking(talking);
	}

	// ================================================================== the orb's words

	private static void openTalk(ServerPlayer p, String which, List<String> lines, List<String> options) {
		TALKING.put(p.getUUID(), which);
		orbTalking(p.getUUID(), true);
		Talk.open(p, "trial_orb", lines, options);
	}

	/** The greeting: the player's things are safe, this is the Avatar's trial, will they take it? */
	private static void openIntro(ServerPlayer p) {
		boolean snubbed = SNUBBED.contains(p.getUUID());
		List<String> lines = snubbed ? List.of("snubbed", "intro_3", "intro_4", "intro_5")
				: List.of("intro_1", "intro_2", "intro_3", "intro_4", "intro_5");
		openTalk(p, "intro", lines, List.of("yes", "no"));
		BendingSounds.play(p, "trials.orb_giggle");
	}

	/** A right click on an orb. */
	public static void talkToOrb(ServerPlayer p, TrialOrb orb) {
		if (!p.getUUID().equals(orb.owner())) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.not_your_orb"));
			return;
		}
		if (!active(p)) return;
		TrialState s = state(p);
		BendingSounds.play(p, "trials.orb_giggle");
		if ("hall".equals(orb.room())) {
			if (!s.accepted) {
				GREET_AT.remove(p.getUUID());
				openIntro(p);
				return;
			}
			String line = s.done.isEmpty() ? "hall_none" : "hall_some;" + s.done.size();
			openTalk(p, "hall", List.of(line), List.of("stay", "quit"));
			return;
		}
		openTalk(p, "trial", List.of("menu_" + orb.room()), List.of("exit", "quit", "stay"));
	}

	/** The player's answer to the orb ({@link Talk#choose}). */
	public static void choose(ServerPlayer p, String choice) {
		String which = TALKING.remove(p.getUUID());
		orbTalking(p.getUUID(), false);
		if (which == null || !active(p)) return;
		switch (which) {
			case "intro" -> {
				if ("yes".equals(choice)) accept(p);
				else if ("no".equals(choice)) decline(p);
				else {
					// walked away from the greeting: the orb is not done with you
					SNUBBED.add(p.getUUID());
					GREET_AT.put(p.getUUID(), p.level().getGameTime() + cfg().i("regreetDelayTicks"));
				}
			}
			case "hall" -> {
				if ("quit".equals(choice)) quit(p);
			}
			case "trial" -> {
				if ("exit".equals(choice) && !"hall".equals(state(p).room)) {
					BendingSounds.play(p, "trials.reset");
					enterHall(p, false);
					p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.exited"));
				} else if ("quit".equals(choice)) {
					quit(p);
				}
			}
			default -> {
			}
		}
	}

	private static void accept(ServerPlayer p) {
		TrialState s = state(p);
		s.accepted = true;
		SNUBBED.remove(p.getUUID());
		GREET_AT.remove(p.getUUID());
		ServerLevel level = (ServerLevel) p.level();
		setGates(level, s);
		for (String trial : TRIALS) {
			Vec3 at = seal(s.instance, trial);
			Fx.send(level, "trials.gate", at, Vec3.ZERO, 1f, color(trial));
			BendingSounds.play(level, at, "trials.gates_open", 1f);
		}
		openTalk(p, "info", List.of("accepted_1", "accepted_2"), List.of("go"));
	}

	/** Said no to the greeting: home, things and all; the potion is spent and the egg goes back. */
	private static void decline(ServerPlayer p) {
		BendingSounds.play(p, "trials.decline");
		leave(p);
		DragonEgg.respawn(p.level().getServer());
		p.sendSystemMessage(Component.translatable("message.avatarbending.trials.declined"));
	}

	/** Gave up through the orb: home, things and all; the potion is spent and the egg goes back. */
	static void quit(ServerPlayer p) {
		BendingSounds.play(p, "trials.decline");
		leave(p);
		DragonEgg.respawn(p.level().getServer());
		p.sendSystemMessage(Component.translatable("message.avatarbending.trials.quit"));
	}

	/** Whether the orb is still explaining the trial above the hotbar (a trial's own messages wait for it). */
	static boolean explaining(ServerPlayer p) {
		return EXPLAIN.containsKey(p.getUUID());
	}

	/** The orb's explanation of a trial, above the hotbar (the player keeps moving). */
	static void explain(ServerPlayer p, String trial) {
		EXPLAIN.put(p.getUUID(), new Explanation(trial, p.level().getGameTime()));
		orbTalking(p.getUUID(), true);
	}

	private static void explainTick(ServerPlayer p, TrialState s, long now) {
		Explanation e = EXPLAIN.get(p.getUUID());
		if (e == null) return;
		int per = Math.max(20, cfg().i("explainLineTicks"));
		long t = now - e.start();
		int line = (int) (t / per);
		if (!e.trial().equals(s.room) || line >= 3) {
			EXPLAIN.remove(p.getUUID());
			orbTalking(p.getUUID(), false);
			return;
		}
		// sent twice per line: one message fades after three seconds
		if (t % per == 0 || t % per == per / 2) {
			p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.explain." + e.trial() + "." + (line + 1)));
		}
	}

	// ================================================================== the trials

	/** Through a gate. */
	private static void startTrial(ServerPlayer p, String trial) {
		TrialState s = state(p);
		TALKING.remove(p.getUUID());
		GREET_AT.remove(p.getUUID());
		Fx.send((ServerLevel) p.level(), "trials.gate", p.position().add(0, 1, 0), Vec3.ZERO, 1.3f, color(trial));
		BendingSounds.play(p, "trials.gate_through");
		if ("air".equals(trial)) {
			// the course is looked for out in the overworld, where nothing is generated yet; the player waits meanwhile
			AirTrial.search(p);
			return;
		}
		ServerLevel level = level(p.level().getServer());
		holdRoom(p, level, s.instance, trial);
		if (!place(level, s.instance, trial)) return;
		s.room = trial;
		TrialLayout.Room r = TrialLayout.room(trial);
		toStart(p, trial);
		ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", List.of("enter")));
		spawnOrb(p, level, trial, TrialLayout.world(s.instance, trial, r.orb()));
		TrialSession session = switch (trial) {
			case "water" -> new WaterTrial(p, s.instance);
			case "earth" -> new EarthTrial(p, s.instance);
			default -> new FireTrial(p, s.instance);
		};
		SESSIONS.put(p.getUUID(), session);
		explain(p, trial);
	}

	/** The air trial's course is ready: the session takes over (the player is out in the overworld now). */
	static void airStarted(ServerPlayer p, AirTrial session) {
		TrialState s = state(p);
		releaseRoom(p.level().getServer(), p.getUUID()); // the course keeps its own chunks loaded
		s.room = "air";
		SESSIONS.put(p.getUUID(), session);
		explain(p, "air");
	}

	/** No course was found for the air trial: the player stays in the hall and may try again. */
	static void airFailed(ServerPlayer p) {
		toStart(p, "hall");
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.air.no_sky"));
	}

	/** A trial passed: back to the hall (its gate sealed), or, with all four, out as the Avatar. */
	static void passTrial(ServerPlayer p, String trial) {
		TrialState s = state(p);
		endSession(p);
		if (!s.done.contains(trial)) s.done.add(trial);
		p.setAttached(TrialsRegistry.TRIAL_STATE, s);
		Achievements.fire(p, TRIAL_PASSED + "." + trial);
		if (s.done.containsAll(TRIALS)) {
			becomeAvatar(p);
			return;
		}
		enterHall(p, false);
		ServerLevel level = (ServerLevel) p.level();
		Vec3 at = seal(s.instance, trial);
		Fx.send(level, "trials.gate", at, Vec3.ZERO, 1.6f, color(trial));
		BendingSounds.play(level, at, "trials.seal", 1f);
		BendingSounds.play(p, "trials.trial_done");
		p.sendSystemMessage(Component.translatable("message.avatarbending.trials.passed",
				Component.translatable("trial.avatarbending." + trial), s.done.size(), TRIALS.size()));
		p.sendOverlayMessage(Component.translatable("message.avatarbending.trials.orb_cheer." + trial));
	}

	/** All four passed: home as the Avatar, starting over, the old element at heart. */
	private static void becomeAvatar(ServerPlayer p) {
		TrialState s = state(p);
		Element old;
		try {
			old = Element.byName(s.element);
		} catch (IllegalArgumentException ex) {
			old = null;
		}
		leave(p);
		BenderData d = Benders.data(p);
		boolean blue = old == Element.FIRE && d.blueFire();
		// exp first: the new Avatar's slots open from nothing
		d.setExp(0);
		ElementService.assign(p, Element.AVATAR);
		if (old != null && old != Element.AVATAR) Progression.chooseAvatarSlot(p, 1, old.id());
		if (blue) d.setBlueFire(true); // a blue flame stays blue
		Benders.syncData(p);
		Benders.refreshPublic(p);
		ServerNet.send(p, new Payloads.Unlock("notice", "avatar_trials"));
		Achievements.fire(p, AVATAR_REBORN);
		Fx.send((ServerLevel) p.level(), "trials.avatar", p.position().add(0, 1, 0), Vec3.ZERO, 2f, 0xFFFFFF);
		BendingSounds.play(p, "trials.avatar");
		p.sendSystemMessage(Component.translatable("message.avatarbending.trials.avatar",
				old == null ? Component.literal("?") : Component.translatable(old.translationKey())));
		AvatarBending.LOGGER.info("{} passed the Avatar trials", p.getName().getString());
		if (cfg().b("eggReturnsAfterAvatar")) DragonEgg.respawn(p.level().getServer());
	}

	private static void endSession(ServerPlayer p) {
		TrialSession session = SESSIONS.remove(p.getUUID());
		if (session != null) session.end();
		EXPLAIN.remove(p.getUUID());
		TrialGear.strip(p);
	}

	/** Out of the trials, however: things and effects back, home to where the potion was drunk; the attempt is over. */
	static void leave(ServerPlayer p) {
		UUID id = p.getUUID();
		TrialState s = state(p);
		endSession(p);
		SEARCHING.remove(id);
		dropOrb(id);
		releaseRoom(p.level().getServer(), id);
		GREET_AT.remove(id);
		TALKING.remove(id);
		SNUBBED.remove(id);
		unstow(p, s);
		TrialState.Return back = s.back;
		s.clear();
		p.setAttached(TrialsRegistry.TRIAL_STATE, s);
		MinecraftServer server = p.level().getServer();
		ServerLevel target = back == null ? null : server.getLevel(back.dimension());
		p.stopFallFlying();
		if (target != null && target != level(server)) {
			p.teleport(new TeleportTransition(target, back.pos(), Vec3.ZERO, back.yaw(), back.pitch(), TeleportTransition.DO_NOTHING));
		} else {
			p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
		}
		p.setDeltaMovement(Vec3.ZERO);
		p.resetFallDistance();
		ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", List.of("leave")));
		Fx.send((ServerLevel) p.level(), "trials.orb", p.position().add(0, 1, 0), Vec3.ZERO, 1.4f, 0xFFFFFF);
		BendingSounds.play(p, "trials.arrive");
	}

	// ================================================================== every tick

	public static void tick(MinecraftServer server) {
		DragonEgg.returnLost(server);
		for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) {
			if (active(p)) tickPlayer(p);
			// what the air trial lends never leaves it
			else if (p.tickCount % 40 == 0 && TrialGear.strip(p)) AvatarBending.LOGGER.info("Took trial gear from {}", p.getName().getString());
		}
	}

	private static void tickPlayer(ServerPlayer p) {
		if (!available(p.level().getServer())) {
			// the trials are gone (a classic jar playing a world where someone was in them, decision 137, or a data pack
			// removed): home with their things, before anything here reaches for the missing rooms
			leave(p);
			return;
		}
		TrialState s = state(p);
		UUID id = p.getUUID();
		long now = p.level().getGameTime();
		// the trials keep you fed: there is nothing to eat in them
		if (now % 20 == 0) {
			p.getFoodData().setFoodLevel(20);
			p.getFoodData().setSaturation(5f);
		}
		explainTick(p, s, now);
		if (now % 20 == 0) keepOrb(p);
		// the room they are in stays loaded (the air trial's course out in the overworld holds its own)
		if (now % 40 == 0 && inTrialsLevel(p) && TrialLayout.room(s.room) != null) holdRoom(p, (ServerLevel) p.level(), s.instance, s.room);
		TrialSession session = SESSIONS.get(id);
		if (session != null) {
			session.tick();
			return;
		}
		if (SEARCHING.contains(id)) return; // waits by the air gate while its course is looked for
		if (!inTrialsLevel(p) || !"hall".equals(s.room)) {
			// somewhere a trial player should not be (a command, a lost session): back to the hall
			enterHall(p, !inTrialsLevel(p));
			return;
		}
		if (p.getY() < TrialLayout.origin(s.instance, "hall").getY() - 8) {
			toStart(p, "hall");
			return;
		}
		Long greet = GREET_AT.get(id);
		if (greet != null && now >= greet && !s.accepted) {
			GREET_AT.remove(id);
			openIntro(p);
		}
		if (!s.accepted) return;
		AABB body = p.getBoundingBox();
		for (String trial : TRIALS) {
			if (s.passed(trial)) continue;
			if (box(s.instance, "hall", gate(trial).getAsJsonArray("box")).intersects(body)) {
				startTrial(p, trial);
				return;
			}
		}
	}

	// ================================================================== rules and events

	/** Bending sleeps in the trials ({@code AbilityRunner.tryStart}, the Koizilla, fighting mode). */
	public static boolean bendingBlocked(LivingEntity e) {
		return e instanceof ServerPlayer p && active(p);
	}

	/** Nobody builds, breaks or uses blocks in the trials, creative or not; a creative visitor who is not in them may. */
	public static boolean mayEdit(Player p) {
		if (p.level().isClientSide()) return !inTrialsLevel(p) || p.isCreative();
		return !active(p) && (!inTrialsLevel(p) || p.isCreative());
	}

	private static boolean allowDamage(LivingEntity e, DamageSource source) {
		if (!(e instanceof ServerPlayer p) || !active(p)) return true;
		return source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
	}

	/**
	 * A Potion of Trials that is gone for good (burned, blown up, despawned, in the void) sends the egg back. An orb its
	 * player still wants should never go: how it went is logged on one line, with who removed it (the CI's log shows no
	 * stack frames), and {@link #keepOrb} makes it again.
	 */
	static void onUnload(Entity entity, ServerLevel level) {
		if (entity instanceof TrialOrb orb) {
			if (orbWanted(orb)) {
				AvatarBending.LOGGER.info("Trial orb went while wanted ({}) at {} in {}: {}", orb.getRemovalReason(), orb.blockPosition().toShortString(),
						level.dimension().identifier(), callers());
			}
			return;
		}
		if (!(entity instanceof ItemEntity item)) return;
		Entity.RemovalReason why = entity.getRemovalReason();
		if (why == null || !why.shouldDestroy()) return;
		ItemStack stack = item.getItem();
		// a pickup or a hopper empties the stack before the entity goes: only a full one was lost
		if (stack.isEmpty() || !stack.is(TrialsRegistry.POTION_OF_TRIALS)) return;
		AvatarBending.LOGGER.info("A Potion of Trials was lost ({}) at {}", why, item.blockPosition());
		DragonEgg.lost(); // put back at the end of this tick (tick), outside the game's handling of the removed item
	}

	/** Who called the caller, as one line of class and method names (for rare trouble worth a trace). */
	private static String callers() {
		return StackWalker.getInstance().walk(frames -> frames.skip(2).limit(16).map(f -> {
			String c = f.getClassName();
			return c.substring(c.lastIndexOf('.') + 1) + "." + f.getMethodName();
		}).collect(Collectors.joining(" < ")));
	}

	private static void onJoin(ServerPlayer p) {
		if (!active(p)) {
			// a visitor who logged out in the trials' dimension without being in them goes home
			if (inTrialsLevel(p)) Scheduler.later(1, () -> {
				if (!p.isRemoved() && inTrialsLevel(p)) p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
			});
			return;
		}
		Scheduler.later(1, () -> rejoined(p));
	}

	/** A player who left in the middle of the trials is back: to the hall, or home with their things if the trials are gone. */
	static void rejoined(ServerPlayer p) {
		if (p.isRemoved() || !active(p)) return;
		TrialGear.strip(p);
		if (!available(p.level().getServer())) {
			// the trials are gone (a data pack removed, or a classic jar now plays a world where the trials were taken:
			// decision 137): the player gets their things back
			leave(p);
			return;
		}
		enterHall(p, true);
	}

	private static void onLeave(ServerPlayer p) {
		UUID id = p.getUUID();
		TrialSession session = SESSIONS.remove(id);
		if (session != null) session.end();
		TrialGear.strip(p); // before the player is saved
		SEARCHING.remove(id);
		dropOrb(id);
		releaseRoom(p.level().getServer(), id);
		GREET_AT.remove(id);
		TALKING.remove(id);
		SNUBBED.remove(id);
		EXPLAIN.remove(id);
	}

	private static void onRespawn(ServerPlayer oldPlayer, ServerPlayer p) {
		TrialSession session = SESSIONS.remove(p.getUUID());
		if (session != null) session.end();
		if (!active(p)) return;
		Scheduler.later(1, () -> rejoined(p)); // back to the hall (or home, if the trials are gone)
	}

	/** The Fabric events the trials need (ticking is called from {@code ServerEvents}). */
	public static void register() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, blockEntity) -> mayEdit(player));
		AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> mayEdit(player) ? InteractionResult.PASS : InteractionResult.FAIL);
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> mayEdit(player) ? InteractionResult.PASS : InteractionResult.FAIL);
		UseItemCallback.EVENT.register((player, level, hand) -> {
			// in the air trial only what it lends is used (the rockets)
			if (level.isClientSide() || !active(player) || player.isCreative() || TrialGear.is(player.getItemInHand(hand))) return InteractionResult.PASS;
			return InteractionResult.FAIL;
		});
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
				!level.isClientSide() && active(player) ? InteractionResult.FAIL : InteractionResult.PASS);
		ServerEntityEvents.ENTITY_UNLOAD.register(Trials::onUnload);
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> allowDamage(entity, source));
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer p && active(p)) TrialGear.strip(p); // nothing lent is dropped
			return true;
		});
		ServerPlayerEvents.JOIN.register(Trials::onJoin);
		ServerPlayerEvents.LEAVE.register(Trials::onLeave);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> onRespawn(oldPlayer, newPlayer));
	}

	/** Server stopping: every trial ends (the players are saved in their halls' state and come back to them). */
	public static void clear(MinecraftServer server) {
		DragonEgg.returnLost(server); // a potion lost in the last tick: the egg goes back before the world is saved
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			TrialSession session = SESSIONS.remove(p.getUUID());
			if (session != null) session.end();
			TrialGear.strip(p);
		}
		for (TrialSession session : SESSIONS.values()) session.end();
		SESSIONS.clear();
		// out of the map first: an orb that goes while still wanted is reported (onUnload)
		List<TrialOrb> orbs = List.copyOf(ORBS.values());
		ORBS.clear();
		ORB_SPOTS.clear();
		HOLDS.clear();
		for (TrialOrb orb : orbs) {
			if (!orb.isRemoved()) orb.discard();
		}
		GREET_AT.clear();
		TALKING.clear();
		SNUBBED.clear();
		AirTrial.clear();
		EXPLAIN.clear();
		SEARCHING.clear();
	}

	/** Which instance of the trials dimension goes to the next player who needs one. */
	static final class Saved extends SavedData {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.optionalFieldOf("next_instance", 0).forGetter(s -> s.next)
		).apply(i, Saved::new));
		static final SavedDataType<Saved> TYPE = new SavedDataType<>(AvatarBending.id("trials"), Saved::new, CODEC, null);

		int next;

		Saved() {
			this(0);
		}

		Saved(int next) {
			this.next = next;
		}

		static Saved of(MinecraftServer server) {
			return server.overworld().getDataStorage().computeIfAbsent(TYPE);
		}

		int allocate() {
			setDirty();
			return next++;
		}
	}
}
