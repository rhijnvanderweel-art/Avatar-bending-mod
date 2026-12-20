package com.avatarbending.spirit.library;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Predicate;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.EndCrystalItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MinecartItem;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.combat.FallGuard;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;
import com.avatarbending.sound.BendingSounds;
import com.avatarbending.spirit.SpiritWilds;
import com.avatarbending.talk.Talk;

/**
 * Wan Shi Tong's library in the spirit wilds (decision 128): the rules that keep its treasure in it, and its guardian's
 * words.
 *
 * <ul>
 * <li>Nothing of the library can be broken, dug through or built on, by hand or by bending ({@code BlockJobs},
 * {@code TempBlocks}), and inside it a visitor can only open its chests: no blocks, buckets, boats, pearls, chorus
 * fruit, spawn eggs or carts, and no dealing with creatures but the guardian. So the library's only ways out are its
 * doorway and the dome, and while any treasure is out of its chests both are sealed ({@link LibraryBlockEntity}).</li>
 * <li>Whoever dies with treasure on them gives it back at once: it goes to its chest, it is never dropped or kept.</li>
 * <li>Treasure found on a player anywhere but in the library (it should never get out, but nothing is trusted) goes
 * back to its chest too ({@link #tick}).</li>
 * <li>Talked to in his hall, the guardian says who he is and what the rules are; in the dome room he offers to carry a
 * visitor back to the world above, and does it if they carry nothing of his: the one way out of the spirit wilds
 * for those who cannot fly ({@link #choose}).</li>
 * </ul>
 */
public final class Library {
	public static final ResourceKey<Structure> STRUCTURE = ResourceKey.create(Registries.STRUCTURE, AvatarBending.id("wan_shi_tongs_library"));
	private static final Predicate<Holder<Structure>> IS_LIBRARY = h -> h.is(STRUCTURE);
	/** Who is talking with which guardian (entity id), so a choice that comes back is checked against him. */
	private static final Map<UUID, Integer> TALKING = new HashMap<>();

	private Library() {
	}

	/** The library whose pieces include {@code pos}, or null. Only the spirit wilds have libraries. */
	public static StructureStart start(ServerLevel level, BlockPos pos) {
		if (!SpiritWilds.isWilds(level) || !level.isLoaded(pos)) return null;
		StructureStart start = level.structureManager().getStructureWithPieceAt(pos, IS_LIBRARY);
		return start != null && start.isValid() ? start : null;
	}

	/** True if {@code pos} is in a library (its building, its forecourt and the dunes round it). */
	public static boolean protects(Level level, BlockPos pos) {
		return level instanceof ServerLevel server && SpiritWilds.isWilds(server) && start(server, pos) != null;
	}

	private static boolean guarded(Player player) {
		return player instanceof ServerPlayer p && !p.isCreative() && !p.isSpectator() && protects(p.level(), p.blockPosition());
	}

	public static void register() {
		PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> {
			if (player.isCreative() || !protects(level, pos)) return true;
			if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.avatarbending.library.no_break"));
			return false;
		});
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (level.isClientSide() || !guarded(player)) return InteractionResult.PASS;
			// a chest may be opened (not by sneaking with something in hand: that would place it); nothing else is used
			boolean chest = level.getBlockState(hit.getBlockPos()).is(Blocks.CHEST);
			if (chest && !(player.isSecondaryUseActive() && !player.getItemInHand(hand).isEmpty())) return InteractionResult.PASS;
			return InteractionResult.FAIL;
		});
		UseItemCallback.EVENT.register((player, level, hand) -> {
			if (level.isClientSide() || !guarded(player)) return InteractionResult.PASS;
			return forbidden(player.getItemInHand(hand)) ? InteractionResult.FAIL : InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
			if (level.isClientSide() || entity instanceof WanShiTong || !guarded(player)) return InteractionResult.PASS;
			return InteractionResult.FAIL;
		});
		// whoever dies with treasure gives it back first: it is neither dropped nor kept
		ServerPlayerEvents.ALLOW_DEATH.register((player, source, amount) -> {
			if (Treasure.carries(player)) Treasure.sendAllHome(player);
			return true;
		});
	}

	/** What may not be used in the library: anything that places blocks, liquids or vehicles, or moves its user. */
	private static boolean forbidden(ItemStack stack) {
		return stack.getItem() instanceof BlockItem || stack.getItem() instanceof BucketItem || stack.getItem() instanceof BoatItem
				|| stack.getItem() instanceof SpawnEggItem || stack.getItem() instanceof EnderpearlItem || stack.getItem() instanceof MinecartItem
				|| stack.getItem() instanceof ArmorStandItem || stack.getItem() instanceof EndCrystalItem || stack.is(Items.CHORUS_FRUIT)
				|| stack.is(ItemTags.BOATS) || stack.is(ItemTags.CHEST_BOATS);
	}

	/** Every {@code library.checkEveryTicks}: treasure on anyone outside a library goes back where it belongs. */
	public static void tick(MinecraftServer server) {
		if (server.getTickCount() % Math.max(1, BendingConfig.get().i("library.checkEveryTicks")) != 0) return;
		for (ServerPlayer p : server.getPlayerList().getPlayers()) {
			if (!Treasure.carries(p)) continue;
			if (SpiritWilds.isWilds(p.level()) && protects(p.level(), p.blockPosition())) continue;
			int n = Treasure.sendAllHome(p);
			if (n > 0) {
				p.sendSystemMessage(Component.translatable("message.avatarbending.library.taken_back").withStyle(ChatFormatting.GOLD));
				BendingSounds.play(p, "library.taken_back", 1f);
			}
		}
	}

	/**
	 * Something was crafted from what lies in the crafting grid: if any of it was the library's, so is the result
	 * ({@code CraftingMenuMixin}, after the game worked out the result).
	 */
	public static void crafted(CraftingContainer grid, ResultContainer result) {
		ItemStack out = result.getItem(0);
		if (out.isEmpty() || Treasure.isMarked(out)) return;
		for (int i = 0; i < grid.getContainerSize(); i++) {
			BlockPos origin = Treasure.originDeep(grid.getItem(i));
			if (origin != null) {
				Treasure.mark(out, origin);
				result.setChanged();
				return;
			}
		}
	}

	// ------------------------------------------------------------------ his words

	/** A chat line from the guardian to one player: {@code <Wan Shi Tong> ...}. */
	static void say(ServerPlayer p, WanShiTong owl, String key) {
		p.sendSystemMessage(Component.translatable("chat.avatarbending.npc_says", owl.getDisplayName().copy().withStyle(ChatFormatting.GOLD),
				Component.translatable("npc.avatarbending.wan_shi_tong." + key).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GRAY));
	}

	/** Right-clicked: in the hall he explains; in the dome he offers the way back (if nothing of his is on them). */
	static void talk(ServerPlayer p, WanShiTong owl) {
		TALKING.put(p.getUUID(), owl.getId());
		owl.talk();
		Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.WAN_SHI_TONG);
		if (!owl.inRoom()) {
			Talk.open(p, "wan_shi_tong", List.of("hall_1", "hall_2", "hall_3"), List.of("goodbye"));
		} else if (Treasure.carries(p)) {
			Talk.open(p, "wan_shi_tong", List.of("thief_1"), List.of("goodbye"));
		} else {
			Talk.open(p, "wan_shi_tong", List.of("dome_1", "dome_2"), List.of("take_me", "stay"));
		}
	}

	/** The visitor's answer from the talk screen. */
	public static void choose(ServerPlayer p, String choice) {
		Integer id = TALKING.remove(p.getUUID());
		if (id == null || !(p.level().getEntity(id) instanceof WanShiTong owl) || owl.distanceTo(p) > 12) return;
		if (!"take_me".equals(choice)) {
			if ("stay".equals(choice)) say(p, owl, "stay");
			return;
		}
		if (!owl.inRoom() || Treasure.carries(p)) {
			say(p, owl, "thief_1");
			return;
		}
		carryUp(p, owl);
	}

	/** Back to the overworld, on its ground straight above where they stand (unhurt by the landing). */
	private static void carryUp(ServerPlayer p, WanShiTong owl) {
		ServerLevel over = ((ServerLevel) p.level()).getServer().overworld();
		int x = p.getBlockX(), z = p.getBlockZ();
		over.getChunk(x >> 4, z >> 4);
		BlockPos top = over.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		say(p, owl, "farewell");
		owl.talk();
		BendingSounds.play(owl, "owl.carry");
		ServerNet.send(p, new Payloads.OpenScreen("spirit_flash", List.of("leave")));
		p.teleport(new TeleportTransition(over, Vec3.atBottomCenterOf(top).add(0, 0.2, 0), Vec3.ZERO, p.getYRot(), p.getXRot(),
				TeleportTransition.DO_NOTHING));
		p.resetFallDistance();
		FallGuard.grant(p, BendingConfig.get().i("library.carryFallGuardTicks"));
		BendingSounds.play(p, "owl.carry", 0.8f);
		Achievements.fire(p, com.avatarbending.spirit.wilds.WildsAchievements.CARRIED_OUT);
	}

	public static void forget(ServerPlayer p) {
		TALKING.remove(p.getUUID());
	}
}
