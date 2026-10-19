package com.avatarbending.sound;

import java.io.Reader;
import java.util.HashMap;
import java.util.Map;

import com.google.gson.JsonParser;

import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import com.avatarbending.AvatarBending;

/** Loads data/&lt;namespace&gt;/sound_cue/**.json; the cue id is the path below that folder without .json. */
public final class SoundCueLoader {
	public static final String FOLDER = "sound_cue";

	private SoundCueLoader() {
	}

	public static void load(ResourceManager manager) {
		Map<String, SoundCue> out = new HashMap<>();
		for (Map.Entry<Identifier, Resource> e : manager.listResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
			String path = e.getKey().getPath();
			String id = path.substring(FOLDER.length() + 1, path.length() - ".json".length()).replace('/', '.');
			try (Reader reader = e.getValue().openAsReader()) {
				out.put(id, SoundCue.parse(id, JsonParser.parseReader(reader).getAsJsonObject()));
			} catch (Exception ex) {
				AvatarBending.LOGGER.error("Bad sound cue file {}: {}", e.getKey(), ex.getMessage());
			}
		}
		BendingSounds.setCues(out);
		for (SoundCue cue : out.values()) {
			for (SoundCue.Layer layer : cue.layers()) {
				if (!ModSounds.exists(layer.sound())) AvatarBending.LOGGER.warn("Cue {} uses unknown sound {}", cue.id(), layer.sound());
			}
		}
		AvatarBending.LOGGER.info("Loaded {} sound cues", out.size());
	}
}
