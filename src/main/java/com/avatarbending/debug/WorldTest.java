package com.avatarbending.debug;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mojang.authlib.GameProfile;

import net.fabricmc.fabric.api.entity.FakePlayer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.blood.Possession;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.bender.SubElement;
import com.avatarbending.combat.BendingDamage;
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.npc.BenderNpc;
import com.avatarbending.npc.EvilMeter;
import com.avatarbending.npc.IrohDialogue;
import com.avatarbending.npc.NpcVariant;
import com.avatarbending.npc.Npcs;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModItems;
import com.avatarbending.world.structure.PartsStructure;

/**
 * Part of the CI smoke test: every overworld structure is generated and placed for real, far away in the overworld
 * (site checks off, whatever the ground there), and its key blocks and residents are counted; then Hama's key, Iroh's
 * one scroll and the evil meter are tried with fake players.
 */
public final class WorldTest {
	/** How far out the tests build (the extensions' tests too). */
	public static final int FAR = 40000;

	private WorldTest() {
	}

	static void run(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		structures(server, level, problems);
		characters(level, problems);
		// decision 138: each extension the jar holds checks its own things (the Koizilla, the spirit wilds, the trials)
		com.avatarbending.extension.Extensions.worldTest(server, problems);
		earthLift(server, problems);
		// decision 136: water's slot order (Water Whip 1, Tide Shield 2), old saves moved, vanilla experience
		com.avatarbending.bender.ProgressionTest.run(server, problems);
		// decision 138: a player saved in a level the jar does not have wakes at their respawn point
		com.avatarbending.world.LostLevelTest.run(server, problems);
	}

	/**
	 * Earth Lift (decision 131), on ground built for it far out: a grown tree is found whole (logs and its leaves, its foot
	 * first) and a column of logs with no leaves is no tree; a piece of ground is all earth, deepest in the middle and
	 * within the radius; and a mass let fall comes down on the grid and its blocks are in the world again.
	 */
	private static void earthLift(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		int x0 = FAR + 900, z0 = FAR + 900;
		for (int cx = -2; cx <= 2; cx++) {
			for (int cz = -2; cz <= 2; cz++) level.getChunk((x0 >> 4) + cx, (z0 >> 4) + cz);
		}
		int y0 = 120;
		var dirt = net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
		var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
		var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
		for (int dx = -14; dx <= 14; dx++) {
			for (int dz = -8; dz <= 8; dz++) {
				for (int dy = -4; dy <= 12; dy++) {
					level.setBlock(new BlockPos(x0 + dx, y0 + dy, z0 + dz), dy < 0 ? dirt : dy == 0 ? grass : air, 2);
				}
			}
		}
		// a grown tree: a trunk five high, a crown of leaves round its top
		BlockPos foot = new BlockPos(x0 - 8, y0 + 1, z0);
		var log = net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState();
		var leaf = net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState();
		for (int dy = 0; dy < 5; dy++) level.setBlock(foot.above(dy), log, 2);
		int leaves = 0;
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				for (int dy = 3; dy <= 5; dy++) {
					BlockPos q = foot.offset(dx, dy, dz);
					if ((dx == 0 && dz == 0 && dy < 5) || (Math.abs(dx) == 2 && Math.abs(dz) == 2)) continue;
					level.setBlock(q, leaf, 2);
					leaves++;
				}
			}
		}
		// a "house": logs with no leaves, on stone
		BlockPos post = new BlockPos(x0 + 8, y0 + 1, z0);
		level.setBlock(post.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
		for (int dy = 0; dy < 4; dy++) level.setBlock(post.above(dy), log, 2);
		var c = com.avatarbending.config.BendingConfig.get().section(com.avatarbending.ability.Abilities.EARTH_LIFT.configSection());
		List<BlockPos> tree = com.avatarbending.ability.earth.EarthLift.tree(level, foot.above(2), c);
		if (tree.size() != 5 + leaves) {
			problems.add("earth lift: the tree came as " + tree.size() + " blocks, not its 5 logs and " + leaves + " leaves (its foot is "
					+ blockName(level, foot) + " on " + blockName(level, foot.below()) + ")");
		}
		else if (!tree.get(0).equals(foot)) problems.add("earth lift: the tree's first block is " + tree.get(0).toShortString() + ", not its foot");
		if (!com.avatarbending.ability.earth.EarthLift.tree(level, foot.offset(1, 4, 1), c).equals(tree)) {
			problems.add("earth lift: looking at the tree's leaves does not find the same tree");
		}
		if (!com.avatarbending.ability.earth.EarthLift.tree(level, post.above(1), c).isEmpty()) problems.add("earth lift: a column of logs with no leaves counts as a tree");
		BlockPos mid = new BlockPos(x0 + 2, y0, z0);
		List<BlockPos> ground = com.avatarbending.ability.earth.EarthLift.ground(level, mid, 5f, c);
		int deepest = 0;
		for (BlockPos q : ground) {
			if (!com.avatarbending.ability.earth.EarthLift.earth(level.getBlockState(q))) problems.add("earth lift: " + q.toShortString() + " in the ground is not earth");
			if (Math.hypot(q.getX() - mid.getX(), q.getZ() - mid.getZ()) > 5.01) problems.add("earth lift: " + q.toShortString() + " lies outside the radius");
			deepest = Math.max(deepest, mid.getY() - q.getY() + 1);
		}
		AvatarBending.LOGGER.info("World test: Earth Lift takes {} blocks of ground (deepest {}) and a tree of {}", ground.size(), deepest, tree.size());
		if (ground.size() < 60 || deepest < 3) {
			problems.add("earth lift: a radius-5 piece of ground is only " + ground.size() + " blocks, " + deepest + " deep (the middle is "
					+ blockName(level, mid) + ", over it " + blockName(level, mid.above()) + ")");
		}
		// a small mass let fall from four blocks up comes down on the grid, its blocks in the world again
		FakePlayer p = player(level, "BendingTestLift");
		var bender = new com.avatarbending.bender.PlayerBender(p);
		List<BlockPos> got = List.of(new BlockPos(0, 0, 0), new BlockPos(1, 0, 0), new BlockPos(0, 0, 1), new BlockPos(0, 1, 0));
		List<net.minecraft.world.level.block.state.BlockState> states = List.of(dirt, dirt, dirt, grass);
		String lump = com.avatarbending.entity.BlockLump.encode(BlockPos.ZERO, got, states);
		BlockPos drop = new BlockPos(x0 - 2, y0 + 5, z0 + 5);
		com.avatarbending.entity.LiftedEarth mass = com.avatarbending.entity.LiftedEarth.spawn(level, bender,
				com.avatarbending.ability.Abilities.EARTH_LIFT, false, lump, net.minecraft.world.phys.Vec3.atCenterOf(drop),
				net.minecraft.world.phys.Vec3.atCenterOf(drop));
		if (mass == null) {
			problems.add("earth lift: the lifted mass could not be made");
			return;
		}
		mass.drop(net.minecraft.world.phys.Vec3.ZERO);
		for (int t = 0; t < 200 && !mass.isRemoved(); t++) mass.tick();
		BlockPos landed = new BlockPos(drop.getX(), y0 + 1, drop.getZ());
		int back = 0;
		for (int i = 0; i < got.size(); i++) {
			if (level.getBlockState(landed.offset(got.get(i))).is(states.get(i).getBlock())) back++;
		}
		if (!mass.isRemoved()) problems.add("earth lift: a falling mass never landed");
		else if (back != got.size()) problems.add("earth lift: " + back + " of " + got.size() + " blocks of a dropped mass are in the world where it landed on "
				+ landed.below().toShortString());
	}

	// ------------------------------------------------------------------ structures

	private static void structures(MinecraftServer server, ServerLevel level, List<String> problems) {
		var registry = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		var randomState = level.getChunkSource().randomState();
		PartsStructure.ignoreSiteChecks = true;
		try {
			int i = 0;
			for (String name : List.of("fire_temple", "northern_water_tribe", "hamas_village", "irohs_tea_camp", "fire_temple_roku", "air_temple",
					"kyoshi_island", "fn_wreck")) {
				Optional<Holder.Reference<Structure>> holder = registry.get(ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(name)));
				if (holder.isEmpty()) continue; // reported by SmokeTest.check
				// decision 133: on some seeds the world grew one of the mod's structures of its own where the test places one
				// (an air temple's statues, doors and plaques were all counted twice): move along until the ground is free
				StructureStart start = StructureStart.INVALID_START;
				BoundingBox box = null;
				for (int attempt = 0; attempt < 6; attempt++) {
					ChunkPos chunk = new ChunkPos((FAR + i * 512) >> 4, (FAR + attempt * 1024) >> 4);
					start = holder.get().value().generate(holder.get(), level.dimension(), server.registryAccess(), generator,
							generator.getBiomeSource(), randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED), randomState,
							level.getStructureTemplateManager(), level.getSeed(), chunk, 0,
							level, b -> true);
					if (!start.isValid()) continue;
					box = start.getBoundingBox();
					for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
						for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.getChunk(cx, cz);
					}
					BlockPos taken = modBlockIn(level, box);
					if (taken == null) break;
					AvatarBending.LOGGER.info("World test: {} would overlap a structure the world grew itself (at {}), moving on", name, taken);
					start = StructureStart.INVALID_START;
				}
				i++;
				if (!start.isValid()) {
					problems.add(name + ": the structure could not be generated on free ground (six spots tried)");
					continue;
				}
				// decision 131: on some seeds the world grew a Water Tribe of its own close by, whose Tui and La were counted
				// with the placed one's: only the fish the placing brings count
				int fishBefore = level.getEntitiesOfClass(SpiritFish.class, AABB.of(box).inflate(4)).size();
				for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
					for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
						ChunkPos cp = new ChunkPos(cx, cz);
						start.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
								new BoundingBox(cp.getMinBlockX(), level.getMinY(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxY(), cp.getMaxBlockZ()), cp);
					}
				}
				check(name, level, box, start.getPieces().size(), fishBefore, problems);
			}
		} finally {
			PartsStructure.ignoreSiteChecks = false;
		}
	}

	/** A block of the mod already standing in the box (part of a structure the world grew itself), or null. */
	private static BlockPos modBlockIn(ServerLevel level, BoundingBox box) {
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState s = level.getBlockState(q);
			if (!s.isAir() && BuiltInRegistries.BLOCK.getKey(s.getBlock()).getNamespace().equals(AvatarBending.MOD_ID)) return q.immutable();
		}
		return null;
	}

	private static void check(String name, ServerLevel level, BoundingBox box, int pieces, int fishBefore, List<String> problems) {
		int mats = 0, lenses = 0, spiritWater = 0, hamaChests = 0, chests = 0, solid = 0, pedestals = 0, doors = 0, barriers = 0;
		int dials = 0, seals = 0;
		BlockPos sealKey = null, doorHinge = null;
		java.util.Map<String, Integer> statues = new java.util.TreeMap<>();
		List<BlockPos> lensAt = new java.util.ArrayList<>();
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState s = level.getBlockState(q);
			if (s.isAir()) continue;
			solid++;
			if (s.is(ModBlocks.MEDITATION_MAT)) mats++;
			else if (s.is(ModBlocks.SUN_LENS)) {
				lenses++;
				lensAt.add(q.immutable());
			} else if (s.is(ModBlocks.SPIRIT_WATER)) spiritWater++;
			else if (s.is(ModBlocks.HAMAS_CHEST)) hamaChests++;
			else if (s.is(Blocks.CHEST)) chests++;
			else if (s.is(ModBlocks.STATUE_PEDESTAL)) pedestals++;
			else if (s.is(ModBlocks.SANCTUARY_DOOR)) {
				doors++;
				if (s.getValue(com.avatarbending.block.SanctuaryDoorBlock.SIDE) == com.avatarbending.block.SanctuaryDoorBlock.Side.LEFT) doorHinge = q.immutable();
			} else if (s.is(ModBlocks.MOON_DIAL)) dials++;
			else if (s.is(ModBlocks.OASIS_SEAL)) {
				seals++;
				if (s.getValue(com.avatarbending.block.OasisSealBlock.KEY)) sealKey = q.immutable();
			}
			else if (s.is(ModBlocks.DOOR_BARRIER)) barriers++;
			else if (s.is(ModBlocks.STATUE) && level.getBlockEntity(q) instanceof com.avatarbending.block.StatueBlockEntity st) {
				statues.merge(st.statue(), 1, Integer::sum);
			}
		}
		AABB area = AABB.of(box).inflate(4);
		List<BenderNpc> npcs = level.getEntitiesOfClass(BenderNpc.class, area);
		long hama = npcs.stream().filter(n -> n.variant() == NpcVariant.HAMA).count();
		long iroh = npcs.stream().filter(n -> n.variant() == NpcVariant.IROH).count();
		long tribe = npcs.stream().filter(n -> n.variant() == NpcVariant.TRIBE).count();
		int fish = level.getEntitiesOfClass(SpiritFish.class, area).size() - fishBefore;
		long nomads = npcs.stream().filter(n -> n.variant() == NpcVariant.AIR_NOMAD).count();
		long warriors = npcs.stream().filter(n -> n.variant() == NpcVariant.KYOSHI_WARRIOR).count();
		if (!statues.isEmpty() || nomads > 0 || warriors > 0 || doors > 0) {
			AvatarBending.LOGGER.info("World test: {} statues {}, pedestals {}, doors {}, door barriers {}, nomads {}, warriors {}", name, statues, pedestals,
					doors, barriers, nomads, warriors);
		}
		AvatarBending.LOGGER.info("World test: {} placed in {} pieces over {}: {} blocks, mats {}, sun lenses {}, spirit water {}, Hama's chests {}, "
				+ "chests {}, Hama {}, Iroh {}, tribe {}, fish {}", name, pieces, box, solid, mats, lenses, spiritWater, hamaChests, chests, hama,
				iroh, tribe, fish);
		switch (name) {
			case "fire_temple" -> {
				if (mats < 9) problems.add("fire_temple: " + mats + " meditation mat blocks (expected 9)");
				if (lenses != 9) problems.add("fire_temple: " + lenses + " sun lenses (expected 9)");
				for (BlockPos lens : lensAt) shaft(level, lens, box, problems);
			}
			case "northern_water_tribe" -> {
				if (spiritWater < 10) problems.add("northern_water_tribe: only " + spiritWater + " spirit water blocks");
				if (fish != 2) problems.add("northern_water_tribe: " + fish + " spirit fish (expected Tui and La)");
				if (tribe < 4) problems.add("northern_water_tribe: " + tribe + " water tribe benders (expected 6)");
				if (dials != 4) problems.add("northern_water_tribe: " + dials + " moon dials (expected 4)");
				if (seals != 9) problems.add("northern_water_tribe: " + seals + " moon seal blocks (expected 9)");
				if (sealKey == null) problems.add("northern_water_tribe: the moon seal has no key block");
				else oasisRiddle(level, sealKey, problems);
			}
			case "hamas_village" -> {
				if (hamaChests != 1) problems.add("hamas_village: " + hamaChests + " locked chests (expected 1)");
				if (hama != 1) problems.add("hamas_village: " + hama + " Hamas (expected 1)");
			}
			case "irohs_tea_camp" -> {
				if (chests < 1) problems.add("irohs_tea_camp: no chest");
				if (iroh != 1) problems.add("irohs_tea_camp: " + iroh + " Irohs (expected 1)");
			}
			// decision 115: the new structures
			case "fire_temple_roku" -> {
				if (mats < 9) problems.add("fire_temple_roku: " + mats + " meditation mat blocks (expected 9)");
				if (lenses != 9) problems.add("fire_temple_roku: " + lenses + " sun lenses (expected 9)");
				for (BlockPos lens : lensAt) shaft(level, lens, box, problems);
				if (statues.getOrDefault("roku_temple", 0) != 1) problems.add("fire_temple_roku: Roku's statue missing (" + statues + ")");
			}
			case "air_temple" -> {
				for (String id : com.avatarbending.world.sanctuary.Statues.ids()) {
					if (id.equals("roku_temple") || id.equals("kyoshi_island")) continue;
					if (statues.getOrDefault(id, 0) != 1) problems.add("air_temple: statue " + id + " found " + statues.getOrDefault(id, 0) + " times");
				}
				if (pedestals < 16) problems.add("air_temple: " + pedestals + " statue pedestals (expected 16)");
				if (doors != 2) problems.add("air_temple: " + doors + " sanctuary door hinges (expected 2)");
				if (barriers != 94) problems.add("air_temple: " + barriers + " doorway barrier blocks (expected 94)");
				if (nomads < 6) problems.add("air_temple: " + nomads + " Air Nomads (expected 6)");
				if (chests < 3) problems.add("air_temple: " + chests + " chests (expected 3)");
				airStatues(level, box, problems);
				if (doorHinge != null) doorCutscene(level, doorHinge, problems);
			}
			case "kyoshi_island" -> {
				if (statues.getOrDefault("kyoshi_island", 0) != 1) problems.add("kyoshi_island: Kyoshi's statue missing (" + statues + ")");
				if (pedestals < 1) problems.add("kyoshi_island: no statue pedestal");
				if (warriors < 7) problems.add("kyoshi_island: " + warriors + " Kyoshi Warriors (expected 7)");
				if (chests < 3) problems.add("kyoshi_island: " + chests + " chests (expected 3)");
			}
			case "fn_wreck" -> {
				if (chests < 5) problems.add("fn_wreck: " + chests + " chests (expected 5: three in the cabins, two in the treasure room)");
			}
			default -> {
			}
		}
	}

	/** The sanctuary's air statues: an avatar reads every air Avatar's plaque, and the air statues wake (their eyes light). */
	private static void airStatues(ServerLevel level, BoundingBox box, List<String> problems) {
		List<BlockPos> plaques = new java.util.ArrayList<>();
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (level.getBlockEntity(q) instanceof com.avatarbending.block.StatuePedestalBlockEntity pedestal) {
				com.avatarbending.world.sanctuary.Statues.Info info = com.avatarbending.world.sanctuary.Statues.get(pedestal.statue());
				if (info != null && info.glow() == com.avatarbending.world.sanctuary.Statues.Glow.EYES) plaques.add(q.immutable());
			}
		}
		if (plaques.size() != 4) {
			problems.add("air_temple: " + plaques.size() + " air statue plaques (expected 4)");
			return;
		}
		FakePlayer avatar = player(level, "BendingTestAvatar");
		ElementService.assign(avatar, Element.AVATAR);
		BlockPos first = plaques.getFirst();
		avatar.snapTo(first.getX() + 0.5, first.getY() + 1, first.getZ() + 0.5, 0f, 0f);
		for (BlockPos q : plaques) {
			com.avatarbending.world.sanctuary.Sanctuary.read(avatar, q, ((com.avatarbending.block.StatuePedestalBlockEntity) level.getBlockEntity(q)).statue());
		}
		int lit = 0;
		for (com.avatarbending.block.StatueBlockEntity s : com.avatarbending.world.sanctuary.Statues.near(level, first, 64)) {
			if (s.lit()) lit++;
		}
		AvatarBending.LOGGER.info("World test: the air plaques woke {} statues", lit);
		if (lit < 4) problems.add("air_temple: reading every air plaque woke " + lit + " statues (expected the 4 air Avatars)");
		com.avatarbending.world.sanctuary.Sanctuary.forget(avatar.getUUID());
	}

	/**
	 * The oasis riddle (decision 118): wrong faces keep the seal shut; the moon's waking on the dials, left to right,
	 * opens every block of it; closing shuts it again and turns the dials away from the answer.
	 */
	private static void oasisRiddle(ServerLevel level, BlockPos key, List<String> problems) {
		Direction facing = level.getBlockState(key).getValue(com.avatarbending.block.OasisSealBlock.FACING);
		List<BlockPos> dials = com.avatarbending.world.oasis.OasisSeals.dials(level, key, facing);
		List<BlockPos> seal = com.avatarbending.world.oasis.OasisSeals.sealBlocks(level, key);
		if (dials.size() != 4 || seal.size() != 9) {
			problems.add("northern_water_tribe: the seal finds " + dials.size() + " dials and " + seal.size() + " seal blocks (expected 4 and 9)");
			return;
		}
		if (com.avatarbending.world.oasis.OasisSeals.dialTurned(level, dials.getFirst())) problems.add("northern_water_tribe: the seal opened for the built (wrong) faces");
		int[] want = com.avatarbending.config.BendingConfig.get().ints("world.oasis.solution");
		for (int i = 0; i < dials.size(); i++) {
			BlockState d = level.getBlockState(dials.get(i));
			level.setBlock(dials.get(i), d.setValue(com.avatarbending.block.MoonDialBlock.PHASE, want[i]), 3);
		}
		boolean opened = com.avatarbending.world.oasis.OasisSeals.dialTurned(level, dials.getLast());
		long open = seal.stream().filter(p -> level.getBlockState(p).getValue(com.avatarbending.block.OasisSealBlock.OPEN)).count();
		AvatarBending.LOGGER.info("World test: the oasis riddle opened {} of {} seal blocks", open, seal.size());
		if (!opened || open != seal.size()) problems.add("northern_water_tribe: the right moon faces opened " + open + " of " + seal.size() + " seal blocks");
		com.avatarbending.world.oasis.OasisSeals.close(level, key);
		if (level.getBlockState(key).getValue(com.avatarbending.block.OasisSealBlock.OPEN)) problems.add("northern_water_tribe: the seal did not close");
		if (com.avatarbending.world.oasis.OasisSeals.solved(level, dials)) problems.add("northern_water_tribe: closing left the dials on the answer");
	}

	/**
	 * The sanctuary doors' cutscene (decision 118): an airbending player starts it (and cannot be hurt in it); a second
	 * one cannot while it runs.
	 */
	private static void doorCutscene(ServerLevel level, BlockPos hinge, List<String> problems) {
		FakePlayer first = player(level, "BendingTestDoorA");
		FakePlayer second = player(level, "BendingTestDoorB");
		BlockState door = level.getBlockState(hinge);
		Direction out = door.getValue(com.avatarbending.block.SanctuaryDoorBlock.FACING);
		Vec3 front = com.avatarbending.block.SanctuaryDoorBlock.doorwayFloorCentre(hinge, door).add(out.getStepX() * 3.0, 0, out.getStepZ() * 3.0);
		first.snapTo(front.x, front.y, front.z, 0f, 0f);
		second.snapTo(front.x + 1, front.y, front.z, 0f, 0f);
		boolean started = com.avatarbending.world.sanctuary.DoorCutscene.start(first, level, hinge);
		boolean guarded = com.avatarbending.combat.CutsceneGuard.isProtected(first);
		boolean again = com.avatarbending.world.sanctuary.DoorCutscene.start(second, level, hinge);
		AvatarBending.LOGGER.info("World test: door cutscene started {}, protected {}, a second one started {}", started, guarded, again);
		if (!started) problems.add("air_temple: the door cutscene did not start");
		if (!guarded) problems.add("air_temple: the player in the door cutscene can be hurt");
		if (again) problems.add("air_temple: a second door cutscene started at the same door");
		com.avatarbending.world.sanctuary.DoorCutscene.forget(first);
		com.avatarbending.world.sanctuary.DoorCutscene.forget(second);
		com.avatarbending.combat.CutsceneGuard.forget(first.getUUID());
	}

	/** The sun shaft: only air and glass above a lens up to the sky, only air below it down to the mat. */
	private static void shaft(ServerLevel level, BlockPos lens, BoundingBox box, List<String> problems) {
		for (int y = lens.getY() + 1; y <= box.maxY() + 2; y++) {
			BlockState s = level.getBlockState(new BlockPos(lens.getX(), y, lens.getZ()));
			if (!s.isAir() && !s.is(BlockTags.IMPERMEABLE)) {
				problems.add("fire_temple: " + s.getBlock() + " blocks the sun shaft above the lens at " + lens.toShortString());
				return;
			}
		}
		for (int y = lens.getY() - 1; y > lens.getY() - 24; y--) {
			BlockState s = level.getBlockState(new BlockPos(lens.getX(), y, lens.getZ()));
			if (s.isAir()) continue;
			if (!s.is(ModBlocks.MEDITATION_MAT)) problems.add("fire_temple: the sunbeam under " + lens.toShortString() + " lands on " + s.getBlock());
			return;
		}
		problems.add("fire_temple: nothing under the sun lens at " + lens.toShortString());
	}

	// ------------------------------------------------------------------ Hama's key, Iroh's scroll, the evil meter

	private static void characters(ServerLevel level, List<String> problems) {
		BlockPos at = new BlockPos(FAR, 200, FAR - 300);
		level.getChunk(at.getX() >> 4, at.getZ() >> 4);
		FakePlayer first = player(level, "BendingTestA");
		FakePlayer second = player(level, "BendingTestB");
		first.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 0f, 0f);
		second.snapTo(at.getX() + 0.5, at.getY(), at.getZ() - 2.5, 0f, 0f);

		// Hama's chest: locked without the key, opened (and the key used up) with it, the bloodbending scroll inside
		level.setBlock(at, ModBlocks.HAMAS_CHEST.defaultBlockState(), 3);
		BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false);
		ItemStack key = new ItemStack(ModItems.HAMAS_KEY);
		first.setItemInHand(InteractionHand.MAIN_HAND, key);
		level.getBlockState(at).useItemOn(key, level, first, InteractionHand.MAIN_HAND, hit);
		if (!level.getBlockState(at).is(Blocks.CHEST)) {
			problems.add("Hama's key did not open her chest");
		} else if (level.getBlockEntity(at) instanceof ChestBlockEntity chest) {
			chest.unpackLootTable(first);
			boolean scroll = false;
			for (int k = 0; k < chest.getContainerSize(); k++) scroll |= chest.getItem(k).is(ModItems.BLOODBENDING_SCROLL);
			if (!scroll) problems.add("Hama's chest held no bloodbending scroll");
		}
		if (!key.isEmpty()) problems.add("Hama's key was not used up");
		level.setBlock(at, Blocks.AIR.defaultBlockState(), 3);

		// Iroh: a calm fire master gets the scroll, the next one does not (one scroll per Iroh)
		BenderNpc iroh = Npcs.TYPES.get(NpcVariant.IROH).create(level, EntitySpawnReason.COMMAND);
		if (iroh == null) {
			problems.add("could not create Iroh");
			return;
		}
		iroh.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0f, 0f);
		iroh.setNoAi(true);
		level.addFreshEntity(iroh);
		for (FakePlayer p : List.of(first, second)) {
			ElementService.assign(p, Element.FIRE);
			ElementService.max(p);
			// /max teaches fire benders lightning too: a master who has not learned it yet is what Iroh is for
			Benders.data(p).subElements().remove(SubElement.LIGHTNING);
			EvilMeter.set(p, 0);
			IrohDialogue.open(p, iroh);
			IrohDialogue.choose(p, "lightning");
		}
		if (!holds(first.getInventory(), ModItems.LIGHTNING_SCROLL)) problems.add("Iroh did not give his scroll to a calm fire master");
		if (holds(second.getInventory(), ModItems.LIGHTNING_SCROLL)) problems.add("Iroh gave a second lightning scroll");
		if (!iroh.scrollGiven()) problems.add("Iroh does not remember giving his scroll");

		// the evil meter: a villager is 3 points; at irohHostile the band is EVIL
		EvilMeter.set(second, 0);
		// looked up by id: the vanilla field names of entity types moved around between versions
		var villager = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("villager")).create(level, EntitySpawnReason.COMMAND);
		if (villager instanceof LivingEntity v) EvilMeter.onKill(second, v);
		if (Math.abs(EvilMeter.points(second) - 3.0) > 1e-6) problems.add("killing a villager gave " + EvilMeter.points(second) + " evil points, not 3");
		EvilMeter.set(second, 12);
		if (EvilMeter.band(second) != EvilMeter.Band.EVIL) problems.add("12 evil points are not 'evil' for Iroh");
		AvatarBending.LOGGER.info("World test: Hama's key, Iroh's scroll and the evil meter checked");
		iroh.discard();
		IrohDialogue.forget(first.getUUID());
		IrohDialogue.forget(second.getUUID());

		// only a bending defeat makes an NPC drop anything (decision 108)
		BenderNpc hama = Npcs.TYPES.get(NpcVariant.HAMA).create(level, EntitySpawnReason.COMMAND);
		if (hama != null) {
			if (hama.bendingKill(level.damageSources().playerAttack(first))) problems.add("a sword kill counts as a bending kill");
			DamageSource blood = new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE)
					.getOrThrow(BendingDamage.Kind.BLOOD.key()), first, first);
			if (!hama.bendingKill(blood)) problems.add("a bloodbending kill does not count as a bending kill");
			hama.discard();
		}
		possession(level, at, first, second, problems);
	}

	/** Puppet Master possession (decision 107): a player's things swap and come back, a skeleton carries its bow and arrows. */
	private static void possession(ServerLevel level, BlockPos at, FakePlayer user, FakePlayer victim, List<String> problems) {
		for (FakePlayer p : List.of(user, victim)) {
			p.getInventory().clearContent();
			p.getEnderChestInventory().clearContent();
		}
		user.getInventory().setItem(0, new ItemStack(Items.DIRT));
		victim.getInventory().setItem(0, new ItemStack(Items.DIAMOND));
		victim.getEnderChestInventory().setItem(0, new ItemStack(Items.EMERALD));
		if (!Possession.begin(user, victim)) {
			problems.add("possession: a player could not possess another player");
			return;
		}
		if (!holds(user.getInventory(), Items.DIAMOND) || holds(user.getInventory(), Items.DIRT)) {
			problems.add("possession: the possessor does not hold the possessed player's inventory");
		}
		if (!user.getEnderChestInventory().getItem(0).is(Items.EMERALD)) problems.add("possession: the possessor does not have the possessed player's ender chest");
		if (!victim.isSpectator()) problems.add("possession: the possessed player is not watching as a spectator");
		user.getInventory().setItem(1, new ItemStack(Items.GOLD_INGOT)); // picked up in the body: it stays with the body
		Possession.tickAll(); // it must last: nothing may end it on its first ticks
		Possession.tickAll();
		if (!Possession.isPossessing(user)) problems.add("possession: it ended by itself right after it started (player)");
		Possession.release(user);
		if (!holds(user.getInventory(), Items.DIRT) || holds(user.getInventory(), Items.DIAMOND) || holds(user.getInventory(), Items.GOLD_INGOT)) {
			problems.add("possession: the possessor did not get their own inventory back");
		}
		if (!holds(victim.getInventory(), Items.DIAMOND) || !holds(victim.getInventory(), Items.GOLD_INGOT)) {
			problems.add("possession: the possessed player did not get the body's inventory back");
		}
		if (victim.isSpectator()) problems.add("possession: the possessed player is still a spectator");
		if (user.getAttached(ModAttachments.POSSESSION_BACKUP) != null) problems.add("possession: the possessor's backup was left behind");

		var type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("skeleton"));
		if (!(type.create(level, EntitySpawnReason.COMMAND) instanceof Mob skeleton)) {
			problems.add("possession: could not create a skeleton");
			return;
		}
		skeleton.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 4.5, 0f, 0f);
		skeleton.setNoAi(true);
		skeleton.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.BOW));
		skeleton.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
		level.addFreshEntity(skeleton);
		if (BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("cow")).create(level, EntitySpawnReason.COMMAND) instanceof LivingEntity cow
				&& Possession.canPossess(cow)) {
			problems.add("possession: a cow may be possessed");
		}
		if (!Possession.begin(user, skeleton)) {
			problems.add("possession: a player could not possess a skeleton");
		} else {
			if (!user.getMainHandItem().is(Items.BOW) || !holds(user.getInventory(), Items.ARROW)) problems.add("possession: a skeleton's body has no bow and arrows");
			if (!user.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)) problems.add("possession: a skeleton's helmet is not worn");
			user.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY); // taken off in the body
			Possession.tickAll(); // it must last: nothing may end it on its first ticks
			Possession.tickAll();
			if (!Possession.isPossessing(user)) problems.add("possession: it ended by itself right after it started (skeleton)");
			Possession.release(user);
			if (!skeleton.getMainHandItem().is(Items.BOW) || !skeleton.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) {
				problems.add("possession: the skeleton did not get its body back as it was left");
			}
			if (holds(user.getInventory(), Items.BOW) || !holds(user.getInventory(), Items.DIRT)) problems.add("possession: the skeleton's things stayed with the possessor");
		}
		skeleton.discard();
		AvatarBending.LOGGER.info("World test: Puppet Master possession checked");
	}

	/** A fake player for the tests (the extensions' tests too). */
	/** A block's id path, for problem texts. */
	public static String blockName(ServerLevel level, BlockPos pos) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
	}

	public static FakePlayer player(ServerLevel level, String name) {
		return FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes(("avatarbending:" + name).getBytes()), name));
	}

	private static boolean holds(Inventory inventory, Item item) {
		for (int k = 0; k < inventory.getContainerSize(); k++) {
			if (inventory.getItem(k).is(item)) return true;
		}
		return false;
	}
}
