package com.avatarbending.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.sounds.SoundSource;

import com.avatarbending.AvatarBending;
import com.avatarbending.spirit.SpiritWorld;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRegistry;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.avatar.AvatarState;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.anim.AnimationDef;
import com.avatarbending.anim.AnimationRegistry;
import com.avatarbending.anim.AnimationSync;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.SubElement;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.PlayerBender;
import com.avatarbending.bender.Progression;
import com.avatarbending.bender.Stamina;
import com.avatarbending.bender.TestModes;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.sound.ModSounds;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TimeConditions;

/** /element, /max and the /bending debug tools. All need permission level 2 (cheats on in singleplayer). */
public final class BendingCommands {
	/** Running animation-test loops per player: a counter that invalidates old loops. */
	private static final Map<UUID, Integer> ANIMTEST = new HashMap<>();

	private BendingCommands() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> d) {
		d.register(Commands.literal("element")
				.requires(PermissionPredicates.require(AvatarBending.id("command.element"), PermissionLevel.GAMEMASTERS))
				.then(Commands.argument("targets", EntityArgument.players())
						.then(Commands.argument("element", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(new String[] {"air", "water", "fire", "earth", "avatar"}, b))
								.executes(BendingCommands::element))));

		d.register(Commands.literal("max")
				.requires(PermissionPredicates.require(AvatarBending.id("command.max"), PermissionLevel.GAMEMASTERS))
				.then(Commands.argument("targets", EntityArgument.players()).executes(c -> {
					for (ServerPlayer p : EntityArgument.getPlayers(c, "targets")) {
						if (!Benders.data(p).hasElement()) {
							c.getSource().sendFailure(Component.translatable("command.avatarbending.no_element", p.getName()));
							continue;
						}
						ElementService.max(p);
						c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.max", p.getName()), true);
					}
					return 1;
				})));

		d.register(Commands.literal("bending")
				.requires(PermissionPredicates.require(AvatarBending.id("command.debug"), PermissionLevel.GAMEMASTERS))
				// decision 115: show or hide the benders' blessing necklace on NPC benders
				.then(Commands.literal("blessing").then(Commands.argument("targets", EntityArgument.entities())
						.then(Commands.argument("visible", BoolArgumentType.bool()).executes(BendingCommands::blessing))))
				// testing switches (decisions 108, 111): bend without stamina or cooldowns, or stay in the Avatar State
				.then(Commands.literal("creative")
						.then(testModeCommand("nostamina", TestModes.NO_STAMINA))
						.then(testModeCommand("nocooldowns", TestModes.NO_COOLDOWNS))
						.then(testModeCommand("avatarstate", TestModes.ENDLESS_AVATAR_STATE))
						// decision 126: the power to become the Koizilla (the Koizilla key transforms); "false" takes it away
						.then(Commands.literal("koizilla").requires(src -> !com.avatarbending.Edition.lite()) // decision 132
								.executes(c -> koizilla(c, List.of(c.getSource().getPlayerOrException()), true))
								.then(Commands.argument("targets", EntityArgument.players())
										.executes(c -> koizilla(c, EntityArgument.getPlayers(c, "targets"), true))
										.then(Commands.argument("on", BoolArgumentType.bool())
												.executes(c -> koizilla(c, EntityArgument.getPlayers(c, "targets"), BoolArgumentType.getBool(c, "on"))))))
						// decision 115: sub-bending without the quests, and bending exp to spend on your own picks
						.then(Commands.literal("sub").then(Commands.argument("sub", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("lightning", "blood"), b))
								.then(Commands.argument("on", BoolArgumentType.bool())
										.executes(c -> sub(c, List.of(c.getSource().getPlayerOrException())))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(c -> sub(c, EntityArgument.getPlayers(c, "targets")))))))
						.then(Commands.literal("fullpotential").then(Commands.argument("element", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("air", "water", "fire", "earth", "all"), b))
								.then(Commands.argument("on", BoolArgumentType.bool())
										.executes(c -> fullPotential(c, List.of(c.getSource().getPlayerOrException())))
										.then(Commands.argument("targets", EntityArgument.players())
												.executes(c -> fullPotential(c, EntityArgument.getPlayers(c, "targets")))))))
						// practise a beam clash against a dummy (decision 115): its element, then full power for you, for it
						.then(Commands.literal("clash").then(Commands.argument("element", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("air", "fire", "water"), b))
								.executes(c -> clash(c, "normal", "normal"))
								.then(Commands.argument("yours", StringArgumentType.word())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("normal", "full"), b))
										.executes(c -> clash(c, StringArgumentType.getString(c, "yours"), "normal"))
										.then(Commands.argument("theirs", StringArgumentType.word())
												.suggests((c, b) -> SharedSuggestionProvider.suggest(java.util.List.of("normal", "full"), b))
												.executes(c -> clash(c, StringArgumentType.getString(c, "yours"),
														StringArgumentType.getString(c, "theirs")))))))
						.then(Commands.literal("xp").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
								.executes(c -> creativeXp(c, List.of(c.getSource().getPlayerOrException())))
								.then(Commands.argument("targets", EntityArgument.players())
										.executes(c -> creativeXp(c, EntityArgument.getPlayers(c, "targets")))))))
				.then(Commands.literal("debug")
						.then(Commands.literal("cooldowns").then(Commands.literal("reset").executes(c -> {
							ServerPlayer p = c.getSource().getPlayerOrException();
							Benders.runtime(p).clearCooldowns();
							return ok(c, "cooldowns_reset");
						})))
						.then(Commands.literal("stamina").then(Commands.literal("refill").executes(c -> {
							Stamina.refill(new PlayerBender(c.getSource().getPlayerOrException()));
							return ok(c, "stamina_refill");
						})))
						.then(Commands.literal("unlockall").executes(c -> {
							ServerPlayer p = c.getSource().getPlayerOrException();
							if (!Benders.data(p).hasElement()) return fail(c, "no_element_self");
							unlockAll(p);
							return ok(c, "unlockall");
						}))
						.then(Commands.literal("moon")
								.then(Commands.literal("force").executes(c -> moon(c, TimeConditions.Override.FORCE)))
								.then(Commands.literal("auto").executes(c -> moon(c, TimeConditions.Override.AUTO))))
						.then(Commands.literal("noon")
								.then(Commands.literal("force").executes(c -> noon(c, TimeConditions.Override.FORCE)))
								.then(Commands.literal("auto").executes(c -> noon(c, TimeConditions.Override.AUTO))))
						.then(Commands.literal("bluefire")
								.then(Commands.literal("true").executes(c -> blueFire(c, Boolean.TRUE)))
								.then(Commands.literal("false").executes(c -> blueFire(c, Boolean.FALSE)))
								.then(Commands.literal("roll").executes(c -> blueFire(c, null))))
						.then(Commands.literal("xp")
								.then(Commands.literal("add").then(Commands.argument("amount", DoubleArgumentType.doubleArg())
										.executes(c -> xp(c, true))))
								.then(Commands.literal("set").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
										.executes(c -> xp(c, false)))))
						.then(Commands.literal("evil")
								.executes(c -> evil(c, -1))
								.then(Commands.literal("set").then(Commands.argument("amount", DoubleArgumentType.doubleArg(0))
										.executes(c -> evil(c, DoubleArgumentType.getDouble(c, "amount"))))))
						.then(Commands.literal("respec").executes(BendingCommands::respec))
						// decision 122: a test tsunami rolling at you, to see what being caught in one is like
						.then(Commands.literal("tsunami")
								.executes(c -> testTsunami(c, BendingConfig.get().d("abilities.water.oceans_wrath.testDistance")))
								.then(Commands.argument("distance", DoubleArgumentType.doubleArg(5, 400))
										.executes(c -> testTsunami(c, DoubleArgumentType.getDouble(c, "distance")))))
						.then(Commands.literal("spawnnpc").then(Commands.argument("variant", StringArgumentType.word())
								.suggests((c, b) -> SharedSuggestionProvider.suggest(
										java.util.Arrays.stream(NpcVariant.values()).map(NpcVariant::id).toList(), b))
								.executes(BendingCommands::spawnNpc)))
						.then(Commands.literal("avatarstate")
								.then(Commands.literal("start").executes(c -> {
									ServerPlayer p = c.getSource().getPlayerOrException();
									if (Benders.data(p).element() != Element.AVATAR) return fail(c, "not_avatar");
									AvatarState.start(p, true);
									return ok(c, "avatarstate_start");
								}))
								.then(Commands.literal("stop").executes(c -> {
									AvatarState.end(c.getSource().getPlayerOrException(), false);
									return ok(c, "avatarstate_stop");
								}))
								.then(Commands.literal("ready").executes(c -> {
									ServerPlayer p = c.getSource().getPlayerOrException();
									Benders.data(p).setAvatarStateReadyAt(0);
									Benders.syncData(p);
									return ok(c, "avatarstate_ready");
								})))
						.then(Commands.literal("spiritworld")
								.then(Commands.literal("enter").executes(c -> {
									ServerPlayer p = c.getSource().getPlayerOrException();
									if (SpiritWorld.in(p)) return fail(c, "spiritworld_already");
									return SpiritWorld.enter(p) ? ok(c, "spiritworld_enter") : fail(c, "spiritworld_missing");
								}))
								.then(Commands.literal("leave").executes(c -> {
									ServerPlayer p = c.getSource().getPlayerOrException();
									if (!SpiritWorld.in(p)) return fail(c, "spiritworld_not_in");
									SpiritWorld.leave(p);
									return ok(c, "spiritworld_leave");
								})))
						.then(Commands.literal("sound").then(Commands.argument("id", StringArgumentType.greedyString())
								.suggests((c, b) -> {
									java.util.Set<String> ids = new java.util.TreeSet<>(ModSounds.all().keySet());
									ids.addAll(BendingSounds.cues().keySet());
									return SharedSuggestionProvider.suggest(ids, b);
								})
								.executes(c -> {
									ServerPlayer p = c.getSource().getPlayerOrException();
									String id = StringArgumentType.getString(c, "id");
									if (!ModSounds.exists(id) && !BendingSounds.cues().containsKey(id)) return fail(c, "unknown_sound");
									BendingSounds.playAt(p.level(), p.position(), id, SoundSource.PLAYERS, 1f);
									return ok(c, "sound");
								})))
						.then(Commands.literal("animtest")
								.then(Commands.literal("stop").executes(c -> {
									ANIMTEST.merge(c.getSource().getPlayerOrException().getUUID(), 1, Integer::sum);
									AbilityRunner.endAll(new PlayerBender(c.getSource().getPlayerOrException()), EndReason.DEBUG);
									AnimationSync.stopAll(c.getSource().getPlayerOrException());
									return ok(c, "animtest_stop");
								}))
								.then(Commands.argument("id", StringArgumentType.greedyString())
										.suggests((c, b) -> SharedSuggestionProvider.suggest(animtestIds(), b))
										.executes(BendingCommands::animtest)))
						.then(Commands.literal("slowmo")
								.then(Commands.literal("off").executes(c -> slowmo(c, 1f)))
								.then(Commands.argument("factor", FloatArgumentType.floatArg(0.05f, 1f))
										.executes(c -> slowmo(c, FloatArgumentType.getFloat(c, "factor")))))
						.then(Commands.literal("config").then(Commands.literal("reload").executes(c -> {
							BendingConfig.load(FabricLoader.getInstance().getConfigDir(), AvatarBending.LOGGER::error, AvatarBending.LOGGER::info);
							for (ServerPlayer p : c.getSource().getServer().getPlayerList().getPlayers()) {
								ServerNet.send(p, new Payloads.Config(BendingConfig.serverJson()));
							}
							return ok(c, "config_reload");
						})))));
	}

	/** {@code /bending creative koizilla [targets] [true|false]}: gives (or takes) the power to become the Koizilla. */
	private static int koizilla(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets, boolean on) {
		for (ServerPlayer p : targets) {
			com.avatarbending.ability.koizilla.Koizilla.grant(p, on);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative.koizilla." + on, p.getName()), true);
			if (on) p.sendSystemMessage(Component.translatable("message.avatarbending.koizilla.granted"));
		}
		return targets.size();
	}

	/** {@code /bending creative <name> <true|false> [targets]}: switches a testing mode for yourself or the targets. */
	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> testModeCommand(String name, String mode) {
		return Commands.literal(name).then(Commands.argument("on", BoolArgumentType.bool())
				.executes(c -> testMode(c, name, mode, List.of(c.getSource().getPlayerOrException())))
				.then(Commands.argument("targets", EntityArgument.players())
						.executes(c -> testMode(c, name, mode, EntityArgument.getPlayers(c, "targets")))));
	}

	private static int testMode(CommandContext<CommandSourceStack> c, String name, String mode, Collection<ServerPlayer> targets) {
		boolean on = BoolArgumentType.getBool(c, "on");
		int done = 0;
		for (ServerPlayer p : targets) {
			boolean endless = mode.equals(TestModes.ENDLESS_AVATAR_STATE);
			if (endless && on && Benders.data(p).element() != Element.AVATAR) {
				c.getSource().sendFailure(Component.translatable("command.avatarbending.creative.avatarstate.not_avatar", p.getName()));
				continue;
			}
			TestModes.set(p, mode, on);
			// the endless state starts at once and ends when switched off (decision 111)
			if (endless && on && !AvatarState.active(p)) AvatarState.start(p, true);
			if (endless && !on) AvatarState.end(p, false);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative." + name + "." + on, p.getName()), true);
			done++;
		}
		return done;
	}

	/** Gives or takes a sub-element without its quest (lightning: fire or avatar; bloodbending: water or avatar). */
	private static int sub(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
		SubElement sub;
		try {
			sub = SubElement.byName(StringArgumentType.getString(c, "sub"));
		} catch (IllegalArgumentException ex) {
			return fail(c, "creative.sub.unknown");
		}
		boolean on = BoolArgumentType.getBool(c, "on");
		int done = 0;
		for (ServerPlayer p : targets) {
			BenderData d = Benders.data(p);
			if (on && d.element() != sub.parent() && d.element() != Element.AVATAR) {
				c.getSource().sendFailure(Component.translatable("command.avatarbending.creative.sub.wrong_element", p.getName(),
						Component.translatable("subelement.avatarbending." + sub.id())));
				continue;
			}
			if (on) d.subElements().add(sub);
			else d.subElements().remove(sub);
			if (!on) AbilityRunner.endAll(new PlayerBender(p), EndReason.DEBUG);
			Benders.syncData(p);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative.sub." + on, p.getName(),
					Component.translatable("subelement.avatarbending." + sub.id())), true);
			done++;
		}
		return done;
	}

	/** Teaches or takes an element's Avatar State full potential (or all four) without its shrine (decision 115). */
	private static int fullPotential(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
		String name = StringArgumentType.getString(c, "element");
		List<Element> elements;
		if (name.equals("all")) elements = List.of(Element.CLASSIC);
		else {
			Element e;
			try {
				e = Element.byName(name);
			} catch (IllegalArgumentException ex) {
				return fail(c, "creative.fullpotential.unknown");
			}
			if (e == Element.AVATAR) return fail(c, "creative.fullpotential.unknown");
			elements = List.of(e);
		}
		boolean on = BoolArgumentType.getBool(c, "on");
		int done = 0;
		for (ServerPlayer p : targets) {
			BenderData d = Benders.data(p);
			if (d.element() != Element.AVATAR) {
				c.getSource().sendFailure(Component.translatable("command.avatarbending.creative.fullpotential.not_avatar", p.getName()));
				continue;
			}
			for (Element e : elements) d.setFullPotential(e, on);
			Benders.syncData(p);
			Component what = elements.size() > 1 ? Component.translatable("command.avatarbending.creative.fullpotential.all")
					: Component.translatable(elements.getFirst().translationKey());
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative.fullpotential." + on, p.getName(), what), true);
			done++;
		}
		return done;
	}

	/** Shows or hides the blessing necklace on the NPC benders among the targets. */
	private static int blessing(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		boolean visible = BoolArgumentType.getBool(c, "visible");
		int n = 0;
		for (net.minecraft.world.entity.Entity e : EntityArgument.getEntities(c, "targets")) {
			if (e instanceof com.avatarbending.npc.BenderNpc npc) {
				npc.setShowBlessing(visible);
				n++;
			}
		}
		int count = n;
		if (count == 0) return fail(c, "blessing.none");
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.blessing." + visible, count), true);
		return count;
	}

	/** Starts a practice beam clash against a dummy bender of the given element ("full": noon or full-moon power). */
	private static int clash(CommandContext<CommandSourceStack> c, String yours, String theirs) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		Element e;
		try {
			e = Element.byName(StringArgumentType.getString(c, "element"));
		} catch (IllegalArgumentException ex) {
			return fail(c, "creative.clash.no_opponent_beam");
		}
		String problem = com.avatarbending.combat.ClashSimulator.start(p, e, yours.equals("full"), theirs.equals("full"));
		if (problem != null) return fail(c, problem);
		return ok(c, "creative.clash.started");
	}

	/** Adds bending exp (avatars then choose their own abilities with it, unlike /max). */
	private static int creativeXp(CommandContext<CommandSourceStack> c, Collection<ServerPlayer> targets) {
		double amount = DoubleArgumentType.getDouble(c, "amount");
		for (ServerPlayer p : targets) {
			Progression.addExp(p, amount, true);
			double now = Benders.data(p).exp();
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.creative.xp", p.getName(),
					String.format(Locale.ROOT, "%.1f", amount), String.format(Locale.ROOT, "%.1f", now)), true);
		}
		return targets.size();
	}

	/**
	 * A test tsunami (decision 122): an Ocean's Wrath wave rises with its front {@code distance} blocks in front of the
	 * player and rolls towards them. It catches and tumbles the player too (it does not hurt them: it is their own),
	 * and does everything else a real one does.
	 */
	private static int testTsunami(CommandContext<CommandSourceStack> c, double distance) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		ServerLevel level = (ServerLevel) p.level();
		ConfigTree.Section cfg = BendingConfig.get().section("abilities.water.oceans_wrath");
		double yaw = Math.toRadians(p.getYRot());
		net.minecraft.world.phys.Vec3 look = new net.minecraft.world.phys.Vec3(-Math.sin(yaw), 0, Math.cos(yaw));
		// its front (in the middle, where it bows forward) stands distance away, facing the player
		double height = cfg.d("height");
		net.minecraft.world.phys.Vec3 at = p.position().add(look.scale(distance + (cfg.d("frontReach") + 0.22) * height));
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(at.x),
				(int) Math.floor(at.z));
		com.avatarbending.entity.TsunamiEntity wave = com.avatarbending.registry.ModEntities.TSUNAMI.create(level,
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		if (wave == null) return fail(c, "tsunami_failed");
		wave.init(new PlayerBender(p), Abilities.OCEANS_WRATH, false);
		wave.hitsOwner(true);
		wave.setPos(at.x, Math.min(ground, Math.floor(p.getY())), at.z);
		wave.setup(look.scale(-1), cfg.f("width"), (float) height, cfg.i("durationTicks"), cfg.i("riseTicks"));
		level.addFreshEntity(wave);
		wave.keepTicking(level);
		com.avatarbending.sound.BendingSounds.play(level, at, "water.oceans_wrath_rise", 1f);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.tsunami", (int) Math.round(distance)), false);
		return 1;
	}

	private static int ok(CommandContext<CommandSourceStack> c, String key) {
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending." + key), false);
		return 1;
	}

	private static int fail(CommandContext<CommandSourceStack> c, String key) {
		c.getSource().sendFailure(Component.translatable("command.avatarbending." + key));
		return 0;
	}

	private static int element(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		Element e;
		try {
			e = Element.byName(StringArgumentType.getString(c, "element"));
		} catch (IllegalArgumentException ex) {
			return fail(c, "bad_element");
		}
		Collection<ServerPlayer> targets = EntityArgument.getPlayers(c, "targets");
		for (ServerPlayer p : targets) {
			ElementService.assign(p, e);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.element", p.getName(),
					Component.translatable(e.translationKey())), true);
		}
		return targets.size();
	}

	private static void unlockAll(ServerPlayer p) {
		BenderData d = Benders.data(p);
		java.util.Set<com.avatarbending.bender.SubElement> subs = java.util.EnumSet.noneOf(com.avatarbending.bender.SubElement.class);
		subs.addAll(d.subElements());
		ElementService.max(p);
		d.subElements().clear();
		d.subElements().addAll(subs);
		Benders.syncData(p);
	}

	/** A hostile bender three blocks in front of the player, facing them. */
	private static int spawnNpc(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		NpcVariant variant;
		try {
			variant = NpcVariant.valueOf(StringArgumentType.getString(c, "variant").toUpperCase(Locale.ROOT));
		} catch (IllegalArgumentException ex) {
			return fail(c, "spawnnpc_failed");
		}
		net.minecraft.world.phys.Vec3 look = p.getLookAngle();
		net.minecraft.world.phys.Vec3 flat = new net.minecraft.world.phys.Vec3(look.x, 0, look.z);
		if (flat.lengthSqr() < 1e-4) flat = new net.minecraft.world.phys.Vec3(0, 0, 1);
		net.minecraft.world.phys.Vec3 at = p.position().add(flat.normalize().scale(3));
		BenderNpc npc = Npcs.TYPES.get(variant).spawn(p.level(), net.minecraft.core.BlockPos.containing(at),
				net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		if (npc == null) return fail(c, "spawnnpc_failed");
		npc.snapTo(at.x, npc.getY(), at.z, p.getYRot() + 180f, 0f);
		npc.setYHeadRot(p.getYRot() + 180f);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.spawnnpc", npc.getName()), true);
		return 1;
	}

	private static int moon(CommandContext<CommandSourceStack> c, TimeConditions.Override o) {
		TimeConditions.setMoon(o);
		return ok(c, "moon_" + o.name().toLowerCase(Locale.ROOT));
	}

	private static int noon(CommandContext<CommandSourceStack> c, TimeConditions.Override o) {
		TimeConditions.setNoon(o);
		return ok(c, "noon_" + o.name().toLowerCase(Locale.ROOT));
	}

	private static int blueFire(CommandContext<CommandSourceStack> c, Boolean value) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		boolean blue = value != null ? value : p.getRandom().nextDouble() < BendingConfig.get().d("fire.blueFireChance");
		ElementService.setBlueFire(p, blue);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.bluefire." + blue), false);
		return 1;
	}

	private static int xp(CommandContext<CommandSourceStack> c, boolean add) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		double amount = DoubleArgumentType.getDouble(c, "amount");
		BenderData d = Benders.data(p);
		Progression.addExp(p, add ? amount : amount - d.exp(), true);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.xp", String.format(Locale.ROOT, "%.1f", d.exp())), false);
		return 1;
	}

	/** Shows (amount < 0) or sets the player's evil meter and what Iroh makes of it. */
	private static int evil(CommandContext<CommandSourceStack> c, double amount) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		if (amount >= 0) com.avatarbending.npc.EvilMeter.set(p, amount);
		double v = com.avatarbending.npc.EvilMeter.points(p);
		String band = com.avatarbending.npc.EvilMeter.band(p).name().toLowerCase(Locale.ROOT);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.evil", String.format(Locale.ROOT, "%.1f", v),
				Component.translatable("command.avatarbending.evil." + band)), false);
		return 1;
	}

	private static int respec(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		BenderData d = Benders.data(p);
		AbilityRunner.endAll(new PlayerBender(p), EndReason.DEBUG);
		d.avatarChoices().clear();
		d.unlocked().clear();
		d.resetLayout();
		for (int s = 1; s <= BenderData.SLOTS; s++) d.setStat("avatar_slot_notified_" + s, 0);
		Progression.checkUnlocks(p, false);
		Benders.syncData(p);
		Benders.refreshPublic(p);
		return ok(c, "respec");
	}

	/** Implemented ability ids (loop the real ability with its effects) and raw animation ids. */
	private static List<String> animtestIds() {
		List<String> ids = new ArrayList<>();
		for (AbilityDef def : Abilities.all()) {
			if (AbilityRegistry.implemented(def.id())) ids.add(def.id());
		}
		ids.addAll(AnimationRegistry.all().keySet());
		return ids;
	}

	private static int animtest(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
		ServerPlayer p = c.getSource().getPlayerOrException();
		String raw = StringArgumentType.getString(c, "id");
		AbilityDef ability = Abilities.byId(raw);
		if (ability != null && AbilityRegistry.implemented(raw)) {
			int token = ANIMTEST.merge(p.getUUID(), 1, Integer::sum);
			loopAbility(p, ability, token);
			c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.animtest", raw), false);
			return 1;
		}
		String id = raw.replace('.', '/');
		if (!AnimationRegistry.has(id)) return fail(c, "unknown_animation");
		int token = ANIMTEST.merge(p.getUUID(), 1, Integer::sum);
		loopAnimation(p, id, token);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.animtest", id), false);
		return 1;
	}

	private static void loopAnimation(ServerPlayer p, String id, int token) {
		if (p.isRemoved() || ANIMTEST.getOrDefault(p.getUUID(), 0) != token) return;
		AnimationDef def = AnimationRegistry.get(id);
		if (def == null) return;
		AnimationSync.play(p, id);
		for (var cue : def.cues.entrySet()) {
			float at = def.events.getOrDefault(cue.getKey(), 0f);
			Scheduler.later(Math.round(at), () -> BendingSounds.play(p, cue.getValue()));
		}
		int gap = BendingConfig.get().i("debug.animtestRepeatGapTicks");
		Scheduler.later(Math.round(def.length + def.blendOut) + gap, () -> loopAnimation(p, id, token));
	}

	/**
	 * Runs a real ability on the player in a loop, harmless (no damage, knockback, cost, cooldown or exp): holds and
	 * charges are released after {@code debug.animtestHoldTicks}, toggles switched off after
	 * {@code debug.animtestToggleTicks} (toggles that attack with left click strike every 9 ticks meanwhile, Frost Barrage
	 * fires its spikes), then it
	 * starts again after the usual gap.
	 */
	private static void loopAbility(ServerPlayer p, AbilityDef def, int token) {
		if (p.isRemoved() || ANIMTEST.getOrDefault(p.getUUID(), 0) != token) return;
		ActiveAbility a = AbilityRunner.debugStart(new PlayerBender(p), def);
		if (a == null) return;
		ConfigTree cfg = BendingConfig.get();
		switch (def.activation()) {
			case HOLD, CHARGE -> {
				Scheduler.later(cfg.i("debug.animtestHoldTicks"), () -> {
					if (!a.ended()) AbilityRunner.debugInput(a, InputAction.RIGHT_RELEASE);
				});
				// decision 131: what is still held after the release (Earth Lift's mass) is let go with another right click
				Scheduler.later(cfg.i("debug.animtestHoldTicks") + 40, () -> {
					if (!a.ended() && a.wantsRightPress(false)) AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
				});
			}
			case TOGGLE -> {
				int toggleTicks = cfg.i("debug.animtestToggleTicks");
				if (a.wantsLeftClick()) {
					// toggles with attacks (Fire Daggers): show the strikes and the combo too
					for (int t = 16; t < toggleTicks - 8; t += 9) {
						Scheduler.later(t, () -> {
							if (a.ended()) return;
							AbilityRunner.debugInput(a, InputAction.LEFT_PRESS);
							AbilityRunner.debugInput(a, InputAction.LEFT_RELEASE);
						});
					}
				}
				if (a.pressHoldTicks() > 0) {
					// toggles that take a held right click (Fire Bow): draw, hold, loose
					Scheduler.later(20, () -> {
						if (!a.ended()) AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
					});
					Scheduler.later(20 + a.pressHoldTicks(), () -> {
						if (!a.ended()) AbilityRunner.debugInput(a, InputAction.RIGHT_RELEASE);
					});
				} else if (a.wantsRightPress(false)) {
					// toggles that fire with right click (Frost Barrage): show the shots
					for (int t = 20; t < toggleTicks - 8; t += 22) {
						Scheduler.later(t, () -> {
							if (!a.ended()) AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
						});
					}
				}
				Scheduler.later(toggleTicks, () -> {
					if (!a.ended()) AbilityRunner.debugToggleOff(a);
				});
			}
			default -> {
			}
		}
		waitThenRepeat(p, def, token, a, 0);
	}

	private static void waitThenRepeat(ServerPlayer p, AbilityDef def, int token, ActiveAbility a, int waited) {
		if (ANIMTEST.getOrDefault(p.getUUID(), 0) != token) return;
		if (!a.ended() && waited < 20 * 60) {
			Scheduler.later(5, () -> waitThenRepeat(p, def, token, a, waited + 5));
			return;
		}
		Scheduler.later(BendingConfig.get().i("debug.animtestRepeatGapTicks"), () -> loopAbility(p, def, token));
	}

	private static int slowmo(CommandContext<CommandSourceStack> c, float factor) {
		c.getSource().getServer().tickRateManager().setTickRate(20f * factor);
		c.getSource().sendSuccess(() -> Component.translatable("command.avatarbending.slowmo", String.format(Locale.ROOT, "%.2f", factor)), true);
		return 1;
	}

	/** Re-sends everything to a player (used after debug changes that touch many systems). */
	public static void resync(ServerPlayer p) {
		ServerNetworking.sendInitialState(p);
	}
}
