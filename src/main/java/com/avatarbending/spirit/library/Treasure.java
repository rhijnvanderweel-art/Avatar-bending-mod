package com.avatarbending.spirit.library;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

import com.avatarbending.spirit.SpiritWilds;

/**
 * Wan Shi Tong's treasure (decision 128): what lies in the four chests of his library, every stack of it marked as
 * the library's (a hidden mark naming the chest it came from, and a line in its tooltip).
 *
 * <p>The mark follows the treasure wherever it goes: split stacks keep it, anything crafted from it gets it
 * ({@code CraftingMenuMixin}), and a bundle or a shulker box holding marked things counts as treasure itself. So
 * {@link #carries} finds it in a player's inventory, armour and off hand, on their cursor, in their crafting grid and
 * in their ender chest, at any depth. Treasure found anywhere it should not be (on a player who is not in the library,
 * on someone who died) goes straight back to the chest it came from ({@link #sendHome}): nothing of it can be kept.
 *
 * <p>There is not much of it, but all of it is the best there is: maxed-out netherite arms and armour, a perfect bow,
 * diamonds and their blocks, netherite ingots, golden apples, an enchanted one and books of the best enchantments.
 */
public final class Treasure {
	private static final String MARK = "avatarbending_library", X = MARK + "_x", Y = MARK + "_y", Z = MARK + "_z";

	private Treasure() {
	}

	/** True if this stack itself carries the library's mark. */
	public static boolean isMarked(ItemStack stack) {
		if (stack.isEmpty()) return false;
		CustomData data = stack.get(DataComponents.CUSTOM_DATA);
		return data != null && data.copyTag().getIntOr(MARK, 0) == 1;
	}

	/** True if this stack is the library's or holds something that is (a bundle, a shulker box), at any depth. */
	public static boolean holds(ItemStack stack) {
		return holds(stack, 0);
	}

	private static boolean holds(ItemStack stack, int depth) {
		if (stack.isEmpty()) return false;
		if (isMarked(stack)) return true;
		if (depth > 4) return false;
		BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null && bundle.itemCopies().anyMatch(s -> holds(s, depth + 1))) return true;
		ItemContainerContents box = stack.get(DataComponents.CONTAINER);
		return box != null && box.nonEmptyItemCopyStream().anyMatch(s -> holds(s, depth + 1));
	}

	/** Marks {@code stack} as treasure of the chest at {@code chest} (and says so in its tooltip). */
	public static ItemStack mark(ItemStack stack, BlockPos chest) {
		if (stack.isEmpty() || isMarked(stack)) return stack;
		CompoundTag tag = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
		tag.putInt(MARK, 1);
		tag.putInt(X, chest.getX());
		tag.putInt(Y, chest.getY());
		tag.putInt(Z, chest.getZ());
		stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
		ItemLore lore = stack.getOrDefault(DataComponents.LORE, ItemLore.EMPTY);
		stack.set(DataComponents.LORE, lore.withLineAdded(
				Component.translatable("item.avatarbending.library_treasure").withStyle(ChatFormatting.GOLD, ChatFormatting.ITALIC)));
		return stack;
	}

	/** The chest a marked stack came from (null for an unmarked one). */
	public static BlockPos origin(ItemStack stack) {
		if (!isMarked(stack)) return null;
		CompoundTag tag = stack.get(DataComponents.CUSTOM_DATA).copyTag();
		return new BlockPos(tag.getIntOr(X, 0), tag.getIntOr(Y, 0), tag.getIntOr(Z, 0));
	}

	/** The first marked stack (or stack holding one) among {@code stacks}, or EMPTY. */
	public static ItemStack firstHeld(Iterable<ItemStack> stacks) {
		for (ItemStack s : stacks) {
			if (holds(s)) return s;
		}
		return ItemStack.EMPTY;
	}

	/** The chest the treasure in {@code stack} came from, looking into bundles and boxes too (null if none). */
	public static BlockPos originDeep(ItemStack stack) {
		if (isMarked(stack)) return origin(stack);
		BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
		if (bundle != null) {
			for (ItemStack s : bundle.itemCopies().toList()) {
				BlockPos o = originDeep(s);
				if (o != null) return o;
			}
		}
		ItemContainerContents box = stack.get(DataComponents.CONTAINER);
		if (box != null) {
			for (ItemStack s : box.nonEmptyItemCopyStream().toList()) {
				BlockPos o = originDeep(s);
				if (o != null) return o;
			}
		}
		return null;
	}

	// ------------------------------------------------------------------ players

	/** Every place on a player an item can be: inventory (with armour and off hand), cursor, crafting grid, ender chest. */
	private static List<Container> containers(ServerPlayer p) {
		return List.of(p.getInventory(), p.inventoryMenu.getCraftSlots(), p.getEnderChestInventory());
	}

	/** True if {@code p} has any of the library's treasure about them. */
	public static boolean carries(ServerPlayer p) {
		if (holds(p.containerMenu.getCarried())) return true;
		for (Container c : containers(p)) {
			for (int i = 0; i < c.getContainerSize(); i++) {
				if (holds(c.getItem(i))) return true;
			}
		}
		return false;
	}

	/** Takes every piece of treasure off {@code p} (whole stacks; a bundle holding treasure goes with it). */
	public static List<ItemStack> strip(ServerPlayer p) {
		List<ItemStack> out = new ArrayList<>();
		ItemStack carried = p.containerMenu.getCarried();
		if (holds(carried)) {
			out.add(carried.copy());
			p.containerMenu.setCarried(ItemStack.EMPTY);
		}
		for (Container c : containers(p)) {
			for (int i = 0; i < c.getContainerSize(); i++) {
				ItemStack s = c.getItem(i);
				if (holds(s)) {
					out.add(s.copy());
					c.setItem(i, ItemStack.EMPTY);
				}
			}
		}
		if (!out.isEmpty()) p.containerMenu.broadcastChanges();
		return out;
	}

	/** Sends every piece of treasure {@code p} has back to its chest. Returns how many stacks went. */
	public static int sendAllHome(ServerPlayer p) {
		List<ItemStack> stolen = strip(p);
		for (ItemStack s : stolen) sendHome(((ServerLevel) p.level()).getServer(), s);
		return stolen.size();
	}

	/**
	 * Puts {@code stack} back into the chest it came from (loading that chunk if it must), or drops it on top of the
	 * chest when the chest is full or gone.
	 */
	public static void sendHome(MinecraftServer server, ItemStack stack) {
		ServerLevel wilds = server.getLevel(SpiritWilds.LEVEL);
		BlockPos chest = originDeep(stack);
		if (wilds == null || chest == null) return;
		wilds.getChunk(chest.getX() >> 4, chest.getZ() >> 4);
		ItemStack left = stack;
		if (wilds.getBlockEntity(chest) instanceof Container c) left = insert(c, stack);
		if (!left.isEmpty()) {
			ItemEntity drop = new ItemEntity(wilds, chest.getX() + 0.5, chest.getY() + 1.2, chest.getZ() + 0.5, left);
			drop.setExtendedLifetime();
			wilds.addFreshEntity(drop);
		}
	}

	/** Puts as much of {@code stack} into {@code c} as fits; returns what is left. */
	private static ItemStack insert(Container c, ItemStack stack) {
		ItemStack left = stack.copy();
		for (int i = 0; i < c.getContainerSize() && !left.isEmpty(); i++) {
			ItemStack in = c.getItem(i);
			if (!in.isEmpty() && ItemStack.isSameItemSameComponents(in, left) && in.getCount() < in.getMaxStackSize()) {
				int n = Math.min(left.getCount(), in.getMaxStackSize() - in.getCount());
				in.grow(n);
				left.shrink(n);
			}
		}
		for (int i = 0; i < c.getContainerSize() && !left.isEmpty(); i++) {
			if (c.getItem(i).isEmpty()) {
				c.setItem(i, left);
				left = ItemStack.EMPTY;
			}
		}
		c.setChanged();
		return left;
	}

	// ------------------------------------------------------------------ the chests' treasure

	/** Fills one of the four chests ({@code index} 0 to 3) with its treasure, every stack marked as its own. */
	public static void fill(ServerLevel level, ChestBlockEntity chest, int index) {
		List<ItemStack> items = loadout(level, Math.floorMod(index, 4));
		// spread out over the chest as a real hoard would lie, not packed in the first slots
		int[] slots = {3, 10, 14, 5, 21, 12, 25, 7, 17};
		for (int i = 0; i < items.size() && i < slots.length; i++) chest.setItem(slots[i], mark(items.get(i), chest.getBlockPos()));
		chest.setChanged();
	}

	private static List<ItemStack> loadout(ServerLevel level, int index) {
		List<ItemStack> out = new ArrayList<>();
		switch (index) {
			case 0 -> {
				out.add(enchanted(level, Items.NETHERITE_SWORD, Enchantments.SHARPNESS, 5, Enchantments.LOOTING, 3, Enchantments.FIRE_ASPECT, 2,
						Enchantments.SWEEPING_EDGE, 3, Enchantments.KNOCKBACK, 2, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1));
				out.add(enchanted(level, Items.NETHERITE_HELMET, Enchantments.PROTECTION, 4, Enchantments.RESPIRATION, 3, Enchantments.AQUA_AFFINITY,
						1, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1));
				out.add(new ItemStack(Items.DIAMOND_BLOCK, 2));
				out.add(new ItemStack(Items.GOLDEN_APPLE, 2));
			}
			case 1 -> {
				out.add(enchanted(level, Items.NETHERITE_CHESTPLATE, Enchantments.PROTECTION, 4, Enchantments.THORNS, 3, Enchantments.UNBREAKING, 3,
						Enchantments.MENDING, 1));
				out.add(enchanted(level, Items.NETHERITE_LEGGINGS, Enchantments.PROTECTION, 4, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1));
				out.add(new ItemStack(Items.DIAMOND, 8));
				out.add(new ItemStack(Items.NETHERITE_INGOT, 1));
			}
			case 2 -> {
				out.add(enchanted(level, Items.NETHERITE_BOOTS, Enchantments.PROTECTION, 4, Enchantments.FEATHER_FALLING, 4,
						Enchantments.DEPTH_STRIDER, 3, Enchantments.UNBREAKING, 3, Enchantments.MENDING, 1));
				out.add(enchanted(level, Items.NETHERITE_PICKAXE, Enchantments.EFFICIENCY, 5, Enchantments.FORTUNE, 3, Enchantments.UNBREAKING, 3,
						Enchantments.MENDING, 1));
				out.add(new ItemStack(Items.GOLDEN_APPLE, 3));
				out.add(book(level, Enchantments.MENDING, 1));
			}
			default -> {
				out.add(enchanted(level, Items.BOW, Enchantments.POWER, 5, Enchantments.PUNCH, 2, Enchantments.FLAME, 1, Enchantments.INFINITY, 1,
						Enchantments.UNBREAKING, 3));
				out.add(new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
				out.add(new ItemStack(Items.NETHERITE_INGOT, 2));
				out.add(new ItemStack(Items.DIAMOND_BLOCK, 1));
				out.add(book(level, Enchantments.PROTECTION, 4));
				out.add(book(level, Enchantments.SHARPNESS, 5));
			}
		}
		return out;
	}

	private static Holder<Enchantment> enchantment(ServerLevel level, ResourceKey<Enchantment> key) {
		return level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
	}

	/** {@code item} with the given (enchantment, level) pairs. */
	private static ItemStack enchanted(ServerLevel level, net.minecraft.world.item.Item item, Object... pairs) {
		ItemStack stack = new ItemStack(item);
		for (int i = 0; i + 1 < pairs.length; i += 2) {
			@SuppressWarnings("unchecked")
			ResourceKey<Enchantment> key = (ResourceKey<Enchantment>) pairs[i];
			stack.enchant(enchantment(level, key), (Integer) pairs[i + 1]);
		}
		return stack;
	}

	private static ItemStack book(ServerLevel level, ResourceKey<Enchantment> key, int lvl) {
		return EnchantmentHelper.createBook(new EnchantmentInstance(enchantment(level, key), lvl));
	}
}
