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
final class WorldTest {
	private static final int FAR = 40000;

	private WorldTest() {
	}

	static void run(MinecraftServer server, List<String> problems) {
		ServerLevel level = server.overworld();
		structures(server, level, problems);
		characters(level, problems);
	}

	// ------------------------------------------------------------------ structures

	private static void structures(MinecraftServer server, ServerLevel level, List<String> problems) {
		var registry = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		var randomState = level.getChunkSource().randomState();
		PartsStructure.ignoreSiteChecks = true;
		try {
			int i = 0;
			for (String name : List.of("fire_temple", "northern_water_tribe", "hamas_village", "irohs_tea_camp")) {
				Optional<Holder.Reference<Structure>> holder = registry.get(ResourceKey.create(Registries.STRUCTURE, AvatarBending.id(name)));
				if (holder.isEmpty()) continue; // reported by SmokeTest.check
				ChunkPos chunk = new ChunkPos((FAR + i * 512) >> 4, FAR >> 4);
				i++;
				StructureStart start = holder.get().value().generate(holder.get(), level.dimension(), server.registryAccess(), generator,
						generator.getBiomeSource(), randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED), randomState,
						level.getStructureTemplateManager(), level.getSeed(), chunk, 0,
						level, b -> true);
				if (!start.isValid()) {
					problems.add(name + ": the structure could not be generated");
					continue;
				}
				BoundingBox box = start.getBoundingBox();
				for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
					for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) level.getChunk(cx, cz);
				}
				for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
					for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
						ChunkPos cp = new ChunkPos(cx, cz);
						start.placeInChunk(level, level.structureManager(), generator, level.getRandom(),
								new BoundingBox(cp.getMinBlockX(), level.getMinY(), cp.getMinBlockZ(), cp.getMaxBlockX(), level.getMaxY(), cp.getMaxBlockZ()), cp);
					}
				}
				check(name, level, box, start.getPieces().size(), problems);
			}
		} finally {
			PartsStructure.ignoreSiteChecks = false;
		}
	}

	private static void check(String name, ServerLevel level, BoundingBox box, int pieces, List<String> problems) {
		int mats = 0, lenses = 0, spiritWater = 0, hamaChests = 0, chests = 0, solid = 0;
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
		}
		AABB area = AABB.of(box).inflate(4);
		List<BenderNpc> npcs = level.getEntitiesOfClass(BenderNpc.class, area);
		long hama = npcs.stream().filter(n -> n.variant() == NpcVariant.HAMA).count();
		long iroh = npcs.stream().filter(n -> n.variant() == NpcVariant.IROH).count();
		long tribe = npcs.stream().filter(n -> n.variant() == NpcVariant.TRIBE).count();
		int fish = level.getEntitiesOfClass(SpiritFish.class, area).size();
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
			}
			case "hamas_village" -> {
				if (hamaChests != 1) problems.add("hamas_village: " + hamaChests + " locked chests (expected 1)");
				if (hama != 1) problems.add("hamas_village: " + hama + " Hamas (expected 1)");
			}
			case "irohs_tea_camp" -> {
				if (chests < 1) problems.add("irohs_tea_camp: no chest");
				if (iroh != 1) problems.add("irohs_tea_camp: " + iroh + " Irohs (expected 1)");
			}
			default -> {
			}
		}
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
