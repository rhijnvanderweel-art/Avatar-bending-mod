package com.avatarbending.sound;

import java.util.ArrayList;
import java.util.List;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

/**
 * Several sound events played together or in a short sequence (data/avatarbending/sound_cue/&lt;id&gt;.json):
 * <pre>{ "layers": [ { "sound": "ability.air.gust.whoosh", "volume": 0.9, "pitch": 1.1, "pitch_jitter": 0.08, "delay": 0 } ] }</pre>
 */
public record SoundCue(String id, List<Layer> layers) {
	public record Layer(String sound, float volume, float pitch, float pitchJitter, int delay) {
	}

	public static SoundCue parse(String id, JsonObject o) {
		List<Layer> layers = new ArrayList<>();
		for (JsonElement e : o.getAsJsonArray("layers")) {
			JsonObject l = e.getAsJsonObject();
			layers.add(new Layer(l.get("sound").getAsString(),
					l.has("volume") ? l.get("volume").getAsFloat() : 1f,
					l.has("pitch") ? l.get("pitch").getAsFloat() : 1f,
					l.has("pitch_jitter") ? l.get("pitch_jitter").getAsFloat() : 0.05f,
					l.has("delay") ? l.get("delay").getAsInt() : 0));
		}
		return new SoundCue(id, List.copyOf(layers));
	}
}
