package com.avatarbending.sound;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

import com.avatarbending.AvatarBending;

/**
 * The central sound registry. Every sound event declared in {@code assets/avatarbending/sounds.json} is registered
 * here under the same id, so {@code sounds.json}, this registry and {@code SOUNDS.md} (all generated from
 * {@code tools/sound_defs.py}) can never drift apart.
 */
public final class ModSounds {
	private static final Map<String, Holder<SoundEvent>> SOUNDS = new LinkedHashMap<>();

	private ModSounds() {
	}

	public static void init() {
		try (InputStream in = ModSounds.class.getResourceAsStream("/assets/avatarbending/sounds.json")) {
			if (in == null) {
				AvatarBending.LOGGER.error("sounds.json is missing; no mod sounds registered");
				return;
			}
			JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			for (String key : root.keySet()) {
				Identifier id = AvatarBending.id(key);
				SOUNDS.put(key, Registry.registerForHolder(BuiltInRegistries.SOUND_EVENT, id, SoundEvent.createVariableRangeEvent(id)));
			}
			AvatarBending.LOGGER.info("Registered {} sound events", SOUNDS.size());
		} catch (Exception e) {
			AvatarBending.LOGGER.error("Could not read sounds.json", e);
		}
	}

	/** Sound by id without namespace, e.g. {@code ui.click}. Null (and a log line) if unknown. */
	public static Holder<SoundEvent> get(String key) {
		Holder<SoundEvent> h = SOUNDS.get(key);
		if (h == null) AvatarBending.LOGGER.warn("Unknown sound '{}'", key);
		return h;
	}

	public static boolean exists(String key) {
		return SOUNDS.containsKey(key);
	}

	public static Map<String, Holder<SoundEvent>> all() {
		return Collections.unmodifiableMap(SOUNDS);
	}
}
