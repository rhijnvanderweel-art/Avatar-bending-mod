package com.avatarbending.spirit.wilds;

import java.util.List;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.avatarbending.AvatarBending;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.bender.ElementService;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.spirit.wilds.WildsBlocks;
import com.avatarbending.stones.ElementStones;
import com.avatarbending.spirit.wilds.WildsEffects;
import com.avatarbending.spirit.wilds.WildsEntities;
import com.avatarbending.debug.StructurePlacer;
import com.avatarbending.debug.WorldTest;

/**
 * The spirit wilds' part of the CI's world test (decision 138: run by their extension): the dimension and its lands, the
 * spawners, Wan Shi Tong's library, Koh, the wild spirits, the fog's insanity, the void and the Potion of Spirit Passage,
 * and the four element entrances.
 */
public final class WildsTest {
	private WildsTest() {
	}

	public static void run(MinecraftServer server, List<String> problems) {
		spiritWilds(server, problems);
		library(server, problems);
		koh(server, problems);
		wildSpirits(server, problems);
		insanityRises(server, problems);
		voidPassage(server, problems);
		entrances(server, problems);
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
			int x = WorldTest.FAR + 4096 + i * 320, z = WorldTest.FAR + 2048;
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
					if (s.is(WildsBlocks.seal(el)) && com.avatarbending.world.entrance.Entrances.middle(t, s).equals(middle)) tiles++;
				}
			}
			if (tiles != 9) problems.add(name + ": " + tiles + " of the seal's 9 tiles are in place and know their middle");
			BlockPos glyph = null;
			for (int dy = 1; dy <= com.avatarbending.world.entrance.Entrances.GLYPH_SEARCH && glyph == null; dy++) {
				BlockState s = level.getBlockState(middle.above(dy));
				if (!s.isAir()) glyph = s.is(ElementStones.glyph(el)) ? middle.above(dy) : BlockPos.ZERO;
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
						how = " (out at " + q.toShortString() + ", " + WorldTest.blockName(level, q) + (breach == null ? "" : "; first through "
								+ breach.toShortString() + ", " + WorldTest.blockName(level, breach) + ", the shape's kind " + shape.kind(breach.getX(), breach.getY(), breach.getZ())) + ")";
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
			problems.add(name + ": bending may break the dais at " + dais.toShortString() + " (" + WorldTest.blockName(level, dais) + ")");
		}
		BlockPos wall = null;
		int y = (middle.getY() + level.getMinY()) / 2;
		for (int dx = 2; dx < com.avatarbending.world.entrance.ShaftShape.halfWidth() && wall == null; dx++) {
			BlockPos q = new BlockPos(middle.getX() + dx, y, middle.getZ());
			if (level.getBlockState(q).is(ElementStones.PASSAGE_STONE)) wall = q;
		}
		if (wall == null) problems.add(name + ": no passage stone in the shaft's wall east of the middle at y " + y);
		else if (!com.avatarbending.world.entrance.Entrances.protects(level, wall)) problems.add(name + ": the shaft's wall at " + wall.toShortString() + " is not protected");
		if (com.avatarbending.world.entrance.Entrances.protects(level, middle.offset(60, 0, 0))) problems.add(name + ": land 60 blocks away counts as the entrance");
	}

	/** The seal answers only its element, opens, takes whoever stands in its mouth down the shaft, and closes again. */
	private static void sealUse(MinecraftServer server, ServerLevel level, Element el, String name, BlockPos middle, List<String> problems) {
		Element other = el == Element.FIRE ? Element.WATER : Element.FIRE;
		FakePlayer stranger = WorldTest.player(level, "entrance_" + other.id());
		ElementService.assign(stranger, other);
		stranger.snapTo(middle.getX() + 0.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, -90f);
		var sb = new com.avatarbending.bender.PlayerBender(stranger);
		if (!com.avatarbending.world.entrance.Entrances.tryOpen(stranger, sb)) problems.add(name + ": a " + other.id() + "bender looking up on the seal is not even refused");
		if (level.getBlockState(middle).getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) problems.add(name + ": a " + other.id() + "bender opened it");
		stranger.snapTo(middle.getX() + 40.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, 0f);
		FakePlayer bender = WorldTest.player(level, "entrance_" + el.id());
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
		if (!level.getBlockState(floor).isAir()) problems.add(name + ": opening the seal left " + WorldTest.blockName(level, floor) + " at the bottom of the shaft");
		// in the mouth of the shaft: the descent takes them; the seal does not close on them
		bender.snapTo(middle.getX() + 0.5, middle.getY() - 0.4, middle.getZ() + 0.5, 0f, 0f);
		com.avatarbending.world.entrance.Entrances.tick(server);
		if (!com.avatarbending.world.entrance.Entrances.descending(bender)) problems.add(name + ": someone dropping through the open seal does not start down the shaft");
		// (that it never closes on someone in it needs entity lookups, which find nothing out here where no chunk ticks
		// entities: checked by hand, TESTING.md)
		bender.snapTo(middle.getX() - 40.5, middle.getY() + 1, middle.getZ() + 0.5, 0f, 0f);
		com.avatarbending.world.entrance.Entrances.tick(server);
		// the test put the shrine over land whose animals world generation had already made (real generation places a
		// structure first): one left standing where the seal is now would keep it open, since a seal never closes on
		// anyone in it (run #464). Nobody of the test's own is there, so the seal is cleared first.
		AABB sealBox = new AABB(middle).inflate(1, 0, 1);
		for (net.minecraft.world.entity.Entity e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, sealBox,
				x -> !(x instanceof net.minecraft.world.entity.player.Player))) {
			AvatarBending.LOGGER.info("World test: {} cleared a {} out of its open seal", name, BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
			e.discard();
		}
		for (int dx = -1; dx <= 1; dx++) {
			for (int dz = -1; dz <= 1; dz++) {
				BlockPos t = middle.offset(dx, 0, dz);
				BlockState st = level.getBlockState(t);
				if (st.getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) com.avatarbending.world.entrance.Entrances.closeTile(level, t, st);
			}
		}
		if (level.getBlockState(middle).getValue(com.avatarbending.block.EntranceSealBlock.OPEN)) {
			List<String> inside = level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, sealBox, e -> true).stream()
					.map(e -> BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()) + " at " + e.blockPosition().toShortString()).toList();
			problems.add(name + ": the seal does not close again" + (inside.isEmpty() ? "" : " (in it: " + String.join(", ", inside) + ")"));
		}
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
		int x = WorldTest.FAR + 1500, z = WorldTest.FAR + 1500;
		wilds.getChunk(x >> 4, z >> 4);
		int ground = wilds.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
		int made = 0;
		for (com.avatarbending.npc.Spirit.Kind kind : com.avatarbending.npc.Spirit.Kind.values()) {
			try {
				var type = WildsEntities.spiritType(kind);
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
		var p = WorldTest.player(wilds, "fog_test");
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
		var p = WorldTest.player(over, "void_test");
		p.setPos(p.getX(), over.getMinY() - 90, p.getZ());
		var source = new net.minecraft.world.damagesource.DamageSource(over.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
				.getOrThrow(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD));
		boolean without = com.avatarbending.spirit.SpiritWilds.allowDamage(p, source);
		p.addEffect(new net.minecraft.world.effect.MobEffectInstance(WildsEffects.SPIRIT_PASSAGE, 200));
		boolean with = com.avatarbending.spirit.SpiritWilds.allowDamage(p, source);
		p.removeEffect(WildsEffects.SPIRIT_PASSAGE);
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
		BoundingBox box = placeWilds(server, wilds, "wan_shi_tongs_library", WorldTest.FAR, WorldTest.FAR + 600, problems);
		if (box == null) return;
		com.avatarbending.spirit.library.LibraryBlockEntity library = null;
		List<BlockPos> chestMarkers = new java.util.ArrayList<>();
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			BlockState s = wilds.getBlockState(q);
			if (s.is(WildsBlocks.LIBRARY_GUARDIAN) && wilds.getBlockEntity(q) instanceof com.avatarbending.spirit.library.LibraryBlockEntity be) library = be;
			else if (s.is(WildsBlocks.LIBRARY_CHEST)) chestMarkers.add(q.immutable());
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
		FakePlayer p = WorldTest.player(wilds, "BendingTestLibrary");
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
		long sealedCells = library.doorCells().stream().filter(c -> wilds.getBlockState(c).is(WildsBlocks.LIBRARY_SEAL)).count();
		if (!library.sealed() || sealedCells != 12) problems.add("library: taking treasure did not seal the doorway (" + sealedCells + " of 12)");
		// crafted, carried, it is still the library's
		if (!com.avatarbending.spirit.library.Treasure.carries(p)) problems.add("library: the thief is not found to carry the treasure");
		// put back: the doorway opens
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			if (com.avatarbending.spirit.library.Treasure.holds(p.getInventory().getItem(i))) chest.setItem(slot, p.getInventory().removeItemNoUpdate(i));
		}
		library.update(wilds, List.of(p));
		long open = library.doorCells().stream().filter(c -> !wilds.getBlockState(c).is(WildsBlocks.LIBRARY_SEAL)).count();
		if (library.sealed() || open != 12) problems.add("library: putting the treasure back did not open the doorway");
		// treasure found on someone outside the library goes home
		ItemStack again = chest.removeItemNoUpdate(slot);
		FakePlayer outside = WorldTest.player(server.overworld(), "BendingTestLibraryOut");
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
		BoundingBox box = placeWilds(server, wilds, "kohs_lair", WorldTest.FAR + 900, WorldTest.FAR + 600, problems);
		if (box == null) return;
		com.avatarbending.spirit.koh.KohLairBlockEntity lair = null;
		for (BlockPos q : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
			if (wilds.getBlockState(q).is(WildsBlocks.KOH_LAIR_CENTER) && wilds.getBlockEntity(q) instanceof com.avatarbending.spirit.koh.KohLairBlockEntity be) {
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
		FakePlayer p = WorldTest.player(wilds, "BendingTestKoh");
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
		String top = WorldTest.blockName(wilds, new net.minecraft.core.BlockPos(8, ground - 1, 8));
		// decision 130: over the Drifting Isles the first thing from above may be a floating island
		boolean isles = wilds.getBiome(new net.minecraft.core.BlockPos(8, -330, 8)).unwrapKey()
				.map(k -> k.identifier().getPath().equals("drifting_isles")).orElse(false);
		AvatarBending.LOGGER.info("World test: spirit wilds ground at 0, 0 at y {} ({}); biomes over 7680 blocks: {}", ground, top, biomes);
		// 26.3 builds block state caches only for vanilla's blocks; ModBlocks.init builds them for the mod's own
		if (!WildsBlocks.WILD_STONE.defaultBlockState().isSolid() || !ModBlocks.SPIRIT_OASIS_STONE.defaultBlockState().isSolid()) {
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
		List<Land> lands = List.of(new Land("still_mirror", WildsBlocks.PEARL_SAND, WildsBlocks.MOON_LOTUS),
				new Land("drifting_isles", WildsBlocks.SKYSTONE, WildsBlocks.ELDER_VINE),
				new Land("prism_garden", WildsBlocks.OPAL_GROUND, WildsBlocks.PRISM_CRYSTAL),
				new Land("glowcap_hollows", WildsBlocks.SPORE_MOSS, WildsBlocks.GLOWCAP_CAP),
				new Land("ink_wash_vale", WildsBlocks.PAPER_TURF, WildsBlocks.INK_WOOD));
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
			out.append(' ').append(y).append('=').append(WorldTest.blockName(wilds, new net.minecraft.core.BlockPos(8, y, 8)));
		}
		return out.toString();
	}
}
