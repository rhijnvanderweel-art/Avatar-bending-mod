package com.avatarbending.mixin.wilds;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.item.crafting.RecipeHolder;

import com.avatarbending.spirit.library.Library;

/**
 * Decision 128: whatever is crafted from Wan Shi Tong's treasure is his too. After the game works out what a crafting
 * grid makes (the player's own two by two grid uses the same method), the result takes the library's mark if anything
 * in the grid had it.
 */
@Mixin(CraftingMenu.class)
public abstract class CraftingMenuMixin {
	@Inject(method = "slotChangedCraftingGrid", at = @At("TAIL"))
	private static void avatarbending$libraryCraft(AbstractContainerMenu menu, ServerLevel level, Player player, CraftingContainer grid,
			ResultContainer result, RecipeHolder<?> recipe, CallbackInfo ci) {
		Library.crafted(grid, result);
	}
}
