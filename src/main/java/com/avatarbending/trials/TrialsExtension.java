package com.avatarbending.trials;

import java.util.List;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import com.avatarbending.extension.Extension;
import com.avatarbending.stones.ElementStones;
import com.avatarbending.talk.Talk;

/**
 * The trials of the Avatar (decision 135) as an extension (decision 138): the Potion of Trials, the hall and its four
 * gates, the white orb, the air, water, earth and fire trials and the dragon egg's return. A jar without it (the classic
 * jars, decision 137) has none of these: no class, block, item, entity, packet, sound, texture, room, dimension or word
 * of them; its Avatar is chosen on the element selection screen.
 */
public final class TrialsExtension implements Extension {
	@Override
	public void init() {
		ElementStones.init();
		TrialBlocks.init();
		TrialsRegistry.init();
		Talk.speaker("trial_orb", Trials::choose);
		Trials.register();
	}

	@Override
	public void tick(MinecraftServer server) {
		Trials.tick(server);
	}

	/** Nobody is saved inside a trial; before the temporary blocks go (the air course's platform is one). */
	@Override
	public void stopping(MinecraftServer server) {
		Trials.clear(server);
	}

	@Override
	public void loadData(MinecraftServer server) {
		TrialLayout.load(server.getResourceManager());
	}

	@Override
	public void worldTest(MinecraftServer server, List<String> problems) {
		TrialsTest.run(server, problems);
	}

	/** Bending sleeps in the Avatar trials. */
	@Override
	public String bendingRefusal(LivingEntity entity) {
		return Trials.bendingBlocked(entity) ? "trials" : null;
	}

	@Override
	public String fightingRefusal(ServerPlayer player, boolean on) {
		return on && Trials.active(player) ? "trials" : null;
	}

	/** No form may be taken in the trials. */
	@Override
	public boolean confines(ServerPlayer player) {
		return Trials.active(player) || Trials.inTrialsLevel(player);
	}
}
