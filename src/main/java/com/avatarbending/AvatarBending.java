package com.avatarbending;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.loader.api.FabricLoader;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.avatar.AvatarState;
import com.avatarbending.ability.air.AirAbilities;
import com.avatarbending.ability.blood.BloodAbilities;
import com.avatarbending.ability.earth.EarthAbilities;
import com.avatarbending.ability.water.WaterAbilities;
import com.avatarbending.ability.fire.FireAbilities;
import com.avatarbending.ability.lightning.LightningAbilities;
import com.avatarbending.advancement.Achievements;
import com.avatarbending.command.BendingCommands;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.debug.SmokeTest;
import com.avatarbending.net.ServerNetworking;
import com.avatarbending.npc.Npcs;
import com.avatarbending.registry.ModAttachments;
import com.avatarbending.registry.ModBlocks;
import com.avatarbending.registry.ModEffects;
import com.avatarbending.registry.ModEntities;
import com.avatarbending.world.structure.ModStructures;
import com.avatarbending.registry.ModGameRules;
import com.avatarbending.registry.ModItems;
import com.avatarbending.registry.ModParticles;
import com.avatarbending.sound.ModSounds;

/**
 * Common entrypoint (both sides): loads the config, then registers abilities, attachments, effects, game rules, sounds,
 * blocks, items, entities, structures, NPCs, particles, achievements, networking, server events, the CI smoke test and
 * the commands, in that order. {@link #id(String)} makes {@code avatarbending:} identifiers.
 */
public class AvatarBending implements ModInitializer {
	public static final String MOD_ID = "avatarbending";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		BendingConfig.load(FabricLoader.getInstance().getConfigDir(), LOGGER::error, LOGGER::info);
		Abilities.bootstrap();
		ModAttachments.init();
		ModEffects.init();
		com.avatarbending.registry.ModPotions.init();
		com.avatarbending.spirit.PeacefulLoot.register();
		ModGameRules.init();
		ModSounds.init();
		ModBlocks.init();
		ModItems.init();
		ModEntities.init();
		ModStructures.init();
		Npcs.init();
		com.avatarbending.npc.BendersBlessing.init();
		ModParticles.init();
		AirAbilities.register();
		FireAbilities.register();
		LightningAbilities.register();
		EarthAbilities.register();
		WaterAbilities.register();
		BloodAbilities.register();
		com.avatarbending.ability.avatar.AvatarAbilities.register();
		com.avatarbending.ability.koizilla.KoizillaAbilities.register();
		AvatarState.init();
		Achievements.init();
		ServerNetworking.register();
		ServerEvents.register();
		SmokeTest.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> BendingCommands.register(dispatcher));
		LOGGER.info("{} initialized", Edition.title()); // decisions 132 and 137: which jar this is
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
