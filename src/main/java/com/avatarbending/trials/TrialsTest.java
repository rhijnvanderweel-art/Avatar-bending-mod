package com.avatarbending.trials;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.block.TrialVeilBlock;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModItems;

/**
 * Part of the CI smoke test (decision 135; the world test calls it in the full and lite jars, and {@link #classic} in
 * the classic ones, decision 137): the Avatar trials' layout and dimension are there; every room is placed for real at
 * an instance no player is ever given (a negative one); each room's start leaves room to stand on a floor and its orb
 * floats free; the hall's four gates are filled with closed veils of their own element, which the game opens and seals
 * as a player goes; the water room's pool is still water and its way out a veil; the earth course ends on a platform
 * high above its start; the fire grid has every square; and a Potion of Trials lost in the world puts the dragon egg
 * back on the End's fountain, once. Fake players never tick and are in no player list, so walking the trials with the
 * orb is tried by hand (TESTING.md).
 */
public final class TrialsTest {
	private static final int INSTANCE = -3;

	private TrialsTest() {
	}

	public static void run(MinecraftServer server, List<String> problems) {
		if (!TrialLayout.loaded()) {
			problems.add("trials: the layout (data/avatarbending/trials/layout.json) was not loaded");
			return;
		}
		ServerLevel level = Trials.level(server);
		if (level == null) {
			problems.add("trials: the trials dimension " + Trials.LEVEL.identifier() + " is missing");
			return;
		}
		for (String room : List.of("hall", "water", "earth", "fire")) {
			if (!Trials.place(level, INSTANCE, room)) {
				problems.add("trials: the " + room + " room could not be placed");
				return;
			}
			startFree(level, room, problems);
		}
		hall(level, problems);
		water(level, problems);
		earth(level, problems);
		fire(level, problems);
		egg(server, problems);
	}

	/**
	 * The classic jars (decision 137; the world test calls this instead of {@link #run}): no trials at all. The layout is
	 * not loaded, there is no trials dimension, and the potion's recipe, the rooms and the six trial achievements are not
	 * in the data (Avatar of Everything is); a Potion of Trials brought from a world played with another jar is refused
	 * and kept; a player saved in the middle of the trials by another jar comes home with their things on joining.
	 */
	public static void classic(MinecraftServer server, List<String> problems) {
		if (TrialLayout.loaded()) problems.add("classic: the trials' layout was loaded");
		if (Trials.level(server) != null) problems.add("classic: the trials dimension " + Trials.LEVEL.identifier() + " is there");
		for (String path : List.of("recipe/potion_of_trials.json", "trials/layout.json", "structure/trials/hall.nbt", "dimension/trials.json")) {
			if (server.getResourceManager().getResource(AvatarBending.id(path)).isPresent()) problems.add("classic: data/avatarbending/" + path + " is in the jar");
		}
		for (String name : List.of("the_trials_begin", "on_the_wind", "still_waters", "the_long_climb", "through_the_fire", "the_avatar_reborn")) {
			if (server.getAdvancements().get(AvatarBending.id("bending/" + name)) != null) problems.add("classic: the trial achievement " + name + " is there");
		}
		if (server.getAdvancements().get(AvatarBending.id("bending/every_achievement")) == null) problems.add("classic: Avatar of Everything is missing");
		ServerLevel overworld = server.overworld();
		FakePlayer p = FakePlayer.get(overworld, new GameProfile(UUID.nameUUIDFromBytes("avatarbending:classic_test".getBytes(StandardCharsets.UTF_8)),
				"classic_test"));
		BenderData d = Benders.data(p);
		try {
			d.setElement(Element.WATER);
			ItemStack potion = new ItemStack(ModItems.POTION_OF_TRIALS);
			Trials.drink(p, potion);
			if (potion.getCount() != 1) problems.add("classic: drinking a Potion of Trials used it up");
			if (Trials.active(p)) problems.add("classic: drinking a Potion of Trials took the player into the trials");
			// saved by another jar in the trials' hall, with three diamonds and Speed kept safe
			p.getInventory().clearContent();
			TrialState s = new TrialState();
			s.active = true;
			s.instance = 0;
			s.room = "hall";
			s.element = Element.WATER.id();
			Vec3 home = new Vec3(16.5, 200, 16.5); // where they drank (the fake player is in no chunk: any spot will do)
			s.back = new TrialState.Return(Level.OVERWORLD, home, 0f, 0f);
			s.items = new java.util.ArrayList<>(List.of(new ItemStack(Items.DIAMOND, 3)));
			s.effects = new java.util.ArrayList<>(List.of(new MobEffectInstance(MobEffects.SPEED, 1200)));
			p.setAttached(ModAttachments.TRIAL_STATE, s);
			Trials.rejoined(p);
			ItemStack first = p.getInventory().getItem(0);
			if (Trials.active(p)) problems.add("classic: a player saved in the trials by another jar is still in them after joining");
			if (!first.is(Items.DIAMOND) || first.getCount() != 3) problems.add("classic: a player saved in the trials got back " + first + ", not their 3 diamonds");
			if (!p.hasEffect(MobEffects.SPEED)) problems.add("classic: a player saved in the trials did not get their effects back");
			if (p.position().distanceTo(home) > 1) problems.add("classic: a player saved in the trials was put at " + p.blockPosition().toShortString() + ", not where they drank");
		} finally {
			p.getInventory().clearContent();
			p.removeAllEffects();
			p.setAttached(ModAttachments.TRIAL_STATE, new TrialState());
			d.setElement(null);
		}
		AvatarBending.LOGGER.info("World test: the classic jar leaves out the trials of the Avatar");
	}

	/** Where a player arrives in a room: two blocks to stand in, a floor under them; the orb floats in the open. */
	private static void startFree(ServerLevel level, String room, List<String> problems) {
		TrialLayout.Room r = TrialLayout.room(room);
		BlockPos feet = BlockPos.containing(TrialLayout.world(INSTANCE, room, r.start()));
		for (BlockPos q : List.of(feet, feet.above())) {
			if (solid(level, q)) problems.add("trials: the " + room + " room's start " + q.toShortString() + " is inside " + name(level, q));
		}
		if (!solid(level, feet.below())) problems.add("trials: nothing to stand on under the " + room + " room's start (" + name(level, feet.below()) + ")");
		BlockPos orb = BlockPos.containing(TrialLayout.world(INSTANCE, room, r.orb()));
		if (solid(level, orb)) problems.add("trials: the " + room + " room's orb is inside " + name(level, orb));
	}

	/** The gates: closed veils of their own element, opened when the player agrees, sealed when a trial is passed. */
	private static void hall(ServerLevel level, List<String> problems) {
		for (String trial : Trials.TRIALS) veils(level, trial, TrialVeilBlock.Gate.CLOSED, problems);
		TrialState s = new TrialState();
		s.instance = INSTANCE;
		s.accepted = true;
		Trials.setGates(level, s);
		for (String trial : Trials.TRIALS) veils(level, trial, TrialVeilBlock.Gate.OPEN, problems);
		s.done.add("air");
		Trials.setGates(level, s);
		veils(level, "air", TrialVeilBlock.Gate.SEALED, problems);
		veils(level, "water", TrialVeilBlock.Gate.OPEN, problems);
	}

	private static void veils(ServerLevel level, String trial, TrialVeilBlock.Gate want, List<String> problems) {
		JsonArray plane = Trials.gate(trial).getAsJsonArray("plane");
		BlockPos a = Trials.at(INSTANCE, "hall", plane.get(0).getAsJsonArray()), b = Trials.at(INSTANCE, "hall", plane.get(1).getAsJsonArray());
		int ok = 0, total = 0;
		String other = null;
		for (BlockPos q : BlockPos.betweenClosed(a, b)) {
			total++;
			BlockState st = level.getBlockState(q);
			if (st.is(ModBlocks.TRIAL_VEIL) && st.getValue(TrialVeilBlock.KIND).getSerializedName().equals(trial) && st.getValue(TrialVeilBlock.GATE) == want) ok++;
			else if (other == null) other = q.toShortString() + " is " + st;
		}
		if (total == 0 || ok != total) {
			problems.add("trials: " + ok + " of the " + total + " blocks of the hall's " + trial + " gate are " + want.getSerializedName() + " " + trial
					+ " veils (" + other + ")");
		}
	}

	/** The pool: still water over most of it (half walls stand in it), a veil over the way out. */
	private static void water(ServerLevel level, List<String> problems) {
		TrialLayout.Room r = TrialLayout.room("water");
		BlockPos origin = TrialLayout.origin(INSTANCE, "water");
		AABB pool = r.box("pool").world(origin);
		int cells = (int) Math.round((pool.maxX - pool.minX) * (pool.maxZ - pool.minZ));
		int water = count(level, pool, ModBlocks.TRIAL_WATER);
		if (water < cells * 0.7) problems.add("trials: the water room's pool holds " + water + " blocks of still water for its " + cells + " cells");
		if (count(level, r.box("exit").world(origin), ModBlocks.TRIAL_VEIL) == 0) problems.add("trials: no veil over the water room's way out");
	}

	/** The earth course climbs: its finish is high above the start and has a platform under it. */
	private static void earth(ServerLevel level, List<String> problems) {
		TrialLayout.Room r = TrialLayout.room("earth");
		BlockPos origin = TrialLayout.origin(INSTANCE, "earth");
		AABB finish = r.box("finish").world(origin);
		if (finish.minY - (origin.getY() + r.start().y) < 20) {
			problems.add("trials: the earth course's finish is only " + (finish.minY - origin.getY() - r.start().y) + " blocks above its start");
		}
		AABB under = new AABB(finish.minX, finish.minY - 1, finish.minZ, finish.maxX, finish.minY, finish.maxZ);
		int floor = 0;
		for (BlockPos q : blocks(under)) {
			if (solid(level, q)) floor++;
		}
		if (floor == 0) problems.add("trials: nothing to stand on at the earth course's finish (y " + (int) (finish.minY - 1) + ")");
	}

	/** The fire grid: squares by squares tiles of tile by tile blocks each. */
	private static void fire(ServerLevel level, List<String> problems) {
		JsonObject grid = TrialLayout.room("fire").json().getAsJsonObject("grid");
		int squares = grid.get("squares").getAsInt(), tile = grid.get("tile").getAsInt();
		BlockPos corner = TrialLayout.origin(INSTANCE, "fire").offset(grid.get("x").getAsInt(), grid.get("y").getAsInt(), grid.get("z").getAsInt());
		int span = squares * (tile + 1) - 1;
		int tiles = count(level, new AABB(corner.getX(), corner.getY(), corner.getZ(), corner.getX() + span, corner.getY() + 1, corner.getZ() + span),
				ModBlocks.TRIAL_TILE);
		if (tiles != squares * squares * tile * tile) problems.add("trials: the fire grid has " + tiles + " tiles, not " + squares * squares * tile * tile);
	}

	/**
	 * A Potion of Trials gone for good (a burned or despawned item) brings the egg back on the End's fountain at the end
	 * of the tick, also while nobody has the End's centre loaded (the test's world never went there: round 27's release
	 * build showed the egg could not come back then); a second loss does not stack another on it; an emptied item
	 * (picked up) brings nothing. The egg is taken away again after.
	 */
	private static void egg(MinecraftServer server, List<String> problems) {
		ServerLevel end = server.getLevel(Level.END);
		if (end == null) return;
		boolean cold = !end.hasChunk(0, 0);
		BlockPos before = DragonEgg.respawn(server);
		if (before == null) {
			problems.add("trials: the dragon egg could not be put back on the End's fountain" + (cold ? " while the End's centre was not loaded" : ""));
			return;
		}
		end.setBlock(before, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		ServerLevel overworld = server.overworld();
		ItemEntity empty = new ItemEntity(overworld, 0, 100, 0, ItemStack.EMPTY);
		empty.discard();
		Trials.onUnload(empty, overworld);
		if (DragonEgg.returnLost(server) != null || end.getBlockState(before).is(Blocks.DRAGON_EGG)) problems.add("trials: a picked-up Potion of Trials brought the egg back");
		end.setBlock(before, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
		ItemEntity lost = new ItemEntity(overworld, 0, 100, 0, new ItemStack(ModItems.POTION_OF_TRIALS));
		lost.discard();
		Trials.onUnload(lost, overworld);
		// what the end of the tick does (Trials.tick)
		BlockPos back = DragonEgg.returnLost(server);
		if (back == null || !end.getBlockState(back).is(Blocks.DRAGON_EGG)) {
			problems.add("trials: a lost Potion of Trials did not bring the dragon egg back" + (back == null ? "" : " (nothing at " + back.toShortString() + ")"));
			return;
		}
		BlockPos at = DragonEgg.respawn(server);
		if (at == null) {
			problems.add("trials: a second return found no dragon egg on the End's fountain");
			return;
		}
		if (!end.getBlockState(at).is(Blocks.DRAGON_EGG)) problems.add("trials: the dragon egg is not where the fountain's top is (" + at.toShortString() + ")");
		int eggs = 0;
		for (int dy = -3; dy <= 3; dy++) {
			if (end.getBlockState(at.above(dy)).is(Blocks.DRAGON_EGG)) eggs++;
		}
		if (eggs != 1) problems.add("trials: " + eggs + " dragon eggs on the End's fountain after two returns");
		end.setBlock(at, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
	}

	private static boolean solid(ServerLevel level, BlockPos q) {
		return !level.getBlockState(q).getCollisionShape(level, q).isEmpty();
	}

	private static String name(ServerLevel level, BlockPos q) {
		return BuiltInRegistries.BLOCK.getKey(level.getBlockState(q).getBlock()).getPath();
	}

	/** The blocks of a box whose upper corner is exclusive. */
	private static Iterable<BlockPos> blocks(AABB box) {
		return BlockPos.betweenClosed((int) Math.floor(box.minX), (int) Math.floor(box.minY), (int) Math.floor(box.minZ), (int) Math.ceil(box.maxX) - 1,
				(int) Math.ceil(box.maxY) - 1, (int) Math.ceil(box.maxZ) - 1);
	}

	private static int count(ServerLevel level, AABB box, Block block) {
		int n = 0;
		for (BlockPos q : blocks(box)) {
			if (level.getBlockState(q).is(block)) n++;
		}
		return n;
	}
}
