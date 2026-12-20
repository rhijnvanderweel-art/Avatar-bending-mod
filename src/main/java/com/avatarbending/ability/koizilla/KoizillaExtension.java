package com.avatarbending.ability.koizilla;

import java.util.List;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.ability.Abilities;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.ability.AbilityRunner;
import com.avatarbending.ability.InputAction;
import com.avatarbending.bender.Bender;
import com.avatarbending.bender.PlayerSettings;
import com.avatarbending.extension.Extension;

/**
 * The Koizilla (decisions 126 to 129) as an extension (decision 138): the giant of water a player becomes with La, its
 * seven moves, its body, its water form and whirlpool, the domain and the {@code /bending creative koizilla} command. A
 * jar without it has none of these: no class, entity type, packet, sound, texture or word of it.
 */
public final class KoizillaExtension implements Extension {
	@Override
	public void init() {
		KoizillaEntities.init();
		KoizillaAbilities.register();
		PayloadTypeRegistry.clientboundPlay().register(KoiDomain.TYPE, KoiDomain.CODEC);
		CommandRegistrationCallback.EVENT.register((dispatcher, buildContext, selection) -> KoizillaCommands.register(dispatcher));
		// the Koizilla key: transform, or end the form (decision 126)
		PlayerSettings.register("koizilla", (p, value) -> Koizilla.request(p));
	}

	@Override
	public void tick(MinecraftServer server) {
		KoizillaAbilities.tick(server);
	}

	@Override
	public void stopping(MinecraftServer server) {
		Koizilla.clear(); // nobody is saved as a giant
	}

	@Override
	public void left(ServerPlayer player) {
		Koizilla.forget(player);
	}

	@Override
	public void died(LivingEntity entity) {
		if (entity instanceof ServerPlayer p) Koizilla.forget(p);
	}

	@Override
	public void worldTest(MinecraftServer server, List<String> problems) {
		KoizillaTest.run(server, problems);
	}

	/** Nothing holds a Koizilla: no freezing, binding, possessing, no wave carries it off (decision 126). */
	@Override
	public boolean unstoppable(Entity entity) {
		return Koizilla.unstoppable(entity);
	}

	/** A Koizilla has no hands for items, also while it rises and sinks (decision 126). */
	@Override
	public boolean handsTaken(Entity entity) {
		return Koizilla.involved(entity);
	}

	@Override
	public boolean inForm(Entity entity) {
		return Koizilla.inForm(entity);
	}

	/** No tsunami of the Avatar State rises inside a Koizilla's domain (decision 126). */
	@Override
	public String startRefusal(Bender bender, AbilityDef def) {
		if (def == Abilities.OCEANS_WRATH && Domains.inside(bender.level(), bender.entity().position())) return "koizilla_domain";
		return null;
	}

	/**
	 * A Koizilla's slots are its own moves, whatever the layout holds (decision 126): slot 1 strikes with the fists (they
	 * are always out), the others start the other moves. While it rises or sinks no press does anything.
	 */
	@Override
	public boolean press(Bender bender, boolean sub, int slot, boolean sneaking) {
		if (!Koizilla.involved(bender.entity())) return false;
		List<AbilityDef> moves = KoizillaMoves.ALL;
		if (sub || slot < 0 || slot >= moves.size() || !Koizilla.inForm(bender.entity())) return true;
		AbilityDef def = moves.get(slot);
		if (def == KoizillaMoves.FISTS) AbilityRunner.inputRunning(bender, def, InputAction.RIGHT_PRESS);
		else AbilityRunner.pressMove(bender, def, sneaking);
		return true;
	}

	/** A Koizilla is always fighting (decision 126): switching fighting mode off is quietly refused. */
	@Override
	public String fightingRefusal(ServerPlayer player, boolean on) {
		return !on && Koizilla.involved(player) ? "" : null;
	}
}
