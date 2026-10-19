package com.avatarbending.anim;

import java.io.Reader;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import com.avatarbending.AvatarBending;

/**
 * Animation definitions from data/&lt;namespace&gt;/bending_animation/**.json (a datapack folder, so /reload re-reads it).
 * The id is the path below that folder without .json, e.g. {@code air/gust} or {@code air/vortex_beam.loop}.
 * Shared by server (timings) and client (poses; filled from the server's sync packet).
 */
public final class AnimationRegistry {
	public static final String FOLDER = "bending_animation";
	private static Map<String, AnimationDef> defs = Map.of();
	private static final Set<String> REPORTED = new HashSet<>();

	private AnimationRegistry() {
	}

	public static void load(ResourceManager manager) {
		Map<String, AnimationDef> out = new HashMap<>();
		for (Map.Entry<Identifier, Resource> e : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			String path = e.getKey().getPath();
			String id = path.substring(FOLDER.length() + 1, path.length() - ".json".length());
			try (Reader reader = e.getValue().openAsReader()) {
				StringBuilder sb = new StringBuilder();
				char[] buf = new char[4096];
				int n;
				while ((n = reader.read(buf)) > 0) sb.append(buf, 0, n);
				String raw = sb.toString();
				JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
				out.put(id, AnimationDef.parse(id, raw, obj));
			} catch (Exception ex) {
				AvatarBending.LOGGER.error("Bad animation file {}: {}", e.getKey(), ex.getMessage());
			}
		}
		defs = Collections.unmodifiableMap(out);
		REPORTED.clear();
		AvatarBending.LOGGER.info("Loaded {} bending animations", defs.size());
	}

	/** Client side: replace everything with the server's definitions. */
	public static void setFromServer(Map<String, String> raw) {
		Map<String, AnimationDef> out = new HashMap<>();
		raw.forEach((id, json) -> {
			try {
				out.put(id, AnimationDef.parse(id, json, JsonParser.parseString(json).getAsJsonObject()));
			} catch (Exception ex) {
				AvatarBending.LOGGER.error("Bad synced animation {}: {}", id, ex.getMessage());
			}
		});
		defs = Collections.unmodifiableMap(out);
	}

	public static AnimationDef get(String id) {
		AnimationDef d = defs.get(id);
		if (d == null && REPORTED.add(id)) AvatarBending.LOGGER.warn("Missing bending animation '{}'", id);
		return d;
	}

	public static boolean has(String id) {
		return defs.containsKey(id);
	}

	public static Map<String, AnimationDef> all() {
		return defs;
	}

	public static Map<String, String> rawJson() {
		Map<String, String> out = new HashMap<>();
		defs.forEach((id, d) -> out.put(id, d.rawJson));
		return out;
	}
}
