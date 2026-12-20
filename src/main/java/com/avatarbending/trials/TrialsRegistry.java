package com.avatarbending.trials;

import java.util.List;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumables;

import com.avatarbending.AvatarBending;
import com.avatarbending.entity.TrialOrb;
import com.avatarbending.entity.TrialRing;
import com.avatarbending.item.PotionOfTrialsItem;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.registry.ModItems;

/**
 * What the trials register (decision 135; part of their extension, decision 138): the Potion of Trials, the lent gear's
 * mark, each player's trial state, the orb, the air trial's rings and the ticket that keeps a trial's place loaded.
 */
public final class TrialsRegistry {
	/**
	 * The Potion of Trials, made from the dragon egg; drunk, it takes its bender to the Avatar trials. One at a time
	 * (only one egg), never stacked, so a lost bottle can be told from one picked up.
	 */
	public static final Item POTION_OF_TRIALS = ModItems.register("potion_of_trials", PotionOfTrialsItem::new,
			new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).component(DataComponents.CONSUMABLE, Consumables.DEFAULT_DRINK));
	/**
	 * Marks what the air trial lends (the elytra, the rockets). It cannot be dropped, and it is taken away as the trial
	 * ends ({@link TrialGear}).
	 */
	public static final DataComponentType<Unit> TRIAL_GEAR = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE, AvatarBending.id("trial_gear"),
			DataComponentType.<Unit>builder().persistent(Unit.CODEC).networkSynchronized(Unit.STREAM_CODEC).build());

	/**
	 * A player's state in the trials: in them or not, their instance, room, progress, return point and the things they
	 * carried. Saved and kept on death (dying in the trials brings you back to their hall, your things still kept).
	 */
	public static final AttachmentType<TrialState> TRIAL_STATE = AttachmentRegistry.create(AvatarBending.id("trial_state"),
			builder -> builder.persistent(TrialState.CODEC).copyOnDeath().initializer(TrialState::new));

	/** The white orb of the Avatar trials (made again whenever its player comes into a room; never saved). */
	public static final EntityType<TrialOrb> TRIAL_ORB = ModEntities.register("trial_orb",
			EntityType.Builder.<TrialOrb>of(TrialOrb::new, MobCategory.MISC).sized(0.8f, 0.8f)
					.clientTrackingRange(10).updateInterval(5).noSave().fireImmune());
	/** A ring of the air trial's course, seen from across the whole course. */
	public static final EntityType<TrialRing> TRIAL_RING = ModEntities.register("trial_ring",
			EntityType.Builder.<TrialRing>of(TrialRing::new, MobCategory.MISC).sized(1.0f, 1.0f)
					.clientTrackingRange(16).updateInterval(20).noSave().fireImmune());
	/**
	 * Keeps a trial's place loaded and ticking while its player is there (renewed every couple of seconds; it runs out
	 * 100 ticks after the trial stops renewing it).
	 */
	public static final TicketType TRIAL_TICKET = Registry.register(BuiltInRegistries.TICKET_TYPE, AvatarBending.id("trial"),
			new TicketType(100L, TicketType.FLAG_LOADING | TicketType.FLAG_SIMULATION));

	private TrialsRegistry() {
	}

	/** Registers everything above (loading the class does it) and puts the potion in the ingredients tab. */
	public static void init() {
		ModItems.addToTab("ingredients", List.of(POTION_OF_TRIALS));
	}
}
