package com.avatarbending.trials;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import com.avatarbending.AvatarBending;

/**
 * Where everything is in the rooms of the Avatar trials (decision 135), read from
 * {@code data/avatarbending/trials/layout.json}, which {@code tools/gen_trials.py} writes together with the rooms'
 * templates, so the rooms and the code never disagree. Every player has an instance of the trials dimension of their
 * own, {@code spacing} blocks apart along x; in an instance the rooms lie along z ({@code room_z}), each template's
 * floor at {@code base_y}, its middle on the instance's line. Positions in a room are template-local; {@link #origin}
 * turns them into the world's.
 */
public final class TrialLayout {
	private static final Identifier FILE = AvatarBending.id("trials/layout.json");

	/** A box in a room, template-local, the upper corner exclusive. */
	public record Box(double x0, double y0, double z0, double x1, double y1, double z1) {
		static Box of(JsonArray a) {
			JsonArray lo = a.get(0).getAsJsonArray(), hi = a.get(1).getAsJsonArray();
			return new Box(lo.get(0).getAsDouble(), lo.get(1).getAsDouble(), lo.get(2).getAsDouble(), hi.get(0).getAsDouble(),
					hi.get(1).getAsDouble(), hi.get(2).getAsDouble());
		}

		public AABB world(BlockPos origin) {
			return new AABB(origin.getX() + x0, origin.getY() + y0, origin.getZ() + z0, origin.getX() + x1, origin.getY() + y1, origin.getZ() + z1);
		}
	}

	/** One room: its template, size, where a player arrives (and faces), where the orb floats, and its own extras. */
	public record Room(String name, Identifier template, BlockPos size, BlockPos offset, Vec3 start, float startYaw, Vec3 orb, JsonObject json) {
		public Box box(String key) {
			return Box.of(json.getAsJsonArray(key));
		}
	}

	private static int spacing = 2048, baseY = 64;
	private static final Map<String, Integer> ROOM_Z = new HashMap<>();
	private static final Map<String, Room> ROOMS = new HashMap<>();

	private TrialLayout() {
	}

	public static void load(ResourceManager manager) {
		ROOM_Z.clear();
		ROOMS.clear();
		if (com.avatarbending.Edition.classic()) return; // decision 137: the classic jars leave the trials out
		Optional<Resource> res = manager.getResource(FILE);
		if (res.isEmpty()) {
			AvatarBending.LOGGER.error("The trials' layout {} is missing", FILE);
			return;
		}
		try (Reader reader = res.get().openAsReader()) {
			JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
			spacing = root.get("spacing").getAsInt();
			baseY = root.get("base_y").getAsInt();
			for (Map.Entry<String, com.google.gson.JsonElement> e : root.getAsJsonObject("room_z").entrySet()) {
				ROOM_Z.put(e.getKey(), e.getValue().getAsInt());
			}
			for (Map.Entry<String, com.google.gson.JsonElement> e : root.getAsJsonObject("rooms").entrySet()) {
				JsonObject r = e.getValue().getAsJsonObject();
				JsonArray size = r.getAsJsonArray("size"), off = r.getAsJsonArray("offset"), start = r.getAsJsonArray("start"),
						orb = r.getAsJsonArray("orb");
				ROOMS.put(e.getKey(), new Room(e.getKey(), Identifier.parse(r.get("template").getAsString()),
						new BlockPos(size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt()),
						new BlockPos(off.get(0).getAsInt(), off.get(1).getAsInt(), off.get(2).getAsInt()),
						new Vec3(start.get(0).getAsDouble(), start.get(1).getAsDouble(), start.get(2).getAsDouble()), start.get(3).getAsFloat(),
						new Vec3(orb.get(0).getAsDouble(), orb.get(1).getAsDouble(), orb.get(2).getAsDouble()), r));
			}
			AvatarBending.LOGGER.info("Loaded the trials' layout: {} rooms", ROOMS.size());
		} catch (Exception ex) {
			AvatarBending.LOGGER.error("Bad trials layout {}: {}", FILE, ex.toString());
		}
	}

	public static boolean loaded() {
		return ROOMS.containsKey("hall");
	}

	public static Room room(String name) {
		return ROOMS.get(name);
	}

	/** The world position of a room's template corner in an instance. */
	public static BlockPos origin(int instance, String room) {
		Room r = ROOMS.get(room);
		int z = ROOM_Z.getOrDefault(room, 0);
		return new BlockPos(instance * spacing + r.offset().getX(), baseY + r.offset().getY(), z + r.offset().getZ());
	}

	/** A template-local point of a room in the world. */
	public static Vec3 world(int instance, String room, Vec3 local) {
		BlockPos o = origin(instance, room);
		return new Vec3(o.getX() + local.x, o.getY() + local.y, o.getZ() + local.z);
	}

	/** The whole room in the world (with a margin round it). */
	public static AABB bounds(int instance, String room, double margin) {
		BlockPos o = origin(instance, room);
		BlockPos s = ROOMS.get(room).size();
		return new AABB(o.getX(), o.getY(), o.getZ(), o.getX() + s.getX(), o.getY() + s.getY(), o.getZ() + s.getZ()).inflate(margin);
	}

	public static int spacing() {
		return spacing;
	}
}
