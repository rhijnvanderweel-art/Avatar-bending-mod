package com.avatarbending.debug;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRegistry;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.ActiveAbility;
import com.avatarbending.ability.EndReason;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.Stamina;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.entity.BendingEffectEntity;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.npc.NpcAim;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.world.Scheduler;
import com.avatarbending.world.TempBlocks;
import com.avatarbending.world.TempLights;
import com.avatarbending.world.TimeConditions;

/**
 * The CI gameplay test (part of the smoke test). In arenas built far out in the Spirit World's void:
 * <ol>
 * <li><b>Fights:</b> every hostile bender variant gets a sturdy, motionless iron golem as its target and must hurt it
 * within 30 seconds (its AI picks and drives real abilities with costs and cooldowns).</li>
 * <li><b>Every ability:</b> per element (sub-elements with their parent) an NPC caster runs each ability for real,
 * driven like a player would (holds and charges released, toggles used and put away, left clicks for throws), first
 * normally, then as the full-moon / noon variant. Every ability must start and end on its own.</li>
 * <li><b>Leftovers:</b> afterwards no bending effect entity, temporary block or temporary light may remain, and no
 * ability may still be running.</li>
 * </ol>
 * Any exception in a step is recorded as a problem; an exception inside the server tick crashes the server, which
 * the CI job also catches (no "SMOKE TEST PASSED").
 */
final class GameplayTest {
	private static final int ARENA_Y = 120;
	private static final int ARENA_Z = 6000;
	/**
	 * How long an ability may run before it counts as stuck: longer than the longest one that ends by itself (Ocean's
	 * Wrath: a 3 s call and a 30 s wave since decision 122).
	 */
	private static final int ABILITY_TIMEOUT = 20 * 45;
	/** Ticks between two runs of a lane (long enough for Sky Crash's boulder and Icefall's spikes to come down). */
	private static final int RUN_GAP = 70;
	/** Attacks that must hurt a motionless target 10 blocks straight ahead (the others are close range, defences or utility). */
	private static final java.util.Set<String> MUST_HIT = java.util.Set.of("air.gust", "air.gale_slash", "air.sky_tempest", "earth.stone_wall",
			"fire.fireball", "fire.fire_bow", "fire.inferno_blast", "earth.boulder_throw",
			"water.crashing_wave", "water.frost_barrage", "lightning.lightning_strike");

	private final MinecraftServer server;
	private final ServerLevel level;
	private final List<String> problems;
	private final Runnable done;
	private final List<Entity> spawned = new ArrayList<>();
	private final List<int[]> forced = new ArrayList<>();
	private int running;
	private int abilitiesRun;
	private boolean finished;

	GameplayTest(MinecraftServer server, ServerLevel level, List<String> problems, Runnable done) {
		this.server = server;
		this.level = level;
		this.problems = problems;
		this.done = done;
	}

	void start() {
		AvatarBending.LOGGER.info("Gameplay test: fights");
		server.tickRateManager().setTickRate(100f);
		fights();
		// a lane that stalls (a step threw before scheduling the next) must not hang the CI job
		later(20 * 60 * 15, "deadline", () -> {
			if (finished) return;
			problems.add("the gameplay test did not finish within 15 game minutes");
			leftovers();
		});
	}

	// ------------------------------------------------------------------ arenas

	/** A flat 48 x 48 stone floor with grass on top, a water pool and a low wall; returns the floor's centre. */
	private BlockPos arena(int index) {
		BlockPos c = new BlockPos(4000 + index * 120, ARENA_Y, ARENA_Z);
		for (int x = -24; x <= 24; x++) {
			for (int z = -24; z <= 24; z++) {
				for (int y = -4; y <= -1; y++) level.setBlock(c.offset(x, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
				level.setBlock(c.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
				if (Math.abs(x) == 24 || Math.abs(z) == 24) {
					for (int y = 1; y <= 3; y++) level.setBlock(c.offset(x, y, z), Blocks.BARRIER.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		// a 9 x 9 pool, two deep, beside the caster (water abilities, Water Spout's big body of water)
		for (int x = -16; x <= -8; x++) {
			for (int z = -4; z <= 4; z++) {
				for (int y = -1; y <= 0; y++) level.setBlock(c.offset(x, y, z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		// no player is near, so the arena's chunks are force-loaded to keep entities ticking
		for (int cx = (c.getX() - 24) >> 4; cx <= (c.getX() + 24) >> 4; cx++) {
			for (int cz = (c.getZ() - 24) >> 4; cz <= (c.getZ() + 24) >> 4; cz++) {
				level.setChunkForced(cx, cz, true);
				forced.add(new int[] {cx, cz});
			}
		}
		return c;
	}

	private BenderNpc caster(NpcVariant variant, BlockPos at, boolean ai) {
		BenderNpc npc = Npcs.TYPES.get(variant).create(level, EntitySpawnReason.COMMAND);
		if (npc == null) throw new IllegalStateException("could not create " + variant);
		npc.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, -90f, 0f);
		npc.setNoAi(!ai);
		npc.setPersistenceRequired();
		sturdy(npc, 400);
		level.addFreshEntity(npc);
		spawned.add(npc);
		return npc;
	}

	/** A motionless iron golem with a lot of health. */
	private Mob target(BlockPos at) {
		// looked up by id: the vanilla field names of entity types moved around between versions
		Entity made = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("iron_golem")).create(level, EntitySpawnReason.COMMAND);
		if (!(made instanceof Mob golem)) throw new IllegalStateException("could not create an iron golem");
		golem.snapTo(at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, 90f, 0f);
		golem.setNoAi(true);
		golem.setPersistenceRequired();
		sturdy(golem, 5000);
		level.addFreshEntity(golem);
		spawned.add(golem);
		return golem;
	}

	private static void sturdy(LivingEntity e, double health) {
		AttributeInstance max = e.getAttribute(Attributes.MAX_HEALTH);
		if (max != null) max.setBaseValue(health);
		e.setHealth((float) health);
	}

	private void later(int ticks, String what, Runnable step) {
		Scheduler.later(ticks, () -> {
			try {
				step.run();
			} catch (RuntimeException e) {
				AvatarBending.LOGGER.error("Gameplay test step '{}' threw", what, e);
				problems.add(what + " threw " + e);
			}
		});
	}

	// ------------------------------------------------------------------ 1. fights

	private void fights() {
		List<BenderNpc> npcs = new ArrayList<>();
		List<Mob> golems = new ArrayList<>();
		NpcVariant[] variants = NpcVariant.values();
		for (int i = 0; i < variants.length; i++) {
			BlockPos c = arena(i);
			BenderNpc npc = caster(variants[i], c.offset(-6, 0, 0), true);
			Mob golem = target(c.offset(6, 0, 0));
			npc.setTarget(golem);
			npcs.add(npc);
			golems.add(golem);
		}
		// the 30 s only start once every arena really ticks: a freshly force-loaded chunk can take a while to start
		// ticking its entities, and an NPC that never ticked never fought (a flaky failure, not a bending one)
		whenTicking(npcs, golems, 0, () -> fightFor30s(npcs, golems, variants));
	}

	private void whenTicking(List<BenderNpc> npcs, List<Mob> golems, int waited, Runnable then) {
		boolean all = true;
		for (int i = 0; i < npcs.size(); i++) {
			all &= level.isPositionEntityTicking(npcs.get(i).blockPosition()) && level.isPositionEntityTicking(golems.get(i).blockPosition());
		}
		if (all || waited >= 200) {
			if (!all) AvatarBending.LOGGER.warn("Gameplay test: some arenas were still not ticking after {} ticks", waited);
			then.run();
			return;
		}
		later(5, "waiting for the arenas to tick", () -> whenTicking(npcs, golems, waited + 5, then));
	}

	private void fightFor30s(List<BenderNpc> npcs, List<Mob> golems, NpcVariant[] variants) {
		float[] dealt = new float[variants.length];
		// every second: note the damage, heal both (nobody dies), keep the target set
		for (int t = 20; t <= 600; t += 20) {
			boolean report = t % 100 == 0;
			later(t, "fight bookkeeping", () -> {
				for (int i = 0; i < npcs.size(); i++) {
					Mob g = golems.get(i);
					BenderNpc n = npcs.get(i);
					dealt[i] += g.getMaxHealth() - g.getHealth();
					if (report) {
						AvatarBending.LOGGER.info("Gameplay test: {} at {} blocks, {} stamina, {} dealt so far, {}", variants[i].entityId(),
								String.format(java.util.Locale.ROOT, "%.1f", n.distanceTo(g)), Math.round(n.bender().runtime().stamina()),
								dealt[i], n.combatState());
					}
					g.setHealth(g.getMaxHealth());
					n.setHealth(n.getMaxHealth());
					if (n.getTarget() != g) n.setTarget(g);
				}
			});
		}
		later(620, "fight results", () -> {
			for (int i = 0; i < variants.length; i++) {
				AvatarBending.LOGGER.info("Gameplay test: {} dealt {} damage in 30 s", variants[i].entityId(), dealt[i]);
				if (dealt[i] <= 0) problems.add(variants[i].entityId() + " never hurt its target in 30 s");
				npcs.get(i).discard();
				golems.get(i).discard();
			}
			everyAbility();
		});
	}

	// ------------------------------------------------------------------ 2. every ability

	private record Run(AbilityDef def, boolean fullMoon, boolean noon) {
	}

	private final class Lane {
		final BenderNpc caster;
		final Mob golem;
		final BlockPos home;
		final List<Run> runs;
		int next;
		/** Damage the golem took during the current run. */
		float dealt;

		Lane(BenderNpc caster, Mob golem, BlockPos home, List<Run> runs) {
			this.caster = caster;
			this.golem = golem;
			this.home = home;
			this.runs = runs;
		}
	}

	private void everyAbility() {
		Map<Element, List<AbilityDef>> byElement = new EnumMap<>(Element.class);
		for (AbilityDef def : Abilities.all()) {
			if (def.isPassive() || def.activation() == AbilityDef.ActivationType.TRIGGER || !AbilityRegistry.implemented(def.id())) continue;
			if (Abilities.isFormMove(def)) continue; // only a player in its form can use them (its extension's world test tries them)
			Element e = def.isSub() ? def.sub().parent() : def.element();
			byElement.computeIfAbsent(e, k -> new ArrayList<>()).add(def);
		}
		Map<Element, NpcVariant> casterOf = Map.of(Element.AIR, NpcVariant.AIR, Element.WATER, NpcVariant.WATER, Element.FIRE,
				NpcVariant.FIRE, Element.EARTH, NpcVariant.EARTH);
		// first everything normally, then the full-moon (water) and noon (Inferno Blast) variants, with the moon forced
		// for bloodbending
		List<Lane> lanes = new ArrayList<>();
		int index = 0;
		for (var entry : byElement.entrySet()) {
			NpcVariant variant = casterOf.get(entry.getKey());
			if (variant == null) continue;
			List<Run> runs = new ArrayList<>();
			for (AbilityDef def : entry.getValue()) runs.add(new Run(def, false, false));
			for (AbilityDef def : entry.getValue()) {
				boolean moon = def.element() == Element.WATER && !def.isSub();
				boolean noon = def == Abilities.INFERNO_BLAST;
				if (moon || noon || def.isSub()) runs.add(new Run(def, moon, noon));
			}
			BlockPos c = arena(10 + index++);
			BenderNpc caster = caster(variant, c.offset(-4, 0, 0), false);
			Mob golem = target(c.offset(6, 0, 0));
			lanes.add(new Lane(caster, golem, c.offset(-4, 0, 0), runs));
		}
		running = lanes.size();
		AvatarBending.LOGGER.info("Gameplay test: every ability ({} lanes)", lanes.size());
		for (Lane lane : lanes) later(20, "lane start", () -> nextRun(lane));
	}

	private void nextRun(Lane lane) {
		if (lane.next >= lane.runs.size()) {
			if (--running == 0) later(20 * 15, "leftovers", this::leftovers);
			return;
		}
		Run run = lane.runs.get(lane.next++);
		// the moon is forced while variants run (bloodbending needs it); lanes run side by side, so it stays forced
		// once any lane reaches its variants
		if (run.fullMoon || run.noon || run.def.isSub()) {
			TimeConditions.setMoon(TimeConditions.Override.FORCE);
			TimeConditions.setNoon(TimeConditions.Override.FORCE);
		}
		// back home, facing the target, healed
		lane.caster.stopRiding();
		lane.caster.snapTo(lane.home.getX() + 0.5, lane.home.getY() + 1, lane.home.getZ() + 0.5, -90f, 0f);
		lane.caster.setDeltaMovement(Vec3.ZERO);
		lane.caster.setHealth(lane.caster.getMaxHealth());
		// every run starts rested: the lane runs one ability after another, and a drained or burned-out caster would
		// end the later runs (the full-moon and noon variants) at once
		Stamina.refill(lane.caster.bender());
		lane.caster.removeEffect(ModEffects.BURN_OUT);
		lane.golem.setHealth(lane.golem.getMaxHealth());
		lane.dealt = 0;
		NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
		// decision 131: Earth Lift takes the ground it is looked at: the ground just short of the target
		if (run.def == Abilities.EARTH_LIFT) NpcAim.face(lane.caster, lane.golem.position().add(lane.caster.position()).scale(0.5).add(0, -1.0, 0));
		String name = run.def.id() + (run.fullMoon ? " (full moon)" : run.noon ? " (noon)" : "");
		ActiveAbility a = AbilityRunner.forceStart(lane.caster.bender(), run.def, false, run.fullMoon, run.noon);
		abilitiesRun++;
		if (a == null) {
			problems.add(name + " did not start");
			later(10, "next ability", () -> nextRun(lane));
			return;
		}
		drive(lane, a, name);
		watch(lane, a, name, 0);
	}

	/** Inputs like a player's: release holds and charges, use toggles and put them away, click to throw. */
	private void drive(Lane lane, ActiveAbility a, String name) {
		int hold = BendingConfig.get().i("debug.animtestHoldTicks");
		int toggle = BendingConfig.get().i("debug.animtestToggleTicks");
		switch (a.def().activation()) {
			case HOLD, CHARGE -> {
				// Stone Wall: pushed with a left click while it stands
				if (a.def() == Abilities.STONE_WALL) later(hold - 6, name + " push", () -> {
					if (a.ended() || !a.wantsLeftClick()) return;
					NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
					AbilityRunner.debugInput(a, InputAction.LEFT_PRESS);
					AbilityRunner.debugInput(a, InputAction.LEFT_RELEASE);
				});
				later(hold, name + " release", () -> {
					if (!a.ended()) AbilityRunner.debugInput(a, InputAction.RIGHT_RELEASE);
				});
				// decision 131: what is still held after the release (Earth Lift's mass) is let go with another right click
				later(hold + 30, name + " let go", () -> {
					if (!a.ended() && a.wantsRightPress(false)) AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
				});
			}
			case TOGGLE -> {
				if (a.pressHoldTicks() > 0) {
					// a toggle that takes a held right click (Fire Bow: draw, then loose): one press, held, then let go
					later(16, name + " press", () -> {
						if (a.ended()) return;
						NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
						AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
					});
					later(16 + a.pressHoldTicks(), name + " let go", () -> {
						if (a.ended()) return;
						NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
						AbilityRunner.debugInput(a, InputAction.RIGHT_RELEASE);
					});
					later(Math.max(toggle, 16 + a.pressHoldTicks() + 20), name + " put away", () -> {
						if (!a.ended()) AbilityRunner.debugToggleOff(a);
					});
					return;
				}
				for (int t = 16; t < toggle - 8; t += 9) {
					later(t, name + " use", () -> {
						if (a.ended()) return;
						NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
						if (a.wantsLeftClick()) {
							AbilityRunner.debugInput(a, InputAction.LEFT_PRESS);
							AbilityRunner.debugInput(a, InputAction.LEFT_RELEASE);
						}
						if (a.wantsRightPress(false)) AbilityRunner.debugInput(a, InputAction.RIGHT_PRESS);
					});
				}
				later(toggle, name + " put away", () -> {
					if (!a.ended()) AbilityRunner.debugToggleOff(a);
				});
			}
			default -> later(20, name + " throw", () -> {
				// taps that wait for a click (Boulder Throw floats until thrown)
				if (!a.ended() && a.wantsLeftClick()) {
					NpcAim.face(lane.caster, lane.golem.position().add(0, 1.2, 0));
					AbilityRunner.debugInput(a, InputAction.LEFT_PRESS);
					AbilityRunner.debugInput(a, InputAction.LEFT_RELEASE);
				}
			});
		}
	}

	private void watch(Lane lane, ActiveAbility a, String name, int waited) {
		later(5, name + " watch", () -> {
			lane.caster.setHealth(lane.caster.getMaxHealth());
			lane.dealt += lane.golem.getMaxHealth() - lane.golem.getHealth();
			lane.golem.setHealth(lane.golem.getMaxHealth());
			if (!a.ended() && waited < ABILITY_TIMEOUT) {
				watch(lane, a, name, waited + 5);
				return;
			}
			if (!a.ended()) {
				problems.add(name + " was still running after " + ABILITY_TIMEOUT / 20 + " s");
				a.finish(EndReason.DEBUG);
			}
			// projectiles, waves and falling boulders still on their way land in the gap before the next run
			later(RUN_GAP, "next ability", () -> {
				lane.dealt += lane.golem.getMaxHealth() - lane.golem.getHealth();
				AvatarBending.LOGGER.info("Gameplay test: {} ran {} ticks ({}), dealt {}", name, waited, a.endReason(), lane.dealt);
				if (MUST_HIT.contains(a.def().id()) && lane.dealt <= 0) problems.add(name + " never hurt the target 10 blocks in front");
				nextRun(lane);
			});
		});
	}

	// ------------------------------------------------------------------ 3. leftovers

	private void leftovers() {
		if (finished) return;
		finished = true;
		TimeConditions.setMoon(TimeConditions.Override.AUTO);
		TimeConditions.setNoon(TimeConditions.Override.AUTO);
		AABB all = new AABB(3900, ARENA_Y - 64, ARENA_Z - 200, 6500, ARENA_Y + 160, ARENA_Z + 200);
		Map<String, Integer> effects = new TreeMap<>();
		for (BendingEffectEntity e : level.getEntitiesOfClass(BendingEffectEntity.class, all)) {
			effects.merge(EntityType.getKey(e.getType()).getPath(), 1, Integer::sum);
		}
		if (!effects.isEmpty()) problems.add("effect entities left behind: " + effects);
		if (TempBlocks.count() > 0) problems.add(TempBlocks.count() + " temporary blocks left behind");
		if (TempLights.count() > 0) problems.add(TempLights.count() + " temporary lights left behind");
		for (Entity e : spawned) {
			if (e instanceof LivingEntity living && !AbilityRunner.allActive(living).isEmpty()) {
				problems.add(e.getName().getString() + " still has running abilities: " + AbilityRunner.allActive(living).size());
			}
		}
		AvatarBending.LOGGER.info("Gameplay test: {} ability runs, {} effect types left, {} temp blocks, {} temp lights", abilitiesRun,
				effects.size(), TempBlocks.count(), TempLights.count());
		for (Entity e : spawned) e.discard();
		for (int[] chunk : forced) level.setChunkForced(chunk[0], chunk[1], false);
		server.tickRateManager().setTickRate(20f);
		done.run();
	}
}
