package com.avatarbending.extension;

import java.util.List;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;

import com.avatarbending.AvatarBending;
import com.avatarbending.ability.AbilityDef;
import com.avatarbending.bender.Bender;

/**
 * The extensions this jar holds (decision 138), loaded from the {@code avatarbending:extension} entrypoints of its
 * {@code fabric.mod.json}, and the hooks the shared code calls: each asks every extension, in the order the jar lists
 * them. A jar without extensions answers every question the shared way.
 */
public final class Extensions {
	/** The custom entrypoint naming the extensions' classes. */
	public static final String ENTRYPOINT = "avatarbending:extension";

	private static List<Extension> all = List.of();

	private Extensions() {
	}

	/** Loads the jar's extensions and lets each register what it adds (once, during the mod's start-up). */
	public static void init() {
		all = List.copyOf(FabricLoader.getInstance().getEntrypoints(ENTRYPOINT, Extension.class));
		for (Extension e : all) e.init();
		AvatarBending.LOGGER.info("{} extension(s) loaded", all.size());
	}

	public static List<Extension> all() {
		return all;
	}

	public static void tick(MinecraftServer server) {
		for (Extension e : all) e.tick(server);
	}

	public static void stopping(MinecraftServer server) {
		for (Extension e : all) e.stopping(server);
	}

	public static void loadData(MinecraftServer server) {
		for (Extension e : all) e.loadData(server);
	}

	public static void left(ServerPlayer player) {
		for (Extension e : all) e.left(player);
	}

	public static void died(LivingEntity entity) {
		for (Extension e : all) e.died(entity);
	}

	public static void worldTest(MinecraftServer server, List<String> problems) {
		for (Extension e : all) e.worldTest(server, problems);
	}

	public static boolean allowDamage(LivingEntity entity, DamageSource source) {
		for (Extension e : all) {
			if (!e.allowDamage(entity, source)) return false;
		}
		return true;
	}

	public static boolean unstoppable(Entity entity) {
		for (Extension e : all) {
			if (e.unstoppable(entity)) return true;
		}
		return false;
	}

	public static boolean handsTaken(Entity entity) {
		for (Extension e : all) {
			if (e.handsTaken(entity)) return true;
		}
		return false;
	}

	public static boolean inForm(Entity entity) {
		for (Extension e : all) {
			if (e.inForm(entity)) return true;
		}
		return false;
	}

	public static boolean confines(ServerPlayer player) {
		for (Extension e : all) {
			if (e.confines(player)) return true;
		}
		return false;
	}

	public static String bendingRefusal(LivingEntity entity) {
		for (Extension e : all) {
			String why = e.bendingRefusal(entity);
			if (why != null) return why;
		}
		return null;
	}

	public static String startRefusal(Bender bender, AbilityDef def) {
		for (Extension e : all) {
			String why = e.startRefusal(bender, def);
			if (why != null) return why;
		}
		return null;
	}

	public static boolean press(Bender bender, boolean sub, int slot, boolean sneaking) {
		for (Extension e : all) {
			if (e.press(bender, sub, slot, sneaking)) return true;
		}
		return false;
	}

	public static String fightingRefusal(ServerPlayer player, boolean on) {
		for (Extension e : all) {
			String why = e.fightingRefusal(player, on);
			if (why != null) return why;
		}
		return null;
	}

	public static boolean guards(ServerLevel level, BlockPos pos) {
		for (Extension e : all) {
			if (e.guards(level, pos)) return true;
		}
		return false;
	}

	public static boolean refusesTempBlocks(ServerLevel level, BlockPos pos) {
		for (Extension e : all) {
			if (e.refusesTempBlocks(level, pos)) return true;
		}
		return false;
	}

	public static boolean pinned(Level level, BlockPos pos) {
		for (Extension e : all) {
			if (e.pinned(level, pos)) return true;
		}
		return false;
	}

	public static String oasisRefusal(ServerPlayer player) {
		for (Extension e : all) {
			String why = e.oasisRefusal(player);
			if (why != null) return why;
		}
		return null;
	}
}
