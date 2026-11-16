package com.avatarbending.spirit;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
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
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Fx;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.entity.SpiritFish;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.world.Scheduler;

/**
 * The Spirit World: a small void dimension ({@code avatarbending:spirit_world}) holding one floating island with the
 * spirit pond of Tui and La, built of the Spirit World's own blocks with floating islets round it (decision 121). The island is placed from the {@code spirit_island} template the first time anyone
 * enters, at a fixed spot (the pond's middle at x 0.5, z 0.5), and recorded in the world's saved data.
 * <p>
 * Safety rules: entering saves a return point (where the avatar meditated at the oasis); leaving goes back there (or
 * to the player's respawn point if it is gone); falling off the island catches you and puts you back on it; logging
 * out inside brings you back out when you join again; dying respawns you normally. Nobody builds or breaks anything
 * there except in creative mode.
 */
public final class SpiritWorld {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, AvatarBending.id("spirit_world"));
	private static final Identifier ISLAND = AvatarBending.id("spirit_island");
	/** The template is 61 x 58 x 61 with its grass top at template height 30 and the pond in the middle (decision 121). */
	private static final int ISLAND_SIZE = 61;
	private static final int ISLAND_TOP = 30;
	/** The island's version: an older one in a saved world is cleared and built again. */
	private static final int ISLAND_VERSION = 2;
	/** When each player last got the hint about speaking with Tui and La. */
	private static final java.util.Map<java.util.UUID, Long> HINTED = new java.util.HashMap<>();

	/** Where to go back to when leaving: the dimension, position and facing at the moment of entering. */
	public record Return(Identifier dimension, Vec3 pos, float yaw) {
		public static final Codec<Return> CODEC = RecordCodecBuilder.create(i -> i.group(
				Identifier.CODEC.fieldOf("dimension").forGetter(Return::dimension),
				Vec3.CODEC.fieldOf("pos").forGetter(Return::pos),
				Codec.FLOAT.optionalFieldOf("yaw", 0f).forGetter(Return::yaw)
		).apply(i, Return::new));
	}

	private SpiritWorld() {
	}

	public static boolean in(Entity e) {
		return e.level().dimension() == LEVEL;
	}

	public static ServerLevel level(MinecraftServer server) {
		return server.getLevel(LEVEL);
	}

	private static int islandY() {
		return BendingConfig.get().i("spirit.islandY");
	}

	/** On the grass south of the pond, facing Tui and La. */
	public static Vec3 arrival() {
		return new Vec3(0.5, islandY() + 1, 7.5);
	}

	/** Brings a player into the Spirit World (the mini-game's reward, or the debug command). */
	public static boolean enter(ServerPlayer p) {
		ServerLevel spirit = level(p.level().getServer());
		if (spirit == null) {
			AvatarBending.LOGGER.error("The Spirit World dimension {} is missing (data pack disabled?)", LEVEL.identifier());
			return false;
		}
		if (!ensureIsland(spirit)) return false;
		if (!in(p)) {
			p.setAttached(ModAttachments.SPIRIT_RETURN, new Return(p.level().dimension().identifier(), p.position(), p.getYRot()));
		}
		Fx.send(p.level(), "spirit.veil", p.position().add(0, 1, 0), 1.5f);
		BendingSounds.play(p, "spirit.cross");
		AbilityRunner.endAll(p, EndReason.INTERRUPTED);
		Meditation.stop(p);
		Vec3 at = arrival();
		p.teleport(new TeleportTransition(spirit, at, Vec3.ZERO, 180f, 0f, TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
		ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", java.util.List.of("enter")));
		Scheduler.later(2, () -> {
			if (p.isRemoved()) return;
			BendingSounds.play(p, "spirit.arrive");
			Fx.send(spirit, "spirit.veil", at.add(0, 1, 0), 1.2f);
		});
		Achievements.fire(p, Achievements.SPIRIT_WORLD);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit.entered"));
		return true;
	}

	/** Brings a player back from the Spirit World to where they entered it (or their respawn point). */
	public static void leave(ServerPlayer p) {
		if (!in(p)) return;
		MinecraftServer server = p.level().getServer();
		AbilityRunner.endAll(p, EndReason.INTERRUPTED);
		Meditation.stop(p);
		// a pearl still flying over the island would pull its thrower back in, past the mini-game
		EntityType<?> pearlType = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.withDefaultNamespace("ender_pearl"));
		for (Projectile pearl : p.level().getEntitiesOfClass(Projectile.class, new AABB(p.blockPosition()).inflate(256),
				e -> e.getType() == pearlType && e.getOwner() == p)) {
			pearl.discard();
		}
		Fx.send(p.level(), "spirit.veil", p.position().add(0, 1, 0), 1.2f);
		Return back = p.getAttached(ModAttachments.SPIRIT_RETURN);
		p.removeAttached(ModAttachments.SPIRIT_RETURN);
		ServerLevel target = back == null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION, back.dimension()));
		if (target != null && target != level(server)) {
			p.teleport(new TeleportTransition(target, back.pos(), Vec3.ZERO, back.yaw(), 0f, TeleportTransition.DO_NOTHING));
		} else {
			p.teleport(p.findRespawnPositionAndUseSpawnBlock(false, TeleportTransition.DO_NOTHING));
		}
		p.resetFallDistance();
		ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", java.util.List.of("leave")));
		BendingSounds.play(p, "spirit.cross");
		Fx.send(p.level(), "spirit.veil", p.position().add(0, 1, 0), 1.2f);
		p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit.left"));
	}

	/**
	 * Places the island the first time, and puts it back if its pond is gone (a broken island would leave arrivals
	 * falling into the void). Tui and La are only placed again if they are missing. Returns false if the template is
	 * missing (then nobody is sent in).
	 */
	public static boolean ensureIsland(ServerLevel spirit) {
		Saved saved = saved(spirit.getServer());
		BlockPos pond = new BlockPos(0, islandY(), 0);
		if (saved.placed && saved.version >= ISLAND_VERSION && spirit.getBlockState(pond).is(ModBlocks.SPIRIT_WATER)) return true;
		if (saved.placed && saved.version < ISLAND_VERSION) {
			// decision 121: the island was rebuilt; clear the old one (31 x 22 x 31, its grass at 14) before the new one goes in
			BlockPos from = new BlockPos(-15, islandY() - 14, -15);
			for (BlockPos q : BlockPos.betweenClosed(from, from.offset(30, 21, 30))) {
				if (!spirit.getBlockState(q).isAir()) spirit.setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
		}
		Optional<StructureTemplate> template = spirit.getServer().getStructureTemplateManager().get(ISLAND);
		if (template.isEmpty()) {
			AvatarBending.LOGGER.error("Structure template {} is missing; cannot build the Spirit World island", ISLAND);
			return false;
		}
		BlockPos origin = new BlockPos(-ISLAND_SIZE / 2, islandY() - ISLAND_TOP, -ISLAND_SIZE / 2);
		boolean fishThere = !spirit.getEntitiesOfClass(SpiritFish.class, new AABB(pond).inflate(ISLAND_SIZE)).isEmpty();
		StructurePlaceSettings settings = new StructurePlaceSettings().setIgnoreEntities(fishThere);
		template.get().placeInWorld(spirit, origin, origin, settings, spirit.getRandom(), Block.UPDATE_CLIENTS);
		AvatarBending.LOGGER.info("{} the Spirit World island at {}", saved.placed ? "Repaired" : "Placed", origin);
		saved.placed = true;
		saved.version = ISLAND_VERSION;
		saved.setDirty();
		return true;
	}

	/** Every tick: catch players who fall off the island, and tell newcomers at the pond how to speak with the spirits. */
	public static void tick(ServerPlayer p) {
		if (!in(p) || p.isSpectator()) return;
		// decision 121: near the pond, say how to talk to Tui and La (at most every 30 seconds)
		long now = p.level().getGameTime();
		if (p.position().distanceToSqr(0.5, islandY(), 0.5) < 10 * 10 && now - HINTED.getOrDefault(p.getUUID(), -10000L) > 600) {
			HINTED.put(p.getUUID(), now);
			p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit.pond_hint"));
		}
		if (p.getY() < islandY() - BendingConfig.get().d("spirit.fallCatchDepth")) {
			ensureIsland((ServerLevel) p.level());
			Vec3 at = arrival();
			p.teleport(new TeleportTransition((ServerLevel) p.level(), at, Vec3.ZERO, 180f, 0f, TeleportTransition.DO_NOTHING));
			p.resetFallDistance();
			BendingSounds.play(p, "spirit.arrive");
			Fx.send(p.level(), "spirit.veil", at.add(0, 1, 0), 1f);
			p.sendOverlayMessage(Component.translatable("message.avatarbending.spirit.caught"));
		}
	}

	/** On join: anyone who logged out inside comes back out (a tick later, once they are fully in the world). */
	public static void onJoin(ServerPlayer p) {
		if (!in(p)) return;
		Scheduler.later(1, () -> {
			if (!p.isRemoved()) leave(p);
		});
	}

	/** No building or breaking in the Spirit World (creative players excepted). */
	public static boolean mayEdit(Player player) {
		return !in(player) || player.isCreative();
	}

	/** Use-item guard (right click in the air): blocks and buckets do nothing in the Spirit World. */
	public static InteractionResult guardUse(Player player, ItemStack stack) {
		if (mayEdit(player)) return InteractionResult.PASS;
		if (stack.getItem() instanceof BlockItem || stack.getItem() instanceof BucketItem) return InteractionResult.FAIL;
		return InteractionResult.PASS;
	}

	/**
	 * Use-on-block guard: nothing is used on a block in the Spirit World (no placing, lighting, stripping, tilling,
	 * flattening or spawn eggs); the island has nothing to open either.
	 */
	public static InteractionResult guardUseOnBlock(Player player) {
		return mayEdit(player) ? InteractionResult.PASS : InteractionResult.FAIL;
	}

	private static Saved saved(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(Saved.TYPE);
	}

	/** Whether the island has been placed. */
	static final class Saved extends SavedData {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.BOOL.optionalFieldOf("island_placed", false).forGetter(s -> s.placed),
				Codec.INT.optionalFieldOf("island_version", 1).forGetter(s -> s.version)
		).apply(i, Saved::new));
		static final SavedDataType<Saved> TYPE = new SavedDataType<>(AvatarBending.id("spirit_world"), Saved::new, CODEC, null);

		boolean placed;
		/** Which island is there (1: the first, 2: the rebuilt one of decision 121). */
		int version;

		Saved() {
			this(false, ISLAND_VERSION);
		}

		Saved(boolean placed, int version) {
			this.placed = placed;
			this.version = version;
		}
	}
}
