package com.avatarbending.trials;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Fireworks;

import com.avatarbending.config.BendingConfig;
import com.avatarbending.registry.ModItems;

/**
 * What the air trial lends (decision 135): an elytra, put straight on, and a stack of rockets. Both carry the
 * {@link ModItems#TRIAL_GEAR} mark: they cannot be dropped (the drop is undone, {@code ServerPlayerMixin}), they are
 * taken away the moment the air trial ends however it ends, and anyone found carrying one outside it loses it.
 */
public final class TrialGear {
	private TrialGear() {
	}

	public static boolean is(ItemStack stack) {
		return !stack.isEmpty() && stack.has(TrialsRegistry.TRIAL_GEAR);
	}

	/** Puts the elytra on and fills the selected hotbar slot with rockets (afresh after every fall). */
	public static void give(ServerPlayer p) {
		strip(p);
		ItemStack elytra = new ItemStack(Items.ELYTRA);
		elytra.set(TrialsRegistry.TRIAL_GEAR, Unit.INSTANCE);
		elytra.set(net.minecraft.core.component.DataComponents.UNBREAKABLE, Unit.INSTANCE);
		p.setItemSlot(EquipmentSlot.CHEST, elytra);
		ItemStack rockets = new ItemStack(Items.FIREWORK_ROCKET, Math.max(1, Math.min(64, BendingConfig.get().i("trials.air.rockets"))));
		rockets.set(net.minecraft.core.component.DataComponents.FIREWORKS,
				new Fireworks(Math.max(1, BendingConfig.get().i("trials.air.rocketFlight")), java.util.List.of()));
		rockets.set(TrialsRegistry.TRIAL_GEAR, Unit.INSTANCE);
		p.getInventory().setItem(p.getInventory().getSelectedSlot(), rockets);
		p.containerMenu.broadcastChanges();
	}

	/** Takes every lent thing away (inventory, armour, the stack on the cursor). Returns whether there was any. */
	public static boolean strip(ServerPlayer p) {
		boolean any = false;
		for (int k = 0; k < p.getInventory().getContainerSize(); k++) {
			if (is(p.getInventory().getItem(k))) {
				p.getInventory().setItem(k, ItemStack.EMPTY);
				any = true;
			}
		}
		if (is(p.containerMenu.getCarried())) {
			p.containerMenu.setCarried(ItemStack.EMPTY);
			any = true;
		}
		if (any) p.containerMenu.broadcastChanges();
		return any;
	}

	/** A drop that was refused: the stack goes back into the inventory (or simply vanishes if there is no room). */
	public static void keep(ServerPlayer p, ItemStack stack) {
		if (!Trials.inAirTrial(p)) return; // outside the trial it was not wanted anyway
		if (stack.is(Items.ELYTRA) && p.getItemBySlot(EquipmentSlot.CHEST).isEmpty()) p.setItemSlot(EquipmentSlot.CHEST, stack.copy());
		else p.getInventory().add(stack.copy());
		p.containerMenu.broadcastChanges();
	}
}
