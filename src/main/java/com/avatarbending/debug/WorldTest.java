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
import com.avatarbending.registry.ModEntities;
import com.avatarbending.registry.ModItems;
import com.avatarbending.world.structure.PartsStructure;

/**
 * Part of the CI smoke test: every overworld structure is generated and placed for real, far away in the overworld
 * (site checks off, whatever the ground there), and its key blocks and residents are counted; then Hama's key, Iroh's
 * one scroll and the evil meter are tried with fake players.
 */
final class WorldTest {
	private static final int FAR = 40000;

	private WorldTest() {
	}

	static void run(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		structures(server, level, problems);
		characters(level, problems);
		if (com.avatarbending.Edition.lite()) {
			// decision 132: the lite jar has no Koizilla and no spirit wilds; check that nothing of them is left
			liteLeavesOut(server, level, problems);
		} else {
			koizilla(server, level, problems);
			spiritWilds(server, problems);
			library(server, problems);
			koh(server, problems);
			wildSpirits(server, problems);
			insanityRises(server, problems);
			voidPassage(server, problems);
			entrances(server, problems);
		}
		earthLift(server, problems);
		// decision 135: the Avatar trials, in the full and lite jars; decision 137: none of them in the classic jars
		if (com.avatarbending.Edition.classic()) com.avatarbending.trials.TrialsTest.classic(server, problems);
		else com.avatarbending.trials.TrialsTest.run(server, problems);
		// decision 136: water's slot order (Water Whip 1, Tide Shield 2), old saves moved, vanilla experience
		com.avatarbending.bender.ProgressionTest.run(server, problems);
	}

	/**
	 * The lite jar (decision 132): no spirit wilds dimension, none of their structures or the entrances, no Potions of
	 * Spirit Passage or Peaceful, no achievements of the wilds or the Koizilla (Tui and La's stays), and nobody can be
	 * given the Koizilla.
	 */
	private static void liteLeavesOut(MinecraftServer server, ServerLevel level, List<String> problems) {
		if (server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL) != null) problems.add("lite: the spirit wilds dimension is there");
		var structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		for (String name : List.of("wan_shi_tongs_library", "kohs_lair", "fog_horn_1", "spirit_ruin_1", "fire_entrance", "water_entrance",
				"earth_entrance", "air_entrance")) {
			if (structures.get(ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(name))).isPresent()) problems.add("lite: the structure " + name + " is there");
		}
		for (String name : List.of("peaceful", "long_peaceful", "spirit_passage")) {
			if (BuiltInRegistries.POTION.get(ResourceKey.create(Registries.POTION, AvatarBending.id(name))).isPresent()) problems.add("lite: the potion " + name + " is there");
		}
		for (String name : List.of("koizilla", "the_way_below", "into_the_wilds", "face_to_face", "he_who_knows", "lost_in_the_fog")) {
			if (server.getAdvancements().get(AvatarBending.id("bending/" + name)) != null) problems.add("lite: the achievement " + name + " is there");
		}
		if (server.getAdvancements().get(AvatarBending.id("bending/a_fair_trade")) == null) problems.add("lite: Tui and La's achievement is missing");
		FakePlayer p = player(level, "BendingTestLite");
		com.avatarbending.bender.Benders.data(p).setStat(com.avatarbending.ability.koizilla.Koizilla.GRANTED, 1);
		if (com.avatarbending.ability.koizilla.Koizilla.granted(p)) problems.add("lite: a player can still be given the Koizilla");
		com.avatarbending.bender.Benders.data(p).setStat(com.avatarbending.ability.koizilla.Koizilla.GRANTED, 0);
		var house = server.reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, AvatarBending.id("chests/water_tribe_house")));
		if (house == net.minecraft.world.level.storage.loot.LootTable.EMPTY) problems.add("lite: the Water Tribe houses' loot table is missing");
		AvatarBending.LOGGER.info("World test: the lite jar leaves out the Koizilla and the spirit wilds");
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

	/**
	 * The element entrances (decision 130), placed for real in the overworld: each has its whole seal (every tile finds
	 * the same middle, whatever way the temple was turned) under its glyph; under the seal the 3 x 3 column is open all
	 * the way down to the bottom of the world and the shaft round it is closed (no way out sideways, no water or lava in
	 * it); a fake bender of another element is refused, one of the seal's element opens it, someone in its mouth starts
	 * down the shaft, and the seal closes again.
	 */
	private static void entrances(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		int i = 0;
		for (Element el : Element.CLASSIC) {
			String name = el.id() + "_entrance";
			int x = FAR + 4096 + i * 320, z = FAR + 2048;
			i++;
			BoundingBox box = StructurePlacer.place(server, level, name, x, z);
			if (box == null) {
				problems.add(name + ": the structure is missing or could not be generated");
				continue;
			}
			BlockPos middle = null;
			for (BlockPos q : BlockPos.betweenClosed(box.minX(), Math.max(box.minY(), level.getMinY()), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
				BlockState s = level.getBlockState(q);
				if (s.getBlock() instanceof com.avatarbending.block.EntranceSealBlock && s.getValue(com.avatarbending.block.EntranceSealBlock.PART) == 4) {
					middle = q.immutable();
					break;
				}
			}
			if (middle == null) {
				problems.add(name + ": no seal in the temple");
				continue;
			}
			int tiles = 0;
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos t = middle.offset(dx, 0, dz);
					BlockState s = level.getBlockState(t);
					if (s.is(ModBlocks.seal(el)) && com.avatarbending.world.entrance.Entrances.middle(t, s).equals(middle)) tiles++;
				}
			}
			if (tiles != 9) problems.add(name + ": " + tiles + " of the seal's 9 tiles are in place and know their middle");
			BlockPos glyph = null;
			for (int dy = 1; dy <= com.avatarbending.world.entrance.Entrances.GLYPH_SEARCH && glyph == null; dy++) {
				BlockState s = level.getBlockState(middle.above(dy));
				if (!s.isAir()) glyph = s.is(ModBlocks.glyph(el)) ? middle.above(dy) : BlockPos.ZERO;
			}
			if (glyph == null || glyph == BlockPos.ZERO) problems.add(name + ": the glyph is not the first thing above the seal");
			shaftOpen(level, name, middle, problems);
			unbreakable(level, name, middle, glyph == BlockPos.ZERO ? null : glyph, problems);
			sealUse(server, level, el, name, middle, problems);
		}
	}

	/** Under the seal: the falling column open to the bottom of the world, the shaft closed round it, no fluid in it. */
	private static void shaftOpen(ServerLevel level, String name, BlockPos middle, List<String> problems) {
		int blocked = 0, firstBlocked = Integer.MIN_VALUE;
		for (int y = middle.getY() - 1; y >= level.getMinY(); y--) {
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos q = new BlockPos(middle.getX() + dx, y, middle.getZ() + dz);
					if (!level.getBlockState(q).getCollisionShape(level, q).isEmpty() || !level.getFluidState(q).isEmpty()) {
						blocked++;
						if (firstBlocked == Integer.MIN_VALUE) firstBlocked = y;
					}
				}
			}
		}
		if (blocked > 0) problems.add(name + ": " + blocked + " blocks stop a fall down the shaft, the first at y " + firstBlocked);
		int r = com.avatarbending.world.entrance.ShaftShape.halfWidth();
		com.avatarbending.world.entrance.ShaftShape shape = com.avatarbending.world.entrance.Entrances.shape(level, middle);
		int leaks = 0, fluids = 0, firstLeak = Integer.MIN_VALUE;
		String how = "";
		for (int y = middle.getY() - 1; y >= level.getMinY(); y -= 2) {
			// the open blocks round the column at this height: none may reach the edge of the shaft's box
			java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>();
			java.util.Set<BlockPos> seen = new java.util.HashSet<>();
			todo.add(new BlockPos(middle.getX(), y, middle.getZ()));
			boolean leaked = false;
			BlockPos breach = null;
			while (!todo.isEmpty() && !leaked) {
				BlockPos q = todo.poll();
				if (!seen.add(q)) continue;
				BlockState s = level.getBlockState(q);
				if (!level.getFluidState(q).isEmpty()) fluids++;
				boolean open = s.isAir() || !level.getFluidState(q).isEmpty() || s.getCollisionShape(level, q).isEmpty();
				if (!open) continue;
				// the first open block the shape does not leave open: where the wall should have been
				if (breach == null && shape != null && shape.kind(q.getX(), q.getY(), q.getZ()) != com.avatarbending.world.entrance.ShaftShape.OPEN) breach = q;
				if (Math.abs(q.getX() - middle.getX()) >= r || Math.abs(q.getZ() - middle.getZ()) >= r) {
					leaked = true;
					if (firstLeak == Integer.MIN_VALUE) {
						how = " (out at " + q.toShortString() + ", " + blockName(level, q) + (breach == null ? "" : "; first through "
								+ breach.toShortString() + ", " + blockName(level, breach) + ", the shape's kind " + shape.kind(breach.getX(), breach.getY(), breach.getZ())) + ")";
					}
					break;
				}
				todo.add(q.east());
				todo.add(q.west());
				todo.add(q.north());
				todo.add(q.south());
			}
			if (leaked) {
				leaks++;
				if (firstLeak == Integer.MIN_VALUE) firstLeak = y;
			}
		}
		if (shape == null) problems.add(name + ": the shaft's shape could not be found from its seal");
		if (leaks > 0) problems.add(name + ": the shaft is open to the rock round it at " + leaks + " heights, the first y " + firstLeak + how);
		if (fluids > 0) problems.add(name + ": " + fluids + " blocks of water or lava in the shaft");
	}

	/**
	 * Nothing of an entrance breaks (decision 131): its seal, glyph, dais and the passage stone of its shaft are the
	 * entrance's, bending may not break them, and the land well away from it is not the entrance's.
	 */
	private static void unbreakable(ServerLevel level, String name, BlockPos middle, BlockPos glyph, List<String> problems) {
		if (!com.avatarbending.world.entrance.Entrances.protects(level, middle)) problems.add(name + ": its seal is not protected");
		if (glyph != null && !com.avatarbending.world.entrance.Entrances.protects(level, glyph)) problems.add(name + ": its glyph is not protected");
		BlockPos dais = middle.offset(5, 0, 1);
		BlockState daisState = level.getBlockState(dais);
		if (daisState.isAir() || com.avatarbending.world.BlockJobs.breakable(level, dais, daisState, 1000f)) {
			problems.add(name + ": bending may break the dais at " + dais.toShortString() + " (" + blockName(level, dais) + ")");
		}
		BlockPos wall = null;
		int y = (middle.getY() + level.getMinY()) / 2;
		for (int dx = 2; dx < com.avatarbending.world.entrance.ShaftShape.halfWidth() && wall == null; dx++) {
			BlockPos q = new BlockPos(middle.getX() + dx, y, middle.getZ());
			if (level.getBlockState(q).is(ModBlocks.PASSAGE_STONE)) wall = q;
		}
		if (wall == null) problems.add(name + ": no passage stone in the shaft's wall east of the middle at y " + y);
		else if (!com.avatarbending.world.entrance.Entrances.protects(level, wall)) problems.add(name + ": the shaft's wall at " + wall.toShortString() + " is not protected");
		if (com.avatarbending.world.entrance.Entrances.protects(level, middle.offset(60, 0, 0))) problems.add(name + ": land 60 blocks away counts as the entrance");
	}

	/** The seal answers only its element, opens, takes whoever stands in its mouth down the shaft, and closes again. */
	private static void sealUse(MinecraftServer server, ServerLevel level, Element el, String name, BlockPos middle, List<String> problems) {
		Element other = el == Element.FIRE ? Element.WATER : Element.FIRE;
		FakePlayer stranger = player(level, "entrance_" + other.id());
		ElementService.assign(stranger, other);
		stranger.snapTo(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, -90f);
		var sb = new com.avatarbending.bender.PlayerBender(stranger);
		if (!com.avatarbending.world.entrance.Entrances.tryOpen(stranger, sb)) problems.add(name + ": a " + other.id() + "bender looking up on the seal is not even refused");
		if (level.getBlockState(middle).getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) problems.add(name + ": a " + other.id() + "bender opened it");
		stranger.snapTo(middle.getX() + 40.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, 0f);
		FakePlayer bender = player(level, "entrance_" + el.id());
		ElementService.assign(bender, el);
		var b = new com.avatarbending.bender.PlayerBender(bender);
		bender.snapTo(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, 0f);
		if (com.avatarbending.world.entrance.Entrances.tryOpen(bender, b)) problems.add(name + ": the seal took the press of someone looking straight ahead");
		bender.snapTo(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, -90f);
		// as round 22's shafts were left: bedrock in the world's last layer under the seal (opening clears it)
		BlockPos floor = new BlockPos(middle.getX(), level.getMinY(), middle.getZ());
		level.setBlock(floor, net.minecraft.world.level.block.Blocks.BEDROCK.defaultBlockState(), 2);
		if (!com.avatarbending.world.entrance.Entrances.tryOpen(bender, b)) {
			problems.add(name + ": a " + el.id() + "bender standing on the seal looking up could not open it");
			return;
		}
		int open = 0;
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				if (level.getBlockState(middle.offset(dx, 0, dz)).getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) open++;
			}
		}
		if (open != 9) problems.add(name + ": " + open + " of the seal's 9 tiles opened");
		if (!level.getBlockState(floor).isAir()) problems.add(name + ": opening the seal left " + blockName(level, floor) + " at the bottom of the shaft");
		// in the mouth of the shaft: the descent takes them; the seal does not close on them
		bender.snapTo(middle.getX() + 0.5, middle.getY() - 0.4, middle.getZ() + 0.5, 0f, 0f);
		com.avatarbending.world.entrance.Entrances.tick(server);
		if (!com.avatarbending.world.entrance.Entrances.descending(bender)) problems.add(name + ": someone dropping through the open seal does not start down the shaft");
		// (that it never closes on someone in it needs entity lookups, which find nothing out here where no chunk ticks
		// entities: checked by hand, TESTING.md)
		bender.snapTo(middle.getX() - 40.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, 0f);
		com.avatarbending.world.entrance.Entrances.tick(server);
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockPos t = middle.offset(dx, 0, dz);
				BlockState st = level.getBlockState(t);
				if (st.getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) com.avatarbending.world.entrance.Entrances.closeTile(level, t, st);
			}
		}
		if (level.getBlockState(middle).getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) problems.add(name + ": the seal does not close again");
		else AvatarBending.LOGGER.info("World test: {} opened for a {}bender and closed again; the shaft runs from y {} to {}", name, el.id(),
				middle.getY() - 1, level.getMinY());
	}

	/**
	 * The wild spirits (decision 128): every kind can be made (as the spawner and {@code /summon} make them), stands on the
	 * spirit wilds' ground and lives through a few ticks of its own.
	 */
	private static void wildSpirits(MinecraftServer server, List<String> problems) {
		ServerLevel wilds = server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL);
		if (wilds == null) return;
		int x = FAR + 1500, z = FAR + 1500;
		wilds.getChunk(x >> 4, z >> 4);
		int ground = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
		int made = 0;
		for (com.avatarbending.npc.Spirit.Kind kind : com.avatarbending.npc.Spirit.Kind.values()) {
			try {
				var type = ModEntities.spiritType(kind);
				com.avatarbending.npc.Spirit spirit = type.create(wilds, EntitySpawnReason.SPAWNER);
				if (spirit == null || spirit.kind() != kind) {
					problems.add("wild spirits: a " + kind + " could not be made");
					continue;
				}
				spirit.configure();
				// on the ground of its own column (a spirit put into the ground suffocates: a swarm hurt that way had split
				// before the test struck it, decision 129)
				int px = x + 3 * made;
				wilds.getChunk(px >> 4, z >> 4);
				int own = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, px, z);
				spirit.snapTo(px + 0.5, own + (kind.floats ? kind.hover : 0), z + 0.5, 0f, 0f);
				wilds.addFreshEntity(spirit);
				for (int t = 0; t < 5; t++) spirit.tick();
				if (!spirit.isAlive()) problems.add("wild spirits: a " + kind + " died at once");
				// decision 129: the lurker waits hidden and the warden asleep; a swarm that is struck splits in two
				if ((kind == com.avatarbending.npc.Spirit.Kind.LURKER || kind == com.avatarbending.npc.Spirit.Kind.WARDEN) && !spirit.hidden()) {
					problems.add("wild spirits: a " + kind + " did not start hidden");
				}
				if (kind == com.avatarbending.npc.Spirit.Kind.SWARM) {
					// the test's chunk is loaded but its entities are not looked up, so the split is read off the struck
					// swarm itself: once split (its twin made and added), it is one generation on with half its health left
					float before = spirit.getHealth();
					spirit.hurtServer(wilds, wilds.damageSources().generic(), 4f);
					float expect = (before - 4f) * 0.5f;
					if (spirit.generation() != 1 || Math.abs(spirit.getHealth() - expect) > 0.6f) {
						problems.add("wild spirits: a struck petal swarm did not split (generation " + spirit.generation() + ", health "
								+ spirit.getHealth() + ", expected " + expect + ")");
					}
				}
				spirit.discard();
				made++;
			} catch (RuntimeException e) {
				problems.add("wild spirits: making a " + kind + " failed: " + e);
			}
		}
		AvatarBending.LOGGER.info("World test: {} kinds of wild spirit made on the ground at y {}", made, ground);
	}

	/**
	 * The fog's madness really rises (decision 130): rounds 20 and 21 read it back every tick rounded to thousandths,
	 * and a tick's rise always rounded away, so in the game it never moved. A fake player is driven through a hundred
	 * ticks in the fog and forty out of it.
	 */
	private static void insanityRises(MinecraftServer server, List<String> problems) {
		ServerLevel wilds = server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL);
		if (wilds == null) return;
		var p = player(wilds, "fog_test");
		var c = com.avatarbending.config.BendingConfig.get().section("fogOfLostSouls");
		float level = 0f;
		for (int t = 0; t < 100; t++) level = com.avatarbending.spirit.Insanity.update(p, true, c);
		float expect = c.f("enterJolt") + 100 * 100f / (c.f("riseSeconds") * 20f);
		float after = level;
		for (int t = 0; t < 40; t++) after = com.avatarbending.spirit.Insanity.update(p, false, c);
		AvatarBending.LOGGER.info("World test: the fog's madness after 100 ticks in it {} (expected {}), 40 ticks out {}", level, expect, after);
		if (Math.abs(level - expect) > 0.5f) problems.add("fog: after 100 ticks in the fog the madness is at " + level + ", not " + expect);
		if (after >= level) problems.add("fog: the madness did not drain outside the fog (" + level + " to " + after + ")");
		com.avatarbending.spirit.Insanity.forget(p);
		com.avatarbending.bender.Benders.data(p).setStat(com.avatarbending.spirit.Insanity.STAT, 0);
	}

	/**
	 * The overworld's void spares only someone under Spirit Passage (decision 130): a fake player under the bedrock is
	 * hurt by it without the potion's effect and spared with it.
	 */
	private static void voidPassage(MinecraftServer server, List<String> problems) {
		ServerLevel over = server.overworld();
		var p = player(over, "void_test");
		p.setPos(p.getX(), over.getMinY() - 90, p.getZ());
		var source = new net.minecraft.world.damagesource.DamageSource(over.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
				.getOrThrow(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD));
		boolean without = com.avatarbending.spirit.SpiritWilds.allowDamage(p, source);
		p.addEffect(new net.minecraft.world.effect.MobEffectInstance(com.avatarbending.registry.ModEffects.SPIRIT_PASSAGE, 200));
		boolean with = com.avatarbending.spirit.SpiritWilds.allowDamage(p, source);
		p.removeEffect(com.avatarbending.registry.ModEffects.SPIRIT_PASSAGE);
		if (!without || with) {
			problems.add("the void: without Spirit Passage it " + (without ? "hurts" : "spares") + ", with it it " + (with ? "hurts" : "spares")
					+ " (it must hurt without and spare with)");
		}
	}

	/** Generates one of the spirit wilds' structures for real, far out, and returns its box (or null). */
	private static BoundingBox placeWilds(MinecraftServer server, ServerLevel wilds, String name, int x, int z, List<String> problems) {
		BoundingBox box = StructurePlacer.place(server, wilds, name, x, z);
		if (box == null) problems.add(name + ": the structure is missing or could not be generated in the spirit wilds");
		return box;
	}

	/**
	 * Wan Shi Tong's library (decision 128), placed for real: its four chests fill with marked treasure, the guardian
	 * finds his doorway and comes, a fake player who takes a piece has the library sealed on them, putting it back opens
	 * it, and treasure found on someone outside a library goes back to its chest.
	 */
	private static void library(MinecraftServer server, List<String> problems) {
		ServerLevel wilds = server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL);
		if (wilds == null) return;
		BoundingBox box = placeWilds(server, wilds, "wan_shi_tongs_library", FAR, FAR + 600, problems);
		if (box == null) return;
		com.avatarbending.spirit.library.LibraryBlockEntity library = null;
		List<BlockPos> chestMarkers = new java.util.ArrayList<>();
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState s = wilds.getBlockState(q);
			if (s.is(ModBlocks.LIBRARY_GUARDIAN) && wilds.getBlockEntity(q) instanceof com.avatarbending.spirit.library.LibraryBlockEntity be) library = be;
			else if (s.is(ModBlocks.LIBRARY_CHEST)) chestMarkers.add(q.immutable());
		}
		if (library == null || chestMarkers.size() != 4) {
			problems.add("library: guardian " + (library != null) + ", " + chestMarkers.size() + " treasure chests (want 4)");
			return;
		}
		for (BlockPos q : chestMarkers) {
			if (wilds.getBlockEntity(q) instanceof com.avatarbending.spirit.library.LibraryChestBlockEntity be) be.serverTick();
		}
		ChestBlockEntity chest = null;
		int treasure = 0;
		for (BlockPos q : chestMarkers) {
			if (!(wilds.getBlockEntity(q) instanceof ChestBlockEntity c)) continue;
			if (chest == null) chest = c;
			for (int i = 0; i < c.getContainerSize(); i++) if (com.avatarbending.spirit.library.Treasure.isMarked(c.getItem(i))) treasure++;
		}
		if (chest == null || treasure < 12) {
			problems.add("library: the chests hold " + treasure + " marked stacks (want at least 12)");
			return;
		}
		FakePlayer p = player(wilds, "BendingTestLibrary");
		p.snapTo(library.getBlockPos().getX() + 0.5, library.getBlockPos().getY(), library.getBlockPos().getZ() + 0.5, 0f, 0f);
		for (int k = 0; k < 14; k++) library.update(wilds, List.of());
		if (!library.located() || library.doorCells().isEmpty()) {
			problems.add("library: the guardian did not find the doorway");
			return;
		}
		if (library.owl() == null || !(wilds.getEntity(library.owl()) instanceof com.avatarbending.spirit.library.WanShiTong)) {
			problems.add("library: Wan Shi Tong did not come");
		}
		// a theft: the doorway closes
		int slot = -1;
		for (int i = 0; i < chest.getContainerSize(); i++) {
			if (!chest.getItem(i).isEmpty()) {
				slot = i;
				break;
			}
		}
		ItemStack stolen = chest.removeItemNoUpdate(slot);
		p.getInventory().add(stolen);
		library.update(wilds, List.of(p));
		long sealedCells = library.doorCells().stream().filter(c -> wilds.getBlockState(c).is(ModBlocks.LIBRARY_SEAL)).count();
		if (!library.sealed() || sealedCells != 12) problems.add("library: taking treasure did not seal the doorway (" + sealedCells + " of 12)");
		// crafted, carried, it is still the library's
		if (!com.avatarbending.spirit.library.Treasure.carries(p)) problems.add("library: the thief is not found to carry the treasure");
		// put back: the doorway opens
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			if (com.avatarbending.spirit.library.Treasure.holds(p.getInventory().getItem(i))) chest.setItem(slot, p.getInventory().removeItemNoUpdate(i));
		}
		library.update(wilds, List.of(p));
		long open = library.doorCells().stream().filter(c -> !wilds.getBlockState(c).is(ModBlocks.LIBRARY_SEAL)).count();
		if (library.sealed() || open != 12) problems.add("library: putting the treasure back did not open the doorway");
		// treasure found on someone outside the library goes home
		ItemStack again = chest.removeItemNoUpdate(slot);
		FakePlayer outside = player(server.overworld(), "BendingTestLibraryOut");
		outside.getInventory().add(again);
		com.avatarbending.spirit.library.Treasure.sendAllHome(outside);
		int home = 0;
		for (BlockPos q : chestMarkers) {
			if (wilds.getBlockEntity(q) instanceof ChestBlockEntity c) home += countMarked(c);
		}
		if (com.avatarbending.spirit.library.Treasure.carries(outside) || home != treasure) {
			problems.add("library: treasure taken outside did not go back to its chest (" + home + " of " + treasure + " stacks home)");
		}
		AvatarBending.LOGGER.info("World test: library with {} treasure stacks, sealed and opened again", treasure);
		if (wilds.getEntity(library.owl() == null ? new UUID(0, 0) : library.owl()) instanceof com.avatarbending.spirit.library.WanShiTong owl) owl.discard();
	}

	private static int countMarked(ChestBlockEntity c) {
		int n = 0;
		for (int i = 0; i < c.getContainerSize(); i++) if (com.avatarbending.spirit.library.Treasure.isMarked(c.getItem(i))) n++;
		return n;
	}

	/** Koh's lair (decision 128), placed for real: its heart is there and calls Koh up; a stolen face blinds and stops eating. */
	private static void koh(MinecraftServer server, List<String> problems) {
		ServerLevel wilds = server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL);
		if (wilds == null) return;
		BoundingBox box = placeWilds(server, wilds, "kohs_lair", FAR + 900, FAR + 600, problems);
		if (box == null) return;
		com.avatarbending.spirit.koh.KohLairBlockEntity lair = null;
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (wilds.getBlockState(q).is(ModBlocks.KOH_LAIR_CENTER) && wilds.getBlockEntity(q) instanceof com.avatarbending.spirit.koh.KohLairBlockEntity be) {
				lair = be;
				break;
			}
		}
		if (lair == null) {
			problems.add("koh: the lair has no heart (koh_lair_center)");
			return;
		}
		for (int k = 0; k < 15; k++) lair.keepNow(wilds);
		List<com.avatarbending.spirit.koh.Koh> found = wilds.getEntitiesOfClass(com.avatarbending.spirit.koh.Koh.class,
				new net.minecraft.world.phys.AABB(lair.getBlockPos()).inflate(48));
		if (found.size() != 1) problems.add("koh: " + found.size() + " Kohs in the lair (want 1)");
		if (!found.isEmpty()) {
			// decision 130: he crawls about his lair, over the floor, the walls and the ceiling, and is never inside the stone
			int[] crawl = found.getFirst().crawlCheck(wilds, 8, 240);
			AvatarBending.LOGGER.info("World test: Koh crawled to {} of 8 spots in his lair, {} ticks inside the stone", crawl[1], crawl[0]);
			if (crawl[0] > 0) problems.add("koh: crawling about his lair he was inside the stone for " + crawl[0] + " ticks");
		}
		FakePlayer p = player(wilds, "BendingTestKoh");
		com.avatarbending.spirit.koh.FaceTheft.take(p);
		boolean blind = p.hasEffect(net.minecraft.world.effect.MobEffects.BLINDNESS);
		var noMouth = com.avatarbending.spirit.koh.FaceTheft.mayUse(p, new ItemStack(Items.COOKED_BEEF));
		if (!com.avatarbending.spirit.koh.FaceTheft.faceless(p) || !blind || noMouth != net.minecraft.world.InteractionResult.FAIL) {
			problems.add("koh: a stolen face does not blind or stop eating (blind " + blind + ", eat " + noMouth + ")");
		}
		com.avatarbending.spirit.koh.FaceTheft.restore(p);
		if (com.avatarbending.spirit.koh.FaceTheft.faceless(p)) problems.add("koh: the face did not come back");
		for (var k : found) k.discard();
	}


	/**
	 * The spirit wilds (decision 128): the dimension exists, its ground lies about where it should (round y -330), and
	 * more than one of its biomes is found over a few thousand blocks.
	 */
	private static void spiritWilds(MinecraftServer server, List<String> problems) {
		ServerLevel wilds = server.getLevel(com.avatarbending.spirit.SpiritWilds.LEVEL);
		if (wilds == null) {
			problems.add("spirit wilds: the dimension is missing");
			return;
		}
		java.util.Map<String, Integer> biomes = new java.util.TreeMap<>();
		net.minecraft.core.BlockPos plains = null, fog = null, marsh = null;
		// decision 131: the lands are twice as big across, so the sample is too (48 x 48 points 160 blocks apart, 7680 blocks)
		String[][] grid = new String[48][48];
		for (int gx = 0; gx < 48; gx++) {
			for (int gz = 0; gz < 48; gz++) {
				// the level's own biome lookup: from the generator where no chunk is loaded (nothing is loaded for it)
				net.minecraft.core.BlockPos at = new net.minecraft.core.BlockPos(gx * 160, -330, gz * 160);
				String name = wilds.getBiome(at).unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
				grid[gx][gz] = name;
				biomes.merge(name, 1, Integer::sum);
				if (plains == null && name.equals("spirit_plains")) plains = at;
				if (fog == null && name.equals("fog_of_lost_souls")) fog = at;
				if (marsh == null && name.equals("lantern_marsh")) marsh = at;
			}
		}
		spawners(wilds, problems, plains, fog);
		newLands(wilds, grid, problems);
		// decision 129: the wilds' pools and rivers are water (vanilla makes every fluid below y -54 lava; the generator's
		// mixin keeps the wilds' water)
		if (marsh != null) {
			int water = 0, lava = 0;
			int cx0 = (marsh.getX() >> 4) - 1, cz0 = (marsh.getZ() >> 4) - 1;
			for (int i = 0; i < 3; i++) {
				for (int j = 0; j < 3; j++) wilds.getChunk(cx0 + i, cz0 + j);
			}
			net.minecraft.core.BlockPos.MutableBlockPos m = new net.minecraft.core.BlockPos.MutableBlockPos();
			for (int x = cx0 << 4; x < (cx0 + 3) << 4; x++) {
				for (int z = cz0 << 4; z < (cz0 + 3) << 4; z++) {
					for (int y = -360; y <= -330; y++) {
						var fluid = wilds.getFluidState(m.set(x, y, z));
						if (fluid.is(net.minecraft.tags.FluidTags.LAVA)) lava++;
						else if (fluid.is(net.minecraft.tags.FluidTags.WATER)) water++;
					}
				}
			}
			AvatarBending.LOGGER.info("World test: the Lantern Marsh round {}: {} blocks of water, {} of lava", marsh.toShortString(), water, lava);
			if (lava > 0) problems.add("spirit wilds: " + lava + " blocks of lava in the Lantern Marsh round " + marsh.toShortString() + " (its pools must be water)");
		} else {
			AvatarBending.LOGGER.info("World test: no Lantern Marsh found to look at its water");
		}
		wilds.getChunk(0, 0);
		int ground = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 8, 8);
		String top = blockName(wilds, new net.minecraft.core.BlockPos(8, ground - 1, 8));
		// decision 130: over the Drifting Isles the first thing from above may be a floating island
		boolean isles = wilds.getBiome(new net.minecraft.core.BlockPos(8, -330, 8)).unwrapKey()
				.map(k -> k.identifier().getPath().equals("drifting_isles")).orElse(false);
		AvatarBending.LOGGER.info("World test: spirit wilds ground at 0, 0 at y {} ({}); biomes over 7680 blocks: {}", ground, top, biomes);
		// 26.3 builds block state caches only for vanilla's blocks; ModBlocks.init builds them for the mod's own
		if (!ModBlocks.WILD_STONE.defaultBlockState().isSolid() || !ModBlocks.SPIRIT_OASIS_STONE.defaultBlockState().isSolid()) {
			problems.add("the mod's blocks are not solid: their block state caches were never built");
		}
		// decision 130: what grows on the ground or a structure's mound may stand far above it (a giant glowcap's cap on the
		// library's dune once hung 70 blocks over 8, 8), so the terrain's height is the generator's own, and the heightmap
		// only has to stand on it or on something over it, never sink through it (decisions 128, 129)
		int terrain = wilds.getChunkSource().getGenerator().getBaseHeight(8, 8, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG,
				wilds, wilds.getChunkSource().randomState());
		if (terrain < -372 || terrain > (isles ? -250 : -290)) {
			problems.add("spirit wilds: the terrain at 8, 8 is at y " + terrain + ", not near -330; " + wildsReport(wilds) + "; biomes " + biomes);
		}
		if (ground < -372 || ground < terrain - 12) {
			problems.add("spirit wilds: the heightmap at 8, 8 is at y " + ground + " (" + top + "), under the terrain at " + terrain
					+ " (it reads through the ground); " + wildsReport(wilds) + "; biomes " + biomes);
		}
		if (biomes.size() < 2) problems.add("spirit wilds: only " + biomes + " found");
	}

	/**
	 * Decision 130: the five new lands are all there (in the biome sample over 7680 blocks), and each, generated round
	 * the samples deepest inside it (up to four, decision 131: with the lands twice as big a window could fall between the
	 * isles' floating islands on some seeds), has its own ground (pearl sand, skystone islands, opal ground, spore moss,
	 * paper turf) and its own growths (lotuses, the islands' vines, crystal spires, giant glowcaps, ink pines); the counts
	 * are logged, a land with none of its ground in any of them is a problem.
	 */
	private static void newLands(ServerLevel wilds, String[][] grid, List<String> problems) {
		record Land(String biome, net.minecraft.world.level.block.Block ground, net.minecraft.world.level.block.Block growth) {
		}
		List<Land> lands = List.of(new Land("still_mirror", ModBlocks.PEARL_SAND, ModBlocks.MOON_LOTUS),
				new Land("drifting_isles", ModBlocks.SKYSTONE, ModBlocks.ELDER_VINE),
				new Land("prism_garden", ModBlocks.OPAL_GROUND, ModBlocks.PRISM_CRYSTAL),
				new Land("glowcap_hollows", ModBlocks.SPORE_MOSS, ModBlocks.GLOWCAP_CAP),
				new Land("ink_wash_vale", ModBlocks.PAPER_TURF, ModBlocks.INK_WOOD));
		int n = grid.length;
		for (Land land : lands) {
			// the samples of this land, deepest inside it first (decision 131: its sparse ground, the isles' floating islands
			// above all, can miss one 48-block window between islands, so up to four of the deepest are looked at)
			List<int[]> inside = new java.util.ArrayList<>();
			for (int gx = 0; gx < n; gx++) {
				for (int gz = 0; gz < n; gz++) {
					if (!land.biome().equals(grid[gx][gz])) continue;
					int same = 0;
					for (int dx = -1; dx <= 1; dx++) {
						for (int dz = -1; dz <= 1; dz++) {
							int x = gx + dx, z = gz + dz;
							if (x >= 0 && z >= 0 && x < n && z < n && land.biome().equals(grid[x][z])) same++;
						}
					}
					inside.add(new int[] {gx, gz, same});
				}
			}
			if (inside.isEmpty()) {
				problems.add("spirit wilds: no " + land.biome() + " in 7680 blocks (decision 130's new land is missing from the layout)");
				continue;
			}
			inside.sort((a, b) -> Integer.compare(b[2], a[2]));
			int ground = 0, growth = 0, looked = 0;
			StringBuilder where = new StringBuilder();
			for (int[] spot : inside) {
				if (looked == 4 || ground > 0) break;
				looked++;
				int bx = spot[0], bz = spot[1];
				int cx = (bx * 160) >> 4, cz = (bz * 160) >> 4;
				net.minecraft.core.BlockPos.MutableBlockPos m = new net.minecraft.core.BlockPos.MutableBlockPos();
				for (int i = -1; i <= 1; i++) {
					for (int j = -1; j <= 1; j++) {
						wilds.getChunk(cx + i, cz + j);
						for (int x = 0; x < 16; x++) {
							for (int z = 0; z < 16; z++) {
								for (int y = -366; y <= -240; y++) {
									BlockState st = wilds.getBlockState(m.set(((cx + i) << 4) + x, y, ((cz + j) << 4) + z));
									if (st.is(land.ground())) ground++;
									else if (st.is(land.growth())) growth++;
								}
							}
						}
					}
				}
				where.append(where.length() == 0 ? "" : "; ").append(bx * 160).append(", ").append(bz * 160);
				AvatarBending.LOGGER.info("World test: {} round {}, {}: {} blocks of {}, {} of {}", land.biome(), bx * 160, bz * 160, ground,
						land.ground(), growth, land.growth());
			}
			if (ground == 0) problems.add("spirit wilds: the " + land.biome() + " round " + where + " has no " + land.ground());
		}
	}

	/**
	 * The spawners really make wild spirits and lost souls (decision 129): forty tries each round a spot on the plains and
	 * one in the Fog of Lost Souls. Round 20 asked whether a column was loaded at y 0, which lies outside the spirit wilds
	 * (-384 to -1), so it never made one and the owner met none. What they make is removed again.
	 */
	private static void spawners(ServerLevel wilds, List<String> problems, net.minecraft.core.BlockPos plains, net.minecraft.core.BlockPos fog) {
		if (plains != null) {
			Vec3 at = loadRound(wilds, plains);
			var c = com.avatarbending.config.BendingConfig.get().section("spirits");
			java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
			for (int i = 0; i < 40; i++) {
				com.avatarbending.npc.Spirit s = com.avatarbending.spirit.SpiritSpawner.trySpawn(wilds, at, c);
				if (s == null) continue;
				kinds.merge(s.kind().id, 1, Integer::sum);
				s.discard();
			}
			AvatarBending.LOGGER.info("World test: 40 tries round {} on the plains made wild spirits {}", plains.toShortString(), kinds);
			if (kinds.isEmpty()) problems.add("wild spirits: 40 tries round " + plains.toShortString() + " on the plains made none");
		} else {
			AvatarBending.LOGGER.info("World test: no plains found to try the spirit spawner on");
		}
		if (fog != null) {
			Vec3 at = loadRound(wilds, fog);
			var c = com.avatarbending.config.BendingConfig.get().section("fogOfLostSouls");
			int made = 0;
			for (int i = 0; i < 40; i++) {
				com.avatarbending.npc.LostSoul soul = com.avatarbending.spirit.Insanity.spawnSoulNear(wilds, at, c);
				if (soul == null) continue;
				made++;
				soul.discard();
			}
			AvatarBending.LOGGER.info("World test: 40 tries round {} in the fog made {} lost souls", fog.toShortString(), made);
			if (made == 0) problems.add("lost souls: 40 tries round " + fog.toShortString() + " in the Fog of Lost Souls made none");
		} else {
			AvatarBending.LOGGER.info("World test: no Fog of Lost Souls found to try the lost soul spawner in");
		}
	}

	/** Loads the chunks round {@code at} (as far as a spawner looks) and returns the ground there. */
	private static Vec3 loadRound(ServerLevel wilds, net.minecraft.core.BlockPos at) {
		for (int i = -3; i <= 3; i++) {
			for (int j = -3; j <= 3; j++) wilds.getChunk((at.getX() >> 4) + i, (at.getZ() >> 4) + j);
		}
		int y = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ());
		return new Vec3(at.getX() + 0.5, y + 0.1, at.getZ() + 0.5);
	}

	private static String blockName(ServerLevel level, net.minecraft.core.BlockPos pos) {
		return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).getPath();
	}

	/**
	 * What the spirit wilds' terrain looks like where the ground check failed: the surface the noise alone gives (no
	 * structures, no surface rules), the real ground at a few places, the biome, the structures there and a column of
	 * blocks.
	 */
	private static String wildsReport(ServerLevel wilds) {
		StringBuilder out = new StringBuilder();
		ChunkGenerator generator = wilds.getChunkSource().getGenerator();
		var randomState = wilds.getChunkSource().randomState();
		int[][] spots = {{8, 8}, {200, 40}, {-300, 260}, {1200, -900}};
		for (int[] s : spots) {
			wilds.getChunk(s[0] >> 4, s[1] >> 4);
			int noise = generator.getBaseHeight(s[0], s[1], net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, wilds, randomState);
			int real = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, s[0], s[1]);
			var biome = wilds.getBiome(new net.minecraft.core.BlockPos(s[0], -330, s[1])).unwrapKey().map(k -> k.identifier().getPath()).orElse("?");
			out.append(String.format("(%d,%d) noise %d real %d %s", s[0], s[1], noise, real, biome)).append(" | ");
		}
		var at = new net.minecraft.core.BlockPos(8, -330, 8);
		out.append("structures ").append(wilds.structureManager().getAllStructuresAt(at).keySet().stream()
				.map(st -> String.valueOf(wilds.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getKey(st))).toList());
		out.append(" | column");
		for (int y : new int[] {-383, -380, -376, -372, -366, -356, -346, -336, -326, -316, -300, -260, -200, -100, -10}) {
			out.append(' ').append(y).append('=').append(blockName(wilds, new net.minecraft.core.BlockPos(8, y, 8)));
		}
		return out.toString();
	}

	/**
	 * The Koizilla (decision 126), with a fake player: the form begins, its body carries the player and can be found by a
	 * search that only touches it, its hits are cut to the configured share, its fists, its ice spikes and its domain run,
	 * no tsunami rises inside the domain, and when the form ends nothing of it is left.
	 */
	private static void koizilla(MinecraftServer server, ServerLevel level, List<String> problems) {
		int x = FAR + 400, z = FAR - 300;
		// the ground the giant looks at and plants its ice in
		for (int cx = -4; cx <= 4; cx++) {
			for (int cz = -4; cz <= 4; cz++) level.getChunk((x >> 4) + cx, (z >> 4) + cz);
		}
		int ground = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
		FakePlayer p = player(level, "BendingTestKoizilla");
		p.snapTo(x + 0.5, ground, z + 0.5, 0f, 0f);
		ElementService.assign(p, Element.WATER);
		com.avatarbending.ability.koizilla.Koizilla.grant(p, true);
		// a player's stamina is only filled on their first tick, and a fake player never ticks
		com.avatarbending.bender.Stamina.refill(new com.avatarbending.bender.PlayerBender(p));
		float healthBefore = p.getMaxHealth();
		int tempBefore = com.avatarbending.world.TempBlocks.count();
		float plain = com.avatarbending.combat.DamageReducers.apply(p, level.damageSources().generic(), 10f);
		if (!com.avatarbending.ability.koizilla.Koizilla.becomeNow(p)) {
			problems.add("koizilla: the form could not begin");
			return;
		}
		com.avatarbending.entity.KoizillaEntity body = com.avatarbending.ability.koizilla.Koizilla.body(p);
		com.avatarbending.bender.PlayerBender b = new com.avatarbending.bender.PlayerBender(p);
		try {
			if (body == null || !com.avatarbending.ability.koizilla.Koizilla.inForm(p)) {
				problems.add("koizilla: the player is not in the form after transforming");
				return;
			}
			// (a fake player refuses to ride anything, so the seat in the chest cannot be checked here)
			if (p.getMaxHealth() <= healthBefore) problems.add("koizilla: the giant has no more health than the player had");
			float cut = com.avatarbending.combat.DamageReducers.apply(p, level.damageSources().generic(), 10f);
			if (Math.abs(cut - plain * com.avatarbending.config.BendingConfig.get().f("koizilla.damageTaken")) > 0.01f) {
				problems.add("koizilla: a hit of " + plain + " is cut to " + cut + ", not to the configured share");
			}
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_FISTS.id())) {
				problems.add("koizilla: the fists are not out");
			}
			body.tick();
			body.tick();
			// a small search that only touches the foot of the body, eight blocks from its middle, finds a piece of it
			Vec3 side = new Vec3(body.getX() + 8, body.baseY(1f) + 5, body.getZ());
			List<com.avatarbending.entity.KoiBody> touched = level.getEntitiesOfClass(com.avatarbending.entity.KoiBody.class, new AABB(side, side).inflate(0.5));
			if (touched.isEmpty()) problems.add("koizilla: a search that touches the body finds no piece of it");
			else if (!touched.get(0).belongsTo(p)) problems.add("koizilla: the piece found does not belong to its player");

			// a click punches
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_PRESS, false, 0, false);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_RELEASE, false, 0, false);
			if (body.action() != com.avatarbending.entity.KoizillaEntity.PUNCH) problems.add("koizilla: a click did not start a punch");
			for (int k = 0; k < 20; k++) com.avatarbending.ability.AbilityRunner.tick(server);

			// looking down, a click smashes the ground where the fists reach it: between smashNear and smashFar body heights out
			p.setXRot(70f);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_PRESS, false, 0, false);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.LEFT_RELEASE, false, 0, false);
			if (body.action() != com.avatarbending.entity.KoizillaEntity.SMASH) {
				problems.add("koizilla: a click looking down did not start a smash");
			} else {
				org.joml.Vector3fc aim = body.target();
				double out = Math.sqrt(aim.x() * aim.x() + aim.z() * aim.z()), h = body.fullHeight();
				com.avatarbending.config.ConfigTree.Section f = com.avatarbending.config.BendingConfig.get().section("abilities.koizilla.fists");
				if (out < f.d("smashNear") * h - 1 || out > f.d("smashFar") * h + 1) {
					problems.add("koizilla: the smash was aimed " + Math.round(out) + " blocks out, not where its fists reach the ground");
				}
			}
			for (int k = 0; k < 30; k++) com.avatarbending.ability.AbilityRunner.tick(server);

			// slot 4: spikes of ice, made of temporary blocks
			p.setXRot(60f);
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 3, false);
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_SPIKES.id())) {
				problems.add("koizilla: the ice spikes did not start (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_SPIKES) + ")");
			}
			for (int k = 0; k < 40; k++) {
				com.avatarbending.ability.AbilityRunner.tick(server);
				com.avatarbending.ability.koizilla.IceSpikes.tick(server);
			}
			if (com.avatarbending.world.TempBlocks.count() <= tempBefore) {
				problems.add("koizilla: the ice spikes placed no blocks (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_SPIKES) + ")");
			}

			// slot 3: the domain, and no tsunami inside it
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 2, false);
			if (!com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_DOMAIN.id())) {
				problems.add("koizilla: the domain did not start (" + koiState(p, b, com.avatarbending.ability.Abilities.KOI_DOMAIN) + ")");
			}
			for (int k = 0; k < 50; k++) com.avatarbending.ability.AbilityRunner.tick(server);
			if (!com.avatarbending.ability.koizilla.Domains.inside(level, p.position())) problems.add("koizilla: no domain stands round the giant after the cast");
			com.avatarbending.ability.AbilityRunner.handleInput(p, com.avatarbending.ability.InputAction.RIGHT_PRESS, false, 1, false);
			if (com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_WRATH.id())) {
				problems.add("koizilla: Ocean's Wrath started inside a domain");
			}
		} finally {
			com.avatarbending.ability.koizilla.Koizilla.end(p, true);
			// nothing ticks the world during this test: what would melt away over the next second is removed here
			if (body != null) {
				for (com.avatarbending.entity.KoiBody part : level.getEntitiesOfClass(com.avatarbending.entity.KoiBody.class, body.getBoundingBox().inflate(160))) part.discard();
				body.discard();
			}
			com.avatarbending.ability.koizilla.Domains.clear();
		}
		if (com.avatarbending.ability.koizilla.Koizilla.involved(p)) problems.add("koizilla: the form did not end");
		if (Math.abs(p.getMaxHealth() - healthBefore) > 0.01f) problems.add("koizilla: the player's health did not go back to what it was");
		if (com.avatarbending.world.TempBlocks.count() != tempBefore) problems.add("koizilla: ice was left standing after the form ended");
		if (com.avatarbending.ability.koizilla.Domains.inside(level, p.position())) problems.add("koizilla: the domain still stands after the form ended");
		com.avatarbending.ability.koizilla.Koizilla.grant(p, false);
		AvatarBending.LOGGER.info("World test: the Koizilla form checked");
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
				airTrial(level, box, problems);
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

	/** The sanctuary's air trial: an avatar reads every air Avatar's plaque, and the air statues wake (their eyes light). */
	private static void airTrial(ServerLevel level, BoundingBox box, List<String> problems) {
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
		AvatarBending.LOGGER.info("World test: air trial woke {} statues", lit);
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

	/** Everything that decides whether a Koizilla move may start, for the report of a failed check. */
	private static String koiState(FakePlayer p, com.avatarbending.bender.PlayerBender b, com.avatarbending.ability.AbilityDef def) {
		com.avatarbending.entity.KoizillaEntity body = com.avatarbending.ability.koizilla.Koizilla.body(p);
		return "fighting=" + b.fighting() + " form=" + com.avatarbending.ability.koizilla.Koizilla.inForm(p) + " body=" + (body != null)
				+ " alive=" + p.isAlive() + " removed=" + p.isRemoved() + " spectator=" + p.isSpectator() + " element=" + b.element()
				+ " restrained=" + com.avatarbending.ability.Restraints.isRestrained(p) + " possessing=" + Possession.isPossessing(p)
				+ " cooldown=" + b.runtime().onCooldown(def.id(), b.now()) + " check=" + com.avatarbending.ability.koizilla.Koizilla.check(b)
				+ " fists=" + com.avatarbending.ability.AbilityRunner.isActive(b, com.avatarbending.ability.Abilities.KOI_FISTS.id())
				+ " health=" + p.getHealth() + " stamina=" + b.runtime().stamina() + " at=" + p.blockPosition() + " loaded=" + ((ServerLevel) p.level()).isLoaded(p.blockPosition());
	}

	private static FakePlayer player(ServerLevel level, String name) {
		return FakePlayer.get(level, new GameProfile(UUID.nameUUIDFromBytes(("avatarbending:" + name).getBytes()), name));
	}

	private static boolean holds(Inventory inventory, Item item) {
		for (int k = 0; k < inventory.getContainerSize(); k++) {
			if (inventory.getItem(k).is(item)) return true;
		}
		return false;
	}
}
