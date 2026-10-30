package com.avatarbending.ability.earth;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import com.avatarbending.bender.BenderData;
import com.avatarbending.bender.Benders;
import com.avatarbending.bender.Element;
import com.avatarbending.config.BendingConfig;
import com.avatarbending.config.ConfigTree;
import com.avatarbending.net.Payloads;
import com.avatarbending.net.ServerNet;

/**
 * Seismic sense, the earth passive (decision 115). An earthbender (or the Avatar) who taps sneak twice and holds it
 * feels the ground: every creature standing on the earth within {@code passives.seismicSense.radius} is shown to them
 * alone, outlined in green with its name, while a green ring sweeps out from their feet. The client only reports the
 * gesture; the server decides who can be felt (standing on the ground, not deselected) every {@code scanTicks} and
 * sends that player the list. Crouch and the up arrow opens the list of creature kinds and online players to show or
 * hide; the choices are kept with the player (so a hidden player stays hidden after they leave and come back).
 */
public final class SeismicSense {
	/** The stat prefix of a hidden kind ({@code type:<entity id>}) or player ({@code player:<uuid>}). */
	public static final String OFF = "seismic_off.";

	/** Who is sensing, since when (game time). */
	private static final Map<UUID, Long> ACTIVE = new HashMap<>();

	private SeismicSense() {
	}

	private static ConfigTree.Section cfg() {
		return BendingConfig.get().section("passives.seismicSense");
	}

	/** Earthbenders and the Avatar can use it. */
	public static boolean can(ServerPlayer p) {
		Element e = Benders.data(p).element();
		return e == Element.EARTH || e == Element.AVATAR;
	}

	/** The client reports the gesture held or let go. */
	public static void setActive(ServerPlayer p, boolean on) {
		if (on && can(p) && !p.isSpectator()) {
			if (ACTIVE.putIfAbsent(p.getUUID(), p.level().getGameTime()) == null) scan(p);
		} else if (ACTIVE.remove(p.getUUID()) != null) {
			ServerNet.send(p, new Payloads.SeismicTargets(new int[0]));
		}
	}

	/** Hides or shows a kind of creature or a player in this player's sense. */
	public static void toggle(ServerPlayer p, String key, boolean off) {
		if (!key.startsWith("type:") && !key.startsWith("player:")) return;
		BenderData d = Benders.data(p);
		d.setStat(OFF + key, off ? 1 : 0);
		Benders.syncData(p);
	}

	/** True if this player chose not to see {@code e}. */
	public static boolean hidden(BenderData d, LivingEntity e) {
		String key = e instanceof Player pl ? "player:" + pl.getUUID() : "type:" + BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
		return d.stat(OFF + key) > 0;
	}

	public static void tick(MinecraftServer server) {
		if (ACTIVE.isEmpty()) return;
		ConfigTree.Section c = cfg();
		Iterator<Map.Entry<UUID, Long>> it = ACTIVE.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Long> e = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
			if (p == null || !can(p) || p.isSpectator() || p.level().getGameTime() - e.getValue() > c.i("maxTicks")) {
				it.remove();
				if (p != null) ServerNet.send(p, new Payloads.SeismicTargets(new int[0]));
				continue;
			}
			if ((p.level().getGameTime() - e.getValue()) % Math.max(1, c.i("scanTicks")) == 0) scan(p);
		}
	}

	/** Feels the ground around {@code p} and tells them who stands on it. */
	private static void scan(ServerPlayer p) {
		ConfigTree.Section c = cfg();
		BenderData d = Benders.data(p);
		// you feel through the earth you stand on: in the air there is nothing to feel
		if (!p.onGround()) {
			ServerNet.send(p, new Payloads.SeismicTargets(new int[0]));
			return;
		}
		double r = c.d("radius");
		List<LivingEntity> felt = p.level().getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(r, c.d("depth"), r),
				e -> e != p && e.isAlive() && !e.isSpectator() && e.onGround() && e.distanceToSqr(p) <= r * r && !hidden(d, e));
		int[] ids = new int[felt.size()];
		for (int k = 0; k < ids.length; k++) ids[k] = felt.get(k).getId();
		ServerNet.send(p, new Payloads.SeismicTargets(ids));
	}

	public static void forget(UUID player) {
		ACTIVE.remove(player);
	}

	public static void clear() {
		ACTIVE.clear();
	}
}
