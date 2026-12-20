package com.avatarbending.extension;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;

/**
 * A part of the mod that a jar may leave out entirely (decision 138): its classes are not compiled into that jar, its
 * data and assets are not packed, and nothing it registers exists there. The jar's {@code fabric.mod.json} names the
 * extensions it holds (the entrypoint {@code avatarbending:extension}, written per edition by
 * {@code tools/gen_editions.py}); {@link Extensions} loads them at start-up and the shared code reaches them only through
 * these hooks, which do nothing unless an extension fills them in.
 * <p>
 * {@link #init()} registers everything the extension adds (blocks, items, entities, effects, payloads, events,
 * commands); it runs on both sides, after the shared registries. The other methods are asked by the shared code at the
 * moments their names say.
 */
public interface Extension {
	/** Registers what the extension adds. Runs once at start-up, on both sides. */
	void init();

	// ------------------------------------------------------------------ the server's life

	/** Every server tick, after the abilities and before the achievements are checked. */
	default void tick(MinecraftServer server) {
	}

	/** The server is stopping: let go of everything before players are saved and the temporary blocks go. */
	default void stopping(MinecraftServer server) {
	}

	/** The data packs were loaded or reloaded. */
	default void loadData(MinecraftServer server) {
	}

	/** A player left the game. */
	default void left(ServerPlayer player) {
	}

	/** A creature died (players too). */
	default void died(LivingEntity entity) {
	}

	/** Part of the CI's world test (decision 138: each extension checks its own things). */
	default void worldTest(MinecraftServer server, List<String> problems) {
	}

	// ------------------------------------------------------------------ what the shared code asks

	/** False to cancel the damage (asked before the shared shields and guards). */
	default boolean allowDamage(LivingEntity entity, DamageSource source) {
		return true;
	}

	/** Nothing holds this creature: no freezing, binding, possessing, and no wave carries it off. */
	default boolean unstoppable(Entity entity) {
		return false;
	}

	/**
	 * The creature is taken up by something of the extension's that leaves it no hands (a transformation, also while it
	 * begins and ends): nothing is used, eaten, attacked or broken the ordinary way, and no ordinary ability starts.
	 */
	default boolean handsTaken(Entity entity) {
		return false;
	}

	/** The creature is in a form whose own moves ({@link com.avatarbending.ability.Abilities#isFormMove}) it bends. */
	default boolean inForm(Entity entity) {
		return false;
	}

	/** The player is held in a place of the extension's own, where no form may be taken. */
	default boolean confines(ServerPlayer player) {
		return false;
	}

	/** Why no bending starts for this creature now (a fail reason, {@code message.avatarbending.fail.<reason>}), or null. */
	default String bendingRefusal(LivingEntity entity) {
		return null;
	}

	/** Why this ability may not start here (a fail reason), or null. */
	default String startRefusal(Bender bender, AbilityDef def) {
		return null;
	}

	/**
	 * A right press of an ability slot (fighting mode): true when the extension handled it, so no ability of the
	 * layout starts.
	 */
	default boolean press(Bender bender, boolean sub, int slot, boolean sneaking) {
		return false;
	}

	/** Whether fighting mode may be switched: null allows it, "" refuses quietly, anything else is the fail reason. */
	default String fightingRefusal(ServerPlayer player, boolean on) {
		return null;
	}

	/** Bending may not break or move this block. */
	default boolean guards(ServerLevel level, BlockPos pos) {
		return false;
	}

	/** Bending raises no temporary block here. */
	default boolean refusesTempBlocks(ServerLevel level, BlockPos pos) {
		return false;
	}

	/** No piston moves this block. */
	default boolean pinned(Level level, BlockPos pos) {
		return false;
	}

	/** Why the spirit oasis keeps this player from Tui and La (a lang key), or null. */
	default String oasisRefusal(ServerPlayer player) {
		return null;
	}
}
